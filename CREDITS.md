# Sync Unified

Modified on 13 December 2026 for this independent source distribution. The merge combines selected implementations, adapts patch dependencies, removes duplicates and adds shared settings credits and upstream tracking. See [review decisions](review/Decisions.md) and the [patch catalog](PATCHES.md).

## Credits and licensing

This app uses code from Morphe. To learn more, visit http://morphe.software

This app uses code from Patcheddit. To learn more, visit https://reddit.com/r/patcheddit

See [original authors and projects](CREDITS.md), [GPL version 3](LICENSE), [copyrights](COPYRIGHT) and [additional notices](NOTICE). Sync Unified is an independent project compatible with Morphe. It has no affiliation with Reddit, Sync developer Laurence Dawson or the upstream teams.

## Original authors and contributors

Thanks to the maintainers named below and all contributors to each repository. Project links identify the supplied sources and do not imply ownership of every file.

| Original project | Use in this collection | Preserved license files |
| --- | --- | --- |
| [RashKash103/sync-up](https://github.com/RashKash103/sync-up/tree/dev) | Base for OAuth, requests, settings, uploads, translation, backups, video playback, local Ultra controls and album repair. These features share an account and request pipeline. | [Archive](notices/sync-up-dev) |
| [wchill/patcheddit](https://github.com/wchill/patcheddit) | Sync Up already incorporates earlier Sync work. Added cache-key isolation to the profile patch. Added the relative Markdown repair separately because escaping punctuation and repairing malformed relative URLs are different operations. Adapted the full nested Reddit video asset identity and link validation. Omitted unrelated clients. | [Archive](notices/patcheddit-main) |
| [TheLastWallaby/revanced-redditsync](https://github.com/TheLastWallaby/revanced-redditsync) | Adapted post identity and crosspost checks into the Sync Up lookup, native comment response normalization, and guarded manual post recovery. Retained one thread paging implementation and one archive client. Adapted final player-source DASH switching and reused the download manifest parser for small video previews. | [Archive](notices/revanced-redditsync-main) |
| [IMXEren/mix-patches](https://gitlab.com/IMXEren/mix-patches/-/tree/dev) | Selected automatic restoration and media fallback. Kept additional chat, web session, subreddit, media, sorting, filtering, font and custom feed features. Chat uses the base client settings. Removed the second OAuth editor, translation settings and backup hooks. The optional random subreddit resolver replaces the base unavailable message. | [Archive](notices/mix-patches-dev) |
| [OgunHva/SyncIt](https://github.com/OgunHva/SyncIt) | Retained score, card and commenter controls. The base already repairs /user/ and retains preview links with formatting. | [Archive](notices/SyncIt-main) |
| [burakdede0/SyncPatch](https://github.com/burakdede0/SyncPatch) | Kept exit, title fonts and predictive navigation. The gesture implementation handles drawers, panels and media exclusions. Moved the helpers to source instead of shipping prebuilt extensions. | [Archive](notices/SyncPatch-main) |
| [sazap10/sync-patches](https://github.com/sazap10/sync-patches) | Kept SDK 36, onboarding and local crash logging. SDK 36 preserves explicitly selected back behavior. Best in sort menus is a separate Mix feature. | [Archive](notices/sync-patches-main) |
| [ram-prices/AfterSync](https://github.com/ram-prices/AfterSync) | Selected broader telemetry removal over Crashlytics alone. Kept native image layout repairs and optional settings cleanup. Resource dependencies are hidden. Dropped rebranding and conflicting removal of the Ultra, preview, purchase and cloud settings. | [Archive](notices/AfterSync-main) |

## Restored compatibility patches (1.9.0)

The seven compatibility repairs in app/unified/compat and their Java helpers originate from [TheLastWallaby/revanced-redditsync](https://github.com/TheLastWallaby/revanced-redditsync). The image post selftext repair comes from [IMXEren/mix-patches](https://gitlab.com/IMXEren/mix-patches) and humzakh (HK-Morphe-Patches). Upstream notices and author headers are retained.

## December 2026 follow-up

The merged comment-submission fix derives from [Mix](https://gitlab.com/IMXEren/mix-patches/-/commit/390c64d848d42be0ef24fff24e72967c35876a56) and [Sync Up](https://github.com/RashKash103/sync-up/commit/486a283). The full-size ImgBB, feed header, optional preview and badge features, and shaped haptic dispatch originate from Sync Up's v1.21.0-dev.2 source. The shared Style, Expressive, Glass revisions, navigation editors, flair recovery and additional haptics work also derive from Sync Up at that revision. Original headers and attribution are preserved. The optional screen/window predictive-back animation code and Google Sans Flex asset derive from the same Sync Up revision; the existing SyncPatch back coordinator and Mix font loader are retained. Google Sans Flex is distributed under the SIL Open Font License (see patches/src/main/resources/sync_up_fonts/googlesansflex-OFL.txt).

The bounded inline-video poster fetching and caching approach derives from [TheLastWallaby/revanced-redditsync](https://github.com/TheLastWallaby/revanced-redditsync/blob/78052b822efb23455518f70be5c50eb35b909d5a/src/extension/app/revanced/extension/synccompat/CommentVideo.java); the loading placeholder and live span refresh also derive from Wallaby. Metadata poster discovery and standalone embedded-post recognition derive from Mix's RedditInlineVideo/InlineLinkedVideos. The existing Sync Up inline span renderer is retained. The experimental native inline-player bridge is adapted from Mix's InlineLinkedVideosPatch and RedditInlineVideo, with a single tap-started player and local lifecycle/fallback handling.

## Additional acknowledgements

- [MorpheApp developers](https://github.com/MorpheApp) provided the patching foundation.
- [humzakh and HK contributors](https://github.com/humzakh/HK-Morphe-Patches) are credited in [SyncPatch's notice](notices/SyncPatch-main/NOTICE) for the predictive back manifest work.
- The [third-party asset notice](NOTICE) preserves the icon license and attribution.

This collection is distributed under GNU GPL version 3. Individual files retain their original copyright, additional terms and any later-version permissions their authors granted. Keep the [upstream notices](notices/), attribution messages and original headers with redistributed sources. The license covers the patch sources and does not grant rights to the Sync APK, Reddit services or third-party trademarks.
