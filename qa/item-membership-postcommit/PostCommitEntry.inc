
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
        itemUiCapture("postcommit-"+label,text);
    }
    // Disposable test only. The two bounded barriers use existing public
    // Executor/Handler APIs; no production hook, no reflective field writes,
    // message fabrication, queue removal, or platform hidden APIs.
    private android.os.HandlerThread postcommitControlThread()throws Exception{
        android.os.HandlerThread found=null;
        for(Thread t:Thread.getAllStackTraces().keySet()){
            if("cp-owner-control".equals(t.getName())&&t.isAlive()){
                require(t instanceof android.os.HandlerThread&&found==null,"unique live owner control thread");
                found=(android.os.HandlerThread)t;
            }
        }
        require(found!=null&&found.getLooper()!=null,"existing owner control looper");
        return found;
    }
    // Read private application fields solely for ticket/lease witnesses.
    // Never log capability tokens or use them to send a command.
    // The exact original app runs its own recovery scheduler. Observe its
    // natural backoff on the still-empty disposable owner databases; never
    // pause, cancel, advance or reschedule it. Fail if no safe window exists.
    private void postcommitAwaitNaturalWindow(UiFixture f)throws Exception{
        Class<?> restart=Class.forName("com.shabakaty.cinemana.ca1.Restart108");
        java.lang.reflect.Field scanning=unknownField(restart,"scanning"),dirty=unknownField(restart,"dirty"),
            next=unknownField(restart,"next"),pass=unknownField(restart,"pass"),manager=unknownField(restart,"manager");
        long start=SystemClock.elapsedRealtime(),limit=start+190000,lastLog=0,unarmedSince=0;
        do{
            boolean repair=false;
            for(StackTraceElement[] trace:Thread.getAllStackTraces().values()){
                for(StackTraceElement frame:trace){
                    if(frame.getClassName().equals("com.shabakaty.cinemana.features.MkvRepairStartup")){repair=true;break;}
                }
                if(repair)break;
            }
            long remaining=-1;boolean busy,unarmed;int passes;
            synchronized(restart){
                java.util.concurrent.ScheduledFuture<?> future=(java.util.concurrent.ScheduledFuture<?>)next.get(null);
                busy=scanning.getBoolean(null)||dirty.getBoolean(null);
                passes=pass.getInt(null);
                unarmed=manager.get(null)==null&&future==null&&!busy;
                if(future!=null&&!future.isCancelled()&&!future.isDone())remaining=future.getDelay(java.util.concurrent.TimeUnit.MILLISECONDS);
            }
            long now=SystemClock.elapsedRealtime();
            if(unarmed&&!repair){if(unarmedSince==0)unarmedSince=now;}else unarmedSince=0;
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&mutationCoreGroups(f).isEmpty(),"empty owner while awaiting natural window");
            if(now-lastLog>=5000){
                Log.i(TAG,"CP_ITEM_POSTCOMMIT_LEGACY_WAIT pass="+passes+" delayMs="+remaining+" busy="+busy+" repair="+repair+" unarmed="+unarmed);
                lastLog=now;
            }
            if(!repair&&!busy&&now-start>=12000&&(remaining>=90000||(unarmedSince>0&&now-unarmedSince>=20000))){
                Log.i(TAG,"CP_ITEM_POSTCOMMIT_LEGACY_WINDOW_PASS pass="+passes+" delayMs="+remaining+" unarmed="+unarmed+" observedMs="+(now-start));
                return;
            }
            SystemClock.sleep(500);
        }while(SystemClock.elapsedRealtime()<limit);
        throw new AssertionError("natural legacy recovery idle window unavailable; no fixture seeded");
    }
    // Read only four exact synthetic transfer rows, no paths/IDs exposed.
    private void postcommitTransferWitness(UiFixture f,String stage,boolean exact)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT task_id,external_id,progress_bytes,size_bytes,status FROM Downloads ORDER BY task_id,external_id LIMIT 6",0);
        android.database.Cursor c=null;
        List<String> actual=new ArrayList<>();
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.tr,q,false,null);
            Map<Integer,String> states=new HashMap<>();
            for(Object value:f.status.getEnumConstants())states.put(f.status.getField("r").getInt(value),((Enum<?>)value).name());
            while(c.moveToNext()){
                int slot=c.getInt(0)-f.task(0),id=0;
                for(int n=1;n<=5;n++)if(f.id(n).equals(c.getString(1)))id=n;
                actual.add(slot+":"+id+":"+states.get(c.getInt(4))+":"+c.getLong(2)+":"+c.getLong(3));
            }
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        Log.i(TAG,"CP_ITEM_POSTCOMMIT_TRANSFER_WITNESS stage="+stage+" rows="+actual);
        if(exact)require(actual.equals(Arrays.asList("1:1:PROGRESS:250:1000","2:2:COMPLETED:1000:1000","3:3:PROGRESS:400:1000","3:5:PROGRESS:900:1000")),"exact fixture transfer states "+stage);
    }
    private void itemMembershipUnknown(Context ctx)throws Exception{
        setStage("item-postcommit-fixture");
/* FIXTURE_SETUP */
        postcommitTransferWitness(f,"seed",true);
        ctx.startActivity(new Intent().setClassName(PKG,UNKNOWN_COMPONENT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
        find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(UNKNOWN_COMPONENT);
        unknownCapture("items","CP disposable UI 2");
        postcommitTransferWitness(f,"visible",true);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-postcommit-visible");
        try{itemUiOpen(true);}catch(Throwable failure){postcommitTransferWitness(f,"picker-failed",false);throw failure;}
        itemUiPrepare(bName,aName,bName,"postcommit-dialog");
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
        postcommitTransferWitness(f,"prepared",true);
        mutationCoreState(f,expected,original,data,file,sha,mtime,"item-ui-postcommit-prepared");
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
        java.util.concurrent.CountDownLatch controlEntered=new java.util.concurrent.CountDownLatch(1),controlRelease=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.FutureTask<Void> controlHold=new java.util.concurrent.FutureTask<>(()->{
            require("cp-owner-control".equals(Thread.currentThread().getName()),"real owner delivery lane");
            controlEntered.countDown();
            require(controlRelease.await(45,java.util.concurrent.TimeUnit.SECONDS),"bounded control hold expired");
            return null;
        });
        boolean controlPosted=false;
        try{
            require(entered.await(5,java.util.concurrent.TimeUnit.SECONDS),"worker barrier entered");
            setStage("item-postcommit-actual-confirm");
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
            Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_ADMITTED_PASS serial="+serial+" generation="+ownerGeneration+" ownerPid="+android.os.Process.myPid()+" started=false");
            // Admission has completed on the service lane. Post a FIFO barrier
            // ahead of the real result callback while the worker is still held.
            android.os.HandlerThread deliveryThread=postcommitControlThread();
            android.os.Handler deliveryLane=new android.os.Handler(deliveryThread.getLooper());
            require(deliveryLane.post(controlHold),"post actual delivery barrier");
            controlPosted=true;
            require(controlEntered.await(5,java.util.concurrent.TimeUnit.SECONDS),"delivery barrier entered");
            require(!controlHold.isDone()&&!hold.isDone(),"both barriers active");
            unknownCapture("pending","جارٍ تنفيذ نقل العنصر");
            setStage("item-postcommit-commit-before-deadline");
            // Release only the existing owner worker. The real transaction and
            // its result callback enqueue must finish before the client deadline.
            release.countDown();
            hold.get(5,java.util.concurrent.TimeUnit.SECONDS);
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            synchronized(reads){synchronized(session){
                require(active.get(session)==null&&started.getBoolean(ticket)&&attached.getBoolean(session)&&lease.get(reads)!=null&&
                    generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial&&
                    !unknownField(sc,"writeUncertain").getBoolean(session),"actual worker settled while owner still attached");
            }}
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-postcommit-committed");
            long committedAt=SystemClock.elapsedRealtime()-clickAt;
            require(committedAt<11000&&!controlHold.isDone(),"committed before client deadline while result lane held");
            find("جارٍ تنفيذ نقل العنصر",1000).recycle();
            String beforeDeadline=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            require(!beforeDeadline.contains("CP_OWNER_ITEM_RESULT session="+uiSession+" serial="+serial+" step=CONFIRM"),"no accepted ACK before deadline");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_COMMITTED_PASS serial="+serial+" elapsedMs="+committedAt+" workerSettled=true deliveryHeld=true");
            setStage("item-postcommit-await-client-deadline");
            find(UNKNOWN_WARNING,25000).recycle();
            long elapsed=SystemClock.elapsedRealtime()-clickAt;
            require(elapsed>=11000&&elapsed<=35000,"actual default deadline "+elapsed);
            unknownTerminal();unknownCapture("warning",UNKNOWN_WARNING);
            // The actual client has timed out and removed its transport.
            // Owner DETACH/destruction can be queued behind the same barrier.
            require(!controlHold.isDone(),"delivery hold released before timeout");
            synchronized(reads){synchronized(session){
                require(active.get(session)==null&&started.getBoolean(ticket)&&
                    generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial,"settled ticket unchanged at timeout");
            }}
            Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_TIMEOUT_PASS elapsedMs="+elapsed+" deliveryHeld=verified noReply=verified");
            mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-postcommit-timeout");
        }finally{
            release.countDown();
            controlRelease.countDown();
            hold.get(8,java.util.concurrent.TimeUnit.SECONDS);
            if(controlPosted)controlHold.get(8,java.util.concurrent.TimeUnit.SECONDS);
            executor.submit(()->{}).get(8,java.util.concurrent.TimeUnit.SECONDS);
        }
        // The genuine service callback can now run or be retired by service
        // destruction. No fake reply; the client must not accept a late one.
        long detachDeadline=SystemClock.elapsedRealtime()+10000;
        boolean detached=false;
        do{
            synchronized(reads){synchronized(session){
                detached=lease.get(reads)==null&&!attached.getBoolean(session);
                require(generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial,"no replacement generation/serial");
            }}
            if(detached)break;
            SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<detachDeadline);
        require(detached,"owner lease not retired after delivery lane released");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_RELEASE_PASS detached=true noReplacement=true");
        setStage("item-postcommit-retired-drain");
        synchronized(reads){synchronized(session){
            require(active.get(session)==null&&!attached.getBoolean(session)&&lease.get(reads)==null&&
                generation.getLong(session)==ownerGeneration&&lastSerial.getLong(session)==serial,"retired confirm drained without replacement");
        }}
        mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-postcommit-drained");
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
        Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_NO_REPLAY_PASS commands="+counts+" observedMs="+(SystemClock.elapsedRealtime()-at)+" noFallback=verified");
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
        mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-postcommit-closed");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_CLOSE_PASS observedMs="+(SystemClock.elapsedRealtime()-at));
        // Only after the explicit close and a complete quiet interval, open a
        // new real UI client to reconcile the committed membership read-only.
        setStage("item-postcommit-explicit-reopen");
        ctx.startActivity(new Intent().setClassName(PKG,UNKNOWN_COMPONENT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
        find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(UNKNOWN_COMPONENT);
        long reopenedGeneration;
        synchronized(reads){synchronized(session){
            reopenedGeneration=generation.getLong(session);
            require(reopenedGeneration>ownerGeneration&&attached.getBoolean(session)&&lease.get(reads)!=null,"explicit fresh attachment");
        }}
        unknownMissing(UNKNOWN_WARNING);unknownMissing("تم تغيير عضوية العنصر");
        clickEnabledText("المجموعات");find("صفحة 1 · 3 مجموعة",15000).recycle();
        itemUiGroupCard(bName,"postcommit-destination",2,3);
        clickEnabledText("رجوع");find("صفحة 1 · 3 مجموعة",15000).recycle();
        itemUiGroupCard(aName,"postcommit-source",1);
        clickEnabledText("رجوع");find("صفحة 1 · 3 مجموعة",15000).recycle();
        mutationCoreState(f,expected,moved,data,file,sha,mtime,"item-ui-postcommit-reconciled");
        String reconcileLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        java.util.regex.Matcher groupReads=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(reconcileLog);
        String groupSession=null;while(groupReads.find())groupSession=groupReads.group(1);
        require(groupSession!=null&&!groupSession.equals(uiSession),"new read-only group session");
        Map<String,Integer> finalCounts=new TreeMap<>();
        for(String line:reconcileLog.split("\\n")){
            if(line.contains("CP_OWNER_ITEM_BEGIN session=")){
                require(line.contains("session="+uiSession+" "),"mutation on read-only reconciliation");
                String step=line.substring(line.lastIndexOf(" step=")+6).trim();
                finalCounts.put(step,finalCounts.getOrDefault(step,0)+1);
            }
        }
        require(finalCounts.equals(wanted)&&!reconcileLog.contains("CP_OWNER_ITEM_RESULT session="+uiSession+" serial="+serial+" step=CONFIRM"),"no accepted ACK or replay after explicit review");
        clickEnabledText("إغلاق");
        String groupClosed="CP_OWNER_GROUP_CLOSED session="+groupSession;
        long reviewCloseDeadline=SystemClock.elapsedRealtime()+10000;
        String reviewCloseLog="";
        do{
            reviewCloseLog=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            if(reviewCloseLog.contains(groupClosed))break;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<reviewCloseDeadline);
        require(reviewCloseLog.contains(groupClosed),"review client closed");
        long reviewDetachDeadline=SystemClock.elapsedRealtime()+10000;
        boolean reviewDetached=false;
        do{
            synchronized(reads){synchronized(session){reviewDetached=lease.get(reads)==null&&!attached.getBoolean(session)&&active.get(session)==null;}}
            if(reviewDetached)break;
            SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<reviewDetachDeadline);
        require(reviewDetached,"review lease retired");
        Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_RECONCILE_PASS generation="+reopenedGeneration+" source=1 destination=2,3 commands="+finalCounts+" cleanupReady=true");
/* FIXTURE_CLEANUP */

    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            guardSelfTest();
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            setStage("item-postcommit-startup");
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
            Log.i(TAG,"CP_ITEM_POSTCOMMIT_STARTUP_SNAPSHOT attempts="+attempts+" ready="+(b!=null&&b.getBoolean("ready"))+
                " pid="+(b==null?0:b.getInt("pid"))+" application="+(b==null?"none":b.getString("application")));
            require(b!=null&&b.getBoolean("ready"),"startup order");
            require("cp.nativegate.NativeGateApplication".equals(b.getString("application")),"wrong UI Application");
            int owner=android.os.Process.myPid(),ui=b.getInt("pid");
            require(ui>0&&ui!=owner,"UI PID not independent");
            setStage("item-postcommit-diagnostic-activity");
            ctx.startActivity(new Intent().setClassName(PKG,"cp.nativegate.NativeGateActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            find("CP_SAME_PACKAGE_NATIVEUI_READY "+ui,45000).recycle();
            requireFocused("cp.nativegate.NativeGateActivity");
            Bundle after=ctx.getContentResolver().call(uri,"snapshot",null,null);
            require(after!=null&&after.getBoolean("ready")&&after.getInt("pid")==ui&&
                "cp.nativegate.NativeGateApplication".equals(after.getString("application")),"UI process changed before fixture");
            Log.i(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_PROCESS_PASS owner="+owner+" ui="+ui);
            itemMembershipUnknown(ctx);
            result.putString("stream","CP_REAL_OWNER_ITEM_POSTCOMMIT_MODE_PASS actualClient=verified admitted=verified committed=verified timeout=verified retired=verified noReplay=verified reconciled=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();shell("screencap -p /data/local/tmp/cp-owner-item-ui-postcommit-failure.png");}catch(Throwable ignored){}
            Log.e(TAG,"CP_REAL_OWNER_ITEM_POSTCOMMIT_MODE_FAIL",t);
            result.putString("stream","CP_REAL_OWNER_ITEM_POSTCOMMIT_MODE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
