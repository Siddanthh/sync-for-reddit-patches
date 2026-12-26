package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.previews

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.smali.ExternalLabel
import app.mix.patches.reddit.sync.settings.define
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/previews/AlbumPeek;"
private const val OPENED = "opened(Ljava/lang/Object;Lxa/d;Landroid/widget/RelativeLayout;)V"
private const val TOUCHED = "touched(Landroid/app/Activity;Landroid/view/MotionEvent;)V"

private const val PEEK = "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/ImagePeekDialogFragment;"
private const val PEEK_LAYOUT =
    "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/ImagePeekDialogFragment\$f;"
private const val BASE_ACTIVITY = "Lcom/laurencedawson/reddit_sync/ui/activities/BaseActivity;"

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"
private const val CHECK_BOX =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncCheckBoxPreference"
private const val KEY = "sync_up_peek_album_swipe"

/** The switch, in a category of its own straight after Sync's *Peeking*. */
private val albumPeekSettingsPatch = resourcePatch(
    description = "Adds the album peek's setting to Images.",
) {
    execute {
        GatheredSettings.gather(
            "Peeking at a gallery",
            "Slide a held finger to see a gallery's other pictures",
            ours = listOf(KEY),
            icon = "outline_image_24",
        )
        document("res/xml/cat_images.xml").use { document ->
            val headers = document.getElementsByTagName(CATEGORY_HEADER)
            val peeking = (0 until headers.length).map { headers.item(it) as Element }
                .firstOrNull { it.getAttribute("app:categoryTitle") == "Peeking" }
                ?.parentNode as? Element
                ?: throw PatchException("Sync no longer has a Peeking category")
            val category = document.createElement("PreferenceCategory")
            document.createElement(CATEGORY_HEADER).let { header ->
                header.setAttribute("app:categoryTitle", "Peeking at a gallery")
                category.appendChild(header)
            }
            document.createElement(CHECK_BOX).let { row ->
                row.setAttribute("android:key", KEY)
                row.setAttribute("android:title", "Slide through a gallery")
                row.setAttribute("android:summary", "While holding a gallery to peek at it, " +
                        "slide your finger sideways or vertically near the screen edge to see its other pictures. Needs Peek media")
                row.setAttribute("android:defaultValue", "true")
                category.appendChild(row)
            }
            peeking.parentNode.insertBefore(category, peeking.nextSibling)
        }
    }
}

@Suppress("unused")
val albumPeekPatch = bytecodePatch(
    name = "Slide through a gallery while peeking",
    description = "While holding a gallery to peek at it, sliding the finger sideways shows its " +
            "other pictures, with a small label saying which one is showing.",
    default = true,
) {
    category("2. Media")

    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, interceptHttpRequests, albumPeekSettingsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$OPENED",
            "$EXTENSION_CLASS_DESCRIPTOR->$TOUCHED",
            "$EXTENSION_CLASS_DESCRIPTOR->skipRelease(Ljava/lang/Object;)Z",
            "$EXTENSION_CLASS_DESCRIPTOR->showNative(Ljava/lang/Object;Ljava/lang/String;)Z",
        )
        Fingerprint(definingClass = EXTENSION_CLASS_DESCRIPTOR, name = "isPatchIncluded")
            .method.returnEarly(true)

        val dialog = mutableClassDefBy(PEEK)
        val image = "Lcom/laurencedawson/reddit_sync/ui/views/images/CustomImageView;"
        val root = "Landroid/widget/RelativeLayout;"
        val fields = mapOf("E0" to "Lxa/d;", "mRootView" to root, "mImageView" to image,
            "mProgressBar" to "Landroid/widget/ProgressBar;", "mErrorMessage" to "Landroid/widget/TextView;")
        if (fields.any { (name, type) -> dialog.fields.none { it.name == name && it.type == type } } ||
            dialog.methods.none { it.name == "V3" && it.parameterTypes == listOf("Ljava/lang/String;") && it.returnType == "V" } ||
            dialog.methods.none { it.name == "T3" && it.parameterTypes.isEmpty() && it.returnType == "Z" }) {
            throw PatchException("Sync's peek fields or loader have changed")
        }
        val layoutClass = mutableClassDefBy(PEEK_LAYOUT)
        if (layoutClass.fields.none { it.name == "a" && it.type == PEEK }) {
            throw PatchException("Sync's peek no longer knows its fragment")
        }
        val layout = layoutClass.methods.singleOrNull { it.name == "onGlobalLayout" && it.parameterTypes.isEmpty() && it.returnType == "V" }
            ?: throw PatchException("Sync's peek no longer lays itself out")
        if (layout.implementation!!.registerCount < 4) throw PatchException("Not enough peek locals")
        // Dead locals at entry. The existing Fix image peek patch edits a later V3 invocation.
        layout.addInstructions(0, """
            move-object/from16 v0, p0
            iget-object v0, v0, $PEEK_LAYOUT->a:$PEEK
            iget-object v1, v0, $PEEK->E0:Lxa/d;
            iget-object v2, v0, $PEEK->mRootView:$root
            invoke-static { v0, v1, v2 }, $EXTENSION_CLASS_DESCRIPTOR->$OPENED
        """)
        val dispatch = mutableClassDefBy(BASE_ACTIVITY).methods.singleOrNull {
            it.name == "dispatchTouchEvent" && it.parameterTypes == listOf("Landroid/view/MotionEvent;") && it.returnType == "Z"
        } ?: throw PatchException("Sync no longer handles peek touches itself")
        dispatch.addInstructions(0, "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS_DESCRIPTOR->$TOUCHED")

        val release = dialog.methods.singleOrNull { it.name == "Y3" && it.parameterTypes == listOf("F", "F") && it.returnType == "V" }
            ?: throw PatchException("Sync's peek release action changed")
        release.addInstructionsWithLabels(0, """
            invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS_DESCRIPTOR->skipRelease(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :native
            return-void
        """, ExternalLabel("native", release.getInstruction(0)))

        // A native image loader replaces its previous Glide request. Reset its error/visibility
        // state before loading another page. Keep F0 and native actions unchanged.
        if (dialog.methods.any { it.name == "syncUpPeekPage" }) throw PatchException("Peek page bridge already exists")
        dialog.define("syncUpPeekPage", listOf("Ljava/lang/String;"), "Z", """
            invoke-virtual { p0 }, $PEEK->T3()Z
            move-result v0
            if-eqz v0, :closed
            iget-object v0, p0, $PEEK->mErrorMessage:Landroid/widget/TextView;
            const/16 v1, 0x8
            invoke-virtual { v0, v1 }, Landroid/view/View;->setVisibility(I)V
            const/4 v1, 0x0
            iget-object v0, p0, $PEEK->mProgressBar:Landroid/widget/ProgressBar;
            invoke-virtual { v0, v1 }, Landroid/view/View;->setVisibility(I)V
            iget-object v0, p0, $PEEK->mImageView:$image
            invoke-virtual { v0, v1 }, Landroid/view/View;->setVisibility(I)V
            invoke-virtual { p0, p1 }, $PEEK->V3(Ljava/lang/String;)V
            const/4 v0, 0x1
            return v0
            :closed
            const/4 v0, 0x0
            return v0
        """.trimIndent())
        mutableClassDefBy(EXTENSION_CLASS_DESCRIPTOR).define("showNative", listOf("Ljava/lang/Object;", "Ljava/lang/String;"), "Z", """
            instance-of v0, p0, $PEEK
            if-eqz v0, :none
            check-cast p0, $PEEK
            invoke-virtual { p0, p1 }, $PEEK->syncUpPeekPage(Ljava/lang/String;)Z
            move-result v0
            return v0
            :none
            const/4 v0, 0x0
            return v0
        """.trimIndent(), AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)
    }
}
