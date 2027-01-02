package com.example.vocabapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 进程级配图缓存：按字节计容，避免同一张图在列表滚动时反复解码、占用过多内存 */
private val wordImageCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int =
        (value.rowBytes * value.height).coerceAtLeast(1)
}

/** 按目标最大边长采样解码，避免用户导入的高分辨率照片全尺寸解码导致卡顿与 OOM */
private fun decodeSampledBitmap(path: String, maxSizePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSizePx || bounds.outHeight / sample > maxSizePx) {
        sample *= 2
    }
    return BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample }
    )
}

/** 从应用私有目录异步加载单词配图，带采样缩放与进程级缓存 */
@Composable
fun rememberWordImage(path: String?, maxSizePx: Int = 512): ImageBitmap? {
    if (path != null) {
        wordImageCache.get(path)?.let { return it.asImageBitmap() }
    }
    return produceState<ImageBitmap?>(initialValue = null, path, maxSizePx) {
        value = withContext(Dispatchers.IO) {
            val file = path?.let { File(it) }?.takeIf { it.exists() } ?: return@withContext null
            runCatching {
                decodeSampledBitmap(file.absolutePath, maxSizePx)
                    ?.also { wordImageCache.put(path, it) }
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }.value
}

/** 单词配图缩略图，加载中或空图时显示占位图标 */
@Composable
fun WordImageThumb(
    path: String?,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp
) {
    val maxSizePx = (size.value * 4f).toInt().coerceIn(256, 1024)
    val bitmap = rememberWordImage(path, maxSizePx)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "单词配图",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            Icon(
                Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

/** 主动呼出软键盘（创建/快速录入模式进入时自动调用） */
fun showSoftKeyboard(view: View) {
    val window = (view.context as? android.app.Activity)?.window ?: return
    runCatching {
        WindowCompat.getInsetsController(window, view)
            .show(WindowInsetsCompat.Type.ime())
    }
    runCatching {
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }
}

/** 检测是否连接了外接物理键盘 */
fun hasExternalKeyboard(context: Context): Boolean {
    val res = context.resources.configuration
    return res.keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS ||
        res.keyboardHidden == android.content.res.Configuration.KEYBOARDHIDDEN_NO
}
