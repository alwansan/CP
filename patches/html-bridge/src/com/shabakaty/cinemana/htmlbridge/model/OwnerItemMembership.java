package com.shabakaty.cinemana.htmlbridge.model;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dormant owner-only completed-item membership primitive. No IPC, UI, engine,
 * storage or file action. The future OwnerPageSession must resolve distinct
 * page-scoped native capabilities and serialize both phases on its shared
 * ticket/worker; no displayKey, raw caller ID, or arbitrary name is authority.
 * Both source and destination group witnesses are bounded and exact.
 */
final class OwnerItemMembership {
    static final int MAX_TEXT_BYTES=4096;
    interface Source { Transaction begin() throws Exception; }
    interface Transaction {
        // The original app Room outer transaction owns both app/group snapshots.
        // Transfer is a separate read-only observation, NOT a cross-DB lock.
        Snapshot snapshot(String id,int from,int to)throws Exception;
        // Exact bound narrow original Room collectionID compare-and-set;
        // implementation must also require existing nonzero groups.
        int compareAndSet(String id,int task,int from,int to)throws Exception;
        void markSuccessful()throws Exception;
        void end()throws Exception;
    }
    static final class Selection {
        final BoundedDownloadRead.AppRow item;
        final OwnerGroupRead.NativeRow from,to;
        private final boolean observedOrigin;
        Selection(BoundedDownloadRead.AppRow item,OwnerGroupRead.NativeRow from,OwnerGroupRead.NativeRow to){
            this(item,from,to,false);
        }
        private Selection(BoundedDownloadRead.AppRow item,OwnerGroupRead.NativeRow from,OwnerGroupRead.NativeRow to,boolean observedOrigin){
            this.item=item;this.from=from;this.to=to;this.observedOrigin=observedOrigin;
        }
        // Root item page knows the exact observed collection ID but not its
        // group name. Resolve that name only inside PREPARE and show it in full
        // confirmation; member-route selections retain their exact group name.
        static Selection observed(BoundedDownloadRead.AppRow item,OwnerGroupRead.NativeRow member,OwnerGroupRead.NativeRow to){
            return new Selection(item,member,to,member==null);
        }
        int fromId(){return observedOrigin?item.collection:from==null?0:(int)from.id;}
        int toId(){return to==null?0:(int)to.id;}
        boolean valid(){
            return exactItem(item)&&validGroup(from)&&validGroup(to)&&item.collection==fromId()&&fromId()!=toId();
        }
    }
    static final class Snapshot {
        final BoundedDownloadRead.AppRow item;
        final BoundedDownloadRead.TransferRow transfer;
        final OwnerGroupMutation.Snapshot from,to;
        Snapshot(BoundedDownloadRead.AppRow item,BoundedDownloadRead.TransferRow transfer,
            OwnerGroupMutation.Snapshot from,OwnerGroupMutation.Snapshot to){
            this.item=item;this.transfer=transfer;this.from=from;this.to=to;
        }
        boolean completed(){
            return exactItem(item)&&transfer!=null&&transfer.taskId==item.taskId&&item.id.equals(transfer.externalId)&&
                transfer.status==DownloadModel.Transport.COMPLETED&&transfer.progress>=0&&transfer.total>=-1&&
                (transfer.total<=0||transfer.progress<=transfer.total);
        }
        boolean same(Snapshot other){
            return other!=null&&item!=null&&item.same(other.item)&&sameTransfer(transfer,other.transfer)&&
                sameGroup(from,other.from)&&sameGroup(to,other.to);
        }
    }
    static final class Prepared {
        private final OwnerItemMembership owner;
        private final AtomicBoolean consumed=new AtomicBoolean();
        final Snapshot before;
        final int from,to;
        final String token;
        private Prepared(OwnerItemMembership owner,Snapshot before,int from,int to){
            this.owner=owner;this.before=before;this.from=from;this.to=to;
            token="i:"+UUID.randomUUID().toString();
        }
        private boolean take(OwnerItemMembership caller){return owner==caller&&consumed.compareAndSet(false,true);}
    }
    static final class Preparation {
        final OwnerGroupMutation.Status status;
        final Prepared prepared;
        private Preparation(OwnerGroupMutation.Status status,Prepared prepared){this.status=status;this.prepared=prepared;}
    }
    private final Source source;
    private volatile boolean uncertain;
    OwnerItemMembership(Source source){this.source=Objects.requireNonNull(source);}
    private static boolean bounded(String value){
        if(value==null)return true;
        if(value.length()>MAX_TEXT_BYTES)return false;
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        return bytes.length<=MAX_TEXT_BYTES&&value.equals(new String(bytes,StandardCharsets.UTF_8));
    }
    static boolean exactItem(BoundedDownloadRead.AppRow a){
        return a!=null&&a.id!=null&&a.id.matches("[A-Za-z0-9_.:-]{1,128}")&&a.taskId!=0&&a.collection>=0&&
            OwnerGroupCreate.validName(a.title)&&bounded(a.quality)&&bounded(a.path);
    }
    private static boolean validGroup(OwnerGroupRead.NativeRow g){
        return g==null||(g.id>0&&g.id<=Integer.MAX_VALUE&&g.selectable&&OwnerGroupCreate.validName(g.name)&&
            g.same(new OwnerGroupRead.NativeRow(g.id,g.name)));
    }
    private static boolean sameTransfer(BoundedDownloadRead.TransferRow a,BoundedDownloadRead.TransferRow b){
        return a!=null&&b!=null&&a.taskId==b.taskId&&Objects.equals(a.externalId,b.externalId)&&
            a.status==b.status&&a.progress==b.progress&&a.total==b.total;
    }
    private static boolean sameGroup(OwnerGroupMutation.Snapshot a,OwnerGroupMutation.Snapshot b){
        return a==null?b==null:a.same(b);
    }
    private static boolean selectedGroup(OwnerGroupRead.NativeRow selected,OwnerGroupMutation.Snapshot current){
        return selected==null?current==null:current!=null&&selected.same(current.group);
    }
    private static boolean containsId(OwnerGroupMutation.Snapshot g,String id){
        if(g==null)return false;
        for(OwnerGroupMutation.Member m:g.members)if(m.id.equals(id))return true;
        return false;
    }
    private static boolean selected(Selection s,Snapshot current)throws OwnerGroupMutation.UnsupportedWitness{
        if(current==null||!current.completed()||!s.item.same(current.item)||
            !(s.observedOrigin?(s.fromId()==0?current.from==null:current.from!=null&&current.from.group.id==s.fromId()):selectedGroup(s.from,current.from))||
            !selectedGroup(s.to,current.to))return false;
        OwnerGroupMutation.Member m=new OwnerGroupMutation.Member(current.item.id,current.item.taskId);
        if(current.from!=null&&!current.from.members.contains(m))return false;
        if(containsId(current.to,m.id))return false;
        // The postcondition must still fit the same witness bound.
        if(current.to!=null&&current.to.members.size()>=OwnerGroupMutation.MAX_MEMBERS)
            throw new OwnerGroupMutation.UnsupportedWitness();
        return true;
    }
    private static OwnerGroupMutation.Snapshot changed(OwnerGroupMutation.Snapshot group,
        OwnerGroupMutation.Member member,boolean add)throws OwnerGroupMutation.UnsupportedWitness{
        if(group==null)return null;
        List<OwnerGroupMutation.Member> list=new ArrayList<>(group.members);
        if(add){if(containsId(group,member.id))throw new OwnerGroupMutation.UnsupportedWitness();list.add(member);}
        else if(!list.remove(member))throw new OwnerGroupMutation.UnsupportedWitness();
        list.sort(Comparator.comparing(m->m.id));
        return new OwnerGroupMutation.Snapshot(group.group,group.image,list);
    }
    private static Snapshot expected(Prepared p)throws OwnerGroupMutation.UnsupportedWitness{
        BoundedDownloadRead.AppRow a=p.before.item;
        OwnerGroupMutation.Member m=new OwnerGroupMutation.Member(a.id,a.taskId);
        return new Snapshot(new BoundedDownloadRead.AppRow(a.id,a.taskId,p.to,a.quality,a.path,a.title),
            p.before.transfer,changed(p.before.from,m,false),changed(p.before.to,m,true));
    }
    private static Preparation result(OwnerGroupMutation.Status s){return new Preparation(s,null);}
    private static void interrupted()throws InterruptedException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    private OwnerGroupMutation.Status poison(){uncertain=true;return OwnerGroupMutation.Status.UNKNOWN;}
    // Session must retain the Prepared only for the same current page/generation.
    Preparation prepare(Selection selected){
        if(uncertain)return result(OwnerGroupMutation.Status.UNKNOWN);
        if(selected==null||!selected.valid())return result(OwnerGroupMutation.Status.INVALID);
        if(Thread.currentThread().isInterrupted())return result(OwnerGroupMutation.Status.UNAVAILABLE);
        final Transaction tx;
        try{tx=Objects.requireNonNull(source.begin());}
        catch(OwnerGroupCreate.UncertainTransactionException e){return result(poison());}
        catch(InterruptedException e){Thread.currentThread().interrupt();return result(OwnerGroupMutation.Status.UNAVAILABLE);}
        catch(Exception e){return result(OwnerGroupMutation.Status.UNAVAILABLE);}
        Preparation out=result(OwnerGroupMutation.Status.UNAVAILABLE);boolean ended=false;
        try{
            Snapshot now=tx.snapshot(selected.item.id,selected.fromId(),selected.toId());
            interrupted();
            out=selected(selected,now)?new Preparation(OwnerGroupMutation.Status.PREPARED,
                new Prepared(this,now,selected.fromId(),selected.toId())):result(OwnerGroupMutation.Status.STALE);
        }catch(OwnerGroupMutation.UnsupportedWitness e){out=result(OwnerGroupMutation.Status.UNSUPPORTED);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception ignored){}
        finally{
            try{tx.end();ended=true;}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
            if(!ended)uncertain=true;
        }
        return ended?out:result(OwnerGroupMutation.Status.UNKNOWN);
    }
    // Consumes once, including every unsuccessful confirmation attempt.
    boolean cancel(Prepared p){return p!=null&&p.take(this);}
    OwnerGroupMutation.Status commit(Prepared p){
        if(p==null||!p.take(this))return OwnerGroupMutation.Status.INVALID;
        if(uncertain)return OwnerGroupMutation.Status.UNKNOWN;
        if(Thread.currentThread().isInterrupted())return OwnerGroupMutation.Status.UNAVAILABLE;
        final Transaction tx;
        try{tx=Objects.requireNonNull(source.begin());}
        catch(OwnerGroupCreate.UncertainTransactionException e){return poison();}
        catch(InterruptedException e){Thread.currentThread().interrupt();return OwnerGroupMutation.Status.UNAVAILABLE;}
        catch(Exception e){return OwnerGroupMutation.Status.UNAVAILABLE;}
        OwnerGroupMutation.Status outcome=OwnerGroupMutation.Status.ROLLED_BACK;
        boolean writeAttempted=false,markAttempted=false,marked=false,ended=false;
        try{
            Snapshot now=tx.snapshot(p.before.item.id,p.from,p.to);
            if(!p.before.same(now)||!now.completed())outcome=OwnerGroupMutation.Status.STALE;
            else{
                Snapshot after=expected(p);
                interrupted();writeAttempted=true;
                if(tx.compareAndSet(now.item.id,now.item.taskId,p.from,p.to)==1&&
                    after.same(tx.snapshot(now.item.id,p.from,p.to))){
                    interrupted();markAttempted=true;tx.markSuccessful();marked=true;
                }
            }
        }catch(OwnerGroupMutation.UnsupportedWitness e){if(!writeAttempted)outcome=OwnerGroupMutation.Status.UNSUPPORTED;}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception ignored){}
        finally{
            try{tx.end();ended=true;}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
            if(!ended||(markAttempted&&!marked))uncertain=true;
        }
        if(uncertain)return OwnerGroupMutation.Status.UNKNOWN;
        return marked?OwnerGroupMutation.Status.COMMITTED:outcome;
    }
}
