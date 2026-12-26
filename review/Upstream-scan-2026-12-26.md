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

## Next stages

- Mix: general archive outage notices, profile paging/error semantics (our native listing-first implementation already preserves successful Reddit listings), profile link handling, subreddit restriction UI.
- Sync Up: collapse snapshot, banner spinner, media badge durations and rebind, hidden preview coverage; browser handoff, missing-media explanation, album peek, GIF handling, customization sheets and mature content/setup changes. Review each against existing fingerprints and settings before adopting. A new separate Hide online count patch overlaps the already selected weekly stats replacement; do not restore the redundant patch without checking coverage.
- Outstanding source-changing revisions from prior scans are not yet accepted. Compare all remaining modified source files; then final dependency/shared-hook review.

No public patch defaults changed. No build or runtime test was performed.
