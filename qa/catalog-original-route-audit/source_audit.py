#!/usr/bin/env python3
"""Source-only contract. Do not print smali, network annotations, user data or invoke any app method."""
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

P = Path(__file__).resolve().parent
LOCK = json.loads((P/'source-lock.json').read_text())
BASE = 'Cinemana_PATCH252_Project/app/'
D = 'smali/com/shabakaty/downloader/'
CA = 'smali_classes6/com/shabakaty/cinemana/ca1/'
ROOT = Path(sys.argv[1])
assert subprocess.check_output(['git','-C',str(ROOT),'rev-parse','HEAD'], text=True).strip()==LOCK['source']
contents = {}
for path, digest in LOCK['blobs'].items():
    raw = (ROOT/BASE/path).read_bytes()
    actual = hashlib.sha1(('blob '+str(len(raw))+'\0').encode()+raw).hexdigest()
    assert actual==digest, 'source identity drift: '+path
    contents[path] = raw.decode('utf-8')

def method(text, descriptor):
    rows = re.findall(r'(?m)^\.method[^\n]*\n[\s\S]*?^\.end method$', text)
    matches = [m for m in rows if m.splitlines()[0].endswith(' '+descriptor)]
    assert len(matches)==1, 'missing/ambiguous method: '+descriptor
    return matches[0]

def ordered(text, *anchors):
    pos = 0
    for a in anchors:
        i = text.find(a, pos)
        assert i >= 0, 'missing/ordered anchor'
        pos = i+len(a)

def get(name): return contents[D+name+'.smali']
checks = []
def witness(name, body, *anchors):
    ordered(body, *anchors)
    checks.append(name)

witness('detail_navigation_argument', method(get('uo1'),'e(Landroidx/navigation/NavController;Lcom/facebook/drawee/view/SimpleDraweeView;Lcom/shabakaty/cinemana/domain/models/local/VideoModel;Landroid/os/Bundle;)V'),
        '"VideoModelArg"', '->putParcelable(', 'VideoModel;->nb:', '0x13ed', 'NavController;->i(')
witness('detail_class_layout', get('d15'), '.class public final Lcom/shabakaty/downloader/d15;', '0x7f0d0088', 'const-class v0, Lcom/shabakaty/downloader/u15;')
witness('detail_argument_enters_existing_model', method(get('d15'),'k2()V'),
        '->requireArguments()', '"VideoModelArg"', '->getParcelable(', 'check-cast v0, Lcom/shabakaty/cinemana/domain/models/local/VideoModel;', 'check-cast v1, Lcom/shabakaty/downloader/u15;', 'u15;->t:', 'tj;->b:')
witness('detail_view_start_existing_path', method(get('d15'),'onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V'),
        'Enhancements;->install(', 'u15;->t:', 'd15;->k2()V', 'u15;->r(')
witness('owner_select_current_id', method(get('u15'),'q(Z)V'), 'u15;->t:', 'VideoModel;->nb:', 'u15;->B:', 'u15;->w()V', 'u15;->p()V')
witness('owner_detail_read', method(get('u15'),'p()V'), 'u15;->B:', 'q15;->b(', 'u15;->B:', 'q15;->a(', 'new-instance v2, Lcom/shabakaty/downloader/r15;', 'new-instance v2, Lcom/shabakaty/downloader/s15;', 'new-instance v3, Lcom/shabakaty/downloader/t15;', 'xk;->b(')
witness('detail_repo_single', method(get('q15'),'b(Ljava/lang/String;)Lcom/shabakaty/downloader/f74;'), 'k9;->A(', 'f74;->i(', 'uv3;->f(')
witness('detail_repo_related_list', method(get('q15'),'a(Ljava/lang/String;)Lcom/shabakaty/downloader/f74;'), 'k9;->z(', 'f74;->i(', 'uv3;->f(')
witness('owner_existing_episode_fetch_and_delivery', method(get('u15'),'s(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;)V'),
        'u15;->v:', '->isEmpty()', 'VideoModel;->nb:', 'k9;->b(', 'Lcom/shabakaty/downloader/gu1;', 'u15;->v:', 'xk;->c(')
witness('owner_guard_preserved', method(get('u15'),'w()V'), 'VideoModel;->kind:', 'UserManagement;->isLoggedIn()Z', 'if-eqz', 'VideoModel;->rootSeries:', 'k9;->l(', 'Lcom/shabakaty/downloader/u15$a;', 'xk;->d(')
witness('episode_existing_mapper', method(get('gu1'),'apply(Ljava/lang/Object;)Ljava/lang/Object;'),
        'check-cast p1, Lcom/shabakaty/cinemana/domain/models/remote/VideoModelApi;', 'q15;->d:', 'VideoModelMapper;->mapDtoToDomain(', 'VideoModel;->nb:', 'VideoModel;->p(')
witness('detail_existing_mapper', method(get('qm2'),'d(Lcom/shabakaty/cinemana/domain/models/remote/VideoModelApi;)Lcom/shabakaty/cinemana/domain/models/local/VideoModel;'), 'VideoModelMapper;->mapDtoToDomain(')
witness('episode_observable_callback', method(get('xk'),'c(Lcom/shabakaty/downloader/f74;Lcom/shabakaty/downloader/xv2;)Lcom/shabakaty/downloader/mu0;'), 'new-instance v0, Lcom/shabakaty/downloader/sk;', 'sk;-><init>')
witness('episode_callback_delivery', method(get('sk'),'accept(Ljava/lang/Object;)V'), 'Ljava/lang/Throwable;', 'new-instance p1, Lcom/shabakaty/downloader/tj;', 'xv2;->postValue(')
witness('existing_parent_model', method(get('hj'),'a2()Lcom/shabakaty/downloader/xk;'), 'hj;->w:', '"safeParentFragmentViewModel"')
witness('season_page_count_from_distinct_labels', method(get('l15'),'i()V'), 'VideoModel;->season:', 'm50;->U(', 'new-instance v5, Lcom/shabakaty/downloader/sz3;', 'Ljava/util/List;->size()', 'sz3;-><init>', 'ViewPager2;->setAdapter(')
witness('distinct_helper', method(contents['smali_classes2/com/shabakaty/downloader/m50.smali'],'U(Ljava/lang/Iterable;)Ljava/util/List;'), 'm50;->A0(Ljava/lang/Iterable;)Ljava/util/Set;', 'm50;->x0(Ljava/lang/Iterable;)Ljava/util/List;')
witness('season_page_position_to_string', method(get('sz3'),'h(I)Landroidx/fragment/app/Fragment;'), 'new-instance v0, Lcom/shabakaty/downloader/c32;', 'add-int/lit8 p1, p1, 0x1', 'String;->valueOf(I)', '"SEASON"', '->putString(', '->setArguments(')
witness('internal_season_exact_string_filter_and_preview', method(get('c32'),'j2()V'), 'hj;->a2()', 'u15;->v:', 'LiveData;->getValue()', 'VideoModel;->season:', 'c32;->y:', 'j32;->a(', 'c32;->x:', 'VideoModel;->nb:', 'u15;->B:', 'const/4 v3, 0x5', 'c32;->z:')
witness('internal_season_observers_view_lifecycle', method(get('c32'),'onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V'), '->getArguments()', '"SEASON"', 'c32;->y:', 'c32;->j2()', 'u15;->t:', '->getViewLifecycleOwner()', 'LiveData;->observe(', 'u15;->v:', '->getViewLifecycleOwner()', 'LiveData;->observe(')
witness('internal_season_observer_rebuilds_preview', method(get('b32'),'onChanged(Ljava/lang/Object;)V'), 'd41;->e:', 'c32;->j2()', 'tj1;->G(')
witness('show_all_existing_navigation', method(get('c32'),'k()V'), 'u15;->v:', 'VideoModel;->season:', 'c32;->y:', 'u15;->t:', 'VideoModel;->nb:', '"VideoIDArg"', '"EpisodeClicked"', 'LiveData;->observe(', '0x13f2', 'NavController;->i(')
witness('external_season_uses_supplied_models', method(get('f91'),'onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V'), 'Enhancements;->season(', 'm91;->j:', 'xv2;->setValue(', 'm91;->j:', 'VideoModel;->season:', 'f91;->h2()', '->setAdapter(', '"VideoIDArg"', 'd41;->e:')
witness('external_season_result', method(get('f91'),'a(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;Landroid/view/View;)V'), '"EpisodeClicked"', 'uo1;->g(')
witness('existing_navigation_result', method(get('uo1'),'g(Landroidx/fragment/app/Fragment;Ljava/lang/String;Ljava/lang/Object;)V'), 'NavController;->h()', 'vw2;->a()', 'fx3;->a(Ljava/lang/String;Ljava/lang/Object;)V')
witness('show_all_return_listener', method(get('c32$c'),'k(Landroidx/navigation/NavController;Landroidx/navigation/c;Landroid/os/Bundle;)V'), '0x13ed', '->getParentFragment()', 'CopyOnWriteArrayList;->remove(')
witness('adapter_item_identity', method(get('d41'),'f(Ljava/lang/Object;Ljava/lang/Object;)Z'), 'VideoModel;->nb:', 'VideoModel;->nb:', 'j32;->a(')
witness('adapter_content_state', method(get('d41'),'g(Ljava/lang/Object;Ljava/lang/Object;)Z'), 'VideoModel;->nb:', 'VideoModel;->status:', 'q25;->hashCode()', 'VideoModel;->isDownloading:')
witness('selection_existing_view_hook', method(contents[CA+'Enhancements.smali'],'season(Ljava/lang/Object;Landroid/view/View;)V'), 'Ui7;->season(')
witness('selection_ui_hook', method(contents[CA+'Ui7.smali'],'season(Ljava/lang/Object;Landroid/view/View;)V'), '"ca1_season_search"', '"ca1_season_select"', '->setOnClickListener(')
witness('selection_count_and_state', contents[CA+'Ui7$SeasonSelection.smali'], '.field active:Z', '.field public busy:Z', '.field public final episodes:Ljava/util/List;', '.field public filter:Ljava/lang/String;', '.method public refresh()V', 'TextView;->setText(')
witness('selection_detach_cleanup', method(contents[CA+'Ui7$1.smali'],'onViewDetachedFromWindow(Landroid/view/View;)V'), 'Map;->entrySet()', 'Iterator;->remove()')
for name, rid in [('fragment_video_info','0x7f0d0088'),('fragment_external_season','0x7f0d0074'),('fragment_internal_season','0x7f0d0079')]:
    witness('resource_'+name,contents['res/values/public.xml'],'name="'+name+'" id="'+rid+'"')
assert 'video_info_tv_show' in contents['res/layout/fragment_video_info.xml']
assert 'internal_seasons_show_all' in contents['res/layout/fragment_internal_season.xml']
assert 'ca1_season_search' in contents['res/layout/fragment_external_season.xml']
assert 'ca1_season_selection_toolbar' in contents['res/layout/fragment_external_season.xml']
assert 'ca1_batch_download' in contents['res/layout/video_info_seasons_layout.xml']
# No network method, URL or secret in output. Signatures and guarded source anchors only.
for name in checks: print('PASS '+name)
print(json.dumps({'source':LOCK['source'],'blobs':len(contents),'checks':checks,
 'catalog_owner_source_chain_identified':True,'actual_authorized_runtime':False,
 'production_binding':False,'production_parity':False},sort_keys=True))
print('CP_QA_ORIGINAL_CATALOG_ROUTE_SOURCE_PASS checks='+str(len(checks)))
