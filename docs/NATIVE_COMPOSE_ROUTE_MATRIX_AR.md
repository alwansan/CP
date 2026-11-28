# مصفوفة تكافؤ Native Compose — 2026-11-28
مرشح المصدر `6d6511c22b6e80be6c26e6a05d6cef265d5cbcff`، [QA التاريخي 46155351614](https://github.com/alwansan/CP/actions/runs/46155351614)، [QA المقارنة الجديد 46160436779](https://github.com/alwansan/CP/actions/runs/46160436779). الحالة تخص التطبيق الموقّع الفعلي، لا نموذج compose-lab المستقل. **لا مسار قديم معطّل.**

| المسار | الحالة الحالية | الدليل/البوابة التالية |
|---|---|---|
| الرئيسية | قديم فعّال؛ دخول Compose للتنزيلات مثبت | offline؛ شريط RTL الفعلي يضع البحث وسطاً لكن الحساب قبل التنزيلات؛ نقل dock، بانر ومجموعات وأكمل المشاهدة من بيانات صناعية، حالات فراغ/تحميل/خطأ، اختبار الرجوع والتمرير |
| الأقسام | قديم فعّال؛ تنقل offline مصور | نقل/اختبار أقسام وقوائم ممتلئة، عرض الكل والعودة |
| البحث | قديم فعّال؛ إدخال وفتح فلاتر تاريخياً | نتائج صناعية، فلاتر/صفحات/حفظ حالة وعودة؛ لا نجاح خدمة حية |
| التفاصيل | لم يتحقق التكافؤ | عمل/مواسم/حلقات واختيار الجودة وتفاصيل مصطنعة؛ لا بيانات إنتاج |
| التنزيل المتعدد | لم يتحقق التكافؤ | اختيار/مجلد/جودة وتفويض المحرك الأصلي، عدم تكرار الطلبات |
| التنزيلات | Compose فعّال للقراءة مع رجوع؛ القديم فعّال؛ الاختبارات التاريخية للصنف والضغط ناجحة | QA 46160436779 فشل حفظ 3 عناوين وتغيرت بصمة حقول البيانات؛ 25% والتعارض ظاهران، 75% والإغلاق لم يصلهما. QA 46160937819 تشخيصي على نفس المرشح؛ ثم الاستئناف والحذف والفتح والمجموعات/الترتيب والتحديد حسب قدرة المالك، توقف الرسم والتحديث عند تعطيل القديم |
| الحساب | قديم فعّال؛ قائمة وواجهة تعديل محلية مصورة | حفظ الحساب والنسخ/التصدير/الاستيراد والإشعارات والقوائم؛ لا عمليات تدميرية بلا fixture |
| الإعدادات | قديم فعّال؛ صفحات مصورة | تكافؤ التفضيلات والمظهر Eco/الحركات والتخزين والترجمة/سرعة وعدد التنزيلات |
| المشغل/النظام | لم يتحقق التكافؤ | مسارات المشغل الأصلي وحالة الحلقة والترجمة وCast والإذن وdeep link؛ اختبار الرجوع/الاستعادة |

الاختبار على API35 x86_64 offline ليس اختبار هاتف. نموذج ComposeLab يملك خمس وجهات مع RTL وsaveable state لكن بياناته داخلية اصطناعية؛ لا يحسب ضمن المسارات الفعلية. لا ترقية حالة مسار أو تعطيل القديم دون دليل وظيفي وقياس حمل متكافئ ومسار رجوع. قياس الأداء دون تصوير شاشة ومع مقارنة نفس المهمة، وتحقق من :nativeui ومن المالك. تبقى بوابة المحوّل الأصلي ARM64 والهاتف المادي مفتوحة.

آخر تحديث: [الدليل الفاشل](https://github.com/alwansan/CP/actions/runs/46160436779/artifacts/15269595610) و[التشخيص](https://github.com/alwansan/CP/actions/runs/46160937819). تبقى بوابة التنزيلات مفتوحة.

## تحديث 103
التنزيلات: [QA 46162084888](https://github.com/alwansan/CP/actions/runs/46162084888) أثبت التقدم والتعارض وإغلاق polling 11.5s والتنظيف على المرشح السابق، لكنه فشل حفظ العناوين؛ فقدانها في Room قبل Compose. [إصلاح mapper](https://github.com/alwansan/CP/commit/04f8388357c68863c5206c20d902e04117c8b19c) بانتظار [بناء المرشح](https://github.com/alwansan/CP/actions/runs/46162585748) وQA المطابق. لا تغيير في حالة المسارات الأخرى أو تعطيل القديم.

## تحديث 104
المرشح الجديد المثبت `04f8388357c68863c5206c20d902e04117c8b19c` / SHA256 APK `1ab52a4086b39f120f8ce257775172b32e31f8491862c8b6b1bcb09e79d9c829`، [البناء 46162585748](https://github.com/alwansan/CP/actions/runs/46162585748) success وART mapper 8 حالات ناجحة؛ renderer [46162585713](https://github.com/alwansan/CP/actions/runs/46162585713) attempt 1 فشل بسبب نافذة system ANR، attempt 2 in_progress. [مقارنة القائمتين 46163976068](https://github.com/alwansan/CP/actions/runs/46163976068) و[visual 46163976023](https://github.com/alwansan/CP/actions/runs/46163976023) على QA `a3a137bfaface818f7a00a2f40254ca04e2e0fbb` in_progress. لا ترقية حالة التنزيلات أو المسارات التسعة ولا تعطيل القديم؛ نتائج المقارنة الفعلية والوظائف والRTL وARM64 والهاتف مفتوحة. راجع [جلسة 104](../memory/sessions/2026-11-28_cp-dl-exact-title-candidate-qa-104.md).

## تحديث 105
التنزيلات: **تكافؤ القراءة والعناوين على fixture ممتلئ متحقق** على 04f8388357c68863c5206c20d902e04117c8b19c / [46163976068](https://github.com/alwansan/CP/actions/runs/46163976068)، artifact 15270343997 راجعناه فعلياً: 4/4 عناوين في كل لقطة، 25→75 تلقائياً، ثبات الحقول المقاسة لكل قيمة، conflict/missing/transport-only، إغلاق بلا polling 11500ms وتنظيف. renderer [46162585713](https://github.com/alwansan/CP/actions/runs/46162585713) attempt 2 pass. إدارة الأفعال/المجموعات **غير متحققة**: [QA سطح الإدارة 46164908255](https://github.com/alwansan/CP/actions/runs/46164908255) in_progress، فتح وإلغاء فقط. visual/performance [46163976023](https://github.com/alwansan/CP/actions/runs/46163976023) success capture؛ emulator janky 93.4%، ليس بوابة أداء نهائية. بقية المسارات القديمة لا تزال فعالة؛ مصفوفة التسعة وRTL وARM64 والهاتف مفتوحة. [جلسة 105](../memory/sessions/2026-11-28_cp-dl-title-parity-management-surface-105.md).

## تحديث 106
قراءة العناوين على المرشح 04f8388357c68863c5206c20d902e04117c8b19c ما زالت متحققة. QA إدارة القديم: 46164908255 failure optional update sheet قبل fixture، 46165596030 failure عند selector اتجاه الفرز (actual popup خمس معايير وarrow labels مرصودة؛ العناوين 4/4 وثبات digest/cleanup)، [46165930730](https://github.com/alwansan/CP/actions/runs/46165930730) إعادة بعد تصحيح exact labels in_progress. طبقة قراءة المجموعات الجديدة [ce08d3f3f3bc7eb5c606e16c6c97f6dd63694142](https://github.com/alwansan/CP/commit/ce08d3f3f3bc7eb5c606e16c6c97f6dd63694142) JVM 88 assertions pass، ART/IPC/Compose group page والمجموعات mutations لم تتحقق. لا تعطيل القديم. [جلسة 106](../memory/sessions/2026-11-28_cp-dl-owner-group-read-106.md).

## تحديث 107
سطح إدارة القديم فتح/إلغاء مثبت بالـtree والفيديو [46165930730](https://github.com/alwansan/CP/actions/runs/46165930730)؛ لقطتا items/sort ثابتتان stale، لا mutation. قارئ المجموعة ART مثبت على ce08d3f3f3bc7eb5c606e16c6c97f6dd63694142 / [46165819893](https://github.com/alwansan/CP/actions/runs/46165819893)، APK f060a2fbe72b965c177c5db4eff940270b4c4248e2aca84b5d7a248f3b83d839. ربط read-only tabs/IPC على [25337cd4c10ae94d4292f54a4af420c0d3b2d134](https://github.com/alwansan/CP/commit/25337cd4c10ae94d4292f54a4af420c0d3b2d134) JVM 225+88 pass؛ Android/UI/IPC gates in_progress. دقة آخر session close تتطلب live log. لا تكافؤ أعضاء المجموعة أو mutations أو pause/retry/open/delete بعد؛ RTL/dock/routes/ARM64/phone مفتوحة. [جلسة 107](../memory/sessions/2026-11-28_cp-dl-group-ipc-compose-107.md).

## تحديث 108
IPC group Android pass على 25337cd4c10ae94d4292f54a4af420c0d3b2d134؛ renderer/startup/lab pass. owner UI attempt 1 [46167551989](https://github.com/alwansan/CP/actions/runs/46167551989) failure system ANR قبل group، attempt2 جارٍ. [QA 79474d8e89f1fad3b8a3bf29b2af98e706a47c11](https://github.com/alwansan/CP/commit/79474d8e89f1fad3b8a3bf29b2af98e706a47c11) compile/identity checks [46169349119](https://github.com/alwansan/CP/actions/runs/46169349119) pass، runtime skipped لعدم lock. لا مقارنة مجموعات populated مثبتة ولا mutation. [جلسة 108](../memory/sessions/2026-11-28_cp-dl-group-parity-qa-108.md).

## تحديث 109
[owner gate attempt2](https://github.com/alwansan/CP/actions/runs/46167551989) success source 25337cd4c10ae94d4292f54a4af420c0d3b2d134، verified APK 757d14c7f2a273908f0814306959e04d5359da92bdef18d1671ce1f2e7081e11؛ group drawing 24+2/empty/return passed. final matching group-close log omitted CPOwnerAuto، remains independent gate. [group parity](https://github.com/alwansan/CP/actions/runs/46170906369) locked exact APK، prepare/identity/build pass؛ [original create baseline](https://github.com/alwansan/CP/actions/runs/46171052028) prepare pass؛ runtime pending. No member navigation/production mutation/old UI disable/ARM64 proof. [جلسة 109](../memory/sessions/2026-11-28_cp-dl-group-candidate-qa-109.md).

## تحديث 110
[legacy create](https://github.com/alwansan/CP/actions/runs/46171052028) pass cancel/blank/one/two duplicate-name distinct IDs and unchanged data؛ [first group parity](https://github.com/alwansan/CP/actions/runs/46170906369) failure before Compose due collapsed legacy tab header; 26 legacy names exact, stable measured data. [corrected parity](https://github.com/alwansan/CP/actions/runs/46171898210) and [original callable transaction contract](https://github.com/alwansan/CP/actions/runs/46172008406) pending runtime. Signed candidate unchanged. No production create/membership/mutations or old UI disable. [جلسة 110](../memory/sessions/2026-11-28_cp-dl-group-create-contract-110.md).

## تحديث 111
[46171898210](https://github.com/alwansan/CP/actions/runs/46171898210) verified 26 legacy names, restored header and exact four Compose items25 with stable measured data; failure on second Compose viewport settling. [46172008406](https://github.com/alwansan/CP/actions/runs/46172008406) failed before transaction because original downloadDao not initialized. [corrected parity](https://github.com/alwansan/CP/actions/runs/46172764007) / [corrected contract](https://github.com/alwansan/CP/actions/runs/46172763976) running same exact candidate. No production mutation or member navigation or old UI disable. [جلسة 111](../memory/sessions/2026-11-28_cp-dl-group-settle-startup-111.md).

## تحديث 112
[Read parity](https://github.com/alwansan/CP/actions/runs/46172764007) pass 26 names/24+2/4 items/25→75/stable digests/two exact close sessions; [callable](https://github.com/alwansan/CP/actions/runs/46172763976) pass nested rollback/overflow/commit. Create core 7cff68d9bc418291aa34d5ceb028c5453d05d54d JVM81 pass; Android pending. No create IPC/UI, membership, other mutations, old UI disable or phone proof. [جلسة 112](../memory/sessions/2026-11-28_cp-dl-group-create-core-112.md).

## تحديث 113
[create core Android](https://github.com/alwansan/CP/actions/runs/46173768669) pass and exact signed candidate e9a5f0282e35ed772167055c1eec03f9ff749b570f93511387bde968e2d53f4a; [IPC/UI code 68466d6e494ec6a872543eba8c541498a077aa1c](https://github.com/alwansan/CP/commit/68466d6e494ec6a872543eba8c541498a077aa1c) explicit group create only, JVM88/821 pass, actual Android gate pending. No member navigation/other mutations/old UI disable/ARM64 or phone proof. [جلسة 113](../memory/sessions/2026-11-28_cp-dl-group-create-ipc-ui-113.md).

## تحديث 114
[actual create IPC/UI](https://github.com/alwansan/CP/actions/runs/46175842828) pass, seven screenshots reviewed, measured same data, exact close 11538ms; signed APK SHA256 3ec00f2f384fd2b227977a47c663f64a18a65e5e18e44aec9d10ed30026d65f6. [lab retry](https://github.com/alwansan/CP/actions/runs/46175842812) pending after real launcher ANR focus failure; [two-emulator creation parity/file witness](https://github.com/alwansan/CP/actions/runs/46178319112) and [actual overflow rollback](https://github.com/alwansan/CP/actions/runs/46178406638) static pass/runtime pending. Original membership navigation source audited; baseline pending. No app source changes, no old UI disable, other mutations/ARM64/phone open. [جلسة 114](../memory/sessions/2026-11-28_cp-dl-create-parity-overflow-114.md).
