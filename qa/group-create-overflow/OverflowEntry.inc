    private static final String SENTINEL="CP overflow sentinel",NAME="CP create UI fixture";
    private void requireOverflowRows(UiFixture f,boolean present)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 2",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==(present?1:0),"unexpected group count on overflow fixture");
            if(present)require(c.moveToFirst()&&c.getLong(0)==Integer.MAX_VALUE&&SENTINEL.equals(c.getString(1))&&"".equals(c.getString(2)),"only exact sentinel group");
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private long sequence(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT seq FROM sqlite_sequence WHERE name = 'DownloadsCollectionItem' LIMIT 2",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==1&&c.moveToFirst(),"exact original autoincrement sequence");
            return c.getLong(0);
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void seedOverflow(UiFixture f)throws Exception{
        requireOverflowRows(f,false);
        f.transaction(f.ar,()->{
            Class<?> entity=f.type("gz0");
            Object group=entity.getConstructor(int.class,String.class,String.class,java.util.List.class).newInstance(Integer.MAX_VALUE,SENTINEL,"",Collections.emptyList());
            Object call=f.type("kw0$f").getConstructor(f.at,entity).newInstance(f.ad,group);
            require(((Long)((java.util.concurrent.Callable<?>)call).call()).longValue()==Integer.MAX_VALUE,"original generated callable max-int sentinel");
            requireOverflowRows(f,true);
            return null;
        });
        requireOverflowRows(f,true);require(sequence(f)==Integer.MAX_VALUE,"max-int sequence through real original insert");
    }
    private void sourceOverflow(Context ctx,UiFixture f)throws Exception{
        final String model="com.shabakaty.cinemana.htmlbridge.model.";
        Class<?> sourceType=Class.forName(model+"ExistingOwnerGroupCreateSource");
        Object source=sourceType.getConstructor(Object.class).newInstance(ctx.getApplicationContext());
        Class<?> txType=Class.forName(model+"OwnerGroupCreate$Transaction");
        Object tx=sourceType.getMethod("begin").invoke(source);
        try{
            long generated=((Long)txType.getMethod("insert",String.class).invoke(tx,NAME)).longValue();
            require(generated==(long)Integer.MAX_VALUE+1,"actual production source generated overflow");
            require(Boolean.FALSE.equals(txType.getMethod("matches",long.class,String.class).invoke(tx,generated,NAME)),"source must reject overflow readback");
            Log.i(TAG,"CP_CREATE_OVERFLOW_SOURCE_OBSERVED generated="+generated+" intLimit="+Integer.MAX_VALUE);
        }finally{txType.getMethod("end").invoke(tx);} // rollback-only, no markSuccessful
        requireOverflowRows(f,true);require(sequence(f)==Integer.MAX_VALUE,"actual production source rollback");
        require(Boolean.FALSE.equals(f.rt.getMethod("h").invoke(f.ar)),"outer transaction leaked");
        Log.i(TAG,"CP_CREATE_OVERFLOW_SOURCE_ROLLBACK_PASS");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("create-overflow-start");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);requireOverflowRows(f,false);f.seed();
            String seed=dataset(f,"overflow-seed");seedOverflow(f);
            setStage("create-overflow-native-source");sourceOverflow(ctx,f);
            require(seed.equals(dataset(f,"overflow-source-rollback")),"source rollback changed measured download data");
            setStage("create-overflow-compose");
            openParity(ctx,LEGACY);find("CP disposable UI 1",15000).recycle();
            clickText("معاينة التنزيلات");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(COMPOSE);
            require(captureList("items-before").size()==4,"all four fixture titles");
            clickText("المجموعات");find("صفحة 1 · 1 مجموعة",15000).recycle();find(SENTINEL,15000).recycle();requireFocused(COMPOSE);
            captureParity("sentinel");
            clickEnabledText("مجموعة جديدة");find("إنشاء مجموعة",15000).recycle();setCreateName(NAME);
            captureParity("submit-dialog");clickEnabledText("إنشاء");
            find("لم تُحفظ المجموعة",15000).recycle();find("صفحة 1 · 1 مجموعة",15000).recycle();find(SENTINEL,15000).recycle();requireFocused(COMPOSE);
            captureParity("rolled-back");requireOverflowRows(f,true);require(sequence(f)==Integer.MAX_VALUE,"UI overflow sequence rollback");
            require(seed.equals(dataset(f,"overflow-ui-rollback")),"UI overflow changed measured data");
            String prior=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(prior);
            String session=null;while(m.find())session=m.group(1);require(session!=null,"active group inbox");
            String write="CP_OWNER_GROUP_CREATE_BEGIN session="+session+" serial=",out="CP_OWNER_GROUP_CREATE_RESULT session="+session+" serial=",read="CP_OWNER_GROUP_READ_BEGIN session="+session+" serial=";
            List<String> writes=new ArrayList<>(),results=new ArrayList<>(),reads=new ArrayList<>();
            for(String line:prior.split("\\n")){
                if(line.contains(write))writes.add(line.substring(line.indexOf(write)+write.length()).trim());
                if(line.contains(out))results.add(line.substring(line.indexOf(out)+out.length()).trim());
                if(line.contains(read))reads.add(line.substring(line.indexOf(read)+read.length()).trim());
            }
            require(writes.equals(Collections.singletonList("2"))&&results.equals(Collections.singletonList("2 status=ROLLED_BACK"))&&reads.equals(Arrays.asList("1","3")),"one failed write, only FIRST reconciliation");
            Pattern closed=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
            require(!closed.matcher(prior).find(),"premature close");
            // Do not click create again. Observe same active lease before leaving.
            SystemClock.sleep(11500);
            String idle=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            require(idle.contains(out+"2 status=ROLLED_BACK")&&countMarker(idle,write)==1&&countMarker(idle,read)==2,"unexpected automatic create/read retry");
            requireOverflowRows(f,true);require(sequence(f)==Integer.MAX_VALUE,"no retry changed sequence");
            clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();require(captureList("return-items").size()==4,"return titles");requireFocused(COMPOSE);
            long deadline=SystemClock.elapsedRealtime()+10000;boolean observed=false;
            do{if(closed.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'")).find()){observed=true;break;}SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);
            require(observed,"matching group inbox close");long start=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
            String after=shell("logcat -d -s CPOwnerAuto:I '*:S'");java.util.regex.Matcher stop=closed.matcher(after);
            int index=-1;while(stop.find())index=stop.start();
            require(index>=0&&SystemClock.elapsedRealtime()-start>=11500&&!after.substring(index).contains(write)&&!after.substring(index).contains(read),"read/write after exact close");
            Log.i(TAG,"CP_CREATE_OVERFLOW_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-start)+" writes=1 noRetry=true");
            require(seed.equals(dataset(f,"overflow-return")),"return changed measured data");requireOverflowRows(f,true);
            clickText("إغلاق");requireFocused(LEGACY);
            // Delete only the known sentinel and synthetic downloads after the
            // actual operation has settled. The disposable sequence stays high;
            // never manually rewind sqlite_sequence or alter original schema.
            f.transaction(f.ar,()->{
                requireOverflowRows(f,true);
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",Integer.MAX_VALUE,SENTINEL,"");
                requireOverflowRows(f,false);return null;
            });
            f.cleanup();requireOverflowRows(f,false);
            require(sequence(f)==Integer.MAX_VALUE&&f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"exact cleanup without sequence rewrite");
            Log.i(TAG,"CP_CREATE_OVERFLOW_CLEANUP_PASS groups=0 items=0 transfers=0 sequenceUntouched=true");
            result.putString("stream","CP_CREATE_OVERFLOW_PASS sourceOverflow=verified sourceRollback=verified uiRollback=verified noRetry=verified exactClose=verified same_data=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("failure-before-cleanup");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_CREATE_OVERFLOW_FAIL",t);
            result.putString("stream","CP_CREATE_OVERFLOW_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private int countMarker(String s,String marker){int n=0,at=0;while((at=s.indexOf(marker,at))>=0){n++;at+=marker.length();}return n;}
