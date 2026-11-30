# CP-DL session 279 — Download Speed settings presentation/owner/application source boundary

## جلسة 279 — حدود ملكية إعداد سرعة التنزيل وعرضه وتطبيقه (2026-11-30)
- Entry Native-Compose 45347a4d6d3c930f2d7aee9eee9bd793cf60e45e, isolated QA 40efd47f187f57a86e94781e7f229eb685c6c972 matched live; all five active Actions statuses zero repo-wide at entry and pre-documentation check. Read current restore/STATE via exact blobs, execution plan, sources, route matrix and sessions277/278. Bounded historical line search in STATE/plan/matrix/MEMORY for SpeedSettings120, ca1_speed120, download-speed120.cfg, Speed120, speed limit, سرعة التحميل, سرعة التنزيل found zero matching lines; speed-setting mentions in STATE/plan/matrix refer to the proposed next boundary, not earlier closure. Matrix settings row includes speed/count and prior read-only original SettingsActivity route, not a speed-owner proof. Not exhaustive historical absence. No replay 265–278. Local adb/emulator/sdkmanager absent, SDK variables empty, /dev/kvm absent; no Android attempt.
- Source-only lexical audit PASS: 18 matching blobs in non-truncated entry/candidate recursive trees (24155/24023 entries). 30 ordered witnesses/155 anchors/30 first-anchor-removal negatives/7 scoped absences/20 absent literals/20 insertion sanity checks, zero failures. No application code executed; not a call graph, APK/DEX, Android, configuration or transfer test.
- b34.onViewCreated -> Ui7.settings -> Settings94.settings -> SpeedSettings120.settings. Both settings layout variants tag ca1_speed120/title/seek; SeekBar max100/progress0/LTR, localized title/help describe combined downloads, not individual rows. label(0) translates Unlimited; nonzero label uses Locale.US, units/10.0 and %.1f MB/s. Valid domain from owner read/save is integer 0..100; positive step 0.1 decimal MB/s, 10.0 max. XML initial 0 and fallback cache are not authoritative actual unlimited. I18n161 has corresponding English text; no live locale/accessibility claim.
- SpeedSettings120.settings resolves configuration path, attaches Speed120 (mutates static config and lastPoll), constructs main handler and binding-local AtomicBoolean, installs listener, submits poll on owner settingsWriter; posted projection sets progress and label only if binding has not marked user progress. onProgressChanged always updates label and sets flag only for Boolean.TRUE fromUser. onStopTrackingTouch reads progress and submits asynchronous save without consulting that flag in its inspected branch. No explicit binding-generation/owner-scope check in inspected posted callback; framework delivery/rebind/accessibility and race behavior untested. Do not treat broad original binder/attach/poll as passive read-only projection. No actual user interaction or callback invoked.
- Speed120 is configuration owner: resolve uses Context.getFilesDir and single download-speed120.cfg filename, no account/download key in inspected method. poll uses process-local static config/units/lastPoll and synchronized 250ms cache window, lazily resolves FileDownloadHelper app context if absent; reads at most 32 bytes UTF-8/trim and accepts parsed integer 0..100. Missing/invalid/read failure retain units, initially zero by static default; cannot distinguish unknown or stale from an actual saved 0. save validates range, writes temp UTF-8 integer/newline, syncs and checks rename; asynchronous callback resets local lastPoll after save, logs exception and returns void, no correlated UI readback or engine receipt. Neither live file nor preference was accessed.
- Application is separate from presentation: FetchDataTask.run gets connection InputStream, passes stream, FetchDataTask owner and downloadId to Speed120.wrap; static gate shared by wrapped streams in that process, Limited.read uses gate.acquire before underlying read and refunds unused bytes. Gate.acquire polls units and multiplies by 100000 (decimal bytes/sec; 1e6 per displayed MB/s), uses pending request map keyed by downloadId and rate/next timing; zero rate has no time-budget limit but still goes through gate/check/queue. Manifest declares main and :filedownloader service variants; static gate/cache are process-local, shared file path is not proof of single cross-process gate or coherent instantaneous application. No measured throughput, fairness, effective limit, download/task coverage or cross-process behavior. No setting, engine, stream, queue, list, file or preference changed or invoked.
- QA unchanged; documentation-only Native-Compose update. No actual owner/config/preference/account/DB/SQL/file or user data access, app network, cleanup, permissions, Android, APK/build/sign/release/CI, engine/Room/queue/MKV/legacy changes or route promotion.
- NEXT 279 Download Speed settings presentation/owner/application boundary CLOSED only for exact pinned lexical source audit (18 matching blobs/30 ordered witnesses/155 anchors/30 deletion negatives/7 scoped absences/20 absent literals). Actual saved value, owner readiness/freshness, configuration visibility across processes, authorization and action delivery/readback, effective rate/aggregate scope, fairness, lifecycle and Android/Compose/accessibility/device parity OPEN. No inferred unlimited from missing/unavailable/stale state or XML default; no inferred persistence or engine application from a displayed label, drag, callback or write submission. Do not reuse Settings94.settings, Ui7.settings, SpeedSettings120.settings, Speed120.attach/poll/resolve/readConfig/save/wrap or Gate/Limited as passive Compose projection. If useful and not already covered, next may test a distinct isolated pure JVM presentation-only fixture accepting entirely supplied opaque owner scope/generation/revision, known valid unit 0..100 or missing/unavailable/invalid, separate draft and supplied persisted/effective observations, no inferred success from equal values, no port for persistence/engine or real speed changes. Otherwise inspect matrix for genuinely independent safe source-only boundary or stop explicitly. No replay 265–279, dock/Cast/backup/font233/subtitle236/Appearance239 or Search/Home IME. No actual configuration/preferences/files/markers/logs/scans/cleanup/account/DB/SQL, real setting/owner/init/query/hydrate/dispatch/download list change, engine/Room/queue/MKV, network, permissions, restart or Compose activation. Player Android BLOCKED: no repeat46356064835/46356379596, TCG, permission change, rebuild/resign, remote ADB or user phone; only artifact15349673345 and handoff260 on genuinely available authorized already booted disposable local API35 x86_64 emulator with SDK35.0.0. Appearance ordinary signing admission and actual runtime OPEN; no bypass or repeat static46349901961/fixture46344901709 or Guest Seek. Cast mapping/observer/Compose/remote lifecycle/device and language owner/dock localization runtime OPEN. Fixed staged candidate15311175135 from c88acc8b3a17bdc03c4131c637b58afb4d7967da; failures46347986403/46348272031/46356064835/46356379596 retained; legacy retained; no release, default activation, external entry, signing or physical ARM64 claim.

### Pinned source manifest
Both entry and fixed staged candidate source trees match each listed blob. Paths relative to `Cinemana_PATCH252_Project/app/`. No APK execution.

| Path | Git blob SHA |
|---|---|
| `res/layout/fragment_settings_list.xml` | `59fc541eeae7775f1b4f7cbded02d49f47190181` |
| `res/layout-v22/fragment_settings_list.xml` | `ef62c5d160acb245456dc2ee2370fedc5d2a368f` |
| `res/values/strings.xml` | `2a60c8da7d8e1f3de9fe5704170ca8365ea362c7` |
| `res/values-ar/strings.xml` | `6d0b5f112c5547dbcc2450683dba6d663b329c55` |
| `smali/com/shabakaty/downloader/b34.smali` | `96834c96db530e3209097ccad114625d914d0fee` |
| `smali_classes6/com/shabakaty/cinemana/ca1/Ui7.smali` | `2cb3f3dc79d41cf966c9f556431fb2ff407cfd5c` |
| `smali_classes6/com/shabakaty/cinemana/ca1/Settings94.smali` | `ba5d5a8278189aa153bc532e70e0af3becf3e181` |
| `smali_classes6/com/shabakaty/cinemana/ca1/SpeedSettings120.smali` | `ddf2a3362d3a8df5b7673cd9e1e5d5fd8d0ce694` |
| `smali_classes6/com/shabakaty/cinemana/ca1/Speed120.smali` | `4c9e44f099836e48cd0c4fd86e9a55a045d331cc` |
| `smali_classes6/com/shabakaty/cinemana/ca1/Speed120$Gate.smali` | `b7d96d0b5a4c49a553ba7194fb9a00ffa8627506` |
| `smali_classes6/com/shabakaty/cinemana/ca1/Speed120$Limited.smali` | `dfa874807dd754d7ea0f23080a2ab68cba7ce122` |
| `smali_classes3/com/liulishuo/filedownloader/download/FetchDataTask.smali` | `f4bba637d4a96576dc870aef27de3d30ff8614e4` |
| `AndroidManifest.xml` | `c5b5cd23a99b8f00b943089aebed64f35735f2f9` |
| `smali_classes6/com/shabakaty/cinemana/ca1/I18n161.smali` | `572f40504a3049a77611a33a1463bb2364aeea62` |
| `smali_classes6/com/shabakaty/cinemana/ca1/SpeedSettings120$$ExternalSyntheticLambda0.smali` | `27d98f70facec59bdb0665fd021003c297744828` |
| `smali_classes6/com/shabakaty/cinemana/ca1/SpeedSettings120$$ExternalSyntheticLambda1.smali` | `12a3a21a547b3c43a31b1d4a17dc030b197cafc8` |
| `smali_classes6/com/shabakaty/cinemana/ca1/SpeedSettings120$$ExternalSyntheticLambda2.smali` | `a91879df3cb1133ae97078eada377a04de1bfe90` |
| `smali_classes6/com/shabakaty/cinemana/ca1/SpeedSettings120$$ExternalSyntheticLambda3.smali` | `17f9bd1e96d859b145abb12dfe759890d50c5a24` |

### Lexical checker evidence
Ordered substring checks scoped to method bodies or named resource/class files. Negative: remove all occurrences of first anchor and require failed ordered match. Absences are exact literal checks with insertion sanity checks, not semantic absence or all-program analysis.

| Witness | Anchors |
|---|---:|
| layout | 7 |
| v22 | 7 |
| EN | 3 |
| AR | 3 |
| fragment | 1 |
| Ui7 | 1 |
| Settings94 | 3 |
| binding | 12 |
| label | 8 |
| callback | 10 |
| poll-to-main post | 4 |
| projection | 7 |
| write callback | 4 |
| lambda0 | 1 |
| lambda1 | 1 |
| lambda2 | 1 |
| lambda3 | 1 |
| static owner init | 4 |
| attach | 3 |
| poll | 15 |
| readConfig | 6 |
| resolve | 3 |
| save | 10 |
| wrap | 3 |
| FetchDataTask.run | 5 |
| Limited.read | 6 |
| Gate.acquire | 13 |
| Gate.rate | 5 |
| manifest | 4 |
| I18n | 4 |
| Total | 155 |

Absence scopes: label (3), posted projection (3), poll-to-main post (2), write callback (3), resolve (3), poll (3), Gate.acquire (3). No claims beyond scoped literals. The actual code paths were manually inspected, no source app execution.

```text
matching_blobs=18
ordered_witnesses=30
ordered_anchors=155
first_anchor_removal_negatives=30
absence_scopes=7
absent_literals=20
insertion_sanity_checks=20
failed_checks=0
```
