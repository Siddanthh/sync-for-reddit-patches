# Sync Unified 1.5.7

The Gfycat redirect and deleted-media recovery paths share one 128-entry cache of public RedGifs URLs. Complete media entries expire after 15 minutes. Only HTTP 404 and 410 are cached as missing for one hour. A late miss cannot evict a live result. Incomplete results may serve the current request but do not block a subsequent lookup. Concurrent cold requests can still overlap. Each transport retains its own token handling.

The recovery interceptor preserves successful Gfycat videos. On the regular client, poster fallback only runs for recognized image filenames. A failed Reddit thumbnail download can continue to first-frame extraction unless canceled. RedGifs recovery builds fresh metadata and media requests and preserves the playback Range header.

Imgur cards can now use a full-size source after either a direct 404 or a removal placeholder. The ordered candidate set drops duplicate URLs and skips non-images and recognized removal notices. Successful stills returned for video cards are retained.

All patch switches and defaults are unchanged. No compilation, APK patching, network or playback tests were run.
