package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.mature

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.api.redditCredentialsPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.mix.patches.reddit.sync.shared.settingsRowsHook
import app.morphe.patches.util.requireExtensionMethods
import org.w3c.dom.Element

private const val DIALOG = "Lapp/morphe/extension/syncforreddit/ui/mature/MatureContentDialog;"
private const val NOTICE = "Lapp/morphe/extension/syncforreddit/ui/mature/MatureNotice;"

private const val KEY = "sync_up_mature_content"
private const val ICON = "sync_up_ic_explicit"

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"
private const val ROW = "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncPreference"

/**
 * The row, in a category of its own straight after the one holding Sync's *Show NSFW content*,
 * under *Filters*, where Sync keeps everything else about NSFW posts.
 */
private val matureContentSettingsPatch = resourcePatch(
    description = "Adds the row that turns on mature content to Filters.",
) {
    execute {
        get("res/drawable/$ICON.xml").writeText(
            """<vector xmlns:android="http://schemas.android.com/apk/res/android"
                android:width="24dp" android:height="24dp"
                android:viewportWidth="24" android:viewportHeight="24"
                android:tint="?attr/colorControlNormal">
                <path android:fillColor="@android:color/white"
                    android:pathData="M19,3H5C3.9,3 3,3.9 3,5v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5C21,3.9 20.1,3 19,3zM19,19H5V5h14V19zM9,17h6v-2h-4v-2h4v-2h-4V9h4V7H9V17z"/>
            </vector>""".trimIndent(),
        )
        GatheredSettings.gather(
            "Mature content",
            "",
            ours = listOf(KEY),
            icon = ICON,
        )
        document("res/xml/cat_filters.xml").use { document ->
            val rows = document.getElementsByTagName("*")
            val nsfw = (0 until rows.length).map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:key") == "nsfw_preference" }
                ?: throw PatchException("Filters has no Show NSFW content row")
            val after = nsfw.parentNode as Element

            val category = document.createElement("PreferenceCategory")
            val header = document.createElement(CATEGORY_HEADER)
            header.setAttribute("app:categoryTitle", "Mature content")
            category.appendChild(header)
            val row = document.createElement(ROW)
            row.setAttribute("android:key", KEY)
            row.setAttribute("android:title", "Show mature content")
            row.setAttribute(
                "android:summary",
                "Review and change mature-content preferences for your Reddit account, " +
                    "with optional private community creation only if explicitly authorized.",
            )
            category.appendChild(row)
            after.parentNode.insertBefore(category, after.nextSibling)
        }
    }
}

@Suppress("unused")
val matureContentPatch = bytecodePatch(
    name = "Show mature content",
    description = "Explains Reddit’s mature-content notice and provides a confirmed account settings action under Filters.",
    default = true,
) {
    category("4. Feed")

    dependsOn(
        app.unified.credits.attributionPatch,
        settingsRowsHook,
        sharedExtensionPatch,
        interceptHttpRequests,
        redditCredentialsPatch,
        matureContentSettingsPatch,
    )

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$DIALOG->settle(Lpa/d;)V",
        )
        Fingerprint(definingClass = DIALOG, name = "isPatchIncluded", returnType = "Z", parameters = emptyList()).method.returnEarly(true)
        Fingerprint(definingClass = NOTICE, name = "isPatchIncluded", returnType = "Z", parameters = emptyList()).method.returnEarly(true)

    }
}
