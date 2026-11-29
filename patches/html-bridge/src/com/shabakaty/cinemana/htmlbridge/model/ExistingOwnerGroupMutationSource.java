package com.shabakaty.cinemana.htmlbridge.model;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Callable;

/** Existing cached DownloadStore263 Room only; no builder or engine command.
 * Item mode reads the existing separate transfer DAO without mutating it.
 * Reflective names are the exact original ART-proven callable/statement contract.
 * The owner session's process-lifetime serial worker is the sole caller.
 */
public final class ExistingOwnerGroupMutationSource implements OwnerGroupMutation.Source {
    private final Object app;
    private Thread ownerThread;
    public ExistingOwnerGroupMutationSource(Object app){this.app=Objects.requireNonNull(app);}
    private static Class<?> type(String name)throws ClassNotFoundException{return Class.forName("com.shabakaty.downloader."+name);}
    @Override public OwnerGroupMutation.Transaction begin()throws Exception{return beginInternal(false);}
    // Both actions share the same cached original DAO, worker affinity and
    // independent outer transaction implementation. Never open a second app DB.
    OwnerItemMembership.Source itemSource(){return ()->beginInternal(true);}
    private Tx beginInternal(boolean item)throws Exception{
        Class<?> context=Class.forName("android.content.Context"),application=Class.forName("android.app.Application"),looper=Class.forName("android.os.Looper");
        if(looper.getMethod("getMainLooper").invoke(null)==looper.getMethod("myLooper").invoke(null)||
            !application.isInstance(app)||context.getMethod("getApplicationContext").invoke(app)!=app||
            !"com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName())||
            !"com.cinemana.pro".equals(context.getMethod("getPackageName").invoke(app))||
            !"com.cinemana.pro".equals(application.getMethod("getProcessName").invoke(null)))
            throw new IllegalStateException("original owner worker required");
        synchronized(this){
            if(ownerThread==null)ownerThread=Thread.currentThread();
            if(ownerThread!=Thread.currentThread())throw new IllegalStateException("original worker changed");
        }
        Class<?> daoType=type("kw0"),room=type("vt3");
        Object dao=Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263").getMethod("appDao",context).invoke(null,app);
        Object db=daoType.getField("a").get(dao);
        if(!room.isInstance(db)||Boolean.TRUE.equals(room.getMethod("h").invoke(db)))throw new IllegalStateException("independent original outer transaction required");
        ExistingDaoSource transfer=item?new ExistingDaoSource(app):null;
        if(transfer!=null)transfer.checkWorker();
        Tx tx=new Tx(dao,db,daoType,room,transfer);
        try{
            room.getMethod("i").invoke(db);
            tx.check();return tx;
        }catch(Exception e){
            try{if(Boolean.TRUE.equals(room.getMethod("h").invoke(db)))tx.end();}
            catch(Exception cleanup){e.addSuppressed(cleanup);throw new OwnerGroupCreate.UncertainTransactionException(e);}
            throw e;
        }
    }
    private interface CursorRead<T>{T read(Object c)throws Exception;}
    private static final class Tx implements OwnerGroupMutation.Transaction,OwnerItemMembership.Transaction {
        private final Thread worker=Thread.currentThread();
        private final Object dao,db,writable;
        private final Class<?> query,cursor,statement,program;
        private final java.lang.reflect.Constructor<?> entity,renameCall,deleteCall;
        private final Method execute,mark,end,inTransaction,compile,acquire,bindText,bindLong,release,close,
            count,first,next,getLong,getString,getBlob,getType;
        private boolean ended,markAttempted;
        private final ExistingDaoSource transfer;
        Tx(Object dao,Object db,Class<?> daoType,Class<?> room,ExistingDaoSource transfer)throws Exception{
            this.transfer=transfer;
            this.dao=dao;this.db=db;query=type("yt3");cursor=Class.forName("android.database.Cursor");
            Class<?> e=type("gz0"),sqlDb=type("yh4");
            statement=type("ci4");program=type("ai4");
            entity=e.getConstructor(int.class,String.class,String.class,List.class);
            renameCall=type("kw0$i").getConstructor(daoType,e);
            deleteCall=type("kw0$k").getConstructor(daoType,Integer.class);
            execute=type("lh0").getMethod("b",room,type("bi4"),boolean.class,Class.forName("android.os.CancellationSignal"));
            mark=room.getMethod("n");end=room.getMethod("j");inTransaction=room.getMethod("h");
            Object helper=room.getField("d").get(db);
            writable=type("zh4").getMethod("getWritableDatabase").invoke(helper);
            compile=sqlDb.getMethod("Q",String.class);
            acquire=query.getMethod("a",String.class,int.class);
            bindText=query.getMethod("I",int.class,String.class);bindLong=query.getMethod("h0",int.class,long.class);
            release=query.getMethod("c");close=cursor.getMethod("close");
            count=cursor.getMethod("getCount");first=cursor.getMethod("moveToFirst");next=cursor.getMethod("moveToNext");
            getLong=cursor.getMethod("getLong",int.class);getString=cursor.getMethod("getString",int.class);
            getBlob=cursor.getMethod("getBlob",int.class);getType=cursor.getMethod("getType",int.class);
        }
        private void check()throws Exception{
            if(ended||markAttempted||Thread.currentThread()!=worker||!Boolean.TRUE.equals(inTransaction.invoke(db)))
                throw new IllegalStateException("original transaction worker required");
        }
        private <T>T read(String sql,CursorRead<T> body,Object... args)throws Exception{
            check();
            Object q=acquire.invoke(null,sql,args.length),c=null;
            try{
                for(int i=0;i<args.length;i++){
                    if(args[i] instanceof String)bindText.invoke(q,i+1,args[i]);
                    else if(args[i] instanceof Long)bindLong.invoke(q,i+1,args[i]);
                    else throw new IllegalArgumentException("fixed typed argument");
                }
                c=execute.invoke(null,db,q,false,null);
                return body.read(c);
            }finally{try{if(c!=null)close.invoke(c);}finally{release.invoke(q);}}
        }
        private int rows(Object c)throws Exception{return (Integer)count.invoke(c);}
        private boolean step(Object c)throws Exception{return Boolean.TRUE.equals(next.invoke(c));}
        private long number(Object c,int i)throws Exception{
            if(!Integer.valueOf(1).equals(getType.invoke(c,i)))throw new OwnerGroupMutation.UnsupportedWitness();
            return (Long)getLong.invoke(c,i);
        }
        private String exactText(Object c,int i,int limit)throws Exception{
            byte[] b=(byte[])getBlob.invoke(c,i);
            if(b==null||b.length>limit)throw new OwnerGroupMutation.UnsupportedWitness();
            String s=new String(b,StandardCharsets.UTF_8);
            if(!Arrays.equals(b,s.getBytes(StandardCharsets.UTF_8)))throw new OwnerGroupMutation.UnsupportedWitness();
            return s;
        }
        private List<OwnerGroupMutation.Member> members(int id)throws Exception{
            return read("SELECT CASE WHEN length(CAST(id AS BLOB)) <= 128 AND typeof(id)='text' THEN CAST(id AS BLOB) END,downloadTaskId FROM CinemanaDownloadItem WHERE collectionID = ? ORDER BY id LIMIT 65",c->{
                if(rows(c)>OwnerGroupMutation.MAX_MEMBERS)throw new OwnerGroupMutation.UnsupportedWitness();
                List<OwnerGroupMutation.Member> out=new ArrayList<>();
                while(step(c)){
                    String key=exactText(c,0,128);long task=number(c,1);
                    if(task<Integer.MIN_VALUE||task>Integer.MAX_VALUE||out.size()>=OwnerGroupMutation.MAX_MEMBERS)throw new OwnerGroupMutation.UnsupportedWitness();
                    out.add(new OwnerGroupMutation.Member(key,(int)task));
                }
                return out;
            },(long)id);
        }
        @Override public OwnerGroupMutation.Snapshot snapshot(int id)throws Exception{
            if(id<=0)throw new IllegalArgumentException("native identity");
            String[] group=read("SELECT id,CASE WHEN length(CAST(name AS BLOB)) <= 4096 AND typeof(name)='text' THEN CAST(name AS BLOB) END,CASE WHEN length(CAST(image AS BLOB)) <= 4096 AND typeof(image)='text' THEN CAST(image AS BLOB) END FROM DownloadsCollectionItem WHERE id = ? LIMIT 2",c->{
                if(rows(c)==0)return null;
                if(rows(c)!=1||!step(c)||number(c,0)!=id)throw new OwnerGroupMutation.UnsupportedWitness();
                return new String[]{exactText(c,1,4096),exactText(c,2,4096)};
            },(long)id);
            if(group==null)return null;
            if(!OwnerGroupCreate.validName(group[0]))throw new OwnerGroupMutation.UnsupportedWitness();
            return new OwnerGroupMutation.Snapshot(new OwnerGroupRead.NativeRow(id,group[0]),group[1],members(id));
        }
        private void checkItem()throws Exception{
            check();if(transfer==null)throw new IllegalStateException("item transaction required");
        }
        private String optionalText(Object c,int typeIndex,int valueIndex)throws Exception{
            String kind=(String)getString.invoke(c,typeIndex);
            if("null".equals(kind))return null;
            if(!"text".equals(kind))throw new OwnerGroupMutation.UnsupportedWitness();
            return exactText(c,valueIndex,OwnerItemMembership.MAX_TEXT_BYTES);
        }
        private int exactInt(Object c,int index)throws Exception{
            long n=number(c,index);
            if(n<Integer.MIN_VALUE||n>Integer.MAX_VALUE)throw new OwnerGroupMutation.UnsupportedWitness();
            return (int)n;
        }
        @Override public OwnerItemMembership.Snapshot snapshot(String id,int from,int to)throws Exception{
            checkItem();
            if(id==null||!id.matches("[A-Za-z0-9_.:-]{1,128}")||from<0||to<0||from==to)
                throw new IllegalArgumentException("exact item membership identity");
            // Bound bytes in SQLite before cursor allocation; distinguish genuine
            // NULL from wrong type/oversize. Never use truncated display text.
            BoundedDownloadRead.AppRow row=read("SELECT CASE WHEN length(CAST(id AS BLOB)) <= 128 AND typeof(id)='text' THEN CAST(id AS BLOB) END,downloadTaskId,collectionID,"+
                "typeof(qualityName),CASE WHEN length(CAST(qualityName AS BLOB)) <= 4096 AND typeof(qualityName)='text' THEN CAST(qualityName AS BLOB) END,"+
                "typeof(path),CASE WHEN length(CAST(path AS BLOB)) <= 4096 AND typeof(path)='text' THEN CAST(path AS BLOB) END,"+
                "CASE WHEN length(CAST(title AS BLOB)) <= 4096 AND typeof(title)='text' THEN CAST(title AS BLOB) END "+
                "FROM CinemanaDownloadItem WHERE id = ? LIMIT 2",c->{
                    if(rows(c)==0)return null;
                    if(rows(c)!=1||!step(c)||!id.equals(exactText(c,0,128)))throw new OwnerGroupMutation.UnsupportedWitness();
                    return new BoundedDownloadRead.AppRow(id,exactInt(c,1),exactInt(c,2),
                        optionalText(c,3,4),optionalText(c,5,6),exactText(c,7,4096));
                },id);
            if(row==null)return null;
            OwnerGroupMutation.Snapshot source=from==0?null:snapshot(from),destination=to==0?null:snapshot(to);
            // Separate read-only transport observation; not a global transaction.
            BoundedDownloadRead.TransferRow observed=row.taskId==0?null:transfer.transfer(row.taskId);
            return new OwnerItemMembership.Snapshot(row,observed,source,destination);
        }
        @Override public int compareAndSet(String id,int task,int from,int to)throws Exception{
            checkItem();
            if(id==null||!id.matches("[A-Za-z0-9_.:-]{1,128}")||task==0||from<0||to<0||from==to)
                throw new IllegalArgumentException("exact item membership identity");
            Object stmt=compile.invoke(writable,
                "UPDATE CinemanaDownloadItem SET collectionID = ? WHERE id = ? AND downloadTaskId = ? AND collectionID = ? "+
                "AND (? = 0 OR EXISTS (SELECT 1 FROM DownloadsCollectionItem WHERE id = ?)) "+
                "AND (? = 0 OR EXISTS (SELECT 1 FROM DownloadsCollectionItem WHERE id = ?))");
            try{
                Method bind=program.getMethod("h0",int.class,long.class);
                bind.invoke(stmt,1,(long)to);program.getMethod("I",int.class,String.class).invoke(stmt,2,id);
                bind.invoke(stmt,3,(long)task);bind.invoke(stmt,4,(long)from);
                bind.invoke(stmt,5,(long)from);bind.invoke(stmt,6,(long)from);
                bind.invoke(stmt,7,(long)to);bind.invoke(stmt,8,(long)to);
                return (Integer)statement.getMethod("P").invoke(stmt);
            }finally{((java.io.Closeable)stmt).close();}
        }
        private int changes()throws Exception{
            return read("SELECT changes()",c->{
                if(rows(c)!=1||!Boolean.TRUE.equals(first.invoke(c)))throw new IllegalStateException("changes witness");
                long n=number(c,0);
                if(n<0||n>Integer.MAX_VALUE)throw new IllegalStateException("affected count");
                return (int)n;
            });
        }
        @Override public int rename(OwnerGroupMutation.Snapshot before,String name)throws Exception{
            check();if(!OwnerGroupCreate.validName(name))throw new IllegalArgumentException("invalid rename");
            Object e=entity.newInstance((int)before.group.id,name,before.image,Collections.emptyList());
            ((Callable<?>)renameCall.newInstance(dao,e)).call();
            return changes(); // exact original nested callable count on the same transaction
        }
        @Override public int unassign(int id)throws Exception{
            check();if(id<=0)throw new IllegalArgumentException("native identity");
            Object stmt=compile.invoke(writable,"UPDATE CinemanaDownloadItem SET collectionID = 0 WHERE collectionID = ?");
            try{
                program.getMethod("h0",int.class,long.class).invoke(stmt,1,(long)id);
                return (Integer)statement.getMethod("P").invoke(stmt);
            }finally{((java.io.Closeable)stmt).close();}
        }
        @Override public int delete(int id)throws Exception{
            check();if(id<=0)throw new IllegalArgumentException("native identity");
            ((Callable<?>)deleteCall.newInstance(dao,id)).call();
            return changes();
        }
        @Override public boolean unassigned(OwnerGroupMutation.Snapshot before)throws Exception{
            if(!members((int)before.group.id).isEmpty())return false;
            for(OwnerGroupMutation.Member m:before.members){
                boolean exact=read("SELECT downloadTaskId,collectionID FROM CinemanaDownloadItem WHERE id = ? LIMIT 2",c->
                    rows(c)==1&&step(c)&&number(c,0)==m.task&&number(c,1)==0,m.id);
                if(!exact)return false;
            }
            return true;
        }
        @Override public void markSuccessful()throws Exception{
            check();markAttempted=true;mark.invoke(db);
        }
        @Override public void end()throws Exception{
            if(ended||Thread.currentThread()!=worker)throw new IllegalStateException("outer transaction release");
            ended=true;end.invoke(db);
            if(Boolean.TRUE.equals(inTransaction.invoke(db)))throw new IllegalStateException("outer transaction not released");
        }
    }
}
