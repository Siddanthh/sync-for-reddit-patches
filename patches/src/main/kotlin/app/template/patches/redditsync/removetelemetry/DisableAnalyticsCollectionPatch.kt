package app.template.patches.redditsync.removetelemetry

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

/** Startup flags adapted from sazap10/sync-patches and AfterSync. */
internal val disableAnalyticsCollectionPatch = resourcePatch {
    compatibleWith(app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible)
    execute {
        document("AndroidManifest.xml").use { doc ->
            val application = doc.getElementsByTagName("application").item(0) as? Element
                ?: error("Missing application in AndroidManifest.xml")
            val children = application.childNodes
            for (key in listOf("firebase_analytics_collection_enabled", "firebase_crashlytics_collection_enabled")) {
                val entries = (0 until children.length).map { children.item(it) }.filterIsInstance<Element>()
                    .filter { it.tagName == "meta-data" && (it.getAttributeNS(ANDROID_NS, "name") == key ||
                        it.getAttribute("android:name") == key) }
                val flag = entries.firstOrNull() ?: doc.createElement("meta-data").also {
                    it.setAttributeNS(ANDROID_NS, "android:name", key)
                    application.appendChild(it)
                }
                entries.drop(1).forEach { application.removeChild(it) }
                flag.removeAttribute("android:resource")
                flag.setAttributeNS(ANDROID_NS, "android:value", "false")
            }
        }
    }
}
