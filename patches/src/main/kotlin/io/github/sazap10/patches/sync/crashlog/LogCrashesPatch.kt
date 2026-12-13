package io.github.sazap10.patches.sync.crashlog

import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.swipe.applicationStartsFingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.patch
import io.github.sazap10.patches.sync.shared.SyncCompatibility

private const val CRASH_LOGGER = "Lio/github/sazap10/extension/sync/CrashLogger;"

@Suppress("unused")
val logCrashesPatch = patch(
    name = "Log crashes",
    description = "Writes every crash to a text file in Download/SyncCrashes, so crashes can be reported without adb.",
    default = false,
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(*SyncCompatibility.SyncForReddit)

    dependsOn(io.github.sazap10.patches.sync.shared.syncRuntime)

    execute {
        applicationStartsFingerprint.method.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $CRASH_LOGGER->install(Landroid/content/Context;)V",
        )
    }
}
