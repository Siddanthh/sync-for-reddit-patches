/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.patches.reddit.sync.fixes

import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.replaceStrings
import app.morphe.patcher.string
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.enableRoute
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.linkRouterPatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val ROUTER = "Lapp/morphe/extension/syncforreddit/LinkRouter;"
private const val PROFILE_URL = """http(s)*://(www\.|m\.)*reddit\.com/u(ser)*/([\.\+a-zA-Z0-9_-])+"""

private object OpenProfileFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    parameters = listOf("Landroid/content/Context;", "Ljava/lang/String;"),
    returnType = "V",
    strings = listOf("Opening profile link: "),
    custom = { _, clazz -> clazz.sourceFile == "LinkHandler.java" },
)

@Suppress("unused")
val fixProfileLinksPatch = patch(
    name = "Fix profile links",
    description = "Opens usernames ending with a hyphen in Sync and prevents deleted-author links from opening the browser.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch, linkRouterPatch)
    compatibleWith(COMPATIBILITY_SYNC)

    execute {
        replaceStrings(
            string("""$PROFILE_URL(\b|/|\?)""", StringComparisonType.EQUALS) to
                """$PROFILE_URL(\b|${'$'}|/|\?)""",
        )
        enableRoute("profiles")
        // LinkHelper already delegates to the shared router. Only the other native entry
        // needs its own hook, for author actions that call LinkHandler directly.
        OpenProfileFingerprint.method.apply {
            addInstructions(0, """
                invoke-static/range {p1 .. p1}, $ROUTER->deletedProfile(Ljava/lang/String;)Z
                move-result t0
                if-eqz t0, :open
                return-void
            """.trimIndent(), ExternalLabel("open", getInstruction(0)))
        }
    }
}
