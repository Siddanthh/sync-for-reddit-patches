# Compatibility follow-up (source review)

This branch is based on v1.8.2 and is intended to be merged after the separately verified v1.9.0 recovery branch. It changes existing patches rather than adding new selected patches or changing defaults.

- **YouTube player fallback**: the `youtube-playback` option accepts `webview` (default), `external` (normal Android URL handling) or a specific Android package name. The preferred package is tried first, then Android's normal link handler. The existing embedded player remains the default.
- **Reddit video downloads**: incorporates TheLastWallaby's DASH manifest reader before the stock parser can reject incomplete metadata; supports namespace prefixes, missing bandwidth, single-file video/audio streams and silent video. Segmented downloads are not claimed to be supported.
- **Escaped link repair**: incorporates canonical Reddit URL normalization through the existing shared router, including share, short and media links. Unknown links and signed media query strings are preserved; profile subpages and sort time ranges are not flattened. Cold-start-only routing needs separate verification.
- **Comment sort labels**: keeps Reddit's usual Suggested behavior and adds the explicit selected sort to comment permalink requests where the stock app omits it. It does not add a new subreddit metadata network request.
- **Gallery repair**: recognizes expiring Reddit image URLs, uses a healthy source for an expired preview, and probes i.redd.it for otherwise recoverable expired images. Existing gallery item captions/outbound links are kept for repaired images. This is not a port of the separate authenticated refresh of gallery JSON, and does not replace expired video URLs.
- **Hidden profile history**: the existing patch already defaults to automatic archive history with a manual-only patch option; no duplicate implementation was added.
- **Inline image sizing**: the existing optional AfterSync patch and default inline-media patch have separate layout/rendering responsibilities. Further merging is deferred until the shared renderer can be checked on the APK.
- **Best post sort**: retains the existing menu behavior rather than forcing an app-wide default.

Adapted portions of the code are from [TheLastWallaby/revanced-redditsync](https://github.com/TheLastWallaby/revanced-redditsync) (GPL-3.0). See the preserved upstream notices and existing credits.

These changes have undergone source review only, not a full build, fingerprint application check, or on-device verification. Do not release this branch until the new hooks are checked against Sync Free v23.06.30-13:39. The previous successful 123-patch verification applies to the local v1.9.0 recovery tree, not to this follow-up.
