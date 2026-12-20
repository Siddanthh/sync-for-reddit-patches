package app.template.patches.redditsync.centerpostmedia

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.syncit.patches.sync.extension.appearanceSettingsPagePatch
import app.syncit.patches.sync.extension.appearanceSwitch
import app.morphe.patcher.util.proxy.mutableTypes.MutableField
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.template.patches.redditsync.centerpostmedia.fingerprints.commentsHtmlTextViewRenderFingerprint
import app.template.patches.redditsync.centerpostmedia.fingerprints.htmlTextViewRenderFingerprint
import app.template.patches.redditsync.centerpostmedia.fingerprints.optionsSetPostFingerprint
import app.template.patches.redditsync.centerpostmedia.fingerprints.spannableBuilderAddSpanFingerprint
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.comments.inlineCommentMediaPatch
import app.template.patches.redditsync.fixpostbodyimages.fixPostBodyImagesPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import app.mix.patches.reddit.sync.shared.instanceReceiver
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

/**
 * Reuse the shared inline-media renderer. The native touch handler assumes left-aligned
 * lines, so only widen the picture span's measured width, then center its drawable inside
 * that box. Do not add AlignmentSpan to other media types: that shifts their tap targets.
 * Preserve AfterSync's comment marker; its earlier post-only marker failed on-device.
 */
private const val INLINE_RENDERER =
    "Lapp/morphe/extension/syncforreddit/ui/comments/InlineCommentMediaPatch;"

private val centerMediaSettingsPatch = resourcePatch {
    dependsOn(appearanceSettingsPagePatch)
    execute {
        appearanceSwitch("morphe_appearance_center_media", "Center media in posts", "Center inline media in post bodies; comments stay left-aligned.")
    }
}

val centerPostMediaPatch = bytecodePatch(
    name = "Center media in posts",
    description = "Optionally centers inline picture spans (images, GIFs and video previews) in post bodies. Comments stay left-aligned.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible)
    dependsOn(inlineCommentMediaPatch, fixPostBodyImagesPatch, centerMediaSettingsPatch)

    execute {
        // Preserve AfterSync's comment exclusion marker.
        val optionsClass = optionsSetPostFingerprint.classDef
        optionsClass.instanceFields.add(
            MutableField(
                ImmutableField(
                    "Lnc/a;",
                    "isComment",
                    "Z",
                    AccessFlags.PUBLIC.value,
                    null,
                    emptySet(),
                    null,
                ),
            ),
        )

        // Keep scratch storage in the generated method so the caller loses no locals.
        val markComment = MutableMethod(ImmutableMethod(
            "Lnc/a;", "markComment",
            listOf(ImmutableMethodParameter("Lnc/a;", emptySet(), "options")),
            "V", AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            emptySet(), emptySet(),
            ImmutableMethodImplementation(2, emptyList(), emptyList(), emptyList()),
        ))
        markComment.addInstructions(0, """
            const/4 v0, 0x1
            iput-boolean v0, p0, Lnc/a;->isComment:Z
            return-void
        """.trimIndent())
        optionsClass.directMethods.add(markComment)

        // 2. Mark picture spans in the builder's existing queue.
        val builderClass = spannableBuilderAddSpanFingerprint.classDef

        // 11 registers = 9 locals (v0-v8) + 2 params (the builder, the options object) —
        // takes the whole Lnc/a; object (rather than a plain boolean) specifically so the
        // call site inside HtmlTextView.H() (which only declares .locals 1) never needs a
        // second scratch register: it just forwards its own untouched Lnc/a; parameter
        // unchanged.
        val centerHelperImpl = ImmutableMethodImplementation(11, emptyList(), emptyList(), emptyList())
        val centerHelperDefinition = ImmutableMethod(
            "Loc/c;",
            "maybeCenterMediaSpans",
            listOf(
                ImmutableMethodParameter("Loc/c;", emptySet(), "builder"),
                ImmutableMethodParameter("Lnc/a;", emptySet(), "options"),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            emptySet(),
            emptySet(),
            centerHelperImpl,
        )
        val centerHelper = MutableMethod(centerHelperDefinition)
        centerHelper.addInstructions(0,
            """
                const-string v0, "morphe_appearance_center_media"
                const/4 v1, 0x0
                invoke-static {v0, v1}, Lapp/morphe/extension/syncforreddit/settings/SyncUpSettings;->flag(Ljava/lang/String;Z)Z
                move-result v0
                if-eqz v0, :done
                iget-boolean v0, p1, Lnc/a;->isComment:Z
                if-nez v0, :done

                iget-object v0, p0, Loc/c;->b:Ljava/util/ArrayList;
                invoke-virtual {v0}, Ljava/util/ArrayList;->size()I
                move-result v1
                const/4 v2, 0x0

                :loop
                if-ge v2, v1, :done

                invoke-virtual {v0, v2}, Ljava/util/ArrayList;->get(I)Ljava/lang/Object;
                move-result-object v3
                check-cast v3, Loc/c${'$'}a;

                iget-object v4, v3, Loc/c${'$'}a;->d:Ljava/lang/Object;

                instance-of v5, v4, Lnb/c;
                if-eqz v5, :next
                check-cast v4, Lnb/c;
                iget v5, p1, Lnc/a;->e:I
                invoke-static {v4, v5}, $INLINE_RENDERER->markCentered(Lnb/c;I)V

                :next
                add-int/lit8 v2, v2, 0x1
                goto :loop

                :done
                return-void
            """,
        )
        builderClass.directMethods.add(centerHelper)

        // Return the full measured width only for spans marked by the opted-in feature.
        Fingerprint(
            definingClass = "Lnb/c;",
            name = "getSize",
            returnType = "I",
        ).method.apply {
            val returns = instructions.withIndex().filter { it.value.opcode == Opcode.RETURN }
            check(returns.size == 1) { "Unexpected EmoteImageSpan.getSize return layout" }
            val at = returns.single().index
            val result = getInstruction<OneRegisterInstruction>(at).registerA
            addInstructions(at, """
                invoke-static {p0, v$result}, $INLINE_RENDERER->centeredWidth(Lnb/c;I)I
                move-result v$result
            """.trimIndent())
        }


        // 3. Wire it into HtmlTextView.H(...): call the helper unconditionally between the
        // existing parse call and the existing finalize call — no new branches added to
        // this existing method at all (the branch on isComment lives inside the helper).
        val renderMethod = htmlTextViewRenderFingerprint.method
        val renderImplementation = renderMethod.implementation!!

        val parseCallIndex = renderImplementation.instructions.indexOfFirst { instruction ->
            (instruction as? ReferenceInstruction)?.reference.let {
                (it as? MethodReference)?.let { ref ->
                    ref.definingClass == "Lnc/c;" && ref.name == "a"
                } == true
            }
        }

        if (parseCallIndex == -1) {
            error(
                "Could not find the HTML-parse call in HtmlTextView.H(). This build's " +
                    "method structure may differ from what was inspected — re-check with " +
                    "apktool.",
            )
        }

        // v0 already holds the Loc/c; builder at this point (moved there right before this
        // call); p1 is this method's own Lnc/a; parameter, untouched up to here. This method
        // declares only .locals 1 (v0), so the call forwards p1 as-is rather than needing any
        // extra scratch register.
        renderMethod.addInstructions(
            parseCallIndex + 1,
            "invoke-static {v0, p1}, Loc/c;->maybeCenterMediaSpans(Loc/c;Lnc/a;)V",
        )

        // 4. Flip the new field to true only for comments, anchored on Lnc/a;'s no-arg
        // constructor call (unique in this method).
        val commentRenderMethod = commentsHtmlTextViewRenderFingerprint.method
        val commentRenderImplementation = commentRenderMethod.implementation!!

        val optionsInitIndex = commentRenderImplementation.instructions.indexOfFirst { instruction ->
            (instruction as? ReferenceInstruction)?.reference.let {
                (it as? MethodReference)?.let { ref ->
                    ref.definingClass == "Lnc/a;" && ref.name == "<init>" && ref.parameterTypes.isEmpty()
                } == true
            }
        }

        if (optionsInitIndex == -1) {
            error(
                "Could not find the \"new Lnc/a;()\" render-options construction in " +
                    "CommentsHtmlTextView.J(). This build's method structure may differ from " +
                    "what was inspected — re-check with apktool.",
            )
        }

        val options = commentRenderImplementation.instructions.elementAt(optionsInitIndex).instanceReceiver()
        commentRenderMethod.addInstructions(
            optionsInitIndex + 1,
            "invoke-static/range {v$options .. v$options}, Lnc/a;->markComment(Lnc/a;)V",
        )
    }
}
