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

/** Detached original collection projections, selection captures and observer adapter only. */
public final class GateInstrumentation extends Instrumentation {
    private static final String TAG="CPCollectionObserver", P="com.shabakaty.downloader.";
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
        emit("CP_COLLECTION_OBSERVER_OFFLINE "+phase+" active=false internet=0 unknown=0");
    }
    private void passed(String name,int cases){
        stages++;emit("CP_COLLECTION_OBSERVER_STAGE "+stages+" "+name+" cases="+cases);
    }
    private void exercise(Context ctx)throws Exception{
        stage="original-types";
        need(Looper.myLooper()==Looper.getMainLooper(),"main thread");
        loader=ctx.getClassLoader();
        Class<?> group=original(P+"gz0"), relation=original(P+"d50"), dao=original(P+"jw0"),
                 use=original(P+"qx0"), mapper=original(P+"sx0"), continuation=original(P+"ud0"),
                 unit=original(P+"qv4"), display=original(P+"hw0");
        Class<?> item=original("com.shabakaty.cinemana.data.db.downloads.CinemanaDownloadItem");
        Object u=get(unit,null,"a");
        List<Object> initA=new ArrayList<>(),initB=new ArrayList<>();
        Object a=fresh(group,new Class<?>[]{int.class,String.class,String.class,List.class},17,"duplicate","",initA);
        Object b=fresh(group,new Class<?>[]{int.class,String.class,String.class,List.class},23,"duplicate","",initB);
        Object i1=fresh(item,new Class<?>[]{}),i2=fresh(item,new Class<?>[]{});
        put(item,i1,"id","fixture-one");put(item,i2,"id","fixture-two");
        put(item,i1,"path","fixture-path-one");put(item,i2,"path","fixture-path-two");
        put(item,i1,"collectionID",0);put(item,i2,"collectionID",0);
        List<Object> membersA=new ArrayList<>(Arrays.asList(i1)),membersB=new ArrayList<>(Arrays.asList(i2));
        Object ra=fresh(relation,new Class<?>[]{group,List.class},a,membersA);
        Object rb=fresh(relation,new Class<?>[]{group,List.class},b,membersB);
        List<Object> rows=Arrays.asList(rb,ra);
        need(dao.isInterface(),"original DAO interface");
        final AtomicReference<List<?>> response=new AtomicReference<>();
        final int[] calls={0};
        Object proxy=Proxy.newProxyInstance(loader,new Class<?>[]{dao},(p,m,args)->{
            need("J".equals(m.getName()) && m.getDeclaringClass()==dao &&
                 m.getReturnType()==List.class && (args==null || args.length==0),"only detached J");
            calls[0]++;return response.get();
        });
        Object uc=fresh(use,new Class<?>[]{dao,Context.class},proxy,ctx);
        Method project=method(mapper,"t",Object.class);
        stage="collection-list-projection";
        Object x=project.invoke(fresh(mapper,new Class<?>[]{use,continuation},uc,null),u);
        need(x==null && calls[0]==1,"null DAO result");
        response.set(Collections.emptyList());
        x=project.invoke(fresh(mapper,new Class<?>[]{use,continuation},uc,null),u);
        need(x instanceof List && ((List<?>)x).isEmpty() && calls[0]==2,"empty DAO result");
        response.set(rows);
        x=project.invoke(fresh(mapper,new Class<?>[]{use,continuation},uc,null),u);
        need(x instanceof List && ((List<?>)x).size()==2 && ((List<?>)x).get(0)==b &&
             ((List<?>)x).get(1)==a && calls[0]==3,"original group refs and order");
        need(get(group,a,"u")==initA && get(group,b,"u")==initB &&
             get(relation,ra,"b")==membersA && get(relation,rb,"b")==membersB,"projection does not attach members");
        passed(stage,3);
        stage="relation-display-projection";
        Object hw=fresh(display,new Class<?>[]{});Method apply=method(display,"apply",Object.class);
        x=apply.invoke(hw,(Object)null);need(x instanceof List && ((List<?>)x).isEmpty(),"null display result");
        x=apply.invoke(hw,Collections.emptyList());need(x instanceof List && ((List<?>)x).isEmpty(),"empty display result");
        x=apply.invoke(hw,rows);need(x instanceof List && ((List<?>)x).size()==2 &&
             ((List<?>)x).get(0)==b && ((List<?>)x).get(1)==a,"display exact refs and order");
        need(get(group,a,"u")==membersA && get(group,b,"u")==membersB && calls[0]==3,"attach fixture relations only");
        passed(stage,3);
        stage="selection-capture";
        Class<?> fragment=original(P+"bx0"), action=original(P+"dx0"), row=original(P+"pl4"), fn=original(P+"rm1");
        Object prev=null;
        for(Object g:new Object[]{b,a}){
            Object cb=fresh(action,new Class<?>[]{fragment,item,group},null,i1,g);
            Object entry=fresh(row,new Class<?>[]{android.graphics.drawable.Drawable.class,String.class,fn,String.class,boolean.class},
                               null,get(group,g,"s"),cb,"",false);
            need(cb!=prev && get(action,cb,"r")==null && get(action,cb,"s")==i1 && get(action,cb,"t")==g,"detached bound selection");
            need("duplicate".equals(get(row,entry,"b")) && get(row,entry,"c")==cb &&
                 "".equals(get(row,entry,"d")) && Boolean.FALSE.equals(get(row,entry,"e")),"same label distinct captured identity");
            need(Integer.valueOf(g==b?23:17).equals(get(group,g,"r")),"logical group id");
            prev=cb;
        }
        // Do not invoke either dx0, instantiate a fragment, or call an actual DAO.
        passed(stage,2);
        stage="observer-forwarding";
        Class<?> listener=original(P+"gq1"), adapter=original(P+"ey0$a"), pw=original(P+"pw0");
        need(listener.isInterface(),"observer interface");
        List<Object> received=new ArrayList<>();
        Object receiver=Proxy.newProxyInstance(loader,new Class<?>[]{listener},(p,m,args)->{
            need("q0".equals(m.getName()) && m.getDeclaringClass()==listener && m.getReturnType()==Void.TYPE &&
                 args!=null && args.length==1,"only detached q0");
            received.add(args[0]);return null;
        });
        Object observer=fresh(adapter,new Class<?>[]{listener},receiver);Method forward=method(adapter,"invoke",Object.class);
        Object first=fresh(pw,new Class<?>[]{}),second=fresh(pw,new Class<?>[]{});
        put(pw,first,"s","fixture-observed-one");put(pw,second,"s","fixture-observed-two");
        for(Object event:new Object[]{first,second}){
            int n=received.size();need(forward.invoke(observer,event)==u && received.size()==n+1 &&
                 received.get(n)==event,"one exact detached observer delivery");
        }
        need(calls[0]==3 && received.size()==2 && Integer.valueOf(0).equals(get(item,i1,"collectionID")) &&
             Integer.valueOf(0).equals(get(item,i2,"collectionID")) &&
             "fixture-path-one".equals(get(item,i1,"path")) && "fixture-path-two".equals(get(item,i2,"path")) &&
             "fixture-one".equals(get(item,i1,"id")) && "fixture-two".equals(get(item,i2,"id")),"no membership/path/identity mutation");
        passed(stage,2);
        need(stages==4,"all stages");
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
            emit("CP_COLLECTION_OBSERVER_PASS stages=4 dispatch=false screen=false offline=before_after");
            out.putString("stream",report.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            Throwable cause=t;while(cause.getCause()!=null && cause.getCause()!=cause)cause=cause.getCause();
            emit("CP_COLLECTION_OBSERVER_FAIL stage="+stage+" type="+cause.getClass().getSimpleName());
            out.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,out);
        }
    }
}
