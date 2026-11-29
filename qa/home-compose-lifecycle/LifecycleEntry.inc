    // This gate is scoped to a fresh disposable emulator and the already
    // verified signed candidate. No production activation or database fixture.
    private static final class HomeLifeTrace implements Application.ActivityLifecycleCallbacks {
        final IdentityHashMap<Activity,int[]> events=new IdentityHashMap<>();
        private void mark(Activity a,int slot,String event){
            if(!HOME_DOCK_ACTIVITY.equals(a.getClass().getName()))return;
            int[] counts=events.get(a);
            if(counts==null){counts=new int[7];events.put(a,counts);}
            counts[slot]++;
            Log.i(TAG,"CP_HOME_LIFECYCLE_EVENT event="+event+" instance="+System.identityHashCode(a)+" count="+counts[slot]);
        }
        int[] counts(Activity a){int[] v=events.get(a);return v==null?new int[7]:v.clone();}
        public void onActivityCreated(Activity a,Bundle b){mark(a,0,"created");}
        public void onActivityStarted(Activity a){mark(a,1,"started");}
        public void onActivityResumed(Activity a){mark(a,2,"resumed");}
        public void onActivityPaused(Activity a){mark(a,3,"paused");}
        public void onActivityStopped(Activity a){mark(a,4,"stopped");}
        public void onActivitySaveInstanceState(Activity a,Bundle b){mark(a,5,"saved");}
        public void onActivityDestroyed(Activity a){mark(a,6,"destroyed");}
    }
    private void lifeAwait(String label,java.util.function.BooleanSupplier condition)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+30000;
        do{
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            onMainChecked(()->ready.set(condition.getAsBoolean()));
            if(ready.get())return;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Home lifecycle deadline "+label);
    }
    private void lifeCapture(String label)throws Exception{
        require(label.matches("[a-z-]+"),"fixed lifecycle screenshot label");
        shell("screencap -p /data/local/tmp/cp-home-life-"+label+".png");
    }
    private void lifeOriginalRestored(MountedHome h,boolean destroyed)throws Exception{
        onMainChecked(()->{
            require(h.activity.isDestroyed()==destroyed,"original instance destruction status");
            require(h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&
                h.legacy.getVisibility()==android.view.View.VISIBLE&&
                h.legacy.getImportantForAccessibility()==h.oldAccessibility,
                "original controller restoration");
            require(h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same original avatar ownership");
        });
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        Application app=null;
        HomeDockObserver observer=new HomeDockObserver();
        HomeLifeTrace trace=new HomeLifeTrace();
        MountedHome first=null,second=null;
        boolean registered=false;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&
                "1".equals(shell("getprop ro.kernel.qemu").trim())&&
                "x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&
                "1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled lifecycle run required");
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->{tracked.registerActivityLifecycleCallbacks(observer);tracked.registerActivityLifecycleCallbacks(trace);});
            registered=true;
            setStage("home-life-initial");
            openSurfaceHome(ctx);
            awaitHomeDock(observer,0,"life-initial-legacy");
            first=mountActualHome(observer);
            final MountedHome h=first;
            final Activity original=h.activity;
            final int taskId=original.getTaskId();
            Rect[] bounds=awaitMountedHome(h,observer,0,0,"life-mounted");
            final android.view.View compose=h.nav.getChildAt(1);
            lifeCapture("mounted");
            setStage("home-life-search");
            tapMountedHome(bounds,2);
            find("التصفية",15000).recycle();
            awaitMountedHome(h,observer,2,1,"life-search");
            lifeCapture("search");
            final int[][] before=new int[1][];
            onMainChecked(()->before[0]=trace.counts(original));
            require(before[0][0]==1&&before[0][1]>=1&&before[0][2]>=1,"initial actual lifecycle events");
            setStage("home-life-background");
            shell("input keyevent 3");
            lifeAwait("paused-stopped",()->{
                int[] c=trace.counts(original);
                return c[3]>before[0][3]&&c[4]>before[0][4]&&c[6]==before[0][6]&&observer.resumed.get()==null;
            });
            onMainChecked(()->require(h.requests==1&&h.nav.getChildCount()==2&&
                h.nav.getChildAt(1)==compose&&h.legacy.getVisibility()==android.view.View.INVISIBLE,
                "background preserved same mount without extra dispatch"));
            Log.i(TAG,"CP_HOME_LIFECYCLE_BACKGROUND_PASS paused=true stopped=true sameMount=true requests=1");
            lifeCapture("background");
            setStage("home-life-foreground");
            ActivityManager manager=ctx.getSystemService(ActivityManager.class);
            require(manager!=null,"task manager");
            ActivityManager.AppTask target=null;
            for(ActivityManager.AppTask t:manager.getAppTasks()){
                if(t.getTaskInfo().taskId==taskId){require(target==null,"unique original task");target=t;}
            }
            require(target!=null,"existing original task");
            target.moveToFront();
            lifeAwait("same-instance-resume",()->{
                int[] c=trace.counts(original);
                return observer.resumed.get()==original&&original.hasWindowFocus()&&
                    c[1]>before[0][1]&&c[2]>before[0][2]&&c[6]==before[0][6];
            });
            bounds=awaitMountedHome(h,observer,2,1,"life-resumed");
            onMainChecked(()->require(h.nav.getChildAt(1)==compose&&h.avatar.getDrawable()!=null&&
                h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same resumed dock and guest icon"));
            Log.i(TAG,"CP_HOME_LIFECYCLE_RESUME_PASS sameInstance=true sameMount=true selection=search requests=1");
            lifeCapture("resumed");
            tapMountedHome(bounds,0);
            awaitMountedHome(h,observer,0,2,"life-before-recreate");
            lifeCapture("before-recreate");
            setStage("home-life-recreate");
            onMainChecked(()->original.recreate());
            lifeAwait("new-instance",()->{
                Activity a=observer.resumed.get();
                int[] old=trace.counts(original);
                return original.isDestroyed()&&old[6]==1&&old[5]>=1&&a!=null&&a!=original&&
                    a.getTaskId()==taskId&&a.hasWindowFocus()&&trace.counts(a)[0]==1;
            });
            // The opt-in is deliberately not persisted. Destroy must close
            // the old composition and restore its original menu; the new
            // Activity must begin with the unmodified legacy dock.
            lifeOriginalRestored(h,true);
            onMainChecked(()->h.handle.close()); // idempotent after destruction
            awaitHomeDock(observer,0,"life-recreated-legacy");
            final Activity recreated=observer.resumed.get();
            onMainChecked(()->{
                android.view.View nav=recreated.findViewById(recreated.getResources().getIdentifier("home_bottom_nav","id",PKG));
                require(nav instanceof android.view.ViewGroup&&nav!=h.nav&&
                    ((android.view.ViewGroup)nav).getChildCount()==1,"no automatic activation in recreated Home");
            });
            Log.i(TAG,"CP_HOME_LIFECYCLE_RECREATE_PASS destroyed=true saved=true newInstance=true sameTask=true oldRestored=true newLegacyOnly=true");
            lifeCapture("recreated-legacy");
            setStage("home-life-remount");
            second=mountActualHome(observer);
            final MountedHome next=second;
            require(next.activity==recreated&&next.nav!=h.nav&&next.legacy!=h.legacy&&next.avatar!=h.avatar,"fresh host and original guest avatar");
            bounds=awaitMountedHome(next,observer,0,0,"life-remounted");
            lifeCapture("remounted");
            tapMountedHome(bounds,4);
            find("الاعدادات",15000).recycle();
            awaitMountedHome(next,observer,4,1,"life-account");
            lifeCapture("account");
            onMainChecked(()->{next.handle.close();next.handle.close();});
            lifeOriginalRestored(next,false);
            awaitHomeDock(observer,4,"life-final-legacy");
            lifeCapture("closed");
            Log.i(TAG,"CP_HOME_LIFECYCLE_PASS background=stopped resume=sameInstance recreate=newInstance remount=explicit originalRestored=true taps=3 motion=enabled avatar=guest-source");
            result.putString("stream","CP_HOME_LIFECYCLE_PASS background=stopped resume=sameInstance recreate=newInstance remount=explicit originalRestored=true taps=3 motion=enabled avatar=guest-source\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{lifeCapture("failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_LIFECYCLE_FAIL",t);
            result.putString("stream","CP_HOME_LIFECYCLE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            final MountedHome a=first,b=second;
            try{onMainChecked(()->{if(b!=null)b.handle.close();if(a!=null)a.handle.close();});}
            catch(Throwable t){Log.e(TAG,"CP_HOME_LIFECYCLE_CLEANUP_FAIL",t);}
            if(registered){Application tracked=app;runOnMainSync(()->{tracked.unregisterActivityLifecycleCallbacks(trace);tracked.unregisterActivityLifecycleCallbacks(observer);});}
        }
    }
