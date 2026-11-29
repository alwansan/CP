
    // Read-only actual configuration, geometry and layout witnesses.
    private HomeDockObserver fontHomeObserver;
    private SettingsObserver fontSettingsObserver;
    private static final String FONT_PASS="CP_HOME_FONT_PASS scale=1300 dockFrames=9 targets=45 textViews=22 captures=14 inputs=12 rollback=verified";
    private void fontOffline(Activity a)throws Exception{
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.wifi.WifiManager wm=(android.net.wifi.WifiManager)a.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        require(cm!=null&&wm!=null,"actual offline services");
        int airplane=android.provider.Settings.Global.getInt(a.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,-1);
        int wifi=wm.getWifiState(),internet=0,unknown=0;
        boolean active=cm.getActiveNetwork()!=null;
        for(android.net.Network n:cm.getAllNetworks()){
            android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            if(caps==null)unknown++;else if(caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET))internet++;
        }
        require(airplane==1&&wifi==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&!active&&internet==0&&unknown==0,"actual offline font observation");
    }
    private int fontMilli(android.content.Context ctx){
        return Math.round(ctx.getResources().getConfiguration().fontScale*1000);
    }
    private Activity fontObserve(String phase,String component)throws Exception{
        final Activity[] observed={null};
        onMainChecked(()->{
            boolean home=HOME_DOCK_ACTIVITY.equals(component);
            require(home||SETTINGS_ACTIVITY.equals(component),"bounded font component");
            Activity a=home?fontHomeObserver.resumed.get():fontSettingsObserver.resumed.get();
            require(a!=null&&component.equals(a.getClass().getName())&&a.hasWindowFocus()&&!a.isDestroyed()&&!a.isFinishing(),"actual focused activity for "+phase);
            android.view.View decor=a.getWindow().getDecorView();
            int density=a.getResources().getDisplayMetrics().densityDpi;
            require(fontMilli(a)==1300&&fontMilli(decor.getContext())==1300&&density>0,"actual enlarged configuration "+phase);
            fontOffline(a);
            Log.i(TAG,"CP_HOME_FONT_CONFIG phase="+phase+" component="+(home?"home":"settings")+" activity="+nestedId(a)+" fontMilli="+fontMilli(a)+" decorFontMilli="+fontMilli(decor.getContext())+" densityDpi="+density+" offline=true");
            observed[0]=a;
        });
        return observed[0];
    }
    private Rect fontFullBounds(android.view.View v){
        Rect local=new Rect();
        require(v!=null&&v.isShown()&&v.isAttachedToWindow()&&v.getLocalVisibleRect(local)&&
                local.equals(new Rect(0,0,v.getWidth(),v.getHeight()))&&!local.isEmpty(),"actual fully visible bounds");
        int[] xy=new int[2];v.getLocationOnScreen(xy);
        return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());
    }
    private void fontDock(MountedHome h,String stage,int selected,Rect[] bounds)throws Exception{
        Activity a=fontObserve("dock-"+stage,HOME_DOCK_ACTIVITY);
        final Rect[] area={null};
        final int[] density={0},minimum={0};
        onMainChecked(()->{
            android.view.View nav=a.findViewById(settingsId(a,"home_bottom_nav","id"));
            require(nav!=null&&nav.getLayoutDirection()==android.view.View.LAYOUT_DIRECTION_RTL,"actual enlarged RTL dock");
            android.view.View surface=h==null?(android.view.View)nav.getClass().getMethod("getMenuView").invoke(nav):h.nav.getChildAt(1);
            require(fontMilli(surface.getContext())==1300,"actual dock context enlarged");
            area[0]=fontFullBounds(surface);
            density[0]=surface.getResources().getDisplayMetrics().densityDpi;
            require(density[0]==a.getResources().getDisplayMetrics().densityDpi,"same actual dock density");
            minimum[0]=(int)Math.ceil(48.0*density[0]/160.0);
            android.view.Menu menu=(android.view.Menu)nav.getClass().getMethod("getMenu").invoke(nav);
            require(menu.size()==5,"actual original menu");
            for(int i=0;i<5;i++){
                Rect b=bounds[i];
                require(b!=null&&area[0].contains(b)&&b.width()>=minimum[0]&&b.height()>=minimum[0],"full 48dp target "+HOME_DOCK_KEYS[i]);
                if(i>0)require(bounds[i-1].left>=b.right,"actual nonoverlap RTL");
                if(h==null)require(fontFullBounds(nav.findViewById(menu.getItem(i).getItemId())).equals(b),"actual legacy view bounds "+HOME_DOCK_KEYS[i]);
            }
        });
        require(getUiAutomation().clearCache(),"fresh actual enlarged dock tree");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        List<List<AccessibilityNodeInfo>> hits=new ArrayList<>();
        for(int i=0;i<5;i++)hits.add(new ArrayList<>());
        try{
            require(root!=null&&PKG.equals(str(root.getPackageName())),"actual Home accessibility root");
            collectActualHomeTabs(root,area[0],0,new int[]{2048},hits);
            for(int i=0;i<5;i++){
                int matches=0;
                for(AccessibilityNodeInfo n:hits.get(i)){
                    Rect b=new Rect();n.getBoundsInScreen(b);
                    if(!b.equals(bounds[i])||!PKG.equals(str(n.getPackageName()))||!n.isVisibleToUser()||!n.isEnabled())continue;
                    String label=HOME_DOCK_LABELS[i].equals(str(n.getContentDescription()))?str(n.getContentDescription()):str(n.getText());
                    boolean click=n.isClickable(),action=n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                    if(!HOME_DOCK_LABELS[i].equals(label)||n.isSelected()!=(i==selected)||(i!=selected&&(!click||!action)))continue;
                    matches++;
                    Log.i(TAG,"CP_HOME_FONT_TARGET stage="+stage+" mode="+(h==null?"legacy":"compose")+" key="+HOME_DOCK_KEYS[i]+" label="+label+" selected="+n.isSelected()+" clickable="+click+" action="+action+" densityDpi="+density[0]+" minPx="+minimum[0]+" rect="+b+" area="+area[0]);
                }
                require(matches==1,"unique exact visible accessible target "+stage+"/"+HOME_DOCK_KEYS[i]+" count="+matches);
            }
        }finally{if(root!=null)root.recycle();for(List<AccessibilityNodeInfo> list:hits)for(AccessibilityNodeInfo n:list)n.recycle();}
        requireFocused(HOME_DOCK_ACTIVITY);
    }
    private android.widget.TextView fontFindText(android.view.View view,String exact,int[] budget){
        require(view!=null&&budget[0]-->0,"bounded original text hierarchy");
        android.widget.TextView found=null;
        if(view instanceof android.widget.TextView&&view.isShown()&&exact.equals(((android.widget.TextView)view).getText().toString()))
            found=(android.widget.TextView)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.TextView child=fontFindText(group.getChildAt(i),exact,budget);
                if(child!=null){require(found==null,"unique actual original label");found=child;}
            }
        }
        return found;
    }
    private void fontText(String phase,String key,android.view.View view){
        require(view instanceof android.widget.TextView,"actual measured TextView "+phase+"/"+key);
        android.widget.TextView v=(android.widget.TextView)view;
        Rect b=fontFullBounds(v);
        android.text.Layout layout=v.getLayout();
        require(layout!=null&&layout.getLineCount()>0&&layout.getText().length()>0&&fontMilli(v.getContext())==1300,"actual enlarged text layout "+key);
        int width=v.getWidth()-v.getCompoundPaddingLeft()-v.getCompoundPaddingRight();
        int height=v.getHeight()-v.getCompoundPaddingTop()-v.getCompoundPaddingBottom();
        int lines=layout.getLineCount(),ellipsis=0;
        float maxLine=0;
        for(int i=0;i<lines;i++){
            ellipsis+=layout.getEllipsisCount(i);
            float left=layout.getLineLeft(i),right=layout.getLineRight(i);
            require(Float.isFinite(left)&&Float.isFinite(right)&&left>=-1f&&right<=layout.getWidth()+1f,"line fits layout "+key);
            maxLine=Math.max(maxLine,right-left);
        }
        int end=layout.getLineEnd(lines-1),length=layout.getText().length(),textHeight=layout.getHeight();
        Log.i(TAG,"CP_HOME_FONT_TEXT phase="+phase+" key="+key+" fontMilli="+fontMilli(v.getContext())+" length="+length+" end="+end+" lines="+lines+" ellipsis="+ellipsis+" contentW="+width+" contentH="+height+" layoutW="+layout.getWidth()+" layoutH="+textHeight+" maxLine="+maxLine+" rect="+b);
        require(width>0&&height>0&&end==length&&ellipsis==0&&layout.getWidth()<=width+1&&textHeight<=height+1&&maxLine<=width+1,"complete measured text layout "+phase+"/"+key);
    }
    private void fontCaptureAudit(String label,String component)throws Exception{
        Activity a=fontObserve("capture-"+label,component);
        onMainChecked(()->{
            if(label.endsWith("-profile")||label.endsWith("-account-return")){
                android.view.View row=a.findViewById(settingsId(a,"profile_app_settings_item","id"));
                require(row!=null&&row.isShown(),"actual profile settings row");
                fontText(label,"profile-settings",row.findViewById(settingsId(a,"profile_item_title_txt","id")));
            }else if(SETTINGS_ACTIVITY.equals(component)){
                if(label.endsWith("-general")){
                    for(String key:new String[]{"language_chip_arabic","language_chip_english","theme_chip_dark","theme_chip_light","settings_seek_period"})
                        fontText(label,key,a.findViewById(settingsId(a,key,"id")));
                }else{
                    android.view.View row=a.findViewById(settingsId(a,"settings_general_item","id"));
                    fontText(label,"general-row",fontFindText(row,a.getString(settingsId(a,"general_txt","string")),new int[]{128}));
                    fontText(label,"download-count",a.getWindow().getDecorView().findViewWithTag("ca1_download_count"));
                }
            }
        });
    }
