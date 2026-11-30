# CP-DL session 283 — FileDownloader foreground-service notification source boundary

## جلسة 283 — حد إشعار خدمة التنزيل في المقدمة من المصدر (2026-11-30)
- Entry Native-Compose 0545e2a4258f5c938eb9a5dafe9a996983de957e, isolated QA 7d7932918078818e50f25bd18714032ca28a3af0, both live exact; all five active Actions statuses zero repo-wide at entry. Read restore/STATE/plan/sources/matrix; bounded history search across STATE/plan/matrix/MEMORY/restore found no independent closure of FileDownloader library foreground notification request/configuration/OS-call boundary in inspected matches. Settings rows previously covered, account list/inbox 265–268 distinct, batch handoff/collection/metadata 221–226 already covered. This is not proof of exhaustive historical absence. Local OpenJDK 21.0.12.1, adb/emulator/sdkmanager absent from PATH, SDK variables empty, /dev/kvm absent. No Android attempt or replay.
- Source-only lexical audit PASS: 20 exact matching blobs in non-truncated recursive entry/candidate trees (24159/24023 entries). Three final batches 6/6/8 files, 46 ordered witnesses/354 anchors/46 first-anchor-removal negatives/21 scoped absences/39 absent literals/39 insertion sanity checks, empty failure arrays. Method scopes or exact IPC switch cases/resource files; no original app code executed; lexical checks are not semantic all-program absence. Scope library foreground service notification only, not per-task or account inbox or all application notification producers/custom configuration.
- FileDownloadUtils.needMakeServiceForeground uses SDK >=26 and negated isAppOnForeground. The latter returns false for absent ActivityManager/process list/PowerManager, noninteractive display or no matching package-name process with importance 100. This is a source heuristic, not measured OS readiness or permission. Proxy selects shared transmit or separate UI guard via processNonSeparate. Both bind/start paths store heuristic in local runServiceForeground, attach is_foreground extra and choose startForegroundService (SDK>=26 true branch) or startService (false branch). Separate guard also binds, reports result to Queue110.bindingResult and rejects downloader-process bind. Do not invoke binding, helper, initializers or engine. Shared connection callback stores handler, runs pending Runnables, publishes connected event; service onStartCommand calls handler before inspectRunServiceForeground, so connection event does not prove foreground start. isConnected is non-null handler/service reference; isRunServiceForeground returns local flag only. Shared onDisconnected clears handler but no flag reset in that method. No OS status observation in tested getters.
- FileDownloadService.inspectRunServiceForeground ignores null intent/false extra, gets cached or lazily created config. Default config builder sets needRecreateChannelId true, channel id filedownloader_channel, name Filedownloader, notification ID 0x1080002 when omitted/zero; custom config can be supplied via InitCustomMaker, not proven absent or selected at runtime. On true recreate flag and SDK>=26 creates channel importance2, returns early if NotificationManager null, then gets ID/notification and calls Service.startForeground. Default notification built/cached on first get; base EN title/content strings, small icon 0x1080002; inspected default builder no setContentIntent/addAction/setProgress. The two keys absent in res/values-ar/strings.xml only; no full locale/actual label claim. Manifest declares FOREGROUND_SERVICE/POST_NOTIFICATIONS and both service variants; not evidence of permission grant or channel visibility. No check for notification permission/active notifications in inspected inspect method. Service onCreate creates manager and starts pause-marker loop; never a passive reader; onDestroy stops marker loop and calls stopForeground(true) before super. Do not infer actual removal from that call.
- Explicit FileDownloader.startForeground/stopForeground -> proxy -> shared handler or separate guard. Not-connected helper methods log and return void; inspected callers continue past helper into handler/service dereference rather than early-return there; possible null/stale reference, not demonstrated runtime fault. Both shared/separate handlers check WeakReference and referent then call platform Service.startForeground/stopForeground, otherwise return void. Separate guard catches RemoteException; stop clears local flag on normal, caught and catchall paths, shared stop clears after handler return. Explicit start methods lack local flag assignment in inspected scopes. Thus no implication between flag, connection, application of request and actual notification visibility; no receipt. Separate IPC start transaction12 and stop13 use flags1 (one-way), null reply, ignore transact result; start writes ID and optional Notification parcel; stop writes bool; stub enforces interface and dispatches corresponding calls, returns true without reply in those cases. No guarantee of delivery/application/notification removal, no permission or channel state observed. No original service, owner, marker, config, preferences, app files, data, IPC or notification action invoked.
- NEXT 283 FileDownloader library foreground-service notification request/configuration/connection/IPC/platform-call boundary CLOSED only for 20 pinned matching source blobs/46 ordered witnesses/354 anchors/46 deletion negatives/21 absence scopes/39 absent literals. Actual original service mode, OS lifecycle, foreground status, notification permission/channel/visibility, custom configuration callers, per-task and other notifications, pending intents/actions, dispatch/delivery/receipt, process freshness, localization/Compose/accessibility/device parity OPEN. Do not treat isRunServiceForeground, isConnected, log or start/stop return as OS proof; one-way IPC is not acknowledgement. Do not substitute any policy. If useful and distinct, 284 may test isolated pure JVM display-only supplied request hint, connection hint, separately supplied OS foreground and notification visibility, permission/channel observation with explicit unknown/missing/unavailable and scope/generation/revision admission; no original service/platform query, notification posting/clearing, permission request or action/receipt inference. Otherwise identify genuinely independent unclosed safe source-only scope or stop explicitly. Verify live refs and active Actions at entry. No replay 265–283, dock/Cast/backup/font233/subtitle236/Appearance239 or Search/Home IME. No actual config/preferences/files/markers/logs/scans/cleanup/account/DB/SQL, owner/init/query/hydrate/dispatch/download list or engine/Room/queue/MKV change, app network, permissions, restart or Compose activation. Player Android BLOCKED: no repeat46356064835/46356379596, TCG, permission change, rebuild/resign, remote ADB or user phone; only artifact15349673345 and handoff260 on genuinely available authorized already booted disposable local API35 x86_64 emulator with SDK35.0.0. Appearance ordinary signing admission and runtime OPEN; no bypass or repeat static46349901961/fixture46344901709 or Guest Seek. Cast mapping/observer/Compose/remote lifecycle/device and language owner/dock localization runtime OPEN. Fixed staged candidate15311175135 from c88acc8b3a17bdc03c4131c637b58afb4d7967da; failures46347986403/46348272031/46356064835/46356379596 retained; legacy retained; no release, default activation, external entry, signing or physical ARM64 claim.

### Pinned source manifest
Paths relative to Cinemana_PATCH252_Project/app/; exact source-tree match between entry and candidate, every audited content read checked its blob SHA.

| Path | Git blob SHA |
|---|---|
| `AndroidManifest.xml` | c5b5cd23a99b8f00b943089aebed64f35735f2f9 |
| `res/values/strings.xml` | 2a60c8da7d8e1f3de9fe5704170ca8365ea362c7 |
| `res/values-ar/strings.xml` | 6d0b5f112c5547dbcc2450683dba6d663b329c55 |
| `smali/com/liulishuo/filedownloader/services/ForegroundServiceConfig.smali` | 6fc2d0af2ac7172cf002dbc2823d0d961b8c78e1 |
| `smali/com/liulishuo/filedownloader/services/ForegroundServiceConfig$Builder.smali` | d84dc12d7d1ed4dbdd2b88998675a47ec1e30803 |
| `smali/com/liulishuo/filedownloader/services/FileDownloadService.smali` | 773e48e464d1c6791f48ab98b80255ff6d779eac |
| `smali/com/liulishuo/filedownloader/services/FDServiceSharedHandler.smali` | b8d9254a0d0ef2454b5611b11bf3e6f961248e5d |
| `smali/com/liulishuo/filedownloader/services/FDServiceSeparateHandler.smali` | 339c942a5b748b53098cd915812c72838ed5807e |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceProxy.smali` | 1690bec17a8787a92f4133e42f44a1f20a77e6af |
| `smali/com/liulishuo/filedownloader/FileDownloader.smali` | 5c14c0374ff9eebf3f11d35995827284a2678576 |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceSharedTransmit.smali` | 245a33123bcb45801c2478196b653942c741a93c |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceUIGuard.smali` | 679e8a4058945683b01d889da281daf644f0b88b |
| `smali/com/liulishuo/filedownloader/services/BaseFileServiceUIGuard.smali` | 0332b95274d30a8bfa94725b4c78c5e4fb76c4b5 |
| `smali/com/liulishuo/filedownloader/download/CustomComponentHolder.smali` | 9ebc42f254e050a06d2ddc9b3163625b0233f45c |
| `smali/com/liulishuo/filedownloader/services/DownloadMgrInitialParams.smali` | 12809068b394a46cebde6fef4c7eecbdbb81516e |
| `smali/com/liulishuo/filedownloader/services/DownloadMgrInitialParams$InitCustomMaker.smali` | 97e1129c66bb29ce82db0e04bb43044f4d04e2ad |
| `smali/com/liulishuo/filedownloader/util/FileDownloadUtils.smali` | b9037086f653188cdb585d3793c9e7463020e873 |
| `smali/com/liulishuo/filedownloader/util/DownloadServiceNotConnectedHelper.smali` | fceb5626098041dafcdd8ab45f70ce5544263a3a |
| `smali/com/liulishuo/filedownloader/i/IFileDownloadIPCService$Stub$Proxy.smali` | b35dfbd61a9f803a2edd6dbc7711f2d71bdb506e |
| `smali/com/liulishuo/filedownloader/i/IFileDownloadIPCService$Stub.smali` | 08cfe3227470496a4c84dfb8a3958f074ae3e92a |

### Completed lexical batches
| Batch | Files | Witnesses | Anchors | Deletion negatives | Absence scopes | Absent literals |
|---|---:|---:|---:|---:|---:|---:|
| Configuration/service | 6 | 11 | 88 | 11 | 3 | 8 |
| Routing/heuristic | 6 | 21 | 144 | 21 | 6 | 8 |
| Handlers/IPC/resources | 8 | 14 | 122 | 14 | 12 | 23 |
| Total | 20 | 46 | 354 | 46 | 21 | 39 |

Ordered literal checks use unique method scopes, two switch-case subscopes, or exact resource files. Negatives remove all occurrences of the first anchor in scope and demand ordered witness failure. Scoped absence checks verify original absence plus in-memory insertion detection; not semantic whole-program absence. All three completed batches returned empty failure arrays.

```text
matching_blobs=20
ordered_witnesses=46
ordered_anchors=354
first_anchor_removal_negatives=46
absence_scopes=21
absent_literals=39
insertion_sanity_checks=39
failed_checks=0
```

QA unchanged. Native-Compose documentation only. No original app execution, APK/JAR/classes/CI/Android/owner actions.
