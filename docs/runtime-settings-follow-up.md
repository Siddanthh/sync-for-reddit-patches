# Runtime settings follow-up (source-only)

Based on the compatibility-follow-up branch (v1.8.2), not the separate v1.9.0 recovery tree. Reconcile the catalog and defaults with that tree before release.

## Settings

The existing bundle settings **Sync extras → Appearance and activity** contain independently applied switches for comment and post score colors, hiding the compact card dropdown, moving the card score to the bottom, and commenter activity. Their patches are included by default, but every new switch defaults to off. Reopen the feed or thread to refresh already drawn rows. The score renderer has separate gates for post and comment scores; the card layout retains the native flair and margins when off and only moves existing views when enabled.

Commenter activity has runtime count (1–5, default 3) and cache lifetime (1–168 hours, default 24) settings. It does not start new requests when disabled; already-running network requests may finish, but their results are not shown while disabled. The archive receives the commenter's public username when the feature is used. Rows are added only for selected patches.

Center media in posts has a runtime switch if the optional patch is selected. It intentionally remains excluded from the default patch selection: it depends on AfterSync's inline-image implementation, which targets the same renderer and span draw methods as Sync Up. Consolidating those hooks requires the original APK. Fix inline comment/post images and the blank-image/dimension repairs remain unchanged.

## Diagnostics

The two separately installed crash handlers have been consolidated into **Diagnostics and crash logging**, included by default. Mix's private report history, redacted exception frames, on-demand capture, sharing and opt-in tracing are retained. An optional export (on by default to preserve the previously selected crash logger) writes the same report to Download/SyncCrashes, or app-specific external storage on Android 9 and earlier, adapted from sazap10's crash logger. Startup uses the last stored export preference; no raw exception message is exported. The separate Log crashes patch and unused CrashLogger class are removed. Clearing private reports does not delete exported copies. Report a Sync problem remains independent.

## Markdown

Repair relative Markdown links is included by default. It is distinct from escaped link repair and adapts Patcheddit's November 2026 fix.

## Verification

This branch is for source review only; it has not been built or patched against an APK, and the settings/layout hooks have not been tested on-device. Merge with the v1.9.0 recovery source and verify compatibility before publishing a release. No artifact or tag is created here.
