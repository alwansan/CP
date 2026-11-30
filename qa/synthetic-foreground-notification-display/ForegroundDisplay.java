import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Synthetic display fixture only; no service, platform, or action port. */
final class ForegroundDisplay {
    enum Field { REQUEST_HINT, CONNECTION_HINT, OS_FOREGROUND, VISIBILITY, PERMISSION, CHANNEL }
    enum State {
        UNKNOWN, MISSING, UNAVAILABLE,
        REQUESTED, NOT_REQUESTED, CONNECTED, DISCONNECTED,
        FOREGROUND, NOT_FOREGROUND, VISIBLE, NOT_VISIBLE,
        GRANTED, DENIED, ENABLED, BLOCKED
    }
    enum HintReturn { START_RETURN, STOP_RETURN, ONE_WAY_RETURN, CONNECTION_CALLBACK }
    record Scope(String owner, long generation) {
        Scope {
            if (owner == null || owner.isBlank() || generation <= 0) throw new IllegalArgumentException();
        }
    }
    record Slot(State state, long revision) {
        Slot {
            Objects.requireNonNull(state);
            if (revision < 0 || (revision == 0 && state != State.UNKNOWN)) throw new IllegalArgumentException();
        }
    }
    record Observation(Scope scope, Field field, State state, long revision) {
        Observation {
            Objects.requireNonNull(scope);
            Objects.requireNonNull(field);
            Objects.requireNonNull(state);
            if (revision <= 0 || !compatible(field, state)) throw new IllegalArgumentException();
        }
    }
    private static boolean compatible(Field f, State s) {
        if (s == State.UNKNOWN || s == State.MISSING || s == State.UNAVAILABLE) return true;
        return switch (f) {
            case REQUEST_HINT -> s == State.REQUESTED || s == State.NOT_REQUESTED;
            case CONNECTION_HINT -> s == State.CONNECTED || s == State.DISCONNECTED;
            case OS_FOREGROUND -> s == State.FOREGROUND || s == State.NOT_FOREGROUND;
            case VISIBILITY -> s == State.VISIBLE || s == State.NOT_VISIBLE;
            case PERMISSION -> s == State.GRANTED || s == State.DENIED;
            case CHANNEL -> s == State.ENABLED || s == State.BLOCKED;
        };
    }
    private final Scope scope;
    private final EnumMap<Field, Slot> slots = new EnumMap<>(Field.class);
    ForegroundDisplay(Scope scope) {
        this.scope = Objects.requireNonNull(scope);
        for (Field f : Field.values()) slots.put(f, new Slot(State.UNKNOWN, 0));
    }
    boolean admit(Observation o) {
        if (o == null || !scope.equals(o.scope()) || o.revision() <= slots.get(o.field()).revision()) return false;
        slots.put(o.field(), new Slot(o.state(), o.revision()));
        return true;
    }
    Map<Field, Slot> snapshot() { return Map.copyOf(slots); }
    // A supplied synthetic return/callback is not a receipt or an observation.
    void ignoredReturn(HintReturn event) { Objects.requireNonNull(event); }
}
