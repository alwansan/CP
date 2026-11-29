package cp.nativegate.test;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.Rect;
import android.util.Log;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

public final class GateInstrumentation extends Instrumentation {
    private void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private boolean renderer;
    private boolean ownerUi;
    private boolean populatedUi;
    private boolean pressureUi;
    private boolean remuxUi;
    private static final String TAG="CPNativeGate";
    private static final String PKG="com.cinemana.pro";
    private int recoveries=0;
    private String stage="start";
    private String str(CharSequence x){return x==null?"":x.toString();}
    private String shell(String command) throws IOException {
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command));
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>1024*1024)throw new IOException("diagnostic output too large");out.write(buf,0,n);}
            return out.toString("UTF-8");
        }
    }
    static boolean launcherFocus(String focus) {
        return Pattern.compile("mCurrentFocus=Window\\{[^\\n}]*Application Not Responding: com\\.google\\.android\\.apps\\.nexuslauncher\\}").matcher(focus).find()
            && Pattern.compile("mFocusedApp=ActivityRecord\\{[^\\n}]* com\\.cinemana\\.pro/").matcher(focus).find();
    }
    private void guardSelfTest(){
        String focus="mCurrentFocus=Window{abc u0 Application Not Responding: com.google.android.apps.nexuslauncher}\nmFocusedApp=ActivityRecord{abc u0 com.cinemana.pro/.Example t8}";
        require(launcherFocus(focus),"launcher guard positive");
        require(!launcherFocus(focus.replace("com.google.android.apps.nexuslauncher",PKG)),"app ANR must not be dismissed");
        require(!launcherFocus(focus.replace("com.cinemana.pro/", "other.app/")),"unrelated foreground");
        require(!launcherFocus(""),"empty focus");
        Log.i(TAG,"CP_NATIVE_GATE_LAUNCHER_GUARD_PASS assertions=4");
    }
    private void setStage(String value){stage=value;Log.i(TAG,"CP_NATIVE_GATE_STAGE "+stage);}
    private boolean recoverLauncher(AccessibilityNodeInfo root){
        if(recoveries>=2)return false;
        List<AccessibilityNodeInfo> titles=root.findAccessibilityNodeInfosByViewId("android:id/alertTitle");
        List<AccessibilityNodeInfo> buttons=root.findAccessibilityNodeInfosByViewId("android:id/aerr_close");
        try{
            if(titles.size()!=1||buttons.size()!=1)return false;
            AccessibilityNodeInfo title=titles.get(0),button=buttons.get(0);
            if(!"android".equals(str(title.getPackageName()))||
               !"Pixel Launcher isn't responding".equals(str(title.getText()))||
               !"android".equals(str(button.getPackageName()))||
               !"android.widget.Button".equals(str(button.getClassName()))||
               !"Close app".equals(str(button.getText()))||
               !button.isEnabled()||!button.isClickable()||!button.isVisibleToUser())return false;
            Rect bounds=new Rect();button.getBoundsInScreen(bounds);
            if(bounds.isEmpty()||bounds.left<0||bounds.top<0)return false;
            String focus;
            try{focus=shell("dumpsys window displays");}
            catch(IOException e){Log.w(TAG,"ANR focus evidence unavailable",e);return false;}
            if(!launcherFocus(focus))return false;
            Log.i(TAG,"CP_NATIVE_GATE_LAUNCHER_ANR_EVIDENCE "+stage+" "+bounds);
            for(String line:focus.split("\n"))if(line.contains("mCurrentFocus=")||line.contains("mFocusedApp="))Log.i(TAG,line.trim());
            if(!button.performAction(AccessibilityNodeInfo.ACTION_CLICK))return false;
            recoveries++;
            Log.i(TAG,"CP_NATIVE_GATE_LAUNCHER_ANR_RECOVERED "+recoveries);
            SystemClock.sleep(1000);
            return true;
        } finally{
            for(AccessibilityNodeInfo n:titles)n.recycle();
            for(AccessibilityNodeInfo n:buttons)n.recycle();
        }
    }
    private void describe(AccessibilityNodeInfo node,int depth,int[] budget){
        if(node==null||depth>16||budget[0]--<=0)return;
        String text=str(node.getText()),desc=str(node.getContentDescription());
        if(!text.isEmpty()||!desc.isEmpty()){
            Rect db=new Rect();node.getBoundsInScreen(db);
            Log.i(TAG,"window visible="+node.isVisibleToUser()+" bounds="+db+" clickable="+node.isClickable()+" "+str(node.getPackageName())+" "+str(node.getViewIdResourceName())+" text="+text.substring(0,Math.min(160,text.length()))+" desc="+desc.substring(0,Math.min(160,desc.length())));
        }
        for(int x=0;x<node.getChildCount()&&budget[0]>0;x++){
            AccessibilityNodeInfo child=node.getChild(x);
            if(child!=null){try{describe(child,depth+1,budget);}finally{child.recycle();}}
        }
    }
    private void diagnose(){
        Log.e(TAG,"CP_NATIVE_GATE_FAILURE_STAGE "+stage+" recoveries="+recoveries);
        try{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null){try{Log.i(TAG,"active root "+str(root.getPackageName()));describe(root,0,new int[]{160});}finally{root.recycle();}}
            for(String line:shell("dumpsys window displays").split("\n"))
                if(line.contains("mCurrentFocus=")||line.contains("mFocusedApp="))Log.i(TAG,line.trim());
        }catch(Exception e){Log.w(TAG,"diagnostics unavailable",e);}
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);renderer="true".equals(args.getString("renderer"));ownerUi="true".equals(args.getString("owner_ui"));populatedUi="true".equals(args.getString("populated_ui"));pressureUi="true".equals(args.getString("pressure_ui"));remuxUi="true".equals(args.getString("remux_ui"));start();}
    // Compose virtual accessibility nodes can be enumerated through getChild()
    // even when the provider's text-search implementation returns no result.
    // Retain the exact package/text, visible flag and positive screen bounds.
    private boolean matches(AccessibilityNodeInfo n,String text){
        Rect bounds=new Rect();n.getBoundsInScreen(bounds);
        return PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&!bounds.isEmpty()
            &&(text.equals(str(n.getText()))||text.equals(str(n.getContentDescription())));
    }
    private AccessibilityNodeInfo walk(AccessibilityNodeInfo node,String text,int depth,int[] budget){
        if(node==null||depth>32||budget[0]--<=0)return null;
        if(matches(node,text))return AccessibilityNodeInfo.obtain(node);
        for(int x=0;x<node.getChildCount()&&budget[0]>0;x++){
            AccessibilityNodeInfo child=node.getChild(x);
            if(child!=null){
                try{
                    AccessibilityNodeInfo hit=walk(child,text,depth+1,budget);
                    if(hit!=null)return hit;
                }finally{child.recycle();}
            }
        }
        return null;
    }
    private void observed(AccessibilityNodeInfo n,String text,String method){
        Rect b=new Rect();n.getBoundsInScreen(b);
        Log.i(TAG,"CP_NATIVE_GATE_NODE "+method+" text="+text+" visible="+n.isVisibleToUser()+" bounds="+b);
    }
    private AccessibilityNodeInfo find(String text,long timeout) {
        long end=SystemClock.elapsedRealtime()+timeout;
        do {
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null) {
                try {
                    if(recoverLauncher(root))continue;
                    // Traversal is authoritative for Compose virtual nodes.
                    AccessibilityNodeInfo hit=walk(root,text,0,new int[]{1024});
                    if(hit!=null){
                        observed(hit,text,"tree");
                        return hit;
                    }
                    List<AccessibilityNodeInfo> results=root.findAccessibilityNodeInfosByText(text);
                    try {
                        for(AccessibilityNodeInfo n:results){
                            if(matches(n,text)){
                                observed(n,text,"search");
                                return AccessibilityNodeInfo.obtain(n);
                            }
                        }
                    }finally{for(AccessibilityNodeInfo n:results)n.recycle();}
                } finally {root.recycle();}
            }
            SystemClock.sleep(250);
        } while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("missing drawn text "+text);
    }
    private void requireLightTextOnDarkBackground(String text) {
        AccessibilityNodeInfo node=find(text,15000);
        Rect bounds=new Rect();
        try{node.getBoundsInScreen(bounds);}finally{node.recycle();}
        for(int attempt=0;attempt<10;attempt++){
            android.graphics.Bitmap screenshot=getUiAutomation().takeScreenshot();
            require(screenshot!=null,"missing screenshot for "+text);
            try{
                Rect visible=new Rect(bounds);
                require(visible.intersect(0,0,screenshot.getWidth(),screenshot.getHeight()),"offscreen text: "+text);
                int[] pixels=new int[visible.width()*visible.height()];
                screenshot.getPixels(pixels,0,visible.width(),visible.left,visible.top,visible.width(),visible.height());
                int pale=0,dark=0;
                for(int pixel:pixels){
                    int red=(pixel>>16)&255,green=(pixel>>8)&255,blue=pixel&255;
                    if(red>=160&&green>=160&&blue>=160)pale++;
                    if(red<=32&&green<=32&&blue<=32)dark++;
                }
                if(pale>=24&&dark>pixels.length/2)return;
            }finally{screenshot.recycle();}
            SystemClock.sleep(150);
        }
        throw new AssertionError("unreadable text on dark background: "+text);
    }
    private void requireFocused(String component) throws IOException {
        String suffix=Pattern.quote(PKG+"/"+component);
        Pattern window=Pattern.compile("mCurrentFocus=Window\\{[^\\n}]* "+suffix+"\\}");
        Pattern activity=Pattern.compile("mFocusedApp=ActivityRecord\\{[^\\n}]* "+suffix+"(?: |\\})");
        long deadline=SystemClock.elapsedRealtime()+10000;
        do{
            String focus=shell("dumpsys window displays");
            if(window.matcher(focus).find()&&activity.matcher(focus).find()){
                Log.i(TAG,"CP_NATIVE_GATE_FOCUSED "+component);
                return;
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("window and activity did not focus: "+component);
    }
    private void clickText(String text){
        AccessibilityNodeInfo n=find(text,30000);
        for(int depth=0;depth<5&&n!=null;depth++){
            Rect bounds=new Rect();n.getBoundsInScreen(bounds);
            if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()&&!bounds.isEmpty()){
                boolean clicked=n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Log.i(TAG,"CP_NATIVE_GATE_CLICK "+text+" depth="+depth+" bounds="+bounds+" accepted="+clicked);
                if(clicked){n.recycle();return;}
            }
            AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
        }
        if(n!=null)n.recycle();
        throw new AssertionError("click failed "+text);
    }

    /** Test-APK-only fixture: committed briefly for cross-process verification.
     * No original schema changes, scheduling, files, media or network requests.
     * An empty disposable emulator is mandatory; cleanup is exact-key scoped. */
    private final class UiFixture {
        final Class<?> rt=type("vt3"), qt=type("yt3"), at=type("kw0"), tt=type("lz0");
        final Object ad,ar,td,tr,adapter;
        final Class<?> item=Class.forName("com.shabakaty.cinemana.data.db.downloads.CinemanaDownloadItem");
        final Class<?> row=type("pw0"),status=type("xc4");
        final java.lang.reflect.Constructor<?> insert;
        boolean armed;
        String mutationPath; // non-null only in the isolated mutation-core fixture
        boolean earlierAdded;
        int largeRows;
        volatile boolean writerUnstopped;
        private Class<?> type(String n)throws ClassNotFoundException{return Class.forName("com.shabakaty.downloader."+n);}
        UiFixture(Context ctx)throws Exception{
            require(Build.VERSION.SDK_INT==35 && ("ranchu".equals(Build.HARDWARE)||"goldfish".equals(Build.HARDWARE)
                ||"sdk_gphone64_x86_64".equals(Build.PRODUCT)) && "1".equals(shell("getprop ro.kernel.qemu").trim()),"disposable emulator required");
            require("1".equals(shell("settings get global airplane_mode_on").trim()),"offline emulator required");
            Context app=ctx.getApplicationContext();
            require(PKG.equals(Application.getProcessName())&&Looper.myLooper()!=Looper.getMainLooper(),"fixture owner worker");
            ad=Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263").getMethod("appDao",Context.class).invoke(null,app);
            ar=at.getField("a").get(ad);
            java.lang.reflect.Method exp=Class.forName("com.shabakaty.cinemana.ca1.Restart108").getMethod("exp",String.class,Object[].class);
            td=exp.invoke(null,"getDownloadsDao",new Object[]{app,app});
            require(td==exp.invoke(null,"getDownloadsDao",new Object[]{app,app}),"transfer cache");
            tr=tt.getField("a").get(td);adapter=tt.getField("b").get(td);
            require(rt.isInstance(ar)&&rt.isInstance(tr)&&ar!=tr,"Room owners");
            insert=type("kw0$c").getConstructor(at,item);
            require(count(ar,"CinemanaDownloadItem")==0&&count(tr,"Downloads")==0,"refuse preexisting rows");
        }
        String id(int n){return String.format(Locale.ROOT,"cp-owner-ui-fixture-%03d",n);}
        int task(int n){return 720000+n;}
        long count(Object db,String table)throws Exception{
            require("Downloads".equals(table)||"CinemanaDownloadItem".equals(table),"count table");
            Object q=qt.getMethod("a",String.class,int.class).invoke(null,"SELECT COUNT(*) FROM "+table,0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)type("lh0").getMethod("b",rt,type("bi4"),boolean.class,CancellationSignal.class).invoke(null,db,q,false,null);
                require(c.moveToFirst(),"count cursor");return c.getLong(0);
            }finally{try{if(c!=null)c.close();}finally{qt.getMethod("c").invoke(q);}}
        }
        void transaction(Object db,java.util.concurrent.Callable<Void> body)throws Exception{
            rt.getMethod("i").invoke(db);
            try{body.call();rt.getMethod("n").invoke(db);}finally{rt.getMethod("j").invoke(db);}
        }
        void transfer(int n,String external,long progress,long total,String state)throws Exception{
            Object e=row.getConstructor().newInstance();
            row.getField("r").setInt(e,task(n));row.getField("s").set(e,external);
            row.getField("t").setLong(e,progress);row.getField("y").setLong(e,total);
            for(String f:new String[]{"u","v","w","x","B"})row.getField(f).set(e,"");
            if(mutationPath!=null&&n==2&&id(2).equals(external))row.getField("x").set(e,mutationPath);
            Object match=null;
            for(Object x:status.getEnumConstants())if(((Enum<?>)x).name().equals(state))match=x;
            require(match!=null,"transfer status");row.getField("z").set(e,match);
            type("x31").getMethod("f",Object.class).invoke(adapter,e);
        }
        void seed()throws Exception{
            require(count(ar,"CinemanaDownloadItem")==0&&count(tr,"Downloads")==0,"fixture initial emptiness");
            armed=true;
            transaction(tr,()->{
                require(count(tr,"Downloads")==0,"transfer table changed");
                transfer(1,id(1),250,1000,"PROGRESS");
                transfer(2,id(2),1000,1000,"COMPLETED");
                transfer(3,id(3),400,1000,"PROGRESS");
                transfer(3,id(5),900,1000,"PROGRESS");
                return null;
            });
            transaction(ar,()->{
                require(count(ar,"CinemanaDownloadItem")==0,"app table changed");
                for(int n=1;n<=4;n++){
                    Object e=item.getConstructor().newInstance();
                    item.getField("id").set(e,id(n));item.getField("title").set(e,"CP disposable UI "+n);
                    item.getField("downloadTaskId").setInt(e,task(n));item.getField("collectionID").setInt(e,mutationPath==null?0:n<=2?MUTATION_A:n==3?MUTATION_B:0);
                    item.getField("path").set(e,mutationPath!=null&&n==2?mutationPath:"");item.getField("qualityName").set(e,"fixture");
                    ((java.util.concurrent.Callable<?>)insert.newInstance(ad,e)).call();
                }
                return null;
            });
            require(count(ar,"CinemanaDownloadItem")==4&&count(tr,"Downloads")==4,"committed fixture counts");
        }
        void addEarlier()throws Exception{
            require(armed&&!earlierAdded&&largeRows==0&&count(ar,"CinemanaDownloadItem")==4,
                "expected four committed disposable rows");
            transaction(ar,()->{
                Object e=item.getConstructor().newInstance();
                item.getField("id").set(e,id(0));
                item.getField("title").set(e,"CP disposable UI 0");
                item.getField("downloadTaskId").setInt(e,0);
                item.getField("collectionID").setInt(e,0);
                item.getField("path").set(e,"");
                item.getField("qualityName").set(e,"fixture");
                ((java.util.concurrent.Callable<?>)insert.newInstance(ad,e)).call();
                return null;
            });
            earlierAdded=true;
            require(count(ar,"CinemanaDownloadItem")==5,"earlier row was not committed");
        }
        void seedLarge()throws Exception{seedLarge(100);}
        void seedLarge(long initialProgress)throws Exception{
            require(count(ar,"CinemanaDownloadItem")==0&&count(tr,"Downloads")==0,"large initial emptiness");
            largeRows=452;armed=true;
            transaction(tr,()->{
                require(count(tr,"Downloads")==0,"large transfer changed");
                for(int n=1;n<=largeRows;n++)transfer(n,id(n),initialProgress,100000,"PROGRESS");
                return null;
            });
            transaction(ar,()->{
                require(count(ar,"CinemanaDownloadItem")==0,"large app changed");
                for(int n=1;n<=largeRows;n++){
                    Object e=item.getConstructor().newInstance();
                    item.getField("id").set(e,id(n));item.getField("title").set(e,"CP isolated load "+n);
                    item.getField("downloadTaskId").setInt(e,task(n));item.getField("collectionID").setInt(e,0);
                    item.getField("path").set(e,"");item.getField("qualityName").set(e,"fixture");
                    ((java.util.concurrent.Callable<?>)insert.newInstance(ad,e)).call();
                }
                return null;
            });
            require(count(ar,"CinemanaDownloadItem")==452&&count(tr,"Downloads")==452,"large committed counts");
        }
        void writeBatch(int batch)throws Exception{
            transaction(tr,()->{
                for(int j=0;j<64;j++){
                    int n=(batch*64+j)%largeRows+1;
                    transfer(n,id(n),100L+batch*100L+j,100000,"PROGRESS");
                }
                return null;
            });
        }
        // Keep the first visible episode at exactly 75% after the first batch;
        // independently update other rows without overwriting that sentinel.
        void writePresentationBatch(int batch)throws Exception{
            transaction(tr,()->{
                if(batch==1)transfer(1,id(1),75000,100000,"PROGRESS");
                for(int j=0;j<64;j++){
                    int n=(batch*64+j)%451+2;
                    transfer(n,id(n),100L+batch*100L+j,100000,"PROGRESS");
                }
                return null;
            });
        }
        void advance()throws Exception{
            transaction(tr,()->{transfer(1,id(1),750,1000,"PROGRESS");return null;});
            require(count(tr,"Downloads")==4,"refresh transfer count");
        }
        void delete(Object db,String sql,Object... args)throws Exception{
            Object helper=rt.getField("d").get(db);
            Object writable=type("zh4").getMethod("getWritableDatabase").invoke(helper);
            type("yh4").getMethod("k0",String.class,Object[].class).invoke(writable,sql,args);
        }
        void cleanup()throws Exception{
            if(!armed)return;
            require(!writerUnstopped,"writer still active; refuse concurrent cleanup on disposable emulator");
            // Remove app bindings first; never clear unrelated rows or use engine delete side effects.
            try{
                transaction(ar,()->{
                    for(int n=1;n<=(largeRows>0?largeRows:4);n++)delete(ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ?",id(n),task(n));
                    if(earlierAdded)delete(ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ?",id(0),0);
                    return null;
                });
            }finally{
                transaction(tr,()->{
                    for(int n=1;n<=(largeRows>0?largeRows:3);n++)delete(tr,"DELETE FROM Downloads WHERE task_id = ? AND external_id = ?",task(n),id(n));
                    if(largeRows==0)delete(tr,"DELETE FROM Downloads WHERE task_id = ? AND external_id = ?",task(3),id(5));
                    return null;
                });
            }
            require(count(ar,"CinemanaDownloadItem")==0&&count(tr,"Downloads")==0,"cleanup not empty");
            armed=false;
        }
    }


    // Accessibility observation latency includes 250ms polling and test dispatch;
    // not physical touch-to-photon or a frame-rate measurement.
    private String samples(long[] values){
        long[] sorted=values.clone();Arrays.sort(sorted);
        return "medianMs="+sorted[sorted.length/2]+" maxMs="+sorted[sorted.length-1]+" samples="+sorted.length;
    }
    private String pairedActions(int firstSerial,int firstCount,java.util.concurrent.atomic.AtomicInteger batches)throws Exception{
        long[] local=new long[8],reply=new long[8];int start=batches==null?0:batches.get();
        for(int i=0;i<8;i++){
            int before=batches==null?0:batches.get();
            find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
            long dispatch=SystemClock.elapsedRealtime();
            clickText(i%2==0?"التالي":"الأولى");
            long localStart=SystemClock.elapsedRealtime();
            clickText("CP_COMPOSE_INCREMENT");
            find("CP_COMPOSE_COUNT_"+(firstCount+i+1),15000).recycle();
            local[i]=SystemClock.elapsedRealtime()-localStart;
            find("Reply: "+(firstSerial+i+1),15000).recycle();
            find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
            find("صفحة "+(i%2==0?2:1)+" · 24 عنصر",15000).recycle();
            reply[i]=SystemClock.elapsedRealtime()-dispatch;
            if(batches!=null)require(batches.get()>=before,"writer count regressed");
        }
        int during=batches==null?0:batches.get()-start;
        if(batches!=null)require(during>=4,"insufficient writes during active measurement");
        return "local_"+samples(local)+" reply_"+samples(reply)+" overlappingBatches="+during;
    }
    private String pressure(UiFixture fixture)throws Exception{
        return pressure(fixture,14,8);
    }
    private String pressure(UiFixture fixture,int firstSerial,int firstCount)throws Exception{
        java.util.concurrent.atomic.AtomicBoolean stop=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicInteger batches=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
        Thread writer=new Thread(()->{
            try{
                long deadline=SystemClock.elapsedRealtime()+90000;
                for(int b=1;b<=256&&!stop.get()&&SystemClock.elapsedRealtime()<deadline;b++){
                    fixture.writeBatch(b);batches.incrementAndGet();ready.countDown();
                    SystemClock.sleep(100);
                }
            }catch(Throwable t){error.set(t);}finally{ready.countDown();}
        },"cp-disposable-transfer-pressure");
        writer.start();
        String metrics;
        try{
            require(ready.await(15,java.util.concurrent.TimeUnit.SECONDS)&&batches.get()>0&&error.get()==null,"writer startup");
            require(writer.isAlive(),"writer ended before pressure");
            metrics=pairedActions(firstSerial,firstCount,batches);
            require(writer.isAlive()&&error.get()==null,"writer ended during pressure");
        }finally{
            stop.set(true);writer.join(15000);
            fixture.writerUnstopped=writer.isAlive();
            require(!fixture.writerUnstopped,"writer did not stop");
        }
        require(error.get()==null&&batches.get()>0,"writer failed");
        require(fixture.count(fixture.ar,"CinemanaDownloadItem")==452&&fixture.count(fixture.tr,"Downloads")==452,"pressure row count");
        return metrics+" commits="+batches.get()+" updates="+(64*batches.get());
    }

    private static final String MUX_DIR="/data/local/tmp/cp-remux-probe";
    // Shell-command output can retain its pipe indefinitely (or a dumpsys
    // binder can stall). Poll the descriptor with an absolute deadline.
    // Closing our read end is bounded even if the remote command is wedged.
    private String remuxShell(String command)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+20000;
        Log.i(TAG,"CP_REMUX_SHELL_BEGIN "+command);
        try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            android.system.StructPollfd poll=new android.system.StructPollfd();
            poll.fd=fd.getFileDescriptor();
            poll.events=(short)(android.system.OsConstants.POLLIN|android.system.OsConstants.POLLHUP);
            byte[] bytes=new byte[4096];
            while(true){
                long left=deadline-SystemClock.elapsedRealtime();
                if(left<=0)throw new IOException("remux shell deadline: "+command);
                poll.revents=0;
                if(android.system.Os.poll(new android.system.StructPollfd[]{poll},(int)left)==0)
                    throw new IOException("remux shell timeout: "+command);
                if((poll.revents&(android.system.OsConstants.POLLERR|android.system.OsConstants.POLLNVAL))!=0)
                    throw new IOException("remux shell pipe error: "+command);
                if((poll.revents&poll.events)==0)continue;
                int n=android.system.Os.read(poll.fd,bytes,0,bytes.length);
                if(n==0)break;
                if(n<0||out.size()+n>1024*1024)throw new IOException("remux shell output invalid");
                out.write(bytes,0,n);
            }
            Log.i(TAG,"CP_REMUX_SHELL_END bytes="+out.size()+" "+command);
            return out.toString("UTF-8");
        }
    }
    private String shellScalar(String command)throws Exception{return remuxShell(command).trim();}
    // UiAutomation executes an argv-like string, not shell syntax. All
    // compound operations live in a fixed test-only script pushed by adb.
    private String muxControl(String action,int n)throws Exception{
        require(n>=1&&n<=6,"invalid diagnostic mux slot");
        require(Arrays.asList("start","pid","size","alive","done","exit","cleanup").contains(action),"invalid mux action");
        return shellScalar("sh "+MUX_DIR+"/control.sh "+action+" "+n);
    }
    private long muxSize(int n)throws Exception{
        String value=muxControl("size",n);
        require(value.matches("[0-9]+"),"invalid mux size "+n);
        return Long.parseLong(value);
    }
    private void activeMuxes(int[] pids)throws Exception{activeMuxes(pids,0);}
    private void activeMuxes(int[] pids,int offset)throws Exception{
        for(int n=1;n<=3;n++){
            String p=muxControl("pid",n+offset);
            require(p.matches("[1-9][0-9]*"),"missing mux pid "+n);
            int id=Integer.parseInt(p);
            if(pids[n-1]!=0)require(pids[n-1]==id,"mux PID changed");
            pids[n-1]=id;
            require(muxControl("alive",n+offset).equals("alive"),"mux ended or identity mismatch "+(n+offset));
        }
        require(pids[0]!=pids[1]&&pids[0]!=pids[2]&&pids[1]!=pids[2],"duplicate mux PID");
    }
    // Only accept the exact verified renderer PID and process name. A package
    // selector can instead select the original main process (or several apps).
    static String frameSummary(String dump,int pid){
        String expected="** Graphics info for pid "+pid+" ["+PKG+":nativeui] **";
        boolean nativeUi=false;int headers=0,frames=-1,janky=-1;String jank="";
        for(String raw:dump.split("\\n")){
            String line=raw.trim();
            if(line.startsWith("** Graphics info for pid ")){
                nativeUi=line.equals(expected);
                if(nativeUi)headers++;
            }
            if(!nativeUi)continue;
            if(line.startsWith("Total frames rendered:")){
                String value=line.substring("Total frames rendered:".length()).trim();
                if(frames!=-1||!value.matches("[0-9]+"))return null;
                frames=Integer.parseInt(value);
            }
            if(line.startsWith("Janky frames:")){
                java.util.regex.Matcher m=Pattern.compile("Janky frames:\\s*([0-9]+)(?:\\s+\\([^)]*\\))?").matcher(line);
                if(janky!=-1||!m.matches())return null;
                janky=Integer.parseInt(m.group(1));jank=line;
            }
        }
        return headers==1&&frames>0&&janky>=0&&janky<=frames?"frames="+frames+" "+jank:null;
    }
    private void frameParserSelfTest(){
        String header="** Graphics info for pid 123 ["+PKG+":nativeui] **\n";
        String stats="Total frames rendered: 32\nJanky frames: 4 (12.50%)\n";
        String legacy="** Graphics info for pid 456 ["+PKG+"] **\n";
        require(frameSummary(legacy+stats+header+stats,123)!=null,"frame parser correct process");
        require(frameSummary(legacy+stats,123)==null,"frame parser legacy rejection");
        require(frameSummary(header+legacy+stats,123)==null,"frame parser cross-process rejection");
        require(frameSummary(header+stats,124)==null,"frame parser PID rejection");
        require(frameSummary(header+stats.replace("32","0"),123)==null,"frame parser zero rejection");
        require(frameSummary(header+stats.replace("4 (","99 ("),123)==null,"frame parser count rejection");
        require(frameSummary(header+stats+header+stats,123)==null,"frame parser duplicate rejection");
        Log.i(TAG,"CP_REMUX_FRAME_PARSER_PASS assertions=7");
    }
    private void requireRendererPid(int pid)throws Exception{
        require(pid>0&&shellScalar("pidof "+PKG+":nativeui").equals(Integer.toString(pid)),"renderer PID changed");
    }
    private void reportFrames(String phase,int pid)throws Exception{
        requireRendererPid(pid);
        // Request the summary, not the per-frame CSV (framestats).
        String dump=remuxShell("dumpsys -t 8 gfxinfo "+pid);
        // Log bounded diagnostic summaries BEFORE asserting, including on failure.
        for(String raw:dump.split("\\n")){
            String line=raw.trim();
            if(line.startsWith("** Graphics info for pid ")||line.startsWith("Total frames rendered:")||
               line.startsWith("Janky frames:")||line.contains("percentile")||line.startsWith("No process found"))
                Log.i(TAG,"CP_REMUX_FRAME_DIAG "+phase+" "+line);
        }
        String summary=frameSummary(dump,pid);
        require(summary!=null,"missing or invalid nativeui frame metrics "+phase+" pid="+pid);
        requireRendererPid(pid);
        Log.i(TAG,"CP_REMUX_FRAME_SUMMARY "+phase+" pid="+pid+" "+summary);
    }
    private String remuxPressure(Context ctx,int uiPid)throws Exception{
        require("1".equals(shellScalar("getprop ro.kernel.qemu"))&&"35".equals(shellScalar("getprop ro.build.version.sdk"))&&
            "x86_64".equals(shellScalar("getprop ro.product.cpu.abi")),"remux disposable emulator only");
        int[] pids=new int[3];long[] startSizes=new long[3];
        // Open a fresh diagnostic renderer with real owner data, auto refresh disabled.
        Intent r=new Intent().setClassName(PKG,"com.alwansan.cinemana.composelab.NativeUiProbeActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cp_real_owner",true);
        UiFixture fx=new UiFixture(ctx);
        Throwable primary=null;
        try{
            setStage("remux-seed");
            fx.seedLarge();ctx.startActivity(r);
            find("CP_REAL_OWNER_UI_OBSERVED",45000).recycle();
            find("صفحة 1 · 24 عنصر",15000).recycle();
            find("Reply: 1",15000).recycle();
            find("CP_COMPOSE_COUNT_0",15000).recycle();
            setStage("remux-idle-reset");
            frameParserSelfTest();
            requireRendererPid(uiPid);
            remuxShell("dumpsys -t 8 gfxinfo "+uiPid+" reset");
            setStage("remux-idle-actions");
            String idle=pairedActions(1,0,null);
            setStage("remux-idle-frames");
            reportFrames("idle",uiPid);
            remuxShell("dumpsys -t 8 gfxinfo "+uiPid+" reset");
            setStage("remux-launch-workers");
            for(int n=1;n<=3;n++)require(muxControl("start",n).equals("launched"),"mux launch failed "+n);
            long deadline=SystemClock.elapsedRealtime()+10000;
            while(SystemClock.elapsedRealtime()<deadline){
                boolean ready=true;
                for(int n=1;n<=3;n++)ready&=muxSize(n)>0;
                if(ready)break;
                SystemClock.sleep(200);
            }
            activeMuxes(pids);
            for(int n=1;n<=3;n++){startSizes[n-1]=muxSize(n);require(startSizes[n-1]>0,"empty mux");}
            // Combine actual shell remuxes with committed transfer-table writes.
            // The existing pressure helper requires >=4 overlapping batches,
            // a live writer across all actions, and exactly 452 rows afterwards.
            setStage("remux-combined-load-actions");
            String load=pressure(fx,9,8);
            activeMuxes(pids);
            for(int n=1;n<=3;n++){
                long endSize=muxSize(n);
                require(endSize>startSizes[n-1],"mux output did not grow "+n);
                Log.i(TAG,"CP_REMUX_COMBINED_GROWTH slot="+n+" pid="+pids[n-1]+" start="+startSizes[n-1]+" end="+endSize);
            }
            setStage("remux-load-frames");
            reportFrames("load",uiPid);
            requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
            setStage("remux-wait-outputs");
            deadline=SystemClock.elapsedRealtime()+60000;
            while(SystemClock.elapsedRealtime()<deadline){
                boolean done=true;
                for(int n=1;n<=3;n++)done&=muxControl("done",n).equals("yes");
                if(done)break;
                SystemClock.sleep(500);
            }
            for(int n=1;n<=3;n++)require(muxControl("exit",n).equals("0"),"mux failed "+n);
            return "CP_X86_REMUX_UI_IDLE "+idle+"\nCP_X86_REMUX_UI_LOAD "+load+"\n"+
                "CP_X86_REMUX_UI_PASS workers=3 growth=verified exits=0,0,0 actions=16\n"+
                "CP_X86_REMUX_COMBINED_PASS rows=452 page=24 workers=3 batches=verified actions=8";
        }catch(Exception|Error t){primary=t;throw t;}finally{
            // Retain the original failure stage and attempt every slot even if
            // one cleanup command fails. Fixture cleanup must always run.
            Log.i(TAG,"CP_REMUX_CLEANUP_BEGIN previousStage="+stage);
            Throwable cleanupFailure=null;
            for(int n=1;n<=3;n++){
                try{require(muxControl("cleanup",n).equals("ok"),"mux cleanup failed "+n);}
                catch(Throwable t){Log.e(TAG,"CP_REMUX_CLEANUP_SLOT_FAIL "+n,t);if(cleanupFailure==null)cleanupFailure=t;}
            }
            try{fx.cleanup();}catch(Throwable t){if(cleanupFailure==null)cleanupFailure=t;else cleanupFailure.addSuppressed(t);}
            if(cleanupFailure!=null){if(primary!=null)primary.addSuppressed(cleanupFailure);else throw new IOException("remux cleanup failed",cleanupFailure);}
        }
    }
    // A second, sequential group uses file slots 4..6, not additional
    // simultaneous app slots. The original diagnostics group must finish first.
    private String remuxPresentation(Context ctx,int uiPid)throws Exception{
        require("1".equals(shellScalar("getprop ro.kernel.qemu"))&&"35".equals(shellScalar("getprop ro.build.version.sdk"))&&
            "x86_64".equals(shellScalar("getprop ro.product.cpu.abi")),"presentation disposable emulator only");
        for(int n=1;n<=3;n++)require(muxControl("exit",n).equals("0")&&muxControl("alive",n).equals("dead"),"previous mux group still active");
        UiFixture fx=new UiFixture(ctx);
        java.util.concurrent.atomic.AtomicBoolean stop=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicInteger batches=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
        Thread writer=new Thread(()->{
            try{
                long deadline=SystemClock.elapsedRealtime()+90000;
                for(int batch=1;batch<=256&&!stop.get()&&SystemClock.elapsedRealtime()<deadline;batch++){
                    fx.writePresentationBatch(batch);batches.incrementAndGet();ready.countDown();
                    SystemClock.sleep(100);
                }
            }catch(Throwable t){error.set(t);}finally{ready.countDown();}
        },"cp-disposable-presentation-pressure");
        int[] pids=new int[3];long[] sizes=new long[3];
        Throwable primary=null;
        boolean launchedActivity=false;
        try{
            setStage("presentation-combined-seed");
            fx.seedLarge(25000);
            Intent intent=new Intent().setClassName(PKG,"com.alwansan.cinemana.composelab.NativeUiProbeActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true);
            ctx.startActivity(intent);launchedActivity=true;
            find("التنزيلات",45000).recycle();
            find("صفحة 1 · 24 عنصر",15000).recycle();
            find("CP isolated load 1",15000).recycle();
            find("25%",15000).recycle();
            requireRendererPid(uiPid);
            setStage("presentation-combined-workers");
            for(int n=4;n<=6;n++)require(muxControl("start",n).equals("launched"),"presentation mux launch "+n);
            long deadline=SystemClock.elapsedRealtime()+10000;
            while(SystemClock.elapsedRealtime()<deadline){
                boolean readyFiles=true;
                for(int n=4;n<=6;n++)readyFiles&=muxSize(n)>0;
                if(readyFiles)break;
                SystemClock.sleep(200);
            }
            activeMuxes(pids,3);
            for(int n=4;n<=6;n++){sizes[n-4]=muxSize(n);require(sizes[n-4]>0,"empty presentation mux "+n);}
            remuxShell("dumpsys -t 8 gfxinfo "+uiPid+" reset");
            setStage("presentation-combined-auto-progress");
            long autoStart=SystemClock.elapsedRealtime();
            writer.start();
            require(ready.await(15,java.util.concurrent.TimeUnit.SECONDS)&&batches.get()>0&&error.get()==null,"presentation writer startup");
            // No refresh or navigation click before new progress is visible.
            find("75%",15000).recycle();
            long autoMs=SystemClock.elapsedRealtime()-autoStart;
            find("CP isolated load 1",15000).recycle();
            setStage("presentation-combined-navigation");
            long nextStart=SystemClock.elapsedRealtime();
            clickEnabledText("التالي");
            find("صفحة 2 · 24 عنصر",15000).recycle();
            long nextMs=SystemClock.elapsedRealtime()-nextStart;
            long firstStart=SystemClock.elapsedRealtime();
            clickEnabledText("الأولى");
            find("صفحة 1 · 24 عنصر",15000).recycle();
            find("CP isolated load 1",15000).recycle();
            find("75%",15000).recycle();
            long firstMs=SystemClock.elapsedRealtime()-firstStart;
            require(writer.isAlive()&&error.get()==null&&batches.get()>=4,"insufficient presentation write overlap");
            activeMuxes(pids,3);
            for(int n=4;n<=6;n++){
                long end=muxSize(n);require(end>sizes[n-4],"presentation mux did not grow "+n);
                Log.i(TAG,"CP_REMUX_PRESENTATION_GROWTH slot="+n+" pid="+pids[n-4]+" start="+sizes[n-4]+" end="+end);
            }
            reportFrames("presentation-load",uiPid);
            requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
            stop.set(true);writer.join(15000);
            fx.writerUnstopped=writer.isAlive();
            require(!fx.writerUnstopped&&error.get()==null,"presentation writer did not stop cleanly");
            int commits=batches.get();
            require(fx.count(fx.ar,"CinemanaDownloadItem")==452&&fx.count(fx.tr,"Downloads")==452,"presentation row count");
            setStage("presentation-combined-wait-media");
            deadline=SystemClock.elapsedRealtime()+60000;
            while(SystemClock.elapsedRealtime()<deadline){
                boolean done=true;
                for(int n=4;n<=6;n++)done&=muxControl("done",n).equals("yes");
                if(done)break;
                SystemClock.sleep(500);
            }
            for(int n=4;n<=6;n++)require(muxControl("exit",n).equals("0"),"presentation mux failed "+n);
            fx.cleanup();
            setStage("presentation-combined-empty");
            find("لا توجد تنزيلات",20000).recycle();
            clickEnabledText("إغلاق");launchedActivity=false;
            return "CP_X86_REMUX_PRESENTATION_METRICS autoMs="+autoMs+" nextMs="+nextMs+" firstMs="+firstMs+" commits="+commits+" updates="+(64*commits+1)+"\n"+
                "CP_X86_REMUX_PRESENTATION_PASS rows=452 page=24 workers=3 growth=verified exits=0,0,0 auto=25,75 navigation=2 empty=observed";
        }catch(Exception|Error t){primary=t;throw t;}finally{
            Throwable cleanupFailure=null;
            stop.set(true);
            try{writer.join(15000);fx.writerUnstopped=writer.isAlive();require(!fx.writerUnstopped,"presentation writer alive");}
            catch(Throwable t){cleanupFailure=t;}
            for(int n=4;n<=6;n++){
                try{require(muxControl("cleanup",n).equals("ok"),"presentation cleanup "+n);}
                catch(Throwable t){if(cleanupFailure==null)cleanupFailure=t;else cleanupFailure.addSuppressed(t);}
            }
            try{fx.cleanup();}catch(Throwable t){if(cleanupFailure==null)cleanupFailure=t;else cleanupFailure.addSuppressed(t);}
            if(launchedActivity)try{clickEnabledText("إغلاق");}catch(Throwable t){if(cleanupFailure==null)cleanupFailure=t;else cleanupFailure.addSuppressed(t);}
            if(cleanupFailure!=null){if(primary!=null)primary.addSuppressed(cleanupFailure);else throw new IOException("presentation cleanup failed",cleanupFailure);}
        }
    }
    // Auto-refresh can temporarily disable navigation. Wait for an enabled
    // clickable ancestor, rather than treating a busy button as a failure.
    private void clickEnabledText(String text){
        long deadline=SystemClock.elapsedRealtime()+15000;
        do{
            AccessibilityNodeInfo node=find(text,3000);
            for(int depth=0;depth<5&&node!=null;depth++){
                Rect bounds=new Rect();node.getBoundsInScreen(bounds);
                if(PKG.equals(str(node.getPackageName()))&&node.isVisibleToUser()&&node.isEnabled()&&node.isClickable()&&!bounds.isEmpty()){
                    boolean accepted=node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    node.recycle();node=null;
                    if(accepted){Log.i(TAG,"CP_REMUX_PRESENTATION_CLICK "+text);return;}
                    break;
                }
                AccessibilityNodeInfo parent=node.getParent();node.recycle();node=parent;
            }
            if(node!=null)node.recycle();
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("presentation enabled click timed out "+text);
    }
    // Real original mapper, in memory only. Never mutate Room or admit a task.
    // Exercise the recovered APK's actual he0.u() rather than a duplicate model.
    private String mapSyncTitle(String external,int task,String transportTitle,
                                String oldId,int oldTask,String oldTitle,String kind)throws Exception{
        Class<?> item=Class.forName("com.shabakaty.cinemana.data.db.downloads.CinemanaDownloadItem");
        Class<?> combined=Class.forName("com.shabakaty.cinemana.data.db.downloads.CombinedDownloadItem");
        Class<?> transfer=Class.forName("com.shabakaty.downloader.pw0");
        Object row=transfer.getConstructor().newInstance();
        transfer.getField("r").setInt(row,task);
        transfer.getField("s").set(row,external);
        transfer.getField("t").setLong(row,250);
        transfer.getField("y").setLong(row,1000);
        transfer.getField("u").set(row,transportTitle);
        for(String field:new String[]{"v","w","x","B"})transfer.getField(field).set(row,"");
        Object old=null, join=null;
        if(oldId!=null){
            old=item.getConstructor().newInstance();
            item.getField("id").set(old,oldId);
            item.getField("downloadTaskId").setInt(old,oldTask);
            item.getField("title").set(old,oldTitle);
            item.getField("kind").set(old,kind);
            item.getField("qualityName").set(old,"fixture");
            item.getField("collectionID").setInt(old,7);
            join=combined.getConstructor(item,List.class,List.class)
                .newInstance(old,Collections.emptyList(),Collections.emptyList());
        }
        Object mapped=Class.forName("com.shabakaty.downloader.he0")
            .getMethod("u",transfer,combined).invoke(null,row,join);
        require(external.equals(item.getField("id").get(mapped))&&
            item.getField("downloadTaskId").getInt(mapped)==task,"sync mapper changed binding");
        require(transfer.getField("t").getLong(row)==250&&transfer.getField("y").getLong(row)==1000,
            "sync mapper modified transfer");
        if(old!=null){
            require(oldTitle.equals(item.getField("title").get(old)),"sync mapper mutated source title");
            require("fixture".equals(item.getField("qualityName").get(mapped))&&
                item.getField("collectionID").getInt(mapped)==7,"sync mapper changed existing metadata");
        }
        return (String)item.getField("title").get(mapped);
    }
    private void titleSyncMapping()throws Exception{
        String id="cp-title-mapping-fixture", known="CP known title";
        int task=720001;
        require(known.equals(mapSyncTitle(id,task,"",id,task,known,"")),"blank transfer lost title");
        require(known.equals(mapSyncTitle(id,task,"   ",id,task,known,"")),"whitespace transfer lost title");
        require("CP refreshed title".equals(mapSyncTitle(id,task,"CP refreshed title",id,task,known,"")),"nonblank transfer title changed");
        require("".equals(mapSyncTitle(id,task,"","other-fixture",task,known,"")),"borrowed title across external ids");
        require("".equals(mapSyncTitle(id,task,"",id,task+1,known,"")),"borrowed title across task bindings");
        require("".equals(mapSyncTitle(id,task,"",null,0,"","")),"invented title without app row");
        require("".equals(mapSyncTitle(id,task,"",id,task,"","")),"invented unknown title");
        require(known.equals(mapSyncTitle(id,task,"",id,task,known,"2")),"series title lost after mapping");
        Log.i(TAG,"CP_TITLE_SYNC_MAPPING_PASS cases=8 exact_binding=verified blank=preserved nonblank=unchanged");
    }
    // Test APK only: prove group source on the original DAO in an outer rollback.
    // No committed group, file, media, transfer or production command.
    private void groupReadArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx); // disposable offline API35, owner worker, empty item/transfer DBs
        final String model="com.shabakaty.cinemana.htmlbridge.model.";
        Class<?> sourceType=Class.forName(model+"ExistingOwnerGroupSource");
        Object source=sourceType.getConstructor(Object.class).newInstance(ctx.getApplicationContext());
        Class<?> readType=Class.forName(model+"OwnerGroupRead");
        Object reader=readType.getConstructor(Class.forName(model+"OwnerGroupRead$Source")).newInstance(source);
        java.lang.reflect.Method read=readType.getMethod("read",Integer.class);
        Class<?> pageType=Class.forName(model+"OwnerGroupRead$Page");
        java.lang.reflect.Field rows=pageType.getField("rows"), status=pageType.getField("status"), more=pageType.getField("hasMore");
        java.lang.reflect.Field cursor=pageType.getDeclaredField("nextNativeCursor");cursor.setAccessible(true);
        Object empty=read.invoke(reader,(Object)null);
        require("OBSERVED".equals(status.get(empty).toString())&&((List<?>)rows.get(empty)).isEmpty()&&!more.getBoolean(empty),"refuse preexisting collections");
        Class<?> entity=f.type("gz0");
        Object adapter=f.at.getField("f").get(f.ad);
        java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
        f.rt.getMethod("i").invoke(f.ar);
        try{
            for(int i=1;i<=26;i++){
                Object e=entity.getConstructor().newInstance();
                entity.getField("r").setInt(e,800000+i);
                entity.getField("s").set(e,i<=2?"CP group duplicate":"CP group "+i);
                entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==800000L+i,"synthetic group insert identity");
            }
            Object first=read.invoke(reader,(Object)null), repeat=read.invoke(reader,(Object)null);
            require("OBSERVED".equals(status.get(first).toString())&&"OBSERVED".equals(status.get(repeat).toString()),"group observed");
            List<?> firstRows=(List<?>)rows.get(first), again=(List<?>)rows.get(repeat);
            require(firstRows.size()==24&&again.size()==24&&more.getBoolean(first)&&Integer.valueOf(800024).equals(cursor.get(first)),"group keyset page");
            Class<?> rowType=Class.forName(model+"OwnerGroupRead$Row");
            java.lang.reflect.Field title=rowType.getField("title"),key=rowType.getField("displayKey");
            Set<String> keys=new HashSet<>();
            for(int i=0;i<24;i++){
                String expected=i<2?"CP group duplicate":"CP group "+(i+1);
                String k=(String)key.get(firstRows.get(i));
                require(expected.equals(title.get(firstRows.get(i)))&&k.matches("[0-9a-f]{64}")&&keys.add(k)&&k.equals(key.get(again.get(i))),"group name/key");
            }
            Object tail=read.invoke(reader,cursor.get(first));List<?> rest=(List<?>)rows.get(tail);
            require("OBSERVED".equals(status.get(tail).toString())&&rest.size()==2&&!more.getBoolean(tail)&&cursor.get(tail)==null,"group tail");
            require("CP group 25".equals(title.get(rest.get(0)))&&"CP group 26".equals(title.get(rest.get(1))),"tail titles");
            for(Object row:rest){String k=(String)key.get(row);require(k.matches("[0-9a-f]{64}")&&keys.add(k),"tail distinct key");}
            require(keys.size()==26,"group identity count");
        }finally{
            // Never call setTransactionSuccessful; the original DAO insert is rolled back.
            f.rt.getMethod("j").invoke(f.ar);
        }
        Object after=read.invoke(reader,(Object)null);
        require("OBSERVED".equals(status.get(after).toString())&&((List<?>)rows.get(after)).isEmpty()&&!more.getBoolean(after),"group rollback");
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"item and transfer data untouched");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_READ_PASS rows=26 pages=24,2 repeated_keys=verified rollback=verified");
    }
    // Exact APK owner core, test-only fixture inside the original app Room
    // rollback. This is not service IPC, Compose navigation or ARM64 proof.
    private void checkMemberCoreRows(Object view,int start,int count,boolean more)throws Exception{
        Class<?> type=view.getClass();
        require(type.getField("members").getBoolean(view)&&!type.getField("groups").getBoolean(view)&&
            "OBSERVED".equals(type.getField("status").get(view).toString())&&
            type.getField("hasMore").getBoolean(view)==more,"exact member core page");
        List<?> rows=(List<?>)type.getField("rows").get(view);
        require(rows.size()==count&&((List<?>)type.getField("groupRows").get(view)).isEmpty(),"exact bounded member rows");
        for(int i=0;i<count;i++){
            Object row=rows.get(i);Class<?> rt=row.getClass();
            require(("CP member core "+(start+i)).equals(rt.getField("displayTitle").get(row))&&
                "NO_TRANSPORT_ROW".equals(rt.getField("result").get(row).toString()),"exact member title/binding ordinal="+(start+i));
        }
    }
    private void groupMembersArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);
        final String model="com.shabakaty.cinemana.htmlbridge.model.";
        Class<?> pageType=Class.forName(model+"OwnerPageRead"),groupType=Class.forName(model+"OwnerGroupRead");
        Object page=pageType.getConstructor(Class.forName(model+"OwnerPageRead$Source")).newInstance(
            Class.forName(model+"ExistingOwnerPageSource").getConstructor(Object.class).newInstance(ctx.getApplicationContext()));
        Object groups=groupType.getConstructor(Class.forName(model+"OwnerGroupRead$Source")).newInstance(
            Class.forName(model+"ExistingOwnerGroupSource").getConstructor(Object.class).newInstance(ctx.getApplicationContext()));
        Class<?> sessionType=Class.forName(model+"OwnerPageSession"),moveType=Class.forName(model+"OwnerPageSession$Move");
        Class<?> ticketType=Class.forName(model+"OwnerPageSession$Ticket"),viewType=Class.forName(model+"OwnerPageSession$View");
        Object session=sessionType.getConstructor(pageType,groupType).newInstance(page,groups);
        java.lang.reflect.Method attach=sessionType.getMethod("attach",long.class),leave=sessionType.getMethod("leaveMembers",long.class);
        java.lang.reflect.Method beginGroups=sessionType.getMethod("beginGroups",long.class,long.class,moveType);
        java.lang.reflect.Method beginMember=sessionType.getMethod("beginMembers",long.class,long.class,String.class);
        java.lang.reflect.Method memberPage=sessionType.getMethod("beginMemberPage",long.class,long.class,moveType);
        java.lang.reflect.Method execute=sessionType.getMethod("execute",ticketType),current=sessionType.getMethod("isCurrent",viewType);
        Object first=moveType.getField("FIRST").get(null),next=moveType.getField("NEXT").get(null),refresh=moveType.getField("REFRESH").get(null);
        java.lang.reflect.Field groupRows=viewType.getField("groupRows"),status=viewType.getField("status");
        java.lang.reflect.Field title=Class.forName(model+"OwnerGroupRead$Row").getField("title");
        java.lang.reflect.Field display=Class.forName(model+"OwnerGroupRead$Row").getField("displayKey");
        java.lang.reflect.Field handle=Class.forName(model+"OwnerGroupRead$Row").getField("selectionHandle");
        require(Boolean.TRUE.equals(attach.invoke(session,1L)),"member session generation");
        Object empty=execute.invoke(session,beginGroups.invoke(session,1L,1L,first));
        require("OBSERVED".equals(status.get(empty).toString())&&((List<?>)groupRows.get(empty)).isEmpty(),"refuse preexisting member groups");
        f.rt.getMethod("i").invoke(f.ar);
        try{
            Class<?> entity=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
            char[] longName=new char[4097];Arrays.fill(longName,'x');
            for(int i=1;i<=4;i++){
                Object e=entity.getConstructor().newInstance();
                entity.getField("r").setInt(e,810000+i);
                entity.getField("s").set(e,i<=2?"CP duplicate member group":i==3?"CP empty member group":new String(longName));
                entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==810000L+i,"member group original insert");
            }
            for(int n=1;n<=28;n++){
                Object e=f.item.getConstructor().newInstance();
                f.item.getField("id").set(e,f.id(n));f.item.getField("title").set(e,"CP member core "+n);
                f.item.getField("downloadTaskId").setInt(e,0);
                f.item.getField("collectionID").setInt(e,n<=26?810001:n==27?810002:0);
                f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");
                ((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
            }
            Object view=execute.invoke(session,beginGroups.invoke(session,1L,2L,refresh));
            List<?> cards=(List<?>)groupRows.get(view);
            require("OBSERVED".equals(status.get(view).toString())&&cards.size()==4&&
                title.get(cards.get(0)).equals(title.get(cards.get(1)))&&
                !display.get(cards.get(0)).equals(display.get(cards.get(1))),"equal names distinct native identities");
            String a=(String)handle.get(cards.get(0)),oldB=(String)handle.get(cards.get(1));
            require(a.matches("m:[0-9a-f]{64}")&&oldB.matches("m:[0-9a-f]{64}")&&!a.equals(oldB)&&
                "".equals(handle.get(cards.get(3))),"page handles and overlong fail closed");
            require(beginMember.invoke(session,1L,3L,display.get(cards.get(0)))==null&&
                beginMember.invoke(session,1L,3L,"810001")==null&&beginMember.invoke(session,2L,3L,a)==null,
                "raw/display/stale authority rejected");
            Object members=execute.invoke(session,beginMember.invoke(session,1L,3L,a));
            checkMemberCoreRows(members,1,24,true);
            require(Boolean.TRUE.equals(current.invoke(session,members)),"current member page");
            members=execute.invoke(session,memberPage.invoke(session,1L,4L,next));
            checkMemberCoreRows(members,25,2,false);
            require(memberPage.invoke(session,1L,5L,next)==null&&Boolean.TRUE.equals(leave.invoke(session,1L))&&
                Boolean.FALSE.equals(current.invoke(session,members))&&memberPage.invoke(session,1L,5L,refresh)==null,
                "Back invalidates exact membership and continuation");
            view=execute.invoke(session,beginGroups.invoke(session,1L,5L,refresh));cards=(List<?>)groupRows.get(view);
            require(beginMember.invoke(session,1L,6L,oldB)==null&&!oldB.equals(handle.get(cards.get(1))),"retired page handle");
            members=execute.invoke(session,beginMember.invoke(session,1L,6L,handle.get(cards.get(1))));
            checkMemberCoreRows(members,27,1,false);
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave second group");
            view=execute.invoke(session,beginGroups.invoke(session,1L,7L,refresh));cards=(List<?>)groupRows.get(view);
            members=execute.invoke(session,beginMember.invoke(session,1L,8L,handle.get(cards.get(2))));
            checkMemberCoreRows(members,0,0,false);
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave empty observation");
            view=execute.invoke(session,beginGroups.invoke(session,1L,9L,refresh));cards=(List<?>)groupRows.get(view);
            String stale=(String)handle.get(cards.get(1));
            // Deliberate test-only rename on exact fixture key in the same rollback.
            f.delete(f.ar,"UPDATE DownloadsCollectionItem SET name = ? WHERE id = ? AND name = ?","CP changed member group",810002,"CP duplicate member group");
            members=execute.invoke(session,beginMember.invoke(session,1L,10L,stale));
            require("CHANGED".equals(status.get(members).toString())&&
                ((List<?>)viewType.getField("rows").get(members)).isEmpty()&&
                memberPage.invoke(session,1L,11L,refresh)==null,"renamed selected group fails closed");
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave changed observation");
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
                "SELECT id,downloadTaskId,collectionID,title FROM CinemanaDownloadItem ORDER BY id LIMIT 29",0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
                require(c.getCount()==28,"exact member core fixture count");
                int n=0;
                while(c.moveToNext()){
                    n++;
                    require(f.id(n).equals(c.getString(0))&&c.getInt(1)==0&&
                        c.getInt(2)==(n<=26?810001:n==27?810002:0)&&("CP member core "+n).equals(c.getString(3)),"member core changed original binding");
                }
                require(n==28,"complete fixture bindings");
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }finally{f.rt.getMethod("j").invoke(f.ar);}
        Object after=execute.invoke(session,beginGroups.invoke(session,1L,11L,refresh));
        require("OBSERVED".equals(status.get(after).toString())&&((List<?>)groupRows.get(after)).isEmpty()&&
            f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"member fixture original rollback");
        sessionType.getMethod("detach",long.class).invoke(session,1L);
        Log.i(TAG,"CP_REAL_OWNER_GROUP_MEMBERS_CORE_PASS pages=24,2 duplicate=verified empty=verified rawRejected=verified stale=verified back=verified rollback=verified");
    }
    private void groupMembersLongNameArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);
        final String model="com.shabakaty.cinemana.htmlbridge.model.";
        Class<?> pageType=Class.forName(model+"OwnerPageRead"),groupType=Class.forName(model+"OwnerGroupRead");
        Object page=pageType.getConstructor(Class.forName(model+"OwnerPageRead$Source")).newInstance(
            Class.forName(model+"ExistingOwnerPageSource").getConstructor(Object.class).newInstance(ctx.getApplicationContext()));
        Object groups=groupType.getConstructor(Class.forName(model+"OwnerGroupRead$Source")).newInstance(
            Class.forName(model+"ExistingOwnerGroupSource").getConstructor(Object.class).newInstance(ctx.getApplicationContext()));
        Class<?> sessionType=Class.forName(model+"OwnerPageSession"),moveType=Class.forName(model+"OwnerPageSession$Move");
        Class<?> ticketType=Class.forName(model+"OwnerPageSession$Ticket"),viewType=Class.forName(model+"OwnerPageSession$View");
        Object session=sessionType.getConstructor(pageType,groupType).newInstance(page,groups);
        java.lang.reflect.Method beginGroups=sessionType.getMethod("beginGroups",long.class,long.class,moveType),
            beginMember=sessionType.getMethod("beginMembers",long.class,long.class,String.class),
            execute=sessionType.getMethod("execute",ticketType),leave=sessionType.getMethod("leaveMembers",long.class);
        Object first=moveType.getField("FIRST").get(null),refresh=moveType.getField("REFRESH").get(null);
        java.lang.reflect.Field rows=viewType.getField("groupRows"),status=viewType.getField("status");
        java.lang.reflect.Field title=Class.forName(model+"OwnerGroupRead$Row").getField("title"),
            handle=Class.forName(model+"OwnerGroupRead$Row").getField("selectionHandle");
        require(Boolean.TRUE.equals(sessionType.getMethod("attach",long.class).invoke(session,1L)),"long member generation");
        Object v=execute.invoke(session,beginGroups.invoke(session,1L,1L,first));
        require("OBSERVED".equals(status.get(v).toString())&&((List<?>)rows.get(v)).isEmpty(),"refuse existing long groups");
        char[] prefix=new char[4095];Arrays.fill(prefix,'x');
        String common=new String(prefix),a=common+"a",b=common+"b",over=common+"cc";
        f.rt.getMethod("i").invoke(f.ar);
        try{
            Class<?> entity=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
            String[] names={a,b,over};
            for(int i=0;i<names.length;i++){
                Object e=entity.getConstructor().newInstance();entity.getField("r").setInt(e,840001+i);
                entity.getField("s").set(e,names[i]);entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==840001L+i,"long original group ID");
            }
            for(int i=1;i<=2;i++){
                Object e=f.item.getConstructor().newInstance();f.item.getField("id").set(e,f.id(i));
                f.item.getField("title").set(e,"CP member core "+i);f.item.getField("downloadTaskId").setInt(e,0);
                f.item.getField("collectionID").setInt(e,840000+i);f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");
                ((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
            }
            v=execute.invoke(session,beginGroups.invoke(session,1L,2L,refresh));List<?> cards=(List<?>)rows.get(v);
            require("OBSERVED".equals(status.get(v).toString())&&cards.size()==3&&title.get(cards.get(0)).equals(title.get(cards.get(1)))&&
                title.get(cards.get(0)).equals(title.get(cards.get(2)))&&((String)title.get(cards.get(0))).length()==160,"bounded long display");
            String firstHandle=(String)handle.get(cards.get(0)),secondHandle=(String)handle.get(cards.get(1));
            require(firstHandle.matches("m:[0-9a-f]{64}")&&secondHandle.matches("m:[0-9a-f]{64}")&&!firstHandle.equals(secondHandle)&&"".equals(handle.get(cards.get(2))),"long witness cap");
            // Same display prefix, same length, changed suffix. Must never
            // authorize a stale selection merely because the title matches.
            f.delete(f.ar,"UPDATE DownloadsCollectionItem SET name = ? WHERE id = ? AND name = ?",common+"z",840001,a);
            Object changed=execute.invoke(session,beginMember.invoke(session,1L,3L,firstHandle));
            require("CHANGED".equals(status.get(changed).toString())&&((List<?>)viewType.getField("rows").get(changed)).isEmpty(),"long suffix change fail closed");
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave changed long group");
            v=execute.invoke(session,beginGroups.invoke(session,1L,4L,refresh));cards=(List<?>)rows.get(v);
            require(cards.size()==3&&beginMember.invoke(session,1L,5L,secondHandle)==null,"old long page retired");
            checkMemberCoreRows(execute.invoke(session,beginMember.invoke(session,1L,5L,handle.get(cards.get(1)))),2,1,false);
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave long second");
            v=execute.invoke(session,beginGroups.invoke(session,1L,6L,refresh));cards=(List<?>)rows.get(v);
            checkMemberCoreRows(execute.invoke(session,beginMember.invoke(session,1L,7L,handle.get(cards.get(0)))),1,1,false);
            require(Boolean.TRUE.equals(leave.invoke(session,1L)),"leave long first");
        }finally{f.rt.getMethod("j").invoke(f.ar);}
        v=execute.invoke(session,beginGroups.invoke(session,1L,8L,refresh));
        require("OBSERVED".equals(status.get(v).toString())&&((List<?>)rows.get(v)).isEmpty()&&
            f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"long name rollback");
        sessionType.getMethod("detach",long.class).invoke(session,1L);
        Log.i(TAG,"CP_REAL_OWNER_MEMBER_LONG_NAME_PASS bytes=4096,4097 exactSuffix=verified boundedDisplay=verified oversizeDenied=verified rollback=verified");
    }
    private List<Long> createCoreRows(UiFixture f,String name)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 3",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            List<Long> ids=new ArrayList<>();long prior=0;
            while(c.moveToNext()){
                long id=c.getLong(0);
                require(ids.size()<2&&id>prior&&id<=Integer.MAX_VALUE&&name.equals(c.getString(1))&&"".equals(c.getString(2)),"unexpected create-core group");
                ids.add(id);prior=id;
            }
            return ids;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void groupCreateArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);
        final String name="CP create core fixture",model="com.shabakaty.cinemana.htmlbridge.model.";
        require(createCoreRows(f,name).isEmpty(),"refuse preexisting create groups");
        Object source=Class.forName(model+"ExistingOwnerGroupCreateSource").getConstructor(Object.class).newInstance(ctx.getApplicationContext());
        Class<?> creator=Class.forName(model+"OwnerGroupCreate");
        Object core=creator.getConstructor(Class.forName(model+"OwnerGroupCreate$Source")).newInstance(source);
        java.lang.reflect.Method create=creator.getMethod("create",String.class);
        try{
            require("INVALID".equals(create.invoke(core,"   ").toString())&&createCoreRows(f,name).isEmpty(),"blank must not write");
            require("INVALID".equals(create.invoke(core," "+name).toString()),"no silent trim");
            // A caller-owned outer transaction must not be borrowed/committed.
            f.rt.getMethod("i").invoke(f.ar);
            try{
                require("UNAVAILABLE".equals(create.invoke(core,name).toString())&&createCoreRows(f,name).isEmpty(),"refuse borrowed transaction");
                require(Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"borrowed transaction released");
            }finally{f.rt.getMethod("j").invoke(f.ar);}
            require("COMMITTED".equals(create.invoke(core,name).toString()),"first original create");
            List<Long> first=createCoreRows(f,name);
            require(first.size()==1,"first committed row");
            require("COMMITTED".equals(create.invoke(core,name).toString()),"deliberate duplicate-name create");
            List<Long> both=createCoreRows(f,name);
            require(both.size()==2&&first.get(0).equals(both.get(0))&&both.get(1)>both.get(0),"distinct generated IDs");
            require(Boolean.FALSE.equals(f.rt.getMethod("h").invoke(f.ar)),"outer transaction leaked");
        }finally{
            f.transaction(f.ar,()->{
                for(long id:createCoreRows(f,name))f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,name,"");
                require(createCoreRows(f,name).isEmpty(),"create-core cleanup");return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"create-core item/transfer data");
        }
        Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_CORE_PASS invalid=verified borrowedTxRejected=verified duplicateIds=verified cleanup=verified");
    }
    // Actual owner-process test of the dormant two-phase core. The existing
    // service singleton/executor is used; no new Messenger opcode or service,
    // test fault hook, raw ID API, new Room instance or additional executor.
    private static final int MUTATION_A=850001,MUTATION_B=850002,MUTATION_EMPTY=850003,MUTATION_LONG=850004;
    private static final String MUTATION_SAME="CP group mutation same",MUTATION_RENAMED="CP group mutation renamed",MUTATION_IMAGE="CP image fixture";
    private static final class MutationArtClient {
        final Object reads,first,rename,delete;
        final Class<?> type,leaseType,moveType,actionType,viewType;
        final java.lang.reflect.Method attach,detach,groups,prepare,confirm,cancel,canPage,canMutation;
        Object lease;long serial;
        MutationArtClient(Context ctx)throws Exception{
            final String model="com.shabakaty.cinemana.htmlbridge.model.";
            type=Class.forName(model+"OwnerProcessReads");leaseType=Class.forName(model+"OwnerProcessReads$Lease");
            moveType=Class.forName(model+"OwnerPageSession$Move");actionType=Class.forName(model+"OwnerGroupMutation$Action");
            viewType=Class.forName(model+"OwnerPageSession$MutationView");
            // Same-signed instrumentation invokes the app's own private factory;
            // this is not a new diagnostic IPC or an exported production hook.
            java.lang.reflect.Method singleton=Class.forName("cp.realowner.RealOwnerService").getDeclaredMethod("getReads",Context.class);
            singleton.setAccessible(true);reads=singleton.invoke(null,ctx.getApplicationContext());
            if(reads!=singleton.invoke(null,ctx.getApplicationContext()))throw new AssertionError("owner singleton identity");
            attach=type.getMethod("attach");detach=type.getMethod("detach",leaseType);
            groups=type.getMethod("submitGroups",leaseType,long.class,moveType,java.util.function.Consumer.class);
            prepare=type.getMethod("submitMutation",leaseType,long.class,String.class,actionType,String.class,java.util.function.Consumer.class);
            confirm=type.getMethod("submitConfirmMutation",leaseType,long.class,String.class,java.util.function.Consumer.class);
            cancel=type.getMethod("cancelMutation",leaseType,long.class,String.class);
            canPage=type.getMethod("canDeliver",leaseType,Class.forName(model+"OwnerPageSession$View"));
            canMutation=type.getMethod("canDeliverMutation",leaseType,viewType);
            first=moveType.getField("FIRST").get(null);rename=actionType.getField("RENAME").get(null);delete=actionType.getField("DELETE").get(null);
            open();
        }
        void open()throws Exception{if(lease!=null)throw new AssertionError("lease already attached");lease=attach.invoke(reads);serial=0;}
        void close()throws Exception{
            if(lease!=null){if(!Boolean.TRUE.equals(detach.invoke(reads,lease)))throw new AssertionError("exact lease detach");lease=null;}
        }
        Object call(java.lang.reflect.Method method,Object... args)throws Exception{
            java.util.concurrent.CompletableFuture<Object> result=new java.util.concurrent.CompletableFuture<>();
            java.util.function.Consumer<Object> cb=v->{
                if(!"cp-owner-read".equals(Thread.currentThread().getName()))result.completeExceptionally(new AssertionError("wrong original worker"));
                else result.complete(v);
            };
            Object[] full=new Object[args.length+3];full[0]=lease;full[1]=serial+1;
            System.arraycopy(args,0,full,2,args.length);full[full.length-1]=cb;
            if(!"ACCEPTED".equals(method.invoke(reads,full).toString()))throw new AssertionError("owner ticket admission "+method.getName());
            serial++;
            Object v=result.get(15,java.util.concurrent.TimeUnit.SECONDS);
            if(v==null||!Boolean.TRUE.equals((method==groups?canPage:canMutation).invoke(reads,lease,v)))throw new AssertionError("retired owner result");
            if(v.getClass().getField("serial").getLong(v)!=serial)throw new AssertionError("exact owner serial");
            return v;
        }
        void reject(java.lang.reflect.Method method,Object... args)throws Exception{
            Object[] full=new Object[args.length+3];full[0]=lease;full[1]=serial+1;
            System.arraycopy(args,0,full,2,args.length);
            full[full.length-1]=(java.util.function.Consumer<Object>)v->{throw new AssertionError("rejected callback");};
            if(!"REJECTED".equals(method.invoke(reads,full).toString()))throw new AssertionError("unsafe admission "+method.getName());
        }
        List<?> page()throws Exception{
            Object v=call(groups,first);
            if(!"OBSERVED".equals(v.getClass().getField("status").get(v).toString())||v.getClass().getField("hasMore").getBoolean(v))
                throw new AssertionError("exact bounded group page");
            return (List<?>)v.getClass().getField("groupRows").get(v);
        }
        String field(Object row,String key)throws Exception{return (String)row.getClass().getField(key).get(row);}
        String handle(List<?> rows,int i)throws Exception{return field(rows.get(i),"selectionHandle");}
        String prepare(String handle,Object action,String name,String expected,int count,String title)throws Exception{
            Object v=call(prepare,handle,action,name);
            String status=viewType.getField("status").get(v).toString(),token=field(v,"token");
            if(!expected.equals(status))throw new AssertionError("unexpected prepare outcome "+status);
            if("PREPARED".equals(expected)){
                if(token==null||!token.matches("g:[0-9a-f-]{36}")||!Objects.equals(title,field(v,"title"))||
                    !Objects.equals(name,field(v,"newName"))||!action.equals(viewType.getField("action").get(v))||
                    viewType.getField("memberCount").getInt(v)!=count)throw new AssertionError("exact confirmation envelope");
            }else if(token!=null||field(v,"title")!=null)throw new AssertionError("failed prepare exposed a capability");
            return token;
        }
        void confirm(String token,String expected)throws Exception{
            Object v=call(confirm,token);
            if(!expected.equals(viewType.getField("status").get(v).toString())||field(v,"token")!=null||field(v,"title")!=null)
                throw new AssertionError("exact mutation result");
        }
        void cancel(String token)throws Exception{
            if(!Boolean.TRUE.equals(cancel.invoke(reads,lease,serial+1,token)))throw new AssertionError("explicit cancel");
            serial++;
        }
    }
    private Map<Integer,List<String>> mutationCoreGroups(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 5",0);
        android.database.Cursor c=null;Map<Integer,List<String>> out=new TreeMap<>();
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()<=4,"foreign group fixture");
            while(c.moveToNext()){
                int id=c.getInt(0);
                require(id>=MUTATION_A&&id<=MUTATION_LONG&&out.put(id,Arrays.asList(c.getString(1),c.getString(2)))==null,"exact synthetic group");
            }
            return out;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private String mutationCoreHex(byte[] b){
        StringBuilder out=new StringBuilder();for(byte v:b)out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();
    }
    private String mutationCoreOtherData(UiFixture f,List<Integer> bindings)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        for(boolean app:new boolean[]{true,false}){
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,app?
                "SELECT * FROM CinemanaDownloadItem ORDER BY id LIMIT 5":"SELECT * FROM Downloads ORDER BY task_id,external_id LIMIT 5",0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,app?f.ar:f.tr,q,false,null);
                require(c.getCount()==4,"four exact owner rows");int collection=c.getColumnIndex("collectionID"),n=0;
                if(app)require(collection>=0,"collection column");
                md.update((byte)(app?1:2));
                while(c.moveToNext()){
                    if(app){n++;require(f.id(n).equals(c.getString(c.getColumnIndexOrThrow("id")))&&f.task(n)==c.getInt(c.getColumnIndexOrThrow("downloadTaskId"))&&bindings.get(n-1)==c.getInt(collection),"exact member binding");}
                    for(int i=0;i<c.getColumnCount();i++){
                        if(app&&i==collection)continue;
                        byte[] col=c.getColumnName(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(col.length).array());md.update(col);
                        int kind=c.getType(i);md.update((byte)kind);
                        if(kind==android.database.Cursor.FIELD_TYPE_NULL)continue;
                        byte[] b=kind==android.database.Cursor.FIELD_TYPE_BLOB?c.getBlob(i):c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());md.update(b);
                    }
                }
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        return mutationCoreHex(md.digest());
    }
    private void mutationCoreFileBinding(UiFixture f,File file)throws Exception{
        for(boolean app:new boolean[]{true,false}){
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,app?
                "SELECT path FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? LIMIT 2":
                "SELECT path FROM Downloads WHERE external_id = ? AND task_id = ? LIMIT 2",2);
            android.database.Cursor c=null;
            try{
                f.qt.getMethod("I",int.class,String.class).invoke(q,1,f.id(2));
                f.qt.getMethod("h0",int.class,long.class).invoke(q,2,(long)f.task(2));
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,app?f.ar:f.tr,q,false,null);
                require(c.getCount()==1&&c.moveToFirst()&&file.getAbsolutePath().equals(c.getString(0)),"exact file binding both owners");
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
    }
    private void mutationCoreState(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,
                                   File file,String fileSha,long mtime,String stage)throws Exception{
        require(groups.equals(mutationCoreGroups(f))&&data.equals(mutationCoreOtherData(f,bindings)),"exact native mutation state "+stage);
        mutationCoreFileBinding(f,file);
        require(file.equals(file.getCanonicalFile())&&file.isFile()&&file.length()==4096&&file.lastModified()==mtime,"file identity/mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file.toPath())));
        require(fileSha.equals(sha),"file bytes");
        boolean ipc=stage.startsWith("ipc-"),ui=stage.startsWith("ui-"),item=stage.startsWith("item-core-"),itemIpc=stage.startsWith("item-ipc-"),itemUi=stage.startsWith("item-ui-");
        Log.i(TAG,(itemUi?"CP_REAL_OWNER_ITEM_UI_STATE stage=":itemIpc?"CP_REAL_OWNER_ITEM_IPC_STATE stage=":item?"CP_REAL_OWNER_ITEM_MEMBERSHIP_STATE stage=":ipc?"CP_REAL_OWNER_MUTATION_IPC_STATE stage=":ui?"CP_REAL_OWNER_MUTATION_UI_STATE stage=":"CP_REAL_OWNER_MUTATION_STATE stage=")+(itemUi?stage.substring(8):itemIpc?stage.substring(9):item?stage.substring(10):ipc?stage.substring(4):ui?stage.substring(3):stage)+" groups="+groups.keySet()+" bindings="+bindings+
            " otherData="+data+" file="+sha+" length=4096 mtime="+mtime);
    }
    // Same signed candidate and real process-owned singleton, no new IPC
    // message or production mutation UI. Only the disposable completed row.
    private static final class ItemMembershipArtClient {
        final Object reads,first,refresh;
        final Class<?> type,leaseType,moveType,pageType,resultType;
        final java.lang.reflect.Method attach,detach,items,groups,members,destinations,destinationPage,prepare,confirm,cancel,canPage,canItem;
        Object lease;long serial;
        ItemMembershipArtClient(Context ctx)throws Exception{
            String model="com.shabakaty.cinemana.htmlbridge.model.";
            type=Class.forName(model+"OwnerProcessReads");leaseType=Class.forName(model+"OwnerProcessReads$Lease");
            moveType=Class.forName(model+"OwnerPageSession$Move");pageType=Class.forName(model+"OwnerPageSession$View");
            resultType=Class.forName(model+"OwnerPageSession$ItemMutationView");
            java.lang.reflect.Method singleton=Class.forName("cp.realowner.RealOwnerService").getDeclaredMethod("getReads",Context.class);
            singleton.setAccessible(true);reads=singleton.invoke(null,ctx.getApplicationContext());
            if(reads!=singleton.invoke(null,ctx.getApplicationContext()))throw new AssertionError("owner singleton");
            attach=type.getMethod("attach");detach=type.getMethod("detach",leaseType);
            Class<?> cb=java.util.function.Consumer.class;
            items=type.getMethod("submit",leaseType,long.class,moveType,cb);
            groups=type.getMethod("submitGroups",leaseType,long.class,moveType,cb);
            members=type.getMethod("submitMembers",leaseType,long.class,String.class,cb);
            destinations=type.getMethod("submitItemDestinations",leaseType,long.class,String.class,cb);
            destinationPage=type.getMethod("submitItemDestinationPage",leaseType,long.class,moveType,cb);
            prepare=type.getMethod("submitItemMutation",leaseType,long.class,String.class,cb);
            confirm=type.getMethod("submitConfirmItem",leaseType,long.class,String.class,cb);
            cancel=type.getMethod("cancelItem",leaseType,long.class,String.class);
            canPage=type.getMethod("canDeliver",leaseType,pageType);canItem=type.getMethod("canDeliverItem",leaseType,resultType);
            first=moveType.getField("FIRST").get(null);refresh=moveType.getField("REFRESH").get(null);
            open();
        }
        void open()throws Exception{if(lease!=null)throw new AssertionError("already attached");lease=attach.invoke(reads);serial=0;}
        void close()throws Exception{
            if(lease!=null){if(!Boolean.TRUE.equals(detach.invoke(reads,lease)))throw new AssertionError("exact detach");lease=null;}
        }
        Object call(java.lang.reflect.Method method,Object arg)throws Exception{
            java.util.concurrent.CompletableFuture<Object> future=new java.util.concurrent.CompletableFuture<>();
            java.util.function.Consumer<Object> cb=v->{
                if(!"cp-owner-read".equals(Thread.currentThread().getName()))future.completeExceptionally(new AssertionError("wrong worker"));
                else future.complete(v);
            };
            if(!"ACCEPTED".equals(method.invoke(reads,lease,serial+1,arg,cb).toString()))throw new AssertionError("item admission "+method.getName());
            serial++;Object v=future.get(15,java.util.concurrent.TimeUnit.SECONDS);
            if(v==null||!Boolean.TRUE.equals((pageType.isInstance(v)?canPage:canItem).invoke(reads,lease,v))||
                v.getClass().getField("serial").getLong(v)!=serial)throw new AssertionError("stale item delivery");
            return v;
        }
        void reject(java.lang.reflect.Method method,Object arg)throws Exception{
            java.util.function.Consumer<Object> cb=v->{throw new AssertionError("rejected item callback");};
            if(!"REJECTED".equals(method.invoke(reads,lease,serial+1,arg,cb).toString()))throw new AssertionError("unsafe item admission "+method.getName());
        }
        String strField(Object o,String name)throws Exception{return (String)o.getClass().getField(name).get(o);}
        boolean flag(Object o,String name)throws Exception{return o.getClass().getField(name).getBoolean(o);}
        List<?> list(Object o,String name)throws Exception{return (List<?>)o.getClass().getField(name).get(o);}
        void observed(Object v)throws Exception{
            if(!"OBSERVED".equals(v.getClass().getField("status").get(v).toString())||flag(v,"hasMore"))throw new AssertionError("exact bounded page");
        }
        String item(Object v,String... expectedTitles)throws Exception{
            observed(v);List<?> rows=list(v,"rows"),handles=list(v,"itemHandles");
            if(rows.size()!=expectedTitles.length||handles.size()!=rows.size())throw new AssertionError("exact item page size");
            String handle=null;
            for(int i=0;i<rows.size();i++){
                if(!expectedTitles[i].equals(strField(rows.get(i),"displayTitle")))throw new AssertionError("exact member title");
                String h=(String)handles.get(i);
                if("CP disposable UI 2".equals(expectedTitles[i])){
                    if(h==null||!h.matches("u:[0-9a-f-]{36}")||h.equals(strField(rows.get(i),"displayKey")))throw new AssertionError("separate completed capability");
                    handle=h;
                }else if(!"".equals(h))throw new AssertionError("noncompleted capability");
            }
            if(handle==null)throw new AssertionError("target not in exact page");
            return handle;
        }
        String rootItem()throws Exception{
            return item(call(items,first),"CP disposable UI 1","CP disposable UI 2","CP disposable UI 3","CP disposable UI 4");
        }
        Object picker(String h)throws Exception{
            Object v=call(destinations,h);observed(v);
            if(!flag(v,"destinations")||!flag(v,"groups")||list(v,"groupRows").size()!=3)throw new AssertionError("exact destination route");
            return v;
        }
        String group(Object v,int index,String title)throws Exception{
            Object row=list(v,"groupRows").get(index);
            if(!title.equals(strField(row,"title")))throw new AssertionError("exact destination name");
            return strField(row,"selectionHandle");
        }
        String prepared(String h,String source,String destination,boolean sourceRoot,boolean destinationRoot)throws Exception{
            Object v=call(prepare,h);String token=strField(v,"token");
            if(!"PREPARED".equals(resultType.getField("status").get(v).toString())||token==null||!token.matches("i:[0-9a-f-]{36}")||
                !"CP disposable UI 2".equals(strField(v,"title"))||!Objects.equals(source,strField(v,"sourceTitle"))||
                !Objects.equals(destination,strField(v,"destinationTitle"))||sourceRoot!=flag(v,"sourceRoot")||destinationRoot!=flag(v,"destinationRoot"))
                throw new AssertionError("exact item confirmation");
            return token;
        }
        void finish(String token,String status)throws Exception{
            Object v=call(confirm,token);
            if(!status.equals(resultType.getField("status").get(v).toString())||strField(v,"token")!=null||strField(v,"title")!=null||
                strField(v,"sourceTitle")!=null||strField(v,"destinationTitle")!=null)throw new AssertionError("exact item settlement");
        }
        void cancel(String token)throws Exception{
            if(!Boolean.TRUE.equals(cancel.invoke(reads,lease,serial+1,token)))throw new AssertionError("explicit item cancel");
            serial++;
        }
        String memberItem(int index,String group,String... titles)throws Exception{
            Object g=call(groups,first);observed(g);
            Object v=call(members,group(g,index,group));
            if(!flag(v,"members")||flag(v,"destinations"))throw new AssertionError("exact original group member route");
            return item(v,titles);
        }
    }
    private void itemMembershipArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        final String aName="CP membership source",bName="CP membership destination",cName="CP membership empty";
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(aName,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList(cName,""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-item-core-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact item fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original normalized path");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> g:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group fixture");
            }return null;});
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),moved=Arrays.asList(MUTATION_A,MUTATION_B,MUTATION_B,0),
            root=Arrays.asList(MUTATION_A,0,MUTATION_B,0),empty=Arrays.asList(MUTATION_A,MUTATION_EMPTY,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-seed");
        ItemMembershipArtClient client=new ItemMembershipArtClient(ctx);
        try{
            Object page=client.call(client.items,client.first);
            String handle=client.item(page,"CP disposable UI 1","CP disposable UI 2","CP disposable UI 3","CP disposable UI 4");
            client.reject(client.destinations,f.id(2));
            client.reject(client.destinations,client.strField(client.list(page,"rows").get(1),"displayKey"));
            String fresh=client.rootItem();client.reject(client.destinations,handle);
            Object picker=client.picker(fresh);
            String oldDest=client.group(picker,1,bName),oldRoot=client.strField(picker,"rootHandle");
            require(oldRoot!=null,"explicit root option");
            picker=client.call(client.destinationPage,client.refresh);client.observed(picker);
            client.reject(client.prepare,oldDest);client.reject(client.prepare,oldRoot);client.reject(client.prepare,"850002");
            client.reject(client.prepare,client.group(picker,0,aName));
            client.reject(client.members,client.group(picker,1,bName));
            String token=client.prepared(client.group(picker,1,bName),aName,bName,false,false);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-prepared");
            client.cancel(token);client.reject(client.confirm,token);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-cancel");
            picker=client.picker(client.rootItem());token=client.prepared(client.group(picker,1,bName),aName,bName,false,false);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","item stale image",MUTATION_B,"B fixture");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"item stale image"));
            client.finish(token,"STALE");client.reject(client.confirm,token);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-stale");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","B fixture",MUTATION_B,"item stale image");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
            picker=client.picker(client.rootItem());token=client.prepared(client.group(picker,1,bName),aName,bName,false,false);
            client.close();client.open();client.reject(client.confirm,token);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-retired");
            picker=client.picker(client.rootItem());token=client.prepared(client.group(picker,1,bName),aName,bName,false,false);
            client.finish(token,"COMMITTED");client.reject(client.confirm,token);
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-core-move");
            String member=client.memberItem(1,bName,"CP disposable UI 2","CP disposable UI 3");
            picker=client.picker(member);token=client.prepared(client.strField(picker,"rootHandle"),bName,null,false,true);
            client.finish(token,"COMMITTED");mutationCoreState(f,expected,root,data,file,sha,mtime,"item-core-unassign");
            picker=client.picker(client.rootItem());require(client.strField(picker,"rootHandle")==null,"no root no-op");
            token=client.prepared(client.group(picker,2,cName),null,cName,true,false);
            client.finish(token,"COMMITTED");mutationCoreState(f,expected,empty,data,file,sha,mtime,"item-core-assign");
            member=client.memberItem(2,cName,"CP disposable UI 2");
            picker=client.picker(member);token=client.prepared(client.group(picker,0,aName),cName,aName,false,false);
            client.finish(token,"COMMITTED");mutationCoreState(f,expected,original,data,file,sha,mtime,"item-core-return");
            client.memberItem(0,aName,"CP disposable UI 1","CP disposable UI 2");
        }finally{client.close();}
        // Scoped teardown only after all transactions settled, same isolated
        // fixture discipline as the existing gates; no production deletion action.
        f.cleanup();f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"exact item cleanup groups");
            for(Map.Entry<Integer,List<String>> g:expected.entrySet())f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",g.getKey(),g.getValue().get(0),g.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"item group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact item fixture teardown");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_MEMBERSHIP_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }
    private void groupMutationArt(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        String longName=new String(new char[161]).replace('\0','x');
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(MUTATION_SAME,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(MUTATION_SAME,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList("CP empty mutation",""));
        expected.put(MUTATION_LONG,Arrays.asList(longName,""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-mutation-core-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original path normalization");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> group:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class)
                    .newInstance(group.getKey(),group.getValue().get(0),group.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==group.getKey(),"native group fixture insert");
            }
            return null;
        });
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),unassigned=Arrays.asList(0,0,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);mutationCoreState(f,expected,original,data,file,sha,mtime,"seed");
        MutationArtClient client=new MutationArtClient(ctx);
        try{
            List<?> page=client.page();require(page.size()==4&&client.field(page.get(0),"title").equals(client.field(page.get(1),"title"))&&
                !client.handle(page,0).equals(client.handle(page,1)),"duplicate name distinct handles");
            client.reject(client.prepare,"850001",client.delete,null);
            client.reject(client.prepare,client.field(page.get(0),"displayKey"),client.delete,null);
            client.reject(client.prepare,client.handle(page,0),client.rename," ");
            client.prepare(client.handle(page,3),client.delete,null,"UNSUPPORTED",0,null);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"long-rejected");
            page=client.page();
            String oldHandle=client.handle(page,0),token=client.prepare(oldHandle,client.rename,MUTATION_RENAMED,"PREPARED",2,MUTATION_SAME);
            client.reject(client.confirm,oldHandle);
            client.cancel(token);client.reject(client.confirm,token);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"cancel");
            page=client.page();client.reject(client.prepare,oldHandle,client.delete,null);
            token=client.prepare(client.handle(page,0),client.rename,MUTATION_RENAMED,"PREPARED",2,MUTATION_SAME);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"prepared-no-write");
            client.confirm(token,"COMMITTED");client.reject(client.confirm,token);
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"rename");
            page=client.page();token=client.prepare(client.handle(page,0),client.delete,null,"PREPARED",2,MUTATION_RENAMED);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","changed image",MUTATION_A,MUTATION_IMAGE);return null;});
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,"changed image"));
            client.confirm(token,"STALE");mutationCoreState(f,expected,original,data,file,sha,mtime,"stale-image");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?",MUTATION_IMAGE,MUTATION_A,"changed image");return null;});
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
            page=client.page();token=client.prepare(client.handle(page,0),client.delete,null,"PREPARED",2,MUTATION_RENAMED);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE CinemanaDownloadItem SET collectionID = ? WHERE id = ? AND downloadTaskId = ? AND collectionID = 0",MUTATION_A,f.id(4),f.task(4));return null;});
            client.confirm(token,"STALE");
            mutationCoreState(f,expected,Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,MUTATION_A),data,file,sha,mtime,"stale-members");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE CinemanaDownloadItem SET collectionID = 0 WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(4),f.task(4),MUTATION_A);return null;});
            // 65 actual members: refuse before any group action; remove only the
            // explicit bound-test keys in this disposable fixture afterwards.
            f.transaction(f.ar,()->{
                for(int i=0;i<63;i++){
                    Object e=f.item.getConstructor().newInstance();
                    f.item.getField("id").set(e,f.id(1000+i));f.item.getField("title").set(e,"CP bound-only fixture");
                    f.item.getField("downloadTaskId").setInt(e,f.task(1000+i));f.item.getField("collectionID").setInt(e,MUTATION_A);
                    f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");
                    ((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
                }return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==67,"actual 65 member fixture");
            page=client.page();client.prepare(client.handle(page,0),client.delete,null,"UNSUPPORTED",0,null);
            require(f.count(f.ar,"CinemanaDownloadItem")==67&&expected.equals(mutationCoreGroups(f)),"bound rejection did not mutate");
            f.transaction(f.ar,()->{for(int i=0;i<63;i++)f.delete(f.ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(1000+i),f.task(1000+i),MUTATION_A);return null;});
            mutationCoreState(f,expected,original,data,file,sha,mtime,"bound-rejected");
            page=client.page();token=client.prepare(client.handle(page,0),client.delete,null,"PREPARED",2,MUTATION_RENAMED);
            client.close();client.open();client.reject(client.confirm,token);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"retired-confirmation");
            page=client.page();token=client.prepare(client.handle(page,0),client.delete,null,"PREPARED",2,MUTATION_RENAMED);
            client.confirm(token,"COMMITTED");client.reject(client.confirm,token);
            expected.remove(MUTATION_A);mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"delete");
            page=client.page();require(page.size()==3&&MUTATION_SAME.equals(client.field(page.get(0),"title")),"surviving duplicate");
            token=client.prepare(client.handle(page,1),client.delete,null,"PREPARED",0,"CP empty mutation");
            client.confirm(token,"COMMITTED");expected.remove(MUTATION_EMPTY);
            mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"empty-delete");
        }finally{client.close();}
        // Only after all checks and settled exact lease. On failure discard the
        // fresh test emulator; never guess cleanup after an ambiguous command.
        f.cleanup();
        f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"scoped group cleanup");
            for(Map.Entry<Integer,List<String>> group:expected.entrySet())
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",group.getKey(),group.getValue().get(0),group.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact fixture cleanup");
        Log.i(TAG,"CP_REAL_OWNER_MUTATION_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }

    // A separate actual Messenger probe. Same-signed instrumentation uses
    // the app's existing non-exported service; no production diagnostic hook.
    private final class MutationWire implements AutoCloseable{
        final Context app;
        final HandlerThread thread=new HandlerThread("cp-mutation-ipc-test");
        final java.util.concurrent.BlockingQueue<CreateReply> replies=new java.util.concurrent.ArrayBlockingQueue<>(32),foreignReplies=new java.util.concurrent.ArrayBlockingQueue<>(8);
        final Messenger inbox,foreign;
        final java.util.concurrent.CompletableFuture<IBinder> binder=new java.util.concurrent.CompletableFuture<>();
        final ServiceConnection connection=new ServiceConnection(){
            public void onServiceConnected(ComponentName c,IBinder b){binder.complete(b);}
            public void onServiceDisconnected(ComponentName c){binder.completeExceptionally(new IllegalStateException("owner disconnected"));}
        };
        Messenger remote;boolean bound;long generation;int serial;
        final boolean itemMode;
        MutationWire(Context ctx)throws Exception{this(ctx,false);}
        MutationWire(Context ctx,boolean itemMode)throws Exception{
            this.itemMode=itemMode;
            app=ctx.getApplicationContext();thread.start();
            inbox=new Messenger(new Handler(thread.getLooper(),m->{require(replies.offer(new CreateReply(m)),"bounded mutation inbox");return true;}));
            foreign=new Messenger(new Handler(thread.getLooper(),m->{require(foreignReplies.offer(new CreateReply(m)),"bounded foreign inbox");return true;}));
            try{
                bound=app.bindService(new Intent().setClassName(PKG,"cp.realowner.RealOwnerService"),connection,Context.BIND_AUTO_CREATE);
                require(bound,"private mutation service bind");
                remote=new Messenger(binder.get(12,java.util.concurrent.TimeUnit.SECONDS));attach();
            }catch(Exception|Error e){try{close();}catch(Exception suppressed){e.addSuppressed(suppressed);}throw e;}
        }
        Bundle meta(){return createEnvelope(generation);}
        Bundle selection(String handle,String action,String name){
            Bundle b=meta();b.putString("selectionHandle",handle);b.putString("action",action);
            if(name!=null)b.putString("name",name);return b;
        }
        Bundle decision(String token){Bundle b=meta();b.putString("token",token);return b;}
        void send(int what,int s,int nav,Bundle b)throws Exception{sendCreateProbe(remote,inbox,what,s,nav,b);}
        CreateReply take(int what,int s)throws Exception{
            CreateReply r=takeCreateReply(replies,what,s);require(r.nav==0,"no reply navigation");
            return r;
        }
        void metaReply(CreateReply r,boolean status)throws Exception{
            checkCreateMeta(r,generation,status);
            require(r.data.get("generation") instanceof Long&&r.data.get("ownerPid") instanceof Integer,"typed mutation reply");
            if(status)require(r.data.get("status") instanceof String,"typed result status");
        }
        void attach()throws Exception{
            long old=generation;
            if(old>0)send(3,0,0,meta());
            send(itemMode?22:1,0,0,null);CreateReply r=take(itemMode?34:4,0);generation=r.data.getLong("generation");
            require(generation>old,"fresh owner generation");metaReply(r,false);serial=0;
        }
        void reject(int what,int nav,Bundle b)throws Exception{
            int s=++serial;send(what,s,nav,b);metaReply(take(6,s),false);
        }
        Bundle page(Map<Integer,List<String>> expected)throws Exception{
            int s=++serial;send(7,s,1,meta());CreateReply r=take(8,s);Bundle b=r.data;
            require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","titles","displayKeys","selectionHandles")))&&
                b.get("generation") instanceof Long&&b.get("ownerPid") instanceof Integer&&b.getLong("generation")==generation&&
                b.getInt("ownerPid")==android.os.Process.myPid()&&"OBSERVED".equals(b.getString("status"))&&b.get("more") instanceof Boolean&&!b.getBoolean("more"),"exact mutation group page");
            String[] names=b.getStringArray("titles"),keys=b.getStringArray("displayKeys"),handles=b.getStringArray("selectionHandles");
            require(names!=null&&keys!=null&&handles!=null&&names.length==expected.size()&&keys.length==names.length&&handles.length==names.length,"group page count");
            Set<String> uniqueKeys=new HashSet<>(),uniqueHandles=new HashSet<>();int i=0;
            for(List<String> row:expected.values()){
                String name=row.get(0);
                require(name.substring(0,Math.min(160,name.length())).equals(names[i])&&keys[i]!=null&&keys[i].matches("[0-9a-f]{64}")&&uniqueKeys.add(keys[i])&&
                    handles[i]!=null&&handles[i].matches("m:[0-9a-f]{64}")&&uniqueHandles.add(handles[i]),"exact group page order/handles");
                i++;
            }
            return b;
        }
        String handle(Bundle page,int index){return page.getStringArray("selectionHandles")[index];}
        String prepare(String handle,String action,String name,String status,String title,int members,boolean replay)throws Exception{
            int s=++serial;Bundle b=selection(handle,action,name);
            send(16,s,0,b);if(replay)send(16,s,0,b);
            CreateReply r=take(17,s);Bundle out=r.data;
            require(status.equals(out.getString("status")),"prepare IPC status");
            if(!"PREPARED".equals(status)){metaReply(r,true);return null;}
            Set<String> fields=new HashSet<>(Arrays.asList("generation","ownerPid","status","token","action","title","memberCount"));
            if("RENAME".equals(action))fields.add("name");
            require(out.keySet().equals(fields)&&out.get("generation") instanceof Long&&out.get("ownerPid") instanceof Integer&&
                out.getLong("generation")==generation&&out.getInt("ownerPid")==android.os.Process.myPid()&&
                action.equals(out.get("action"))&&title.equals(out.get("title"))&&Objects.equals(name,out.get("name"))&&
                out.get("memberCount") instanceof Integer&&out.getInt("memberCount")==members,"exact bounded preparation envelope");
            String token=out.getString("token");
            require(token!=null&&token.matches("g:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"),"opaque single confirmation");
            return token;
        }
        void confirm(String token,String status,boolean replay)throws Exception{
            int s=++serial;Bundle b=decision(token);
            send(18,s,0,b);if(replay)send(18,s,0,b);
            CreateReply r=take(19,s);metaReply(r,true);require(status.equals(r.data.getString("status")),"actual confirm status");
        }
        void cancel(String token,boolean replay)throws Exception{
            int s=++serial;Bundle b=decision(token);send(20,s,0,b);if(replay)send(20,s,0,b);
            metaReply(take(21,s),false);
        }
        void noExtraReplies()throws Exception{
            require(replies.poll(300,java.util.concurrent.TimeUnit.MILLISECONDS)==null&&foreignReplies.poll(100,java.util.concurrent.TimeUnit.MILLISECONDS)==null,"no retired/replayed/foreign reply");
        }
        @Override public void close()throws Exception{
            try{if(remote!=null&&generation>0)send(3,0,0,meta());}
            finally{generation=0;if(bound){app.unbindService(connection);bound=false;}thread.quitSafely();}
        }
    }
    // Actual private Messenger transport, not direct calls to the owner core.
    // This populated fixture probe runs in the signed main instrumentation;
    // the separate empty probe exercises the real :nativeui process boundary.
    private final class ItemWire implements AutoCloseable{
        final MutationWire wire;
        final String[] names={"CP membership source","CP membership destination","CP membership empty"};
        ItemWire(Context ctx)throws Exception{wire=new MutationWire(ctx,true);}
        Bundle meta(){return wire.meta();}
        Bundle capability(String field,String value){Bundle b=meta();b.putString(field,value);return b;}
        void reject(int what,int nav,Bundle data)throws Exception{wire.reject(what,nav,data);}
        Bundle page(int what,int reply,int nav,Bundle request)throws Exception{
            int s=++wire.serial;wire.send(what,s,nav,request);
            CreateReply r=wire.take(reply,s);Bundle b=r.data;
            require(b.get("generation") instanceof Long&&b.getLong("generation")==wire.generation&&
                b.get("ownerPid") instanceof Integer&&b.getInt("ownerPid")==android.os.Process.myPid()&&
                "OBSERVED".equals(b.get("status"))&&b.get("more") instanceof Boolean&&!b.getBoolean("more"),"exact observed item IPC page");
            return b;
        }
        String item(Bundle b,String... expected){
            require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys","itemHandles"))),"exact item page fields");
            String[] titles=b.getStringArray("titles"),keys=b.getStringArray("displayKeys"),handles=b.getStringArray("itemHandles");
            int[] indices=b.getIntArray("indices");long[] progress=b.getLongArray("progress"),total=b.getLongArray("total");
            String[] states=b.getStringArray("states"),observations=b.getStringArray("observations");
            require(titles!=null&&Arrays.equals(titles,expected)&&keys!=null&&handles!=null&&indices!=null&&progress!=null&&total!=null&&states!=null&&observations!=null&&
                keys.length==titles.length&&handles.length==titles.length&&indices.length==titles.length&&progress.length==titles.length&&total.length==titles.length&&states.length==titles.length&&observations.length==titles.length,"exact item page arrays");
            String result=null;Set<String> unique=new HashSet<>();
            for(int i=0;i<titles.length;i++){
                require(keys[i]!=null&&keys[i].matches("[0-9a-f]{64}")&&unique.add(keys[i]),"opaque unique display key");
                if("CP disposable UI 2".equals(titles[i])){
                    require("COMPLETED".equals(states[i])&&"OBSERVED".equals(observations[i])&&handles[i]!=null&&handles[i].matches("u:[0-9a-f-]{36}"),"completed item capability");
                    result=handles[i];
                }else require("".equals(handles[i]),"noncompleted has no capability");
            }
            require(result!=null,"item not visible");
            return result;
        }
        Bundle rootPage()throws Exception{return page(2,5,1,meta());}
        String rootItem()throws Exception{return item(rootPage(),"CP disposable UI 1","CP disposable UI 2","CP disposable UI 3","CP disposable UI 4");}
        Bundle picker(String h)throws Exception{return destinationPage(page(23,25,0,capability("itemHandle",h)));}
        Bundle destinationPage(Bundle b){
            require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","titles","displayKeys","destinationHandles","rootHandle"))),"exact picker-only fields");
            String[] titles=b.getStringArray("titles"),keys=b.getStringArray("displayKeys"),handles=b.getStringArray("destinationHandles");
            require(Arrays.equals(titles,names)&&keys!=null&&keys.length==3&&handles!=null&&handles.length==3,"exact destination arrays");
            Set<String> ks=new HashSet<>(),hs=new HashSet<>();
            for(int i=0;i<3;i++)require(keys[i]!=null&&keys[i].matches("[0-9a-f]{64}")&&ks.add(keys[i])&&
                handles[i]!=null&&handles[i].matches("m:[0-9a-f]{64}")&&hs.add(handles[i]),"opaque distinct destination handles");
            String root=b.getString("rootHandle");
            require(root==null||root.matches("r:[0-9a-f-]{36}"),"explicit root capability");
            return b;
        }
        String destination(Bundle b,int i){return b.getStringArray("destinationHandles")[i];}
        Bundle refresh()throws Exception{return destinationPage(page(24,25,3,meta()));}
        void leave()throws Exception{
            int s=++wire.serial;wire.send(26,s,0,meta());wire.metaReply(wire.take(27,s),false);
        }
        void racingBack(String h)throws Exception{
            int opening=++wire.serial;wire.send(23,opening,0,capability("itemHandle",h));
            int back=++wire.serial;wire.send(26,back,0,meta());
            CreateReply r=wire.replies.poll(12,java.util.concurrent.TimeUnit.SECONDS);
            require(r!=null&&r.uid==android.os.Process.myUid()&&r.nav==0,"destination Back reply");
            // A page already delivered before Back admission is legal. No page
            // may follow the Back ACK. JVM separately proves queued retirement.
            boolean pageFirst=r.what==25&&r.serial==opening;
            if(pageFirst){
                require(r.data.getLong("generation")==wire.generation&&r.data.getInt("ownerPid")==android.os.Process.myPid()&&"OBSERVED".equals(r.data.get("status")),"destination race page");
                destinationPage(r.data);r=wire.take(27,back);
            }
            require(r.what==27&&r.serial==back,"destination Back ACK");
            wire.metaReply(r,false);wire.noExtraReplies();
            Log.i(TAG,"CP_REAL_OWNER_ITEM_IPC_BACK_ORDER pageBeforeAck="+pageFirst);
        }
        String prepare(String h,String source,String dest,boolean sourceRoot,boolean destRoot)throws Exception{
            int s=++wire.serial;Bundle b=capability("destinationHandle",h);
            wire.send(28,s,0,b);wire.send(28,s,0,b);CreateReply r=wire.take(29,s);Bundle out=r.data;
            require(out.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","token","title","sourceTitle","destinationTitle","sourceRoot","destinationRoot")))&&
                out.get("generation") instanceof Long&&out.getLong("generation")==wire.generation&&out.get("ownerPid") instanceof Integer&&out.getInt("ownerPid")==android.os.Process.myPid()&&
                "PREPARED".equals(out.get("status"))&&"CP disposable UI 2".equals(out.get("title"))&&Objects.equals(source,out.get("sourceTitle"))&&Objects.equals(dest,out.get("destinationTitle"))&&
                out.get("sourceRoot") instanceof Boolean&&out.getBoolean("sourceRoot")==sourceRoot&&out.get("destinationRoot") instanceof Boolean&&out.getBoolean("destinationRoot")==destRoot,"exact item confirmation payload");
            String token=out.getString("token");require(token!=null&&token.matches("i:[0-9a-f-]{36}"),"distinct item token");
            return token;
        }
        void confirm(String token,String status)throws Exception{
            int s=++wire.serial;Bundle b=capability("token",token);wire.send(30,s,0,b);wire.send(30,s,0,b);
            CreateReply r=wire.take(31,s);wire.metaReply(r,true);require(status.equals(r.data.get("status")),"exact item settlement");
        }
        void cancel(String token)throws Exception{
            int s=++wire.serial;Bundle b=capability("token",token);wire.send(32,s,0,b);wire.send(32,s,0,b);
            wire.metaReply(wire.take(33,s),false);
        }
        String member(int i,Map<Integer,List<String>> groups,String... titles)throws Exception{
            Bundle group=wire.page(groups);
            return item(page(11,13,0,capability("selectionHandle",wire.handle(group,i))),titles);
        }
        @Override public void close()throws Exception{wire.close();}
    }
    private void itemMembershipIpc(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        final String aName="CP membership source",bName="CP membership destination",cName="CP membership empty";
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(aName,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList(cName,""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-item-ipc-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact item fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original normalized path");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> g:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group fixture");
            }return null;});
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),moved=Arrays.asList(MUTATION_A,MUTATION_B,MUTATION_B,0),
            root=Arrays.asList(MUTATION_A,0,MUTATION_B,0),empty=Arrays.asList(MUTATION_A,MUTATION_EMPTY,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-seed");
        try(ItemWire client=new ItemWire(ctx)){
            final String fake="u:00000000-0000-0000-0000-000000000001";
            client.reject(23,0,client.capability("itemHandle",fake)); // no observed page
            Bundle page=client.rootPage();
            String old=client.item(page,"CP disposable UI 1","CP disposable UI 2","CP disposable UI 3","CP disposable UI 4");
            client.reject(23,0,client.capability("itemHandle",f.id(2)));
            client.reject(23,0,client.capability("itemHandle",page.getStringArray("displayKeys")[1]));
            String current=client.rootItem();client.reject(23,0,client.capability("itemHandle",old));
            Bundle picker=client.picker(current);String oldDest=client.destination(picker,1),oldRoot=picker.getString("rootHandle");
            require(oldRoot!=null,"root option");
            picker=client.refresh();
            client.reject(28,0,client.capability("destinationHandle",oldDest));
            client.reject(28,0,client.capability("destinationHandle",oldRoot));
            client.reject(28,0,client.capability("destinationHandle","850002"));
            client.reject(28,0,client.capability("destinationHandle",client.destination(picker,0))); // no-op
            client.reject(11,0,client.capability("selectionHandle",client.destination(picker,1)));
            Bundle injection=client.capability("destinationHandle",client.destination(picker,1));injection.putInt("groupId",MUTATION_B);
            client.reject(28,0,injection);
            client.leave();client.reject(28,0,client.capability("destinationHandle",client.destination(picker,1)));
            client.racingBack(client.rootItem());
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-picker-back");
            picker=client.picker(client.rootItem());
            String token=client.prepare(client.destination(picker,1),aName,bName,false,false);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-prepared");
            client.reject(18,0,client.capability("token",token)); // item token never confirms group mutation
            client.cancel(token);client.reject(30,0,client.capability("token",token));
            client.wire.noExtraReplies();
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-cancel");
            picker=client.picker(client.rootItem());token=client.prepare(client.destination(picker,1),aName,bName,false,false);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","item stale image",MUTATION_B,"B fixture");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"item stale image"));
            client.confirm(token,"STALE");client.reject(30,0,client.capability("token",token));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-stale");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","B fixture",MUTATION_B,"item stale image");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
            picker=client.picker(client.rootItem());token=client.prepare(client.destination(picker,1),aName,bName,false,false);
            client.wire.attach();client.reject(30,0,client.capability("token",token));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-retired");
            picker=client.picker(client.rootItem());token=client.prepare(client.destination(picker,1),aName,bName,false,false);
            // A different Messenger on the same UID cannot settle the active lease.
            sendCreateProbe(client.wire.remote,client.wire.foreign,30,client.wire.serial+1,0,client.capability("token",token));
            client.wire.noExtraReplies();
            client.confirm(token,"COMMITTED");client.reject(30,0,client.capability("token",token));
            client.wire.noExtraReplies();
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ipc-move");
            String member=client.member(1,expected,"CP disposable UI 2","CP disposable UI 3");
            picker=client.picker(member);token=client.prepare(picker.getString("rootHandle"),bName,null,false,true);
            client.confirm(token,"COMMITTED");
            mutationCoreState(f,expected,root,data,file,sha,mtime,"item-ipc-unassign");
            picker=client.picker(client.rootItem());require(picker.getString("rootHandle")==null,"no root no-op");
            token=client.prepare(client.destination(picker,2),null,cName,true,false);
            client.confirm(token,"COMMITTED");
            mutationCoreState(f,expected,empty,data,file,sha,mtime,"item-ipc-assign");
            member=client.member(2,expected,"CP disposable UI 2");
            picker=client.picker(member);token=client.prepare(client.destination(picker,0),cName,aName,false,false);
            client.confirm(token,"COMMITTED");
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ipc-return");
            client.member(0,expected,"CP disposable UI 1","CP disposable UI 2");
            client.wire.noExtraReplies();
        }
        // Scoped teardown only after all transactions settled, same isolated
        // fixture discipline as the existing gates; no production deletion action.
        f.cleanup();f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"exact item cleanup groups");
            for(Map.Entry<Integer,List<String>> g:expected.entrySet())f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",g.getKey(),g.getValue().get(0),g.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"item group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact item fixture teardown");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_IPC_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }
    private static final String ITEM_UI_ACTION="نقل العنصر بين المجموعات";
    private static final String ITEM_UI_ROOT="إزالة من المجموعة (دون مجموعة)";
    private void itemUiCapture(String label,String expected)throws Exception{
        require(label.matches("[a-z0-9-]+"),"fixed item UI capture");
        find(expected,15000).recycle();SystemClock.sleep(350);find(expected,5000).recycle();
        shell("screencap -p /data/local/tmp/cp-owner-item-ui-"+label+".png");
    }
    private void itemUiOpen(boolean root)throws Exception{
        // A single exact eligible action, not a row ID or instrumentation call.
        memberUiCards(ITEM_UI_ACTION,1);
        clickEnabledText(ITEM_UI_ACTION);
        find("اختر المجموعة الوجهة",15000).recycle();
        find("CP disposable UI 2",15000).recycle();
        find("CP membership source",15000).recycle();find("CP membership destination",15000).recycle();find("CP membership empty",15000).recycle();
        if(root)find(ITEM_UI_ROOT,15000).recycle();
        else{
            AccessibilityNodeInfo tree=getUiAutomation().getRootInActiveWindow();
            require(tree!=null,"destination tree");
            try{AccessibilityNodeInfo forbidden=walk(tree,ITEM_UI_ROOT,0,new int[]{1024});
                if(forbidden!=null){forbidden.recycle();throw new AssertionError("root no-op exposed");}
            }finally{tree.recycle();}
        }
    }
    private void itemUiPrepare(String destination,String source,String dest,String label)throws Exception{
        clickEnabledText(destination);
        find("مراجعة نقل العنصر",15000).recycle();find("CP disposable UI 2",15000).recycle();
        find("من: "+source,15000).recycle();find("إلى: "+dest,15000).recycle();
        find("تتغير عضوية المجموعة فقط، دون حذف ملف التنزيل أو تغيير حالته.",15000).recycle();
        itemUiCapture(label,"مراجعة نقل العنصر");
    }
    private void itemUiResult(boolean group,String result)throws Exception{
        find(result,15000).recycle();
        find(group?"صفحة 1 · 3 مجموعة":"صفحة 1 · 4 عنصر",15000).recycle();
        requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
    }
    private void itemUiTitles(AccessibilityNodeInfo node,Set<String> found,int depth,int[] budget){
        if(node==null||depth>32||budget[0]--<=0)return;
        String value=str(node.getText());if(value.isEmpty())value=str(node.getContentDescription());
        Rect bounds=new Rect();node.getBoundsInScreen(bounds);
        if(PKG.equals(str(node.getPackageName()))&&node.isVisibleToUser()&&!bounds.isEmpty()&&value.startsWith("CP disposable UI "))found.add(value);
        for(int i=0;i<node.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null){try{itemUiTitles(child,found,depth+1,budget);}finally{child.recycle();}}
        }
    }
    private void itemUiGroupCard(String name,String label,int... expected)throws Exception{
        // Actual rendered group card navigation, not a database/member API query.
        Rect card=memberUiCards(name,1).get(0);memberUiClick(name,card,1);
        find("أعضاء المجموعة · قراءة محدودة",15000).recycle();find("صفحة 1 · "+expected.length+" عنصر",15000).recycle();
        find(name,15000).recycle();
        Set<String> wanted=new TreeSet<>();
        for(int n:expected){String title="CP disposable UI "+n;find(title,15000).recycle();wanted.add(title);}
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();Set<String> actual=new TreeSet<>();
        require(root!=null,"item destination member tree");
        try{itemUiTitles(root,actual,0,new int[]{1024});}finally{root.recycle();}
        require(wanted.equals(actual),"exact rendered destination members expected="+wanted+" actual="+actual);
        itemUiCapture(label,"أعضاء المجموعة · قراءة محدودة");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_UI_GROUP_CARD_PASS label="+label+" exactMembers="+actual);
    }
    private void itemMembershipUi(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        final String aName="CP membership source",bName="CP membership destination",cName="CP membership empty";
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(aName,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList(cName,""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-item-ui-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact item fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original normalized path");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> g:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group fixture");
            }return null;});
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),moved=Arrays.asList(MUTATION_A,MUTATION_B,MUTATION_B,0),
            root=Arrays.asList(MUTATION_A,0,MUTATION_B,0),empty=Arrays.asList(MUTATION_A,MUTATION_EMPTY,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-seed");
        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
        final String canceled="تم إلغاء نقل العنصر",committed="تم تغيير عضوية العنصر",stale="تغيرت العضوية أو الوجهة، لم يُنفذ النقل";
        try{
            ctx.startActivity(new Intent().setClassName(PKG,component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
            find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(component);
            itemUiCapture("items","CP disposable UI 2");
            itemUiOpen(true);itemUiCapture("picker","اختر المجموعة الوجهة");
            clickEnabledText("تحديث");find("اختر المجموعة الوجهة",15000).recycle();
            shell("input keyevent 4");itemUiResult(false,canceled);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-picker-back");
            itemUiOpen(true);itemUiPrepare(bName,aName,bName,"cancel-dialog");
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-prepared");
            clickEnabledText("إلغاء");itemUiResult(false,canceled);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-cancel");
            itemUiOpen(true);itemUiPrepare(bName,aName,bName,"back-dialog");
            shell("input keyevent 4");itemUiResult(false,canceled);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-back-cancel");
            itemUiOpen(true);itemUiPrepare(bName,aName,bName,"stale-dialog");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","item stale image",MUTATION_B,"B fixture");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"item stale image"));
            clickEnabledText("تأكيد نقل العنصر");itemUiResult(false,stale);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-stale");itemUiCapture("stale",stale);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","B fixture",MUTATION_B,"item stale image");return null;});
            expected.put(MUTATION_B,Arrays.asList(bName,"B fixture"));
            itemUiOpen(true);itemUiPrepare(bName,aName,bName,"move-dialog");
            clickEnabledText("تأكيد نقل العنصر");itemUiResult(false,committed);
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-move");
            clickEnabledText("المجموعات");find("صفحة 1 · 3 مجموعة",15000).recycle();
            itemUiGroupCard(bName,"destination-members",2,3);
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-destination");
            itemUiOpen(true);itemUiPrepare(ITEM_UI_ROOT,bName,"دون مجموعة","unassign-dialog");
            clickEnabledText("تأكيد نقل العنصر");itemUiResult(true,committed);
            mutationCoreState(f,expected,root,data,file,sha,mtime,"item-ui-unassign");
            itemUiGroupCard(bName,"destination-after-unassign",3);
            clickEnabledText("رجوع");find("صفحة 1 · 3 مجموعة",15000).recycle();
            clickEnabledText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();
            itemUiOpen(false);itemUiPrepare(cName,"دون مجموعة",cName,"assign-dialog");
            clickEnabledText("تأكيد نقل العنصر");itemUiResult(false,committed);
            mutationCoreState(f,expected,empty,data,file,sha,mtime,"item-ui-assign");
            clickEnabledText("المجموعات");find("صفحة 1 · 3 مجموعة",15000).recycle();
            itemUiGroupCard(cName,"assigned-members",2);
            mutationCoreState(f,expected,empty,data,file,sha,mtime,"item-ui-assigned-card");
            itemUiOpen(true);itemUiPrepare(aName,cName,aName,"return-dialog");
            clickEnabledText("تأكيد نقل العنصر");itemUiResult(true,committed);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-return");
            itemUiGroupCard(aName,"source-members",1,2);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-return-card");
            clickEnabledText("رجوع");find("صفحة 1 · 3 مجموعة",15000).recycle();
            String events=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            Map<String,Integer> counts=new TreeMap<>();
            for(String line:events.split("\\n")){
                if(line.contains("CP_OWNER_ITEM_BEGIN session=")){
                    String step=line.substring(line.lastIndexOf(" step=")+6).trim();
                    counts.put(step,counts.getOrDefault(step,0)+1);
                }
            }
            Map<String,Integer> wanted=new TreeMap<>();
            wanted.put("OPEN",8);wanted.put("REFRESH",1);wanted.put("BACK",1);wanted.put("PREPARE",7);wanted.put("CONFIRM",5);wanted.put("CANCEL",2);
            require(counts.equals(wanted),"exact actual item commands without replay "+counts);
            java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(events);
            String session=null;while(m.find())session=m.group(1);require(session!=null,"exact active item membership group session");
            clickEnabledText("إغلاق");
            String closed="CP_OWNER_GROUP_CLOSED session="+session;long limit=SystemClock.elapsedRealtime()+10000;String after="";
            do{after=shell("logcat -d -s CPOwnerAuto:I '*:S'");if(after.contains(closed))break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<limit);
            require(after.contains(closed),"item group session closed");long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
            after=shell("logcat -d -s CPOwnerAuto:I '*:S'");int stop=after.lastIndexOf(closed);
            require(stop>=0&&SystemClock.elapsedRealtime()-at>=11500&&
                !after.substring(stop).contains("CP_OWNER_ITEM_BEGIN session="+session+" ")&&
                !after.substring(stop).contains("CP_OWNER_GROUP_READ_BEGIN session="+session+" ")&&
                !after.substring(stop).contains("CP_OWNER_MEMBER_BEGIN session="+session+" "),"no item/group/member polling after close");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_UI_EXACT_CLOSE_PASS commands="+counts+" observedMs="+(SystemClock.elapsedRealtime()-at));
        }catch(Throwable failure){
            try{shell("screencap -p /data/local/tmp/cp-owner-item-ui-failure.png");diagnose();}catch(Throwable ignored){}
            throw failure;
        }
        // Scoped teardown only after all transactions settled, same isolated
        // fixture discipline as the existing gates; no production deletion action.
        f.cleanup();f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"exact item cleanup groups");
            for(Map.Entry<Integer,List<String>> g:expected.entrySet())f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",g.getKey(),g.getValue().get(0),g.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"item group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact item fixture teardown");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_UI_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }
    private void groupMutationIpc(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        String longName=new String(new char[161]).replace('\0','x');
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(MUTATION_SAME,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(MUTATION_SAME,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList("CP empty mutation",""));
        expected.put(MUTATION_LONG,Arrays.asList(longName,""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-mutation-ipc-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original path normalization");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> group:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class)
                    .newInstance(group.getKey(),group.getValue().get(0),group.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==group.getKey(),"native group fixture insert");
            }
            return null;
        });
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),unassigned=Arrays.asList(0,0,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-seed");
        MutationWire wire=new MutationWire(ctx);
        try{
            final String fake="m:"+String.join("",Collections.nCopies(64,"a"));
            wire.reject(16,0,wire.selection(fake,"DELETE",null)); // no observed page
            Bundle page=wire.page(expected);
            String handle=wire.handle(page,0);
            wire.reject(16,0,wire.selection("850001","DELETE",null));
            wire.reject(16,0,wire.selection(page.getStringArray("displayKeys")[0],"DELETE",null));
            wire.reject(16,0,wire.selection(handle,"RENAME"," "));
            wire.reject(16,0,wire.selection(handle,"DELETE","extra"));
            wire.reject(16,0,wire.selection(handle,"delete",null));
            wire.reject(16,1,wire.selection(handle,"DELETE",null));
            Bundle extra=wire.selection(handle,"DELETE",null);extra.putInt("id",MUTATION_A);wire.reject(16,0,extra);
            Bundle type=wire.selection(handle,"RENAME",MUTATION_RENAMED);type.putInt("name",123);wire.reject(16,0,type);
            wire.reject(18,0,wire.decision(handle));wire.reject(20,0,wire.decision(handle));
            Bundle wrongGen=wire.selection(handle,"DELETE",null);wrongGen.putLong("generation",wire.generation+1);
            wire.send(16,wire.serial+1,0,wrongGen);
            sendCreateProbe(wire.remote,wire.foreign,16,wire.serial+1,0,wire.selection(handle,"DELETE",null));
            // A valid ordered request is the barrier; foreign and wrong
            // generation requests must be silent, not consume a selection.
            String token=wire.prepare(handle,"RENAME",MUTATION_RENAMED,"PREPARED",MUTATION_SAME,2,true);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-negative-prepared");
            Bundle extraDecision=wire.decision(token);extraDecision.putString("name",MUTATION_RENAMED);wire.reject(18,0,extraDecision);
            Bundle badToken=wire.meta();badToken.putInt("token",1);wire.reject(20,0,badToken);
            int prepareSerial=wire.serial-2;
            wire.cancel(token,true);
            wire.reject(18,0,wire.decision(token));wire.reject(20,0,wire.decision(token));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-cancel");
            // Completed prepare/cancel replays are silently retired too.
            wire.send(16,prepareSerial,0,wire.selection(handle,"RENAME",MUTATION_RENAMED));
            page=wire.page(expected);wire.reject(16,0,wire.selection(handle,"DELETE",null));
            wire.prepare(wire.handle(page,3),"DELETE",null,"UNSUPPORTED",null,0,false);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-unsupported");
            page=wire.page(expected);
            token=wire.prepare(wire.handle(page,0),"RENAME",MUTATION_RENAMED,"PREPARED",MUTATION_SAME,2,false);
            wire.confirm(token,"COMMITTED",true);int committedSerial=wire.serial;
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-rename");
            wire.reject(7,3,wire.meta()); // admitted confirm invalidates old cursor
            wire.reject(18,0,wire.decision(token));
            page=wire.page(expected);wire.send(18,committedSerial,0,wire.decision(token));
            token=wire.prepare(wire.handle(page,0),"DELETE",null,"PREPARED",MUTATION_RENAMED,2,false);
            page=wire.page(expected);wire.reject(18,0,wire.decision(token)); // new page retires it
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-page-retired");
            token=wire.prepare(wire.handle(page,0),"DELETE",null,"PREPARED",MUTATION_RENAMED,2,false);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","changed image",MUTATION_A,MUTATION_IMAGE);return null;});
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,"changed image"));
            wire.confirm(token,"STALE",false);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-stale-image");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?",MUTATION_IMAGE,MUTATION_A,"changed image");return null;});
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
            page=wire.page(expected);token=wire.prepare(wire.handle(page,0),"DELETE",null,"PREPARED",MUTATION_RENAMED,2,false);
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE CinemanaDownloadItem SET collectionID = ? WHERE id = ? AND downloadTaskId = ? AND collectionID = 0",MUTATION_A,f.id(4),f.task(4));return null;});
            wire.confirm(token,"STALE",false);
            mutationCoreState(f,expected,Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,MUTATION_A),data,file,sha,mtime,"ipc-stale-members");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE CinemanaDownloadItem SET collectionID = 0 WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(4),f.task(4),MUTATION_A);return null;});
            page=wire.page(expected);token=wire.prepare(wire.handle(page,0),"DELETE",null,"PREPARED",MUTATION_RENAMED,2,false);
            Bundle retired=wire.decision(token);wire.attach();
            wire.send(18,1,0,retired); // retired generation cannot confirm
            wire.reject(18,0,wire.decision(token)); // same token in fresh lease cannot confirm
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ipc-generation-retired");
            page=wire.page(expected);token=wire.prepare(wire.handle(page,0),"DELETE",null,"PREPARED",MUTATION_RENAMED,2,true);
            wire.confirm(token,"COMMITTED",true);expected.remove(MUTATION_A);
            mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"ipc-delete");
            page=wire.page(expected);
            token=wire.prepare(wire.handle(page,1),"DELETE",null,"PREPARED","CP empty mutation",0,false);
            wire.confirm(token,"COMMITTED",true);expected.remove(MUTATION_EMPTY);
            mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"ipc-empty-delete");
            page=wire.page(expected);require(page.getStringArray("titles").length==2&&MUTATION_SAME.equals(page.getStringArray("titles")[0]),"same-name survivor");
            wire.noExtraReplies();
        }finally{wire.close();}
        // Only after all checks and settled exact lease. On failure discard the
        // fresh test emulator; never guess cleanup after an ambiguous command.
        f.cleanup();
        f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"scoped group cleanup");
            for(Map.Entry<Integer,List<String>> group:expected.entrySet())
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",group.getKey(),group.getValue().get(0),group.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact fixture cleanup");
        Log.i(TAG,"CP_REAL_OWNER_MUTATION_IPC_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }

    // Test APK only. No new diagnostic mutation provider is installed.
    // The actual private service is exercised with a same-UID Messenger;
    // the subsequent Compose test exercises the distinct :nativeui client.
    private static final class CreateReply {
        final int what,serial,uid,nav;final Bundle data;
        CreateReply(Message m){what=m.what;serial=m.arg1;nav=m.arg2;uid=m.sendingUid;data=new Bundle(m.getData());}
    }
    private CreateReply takeCreateReply(java.util.concurrent.BlockingQueue<CreateReply> q,int what,int serial)throws Exception{
        CreateReply r=q.poll(12,java.util.concurrent.TimeUnit.SECONDS);
        require(r!=null&&r.what==what&&r.serial==serial&&r.uid==android.os.Process.myUid(),
            "unexpected create IPC response expected="+what+"/"+serial+(r==null?" missing":" actual="+r.what+"/"+r.serial+" uid="+r.uid));
        return r;
    }
    private void sendCreateProbe(Messenger remote,Messenger inbox,int what,int serial,int move,Bundle data)throws Exception{
        Message m=Message.obtain(null,what,serial,move);m.replyTo=inbox;if(data!=null)m.setData(data);remote.send(m);
    }
    private Bundle createEnvelope(long generation){Bundle b=new Bundle();b.putLong("generation",generation);return b;}
    private Bundle createPayload(long generation,String name){Bundle b=createEnvelope(generation);b.putString("name",name);return b;}
    private void checkCreateMeta(CreateReply r,long g,boolean result){
        Set<String> fields=new HashSet<>(Arrays.asList("generation","ownerPid"));if(result)fields.add("status");
        require(r.data.keySet().equals(fields)&&r.data.getLong("generation")==g&&r.data.getInt("ownerPid")==android.os.Process.myPid(),"create IPC result envelope");
    }
    private void checkCreateGroups(CreateReply r,long g,String name,int count){
        require(r.data.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","titles","displayKeys","selectionHandles")))&&
            r.data.getLong("generation")==g&&r.data.getInt("ownerPid")==android.os.Process.myPid()&&"OBSERVED".equals(r.data.getString("status"))&&!r.data.getBoolean("more"),"create group read envelope");
        String[] titles=r.data.getStringArray("titles"),keys=r.data.getStringArray("displayKeys");
        String[] handles=r.data.getStringArray("selectionHandles");
        require(titles!=null&&keys!=null&&handles!=null&&titles.length==count&&keys.length==count&&handles.length==count,"create group read size");
        Set<String> distinct=new HashSet<>(),selections=new HashSet<>();
        for(int i=0;i<count;i++)require(name.equals(titles[i])&&keys[i]!=null&&keys[i].matches("[a-f0-9]{64}")&&distinct.add(keys[i])&&
            handles[i]!=null&&handles[i].matches("m:[a-f0-9]{64}")&&selections.add(handles[i]),"exact created group title/key/selection");
    }
    private void groupCreateIpc(Context ctx)throws Exception{
        final String name="CP create IPC fixture";
        UiFixture f=new UiFixture(ctx);require(createCoreRows(f,name).isEmpty(),"refuse preexisting IPC groups");
        Context app=ctx.getApplicationContext();
        HandlerThread thread=new HandlerThread("cp-create-gate-inbox");thread.start();
        java.util.concurrent.BlockingQueue<CreateReply> q=new java.util.concurrent.ArrayBlockingQueue<>(16);
        Messenger inbox=new Messenger(new Handler(thread.getLooper(),msg->{q.offer(new CreateReply(msg));return true;}));
        java.util.concurrent.CompletableFuture<IBinder> boundService=new java.util.concurrent.CompletableFuture<>();
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName c,IBinder b){boundService.complete(b);}
            public void onServiceDisconnected(ComponentName c){boundService.completeExceptionally(new IllegalStateException("owner disconnected"));}
        };
        boolean bound=false,settled=false;
        try{
            bound=app.bindService(new Intent().setClassName(PKG,"cp.realowner.RealOwnerService"),conn,Context.BIND_AUTO_CREATE);
            require(bound,"bind original private create service");
            Messenger remote=new Messenger(boundService.get(12,java.util.concurrent.TimeUnit.SECONDS));
            sendCreateProbe(remote,inbox,1,0,0,null);
            CreateReply a=takeCreateReply(q,4,0);long g=a.data.getLong("generation");
            require(g>0,"positive owner generation");checkCreateMeta(a,g,false);
            sendCreateProbe(remote,inbox,9,1,0,createPayload(g,name));checkCreateMeta(takeCreateReply(q,6,1),g,false);
            sendCreateProbe(remote,inbox,7,2,1,createEnvelope(g));checkCreateGroups(takeCreateReply(q,8,2),g,name,0);
            sendCreateProbe(remote,inbox,9,3,0,createPayload(g,"   "));checkCreateMeta(takeCreateReply(q,6,3),g,false);
            Bundle extra=createPayload(g,name);extra.putString("displayKey",String.join("",Collections.nCopies(64,"a")));
            sendCreateProbe(remote,inbox,9,4,0,extra);checkCreateMeta(takeCreateReply(q,6,4),g,false);
            Bundle wrong=createEnvelope(g);wrong.putInt("name",123);
            sendCreateProbe(remote,inbox,9,5,0,wrong);checkCreateMeta(takeCreateReply(q,6,5),g,false);
            sendCreateProbe(remote,inbox,9,6,1,createPayload(g,name));checkCreateMeta(takeCreateReply(q,6,6),g,false);
            sendCreateProbe(remote,inbox,9,7,0,createPayload(g+1,name)); // stale/future generation ignored
            sendCreateProbe(remote,inbox,7,8,1,createEnvelope(g));checkCreateGroups(takeCreateReply(q,8,8),g,name,0);
            require(createCoreRows(f,name).isEmpty(),"negative create request wrote a row");
            // Exact replay of an admitted serial is ignored rather than
            // emitting a false rejection before the original commit result.
            sendCreateProbe(remote,inbox,9,9,0,createPayload(g,name));
            sendCreateProbe(remote,inbox,9,9,0,createPayload(g,name));
            CreateReply created=takeCreateReply(q,10,9);checkCreateMeta(created,g,true);
            require("COMMITTED".equals(created.data.getString("status")),"actual create IPC commit");
            sendCreateProbe(remote,inbox,7,10,3,createEnvelope(g));checkCreateMeta(takeCreateReply(q,6,10),g,false);
            sendCreateProbe(remote,inbox,7,11,1,createEnvelope(g));checkCreateGroups(takeCreateReply(q,8,11),g,name,1);
            List<Long> ids=createCoreRows(f,name);require(ids.size()==1,"exact one row for replayed serial");
            sendCreateProbe(remote,inbox,9,9,0,createPayload(g,name)); // completed replay ignored too
            sendCreateProbe(remote,inbox,3,0,0,createEnvelope(g));sendCreateProbe(remote,inbox,1,0,0,null);
            CreateReply next=takeCreateReply(q,4,0);long fresh=next.data.getLong("generation");require(fresh>g,"new lease");checkCreateMeta(next,fresh,false);
            sendCreateProbe(remote,inbox,9,1,0,createPayload(g,name)); // stale old lease ignored
            sendCreateProbe(remote,inbox,9,1,0,createPayload(fresh,name));checkCreateMeta(takeCreateReply(q,6,1),fresh,false);
            sendCreateProbe(remote,inbox,7,2,1,createEnvelope(fresh));checkCreateGroups(takeCreateReply(q,8,2),fresh,name,1);
            require(ids.equals(createCoreRows(f,name)),"stale or replayed write");
            sendCreateProbe(remote,inbox,3,0,0,createEnvelope(fresh));
            require(q.poll(300,java.util.concurrent.TimeUnit.MILLISECONDS)==null,"unexpected replay reply");
            settled=true;
        }finally{
            if(bound)app.unbindService(conn);thread.quitSafely();
            // If a write timed out, preserve the disposable fixture rather
            // than racing its possibly still-running owner transaction.
            if(settled)f.transaction(f.ar,()->{
                for(long id:createCoreRows(f,name))f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,name,"");
                require(createCoreRows(f,name).isEmpty(),"IPC group cleanup");return null;
            });
        }
        require(settled&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"IPC fixture cleanup");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_IPC_PASS exactPayload=verified replay=verified stale=verified firstRequired=verified commit=verified cleanup=verified");
    }
    // Same-UID Messenger contract on the actual signed original owner. These
    // exact synthetic rows are committed only on the disposable offline emulator.
    private Bundle memberPayload(long generation,String handle){
        Bundle b=createEnvelope(generation);b.putString("selectionHandle",handle);return b;
    }
    private String[] checkMemberIpcGroups(CreateReply r,long g){
        Bundle b=r.data;
        require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","titles","displayKeys","selectionHandles")))&&
            b.getLong("generation")==g&&b.getInt("ownerPid")==android.os.Process.myPid()&&
            "OBSERVED".equals(b.getString("status"))&&!b.getBoolean("more"),"member IPC group envelope");
        String[] names=b.getStringArray("titles"),keys=b.getStringArray("displayKeys"),handles=b.getStringArray("selectionHandles");
        require(names!=null&&keys!=null&&handles!=null&&names.length==3&&keys.length==3&&handles.length==3&&
            "CP IPC member duplicate".equals(names[0])&&names[0].equals(names[1])&&"CP IPC member empty".equals(names[2]),"exact member IPC cards");
        Set<String> seen=new HashSet<>(),selected=new HashSet<>();
        for(int i=0;i<3;i++)require(keys[i]!=null&&keys[i].matches("[0-9a-f]{64}")&&seen.add(keys[i])&&
            handles[i]!=null&&handles[i].matches("m:[0-9a-f]{64}")&&selected.add(handles[i]),"distinct scoped selection");
        return handles;
    }
    private String[] checkMemberIpcPage(CreateReply r,long g,int first,int count,boolean more){
        Bundle b=r.data;
        require(b.keySet().equals(new HashSet<>(Arrays.asList("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")))&&
            b.getLong("generation")==g&&b.getInt("ownerPid")==android.os.Process.myPid()&&"OBSERVED".equals(b.getString("status"))&&b.getBoolean("more")==more,
            "exact member IPC page envelope");
        int[] indices=b.getIntArray("indices");long[] progress=b.getLongArray("progress"),total=b.getLongArray("total");
        String[] states=b.getStringArray("states"),obs=b.getStringArray("observations"),titles=b.getStringArray("titles"),keys=b.getStringArray("displayKeys");
        require(indices!=null&&progress!=null&&total!=null&&states!=null&&obs!=null&&titles!=null&&keys!=null&&
            indices.length==count&&progress.length==count&&total.length==count&&states.length==count&&obs.length==count&&titles.length==count&&keys.length==count,
            "exact bounded IPC member arrays");
        Set<String> seen=new HashSet<>();
        for(int i=0;i<count;i++)require(indices[i]==i&&progress[i]==-1&&total[i]==-1&&"UNKNOWN".equals(states[i])&&
            "NO_TRANSPORT_ROW".equals(obs[i])&&("CP IPC member "+(first+i)).equals(titles[i])&&
            keys[i]!=null&&keys[i].matches("[0-9a-f]{64}")&&seen.add(keys[i]),"member IPC exact row "+(first+i));
        return keys;
    }
    private String memberIpcDataset(UiFixture f,boolean seeded)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        for(String sql:new String[]{"SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",
                "SELECT id,downloadTaskId,collectionID,title FROM CinemanaDownloadItem ORDER BY id LIMIT 29"}){
            boolean groups=sql.contains("DownloadsCollectionItem");
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
                require(c.getCount()==(seeded?(groups?3:28):0),"member IPC fixture exact count");
                int n=0;
                while(c.moveToNext()){
                    n++;
                    if(groups)require(c.getInt(0)==820000+n&&(n==3?"CP IPC member empty":"CP IPC member duplicate").equals(c.getString(1))&&"".equals(c.getString(2)),"foreign or changed IPC group");
                    else require(f.id(n).equals(c.getString(0))&&c.getInt(1)==0&&c.getInt(2)==(n<=26?820001:n==27?820002:0)&&
                        ("CP IPC member "+n).equals(c.getString(3)),"foreign or changed IPC member");
                    for(int i=0;i<c.getColumnCount();i++){
                        require(!c.isNull(i),"null fixture binding");
                        byte[] bytes=c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());md.update(bytes);
                    }
                }
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        require(f.count(f.tr,"Downloads")==0,"member IPC no transfer rows");
        StringBuilder hex=new StringBuilder();for(byte v:md.digest())hex.append(String.format(Locale.ROOT,"%02x",v&255));
        return hex.toString();
    }
    private void groupMembersIpc(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);memberIpcDataset(f,false);
        f.transaction(f.ar,()->{
            memberIpcDataset(f,false);
            Class<?> entity=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
            for(int i=1;i<=3;i++){
                Object e=entity.getConstructor().newInstance();entity.getField("r").setInt(e,820000+i);
                entity.getField("s").set(e,i==3?"CP IPC member empty":"CP IPC member duplicate");entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==820000L+i,"original member IPC group insert");
            }
            for(int n=1;n<=28;n++){
                Object e=f.item.getConstructor().newInstance();
                f.item.getField("id").set(e,f.id(n));f.item.getField("title").set(e,"CP IPC member "+n);
                f.item.getField("downloadTaskId").setInt(e,0);f.item.getField("collectionID").setInt(e,n<=26?820001:n==27?820002:0);
                f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");
                ((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
            }
            memberIpcDataset(f,true);return null;
        });
        String seed=memberIpcDataset(f,true);
        Context app=ctx.getApplicationContext();
        HandlerThread thread=new HandlerThread("cp-member-gate-inbox");thread.start();
        java.util.concurrent.BlockingQueue<CreateReply> q=new java.util.concurrent.ArrayBlockingQueue<>(32);
        Messenger inbox=new Messenger(new Handler(thread.getLooper(),msg->{q.offer(new CreateReply(msg));return true;}));
        java.util.concurrent.CompletableFuture<IBinder> boundService=new java.util.concurrent.CompletableFuture<>();
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName c,IBinder b){boundService.complete(b);}
            public void onServiceDisconnected(ComponentName c){boundService.completeExceptionally(new IllegalStateException("owner disconnected"));}
        };
        boolean bound=false,settled=false;
        try{
            bound=app.bindService(new Intent().setClassName(PKG,"cp.realowner.RealOwnerService"),conn,Context.BIND_AUTO_CREATE);
            require(bound,"bind original private member service");
            Messenger remote=new Messenger(boundService.get(12,java.util.concurrent.TimeUnit.SECONDS));
            sendCreateProbe(remote,inbox,1,0,0,null);
            CreateReply a=takeCreateReply(q,4,0);long g=a.data.getLong("generation");require(g>0,"member generation");checkCreateMeta(a,g,false);
            sendCreateProbe(remote,inbox,11,1,0,memberPayload(g,"m:"+String.join("",Collections.nCopies(64,"a"))));checkCreateMeta(takeCreateReply(q,6,1),g,false);
            sendCreateProbe(remote,inbox,7,2,1,createEnvelope(g));
            CreateReply group=takeCreateReply(q,8,2);String[] old=checkMemberIpcGroups(group,g);
            String display=group.data.getStringArray("displayKeys")[0];
            Bundle extra=memberPayload(g,old[0]);extra.putInt("collectionID",820001);
            sendCreateProbe(remote,inbox,11,3,0,extra);checkCreateMeta(takeCreateReply(q,6,3),g,false);
            sendCreateProbe(remote,inbox,11,4,0,memberPayload(g,display));checkCreateMeta(takeCreateReply(q,6,4),g,false);
            sendCreateProbe(remote,inbox,11,5,0,memberPayload(g,"820001"));checkCreateMeta(takeCreateReply(q,6,5),g,false);
            Bundle wrong=createEnvelope(g);wrong.putInt("selectionHandle",820001);
            sendCreateProbe(remote,inbox,11,6,0,wrong);checkCreateMeta(takeCreateReply(q,6,6),g,false);
            sendCreateProbe(remote,inbox,11,7,0,memberPayload(g+1,old[0]));
            sendCreateProbe(remote,inbox,7,8,3,createEnvelope(g));
            String[] fresh=checkMemberIpcGroups(takeCreateReply(q,8,8),g);
            require(!old[0].equals(fresh[0])&&!old[1].equals(fresh[1]),"member handles rotated");
            sendCreateProbe(remote,inbox,11,9,0,memberPayload(g,old[0]));checkCreateMeta(takeCreateReply(q,6,9),g,false);
            sendCreateProbe(remote,inbox,11,10,0,memberPayload(g,fresh[0]));
            sendCreateProbe(remote,inbox,11,10,0,memberPayload(g,fresh[0])); // exact replay must not cause a second reply
            String[] first=checkMemberIpcPage(takeCreateReply(q,13,10),g,1,24,true);
            Bundle rawCursor=createEnvelope(g);rawCursor.putString("cursor",f.id(24));
            sendCreateProbe(remote,inbox,12,11,2,rawCursor);checkCreateMeta(takeCreateReply(q,6,11),g,false);
            sendCreateProbe(remote,inbox,12,12,1,createEnvelope(g));checkCreateMeta(takeCreateReply(q,6,12),g,false);
            sendCreateProbe(remote,inbox,12,13,2,createEnvelope(g));
            String[] tail=checkMemberIpcPage(takeCreateReply(q,13,13),g,25,2,false);
            require(Collections.disjoint(Arrays.asList(first),Arrays.asList(tail)),"distinct exact keyset pages");
            sendCreateProbe(remote,inbox,12,14,2,createEnvelope(g));checkCreateMeta(takeCreateReply(q,6,14),g,false);
            sendCreateProbe(remote,inbox,12,15,3,createEnvelope(g));require(Arrays.equals(tail,checkMemberIpcPage(takeCreateReply(q,13,15),g,25,2,false)),"stable member refresh keys");
            sendCreateProbe(remote,inbox,14,15,0,createEnvelope(g)); // admitted serial cannot become Back
            Bundle badBack=createEnvelope(g);badBack.putString("selectionHandle",fresh[0]);
            sendCreateProbe(remote,inbox,14,16,0,badBack);checkCreateMeta(takeCreateReply(q,6,16),g,false);
            sendCreateProbe(remote,inbox,14,17,0,createEnvelope(g));checkCreateMeta(takeCreateReply(q,15,17),g,false);
            sendCreateProbe(remote,inbox,14,17,0,createEnvelope(g)); // replay suppressed
            sendCreateProbe(remote,inbox,12,18,3,createEnvelope(g));checkCreateMeta(takeCreateReply(q,6,18),g,false);
            sendCreateProbe(remote,inbox,11,19,0,memberPayload(g,fresh[1]));checkCreateMeta(takeCreateReply(q,6,19),g,false);
            sendCreateProbe(remote,inbox,7,20,3,createEnvelope(g));
            String[] second=checkMemberIpcGroups(takeCreateReply(q,8,20),g);
            sendCreateProbe(remote,inbox,11,21,0,memberPayload(g,second[1]));
            checkMemberIpcPage(takeCreateReply(q,13,21),g,27,1,false);
            sendCreateProbe(remote,inbox,14,22,0,createEnvelope(g));checkCreateMeta(takeCreateReply(q,15,22),g,false);
            sendCreateProbe(remote,inbox,7,23,3,createEnvelope(g));
            String[] third=checkMemberIpcGroups(takeCreateReply(q,8,23),g);
            sendCreateProbe(remote,inbox,11,24,0,memberPayload(g,third[2]));
            checkMemberIpcPage(takeCreateReply(q,13,24),g,0,0,false);
            sendCreateProbe(remote,inbox,14,25,0,createEnvelope(g));checkCreateMeta(takeCreateReply(q,15,25),g,false);
            sendCreateProbe(remote,inbox,3,0,0,createEnvelope(g));sendCreateProbe(remote,inbox,1,0,0,null);
            CreateReply attached=takeCreateReply(q,4,0);long g2=attached.data.getLong("generation");
            require(g2>g,"fresh member generation");checkCreateMeta(attached,g2,false);
            sendCreateProbe(remote,inbox,11,1,0,memberPayload(g,third[0])); // old generation ignored
            sendCreateProbe(remote,inbox,11,1,0,memberPayload(g2,third[0]));checkCreateMeta(takeCreateReply(q,6,1),g2,false);
            sendCreateProbe(remote,inbox,7,2,1,createEnvelope(g2));
            String[] current=checkMemberIpcGroups(takeCreateReply(q,8,2),g2);
            require(!current[0].equals(third[0]),"new generation selection rotated");
            sendCreateProbe(remote,inbox,11,3,0,memberPayload(g2,current[1]));checkMemberIpcPage(takeCreateReply(q,13,3),g2,27,1,false);
            sendCreateProbe(remote,inbox,14,4,0,createEnvelope(g2));checkCreateMeta(takeCreateReply(q,15,4),g2,false);
            sendCreateProbe(remote,inbox,3,0,0,createEnvelope(g2));
            require(q.poll(300,java.util.concurrent.TimeUnit.MILLISECONDS)==null,"unexpected member replay reply");
            require(seed.equals(memberIpcDataset(f,true)),"member IPC changed original bindings");settled=true;
        }finally{
            if(bound)app.unbindService(conn);thread.quitSafely();
            if(settled)f.transaction(f.ar,()->{
                require(seed.equals(memberIpcDataset(f,true)),"cleanup exact member dataset");
                for(int n=1;n<=28;n++)f.delete(f.ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(n),0,n<=26?820001:n==27?820002:0);
                for(int i=1;i<=3;i++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",820000+i,i==3?"CP IPC member empty":"CP IPC member duplicate","");
                memberIpcDataset(f,false);return null;
            });
        }
        require(settled&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"member IPC cleanup");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_MEMBERS_IPC_PASS pages=24,2 duplicate=verified empty=verified exactPayload=verified replay=verified stale=verified back=verified same_data=verified cleanup=verified");
    }
    // Actual :nativeui Compose member route, independent of the core and
    // same-process Messenger gates. Exact disposable fixture (2,1,0 members).
    private static final String MEMBER_UI_DUP="CP UI member duplicate",MEMBER_UI_EMPTY="CP UI member empty",MEMBER_UI_ITEM="CP member UI ";
    private int memberUiCollection(int i){return i<=2?830001:i==3?830002:0;}
    private String memberUiData(UiFixture f,boolean seeded,String label)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        for(String sql:new String[]{"SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",
            "SELECT id,downloadTaskId,collectionID,qualityName,path,title FROM CinemanaDownloadItem ORDER BY id LIMIT 5"}){
            boolean groups=sql.contains("DownloadsCollectionItem");
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
                require(c.getCount()==(seeded?(groups?3:4):0),"member UI exact fixture count");
                int n=0;
                while(c.moveToNext()){
                    n++;
                    if(groups)require(c.getInt(0)==830000+n&&(n==3?MEMBER_UI_EMPTY:MEMBER_UI_DUP).equals(c.getString(1))&&"".equals(c.getString(2)),"foreign member UI group");
                    else require(f.id(n).equals(c.getString(0))&&c.getInt(1)==0&&c.getInt(2)==memberUiCollection(n)&&
                        "fixture".equals(c.getString(3))&&"".equals(c.getString(4))&&(MEMBER_UI_ITEM+n).equals(c.getString(5)),"foreign member UI binding");
                    for(int i=0;i<c.getColumnCount();i++){
                        require(!c.isNull(i),"null UI fixture binding");
                        byte[] bytes=c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());md.update(bytes);
                    }
                }
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        require(f.count(f.tr,"Downloads")==0,"member UI no transfer rows");
        StringBuilder hex=new StringBuilder();for(byte v:md.digest())hex.append(String.format(Locale.ROOT,"%02x",v&255));
        String digest=hex.toString();Log.i(TAG,"CP_REAL_OWNER_MEMBER_UI_DATA "+label+" sha256="+digest);
        return digest;
    }
    private void memberUiNodes(AccessibilityNodeInfo node,String text,Map<Rect,AccessibilityNodeInfo> found,int depth,int[] budget){
        if(node==null||depth>32||budget[0]--<=0)return;
        if(matches(node,text)){
            AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain(node);
            for(int d=0;d<6&&n!=null;d++){
                Rect bounds=new Rect();n.getBoundsInScreen(bounds);
                if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()&&!bounds.isEmpty()){
                    if(!found.containsKey(bounds))found.put(new Rect(bounds),AccessibilityNodeInfo.obtain(n));
                    n.recycle();n=null;break;
                }
                AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
            }
            if(n!=null)n.recycle();
        }
        for(int i=0;i<node.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null){try{memberUiNodes(child,text,found,depth+1,budget);}finally{child.recycle();}}
        }
    }
    private List<Rect> memberUiCards(String title,int count)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            Map<Rect,AccessibilityNodeInfo> found=new HashMap<>();
            if(root!=null){try{memberUiNodes(root,title,found,0,new int[]{1024});}finally{root.recycle();}}
            try{
                if(found.size()==count){
                    List<Rect> out=new ArrayList<>(found.keySet());
                    out.sort(Comparator.comparingInt((Rect q)->q.top).thenComparingInt(q->q.left));
                    for(int i=0;i<out.size();i++)for(int j=i+1;j<out.size();j++)require(!Rect.intersects(out.get(i),out.get(j)),"overlapping member UI cards");
                    return out;
                }
            }finally{for(AccessibilityNodeInfo n:found.values())n.recycle();}
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("expected "+count+" exact clickable member UI cards: "+title);
    }
    private void memberUiClick(String title,Rect target,int count){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        Map<Rect,AccessibilityNodeInfo> found=new HashMap<>();
        try{
            require(root!=null,"member click root");
            memberUiNodes(root,title,found,0,new int[]{1024});
            require(found.size()==count&&found.containsKey(target),"member card moved before click");
            require(found.get(target).performAction(AccessibilityNodeInfo.ACTION_CLICK),"member card accessibility click");
            Log.i(TAG,"CP_REAL_OWNER_MEMBER_UI_CLICK "+title+" bounds="+target);
        }finally{if(root!=null)root.recycle();for(AccessibilityNodeInfo n:found.values())n.recycle();}
    }
    private void memberUiTitles(AccessibilityNodeInfo node,Set<String> found,int depth,int[] budget){
        if(node==null||depth>32||budget[0]--<=0)return;
        String value=str(node.getText());
        if(value.isEmpty())value=str(node.getContentDescription());
        Rect bounds=new Rect();node.getBoundsInScreen(bounds);
        if(PKG.equals(str(node.getPackageName()))&&node.isVisibleToUser()&&!bounds.isEmpty()&&value.startsWith(MEMBER_UI_ITEM))found.add(value);
        for(int i=0;i<node.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null){try{memberUiTitles(child,found,depth+1,budget);}finally{child.recycle();}}
        }
    }
    private void memberUiExact(String label,int... expected)throws Exception{
        Set<String> wanted=new TreeSet<>();for(int n:expected){String title=MEMBER_UI_ITEM+n;find(title,15000).recycle();wanted.add(title);}
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();Set<String> actual=new TreeSet<>();
        require(root!=null,"member exact root");
        try{memberUiTitles(root,actual,0,new int[]{1024});}finally{root.recycle();}
        require(wanted.equals(actual),"member UI exact titles expected="+wanted+" actual="+actual);
        shell("screencap -p /data/local/tmp/cp-owner-member-"+label+".png");
        Log.i(TAG,"CP_REAL_OWNER_MEMBER_UI_CAPTURE "+label+" titles="+actual);
    }
    private List<String> memberUiEvents(String session)throws Exception{
        List<String> out=new ArrayList<>();
        for(String line:shell("logcat -d -s CPOwnerAuto:I '*:S'").split("\n"))
            if(line.contains("session="+session+" ")&&(line.contains("CP_OWNER_MEMBER_")||line.contains("CP_OWNER_GROUP_READ_BEGIN")||line.contains("CP_OWNER_GROUP_CREATE_BEGIN")))out.add(line);
        return out;
    }
    private void groupMembersUi(Context ctx)throws Exception{
        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
        UiFixture f=new UiFixture(ctx);memberUiData(f,false,"before");
        boolean settled=false;
        try{
            f.transaction(f.ar,()->{
                memberUiData(f,false,"before-insert");
                Class<?> entity=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
                java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
                for(int i=1;i<=3;i++){
                    Object e=entity.getConstructor().newInstance();entity.getField("r").setInt(e,830000+i);
                    entity.getField("s").set(e,i==3?MEMBER_UI_EMPTY:MEMBER_UI_DUP);entity.getField("t").set(e,"");
                    require(((Long)insert.invoke(adapter,e)).longValue()==830000L+i,"member UI original group insert");
                }
                for(int n=1;n<=4;n++){
                    Object e=f.item.getConstructor().newInstance();f.item.getField("id").set(e,f.id(n));
                    f.item.getField("title").set(e,MEMBER_UI_ITEM+n);f.item.getField("downloadTaskId").setInt(e,0);
                    f.item.getField("collectionID").setInt(e,memberUiCollection(n));f.item.getField("path").set(e,"");
                    f.item.getField("qualityName").set(e,"fixture");((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
                }
                memberUiData(f,true,"inserted");return null;
            });
            String seed=memberUiData(f,true,"seed");
            ctx.startActivity(new Intent().setClassName(PKG,component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
            find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(component);memberUiExact("items-before",1,2,3,4);
            clickText("المجموعات");find("صفحة 1 · 3 مجموعة",15000).recycle();requireFocused(component);
            List<Rect> cards=memberUiCards(MEMBER_UI_DUP,2);Rect empty=memberUiCards(MEMBER_UI_EMPTY,1).get(0);
            require(!Rect.intersects(cards.get(0),empty)&&!Rect.intersects(cards.get(1),empty),"isolated empty card");
            memberUiExact("groups");require(seed.equals(memberUiData(f,true,"groups")),"groups changed data");
            String log=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher matcher=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=1(?=\\s|$)").matcher(log);
            String session=null;while(matcher.find())session=matcher.group(1);
            require(session!=null,"exact member UI session");
            memberUiClick(MEMBER_UI_DUP,cards.get(0),2);
            find("أعضاء المجموعة · قراءة محدودة",15000).recycle();find("صفحة 1 · 2 عنصر",15000).recycle();
            requireFocused(component);memberUiExact("members-1",1,2);
            require(seed.equals(memberUiData(f,true,"member-1")),"first group changed data");
            clickEnabledText("تحديث");
            long refreshDeadline=SystemClock.elapsedRealtime()+15000;boolean refreshObserved=false;
            do{
                for(String line:memberUiEvents(session))if(line.contains("CP_OWNER_MEMBER_OBSERVED")&&line.endsWith("serial=3 rows=2 page=1"))refreshObserved=true;
                if(refreshObserved)break;SystemClock.sleep(100);
            }while(SystemClock.elapsedRealtime()<refreshDeadline);
            require(refreshObserved,"actual member refresh observation");
            find("أعضاء المجموعة · قراءة محدودة",15000).recycle();memberUiExact("members-refresh",1,2);
            // Real Android Back, not a direct client method or synthetic state.
            shell("input keyevent 4");
            find("صفحة 1 · 3 مجموعة",15000).recycle();requireFocused(component);
            require(cards.equals(memberUiCards(MEMBER_UI_DUP,2))&&empty.equals(memberUiCards(MEMBER_UI_EMPTY,1).get(0)),"first Back exact cards");
            memberUiExact("back-1");require(seed.equals(memberUiData(f,true,"back-1")),"Back changed data");
            List<String> backEvents=memberUiEvents(session);long at=SystemClock.elapsedRealtime();
            SystemClock.sleep(11500);
            require(SystemClock.elapsedRealtime()-at>=11500&&backEvents.equals(memberUiEvents(session)),"member or group polling after Back");
            memberUiExact("back-idle");
            Log.i(TAG,"CP_REAL_OWNER_MEMBER_UI_NO_POLL_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-at));
            memberUiClick(MEMBER_UI_DUP,cards.get(1),2);
            find("صفحة 1 · 1 عنصر",15000).recycle();requireFocused(component);
            memberUiExact("members-2",3);require(seed.equals(memberUiData(f,true,"member-2")),"second group changed data");
            clickEnabledText("رجوع");
            find("صفحة 1 · 3 مجموعة",15000).recycle();requireFocused(component);
            require(cards.equals(memberUiCards(MEMBER_UI_DUP,2))&&empty.equals(memberUiCards(MEMBER_UI_EMPTY,1).get(0)),"second Back exact cards");
            memberUiExact("back-2");require(seed.equals(memberUiData(f,true,"back-2")),"second Back changed data");
            android.view.accessibility.AccessibilityEvent toast=getUiAutomation().executeAndWaitForEvent(
                ()->memberUiClick(MEMBER_UI_EMPTY,empty,1),
                event->{
                    if(event.getEventType()!=android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED||!PKG.equals(str(event.getPackageName())))return false;
                    for(CharSequence msg:event.getText())if("المجموعة فارغة!".equals(str(msg)))return true;
                    return false;
                },10000);
            try{
                require(toast!=null,"member UI exact empty toast");
                shell("screencap -p /data/local/tmp/cp-owner-member-empty-event.png");
                SystemClock.sleep(250);
                shell("screencap -p /data/local/tmp/cp-owner-member-empty-toast.png");
                Log.i(TAG,"CP_REAL_OWNER_MEMBER_UI_EMPTY_TOAST_PASS text=المجموعة فارغة!");
            }finally{if(toast!=null)toast.recycle();}
            find("مجموعات التنزيلات",15000).recycle();find("صفحة 1 · 3 مجموعة",15000).recycle();requireFocused(component);
            require(cards.equals(memberUiCards(MEMBER_UI_DUP,2))&&empty.equals(memberUiCards(MEMBER_UI_EMPTY,1).get(0)),"empty group left route");
            memberUiExact("empty-stay");require(seed.equals(memberUiData(f,true,"empty")),"empty group changed data");
            List<String> events=memberUiEvents(session);
            int opens=0,refreshes=0,backs=0,acks=0,groupReads=0,observed=0;
            for(String line:events){
                if(line.contains("CP_OWNER_MEMBER_BEGIN")&&line.endsWith("move=OPEN"))opens++;
                if(line.contains("CP_OWNER_MEMBER_BEGIN")&&line.endsWith("move=REFRESH"))refreshes++;
                if(line.contains("CP_OWNER_MEMBER_BACK_BEGIN"))backs++;
                if(line.contains("CP_OWNER_MEMBER_BACK_ACK"))acks++;
                if(line.contains("CP_OWNER_GROUP_READ_BEGIN"))groupReads++;
                if(line.contains("CP_OWNER_MEMBER_OBSERVED"))observed++;
                require(!line.contains("CP_OWNER_GROUP_CREATE_BEGIN"),"unexpected member route write");
            }
            require(opens==3&&refreshes==1&&backs==3&&acks==3&&groupReads==4&&observed==4,
                "exact member UI commands opens="+opens+" refreshes="+refreshes+" backs="+backs+" acks="+acks+" groupReads="+groupReads+" observed="+observed);
            clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(component);
            memberUiExact("items-after",1,2,3,4);
            require(seed.equals(memberUiData(f,true,"return")),"root return changed data");
            clickText("إغلاق");settled=true;
        }catch(Throwable failure){
            try{shell("screencap -p /data/local/tmp/cp-owner-member-failure.png");diagnose();}catch(Throwable ignored){}
            throw failure;
        }finally{
            if(settled)f.transaction(f.ar,()->{
                memberUiData(f,true,"cleanup-before");
                for(int i=1;i<=4;i++)f.delete(f.ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(i),0,memberUiCollection(i));
                for(int i=1;i<=3;i++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",830000+i,i==3?MEMBER_UI_EMPTY:MEMBER_UI_DUP,"");
                memberUiData(f,false,"cleanup");return null;
            });
        }
        require(settled&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"member UI cleanup");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_MEMBERS_UI_PASS duplicate=verified exactMembers=verified emptyToast=verified back=verified noPollAfterBack=11500ms same_data=verified cleanup=verified");
    }
    private void createDigestRows(UiFixture f,Object db,String sql,java.security.MessageDigest md,boolean appRows)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,db,q,false,null);
            require(c.getCount()==4,"expected four synthetic download/transport rows");
            while(c.moveToNext()){
                String id=c.getString(appRows?0:1);boolean fixed=false;
                for(int i=1;i<=(appRows?4:5);i++)if(f.id(i).equals(id))fixed=true;
                require(fixed,"foreign download row");
                for(int i=0;i<c.getColumnCount();i++){
                    byte[] bytes=(c.isNull(i)?"<null>":c.getString(i)).getBytes("UTF-8");
                    md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());md.update(bytes);
                }
            }
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private String createDigest(UiFixture f,String label)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        createDigestRows(f,f.ar,"SELECT id,downloadTaskId,collectionID,qualityName,path,title FROM CinemanaDownloadItem ORDER BY id,downloadTaskId",md,true);
        createDigestRows(f,f.tr,"SELECT task_id,external_id,progress_bytes,size_bytes,status FROM Downloads ORDER BY task_id,external_id",md,false);
        StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
        Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_DATA "+label+" sha256="+hex);return hex.toString();
    }
    private void createEditables(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        Rect r=new Rect();n.getBoundsInScreen(r);
        if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isEditable()&&
            "android.widget.EditText".equals(str(n.getClassName()))&&!r.isEmpty())out.add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{createEditables(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private AccessibilityNodeInfo createDialogField(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"create dialog root");
        List<AccessibilityNodeInfo> fields=new ArrayList<>();
        AccessibilityNodeInfo title=null,yes=null,no=null;
        try{
            require(PKG.equals(str(root.getPackageName())),"own-package create dialog");
            title=walk(root,"إنشاء مجموعة",0,new int[]{1024});yes=walk(root,"إنشاء",0,new int[]{1024});no=walk(root,"إلغاء",0,new int[]{1024});
            require(title!=null&&yes!=null&&no!=null,"exact create dialog controls");
            createEditables(root,fields,0,new int[]{1024});require(fields.size()==1,"one visible create input");
            return AccessibilityNodeInfo.obtain(fields.get(0));
        }finally{
            for(AccessibilityNodeInfo n:fields)n.recycle();
            for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,yes,no})if(n!=null)n.recycle();root.recycle();
        }
    }
    private void setCreateName(String name)throws Exception{
        require("   ".equals(name)||"CP create UI fixture".equals(name),"only fixed synthetic input");
        AccessibilityNodeInfo field=createDialogField();
        try{
            Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name);
            require(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"Compose create text action");
        }finally{field.recycle();}
        long deadline=SystemClock.elapsedRealtime()+5000;
        do{
            AccessibilityNodeInfo next=createDialogField();
            try{if(name.equals(str(next.getText())))return;}finally{next.recycle();}
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Compose create field did not retain exact input");
    }
    private void requireCreateDisabled(){
        AccessibilityNodeInfo n=find("إنشاء",10000);boolean disabled=false;
        for(int depth=0;depth<5&&n!=null;depth++){
            if(!n.isEnabled()){disabled=true;n.recycle();n=null;break;}
            if(n.isClickable()){n.recycle();n=null;break;}
            AccessibilityNodeInfo p=n.getParent();n.recycle();n=p;
        }
        if(n!=null)n.recycle();
        require(disabled,"blank create confirmation must be disabled");
    }
    private void createUiCapture(String label,String expected)throws Exception{
        require(label.matches("[a-z0-9-]+"),"fixed capture label");
        find(expected,15000).recycle();SystemClock.sleep(1000);
        find(expected,5000).recycle();
        shell("screencap -p /data/local/tmp/cp-owner-create-"+label+".png");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_CAPTURE "+label);
    }
    private void groupCreateUi(Context ctx)throws Exception{
        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity",name="CP create UI fixture";
        UiFixture f=new UiFixture(ctx);require(createCoreRows(f,name).isEmpty(),"refuse preexisting UI groups");
        boolean settled=false;
        try{
            f.seed();String seed=createDigest(f,"seed");
            Intent present=new Intent().setClassName(PKG,component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true);
            ctx.startActivity(present);
            find("صفحة 1 · 4 عنصر",45000).recycle();find("CP disposable UI 1",15000).recycle();requireFocused(component);
            clickText("المجموعات");find("لا توجد مجموعات",15000).recycle();requireFocused(component);
            createUiCapture("empty","لا توجد مجموعات");
            clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();
            requireCreateDisabled();setCreateName("   ");requireCreateDisabled();
            createUiCapture("invalid","إنشاء مجموعة");clickEnabledText("إلغاء");
            find("لا توجد مجموعات",15000).recycle();requireFocused(component);
            require(createCoreRows(f,name).isEmpty()&&seed.equals(createDigest(f,"invalid")),"invalid input wrote data");
            clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();setCreateName(name);
            createUiCapture("cancel-dialog","إنشاء مجموعة");clickEnabledText("إلغاء");
            find("لا توجد مجموعات",15000).recycle();
            require(createCoreRows(f,name).isEmpty()&&seed.equals(createDigest(f,"cancel")),"cancel wrote data");
            clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();setCreateName(name);
            createUiCapture("submit-dialog","إنشاء مجموعة");clickEnabledText("إنشاء");
            find("تم إنشاء المجموعة",15000).recycle();find("صفحة 1 · 1 مجموعة",15000).recycle();
            find(name,15000).recycle();requireFocused(component);
            List<Long> first=createCoreRows(f,name);require(first.size()==1&&seed.equals(createDigest(f,"first")),"first committed group and untouched downloads");
            createUiCapture("first","صفحة 1 · 1 مجموعة");
            clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();setCreateName(name);clickEnabledText("إنشاء");
            find("صفحة 1 · 2 مجموعة",15000).recycle();find("تم إنشاء المجموعة",15000).recycle();requireFocused(component);
            List<Long> both=createCoreRows(f,name);
            require(both.size()==2&&both.get(0).equals(first.get(0))&&both.get(1)>both.get(0)&&seed.equals(createDigest(f,"duplicate")),"deliberate duplicate names, distinct IDs");
            createUiCapture("duplicate","صفحة 1 · 2 مجموعة");
            // Exact active inbox has two explicit write results and no retry.
            String before=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher active=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(before);
            String session=null;while(active.find())session=active.group(1);
            require(session!=null,"create UI active session");
            String write="CP_OWNER_GROUP_CREATE_BEGIN session="+session+" serial=";
            String result="CP_OWNER_GROUP_CREATE_RESULT session="+session+" serial=";
            int writes=0,results=0;for(String line:before.split("\\n")){
                if(line.contains(write))writes++;
                if(line.contains(result)){require(line.endsWith("status=COMMITTED"),"noncommitted UI result");results++;}
            }
            require(writes==2&&results==2,"exactly two explicit UI writes and results");
            clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();find("CP disposable UI 1",15000).recycle();requireFocused(component);
            createUiCapture("return-items","CP disposable UI 1");
            Pattern closedPattern=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
            long deadline=SystemClock.elapsedRealtime()+10000;boolean observed=false;
            do{
                if(closedPattern.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'")).find()){observed=true;break;}
                SystemClock.sleep(100);
            }while(SystemClock.elapsedRealtime()<deadline);
            require(observed,"matching create session closed");long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
            String after=shell("logcat -d -s CPOwnerAuto:I '*:S'");java.util.regex.Matcher close=closedPattern.matcher(after);
            int stop=-1;while(close.find())stop=close.start();
            require(stop>=0&&SystemClock.elapsedRealtime()-at>=11500&&!after.substring(stop).contains(write)&&
                !after.substring(stop).contains("CP_OWNER_GROUP_READ_BEGIN session="+session+" serial="),"create/read after exact closure");
            require(both.equals(createCoreRows(f,name))&&seed.equals(createDigest(f,"return")),"post-close data changed");
            clickText("إغلاق");
            settled=true;
            Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_UI_EXACT_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-at));
        }catch(Throwable failure){
            try{shell("screencap -p /data/local/tmp/cp-owner-create-failure.png");diagnose();}catch(Throwable ignored){}
            throw failure;
        }finally{
            if(settled){
                try{f.transaction(f.ar,()->{
                    for(long id:createCoreRows(f,name))f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,name,"");
                    require(createCoreRows(f,name).isEmpty(),"UI group cleanup");return null;
                });}finally{f.cleanup();}
            } // on an ambiguous failure preserve disposable evidence, no concurrent deletes
        }
        require(settled&&createCoreRows(f,name).isEmpty()&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"UI fixture cleanup");
        Log.i(TAG,"CP_REAL_OWNER_GROUP_CREATE_UI_PASS invalid=verified cancel=verified duplicateIds=verified same_data=verified exactClose=verified cleanup=verified");
    }

    private void mutationUiCapture(String label,String expected)throws Exception{
        require(label.matches("[a-z0-9-]+"),"fixed mutation UI capture label");
        find(expected,15000).recycle();SystemClock.sleep(500);
        find(expected,5000).recycle();
        shell("screencap -p /data/local/tmp/cp-owner-mutation-"+label+".png");
    }
    private void mutationUiPrepare(int index,boolean rename)throws Exception{
        require(index>=1&&index<=4,"fixture row position");
        clickEnabledText("إدارة "+index);find("إدارة المجموعة",15000).recycle();
        if(rename){
            clickEnabledText("إعادة التسمية");find("إعادة تسمية المجموعة",15000).recycle();
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            require(root!=null,"rename dialog root");List<AccessibilityNodeInfo> fields=new ArrayList<>();
            try{
                require(PKG.equals(str(root.getPackageName())),"own package rename input");
                createEditables(root,fields,0,new int[]{1024});require(fields.size()==1,"one rename field");
                Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,MUTATION_RENAMED);
                require(fields.get(0).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"rename exact input");
            }finally{for(AccessibilityNodeInfo n:fields)n.recycle();root.recycle();}
            find(MUTATION_RENAMED,15000).recycle();clickEnabledText("متابعة");
        }else clickEnabledText("حذف المجموعة");
    }
    private void mutationUiPrompt(boolean rename,String title,int count,String capture)throws Exception{
        String heading=rename?"مراجعة إعادة التسمية":"مراجعة حذف المجموعة";
        find(heading,15000).recycle();find(title,15000).recycle();
        find("عدد العناصر: "+count,15000).recycle();
        if(rename)find("الاسم الجديد: "+MUTATION_RENAMED,15000).recycle();
        else find("تُزال المجموعة فقط، وتبقى ملفات التنزيل والعناصر دون حذف.",15000).recycle();
        mutationUiCapture(capture,heading);
    }
    private void mutationUiResult(String result,int count)throws Exception{
        find(result,15000).recycle();find("صفحة 1 · "+count+" مجموعة",15000).recycle();
        requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
    }
    private void groupMutationUi(Context ctx)throws Exception{
        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"refuse existing group data");
        Map<Integer,List<String>> expected=new TreeMap<>();
        expected.put(MUTATION_A,Arrays.asList(MUTATION_SAME,MUTATION_IMAGE));
        expected.put(MUTATION_B,Arrays.asList(MUTATION_SAME,"B fixture"));
        expected.put(MUTATION_EMPTY,Arrays.asList("CP empty mutation",""));
        expected.put(MUTATION_LONG,Arrays.asList(new String(new char[161]).replace('\0','x'),""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-owner-mutation-ui-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"new exact UI fixture file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original path normalization");
        f.transaction(f.ar,()->{
            Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> group:expected.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class)
                    .newInstance(group.getKey(),group.getValue().get(0),group.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==group.getKey(),"native UI group fixture insert");
            }return null;
        });
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),unassigned=Arrays.asList(0,0,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-seed");
        try{
            ctx.startActivity(new Intent().setClassName(PKG,component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
            find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(component);
            clickText("المجموعات");find("صفحة 1 · 4 مجموعة",15000).recycle();requireFocused(component);
            mutationUiCapture("groups","صفحة 1 · 4 مجموعة");
            // The first duplicate is selected by current rendered row, not a name lookup.
            mutationUiPrepare(1,true);mutationUiPrompt(true,MUTATION_SAME,2,"rename-cancel");
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-prepared");
            clickEnabledText("إلغاء");mutationUiResult("تم إلغاء العملية",4);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-cancel");
            mutationUiPrepare(1,true);mutationUiPrompt(true,MUTATION_SAME,2,"rename-confirm");
            clickEnabledText("تأكيد إعادة التسمية");mutationUiResult("تم تعديل المجموعة",4);
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-rename");
            mutationUiCapture("renamed",MUTATION_RENAMED);
            mutationUiPrepare(1,false);mutationUiPrompt(false,MUTATION_RENAMED,2,"delete-cancel");
            shell("input keyevent 4");mutationUiResult("تم إلغاء العملية",4);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-back-cancel");
            mutationUiPrepare(1,false);mutationUiPrompt(false,MUTATION_RENAMED,2,"stale-confirm");
            f.transaction(f.ar,()->{f.delete(f.ar,"UPDATE DownloadsCollectionItem SET image = ? WHERE id = ? AND image = ?","changed image",MUTATION_A,MUTATION_IMAGE);return null;});
            expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,"changed image"));
            clickEnabledText("تأكيد حذف المجموعة");mutationUiResult("تغيرت المجموعة، لم يُنفذ القرار",4);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-stale");
            mutationUiCapture("stale","تغيرت المجموعة، لم يُنفذ القرار");
            mutationUiPrepare(4,false);
            mutationUiResult("لا تدعم هذه المجموعة التعديل هنا. يمكنك مراجعتها يدويًا في الواجهة القديمة.",4);
            mutationCoreState(f,expected,original,data,file,sha,mtime,"ui-unsupported");
            mutationUiCapture("unsupported","لا تدعم هذه المجموعة التعديل هنا. يمكنك مراجعتها يدويًا في الواجهة القديمة.");
            mutationUiPrepare(1,false);mutationUiPrompt(false,MUTATION_RENAMED,2,"delete-populated");
            clickEnabledText("تأكيد حذف المجموعة");mutationUiResult("تم تعديل المجموعة",3);
            expected.remove(MUTATION_A);mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"ui-delete");
            mutationUiCapture("survivor",MUTATION_SAME);
            mutationUiPrepare(2,false);mutationUiPrompt(false,"CP empty mutation",0,"delete-empty");
            clickEnabledText("تأكيد حذف المجموعة");mutationUiResult("تم تعديل المجموعة",2);
            expected.remove(MUTATION_EMPTY);mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"ui-empty-delete");
            String events=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(events);
            String session=null;while(m.find())session=m.group(1);require(session!=null,"exact active mutation session");
            String begin="CP_OWNER_GROUP_MUTATION_BEGIN session="+session+" serial=",result="CP_OWNER_GROUP_MUTATION_RESULT session="+session+" serial=",read="CP_OWNER_GROUP_READ_BEGIN session="+session+" serial=";
            int prepares=0,confirms=0,cancels=0,reads=0,results=0;
            for(String line:events.split("\\n")){
                if(line.contains(begin)){
                    if(line.endsWith("step=PREPARE"))prepares++;
                    else if(line.endsWith("step=CONFIRM"))confirms++;
                    else if(line.endsWith("step=CANCEL"))cancels++;
                    else throw new AssertionError("unexpected mutation command");
                }
                if(line.contains(result))results++;if(line.contains(read))reads++;
            }
            require(prepares==7&&confirms==4&&cancels==2&&results==13&&reads==8,"exact decisions and no replay");
            clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(component);
            mutationUiCapture("return-items","CP disposable UI 1");
            String closed="CP_OWNER_GROUP_CLOSED session="+session;
            long limit=SystemClock.elapsedRealtime()+10000;String after="";
            do{after=shell("logcat -d -s CPOwnerAuto:I '*:S'");if(after.contains(closed))break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<limit);
            require(after.contains(closed),"matching mutation session closed");
            long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
            after=shell("logcat -d -s CPOwnerAuto:I '*:S'");int stop=after.lastIndexOf(closed);
            require(stop>=0&&SystemClock.elapsedRealtime()-at>=11500&&!after.substring(stop).contains(begin)&&!after.substring(stop).contains(read),"no poll or mutation after close");
            mutationCoreState(f,expected,unassigned,data,file,sha,mtime,"ui-return");
            clickText("إغلاق");
            Log.i(TAG,"CP_REAL_OWNER_MUTATION_UI_EXACT_CLOSE_PASS observedMs="+(SystemClock.elapsedRealtime()-at));
        }catch(Throwable failure){
            try{shell("screencap -p /data/local/tmp/cp-owner-mutation-failure.png");diagnose();}catch(Throwable ignored){}
            throw failure;
        }
        // On ambiguous failure retain the disposable emulator evidence rather than deleting concurrently.
        f.cleanup();f.transaction(f.ar,()->{
            require(expected.equals(mutationCoreGroups(f)),"scoped mutation UI group cleanup");
            for(Map.Entry<Integer,List<String>> group:expected.entrySet())
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",group.getKey(),group.getValue().get(0),group.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"UI group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact mutation UI fixture cleanup");
        Log.i(TAG,"CP_REAL_OWNER_MUTATION_UI_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }

    // Separate, disposable committed group metadata fixture for the actual IPC/Compose path.
    // Original DAO adapter inserts, exact-key cleanup only. Never call a production mutation
    // from the new UI; no media, network, or task admission.
    private int groupFixtureCount(UiFixture f,boolean expectedRows)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 27",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            int n=0;
            while(c.moveToNext()){
                n++;
                require(expectedRows&&n<=26&&c.getLong(0)==810000L+n&&("CP group UI "+n).equals(c.getString(1))&&"".equals(c.getString(2)),"foreign/changed collection fixture");
            }
            return n;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void groupUi(Context ctx)throws Exception{
        final String component="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
        UiFixture f=new UiFixture(ctx);
        require(groupFixtureCount(f,false)==0,"refuse preexisting groups");
        Pattern beginPattern=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+");
        boolean seeded=false,launched=false;
        try{
            Intent present=new Intent().setClassName(PKG,component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true);
            ctx.startActivity(present);launched=true;
            find("لا توجد تنزيلات",45000).recycle();requireFocused(component);
            clickText("المجموعات");
            find("لا توجد مجموعات",15000).recycle();
            find("صفحة 1 · 0 مجموعة",15000).recycle();
            requireLightTextOnDarkBackground("مجموعات التنزيلات");
            requireFocused(component);
            final Class<?> entity=f.type("gz0");
            final Object adapter=f.at.getField("f").get(f.ad);
            final java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
            f.transaction(f.ar,()->{
                require(groupFixtureCount(f,false)==0,"groups changed before seed");
                for(int i=1;i<=26;i++){
                    Object e=entity.getConstructor().newInstance();
                    entity.getField("r").setInt(e,810000+i);
                    entity.getField("s").set(e,"CP group UI "+i);
                    entity.getField("t").set(e,"");
                    require(((Long)insert.invoke(adapter,e)).longValue()==810000L+i,"group UI seed identity");
                }
                require(groupFixtureCount(f,true)==26,"group UI seed count");
                return null;
            });
            seeded=true;
            clickEnabledText("تحديث");
            find("صفحة 1 · 24 مجموعة",15000).recycle();
            find("CP group UI 1",15000).recycle();
            requireFocused(component);
            clickEnabledText("التالي");
            find("صفحة 2 · 2 مجموعة",15000).recycle();
            find("CP group UI 25",15000).recycle();
            find("CP group UI 26",15000).recycle();
            requireFocused(component);
            clickEnabledText("الأولى");
            find("صفحة 1 · 24 مجموعة",15000).recycle();
            find("CP group UI 1",15000).recycle();
            clickText("العناصر");
            find("لا توجد تنزيلات",15000).recycle();
            find("صفحة 1 · 0 عنصر",15000).recycle();
            clickText("المجموعات");
            find("صفحة 1 · 24 مجموعة",15000).recycle();
            find("CP group UI 1",15000).recycle();
            requireFocused(component);
            String priorLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher active=beginPattern.matcher(priorLog);
            String session=null;while(active.find())session=active.group(1);
            require(session!=null,"active group session before close");
            Pattern closePattern=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
            require(!closePattern.matcher(priorLog).find(),"latest group session already closed");
            clickText("إغلاق");launched=false;
            long deadline=SystemClock.elapsedRealtime()+10000;boolean observed=false;
            do{
                if(closePattern.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'")).find()){observed=true;break;}
                SystemClock.sleep(100);
            }while(SystemClock.elapsedRealtime()<deadline);
            require(observed,"matching group client closure");
            long observedAt=SystemClock.elapsedRealtime();
            SystemClock.sleep(11500);
            String log=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher closed=closePattern.matcher(log);int at=-1;while(closed.find())at=closed.start();
            require(at>=0&&!log.substring(at).contains("CP_OWNER_GROUP_READ_BEGIN session="+session+" serial=")&&
                SystemClock.elapsedRealtime()-observedAt>=11500,"group read after close or short observation");
            Log.i(TAG,"CP_REAL_OWNER_GROUP_EXACT_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-observedAt));
            require(groupFixtureCount(f,true)==26,"read-only group fixture changed");
        }finally{
            try{if(launched)clickText("إغلاق");}
            finally{
                if(seeded)f.transaction(f.ar,()->{
                    require(groupFixtureCount(f,true)==26,"refuse nonfixture group cleanup");
                    for(int i=1;i<=26;i++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",810000+i,"CP group UI "+i,"");
                    require(groupFixtureCount(f,false)==0,"group cleanup");
                    return null;
                });
                require(groupFixtureCount(f,false)==0&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"group fixture cleanup / item data");
            }
        }
        Log.i(TAG,"CP_REAL_OWNER_GROUP_UI_PASS rows=26 pages=24,2 empty=verified return=verified cleanup=verified noPollAfterClose=11500ms");
    }
    // Actual Arabic Material navigation baseline. The independent exact-APK QA
    // additionally checks the live menu count, selected IDs and all five taps.
    private void requireHomeDockOrder(String home,String stage)throws Exception{
        requireFocused(home);
        String[] labels={"الرئيسية","الأقسام","بحث","التنزيلات","الحساب"};
        Rect[] bounds=new Rect[labels.length];
        for(int i=0;i<labels.length;i++){
            AccessibilityNodeInfo hit=find(labels[i],15000);
            try{
                bounds[i]=new Rect();hit.getBoundsInScreen(bounds[i]);
                require(!bounds[i].isEmpty(),"empty dock target "+labels[i]);
            }finally{hit.recycle();}
            if(i>0){
                require(bounds[i-1].centerX()>bounds[i].centerX()&&!Rect.intersects(bounds[i-1],bounds[i]),"physical RTL dock order "+Arrays.toString(bounds));
                require(Math.max(bounds[i-1].top,bounds[i].top)<Math.min(bounds[i-1].bottom,bounds[i].bottom),"dock targets not on same row");
            }
        }
        Log.i(TAG,"CP_HOME_DOCK_RTL_ORDER_PASS stage="+stage+" bounds="+Arrays.toString(bounds));
    }

    // Runtime witness of the real HomeActivity; no synthetic dock and no action
    // on the underlying menu/fragment state. Only one measured physical tap.
    private static final String HOME_DOCK_ACTIVITY="com.shabakaty.cinemana.ui.home_activity.HomeActivity";
    private static final String[] HOME_DOCK_KEYS={"home","categories","search","downloads","account"};
    private static final String[] HOME_DOCK_LABELS={"الرئيسية","الأقسام","بحث","التنزيلات","الحساب"};
    private static final String[] HOME_DOCK_IDS={"navigation_home","navigation_categories","navigation_search",null,"navigation_profile"};
    private static final class HomeDockObserver implements Application.ActivityLifecycleCallbacks{
        final java.util.concurrent.atomic.AtomicReference<Activity> resumed=new java.util.concurrent.atomic.AtomicReference<>();
        public void onActivityCreated(Activity a,Bundle b){}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){if(HOME_DOCK_ACTIVITY.equals(a.getClass().getName()))resumed.set(a);}
        public void onActivityPaused(Activity a){resumed.compareAndSet(a,null);}
        public void onActivityStopped(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        public void onActivityDestroyed(Activity a){resumed.compareAndSet(a,null);}
    }
    private static final class HomeDockState{
        final Rect[] bounds=new Rect[5];
        final String[] iconClasses=new String[5];
        int selected=-1;
    }
    private HomeDockState inspectHomeDock(HomeDockObserver observer)throws Exception{
        java.util.concurrent.atomic.AtomicReference<HomeDockState> result=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            try{
                Activity a=observer.resumed.get();
                if(a==null||a.isFinishing()||a.isDestroyed())return;
                android.view.View nav=a.findViewById(a.getResources().getIdentifier("home_bottom_nav","id",PKG));
                if(nav==null||!nav.isShown()||nav.getWidth()==0)return;
                android.view.Menu menu=(android.view.Menu)nav.getClass().getMethod("getMenu").invoke(nav);
                int selectedId=(Integer)nav.getClass().getMethod("getSelectedItemId").invoke(nav);
                require(menu.size()==5,"exact five real dock items");
                require(nav.getLayoutDirection()==android.view.View.LAYOUT_DIRECTION_RTL,"actual RTL dock");
                int iconId=a.getResources().getIdentifier("navigation_bar_item_icon_view","id",PKG);
                require(iconId!=0,"original material icon id");
                HomeDockState state=new HomeDockState();
                int checked=0;
                for(int i=0;i<menu.size();i++){
                    android.view.MenuItem item=menu.getItem(i);
                    int k=Arrays.asList(HOME_DOCK_LABELS).indexOf(str(item.getTitle()));
                    require(k>=0&&state.bounds[k]==null&&item.getOrder()==k&&item.isEnabled()&&item.isVisible(),"actual dock order/identity");
                    if(HOME_DOCK_IDS[k]!=null)require(item.getItemId()==a.getResources().getIdentifier(HOME_DOCK_IDS[k],"id",PKG),"original route id "+HOME_DOCK_KEYS[k]);
                    android.view.View view=nav.findViewById(item.getItemId());
                    require(view instanceof android.view.ViewGroup&&view.isShown()&&view.isEnabled(),"real route view "+HOME_DOCK_KEYS[k]);
                    android.view.ViewGroup group=(android.view.ViewGroup)view;
                    int[] xy=new int[2];group.getLocationOnScreen(xy);
                    Rect bounds=new Rect(xy[0],xy[1],xy[0]+group.getWidth(),xy[1]+group.getHeight());
                    if(bounds.isEmpty())return;
                    state.bounds[k]=bounds;
                    android.widget.ImageView image=null;
                    int images=0;
                    for(int j=0;j<group.getChildCount();j++){
                        android.view.View child=group.getChildAt(j);
                        if(child instanceof android.widget.ImageView){image=(android.widget.ImageView)child;images++;}
                    }
                    require(images==1&&image!=null&&image.getDrawable()!=null&&image.isShown(),"one actual icon "+HOME_DOCK_KEYS[k]);
                    boolean avatar="com.facebook.drawee.view.SimpleDraweeView".equals(image.getClass().getName());
                    require(avatar==(k==4),"avatar owner mismatch "+HOME_DOCK_KEYS[k]+" class="+image.getClass().getName());
                    if(k!=4)require(group.findViewById(iconId)==image,"original material icon attached "+HOME_DOCK_KEYS[k]);
                    state.iconClasses[k]=image.getClass().getName();
                    if(item.isChecked()){checked++;state.selected=k;require(selectedId==item.getItemId(),"selected ID mismatch");}
                }
                require(checked==1,"one checked dock item");
                for(int i=1;i<5;i++)require(state.bounds[i-1].centerX()>state.bounds[i].centerX()&&!Rect.intersects(state.bounds[i-1],state.bounds[i]),"actual dock bounds/order");
                result.set(state);
            }catch(Throwable t){error.set(t);}
        });
        if(error.get()!=null)throw new AssertionError("actual dock inspection: "+error.get(),error.get());
        return result.get();
    }
    private HomeDockState awaitHomeDock(HomeDockObserver observer,int selected,String label)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        HomeDockState last=null;
        do{
            last=inspectHomeDock(observer);
            if(last!=null&&last.selected==selected){
                requireFocused(HOME_DOCK_ACTIVITY);
                Log.i(TAG,"CP_HOME_DOCK_ROUTE_FRAME stage="+label+" selected="+HOME_DOCK_KEYS[selected]+" icons="+Arrays.toString(last.iconClasses)+" bounds="+Arrays.toString(last.bounds));
                return last;
            }
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual selected route "+label+" expected="+HOME_DOCK_KEYS[selected]+" last="+(last==null?"absent":HOME_DOCK_KEYS[last.selected]));
    }
    private void tapHomeDock(HomeDockState frame,int key)throws Exception{
        requireFocused(HOME_DOCK_ACTIVITY);
        Rect b=frame.bounds[key];
        Log.i(TAG,"CP_HOME_DOCK_ROUTE_TAP key="+HOME_DOCK_KEYS[key]+" x="+b.centerX()+" y="+b.centerY()+" once=true");
        shell("input tap "+b.centerX()+" "+b.centerY());
    }

    // Actual reversible mount inside the original HomeActivity. The only
    // route mutations below are one physical tap at a time through Compose,
    // forwarded by the mount to the existing Material setSelectedItemId path.
    private final class MountedHome {
        Activity activity;
        android.widget.FrameLayout nav;
        android.view.View legacy;
        android.view.Menu menu;
        android.widget.ImageView avatar;
        int[] ids=new int[5];
        java.lang.reflect.Method read,dispatch;
        AutoCloseable handle;
        int oldAccessibility;
        int requests;
        Rect area;
    }
    private void onMainChecked(ThrowingAction action)throws Exception{
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{action.run();}catch(Throwable t){error.set(t);}});
        if(error.get()!=null)throw new AssertionError("Home host main-thread witness",error.get());
    }
    private interface ThrowingAction{void run()throws Exception;}
    private MountedHome mountActualHome(HomeDockObserver observer)throws Exception{
        MountedHome h=new MountedHome();
        onMainChecked(()->{
            h.activity=observer.resumed.get();
            require(h.activity!=null&&h.activity.hasWindowFocus(),"actual Home window input ready");
            h.nav=(android.widget.FrameLayout)h.activity.findViewById(h.activity.getResources().getIdentifier("home_bottom_nav","id",PKG));
            h.menu=(android.view.Menu)h.nav.getClass().getMethod("getMenu").invoke(h.nav);
            h.legacy=(android.view.View)h.nav.getClass().getMethod("getMenuView").invoke(h.nav);
            h.read=h.nav.getClass().getMethod("getSelectedItemId");
            h.dispatch=h.nav.getClass().getMethod("setSelectedItemId",int.class);
            require(h.menu.size()==5&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy,"one original controller");
            for(int i=0;i<5;i++){
                android.view.MenuItem item=h.menu.getItem(i);h.ids[i]=item.getItemId();
                require(HOME_DOCK_LABELS[i].equals(str(item.getTitle()))&&item.getOrder()==i,"real original menu order");
                if(HOME_DOCK_IDS[i]!=null)require(h.ids[i]==h.activity.getResources().getIdentifier(HOME_DOCK_IDS[i],"id",PKG),"original stable route identity");
            }
            require((Integer)h.read.invoke(h.nav)==h.ids[0],"mount original home selected");
            android.view.ViewGroup profile=(android.view.ViewGroup)h.nav.findViewById(h.ids[4]);
            h.avatar=(android.widget.ImageView)profile.getChildAt(0);
            require("com.facebook.drawee.view.SimpleDraweeView".equals(h.avatar.getClass().getName())&&h.avatar.getDrawable()!=null,"original account icon");
            h.oldAccessibility=h.legacy.getImportantForAccessibility();
            java.util.function.IntSupplier reader=()->{try{return (Integer)h.read.invoke(h.nav);}catch(Exception e){throw new IllegalStateException(e);}};
            java.util.function.IntConsumer requester=id->{
                try{h.requests++;h.dispatch.invoke(h.nav,id);}
                catch(Exception e){throw new IllegalStateException(e);}
            };
            Class<?> bridge=Class.forName("com.alwansan.cinemana.composelab.HomeDockMount");
            h.handle=(AutoCloseable)bridge.getMethod("attach",Activity.class,android.widget.FrameLayout.class,
                android.view.View.class,android.view.Menu.class,int[].class,java.util.function.IntSupplier.class,
                java.util.function.IntConsumer.class,android.widget.ImageView.class)
                .invoke(null,h.activity,h.nav,h.legacy,h.menu,h.ids,reader,requester,h.avatar);
        });
        return h;
    }
    private void collectActualHomeTabs(AccessibilityNodeInfo n,Rect area,int depth,int[] budget,
            List<List<AccessibilityNodeInfo>> hits){
        require(depth<=40&&budget[0]-->0,"bounded actual Home accessibility tree");
        Rect b=new Rect();n.getBoundsInScreen(b);
        int k=Arrays.asList(HOME_DOCK_LABELS).indexOf(str(n.getContentDescription()));
        int t=Arrays.asList(HOME_DOCK_LABELS).indexOf(str(n.getText()));
        if(n.isVisibleToUser()&&!b.isEmpty()&&area.contains(b)&&(k>=0||t>=0))
            hits.get(k>=0?k:t).add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{collectActualHomeTabs(child,area,depth+1,budget,hits);}finally{child.recycle();}
        }
    }
    private Rect[] awaitMountedHome(MountedHome h,HomeDockObserver observer,int selected,int count,String label)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+15000;
        String last="";
        do{
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            onMainChecked(()->{
                if(observer.resumed.get()!=h.activity||!h.activity.hasWindowFocus())return;
                if(h.nav.getChildCount()!=2||h.legacy.getVisibility()!=android.view.View.INVISIBLE)return;
                require(h.legacy.getImportantForAccessibility()==android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS&&!h.legacy.isShown(),"legacy dock not active");
                require(h.nav.getChildAt(0)==h.legacy&&h.nav.getChildAt(1).isShown(),"one mounted Compose dock");
                require(h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"original avatar remains account-owned");
                if((Integer)h.read.invoke(h.nav)!=h.ids[selected])return;
                require(h.requests==count,"exact original dispatch count");
                int checked=0;
                for(int i=0;i<5;i++)if(h.menu.getItem(i).isChecked()){checked++;require(i==selected,"original checked id");}
                require(checked==1,"original one checked");
                Object manager=h.activity.getClass().getMethod("getSupportFragmentManager").invoke(h.activity);
                Object fragment=manager.getClass().getField("u").get(manager);
                if(fragment==null||!String.valueOf(h.ids[selected]).equals(fragment.getClass().getMethod("getTag").invoke(fragment)))return;
                android.view.View fragmentView=(android.view.View)fragment.getClass().getMethod("getView").invoke(fragment);
                if(fragmentView==null||!fragmentView.isShown())return;
                int[] xy=new int[2];h.nav.getChildAt(1).getLocationOnScreen(xy);
                android.view.View v=h.nav.getChildAt(1);
                h.area=new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());
                ready.set(!h.area.isEmpty());
            });
            if(ready.get()){
                require(getUiAutomation().clearCache(),"fresh actual Home accessibility cache");
                AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
                List<List<AccessibilityNodeInfo>> hits=new ArrayList<>();
                for(int i=0;i<5;i++)hits.add(new ArrayList<>());
                try{
                    if(root!=null&&PKG.equals(str(root.getPackageName())))collectActualHomeTabs(root,h.area,0,new int[]{2048},hits);
                    Rect[] b=new Rect[5];boolean exact=true;
                    for(int i=0;i<5;i++){
                        if(hits.get(i).size()!=1){exact=false;continue;}
                        AccessibilityNodeInfo n=hits.get(i).get(0);
                        boolean active=i==selected;
                        boolean action=n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                        if(!HOME_DOCK_LABELS[i].equals(str(n.getContentDescription()))||!PKG.equals(str(n.getPackageName()))||
                            !n.isEnabled()||n.getChildCount()!=0||n.isSelected()!=active||n.isClickable()!=!active||action!=!active)exact=false;
                        b[i]=new Rect();n.getBoundsInScreen(b[i]);
                    }
                    last="hits="+Arrays.toString(hits.stream().mapToInt(List::size).toArray())+" bounds="+Arrays.toString(b);
                    if(exact){
                        for(int i=1;i<5;i++)require(b[i-1].centerX()>b[i].centerX()&&!Rect.intersects(b[i-1],b[i])&&
                            Math.max(b[i-1].top,b[i].top)<Math.min(b[i-1].bottom,b[i].bottom),"actual mounted Home RTL geometry");
                        require(Math.abs(b[2].centerX()-(b[0].centerX()+b[4].centerX())/2)<=3,"actual Home search centered");
                        requireFocused(HOME_DOCK_ACTIVITY);
                        Log.i(TAG,"CP_HOME_HOST_FRAME stage="+label+" selected="+HOME_DOCK_KEYS[selected]+" requests="+count+" bounds="+Arrays.toString(b));
                        return b;
                    }
                }finally{if(root!=null)root.recycle();for(List<AccessibilityNodeInfo> list:hits)for(AccessibilityNodeInfo n:list)n.recycle();}
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("actual Home mounted frame "+label+" "+last);
    }
    private void tapMountedHome(Rect[] b,int key)throws Exception{
        requireFocused(HOME_DOCK_ACTIVITY);
        Log.i(TAG,"CP_HOME_HOST_PHYSICAL_TAP key="+HOME_DOCK_KEYS[key]+" once=true");
        shell("input tap "+b[key].centerX()+" "+b[key].centerY());
    }
    private void actualHomeMountGate(HomeDockObserver observer)throws Exception{
        setStage("actual-home-compose-dock-mount");
        MountedHome h=mountActualHome(observer);
        try{
            Rect[] b=awaitMountedHome(h,observer,0,0,"home");
            shell("screencap -p /data/local/tmp/cp-actual-home-dock-home.png");
            tapMountedHome(b,1);b=awaitMountedHome(h,observer,1,1,"categories");
            shell("screencap -p /data/local/tmp/cp-actual-home-dock-categories.png");
            tapMountedHome(b,2);find("التصفية",15000).recycle();b=awaitMountedHome(h,observer,2,2,"search");
            shell("screencap -p /data/local/tmp/cp-actual-home-dock-search.png");
            tapMountedHome(b,2);b=awaitMountedHome(h,observer,2,3,"reselect-search");
            tapMountedHome(b,4);find("الاعدادات",15000).recycle();b=awaitMountedHome(h,observer,4,4,"account");
            shell("screencap -p /data/local/tmp/cp-actual-home-dock-account.png");
            shell("input keyevent 4");b=awaitMountedHome(h,observer,2,4,"back-search");
            tapMountedHome(b,0);b=awaitMountedHome(h,observer,0,5,"home-return");
            tapMountedHome(b,3);
            find("تحديث تلقائي · آخر قراءة من محرك التنزيل",45000).recycle();
            requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
            clickText("إغلاق");
            awaitMountedHome(h,observer,0,6,"downloads-return");
            shell("screencap -p /data/local/tmp/cp-actual-home-dock-downloads-return.png");
        }catch(Throwable failure){
            try{shell("screencap -p /data/local/tmp/cp-actual-home-dock-failure.png");diagnose();}catch(Throwable ignored){}
            throw failure;
        }finally{onMainChecked(()->h.handle.close());}
        onMainChecked(()->{
            require(h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&h.legacy.isShown()&&
                h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same legacy controller and avatar restored");
        });
        awaitHomeDock(observer,0,"mount-rollback");
        shell("screencap -p /data/local/tmp/cp-actual-home-dock-rollback.png");
        Log.i(TAG,"CP_ACTUAL_HOME_COMPOSE_DOCK_PASS routes=5 taps=6 back=observed reselect=dispatched legacy=restored avatar=guest-source");
    }

    // Separate private renderer preview, not HomeActivity or route-content parity.
    private static final String[] COMPOSE_DOCK_LABELS={"الرئيسية","الأقسام","بحث","التنزيلات","الحساب"};
    // Read the actual exposed virtual tree once per observation. No inference
    // from a Text child, no arbitrary ancestor click, and no test-only action.
    private void collectNamedComposeTabs(AccessibilityNodeInfo node,int depth,int[] budget,
            List<List<AccessibilityNodeInfo>> hits)throws Exception{
        require(depth<=32&&budget[0]-->0,"bounded Compose dock accessibility tree");
        String desc=str(node.getContentDescription());
        String text=str(node.getText());
        int k=Arrays.asList(COMPOSE_DOCK_LABELS).indexOf(desc);
        int textKey=Arrays.asList(COMPOSE_DOCK_LABELS).indexOf(text);
        if(k>=0||textKey>=0){
            Rect bounds=new Rect();node.getBoundsInScreen(bounds);
            Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_NODE label="+COMPOSE_DOCK_LABELS[k>=0?k:textKey]+" depth="+depth+
                " desc="+desc+" text="+text+" class="+str(node.getClassName())+
                " package="+str(node.getPackageName())+" visible="+node.isVisibleToUser()+
                " clickable="+node.isClickable()+" enabled="+node.isEnabled()+" selected="+node.isSelected()+
                " actionClick="+node.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)+
                " children="+node.getChildCount()+" bounds="+bounds);
            AccessibilityNodeInfo parent=node.getParent();
            if(parent!=null){try{
                Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_PARENT diagnosticOnly=true child="+COMPOSE_DOCK_LABELS[k>=0?k:textKey]+
                    " class="+str(parent.getClassName())+" desc="+str(parent.getContentDescription())+
                    " selected="+parent.isSelected()+" clickable="+parent.isClickable()+
                    " actionClick="+parent.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)+
                    " children="+parent.getChildCount());
            }finally{parent.recycle();}}
        }
        if(k>=0)hits.get(k).add(AccessibilityNodeInfo.obtain(node));
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null){try{collectNamedComposeTabs(child,depth+1,budget,hits);}finally{child.recycle();}}
        }
    }
    private Rect[] readFreshComposeDock(int selected)throws Exception{
        requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
        // Refresh the API 35 observer cache, not app state or physical input.
        require(Build.VERSION.SDK_INT>=34&&getUiAutomation().clearCache(),"fresh Android accessibility cache");
        Rect[] bounds=new Rect[5];
        List<List<AccessibilityNodeInfo>> hits=new ArrayList<>();
        for(int i=0;i<5;i++)hits.add(new ArrayList<>());
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"missing actual Compose dock root");
        try{
            require(PKG.equals(str(root.getPackageName())),"wrong active Compose root");
            // The old renderer and the preview are separate tasks of the same
            // Activity class. Match the preview's actual focus acknowledgement
            // inside this very root, not just a component-name focus check.
            AccessibilityNodeInfo ready=walk(root,"CP_DOCK_PREVIEW_READY",0,new int[]{512});
            require(ready!=null,"private dock window not input-ready");
            try {
                require(ready.getWindowId()==root.getWindowId(),"private dock readiness window mismatch");
                Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_INPUT_READY windowId="+root.getWindowId()+" selected="+selected);
            } finally {ready.recycle();}
            collectNamedComposeTabs(root,0,new int[]{512},hits);
            for(int i=0;i<5;i++){
                require(hits.get(i).size()==1,"unique named Compose tab "+COMPOSE_DOCK_LABELS[i]+" count="+hits.get(i).size());
                AccessibilityNodeInfo node=hits.get(i).get(0);
                require(PKG.equals(str(node.getPackageName()))&&node.isVisibleToUser()&&node.isEnabled(),
                    "actual named Compose tab visible/enabled "+COMPOSE_DOCK_LABELS[i]);
                require(node.getChildCount()==0,"actual named Compose tab must be an accessibility leaf "+COMPOSE_DOCK_LABELS[i]);
                boolean active=i==selected;
                require(node.isSelected()==active,"actual named Compose tab selected "+COMPOSE_DOCK_LABELS[i]);
                // AndroidX accessibility deliberately omits ACTION_CLICK and
                // clickable from an already selected Role.Tab. Require this
                // exact contract, not five clickable nodes (old gate bug).
                // https://android.googlesource.com/platform/frameworks/support/+/3aec46fdba2a8411ef58ab2d928511a157677861/compose/ui/ui/src/androidMain/kotlin/androidx/compose/ui/platform/AndroidComposeViewAccessibilityDelegateCompat.android.kt
                boolean actionClick=node.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                require(node.isClickable()==!active&&actionClick==!active,
                    "actual named Compose tab action contract "+COMPOSE_DOCK_LABELS[i]+" active="+active);

                bounds[i]=new Rect();node.getBoundsInScreen(bounds[i]);require(!bounds[i].isEmpty(),"Compose dock bounds");
                if(i>0){
                    require(!Rect.intersects(bounds[i-1],bounds[i]),"Compose dock overlap");
                    require(Math.max(bounds[i-1].top,bounds[i].top)<Math.min(bounds[i-1].bottom,bounds[i].bottom),"Compose dock same row");
                }
            }
        }finally{
            root.recycle();
            for(List<AccessibilityNodeInfo> nodes:hits)for(AccessibilityNodeInfo node:nodes)node.recycle();
        }
        require(Math.abs(bounds[2].centerX()-(bounds[0].centerX()+bounds[4].centerX())/2)<=3,"search centered");
        return bounds;
    }
    private Rect[] inspectComposeDock(boolean rtl,int selected)throws Exception{
        return inspectComposeDock(rtl,selected,false);
    }
    private Rect[] inspectComposeDock(boolean rtl,int selected,boolean directionTransition)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+3000;
        Rect[] previous=null;
        int observations=0;
        do{
            Rect[] bounds=readFreshComposeDock(selected);
            observations++;
            boolean orderRtl=true,orderLtr=true;
            for(int i=1;i<bounds.length;i++){
                orderRtl&=bounds[i-1].centerX()>bounds[i].centerX();
                orderLtr&=bounds[i-1].centerX()<bounds[i].centerX();
            }
            require(orderRtl||orderLtr,"Compose dock incoherent direction/order");
            boolean matches=rtl?orderRtl:orderLtr;
            if(!matches){
                // Only explicit direction switch may await old coherent
                // orientation. Other assertions remain strict; no retap.
                require(directionTransition,"Compose dock direction/order");
                Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_DIRECTION_PENDING rtl="+rtl+" selected="+selected+
                    " observation="+observations+" bounds="+Arrays.toString(bounds));
                previous=null;
            }else if(!directionTransition||Arrays.equals(previous,bounds)){
                require(!directionTransition||SystemClock.elapsedRealtime()<=deadline,"Compose dock direction settle deadline");
                if(directionTransition)Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_DIRECTION_STABLE rtl="+rtl+
                    " selected="+selected+" observations="+observations+" stableFrames=2");
                Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_FRAME rtl="+rtl+" selected="+selected+" bounds="+Arrays.toString(bounds));
                return bounds;
            }else previous=bounds;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Compose dock direction/order did not settle rtl="+rtl+" selected="+selected+" observations="+observations);
    }
    private void privateComposeDock(Context ctx,int ui)throws Exception{
        String activity="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
        String[] keys={"home","categories","search","downloads","account"};
        setStage("private-compose-dock");
        // Explicit test task; extras do not distinguish existing task roots.
        // Avoid reusing the baseline renderer instance and changing its intent.
        ctx.startActivity(new Intent().setClassName(PKG,activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK).putExtra("cp_dock_preview",true));
        find("CP_DOCK_PREVIEW_READY",45000).recycle();
        find("PID: "+ui,15000).recycle();
        find("CP_DOCK_PREVIEW_LAYOUT RTL motion=on",15000).recycle();
        find("CP_DOCK_PREVIEW_SELECTED home requests=0",15000).recycle();
        // Preserve the actual first frame even if a semantic assertion fails.
        shell("screencap -p /data/local/tmp/cp-private-dock-rtl-home.png");
        requireLightTextOnDarkBackground("CP_DOCK_PREVIEW_READY");
        Rect[] b=inspectComposeDock(true,0);
        int count=0,current=0;
        for(int i:new int[]{1,2,4,0,3}){
            // Fresh focused preview and the previous acknowledged state just
            // before each real tap; never resend a missed tap.
            b=inspectComposeDock(true,current);
            Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_TAP key="+keys[i]+" x="+b[i].centerX()+" y="+b[i].centerY()+" once=true");
            shell("input tap "+b[i].centerX()+" "+b[i].centerY());
            count++;
            find("CP_DOCK_PREVIEW_SELECTED "+keys[i]+" requests="+count,15000).recycle();
            b=inspectComposeDock(true,i);
            current=i;
            if(i==2||i==3){
                SystemClock.sleep(250); // capture after the bounded 180 ms indicator animation
                shell("screencap -p /data/local/tmp/cp-private-dock-rtl-"+keys[i]+".png");
            }
        }
        clickText("CP_DOCK_DIRECTION");
        find("CP_DOCK_PREVIEW_LAYOUT LTR motion=on",15000).recycle();
        b=inspectComposeDock(false,3,true);
        clickText("CP_DOCK_MOTION");
        find("CP_DOCK_PREVIEW_LAYOUT LTR motion=off",15000).recycle();
        b=inspectComposeDock(false,3);
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_TAP key=account x="+b[4].centerX()+" y="+b[4].centerY()+" once=true");
        shell("input tap "+b[4].centerX()+" "+b[4].centerY());
        find("CP_DOCK_PREVIEW_SELECTED account requests=6",15000).recycle();
        inspectComposeDock(false,4);
        shell("screencap -p /data/local/tmp/cp-private-dock-ltr-account.png");
        clickText("CP_DOCK_CLOSE");
        // Return to previous private renderer; no Home/owner route was dispatched.
        find("CP_SAME_PACKAGE_COMPOSE_READY",30000).recycle();
        requireFocused(activity);
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true");
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true");
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared");
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified");
        Log.i(TAG,"CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true");
    }

    @Override public void onStart(){
        Bundle result=new Bundle();
        try {
            guardSelfTest();
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            setStage("startup-provider");
            Context ctx=getTargetContext();
            require("com.cinemana.pro".equals(ctx.getPackageName()),"wrong package");
            require("com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"old Application not preserved");
            int main=android.os.Process.myPid();
            Uri uri=Uri.parse("content://com.cinemana.pro.cp-nativeui-gate");
            Bundle b=null;
            long readyDeadline=SystemClock.elapsedRealtime()+10000;
            do {
                b=ctx.getContentResolver().call(uri,"snapshot",null,null);
                if(b!=null&&b.getBoolean("ready"))break;
                SystemClock.sleep(100);
            } while(SystemClock.elapsedRealtime()<readyDeadline);
            require(b!=null&&b.getBoolean("ready"),"startup order");
            require("cp.nativegate.NativeGateApplication".equals(b.getString("application")),"wrong UI Application");
            int ui=b.getInt("pid");
            require(ui>0&&ui!=main,"UI PID not independent");
            setStage("diagnostic-activity");
            Intent i=new Intent().setClassName(PKG,"cp.nativegate.NativeGateActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            find("CP_SAME_PACKAGE_NATIVEUI_READY "+ui,45000).recycle();
            Bundle after=ctx.getContentResolver().call(Uri.parse("content://com.cinemana.pro.cp-nativeui-gate"),"snapshot",null,null);
            require(after!=null&&after.getBoolean("ready")&&after.getInt("pid")==ui,"UI process changed");
            String markerResult="CP_NATIVEUI_FACTORY_IN_PACKAGE_PASS main="+main+" ui="+ui+"\n";
            if(renderer){
                setStage("compose-launch");
                ctx.startActivity(new Intent().setClassName("com.cinemana.pro","com.alwansan.cinemana.composelab.NativeUiProbeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                find("CP_SAME_PACKAGE_COMPOSE_READY",45000).recycle();
                requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                setStage("compose-content");
                find("PID: "+ui,15000).recycle();
                find("CP_COMPOSE_ROW_1",15000).recycle();
                find("CP_COMPOSE_COUNT_0",15000).recycle();
                setStage("compose-click");
                clickText("CP_COMPOSE_INCREMENT");
                find("CP_COMPOSE_COUNT_1",15000).recycle();
                clickText("CP_COMPOSE_INCREMENT");
                find("CP_COMPOSE_COUNT_2",15000).recycle();
                requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                Bundle rendered=ctx.getContentResolver().call(uri,"snapshot",null,null);
                require(rendered!=null&&rendered.getBoolean("ready")&&rendered.getInt("pid")==ui,"renderer changed UI process");
                markerResult+="CP_SAME_PACKAGE_COMPOSE_RENDER_PASS main="+main+" ui="+ui+" clicks=2 rows=48_fixture\n";
                try{privateComposeDock(ctx,ui);}
                catch(Throwable t){
                    try{shell("screencap -p /data/local/tmp/cp-private-dock-failure.png");}catch(Throwable ignored){}
                    throw t;
                }
                markerResult+="CP_PRIVATE_COMPOSE_DOCK_NAMED_TABS_PASS labels=5 unselectedActions=4 selectedActionSuppressed=true\n";
                markerResult+="CP_PRIVATE_COMPOSE_DOCK_LEAF_PASS labels=5 descendants=cleared realSelectable=true\n";
                markerResult+="CP_PRIVATE_COMPOSE_DOCK_DIRECTION_FRESH_PASS transitions=1 stableFrames=2 cache=cleared\n";
                markerResult+="CP_PRIVATE_COMPOSE_DOCK_FOCUS_READY_PASS previewWindow=verified taps=6 contrast=verified\n";
                markerResult+="CP_PRIVATE_COMPOSE_DOCK_PASS routes=5 rtl=ltr requests=6 motionOff=observed close=verified previewOnly=true\n";
            }
            if(ownerUi){
                require(renderer,"owner UI requires baseline renderer test");
                setStage("title-sync-mapping");
                titleSyncMapping();
                markerResult+="CP_TITLE_SYNC_MAPPING_PASS cases=8 exact_binding=verified blank=preserved nonblank=unchanged\n";
                setStage("real-owner-group-read");
                groupReadArt(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_READ_PASS rows=26 pages=24,2 repeated_keys=verified rollback=verified\n";
                setStage("real-owner-group-members-core");
                groupMembersArt(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MEMBERS_CORE_PASS pages=24,2 duplicate=verified empty=verified rawRejected=verified stale=verified back=verified rollback=verified\n";
                setStage("real-owner-member-long-name");
                groupMembersLongNameArt(ctx);
                markerResult+="CP_REAL_OWNER_MEMBER_LONG_NAME_PASS bytes=4096,4097 exactSuffix=verified boundedDisplay=verified oversizeDenied=verified rollback=verified\n";
                setStage("real-owner-group-create-core");
                groupCreateArt(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_CREATE_CORE_PASS invalid=verified borrowedTxRejected=verified duplicateIds=verified cleanup=verified\n";
                setStage("real-owner-group-mutation-core");
                groupMutationArt(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MUTATION_CORE_PASS worker=verified confirmation=verified cancel=verified stale=verified bound=verified delete=verified image=verified file=verified cleanup=verified\n";
                setStage("real-owner-item-membership-core");
                itemMembershipArt(ctx);
                markerResult+="CP_REAL_OWNER_ITEM_MEMBERSHIP_CORE_PASS worker=verified capabilities=verified cancel=verified stale=verified retired=verified move=verified unassign=verified assign=verified memberRoute=verified file=verified cleanup=verified\n";
                setStage("real-owner-item-membership-ipc");
                itemMembershipIpc(ctx);
                markerResult+="CP_REAL_OWNER_ITEM_MEMBERSHIP_IPC_PASS exactPayload=verified capabilities=verified back=verified cancel=verified stale=verified retired=verified foreign=verified replay=verified move=verified unassign=verified assign=verified memberRoute=verified file=verified cleanup=verified\n";
                setStage("real-owner-group-mutation-ipc");
                groupMutationIpc(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MUTATION_IPC_PASS exactPayload=verified replay=verified cancel=verified stale=verified retired=verified delete=verified file=verified cleanup=verified\n";
                setStage("real-owner-group-ui");
                groupUi(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_UI_PASS rows=26 pages=24,2 empty=verified return=verified cleanup=verified noPollAfterClose=11500ms\n";
                setStage("real-owner-group-members-ipc");
                groupMembersIpc(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MEMBERS_IPC_PASS pages=24,2 duplicate=verified empty=verified exactPayload=verified replay=verified stale=verified back=verified same_data=verified cleanup=verified\n";
                setStage("real-owner-group-members-ui");
                groupMembersUi(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MEMBERS_UI_PASS duplicate=verified exactMembers=verified emptyToast=verified back=verified noPollAfterBack=11500ms same_data=verified cleanup=verified\n";
                setStage("real-owner-group-create-ipc");
                groupCreateIpc(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_CREATE_IPC_PASS exactPayload=verified replay=verified stale=verified firstRequired=verified commit=verified cleanup=verified\n";
                setStage("real-owner-group-create-ui");
                groupCreateUi(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_CREATE_UI_PASS invalid=verified cancel=verified duplicateIds=verified same_data=verified exactClose=verified cleanup=verified\n";
                setStage("real-owner-group-mutation-ui");
                groupMutationUi(ctx);
                markerResult+="CP_REAL_OWNER_GROUP_MUTATION_UI_PASS cancel=verified back=verified rename=verified stale=verified unsupported=verified delete=verified empty=verified exactClose=verified file=verified cleanup=verified\n";
                setStage("real-owner-item-membership-ui");
                itemMembershipUi(ctx);
                markerResult+="CP_REAL_OWNER_ITEM_MEMBERSHIP_UI_PASS picker=verified cancel=verified back=verified stale=verified move=verified unassign=verified assign=verified destinationCard=verified exactMembers=verified noReplay=verified exactClose=verified file=verified cleanup=verified\n";
                setStage("real-owner-ui");
                Intent real=new Intent().setClassName(PKG,"com.alwansan.cinemana.composelab.NativeUiProbeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cp_real_owner",true);
                ctx.startActivity(real);
                find("CP_REAL_OWNER_UI_OBSERVED",45000).recycle();
                find("PID: "+main,15000).recycle();
                find("صفحة 1 · 0 عنصر",15000).recycle();
                find("Reply: 1",15000).recycle();
                clickText("تحديث");
                find("Reply: 2",15000).recycle();
                find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
                find("صفحة 1 · 0 عنصر",15000).recycle();
                requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                Bundle realAfter=ctx.getContentResolver().call(uri,"snapshot",null,null);
                require(realAfter!=null&&realAfter.getBoolean("ready")&&realAfter.getInt("pid")==ui,"owner UI changed process");
                markerResult+="CP_REAL_OWNER_COMPOSE_UI_PASS owner="+main+" ui="+ui+" first=0 refresh=0 serial=2\n";
                if(populatedUi){
                    setStage("real-owner-ui-populated");
                    UiFixture fixture=new UiFixture(ctx);
                    try{
                        fixture.seed();
                        clickText("تحديث");
                        find("Reply: 3",15000).recycle();
                        find("صفحة 1 · 4 عنصر",15000).recycle();
                        find("عنصر 1 · 250/1000 · PROGRESS · OBSERVED",15000).recycle();
                        find("عنصر 2 · 1000/1000 · COMPLETED · OBSERVED",15000).recycle();
                        find("عنصر 3 · -1/-1 · UNKNOWN · CONFLICT",15000).recycle();
                        find("عنصر 4 · -1/-1 · UNKNOWN · NO_TRANSPORT_ROW",15000).recycle();
                        fixture.advance();
                        clickText("تحديث");
                        find("Reply: 4",15000).recycle();
                        find("عنصر 1 · 750/1000 · PROGRESS · OBSERVED",15000).recycle();
                        find("عنصر 3 · -1/-1 · UNKNOWN · CONFLICT",15000).recycle();
                    }finally{fixture.cleanup();}
                    clickText("تحديث");
                    find("Reply: 5",15000).recycle();
                    find("صفحة 1 · 0 عنصر",15000).recycle();
                    find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
                    requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                    markerResult+="CP_REAL_OWNER_COMPOSE_POPULATED_PASS rows=4 progress=250,750 collision=1 missing=1 cleanup=verified serial=5\n";
                    if(pressureUi){
                        setStage("real-owner-ui-paired-pressure");
                        UiFixture large=new UiFixture(ctx);
                        String idle,loaded;
                        try{
                            large.seedLarge();
                            clickText("تحديث");find("Reply: 6",15000).recycle();
                            find("صفحة 1 · 24 عنصر",15000).recycle();
                            find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
                            find("CP_COMPOSE_COUNT_0",15000).recycle();
                            idle=pairedActions(6,0,null);
                            loaded=pressure(large);
                            requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                            Bundle same=ctx.getContentResolver().call(uri,"snapshot",null,null);
                            require(same!=null&&same.getInt("pid")==ui,"pressure UI process changed");
                        }finally{large.cleanup();}
                        clickText("تحديث");find("Reply: 23",15000).recycle();
                        find("صفحة 1 · 0 عنصر",15000).recycle();
                        find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
                        markerResult+="CP_REAL_OWNER_PRESSURE_IDLE "+idle+"\n";
                        markerResult+="CP_REAL_OWNER_PRESSURE_LOAD "+loaded+"\n";
                        markerResult+="CP_REAL_OWNER_PRESSURE_PASS rows=452 page=24 actions=16 cleanup=verified serial=23\n";
                        setStage("real-download-presentation");
                        Pattern closedPattern=Pattern.compile("CP_OWNER_AUTO_CLOSED session=([a-f0-9]+)");
                        java.util.Set<String> previouslyClosed=new java.util.HashSet<>();
                        java.util.regex.Matcher priorClose=closedPattern.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'"));
                        while(priorClose.find())previouslyClosed.add(priorClose.group(1));
                        UiFixture screen=new UiFixture(ctx);
                        try{
                            screen.seed();
                            Intent present=new Intent().setClassName(PKG,"com.alwansan.cinemana.composelab.NativeUiProbeActivity")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true);
                            ctx.startActivity(present);
                            find("التنزيلات",45000).recycle();
                            find("CP disposable UI 1",15000).recycle();
                            find("25%",15000).recycle();
                            find("اكتمل النقل · لم تثبت جاهزية الملف",15000).recycle();
                            find("تعارض بيانات النقل",15000).recycle();
                            find("حالة النقل غير متاحة",15000).recycle();
                            screen.advance();
                            // No refresh click: only a new owner response can expose 75%.
                            find("75%",15000).recycle();
                            require(shell("logcat -d -s CPOwnerAuto:I '*:S'").contains("CP_OWNER_AUTO_BEGIN session="),"automatic request evidence");
                            requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                        }finally{screen.cleanup();}
                        // Auto refresh must also observe removal, without a manual click.
                        find("لا توجد تنزيلات",20000).recycle();
                        clickText("إغلاق");
                        long closedDeadline=SystemClock.elapsedRealtime()+10000;
                        String session=null;
                        do{
                            String autoLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
                            java.util.regex.Matcher closeLog=closedPattern.matcher(autoLog);
                            while(closeLog.find()){
                                String candidate=closeLog.group(1);
                                if(previouslyClosed.contains(candidate))continue;
                                String begin="CP_OWNER_AUTO_BEGIN session="+candidate+" serial=";
                                if(autoLog.substring(0,closeLog.start()).contains(begin)){
                                    require(session==null,"multiple newly closed polling sessions");
                                    session=candidate;
                                }
                            }
                            if(session!=null)break;
                            SystemClock.sleep(100);
                        }while(SystemClock.elapsedRealtime()<closedDeadline);
                        require(session!=null,"auto client closure with matching polling evidence");
                        // Empty-page idle interval is 10 seconds; observe beyond it.
                        SystemClock.sleep(11500);
                        String afterClose=shell("logcat -d -s CPOwnerAuto:I '*:S'");
                        int stop=afterClose.lastIndexOf("CP_OWNER_AUTO_CLOSED session="+session);
                        require(stop>=0&&!afterClose.substring(stop).contains("CP_OWNER_AUTO_BEGIN session="+session+" serial="),"poll after close");
                        markerResult+="CP_REAL_DOWNLOAD_PRESENTATION_PASS titles=verified progress=25,75 completion=transport_only conflict=verified cleanup=verified\n";
                        markerResult+="CP_REAL_DOWNLOAD_AUTO_REFRESH_PASS progress=25,75 empty=observed manualClicks=0 close=verified noPollAfterClose=11500ms\n";
                        if(remuxUi){
                            setStage("x86-android-ffmpeg-remux-pressure");
                            markerResult+=remuxPressure(ctx,ui)+"\n";
                            clickText("تحديث");
                            find("صفحة 1 · 0 عنصر",15000).recycle();
                            markerResult+="CP_X86_REMUX_CLEANUP_PASS\n";
                            markerResult+=remuxPresentation(ctx,ui)+"\n";
                        }
                    }
                }
            }
            if(ownerUi&&populatedUi){
                setStage("real-owner-ipc-keyshift");
                // Only the offline API35 disposable emulator. Previous visible
                // renderer tests have finished; probe may take the service lease.
                UiFixture shift=new UiFixture(ctx);
                try {
                    shift.seed();
                    Uri proof=Uri.parse("content://com.cinemana.pro.cp-real-owner-ipc-probe");
                    Bundle before=ctx.getContentResolver().call(proof,"probe-key",null,null);
                    require(before!=null&&before.getInt("rows")==4&&before.getInt("index")==0&&
                        before.getInt("ownerPid")==main&&before.getInt("uiPid")==ui,"IPC pre-shift fixture");
                    String stable=before.getString("key");
                    require(stable!=null&&stable.matches("[0-9a-f]{64}"),"pre-shift opaque HMAC");
                    shift.addEarlier();
                    Bundle afterKey=ctx.getContentResolver().call(proof,"probe-key",null,null);
                    require(afterKey!=null&&afterKey.getInt("rows")==5&&afterKey.getInt("index")==1&&
                        afterKey.getInt("ownerPid")==main&&afterKey.getInt("uiPid")==ui&&
                        stable.equals(afterKey.getString("key")),"IPC key changed after real Room row insertion");
                } finally {shift.cleanup();}
                markerResult+="CP_REAL_OWNER_IPC_KEYS_SHIFT_PASS rows=4,5 index=0,1 stable=verified cleanup=verified\n";
            }
            if(ownerUi&&populatedUi){
                setStage("real-owner-compose-keyset-shift");
                // Android 15 offline emulator only. This is a separate,
                // scoped real owner Room fixture, never a production dataset.
                UiFixture visibleShift=new UiFixture(ctx);
                try{
                    visibleShift.seed();
                    Intent screen=new Intent().setClassName(PKG,"com.alwansan.cinemana.composelab.NativeUiProbeActivity")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("cp_real_owner",true);
                    ctx.startActivity(screen);
                    find("CP_REAL_OWNER_UI_OBSERVED",45000).recycle();
                    find("Reply: 1",15000).recycle();
                    find("صفحة 1 · 4 عنصر",15000).recycle();
                    find("عنصر 1 · 250/1000 · PROGRESS · OBSERVED",15000).recycle();
                    visibleShift.addEarlier();
                    clickText("تحديث");
                    find("Reply: 2",15000).recycle();
                    find("صفحة 1 · 5 عنصر",15000).recycle();
                    find("عنصر 1 · -1/-1 · UNKNOWN · NO_TRANSPORT_ROW",15000).recycle();
                    find("عنصر 2 · 250/1000 · PROGRESS · OBSERVED",15000).recycle();
                    find("عنصر 3 · 1000/1000 · COMPLETED · OBSERVED",15000).recycle();
                    requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                } finally {visibleShift.cleanup();}
                clickText("تحديث");
                find("Reply: 3",15000).recycle();
                find("صفحة 1 · 0 عنصر",15000).recycle();
                find("CP_REAL_OWNER_UI_OBSERVED",15000).recycle();
                markerResult+="CP_REAL_OWNER_COMPOSE_KEYSET_SHIFT_PASS rows=4,5,0 index=0,1 progress=250 cleanup=verified\n";
            }
            if(ownerUi){
                // Open the legacy Fragment after the disposable Room workloads have cleaned up.
                // Its existing lifecycle workers are outside the synthetic workload's control.
                setStage("home-compose-downloads-entry");
                String home = "com.shabakaty.cinemana.ui.home_activity.HomeActivity";
                Application dockApp=(Application)ctx.getApplicationContext();
                HomeDockObserver dockObserver=new HomeDockObserver();
                runOnMainSync(()->dockApp.registerActivityLifecycleCallbacks(dockObserver));
                try{
                ctx.startActivity(new Intent().setClassName(PKG,home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                find("التنزيلات",45000).recycle();
                requireFocused(home);
                requireHomeDockOrder(home,"before");
                HomeDockState dock=awaitHomeDock(dockObserver,0,"home");
                tapHomeDock(dock,2);
                find("التصفية",15000).recycle();
                dock=awaitHomeDock(dockObserver,2,"search");
                tapHomeDock(dock,4);
                find("الاعدادات",15000).recycle();
                dock=awaitHomeDock(dockObserver,4,"account");
                tapHomeDock(dock,0);
                dock=awaitHomeDock(dockObserver,0,"home-return");
                Log.i(TAG,"CP_HOME_DOCK_ACCOUNT_ROUTE_PASS search=observed account=observed home=observed avatarOwner=account");
                markerResult+="CP_HOME_DOCK_ACCOUNT_ROUTE_PASS search=observed account=observed home=observed avatarOwner=account\n";
                clickText("التنزيلات");
                find("تحديث تلقائي · آخر قراءة من محرك التنزيل",45000).recycle();
                requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                requireLightTextOnDarkBackground("التنزيلات");
                requireLightTextOnDarkBackground("تحديث تلقائي · آخر قراءة من محرك التنزيل");
                requireLightTextOnDarkBackground("لا توجد تنزيلات");
                markerResult+="CP_DOWNLOADS_TEXT_CONTRAST_PASS title=status=empty=readable\n";
                clickText("إغلاق");
                requireFocused(home);
                find("التنزيلات",30000).recycle();
                requireHomeDockOrder(home,"after");
                awaitHomeDock(dockObserver,0,"downloads-closed");
                actualHomeMountGate(dockObserver);
                markerResult+="CP_ACTUAL_HOME_COMPOSE_DOCK_PASS routes=5 taps=6 back=observed reselect=dispatched legacy=restored avatar=guest-source\n";
                }finally{runOnMainSync(()->dockApp.unregisterActivityLifecycleCallbacks(dockObserver));}
                markerResult+="CP_HOME_DOCK_RTL_ORDER_PASS stages=before,after\n";
                markerResult+="CP_HOME_COMPOSE_DOWNLOADS_PASS open=bottom_navigation close=home\n";
                setStage("downloads-preview-entry");
                String downloads = "com.shabakaty.cinemana.ui.downloads.DownloadsActivity";
                ctx.startActivity(new Intent().setClassName(PKG,downloads).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                clickText("معاينة التنزيلات");
                find("التنزيلات",45000).recycle();
                find("تحديث تلقائي · آخر قراءة من محرك التنزيل",45000).recycle();
                requireFocused("com.alwansan.cinemana.composelab.NativeUiProbeActivity");
                clickText("إغلاق");
                find("معاينة التنزيلات",30000).recycle();
                requireFocused(downloads);
                markerResult+="CP_DOWNLOADS_COMPOSE_PREVIEW_ENTRY_PASS open=toolbar close=legacy\n";
            }
            result.putString("stream",markerResult);
            finish(Activity.RESULT_OK,result);
        } catch(Throwable t){diagnose();Log.e(TAG,"Gate failed",t);result.putString("stream","CP_NATIVEUI_FACTORY_IN_PACKAGE_FAIL "+android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);}
    }
}
