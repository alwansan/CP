import java.util.Objects;

/** Synthetic, sequential, display-only fixture; never an original owner. */
public final class SpeedDisplay {
    public enum Channel { DISPLAYED, DRAFT, PERSISTED, EFFECTIVE }
    public enum Kind { UNKNOWN, MISSING, UNAVAILABLE, INVALID, KNOWN }
    public record Value(Kind kind, Integer units) {
        public Value {
            Objects.requireNonNull(kind);
            if (kind == Kind.KNOWN ? units == null || units < 0 || units > 100 : units != null)
                throw new IllegalArgumentException("value/domain mismatch");
        }
        public static Value supplied(int units) {
            return units < 0 || units > 100 ? new Value(Kind.INVALID, null) : new Value(Kind.KNOWN, units);
        }
        public String label() {
            return switch (kind) {
                case UNKNOWN -> "Unknown";
                case MISSING -> "Missing";
                case UNAVAILABLE -> "Unavailable";
                case INVALID -> "Invalid";
                case KNOWN -> units == 0 ? "Unlimited" : units / 10 + "." + units % 10 + " MB/s";
            };
        }
    }
    public record Owner(String scope, long generation) {
        public Owner {
            if (scope == null || scope.isBlank() || generation <= 0)
                throw new IllegalArgumentException("owner identity required");
        }
    }
    public record Observation(Owner owner, Channel channel, long revision, Value value) {
        public Observation {
            Objects.requireNonNull(owner);
            Objects.requireNonNull(channel);
            Objects.requireNonNull(value);
            if (revision <= 0) throw new IllegalArgumentException("positive revision required");
        }
    }
    public record Slot(long revision, Value value) {}
    public record Frame(Owner owner, Slot displayed, Slot draft, Slot persisted, Slot effective) {}
    private static final Slot EMPTY = new Slot(0, new Value(Kind.UNKNOWN, null));
    private final Owner owner;
    private final Slot[] slots = {EMPTY, EMPTY, EMPTY, EMPTY};
    private boolean visible;
    public SpeedDisplay(Owner owner) { this.owner = Objects.requireNonNull(owner); }
    public boolean admit(Observation observation) {
        if (observation == null || !owner.equals(observation.owner())) return false;
        int index = observation.channel().ordinal();
        if (observation.revision() <= slots[index].revision()) return false;
        slots[index] = new Slot(observation.revision(), observation.value());
        return true;
    }
    public void show() { visible = true; }
    public void hide() { visible = false; }
    public Frame render() {
        return visible ? new Frame(owner, slots[0], slots[1], slots[2], slots[3]) : null;
    }
    // Simulated widget callback has no edit, save, apply, or owner port.
    public Frame bindingCallback(int ignoredUnits, boolean ignoredFromUser) { return render(); }
}
