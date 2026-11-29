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

/** Original argument wrapper, computed path string and detached listener registration only. */
public final class GateInstrumentation extends Instrumentation {
    private static final String TAG="CPBatchHandoff", P="com.shabakaty.downloader.";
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
        emit("CP_BATCH_HANDOFF_OFFLINE "+phase+" active=false internet=0 unknown=0");
    }
    private void passed(String name,int cases){
        stages++;emit("CP_BATCH_HANDOFF_STAGE "+stages+" "+name+" cases="+cases);
    }
    private void exercise(Context ctx)throws Exception{
        stage="original-types";
        need(Looper.myLooper()==Looper.getMainLooper(),"main thread");
        loader=ctx.getClassLoader();
        Class<?> managerInterface=original(P+"i44"), wrapper=original(P+"i44$a");
        Class<?> listener=original(P+"tm1"), defaultListener=original(P+"i44$a$a");
        Class<?> unit=original(P+"qv4");
        need(managerInterface.isInterface() && listener.isInterface(),"detached interface types");
        final List<Object[]> received=new ArrayList<>();
        final int[] listenerCalls={0},taskCalls={0};
        Object receiver=Proxy.newProxyInstance(loader,new Class<?>[]{managerInterface},(p,m,args)->{
            need("c".equals(m.getName()) && m.getDeclaringClass()==managerInterface &&
                 m.getReturnType()==Void.TYPE && args!=null && args.length==6,"only detached interface c");
            received.add(args.clone());return null;
        });
        Object sentinel=Proxy.newProxyInstance(loader,new Class<?>[]{listener},(p,m,args)->{
            listenerCalls[0]++;throw new AssertionError("listener must not execute");
        });
        Method dispatch=method(wrapper,"a",managerInterface,String.class,String.class,String.class,String.class,
                               String.class,listener,int.class,Object.class);
        String url=new String("fixture-url-token"),title=new String("fixture-title-token"),
               thumb=new String("fixture-thumb-token"),path=new String("fixture-path-token"),
               external=new String("fixture-external-token");
        stage="wrapper-null-path";
        int[] masks={0,2,4,8,12,32,46};
        for(int mask:masks){
            int before=received.size();
            need(dispatch.invoke(null,receiver,url,title,thumb,path,external,sentinel,mask,null)==null,"void wrapper");
            need(received.size()==before+1,"one detached interface call");
            Object[] a=received.get(before);
            need(a[0]==url && a[1]==((mask&2)==0?title:null) &&
                 a[2]==((mask&4)==0?thumb:null) && a[3]==null && a[4]==external,"argument identity and null path");
            need(a[5]==((mask&32)==0?sentinel:get(defaultListener,null,"r")),"original/default listener reference");
        }
        need(listenerCalls[0]==0 && received.size()==masks.length,"no listener invocation");
        passed(stage,masks.length);

        stage="computed-path-string";
        Class<?> appType=original("com.shabakaty.cinemana.CinemanaApplication");
        Class<?> creator=original(P+"cu"),creatorInterface=original(P+"wa3");
        need(creatorInterface.isAssignableFrom(creator),"original PathCreator interface");
        // Detached original synthetic creator: create(String) does not read its stored application field.
        // Environment is read only for its root string. No file construction beyond the OS File
        // returned by getExternalStorageDirectory, no mkdir/exists/write, no actual z24.b access.
        Object localCreator=fresh(creator,new Class<?>[]{appType},(Object)null);
        Method create=method(creator,"create",String.class);
        String root=android.os.Environment.getExternalStorageDirectory().getAbsolutePath()+"/Cinemana/work/";
        need((root+"QA Title").equals(create.invoke(localCreator," QA Title ")),"trim title");
        need((root+"a_b_c_d_e_f_g_h_i").equals(create.invoke(localCreator,"a/b\\c:d?e*f|g<h>i")),"sanitize title");
        char[] chars=new char[181];Arrays.fill(chars,'x');
        String longTitle=new String(chars);
        need((root+longTitle.substring(0,180)).equals(create.invoke(localCreator,longTitle)),"180 character cap");
        for(String empty:new String[]{null,""," \t "}){
            Object result=create.invoke(localCreator,(Object)empty);
            need(result instanceof String && ((String)result).startsWith(root) &&
                 ((String)result).substring(root.length()).matches("[0-9a-f]{32}"),"fallback basename shape");
        }
        passed(stage,6);

        stage="detached-listener-registration";
        Class<?> task=original("com.liulishuo.filedownloader.BaseDownloadTask");
        Class<?> composer=original(P+"a90"), dy0=original(P+"dy0"),mv0=original(P+"mv0"),
                 kv0=original(P+"kv0"),lv0=original(P+"lv0");
        Class<?> scope=original("com.shabakaty.cinemana.utils.download.DownloadActionsHandlerScope");
        need(task.isInterface() && dy0.isAssignableFrom(composer),"detached composer types");
        Object taskProxy=Proxy.newProxyInstance(loader,new Class<?>[]{task},(p,m,args)->{
            taskCalls[0]++;throw new AssertionError("task method must not execute");
        });
        Object detached=fresh(composer,new Class<?>[]{task,String.class,String.class,String.class,String.class,
                              boolean.class,boolean.class},taskProxy,url,title,thumb,external,false,false);
        Object registration=fresh(mv0,new Class<?>[]{scope},(Object)null);
        Method register=method(mv0,"invoke",Object.class);
        String[] unchanged={"h","i","j","l","n"};
        Object[] before=new Object[unchanged.length];
        for(int i=0;i<before.length;i++){before[i]=get(composer,detached,unchanged[i]);need(before[i]!=null,"default callback");}
        Object prevM=get(composer,detached,"m"),prevK=get(composer,detached,"k");
        for(int n=0;n<2;n++){
            need(register.invoke(registration,detached)==get(unit,null,"a"),"registration Unit only");
            Object m=get(composer,detached,"m"),k=get(composer,detached,"k");
            need(m!=prevM && k!=prevK && m.getClass()==kv0 && k.getClass()==lv0,"two exact registered callback classes");
            need(get(kv0,m,"r")==null && get(lv0,k,"r")==null,"detached null scope");
            for(int i=0;i<before.length;i++)need(get(composer,detached,unchanged[i])==before[i],"other callbacks untouched");
            need(get(composer,detached,"a")==taskProxy && get(composer,detached,"b")==url &&
                 get(composer,detached,"c")==title && get(composer,detached,"d")==thumb &&
                 get(composer,detached,"e")==external && Boolean.FALSE.equals(get(composer,detached,"f")) &&
                 Boolean.FALSE.equals(get(composer,detached,"g")),"unchanged detached task/identity");
            prevM=m;prevK=k;
        }
        need(taskCalls[0]==0 && listenerCalls[0]==0,"no task or listener execution");
        passed(stage,2);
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
            emit("CP_BATCH_HANDOFF_PASS stages=3 dispatch=false screen=false offline=before_after");
            out.putString("stream",report.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            Throwable cause=t;while(cause.getCause()!=null && cause.getCause()!=cause)cause=cause.getCause();
            emit("CP_BATCH_HANDOFF_FAIL stage="+stage+" type="+cause.getClass().getSimpleName());
            out.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,out);
        }
    }
}
