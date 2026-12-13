package io.github.sazap10.patches.sync.shared

import app.morphe.patcher.patch.patch

internal val syncRuntime = patch {
    extendWith("extensions/sync.mpe")
}
