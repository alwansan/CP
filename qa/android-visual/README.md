# CP Android QA

This isolated QA branch runs the **original artifact APK**, not a rebuilt substitute. It does not change Native-Compose, publish releases, or access real accounts. Default: Android 15, Pixel 6 x86_64, airplane mode, actual UI animations enabled.

## Reuse

Edit `qa/android-visual/config.json` on `qa/visual-smoke-45879366577` to trigger a new run. Set the originating GitHub Actions run ID, artifact name, APK filename, independently expected SHA-256 and source commit. The artifact must contain the exact APK, SHA256SUMS.txt and SOURCE_COMMIT.txt. An expired artifact, mismatched digest or package, or unavailable emulator blocks the test rather than substituting another build. Set package and scenario; generic mode only captures the launcher, safe scroll and back. Add specific allowlisted selectors for another app. Manual workflow_dispatch is declared but GitHub only exposes it when the workflow is on the default branch; a config commit triggers it without that requirement.

- `profile: all | visual | performance` — separate jobs/emulators if all.
- `deep: true` — actual IDs, nested account screens, read-only profile edit, search input/filters, refresh, scroll, back. False = quick UI overview.
- `video: true` — two short emulator recordings; turn off for quick runs.
- `layout_variants: true` — 130% font scale, compact viewport, requested landscape, restore defaults.
- `api_levels: [35]` — optional list of up to three supported system images; availability and ABI compatibility must be checked.
- `network: offline` — enforced airplane mode; no bypass of local-network content restrictions. Use local synthetic fixtures in a separately authorized test build if populated content is needed.

## Evidence

Visual artifact: actual PNGs, UIAutomator XML, ordered actions and selected target IDs, actual MP4 recordings when available, optional video frames/contact sheets, runtime logs, identity.json, checks.json, REPORT.md. Performance artifact: three cold-start samples, navigation workload, gfxinfo/framestats, memory before/after, CPU/process diagnostics, crash and ANR snapshots. Video and screenshot recording never run in the performance job. Metrics are diagnostic emulator measurements, not phone benchmarks.

PASS means the stated check was observed, not that every UI is correct. REVIEW means inspect the screenshot/metrics; BLOCKED/NOT_TESTED means not demonstrated. A workflow success is not proof of full coverage. Launch errors, target crash markers or ANR markers fail the job. Visual comparison, accessibility semantics, populated content/playback, real accounts, cache/repair/update actions, actual downloads, and physical-device validation require separate tests. No destructive actions or real data. Captures are from a fresh emulator; do not introduce credentials into this public repository's artifacts.

Workflow: `.github/workflows/android-visual-qa.yml`. Logs and artifacts are retained for 14 days. Config changes can incur GitHub Actions minutes. The existing exact-APK smoke workflow is left intact for reproducibility.
