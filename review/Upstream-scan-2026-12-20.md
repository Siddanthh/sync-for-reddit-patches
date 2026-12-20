# Upstream scan — 20 December 2026

All eight configured branches were fetched and compared against the supplied archive baselines. The code differences were then additionally compared by filename/content against the integration tree; a name match does not prove equivalent behavior. This is a staged review, not a claim that every changed feature has been fully ported.

| Bundle | Revision | Differences from supplied snapshot | Status |
| --- | --- | ---: | --- |
| AfterSync | [c57ce7473369](https://github.com/ram-prices/AfterSync/commit/c57ce74733695a1b6a72bddb418971c3e2cad04d) | 1 | Wrapper only; no patch changes. |
| SyncIt | [d53b58a58592](https://github.com/OgunHva/SyncIt/commit/d53b58a585920d8c33637a8647f1bbc5fef9802f) | 1 | Wrapper only; no patch changes. |
| SyncPatch | [9cc17aa4853c](https://github.com/burakdede0/SyncPatch/commit/9cc17aa4853ccf9cc1f3506881d3259f13c449b0) | 1 | Wrapper only; no patch changes. |
| mix-patches | [a31cdfa58c2d](https://gitlab.com/IMXEren/mix-patches/-/commit/a31cdfa58c2df1b773f595db7ff329bd7c5b8361) | 33 | Many chat/web/diagnostics changes already integrated; remaining custom merge differences require review. |
| patcheddit | [c3834bd6bee4](https://github.com/wchill/patcheddit/commit/c3834bd6bee4ee055a4a6b2077ef8c9924701334) | 136 | Most changes are for other Reddit clients; shared API/settings/random alternatives reviewed preliminarily, placement support adapted. |
| revanced-redditsync | [78052b822efb](https://github.com/TheLastWallaby/revanced-redditsync/commit/78052b822efb23455518f70be5c50eb35b909d5a) | 63 | Focused comment fallback/transport improvements adapted; other shared/media/archive changes remain to reconcile. |
| sync-patches | [db91688c4ee6](https://github.com/sazap10/sync-patches/commit/db91688c4ee68fabbbd3162e8d68c9f4c08eda8a) | 1 | Wrapper only; no patch changes. |
| sync-up | [d2c05ddb8e6e](https://github.com/RashKash103/sync-up/commit/d2c05ddb8e6e4659768d6c24f89aca1adb6abf4e) | 504 | dev8 Glass Look adopted earlier; random replacement adopted now. Other alternate implementations and local differences remain to review. |

The earlier Mix Other discussions patch remains: it already retains the user-selected sort and cursor. The Sync Up alternative only rewrites the submit URL into a search, without a corresponding sort-selection fix. Do not install both. Other fonts, predictive back, video-link and archive implementations are not assumed equivalent merely because their patch names match.

Only wrapper-only source baselines are eligible for acceptance here; do not advance the four source-changing repositories until their remaining changes have been reviewed.

Deleted-content review follow-up: adapted Wallaby's native ID/field response normalization, strict body validation and isolated bounded archive transport into the existing Mix recovery flow; kept partial successful batches. The manual post menu action has now been ported using the shared guarded write and archive transport. It fills missing fields rather than replacing intact live ones. Patcheddit's new archive retry state/merge classes target Boost, so they were not imported. Source-changing baselines remain pending.

Video review follow-up: unified the Mix/Patcheddit nested asset mapping with the Sync Up comment preview and Wallaby final playback sources; compared the download manifest selectors and retained the existing Wallaby implementation with a shared small-preview selector. Full Mix inline linked playback and Wallaby poster rendering remain pending. No source-changing baseline advanced.
