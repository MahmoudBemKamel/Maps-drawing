# TactPlan — تطبيق Android للمخططات التكتيكية وتحليل الخرائط والمحاكاة

تطبيق **Android أصلي (Native Android Only)** مبني بلغة **Kotlin** و**Jetpack Compose** و**MapLibre Native SDK** و**Room Database**، مصمم بواجهة **Touch-first** للهاتف والتابلت لدعم رسم المخططات الميدانية، تحليل الخرائط، القياسات الجغرافية، المحاكاة، والتعليم (بدءًا من **Android 9 / API 28** حتى **Android 15 / API 35**).

> **تنويه:** التطبيق مخصص لأغراض رسم الخرائط والمحاكاة والتعليم وتحليل البيانات الجغرافية، وليس لتوجيه عمليات قتالية أو استهداف أشخاص أو منشآت حقيقية.

---

## البنية الهندسية للمشروع (MVVM + Clean Architecture)

تم تقسيم المشروع إلى وحدات Gradle مستقلة لضمان الأداء وسهولة الصيانة:

- **`:app`** — نقطة الدخول (`TactPlanApplication`, `MainActivity`, `AppContainer`, Navigation Compose).
- **`:core:model`** — نماذج النطاق الجغرافية والرموز والطبقات والمشاريع والإعدادات (`GeoPoint`, `MapElement`, `MapLayer`, `TacticalProject`, `TacticalSymbol`).
- **`:modules:database`** — قاعدة بيانات **Room** لحفظ المشاريع والطبقات والعناصر والرموز المخصصة محليًا + **DataStore** للإعدادات.
- **`:modules:map`** — محرك الخرائط **MapLibre** مع طبقة رسم جغرافية مستقلة (Overlay) لا تعدل الخريطة الأصلية، والبحث المحلي/الشبكي الاختياري والإحداثيات.
- **`:modules:drawing`** — محرك الرسم باللمس، التبسيط الهندسي (Douglas-Peucker)، الاقتصاص المكاني (Viewport Culling)، أنماط خطوط السيطرة والحركة، ونظام التراجع/الإعادة (`UndoRedoManager`).
- **`:modules:layer`** — إدارة الطبقات (`Borders`, `Lines`, `Areas`, `Symbols`, `Text`, `Notes` + طبقات مخصصة)، الإظهار/الإخفاء، القفل، الشفافية، والترتيب.
- **`:modules:symbol`** — مكتبة الرموز المصنفة (نقاط، وحدات، مركبات، مواقع، منشآت، مراكز قيادة، نقاط مراقبة، مناطق، رموز جغرافية، رموز مخصصة) + محرر الرموز المخصصة (`Symbol Editor`) الداعم للخطوط والدوائر والمستطيلات والأسهم والنصوص ومسارات SVG.
- **`:modules:project`** — حالات استخدام المشاريع، الحفظ التلقائي، النسخ، إعادة التسمية، حفظ باسم، والصور المصغرة.
- **`:modules:measurement`** — حسابات المسافة الجيوديسية (Haversine)، مساحة المضلعات الكروية، الاتجاه والزاوية الأمامية والعكسية، وتحويل الإحداثيات (Decimal / DMS / UTM).
- **`:modules:export`** — الاستيراد والتصدير بصيغ **GeoJSON** و**KML** و**KMZ** و**CSV** و**`.tactmap.json`**، بالإضافة إلى دمج الخريطة والطبقات والرموز في ملفات **PNG / JPG / PDF** عالية الدقة.
- **`:modules:ui`** — واجهة Jetpack Compose Material 3، الشاشة الرئيسية، شريط الأدوات العائم، الأدوات السريعة، لوحات الخصائص والطبقات، الوضع الداكن والفاتح، ودعم الوضع العمودي والأفقي (Landscape).

---

## مراحل التطوير المنفذة

1. **المرحلة الأولى:** هيكل المشروع، محرك MapLibre، عرض الخرائط (جغرافية / أقمار / تضاريس / أوفلاين)، Zoom/Pan/Rotate، البوصلة، مقياس الرسم، والبحث عن الأماكن والإحداثيات.
2. **المرحلة الثانية:** محرك الرسم باللمس (حر، مستقيم، منحني، سهم، دائرة، مستطيل، مضلع، منطقة مظللة، خطوط السيطرة والحركة) ولوحة خصائص العناصر.
3. **المرحلة الثالثة:** مكتبة الرموز المصنفة + محرر الرموز المخصصة (`My Symbols`) مع التحريك والتكبير والتصغير والتدوير وتغيير الخصائص.
4. **المرحلة الرابعة:** نظام الطبقات الكامل، تحديد العناصر، التعديل، التحديد المتعدد وتحريك المجموعة، النسخ والحذف.
5. **المرحلة الخامسة:** حفظ المشاريع محليًا عبر Room Database مع الحفظ التلقائي، حفظ باسم، التكرار، إعادة التسمية، والصور المصغرة.
6. **المرحلة السادسة:** أدوات القياس (المسافة، المساحة، الاتجاه، الإحداثيات)، واستيراد/تصدير GeoJSON وKML وKMZ وPNG وJPG وPDF.
7. **المرحلة السابعة:** تحسين الأداء (Douglas-Peucker + Viewport Culling)، الوضع الداكن/الفاتح/النظام، واجهة Landscape للأجهزة اللوحية والهواتف، والعمل الكامل بدون إنترنت.

---

## طريقة البناء وإنتاج ملف APK

### المتطلبات
- **Android Studio** (إصدار Ladybug أو أحدث) مع **Android SDK Platform 35** و**Build-Tools 35.0.0**.
- **JDK 17** (مضمّن مع Android Studio).
- اتصال إنترنت أول مرة فقط لتحميل حزم Gradle وMapLibre وRoom من Maven Central وGoogle Maven.

### خطوات البناء عبر Android Studio
1. افتح المجلد الجذري للمشروع في **Android Studio**.
2. انتظر اكتمال مزامنة Gradle (`Sync Project with Gradle Files`).
3. من القائمة العلوية اختر:
   - **Build → Build Bundle(s) / APK(s) → Build APK(s)** لإنتاج ملف APK للتثبيت المباشر.
4. ستجد ملف الـ APK الناتج في:
   `app/build/outputs/apk/debug/app-debug.apk`

### خطوات البناء عبر سطر الأوامر (Gradle CLI)
من داخل المجلد الجذري للمشروع (تأكد من وجود `gradle` أو إنشاء wrapper عبر `gradle wrapper --gradle-version 8.9`):

```bash
# تشغيل اختبارات الوحدة المنطقية
./gradlew test

# بناء نسخة Debug APK جاهزة للتثبيت والاختبار
./gradlew :app:assembleDebug

# تثبيت التطبيق مباشرة على هاتف Android متصل عبر USB (ADB)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# بناء نسخة Release APK (تتطلب توقيع Keystore في Android Studio)
./gradlew :app:assembleRelease
```

### البناء التلقائي عبر GitHub Actions
يحتوي المشروع على ملفي Workflows جاهزين داخل `.github/workflows/`:
1. **`.github/workflows/android-ci.yml`**: يعمل تلقائياً عند كل `push` أو `pull_request` على `main`/`master` (أو يدوياً عبر **Run workflow**)، ويقوم بتشغيل اختبارات الوحدة، وفحص `lintDebug`، وبناء `app-debug.apk` ورفعه ضمن **Artifacts** للتنزيل المباشر على الهاتف.
2. **`.github/workflows/android-release.yml`**: يعمل عند دفع وسم إصدار مثل `v1.0.0` (أو يدوياً)، لبناء نسختي Release APK وAAB (مع دعم التوقيع عبر Secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) وإرفاقها في GitHub Releases.
