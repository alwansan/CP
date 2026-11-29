package cp.realowner;
import android.app.Application;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
/** Diagnostic caller in the actual :nativeui process. Never used by normal UI. */
public final class UiIpcProbeProvider extends ContentProvider {
    private static final String PKG="com.cinemana.pro";
    private static void require(boolean ok,String msg){if(!ok)throw new IllegalStateException(msg);}
    @Override public boolean onCreate(){
        require(Build.VERSION.SDK_INT>=28&&PKG.equals(getContext().getPackageName())&&
            (PKG+":nativeui").equals(Application.getProcessName()),"wrong probe process");
        return true;
    }
    private static final class Reply {
        final int what,serial,uid;
        final Bundle data;
        Reply(Message m){what=m.what;serial=m.arg1;uid=m.sendingUid;data=new Bundle(m.getData());}
    }
    private static Reply take(BlockingQueue<Reply> q,int what,int serial)throws InterruptedException{
        Reply r=q.poll(12,TimeUnit.SECONDS);
        require(r!=null&&r.what==what&&r.serial==serial&&r.uid==android.os.Process.myUid(),"unexpected IPC reply");
        return r;
    }
    private static void send(Messenger remote,Messenger me,int what,int serial,int move,long generation)throws RemoteException{
        Message m=Message.obtain(null,what,serial,move);m.replyTo=me;
        if(generation>0){Bundle b=new Bundle();b.putLong("generation",generation);m.setData(b);}
        remote.send(m);
    }
    private static int checkPage(Reply r,long generation,int owner,int expectedRows){
        return checkPage(r,generation,owner,expectedRows,false);
    }
    private static int checkPage(Reply r,long generation,int owner,int expectedRows,boolean items){
        Bundle b=r.data;
        Set<String> fields=new HashSet<>(Arrays.asList("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys"));
        if(items)fields.add("itemHandles");
        require(b.keySet().equals(fields),"unexpected page fields");
        require(b.getLong("generation")==generation&&b.getInt("ownerPid")==owner&&"OBSERVED".equals(b.getString("status")),"not observed owner page");
        int[] ix=b.getIntArray("indices");long[] p=b.getLongArray("progress"),t=b.getLongArray("total");
        String[] s=b.getStringArray("states"),o=b.getStringArray("observations"),titles=b.getStringArray("titles"),keys=b.getStringArray("displayKeys");
        require(ix!=null&&p!=null&&t!=null&&s!=null&&o!=null&&ix.length<=24&&ix.length==p.length&&ix.length==t.length&&ix.length==s.length&&ix.length==o.length&&titles!=null&&ix.length==titles.length&&keys!=null&&ix.length==keys.length,"invalid page array lengths");
        // Fresh disposable emulator: this gate is the actual empty owner page,
        // populated Room and transport fixtures are independent tests.
        require((expectedRows<0?(ix.length==4||ix.length==5):ix.length==expectedRows)&&!b.getBoolean("more"),
            "unexpected owner page size");
        if(items){String[] h=b.getStringArray("itemHandles");require(h!=null&&h.length==ix.length,"item capability array");}
        return ix.length;
    }
    private static void checkEmptyGroups(Reply r,long generation,int owner){
        Bundle b=r.data;
        require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","titles","displayKeys","selectionHandles"))),"unexpected group fields");
        require(b.getLong("generation")==generation&&b.getInt("ownerPid")==owner&&"OBSERVED".equals(b.getString("status"))&&!b.getBoolean("more"),"group observation");
        String[] titles=b.getStringArray("titles"),keys=b.getStringArray("displayKeys");
        String[] handles=b.getStringArray("selectionHandles");
        require(titles!=null&&keys!=null&&handles!=null&&titles.length==0&&keys.length==0&&handles.length==0,"not empty groups");
    }
    @Override public Bundle call(String method,String arg,Bundle extras){
        require(android.os.Binder.getCallingUid()==android.os.Process.myUid()&&("probe".equals(method)||"probe-key".equals(method))&&arg==null&&extras==null,"unauthorized probe");
        require(Looper.myLooper()!=Looper.getMainLooper(),"probe on UI thread");
        Context app=getContext().getApplicationContext();
        require("cp.nativegate.NativeGateApplication".equals(app.getClass().getName()),"wrong UI Application");
        HandlerThread thread=new HandlerThread("cp-ui-ipc-probe",android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        final BlockingQueue<Reply> q=new ArrayBlockingQueue<>(8);
        Messenger me=new Messenger(new Handler(thread.getLooper(),m->{q.offer(new Reply(m));return true;}));
        CompletableFuture<IBinder> connected=new CompletableFuture<>();
        ServiceConnection conn=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName n,IBinder b){connected.complete(b);}
            @Override public void onServiceDisconnected(ComponentName n){connected.completeExceptionally(new IllegalStateException("service disconnected"));}
            @Override public void onNullBinding(ComponentName n){connected.completeExceptionally(new IllegalStateException("null binding"));}
        };
        boolean bound=false;
        try{
            bound=app.bindService(new Intent().setClassName(PKG,"cp.realowner.RealOwnerService"),conn,Context.BIND_AUTO_CREATE);
            require(bound,"bind false");
            Messenger remote=new Messenger(connected.get(12,TimeUnit.SECONDS));
            send(remote,me,1,0,0,0);
            Reply a=take(q,4,0);
            long g=a.data.getLong("generation");int owner=a.data.getInt("ownerPid");
            require(g>0&&owner>0&&owner!=android.os.Process.myPid(),"owner/UI PID separation");
            send(remote,me,2,1,1,g);
            Reply firstReply=take(q,5,1);
            if("probe-key".equals(method)){
                // Diagnostic same-UID, non-exported provider. Only ephemeral
                // seeded Room rows are accepted; raw DB IDs never cross IPC.
                int rows=checkPage(firstReply,g,owner,-1);
                String[] titles=firstReply.data.getStringArray("titles");
                String[] keys=firstReply.data.getStringArray("displayKeys");
                int shifted=rows==5?1:0;
                require(titles!=null&&keys!=null&&
                    "CP disposable UI 1".equals(titles[shifted]),"fixture title/order");
                if(rows==5)require("CP disposable UI 0".equals(titles[0]),"missing inserted earlier fixture");
                Set<String> seen=new HashSet<>();
                for(String key:keys)
                    require(key!=null&&key.matches("[0-9a-f]{64}")&&seen.add(key),"invalid/nonunique opaque key");
                send(remote,me,3,0,0,g);
                Bundle result=new Bundle();
                result.putInt("rows",rows);result.putInt("index",shifted);
                result.putString("key",keys[shifted]);
                result.putInt("ownerPid",owner);result.putInt("uiPid",android.os.Process.myPid());
                return result;
            }
            int first=checkPage(firstReply,g,owner,0);
            send(remote,me,2,2,3,g);int refresh=checkPage(take(q,5,2),g,owner,0);
            send(remote,me,2,3,2,g);Reply rejected=take(q,6,3);
            require(rejected.data.getLong("generation")==g&&rejected.data.getInt("ownerPid")==owner,"unexpected NEXT rejection");
            send(remote,me,7,4,2,g);take(q,6,4); // no group cursor yet
            send(remote,me,7,5,1,g);checkEmptyGroups(take(q,8,5),g,owner);
            send(remote,me,7,6,3,g);checkEmptyGroups(take(q,8,6),g,owner);
            send(remote,me,7,7,2,g);take(q,6,7); // no next page
            Message injected=Message.obtain(null,7,8,1);injected.replyTo=me;
            Bundle extra=new Bundle();extra.putLong("generation",g);extra.putInt("cursor",1);injected.setData(extra);
            remote.send(injected);take(q,6,8); // raw cursor is not a supported request field
            send(remote,me,7,6,1,g);take(q,6,6); // serial replay
            send(remote,me,3,0,0,g);
            send(remote,me,1,0,0,0);
            Reply a2=take(q,4,0);long g2=a2.data.getLong("generation");
            require(g2>g&&a2.data.getInt("ownerPid")==owner,"session generation did not advance");
            send(remote,me,7,1,1,g); // stale generation must not reply
            send(remote,me,2,1,1,g2);checkPage(take(q,5,1),g2,owner,0);
            send(remote,me,7,2,3,g2);take(q,6,2); // group cursor did not survive detach
            send(remote,me,7,3,1,g2);checkEmptyGroups(take(q,8,3),g2,owner);
            // Existing attachment has no item commands or item capability fields.
            send(remote,me,24,4,3,g2);take(q,6,4);
            send(remote,me,3,0,0,g2);
            send(remote,me,22,0,0,0);
            Reply a3=take(q,34,0);long g3=a3.data.getLong("generation");
            require(g3>g2&&a3.data.getInt("ownerPid")==owner&&a3.data.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid"))),"item opt-in generation");
            send(remote,me,2,1,1,g3);checkPage(take(q,5,1),g3,owner,0,true);
            send(remote,me,24,2,3,g3);take(q,6,2);
            Message raw=Message.obtain(null,23,3,0);raw.replyTo=me;
            Bundle rawData=new Bundle();rawData.putLong("generation",g3);rawData.putString("itemHandle","123");raw.setData(rawData);
            remote.send(raw);take(q,6,3);
            Message fabricated=Message.obtain(null,23,4,0);fabricated.replyTo=me;
            Bundle fakeData=new Bundle();fakeData.putLong("generation",g3);fakeData.putString("itemHandle","u:00000000-0000-0000-0000-000000000001");fabricated.setData(fakeData);
            remote.send(fabricated);take(q,6,4);
            send(remote,me,3,0,0,g3);
            Bundle b=new Bundle();b.putInt("ownerPid",owner);b.putInt("uiPid",android.os.Process.myPid());
            b.putInt("first",first);b.putInt("refresh",refresh);b.putBoolean("nextBlocked",true);b.putBoolean("freshGeneration",true);b.putBoolean("groupsVerified",true);b.putBoolean("itemProtocolVerified",true);return b;
        }catch(Exception e){throw new IllegalStateException("real owner IPC probe",e);}
        finally{if(bound)app.unbindService(conn);thread.quitSafely();}
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){throw new UnsupportedOperationException();}
    @Override public String getType(Uri u){throw new UnsupportedOperationException();}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
