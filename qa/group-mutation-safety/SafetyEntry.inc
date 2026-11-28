
    // Test-only observation of actual service state, never alter its fields,
    // inject replies, or call owner mutation methods directly.
    private Object safetyField(Object target,String name)throws Exception{
        java.lang.reflect.Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);
    }
    private Object safetyReads()throws Exception{
        java.lang.reflect.Field f=Class.forName("cp.realowner.RealOwnerService").getDeclaredField("processReads");f.setAccessible(true);
        Object reads=f.get(null);require(reads!=null,"actual process singleton established by Messenger");return reads;
    }
    private Object safetyActive(Object session)throws Exception{synchronized(session){return safetyField(session,"active");}}
    private Object safetyLease(Object reads)throws Exception{synchronized(reads){return safetyField(reads,"current");}}
    private Object safetyRunning(Object session,long generation)throws Exception{
        long end=SystemClock.elapsedRealtime()+5000;
        do{
            synchronized(session){
                Object ticket=safetyField(session,"active");
                if(ticket!=null&&Boolean.TRUE.equals(safetyField(ticket,"started"))&&safetyField(ticket,"confirmation")!=null){
                    require(((Long)safetyField(ticket,"generation"))==generation,"exact running confirm generation");
                    return ticket;
                }
            }
            SystemClock.sleep(25);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual running confirmation not observed");
    }
    private void safetyWaitLeaseNull(Object reads)throws Exception{
        long end=SystemClock.elapsedRealtime()+5000;
        do{if(safetyLease(reads)==null)return;SystemClock.sleep(50);}while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual Messenger lease not detached");
    }
    private void safetyWaitIdle(Object session)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        do{if(safetyActive(session)==null)return;SystemClock.sleep(50);}while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("retired running owner ticket not settled");
    }
    private String safetyLog()throws Exception{return shell("logcat -d -s CPOwnerAuto:I '*:S'");}
    private String safetySession()throws Exception{
        java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=1(?=\\s|$)").matcher(safetyLog());
        String tag=null;while(m.find())tag=m.group(1);require(tag!=null,"actual UI group session");return tag;
    }
    private void safetyCapture(String label)throws Exception{
        require(label.matches("[a-z-]+"),"fixed screenshot name");SystemClock.sleep(250);
        shell("screencap -p /data/local/tmp/cp-safety-"+label+".png");
    }
    private void safetyDisabled(String text)throws Exception{
        AccessibilityNodeInfo n=find(text,10000);boolean disabled=false;
        for(int depth=0;depth<5&&n!=null;depth++){
            if(!n.isEnabled()){disabled=true;n.recycle();n=null;break;}
            if(n.isClickable()){n.recycle();n=null;break;}
            AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
        }
        if(n!=null)n.recycle();require(disabled,"must be disabled: "+text);
    }
    private void safetyAbsent(String text)throws Exception{
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"active tree");
        try{AccessibilityNodeInfo n=walk(root,text,0,new int[]{2048});if(n!=null){n.recycle();throw new AssertionError("unexpected control: "+text);}}
        finally{root.recycle();}
    }
    private AccessibilityNodeInfo safetyRenameField()throws Exception{
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();require(root!=null,"rename dialog root");
        List<AccessibilityNodeInfo> fields=new ArrayList<>();
        try{require(PKG.equals(str(root.getPackageName())),"own package");createEditables(root,fields,0,new int[]{1024});require(fields.size()==1,"one exact editable");return AccessibilityNodeInfo.obtain(fields.get(0));}
        finally{for(AccessibilityNodeInfo n:fields)n.recycle();root.recycle();}
    }
    private void safetyInvalidName(String name,String label)throws Exception{
        clickEnabledText("إدارة 1");find("إدارة المجموعة",15000).recycle();clickEnabledText("إعادة التسمية");
        find("إعادة تسمية المجموعة",15000).recycle();
        AccessibilityNodeInfo field=safetyRenameField();
        try{Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name);
            require(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"exact invalid synthetic input");
        }finally{field.recycle();}
        long end=SystemClock.elapsedRealtime()+5000;boolean matched=false;
        do{field=safetyRenameField();try{matched=name.equals(str(field.getText()));}finally{field.recycle();}if(matched)break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<end);
        require(matched,"invalid value retained, not silently truncated");
        safetyDisabled("متابعة");safetyCapture(label);safetyDisabled("متابعة");clickEnabledText("إلغاء");
        find("صفحة 1 · 3 مجموعة",15000).recycle();
    }
    // Bounded full digest including collectionID for every app row and all
    // transport fields, not just a count. Only synthetic rows are present.
    private String safetyOverflowDigest(UiFixture f)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        Set<String> wanted=new HashSet<>();for(int n=1;n<=4;n++)wanted.add(f.id(n));for(int n=1000;n<1063;n++)wanted.add(f.id(n));
        for(boolean app:new boolean[]{true,false}){
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,app?
                "SELECT * FROM CinemanaDownloadItem ORDER BY id LIMIT 68":"SELECT * FROM Downloads ORDER BY task_id,external_id LIMIT 5",0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,app?f.ar:f.tr,q,false,null);
                require(c.getCount()==(app?67:4),"bounded exact row count");md.update((byte)(app?1:2));int members=0;
                while(c.moveToNext()){
                    if(app){
                        String id=c.getString(c.getColumnIndexOrThrow("id"));require(wanted.remove(id),"exact overflow fixture key");
                        int group=c.getInt(c.getColumnIndexOrThrow("collectionID"));
                        if(group==MUTATION_A)members++;
                        int expected=id.equals(f.id(3))?MUTATION_B:id.equals(f.id(4))?0:MUTATION_A;
                        require(group==expected,"overflow exact membership");
                    }
                    for(int i=0;i<c.getColumnCount();i++){
                        byte[] col=c.getColumnName(i).getBytes("UTF-8");md.update(java.nio.ByteBuffer.allocate(4).putInt(col.length).array());md.update(col);
                        int kind=c.getType(i);md.update((byte)kind);if(kind==android.database.Cursor.FIELD_TYPE_NULL)continue;
                        byte[] bytes=kind==android.database.Cursor.FIELD_TYPE_BLOB?c.getBlob(i):c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());md.update(bytes);
                    }
                }
                if(app)require(wanted.isEmpty()&&members==65,"65 exact members and all 67 items");
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        return mutationCoreHex(md.digest());
    }
    private void safetyOpen(Context ctx)throws Exception{
        ctx.startActivity(new Intent().setClassName(PKG,COMPOSE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("cp_real_owner",true).putExtra("cp_download_presentation",true));
        find("صفحة 1 · 4 عنصر",45000).recycle();requireFocused(COMPOSE);
        clickText("المجموعات");find("صفحة 1 · 3 مجموعة",15000).recycle();requireFocused(COMPOSE);
    }
    private void safetyOneConfirm(String tag,String full)throws Exception{
        String begin="CP_OWNER_GROUP_MUTATION_BEGIN session="+tag+" serial=";
        String result="CP_OWNER_GROUP_MUTATION_RESULT session="+tag+" serial=";
        List<String> begins=new ArrayList<>(),results=new ArrayList<>();
        for(String line:full.split("\\n")){if(line.contains(begin))begins.add(line.substring(line.indexOf(begin)+begin.length()));if(line.contains(result))results.add(line.substring(line.indexOf(result)+result.length()));}
        require(begins.equals(Arrays.asList("2 step=PREPARE","3 step=CONFIRM"))&&results.equals(Collections.singletonList("2 step=PREPARE status=PREPARED")),"one confirm and no retired result/replay");
    }
    private void safetyInterruption(Context ctx,UiFixture f,Map<Integer,List<String>> expected,List<Integer> bindings,String data,File file,String sha,long mtime,String mode)throws Exception{
        String oldTag=safetySession();Object reads=safetyReads(),session=safetyField(reads,"session"),oldLease=safetyLease(reads);
        require(oldLease!=null,"active UI lease");long generation=(Long)safetyField(oldLease,"generation");
        mutationUiPrepare(1,true);find("مراجعة إعادة التسمية",15000).recycle();find(MUTATION_SAME,15000).recycle();
        find("عدد العناصر: 2",15000).recycle();find("الاسم الجديد: "+MUTATION_RENAMED,15000).recycle();safetyCapture("prepared");
        mutationCoreState(f,expected,bindings,data,file,sha,mtime,"safety-prepared");
        // Hold the real original Room outer write transaction on the test
        // worker, WITHOUT writes. The actual owner thread must start its own
        // confirm ticket and block at the database connection. No fake delay,
        // mutation token, injected status, or production fault hook.
        f.transaction(f.ar,()->{
            clickEnabledText("تأكيد إعادة التسمية");Object ticket=safetyRunning(session,generation);
            find("جارٍ تنفيذ القرار",5000).recycle();safetyDisabled("إغلاق");safetyDisabled("تحديث");safetyCapture("running");
            require(ticket==safetyActive(session)&&safetyLease(reads)==oldLease,"same running ticket/lease");
            Log.i(TAG,"CP_MUTATION_SAFETY_RUNNING mode="+mode+" generation="+generation+" serial="+safetyField(ticket,"serial")+" ownerTicket=started");
            if("timeout".equals(mode)){
                find("نتيجة التعديل غير مؤكدة. أغلق القائمة وراجع المجموعات قبل أي محاولة جديدة.",20000).recycle();
                safetyAbsent("إعادة الاتصال");safetyAbsent("تم تعديل المجموعة");safetyAbsent("إدارة 1");
                safetyDisabled("المجموعات");safetyDisabled("العناصر");safetyDisabled("تحديث");safetyCapture("unknown");
            }else{
                shell("input keyevent 3");
                long end=SystemClock.elapsedRealtime()+7000;String closed="CP_OWNER_GROUP_CLOSED session="+oldTag;
                do{if(safetyLog().contains(closed))break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<end);
                require(safetyLog().contains(closed),"actual foreground disposal");safetyCapture("background");
            }
            safetyWaitLeaseNull(reads);
            require(ticket==safetyActive(session)&&expected.equals(mutationCoreGroups(f)),"retired ticket retained, no mutation before release");
            Log.i(TAG,"CP_MUTATION_SAFETY_RETIRED mode="+mode+" generation="+generation+" sameTicket=true precommit=true");
            try(MutationWire replacement=new MutationWire(ctx)){
                require(replacement.generation>generation&&ticket==safetyActive(session),"new lease while old ticket still running");
                replacement.reject(7,1,replacement.meta());replacement.noExtraReplies();
                require(ticket==safetyActive(session),"rejection must not release retired ticket");
                Log.i(TAG,"CP_MUTATION_SAFETY_REPLACEMENT_REJECTED mode="+mode+" old="+generation+" new="+replacement.generation+" read=rejected");
            }
            safetyWaitLeaseNull(reads);require(ticket==safetyActive(session),"retired worker retained through replacement detach");
            return null;
        });
        safetyWaitIdle(session);
        expected.put(MUTATION_A,Arrays.asList(MUTATION_RENAMED,MUTATION_IMAGE));
        mutationCoreState(f,expected,bindings,data,file,sha,mtime,"safety-settled");
        long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        if("timeout".equals(mode)){
            find("نتيجة التعديل غير مؤكدة. أغلق القائمة وراجع المجموعات قبل أي محاولة جديدة.",5000).recycle();
            safetyAbsent("إعادة الاتصال");safetyAbsent("تم تعديل المجموعة");safetyCapture("unknown-settled");
            clickEnabledText("إغلاق");
        }
        require(safetyLease(reads)==null&&safetyActive(session)==null,"no automatic read or write on retired lease");
        safetyOneConfirm(oldTag,safetyLog());
        safetyOpen(ctx);find(MUTATION_RENAMED,15000).recycle();safetyCapture("review");
        String newTag=safetySession();require(!newTag.equals(oldTag),"fresh explicit review session");
        require(!safetyLog().contains("CP_OWNER_GROUP_MUTATION_BEGIN session="+newTag+" serial="),"fresh review no automatic write");
        mutationCoreState(f,expected,bindings,data,file,sha,mtime,"safety-review");
        clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();
        clickText("إغلاق");
        Log.i(TAG,"CP_MUTATION_SAFETY_INTERRUPTION_PASS mode="+mode+" oldSession="+oldTag+" newSession="+newTag+" noReplay=true retainedTicket=true exactCommit=true observedMs="+(SystemClock.elapsedRealtime()-at));
    }
    private void safetyLimits(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime)throws Exception{
        String tag=safetySession();
        safetyInvalidName("   ","blank");safetyInvalidName(new String(new char[161]).replace('\0','x'),"long-name");
        require(!safetyLog().contains("CP_OWNER_GROUP_MUTATION_BEGIN session="+tag+" serial="),"invalid local names sent IPC");
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"safety-invalid");
        f.transaction(f.ar,()->{
            for(int i=1000;i<1063;i++){
                Object e=f.item.getConstructor().newInstance();f.item.getField("id").set(e,f.id(i));f.item.getField("title").set(e,"CP bound-only fixture");
                f.item.getField("downloadTaskId").setInt(e,f.task(i));f.item.getField("collectionID").setInt(e,MUTATION_A);
                f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
            }return null;
        });
        String before=safetyOverflowDigest(f);mutationCoreFileBinding(f,file);
        clickEnabledText("تحديث");find("صفحة 1 · 3 مجموعة",15000).recycle();
        mutationUiPrepare(1,false);mutationUiResult("لا تدعم هذه المجموعة التعديل هنا. يمكنك مراجعتها يدويًا في الواجهة القديمة.",3);
        safetyAbsent("تأكيد حذف المجموعة");safetyCapture("overflow");
        require(groups.equals(mutationCoreGroups(f))&&before.equals(safetyOverflowDigest(f)),"65 member rejection changed data");
        mutationCoreFileBinding(f,file);require(file.length()==4096&&file.lastModified()==mtime&&sha.equals(mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file.toPath())))),"file witness on overflow");
        String log=safetyLog();List<String> steps=new ArrayList<>(),results=new ArrayList<>();
        for(String line:log.split("\\n"))if(line.contains("session="+tag+" serial=")){
            if(line.contains("CP_OWNER_GROUP_MUTATION_BEGIN"))steps.add(line.substring(line.indexOf("step=")));
            if(line.contains("CP_OWNER_GROUP_MUTATION_RESULT"))results.add(line.substring(line.indexOf("step=")));
        }
        require(steps.equals(Collections.singletonList("step=PREPARE"))&&results.equals(Collections.singletonList("step=PREPARE status=UNSUPPORTED")),"exact no confirm/invalid write");
        Log.i(TAG,"CP_MUTATION_SAFETY_LIMITS_PASS members=65 items=67 invalidNames=2 prepares=1 confirms=0 fullData="+before+" file="+sha);
        f.transaction(f.ar,()->{for(int i=1000;i<1063;i++)f.delete(f.ar,"DELETE FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? AND collectionID = ?",f.id(i),f.task(i),MUTATION_A);return null;});
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"safety-bound");
        clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();safetyCapture("return");clickText("إغلاق");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            require(Arrays.asList("limits","timeout","detach").contains(safetyMode),"explicit safety mode");
            guardSelfTest();Context ctx=getTargetContext();setStage("mutation-safety-"+safetyMode);openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"no preexisting groups");
            Map<Integer,List<String>> groups=new TreeMap<>();groups.put(MUTATION_A,Arrays.asList(MUTATION_SAME,MUTATION_IMAGE));groups.put(MUTATION_B,Arrays.asList(MUTATION_SAME,"B fixture"));groups.put(MUTATION_EMPTY,Arrays.asList("CP empty mutation",""));
            File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-mutation-safety-witness.bin");
            require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"fresh exact file");
            byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
            long mtime=file.lastModified();require(mtime>0,"file mtime");String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
            require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class).invoke(null,f.mutationPath,"/downloads/",null,2)),"original path");
            f.transaction(f.ar,()->{Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
                for(Map.Entry<Integer,List<String>> g:groups.entrySet()){
                    Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                    require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group insert");
                }return null;});
            f.seed();List<Integer> bindings=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0);String data=mutationCoreOtherData(f,bindings);
            mutationCoreState(f,groups,bindings,data,file,sha,mtime,"safety-seed");safetyOpen(ctx);safetyCapture("groups");
            if("limits".equals(safetyMode))safetyLimits(f,groups,bindings,data,file,sha,mtime);else safetyInterruption(ctx,f,groups,bindings,data,file,sha,mtime,safetyMode);
            Object reads=safetyReads();safetyWaitLeaseNull(reads);safetyWaitIdle(safetyField(reads,"session"));
            f.cleanup();f.transaction(f.ar,()->{require(groups.equals(mutationCoreGroups(f)),"exact cleanup state");for(Map.Entry<Integer,List<String>> g:groups.entrySet())
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",g.getKey(),g.getValue().get(0),g.getValue().get(1));
                require(mutationCoreGroups(f).isEmpty(),"group cleanup");return null;});
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact cleanup");
            Log.i(TAG,"CP_MUTATION_SAFETY_CLEANUP_PASS mode="+safetyMode+" groups=0 items=0 transfers=0 file=removed");
            result.putString("stream","CP_MUTATION_SAFETY_MODE_PASS mode="+safetyMode+" cleanup=verified\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable t){try{safetyCapture("failure");diagnose();}catch(Throwable ignored){}Log.e(TAG,"CP_MUTATION_SAFETY_MODE_FAIL",t);result.putString("stream","CP_MUTATION_SAFETY_MODE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);}
    }
