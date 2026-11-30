
    // Actual original ThemeStudio142 entry only: three presets, no preset activation.
    private static final String SETTINGS_ACTIVITY="com.shabakaty.cinemana.ui.settings.SettingsActivity";
    private static final String THEME_ACTIVITY="com.shabakaty.cinemana.ca1.ThemeStudio142";
    private static final int SETTINGS_LIST=0x17d5;
    private static final String SETTINGS_PASS="CP_HOME_APPEARANCE_ROUTE_PASS legacy=verified compose=verified presets=3 prefs=unchanged taps=8 backs=4 requests=2 rollback=verified";

    // The exact four-label optional sheet comes from StartupUpdate160, not
    // proof of completion of every other updater. Read its actual state only:
    // ThemeEngine142$1 calls lifecycleStarted/Resumed on main; lifecycleResumed
    // consumes pending before check(), which sets running before submitting.
    // Worker finishes on error/no-new-release; a real prompt keeps running
    // true until the original Later/Update callback. Never write any field.
    private static final class SettingsStartupState{
        Activity home;
        boolean pending,running,optout,focused;
        int started;
    }
    private SettingsStartupState settingsStartupState(HomeDockObserver observer)throws Exception{
        final SettingsStartupState[] result={null};
        onMainChecked(()->{
            Activity a=observer.resumed.get();
            if(a==null||a.isDestroyed()||a.isFinishing())return;
            Class<?> type=Class.forName("com.shabakaty.cinemana.ca1.StartupUpdate160",false,a.getClassLoader());
            java.lang.reflect.Field pending=type.getDeclaredField("pending"),running=type.getDeclaredField("running"),started=type.getDeclaredField("started");
            require(pending.getType()==boolean.class&&running.getType()==java.util.concurrent.atomic.AtomicBoolean.class&&started.getType()==int.class&&
                java.lang.reflect.Modifier.isStatic(pending.getModifiers())&&java.lang.reflect.Modifier.isStatic(running.getModifiers())&&java.lang.reflect.Modifier.isStatic(started.getModifiers()),"exact original startup state fields");
            pending.setAccessible(true);running.setAccessible(true);started.setAccessible(true);
            SettingsStartupState state=new SettingsStartupState();
            state.home=a;state.pending=pending.getBoolean(null);state.running=((java.util.concurrent.atomic.AtomicBoolean)running.get(null)).get();
            state.started=started.getInt(null);state.focused=a.hasWindowFocus();
            state.optout=a.getSharedPreferences("ca1_startup_update160",Context.MODE_PRIVATE).getBoolean("never_show",false);
            require(!state.optout,"original startup optout must remain false");
            result[0]=state;
        });
        return result[0];
    }
    private void settingsOpenHome(Context ctx,HomeDockObserver observer)throws Exception{
        ctx.startActivity(new Intent().setClassName(PKG,HOME_DOCK_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long deadline=SystemClock.elapsedRealtime()+45000;
        boolean deferred=false;
        Activity initial=null;
        int stable=0;
        do{
            SettingsStartupState state=settingsStartupState(observer);
            if(state==null){stable=0;SystemClock.sleep(250);continue;}
            if(initial==null)initial=state.home;
            require(initial==state.home,"same actual startup Home");
            require(getUiAutomation().clearCache(),"fresh startup tree");
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            boolean sheet=false,visible=false,ownRoot=false;
            if(root!=null)try{
                ownRoot=PKG.equals(str(root.getPackageName()));
                sheet=ownRoot&&lifeOptionalUpdateVisible(root);
                if(sheet){
                    if(!deferred){
                        require(!state.pending&&state.running&&state.started>0,"actual active optional startup prompt");
                        AccessibilityNodeInfo opt=avatarUnique(root,PKG,"لا تعرض ثانية");
                        try{
                            require(opt!=null&&opt.isCheckable()&&!opt.isChecked(),"original optout visibly unchecked");
                        }finally{if(opt!=null)opt.recycle();}
                        Log.i(TAG,"CP_HOME_APPEARANCE_STARTUP_PROMPT home="+nestedId(state.home)+" pending=false running=true optout=false");
                        if(deferLifeOptionalUpdate(observer,root,"life-initial-legacy"))deferred=true;
                    }
                    // A still-visible dismissing window is not readiness. Observe
                    // until it naturally disappears; never send another action.
                    stable=0;
                }else if(ownRoot){
                    AccessibilityNodeInfo hit=walk(root,"التنزيلات",0,new int[]{1024});
                    if(hit!=null)try{observed(hit,"التنزيلات","settings-startup-home-tree");visible=true;}finally{hit.recycle();}
                }
            }finally{root.recycle();}
            boolean ready=ownRoot&&!sheet&&visible&&state.focused&&!state.pending&&!state.running&&state.started>0;
            Log.i(TAG,"CP_HOME_APPEARANCE_STARTUP_SAMPLE home="+nestedId(state.home)+" pending="+state.pending+" running="+state.running+
                " started="+state.started+" optout="+state.optout+" focused="+state.focused+" visibleDownloads="+visible+" sheet="+sheet+" ready="+ready);
            stable=ready?stable+1:0;
            if(stable==3){
                requireFocused(HOME_DOCK_ACTIVITY);
                avatarRequireUnobstructedFirstTap();
                SettingsStartupState end=settingsStartupState(observer);
                require(end!=null&&end.home==initial&&end.focused&&!end.pending&&!end.running&&end.started>0&&!end.optout,"final original startup settled read-only");
                Log.i(TAG,"CP_HOME_APPEARANCE_STARTUP_SETTLED home="+nestedId(end.home)+" deferred="+deferred+" pending=false running=false optout=false stableFrames=3");
                return;
            }
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("actual StartupUpdate160 state and original Home not settled before input");
    }

    private static final class SettingsObserver implements Application.ActivityLifecycleCallbacks{
        final String component;
        SettingsObserver(String component){this.component=component;}
        final java.util.concurrent.atomic.AtomicReference<Activity> resumed=new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicInteger created=new java.util.concurrent.atomic.AtomicInteger(),destroyed=new java.util.concurrent.atomic.AtomicInteger();
        public void onActivityCreated(Activity a,Bundle b){if(component.equals(a.getClass().getName()))created.incrementAndGet();}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){if(component.equals(a.getClass().getName()))resumed.set(a);}
        public void onActivityPaused(Activity a){resumed.compareAndSet(a,null);}
        public void onActivityStopped(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        public void onActivityDestroyed(Activity a){resumed.compareAndSet(a,null);if(component.equals(a.getClass().getName()))destroyed.incrementAndGet();}
    }
    private static final class SettingsFrame{
        Activity activity;
        Object controller,host,leaf;
        int dest,depth;
        Rect row;
        String values;
        boolean same(SettingsFrame o){
            return o!=null&&activity==o.activity&&controller==o.controller&&host==o.host&&leaf==o.leaf&&dest==o.dest&&depth==o.depth&&Objects.equals(row,o.row)&&Objects.equals(values,o.values);
        }
    }
    private int settingsId(Activity a,String name,String type){
        int id=a.getResources().getIdentifier(name,type,PKG);
        require(id!=0,"original resource "+name);
        return id;
    }
    private Rect settingsBounds(android.view.View v){
        if(v==null||!v.isShown()||!v.isEnabled()||!v.isClickable())return null;
        Rect local=new Rect();
        if(!v.getLocalVisibleRect(local)||local.isEmpty()||!local.equals(new Rect(0,0,v.getWidth(),v.getHeight())))return null;
        int[] xy=new int[2];v.getLocationOnScreen(xy);
        return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());
    }
    private int settingsCountText(android.view.View v,String text){
        if(v==null||!v.isShown())return 0;
        int count=v instanceof android.widget.TextView&&text.equals(((android.widget.TextView)v).getText().toString())?1:0;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)count+=settingsCountText(g.getChildAt(i),text);
        }
        return count;
    }
    private String settingsHash(String value)throws Exception{
        byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
    private Rect settingsProfileRow(NestedFrame f)throws Exception{
        final Rect[] out={null};
        onMainChecked(()->{
            require(f.activity.hasWindowFocus()&&f.destination==PROFILE_START&&f.depth==1,"original profile before settings");
            android.view.View leaf=(android.view.View)f.leaf.getClass().getMethod("getView").invoke(f.leaf);
            int id=settingsId(f.activity,"profile_app_settings_item","id");
            require(id==0x7f0a0351,"exact profile settings row ID");
            android.view.View row=leaf.findViewById(id);
            if(row==null)return;
            android.view.View title=row.findViewById(settingsId(f.activity,"profile_item_title_txt","id"));
            if(!(title instanceof android.widget.TextView)||!title.isShown()||
               !f.activity.getString(settingsId(f.activity,"settings_txt","string")).equals(((android.widget.TextView)title).getText().toString()))return;
            Rect bounds=settingsBounds(row);
            if(bounds==null)return;
            android.view.View nav=f.activity.findViewById(settingsId(f.activity,"home_bottom_nav","id"));
            int[] xy=new int[2];nav.getLocationOnScreen(xy);
            require(bounds.top>=0&&bounds.left>=0&&bounds.bottom<=xy[1],"actual settings row above dock");
            out[0]=bounds;
        });
        require(out[0]!=null,"actual original full visible settings row");
        return out[0];
    }
    private String settingsSelectedPair(Activity a,android.view.View leaf,String first,String second){
        android.view.View v=leaf.findViewById(settingsId(a,first,"id")),w=leaf.findViewById(settingsId(a,second,"id"));
        require(v instanceof android.widget.Checkable&&w instanceof android.widget.Checkable&&v.isShown()&&w.isShown(),"original checked setting controls");
        boolean x=((android.widget.Checkable)v).isChecked(),y=((android.widget.Checkable)w).isChecked();
        require(x!=y,"exact single selected setting");
        return x?first:second;
    }
    private SettingsFrame settingsInspect(SettingsObserver observer,Activity home,int expected)throws Exception{
        final SettingsFrame[] out={null};
        onMainChecked(()->{
            Activity a=observer.resumed.get();
            if(a==null||a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus())return;
            require(a.getTaskId()==home.getTaskId(),"actual same task settings navigation");
            Object ctrl=a.getClass().getMethod("k0").invoke(a);
            Object graph=ctrl.getClass().getMethod("g").invoke(ctrl);
            require(graph.getClass().getField("A").getInt(graph)==SETTINGS_LIST,"original settings start graph");
            Object dest=ctrl.getClass().getMethod("e").invoke(ctrl);
            if(dest==null)return;
            int id=dest.getClass().getField("t").getInt(dest),depth=(Integer)ctrl.getClass().getMethod("f").invoke(ctrl);
            if(expected!=SETTINGS_LIST||id!=SETTINGS_LIST||depth!=1)return;
            Object manager=a.getClass().getMethod("getSupportFragmentManager").invoke(a);
            Object host=manager.getClass().getField("u").get(manager);
            if(host==null||!"androidx.navigation.fragment.NavHostFragment".equals(host.getClass().getName()))return;
            require((Integer)host.getClass().getMethod("getId").invoke(host)==settingsId(a,"settings_fragment_container","id")&&
                host.getClass().getMethod("Y1").invoke(host)==ctrl,"original settings host/controller");
            Object child=host.getClass().getMethod("getChildFragmentManager").invoke(host);
            Object leaf=child.getClass().getField("u").get(child);
            if(leaf==null||!"com.shabakaty.downloader.b34".equals(leaf.getClass().getName()))return;
            android.view.View v=(android.view.View)leaf.getClass().getMethod("getView").invoke(leaf);
            if(v==null||!v.isShown())return;
            android.view.View toolbar=a.findViewById(settingsId(a,"settings_toolbar","id"));
            if(toolbar==null||!toolbar.isShown())return;
            String title=a.getString(settingsId(a,"settings_txt","string"));
            if(!title.equals(String.valueOf(toolbar.getClass().getMethod("getTitle").invoke(toolbar))))return;
            SettingsFrame f=new SettingsFrame();
            f.activity=a;f.controller=ctrl;f.host=host;f.leaf=leaf;f.dest=id;f.depth=depth;
            android.view.View row=v.findViewWithTag("ca1_theme_studio142");
            if(!(row instanceof android.widget.TextView)||!row.isAttachedToWindow()||!row.isShown()||
               !a.getString(settingsId(a,"ca1_appearance","string")).equals(((android.widget.TextView)row).getText().toString())||
               countThemeTag(v,"ca1_theme_studio142")!=1)return;
            f.row=settingsBounds(row);if(f.row==null)return;
            for(String key:new String[]{"settings_filter_item","settings_general_item","settings_subtitles_item"}){
                android.view.View item=v.findViewById(settingsId(a,key,"id"));
                if(item==null||!item.isShown()||!item.isClickable())return;
            }
            android.view.View count=v.findViewWithTag("ca1_download_count"),speed=v.findViewWithTag("ca1_speed120_seek");
            if(!(count instanceof android.widget.TextView)||!(speed instanceof android.widget.SeekBar)||!count.isShown()||!speed.isShown())return;
            f.values=settingsHash(((android.widget.TextView)count).getText().toString()+"|"+((android.widget.SeekBar)speed).getProgress());
            out[0]=f;
        });
        return out[0];
    }
    private SettingsFrame settingsAwait(SettingsObserver observer,Activity home,int expected,String mode,String phase)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        SettingsFrame last=null;
        do{
            SettingsFrame f=settingsInspect(observer,home,expected);
            if(f!=null&&f.same(last)){
                avatarRequireUnobstructedFirstTap();
                requireFocused(SETTINGS_ACTIVITY);
                Log.i(TAG,"CP_HOME_APPEARANCE_FRAME mode="+mode+" phase="+phase+" activity="+nestedId(f.activity)+" host="+nestedId(f.host)+" controller="+nestedId(f.controller)+" leaf="+nestedId(f.leaf)+" dest="+f.dest+" depth="+f.depth+" values="+f.values+" stableFrames=2");
                return f;
            }
            last=f;SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual settings destination/controls not ready "+mode+"/"+phase+" expected="+expected);
    }

    private HomeDockObserver appearanceHome;
    private SettingsObserver appearanceSettings;
    private Activity appearanceOriginalHome;
    private SettingsObserver appearanceStudio;
    private android.content.SharedPreferences themePrefs;
    private final java.util.concurrent.atomic.AtomicInteger themeChanges=new java.util.concurrent.atomic.AtomicInteger();
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener themeListener=(p,k)->themeChanges.incrementAndGet();
    private String themeBaseline;
    private int baselineMode,baselineKeys;
    private static final java.util.Set<String> THEME_KEYS=new java.util.HashSet<>(java.util.Arrays.asList(
        "mode","glass","opacity","radius","bottomNavOpacity","canvas","surface","elevated","raised","ink","inkMuted","inkSubtle","edge","accent","danger","topBar","downloadsSurface","playerSurface","updaterSurface","bottomNavSurface"));
    private int countThemeTag(android.view.View v,String tag){
        int n=tag.equals(v.getTag())?1:0;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)n+=countThemeTag(g.getChildAt(i),tag);
        }
        return n;
    }
    private String themeDigest()throws Exception{
        java.util.Map<String,?> raw=themePrefs.getAll();
        require(THEME_KEYS.containsAll(raw.keySet()),"only audited theme keys");
        java.util.TreeMap<String,Object> sorted=new java.util.TreeMap<>();
        for(java.util.Map.Entry<String,?> e:raw.entrySet()){
            Object val=e.getValue();
            require("glass".equals(e.getKey())?val instanceof Boolean:val instanceof Integer,"only audited theme value types");
            sorted.put(e.getKey(),val);
        }
        return settingsHash(sorted.toString());
    }
    private void themeBegin(Activity home)throws Exception{
        onMainChecked(()->{
            require(home.hasWindowFocus(),"actual Home before preference observation");
            themePrefs=home.getSharedPreferences("ca1_theme_engine_142",Context.MODE_PRIVATE);
            themeBaseline=themeDigest();baselineMode=themePrefs.getInt("mode",1);baselineKeys=themePrefs.getAll().size();
            require(baselineMode>=0&&baselineMode<=2,"bounded original preset mode");
            themePrefs.registerOnSharedPreferenceChangeListener(themeListener);
            themeCheck("baseline");
        });
    }
    private void themeCheck(String phase)throws Exception{
        require(themeBaseline!=null&&themeBaseline.equals(themeDigest())&&baselineMode==themePrefs.getInt("mode",1)&&
            baselineKeys==themePrefs.getAll().size()&&themeChanges.get()==0,"original theme preferences unchanged "+phase);
        Log.i(TAG,"CP_HOME_APPEARANCE_PREFS phase="+phase+" digest="+themeBaseline+" mode="+baselineMode+" keys="+baselineKeys+" changes=0");
    }
    private static final class ThemeFrame{
        Activity activity;
        android.view.ViewGroup content,scroll,body,header;
        android.view.View back;
        android.widget.TextView[] presets=new android.widget.TextView[3];
        String values;
        int mode;
        boolean same(ThemeFrame o){
            return o!=null&&activity==o.activity&&content==o.content&&scroll==o.scroll&&body==o.body&&header==o.header&&back==o.back&&
                java.util.Arrays.equals(presets,o.presets)&&mode==o.mode&&values.equals(o.values);
        }
    }
    private String themeLabel(String arabic,String english){
        return "en".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage())?english:arabic;
    }
    private ThemeFrame themeInspect(Activity settings)throws Exception{
        final ThemeFrame[] out={null};
        onMainChecked(()->{
            Activity a=appearanceStudio.resumed.get();
            if(a==null||a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus())return;
            require(a!=settings&&a.getTaskId()==settings.getTaskId()&&appearanceSettings.resumed.get()==null,"distinct actual ThemeStudio same task and paused Settings");
            String title=themeLabel("\u0627\u0644\u0645\u0638\u0647\u0631","Appearance"),def=themeLabel("\u0627\u0644\u0627\u0641\u062a\u0631\u0627\u0636\u064a","Default");
            if(!title.contentEquals(a.getTitle()))return;
            android.view.View content=a.findViewById(android.R.id.content);
            if(!(content instanceof android.view.ViewGroup))return;
            android.view.ViewGroup c=(android.view.ViewGroup)content;
            if(c.getChildCount()!=1||!(c.getChildAt(0) instanceof android.widget.ScrollView))return;
            android.view.ViewGroup scroll=(android.view.ViewGroup)c.getChildAt(0);
            if(scroll.getChildCount()!=1||!(scroll.getChildAt(0) instanceof android.widget.LinearLayout))return;
            android.view.ViewGroup body=(android.view.ViewGroup)scroll.getChildAt(0);
            if(body.getChildCount()!=4||!(body.getChildAt(0) instanceof android.widget.FrameLayout))return;
            android.view.ViewGroup header=(android.view.ViewGroup)body.getChildAt(0);
            if(header.getChildCount()!=2||settingsCountText(header,title)!=1)return;
            android.view.View back=header.findViewWithTag("ca1_theme142_back");
            if(!(back instanceof android.widget.ImageButton)||!themeLabel("\u0631\u062c\u0648\u0639","Back").contentEquals(back.getContentDescription())||settingsBounds(back)==null)return;
            require(countThemeTag(c,"ca1_theme142_back")==1,"unique actual header Back");
            ThemeFrame f=new ThemeFrame();f.activity=a;f.content=c;f.scroll=scroll;f.body=body;f.header=header;f.back=back;
            f.mode=themePrefs.getInt("mode",1);
            StringBuilder b=new StringBuilder(title).append('|').append(f.mode);
            String[] labels={def,"Dark","OLED"};
            for(int i=0;i<3;i++){
                String tag="ca1_theme142_preset_"+i;
                android.view.View row=body.getChildAt(i+1);
                if(!(row instanceof android.widget.TextView)||!tag.equals(row.getTag())||countThemeTag(c,tag)!=1||!row.isAttachedToWindow()||settingsBounds(row)==null)return;
                android.widget.TextView text=(android.widget.TextView)row;
                String expected=labels[i]+(i==f.mode?"   \u2713":"");
                if(!expected.contentEquals(text.getText()))return;
                android.graphics.drawable.Drawable bg=row.getBackground();
                if(!(bg instanceof android.graphics.drawable.GradientDrawable)||((android.graphics.drawable.GradientDrawable)bg).getColor()==null)return;
                f.presets[i]=text;
                b.append('|').append(expected).append(':').append(text.getCurrentTextColor()).append(':').append(Float.floatToIntBits(text.getTextSize()))
                    .append(':').append(((android.graphics.drawable.GradientDrawable)bg).getColor().getDefaultColor());
            }
            // Source build attaches exactly header+3 presets. Do not invoke obsolete custom preview or fields.
            for(String field:new String[]{"preview","previewTitle","previewSub","previewButton","glassSwitch","opacitySeek","radiusSeek","bottomOpacitySeek"}){
                java.lang.reflect.Field fld=a.getClass().getDeclaredField(field);fld.setAccessible(true);
                require(fld.get(a)==null,"old custom preview/control not constructed");
            }
            java.lang.reflect.Field colors=a.getClass().getDeclaredField("colorFields");colors.setAccessible(true);
            require(((java.util.Map)colors.get(a)).isEmpty(),"no obsolete color editors constructed");
            f.values=settingsHash(b.toString());out[0]=f;
        });
        return out[0];
    }
    private ThemeFrame themeAwait(Activity settings,String mode)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;
        ThemeFrame last=null;
        do{
            ThemeFrame f=themeInspect(settings);
            if(f!=null&&f.same(last)){
                avatarRequireUnobstructedFirstTap();requireFocused(THEME_ACTIVITY);
                Log.i(TAG,"CP_HOME_APPEARANCE_STUDIO mode="+mode+" activity="+nestedId(f.activity)+" settings="+nestedId(settings)+
                    " body="+nestedId(f.body)+" selected="+f.mode+" presets=3 headerBack=true customPreview=absent values="+f.values+" stableFrames=2");
                return f;
            }
            last=f;SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual ThemeStudio three preset rows not ready "+mode);
    }
    private Activity appearanceActivity(String component){
        if(HOME_DOCK_ACTIVITY.equals(component))return appearanceHome.resumed.get();
        if(SETTINGS_ACTIVITY.equals(component))return appearanceSettings.resumed.get();
        require(THEME_ACTIVITY.equals(component),"bounded appearance component");
        return appearanceStudio.resumed.get();
    }
    private String appearanceComponent(String component){
        if(HOME_DOCK_ACTIVITY.equals(component))return "home";
        if(SETTINGS_ACTIVITY.equals(component))return "settings";
        require(THEME_ACTIVITY.equals(component),"bounded appearance component");
        return "studio";
    }
    private void appearanceOffline(String phase,String component)throws Exception{
        onMainChecked(()->{
            Activity a=appearanceActivity(component);
            require(a!=null&&component.equals(a.getClass().getName())&&a.hasWindowFocus()&&!a.isDestroyed()&&!a.isFinishing(),"focused appearance route observation "+phase);
            themeCheck(phase);
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.wifi.WifiManager wm=(android.net.wifi.WifiManager)a.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            require(cm!=null&&wm!=null,"offline services");
            int airplane=android.provider.Settings.Global.getInt(a.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,-1);
            int wifi=wm.getWifiState(),internet=0,unknown=0;
            boolean active=cm.getActiveNetwork()!=null;
            for(android.net.Network n:cm.getAllNetworks()){
                android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(n);
                if(caps==null)unknown++;else if(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET))internet++;
            }
            require(airplane==1&&wifi==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&!active&&internet==0&&unknown==0,"actual offline appearance observation");
            Log.i(TAG,"CP_HOME_APPEARANCE_OFFLINE phase="+phase+" component="+appearanceComponent(component)+" activity="+nestedId(a)+" airplane=1 wifi=disabled active=false internet=0 unknown=0");
        });
    }


    private final java.util.ArrayList<String> appearanceCaptureReceipts=new java.util.ArrayList<>();
    private static final String[] APPEARANCE_CAPTURE_LABELS={"legacy-profile","legacy-list","legacy-appearances","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-appearances","compose-list-return","compose-account-return","compose-home-return","rollback"};
    private static final String APPEARANCE_RECEIPTS_PASS="CP_HOME_APPEARANCE_CAPTURE_RECEIPTS_PASS count=14";
    private Activity appearanceCaptureActivity(String component)throws Exception{
        final Activity[] out={null};
        onMainChecked(()->{
            Activity a=appearanceActivity(component);
            require(a!=null&&component.equals(a.getClass().getName())&&a.hasWindowFocus()&&!a.isFinishing()&&!a.isDestroyed(),"actual focused capture activity");
            out[0]=a;
        });
        return out[0];
    }
    private void appearanceReceipt(String label,String component,Activity before,long begin,String path)throws Exception{
        // The screenshot and both original obstruction/focus checks have completed.
        Activity after=appearanceCaptureActivity(component);
        require(before==after,"same activity before and after capture");
        int index=appearanceCaptureReceipts.size();
        require(index<APPEARANCE_CAPTURE_LABELS.length&&APPEARANCE_CAPTURE_LABELS[index].equals(label),"exact ordered capture receipt");
        String[] digest=shell("sha256sum "+path).trim().split("\\s+");
        require(digest.length==2&&digest[0].matches("[0-9a-f]{64}")&&digest[1].equals(path),"actual device screenshot digest");
        String count=shell("stat -c %s "+path).trim();
        require(count.matches("[1-9][0-9]{0,8}"),"actual device screenshot byte count");
        long finish=SystemClock.elapsedRealtimeNanos();
        require(begin>0&&finish>begin,"positive capture interval");
        require(Log.i(TAG,"CP_HOME_APPEARANCE_CAPTURE_CLEAR label="+label)>0,"capture log accepted");
        String row="CP_HOME_APPEARANCE_CAPTURE_RECEIPT seq="+(index+1)+" label="+label+
            " component="+appearanceComponent(component)+" activity="+nestedId(after)+
            " beforeNs="+begin+" afterNs="+finish+" bytes="+count+" sha256="+digest[0]+" postFocus=true";
        require(Log.i(TAG,row)>0,"capture receipt log accepted");
        appearanceCaptureReceipts.add(row);
    }

    private void settingsCapture(String label,String component)throws Exception{
        require(label.matches("[a-z-]+"),"bounded appearance capture");
        boolean failure="failure".equals(label);
        if(!failure){avatarRequireUnobstructedFirstTap();requireFocused(component);appearanceOffline("capture-"+label,component);}
        String path="/data/local/tmp/cp-home-appearance-"+label+".png";
        Activity before=failure?null:appearanceCaptureActivity(component);
        long begin=SystemClock.elapsedRealtimeNanos();
        shell("screencap -p "+path);
        if(!failure){avatarRequireUnobstructedFirstTap();requireFocused(component);appearanceReceipt(label,component,before,begin,path);}
    }
    private void settingsTap(String mode,String target,Rect bounds,String component)throws Exception{
        avatarRequireUnobstructedFirstTap();requireFocused(component);
        require(bounds!=null&&!bounds.isEmpty(),"actual original row bounds");
        appearanceOffline("input-"+mode+"-"+target,component);
        Log.i(TAG,"CP_HOME_APPEARANCE_ROW_TAP mode="+mode+" target="+target+" bounds="+bounds+" once=true");
        shell("input tap "+bounds.centerX()+" "+bounds.centerY());
    }
    private void settingsBack(String mode,String phase)throws Exception{
        String component="appearance".equals(phase)?THEME_ACTIVITY:SETTINGS_ACTIVITY;
        avatarRequireUnobstructedFirstTap();requireFocused(component);
        appearanceOffline("input-"+mode+"-back-"+phase,component);
        Log.i(TAG,"CP_HOME_APPEARANCE_BACK mode="+mode+" phase="+phase+" once=true");
        shell("input keyevent 4");
    }
    private void settingsDestroyed(SettingsObserver observer,int count)throws Exception{
        long end=SystemClock.elapsedRealtime()+10000;
        do{
            if(observer.created.get()==count&&observer.destroyed.get()==count&&observer.resumed.get()==null)return;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("original SettingsActivity exit not observed count="+count);
    }

    private static final class AppearanceVisit{
        SettingsFrame list,reset;
        ThemeFrame studio;
    }
    private AppearanceVisit settingsExercise(SettingsObserver s,HomeDockObserver home,NestedFrame profile,String mode,int count)throws Exception{
        settingsCapture(mode+"-profile",HOME_DOCK_ACTIVITY);
        settingsTap(mode,"settings",settingsProfileRow(profile),HOME_DOCK_ACTIVITY);
        SettingsFrame list=settingsAwait(s,profile.activity,SETTINGS_LIST,mode,"list");
        settingsCapture(mode+"-list",SETTINGS_ACTIVITY);
        settingsTap(mode,"appearance",list.row,SETTINGS_ACTIVITY);
        ThemeFrame studio=themeAwait(list.activity,mode);
        settingsCapture(mode+"-appearance",THEME_ACTIVITY);
        ThemeFrame captured=themeInspect(list.activity);
        require(studio.same(captured),"same exact preset surface at capture");
        Log.i(TAG,"CP_HOME_APPEARANCE_STUDIO_CAPTURE mode="+mode+" activity="+nestedId(studio.activity)+" body="+nestedId(studio.body)+" values="+studio.values);
        settingsBack(mode,"appearance");
        settingsDestroyed(appearanceStudio,count);
        SettingsFrame reset=settingsAwait(s,profile.activity,SETTINGS_LIST,mode,"list-return");
        require(list.same(reset),"same original Settings list/controller/host/leaf and measured row on ThemeStudio Back");
        settingsCapture(mode+"-list-return",SETTINGS_ACTIVITY);
        settingsBack(mode,"list");
        settingsDestroyed(s,count);
        NestedFrame back=nestedAwait(home,PROFILE_START,mode,"settings-return");
        require(profile.activity==back.activity&&profile.root==back.root&&profile.controller==back.controller,"same original profile graph after settings Back");
        settingsCapture(mode+"-account-return",HOME_DOCK_ACTIVITY);
        Log.i(TAG,"CP_HOME_APPEARANCE_EXIT mode="+mode+" home="+nestedId(back.activity)+" sameRoot=true sameController=true destroyed="+count+" studioDestroyed="+count);
        AppearanceVisit visit=new AppearanceVisit();visit.list=list;visit.reset=reset;visit.studio=studio;return visit;
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        Application app=null;boolean registered=false,settingsRegistered=false,studioRegistered=false;MountedHome mounted=null;
        HomeDockObserver observer=new HomeDockObserver();SettingsObserver settings=new SettingsObserver(SETTINGS_ACTIVITY),studio=new SettingsObserver(THEME_ACTIVITY);appearanceHome=observer;appearanceSettings=settings;appearanceStudio=studio;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&"1".equals(shell("getprop ro.kernel.qemu").trim())&&
                "x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&"1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled settings route");
            guardSelfTest();
            Application tracked=app;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(observer));registered=true;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(settings));settingsRegistered=true;
            onMainChecked(()->tracked.registerActivityLifecycleCallbacks(studio));studioRegistered=true;
            setStage("settings-startup");
            settingsOpenHome(ctx,observer);
            HomeDockState old=awaitHomeDock(observer,0,"settings-legacy-home");
            Activity initial=observer.resumed.get();appearanceOriginalHome=initial;themeBegin(initial);
            avatarRequireUnobstructedFirstTap();appearanceOffline("input-legacy-dock-account",HOME_DOCK_ACTIVITY);tapHomeDock(old,4);
            old=awaitHomeDock(observer,4,"settings-legacy-account");
            NestedFrame profile=nestedAwait(observer,PROFILE_START,"legacy","settings-entry");
            setStage("settings-legacy");
            AppearanceVisit original=settingsExercise(settings,observer,profile,"legacy",1);
            old=awaitHomeDock(observer,4,"settings-legacy-return");
            avatarRequireUnobstructedFirstTap();appearanceOffline("input-legacy-dock-home",HOME_DOCK_ACTIVITY);tapHomeDock(old,0);
            awaitHomeDock(observer,0,"settings-legacy-home-return");
            require(observer.resumed.get()==initial,"same original Home before mount");
            settingsCapture("legacy-home-return",HOME_DOCK_ACTIVITY);
            setStage("settings-compose-mount");
            mounted=mountActualHome(observer);final MountedHome h=mounted;
            require(h.activity==initial,"same actual Home after explicit mount");
            final android.view.View compose=h.nav.getChildAt(1);
            Rect[] bounds=awaitMountedHome(h,observer,0,0,"settings-mounted");
            settingsCapture("mounted",HOME_DOCK_ACTIVITY);
            avatarRequireUnobstructedFirstTap();appearanceOffline("input-compose-dock-account",HOME_DOCK_ACTIVITY);tapMountedHome(bounds,4);
            bounds=awaitMountedHome(h,observer,4,1,"settings-compose-account");
            NestedFrame cp=nestedAwait(observer,PROFILE_START,"compose","settings-entry");
            require(cp.activity==profile.activity&&cp.root==profile.root&&cp.controller==profile.controller,"same profile graph across modes");
            setStage("settings-compose");
            AppearanceVisit second=settingsExercise(settings,observer,cp,"compose",2);
            require(original.list.activity!=second.list.activity&&original.list.controller!=second.list.controller&&original.studio.activity!=second.studio.activity&&
                original.list.values.equals(second.list.values)&&original.studio.values.equals(second.studio.values)&&original.studio.mode==second.studio.mode&&original.reset.values.equals(second.reset.values),"distinct original Activities, equal actual measured preset and list values");
            Log.i(TAG,"CP_HOME_APPEARANCE_VALUES_EQUAL list="+original.list.values+" studio="+original.studio.values+" selected="+original.studio.mode+" separateActivities=true");
            bounds=awaitMountedHome(h,observer,4,1,"settings-compose-return");
            avatarRequireUnobstructedFirstTap();appearanceOffline("input-compose-dock-home",HOME_DOCK_ACTIVITY);tapMountedHome(bounds,0);
            awaitMountedHome(h,observer,0,2,"settings-compose-home-return");
            settingsCapture("compose-home-return",HOME_DOCK_ACTIVITY);
            setStage("settings-final-rollback");
            onMainChecked(()->{
                h.handle.close();h.handle.close();
                require(h.requests==2&&h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&compose.getParent()==null&&!compose.isAttachedToWindow()&&
                    h.legacy.getVisibility()==android.view.View.VISIBLE&&h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"exact original dock rollback");
            });
            awaitHomeDock(observer,0,"settings-restored");
            settingsCapture("rollback",HOME_DOCK_ACTIVITY);
            require(recoveries==0&&settings.created.get()==2&&settings.destroyed.get()==2&&studio.created.get()==2&&studio.destroyed.get()==2,"no recovery and exact settings/studio lifecycle");
            SettingsStartupState end=settingsStartupState(observer);
            require(end!=null&&end.home==initial&&end.focused&&!end.pending&&!end.running&&end.started>0&&!end.optout,"original startup remains settled and optout false");
            Log.i(TAG,"CP_HOME_APPEARANCE_STARTUP_FINAL home="+nestedId(end.home)+" pending=false running=false optout=false");
            onMainChecked(()->themeCheck("final"));
            require(appearanceCaptureReceipts.size()==APPEARANCE_CAPTURE_LABELS.length,"all fourteen actual capture receipts");
            Log.i(TAG,APPEARANCE_RECEIPTS_PASS);
            Log.i(TAG,SETTINGS_PASS);result.putString("stream",SETTINGS_PASS+"\n"+APPEARANCE_RECEIPTS_PASS+"\n");code=Activity.RESULT_OK;
        }catch(Throwable t){
            try{settingsCapture("failure","");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_HOME_APPEARANCE_ROUTE_FAIL",t);result.putString("stream","CP_HOME_APPEARANCE_ROUTE_FAIL "+Log.getStackTraceString(t));
        }finally{
            try{
                final MountedHome h=mounted;if(h!=null)onMainChecked(()->h.handle.close());
                if(themePrefs!=null)onMainChecked(()->themePrefs.unregisterOnSharedPreferenceChangeListener(themeListener));
                if(studioRegistered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(studio));}
                if(settingsRegistered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(settings));}
                if(registered){Application tracked=app;onMainChecked(()->tracked.unregisterActivityLifecycleCallbacks(observer));}
                Log.i(TAG,"CP_HOME_APPEARANCE_CLEANUP_COMPLETE beforeFinish=true");
            }catch(Throwable t){
                code=Activity.RESULT_CANCELED;Log.e(TAG,"CP_HOME_APPEARANCE_CLEANUP_FAIL",t);
                result.putString("stream",result.getString("stream")+"\nCP_HOME_APPEARANCE_CLEANUP_FAIL "+Log.getStackTraceString(t));
            }
        }
        result.putString("cp_appearance_capture_receipts",String.join("\n",appearanceCaptureReceipts));
        finish(code,result);
    }
