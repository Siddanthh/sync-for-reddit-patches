# Sync Unified 1.6.0

## Source freeze

The 107 public catalog rows match 1.5.11, including descriptions and defaults. The target remains Sync for Reddit Free 23.06.30-13:39. See [the upstream comparison](Upstream-coverage.md) for omitted functionality.

## Changes

- One fingerprint locates the bound post sheet for archive links, reporting and mirrors. Reporting and moderation share one selection fingerprint. Five copies of the selection option descriptor now share one definition. Separate translation and score checks retain feature-specific anchors.
- The player data source uses a patcher temporary instead of assuming the first unrelated register is free. Its constructor must accept Context. External URL handling uses a range call.
- Removed 22 unused Java imports and the unused Mix DOM helpers. Kept the six repeated stub classes in their respective compile-only modules. Existing extension package names stay stable for injected method descriptors.
- Removed four direct dependencies already guaranteed by the API and image hooks. The 252 recorded direct edges have no cycle. Inline factories are outside that graph.
- Simplified optional local Gradle composite configuration. Library versions, the upstream patch-list generation configuration, help resources and smali alignment remain unchanged.

## Remaining limits

No Gradle tasks, compilation, tests, APK patching or device checks were run for this release. Dependency resolution, external APIs and bytecode compatibility remain unverified. Some instruction windows depend on the target APK, particularly HTML rendering and inline image sizing. The historical audit files describe their named releases. See README for attribution and the catalog for current defaults.
