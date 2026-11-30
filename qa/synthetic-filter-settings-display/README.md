# 274 — synthetic Filter Settings display-only JVM contract

Isolated QA, not app code. All option IDs, owner and scope tokens are arbitrary fixture values, not original filter values or account IDs. The approval boolean is a supplied synthetic marker, not authentication. A single generic option-list projection is modeled; no original layout, multiple-control wiring, policy, enforcement, persistence, lifecycle or Android/Compose parity is established.

An approved matching synthetic context advances a globally increasing epoch; a matching approved snapshot advances its generation within that context. New context clears the old projection. Late, equal-generation, foreign-context, unapproved and duplicate-ID snapshots are rejected. Hidden options never occur in output rows or selected IDs; a supplied known selection without a visible and available matching option is projected as unavailable, not replaced by a guess. Missing and unavailable remain distinct. The screen can hide and accept a newer snapshot while hidden; reentry projects the latest accepted state. No mutation port exists; simulated binding callbacks are inert. This is a sequential in-memory model, not a concurrency, authentication or framework callback test.

Reproduce in a clean copy of this directory with JDK 17 or newer:
```sh
out=$(mktemp -d)
javac --release 17 -Xlint:all -Werror -d "$out" FilterDisplay.java FilterDisplayTest.java
java -cp "$out" FilterDisplayTest
rm -rf "$out"
```
Local execution: OpenJDK 21.0.12.1, stdout.txt is captured output. 4 cases / 1817 assertions / 80 visibility-availability-state combinations / 11 rejected snapshots / 561 ignored simulated callbacks. No Android, CI, original owner, policy/setting mutation, DB, accounts, network, app build or signing. No route promotion or release.
