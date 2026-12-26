package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.nav.bottomBarDressesItselfFingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.nav.railDressesItselfFingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.style.fabIsColoredFingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.style.callBeforeEachReturn
import app.morphe.patches.util.requireExtensionMethods

private const val HOOKS = "Lapp/mix/extension/syncforreddit/shared/SyncHooks;"

/** Both consumers share one native exit, with item choices applied before bar appearance. */
internal val navigationAppearanceHook = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        requireExtensionMethods("$HOOKS->bottomDressed(Landroid/view/View;)V",
            "$HOOKS->railDressed(Landroid/view/View;)V")
        bottomBarDressesItselfFingerprint.method.callBeforeEachReturn(
            "invoke-static/range {p0 .. p0}, $HOOKS->bottomDressed(Landroid/view/View;)V")
        railDressesItselfFingerprint.method.callBeforeEachReturn(
            "invoke-static/range {p0 .. p0}, $HOOKS->railDressed(Landroid/view/View;)V")
    }
}

internal val fabAppearanceHook = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        requireExtensionMethods("$HOOKS->fabColored(Landroid/view/View;)V")
        fabIsColoredFingerprint.method.callBeforeEachReturn(
            "invoke-static/range {p0 .. p0}, $HOOKS->fabColored(Landroid/view/View;)V")
    }
}

internal val commentNavigationHook = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        requireExtensionMethods("$HOOKS->commentsShown(Ljava/lang/Object;Landroid/view/View;)V")
        Fingerprint(
            definingClass = "Lcom/laurencedawson/reddit_sync/ui/fragments/CommentsFragment;",
            name = "o2",
            parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
            returnType = "V",
        ).method.addInstruction(0,
            "invoke-static/range {p0 .. p1}, $HOOKS->commentsShown(Ljava/lang/Object;Landroid/view/View;)V")
    }
}
