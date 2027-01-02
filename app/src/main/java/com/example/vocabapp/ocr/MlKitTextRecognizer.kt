package com.example.vocabapp.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 基于 Google ML Kit 的离线文字识别（bundled 中文版：LATIN + CHINESE 模型随 APK 内置，
 * 不依赖 Google Play 服务）。对印刷体、清晰手写、中英文混排与抗噪能力都优于 Tesseract。
 */
object MlKitTextRecognizer {
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    /** 读取 EXIF 方向并换算为 ML Kit 所需的顺时针旋转角度（0/90/180/270） */
    fun exifRotation(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    /**
     * 用 ML Kit 识别 bitmap 并返回纯文本（按行分隔）；识别失败或结果为空返回 null。
     * [rotationDegrees] 为图像需顺时针旋转的角度，用于让文字方向正确。
     */
    suspend fun recognize(bitmap: Bitmap, rotationDegrees: Int): String? =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, rotationDegrees)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text
                    if (cont.isActive) cont.resume(text.takeIf { it.isNotBlank() })
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }
}
