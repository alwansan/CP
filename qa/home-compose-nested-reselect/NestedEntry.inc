
    // Actual original profile graph: cu3, start jg3=0x1005, notifications
    // k13=0x1006. Observe the existing NavController through original
    // kl3.c(Activity,int), e(), g(), f(); never invoke navigate/pop.
    private static final String NESTED_PASS="CP_HOME_NESTED_RESELECT_PASS legacy=popToRoot compose=popToRoot graph=verified requests=3 taps=8 rollback=verified";
    private static final int PROFILE_START=0x1005, PROFILE_NOTIFICATIONS=0x1006;
    private static final class NestedFrame{
        Activity activity;
        Object root,controller,leaf;
        int destination,depth;
        Rect row;
        boolean same(NestedFrame o){
            return o!=null&&activity==o.activity&&root==o.root&&controller==o.controller&&leaf==o.leaf&&
                destination==o.destination&&depth==o.depth&&Objects.equals(row,o.row);
        }
    }
    private int nestedId(Object o){return System.identityHashCode(o);}
    private NestedFrame nestedInspect(HomeDockObserver observer,int expected)throws Exception{
        final NestedFrame[] out={null};
        onMainChecked(()->{
            Activity a=observer.resumed.get();
            if(a==null||a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus())return;
            Object manager=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
            Object root=manager.getClass().getField("u").get(manager);
            if(root==null||!"com.shabakaty.downloader.cu3".equals(root.getClass().getName()))return;
            int profile=a.getResources().getIdentifier("navigation_profile","id",PKG);
            int container=a.getResources().getIdentifier("profile_fragment_container","id",PKG);
            require(profile!=0&&container==0x7f0a0356&&
                String.valueOf(profile).equals(root.getClass().getMethod("getTag").invoke(root)),
                "exact original profile primary root and graph container");
            require((Integer)root.getClass().getMethod("Y1").invoke(root)==container,"actual original profile graph ID");
            android.view.View rootView=(android.view.View)root.getClass().getMethod("getView").invoke(root);
            if(rootView==null||!rootView.isShown())return;
            Object ctrl=Class.forName("com.shabakaty.downloader.kl3").getMethod("c",Activity.class,int.class).invoke(null,a,container);
            Object graph=ctrl.getClass().getMethod("g").invoke(ctrl);
            require(graph.getClass().getField("A").getInt(graph)==PROFILE_START,"actual original profile start destination");
            Object dest=ctrl.getClass().getMethod("e").invoke(ctrl);
            if(dest==null)return;
            int id=dest.getClass().getField("t").getInt(dest);
            int depth=(Integer)ctrl.getClass().getMethod("f").invoke(ctrl);
            if(id!=expected||depth!=(expected==PROFILE_START?1:2))return;
            Object host=Class.forName("com.shabakaty.downloader.ek").getField("w").get(root);
            if(host==null)return;
            require(host.getClass().getMethod("Y1").invoke(host)==ctrl,"same original NavHost controller");
            Object child=host.getClass().getMethod("getChildFragmentManager").invoke(host);
            Object leaf=child.getClass().getField("u").get(child);
            String clazz=expected==PROFILE_START?"com.shabakaty.downloader.jg3":"com.shabakaty.downloader.k13";
            if(leaf==null||!clazz.equals(leaf.getClass().getName()))return;
            android.view.View leafView=(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
            if(leafView==null||!leafView.isShown())return;
            NestedFrame f=new NestedFrame();
            f.activity=a;f.root=root;f.controller=ctrl;f.leaf=leaf;f.destination=id;f.depth=depth;
            if(expected==PROFILE_START){
                int rowId=a.getResources().getIdentifier("profile_notification_item","id",PKG);
                int labelId=a.getResources().getIdentifier("profile_item_title_txt","id",PKG);
                int labelRes=a.getResources().getIdentifier("notifications_txt","string",PKG);
                require(rowId!=0&&labelId!=0&&labelRes!=0,"exact original notification resource IDs");
                android.view.View row=leafView.findViewById(rowId);
                if(row==null||!row.isShown()||!row.isEnabled()||!row.isClickable())return;
                android.view.View label=row.findViewById(labelId);
                if(!(label instanceof android.widget.TextView)||!label.isShown()||
                    !a.getString(labelRes).equals(((android.widget.TextView)label).getText().toString()))return;
                Rect visible=new Rect();
                if(!row.getLocalVisibleRect(visible)||!visible.equals(new Rect(0,0,row.getWidth(),row.getHeight()))||visible.isEmpty())return;
                int[] xy=new int[2];row.getLocationOnScreen(xy);
                f.row=new Rect(xy[0],xy[1],xy[0]+row.getWidth(),xy[1]+row.getHeight());
                android.view.View nav=a.findViewById(a.getResources().getIdentifier("home_bottom_nav","id",PKG));
                int[] dock=new int[2];nav.getLocationOnScreen(dock);
                require(f.row.top>=0&&f.row.bottom<=dock[1]&&f.row.left>=0&&f.row.width()>0,"real notification row outside dock");
            }else{
                int listId=a.getResources().getIdentifier("notifications_recycler","id",PKG);
                require(listId!=0&&leafView.findViewById(listId)!=null,"actual original notifications fragment layout");
            }
            out[0]=f;
        });
        return out[0];
    }
    private NestedFrame nestedAwait(HomeDockObserver observer,int expected,String mode,String phase)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        NestedFrame last=null;
        do{
            NestedFrame f=nestedInspect(observer,expected);
            if(f!=null&&f.same(last)){
                avatarRequireUnobstructedFirstTap(); // read-only check; no action after first input
                requireFocused(HOME_DOCK_ACTIVITY);
                Log.i(TAG,"CP_HOME_NESTED_FRAME mode="+mode+" phase="+phase+
                    " home="+nestedId(f.activity)+" root="+nestedId(f.root)+" controller="+nestedId(f.controller)+
                    " leaf="+nestedId(f.leaf)+" destination="+f.destination+" depth="+f.depth+" stableFrames=2");
                return f;
            }
            last=f;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual nested destination not ready "+mode+"/"+phase+" expected="+expected);
    }
    private void nestedCapture(String label)throws Exception{
        require(label.matches("[a-z-]+"),"bounded nested screenshot label");
        boolean evidence=!"failure".equals(label);
        if(evidence){
            avatarRequireUnobstructedFirstTap();
            requireFocused(HOME_DOCK_ACTIVITY);
        }
        shell("screencap -p /data/local/tmp/cp-home-nested-"+label+".png");
        if(evidence){
            avatarRequireUnobstructedFirstTap();
            requireFocused(HOME_DOCK_ACTIVITY);
            Log.i(TAG,"CP_HOME_NESTED_CAPTURE_CLEAR label="+label);
        }
    }
    private void nestedRowTap(NestedFrame f,String mode)throws Exception{
        require(f.destination==PROFILE_START&&f.depth==1&&f.row!=null,"root-only exact notification row");
        avatarRequireUnobstructedFirstTap();
        requireFocused(HOME_DOCK_ACTIVITY);
        Log.i(TAG,"CP_HOME_NESTED_ROW_TAP mode="+mode+" destination=4102 bounds="+f.row+" once=true");
        shell("input tap "+f.row.centerX()+" "+f.row.centerY());
    }
    private void nestedCompare(NestedFrame start,NestedFrame sub,NestedFrame reset,String mode)throws Exception{
        require(start.activity==sub.activity&&sub.activity==reset.activity&&
            start.root==sub.root&&sub.root==reset.root&&
            start.controller==sub.controller&&sub.controller==reset.controller&&
            start.leaf!=sub.leaf&&sub.leaf!=reset.leaf&&
            start.destination==PROFILE_START&&sub.destination==PROFILE_NOTIFICATIONS&&reset.destination==PROFILE_START&&
            start.depth==1&&sub.depth==2&&reset.depth==1,"same original graph and real nested pop "+mode);
        Log.i(TAG,"CP_HOME_NESTED_POP_PASS mode="+mode+" sameHome=true sameRoot=true sameController=true depth=1,2,1 dest=4101,4102,4101");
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
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&
                "1".equals(shell("getprop ro.kernel.qemu").trim())&&"x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&
                "1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled nested parity");
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            setStage("nested-original-home");
            openSurfaceHome(ctx,observer);
            HomeDockState old=awaitHomeDock(observer,0,"nested-legacy-home");
            Activity initial=observer.resumed.get();
            avatarRequireUnobstructedFirstTap();
            tapHomeDock(old,4);
            old=awaitHomeDock(observer,4,"nested-legacy-profile");
            NestedFrame start=nestedAwait(observer,PROFILE_START,"legacy","root");
            nestedCapture("legacy-root");
            setStage("nested-legacy-notifications");
            nestedRowTap(start,"legacy");
            old=awaitHomeDock(observer,4,"nested-legacy-notifications");
            NestedFrame sub=nestedAwait(observer,PROFILE_NOTIFICATIONS,"legacy","nested");
            nestedCapture("legacy-notifications");
            setStage("nested-legacy-reselect");
            avatarRequireUnobstructedFirstTap();
            tapHomeDock(old,4);
            old=awaitHomeDock(observer,4,"nested-legacy-reselected");
            NestedFrame reset=nestedAwait(observer,PROFILE_START,"legacy","reset");
            nestedCompare(start,sub,reset,"legacy");
            nestedCapture("legacy-reset");
            avatarRequireUnobstructedFirstTap();
            tapHomeDock(old,0);
            awaitHomeDock(observer,0,"nested-legacy-return");
            require(observer.resumed.get()==initial,"same actual Home for exact comparison");
            nestedCapture("legacy-home-return");
            setStage("nested-compose-mount");
            mounted=mountActualHome(observer);
            final MountedHome h=mounted;
            require(h.activity==initial,"same original Home after opt-in mount");
            final android.view.View compose=h.nav.getChildAt(1);
            Rect[] b=awaitMountedHome(h,observer,0,0,"nested-mounted");
            nestedCapture("mounted");
            avatarRequireUnobstructedFirstTap();
            tapMountedHome(b,4);
            b=awaitMountedHome(h,observer,4,1,"nested-compose-profile");
            NestedFrame cs=nestedAwait(observer,PROFILE_START,"compose","root");
            nestedCapture("compose-root");
            setStage("nested-compose-notifications");
            nestedRowTap(cs,"compose");
            b=awaitMountedHome(h,observer,4,1,"nested-compose-notifications");
            NestedFrame cn=nestedAwait(observer,PROFILE_NOTIFICATIONS,"compose","nested");
            nestedCapture("compose-notifications");
            setStage("nested-compose-reselect");
            avatarRequireUnobstructedFirstTap();
            tapMountedHome(b,4);
            b=awaitMountedHome(h,observer,4,2,"nested-compose-reselected");
            NestedFrame cr=nestedAwait(observer,PROFILE_START,"compose","reset");
            nestedCompare(cs,cn,cr,"compose");
            require(cs.activity==start.activity,"actual same Home across baseline and Compose");
            nestedCapture("compose-reset");
            avatarRequireUnobstructedFirstTap();
            tapMountedHome(b,0);
            awaitMountedHome(h,observer,0,3,"nested-compose-return");
            setStage("nested-final-rollback");
            onMainChecked(()->{
                h.handle.close();h.handle.close();
                require(h.requests==3&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&
                    compose.getParent()==null&&!compose.isAttachedToWindow()&&
                    h.legacy.getVisibility()==android.view.View.VISIBLE&&h.legacy.getImportantForAccessibility()==h.oldAccessibility&&
                    h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"exact original dock rollback");
            });
            awaitHomeDock(observer,0,"nested-restored");
            nestedCapture("rollback");
            require(recoveries==0,"no system ANR recovery");
            Log.i(TAG,NESTED_PASS);result.putString("stream",NESTED_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{nestedCapture("failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_NESTED_RESELECT_FAIL",t);result.putString("stream","CP_HOME_NESTED_RESELECT_FAIL "+Log.getStackTraceString(t));
        }finally{
            try{
                final MountedHome h=mounted;
                if(h!=null)onMainChecked(()->h.handle.close());
                if(registered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(observer));}
                Log.i(TAG,"CP_HOME_NESTED_CLEANUP_COMPLETE beforeFinish=true");
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;Log.e(TAG,"CP_HOME_NESTED_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_NESTED_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
        }
        finish(code,result);
    }
