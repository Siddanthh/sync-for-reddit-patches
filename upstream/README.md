# Reviewing upstream changes

Run **python tools/upstreams.py check** from the project root with Python 3.10+ and Git. Read upstream-report/report.md and changes.json. Checking fetches branch tips into temporary bare repositories. It never checks out upstream code, changes patch sources or advances a baseline.

The first baseline uses Git blob IDs calculated from the eight supplied extracted archives. Original commit IDs were unavailable. Archive exclusions, line endings and export substitutions can cause first-run differences. Only file content and paths are compared. Mode-only changes and intermediate commits with no net file changes are omitted. A failed fetch fails the scan and needs a retry.

## Review procedure

1. Inspect the changed files at the reported revision. The commit link shows the tip only. After the first acceptance a comparison link is also available. The JSON file lists the exact before and after blob IDs.
2. Use patch-map.json to locate local declarations. Implementation names identify selected sources. Candidate paths also include alternative implementations and matching filenames. Directory matches are weaker hints. Check unmapped files for new features, renamed code and changes to shared extension helpers. Update the map when adding or retiring a patch.
3. Compare against review/Local-changes.csv, a frozen inventory of merged source files at 1.7.0. Same-name matches are clues, not proof of origin. Consult review/Shared-targets.csv and direct dependencies for other consumers, especially for initialization and comment recovery. Check injection order and register use before adopting a change. Keep existing defaults and modular selections unless explicitly changing them.
4. Port useful changes manually. Record skipped alternatives and reasons too. After reviewing **all** changes for a repository run the following locally, replacing REPO and SHA with its upstreams.json key and full reported revision.

    python tools/upstreams.py accept REPO SHA --note "Describe the changes adopted or skipped and why"

5. Review and commit upstreams.json and the corresponding baseline together with any local changes. Acceptance refuses a moved branch. Recheck before accepting if the branch has advanced.

## GitHub

Commit the workflow and tracking files to the default branch and enable Actions and Issues. The schedule is daily at 03:17 UTC (08:47 IST). A manual run is also available. Successful scans with changes open or refresh one bot issue. Keep discussion in comments because the body is generated. Unchanged reports leave the issue alone. Download the artifact from a recent run if an earlier artifact expired. Close the issue manually once reviewed. Closing before accepting will cause a new issue on the next scan. Failed scans require inspecting the workflow log and artifact. The workflow cannot push changes or accept updates.
