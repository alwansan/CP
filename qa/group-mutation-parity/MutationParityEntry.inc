    private static final String FILE_NAME="cp-group-mutation-parity-sentinel.bin";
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
            require(f.mutationPath==null&&!path.contains("/downloads/"),"unambiguous private witness path");
            require(path.equals(f.type("re4").getMethod("h0",String.class,String.class,String.class,int.class)
                .invoke(null,path,"/downloads/",null,2)),"original path normalization");
            f.mutationPath=path;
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
        if(isMutationTitle(n,name)){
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
        if(isMutationTitle(n,name)){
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
    private boolean isMutationTitle(AccessibilityNodeInfo n,String name){
        return PKG.equals(str(n.getPackageName()))&&(PKG+":id/collection_title").equals(str(n.getViewIdResourceName()))&&
            n.isVisibleToUser()&&n.isEnabled()&&name.equals(str(n.getText()));
    }
    private Rect mutationBounds(AccessibilityNodeInfo n){Rect r=new Rect();n.getBoundsInScreen(r);return r;}
    private List<AccessibilityNodeInfo> mutationNodes(AccessibilityNodeInfo root,String id){
        List<AccessibilityNodeInfo> all=root.findAccessibilityNodeInfosByViewId(PKG+":id/"+id),out=new ArrayList<>();
        for(AccessibilityNodeInfo n:all){
            if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&!mutationBounds(n).isEmpty())out.add(n);
            else n.recycle();
        }
        return out;
    }
    private void recycleMutationNodes(List<AccessibilityNodeInfo> nodes){for(AccessibilityNodeInfo n:nodes)n.recycle();}
    // The original RTL layout binds collection_title immediately to the right of imageView10,
    // and cardView (aspect ratio 1:1) directly above title. Accessibility intentionally
    // hides the preview descendants. Derive the hit point only from a fresh exact tree,
    // never a stale screen coordinate or a guessed row ordinal.
    private final class MutationCard implements AutoCloseable{
        final Rect title,menu,grid,preview;final String name,count;
        final AccessibilityNodeInfo overflow;
        MutationCard(Rect t,Rect m,Rect g,Rect p,String n,String c,AccessibilityNodeInfo o){
            title=new Rect(t);menu=new Rect(m);grid=new Rect(g);preview=new Rect(p);name=n;count=c;overflow=AccessibilityNodeInfo.obtain(o);
        }
        boolean same(MutationCard b){
            return title.equals(b.title)&&menu.equals(b.menu)&&grid.equals(b.grid)&&preview.equals(b.preview)&&name.equals(b.name)&&count.equals(b.count);
        }
        @Override public void close(){overflow.recycle();}
    }
    private MutationCard mutationCard(String title,Rect target,List<Rect> others,String expectedCount)throws Exception{
        requireFocused(LEGACY);
        require(others.contains(target),"selected title belongs to observed group set");
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"original group root");
        List<AccessibilityNodeInfo> titles=new ArrayList<>(),menus=new ArrayList<>(),grids=new ArrayList<>(),counts=new ArrayList<>();
        try{
            require(PKG.equals(str(root.getPackageName())),"original package group root");
            titles=mutationNodes(root,"collection_title");menus=mutationNodes(root,"imageView10");
            grids=mutationNodes(root,"collections_recycler");counts=mutationNodes(root,"collection_count");
            require(grids.size()==1,"one original collection grid");
            Rect grid=mutationBounds(grids.get(0));
            require(titles.size()==others.size()&&menus.size()==others.size(),"exact visible group titles and overflow count");
            Set<Rect> current=new HashSet<>();AccessibilityNodeInfo selected=null,overflow=null;Rect menu=null;
            for(AccessibilityNodeInfo t:titles){
                Rect b=mutationBounds(t);require(grid.contains(b)&&current.add(b),"unique current grid title");
                if(b.equals(target)&&isMutationTitle(t,title)){require(selected==null,"duplicate target title");selected=t;}
            }
            require(current.equals(new HashSet<>(others))&&selected!=null,"fresh exact title set, identity and bounds");
            for(AccessibilityNodeInfo o:menus){
                Rect b=mutationBounds(o);
                // Original RTL resource places the overflow to the LEFT of this title.
                // Both occupy the same text row. No other menu may match it.
                int edge=Math.abs(target.left-b.right);
                if(edge<=Math.max(2,target.height()/4)&&Math.abs(b.centerY()-target.centerY())<=target.height()&&b.left<target.left){
                    require(overflow==null,"ambiguous selected overflow");overflow=o;menu=b;
                }
            }
            require(overflow!=null&&grid.contains(menu)&&overflow.isClickable()&&"المزيد".equals(str(overflow.getContentDescription())),"exact adjacent original overflow");
            String count="";int found=0;
            for(AccessibilityNodeInfo c:counts){
                Rect b=mutationBounds(c);String value=str(c.getText());
                if(!value.isEmpty()&&b.top>=target.bottom-2&&b.top<=target.bottom+target.height()/2&&
                    b.left>=target.left&&b.right<=target.right+2){
                    require(++found==1,"ambiguous selected count");count=value;
                }
            }
            require(expectedCount.equals(count),"selected card count expected="+expectedCount+" actual="+count);
            // Preview source is a square above title, with small horizontal inset.
            // Use a central interior region strictly inside its horizontal title span,
            // separated from title/menu and every other card row.
            int width=target.width(),x=target.centerX(),y=target.top-width/2;
            require(width>=2*target.height(),"unexpected clipped title geometry");
            Rect preview=new Rect(x-width/8,y-width/8,x+width/8,y+width/8);
            require(!preview.isEmpty()&&grid.contains(preview)&&preview.bottom<target.top,"bounded preview interior");
            for(Rect b:others){
                require(!Rect.intersects(preview,b),"preview overlaps title");
                if(!b.equals(target)){
                    // A different title in this column must be separated by a full row.
                    if(b.left<target.right&&b.right>target.left&&b.top<target.top)
                        require(b.bottom<preview.top,"preview overlaps preceding card row");
                }
            }
            for(AccessibilityNodeInfo o:menus)require(!Rect.intersects(preview,mutationBounds(o)),"preview overlaps overflow");
            for(AccessibilityNodeInfo c:counts)require(!Rect.intersects(preview,mutationBounds(c)),"preview overlaps count");
            AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain(selected);
            for(int depth=0;depth<6&&n!=null;depth++){
                Rect b=mutationBounds(n);
                Log.i(TAG,"CP_LEGACY_MUTATION_ANCESTOR depth="+depth+" id="+str(n.getViewIdResourceName())+" class="+str(n.getClassName())+
                    " bounds="+b+" visible="+n.isVisibleToUser()+" enabled="+n.isEnabled()+" clickable="+n.isClickable());
                AccessibilityNodeInfo parent=n.getParent();n.recycle();n=parent;
            }
            if(n!=null)n.recycle();
            return new MutationCard(target,menu,grid,preview,title,count,overflow);
        }finally{
            recycleMutationNodes(titles);recycleMutationNodes(menus);recycleMutationNodes(grids);recycleMutationNodes(counts);root.recycle();
        }
    }
    private Rect duplicateTarget(List<Rect> all)throws Exception{
        // The first viewport order is not an identity. Select the unique
        // visible exact same-name title whose original count is "عنصرين".
        // Opening its actual members remains mandatory before any write.
        requireFocused(LEGACY);
        List<Rect> candidates=memberCards(MEMBER_NAME,2),matched=new ArrayList<>();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"root for duplicate count");
        List<AccessibilityNodeInfo> counts=new ArrayList<>();
        try{
            require(PKG.equals(str(root.getPackageName())),"original duplicate root");
            counts=mutationNodes(root,"collection_count");
            for(Rect target:candidates)for(AccessibilityNodeInfo c:counts){
                Rect b=mutationBounds(c);
                if("عنصرين".equals(str(c.getText()))&&b.top>=target.bottom-2&&b.top<=target.bottom+target.height()/2&&
                    b.left>=target.left&&b.right<=target.right+2)matched.add(target);
            }
            require(matched.size()==1&&all.contains(matched.get(0)),"unique duplicate selected by exact count");
            return new Rect(matched.get(0));
        }finally{recycleMutationNodes(counts);root.recycle();}
    }
    private void clickMemberCard(String name,Rect target,List<Rect> others,String expectedCount)throws Exception{
        try(MutationCard a=mutationCard(name,target,others,expectedCount)){
            SystemClock.sleep(300);
            try(MutationCard c=mutationCard(name,target,others,expectedCount)){
                require(a.same(c),"card changed during selection");
                // A single physical touch on the verified preview, which the pinned
                // q42 binding routes to ew0.w1. No fallback after an attempted click.
                Log.i(TAG,"CP_LEGACY_MUTATION_CARD_TOUCH title="+name+" count="+c.count+" titleBounds="+c.title+" menu="+c.menu+" preview="+c.preview+
                    " x="+c.preview.centerX()+" y="+c.preview.centerY());
                shell("input tap "+c.preview.centerX()+" "+c.preview.centerY());
            }
        }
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
    private static final String RENAMED="CP renamed fixture";
    private boolean isComposeMember(){return "compose".equals(membershipParityMode);}
    private String memberComponent(){return isComposeMember()?COMPOSE:LEGACY;}
    private void editableNodes(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth,int[] budget){
        if(n==null||depth>24||budget[0]--<=0)return;
        Rect b=new Rect();n.getBoundsInScreen(b);
        if(PKG.equals(str(n.getPackageName()))&&n.isVisibleToUser()&&n.isEnabled()&&n.isEditable()&&
            "android.widget.EditText".equals(str(n.getClassName()))&&!b.isEmpty())out.add(AccessibilityNodeInfo.obtain(n));
        for(int i=0;i<n.getChildCount()&&budget[0]>0;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{editableNodes(child,out,depth+1,budget);}finally{child.recycle();}
        }
    }
    private AccessibilityNodeInfo exactDialogField(){
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"create dialog root");
        AccessibilityNodeInfo title=null,yes=null,no=null;
        List<AccessibilityNodeInfo> fields=new ArrayList<>();
        try{
            require(PKG.equals(str(root.getPackageName())),"not original app create dialog");
            title=uniqueSurfaceNode(root,"اسم المجموعة");yes=uniqueSurfaceNode(root,"موافق");no=uniqueSurfaceNode(root,"إلغاء");
            require(title!=null&&yes!=null&&no!=null&&
                "com.cinemana.pro:id/alertTitle".equals(str(title.getViewIdResourceName()))&&
                "android:id/button1".equals(str(yes.getViewIdResourceName()))&&
                "android:id/button2".equals(str(no.getViewIdResourceName()))&&yes.isEnabled()&&yes.isClickable()&&no.isEnabled()&&no.isClickable(),"exact original create dialog controls required");
            editableNodes(root,fields,0,new int[]{1024});
            require(fields.size()==1,"unique original create input");
            return AccessibilityNodeInfo.obtain(fields.get(0));
        }finally{
            for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,yes,no})if(n!=null)n.recycle();
            for(AccessibilityNodeInfo n:fields)n.recycle();root.recycle();
        }
    }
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
    // Actual original view ID from item_downloads_collection.xml. Require a
    // unique enabled clickable overflow inside the selected card's ancestor.
    private void mutationMenu(String title,Rect target,List<Rect> others)throws Exception{
        String count=MEMBER_EMPTY_NAME.equals(title)?"":"عنصرين";
        try(MutationCard a=mutationCard(title,target,others,count)){
            SystemClock.sleep(300);
            try(MutationCard c=mutationCard(title,target,others,count)){
                require(a.same(c),"overflow target changed before click");
                require(c.overflow.performAction(AccessibilityNodeInfo.ACTION_CLICK),"exact original adjacent overflow click");
                Log.i(TAG,"CP_LEGACY_MUTATION_MENU target="+target+" menu="+c.menu+" title="+title+" count="+c.count);
            }
        }
        find("تغيير الاسم",10000).recycle();find("حذف",10000).recycle();
        requireFocused(LEGACY);
    }
    private void renameDialog(String oldName,String nextName)throws Exception{
        clickText("تغيير الاسم");find("اسم المجموعة",10000).recycle();
        AccessibilityNodeInfo field=exactDialogField();
        try{
            require(oldName.equals(str(field.getText())),"rename dialog must show exact old name");
            Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,nextName);
            require(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b),"rename input action");
        }finally{field.recycle();}
        long end=SystemClock.elapsedRealtime()+5000;
        do{
            field=exactDialogField();
            try{if(nextName.equals(str(field.getText())))return;}finally{field.recycle();}
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("rename field did not retain exact input");
    }
    private void deletionDialog()throws Exception{
        clickText("حذف");find("هل تريد الحذف؟",10000).recycle();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"delete dialog root");
        AccessibilityNodeInfo title=null,yes=null,no=null,message=null;
        try{
            require(PKG.equals(str(root.getPackageName())),"delete dialog exact package");
            title=uniqueSurfaceNode(root,"حذف");message=uniqueSurfaceNode(root,"هل تريد الحذف؟");
            yes=uniqueSurfaceNode(root,"نعم");no=uniqueSurfaceNode(root,"كلا");
            require(title!=null&&message!=null&&yes!=null&&no!=null&&
                (PKG+":id/alertTitle").equals(str(title.getViewIdResourceName()))&&
                "android:id/button1".equals(str(yes.getViewIdResourceName()))&&"android:id/button2".equals(str(no.getViewIdResourceName()))&&
                yes.isClickable()&&yes.isEnabled()&&no.isClickable()&&no.isEnabled(),"exact original deletion confirmation");
        }finally{for(AccessibilityNodeInfo n:new AccessibilityNodeInfo[]{title,message,yes,no})if(n!=null)n.recycle();root.recycle();}
    }
    private Map<Integer,String> mutationGroups(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,name,image FROM DownloadsCollectionItem ORDER BY id LIMIT 4",0);
        android.database.Cursor c=null;Map<Integer,String> out=new TreeMap<>();
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()<=3,"foreign group count");
            while(c.moveToNext()){
                int id=c.getInt(0);String name=c.getString(1);
                require((id==MEMBER_A&&(MEMBER_NAME.equals(name)||RENAMED.equals(name)))||
                    (id==MEMBER_B&&MEMBER_NAME.equals(name))||(id==MEMBER_EMPTY&&MEMBER_EMPTY_NAME.equals(name)),"foreign group or wrong rename identity");
                require("".equals(c.getString(2))&&out.put(id,name)==null,"group image/identity drift");
            }
            return out;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    private List<Integer> mutationBindings(UiFixture f)throws Exception{
        Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,"SELECT id,downloadTaskId,collectionID,title FROM CinemanaDownloadItem ORDER BY id LIMIT 5",0);
        android.database.Cursor c=null;List<Integer> out=new ArrayList<>();
        try{
            c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,f.ar,q,false,null);
            require(c.getCount()==4,"all four app rows must survive");
            int n=0;
            while(c.moveToNext()){
                n++;int group=c.getInt(2);
                require(f.id(n).equals(c.getString(0))&&f.task(n)==c.getInt(1)&&("CP disposable UI "+n).equals(c.getString(3)),"item identity drift");
                require(n<=2?(group==MEMBER_A||group==0):n==3?group==MEMBER_B:group==0,"foreign/unrelated collection binding");
                out.add(group);
            }
            return out;
        }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
    }
    // Full bounded synthetic app/transport fields, except only collectionID
    // which is measured separately as an exact permitted mutation.
    private String mutationOtherData(UiFixture f)throws Exception{
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        for(boolean app:new boolean[]{true,false}){
            Object q=f.qt.getMethod("a",String.class,int.class).invoke(null,app?
                "SELECT * FROM CinemanaDownloadItem ORDER BY id LIMIT 5":"SELECT * FROM Downloads ORDER BY task_id,external_id LIMIT 5",0);
            android.database.Cursor c=null;
            try{
                c=(android.database.Cursor)f.type("lh0").getMethod("b",f.rt,f.type("bi4"),boolean.class,CancellationSignal.class).invoke(null,app?f.ar:f.tr,q,false,null);
                require(c.getCount()==4,"exact four rows in each owner");
                int collection=c.getColumnIndex("collectionID");
                if(app)require(collection>=0,"collection column");
                md.update((byte)(app?1:2));
                while(c.moveToNext()){
                    for(int i=0;i<c.getColumnCount();i++){
                        if(app&&i==collection)continue;
                        byte[] column=c.getColumnName(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(column.length).array());md.update(column);
                        int kind=c.getType(i);md.update((byte)kind);
                        if(kind==android.database.Cursor.FIELD_TYPE_NULL)continue;
                        byte[] data=kind==android.database.Cursor.FIELD_TYPE_BLOB?c.getBlob(i):c.getString(i).getBytes("UTF-8");
                        md.update(java.nio.ByteBuffer.allocate(4).putInt(data.length).array());md.update(data);
                    }
                }
            }finally{try{if(c!=null)c.close();}finally{f.qt.getMethod("c").invoke(q);}}
        }
        return hexDigest(md.digest());
    }
    private String mutationWitness(UiFixture f,FileWitness file,Map<Integer,String> groups,List<Integer> bindings,String seed,String label)throws Exception{
        long end=SystemClock.elapsedRealtime()+15000;boolean matched=false;
        do{
            if(groups.equals(mutationGroups(f))&&bindings.equals(mutationBindings(f))){matched=true;break;}
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<end);
        require(matched,"missing exact mutation state "+label);
        SystemClock.sleep(600);
        require(groups.equals(mutationGroups(f))&&bindings.equals(mutationBindings(f)),"mutation state not stable "+label);
        String data=mutationOtherData(f);file.requireBinding(f,label);String bytes=file.observe();
        if(seed!=null)require(seed.equals(data),"non-membership fields changed "+label);
        Log.i(TAG,"CP_MUTATION_PARITY_STAGE mode="+membershipParityMode+" stage="+label+" groups="+groups.keySet()+" bindings="+bindings+
            " renamed="+RENAMED.equals(groups.get(MEMBER_A))+" otherData="+data+" file="+bytes+" length=4096 path="+file.pathHash(file.file.getAbsolutePath())+" mtime="+file.modified);
        return data;
    }
    private List<Rect> originalGroups(boolean renamed,boolean removed,boolean emptyRemoved)throws Exception{
        List<Rect> out=new ArrayList<>();
        out.addAll(memberCards(MEMBER_NAME,renamed||removed?1:2));
        if(renamed&&!removed)out.add(memberCards(RENAMED,1).get(0));
        if(removed)require(memberCards(RENAMED,0).isEmpty(),"deleted populated card still visible");
        if(!emptyRemoved)out.add(memberCards(MEMBER_EMPTY_NAME,1).get(0));
        else require(memberCards(MEMBER_EMPTY_NAME,0).isEmpty(),"deleted empty card still visible");
        for(int i=0;i<out.size();i++)for(int j=i+1;j<out.size();j++)require(!Rect.intersects(out.get(i),out.get(j)),"overlapping group titles");
        return out;
    }
    private void mutationCapture(String label)throws Exception{
        require(captureParity("mutation-"+label).isEmpty(),"foreign items on group surface "+label);
    }

    // Use real current card geometry and Arabic owner prompts; no raw ID command.
    private List<Rect> parityComposeGroups(boolean renamed,boolean removed,boolean emptyRemoved)throws Exception{
        requireFocused(COMPOSE);
        int count=emptyRemoved?1:removed?2:3;
        find("صفحة 1 · "+count+" مجموعة",15000).recycle();
        List<Rect> rows=new ArrayList<>(memberUiCards(MEMBER_NAME,renamed||removed?1:2));
        if(renamed&&!removed)rows.add(memberUiCards(RENAMED,1).get(0));
        if(removed)require(memberUiCards(RENAMED,0).isEmpty(),"deleted card not drawn");
        if(!emptyRemoved)rows.add(memberUiCards(MEMBER_EMPTY_NAME,1).get(0));
        else require(memberUiCards(MEMBER_EMPTY_NAME,0).isEmpty(),"empty card removed");
        rows.sort(Comparator.comparingInt((Rect r)->r.top).thenComparingInt(r->r.left));
        require(rows.size()==count,"exact current group count");
        for(int i=0;i<rows.size();i++){
            if(i>0)require(rows.get(i-1).bottom<=rows.get(i).top,"nonoverlapping cards");
            AccessibilityNodeInfo node=find("إدارة "+(i+1),15000);
            try{Rect b=mutationBounds(node),card=rows.get(i);require(node.isEnabled()&&b.centerY()>=card.top&&b.centerY()<=card.bottom&&!Rect.intersects(b,card),"current row management control");}
            finally{node.recycle();}
        }
        return rows;
    }
    private void parityComposeMenu(String title,int ordinal,int duplicates,boolean renamed,boolean removed,boolean emptyRemoved)throws Exception{
        List<Rect> cards=parityComposeGroups(renamed,removed,emptyRemoved);
        require(ordinal>=1&&ordinal<=cards.size()&&memberUiCards(title,duplicates).contains(cards.get(ordinal-1)),"exact current titled row");
        clickEnabledText("إدارة "+ordinal);find("إدارة المجموعة",15000).recycle();find(title,15000).recycle();
    }
    private void parityComposeRename()throws Exception{
        clickEnabledText("إعادة التسمية");find("إعادة تسمية المجموعة",15000).recycle();
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        require(root!=null,"own rename dialog");List<AccessibilityNodeInfo> fields=new ArrayList<>();
        try{
            require(PKG.equals(str(root.getPackageName())),"own package");
            editableNodes(root,fields,0,new int[]{1024});require(fields.size()==1,"exact rename field");
            require(MEMBER_NAME.equals(str(fields.get(0).getText())),"prefilled name");
            Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,RENAMED);
            require(fields.get(0).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"synthetic rename value");
        }finally{for(AccessibilityNodeInfo n:fields)n.recycle();root.recycle();}
        find(RENAMED,15000).recycle();clickEnabledText("متابعة");
        find("مراجعة إعادة التسمية",15000).recycle();find(MEMBER_NAME,15000).recycle();find("عدد العناصر: 2",15000).recycle();find("الاسم الجديد: "+RENAMED,15000).recycle();
    }
    private void parityComposeDelete(String title,int count)throws Exception{
        clickEnabledText("حذف المجموعة");find("مراجعة حذف المجموعة",15000).recycle();
        find(title,15000).recycle();find("عدد العناصر: "+count,15000).recycle();find("تُزال المجموعة فقط، وتبقى ملفات التنزيل والعناصر دون حذف.",15000).recycle();
    }
    private void parityComposeResult(String message,int count)throws Exception{
        find(message,15000).recycle();find("صفحة 1 · "+count+" مجموعة",15000).recycle();requireFocused(COMPOSE);
    }
    private String parityComposeSession()throws Exception{
        java.util.regex.Matcher m=Pattern.compile("CP_OWNER_GROUP_READ_BEGIN session=([a-f0-9]+) serial=1(?=\\s|$)").matcher(shell("logcat -d -s CPOwnerAuto:I '*:S'"));
        String session=null;while(m.find())session=m.group(1);require(session!=null,"current group session");return session;
    }
    private void parityComposeClosed(String session)throws Exception{
        Pattern closed=Pattern.compile("CP_OWNER_GROUP_CLOSED session="+Pattern.quote(session)+"(?=\\s|$)");
        long end=SystemClock.elapsedRealtime()+10000;String logs="";
        do{logs=shell("logcat -d -s CPOwnerAuto:I '*:S'");if(closed.matcher(logs).find())break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<end);
        require(closed.matcher(logs).find(),"matching group close");
        long at=SystemClock.elapsedRealtime();SystemClock.sleep(11500);
        logs=shell("logcat -d -s CPOwnerAuto:I '*:S'");
        java.util.regex.Matcher stop=closed.matcher(logs);require(stop.find()&&!logs.substring(stop.end()).contains("session="+session+" serial="),"no commands after close");
        Log.i(TAG,"CP_MUTATION_PARITY_CLOSE_PASS session="+session+" observedMs="+(SystemClock.elapsedRealtime()-at));
    }
    private void parityComposeMutation(UiFixture f,FileWitness file,Map<Integer,String> groups,List<Integer> original,List<Integer> unassigned,String seed)throws Exception{
        List<Rect> cards=parityComposeGroups(false,false,false);String session=parityComposeSession();
        mutationCapture("groups-before");
        List<Rect> duplicates=memberUiCards(MEMBER_NAME,2);
        require(duplicates.get(0).equals(cards.get(0)),"first duplicate card");
        memberUiClick(MEMBER_NAME,duplicates.get(0),2);
        require(observeMemberRoute("mutation-target-members")==MEMBER_A,"target exact member set");
        clickEnabledText("رجوع");require(cards.equals(parityComposeGroups(false,false,false)),"exact card restored");
        setStage("mutation-compose-rename-cancel");
        parityComposeMenu(MEMBER_NAME,1,2,false,false,false);mutationCapture("rename-menu");
        parityComposeRename();mutationCapture("rename-cancel-dialog");clickEnabledText("إلغاء");
        parityComposeResult("تم إلغاء العملية",3);parityComposeGroups(false,false,false);mutationWitness(f,file,groups,original,seed,"rename-cancel");mutationCapture("rename-canceled");
        setStage("mutation-compose-rename-confirm");parityComposeMenu(MEMBER_NAME,1,2,false,false,false);
        parityComposeRename();mutationCapture("rename-confirm-dialog");clickEnabledText("تأكيد إعادة التسمية");
        parityComposeResult("تم تعديل المجموعة",3);groups.put(MEMBER_A,RENAMED);mutationWitness(f,file,groups,original,seed,"rename-commit");
        cards=parityComposeGroups(true,false,false);require(memberUiCards(RENAMED,1).get(0).equals(cards.get(0)),"renamed exact card");
        mutationCapture("renamed");memberUiClick(RENAMED,cards.get(0),1);require(observeMemberRoute("mutation-renamed-members")==MEMBER_A,"renamed members");
        clickEnabledText("رجوع");parityComposeGroups(true,false,false);mutationWitness(f,file,groups,original,seed,"rename-route");
        setStage("mutation-compose-delete-cancel");parityComposeMenu(RENAMED,1,1,true,false,false);
        parityComposeDelete(RENAMED,2);mutationCapture("delete-cancel-dialog");clickEnabledText("إلغاء");
        parityComposeResult("تم إلغاء العملية",3);parityComposeGroups(true,false,false);mutationWitness(f,file,groups,original,seed,"delete-cancel");mutationCapture("delete-canceled");
        setStage("mutation-compose-delete-populated");parityComposeMenu(RENAMED,1,1,true,false,false);
        parityComposeDelete(RENAMED,2);mutationCapture("delete-confirm-dialog");clickEnabledText("تأكيد حذف المجموعة");
        parityComposeResult("تم تعديل المجموعة",2);groups.remove(MEMBER_A);mutationWitness(f,file,groups,unassigned,seed,"delete-populated");
        cards=parityComposeGroups(true,true,false);mutationCapture("deleted-populated");
        require(memberUiCards(MEMBER_NAME,1).get(0).equals(cards.get(0)),"surviving duplicate");memberUiClick(MEMBER_NAME,cards.get(0),1);
        require(observeMemberRoute("mutation-survivor-members")==MEMBER_B,"survivor members");clickEnabledText("رجوع");
        parityComposeGroups(true,true,false);mutationWitness(f,file,groups,unassigned,seed,"survivor-route");
        setStage("mutation-compose-delete-empty");parityComposeMenu(MEMBER_EMPTY_NAME,2,1,true,true,false);
        parityComposeDelete(MEMBER_EMPTY_NAME,0);mutationCapture("delete-empty-dialog");clickEnabledText("تأكيد حذف المجموعة");
        parityComposeResult("تم تعديل المجموعة",1);groups.remove(MEMBER_EMPTY);mutationWitness(f,file,groups,unassigned,seed,"delete-empty");
        parityComposeGroups(true,true,true);mutationCapture("deleted-empty");
        clickText("العناصر");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(COMPOSE);
        require(captureParity("mutation-items-after").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"all items survive");
        parityComposeClosed(session);mutationWitness(f,file,groups,unassigned,seed,"return");clickText("إغلاق");requireFocused(LEGACY);
    }

    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            require("legacy".equals(membershipParityMode)||"compose".equals(membershipParityMode),"explicit isolated mode");
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            getUiAutomation().setServiceInfo(info);
            Context ctx=getTargetContext();
            require(PKG.equals(ctx.getPackageName())&&"com.shabakaty.cinemana.CinemanaApplication".equals(ctx.getApplicationContext().getClass().getName()),"original owner application");
            guardSelfTest();setStage("mutation-home");openSurfaceHome(ctx);
            UiFixture f=new UiFixture(ctx);membershipRows(f,false);
            FileWitness file=new FileWitness(ctx,f);seedMembership(f);
            Map<Integer,String> groups=new TreeMap<>();groups.put(MEMBER_A,MEMBER_NAME);groups.put(MEMBER_B,MEMBER_NAME);groups.put(MEMBER_EMPTY,MEMBER_EMPTY_NAME);
            List<Integer> original=Arrays.asList(MEMBER_A,MEMBER_A,MEMBER_B,0),unassigned=Arrays.asList(0,0,MEMBER_B,0);
            String seed=mutationWitness(f,file,groups,original,null,"seed");
            openParity(ctx,LEGACY);find("CP disposable UI 4",15000).recycle();
            if(isComposeMember()){clickText("معاينة التنزيلات");find("صفحة 1 · 4 عنصر",15000).recycle();requireFocused(COMPOSE);}
            require(captureParity("mutation-items-before").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"all root items");
            clickText("المجموعات");
            if(isComposeMember())parityComposeMutation(f,file,groups,original,unassigned,seed);
            else {
            List<Rect> all=originalGroups(false,false,false);
            Rect target=duplicateTarget(all);
            mutationCapture("groups-before");
            // Prove selected same-name card is group A before any mutation.
            clickMemberCard(MEMBER_NAME,target,all,"عنصرين");
            require(observeMemberRoute("mutation-target-members")==MEMBER_A,"target must be group A");
            shell("input keyevent 4");originalGroups(false,false,false);
            if(!memberCreateVisible())clickText("المجموعات");
            find("انشاء",15000).recycle();require(memberCreateVisible(),"Groups restored");
            List<Rect> restored=originalGroups(false,false,false);
            require(new HashSet<>(all).equals(new HashSet<>(restored))&&target.equals(duplicateTarget(restored)),"exact target card restored");
            all=restored;
            setStage("mutation-rename-cancel");mutationMenu(MEMBER_NAME,target,all);mutationCapture("rename-menu");
            renameDialog(MEMBER_NAME,RENAMED);mutationCapture("rename-cancel-dialog");clickText("إلغاء");
            all=originalGroups(false,false,false);mutationWitness(f,file,groups,original,seed,"rename-cancel");mutationCapture("rename-canceled");
            target=duplicateTarget(all);
            setStage("mutation-rename-confirm");mutationMenu(MEMBER_NAME,target,all);renameDialog(MEMBER_NAME,RENAMED);
            mutationCapture("rename-confirm-dialog");clickText("موافق");
            groups.put(MEMBER_A,RENAMED);
            mutationWitness(f,file,groups,original,seed,"rename-commit");
            all=originalGroups(true,false,false);target=memberCards(RENAMED,1).get(0);mutationCapture("renamed");
            clickMemberCard(RENAMED,target,all,"عنصرين");require(observeMemberRoute("mutation-renamed-members")==MEMBER_A,"rename must preserve actual members");
            shell("input keyevent 4");originalGroups(true,false,false);
            if(!memberCreateVisible())clickText("المجموعات");
            find("انشاء",15000).recycle();require(memberCreateVisible(),"Groups restored after renamed member route");
            all=originalGroups(true,false,false);target=memberCards(RENAMED,1).get(0);
            mutationWitness(f,file,groups,original,seed,"rename-route");
            setStage("mutation-delete-cancel");mutationMenu(RENAMED,target,all);deletionDialog();mutationCapture("delete-cancel-dialog");clickText("كلا");
            originalGroups(true,false,false);mutationWitness(f,file,groups,original,seed,"delete-cancel");mutationCapture("delete-canceled");
            setStage("mutation-delete-populated");all=originalGroups(true,false,false);target=memberCards(RENAMED,1).get(0);
            mutationMenu(RENAMED,target,all);deletionDialog();mutationCapture("delete-confirm-dialog");clickText("نعم");
            groups.remove(MEMBER_A);mutationWitness(f,file,groups,unassigned,seed,"delete-populated");
            all=originalGroups(true,true,false);mutationCapture("deleted-populated");
            // Surviving duplicate has its own exact member; no foreign row was removed.
            Rect survivor=memberCards(MEMBER_NAME,1).get(0);
            clickMemberCard(MEMBER_NAME,survivor,all,"عنصر واحد");require(observeMemberRoute("mutation-survivor-members")==MEMBER_B,"survivor exact members");
            shell("input keyevent 4");originalGroups(true,true,false);
            if(!memberCreateVisible())clickText("المجموعات");
            find("انشاء",15000).recycle();all=originalGroups(true,true,false);
            mutationWitness(f,file,groups,unassigned,seed,"survivor-route");
            setStage("mutation-delete-empty");Rect empty=memberCards(MEMBER_EMPTY_NAME,1).get(0);
            mutationMenu(MEMBER_EMPTY_NAME,empty,all);deletionDialog();mutationCapture("delete-empty-dialog");clickText("نعم");
            groups.remove(MEMBER_EMPTY);mutationWitness(f,file,groups,unassigned,seed,"delete-empty");
            originalGroups(true,true,true);mutationCapture("deleted-empty");
            clickText("العناصر");find("CP disposable UI 4",15000).recycle();requireFocused(LEGACY);
            require(captureParity("mutation-items-after").equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"all items survive group deletion");
            mutationWitness(f,file,groups,unassigned,seed,"return");
            }
            f.cleanup();
            f.transaction(f.ar,()->{
                require(groups.equals(mutationGroups(f)),"exact final group cleanup witness");
                f.delete(f.ar,"DELETE FROM DownloadsCollectionItem WHERE id = ? AND name = ? AND image = ?",MEMBER_B,MEMBER_NAME,"");
                require(mutationGroups(f).isEmpty(),"group cleanup");return null;
            });
            require(f.count(f.ar,"CinemanaDownloadItem")==0&&f.count(f.tr,"Downloads")==0,"exact fixture cleanup");
            file.remove();
            Log.i(TAG,"CP_MUTATION_PARITY_CLEANUP_PASS mode="+membershipParityMode+" groups=0 items=0 transfers=0 file=removed");
            result.putString("stream","CP_GROUP_MUTATION_PARITY_MODE_PASS mode="+membershipParityMode+" renameCancel=verified renameId=verified deleteCancel=verified unassign=verified emptyDelete=verified survivor=verified otherData=verified fileBytes=verified cleanup=verified\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            try{captureParity("mutation-failure");diagnose();}catch(Throwable ignored){}
            Log.e(TAG,"CP_GROUP_MUTATION_PARITY_MODE_FAIL",t);
            result.putString("stream","CP_GROUP_MUTATION_PARITY_MODE_FAIL "+Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
