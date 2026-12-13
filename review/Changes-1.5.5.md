# Sync Unified 1.5.5

Archive, problem reporting, mirror and restore menu code now locate the binding call on the current mutable method and skip its optional result. Archive and report rows use temporary registers. The menu changes remain independently selectable.

Both report handlers use one injection helper. Each accepts its own labels and passes unclaimed taps to the previous handler. The sheet closes on a handled tap.

Both archive providers accept absolute HTTP(S) URLs with a parseable host and no user information. The archive action excludes hosts configured for included mirror patches regardless of scheme, case or port. This also excludes unrelated pages on the same host. A rejected link option is consumed without launching another action. The check does not follow redirects, resolve aliases or remove URL query parameters.

Source review only. Menu order, register allocation and tap handling remain unverified on device.
