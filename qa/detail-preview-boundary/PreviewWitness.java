import java.util.*;
import java.util.function.Consumer;

/**
 * Test-only model of a passive original adapter observation. No Android/AndroidX,
 * owner, loader, callbacks to app actions, or runtime hooks. The only receiver
 * argument is an immutable JDK String. Not a renderer or fresh-data authority.
 * All calls are host-thread confined; foreign-thread calls fail closed.
 */
final class PreviewWitness implements AutoCloseable {
    private final Thread thread=Thread.currentThread();
    private Consumer<String> sink;
    private final long view;
    private long expected=-1, emitted=-1;
    private boolean closed;
    PreviewWitness(long view, Consumer<String> sink) {
        if(view<=0) throw new IllegalArgumentException();
        this.view=view; this.sink=Objects.requireNonNull(sink);
    }
    private boolean live(){return Thread.currentThread()==thread && !closed;}
    // Mark a binding invalidation, not an owner request or data-ready event.
    boolean invalidate(long view,long serial){
        if(!live() || this.view!=view || serial<0 || serial<=expected)return false;
        expected=serial;return true;
    }
    // Inputs are synthetic *post-transform* observations. The original adapter
    // and binding must establish them in a later real runtime gate.
    boolean observe(long view,long serial,boolean settled,boolean sameAdapter,
                    boolean showAll,String[] ids,String[] labels,boolean[] selected){
        if(!live() || this.view!=view || serial!=expected || serial==emitted ||
           serial<0 || !settled || !sameAdapter || ids==null || labels==null || selected==null ||
           ids.length>5 || labels.length!=ids.length || selected.length!=ids.length)return false;
        Set<String> exact=new HashSet<>();
        Set<Long> numeric=new HashSet<>();
        StringBuilder b=new StringBuilder("OBSERVED_UNVERIFIED|").append(view).append('|')
            .append(serial).append('|').append(showAll?1:0).append('|').append(ids.length);
        for(int i=0;i<ids.length;i++){
            String id=ids[i],label=labels[i];
            if(id==null || id.isEmpty() || id.length()>512 || !exact.add(id) ||
               label==null || label.length()>256 || label.indexOf(0)>=0)return false;
            long stable;
            try{stable=Long.parseLong(id);}catch(NumberFormatException e){stable=i;}
            // Never manufacture a distinct stable ID or deduplicate native rows.
            if(!numeric.add(stable))return false;
            b.append('|').append(selected[i]?1:0).append(':').append(label.length()).append(':').append(label);
        }
        // No IDs, row objects, mutable array, native listeners, or action handles
        // cross the boundary. No loaded/empty/completion inference.
        emitted=serial;
        sink.accept(b.toString());
        return true;
    }
    @Override public void close(){
        if(Thread.currentThread()!=thread) throw new IllegalStateException("host thread only");
        if(closed)return;
        closed=true;sink=null;
    }
}
