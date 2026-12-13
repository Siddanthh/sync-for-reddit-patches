/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.patches.reddit.sync.avatars

import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.mix.patches.reddit.sync.settings.define
import app.mix.patches.reddit.sync.settings.strings
import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val COMMENT_HOLDER = "Lcom/laurencedawson/reddit_sync/ui/viewholders/comments/CommentHolder;"
private const val AVATARS = "Lapp/mix/extension/syncforreddit/media/apng/Avatars;"
private const val GLIDE = "Lcom/bumptech/glide/"
private const val IMAGE_VIEW = "Landroid/widget/ImageView;"
private const val VIEWER = "Lcom/laurencedawson/reddit_sync/ui/fragments/ImageViewerFragment;"
private const val DRAG_LAYOUTS = "Lcom/laurencedawson/reddit_sync/ui/views/drag"
private const val PROGRESS_BAR = "Lcom/laurencedawson/reddit_sync/ui/views/image_progressbar/ImageProgressBar;"
private const val SUBSAMPLING_LISTENER = "Lcom/davemorrissey/labs/subscaleview/SubsamplingScaleImageView\$OnImageEventListener;"
private const val APNG_VIEWER = "Lapp/mix/extension/syncforreddit/media/apng/ApngViewer;"
private const val SUB_VIEW = "Lcom/laurencedawson/reddit_sync/ui/views/core/SubView;"
private const val CUSTOM_IMAGE_VIEW = "Lcom/laurencedawson/reddit_sync/ui/views/images/CustomImageView;"

/** A user's picture shown by Sync's icon view, such as on their profile, from the address Sync remembers for them. */
private fun animateUserIcons() {
    val icons = classDefBy { classDef -> classDef.methods.any { "UserIconManager" in it.strings() } }.type
    val load = mutableClassDefBy(SUB_VIEW).methods.single { method ->
        method.implementation?.instructions?.any { it.getReference<MethodReference>()?.definingClass == icons } == true &&
            method.implementation!!.instructions.any { it.getReference<MethodReference>()?.definingClass == CUSTOM_IMAGE_VIEW }
    }
    val instructions = load.implementation!!.instructions.toList()
    val show = instructions.indexOfFirst { it.getReference<MethodReference>()?.definingClass == CUSTOM_IMAGE_VIEW }
    // The picture's address, the first argument of the load.
    val url = (instructions[show] as RegisterRangeInstruction).startRegister + 1
    load.addInstructions(
        show,
        """
            invoke-static {p0, v$url}, $AVATARS->bind(${IMAGE_VIEW}Ljava/lang/String;)Z
            move-result t0
            if-eqz t0, :load
            return-void
        """,
        ExternalLabel("load", load.getInstruction(show)),
    )
}

/** The image viewer shows a PNG as a still, so an animated one is played in the view it shows GIFs with. */
private fun animateInViewer() {
    val showFile = mutableClassDefBy(VIEWER).methods.single { "Detected a disguised GIF" in it.strings() }
    showFile.addInstructions(0, "invoke-static {p0, p1}, $APNG_VIEWER->open(Ljava/lang/Object;Ljava/io/File;)V")
    // The views' wrapper returns the view it holds.
    val holder = showFile.implementation!!.instructions.firstNotNullOf { instruction ->
        instruction.getReference<MethodReference>()?.takeIf { it.returnType == "Landroid/view/View;" && it.parameterTypes.isEmpty() }
    }
    // The bridge lives in another package, so the views it switches must be public.
    val fields = setOf("mImageView", "mSubsamplingImageView", "mImageProgressBar")
    mutableClassDefBy(VIEWER).fields.filter { it.name in fields }
        .also { check(it.size == fields.size) }.forEach { it.accessFlags = it.accessFlags or AccessFlags.PUBLIC.value }
    // The still view hides the loading circle once it is ready, which it never is while hidden.
    val ready = classDefBy { classDef ->
        classDef.sourceFile == "ImageViewerFragment.java" && SUBSAMPLING_LISTENER in classDef.interfaces
    }.methods.single { it.name == "onReady" }
    val hideProgress = ready.implementation!!.instructions.firstNotNullOf { instruction ->
        instruction.getReference<MethodReference>()?.takeIf { it.definingClass == PROGRESS_BAR && it.parameterTypes.isEmpty() }
    }
    val progress = "$VIEWER->mImageProgressBar:$PROGRESS_BAR"
    val photos = "$VIEWER->mImageView:$DRAG_LAYOUTS/CustomPhotoViewVerticalDragLayout;"
    val stills = "$VIEWER->mSubsamplingImageView:$DRAG_LAYOUTS/SubsamplingViewVerticalDragLayout;"
    mutableClassDefBy(APNG_VIEWER).define(
        "showNative", listOf("Ljava/lang/Object;", "Landroid/graphics/drawable/Drawable;"), "V",
        """
            check-cast p0, $VIEWER
            iget-object v0, p0, $photos
            iget-object v1, p0, $stills
            if-eqz v0, :closed
            if-eqz v1, :closed
            const/16 v2, 0x8
            invoke-virtual {v1, v2}, Landroid/widget/FrameLayout;->setVisibility(I)V
            const/4 v2, 0x0
            invoke-virtual {v0, v2}, Landroid/widget/FrameLayout;->setVisibility(I)V
            invoke-virtual {v0}, ${holder.definingClass}->${holder.name}()Landroid/view/View;
            move-result-object v0
            check-cast v0, $IMAGE_VIEW
            invoke-virtual {v0, p1}, $IMAGE_VIEW->setImageDrawable(Landroid/graphics/drawable/Drawable;)V
            iget-object v0, p0, $progress
            if-eqz v0, :closed
            invoke-virtual {v0}, $PROGRESS_BAR->${hideProgress.name}()V
            :closed
            return-void
        """.trimIndent(),
        AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
    )
}

@Suppress("unused")
val animatedAvatarsPatch = patch(
    name = "Animated profile pictures",
    description = "Plays animated profile pictures and animated PNGs in the image viewer.",
    default = false,
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(COMPATIBILITY_SYNC)
    dependsOn(app.mix.patches.reddit.sync.restore.avatarBindingPatch)

    execute {
        animateUserIcons()
        animateInViewer()

        val glideWith = classDefBy(COMMENT_HOLDER).methods.single { method ->
            method.implementation?.instructions?.any {
                it.getReference<FieldReference>()?.name == "commentsAuthorProfilePic"
            } == true
        }.implementation!!.instructions.mapNotNull { it.getReference<MethodReference>() }.first {
            it.definingClass.startsWith(GLIDE) && it.parameterTypes == listOf("Landroid/content/Context;")
        }
        val clear = classDefBy(glideWith.returnType).methods.single {
            it.returnType == "V" && it.parameterTypes == listOf("Landroid/view/View;") && AccessFlags.PUBLIC.isSet(it.accessFlags)
        }
        mutableClassDefBy(AVATARS).define(
            "enabledNative", emptyList(), "Z",
            """
                const/4 v0, 0x1
                return v0
            """.trimIndent(),
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
        )
        mutableClassDefBy(AVATARS).define(
            "clearNative", listOf("Landroid/view/View;"), "V",
            """
                invoke-virtual {p0}, Landroid/view/View;->getContext()Landroid/content/Context;
                move-result-object v0
                invoke-virtual {v0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;
                move-result-object v0
                invoke-static {v0}, $glideWith
                move-result-object v0
                invoke-virtual {v0, p0}, ${clear.definingClass}->${clear.name}(Landroid/view/View;)V
                return-void
            """.trimIndent(),
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
        )
    }
}
