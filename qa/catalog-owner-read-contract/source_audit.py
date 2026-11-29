#!/usr/bin/env python3
"""Verify exact candidate source anchors; no application execution or owner binding."""
from pathlib import Path
import subprocess
import json
import sys

PIN = 'c88acc8b3a17bdc03c4131c637b58afb4d7967da'
ROOT = Path(sys.argv[1])
APP = 'Cinemana_PATCH252_Project/app/'
MODEL = APP+'smali/com/shabakaty/cinemana/domain/models/local/VideoModel.smali'
MAPPER = APP+'smali/com/shabakaty/cinemana/domain/mapper/VideoModelMapperImpl.smali'
LAY = APP+'res/layout/'
OWNER = 'patches/html-bridge/src/com/shabakaty/cinemana/htmlbridge/model/OwnerProcessReads.java'
LOCK = {
 MODEL:'404fb8c5d7fa5f712c0352f796dd99efafefba1f',
 MAPPER:'6d2f35a0b416e6da85c8856cbbec847c27089b0c',
 LAY+'fragment_video_info.xml':'10fe1d01976f87e1a3a002622f3d23f24f205d14',
 LAY+'video_info_seasons_layout.xml':'7477af45df491364f695b66a64a606b334aed53e',
 LAY+'fragment_external_season.xml':'e9f9959c16dd22f948100464de889dd6511d9fc7',
 LAY+'fragment_internal_season.xml':'c30cf14bea519dbff0f8ed88410198662bc23005',
 LAY+'item_video_info_episode.xml':'7c1ce6792ac51cb236eec82bc6aa2ab5a3e6e226',
 OWNER:'f852f2ce1bff07b886ad67e51c7562522dc9a58b',
}
assert subprocess.check_output(['git','-C',str(ROOT),'rev-parse','HEAD'],text=True).strip()==PIN
contents={}
for name,sha in LOCK.items():
    assert subprocess.check_output(['git','-C',str(ROOT),'hash-object',name],text=True).strip()==sha,name
    contents[name]=(ROOT/name).read_text()
model=contents[MODEL]; mapper=contents[MAPPER]
fields=('nb','rootSeries','season','episodeNummer','episodeFlag')
assert all('.field public '+f+':Ljava/lang/String;' in model for f in fields)
assert all('VideoModelApi;->'+f+':Ljava/lang/String;' in mapper for f in fields)
eq=model.split('.method public equals(Ljava/lang/Object;)Z',1)[1].split('.end method',1)[0]
assert all('->'+f+':' in eq for f in ('nb','status','downloadTaskId','downloadedTime','size','isDownloading'))
label=model.split('.method public final b()Ljava/lang/String;',1)[1].split('.end method',1)[0]
assert all('->'+f+':' in label for f in ('season','episodeNummer'))
assert all('"'+f+'"' in label for f in ('S','S0','E','E0'))
for filename,ids in {
 'fragment_video_info.xml':('video_info_tv_show','video_info_top_actions_layout'),
 'video_info_seasons_layout.xml':('video_info_seasons_view_pager','ca1_batch_download'),
 'fragment_external_season.xml':('ca1_season_search','ca1_season_select','ca1_season_selection_toolbar','ca1_season_download_selected'),
 'fragment_internal_season.xml':('internal_seasons_show_all',),
 'item_video_info_episode.xml':('video_info_episode_number','video_info_episode_title','episode_download')
}.items():
    assert all(i in contents[LAY+filename] for i in ids),filename
owner=contents[OWNER]
assert 'if(!isCurrent(lease))return Submission.REJECTED;' in owner
assert 'retirement never interrupts or releases a running read' in owner
print(json.dumps({'source':PIN,'blobs':LOCK,'model_fields':fields,'mutable_equals':True,
 'display_labels_not_identity':True,'original_layout_anchors':True,'existing_download_owner_lease':True,
 'actual_catalog_owner_resolved':False,'runtime_or_production_parity':False},indent=2))
print('CP_QA_CATALOG_SOURCE_AUDIT_PASS')
