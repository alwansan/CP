    // Dedicated comparison only. Reuse the original exact-key Room fixture;
    // do not execute the historical startup/pressure/remux test again.
    private static final String HOME="com.shabakaty.cinemana.ui.home_activity.HomeActivity";
    private static final String LEGACY="com.shabakaty.cinemana.ui.downloads.DownloadsActivity";
    private static final String COMPOSE="com.alwansan.cinemana.composelab.NativeUiProbeActivity";

    private void openParity(Context ctx,String activity)throws Exception{
        ctx.startActivity(new Intent().setClassName(PKG,activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        // The pinned find() calls recoverLauncher() before matching accessibility.
        // Only the exact system launcher ANR dialog can be dismissed by that guard.
        if(HOME.equals(activity))find("التنزيلات",45000).recycle();
        else if(LEGACY.equals(activity))find("معاينة التنزيلات",45000).recycle();
        requireFocused(activity);
    }

    // Snapshot only bounded, original, synthetic identities/progress via the same Room owners.
    // No private files, URLs, or real accounts are read. The fixture constructor refuses nonempty data.
    private void digestQuery(UiFixture f,Object db,String sql,java.security.MessageDigest md,String label,boolean appRows)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),
                boolean.class,CancellationSignal.class).invoke(null,db,q,false,null);
            require(c.getCount()==4,"fixture dataset drift: expected four rows");
            while(c.moveToNext()){
                String id=c.getString(appRows?0:1);
                int ordinal=-1;
                for(int n=1;n<=5;n++)if(f.id(n).equals(id))ordinal=n;
                require(ordinal>0&&(!appRows||ordinal<=4),"nonfixture identity in diagnostic query");
                // Report only synthetic ordinal and field hashes/classifications; never raw paths or arbitrary titles.
                StringBuilder fields=new StringBuilder();
                for(int i=0;i<c.getColumnCount();i++){
                    String v=c.isNull(i)?"<null>":c.getString(i);
                    byte[] data=v.getBytes("UTF-8");
                    byte[] fingerprint=java.security.MessageDigest.getInstance("SHA-256").digest(data);
                    StringBuilder shortHex=new StringBuilder();
                    for(int k=0;k<8;k++)shortHex.append(String.format(Locale.ROOT,"%02x",fingerprint[k]&255));
                    fields.append(" ").append(c.getColumnName(i)).append("=").append(shortHex);
                    if(appRows&&i==5)fields.append(":").append(v.equals("CP disposable UI "+ordinal)?"original":(v.trim().isEmpty()||v.equals("<null>")?"blank":"other"));
                    if(!appRows&&(i==2||i==3)&&v.matches("[0-9]{1,12}"))fields.append(":").append(v);
                    md.update(java.nio.ByteBuffer.allocate(4).putInt(data.length).array());
                    md.update(data);
                }
                Log.i(TAG,"CP_PARITY_FIELD "+label+" table="+(appRows?"app":"transport")+" row="+ordinal+fields);
            }
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private String dataset(UiFixture f,String label)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        digestQuery(f,f.ar,"SELECT id,downloadTaskId,collectionID,qualityName,path,title FROM CinemanaDownloadItem ORDER BY id,downloadTaskId",md,label,true);
        digestQuery(f,f.tr,"SELECT task_id,external_id,progress_bytes,size_bytes,status FROM Downloads ORDER BY task_id,external_id",md,label,false);
        StringBuilder hex=new StringBuilder();
        for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
        Log.i(TAG,"CP_PARITY_DATA "+label+" sha256="+hex);
        return hex.toString();
    }
    private void collectParity(AccessibilityNodeInfo n,String label,Set<Integer> titles,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()){
            String t=str(n.getText()),d=str(n.getContentDescription());
            for(int i=1;i<=4;i++)if(("CP disposable UI "+i).equals(t)||("CP disposable UI "+i).equals(d))titles.add(i);
            if(!t.isEmpty()||!d.isEmpty()){
                Rect b=new Rect();n.getBoundsInScreen(b);
                Log.i(TAG,"CP_PARITY_NODE "+label+" bounds="+b+" id="+str(n.getViewIdResourceName())+
                    " text="+t.replace('\n',' ')+" desc="+d.replace('\n',' '));
            }
        }
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{collectParity(child,label,titles,depth+1,budget);}finally{child.recycle();}
        }
    }
    private Set<Integer> captureParity(String label)throws Exception{
        require(label.matches("[a-z0-9-]+"),"fixed evidence name");
        SystemClock.sleep(1200);
        String focus=shell("dumpsys window displays");
        for(String line:focus.split("\n"))if(line.contains("mCurrentFocus=")||line.contains("mFocusedApp="))
            Log.i(TAG,"CP_PARITY_FOCUS "+label+" "+line.trim());
        Set<Integer> titles=new TreeSet<>();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root!=null)try{collectParity(root,label,titles,0,new int[]{1024});}finally{root.recycle();}
        shell("screencap -p /data/local/tmp/cp-parity-"+label+".png");
        Log.i(TAG,"CP_PARITY_CAPTURE "+label+" visible_fixture_titles="+titles);
        return titles;
    }
    private Set<Integer> captureList(String label)throws Exception{
        Set<Integer> ids=captureParity(label);
        // At most two actual swipes if the viewport cannot expose all four items.
        // Keep the first screenshot and log all additional viewports.
        if(ids.size()<4){
            android.util.DisplayMetrics dm=getTargetContext().getResources().getDisplayMetrics();
            int x=dm.widthPixels/2, h=dm.heightPixels;
            for(int i=1;i<=2&&ids.size()<4;i++){
                shell("input swipe "+x+" "+(h*3/4)+" "+x+" "+(h/3)+" 450");
                SystemClock.sleep(800);
                ids.addAll(captureParity(label+"-scroll"+i));
            }
            // Restore top before navigation or progress observations.
            for(int i=0;i<2;i++)shell("input swipe "+x+" "+(h/3)+" "+x+" "+(h*3/4)+" 450");
            SystemClock.sleep(800);
        }
        Log.i(TAG,"CP_PARITY_TITLES "+label+" "+ids);
        return ids;
    }
    private boolean awaitTitle(String text,long timeout){
        try{find(text,timeout).recycle();return true;}
        catch(AssertionError e){Log.w(TAG,"CP_PARITY_NOT_VISIBLE "+text);return false;}
    }
    private boolean checkProgress(String value)throws Exception{
        boolean exactTitle=true;
        AccessibilityNodeInfo title;
        try{title=find("CP disposable UI 1",3500);}
        catch(AssertionError e){
            exactTitle=false;
            Log.e(TAG,"CP_PARITY_TITLE_GATE_FAIL expected=fixture1 progress="+value+"; fallback observation is diagnostic only");
            title=find("عنصر 1",5000);
        }
        AccessibilityNodeInfo progress=null;
        try{
            progress=find(value,15000);
            Rect a=new Rect(),b=new Rect();title.getBoundsInScreen(a);progress.getBoundsInScreen(b);
            require(!a.isEmpty()&&!b.isEmpty()&&b.top>=a.top,"progress not below fixture title");
            // The next fixture title must be below the progress if it is visible.
            // In the four-row fixture only row 1 has an observed partial transfer.
            AccessibilityNodeInfo next=null;
            try{next=find("CP disposable UI 2",1500);}
            catch(AssertionError offscreen){Log.i(TAG,"CP_PARITY_ROW2_OFFSCREEN "+value);}
            if(next!=null)try{
                Rect c=new Rect();next.getBoundsInScreen(c);
                require(b.bottom<=c.top,"progress appears under another row");
            }finally{next.recycle();}
            Log.i(TAG,"CP_PARITY_PROGRESS "+value+" exactTitle="+exactTitle+" title_bounds="+a+" progress_bounds="+b);
        }finally{title.recycle();if(progress!=null)progress.recycle();}
        return exactTitle;
    }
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
            setStage("parity-home");
            openParity(ctx,HOME);
            fixture=new UiFixture(ctx);
            try{
                fixture.seed();
                String seed=dataset(fixture,"seed25");
                setStage("parity-legacy25");
                openParity(ctx,LEGACY);
                awaitTitle("CP disposable UI 1",12000);
                Set<Integer> old25=captureList("legacy25");
                requireFocused(LEGACY);
                String oldData25=dataset(fixture,"legacy25");

                setStage("parity-compose25");
                clickText("معاينة التنزيلات");
                requireFocused(COMPOSE);
                find("صفحة 1 · 4 عنصر",15000).recycle();
                dataset(fixture,"compose25-entry");
                boolean exact25=checkProgress("25%");
                find("تعارض بيانات النقل",15000).recycle();
                find("حالة النقل غير متاحة",15000).recycle();
                find("اكتمل النقل · لم تثبت جاهزية الملف",15000).recycle();
                Set<Integer> new25=captureList("compose25");
                String newData25=dataset(fixture,"compose25");

                // Advance the SAME committed fixture, not a second dataset or a rebuilt APK.
                setStage("parity-compose75");
                fixture.advance();
                String advanced=dataset(fixture,"advanced75");
                boolean exact75=checkProgress("75%");
                dataset(fixture,"compose75-entry");
                Set<Integer> new75=captureList("compose75");
                String newData75=dataset(fixture,"compose75");
                requireFocused(COMPOSE);
                String autoBefore=shell("logcat -d -s CPOwnerAuto:I '*:S'");
                Pattern begins=Pattern.compile("CP_OWNER_AUTO_BEGIN session=([a-f0-9]+) serial=");
                java.util.regex.Matcher m=begins.matcher(autoBefore);String session=null;
                while(m.find())session=m.group(1);
                require(session!=null,"no active automatic refresh evidence");

                setStage("parity-return-legacy75");
                clickText("إغلاق");
                requireFocused(LEGACY);
                awaitTitle("CP disposable UI 1",12000);
                Set<Integer> old75=captureList("legacy75");
                String oldData75=dataset(fixture,"legacy75");
                SystemClock.sleep(11500);
                String after=shell("logcat -d -s CPOwnerAuto:I '*:S'");
                int closed=after.lastIndexOf("CP_OWNER_AUTO_CLOSED session="+session);
                require(closed>=0&&!after.substring(closed).contains("CP_OWNER_AUTO_BEGIN session="+session+" serial="),
                    "new Compose polling after closing a populated screen");
                Log.i(TAG,"CP_PARITY_CLOSE_PASS session="+session+" noPollAfterClose=11500ms populated=true");

                Log.i(TAG,"CP_PARITY_GATE_SUMMARY exact25="+exact25+" exact75="+exact75+" seed25Stable="+(seed.equals(oldData25)&&seed.equals(newData25))+" advanced75Stable="+(advanced.equals(newData75)&&advanced.equals(oldData75))+" old25="+old25+" new25="+new25+" old75="+old75+" new75="+new75);
                require(exact25&&exact75,"title identity gate failed; diagnostic progress is not a pass");
                require(seed.equals(oldData25)&&seed.equals(newData25),"25% shared data drift");
                require(!seed.equals(advanced)&&advanced.equals(newData75)&&advanced.equals(oldData75),"75% shared data drift");
                require(new25.size()==4&&new75.size()==4,"Compose titles not fully observed");
                // Fail closed rather than claim a visual comparison if the legacy adapter
                // filters the synthetic rows or its UI cannot expose all four identities.
                require(old25.size()==4&&old75.size()==4,"legacy fixture visibility incomplete; inspect screenshots/trees");
                Log.i(TAG,"CP_PARITY_SHARED_DATA_PASS rows=4 legacy25="+old25+" compose25="+new25+" compose75="+new75+" legacy75="+old75);
            }finally{fixture.cleanup();Log.i(TAG,"CP_PARITY_CLEANUP_PASS");}
            result.putString("stream","CP_DOWNLOADS_POPULATED_COMPARISON_PASS rows=4 same_data=verified progress=25,75 close=verified cleanup=verified; legacy status/action semantics require review\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_DOWNLOADS_POPULATED_COMPARISON_FAIL",t);
            result.putString("stream","CP_DOWNLOADS_POPULATED_COMPARISON_FAIL "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
