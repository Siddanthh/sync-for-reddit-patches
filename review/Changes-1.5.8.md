# Sync Unified 1.5.8

Fix loading more comments retains priority over web load-more. Deleted-content recovery still runs on the resulting response. No second replay was added.

The focused thread loader now collects each worker's return value instead of sharing a mutable result array. The 30-second batch deadline covers submission and waiting. Timeout and interruption cancel outstanding calls. A malformed single listing no longer becomes an empty success. Form decoding is shared with the web path.

Rebuilt responses drop stale content and cache validators. Thread and listing restoration pass through responses without a body.

Web load-more checks the account and session again after the POST, consumes the complete response envelope and rejects reported errors. A valid empty things array remains allowed. Ordinary web replay retains the original response if the account or session changes. These checks can discard a legitimate response if a session cookie rotates mid-request.

Catalog and defaults unchanged. Source inspection only. No builds or runtime tests.
