package app.syncit.patches.sync.extension

import app.mix.patches.reddit.sync.settings.ExtrasPage
import app.mix.patches.reddit.sync.extension.syncPreferencesPatch
import app.mix.patches.reddit.sync.settings.define
import app.mix.patches.reddit.sync.settings.settingsPatch
import app.mix.patches.reddit.sync.settings.settingsXml
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val PREFIX = "com.laurencedawson.reddit_sync.ui.preferences.defaults."
private const val SETTINGS = "Lapp/morphe/extension/syncforreddit/settings/SyncUpSettings;"
private const val BRIDGE = "Lapp/syncit/extension/RuntimeSettings;"
private const val XML = "res/xml/morphe_appearance.xml"

internal val appearanceSettingsPagePatch = patch {
    dependsOn(settingsPatch, syncPreferencesPatch, settingsXml("morphe_appearance.xml"))
}

internal val runtimeSettingsPatch = patch {
    dependsOn(sharedExtensionPatch, appearanceSettingsPagePatch)
    execute {
        val bridge = mutableClassDefBy(BRIDGE)
        val flags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value
        bridge.define("enabled", listOf("Ljava/lang/String;"), "Z", """
            const/4 v0, 0x0
            invoke-static {p0, v0}, $SETTINGS->flag(Ljava/lang/String;Z)Z
            move-result v0
            return v0
        """.trimIndent(), flags)
        bridge.define("number", listOf("Ljava/lang/String;", "I"), "I", """
            invoke-static {p0, p1}, $SETTINGS->number(Ljava/lang/String;I)I
            move-result v0
            return v0
        """.trimIndent(), flags)
    }
}

/** Only patches that execute contribute rows, even when the bundle is manually customized. */
internal fun appearanceSwitch(key: String, title: String, summary: String, activity: Boolean = false) {
    document(XML).use { doc ->
        val root = doc.documentElement
        val group = if (activity) "Commenter activity" else "Appearance"
        val categories = root.getElementsByTagName("PreferenceCategory")
        val categoryKey = if (activity) "unified_activity_category" else "unified_appearance_category"
        val category = (0 until categories.length).map { categories.item(it) as Element }
            .firstOrNull { it.getAttribute("android:key") == categoryKey }
            ?: doc.createElement("PreferenceCategory").apply {
                setAttribute("android:key", categoryKey)
                appendChild(doc.createElement(PREFIX + "CategoryHeaderPreference").apply {
                    setAttribute("app:categoryTitle", group)
                })
                if (activity || categories.length == 0) root.appendChild(this)
                else root.insertBefore(this, categories.item(0))
            }
        category.appendChild(doc.createElement(PREFIX + "SyncCheckBoxPreference").apply {
            setAttribute("android:key", key)
            setAttribute("android:title", title)
            setAttribute("android:summary", summary)
            setAttribute("android:defaultValue", "false")
        })
    }
    ExtrasPage.APPEARANCE.register()
}

internal fun activityList(key: String, title: String, default: String, values: List<String>, labels: List<String>) {
    require(values.size == labels.size && default in values)
    document("res/values/arrays.xml").use { doc ->
        listOf(key + "_values" to values, key + "_labels" to labels).forEach { (name, entries) ->
            doc.documentElement.appendChild(doc.createElement("string-array").apply {
                setAttribute("name", name)
                for (entry in entries) appendChild(doc.createElement("item").apply { textContent = entry })
            })
        }
    }
    document(XML).use { doc ->
        val categories = doc.documentElement.getElementsByTagName("PreferenceCategory")
        val category = (0 until categories.length).map { categories.item(it) as Element }
            .single { it.getAttribute("android:key") == "unified_activity_category" }
        category.appendChild(doc.createElement(PREFIX + "SyncListPreference").apply {
            setAttribute("android:key", key)
            setAttribute("android:title", title)
            setAttribute("android:entries", "@array/${key}_labels")
            setAttribute("android:entryValues", "@array/${key}_values")
            setAttribute("android:defaultValue", default)
            setAttribute("android:dependency", "morphe_appearance_comment_activity")
        })
    }
}
