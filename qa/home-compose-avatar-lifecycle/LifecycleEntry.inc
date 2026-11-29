    private static final class LoadedAvatarLifeTrace implements Application.ActivityLifecycleCallbacks {
        final IdentityHashMap<Activity,int[]> events=new IdentityHashMap<>();
        private void mark(Activity a,int slot,String event){
            if(!HOME_DOCK_ACTIVITY.equals(a.getClass().getName()))return;
            int[] counts=events.get(a);
            if(counts==null){counts=new int[7];events.put(a,counts);}
            counts[slot]++;
            Log.i(TAG,"CP_HOME_AVATAR_LIFE_EVENT event="+event+" instance="+System.identityHashCode(a)+" count="+counts[slot]);
        }
        int[] counts(Activity a){int[] v=events.get(a);return v==null?new int[7]:v.clone();}
        public void onActivityCreated(Activity a,Bundle b){mark(a,0,"created");}
        public void onActivityStarted(Activity a){mark(a,1,"started");}
        public void onActivityResumed(Activity a){mark(a,2,"resumed");}
        public void onActivityPaused(Activity a){mark(a,3,"paused");}
        public void onActivityStopped(Activity a){mark(a,4,"stopped");}
        public void onActivitySaveInstanceState(Activity a,Bundle b){mark(a,5,"saved");}
        public void onActivityDestroyed(Activity a){mark(a,6,"destroyed");}
    }

    private final LoadedAvatarLifeTrace loadedLifeTrace=new LoadedAvatarLifeTrace();
    private MountedHome loadedLifeSecond;
    private interface LoadedLifeCondition{boolean ready()throws Exception;}
    private void loadedLifeAwait(String label,LoadedLifeCondition condition)throws Exception{
        long end=SystemClock.elapsedRealtime()+30000;
        do{
            boolean[] ready={false};onMainChecked(()->ready[0]=condition.ready());
            if(ready[0])return;
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("loaded avatar lifecycle deadline "+label);
    }
    private byte[] loadedLifeDigest(String uri)throws Exception{
        Uri u=Uri.parse(uri);
        require("file".equals(u.getScheme())&&u.getPath()!=null,"saved original local URI");
        File file=new File(u.getPath()).getCanonicalFile();
        File privateRoot=new File(getTargetContext().getFilesDir(),"data/local-account").getCanonicalFile();
        File sharedRoot=new File(Environment.getExternalStorageDirectory(),"Cinemana/work/data/local-account").getCanonicalFile();
        require((privateRoot.equals(file.getParentFile())||sharedRoot.equals(file.getParentFile()))&&
            file.getName().matches("avatar-[0-9a-f]{16}\\.jpg")&&file.length()>0&&file.length()<=1024*1024,
            "bounded original saved synthetic image only");
        return java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file.toPath()));
    }
    private void loadedLifeStore(String phase,String name,String uri,byte[] digest)throws Exception{
        require(name.equals(localProfileValue("name"))&&uri.equals(localProfileValue("avatar"))&&
            Arrays.equals(digest,loadedLifeDigest(uri)),"same persisted original name, URI and image bytes "+phase);
        Log.i(TAG,"CP_HOME_AVATAR_LIFE_STORE phase="+phase+" unchanged=true");
    }
    private static final class LoadedLifeImage{
        android.graphics.drawable.Drawable root,actual;
        android.graphics.drawable.Drawable.Callback callback;
        Object controller,result;
        int ownerPixels;
    }
    // Read only the exact source-audited original Fresco fields. No controller
    // calls or extra image request. Only sample owner.draw after the real
    // visible screen and natural submitted/result state are already observed.
    private LoadedLifeImage loadedLifeRead(android.widget.ImageView avatar,String expected,boolean mounted)throws Exception{
        String holderType="com.facebook.drawee.view.DraweeHolder";
        String controllerType="com.facebook.drawee.controller.AbstractDraweeController";
        require("com.facebook.drawee.view.SimpleDraweeView".equals(avatar.getClass().getName())&&
            avatar.isAttachedToWindow()&&avatar.getWindowVisibility()==android.view.View.VISIBLE&&avatar.isShown()!=mounted,
            "actual original ImageView visibility boundary");
        Object holder=avatarOwnerField(avatar,"com.facebook.drawee.view.DraweeView","t");
        Object hierarchy=avatarOwnerField(holder,holderType,"d");
        Object controller=avatarOwnerField(holder,holderType,"e");
        android.graphics.drawable.Drawable root=(android.graphics.drawable.Drawable)
            avatarOwnerField(hierarchy,"com.facebook.drawee.generic.GenericDraweeHierarchy","d");
        require(root!=null&&root==avatar.getDrawable()&&root.isVisible()&&controller!=null&&
            avatarOwnerField(controller,controllerType,"h")==hierarchy,"visible exact original hierarchy");
        for(String f:Arrays.asList("a","b","c"))
            require(Boolean.TRUE.equals(avatarOwnerField(holder,holderType,f)),"loaded holder "+f);
        require(Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"l"))&&
            Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"m"))&&
            Boolean.FALSE.equals(avatarOwnerField(controller,controllerType,"n")),"original attached submitted nonfailed controller");
        Object request=avatarOwnerField(controller,"com.facebook.drawee.backends.pipeline.PipelineDraweeController","I");
        Object uri=avatarOwnerField(request,"com.facebook.imagepipeline.request.ImageRequest","b");
        require(uri instanceof Uri&&Uri.parse(expected).equals(uri),"natural original request equals saved URI");
        Object result=avatarOwnerField(controller,controllerType,"r");
        android.graphics.drawable.Drawable actual=(android.graphics.drawable.Drawable)avatarOwnerField(controller,controllerType,"t");
        require(result!=null&&actual!=null&&actual.isVisible(),"natural original decoded result");
        android.graphics.drawable.Drawable.Callback callback=root.getCallback();
        require(callback!=null&&(callback==avatar)!=mounted,"exact foreground callback boundary");
        LoadedLifeImage state=new LoadedLifeImage();
        state.root=root;state.actual=actual;state.controller=controller;state.result=result;state.callback=callback;
        state.ownerPixels=viewAvatarPixels(avatar);
        require(state.ownerPixels>=100,"actual original owner pixels");
        return state;
    }
    private LoadedLifeImage loadedLifePixels(Activity activity,android.widget.ImageView avatar,Rect area,
        String expected,boolean mounted,int requests,String phase)throws Exception{
        long end=SystemClock.elapsedRealtime()+20000;
        int pixels=0;
        do{
            requireFocused(HOME);
            pixels=screenAvatarPixels(area);
            if(pixels>=100){
                final LoadedLifeImage[] state={null};
                final int count=pixels;
                onMainChecked(()->{
                    require(activity.hasWindowFocus()&&!activity.isDestroyed(),"actual focused original Home");
                    state[0]=loadedLifeRead(avatar,expected,mounted);
                    LoadedLifeImage s=state[0];
                    Log.i(TAG,"CP_HOME_AVATAR_LIFE_PIXELS phase="+phase+
                        " homeId="+System.identityHashCode(activity)+" avatarId="+System.identityHashCode(avatar)+
                        " rootId="+System.identityHashCode(s.root)+" controllerId="+System.identityHashCode(s.controller)+
                        " resultId="+System.identityHashCode(s.result)+" actualId="+System.identityHashCode(s.actual)+
                        " callbackId="+System.identityHashCode(s.callback)+" callback="+(mounted?"chained":"original")+
                        " requests="+requests+" owner="+s.ownerPixels+" screen="+count+" uriMatchesSaved=true");
                });
                return state[0];
            }
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("loaded avatar screen pixels "+phase+" last="+pixels);
    }
    private void loadedLifeMount(MountedHome h,android.view.View compose,int requests)throws Exception{
        onMainChecked(()->require(h.requests==requests&&h.nav.getChildCount()==2&&h.nav.getChildAt(0)==h.legacy&&
            h.nav.getChildAt(1)==compose&&h.legacy.getVisibility()==android.view.View.INVISIBLE&&
            h.legacy.getImportantForAccessibility()==android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS&&
            h.avatar.getParent()==h.nav.findViewById(h.ids[4]),"same actual mounted owner and dispatch count"));
    }
    private void loadedLifeRestored(MountedHome h,android.view.View compose,boolean destroyed,int requests)throws Exception{
        onMainChecked(()->require(h.requests==requests&&h.activity.isDestroyed()==destroyed&&
            h.nav.getChildCount()==1&&h.nav.getChildAt(0)==h.legacy&&compose.getParent()==null&&
            h.legacy.getVisibility()==android.view.View.VISIBLE&&
            h.legacy.getImportantForAccessibility()==h.oldAccessibility&&h.avatar.getParent()==h.nav.findViewById(h.ids[4]),
            "same original menu and avatar restored, Compose removed"));
    }
    private boolean loadedLifeInactive(MountedHome h,LoadedLifeImage old,boolean destroyed)throws Exception{
        String holderType="com.facebook.drawee.view.DraweeHolder";
        String controllerType="com.facebook.drawee.controller.AbstractDraweeController";
        Object holder=avatarOwnerField(h.avatar,"com.facebook.drawee.view.DraweeView","t");
        Object controller=avatarOwnerField(holder,holderType,"e");
        android.graphics.drawable.Drawable current=h.avatar.getDrawable();
        // No stale chained callback may survive pause/stop or destruction.
        android.graphics.drawable.Drawable.Callback callback=old.root.getCallback();
        boolean released=callback==h.avatar||(!h.avatar.isAttachedToWindow()&&callback==null);
        boolean currentReleased=current==null||current.getCallback()==h.avatar||
            (!h.avatar.isAttachedToWindow()&&current.getCallback()==null);
        if(!released||!currentReleased||Boolean.TRUE.equals(avatarOwnerField(holder,holderType,"a")))return false;
        if(controller!=null&&(Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"l"))||
            Boolean.TRUE.equals(avatarOwnerField(controller,controllerType,"m"))||
            avatarOwnerField(controller,controllerType,"r")!=null))return false;
        if(destroyed)return !h.avatar.isAttachedToWindow();
        return current==old.root&&!old.root.isVisible()&&!Boolean.TRUE.equals(avatarOwnerField(holder,holderType,"c"));
    }
    private void loadedLifeExercise(MountedHome h,HomeDockObserver observer,Context ctx,Rect[] bounds,String name)throws Exception{
        final Activity original=h.activity;
        final int taskId=original.getTaskId();
        final android.view.View compose=h.nav.getChildAt(1);
        final String uri=localProfileValue("avatar");
        final byte[] digest=loadedLifeDigest(uri);
        loadedLifeMount(h,compose,1);
        LoadedLifeImage first=loadedLifePixels(original,h.avatar,bounds[4],uri,true,1,"initial");
        loadedLifeStore("initial",name,uri,digest);
        avatarCapture("mounted-avatar");
        int[][] before={null};
        onMainChecked(()->before[0]=loadedLifeTrace.counts(original));
        require(before[0][0]==1&&before[0][1]>=1&&before[0][2]>=1&&before[0][6]==0,"actual initial Home lifecycle");
        setStage("loaded-avatar-background");
        requireFocused(HOME);
        shell("input keyevent 3");
        loadedLifeAwait("stopped and released",()->{
            int[] c=loadedLifeTrace.counts(original);
            return c[3]>before[0][3]&&c[4]>before[0][4]&&c[6]==0&&observer.resumed.get()==null&&
                loadedLifeInactive(h,first,false);
        });
        // No draw of the owner while backgrounded; observe three bounded
        // inactive samples over >=1.5s, not a production polling mechanism.
        for(int i=0;i<3;i++){
            if(i>0)SystemClock.sleep(750);
            loadedLifeMount(h,compose,1);
            onMainChecked(()->require(observer.resumed.get()==null&&loadedLifeInactive(h,first,false),
                "stopped owner remains inactive, callback released"));
        }
        Log.i(TAG,"CP_HOME_AVATAR_LIFE_BACKGROUND_PASS homeId="+System.identityHashCode(original)+
            " avatarId="+System.identityHashCode(h.avatar)+" rootId="+System.identityHashCode(first.root)+
            " paused=true stopped=true sameMount=true callbackReleased=true controllerInactive=true samples=3 requests=1");
        avatarCapture("background");
        setStage("loaded-avatar-resume");
        ActivityManager manager=ctx.getSystemService(ActivityManager.class);
        require(manager!=null,"task manager");
        ActivityManager.AppTask target=null;
        for(ActivityManager.AppTask t:manager.getAppTasks()){
            if(t.getTaskInfo().taskId==taskId){require(target==null,"unique original task");target=t;}
        }
        require(target!=null,"existing original task");
        target.moveToFront();
        loadedLifeAwait("same instance resume",()->{
            int[] c=loadedLifeTrace.counts(original);
            return observer.resumed.get()==original&&original.hasWindowFocus()&&
                c[1]>before[0][1]&&c[2]>before[0][2]&&c[6]==0;
        });
        bounds=awaitMountedHome(h,observer,4,1,"loaded-resumed");
        loadedLifeMount(h,compose,1);
        LoadedLifeImage resumed=loadedLifePixels(original,h.avatar,bounds[4],uri,true,1,"resumed");
        require(resumed.root==first.root&&resumed.callback==first.callback,"same root and scoped callback on resumed mount");
        loadedLifeStore("resumed",name,uri,digest);
        avatarCapture("resumed");
        // Original onResume is allowed to refresh its controller naturally;
        // do not force the same decoded result across a background release.
        setStage("loaded-avatar-before-recreate");
        tapMountedHome(bounds,0);
        bounds=awaitMountedHome(h,observer,0,2,"loaded-before-recreate");
        loadedLifeMount(h,compose,2);
        LoadedLifeImage beforeDestroy=loadedLifePixels(original,h.avatar,bounds[4],uri,true,2,"before-recreate");
        require(beforeDestroy.root==resumed.root&&beforeDestroy.callback==resumed.callback,"same old mount before recreate");
        avatarCapture("before-recreate");
        setStage("loaded-avatar-recreate");
        onMainChecked(()->original.recreate());
        loadedLifeAwait("new Home and old destruction",()->{
            Activity a=observer.resumed.get();int[] c=loadedLifeTrace.counts(original);
            return original.isDestroyed()&&c[6]==1&&c[5]>=1&&a!=null&&a!=original&&
                a.getTaskId()==taskId&&a.hasWindowFocus()&&loadedLifeTrace.counts(a)[0]==1;
        });
        loadedLifeRestored(h,compose,true,2);
        loadedLifeAwait("destroyed original released",()->loadedLifeInactive(h,beforeDestroy,true));
        onMainChecked(()->h.handle.close()); // idempotent, not the cause of restoration
        HomeDockState legacyFrame=awaitHomeDock(observer,0,"loaded-recreated-legacy");
        final Activity recreated=observer.resumed.get();
        final android.widget.ImageView[] newAvatar={null};
        final android.view.ViewGroup[] newNav={null};
        onMainChecked(()->{
            android.view.View v=recreated.findViewById(recreated.getResources().getIdentifier("home_bottom_nav","id",PKG));
            require(v instanceof android.view.ViewGroup&&v!=h.nav,"new original Home nav");
            newNav[0]=(android.view.ViewGroup)v;
            require(newNav[0].getChildCount()==1,"no automatic Compose activation");
            android.view.ViewGroup profile=(android.view.ViewGroup)v.findViewById(h.ids[4]);
            newAvatar[0]=(android.widget.ImageView)profile.getChildAt(0);
            require(newAvatar[0]!=h.avatar&&newAvatar[0].isShown(),"new actual original visible avatar");
        });
        LoadedLifeImage legacy=loadedLifePixels(recreated,newAvatar[0],legacyFrame.bounds[4],uri,false,0,"recreated-legacy");
        require(legacy.root!=beforeDestroy.root&&legacy.controller!=beforeDestroy.controller,"fresh original owner, no stale controller/root");
        Log.i(TAG,"CP_HOME_AVATAR_LIFE_RECREATE_PASS oldHome="+System.identityHashCode(original)+
            " newHome="+System.identityHashCode(recreated)+" oldAvatar="+System.identityHashCode(h.avatar)+
            " newAvatar="+System.identityHashCode(newAvatar[0])+
            " destroyed=true saved=true sameTask=true oldLeaseReleased=true oldRestored=true newLegacyOnly=true");
        loadedLifeStore("recreated",name,uri,digest);
        avatarCapture("recreated-legacy");
        setStage("loaded-avatar-remount");
        loadedLifeSecond=mountActualHome(observer);
        final MountedHome next=loadedLifeSecond;
        require(next.activity==recreated&&next.nav==newNav[0]&&next.avatar==newAvatar[0]&&next.legacy!=h.legacy,"explicit new mount with new original owner");
        final android.view.View newCompose=next.nav.getChildAt(1);
        bounds=awaitMountedHome(next,observer,0,0,"loaded-remounted");
        loadedLifeMount(next,newCompose,0);
        LoadedLifeImage remounted=loadedLifePixels(recreated,next.avatar,bounds[4],uri,true,0,"remounted");
        require(remounted.root==legacy.root&&remounted.callback!=beforeDestroy.callback,"new scoped callback on fresh original root");
        avatarCapture("remounted");
        setStage("loaded-avatar-final-rollback");
        onMainChecked(()->{next.handle.close();next.handle.close();});
        loadedLifeRestored(next,newCompose,false,0);
        HomeDockState restored=awaitHomeDock(observer,0,"loaded-final-legacy");
        LoadedLifeImage finalImage=loadedLifePixels(recreated,next.avatar,restored.bounds[4],uri,false,0,"rollback");
        require(finalImage.root==remounted.root&&finalImage.controller==remounted.controller&&
            finalImage.result==remounted.result&&finalImage.actual==remounted.actual&&finalImage.callback==next.avatar,
            "same loaded new original controller/root/result/drawable after foreground close");
        loadedLifeStore("rollback",name,uri,digest);
        Log.i(TAG,"CP_HOME_AVATAR_LIFE_ROLLBACK_PASS sameLoadedOwner=true callbackRestored=true doubleCloseIdempotent=true requests=0");
        avatarCapture("rollback");
    }
