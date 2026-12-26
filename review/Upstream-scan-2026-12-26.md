# Upstream scan - 26 December 2026

All eight configured branches were checked using Git. Two have moved since the 24 December scan.

| Source | Current branch revision | Changes since the last scan |
| --- | --- | --- |
| Mix | [7e64d3a647ce](https://gitlab.com/IMXEren/mix-patches/-/commit/7e64d3a647ced488297643f96bc51dcaeaa4bb66) | 21 files; archive errors, profile fallback, profile links and subreddit restrictions |
| Sync Up | [a08ec78101fe](https://github.com/RashKash103/sync-up/commit/a08ec78101fe21e847778974677a4bd306e221b1) | 85 files; gallery recovery, Redgifs, banner/loading/collapse repairs, new customization and media features |
| AfterSync | c57ce74733695a1b6a72bddb418971c3e2cad04d | Unchanged |
| SyncIt | d53b58a585920d8c33637a8647f1bbc5fef9802f | Unchanged |
| SyncPatch | 9cc17aa4853ccf9cc1f3506881d3259f13c449b0 | Unchanged |
| Patcheddit | c3834bd6bee4ee055a4a6b2077ef8c9924701334 | Unchanged |
| ReVanced RedditSync | 78052b822efb23455518f70be5c50eb35b909d5a | Unchanged |
| sync-patches | db91688c4ee68fabbbd3162e8d68c9f4c08eda8a | Unchanged |

## First stage

- Sync Up's stripped gallery recovery is adapted into Mix's existing DeletedPostRestorer, using the common GalleryRepair helper. Require exact Reddit gallery URL/post identity and matching archive post ID. Preserve an existing native item order and metadata, use a verified-format Reddit image ID for still URL construction, and retain the original animation metadata. Unknown image formats retain their existing usable source and preview. No new archive client or separate patch. The existing failed-image probe remains independent; constructing a still URL is not proof that the file is still hosted.
- Existing feed filters still apply to explicitly marked removals; an otherwise unmarked stripped gallery is considered only in a recoverable feed or direct thread, not arbitrary author-only listings. If gallery metadata needs fetching, use the native full listing parse rather than switching row types through the limited deferred display-column writer. This can delay a cold listing while the bounded archive request completes. The recovery is not a new manual gallery database rewrite.
- Redgifs 410 (deleted) responses, like 404, no longer cause a token refresh in the existing shared Redgifs patch.
- Mix's new manual comment error feedback is adapted to the existing interceptor, with a 5-second notification cooldown, cancellation guard, and a distinct rate-limit message. No competing manual comment request or archive transport. A missing/invalid archive copy and a request failure share a generic message because the existing batch API returns null for both.
- The upstream impact report now strips trailing descriptive notes from candidate paths, so annotated source files match their actual paths. Repository-only notes are not mistaken for paths.

## Second stage: profiles and archive failure feedback

- Added one modular, upstream-enabled patch, Fix profile links. Mix's exact username regex is present in the base APK's Lj9/c; static initializer; the end-of-string alternative restores profiles ending in a hyphen. The existing LinkRouterPatch owns the LinkHelper target Ly7/b;->c(Context, Pair[], String, String, String, String, String, boolean, boolean, boolean). The new feature flag consumes only literal deleted usernames or exact Reddit profile links, not third-party URLs with the same final path. The second native entry is Ly7/a;->L(Context,String), with two locals; the guarded early return is confined to that method. The relative-Markdown and /user/ API fixes still handle different cases.
- Mix's native-listing fallback is adapted to the existing native-first profile implementation, not imported as a second profile merger. Empty/malformed archive responses are errors, not successful empty histories; first-page failures preserve native status/body and report the failure. Later failure retains an actual Reddit refusal or reports a retryable 503 for an otherwise empty successful native page. In a mixed listing, native rows and cursors are retained; a later failure does not turn off the reader's request to show hidden posts. Profile notices are coalesced across tabs for five seconds; the partial-history message now also covers an archive failure rather than only the scan cap.
- Both existing archive transports share ArcticShiftRateLimit for the exact Arctic Shift host; profile calls no longer retry 429 immediately. The native profile transport's short timeout, request spacing and outage backoff remain. Automatic Mix recovery now has separately throttled rate-limit and outage notices (10 minutes per category), suppressed when offline or interrupted. Explicit manual retries retain the existing separate feedback rather than adding a second background notice.
- Checked exact native targets against the decoded v23.06.30-13:39 base APK and recorded shared target mapping. Other variants and runtime behavior are unverified.

## Third stage: restrictions, collapse and banner

- Mix's Show subreddit restrictions is added with its upstream enabled default. Explicit banned errors on initial subreddit loads and the website's unavailable-subreddit marker on failed About requests are recognized. Reuse the existing account-scoped SubredditPage loader (no second web-page transport/cache or remote decorative image). The interceptor is inside the existing deleted-content interceptor so successful archive recovery wins. On the first failed recovery, a header distinguishes confirmed banned-subreddit archive failure. The original status is preserved; ordinary failures and pages lacking the marker keep native error handling.
- A confirmed restriction is shown as a non-interactive, theme-colored text notice only on an empty visible feed. Existing rows retain native error handling rather than being covered. An unfamiliar parent layout uses a native message instead. The notice is removed at the next load, when rows arrive or on detach. The new patch depends on the existing web-session/page, API-client and theme hooks. Without an active web session only explicit API banned reasons are recognized.
- Sync Up's CollapseSnapshot is integrated into the existing collapse-animation patch, not a new public patch or second animator. Capture only inside CommentsFragment.R() after the native animation guard, before installing the collapse animator, and when collapseParent is enabled. A single snapshot capped at 2 million pixels is drawn only into gaps above surviving rows with matching adapter IDs; release on deadline (at most 1.8s), detach, visibility/size or adapter change. Unmatched native variants or failed software capture retain the current fold behavior. Hardware-only media may prevent a snapshot. The actual decoded CommentAdapter provides o(I)J and the base settings contain collapseParent.
- Adapted the banner spinner fix to its existing pre-draw listener. The base SwipeRefreshLayout's CircleImageView is androidx.swiperefreshlayout.widget.a; only that child is translated, original translation restored when the banner is hidden/rebound/detached. The existing banner settings and shape behavior remain.
- Sync Up's new Hide the online count targets LargeToolbarDescription.J(int,int), the exact method Mix's weekly stats patch already replaces for both the header and About page. Weekly stats already displays members alone when unavailable. Do not import the redundant patch.

## Fourth stage: media badges

- Adapt Sync Up's Media badges update into the existing patch. The native badge is restored before a recycled row is rebound; only the latest pending post metadata is settled before pre-draw. The listener is registered on attach and removed on detach. Existing stock badges remain the default; the new Show how long and how many preference defaults to true but has an effect only for the optional corner styles.
- Show known video duration and gallery image counts. Check `xa.d.E0()I` and the `IndicatorView.b(xa.d,int)` entry against the decoded base APK. The post-ID metadata cache is bounded, and the existing shared OkHttp hook now inspects only Reddit JSON responses, using a bounded 4 MiB peek rather than consuming and rebuilding the body. No separate networking hook or extra network fetch for each visible card. GIFs lacking listing duration remain undetailed until the GIF/media playback reconciliation, rather than introducing upstream's separate unbounded download queue/MP4 reader.
- Hidden preview reveal/thread options still require reconciliation: upstream sets a replacement touch listener and couples separate view calls through a global last-view reference. Do not import these unchanged; retain the existing blur/spoiler behavior while checking safe per-view hooks.

## Next stages

- Mix: remaining profile/paging differences (especially archive-only overview with a failed stream) and final audit.
- Sync Up: GIF durations without listing metadata, hidden preview coverage; browser handoff, missing-media explanation, album peek, GIF handling, customization sheets and mature content/setup changes. Review each against existing fingerprints and settings before adopting. A new separate Hide online count patch overlaps the already selected weekly stats replacement; do not restore the redundant patch without checking coverage.
- Outstanding source-changing revisions from prior scans are not yet accepted. Compare all remaining modified source files; then final dependency/shared-hook review.

Existing public patch defaults unchanged; new Fix profile links and Show subreddit restrictions use their upstream true defaults. No build or runtime test was performed.
