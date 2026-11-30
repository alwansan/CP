public class DiagnosticDisplayTest {
    static int assertions, combinations, transitions, rejected, callbacks;
    static final DiagnosticDisplay.Scope A = new DiagnosticDisplay.Scope("synthetic-a", 2);
    static final DiagnosticDisplay.Scope OLD = new DiagnosticDisplay.Scope("synthetic-a", 1);
    static final DiagnosticDisplay.Scope FUTURE = new DiagnosticDisplay.Scope("synthetic-a", 3);
    static final DiagnosticDisplay.Scope OTHER = new DiagnosticDisplay.Scope("synthetic-b", 2);
    static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError("assertion " + assertions); }
    static DiagnosticDisplay.Snapshot snap(DiagnosticDisplay.Scope s, long rev, DiagnosticDisplay.Recording r, DiagnosticDisplay.Cleanup c) {
        return new DiagnosticDisplay.Snapshot(s, rev, r, c);
    }
    static void expect(DiagnosticDisplay d, DiagnosticDisplay.Frame f) {
        check(java.util.Objects.equals(d.render(), f));
        check(java.util.Objects.equals(d.render(), f));
        for (boolean b : new boolean[]{false, true, false, true}) {
            callbacks++; check(java.util.Objects.equals(d.onBindingChanged(b), f)); check(java.util.Objects.equals(d.render(), f));
        }
    }
    static void reject(DiagnosticDisplay d, DiagnosticDisplay.Snapshot s, DiagnosticDisplay.Frame f) {
        rejected++; check(!d.admit(s)); expect(d, f);
    }
    public static void main(String[] args) {
        for (var r : DiagnosticDisplay.Recording.values()) for (var c : DiagnosticDisplay.Cleanup.values()) {
            combinations++;
            var d = new DiagnosticDisplay(A);
            var f = new DiagnosticDisplay.Frame(r, c);
            expect(d, null); d.show();
            expect(d, new DiagnosticDisplay.Frame(DiagnosticDisplay.Recording.MISSING, DiagnosticDisplay.Cleanup.MISSING));
            check(d.admit(snap(A, 10, r, c))); expect(d, f);
            reject(d, snap(OTHER, 99, r, c), f);
            reject(d, snap(OLD, 99, r, c), f);
            reject(d, snap(FUTURE, 99, r, c), f);
            reject(d, snap(A, 9, r, c), f);
            reject(d, snap(A, 10, DiagnosticDisplay.Recording.ENABLED, DiagnosticDisplay.Cleanup.COMPLETED), f);
            reject(d, null, f);
            d.hide(); d.hide(); expect(d, null);
            reject(d, snap(OLD, 100, r, c), null);
            reject(d, snap(OTHER, 100, r, c), null);
            d.show(); d.show(); expect(d, f);
            for (var r2 : DiagnosticDisplay.Recording.values()) for (var c2 : DiagnosticDisplay.Cleanup.values()) {
                transitions++;
                var t = new DiagnosticDisplay(A);
                check(t.admit(snap(A, 10, r, c))); t.show(); expect(t, f);
                t.hide(); expect(t, null);
                check(t.admit(snap(A, 11, r2, c2))); expect(t, null);
                reject(t, snap(A, 10, r, c), null);
                t.show(); expect(t, new DiagnosticDisplay.Frame(r2, c2));
                reject(t, snap(A, 11, r, c), new DiagnosticDisplay.Frame(r2, c2));
                // A new display context has no inherited state.
                var fresh = new DiagnosticDisplay(FUTURE); fresh.show();
                var empty = new DiagnosticDisplay.Frame(DiagnosticDisplay.Recording.MISSING, DiagnosticDisplay.Cleanup.MISSING);
                reject(fresh, snap(A, 100, r2, c2), empty);
                check(fresh.admit(snap(FUTURE, 0, r2, c2)));
                expect(fresh, new DiagnosticDisplay.Frame(r2, c2));
            }
        }
        System.out.printf("CP_DIAGNOSTIC_DISPLAY_JVM_PASS combinations=%d transitions=%d rejected=%d callbacks=%d assertions=%d runtime=JVM source=synthetic ports=none%n", combinations, transitions, rejected, callbacks, assertions);
    }
}
