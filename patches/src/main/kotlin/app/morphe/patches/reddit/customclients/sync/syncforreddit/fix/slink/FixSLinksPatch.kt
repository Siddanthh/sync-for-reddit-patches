package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patches.reddit.customclients.SET_ACCESS_TOKEN_METHOD
import app.morphe.patches.reddit.customclients.fixSLinksPatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible

const val EXTENSION_CLASS_DESCRIPTOR = "Lapp/morphe/extension/syncforreddit/FixSLinksPatch;"

@Suppress("unused")
val fixSLinksPatch = fixSLinksPatch(
    extensionPatch = linkRouterPatch,
) {
    compatibleWith(*SyncForRedditCompatible)

    execute {
        enableRoute("shares")

        // region Patch set access token.

        setAuthorizationHeaderFingerprint.method.addInstruction(
            0,
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$SET_ACCESS_TOKEN_METHOD",
        )

        // endregion
    }
}
