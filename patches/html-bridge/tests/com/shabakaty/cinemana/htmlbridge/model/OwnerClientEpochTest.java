package com.shabakaty.cinemana.htmlbridge.model;
import static com.shabakaty.cinemana.htmlbridge.model.OwnerClientEpoch.*;
public final class OwnerClientEpochTest {
    static int checks;
    static void ok(boolean b){checks++;if(!b)throw new AssertionError("assert "+checks);}
    static Request begin(OwnerClientEpoch g,Move m,long t){Request r=g.begin(m,t);ok(r!=null);return r;}
    static boolean finish(OwnerClientEpoch g,Request r,Outcome o,boolean more,long now){return g.finish(r.epoch,r.generation,r.pid,r.serial,o,more,now);}
    private static void mutationEpoch(){
        final String token="g:12345678-1234-1234-1234-123456789abc",other="g:aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        OwnerClientEpoch g=new OwnerClientEpoch(1,100);
        ok(g.open(1,0)&&g.attach(1,5,2,1)&&g.beginMutationPrepare(2)==null);
        Request p=begin(g,Move.FIRST,3);ok(finish(g,p,Outcome.OBSERVED,true,4));
        p=g.beginMutationPrepare(5);
        ok(p!=null&&p.mutation==MutationStep.PREPARE&&!p.create&&!p.members&&p.serial==2);
        ok(g.begin(Move.FIRST,6)==null&&g.beginCreate(7)==null&&g.beginMemberOpen(8)==null&&g.beginMutationDecision(token,true,9)==null);
        ok(!g.finishMutation(1,6,2,2,MutationOutcome.PREPARED,token,10));
        ok(!g.finishMutation(2,5,2,2,MutationOutcome.PREPARED,token,11));
        ok(!g.finishMutation(1,5,3,2,MutationOutcome.PREPARED,token,12));
        ok(!g.finishMutation(1,5,2,1,MutationOutcome.PREPARED,token,13));
        ok(g.finishMutation(1,5,2,2,MutationOutcome.PREPARED,token,14)&&g.phase()==Phase.CONFIRMATION_READY);
        ok(!g.expire(10000)&&g.begin(Move.FIRST,10001)==null&&g.beginCreate(10002)==null&&g.beginMemberOpen(10003)==null);
        ok(g.beginMutationDecision(other,true,10004)==null);
        Request cancel=g.beginMutationDecision(token,false,10005);
        ok(cancel!=null&&cancel.mutation==MutationStep.CANCEL&&cancel.serial==3&&!cancel.create);
        ok(g.beginMutationDecision(token,true,10006)==null);
        ok(!g.finishMutation(1,5,2,2,MutationOutcome.PREPARED,token,10007));
        ok(g.finishMutation(1,5,2,3,MutationOutcome.CANCELED,null,10008)&&g.phase()==Phase.READY&&g.page()==0);
        ok(g.beginMutationPrepare(10009)==null&&g.begin(Move.REFRESH,10010)==null);
        p=begin(g,Move.FIRST,10011);ok(finish(g,p,Outcome.OBSERVED,false,10012));
        p=g.beginMutationPrepare(10013);ok(g.finishMutation(1,5,2,p.serial,MutationOutcome.PREPARED,other,10014));
        Request confirm=g.beginMutationDecision(other,true,10015);
        ok(confirm!=null&&confirm.mutation==MutationStep.CONFIRM&&!confirm.create&&g.beginMutationDecision(other,true,10016)==null);
        ok(g.begin(Move.FIRST,10017)==null&&g.beginCreate(10018)==null);
        ok(g.finishMutation(1,5,2,confirm.serial,MutationOutcome.COMMITTED,null,10019)&&g.page()==0);
        p=begin(g,Move.FIRST,10020);ok(finish(g,p,Outcome.OBSERVED,false,10021));
        p=g.beginMutationPrepare(10022);ok(g.finishMutation(1,5,2,p.serial,MutationOutcome.STALE,null,10023)&&g.page()==0);
        p=begin(g,Move.FIRST,10024);ok(finish(g,p,Outcome.OBSERVED,false,10025));
        p=g.beginMutationPrepare(10026);ok(g.finishMutation(1,5,2,p.serial,MutationOutcome.PREPARED,token,10027));
        confirm=g.beginMutationDecision(token,true,10028);
        ok(g.finishMutation(1,5,2,confirm.serial,MutationOutcome.UNKNOWN,null,10029)&&g.phase()==Phase.LOST);
        ok(g.beginMutationDecision(token,true,10030)==null&&g.begin(Move.FIRST,10031)==null);
        // All three in-flight phases obey exact monotonic deadline and retire
        // the token on timeout or send failure. No automatic confirmation.
        for(MutationStep step:MutationStep.values()){
            for(int dt:new int[]{99,100,101}){
                OwnerClientEpoch x=new OwnerClientEpoch(1,100);ok(x.open(1,0)&&x.attach(1,8,2,1));
                Request q=begin(x,Move.FIRST,2);ok(finish(x,q,Outcome.OBSERVED,false,3));
                q=x.beginMutationPrepare(4);int started=4;
                MutationOutcome outcome=MutationOutcome.PREPARED;String replyToken=token;
                if(step!=MutationStep.PREPARE){
                    ok(x.finishMutation(1,8,2,q.serial,MutationOutcome.PREPARED,token,5));
                    q=x.beginMutationDecision(token,step==MutationStep.CONFIRM,6);started=6;replyToken=null;
                    outcome=step==MutationStep.CONFIRM?MutationOutcome.COMMITTED:MutationOutcome.CANCELED;
                }
                ok(x.finishMutation(1,8,2,q.serial,outcome,replyToken,started+dt)==(dt<100));
                ok(x.phase()==(dt>=100?Phase.LOST:step==MutationStep.PREPARE?Phase.CONFIRMATION_READY:Phase.READY));
                if(dt>=100)ok(x.beginMutationDecision(token,true,started+dt+1)==null);
            }
        }
        for(int which=0;which<6;which++){
            OwnerClientEpoch x=new OwnerClientEpoch(1,100);ok(x.open(1,0)&&x.attach(1,8,2,1));
            Request q=begin(x,Move.FIRST,2);ok(finish(x,q,Outcome.OBSERVED,false,3));q=x.beginMutationPrepare(4);
            if(which==0)ok(!x.finishMutation(1,8,2,q.serial,MutationOutcome.PREPARED,"bad",5)&&x.phase()==Phase.LOST);
            if(which==1)ok(!x.finishMutation(1,8,2,q.serial,MutationOutcome.COMMITTED,null,5)&&x.phase()==Phase.LOST);
            if(which>=2){
                ok(x.finishMutation(1,8,2,q.serial,MutationOutcome.PREPARED,token,5));
                if(which==2){ok(x.disconnect(1)&&x.phase()==Phase.LOST&&x.beginMutationDecision(token,true,6)==null);continue;}
                q=x.beginMutationDecision(token,which!=5,6);
                if(which==3)ok(x.sendFailed(q)&&x.phase()==Phase.LOST);
                if(which==4)ok(!x.finishMutation(1,8,2,q.serial,MutationOutcome.PREPARED,token,7)&&x.phase()==Phase.LOST);
                if(which==5)ok(!x.finishMutation(1,8,2,q.serial,MutationOutcome.COMMITTED,null,7)&&x.phase()==Phase.LOST);
            }
        }
        System.out.println("CP_OWNER_CLIENT_MUTATION_EPOCH_PASS confirmation=verified cancel=verified sharedSerial=verified deadline=verified unknown=verified noAutoReplay=verified");
    }
    public static void main(String[] args){
        OwnerClientEpoch g=new OwnerClientEpoch(11,100);
        ok(g.phase()==Phase.IDLE);ok(!g.open(0,0));ok(g.open(1,0));
        ok(!g.attach(2,1,12,1));ok(!g.attach(1,0,12,2));ok(!g.attach(1,1,11,3));
        ok(g.attach(1,1,12,4));ok(!g.open(2,5));ok(g.begin(Move.NEXT,6)==null);
        ok(g.begin(Move.REFRESH,7)==null);
        Request a=begin(g,Move.FIRST,8);
        ok(g.begin(Move.FIRST,9)==null);ok(g.pendingSerial()==1);
        ok(!g.finish(2,1,12,1,Outcome.OBSERVED,true,10));
        ok(!g.finish(1,2,12,1,Outcome.OBSERVED,true,11));
        ok(!g.finish(1,1,13,1,Outcome.OBSERVED,true,12));
        ok(!g.finish(1,1,12,2,Outcome.OBSERVED,true,13));
        ok(finish(g,a,Outcome.OBSERVED,true,14));ok(g.page()==1&&g.more());
        ok(!finish(g,a,Outcome.OBSERVED,false,15));ok(g.more());
        for(int i=2;i<=19;i++){
            Request n=begin(g,Move.NEXT,16+(i-2)*4);
            ok(n.serial==i);ok(finish(g,n,Outcome.OBSERVED,i<19,17+(i-2)*4));ok(g.page()==i);ok(g.more()==(i<19));
        }
        ok(g.begin(Move.NEXT,89)==null);
        Request refresh=begin(g,Move.REFRESH,90);ok(finish(g,refresh,Outcome.CHANGED,false,91));ok(g.page()==19&&!g.more());
        refresh=begin(g,Move.REFRESH,92);ok(finish(g,refresh,Outcome.UNAVAILABLE,false,93));ok(g.page()==19);
        a=begin(g,Move.FIRST,94);ok(finish(g,a,Outcome.REJECTED,false,95));ok(g.page()==19);
        a=begin(g,Move.FIRST,96);ok(!g.expire(195));ok(g.expire(196));
        ok(g.phase()==Phase.LOST&&g.page()==0&&!g.more());ok(g.begin(Move.NEXT,197)==null);
        ok(!finish(g,a,Outcome.OBSERVED,true,198));ok(!g.open(1,199));ok(g.open(2,200));
        // Same owner PID/generation reused after service re-creation; old local epoch still rejected.
        ok(!g.attach(1,1,12,201));ok(g.attach(2,1,12,202));
        Request b=begin(g,Move.FIRST,203);ok(!g.finish(1,1,12,1,Outcome.OBSERVED,true,204));
        ok(g.phase()==Phase.READING);ok(!g.disconnect(1));ok(g.disconnect(2));ok(g.phase()==Phase.LOST);
        ok(!finish(g,b,Outcome.OBSERVED,true,205));ok(g.open(3,206));ok(!g.attach(3,1,12,306));
        ok(g.phase()==Phase.LOST);ok(g.open(4,307));ok(g.attach(4,1,12,308));
        b=begin(g,Move.FIRST,309);ok(!finish(g,b,Outcome.OBSERVED,true,409));ok(g.phase()==Phase.LOST);
        ok(g.open(5,410));ok(g.attach(5,2,12,411));b=begin(g,Move.FIRST,412);
        ok(!finish(g,b,Outcome.INVALID,false,413));ok(g.phase()==Phase.LOST);
        ok(g.open(6,414));ok(g.attach(6,3,12,415));b=begin(g,Move.FIRST,416);
        ok(!g.sendFailed(a));ok(g.sendFailed(b));ok(g.phase()==Phase.LOST);
        ok(g.open(7,417));ok(g.attach(7,4,12,418));b=begin(g,Move.FIRST,419);
        g.close();ok(!finish(g,b,Outcome.OBSERVED,true,420));ok(g.phase()==Phase.CLOSED);
        ok(!g.open(8,421));ok(!g.disconnect(7));
        // Sweep exact deadline boundaries and stale reply identities.
        for(int dt=0;dt<=105;dt++){
            OwnerClientEpoch x=new OwnerClientEpoch(1,100);ok(x.open(1,0));ok(x.attach(1,1,2,1));
            Request q=begin(x,Move.FIRST,2);
            ok(!x.finish(1,1,3,q.serial,Outcome.OBSERVED,true,2+dt));
            ok(finish(x,q,Outcome.OBSERVED,true,2+dt)==(dt<100));
            ok(x.phase()==(dt<100?Phase.READY:Phase.LOST));
        }
        try{g.expire(420);throw new AssertionError("non-monotonic accepted");}catch(IllegalArgumentException expected){checks++;}
        OwnerClientEpoch x=new OwnerClientEpoch(1,100);
        ok(x.open(1,0));ok(x.attach(1,7,2,1));ok(x.beginCreate(2)==null);
        Request q=begin(x,Move.FIRST,3);ok(finish(x,q,Outcome.OBSERVED,true,4));
        q=x.beginCreate(5);ok(q!=null&&q.create&&q.serial==2&&x.phase()==Phase.CREATING);
        ok(x.beginCreate(6)==null&&x.begin(Move.NEXT,7)==null);
        ok(!finish(x,q,Outcome.OBSERVED,false,8));
        ok(!x.finishCreate(1,8,2,q.serial,CreateOutcome.COMMITTED,9));
        ok(x.finishCreate(1,7,2,q.serial,CreateOutcome.COMMITTED,10)&&x.page()==0&&!x.more());
        ok(x.beginCreate(11)==null&&x.begin(Move.REFRESH,12)==null);
        q=begin(x,Move.FIRST,13);ok(q.serial==3&&finish(x,q,Outcome.OBSERVED,false,14));
        q=x.beginCreate(15);ok(q.serial==4&&x.finishCreate(1,7,2,4,CreateOutcome.REJECTED,16)&&x.page()==1);
        q=x.beginCreate(17);ok(q.serial==5&&!x.expire(116)&&x.expire(117));
        ok(!x.finishCreate(1,7,2,5,CreateOutcome.COMMITTED,118)&&x.phase()==Phase.LOST);
        ok(x.open(2,119)&&x.attach(2,8,2,120));
        q=begin(x,Move.FIRST,121);ok(finish(x,q,Outcome.OBSERVED,false,122));
        q=x.beginCreate(123);ok(x.finishCreate(2,8,2,q.serial,CreateOutcome.UNKNOWN,124)&&x.phase()==Phase.LOST);
        OwnerClientEpoch m=new OwnerClientEpoch(1,100);
        ok(m.open(1,0)&&m.attach(1,9,2,1)&&m.beginMemberOpen(2)==null);
        q=begin(m,Move.FIRST,3);ok(finish(m,q,Outcome.OBSERVED,true,4));
        q=begin(m,Move.NEXT,5);ok(finish(m,q,Outcome.OBSERVED,true,6)&&m.page()==2);
        q=m.beginMemberOpen(7);ok(q!=null&&q.members&&!q.create&&!q.leaving&&q.serial==3&&m.memberMode()&&m.page()==0);
        ok(m.begin(Move.FIRST,8)==null&&m.beginCreate(9)==null&&m.beginMemberPage(Move.NEXT,10)==null);
        ok(finish(m,q,Outcome.OBSERVED,true,11)&&m.page()==1&&m.more());
        q=m.beginMemberPage(Move.NEXT,12);ok(q!=null&&q.members&&q.serial==4);
        Request back=m.beginMemberBack(13);ok(back!=null&&back.leaving&&!back.create&&back.serial==5&&m.phase()==Phase.LEAVING_MEMBERS);
        ok(!finish(m,q,Outcome.OBSERVED,false,14)&&m.pendingSerial()==5);
        ok(m.beginMemberBack(15)==null&&m.begin(Move.REFRESH,16)==null);
        ok(!m.finishMemberBack(1,8,2,5,true,17)&&!m.finishMemberBack(1,9,2,4,true,18));
        ok(m.finishMemberBack(1,9,2,5,true,19)&&!m.memberMode()&&m.page()==2&&m.more());
        q=begin(m,Move.REFRESH,20);ok(q.serial==6&&finish(m,q,Outcome.OBSERVED,false,21)&&m.page()==2);
        q=m.beginMemberOpen(22);ok(q!=null&&finish(m,q,Outcome.OBSERVED,false,23)&&m.page()==1);
        back=m.beginMemberBack(24);ok(back!=null&&m.finishMemberBack(1,9,2,back.serial,true,25)&&m.page()==2);
        q=m.beginMemberOpen(26);ok(q!=null&&finish(m,q,Outcome.CHANGED,false,27)&&m.page()==0&&m.memberMode());
        ok(m.beginMemberPage(Move.REFRESH,28)==null);
        back=m.beginMemberBack(29);ok(back!=null&&!m.finishMemberBack(1,9,2,back.serial,false,30)&&m.phase()==Phase.LOST);
        ok(m.open(2,31)&&m.attach(2,10,2,32));
        q=begin(m,Move.FIRST,33);ok(finish(m,q,Outcome.OBSERVED,false,34));
        q=m.beginMemberOpen(35);back=m.beginMemberBack(36);
        ok(q!=null&&back!=null&&!m.expire(135)&&m.expire(136)&&m.phase()==Phase.LOST);
        ok(!m.finishMemberBack(2,10,2,back.serial,true,137));
        ok(m.open(3,138)&&m.attach(3,11,2,139));
        q=begin(m,Move.FIRST,140);ok(finish(m,q,Outcome.OBSERVED,false,141));
        q=m.beginMemberOpen(142);ok(q!=null&&m.beginMemberBack(242)==null&&m.phase()==Phase.LOST);
        ok(m.open(4,243)&&m.attach(4,12,2,244));q=begin(m,Move.FIRST,245);ok(finish(m,q,Outcome.OBSERVED,false,246));
        q=m.beginMemberOpen(247);ok(q!=null&&!finish(m,q,Outcome.REJECTED,false,248)&&m.phase()==Phase.LOST);
        ok(m.open(5,249)&&m.attach(5,13,2,250));q=begin(m,Move.FIRST,251);ok(finish(m,q,Outcome.OBSERVED,false,252));
        q=m.beginMemberOpen(253);back=m.beginMemberBack(254);ok(back!=null&&m.sendFailed(back)&&m.phase()==Phase.LOST);
        mutationEpoch();
        System.out.println("CP_OWNER_CLIENT_MEMBER_EPOCH_PASS sharedSerial=verified pendingBack=verified stale=verified deadline=verified groupPage=verified");
        System.out.println("CP_OWNER_CLIENT_CREATE_EPOCH_PASS sharedSerial=verified stale=verified deadline=verified noAutoReplay=verified");
        System.out.println("CP_OWNER_CLIENT_EPOCH_PASS assertions="+checks);
    }
}
