    // Exact signed APK; disposable original Room fixture only.
    private static final int MEMBER_A=810001,MEMBER_B=810002,MEMBER_EMPTY=810003;
    private static final String MEMBER_NAME="CP membership fixture",MEMBER_EMPTY_NAME="CP empty membership fixture";
    private int expectedCollection(int n){return n<=2?MEMBER_A:n==3?MEMBER_B:0;}
    private void membershipRows(UiFixture f,boolean seeded)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==(seeded?3:0),"exact group count");
            int n=0;
            while(c.moveToNext()){
                require(seeded&&c.getInt(0)==MEMBER_A+n&&
                    (n<2?MEMBER_NAME:MEMBER_EMPTY_NAME).equals(c.getString(1))&&"".equals(c.getString(2)),"foreign or changed group");
                n++;
            }
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void memberBindings(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,downloadTaskId,collectionID,title FROM CinemanaDownloadItem ORDER BY id LIMIT 5",0);
        android.database.Cursor c=null;
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==4,"exact four item rows");
            int n=0;
            while(c.moveToNext()){
                n++;
                require(f.id(n).equals(c.getString(0))&&f.task(n)==c.getInt(1)&&expectedCollection(n)==c.getInt(2)
                    &&("CP disposable UI "+n).equals(c.getString(3)),"member identity/binding changed ordinal="+n);
            }
            require(n==4,"incomplete membership rows");
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private void seedMembership(UiFixture f)throws Exception{
        membershipRows(f,false);
        f.transaction(f.ar,()->{
            membershipRows(f,false);
            Class<?> entity=f.type("gz0");
            Object adapter=f.at.getField("f").get(f.ad);
            java.lang.reflect.Method insert=f.type("x31").getMethod("g",Object.class);
            for(int id=MEMBER_A;id<=MEMBER_EMPTY;id++){
                Object e=entity.getConstructor().newInstance();
                entity.getField("r").setInt(e,id);
                entity.getField("s").set(e,id==MEMBER_EMPTY?MEMBER_EMPTY_NAME:MEMBER_NAME);
                entity.getField("t").set(e,"");
                require(((Long)insert.invoke(adapter,e)).longValue()==id,"original collection insert identity");
            }
            membershipRows(f,true);return null;
        });
        // QA-only derived seed inserts original item collectionID before navigation.
        f.seed();memberBindings(f);
        Log.i(TAG,"CP_LEGACY_MEMBER_FIXTURE_PASS groups=3 sameNameDistinct=2 a=1,2 b=3 empty=0 unassigned=4");
    }
    private void memberTitleBounds(AccessibilityNodeInfo n,String name,Set<Rect> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        if(matches(n,name)){
            Rect r=new Rect();n.getBoundsInScreen(r);if(!r.isEmpty())out.add(r);
        }
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{memberTitleBounds(child,name,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private List<Rect> memberCards(String name,int expected)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+15000;
        do{
            Set<Rect> set=new HashSet<>();AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)try{if(PKG.equals(str(root.getPackageName())))memberTitleBounds(root,name,set,0,new int[]{2048});}finally{root.recycle();}
            if(set.size()==expected){
                List<Rect> list=new ArrayList<>(set);
                list.sort((a,b)->a.top==b.top?Integer.compare(a.left,b.left):Integer.compare(a.top,b.top));
                for(int i=0;i<list.size();i++)for(int j=i+1;j<list.size();j++)require(!Rect.intersects(list.get(i),list.get(j)),"overlapping group title bounds");
                requireFocused(LEGACY);return list;
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("group card title count="+expected+" name="+name);
    }
    private AccessibilityNodeInfo memberCardNode(AccessibilityNodeInfo n,String name,Rect target,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return null;
        if(matches(n,name)){
            Rect r=new Rect();n.getBoundsInScreen(r);
            if(target.equals(r))return AccessibilityNodeInfo.obtain(n);
        }
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{
                AccessibilityNodeInfo found=memberCardNode(child,name,target,depth+1,budget);
                if(found!=null)return found;
            }finally{child.recycle();}
        }
        return null;
    }
    private void clickMemberCard(String name,Rect target,List<Rect> others){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"group root");
        AccessibilityNodeInfo n=null;
        try{
            require(PKG.equals(str(root.getPackageName())),"original group root");
            n=memberCardNode(root,name,target,0,new int[]{2048});
        }finally{root.recycle();}
        for(int depth=0;depth<5&&n!=null;depth++){
            Rect b=new Rect();n.getBoundsInScreen(b);
            boolean isolated=b.contains(target);
            for(Rect other:others)if(!other.equals(target)&&Rect.intersects(b,other))isolated=false;
            if(isolated&&PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()){
                boolean clicked=n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                n.recycle();n=null;
                require(clicked,"selected exact group card click rejected");
                Log.i(TAG,"CP_LEGACY_MEMBER_CARD_CLICK name="+name+" target="+target+" clickable="+b);
                return;
            }
            AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
        }
        if(n!=null)n.recycle();
        throw new AssertionError("no isolated clickable card for "+target);
    }
    private Set<Integer> currentMemberTitles(){
        Set<Integer> result=new TreeSet<>();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root!=null)try{if(PKG.equals(str(root.getPackageName())))memberTitleSet(root,result,0,new int[]{2048});}finally{root.recycle();}
        return result;
    }
    private void memberTitleSet(AccessibilityNodeInfo n,Set<Integer> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        for(int i=1;i<=4;i++)if(matches(n,"CP disposable UI "+i))out.add(i);
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{memberTitleSet(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private int observeMemberRoute(String label)throws Exception{
        Set<Integer> a=new TreeSet<>(Arrays.asList(1,2)),b=new TreeSet<>(Collections.singletonList(3));
        long deadline=SystemClock.elapsedRealtime()+15000;
        do{
            Set<Integer> actual=currentMemberTitles();
            if(actual.equals(a)||actual.equals(b)){
                requireFocused(LEGACY);
                Set<Integer> drawn=captureParity(label);
                require(drawn.equals(actual)&&currentMemberTitles().equals(actual),"member route not stable or foreign items visible");
                int group=actual.equals(a)?MEMBER_A:MEMBER_B;
                Log.i(TAG,"CP_LEGACY_MEMBER_ROUTE_PASS label="+label+" nativeId="+group+" members="+actual);
                return group;
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing exact member set, observed="+currentMemberTitles());
    }
    private void stableMembership(UiFixture f,String seed,String label)throws Exception{
        membershipRows(f,true);memberBindings(f);
        require(seed.equals(dataset(f,label)),"read navigation changed measured data "+label);
    }
    // Original UI can return from the member destination with the Items tab
    // styled/selected, although the original group recycler is still displayed.
    // Observe both actual tab nodes and the create control, never send a direct
    // NavController call or substitute fixture state for a user action.
    private boolean memberCreateVisible(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"root for original tab witness");
        try{
            require(PKG.equals(str(root.getPackageName())),"original root for tab witness");
            List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(PKG+":id/create_collection_button");
            try{
                for(AccessibilityNodeInfo n:nodes)if(n.isVisibleToUser())return true;
                return false;
            }finally{for(AccessibilityNodeInfo n:nodes)n.recycle();}
        }finally{root.recycle();}
    }
    private void memberTabWitness(String label)throws Exception{
        requireFocused(LEGACY);
        for(String name:new String[]{"العناصر","المجموعات"}){
            AccessibilityNodeInfo n=find(name,10000);
            try{
                Rect bounds=new Rect();n.getBoundsInScreen(bounds);
                require(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&!bounds.isEmpty(),"original visible tab "+name);
                Log.i(TAG,"CP_LEGACY_MEMBER_TAB label="+label+" name="+name+" bounds="+bounds+" selected="+n.isSelected()+" enabled="+n.isEnabled()+" clickable="+n.isClickable()+" actions="+n.getActionList());
            }finally{n.recycle();}
        }
        Log.i(TAG,"CP_LEGACY_MEMBER_TAB_CREATE label="+label+" visible="+memberCreateVisible());
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("membership-home");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);seedMembership(f);
            String seed=dataset(f,"membership-seed");
            openParity(ctx,LEGACY);
            find("CP disposable UI 4",15000).recycle();
            Set<Integer> before=captureParity("membership-items-before");
            require(before.equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"exact four original root items including unassigned row");
            clickText("المجموعات");
            List<Rect> original=memberCards(MEMBER_NAME,2);
            Rect empty=memberCards(MEMBER_EMPTY_NAME,1).get(0);
            List<Rect> all=new ArrayList<>(original);all.add(empty);
            for(int i=0;i<all.size();i++)for(int j=i+1;j<all.size();j++)require(!Rect.intersects(all.get(i),all.get(j)),"group titles overlap");
            require(captureParity("membership-groups").isEmpty(),"unexpected root items in group grid");
            memberTabWitness("initial-groups");require(memberCreateVisible(),"original Groups tab create control");
            stableMembership(f,seed,"membership-groups");
            Set<Integer> ids=new HashSet<>();
            for(int i=0;i<2;i++){
                setStage("membership-card-"+(i+1));
                require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"card positions changed before exact click");
                clickMemberCard(MEMBER_NAME,original.get(i),all);
                require(ids.add(observeMemberRoute("membership-members-"+(i+1))),"distinct cards routed to same group");
                stableMembership(f,seed,"membership-member-"+(i+1));
                shell("input keyevent 4");
                require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"back did not restore exact group cards");
                require(captureParity("membership-back-"+(i+1)).isEmpty(),"member route still visible after Back");
                memberTabWitness("back-"+(i+1));
                stableMembership(f,seed,"membership-back-"+(i+1));
            }
            require(ids.equals(new HashSet<>(Arrays.asList(MEMBER_A,MEMBER_B))),"both original groups not navigated");
            setStage("membership-empty");
            // Original ew0.w1 -> q(collection_is_empty_txt) -> Toast.show.
            android.view.accessibility.AccessibilityEvent toast=getUiAutomation().executeAndWaitForEvent(
                ()->clickMemberCard(MEMBER_EMPTY_NAME,empty,all),
                event->{
                    if(event.getEventType()!=android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED||!PKG.equals(str(event.getPackageName())))return false;
                    for(CharSequence msg:event.getText())if("المجموعة فارغة!".equals(str(msg)))return true;
                    return false;
                },10000);
            try{
                require(toast!=null,"empty group toast missing");
                Log.i(TAG,"CP_LEGACY_MEMBER_EMPTY_TOAST_PASS resource=collection_is_empty_txt text=المجموعة فارغة!");
                shell("screencap -p /data/local/tmp/cp-parity-membership-empty-toast.png");
            }finally{if(toast!=null)toast.recycle();}
            require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"empty card navigated away");
            require(captureParity("membership-empty-stay").isEmpty(),"empty card opened a member route");
            stableMembership(f,seed,"membership-empty");
            setStage("membership-root-tabs");
            memberTabWitness("after-empty");
            // Run 46179769008: both exact member routes and the toast passed;
            // Back left groups drawn but hid create and highlighted Items.
            // Re-select Groups via its real visible tab, only when that witnessed
            // inconsistent root state exists, then verify the original control.
            boolean reselected=!memberCreateVisible();
            if(reselected)clickText("المجموعات");
            find("انشاء",15000).recycle();requireFocused(LEGACY);
            require(memberCreateVisible(),"Groups tab did not restore create control");
            require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"root tab reselection changed group cards");
            require(captureParity("membership-groups-reselected").isEmpty(),"foreign items after group tab reselection");
            memberTabWitness("groups-reselected");
            stableMembership(f,seed,"membership-groups-reselected");
            clickText("العناصر");find("CP disposable UI 4",15000).recycle();requireFocused(LEGACY);
            require(before.equals(captureParity("membership-items-after"))&&currentMemberTitles().equals(before),"root item list changed");
            require(!memberCreateVisible(),"group create control remained on Items");
            memberTabWitness("items-after");
            Log.i(TAG,"CP_LEGACY_MEMBER_ROOT_TABS_PASS reselected="+reselected+" exactItems=verified");
            stableMembership(f,seed,"membership-return");
            // Exact cleanup only after successful navigation; never delete ambiguous rows.
            f.cleanup();
            f.transaction(f.ar,()->{
                membershipRows(f,true);
                for(int id=MEMBER_A;id<=MEMBER_EMPTY;id++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,id==MEMBER_EMPTY?MEMBER_EMPTY_NAME:MEMBER_NAME,"");
                membershipRows(f,false);return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"exact fixture cleanup");
            Log.i(TAG,"CP_LEGACY_MEMBER_CLEANUP_PASS groups=0 items=0 transfers=0");
            result.putString("stream","CP_LEGACY_GROUP_MEMBERSHIP_PASS sameNameDistinct=verified exactMembers=verified emptyToast=verified back=verified same_data=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("membership-failure");}catch(Throwable ignored){}
            diagnose();Log.e(TAG,"CP_LEGACY_GROUP_MEMBERSHIP_FAIL",t);
            result.putString("stream","CP_LEGACY_GROUP_MEMBERSHIP_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
