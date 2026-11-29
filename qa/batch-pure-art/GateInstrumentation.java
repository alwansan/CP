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

/** Only original pure methods and detached fixture instances. No screen, owner or dispatch. */
public final class GateInstrumentation extends Instrumentation {
    private static final String TAG="CPBatchPure", P="com.shabakaty.cinemana.ca1.";
    private final StringBuilder report=new StringBuilder("\n");
    private String stage="guard";
    private int stages=0;
    private ClassLoader loader;
    private Class<?> model,batch,episode,variant;
    private Method convert,choose,height,matches,order;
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
        emit("CP_BATCH_PURE_OFFLINE "+phase+" active=false internet=0 unknown=0");
    }
    private void passed(String name,int cases){
        stages++;emit("CP_BATCH_PURE_STAGE "+stages+" "+name+" cases="+cases);
    }
    private Object row(String id,String season,String number,String ar,String en)throws Exception{
        Object v=fresh(model,new Class<?>[0]);
        put(model,v,"nb",id);put(model,v,"season",season);put(model,v,"episodeNummer",number);
        put(model,v,"arTitle",ar);put(model,v,"enTitle",en);return v;
    }
    private void refs(List<?> actual,Object...want){
        need(actual.size()==want.length,"list size");
        for(int i=0;i<want.length;i++)need(actual.get(i)==want[i],"reference and order");
    }
    private String[] fields(Object o)throws Exception{
        return new String[]{(String)get(model,o,"nb"),(String)get(model,o,"season"),
            (String)get(model,o,"episodeNummer"),(String)get(model,o,"arTitle"),(String)get(model,o,"enTitle")};
    }
    private Object v(int h)throws Exception{
        Object x=fresh(variant,new Class<?>[0]);put(variant,x,"height",h);return x;
    }
    private void choice(List<?> vs,int cap,int want)throws Exception{
        need(((Integer)choose.invoke(null,vs,cap))==want,"native choice");
    }
    private void exercise(Context ctx)throws Exception{
        stage="original-types";need(Looper.myLooper()==Looper.getMainLooper(),"main thread");
        loader=ctx.getClassLoader();batch=original(P+"BatchDownload");
        episode=original(P+"BatchDownload$Episode");variant=original(P+"BatchDownload$Variant");
        model=original("com.shabakaty.cinemana.domain.models.local.VideoModel");
        Class<?> seasonVm=original(P+"Ui7$SeasonVm"), cached=original(P+"Ui7$CachedSeason");
        convert=method(batch,"episodeList",List.class);choose=method(batch,"choose",List.class,int.class);
        height=method(batch,"height",String.class);matches=method(batch,"matches",String.class,String.class);
        order=method(batch,"order",String.class,String.class);
        stage="cached-list-reference";
        Object a=row("qa-dupe","2","9","first","en-first");
        Object b=row("01","1","2","","english-fallback");
        Object c=row("1","1","02","arabic-priority","english-other");
        Object d=row("","1","1","empty-id","en-empty");
        Object e=row("qa-dupe","1","3","latest","en-latest");
        Object f=row("qa-early","0","7","early","en-early");
        Object g=row(" ","3","1","space-id","en-space");
        Object h=row(null,"1","0","null-id","en-null");
        List<Object> input=new ArrayList<>(Arrays.asList(a,b,c,d,e,f,g,h));
        String[][] originalFields=new String[input.size()][];
        for(int i=0;i<input.size();i++)originalFields[i]=fields(input.get(i));
        Object vm=fresh(seasonVm,new Class<?>[]{List.class},input);
        Object cache=get(seasonVm,vm,"v");
        need(cache.getClass()==cached && method(cached,"a").invoke(cache)==input,"cached exact list reference");
        passed(stage,1);
        stage="episode-dedup-sort";
        List<?> output=(List<?>)convert.invoke(null,input);
        need(output!=input && output.size()==5,"new exact list");
        Object[] want={f,b,c,e,g};
        for(int i=0;i<want.length;i++){
            Object x=output.get(i);need(x.getClass()==episode,"original episode class");
            need(get(episode,x,"brief")==want[i],"last exact duplicate, stable sorted aliases");
            String[] vals=fields(want[i]);
            need(Objects.equals(get(episode,x,"id"),vals[0]) &&
                Objects.equals(get(episode,x,"season"),vals[1]) &&
                Objects.equals(get(episode,x,"number"),vals[2]),"exact scalar identity");
            need(Objects.equals(get(episode,x,"title"),vals[3].isEmpty()?vals[4]:vals[3]),"original title priority");
        }
        refs(input,a,b,c,d,e,f,g,h);
        for(int i=0;i<input.size();i++)need(Arrays.equals(originalFields[i],fields(input.get(i))),"input unmodified");
        need(((List<?>)convert.invoke(null,Collections.emptyList())).isEmpty(),"empty input");
        passed(stage,6);
        stage="episode-defaults";
        for(Object x:output){
            need(Boolean.TRUE.equals(get(episode,x,"loading")) && Integer.valueOf(-1).equals(get(episode,x,"manual")) &&
                 ((List<?>)get(episode,x,"variants")).isEmpty(),"unresolved default");
            for(String name:new String[]{"selected","submitted","queued","existing"})need(Boolean.FALSE.equals(get(episode,x,name)),"not admitted");
            need(get(episode,x,"error")==null && get(episode,x,"model")==null && get(episode,x,"job")==null,"no job");
        }
        passed(stage,5);
        stage="height-parser";
        String[] labels={" 4K ","8k","1920x1080","1280\u00d7720","720p","unknown"};
        int[] heights={2160,4320,1080,720,720,0};
        for(int i=0;i<labels.length;i++)need(((Integer)height.invoke(null,labels[i]))==heights[i],"original height parse");
        passed(stage,labels.length);
        stage="quality-choice";
        Object x0=v(1080),x1=v(0),x2=v(720),x3=v(360),x4=v(720),x5=v(-1);
        List<Object> vs=new ArrayList<>(Arrays.asList(x0,x1,x2,x3,x4,x5));
        choice(vs,1080,0);choice(vs,900,2);choice(vs,720,2);choice(vs,500,3);
        choice(vs,200,3);choice(vs,0,3);choice(vs,Integer.MAX_VALUE,0);
        choice(Arrays.asList(x1,x5),720,-1);choice(Collections.emptyList(),720,-1);
        refs(vs,x0,x1,x2,x3,x4,x5);
        int[] vh={1080,0,720,360,720,-1};
        for(int i=0;i<vs.size();i++)need(Integer.valueOf(vh[i]).equals(get(variant,vs.get(i),"height")) &&
            get(variant,vs.get(i),"url")==null && get(variant,vs.get(i),"quality")==null &&
            Long.valueOf(-1).equals(get(variant,vs.get(i),"size")),"unchanged detached variant");
        passed(stage,9);
        stage="query-exact";
        need((Boolean)matches.invoke(null,"02","\u0662"),"arabic numeric alias");
        need((Boolean)matches.invoke(null,"2","\u06f2"),"persian numeric alias");
        need(!(Boolean)matches.invoke(null,"12","2"),"no substring");
        need(!(Boolean)matches.invoke(null,"x","x"),"invalid rejected");
        need((Boolean)matches.invoke(null,"x",""),"empty query");
        passed(stage,5);
        stage="mixed-order-cycle";
        need(((Integer)order.invoke(null,"01","1"))==0,"numeric alias comparator");
        need(((Integer)order.invoke(null,"2","10"))<0 && ((Integer)order.invoke(null,"10","1x"))<0 &&
            ((Integer)order.invoke(null,"1x","2"))<0,"mixed numeric lexical nontransitive example");
        passed(stage,4);
        need(stages==7,"all stages");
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
            emit("CP_BATCH_PURE_PASS stages=7 dispatch=false screen=false offline=before_after");
            out.putString("stream",report.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            Throwable cause=t;while(cause.getCause()!=null && cause.getCause()!=cause)cause=cause.getCause();
            emit("CP_BATCH_PURE_FAIL stage="+stage+" type="+cause.getClass().getSimpleName());
            out.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,out);
        }
    }
}
