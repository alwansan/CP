
    private static final int SEARCH_START=0xc1d, SEARCH_FILTER=0xc1e;
    private String searchMode;
    private static final String FILTER_PASS="CP_HOME_SEARCH_FILTER_PASS";
    private static final class SearchFrame{
        Activity home;
        Object root,ctrl,leaf,vm,fragment;
        Dialog dialog;
        Rect row;
        int dest,depth,visibleMask;
        String state,controls,raw,dismissRaw;
        String categoryStatus="NONE",bindingStatus="NONE",viewStatus="NONE",ime="unknown",surface="-";
        boolean statusShown,progress,error,secondary,retry,labels;
        boolean errorReady(){return "EMPTY".equals(categoryStatus)&&"ERROR".equals(bindingStatus)&&"ERROR".equals(viewStatus)&&statusShown&&!progress&&error&&secondary&&retry&&labels&&"false".equals(ime)&&visibleMask==3;}
        int year;
        boolean same(SearchFrame f){
            return f!=null&&home==f.home&&root==f.root&&ctrl==f.ctrl&&leaf==f.leaf&&vm==f.vm&&fragment==f.fragment&&dialog==f.dialog&&
                dest==f.dest&&depth==f.depth&&visibleMask==f.visibleMask&&Objects.equals(row,f.row)&&Objects.equals(state,f.state)&&Objects.equals(controls,f.controls)&&Objects.equals(dismissRaw,f.dismissRaw)&&year==f.year&&Objects.equals(surface,f.surface);
        }
    }
    private String filterScalar(Object v){
        require(v==null||v instanceof Number||v instanceof CharSequence||v instanceof Boolean,"bounded scalar filter value");
        String s=String.valueOf(v);
        require(s.length()<=4096,"bounded scalar length");
        return (v==null?"null":v.getClass().getName())+":"+s.length()+":"+s;
    }
    private String searchState(Object vm,android.view.View view,Activity a)throws Exception{
        StringBuilder b=new StringBuilder();
        for(String k:new String[]{"m","n","o","p","t","u","v"}){
            Object live=vm.getClass().getField(k).get(vm);
            Object v=live.getClass().getMethod("getValue").invoke(live);
            b.append(k).append('=').append(filterScalar(v)).append(';');
        }
        android.view.View query=view.findViewById(settingsId(a,"searchView","id"));
        android.view.View tabs=view.findViewById(settingsId(a,"tabLayout","id"));
        android.view.View pager=view.findViewById(settingsId(a,"search_view_pager","id"));
        require(query!=null&&tabs!=null&&pager!=null,"exact original search controls");
        b.append("query=").append(filterScalar(query.getClass().getMethod("getQuery").invoke(query).toString()));
        b.append(";tabs=").append(tabs.getClass().getMethod("getTabCount").invoke(tabs));
        b.append(";selected=").append(tabs.getClass().getMethod("getSelectedTabPosition").invoke(tabs));
        b.append(";page=").append(pager.getClass().getMethod("getCurrentItem").invoke(pager));
        b.append(";modelTab=").append(vm.getClass().getField("r").getInt(vm));
        return b.toString();
    }
    // Read-only prediction of exactly the source-observed offline normalization.
    private String searchExpected(int year,int category,int count){
        require(year>=1900&&year<=2100,"bounded model year");
        StringBuilder b=new StringBuilder();
        Object[] values={"",category,0,count,"1900",String.valueOf(year),""};
        String[] keys={"m","n","o","p","t","u","v"};
        for(int j=0;j<keys.length;j++)b.append(keys[j]).append('=').append(filterScalar(values[j])).append(';');
        b.append("query=").append(filterScalar("")).append(";tabs=3;selected=0;page=0;modelTab=0");
        return b.toString();
    }
    private String searchDismissValues(Object vm,android.view.View panel,Activity a)throws Exception{
        Object live=vm.getClass().getField("s").get(vm);
        String[] years=(String[])live.getClass().getMethod("getValue").invoke(live);
        require(years!=null,"actual original year choices");
        android.widget.NumberPicker first=(android.widget.NumberPicker)panel.findViewById(settingsId(a,"filter_first_year_picker","id"));
        android.widget.NumberPicker last=(android.widget.NumberPicker)panel.findViewById(settingsId(a,"filter_second_year_picker","id"));
        android.view.View spinner=panel.findViewById(settingsId(a,"filter_category_spinner","id"));
        android.view.View rating=panel.findViewById(settingsId(a,"filter_rating_slider","id"));
        android.widget.EditText input=(android.widget.EditText)panel.findViewById(settingsId(a,"textInputEditText","id"));
        int n=(Integer)spinner.getClass().getMethod("getSelectedIndex").invoke(spinner);
        int o=((Number)rating.getClass().getMethod("getValue").invoke(rating)).intValue();
        return "m="+filterScalar(input.getText().toString())+";n="+filterScalar(n)+";o="+filterScalar(o)+";t="+filterScalar(years[first.getValue()])+";u="+filterScalar(years[last.getValue()])+";";
    }
    // Observe the actual original dialog surface, not just hidden control values.
    // No calls to setStatus, network retry, focus or IME mutation.
    private String searchStatusName(Object value){
        if(value==null)return "NONE";
        require(value instanceof Enum&&"com.shabakaty.downloader.tj$a".equals(value.getClass().getName()),"exact original status enum");
        String name=((Enum<?>)value).name();
        require(Arrays.asList("SUCCESS","ERROR","LOADING","EMPTY").contains(name),"bounded status");
        return name;
    }
    private void searchSurface(SearchFrame f,android.view.View panel,Activity a)throws Exception{
        require(panel instanceof android.view.ViewGroup,"actual original filter root");
        android.view.ViewGroup group=(android.view.ViewGroup)panel;
        android.view.View status=null;
        for(int j=0;j<group.getChildCount();j++){
            android.view.View child=group.getChildAt(j);
            if("com.shabakaty.cinemana.utils.StatusView".equals(child.getClass().getName())){
                require(status==null,"unique original status view");status=child;
            }
        }
        require(status!=null,"actual original filter StatusView");
        // vs0.i reads xk.d LiveData directly into StatusView.setStatus; hz3.w is a separate category result.
        Object binding=Class.forName("com.shabakaty.downloader.xk").getField("d").get(f.vm);
        require(binding!=null&&"com.shabakaty.downloader.xv2".equals(binding.getClass().getName()),"actual original binding status LiveData");
        f.bindingStatus=searchStatusName(binding.getClass().getMethod("getValue").invoke(binding));
        Object live=f.vm.getClass().getField("w").get(f.vm);
        Object result=live.getClass().getMethod("getValue").invoke(live);
        if(result!=null){
            require("com.shabakaty.downloader.tj".equals(result.getClass().getName()),"actual original category result");
            f.categoryStatus=searchStatusName(result.getClass().getField("a").get(result));
        }
        f.viewStatus=searchStatusName(status.getClass().getMethod("getStatus").invoke(status));
        android.view.View progress=status.findViewById(settingsId(a,"status_progress_bar","id"));
        android.view.View error=status.findViewById(settingsId(a,"status_error_text","id"));
        android.view.View secondary=status.findViewById(settingsId(a,"status_error_text_secondary","id"));
        android.view.View retry=status.findViewById(settingsId(a,"status_retry_button","id"));
        f.statusShown=status.isShown();
        if(progress!=null&&error instanceof android.widget.TextView&&secondary instanceof android.widget.TextView&&retry instanceof android.widget.TextView){
            f.progress=progress.isShown();f.error=error.isShown();f.secondary=secondary.isShown();
            f.retry=retry.isShown()&&retry.isEnabled()&&retry.isClickable();
            f.labels=a.getString(settingsId(a,"connection_problem_txt","string")).equals(((android.widget.TextView)error).getText().toString())&&
                a.getString(settingsId(a,"please_check_your_internet_and_try_again_txt","string")).equals(((android.widget.TextView)secondary).getText().toString())&&
                a.getString(settingsId(a,"retry_txt","string")).equals(((android.widget.TextView)retry).getText().toString());
        }
        android.view.WindowInsets insets=f.dialog.getWindow().getDecorView().getRootWindowInsets();
        f.ime=insets==null?"unknown":String.valueOf(insets.isVisible(android.view.WindowInsets.Type.ime()));
        f.surface=settingsHash(f.categoryStatus+"|"+f.bindingStatus+"|"+f.viewStatus+"|"+f.statusShown+"|"+f.progress+"|"+f.error+"|"+f.secondary+"|"+f.retry+"|"+f.labels+"|"+f.ime);
    }
    private void searchSurfaceLog(String marker,String mode,SearchFrame f){
        Log.i(TAG,marker+" mode="+mode+" home="+nestedId(f.home)+" root="+nestedId(f.root)+" controller="+nestedId(f.ctrl)+" leaf="+nestedId(f.leaf)+" vm="+nestedId(f.vm)+
            " dialog="+nestedId(f.fragment)+" state="+f.state+" mask="+f.visibleMask+" category="+f.categoryStatus+" binding="+f.bindingStatus+" status="+f.viewStatus+" shown="+f.statusShown+" progress="+f.progress+
            " error="+f.error+" secondary="+f.secondary+" retry="+f.retry+" labels="+f.labels+" ime="+f.ime+" digest="+f.surface+" ready="+f.errorReady());
    }
    private SearchFrame searchInspect(HomeDockObserver o,int expected)throws Exception{
        final SearchFrame[] out={null};
        onMainChecked(()->{
            Activity a=o.resumed.get();
            if(a==null||a.isDestroyed()||a.isFinishing())return;
            Object manager=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
            Object root=manager.getClass().getField("u").get(manager);
            if(root==null||!"com.shabakaty.downloader.du3".equals(root.getClass().getName()))return;
            int container=settingsId(a,"search_fragment_container","id");
            require(container==0x7f0a03ea&&(Integer)root.getClass().getMethod("Y1").invoke(root)==container,"exact original search graph");
            Object host=Class.forName("com.shabakaty.downloader.ek").getField("w").get(root);
            if(host==null)return;
            Object ctrl=host.getClass().getMethod("Y1").invoke(host);
            require(ctrl==Class.forName("com.shabakaty.downloader.kl3").getMethod("c",Activity.class,int.class).invoke(null,a,container),"same original search controller");
            Object graph=ctrl.getClass().getMethod("g").invoke(ctrl);
            require(graph.getClass().getField("A").getInt(graph)==SEARCH_START,"actual original search start");
            Object dest=ctrl.getClass().getMethod("e").invoke(ctrl);
            if(dest==null)return;
            int id=dest.getClass().getField("t").getInt(dest),depth=(Integer)ctrl.getClass().getMethod("f").invoke(ctrl);
            if(id!=expected||depth!=(expected==SEARCH_START?1:2))return;
            Object child=host.getClass().getMethod("getChildFragmentManager").invoke(host);
            Object leaf=child.getClass().getField("u").get(child);
            if(leaf==null||!"com.shabakaty.downloader.yy3".equals(leaf.getClass().getName()))return;
            android.view.View leafView=(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
            if(leafView==null||!leafView.isShown()||leafView.getId()!=0x7f0a03f0)return;
            Object vm=leaf.getClass().getMethod("c2").invoke(leaf);
            require("com.shabakaty.downloader.hz3".equals(vm.getClass().getName()),"actual original search model");
            Object fragment=child.getClass().getMethod("I",String.class).invoke(child,"androidx-nav-fragment:navigator:dialog:0");
            SearchFrame f=new SearchFrame();f.home=a;f.root=root;f.ctrl=ctrl;f.leaf=leaf;f.vm=vm;f.dest=id;f.depth=depth;
            f.raw=searchState(vm,leafView,a);f.state=settingsHash(f.raw);f.year=vm.getClass().getField("l").getInt(vm);
            if(expected==SEARCH_START){
                if(!a.hasWindowFocus()||fragment!=null)return;
                android.view.View row=leafView.findViewById(settingsId(a,"search_adv_filter","id"));
                require(row!=null&&row.getId()==0x7f0a03df,"actual filter button ID");
                f.row=settingsBounds(row);
                if(f.row==null)return;
                f.controls="-";
            }else{
                if(fragment==null||!"com.shabakaty.downloader.u4".equals(fragment.getClass().getName()))return;
                Dialog dialog=(Dialog)Class.forName("com.shabakaty.downloader.ct0").getField("C").get(fragment);
                if(dialog==null||!dialog.isShowing()||dialog.getWindow()==null||!dialog.getWindow().getDecorView().hasWindowFocus())return;
                android.view.View v=(android.view.View)fragment.getClass().getMethod("getView").invoke(fragment);
                if(v==null||!v.isShown())return;
                require(fragment.getClass().getMethod("f2").invoke(fragment)==vm,"original dialog shares search view model");
                android.view.View panel=v.findViewById(settingsId(a,"filter_root_linear_layout","id"));
                if(panel==null||!panel.isShown())return;
                android.view.View title=panel.findViewById(settingsId(a,"textView12","id"));
                String label=a.getString(settingsId(a,"filter_results_txt","string"));
                if(!(title instanceof android.widget.TextView)||!title.isShown()||!label.equals(((android.widget.TextView)title).getText().toString()))return;
                StringBuilder controls=new StringBuilder();
                String[] keys={"imageView7","filter_clear_all_button","filter_root_scroll","filter_first_year_picker","filter_second_year_picker","filter_category_spinner","filter_rating_slider","textInputEditText"};
                for(int j=0;j<keys.length;j++){
                    android.view.View control=panel.findViewById(settingsId(a,keys[j],"id"));
                    require(control!=null,"actual original filter control "+keys[j]);
                    if(control.isShown())f.visibleMask|=1<<j;
                    controls.append(keys[j]).append(':').append(control.isShown()).append(':').append(control.isEnabled()).append(';');
                    if(control instanceof android.widget.NumberPicker){
                        android.widget.NumberPicker np=(android.widget.NumberPicker)control;
                        controls.append(np.getMinValue()).append(':').append(np.getMaxValue()).append(':').append(np.getValue()).append(';');
                    }else if(keys[j].equals("filter_rating_slider")){
                        controls.append(control.getClass().getMethod("getValue").invoke(control)).append(';');
                    }else if(keys[j].equals("filter_category_spinner")){
                        controls.append(control.getClass().getMethod("getSelectedIndex").invoke(control)).append(';');
                    }else if(control instanceof android.widget.TextView){
                        controls.append(filterScalar(((android.widget.TextView)control).getText().toString())).append(';');
                    }
                }
                require((f.visibleMask&1)!=0,"actual visible dialog close control");
                f.fragment=fragment;f.dialog=dialog;f.controls=settingsHash(controls.toString());f.dismissRaw=searchDismissValues(vm,panel,a);searchSurface(f,panel,a);
            }
            out[0]=f;
        });
        return out[0];
    }
    private void searchWindowGuard(SearchFrame f)throws Exception{
        if(f.dialog==null){
            avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
        }else{
            onMainChecked(()->require(f.dialog.isShowing()&&f.dialog.getWindow()!=null&&f.dialog.getWindow().getDecorView().hasWindowFocus(),"actual focused filter dialog"));
            require(getUiAutomation().clearCache(),"fresh dialog accessibility tree");
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            require(root!=null,"actual active filter window");
            try{
                require(PKG.equals(str(root.getPackageName()))&&!lifeOptionalUpdateVisible(root),"no foreign or startup update window over filter");
                AccessibilityNodeInfo title=walk(root,f.home.getString(settingsId(f.home,"filter_results_txt","string")),0,new int[]{1024});
                require(title!=null,"actual visible filter title in active window");
                title.recycle();
            }finally{root.recycle();}
        }
    }
    private SearchFrame searchAwait(HomeDockObserver o,int expected,String mode,String phase)throws Exception{
        return searchAwait(o,expected,mode,phase,null);
    }
    private SearchFrame searchAwait(HomeDockObserver o,int expected,String mode,String phase,SearchFrame entry)throws Exception{
        boolean filter=expected==SEARCH_FILTER;
        long deadline=SystemClock.elapsedRealtime()+(filter?45000:15000);SearchFrame last=null,firstDialog=null;
        int stable=0;
        do{
            SearchFrame f=searchInspect(o,expected);
            if(filter&&f!=null){
                require(entry!=null&&entry.home==f.home&&entry.root==f.root&&entry.ctrl==f.ctrl&&entry.leaf==f.leaf&&entry.vm==f.vm&&entry.raw.equals(f.raw),"same original untouched entry throughout natural surface settlement");
                if(firstDialog==null)firstDialog=f;
                require(firstDialog.fragment==f.fragment&&firstDialog.dialog==f.dialog,"same actual original dialog throughout settlement");
                searchSurfaceLog("CP_HOME_SEARCH_SURFACE_SAMPLE",mode,f);
            }
            boolean ready=f!=null&&(!filter||f.errorReady());
            stable=ready?(f.same(last)?stable+1:1):0;
            if(ready&&stable>=(filter?3:2)){
                searchWindowGuard(f);
                if(filter)searchSurfaceLog("CP_HOME_SEARCH_SURFACE_SETTLED",mode,f);
                Log.i(TAG,"CP_HOME_SEARCH_FRAME mode="+mode+" phase="+phase+" home="+nestedId(f.home)+" root="+nestedId(f.root)+" controller="+nestedId(f.ctrl)+
                    " leaf="+nestedId(f.leaf)+" vm="+nestedId(f.vm)+" dialog="+(f.fragment==null?0:nestedId(f.fragment))+" dest="+f.dest+" depth="+f.depth+
                    " state="+f.state+" controls="+f.controls+" visibleMask="+f.visibleMask+" stableFrames="+(filter?3:2));
                Log.i(TAG,"CP_HOME_SEARCH_TYPED mode="+mode+" phase="+phase+" year="+f.year+" state="+f.state+" dismiss="+(f.dismissRaw==null?"-":settingsHash(f.dismissRaw)));
                return f;
            }
            last=f;SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("actual search frame "+mode+"/"+phase+" dest="+expected);
    }
    private void searchCapture(String label,SearchFrame f)throws Exception{
        require(label.matches("[a-z-]+"),"bounded capture");
        if(f!=null)searchWindowGuard(f);
        shell("screencap -p /data/local/tmp/cp-home-search-"+label+".png");
        if(f!=null){searchWindowGuard(f);Log.i(TAG,"CP_HOME_SEARCH_CAPTURE label="+label);}
    }
    private SearchFrame[] searchExercise(HomeDockObserver o,String mode)throws Exception{
        SearchFrame before=searchAwait(o,SEARCH_START,mode,"before");
        searchCapture(mode+"-before",before);
        require(before.raw.equals(searchExpected(before.year,0,0)),"natural original default state, not seeded or reset");
        searchWindowGuard(before);
        Log.i(TAG,"CP_HOME_SEARCH_TAP mode="+mode+" target=originalFilter bounds="+before.row+" once=true");
        shell("input tap "+before.row.centerX()+" "+before.row.centerY());
        SearchFrame opened=searchAwait(o,SEARCH_FILTER,mode,"filter",before);
        searchCapture(mode+"-filter",opened);
        require(before.year==opened.year&&before.raw.equals(opened.raw)&&opened.visibleMask==3,"untouched state at actual offline dialog open");
        String expectedControls="m="+filterScalar("")+";n="+filterScalar(-1)+";o="+filterScalar(0)+";t="+filterScalar("1900")+";u="+filterScalar(String.valueOf(before.year))+";";
        require(expectedControls.equals(opened.dismissRaw),"actual original hidden controls predict category -1 with unchanged years/rating/text");
        Log.i(TAG,"CP_HOME_SEARCH_DISMISS_INPUT mode="+mode+" category=-1 rating=0 textEmpty=true firstYear=1900 lastYear="+before.year+" digest="+settingsHash(opened.dismissRaw));
        searchWindowGuard(opened);
        SearchFrame preBack=searchInspect(o,SEARCH_FILTER);
        require(preBack!=null&&preBack.same(opened)&&preBack.errorReady(),"same actual settled category EMPTY, binding/view ERROR and no IME immediately before Back");
        searchSurfaceLog("CP_HOME_SEARCH_SURFACE_PRE_BACK",mode,preBack);
        Log.i(TAG,"CP_HOME_SEARCH_BACK mode="+mode+" once=true");
        shell("input keyevent 4");
        SearchFrame after=searchAwait(o,SEARCH_START,mode,"after");
        searchCapture(mode+"-after",after);
        require(before.home==opened.home&&before.home==after.home&&before.root==opened.root&&before.root==after.root&&before.ctrl==opened.ctrl&&before.ctrl==after.ctrl&&
            before.leaf==opened.leaf&&before.leaf==after.leaf&&before.vm==opened.vm&&before.vm==after.vm,"same original search graph/model through dialog and Back");
        require(before.year==after.year&&after.raw.equals(searchExpected(before.year,-1,1)),"exact original dismiss delta n:0->-1 p:0->1, every other measured field unchanged");
        onMainChecked(()->require(!opened.dialog.isShowing(),"original dialog dismissed"));
        Log.i(TAG,"CP_HOME_SEARCH_RETURN mode="+mode+" sameGraph=true sameModel=true originalDialogDismissed=true exactDismissDelta=true category=0:-1 count=0:1");
        return new SearchFrame[]{before,opened,after};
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
            guardSelfTest();
            Application tracked=app;onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            setStage("search-startup");
            settingsOpenHome(ctx,observer);
            Activity initial=observer.resumed.get();
            require("legacy".equals(searchMode)||"compose".equals(searchMode),"explicit isolated comparison mode");
            String mode=searchMode;
            HomeDockState old=awaitHomeDock(observer,0,"search-"+mode+"-home");
            if("legacy".equals(mode)){
                avatarRequireUnobstructedFirstTap();tapHomeDock(old,2);
                awaitHomeDock(observer,2,"search-legacy-entry");
                setStage("search-legacy-filter");
                searchExercise(observer,mode);
                old=awaitHomeDock(observer,2,"search-legacy-return");
                avatarRequireUnobstructedFirstTap();tapHomeDock(old,0);
                awaitHomeDock(observer,0,"search-legacy-home-return");
                require(observer.resumed.get()==initial,"same original Home without mount");
                Log.i(TAG,"CP_HOME_SEARCH_LEGACY_INTACT noMount=true");
            }else{
                setStage("search-mount");
                mounted=mountActualHome(observer);final MountedHome h=mounted;
                require(h.activity==initial,"same actual Home");final android.view.View compose=h.nav.getChildAt(1);
                Rect[] bounds=awaitMountedHome(h,observer,0,0,"search-mounted");
                avatarRequireUnobstructedFirstTap();tapMountedHome(bounds,2);
                awaitMountedHome(h,observer,2,1,"search-compose-entry");
                setStage("search-compose-filter");
                searchExercise(observer,mode);
                bounds=awaitMountedHome(h,observer,2,1,"search-compose-return");
                avatarRequireUnobstructedFirstTap();tapMountedHome(bounds,0);
                awaitMountedHome(h,observer,0,2,"search-compose-home-return");
                setStage("search-rollback");
                onMainChecked(()->{
                    h.handle.close();h.handle.close();
                    require(h.requests==2&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&compose.getParent()==null&&!compose.isAttachedToWindow()&&
                        h.legacy.getVisibility()==android.view.View.VISIBLE&&h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"exact original dock rollback");
                });
                awaitHomeDock(observer,0,"search-restored");
                avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
                shell("screencap -p /data/local/tmp/cp-home-search-rollback.png");
                avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);Log.i(TAG,"CP_HOME_SEARCH_CAPTURE label=rollback");
            }
            SettingsStartupState state=settingsStartupState(observer);
            require(state!=null&&state.home==initial&&state.focused&&!state.pending&&!state.running&&state.started>0&&!state.optout&&recoveries==0,"same original settled Home after rollback");
            Log.i(TAG,"CP_HOME_SEARCH_FINAL home="+nestedId(initial)+" pending=false running=false optout=false");
            String pass=FILTER_PASS+" mode="+mode+" originalDialog=verified sameGraph=true exactDismissDelta=true taps=3 backs=1 requests="+("legacy".equals(mode)?0:2)+" rollback="+("legacy".equals(mode)?"notMounted":"verified");
            Log.i(TAG,pass);result.putString("stream",pass+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{searchCapture("failure",null);diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_SEARCH_FILTER_FAIL",t);result.putString("stream","CP_HOME_SEARCH_FILTER_FAIL "+Log.getStackTraceString(t));
        }finally{
            try{
                final MountedHome h=mounted;if(h!=null)onMainChecked(()->h.handle.close());
                if(registered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(observer));}
                Log.i(TAG,"CP_HOME_SEARCH_CLEANUP_COMPLETE beforeFinish=true");
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;Log.e(TAG,"CP_HOME_SEARCH_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_SEARCH_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
        }
        finish(code,result);
    }
