# Synthetic download speed display contract — session 280

Pure sequential JVM fixture, separate from the original app. Session 279 remains a pinned source audit, not a runtime baseline. Four independently supplied channels (DISPLAYED, DRAFT, PERSISTED, EFFECTIVE) share only an exact synthetic owner scope/generation; positive revisions increase independently within each channel. No automatic propagation, edit, persistence or application; equality is not an acknowledgement. Effective means only a supplied limit observation, not measured throughput. Initial revision 0 is UNKNOWN. Known integer 0 is Unlimited; 1..100 represent 0.1..10.0 decimal MB/s. UNKNOWN/MISSING/UNAVAILABLE/INVALID are distinct, no fallback or clamping. English labels are test literals, not Android localization. Hidden render is null; only separately supplied newer observations update slots while hidden. A new generation needs a new instance, and begins unknown. No implicit authentication, global process identity, observer or concurrent safety; supplier must establish scope and generation and monotonic revisions. Simulated binding callbacks ignore both arguments, including fromUser. No setting or actual user/owner/configuration/file/network/Android/engine port.

## Reproduce (JDK 17+)

Run from this fixture directory, compiling outside the repository:

    out=$(mktemp -d)
    javac --release 17 -Xlint:all -Werror -d "$out" SpeedDisplay.java SpeedDisplayTest.java
    java -Xmx256m -cp "$out" SpeedDisplayTest
    jdeps -summary "$out"
    javap -p -c -classpath "$out" SpeedDisplay
    rm -r "$out"

Local run OpenJDK 21.0.12.1, release 17, PASS. Initial test compilation had an unqualified Objects.equals resolution error; fixed by qualifying both calls before final compilation. Grid: 9 representative states per channel (4 non-known and 0,1,9,10,100), all 24 arrival orders, initial and intermediate frames verified; separate full 0..100 and four invalid integers per channel. Same-value revisions, foreign scope, old/future generation, stale/same revisions, hidden rejection, independent new generation, and invalid constructor inputs checked. See stdout.txt. Counts are repeated synthetic assertions, not runtime events. jdeps: java.base only; inspected javap model showed one in-memory slot write per accepted observation and bindingCallback delegates only to render.

Not an original adapter, Android lifecycle, real setting write/readback, effective limit, aggregate scope, fairness, localization, accessibility or Compose/device parity. No APK/JAR/classes, workflow, build, signing or release changes.
