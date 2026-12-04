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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class OcrModel(val label: String, val provider: String, val id: String)
private val OCR_MODELS = listOf(
    OcrModel("Mistral OCR (PDF وصور)", "mistral", "mistral-ocr-latest"),
    OcrModel("PaddleOCR-VL (Hugging Face)", "huggingface", "PaddlePaddle/PaddleOCR-VL"),
    OcrModel("DeepSeek OCR (Hugging Face)", "huggingface", "deepseek-ai/DeepSeek-OCR"),
    OcrModel("dots.ocr (Hugging Face)", "huggingface", "rednote-hilab/dots.ocr"),
    OcrModel("Nanonets OCR (Hugging Face)", "huggingface", "nanonets/Nanonets-OCR-s")
)

class MainActivity : ComponentActivity() {
    private val repo by lazy { OcrRepository(this) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var server by remember { mutableStateOf("http://10.0.2.2:3000") }
                var model by remember { mutableStateOf(OCR_MODELS[0]) }
                var menuOpen by remember { mutableStateOf(false) }
                var customModel by remember { mutableStateOf("") }
                var selectedName by remember { mutableStateOf("لم يتم اختيار ملف") }
                var result by remember { mutableStateOf("") }
                var status by remember { mutableStateOf("اختر ملف PDF أو صورة للبدء") }
                var busy by remember { mutableStateOf(false) }
                var uri by remember { mutableStateOf<Uri?>(null) }
                var title by remember { mutableStateOf("كتاب مستخرج") }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
                    uri = picked
                    selectedName = picked?.lastPathSegment ?: "ملف محدد"
                    title = selectedName.substringAfterLast('/').substringBeforeLast('.').ifBlank { "كتاب مستخرج" }
                    status = if (picked != null) "تم اختيار الملف" else "لم يتم اختيار ملف"
                }
                val epubSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/epub+zip")) { target ->
                    if (target != null && result.isNotBlank()) {
                        busy = true
                        status = "جارٍ إنشاء ملف EPUB..."
                        lifecycleScope.launch {
                            try {
                                withContext(Dispatchers.IO) { EpubWriter.write(contentResolver, target, title, result) }
                                status = "تم حفظ كتاب EPUB بنجاح"
                            } catch (e: Exception) {
                                status = "تعذر حفظ EPUB: ${e.message ?: "خطأ"}"
                            } finally { busy = false }
                        }
                    }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("OCR Hub", style = MaterialTheme.typography.headlineLarge)
                    Text("حوّل الكتب المصوّرة وملفات PDF إلى نص ثم إلى EPUB")
                    OutlinedTextField(server, { server = it }, label = { Text("عنوان خادم OCR") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text("اختر محرك OCR", style = MaterialTheme.typography.titleMedium)
                    ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = !menuOpen }) {
                        OutlinedTextField(value = model.label, onValueChange = {}, readOnly = true, label = { Text("المحرك / النموذج") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                        ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            OCR_MODELS.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = { model = option; customModel = ""; menuOpen = false })
                            }
                            DropdownMenuItem(text = { Text("نموذج مخصص من Hugging Face") }, onClick = { model = OCR_MODELS[1]; customModel = "اكتب Model ID"; menuOpen = false })
                        }
                    }
                    if (customModel.isNotBlank() || model.provider == "huggingface") {
                        OutlinedTextField(value = customModel.takeUnless { it == "اكتب Model ID" } ?: model.id, onValueChange = { customModel = it }, label = { Text("Hugging Face Model ID") }, modifier = Modifier.fillMaxWidth())
                        Text("يجب أن يكون النموذج متاحاً عبر Hugging Face Inference Providers ويدعم إدخال الصور.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("عنوان الكتاب") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }, modifier = Modifier.fillMaxWidth()) { Text("اختيار PDF أو صورة") }
                    Text(selectedName)
                    Button(enabled = uri != null && !busy, onClick = {
                        val chosen = uri ?: return@Button
                        busy = true
                        result = ""
                        status = "جارٍ تحليل الملف... قد يستغرق ذلك وقتاً حسب عدد الصفحات"
                        val modelId = customModel.takeIf { it.isNotBlank() && it != "اكتب Model ID" } ?: model.id
                        lifecycleScope.launch {
                            try {
                                result = repo.extract(server.trim(), model.provider, modelId, chosen)
                                status = "اكتمل OCR. يمكنك مراجعة النص ثم حفظه EPUB."
                            } catch (e: Exception) {
                                status = "فشل الطلب: ${e.message ?: "خطأ غير معروف"}"
                            } finally { busy = false }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ العمل..." else "ابدأ استخراج النص") }
                    if (result.isNotBlank()) {
                        Text("النص المستخرج", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(value = result, onValueChange = { result = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp), minLines = 8)
                        Button(enabled = !busy, onClick = { epubSaver.launch("${title.ifBlank { "OCR-Book" }}.epub") }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء وحفظ كتاب EPUB") }
                    }
                    Text(status, color = MaterialTheme.colorScheme.primary)
                    Text("تنبيه: مفاتيح API تحفظ في الخادم فقط. بعض نماذج Hugging Face قد تتطلب رصيداً أو مزود استدلال متوافقاً.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}