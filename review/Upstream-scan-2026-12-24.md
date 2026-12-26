# Upstream integration — 24 December 2026

Based on the integration-1.9.0 RC2 source. Stable main remains untouched.

| Source | Reviewed revision | Status |
| --- | --- | --- |
| Mix | a7cd8e66626c6f4353ab569904144016872ec957 | Comment submission parser and uncertain outcome notification ported from 390c64d848d42be0ef24fff24e72967c35876a56. Mix-specific upload pipeline is not present here; its video-result marker is not injected. Unrelated RailOne/CI changes excluded. |
| Sync Up | 7affb4e8974950fe35f6f0b9018fb1d78f2f51a0 | Independent fixes, style/navigation and selected font/predictive-back improvements reconciled at source level. |
| Other six sources | Same tips as 20 December scan | No newer commits identified; prior open reconciliation still pending. |

## Included in this stage

- One comment submission patch, using native structured parsing plus bounded, host-checked normalization for compact successful comment/edit responses (preserving JSON metadata), and Mix's uncertain result notification. No new competing parser.
- Full-size ImgBB pictures via the existing HTTP interceptor.
- Feed header state restored after fold/rotation.
- Hidden previews and media badges: runtime defaults keep the original look; both are selectable through the gathered settings.
- Shaped haptics: move vibration dispatch off the drawing thread, cache capability checks and fix the upstream initial timestamp overflow. Existing patch defaults and haptic switches unchanged.

## Second stage

- Adopted the shared Style hooks in place of Glass-only dispatch, added Expressive as a choice (stock remains the default), and adapted Glass, comment collapse, controls, menus and theme behavior.
- Integrated drag-and-drop navigation and FAB/pill editors, including upstream backward-compatible preference reading; custom comment bar requires an explicit in-app switch (off by default).
- Added flair list fallback and rendering through the shared style hooks, with a bounded, HTTPS-only Reddit image loader and original endpoint fallback when no list can be established.
- Integrated the remaining haptics bar button dispatch changes, keeping the prior asynchronous motor and timestamp correction.
- Preserved local attribution, fingerprint and extension changes using a three-way merge; existing named patch defaults unchanged. No duplicate comment submission or undelete interceptors.

## Third stage

- Retain SyncPatch's existing MainActivity drawer, panel and native back dispatch; add optional tab/feed animation within that callback. Enable optional screen transitions for safe same-task screens, and sheet/menu/dialog animation on Android 14 or newer. All six new style choices default to off. Image viewers and activities with their own back-key handling are deliberately not animated by the new screen callback. Reopen screens after changing their animation options.
- Activate the shared BackWindows helper with per-window opt-in settings, preserve full-screen/PIN and non-cancelable dialog guards, avoid altering popup touch listeners, and attach Expressive menu callbacks only if registration succeeds.
- Integrate the pinned Google Sans Flex asset (Git blob 1d8d8ae5a7c6d0e48312d2a0a478bad92caee73a) and SIL OFL into Mix's existing Custom fonts patch. The built-in choice and Expressive's font lock reuse Mix's native lookup; explicit imported fonts keep their existing IDs. This does not import Sync Up's separate global font picker.

## Fourth stage: video posters

- Adapted Wallaby's bounded download and cache design into the existing Sync Up VideoPosters, rather than installing the separate CommentVideo span renderer. Uses the existing shared nested Reddit asset identity and DASH rendition selector, bounded worker queue, 2 MiB MP4 prefix, 256 KiB Imgur still, limited retry and cache eviction. Imgur IDs retain their case. Existing mirror-provided posters and native video tap routing remain intact.
- Adapted Mix's metadata poster discovery into the existing CommentMediaSizes interceptor with exact nested asset identity checks and a fixed HTTPS image-host allowlist. No second metadata interceptor or span hook. Metadata inspection now peeks at bounded responses without consuming the original body.
- Automatic video decoding is limited to Reddit and Imgur; unsupported external videos keep their native cards/links unless a poster is already supplied. A failed or pending poster also retains its card. Old unbounded hash-based cache is not reused. No autoplay is introduced.
- Remaining differences: Wallaby placeholder and live span refresh are not yet integrated; uncached videos may require reopening the thread. Mix's in-text playback overlay, native player lifecycle and embedded selftext handling remain pending, rather than duplicating the current span hooks. Defaults unchanged.

## Profile sorting and recycled-card follow-up (25 December)

- Hidden profile history is chronological only. New is the only supported sort for merging hidden entries into a live profile; Top, Hot and other rankings cannot reliably be reproduced from archival snapshots. The chip now says New only in other sorts and does not claim hidden posts are shown or refresh on a tap.
- Improve the hidden-history scan from one archive page to at most four per native page, using the previous native cursor timestamp to cover the gap between live pages. Preserve the native cursor, ordinary rows and successfully fetched archive pages; report partial history when the cap or a later archive error prevents completion. Time-only archive cursors may still omit same-second ties. A later empty native page is no longer mistaken for an archive-only profile when its live cursor is known. A missing archive cursor no longer restarts from the newest entry.
- The reported visual blank spaces after scrolling are a separate issue. Fixed the removal renderer restoring stale heights to a recycled holder after native rebinding; suppress the hidden holder's own vertical margins while it is collapsed. Also changed the optional card-score relocation to measure the current card on pre-draw, cancelling pending measurement on rebind/detach. No blanket item-decoration or spacing changes. These are source-identified causes, not proof of the exact reported runtime symptom.

## Fifth stage: live video posters and embedded post video

- Wallaby's placeholder and live poster refresh are now part of the existing inline renderer: a supported video without a still reserves a measured tile, retaining the existing native tap route, play indicator and caption. Bounded background decoding and an 8 MiB bitmap cache refresh currently bound spans without reopening threads; recycled text views are checked before invalidation. The exact native span binding/drawing hooks are required before activating this path; unsupported variants retain the previous behavior.
- Mix's standalone Reddit embedded-video Markdown markers are recognized in the shared post parser, using the common metadata path and exact parent/asset identity. Code fences and other unfamiliar syntax are left intact. No competing parser, renderer or player. Existing inline-media setting remains off by default; named patch defaults unchanged.
- At this stage actual in-text playback was not yet integrated; taps opened Sync's player. Unsupported video types retain native links/cards. Pending tiles may still require reopening if a remote metadata poster is learned late or bounded extraction fails. The fallback size for unknown dimensions is a compact 16:9 tile. Source review only.

## Sixth stage: optional native inline playback (26 December)

- Adapted Mix's native feed-player bridge into the existing span renderer. The gathered Media in comments settings has a new "Play videos inline (Experimental)" switch, off by default, available only with inline media enabled. No additional public patch, independent HTML converter, video decoder, metadata cache or row wrapper. The same registered clickable span and picture span must still belong to the tapped TextView.
- Support Reddit (including nested comment/post assets) and Imgur videos. Only explicitly tapped, fully visible, sufficiently large left-to-right tiles play in place, using Sync's native controls, plus close and open-in-player actions. Start muted, one inline player at a time, release on scroll out of view, detachment, focus loss, content replacement or size change. No automatic inline playback, warm players or preloading. Earlier bounded thumbnail behavior is retained.
- The native feed player's global HTTP dispatcher cancellation is skipped only for the active inline player, to avoid interrupting otherwise unrelated network requests. The native frame/error/size hooks are gated on the exact owned instance; the restored-video hook is in the separate model-based source method, and existing DASH selection is retained. The Amazon report and Ultra hooks share CustomUrlSpan.onClick but target other instructions; inline interception is limited to the renderer's registered video links.
- All native bridge targets were checked against the decoded v23.06.30-13:39 APK (including SpannableTextView's native link dispatch). Unmatched variants retain ordinary click behavior and an inactive setting. Failed playback allows the next tap to use the full player. Overlay/surface alignment and lifecycle are unverified at runtime; very small, partially visible, RTL or unfamiliar tiles retain the full player. The original upstream auto-play/player pooling features are deliberately not imported.

## Seventh stage: shared style and navigation hook audit

- Checked the updated Style, Glass, Expressive and navigation targets against the decoded v23.06.30-13:39 base APK, including native public/abstract method signatures, new stub fields, receiver registers and the affected drawing instructions. The comment helper has 14 locals, its canvas is p1 (v15), the two highlight ranges hand over v1-v6 with the row at v7, and the two More actions sheets pass their popup in v0. The native settings row lifecycle ends after b4(); the navigation tap is static hc/a.b(Context, ta/d, MenuItem). The bottom/rail paint methods are R()/Z(), with badge methods P()/Y(). New adapter, model and navigation declarations were also checked against their actual smali, including abstract methods.
- Route the four navigation/FAB settings rows through the existing SyncHooks.settle, and add one gated dispatch each for bottom bar/rail appearance, the FAB appearance and thread-view binding. Item choice takes precedence before floating-bar dressing; style FAB coloring precedes floating-bar adjustments. Every consumer has a per-APK feature flag, keeping the public patches independent. The common status band hook now selects the active Glass or Expressive style; the separate Glass indent-line effect is retained.
- Move the shared style exit action into the original RETURN_VOID instruction's location and append a return, so a native branch directly to that return reaches the action. The comment helper's drawing-state cleanup and the coordinator fade both have direct branch-to-return paths. The comment bar's pre-draw callback stops modifying layout when the option is disabled, and forgets detached bars when its listener is removed. Reopening a thread is still recommended when switching its custom bar off.
- This is a static review, not verification of patcher-produced bytecode, theme behavior, surface alignment, or lifecycle at runtime. Broader predictive-back window scanning and residual shared targets remain for final dependency review.

## Pending
- Review upstream file changes not covered by these isolated features, including prior 20 December outstanding work. The previous source-changing baselines have not been advanced.

Source review only. No Gradle or APK build/runtime test performed. Do not tag or publish this stage as a complete integration.
