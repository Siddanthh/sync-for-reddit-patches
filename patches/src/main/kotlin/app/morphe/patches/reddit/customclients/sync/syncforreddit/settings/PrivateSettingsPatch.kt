package app.morphe.patches.reddit.customclients.sync.syncforreddit.settings

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.swipe.applicationStartsFingerprint
import app.morphe.patches.util.requireExtensionMethods

private const val PRIVATE_SETTINGS =
    "Lapp/morphe/extension/syncforreddit/settings/PrivateSettings;"

private const val SWEEP_METHOD = "sweep(Landroid/content/Context;)V"

/**
 * Keeps this bundle's secrets out of Sync's settings files, and out of every backup.
 *
 * <p>**Any patch that stores a secret depends on this**, and registers the key in
 * `PrivateSettings`. Sync's own *Backup now* writes out every key in the settings file, so a
 * secret kept there is handed to anyone the reader shares a backup with — which is exactly what
 * happened to the translation keys.
 *
 * <p>Two things are done. As the app starts, a secret an older build left in any of Sync's files
 * is moved into a file of our own. And Sync's own backup is handed its settings without any
 * registered key in them, whether or not `Back up every setting` is applied.
 *
 * <p>Has no name, and so is not offered on its own.
 */
internal val privateSettingsPatch = bytecodePatch(
    description = "Keeps the secrets this bundle stores out of Sync's settings and its backups.",
) {
    // What a restore could not bring is said at the top of the settings.
    dependsOn(backupMapHook, settingsAlertsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$PRIVATE_SETTINGS->$SWEEP_METHOD",
        )

        applicationStartsFingerprint.method.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $PRIVATE_SETTINGS->$SWEEP_METHOD",
        )
    }
}
