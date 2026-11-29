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
        Log.i(TAG,"CP_HOME_LIFECYCLE_UPDATE_DEFERRED phase="+phase+" instance="+System.identityHashCode(current)+" count=1 optout_untouched=true");
        return true;
    }
