    // QA-only: exact original completed-button path, then deletion dialog.
    // The positive decision is deliberately never performed.
    private void deleteDialogOpen(Activity activity,UiFixture f,String label)throws Exception{
        completedMenu(activity,f);
        AccessibilityNodeInfo sheet=legacySheet(LEGACY_TARGET,new String[]{LEGACY_REMOVE,"حذف"});
        AccessibilityNodeInfo n=null;
        try{
            require(uniqueSurfaceNode(sheet,LEGACY_ADD)==null,"assigned target cannot offer add");
            n=uniqueSurfaceNode(sheet,"حذف");
            require(n!=null,"one exact original delete menu option");
            Rect scope=new Rect();sheet.getBoundsInScreen(scope);
            captureParity(label+"-menu");
            for(int depth=0;depth<5&&n!=null;depth++){
                Rect b=new Rect();n.getBoundsInScreen(b);
                require(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&!b.isEmpty()&&scope.contains(b)&&!n.equals(sheet),"delete dialog open must stay within exact sheet row");
                if(n.isClickable()){
                    // Source audited: bx0.D0 -> vw0 -> bx0.l2 constructs a
                    // dialog, while qh0 route 2 is the separate positive action.
                    require(n.performAction(AccessibilityNodeInfo.ACTION_CLICK),"delete dialog open click");
                    Log.i(TAG,"CP_LEGACY_ITEM_DELETE_DIALOG_OPEN label="+label+" ordinal=2");
                    return;
                }
                AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
            }
            throw new AssertionError("no exact clickable delete dialog opener");
        }finally{if(n!=null)n.recycle();sheet.recycle();}
    }
    private void deleteDecision(String label,boolean negative)throws Exception{
        find("الحذف",10000).recycle();find("هل تريد الحذف؟",10000).recycle();
        find("نعم",10000).recycle();find("كلا",10000).recycle();
        captureParity(label+"-dialog");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow(),yes=null,no=null,title=null,message=null;
        require(root!=null,"original delete decision root");
        try{
            require(PKG.equals(str(root.getPackageName())),"original delete dialog package");
            title=uniqueSurfaceNode(root,"الحذف");message=uniqueSurfaceNode(root,"هل تريد الحذف؟");
            yes=uniqueSurfaceNode(root,"نعم");no=uniqueSurfaceNode(root,"كلا");
            require(title!=null&&message!=null&&yes!=null&&no!=null,"exact original decision controls");
            require(yes.isEnabled()&&yes.isClickable()&&no.isEnabled()&&no.isClickable()&&
                "android:id/button1".equals(yes.getViewIdResourceName())&&"android:id/button2".equals(no.getViewIdResourceName()),"positive/negative original dialog button identity");
            Rect a=new Rect(),b=new Rect();yes.getBoundsInScreen(a);no.getBoundsInScreen(b);
            require(!a.isEmpty()&&!b.isEmpty()&&!Rect.intersects(a,b),"distinct exact decisions");
            Log.i(TAG,"CP_LEGACY_ITEM_DELETE_DECISION_PASS label="+label+" positive=button1 negative=button2");
            if(negative)require(no.performAction(AccessibilityNodeInfo.ACTION_CLICK),"original negative dismissal");
        }finally{
            for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,message,yes,no,root})if(n!=null)n.recycle();
        }
        if(!negative)shell("input keyevent 4");
        noSheet();find(LEGACY_TARGET,15000).recycle();requireFocused(LEGACY);
        AccessibilityNodeInfo after=getUiAutomation().getRootInActiveWindow();
        require(after!=null,"root after decision");
        try{
            AccessibilityNodeInfo leftover=uniqueSurfaceNode(after,"هل تريد الحذف؟");
            if(leftover!=null){leftover.recycle();throw new AssertionError("delete confirmation not dismissed");}
        }finally{after.recycle();}
        require(captureParity(label+"-canceled").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"exact four retained root titles");
        Log.i(TAG,"CP_LEGACY_ITEM_DELETE_CANCEL_PASS label="+label+" via="+(negative?"negative":"back")+" noPositive=true");
    }
    private void deleteState(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime,String stage)throws Exception{
        postcommitTransferWitness(f,stage,true);
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"item-ui-delete-"+stage);
    }
    private void legacyDeleteBaseline(Context ctx)throws Exception{
        android.app.Instrumentation.ActivityMonitor monitor=addMonitor(LEGACY,null,false);
        openParity(ctx,LEGACY);
        Activity activity=waitForMonitorWithTimeout(monitor,10000);
        require(activity!=null&&LEGACY.equals(activity.getClass().getName()),"exact original DownloadsActivity");
        // Initialize the original screen and DAO before observing a natural
        // recovery idle window. No scheduler mutation and no real user data.
        setStage("legacy-delete-empty-owner-window");
/* FIXTURE_SETUP */
        setStage("legacy-delete-root");
        find(LEGACY_TARGET,15000).recycle();
        require(captureParity("delete-root").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"four actual original rows");
        deleteState(f,expected,original,data,file,sha,mtime,"root");
        setStage("legacy-delete-negative");
        deleteDialogOpen(activity,f,"delete-negative");
        deleteDecision("delete-negative",true);
        deleteState(f,expected,original,data,file,sha,mtime,"negative");
        setStage("legacy-delete-back");
        deleteDialogOpen(activity,f,"delete-back");
        deleteDecision("delete-back",false);
        deleteState(f,expected,original,data,file,sha,mtime,"back");
        shell("input keyevent 4");find("التنزيلات",15000).recycle();requireFocused(HOME);
        deleteState(f,expected,original,data,file,sha,mtime,"closed");
        // Exact fixture teardown only, after both dialogs canceled and root
        // closed. No original positive callback or engine deletion invoked.
/* FIXTURE_CLEANUP */
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            guardSelfTest();
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner Application");
            setStage("legacy-delete-home");openSurfaceHome(ctx);
            legacyDeleteBaseline(ctx);
            result.putString("stream","CP_LEGACY_ITEM_DELETE_BASELINE_PASS exactTarget=verified negative=verified back=verified noPositive=verified stable=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();captureParity("delete-failure");}catch(Throwable ignored){}
            Log.e(TAG,"CP_LEGACY_ITEM_DELETE_BASELINE_FAIL",t);
            result.putString("stream","CP_LEGACY_ITEM_DELETE_BASELINE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
