# CP-DL 278 — synthetic Auto Clear Cache display only

This is a sequential, in-memory, independent four-channel observation fixture, not the original owner or scheduler and not an Android or Compose integration. Preference, schedule, execution and receipt are supplied separately. Each channel has its own strictly increasing revision within the fixed scope/generation. Missing and unavailable are distinct from a known disabled or not-registered state. No inferred cancellation, scheduling, cleanup success or default policy. A supplied receipt with an opaque operation token is projected only when the execution token matches; otherwise UNBOUND is display-only. Arrival order does not imply outcome. The fixture relies on the supplier to use non-reused operation tokens in a scope/generation and revisions that are monotone per channel; it does not authenticate tokens, reconcile contradictory simultaneous observations, retain receipt history, or establish real owner semantics.

Hide suppresses the frame without discarding latest accepted observations. Newer supplied observations may arrive while hidden; returning does not query, schedule or execute anything. Simulated binding callbacks ignore both boolean values. No write, scheduler, logging, file, cleanup, recovery, export or collection port. No actual marker, preferences, files, sizes, policy thresholds, logs or user data. No threading, process restoration, original runtime, lifecycle integration, device or accessibility claim.

Reproduce locally in a disposable working directory (JDK 21.0.12.1 used):
```sh
javac --release 17 -d classes AutoCacheDisplay.java AutoCacheDisplayTest.java
java -cp classes AutoCacheDisplayTest
jdeps -summary classes
javap -classpath classes -p -c AutoCacheDisplay
```
Final stdout is committed separately. jdeps reported classes -> java.base. Reviewed model bytecode: admit methods only check supplied scope/revision and update the corresponding in-memory field; show/hide only write visibility; render only reads synthetic records and creates a frame; onBindingChanged delegates to render. Initial test pass was expanded with hidden-channel stale rejection, independent expected matrix and future-receipt scenario, then recompiled and executed. Counts are repeated synthetic assertions, not real scheduling or cleanup operations. No compiled artifacts committed.
