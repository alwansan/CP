package com.shabakaty.cinemana.htmlbridge.model;

/**
 * Client-side, single-thread-confined IPC lifecycle gate. No Android or IO.
 * Epoch must identify a fresh local binding/inbox (or echoed nonce), not merely remote PID.
 * Time is caller monotonic elapsedRealtime. A timeout poisons the current session:
 * the owner may already have advanced its cursor, so never retry NEXT in that session.
 * This gate does not cancel or release the owner's active read.
 */
public final class OwnerClientEpoch {
    public enum Phase { IDLE, CONNECTING, READY, READING, CREATING, LEAVING_MEMBERS, PREPARING_MUTATION, CONFIRMATION_READY, CONFIRMING_MUTATION, CANCELING_MUTATION, ITEM_PICKER_READING, ITEM_PICKER_READY, ITEM_PICKER_LEAVING, ITEM_PREPARING, ITEM_CONFIRMATION_READY, ITEM_CONFIRMING, ITEM_CANCELING, LOST, CLOSED }
    public enum Move { FIRST, NEXT, REFRESH }
    public enum Outcome { OBSERVED, REJECTED, CHANGED, UNAVAILABLE, INVALID }
    public enum CreateOutcome { COMMITTED, INVALID, UNAVAILABLE, ROLLED_BACK, UNKNOWN, REJECTED, MALFORMED }
    public enum MutationStep { PREPARE, CONFIRM, CANCEL }
    public enum ItemStep { OPEN, NEXT, REFRESH, BACK, PREPARE, CONFIRM, CANCEL }
    public enum MutationOutcome { PREPARED, COMMITTED, INVALID, STALE, UNSUPPORTED, UNAVAILABLE, ROLLED_BACK, UNKNOWN, CANCELED, REJECTED, MALFORMED }
    public static final class Request {
        public final long epoch,generation;
        public final int pid,serial;
        public final Move move;
        public final boolean create,members,leaving;
        public final MutationStep mutation;
        public final ItemStep item;
        private Request(long e,long g,int p,int s,Move m){this(e,g,p,s,m,false,false);}
        private Request(long e,long g,int p,int s,Move m,boolean members,boolean leaving){
            this(e,g,p,s,m,members,leaving,null);
        }
        private Request(long e,long g,int p,int s,Move m,boolean members,boolean leaving,MutationStep mutation){
            this(e,g,p,s,m,members,leaving,mutation,null);
        }
        private Request(long e,long g,int p,int s,Move m,boolean members,boolean leaving,MutationStep mutation,ItemStep item){
            epoch=e;generation=g;pid=p;serial=s;move=m;
            create=m==null&&!leaving&&mutation==null&&item==null;this.members=members;this.leaving=leaving;this.mutation=mutation;this.item=item;
        }
    }
    private final long timeoutMs;
    private final int localPid;
    private long epoch,generation,started,lastTime=-1;
    private int pid,serial,page,groupPage;
    private boolean more,groupMore,memberMode,itemMore;
    private int itemPage;
    private Phase phase=Phase.IDLE;
    private Request active;
    private String confirmationToken;
    public OwnerClientEpoch(int localPid,long timeoutMs){
        if(localPid<=0||timeoutMs<1||timeoutMs>120000)throw new IllegalArgumentException("limits");
        this.localPid=localPid;this.timeoutMs=timeoutMs;
    }
    private void time(long now){
        if(now<0||now<lastTime)throw new IllegalArgumentException("monotonic time");
        lastTime=now;
    }
    private void clear(){generation=0;pid=0;serial=0;page=0;more=false;active=null;groupPage=0;groupMore=false;memberMode=false;confirmationToken=null;itemPage=0;itemMore=false;}
    private void lose(){clear();phase=Phase.LOST;}
    private boolean mutationInFlight(){return phase==Phase.PREPARING_MUTATION||phase==Phase.CONFIRMING_MUTATION||phase==Phase.CANCELING_MUTATION;}
    private boolean due(long now){return (phase==Phase.CONNECTING||phase==Phase.READING||phase==Phase.CREATING||phase==Phase.LEAVING_MEMBERS||mutationInFlight()||itemInFlight())&&now-started>=timeoutMs;}
    private boolean itemInFlight(){return phase==Phase.ITEM_PICKER_READING||phase==Phase.ITEM_PICKER_LEAVING||phase==Phase.ITEM_PREPARING||phase==Phase.ITEM_CONFIRMING||phase==Phase.ITEM_CANCELING;}
    public Phase phase(){return phase;}
    public int itemPage(){return itemPage;}
    public boolean itemMore(){return itemMore;}
    public long epoch(){return epoch;}
    public int page(){return page;}
    public boolean more(){return more;}
    public boolean memberMode(){return memberMode;}
    public int pendingSerial(){return active==null?0:active.serial;}
    /** Explicit fresh binding only. Cannot replace a healthy or busy session. */
    public boolean open(long e,long now){
        time(now);
        if((phase!=Phase.IDLE&&phase!=Phase.LOST)||e<=epoch||e<=0)return false;
        clear();epoch=e;started=now;phase=Phase.CONNECTING;return true;
    }
    public boolean attach(long e,long g,int ownerPid,long now){
        time(now);
        if(e!=epoch||phase!=Phase.CONNECTING)return false;
        if(due(now)){lose();return false;}
        if(g<=0||ownerPid<=0||ownerPid==localPid)return false;
        generation=g;pid=ownerPid;phase=Phase.READY;return true;
    }
    public Request begin(Move move,long now){
        time(now);
        if(memberMode||phase!=Phase.READY||move==null||serial==Integer.MAX_VALUE)return null;
        if(move==Move.NEXT&&(page==0||!more||page==Integer.MAX_VALUE))return null;
        if(move==Move.REFRESH&&page==0)return null;
        active=new Request(epoch,generation,pid,++serial,move);started=now;phase=Phase.READING;
        return active;
    }
    /** Enter a group only from an observed group page. The caller validates
     * the ephemeral handle against that exact displayed page; the owner is authoritative. */
    public Request beginMemberOpen(long now){
        time(now);
        if(memberMode||phase!=Phase.READY||page==0||serial==Integer.MAX_VALUE)return null;
        groupPage=page;groupMore=more;page=0;more=false;memberMode=true;
        active=new Request(epoch,generation,pid,++serial,Move.FIRST,true,false);
        started=now;phase=Phase.READING;return active;
    }
    public Request beginMemberPage(Move move,long now){
        time(now);
        if(!memberMode||phase!=Phase.READY||page==0||move==null||move==Move.FIRST||serial==Integer.MAX_VALUE||
            (move==Move.NEXT&&(!more||page==Integer.MAX_VALUE)))return null;
        active=new Request(epoch,generation,pid,++serial,move,true,false);
        started=now;phase=Phase.READING;return active;
    }
    /** Retire the pending member reply immediately, but never release owner
     * work locally. Only a matching acknowledged Back permits a group refresh. */
    public Request beginMemberBack(long now){
        time(now);
        if(!memberMode||(phase!=Phase.READY&&(phase!=Phase.READING||active==null||!active.members)))return null;
        if(due(now)||serial==Integer.MAX_VALUE){lose();return null;}
        active=new Request(epoch,generation,pid,++serial,null,true,true);
        page=0;more=false;started=now;phase=Phase.LEAVING_MEMBERS;return active;
    }
    public boolean finishMemberBack(long e,long g,int ownerPid,int s,boolean acknowledged,long now){
        time(now);
        if(active==null||!active.leaving||phase!=Phase.LEAVING_MEMBERS||e!=epoch||g!=generation||ownerPid!=pid||s!=active.serial)return false;
        if(due(now)||!acknowledged){lose();return false;}
        page=groupPage;more=groupMore;groupPage=0;groupMore=false;memberMode=false;
        active=null;phase=Phase.READY;return true;
    }
    /** Explicit user-confirmed create, never an automatic read or retry. */
    public Request beginCreate(long now){
        time(now);
        if(memberMode||phase!=Phase.READY||page==0||serial==Integer.MAX_VALUE)return null;
        active=new Request(epoch,generation,pid,++serial,null);started=now;phase=Phase.CREATING;
        return active;
    }
    public boolean finishCreate(long e,long g,int ownerPid,int s,CreateOutcome outcome,long now){
        time(now);
        if(active==null||phase!=Phase.CREATING||!active.create||e!=epoch||g!=generation||ownerPid!=pid||s!=active.serial)return false;
        if(due(now)){lose();return false;}
        if(outcome==null||outcome==CreateOutcome.MALFORMED){lose();return false;}
        if(outcome==CreateOutcome.UNKNOWN){lose();return true;}
        // A known admitted result invalidates native group cursors. REJECTED
        // means not admitted; the caller can explicitly read again.
        if(outcome!=CreateOutcome.REJECTED){page=0;more=false;}
        active=null;phase=Phase.READY;return true;
    }
    /** Only the real group client calls this after validating a selected
     * row from its current observed page. The owner resolves the identity. */
    public Request beginMutationPrepare(long now){
        time(now);
        if(memberMode||phase!=Phase.READY||page==0||serial==Integer.MAX_VALUE)return null;
        confirmationToken=null;
        active=new Request(epoch,generation,pid,++serial,null,false,false,MutationStep.PREPARE);
        started=now;phase=Phase.PREPARING_MUTATION;return active;
    }
    /** No second command can reuse this confirmation, even if send fails. */
    public Request beginMutationDecision(String token,boolean confirm,long now){
        time(now);
        if(phase!=Phase.CONFIRMATION_READY||serial==Integer.MAX_VALUE||confirmationToken==null||
            !confirmationToken.equals(token))return null;
        confirmationToken=null;
        active=new Request(epoch,generation,pid,++serial,null,false,false,confirm?MutationStep.CONFIRM:MutationStep.CANCEL);
        started=now;phase=confirm?Phase.CONFIRMING_MUTATION:Phase.CANCELING_MUTATION;return active;
    }
    private static boolean allowed(MutationStep step,MutationOutcome outcome){
        if(outcome==null||outcome==MutationOutcome.MALFORMED)return false;
        switch(step){
            case PREPARE:return outcome==MutationOutcome.PREPARED||outcome==MutationOutcome.INVALID||
                outcome==MutationOutcome.STALE||outcome==MutationOutcome.UNSUPPORTED||outcome==MutationOutcome.UNAVAILABLE||
                outcome==MutationOutcome.UNKNOWN||outcome==MutationOutcome.REJECTED;
            case CONFIRM:return outcome!=MutationOutcome.PREPARED&&outcome!=MutationOutcome.CANCELED;
            case CANCEL:return outcome==MutationOutcome.CANCELED||outcome==MutationOutcome.REJECTED;
            default:return false;
        }
    }
    /** Caller already validated exact action/title/name/count and envelope.
     * Confirmation-ready is idle for timers, but blocks all other reads and
     * writes. Only a decision or detach may retire that confirmation. */
    public boolean finishMutation(long e,long g,int ownerPid,int s,MutationOutcome outcome,String token,long now){
        time(now);
        if(active==null||active.mutation==null||!mutationInFlight()||e!=epoch||g!=generation||ownerPid!=pid||s!=active.serial)return false;
        if(due(now)||!allowed(active.mutation,outcome)||
            (outcome==MutationOutcome.PREPARED?!OwnerGroupMutation.tokenShape(token):token!=null)){
            lose();return false;
        }
        if(outcome==MutationOutcome.UNKNOWN){lose();return true;}
        active=null;
        if(outcome==MutationOutcome.PREPARED){confirmationToken=token;phase=Phase.CONFIRMATION_READY;return true;}
        // Even rejection may have consumed the selection/token on the owner.
        // Require FIRST, never retry a write or use an earlier cursor.
        confirmationToken=null;page=0;more=false;phase=Phase.READY;return true;
    }
    // Item authority is distinct from the group mutation token and uses the
    // same serial sequence, timer and active request. No second owner lane.
    public static boolean itemTokenShape(String token){
        return token!=null&&token.matches("i:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
    private Request beginItem(ItemStep step,Phase next,long now){
        active=new Request(epoch,generation,pid,++serial,null,false,false,null,step);
        started=now;phase=next;return active;
    }
    public Request beginItemOpen(long now){
        time(now);
        if(phase!=Phase.READY||page==0||serial==Integer.MAX_VALUE)return null;
        itemPage=0;itemMore=false;
        return beginItem(ItemStep.OPEN,Phase.ITEM_PICKER_READING,now);
    }
    public Request beginItemPage(Move move,long now){
        time(now);
        if(phase!=Phase.ITEM_PICKER_READY||itemPage==0||serial==Integer.MAX_VALUE||
            (move!=Move.REFRESH&&move!=Move.NEXT)||(move==Move.NEXT&&(!itemMore||itemPage==Integer.MAX_VALUE)))return null;
        return beginItem(move==Move.NEXT?ItemStep.NEXT:ItemStep.REFRESH,Phase.ITEM_PICKER_READING,now);
    }
    public Request beginItemBack(long now){
        time(now);
        if(phase!=Phase.ITEM_PICKER_READY&&phase!=Phase.ITEM_PICKER_READING)return null;
        if(due(now)||serial==Integer.MAX_VALUE){lose();return null;}
        return beginItem(ItemStep.BACK,Phase.ITEM_PICKER_LEAVING,now);
    }
    private boolean matchesItem(long e,long g,int ownerPid,int s){
        return active!=null&&active.item!=null&&e==epoch&&g==generation&&ownerPid==pid&&s==active.serial;
    }
    private void itemSettled(){
        // The owner reset its root/member routes when it opened the picker.
        // Re-enter the original root tab via FIRST; never reuse old handles.
        itemPage=0;itemMore=false;page=0;more=false;groupPage=0;groupMore=false;
        memberMode=false;confirmationToken=null;active=null;phase=Phase.READY;
    }
    public boolean finishItemPage(long e,long g,int ownerPid,int s,Outcome outcome,boolean hasMore,long now){
        time(now);
        if(phase!=Phase.ITEM_PICKER_READING||!matchesItem(e,g,ownerPid,s))return false;
        if(due(now)||outcome==null||outcome==Outcome.INVALID||(outcome!=Outcome.OBSERVED&&hasMore)){lose();return false;}
        if(outcome!=Outcome.OBSERVED){itemSettled();return true;}
        if(active.item==ItemStep.OPEN)itemPage=1;
        else if(active.item==ItemStep.NEXT)itemPage++;
        itemMore=hasMore;active=null;phase=Phase.ITEM_PICKER_READY;return true;
    }
    public boolean finishItemBack(long e,long g,int ownerPid,int s,boolean acknowledged,long now){
        time(now);
        if(phase!=Phase.ITEM_PICKER_LEAVING||!matchesItem(e,g,ownerPid,s))return false;
        if(due(now)||!acknowledged){lose();return false;}
        itemSettled();return true;
    }
    public Request beginItemPrepare(long now){
        time(now);
        if(phase!=Phase.ITEM_PICKER_READY||itemPage==0||serial==Integer.MAX_VALUE)return null;
        confirmationToken=null;
        return beginItem(ItemStep.PREPARE,Phase.ITEM_PREPARING,now);
    }
    public Request beginItemDecision(String token,boolean confirm,long now){
        time(now);
        if(phase!=Phase.ITEM_CONFIRMATION_READY||serial==Integer.MAX_VALUE||
            confirmationToken==null||!confirmationToken.equals(token)||!itemTokenShape(token))return null;
        confirmationToken=null;
        return beginItem(confirm?ItemStep.CONFIRM:ItemStep.CANCEL,confirm?Phase.ITEM_CONFIRMING:Phase.ITEM_CANCELING,now);
    }
    public boolean finishItemMutation(long e,long g,int ownerPid,int s,MutationOutcome outcome,String token,long now){
        time(now);
        if(!matchesItem(e,g,ownerPid,s)||(phase!=Phase.ITEM_PREPARING&&phase!=Phase.ITEM_CONFIRMING&&phase!=Phase.ITEM_CANCELING))return false;
        MutationStep step=active.item==ItemStep.PREPARE?MutationStep.PREPARE:active.item==ItemStep.CONFIRM?MutationStep.CONFIRM:MutationStep.CANCEL;
        if(due(now)||!allowed(step,outcome)||(outcome==MutationOutcome.PREPARED?!itemTokenShape(token):token!=null)){
            lose();return false;
        }
        if(outcome==MutationOutcome.UNKNOWN){lose();return true;}
        if(outcome==MutationOutcome.PREPARED){
            active=null;confirmationToken=token;phase=Phase.ITEM_CONFIRMATION_READY;return true;
        }
        itemSettled();return true;
    }
    /** Call only after envelope & payload validation on serialized delivery worker.
     * INVALID poisons the session, since remote cursor advancement is unknowable.
     * REJECTED/CHANGED/UNAVAILABLE must be explicit owner outcomes known not to advance.
     */
    public boolean finish(long e,long g,int ownerPid,int s,Outcome outcome,boolean hasMore,long now){
        time(now);
        if(active==null||phase!=Phase.READING||e!=epoch||g!=generation||ownerPid!=pid||s!=active.serial)return false;
        if(due(now)){lose();return false;}
        if(outcome==null||outcome==Outcome.INVALID||(active.members&&outcome==Outcome.REJECTED)){lose();return false;}
        if(active.members&&outcome!=Outcome.OBSERVED){page=0;more=false;}
        if(outcome==Outcome.OBSERVED){
            if(active.move==Move.FIRST)page=1;
            else if(active.move==Move.NEXT)page++;
            more=hasMore;
        }
        active=null;phase=Phase.READY;return true;
    }
    /** Send failure is ambiguous; do not assume no dispatch. */
    public boolean sendFailed(Request r){
        if(r==null||r!=active||(phase!=Phase.READING&&phase!=Phase.CREATING&&phase!=Phase.LEAVING_MEMBERS&&!mutationInFlight()&&!itemInFlight()))return false;
        lose();return true;
    }
    public boolean expire(long now){
        time(now);
        if(!due(now))return false;
        lose();return true;
    }
    public boolean disconnect(long e){
        if(e!=epoch||phase==Phase.IDLE||phase==Phase.LOST||phase==Phase.CLOSED)return false;
        lose();return true;
    }
    public void close(){clear();phase=Phase.CLOSED;}
}
