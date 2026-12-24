# Upstream integration — 24 December 2026

Based on the integration-1.9.0 RC2 source. Stable main remains untouched.

| Source | Reviewed revision | Status |
| --- | --- | --- |
| Mix | a7cd8e66626c6f4353ab569904144016872ec957 | Comment submission parser and uncertain outcome notification ported from 390c64d848d42be0ef24fff24e72967c35876a56. Mix-specific upload pipeline is not present here; its video-result marker is not injected. Unrelated RailOne/CI changes excluded. |
| Sync Up | 7affb4e8974950fe35f6f0b9018fb1d78f2f51a0 | Independent fixes plus style/navigation cluster reconciled at source level; font and predictive back work pending. |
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

## Pending

- Finish broader predictive back/window work with the existing startup-crash repair. BackWindows helper is included for the style's dependency, but is not activated yet.
- Integrate the pinned Google Sans Flex font into the existing Mix Custom fonts implementation without introducing a second typeface patch. Expressive uses Sync's existing typeface selection for now.
- Check the style and navigation bytecode hooks against the base APK and reconcile their shared targets; source merge alone cannot establish runtime compatibility.
- Review upstream file changes not covered by these isolated features, including prior 20 December outstanding work. The previous source-changing baselines have not been advanced.

Source review only. No Gradle or APK build/runtime test performed. Do not tag or publish this stage as a complete integration.
