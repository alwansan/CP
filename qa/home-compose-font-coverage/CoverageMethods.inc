    // Four source-pinned original General Chip roles only; ordinary text/dock unchanged.
    private boolean fontCoverageRole(String phase,String key){
        return (phase.equals("legacy-general")||phase.equals("compose-general"))&&
            (key.equals("language_chip_arabic")||key.equals("language_chip_english")||
             key.equals("theme_chip_dark")||key.equals("theme_chip_light"));
    }
    private String fontCoverageState(android.view.View v){
        Rect clip=v.getClipBounds();
        return v.getAlpha()+","+v.getVisibility()+","+v.getClipToOutline()+","+
            (v.getAnimation()!=null)+","+(clip==null?"none":fontGeomRect(clip));
    }
    private boolean fontCoverageSafe(android.view.View v){
        return v.isShown()&&v.isAttachedToWindow()&&v.getVisibility()==android.view.View.VISIBLE&&
            v.getAlpha()==1f&&v.getMatrix().isIdentity()&&!v.getClipToOutline()&&
            v.getAnimation()==null&&v.getClipBounds()==null;
    }
    private Rect fontCoverageBounds(android.widget.TextView v,String phase,String key){
        require(fontCoverageRole(phase,key)&&v.getClass().getName().equals("com.google.android.material.chip.Chip"),"bounded exact original Chip role");
        android.view.View root=v.getRootView();
        int[] rs=new int[2],rw=new int[2],s=new int[2],w=new int[2];
        root.getLocationOnScreen(rs);root.getLocationInWindow(rw);
        v.getLocationOnScreen(s);v.getLocationInWindow(w);
        Rect l=new Rect(),g=new Rect();android.graphics.Point off=new android.graphics.Point();
        boolean lv=v.getLocalVisibleRect(l),gv=v.getGlobalVisibleRect(g,off);
        int vw=v.getWidth(),vh=v.getHeight(),sx=v.getScrollX(),sy=v.getScrollY();
        Log.i(TAG,"CP_HOME_FONT_COVERAGE_VIEW phase="+phase+" key="+key+" geom="+fontGeomView(v)+
            " rootScreen="+fontGeomPoint(rs)+" rootWindow="+fontGeomPoint(rw)+" state="+fontCoverageState(v));
        require(fontCoverageSafe(v)&&lv&&gv&&vw>0&&vh>0&&
            l.left==(long)sx&&l.top==(long)sy&&l.right==(long)sx+vw&&l.bottom==(long)sy+vh&&
            (long)l.left+off.x==g.left&&(long)l.top+off.y==g.top&&
            (long)l.right+off.x==g.right&&(long)l.bottom+off.y==g.bottom&&
            g.left==(long)s[0]-rs[0]&&g.top==(long)s[1]-rs[1]&&
            g.right==(long)g.left+vw&&g.bottom==(long)g.top+vh&&
            g.left==(long)w[0]-rw[0]&&g.top==(long)w[1]-rw[1],"complete scroll-relative local/global/screen/window Chip bounds "+phase+"/"+key);
        android.view.ViewParent parent=v.getParent();int depth=0;boolean reached=false;
        while(parent instanceof android.view.View){
            require(++depth<=32,"bounded full ancestor chain");
            android.view.View p=(android.view.View)parent;
            int[] ps=new int[2],pw=new int[2];p.getLocationOnScreen(ps);p.getLocationInWindow(pw);
            Rect pg=new Rect();boolean pvis=p.getGlobalVisibleRect(pg);
            int pl=p.getPaddingLeft(),pt=p.getPaddingTop(),pr=p.getPaddingRight(),pb=p.getPaddingBottom();
            boolean isRoot=p==root;
            Log.i(TAG,"CP_HOME_FONT_COVERAGE_PARENT phase="+phase+" key="+key+" depth="+depth+
                " geom="+fontGeomView(p)+" state="+fontCoverageState(p)+" pad="+pl+","+pt+","+pr+","+pb+" root="+isRoot);
            require(fontCoverageSafe(p)&&pvis&&pg.contains(g)&&
                (long)ps[0]-rs[0]==(long)pw[0]-rw[0]&&(long)ps[1]-rs[1]==(long)pw[1]-rw[1],"visible identity ancestor contains complete Chip "+key+"/"+depth);
            if(p instanceof android.view.ViewGroup&&((android.view.ViewGroup)p).getClipToPadding()){
                require(pl>=0&&pt>=0&&pr>=0&&pb>=0&&
                    g.left>=(long)ps[0]-rs[0]+pl&&g.top>=(long)ps[1]-rs[1]+pt&&
                    g.right<=(long)ps[0]-rs[0]+p.getWidth()-pr&&g.bottom<=(long)ps[1]-rs[1]+p.getHeight()-pb,
                    "ancestor padded clip contains Chip "+key+"/"+depth);
            }
            if(isRoot){reached=true;break;}
            parent=p.getParent();
        }
        require(reached,"complete ancestor chain to actual root");
        return new Rect(s[0],s[1],s[0]+vw,s[1]+vh);
    }
    private boolean fontCoverageText(android.widget.TextView v,android.text.Layout layout,String phase,String key)throws Exception{
        require(fontCoverageRole(phase,key)&&v.getClass().getName().equals("com.google.android.material.chip.Chip"),"exact source-pinned virtual text role");
        Class<?> base=v.getClass().getSuperclass();
        boolean chain=base!=null&&base.getName().equals("com.shabakaty.downloader.w9")&&base.getSuperclass()==android.widget.CheckBox.class;
        Object drawable=v.getClass().getMethod("getChipDrawable").invoke(v);
        boolean textDrawable=drawable==null||!drawable.getClass().getName().equals("com.google.android.material.chip.a")||
            drawable.getClass().getField("V0").getBoolean(drawable);
        int pl=v.getCompoundPaddingLeft(),pt=v.getCompoundPaddingTop(),pr=v.getCompoundPaddingRight(),pb=v.getCompoundPaddingBottom();
        int w=v.getWidth(),h=v.getHeight(),cw=w-pl-pr,ch=h-pt-pb,sx=v.getScrollX(),sy=v.getScrollY();
        int et=v.getExtendedPaddingTop(),eb=v.getExtendedPaddingBottom(),tt=v.getTotalPaddingTop(),tb=v.getTotalPaddingBottom();
        int lw=layout.getWidth(),lh=layout.getHeight(),lines=layout.getLineCount(),length=layout.getText().length();
        boolean same=android.text.TextUtils.equals(v.getText(),layout.getText());
        boolean spans=false;
        if(layout.getText() instanceof android.text.Spanned){
            android.text.Spanned sp=(android.text.Spanned)layout.getText();
            spans=sp.getSpans(0,length,android.text.style.ParagraphStyle.class).length!=0||
                sp.getSpans(0,length,android.text.style.ReplacementSpan.class).length!=0;
        }
        boolean marquee=v.getEllipsize()==android.text.TextUtils.TruncateAt.MARQUEE;
        boolean horizontal=v.isHorizontallyScrollable(),fade=v.isHorizontalFadingEdgeEnabled();
        boolean selectable=v.isTextSelectable(),movement=v.getMovementMethod()!=null;
        boolean button=((android.widget.CompoundButton)v).getButtonDrawable()!=null;
        int gravity=v.getGravity();
        float shadow=v.getShadowRadius();
        Log.i(TAG,"CP_HOME_FONT_COVERAGE_TEXT phase="+phase+" key="+key+" size="+w+","+h+
            " pad="+pl+","+pt+","+pr+","+pb+" scroll="+sx+","+sy+" ext="+et+","+eb+" total="+tt+","+tb+
            " layout="+lw+","+lh+","+lines+","+length+" textLength="+v.getText().length()+" baseline="+v.getBaseline()+
            " chain="+chain+" drawableText="+textDrawable+" horizontal="+horizontal+" maxLines="+v.getMaxLines()+
            " gravity="+gravity+" same="+same+" spans="+spans+" marquee="+marquee+" fade="+fade+
            " shadow="+shadow+" selectable="+selectable+" movement="+movement+" button="+button);
        require(chain&&!textDrawable&&horizontal&&v.getMaxLines()==1&&
            gravity==(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL)&&
            same&&!spans&&!marquee&&!fade&&shadow==0f&&!selectable&&!movement&&!button&&
            v.getLayout()==layout&&length>0&&lines==1&&lw==1048576&&lw>cw+1&&
            pl>=0&&pt>=0&&pr>=0&&pb>=0&&cw>0&&ch>0&&lh>0&&lh<=ch&&
            sx>=0&&sx<=lw-cw&&sy==0&&et==pt&&eb==pb&&
            tt==pt+((ch-lh)>>1)&&tb==pb+((ch-lh)>>1),"proved bounded virtual TextView drawing path "+key);
        int start=layout.getLineStart(0),end=layout.getLineEnd(0),visibleEnd=layout.getLineVisibleEnd(0),
            ell=layout.getEllipsisCount(0),top=layout.getLineTop(0),bottom=layout.getLineBottom(0),
            baseline=layout.getLineBaseline(0),direction=layout.getParagraphDirection(0),
            parLeft=layout.getParagraphLeft(0),parRight=layout.getParagraphRight(0);
        float left=layout.getLineLeft(0),right=layout.getLineRight(0),advance=layout.getLineWidth(0),max=layout.getLineMax(0);
        boolean normal=layout.getAlignment()==android.text.Layout.Alignment.ALIGN_NORMAL&&
            layout.getParagraphAlignment(0)==android.text.Layout.Alignment.ALIGN_NORMAL;
        Log.i(TAG,"CP_HOME_FONT_COVERAGE_LINE phase="+phase+" key="+key+" range="+start+","+end+","+visibleEnd+
            " ell="+ell+" line="+left+","+right+","+top+","+bottom+" baseline="+baseline+
            " advance="+advance+" max="+max+" dir="+direction+" paragraph="+parLeft+","+parRight+" normal="+normal);
        require(start==0&&end==length&&visibleEnd==length&&ell==0&&
            top==0&&bottom==lh&&baseline>top&&baseline<=bottom&&v.getBaseline()==tt+baseline&&
            normal&&parLeft==0&&parRight==lw&&(direction==1||direction==-1)&&
            Float.isFinite(left)&&Float.isFinite(right)&&Float.isFinite(advance)&&Float.isFinite(max)&&
            left>=0f&&right>left&&right<=lw&&advance>0f&&max>0f&&
            (direction==-1?right==lw:left==0f),"complete actual aligned line and unellipsized text "+key);
        // Source-verified TextView clip and draw origin; include full advance.
        // Exact containment, no position tolerance or fabricated effective width.
        double extent=Math.max((double)advance,(double)max);
        double fullLeft=direction==-1?Math.min((double)left,(double)right-extent):left;
        double fullRight=direction==1?Math.max((double)right,(double)left+extent):right;
        double physicalLeft=pl+fullLeft-sx,physicalRight=pl+fullRight-sx;
        int physicalTop=tt+top,physicalBottom=tt+bottom;
        require(physicalLeft>=pl&&physicalRight<=w-pr&&physicalRight>physicalLeft&&
            physicalTop>=pt&&physicalBottom<=h-pb&&physicalBottom>physicalTop,
            "full measured line advance inside actual padded clipped viewport "+phase+"/"+key);
        return true;
    }
