# CP-DL session 268 — synthetic notification DTO admission
## جلسة 268 — عقد قبول DTO اصطناعي للعرض فقط (2026-11-30)
- Entry Native-Compose 89f6ab70d7bb13ac5a9a38dcb6c4a250b95e488a, QA 7110f191187ed5bf68b1557d6f79e247062b80e9 matched live; all five active Actions statuses zero at entry and before QA ref update and documentation preparation. Read pinned restoration, plan, sources, 265–267 evidence summaries and route matrix; distinct DTO admission gate, not paging266 or original source audit replay. Local kotlinc-jvm1.9.0/OpenJDK21.0.12.1; adb/emulator/sdkmanager absent, Android SDK variables empty, /dev/kvm absent. No Android attempt.
- [QA 9ac4b80a1e49e71087ac0fa454f6eb0e4311ec6e](https://github.com/alwansan/CP/commit/9ac4b80a1e49e71087ac0fa454f6eb0e4311ec6e), direct parent 7110f191187ed5bf68b1557d6f79e247062b80e9, exactly four additions in [isolated fixture directory](https://github.com/alwansan/CP/tree/9ac4b80a1e49e71087ac0fa454f6eb0e4311ec6e/qa/synthetic-notification-dto-admission), no previous files/workflow modified. Git blobs for exact tested model/test/stdout match local git hash-object. Ref fast-forward with expected head, verified live; zero Actions runs on new QA SHA at check. No new APK/JAR committed. Actual local JVM stdout CP_NOTIFICATION_DTO_ADMISSION_JVM_PASS cases=8 assertions=742 runtime=JVM source=synthetic actions=none.
- Source and mapped snapshots preserved separately with missing/null/present fields for parent, rows and counter. Unavailable remains unavailable; unknown/null/missing do not become observed empty just because mapped defaults are empty. Confirmed empty means only this supplied observation, not whole inbox. Nonempty admitted only when both lists present and equal positive length; mismatch inconsistent, missing output unknown, no stale fallback; equal shape does NOT prove real mapping, correspondence or ordering. Input lists copied and unmodifiable. Duplicates retained; no synthetic stable notification key or inferred identity.
- Raw counter remains verbatim text, compared only with explicitly supplied mapped text (UNPROVEN/PRESERVED/DIFFERENT). No parse, total, unread, read, delivery, receipt or continuation inference; counter does not determine display state. Compare caller-supplied pairs' five synthetic display fields independently of a six-field synthetic legacy witness; either equality or change leaves notification identity UNPROVEN. Not original equality, runtime regression or rebinding proof. No actual DTO mapping, whole inbox completeness, generation, identity, concurrency, renderer or integration proof. No paging ledger or owner operations.
- No original mapper/API/account/query/hydrate/scan/clear/dispatch/list/subscription actions, original data/DB/preferences/files, app network, permission, Android, Compose, app code/APK/signing/release/engine/Room/queue/MKV/legacy change. Prior failures retained; staged candidate fixed. Player Android remains blocked; Appearance ordinary admission/original runtime and real account/notification parity remain open.
- NEXT 268 synthetic-only DTO admission CLOSED within exact tested Kotlin/JVM fixture scope (8 cases/742 assertions); 267 pinned downstream source audit, 266 synthetic paging, 265 source ownership remain CLOSED in their distinct scopes. No replay 268/267/266/265/263/264/261/262/257 or closed nested navigation46266210090. Original owner and raw/mapped provenance carrier, actual mapping correspondence and completeness, authentic inbox identity and counter semantics, receipt/delivery/read, real refresh/content rebinding, original runtime, Android/Compose/device parity OPEN. If no authorized Android runtime, consult current matrix and prior evidence; choose only a genuinely distinct unclosed source-only boundary, or stop with explicit blocker if no safe independent work remains. No original mapper/API/query/hydrate/account/init/scan/dispatch/cancel/clear/list/subscription mutation, user files/DB/preferences/data/permissions/network or Android invocation. Player Android BLOCKED: no repeat46356064835/46356379596, force TCG, change permissions, rebuild/resign, remote ADB or phone; only exact artifact15349673345 + handoff260 on genuinely available authorized already booted disposable local API35 x86_64 emulator with SDK35.0.0. Appearance ordinary signing admission and original runtime OPEN, no bypass or repeat static46349901961/fixture46344901709/Appearance239/subtitle236/font233 or blocked Search/Home IME/Guest Seek. Cast mapping/observer/Compose/remote lifecycle/device OPEN; no name/hashCode identity or remote session closure by hiding display. Fixed candidate15311175135, failures46347986403/46348272031/46356064835/46356379596 retained; engine/Room/queue/MKV/legacy retained; no release/default activation/new permission/external entry/signing, production data/network or physical ARM64 claim.

## Reproducible evidence
See [QA fixture](https://github.com/alwansan/CP/tree/9ac4b80a1e49e71087ac0fa454f6eb0e4311ec6e/qa/synthetic-notification-dto-admission) and [exact stdout](https://github.com/alwansan/CP/blob/9ac4b80a1e49e71087ac0fa454f6eb0e4311ec6e/qa/synthetic-notification-dto-admission/receipt.txt).

Actual local commands in disposable /tmp/cp-dto-268:
```sh
kotlinc DtoAdmission.kt DtoAdmissionTest.kt -include-runtime -d /tmp/cp-dto-268.jar
java -jar /tmp/cp-dto-268.jar
sha256sum DtoAdmission.kt DtoAdmissionTest.kt receipt.txt
git hash-object DtoAdmission.kt DtoAdmissionTest.kt receipt.txt
```

```text
PASS source_provenance_matrix
PASS known_shape_matrix
PASS lossy_defaults_distinguished
PASS raw_counter_matrix
PASS duplicate_rows_not_identity
PASS content_changes_independent_of_legacy
PASS no_stale_or_cross_observation_fallback
PASS snapshot_isolation
CP_NOTIFICATION_DTO_ADMISSION_JVM_PASS cases=8 assertions=742 runtime=JVM source=synthetic actions=none
```

| File | Git blob | SHA256 of local tested bytes |
|---|---|---|
| DtoAdmission.kt | b3dd4f9ca7932c01adc3a02279cfa50422902cf7 | 75db63501a593711939f94a55bc64078c313e4e1f0c8f35df0c200b871d324d4 |
| DtoAdmissionTest.kt | 48d51bda2d1ac0c739ee88b41f094a3e3caa1bf4 | b9210ce2132b0bbd351849337ebc559d5048652b229b8132c37967480ab9b935 |
| receipt.txt | 60d45cba4ff8cc66a7a8598a1e28b5669c3dc9cb | f2d037fff193b871589c8e38e3ef543a0fec94946d83ce9c59c9a1520c99a8ae |
| README.md | f18d938ab7f1107d620e425125b3064a9509ff98 | documentation, not executable |

## Cases and limitations
1. 36 source/converted combinations: unavailable, unknown, missing or null parent/list; mapped missing/null/empty/populated cannot establish source.
2. Nine known list-shape combinations plus 12 missing/null mapped cases; confirmed observed empty only with explicit matching empty. Same size is a synthetic admission policy, not row identity or actual mapping proof.
3. Identical mapped defaults with distinct pre-conversion states remain distinguishable.
4. 100 raw/post counter-field pairs including missing/null, empty, zero, whitespace, negative, malformed, oversized and Arabic-digit text; exact provenance preserved, no numeric inference.
5. Duplicate synthetic rows retained; media number/root/list ID are not inbox keys.
6. Title, season, episode, date, thumbnail changes (including null/empty title) tested in both directions while six-field legacy witness remains equal; independent legacy-only changes, both changed and both equal tested. Pair association is not established.
7. Separate observations have no stale fallback.
8. Mutation of original supplied lists after admission and attempted mutation of copied lists cannot alter evidence/display. No concurrent mutation or Android/JVM interop adversarial proof.

No external dependency, original mapper invocation, real account/data, APK build or CI runtime. Policy choices are intentionally conservative and proposed only for supplied synthetic observation, not a production implementation. Actual provenance supply and mapping correctness remain open.
