package com.example.vocabapp.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.vocabapp.data.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 云端高精度图片识别（OpenAI 兼容端点，默认阿里云通义千问）。
 *
 * 用多模态大模型识别手写/印刷的单词笔记，能识别离线 Tesseract 难以处理的手写英文、
 * 手写中文、倾斜与旋转照片；返回结构化 JSON 后解析为词条。
 *
 * 需要用户配置 API Key（默认端点 https://dashscope.aliyuncs.com/compatible-mode/v1，
 * 模型 qwen-vl-max / qwen-vl-plus / qwen-vl-ocr 均可）。
 */
object CloudOcrClient {
    private const val PROMPT = "识别图片中的英文单词和中文释义，忽略序号、词性标注(n./v./adj.等)和分隔线。只输出一个 JSON 数组，每项含 word(英文单词)、meaning(中文释义)、phonetic(音标，没有则为空字符串) 三个字段。例如：[{\"word\":\"apple\",\"meaning\":\"苹果\",\"phonetic\":\"\"}]。不要输出 JSON 以外的任何内容。"

    suspend fun recognize(
        context: Context,
        uri: Uri,
        baseUrl: String,
        apiKey: String,
        model: String
    ): List<Word> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        val endpoint = baseUrl.trim().trimEnd('/').ifBlank {
            "https://dashscope.aliyuncs.com/compatible-mode/v1"
        }
        val bitmap = loadScaled(context, uri, 1280) ?: return@withContext emptyList()
        val base64 = bitmapToBase64Jpeg(bitmap)
        bitmap.recycle()

        val body = JSONObject().apply {
            put("model", model.trim().ifBlank { "qwen-vl-max" })
            put("messages", JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "content",
                            JSONArray().apply {
                                put(
                                    JSONObject().apply {
                                        put("type", "image_url")
                                        put(
                                            "image_url",
                                            JSONObject().put("url", "data:image/jpeg;base64,$base64")
                                        )
                                    }
                                )
                                put(JSONObject().apply { put("type", "text"); put("text", PROMPT) })
                            }
                        )
                    }
                )
            })
        }

        val conn = (URL("$endpoint/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        val response: String
        val code: Int
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            conn.disconnect()
        }
        if (code !in 200..299) return@withContext emptyList()
        parseContent(response)
    }

    /** 解析 OpenAI 兼容响应的 choices[0].message.content */
    private fun parseContent(response: String): List<Word> {
        val obj = JSONObject(response)
        val content = obj.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()
        if (content.isEmpty()) return emptyList()

        // 大模型可能用 markdown 代码块包裹，提取最外层 JSON 数组
        val start = content.indexOf('[')
        val end = content.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val json = content.substring(start, end + 1)
        return runCatching {
            val arr = JSONArray(json)
            val seen = HashSet<String>()
            val result = mutableListOf<Word>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val word = item.optString("word").trim()
                    .trim('.', ',', ';', ':', '：', '★', '·', '“', '”')
                val meaning = item.optString("meaning").trim()
                if (word.isEmpty() || meaning.isEmpty()) continue
                if (word.length > 60 || word.split(' ').size > 5) continue
                val phonetic = item.optString("phonetic").trim().takeIf { it.isNotEmpty() }
                val key = word.lowercase()
                if (seen.add(key)) {
                    result.add(Word(word = word, meaning = meaning, phonetic = phonetic))
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun loadScaled(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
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

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
