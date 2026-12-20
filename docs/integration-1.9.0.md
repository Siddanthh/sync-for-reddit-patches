# 1.9.0 source integration

The local recovery tree (eight restored features and the earlier selected defaults) and the two compatibility/runtime-settings follow-up commits are integrated. The inventory now contains 137 selectable patches: 132 included and five opt-in.

## Media renderer

Compared the shared preview parser, span draw/measure paths and post holder with the original Free v23.06.30-13:39 APK. AfterSync and Sync Up both modified the preview parser and EmoteImageSpan draw method. The alternative AfterSync hooks are removed; the shared renderer now accepts metadata-backed width-only previews, preserves non-height URL parameters, recovers image ratios by Reddit media ID and URL, caps unusually large rendered images, fits tracked images without stretching and supplies an animated Giphy fallback when measurement is not ready. The native post-body render receives the available width via a separate width fix. The existing inline media size setting applies to previews when the user activates inline media; the old fixed 160 dp preview cap is not forced on every image.

AfterSync's independent enlarged-emote behavior is a separate patch with an Appearance and activity switch (off by default). Center media in posts shares Sync Up's draw hook and widens only picture spans, preserving the native left-aligned touch layout; the old AlignmentSpan fallback for five other span types was excluded because it could misalign touch targets. The known upstream comment marker is retained. Unknown preview ratios fall back to the existing link path rather than assuming a square. These design choices prioritize preserving normal layout when options are disabled. The exact preview bytecode window is guarded; unrecognized layouts retain the existing parser.

## Upstream update

Sync Up dev8 (d2c05dd) changes GlassLook.java to invalidate its outline only when the shape or bounds change. Adopted that change. This is not a completed new scan of all eight upstreams; baseline revisions are not advanced.

## Verification

This is source-only. APK decoding and bytecode-window inspection were performed; no bundle build, APK patch run, or device test was performed in this integration. Runtime centering behavior and interaction with other optional layout features still require device verification. Other upstream edge cases are not claimed complete.
