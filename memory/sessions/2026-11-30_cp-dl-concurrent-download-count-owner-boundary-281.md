# CP-DL session 281 — concurrent download count source ownership boundary

## جلسة 281 — حدود ملكية عدد التنزيلات المتزامنة (2026-11-30)
- Entry Native-Compose 430659a644d88122ddf2865d77d316c9cff0f5c2, isolated QA 9a4849982152fc35c266bdefd7a635ff15e99450 matched live; all five active Actions statuses zero repo-wide at entry and pre-documentation. Read latest restore/STATE/plan/matrix/history and 280 record. Bounded history search in STATE/plan/matrix/MEMORY/restore found prior original Settings navigation and measured download-count label only (181 run46268096037 artifact15313261150, and partial geometry observations at 233), no closure of the count-owner boundary found in inspected matches. This is not exhaustive historical absence. No replay 280 or earlier gates. Local OpenJDK 21.0.12.1, adb/emulator/sdkmanager absent from PATH, SDK variables empty, /dev/kvm absent; no Android attempt.
- Source-only lexical audit PASS: 26 matching blobs in non-truncated entry/candidate recursive trees (24157/24023 entries), 43 ordered witnesses/252 anchors/43 first-anchor-removal negatives/10 scoped absences/28 absent literals/28 insertion sanity checks; zero failed checks in final four batches. Initial combined batch exceeded Code Mode tool-call limit after the 26-blob comparison, before lexical results; discarded incomplete batch and divided lexical checks into four. No actual app code executed, no semantic all-program absence, no APK/DEX or runtime proof.
- b34.onViewCreated -> Ui7.settings -> tag ca1_download_count in both layouts; localized resource title, click wrapper -> Ui7.lambda$settings$0 -> limitDialog -> LegacyDialogs144.showDownloadLimit. Ui7.limit reads ca1_downloads/parallel with default 2 and clamps int to 1..5, including fallback 2 if neither context available; no contains distinction. updateLimit reads that projection and writes label. Active dialog separately reads same preference with default 3 and substitutes 3 for outside 1..5; presents choices 1..5, stores selection in binding-local int array. Thus absent key can yield label 2 vs initial dialog 3; invalid ints clamp differently; no live key or values inspected. Wrong-type/read exception behavior and actual framework delivery not verified. Preserve discrepancy as source evidence, no silent normalization.
- LegacyDialogs144$1 single choice writes only local array, index+1; negative button has null listener. $2 positive callback reads selected, putInt parallel, commit boolean ignored, access$000 -> applyParallel reflectively invokes CnmDownloadQueue.setMaxParallel(int) and catches Throwable, then directly labels selected number without reading persisted value or effective pool. Neither commit call, displayed value, nor reflection return proves persistence/application. Ui7.lambda$limitDialog$1 also exists with separate radio-ID validation, commit ignored and updateLimit; inspected active limitDialog delegates to LegacyDialogs144, not that lambda. No exhaustive unreachable-code claim, actual Cancel/Back or race/receipt proof.
- Ui7.init reads limit and reflects setMaxParallel; CnmDownloadQueue initial static desired=2, setter clamps 1..8 and stores desired before FileDownloader.setMaxNetworkThreadCount (boolean only logged; caught failure logs deferred, returns void). getMaxParallel returns desired static field, not effective executor state; enqueue may request application when FileDownloadList is empty. Queue init calls Ui7.init and MkvManifestStore.init/MkvReconciler.start: not passive read-only. No original owner, queue, initialization, enqueue, transfer or recovery invoked. No change to queue/MKV.
- FileDownloader -> service proxy -> shared transmit or separate-process guard selected by processNonSeparate; manifest declares both. Not connected helper logs and returns false, remote exception branch returns false. Separate proxy writes requested int, transact code7 flags0, reads returned int; stub invokes setMaxNetworkThreadCount and returns bool as int. Shared/separate handlers -> FileDownloadManager -> FileDownloadThreadPool -> Ui7.resize; constructor replaces supplied argument with Ui7.engineLimit (FileDownloadHelper context then limit), Network120 creates PriorityPool with equal core/max. Ui7.resize clamps 1..5, rejects missing/shutdown pool, resizes core/max in appropriate order, writes mMaxThreadCount through Enhancements.put (reflection errors logged and caught in helper), logs active and waiting, returns true on normal branch; catch returns false. A positive result or log cannot establish correlated durable setting, coherent field, actual active task count, atomic concurrent resize, process freshness or aggregate policy; queue desired cap differs from executor cap. No test of live service mode, running work, IPC or throughput.
- NEXT 281 Concurrent Download Count presentation/dialog/preference/desired-queue/executor boundary CLOSED only for exact pinned lexical source audit (26 matching blobs/43 ordered witnesses/252 anchors/43 deletion negatives/10 scopes/28 absent literals). Actual key presence/value and owner readiness/authorization, framework dialog selection/cancel/save/receipt, configured queue vs executor and live active count, cross-process propagation, concurrent resize, transfer coverage, observer/lifecycle and Android/Compose/localization/accessibility/device parity OPEN. Do not silently resolve default 2 vs 3 or 1..8 vs 1..5. If useful and distinct, 282 may test isolated pure JVM display-only supplied channels for list projection, dialog draft, persisted observation, queue desired, pool bound and active count; no inferred save/apply success from equality, keep missing/defaulted/invalid/unknown distinct and reject foreign owner/generation/stale revisions. No owner action, integration or original behavior replacement. Otherwise inspect matrix/history for independent safe boundary or stop explicitly. No replay 265–281, dock/Cast/backup/font233/subtitle236/Appearance239 or Search/Home IME. No actual config/preferences/files/markers/logs/scans/cleanup/account/DB/SQL, owner/init/query/hydrate/dispatch/download list or engine/Room/queue/MKV change, app network, permissions, restart or Compose activation. Player Android BLOCKED: no repeat46356064835/46356379596, TCG, permission change, rebuild/resign, remote ADB or user phone; only artifact15349673345 and handoff260 on genuinely available authorized already booted disposable local API35 x86_64 emulator with SDK35.0.0. Appearance ordinary signing admission and runtime OPEN; no bypass or repeat static46349901961/fixture46344901709 or Guest Seek. Cast mapping/observer/Compose/remote lifecycle/device and language owner/dock localization runtime OPEN. Fixed staged candidate15311175135 from c88acc8b3a17bdc03c4131c637b58afb4d7967da; failures46347986403/46348272031/46356064835/46356379596 retained; legacy retained; no release, default activation, external entry, signing or physical ARM64 claim.

### Pinned source manifest
All paths relative to Cinemana_PATCH252_Project/app/. Entry and fixed candidate source trees matched; lexical reads checked returned SHA against exact manifest.

| Path | Git blob SHA |
|---|---|
| `res/layout/fragment_settings_list.xml` | 59fc541eeae7775f1b4f7cbded02d49f47190181 |
| `res/layout-v22/fragment_settings_list.xml` | ef62c5d160acb245456dc2ee2370fedc5d2a368f |
| `res/values/strings.xml` | 2a60c8da7d8e1f3de9fe5704170ca8365ea362c7 |
| `res/values-ar/strings.xml` | 6d0b5f112c5547dbcc2450683dba6d663b329c55 |
| `smali/com/shabakaty/downloader/b34.smali` | 96834c96db530e3209097ccad114625d914d0fee |
| `smali_classes6/com/shabakaty/cinemana/ca1/Ui7.smali` | 2cb3f3dc79d41cf966c9f556431fb2ff407cfd5c |
| `smali_classes6/com/shabakaty/cinemana/ca1/Ui7$$ExternalSyntheticLambda6.smali` | 9e10a9f7020ed48fa1c941881f89a09e5f92ee65 |
| `smali_classes6/com/shabakaty/cinemana/ca1/LegacyDialogs144.smali` | 08267cf5b43d36395a5a8351f041ebdb6879a129 |
| `smali_classes6/com/shabakaty/cinemana/ca1/LegacyDialogs144$1.smali` | 55c30c0589fdbe1cd5340ac892ac460d3ee3a65d |
| `smali_classes6/com/shabakaty/cinemana/ca1/LegacyDialogs144$2.smali` | a6963a77a0611a25b8d101511bf51bcef7ed2326 |
| `smali_classes5/com/shabakaty/downloader/CnmDownloadQueue.smali` | c12ebf3c123fbd9a94ac4b524a2e33bdacbd5eb0 |
| `smali/com/liulishuo/filedownloader/FileDownloader.smali` | 5c14c0374ff9eebf3f11d35995827284a2678576 |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceProxy.smali` | 1690bec17a8787a92f4133e42f44a1f20a77e6af |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceSharedTransmit.smali` | 245a33123bcb45801c2478196b653942c741a93c |
| `smali/com/liulishuo/filedownloader/FileDownloadServiceUIGuard.smali` | 679e8a4058945683b01d889da281daf644f0b88b |
| `smali/com/liulishuo/filedownloader/util/DownloadServiceNotConnectedHelper.smali` | fceb5626098041dafcdd8ab45f70ce5544263a3a |
| `smali/com/liulishuo/filedownloader/services/FDServiceSharedHandler.smali` | b8d9254a0d0ef2454b5611b11bf3e6f961248e5d |
| `smali/com/liulishuo/filedownloader/services/FDServiceSeparateHandler.smali` | 339c942a5b748b53098cd915812c72838ed5807e |
| `smali/com/liulishuo/filedownloader/i/IFileDownloadIPCService$Stub$Proxy.smali` | b35dfbd61a9f803a2edd6dbc7711f2d71bdb506e |
| `smali/com/liulishuo/filedownloader/i/IFileDownloadIPCService$Stub.smali` | 08cfe3227470496a4c84dfb8a3958f074ae3e92a |
| `smali/com/liulishuo/filedownloader/services/FileDownloadManager.smali` | f0cf33095844e37b5bba7f1c5c0b5ad107304670 |
| `smali_classes3/com/liulishuo/filedownloader/services/FileDownloadThreadPool.smali` | b2ccd686a8621fc83f13e19086c1c0016a5d5a00 |
| `smali_classes6/com/shabakaty/cinemana/ca1/Network120.smali` | 74348e6b4666ea283ad2341588a1b792b6fd6999 |
| `smali_classes6/com/shabakaty/cinemana/ca1/Network120$PriorityPool.smali` | 206332c5b6efb1c4a1d9bea1a69c4bd3702d3784 |
| `smali_classes6/com/shabakaty/cinemana/ca1/Enhancements.smali` | 4e0687bdbfccbda1aef1740a387f5e255be32e84 |
| `AndroidManifest.xml` | c5b5cd23a99b8f00b943089aebed64f35735f2f9 |

### Completed lexical batches

| Batch | Distinct files in batch | Witnesses | Anchors | Deletion negatives | Absence scopes | Absent literals |
|---|---:|---:|---:|---:|---:|---:|
| UI/dialog | 5 | 14 | 99 | 14 | 7 | 20 |
| queue/routing | 6 | 11 | 60 | 11 | 3 | 8 |
| IPC/pool | 10 | 12 | 79 | 12 | 0 | 0 |
| resources/entry | 6 | 6 | 14 | 6 | 0 | 0 |
| Total (Ui7 shared) | 26 | 43 | 252 | 43 | 10 | 28 |

All completed batches returned empty failure arrays. Ordered substring witnesses were scoped to unique method body or listed resource file. Negative removes every occurrence of first anchor from the in-memory scope and requires ordered witness failure. Absence checks assert literal absence and sanity-check insertion. These do not prove semantic absence or exhaustive call graph.

| Batch | Witness | Anchors |
|---|---|---:|
| UI/dialog | Ui7.settings | 6 |
| UI/dialog | Ui7.lambda$settings$0 | 1 |
| UI/dialog | Ui7.limitDialog | 1 |
| UI/dialog | Ui7.limit | 11 |
| UI/dialog | Ui7.updateLimit | 5 |
| UI/dialog | Ui7.lambda$limitDialog$1 | 10 |
| UI/dialog | Ui7.engineLimit | 5 |
| UI/dialog | Ui7.init | 7 |
| UI/dialog | Ui7 lambda6.onClick | 2 |
| UI/dialog | LegacyDialogs144.showDownloadLimit | 22 |
| UI/dialog | LegacyDialogs144.access$000 | 2 |
| UI/dialog | LegacyDialogs144.applyParallel | 10 |
| UI/dialog | LegacyDialogs144$1.onClick | 4 |
| UI/dialog | LegacyDialogs144$2.onClick | 13 |
| queue/routing | CnmDownloadQueue.clinit | 2 |
| queue/routing | CnmDownloadQueue.getMaxParallel | 3 |
| queue/routing | CnmDownloadQueue.init | 5 |
| queue/routing | CnmDownloadQueue.setMaxParallel | 13 |
| queue/routing | CnmDownloadQueue.enqueue | 5 |
| queue/routing | FileDownloader.setMaxNetworkThreadCount | 4 |
| queue/routing | FileDownloadServiceProxy constructor | 6 |
| queue/routing | FileDownloadServiceProxy.setMaxNetworkThreadCount | 3 |
| queue/routing | FileDownloadServiceSharedTransmit.setMaxNetworkThreadCount | 7 |
| queue/routing | FileDownloadServiceUIGuard.setMaxNetworkThreadCount | 9 |
| queue/routing | DownloadServiceNotConnectedHelper.setMaxNetworkThreadCount | 3 |
| IPC/pool | FDServiceSharedHandler.setMaxNetworkThreadCount | 3 |
| IPC/pool | FDServiceSeparateHandler.setMaxNetworkThreadCount | 3 |
| IPC/pool | IFileDownloadIPCService$Stub$Proxy.setMaxNetworkThreadCount | 10 |
| IPC/pool | IFileDownloadIPCService$Stub.onTransact | 6 |
| IPC/pool | FileDownloadManager.setMaxNetworkThreadCount | 6 |
| IPC/pool | FileDownloadThreadPool constructor | 6 |
| IPC/pool | FileDownloadThreadPool.setMaxNetworkThreadCount | 3 |
| IPC/pool | Network120.create | 5 |
| IPC/pool | Network120$PriorityPool constructor | 5 |
| IPC/pool | Ui7.resize | 19 |
| IPC/pool | Ui7.resizePool | 7 |
| IPC/pool | Enhancements.put | 6 |
| resources/entry | layout | 4 |
| resources/entry | layout-v22 | 4 |
| resources/entry | EN resource | 1 |
| resources/entry | AR resource | 1 |
| resources/entry | b34.onViewCreated | 1 |
| resources/entry | manifest | 3 |

Absence scopes: Ui7.limit (3), updateLimit (3), limitDialog (2), LegacyDialogs144.showDownloadLimit (2), applyParallel (2), LegacyDialogs144$1.onClick (3), $2.onClick (5), CnmDownloadQueue.getMaxParallel (3), setMaxParallel (3), DownloadServiceNotConnectedHelper.setMaxNetworkThreadCount (2).

```text
matching_blobs=26
ordered_witnesses=43
ordered_anchors=252
first_anchor_removal_negatives=43
absence_scopes=10
absent_literals=28
insertion_sanity_checks=28
failed_checks=0
```

QA branch unchanged. No APK/JAR/classes/CI/Android/owner actions. Native-Compose documentation only.
