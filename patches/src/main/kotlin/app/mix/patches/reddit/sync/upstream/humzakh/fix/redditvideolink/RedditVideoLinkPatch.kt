/*
 * Copyright 2026 humzakh, IMXEren.
 * https://github.com/humzakh/HK-Morphe-Patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.patches.reddit.sync.upstream.humzakh.fix.redditvideolink

import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.linkRouterPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.enableRoute
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.video.redditVideoPathPatch
import app.morphe.patcher.patch.patch

val redditVideoLinkPatch = patch(
    name = "Fix Reddit Video Links",
    description = "Fixes reddit video links (reddit.com/link/.../video) so they open in the native video player.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    dependsOn(linkRouterPatch, redditVideoPathPatch)
    compatibleWith(COMPATIBILITY_SYNC)
    execute { enableRoute("videos") }
}
