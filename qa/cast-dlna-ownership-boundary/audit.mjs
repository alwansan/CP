// Source-only audit; no Android or network execution.
import {execFileSync} from 'node:child_process';
const source="c88acc8b3a17bdc03c4131c637b58afb4d7967da";
const locks={
  "manifest": [
    "Cinemana_PATCH252_Project/app/AndroidManifest.xml",
    "c5b5cd23a99b8f00b943089aebed64f35735f2f9"
  ],
  "provider": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/helpers/casting/CastOptionsProvider.smali",
    "12c48b7d7b13f335ca2111d96ecfe5207829faab"
  ],
  "service": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/helpers/casting/DLNAControllerService.smali",
    "9cc6d17fffb864998fae3b988e8f11400d1820f0"
  ],
  "controls": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/helpers/casting/DLNAControlsActivity.smali",
    "bbf13f626992431a55bbb0bec26d18917a5a129d"
  ],
  "expanded": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/helpers/casting/ExpandedControlsActivity.smali",
    "113e83ff3bcb7faf3c3978801ac8b720d3d9b153"
  ],
  "receiver": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/cinemana/helpers/casting/receivers/RemoteReceiver.smali",
    "1dca2dde19d9f4ebf7ce487768b1e5f395a66a6a"
  ],
  "menu": [
    "Cinemana_PATCH252_Project/app/res/menu/expanded_controller.xml",
    "a638a48d343505fe0a5f7284699f479f951ac6c0"
  ],
  "public": [
    "Cinemana_PATCH252_Project/app/res/values/public.xml",
    "9f11e6e321732ff83f8e1ef290bdeb5797139a04"
  ],
  "discovery": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/downloader/hy1.smali",
    "3e2114005f837771e12f25705d7393462087acf3"
  ],
  "binding": [
    "Cinemana_PATCH252_Project/app/smali/com/shabakaty/downloader/sw.smali",
    "51fc1e05748a52047f7f076223110db23d2ee186"
  ]
};
const specs=[
  [
    "manifest_boundary",
    "manifest",
    null,
    [
      "<activity android:name=\"com.shabakaty.cinemana.helpers.casting.ExpandedControlsActivity\" android:theme=\"@style/Theme.CastVideosTheme\"/>",
      "<activity android:launchMode=\"singleTask\" android:name=\"com.shabakaty.cinemana.helpers.casting.DLNAControlsActivity\" android:parentActivityName=\"com.shabakaty.cinemana.ui.home_activity.HomeActivity\" android:theme=\"@style/SwipeBackTransparent\"/>",
      "<meta-data android:name=\"com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME\" android:value=\"com.shabakaty.cinemana.helpers.casting.CastOptionsProvider\"/>",
      "<service android:enabled=\"true\" android:exported=\"true\" android:name=\"com.shabakaty.cinemana.helpers.casting.DLNAControllerService\"/>",
      "<receiver android:exported=\"false\" android:name=\"com.shabakaty.cinemana.helpers.casting.receivers.RemoteReceiver\">"
    ]
  ],
  [
    "menu_provider",
    "menu",
    null,
    [
      "<item android:id=\"@id/media_route_menu_item\" android:orderInCategory=\"101\" android:title=\"@string/media_route_menu_title\" app:actionProviderClass=\"androidx.mediarouter.app.MediaRouteActionProvider\" app:showAsAction=\"always\" />"
    ]
  ],
  [
    "resource_ids",
    "public",
    null,
    [
      "<public type=\"id\" name=\"media_route_menu_item\" id=\"0x7f0a029c\" />",
      "<public type=\"menu\" name=\"expanded_controller\" id=\"0x7f0e0000\" />"
    ]
  ],
  [
    "provider_config",
    "provider",
    "b(Landroid/content/Context;)Lcom/shabakaty/downloader/vw;",
    [
      "Lcom/shabakaty/downloader/a13;-><init>",
      "const-class v1, Lcom/shabakaty/cinemana/helpers/casting/ExpandedControlsActivity;",
      "Ljava/lang/Class;->getName()",
      "com.google.android.gms.cast.framework.media.MediaIntentReceiver",
      "Lcom/shabakaty/downloader/uw;-><init>",
      "Lcom/shabakaty/downloader/vw;-><init>",
      "return-object v0"
    ]
  ],
  [
    "expanded_menu",
    "expanded",
    "onCreateOptionsMenu(Landroid/view/Menu;)Z",
    [
      "const/high16 v1, 0x7f0e0000",
      "Landroid/view/MenuInflater;->inflate(",
      "Must be called from the main thread.",
      "const v0, 0x7f0a029c",
      "Landroid/view/Menu;->findItem(",
      "Lcom/shabakaty/downloader/sw;->a(",
      "Ljava/lang/ref/WeakReference;-><init>",
      "Ljava/util/ArrayList;->add("
    ]
  ],
  [
    "selector_binding",
    "binding",
    "a(Landroid/content/Context;Landroid/view/MenuItem;)V",
    [
      "Must be called from the main thread.",
      "check-cast p1, Landroidx/mediarouter/app/MediaRouteActionProvider;",
      "Lcom/shabakaty/downloader/tw;->e(",
      "Lcom/shabakaty/downloader/tw;->b()",
      "Landroidx/mediarouter/media/f;->equals(",
      "if-nez v0, :cond_4",
      "Landroidx/mediarouter/media/g;->i(",
      "Landroidx/mediarouter/media/g;->a(",
      "iput-object p0, p1, Landroidx/mediarouter/app/MediaRouteActionProvider;->e:",
      "Landroidx/mediarouter/app/MediaRouteButton;->setRouteSelector("
    ]
  ],
  [
    "null_binder",
    "service",
    "onBind(Landroid/content/Intent;)Landroid/os/IBinder;",
    [
      "const/4 p1, 0x0",
      "return-object p1"
    ]
  ],
  [
    "start_policy",
    "service",
    "onStartCommand(Landroid/content/Intent;II)I",
    [
      "const/4 p1, 0x2",
      "return p1"
    ]
  ],
  [
    "service_create",
    "service",
    "onCreate()V",
    [
      "Lcom/shabakaty/downloader/e7;->a(",
      "Landroid/app/Service;->onCreate()V",
      "sput-object p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->G:Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;",
      "Lcom/shabakaty/downloader/j51;->k(Ljava/lang/Object;)V",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->f(Landroid/content/Context;)V"
    ]
  ],
  [
    "discovery_setup",
    "service",
    "f(Landroid/content/Context;)V",
    [
      "new-instance v0, Lcom/connectsdk/discovery/CapabilityFilter;",
      "new-instance v1, Lcom/connectsdk/discovery/CapabilityFilter;",
      "const-wide/16 v3, 0x2",
      "Lcom/shabakaty/downloader/t43;->h(",
      "iput-object v2, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->s:Lcom/shabakaty/downloader/mu0;",
      "new-instance v2, Ljava/lang/Thread;",
      "Lcom/shabakaty/downloader/hy1;-><init>(Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;",
      "Ljava/lang/Thread;->start()V"
    ]
  ],
  [
    "discovery_constructor",
    "discovery",
    "<init>(Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;Landroid/content/Context;Lcom/connectsdk/discovery/CapabilityFilter;Lcom/connectsdk/discovery/CapabilityFilter;)V",
    [
      "const/4 v0, 0x4",
      "iput v0, p0, Lcom/shabakaty/downloader/hy1;->r:I",
      "iput-object p1, p0, Lcom/shabakaty/downloader/hy1;->s:",
      "iput-object p2, p0, Lcom/shabakaty/downloader/hy1;->t:",
      "iput-object p3, p0, Lcom/shabakaty/downloader/hy1;->u:",
      "iput-object p4, p0, Lcom/shabakaty/downloader/hy1;->v:"
    ]
  ],
  [
    "discovery_worker",
    "discovery",
    "run()V",
    [
      "packed-switch v0, :pswitch_data_0",
      ":pswitch_0",
      "check-cast v0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;",
      "iget-object v8, v0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->s:Lcom/shabakaty/downloader/mu0;",
      "Lcom/shabakaty/downloader/mu0;->n()Z",
      "xor-int/2addr v8, v2",
      "if-eqz v8, :cond_2",
      "Lcom/connectsdk/discovery/DiscoveryManager;->init(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->registerDeviceService(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->registerDeviceService(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->registerDeviceService(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->registerDeviceService(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->registerDeviceService(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->setCapabilityFilters(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->addListener(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->setPairingLevel(",
      "Lcom/connectsdk/discovery/DiscoveryManager;->start()V",
      ":cond_2",
      "return-void",
      ":pswitch_1",
      ":pswitch_data_0",
      ".packed-switch 0x0",
      ":pswitch_4",
      ":pswitch_3",
      ":pswitch_2",
      ":pswitch_1",
      ":pswitch_0",
      ".end packed-switch"
    ]
  ],
  [
    "service_destroy",
    "service",
    "onDestroy()V",
    [
      "iget-object v0, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->s:Lcom/shabakaty/downloader/mu0;",
      "Lcom/shabakaty/downloader/mu0;->h()V",
      "iget-object v0, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->r:Lcom/shabakaty/downloader/mu0;",
      "Lcom/shabakaty/downloader/mu0;->h()V",
      "Lcom/shabakaty/downloader/j51;->m(Ljava/lang/Object;)V",
      "Landroid/app/Service;->onDestroy()V"
    ],
    [
      "Lcom/connectsdk/discovery/DiscoveryManager;->stop()V",
      "Lcom/connectsdk/discovery/DiscoveryManager;->removeListener(",
      "sput-object"
    ]
  ],
  [
    "task_removed",
    "service",
    "onTaskRemoved(Landroid/content/Intent;)V",
    [
      "Landroid/app/NotificationManager;->cancelAll()V",
      "Landroid/app/Service;->onTaskRemoved("
    ]
  ],
  [
    "media_event",
    "service",
    "onStartDlnaCastEvent(Lcom/shabakaty/downloader/xb4;)V",
    [
      "iput-object v0, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->x:Lcom/shabakaty/cinemana/domain/models/local/VideoModel;",
      "iput-object v1, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->z:Ljava/lang/String;",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->g(Ljava/lang/String;Landroid/content/Context;)V"
    ]
  ],
  [
    "media_boundary",
    "service",
    "g(Ljava/lang/String;Landroid/content/Context;)V",
    [
      "Lcom/connectsdk/core/MediaInfo$Builder;-><init>",
      "Lcom/connectsdk/core/MediaInfo$Builder;->setTitle(",
      "Lcom/connectsdk/core/MediaInfo$Builder;->build()",
      "Lcom/connectsdk/service/DLNAService;->play(",
      "Lcom/connectsdk/service/DLNAService;->getMediaPlayer()",
      "Lcom/connectsdk/service/capability/MediaPlayer;->playMedia("
    ]
  ],
  [
    "notification_commands",
    "service",
    "onDlnaNotificationEvent(Lcom/shabakaty/downloader/tu0;)V",
    [
      "Lcom/connectsdk/service/DLNAService;->play(",
      "Lcom/connectsdk/service/DLNAService;->pause(",
      "Landroid/app/Service;->stopForeground(",
      "Lcom/connectsdk/service/DLNAService;->disconnect()V",
      "Lcom/connectsdk/device/ConnectableDevice;->disconnect()V"
    ]
  ],
  [
    "receiver_dispatch",
    "receiver",
    "onReceive(Landroid/content/Context;Landroid/content/Intent;)V",
    [
      "Landroid/content/Intent;->getAction()",
      "Lcom/shabakaty/downloader/j51;->f(Ljava/lang/Object;)V",
      "Lcom/shabakaty/downloader/j51;->f(Ljava/lang/Object;)V",
      "Lcom/shabakaty/downloader/j51;->f(Ljava/lang/Object;)V",
      "return-void"
    ]
  ],
  [
    "controls_create",
    "controls",
    "onCreate(Landroid/os/Bundle;)V",
    [
      "->onCreate(Landroid/os/Bundle;)V",
      "->setContentView(I)V",
      "Landroid/app/Activity;->getIntent()",
      "iput-object p1, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->A:Lcom/shabakaty/cinemana/domain/models/local/VideoModel;",
      "->setOnClickListener(Landroid/view/View$OnClickListener;)V",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->k0()V"
    ]
  ],
  [
    "controls_start",
    "controls",
    "onStart()V",
    [
      "->onStart()V",
      "Lcom/shabakaty/downloader/j51;->b()Lcom/shabakaty/downloader/j51;",
      "Lcom/shabakaty/downloader/j51;->k(Ljava/lang/Object;)V"
    ]
  ],
  [
    "controls_stop",
    "controls",
    "onStop()V",
    [
      "iget-object v0, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->w:Lcom/shabakaty/downloader/mu0;",
      "Lcom/shabakaty/downloader/mu0;->h()V",
      "Lcom/shabakaty/downloader/j51;->m(Ljava/lang/Object;)V",
      "->onStop()V"
    ],
    [
      "->disconnect()V",
      "->stopService(",
      "->stopSelf("
    ]
  ],
  [
    "controls_rebind",
    "controls",
    "onDlnaNotificationEvent(Lcom/shabakaty/downloader/tu0;)V",
    [
      "Landroid/app/Activity;->finish()V",
      "Ljava/lang/Object;->hashCode()I",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->c()Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;",
      "Lcom/connectsdk/service/DLNAService;->getMediaControl()",
      "Ljava/lang/Object;->hashCode()I",
      "if-eq v0, v2, :cond_7",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;->c()Lcom/shabakaty/cinemana/helpers/casting/DLNAControllerService;",
      "iput-object v1, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->B:Lcom/connectsdk/service/capability/MediaControl;",
      "Lcom/connectsdk/service/capability/MediaControl;->getDuration(",
      "Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->p0()V"
    ]
  ],
  [
    "controls_timed",
    "controls",
    "p0()V",
    [
      "const-wide/16 v1, 0x2",
      "Lcom/shabakaty/downloader/t43;->f(",
      "Lcom/shabakaty/downloader/t43;->h(",
      "iput-object v0, p0, Lcom/shabakaty/cinemana/helpers/casting/DLNAControlsActivity;->w:Lcom/shabakaty/downloader/mu0;"
    ]
  ]
];
const changes=[
  [
    "manifest_boundary",
    3
  ],
  [
    "menu_provider",
    0
  ],
  [
    "resource_ids",
    0
  ],
  [
    "provider_config",
    1
  ],
  [
    "expanded_menu",
    5
  ],
  [
    "selector_binding",
    6
  ],
  [
    "null_binder",
    0
  ],
  [
    "start_policy",
    0
  ],
  [
    "service_create",
    4
  ],
  [
    "discovery_setup",
    7
  ],
  [
    "discovery_constructor",
    0
  ],
  [
    "discovery_worker",
    16
  ],
  [
    "service_destroy",
    3
  ],
  [
    "task_removed",
    0
  ],
  [
    "media_event",
    2
  ],
  [
    "media_boundary",
    5
  ],
  [
    "notification_commands",
    3
  ],
  [
    "receiver_dispatch",
    3
  ],
  [
    "controls_start",
    2
  ],
  [
    "controls_stop",
    1
  ],
  [
    "controls_rebind",
    5
  ],
  [
    "controls_timed",
    3
  ]
];
function witness(spec,src){
 const [id,file,method,needles,absent=[]]=spec,l=src.split("\n"),n=l.map(x=>x.trim());
 let lo=0,hi=l.length-1;
 if(method){const matches=n.map((x,i)=>x.startsWith(".method ")&&x.endsWith(" "+method)?i:-1).filter(i=>i>=0);if(matches.length!==1)throw Error(id+": method");lo=matches[0];hi=n.indexOf(".end method",lo+1);if(hi<0)throw Error(id+": end");}
 let k=lo,points=[];
 for(const anchor of needles){while(k<=hi&&!n[k].includes(anchor))k++;if(k>hi)throw Error(id+": anchor "+(points.length+1)+" missing");points.push(++k);}
 for(const x of absent)if(n.slice(lo,hi+1).some(v=>v.includes(x)))throw Error(id+": changed observed absence");
 return {id,file,method,range:[lo+1,hi+1],witness_lines:points,observed_absences:absent.length};
}
function checkAll(specs,sources){
 return specs.map(s=>witness(s,sources[s[1]]));
}
function checkNegatives(specs,sources,changes){
 let results=[];
 for(const [id,index] of changes){const s=specs.find(x=>x[0]===id),w=witness(s,sources[s[1]]),l=sources[s[1]].split("\n"),i=w.witness_lines[index]-1,old=l[i];l[i]=old.replace(s[3][index],"__CHANGED__");if(l[i]===old)throw Error("mutation missing "+id);let rejected=false;try{witness(s,l.join("\n"));}catch(e){if(!String(e.message).startsWith(id+":"))throw e;rejected=true;}if(!rejected)throw Error("mutation accepted "+id);results.push({id,anchor:index+1,rejected:true});}
 return results;
}
const checkout=process.argv[2];
if(!checkout)throw Error('Usage: node audit.mjs REPOSITORY_CHECKOUT');
const sources={};
for(const [key,[path,expected]] of Object.entries(locks)){
 const actual=execFileSync('git',['-C',checkout,'rev-parse',source+':'+path],{encoding:'utf8'}).trim();
 if(actual!==expected)throw Error('locked blob mismatch '+key);
 const bytes=execFileSync('git',['-C',checkout,'cat-file','blob',actual],{maxBuffer:16*1024*1024});
 const computed=execFileSync('git',['-C',checkout,'hash-object','--stdin'],{input:bytes,encoding:'utf8'}).trim();
 if(computed!==expected)throw Error('byte hash mismatch '+key);
 sources[key]=bytes.toString('utf8');
}
const w=checkAll(specs,sources),n=checkNegatives(specs,sources,changes);
console.log(JSON.stringify({source,witnesses:w,negative_cases:n},null,2));
console.log('CP_CAST_BOUNDARY_SOURCE_PASS files='+Object.keys(locks).length+' witnesses='+w.length+' anchors='+w.reduce((a,b)=>a+b.witness_lines.length,0)+' negatives='+n.length+' runtime=none');
