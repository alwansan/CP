package cp.realowner;

import android.app.Service;
import android.content.Intent;
import android.content.Context;
import android.app.Application;
import android.os.*;
import com.shabakaty.cinemana.htmlbridge.model.*;
import java.util.*;
import java.util.concurrent.*;

/** Private same-UID owner bridge: bounded item/group/member reads and explicit group creation only. */
public final class RealOwnerService extends Service {
    public static final int ATTACH=1, READ=2, DETACH=3, ATTACHED=4, PAGE=5, REJECTED=6, READ_GROUPS=7, GROUP_PAGE=8, CREATE_GROUP=9, CREATE_RESULT=10,
        OPEN_MEMBERS=11, READ_MEMBERS=12, MEMBER_PAGE=13, LEAVE_MEMBERS=14, MEMBERS_LEFT=15;
    private HandlerThread controlThread;
    private Handler control;
    private Messenger endpoint, client;
    private IBinder.DeathRecipient death;
    // Process-lifetime singleton: do not terminate or replace worker on service destruction.
    private static final ExecutorService READER=Executors.newSingleThreadExecutor(r->new Thread(r,"cp-owner-read"));
    private static OwnerProcessReads processReads;
    private OwnerProcessReads reads;
    private OwnerProcessReads.Lease lease;
    private int lastAdmittedCreate,lastAdmittedMember,lastMemberBack,pendingMember,pendingBack;
    private volatile boolean destroyed;
    private static synchronized OwnerProcessReads getReads(Context app){
        if(Build.VERSION.SDK_INT<28||!"com.cinemana.pro".equals(app.getPackageName())||
            !app.getPackageName().equals(Application.getProcessName())||
            !"com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()))
            throw new IllegalStateException("real owner process required");
        if(processReads==null)processReads=new OwnerProcessReads(new OwnerPageRead(new ExistingOwnerPageSource(app)),new OwnerGroupRead(new ExistingOwnerGroupSource(app)),new OwnerGroupCreate(new ExistingOwnerGroupCreateSource(app)),new OwnerGroupMutation(new ExistingOwnerGroupMutationSource(app)),READER);
        return processReads;
    }
    @Override public void onCreate(){
        super.onCreate();
        reads=getReads(getApplicationContext());
        controlThread=new HandlerThread("cp-owner-control",android.os.Process.THREAD_PRIORITY_BACKGROUND);
        controlThread.start();
        control=new Handler(controlThread.getLooper(),this::handle);
        endpoint=new Messenger(control);
    }
    @Override public IBinder onBind(Intent intent){return endpoint.getBinder();}
    private boolean same(Messenger a,Messenger b){return a!=null&&b!=null&&a.getBinder().equals(b.getBinder());}
    private void detach(){
        if(client!=null&&death!=null)client.getBinder().unlinkToDeath(death,0);
        if(lease!=null)reads.detach(lease);
        lease=null;client=null;death=null;lastAdmittedCreate=0;lastAdmittedMember=0;lastMemberBack=0;pendingMember=0;pendingBack=0;
    }
    private void send(Messenger to,int what,int serial,Bundle data){
        if(destroyed||to==null)return;
        Message m=Message.obtain(null,what,serial,0);m.setData(data);
        try{to.send(m);}catch(RemoteException e){if(same(to,client))detach();}
    }
    private Bundle meta(long g){Bundle b=new Bundle();b.putLong("generation",g);b.putInt("ownerPid",android.os.Process.myPid());return b;}
    private boolean handle(Message m){
        if(destroyed||m.sendingUid!=android.os.Process.myUid()||m.replyTo==null)return true;
        final Messenger to=m.replyTo;
        if(m.what==ATTACH){
            if(m.arg1!=0||m.arg2!=0||(m.peekData()!=null&&!m.peekData().isEmpty()))return true;
            detach();lease=reads.attach();final OwnerProcessReads.Lease attached=lease;long g=attached.generation;
            client=to;death=()->control.post(()->{if(lease==attached&&same(client,to))detach();});
            try{client.getBinder().linkToDeath(death,0);}catch(RemoteException e){detach();return true;}
            send(to,ATTACHED,0,meta(g));return true;
        }
        if(!same(client,to))return true;
        Bundle request=m.peekData();
        final OwnerProcessReads.Lease accepted=lease;
        if(accepted==null||!reads.isCurrent(accepted)||request==null)return true;
        try{Object generation=request.get("generation");if(!(generation instanceof Long)||((Long)generation).longValue()!=accepted.generation)return true;}
        catch(RuntimeException invalid){return true;}
        final long g=accepted.generation;
        if(m.what==DETACH){if(m.arg1==0&&m.arg2==0&&request.keySet().equals(Collections.singleton("generation")))detach();return true;}
        // Do not admit a new operation until the retired member worker has
        // actually returned; Back ACK is the client's safe refresh boundary.
        if(pendingBack!=0){
            if(m.arg1>0&&m.arg1!=lastMemberBack&&m.arg1!=lastAdmittedMember)send(to,REJECTED,m.arg1,meta(g));
            return true;
        }
        if(m.what==CREATE_GROUP){
            final int serial=m.arg1;
            if(serial<=0)return true;
            // A replay of an admitted serial must not emit a false rejection
            // while the original result is in flight. Ignore it, never re-run.
            if(serial==lastAdmittedCreate)return true;
            final String name;
            try{
                if(m.arg2!=0||!request.keySet().equals(new HashSet<>(Arrays.asList("generation","name")))||
                    !(request.get("name") instanceof String)||!OwnerGroupCreate.validName((String)request.get("name"))){
                    send(to,REJECTED,serial,meta(g));return true;
                }
                name=(String)request.get("name");
            }catch(RuntimeException invalid){send(to,REJECTED,serial,meta(g));return true;}
            OwnerProcessReads.Submission submission=reads.submitCreate(accepted,serial,name,result->control.post(()->{
                if(destroyed||!same(client,to)||lease!=accepted||!reads.isCurrent(accepted))return;
                if(result==null){Bundle out=meta(g);out.putString("status","UNKNOWN");send(to,CREATE_RESULT,serial,out);return;}
                if(!reads.canDeliverCreate(accepted,result))return;
                Bundle out=meta(g);out.putString("status",result.status.name());send(to,CREATE_RESULT,serial,out);
            }));
            if(submission==OwnerProcessReads.Submission.ACCEPTED)lastAdmittedCreate=serial;
            else send(to,REJECTED,serial,meta(g));
            return true;
        }
        if(m.arg1<=0)return true;
        final int serial=m.arg1;
        final boolean groups=m.what==READ_GROUPS,opening=m.what==OPEN_MEMBERS,
            members=opening||m.what==READ_MEMBERS,leaving=m.what==LEAVE_MEMBERS;
        if(m.what!=READ&&!groups&&!members&&!leaving)return true;
        if((members||leaving)&&(serial==lastAdmittedMember||serial==lastMemberBack))return true;
        final OwnerPageSession.Move move=m.arg2==1?OwnerPageSession.Move.FIRST:m.arg2==2?OwnerPageSession.Move.NEXT:m.arg2==3?OwnerPageSession.Move.REFRESH:null;
        final String handle;
        try{
            if(opening){
                if(m.arg2!=0||!request.keySet().equals(new HashSet<>(Arrays.asList("generation","selectionHandle")))||
                    !(request.get("selectionHandle") instanceof String)||!((String)request.get("selectionHandle")).matches("m:[0-9a-f]{64}")){
                    send(to,REJECTED,serial,meta(g));return true;
                }
                handle=(String)request.get("selectionHandle");
            }else{
                // No arbitrary group ID, display key, cursor or command input.
                if(!request.keySet().equals(Collections.singleton("generation"))||
                    (leaving?m.arg2!=0:move==null||(members&&move==OwnerPageSession.Move.FIRST))){
                    send(to,REJECTED,serial,meta(g));return true;
                }
                handle=null;
            }
        }catch(RuntimeException invalid){send(to,REJECTED,serial,meta(g));return true;}
        if(leaving){
            if(reads.leaveMembers(accepted,serial)){
                lastMemberBack=serial;
                if(pendingMember!=0)pendingBack=serial;
                else send(to,MEMBERS_LEFT,serial,meta(g));
            }else send(to,REJECTED,serial,meta(g));
            return true;
        }
        java.util.function.Consumer<OwnerPageSession.View> delivery=result->control.post(()->{
                    if(destroyed||!same(client,to)||lease!=accepted||!reads.isCurrent(accepted))return;
                    // A Back accepted while a member read was running retires
                    // its result (including a null/failed result). No late reply.
                    if(members&&pendingMember==serial){
                        pendingMember=0;
                        if(pendingBack!=0){
                            int back=pendingBack;pendingBack=0;
                            send(to,MEMBERS_LEFT,back,meta(g));return;
                        }
                    }
                    if(members&&serial<lastMemberBack)return;
                    if(result==null){send(to,REJECTED,serial,meta(g));return;}
                    if(!reads.canDeliver(accepted,result)||result.groups!=groups||result.members!=members)return;
                    Bundle out=meta(g);out.putString("status",result.status.name());out.putBoolean("more",result.hasMore);
                    if(groups){
                        int n=result.groupRows.size();
                        String[] titles=new String[n],keys=new String[n],handles=new String[n];
                        for(int i=0;i<n;i++){OwnerGroupRead.Row row=result.groupRows.get(i);titles[i]=row.title;keys[i]=row.displayKey;handles[i]=row.selectionHandle;}
                        out.putStringArray("titles",titles);out.putStringArray("displayKeys",keys);out.putStringArray("selectionHandles",handles);
                        send(to,GROUP_PAGE,serial,out);return;
                    }
                    int n=result.rows.size();int[] indices=new int[n];long[] progress=new long[n],total=new long[n];String[] states=new String[n],observations=new String[n],titles=new String[n],keys=new String[n];
                    for(int i=0;i<n;i++){OwnerPageRead.Row row=result.rows.get(i);indices[i]=row.index;progress[i]=row.progressBytes;total[i]=row.totalBytes;states[i]=row.transport.name();observations[i]=row.result.name();titles[i]=row.displayTitle;keys[i]=row.displayKey;}
                    out.putIntArray("indices",indices);out.putLongArray("progress",progress);out.putLongArray("total",total);out.putStringArray("states",states);out.putStringArray("observations",observations);out.putStringArray("titles",titles);out.putStringArray("displayKeys",keys);
                    send(to,members?MEMBER_PAGE:PAGE,serial,out);
            });
        OwnerProcessReads.Submission submission=opening?reads.submitMembers(accepted,serial,handle,delivery):
            members?reads.submitMemberPage(accepted,serial,move,delivery):
            groups?reads.submitGroups(accepted,serial,move,delivery):reads.submit(accepted,serial,move,delivery);
        if(submission==OwnerProcessReads.Submission.ACCEPTED){if(members){lastAdmittedMember=serial;pendingMember=serial;}}
        else send(to,REJECTED,serial,meta(g));
        return true;
    }
    @Override public void onDestroy(){
        destroyed=true;
        if(control!=null)control.post(()->{detach();controlThread.quitSafely();});
        // READER is intentionally process-owned; old work retains its slot until it returns.
        super.onDestroy();
    }
}
