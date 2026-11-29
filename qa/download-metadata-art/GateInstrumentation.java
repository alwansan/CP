package cp.nativegate.test;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Original detached model-to-row metadata, string projection and local Parcel only. */
public final class GateInstrumentation extends Instrumentation {
    private static final String TAG="CPDownloadMetadata", P="com.shabakaty.downloader.";
    private final StringBuilder report=new StringBuilder("\n");
    private String stage="guard";
    private int stages=0;
    private ClassLoader loader;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void need(boolean ok,String invariant){if(!ok)throw new AssertionError(invariant);}
    private void emit(String s){report.append(s).append('\n');Log.i(TAG,s);}
    private Class<?> original(String name)throws Exception{
        Class<?> c=Class.forName(name,false,loader);
        need(c.getClassLoader()==loader,"original classloader");return c;
    }
    private Method method(Class<?> c,String n,Class<?>...params)throws Exception{
        Method m=c.getDeclaredMethod(n,params);m.setAccessible(true);return m;
    }
    private Object fresh(Class<?> c,Class<?>[] params,Object...args)throws Exception{
        Constructor<?> k=c.getDeclaredConstructor(params);k.setAccessible(true);return k.newInstance(args);
    }
    private Field field(Class<?> c,String n)throws Exception{
        Field f=c.getDeclaredField(n);f.setAccessible(true);return f;
    }
    private Object get(Class<?> c,Object o,String n)throws Exception{return field(c,n).get(o);}
    private void put(Class<?> c,Object o,String n,Object v)throws Exception{field(c,n).set(o,v);}
    private void offline(Context ctx,String phase){
        stage="offline-"+phase;
        need(Settings.Global.getInt(ctx.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)==1,"airplane");
        ConnectivityManager cm=(ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        need(cm!=null && cm.getActiveNetwork()==null,"active network");
        int internet=0,unknown=0;
        for(Network n:cm.getAllNetworks()){
            NetworkCapabilities c=cm.getNetworkCapabilities(n);
            if(c==null)unknown++;else if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))internet++;
        }
        need(internet==0 && unknown==0,"network capabilities");
        emit("CP_DOWNLOAD_METADATA_OFFLINE "+phase+" active=false internet=0 unknown=0");
    }
    private void passed(String name,int cases){
        stages++;emit("CP_DOWNLOAD_METADATA_STAGE "+stages+" "+name+" cases="+cases);
    }
    private Class<?> video,item,task,quality,skip,skipDb;
    private Object mapper;
    private Method project;
    private Object model(int collection,String id,boolean withQuality)throws Exception{
        Object v=fresh(video,new Class<?>[]{});
        String[][] data={{"nb",id},{"enTitle","  QA   title  "},{"arTitle","  QA   title  "},
            {"stars","fixture-stars"},{"kind","2"},{"season","fixture-season"},
            {"imgMediumThumbObjUrl","fixture-medium"},{"filmRating","fixture-film"},
            {"seriesRating","fixture-series"},{"episodeNummer","7"},{"episodeFlag","fixture-flag"},
            {"isSpecial","fixture-special"},{"useParentImg","fixture-parent-image"},
            {"parentSkipping","fixture-parent-skip"},{"imgThumbObjUrl","fixture-thumb"},
            {"rootSeries","fixture-root"}};
        for(String[] pair:data)put(video,v,pair[0],pair[1]);
        put(video,v,"downloadCollectionID",collection);put(video,v,"downloadTaskId",4444);
        put(video,v,"hasIntroSkipping",true);
        put(video,v,"skippingDurations",fresh(skip,new Class<?>[]{List.class,List.class},
                 new ArrayList<>(Arrays.asList("1","5")),new ArrayList<>(Arrays.asList("2","6"))));
        Object q=null;if(withQuality){q=fresh(quality,new Class<?>[]{});put(quality,q,"resolution","720p");}
        put(video,v,"wantedQuality",q);
        return v;
    }
    private Object transport(String path)throws Exception{
        Object p=fresh(task,new Class<?>[]{});
        put(task,p,"r",731);put(task,p,"s","fixture-transport-other-id");
        put(task,p,"x",path);put(task,p,"y",3144001L);
        return p;
    }
    private Object map(Object v,Object p,String expectedPath)throws Exception{
        long before=System.currentTimeMillis();
        Object d=project.invoke(mapper,v,p);
        long after=System.currentTimeMillis();
        need(d!=null && d.getClass()==item,"original row type");
        need(Objects.equals(get(item,d,"id"),get(video,v,"nb")) &&
             Objects.equals(get(item,d,"collectionID"),get(video,v,"downloadCollectionID")) &&
             Integer.valueOf(p==null?0:731).equals(get(item,d,"downloadTaskId")) &&
             Integer.valueOf(p==null?0:3).equals(get(item,d,"sizeMB")) &&
             expectedPath.equals(get(item,d,"path")),"model/task/group/path fields");
        need("QA title".equals(get(item,d,"title")) &&
             (get(video,v,"wantedQuality")==null?"":"720p").equals(get(item,d,"qualityName")),
             "original cleaned title/quality metadata");
        String[][] fields={{"stars","stars"},{"kind","kind"},{"season","season"},
          {"imgObjUrl","imgMediumThumbObjUrl"},{"filmRating","filmRating"},{"tvShowRating","seriesRating"},
          {"episodeNumber","episodeNummer"},{"episodeFlag","episodeFlag"},{"special","isSpecial"},
          {"useParentImg","useParentImg"},{"parentSkipping","parentSkipping"},{"imgThumbObjUrl","imgThumbObjUrl"},
          {"rootEpisode","rootSeries"},{"hasIntroSkipping","hasIntroSkipping"}};
        for(String[] pair:fields)need(Objects.equals(get(item,d,pair[0]),get(video,v,pair[1])),"field "+pair[0]);
        Object originalSkip=get(video,v,"skippingDurations"), mappedSkip=get(item,d,"skippingDurations");
        need(mappedSkip!=null && mappedSkip.getClass()==skipDb &&
             Objects.equals(get(skipDb,mappedSkip,"start"),get(skip,originalSkip,"start")) &&
             Objects.equals(get(skipDb,mappedSkip,"end"),get(skip,originalSkip,"end")),"skip metadata");
        long stamp=Long.parseLong((String)get(item,d,"lastUpdated"));
        need(stamp>=Math.min(before,after) && stamp<=Math.max(before,after),"mapping timestamp");
        need(Integer.valueOf(4444).equals(get(video,v,"downloadTaskId")) &&
             (p==null || (Integer.valueOf(731).equals(get(task,p,"r")) &&
             "fixture-transport-other-id".equals(get(task,p,"s")) &&
             Long.valueOf(3144001L).equals(get(task,p,"y")))),"inputs not reconciled or rewritten");
        return d;
    }
    private void exercise(Context ctx)throws Exception{
        stage="original-types";
        need(Looper.myLooper()==Looper.getMainLooper(),"main thread");
        loader=ctx.getClassLoader();
        String m="com.shabakaty.cinemana.domain.models.local.",d="com.shabakaty.cinemana.data.db.downloads.";
        video=original(m+"VideoModel");quality=original(m+"Quality");skip=original(m+"SkippingDurations");
        item=original(d+"CinemanaDownloadItem");skipDb=original(d+"SkippingDurationsDB");task=original(P+"pw0");
        Class<?> companion=original(d+"CinemanaDownloadItem$a");
        mapper=get(item,null,"Companion");need(mapper.getClass()==companion,"exact original companion");
        project=method(companion,"a",video,task);
        stage="metadata-identity";
        Object root=model(0,"fixture-video-id",true),group=model(17,"fixture-video-id",true),
               absent=model(23,"fixture-no-transport",false);
        Object p=transport("/fixture/downloads/item.mp4");
        Object first=map(root,p,"item.mp4"), second=map(group,p,"item.mp4"), third=map(absent,null,"");
        need(first!=second && second!=third && first!=third,"new detached entities");
        need(Integer.valueOf(0).equals(get(video,root,"downloadCollectionID")) &&
             Integer.valueOf(17).equals(get(video,group,"downloadCollectionID")) &&
             Integer.valueOf(23).equals(get(video,absent,"downloadCollectionID")) &&
             "/fixture/downloads/item.mp4".equals(get(task,p,"x")),"input group and path unchanged");
        passed(stage,3);
        stage="path-projection";
        String[] paths={"/fixture/downloads/dir/item.mp4","/fixture/work/item.mp4",
            "/fixture/downloads/dir/downloads/item.mp4","/fixture/downloads/",
            "/fixture/Downloads/item.mp4",null};
        String[] expected={"dir/item.mp4","/fixture/work/item.mp4","dir/downloads/item.mp4","",
            "/fixture/Downloads/item.mp4",""};
        for(int i=0;i<paths.length;i++){
            Object pp=transport(paths[i]);
            map(group,pp,expected[i]);
            need(Objects.equals(paths[i],get(task,pp,"x")) &&
                 Integer.valueOf(17).equals(get(video,group,"downloadCollectionID")),"projection only");
        }
        passed(stage,paths.length);
        stage="local-parcel";
        Object c=get(item,null,"CREATOR");
        need(c instanceof android.os.Parcelable.Creator && c.getClass()==original(d+"CinemanaDownloadItem$b"),
             "original creator");
        for(Object source:new Object[]{first,second,third}){
            android.os.Parcel parcel=android.os.Parcel.obtain();
            try{
                ((android.os.Parcelable)source).writeToParcel(parcel,0);
                int bytes=parcel.dataSize();
                need(bytes>0 && parcel.dataPosition()==bytes,"local parcel bytes");
                parcel.setDataPosition(0);
                Object copy=((android.os.Parcelable.Creator<?>)c).createFromParcel(parcel);
                need(copy!=source && copy.getClass()==item && parcel.dataPosition()==bytes &&
                     parcel.dataAvail()==0,"exact local parcel consumption");
                int count=0;
                for(Field fld:item.getDeclaredFields()){
                    if(Modifier.isStatic(fld.getModifiers()))continue;
                    fld.setAccessible(true);
                    Object a=fld.get(source),b=fld.get(copy);
                    if("skippingDurations".equals(fld.getName())){
                        need(a!=b && a.getClass()==skipDb && b.getClass()==skipDb &&
                             Objects.equals(get(skipDb,a,"start"),get(skipDb,b,"start")) &&
                             Objects.equals(get(skipDb,a,"end"),get(skipDb,b,"end")),"parcel skip fields");
                    }else need(Objects.equals(a,b),"parcel field "+fld.getName());
                    count++;
                }
                need(count==23,"all original row instance fields");
            }finally{parcel.recycle();}
        }
        passed(stage,3);
        need(stages==3,"all stages");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            Context ctx=getTargetContext();
            need("com.cinemana.pro".equals(ctx.getPackageName()) &&
                 "com.cinemana.pro".equals(Application.getProcessName()) &&
                 "com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original process");
            need(Build.VERSION.SDK_INT==35 && "x86_64".equals(Build.SUPPORTED_ABIS[0]),"API35 ABI");
            offline(ctx,"before");
            AtomicReference<Throwable> err=new AtomicReference<>();
            runOnMainSync(()->{try{exercise(ctx);}catch(Throwable t){err.set(t);}});
            if(err.get()!=null)throw new AssertionError("fixture predicate",err.get());
            offline(ctx,"after");
            emit("CP_DOWNLOAD_METADATA_PASS stages=3 dispatch=false screen=false offline=before_after");
            out.putString("stream",report.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            Throwable cause=t;while(cause.getCause()!=null && cause.getCause()!=cause)cause=cause.getCause();
            emit("CP_DOWNLOAD_METADATA_FAIL stage="+stage+" type="+cause.getClass().getSimpleName());
            out.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,out);
        }
    }
}
