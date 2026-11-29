package cp.qa.catalog;

import java.util.*;
import static cp.qa.catalog.CatalogReadContract.Status.*;

public final class CatalogReadContractTest {
    private static int checks;
    private static void need(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
    private static CatalogReadContract.Row row(String id,String root,String season,String episode,String state) {
        return new CatalogReadContract.Row(id,root,season,episode,"Synthetic title",state);
    }
    public static void main(String[] args) {
        CatalogReadContract g = new CatalogReadContract();
        var a = g.attach();
        need(g.begin(a)==null,"no selection no read");
        need(!g.select(a," ")&&!g.select(a,"a\u0000b"),"invalid root rejected");
        need(g.select(a,"root-A"),"select root A");
        need(!g.select(a,"root-A"),"recomposition same root no new selection");
        var t = g.begin(a);
        need(t!=null&&g.begin(a)==null&&!g.refresh(a),"one running ticket");
        var v = g.complete(t,List.of(row("01","root-A","01","03","idle"),row("1","root-A","01","03","idle")));
        need(v.status==OBSERVED&&g.deliverable(a,v)&&v.rows.size()==2,"same display labels distinct exact IDs");
        need(!v.rows.get(0).key().equals(v.rows.get(1).key()),"no numeric ID normalization collision");
        need(g.complete(t,List.of())==null&&g.begin(a)==null,"duplicate completion or read rejected");
        String key1=v.rows.get(0).key(),key2=v.rows.get(1).key();
        need(g.refresh(a)&&!g.deliverable(a,v),"explicit refresh invalidates queued old delivery");
        t=g.begin(a);
        var changed=g.complete(t,List.of(row("1","root-A","01","03","active"),row("01","root-A","01","03","done")));
        need(changed.rows.get(0).key().equals(key2)&&changed.rows.get(1).key().equals(key1),"status and reorder preserve exact keys");
        need(g.refresh(a),"refresh for late-result case");
        t=g.begin(a);
        need(g.select(a,"root-B")&&g.begin(a)==null,"navigation invalidates result but keeps worker occupied");
        need(g.complete(t,List.of(row("01","root-A","01","03","idle"))).status==STALE,"late A not shown under B");
        var bTicket=g.begin(a);
        need(bTicket!=null&&g.complete(t,List.of())==null&&g.begin(a)==null,"old completion cannot release newer read");
        var bView=g.complete(bTicket,List.of(row("01","root-B","special","extra","idle")));
        need(bView.status==OBSERVED&&bView.rows.get(0).season().equals("special")&&bView.rows.get(0).episode().equals("extra"),"opaque display labels preserved");
        need(!bView.rows.get(0).key().equals(key1),"no cross-root key reuse");
        need(g.refresh(a),"refresh for replacement case");
        var old=g.begin(a);
        need(g.detach(a)&&!g.deliverable(a,bView),"detached renderer invalidates queued delivery");
        var b=g.attach();
        need(g.select(b,"root-B")&&g.begin(b)==null&&!g.detach(a),"old lease cannot detach replacement or release worker");
        need(g.complete(old,List.of()).status==STALE,"retired lease completion stale");
        var fresh=g.begin(b);
        need(fresh!=null&&g.complete(fresh,List.of()).status==EMPTY,"valid empty distinct from unavailable");
        need(g.refresh(b),"refresh for invalid snapshot");
        var bad=g.complete(g.begin(b),List.of(row("1","root-A","1","1","idle")));
        need(bad.status==UNAVAILABLE&&bad.rows.isEmpty(),"wrong parent fails whole snapshot");
        need(g.refresh(b),"refresh duplicate case");
        bad=g.complete(g.begin(b),List.of(row("1","root-B","1","1","idle"),row("1","root-B","2","1","done")));
        need(bad.status==UNAVAILABLE&&bad.rows.isEmpty(),"duplicate exact ID fails whole snapshot");
        need(g.refresh(b),"refresh oversized case");
        var tooMany=new ArrayList<CatalogReadContract.Row>();
        for(int i=0;i<25;i++) tooMany.add(row("id-"+i,"root-B","1",""+i,"idle"));
        bad=g.complete(g.begin(b),tooMany);
        need(bad.status==UNAVAILABLE&&bad.rows.isEmpty(),"bounded snapshot refuses 25 rows");
        need(g.refresh(b),"refresh unavailable case");
        need(g.complete(g.begin(b),null).status==UNAVAILABLE,"missing owner data not empty");
        need(g.refresh(b),"refresh malformed case");
        bad=g.complete(g.begin(b),List.of(row("x\u0000","root-B","1","1","idle")));
        need(bad.status==UNAVAILABLE,"malformed exact ID rejected");
        need(g.refresh(b),"refresh successful recovery");
        var recovered=g.complete(g.begin(b),List.of(row("x","root-B","1","1","idle")));
        need(recovered.status==OBSERVED&&g.deliverable(b,recovered),"explicit retry after unavailable recovers");
        need(g.detach(b)&&!g.deliverable(b,recovered),"final delivery requires current lease");
        System.out.println("CP_QA_CATALOG_CONTRACT_PASS checks="+checks);
    }
}
