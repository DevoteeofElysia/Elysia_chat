package io.github.devoteeofelysia.companion.campus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class OcrPhotoResult(
    val fileName: String,
    val absolutePath: String,
    val recognizedText: String,
)

data class ParsedOcrMessage(
    val fileName: String,
    val ocrText: String,
    val instruction: String,
)

/**
 * 离线拍题 / 拍板书 OCR 识别助手（基于 ML Kit 内置中文+英文模型，无需联网、兼容任意纯文本大模型）。
 */
object PhotoOcrHelper {

    private const val HEADER_PREFIX = "【拍题识图|photo="
    private const val HEADER_SUFFIX = "】"

    fun photosDir(context: Context): File =
        File(context.filesDir, "chat_photos").apply { mkdirs() }

    fun createCameraOutputUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return file to uri
    }

    fun resolvePhotoFile(context: Context, fileName: String): File =
        File(photosDir(context), fileName)

    /** 构造带本地缩略图标记的用户消息，既让大模型看懂题干，又让聊天气泡渲染实拍照片卡。 */
    fun buildUserMessage(fileName: String, ocrText: String, instruction: String): String {
        val cleanOcr = ocrText.trim()
        val cleanInst = instruction.trim()
        return buildString {
            append("$HEADER_PREFIX$fileName$HEADER_SUFFIX\n")
            if (cleanInst.isNotEmpty()) {
                append(cleanInst).append("\n\n")
            }
            append(cleanOcr)
        }
    }

    fun parseUserMessage(raw: String?): ParsedOcrMessage? {
        if (raw.isNullOrBlank() || !raw.startsWith(HEADER_PREFIX)) return null
        val endIdx = raw.indexOf(HEADER_SUFFIX)
        if (endIdx <= HEADER_PREFIX.length) return null
        val fileName = raw.substring(HEADER_PREFIX.length, endIdx).trim()
        val rest = raw.substring(endIdx + HEADER_SUFFIX.length).trim()
        val split = rest.split("\n\n", limit = 2)
        return if (split.size == 2) {
            ParsedOcrMessage(fileName = fileName, instruction = split[0].trim(), ocrText = split[1].trim())
        } else {
            ParsedOcrMessage(fileName = fileName, instruction = "", ocrText = rest)
        }
    }

    /** 保存压缩缩略图到 chat_photos/ 并执行离线 ML Kit 中文 OCR。 */
    suspend fun saveAndRecognize(context: Context, sourceUri: Uri): OcrPhotoResult {
        val (fileName, savedFile) = withContext(Dispatchers.IO) {
            saveCompressedCopy(context, sourceUri)
        }
        val text = runOcr(context, Uri.fromFile(savedFile))
        return OcrPhotoResult(
            fileName = fileName,
            absolutePath = savedFile.absolutePath,
            recognizedText = text.trim(),
        )
    }

    private fun saveCompressedCopy(context: Context, sourceUri: Uri): Pair<String, File> {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use {
            BitmapFactory.decodeStream(it, null, optsBounds)
        }
        val maxDim = 1440
        var sample = 1
        val w = optsBounds.outWidth.coerceAtLeast(1)
        val h = optsBounds.outHeight.coerceAtLeast(1)
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2
        }
        val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(sourceUri)?.use {
            BitmapFactory.decodeStream(it, null, optsDecode)
        } ?: error("无法读取图片内容")

        val fileName = "ocr_${System.currentTimeMillis()}.jpg"
        val outFile = File(photosDir(context), fileName)
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        bmp.recycle()
        return fileName to outFile
    }

    private suspend fun runOcr(context: Context, fileUri: Uri): String =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            val image = runCatching { InputImage.fromFilePath(context, fileUri) }.getOrElse { err ->
                recognizer.close()
                cont.resumeWithException(err)
                return@suspendCancellableCoroutine
            }
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(result.text.orEmpty())
                }
                .addOnFailureListener { err ->
                    recognizer.close()
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
}
