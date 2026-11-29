    // Share the one-shot record between the original startup observation and
    // the count-zero mount frame. Never replay Later for the same Activity,
    // touch Update/Don't show again, or defer anything after a route dispatch.
    private final Set<Activity> lifeUpdateDeferred=Collections.newSetFromMap(new IdentityHashMap<Activity,Boolean>());
    private boolean lifeOptionalUpdateVisible(AccessibilityNodeInfo root){
        if(root==null||!PKG.equals(str(root.getPackageName())))return false;
        AccessibilityNodeInfo title=walk(root,"هناك تحديث",0,new int[]{1024});
        if(title==null)return false;
        title.recycle();
        return true;
    }
    private boolean deferLifeOptionalUpdate(HomeDockObserver observer,AccessibilityNodeInfo root,String phase)throws Exception{
        require(Arrays.asList("life-initial-legacy","life-mounted","life-remounted").contains(phase),"optional update phase");
        if(root==null||!PKG.equals(str(root.getPackageName())))return false;
        Activity current=observer.resumed.get();
        if(current==null||lifeUpdateDeferred.contains(current))return false;
        if(!lifeOptionalUpdateVisible(root))return false;
        // Reuse the already proven strict exact-four-label original UI
        // guard. Rejected action fails immediately, no action retry.
        if(!dismissOptionalUpdate(root))return false;
        require(lifeUpdateDeferred.add(current),"duplicate optional update deferral");
        Log.i(TAG,"CP_HOME_AVATAR_UPDATE_DEFERRED phase="+phase+" instance="+System.identityHashCode(current)+" count=1 optout_untouched=true");
        return true;
    }

    // Only the exact mounted Home instance with zero dispatched requests can
    // defer the original optional sheet. Window focus is checked by the
    // existing dismissOptionalUpdate guard, NOT by dock rendering readiness.
    private boolean avatarDeferMountedUpdate(MountedHome h,HomeDockObserver observer,
        AccessibilityNodeInfo root,String phase)throws Exception{
        require("life-mounted".equals(phase),"avatar pre-input mount phase");
        java.util.concurrent.atomic.AtomicBoolean eligible=new java.util.concurrent.atomic.AtomicBoolean();
        onMainChecked(()->eligible.set(observer.resumed.get()==h.activity&&
            !h.activity.isDestroyed()&&!h.activity.isFinishing()&&h.requests==0));
        if(!eligible.get())return false;
        return deferLifeOptionalUpdate(observer,root,phase);
    }
    private boolean avatarPreInputUpdate(MountedHome h,HomeDockObserver observer,String phase)throws Exception{
        require(getUiAutomation().clearCache(),"fresh pre-input optional update tree");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root==null)return false;
        try{
            if(!lifeOptionalUpdateVisible(root))return false;
            avatarDeferMountedUpdate(h,observer,root,phase);
            return true; // A visible sheet never qualifies as a dock frame.
        }finally{root.recycle();}
    }
    private void avatarRequireUnobstructedFirstTap()throws Exception{
        require(getUiAutomation().clearCache(),"fresh pre-tap avatar tree");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"active root before first account input");
        try{
            require(PKG.equals(str(root.getPackageName()))&&!lifeOptionalUpdateVisible(root),
                "late obstruction before first account input; no tap");
        }finally{root.recycle();}
    }
