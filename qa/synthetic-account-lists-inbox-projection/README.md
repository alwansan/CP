# Synthetic account lists and inbox display contract (266)

Standalone Kotlin/JVM only. No app linkage, Android, Compose, API, database, account, notification, permission, network, persistence or original-owner invocation. The fixture supplies every owner, scope, generation, page, row key (if present), total and continuation. No synthesized row key: anonymous rows remain anonymous, equal titles do not imply duplicate identities. RowKey is an opaque reference in this artificial model, not an original DTO or OS notification identifier.

One ledger per supplied owner, single construction thread, strictly increasing generation across scopes. Only the exact current generation and expected zero-based page are accepted. A page with conflicting known total, count exceeding total, repeated supplied key or wrong scope is rejected without changing accepted state. Missing keys cannot be deduplicated across otherwise valid pages. No assertion of actual snapshot consistency. Explicit MORE allows the next observation; END and UNKNOWN do not. No fetch command is emitted. Hide discards only synthetic display state, not owner state, and requires a newer supplied generation for reentry. Initial errors and unavailable are distinct from empty; later failure retains previous rows and total as partial, and stops accepting pages until a newer generation. VISIBLE_EMPTY means no visible rows, not an empty entire inbox; END is supplied, not inferred from counts. Total is optional, not unread or delivery; read, unread, delivery always UNKNOWN. Contradictory totals within the proposed generation are rejected; this is a proposed conservative contract, not proof that the original API supplies coherent pages or any of these tokens. Original inbox q is a limited snapshot, not a proven paged API. No implicit retry, cancellation, receipt or action.

Reproduce from this directory using the local compiler:
```sh
kotlinc ListProjection.kt ListProjectionTest.kt -include-runtime -d /tmp/cp-account-lists-266.jar
java -jar /tmp/cp-account-lists-266.jar
git hash-object ListProjection.kt ListProjectionTest.kt receipt.txt
sha256sum ListProjection.kt ListProjectionTest.kt receipt.txt
```

Tested with kotlinc-jvm 1.9.0 / OpenJDK 21.0.12.1. See receipt.txt for actual stdout. Ten cases, 1461 assertions, including 30 scope/failure/prior-page combinations, 45 scope/continuation/count combinations, 100 repeated display reads and four rejected foreign-thread operations. Count is executed assertions, not exhaustive interleavings. Page-index overflow guard is code-level only; no billion-page test. Actual original owner identity/counter/metadata/callback mapping, Android/Compose, real concurrency and device parity remain open. No jar or workflow added.
