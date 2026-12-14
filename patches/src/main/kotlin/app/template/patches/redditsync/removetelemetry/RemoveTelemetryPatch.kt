package app.template.patches.redditsync.removetelemetry

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.Fingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.template.patches.redditsync.removetelemetry.fingerprints.crashlyticsGateFingerprint
import app.template.patches.redditsync.removetelemetry.fingerprints.deviceRegistrationFingerprint

/**
 * Target app: Sync for Reddit (com.laurencedawson.reddit_sync), v23.06.30-13:39. The
 * developer has abandoned this app; there's no one left for crash reports, usage
 * analytics, or device-registration pings to actually reach or help.
 *
 * Confirmed by hand from real smali (via apktool):
 *
 * - Crashlytics: every call in the app (startup collection toggle, event logging,
 *   exception logging) routes through the single gate Lt7/k;->a()Z. Forcing it to
 *   always return false disables all Crashlytics reporting unconditionally,
 *   regardless of the user-facing "Crashlytics" preference or any stored setting.
 *
 * - Device/account registration: BaseActivity's private p0(String)V builds a
 *   HashMap of the FCM push token, signed-in Reddit account, SIM country, Ultra
 *   purchase token + SKU, app version, and Play Store install-source, then sends it
 *   to a Firebase Cloud Function named "hmmm" with no result handling — this is the
 *   method's entire body, so replacing it with a no-op drops the call cleanly.
 *
 * Both changes are made by prepending an early return before the original method
 * body (matching this project's template pattern), leaving the now-unreachable
 * original instructions in place rather than removing them.
 *
 * Depends on disableAnalyticsCollectionPatch (manifest meta-data flag) so selecting
 * either in Morphe Manager applies both together.
 */
val removeTelemetryPatch = bytecodePatch(
    name = "Remove telemetry",
    description = "Disables Crashlytics, Firebase Analytics and device registration.",
    default = false,
) {
    dependsOn(app.unified.credits.attributionPatch)
    dependsOn(disableAnalyticsCollectionPatch, sharedExtensionPatch)

    compatibleWith(app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible)

    execute {
        // The provider is already attached on entry, before FirebaseApp initialization.
        Fingerprint(
            definingClass = "Lcom/google/firebase/provider/FirebaseInitProvider;",
            name = "onCreate", returnType = "Z", parameters = emptyList(),
        ).method.addInstructions(0, """
            invoke-static/range {p0 .. p0}, Lapp/morphe/extension/syncforreddit/AnalyticsCompat;->disable(Landroid/content/ContentProvider;)V
        """.trimIndent())
        crashlyticsGateFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return v0
            """,
        )

        deviceRegistrationFingerprint.method.addInstructions(
            0,
            """
                return-void
            """,
        )
    }
}
