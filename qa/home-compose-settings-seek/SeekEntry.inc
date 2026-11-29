
    // Disposable guest only. Observe the already-open original Room connection.
    // No direct setter, DAO write, SQL update, injected state or additional database.
    private static final int[] SEEK_OPTIONS={2,3,5,10,15,20,25,30,45,60};
    private static final String SEEK_SQL="SELECT userId,app_seekPeriod,filter_parentalLevel,filter_skipInAppropriateScenes,filter_showContentWithNoSubtitle,app_language,app_theme,app_showSubtitles,subtitles_subtitleColor,subtitles_subtitleEdgeColor,subtitles_subtitleBackgroundColor,subtitles_subtitleEdge,subtitles_subtitleFontScale,subtitles_subtitleFontFamily FROM settings WHERE userId = '-_GUEST_-'";
    private boolean seekAllowed(int n){for(int x:SEEK_OPTIONS)if(n==x)return true;return false;}
    private void seekOffline(Context ctx,String mode,String stage){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.wifi.WifiManager wm=(android.net.wifi.WifiManager)ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        require(cm!=null&&wm!=null,"actual network services");
        int airplane=android.provider.Settings.Global.getInt(ctx.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,-1);
        int wifi=wm.getWifiState(),internet=0,unknown=0;boolean active=cm.getActiveNetwork()!=null;
        for(android.net.Network n:cm.getAllNetworks()){
            android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            if(caps==null)unknown++;else if(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET))internet++;
        }
        Log.i(TAG,"CP_HOME_SEEK_OFFLINE mode="+mode+" stage="+stage+" airplane="+airplane+" wifi="+wifi+" active="+active+" internet="+internet+" unknown="+unknown);
        require(airplane==1&&wifi==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&!active&&internet==0&&unknown==0,"actual offline before seek observation or action");
    }
    private static final class SeekFrame{
        SettingsFrame screen;
        Object db;
        int model,stored;
        String other,ui;
        Rect row;
        boolean label;
        boolean same(SeekFrame o){
            return o!=null&&screen.same(o.screen)&&db==o.db&&model==o.model&&stored==o.stored&&label==o.label&&Objects.equals(other,o.other)&&Objects.equals(ui,o.ui)&&Objects.equals(row,o.row);
        }
        boolean sameGraph(SeekFrame o){return o!=null&&screen.activity==o.screen.activity&&screen.host==o.screen.host&&screen.controller==o.screen.controller&&db==o.db;}
    }
    private SeekFrame seekInspect(SettingsObserver s,Activity home)throws Exception{
        SettingsFrame screen=settingsInspect(s,home,SETTINGS_GENERAL);
        if(screen==null)return null;
        final SeekFrame[] result={null};
        onMainChecked(()->{
            if(s.resumed.get()!=screen.activity||!screen.activity.hasWindowFocus())return;
            Object vm=screen.leaf.getClass().getMethod("c2").invoke(screen.leaf);
            require("com.shabakaty.downloader.rb".equals(vm.getClass().getName()),"actual original AppSettingsViewModel");
            Object repository=vm.getClass().getField("f").get(vm);
            require("com.shabakaty.downloader.n24".equals(repository.getClass().getName())&&"-_GUEST_-".equals(repository.getClass().getMethod("h").invoke(repository)),"original anonymous guest only");
            Object daoOwner=repository.getClass().getField("a").get(repository);
            require("com.shabakaty.downloader.n34".equals(daoOwner.getClass().getName()),"actual settings repository");
            Object dao=daoOwner.getClass().getField("e").get(daoOwner);
            require("com.shabakaty.downloader.v24".equals(dao.getClass().getName()),"actual settings DAO");
            Object room=dao.getClass().getField("a").get(dao);
            require("com.shabakaty.cinemana.data.db.AppDatabase_Impl".equals(room.getClass().getName()),"actual AppDatabase");
            Object db=room.getClass().getField("a").get(room);
            Class<?> sql=Class.forName("com.shabakaty.downloader.yh4",false,home.getClassLoader());
            require(db!=null&&sql.isInstance(db)&&(Boolean)sql.getMethod("isOpen").invoke(db),"already-open original Room connection");
            android.view.View v=(android.view.View)screen.leaf.getClass().getMethod("getView").invoke(screen.leaf);
            android.view.View row=v.findViewById(settingsId(screen.activity,"settings_seek_period","id"));
            require(row instanceof android.widget.TextView,"actual original seek-period text control");
            Rect hit=settingsBounds(row);
            if(hit==null||hit.left<0||hit.top<0)return;
            int min=(int)Math.ceil(24*row.getResources().getDisplayMetrics().density);
            if(hit.width()<min||hit.height()<min)return;
            SeekFrame f=new SeekFrame();f.screen=screen;f.db=db;f.row=hit;
            f.model=(Integer)vm.getClass().getMethod("l").invoke(vm);
            require(seekAllowed(f.model),"source-defined seek choice");
            String label=((android.widget.TextView)row).getText().toString();
            f.label=label.equals(screen.activity.getResources().getQuantityString(0x7f100005,f.model,f.model));
            f.ui=settingsHash(label);result[0]=f;
        });
        SeekFrame f=result[0];if(f==null)return null;
        require(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper(),"SQL observation off main");
        Class<?> sql=Class.forName("com.shabakaty.downloader.yh4",false,home.getClassLoader());
        try(android.database.Cursor cursor=(android.database.Cursor)sql.getMethod("y0",String.class).invoke(f.db,SEEK_SQL)){
            require(cursor.getColumnCount()==14&&cursor.getCount()==1&&cursor.moveToFirst()&&"-_GUEST_-".equals(cursor.getString(0))&&cursor.getType(1)==android.database.Cursor.FIELD_TYPE_INTEGER,"exact one original guest settings row");
            f.stored=cursor.getInt(1);require(seekAllowed(f.stored),"stored original seek value");
            StringBuilder other=new StringBuilder();
            for(int i=2;i<14;i++){
                String v=cursor.getString(i);require(v!=null&&v.length()<=256,"bounded other guest setting");
                other.append(i).append(':').append(cursor.getType(i)).append(':').append(v.length()).append(':').append(v).append(';');
            }
            f.other=settingsHash(other.toString());
        }
        SettingsFrame after=settingsInspect(s,home,SETTINGS_GENERAL);
        return screen.same(after)?f:null;
    }
    private void seekLog(String marker,String mode,String phase,SeekFrame f){
        SettingsFrame a=f.screen;
        Log.i(TAG,marker+" mode="+mode+" phase="+phase+" activity="+nestedId(a.activity)+" host="+nestedId(a.host)+" controller="+nestedId(a.controller)+" leaf="+nestedId(a.leaf)+" db="+nestedId(f.db)+" model="+f.model+" stored="+f.stored+" label="+f.label+" other="+f.other+" ui="+f.ui+" values="+a.values+" row="+f.row);
    }
    private void seekCapture(String mode,String phase)throws Exception{
        require(mode.matches("legacy|compose")&&phase.matches("[a-z-]+"),"bounded seek capture label");
        shell("screencap -p /data/local/tmp/cp-home-seek-"+mode+"-"+phase+".png");
    }
    private SeekFrame seekAwait(SettingsObserver s,Activity home,String mode,String phase,int expected,SeekFrame base)throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;SeekFrame prev=null;int stable=0;
        do{
            seekOffline(home,mode,phase);
            SeekFrame f=seekInspect(s,home);
            if(f!=null){
                if(base!=null)require(f.sameGraph(base)&&f.other.equals(base.other),"same original settings connection/graph and all other stored settings unchanged");
                seekLog("CP_HOME_SEEK_SAMPLE",mode,phase,f);
                boolean ready=f.label&&f.model==f.stored&&(expected<0||f.model==expected);
                stable=ready?(f.same(prev)?stable+1:1):0;
                if(stable>=3){
                    avatarRequireUnobstructedFirstTap();requireFocused(SETTINGS_ACTIVITY);
                    seekLog("CP_HOME_SEEK_FRAME",mode,phase,f);seekCapture(mode,phase);
                    SeekFrame after=seekInspect(s,home);require(f.same(after),"actual committed value and UI unchanged after capture");
                    seekLog("CP_HOME_SEEK_CAPTURE",mode,phase,after);
                    return after;
                }
            }else stable=0;
            prev=f;SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("original seek value not stably committed "+mode+"/"+phase);
    }
    private static final class SeekDialog{
        Rect current,target;
        int selected,requested;
        boolean same(SeekDialog d){return d!=null&&selected==d.selected&&requested==d.requested&&current.equals(d.current)&&target.equals(d.target);}
    }
    private SeekDialog seekDialog(SettingsObserver s,SeekFrame f,int target)throws Exception{
        if(s.resumed.get()!=f.screen.activity||f.screen.activity.hasWindowFocus())return null;
        require(getUiAutomation().clearCache(),"fresh actual seek-dialog tree");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root==null)return null;
        try{
            if(!PKG.equals(str(root.getPackageName()))||lifeOptionalUpdateVisible(root))return null;
            java.util.List<AccessibilityNodeInfo> rows=root.findAccessibilityNodeInfosByViewId("android:id/text1");
            SeekDialog d=new SeekDialog();d.requested=target;int checked=0,seen=0;
            try{
                for(AccessibilityNodeInfo row:rows){
                    if(!row.isVisibleToUser())continue;
                    String value=str(row.getText());if(!value.matches("[0-9]{1,2}"))return null;
                    int n=Integer.parseInt(value);if(!seekAllowed(n)||!row.isCheckable()||!row.isEnabled()||!"android.widget.CheckedTextView".equals(str(row.getClassName())))return null;
                    int bit=0;for(int i=0;i<SEEK_OPTIONS.length;i++)if(n==SEEK_OPTIONS[i])bit=1<<i;
                    require((seen&bit)==0,"unique actual dialog choice");seen|=bit;
                    Rect r=new Rect();row.getBoundsInScreen(r);
                    int min=(int)Math.ceil(24*f.screen.activity.getResources().getDisplayMetrics().density);
                    if(r.left<0||r.top<0||r.width()<min||r.height()<min)return null;
                    if(row.isChecked()){checked++;d.selected=n;d.current=r;}
                    if(n==target)d.target=r;
                }
            }finally{for(AccessibilityNodeInfo row:rows)row.recycle();}
            if(checked!=1||d.selected!=f.model||d.current==null||d.target==null||d.selected==target||Rect.intersects(d.current,d.target))return null;
            return d;
        }finally{root.recycle();}
    }
    private void seekTap(String mode,String action,Rect r)throws Exception{
        require(r!=null&&!r.isEmpty()&&r.left>=0&&r.top>=0,"actual bounded physical seek target");
        Log.i(TAG,"CP_HOME_SEEK_INPUT mode="+mode+" action="+action+" kind=tap once=true bounds="+r);
        shell("input tap "+r.centerX()+" "+r.centerY());
    }
    private void seekChoose(SettingsObserver s,Activity home,String mode,String phase,SeekFrame before,int target)throws Exception{
        seekOffline(home,mode,"open-"+phase);
        require(seekAllowed(target)&&target!=before.model&&before.same(seekInspect(s,home)),"exact actual seek frame before one open tap");
        avatarRequireUnobstructedFirstTap();requireFocused(SETTINGS_ACTIVITY);seekTap(mode,"open-"+phase,before.row);
        long deadline=SystemClock.elapsedRealtime()+12000;SeekDialog prev=null;int stable=0;
        do{
            SeekDialog d=seekDialog(s,before,target);
            stable=d!=null?(d.same(prev)?stable+1:1):0;
            if(stable>=3){
                seekCapture(mode,"dialog-"+phase);
                require(d.same(seekDialog(s,before,target)),"same actual checked and target dialog rows after capture");
                seekOffline(home,mode,"choose-"+phase);
                require(d.same(seekDialog(s,before,target)),"same actual dialog immediately before selection");
                Log.i(TAG,"CP_HOME_SEEK_DIALOG mode="+mode+" phase="+phase+" selected="+d.selected+" target="+target+" current="+d.current+" hit="+d.target+" stable=3");
                seekTap(mode,"choose-"+phase,d.target);return;
            }
            prev=d;SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("actual checked seek dialog and visible target not verified "+mode+"/"+phase);
    }
    private void seekRoundtrip(SettingsObserver s,Activity home,String mode,SettingsFrame originalList,SettingsFrame general)throws Exception{
        SeekFrame base=seekAwait(s,home,mode,"baseline",-1,null);
        require(base.screen.same(general),"actual original general baseline");
        int changed=base.model==10?15:10;
        seekChoose(s,home,mode,"change",base,changed);
        SeekFrame after=seekAwait(s,home,mode,"changed",changed,base);
        require(after.screen.leaf==base.screen.leaf&&!after.ui.equals(base.ui),"same original general leaf, new visible value");
        seekOffline(home,mode,"back-for-reopen");
        require(after.same(seekInspect(s,home)),"same committed value before Back");
        avatarRequireUnobstructedFirstTap();requireFocused(SETTINGS_ACTIVITY);
        Log.i(TAG,"CP_HOME_SEEK_INPUT mode="+mode+" action=back-for-reopen kind=back once=true");
        shell("input keyevent 4");
        long deadline=SystemClock.elapsedRealtime()+15000;SettingsFrame prev=null;int stable=0;boolean reopened=false;
        do{
            SettingsFrame f=settingsInspect(s,home,SETTINGS_LIST);
            if(f!=null){
                require(f.activity==originalList.activity&&f.controller==originalList.controller&&f.host==originalList.host&&f.values.equals(originalList.values),"same original list and measured values");
                stable=f.same(prev)?stable+1:1;
                if(stable>=3){
                    seekOffline(home,mode,"reopen-general");
                    avatarRequireUnobstructedFirstTap();requireFocused(SETTINGS_ACTIVITY);
                    require(f.same(settingsInspect(s,home,SETTINGS_LIST)),"same actual general row before reentry");
                    Log.i(TAG,"CP_HOME_SEEK_REOPEN_ROW mode="+mode+" activity="+nestedId(f.activity)+" host="+nestedId(f.host)+" controller="+nestedId(f.controller)+" row="+f.row+" stable=3");
                    seekTap(mode,"reopen-general",f.row);reopened=true;break;
                }
            }else stable=0;
            prev=f;SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        require(reopened,"actual general reentry");
        SeekFrame again=seekAwait(s,home,mode,"reopened",changed,base);
        require(again.screen.leaf!=after.screen.leaf&&again.ui.equals(after.ui)&&again.screen.values.equals(after.screen.values),"new original general leaf with committed value");
        seekChoose(s,home,mode,"restore",again,base.model);
        SeekFrame restored=seekAwait(s,home,mode,"restored",base.model,base);
        require(restored.screen.leaf==again.screen.leaf&&restored.ui.equals(base.ui)&&restored.screen.values.equals(base.screen.values),"exact original committed/displayed value restored");
        Log.i(TAG,"CP_HOME_SEEK_ROUNDTRIP mode="+mode+" original="+base.model+" changed="+changed+" restored="+restored.stored+" other="+base.other+" db="+nestedId(base.db)+" sameGraph=true reopenedLeaf=true");
    }
