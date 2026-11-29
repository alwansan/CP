
    // Diagnostic only: preserve the first strict failure, record raw coordinate
    // systems before it and (only on failure) observe the same activity without input.
    private static final String[] FONT_GEOM_KEYS={"language_chip_arabic","language_chip_english","theme_chip_dark","theme_chip_light","settings_seek_period"};
    private Activity fontGeomActivity;
    private String fontGeomPhase="",fontGeomAttempt="none";
    private String fontGeomRect(Rect r){return r.left+","+r.top+","+r.right+","+r.bottom;}
    private String fontGeomPoint(int[] xy){return xy[0]+","+xy[1];}
    private String fontGeomView(android.view.View v){
        if(v==null)return "none";
        Rect l=new Rect(),g=new Rect();
        android.graphics.Point off=new android.graphics.Point();
        boolean lv=v.getLocalVisibleRect(l),gv=v.getGlobalVisibleRect(g,off);
        int[] screen=new int[2],window=new int[2];
        v.getLocationOnScreen(screen);v.getLocationInWindow(window);
        return v.getClass().getName()+"|"+v.getId()+"|"+v.getWidth()+","+v.getHeight()+"|"+
            v.getScrollX()+","+v.getScrollY()+"|"+lv+"|"+fontGeomRect(l)+"|"+gv+"|"+fontGeomRect(g)+"|"+
            off.x+","+off.y+"|"+fontGeomPoint(screen)+"|"+fontGeomPoint(window)+"|"+v.isShown()+"|"+v.isAttachedToWindow()+"|"+
            v.getMatrix().isIdentity()+"|"+(v instanceof android.view.ViewGroup?((android.view.ViewGroup)v).getClipChildren()+","+((android.view.ViewGroup)v).getClipToPadding():"na");
    }
    private void fontGeomSample(Activity a,String phase,String kind,int seq)throws Exception{
        require(a!=null&&a==fontGeomActivity&&a==fontSettingsObserver.resumed.get()&&a.hasWindowFocus()&&!a.isFinishing()&&!a.isDestroyed(),"same focused original general activity");
        require(fontMilli(a)==1300&&fontMilli(a.getWindow().getDecorView().getContext())==1300,"actual font configuration unchanged");
        fontOffline(a);
        long ns=System.nanoTime();
        for(String key:FONT_GEOM_KEYS){
            android.view.View v=a.findViewById(settingsId(a,key,"id"));
            require(v instanceof android.widget.TextView,"actual original general TextView "+key);
            android.widget.TextView tv=(android.widget.TextView)v;
            android.text.Layout layout=tv.getLayout();
            int lines=layout==null?0:layout.getLineCount(),ell=0;
            if(layout!=null)for(int i=0;i<lines;i++)ell+=layout.getEllipsisCount(i);
            int[] rootxy=new int[2];v.getRootView().getLocationOnScreen(rootxy);
            Log.i(TAG,"CP_HOME_FONT_GEOM_SAMPLE phase="+phase+" kind="+kind+" seq="+seq+" ns="+ns+" activity="+nestedId(a)+" key="+key+
                " view="+fontGeomView(v)+" rootScreen="+fontGeomPoint(rootxy)+" fontMilli="+fontMilli(v.getContext())+
                " pad="+tv.getCompoundPaddingLeft()+","+tv.getCompoundPaddingTop()+","+tv.getCompoundPaddingRight()+","+tv.getCompoundPaddingBottom()+
                " layout="+(layout==null?"none":layout.getWidth()+","+layout.getHeight()+","+lines+","+ell+","+layout.getText().length()+","+(lines==0?0:layout.getLineEnd(lines-1)))+
                " textLength="+tv.getText().length()+" offline=true");
            android.view.ViewParent parent=v.getParent();
            int depth=0;
            while(parent instanceof android.view.View&&depth<6){
                android.view.View p=(android.view.View)parent;
                Log.i(TAG,"CP_HOME_FONT_GEOM_PARENT phase="+phase+" kind="+kind+" seq="+seq+" ns="+ns+" key="+key+" depth="+(++depth)+" view="+fontGeomView(p));
                parent=p.getParent();
            }
        }
    }
    private void fontGeomBefore(Activity a,String label)throws Exception{
        fontGeomActivity=a;fontGeomPhase=label;fontGeomAttempt="none";
        fontGeomSample(a,label,"before",1);
    }
    private void fontGeomFailure(String label)throws Exception{
        require(label.equals(fontGeomPhase),"same actual failing general phase");
        Log.i(TAG,"CP_HOME_FONT_GEOM_FAULT phase="+label+" key="+fontGeomAttempt+" activity="+nestedId(fontGeomActivity)+" originalFailurePreserved=true");
        // Capture immediately, then record a fixed post-failure interval. Never
        // resume the failed gate, click, scroll, relayout, or choose a later pass.
        shell("screencap -p /data/local/tmp/cp-home-font-geometry-first-failure.png");
        for(int seq=1;seq<=7;seq++){
            if(seq>1)SystemClock.sleep(100);
            final int sample=seq;
            onMainChecked(()->fontGeomSample(fontGeomActivity,label,"after-fault",sample));
        }
        Log.i(TAG,"CP_HOME_FONT_GEOM_FAULT_OBSERVED phase="+label+" samples=7 noInput=true");
    }
