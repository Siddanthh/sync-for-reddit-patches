# Sync Unified 1.5.2

The redirect file picker and problem recorder both receive ComponentActivity results. Their request codes differ. The recorder now consumes a pending screen request once and clears it on stop. The delayed notification prompt checks that the same session is still active. Android returns a fixed request code, so a stale result arriving during a second pending screen request remains ambiguous.

Each recording clears its video start timestamp. Stop computes the clip duration and incident offset before waiting for logs. Debug settings are restored before the worker starts so an old worker cannot switch off logging in a new report.

Startup review found that the crash logger, private settings sweep, recording recovery and swipe watcher receive application context directly. Their injection order remains unchanged. Runtime ordering and Android callbacks remain untested.

Source only. Selection defaults unchanged.
