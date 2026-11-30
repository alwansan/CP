#!/usr/bin/env node
// Read-only static player ownership audit. No Android/SDK/signing/installation.
import {readFileSync} from 'node:fs';
import {join} from 'node:path';
import {createHash} from 'node:crypto';
import {execFileSync} from 'node:child_process';
const SOURCE = "c88acc8b3a17bdc03c4131c637b58afb4d7967da";
const LOCKS = {
  "manifest": [
    "Cinemana_PATCH252_Project/app/AndroidManifest.xml",
    "c5b5cd23a99b8f00b943089aebed64f35735f2f9"
  ],
  "activity": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/player/VideoPlayerActivity.smali",
    "3cb1765ff0dcfac6eb128484df70961c9d473854"
  ],
  "view": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/player/CinemanaPlayerView.smali",
    "84d78a01293e4b7ac0d2aedf393596335799b68f"
  ],
  "model": [
    "Cinemana_PATCH252_Project/app/smali_classes2/com/shabakaty/downloader/q10.smali",
    "05556edc769fa37763b76882fd70dc7bd68b7e67"
  ],
  "progress": [
    "Cinemana_PATCH252_Project/app/smali_classes2/com/shabakaty/downloader/q10$c.smali",
    "cf50235d0fabce089ed866fb29b5be564ccddb67"
  ],
  "player": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/downloader/s64.smali",
    "eaff634c7d0460727c2f8e35711bdec577f2d04c"
  ]
};
function verify(src){
  function need(v,m){if(!v)throw new Error(m);}
  function seq(id,key,sig,anchors){
    const lines=src[key].split(/\r?\n/);
    const starts=lines.map((x,i)=>x.startsWith(".method ")&&x.endsWith(" "+sig)?i:-1).filter(i=>i>=0);
    need(starts.length===1,id+": method missing or ambiguous");
    const start=starts[0],end=lines.indexOf(".end method",start+1);
    need(end>start,id+": unterminated method");
    let pos=start;
    const hits=[];
    for(const a of anchors){
      let found=-1;
      for(let j=pos+1;j<end;j++)if(lines[j].includes(a)){found=j;break;}
      need(found>=0,id+": ordered anchor missing: "+a);
      hits.push(found+1);pos=found;
    }
    return {id,file:key,method:sig,range:[start+1,end+1],witness_lines:hits};
  }
  const m=src.manifest.split(/\r?\n/);
  const row=m.map((x,i)=>({x,i})).filter(x=>x.x.includes('android:name="com.shabakaty.cinemana.player.VideoPlayerActivity"'));
  need(row.length===1,"manifest: original component count");
  need(/^\s*<activity\b[^>]*\/>\s*$/.test(row[0].x),"manifest: not self-closing activity");
  need(!/android:(exported|permission|process)\s*=/.test(row[0].x),"manifest: changed export/permission/process declaration");
  need(row[0].x.includes('android:configChanges="keyboardHidden|orientation|screenLayout|screenSize"')&&row[0].x.includes('android:screenOrientation="sensorLandscape"')&&row[0].x.includes('android:theme="@style/AppTheme.PlayerTheme"'),"manifest: original configuration changed");
  const w=[{id:"original_activity_manifest_source",file:"manifest",range:[row[0].i+1,row[0].i+1],witness_lines:[row[0].i+1]}];
  const add=(...a)=>w.push(seq(...a));
  add("activity_creation","activity","onCreate(Landroid/os/Bundle;)V",["VideoPlayerActivity;->ca1OnCreateBase(","Ui8;->landscape("]);
  add("original_model_and_startup","activity","ca1OnCreateBase(Landroid/os/Bundle;)V",["xi;->onCreate(","q10;->z:Lcom/shabakaty/downloader/xv2;","Activity;->getIntent()","\"VideoModelArg\"","Intent;->getParcelableExtra(","xv2;->setValue(","new-instance v4, Lcom/shabakaty/downloader/s10;","nh3;->y(","VideoPlayerActivity;->I1()","Episodes107;->onPlayer("]);
  add("original_initialization","activity","I1()V",["const/4 v0, 0x0","iput-boolean v0, p0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->x:Z","s64;->q0(","CinemanaPlayerView;->z()"]);
  add("start_original_observer","activity","onStart()V",["SubtitleImportCallback;-><init>(","ComponentActivity;->registerForActivityResult(","r9;->onStart()","SequentialSubtitleManager;->installObserver(","const/4 v1, 0x1","s64;->z(Z)V"]);
  add("pause_progress_side_effect","activity","onPause()V",["Continue106;->pause(","GLSurfaceView;->onPause()","ji1;->onPause()","LocalRuntime;->flushProgressAsync()"]);
  add("resume_original_rebind","activity","onResume()V",["iget-boolean v1, v0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->x:Z","VideoPlayerActivity;->I1()","GLSurfaceView;->onResume()","mu0;->n()Z","const-wide/16 v1, 0x2","TimeUnit;->SECONDS","t43;->f(","iput-object v1, v0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->z:","ed3;->d:Lcom/shabakaty/downloader/sd3;","CinemanaPlayerControllerView;->A()","ji1;->onResume()"]);
  add("back_nested_sheet_or_original_cleanup","activity","onBackPressed()V",["\"subtitle_style_settings\"","q;->I(","if-eqz v1, :cond_0","q;->Y()Z","return-void",":cond_0","VideoPlayerActivity;->k0()","ComponentActivity;->onBackPressed()"]);
  add("stop_original_observer","activity","onStop()V",["SequentialSubtitleManager;->stopEpisodePolling(","const/4 v1, 0x0","s64;->z(Z)V","r9;->onStop()"]);
  add("destroy_original_cleanup","activity","onDestroy()V",["VideoPlayerActivity;->k0()","SequentialSubtitleManager;->stopEpisodePolling(","xi;->onDestroy()"]);
  add("guarded_activity_cleanup","activity","k0()V",["iget-boolean v0, p0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->x:Z","if-nez v0, :cond_9","const/4 v0, 0x1","iput-boolean v0, p0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->x:Z","CinemanaPlayerView;->B()","const/4 v3, 0x0","iput-object v3, v2, Lcom/shabakaty/downloader/ed3;->d:","iput-object v3, v0, Lcom/shabakaty/downloader/wc3;->u:","q5;->b()","iget-object v0, p0, Lcom/shabakaty/cinemana/player/VideoPlayerActivity;->z:","mu0;->h()V",":cond_9","return-void"]);
  add("one_existing_player_model","view","getPlayer()Lcom/shabakaty/downloader/s64;",["CinemanaPlayerView;->getViewModel()","q10;->k:Lcom/shabakaty/downloader/s64;","return-object v0"]);
  add("view_cleanup_progress_and_detach","view","B()V",["s64;->C()J","s64;->h()I","const/4 v3, 0x3","if-ne v2, v3, :cond_0","q10;->v(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;J)",":cond_0","PlayerView;->getVideoSurfaceView()","s64;->H(","q71;->r0(","const/4 v1, 0x0","s64;->z(Z)V","s64;->t0(Z)V","const/4 v1, 0x0","PlayerView;->setPlayer("]);
  add("view_binding_original_listener_and_owner","view","z()V",["iput-object p0, v0, Lcom/shabakaty/downloader/wc3;->u:","mu0;->n()Z","mu0;->h()V","t43;->h(","iput-object v1, v0, Lcom/shabakaty/downloader/wc3;->D:","SeekBar;->setOnSeekBarChangeListener(","q71;->i0(","s64;->z(Z)V","PlayerView;->setPlayer(","Player94;->install(","CinemanaPlayerView;->y()","q10;->u()"]);
  add("progress_job_not_sync_receipt","model","v(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;J)Lcom/shabakaty/downloader/e92;",["xk;->e()","new-instance v0, Lcom/shabakaty/downloader/q10$c;","q10$c;-><init>(","nh3;->y(","return-object p1"]);
  add("progress_dispatch_boundary","progress","t(Ljava/lang/Object;)Ljava/lang/Object;",["qm2;->f(","ox4;->c(","ox4;->d:Lcom/shabakaty/downloader/s25;","VideoModel;->nb:","s25;->q("]);
  add("surface_identity_guard","player","H(Landroid/view/SurfaceView;)V",["SurfaceView;->getHolder()","s64;->u:Landroid/view/SurfaceHolder;","if-ne p1, v0, :cond_1","s64;->j0()"]);
  add("player_state_forwarding","player","z(Z)V",["s64;->v0()","s64;->h()I","ne;->e(ZI)I","s64;->u0(ZII)V"]);
  add("player_stop_dispatch","player","t0(Z)V",["s64;->v0()","ne;->e(ZI)I","q71;->v0(ZLcom/shabakaty/downloader/i71;)V","Collections;->emptyList()","s64;->F:Ljava/util/List;"]);
  return {witness_count:w.length,anchor_count:w.reduce((n,x)=>n+x.witness_lines.length,0),witnesses:w};
}
function negativeTests(src){
  const cases=[
   ["manifest",'android:name="com.shabakaty.cinemana.player.VideoPlayerActivity"','android:exported="true" android:name="com.shabakaty.cinemana.player.VideoPlayerActivity"'],
   ["activity","LocalRuntime;->flushProgressAsync()","LocalRuntime;->REMOVED()"],
   ["activity","SequentialSubtitleManager;->installObserver(","SequentialSubtitleManager;->REMOVED("],
   ["activity","if-nez v0, :cond_9","if-eqz v0, :cond_9"],
   ["activity","\"subtitle_style_settings\"","\"REMOVED\""],
   ["view","q10;->v(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;J)","q10;->REMOVED(Lcom/shabakaty/cinemana/domain/models/local/VideoModel;J)"],
   ["view","q71;->r0(","q71;->REMOVED("],
   ["view","SeekBar;->setOnSeekBarChangeListener(","SeekBar;->REMOVED("],
   ["model","new-instance v0, Lcom/shabakaty/downloader/q10$c;","new-instance v0, Lmissing;"],
   ["progress","s25;->q(","s25;->REMOVED("],
   ["player","if-ne p1, v0, :cond_1","if-eq p1, v0, :cond_1"]
  ];
  const out=[];
  for(const [key,a,b] of cases){
    if(!src[key].includes(a))throw Error("negative mutation missing: "+a);
    const mutated={...src,[key]:src[key].split(a).join(b)};
    let reason=null;try{verify(mutated)}catch(e){reason=String(e.message)}
    if(!reason)throw Error("negative mutation accepted: "+a);
    out.push({file:key,rejected:reason.split(": ordered anchor")[0]});
  }
  return out;
}
const root=process.argv[2];
if(!root||process.argv.length!==3)throw Error('usage: node audit.mjs <pinned checkout>');
if(execFileSync('git',['-C',root,'rev-parse','HEAD'],{encoding:'utf8'}).trim()!==SOURCE)throw Error('wrong source HEAD');
const src={};
for(const [key,[path,expected]] of Object.entries(LOCKS)){
  const b=readFileSync(join(root,path));
  const sha=createHash('sha1').update('blob '+b.length+'\0').update(b).digest('hex');
  if(sha!==expected)throw Error('locked blob mismatch: '+key);
  src[key]=b.toString('utf8');
}
const result=verify(src),neg=negativeTests(src);
console.log(JSON.stringify({source:SOURCE,source_blobs:LOCKS,...result,negative_cases:neg,source_only:true,app_launched:false,apk_assembled:false,signing_attempted:false,persistence_verified:false,runtime_verified:false},null,2));
