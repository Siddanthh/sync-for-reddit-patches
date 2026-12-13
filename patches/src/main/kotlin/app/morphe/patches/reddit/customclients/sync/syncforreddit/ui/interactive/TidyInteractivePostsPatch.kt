package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.interactive

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.polls.postBodyHook
import app.mix.patches.reddit.sync.shared.enableSyncHook

@Suppress("unused")
val tidyInteractivePostsPatch = bytecodePatch(
    name = "Tidy interactive posts",
    description = "Replaces unsupported interactive posts with a short explanation and a link.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("6. Text")

    dependsOn(postBodyHook)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        enableSyncHook("Interactive")
    }
}
