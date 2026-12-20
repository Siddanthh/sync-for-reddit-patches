package app.morphe.patches.reddit.customclients.sync.syncforreddit.http.comments

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patcher.util.returnEarly

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/comments/FixMoreCommentsPatch;"

@Suppress("unused")
val fixMoreCommentsPatch = bytecodePatch(
    name = "Fix loading more comments",
    description = "Loads the comments behind a \"view more\" from the thread instead of the " +
            "endpoint Reddit stopped answering.",
    default = true
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("1. Essentials")

    dependsOn(sharedExtensionPatch, interceptHttpRequests)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        // The original Free APK passes (kind, JSON) as consecutive p1/p2 arguments
        // to PostParserHelper.a. At entry no scratch registers or branches are needed.
        // Handle unavailable award data hooks two independent reads inside this parser;
        // inserting at entry cannot change either fingerprint's matched instruction window.
        val parserClass = classDefByOrNull {
            it.type == "Lc9/c;" && it.sourceFile == "PostParserHelper.java"
        }
        val parser = parserClass?.let { target ->
            mutableClassDefBy(target).methods.singleOrNull {
                it.name == "a" && it.returnType == "V" &&
                    it.parameterTypes.map { parameter -> parameter.toString() } == listOf(
                        "Landroid/content/Context;", "I", "Lorg/json/JSONObject;",
                        "Ljava/util/ArrayList;", "I", "Z", "Z", "Ljava/lang/String;",
                    ) && it.implementation != null
            }
        }
        if (parser != null) {
            parser.addInstructions(0, "invoke-static/range {p1 .. p2}, " +
                "$EXTENSION_CLASS_DESCRIPTOR->rememberNative(ILorg/json/JSONObject;)V")
            Fingerprint(
                definingClass = EXTENSION_CLASS_DESCRIPTOR,
                name = "nativePlacementHook",
            ).method.returnEarly(true)
        }
    }
}
