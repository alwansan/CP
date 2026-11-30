final class DiagnosticDisplay {
    enum Recording { MISSING, UNAVAILABLE, ENABLED, DISABLED }
    enum Cleanup { MISSING, UNAVAILABLE, PENDING, COMPLETED, FAILED }
    record Scope(String id, long generation) {
        Scope { if (id == null || id.isBlank() || generation < 0) throw new IllegalArgumentException(); }
    }
    record Snapshot(Scope scope, long revision, Recording recording, Cleanup cleanup) {
        Snapshot {
            if (scope == null || revision < 0 || recording == null || cleanup == null)
                throw new IllegalArgumentException();
        }
    }
    record Frame(Recording recording, Cleanup cleanup) {}
    private final Scope scope;
    private Snapshot accepted;
    private boolean visible;
    DiagnosticDisplay(Scope scope) { this.scope = java.util.Objects.requireNonNull(scope); }
    boolean admit(Snapshot candidate) {
        if (candidate == null || !scope.equals(candidate.scope()) ||
            (accepted != null && candidate.revision() <= accepted.revision())) return false;
        accepted = candidate;
        return true;
    }
    void show() { visible = true; }
    void hide() { visible = false; }
    Frame render() {
        if (!visible) return null;
        return accepted == null ? new Frame(Recording.MISSING, Cleanup.MISSING)
            : new Frame(accepted.recording(), accepted.cleanup());
    }
    // A simulated binding callback is not an intent and has no destination.
    Frame onBindingChanged(boolean ignored) { return render(); }
}
