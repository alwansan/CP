
    // Same actual Home, same offline search/Home task, counterbalanced
    // ABBA blocks. No screenshot or recording in this measurement.
    private static final String PERF_PASS="CP_HOME_SEARCH_IME_PERF_PASS blocks=4 measuredTaps=24 warmupTaps=8 composeRequests=16 rollback=verified";
    private static final int[] PERF_KEYS={2,0,2,0,2,0};

    // The application process can report the default animator state before
    // the window/session policy is delivered. The runner's explicit requested
    // policy, NOT that early sample, is the invariant. Observe only.
    private String perfMotionArg;
    private boolean perfExpectedMotion;
    private boolean perfMainMotion()throws Exception{
        final boolean[] result={false};
        onMainChecked(()->result[0]=android.animation.ValueAnimator.areAnimatorsEnabled());
        return result[0];
    }
    private void perfRequireMotion(String phase)throws Exception{
        boolean actual=perfMainMotion();
        Log.i(TAG,"CP_HOME_PERF_POLICY phase="+phase+" expected="+perfExpectedMotion+" actual="+actual);
        require(actual==perfExpectedMotion,"actual animator policy drift "+phase);
    }
    private void perfAwaitMotion(HomeDockObserver observer,Activity initial)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+10000;
        int stable=0,seq=0;
        do{
            final boolean[] observed={false,false};
            onMainChecked(()->{
                observed[0]=observer.resumed.get()==initial&&!initial.isDestroyed()&&!initial.isFinishing()&&initial.hasWindowFocus();
                observed[1]=android.animation.ValueAnimator.areAnimatorsEnabled();
            });
            boolean ready=observed[0]&&observed[1]==perfExpectedMotion;
            Log.i(TAG,"CP_HOME_PERF_POLICY_SAMPLE seq="+(++seq)+" home="+nestedId(initial)+" focused="+observed[0]+" expected="+perfExpectedMotion+" actual="+observed[1]+" ready="+ready);
            stable=ready?stable+1:0;
            if(stable==3){
                avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
                perfRequireMotion("settled");
                Log.i(TAG,"CP_HOME_PERF_MOTION enabled="+perfExpectedMotion);
                Log.i(TAG,"CP_HOME_PERF_POLICY_SETTLED home="+nestedId(initial)+" expected="+perfExpectedMotion+" stableFrames=3");
                return;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("requested animator policy not delivered to actual focused Home before input");
    }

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
    // Record view/window identity and insets only. No editor text, focus mutation,
    // keyboard commands, listener replacement or extra physical input.
    private String perfFocusSnapshot(HomeDockObserver observer,Activity a)throws Exception{
        boolean same=observer.resumed.get()==a&&!a.isDestroyed()&&!a.isFinishing();
        android.view.View decor=a.getWindow().getDecorView();
        android.view.WindowInsets ins=decor.getRootWindowInsets();
        String ime=ins==null?"unknown":String.valueOf(ins.isVisible(android.view.WindowInsets.Type.ime()));
        int bottom=ins==null?-1:ins.getInsets(android.view.WindowInsets.Type.ime()).bottom;
        android.view.View focus=a.getCurrentFocus();
        Object fm=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
        Object leaf=fm.getClass().getField("u").get(fm);
        android.view.View root=leaf==null?null:(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
        android.view.View query=root==null?null:root.findViewById(settingsId(a,"searchView","id"));
        boolean shown=query!=null&&query.isShown(),within=false;
        if(shown&&focus!=null){
            android.view.ViewParent parent=focus.getParent();
            within=focus==query;
            while(!within&&parent instanceof android.view.View){
                within=parent==query;parent=parent.getParent();
            }
        }
        return "ns="+System.nanoTime()+" sameHome="+same+" focused="+a.hasWindowFocus()+
            " ime="+ime+" bottom="+bottom+" root="+(leaf==null?"none":leaf.getClass().getName())+
            " focusClass="+(focus==null?"none":focus.getClass().getName())+" focusId="+(focus==null?-1:focus.getId())+
            " focusAttached="+(focus!=null&&focus.isAttachedToWindow())+" queryShown="+shown+
            " queryHasFocus="+(shown&&query.hasFocus())+" focusInQuery="+within;
    }
    private void perfTrace(HomeDockObserver o,Activity home,int block,String phase,int index,int key,String kind,int seq)throws Exception{
        final String[] snapshot={null};
        onMainChecked(()->snapshot[0]=perfFocusSnapshot(o,home));
        Log.i(TAG,"CP_HOME_SEARCH_IME_TRACE block="+block+" phase="+phase+" index="+index+" key="+HOME_DOCK_KEYS[key]+" kind="+kind+" seq="+seq+" "+snapshot[0]);
    }
    private long perfAwaitOriginal(HomeDockObserver observer,Activity initial,int key,long start,int block,String phase,int index)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+15000;
        Object last=null,lastChild=null;
        String lastSurface=null;
        int pollSeq=0;
        do{
            final Object[] out={null,null,null,null};
            onMainChecked(()->{
                out[3]=perfFocusSnapshot(observer,initial);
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
                // Search must be the original nested destination, not just the selected dock item.
                if(key==2){
                    require("com.shabakaty.downloader.du3".equals(leaf.getClass().getName()),"actual original search root");
                    int container=settingsId(a,"search_fragment_container","id");
                    require(container==0x7f0a03ea&&(Integer)leaf.getClass().getMethod("Y1").invoke(leaf)==container,"exact original search container");
                    Object host=Class.forName("com.shabakaty.downloader.ek").getField("w").get(leaf);
                    if(host==null)return;
                    Object ctrl=host.getClass().getMethod("Y1").invoke(host);
                    require(ctrl==Class.forName("com.shabakaty.downloader.kl3").getMethod("c",Activity.class,int.class).invoke(null,a,container),"same original search controller");
                    Object graph=ctrl.getClass().getMethod("g").invoke(ctrl);
                    require(graph.getClass().getField("A").getInt(graph)==0xc1d,"actual original search start");
                    Object dst=ctrl.getClass().getMethod("e").invoke(ctrl);
                    if(dst==null||dst.getClass().getField("t").getInt(dst)!=0xc1d||(Integer)ctrl.getClass().getMethod("f").invoke(ctrl)!=1)return;
                    Object cm=host.getClass().getMethod("getChildFragmentManager").invoke(host);
                    Object child=cm.getClass().getField("u").get(cm);
                    if(child==null||!"com.shabakaty.downloader.yy3".equals(child.getClass().getName()))return;
                    android.view.View childView=(android.view.View)child.getClass().getMethod("getView").invoke(child);
                    if(childView==null||!childView.isShown()||childView.getId()!=0x7f0a03f0)return;
                    if(cm.getClass().getMethod("I",String.class).invoke(cm,"androidx-nav-fragment:navigator:dialog:0")!=null)return;
                    android.view.View query=childView.findViewById(settingsId(a,"searchView","id"));
                    if(query==null||!query.isShown())return;
                    android.view.WindowInsets insets=childView.getRootWindowInsets();
                    if(insets==null)return;
                    out[1]=child;out[2]=String.valueOf(insets.isVisible(android.view.WindowInsets.Type.ime()));
                }
                out[0]=leaf;
            });
            Log.i(TAG,"CP_HOME_SEARCH_IME_TRACE block="+block+" phase="+phase+" index="+index+" key="+HOME_DOCK_KEYS[key]+" kind=poll seq="+(++pollSeq)+" "+out[3]);
            if(out[0]!=null&&last==out[0]&&lastChild==out[1]&&java.util.Objects.equals(lastSurface,out[2])){
                long elapsed=System.nanoTime()-start;
                if(key==2)Log.i(TAG,"CP_HOME_SEARCH_IME_PERF_CHILD dest=3101 depth=1 root=du3 child=yy3 shown=true queryShown=true ime="+out[2]);
                Log.i(TAG,"CP_HOME_SEARCH_IME_PERF_ROUTE key="+HOME_DOCK_KEYS[key]+" leafClass="+out[0].getClass().getName());
                return elapsed;
            }
            last=out[0];lastChild=out[1];lastSurface=(String)out[2];SystemClock.sleep(50);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original selected destination not settled "+HOME_DOCK_KEYS[key]);
    }

    // Observe only; no identity read, preference write or network override.
    private void searchPerfOffline(Context ctx,int block,String phase,int index){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.wifi.WifiManager wm=(android.net.wifi.WifiManager)ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        require(cm!=null&&wm!=null,"actual network services");
        int airplane=android.provider.Settings.Global.getInt(ctx.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,-1);
        int wifi=wm.getWifiState(),internet=0,unknown=0;boolean active=cm.getActiveNetwork()!=null;
        for(android.net.Network n:cm.getAllNetworks()){
            android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            if(caps==null)unknown++;else if(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET))internet++;
        }
        Log.i(TAG,"CP_HOME_SEARCH_IME_PERF_OFFLINE block="+block+" phase="+phase+" index="+index+" airplane="+airplane+" wifi="+wifi+" active="+active+" internet="+internet+" unknown="+unknown);
        require(airplane==1&&wifi==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&!active&&internet==0&&unknown==0,"actual offline before search/Home input");
    }

    private Rect[] perfTap(HomeDockObserver o,Activity home,MountedHome h,Rect[] bounds,int block,String phase,int index,int key,int requests)throws Exception{
        searchPerfOffline(home,block,phase,index);
        avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
        Rect target=bounds[key];
        require(target!=null&&!target.isEmpty(),"actual dock target bounds");
        String label="perf-"+block+"-"+phase+"-"+index;
        perfTrace(o,home,block,phase,index,key,"pre",1);
        Log.i(TAG,"CP_HOME_PERF_TAP block="+block+" phase="+phase+" index="+index+" mode="+(h==null?"legacy":"compose")+" key="+HOME_DOCK_KEYS[key]+" x="+target.centerX()+" y="+target.centerY()+" once=true");
        long start=System.nanoTime();
        shell("input tap "+target.centerX()+" "+target.centerY());
        long elapsed=perfAwaitOriginal(o,home,key,start,block,phase,index);
        require(elapsed>0,"positive observed settle interval");
        Log.i(TAG,"CP_HOME_PERF_LATENCY block="+block+" phase="+phase+" index="+index+" elapsedNs="+elapsed);
        Rect[] next=perfDock(o,h,key,requests,label);
        for(int sample=1;sample<=7;sample++){
            if(sample>1)SystemClock.sleep(100);
            perfTrace(o,home,block,phase,index,key,"post",sample);
        }
        avatarRequireUnobstructedFirstTap();
        return next;
    }
    private void perfBlock(HomeDockObserver o,Activity home,MountedHome h,int block,int baseRequests)throws Exception{
        String mode=h==null?"legacy":"compose";
        setStage("perf-block-"+block+"-"+mode);
        perfRequireMotion("block-"+block+"-before-warmup");
        Rect[] bounds=perfDock(o,h,0,baseRequests,"perf-"+block+"-initial");
        for(int i=0;i<2;i++)bounds=perfTap(o,home,h,bounds,block,"warmup",i+1,PERF_KEYS[i],baseRequests+i+1);
        // One equally bounded trailing observation interval per measured block.
        // PSS/CPU describe the actual target process including instrumentation;
        // neither is asserted to isolate the renderer from the engine.
        perfRequireMotion("block-"+block+"-before-measure");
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
        perfRequireMotion("block-"+block+"-after-measure");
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
            require("on".equals(perfMotionArg)||"off".equals(perfMotionArg),"explicit requested test motion policy");
            perfExpectedMotion="on".equals(perfMotionArg);
            for(String key:new String[]{"animator_duration_scale","window_animation_scale","transition_animation_scale"}){
                String value=shell("settings get global "+key).trim();
                require(Float.parseFloat(value)==(perfExpectedMotion?1f:0f),"requested system scale "+key);
                Log.i(TAG,"CP_HOME_PERF_SYSTEM_SCALE key="+key+" value="+value);
            }
            Log.i(TAG,"CP_HOME_PERF_POLICY_EARLY expected="+perfExpectedMotion+" actual="+android.animation.ValueAnimator.areAnimatorsEnabled());
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            setStage("perf-startup");
            settingsOpenHome(ctx,observer);
            Activity initial=observer.resumed.get();
            require(initial!=null,"actual original Home");
            perfAwaitMotion(observer,initial);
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
            Log.i(TAG,"CP_HOME_PERF_FINAL_OBSERVED home="+(state==null?"absent":nestedId(state.home))+
                " sameHome="+(state!=null&&state.home==initial)+" focused="+(state!=null&&state.focused)+
                " pending="+(state!=null&&state.pending)+" running="+(state!=null&&state.running)+
                " started="+(state==null?-1:state.started)+" optout="+(state!=null&&state.optout)+" recoveries="+recoveries);
            require(state!=null&&state.home==initial,"same actual Home after restored block");
            require(state.focused&&!state.pending&&!state.running&&state.started>0&&!state.optout,"actual final startup settled and focused");
            require(recoveries==0,"no recovery");
            searchPerfOffline(initial,0,"final",0);
            perfRequireMotion("final");
            Log.i(TAG,"CP_HOME_PERF_FINAL home="+nestedId(initial)+" motion="+perfExpectedMotion+" pending=false running=false optout=false");
            Log.i(TAG,PERF_PASS);result.putString("stream",PERF_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_SEARCH_IME_PERF_FAIL",t);result.putString("stream","CP_HOME_SEARCH_IME_PERF_FAIL "+Log.getStackTraceString(t));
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
