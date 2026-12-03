package cpdl.artprobe;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import dalvik.system.DexClassLoader;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Isolated, offline test of the exact signed release APK's classes.
 * No target app install/start, account, server or download. */
public final class Probe extends Instrumentation {
    public static final class ScreenActivity extends Activity {}
    public static final class Item {
        public final String kind = "series", enTitle = "CP-DL synthetic fixture";
    }
    public static final class Vm {
        public final Cache v = new Cache();
    }
    public static final class Cache {
        public List<Object> a() { return Collections.emptyList(); }
    }
    private boolean verifyHome;
    interface Checked { void run() throws Throwable; }
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        verifyHome = args != null && "true".equals(args.getString("verify_home"));
        start();
    }
    private void main(Checked action) throws Throwable {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try { action.run(); } catch (Throwable t) { failure.set(t); }
        });
        if (failure.get() != null) throw failure.get();
    }
    private static void require(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name); f.setAccessible(true); return f;
    }
    private static Method method(Class<?> c, String name) throws Exception {
        Method m = c.getDeclaredMethod(name); m.setAccessible(true); return m;
    }
    private void awaitRefresh(Object screen, Field posted) throws Throwable {
        long until = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < until) {
            final boolean[] pending = new boolean[1];
            main(() -> pending[0] = posted.getBoolean(screen));
            if (!pending[0]) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("refresh callback did not complete");
    }
    private void verifyHomeSections(ClassLoader loader) throws Throwable {
        Class<?> adapterType = Class.forName("com.shabakaty.downloader.yt1", true, loader);
        Class<?> callbacks = Class.forName("com.shabakaty.downloader.vt1", false, loader);
        Class<?> differ = Class.forName("com.shabakaty.cinemana.ca1.NuvioHomeDiff", true, loader);
        Method submit = differ.getMethod("submit", adapterType, List.class);
        Field rows = field(adapterType, "c");
        String prefix = "com.shabakaty.cinemana.ui.home_fragment.HomeItem$";
        Object slider = Class.forName(prefix + "Slider", true, loader).getConstructor().newInstance();
        Object movies = Class.forName(prefix + "Horizontal$FeaturedMovies", true, loader).getConstructor().newInstance();
        Object series = Class.forName(prefix + "Horizontal$FeaturedTvShows", true, loader).getConstructor().newInstance();
        List<Object> first = Arrays.asList(slider, movies);
        List<Object> expected = Arrays.asList(slider, series, movies);
        Object[] adapter = new Object[1];
        main(() -> {
            adapter[0] = adapterType.getConstructor(callbacks).newInstance(new Object[]{null});
            submit.invoke(null, adapter[0], first);
            require(first.equals(rows.get(adapter[0])), "first Home section list did not apply");
            submit.invoke(null, adapter[0], Arrays.asList(slider, movies, series));
            submit.invoke(null, adapter[0], expected);
            require(first.equals(rows.get(adapter[0])), "populated Home diff applied inline");
        });
        long deadline = SystemClock.uptimeMillis() + 8000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] settled = new boolean[1];
            main(() -> settled[0] = expected.equals(rows.get(adapter[0])));
            if (settled[0]) {
                main(() -> {
                    submit.invoke(null, adapter[0], Collections.emptyList());
                    require(((List<?>) rows.get(adapter[0])).isEmpty(), "empty Home list did not clear");
                });
                return;
            }
            SystemClock.sleep(50);
        }
        throw new AssertionError("latest Home section generation was not committed");
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context ctx = getTargetContext();
            File apk = new File(ctx.getCodeCacheDir(), "candidate.apk");
            if (apk.exists() && !apk.delete()) throw new IOException("stale candidate");
            try (InputStream in = ctx.getAssets().open("candidate.apk");
                 FileOutputStream out = new FileOutputStream(apk)) {
                // Android 14+ requires dynamically loaded DEX files to be read-only.
                require(apk.setReadOnly(), "candidate must be read-only");
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
            ClassLoader cl = new DexClassLoader(apk.getPath(), ctx.getCodeCacheDir().getPath(), null, ctx.getClassLoader());
            if (verifyHome) {
                verifyHomeSections(cl);
                result.putString("home_sections", "CP_HOME_SECTION_DIFF_PASS");
            }
            int classes = 0;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(ctx.getAssets().open("family.txt")))) {
                String name;
                while ((name = reader.readLine()) != null) {
                    Class<?> c = Class.forName(name, false, cl);
                    require(c.getClassLoader() == cl, "wrong class loader: " + name);
                    c.getDeclaredMethods();
                    c.getDeclaredConstructors();
                    classes++;
                }
            }
            require(classes >= 20, "incomplete BatchDownload inventory");
            // Verify the changed backend classes in the exact signed candidate DEX.
            for (String name : new String[]{
                "com.shabakaty.cinemana.features.MkvExporter",
                "com.shabakaty.cinemana.features.MkvReconciler",
                "com.shabakaty.cinemana.features.MkvReconciler$Token",
                "com.shabakaty.cinemana.ca1.Lease115",
                "com.shabakaty.cinemana.local.MuxSlotsDL",
                "com.shabakaty.cinemana.local.TokenWorkDL"
            }) {
                Class<?> checked=Class.forName(name,false,cl);
                require(checked.getClassLoader()==cl,"wrong backend loader "+name);
                checked.getDeclaredMethods(); checked.getDeclaredConstructors();
            }
            Class<?> slots=Class.forName("com.shabakaty.cinemana.local.MuxSlotsDL",true,cl);
            Method take=slots.getMethod("acquire",File.class), give=slots.getMethod("release");
            File slotDir=new File(ctx.getFilesDir(),"synthetic-slots");
            take.invoke(null,slotDir);
            give.invoke(null);
            take.invoke(null,slotDir);
            give.invoke(null);
            Class<?> leases=Class.forName("com.shabakaty.cinemana.ca1.Lease115",true,cl);
            Method claim=leases.getDeclaredMethod("acquire",File.class,String.class);
            claim.setAccessible(true);
            File leaseDir=new File(ctx.getFilesDir(),"synthetic-source-leases");
            Object first=claim.invoke(null,leaseDir,"synthetic.mp4");
            require(first!=null,"initial source lease missing");
            Method closeLease=first.getClass().getDeclaredMethod("close");
            closeLease.setAccessible(true);
            try {
                require(claim.invoke(null,leaseDir,"synthetic.mp4")==null,"duplicate source lease accepted");
                Object second=claim.invoke(null,leaseDir,"different.mp4");
                require(second!=null,"distinct source lease rejected");
                closeLease.invoke(second);
            } finally { closeLease.invoke(first); }
            Object again=claim.invoke(null,leaseDir,"synthetic.mp4");
            require(again!=null,"source lease did not recycle"); closeLease.invoke(again);
            Class<?> c = Class.forName("com.shabakaty.cinemana.ca1.BatchDownload$Screen", true, cl);
            Constructor<?> ctor = c.getDeclaredConstructor(Object.class,Object.class,Object.class,Object.class,Context.class);
            ctor.setAccessible(true);
            Field posted = field(c,"refreshPosted"), busy = field(c,"busy"), closed = field(c,"closed");
            Method show = method(c,"show"), refresh = method(c,"laterRefresh");
            Intent launch = new Intent(ctx, ScreenActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity = startActivitySync(launch);
            try {
                for (int attempt = 0; attempt < 2; attempt++) {
                    final Object[] holder = new Object[1];
                    main(() -> {
                        Object s = ctor.newInstance(new Object(),new Vm(),new Object(),new Item(),activity);
                        holder[0] = s;
                        show.invoke(s);
                        Dialog d = (Dialog)field(c,"dialog").get(s);
                        require(d.isShowing(), "batch dialog not visible");
                        for (String name : new String[]{"start","closeButton","allButton","qualityButton","failedButton"}) {
                            Button b = (Button)field(c,name).get(s);
                            require(b != null && b.hasOnClickListeners(), "missing button callback: "+name);
                        }
                    });
                    Object s = holder[0];
                    try {
                        awaitRefresh(s,posted);
                        for (boolean active : new boolean[]{false,true}) {
                            main(() -> {
                                busy.setBoolean(s,active);
                                refresh.invoke(s);
                                require(posted.getBoolean(s),"refresh not scheduled: busy="+active);
                            });
                            awaitRefresh(s,posted);
                        }
                    } finally {
                        main(() -> {
                            busy.setBoolean(s,false);
                            Button close = (Button)field(c,"closeButton").get(s);
                            require(close.performClick(),"close callback missing");
                            require(!((Dialog)field(c,"dialog").get(s)).isShowing(),"dialog did not close");
                        });
                        waitForIdleSync();
                        main(() -> require(closed.getBoolean(s),"screen close lifecycle incomplete"));
                    }
                }
            } finally { main(activity::finish); }
            result.putString("stream","\nCPDL_ART_PASS family="+classes+" opens=2 refresh_paths=4 closes=2 backend=6 synthetic_slots=2 lease_duplicate_rejected=1\n");
            finish(Activity.RESULT_OK,result);
        } catch (Throwable t) {
            StringWriter trace = new StringWriter(); t.printStackTrace(new PrintWriter(trace));
            result.putString("stream","\nCPDL_ART_FAIL\n"+trace+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
