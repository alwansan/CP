public final class AutoCacheDisplayTest {
    static final AutoCacheDisplay.Scope A = new AutoCacheDisplay.Scope("synthetic-a", 2);
    static final AutoCacheDisplay.Scope OLD = new AutoCacheDisplay.Scope("synthetic-a", 1);
    static final AutoCacheDisplay.Scope FUTURE = new AutoCacheDisplay.Scope("synthetic-a", 3);
    static final AutoCacheDisplay.Scope OTHER = new AutoCacheDisplay.Scope("synthetic-b", 2);
    static final AutoCacheDisplay.Preference[] P = AutoCacheDisplay.Preference.values();
    static final AutoCacheDisplay.Schedule[] S = AutoCacheDisplay.Schedule.values();
    static final AutoCacheDisplay.ExecutionState[] E = AutoCacheDisplay.ExecutionState.values();
    static final AutoCacheDisplay.ReceiptState[] R = AutoCacheDisplay.ReceiptState.values();
    static int assertions, combinations, orders, rejections, callbacks, correlationCases, invalid;
    static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError("assertion " + assertions); }
    static <T> AutoCacheDisplay.Observation<T> o(AutoCacheDisplay.Scope s, long rev, T value) {
        return new AutoCacheDisplay.Observation<>(s, rev, value);
    }
    static AutoCacheDisplay.Execution e(AutoCacheDisplay.ExecutionState state, String token) {
        return new AutoCacheDisplay.Execution(state, state == E[3] || state == E[4] ? token : null);
    }
    static AutoCacheDisplay.Receipt r(AutoCacheDisplay.ReceiptState state, String token) {
        return new AutoCacheDisplay.Receipt(state, state == R[0] || state == R[1] ? null : token);
    }
    static AutoCacheDisplay.Frame f(AutoCacheDisplay.Preference p, AutoCacheDisplay.Schedule s,
            AutoCacheDisplay.ExecutionState e, AutoCacheDisplay.ReceiptState r) {
        return new AutoCacheDisplay.Frame(p, s, e, r);
    }
    static void expect(AutoCacheDisplay d, AutoCacheDisplay.Frame expected) {
        check(java.util.Objects.equals(d.render(), expected));
        check(java.util.Objects.equals(d.render(), expected));
        for (boolean b : new boolean[]{false, true, true, false}) {
            callbacks++; check(java.util.Objects.equals(d.onBindingChanged(b), expected));
            check(java.util.Objects.equals(d.render(), expected));
        }
    }
    static void rejected(boolean accepted) { rejections++; check(!accepted); }
    static void malformed(Runnable action) {
        invalid++;
        try { action.run(); throw new AssertionError("accepted invalid observation"); }
        catch (IllegalArgumentException expected) { check(true); }
    }
    static AutoCacheDisplay.Frame empty() { return f(P[0], S[0], E[0], R[0]); }
    static void matrix() {
        for (var p : P) for (var s : S) for (var x : E) for (var y : R) {
            if (y == R[7]) continue;
            combinations++;
            var ex = e(x, "op-a"); var rc = r(y, "op-a");
            var displayed = switch (y) {
                case MISSING, UNAVAILABLE -> y;
                default -> switch (x) { case RUNNING, ENDED -> y; default -> R[7]; };
            };
            var expected = f(p, s, x, displayed);
            for (int a=0; a<4; a++) for (int b=0; b<4; b++) for (int c=0; c<4; c++) for (int k=0; k<4; k++) {
                if (a==b || a==c || a==k || b==c || b==k || c==k) continue;
                orders++;
                var d = new AutoCacheDisplay(A);
                d.show(); expect(d, empty()); d.hide(); expect(d, null);
                for (int channel : new int[]{a,b,c,k}) {
                    switch (channel) {
                        case 0 -> check(d.admitPreference(o(A, 100, p)));
                        case 1 -> check(d.admitSchedule(o(A, 1, s)));
                        case 2 -> check(d.admitExecution(o(A, 20, ex)));
                        case 3 -> check(d.admitReceipt(o(A, 0, rc)));
                        default -> throw new AssertionError();
                    }
                    check(d.render() == null);
                }
                d.show(); expect(d, expected);
                d.hide(); d.hide(); expect(d, null); d.show(); d.show(); expect(d, expected);
            }
        }
    }
    static void admission() {
        var d = new AutoCacheDisplay(A); d.show();
        check(d.admitPreference(o(A, 5, P[2])));
        check(d.admitSchedule(o(A, 7, S[3])));
        check(d.admitExecution(o(A, 9, e(E[3], "op-a"))));
        check(d.admitReceipt(o(A, 11, r(R[2], "op-a"))));
        var expected = f(P[2], S[3], E[3], R[2]);
        for (var scope : new AutoCacheDisplay.Scope[]{OLD, FUTURE, OTHER}) {
            rejected(d.admitPreference(o(scope, 999, P[3])));
            rejected(d.admitSchedule(o(scope, 999, S[2])));
            rejected(d.admitExecution(o(scope, 999, e(E[4], "op-a"))));
            rejected(d.admitReceipt(o(scope, 999, r(R[3], "op-a"))));
            expect(d, expected);
        }
        for (int delta : new int[]{-1,0}) {
            rejected(d.admitPreference(o(A, 5+delta, P[3])));
            rejected(d.admitSchedule(o(A, 7+delta, S[2])));
            rejected(d.admitExecution(o(A, 9+delta, e(E[4], "op-a"))));
            rejected(d.admitReceipt(o(A, 11+delta, r(R[3], "op-a"))));
            expect(d, expected);
        }
        rejected(d.admitPreference(null)); rejected(d.admitSchedule(null));
        rejected(d.admitExecution(null)); rejected(d.admitReceipt(null)); expect(d, expected);
        d.hide(); check(d.admitPreference(o(A, 6, P[3]))); expect(d, null);
        check(d.admitSchedule(o(A, 8, S[4])));
        check(d.admitExecution(o(A, 10, e(E[4], "op-a"))));
        check(d.admitReceipt(o(A, 12, r(R[5], "op-a"))));
        rejected(d.admitPreference(o(A, 5, P[2])));
        rejected(d.admitSchedule(o(A, 7, S[3])));
        rejected(d.admitExecution(o(A, 9, e(E[3], "op-a"))));
        rejected(d.admitReceipt(o(A, 11, r(R[3], "op-a"))));
        expect(d, null);
        d.show(); expect(d, f(P[3], S[4], E[4], R[5]));
        var fresh = new AutoCacheDisplay(FUTURE); fresh.show();
        rejected(fresh.admitPreference(o(A, 999, P[2])));
        rejected(fresh.admitSchedule(o(A, 999, S[3])));
        rejected(fresh.admitExecution(o(A, 999, e(E[3], "op-a"))));
        rejected(fresh.admitReceipt(o(A, 999, r(R[3], "op-a")))); expect(fresh, empty());
        check(fresh.admitPreference(o(FUTURE, 0, P[1]))); expect(fresh, f(P[1],S[0],E[0],R[0]));
    }
    static void correlation() {
        for (var status : R) {
            if (status == R[0] || status == R[1] || status == R[7]) continue;
            correlationCases++;
            var d = new AutoCacheDisplay(A); d.show();
            check(d.admitReceipt(o(A, 1, r(status, "op-a")))); expect(d, f(P[0],S[0],E[0],R[7]));
            check(d.admitExecution(o(A, 1, e(E[4], "op-a")))); expect(d, f(P[0],S[0],E[4],status));
            check(d.admitExecution(o(A, 2, e(E[3], "op-b")))); expect(d, f(P[0],S[0],E[3],R[7]));
            rejected(d.admitReceipt(o(A, 1, r(R[3], "op-b")))); expect(d, f(P[0],S[0],E[3],R[7]));
            check(d.admitReceipt(o(A, 2, r(R[2], "op-b")))); expect(d, f(P[0],S[0],E[3],R[2]));
            check(d.admitExecution(o(A, 3, e(E[4], "op-b")))); expect(d, f(P[0],S[0],E[4],R[2]));
            check(d.admitSchedule(o(A, 50, S[4]))); expect(d, f(P[0],S[4],E[4],R[2]));
            check(d.admitPreference(o(A, 51, P[2]))); expect(d, f(P[2],S[4],E[4],R[2]));
            check(d.admitReceipt(o(A, 3, r(R[3], "op-b")))); expect(d, f(P[2],S[4],E[4],R[3]));
            check(d.admitPreference(o(A, 52, P[3]))); expect(d, f(P[3],S[4],E[4],R[3]));
            check(d.admitReceipt(o(A, 4, r(R[1], null)))); expect(d, f(P[3],S[4],E[4],R[1]));
        }
    }
    static void futureReceipt() {
        correlationCases++;
        var d = new AutoCacheDisplay(A); d.show();
        check(d.admitExecution(o(A, 1, e(E[4], "op-a"))));
        expect(d, f(P[0], S[0], E[4], R[0]));
        check(d.admitReceipt(o(A, 1, r(R[3], "op-a"))));
        expect(d, f(P[0], S[0], E[4], R[3]));
        check(d.admitReceipt(o(A, 2, r(R[4], "op-b"))));
        expect(d, f(P[0], S[0], E[4], R[7]));
        d.hide(); check(d.admitExecution(o(A, 2, e(E[4], "op-b")))); expect(d, null);
        d.show(); expect(d, f(P[0], S[0], E[4], R[4]));
        rejected(d.admitReceipt(o(A, 1, r(R[3], "op-a"))));
        expect(d, f(P[0], S[0], E[4], R[4]));
        check(d.admitExecution(o(A, 3, e(E[1], null))));
        expect(d, f(P[0], S[0], E[1], R[7]));
        check(d.admitExecution(o(A, 4, e(E[4], "op-c"))));
        expect(d, f(P[0], S[0], E[4], R[7]));
    }
    public static void main(String[] args) {
        matrix(); admission(); correlation(); futureReceipt();
        malformed(() -> new AutoCacheDisplay.Scope("", 0));
        malformed(() -> new AutoCacheDisplay.Scope("synthetic", -1));
        malformed(() -> o(A, -1, P[2])); malformed(() -> o(A, 1, null));
        malformed(() -> new AutoCacheDisplay.Execution(E[3], null));
        malformed(() -> new AutoCacheDisplay.Execution(E[2], "op-a"));
        malformed(() -> new AutoCacheDisplay.Receipt(R[3], ""));
        malformed(() -> new AutoCacheDisplay.Receipt(R[0], "op-a"));
        malformed(() -> new AutoCacheDisplay.Receipt(R[7], "op-a"));
        System.out.printf("CP_AUTO_CACHE_DISPLAY_JVM_PASS combinations=%d admission_orders=%d correlation_cases=%d rejected=%d invalid=%d callbacks=%d assertions=%d runtime=JVM source=synthetic ports=none%n", combinations, orders, correlationCases, rejections, invalid, callbacks, assertions);
    }
}
