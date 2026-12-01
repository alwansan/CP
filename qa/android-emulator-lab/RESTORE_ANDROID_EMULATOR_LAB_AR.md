# استعادة مختبر Android المستقل — CP-DL
دفعة 001 | 2026-11-30 | تفويض علي | الحالة: BLOCKED_BEFORE_GUEST، التدقيق التاريخي مكتمل فقط.

## الحدود والاستعادة
- الكتابة فقط في qa/android-emulator-lab وفي مسار ملفات المختبر المماثل. لا دمج ولا تعديل Native-Compose أو qa/visual-smoke-45879366577 أو main أو المراجع. لا بناء/توقيع/تثبيت APK (حتى اصطناعي) أو تشغيل مساعد ARTEMIS أو Remote ADB أو هاتف أو شراء أو إعادة تفعيل مراجع أو تجاوز حماية.
- اخترنا main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37 كقاعدة عزل: له workflow واحد build-apk.yml مقيد بدفع main ومسارات المنتج، ولا حاجة لوراثة workflows Compose. لا نضيف workflow قابل للتشغيل الآن. كل تغيير خاص بالمختبر فقط.
- HEAD عند فحصين قبل الكتابة: Native-Compose 74921eb8f04a496ca647dda4d3324c8d894cf97f؛ QA 485b8c3e0fc1fb1399b5f7836163124910474186؛ main أعلاه؛ فرع المختبر غير موجود حينها. استعلامات Actions لكل من queued/in_progress/requested/waiting/pending أعادت total_count=0 لكل حالة. لا يثبت هذا خلو جهاز فعلي. أعد الفحص الحي قبل كل كتابة أو إطلاق جديد؛ لا تفترض ثبات الرؤوس. لا تلغِ تشغيل المسار الآخر.
- لا تعِد CP 46479976889 (job 142064341534، macos-26، فشل cold boot or PM deadline expired، أثر 15407289362 sha256:3b9fe94742878c4b68b4bdc57e67289d4667acc351426dfeb1a4b29510df1a81) أو 46458590022 (job 142011503607، macos-15، أبلغ READY لكن الوظيفة فشلت، أثر 15400874331 sha256:6b3c9d2914f617273f57d4f4070c83a92bf10e188b2d95c74960ff6677cb3f8d؛ نجاح compile ليس تأهيلاً). لا تمديد مهل أو تعطيل خدمات.
- لم يشغّل المختبر أي Actions جديدة أو ضيف أو APK في هذه الدفعة؛ لا تكلفة CI جديدة. لا نتيجة Android حية ولا صور من CP ولا تأهيل واجهات.

## مرجعان فقط — قراءة
RAFT رأس مطابق 0a6bb013d5c8948dd0e5fa205f95449352fbf388: https://github.com/alwansan/raf/tree/0a6bb013d5c8948dd0e5fa205f95449352fbf388
Run 46239750746 فشل إجمالاً؛ سبع وظائف x86 نجحت، ARM job 141273643726 فشل لغياب /dev/kvm. GLES job 141273643603: https://github.com/alwansan/raf/actions/runs/46239750746/job/141273643603 ، artifact 15301572556. Ubuntu 24.04 image 20261122.23.1، emulator 37.3.10.0 build 16970787، API35 google_apis x86_64، fingerprint google/sdk_gphone64_x86_64/emu64xa:15/AE3A.240806.043/12960925:userdebug/dev-keys. KVM 12 usable، boot_completed=1، تثبيت fixture اصطناعي وGLES passed فقط. qa/smoke.sh blob eed9fe49b1069f329ec5375f01bbeaa83b2c9a86 قد يستخدم sudo setfacl عند غياب الصلاحية؛ لا يسجل حالة KVM قبل الشرط، لذا غياب أثر sudo في log لا يثبت عدم تعديل الصلاحيات.
BLACK رأس مطابق aad5ce01735836df3758865b2278b6007e109943: https://github.com/alwansan/BO/tree/aad5ce01735836df3758865b2278b6007e109943
Stock run 46353825327، مصدر 718af6c0ccae2d9fdaae22002e77ed28f8fd730d، job 141633163566: https://github.com/alwansan/BO/actions/runs/46353825327/job/141633163566 ، artifact 15347189468. فعلياً ubuntu-26.04 image 20261122.9.1 (ubuntu-latest)، KVM 12 بعد sudo chgrp/chmod صراحة؛ ضيفان x86_64، 55.189 و51.164 ثانية، Settings قبل/بعد capture في aggregate، صور غير متجانسة ببصمات 79993bb1774d6f55241afed7525ed9d843206ecc38895a07ac9c4055c991b946 و9a5a0ee80100f3bc88111620f2092d66a8a8c6bfc52e01ffb8c3e209d30d2e21. ليس الخام نفسه؛ ZIP يحتوي aggregate.json فقط ولا يثبت غياب overlays/ANR/crash أو ثبات طويل. heartbeat shell لا يثبت frame continuity؛ Vulkan/ARM عبر libndk_translation.so ليس native ARM. لم يثبت PM health المتكرر المطلوب لـ CP.
ARM feasibility run 46356071421، مصدر 7c1abd71972800389291f4778f952ae3eb25897e، job 141640339544: https://github.com/alwansan/BO/actions/runs/46356071421/job/141640339544 ، artifact 15347653691. نجاح المنسق؛ host aarch64 ELF arithmetic true، missing_kvm_device، لا emulator ولا ADB/SDK tools، androidGuest.attempted=false. لا إثبات Android ARM64.
الترخيص: LICENSE في جذر كل مرجع أعاد 404؛ شجرة RAFT بلا LICENSE/NOTICE/COPYING ظاهر، BLACK لديه تراخيص لأجزاء أخرى (coop/engine_lab ومواد/خطوط)، لا ترخيص مثبت لمجلد المختبر كله. لم ننقل شيفرة/أصول/صور أو APK أو SDK منهما؛ فقط حقائق القياس والروابط والبصمات ومنهجية مستقلة. استخدم SDK الرسمي وفق ترخيصه المعتمد، دون إعادة توزيع أو قبول غير مصرح.

## تدقيق قابل للإعادة دون إقلاع
نزّل ZIPs الثلاثة الأصلية من Actions بأسماء github-actions-artifact-15301572556.zip وgithub-actions-artifact-15347189468.zip وgithub-actions-artifact-15347653691.zip إلى مجلد منفصل، ثم:
```sh
python3 qa/android-emulator-lab/verify_reference.py /path/to/zip-directory
```
السكربت مستقل، بلا شبكة، يرفض ZIP المفقود أو المعدل، يتحقق من بصمات كل archive وCRC ومحتوى الدليل، لا يستخرج الملفات. شُغّل فعلياً محلياً على ZIPs الثلاثة؛ النتيجة reference-result.json. اختباران سلبيان في نسخ مؤقتة: إضافة بايت واحد رُفضت بسبب digest mismatch؛ حذف ZIP رُفض. SHA256 للسكربت 5ad605cec6db6cc865a4edda6f0876837e6705f927c1d79dc09ec535aff9f116. لا يعني نجاحه جاهزية CP.

## المرشح المختلف وشروط السماح
GitHub standard ubuntu-24.04 x86_64، مستودع CP عام؛ 4 vCPU/16 GB، آلة جديدة لكل job غير single-CPU، مجاني: https://docs.github.com/en/actions/reference/runners/github-hosted-runners . دعم KVM الرسمي يتطلب إعداد صلاحية runner في الحالات المعتادة: https://github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-available/ ؛ Android يتطلب وصول المستخدم: https://developer.android.com/studio/run/emulator-acceleration . تاريخ RAFT لا يثبت access قبل التعديل وBLACK عدّل الصلاحيات. لذلك BLOCKED_BEFORE_GUEST؛ لا نستعمل sudo أو chmod/chgrp/setfacl/usermod/udev ولا حيلة التفاف أو TCG ولا مضيفاً مدفوعاً. ARM مسدود في المرجعين؛ لا نستنتج استحالة عامة.
المرشح baseline: ubuntu-24.04 (ليس ubuntu-latest)، runner image 20261122.23.1 كمرجع تاريخي لا pin قابل للفرض على hosted runner؛ emulator 37.3.10.0 build 16970787 وAPI35 google_apis x86_64 fingerprint أعلاه كمرجع فقط. SDK platform-tools 37.0.3 مرشح من release image، لا يدّعى أنه قياس CP. لم تثبت package revision/checksums للصورة أو حزمة الأدوات وبيانات ترخيصها؛ يجب تثبيت manifest دقيق قبل تشغيل، وإيقاف على mismatch. إذا تغير runner image يلزم قرار وتوثيق جديد، لا تحديث صامت.

## بروتوكول التأهيل عند زوال العائق — لا يُشغّل الآن
1. تحقق GitHub من رؤوس الفرعين المحميين وفرع المختبر والحالات الخمس؛ نسّق مع مسار الواجهات وسجّل حجزاً واحداً، مع job standard جديد مستقل، بلا self-hosted أو مشاركة. تحقّق من أن المستخدم غير مميز وأن /dev/kvm character device قابل للفتح O_RDWR وKVM_GET_API_VERSION=12، ثم emulator -accel-check exit=0 وKVM usable، وسجّل stat/ACL وid قبل/بعد دون تغيير. لا تشغيل ضيف إذا لم تثبت هذه البوابة مع pin manifest والتكلفة والعزل. لا أي إعداد صلاحيات.
2. Manifest immutable: SHA256 للـ emulator وADB وSDK tools وصورة النظام (package.xml/source.properties وملفات kernel/system/vendor/ramdisk مع هاشات)، build ID، runner label/image/version، OS/kernel/arch، CPU/memory، معرف run/job/attempt، source SHA، AVD config ونسخة أدوات. package selection ليست pin. لا تستبدل نسخاً غير متاحة أو تقبل تراخيص غير معتمدة.
3. ضيف واحد stock، AVD جديد في temp مع user home مستقل، wipe-data/no-snapshot/no-window/no-audio/-accel on وSwiftShader دون تغيير خدمات Android أو timeout سابق؛ حد أولي مقترح 420s من RAFT وهو قرار تصميم لا دليل CP. منفذ console وADB محليان مخصصان مع تحقق عدم استخدامهما، ADB server loopback محلي جديد؛ رفض أي متغير remote ADB، serial واحد قبل كل أمر وبعده، تحقق transport/boot id وABI/fingerprint وPID. لا phone أو adb connect أو جهاز إضافي.
4. boot_completed=1 ليس كافياً؛ PM path android وcom.android.settings، package query، dumpsys activity/window/display، sys.boot_completed عبر فترات ثابتة. افتح فقط Settings stock بطريقة Android الرسمية بلا APK، تحقق resumed activity وfocused visible window/display مع WindowManager، قبل/بعد كل screencap، شاشة فعلية PNG غير فارغة؛ لا تخفِ النظام أو تعدل services. تصميم مقترح: 3 عينات موزعة على 60 ثانية بعد الاستقرار + انتقال Settings/Display Settings؛ اربط كل عينة بالهوية والساعة monotonic/UTC وPM والـ serial.
5. احتفظ بstdout/stderr/exit/status/timestamps لكل أمر، logcat events/crash/main/system، dumpsys activity lastanr، window/display/SurfaceFlinger وscreencap الخام. غياب overlay/crash/ANR ضمن نافذة المراقبة فقط، لا مجرد regex focus أو nonuniform pixels؛ فحص بصري يدوي للصور الأصلية وربط الشاشة بالنافذة المرئية، رفض أي crash/ANR/dialog/overlay أو غموض أو فشل أمر أو عينة. لا تنظيف logs قبل الفحص. لا ARTEMIS في هذه الدفعة؛ خيار بعد الجاهزية فقط بلا تثبيت مساعد أو أدوات عامة أو خروج صور.
6. عند أي فشل احفظ الأدلة الخام الممكنة مع SHA256 manifest وسبب الفشل وresult.json حتى لو لم يقلع، لا إعادة تشغيل؛ أوقف فقط PID/process group وADB server اللذين أنشأهما المختبر وتأكد من تحرير المنافذ وحذف AVD/temp بعد حفظ الأدلة؛ لا kill-all ولا تعطيل خدمات. ارفع فقط أدلة stock المسموح بها إلى artifact بالاحتفاظ المحدود وبدون أسرار؛ لا تنشر صوراً خارجاً. فشل التنظيف يمنع التأهيل. لا تعتبر نجاح المنسق أو الرفع نجاح الضيف.
7. تسليم إلى Compose: لا APK قبل QUALIFIED_STOCK_GUEST مع raw hashes وmanual review والهوية/الإصدارات والتنظيف؛ بعد اتفاق المسارين على APK موقّع بعينه (URL/commit/build run/artifact/sha256/cert fingerprint/ABI وسيناريو محدد) فقط يبدأ اختبار المنتج المنفصل. لا اعتماد للمنتج أو ARM أو الأداء من stock.

## الدفعة التالية
لا تكرر تدقيقاً ناجحاً ولا تطلق أي تشغيل تلقائي. ابحث فقط عن دليل جديد يثبت KVM بدون تعديل صلاحيات على مضيف مجاني مستقل، ثم أعد التحقق الحي وثبّت manifest. إن لم يوجد، يبقى العائق مسجلاً ولا تُمدد مهلة ولا تستخدم طريقاً بديلاً غير مدعوم. حدّث هذه الوثيقة بعد كل دفعة بنتائج التشغيل/عدم التشغيل والبصمات والحدود.

## دفعة 002 — بوابة المضيف فقط (30 نوفمبر 2026)
حالة الضيف تبقى BLOCKED_BEFORE_GUEST. إعادة الفحص قبل الكتابة: نفس رؤوس الدفعة 001، المختبر 27ab42c2d5e17dd64c540c841f3cbe7ca0c51106، الحالات الخمس جميعها صفر، لا تشغيل للفرع، CP عام وغير مؤرشف. 
المصادر الرسمية الجديدة: https://github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-available/ يؤكد دعم التسريع ولكنه يشرح ضرورة تهيئة إذن المستخدم؛ https://developer.android.com/studio/run/emulator-acceleration يحدد بوابة -accel-check؛ https://docs.github.com/en/actions/reference/runners/github-hosted-runners يؤكد standard public مجاني وVM جديدة. لا دليل عام يضمن صلاحية KVM مسبقاً لكل VM. بيئة الأدوات المحلية Linux x86_64 بلا /dev/kvm أو adb/emulator وليست مرشحاً.
قرار هندسي: محاولة قراءة مضيف واحدة محددة الهدف (ليست محاولة إقلاع الضيف، لا إعادة تشغيل قديمة). workflow خاص مقيد بالفرع العام وmarker فريد، run_attempt=1، ubuntu-24.04 القياسي، لا صلاحية كتابة، لا تنزيل SDK أو تثبيت أو sudo أو تعديل صلاحيات أو APK أو ADB أو VM. فحص هوية المضيف/المستخدم، تعارض أسماء عمليات، stat/ACL قبل وبعد، O_RDWR على KVM وKVM_GET_API_VERSION فقط، ثم -version و-accel-check للمحاكي المثبت مسبقاً إن وجد. لا تعدّل marker ولا تعِد run. تُحفظ النتيجة الخام في log مع SHA256؛ لا صور أو آثار ضيف. ليس فحص SDK كاملاً ولا pin للصورة/AVD ولا دليل جاهزية مضيف آخر.
اختبرنا محلّياً 8 ضوابط اصطناعية لقبول/رفض صيغة accel-check وحالة رفض الهوية المحلية. hash السكربت المختبر f961c945dd006301df44107663c8a5e78daf1493da269f8c99e0aa323edea97b، Git blob 8c753c075ef27db1147350f695720775d84896ed. لا نتائج Android حية. النتيجة الحية لفحص المضيف فقط تُضاف بعد قراءة سجل job وعدم تكرار التشغيل.

### إغلاق فحص المضيف 002 — نتيجة فعلية لا تُعاد
Run [46506379163](https://github.com/alwansan/CP/actions/runs/46506379163/job/142157624185)، job 142157624185، attempt 1، source 1c08de72e07fb857277148b56e045e0852eedca2، completed/failure (20:27:50Z–20:28:00Z يوم 2026-11-30). تطابق SHA256 للسكربت عند التشغيل. مضيف standard GitHub-hosted Ubuntu 24.04.5 LTS x64، image 20261122.23.1، kernel 7.0.0-1020-azure، Azure westus2. فحص العمليات لم يجد emulator/adb/qemu. UID/EUID 1001، groups [4,100,117,999,1001]. /dev/kvm character device موجود، uid=0 gid=993 mode=0660، ACL غائب؛ فتح O_RDWR فشل PermissionError errno 13؛ snapshot قبل/بعد متطابق بما فيه ctime وACL. لم يصل إلى ioctl أو emulator -version/-accel-check؛ لا VM أو AVD أو ADB أو APK أو تعديل إذن أو خدمة. إغلاق job ناجح بالتنظيف العادي؛ الفحص نفسه فشل كما يجب. 
الدليل: host-report-46506379163.json مستخرج حرفياً من stdout (بلا timestamps الغلاف)، SHA256 bc7995f2b8b6a6f5aa42e716b590bd071262eacc840dfff89b498a70a69876b9 مطابق لخط HOST_REPORT_SHA256 ومحسوب مستقلاً محلياً؛ تحقق باستخدام sha256sum. سجل job الأصلي هو المصدر. لا artifact إضافي ولا صور. لا تكلفة compute جديدة على standard public وفق GitHub؛ لا استدعاء مدفوع. 
هذا دليل مانع مباشر على مضيف CP المحدد وليس حكماً على كل Linux أو GitHub. لا تحاول إعادة run 46506379163، لا تعدّل marker host-probe-once-002.json، لا تبدل label إلى ubuntu-latest/ARM عشوائياً، لا تفتح KVM بـsudo أو تغيير مجموعات/ACL/udev أو TCG. لا تحتاج إلى إعادة هذا الفحص عند Continue. البوابة تبقى BLOCKED_BEFORE_GUEST، ومرشح Ubuntu 24.04 على هذا الإعداد مسدود بشرط عدم تعديل الصلاحية. لا pin manifest أو صحة PM أو واجهة/صور أو تأهيل ARM. 
قبل أي خطوة جديدة تحقق الحي من الرؤوس الخمسة/الحالات والتنسيق. الخطوة التالية فقط دليل جديد لمضيف مجاني مستقل ومدعوم يتيح KVM مسبقاً دون تعديل صلاحيات وبلا حساب/تسجيل أو تكلفة غير مأذونين؛ الوثائق العامة لمزود آخر لا تثبت حساباً أو رصيداً أو جاهزية. إن لم يثبت، توقف وحدث الاستعادة. لا APK قبل التأهيل المنفصل واتفاق البصمة. فروع الواجهات للقراءة فقط.

## دفعة 003 — تفويض جديد محدد (1 ديسمبر 2026)
يستثني التفويض الحي الجديد فقط ACL فردية مؤقتة على /dev/kvm للمستخدم غير الجذر في VM GitHub standard Ubuntu 24.04 لمستودع CP العام، لمرة واحدة، ولا يلغي بقية الحظر. 002 وmarker القديم مغلقان. فحص قبل الكتابة: qa/android-emulator-lab 5c354d336d2fef48ed54b48db9cc4ab7f27dc800؛ Native-Compose 043ec4a49b9446ca3368fc96cfbf3d0667a35e4a؛ qa/visual-smoke-45879366577 15e4fc39792686d1441e6071f40603dff628a7b9؛ main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37؛ الحالات الخمس صفر. RAFT 0a6bb013d5c8948dd0e5fa205f95449352fbf388، BLACK aad5ce01735836df3758865b2278b6007e109943 للقراءة فقط.
مصادر: https://docs.github.com/en/actions/reference/runners/github-hosted-runners (VM مجانية جديدة وsudo إداري)؛ https://github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-available/ (KVM مدعوم؛ لا نستخدم chmod 0666 العام)؛ https://manpages.ubuntu.com/manpages/noble/man1/getfacl.1.html وhttps://man7.org/linux/man-pages/man1/setfacl.1.html (ACL مستخدم محدد واستعادة ACL)؛ https://docs.kernel.org/virt/kvm/api.html (KVM_GET_API_VERSION وKVM_CREATE_VM فارغة بلا vCPU أو ذاكرة)؛ https://developer.android.com/studio/run/emulator-acceleration . قائمة https://github.com/actions/runner-images/blob/ubuntu24/20261122.23/images/ubuntu/Ubuntu2404-Readme.md تسرد acl 2.3.2-1build1.1 وplatform-tools 37.0.3، ولا تسرد emulator أو system image؛ لا manifest immutable مثبت أو ترخيص حزمة صورة النظام. لذلك تجربة 003 بوابة ACL/تسريع للمضيف لا ضيف Android؛ لا تنزيل أو قبول ترخيص أو APK. يجرد ملفات SDK المثبتة ويحسب بصماتها. لا يثبت -accel-check إلا إذا وجد المحاكي فعلياً؛ KVM_CREATE_VM الفارغة ليست إقلاعاً أو تنفيذ ضيف.
ملفات 003: workflow مقيد بفرع وmarker جديد وparent محدد وattempt 1 (لا rerun ولا إعادة marker)، سكربت مستقل يستعمل snapshot من 002 دون تعديلها. يرفض أي ACL مسبقة/تغيير هوية أو اختلاف runner image أو تعارض عملية، ويثبت رفض EACCES قبل المنح. يضيف named UID فقط وmask مساوية group rw، بلا udev أو chmod عام أو تغيير مجموعة. يغلق FD للمضيف وVM الفارغة، يستعيد ACL الأساسية في finally ويتحقق من inode/mode/owner/group/ACL ومن EACCES بعد التنظيف؛ ctime متوقع التغير فلا يدعى تطابقه. لا تغيير لجهاز المستخدم أو مزود أو تكلفة. السجل JSON وبصمة SHA256. الحالة عند نشر الالتزام: لم يثبت أي نتيجة بعد؛ اقرأ سجل التجربة الواحدة وحدث الاستعادة دون تكرار تشغيلها.

### إغلاق 003 — نجاح KVM الفردي فقط، Android غير مؤهل
التشغيل الواحد [46552140825/job 142317931694](https://github.com/alwansan/CP/actions/runs/46552140825/job/142317931694)، attempt=1، completed/success، مصدر 8727824d27ea720952bf153b43cee2314d63d80f. 2026-12-01 01:17:26Z–01:17:36Z. المضيف GitHub-hosted standard Ubuntu 24.04.5 LTS x64 image 20261122.23.1، AWS us-east-1 (مضيف جديد من نفس GitHub لا مزود مختار جديد)، kernel 7.0.0-1018-aws. UID/EUID 1001/1001، gid 1001، groups [4,100,116,999,1001]، لا تعارض emulator/adb/qemu. ACL package 2.3.2-1build1.1. /dev/kvm character device uid 0 gid 993 mode 0660 inode 633، رفض O_RDWR errno 13 قبل المنح. --test دون تعديل ثم sudo setfacl named UID 1001 rw فقط؛ قناع rw مطابق لمجموعة الأصل وother ---، لم تتغير الهوية أو الملكية أو mode. فتح O_RDWR من غير الجذر، KVM_GET_API_VERSION=12 وKVM_CREATE_VM فارغة بلا vCPU ولا ذاكرة نجح؛ أغلق المقبضين، sudo setfacl --set-file=- أعاد ACL الأصلية، raw ACL xattr absent وEACCES errno 13 مجدداً؛ cleanup_verified=true. ctime تغير فعلاً ولا يدعى تطابقه. لا امتياز دائم أو عام، لا تعديل جهاز علي أو خدمة أو مجموعة/udev. هذا إثبات قابلية فتح KVM وإنشاء VM فارغة على هذا المضيف فقط، لا تشغيل تعليمات ضيف أو اختبار Android Emulator.
العائق الجديد مثبت: /usr/local/lib/android/sdk لا يحتوي emulator/emulator أو metadata الخاصة به ولا metadata لصورة android-35/google_apis/x86_64. platform-tools 37.0.3 موجود، adb SHA256 7c8042370cb04ad0f6ead179174d8cc52f119ffbcafdefe6db9a4db49b731f95، package.xml 20fa4e517eb13cfe477dc1c93b9dd65fc8a1e08fa3184594f078f77ea309243d، source.properties 360a713f5700c3a1b2d5bbb8ed01c6d1ade768c3f7971df668b7234c057561a9. -accel-check NOT_RUN_NO_PREINSTALLED_EMULATOR؛ لا manifest immutable أو ترخيص مثبت للصورة، لا تنزيل/تثبيت، لا ADB server أو AVD أو APK أو Android guest أو PM أو نافذة/ANR/overlay أو صور، ولا تأهيل منتج. الحالة KVM_ACL_HOST_PASS_ANDROID_BLOCKED؛ cp_guest_qualified=false. تحذير checkout Node20 deprecated/forced Node24؛ لا إعادة تشغيل لأجله.
الدليل الخام: kvm-acl-report-46552140825.json مستخرج حرفياً من stdout دون timestamps الغلاف، SHA256 ac3047cc57e296215285fa395efe71bb8ef14a4f63f811f8906c203e4dd0e86e مطابق لعلامة ACL_REPORT_SHA256 ومحقق مستقلاً بخوارزمية SHA-256 اجتازت known-answer abc. سكربت 003 SHA256 33720e944ac86b23714933b3f1cb75b825a80140b8fb9cbc229b43f798508146 مطابق لسجل التشغيل؛ AST parse نجح داخل job. سجل Actions الأصلي مرجع المصدر، لا artifact إضافي. 002 وmarker 002 ثابتان، marker 003 استُهلك ولا يعدّل أو يعاد إطلاقه. لا استخدام مدفوع للـ standard public وفق GitHub.
فحص قبل توثيق الإغلاق: مختبر 8727824d27ea720952bf153b43cee2314d63d80f، Native-Compose 043ec4a49b9446ca3368fc96cfbf3d0667a35e4a، QA 15e4fc39792686d1441e6071f40603dff628a7b9، main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37؛ queued/in_progress/requested/waiting/pending = 0/0/0/0/0. لا كتابة خارج المختبر. **توقف**: استُهلك التفويض الخاص بالتجربة الواحدة. لا محاولة جديدة أو rerun أو تغيير marker أو APK. أي تجربة ضيف لاحقة تتطلب تفويضاً جديداً، manifest رسمي ثابت بمراجعات وبصمات وحقوق استخدام، وتنسيقاً وإعادة فحص حية؛ لا يزول قيد الضيف بمجرد نجاح KVM. يمكن لمسار الواجهات قراءة هذا الدليل ولا يحق له اعتباره تأهيلاً.

## دفعة 004 — بيان الحزم المرشح، توثيق فقط (1 ديسمبر 2026)
الحالة DOCUMENTATION_ONLY_BLOCKED_NOT_ADMITTED؛ 003 مغلقة KVM_ACL_HOST_PASS_ANDROID_BLOCKED، لا إعادة تجربة أو marker أو صلاحيات. [البيان المرشح وشروط القبول والإيقاف](GUEST_PACKAGE_ADMISSION_004_AR.md) و[JSON غير تنفيذي](guest-package-candidate-004.json) هما مرجع 004 الأحدث، null يعني مجهولاً لا pass. قرأنا أرشيف Google https://developer.android.com/frame/studio/emulator_archive_b2d05b849998f038a092bd31436ad966734f354ddd64c956793785dc7087d5a4.frame، أثبت Linux x64 stable 37.3.10 بتاريخ 2026-11-19 build 16970787، emulator-linux_x64-16970787.zip، 350068887 bytes وSHA-256 a4405349d8a9c52136ab7861e5331dc40e85574bd91cb8889a298a2ff4c52e26، منشورة رسمياً لا تحقق bytes. Google README المثبت https://github.com/google/android-emulator-container-scripts/blob/0aa7b0dc0556a8fa1827bf5c8a2f2a04e5301fb6/README.md#obtaining-system-image--emulator-urls يثبت رابط صورة system-images;android-35;google_apis;x86_64 r09 https://dl.google.com/android/repository/sys-img/google_apis/x86_64-35_r09.zip؛ build AE3A.240806.043/fingerprint من RAFT التاريخي. [سجل RAFT](https://github.com/alwansan/raf/actions/runs/46239750746/job/141273643603) يثبت اسم الأرشيف و37.3.10.0 وlibpulse0 amd64 1:16.1+dfsg1-2ubuntu10.1 ثم الإقلاع. حجم/بصمة ZIP الصورة ونوعها وربط الترخيص لا تزال مجهولة؛ metadata sys-img2-1/2/3 غير قابلة للقراءة بالأداة. لا CIPD أو Play أو ps16k أو fixture كبديل. شروط Google https://developer.android.com/studio/terms وترخيص الحزمة يجب أن يراجعها ويقبلها المخوّل وفق التفويض؛ لم نقبل أي شروط أو نحمّل حزم. ADB 37.0.3 ببصمات ملفات CP003 في JSON، لا بصمة أرشيف ولا تأكيد لمضيف لاحق. فحص المشغّل/ELF/loader والمكتبات (libpulse0) read-only فقط بعد تفويض مستقل وحزم موثقة؛ توقف إذا نقصت، لا تثبيت. شروط clean guest/ADB واحد/PM/window/ANR/raw/cleanup في البيان، لم تنفذ. لا تأهيل.
فحص قبل إنشاء التوثيق: Lab 8094ef9626a610fdd2af40ce09e78fccd26d0d84؛ Native-Compose 3b498842b54fb723993c9d6780cf59702651ac90؛ QA d9c48d1c4b85d9abe5f74460f540f46ad19d9a97؛ main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37؛ RAFT 0a6bb013d5c8948dd0e5fa205f95449352fbf388؛ BLACK aad5ce01735836df3758865b2278b6007e109943؛ الحالات الخمس صفر. فحص ملفات workflows الثلاثة في رأس المختبر: build-apk دفع main فقط أو dispatch؛ 002/003 marker محدد. هذا الالتزام ثلاثة ملفات توثيق فقط بلا trigger أو marker. لا Actions أو تشغيل أو تنزيل/تثبيت أو APK أو ACL أو تغيير لأي فرع آخر. سجل CP327 المثبت يؤكد عائق نقل Git؛ لم نستخدم مدخلات CP328 ولا مضيفاً، ولم نعدل فرع الواجهات؛ إن كان CP328 يتوقع الرأس السابق للمختبر فعليه إعادة تحقق HEAD والتأكد من فرق وثائق 004 فقط، لا تحديث تلقائي لإثباته. لا نستنتج خلو جلسات خارجية من Actions صفر. بعد النشر تحقق من الرؤوس والحالات وعدم وجود run جديد. توقف حتى ظهور دليل رسمي جديد للحجم والبصمة والترخيص وتفويض جديد مستقل وتجهيز كامل قابل للتحقق. لا إعادة 003.

## ملحق 004 — r09: دليل مشتق مؤيد (1 ديسمبر 2026)
راجع [بيان القبول، الملحق](GUEST_PACKAGE_ADMISSION_004_AR.md) و[JSON](guest-package-candidate-004.json) عند system_image.derived_candidate_match. https://github.com/NixOS/nixpkgs/blob/3af254a22c07ab3f86e0ecedaf415ce3c49344b2/pkgs/development/mobile/androidenv/repo.json#L10369-L10415 وhttps://github.com/NixOS/nixpkgs/blob/3af254a22c07ab3f86e0ecedaf415ce3c49344b2/pkgs/development/mobile/androidenv/update.rb وhttps://github.com/holtdroid/holtdroid-redroid/blob/d85b0bed8385b2d721c0558d26a8fada9eef5e24/versions/15.env: تحقق من Git blob 7a6bdf8e0f9d1ff2b6b534fb14d06cc79899abcc لمسار Google APIs الصحيح x86_64 API35 r09، 1738815903 bytes، SHA-1 0103e6dab21290c4b9d16550a3ce99476f884eef، android-sdk-license، extension 13، emulator min 33.1.24؛ سجل Holtdroid يطابق الاسم وSHA-1 فقط. المولد يقرأ XML ويحتفظ بالسجلات القديمة، فلا يعد هذا استجابة ناشر مباشرة أو تحقق bytes أو استحقاق ترخيص. لا إعادة XML أو تغيير source. القيم المرشحة مستقلة؛ تظل حقول الناشر والاستحقاق null/false كما في 004، ولا تغيير في missing_gates أو DOCUMENTATION_ONLY_BLOCKED_NOT_ADMITTED. لا قبول شروط أو تنزيل/تثبيت أو تشغيل Actions/Android أو KVM؛ لا تكرار 003. يلزم دليل ناشر مباشر وحقوق/قبول مخول وتفويض مستقل وتحقيق الحزم والمضيف والضيف والأدلة والتنظيف قبل أي تأهيل.
الرؤوس قبل التوثيق: Lab ecaacc6a8487ab420f342bb9ee23e96b8c0844b4؛ Native-Compose b67a113ba91ca71c03947d5c62f93f8bcde38979؛ QA 4c816cb71c467ef8f7543dc999a8f637366ad13f؛ main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37؛ RAFT 0a6bb013d5c8948dd0e5fa205f95449352fbf388؛ BLACK aad5ce01735836df3758865b2278b6007e109943؛ الحالات الخمس 0/0/0/0/0. workflows الثلاثة ثابتة بالبصمات، لا تغيير في triggers أو markers؛ فقط وثائق 004 الثلاث، تحقق عدم إطلاق workflow بعد النشر. لا تعديل في المسارات الأخرى. عند استئناف الواجهات يجب التحقق من رأس المختبر الجديد إن كان القديم مثبتاً. التوثيق لا يفتح بوابة التجربة.

## إغلاق 005 — PUBLISHER_METADATA_MATCH_ONLY (1 ديسمبر 2026)
[سجل 005](https://github.com/alwansan/CP/actions/runs/46584221019/job/142426020789) attempt 1، source ba725740663ec3c0c9c7016e19a2532964d778af، job 142426020789، completed/success. تحقق CP005_REPORT الوحيد: GET واحد من https://dl.google.com/android/repository/sys-img/google_apis/sys-img2-3.xml، HTTP 200، UTC 2026-12-01T05:36:48.367062+00:00–2026-12-01T05:36:48.465104+00:00، XML 240650 bytes، SHA-256 f46a7c36aba029eba520189f731901a95c8f423bc446d16c326bf351efd8855e للاستجابة فقط. GitHub standard Ubuntu24.04 x64 image 20261122.23.1، artifacts=0، لا XML خام محفوظ أو إعادة حساب مستقل له، لا ZIP/SDK/KVM/Android. r09 system-images;android-35;google_apis;x86_64 الحجم 1738815903، type=sha1، SHA-1 0103e6dab21290c4b9d16550a3ce99476f884eef، android-sdk-license وتعريف موجود (لا نص محفوظ)، extension 13/base-extension true/min emulator 33.1.24. تحقق metadata من الناشر يغلق فجوة 004؛ JSON يثبتها منفصلة عن archive_bytes_verified=false وsha256=null وحقوق/قبول غير مثبتة وguest_qualified=false. المصدر المشتق محفوظ كتاريخ. 005 و003 تفويضهما مستهلك، لا إعادة أو marker تعديل. **NOT_ADMITTED**.
[خطة الخطوة التالية للمراجعة](GUEST_PACKAGE_ADMISSION_004_AR.md#إغلاق-005--مطابقة-بيانات-الناشر-فقط-1-ديسمبر-2026): A دليل المالك/المخول لقبول الشروط فعلاً ومراجعة نطاق الحزم وCI والحقوق؛ لا قبول نيابة عنه، ولا نشر بيانات حساسة. B بعد إذن جديد للتحقق من أرشيفين فقط، مطابقة الحجم وSHA-1 الرسمية للصورة وSHA-256 المحاكي، حساب SHA-256 محلي للصورة بعد التطابق وتثبيتها بصفة محلية، لا extraction كامل/تثبيت/إقلاع/رفع/كاش، توقف عند اختلاف أو عدم تفويض أو عدم كفاية SHA-1 وفق قرار المالك. C قبل ضيف مستقل لاحق تحقق البايتات/manifest/حقوق ومشغل/closure (libpulse0) وnon-root KVM/accel-check، أي نقص يمنع launch؛ لا تغيير ACL أو التثبيت بلا تفويض مستقل؛ لا APK قبل تأهيل stock. هذه خطة لا تنفيذ، حالة DOCUMENTATION_ONLY_BLOCKED_NOT_ADMITTED كما هي.

فحص قبل توثيق إغلاق 005: Lab ba725740663ec3c0c9c7016e19a2532964d778af؛ Native-Compose b67a113ba91ca71c03947d5c62f93f8bcde38979؛ QA 4c816cb71c467ef8f7543dc999a8f637366ad13f؛ main ce5ea5796fde91207e9e9bc1d6e75b7800a4af37؛ RAFT 0a6bb013d5c8948dd0e5fa205f95449352fbf388؛ BLACK 7a4b347524760e6e6f00c7cb3cfcaef6f3a75235 (تقدم مستقل عن رأس 004/005 السابق؛ قراءة فقط). queued/in_progress/requested/waiting/pending=0/0/0/0/0. workflows الأربعة ثابتة بالبصمات: build-apk main أو dispatch؛ 002/003/005 path marker حصري. ثلاثة ملفات توثيق/JSON فقط؛ لا marker/workflow أو run جديد أو مساس بالواجهات. قبل تحديث ref يُراجع فرق الالتزام وحالة الفروع والحالات الخمس، وبعده تُفحص الرؤوس وغياب run جديد. لا إعادة 005. لا تنزيل أو تثبيت أو قبول شروط أو تعديل ACL/KVM أو Actions/Android/APK أثناء التوثيق. توقف بانتظار مراجعة دليل الحقوق والتفويض الجديد المحدد لـB.

## دفعة 008 — تثبيت إغلاق البديل 007 (1 ديسمبر 2026)

الحالة: NOT_ADMITTED. دفعة توثيق فقط، لا تأهيل ولا تفويض تنفيذ.

### المسار البديل: Cuttlefish / AOSP-only

007 مغلقة بحالة CLOSED_NO_ADMITTED_ALTERNATIVE. لا تكرر البحث أو تجربة Cuttlefish أو custom AVD دون دليل جديد يحقق شرط إعادة الفتح.

المراجع:

- متطلبات Cuttlefish الرسمية: https://source.android.com/docs/devices/cuttlefish/get-started
- مصدر تجهيز المضيف: https://github.com/google/android-cuttlefish
- مصدر البناء: https://ci.android.com/
- جرد Ubuntu 24.04 image 20261122.23.1:
https://github.com/actions/runner-images/blob/ubuntu24/20261122.23/images/ubuntu/Ubuntu2404-Readme.md
- Git blob للجرد: 695c232c4d7884d69b6d0c48fc56fffbba7d499a.
- تقرير 003 المثبت:
https://github.com/alwansan/CP/blob/3d98b36067c50b51b66ce576804d42caaacda075/qa/android-emulator-lab/kvm-acl-report-46552140825.json
- المصدر التنفيذي التاريخي 003:
https://github.com/alwansan/CP/actions/runs/46552140825/job/142317931694

جرد المضيف لا يثبت تجهيز Cuttlefish أو وجود زوج حزم جاهز. أثبتت 003 رفض KVM قبل المنح وبعد استعادة ACL، ونجاح VM فارغة أثناء التفويض المؤقت المستهلك فقط. لا يجوز نقل هذه النتيجة إلى مضيف جديد أو اعتبارها إثبات إقلاع.

أول شرط مفقود: AUTHORIZED_PRECONFIGURED_HOST.

شرط إعادة فتح البديل: ظهور دليل قائم على مضيف مجاني ومصرح للمشروع باستخدامه ومجهز مسبقاً، مع وصول KVM للمستخدم دون تعديل صلاحيات، وحزمة cvd-host_package.tar.gz وصورة AOSP-only من البناء نفسه، وتطابق الهوية والبصمات والمنشأ وحقوق استعمال جميع المكونات. لا تكفي تراخيص AOSP العامة وحدها لإثبات حق استعمال الحزم الثنائية أو المضيف.

غياب أي شرط يبقي البديل مغلقاً. لا تنزيل أو تثبيت أو تعديل مجموعات أو ACL أو إعادة إقلاع أو تشغيل.

### المسار الأصلي: Google APIs r09

مسار مستقل ومعلق؛ لا يفتحه إغلاق Cuttlefish.

005 مغلقة PUBLISHER_METADATA_MATCH_ONLY:
https://github.com/alwansan/CP/actions/runs/46584221019/job/142426020789

أثبتت metadata الرسمية فقط، دون تحقق بايتات ZIP أو الحقوق أو الضيف. 006 تقرير اختبار قرار اصطناعي محلي، وليس إذناً أو تحقق حزمة أو تأهيلاً، ولم تتوفر في 007 أدلة التنفيذ الأصلية للتحقق المستقل من أعداده وبصماته. لا تكرر 005 أو 006.

المرجع المثبت للحزم:
https://github.com/alwansan/CP/blob/3d98b36067c50b51b66ce576804d42caaacda075/qa/android-emulator-lab/guest-package-candidate-004.json

شرط إعادة فتح المسار الأصلي: إثبات الحقوق وقبول الشروط فعلياً من المخوّل، وشمول الحزم وبيئة CI، واعتماد سياسة SHA-1 للصورة، ثم تفويض جديد محدد للتحقق من الأرشيفين فقط. لا تثبيت أو تشغيل ضيف في مرحلة تحقق الأرشيف. تأهيل المضيف والضيف يحتاج أدلة وتفويضاً مستقلاً لاحقاً.

### حدود الاستعادة

لا إعادة 003/005/006/007 بلا دليل جديد. لا اعتبار قراءة الوثائق أو metadata أو النجاح الاصطناعي إثباتاً للجاهزية.

execution_authorized=false
guest_qualified=false
admission_status=NOT_ADMITTED

قبل أي كتابة لاحقة: تحقق من الرؤوس الحية والحالات الخمس وعزل المشغلات وعدم تداخل الواجهات. لا تغيير Native-Compose أو QA. أي تحديث توثيقي يجب أن يقتصر على وثيقة الاستعادة، دون marker أو workflow جديد.

## دفعة 011 — تثبيت خلاصتي 009 و010

009 مغلقة CLOSED_HISTORICAL_LOG_ORDER_AUDIT، و010 مغلقة CLOSED_LOG_OBSERVABILITY_AUDIT. لا إعادة التدقيق دون دليل جديد.

### أدلة ترتيب الجاهزية

- CP295: https://github.com/alwansan/CP/actions/runs/46479976889/job/142064341534
- سجل التنفيذ: 79 فحص جهاز، 69 استدعاء boot_completed، صفر استدعاءات PM أثناء حلقة الإقلاع، وصفر عينات استقرار. السطر 458 يثبت انتهاء المهلة، والأسطر 475–481 تثبت الفشل وغياب العينات.
- CP296 يحسم أن القراءات الـ69 أعادت exit=0 وقيمة فارغة، وأن فحص PM لم يُبلَغ. لا تخلط جاهزية خدمة PM الداخلية باجتياز فحص PM المطلوب.
- CP289: https://github.com/alwansan/CP/actions/runs/46458590022/job/142011503607
- READY في السطر 1901، ثم فشل الوظيفة في 1929. CP291 توثق اجتياز PM قبل READY، لكنها تثبت أيضاً ست صور محجوبة بنافذة System UI وثلاثة انهيارات Bluetooth رغم lastanr الخالي.

القاعدة: READY_IS_NOT_GUEST_HEALTH. اكتمال الإقلاع وPM لا يكفي دون إثبات استقرار النافذة وصحة النظام ضمن مدة الرصد.

### قابلية تشخيص الرفض

CP289 attempt1:
https://github.com/alwansan/CP/actions/runs/46458590022/job/141990084742

الأسطر 1898–1901: HVF ناجح وADB بدأ ثم exit=1 دون READY أو سبب تشخيصي صريح. CP290 وثقت انهيار Bluetooth قبل التثبيت من الأثر الأصلي. لا يُعاد فحصه.

مصدر شرط الرفض:
https://github.com/alwansan/CP/blob/9819bdadbf94f66dc44b065fc5862d8cf2beed2f/qa/cp289-compose/boot-and-test.sh#L145-L148

Git blob: 3c9b11ecd4ef4934ffd68c3a93749454b073ba49.

القاعدة: UNCLASSIFIED_FAILURE_MUST_REMAIN_BLOCKED. نقص التشخيص لا يسمح بتجاوز شرط الرفض. أي تصميم مستقبلي مصرح به يسجل مرحلة الرفض وسببها ومرجع الدليل الخام دون تخفيف البوابات.

### مراجع منع التكرار

CP290/291/296 محفوظة في memory/sessions عند الالتزام 72b82f12a9373a5c235660c0c14bad8b23966646، بالبصمات التالية على الترتيب:

- 2ad3547257e1a97edb26565900dcdb61d4d03508
- 26f0aa6894585322f51bdf5660fb7db2938e917e
- 176833c416d78b1f077128a5f2ec627547c7bda4

لا إعادة تشغيل أو تمديد مهلة أو تعديل خدمات النظام. لا إعادة 003/005/006/007/008/009/010. شروط إعادة فتح مساري Google r09 وCuttlefish تبقى كما في 008.

execution_authorized=false
guest_qualified=false
admission_status=NOT_ADMITTED

## دفعة 014 — إحالة الأداة المحلية المنشورة

012/013 مغلقتان؛ استخدم [classify.py المثبتة](https://github.com/alwansan/CP/blob/48113dbc63817979a50eb2da9a24027c30f290f2/qa/android-emulator-lab/classify.py) (3190 bytes، SHA-256 `ff2e53dd241748d9035e04b80445af5dfc77a17aec73235728cca5cbd158667f`، Git blob `fc569a5a9b5674eb56e2b06f83e46b358f4e518e`). مثال استدعاء محلي من جذر نسخة المستودع، دون شبكة أو بيانات خام مضمّنة: `python3 -I -B qa/android-emulator-lab/classify.py /path/to/local-step.txt 1`؛ المسار افتراضي لملف متاح ومصرح به مسبقاً، والعدد هو رقم أول سطر أصلي ويُستبدل بالقيمة الصحيحة. الأداة تشخّص مقطع تنفيذ مؤطراً من السجلات المحددة وتستبعد نص السكربت المطبوع؛ التصنيفات PRE_PM_FAILURE وREADY_WITH_FAILURE وUNCLASSIFIED_FAILURE وINSUFFICIENT_EVIDENCE ليست تأهيلاً، ولا يثبت صمت stdout صحة الضيف أو سبباً خفياً. `readiness_proven=false` و`execution_authorized=false` و`guest_qualified=false` و`admission_status=NOT_ADMITTED` دائماً. لا إعادة 009–013 أو اختبار 5/5 أو جولة تاريخية بلا مدخل جديد مؤهل، ولا تغيير لبوابات 008.
