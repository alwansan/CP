# CP-DL 276 — synthetic Diagnostic Logs display contract only

Isolated sequential Java/JVM fixture. No Android dependency, original owner, logger, initialization, recovery, storage, persistence, network, log collection/export or cleanup port. No actual settings, marker, preference, log or user file access. State labels are synthetic display observations, not policy or authentic receipts. Recording and cleanup are independent. MISSING differs from UNAVAILABLE. The caller supplies the expected synthetic scope/generation; an instance accepts only exactly matching scope and a strictly newer revision. A new instance has no inherited state. Hidden frames are null; a valid supplied snapshot can be admitted while hidden. Returning shows the latest admitted snapshot, not a refresh request. Binding callbacks ignore both boolean values. No user action/intent is implemented.

Reproduce in a disposable working directory with JDK 21:
```sh
javac -d classes DiagnosticDisplay.java DiagnosticDisplayTest.java
java -cp classes DiagnosticDisplayTest
javap -classpath classes -p -c DiagnosticDisplay
```
Actual stdout in stdout.txt from OpenJDK 21.0.12.1. Initial compilation failed due to unqualified equals colliding with Object.equals; corrected to java.util.Objects.equals and compiled/executed final sources successfully. Reviewed javap output of model: render constructs only the supplied display frame (or null/missing frame); onBindingChanged delegates to render; show/hide only set the in-memory visibility field; admit only updates accepted snapshot. No production or Android/Compose equivalence, actual logging state, cleanup success, cancellation, concurrency, process restoration, accessibility or device claim. No APK/JAR/class files committed.
