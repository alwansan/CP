
    // Same actual Home, same offline guest account/Home task, counterbalanced
    // ABBA blocks. No screenshot or recording in this measurement.
    private static final String PERF_PASS="CP_HOME_DOCK_PERF_PASS blocks=4 measuredTaps=24 warmupTaps=8 composeRequests=16 rollback=verified";
    private static final int[] PERF_KEYS={4,0,4,0,4,0};
    private static final class PerfFrames implements android.view.Window.OnFrameMetricsAvailableListener{
        final List<long[]> rows=new ArrayList<>();
        int dropped;
        boolean overflow;
        @Override public synchronized void onFrameMetricsAvailable(android.view.Window window,android.view.FrameMetrics f,int drops){
            dropped+=drops;
            if(rows.size()>=2048){overflow=true;return;}
            rows.add(new long[]{
                f.getMetric(android.view.FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                f.getMetric(android.view.FrameMetrics.TOTAL_DURATION),
                f.getMetric(android.view.FrameMetrics.DEADLINE),
                f.getMetric(android.view.FrameMetrics.FIRST_DRAW_FRAME)});
        }
    }
    private Rect[] perfDock(HomeDockObserver observer,MountedHome h,int key,int requests,String label)throws Exception{
        if(h==null)return awaitHomeDock(observer,key,label).bounds;
        return awaitMountedHome(h,observer,key,requests,label);
    }
    // Same original controller/view predicate and same polling cadence in both
    // modes. This is host-observed settle latency (shell dispatch + polling),
    // not touch-to-photon latency. The full original/Compose semantics witness
    // is also required, separately, after each input.
    private long perfAwaitOriginal(HomeDockObserver observer,Activity initial,int key,long start)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+15000;
        Object last=null;
        do{
            final Object[] out={null};
            onMainChecked(()->{
                Activity a=observer.resumed.get();
                if(a!=initial||!a.hasWindowFocus()||a.isFinishing()||a.isDestroyed())return;
                android.view.View nav=a.findViewById(a.getResources().getIdentifier("home_bottom_nav","id",PKG));
                if(nav==null||!nav.isShown())return;
                android.view.Menu menu=(android.view.Menu)nav.getClass().getMethod("getMenu").invoke(nav);
                require(menu.size()==5,"same actual original menu");
                int id=menu.getItem(key).getItemId();
                if((Integer)nav.getClass().getMethod("getSelectedItemId").invoke(nav)!=id)return;
                int selected=0;
                for(int i=0;i<5;i++)if(menu.getItem(i).isChecked()){selected++;require(i==key,"exact selected original menu item");}
                require(selected==1,"one original selected item");
                Object manager=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
                Object leaf=manager.getClass().getField("u").get(manager);
                if(leaf==null||!String.valueOf(id).equals(leaf.getClass().getMethod("getTag").invoke(leaf)))return;
                android.view.View v=(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
                if(v==null||!v.isShown())return;
                out[0]=leaf;
            });
            if(out[0]!=null&&last==out[0])return System.nanoTime()-start;
            last=out[0];SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original selected destination not settled "+HOME_DOCK_KEYS[key]);
    }
    private Rect[] perfTap(HomeDockObserver o,Activity home,MountedHome h,Rect[] bounds,int block,String phase,int index,int key,int requests)throws Exception{
        avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
        Rect target=bounds[key];
        require(target!=null&&!target.isEmpty(),"actual dock target bounds");
        String label="perf-"+block+"-"+phase+"-"+index;
        Log.i(TAG,"CP_HOME_PERF_TAP block="+block+" phase="+phase+" index="+index+" mode="+(h==null?"legacy":"compose")+" key="+HOME_DOCK_KEYS[key]+" x="+target.centerX()+" y="+target.centerY()+" once=true");
        long start=System.nanoTime();
        shell("input tap "+target.centerX()+" "+target.centerY());
        long elapsed=perfAwaitOriginal(o,home,key,start);
        require(elapsed>0,"positive observed settle interval");
        Log.i(TAG,"CP_HOME_PERF_LATENCY block="+block+" phase="+phase+" index="+index+" elapsedNs="+elapsed);
        Rect[] next=perfDock(o,h,key,requests,label);
        avatarRequireUnobstructedFirstTap();
        return next;
    }
    private void perfBlock(HomeDockObserver o,Activity home,MountedHome h,int block,int baseRequests)throws Exception{
        String mode=h==null?"legacy":"compose";
        setStage("perf-block-"+block+"-"+mode);
        Rect[] bounds=perfDock(o,h,0,baseRequests,"perf-"+block+"-initial");
        for(int i=0;i<2;i++)bounds=perfTap(o,home,h,bounds,block,"warmup",i+1,PERF_KEYS[i],baseRequests+i+1);
        // One equally bounded trailing observation interval per measured block.
        // PSS/CPU describe the actual target process including instrumentation;
        // neither is asserted to isolate the renderer from the engine.
        long pssBefore=android.os.Debug.getPss();
        long cpuBefore=android.os.Process.getElapsedCpuTime();
        android.os.HandlerThread thread=new android.os.HandlerThread("CPDockFrameMetrics");
        thread.start();
        android.os.Handler handler=new android.os.Handler(thread.getLooper());
        PerfFrames frames=new PerfFrames();
        boolean added=false;long start=0,end=0;
        try{
            onMainChecked(()->home.getWindow().addOnFrameMetricsAvailableListener(frames,handler));added=true;
            start=System.nanoTime();
            Log.i(TAG,"CP_HOME_PERF_BEGIN block="+block+" mode="+mode+" home="+nestedId(home)+" pid="+android.os.Process.myPid()+" motion="+android.animation.ValueAnimator.areAnimatorsEnabled()+" startNs="+start);
            for(int i=0;i<PERF_KEYS.length;i++)bounds=perfTap(o,home,h,bounds,block,"measure",i+1,PERF_KEYS[i],baseRequests+3+i);
            SystemClock.sleep(500);
            end=System.nanoTime();
        }finally{
            try{
                if(added)onMainChecked(()->home.getWindow().removeOnFrameMetricsAvailableListener(frames));
                java.util.concurrent.CountDownLatch drained=new java.util.concurrent.CountDownLatch(1);
                require(handler.post(()->drained.countDown())&&drained.await(5,java.util.concurrent.TimeUnit.SECONDS),"frame metrics callback drain");
            }finally{
                thread.quitSafely();thread.join(5000);
                require(!thread.isAlive(),"frame metrics worker terminated");
            }
        }
        long cpuMs=android.os.Process.getElapsedCpuTime()-cpuBefore,pssAfter=android.os.Debug.getPss();
        require(start>0&&end>start&&pssBefore>0&&pssAfter>0&&cpuMs>=0,"actual bounded measured interval and process counters");
        int inRange=0;
        synchronized(frames){
            for(int i=0;i<frames.rows.size();i++){
                long[] f=frames.rows.get(i);
                if(f[0]>=start&&f[0]<=end&&f[1]>0&&f[2]>0)inRange++;
                Log.i(TAG,"CP_HOME_PERF_FRAME block="+block+" seq="+(i+1)+" vsyncNs="+f[0]+" totalNs="+f[1]+" deadlineNs="+f[2]+" firstDraw="+f[3]);
            }
            Log.i(TAG,"CP_HOME_PERF_END block="+block+" mode="+mode+" endNs="+end+" callbacks="+frames.rows.size()+" inRange="+inRange+" dropped="+frames.dropped+" overflow="+frames.overflow+" cpuMs="+cpuMs+" pssBeforeKb="+pssBefore+" pssAfterKb="+pssAfter);
            require(!frames.overflow&&frames.dropped==0&&inRange>=6,"complete usable frame metrics sample (minimum six per block)");
        }
        avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        Application app=null;boolean registered=false;MountedHome mounted=null;
        HomeDockObserver observer=new HomeDockObserver();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&"1".equals(shell("getprop ro.kernel.qemu").trim())&&
                "x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&"1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled();
            Log.i(TAG,"CP_HOME_PERF_MOTION enabled="+motion);
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            setStage("perf-startup");
            settingsOpenHome(ctx,observer);
            Activity initial=observer.resumed.get();
            require(initial!=null,"actual original Home");
            perfBlock(observer,initial,null,1,0);
            setStage("perf-compose-mount");
            mounted=mountActualHome(observer);final MountedHome h=mounted;
            require(h.activity==initial,"same actual Home");
            final android.view.View compose=h.nav.getChildAt(1);
            perfBlock(observer,initial,h,2,0);
            perfBlock(observer,initial,h,3,8);
            setStage("perf-rollback");
            onMainChecked(()->{
                h.handle.close();h.handle.close();
                require(h.requests==16&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&compose.getParent()==null&&!compose.isAttachedToWindow()&&
                    h.legacy.getVisibility()==android.view.View.VISIBLE&&h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"exact original dock rollback");
            });
            awaitHomeDock(observer,0,"perf-restored");
            perfBlock(observer,initial,null,4,0);
            SettingsStartupState state=settingsStartupState(observer);
            require(state!=null&&state.home==initial&&state.focused&&!state.pending&&!state.running&&state.started>0&&!state.optout&&
                recoveries==0&&motion==android.animation.ValueAnimator.areAnimatorsEnabled(),"same actual Home, settled startup and unchanged motion");
            Log.i(TAG,"CP_HOME_PERF_FINAL home="+nestedId(initial)+" motion="+motion+" pending=false running=false optout=false");
            Log.i(TAG,PERF_PASS);result.putString("stream",PERF_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_DOCK_PERF_FAIL",t);result.putString("stream","CP_HOME_DOCK_PERF_FAIL "+Log.getStackTraceString(t));
        }finally{
            try{
                final MountedHome h=mounted;if(h!=null)onMainChecked(()->h.handle.close());
                if(registered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(observer));}
                Log.i(TAG,"CP_HOME_PERF_CLEANUP_COMPLETE beforeFinish=true");
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;Log.e(TAG,"CP_HOME_PERF_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_PERF_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
        }
        finish(code,result);
    }
