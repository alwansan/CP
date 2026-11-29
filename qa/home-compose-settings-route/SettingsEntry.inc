
    // Read-only navigation parity for the original SettingsActivity.
    // jg3.a0 launches it, b34 navigates to jb, original Back handles both exits.
    private static final String SETTINGS_ACTIVITY="com.shabakaty.cinemana.ui.settings.SettingsActivity";
    private static final int SETTINGS_LIST=0x17d5, SETTINGS_GENERAL=0x17d7;
    private static final String SETTINGS_PASS="CP_HOME_SETTINGS_ROUTE_PASS legacy=verified compose=verified values=equal taps=8 backs=4 requests=2 rollback=verified";
    private static final class SettingsObserver implements Application.ActivityLifecycleCallbacks{
        final java.util.concurrent.atomic.AtomicReference<Activity> resumed=new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicInteger created=new java.util.concurrent.atomic.AtomicInteger(),destroyed=new java.util.concurrent.atomic.AtomicInteger();
        public void onActivityCreated(Activity a,Bundle b){if(SETTINGS_ACTIVITY.equals(a.getClass().getName()))created.incrementAndGet();}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){if(SETTINGS_ACTIVITY.equals(a.getClass().getName()))resumed.set(a);}
        public void onActivityPaused(Activity a){resumed.compareAndSet(a,null);}
        public void onActivityStopped(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        public void onActivityDestroyed(Activity a){resumed.compareAndSet(a,null);if(SETTINGS_ACTIVITY.equals(a.getClass().getName()))destroyed.incrementAndGet();}
    }
    private static final class SettingsFrame{
        Activity activity;
        Object controller,host,leaf;
        int dest,depth;
        Rect row;
        String values;
        boolean same(SettingsFrame o){
            return o!=null&&activity==o.activity&&controller==o.controller&&host==o.host&&leaf==o.leaf&&dest==o.dest&&depth==o.depth&&Objects.equals(row,o.row)&&Objects.equals(values,o.values);
        }
    }
    private int settingsId(Activity a,String name,String type){
        int id=a.getResources().getIdentifier(name,type,PKG);
        require(id!=0,"original resource "+name);
        return id;
    }
    private Rect settingsBounds(android.view.View v){
        if(v==null||!v.isShown()||!v.isEnabled()||!v.isClickable())return null;
        Rect local=new Rect();
        if(!v.getLocalVisibleRect(local)||local.isEmpty()||!local.equals(new Rect(0,0,v.getWidth(),v.getHeight())))return null;
        int[] xy=new int[2];v.getLocationOnScreen(xy);
        return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());
    }
    private int settingsCountText(android.view.View v,String text){
        if(v==null||!v.isShown())return 0;
        int count=v instanceof android.widget.TextView&&text.equals(((android.widget.TextView)v).getText().toString())?1:0;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)count+=settingsCountText(g.getChildAt(i),text);
        }
        return count;
    }
    private String settingsHash(String value)throws Exception{
        byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
    private Rect settingsProfileRow(NestedFrame f)throws Exception{
        final Rect[] out={null};
        onMainChecked(()->{
            require(f.activity.hasWindowFocus()&&f.destination==PROFILE_START&&f.depth==1,"original profile before settings");
            android.view.View leaf=(android.view.View)f.leaf.getClass().getMethod("getView").invoke(f.leaf);
            int id=settingsId(f.activity,"profile_app_settings_item","id");
            require(id==0x7f0a0351,"exact profile settings row ID");
            android.view.View row=leaf.findViewById(id);
            if(row==null)return;
            android.view.View title=row.findViewById(settingsId(f.activity,"profile_item_title_txt","id"));
            if(!(title instanceof android.widget.TextView)||!title.isShown()||
               !f.activity.getString(settingsId(f.activity,"settings_txt","string")).equals(((android.widget.TextView)title).getText().toString()))return;
            Rect bounds=settingsBounds(row);
            if(bounds==null)return;
            android.view.View nav=f.activity.findViewById(settingsId(f.activity,"home_bottom_nav","id"));
            int[] xy=new int[2];nav.getLocationOnScreen(xy);
            require(bounds.top>=0&&bounds.left>=0&&bounds.bottom<=xy[1],"actual settings row above dock");
            out[0]=bounds;
        });
        require(out[0]!=null,"actual original full visible settings row");
        return out[0];
    }
    private String settingsSelectedPair(Activity a,android.view.View leaf,String first,String second){
        android.view.View v=leaf.findViewById(settingsId(a,first,"id")),w=leaf.findViewById(settingsId(a,second,"id"));
        require(v instanceof android.widget.Checkable&&w instanceof android.widget.Checkable&&v.isShown()&&w.isShown(),"original checked setting controls");
        boolean x=((android.widget.Checkable)v).isChecked(),y=((android.widget.Checkable)w).isChecked();
        require(x!=y,"exact single selected setting");
        return x?first:second;
    }
    private SettingsFrame settingsInspect(SettingsObserver observer,Activity home,int expected)throws Exception{
        final SettingsFrame[] out={null};
        onMainChecked(()->{
            Activity a=observer.resumed.get();
            if(a==null||a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus())return;
            require(a.getTaskId()==home.getTaskId(),"actual same task settings navigation");
            Object ctrl=a.getClass().getMethod("k0").invoke(a);
            Object graph=ctrl.getClass().getMethod("g").invoke(ctrl);
            require(graph.getClass().getField("A").getInt(graph)==SETTINGS_LIST,"original settings start graph");
            Object dest=ctrl.getClass().getMethod("e").invoke(ctrl);
            if(dest==null)return;
            int id=dest.getClass().getField("t").getInt(dest),depth=(Integer)ctrl.getClass().getMethod("f").invoke(ctrl);
            if(id!=expected||depth!=(expected==SETTINGS_LIST?1:2))return;
            Object manager=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
            Object host=manager.getClass().getField("u").get(manager);
            if(host==null||!"androidx.navigation.fragment.NavHostFragment".equals(host.getClass().getName()))return;
            require((Integer)host.getClass().getMethod("getId").invoke(host)==settingsId(a,"settings_fragment_container","id")&&
                host.getClass().getMethod("Y1").invoke(host)==ctrl,"original settings host/controller");
            Object child=host.getClass().getMethod("getChildFragmentManager").invoke(host);
            Object leaf=child.getClass().getField("u").get(child);
            if(leaf==null||!(expected==SETTINGS_LIST?"com.shabakaty.downloader.b34":"com.shabakaty.downloader.jb").equals(leaf.getClass().getName()))return;
            android.view.View v=(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
            if(v==null||!v.isShown())return;
            android.view.View toolbar=a.findViewById(settingsId(a,"settings_toolbar","id"));
            if(toolbar==null||!toolbar.isShown())return;
            String title=a.getString(settingsId(a,expected==SETTINGS_LIST?"settings_txt":"general_txt","string"));
            if(!title.equals(String.valueOf(toolbar.getClass().getMethod("getTitle").invoke(toolbar))))return;
            SettingsFrame f=new SettingsFrame();
            f.activity=a;f.controller=ctrl;f.host=host;f.leaf=leaf;f.dest=id;f.depth=depth;
            if(expected==SETTINGS_LIST){
                android.view.View general=v.findViewById(settingsId(a,"settings_general_item","id"));
                if(settingsCountText(general,a.getString(settingsId(a,"general_txt","string")))!=1)return;
                f.row=settingsBounds(general);
                if(f.row==null)return;
                for(String key:new String[]{"settings_filter_item","settings_subtitles_item"}){
                    android.view.View item=v.findViewById(settingsId(a,key,"id"));
                    if(item==null||!item.isShown()||!item.isClickable())return;
                }
                android.view.View count=v.findViewWithTag("ca1_download_count"),speed=v.findViewWithTag("ca1_speed120_seek");
                if(!(count instanceof android.widget.TextView)||!(speed instanceof android.widget.SeekBar)||!count.isShown()||!speed.isShown())return;
                f.values=settingsHash(((android.widget.TextView)count).getText().toString()+"|"+((android.widget.SeekBar)speed).getProgress());
            }else{
                String language=settingsSelectedPair(a,v,"language_chip_arabic","language_chip_english");
                String theme=settingsSelectedPair(a,v,"theme_chip_dark","theme_chip_light");
                android.view.View seek=v.findViewById(settingsId(a,"settings_seek_period","id"));
                if(!(seek instanceof android.widget.TextView)||!seek.isShown()||((android.widget.TextView)seek).getText().length()==0)return;
                f.values=settingsHash(language+"|"+theme+"|"+((android.widget.TextView)seek).getText().toString());
            }
            out[0]=f;
        });
        return out[0];
    }
    private SettingsFrame settingsAwait(SettingsObserver observer,Activity home,int expected,String mode,String phase)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        SettingsFrame last=null;
        do{
            SettingsFrame f=settingsInspect(observer,home,expected);
            if(f!=null&&f.same(last)){
                avatarRequireUnobstructedFirstTap();
                requireFocused(SETTINGS_ACTIVITY);
                Log.i(TAG,"CP_HOME_SETTINGS_FRAME mode="+mode+" phase="+phase+" activity="+nestedId(f.activity)+" host="+nestedId(f.host)+" controller="+nestedId(f.controller)+" leaf="+nestedId(f.leaf)+" dest="+f.dest+" depth="+f.depth+" values="+f.values+" stableFrames=2");
                return f;
            }
            last=f;SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual settings destination/controls not ready "+mode+"/"+phase+" expected="+expected);
    }
    private void settingsCapture(String label,String component)throws Exception{
        require(label.matches("[a-z-]+"),"bounded settings capture");
        if(!"failure".equals(label)){avatarRequireUnobstructedFirstTap();requireFocused(component);}
        shell("screencap -p /data/local/tmp/cp-home-settings-"+label+".png");
        if(!"failure".equals(label)){avatarRequireUnobstructedFirstTap();requireFocused(component);Log.i(TAG,"CP_HOME_SETTINGS_CAPTURE_CLEAR label="+label);}
    }
    private void settingsTap(String mode,String target,Rect bounds,String component)throws Exception{
        avatarRequireUnobstructedFirstTap();requireFocused(component);
        require(bounds!=null&&!bounds.isEmpty(),"actual original row bounds");
        Log.i(TAG,"CP_HOME_SETTINGS_ROW_TAP mode="+mode+" target="+target+" bounds="+bounds+" once=true");
        shell("input tap "+bounds.centerX()+" "+bounds.centerY());
    }
    private void settingsBack(String mode,String phase)throws Exception{
        avatarRequireUnobstructedFirstTap();requireFocused(SETTINGS_ACTIVITY);
        Log.i(TAG,"CP_HOME_SETTINGS_BACK mode="+mode+" phase="+phase+" once=true");
        shell("input keyevent 4");
    }
    private void settingsDestroyed(SettingsObserver observer,int count)throws Exception{
        long end=SystemClock.elapsedRealtime()+10000;
        do{
            if(observer.created.get()==count&&observer.destroyed.get()==count&&observer.resumed.get()==null)return;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("original SettingsActivity exit not observed count="+count);
    }
    private SettingsFrame[] settingsExercise(SettingsObserver s,HomeDockObserver home,NestedFrame profile,String mode,int count)throws Exception{
        settingsCapture(mode+"-profile",HOME_DOCK_ACTIVITY);
        settingsTap(mode,"settings",settingsProfileRow(profile),HOME_DOCK_ACTIVITY);
        SettingsFrame list=settingsAwait(s,profile.activity,SETTINGS_LIST,mode,"list");
        settingsCapture(mode+"-list",SETTINGS_ACTIVITY);
        settingsTap(mode,"general",list.row,SETTINGS_ACTIVITY);
        SettingsFrame general=settingsAwait(s,profile.activity,SETTINGS_GENERAL,mode,"general");
        settingsCapture(mode+"-general",SETTINGS_ACTIVITY);
        settingsBack(mode,"general");
        SettingsFrame reset=settingsAwait(s,profile.activity,SETTINGS_LIST,mode,"list-return");
        require(list.activity==general.activity&&list.activity==reset.activity&&list.controller==general.controller&&list.controller==reset.controller&&
            list.host==general.host&&list.host==reset.host&&list.leaf!=general.leaf&&general.leaf!=reset.leaf&&list.values.equals(reset.values),"same original settings graph and unchanged measured list values");
        settingsCapture(mode+"-list-return",SETTINGS_ACTIVITY);
        settingsBack(mode,"list");
        settingsDestroyed(s,count);
        NestedFrame back=nestedAwait(home,PROFILE_START,mode,"settings-return");
        require(profile.activity==back.activity&&profile.root==back.root&&profile.controller==back.controller,"same original profile graph after settings Back");
        settingsCapture(mode+"-account-return",HOME_DOCK_ACTIVITY);
        Log.i(TAG,"CP_HOME_SETTINGS_EXIT mode="+mode+" home="+nestedId(back.activity)+" sameRoot=true sameController=true destroyed="+count);
        return new SettingsFrame[]{list,general,reset};
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        Application app=null;boolean registered=false,settingsRegistered=false;MountedHome mounted=null;
        HomeDockObserver observer=new HomeDockObserver();SettingsObserver settings=new SettingsObserver();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&"1".equals(shell("getprop ro.kernel.qemu").trim())&&
                "x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&"1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled settings route");
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(settings));settingsRegistered=true;
            setStage("settings-startup");
            openSurfaceHome(ctx,observer);
            HomeDockState old=awaitHomeDock(observer,0,"settings-legacy-home");
            Activity initial=observer.resumed.get();
            avatarRequireUnobstructedFirstTap();tapHomeDock(old,4);
            old=awaitHomeDock(observer,4,"settings-legacy-account");
            NestedFrame profile=nestedAwait(observer,PROFILE_START,"legacy","settings-entry");
            setStage("settings-legacy");
            SettingsFrame[] original=settingsExercise(settings,observer,profile,"legacy",1);
            old=awaitHomeDock(observer,4,"settings-legacy-return");
            avatarRequireUnobstructedFirstTap();tapHomeDock(old,0);
            awaitHomeDock(observer,0,"settings-legacy-home-return");
            require(observer.resumed.get()==initial,"same original Home before mount");
            settingsCapture("legacy-home-return",HOME_DOCK_ACTIVITY);
            setStage("settings-compose-mount");
            mounted=mountActualHome(observer);final MountedHome h=mounted;
            require(h.activity==initial,"same actual Home after explicit mount");
            final android.view.View compose=h.nav.getChildAt(1);
            Rect[] bounds=awaitMountedHome(h,observer,0,0,"settings-mounted");
            settingsCapture("mounted",HOME_DOCK_ACTIVITY);
            avatarRequireUnobstructedFirstTap();tapMountedHome(bounds,4);
            bounds=awaitMountedHome(h,observer,4,1,"settings-compose-account");
            NestedFrame cp=nestedAwait(observer,PROFILE_START,"compose","settings-entry");
            require(cp.activity==profile.activity&&cp.root==profile.root&&cp.controller==profile.controller,"same profile graph across modes");
            setStage("settings-compose");
            SettingsFrame[] second=settingsExercise(settings,observer,cp,"compose",2);
            require(original[0].activity!=second[0].activity&&original[0].controller!=second[0].controller&&
                original[0].values.equals(second[0].values)&&original[1].values.equals(second[1].values)&&original[2].values.equals(second[2].values),"distinct settings instances, equal measured original controls");
            Log.i(TAG,"CP_HOME_SETTINGS_VALUES_EQUAL list="+original[0].values+" general="+original[1].values+" separateActivities=true");
            bounds=awaitMountedHome(h,observer,4,1,"settings-compose-return");
            avatarRequireUnobstructedFirstTap();tapMountedHome(bounds,0);
            awaitMountedHome(h,observer,0,2,"settings-compose-home-return");
            settingsCapture("compose-home-return",HOME_DOCK_ACTIVITY);
            setStage("settings-final-rollback");
            onMainChecked(()->{
                h.handle.close();h.handle.close();
                require(h.requests==2&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&compose.getParent()==null&&!compose.isAttachedToWindow()&&
                    h.legacy.getVisibility()==android.view.View.VISIBLE&&h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"exact original dock rollback");
            });
            awaitHomeDock(observer,0,"settings-restored");
            settingsCapture("rollback",HOME_DOCK_ACTIVITY);
            require(recoveries==0&&settings.created.get()==2&&settings.destroyed.get()==2,"no recovery and exact settings lifecycle");
            Log.i(TAG,SETTINGS_PASS);result.putString("stream",SETTINGS_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{settingsCapture("failure","");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_SETTINGS_ROUTE_FAIL",t);result.putString("stream","CP_HOME_SETTINGS_ROUTE_FAIL "+Log.getStackTraceString(t));
        }finally{
            try{
                final MountedHome h=mounted;if(h!=null)onMainChecked(()->h.handle.close());
                if(settingsRegistered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(settings));}
                if(registered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(observer));}
                Log.i(TAG,"CP_HOME_SETTINGS_CLEANUP_COMPLETE beforeFinish=true");
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;Log.e(TAG,"CP_HOME_SETTINGS_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_SETTINGS_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
        }
        finish(code,result);
    }
