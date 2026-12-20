package app.morphe.patches.reddit.customclients.sync.syncforreddit.http.comments

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.video.redditVideoPathPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/comments/PlayCommentVideoPatch;"

@Suppress("unused")
val playCommentVideoPatch = bytecodePatch(
    name = "Show videos posted in comments",
    description = "Draws a video posted in a comment in the comment, and plays it when tapped.",
    default = true
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("2. Media")
    dependsOn(redditVideoPathPatch, interceptHttpRequests)
    compatibleWith(*SyncForRedditCompatible)
    execute {
        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)
    }
}
