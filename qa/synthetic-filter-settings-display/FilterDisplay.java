import java.util.*;

/** Synthetic, display-only contract. Tokens are opaque; no policy or mutation port. */
final class FilterDisplay {
    enum State { MISSING, UNAVAILABLE, KNOWN }
    record Value(State state, String id) {
        Value {
            Objects.requireNonNull(state);
            if ((state == State.KNOWN) != (id != null) || (id != null && id.isBlank()))
                throw new IllegalArgumentException("invalid value");
        }
        static Value missing() { return new Value(State.MISSING, null); }
        static Value unavailable() { return new Value(State.UNAVAILABLE, null); }
        static Value known(String id) { return new Value(State.KNOWN, id); }
    }
    record Context(String owner, String scope, long epoch) {
        Context {
            if (owner == null || owner.isBlank() || scope == null || scope.isBlank() || epoch < 0)
                throw new IllegalArgumentException("invalid context");
        }
    }
    record Option(String id, boolean visible, boolean available) {
        Option {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("invalid token");
        }
    }
    record Snapshot(Context context, long generation, boolean ownerApproved,
                    List<Option> options, Value selection) {
        Snapshot {
            Objects.requireNonNull(context);
            options = List.copyOf(options);
            Objects.requireNonNull(selection);
        }
    }
    record Row(String id, boolean available, boolean selected) {}
    record Frame(boolean showing, Value selection, List<Row> rows) {
        Frame { rows = List.copyOf(rows); }
    }
    enum CallbackResult { IGNORED_DISPLAY_ONLY }

    private final String owner;
    private Context context;
    private Snapshot snapshot;
    private boolean showing;

    FilterDisplay(String owner) {
        if (owner == null || owner.isBlank()) throw new IllegalArgumentException("invalid owner");
        this.owner = owner;
    }
    // Only the synthetic owner supplies a new context; rendering never selects one.
    boolean enter(Context supplied, boolean ownerApproved) {
        if (!ownerApproved || !owner.equals(supplied.owner()) ||
                (context != null && supplied.epoch() <= context.epoch())) return false;
        context = supplied;
        snapshot = null;
        return true;
    }
    boolean receive(Snapshot supplied) {
        if (!supplied.ownerApproved() || !supplied.context().equals(context) ||
                supplied.generation() < 0 ||
                (snapshot != null && supplied.generation() <= snapshot.generation())) return false;
        Set<String> ids = new HashSet<>();
        for (Option o : supplied.options()) if (!ids.add(o.id())) return false;
        snapshot = supplied;
        return true;
    }
    void show() { showing = true; }
    void hide() { showing = false; }
    Frame render() {
        if (!showing) return new Frame(false, Value.missing(), List.of());
        if (snapshot == null) return new Frame(true, Value.missing(), List.of());
        Value value = snapshot.selection();
        if (value.state() == State.KNOWN) {
            String id = value.id();
            if (snapshot.options().stream().noneMatch(o -> o.id().equals(id) && o.visible() && o.available()))
                value = Value.unavailable();
        }
        List<Row> rows = new ArrayList<>();
        for (Option o : snapshot.options()) if (o.visible())
            rows.add(new Row(o.id(), o.available(), o.available() && o.id().equals(value.id())));
        return new Frame(true, value, rows);
    }
    // A simulated binding callback is deliberately inert, even for a visible token.
    CallbackResult bindingCallback(String ignoredId, boolean ignoredChecked) {
        return CallbackResult.IGNORED_DISPLAY_ONLY;
    }
}
