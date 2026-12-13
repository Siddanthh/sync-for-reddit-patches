# Sync Unified 1.5.4

Post and comment colors remain independent. Both use the same void text append and builder position lookup. Post formatters sharing one append now emit one span call. Conflicting register selections stop the patch instead of guessing. Comments still use the actual score receiver to distinguish the comment from its parent.

Mirrored score labels leave the original point string anchor intact. Author notes use the flair call and separator. Neither requires the color patches.

Translation and mirrored actions both receive the holder and comment at bind entry using range calls. A new bind invalidates deferred mirror button changes. Translation drops its previous click listener when unavailable. Manual restoration reads the model type from this fingerprint without inserting another handler there.

Source inspection only. No build, APK application or scrolling tests. Runtime register allocation and native button resets on reuse remain unverified.
