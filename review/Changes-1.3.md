# Sync Unified 1.3

The public catalog remains modular. The 64 enabled and 45 disabled selections preserve the previous merge, including its departures from upstream. No Gradle build, APK patching, installation or tests were performed.

## Controls

| Patch | Where | Options and defaults |
| --- | --- | --- |
| Restore deleted content | Patch options | Archive record and JSON lifetime 1–1440 minutes (60). Timeout retries for retryable archive listings 0–3 (2). Existing disk records keep their original expiry. Memory hits now expire too. Misses use shorter lifetimes. Wayback file policy is unchanged. |
| Show commenter's top subreddits | Patch options | 1–5 communities (3), 1–168 hours in memory (24). Errors remain cached for 30 minutes. Recycled headers are unbound before skipping missing authors. Case variants share a lookup. |
| Add archive links to menus | Patch options | Wayback Machine, archive.today, post menu and link menu can be disabled individually. All four default on. |
| Keyword filter matching | Sync Filters | Case sensitivity defaults off. The compiled filter cache tracks the actual keyword list, disabled set and flags together. Regex inline modifiers can still override case. |

## Hooks and implementation

- SyncHooks.kt owns the single settings insertion. SyncHooks.java calls selected handlers in order for credentials, PIN, automatic backup, S3, alerts, inline media, reporting, Instagram and X. Callbacks still own their rows. Flags are rewritten in the APK and default to false.
- The former feed code found native archived and locked calls that mirror rendering could already have replaced. One shared dependency now replaces each call once. The feed check uses its current argument, eliminating the cross-row marker variable. External URL dispatch prefers a changed custom feed URL, then checks mirrors. These hooks target the free version described in README.
- ClientHooks avoids repeated registration on the same OkHttp builder. Interceptor ordering stays as in 1.2. Other libraries and standalone HTTP clients retain their own behavior.
- Focused comment pages reconcile continuation IDs after gathering. Delivered IDs and repeated children under one parent are removed while empty special placeholders are preserved. This does not reconstruct missing ancestors or retry every missing reply.
- Video quality skips unsupported groups, handles absent width and ignores stale override indexes. Downloads ignore blank DASH URLs, use MIME fallback and retain the highest bandwidth within a set without sorting.

## Boundaries

Translation provider selection, target language and cache controls already exist. Web sessions already include identity checks, expiry handling and manual clearing. Existing menu IDs, independent comment draw stages, application lifecycle and navigation hooks were left separate. Shared-targets.csv distinguishes these from consolidated hooks. Inspect settings population, feed badges, comment expansion and account switches on device before relying on them.

Deferred changes include new gallery refresh requests, full comment tree reconstruction, network-based playback policy, download destinations, persistent feed tracking, automatic session renewal, global log capture, cloud filter exchange, animated media network controls, collapsible highlights, per-element typography and new on-demand activity gestures. These require additional lifecycle, storage, UI or network behavior. No new cross-account cache, shared session manager or universal renderer was introduced.
