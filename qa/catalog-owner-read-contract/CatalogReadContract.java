package cp.qa.catalog;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Host-only synthetic contract. Not a production owner implementation or authorization API. */
final class CatalogReadContract {
    static final int MAX_ROWS = 24;
    enum Status { OBSERVED, EMPTY, UNAVAILABLE, STALE }
    record Row(String nb, String rootSeries, String season, String episode, String title, String status) {}
    record Display(String key, String season, String episode, String title, String status) {}
    static final class Lease { private Lease() {} }
    static final class Ticket {
        final Lease lease;
        final long serial;
        final String root;
        private Ticket(Lease lease, long serial, String root) {
            this.lease = lease; this.serial = serial; this.root = root;
        }
    }
    static final class View {
        final Status status;
        final List<Display> rows;
        private final Lease lease;
        private final long serial;
        private View(Status status, List<Display> rows, Lease lease, long serial) {
            this.status = status; this.rows = List.copyOf(rows); this.lease = lease; this.serial = serial;
        }
    }
    private Lease current;
    private String root;
    private long serial, submitted = -1, keySerial;
    private Ticket running;
    // Native-only exact IDs, bounded by one current snapshot. Never authority for an action.
    private Map<String,String> keys = Map.of();

    synchronized Lease attach() {
        current = new Lease();
        root = null;
        keys = Map.of();
        serial = Math.incrementExact(serial);
        // Deliberately retain running, even when the old renderer is gone.
        return current;
    }
    synchronized boolean detach(Lease lease) {
        if (lease == null || lease != current) return false;
        current = null; root = null; keys = Map.of();
        serial = Math.incrementExact(serial);
        return true;
    }
    static boolean valid(String s, int max, boolean allowEmpty) {
        return s != null && (allowEmpty || !s.isBlank()) && s.length() <= max &&
            s.indexOf(0) < 0 && StandardCharsets.UTF_8.newEncoder().canEncode(s);
    }
    synchronized boolean select(Lease lease, String exactRoot) {
        if (lease == null || lease != current || !valid(exactRoot,512,false) || exactRoot.equals(root)) return false;
        root = exactRoot;
        keys = Map.of();
        serial = Math.incrementExact(serial);
        return true;
    }
    synchronized boolean refresh(Lease lease) {
        if (lease == null || lease != current || root == null || running != null || submitted != serial) return false;
        serial = Math.incrementExact(serial);
        return true;
    }
    synchronized Ticket begin(Lease lease) {
        if (lease == null || lease != current || root == null || running != null || submitted == serial) return null;
        submitted = serial;
        return running = new Ticket(lease,serial,root);
    }
    private View view(Ticket t, Status state, List<Display> data) {
        return new View(state,data,t.lease,t.serial);
    }
    synchronized View complete(Ticket t, List<Row> source) {
        if (t == null || running != t) return null;
        running = null;
        if (t.lease != current || t.serial != serial || !Objects.equals(t.root,root))
            return view(t,Status.STALE,List.of());
        if (source == null || source.size() > MAX_ROWS) return view(t,Status.UNAVAILABLE,List.of());
        // Entire bounded snapshot must validate before committing key changes. No partial projection.
        List<Row> copy = new ArrayList<>(source);
        if (copy.size() > MAX_ROWS) return view(t,Status.UNAVAILABLE,List.of());
        Set<String> seen = new HashSet<>();
        for (Row row : copy) {
            if (row == null || !valid(row.nb(),512,false) || !t.root.equals(row.rootSeries()) ||
                !valid(row.season(),64,true) || !valid(row.episode(),64,true) ||
                !valid(row.title(),256,true) || !valid(row.status(),32,true) || !seen.add(row.nb()))
                return view(t,Status.UNAVAILABLE,List.of());
        }
        Map<String,String> next = new HashMap<>();
        List<Display> projected = new ArrayList<>();
        for (Row row : copy) {
            String key = keys.get(row.nb());
            if (key == null) { keySerial = Math.incrementExact(keySerial); key = "qa-row-" + keySerial; }
            next.put(row.nb(),key);
            projected.add(new Display(key,row.season(),row.episode(),row.title(),row.status()));
        }
        keys = Map.copyOf(next);
        return view(t,copy.isEmpty() ? Status.EMPTY : Status.OBSERVED,projected);
    }
    synchronized boolean deliverable(Lease lease, View v) {
        return lease != null && lease == current && v != null && v.lease == lease &&
            v.serial == serial && v.status != Status.STALE;
    }
}
