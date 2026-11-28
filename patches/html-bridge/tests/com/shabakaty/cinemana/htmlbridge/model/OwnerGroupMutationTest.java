package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import java.util.concurrent.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation.Status.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation.Action.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerProcessReads.Submission.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerPageSession.Move.*;

public final class OwnerGroupMutationTest {
    static int checks;
    static void ok(boolean b){checks++;if(!b)throw new AssertionError("mutation assertion "+checks);}
    static OwnerGroupMutation.Snapshot snap(int id,String name,String image,String... keys)throws Exception{
        List<OwnerGroupMutation.Member> rows=new ArrayList<>();
        for(String key:keys)rows.add(new OwnerGroupMutation.Member(key,key.charAt(key.length()-1)));
        return new OwnerGroupMutation.Snapshot(new OwnerGroupRead.NativeRow(id,name),image,rows);
    }
    static final class Fixture implements OwnerGroupMutation.Source,OwnerGroupRead.Source,OwnerPageRead.Source{
        Map<Integer,OwnerGroupMutation.Snapshot> data=new TreeMap<>();
        int begins,writes,ends,marks;
        String fail="";
        CountDownLatch entered,release;
        Fixture()throws Exception{reset();}
        void reset()throws Exception{data.clear();data.put(1,snap(1,"same","image A","row1","row2"));data.put(2,snap(2,"same","image B","row3"));data.put(3,snap(3,"empty",""));}
        public void checkOwnerWorker(){}
        public List<OwnerGroupRead.NativeRow> page(Integer c){
            List<OwnerGroupRead.NativeRow> rows=new ArrayList<>();
            for(OwnerGroupMutation.Snapshot s:data.values())if(c==null||s.group.id>c)rows.add(s.group);
            return rows;
        }
        public List<BoundedDownloadRead.AppRow> page(String c){return Collections.emptyList();}
        public BoundedDownloadRead.TransferRow transfer(int id){throw new AssertionError("no transfer");}
        public OwnerGroupMutation.Transaction begin()throws Exception{
            begins++;if(fail.equals("begin"))throw new Exception("begin");
            if(fail.equals("beginUnknown"))throw new OwnerGroupCreate.UncertainTransactionException(new Exception());
            final Map<Integer,OwnerGroupMutation.Snapshot> local=new TreeMap<>(data);
            return new OwnerGroupMutation.Transaction(){
                boolean marked;
                public OwnerGroupMutation.Snapshot snapshot(int id)throws Exception{
                    if(fail.equals("bound"))throw new OwnerGroupMutation.UnsupportedWitness();
                    return local.get(id);
                }
                public int rename(OwnerGroupMutation.Snapshot before,String name)throws Exception{
                    writes++;local.put((int)before.group.id,before.renamed(name));
                    if(entered!=null){entered.countDown();if(!release.await(5,TimeUnit.SECONDS))throw new Exception("release timeout");}
                    if(fail.equals("rename"))throw new Exception("after rename");
                    return fail.equals("count")?0:1;
                }
                public int unassign(int id)throws Exception{
                    writes++;OwnerGroupMutation.Snapshot before=local.get(id);
                    local.put(id,new OwnerGroupMutation.Snapshot(before.group,before.image,Collections.emptyList()));
                    if(fail.equals("unassign"))throw new Exception("after unassign");
                    return before.members.size();
                }
                public int delete(int id)throws Exception{
                    writes++;local.remove(id);
                    if(fail.equals("delete"))throw new Exception("after delete");
                    return 1;
                }
                public boolean unassigned(OwnerGroupMutation.Snapshot before){return !fail.equals("post")&&(!local.containsKey((int)before.group.id)||local.get((int)before.group.id).members.isEmpty());}
                public void markSuccessful()throws Exception{marks++;if(fail.equals("mark"))throw new Exception("mark");marked=true;}
                public void end()throws Exception{
                    ends++;if(marked)data=new TreeMap<>(local);
                    if(fail.equals("end"))throw new Exception("end");
                }
            };
        }
    }
    static OwnerGroupMutation.Prepared prepare(OwnerGroupMutation core,Fixture f,int id,OwnerGroupMutation.Action a,String name){
        OwnerGroupMutation.Preparation p=core.prepare(f.data.get(id).group,a,name);
        ok(p.status==PREPARED&&p.prepared!=null);return p.prepared;
    }
    static OwnerPageSession.View groups(OwnerProcessReads p,OwnerProcessReads.Lease l,long serial){
        final OwnerPageSession.View[] out={null};
        ok(p.submitGroups(l,serial,FIRST,v->out[0]=v)==ACCEPTED&&p.canDeliver(l,out[0]));return out[0];
    }
    static OwnerPageSession.MutationView prepare(OwnerProcessReads p,OwnerProcessReads.Lease l,long serial,String handle,OwnerGroupMutation.Action a,String name){
        final OwnerPageSession.MutationView[] out={null};
        ok(p.submitMutation(l,serial,handle,a,name,v->out[0]=v)==ACCEPTED&&p.canDeliverMutation(l,out[0]));
        ok(out[0].status==PREPARED&&OwnerGroupMutation.tokenShape(out[0].token));return out[0];
    }
    static OwnerPageSession.MutationView confirm(OwnerProcessReads p,OwnerProcessReads.Lease l,long serial,String token){
        final OwnerPageSession.MutationView[] out={null};
        ok(p.submitConfirmMutation(l,serial,token,v->out[0]=v)==ACCEPTED&&p.canDeliverMutation(l,out[0]));
        ok(out[0].token==null&&out[0].title==null);return out[0];
    }
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture();OwnerGroupMutation core=new OwnerGroupMutation(f);
        OwnerGroupMutation.Snapshot original=f.data.get(1),b=f.data.get(2);
        for(String name:new String[]{null,""," "," x","x ","x\n","\ud800",String.join("",Collections.nCopies(161,"a"))})
            ok(core.prepare(original.group,RENAME,name).status==INVALID);
        ok(core.prepare(original.group,DELETE,"not null").status==INVALID&&f.begins==0);
        f.fail="begin";ok(core.prepare(original.group,DELETE,null).status==UNAVAILABLE);f.fail="";
        f.fail="beginUnknown";ok(core.prepare(original.group,DELETE,null).status==UNKNOWN);f.fail="";
        f.fail="bound";ok(core.prepare(original.group,DELETE,null).status==UNSUPPORTED);f.fail="";
        f.fail="end";ok(core.prepare(original.group,DELETE,null).status==UNKNOWN);f.fail="";
        OwnerGroupMutation.Prepared p=prepare(core,f,1,RENAME,"renamed");
        ok(f.writes==0&&f.marks==0&&original.same(f.data.get(1)));
        for(String fail:new String[]{"rename","count","mark","end"}){
            f.fail=fail;OwnerGroupMutation.Status s=core.commit(p);
            ok(s==(fail.equals("mark")||fail.equals("end")?UNKNOWN:ROLLED_BACK));
            if(!fail.equals("end"))ok(original.same(f.data.get(1)));
            f.data.put(1,original);
        }
        f.fail="";
        f.data.put(1,snap(1,"same","changed","row1","row2"));int writes=f.writes;
        ok(core.commit(p)==STALE&&f.writes==writes);f.data.put(1,original);
        f.data.put(1,snap(1,"same","image A","row1"));ok(core.commit(p)==STALE&&f.writes==writes);f.data.put(1,original);
        f.data.put(1,snap(1,"different","image A","row1","row2"));ok(core.prepare(original.group,DELETE,null).status==STALE);f.data.put(1,original);
        ok(core.commit(p)==COMMITTED&&original.renamed("renamed").same(f.data.get(1))&&b.same(f.data.get(2)));
        p=prepare(core,f,1,DELETE,null);
        OwnerGroupMutation.Snapshot renamed=f.data.get(1);
        for(String fail:new String[]{"unassign","post","delete"}){
            f.fail=fail;ok(core.commit(p)==ROLLED_BACK&&renamed.same(f.data.get(1))&&b.same(f.data.get(2)));
        }
        f.fail="";ok(core.commit(p)==COMMITTED&&!f.data.containsKey(1)&&b.same(f.data.get(2)));
        ok(core.commit(prepare(core,f,3,DELETE,null))==COMMITTED&&f.data.size()==1);
        // Production bound/name policy (not just fake exceptions).
        List<OwnerGroupMutation.Member> tooMany=new ArrayList<>();
        for(int i=0;i<65;i++)tooMany.add(new OwnerGroupMutation.Member(String.format(Locale.ROOT,"r%03d",i),i));
        try{new OwnerGroupMutation.Snapshot(original.group,"",tooMany);ok(false);}catch(OwnerGroupMutation.UnsupportedWitness expected){ok(true);}
        try{snap(4," ","");ok(false);}catch(OwnerGroupMutation.UnsupportedWitness expected){ok(true);}
        try{snap(4,String.join("",Collections.nCopies(161,"x")),"");ok(false);}catch(OwnerGroupMutation.UnsupportedWitness expected){ok(true);}
        try{snap(4,"ok",String.join("",Collections.nCopies(4097,"x")));ok(false);}catch(OwnerGroupMutation.UnsupportedWitness expected){ok(true);}
        try{new OwnerGroupMutation.Member("bad key",0);ok(false);}catch(OwnerGroupMutation.UnsupportedWitness expected){ok(true);}

        f.reset();OwnerProcessReads proc=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),null,core,Runnable::run);
        OwnerProcessReads.Lease l=proc.attach();
        ok(proc.submitMutation(l,1,"810001",DELETE,null,v->{})==REJECTED);
        OwnerPageSession.View page=groups(proc,l,1);
        String handle=page.groupRows.get(0).selectionHandle,display=page.groupRows.get(0).displayKey;
        ok(proc.submitMutation(l,2,display,DELETE,null,v->{})==REJECTED);
        ok(proc.submitMutation(l,2,handle,RENAME," ",v->{})==REJECTED);
        OwnerPageSession.MutationView a=prepare(proc,l,2,handle,RENAME,"new");
        ok(a.memberCount==2&&"same".equals(a.title)&&"new".equals(a.newName)&&a.action==RENAME);
        ok(!proc.canDeliver(l,page)&&proc.submitConfirmMutation(l,3,handle,v->{})==REJECTED);
        ok(proc.cancelMutation(l,3,a.token)&&!proc.canDeliverMutation(l,a)&&proc.submitConfirmMutation(l,4,a.token,v->{})==REJECTED);
        page=groups(proc,l,4);ok(proc.submitMutation(l,5,handle,DELETE,null,v->{})==REJECTED);
        a=prepare(proc,l,5,page.groupRows.get(0).selectionHandle,RENAME,"new");
        ok(confirm(proc,l,6,a.token).status==COMMITTED&&"new".equals(f.data.get(1).group.name));
        ok(proc.submitConfirmMutation(l,7,a.token,v->{})==REJECTED&&proc.submitGroups(l,7,REFRESH,v->{})==REJECTED);
        page=groups(proc,l,7);a=prepare(proc,l,8,page.groupRows.get(0).selectionHandle,DELETE,null);
        page=groups(proc,l,9);ok(proc.submitConfirmMutation(l,10,a.token,v->{})==REJECTED);
        a=prepare(proc,l,10,page.groupRows.get(0).selectionHandle,DELETE,null);
        f.data.put(1,snap(1,"new","image A","row1"));writes=f.writes;
        ok(confirm(proc,l,11,a.token).status==STALE&&f.writes==writes);
        page=groups(proc,l,12);a=prepare(proc,l,13,page.groupRows.get(0).selectionHandle,DELETE,null);
        ok(proc.detach(l));l=proc.attach();ok(proc.submitConfirmMutation(l,1,a.token,v->{})==REJECTED);
        page=groups(proc,l,1);a=prepare(proc,l,2,page.groupRows.get(0).selectionHandle,DELETE,null);
        ok(confirm(proc,l,3,a.token).status==COMMITTED&&f.data.size()==2&&b.same(f.data.get(2)));

        // Queued confirmation is consumed, cannot run after a retired lease, and
        // retains the shared slot until the original worker actually returns.
        f.reset();List<Runnable> q=new ArrayList<>();
        OwnerProcessReads queued=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),null,core,q::add);
        OwnerProcessReads.Lease old=queued.attach();final OwnerPageSession.View[] vp={null};
        ok(queued.submitGroups(old,1,FIRST,v->vp[0]=v)==ACCEPTED);q.remove(0).run();
        final OwnerPageSession.MutationView[] mv={null};
        ok(queued.submitMutation(old,2,vp[0].groupRows.get(0).selectionHandle,DELETE,null,v->mv[0]=v)==ACCEPTED);q.remove(0).run();
        writes=f.writes;ok(queued.submitConfirmMutation(old,3,mv[0].token,v->ok(v==null))==ACCEPTED);
        ok(queued.submitConfirmMutation(old,4,mv[0].token,v->{})==REJECTED&&queued.submit(old,4,FIRST,v->{})==REJECTED);
        ok(queued.detach(old));OwnerProcessReads.Lease fresh=queued.attach();
        ok(queued.submitGroups(fresh,1,FIRST,v->{})==REJECTED);
        q.remove(0).run();ok(f.writes==writes&&queued.submitGroups(fresh,1,FIRST,v->vp[0]=v)==ACCEPTED);q.remove(0).run();
        ok(queued.submitMutation(fresh,2,vp[0].groupRows.get(0).selectionHandle,DELETE,null,v->mv[0]=v)==ACCEPTED);q.remove(0).run();
        f.fail="end";ok(queued.submitConfirmMutation(fresh,3,mv[0].token,v->ok(v.status==UNKNOWN))==ACCEPTED);q.remove(0).run();
        f.fail="";ok(queued.submit(fresh,4,FIRST,v->{})==REJECTED&&queued.detach(fresh));
        fresh=queued.attach();ok(queued.submitGroups(fresh,1,FIRST,v->{})==REJECTED);

        // Actual running operation is never interrupted or released by detach;
        // even its undeliverable UNKNOWN poisons the replacement generation.
        f.reset();ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            OwnerProcessReads live=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),null,core,worker);
            OwnerProcessReads.Lease x=live.attach();
            CompletableFuture<OwnerPageSession.View> loaded=new CompletableFuture<>();
            ok(live.submitGroups(x,1,FIRST,loaded::complete)==ACCEPTED);
            String h=loaded.get(5,TimeUnit.SECONDS).groupRows.get(0).selectionHandle;
            CompletableFuture<OwnerPageSession.MutationView> prepared=new CompletableFuture<>();
            ok(live.submitMutation(x,2,h,RENAME,"new",prepared::complete)==ACCEPTED);
            String token=prepared.get(5,TimeUnit.SECONDS).token;
            f.entered=new CountDownLatch(1);f.release=new CountDownLatch(1);f.fail="mark";
            CompletableFuture<OwnerPageSession.MutationView> retired=new CompletableFuture<>();
            ok(live.submitConfirmMutation(x,3,token,retired::complete)==ACCEPTED&&f.entered.await(5,TimeUnit.SECONDS));
            ok(live.detach(x));OwnerProcessReads.Lease y=live.attach();
            for(int i=0;i<8;i++)ok(live.submitGroups(y,1,FIRST,v->{})==REJECTED);
            f.release.countDown();ok(retired.get(5,TimeUnit.SECONDS)==null);
            ok(live.submitGroups(y,1,FIRST,v->{})==REJECTED);
        }finally{if(f.release!=null)f.release.countDown();worker.shutdownNow();}
        System.out.println("CP_OWNER_GROUP_MUTATION_CORE_PASS assertions="+checks+" confirm=verified stale=verified sharedTicket=verified rollback=verified unknown=verified");
    }
}
