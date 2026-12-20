# 1.9.0 source integration

The local recovery tree (eight restored features and the earlier selected defaults) and the two compatibility/runtime-settings follow-up commits are integrated. The inventory now contains 137 selectable patches: 132 included and five opt-in.

## Media renderer

Compared the shared preview parser, span draw/measure paths and post holder with the original Free v23.06.30-13:39 APK. AfterSync and Sync Up both modified the preview parser and EmoteImageSpan draw method. The alternative AfterSync hooks are removed; the shared renderer now accepts metadata-backed width-only previews, preserves non-height URL parameters, recovers image ratios by Reddit media ID and URL, caps unusually large rendered images, fits tracked images without stretching and supplies an animated Giphy fallback when measurement is not ready. The native post-body render receives the available width via a separate width fix. The existing inline media size setting applies to previews when the user activates inline media; the old fixed 160 dp preview cap is not forced on every image.

AfterSync's independent enlarged-emote behavior is a separate patch with an Appearance and activity switch (off by default). Center media in posts shares Sync Up's draw hook and widens only picture spans, preserving the native left-aligned touch layout; the old AlignmentSpan fallback for five other span types was excluded because it could misalign touch targets. The known upstream comment marker is retained. Unknown preview ratios fall back to the existing link path rather than assuming a square. These design choices prioritize preserving normal layout when options are disabled. The exact preview bytecode window is guarded; unrecognized layouts retain the existing parser.

## Upstream update

Sync Up dev8 (d2c05dd) changes GlassLook.java to invalidate its outline only when the shape or bounds change. Adopted that change. This is not a completed new scan of all eight upstreams; baseline revisions are not advanced.

## Comment expansion and random subreddit

The existing Fix loading more comments patch now has completion-order retrieval with request-order delivery (Wallaby), six bounded workers, a five-second target after progress and a thirty-second hard batch deadline, cancellation of outstanding calls, explicit sort propagation, a focused alternate route when the first response has no focal comment or returns 404, and a bounded placement index (Patcheddit). A missing or malformed focal thread is not reported as a successful empty result. HTTP 429 honors Retry-After (numeric or HTTP-date) and prevents new expansion calls during the cooldown. Unresolved IDs are kept under verified parent placeholders; if placement cannot be established, the expansion returns a retriable error rather than fabricating a parent. The original Free APK parser was inspected: kind 1 is a comment and kind 9 is a more placeholder. Its optional entry hook records IDs, parent IDs and depth without reparsing response bodies. Unknown layouts use a bounded, non-destructive four-MiB response peek instead. The separate award-data hook targets two specific reads in that parser and does not share the entry instruction window. Cached database rows not parsed by either route or very large fallback replies may still lack placement; that case deliberately requires retry/reopening the thread. A deleted comment not found through either focused route is not silently discarded.

Fix r/random now uses Sync Up's single HTTP interceptor rather than the Mix/HK URL and parser rewrites. RedditRand is still the existing default, but the third-party call is isolated from the authenticated Reddit client, uses timeouts and a bounded response, rejects redirects, and falls back to Reddit search. A gathered setting selects Reddit search alone; search stops on authentication errors/rate limits. The native APK's random parser expects data.children[0].data.subreddit, which the interceptor supplies. No additional selectable patch was created.

## Verification

This is source-only. APK decoding and bytecode-window inspection were performed; no bundle build, APK patch run, or device test was performed in this integration. Runtime centering behavior and interaction with other optional layout features still require device verification. Other upstream edge cases are not claimed complete.
