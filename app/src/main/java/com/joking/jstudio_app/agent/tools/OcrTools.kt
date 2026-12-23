package com.joking.jstudio_app.agent.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.ui.attachmentFileDir
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


private suspend fun resolveImageFile(ctx: ToolContext, raw: String): File? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val base = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId) ?: AgentWorkspace.root()
    AgentWorkspace.resolveToolPath(base, trimmed)?.takeIf { it.isFile }?.let { return it }

    val pathText = trimmed.removePrefix("file://")
    val direct = File(pathText)
    if (direct.isFile) {
        val dir = runCatching { attachmentFileDir(ctx.appContext).canonicalFile }.getOrNull()
        val canonical = runCatching { direct.canonicalFile }.getOrNull()
        if (dir != null && canonical != null && canonical.parentFile == dir) return canonical
    }

    if (!pathText.contains('/') && !pathText.contains('\\')) {
        val hit = sessionAttachments(ctx.appContext, ctx.sessionId)
            .firstOrNull { it.name.contains(pathText, ignoreCase = true) }
        if (hit != null) toFileTarget(ctx.appContext, hit)?.file?.let { return it }
    }
    return null
}

private const val IMAGE_PATH_HINT =
    "请提供工作区内的相对路径（如 imports/a.jpg）、工作区图片的绝对路径，或当前会话里已上传图片的文件名。"

private class PreparedImage(val input: InputImage, val bitmap: Bitmap)

private fun prepareImage(file: File, maxSide: Int): PreparedImage? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val longSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longSide / (sample * 2) >= maxSide) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    var bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null

    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest > maxSide) {
        val ratio = maxSide.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) {
            bitmap.recycle()
            bitmap = scaled
        }
    }
    val rotated = applyExifOrientation(file, bitmap)
    return PreparedImage(InputImage.fromBitmap(rotated, 0), rotated)
}

private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
    val orientation = runCatching {
        @Suppress("DEPRECATION")
        val exif = ExifInterface(file.absolutePath)
        exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return runCatching {
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        transformed
    }.getOrDefault(bitmap)
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { value ->
        if (cont.isActive) cont.resume(value)
    }
    addOnFailureListener { error ->
        if (cont.isActive) cont.resumeWithException(error)
    }
}

class OcrImageTool : Tool {

    override val name: String = "ocr_image"

    override val description: String =
        "识别图片中的文字（OCR，ML Kit 本地模型，离线可用）：读取工作区图片或当前会话上传的图片，" +
            "返回识别出的文本、文本行数与文本块数。language 可选 chinese（中文识别器兼顾英文）、latin、both（默认 both）；" +
            "max_side 为识别前缩放的最长边（默认 2048，范围 480-4096）。适用于截图、照片、扫描件中的文字提取；" +
            "图片里没有文字时会明确说明，不要凭猜测编造内容。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "工作区内相对路径、工作区图片绝对路径，或当前会话已上传图片的文件名")
            }
            putJsonObject("language") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("chinese"))
                    add(JsonPrimitive("latin"))
                    add(JsonPrimitive("both"))
                }
                put("description", "识别语言：chinese 中文（兼顾英文）、latin 拉丁字母、both 默认（中文识别器）")
            }
            putJsonObject("max_side") {
                put("type", "integer")
                put("description", "识别前缩放到的最长边像素，默认 2048，范围 480-4096")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("path")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val raw = (args["path"] as? String)?.trim().orEmpty()
        if (raw.isEmpty()) return "缺少图片路径（path）。$IMAGE_PATH_HINT"
        val language = (args["language"] as? String)?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() } ?: "both"
        if (language !in setOf("chinese", "latin", "both")) {
            return "language 只支持 chinese / latin / both，收到：$language"
        }
        val maxSide = ((args["max_side"] as? Number)?.toInt() ?: 2048).coerceIn(480, 4096)
        val file = resolveImageFile(ctx, raw)
            ?: return "找不到可读取的图片：$raw。$IMAGE_PATH_HINT"
        ctx.checkCancelled()

        ctx.emitProgress("正在加载图片…", 20)
        val prepared = withContext(Dispatchers.IO) { prepareImage(file, maxSide) }
            ?: return "无法解码图片（文件可能不是图片或已损坏）：${file.name}"

        val recognizer: TextRecognizer = if (language == "latin") {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } else {
            TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        }
        return try {
            ctx.emitProgress("正在识别文字…", 50)
            val result = recognizer.process(prepared.input).awaitResult()
            val blocks = result.textBlocks
            val lines = blocks.sumOf { it.lines.size }
            val text = result.text.trim()
            if (text.isEmpty()) {
                "未识别到文字（图片中可能没有文字，或文字过小、模糊、语言不匹配）。"
            } else {
                buildString {
                    append("【OCR 识别结果】图片：${file.name}；语言：$language；")
                    append("文本块 ${blocks.size} 个、文本行 $lines 行。\n\n")
                    if (text.length > MAX_OCR_CHARS) {
                        append(text.take(MAX_OCR_CHARS))
                        append("\n\n（识别文本过长，已截断至 $MAX_OCR_CHARS 字）")
                    } else {
                        append(text)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "OCR 识别失败：${e.message ?: e.javaClass.simpleName}"
        } finally {
            runCatching { recognizer.close() }
            prepared.bitmap.recycle()
        }
    }

    private companion object {
        const val MAX_OCR_CHARS = 20_000
    }
}

class ScanCodeTool : Tool {

    override val name: String = "scan_code"

    override val description: String =
        "识别图片中的二维码和/或条码（ML Kit 本地模型，离线可用）：返回每个条码的原始内容、格式与图片内边界坐标。" +
            "formats 可选 qr（仅二维码）、barcode（常见一维条码）、all（默认，全部格式）。" +
            "适合读取二维码链接、商品条码、票据条码；图片中没有可识别内容时会明确说明，不要编造结果。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("path") {
                put("type", "string")
                put("description", "工作区内相对路径、工作区图片绝对路径，或当前会话已上传图片的文件名")
            }
            putJsonObject("formats") {
                put("type", "string")
                putJsonArray("enum") {
                    add(JsonPrimitive("qr"))
                    add(JsonPrimitive("barcode"))
                    add(JsonPrimitive("all"))
                }
                put("description", "识别范围：qr 二维码 / barcode 一维条码 / all 全部（默认）")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("path")) }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val raw = (args["path"] as? String)?.trim().orEmpty()
        if (raw.isEmpty()) return "缺少图片路径（path）。$IMAGE_PATH_HINT"
        val formats = (args["formats"] as? String)?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() } ?: "all"
        if (formats !in setOf("qr", "barcode", "all")) {
            return "formats 只支持 qr / barcode / all，收到：$formats"
        }
        val file = resolveImageFile(ctx, raw)
            ?: return "找不到可读取的图片：$raw。$IMAGE_PATH_HINT"
        ctx.checkCancelled()

        ctx.emitProgress("正在加载图片…", 20)
        val prepared = withContext(Dispatchers.IO) { prepareImage(file, MAX_SCAN_SIDE) }
            ?: return "无法解码图片（文件可能不是图片或已损坏）：${file.name}"

        val scanner: BarcodeScanner = when (formats) {
            "qr" -> BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                    .build(),
            )
            "barcode" -> BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(BARCODE_FORMATS.first(), *BARCODE_FORMATS.drop(1).toIntArray())
                    .build(),
            )
            else -> BarcodeScanning.getClient()
        }
        return try {
            ctx.emitProgress("正在扫描二维码/条码…", 50)
            val barcodes = scanner.process(prepared.input).awaitResult()
            if (barcodes.isEmpty()) {
                "未在图片中识别到二维码/条码（formats=$formats）。可换更清晰、完整、无遮挡的图片再试。"
            } else {
                buildString {
                    append("【条码识别结果】图片：${file.name}；formats=$formats；共 ${barcodes.size} 个\n")
                    barcodes.forEachIndexed { index, barcode ->
                        append("\n${index + 1}) ${barcodeFormatName(barcode.format)}：")
                        append(
                            barcode.rawValue?.takeIf { it.isNotBlank() }
                                ?: barcode.displayValue?.takeIf { it.isNotBlank() }
                                ?: "(无文本值)",
                        )
                        barcode.boundingBox?.let { box ->
                            append("\n   边界：left=${box.left}, top=${box.top}, right=${box.right}, bottom=${box.bottom}")
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "条码识别失败：${e.message ?: e.javaClass.simpleName}"
        } finally {
            runCatching { scanner.close() }
            prepared.bitmap.recycle()
        }
    }

    private companion object {
        const val MAX_SCAN_SIDE = 2048
    }
}

private val BARCODE_FORMATS = intArrayOf(
    Barcode.FORMAT_CODE_128,
    Barcode.FORMAT_CODE_39,
    Barcode.FORMAT_CODE_93,
    Barcode.FORMAT_CODABAR,
    Barcode.FORMAT_EAN_13,
    Barcode.FORMAT_EAN_8,
    Barcode.FORMAT_ITF,
    Barcode.FORMAT_UPC_A,
    Barcode.FORMAT_UPC_E,
)

private fun barcodeFormatName(format: Int): String = when (format) {
    Barcode.FORMAT_QR_CODE -> "QR_CODE"
    Barcode.FORMAT_CODE_128 -> "CODE_128"
    Barcode.FORMAT_CODE_39 -> "CODE_39"
    Barcode.FORMAT_CODE_93 -> "CODE_93"
    Barcode.FORMAT_CODABAR -> "CODABAR"
    Barcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
    Barcode.FORMAT_EAN_13 -> "EAN_13"
    Barcode.FORMAT_EAN_8 -> "EAN_8"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_UPC_A -> "UPC_A"
    Barcode.FORMAT_UPC_E -> "UPC_E"
    Barcode.FORMAT_PDF417 -> "PDF417"
    Barcode.FORMAT_AZTEC -> "AZTEC"
    else -> "FORMAT_$format"
}

object OcrTools {
    fun all(): List<Tool> = listOf(OcrImageTool(), ScanCodeTool())
}
