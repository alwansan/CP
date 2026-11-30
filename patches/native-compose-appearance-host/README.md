# Dormant Appearance rows renderer / host proof

This is an independent Android fixture project, not an APK candidate and not an
automatic renderer activation. The three-row shape is pinned to original
ThemeStudio142 blob 5943008f6e0dd63e94206e473deec12553983233 (candidate source
c88acc8b3a17bdc03c4131c637b58afb4d7967da). The original selected suffix is three
spaces plus a checkmark. The original header/back and its Activity remain.
No preset application is allowed in the new surface; a tap is deliberately a
no-op. No preferences, theme engine, services, account, network, or IO in the
mount. Original row objects/listeners are retained and exact visibility and
accessibility restored synchronously on close, focus loss or pause.

The separate fixture package uses synthetic rows/listeners only. Its test must
verify actual Compose semantics and screenshots, unchanged header, no action
dispatch, duplicate and malformed host rejection, double close and pause
rollback. Local debug signing is ephemeral, no repository signing credentials.
No release or production integration. A later actual same-package gate must
integrate the read-only source with relocated Compose and a narrowly kept
platform entry, remove fixture-only entry from production, then verify original
Activity identity, actual source tags/values, real accessibility tree, same
original header and Back, exact cleanup and unchanged preferences with no
preset actions. Do not count this fixture as original renderer parity.
