/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.patches.shared.resource

import app.morphe.patcher.patch.document
import app.morphe.patcher.util.Document
import org.w3c.dom.Element

internal fun androidManifest(block: Document.() -> Unit) {
    document("AndroidManifest.xml").use { manifest -> manifest.block() }
}

/** Reuse a direct application child without disturbing its other attributes or filters. */
internal fun Document.syncComponent(tag: String, name: String, exported: Boolean = false): Element {
    val application = getElementsByTagName("application").item(0)
        ?: error("Sync manifest has no application element")
    val children = application.childNodes
    val component = (0 until children.length).asSequence()
        .mapNotNull { children.item(it) as? Element }
        .firstOrNull { it.tagName == tag && it.getAttribute("android:name") == name }
        ?: createElement(tag).also {
            it.setAttribute("android:name", name)
            application.appendChild(it)
        }
    component.setAttribute("android:exported", exported.toString())
    return component
}
