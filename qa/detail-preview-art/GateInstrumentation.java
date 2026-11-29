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

/** Actual original adapter DEX on ART, with detached disposable models only. */
public final class GateInstrumentation extends Instrumentation {
    private static final String TAG="CPPreviewArt";
    private static final String P="com.shabakaty.downloader.";
    private final StringBuilder report=new StringBuilder("\n");
    private String stage="guard";
    private int stages=0,actions=0;
    private ClassLoader loader;
    private Class<?> model,adapter,base,stateType,enhance;
    private Field rows,selected,query,stored,updating;
    private Method submit,refresh,count,id,identity,content,stable;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void need(boolean ok,String invariant){if(!ok)throw new AssertionError(invariant);}
    private void emit(String s){report.append(s).append('\n');Log.i(TAG,s);}
    private Class<?> original(String name)throws Exception {
        Class<?> c=Class.forName(name,false,loader);
        need(c.getClassLoader()==loader,"exact original classloader");
        return c;
    }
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
        emit("CP_DETAIL_ART_OFFLINE "+phase+" active=false internet=0 unknown=0");
    }
    private Object row(String nb,String episode,String title)throws Exception{
        Object v=model.getConstructor().newInstance();
        model.getField("nb").set(v,nb);model.getField("episodeNummer").set(v,episode);
        model.getField("title").set(v,title);model.getField("season").set(v,"1");
        model.getField("status").set(v,null);model.getField("isDownloading").setBoolean(v,false);
        return v;
    }
    private List<?> list(Field f,Object target)throws Exception{return (List<?>)f.get(target);}
    private void same(List<?> actual,Object...expected){
        need(actual!=null && actual.size()==expected.length,"size");
        for(int i=0;i<expected.length;i++)need(actual.get(i)==expected[i],"reference/order");
    }
    private void observe(String name,Object a,Object state,long[] ids,Object...expected)throws Exception{
        stage=name;
        same(list(rows,a),expected);
        need(((Integer)count.invoke(a))==expected.length,"item count");
        need(ids.length==expected.length,"test expected ids");
        for(int i=0;i<ids.length;i++)need(((Long)id.invoke(a,i))==ids[i],"actual stable id");
        need("930001".equals(selected.get(a)),"selection preserved");
        need(!updating.getBoolean(state),"updating retired");
        stages++;
        emit("CP_DETAIL_ART_STAGE "+stages+" "+name+" rows="+expected.length+" exact_order=true selection=unchanged");
    }
    private void filter(Object a,Object state,String value)throws Exception{
        query.set(state,value); // ONLY detached fixture adapter's own in-memory search state.
        refresh.invoke(null,a,state); // existing original Enhancements.update -> ej.e
    }
    @SuppressWarnings("unchecked")
    private void exercise(Context ctx)throws Exception{
        need(Looper.myLooper()==Looper.getMainLooper(),"main thread");
        stage="original-types";loader=ctx.getClassLoader();
        model=original("com.shabakaty.cinemana.domain.models.local.VideoModel");
        adapter=original(P+"d41");base=original(P+"ej");Class<?> listener=original(P+"c41");
        enhance=original("com.shabakaty.cinemana.ca1.Enhancements");
        stateType=original("com.shabakaty.cinemana.ca1.Enhancements$State");
        need(adapter.getSuperclass()==base,"adapter superclass");
        rows=base.getField("a");selected=adapter.getField("e");
        submit=base.getMethod("e",List.class);count=base.getMethod("getItemCount");
        id=base.getMethod("getItemId",int.class);identity=adapter.getMethod("f",Object.class,Object.class);
        content=adapter.getMethod("g",Object.class,Object.class);
        stable=adapter.getMethod("h",Object.class,int.class);
        Field statesField=enhance.getDeclaredField("STATES");statesField.setAccessible(true);
        Map<Object,Object> states=(Map<Object,Object>)statesField.get(null);
        query=stateType.getDeclaredField("query");query.setAccessible(true);
        stored=stateType.getDeclaredField("base");stored.setAccessible(true);
        updating=stateType.getDeclaredField("updating");updating.setAccessible(true);
        refresh=enhance.getDeclaredMethod("update",Object.class,stateType);refresh.setAccessible(true);
        Object reject=Proxy.newProxyInstance(loader,new Class<?>[]{listener},(p,m,args)->{
            actions++;throw new AssertionError("unexpected action dispatch");
        });
        stage="create-detached-adapter";
        Object a=adapter.getConstructor(listener,String.class).newInstance(reject,"930001");
        Object state=states.get(a);
        need(state!=null && state.getClass()==stateType,"own state created by original constructor");
        try{
            need("".equals(query.get(state)),"initial query");
            need((Boolean)adapter.getMethod("hasStableIds").invoke(a),"native stable ids enabled");
            need(adapter.getField("f").get(a)==null,"detached adapter no attached scope");
            observe("initial-empty",a,state,new long[0]);
            same(list(stored,state));
            Object one=row("930003","3","third");
            Object two=row("qa-episode-raw","02","second-a");
            Object three=row("930001","\u0662","second-b");
            Object four=row("930004","10","tenth");
            Object five=row("930005","x","non-numeric");
            List<Object> input=new ArrayList<>(Arrays.asList(one,two,three,four,five));
            stage="base";
            submit.invoke(a,input);
            observe("base",a,state,new long[]{930003,1,930001,930004,930005},one,two,three,four,five);
            same(input,one,two,three,four,five);same(list(stored,state),one,two,three,four,five);
            need(rows.get(a)!=input && stored.get(state)!=input,"original list copies");
            stage="arabic-query";
            filter(a,state,"\u0662");
            observe("arabic-query",a,state,new long[]{0,930001},two,three);
            same(list(stored,state),one,two,three,four,five);
            stage="ascii-query";
            filter(a,state,"2");
            observe("ascii-query",a,state,new long[]{0,930001},two,three);
            stage="invalid-query";
            filter(a,state,"x");
            observe("invalid-query",a,state,new long[0]);
            same(list(stored,state),one,two,three,four,five);
            stage="clear";
            filter(a,state,"");
            observe("clear",a,state,new long[]{930003,1,930001,930004,930005},one,two,three,four,five);
            stage="active-query";
            filter(a,state,"02");
            observe("active-query",a,state,new long[]{0,930001},two,three);
            Object latest=row("930001","2","latest-second");
            Object newRow=row("930007","02","new-second");
            List<Object> replacement=new ArrayList<>(Arrays.asList(four,latest,newRow));
            stage="replacement-filtered";
            submit.invoke(a,replacement);
            observe("replacement-filtered",a,state,new long[]{930001,930007},latest,newRow);
            same(replacement,four,latest,newRow);same(list(stored,state),four,latest,newRow);
            stage="replacement-clear";
            filter(a,state,"");
            observe("replacement-clear",a,state,new long[]{930004,930001,930007},four,latest,newRow);
            stage="native-id-and-content";
            Object alias1=row("01","1","a"),alias2=row("1","1","b");
            need(!(Boolean)identity.invoke(a,alias1,alias2),"distinct exact identity");
            need((Long)stable.invoke(a,alias1,0)==1L && (Long)stable.invoke(a,alias2,1)==1L,"numeric alias collision");
            need((Long)stable.invoke(a,two,1)==1L,"position fallback collision");
            need((Boolean)identity.invoke(a,three,latest),"same exact nb");
            Object titleOnly=row("930001","\u0662","different-title");
            need((Boolean)identity.invoke(a,three,titleOnly),"same exact nb for title-only case");
            need((Boolean)content.invoke(a,three,titleOnly),"native ignores title-only difference");
            model.getField("isDownloading").setBoolean(titleOnly,true);
            need(!(Boolean)content.invoke(a,three,titleOnly),"native download-state change");
            model.getField("isDownloading").setBoolean(titleOnly,false);
            emit("CP_DETAIL_ART_IDENTITY exact_nb=true alias_collision=true fallback_collision=true title_only_equal=true download_change=true");
            need(actions==0 && stages==9 && adapter.getField("f").get(a)==null,"no actions or attached scope");
        }finally{
            String prior=stage;
            stage="fixture-cleanup";
            synchronized(states){
                need(states.get(a)==state,"exact fixture state");
                states.remove(a);need(!states.containsKey(a),"fixture state removed");
            }
            stage=prior;
        }
        emit("CP_DETAIL_ART_CLEANUP detached=true actions=0 exact_fixture_state_removed=true");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            Context ctx=getTargetContext();
            need("com.cinemana.pro".equals(ctx.getPackageName()) &&
                 "com.cinemana.pro".equals(Application.getProcessName()) &&
                 "com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"target original process");
            need(Build.VERSION.SDK_INT==35 && "x86_64".equals(Build.SUPPORTED_ABIS[0]),"API35 ABI");
            offline(ctx,"before");
            AtomicReference<Throwable> error=new AtomicReference<>();
            runOnMainSync(()->{try{exercise(ctx);}catch(Throwable t){error.set(t);}});
            if(error.get()!=null)throw new AssertionError("fixture predicate",error.get());
            offline(ctx,"after");
            emit("CP_DETAIL_ART_PASS stages=9 identity=verified actions=0 cleanup=verified offline=before_after");
            out.putString("stream",report.toString());finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            Throwable cause=t;while(cause.getCause()!=null && cause.getCause()!=cause)cause=cause.getCause();
            emit("CP_DETAIL_ART_FAIL stage="+stage+" type="+cause.getClass().getSimpleName());
            out.putString("stream",report.toString());finish(Activity.RESULT_CANCELED,out);
        }
    }
}
