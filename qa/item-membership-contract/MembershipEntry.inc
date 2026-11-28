
    // QA-only: exact synthetic row and destination predicates within the
    // original outer Room transaction. No engine calls or production command.
    private int itemMembershipCas(UiFixture f,int ordinal,int task,int from,int to)throws Exception{
        require(ordinal>=1&&ordinal<=4&&Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"original outer transaction");
        require(from>=0&&to>=0&&from!=to,"fixed distinct membership transition");
        Object helper=f.rt.getField("d").get(f.ar);
        Object writable=f.type("zh4").getMethod("getWritableDatabase").invoke(helper);
        Object stmt=f.type("yh4").getMethod("Q",String.class).invoke(writable,
            "UPDATE CinemanaDownloadItem SET collectionID = ? WHERE id = ? AND downloadTaskId = ? AND collectionID = ? "+
            "AND (? = 0 OR EXISTS (SELECT 1 FROM DownloadsCollectionItem WHERE id = ?)) "+
            "AND (? = 0 OR EXISTS (SELECT 1 FROM DownloadsCollectionItem WHERE id = ?))");
        try{
            Class<?> program=f.type("ai4");
            java.lang.reflect.Method bindLong=program.getMethod("h0",int.class,long.class);
            bindLong.invoke(stmt,1,(long)to);program.getMethod("I",int.class,String.class).invoke(stmt,2,f.id(ordinal));
            bindLong.invoke(stmt,3,(long)task);bindLong.invoke(stmt,4,(long)from);
            bindLong.invoke(stmt,5,(long)from);bindLong.invoke(stmt,6,(long)from);
            bindLong.invoke(stmt,7,(long)to);bindLong.invoke(stmt,8,(long)to);
            return (Integer)f.type("ci4").getMethod("P").invoke(stmt);
        }finally{((java.io.Closeable)stmt).close();}
    }
    private Object itemMembershipOriginalRow(UiFixture f,int ordinal,int from)throws Exception{
        // Original DAO reads full rows; deliberately limited here by the
        // fresh four-row guard, never a proposed production list read.
        require(f.count(f.ar,"CinemanaDownloadItem")==4,"four disposable rows only");
        List<?> rows=(List<?>)f.at.getMethod("j").invoke(f.ad);require(rows.size()==4,"original DAO returned exactly four");
        Object match=null;
        for(Object row:rows)if(f.id(ordinal).equals(f.item.getField("id").get(row))){
            require(match==null&&f.item.getField("downloadTaskId").getInt(row)==f.task(ordinal)&&
                f.item.getField("collectionID").getInt(row)==from,"exact original entity binding");match=row;
        }
        require(match!=null,"original DAO row present");return match;
    }
    private void itemMembershipOriginalUpdate(UiFixture f,int ordinal,int from,int to)throws Exception{
        Object row=itemMembershipOriginalRow(f,ordinal,from);
        f.item.getField("collectionID").setInt(row,to);
        Object callable=f.type("kw0$h").getConstructor(f.at,f.item).newInstance(f.ad,row);
        ((java.util.concurrent.Callable<?>)callable).call();
    }
    private void itemMembershipRollback(UiFixture f,java.util.concurrent.Callable<Void> work)throws Exception{
        require(!Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"no ambient transaction");
        f.rt.getMethod("i").invoke(f.ar);
        try{work.call();}finally{f.rt.getMethod("j").invoke(f.ar);}
        require(!Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar)),"outer rollback released");
    }
    private void itemMembershipContract(Context ctx)throws Exception{
        UiFixture f=new UiFixture(ctx);require(mutationCoreGroups(f).isEmpty(),"no preexisting groups");
        Map<Integer,List<String>> groups=new TreeMap<>();
        groups.put(MUTATION_A,Arrays.asList(MUTATION_SAME,MUTATION_IMAGE));
        groups.put(MUTATION_B,Arrays.asList(MUTATION_SAME,"B fixture"));
        groups.put(MUTATION_EMPTY,Arrays.asList("CP empty mutation",""));
        File dir=ctx.getFilesDir().getCanonicalFile(),file=new File(dir,"cp-item-membership-contract-witness.bin");
        require(file.equals(file.getCanonicalFile())&&dir.equals(file.getParentFile())&&!file.exists()&&file.createNewFile(),"fresh exact file");
        byte[] bytes=new byte[4096];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)((i*31+17)&255);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}
        long mtime=file.lastModified();require(mtime>0,"file mtime");
        String sha=mutationCoreHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));f.mutationPath=file.getAbsolutePath();
        require(!f.mutationPath.contains("/downloads/")&&f.mutationPath.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
            .invoke(null,f.mutationPath,"/downloads/",null,2)),"original path");
        f.transaction(f.ar,()->{Class<?> e=f.type("gz0");Object adapter=f.at.getField("f").get(f.ad);
            for(Map.Entry<Integer,List<String>> g:groups.entrySet()){
                Object row=e.getConstructor(int.class,String.class,String.class,List.class).newInstance(g.getKey(),g.getValue().get(0),g.getValue().get(1),Collections.emptyList());
                require(((Long)f.type("x31").getMethod("g",Object.class).invoke(adapter,row)).longValue()==g.getKey(),"exact group insert");
            }return null;});
        f.seed();
        List<Integer> original=Arrays.asList(MUTATION_A,MUTATION_A,MUTATION_B,0),
            moved=Arrays.asList(MUTATION_A,MUTATION_B,MUTATION_B,0),
            root=Arrays.asList(MUTATION_A,0,MUTATION_B,0),
            empty=Arrays.asList(MUTATION_A,MUTATION_EMPTY,MUTATION_B,0);
        String data=mutationCoreOtherData(f,original);
        mutationCoreState(f,groups,original,data,file,sha,mtime,"item-seed");
        // Original full-entity UPDATE OR REPLACE; no production UI or
        // coroutine claim. Compare its observed transaction semantics to CAS.
        setStage("item-original-rollback");
        itemMembershipRollback(f,()->{
            itemMembershipOriginalUpdate(f,2,MUTATION_A,MUTATION_B);
            mutationCoreState(f,groups,moved,data,file,sha,mtime,"item-original-inner");
            return null;
        });
        mutationCoreState(f,groups,original,data,file,sha,mtime,"item-original-rollback");
        f.transaction(f.ar,()->{
            itemMembershipOriginalUpdate(f,2,MUTATION_A,MUTATION_B);
            mutationCoreState(f,groups,moved,data,file,sha,mtime,"item-original-commit-inner");
            return null;
        });
        mutationCoreState(f,groups,moved,data,file,sha,mtime,"item-original-commit");
        setStage("item-cas-negative");
        f.transaction(f.ar,()->{
            require(itemMembershipCas(f,2,f.task(2)+100,MUTATION_B,MUTATION_EMPTY)==0,"wrong task rejected");
            require(itemMembershipCas(f,2,f.task(2),MUTATION_A,MUTATION_EMPTY)==0,"stale source rejected");
            require(itemMembershipCas(f,2,f.task(2),MUTATION_B,MUTATION_LONG)==0,"missing destination rejected");
            mutationCoreState(f,groups,moved,data,file,sha,mtime,"item-cas-negative");
            return null;
        });
        setStage("item-cas-rollback");
        itemMembershipRollback(f,()->{
            require(itemMembershipCas(f,2,f.task(2),MUTATION_B,0)==1,"one exact unassign");
            mutationCoreState(f,groups,root,data,file,sha,mtime,"item-cas-inner");
            return null;
        });
        mutationCoreState(f,groups,moved,data,file,sha,mtime,"item-cas-rollback");
        setStage("item-cas-commit");
        f.transaction(f.ar,()->{
            require(itemMembershipCas(f,2,f.task(2),MUTATION_B,0)==1,"one exact unassign");
            mutationCoreState(f,groups,root,data,file,sha,mtime,"item-unassign-inner");
            return null;
        });
        mutationCoreState(f,groups,root,data,file,sha,mtime,"item-unassign");
        f.transaction(f.ar,()->{
            require(itemMembershipCas(f,2,f.task(2),0,MUTATION_EMPTY)==1,"one exact assign");
            mutationCoreState(f,groups,empty,data,file,sha,mtime,"item-assign-inner");
            return null;
        });
        mutationCoreState(f,groups,empty,data,file,sha,mtime,"item-assign");
        f.transaction(f.ar,()->{
            require(itemMembershipCas(f,2,f.task(2),0,MUTATION_EMPTY)==0,"stale repeated source rejected");
            require(itemMembershipCas(f,2,f.task(2),MUTATION_EMPTY,MUTATION_A)==1,"one exact return");
            mutationCoreState(f,groups,original,data,file,sha,mtime,"item-return-inner");
            return null;
        });
        mutationCoreState(f,groups,original,data,file,sha,mtime,"item-return");
        Log.i(TAG,"CP_ITEM_MEMBERSHIP_CONTRACT_PASS originalNestedRollback=verified originalCommit=verified casRollback=verified wrongTask=verified staleSource=verified missingDestination=verified unassign=verified assign=verified return=verified file=stable");
        f.cleanup();f.transaction(f.ar,()->{
            require(groups.equals(mutationCoreGroups(f)),"exact group cleanup state");
            for(Map.Entry<Integer,List<String>> g:groups.entrySet())f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",g.getKey(),g.getValue().get(0),g.getValue().get(1));
            require(mutationCoreGroups(f).isEmpty(),"group cleanup");return null;
        });
        require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&file.delete()&&!file.exists(),"exact fixture cleanup");
        Log.i(TAG,"CP_ITEM_MEMBERSHIP_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            guardSelfTest();Context ctx=getTargetContext();setStage("item-membership-contract-home");openSurfaceHome(ctx);
            itemMembershipContract(ctx);
            result.putString("stream","CP_ITEM_MEMBERSHIP_MODE_PASS cleanup=verified\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable t){try{diagnose();shell("screencap -p /data/local/tmp/cp-item-membership-failure.png");}catch(Throwable ignored){}
            Log.e(TAG,"CP_ITEM_MEMBERSHIP_MODE_FAIL",t);result.putString("stream","CP_ITEM_MEMBERSHIP_MODE_FAIL "+Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);}
    }
