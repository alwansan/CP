# Synthetic clear-search-history display receipt (272)

QA-only pure Kotlin/JVM reducer. Session 271 source audit remains closed; this is not the original owner, a replacement DAO, a command producer or a Compose/Android test. Every event, owner string, ticket, provenance and snapshot is supplied by the fixture. There is no history payload or actual deletion.

- Local intent and explicit confirmation are separate; the count is a diagnostic of accepted confirmations only, never an invocation count.
- Job termination, legacy success text, hidden/dismissed dialog, empty/nonempty/unknown/unavailable observation do not constitute success.
- Matching supplied owner + ticket + supplied-owner provenance is required; this provenance is a fixture label, not authentication. The first definitive committed/failed/cancelled result wins. Unavailable is unresolved, blocks new intent, and allows a matching later definitive result.
- Hide dismisses only unconfirmed intent, never cancels or repeats a confirmed request. Matching late results survive in the same in-memory ledger and can be displayed on re-entry. No persistence/recreation or actual lifecycle proof.
- Independent supplied observation generation; stale/wrong-owner observations rejected. No inference of affected rows, scope, commit or current data from a snapshot. No guarantee of real owner sequencing or exactly-once execution.

Run locally, from this directory (Kotlin 1.9.0 / JDK 21.0.12.1 used):
```sh
kotlinc ClearReceipt.kt ClearReceiptTest.kt -include-runtime -d /tmp/cp-clear-receipt.jar
java -jar /tmp/cp-clear-receipt.jar
```

Final stdout in receipt.txt: 9 cases, 794 assertions; 96 receipt combinations, 48 hint/observation orders and 12 definitive-first terminal/late-result pairs. Initial 8-case variant passed but permitted a fresh intent after unavailable; tightened before publication and recompiled. Only final version is evidence. No CI/Android runtime, app, original owner, SQL, DB, user data, network, permissions, APK or release. Actual provenance mapping, cancellation, refresh, concurrency, Compose/accessibility and physical device parity remain open. No workflow added.
