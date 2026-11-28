package com.shabakaty.cinemana.htmlbridge.model;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.Callable;

/** Original DownloadStore263/kw0$f transaction, not a replacement database.
 * The positive generated Long and exact native read-back are checked before
 * the outer transaction is marked successful. Never truncate/guess identity.
 */
public final class ExistingOwnerGroupCreateSource implements OwnerGroupCreate.Source {
    private final Object app;
    public ExistingOwnerGroupCreateSource(Object app){this.app=Objects.requireNonNull(app);}
    @Override public OwnerGroupCreate.Transaction begin() throws Exception {
        Class<?> context=Class.forName("android.content.Context"),application=Class.forName("android.app.Application"),looper=Class.forName("android.os.Looper");
        if(looper.getMethod("getMainLooper").invoke(null)==looper.getMethod("myLooper").invoke(null)||
            !application.isInstance(app)||context.getMethod("getApplicationContext").invoke(app)!=app||
            !"com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName())||
            !"com.cinemana.pro".equals(context.getMethod("getPackageName").invoke(app))||
            !"com.cinemana.pro".equals(application.getMethod("getProcessName").invoke(null)))
            throw new IllegalStateException("original owner worker required");
        Class<?> daoType=type("kw0"),room=type("vt3");
        Object dao=Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263").getMethod("appDao",context).invoke(null,app);
        Object db=daoType.getField("a").get(dao);
        if(!room.isInstance(db)||Boolean.TRUE.equals(room.getMethod("h").invoke(db)))
            throw new IllegalStateException("independent original outer transaction required");
        // Resolve all reflective entry points before starting the transaction.
        Tx tx=new Tx(dao,db,daoType,room);
        try{
            room.getMethod("i").invoke(db);
            if(!Boolean.TRUE.equals(room.getMethod("h").invoke(db)))throw new IllegalStateException("outer transaction missing");
            return tx;
        }catch(Exception e){
            // No insertion has been attempted. If begin partially succeeded,
            // release only the original transaction started on this thread.
            try{if(Boolean.TRUE.equals(room.getMethod("h").invoke(db)))tx.end();}
            catch(Exception cleanup){e.addSuppressed(cleanup);throw new OwnerGroupCreate.UncertainTransactionException(e);}
            throw e;
        }
    }
    private static Class<?> type(String name)throws ClassNotFoundException{return Class.forName("com.shabakaty.downloader."+name);}
    private static final class Tx implements OwnerGroupCreate.Transaction {
        private final Thread worker=Thread.currentThread();
        private final Object dao,db;
        private final Class<?> entity,query,cursor;
        private final java.lang.reflect.Constructor<?> makeEntity,makeCall;
        private final Method execute,mark,end,inTransaction;
        private boolean inserted,verified,markAttempted,ended;
        private long generatedId;
        private String insertedName;
        Tx(Object dao,Object db,Class<?> daoType,Class<?> room)throws Exception{
            this.dao=dao;this.db=db;entity=type("gz0");query=type("yt3");cursor=Class.forName("android.database.Cursor");
            makeEntity=entity.getConstructor(int.class,String.class,String.class,java.util.List.class);
            makeCall=type("kw0$f").getConstructor(daoType,entity);
            execute=type("lh0").getMethod("b",room,type("bi4"),boolean.class,Class.forName("android.os.CancellationSignal"));
            mark=room.getMethod("n");end=room.getMethod("j");inTransaction=room.getMethod("h");
        }
        private void check()throws Exception{
            if(ended||Thread.currentThread()!=worker||!Boolean.TRUE.equals(inTransaction.invoke(db)))
                throw new IllegalStateException("original transaction worker required");
        }
        @Override public long insert(String name)throws Exception{
            check();if(inserted||!OwnerGroupCreate.validName(name))throw new IllegalStateException("one valid insert");
            inserted=true;
            Object e=makeEntity.newInstance(0,name,"",Collections.emptyList());
            Object result=((Callable<?>)makeCall.newInstance(dao,e)).call();
            if(!(result instanceof Long))throw new IllegalStateException("generated identity type");
            generatedId=(Long)result;insertedName=name;return generatedId;
        }
        @Override public boolean matches(long id,String name)throws Exception{
            check();if(!inserted||verified||id<=0||id>Integer.MAX_VALUE||id!=generatedId||!Objects.equals(name,insertedName)||!OwnerGroupCreate.validName(name))return false;
            Object q=query.getMethod("a",String.class,int.class).invoke(null,
                "SELECT id,name,image FROM DownloadsCollectionItem WHERE id = ? LIMIT 2",1);
            Object c=null;
            boolean same;
            try{
                query.getMethod("h0",int.class,long.class).invoke(q,1,id);
                c=execute.invoke(null,db,q,false,null);
                same=(Integer)cursor.getMethod("getCount").invoke(c)==1&&Boolean.TRUE.equals(cursor.getMethod("moveToFirst").invoke(c))&&
                    ((Long)cursor.getMethod("getLong",int.class).invoke(c,0)).longValue()==id&&
                    name.equals(cursor.getMethod("getString",int.class).invoke(c,1))&&"".equals(cursor.getMethod("getString",int.class).invoke(c,2));
            }finally{
                try{if(c!=null)cursor.getMethod("close").invoke(c);}
                finally{query.getMethod("c").invoke(q);}
            }
            verified=same;return same;
        }
        @Override public void markSuccessful()throws Exception{
            check();if(!verified||markAttempted)throw new IllegalStateException("verified generated row required");
            markAttempted=true;mark.invoke(db);
        }
        @Override public void end()throws Exception{
            if(ended||Thread.currentThread()!=worker)throw new IllegalStateException("outer transaction release");
            ended=true;end.invoke(db);
            if(Boolean.TRUE.equals(inTransaction.invoke(db)))throw new IllegalStateException("outer transaction not released");
        }
    }
}
