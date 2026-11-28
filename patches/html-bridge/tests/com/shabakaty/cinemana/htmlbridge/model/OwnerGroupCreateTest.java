package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import java.util.concurrent.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate.Status.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerProcessReads.Submission.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerPageSession.Move.*;

public final class OwnerGroupCreateTest {
    static int checks;
    static void ok(boolean yes){checks++;if(!yes)throw new AssertionError("check "+checks);}
    static final class Fixture implements OwnerGroupCreate.Source, OwnerGroupRead.Source,OwnerPageRead.Source {
        long id=1;int begins,inserts,verifies,marks,ends,committed;
        boolean failBegin,failInsert,failMark,failEnd,mismatch;
        CountDownLatch entered,release;
        public void checkOwnerWorker(){}
        public List<OwnerGroupRead.NativeRow> page(Integer c){return Collections.emptyList();}
        public List<BoundedDownloadRead.AppRow> page(String c){return Collections.emptyList();}
        public BoundedDownloadRead.TransferRow transfer(int id){throw new AssertionError();}
        public OwnerGroupCreate.Transaction begin()throws Exception{
            begins++;if(failBegin)throw new Exception("begin");
            return new OwnerGroupCreate.Transaction(){
                boolean marked;
                public long insert(String n)throws Exception{
                    inserts++;
                    if(entered!=null){entered.countDown();if(!release.await(5,TimeUnit.SECONDS))throw new Exception("timeout");}
                    if(failInsert)throw new Exception("insert");return id;
                }
                public boolean matches(long i,String n){verifies++;return !mismatch;}
                public void markSuccessful()throws Exception{marks++;if(failMark)throw new Exception("mark");marked=true;}
                public void end()throws Exception{ends++;if(marked)committed++;if(failEnd)throw new Exception("end");}
            };
        }
    }
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture();OwnerGroupCreate core=new OwnerGroupCreate(f);
        for(String n:new String[]{null,""," ","\u00a0","\u2003"," x","x ","x\n","x\u202e","\ud800",String.join("",Collections.nCopies(161,"a"))})
            ok(core.create(n)==INVALID);
        ok(f.begins==0&&OwnerGroupCreate.validName("مجموعة")&&OwnerGroupCreate.validName(String.join("",Collections.nCopies(160,"a"))));
        f.failBegin=true;ok(core.create("valid")==UNAVAILABLE);f.failBegin=false;
        for(long id:new long[]{-1,0,2147483648L,Long.MAX_VALUE}){
            f.id=id;ok(core.create("valid")==ROLLED_BACK);
        }
        ok(f.verifies==0&&f.marks==0&&f.ends==4);
        f.id=1;f.mismatch=true;ok(core.create("valid")==ROLLED_BACK);f.mismatch=false;
        f.failInsert=true;ok(core.create("valid")==ROLLED_BACK);f.failInsert=false;
        f.failMark=true;ok(core.create("valid")==UNKNOWN);f.failMark=false;
        f.failEnd=true;ok(core.create("valid")==UNKNOWN);f.failEnd=false;
        ok(core.create("valid")==COMMITTED&&core.create("valid")==COMMITTED);
        ok(f.inserts==10&&f.committed==3&&f.ends==10);
        // Deterministic queued cancellation and executor rejection consume the
        // serial but cannot issue another write under the same ticket.
        List<Runnable> queue=new ArrayList<>();
        OwnerProcessReads p=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),core,queue::add);
        OwnerProcessReads.Lease l=p.attach();
        ok(p.submitCreate(l,1,"valid",x->{})==REJECTED);
        ok(p.submitGroups(l,1,FIRST,x->{})==ACCEPTED);queue.remove(0).run();
        int calls=f.inserts;
        ok(p.submitCreate(l,2,"valid",x->ok(x==null))==ACCEPTED);
        ok(p.submitCreate(l,3,"valid",x->{})==REJECTED&&p.submit(l,3,FIRST,x->{})==REJECTED);
        ok(p.detach(l));OwnerProcessReads.Lease fresh=p.attach();
        ok(p.submitGroups(fresh,1,FIRST,x->{})==REJECTED);
        queue.remove(0).run();ok(f.inserts==calls);
        ok(p.submitGroups(fresh,1,FIRST,x->{})==ACCEPTED);queue.remove(0).run();
        ok(p.submitCreate(fresh,2,"valid",x->ok(x.status==COMMITTED&&p.canDeliverCreate(fresh,x)))==ACCEPTED);
        queue.remove(0).run();ok(f.inserts==calls+1);
        ok(p.submitCreate(fresh,2,"valid",x->{})==REJECTED&&p.submitCreate(fresh,3,"valid",x->{})==REJECTED);
        ok(p.submitGroups(fresh,3,REFRESH,x->{})==REJECTED);
        ok(p.submitGroups(fresh,3,FIRST,x->{})==ACCEPTED);queue.remove(0).run();
        ok(p.submitCreate(fresh,4,"valid",x->ok(x.status==COMMITTED))==ACCEPTED);queue.remove(0).run();
        ok(f.inserts==calls+2);
        // Running operation retains the slot through detach/reattach.
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            OwnerProcessReads live=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),core,worker);
            OwnerProcessReads.Lease a=live.attach();CompletableFuture<OwnerPageSession.View> loaded=new CompletableFuture<>();
            ok(live.submitGroups(a,1,FIRST,loaded::complete)==ACCEPTED);loaded.get(5,TimeUnit.SECONDS);
            f.entered=new CountDownLatch(1);f.release=new CountDownLatch(1);
            CompletableFuture<OwnerPageSession.CreateView> retired=new CompletableFuture<>();
            ok(live.submitCreate(a,2,"valid",retired::complete)==ACCEPTED);ok(f.entered.await(5,TimeUnit.SECONDS));
            ok(live.detach(a));OwnerProcessReads.Lease b=live.attach();
            for(int i=1;i<=16;i++){ok(live.submitGroups(b,i,FIRST,x->{})==REJECTED);ok(live.submitCreate(b,i,"valid",x->{})==REJECTED);}
            f.release.countDown();ok(retired.get(5,TimeUnit.SECONDS)==null);
            f.entered=null;f.release=null;CompletableFuture<OwnerPageSession.View> now=new CompletableFuture<>();
            ok(live.submitGroups(b,1,FIRST,now::complete)==ACCEPTED);ok(now.get(5,TimeUnit.SECONDS)!=null);
        }finally{if(f.release!=null)f.release.countDown();worker.shutdownNow();}
        OwnerProcessReads poisoned=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),core,Runnable::run);
        OwnerProcessReads.Lease z=poisoned.attach();
        ok(poisoned.submitGroups(z,1,FIRST,v->ok(v!=null))==ACCEPTED);
        f.failEnd=true;
        ok(poisoned.submitCreate(z,2,"valid",v->ok(v.status==UNKNOWN))==ACCEPTED);
        f.failEnd=false;
        ok(poisoned.submitGroups(z,3,FIRST,v->{})==REJECTED&&poisoned.submit(z,3,FIRST,v->{})==REJECTED);
        ok(poisoned.detach(z));z=poisoned.attach();
        ok(poisoned.submitGroups(z,1,FIRST,v->{})==REJECTED&&poisoned.submitCreate(z,1,"valid",v->{})==REJECTED);
        System.out.println("CP_OWNER_GROUP_CREATE_CORE_PASS assertions="+checks+" sharedTicket=verified rollback=verified unknown=verified");
    }
}
