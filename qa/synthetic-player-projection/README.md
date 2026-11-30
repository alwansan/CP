# Player projection — isolated synthetic JVM contract (257)

No Android dependency, media, real player instance, production data/model, callback/action API, credential, network, permission change, signature, installation or emulator. Do not confuse this with actual rendering or player parity. Source audit 256 remains the boundary reference. This harness provides its own scalar owner/episode/epoch and legacy identity; it does not acquire identities from the original Activity. The caller supplies ordered lifecycle events on one owning thread.

Contract: initial and resumed host stays legacy. A reference-identity lease, exact owner/episode/epoch, strictly increasing sample sequence, valid immutable sample and explicit surface-ready witness are required before a synthetic overlay state is returned. Wrong/expired token, wrong host, duplicate or older sequence cannot change the visible state. A malformed newer current sample invalidates the lease and returns the same synthetic legacy identity. Pause, explicit close, host replacement and destroy clear projection state. Resume requires an explicit new lease and ready+sample; no automatic mounting. Unknown fields remain null. Speed range 250..4000 milli, bounded duration and READY-only playing flag are synthetic validation policy, not proven original player semantics. Thread confinement is checked; the model contains no action dispatch. This is a state machine, not actual View/Compose disposal, surface ownership, observer registration or UI thread integration.

Reproduce with the existing Kotlin JVM compiler:
```sh
out="$(mktemp -d)"
kotlinc PlayerProjection.kt PlayerProjectionTest.kt -include-runtime -d "$out/projection-tests.jar"
java -jar "$out/projection-tests.jar"
rm -rf "$out"
```

Actual local execution: kotlinc-jvm 1.9.0, JRE 21.0.12.1, 9 named cases, 198 assertions passed. See exact stdout test-receipt.txt. Git blobs match the locally tested source and receipt: model 7f388a2d0a228c01eddd0100fcd769678ef60248, test 118e2e991930949391b7860d59b519d080f23b52, receipt 2b60aee36a650b5363d1f62fe2aace46d6e02170. No jar uploaded. No workflow triggered.

Next: distinct isolated Android display-only host fixture consuming this contract, if safe and feasible, with real UI staging/rollback/late callback/legacy identity and accessibility evidence, no real player instance or playback actions. No original host integration or default activation. Actual player/owned media/device route and Appearance normally signed derivative admission remain open; do not replay closed gates.
