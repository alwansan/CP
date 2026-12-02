# جلسة — إلغاء الواجهات القديمة وتثبيت واجهة Compose جديدة (شغل ثقيل) — 2026-12-03

- **origin=chat**؛ session_id `2026-12-03_cp-dl-cancel-old-ui-new-compose-328`؛ الفرع **Native-Compose** فقط (لم نلمس main/Html/CL ولا المحرك ولا البيانات ولا التوقيع).
- **هدف المالك في هذه الجلسة**: تحويل هذه النسخة، إلغاء كل الواجهات القديمة بالكامل وتثبيت واجهات جديدة؛ فصل الثقل (العمليات الثقيلة/التحميل...) عن الواجهة؛ الواجهات الجديدة دائماً خفيفة وسريعة؛ تحديث رسالة الاستعادة باستمرار؛ شغل ثقيل سريع وقوي؛ المالك يختبر على الهاتف؛ **عدم إنتاج APK**؛ الاستمرار حتى إشارة المالك «هاك جرب».

## التنفيذ
أُنشئت وحدة جديدة مستقلة **`app-compose/`** (Kotlin + Jetpack Compose، AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01، minSdk 28 / compileSdk 35، `applicationId=com.cinemana.compose`):

- **`app-compose/core`** وحدة Kotlin/JVM خالصة (بلا Android/Compose):
  - `Models.kt`: `Tab` خمسة RTL (الرئيسية/الأقسام/البحث وسطاً/التنزيلات/الحساب)، `Route` مصفوفة المسارات التسعة، `LoadState`، `MediaCard`/`DownloadCard` نصية منقّحة، `Observation` (`OBSERVED/NO_TRANSPORT_ROW/CONFLICT/STALE/UNAVAILABLE/UNKNOWN`)، `Freshness`. لا معرفات خام/مسارات/روابط/حساب؛ `displayKey` opaque.
  - `OwnerContract.kt`: **فصل الثقل** — `OwnerGateway` قراءة محدودة غير متزامنة (`Attach/ReadPage/Detach`, `PAGE_SIZE=24`, `MAX_PAGE_SIZE=64`, `TIMEOUT_MS=12000`, `generation`+`serial`, `PageTarget FIRST/NEXT/REFRESH`, `OwnerResult Page/Rejected/Timeout/Disconnected`)؛ `EngineCommandGateway` كتابة منفصلة بإقرار `EngineReceipt`، `UNKNOWN` لا يُعامل نجاحاً. لا أمر ثقيل على الواجهة، لا إعادة تشغيل، لا طابور موازٍ، المحرك مصدر الحقيقة منفصل.
  - `ScreenState.kt`: حالة ثابتة + مخفّض نقي `reduce`؛ رفض الجيل القديم/التسلسل الأقدم؛ `stale` يبقي البيانات؛ `mergeByKey` ثابت.
- **`app-compose/app`** تطبيق Android خفيف:
  - `CinemanaComposeApplication` بلا عمل ثقيل؛ `MainActivity` فقط.
  - عملية **`:engine`** `EngineOwnerService` (nonexported، خاملة) — كل العمليات الثقيلة هناك لا على main.
  - Compose RTL؛ ثيم **CP-DL** Obsidian `#090A0D`/panel `#17191E`/ivory `#F8F4EE`/coral `#FF856C`، **Eco افتراضي**، حركة محدودة، **لا blur**؛ **نص `onBackground` واضح فوق الداكن** (درس تباين الجلسة 101)؛ `WindowInsets.safeDrawing`.
  - تنقل NavHost خمسة تبويبات + مسارات متداخلة؛ **لا شاشة قديمة، لا WebView**.
  - `LazyColumn` مفاتيح ثابتة `displayKey` + `contentType`، حفظ تمرير، تحميل تدريجي، حالات فراغ/تحميل/خطأ/stale صادقة.
  - `OwnerViewModel` على `Dispatchers.Default`، `withTimeout`, طلب واحد فعّال، إلغاء عند `onCleared`، لا انتظار main؛ `EmptyOwnerGateway` وضع مستقل بصدق (فارغ) بلا لمس محرك.
- **`app-compose/README_AR.md`** + **`app-compose/INTEGRATION_AR.md`**: لا إنتاج APK؛ الدمج مع الأصلي لاحقاً بنفس الحزمة `com.cinemana.pro` ونفس التوقيع، `:nativeui` منفصل، Application خفيف، `RealOwnerService`، DEX معزول `cpui_`، بلا تعطيل قديم قبل التكافؤ+ART+الضغط؛ المحرك/PATCH274/B1b3-12/3 slots/Lease115/البيانات محفوظة؛ لا تدّعى انعدام تنافس فيزيائي.

## التحقق (أدلة فعلية)
بيئة محلية: Termux aarch64 + Android SDK 35 + Gradle 8.14.3 + aapt2 aarch64 (`-Pandroid.aapt2FromMavenOverride`).
- `gradle :core:test` → **BUILD SUCCESSFUL؛ tests=11 failures=0 skipped=0** (`ScreenStateTest`).
- `gradle :app:compileDebugKotlin` → **BUILD SUCCESSFUL**.
- `gradle :app:processDebugResources` → **BUILD SUCCESSFUL**.
- `gradle :core:test :app:compileDebugKotlin` → **BUILD SUCCESSFUL**.
- مسح لا-واجهات-قديمة: لا `webview`/`smali`/`com.shabakaty` في الكود (المطابقات في التعليقات فقط).

## ما لم يُثبت
- لا دمج same-package، لا ربط `OwnerGateway` الحقيقي بالمالك الأصلي، لا بيانات إنتاج، لا أوامر محرك.
- لا ART، لا ضغط 452/3x86، لا قياس إطارات، لا اختبار هاتف ARM64، لا تكافؤ كامل للمسارات التسعة، لا RTL على جهاز.
- **لا إنتاج APK**، لا تعديل المحرك/البيانات/التوقيع، لا تعديل Html/CL/main.

## الخطوة التالية
دمج same-package `:nativeui` باستخدام `patches/native-compose-*`؛ ربط `OwnerGateway` بـ`RealOwnerService` قراءة-فقط؛ تكافؤ المسارات التسعة؛ بوابات ART+الضغط+التوقيع؛ ثم المالك يختبر على هاتف ARM64 حتى «هاك جرب». تُحدَّث RESTORE/MEMORY/PLAN/ISSUES/STATE.
## تحديث (خطوة ثانية) — 2026-12-03
- `RealOwnerServiceGateway` يربط `OwnerGateway` بـ`cp.realowner.RealOwnerService` قراءة-فقط (Messenger خلفي، ATTACH/READ/DETACH، generation+serial+timeout، fail-closed، تحليل محدود PAGE→MediaCard، observation per-row، لا محرك/Room/مسارات/كتابة). `MediaCard.observation` + عرض صادق. مُترجم؛ 11/0.
- `app-compose/integration/cancel_old_interfaces.py`: scratch للأصل `com.cinemana.pro`، إلغاء 12 واجهة قديمة، حفظ 79 مكوّن محرك + Application، factory=NativeGateFactory، واجهة جديدة وحيدة `:nativeui`+LAUNCHER؛ الأصل بلا تعديل؛ لا APK. commit 1028eb77...
- لا بناء APK/ART/ضغط/هاتف؛ لا دمج app-compose DEX فعلي same-package بعد؛ لا «هاك جرب».
## تحديث (خطوة ثالثة/رابعة) — 2026-12-03
- `build_scratch_combined.py` scratch same-package combined: cancel 12 + app-compose Compose DEX + cp.nativegate DEX + **zero_duplicate_class_verified=true (17644+180, overlap=0)** + no_old_screen_refs + engine_data_signing_unchanged + no_apk_produced; original source tree untouched. commits 645a7d82/07142330/d57d709f...
- **غير مُثبت:** مخرج scratch ليس مُبنى؛ لا androidx مُلحق/R8/موارد cpui_/توقيع/APK؛ لا ART/الضغط/RTL/هاتف ARM64/وقت تشغيل؛ لا «هاك جرب».
- **معوق:** التحقق الكامل + ART + الاختبار على الهاتف يتطلب بناء scratch APK + تشغيل (متعارض مع «لا إنتاج APK») و/أو منك البناء/التوقيع + «هاك جرب». لا إنتاج APK مُسلَّم.
