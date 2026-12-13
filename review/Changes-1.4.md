# Sync Unified 1.4 source review

## Selection and dependencies

All 107 names and declared selections match 1.3.2. There are 65 true and 42 false entries. Dependencies can include a patch that is individually off.

- Show subreddit weekly stats → subredditPagePatch → Use Reddit web session. This chain already existed in 1.3.2. The session patch adds cookie handling and background refresh support. Highlights uses the same path. Chat and About/Wiki also request web sessions.
- Restore deleted content → manualCommentHooks → Unlock Sync Ultra and removal metadata. Runtime modes share these hooks.
- Log crashes and both Target SDK 36 helper patches now depend on a single internal syncRuntime, which attaches sync.mpe once. Neither feature selects the other.
- Show polls and Tidy interactive posts select postBodyHook independently. Interactive text is processed before poll markup. Both flags default off inside the extension until selected. The preview column still has separate handling.

Dependencies.csv lists source declarations and direct dependency expressions, including factory arguments where visible. It is not an execution order or a full transitive graph. Shared-targets.csv retains historical fingerprint names in its baseline column.

## Fingerprints and register handling

- Removed redundant body and startup fingerprints. Removed unused commentMenuFingerprint, videoSourceFingerprint, PreloadAllowedFingerprint and OriginalUserAgentFingerprint. Retained dynamically loaded resources and extension classes where a plain text search cannot establish safe removal.
- The shared body hook requires ContentValues.put(String,String) with the processed key in the expected key register. Sites are collected before reverse-order edits. Other body writes are untouched.
- Post image sizing reads the view and options at the render call, checks the parent type, and uses temporary registers. Inline drawable sizing reads the actual invoke registers. Converter edits check their instruction windows before removal. Missing or invalid image dimensions fall back to the available data.
- Weekly header construction uses temporary registers and range calls for parameters. Startup callbacks share a fingerprint and use range calls. Their relative execution order and interactions with other startup code remain unverified.

## Evidence and limits

Extension-calls.csv compares 247 distinct source file, owner, name and descriptor combinations to static Java declarations. All matched in the source scan. The scan expands simple string constants. It cannot resolve all generated descriptors, reflection, dynamic dispatch, or bytecode after shrinking. All 13 SyncHooks switches have a Kotlin enabling site. These findings do not establish that every combination works.

This is a source-only revision. No compilation, patch run, APK installation or tests were performed. Register allocation, branch targets, UI lifecycle, archive responses and native menu coexistence remain unverified. The most version-sensitive changes are the HTML converter instruction windows, the post render call and the subreddit header. The historical inventory files include references to removed code.
