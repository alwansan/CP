    private static final String AVATAR_EDITOR="com.shabakaty.cinemana.local.LocalAccountActivity";
    private static final String AVATAR_FILE="CP-Dock-Avatar-164.png";
    private static final String AVATAR_PASS="CP_HOME_LOCAL_AVATAR_PASS originalEditor=observed systemPicker=observed saved=verified sameHome=true ownerPixels=verified composePixels=verified rollbackPixels=verified taps=1";
    private final java.util.concurrent.atomic.AtomicReference<Activity> editor=new java.util.concurrent.atomic.AtomicReference<>();
    private final Application.ActivityLifecycleCallbacks editorObserver=new Application.ActivityLifecycleCallbacks(){
        public void onActivityCreated(Activity a,Bundle b){if(AVATAR_EDITOR.equals(a.getClass().getName()))editor.set(a);}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){}
        public void onActivityPaused(Activity a){}
        public void onActivityStopped(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        public void onActivityDestroyed(Activity a){editor.compareAndSet(a,null);}
    };
    private void avatarCapture(String label)throws Exception{
        require(label.matches("[a-z-]+"),"bounded avatar capture name");
        shell("screencap -p /data/local/tmp/cp-home-avatar-"+label+".png");
    }
    private void avatarNodes(AccessibilityNodeInfo n,String pkg,String label,int depth,int[] budget,List<AccessibilityNodeInfo> hits){
        require(depth<=40&&budget[0]-->0,"bounded avatar accessibility tree");
        Rect b=new Rect();n.getBoundsInScreen(b);
        if(pkg.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&!b.isEmpty()&&
            (label.equals(str(n.getText()))||label.equals(str(n.getContentDescription()))))
            hits.add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{avatarNodes(child,pkg,label,depth+1,budget,hits);}finally{child.recycle();}
        }
    }
    private AccessibilityNodeInfo avatarUnique(AccessibilityNodeInfo root,String pkg,String label){
        List<AccessibilityNodeInfo> hits=new ArrayList<>();
        try{
            avatarNodes(root,pkg,label,0,new int[]{2048},hits);
            if(hits.size()!=1)return null;
            return AccessibilityNodeInfo.obtain(hits.get(0));
        }finally{for(AccessibilityNodeInfo n:hits)n.recycle();}
    }
    private void avatarAction(AccessibilityNodeInfo node,String pkg,String label)throws Exception{
        AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain(node);
        try{
            for(int i=0;i<5&&n!=null;i++){
                Rect b=new Rect();n.getBoundsInScreen(b);
                if(pkg.equals(str(n.getPackageName()))&&n.isEnabled()&&n.isVisibleToUser()&&
                    n.isClickable()&&!b.isEmpty()&&n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)){
                    Log.i(TAG,"CP_HOME_AVATAR_ACTION label="+label+" once=true bounds="+b);
                    require(n.performAction(AccessibilityNodeInfo.ACTION_CLICK),"single avatar UI action rejected "+label);
                    return;
                }
                AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
            }
            throw new AssertionError("no visible click action "+label);
        }finally{if(n!=null)n.recycle();}
    }
    private void avatarAppClick(String activity,String label)throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;
        do{
            require(getUiAutomation().clearCache(),"fresh avatar accessibility cache");
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{
                if(PKG.equals(str(root.getPackageName()))){
                    AccessibilityNodeInfo hit=avatarUnique(root,PKG,label);
                    if(hit!=null)try{
                        requireFocused(activity);
                        avatarAction(hit,PKG,label);return;
                    }finally{hit.recycle();}
                }
            }finally{root.recycle();}
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("missing unique actual avatar UI target "+label);
    }
    private boolean avatarSystemFocus(String pkg)throws Exception{
        for(String l:shell("dumpsys window displays").split("\n"))
            if(l.contains("mCurrentFocus=")&&l.contains(" "+pkg+"/"))return true;
        return false;
    }
    private boolean notificationDenied=false;
    private void optionalEditorNotification(AccessibilityNodeInfo root,Context ctx)throws Exception{
        String pkg=str(root.getPackageName());
        if(notificationDenied||editor.get()==null||
            !Arrays.asList("com.google.android.permissioncontroller","com.android.permissioncontroller").contains(pkg))return;
        List<AccessibilityNodeInfo> title=root.findAccessibilityNodeInfosByViewId(pkg+":id/permission_message");
        List<AccessibilityNodeInfo> deny=root.findAccessibilityNodeInfosByViewId(pkg+":id/permission_deny_button");
        try{
            if(title.size()!=1||deny.size()!=1)return;
            String message=str(title.get(0).getText());
            String appName=str(ctx.getApplicationInfo().loadLabel(ctx.getPackageManager()));
            AccessibilityNodeInfo button=deny.get(0);
            if(appName.isEmpty()||!message.contains(appName)||!message.toLowerCase(Locale.ROOT).contains("notifications")||
                !pkg.equals(str(title.get(0).getPackageName()))||!title.get(0).isVisibleToUser()||
                !"Don't allow".equals(str(button.getText()))||!avatarSystemFocus(pkg))return;
            avatarAction(button,pkg,"notification-deny");
            notificationDenied=true;
            Log.i(TAG,"CP_HOME_AVATAR_NOTIFICATION_DENIED userChoice=true");
        }finally{for(AccessibilityNodeInfo n:title)n.recycle();for(AccessibilityNodeInfo n:deny)n.recycle();}
    }
    private void awaitAvatarEditor(Context ctx)throws Exception{
        long end=SystemClock.elapsedRealtime()+30000;
        do{
            require(getUiAutomation().clearCache(),"fresh editor tree");
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{
                optionalEditorNotification(root,ctx);
                if(PKG.equals(str(root.getPackageName()))&&editor.get()!=null){
                    AccessibilityNodeInfo n=avatarUnique(root,PKG,"تغيير الصورة");
                    if(n!=null)try{
                        if(avatarSystemFocus(PKG)){requireFocused(AVATAR_EDITOR);return;}
                    }finally{n.recycle();}
                }
            }finally{root.recycle();}
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("original local editor not ready");
    }
    // Session 165: actual DocumentsUI grid exposes the filename only as a
    // composite content description with byte count and local display time.
    // The adjacent preview button is a separate action; never click it.
    private static final Pattern AVATAR_GRID_LABEL=Pattern.compile(
        Pattern.quote(AVATAR_FILE)+", 222 B, (?:0?[1-9]|1[0-2]):[0-5][0-9][\\p{Zs} ]+(?:AM|PM)");
    private boolean avatarGridLabel(String value){return AVATAR_GRID_LABEL.matcher(value).matches();}
    private void avatarGridGuardSelfTest(){
        require(avatarGridLabel(AVATAR_FILE+", 222 B, 10:37\u202fAM"),"observed grid label");
        require(avatarGridLabel(AVATAR_FILE+", 222 B, 1:04 PM"),"same fixture different time");
        for(String value:new String[]{AVATAR_FILE,AVATAR_FILE+", 223 B, 10:37 AM",
            "other-"+AVATAR_FILE+", 222 B, 10:37 AM",AVATAR_FILE+".bak, 222 B, 10:37 AM",
            "Preview the file "+AVATAR_FILE,AVATAR_FILE+", 222 B, 10:37 AM extra"})
            require(!avatarGridLabel(value),"reject nonexact fixture metadata");
        Log.i(TAG,"CP_HOME_AVATAR_GRID_GUARD_PASS assertions=8");
    }
    private void avatarGridNodes(AccessibilityNodeInfo n,String pkg,int depth,int[] budget,List<AccessibilityNodeInfo> hits){
        require(depth<=40&&budget[0]-->0,"bounded document tile tree");
        Rect b=new Rect();n.getBoundsInScreen(b);
        if(pkg.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&!b.isEmpty()&&
            avatarGridLabel(str(n.getContentDescription()))&&!str(n.getViewIdResourceName()).endsWith(":id/preview_icon"))
            hits.add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{avatarGridNodes(child,pkg,depth+1,budget,hits);}finally{child.recycle();}
        }
    }
    private boolean exactAvatarPickerFocus(String pkg)throws Exception{
        if(!Arrays.asList("com.google.android.documentsui","com.android.documentsui").contains(pkg))return false;
        String component=pkg+"/com.android.documentsui.picker.PickActivity";
        boolean window=false,activity=false;
        for(String line:shell("dumpsys window displays").split("\\n")){
            boolean exact=line.contains(" "+component+"}")||line.contains(" "+component+" ");
            if(exact&&line.contains("mCurrentFocus="))window=true;
            if(exact&&line.contains("mFocusedApp="))activity=true;
        }
        return window&&activity;
    }
    private static final class AvatarGridFrame{
        final Rect tile,preview,sample;final String description;final int x,y;
        AvatarGridFrame(Rect t,Rect p,String d,int x,int y){tile=new Rect(t);preview=new Rect(p);description=d;this.x=x;this.y=y;sample=new Rect(x-8,y-8,x+8,y+8);}
        boolean same(AvatarGridFrame o){return o!=null&&tile.equals(o.tile)&&preview.equals(o.preview)&&description.equals(o.description)&&x==o.x&&y==o.y;}
    }
    private AvatarGridFrame avatarGridFrame(AccessibilityNodeInfo root,String pkg)throws Exception{
        List<AccessibilityNodeInfo> hits=new ArrayList<>();
        AccessibilityNodeInfo header=null,preview=null;
        try{
            avatarGridNodes(root,pkg,0,new int[]{2048},hits);
            if(hits.size()!=1)return null;
            header=avatarUnique(root,pkg,"Images in Downloads");
            preview=avatarUnique(root,pkg,"Preview the file "+AVATAR_FILE);
            if(header==null||preview==null||
                !(pkg+":id/header_title").equals(str(header.getViewIdResourceName()))||
                !(pkg+":id/preview_icon").equals(str(preview.getViewIdResourceName()))||
                !preview.isEnabled()||!preview.isClickable())return null;
            Rect tile=new Rect(),button=new Rect(),heading=new Rect();
            hits.get(0).getBoundsInScreen(tile);preview.getBoundsInScreen(button);header.getBoundsInScreen(heading);
            if(tile.width()<80||tile.height()<80||button.isEmpty()||!tile.contains(button)||tile.top<heading.bottom)return null;
            int x=tile.left+tile.width()/4,y=tile.top+tile.height()*3/4;
            AvatarGridFrame frame=new AvatarGridFrame(tile,button,str(hits.get(0).getContentDescription()),x,y);
            if(!tile.contains(frame.sample)||Rect.intersects(button,frame.sample))return null;
            return frame;
        }finally{
            for(AccessibilityNodeInfo n:hits)n.recycle();
            if(header!=null)header.recycle();
            if(preview!=null)preview.recycle();
        }
    }
    private void pickAvatarDocument()throws Exception{
        long end=SystemClock.elapsedRealtime()+30000;
        boolean roots=false,downloads=false;
        AvatarGridFrame previous=null;
        do{
            require(getUiAutomation().clearCache(),"fresh document picker tree");
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            AvatarGridFrame frame=null;
            if(root!=null)try{
                String pkg=str(root.getPackageName());
                if(exactAvatarPickerFocus(pkg)){
                    frame=avatarGridFrame(root,pkg);
                    if(frame!=null&&frame.same(previous)){
                        // Require the actual synthetic color under the planned
                        // tap, not the preview icon or another document.
                        int pixels=screenAvatarPixels(frame.sample);
                        if(pixels>=230){
                            avatarCapture("picker");
                            require(exactAvatarPickerFocus(pkg),"document picker focus before selection");
                            Log.i(TAG,"CP_HOME_AVATAR_PICKER_TARGET stableFrames=2 filename="+AVATAR_FILE+
                                " bytes=222 tile="+frame.tile+" preview="+frame.preview+" sample="+frame.sample+" pixels="+pixels);
                            Log.i(TAG,"CP_HOME_AVATAR_ACTION label=fixture-document once=true bounds="+frame.tile);
                            Log.i(TAG,"CP_HOME_AVATAR_PICKER_PHYSICAL_TAP x="+frame.x+" y="+frame.y+" once=true");
                            shell("input tap "+frame.x+" "+frame.y);
                            Log.i(TAG,"CP_HOME_AVATAR_PICKER_PASS exactFixture=true systemDocuments=true");
                            return;
                        }
                    }
                    // Never navigate away while the unique target is present
                    // and waiting for a fresh matching frame/pixel witness.
                    if(frame==null){
                        if(!downloads){
                            AccessibilityNodeInfo n=avatarUnique(root,pkg,"Downloads");
                            if(n!=null)try{
                                if(n.isClickable()||roots){avatarAction(n,pkg,"documents-downloads");downloads=true;}
                            }finally{n.recycle();}
                        }
                        if(!downloads&&!roots){
                            AccessibilityNodeInfo n=avatarUnique(root,pkg,"Show roots");
                            if(n!=null)try{avatarAction(n,pkg,"documents-roots");roots=true;}finally{n.recycle();}
                        }
                    }
                }
            }finally{root.recycle();}
            previous=frame;
            SystemClock.sleep(300);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("fixture grid identity/pixels not ready in original system document picker");
    }
    private String localProfileValue(String method)throws Exception{
        require(Arrays.asList("name","avatar").contains(method),"read-only local profile getter");
        Object value=Class.forName("com.shabakaty.cinemana.local.LocalRuntime").getMethod(method).invoke(null);
        require(value instanceof String,"original profile value type");return (String)value;
    }
    private int avatarPixels(android.graphics.Bitmap bitmap,Rect area){
        Rect b=new Rect(area);require(b.intersect(0,0,bitmap.getWidth(),bitmap.getHeight()),"avatar pixel area");
        int[] pixels=new int[b.width()*b.height()];
        bitmap.getPixels(pixels,0,b.width(),b.left,b.top,b.width(),b.height());
        int count=0;
        for(int p:pixels)if(android.graphics.Color.red(p)>180&&android.graphics.Color.green(p)<90&&android.graphics.Color.blue(p)>100)count++;
        return count;
    }
    private int screenAvatarPixels(Rect area){
        android.graphics.Bitmap bitmap=getUiAutomation().takeScreenshot();
        require(bitmap!=null,"actual avatar screen capture");
        try{return avatarPixels(bitmap,area);}finally{bitmap.recycle();}
    }
    private android.widget.ImageView editorAvatar(android.view.View v,int depth){
        if(depth>24)return null;
        if(v instanceof android.widget.ImageView&&"صورة الحساب".equals(str(v.getContentDescription())))return (android.widget.ImageView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.ImageView hit=editorAvatar(group.getChildAt(i),depth+1);
                if(hit!=null)return hit;
            }
        }
        return null;
    }
    private int viewAvatarPixels(android.widget.ImageView v){
        if(v==null||v.getWidth()<1||v.getHeight()<1||v.getWidth()>1024||v.getHeight()>1024||v.getDrawable()==null)return 0;
        android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(v.getWidth(),v.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        try{v.draw(new android.graphics.Canvas(image));return avatarPixels(image,new Rect(0,0,image.getWidth(),image.getHeight()));}
        finally{image.recycle();}
    }
    private void awaitEditorPreview()throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;
        do{
            final int[] pixels={0};
            onMainChecked(()->{
                Activity a=editor.get();
                if(a!=null&&a.hasWindowFocus())pixels[0]=viewAvatarPixels(editorAvatar(a.getWindow().getDecorView(),0));
            });
            if(pixels[0]>=500){
                requireFocused(AVATAR_EDITOR);
                require(localProfileValue("avatar").isEmpty(),"preview must not persist before Save");
                Log.i(TAG,"CP_HOME_AVATAR_EDITOR_PREVIEW_PASS pixels="+pixels[0]+" notSaved=true");
                return;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("actual original editor preview missing synthetic pixels");
    }
    private void awaitAvatarSaved(String name)throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;
        do{
            String value=localProfileValue("avatar");
            if(!value.isEmpty()){
                Uri uri=Uri.parse(value);
                require("file".equals(uri.getScheme())&&uri.getPath()!=null,"original local image URI");
                File file=new File(uri.getPath()).getCanonicalFile();
                File privateRoot=new File(getTargetContext().getFilesDir(),"data/local-account").getCanonicalFile();
                File sharedRoot=new File(Environment.getExternalStorageDirectory(),"Cinemana/work/data/local-account").getCanonicalFile();
                require(privateRoot.equals(file.getParentFile())||sharedRoot.equals(file.getParentFile()),"original local profile directory only");
                require(file.getName().matches("avatar-[0-9a-f]{16}\\.jpg")&&file.length()>0&&file.length()<=1024*1024,"bounded derived local image");
                byte[] bytes=java.nio.file.Files.readAllBytes(file.toPath());
                byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
                StringBuilder prefix=new StringBuilder();
                for(int i=0;i<8;i++)prefix.append(String.format(Locale.ROOT,"%02x",hash[i]&255));
                require(file.getName().equals("avatar-"+prefix+".jpg"),"original derived image content hash");
                android.graphics.Bitmap decoded=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                require(decoded!=null,"saved original JPEG decoded");
                try{require(decoded.getWidth()==96&&decoded.getHeight()==96&&avatarPixels(decoded,new Rect(0,0,96,96))>=7000,"saved synthetic image pixels");}
                finally{decoded.recycle();}
                require(name.equals(localProfileValue("name")),"local profile name unchanged");
                Log.i(TAG,"CP_HOME_AVATAR_STORE_PASS jpeg=96x96 contentHash=verified nameUnchanged=true");
                return;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("original profile save not observed");
    }
    // Session 167: exact candidate source audit of the original Fresco
    // owner. Observe only fixed, source-pinned fields on the main thread.
    // No controller/hierarchy method calls, URI logging, listener changes,
    // drawable visibility/tint writes, duplicate image load or profile write.
    private Object avatarOwnerField(Object target,String declaring,String field)throws Exception{
        Class<?> type=Class.forName(declaring);
        require(target!=null&&type.isInstance(target),"exact original avatar diagnostic type");
        return type.getField(field).get(target);
    }
    private String avatarDrawableState(android.graphics.drawable.Drawable drawable){
        return drawable==null?"none":drawable.getClass().getSimpleName()+",visible:"+drawable.isVisible()+
            ",alpha:"+drawable.getAlpha()+",filter:"+(drawable.getColorFilter()==null?"none":drawable.getColorFilter().getClass().getSimpleName())+
            ",bounds:"+drawable.getBounds().width()+"x"+drawable.getBounds().height();
    }
    private void avatarOwnerSnapshot(MountedHome h,String phase)throws Exception{
        require(Arrays.asList("mounted-guest","account-guest","returned-before-draw","mounted-timeout",
            "restored-first","restored-final","mounted-success","rollback-success").contains(phase),"fixed avatar diagnostic phase");
        final String expected=localProfileValue("avatar");
        onMainChecked(()->{
            require(h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same original avatar diagnostic owner");
            String holderType="com.facebook.drawee.view.DraweeHolder";
            String controllerType="com.facebook.drawee.controller.AbstractDraweeController";
            Object holder=avatarOwnerField(h.avatar,"com.facebook.drawee.view.DraweeView","t");
            Object hierarchy=avatarOwnerField(holder,holderType,"d");
            Object controller=avatarOwnerField(holder,holderType,"e");
            Object root=hierarchy==null?null:avatarOwnerField(hierarchy,"com.facebook.drawee.generic.GenericDraweeHierarchy","d");
            android.graphics.drawable.Drawable viewDrawable=h.avatar.getDrawable();
            String detail="controller=none";
            if(controller!=null){
                Object request=avatarOwnerField(controller,"com.facebook.drawee.backends.pipeline.PipelineDraweeController","I");
                Object uri=request==null?null:avatarOwnerField(request,"com.facebook.imagepipeline.request.ImageRequest","b");
                Object actual=avatarOwnerField(controller,controllerType,"t");
                detail="controller=present controllerId="+System.identityHashCode(controller)+
                    " uriMatchesSaved="+(!expected.isEmpty()&&uri instanceof Uri&&Uri.parse(expected).equals(uri))+
                    " requestPresent="+(request!=null)+
                    " controllerAttached="+avatarOwnerField(controller,controllerType,"l")+
                    " submitted="+avatarOwnerField(controller,controllerType,"m")+
                    " failed="+avatarOwnerField(controller,controllerType,"n")+
                    " resultPresent="+(avatarOwnerField(controller,controllerType,"r")!=null)+
                    " hierarchyMatches="+(avatarOwnerField(controller,controllerType,"h")==hierarchy)+
                    " actualDrawable="+avatarDrawableState((android.graphics.drawable.Drawable)actual);
            }
            Log.i(TAG,"CP_HOME_AVATAR_OWNER_STATE phase="+phase+
                " homeId="+System.identityHashCode(h.activity)+" avatarId="+System.identityHashCode(h.avatar)+
                " requests="+h.requests+" stored="+(!expected.isEmpty())+
                " navChildren="+h.nav.getChildCount()+" legacyVisibility="+h.legacy.getVisibility()+
                " attached="+h.avatar.isAttachedToWindow()+" shown="+h.avatar.isShown()+
                " windowVisibility="+h.avatar.getWindowVisibility()+" viewVisibility="+h.avatar.getVisibility()+
                " viewAlpha="+h.avatar.getAlpha()+" imageAlpha="+h.avatar.getImageAlpha()+
                " size="+h.avatar.getWidth()+"x"+h.avatar.getHeight()+
                " tintPresent="+(h.avatar.getImageTintList()!=null)+
                " viewFilter="+(h.avatar.getColorFilter()==null?"none":h.avatar.getColorFilter().getClass().getSimpleName())+
                " rootIsViewDrawable="+(root!=null&&root==viewDrawable)+
                " holderAttached="+avatarOwnerField(holder,holderType,"a")+
                " holderViewAttached="+avatarOwnerField(holder,holderType,"b")+
                " holderDrawableVisible="+avatarOwnerField(holder,holderType,"c")+
                " viewDrawable="+avatarDrawableState(viewDrawable)+" "+detail);
        });
    }
    // Session 169: real success must prove the original loaded image owner
    // as well as pixels. Retain references only for this short observation,
    // never mutate or invoke the controller. Compare real identity, not hash.
    private Object loadedAvatarController, loadedAvatarResult;
    private android.graphics.drawable.Drawable loadedAvatarRoot, loadedAvatarActual;
    private void avatarLoadedOwnerWitness(MountedHome h,boolean restored)throws Exception{
        final String expected=localProfileValue("avatar");
        require(!expected.isEmpty(),"saved synthetic profile only");
        onMainChecked(()->{
            require(h.requests==1&&h.avatar.getParent()==h.nav.findViewById(h.ids[4])&&
                h.avatar.isAttachedToWindow()&&h.avatar.getWindowVisibility()==android.view.View.VISIBLE,
                "same attached original avatar and one route request");
            require(h.nav.getChildCount()==(restored?1:2)&&h.legacy.getVisibility()==
                (restored?android.view.View.VISIBLE:android.view.View.INVISIBLE)&&
                h.avatar.isShown()==restored,"exact original visibility boundary");
            String holderType="com.facebook.drawee.view.DraweeHolder";
            String controllerType="com.facebook.drawee.controller.AbstractDraweeController";
            Object holder=avatarOwnerField(h.avatar,"com.facebook.drawee.view.DraweeView","t");
            Object hierarchy=avatarOwnerField(holder,holderType,"d");
            Object controller=avatarOwnerField(holder,holderType,"e");
            android.graphics.drawable.Drawable root=(android.graphics.drawable.Drawable)
                avatarOwnerField(hierarchy,"com.facebook.drawee.generic.GenericDraweeHierarchy","d");
            require(root!=null&&root==h.avatar.getDrawable()&&root.isVisible()&&controller!=null&&
                avatarOwnerField(controller,controllerType,"h")==hierarchy,"actual visible original root/hierarchy");
            for(String f:Arrays.asList("a","b","c"))
                require(Boolean.TRUE.equals(avatarOwnerField(holder,holderType,f)),"actual holder "+f);
            require(Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"l"))&&
                Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"m"))&&
                Boolean.FALSE.equals(avatarOwnerField(controller,controllerType,"n")),"original attached submitted successful controller");
            Object request=avatarOwnerField(controller,"com.facebook.drawee.backends.pipeline.PipelineDraweeController","I");
            Object uri=avatarOwnerField(request,"com.facebook.imagepipeline.request.ImageRequest","b");
            require(uri instanceof Uri&&Uri.parse(expected).equals(uri),"original request exact saved URI");
            Object result=avatarOwnerField(controller,controllerType,"r");
            android.graphics.drawable.Drawable actual=(android.graphics.drawable.Drawable)avatarOwnerField(controller,controllerType,"t");
            require(result!=null&&actual!=null&&actual.isVisible(),"original decoded image present");
            require(root.getCallback()!=null&&(root.getCallback()==h.avatar)==restored,
                "mounted callback chained, restored callback direct original ImageView");
            if(restored){
                require(controller==loadedAvatarController&&root==loadedAvatarRoot&&result==loadedAvatarResult&&actual==loadedAvatarActual,
                    "same loaded controller, root, result and drawable after foreground close");
            }else{
                require(loadedAvatarController==null&&loadedAvatarResult==null&&loadedAvatarRoot==null&&loadedAvatarActual==null,
                    "one mounted loaded owner witness");
                loadedAvatarController=controller;loadedAvatarRoot=root;loadedAvatarResult=result;loadedAvatarActual=actual;
            }
            Log.i(TAG,"CP_HOME_AVATAR_LOADED_OWNER phase="+(restored?"restored":"mounted")+
                " homeId="+System.identityHashCode(h.activity)+" avatarId="+System.identityHashCode(h.avatar)+
                " controllerId="+System.identityHashCode(controller)+" rootId="+System.identityHashCode(root)+
                " resultId="+System.identityHashCode(result)+" actualId="+System.identityHashCode(actual)+
                " requests=1 uriMatchesSaved=true attached=true submitted=true resultPresent=true callback="+
                (restored?"original":"chained")+" legacyVisibility="+h.legacy.getVisibility());
        });
    }
    // Only after the original mounted pixel gate has failed: restore the
    // same original controller, then allow its natural visible draw/attach
    // path to run. No second input or explicit image request. This cannot
    // convert the mounted failure into a success.
    private void avatarObserveFailedRollback(MountedHome h,HomeDockObserver observer)throws Exception{
        require(observer.resumed.get()==h.activity&&h.requests==1,"same actual Home before diagnostic restore");
        onMainChecked(()->h.handle.close());
        onMainChecked(()->require(h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&h.legacy.isShown()&&
            h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"diagnostic same original controller/avatar restored"));
        HomeDockState restored=awaitHomeDock(observer,4,"avatar-diagnostic-restored");
        avatarOwnerSnapshot(h,"restored-first");
        int first=screenAvatarPixels(restored.bounds[4]);
        avatarCapture("diagnostic-restored-first");
        long deadline=SystemClock.elapsedRealtime()+15000;
        int pixels=first;
        do{
            HomeDockState state=inspectHomeDock(observer);
            require(state!=null&&state.selected==4&&observer.resumed.get()==h.activity,"actual original account remains selected");
            pixels=screenAvatarPixels(state.bounds[4]);
            if(pixels>=100)break;
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        requireFocused(HOME);
        avatarOwnerSnapshot(h,"restored-final");
        avatarCapture("diagnostic-restored-final");
        Log.i(TAG,"CP_HOME_AVATAR_RESTORED_DIAGNOSTIC firstPixels="+first+" finalPixels="+pixels+
            " sameHome=true requests=1 originalOnly=true mountedFailureRetained=true");
    }
    private void awaitMountedAvatarPixels(MountedHome h,Rect account)throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;
        int original=0,compose=0;
        do{
            int[] sample={0};
            onMainChecked(()->{
                require(h.avatar.getParent()==h.nav.findViewById(h.ids[4])&&h.requests==1,"same original avatar and route count");
                sample[0]=viewAvatarPixels(h.avatar);
            });
            original=sample[0];compose=screenAvatarPixels(account);
            if(original>=100&&compose>=100){
                requireFocused(HOME);
                Log.i(TAG,"CP_HOME_AVATAR_MOUNTED_PIXELS_PASS owner="+original+" compose="+compose);
                return;
            }
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<end);
        avatarOwnerSnapshot(h,"mounted-timeout");
        Log.i(TAG,"CP_HOME_AVATAR_MOUNTED_PIXEL_TIMEOUT owner="+original+" compose="+compose);
        throw new AssertionError("actual mounted avatar pixels owner="+original+" compose="+compose);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        int code=Activity.RESULT_CANCELED;
        Application app=null;MountedHome mounted=null;boolean registered=false;
        boolean observeFailedRollback=false;
        HomeDockObserver observer=new HomeDockObserver();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&Build.VERSION.SDK_INT==35&&
                "1".equals(shell("getprop ro.kernel.qemu").trim())&&"x86_64".equals(shell("getprop ro.product.cpu.abi").trim())&&
                "1".equals(shell("settings get global airplane_mode_on").trim()),"fresh offline emulator only");
            app=(Application)ctx.getApplicationContext();
            require("com.shabakaty.cinemana.CinemanaApplication".equals(app.getClass().getName()),"actual owner Application");
            require(android.animation.ValueAnimator.areAnimatorsEnabled(),"motion-enabled avatar gate");
            guardSelfTest();
            avatarGridGuardSelfTest();
            Application tracked=app;
            onMainChecked(()->{tracked.registerActivityLifecycleCallbacks(observer);tracked.registerActivityLifecycleCallbacks(editorObserver);});
            registered=true;
            setStage("avatar-guest");
            openSurfaceHome(ctx,observer);
            awaitHomeDock(observer,0,"avatar-initial-legacy");
            String name=localProfileValue("name");
            require("حسابي".equals(name)&&localProfileValue("avatar").isEmpty(),"refuse existing local profile");
            mounted=mountActualHome(observer);
            final MountedHome h=mounted;
            Rect[] bounds=awaitMountedHome(h,observer,0,0,"life-mounted");
            require(screenAvatarPixels(bounds[4])==0,"guest dock has no synthetic pixels");
            avatarCapture("guest");
            avatarOwnerSnapshot(h,"mounted-guest");
            avatarRequireUnobstructedFirstTap();
            tapMountedHome(bounds,4);
            find("الاعدادات",15000).recycle();
            awaitMountedHome(h,observer,4,1,"avatar-account");
            avatarOwnerSnapshot(h,"account-guest");
            setStage("avatar-original-editor");
            avatarAppClick(HOME,"تعديل");
            awaitAvatarEditor(ctx);
            avatarCapture("editor");
            avatarAppClick(AVATAR_EDITOR,"تغيير الصورة");
            find("اختيار صورة",15000).recycle();
            avatarAppClick(AVATAR_EDITOR,"الملفات");
            setStage("avatar-system-picker");
            pickAvatarDocument();
            setStage("avatar-preview");
            awaitAvatarEditor(ctx);
            awaitEditorPreview();
            avatarCapture("preview");
            setStage("avatar-save");
            avatarAppClick(AVATAR_EDITOR,"حفظ التغييرات");
            awaitAvatarSaved(name);
            awaitAvatarEditor(ctx);
            avatarCapture("saved");
            avatarAppClick(AVATAR_EDITOR,"رجوع");
            setStage("avatar-owner-resume");
            bounds=awaitMountedHome(h,observer,4,1,"avatar-returned");
            require(observer.resumed.get()==h.activity,"same Home Activity after original editor");
            avatarCapture("returned");
            avatarOwnerSnapshot(h,"returned-before-draw");
            observeFailedRollback=true;
            awaitMountedAvatarPixels(h,bounds[4]);
            observeFailedRollback=false;
            avatarOwnerSnapshot(h,"mounted-success");
            avatarLoadedOwnerWitness(h,false);
            avatarCapture("mounted-avatar");
            setStage("avatar-rollback");
            onMainChecked(()->h.handle.close());
            onMainChecked(()->require(h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&h.legacy.isShown()&&
                h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same original controller/avatar restored"));
            HomeDockState restored=awaitHomeDock(observer,4,"avatar-restored");
            long end=SystemClock.elapsedRealtime()+15000;int pixels=0;
            do{pixels=screenAvatarPixels(restored.bounds[4]);if(pixels>=100)break;SystemClock.sleep(250);}while(SystemClock.elapsedRealtime()<end);
            require(pixels>=100,"original restored avatar visible");
            avatarOwnerSnapshot(h,"rollback-success");
            avatarLoadedOwnerWitness(h,true);
            Log.i(TAG,"CP_HOME_AVATAR_ROLLBACK_PIXELS_PASS pixels="+pixels);
            avatarCapture("rollback");
            Log.i(TAG,AVATAR_PASS);
            result.putString("stream",AVATAR_PASS+"\n");
            code=Activity.RESULT_OK;
        }catch(Throwable failure){
            try{avatarCapture("failure");diagnose();}catch(Throwable ignored){}
            if(observeFailedRollback&&mounted!=null)try{
                avatarObserveFailedRollback(mounted,observer);
            }catch(Throwable diagnostic){
                failure.addSuppressed(diagnostic);
                Log.e(TAG,"CP_HOME_AVATAR_RESTORED_DIAGNOSTIC_FAIL",diagnostic);
            }
            Log.e(TAG,"CP_HOME_LOCAL_AVATAR_FAIL",failure);
            result.putString("stream","CP_HOME_LOCAL_AVATAR_FAIL "+Log.getStackTraceString(failure));
        }finally{
            // Never retain original decoded image references beyond this witness.
            loadedAvatarController=null;loadedAvatarResult=null;loadedAvatarRoot=null;loadedAvatarActual=null;
            Throwable cleanup=null;
            final MountedHome h=mounted;
            if(h!=null)try{
                onMainChecked(()->h.handle.close());
                if(code!=Activity.RESULT_OK)avatarCapture("failure-restored");
            }catch(Throwable t){cleanup=t;}
            if(registered)try{
                Application tracked=app;
                onMainChecked(()->{tracked.unregisterActivityLifecycleCallbacks(editorObserver);tracked.unregisterActivityLifecycleCallbacks(observer);});
            }catch(Throwable t){if(cleanup==null)cleanup=t;else cleanup.addSuppressed(t);}
            if(cleanup!=null){
                code=Activity.RESULT_CANCELED;
                result.putString("stream",result.getString("stream")+"\nCP_HOME_AVATAR_CLEANUP_FAIL "+Log.getStackTraceString(cleanup));
                Log.e(TAG,"CP_HOME_AVATAR_CLEANUP_FAIL",cleanup);
            }else Log.i(TAG,"CP_HOME_AVATAR_CLEANUP_COMPLETE beforeFinish=true");
        }
        finish(code,result);
    }
