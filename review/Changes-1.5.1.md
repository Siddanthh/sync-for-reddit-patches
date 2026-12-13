# Sync Unified 1.5.1

- Comment and post lookups by ID use the per-record archive cache. A partial batch response can no longer hide a missing record beyond its retry window. A late miss preserves a valid positive comment entry. Oversized records may require another fetch.
- Weekly stats and highlights cache pages separately per account and subreddit. Successful loads expire after ten minutes and failures retry after 30 seconds. These features require an active Reddit web session. Queued work checks the selected account before loading.
- Account preferences now read and update the cached name and store under one lock. Explicit account lookups retain the requested name during a switch.
- The Extras navigation entry is registered once when feature pages are present. The five pages keep their own keys.
- Source review only. No build or runtime tests. Patch selection defaults remain unchanged from 1.5.
