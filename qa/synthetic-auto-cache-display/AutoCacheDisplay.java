final class AutoCacheDisplay {
    enum Preference { MISSING, UNAVAILABLE, ENABLED, DISABLED }
    enum Schedule { MISSING, UNAVAILABLE, NOT_REGISTERED, REGISTERED, QUEUED }
    enum ExecutionState { MISSING, UNAVAILABLE, IDLE, RUNNING, ENDED }
    enum ReceiptState { MISSING, UNAVAILABLE, UNCONFIRMED, SUCCEEDED, FAILED, CANCELLED, SKIPPED_BUSY, UNBOUND }
    record Scope(String token, long generation) {
        Scope { if (token == null || token.isBlank() || generation < 0) throw new IllegalArgumentException(); }
    }
    record Observation<T>(Scope scope, long revision, T value) {
        Observation { if (scope == null || revision < 0 || value == null) throw new IllegalArgumentException(); }
    }
    record Execution(ExecutionState state, String operation) {
        Execution {
            if (state == null) throw new IllegalArgumentException();
            validateOperation(state == ExecutionState.RUNNING || state == ExecutionState.ENDED, operation);
        }
    }
    record Receipt(ReceiptState state, String operation) {
        Receipt {
            if (state == null || state == ReceiptState.UNBOUND) throw new IllegalArgumentException();
            validateOperation(state != ReceiptState.MISSING && state != ReceiptState.UNAVAILABLE, operation);
        }
    }
    private static void validateOperation(boolean required, String operation) {
        if (required ? operation == null || operation.isBlank() : operation != null)
            throw new IllegalArgumentException();
    }
    record Frame(Preference preference, Schedule schedule, ExecutionState execution, ReceiptState receipt) {}
    private final Scope scope;
    private Observation<Preference> preference;
    private Observation<Schedule> schedule;
    private Observation<Execution> execution;
    private Observation<Receipt> receipt;
    private boolean visible;
    AutoCacheDisplay(Scope scope) { this.scope = java.util.Objects.requireNonNull(scope); }
    private <T> boolean newer(Observation<T> current, Observation<T> supplied) {
        return supplied != null && scope.equals(supplied.scope()) &&
            (current == null || supplied.revision() > current.revision());
    }
    boolean admitPreference(Observation<Preference> supplied) {
        if (!newer(preference, supplied)) return false;
        preference = supplied; return true;
    }
    boolean admitSchedule(Observation<Schedule> supplied) {
        if (!newer(schedule, supplied)) return false;
        schedule = supplied; return true;
    }
    boolean admitExecution(Observation<Execution> supplied) {
        if (!newer(execution, supplied)) return false;
        execution = supplied; return true;
    }
    boolean admitReceipt(Observation<Receipt> supplied) {
        if (!newer(receipt, supplied)) return false;
        receipt = supplied; return true;
    }
    void show() { visible = true; }
    void hide() { visible = false; }
    Frame render() {
        if (!visible) return null;
        Preference p = preference == null ? Preference.MISSING : preference.value();
        Schedule s = schedule == null ? Schedule.MISSING : schedule.value();
        Execution e = execution == null ? new Execution(ExecutionState.MISSING, null) : execution.value();
        Receipt r = receipt == null ? new Receipt(ReceiptState.MISSING, null) : receipt.value();
        ReceiptState displayed = r.operation() == null || r.operation().equals(e.operation())
            ? r.state() : ReceiptState.UNBOUND;
        return new Frame(p, s, e.state(), displayed);
    }
    Frame onBindingChanged(boolean ignored) { return render(); }
}
