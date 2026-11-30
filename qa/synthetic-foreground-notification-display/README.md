# Isolated foreground-service notification display fixture (284)

Pure Java 17 sequential in-memory display contract, based on the distinction documented in [source session 283](https://github.com/alwansan/CP/blob/02d9abe757a20bd8e6cfe8abbe9afb0a73e94a07/memory/sessions/2026-11-30_cp-dl-download-foreground-notification-boundary-283.md). Not original application code, not an Android probe, not a service policy. Six independently supplied fields: request hint, connection hint, OS foreground, notification visibility, permission, channel. Each has UNKNOWN (initial revision 0 or explicit revision), MISSING, UNAVAILABLE, and field-specific positive/negative observations. ENABLED/BLOCKED are supplied fixture labels, not a channel importance rule or visibility guarantee. Request is a hint, not dispatch, delivery or acknowledgement. START_RETURN, STOP_RETURN, ONE_WAY_RETURN, CONNECTION_CALLBACK are ignored synthetic events; none imply an observation or receipt. No cross-field derivation, including granted permission + enabled channel not implying visibility.

Exact opaque owner/generation equality, strictly increasing positive per-field revisions, immutable snapshots, new instances begin unknown. This is not authorization, freshness by time, concurrent behavior, platform observation, lifecycle or UI proof. No OS/engine access or action port. Never use these values to request permissions, modify settings, start/stop services, or post/clear notifications.

Reproduce locally in this directory using a temporary output directory:

```sh
out=$(mktemp -d)
javac --release 17 -Xlint:all -Werror -d "$out" ForegroundDisplay.java ForegroundDisplayTest.java
java -Xmx256m -cp "$out" ForegroundDisplayTest
jdeps -summary "$out"/*.class
rm -r "$out"
```

OpenJDK 21.0.12.1 local PASS; all class dependencies java.base only. 5^6 grid in fixed order; 6! orders for each of four specified frames, not all grid permutations. 49 rejected observations, 82 malformed/immutability rejection checks (including 60 wrong-field states), 518260 ignored synthetic events and 2424621 repeated assertions. stdout.txt is actual local output, not CI. Production app, Android and signed artifact untouched.
