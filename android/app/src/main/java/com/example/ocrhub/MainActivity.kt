package com.example.ocrhub

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val repo by lazy { OcrRepository(this) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var server by remember { mutableStateOf("http://10.0.2.2:3000") }
                var provider by remember { mutableStateOf("mistral") }
                var model by remember { mutableStateOf("PaddlePaddle/PaddleOCR-VL") }
                var selectedName by remember { mutableStateOf("لم يتم اختيار ملف") }
                var result by remember { mutableStateOf("") }
                var status by remember { mutableStateOf("اختر ملف PDF أو صورة للبدء") }
                var busy by remember { mutableStateOf(false) }
                var uri by remember { mutableStateOf<Uri?>(null) }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
                    uri = picked
                    selectedName = picked?.lastPathSegment ?: "ملف محدد"
                    status = if (picked != null) "تم اختيار الملف" else "لم يتم اختيار ملف"
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("OCR Hub", style = MaterialTheme.typography.headlineLarge)
                    Text("استخراج النصوص من الكتب والصور وملفات PDF")
                    OutlinedTextField(server, { server = it }, label = { Text("عنوان Backend") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text("محرك OCR", style = MaterialTheme.typography.titleMedium)
                    listOf("mistral", "huggingface").forEach { item ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = provider == item, onClick = { provider = item })
                            Text(if (item == "mistral") "Mistral OCR" else "Hugging Face")
                        }
                    }
                    OutlinedTextField(model, { model = it }, label = { Text("Model ID (لـ Hugging Face)") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }, modifier = Modifier.fillMaxWidth()) { Text("اختيار PDF أو صورة") }
                    Text(selectedName)
                    Button(enabled = uri != null && !busy, onClick = {
                        val chosen = uri ?: return@Button
                        busy = true
                        status = "جارٍ إرسال الملف..."
                        lifecycleScope.launch {
                            try {
                                result = repo.extract(server.trim(), provider, model.trim(), chosen)
                                status = "اكتمل استخراج النص"
                            } catch (e: Exception) {
                                status = "فشل الطلب: ${e.message ?: "خطأ غير معروف"}"
                            } finally { busy = false }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ العمل..." else "استخراج النص") }
                    Text(status, color = MaterialTheme.colorScheme.primary)
                    if (result.isNotBlank()) {
                        Text("النص المستخرج", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(result, {}, modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp), readOnly = true)
                    }
                    Text("تنبيه: أدخل عنوان خادمك. لا تضع مفاتيح API في التطبيق.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}