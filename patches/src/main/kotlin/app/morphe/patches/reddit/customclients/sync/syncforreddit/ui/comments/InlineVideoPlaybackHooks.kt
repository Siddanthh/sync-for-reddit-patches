/*
 * Native feed player bridge adapted from IMXEren/mix-patches (GPLv3).
 * See CREDITS.md and the retained upstream notices.
 */
package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.comments

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.util.requireExtensionMethods

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val NATIVE = "Llc/f;"
private const val LISTENER = "Llc/f\$a;"
private const val CLICK = "Lmb/d;"
private const val EXT = "Lapp/morphe/extension/syncforreddit/ui/comments/InlineVideoPlayback;"

/** One optional native-player bridge, not another public patch or HTML/span converter. */
internal val inlineVideoPlaybackHooks = bytecodePatch(
    description = "Reuses the native feed player for optional in-text video playback.",
) {
    dependsOn(sharedExtensionPatch)
    execute {
        // Exact native methods checked against the v23.06.30-13:39 base APK. If absent,
        // leave the optional setting inactive instead of jeopardizing the inline-image patch.
        val player = runCatching { mutableClassDefBy(NATIVE) }.getOrNull() ?: return@execute
        val listener = runCatching { mutableClassDefBy(LISTENER) }.getOrNull() ?: return@execute
        val urlSpan = runCatching { mutableClassDefBy(CLICK) }.getOrNull() ?: return@execute
        if (player.sourceFile != "SimpleExoPlayerTextureView.java" ||
            player.superclass != "Landroid/widget/FrameLayout;" ||
            listener.sourceFile != player.sourceFile ||
            urlSpan.sourceFile != "CustomUrlSpan.java" ||
            listener.interfaces.none { it == "Lcom/google/android/exoplayer2/Player\$Listener;" })
            return@execute
        val owner = listener.fields.singleOrNull { it.type == NATIVE } ?: return@execute
        if (player.methods.none { it.name == "<init>" && it.parameterTypes == listOf("Landroid/content/Context;") })
            return@execute
        val play = player.methods.singleOrNull {
            it.name == "x" && it.returnType == "V" &&
                it.parameterTypes == listOf("Ljava/lang/String;", "Z", "Z")
        } ?: return@execute
        val release = player.methods.singleOrNull {
            it.name == "s" && it.returnType == "V" && it.parameterTypes.isEmpty() &&
                it.instructions.any { ins ->
                    ins.getReference<MethodReference>()?.toString() ==
                        "Lcom/google/android/exoplayer2/Player;->release()V"
                }
        } ?: return@execute
        val cancel = play.instructions.mapIndexedNotNull { index, ins ->
            index.takeIf { ins.opcode == Opcode.INVOKE_VIRTUAL &&
                ins.getReference<MethodReference>()?.toString() == "Lokhttp3/Dispatcher;->cancelAll()V" }
        }.singleOrNull() ?: return@execute
        if (cancel + 1 >= play.instructions.size) return@execute
        val click = urlSpan.methods.singleOrNull {
            it.name == "onClick" && it.returnType == "V" && it.parameterTypes == listOf("Landroid/view/View;")
        } ?: return@execute
        val firstFrame = listener.methods.singleOrNull {
            it.name == "onRenderedFirstFrame" && it.returnType == "V" && it.parameterTypes.isEmpty()
        } ?: return@execute
        val error = listener.methods.singleOrNull {
            it.name == "onPlayerError" && it.returnType == "V" &&
                it.parameterTypes == listOf("Lcom/google/android/exoplayer2/PlaybackException;")
        } ?: return@execute
        val size = listener.methods.singleOrNull {
            it.name == "onVideoSizeChanged" && it.returnType == "V" &&
                it.parameterTypes == listOf("Lcom/google/android/exoplayer2/video/VideoSize;")
        } ?: return@execute
        if (listOf(play, release, click, firstFrame, error, size).any {
                AccessFlags.STATIC.isSet(it.accessFlags)
            }) return@execute
        requireExtensionMethods(
            "$EXT->click(${CLICK}Landroid/view/View;)Z", "$EXT->owns(Landroid/view/View;)Z",
            "$EXT->frameReady(Landroid/view/View;)V", "$EXT->playerError(Landroid/view/View;)V",
            "$EXT->fit(Landroid/view/View;Ljava/lang/Object;)Z",
            "$EXT->createNative(Landroid/content/Context;)Landroid/view/View;",
            "$EXT->playNative(Landroid/view/View;Ljava/lang/String;)V",
            "$EXT->releaseNative(Landroid/view/View;)V", "$EXT->included()Z",
        )
        val extension = mutableClassDefBy(EXT)
        extension.methods.single { it.name == "createNative" }.addInstructions(0, """
            new-instance t0, $NATIVE
            invoke-direct {t0, p0}, $NATIVE-><init>(Landroid/content/Context;)V
            return-object t0
        """.trimIndent())
        extension.methods.single { it.name == "playNative" }.addInstructions(0, """
            check-cast p0, $NATIVE
            const/4 t0, 0x1
            invoke-virtual {p0, p1, t0, t0}, $NATIVE->${play.name}(Ljava/lang/String;ZZ)V
            return-void
        """.trimIndent())
        extension.methods.single { it.name == "releaseNative" }.addInstructions(0, """
            check-cast p0, $NATIVE
            invoke-virtual {p0}, $NATIVE->${release.name}()V
            return-void
        """.trimIndent())

        // The stock feed player cancels ALL queued requests in the shared HTTP dispatcher
        // before playback. Do not cancel listing/image requests just because an inline video plays.
        play.addInstructionsWithLabels(cancel, """
            invoke-static {p0}, $EXT->owns(Landroid/view/View;)Z
            move-result t0
            if-nez t0, :skip_global_cancel
        """.trimIndent(), ExternalLabel("skip_global_cancel", play.getInstruction(cancel + 1)))
        click.addInstructionsWithLabels(0, """
            invoke-static {p0, p1}, $EXT->click(${CLICK}Landroid/view/View;)Z
            move-result t0
            if-eqz t0, :normal_link
            return-void
        """.trimIndent(), ExternalLabel("normal_link", click.getInstruction(0)))

        firstFrame.addInstructions(0, """
            iget-object t0, p0, $LISTENER->${owner.name}:$NATIVE
            invoke-static {t0}, $EXT->frameReady(Landroid/view/View;)V
        """.trimIndent())
        error.addInstructions(0, """
            iget-object t0, p0, $LISTENER->${owner.name}:$NATIVE
            invoke-static {t0}, $EXT->playerError(Landroid/view/View;)V
        """.trimIndent())
        size.addInstructionsWithLabels(0, """
            iget-object t0, p0, $LISTENER->${owner.name}:$NATIVE
            invoke-static {t0, p1}, $EXT->fit(Landroid/view/View;Ljava/lang/Object;)Z
            move-result t0
            if-eqz t0, :normal_size
            return-void
        """.trimIndent(), ExternalLabel("normal_size", size.getInstruction(0)))
        Fingerprint(definingClass = EXT, name = "included").method.returnEarly(true)
    }
}
