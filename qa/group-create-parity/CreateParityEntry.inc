    private static final String FILE_NAME="cp-group-create-parity-sentinel.bin";
    private final class FileWitness {
        final File file;final long modified;final String expected;
        FileWitness(Context ctx,UiFixture f)throws Exception{
            File dir=ctx.getFilesDir().getCanonicalFile();
            file=new File(dir,FILE_NAME);
            require(file.equals(file.getCanonicalFile())&&file.getParentFile().equals(dir)&&!file.exists()&&file.createNewFile(),"refuse preexisting/symlink file witness");
            byte[] payload=new byte[4096];
            for(int i=0;i<payload.length;i++)payload[i]=(byte)((i*31+17)&255);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(payload);out.getFD().sync();}
            expected=hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(payload));
            modified=file.lastModified();
            require(modified>0&&expected.equals(observe()),"file witness initial bytes");
            // Bind only synthetic row 2 in the two ORIGINAL fixture inserts.
            // No UPDATE or rebind after seeding. he0.u uses substringAfter
            // "/downloads/" on transport pw0.x; this private file path must
            // map unchanged. Exercise the exact pinned APK helper.
            String path=file.getAbsolutePath();
            require(f.createParityWitnessPath==null&&!path.contains("/downloads/"),"unambiguous private witness path");
            require(path.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
                .invoke(null,path,"/downloads/",null,2)),"original path normalization");
            f.createParityWitnessPath=path;
        }
        String pathHash(String path)throws Exception{
            return hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(path.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        void requireExactPath(UiFixture f,Object db,String sql,String stage,String owner)throws Exception{
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,2);
            android.database.Cursor c=null;
            try{
                f.qt.getMethod("I",int.class,String.class).invoke(q,1,f.id(2));
                f.qt.getMethod("h0",int.class,long.class).invoke(q,2,(long)f.task(2));
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,db,q,false,null);
                int count=c.getCount();
                String observed=count==1&&c.moveToFirst()?c.getString(0):null;
                boolean exact=count==1&&file.getAbsolutePath().equals(observed);
                if(!exact)Log.e(TAG,"CP_CREATE_PARITY_BINDING_FAIL stage="+stage+" owner="+owner+" count="+count+
                    " expected="+pathHash(file.getAbsolutePath())+" observed="+(observed==null?"null":pathHash(observed)));
                require(exact,"exact synthetic file binding "+owner+" "+stage);
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        void requireBinding(UiFixture f,String stage)throws Exception{
            requireExactPath(f,f.ar,"SELECT path FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? LIMIT 2",stage,"app");
            requireExactPath(f,f.tr,"SELECT path FROM Downloads WHERE external_id = ? AND task_id = ? LIMIT 2",stage,"transport");
        }
        String observe()throws Exception{
            require(file.equals(file.getCanonicalFile())&&file.isFile()&&file.length()==4096&&file.lastModified()==modified,"file witness changed/missing");
            byte[] bytes=new byte[4096];int used=0;
            try(InputStream in=new FileInputStream(file)){
                while(used<bytes.length){int n=in.read(bytes,used,bytes.length-used);require(n>0,"short witness read");used+=n;}
                require(in.read()==-1,"unexpected file growth");
            }
            String digest=hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            require(expected.equals(digest),"file witness bytes changed");return digest;
        }
        void remove()throws Exception{observe();require(file.delete()&&!file.exists(),"exact witness cleanup");}
    }
    private String hexDigest(byte[] bytes){
        StringBuilder h=new StringBuilder();for(byte b:bytes)h.append(String.format(Locale.ROOT,"%02x",b&255));return h.toString();
    }
    private String stateWitness(UiFixture f,FileWitness file,String stage,int rows,String seed)throws Exception{
        require(creationRows(f).size()==rows,"unexpected exact group count "+stage);
        String digest=dataset(f,createParityMode+"-"+stage);
        file.requireBinding(f,stage);
        String bytes=file.observe();
        Log.i(TAG,"CP_CREATE_PARITY_BINDING_PASS mode="+createParityMode+" stage="+stage+
            " path="+file.pathHash(file.file.getAbsolutePath())+" mtime="+file.modified+" app=verified transport=verified");
        if(seed!=null)require(seed.equals(digest),"measured app/transport data changed "+stage);
        Log.i(TAG,"CP_CREATE_PARITY_STAGE mode="+createParityMode+" stage="+stage+" rows="+rows+" data="+digest+" file="+bytes+" length=4096");
        return digest;
    }
    private void groupTitleBounds(AccessibilityNodeInfo n,Set<Rect> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        if(matches(n,CREATE_NAME)){Rect r=new Rect();n.getBoundsInScreen(r);out.add(r);}
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{groupTitleBounds(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private void drawnGroups(int expected,String component)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+12000;
        do{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            Set<Rect> found=new HashSet<>();
            if(root!=null)try{if(PKG.equals(str(root.getPackageName())))groupTitleBounds(root,found,0,new int[]{2048});}
            finally{root.recycle();}
            if(found.size()==expected){
                List<Rect> distinct=new ArrayList<>(found);
                for(int i=0;i<distinct.size();i++)for(int j=i+1;j<distinct.size();j++)require(!Rect.intersects(distinct.get(i),distinct.get(j)),"overlapping title evidence");
                requireFocused(component);
                Log.i(TAG,"CP_CREATE_PARITY_DRAWN mode="+createParityMode+" count="+expected+" bounds="+found);
                return;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing exact drawn group titles count="+expected);
    }
    private void originalCreate(UiFixture f,FileWitness file,String seed)throws Exception{
        find(EMPTY_GROUPS,15000).recycle();requireFocused(LEGACY);captureParity("empty");
        fillCreateDialog(CREATE_NAME);captureParity("cancel-dialog");clickText("إلغاء");emptyAfterDialog(f,"canceled");stateWitness(f,file,"cancel",0,seed);
        fillCreateDialog("   ");captureParity("invalid-dialog");clickText("موافق");emptyAfterDialog(f,"invalid");stateWitness(f,file,"invalid",0,seed);
        fillCreateDialog(CREATE_NAME);captureParity("submit-dialog");clickText("موافق");
        List<Long> first=awaitCreationRows(f,1);drawnGroups(1,LEGACY);captureParity("first");drawnGroups(1,LEGACY);stateWitness(f,file,"first",1,seed);
        fillCreateDialog(CREATE_NAME);clickText("موافق");
        List<Long> both=awaitCreationRows(f,2);
        require(both.get(0).equals(first.get(0))&&both.get(1)>both.get(0),"distinct deliberate IDs");
        drawnGroups(2,LEGACY);captureParity("duplicate");drawnGroups(2,LEGACY);stateWitness(f,file,"duplicate",2,seed);
        clickText("العناصر");find("CP disposable UI 1",15000).recycle();
        require(captureList("return-items").size()==4,"all original return titles");requireFocused(LEGACY);
        stateWitness(f,file,"return",2,seed);require(both.equals(creationRows(f)),"original IDs changed");
        Log.i(TAG,"CP_CREATE_PARITY_DISTINCT_IDS mode=legacy rows=2 preserved=true");
    }
    private void openComposeDialog(String value)throws Exception{
        requireFocused(COMPOSE);clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();setCreateName(value);
    }
    private void composeCreate(UiFixture f,FileWitness file,String seed)throws Exception{
        find("لا توجد مجموعات",15000).recycle();requireFocused(COMPOSE);captureParity("empty");
        openComposeDialog(CREATE_NAME);captureParity("cancel-dialog");clickEnabledText("إلغاء");find("لا توجد مجموعات",15000).recycle();requireFocused(COMPOSE);captureParity("canceled");stateWitness(f,file,"cancel",0,seed);
        openComposeDialog("   ");requireCreateDisabled();captureParity("invalid-dialog");requireCreateDisabled();clickEnabledText("إلغاء");find("لا توجد مجموعات",15000).recycle();captureParity("invalid");stateWitness(f,file,"invalid",0,seed);
        openComposeDialog(CREATE_NAME);captureParity("submit-dialog");clickEnabledText("إنشاء");
        find("تم إنشاء المجموعة",15000).recycle();find("صفحة 1 · 1 مجموعة",15000).recycle();
        List<Long> first=awaitCreationRows(f,1);drawnGroups(1,COMPOSE);captureParity("first");drawnGroups(1,COMPOSE);stateWitness(f,file,"first",1,seed);
        openComposeDialog(CREATE_NAME);clickEnabledText("إنشاء");
        find("صفحة 1 · 2 مجموعة",15000).recycle();find("تم إنشاء المجموعة",15000).recycle();
        List<Long> both=awaitCreationRows(f,2);require(both.get(0).equals(first.get(0))&&both.get(1)>both.get(0),"distinct deliberate IDs");
        drawnGroups(2,COMPOSE);captureParity("duplicate");drawnGroups(2,COMPOSE);stateWitness(f,file,"duplicate",2,seed);
        String prior=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(prior);
        String session=null;while(m.find())session=m.group(1);require(session!=null,"active create inbox");
        String write="CP_OWNER_GROUP_CREATE_BEGIN session="+session+" serial=",result="CP_OWNER_GROUP_CREATE_RESULT session="+session+" serial=",read="CP_OWNER_GROUP_READ_BEGIN session="+session+" serial=";
        List<String> writes=new ArrayList<>(),results=new ArrayList<>(),reads=new ArrayList<>();
        for(String line:prior.split("\\n")){
            if(line.contains(write))writes.add(line.substring(line.indexOf(write)+write.length()).trim());
            if(line.contains(result))results.add(line.substring(line.indexOf(result)+result.length()).trim());
            if(line.contains(read))reads.add(line.substring(line.indexOf(read)+read.length()).trim());
        }
        require(writes.equals(Arrays.asList("2","4"))&&results.equals(Arrays.asList("2 status=COMMITTED","4 status=COMMITTED"))&&reads.equals(Arrays.asList("1","3","5")),"unexpected exact write/read serials");
        Pattern closed=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
        require(!closed.matcher(prior).find(),"session already closed");
        clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();
        require(captureList("return-items").size()==4,"all Compose return titles");requireFocused(COMPOSE);
        long deadline=SystemClock.elapsedRealtime()+10000;boolean observed=false;
        do{if(closed.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'")).find()){observed=true;break;}SystemClock.sleep(100);}
        while(SystemClock.elapsedRealtime()<deadline);
        require(observed,"matching close");long start=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        String after=shell("logcat -d -s CPOwnerAuto:I '*:S'");java.util.regex.Matcher stop=closed.matcher(after);
        int index=-1;while(stop.find())index=stop.start();
        require(index>=0&&SystemClock.elapsedRealtime()-start>=11500&&!after.substring(index).contains(write)&&!after.substring(index).contains(read),"read/write after close");
        Log.i(TAG,"CP_CREATE_PARITY_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-start)+" writes=2");
        stateWitness(f,file,"return",2,seed);require(both.equals(creationRows(f)),"Compose IDs changed");
        clickText("إغلاق");requireFocused(LEGACY);
        Log.i(TAG,"CP_CREATE_PARITY_DISTINCT_IDS mode=compose rows=2 preserved=true");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            require("legacy".equals(createParityMode)||"compose".equals(createParityMode),"explicit matrix mode");
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original application");
            guardSelfTest();setStage("create-parity-start");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);require(creationRows(f).isEmpty(),"refuse preexisting groups");
            FileWitness file=new FileWitness(ctx,f);f.seed();
            String seed=stateWitness(f,file,"seed",0,null);
            openParity(ctx,LEGACY);find("CP disposable UI 1",15000).recycle();
            if("compose".equals(createParityMode)){
                clickText("معاينة التنزيلات");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(COMPOSE);
            }
            require(captureList("items-before").size()==4,"all four titles");
            requireFocused("legacy".equals(createParityMode)?LEGACY:COMPOSE);
            clickText("المجموعات");
            setStage("create-parity-"+createParityMode);
            if("legacy".equals(createParityMode))originalCreate(f,file,seed);else composeCreate(f,file,seed);
            // No cleanup on ambiguous failure; the fresh disposable emulator
            // is discarded and evidence retained. Success cleans exact IDs.
            cleanupCreated(f);f.cleanup();
            require(creationRows(f).isEmpty()&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"exact group/item/transport cleanup");
            file.remove();
            Log.i(TAG,"CP_CREATE_PARITY_CLEANUP_PASS mode="+createParityMode+" groups=0 items=0 transfers=0 file=removed");
            result.putString("stream","CP_CREATE_PARITY_MODE_PASS mode="+createParityMode+" cancel=verified blank=verified single=verified duplicate=verified same_data=verified file_bytes=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("failure-before-cleanup");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_CREATE_PARITY_MODE_FAIL",t);
            result.putString("stream","CP_CREATE_PARITY_MODE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
