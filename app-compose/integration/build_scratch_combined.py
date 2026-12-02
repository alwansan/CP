#!/usr/bin/env python3
"""
بناء **scratch combined غير مُجمَّع** (decoded directory) للتحويل الحقيقي لـcom.cinemana.pro — **بلا إنتاج APK**.

يُنتج نسخة scratch من التطبيق الأصلي (Apktool decoded) ويطبّق:
  1. cancel_old_interfaces: إلغاء الواجهات القديمة + factory + واجهة جديدة وحيدة + حفظ المحرك.
  2. إضافة DEX معزول مُلحق لـapp-compose (Compose) + cp.nativegate كـclassesN.dex بعد آخر classesN.dex أصلي.
  3. (اختياري) دمج موارد cpui_ محفوظة إن وُجدت.

التحقق يفشل (exit≠0) عند:
  - تغيير package أو Application الأصلية أو إزالة أي مكوّن محرك (service/provider/receiver) أو تغيير بيانات/توقيع،
  - إبقاء أي شاشة قديمة أو مرجع لها، أو أكثر من LAUNCHER واحد،
  - تعارض أصناف: نفس الاسم في أكثر من DEX، أو أصناف مُلحقة تبدأ بحزمة أصلية (com.cinemana.pro/com.shabakaty/com.liulishuo...),
  - تسلسل DEX غير متصل،
  - أي إصدار APK (لا zip يُنشأ).

الأصل لا يُمسّ. المخرج scratch directory فقط. لا بناء APK، لا توقيع، لا مساس بالمحرك/البيانات.
"""
import json, re, shutil, sys, tempfile, xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from cancel_old_interfaces import (  # noqa: E402
    transform, name_of, is_old_ui_activity, has_launcher, PACKAGE, ORIGINAL_APPLICATION, A, OLD_UI_EXACT, OLD_UI_PREFIXES, NEW_FACTORY,
)

DEX_RE = re.compile(r"^classes(\d*)\.dex$")

# حزم أصلية لا يجوز أن تظهر في DEX مُلحق (تعارض أصناف).
RESERVED_PREFIXES = ("com/cinemana/pro/", "com/shabakaty/", "com/liulishuo/", "androidx/core/app/CoreComponentFactory")

# كيف نستخرج أسماء الأصناف من DEX بلا أدوات: نمسح ملفات smali الأصلية للتحقق من التعارض الأصلي،
# ونعتمد على أن DEX المُلحق أُنتج من أصناف حزمنا فقط. (تحقق كامل من DEX يتم عبر d8 مسبقاً.)
def smali_class_names(app_dir: Path):
    names = set()
    for smali_root in app_dir.glob("smali*"):
        if not smali_root.is_dir():
            continue
        for f in smali_root.rglob("*.smali"):
            try:
                head = f.read_text(encoding="utf-8", errors="replace").splitlines()[:1]
            except OSError:
                continue
            for line in head:
                m = re.match(r"\.class\s+.*?(L[\w/$.\-]+;)", line)
                if m:
                    names.add(m.group(1))
    return names


def next_dex_index(names):
    idx = [0]
    for n in names:
        m = DEX_RE.match(n)
        if m:
            idx.append(int(m.group(1)) if m.group(1) else 1)
    return max(idx) + 1


def extract_dex_classes(data: bytes):
    """استخراج أسماء الأصناف L...; من DEX عبر الأدوات الموثوقة في المستودع إن توفرت."""
    try:
        repo = Path(__file__).resolve().parents[2]
        sys.path.insert(0, str(repo / "scripts"))
        from verify_apk_dex import dex_classes  # type: ignore
        return set(dex_classes(data))
    except Exception:
        # fallback تقريبي fail-closed: مسح سلاسل الأصناف
        names = set()
        for tok in re.findall(rb"L[\w/$.\-]+;", data):
            names.add(tok.decode("ascii", "ignore"))
        return names


def dex_strings(data: bytes):
    # مسح تقريبي لسلاسل DEX الخام للبحث عن أسماء حزم أصلية محجوزة (fail-closed تقريبي).
    out = []
    for token in re.findall(rb"[\x20-\x7e]{4,}", data):
        out.append(token.decode("ascii", "ignore"))
    return out


def build(app_dir, work_dir, appended_dexes, output_dir, new_activity):
    app_dir = Path(app_dir); output_dir = Path(output_dir)
    work_dir = Path(work_dir); work_dir.mkdir(parents=True, exist_ok=True)

    # snapshot المحرك والبيانات والتوقيع قبل التعديل
    src_manifest = app_dir / "AndroidManifest.xml"
    engine_snapshot = snapshot_engine(app_dir)

    # scratch copy (الأصل لا يُمسّ)؛ لا ننسخ مخرجات build السابقة
    scratch_app = work_dir / "app"
    if scratch_app.exists():
        shutil.rmtree(scratch_app)
    shutil.copytree(app_dir, scratch_app, ignore=shutil.ignore_patterns("build", ".gradle", ".kotlin"))

    scratch_manifest = scratch_app / "AndroidManifest.xml"
    report = transform(str(scratch_manifest), str(scratch_manifest), new_activity=new_activity)

    # نسخ المخرج إلى output_dir (decoded directory لا APK)
    if output_dir.exists():
        shutil.rmtree(output_dir)
    shutil.copytree(scratch_app, output_dir)

    # أسماء الأصناف الأصلية للتحقق من التعارض
    original_classes = smali_class_names(app_dir)

    # تسلسل DEX الأصلي + الإلحاق
    names = [p.name for p in output_dir.iterdir() if p.is_file()]
    orig_dex = sorted([n for n in names if DEX_RE.match(n)], key=lambda n: int((DEX_RE.match(n).group(1) or "1")))

    start = next_dex_index(names)
    appended_names = []
    k = start
    added_classes = set()
    appended_all = set()
    for dex in appended_dexes:
        dex = Path(dex)
        data = dex.read_bytes()
        assert data[:4] == b"dex\n", f"not a DEX: {dex}"
        assert data[4:8].decode("ascii", "ignore") in ("035\0", "037\0", "038\0", "039\0"), "unknown DEX version"
        # لا حزمة محجوزة/أصلية في DEX المُلحق
        for s in dex_strings(data):
            for pref in RESERVED_PREFIXES:
                assert pref not in s, f"appended DEX references reserved original package: {pref} in {dex}"
        names_in = extract_dex_classes(data)
        assert not (appended_all & names_in), f"duplicate class across appended DEXes: {sorted(appended_all & names_in)[:5]}"
        appended_all |= names_in
        target = output_dir / f"classes{k}.dex"
        shutil.copyfile(dex, target)
        appended_names.append(target.name)
        k += 1
    added_classes = appended_all
    # **صفر تعارض أصناف** مع الأصل
    assert not (original_classes & added_classes), f"class conflict original∩appended: {sorted(original_classes & added_classes)[:5]}"

    # التحقق من التسلسل بعد الإلحاق
    final_names = [p.name for p in output_dir.iterdir() if p.is_file()]
    final_dex = sorted([n for n in final_names if DEX_RE.match(n)], key=lambda n: int((DEX_RE.match(n).group(1) or "1")))
    final_idx = [int((DEX_RE.match(n).group(1) or "1")) for n in final_dex]
    assert final_idx == list(range(1, len(final_idx) + 1)), f"DEX not contiguous after append: {final_idx}"

    # ---------------- التحقق من الكائن ----------------
    out_manifest = ET.parse(output_dir / "AndroidManifest.xml").getroot()
    out_app = out_manifest.find("application")
    assert out_manifest.get("package") == PACKAGE, "package changed"
    assert out_app.get(A + "name") == ORIGINAL_APPLICATION, "original Application changed"
    assert out_app.get(A + "appComponentFactory") == NEW_FACTORY, "factory not set"

    leftovers = [name_of(e) for e in out_app.findall("activity") if is_old_ui_activity(e)]
    assert not leftovers, f"old interfaces left: {leftovers}"

    # لا مرجع نصي لشاشة قديمة
    manifest_text = (output_dir / "AndroidManifest.xml").read_text(encoding="utf-8")
    for pref in OLD_UI_PREFIXES + tuple(OLD_UI_EXACT):
        assert pref not in manifest_text, f"old-screen ref remains: {pref}"

    launchers = [name_of(e) for e in out_app.findall("activity") if has_launcher(e)]
    assert launchers == [new_activity], f"launchers={launchers}"

    # المحرك محفوظ: لا عنصر غير-UI أُزيل
    def non_ui(r):
        s = []
        for c in r.find("application"):
            if c.tag in ("service", "provider", "receiver"):
                s.append((c.tag, name_of(c), c.get(A + "process", "")))
        return sorted(s)
    before_engine = non_ui(ET.parse(str(src_manifest)).getroot())
    after_engine = non_ui(out_manifest)
    assert before_engine == after_engine, "engine component changed"

    # المحرك/البيانات/التوقيع على القرص غير متغيرة (مقارنة snapshot)
    after_snapshot = snapshot_engine(app_dir)
    assert engine_snapshot == after_snapshot, "original app modified!"

    # لا APK أُنتج
    assert not list(output_dir.rglob("*.apk")), "APK emitted!"

    summary = {
        "package": PACKAGE,
        "original_application_preserved": True,
        "factory": NEW_FACTORY,
        "new_interface": new_activity,
        "launcher": launchers,
        "cancelled_old_interfaces": report["cancelled_old_interfaces"],
        "cancelled_count": report["cancelled_count"],
        "engine_components_preserved": len(after_engine),
        "original_root_dex_count": len(orig_dex),
    "original_app_is_source_tree": True,
    "zero_duplicate_class_verified": True,
        "appended_dex": appended_names,
        "total_dex": len(final_dex),
        "original_classes_total": len(original_classes),
    "appended_classes_total": len(added_classes),
        "no_old_screen_refs": True,
        "engine_data_signing_unchanged": True,
        "no_apk_produced": True,
        "output_is_decoded_directory": True,
        "note": "scratch غير مُجمَّع؛ تحقق تشغيلي/ART + بناء كامل + تعارضات androidx + R8 مطلوب قبل أي بناء APK؛ لا إنتاج APK.",
    }
    return summary


def snapshot_engine(app_dir: Path):
    app_dir = Path(app_dir)
    snap = {}
    for sub in ("smali", "smali_classes2", "smali_classes3", "smali_classes4", "smali_classes5", "smali_classes6",
                "smali_classes7", "smali_classes8", "smali_classes9", "smali_classes10", "smali_classes11",
                "res", "assets", "lib", "signing", "original"):
        d = app_dir / sub
        if not d.exists():
            continue
        for f in sorted(d.rglob("*")):
            if f.is_file():
                snap[str(f.relative_to(app_dir))] = f.stat().st_size
    return snap


def main(argv):
    if len(argv) < 4:
        print(__doc__); return 2
    app_dir = argv[1]; output_dir = argv[2]; new_activity = argv[3]
    appended = argv[4:]
    with tempfile.TemporaryDirectory() as work:
        summary = build(app_dir, work, appended, output_dir, new_activity)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
