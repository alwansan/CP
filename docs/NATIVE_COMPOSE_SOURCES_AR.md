# مراجع اختيارية: واجهات سينمانا
هذه مصادر للاستلهام والمقارنة وليست وصفة ملزمة. يمكن البحث عن بدائل. لا يُستورد كود أو أصل أو خط دون توثيق الأصل والتحقق من الرخصة. لا تحتوي الصفحة على سجلات المستخدم الخام أو تفريغات المحادثات.

## التطبيق ومسار UI
- [خطة Native Compose في المستودع](NATIVE_COMPOSE_MASTER_AR.md)، [مصفوفة وظيفية من خطة HTML التاريخية](HTML_MASTER_PLAN_AR.md)، [الحركة والانتقالات في المختبر السابق](HTML_MOTION_SYSTEM_AR.md)، [أعمال فصل الواجهة](HTML_UI_ISOLATION_AR.md). خذ نية UX والسلوك، لا WebView أو تعليمات الكتابة في الفروع القديمة.
- [CL: مرجع مرئي للواجهة القديمة](https://github.com/alwansan/CL/blob/3dab429299ebb6c2c4390c7743761219677236d5/%D9%88%D8%AC%D9%87%D8%A7%D8%AA%20%D8%B3%D9%8A%D9%86%D9%85%D8%A7%D9%86%D8%A7.pdf) و[CL: السجلات المرجعية](https://github.com/alwansan/CL). PDF من 232 صفحة مصورة تعرض عناصر inspector ومسارات واجهة حقيقية، لا مخطط Compose ولا إثبات تغطية كل المسارات. الرئيسية تقريباً 1–29، البحث 115–162، تفاصيل 163–191، مواسم وحلقات 192–232. لا تحفظ سجلات غير منقحة أو بيانات أصحابها هنا.
- [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile) لفهم الحركة، الضغط المطول والعودة، أنماط أكمل المشاهدة، تخصيص الـdock. استلهام، لا استيراد أو نسخ تلقائي.

## QA على Android
- [فرع QA المعزول](https://github.com/alwansan/CP/tree/qa/visual-smoke-45879366577).
- [المسار البصري السابق](https://github.com/alwansan/CP/actions/runs/46154102626)، [تشغيل الـvisual/performance المثبت](https://github.com/alwansan/CP/actions/runs/46155351614)، [ملف الـworkflow المثبت](https://github.com/alwansan/CP/blob/7ddbcf371374d6fda1f63fd5a1a5003a16af7261/.github/workflows/android-visual-qa.yml).
- استخدم التقرير الفعلي، لا فقط حالة النجاح. المحاكي يعمل offline/API 35/x86_64؛ لا يثبت خدمة الإنتاج أو أداء هاتف. الـartifact قد ينتهي، لذا ثبّت مصدر evidence/run وSHA وخلاصة قابلة لإعادة التشغيل دون رفع أسرار.

## Liquid Glass
- [Apple: المبدأ البصري](https://www.apple.com/newsroom/2025/06/apple-introduces-a-delightful-and-elegant-new-software-design/) و[Motion The Agency](https://www.motiontheagency.com/blog/apple-liquid-glass-design) و[Setproduct](https://www.setproduct.com/blog/liquid-glass-design-explained-a-practical-guide).
- [Liquid Glass Design Gallery](https://liquidglassdesign.com/)، [Dribbble](https://dribbble.com/search/liquid-glass)، [Liqui](https://liqui.design/)، [UI Layouts](https://www.ui-layouts.com/components/liquid-glass). نماذج بصرية/ويب، ليست تبعيات Compose.
- عينات قدمها المالك: [Figma plugin](https://www.figma.com/community/plugin/1514769156504171663/liquid-glass-ui) و[Figma example](https://www.figma.com/community/file/1532382036345480633/apple-ios-26-liquid-glass-by-junii-designs). لم تُثبت الإضافة ولم يُفترض شيء عن الترخيص.
- [Android AGSL وCompose](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl)، [Android RenderEffect](https://developer.android.com/guide/topics/renderscript/migrate). Blur ~API 31+ وRuntimeShader ~API 33+ مع fallback؛ لا يعني أي منهما عينة backdrop لكل الطبقات تلقائياً.

## مرجع المحرك قبل نقل الواجهات
- [feature/download-stability المثبت](https://github.com/alwansan/CP/tree/c68c0d80722765409f8544d499938a656217967b) و[تقرير h68](https://github.com/alwansan/CP/blob/c68c0d80722765409f8544d499938a656217967b/docs/CP_DL_H68_CLOSURE_AR.md): للقراءة والمقارنة فقط. B1b3-12 خط أساس مقبول وظيفياً بشروط؛ سجّل h68 وجود 452 ملف MKV وثلاث عمليات تحويل متزامنة على الأكثر في الفواصل المرصودة، ولم يفك ترميز الملفات أو يحسب بصماتها. بقيت بقايا الاستعادة E24/E26 وتكرار بعض التحديثات وحالات الإيقاف/الإلغاء والضغط الطويل مفتوحة. احفظ سلوك الخلفية أثناء نقل الواجهة ولا تعتبر أدلة هذه النسخة إثباتاً لمرشح Compose الحالي.
