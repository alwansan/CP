    // All groups and downloads belong to the single disposable fixture.
    private void addGroupFixture(UiFixture f)throws Exception{
        Class<?> entity=f.type("gz0");
        Object adapter=f.at.getField("f").get(f.ad);
        java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
        f.transaction(f.ar,()->{
            require(groupFixtureCount(f,false)==0,"refuse preexisting groups");
            for(int i=1;i<=26;i++){
                Object e=entity.getConstructor().newInstance();
                entity.getField("r").setInt(e,810000+i);
                entity.getField("s").set(e,"CP group UI "+i);
                entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==810000L+i,"group identity");
            }
            require(groupFixtureCount(f,true)==26,"group count");
            return null;
        });
    }
    private void clearGroupFixture(UiFixture f)throws Exception{
        f.transaction(f.ar,()->{
            require(groupFixtureCount(f,true)==26,"refuse nonfixture group cleanup");
            for(int i=1;i<=26;i++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",810000+i,"CP group UI "+i,"");
            require(groupFixtureCount(f,false)==0,"group cleanup");
            return null;
        });
    }
    private Set<Integer> groupRange(int first,int last){
        Set<Integer> result=new TreeSet<>();
        for(int i=first;i<=last;i++)result.add(i);
        return result;
    }
    private void groupNodes(AccessibilityNodeInfo n,Set<Integer> out,int depth,int[] budget){
        if(n==null||depth>32||budget[0]--<=0)return;
        for(int i=1;i<=26;i++)if(matches(n,"CP group UI "+i))out.add(i);
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{groupNodes(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private Set<Integer> groupViewport(){
        Set<Integer> out=new TreeSet<>();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root!=null)try{groupNodes(root,out,0,new int[]{2048});}finally{root.recycle();}
        return out;
    }
    private Set<Integer> captureGroupViewport(String label,String component)throws Exception{
        requireFocused(component);
        Set<Integer> before=groupViewport();
        require(!before.isEmpty(),"no visible group names");
        // Let accessibility and rendering settle; verify the same viewport on both
        // sides of capture. Pixel correctness is still independently reviewed.
        SystemClock.sleep(700);
        require(before.equals(groupViewport()),"unstable group viewport before capture");
        captureParity(label);
        requireFocused(component);
        require(before.equals(groupViewport()),"unstable group viewport after capture");
        Log.i(TAG,"CP_GROUP_PARITY_VIEWPORT "+label+" ids="+before);
        return before;
    }
    private void scrollGroupList(int ordinal,boolean forward){
        AccessibilityNodeInfo n=find("CP group UI "+ordinal,5000);
        int action=forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        for(int depth=0;depth<12&&n!=null;depth++){
            Rect r=new Rect();n.getBoundsInScreen(r);
            if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isScrollable()&&!r.isEmpty()){
                boolean ok=n.performAction(action);n.recycle();
                require(ok,"group list scroll rejected");
                SystemClock.sleep(700);
                return;
            }
            AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
        }
        if(n!=null)n.recycle();
        throw new AssertionError("no scrollable group list ancestor");
    }
    private Set<Integer> collectGroups(String label,String component,Set<Integer> expected)throws Exception{
        Set<Integer> seen=new TreeSet<>();
        for(int i=1;i<=20;i++){
            Set<Integer> viewport=captureGroupViewport(label+"-v"+String.format(Locale.ROOT,"%02d",i),component);
            require(expected.containsAll(viewport),"wrong group page");
            seen.addAll(viewport);
            if(seen.equals(expected)){
                Log.i(TAG,"CP_GROUP_PARITY_NAMES "+label+" ids="+seen);
                return seen;
            }
            // Only the scrollable ancestor of a known synthetic group is used.
            scrollGroupList(viewport.iterator().next(),true);
        }
        throw new AssertionError("incomplete group visibility "+label+" "+seen);
    }
    // Legacy DownloadsActivity collapses the item/group tab header during
    // collection scrolling. The first actual run saw all 26 titles, but the
    // final tab nodes were visible=false with inverted screen bounds. Restore
    // real nested scrolling; do not click a hidden node or guess a tab point.
    private boolean legacyItemsTabVisible(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root==null)return false;
        try{
            require(PKG.equals(str(root.getPackageName())),"legacy tab root package");
            AccessibilityNodeInfo item=walk(root,"العناصر",0,new int[]{1024});
            if(item==null)return false;
            try{
                require(PKG.equals(str(item.getPackageName()))&&matches(item,"العناصر"),"visible original item tab");
                return true;
            }finally{item.recycle();}
        }finally{root.recycle();}
    }
    private Rect originalGroupListBounds(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"legacy group root");
        try{
            require(PKG.equals(str(root.getPackageName())),"legacy recycler root package");
            List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(PKG+":id/collections_recycler");
            Rect found=null;int count=0;
            try{
                for(AccessibilityNodeInfo n:nodes){
                    Rect b=new Rect();n.getBoundsInScreen(b);
                    if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&
                        "المجموعات".equals(str(n.getContentDescription()))&&!b.isEmpty()&&b.height()>240&&b.width()>240){
                        count++;found=new Rect(b);
                    }
                }
                require(count==1,"unique visible original collection recycler");
                return found;
            }finally{for(AccessibilityNodeInfo n:nodes)n.recycle();}
        }finally{root.recycle();}
    }
    private void revealLegacyTabs()throws Exception{
        for(int i=0;i<=16;i++){
            requireFocused(LEGACY);
            Set<Integer> visible=groupViewport();
            require(!visible.isEmpty(),"lost original collection viewport before return");
            if(legacyItemsTabVisible()){
                captureGroupViewport("group-legacy-tabs-restored",LEGACY);
                find("العناصر",5000).recycle();
                Log.i(TAG,"CP_GROUP_PARITY_LEGACY_TABS_RESTORED swipes="+i+" viewport="+visible);
                return;
            }
            if(i==16)break;
            Rect b=originalGroupListBounds();
            // Swipe down only inside the exact list, well away from the edge
            // fast-scroll handle. This propagates real nested-scroll events.
            int x=b.centerX(),y0=b.top+b.height()/4,y1=b.top+3*b.height()/4;
            require(y1-y0>120,"insufficient collection scroll bounds");
            shell("input swipe "+x+" "+y0+" "+x+" "+y1+" 450");
            SystemClock.sleep(650);
        }
        throw new AssertionError("original collection header did not reappear after bounded reverse scroll");
    }
    private String lastOpenGroupSession()throws Exception{
        String log=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=[0-9]+").matcher(log);
        String session=null;while(m.find())session=m.group(1);
        require(session!=null&&!log.contains("CP_OWNER_GROUP_CLOSED session="+session),"latest group inbox not open");
        return session;
    }
    private void proveGroupClosed(String session,String reason)throws Exception{
        require(session!=null&&session.matches("[a-f0-9]+"),"exact group session");
        String close="CP_OWNER_GROUP_CLOSED session="+session;
        String begin="CP_OWNER_GROUP_READ_BEGIN session="+session+" serial=";
        long deadline=SystemClock.elapsedRealtime()+10000;
        String log;
        do{
            log=shell("logcat -d -s CPOwnerAuto:I '*:S'");
            if(log.contains(close))break;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        require(log.contains(close),"missing close for exact group inbox");
        long observedAt=SystemClock.elapsedRealtime();
        SystemClock.sleep(11500);
        log=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        int at=log.lastIndexOf(close);
        require(at>=0&&!log.substring(at).contains(begin),"group read after close");
        require(SystemClock.elapsedRealtime()-observedAt>=11500,"short close observation");
        Log.i(TAG,"CP_GROUP_PARITY_CLOSE_PASS reason="+reason+" session="+session+" noPollAfterClose=11500ms");
    }
    private void itemView(String label,String component)throws Exception{
        find("CP disposable UI 1",15000).recycle();requireFocused(component);
        SystemClock.sleep(700);
        require(captureList(label).equals(groupRange(1,4)),"four exact item titles");
        requireFocused(component);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();UiFixture fixture=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("group-parity-home");openSurfaceHome(ctx);
            fixture=new UiFixture(ctx);
            require(groupFixtureCount(fixture,false)==0,"refuse preexisting group rows");
            boolean groupsSeeded=false;
            try{
                fixture.seed();addGroupFixture(fixture);groupsSeeded=true;
                String seed=dataset(fixture,"group-seed25");
                setStage("group-parity-legacy");
                openParity(ctx,LEGACY);
                itemView("group-legacy-items25",LEGACY);
                clickText("المجموعات");
                // Old LiveData can order groups differently; compare identities,
                // not position or page count. Never click a group or its menu.
                requireFocused(LEGACY);
                long visibleDeadline=SystemClock.elapsedRealtime()+15000;
                while(groupViewport().isEmpty()&&SystemClock.elapsedRealtime()<visibleDeadline)SystemClock.sleep(250);
                Set<Integer> old=collectGroups("group-legacy",LEGACY,groupRange(1,26));
                require(groupFixtureCount(fixture,true)==26&&seed.equals(dataset(fixture,"group-legacy25")),"legacy group read changed data");
                setStage("group-parity-legacy-restore-tabs");
                revealLegacyTabs();
                require(groupFixtureCount(fixture,true)==26&&seed.equals(dataset(fixture,"group-legacy-restored25")),"return scroll changed measured data");
                clickText("العناصر");find("CP disposable UI 1",15000).recycle();
                requireFocused(LEGACY);
                clickText("معاينة التنزيلات");requireFocused(COMPOSE);
                find("صفحة 1 · 4 عنصر",15000).recycle();
                require(checkProgress("25%"),"exact progress/title before group tab");
                itemView("group-compose-items25",COMPOSE);
                require(seed.equals(dataset(fixture,"group-compose25")),"item view changed data");
                setStage("group-parity-compose");
                clickText("المجموعات");find("صفحة 1 · 24 مجموعة",15000).recycle();
                find("CP group UI 1",15000).recycle();requireFocused(COMPOSE);
                Set<Integer> first=collectGroups("group-compose-p1",COMPOSE,groupRange(1,24));
                clickEnabledText("التالي");find("صفحة 2 · 2 مجموعة",15000).recycle();
                find("CP group UI 25",15000).recycle();find("CP group UI 26",15000).recycle();
                Set<Integer> tail=collectGroups("group-compose-p2",COMPOSE,groupRange(25,26));
                Set<Integer> combined=new TreeSet<>(first);combined.addAll(tail);
                require(combined.equals(old),"legacy/Compose group names differ");
                require(groupFixtureCount(fixture,true)==26&&seed.equals(dataset(fixture,"group-compose-groups25")),"group page changed data");
                String firstSession=lastOpenGroupSession();
                // Change ONLY transfer progress while the group view remains open.
                fixture.advance();
                String advanced=dataset(fixture,"group-advanced75");
                require(!seed.equals(advanced)&&groupFixtureCount(fixture,true)==26,"fixture advance");
                clickText("العناصر");
                find("صفحة 1 · 4 عنصر",15000).recycle();
                require(checkProgress("75%"),"exact current progress/title after group switch");
                itemView("group-compose-items75",COMPOSE);
                proveGroupClosed(firstSession,"tab-switch");
                require(advanced.equals(dataset(fixture,"group-compose75")),"item view after switch changed data");
                clickText("المجموعات");find("صفحة 1 · 24 مجموعة",15000).recycle();find("CP group UI 1",15000).recycle();
                captureGroupViewport("group-compose-return",COMPOSE);
                String lastSession=lastOpenGroupSession();
                require(!firstSession.equals(lastSession),"group inbox reused after tab switch");
                // Capture the actual active inbox BEFORE click, not any earlier
                // closed marker. Wait a full interval AFTER its observed close.
                clickText("إغلاق");requireFocused(LEGACY);
                itemView("group-legacy-items75",LEGACY);
                proveGroupClosed(lastSession,"screen-close");
                require(advanced.equals(dataset(fixture,"group-legacy75"))&&groupFixtureCount(fixture,true)==26,"return changed data");
                Log.i(TAG,"CP_GROUP_PARITY_GATE_SUMMARY legacy="+old+" compose="+combined+" pages=24,2 progress=25,75 exactCloseSessions=2");
            }catch(Throwable failure){
                // Preserve the actual failed UI BEFORE exact fixture cleanup;
                // the historical post-cleanup image showed empty groups.
                try{captureParity("group-precleanup-failure");diagnose();}
                catch(Throwable evidenceFailure){Log.w(TAG,"precleanup evidence unavailable",evidenceFailure);}
                throw failure;
            }finally{
                try{if(groupsSeeded)clearGroupFixture(fixture);}
                finally{fixture.cleanup();}
                require(groupFixtureCount(fixture,false)==0,"groups not cleaned");
                Log.i(TAG,"CP_GROUP_PARITY_CLEANUP_PASS groups=0 items=0 transfers=0");
            }
            result.putString("stream","CP_GROUP_PARITY_PASS groups=26 pages=24,2 items=4 progress=25,75 same_data=verified exactCloseSessions=2 cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("group-failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_GROUP_PARITY_FAIL",t);
            result.putString("stream","CP_GROUP_PARITY_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
