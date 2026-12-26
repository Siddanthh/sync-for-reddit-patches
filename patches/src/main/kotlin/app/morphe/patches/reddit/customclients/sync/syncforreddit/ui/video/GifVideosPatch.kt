package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.video

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patches.util.requireExtensionMethods

private const val GIFS = "Lapp/morphe/extension/syncforreddit/ui/video/GifVideos;"

@Suppress("unused")
val gifVideosPatch = bytecodePatch(
    name = "Scrub through GIFs",
    description = "Plays Reddit-hosted GIFs as seekable video when a matching signed MP4 is available.",
    default = true,
) {
    category("2. Media")
    dependsOn(app.unified.credits.attributionPatch, viewerVideoDispatchPatch, interceptHttpRequests)
    compatibleWith(*SyncForRedditCompatible)
    execute {
        requireExtensionMethods("$GIFS->video(Ljava/lang/String;)Ljava/lang/String;")
        Fingerprint(definingClass = GIFS, name = "isPatchIncluded").method.returnEarly(true)
    }
}
