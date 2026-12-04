package com.example.ocrhub

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class OcrRepository(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES).build()

    suspend fun extract(server: String, provider: String, model: String, uri: Uri): String =
        withContext(Dispatchers.IO) {
            require(server.startsWith("http://") || server.startsWith("https://")) { "عنوان الخادم يجب أن يبدأ بـ http:// أو https://" }
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("تعذر قراءة الملف")
            require(bytes.size <= 25 * 1024 * 1024) { "حجم الملف أكبر من 25 MB في نسخة MVP" }
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("provider", provider).addFormDataPart("model", model)
                .addFormDataPart("file", "upload", bytes.toRequestBody(mime.toMediaType())).build()
            val request = Request.Builder().url(server.trimEnd('/') + "/api/ocr").post(body).build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}: $raw")
                JSONObject(raw).optString("text").ifBlank { raw }
            }
        }
}