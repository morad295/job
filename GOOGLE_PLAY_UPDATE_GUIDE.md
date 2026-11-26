# دليل تحديث التطبيق على Google Play (مرجع ثابت)

> ⚠️ **تنبيه مهم لأي تحديث قادم (لا تغيّر هذه الثوابت):**

- **اسم الحزمة (`applicationId`) الثابت**: `com.aistudio.iraqjobs.mkrqzp`
  - يوجد في `app/build.gradle.kts` داخل `defaultConfig`.
  - **ممنوع تغييره نهائياً** في أي تحديث مستقبلي، لأن تغييره يمنع تحديث التطبيق الحالي على Google Play.
- **الإصدار الحالي**:
  - `versionCode = 1` (يجب زيادته بمقدار +1 في كل تحديث على Google Play: `2`, `3`, ...)
  - `versionName = "1.0"` (يُحدّث مع كل إصدار مثل `"1.1"`, `"1.2"`)
- **التوقيع ومشروع Firebase**:
  - مشروع Firebase المرتبط: `gen-lang-client-0322024825` (مضبوط في `app/google-services.json`)
  - معرّف قاعدة البيانات: `ai-studio-android-5e91a6f8-6340-4889-9be6-b49a55f922bc`
  - بريد الإدارة الأساسي: `azabeaysa79@gmail.com`
- **خطوات كل تحديث جديد على Google Play**:
  1. الإبقاء على `applicationId = "com.aistudio.iraqjobs.mkrqzp"` دون تغيير.
  2. رفع `versionCode` (مثلاً إلى `2`) وتحديث `versionName`.
  3. توقيع ملف الـ AAB بنفس مفتاح التوقيع (`Upload Keystore`).
  4. التأكد من إضافة بصمات **SHA-1** و **SHA-256** الخاصة بـ **Google Play App Signing** داخل إعدادات تطبيق الأندرويد في Firebase Console ليعمل تسجيل الدخول عبر Google في نسخة المتجر.
