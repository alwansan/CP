    // Read the real HomeActivity's live Material dock; dispatch only visible UI taps.
    private static final String[] DOCK_LABELS={"الرئيسية","الأقسام","بحث","التنزيلات","الحساب"};
    private static final String[] DOCK_KEYS={"home","categories","search","downloads","account"};
    private static final String[] DOCK_IDS={"navigation_home","navigation_categories","navigation_search",null,"navigation_profile"};
    private final java.util.concurrent.atomic.AtomicReference<Activity> dockActivity=new java.util.concurrent.atomic.AtomicReference<>();
    private final Application.ActivityLifecycleCallbacks dockLifecycle=new Application.ActivityLifecycleCallbacks(){
        public void onActivityCreated(Activity a,Bundle b){}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){if(HOME.equals(a.getClass().getName()))dockActivity.set(a);}
        public void onActivityPaused(Activity a){dockActivity.compareAndSet(a,null);}
        public void onActivityStopped(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        public void onActivityDestroyed(Activity a){dockActivity.compareAndSet(a,null);}
    };
    private static final class DockFrame {
        final Rect[] bounds=new Rect[5];
        int selected=-1;
        String order;
        boolean rtl;
        final int[] menuRanks=new int[5];
        final boolean[] itemIcon=new boolean[5];
        final int[] visibleDrawables=new int[5];
        final String[] attachedIconClasses=new String[5];
        final boolean[] originalIconAttached=new boolean[5];
    }
    // Diagnostic only: an ImageView drawable is not proof of visible pixels or
    // authenticated avatar correctness. Retain all screenshots for review.
    private int dockDrawableViews(android.view.View v,Rect item,int depth){
        if(depth>8||!v.isShown()||v.getAlpha()<=0f)return 0;
        int count=0;
        if(v instanceof android.widget.ImageView){
            android.widget.ImageView image=(android.widget.ImageView)v;
            int[] xy=new int[2];image.getLocationOnScreen(xy);
            Rect bounds=new Rect(xy[0],xy[1],xy[0]+image.getWidth(),xy[1]+image.getHeight());
            if(!bounds.isEmpty()&&item.contains(bounds)&&image.getDrawable()!=null)count++;
        }
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)count+=dockDrawableViews(group.getChildAt(i),item,depth+1);
        }
        return count;
    }
    private DockFrame readDock(String label)throws Exception{
        requireFocused(HOME);
        java.util.concurrent.atomic.AtomicReference<DockFrame> value=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            try{
                Activity a=dockActivity.get();
                require(a!=null&&!a.isFinishing()&&!a.isDestroyed(),"resumed real HomeActivity");
                int navId=a.getResources().getIdentifier("home_bottom_nav","id",PKG);
                android.view.View nav=a.findViewById(navId);
                require(nav!=null&&nav.isShown()&&nav.getWidth()>0&&nav.getHeight()>0,"visible actual dock");
                android.view.Menu menu=(android.view.Menu)nav.getClass().getMethod("getMenu").invoke(nav);
                int selectedId=(Integer)nav.getClass().getMethod("getSelectedItemId").invoke(nav);
                require(menu.size()==5,"exactly five real menu items");
                DockFrame frame=new DockFrame();
                frame.rtl=nav.getLayoutDirection()==android.view.View.LAYOUT_DIRECTION_RTL;
                int checked=0;
                int iconId=a.getResources().getIdentifier("navigation_bar_item_icon_view","id",PKG);
                require(iconId!=0,"original Material icon resource");
                int[] loc=new int[2];nav.getLocationOnScreen(loc);
                Rect dock=new Rect(loc[0],loc[1],loc[0]+nav.getWidth(),loc[1]+nav.getHeight());
                for(int i=0;i<menu.size();i++){
                    android.view.MenuItem item=menu.getItem(i);
                    int k=Arrays.asList(DOCK_LABELS).indexOf(str(item.getTitle()));
                    require(k>=0&&frame.bounds[k]==null&&item.isVisible()&&item.isEnabled(),"unique visible Arabic dock item");
                    if(DOCK_IDS[k]!=null)require(item.getItemId()==a.getResources().getIdentifier(DOCK_IDS[k],"id",PKG),"exact original resource identity "+DOCK_KEYS[k]);
                    android.view.View v=nav.findViewById(item.getItemId());
                    require(v!=null&&v.isShown()&&v.isEnabled()&&v.getWidth()>0&&v.getHeight()>0,"visible enabled target "+DOCK_KEYS[k]);
                    v.getLocationOnScreen(loc);
                    Rect b=new Rect(loc[0],loc[1],loc[0]+v.getWidth(),loc[1]+v.getHeight());
                    require(dock.contains(b),"item outside actual dock "+DOCK_KEYS[k]);
                    frame.bounds[k]=b;
                    frame.menuRanks[k]=item.getOrder();
                    frame.itemIcon[k]=item.getIcon()!=null;
                    frame.visibleDrawables[k]=dockDrawableViews(v,b,0);
                    // Inspect the actual attached child, not only menu drawable or
                    // a detached ImageView reference retained by a pooled item.
                    require(v instanceof android.view.ViewGroup,"dock item container "+DOCK_KEYS[k]);
                    android.view.ViewGroup group=(android.view.ViewGroup)v;
                    android.widget.ImageView icon=null;
                    int images=0;
                    for(int j=0;j<group.getChildCount();j++){
                        android.view.View child=group.getChildAt(j);
                        if(child instanceof android.widget.ImageView){icon=(android.widget.ImageView)child;images++;}
                    }
                    require(images==1&&icon!=null&&icon.getDrawable()!=null&&icon.isShown()&&frame.visibleDrawables[k]==1,"one attached visible drawable "+DOCK_KEYS[k]);
                    frame.attachedIconClasses[k]=icon.getClass().getName();
                    frame.originalIconAttached[k]=group.findViewById(iconId)==icon;
                    boolean avatar="com.facebook.drawee.view.SimpleDraweeView".equals(frame.attachedIconClasses[k]);
                    require(avatar==(k==4),"wrong avatar owner "+DOCK_KEYS[k]);
                    if(k!=4)require(frame.originalIconAttached[k]&&"androidx.appcompat.widget.AppCompatImageView".equals(frame.attachedIconClasses[k]),"original icon not attached "+DOCK_KEYS[k]);
                    if(item.isChecked()){checked++;frame.selected=k;require(selectedId==item.getItemId(),"selected menu identity");}
                }
                require(checked==1,"one selected real item");
                for(int i=0;i<5;i++)for(int j=i+1;j<5;j++)require(!Rect.intersects(frame.bounds[i],frame.bounds[j]),"overlapping tap targets");
                Integer[] sorted={0,1,2,3,4};
                Arrays.sort(sorted,(x,y)->Integer.compare(frame.bounds[y].centerX(),frame.bounds[x].centerX()));
                ArrayList<String> order=new ArrayList<>();
                for(int k:sorted)order.add(DOCK_KEYS[k]);
                frame.order=String.join(",",order);
                value.set(frame);
            }catch(Throwable t){error.set(t);}
        });
        if(error.get()!=null)throw new AssertionError("live dock: "+error.get(),error.get());
        DockFrame frame=value.get();require(frame!=null,"missing live frame");
        // Independently require the visible accessibility label inside each measured target.
        for(int i=0;i<5;i++){
            AccessibilityNodeInfo n=find(DOCK_LABELS[i],5000);
            try{Rect b=new Rect();n.getBoundsInScreen(b);require(frame.bounds[i].contains(b),"accessible label outside measured item "+DOCK_KEYS[i]);}
            finally{n.recycle();}
        }
        Log.i(TAG,"CP_DOCK_FRAME stage="+label+" rtl="+frame.rtl+" selected="+DOCK_KEYS[frame.selected]+" rightToLeft="+frame.order+" bounds="+Arrays.toString(frame.bounds));
        Log.i(TAG,"CP_DOCK_ICON_OBS stage="+label+" ranks="+Arrays.toString(frame.menuRanks)+" menuIcons="+Arrays.toString(frame.itemIcon)+" drawableViews="+Arrays.toString(frame.visibleDrawables));
        Log.i(TAG,"CP_DOCK_ICON_OWNER stage="+label+" classes="+Arrays.toString(frame.attachedIconClasses)+" originalAttached="+Arrays.toString(frame.originalIconAttached));
        return frame;
    }
    private DockFrame dockCapture(String stage,int selected)throws Exception{
        setStage("dock-"+stage);
        captureParity("dock-"+stage);
        DockFrame f=readDock(stage);
        require(f.selected==selected,"unexpected selected item at "+stage);
        return f;
    }
    private void dockTap(DockFrame f,int key)throws Exception{
        requireFocused(HOME);
        Rect b=f.bounds[key];
        Log.i(TAG,"CP_DOCK_TAP key="+DOCK_KEYS[key]+" x="+b.centerX()+" y="+b.centerY()+" once=true");
        shell("input tap "+b.centerX()+" "+b.centerY());
        SystemClock.sleep(1500);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();Application app=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName()),"wrong target");
            require("1".equals(shell("getprop ro.kernel.qemu").trim())&&"1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator required");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"wrong owner application");
            Application tracked=app;runOnMainSync(()->tracked.registerActivityLifecycleCallbacks(dockLifecycle));
            guardSelfTest();
            setStage("dock-home");openSurfaceHome(ctx);
            DockFrame initial=dockCapture("home",0);
            String desired="home,categories,search,downloads,account";
            boolean layout=initial.rtl&&desired.equals(initial.order);
            DockFrame current=initial;
            for(int key:new int[]{1,2,4,0}){
                dockTap(current,key);
                current=dockCapture(key==0?"home-return":DOCK_KEYS[key],key);
                layout&=current.rtl&&desired.equals(current.order);
                if(key==2)find("التصفية",15000).recycle();
                if(key==4)find("الاعدادات",15000).recycle();
            }
            dockTap(current,3);
            setStage("dock-downloads");
            find("تحديث تلقائي · آخر قراءة من محرك التنزيل",45000).recycle();
            find("لا توجد تنزيلات",15000).recycle();
            requireFocused(COMPOSE);captureParity("dock-downloads");
            Log.i(TAG,"CP_DOCK_DOWNLOADS_ENTRY observed=true");
            clickText("إغلاق");
            requireFocused(HOME);
            DockFrame closed=dockCapture("closed",0);
            layout&=closed.rtl&&desired.equals(closed.order);
            Log.i(TAG,"CP_DOCK_ROUTES_OBSERVED selected=home,categories,search,account,home,closed downloads=opened_closed");
            Log.i(TAG,"CP_DOCK_ORDER_GATE desired="+desired+" actual="+initial.order+" pass="+layout);
            require(layout,"five destination RTL order mismatch; evidence retained; no navigation replay");
            result.putString("stream","CP_DOCK_PASS exactFive=true rtl=true searchCenter=true downloadsReturn=true\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("dock-failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_DOCK_FAIL",t);
            result.putString("stream","CP_DOCK_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            if(app!=null){Application tracked=app;runOnMainSync(()->tracked.unregisterActivityLifecycleCallbacks(dockLifecycle));}
        }
    }