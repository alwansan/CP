package com.shabakaty.cinemana.htmlbridge.model;

import java.util.*;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation.Status;

/** Plain Java fault-injection only: actual Room, session and UI gates are separate. */
public final class OwnerItemMembershipTest {
    private static int assertions;
    private static void require(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
    private static final String TARGET="item.2";
    private static BoundedDownloadRead.AppRow row(String id,int task,int group,String title){
        return new BoundedDownloadRead.AppRow(id,task,group,"HD","private-test/"+id,title);
    }
    private static BoundedDownloadRead.AppRow moved(BoundedDownloadRead.AppRow a,int group){
        return new BoundedDownloadRead.AppRow(a.id,a.taskId,group,a.quality,a.path,a.title);
    }
    private static final class Fake implements OwnerItemMembership.Source,OwnerPageRead.Source,OwnerGroupRead.Source {
        final Map<String,BoundedDownloadRead.AppRow> rows=new TreeMap<>();
        final Map<Integer,OwnerGroupRead.NativeRow> groups=new HashMap<>();
        final Map<Integer,String> images=new HashMap<>();
        BoundedDownloadRead.TransferRow transfer;
        int begins,writes,marks,ends;
        boolean borrowed,beginUnknown,readFail,zeroCount,badPost,transferChanges,writeFail,markFail,endFail;
        Fake(){
            rows.put("item.1",row("item.1",101,10,"Other one"));
            rows.put(TARGET,row(TARGET,102,10,"Completed item"));
            rows.put("item.3",row("item.3",103,20,"Other three"));
            rows.put("item.4",row("item.4",0,0,"Idle item"));
            for(int id:new int[]{10,20,30}){groups.put(id,new OwnerGroupRead.NativeRow(id,"Group "+id));images.put(id,"image "+id);}
            transfer=new BoundedDownloadRead.TransferRow(TARGET,102,4096,4096,DownloadModel.Transport.COMPLETED);
        }
        OwnerItemMembership.Selection selection(int to){
            BoundedDownloadRead.AppRow a=rows.get(TARGET);
            return new OwnerItemMembership.Selection(a,groups.get(a.collection),groups.get(to));
        }
        OwnerGroupMutation.Snapshot snapshotGroup(int id)throws Exception{
            if(id==0||!groups.containsKey(id))return null;
            List<OwnerGroupMutation.Member> members=new ArrayList<>();
            for(BoundedDownloadRead.AppRow a:rows.values())
                if(a.collection==id)members.add(new OwnerGroupMutation.Member(a.id,a.taskId));
            return new OwnerGroupMutation.Snapshot(groups.get(id),images.get(id),members);
        }
        public void checkOwnerWorker(){}
        public List<BoundedDownloadRead.AppRow> page(String after){
            return filtered(null,after);
        }
        public List<BoundedDownloadRead.AppRow> members(int collection,String after){return filtered(collection,after);}
        private List<BoundedDownloadRead.AppRow> filtered(Integer collection,String after){
            List<BoundedDownloadRead.AppRow> out=new ArrayList<>();
            for(BoundedDownloadRead.AppRow a:rows.values())if((collection==null||collection==a.collection)&&(after==null||a.id.compareTo(after)>0)){
                out.add(a);if(out.size()==25)break;
            }
            return out;
        }
        public OwnerGroupRead.NativeRow group(int id){return groups.get(id);}
        public List<OwnerGroupRead.NativeRow> page(Integer after){
            List<OwnerGroupRead.NativeRow> out=new ArrayList<>();
            for(OwnerGroupRead.NativeRow g:new TreeMap<>(groups).values())if(after==null||g.id>after){out.add(g);if(out.size()==25)break;}
            return out;
        }
        public BoundedDownloadRead.TransferRow transfer(int task){return transfer.taskId==task?transfer:null;}
        @Override public OwnerItemMembership.Transaction begin()throws Exception{
            begins++;
            if(beginUnknown)throw new OwnerGroupCreate.UncertainTransactionException(new Exception("release"));
            if(borrowed)throw new IllegalStateException("borrowed");
            final Map<String,BoundedDownloadRead.AppRow> before=new TreeMap<>(rows);
            return new OwnerItemMembership.Transaction(){
                boolean marked,ended;
                public OwnerItemMembership.Snapshot snapshot(String id,int from,int to)throws Exception{
                    require(!ended&&!marked,"open outer transaction");
                    if(readFail)throw new Exception("read");
                    return new OwnerItemMembership.Snapshot(rows.get(id),transfer,snapshotGroup(from),snapshotGroup(to));
                }
                public int compareAndSet(String id,int task,int from,int to)throws Exception{
                    require(!ended&&!marked,"open compare and set");writes++;
                    BoundedDownloadRead.AppRow a=rows.get(id);
                    if(zeroCount||a==null||a.taskId!=task||a.collection!=from||
                       (from!=0&&!groups.containsKey(from))||(to!=0&&!groups.containsKey(to)))return 0;
                    rows.put(id,moved(a,to));
                    if(badPost)rows.put(id,row(id,task,to,"wrong changed title"));
                    if(transferChanges)transfer=new BoundedDownloadRead.TransferRow(id,task,4096,4096,DownloadModel.Transport.PAUSED);
                    if(writeFail)throw new Exception("after write");
                    return 1;
                }
                public void markSuccessful()throws Exception{
                    require(!ended&&!marked,"mark once");marks++;
                    if(markFail)throw new Exception("mark uncertain");
                    marked=true;
                }
                public void end()throws Exception{
                    require(!ended,"end once");ended=true;ends++;
                    if(!marked){rows.clear();rows.putAll(before);}
                    if(endFail)throw new Exception("end uncertain");
                }
            };
        }
        void binding(int group){require(rows.get(TARGET).collection==group,"exact membership");}
    }
    private static OwnerItemMembership.Prepared prepared(OwnerItemMembership core,Fake f,int to){
        int writes=f.writes,marks=f.marks;
        OwnerItemMembership.Preparation p=core.prepare(f.selection(to));
        require(p.status==Status.PREPARED&&p.prepared!=null&&p.prepared.token.matches("i:[0-9a-f-]{36}"),"prepared");
        require(f.writes==writes&&f.marks==marks,"prepare read only");
        return p.prepared;
    }
    private static void exactCommit(Fake f,OwnerItemMembership c,int to){
        Map<String,BoundedDownloadRead.AppRow> old=new TreeMap<>(f.rows);
        int writes=f.writes,marks=f.marks,ends=f.ends;
        OwnerItemMembership.Prepared p=prepared(c,f,to);
        require(c.commit(p)==Status.COMMITTED,"commit");
        f.binding(to);require(f.writes==writes+1&&f.marks==marks+1&&f.ends==ends+2,"one CAS and release");
        for(String id:old.keySet())
            require((id.equals(TARGET)?moved(old.get(id),to):old.get(id)).same(f.rows.get(id)),"unchanged other fields");
        require(c.commit(p)==Status.INVALID&&f.writes==writes+1,"no replay");
    }
    private static final class SessionHarness {
        final Fake f=new Fake();
        final ArrayDeque<Runnable> queue=new ArrayDeque<>();
        final OwnerProcessReads owner=new OwnerProcessReads(new OwnerPageRead(f),new OwnerGroupRead(f),
            new OwnerGroupCreate(()->{throw new AssertionError("no create");}),
            new OwnerGroupMutation(()->{throw new AssertionError("no group write");}),
            new OwnerItemMembership(f),queue::addLast);
        OwnerProcessReads.Lease lease=owner.attach();
        long serial;
        final java.util.concurrent.atomic.AtomicReference<OwnerPageSession.View> page=new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicReference<OwnerPageSession.ItemMutationView> result=new java.util.concurrent.atomic.AtomicReference<>();
        void accepted(OwnerProcessReads.Submission s){
            require(s==OwnerProcessReads.Submission.ACCEPTED&&queue.size()==1,"one shared ticket");
            serial++;queue.removeFirst().run();require(queue.isEmpty(),"worker settled");
        }
        void rejected(OwnerProcessReads.Submission s){require(s==OwnerProcessReads.Submission.REJECTED,"reject stale/raw/busy");}
        OwnerPageSession.View currentPage(){
            OwnerPageSession.View v=page.get();require(v!=null&&owner.canDeliver(lease,v)&&v.serial==serial,"current page");
            return v;
        }
        OwnerPageSession.View items(){
            accepted(owner.submit(lease,serial+1,OwnerPageSession.Move.FIRST,page::set));
            return currentPage();
        }
        OwnerPageSession.View destinations(String handle){
            accepted(owner.submitItemDestinations(lease,serial+1,handle,page::set));
            OwnerPageSession.View v=currentPage();require(v.destinations&&v.groups&&!v.members,"distinct destination route");return v;
        }
        OwnerPageSession.ItemMutationView prepare(String destination){
            accepted(owner.submitItemMutation(lease,serial+1,destination,result::set));
            OwnerPageSession.ItemMutationView v=result.get();
            require(v!=null&&owner.canDeliverItem(lease,v)&&v.serial==serial&&v.status==Status.PREPARED&&v.token!=null,"current exact confirmation");
            return v;
        }
        void confirm(String token,Status expected){
            accepted(owner.submitConfirmItem(lease,serial+1,token,result::set));
            OwnerPageSession.ItemMutationView v=result.get();
            require(v!=null&&owner.canDeliverItem(lease,v)&&v.status==expected&&v.token==null&&v.title==null,"settled exact result");
        }
    }
    private static void sessionTests(){
        SessionHarness h=new SessionHarness();
        OwnerPageSession.View v=h.items();
        require(v.rows.size()==4&&v.itemHandles.size()==4&&v.itemHandles.get(0).isEmpty()&&v.itemHandles.get(2).isEmpty()&&v.itemHandles.get(3).isEmpty(),"completed only capability");
        String item=v.itemHandles.get(1);
        require(item.startsWith("u:")&&!item.equals(v.rows.get(1).displayKey),"separate item authority");
        h.rejected(h.owner.submitItemDestinations(h.lease,h.serial+1,TARGET,h.page::set));
        h.rejected(h.owner.submitItemDestinations(h.lease,h.serial+1,v.rows.get(1).displayKey,h.page::set));
        v=h.items();h.rejected(h.owner.submitItemDestinations(h.lease,h.serial+1,item,h.page::set));
        OwnerPageSession.View destinations=h.destinations(v.itemHandles.get(1));
        require(destinations.groupRows.size()==3&&destinations.rootHandle!=null,"root explicit");
        String oldDest=destinations.groupRows.get(1).selectionHandle,oldRoot=destinations.rootHandle;
        h.accepted(h.owner.submitItemDestinationPage(h.lease,h.serial+1,OwnerPageSession.Move.REFRESH,h.page::set));
        destinations=h.currentPage();
        h.rejected(h.owner.submitItemMutation(h.lease,h.serial+1,oldDest,h.result::set));
        h.rejected(h.owner.submitItemMutation(h.lease,h.serial+1,oldRoot,h.result::set));
        h.rejected(h.owner.submitItemMutation(h.lease,h.serial+1,"20",h.result::set));
        h.rejected(h.owner.submitItemMutation(h.lease,h.serial+1,destinations.groupRows.get(0).selectionHandle,h.result::set));
        h.rejected(h.owner.submitMembers(h.lease,h.serial+1,destinations.groupRows.get(1).selectionHandle,h.page::set));
        OwnerPageSession.ItemMutationView prepared=h.prepare(destinations.groupRows.get(1).selectionHandle);
        require("Completed item".equals(prepared.title)&&"Group 10".equals(prepared.sourceTitle)&&"Group 20".equals(prepared.destinationTitle)&&!prepared.sourceRoot&&!prepared.destinationRoot,"exact confirmation names");
        require(h.f.writes==0&&h.owner.cancelItem(h.lease,h.serial+1,prepared.token),"explicit cancel");h.serial++;
        h.rejected(h.owner.submitConfirmItem(h.lease,h.serial+1,prepared.token,h.result::set));
        v=h.items();destinations=h.destinations(v.itemHandles.get(1));prepared=h.prepare(destinations.groupRows.get(1).selectionHandle);
        h.confirm(prepared.token,Status.COMMITTED);h.f.binding(20);
        h.rejected(h.owner.submitConfirmItem(h.lease,h.serial+1,prepared.token,h.result::set));
        h.accepted(h.owner.submitGroups(h.lease,h.serial+1,OwnerPageSession.Move.FIRST,h.page::set));
        v=h.currentPage();h.accepted(h.owner.submitMembers(h.lease,h.serial+1,v.groupRows.get(1).selectionHandle,h.page::set));
        v=h.currentPage();require(v.members&&v.rows.size()==2&&v.itemHandles.get(0).startsWith("u:")&&v.itemHandles.get(1).isEmpty(),"destination member route");
        destinations=h.destinations(v.itemHandles.get(0));prepared=h.prepare(destinations.rootHandle);
        require("Group 20".equals(prepared.sourceTitle)&&prepared.destinationRoot&&prepared.destinationTitle==null,"unassign envelope");
        h.confirm(prepared.token,Status.COMMITTED);h.f.binding(0);
        v=h.items();destinations=h.destinations(v.itemHandles.get(1));require(destinations.rootHandle==null,"no root no-op");
        prepared=h.prepare(destinations.groupRows.get(2).selectionHandle);
        require(prepared.sourceRoot&&prepared.sourceTitle==null&&"Group 30".equals(prepared.destinationTitle),"assign envelope");
        // Queued confirm occupies original shared ticket even after detaching.
        require(h.owner.submitConfirmItem(h.lease,h.serial+1,prepared.token,h.result::set)==OwnerProcessReads.Submission.ACCEPTED,"queued confirm");
        h.serial++;
        h.rejected(h.owner.submitGroups(h.lease,h.serial+1,OwnerPageSession.Move.FIRST,h.page::set));
        OwnerProcessReads.Lease old=h.lease;require(h.owner.detach(old),"detach");
        h.lease=h.owner.attach();h.serial=0;
        h.rejected(h.owner.submit(h.lease,1,OwnerPageSession.Move.FIRST,h.page::set));
        h.queue.removeFirst().run();require(h.result.get()==null,"retired queued confirm not executed");h.f.binding(0);
        h.rejected(h.owner.submitConfirmItem(h.lease,1,prepared.token,h.result::set));
        v=h.items();destinations=h.destinations(v.itemHandles.get(1));prepared=h.prepare(destinations.groupRows.get(2).selectionHandle);
        h.confirm(prepared.token,Status.COMMITTED);h.f.binding(30);
        // A different read invalidates preparation, no replay across route.
        v=h.items();destinations=h.destinations(v.itemHandles.get(1));prepared=h.prepare(destinations.groupRows.get(0).selectionHandle);
        h.items();h.rejected(h.owner.submitConfirmItem(h.lease,h.serial+1,prepared.token,h.result::set));
        // Back while destination read is queued retains the slot until worker observes retirement.
        v=h.items();
        require(h.owner.submitItemDestinations(h.lease,h.serial+1,v.itemHandles.get(1),h.page::set)==OwnerProcessReads.Submission.ACCEPTED,"queued destination");h.serial++;
        require(h.owner.leaveItemDestinations(h.lease,h.serial+1),"retire destination");h.serial++;
        h.rejected(h.owner.submitGroups(h.lease,h.serial+1,OwnerPageSession.Move.FIRST,h.page::set));
        h.queue.removeFirst().run();require(h.page.get()==null,"retired destination not delivered");
        v=h.items();destinations=h.destinations(v.itemHandles.get(1));prepared=h.prepare(destinations.groupRows.get(0).selectionHandle);
        h.f.endFail=true;h.confirm(prepared.token,Status.UNKNOWN);
        h.rejected(h.owner.submit(h.lease,h.serial+1,OwnerPageSession.Move.FIRST,h.page::set));
        h.rejected(h.owner.submitGroups(h.lease,h.serial+1,OwnerPageSession.Move.FIRST,h.page::set));
        require(h.owner.detach(h.lease),"uncertain detach");h.lease=h.owner.attach();h.serial=0;
        h.rejected(h.owner.submit(h.lease,1,OwnerPageSession.Move.FIRST,h.page::set));
        h.rejected(h.owner.submitCreate(h.lease,1,"valid",x->{}));
        h.rejected(h.owner.submitMutation(h.lease,1,"m:"+new String(new char[64]).replace('\0','a'),OwnerGroupMutation.Action.DELETE,null,x->{}));
        System.out.println("CP_OWNER_ITEM_MEMBERSHIP_SESSION_PASS capabilities=verified destination=verified memberRoute=verified sharedTicket=verified retired=verified unknown=verified");
    }
    public static void main(String[] args){
        Fake f=new Fake();OwnerItemMembership c=new OwnerItemMembership(f);
        exactCommit(f,c,20);exactCommit(f,c,0);exactCommit(f,c,30);
        OwnerItemMembership.Prepared p=prepared(c,f,10);int n=f.writes;
        require(c.cancel(p)&&!c.cancel(p)&&c.commit(p)==Status.INVALID&&f.writes==n,"cancel consumes");
        require(c.prepare(f.selection(30)).status==Status.INVALID,"no-op invalid");
        OwnerItemMembership.Prepared foreign=prepared(c,f,20);
        Fake other=new Fake();OwnerItemMembership foreignCore=new OwnerItemMembership(other);
        require(foreignCore.commit(foreign)==Status.INVALID&&other.begins==0,"foreign rejected");
        require(c.cancel(foreign),"foreign did not consume");
        // All stale witnesses reject before any write.
        for(int fault=0;fault<8;fault++){
            f=new Fake();c=new OwnerItemMembership(f);p=prepared(c,f,20);
            switch(fault){
                case 0:f.rows.put(TARGET,moved(f.rows.get(TARGET),30));break;
                case 1:f.rows.put(TARGET,row(TARGET,999,10,"Completed item"));break;
                case 2:f.groups.put(20,new OwnerGroupRead.NativeRow(20,"Renamed"));break;
                case 3:f.images.put(10,"new image");break;
                case 4:f.rows.put("item.3",moved(f.rows.get("item.3"),30));break;
                case 5:f.groups.remove(20);break;
                case 6:f.transfer=new BoundedDownloadRead.TransferRow(TARGET,102,4096,4096,DownloadModel.Transport.PAUSED);break;
                case 7:f.rows.put(TARGET,row(TARGET,102,10,"Changed title"));break;
            }
            require(c.commit(p)==Status.STALE&&f.writes==0&&f.marks==0,"stale "+fault);
            require(c.commit(p)==Status.INVALID,"stale cannot replay");
        }
        f=new Fake();c=new OwnerItemMembership(f);
        f.transfer=new BoundedDownloadRead.TransferRow("wrong",102,4096,4096,DownloadModel.Transport.COMPLETED);
        require(c.prepare(f.selection(20)).status==Status.STALE&&f.writes==0,"wrong transfer identity");
        f=new Fake();c=new OwnerItemMembership(f);
        for(int i=0;i<63;i++)f.rows.put("extra."+i,row("extra."+i,200+i,20,"Other"));
        require(c.prepare(f.selection(20)).status==Status.UNSUPPORTED&&f.writes==0,"destination full");
        f.rows.put("extra.more",row("extra.more",999,20,"Other"));
        require(c.prepare(f.selection(20)).status==Status.UNSUPPORTED&&f.writes==0,"destination exceeds bound");
        f=new Fake();c=new OwnerItemMembership(f);f.borrowed=true;
        require(c.prepare(f.selection(20)).status==Status.UNAVAILABLE&&f.writes==0,"borrowed rejected");
        f=new Fake();c=new OwnerItemMembership(f);f.readFail=true;
        require(c.prepare(f.selection(20)).status==Status.UNAVAILABLE&&f.ends==1,"prepare releases on read failure");
        for(int fault=0;fault<4;fault++){
            f=new Fake();c=new OwnerItemMembership(f);p=prepared(c,f,20);
            if(fault==0)f.zeroCount=true;if(fault==1)f.badPost=true;if(fault==2)f.writeFail=true;if(fault==3)f.transferChanges=true;
            require(c.commit(p)==Status.ROLLED_BACK&&f.writes==1&&f.marks==0,"rollback "+fault);
            f.binding(10);require(c.commit(p)==Status.INVALID,"rollback no replay");
        }
        for(int fault=0;fault<3;fault++){
            f=new Fake();c=new OwnerItemMembership(f);p=prepared(c,f,20);
            if(fault==0)f.markFail=true;if(fault==1)f.endFail=true;if(fault==2)f.beginUnknown=true;
            require(c.commit(p)==Status.UNKNOWN,"unknown "+fault);
            int begins=f.begins;
            require(c.prepare(f.selection(30)).status==Status.UNKNOWN&&f.begins==begins,"unknown latches");
            require(c.commit(p)==Status.INVALID,"unknown no replay");
        }
        f=new Fake();c=new OwnerItemMembership(f);f.endFail=true;
        require(c.prepare(f.selection(20)).status==Status.UNKNOWN&&f.writes==0,"prepare release uncertain");
        f=new Fake();c=new OwnerItemMembership(f);p=prepared(c,f,20);
        Thread.currentThread().interrupt();
        try{require(c.commit(p)==Status.UNAVAILABLE&&f.writes==0,"interrupted confirmation");}
        finally{Thread.interrupted();}
        require(c.commit(p)==Status.INVALID,"interruption consumes");
        f=new Fake();c=new OwnerItemMembership(f);
        f.rows.put(TARGET,row(TARGET,102,10,"  clipped  "));
        require(c.prepare(f.selection(20)).status==Status.INVALID&&f.begins==0,"unsafe title rejected");
        sessionTests();
        System.out.println("CP_OWNER_ITEM_MEMBERSHIP_MODEL_PASS assertions="+assertions+
            " move=verified unassign=verified assign=verified stale=verified bound=verified cancel=verified replay=verified rollback=verified unknown=verified");
    }
}
