package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui

import app.morphe.patcher.Fingerprint

internal const val SELECTION_OPTION_CLASS =
    "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/bottom/material_dialogs/base/" +
        "AbstractSelectionDialogBottomSheet\$h;"

internal val postSheetBindingFingerprint = Fingerprint(
    definingClass = "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/bottom/PostMoreBottomSheetFragment;",
    name = "o2",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
    returnType = "V",
)

internal val reportSelectionFingerprint = Fingerprint(
    definingClass = "Lt9/z1;",
    name = "r0",
    parameters = listOf(SELECTION_OPTION_CLASS),
    returnType = "V",
)
