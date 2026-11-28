package com.shabakaty.cinemana.htmlbridge.model;

import java.lang.reflect.Method;
import java.util.*;

/** Read-only group metadata from the existing DownloadStore263 app DAO.
 * No Room builder, new database, media, transport query, or group mutation.
 * Integer keyset cursor is native-only; query is fixed and parameter-bound.
 */
public final class ExistingOwnerGroupSource implements OwnerGroupRead.Source {
    private final Object app;
    private Object database;
    private volatile Thread validatedThread;
    private Class<?> room,query,cursor;
    private Method execute;
    // Separate display prefix from the exact native byte witness. This
    // supports long legacy names without exposing them across IPC and catches
    // same-prefix/same-length suffix changes, including embedded NUL bytes.
    static final String GROUP_COLUMNS="id,substr(name,1,160),CASE WHEN length(CAST(name AS BLOB)) <= "+
        OwnerGroupRead.MAX_NAME_BYTES+" THEN CAST(name AS BLOB) ELSE NULL END";
    private static final String SELECT="SELECT "+GROUP_COLUMNS+" FROM DownloadsCollectionItem";
    public ExistingOwnerGroupSource(Object applicationContext){app=Objects.requireNonNull(applicationContext);}
    @Override public void checkOwnerWorker() throws Exception {
        validatedThread=null;database=null;
        Class<?> context=Class.forName("android.content.Context");
        Class<?> application=Class.forName("android.app.Application");
        Class<?> looper=Class.forName("android.os.Looper");
        if(looper.getMethod("getMainLooper").invoke(null)==looper.getMethod("myLooper").invoke(null))
            throw new IllegalStateException("worker required");
        if(!application.isInstance(app)||context.getMethod("getApplicationContext").invoke(app)!=app||
           !"com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()))
            throw new IllegalArgumentException("original application required");
        if(!"com.cinemana.pro".equals(context.getMethod("getPackageName").invoke(app))||
           !"com.cinemana.pro".equals(application.getMethod("getProcessName").invoke(null)))
            throw new IllegalStateException("owner process required");
        Object dao=Class.forName("com.shabakaty.cinemana.ca1.DownloadStore263").getMethod("appDao",context).invoke(null,app);
        Class<?> daoType=Class.forName("com.shabakaty.downloader.kw0");
        room=Class.forName("com.shabakaty.downloader.vt3");
        query=Class.forName("com.shabakaty.downloader.yt3");
        cursor=Class.forName("android.database.Cursor");
        Object db=daoType.getField("a").get(dao);
        if(!room.isInstance(db))throw new IllegalStateException("Room unavailable");
        execute=Class.forName("com.shabakaty.downloader.lh0").getMethod("b",room,
            Class.forName("com.shabakaty.downloader.bi4"),boolean.class,Class.forName("android.os.CancellationSignal"));
        database=db;validatedThread=Thread.currentThread();
    }
    @Override public List<OwnerGroupRead.NativeRow> page(Integer after) throws Exception {
        if(validatedThread!=Thread.currentThread()||database==null)throw new IllegalStateException("worker validation required");
        if(after!=null&&after<=0)throw new IllegalArgumentException("native group cursor");
        String sql=SELECT+(after==null?"":" WHERE id > ?")+" ORDER BY id LIMIT 25";
        Object q=query.getMethod("a",String.class,int.class).invoke(null,sql,after==null?0:1);
        Object c=null;
        try{
            if(after!=null)query.getMethod("h0",int.class,long.class).invoke(q,1,after.longValue());
            room.getMethod("b").invoke(database);
            c=execute.invoke(null,database,q,false,null);
            Method next=cursor.getMethod("moveToNext"),id=cursor.getMethod("getLong",int.class),name=cursor.getMethod("getString",int.class),exact=cursor.getMethod("getBlob",int.class);
            List<OwnerGroupRead.NativeRow> rows=new ArrayList<>(25);
            while(Boolean.TRUE.equals(next.invoke(c))){
                if(rows.size()>=OwnerGroupRead.LOOKAHEAD)throw new IllegalStateException("row limit");
                rows.add(new OwnerGroupRead.NativeRow((Long)id.invoke(c,0),(String)name.invoke(c,1),(byte[])exact.invoke(c,2)));
            }
            return rows;
        }finally{
            try{if(c!=null)cursor.getMethod("close").invoke(c);}
            finally{query.getMethod("c").invoke(q);}
        }
    }
}
