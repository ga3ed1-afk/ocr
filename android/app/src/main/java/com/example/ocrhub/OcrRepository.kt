package com.example.ocrhub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class OcrRepository(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES).build()

    suspend fun extract(server: String, provider: String, model: String, uri: Uri): String =
        withContext(Dispatchers.IO) {
            require(server.startsWith("http://") || server.startsWith("https://")) { "عنوان الخادم يجب أن يبدأ بـ http:// أو https://" }
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("تعذر قراءة الملف")
            require(bytes.size <= 80 * 1024 * 1024) { "حجم الملف أكبر من 80 MB" }
            if (mime == "application/pdf" && provider == "huggingface") {
                extractPdfPages(server, model, bytes)
            } else {
                upload(server, provider, model, bytes, mime, "document")
            }
        }

    private fun extractPdfPages(server: String, model: String, pdfBytes: ByteArray): String {
        val temp = File.createTempFile("ocrhub-", ".pdf", context.cacheDir)
        try {
            temp.writeBytes(pdfBytes)
            val descriptor = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
            descriptor.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    require(renderer.pageCount <= 300) { "الملف يتجاوز 300 صفحة في هذه النسخة" }
                    val output = StringBuilder()
                    for (index in 0 until renderer.pageCount) {
                        val page = renderer.openPage(index)
                        try {
                            val scale = minOf(2.0, 1800.0 / page.width)
                            val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val stream = ByteArrayOutputStream()
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
                            bitmap.recycle()
                            val text = upload(server, "huggingface", model, stream.toByteArray(), "image/jpeg", "page-${index + 1}.jpg")
                            output.append("\n\n--- الصفحة ${index + 1} ---\n").append(text)
                        } finally { page.close() }
                    }
                    output.toString()
                }
            }
        } finally { temp.delete() }
    }

    private fun upload(server: String, provider: String, model: String, bytes: ByteArray, mime: String, filename: String): String {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("provider", provider)
            .addFormDataPart("model", model)
            .addFormDataPart("file", filename, bytes.toRequestBody(mime.toMediaType()))
            .build()
        val request = Request.Builder().url(server.trimEnd('/') + "/api/ocr").post(body).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}: $raw")
            return JSONObject(raw).optString("text").ifBlank { raw }
        }
    }
}