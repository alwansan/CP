
    private static final String UNKNOWN_WARNING="نتيجة نقل العنصر غير مؤكدة. أغلق القائمة وراجع العضوية قبل أي محاولة جديدة.";
    private static final String UNKNOWN_COMPONENT="com.alwansan.cinemana.composelab.NativeUiProbeActivity";
    private java.lang.reflect.Field unknownField(Class<?> type,String name)throws Exception{
        java.lang.reflect.Field f=type.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private void unknownMissing(String text)throws Exception{
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"terminal tree");
        try{
            AccessibilityNodeInfo n=walk(root,text,0,new int[]{1024});
            if(n!=null){n.recycle();throw new AssertionError("unexpected terminal affordance "+text);}
        }finally{root.recycle();}
    }
    private void unknownBlocked(String text)throws Exception{
        AccessibilityNodeInfo node=find(text,5000);
        try{
            while(node!=null){
                require(!(node.isClickable()&&node.isEnabled()),"enabled terminal action "+text);
                AccessibilityNodeInfo parent=node.getParent();node.recycle();node=parent;
            }
        }finally{if(node!=null)node.recycle();}
    }
    private void unknownTerminal()throws Exception{
        find(UNKNOWN_WARNING,5000).recycle();
        find("تعذر تحديث البيانات",5000).recycle();
        find("صفحة 0 · 0 عنصر",5000).recycle();
        requireFocused(UNKNOWN_COMPONENT);
        for(String text:new String[]{"العناصر","المجموعات","الأولى","التالي","تحديث"})unknownBlocked(text);
        for(String text:new String[]{"إعادة الاتصال",ITEM_UI_ACTION,"تأكيد نقل العنصر","مراجعة نقل العنصر","تم تغيير عضوية العنصر","CP disposable UI 2"})unknownMissing(text);
    }
    private void unknownCapture(String label,String text)throws Exception{
        itemUiCapture("unknown-"+label,text);
    }
    // No production fault hook: only the separate same-signed instrumentation
    // can hold a bounded task on the existing owner executor. Read private app
    // fields solely for ticket/lease witnesses; do not change them or log tokens.
    private void itemMembershipUnknown(Context ctx)throws Exception{
        setStage("item-unknown-fixture");
/* FIXTURE_SETUP */
        ctx.startActivity(new Intent().setClassName(PKG,UNKNOWN_COMPONENT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
        find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(UNKNOWN_COMPONENT);
        unknownCapture("items","CP disposable UI 2");
        itemUiOpen(true);
        itemUiPrepare(bName,aName,bName,"unknown-dialog");
        Class<?> service=Class.forName("cp.realowner.RealOwnerService");
        java.util.concurrent.ExecutorService executor=(java.util.concurrent.ExecutorService)unknownField(service,"READER").get(null);
        Object reads=unknownField(service,"processReads").get(null);
        require(reads!=null&&executor!=null&&!executor.isShutdown(),"existing owner singleton");
        Class<?> rc=reads.getClass();
        Object session=unknownField(rc,"session").get(reads);
        Class<?> sc=session.getClass();
        java.lang.reflect.Field active=unknownField(sc,"active"),pending=unknownField(sc,"pendingItem"),
            attached=unknownField(sc,"attached"),generation=unknownField(sc,"generation"),lastSerial=unknownField(sc,"lastSerial"),
            lease=unknownField(rc,"current");
        long ownerGeneration;
        synchronized(reads){synchronized(session){
            require(attached.getBoolean(session)&&lease.get(reads)!=null&&pending.get(session)!=null&&active.get(session)==null,"real prepared live ticket lane");
            ownerGeneration=generation.getLong(session);
        }}
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-unknown-prepared");
        java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Future<?> hold=executor.submit(()->{
            require("cp-owner-read".equals(Thread.currentThread().getName()),"existing owner worker");
            entered.countDown();
            try{require(release.await(45,java.util.concurrent.TimeUnit.SECONDS),"bounded hold expired");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
        });
        Object ticket=null;
        long serial=-1;
        String uiSession=null;
        try{
            require(entered.await(5,java.util.concurrent.TimeUnit.SECONDS),"worker barrier entered");
            setStage("item-unknown-actual-confirm");
            long clickAt=SystemClock.elapsedRealtime();
            clickEnabledText("تأكيد نقل العنصر");
            long admittedDeadline=SystemClock.elapsedRealtime()+5000;
            do{
                synchronized(reads){synchronized(session){ticket=active.get(session);}}
                if(ticket!=null)break;
                SystemClock.sleep(25);
            }while(SystemClock.elapsedRealtime()<admittedDeadline);
            require(ticket!=null,"actual confirmation not admitted");
            Class<?> tc=ticket.getClass();
            java.lang.reflect.Field confirmation=unknownField(tc,"itemConfirmation"),started=unknownField(tc,"started"),
                ticketSerial=unknownField(tc,"serial"),ticketGeneration=unknownField(tc,"generation");
            synchronized(reads){synchronized(session){
                serial=ticketSerial.getLong(ticket);
                require(active.get(session)==ticket&&attached.getBoolean(session)&&lease.get(reads)!=null&&
                    ticketGeneration.getLong(ticket)==ownerGeneration&&lastSerial.getLong(session)==serial&&serial>0&&
                    confirmation.get(ticket)!=null&&!started.getBoolean(ticket)&&pending.get(session)==null,"admitted actual confirm not started");
            }}
            String events=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher cm=Pattern.compile("CP_OWNER_ITEM_BEGIN session=([a-f0-9]+) serial="+serial+" step=CONFIRM(?=\\s|$)").matcher(events);
            require(cm.find(),"client confirm marker matches ticket");uiSession=cm.group(1);require(!cm.find(),"exact one confirm");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_ADMITTED_PASS serial="+serial+" generation="+ownerGeneration+" ownerPid="+android.os.Process.myPid()+" started=false");
            unknownCapture("pending","جارٍ تنفيذ نقل العنصر");
            setStage("item-unknown-await-client-deadline");
            find(UNKNOWN_WARNING,25000).recycle();
            long elapsed=SystemClock.elapsedRealtime()-clickAt;
            require(elapsed>=11000&&elapsed<=35000,"actual default deadline "+elapsed);
            unknownTerminal();unknownCapture("warning",UNKNOWN_WARNING);
            // DETACH travels on the unchanged service control lane, which
            // remains responsive while the owner worker is held.
            long detachDeadline=SystemClock.elapsedRealtime()+5000;
            boolean detached=false;
            do{
                synchronized(reads){synchronized(session){
                    detached=lease.get(reads)==null&&!attached.getBoolean(session);
                    require(generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial,"no replacement generation/serial");
                }}
                if(detached)break;
                SystemClock.sleep(50);
            }while(SystemClock.elapsedRealtime()<detachDeadline);
            require(detached,"client did not retire transport");
            synchronized(reads){synchronized(session){
                require(active.get(session)==ticket&&!started.getBoolean(ticket),"retired queued confirm still blocked");
            }}
            require(!hold.isDone(),"fault barrier released prematurely");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_TIMEOUT_PASS elapsedMs="+elapsed+" detached=verified noReply=verified");
            mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-unknown-timeout");
        }finally{
            release.countDown();
            hold.get(8,java.util.concurrent.TimeUnit.SECONDS);
            executor.submit(()->{}).get(8,java.util.concurrent.TimeUnit.SECONDS);
        }
        setStage("item-unknown-retired-drain");
        synchronized(reads){synchronized(session){
            require(active.get(session)==null&&!attached.getBoolean(session)&&lease.get(reads)==null&&
                generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial,"retired confirm drained without replacement");
        }}
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-unknown-drained");
        long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        unknownTerminal();unknownCapture("stable",UNKNOWN_WARNING);
        String events=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        Map<String,Integer> counts=new TreeMap<>();
        String confirm="CP_OWNER_ITEM_BEGIN session="+uiSession+" serial="+serial+" step=CONFIRM";
        int stop=events.lastIndexOf(confirm);require(stop>=0,"confirm log retained");
        for(String line:events.split("\\n")){
            if(line.contains("CP_OWNER_ITEM_BEGIN session=")){
                require(line.contains("session="+uiSession+" "),"unexpected item session");
                String step=line.substring(line.lastIndexOf(" step=")+6).trim();
                counts.put(step,counts.getOrDefault(step,0)+1);
            }
        }
        Map<String,Integer> wanted=new TreeMap<>();wanted.put("OPEN",1);wanted.put("PREPARE",1);wanted.put("CONFIRM",1);
        require(counts.equals(wanted),"no command replay "+counts);
        String after=events.substring(stop+confirm.length());
        require(!after.contains("CP_OWNER_ITEM_RESULT")&&!after.contains("CP_OWNER_ITEM_BEGIN")&&!after.contains("CP_OWNER_AUTO_BEGIN")&&
            !after.contains("CP_OWNER_GROUP_READ_BEGIN")&&!after.contains("CP_OWNER_MEMBER_BEGIN"),"no result, retry or polling after confirm");
        synchronized(reads){synchronized(session){
            require(generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial&&lease.get(reads)==null&&active.get(session)==null,"no reconnect or fresh read");
        }}
        require(SystemClock.elapsedRealtime()-at>=11500,"terminal observation interval");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_NO_REPLAY_PASS commands="+counts+" observedMs="+(SystemClock.elapsedRealtime()-at)+" noFallback=verified");
        clickEnabledText("إغلاق");
        String closed="CP_OWNER_AUTO_CLOSED session="+uiSession;
        long closeDeadline=SystemClock.elapsedRealtime()+10000;String closeLog="";
        do{
            closeLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            if(closeLog.contains(closed))break;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<closeDeadline);
        require(closeLog.contains(closed),"actual terminal client closed");
        at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        closeLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        int closeAt=closeLog.lastIndexOf(closed);require(closeAt>=0,"close marker retained");
        String tail=closeLog.substring(closeAt);
        require(!tail.contains("CP_OWNER_ITEM_BEGIN")&&!tail.contains("CP_OWNER_AUTO_BEGIN")&&!tail.contains("CP_OWNER_GROUP_READ_BEGIN")&&
            !tail.contains("CP_OWNER_MEMBER_BEGIN"),"no post-close polling");
        synchronized(reads){synchronized(session){
            require(generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial&&lease.get(reads)==null&&active.get(session)==null,"no post-close reconnect");
        }}
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-unknown-closed");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_CLOSE_PASS observedMs="+(SystemClock.elapsedRealtime()-at));
/* FIXTURE_CLEANUP */

    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            guardSelfTest();
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            setStage("item-unknown-startup");
            Uri uri=Uri.parse("content://com.cinemana.pro.cp-nativeui-gate");
            // Provider publication may precede Application.onCreate.
            // Use the existing proven bounded startup gate, never bypass readiness.
            Bundle b=null;
            int attempts=0;
            long readyDeadline=SystemClock.elapsedRealtime()+10000;
            do{
                b=ctx.getContentResolver().call(uri,"snapshot",null,null);
                attempts++;
                if(b!=null&&b.getBoolean("ready"))break;
                SystemClock.sleep(100);
            }while(SystemClock.elapsedRealtime()<readyDeadline);
            Log.i(TAG,"CP_ITEM_UNKNOWN_STARTUP_SNAPSHOT attempts="+attempts+" ready="+(b!=null&&b.getBoolean("ready"))+
                " pid="+(b==null?0:b.getInt("pid"))+" application="+(b==null?"none":b.getString("application")));
            require(b!=null&&b.getBoolean("ready"),"startup order");
            require("cp.nativegate.NativeGateApplication".equals(b.getString("application")),"wrong UI Application");
            int owner=android.os.Process.myPid(),ui=b.getInt("pid");
            require(ui>0&&ui!=owner,"UI PID not independent");
            setStage("item-unknown-diagnostic-activity");
            ctx.startActivity(new Intent().setClassName(PKG,"cp.nativegate.NativeGateActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            find("CP_SAME_PACKAGE_NATIVEUI_READY "+ui,45000).recycle();
            requireFocused("cp.nativegate.NativeGateActivity");
            Bundle after=ctx.getContentResolver().call(uri,"snapshot",null,null);
            require(after!=null&&after.getBoolean("ready")&&after.getInt("pid")==ui&&
                "cp.nativegate.NativeGateApplication".equals(after.getString("application")),"UI process changed before fixture");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_PROCESS_PASS owner="+owner+" ui="+ui);
            itemMembershipUnknown(ctx);
            result.putString("stream","CP_REAL_OWNER_ITEM_UNKNOWN_MODE_PASS actualClient=verified admitted=verified timeout=verified retired=verified noReplay=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();shell("screencap -p /data/local/tmp/cp-owner-item-ui-unknown-failure.png");}catch(Throwable ignored){}
            Log.e(TAG,"CP_REAL_OWNER_ITEM_UNKNOWN_MODE_FAIL",t);
            result.putString("stream","CP_REAL_OWNER_ITEM_UNKNOWN_MODE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
