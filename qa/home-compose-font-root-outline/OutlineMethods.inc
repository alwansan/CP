    // Only the actual DecorView root may use a proved rectangular outline.
    // No setter, invalidateOutline(), hidden RenderNode access or app-state change.
    private boolean fontCoverageParentSafe(android.view.View p,android.view.View root,Rect child,int[] rs,int[] rw,String phase,String key,int depth){
        if(!p.getClipToOutline())return fontCoverageSafe(p);
        boolean rootOnly=p==root&&p.getClass().getName().equals("com.android.internal.policy.DecorView");
        if(!rootOnly)return false;
        boolean stable=p.isShown()&&p.isAttachedToWindow()&&p.getVisibility()==android.view.View.VISIBLE&&
            p.getAlpha()==1f&&p.getMatrix().isIdentity()&&p.getAnimation()==null&&p.getClipBounds()==null&&
            p.getScrollX()==0&&p.getScrollY()==0&&p.isLaidOut()&&!p.isLayoutRequested();
        int[] screen=new int[2],window=new int[2];p.getLocationOnScreen(screen);p.getLocationInWindow(window);
        boolean origin=java.util.Arrays.equals(screen,rs)&&java.util.Arrays.equals(window,rw);
        android.view.ViewOutlineProvider provider=p.getOutlineProvider();
        String type=provider==android.view.ViewOutlineProvider.BACKGROUND?"background":
            provider==android.view.ViewOutlineProvider.BOUNDS?"bounds":
            provider==android.view.ViewOutlineProvider.PADDED_BOUNDS?"padded":"unsupported";
        android.graphics.drawable.Drawable background=p.getBackground();
        String bg=background==null?"none":background.getClass().getName();
        boolean known=!type.equals("unsupported")&&(!type.equals("background")||
            bg.equals("none")||bg.equals("android.graphics.drawable.ColorDrawable")||
            bg.equals("android.graphics.drawable.GradientDrawable"));
        android.graphics.Outline a=new android.graphics.Outline(),b=new android.graphics.Outline();
        Rect ar=new Rect(),br=new Rect();
        boolean rectA=false,rectB=false;
        if(stable&&origin&&known){
            a.setAlpha(1f);b.setAlpha(1f);
            provider.getOutline(p,a);provider.getOutline(p,b);
            rectA=a.getRect(ar);rectB=b.getRect(br);
        }
        float radius=a.getRadius(),radiusB=b.getRadius();
        boolean same=p.getOutlineProvider()==provider&&p.getBackground()==background&&rectA&&rectB&&
            ar.equals(br)&&Float.compare(radius,radiusB)==0&&Float.compare(a.getAlpha(),b.getAlpha())==0&&
            a.canClip()==b.canClip()&&a.isEmpty()==b.isEmpty();
        Log.i(TAG,"CP_HOME_FONT_ROOT_OUTLINE phase="+phase+" key="+key+" depth="+depth+
            " provider="+type+" background="+bg+" stable="+stable+" origin="+origin+" known="+known+
            " rectA="+rectA+" rectB="+rectB+" outline="+fontGeomRect(ar)+" repeat="+fontGeomRect(br)+
            " radius="+radius+" radiusB="+radiusB+" alpha="+a.getAlpha()+" alphaB="+b.getAlpha()+
            " canClip="+a.canClip()+" empty="+a.isEmpty()+" same="+same+
            " size="+p.getWidth()+","+p.getHeight()+" child="+fontGeomRect(child));
        if(!(stable&&origin&&known&&same&&a.canClip()&&!a.isEmpty()&&
            Float.isFinite(radius)&&radius>=0&&Float.isFinite(a.getAlpha())&&
            a.getAlpha()>=0&&a.getAlpha()<=1&&ar.left<ar.right&&ar.top<ar.bottom&&
            ar.contains(child)&&!child.isEmpty()))return false;
        double width=(double)ar.right-ar.left,height=(double)ar.bottom-ar.top;
        if(radius>Math.min(width,height)/2.0)return false;
        // Conservative union of the two rectangular interior strips. A corner
        // touching/overlapping child is rejected unless its entire rect lies in
        // one strip. ceil(radius) prevents subpixel rounding from enlarging it.
        long inset=(long)Math.ceil(radius);
        return ((long)child.left>=ar.left+inset&&(long)child.right<=ar.right-inset)||
               ((long)child.top>=ar.top+inset&&(long)child.bottom<=ar.bottom-inset);
    }
