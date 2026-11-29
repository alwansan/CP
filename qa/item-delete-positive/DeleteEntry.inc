    // QA-only: exact original completed-button path, then deletion dialog.
    // Only the exact disposable target may be confirmed once.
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
    // Read-only full-column witness. No SQL or DAO write is a deletion substitute.
    private Map<String,String> positiveRows(UiFixture f,File target)throws Exception{
        Map<String,String> rows=new TreeMap<>();
        for(int kind=0;kind<3;kind++){
            boolean app=kind!=1;
            String sql=kind==0?"SELECT * FROM CinemanaDownloadItem ORDER BY id LIMIT 5":
                kind==1?"SELECT * FROM Downloads ORDER BY task_id,external_id LIMIT 5":"SELECT * FROM SubtitleDb LIMIT 1";
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,app?f.ar:f.tr,q,false,null);
                if(kind==2){require(c.getCount()==0,"no subtitle rows allowed");continue;}
                require(c.getCount()<=4,"foreign owner rows");
                while(c.moveToNext()){
                    String id=c.getString(c.getColumnIndexOrThrow(app?"id":"external_id"));
                    int task=c.getInt(c.getColumnIndexOrThrow(app?"downloadTaskId":"task_id"));
                    int n=0;for(int k=1;k<=5;k++)if(f.id(k).equals(id))n=k;
                    require(app?(n>=1&&n<=4&&task==f.task(n)):(n==1||n==2||n==3||n==5)&&task==f.task(n==5?3:n),"exact synthetic row identity");
                    String path=c.getString(c.getColumnIndexOrThrow("path"));
                    require((n==2?target.getAbsolutePath():"").equals(path),"only target may bind a file");
                    java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
                    for(int i=0;i<c.getColumnCount();i++){
                        byte[] col=c.getColumnName(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(col.length).array());md.update(col);
                        int type=c.getType(i);md.update((byte)type);
                        if(type==android.database.Cursor.FIELD_TYPE_NULL)continue;
                        byte[] b=type==android.database.Cursor.FIELD_TYPE_BLOB?c.getBlob(i):c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());md.update(b);
                    }
                    require(rows.put((app?"a":"t")+n,mutationCoreHex(md.digest()))==null,"duplicate exact identity");
                }
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        return rows;
    }
    private String positiveDigest(Map<String,String> rows)throws Exception{
        return mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(rows.toString().getBytes("UTF-8")));
    }
    private void positiveEmptyDir(File path)throws Exception{
        require(path.equals(path.getCanonicalFile()),"canonical empty directory");
        if(path.exists()){String[] names=path.list();require(path.isDirectory()&&names!=null&&names.length==0,"refuse existing sidecars "+path.getName());}
    }
    private void positiveSidecars()throws Exception{
        File root=new File(android.os.Environment.getExternalStorageDirectory().getCanonicalFile(),"Cinemana/work/data");
        positiveEmptyDir(new File(root,"cnm_recovery"));
        positiveEmptyDir(new File(root,"mkv-proofs"));
    }
    private String positiveFileHash(File file)throws Exception{
        return mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file.toPath())));
    }
    private void positiveSentinel(File other,String hash,long stamp)throws Exception{
        require(other.equals(other.getCanonicalFile())&&other.isFile()&&other.length()==4096&&other.lastModified()==stamp&&hash.equals(positiveFileHash(other)),"non-target file changed");
    }
    private String positiveReceipt(Context ctx,UiFixture f,File marker)throws Exception{
        Map<String,?> intent=ctx.getSharedPreferences("ca1_delete_intent",0).getAll();
        require(intent.isEmpty()||(intent.size()==1&&Boolean.TRUE.equals(intent.get(f.id(2)))),"foreign recovery intent");
        require(ctx.getSharedPreferences("ca1_delete_journal",0).getAll().isEmpty(),"unexpected batch delete journal");
        if(!marker.exists()||intent.isEmpty())return null;
        require(marker.equals(marker.getCanonicalFile())&&marker.isFile(),"exact epoch file");
        String epoch;
        try(java.io.DataInputStream in=new java.io.DataInputStream(new java.io.FileInputStream(marker))){
            epoch=in.readUTF();require(in.read()==-1,"epoch trailing bytes");
        }
        require(java.util.UUID.fromString(epoch).toString().equals(epoch),"fresh UUID epoch");
        File xml=new File(ctx.getApplicationInfo().dataDir,"shared_prefs/ca1_delete_intent.xml");
        if(!xml.isFile()||new File(xml.getPath()+".bak").exists())return null;
        // Require the on-disk receipt in addition to the in-process preferences.
        try(java.io.FileInputStream in=new java.io.FileInputStream(xml)){
            org.xmlpull.v1.XmlPullParser p=android.util.Xml.newPullParser();p.setInput(in,"UTF-8");int n=0;
            for(int ev=p.getEventType();ev!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT;ev=p.next()){
                if(ev==org.xmlpull.v1.XmlPullParser.START_TAG&&p.getDepth()==2){
                    require("boolean".equals(p.getName())&&f.id(2).equals(p.getAttributeValue(null,"name"))&&"true".equals(p.getAttributeValue(null,"value")),"exact persisted intent");
                    n++;
                }
            }
            if(n!=1)return null;
        }catch(java.io.IOException|org.xmlpull.v1.XmlPullParserException pending){return null;}
        return epoch;
    }
    private void deleteState(UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime,String stage)throws Exception{
        postcommitTransferWitness(f,stage,true);
        mutationCoreState(f,groups,bindings,data,file,sha,mtime,"item-ui-delete-"+stage);
    }
    private void positiveDecision(Context ctx,UiFixture f,Map<Integer,List<String>> groups,List<Integer> bindings,String data,File file,String sha,long mtime,Map<String,String> before,File other,String otherHash,long otherStamp,File temp,File marker)throws Exception{
        find("الحذف",10000).recycle();find("هل تريد الحذف؟",10000).recycle();
        find("نعم",10000).recycle();find("كلا",10000).recycle();
        captureParity("positive-dialog");
        AccessibilityNodeInfo r=getUiAutomation().getRootInActiveWindow(),yes=null,no=null,title=null,message=null;
        require(r!=null,"exact original decision root");
        try{
            require(PKG.equals(str(r.getPackageName())),"original dialog package");
            title=uniqueSurfaceNode(r,"الحذف");message=uniqueSurfaceNode(r,"هل تريد الحذف؟");
            yes=uniqueSurfaceNode(r,"نعم");no=uniqueSurfaceNode(r,"كلا");
            require(title!=null&&message!=null&&yes!=null&&no!=null,"exact decision controls");
            require(yes.isEnabled()&&yes.isClickable()&&yes.isVisibleToUser()&&no.isEnabled()&&no.isClickable()&&
                "android:id/button1".equals(yes.getViewIdResourceName())&&"android:id/button2".equals(no.getViewIdResourceName()),"exact positive/negative button identity");
            Rect a=new Rect(),b=new Rect();yes.getBoundsInScreen(a);no.getBoundsInScreen(b);
            require(!a.isEmpty()&&!b.isEmpty()&&!Rect.intersects(a,b),"distinct decisions");
            // Final read-only guard immediately before the only destructive UI action.
            deleteState(f,groups,bindings,data,file,sha,mtime,"prepared");
            require(before.equals(positiveRows(f,file))&&!temp.exists()&&!marker.exists(),"exact target identity/file and no prior epoch");
            positiveSentinel(other,otherHash,otherStamp);positiveSidecars();positiveEmptyDir(marker.getParentFile());
            require(ctx.getSharedPreferences("ca1_delete_intent",0).getAll().isEmpty()&&ctx.getSharedPreferences("ca1_delete_journal",0).getAll().isEmpty(),"empty original receipts before confirmation");
            Log.i(TAG,"CP_LEGACY_ITEM_DELETE_POSITIVE_CLICK ordinal=2 button=button1 once=true");
            require(yes.performAction(AccessibilityNodeInfo.ACTION_CLICK),"original positive click dispatched");
        }finally{for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,message,yes,no,r})if(n!=null)n.recycle();}
    }
    private String positiveObserve(Context ctx,UiFixture f,Map<Integer,List<String>> groups,Map<String,String> remaining,File file,File temp,File marker,File other,String otherHash,long otherStamp,String stage,long wait)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+wait;
        do{
            Map<String,String> actual=positiveRows(f,file),nonTarget=new TreeMap<>(actual);
            nonTarget.remove("a2");nonTarget.remove("t2");
            require(remaining.equals(nonTarget)&&groups.equals(mutationCoreGroups(f)),"non-target rows/groups changed "+stage);
            positiveSentinel(other,otherHash,otherStamp);positiveSidecars();
            String epoch=positiveReceipt(ctx,f,marker);
            if(actual.equals(remaining)&&!file.exists()&&!temp.exists()&&epoch!=null){
                Log.i(TAG,"CP_LEGACY_ITEM_DELETE_POSITIVE_STATE stage="+stage+" rows="+actual.keySet()+" groups="+groups.keySet()+" nonTarget="+positiveDigest(actual)+" sentinel="+otherHash+" epoch="+epoch+" fileAbsent=true tempAbsent=true persistedIntent=true journalEmpty=true subtitlesEmpty=true");
                return epoch;
            }
            if(wait>0)SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original positive outcome incomplete "+stage+"; no replay or manual cleanup");
    }
    private void legacyDeletePositive(Context ctx)throws Exception{
        android.app.Instrumentation.ActivityMonitor monitor=addMonitor(LEGACY,null,false);
        openParity(ctx,LEGACY);
        Activity activity=waitForMonitorWithTimeout(monitor,10000);
        require(activity!=null&&LEGACY.equals(activity.getClass().getName()),"exact original DownloadsActivity");
        setStage("legacy-positive-empty-owner-window");
/* FIXTURE_SETUP */
        setStage("legacy-positive-root");
        find(LEGACY_TARGET,15000).recycle();
        require(captureParity("positive-root").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"four exact original rows");
        deleteState(f,expected,original,data,file,sha,mtime,"root");
        File temp=new File(file.getPath()+".temp");
        require(temp.equals(temp.getCanonicalFile())&&!temp.exists(),"no pre-existing target temp");
        File marker=new File(new File(dir,"request121"),mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(f.id(2).getBytes("UTF-8")))+".epoch");
        positiveEmptyDir(marker.getParentFile());positiveSidecars();
        require(!marker.exists()&&ctx.getSharedPreferences("ca1_delete_intent",0).getAll().isEmpty()&&ctx.getSharedPreferences("ca1_delete_journal",0).getAll().isEmpty(),"no prior receipts");
        File other=new File(dir,"cp-legacy-positive-unrelated.bin");
        require(other.equals(other.getCanonicalFile())&&dir.equals(other.getParentFile())&&!other.equals(file)&&!other.exists()&&other.createNewFile(),"new non-target sentinel");
        byte[] unrelated=new byte[4096];Arrays.fill(unrelated,(byte)73);
        try(FileOutputStream out=new FileOutputStream(other)){out.write(unrelated);out.getFD().sync();}
        String otherHash=positiveFileHash(other);long otherStamp=other.lastModified();require(otherStamp>0,"sentinel timestamp");
        Map<String,String> before=positiveRows(f,file),remaining=new TreeMap<>(before);
        require(before.keySet().equals(new TreeSet<>(Arrays.asList("a1","a2","a3","a4","t1","t2","t3","t5"))),"exact eight synthetic identities");
        remaining.remove("a2");remaining.remove("t2");
        Log.i(TAG,"CP_LEGACY_ITEM_DELETE_POSITIVE_BEFORE rows="+before.keySet()+" nonTarget="+positiveDigest(remaining)+" sentinel="+otherHash+" noPriorReceipt=true");
        // Read the existing manager/repository callback identity, without
        // invoking it or modifying the owner. Diagnostic only.
        Object manager=unknownField(Class.forName("com.shabakaty.cinemana.ca1.Restart108"),"manager").get(null);
        if(manager!=null&&f.type("ey0").isInstance(manager)){
            Object repo=unknownField(f.type("ey0"),"c").get(manager);
            Object cb=repo==null?null:unknownField(f.type("uz0"),"b").get(repo);
            Log.i(TAG,"CP_LEGACY_POSITIVE_ENGINE_PATH manager="+manager.getClass().getName()+" repository="+(repo==null?"null":repo.getClass().getName())+" removeCallback="+(cb==null?"null":cb.getClass().getName()));
        }else Log.i(TAG,"CP_LEGACY_POSITIVE_ENGINE_PATH manager="+(manager==null?"null":manager.getClass().getName())+" repository=unobserved removeCallback=unobserved");
        setStage("legacy-positive-confirm");
        deleteDialogOpen(activity,f,"positive");
        positiveDecision(ctx,f,expected,original,data,file,sha,mtime,before,other,otherHash,otherStamp,temp,marker);
        setStage("legacy-positive-observe");
        String epoch=positiveObserve(ctx,f,expected,remaining,file,temp,marker,other,otherHash,otherStamp,"settled",20000);
        noSheet();
        require(captureParity("positive-result").equals(new TreeSet<>(Arrays.asList(1,3,4))),"exact remaining original titles");
        shell("input keyevent 4");find("التنزيلات",15000).recycle();requireFocused(HOME);
        // Keep every original non-target/file/receipt guard. Delay ONLY
        // the final equality assertion so a changed epoch can be diagnosed
        // for the full quiet window; it still fails the gate.
        Set<String> epochs=new LinkedHashSet<>();epochs.add(epoch);
        epochs.add(positiveObserve(ctx,f,expected,remaining,file,temp,marker,other,otherHash,otherStamp,"closed",0));
        long start=SystemClock.elapsedRealtime();
        while(SystemClock.elapsedRealtime()-start<12000){
            epochs.add(positiveObserve(ctx,f,expected,remaining,file,temp,marker,other,otherHash,otherStamp,"quiet-sample",0));
            SystemClock.sleep(1000);
        }
        epochs.add(positiveObserve(ctx,f,expected,remaining,file,temp,marker,other,otherHash,otherStamp,"quiet",0));
        Log.i(TAG,"CP_LEGACY_POSITIVE_EPOCH_DIAGNOSTIC unique="+epochs.size()+" values="+epochs+" originalStable="+(epochs.size()==1));
        Log.i(TAG,"CP_LEGACY_ITEM_DELETE_POSITIVE_QUIET observedMs="+(SystemClock.elapsedRealtime()-start)+" noReplay=true");
        require(epochs.size()==1,"epoch changed across original one-click result; strict gate remains failed");
        // Preserve actual result and every non-target until disposable emulator
        // destruction. Never call fixture cleanup/SQL or remove the target by hand.
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            guardSelfTest();
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner Application");
            setStage("legacy-positive-home");openSurfaceHome(ctx);
            legacyDeletePositive(ctx);
            result.putString("stream","CP_LEGACY_ITEM_DELETE_POSITIVE_PASS exactTarget=verified observed=verified noReplay=true stable=verified intent=verified epoch=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{diagnose();captureParity("positive-failure");}catch(Throwable ignored){}
            Log.e(TAG,"CP_LEGACY_ITEM_DELETE_POSITIVE_FAIL",t);
            result.putString("stream","CP_LEGACY_ITEM_DELETE_POSITIVE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);
        }
    }
