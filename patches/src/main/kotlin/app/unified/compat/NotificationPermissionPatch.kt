/*
 * Adapted from TheLastWallaby/revanced-redditsync, src/patches/SyncCompatPatches.kt.
 * https://github.com/TheLastWallaby/revanced-redditsync
 * Distributed under GPL-3.0; see notices/revanced-redditsync-main.
 */
package app.unified.compat
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableField
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.MethodParameter
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import app.morphe.patcher.patch.*
import app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch


private const val NOTIFICATION_PERMISSION = "Lapp/morphe/extension/syncforreddit/compat/NotificationPermission;"
private const val ACTIVITIES = "Lcom/laurencedawson/reddit_sync/ui/activities/"

val askSyncNotificationPermission = bytecodePatch(
    name = "Ask for notification permission",
    description = "On Android 13 and later, ask once for the notification permission when Sync's main screen opens, " +
        "if inbox checks are on and the permission isn't granted. Sync asked only during onboarding.",
) {
    compatibleWith(SyncForRedditFreeCompatible)
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch)
    execute {
        fun mutable(type: String, source: String): MutableClass =
            mutableClassDefBy(classDefByOrNull { it.type == type && it.sourceFile == source } ?: throw PatchException(
                "Expected Sync $source was not found. This patch targets build 23033 only."))
        fun MutableMethod.code() = implementation?.instructions ?: emptyList()
        fun MutableMethod.calls(ref: String) = code().any { it.methodRef()?.toString() == ref }
        fun MutableMethod.hasStrings(vararg values: String) = values.all { v -> code().any { it.stringValue() == v } }
        val resume = "${ACTIVITIES}BaseMaterialActivity;->onResume()V"

        // HomeActivity, Sync's launcher, opens MainActivity (the main screen) or the onboarding.
        // MainActivity inherits onResume from BaseMaterialActivity, which calls BaseActivity's.
        val main = mutable("${ACTIVITIES}MainActivity;", "MainActivity.java")
        val ownResume = main.methods.filter { it.name == "onResume" && it.parameterTypes.isEmpty() }
        if (ownResume.any { it.calls("$NOTIFICATION_PERMISSION->onResume(Landroid/app/Activity;)V") })
            throw PatchException("Notification permission request is already installed.")
        val home = mutable("${ACTIVITIES}HomeActivity;", "HomeActivity.java")
        val base = mutable("${ACTIVITIES}BaseMaterialActivity;", "BaseMaterialActivity.java")
        val baseResume = base.methods.singleOrNull { it.name == "onResume" && it.parameterTypes.isEmpty() && it.returnType == "V" }
        layout(ownResume.isEmpty() && main.superclass == "${ACTIVITIES}BaseMaterialActivity;" &&
            !AccessFlags.FINAL.isSet(main.accessFlags) &&
            home.methods.any { m -> m.code().any {
                it.opcode == Opcode.CONST_CLASS && (it as ReferenceInstruction).reference.toString() == main.type } } &&
            baseResume != null && AccessFlags.PUBLIC.isSet(baseResume.accessFlags) && !AccessFlags.FINAL.isSet(baseResume.accessFlags) &&
            !AccessFlags.STATIC.isSet(baseResume.accessFlags) && baseResume.calls("${ACTIVITIES}BaseActivity;->onResume()V"),
            "Sync main screen")

        // MessageSchedulingHelper.g (z7.b), Sync's "should check the inbox" rule, which the extension
        // repeats: PreferencesHelper.f(context, "MessagingService").getString("message_preference_new",
        // "3") read with Integer.parseInt, on when above 0.
        val schedule = mutable("Lz7/b;", "MessageSchedulingHelper.java").methods.singleOrNull {
            it.name == "g" && it.returnType == "Z" && it.parameterTypes.map { p -> p.toString() } == listOf("Landroid/content/Context;") &&
                AccessFlags.STATIC.isSet(it.accessFlags)
        }
        val preferences = "Lt7/z;->f(Landroid/content/Context;Ljava/lang/String;)Landroid/content/SharedPreferences;"
        layout(schedule != null && schedule.hasStrings("MessagingService", "message_preference_new", "3") &&
            schedule.calls(preferences) &&
            schedule.calls("Landroid/content/SharedPreferences;->getString(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;") &&
            schedule.calls("Ljava/lang/Integer;->parseInt(Ljava/lang/String;)I") && schedule.code().any { it.opcode == Opcode.IF_LEZ } &&
            (classDefByOrNull("Lt7/z;")?.takeIf { it.sourceFile == "PreferencesHelper.java" }?.methods?.any {
                it.name == "f" && it.returnType == "Landroid/content/SharedPreferences;" && AccessFlags.PUBLIC.isSet(it.accessFlags) &&
                    AccessFlags.STATIC.isSet(it.accessFlags) &&
                    it.parameterTypes.map { p -> p.toString() } == listOf("Landroid/content/Context;", "Ljava/lang/String;")
            } == true), "Sync inbox check setting")

        // All layouts verified; edit. Sync's own onResume runs first, unchanged.
        main.addOverride("onResume", "V", 1, """
            invoke-super {p0}, $resume
            invoke-static {p0}, $NOTIFICATION_PERMISSION->onResume(Landroid/app/Activity;)V
            return-void
        """.trimIndent())
    }
}

