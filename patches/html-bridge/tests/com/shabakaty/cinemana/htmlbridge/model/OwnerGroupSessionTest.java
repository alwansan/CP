package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerProcessReads.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerPageSession.Move.*;

public final class OwnerGroupSessionTest {
    private static int checks;
    private static void ok(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
    private static final class Fixture implements OwnerGroupRead.Source, OwnerPageRead.Source {
        final AtomicInteger active=new AtomicInteger(),peak=new AtomicInteger();
        final AtomicInteger groupCalls=new AtomicInteger(),itemCalls=new AtomicInteger();
        volatile CountDownLatch entered,release;
        volatile boolean fail;
        public void checkOwnerWorker(){}
        public List<OwnerGroupRead.NativeRow> page(Integer after)throws Exception {
            peak.accumulateAndGet(active.incrementAndGet(),Math::max);groupCalls.incrementAndGet();
            try{
                if(entered!=null){entered.countDown();if(!release.await(5,TimeUnit.SECONDS))throw new IllegalStateException("fixture deadline");}
                if(fail)throw new IllegalStateException("fixture failure");
                List<OwnerGroupRead.NativeRow> rows=new ArrayList<>();
                for(int i=after==null?1:after+1;i<=26&&rows.size()<25;i++)rows.add(new OwnerGroupRead.NativeRow(i,"CP group "+i));
                return rows;
            }finally{active.decrementAndGet();}
        }
        public List<BoundedDownloadRead.AppRow> page(String after){
            peak.accumulateAndGet(active.incrementAndGet(),Math::max);itemCalls.incrementAndGet();
            try{
                List<BoundedDownloadRead.AppRow> rows=new ArrayList<>();
                for(int i=after==null?1:Integer.parseInt(after.substring(1))+1;i<=50&&rows.size()<25;i++)
                    rows.add(new BoundedDownloadRead.AppRow(String.format(Locale.ROOT,"d%03d",i),0,0,"",null));
                return rows;
            }finally{active.decrementAndGet();}
        }
        public BoundedDownloadRead.TransferRow transfer(int task){throw new AssertionError("no task");}
    }
    private static OwnerPageSession.View read(OwnerProcessReads p,Lease l,long serial,OwnerPageSession.Move m,boolean groups)throws Exception{
        CompletableFuture<OwnerPageSession.View> f=new CompletableFuture<>();
        ok((groups?p.submitGroups(l,serial,m,f::complete):p.submit(l,serial,m,f::complete))==Submission.ACCEPTED);
        return f.get(5,TimeUnit.SECONDS);
    }
    private static void rejected(OwnerProcessReads p,Lease l,long serial,OwnerPageSession.Move m,boolean groups){
        ok((groups?p.submitGroups(l,serial,m,x->{throw new AssertionError("unexpected group read");}):
            p.submit(l,serial,m,x->{throw new AssertionError("unexpected item read");}))==Submission.REJECTED);
    }
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture();
        ExecutorService worker=Executors.newFixedThreadPool(4);
        try{
            OwnerProcessReads p=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),worker);
            Lease l=p.attach();
            rejected(p,l,1,NEXT,true);rejected(p,l,1,REFRESH,true);
            OwnerPageSession.View first=read(p,l,1,FIRST,true);
            ok(first.groups&&first.rows.isEmpty()&&first.groupRows.size()==24&&first.hasMore&&p.canDeliver(l,first));
            String key=first.groupRows.get(0).displayKey;
            rejected(p,l,1,FIRST,false);
            OwnerPageSession.View item=read(p,l,2,FIRST,false);
            ok(!item.groups&&item.groupRows.isEmpty()&&item.rows.size()==24&&p.canDeliver(l,item)&&!p.canDeliver(l,first));
            OwnerPageSession.View tail=read(p,l,3,NEXT,true);
            ok(tail.groups&&tail.groupRows.size()==2&&!tail.hasMore&&"CP group 25".equals(tail.groupRows.get(0).title));
            rejected(p,l,4,NEXT,true);
            f.fail=true;OwnerPageSession.View failed=read(p,l,4,REFRESH,true);f.fail=false;
            ok(failed.groups&&failed.status==OwnerPageRead.Status.UNAVAILABLE&&failed.groupRows.isEmpty());
            ok(read(p,l,5,REFRESH,true).groupRows.size()==2);
            ok(read(p,l,6,NEXT,false).rows.size()==24);
            ok(read(p,l,7,FIRST,true).groupRows.get(0).displayKey.equals(key));
            f.entered=new CountDownLatch(1);f.release=new CountDownLatch(1);
            CompletableFuture<OwnerPageSession.View> retired=new CompletableFuture<>();
            ok(p.submitGroups(l,8,NEXT,retired::complete)==Submission.ACCEPTED);
            ok(f.entered.await(5,TimeUnit.SECONDS));
            int itemCalls=f.itemCalls.get(),groupCalls=f.groupCalls.get();
            ok(p.detach(l));Lease fresh=p.attach();
            for(int i=0;i<64;i++){rejected(p,fresh,i+1,FIRST,false);rejected(p,fresh,i+1,FIRST,true);rejected(p,l,i+9,FIRST,true);}
            ok(f.itemCalls.get()==itemCalls&&f.groupCalls.get()==groupCalls&&f.active.get()==1&&f.peak.get()==1);
            f.release.countDown();ok(retired.get(5,TimeUnit.SECONDS)==null);
            f.entered=null;f.release=null;
            rejected(p,fresh,1,NEXT,true);rejected(p,fresh,1,NEXT,false);
            OwnerPageSession.View current=read(p,fresh,1,FIRST,false);
            ok(!p.canDeliver(l,first)&&p.canDeliver(fresh,current)&&!p.detach(l));
            ok(read(p,fresh,2,FIRST,true).groupRows.get(0).displayKey.equals(key));
            ok(p.detach(fresh)&&f.peak.get()==1);
        }finally{if(f.release!=null)f.release.countDown();worker.shutdownNow();}
        OwnerProcessReads lab=new OwnerProcessReads(new OwnerPageRead(f),Runnable::run);
        Lease l=lab.attach();rejected(lab,l,1,FIRST,true);ok(read(lab,l,1,FIRST,false).rows.size()==24);
        System.out.println("CP_OWNER_GROUP_SESSION_PASS assertions="+checks+" single_worker=verified stale=verified replay=verified cursors=private");
    }
}
