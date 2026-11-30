import java.util.*;

public final class FilterDisplayTest {
    static int assertions, cases, combinations, staleAttempts, callbacks;
    static final String OWNER = "o-71", A = "q-18", B = "q-93", X = "v-07", Y = "v-42", Z = "v-66";
    static final FilterDisplay.Context C1 = new FilterDisplay.Context(OWNER, A, 1);
    static final FilterDisplay.Context C2 = new FilterDisplay.Context(OWNER, B, 2);
    static final FilterDisplay.Context C3 = new FilterDisplay.Context(OWNER, A, 3);
    static void check(boolean ok, String why) {
        assertions++;
        if (!ok) throw new AssertionError(why);
    }
    static FilterDisplay fresh() {
        var d = new FilterDisplay(OWNER);
        check(d.enter(C1, true), "context admitted");
        d.show();
        return d;
    }
    static FilterDisplay.Option option(String id, boolean visible, boolean available) {
        return new FilterDisplay.Option(id, visible, available);
    }
    static FilterDisplay.Snapshot snap(FilterDisplay.Context c, long g, boolean approved,
                                       List<FilterDisplay.Option> opts, FilterDisplay.Value value) {
        return new FilterDisplay.Snapshot(c, g, approved, opts, value);
    }
    static FilterDisplay.Snapshot known(FilterDisplay.Context c, long g, String id) {
        return snap(c, g, true, List.of(option(X, true, true), option(Y, true, true)), FilterDisplay.Value.known(id));
    }
    static void rejected(FilterDisplay d, FilterDisplay.Snapshot s) {
        var before = d.render();
        check(!d.receive(s), "reject late or invalid snapshot");
        check(d.render().equals(before), "rejection preserves display");
        staleAttempts++;
    }
    static void callback(FilterDisplay d, String id, boolean checked) {
        var before = d.render();
        check(d.bindingCallback(id, checked) == FilterDisplay.CallbackResult.IGNORED_DISPLAY_ONLY, "no action");
        check(d.render().equals(before), "binding does not change display");
        callbacks++;
    }
    static void projectionMatrix() {
        var values = List.of(FilterDisplay.Value.missing(), FilterDisplay.Value.unavailable(),
                FilterDisplay.Value.known(X), FilterDisplay.Value.known(Y), FilterDisplay.Value.known(Z));
        for (int mask = 0; mask < 16; mask++) for (var value : values) {
            var d = fresh();
            boolean xv = (mask & 1) != 0, xa = (mask & 2) != 0;
            boolean yv = (mask & 4) != 0, ya = (mask & 8) != 0;
            check(d.receive(snap(C1, 0, true, List.of(option(X, xv, xa), option(Y, yv, ya)), value)), "admit fixture");
            var frame = d.render();
            var expected = value;
            if (value.state() == FilterDisplay.State.KNOWN &&
                    !(X.equals(value.id()) && xv && xa) && !(Y.equals(value.id()) && yv && ya))
                expected = FilterDisplay.Value.unavailable();
            check(frame.showing(), "visible frame");
            check(frame.selection().equals(expected), "exact supplied state or unavailable");
            var rows = new ArrayList<FilterDisplay.Row>();
            if (xv) rows.add(new FilterDisplay.Row(X, xa, xa && X.equals(expected.id())));
            if (yv) rows.add(new FilterDisplay.Row(Y, ya, ya && Y.equals(expected.id())));
            check(frame.rows().equals(rows), "only supplied visible rows; no hidden selection");
            check(d.render().equals(frame), "redraw stable");
            for (String id : List.of(X, Y, Z)) for (boolean checked : List.of(false, true)) callback(d, id, checked);
            d.hide();
            check(!d.render().showing() && d.render().rows().isEmpty() && d.render().selection().equals(FilterDisplay.Value.missing()), "hidden frame empty");
            callback(d, X, true);
            d.show();
            check(d.render().equals(frame), "return exact state");
            combinations++;
        }
        cases++;
    }
    static void generationsAndScope() {
        var d = fresh();
        check(d.render().selection().equals(FilterDisplay.Value.missing()), "no snapshot is missing");
        check(d.receive(known(C1, 4, X)), "initial generation");
        rejected(d, known(C1, 3, Y));
        rejected(d, known(C1, 4, Y));
        rejected(d, known(C2, 99, Y));
        check(d.receive(known(C1, 5, Y)), "same options new selection");
        check(d.render().selection().equals(FilterDisplay.Value.known(Y)), "selection reconciled");
        d.hide();
        check(d.receive(known(C1, 6, X)), "newer hidden snapshot accepted");
        rejected(d, known(C1, 5, Y));
        check(d.render().rows().isEmpty(), "no hidden rendering");
        d.show();
        check(d.render().selection().equals(FilterDisplay.Value.known(X)), "reentry latest state");
        check(d.enter(C2, true), "new supplied context");
        check(d.render().rows().isEmpty() && d.render().selection().equals(FilterDisplay.Value.missing()), "no carry across scope");
        rejected(d, known(C1, 100, X));
        check(d.receive(known(C2, 0, Y)), "new context generation starts at zero");
        check(!d.enter(C1, true) && !d.enter(C2, true), "stale or equal context rejected");
        check(d.render().selection().equals(FilterDisplay.Value.known(Y)), "rejected context preserves state");
        check(d.enter(C3, true), "return same scope with new epoch");
        rejected(d, known(C1, 1000, X));
        rejected(d, known(C2, 1000, Y));
        check(d.receive(known(C3, 0, Y)), "current epoch accepted");
        cases++;
    }
    static void admissionAndCopies() {
        var d = fresh();
        check(!d.enter(C2, false), "unapproved context");
        var foreign = new FilterDisplay.Context("o-00", A, 99);
        check(!d.enter(foreign, true), "wrong owner context");
        rejected(d, known(foreign, 0, X));
        rejected(d, snap(C1, 10, false, List.of(option(X, true, true)), FilterDisplay.Value.known(X)));
        rejected(d, known(C1, -1, X));
        rejected(d, snap(C1, 20, true, List.of(option(X, true, true), option(X, false, false)), FilterDisplay.Value.known(X)));
        var input = new ArrayList<>(List.of(option(X, true, true), option(Y, false, true)));
        var supplied = snap(C1, 0, true, input, FilterDisplay.Value.known(X));
        input.clear();
        check(d.receive(supplied), "invalid high generations do not poison watermark");
        check(d.render().rows().equals(List.of(new FilterDisplay.Row(X, true, true))), "snapshot defensive copy");
        try { d.render().rows().clear(); throw new AssertionError("mutable rows"); }
        catch (UnsupportedOperationException expected) { check(true, "immutable output"); }
        check(d.receive(snap(C1, 1, true, List.of(), FilterDisplay.Value.missing())), "missing transition");
        check(d.render().selection().equals(FilterDisplay.Value.missing()), "missing does not retain selection");
        check(d.receive(snap(C1, 2, true, List.of(), FilterDisplay.Value.unavailable())), "unavailable transition");
        check(d.render().selection().equals(FilterDisplay.Value.unavailable()), "unavailable distinct from missing");
        cases++;
    }
    static void visibilityTransitions() {
        var d = fresh();
        check(d.receive(known(C1, 0, X)), "initial known");
        check(d.receive(snap(C1, 1, true, List.of(option(X, false, true), option(Y, true, true)), FilterDisplay.Value.known(X))), "owner hides token");
        check(d.render().equals(new FilterDisplay.Frame(true, FilterDisplay.Value.unavailable(), List.of(new FilterDisplay.Row(Y, true, false)))), "no hidden ID or invented alternative");
        callback(d, X, true);
        check(d.receive(snap(C1, 2, true, List.of(option(X, true, false), option(Y, true, true)), FilterDisplay.Value.known(X))), "owner supplies unavailable option");
        check(d.render().selection().equals(FilterDisplay.Value.unavailable()) && d.render().rows().get(0).equals(new FilterDisplay.Row(X, false, false)), "unavailable row not selected");
        check(d.receive(known(C1, 3, X)), "owner supplies known again");
        check(d.render().selection().equals(FilterDisplay.Value.known(X)), "known restored only by supplied snapshot");
        cases++;
    }
    public static void main(String[] args) {
        projectionMatrix(); generationsAndScope(); admissionAndCopies(); visibilityTransitions();
        System.out.printf("CP_FILTER_DISPLAY_ONLY_PASS cases=%d assertions=%d combinations=%d rejected_snapshots=%d ignored_binding_callbacks=%d%n", cases, assertions, combinations, staleAttempts, callbacks);
    }
}
