package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.sheet

import app.mix.patches.reddit.sync.shared.settingsRowsHook
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.afterPostMenuBinding
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.postSheetBindingFingerprint
import app.morphe.patches.util.requireExtensionMethods

private const val EXT = "Lapp/morphe/extension/syncforreddit/ui/sheet/PostMenu;"
private const val ARRANGE = "arrange(Ljava/lang/Object;Landroid/view/View;)V"
private const val SHOWING = "showing(Ljava/lang/Object;)V"
private const val ROW = "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncPreference"
private const val CATEGORY = "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"

private val postMenuSettingsPatch = resourcePatch {
    execute {
        GatheredSettings.gather("Post menu", "Which rows a post's menu shows, and in what order",
            ours = listOf("sync_up_post_menu"), icon = "outline_more_vert_24")
        document("res/xml/cat_posts.xml").use { document ->
            val category = document.createElement("PreferenceCategory")
            category.appendChild(document.createElement(CATEGORY).apply {
                setAttribute("app:categoryTitle", "Post menu")
            })
            category.appendChild(document.createElement(ROW).apply {
                setAttribute("android:key", "sync_up_post_menu_rows")
                setAttribute("android:title", "Choose what the post menu shows")
                setAttribute("android:summary", "As Sync draws it")
            })
            document.documentElement.appendChild(category)
        }
    }
}

@Suppress("unused")
val postMenuPatch = bytecodePatch(
    name = "Choose the post menu's rows",
    description = "Reorder or hide known post menu actions and add dividers, without removing unknown actions.",
    default = true,
) {
    category("5. Interface")
    compatibleWith(*SyncForRedditCompatible)
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, postMenuSettingsPatch, settingsRowsHook)
    execute {
        requireExtensionMethods("$EXT->$ARRANGE", "$EXT->$SHOWING", "$EXT->settle(Lpa/d;)V")
        val built = postSheetBindingFingerprint.method
        val bound = built.afterPostMenuBinding()
        val start = Fingerprint(definingClass = "Ls9/f;", name = "m2",
            parameters = emptyList(), returnType = "V").method
        Fingerprint(definingClass = EXT, name = "isPatchIncluded", returnType = "Z",
            parameters = emptyList()).method.returnEarly(true)
        built.addInstructions(bound, "invoke-static/range { p0 .. p1 }, $EXT->$ARRANGE")
        start.addInstructions(0, "invoke-static/range { p0 .. p0 }, $EXT->$SHOWING")
    }
}
