# Sync Unified 1.9.0-rc.2

Independent patch collection compatible with Morphe for Sync for Reddit Free v23.06.30-13:39 (com.laurencedawson.reddit_sync). See PATCHES.md for 137 catalog entries (132 enabled, 5 opt-in). The expanded default selection is based on an earlier multi-bundle configuration; on-device behavior remains unverified. Individual modules may still declare Pro or Dev. The combined feature set targets Free.

## Downloads

Download the versioned `.mpp` bundle from [GitHub Releases](https://github.com/Siddanthh/sync-for-reddit-patches/releases). Development builds remain available under [Actions](https://github.com/Siddanthh/sync-for-reddit-patches/actions).

A successful main-branch build publishes a release for a new version in `gradle.properties`. Existing releases are left unchanged; increase the version to publish another release.

## Credits and licensing

This app uses code from Morphe. To learn more, visit http://morphe.software

This app uses code from Patcheddit. To learn more, visit https://reddit.com/r/patcheddit

See [original authors and projects](CREDITS.md), [GPL version 3](LICENSE), [copyrights](COPYRIGHT) and [additional notices](NOTICE). Sync Unified is an independent project compatible with Morphe. It has no affiliation with Reddit, Sync developer Laurence Dawson or the upstream teams.

## Version 1.9.0-rc.2

- Fixed a startup crash caused by an obfuscated AndroidX drawer listener referenced by Predictive back gesture. The patch now hooks Sync's native drawer dispatch methods.
- Corrected video, escaped link and comment sort fingerprints for Sync Free 23033.
- No patch defaults changed. This is still a prerelease; on-device verification is pending.

## Version 1.9.0-rc.1

- Prerelease for compatibility feedback. The complete integrated bundle has not been verified against the APK or on-device.

- Restored eight missing features: image post Markdown rendering, award-data handling, RedGifs link ID normalization, retired media host fallback, retired messaging handoff, Amazon-link report suppression, notification permission prompt and image peek repairs.
- Enabled 46 additional patches that were selected in the earlier configuration, including the consolidated telemetry removal and web session. Features that have in-app toggles keep those toggles unchanged.
- Fixed deleted-comment recovery's fingerprint collision with Filter comments by resolving the model from the native restore request constructor.
- The earlier 123-patch recovery selection applied successfully to Sync Free v23.06.30-13:39 in a local verification overlay (Morphe Desktop 2.7.0). The subsequent compatibility, diagnostics, and runtime settings changes have not yet been built or applied to the APK. On-device behavior remains unverified.
- Improved automatic and manual deleted-content recovery, comment expansion, random subreddit handling, Reddit video identity and DASH playback, and YouTube playback with custom package support.
- Consolidated Diagnostics and Log crashes, exposed appearance and commenter activity as off-by-default in-app settings, and enabled relative Markdown link repair. See [runtime settings](docs/runtime-settings-follow-up.md) and [compatibility improvements](docs/compatibility-follow-up.md).

## Version 1.8.2

- Fixed Restore deleted content when thumbnail recovery injects additional post getters and the HTTP hook adds another player client call.
- Fixed Use Reddit web session (and Show subreddit weekly stats) when Modify login WebView redirects the login URL. Both features remain independently selectable.
- Verified all 69 default patches on Sync Free v23.06.30-13:39 with Morphe Desktop 2.7.0. Also verified 67 patches with thumbnail recovery and Modify login WebView disabled. No changes to defaults or patch count. On-device behavior remains untested.

## Version 1.8.1

Fixed bundle loading when Restore deleted content referenced the shared avatar-binding patch before it was initialized. All 131 patch selections and defaults are unchanged.

## Version 1.8.0

Added 23 patches from [Sync Up dev.7](https://github.com/RashKash103/sync-up/tree/b4585dd9271c222e4781d84befa8951c58486ebe). Crossposted galleries, download deletion and copying post text are enabled. The other 20 additions are opt-in, including comment filtering, picture-in-picture, [icon sets](docs/icon-sets.md), haptics and theme controls. Icon licenses accompany the resources under `patches/src/main/resources/icon_sets`.

Existing defaults are unchanged. Inline media supports captions and keeps the RedditSync failure fallback. The bundle retains its existing font, predictive back, random subreddit and other discussions implementations.

## Version 1.7.2

Sync Up adds lifecycle cleanup and the Fix running out of memory patch. It also corrects swipe animations, recording screenshots and settings alignment. Mix 2.1.0-dev.8 fixes chat navigation, room activity and inbox timeouts, and supports sharing saved diagnostic reports.

## Version 1.7.1

- Mix 2.1.0-dev.6 adds rich-text chat rendering and direct inbox requests with account checks.
- Sync Up 1.18.2-dev.1 identifies the poll parser by its TagSoup schema string.
- Adaptations from RedditSync 0.7.10 and 0.7.11 isolate archive selections and page cursors, protect inline media callbacks, resolve rendered Reddit links and disable measurement before Firebase starts when telemetry removal is selected.
- Select **Manual archive history** in **Show posts hidden from a profile** to require a tap on **Show hidden posts** before profile archive requests. The option defaults to off and only affects profile listings.
- All 107 patch defaults are unchanged. The existing profile cache key, toolbar protections, recovery modes, sort handling and Gfycat redirect are retained. No on-device verification has been performed.

## Version 1.7.0

[Upstream review](upstream/README.md) tracks eight source repositories. This release adds maintenance tooling only. The 107 patch selections and defaults are unchanged.

## Version 1.6.0

[Patch catalog](PATCHES.md) · [Changes](review/Changes-1.6.0.md) · [Eight-source comparison and coverage gaps](review/Upstream-coverage.md)

Version 1.8.0 has 69 enabled and 62 disabled patches. Weekly stats is enabled and pulls in the web session dependency. Add Best post sort remains optional. No patch forces Best on startup.

## Version 1.5.11

Media and HTTP hooks share register lookup. Chat, fonts and web refresh reuse existing manifest components. See [review notes](review/Changes-1.5.11.md).

## Version 1.5.10

The [extension call inventory](review/Extension-calls.csv) now includes 39 additional references. See [source review notes](review/Changes-1.5.10.md).

## Version 1.5.9

Diagnostics and keyword matching now request the account preference hook directly. See [review notes](review/Changes-1.5.9.md).

## Version 1.5.8

Comment batches now cancel unfinished requests. Web replies are checked against the active session. See [review notes](review/Changes-1.5.8.md).

## Version 1.5.7

Media restoration and Gfycat redirects share public RedGifs metadata. See [review notes](review/Changes-1.5.7.md).

## Version 1.5.6

Glide and playback use separate cached clients. Media redirects and thread retries have narrower rules. See [review notes](review/Changes-1.5.6.md).

## Version 1.5.5

Post menus share a binding lookup and report handlers share tap routing. Archive actions check the destination host. See [review notes](review/Changes-1.5.5.md).

## Version 1.5.4

Score colors share insertion logic and recycled comment rows discard stale actions. See [review notes](review/Changes-1.5.4.md).

## Version 1.5.3

Backup filtering and default values share one injection. See [review notes](review/Changes-1.5.3.md).

## Version 1.5.2

Problem reports now isolate recording timing, capture responses and debug settings between sessions. See [review notes](review/Changes-1.5.2.md).

## Version 1.5.1

Improves archive retries, account switching and settings navigation. See [change notes](review/Changes-1.5.1.md).

## Version 1.5

See review/Changes-1.5.md. The gathering patch displays Sync Up and Sync extras together under Sync Unified when both are available. Both screens keep their original preference keys and navigation destinations.

## Version 1.4

See review/Changes-1.4.md, review/Dependencies.csv and review/Extension-calls.csv. The 107 selection defaults are unchanged. Show subreddit weekly stats uses the subreddit page loader, which requires Use Reddit web session even though the latter defaults to off. Deselect weekly stats and other dependent features if you want to exclude web sessions.

## Version 1.3.2

Show subreddit weekly stats is enabled by default. Removed the automatic front-page Best fallback. Sync retains Hot until the user chooses a different sort. Select Add Best post sort to include Best in the settings picker. Per-feed overrides take precedence. There are 65 enabled and 42 disabled entries.

## Version 1.3.1

Removed Hide online user counter and its fingerprint. Show subreddit weekly stats owns the header and displays members alone when no weekly data is available. The remaining defaults are unchanged (64 on and 44 off).  Historical review files refer to their respective versions.

## Version 1.3

All 109 patch selections retain their 1.2 defaults. See review/Changes-1.3.md for patch options, shared method ownership and remaining risks. The 1.1 audit in review/Default-audit.csv is historical.

## Comment recovery

Sync extras → Restore content → Comment recovery. Automatic only runs the selected filters without manual actions. Manual only skips automatic comment and missing-tree requests. Automatic with manual fallback is the default. The manual menu, profile action and swipe are available on unresolved visible comments when no lazy lookup is pending. Reload an open thread after changing mode. The Undelete switch controls all three. Post and media recovery are separate from this comment preference. With Undelete on, the post options sheet also offers Restore post: it fills only missing or removed title, author and text fields from Arctic Shift, leaving current text and media untouched. It declines a stale database row; reopen the post and retry if needed. Restore deleted content now pulls in Unlock Sync Ultra for the native manual workflow.

## Review files

- review/Default-audit.csv compares all disabled 1.1 entries with the selected upstream implementations.

- PATCHES.md lists the 107 selectable entries and their source-level defaults.
- review/Decisions.md compares the implementations and documents tradeoffs.
- review/Shared-targets.csv lists 36 shared targets and the remaining risks.
- review/Patch-catalog.csv includes the Kotlin declaration or factory path.
- review/Before-Fingerprints.csv and Before-Shared-methods.csv record the initial static scan. They intentionally retain removed fingerprints.
- review/Source-index.csv lists the scanned upstream files by project, source path and SHA-256.

## Layout

- patches/src/main/kotlin contains the patch definitions and fingerprints.
- extensions/syncforreddit contains the main runtime, including the integrated Mix features. Sync Up remains the in-app name of the base settings. Sync extras contains the additional settings for the Mix features.
- extensions/syncit includes presentation, title font and predictive back helpers. Stub types are compile-only.
- extensions/sync contains the target SDK and crash log helpers.
- notices contains upstream copyright, license and attribution files. Included upstream help pages describe the base features only.

The Gradle project uses the Morphe plugin 2.1.2, patcher 2.8.2, library 1.9.0-dev.4 and aligned smali a68ae1212f. Gradle resolves the Morphe registry using gpr.user and gpr.key or GITHUB_ACTOR and GITHUB_TOKEN. Android SDK 36 and a compatible JDK are needed. The wrapper task is buildAndroid. No keys, client IDs supplied by the user, APKs or compiled extension payloads are included.

## Selection notes

| Source | Selection and rationale |
| --- | --- |
| [RashKash103/sync-up](https://github.com/RashKash103/sync-up/tree/dev) | Base for OAuth, requests, settings, uploads, translation, backups, video playback, local Ultra controls and album repair. These features share an account and request pipeline. |
| [wchill/patcheddit](https://github.com/wchill/patcheddit) | Sync Up already incorporates earlier Sync work. Added cache-key isolation to the profile patch. Added the relative Markdown repair separately because escaping punctuation and repairing malformed relative URLs are different operations. Omitted unrelated clients. |
| [TheLastWallaby/revanced-redditsync](https://github.com/TheLastWallaby/revanced-redditsync) | Adapted post identity and crosspost checks into the Sync Up lookup. Retained one thread paging implementation. |
| [IMXEren/mix-patches](https://gitlab.com/IMXEren/mix-patches/-/tree/dev) | Selected automatic restoration and media fallback. Kept additional chat, web session, subreddit, media, sorting, filtering, font and custom feed features. Chat uses the base client settings. Removed the second OAuth editor, translation settings and backup hooks. The optional random subreddit resolver replaces the base unavailable message. |
| [OgunHva/SyncIt](https://github.com/OgunHva/SyncIt) | Retained score, card and commenter controls. The base already repairs /user/ and retains preview links with formatting. |
| [burakdede0/SyncPatch](https://github.com/burakdede0/SyncPatch) | Kept exit, title fonts and predictive navigation. The gesture implementation handles drawers, panels and media exclusions. Moved the helpers to source instead of shipping prebuilt extensions. |
| [sazap10/sync-patches](https://github.com/sazap10/sync-patches) | Kept SDK 36, onboarding and local crash logging. SDK 36 preserves explicitly selected back behavior. Best in sort menus is a separate Mix feature. |
| [ram-prices/AfterSync](https://github.com/ram-prices/AfterSync) | Selected broader telemetry removal over Crashlytics alone. Kept native image layout repairs and optional settings cleanup. Resource dependencies are hidden. Dropped rebranding and conflicting removal of the Ultra, preview, purchase and cloud settings. |

## Limits and choices

This merge selects implementations by source review. Functional equivalence is approximate. The local Ultra implementation hides the purchase row but does not reproduce every cleanup from AfterSync. Manual restore and automatic archive recovery share removal metadata. The automatic option combines Reddit and archived media recovery. Native image sizing and linked media rendering affect related views. Keep optional layout changes off unless wanted. The web session handler yields the morechildren path when focused-thread recovery is enabled. Those interactions, Android navigation and the shared settings hooks have not been verified. No claim of on-device compatibility is made.

Chat and web fallback may use signed-in sessions. Local crash logging writes to Downloads. Archive lookups, translation, random subreddit and other external integrations may contact third-party services. Review these options before enabling them. This project is independent of the linked upstream projects. See NOTICE, COPYRIGHT, LICENSE and notices for attribution and redistribution terms.

## Upstream maintenance

See [the review guide](upstream/README.md) for daily checks, local reports and recording decisions.
