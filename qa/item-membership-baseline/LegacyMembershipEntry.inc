    // QA only, actual original UI. No mutation DAO invocation in this test.
    private static final String LEGACY_TARGET="CP disposable UI 2";
    private static final String LEGACY_ADD="اضف لمجموعة", LEGACY_REMOVE="حذف من المجموعة";
    private static final String LEGACY_SOURCE="CP membership source", LEGACY_DEST="CP membership destination", LEGACY_EMPTY="CP membership empty";
    private void collectCompletedViews(android.view.View v,int id,List<android.view.View> out){
        if(v.getId()==id&&v.isShown())out.add(v);
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int n=0;n<g.getChildCount();n++)collectCompletedViews(g.getChildAt(n),id,out);
        }
    }
    private void completedMenu(Activity a,UiFixture f)throws Exception{
        requireFocused(LEGACY);
        find(LEGACY_TARGET,15000).recycle();
        final Throwable[] failure={null}; final boolean[] clicked={false};
        long deadline=SystemClock.elapsedRealtime()+15000;
        do{
            runOnMainSync(()->{
                try{
                    require(!a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus(),"original activity active");
                    List<android.view.View> buttons=new ArrayList<>();
                    int buttonId=a.getResources().getIdentifier("download_button","id",PKG);
                    int titleId=a.getResources().getIdentifier("download_title","id",PKG);
                    require(buttonId!=0&&titleId!=0,"pinned original view IDs");
                    collectCompletedViews(a.getWindow().getDecorView(),buttonId,buttons);
                    android.view.View target=null;
                    for(android.view.View b:buttons){
                        require("com.shabakaty.downloader.views.DownloadButton".equals(b.getClass().getName()),"original button class");
                        if(f.id(2).equals(b.getClass().getMethod("getExternalId").invoke(b))){
                            require(target==null,"unique live exact external id");target=b;
                        }
                    }
                    if(target==null)return;
                    if(!(target.getParent() instanceof android.view.View))throw new AssertionError("original row parent");
                    android.view.View title=((android.view.View)target.getParent()).findViewById(titleId);
                    require(title instanceof android.widget.TextView&&LEGACY_TARGET.contentEquals(((android.widget.TextView)title).getText()),"exact original row title");
                    Rect rect=new Rect();require(target.getGlobalVisibleRect(rect)&&!rect.isEmpty()&&target.isShown()&&target.isEnabled()&&target.isClickable(),"visible enabled completed button");
                    Object transfer=target.getClass().getField("H").get(target);
                    if(transfer==null)return; // wait for original observer; never click a noncompleted button.
                    require(f.row.isInstance(transfer)&&f.id(2).equals(f.row.getField("s").get(transfer))&&f.task(2)==f.row.getField("r").getInt(transfer),"exact live transport identity");
                    Object state=f.row.getField("z").get(transfer);
                    if(!(state instanceof Enum)||!"COMPLETED".equals(((Enum<?>)state).name()))return;
                    // Status.kt: xc4.y is COMPLETED; xc4.x is PAUSED.
                    // pv0 routes d()/D to PAUSED, c()/C to COMPLETED.
                    require(state==f.status.getField("y").get(null)&&Boolean.TRUE.equals(f.row.getMethod("c").invoke(transfer))
                        &&Boolean.FALSE.equals(f.row.getMethod("a").invoke(transfer))
                        &&Boolean.FALSE.equals(f.row.getMethod("b").invoke(transfer))
                        &&Boolean.FALSE.equals(f.row.getMethod("d").invoke(transfer)),"original completed-only predicate, not pause/error/active");
                    require("التحميل اكتمل".contentEquals(target.getContentDescription()),"drawn completed button description");
                    Object callback=target.getClass().getField("C").get(target);
                    Class<?> wrapper=f.type("st2$d"),listenerType=f.type("i63"),bindingType=f.type("o42"),rowBinding=f.type("n42");
                    require(wrapper.isInstance(callback)&&wrapper.getField("s").get(callback)==target,"exact completed view callback wrapper");
                    Object listener=wrapper.getField("r").get(callback);
                    require(listenerType.isInstance(listener)&&listenerType.getField("s").getInt(listener)==3,"completed listener route 3 only");
                    Object binding=listenerType.getField("r").get(listener);
                    require(bindingType.isInstance(binding)&&bindingType.getField("W").get(binding)==listener
                        &&rowBinding.getField("M").get(binding)==target,"same original completed row binding");
                    Object item=rowBinding.getField("S").get(binding);
                    require(f.item.isInstance(item)&&f.id(2).equals(f.item.getField("id").get(item))
                        &&f.task(2)==f.item.getField("downloadTaskId").getInt(item)
                        &&f.type("bx0").isInstance(rowBinding.getField("T").get(binding)),"exact bound item and original downloads fragment");
                    // Actual original View click, not invoking a callback/DAO directly. Guard
                    // and dispatch share one main-thread turn. No repeat after attempted click.
                    Log.i(TAG,"CP_LEGACY_ITEM_COMPLETED_GUARD ordinal=2 exactTask=true state=COMPLETED predicate=c callback=C route=3 binding=exact bounds="+rect);
                    clicked[0]=true;
                    require(target.performClick(),"original completed view click rejected");
                }catch(Throwable t){failure[0]=t;}
            });
            if(failure[0]!=null)throw new AssertionError("refused unsafe completed click",failure[0]);
            if(clicked[0])return;
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("no guarded original completed view");
    }
    private AccessibilityNodeInfo legacySheet(String title,String[] options)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+10000;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{
                if(PKG.equals(str(root.getPackageName()))){
                    List<AccessibilityNodeInfo> sheets=root.findAccessibilityNodeInfosByViewId(PKG+":id/recycler_bottom_lists");
                    try{
                        if(sheets.size()==1){
                            AccessibilityNodeInfo sheet=sheets.get(0);
                            Rect b=new Rect();sheet.getBoundsInScreen(b);
                            if(sheet.isVisibleToUser()&&!b.isEmpty()){
                                AccessibilityNodeInfo heading=uniqueSurfaceNode(root,title);
                                boolean ready=heading!=null;if(heading!=null)heading.recycle();
                                for(String option:options){
                                    AccessibilityNodeInfo n=uniqueSurfaceNode(sheet,option);
                                    ready&=n!=null;if(n!=null)n.recycle();
                                }
                                if(ready)return AccessibilityNodeInfo.obtain(sheet);
                            }
                        }
                    }finally{for(AccessibilityNodeInfo n:sheets)n.recycle();}
                }
            }finally{root.recycle();}
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing exact original bottom sheet "+title);
    }
    private void noSheet()throws Exception{
        long deadline=SystemClock.elapsedRealtime()+12000;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{
                if(PKG.equals(str(root.getPackageName()))){
                    List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(PKG+":id/recycler_bottom_lists");
                    boolean visible=false;
                    try{for(AccessibilityNodeInfo n:nodes)visible|=n.isVisibleToUser();}
                    finally{for(AccessibilityNodeInfo n:nodes)n.recycle();}
                    if(!visible){requireFocused(LEGACY);return;}
                }
            }finally{root.recycle();}
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original sheet did not close");
    }
    private void sheetClick(String title,String option,String... options)throws Exception{
        require(LEGACY_ADD.equals(option)||LEGACY_REMOVE.equals(option)||LEGACY_SOURCE.equals(option)||LEGACY_DEST.equals(option),"membership-only allowlist");
        AccessibilityNodeInfo sheet=legacySheet(title,options);
        AccessibilityNodeInfo n=null;
        try{
            n=uniqueSurfaceNode(sheet,option);
            require(n!=null,"unique membership option");
            Rect scope=new Rect();sheet.getBoundsInScreen(scope);
            for(int depth=0;depth<5&&n!=null;depth++){
                Rect b=new Rect();n.getBoundsInScreen(b);
                require(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&!b.isEmpty()&&scope.contains(b)&&!n.equals(sheet),"refuse click outside exact sheet option");
                if(n.isClickable()){
                    Log.i(TAG,"CP_LEGACY_ITEM_ACTION label="+option+" depth="+depth);
                    require(n.performAction(AccessibilityNodeInfo.ACTION_CLICK),"original membership click rejected");
                    return;
                }
                AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
            }
            throw new AssertionError("no exact clickable membership option");
        }finally{if(n!=null)n.recycle();sheet.recycle();}
    }
    private void itemMenu(Activity a,UiFixture f,boolean assigned,String label)throws Exception{
        completedMenu(a,f);
        String option=assigned?LEGACY_REMOVE:LEGACY_ADD;
        AccessibilityNodeInfo sheet=legacySheet(LEGACY_TARGET,new String[]{option,"حذف"});
        try{
            AccessibilityNodeInfo forbidden=uniqueSurfaceNode(sheet,assigned?LEGACY_ADD:LEGACY_REMOVE);
            if(forbidden!=null){forbidden.recycle();throw new AssertionError("unexpected opposite membership action");}
        }finally{sheet.recycle();}
        captureParity(label);
    }
    private void itemPicker(String label)throws Exception{
        AccessibilityNodeInfo sheet=legacySheet(LEGACY_ADD,new String[]{LEGACY_SOURCE,LEGACY_DEST,LEGACY_EMPTY,"انشئ مجموعة جديدة"});
        sheet.recycle();captureParity(label);
    }
    private List<Integer> legacyBindings(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,downloadTaskId,collectionID FROM CinemanaDownloadItem ORDER BY id LIMIT 5",0);
        android.database.Cursor c=null;List<Integer> values=new ArrayList<>();
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==4,"exact fixture rows");int n=0;
            while(c.moveToNext()){
                n++;require(f.id(n).equals(c.getString(0))&&f.task(n)==c.getInt(1),"exact fixture identity");
                values.add(c.getInt(2));
            }
            return values;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void awaitLegacyBinding(UiFixture f,List<Integer> from,List<Integer> to)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+15000;
        do{
            List<Integer> b=legacyBindings(f);
            if(b.equals(to))return;
            require(b.equals(from),"unexpected intermediate membership; no retries");
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original membership action not observed; no replay");
    }
    private void legacyState(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime,String label)throws Exception{
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"legacy-item-"+label);
        require(f.count(f.ar,"CinemanaDownloadItem")==4&&f.count(f.tr,"Downloads")==4,"exact counts");
    }
    private void legacyItems(String label)throws Exception{
        noSheet();
        find(LEGACY_TARGET,15000).recycle();
        require(captureParity(label).equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"four original root items");
    }
    private void legacyMembership(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"no preexisting groups");
        Map<Integer,List<String>> groups=new TreeMap<>();
        groups.put(MUTATION_A,Arrays.asList("CP membership source",""));
        groups.put(MUTATION_B,Arrays.asList("CP membership destination",""));
        groups.put(MUTATION_EMPTY,Arrays.asList("CP membership empty",""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-item-membership-baseline-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"fresh exact file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original path");
        f.transaction(f.ar,()->{Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> g:groups.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group insert");
            }return null;});
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),
            root=Arrays.asList(MUTATION_A,0,MUTATION_B,0),
            dest=Arrays.asList(MUTATION_A,MUTATION_B,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        legacyState(f,groups,original,data,file,sha,mtime,"seed");
        android.app.Instrumentation.ActivityMonitor monitor=addMonitor(LEGACY,null,false);
        openParity(ctx,LEGACY);
        Activity activity=waitForMonitorWithTimeout(monitor,10000);
        require(activity!=null&&LEGACY.equals(activity.getClass().getName()),"actual original activity monitor");
        legacyItems("item-root-before");
        setStage("legacy-item-menu-cancel");
        itemMenu(activity,f,true,"item-assigned-menu");
        shell("input keyevent 4");
        legacyItems("item-menu-canceled");
        legacyState(f,groups,original,data,file,sha,mtime,"menu-cancel");
        setStage("legacy-item-unassign");
        itemMenu(activity,f,true,"item-remove-menu");
        sheetClick(LEGACY_TARGET,LEGACY_REMOVE,LEGACY_REMOVE,"حذف");
        awaitLegacyBinding(f,original,root);
        legacyItems("item-unassigned");
        legacyState(f,groups,root,data,file,sha,mtime,"unassign");
        setStage("legacy-item-picker-cancel");
        itemMenu(activity,f,false,"item-add-menu");
        sheetClick(LEGACY_TARGET,LEGACY_ADD,LEGACY_ADD,"حذف");
        itemPicker("item-picker-cancel");
        legacyState(f,groups,root,data,file,sha,mtime,"picker-open");
        shell("input keyevent 4");legacyItems("item-picker-canceled");
        legacyState(f,groups,root,data,file,sha,mtime,"picker-cancel");
        setStage("legacy-item-assign-destination");
        itemMenu(activity,f,false,"item-add-menu-again");
        sheetClick(LEGACY_TARGET,LEGACY_ADD,LEGACY_ADD,"حذف");
        itemPicker("item-picker-destination");
        sheetClick(LEGACY_ADD,LEGACY_DEST,LEGACY_SOURCE,LEGACY_DEST,LEGACY_EMPTY,"انشئ مجموعة جديدة");
        awaitLegacyBinding(f,root,dest);
        legacyItems("item-destination");
        legacyState(f,groups,dest,data,file,sha,mtime,"destination");
        itemMenu(activity,f,true,"item-destination-menu");
        shell("input keyevent 4");legacyItems("item-return");
        legacyState(f,groups,dest,data,file,sha,mtime,"return");
        // Leave the verified synthetic rows and non-media file intact on the
        // disposable emulator. No file deletion or engine cleanup requested.
        Log.i(TAG,"CP_LEGACY_ITEM_BASELINE_PASS menuCancel=verified unassign=verified pickerCancel=verified assign=verified exactId=verified file=stable retained=true");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            guardSelfTest();Context ctx=getTargetContext();setStage("legacy-item-home");openSurfaceHome(ctx);
            legacyMembership(ctx);
            result.putString("stream","CP_LEGACY_ITEM_BASELINE_MODE_PASS retained=verified\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();captureParity("item-failure");}catch(Throwable ignored){}
            Log.e(TAG,"CP_LEGACY_ITEM_BASELINE_MODE_FAIL",t);result.putString("stream","CP_LEGACY_ITEM_BASELINE_MODE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
