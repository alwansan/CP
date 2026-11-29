
    private static final String QUERY_TEXT="cpqaquery";
    private static final class QueryFrame {
        SearchFrame graph;
        Rect editor,clear,editorRaw,editorStrict;
        int editorFlags,editorMin;
        Rect[] tabs=new Rect[3];
        String ui,model,edit,full,labels,ime,x,y;
        boolean focused,tabShown,pagerShown,iconified;
        int selected,page,modelTab,tabMask;
        String core(){
            return ui+"|"+model+"|"+edit+"|"+full+"|"+labels+"|"+ime+"|"+focused+"|"+tabShown+"|"+pagerShown+"|"+iconified+"|"+selected+"|"+page+"|"+modelTab+"|"+tabMask;
        }
        boolean sameGraph(QueryFrame other){
            return other!=null&&graph.home==other.graph.home&&graph.root==other.graph.root&&graph.ctrl==other.graph.ctrl&&graph.leaf==other.graph.leaf&&graph.vm==other.graph.vm&&graph.year==other.graph.year;
        }
        boolean same(QueryFrame other){
            return sameGraph(other)&&core().equals(other.core())&&x.equals(other.x)&&y.equals(other.y)&&Objects.equals(editor,other.editor)&&Objects.equals(clear,other.clear)&&Objects.equals(editorRaw,other.editorRaw)&&Objects.equals(editorStrict,other.editorStrict)&&editorFlags==other.editorFlags&&editorMin==other.editorMin&&Arrays.equals(tabs,other.tabs);
        }
    }
    private String queryValue(Object vm,String field)throws Exception{
        Object live=vm.getClass().getField(field).get(vm);
        Object val=live.getClass().getMethod("getValue").invoke(live);
        require(val instanceof String,"bounded original query value");
        String s=(String)val;
        require(s.isEmpty()||QUERY_TEXT.startsWith(s),"only exact bounded synthetic query or prefix");
        return s;
    }
    private String queryResult(Object vm,String field)throws Exception{
        Object live=vm.getClass().getField(field).get(vm);
        Object val=live.getClass().getMethod("getValue").invoke(live);
        if(val==null)return "NONE:absent";
        require("com.shabakaty.downloader.tj".equals(val.getClass().getName()),"actual original result wrapper");
        Object status=val.getClass().getField("a").get(val);
        return searchStatusName(status)+":"+(val.getClass().getField("b").get(val)==null?"absent":"present");
    }
    private String queryExpected(int year,String query,int tab){
        String base=searchExpected(year,0,0);
        String old="v="+filterScalar("")+";query="+filterScalar("")+";tabs=3;selected=0;page=0;modelTab=0";
        require(base.endsWith(old),"exact typed baseline");
        return base.substring(0,base.length()-old.length())+"v="+filterScalar(query)+";query="+filterScalar(query)+";tabs=3;selected="+tab+";page="+tab+";modelTab="+tab;
    }
    // Actual editor may be clipped by its parent or not clickable as a button.
    // Require the original attached, shown, enabled, touch-focusable editor and
    // a safe visible intersection (24dp each axis); never request focus here.
    private Rect queryEditorBounds(android.view.View editor,QueryFrame f){
        f.editorFlags=(editor.isAttachedToWindow()?1:0)|(editor.isShown()?2:0)|(editor.isEnabled()?4:0)|
            (editor.isFocusable()?8:0)|(editor.isFocusableInTouchMode()?16:0)|(editor.isClickable()?32:0);
        f.editorMin=Math.max(1,(int)Math.ceil(24*editor.getResources().getDisplayMetrics().density));
        int[] xy=new int[2],rootXY=new int[2];
        editor.getLocationOnScreen(xy);
        f.editorRaw=new Rect(xy[0],xy[1],xy[0]+editor.getWidth(),xy[1]+editor.getHeight());
        f.editorStrict=settingsBounds(editor);
        Rect visible=new Rect();
        if((f.editorFlags&31)!=31||!editor.getGlobalVisibleRect(visible))return null;
        editor.getRootView().getLocationOnScreen(rootXY);
        visible.offset(rootXY[0],rootXY[1]);
        if(!visible.intersect(f.editorRaw)||visible.left<0||visible.top<0||visible.width()<f.editorMin||visible.height()<f.editorMin)return null;
        return visible;
    }
    private String queryRect(Rect r){
        return r==null?"none":r.left+","+r.top+","+r.right+","+r.bottom;
    }
    // gk1 a6f721c98... lines 445,541-605,934-1031,1670-1678:
    // both original wrapper statuses EMPTY => both surfaces GONE; otherwise VISIBLE.
    private boolean queryTabsExpected(QueryFrame f){
        return !(f.x.startsWith("EMPTY:")&&f.y.startsWith("EMPTY:"));
    }
    private QueryFrame queryInspect(HomeDockObserver observer)throws Exception{
        SearchFrame graph=searchInspect(observer,SEARCH_START);
        if(graph==null)return null;
        final QueryFrame[] result={null};
        onMainChecked(()->{
            if(observer.resumed.get()!=graph.home||!graph.home.hasWindowFocus())return;
            android.view.View leaf=(android.view.View)graph.leaf.getClass().getMethod("getView").invoke(graph.leaf);
            if(leaf==null||!leaf.isShown())return;
            android.view.View search=leaf.findViewById(settingsId(graph.home,"searchView","id"));
            android.view.View tabs=leaf.findViewById(settingsId(graph.home,"tabLayout","id"));
            android.view.View pager=leaf.findViewById(settingsId(graph.home,"search_view_pager","id"));
            require(search!=null&&"androidx.appcompat.widget.SearchView".equals(search.getClass().getName())&&tabs!=null&&"com.google.android.material.tabs.TabLayout".equals(tabs.getClass().getName())&&pager!=null&&"androidx.viewpager2.widget.ViewPager2".equals(pager.getClass().getName()),"exact original SearchView/tab/pager classes");
            android.view.View editor=search.findViewById(settingsId(graph.home,"search_src_text","id"));
            android.view.View clear=search.findViewById(settingsId(graph.home,"search_close_btn","id"));
            require(editor instanceof android.widget.EditText&&"androidx.appcompat.widget.SearchView$SearchAutoComplete".equals(editor.getClass().getName())&&clear!=null,"actual original editor and clear control");
            QueryFrame f=new QueryFrame();f.graph=graph;
            f.ui=search.getClass().getMethod("getQuery").invoke(search).toString();
            f.edit=((android.widget.EditText)editor).getText().toString();
            require(QUERY_TEXT.startsWith(f.ui)&&QUERY_TEXT.startsWith(f.edit),"bounded synthetic UI text");
            f.model=queryValue(graph.vm,"v");
            f.full=settingsHash(searchState(graph.vm,leaf,graph.home));
            f.x=queryResult(graph.vm,"x");f.y=queryResult(graph.vm,"y");
            android.view.WindowInsets insets=graph.home.getWindow().getDecorView().getRootWindowInsets();
            f.ime=insets==null?"unknown":String.valueOf(insets.isVisible(android.view.WindowInsets.Type.ime()));
            f.focused=editor.hasFocus();f.editor=queryEditorBounds(editor,f);f.clear=settingsBounds(clear);
            f.iconified=(Boolean)search.getClass().getMethod("isIconified").invoke(search);
            f.tabShown=tabs.isShown();f.pagerShown=pager.isShown();
            f.selected=(Integer)tabs.getClass().getMethod("getSelectedTabPosition").invoke(tabs);
            f.page=(Integer)pager.getClass().getMethod("getCurrentItem").invoke(pager);
            f.modelTab=graph.vm.getClass().getField("r").getInt(graph.vm);
            require((Integer)tabs.getClass().getMethod("getTabCount").invoke(tabs)==3,"exact original three tabs");
            StringBuilder labels=new StringBuilder();
            for(int i=0;i<3;i++){
                Object tab=tabs.getClass().getMethod("g",int.class).invoke(tabs,i);
                require(tab!=null&&tab.getClass().getField("d").getInt(tab)==i&&tab.getClass().getField("f").get(tab)==tabs,"actual original tab index and owner");
                Object name=tab.getClass().getField("b").get(tab);
                require(name instanceof CharSequence&&!name.toString().trim().isEmpty(),"actual original tab label");
                labels.append(i).append(':').append(filterScalar(name.toString())).append(';');
                android.view.View v=(android.view.View)tab.getClass().getField("g").get(tab);
                require(v!=null,"actual original tab View");
                if(v.isSelected())f.tabMask|=1<<i;
                f.tabs[i]=settingsBounds(v);
            }
            f.labels=settingsHash(labels.toString());
            result[0]=f;
        });
        return result[0];
    }
    private String queryToken(String s){return s.isEmpty()?"-":s;}
    private void queryLog(String marker,String mode,String phase,QueryFrame f){
        SearchFrame g=f.graph;
        Log.i(TAG,marker+" mode="+mode+" phase="+phase+" home="+nestedId(g.home)+" root="+nestedId(g.root)+" controller="+nestedId(g.ctrl)+" leaf="+nestedId(g.leaf)+" vm="+nestedId(g.vm)+
            " dest="+g.dest+" depth="+g.depth+" year="+g.year+" ui="+queryToken(f.ui)+" editor="+queryToken(f.edit)+" model="+queryToken(f.model)+" state="+f.full+
            " labels="+f.labels+" ime="+f.ime+" focus="+f.focused+" tabs="+f.tabShown+" pager="+f.pagerShown+" iconified="+f.iconified+
            " selected="+f.selected+" page="+f.page+" modelTab="+f.modelTab+" selectedMask="+f.tabMask+" x="+f.x+" y="+f.y+" editorFlags="+f.editorFlags+" editorMin="+f.editorMin+" editorRaw="+queryRect(f.editorRaw)+" editorStrict="+queryRect(f.editorStrict)+" editorHit="+queryRect(f.editor)+" clearHit="+queryRect(f.clear));
    }
    private boolean queryReady(QueryFrame f,String text,int tab,boolean ime,boolean focusRequired,String expected){
        if(f==null)return false;
        boolean visible=queryTabsExpected(f);
        return f.ui.equals(text)&&f.edit.equals(text)&&f.model.equals(text)&&f.full.equals(expected)&&f.selected==tab&&f.page==tab&&f.modelTab==tab&&f.tabMask==(1<<tab)&&
            String.valueOf(ime).equals(f.ime)&&(!focusRequired||f.focused)&&!f.iconified&&f.editor!=null&&f.tabShown==visible&&f.pagerShown==visible&&
            (text.isEmpty()||f.clear!=null);
    }
    private void queryGuard(QueryFrame f)throws Exception{
        require(f!=null&&f.graph.home.hasWindowFocus(),"actual focused original Home before input or capture");
        avatarRequireUnobstructedFirstTap();requireFocused(HOME_DOCK_ACTIVITY);
    }
    private QueryFrame queryAwait(HomeDockObserver observer,String mode,String phase,QueryFrame entry,String text,int tab,boolean ime,boolean focusRequired)throws Exception{
        long deadline=SystemClock.elapsedRealtime()+20000;int streak=0;
        QueryFrame previous=null,first=entry;
        do{
            QueryFrame f=queryInspect(observer);
            if(f!=null){
                if(first==null)first=f;
                require(f.sameGraph(first),"same original search graph/model throughout query observation");
                queryLog("CP_HOME_QUERY_SAMPLE",mode,phase,f);
                String expected=settingsHash(queryExpected(f.graph.year,text,tab));
                boolean ready=queryReady(f,text,tab,ime,focusRequired,expected);
                // Require a cleared original result state if the clear phase reached an allocated wrapper.
                if(phase.startsWith("clear"))ready=ready&&(f.x.equals("NONE:absent")||f.x.equals("EMPTY:absent"))&&(f.y.equals("NONE:absent")||f.y.equals("EMPTY:absent"));
                streak=ready?(f.same(previous)?streak+1:1):0;
                if(streak>=3){
                    queryGuard(f);
                    queryLog("CP_HOME_QUERY_FRAME",mode,phase,f);
                    shell("screencap -p /data/local/tmp/cp-home-query-"+mode+"-"+phase+".png");
                    queryGuard(f);
                    QueryFrame captured=queryInspect(observer);
                    require(captured!=null&&f.same(captured),"unchanged actual query/tab/IME state after focused capture");
                    queryLog("CP_HOME_QUERY_CAPTURE",mode,phase,captured);
                    return captured;
                }
            }else streak=0;
            previous=f;SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("original query phase not settled: "+mode+"/"+phase);
    }
    private void queryTap(HomeDockObserver o,String mode,String action,QueryFrame f,Rect bounds)throws Exception{
        queryGuard(f);require(bounds!=null&&!bounds.isEmpty(),"actual fully visible physical control "+action);
        QueryFrame now=queryInspect(o);
        require(now!=null&&f.same(now),"unchanged original query witness immediately before "+action);
        Log.i(TAG,"CP_HOME_QUERY_INPUT mode="+mode+" action="+action+" kind=tap once=true bounds="+bounds);
        shell("input tap "+bounds.centerX()+" "+bounds.centerY());
    }
    private void queryBack(HomeDockObserver o,String mode,String action,QueryFrame f)throws Exception{
        queryGuard(f);QueryFrame now=queryInspect(o);
        require(now!=null&&f.same(now)&&"true".equals(now.ime),"actual visible IME immediately before physical Back");
        Log.i(TAG,"CP_HOME_QUERY_INPUT mode="+mode+" action="+action+" kind=back once=true");
        shell("input keyevent 4");
    }
    private void queryExercise(HomeDockObserver o,String mode)throws Exception{
        QueryFrame before=queryAwait(o,mode,"before",null,"",0,false,false);
        queryTap(o,mode,"focus",before,before.editor);
        QueryFrame focus=queryAwait(o,mode,"focus",before,"",0,true,true);
        queryGuard(focus);QueryFrame now=queryInspect(o);
        require(now!=null&&focus.same(now)&&now.focused&&"true".equals(now.ime)&&now.ui.isEmpty()&&now.model.isEmpty(),"actual focused empty editor before bounded physical text input");
        Log.i(TAG,"CP_HOME_QUERY_INPUT mode="+mode+" action=type kind=text once=true");
        shell("input text "+QUERY_TEXT);
        QueryFrame typed=queryAwait(o,mode,"typed",before,QUERY_TEXT,0,true,true);
        queryBack(o,mode,"back-typed",typed);
        QueryFrame hidden=queryAwait(o,mode,"typed-back",before,QUERY_TEXT,0,false,false);
        // Tab visibility is observed and checked, but switching tabs is a separate gate.
        // Do not force a hidden tab, or make editor/IME success depend on its availability.
        Log.i(TAG,"CP_HOME_QUERY_TAB_SWITCH_NOT_TESTED mode="+mode+" shown="+hidden.tabShown+" x="+hidden.x+" y="+hidden.y);
        queryTap(o,mode,"clear",hidden,hidden.clear);
        QueryFrame clear=queryAwait(o,mode,"clear",before,"",0,true,true);
        queryBack(o,mode,"back-clear",clear);
        QueryFrame end=queryAwait(o,mode,"clear-back",before,"",0,false,false);
        require(end.full.equals(before.full)&&end.labels.equals(before.labels),"exact original measured query/filter/tab state restored");
        Log.i(TAG,"CP_HOME_QUERY_RETURN mode="+mode+" sameGraph=true exactMeasuredStateRestored=true");
    }
