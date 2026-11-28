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
            openParity(ctx,HOME);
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
                // Both labels are present in the pinned Arabic resources; fail closed if not drawn.
                find("تصاعدي",10000).recycle();
                find("تنازلي",10000).recycle();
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
