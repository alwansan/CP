    // QA-only primitive proof. No production IPC, UI action or diagnostic hook.
    private static final int CONTRACT_BOUND=64;
    private static final String CONTRACT_IMAGE="CP synthetic image witness";
    private static final class ContractRow {
        final int id; final String name,image; final byte[] exactName,exactImage;
        ContractRow(int id,String name,String image,byte[] exactName,byte[] exactImage){
            this.id=id;this.name=name;this.image=image;this.exactName=exactName.clone();this.exactImage=exactImage.clone();
        }
        boolean same(ContractRow r){return r!=null&&id==r.id&&Arrays.equals(exactName,r.exactName)&&Arrays.equals(exactImage,r.exactImage);}
    }
    private final class ContractFault extends Exception { ContractFault(){super("QA-only deliberate rollback");} }
    private boolean contractInTx(UiFixture f)throws Exception{
        return Boolean.TRUE.equals(f.rt.getMethod("h").invoke(f.ar));
    }
    private android.database.Cursor contractQuery(UiFixture f,Object q)throws Exception{
        return (android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
    }
    private Map<Integer,ContractRow> contractRows(UiFixture f)throws Exception{
        String sql="SELECT id,CASE WHEN length(CAST(name AS BLOB)) <= 4096 THEN CAST(name AS BLOB) END,"
            +"CASE WHEN length(CAST(image AS BLOB)) <= 4096 THEN CAST(image AS BLOB) END FROM DownloadsCollectionItem ORDER BY id LIMIT 4";
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,0);
        android.database.Cursor c=null;Map<Integer,ContractRow> rows=new TreeMap<>();
        try{
            c=contractQuery(f,q);require(c.getCount()<=3,"exact synthetic group bound");
            while(c.moveToNext()){
                int id=c.getInt(0);byte[] name=c.getBlob(1),image=c.getBlob(2);
                require(id>=MEMBER_A&&id<=MEMBER_EMPTY&&name!=null&&image!=null,"unexpected group or unbounded witness");
                String n=new String(name,"UTF-8"),im=new String(image,"UTF-8");
                require(Arrays.equals(name,n.getBytes("UTF-8"))&&Arrays.equals(image,im.getBytes("UTF-8")),"lossy UTF-8 witness");
                require(rows.put(id,new ContractRow(id,n,im,name,image))==null,"duplicate native identity");
            }
            return rows;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private List<List<String>> contractMembers(UiFixture f,int id)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,downloadTaskId FROM CinemanaDownloadItem WHERE collectionID = ? ORDER BY id LIMIT 65",1);
        android.database.Cursor c=null;List<List<String>> rows=new ArrayList<>();
        try{
            f.qt.getMethod("h0",int.class,long.class).invoke(q,1,(long)id);
            c=contractQuery(f,q);
            if(c.getCount()>CONTRACT_BOUND)return null;
            while(c.moveToNext()){
                String key=c.getString(0);require(key!=null&&key.length()<=160,"bounded fixture member key");
                rows.add(Arrays.asList(key,Long.toString(c.getLong(1))));
            }
            return rows;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private int contractChanges(UiFixture f)throws Exception{
        require(contractInTx(f),"changes() must be on the same transaction");
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT changes()",0);
        android.database.Cursor c=null;
        try{c=contractQuery(f,q);require(c.getCount()==1&&c.moveToFirst(),"changes() cursor");return c.getInt(0);}
        finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void contractRenameCallable(UiFixture f,ContractRow row,String name,String image)throws Exception{
        require(contractInTx(f),"rename must be inside independent outer transaction");
        Class<?> entity=f.type("gz0");
        Object e=entity.getConstructor(int.class,String.class,String.class,List.class).newInstance(row.id,name,image,Collections.emptyList());
        ((java.util.concurrent.Callable<?>)f.type("kw0$i").getConstructor(f.at,entity).newInstance(f.ad,e)).call();
        require(contractInTx(f)&&contractChanges(f)==1,"original rename callable affected exactly one row");
        ContractRow after=contractRows(f).get(row.id);
        require(after!=null&&Arrays.equals(after.exactName,name.getBytes("UTF-8"))&&Arrays.equals(after.exactImage,image.getBytes("UTF-8")),"rename native BLOB readback");
    }
    private int contractUnassign(UiFixture f,int id)throws Exception{
        require(contractInTx(f),"membership change requires independent outer transaction");
        Object helper=f.rt.getField("d").get(f.ar);
        Object writable=f.type("zh4").getMethod("getWritableDatabase").invoke(helper);
        Object stmt=f.type("yh4").getMethod("Q",String.class).invoke(writable,
            "UPDATE CinemanaDownloadItem SET collectionID = 0 WHERE collectionID = ?");
        try{
            f.type("ai4").getMethod("h0",int.class,long.class).invoke(stmt,1,(long)id);
            return (Integer)f.type("ci4").getMethod("P").invoke(stmt);
        }finally{((java.io.Closeable)stmt).close();}
    }
    // These raw arguments exist ONLY in the separate instrumentation. Production
    // must resolve an owner-issued one-shot capability, not expose this primitive.
    private String contractAction(UiFixture f,ContractRow expected,List<List<String>> expectedMembers,
                                  String rename,int failure)throws Exception{
        if(contractInTx(f)||Thread.currentThread().isInterrupted())return "UNAVAILABLE";
        require(expected!=null&&expected.id>0&&expectedMembers!=null&&expectedMembers.size()<=CONTRACT_BOUND,"bounded native witness");
        if(rename!=null){
            Class<?> creator=Class.forName("com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate");
            if(!Boolean.TRUE.equals(creator.getMethod("validName",String.class).invoke(null,rename)))return "INVALID";
        }
        f.rt.getMethod("i").invoke(f.ar);
        try{
            require(contractInTx(f),"independent outer transaction opened");
            ContractRow current=contractRows(f).get(expected.id);
            List<List<String>> members=contractMembers(f,expected.id);
            if(!expected.same(current)||members==null||!expectedMembers.equals(members))return "STALE";
            if(rename!=null){
                contractRenameCallable(f,current,rename,current.image);
                require(members.equals(contractMembers(f,current.id)),"rename changed membership");
                if(failure==1)throw new ContractFault();
            }else{
                int count=contractUnassign(f,current.id);
                require(count==members.size()&&contractMembers(f,current.id).isEmpty(),"column-only unassign exact affected count");
                // All original selected keys still exist with the same task ID and group=0;
                // nonselected bindings are checked by the outer fixture witness.
                for(List<String> member:members){
                    Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
                        "SELECT collectionID FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? LIMIT 2",2);
                    android.database.Cursor c=null;
                    try{
                        f.qt.getMethod("I",int.class,String.class).invoke(q,1,member.get(0));
                        f.qt.getMethod("h0",int.class,long.class).invoke(q,2,Long.parseLong(member.get(1)));
                        c=contractQuery(f,q);require(c.getCount()==1&&c.moveToFirst()&&c.getInt(0)==0,"exact selected member unassigned, not removed");
                    }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
                }
                require(current.same(contractRows(f).get(current.id)),"group changed before delete");
                if(failure==2)throw new ContractFault();
                ((java.util.concurrent.Callable<?>)f.type("kw0$k").getConstructor(f.at,Integer.class).newInstance(f.ad,current.id)).call();
                require(contractInTx(f)&&contractChanges(f)==1&&!contractRows(f).containsKey(current.id)
                    &&contractMembers(f,current.id).isEmpty(),"original group delete affected exactly one group");
                if(failure==3)throw new ContractFault();
            }
            require(!Thread.currentThread().isInterrupted(),"interrupted before commit");
            f.rt.getMethod("n").invoke(f.ar);
            return "COMMITTED";
        }catch(ContractFault intentional){
            return "ROLLED_BACK";
        }finally{
            // An exception from mark/end or a leaked transaction fails this gate;
            // never report a known outcome or retry on an ambiguous release.
            f.rt.getMethod("j").invoke(f.ar);
            require(!contractInTx(f),"independent transaction released");
        }
    }
    private void contractState(UiFixture f,FileWitness file,Map<Integer,ContractRow> expected,List<Integer> bindings,String data,String stage)throws Exception{
        require(!contractInTx(f),"stage must observe committed/rolled back state");
        Map<Integer,ContractRow> actual=contractRows(f);
        require(expected.keySet().equals(actual.keySet()),"exact group identities "+stage);
        for(int id:expected.keySet())require(expected.get(id).same(actual.get(id)),"exact group name/image BLOB "+stage);
        require(bindings.equals(mutationBindings(f))&&data.equals(mutationOtherData(f)),"exact binding and all other fields "+stage);
        file.requireBinding(f,stage);String sha=file.observe();
        Log.i(TAG,"CP_ROOM_MUTATION_STAGE stage="+stage+" groups="+actual.keySet()+" bindings="+bindings+
            " otherData="+data+" file="+sha+" length=4096 path="+file.pathHash(file.file.getAbsolutePath())+" mtime="+file.modified);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            require("contract".equals(membershipParityMode),"dedicated isolated contract mode");
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("contract-home");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);membershipRows(f,false);
            require(f.ad==Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263").getMethod("appDao",Context.class).invoke(null,ctx.getApplicationContext()),"cached original app DAO identity");
            FileWitness file=new FileWitness(ctx,f);seedMembership(f);
            // Setup only: a nonempty image witness, through the actual original callable.
            f.transaction(f.ar,()->{ContractRow a=contractRows(f).get(MEMBER_A);contractRenameCallable(f,a,a.name,CONTRACT_IMAGE);return null;});
            Map<Integer,ContractRow> expected=contractRows(f);
            ContractRow a=expected.get(MEMBER_A),b=expected.get(MEMBER_B),empty=expected.get(MEMBER_EMPTY);
            require(a.name.equals(b.name)&&a.id!=b.id&&CONTRACT_IMAGE.equals(a.image),"duplicate names/nonempty image fixture");
            List<List<String>> members=contractMembers(f,a.id),emptyMembers=contractMembers(f,empty.id);
            require(members.size()==2&&emptyMembers.isEmpty(),"actual member bound");
            List<Integer> original=Arrays.asList(MEMBER_A,MEMBER_A,MEMBER_B,0),unassigned=Arrays.asList(0,0,MEMBER_B,0);
            String data=mutationOtherData(f);contractState(f,file,expected,original,data,"seed");
            require("INVALID".equals(contractAction(f,a,members,"   ",0)),"blank rejected");
            require("INVALID".equals(contractAction(f,a,members,new String(new char[161]).replace('\0','x'),0)),"oversized name rejected");
            f.rt.getMethod("i").invoke(f.ar);
            try{
                require("UNAVAILABLE".equals(contractAction(f,a,members,RENAMED,0))&&contractInTx(f),"borrowed transaction not consumed");
            }finally{f.rt.getMethod("j").invoke(f.ar);}
            contractState(f,file,expected,original,data,"rejected");
            // Prove the 65th member is detected before any action, then roll back test-only additions.
            f.rt.getMethod("i").invoke(f.ar);
            try{
                for(int i=0;i<63;i++){
                    Object e=f.item.getConstructor().newInstance();
                    f.item.getField("id").set(e,f.id(1000+i));f.item.getField("title").set(e,"CP bound-only fixture");
                    f.item.getField("downloadTaskId").setInt(e,f.task(1000+i));f.item.getField("collectionID").setInt(e,MEMBER_A);
                    f.item.getField("path").set(e,"");f.item.getField("qualityName").set(e,"fixture");
                    ((java.util.concurrent.Callable<?>)f.insert.newInstance(f.ad,e)).call();
                }
                require(contractMembers(f,a.id)==null,"65th member must fail closed");
            }finally{f.rt.getMethod("j").invoke(f.ar);}
            contractState(f,file,expected,original,data,"bound-rollback");
            require("ROLLED_BACK".equals(contractAction(f,a,members,RENAMED,1)),"rollback after actual rename");
            contractState(f,file,expected,original,data,"rename-rollback");
            require("COMMITTED".equals(contractAction(f,a,members,RENAMED,0)),"actual rename commit");
            ContractRow renamed=new ContractRow(a.id,RENAMED,a.image,RENAMED.getBytes("UTF-8"),a.exactImage);
            expected.put(a.id,renamed);contractState(f,file,expected,original,data,"rename-commit");
            require("STALE".equals(contractAction(f,a,members,null,0)),"stale exact name BLOB must not delete");
            require("STALE".equals(contractAction(f,renamed,Collections.emptyList(),null,0)),"stale member witness must not delete");
            contractState(f,file,expected,original,data,"stale-rejected");
            require("ROLLED_BACK".equals(contractAction(f,renamed,members,null,2)),"rollback after actual unassign before delete");
            contractState(f,file,expected,original,data,"unassign-rollback");
            require("ROLLED_BACK".equals(contractAction(f,renamed,members,null,3)),"rollback after actual original group delete");
            contractState(f,file,expected,original,data,"delete-rollback");
            require("COMMITTED".equals(contractAction(f,renamed,members,null,0)),"atomic populated group commit");
            expected.remove(a.id);contractState(f,file,expected,unassigned,data,"delete-commit");
            require("COMMITTED".equals(contractAction(f,empty,emptyMembers,null,0)),"empty group commit");
            expected.remove(empty.id);contractState(f,file,expected,unassigned,data,"empty-commit");
            require(b.same(contractRows(f).get(b.id)),"surviving duplicate exact identity");
            f.cleanup();
            f.transaction(f.ar,()->{
                require(contractRows(f).size()==1&&b.same(contractRows(f).get(b.id)),"scoped survivor cleanup identity");
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",b.id,b.name,b.image);
                require(contractRows(f).isEmpty(),"exact group cleanup");return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0&&!contractInTx(f),"scoped owner cleanup");
            file.remove();Log.i(TAG,"CP_ROOM_MUTATION_CLEANUP_PASS groups=0 items=0 transfers=0 file=removed");
            result.putString("stream","CP_ROOM_MUTATION_CONTRACT_PASS rename=verified nonemptyImage=verified borrowed=verified bound=verified stale=verified rollback3=verified atomicDelete=verified empty=verified otherData=verified file=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            Log.e(TAG,"CP_ROOM_MUTATION_CONTRACT_FAIL",t);
            result.putString("stream","CP_ROOM_MUTATION_CONTRACT_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
