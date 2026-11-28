    private static final String FILE_NAME="cp-group-membership-parity-sentinel.bin";
    private final class FileWitness {
        final File file;final long modified;final String expected;
        FileWitness(Context ctx,UiFixture f)throws Exception{
            File dir=ctx.getFilesDir().getCanonicalFile();
            file=new File(dir,FILE_NAME);
            require(file.equals(file.getCanonicalFile())&&file.getParentFile().equals(dir)&&!file.exists()&&file.createNewFile(),"refuse preexisting/symlink file witness");
            byte[] payload=new byte[4096];
            for(int i=0;i<payload.length;i++)payload[i]=(byte)((i*31+17)&255);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(payload);out.getFD().sync();}
            expected=hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(payload));
            modified=file.lastModified();
            require(modified>0&&expected.equals(observe()),"file witness initial bytes");
            // Bind only synthetic row 2 in the two ORIGINAL fixture inserts.
            // No UPDATE or rebind after seeding. he0.u uses substringAfter
            // "/downloads/" on transport pw0.x; this private file path must
            // map unchanged. Exercise the exact pinned APK helper.
            String path=file.getAbsolutePath();
            require(f.createParityWitnessPath==null&&!path.contains("/downloads/"),"unambiguous private witness path");
            require(path.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
                .invoke(null,path,"/downloads/",null,2)),"original path normalization");
            f.createParityWitnessPath=path;
        }
        String pathHash(String path)throws Exception{
            return hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(path.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        void requireExactPath(UiFixture f,Object db,String sql,String stage,String owner)throws Exception{
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,sql,2);
            android.database.Cursor c=null;
            try{
                f.qt.getMethod("I",int.class,String.class).invoke(q,1,f.id(2));
                f.qt.getMethod("h0",int.class,long.class).invoke(q,2,(long)f.task(2));
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,db,q,false,null);
                int count=c.getCount();
                String observed=count==1&&c.moveToFirst()?c.getString(0):null;
                boolean exact=count==1&&file.getAbsolutePath().equals(observed);
                if(!exact)Log.e(TAG,"CP_MEMBER_PARITY_BINDING_FAIL stage="+stage+" owner="+owner+" count="+count+
                    " expected="+pathHash(file.getAbsolutePath())+" observed="+(observed==null?"null":pathHash(observed)));
                require(exact,"exact synthetic file binding "+owner+" "+stage);
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        void requireBinding(UiFixture f,String stage)throws Exception{
            requireExactPath(f,f.ar,"SELECT path FROM CinemanaDownloadItem WHERE id = ? AND downloadTaskId = ? LIMIT 2",stage,"app");
            requireExactPath(f,f.tr,"SELECT path FROM Downloads WHERE external_id = ? AND task_id = ? LIMIT 2",stage,"transport");
        }
        String observe()throws Exception{
            require(file.equals(file.getCanonicalFile())&&file.isFile()&&file.length()==4096&&file.lastModified()==modified,"file witness changed/missing");
            byte[] bytes=new byte[4096];int used=0;
            try(InputStream in=new FileInputStream(file)){
                while(used<bytes.length){int n=in.read(bytes,used,bytes.length-used);require(n>0,"short witness read");used+=n;}
                require(in.read()==-1,"unexpected file growth");
            }
            String digest=hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            require(expected.equals(digest),"file witness bytes changed");return digest;
        }
        void remove()throws Exception{observe();require(file.delete()&&!file.exists(),"exact witness cleanup");}
    }
    private String hexDigest(byte[] bytes){
        StringBuilder h=new StringBuilder();for(byte b:bytes)h.append(String.format(Locale.ROOT,"%02x",b&255));return h.toString();
    }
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
                requireFocused(memberComponent());return list;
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
            require(PKG.equals(str(root.getPackageName())),"exact package group root");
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
                Log.i(TAG,"CP_MEMBER_PARITY_CARD_CLICK mode="+membershipParityMode+" name="+name+" target="+target+" clickable="+b);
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
                requireFocused(memberComponent());
                if(isComposeMember()){
                    find("أعضاء المجموعة · قراءة محدودة",15000).recycle();
                    find("صفحة 1 · "+actual.size()+" عنصر",15000).recycle();
                }
                Set<Integer> drawn=captureParity(label);
                require(drawn.equals(actual)&&currentMemberTitles().equals(actual),"member route not stable or foreign items visible");
                int group=actual.equals(a)?MEMBER_A:MEMBER_B;
                Log.i(TAG,"CP_MEMBER_PARITY_ROUTE_PASS mode="+membershipParityMode+" label="+label+" nativeId="+group+" members="+actual);
                return group;
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("missing exact member set, observed="+currentMemberTitles());
    }
    private boolean isComposeMember(){return "compose".equals(membershipParityMode);}
    private String memberComponent(){return isComposeMember()?COMPOSE:LEGACY;}
    private String memberGroupDigest(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,
            "SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",0);
        android.database.Cursor c=null;
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==3,"exact group digest count");
            int n=0;
            while(c.moveToNext()){
                require(c.getInt(0)==MEMBER_A+n&&(n<2?MEMBER_NAME:MEMBER_EMPTY_NAME).equals(c.getString(1))&&"".equals(c.getString(2)),"exact group digest rows");n++;
                for(int i=0;i<3;i++){
                    require(!c.isNull(i),"null group field");
                    byte[] data=c.getString(i).getBytes("UTF-8");
                    md.update(java.nio.ByteBuffer.allocate(4).putInt(data.length).array());md.update(data);
                }
            }
            require(n==3,"complete group digest");
            return hexDigest(md.digest());
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private String stableMembership(UiFixture f,FileWitness file,String seed,String label)throws Exception{
        membershipRows(f,true);memberBindings(f);
        String data=dataset(f,membershipParityMode+"-"+label),groups=memberGroupDigest(f);
        file.requireBinding(f,label);
        String bytes=file.observe();
        Log.i(TAG,"CP_MEMBER_PARITY_BINDING_PASS mode="+membershipParityMode+" stage="+label+
            " path="+file.pathHash(file.file.getAbsolutePath())+" mtime="+file.modified+" app=verified transport=verified");
        String digest=data+":"+groups+":"+bytes;
        if(seed!=null)require(seed.equals(digest),"read navigation changed measured data "+label);
        Log.i(TAG,"CP_MEMBER_PARITY_STAGE mode="+membershipParityMode+" stage="+label+" groups=3 items=4 transfers=4 data="+data+" groupData="+groups+" file="+bytes+" length=4096");
        return digest;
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
            if(isComposeMember()){
                AccessibilityNodeInfo node=walk(root,"مجموعة جديدة",0,new int[]{1024});
                if(node==null)return false;
                try{return node.isVisibleToUser()&&node.isEnabled();}finally{node.recycle();}
            }
            List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(PKG+":id/create_collection_button");
            try{
                for(AccessibilityNodeInfo n:nodes)if(n.isVisibleToUser())return true;
                return false;
            }finally{for(AccessibilityNodeInfo n:nodes)n.recycle();}
        }finally{root.recycle();}
    }
    private void memberTabWitness(String label)throws Exception{
        requireFocused(memberComponent());
        for(String name:new String[]{"العناصر","المجموعات"}){
            AccessibilityNodeInfo n=find(name,10000);
            try{
                Rect bounds=new Rect();n.getBoundsInScreen(bounds);
                require(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&!bounds.isEmpty(),"original visible tab "+name);
                Log.i(TAG,"CP_MEMBER_PARITY_TAB mode="+membershipParityMode+" label="+label+" name="+name+" bounds="+bounds+" selected="+n.isSelected()+" enabled="+n.isEnabled()+" clickable="+n.isClickable()+" actions="+n.getActionList());
            }finally{n.recycle();}
        }
        Log.i(TAG,"CP_MEMBER_PARITY_TAB_CREATE mode="+membershipParityMode+" label="+label+" visible="+memberCreateVisible());
    }
    private List<String> memberParityEvents(String session)throws Exception{
        List<String> out=new ArrayList<>();
        for(String line:shell("logcat -d -s CPOwnerAuto:I '*:S'").split("\n"))
            if(line.contains("session="+session+" ")&&(line.contains("CP_OWNER_MEMBER_")||line.contains("CP_OWNER_GROUP_READ_BEGIN")||line.contains("CP_OWNER_GROUP_CREATE_BEGIN")))out.add(line);
        return out;
    }
    private String currentMemberSession()throws Exception{
        java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=1(?=\\s|$)").matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'"));
        String session=null;while(m.find())session=m.group(1);
        require(session!=null,"exact Compose member session");return session;
    }
    private void checkMemberParityClose(String session)throws Exception{
        List<String> events=memberParityEvents(session);
        List<String> commands=new ArrayList<>();
        for(String line:events){
            int i=line.indexOf("CP_OWNER_");
            require(i>=0&&!line.contains("CP_OWNER_GROUP_CREATE_BEGIN"),"unexpected group mutation");
            commands.add(line.substring(i).replace("session="+session+" ",""));
        }
        require(commands.equals(Arrays.asList(
            "CP_OWNER_GROUP_READ_BEGIN serial=1",
            "CP_OWNER_MEMBER_BEGIN serial=2 move=OPEN","CP_OWNER_MEMBER_OBSERVED serial=2 rows=2 page=1",
            "CP_OWNER_MEMBER_BACK_BEGIN serial=3","CP_OWNER_MEMBER_BACK_ACK serial=3","CP_OWNER_GROUP_READ_BEGIN serial=4",
            "CP_OWNER_MEMBER_BEGIN serial=5 move=OPEN","CP_OWNER_MEMBER_OBSERVED serial=5 rows=1 page=1",
            "CP_OWNER_MEMBER_BACK_BEGIN serial=6","CP_OWNER_MEMBER_BACK_ACK serial=6","CP_OWNER_GROUP_READ_BEGIN serial=7",
            "CP_OWNER_MEMBER_BEGIN serial=8 move=OPEN","CP_OWNER_MEMBER_OBSERVED serial=8 rows=0 page=1",
            "CP_OWNER_MEMBER_BACK_BEGIN serial=9","CP_OWNER_MEMBER_BACK_ACK serial=9","CP_OWNER_GROUP_READ_BEGIN serial=10")),
            "unexpected exact member commands: "+commands);
        Pattern closed=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
        long deadline=SystemClock.elapsedRealtime()+10000;boolean observed=false;
        do{if(closed.matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'")).find()){observed=true;break;}SystemClock.sleep(100);}
        while(SystemClock.elapsedRealtime()<deadline);
        require(observed,"exact group client close");long start=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        require(events.equals(memberParityEvents(session))&&SystemClock.elapsedRealtime()-start>=11500,"read after group client close");
        Log.i(TAG,"CP_MEMBER_PARITY_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-start));
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            require("legacy".equals(membershipParityMode)||"compose".equals(membershipParityMode),"explicit matrix mode");
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("membership-parity-home");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);membershipRows(f,false);
            FileWitness file=new FileWitness(ctx,f);seedMembership(f);
            String seed=stableMembership(f,file,null,"seed");
            openParity(ctx,LEGACY);find("CP disposable UI 4",15000).recycle();
            if(isComposeMember()){
                clickText("معاينة التنزيلات");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(COMPOSE);
            }
            Set<Integer> before=captureParity("membership-items-before");
            require(before.equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"exact four root items including unassigned row");
            requireFocused(memberComponent());clickText("المجموعات");
            if(isComposeMember())find("صفحة 1 · 3 مجموعة",15000).recycle();
            List<Rect> original=memberCards(MEMBER_NAME,2);
            Rect empty=memberCards(MEMBER_EMPTY_NAME,1).get(0);
            List<Rect> all=new ArrayList<>(original);all.add(empty);
            for(int i=0;i<all.size();i++)for(int j=i+1;j<all.size();j++)require(!Rect.intersects(all.get(i),all.get(j)),"group titles overlap");
            require(captureParity("membership-groups").isEmpty(),"unexpected root items in group grid");
            memberTabWitness("initial-groups");require(memberCreateVisible(),"initial Groups create control");
            stableMembership(f,file,seed,"groups");
            String session=isComposeMember()?currentMemberSession():null;
            Set<Integer> ids=new HashSet<>();
            for(int i=0;i<2;i++){
                setStage("membership-parity-card-"+(i+1));
                require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"card positions changed before exact click");
                clickMemberCard(MEMBER_NAME,original.get(i),all);
                require(ids.add(observeMemberRoute("membership-members-"+(i+1))),"distinct cards routed to same group");
                stableMembership(f,file,seed,"member-"+(i+1));
                shell("input keyevent 4");
                if(isComposeMember())find("صفحة 1 · 3 مجموعة",15000).recycle();
                require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"Back did not restore exact group cards");
                require(captureParity("membership-back-"+(i+1)).isEmpty(),"member route still visible after Back");
                memberTabWitness("back-"+(i+1));
                stableMembership(f,file,seed,"back-"+(i+1));
                if(isComposeMember()){
                    require(memberCreateVisible(),"Compose Back restored create control without tab reselection");
                    if(i==0){
                        List<String> events=memberParityEvents(session);long start=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
                        require(events.equals(memberParityEvents(session))&&SystemClock.elapsedRealtime()-start>=11500,"member polling after Back");
                        Log.i(TAG,"CP_MEMBER_PARITY_IDLE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-start));
                    }
                }
            }
            require(ids.equals(new HashSet<>(Arrays.asList(MEMBER_A,MEMBER_B))),"both native group identities not navigated");
            setStage("membership-parity-empty");
            android.view.accessibility.AccessibilityEvent toast=getUiAutomation().executeAndWaitForEvent(
                ()->clickMemberCard(MEMBER_EMPTY_NAME,empty,all),
                event->{
                    if(event.getEventType()!=android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED||!PKG.equals(str(event.getPackageName())))return false;
                    for(CharSequence msg:event.getText())if("المجموعة فارغة!".equals(str(msg)))return true;
                    return false;
                },10000);
            try{
                require(toast!=null,"empty group toast missing");
                Log.i(TAG,"CP_MEMBER_PARITY_EMPTY_TOAST_PASS mode="+membershipParityMode+" text=المجموعة فارغة!");
                SystemClock.sleep(250);
                shell("screencap -p /data/local/tmp/cp-parity-membership-empty-toast.png");
            }finally{if(toast!=null)toast.recycle();}
            if(isComposeMember())find("صفحة 1 · 3 مجموعة",15000).recycle();
            require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"empty card navigated away");
            require(captureParity("membership-empty-stay").isEmpty(),"empty card opened a member route");
            stableMembership(f,file,seed,"empty");
            setStage("membership-parity-root-tabs");memberTabWitness("after-empty");
            boolean reselected=!memberCreateVisible();
            if(isComposeMember())require(!reselected,"Compose Back/empty must restore Groups directly");
            else if(reselected)clickText("المجموعات");
            find(isComposeMember()?"مجموعة جديدة":"انشاء",15000).recycle();
            requireFocused(memberComponent());require(memberCreateVisible(),"Groups create control");
            require(original.equals(memberCards(MEMBER_NAME,2))&&empty.equals(memberCards(MEMBER_EMPTY_NAME,1).get(0)),"root tab reselection changed group cards");
            require(captureParity("membership-groups-ready").isEmpty(),"foreign items in groups");
            memberTabWitness("groups-ready");stableMembership(f,file,seed,"groups-ready");
            clickText("العناصر");find("CP disposable UI 4",15000).recycle();requireFocused(memberComponent());
            if(isComposeMember())find("صفحة 1 · 4 عنصر",15000).recycle();
            require(before.equals(captureParity("membership-items-after"))&&currentMemberTitles().equals(before),"root item list changed");
            require(!memberCreateVisible(),"group create control remained on Items");
            memberTabWitness("items-after");
            Log.i(TAG,"CP_MEMBER_PARITY_ROOT_PASS mode="+membershipParityMode+" reselected="+reselected+" exactItems=verified");
            if(isComposeMember())checkMemberParityClose(session);
            stableMembership(f,file,seed,"return");
            if(isComposeMember()){clickText("إغلاق");requireFocused(LEGACY);}
            // On ambiguous failure preserve the disposable fixture and all evidence.
            f.cleanup();
            f.transaction(f.ar,()->{
                membershipRows(f,true);
                for(int id=MEMBER_A;id<=MEMBER_EMPTY;id++)f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",id,id==MEMBER_EMPTY?MEMBER_EMPTY_NAME:MEMBER_NAME,"");
                membershipRows(f,false);return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"exact fixture cleanup");
            file.remove();
            Log.i(TAG,"CP_MEMBER_PARITY_CLEANUP_PASS mode="+membershipParityMode+" groups=0 items=0 transfers=0 file=removed");
            result.putString("stream","CP_MEMBER_PARITY_MODE_PASS mode="+membershipParityMode+" duplicate=verified exactMembers=verified emptyToast=verified back=verified same_data=verified file_bytes=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("membership-failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_MEMBER_PARITY_MODE_FAIL",t);
            result.putString("stream","CP_MEMBER_PARITY_MODE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
