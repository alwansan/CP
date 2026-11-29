    // Two independent instrumentation invocations on one disposable
    // emulator. The original private editor is launched by its OWN app
    // context, not exported or granted permissions. No Home is created in
    // the seed invocation; persisted profile bytes are never injected.
    private Bundle loadedLifeArgs;
    private String loadedLifeHex(byte[] bytes){
        StringBuilder out=new StringBuilder();
        for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
    private String loadedLifeProfileHash(String uri)throws Exception{
        return loadedLifeHex(loadedLifeDigest(uri));
    }
    private String loadedLifeUriHash(String uri)throws Exception{
        return loadedLifeHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(uri.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    private Application loadedLifeEnvironment()throws Exception{
        android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        getUiAutomation().setServiceInfo(info);
        Context ctx=getTargetContext();
        require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&
            "1".equals(shell("getprop ro.kernel.qemu").trim())&&"x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&
            "1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
        Application app=(Application)ctx.getApplicationContext();
        require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
        require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled loaded lifecycle gate");
        guardSelfTest();
        return app;
    }
    private void loadedLifeSeed(){
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        Application app=null;boolean registered=false;
        try{
            app=loadedLifeEnvironment();Context ctx=getTargetContext();
            avatarGridGuardSelfTest();
            Application tracked=app;
            onMainChecked(()->{
                tracked.registerActivityLifecycleCallbacks(loadedLifeTrace);
                tracked.registerActivityLifecycleCallbacks(editorObserver);
            });
            registered=true;
            android.content.pm.ActivityInfo info=ctx.getPackageManager().getActivityInfo(new ComponentName(PKG,AVATAR_EDITOR),0);
            require(!info.exported&&info.enabled&&PKG.equals(info.packageName)&&
                info.applicationInfo.uid==android.os.Process.myUid(),"original private editor in same target-app UID");
            setStage("avatar-seed-editor");
            // LocalRuntime.open(Context) uses this exact original editor
            // intent; NEW_TASK is required only for the test's app context.
            // All picker and Save actions are the actual visible app UI.
            onMainChecked(()->ctx.startActivity(new Intent().setClassName(PKG,AVATAR_EDITOR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            awaitAvatarEditor(ctx);
            String name=localProfileValue("name");
            require("حسابي".equals(name)&&localProfileValue("avatar").isEmpty(),"refuse existing local profile");
            avatarCapture("editor");
            avatarAppClick(AVATAR_EDITOR,"تغيير الصورة");
            find("اختيار صورة",15000).recycle();
            avatarAppClick(AVATAR_EDITOR,"الملفات");
            setStage("avatar-seed-system-picker");
            pickAvatarDocument();
            setStage("avatar-seed-preview");
            awaitAvatarEditor(ctx);
            awaitEditorPreview();
            avatarCapture("preview");
            setStage("avatar-seed-save");
            avatarAppClick(AVATAR_EDITOR,"حفظ التغييرات");
            awaitAvatarSaved(name);
            awaitAvatarEditor(ctx);
            avatarCapture("saved");
            final String uri=localProfileValue("avatar");
            final String hash=loadedLifeProfileHash(uri), uriHash=loadedLifeUriHash(uri);
            onMainChecked(()->require(loadedLifeTrace.events.isEmpty(),"seed must not create Home or trigger its update sheet"));
            String marker="CP_HOME_AVATAR_SEED_PASS pid="+android.os.Process.myPid()+" profileDigest="+hash+
                " uriDigest="+uriHash+" originalEditor=true systemPicker=true saved=true homeCreated=0";
            Log.i(TAG,marker);result.putString("stream",marker+"\n");code=Activity.RESULT_OK;
        }catch(Throwable failure){
            try{avatarCapture("seed-failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_AVATAR_SEED_FAIL",failure);
            result.putString("stream","CP_HOME_AVATAR_SEED_FAIL "+Log.getStackTraceString(failure));
        }finally{
            if(registered)try{
                Application tracked=app;
                onMainChecked(()->{
                    tracked.unregisterActivityLifecycleCallbacks(editorObserver);
                    tracked.unregisterActivityLifecycleCallbacks(loadedLifeTrace);
                });
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;
                Log.e(TAG,"CP_HOME_AVATAR_SEED_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_AVATAR_SEED_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
            if(code==Activity.RESULT_OK)Log.i(TAG,"CP_HOME_AVATAR_SEED_CLEANUP_COMPLETE beforeFinish=true");
        }
        finish(code,result);
    }
    @Override public void onStart(){
        if(loadedLifeArgs!=null&&"seed".equals(loadedLifeArgs.getString("avatar_phase"))){
            loadedLifeSeed();return;
        }
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        Application app=null;MountedHome mounted=null;boolean registered=false;
        HomeDockObserver observer=new HomeDockObserver();
        try{
            require(loadedLifeArgs!=null&&"lifecycle".equals(loadedLifeArgs.getString("avatar_phase")),"explicit lifecycle mode");
            String expectedHash=loadedLifeArgs.getString("avatar_profile_digest","");
            String expectedUriHash=loadedLifeArgs.getString("avatar_uri_digest","");
            require(expectedHash.matches("[0-9a-f]{64}")&&expectedUriHash.matches("[0-9a-f]{64}"),"exact original seed digest arguments");
            app=loadedLifeEnvironment();Context ctx=getTargetContext();
            Application tracked=app;
            onMainChecked(()->{tracked.registerActivityLifecycleCallbacks(observer);tracked.registerActivityLifecycleCallbacks(loadedLifeTrace);});
            registered=true;
            Log.i(TAG,"CP_HOME_AVATAR_LIFE_START pid="+android.os.Process.myPid()+" seed=originalEditor");
            setStage("loaded-avatar-start");
            openSurfaceHome(ctx,observer);
            awaitHomeDock(observer,0,"loaded-initial-legacy");
            String name=localProfileValue("name"),uri=localProfileValue("avatar");
            require("حسابي".equals(name)&&!uri.isEmpty()&&expectedHash.equals(loadedLifeProfileHash(uri))&&
                expectedUriHash.equals(loadedLifeUriHash(uri)),"original persisted seed from previous invocation");
            require(!new File(Environment.getExternalStorageDirectory(),"Download/"+AVATAR_FILE).exists(),
                "input PNG removed before lifecycle; only original saved file remains");
            Log.i(TAG,"CP_HOME_AVATAR_SEED_REOPENED pid="+android.os.Process.myPid()+" profileDigest="+expectedHash+
                " uriDigest="+expectedUriHash+" originalBytes=true inputRemoved=true");
            avatarCapture("seeded-legacy");
            mounted=mountActualHome(observer);
            final MountedHome h=mounted;
            Rect[] bounds=awaitMountedHome(h,observer,0,0,"life-mounted");
            avatarRequireUnobstructedFirstTap();
            tapMountedHome(bounds,4);
            find("الاعدادات",15000).recycle();
            bounds=awaitMountedHome(h,observer,4,1,"avatar-account");
            // Original account/editor-return gate already passed on this APK.
            // This independent lifecycle starts with saved bytes and does
            // not revisit the editor or repeat the pre-seed mounted draw.
            loadedLifeExercise(h,observer,ctx,bounds,name);
            Log.i(TAG,AVATAR_PASS);
            result.putString("stream",AVATAR_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable failure){
            try{avatarCapture("failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_LOCAL_AVATAR_FAIL",failure);
            result.putString("stream","CP_HOME_LOCAL_AVATAR_FAIL "+Log.getStackTraceString(failure));
        }finally{
            Throwable cleanup=null;
            final MountedHome a=mounted,b=loadedLifeSecond;
            loadedLifeSecond=null;destroyingHome=null;destroyingCompose=null;
            for(MountedHome h:new MountedHome[]{b,a}){
                if(h==null)continue;
                try{onMainChecked(()->h.handle.close());}
                catch(Throwable t){if(cleanup==null)cleanup=t;else cleanup.addSuppressed(t);}
            }
            if(code!=Activity.RESULT_OK&&a!=null)try{avatarCapture("failure-restored");}
            catch(Throwable t){if(cleanup==null)cleanup=t;else cleanup.addSuppressed(t);}
            if(registered)try{
                Application tracked=app;
                onMainChecked(()->{
                    tracked.unregisterActivityLifecycleCallbacks(loadedLifeTrace);
                    tracked.unregisterActivityLifecycleCallbacks(observer);
                });
            }catch(Throwable t){if(cleanup==null)cleanup=t;else cleanup.addSuppressed(t);}
            if(cleanup!=null){
                code=Activity.RESULT_CANCELED;
                result.putString("stream",result.getString("stream")+"\nCP_HOME_AVATAR_CLEANUP_FAIL "+Log.getStackTraceString(cleanup));
                Log.e(TAG,"CP_HOME_AVATAR_CLEANUP_FAIL",cleanup);
            }else Log.i(TAG,"CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true");
        }
        finish(code,result);
    }
