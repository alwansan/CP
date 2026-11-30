import java.util.Arrays;
import java.util.Objects;

final class CountDisplayTest {
    private static final CountDisplay.Channel[] C = CountDisplay.Channel.values();
    private static long assertions, combinations, orders, domains, rejects, invalids, callbacks;
    private record Case(CountDisplay.Value value, String expected) {}
    private static CountDisplay.Value v(CountDisplay.Kind k, Integer n) { return new CountDisplay.Value(k, n); }
    private static Case k(int n, String expected) { return new Case(v(CountDisplay.Kind.KNOWN, n), expected); }
    private static Case d(int n, String expected) { return new Case(v(CountDisplay.Kind.DEFAULTED, n), expected); }
    private static final Case U = new Case(v(CountDisplay.Kind.UNKNOWN, null), "UNKNOWN");
    private static final Case M = new Case(v(CountDisplay.Kind.MISSING, null), "MISSING");
    private static final Case I = new Case(v(CountDisplay.Kind.INVALID, -9), "INVALID -9");
    private static final Case[][] CASES = {
        {U,M,I,d(2,"DEFAULTED 2"),k(3,"KNOWN 3"),k(5,"KNOWN 5"),k(6,"INVALID 6")},
        {U,M,I,d(3,"DEFAULTED 3"),k(2,"KNOWN 2"),k(5,"KNOWN 5"),k(0,"INVALID 0")},
        {U,M,I,d(2,"INVALID 2"),k(2,"RAW 2"),k(8,"RAW 8"),k(-1,"RAW -1")},
        {U,M,I,d(2,"DEFAULTED 2"),k(2,"KNOWN 2"),k(8,"KNOWN 8"),k(9,"INVALID 9")},
        {U,M,I,d(3,"DEFAULTED 3"),k(2,"KNOWN 2"),k(5,"KNOWN 5"),k(8,"INVALID 8")},
        {U,M,I,d(0,"INVALID 0"),k(0,"KNOWN 0"),k(8,"KNOWN 8"),k(-1,"INVALID -1")}
    };
    private static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError("assertion " + assertions); }
    private static CountDisplay.Observation o(String scope, long gen, int i, long rev, CountDisplay.Value val) {
        return new CountDisplay.Observation(scope, gen, C[i], rev, val);
    }
    private static void slot(CountDisplay.Frame f, int i, long rev, String label) {
        CountDisplay.Slot s = f.get(C[i]);
        check(s.revision() == rev);
        check(s.label().equals(label));
        String kind = label.split(" ")[0];
        check(s.value().kind().name().equals(kind.equals("RAW") ? "KNOWN" : kind));
        int space = label.indexOf(' ');
        check(Objects.equals(s.value().number(), space < 0 ? null : Integer.valueOf(label.substring(space + 1))));
    }
    private static void ignored(CountDisplay m, CountDisplay.Frame expected, int i) {
        for (boolean fromUser : new boolean[]{false,true}) {
            check(Objects.equals(expected, m.bindingCallback(C[i], Integer.MAX_VALUE, fromUser)));
            callbacks++;
        }
    }
    private static void scenario(Case[] vals, int[] order) {
        CountDisplay m = new CountDisplay("fixture", 1);
        CountDisplay.Frame initial = m.render();
        boolean[] seen = new boolean[6];
        for (int i : order) {
            check(m.accept(o("fixture",1,i,1,vals[i].value())));
            seen[i] = true;
            CountDisplay.Frame frame = m.render();
            for (int j=0;j<6;j++) slot(frame,j,seen[j]?1:0,seen[j]?vals[j].expected():"UNKNOWN");
            ignored(m, frame, i);
        }
        for (int i=0;i<6;i++) slot(initial,i,0,"UNKNOWN");
        CountDisplay.Frame end = m.render();
        m.hide(); check(m.render()==null); ignored(m,null,0);
        m.show(); check(end.equals(m.render()));
    }
    private static void grid(int pos, Case[] vals) {
        if (pos==6) { scenario(vals,new int[]{0,1,2,3,4,5}); combinations++; return; }
        for (Case c: CASES[pos]) { vals[pos]=c; grid(pos+1,vals); }
    }
    private static void permute(Case[] vals, int[] order, boolean[] used, int pos) {
        if (pos==6) { scenario(vals,order); orders++; return; }
        for(int i=0;i<6;i++) if(!used[i]) { used[i]=true; order[pos]=i; permute(vals,order,used,pos+1); used[i]=false; }
    }
    private static void reject(CountDisplay m, CountDisplay.Observation o) {
        CountDisplay.Frame before=m.render(); check(!m.accept(o)); check(Objects.equals(before,m.render())); rejects++;
    }
    private static void invalid(Runnable r) {
        try { r.run(); throw new AssertionError("accepted malformed constructor"); }
        catch (IllegalArgumentException | NullPointerException expected) { invalids++; }
    }
    public static void main(String[] args) {
        grid(0,new Case[6]);
        Case[][] frames = {
            {d(2,"DEFAULTED 2"),d(3,"DEFAULTED 3"),M,k(8,"KNOWN 8"),k(5,"KNOWN 5"),k(8,"KNOWN 8")},
            {k(2,"KNOWN 2"),k(2,"KNOWN 2"),k(2,"RAW 2"),k(2,"KNOWN 2"),k(2,"KNOWN 2"),k(2,"KNOWN 2")},
            {U,M,I,k(9,"INVALID 9"),U,k(0,"KNOWN 0")},
            {I,U,k(8,"RAW 8"),M,k(1,"KNOWN 1"),k(Integer.MAX_VALUE,"KNOWN 2147483647")}
        };
        for(Case[] f:frames) permute(f,new int[6],new boolean[6],0);
        int[] nums={Integer.MIN_VALUE,-1,0,1,2,3,4,5,6,7,8,9,Integer.MAX_VALUE};
        int[] min={1,1,Integer.MIN_VALUE,1,1,0}, max={5,5,Integer.MAX_VALUE,8,5,Integer.MAX_VALUE};
        for(int i=0;i<6;i++) {
            CountDisplay m=new CountDisplay("fixture",1);
            long rev=0;
            for(int n:nums) for(boolean def:new boolean[]{false,true}) {
                boolean ok=n>=min[i]&&n<=max[i]&&(!def||i!=2&&i!=5);
                String label=(!ok?"INVALID":def?"DEFAULTED":i==2?"RAW":"KNOWN")+" "+n;
                check(m.accept(o("fixture",1,i,++rev,v(def?CountDisplay.Kind.DEFAULTED:CountDisplay.Kind.KNOWN,n))));
                slot(m.render(),i,rev,label); domains++;
                for(int j=0;j<6;j++) if(j!=i) slot(m.render(),j,0,"UNKNOWN");
            }
            check(m.accept(o("fixture",1,i,++rev,v(CountDisplay.Kind.INVALID,null)))); slot(m.render(),i,rev,"INVALID"); domains++;
            reject(m,o("other",1,i,Long.MAX_VALUE,U.value()));
            reject(m,o("fixture",2,i,Long.MAX_VALUE,U.value()));
            reject(m,o("fixture",1,i,rev,M.value()));
            reject(m,o("fixture",1,i,rev-1,M.value()));
            reject(m,null);
            m.hide(); check(m.accept(o("fixture",1,i,Long.MAX_VALUE,M.value()))); ignored(m,null,i);
            reject(m,o("fixture",1,i,Long.MAX_VALUE,U.value()));
            m.show(); slot(m.render(),i,Long.MAX_VALUE,"MISSING");
            CountDisplay next=new CountDisplay("fixture",2);
            reject(next,o("fixture",1,i,Long.MAX_VALUE,M.value()));
            slot(next.render(),i,0,"UNKNOWN");
            check(next.accept(o("fixture",2,i,1,U.value()))); slot(next.render(),i,1,"UNKNOWN");
        }
        invalid(()->new CountDisplay(null,1)); invalid(()->new CountDisplay(" ",1)); invalid(()->new CountDisplay("x",0));
        invalid(()->v(null,1)); invalid(()->v(CountDisplay.Kind.KNOWN,null)); invalid(()->v(CountDisplay.Kind.DEFAULTED,null));
        invalid(()->v(CountDisplay.Kind.UNKNOWN,1)); invalid(()->v(CountDisplay.Kind.MISSING,1));
        invalid(()->o("fixture",1,0,0,U.value())); invalid(()->o("fixture",-1,0,1,U.value()));
        invalid(()->o("fixture",1,0,1,null)); invalid(()->new CountDisplay.Observation("fixture",1,null,1,U.value()));
        CountDisplay.Frame immutable=new CountDisplay("fixture",1).render();
        try { immutable.slots().clear(); throw new AssertionError("mutable frame"); } catch(UnsupportedOperationException expected) { assertions++; }
        check(Arrays.equals(C,new CountDisplay.Channel[]{CountDisplay.Channel.DISPLAY,CountDisplay.Channel.DRAFT,CountDisplay.Channel.PERSISTED,CountDisplay.Channel.QUEUE_DESIRED,CountDisplay.Channel.WORKER_BOUND,CountDisplay.Channel.ACTIVE}));
        System.out.printf("CP_SYNTHETIC_CONCURRENT_COUNT_DISPLAY_PASS combinations=%d orders=%d domain_cases=%d rejected=%d invalid_constructors=%d ignored_callbacks=%d assertions=%d%n",combinations,orders,domains,rejects,invalids,callbacks,assertions);
    }
}
