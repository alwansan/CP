    // Test-only contract for the exact original Room generated callable.
    private static final String NAME="CP contract fixture", SENTINEL="CP contract limit sentinel";
    private List<Long> contractRows(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            List<Long> ids=new ArrayList<>();long prior=0;
            while(c.moveToNext()){
                long id=c.getLong(0);String name=c.getString(1);
                require(ids.size()<3&&id>prior&&"".equals(c.getString(2))&&(NAME.equals(name)||(SENTINEL.equals(name)&&id==Integer.MAX_VALUE)),"foreign collection row");
                ids.add(id);prior=id;
            }
            return ids;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private long originalInsert(UiFixture f,int id,String name)throws Exception{
        require((id==0&&NAME.equals(name))||(id==Integer.MAX_VALUE&&SENTINEL.equals(name)),"fixed test input");
        Class<?> entity=f.type("gz0");Object e=entity.getConstructor().newInstance();
        entity.getField("r").setInt(e,id);entity.getField("s").set(e,name);entity.getField("t").set(e,"");
        Object call=f.type("kw0$f").getConstructor(f.at,entity).newInstance(f.ad,e);
        Object answer=((java.util.concurrent.Callable<?>)call).call();
        require(answer instanceof Long,"generated result type");
        return (Long)answer;
    }
    private void readBack(UiFixture f,long id,String name)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,name,image FROM DownloadsCollectionItem WHERE id = ? LIMIT 2",1);
        android.database.Cursor c=null;
        try{
            f.qt.getMethod("h0",int.class,long.class).invoke(q,1,id);
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==1&&c.moveToFirst()&&c.getLong(0)==id&&name.equals(c.getString(1))&&"".equals(c.getString(2)),"exact generated id read-back");
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private long checkedInsert(UiFixture f)throws Exception{
        require(Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"outer transaction required");
        long id=originalInsert(f,0,NAME);
        require(id>0&&id<=Integer.MAX_VALUE,"generated ID outside original int range");
        readBack(f,id,NAME);return id;
    }
    private void requireEmpty(UiFixture f)throws Exception{
        require(contractRows(f).isEmpty()&&Boolean.FALSE.equals(f.rt.getMethod("h").invoke(f.ar)),"group or transaction leaked");
    }
    private void testContract(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);requireEmpty(f);
        try{
            f.seed();String seed=dataset(f,"contract-seed");
            setStage("create-contract-rollback");
            f.rt.getMethod("i").invoke(f.ar);
            try{
                long id=checkedInsert(f);
                require(contractRows(f).equals(Collections.singletonList(id))&&Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"inner success visible within outer transaction");
            }finally{f.rt.getMethod("j").invoke(f.ar);} // deliberately no successful flag
            requireEmpty(f);require(seed.equals(dataset(f,"contract-after-rollback")),"rollback changed measured data");
            Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_ROLLBACK_PASS innerSuccess=true readBack=true outerRollback=true");
            setStage("create-contract-overflow");
            f.rt.getMethod("i").invoke(f.ar);
            try{
                require(originalInsert(f,Integer.MAX_VALUE,SENTINEL)==Integer.MAX_VALUE,"max-int fixture");
                readBack(f,Integer.MAX_VALUE,SENTINEL);
                long overflow=originalInsert(f,0,NAME);
                require(overflow==(long)Integer.MAX_VALUE+1,"expected generated overflow");
                readBack(f,overflow,NAME);
                require(contractRows(f).equals(Arrays.asList((long)Integer.MAX_VALUE,overflow)),"overflow rows");
                Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_OVERFLOW_OBSERVED intLimit=2147483647 generated=2147483648");
            }finally{f.rt.getMethod("j").invoke(f.ar);} // sentinel and overflow never committed
            requireEmpty(f);require(seed.equals(dataset(f,"contract-after-overflow")),"overflow changed measured data");
            Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_OVERFLOW_ROLLBACK_PASS");
            setStage("create-contract-commit");
            final long[] ids={0,0};
            f.transaction(f.ar,()->{ids[0]=checkedInsert(f);return null;});
            readBack(f,ids[0],NAME);require(contractRows(f).equals(Collections.singletonList(ids[0])),"first committed identity");
            f.transaction(f.ar,()->{ids[1]=checkedInsert(f);return null;});
            require(ids[1]>ids[0]&&contractRows(f).equals(Arrays.asList(ids[0],ids[1])),"distinct committed IDs");
            readBack(f,ids[0],NAME);readBack(f,ids[1],NAME);
            require(seed.equals(dataset(f,"contract-after-commit")),"commit changed measured downloads");
            Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_COMMIT_PASS rows=2 distinctIds=true readBack=verified");
        }finally{
            try{
                f.transaction(f.ar,()->{
                    for(long id:contractRows(f)){
                        require(id>0&&id<Integer.MAX_VALUE,"refuse leaked sentinel/overflow cleanup");
                        readBack(f,id,NAME);
                        f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,NAME,"");
                    }
                    require(contractRows(f).isEmpty(),"group cleanup");return null;
                });
            }finally{f.cleanup();}
            requireEmpty(f);
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"fixture cleanup");
            Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_CLEANUP_PASS");
        }
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            // Original Application's downloadDao is initialized by its real
            // startup flow, not by test instrumentation creation. Reuse the
            // already verified guarded Home launch (offline fixture only).
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            guardSelfTest();setStage("create-contract-original-startup");
            openSurfaceHome(ctx);requireFocused(HOME);
            Log.i(TAG,"CP_GROUP_CREATE_CALLABLE_ORIGINAL_STARTUP_PASS");
            testContract(ctx);
            result.putString("stream","CP_GROUP_CREATE_CALLABLE_PASS nestedRollback=verified overflowRollback=verified generatedIds=verified readBack=verified same_data=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            Log.e(TAG,"CP_GROUP_CREATE_CALLABLE_FAIL",t);
            result.putString("stream","CP_GROUP_CREATE_CALLABLE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
