# CP-DL 282: synthetic concurrent download count display

Independent from speed fixture 280. No Android, original owner, configuration, files of the app, persistence, IPC, queue, engine, actual workers, network, or download. Do not integrate in production. Source boundary 281: Native-Compose 161262b7a483253ccc40536845c56b1b11b0ce44. QA parent 9a4849982152fc35c266bdefd7a635ff15e99450.

Six independent supplied channels: DISPLAY, DRAFT, PERSISTED, QUEUE_DESIRED, WORKER_BOUND, ACTIVE. UNKNOWN (including initial revision 0), MISSING, INVALID (optional raw integer), DEFAULTED, KNOWN. Exact opaque scope and generation, strictly increasing positive revision per channel; no authentication, freshness clock, concurrent/thread guarantee or real lifecycle. Immutable frames. Hidden render null; newer supplied observations may update in-memory slots while hidden. Both simulated binding callback variants are inert.

Source-observed domains only: display/draft/pool 1..5, desired queue 1..8, active nonnegative, not constrained by independently supplied pool bound. Persisted KNOWN is labeled RAW and accepts any integer (not proof of valid policy, save, or key presence in real storage). Explicit invalid retains raw integer; no clamp. DEFAULTED must be explicitly supplied, never inferred from missing/unknown; not an admissible saved/active observation. These are fixture design choices, not new application semantics. Display default 2 vs draft default 3, queue 8 vs worker 5 vs active 8 can coexist; equality does not prove save or application. No action/receipt API. English labels are test literals, not localization or Android evidence.

Local OpenJDK 21.0.12.1:
```sh
javac --release 17 -Xlint:all -Werror -d classes CountDisplay.java CountDisplayTest.java
java -Xmx256m -cp classes CountDisplayTest
jdeps -summary classes
```
stdout.txt is actual local stdout. 7^6 representative combinations in fixed order; all 6! orders for four specific frames, not all permutations of the grid. 162 domain cases, 42 rejected observations, 12 malformed constructors, 1,687,418 inert callbacks and 22,904,622 repeated assertions. java.base only. No production or route promotion.
