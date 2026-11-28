    // Exact legacy creation baseline on a disposable owner with original Room.
    // These names and IDs are fixture only. No engine commands or media operations.
    private static final String CREATE_NAME="CP create fixture";
    private static final String EMPTY_GROUPS="يمكنك انشاء مجموعة جديدة عن طريق الضغط على كلمة انشاء اعلاه";
    private List<Long> creationRows(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 3",0);
        android.database.Cursor cursor=null;
        try{
            cursor=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            List<Long> ids=new ArrayList<>();
            long last=0;
            while(cursor.moveToNext()){
                long id=cursor.getLong(0);
                require(ids.size()<2&&id>last&&id<=Integer.MAX_VALUE&&CREATE_NAME.equals(cursor.getString(1))&&"".equals(cursor.getString(2)),
                    "unexpected collection row; refuse nonfixture cleanup");
                ids.add(id);last=id;
            }
            return ids;
        }finally{try{if(cursor!=null)cursor.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private List<Long> awaitCreationRows(UiFixture f,int expected)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+12000;
        do{
            List<Long> ids=creationRows(f);
            require(ids.size()<=expected,"too many group rows after single submission");
            if(ids.size()==expected){
                SystemClock.sleep(600);
                require(ids.equals(creationRows(f)),"group identity drift after submission");
                return ids;
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing committed group rows expected="+expected);
    }
    private void editableNodes(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        Rect b=new Rect();n.getBoundsInScreen(b);
        if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isEditable()&&
            "android.widget.EditText".equals(str(n.getClassName()))&&!b.isEmpty())out.add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{editableNodes(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private AccessibilityNodeInfo exactDialogField(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"create dialog root");
        AccessibilityNodeInfo title=null,yes=null,no=null;
        List<AccessibilityNodeInfo> fields=new ArrayList<>();
        try{
            require(PKG.equals(str(root.getPackageName())),"not original app create dialog");
            title=uniqueSurfaceNode(root,"اسم المجموعة");yes=uniqueSurfaceNode(root,"موافق");no=uniqueSurfaceNode(root,"إلغاء");
            require(title!=null&&yes!=null&&no!=null&&
                "com.cinemana.pro:id/alertTitle".equals(str(title.getViewIdResourceName()))&&
                "android:id/button1".equals(str(yes.getViewIdResourceName()))&&
                "android:id/button2".equals(str(no.getViewIdResourceName()))&&yes.isEnabled()&&yes.isClickable()&&no.isEnabled()&&no.isClickable(),"exact original create dialog controls required");
            editableNodes(root,fields,0,new int[]{1024});
            require(fields.size()==1,"unique original create input");
            return AccessibilityNodeInfo.obtain(fields.get(0));
        }finally{
            for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,yes,no})if(n!=null)n.recycle();
            for(AccessibilityNodeInfo n:fields)n.recycle();root.recycle();
        }
    }
    private void fillCreateDialog(String name)throws Exception{
        require(CREATE_NAME.equals(name)||"   ".equals(name),"only fixed fixture input");
        requireFocused(LEGACY);
        clickText("انشاء");
        find("اسم المجموعة",10000).recycle();
        AccessibilityNodeInfo field=exactDialogField();
        try{
            Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name);
            require(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b),"original input rejected fixture name");
        }finally{field.recycle();}
        long deadline=SystemClock.elapsedRealtime()+5000;
        do{
            AccessibilityNodeInfo updated=exactDialogField();
            try{if(name.equals(str(updated.getText())))return;}finally{updated.recycle();}
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("fixture name not retained by EditText");
    }
    private void emptyAfterDialog(UiFixture f,String label)throws Exception{
        find(EMPTY_GROUPS,15000).recycle();requireFocused(LEGACY);
        require(awaitCreationRows(f,0).isEmpty(),"canceled/blank group persisted");
        captureParity(label);
        require(creationRows(f).isEmpty(),"unexpected delayed group commit");
    }
    private void cleanupCreated(UiFixture f)throws Exception{
        f.transaction(f.ar,()->{
            List<Long> ids=creationRows(f);
            // Only generated IDs read from the empty-at-start synthetic collection table.
            // Verify no download references before deleting these test rows.
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
                "SELECT COUNT(*) FROM CinemanaDownloadItem WHERE collectionID != 0",0);
            android.database.Cursor cursor=null;
            try{
                cursor=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
                require(cursor.moveToFirst()&&cursor.getLong(0)==0,"refuse cleanup with group members");
            }finally{try{if(cursor!=null)cursor.close();}finally{f.qt.getMethod("c").invoke(q);}}
            for(long id:ids)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,CREATE_NAME,"");
            require(creationRows(f).isEmpty(),"group cleanup failed");
            return null;
        });
    }
    @Override public void onStart(){
        Bundle result=new Bundle();UiFixture f=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("create-baseline-home");openSurfaceHome(ctx);
            f=new UiFixture(ctx);
            require(creationRows(f).isEmpty(),"refuse preexisting collection rows");
            try{
                f.seed();
                String seed=dataset(f,"create-seed");
                openParity(ctx,LEGACY);find("CP disposable UI 1",15000).recycle();
                require(captureList("create-items-before").size()==4,"four original items");
                clickText("المجموعات");find(EMPTY_GROUPS,15000).recycle();requireFocused(LEGACY);
                captureParity("create-empty");
                setStage("create-baseline-cancel");
                fillCreateDialog(CREATE_NAME);captureParity("create-cancel-dialog");
                clickText("إلغاء");emptyAfterDialog(f,"create-canceled");
                setStage("create-baseline-blank");
                fillCreateDialog("   ");clickText("موافق");emptyAfterDialog(f,"create-blank");
                setStage("create-baseline-first");
                fillCreateDialog(CREATE_NAME);captureParity("create-submit-dialog");
                clickText("موافق");
                List<Long> first=awaitCreationRows(f,1);
                find(CREATE_NAME,15000).recycle();requireFocused(LEGACY);
                captureParity("create-first");
                require(seed.equals(dataset(f,"create-after-one")),"create changed download/transport fields");
                Log.i(TAG,"CP_LEGACY_CREATE_ONE_PASS generatedId=verified name=exact image=empty rows=1");
                setStage("create-baseline-duplicate-name");
                fillCreateDialog(CREATE_NAME);clickText("موافق");
                List<Long> second=awaitCreationRows(f,2);
                require(second.get(0).equals(first.get(0))&&!second.get(0).equals(second.get(1)),"duplicate name did not preserve distinct original identities");
                find(CREATE_NAME,15000).recycle();requireFocused(LEGACY);captureParity("create-duplicate");
                require(seed.equals(dataset(f,"create-after-two")),"duplicate name changed download/transport fields");
                Log.i(TAG,"CP_LEGACY_CREATE_DUPLICATE_NAME_PASS rows=2 distinctIds=true");
                clickText("العناصر");find("CP disposable UI 1",15000).recycle();
                require(captureList("create-items-after").size()==4,"four original items on return");
                require(seed.equals(dataset(f,"create-return")),"navigation changed download/transport fields");
            }finally{
                try{cleanupCreated(f);}
                finally{f.cleanup();}
                require(creationRows(f).isEmpty(),"collection cleanup");
                Log.i(TAG,"CP_LEGACY_CREATE_CLEANUP_PASS groups=0 items=0 transport=0");
            }
            result.putString("stream","CP_LEGACY_GROUP_CREATE_PASS cancel=verified blank=verified single=verified duplicateName=verified generatedIds=verified same_data=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("create-failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_LEGACY_GROUP_CREATE_FAIL",t);
            result.putString("stream","CP_LEGACY_GROUP_CREATE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
