# Upstream coverage in 1.6.0

The 1,137 indexed Kotlin and Java files match their recorded upstream SHA-256 hashes. The comparison covers 477 Kotlin and 660 Java files in the supplied snapshots. See [Source-index.csv](Source-index.csv) for individual paths. A matching filename alone does not establish equivalent behavior. Renames, merged implementations, shared libraries and other clients all affect these figures.

| Project | Indexed | Identical | Same name, different bytes | No same filename |
|---|---:|---:|---:|---:|
| AfterSync-main | 54 | 0 | 23 | 31 |
| SyncIt-main | 23 | 7 | 12 | 4 |
| SyncPatch-main | 15 | 8 | 5 | 2 |
| mix-patches-dev | 278 | 3 | 221 | 54 |
| patcheddit-main | 201 | 4 | 40 | 157 |
| revanced-redditsync-main | 86 | 2 | 47 | 37 |
| sync-patches-main | 13 | 3 | 6 | 4 |
| sync-up-dev | 467 | 374 | 67 | 26 |

## Selection decisions and gaps

| Source | Included or consolidated | Distinct behavior omitted or unconfirmed |
|---|---|---|
| AfterSync | Native image layout, comment dimensions, post centering and telemetry cleanup | Rebranding and removal of purchase, cloud, Ultra and preview screens were left out. Weekly stats replaces hiding the online counter. |
| SyncIt | Score colors, comment activity and card controls | Preview links and profile endpoint fixes use the Sync Up implementations. |
| SyncPatch | Predictive back, single-press exit and title fonts | The manifest change remains an internal dependency. |
| Mix | Archive recovery, manual fallback, chat, web sessions, custom feeds, statistics and optional Best menus | The alternative linked-media renderer was omitted. Its viewer-specific behavior and image-post Markdown changes have no confirmed full equivalent. |
| Patcheddit | Relative links and profile cache isolation alongside Sync Up fixes | Sync-specific high refresh, permanent NSFW lock and full content filtering options were not ported. Keyword matching covers only part of the filtering feature. |
| ReVanced RedditSync | Gallery identity checks were adapted. Focused thread loading, uploads, polls, profile history and media repairs use overlapping implementations. | No confirmed equivalent for award-data resilience, a manual profile archive menu, manual post restoration, retired-host skipping, Amazon click reporting removal, startup notification permission or the image-peek fix. Android YouTube handoff and suggested sort behavior differ. |
| sync-patches | SDK 36, onboarding and crash logs | Telemetry cleanup includes Crashlytics. The forced Best fallback remains excluded. |
| Sync Up | Base API, settings, menus, uploads, backup and playback | Mix handles automatic archive retrieval. Random subreddit repair takes precedence over warning about failure. |

The preset preserves 107 selectable features. The gaps above are outside this source freeze. See [Decisions.md](Decisions.md) for implementation tradeoffs and [the inventory](../PATCHES.md) for individual defaults.
