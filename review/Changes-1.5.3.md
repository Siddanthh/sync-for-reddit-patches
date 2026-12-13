# Sync Unified 1.5.3

The internal backupMapHook owns the single getAll result transform in Lpa/q;->i4()V. Private settings migration remains separate. Only Back up every setting populates the defaults table. With neither dependency selected the native backup method remains unchanged.

CompleteBackups.withDefaults now filters registered private keys even without a defaults table or after a merge exception. Existing stored values win over defaults. Automatic backups and problem reports use the same helper without repeating its filtering. Reports retain their additional redaction step. This change does not scrub existing backup files or identify unregistered secrets.

Source review only. No build or runtime tests.
