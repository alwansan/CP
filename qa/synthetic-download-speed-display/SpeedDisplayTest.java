import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class SpeedDisplayTest {
    private static final SpeedDisplay.Owner OWNER = new SpeedDisplay.Owner("synthetic-A", 2);
    private static final SpeedDisplay.Channel[] CHANNELS = SpeedDisplay.Channel.values();
    private static final SpeedDisplay.Value UNKNOWN = new SpeedDisplay.Value(SpeedDisplay.Kind.UNKNOWN, null);
    private static long assertions, combinations, orders, domainCases, rejected, invalid, callbacks;
    private static void check(boolean ok) {
        assertions++;
        if (!ok) throw new AssertionError("assertion " + assertions);
    }
    private static SpeedDisplay.Value state(SpeedDisplay.Kind kind) { return new SpeedDisplay.Value(kind, null); }
    private static SpeedDisplay.Value units(int n) { return SpeedDisplay.Value.supplied(n); }
    private static SpeedDisplay.Slot slot(SpeedDisplay.Frame frame, int index) {
        return switch (index) {
            case 0 -> frame.displayed(); case 1 -> frame.draft();
            case 2 -> frame.persisted(); case 3 -> frame.effective();
            default -> throw new AssertionError("channel");
        };
    }
    private static String expected(SpeedDisplay.Value value) {
        return switch (value.kind()) {
            case UNKNOWN -> "Unknown"; case MISSING -> "Missing";
            case UNAVAILABLE -> "Unavailable"; case INVALID -> "Invalid";
            case KNOWN -> value.units() == 0 ? "Unlimited" : String.format(Locale.ROOT, "%.1f MB/s", value.units() / 10.0);
        };
    }
    private static void verify(SpeedDisplay model, SpeedDisplay.Value[] values, long[] revisions) {
        SpeedDisplay.Frame frame = model.render();
        check(frame != null && frame.owner().equals(OWNER));
        for (int i = 0; i < 4; i++) {
            SpeedDisplay.Slot s = slot(frame, i);
            check(s.revision() == revisions[i]);
            check(Objects.equals(s.value(), values[i]));
            // Independent label oracle; avoid formatter overhead for repeated grid checks.
            check((s.value().kind() == SpeedDisplay.Kind.KNOWN && s.value().units() == 0) == s.value().label().equals("Unlimited"));
        }
    }
    private static SpeedDisplay.Observation obs(SpeedDisplay.Owner owner, int i, long revision, SpeedDisplay.Value v) {
        return new SpeedDisplay.Observation(owner, CHANNELS[i], revision, v);
    }
    private static void permute(List<int[]> result, int[] order, int depth, int mask) {
        if (depth == 4) { result.add(order.clone()); return; }
        for (int i = 0; i < 4; i++) if ((mask & (1 << i)) == 0) {
            order[depth] = i; permute(result, order, depth + 1, mask | (1 << i));
        }
    }
    private static void grid() {
        SpeedDisplay.Value[] reps = {UNKNOWN, state(SpeedDisplay.Kind.MISSING), state(SpeedDisplay.Kind.UNAVAILABLE),
            state(SpeedDisplay.Kind.INVALID), units(0), units(1), units(9), units(10), units(100)};
        List<int[]> permutations = new ArrayList<>();
        permute(permutations, new int[4], 0, 0);
        check(permutations.size() == 24);
        for (var a : reps) for (var b : reps) for (var c : reps) for (var d : reps) {
            combinations++;
            SpeedDisplay.Value[] target = {a,b,c,d};
            for (int[] order : permutations) {
                orders++;
                SpeedDisplay model = new SpeedDisplay(OWNER);
                check(model.render() == null); model.show();
                SpeedDisplay.Value[] admitted = {UNKNOWN,UNKNOWN,UNKNOWN,UNKNOWN};
                long[] revisions = new long[4];
                verify(model, admitted, revisions);
                for (int i : order) {
                    check(model.admit(obs(OWNER, i, 1, target[i])));
                    admitted[i] = target[i]; revisions[i] = 1;
                    verify(model, admitted, revisions);
                }
                SpeedDisplay.Frame snapshot = model.render();
                check(snapshot.equals(model.bindingCallback(0, false))); callbacks++;
                check(snapshot.equals(model.bindingCallback(100, true))); callbacks++;
                check(snapshot.equals(model.render()));
            }
        }
    }
    private static void domain() {
        for (int i = 0; i < 4; i++) {
            SpeedDisplay model = new SpeedDisplay(OWNER); model.show();
            long revision = 0;
            for (int n = 0; n <= 100; n++) {
                SpeedDisplay.Value v = units(n);
                check(v.kind() == SpeedDisplay.Kind.KNOWN && v.units() == n);
                check(v.label().equals(expected(v)));
                check(model.admit(obs(OWNER, i, ++revision, v)));
                check(slot(model.render(), i).equals(new SpeedDisplay.Slot(revision, v)));
                for (int j = 0; j < 4; j++) if (j != i) check(slot(model.render(), j).revision() == 0 && slot(model.render(), j).value().equals(UNKNOWN));
                domainCases++;
            }
            for (int n : new int[]{Integer.MIN_VALUE,-1,101,Integer.MAX_VALUE}) {
                SpeedDisplay.Value v = units(n);
                check(v.kind() == SpeedDisplay.Kind.INVALID && v.units() == null && v.label().equals("Invalid"));
                check(model.admit(obs(OWNER, i, ++revision, v)));
                check(slot(model.render(), i).value().equals(v)); domainCases++;
            }
        }
        for (var k : SpeedDisplay.Kind.values()) if (k != SpeedDisplay.Kind.KNOWN) check(state(k).label().equals(expected(state(k))));
    }
    private static void reject(SpeedDisplay model, SpeedDisplay.Observation observation) {
        SpeedDisplay.Frame before = model.render();
        check(!model.admit(observation)); rejected++;
        check(Objects.equals(before, model.render()));
    }
    private static void freshness() {
        SpeedDisplay model = new SpeedDisplay(OWNER); model.show();
        reject(model, null);
        for (int i = 0; i < 4; i++) {
            check(model.admit(obs(OWNER, i, 10, units(0))));
            reject(model, obs(OWNER, i, 10, units(100)));
            reject(model, obs(OWNER, i, 9, units(100)));
            reject(model, obs(new SpeedDisplay.Owner("synthetic-B", 2), i, 99, units(100)));
            reject(model, obs(new SpeedDisplay.Owner("synthetic-A", 1), i, 99, units(100)));
            reject(model, obs(new SpeedDisplay.Owner("synthetic-A", 3), i, 99, units(100)));
            check(model.admit(obs(OWNER, i, 11, units(0)))); // same value, new evidence only
            check(slot(model.render(), i).revision() == 11);
        }
        model.hide();
        for (int i = 0; i < 4; i++) {
            check(model.admit(obs(OWNER, i, 12, state(SpeedDisplay.Kind.UNAVAILABLE))));
            reject(model, obs(OWNER, i, 11, units(0)));
            check(model.bindingCallback(0, true) == null); callbacks++;
        }
        model.show();
        verify(model, new SpeedDisplay.Value[]{state(SpeedDisplay.Kind.UNAVAILABLE),state(SpeedDisplay.Kind.UNAVAILABLE),state(SpeedDisplay.Kind.UNAVAILABLE),state(SpeedDisplay.Kind.UNAVAILABLE)}, new long[]{12,12,12,12});
        SpeedDisplay next = new SpeedDisplay(new SpeedDisplay.Owner("synthetic-A", 3)); next.show();
        for (int i = 0; i < 4; i++) {
            reject(next, obs(OWNER, i, Long.MAX_VALUE, units(0)));
            check(slot(next.render(), i).revision() == 0 && slot(next.render(), i).value().equals(UNKNOWN));
        }
        check(next.admit(obs(next.render().owner(), 2, 1, units(100))));
        check(next.render().persisted().value().equals(units(100)) && next.render().effective().value().equals(UNKNOWN));
    }
    private static void bad(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | NullPointerException expected) { invalid++; return; }
        throw new AssertionError("invalid constructor accepted");
    }
    private static void invalids() {
        bad(() -> new SpeedDisplay.Value(null, null));
        bad(() -> new SpeedDisplay.Value(SpeedDisplay.Kind.KNOWN, null));
        bad(() -> new SpeedDisplay.Value(SpeedDisplay.Kind.KNOWN, -1));
        bad(() -> new SpeedDisplay.Value(SpeedDisplay.Kind.KNOWN, 101));
        for (var k : SpeedDisplay.Kind.values()) if (k != SpeedDisplay.Kind.KNOWN) bad(() -> new SpeedDisplay.Value(k, 0));
        bad(() -> new SpeedDisplay.Owner(null, 1));
        bad(() -> new SpeedDisplay.Owner(" ", 1));
        bad(() -> new SpeedDisplay.Owner("synthetic-A", 0));
        bad(() -> new SpeedDisplay(null));
        bad(() -> obs(OWNER, 0, 0, units(0)));
        bad(() -> obs(OWNER, 0, -1, units(0)));
        bad(() -> obs(null, 0, 1, units(0)));
        bad(() -> obs(OWNER, 0, 1, null));
        bad(() -> new SpeedDisplay.Observation(OWNER, null, 1, units(0)));
    }
    public static void main(String[] args) {
        grid(); domain(); freshness(); invalids();
        System.out.printf("CP_SPEED_DISPLAY_JVM_PASS combinations=%d admission_orders=%d domain_cases=%d rejected=%d invalid=%d callbacks=%d assertions=%d runtime=JVM source=synthetic ports=none%n", combinations, orders, domainCases, rejected, invalid, callbacks, assertions);
    }
}
