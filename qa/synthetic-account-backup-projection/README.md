# Synthetic account backup display ledger — checkpoint 264

Source audit 263 is closed at Native-Compose 429aa5b84bbaa9acd6603d1a544c39c333f8e854. This isolated Kotlin/JVM contract uses only synthetic in-memory owner observations and explicit gesture receipts. No actual app, Compose renderer, Android, SAF, picker, file/URI/path, account, permission, data store, persistence, network, or action dispatcher is invoked. Do not wire this fixture into production.

Owner, attempt and active view lease use object-reference identity; monotonic view revisions, attempt ordinals and owner sequences never wrap. A new owner instance is a separate ledger; no process-death recovery is modeled. Readiness is an independent owner fact scoped to the exact attempt (null only before the first). It does not prove cleanup or rollback. Close/replacement invalidates UI leases only. Owner observations may continue while hidden, with no implicit cancellation or retry. Fresh invalid current reports retain the last known phase and mark it unverified, and require independently supplied readiness before another explicit intent. Foreign, stale and terminal events cannot overwrite the result. Counter exhaustion disables new attempts.

The synthetic policy distinguishes folder export from an explicit alternate document intent, requires explicit import confirmation before picker-open observation, distinguishes selection, validation, commit uncertainty, committed and projection reported/incomplete. It does not assume a real owner exposes these phases, cancellation leaves files unchanged, export failure rolls back preparation, or projection reports prove all data/notification effects. The graph is a proposed conservative display contract, not an original behavior mapping or exhaustive real race test. No source audit replay.

Reproduction in a disposable directory with Kotlin 1.9+ and JVM:
    kotlinc BackupProjection.kt BackupProjectionTest.kt -include-runtime -d /tmp/cp-account-projection-264.jar
    java -jar /tmp/cp-account-projection-264.jar

Actual local Kotlin 1.9.0 / OpenJDK 21.0.12.1: final run 10 cases, 9167 checks, 912 declared phase pairs, all pass; see receipt.txt. An earlier development run passed 9154 checks; readiness was then scoped to the attempt, and counter exhaustion and fake leases were strengthened, then recompiled/retested. No JAR committed. Source SHA256:
- BackupProjection.kt 30871173e44c1f66700ba75a19485c291d52796150c73669537f7da1dbd1a8c7
- BackupProjectionTest.kt 304dc23fc8e046d20f70e267c7f56f0965f9d0ce95f6d02c0302f2d5fca9c222
- receipt.txt d96a1ba923cbae0900b366197a3db5c52fb91148b1a1819d2afc75215fe75e44

Actual Android/Compose and original owner mapping, lifecycle, concurrency, SAF, persistence, projections, notification/network and device parity remain open. Candidate15311175135 unchanged; player Android handoff260 remains blocked, Appearance ordinary signing admission open, Cast source261/JVM262 closed only within their scope.
