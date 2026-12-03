.class public final Lcom/shabakaty/cinemana/home/HomePosterAdapter;
.super Lcom/shabakaty/downloader/jj;

.method public constructor <init>(Ljava/util/List;Lcom/shabakaty/downloader/pk;)V
    .locals 0
    invoke-direct {p0, p1, p2}, Lcom/shabakaty/downloader/jj;-><init>(Ljava/util/List;Lcom/shabakaty/downloader/pk;)V
    return-void
.end method

.method public onCreateViewHolder(Landroid/view/ViewGroup;I)Landroidx/recyclerview/widget/RecyclerView$b0;
    .locals 3

    invoke-virtual {p1}, Landroid/view/View;->getContext()Landroid/content/Context;
    move-result-object v0
    invoke-static {v0}, Landroid/view/LayoutInflater;->from(Landroid/content/Context;)Landroid/view/LayoutInflater;
    move-result-object v0

    const v1, 0x7f0d016f
    const/4 v2, 0x0
    invoke-virtual {v0, v1, p1, v2}, Landroid/view/LayoutInflater;->inflate(ILandroid/view/ViewGroup;Z)Landroid/view/View;
    move-result-object v0

    # The Home layout preserves the tag and type contract of this binding.
    const/4 v1, 0x0
    const v2, 0x7f0d008f
    invoke-static {v1, v0, v2}, Lcom/shabakaty/downloader/hl0;->a(Lcom/shabakaty/downloader/gl0;Landroid/view/View;I)Landroidx/databinding/ViewDataBinding;
    move-result-object v0
    new-instance v1, Lcom/shabakaty/downloader/ej$b;
    invoke-direct {v1, v0}, Lcom/shabakaty/downloader/ej$b;-><init>(Landroidx/databinding/ViewDataBinding;)V
    return-object v1
.end method
