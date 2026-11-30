import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Synthetic presentation only; no production owner or action port. */
final class CountDisplay {
    enum Channel { DISPLAY, DRAFT, PERSISTED, QUEUE_DESIRED, WORKER_BOUND, ACTIVE }
    enum Kind { UNKNOWN, MISSING, INVALID, DEFAULTED, KNOWN }
    record Value(Kind kind, Integer number) {
        Value {
            Objects.requireNonNull(kind);
            if ((kind == Kind.KNOWN || kind == Kind.DEFAULTED) && number == null
                    || (kind == Kind.UNKNOWN || kind == Kind.MISSING) && number != null) {
                throw new IllegalArgumentException("inconsistent payload");
            }
        }
    }
    record Observation(String scope, long generation, Channel channel, long revision, Value value) {
        Observation {
            requireScope(scope, generation);
            Objects.requireNonNull(channel);
            Objects.requireNonNull(value);
            if (revision <= 0) throw new IllegalArgumentException("revision");
        }
    }
    record Slot(long revision, Value value, String label) {}
    record Frame(List<Slot> slots) {
        Frame { slots = List.copyOf(slots); }
        Slot get(Channel channel) { return slots.get(channel.ordinal()); }
    }
    private final String scope;
    private final long generation;
    private final List<Slot> slots = new ArrayList<>();
    private boolean visible = true;

    CountDisplay(String scope, long generation) {
        requireScope(scope, generation);
        this.scope = scope;
        this.generation = generation;
        for (Channel ignored : Channel.values()) {
            slots.add(new Slot(0, new Value(Kind.UNKNOWN, null), "UNKNOWN"));
        }
    }
    private static void requireScope(String scope, long generation) {
        if (scope == null || scope.isBlank() || generation <= 0) {
            throw new IllegalArgumentException("scope/generation");
        }
    }
    private static Value classify(Channel c, Value v) {
        if (v.kind() != Kind.KNOWN && v.kind() != Kind.DEFAULTED) return v;
        int n = v.number();
        // Source-observed presentation domains, not a policy or a clamp.
        boolean valid = switch (c) {
            case DISPLAY, DRAFT, WORKER_BOUND -> n >= 1 && n <= 5;
            case QUEUE_DESIRED -> n >= 1 && n <= 8;
            case PERSISTED -> true; // raw supplied integer, not validated policy
            case ACTIVE -> n >= 0; // not bounded by a different observation
        };
        if (v.kind() == Kind.DEFAULTED && (c == Channel.PERSISTED || c == Channel.ACTIVE)) valid = false;
        return valid ? v : new Value(Kind.INVALID, n);
    }
    private static String label(Channel c, Value v) {
        String prefix = v.kind() == Kind.KNOWN && c == Channel.PERSISTED ? "RAW" : v.kind().name();
        return v.number() == null ? prefix : prefix + " " + v.number();
    }
    boolean accept(Observation o) {
        if (o == null || !scope.equals(o.scope()) || generation != o.generation()) return false;
        int index = o.channel().ordinal();
        if (o.revision() <= slots.get(index).revision()) return false;
        Value value = classify(o.channel(), o.value());
        slots.set(index, new Slot(o.revision(), value, label(o.channel(), value)));
        return true;
    }
    void hide() { visible = false; }
    void show() { visible = true; }
    Frame render() { return visible ? new Frame(slots) : null; }
    Frame bindingCallback(Channel ignoredChannel, int ignoredValue, boolean ignoredFromUser) { return render(); }
}
