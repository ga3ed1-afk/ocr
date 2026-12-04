# OCR Hub — مشروع Android Kotlin

نسخة MVP لتجربة OCR على ملفات PDF والصور. تتضمن واجهة Kotlin وBackend Node.js لمزودي Mistral وHugging Face.

## بناء APK
المستودع يحتوي GitHub Actions workflow. بعد رفع الملفات، افتح Actions وشغّل Build OCR Hub APK أو انتظر تشغيله بعد push. بعد اكتماله نزّل artifact باسم OCR-Hub-debug-apk.

## مهم
هذه نسخة أولية: تعرض النص المستخرج فقط ولا تنشئ EPUB بعد. معالجة PDF في Hugging Face قد تتطلب تحويل الصفحات إلى صور، كما أن توافق النموذج يعتمد على مزود الاستدلال. مفاتيح API تحفظ في Backend فقط ولا ترفع إلى GitHub.
