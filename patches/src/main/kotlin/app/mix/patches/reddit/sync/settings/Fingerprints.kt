/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.patches.reddit.sync.settings

import app.morphe.patcher.Fingerprint

/** The deep-link handler that opens a copied settings shortcut. */
internal object SettingsDeepLinkFingerprint : Fingerprint(
    parameters = listOf("Landroid/os/Bundle;"),
    returnType = "V",
    strings = listOf("sync-settings://", "Error loading linked setting"),
)
