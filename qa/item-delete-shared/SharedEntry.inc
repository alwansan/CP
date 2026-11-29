    // Diagnostic of actual journaled API, NOT original one-click path.
    private void sharedState(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime,String stage)throws Exception{
        postcommitTransferWitness(f,stage,true);
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"item-ui-shared-"+stage);
        Map<String,String> rows=positiveRows(f,file);
        require(rows.keySet().equals(new TreeSet<>(Arrays.asList("a1","a2","a3","a4","t1","t2","t3","t5"))),"exact eight rows");
        Log.i(TAG,"CP_SHARED_DELETE_STATE stage="+stage+" rows="+rows.keySet()+" digest="+positiveDigest(rows)+" file="+sha+" mtime="+mtime);
    }
    private void sharedJournal(Context ctx)throws Exception{
        openParity(ctx,LEGACY);
        setStage("shared-empty-owner");
        /* FIXTURE_SETUP */
        File marker=new File(new File(ctx.getFilesDir().getCanonicalFile(),"request121"),mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(f.id(2).getBytes("UTF-8")))+".epoch");
        positiveEmptyDir(marker.getParentFile());positiveSidecars();
        File sentinel=new File(ctx.getFilesDir().getCanonicalFile(),"cp-qa-shared-unrelated.bin");
        require(sentinel.equals(sentinel.getCanonicalFile())&&!sentinel.exists()&&sentinel.createNewFile(),"new unrelated sentinel");
        byte[] keep=new byte[4096];Arrays.fill(keep,(byte)93);
        try(FileOutputStream out=new FileOutputStream(sentinel)){out.write(keep);out.getFD().sync();}
        String sentinelHash=positiveFileHash(sentinel);long sentinelStamp=sentinel.lastModified();
        require(sentinelStamp>0&&sentinel.isFile(),"sentinel identity");
        final Class<?> delete=Class.forName("com.shabakaty.cinemana.ca1.Delete94");
        final Class<?> resultType=Class.forName("com.shabakaty.cinemana.ca1.Delete94$Result");
        Class<?> store=Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263");
        java.lang.reflect.Method combined=store.getMethod("combined",Context.class,String.class);
        Object targetCombined=combined.invoke(null,ctx,f.id(2)),otherCombined=combined.invoke(null,ctx,f.id(4));
        require(targetCombined!=null&&otherCombined!=null,"two real combined rows");
        Object target=targetCombined.getClass().getField("cinemanaDownloadItem").get(targetCombined);
        Object other=otherCombined.getClass().getField("cinemanaDownloadItem").get(otherCombined);
        require(f.item.isInstance(target)&&f.item.isInstance(other)&&target!=other&&
            f.id(2).equals(f.item.getField("id").get(target))&&f.id(4).equals(f.item.getField("id").get(other))&&
            f.item.getField("downloadTaskId").getInt(target)==f.task(2)&&f.item.getField("downloadTaskId").getInt(other)==f.task(4)&&
            file.getPath().equals(f.item.getField("path").get(target))&&file.getPath().equals(f.item.getField("path").get(other)),"two distinct exact app owners of one canonical path");
        require(Boolean.TRUE.equals(delete.getMethod("candidate",Object.class).invoke(null,target)),"real supported path candidate");
        java.lang.reflect.Method safe=delete.getDeclaredMethod("safe",String.class);safe.setAccessible(true);
        require(file.equals(safe.invoke(null,file.getPath())),"engine resolves exact canonical shared fixture");
        require(Arrays.equals(dir.list(),new String[]{file.getName()}),"no other files under fixture directory");
        Class<?> mkv=Class.forName("com.shabakaty.cinemana.features.MkvStateStore");
        java.lang.reflect.Method key=mkv.getDeclaredMethod("key",Object.class);key.setAccessible(true);
        String token=(String)key.invoke(null,target),otherToken=(String)key.invoke(null,other);
        require(token!=null&&!token.isEmpty(),"real state identity");
        android.content.SharedPreferences state=ctx.getSharedPreferences("cnm_mkv_state_v54",0);
        Map<String,?> stateBefore=new TreeMap<>(state.getAll());
        require(!stateBefore.containsKey(token)&&!stateBefore.containsKey(token+"_phase"),"no prior exact MKV state");
        Class<?> i18n=Class.forName("com.shabakaty.cinemana.ca1.I18n161");
        String reason=(String)i18n.getMethod("t",String.class).invoke(null,"الملف مرتبط بحلقة أخرى");
        require(reason!=null&&!reason.isEmpty(),"exact localized shared-file rejection text");
        find(LEGACY_TARGET,15000).recycle();
        require(captureParity("shared-before").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"four original visible rows");
        sharedState(f,expected,original,data,file,sha,mtime,"prepared");
        Map<String,String> before=positiveRows(f,file);
        positiveSentinel(sentinel,sentinelHash,sentinelStamp);
        require(!marker.exists()&&ctx.getSharedPreferences("ca1_delete_intent",0).getAll().isEmpty()&&ctx.getSharedPreferences("ca1_delete_journal",0).getAll().isEmpty(),"no prior intent, journal, epoch");
        require(!unknownField(delete,"busy").getBoolean(null),"existing journal worker idle");
        Log.i(TAG,"CP_SHARED_DELETE_BEFORE target=2 sharedOwner=4 exactPath=true candidate=true emptyIntent=true emptyEpoch=true emptyJournal=true stateAbsent=true tokenShared="+token.equals(otherToken)+" sentinel="+sentinelHash);
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<Object[]> receipt=new java.util.concurrent.atomic.AtomicReference<>();
        Object callback=java.lang.reflect.Proxy.newProxyInstance(resultType.getClassLoader(),new Class<?>[]{resultType},(proxy,method,args)->{
            if("done".equals(method.getName())){
                calls.incrementAndGet();
                receipt.compareAndSet(null,new Object[]{args[0],args[1],Looper.myLooper()==Looper.getMainLooper()});
                done.countDown();return null;
            }
            if("toString".equals(method.getName()))return "CP shared fixture result";
            if("hashCode".equals(method.getName()))return System.identityHashCode(proxy);
            if("equals".equals(method.getName()))return proxy==args[0];
            throw new UnsupportedOperationException(method.getName());
        });
        setStage("shared-delete94-once");
        Log.i(TAG,"CP_SHARED_DELETE_DISPATCH target=2 owner=4 once=true realApi=Delete94.run");
        delete.getMethod("run",Context.class,List.class,resultType).invoke(null,ctx.getApplicationContext(),Collections.singletonList(target),callback);
        require(done.await(20,java.util.concurrent.TimeUnit.SECONDS),"actual result callback deadline, no replay");
        Object[] actual=receipt.get();require(actual!=null&&calls.get()==1&&Boolean.TRUE.equals(actual[2]),"single main-thread result");
        int count=((Number)actual[0]).intValue();List<?> errors=(List<?>)actual[1];
        boolean exactError=errors.size()==1&&String.valueOf(errors.get(0)).endsWith(reason);
        boolean deletedEmpty="com.shabakaty.cinemana.ca1.DownloadStore263$Errors".equals(errors.getClass().getName())&&((Set<?>)unknownField(errors.getClass(),"deleted").get(errors)).isEmpty();
        Log.i(TAG,"CP_SHARED_DELETE_CALLBACK count="+count+" errors="+errors.size()+" exactSharedReason="+exactError+" deletedEmpty="+deletedEmpty+" main=true calls="+calls.get());
        require(count==0&&exactError&&deletedEmpty,"exact actual shared-path rejection; not success");
        sharedState(f,expected,original,data,file,sha,mtime,"callback");
        require(before.equals(positiveRows(f,file))&&Arrays.equals(dir.list(),new String[]{file.getName()}),"all rows and shared file retained");
        positiveSentinel(sentinel,sentinelHash,sentinelStamp);positiveSidecars();
        String epoch=positiveReceipt(ctx,f,marker);
        require(epoch!=null,"rejection has actual persisted invalidation (diagnostic, not safe rejection)");
        Map<String,Object> expectedState=new TreeMap<>();expectedState.putAll(stateBefore);
        expectedState.put(token,Boolean.FALSE);expectedState.put(token+"_phase","CANCELLED");
        require(expectedState.equals(state.getAll()),"exact observed MKV phase side effect");
        Log.i(TAG,"CP_SHARED_DELETE_SIDE_EFFECT persistedIntent=true epoch="+epoch+" phase=CANCELLED journalEmpty=true tokenShared="+token.equals(otherToken));
        require(captureParity("shared-after").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"four retained visible original rows");
        long start=SystemClock.elapsedRealtime();
        while(SystemClock.elapsedRealtime()-start<12000){
            require(calls.get()==1&&before.equals(positiveRows(f,file))&&expected.equals(mutationCoreGroups(f))&&
                expectedState.equals(state.getAll())&&epoch.equals(positiveReceipt(ctx,f,marker))&&Arrays.equals(dir.list(),new String[]{file.getName()}),"quiet exact retained rows and invalidation");
            positiveSentinel(file,sha,mtime);positiveSentinel(sentinel,sentinelHash,sentinelStamp);
            SystemClock.sleep(1000);
        }
        sharedState(f,expected,original,data,file,sha,mtime,"quiet");
        require(calls.get()==1&&expectedState.equals(state.getAll())&&epoch.equals(positiveReceipt(ctx,f,marker)),"final exact partial-effect rejection");
        Log.i(TAG,"CP_SHARED_DELETE_QUIET observedMs="+(SystemClock.elapsedRealtime()-start)+" noReplay=true");
        // Do not clear preferences, repair rows, or delete files. Emulator discarded.
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            guardSelfTest();Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"real owner Application");
            setStage("shared-home");openSurfaceHome(ctx);sharedJournal(ctx);
            result.putString("stream","CP_SHARED_DELETE_DIAGNOSTIC_PASS rejected=true sharedRetained=true partialEffect=true noReplay=true\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();captureParity("shared-failure");}catch(Throwable ignored){}
            Log.e(TAG,"CP_SHARED_DELETE_DIAGNOSTIC_FAIL",t);result.putString("stream","CP_SHARED_DELETE_DIAGNOSTIC_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
