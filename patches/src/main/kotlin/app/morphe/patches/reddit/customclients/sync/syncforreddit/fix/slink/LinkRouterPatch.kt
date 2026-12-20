package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch

private const val ROUTER = "Lapp/morphe/extension/syncforreddit/LinkRouter;"

internal fun enableRoute(feature: String) {
    Fingerprint(definingClass = ROUTER, name = feature, returnType = "Z", parameters = emptyList())
        .method.returnEarly(true)
}

internal val linkRouterPatch = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        linkHelperOpenLinkFingerprint.method.apply {
            addInstructions(0, """
                invoke-static/range {p3 .. p3}, $ROUTER->normalized(Ljava/lang/String;)Ljava/lang/String;
                move-result-object t0
                move-object/16 p3, t0
                invoke-static/range {p3 .. p3}, $ROUTER->consumed(Ljava/lang/String;)Z
                move-result t0
                if-eqz t0, :rewrite_link
                return t0
                :rewrite_link
                invoke-static/range {p3 .. p3}, $ROUTER->rewrite(Ljava/lang/String;)Ljava/lang/String;
                move-result-object t0
                move-object/16 p3, t0
            """.trimIndent())
        }
    }
}
