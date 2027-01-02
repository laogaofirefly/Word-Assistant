package com.example.vocabapp.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import com.example.vocabapp.data.Word
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * 完全离线的图片单词识别：ML Kit（Google 官方，中文+英文模型随包内置）为主，
 * Tesseract4Android + eng/chi_sim 训练数据兜底。
 *
 * 优先用 ML Kit 识别（按 EXIF 方向校正，词条过少时再顺时针 90 度重试以应对横拍），
 * 结果为空再回退到 Tesseract 的「方向检测 + 灰度放大增强」流程。
 *
 * 说明：离线引擎对模糊手写（尤其手写中文）仍有能力上限；
 * 高精度手写识别请走云端通道（CloudOcrClient）。
 */
object ImageWordRecognizer {
    private const val LANGUAGES = "eng+chi_sim"
    private const val FULL_EDGE = 3000
    private const val DETECT_EDGE = 640
    private const val MLKIT_EDGE = 2000
    private val headerWords = setOf("word", "words", "meaning", "translation", "example", "单词", "释义", "中文", "意思", "词汇")

    /** 首次使用时把 assets 中的训练数据复制到私有目录 */
    private fun ensureTessData(context: Context) {
        val outDir = File(context.filesDir, "tessdata")
        if (!outDir.exists()) outDir.mkdirs()
        for (lang in listOf("eng", "chi_sim")) {
            val target = File(outDir, "$lang.traineddata")
            if (target.exists() && target.length() > 1024) continue
            val tmp = File(outDir, "$lang.traineddata.tmp")
            try {
                context.assets.open("tessdata/$lang.traineddata").use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, 32 * 1024) }
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) tmp.delete()
            } catch (e: Exception) {
                tmp.delete()
            }
        }
    }

    suspend fun recognize(context: Context, uri: Uri): List<Word> = withContext(Dispatchers.IO) {
        // 1. 优先 ML Kit：印刷体/清晰手写/中英文混排更强，自动语言检测
        val mlResult = recognizeWithMlKit(context, uri)
        if (mlResult.isNotEmpty()) return@withContext mlResult
        // 2. 兜底 Tesseract：方向检测 + 灰度放大增强
        recognizeWithTesseract(context, uri)
    }

    private suspend fun recognizeWithMlKit(context: Context, uri: Uri): List<Word> {
        val bitmap = loadBitmap(context, uri, MLKIT_EDGE) ?: return emptyList()
        try {
            val exifRot = MlKitTextRecognizer.exifRotation(context, uri)
            // 先按 EXIF 方向识别；词条过少时再顺时针 90 度重试（应对横拍但无 EXIF 方向信息）
            val attempts = if (exifRot == 0) listOf(0, 90) else listOf(exifRot, (exifRot + 90) % 360)
            var best = emptyList<Word>()
            for (rot in attempts) {
                val text = MlKitTextRecognizer.recognize(bitmap, rot) ?: continue
                val words = parseWords(text)
                if (words.size > best.size) best = words
                if (best.size >= 3) break
            }
            return best
        } catch (e: Exception) {
            return emptyList()
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun recognizeWithTesseract(context: Context, uri: Uri): List<Word> {
        ensureTessData(context)
        val targetDir = File(context.filesDir, "tessdata")
        if (!File(targetDir, "eng.traineddata").exists() ||
            !File(targetDir, "chi_sim.traineddata").exists()
        ) return emptyList()

        val full = loadBitmap(context, uri, FULL_EDGE) ?: return emptyList()
        val api = TessBaseAPI()
        return try {
            if (!api.init(context.filesDir.absolutePath, LANGUAGES)) {
                throw IllegalStateException("tessdata init failed")
            }
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)

            // 1. 方向检测（缩小图，快速）
            val detection = loadBitmap(context, uri, DETECT_EDGE)
            val rotation = if (detection != null) {
                detectRotation(api, detection)
            } else {
                0
            }
            if (detection != null && detection !== full) detection.recycle()

            // 2. 旋转矫正 + 图像增强
            val oriented = rotate(full, rotation.toFloat())
            if (oriented !== full) full.recycle()
            val processed = preprocess(oriented)

            // 3. 正式识别
            api.setImage(processed)
            val text = api.getUTF8Text().orEmpty()
            processed.recycle()
            parseWords(text)
        } catch (e: Exception) {
            emptyList()
        } finally {
            runCatching { api.recycle() }
            if (!full.isRecycled) full.recycle()
        }
    }

    /** 用缩小图在 4 个朝向各识别一次，返回英文单词密度最高的朝向 */
    private fun detectRotation(api: TessBaseAPI, src: Bitmap): Int {
        // 先试 0 度：绝大多数正拍照片无需额外开销
        api.setImage(src)
        val score0 = englishDensity(api.getUTF8Text().orEmpty())
        if (score0 >= 5) return 0

        var best = 0
        var bestScore = score0
        for (deg in intArrayOf(90, 180, 270)) {
            val r = rotate(src, deg.toFloat())
            api.setImage(r)
            val score = englishDensity(api.getUTF8Text().orEmpty())
            if (score > bestScore) {
                bestScore = score
                best = deg
            }
            r.recycle()
        }
        return best
    }

    /** 统计连续 2 个及以上英文字母的序列数，作为「该方向是否横排可读」的评分 */
    private fun englishDensity(text: String): Int {
        var count = 0
        var run = 0
        for (ch in text) {
            if (ch in 'a'..'z' || ch in 'A'..'Z') {
                run++
                if (run == 2) count++
            } else {
                run = 0
            }
        }
        return count
    }

    /** 旋转 bitmap，透明边角用白色填充（利于 OCR） */
    private fun rotate(src: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return src
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        val result = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        result.eraseColor(Color.WHITE)
        Canvas(result).drawBitmap(rotated, 0f, 0f, null)
        rotated.recycle()
        return result
    }

    /** 灰度化 + 放大到最长边约 3000px，提升小字与手写识别率 */
    private fun preprocess(src: Bitmap): Bitmap {
        val maxEdge = FULL_EDGE
        val longest = maxOf(src.width, src.height)
        val scaled = if (longest < maxEdge) {
            val s = maxEdge.toFloat() / longest
            Bitmap.createScaledBitmap(
                src,
                (src.width * s).toInt(),
                (src.height * s).toInt(),
                true
            )
        } else {
            src
        }
        val gray = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            isFilterBitmap = true
        }
        Canvas(gray).drawBitmap(scaled, 0f, 0f, paint)
        if (scaled !== src) scaled.recycle()
        src.recycle()
        return gray
    }

    /** 直接从已识别文本解析词条（也便于粘贴 OCR 文本时复用） */
    fun parseWords(text: String): List<Word> {
        val seen = HashSet<String>()
        val result = mutableListOf<Word>()
        text.lineSequence()
            .map { it.replace('\u00A0', ' ').trim() }
            .filter { it.isNotEmpty() }
            .forEach { rawLine ->
                val line = rawLine.trim('.', '·', '-', '—', '*', '•')
                if (line.length < 2) return@forEach
                val parts = splitLine(line) ?: return@forEach
                val (word, phonetic) = extractWordAndPhonetic(cleanWord(parts.first))
                val meaning = cleanMeaning(parts.second)
                if (word.isEmpty() || word.length > 60 || word.split(' ').size > 5) return@forEach
                if (isHeader(word, meaning)) return@forEach
                val key = word.lowercase(Locale.US)
                if (seen.add(key)) {
                    result.add(Word(word = word, meaning = meaning, phonetic = phonetic))
                }
            }
        return result
    }

    private fun isHeader(word: String, meaning: String): Boolean {
        val w = word.lowercase(Locale.US).trim('.', ':', '：')
        val m = meaning.lowercase(Locale.US).trim()
        return w in headerWords || (w.contains("单词") && m.contains("释")) ||
            (w == "no." || w == "number")
    }

    private fun splitLine(line: String): Pair<String, String>? {
        // 1. 显式分隔符：Tab、竖线、冒号、逗号、等号、连字符
        val explicit = Regex("""\t|\||：|:|，|,|＝|=|\s+-\s+|—|–""")
        val m = explicit.find(line)
        if (m != null && m.range.first > 0) {
            val left = line.substring(0, m.range.first).trim()
            val right = line.substring(m.range.last + 1).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) return left to right
        }
        // 2. 英文 + 多个空格 + 中文/英文释义
        val wideSpace = Regex("""^(.+?)\s{2,}(.+)$""").find(line)
        if (wideSpace != null) {
            return wideSpace.groupValues[1].trim() to wideSpace.groupValues[2].trim()
        }
        // 3. 英文单词紧接中文释义：apple苹果
        val cjk = Regex("""[\u3400-\u9FFF]""").find(line)
        if (cjk != null && cjk.range.first > 0) {
            val left = line.substring(0, cjk.range.first).trim()
            val right = line.substring(cjk.range.first).trim()
            if (left.any { it.isAsciiLetter() } && left.split(' ').size <= 4) {
                return left to right
            }
        }
        // 4. 仅英文：保留为待补释义词条
        if (line.all { it.isAsciiLetter() || it == '\'' || it == '-' || it.isWhitespace() }) {
            return line to ""
        }
        return null
    }

    private fun cleanWord(value: String): String = value
        .trim()
        .trim('"', '\'', '“', '”', '(', ')', '[', ']', '.', ',', ';', ':', '：', '★', '·')
        .replace(Regex("""\s+"""), " ")
        .trim()

    /** 去掉 OCR 常见的行首序号与音标，音标单独保存 */
    private fun extractWordAndPhonetic(value: String): Pair<String, String?> {
        val noIndex = value.replace(Regex("""^\d+\s*[.、)）]\s*"""), "").trim()
        val phoneticRegex = Regex("""[/\[]([^/\]]{2,60})[/\]]""")
        val phonetic = phoneticRegex.find(noIndex)?.groupValues?.get(1)?.trim()
        val clean = noIndex.replace(phoneticRegex, "").trim().trim('-', '·', ' ')
        return clean to phonetic
    }

    private fun cleanMeaning(value: String): String = value
        .trim()
        .trim('"', '\'', '“', '”', '.', ',', ';', '·')
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun loadBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, options)
        }
    }
}
