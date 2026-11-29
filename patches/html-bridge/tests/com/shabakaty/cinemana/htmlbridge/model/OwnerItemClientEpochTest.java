package com.shabakaty.cinemana.htmlbridge.model;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerClientEpoch.*;
public final class OwnerItemClientEpochTest {
    private static int assertions;
    private static final String TOKEN="i:00000000-0000-0000-0000-000000000001",GROUP="g:00000000-0000-0000-0000-000000000001";
    private static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
    private static final class H {
        final OwnerClientEpoch g=new OwnerClientEpoch(11,100);
        long t=0;
        H(boolean member){
            check(g.open(1,t++),"open");check(g.attach(1,2,22,t++),"attach");
            Request root=g.begin(Move.FIRST,t++);check(root!=null&&g.finish(1,2,22,root.serial,Outcome.OBSERVED,true,t++),"root");
            if(member){
                Request m=g.beginMemberOpen(t++);check(m!=null&&g.finish(1,2,22,m.serial,Outcome.OBSERVED,false,t++),"member");
            }
        }
        Request open(){
            Request r=g.beginItemOpen(t++);check(r!=null&&r.item==ItemStep.OPEN&&!r.create&&r.mutation==null,"distinct open");
            return r;
        }
        void picker(){
            Request r=open();check(g.finishItemPage(1,2,22,r.serial,Outcome.OBSERVED,true,t++),"picker page");
        }
        Request prepared(){
            picker();Request r=g.beginItemPrepare(t++);check(r!=null&&r.item==ItemStep.PREPARE,"prepare");
            check(g.finishItemMutation(1,2,22,r.serial,MutationOutcome.PREPARED,TOKEN,t++),"prepared");return r;
        }
    }
    public static void main(String[] args){
        H h=new H(true);h.picker();OwnerClientEpoch g=h.g;
        check(g.begin(Move.FIRST,h.t++)==null&&g.beginMemberPage(Move.REFRESH,h.t++)==null&&g.beginCreate(h.t++)==null&&g.beginMutationPrepare(h.t++)==null,"one lane");
        Request p=g.beginItemPage(Move.NEXT,h.t++);check(p!=null&&p.item==ItemStep.NEXT,"next");
        check(g.finishItemPage(1,2,22,p.serial,Outcome.OBSERVED,false,h.t++)&&g.itemPage()==2&&!g.itemMore(),"page 2");
        check(g.beginItemPage(Move.NEXT,h.t++)==null,"bounded next");
        p=g.beginItemPage(Move.REFRESH,h.t++);Request back=g.beginItemBack(h.t++);
        check(back!=null&&back.serial>p.serial,"back retires pending page");
        check(!g.finishItemPage(1,2,22,p.serial,Outcome.OBSERVED,false,h.t++),"late page ignored");
        check(g.begin(Move.FIRST,h.t++)==null,"wait ACK");
        check(g.finishItemBack(1,2,22,back.serial,true,h.t++)&&!g.memberMode()&&g.page()==0,"fresh root after back");
        check(g.begin(Move.REFRESH,h.t++)==null,"no stale cursor");
        Request first=g.begin(Move.FIRST,h.t++);check(first!=null,"fresh first");
        h=new H(false);h.prepared();g=h.g;
        check(g.beginMutationDecision(TOKEN,true,h.t++)==null&&g.beginItemDecision(GROUP,true,h.t++)==null,"separate authority");
        check(g.beginItemBack(h.t++)==null&&g.begin(Move.FIRST,h.t++)==null,"confirmation blocks other route");
        Request cancel=g.beginItemDecision(TOKEN,false,h.t++);check(cancel!=null&&cancel.item==ItemStep.CANCEL,"explicit cancel");
        check(g.beginItemDecision(TOKEN,true,h.t++)==null,"single decision");
        check(g.finishItemMutation(1,2,22,cancel.serial,MutationOutcome.CANCELED,null,h.t++)&&g.page()==0,"known canceled");
        check(g.beginItemDecision(TOKEN,true,h.t++)==null,"token retired");
        for(MutationOutcome outcome:new MutationOutcome[]{MutationOutcome.COMMITTED,MutationOutcome.STALE,MutationOutcome.ROLLED_BACK,MutationOutcome.REJECTED,MutationOutcome.UNKNOWN}){
            h=new H(true);h.prepared();g=h.g;Request r=g.beginItemDecision(TOKEN,true,h.t++);
            check(r!=null&&r.item==ItemStep.CONFIRM,"confirm");
            check(!g.finishItemMutation(1,3,22,r.serial,outcome,null,h.t++),"wrong generation");
            check(g.beginItemDecision(TOKEN,true,h.t++)==null,"no duplicate");
            check(g.finishItemMutation(1,2,22,r.serial,outcome,null,h.t++),"result "+outcome);
            check(g.phase()==(outcome==MutationOutcome.UNKNOWN?Phase.LOST:Phase.READY),"settlement phase");
            check(g.page()==0&&!g.memberMode()&&g.beginItemDecision(TOKEN,true,h.t++)==null,"retired route");
            if(outcome==MutationOutcome.UNKNOWN)check(g.begin(Move.FIRST,h.t++)==null,"unknown no read/replay");
        }
        h=new H(false);h.prepared();g=h.g;Request r=g.beginItemDecision(TOKEN,true,h.t++);
        check(g.expire(h.t+100)&&g.phase()==Phase.LOST,"confirm timeout");
        check(!g.finishItemMutation(1,2,22,r.serial,MutationOutcome.COMMITTED,null,h.t+101),"late result ignored");
        h=new H(false);h.prepared();g=h.g;r=g.beginItemDecision(TOKEN,true,h.t++);
        check(g.sendFailed(r)&&g.phase()==Phase.LOST,"ambiguous send");
        h=new H(false);h.picker();g=h.g;r=g.beginItemPrepare(h.t++);
        check(!g.finishItemMutation(1,2,22,r.serial,MutationOutcome.PREPARED,GROUP,h.t++)&&g.phase()==Phase.LOST,"wrong token type");
        h=new H(false);h.prepared();g=h.g;r=g.beginItemDecision(TOKEN,true,h.t++);
        check(!g.finishItemMutation(1,2,22,r.serial,MutationOutcome.PREPARED,TOKEN,h.t++)&&g.phase()==Phase.LOST,"malformed result");
        System.out.println("CP_OWNER_ITEM_CLIENT_EPOCH_PASS assertions="+assertions+" serial=shared back=verified cancel=verified confirm=verified unknown=verified timeout=verified replay=verified");
    }
}
