# Sync Unified 1.5.9

Diagnostics and Keyword filter matching now declare syncPreferencesPatch directly. The preference hook imports the shared extension dependency. Standalone selections use the same account accessor as combined selections. No existing global values are copied into accounts.

Default initialization runs once per preference store under a per-store lock. Failed initialization can be retried. Removing a Morphe key or receiving a clear notification invalidates the cached state. Missing persistent defaults are reapplied on the next read. Existing user values are left alone.

The reset list preserves first-seen order, skips missing optional XML and deduplicates keys. Nonpersistent actions are excluded from default initialization. The backup migration hook reads the JSON constructor receiver for both regular and range calls.

The six Extras XML templates were inspected for duplicate literal keys. Dynamic rows depend on selected patches. No unreferenced settings helper was identified for deletion. The 107 public patch entries and selection defaults are unchanged. Source review only, without compilation or runtime testing.
