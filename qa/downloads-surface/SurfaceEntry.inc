    // QA-only: the prior actual screenshot and tree show this optional app update sheet.
    // Never select Update or the Don't show again checkbox, never dismiss ANR dialogs.
    private AccessibilityNodeInfo uniqueSurfaceNode(AccessibilityNodeInfo root,String label){
        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByText(label);
        AccessibilityNodeInfo found=null;int count=0;
        try{
            for(AccessibilityNodeInfo n:nodes)if(matches(n,label)){
                count++;
                if(found==null)found=AccessibilityNodeInfo.obtain(n);
            }
            if(count==1)return found;
            if(found!=null)found.recycle();
            return null;
        }finally{for(AccessibilityNodeInfo n:nodes)n.recycle();}
    }
    private boolean dismissOptionalUpdate(AccessibilityNodeInfo root)throws Exception{
        if(!PKG.equals(str(root.getPackageName())))return false;
        AccessibilityNodeInfo title=uniqueSurfaceNode(root,"هناك تحديث");
        AccessibilityNodeInfo later=uniqueSurfaceNode(root,"لاحقًا");
        AccessibilityNodeInfo update=uniqueSurfaceNode(root,"تحديث");
        AccessibilityNodeInfo optout=uniqueSurfaceNode(root,"لا تعرض ثانية");
        try{
            if(title==null||later==null||update==null||optout==null||
               !later.isClickable()||!later.isEnabled())return false;
            requireFocused(HOME);
            Rect b=new Rect();later.getBoundsInScreen(b);
            Log.i(TAG,"CP_LEGACY_SURFACE_UPDATE_SHEET exact_labels=4 later_bounds="+b);
            require(later.performAction(AccessibilityNodeInfo.ACTION_CLICK),"optional update Later click rejected");
            Log.i(TAG,"CP_LEGACY_SURFACE_UPDATE_LATER clicked=true optout_untouched=true");
            return true;
        }finally{
            for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,later,update,optout})
                if(n!=null)n.recycle();
        }
    }
    private void openSurfaceHome(Context ctx)throws Exception{
        ctx.startActivity(new Intent().setClassName(PKG,HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long deadline=SystemClock.elapsedRealtime()+45000;
        boolean deferred=false;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{
                if(recoverLauncher(root))continue;
                if(!deferred&&dismissOptionalUpdate(root)){deferred=true;SystemClock.sleep(500);continue;}
                // The original exact visible text and focus requirements remain mandatory.
                AccessibilityNodeInfo hit=walk(root,"التنزيلات",0,new int[]{1024});
                if(hit!=null){
                    try{observed(hit,"التنزيلات","surface-home-tree");}finally{hit.recycle();}
                    requireFocused(HOME);
                    return;
                }
            }finally{root.recycle();}
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing drawn text التنزيلات after optional update check");
    }
    // UI-only baseline of legacy management affordances. No actual deletion, group
    // creation, task dispatch, file playback, or mutation is authorized by this probe.
    @Override public void onStart(){
        Bundle result=new Bundle(); UiFixture fixture=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName()),"wrong package");
            require("com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"wrong owner Application");
            guardSelfTest();
            setStage("surface-home");
            openSurfaceHome(ctx);
            fixture=new UiFixture(ctx);
            try{
                fixture.seed();
                String seeded=dataset(fixture,"surface-seed");
                setStage("surface-items");
                openParity(ctx,LEGACY);
                find("CP disposable UI 1",15000).recycle();
                require(captureList("surface-items").size()==4,"four synthetic titles required");
                find("حذف متعدد",10000).recycle(); // discover only; never click
                find("فرز التنزيلات",10000).recycle();
                require(seeded.equals(dataset(fixture,"surface-before")),"seed data changed");

                setStage("surface-sort");
                clickText("فرز التنزيلات");
                captureParity("surface-sort");
                // The actual tree from run 46165596030 includes direction arrows.
                // Require every observed sort criterion plus both direction controls.
                for(String label:new String[]{"ترتيب التنزيلات","اسم العمل","الحلقة","التاريخ","الموسم","خاص","↑ تصاعدي","↓ تنازلي"})
                    find(label,10000).recycle();
                shell("input keyevent 4"); // cancel, never commit a sort setting
                find("CP disposable UI 1",15000).recycle();
                requireFocused(LEGACY);
                Log.i(TAG,"CP_LEGACY_SURFACE_SORT_PASS opened=true dismissed=true");

                setStage("surface-groups");
                clickText("المجموعات");
                captureParity("surface-groups");
                find("يمكنك انشاء مجموعة جديدة عن طريق الضغط على كلمة انشاء اعلاه",15000).recycle();
                requireFocused(LEGACY);
                setStage("surface-create-dialog");
                clickText("انشاء");
                captureParity("surface-create-dialog");
                find("اسم المجموعة",10000).recycle();
                // Cancel only: no group name, positive button, or mutation is sent.
                clickText("إلغاء");
                find("يمكنك انشاء مجموعة جديدة عن طريق الضغط على كلمة انشاء اعلاه",15000).recycle();
                requireFocused(LEGACY);
                Log.i(TAG,"CP_LEGACY_SURFACE_GROUP_PASS empty=true createDialog=true canceled=true");

                setStage("surface-return");
                clickText("العناصر");
                find("CP disposable UI 1",15000).recycle();
                require(captureList("surface-return").size()==4,"four original titles on return");
                requireFocused(LEGACY);
                require(seeded.equals(dataset(fixture,"surface-after")),"management navigation modified measured fixture fields");
            }finally{fixture.cleanup();Log.i(TAG,"CP_LEGACY_SURFACE_CLEANUP_PASS");}
            result.putString("stream","CP_LEGACY_MANAGEMENT_SURFACE_PASS sort=opened_dismissed groups=empty_dialog_canceled rows=4 measured_fields=stable cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("surface-failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_LEGACY_MANAGEMENT_SURFACE_FAIL",t);
            result.putString("stream","CP_LEGACY_MANAGEMENT_SURFACE_FAIL "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
