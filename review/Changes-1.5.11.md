# Sync Unified 1.5.11

The baseline matched all 775 files in the 1.5.10 source archive. The public catalog is unchanged.

## Integration review

- Direct-dependencies.csv lists 256 named edges. No cycle appeared among the 183 declarations examined. This source scan excludes inline factories, including the predictive back manifest patch, client URL replacement and generated feed links. The custom feed factory depends on the shared feed implementation and its own links patch.
- Dynamic-hooks.csv covers 13 SyncHooks switches, nine ClientHooks switches and four numeric option getters. The Java declarations match the expected no-argument return types. Switch call sites include the corresponding shared dependency.
- Gradle project references for the shared library and two stub modules have local build scripts. The Morphe plugin, patcher, smali and library pins are unchanged. External artifacts and API compatibility were not verified.

## Source changes

- Center media in posts now marks the options object using its actual constructor receiver. A generated one-argument method owns the temporary boolean instead of overwriting a caller local.
- Comment dimensions recognize normal and jumbo body keys and check that the JSON getter receives that key. Backup migration, comment rendering, image dimensions and OkHttp installation share receiver lookup for ordinary and range invocations.
- The chat activities and receiver, font picker and web refresh service reuse matching manifest entries. Other attributes and nested filters are retained. Existing duplicate declarations are not deleted. Unused manifest helpers were removed.

This review did not run a build, patch an APK or execute tests. Other version-specific registers and offsets remain, including the HTML builder register in the post rendering hook.
