.class public final Lcom/shabakaty/cinemana/home/HomePosterRail;
.super Lcom/shabakaty/cinemana/ui/home_fragment/HorizontalScrollVideosView;

.method public constructor <init>(Landroid/content/Context;Landroid/util/AttributeSet;)V
    .locals 1

    invoke-direct {p0, p1, p2}, Lcom/shabakaty/cinemana/ui/home_fragment/HorizontalScrollVideosView;-><init>(Landroid/content/Context;Landroid/util/AttributeSet;)V

    const v0, 0x7f0a0525
    invoke-virtual {p0, v0}, Landroid/view/View;->findViewById(I)Landroid/view/View;
    move-result-object v0
    check-cast v0, Landroidx/recyclerview/widget/RecyclerView;

    if-eqz v0, :done
    const/4 p1, 0x0
    invoke-virtual {v0, p1}, Landroidx/recyclerview/widget/RecyclerView;->setItemAnimator(Landroidx/recyclerview/widget/RecyclerView$j;)V

    :done
    return-void
.end method
