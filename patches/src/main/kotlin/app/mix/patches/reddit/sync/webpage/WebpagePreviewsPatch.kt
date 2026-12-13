/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.patches.reddit.sync.webpage

import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.mix.patches.reddit.sync.shared.installOkHttpInterceptor
import app.morphe.patcher.patch.patch

private const val WEBPAGE = "Lapp/mix/extension/syncforreddit/media/preview/WebpagePreviewInterceptor;"

@Suppress("unused")
val webpagePreviewsPatch = patch(
    name = "Fix webpage previews",
    description = "Recovers broken webpage preview images from their own Open Graph metadata.",
    default = false
) {
    dependsOn(app.unified.credits.attributionPatch)
    dependsOn(app.mix.patches.reddit.sync.shared.imageClientHook)
    compatibleWith(COMPATIBILITY_SYNC)

    execute {
        installOkHttpInterceptor(WEBPAGE)
    }
}
