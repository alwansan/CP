import java.util.Map;

public final class ForegroundDisplayTest {
    private static final ForegroundDisplay.Field[] F = ForegroundDisplay.Field.values();
    private static final ForegroundDisplay.Scope S = new ForegroundDisplay.Scope("fixture-a", 7);
    private static final ForegroundDisplay.State[][] V = {
        states(ForegroundDisplay.State.REQUESTED, ForegroundDisplay.State.NOT_REQUESTED),
        states(ForegroundDisplay.State.CONNECTED, ForegroundDisplay.State.DISCONNECTED),
        states(ForegroundDisplay.State.FOREGROUND, ForegroundDisplay.State.NOT_FOREGROUND),
        states(ForegroundDisplay.State.VISIBLE, ForegroundDisplay.State.NOT_VISIBLE),
        states(ForegroundDisplay.State.GRANTED, ForegroundDisplay.State.DENIED),
        states(ForegroundDisplay.State.ENABLED, ForegroundDisplay.State.BLOCKED)
    };
    private static long assertions, grid, orders, rejected, malformed, ignored;
    private static ForegroundDisplay.State[] states(ForegroundDisplay.State yes, ForegroundDisplay.State no) {
        return new ForegroundDisplay.State[]{ForegroundDisplay.State.UNKNOWN, ForegroundDisplay.State.MISSING,
            ForegroundDisplay.State.UNAVAILABLE, yes, no};
    }
    private static void check(boolean yes) { assertions++; if (!yes) throw new AssertionError("assertion " + assertions); }
    private static ForegroundDisplay.Observation obs(ForegroundDisplay.Scope s, int i, int v, long r) {
        return new ForegroundDisplay.Observation(s, F[i], V[i][v], r);
    }
    private static void frame(ForegroundDisplay d, int[] values, long[] revs) {
        var m = d.snapshot();
        check(m.size() == 6);
        for (int i = 0; i < F.length; i++) {
            check(m.get(F[i]).state() == V[i][values[i]]);
            check(m.get(F[i]).revision() == revs[i]);
        }
    }
    private static void returns(ForegroundDisplay d) {
        var before = d.snapshot();
        for (var e : ForegroundDisplay.HintReturn.values()) {
            d.ignoredReturn(e); ignored++; check(d.snapshot().equals(before));
        }
    }
    private static void exercise(int[] values, int[] order) {
        var d = new ForegroundDisplay(S);
        int[] seen = new int[6]; long[] revs = new long[6];
        frame(d, seen, revs); returns(d);
        var initial = d.snapshot();
        for (int i : order) {
            check(d.admit(obs(S, i, values[i], i + 1L)));
            seen[i] = values[i]; revs[i] = i + 1L;
            frame(d, seen, revs); returns(d);
        }
        for (var slot : initial.values()) check(slot.state() == ForegroundDisplay.State.UNKNOWN && slot.revision() == 0);
    }
    private static void permute(int[] order, int k, int[] values) {
        if (k == order.length) { exercise(values, order); orders++; return; }
        for (int i = k; i < order.length; i++) {
            int t = order[i]; order[i] = order[k]; order[k] = t;
            permute(order, k + 1, values);
            t = order[i]; order[i] = order[k]; order[k] = t;
        }
    }
    private static void reject(ForegroundDisplay d, ForegroundDisplay.Observation o) {
        var before = d.snapshot(); check(!d.admit(o)); check(before.equals(d.snapshot())); rejected++;
    }
    private static void bad(Runnable r) {
        try { r.run(); throw new AssertionError("accepted malformed input"); }
        catch (IllegalArgumentException | NullPointerException | UnsupportedOperationException expected) { malformed++; }
    }
    public static void main(String[] args) {
        int[] order = {0,1,2,3,4,5};
        for (int n = 0; n < 15625; n++) {
            int[] values = new int[6]; int x = n;
            for (int i = 0; i < 6; i++) { values[i] = x % 5; x /= 5; }
            exercise(values, order); grid++;
        }
        for (int[] values : new int[][]{{3,3,0,0,3,3},{4,4,3,3,4,4},{1,2,4,2,0,1},{3,3,3,4,3,3}})
            permute(order, 0, values);
        var d = new ForegroundDisplay(S);
        var fresh = new ForegroundDisplay(new ForegroundDisplay.Scope("fixture-a", 8));
        var other = new ForegroundDisplay(new ForegroundDisplay.Scope("fixture-b", 7));
        for (int i = 0; i < 6; i++) {
            check(d.admit(obs(S, i, 3, 10)));
            reject(d, obs(S, i, 4, 10)); reject(d, obs(S, i, 4, 9));
            reject(d, obs(new ForegroundDisplay.Scope("fixture-b", 7), i, 4, Long.MAX_VALUE));
            reject(d, obs(new ForegroundDisplay.Scope("fixture-a", 6), i, 4, Long.MAX_VALUE));
            reject(d, obs(new ForegroundDisplay.Scope("fixture-a", 8), i, 4, Long.MAX_VALUE));
            reject(fresh, obs(S, i, 3, Long.MAX_VALUE)); reject(other, obs(S, i, 3, Long.MAX_VALUE));
            for (int v : new int[]{3,4,1,2,0}) {
                long next = d.snapshot().get(F[i]).revision() + 1;
                var before = d.snapshot(); check(d.admit(obs(S, i, v, next)));
                for (int j = 0; j < 6; j++) if (j != i) check(before.get(F[j]).equals(d.snapshot().get(F[j])));
                check(d.snapshot().get(F[i]).equals(new ForegroundDisplay.Slot(V[i][v], next)));
                returns(d);
            }
            check(d.admit(obs(S, i, 4, Long.MAX_VALUE))); reject(d, obs(S, i, 3, Long.MAX_VALUE));
        }
        reject(d, null); frame(fresh, new int[6], new long[6]); frame(other, new int[6], new long[6]);
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            for (int j = 0; j < 6; j++) if (j != i) for (int v : new int[]{3,4}) {
                var invalid = V[j][v]; bad(() -> new ForegroundDisplay.Observation(S, F[idx], invalid, 1));
            }
            bad(() -> obs(S, idx, 0, 0)); bad(() -> obs(S, idx, 0, -1));
        }
        bad(() -> new ForegroundDisplay.Scope("", 1)); bad(() -> new ForegroundDisplay.Scope("a", 0));
        bad(() -> new ForegroundDisplay.Scope(null, 1)); bad(() -> new ForegroundDisplay(null));
        bad(() -> new ForegroundDisplay.Observation(null, F[0], V[0][0], 1));
        bad(() -> new ForegroundDisplay.Observation(S, null, V[0][0], 1));
        bad(() -> new ForegroundDisplay.Observation(S, F[0], null, 1));
        bad(() -> new ForegroundDisplay.Slot(V[0][3], 0)); bad(() -> new ForegroundDisplay.Slot(V[0][0], -1));
        Map<ForegroundDisplay.Field, ForegroundDisplay.Slot> snapshot = d.snapshot();
        bad(() -> snapshot.clear());
        System.out.printf("CP_FOREGROUND_DISPLAY_PASS grid=%d orders=%d rejected=%d malformed=%d ignored_returns=%d assertions=%d%n",
            grid, orders, rejected, malformed, ignored, assertions);
    }
}
