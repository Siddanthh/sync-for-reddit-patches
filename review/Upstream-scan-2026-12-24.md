# Upstream integration — 24 December 2026

Based on the integration-1.9.0 RC2 source. Stable main remains untouched.

| Source | Reviewed revision | Status |
| --- | --- | --- |
| Mix | a7cd8e66626c6f4353ab569904144016872ec957 | Comment submission parser and uncertain outcome notification ported from 390c64d848d42be0ef24fff24e72967c35876a56. Mix-specific upload pipeline is not present here; its video-result marker is not injected. Unrelated RailOne/CI changes excluded. |
| Sync Up | 7affb4e8974950fe35f6f0b9018fb1d78f2f51a0 | Selected independent fixes and options ported; style/navigation cluster remains pending. |
| Other six sources | Same tips as 20 December scan | No newer commits identified; prior open reconciliation still pending. |

## Included in this stage

- One comment submission patch, using native structured parsing plus bounded, host-checked normalization for compact successful comment/edit responses (preserving JSON metadata), and Mix's uncertain result notification. No new competing parser.
- Full-size ImgBB pictures via the existing HTTP interceptor.
- Feed header state restored after fold/rotation.
- Hidden previews and media badges: runtime defaults keep the original look; both are selectable through the gathered settings.
- Shaped haptics: move vibration dispatch off the drawing thread, cache capability checks and fix the upstream initial timestamp overflow. Existing patch defaults and haptic switches unchanged.

## Pending

- Review the upstream style abstraction, Expressive, all existing Glass enhancements, new flair-list fallback/emoji renderer, drag-reorder button editor, comment navigation bar, full predictive back/window work and remaining haptics integration together with the existing unified fingerprints, defaults, fonts, and navigation code.
- Review upstream file changes not covered by these isolated features, including prior 20 December outstanding work. The previous source-changing baselines have not been advanced.

Source review only. No Gradle or APK build/runtime test performed. Do not tag or publish this stage as a complete integration.
