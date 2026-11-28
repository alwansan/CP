package com.shabakaty.cinemana.htmlbridge.model;
import java.util.*;
import java.util.concurrent.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerPageSession.Move.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerPageRead.Status.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerProcessReads.*;

public final class OwnerGroupMembersTest {
    private static int checks;
    private static void ok(boolean v){checks++;if(!v)throw new AssertionError("member check "+checks);}
    private static final class Fixture implements OwnerPageRead.Source,OwnerGroupRead.Source {
        final List<OwnerGroupRead.NativeRow> groups=new ArrayList<>();
        final List<BoundedDownloadRead.AppRow> items=new ArrayList<>();
        int members,groupChecks,unfiltered,transfers;
        boolean wrongOwner,foreign,drift,fail,rename,failGroups;
        volatile CountDownLatch entered,release;
        Fixture(){
            groups.add(new OwnerGroupRead.NativeRow(11,"duplicate"));
            groups.add(new OwnerGroupRead.NativeRow(12,"duplicate"));
            groups.add(new OwnerGroupRead.NativeRow(13,"empty"));
            groups.add(new OwnerGroupRead.NativeRow(14,"long prefix",false));
            for(int i=1;i<=26;i++)items.add(row(i,11));
            items.add(row(27,12));items.add(row(28,0));
        }
        BoundedDownloadRead.AppRow row(int i,int collection){
            return new BoundedDownloadRead.AppRow(String.format(Locale.ROOT,"r%03d",i),i,collection,"","", "item "+i);
        }
        public void checkOwnerWorker(){if(wrongOwner)throw new IllegalStateException("wrong worker");}
        public List<OwnerGroupRead.NativeRow> page(Integer after){
            if(failGroups)throw new IllegalStateException("group failure");
            List<OwnerGroupRead.NativeRow> out=new ArrayList<>();
            for(OwnerGroupRead.NativeRow r:groups)if(after==null||r.id>after){out.add(r);if(out.size()==25)break;}
            return out;
        }
        public OwnerGroupRead.NativeRow group(int id){
            groupChecks++;
            for(OwnerGroupRead.NativeRow r:groups)if(r.id==id)
                return rename&&groupChecks%2==0?new OwnerGroupRead.NativeRow(id,"changed"):r;
            return null;
        }
        public List<BoundedDownloadRead.AppRow> page(String after){unfiltered++;return Collections.emptyList();}
        public List<BoundedDownloadRead.AppRow> members(int collection,String after)throws Exception{
            members++;
            if(entered!=null){entered.countDown();if(!release.await(5,TimeUnit.SECONDS))throw new IllegalStateException("deadline");}
            if(fail)throw new IllegalStateException("source failure");
            List<BoundedDownloadRead.AppRow> out=new ArrayList<>();
            for(BoundedDownloadRead.AppRow r:items)
                if(r.collection==collection&&(after==null||r.id.compareTo(after)>0)&&out.size()<25)out.add(r);
            if(foreign&&!out.isEmpty())out.set(0,row(1,12));
            if(drift&&members%2==0&&!out.isEmpty())out.remove(0);
            return out;
        }
        public BoundedDownloadRead.TransferRow transfer(int task){throw new AssertionError("no per-row fallback");}
        public Map<Integer,BoundedDownloadRead.TransferRow> transferPage(List<Integer> tasks){
            transfers++;
            Map<Integer,BoundedDownloadRead.TransferRow> out=new HashMap<>();
            for(int id:tasks)out.put(id,new BoundedDownloadRead.TransferRow(row(id,0).id,id,250,1000,DownloadModel.Transport.PROGRESS));
            return out;
        }
    }
    private static OwnerPageSession.View groups(OwnerPageSession s,long g,long serial,OwnerPageSession.Move m)throws Exception{
        OwnerPageSession.View v=s.execute(s.beginGroups(g,serial,m));
        ok(v!=null&&v.groups&&!v.members&&v.status==OBSERVED&&v.groupRows.size()==4);return v;
    }
    private static String handle(OwnerPageSession.View v,int n){String h=v.groupRows.get(n).selectionHandle;ok(h.matches("m:[0-9a-f]{64}"));return h;}
    private static void rows(OwnerPageSession.View v,int first,int n,boolean more){
        ok(v!=null&&v.members&&!v.groups&&v.status==OBSERVED&&v.groupRows.isEmpty()&&v.rows.size()==n&&v.hasMore==more);
        for(int i=0;i<n;i++)ok(v.rows.get(i).displayTitle.equals("item "+(first+i))&&v.rows.get(i).result==BoundedDownloadRead.Result.OBSERVED);
    }
    private static void denied(OwnerPageSession s,Fixture f,long g,long serial,String h){
        int before=f.members;ok(s.beginMembers(g,serial,h)==null&&before==f.members);
    }
    private static void failed(OwnerPageSession.View v,OwnerPageRead.Status status){
        ok(v!=null&&v.members&&v.status==status&&v.rows.isEmpty()&&!v.hasMore);
    }
    public static void main(String[] args)throws Exception{
        Fixture f=new Fixture();OwnerPageSession s=new OwnerPageSession(new OwnerPageRead(f),new OwnerGroupRead(f));
        ok(s.attach(1));denied(s,f,1,1,"11");
        OwnerPageSession.View a=groups(s,1,1,FIRST);
        String a1=handle(a,0),a2=handle(a,1);
        ok(!a1.equals(a2)&&a.groupRows.get(0).title.equals(a.groupRows.get(1).title));
        ok(a.groupRows.get(3).selectionHandle.isEmpty());
        denied(s,f,1,2,a.groupRows.get(0).displayKey);denied(s,f,1,2,"11");denied(s,f,2,2,a1);denied(s,f,1,1,a1);
        OwnerPageSession.View b=groups(s,1,2,REFRESH);
        String b1=handle(b,0);ok(!b1.equals(a1)&&b.groupRows.get(0).displayKey.equals(a.groupRows.get(0).displayKey));
        denied(s,f,1,3,a1);denied(s,f,1,3,a2);
        OwnerPageSession.Ticket t=s.beginMembers(1,3,b1);ok(t!=null);
        denied(s,f,1,4,handle(b,1));ok(s.begin(1,4,FIRST)==null&&s.beginGroups(1,4,FIRST)==null);
        OwnerPageSession.View v=s.execute(t);rows(v,1,24,true);ok(s.isCurrent(v)&&s.execute(t)==null);
        ok(f.members==2&&f.groupChecks==2&&f.unfiltered==0&&f.transfers==1);
        v=s.execute(s.beginMemberPage(1,4,NEXT));rows(v,25,2,false);
        ok(s.beginMemberPage(1,5,NEXT)==null&&s.beginMemberPage(1,5,FIRST)==null);
        rows(s.execute(s.beginMemberPage(1,5,REFRESH)),25,2,false);
        ok(s.leaveMembers(1)&&!s.isCurrent(v));denied(s,f,1,6,b1);
        ok(s.beginMemberPage(1,6,REFRESH)==null);
        b=groups(s,1,6,REFRESH);v=s.execute(s.beginMembers(1,7,handle(b,1)));rows(v,27,1,false);
        ok(s.leaveMembers(1));b=groups(s,1,8,REFRESH);v=s.execute(s.beginMembers(1,9,handle(b,2)));rows(v,0,0,false);
        ok(s.leaveMembers(1));b=groups(s,1,10,REFRESH);
        f.foreign=true;failed(s.execute(s.beginMembers(1,11,handle(b,0))),UNAVAILABLE);f.foreign=false;
        ok(s.beginMemberPage(1,12,REFRESH)==null&&s.leaveMembers(1));
        b=groups(s,1,12,REFRESH);f.members=0;f.drift=true;
        failed(s.execute(s.beginMembers(1,13,handle(b,0))),CHANGED);f.drift=false;ok(s.leaveMembers(1));
        b=groups(s,1,14,REFRESH);f.groupChecks=0;f.rename=true;
        failed(s.execute(s.beginMembers(1,15,handle(b,0))),CHANGED);f.rename=false;ok(s.leaveMembers(1));
        b=groups(s,1,16,REFRESH);String gone=handle(b,0);OwnerGroupRead.NativeRow old=f.groups.remove(0);
        int before=f.members;failed(s.execute(s.beginMembers(1,17,gone)),CHANGED);ok(before==f.members);
        f.groups.add(0,old);ok(s.leaveMembers(1));
        b=groups(s,1,18,REFRESH);f.fail=true;
        failed(s.execute(s.beginMembers(1,19,handle(b,0))),UNAVAILABLE);f.fail=false;ok(s.leaveMembers(1));
        b=groups(s,1,20,REFRESH);t=s.beginMembers(1,21,handle(b,0));ok(t!=null&&s.leaveMembers(1));
        before=f.members;ok(s.execute(t)==null&&before==f.members);
        b=groups(s,1,22,REFRESH);t=s.beginMembers(1,23,handle(b,0));ok(t!=null);
        f.wrongOwner=true;before=f.members;boolean rejected=false;
        try{s.execute(t);}catch(IllegalStateException expected){rejected=true;}
        f.wrongOwner=false;ok(rejected&&before==f.members&&s.leaveMembers(1));
        b=groups(s,1,24,REFRESH);t=s.beginMembers(1,25,handle(b,0));ok(s.abandon(t)&&s.execute(t)==null);
        denied(s,f,1,26,handle(b,0));b=groups(s,1,26,REFRESH);String previous=handle(b,0);
        s.detach(1);ok(s.attach(2));denied(s,f,2,1,previous);ok(f.unfiltered==0);
        // Paging a group list (including the hidden lookahead) retires old
        // capabilities. A failed group refresh or switching to items retires
        // them too; the stable display key is deliberately not a replacement.
        Fixture many=new Fixture();
        for(int i=15;i<=38;i++)many.groups.add(new OwnerGroupRead.NativeRow(i,"group "+i));
        OwnerPageSession paged=new OwnerPageSession(new OwnerPageRead(many),new OwnerGroupRead(many));
        ok(paged.attach(1));
        OwnerPageSession.View groupFirst=paged.execute(paged.beginGroups(1,1,FIRST));
        ok(groupFirst.groupRows.size()==24&&groupFirst.hasMore);
        String fromFirst=handle(groupFirst,0);
        OwnerPageSession.View groupTail=paged.execute(paged.beginGroups(1,2,NEXT));
        ok(groupTail.groupRows.size()==4&&!groupTail.hasMore);
        String fromTail=handle(groupTail,0);denied(paged,many,1,3,fromFirst);
        many.failGroups=true;
        OwnerPageSession.View failedPage=paged.execute(paged.beginGroups(1,3,REFRESH));
        ok(failedPage.status==UNAVAILABLE&&failedPage.groupRows.isEmpty());
        denied(paged,many,1,4,fromTail);many.failGroups=false;
        groupTail=paged.execute(paged.beginGroups(1,4,REFRESH));
        String freshTail=handle(groupTail,0);ok(!freshTail.equals(fromTail));
        ok(paged.execute(paged.begin(1,5,FIRST)).status==OBSERVED);
        denied(paged,many,1,6,freshTail);
        ok(many.members==0&&many.unfiltered==2);
        // Actual shared executor/ticket: Back and detach suppress delivery but
        // cannot free an admitted worker until the read finishes.
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            OwnerProcessReads p=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),worker);
            Lease l=p.attach();CompletableFuture<OwnerPageSession.View> g=new CompletableFuture<>();
            ok(p.submitGroups(l,1,FIRST,g::complete)==Submission.ACCEPTED);
            String token=handle(g.get(5,TimeUnit.SECONDS),0);
            f.entered=new CountDownLatch(1);f.release=new CountDownLatch(1);
            CompletableFuture<OwnerPageSession.View> pending=new CompletableFuture<>();
            ok(p.submitMembers(l,2,token,pending::complete)==Submission.ACCEPTED);
            ok(f.entered.await(5,TimeUnit.SECONDS));
            ok(!p.leaveMembers(l,2)&&!p.leaveMembers(l,0));
            ok(p.leaveMembers(l,3)&&!p.leaveMembers(l,3));
            ok(p.submitGroups(l,4,REFRESH,x->{})==Submission.REJECTED);
            ok(p.submitMemberPage(l,4,REFRESH,x->{})==Submission.REJECTED);
            ok(p.detach(l));Lease fresh=p.attach();
            ok(p.submitGroups(fresh,1,FIRST,x->{})==Submission.REJECTED);
            f.release.countDown();ok(pending.get(5,TimeUnit.SECONDS)==null);
            f.entered=null;f.release=null;
            g=new CompletableFuture<>();ok(p.submitGroups(fresh,1,FIRST,g::complete)==Submission.ACCEPTED);
            OwnerPageSession.View latest=g.get(5,TimeUnit.SECONDS);ok(p.canDeliver(fresh,latest));
            ok(p.submitMembers(fresh,2,token,x->{})==Submission.REJECTED);
            pending=new CompletableFuture<>();ok(p.submitMembers(fresh,2,handle(latest,1),pending::complete)==Submission.ACCEPTED);
            OwnerPageSession.View result=pending.get(5,TimeUnit.SECONDS);rows(result,27,1,false);
            ok(p.canDeliver(fresh,result)&&!p.leaveMembers(fresh,2)&&p.leaveMembers(fresh,3)&&!p.canDeliver(fresh,result));
            ok(p.submitMemberPage(fresh,4,REFRESH,x->{})==Submission.REJECTED&&p.detach(fresh));
        }finally{if(f.release!=null)f.release.countDown();worker.shutdownNow();}
        ok(f.unfiltered==0);
        System.out.println("CP_OWNER_GROUP_MEMBERS_PASS assertions="+checks+" exactFilter=verified handle=page_generation singleTicket=verified stale=verified back=verified");
    }
}
