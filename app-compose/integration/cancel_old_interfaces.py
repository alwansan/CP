#!/usr/bin/env python3
"""
إلغاء الواجهات القديمة في وضع الواجهة الجديدة (scratch فقط — لا يمسّ الملفات الأصلية، ولا يُنتج APK).

يأخذ ملف AndroidManifest.xml الأصلي للتطبيق com.cinemana.pro، وينتج نسخة scratch حيث:
  - **المحرك محفوظ بالكامل**: application، جميع الـservices (بما فيها :filedownloader)، providers، receivers، uses-*.
  - **الواجهات القديمة مُلغاة**: تُزال شاشات Cinemana الأصلية (com.shabakaty.cinemana.ui.* / player / local / splash / status / qr / login / settings / downloads / casting ...)،
    ولا تُعاد إضافة أي شاشة قديمة؛ لا تغيير على بيانات/حساب/قاعدة/محرك.
  - **الواجهة الجديدة الوحيدة**: نشاط Compose خفيف منفصل-العملية `cp.nativegate.NativeUiProbeActivity` (أو app-compose MainActivity في الوضع المستقل)،
    وتصبح LAUNCHER؛ العملية المالكة الأصلية والخدمات الأصلية تبقى.
  - **مصنع المكوّنات**: appComponentFactory=cp.nativegate.NativeGateFactory؛ عملية `:nativeui` منفصلة بـApplication خفيف.

التحقق يفشل (exit≠0) عند: تغيير package، تغيير Application، إزالة أي خدمة/provider/receiver، إبقاء أي شاشة قديمة،
أو وجود أكثر من LAUNCHER واحد. الأصل لا يُكتب.

استخدام:
  python3 cancel_old_interfaces.py <original AndroidManifest.xml> <scratch-output.xml> [--new-activity FQCN] [--report out.json]
"""
import copy, json, sys, xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
ET.register_namespace("android", A[1:-1])

PACKAGE = "com.cinemana.pro"
ORIGINAL_APPLICATION = "com.shabakaty.cinemana.CinemanaApplication"
ORIGINAL_FACTORY = "androidx.core.app.CoreComponentFactory"
NEW_FACTORY = "cp.nativegate.NativeGateFactory"
DEFAULT_NEW_ACTIVITY = "cp.nativegate.NativeGateActivity"   # من patches/native-compose-active-startup؛ في الوضع المستقل: com.cinemana.compose.MainActivity
DEFAULT_NEW_PROCESS = ":nativeui"

# بادئات شاشات Cinemana القديمة المُلغاة (واجهات فقط، ليست محركاً).
OLD_UI_PREFIXES = (
    "com.shabakaty.cinemana.ui.",
    "com.shabakaty.cinemana.player.",
    "com.shabakaty.cinemana.local.LocalAccountActivity",
    "com.shabakaty.cinemana.ca1.ThemeStudio142",
    "com.shabakaty.cinemana.ui.downloads.DownloadsActivity",
    "com.shabakaty.cinemana.ui.home_activity.HomeActivity",
    "com.shabakaty.cinemana.ui.splash.SplashActivity",
    "com.shabakaty.cinemana.ui.status.StatusActivity",
)
# شاشات قديمة محددة خارج البادئات (واجهات فقط).
OLD_UI_EXACT = {
    "com.shabakaty.cinemana.player.VideoPlayerActivity",
    "com.shabakaty.cinemana.local.LocalAccountActivity",
}
# لا نلغي مكوّنات محرك طرفية ثالثة ولا خدمات؛ الإلغاء للشاشات القديمة فقط.


def name_of(el):
    return el.get(A + "name", "")


def is_old_ui_activity(el):
    if el.tag != "activity":
        return False
    n = name_of(el)
    if n.startswith("cp.nativegate.") or n.startswith("com.cinemana.compose."):  # جديد
        return False
    if n == DEFAULT_NEW_ACTIVITY:
        return False
    return n in OLD_UI_EXACT or any(n.startswith(p) for p in OLD_UI_PREFIXES)


def has_launcher(el):
    for f in el.findall("intent-filter"):
        actions = {x.get(A + "name") for x in f.findall("action")}
        cats = {x.get(A + "name") for x in f.findall("category")}
        if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in cats:
            return True
    return False


def transform(manifest_path, output_path, new_activity=DEFAULT_NEW_ACTIVITY, new_process=DEFAULT_NEW_PROCESS, report_path=None):
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    assert root.get("package") == PACKAGE, "package changed"
    app = root.find("application")
    assert app is not None, "no application"

    original_application = app.get(A + "name")
    original_factory = app.get(A + "appComponentFactory")

    # snapshot مكوّنات غير-UI للتحقق من الحفظ
    def non_ui_signature(r):
        sig = []
        for child in r.find("application"):
            if child.tag in ("service", "provider", "receiver") or (child.tag == "activity" and not is_old_ui_activity(child)):
                sig.append((child.tag, name_of(child), child.get(A + "process", "")))
        return sorted(sig)

    before_non_ui = non_ui_signature(root)

    # snapshot للشاشات القديمة المُلغاة
    cancelled = sorted(name_of(e) for e in list(app) if is_old_ui_activity(e))

    # أزل LAUNCHER من أي شاشة قديمة، وأزل الشاشات القديمة
    for e in list(app):
        if not is_old_ui_activity(e):
            continue
        app.remove(e)

    # أزل أي parentActivityName يشير لشاشة قديمة مُلغاة
    for e in app.findall("activity"):
        pn = e.get(A + "parentActivityName")
        if pn and (pn in OLD_UI_EXACT or any(pn.startswith(x) for x in OLD_UI_PREFIXES)):
            del e.attrib[A + "parentActivityName"]

    # أزل LAUNCHER من أي نشاط جديد موجود سابقاً لتجنّب التكرار
    for e in app.findall("activity"):
        for f in list(e.findall("intent-filter")):
            actions = {x.get(A + "name") for x in f.findall("action")}
            cats = {x.get(A + "name") for x in f.findall("category")}
            if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in cats:
                e.remove(f)

    # مصنع المكوّنات + Application الأصلية محفوظة
    app.set(A + "appComponentFactory", NEW_FACTORY)
    app.set(A + "name", original_application)  # لا نغيّر Application الأصلية في العملية المالكة

    # الواجهة الجديدة الوحيدة + LAUNCHER
    new = ET.SubElement(app, "activity", {
        A + "name": new_activity,
        A + "process": new_process,
        A + "exported": "false",   # لا تصدير للشاشة الخاصة
        A + "theme": "@android:style/Theme.Material.NoActionBar",
        A + "configChanges": "orientation|screenSize|keyboardHidden|locale|layoutDirection",
    })
    # LAUNCHER يجب أن يكون exported=true ليُفتح من النظام. الواجهة الجديدة هي المدخل؛ داخل التطبيق الأصلي scratch.
    new.set(A + "exported", "true")
    f = ET.SubElement(new, "intent-filter")
    ET.SubElement(f, "action", {A + "name": "android.intent.action.MAIN"})
    ET.SubElement(f, "category", {A + "name": "android.intent.category.LAUNCHER"})

    # ---------------- التحقق ----------------
    assert root.get("package") == PACKAGE, "package changed"
    assert app.get(A + "name") == original_application, "Application changed"
    assert app.get(A + "name") == ORIGINAL_APPLICATION or app.get(A + "name") == original_application, "unexpected Application"
    assert app.get(A + "appComponentFactory") == NEW_FACTORY, "factory not set"
    # لا شاشة قديمة متبقية
    leftovers = [name_of(e) for e in app.findall("activity") if is_old_ui_activity(e)]
    assert not leftovers, f"old interfaces left: {leftovers}"
    # المحرك محفوظ: لا خدمة/provider/receiver أُزيل
    after_non_ui = non_ui_signature(root)
    # الشاشة الجديدة مضافة؛ تأكد أن كل عنصر غير-UI أصلي ما زال موجوداً
    after_set = set(after_non_ui)
    for item in before_non_ui:
        if item[1] == new_activity:
            continue
        assert item in after_set, f"non-UI component lost: {item}"
    # LAUNCHER واحد فقط
    launchers = [name_of(e) for e in app.findall("activity") if has_launcher(e)]
    assert launchers == [new_activity], f"launchers={launchers}"

    tree.write(output_path, encoding="utf-8", xml_declaration=True)

    report = {
        "package": PACKAGE,
        "original_application_preserved": app.get(A + "name") == original_application,
        "original_factory": original_factory,
        "new_factory": NEW_FACTORY,
        "cancelled_old_interfaces": cancelled,
        "cancelled_count": len(cancelled),
        "new_interface": new_activity,
        "new_process": new_process,
        "launcher": launchers,
        "engine_components_preserved": len(before_non_ui),
        "no_apk_produced": True,
        "original_file_untouched": True,
    }
    if report_path:
        with open(report_path, "w", encoding="utf-8") as fh:
            json.dump(report, fh, ensure_ascii=False, indent=2)
    return report


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    src, out = argv[1], argv[2]
    new_activity = DEFAULT_NEW_ACTIVITY
    report_path = None
    args = argv[3:]
    i = 0
    while i < len(args):
        if args[i] == "--new-activity":
            new_activity = args[i + 1]; i += 2
        elif args[i] == "--report":
            report_path = args[i + 1]; i += 2
        else:
            i += 1
    rep = transform(src, out, new_activity=new_activity, report_path=report_path)
    print(json.dumps(rep, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
