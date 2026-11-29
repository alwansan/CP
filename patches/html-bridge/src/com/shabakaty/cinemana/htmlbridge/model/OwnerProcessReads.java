package com.shabakaty.cinemana.htmlbridge.model;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/**
 * One instance per OWNER PROCESS, not per Service or renderer.
 * Each service attachment receives a fresh lease. A retired lease cannot detach
 * a replacement lease, and retirement never interrupts or releases a running read.
 * All callbacks must still be checked on the delivery thread immediately before use.
 */
public final class OwnerProcessReads {
    private final OwnerPageSession session;
    private final Executor worker;
    private long generation;
    private Lease current;

    public static final class Lease {
        private final OwnerProcessReads owner;
        public final long generation;
        private Lease(OwnerProcessReads owner,long generation){this.owner=owner;this.generation=generation;}
    }
    public enum Submission { ACCEPTED, REJECTED, EXECUTOR_UNAVAILABLE }

    public OwnerProcessReads(OwnerPageRead reader,Executor worker){
        this(reader,null,worker);
    }
    public OwnerProcessReads(OwnerPageRead reader,OwnerGroupRead groupReader,Executor worker){
        this(reader,groupReader,null,worker);
    }
    public OwnerProcessReads(OwnerPageRead reader,OwnerGroupRead groupReader,OwnerGroupCreate creator,Executor worker){
        this(reader,groupReader,creator,null,worker);
    }
    public OwnerProcessReads(OwnerPageRead reader,OwnerGroupRead groupReader,OwnerGroupCreate creator,OwnerGroupMutation mutation,Executor worker){
        this(reader,groupReader,creator,mutation,null,worker);
    }
    OwnerProcessReads(OwnerPageRead reader,OwnerGroupRead groupReader,OwnerGroupCreate creator,OwnerGroupMutation mutation,OwnerItemMembership item,Executor worker){
        this.session=new OwnerPageSession(Objects.requireNonNull(reader),groupReader,creator,mutation,item);
        this.worker=Objects.requireNonNull(worker);
    }
    // Same original source instance shares worker affinity and transaction code.
    public static OwnerProcessReads withItemMembership(OwnerPageRead reader,OwnerGroupRead groupReader,OwnerGroupCreate creator,
        ExistingOwnerGroupMutationSource source,Executor worker){
        return new OwnerProcessReads(reader,groupReader,creator,new OwnerGroupMutation(source),new OwnerItemMembership(source.itemSource()),worker);
    }
    public synchronized Lease attach(){
        if(generation==Long.MAX_VALUE)throw new IllegalStateException("generation exhausted");
        final long next=generation+1;
        if(!session.attach(next))throw new IllegalStateException("session attach failed");
        generation=next;
        current=new Lease(this,next);
        return current;
    }
    public synchronized boolean isCurrent(Lease lease){return lease!=null&&lease.owner==this&&current==lease;}
    public synchronized boolean detach(Lease lease){
        if(!isCurrent(lease))return false;
        session.detach(lease.generation);
        current=null;
        return true;
    }
    public Submission submit(Lease lease,long serial,OwnerPageSession.Move move,Consumer<OwnerPageSession.View> delivery){
        return submit(lease,serial,move,delivery,false);
    }
    public Submission submitGroups(Lease lease,long serial,OwnerPageSession.Move move,Consumer<OwnerPageSession.View> delivery){
        return submit(lease,serial,move,delivery,true);
    }
    private Submission submit(Lease lease,long serial,OwnerPageSession.Move move,Consumer<OwnerPageSession.View> delivery,boolean groups){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=groups?session.beginGroups(lease.generation,serial,move):session.begin(lease.generation,serial,move);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleRead(ticket,delivery);
    }
    public Submission submitMembers(Lease lease,long serial,String handle,Consumer<OwnerPageSession.View> delivery){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginMembers(lease.generation,serial,handle);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleRead(ticket,delivery);
    }
    public Submission submitMemberPage(Lease lease,long serial,OwnerPageSession.Move move,Consumer<OwnerPageSession.View> delivery){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginMemberPage(lease.generation,serial,move);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleRead(ticket,delivery);
    }
    public synchronized boolean leaveMembers(Lease lease){
        return isCurrent(lease)&&session.leaveMembers(lease.generation);
    }
    public synchronized boolean leaveMembers(Lease lease,long serial){
        return isCurrent(lease)&&session.leaveMembers(lease.generation,serial);
    }
    private Submission scheduleRead(OwnerPageSession.Ticket ticket,Consumer<OwnerPageSession.View> delivery){
        try{
            worker.execute(()->{
                OwnerPageSession.View result=null;
                try{result=session.execute(ticket);}
                catch(InterruptedException e){Thread.currentThread().interrupt();}
                catch(Exception ignored){}
                // A null result means no observation. Never mutate service or UI from this worker.
                delivery.accept(result);
            });
            return Submission.ACCEPTED;
        }catch(RejectedExecutionException e){
            session.abandon(ticket);
            return Submission.EXECUTOR_UNAVAILABLE;
        }
    }
    public Submission submitCreate(Lease lease,long serial,String name,Consumer<OwnerPageSession.CreateView> delivery){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginCreate(lease.generation,serial,name);
            if(ticket==null)return Submission.REJECTED;
        }
        try{
            worker.execute(()->delivery.accept(session.executeCreate(ticket)));
            return Submission.ACCEPTED;
        }catch(RejectedExecutionException e){
            session.abandon(ticket);return Submission.EXECUTOR_UNAVAILABLE;
        }
    }
    public Submission submitMutation(Lease lease,long serial,String handle,OwnerGroupMutation.Action action,String name,Consumer<OwnerPageSession.MutationView> delivery){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginMutation(lease.generation,serial,handle,action,name);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleMutation(ticket,delivery);
    }
    public Submission submitConfirmMutation(Lease lease,long serial,String token,Consumer<OwnerPageSession.MutationView> delivery){
        Objects.requireNonNull(delivery);
        final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginConfirmMutation(lease.generation,serial,token);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleMutation(ticket,delivery);
    }
    public synchronized boolean cancelMutation(Lease lease,long serial,String token){
        return isCurrent(lease)&&session.cancelMutation(lease.generation,serial,token);
    }
    private Submission scheduleMutation(OwnerPageSession.Ticket ticket,Consumer<OwnerPageSession.MutationView> delivery){
        try{
            worker.execute(()->delivery.accept(session.executeMutation(ticket)));
            return Submission.ACCEPTED;
        }catch(RejectedExecutionException e){
            session.abandon(ticket);return Submission.EXECUTOR_UNAVAILABLE;
        }
    }
    public Submission submitItemDestinations(Lease lease,long serial,String handle,Consumer<OwnerPageSession.View> delivery){
        Objects.requireNonNull(delivery);final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginItemDestinations(lease.generation,serial,handle);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleRead(ticket,delivery);
    }
    public Submission submitItemDestinationPage(Lease lease,long serial,OwnerPageSession.Move move,Consumer<OwnerPageSession.View> delivery){
        Objects.requireNonNull(delivery);final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginItemDestinationPage(lease.generation,serial,move);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleRead(ticket,delivery);
    }
    public synchronized boolean leaveItemDestinations(Lease lease,long serial){
        return isCurrent(lease)&&session.leaveItemDestinations(lease.generation,serial);
    }
    public Submission submitItemMutation(Lease lease,long serial,String destination,Consumer<OwnerPageSession.ItemMutationView> delivery){
        Objects.requireNonNull(delivery);final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginItemMutation(lease.generation,serial,destination);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleItem(ticket,delivery);
    }
    public Submission submitConfirmItem(Lease lease,long serial,String token,Consumer<OwnerPageSession.ItemMutationView> delivery){
        Objects.requireNonNull(delivery);final OwnerPageSession.Ticket ticket;
        synchronized(this){
            if(!isCurrent(lease))return Submission.REJECTED;
            ticket=session.beginConfirmItem(lease.generation,serial,token);
            if(ticket==null)return Submission.REJECTED;
        }
        return scheduleItem(ticket,delivery);
    }
    public synchronized boolean cancelItem(Lease lease,long serial,String token){
        return isCurrent(lease)&&session.cancelItem(lease.generation,serial,token);
    }
    private Submission scheduleItem(OwnerPageSession.Ticket ticket,Consumer<OwnerPageSession.ItemMutationView> delivery){
        try{
            worker.execute(()->{
                OwnerPageSession.ItemMutationView result=null;
                // Session marks uncertainty before throwing; communicate a status-only
                // UNKNOWN instead of losing a live client's admitted decision reply.
                try{result=session.executeItemMutation(ticket);}
                catch(RuntimeException ignored){}
                delivery.accept(result);
            });
            return Submission.ACCEPTED;
        }catch(RejectedExecutionException e){
            session.abandon(ticket);return Submission.EXECUTOR_UNAVAILABLE;
        }
    }
    public synchronized boolean canDeliverItem(Lease lease,OwnerPageSession.ItemMutationView view){
        return isCurrent(lease)&&session.isCurrentItem(view);
    }
    public synchronized boolean canDeliverMutation(Lease lease,OwnerPageSession.MutationView view){
        return isCurrent(lease)&&session.isCurrentMutation(view);
    }
    public synchronized boolean canDeliverCreate(Lease lease,OwnerPageSession.CreateView view){
        return isCurrent(lease)&&session.isCurrentCreate(view);
    }
    public synchronized boolean canDeliver(Lease lease,OwnerPageSession.View view){
        return isCurrent(lease)&&session.isCurrent(view);
    }
}
