# Synthetic notification DTO admission — session 268

Independent of the 266 paging contract; based on the limits documented by source audit 267. Pure Kotlin/JVM supplied synthetic pre- and post-conversion snapshots. Does not execute or import the original mapper, legacy equality, owner, Android, Compose, API, storage, account, network or notification actions.

* Missing vs explicit null vs present are preserved for parent/list/counter on both sides. Unavailable/unknown never become observed-empty solely from mapped defaults.
* OBSERVED_EMPTY means only this supplied observed list, not the whole inbox. OBSERVED_ROWS requires both lists present with equal positive length; equal length proves only shape, not mapping, order correspondence, owner or identity. Inconsistent shape fails closed; no stale fallback. Retain duplicate rows and do not create keys.
* Counter text remains exact raw/post evidence; compare text only, never parse or infer unread/read/delivery/total/next-page. Counter provenance and shape state are independent.
* Caller-supplied pairs compare five synthetic display fields independently of a synthetic six-field legacy comparison witness. Neither equality nor change proves same/different notification identity. No revision ID, stable key, paging, action, or real refresh/rebind claim.
* Immutable snapshot copies for supplied lists; no concurrent-mutation guarantee, actual DTO completeness or actual data binding proof.

Reproduce in a disposable JVM environment:
```sh
kotlinc DtoAdmission.kt DtoAdmissionTest.kt -include-runtime -d /tmp/cp-dto-268.jar
java -jar /tmp/cp-dto-268.jar
sha256sum DtoAdmission.kt DtoAdmissionTest.kt receipt.txt
```
Executed locally with kotlinc-jvm 1.9.0 / OpenJDK 21.0.12.1. See receipt.txt (8 cases, 742 assertions). Source, tests and actual stdout SHA256:
- DtoAdmission.kt: 75db63501a593711939f94a55bc64078c313e4e1f0c8f35df0c200b871d324d4
- DtoAdmissionTest.kt: b9210ce2132b0bbd351849337ebc559d5048652b229b8132c37967480ab9b935
- receipt.txt: f2d037fff193b871589c8e38e3ef543a0fec94946d83ce9c59c9a1520c99a8ae

No APK, JAR, workflow or production source is added.
