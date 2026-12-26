package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.swipe

import app.mix.patches.reddit.sync.shared.settingsRowsHook
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.util.requireExtensionMethods
import org.w3c.dom.Element

private const val EXT = "Lapp/morphe/extension/syncforreddit/ui/swipe/SwipeChoices;"
private const val ROW = "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncPreference"
private val stages = listOf("first", "second", "third")

private val swipeChoicesSettingsPatch = resourcePatch {
    execute {
        // Copy original native list rows onto the gathered screen too; the runtime
        // hides them only once the combined replacement is fully wired.
        GatheredSettings.gather("Swipe actions", "The three actions a long swipe steps through",
            ours = listOf("sync_up_post_swipe", "sync_up_comment_swipe"),
            theirs = listOf("post_navigation", "comment_navigation").flatMap { prefix ->
                stages.map { "${prefix}_$it" }
            }, icon = "swipe", asScreen = false)
        for ((file, prefix, key, title) in listOf(
            listOf("cat_posts.xml", "post_navigation", "sync_up_post_swipe_rows", "Swipe actions for posts"),
            listOf("cat_comments.xml", "comment_navigation", "sync_up_comment_swipe_rows", "Swipe actions for comments"),
        )) {
            document("res/xml/$file").use { document ->
                val nodes = document.getElementsByTagName("*")
                val all = (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
                val originals = stages.map { stage ->
                    all.firstOrNull { it.getAttribute("android:key") == "${prefix}_$stage" }
                        ?: throw PatchException("Missing native swipe preference $prefix $stage")
                }
                val row = document.createElement(ROW).apply {
                    setAttribute("android:key", key)
                    setAttribute("android:title", title)
                    setAttribute("android:summary", "Choose the three actions")
                }
                originals.first().parentNode.insertBefore(row, originals.first())
            }
        }
    }
}

@Suppress("unused")
val swipeChoicesPatch = bytecodePatch(
    name = "Choose swipe actions in one sheet",
    description = "Edit all three native post or comment swipe actions together, keeping their native choices and defaults.",
    default = true,
) {
    category("5. Interface")
    compatibleWith(*SyncForRedditCompatible)
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, swipeChoicesSettingsPatch, settingsRowsHook)
    execute {
        requireExtensionMethods("$EXT->settle(Lpa/d;)V")
        // Fail early if the native list preference API is different in another app build.
        for ((name, result, args) in listOf(
            Triple("V0", "[Ljava/lang/CharSequence;", emptyList<String>()),
            Triple("W0", "Ljava/lang/CharSequence;", emptyList<String>()),
            Triple("X0", "[Ljava/lang/CharSequence;", emptyList<String>()),
            Triple("Y0", "Ljava/lang/String;", emptyList<String>()),
            Triple("a1", "V", listOf("Ljava/lang/String;")),
        )) Fingerprint(definingClass = "Landroidx/preference/ListPreference;", name = name,
            returnType = result, parameters = args).method
        Fingerprint(definingClass = "Landroidx/preference/Preference;", name = "d",
            returnType = "Z", parameters = listOf("Ljava/lang/Object;")).method
        Fingerprint(definingClass = EXT, name = "isPatchIncluded", returnType = "Z",
            parameters = emptyList()).method.returnEarly(true)
    }
}
