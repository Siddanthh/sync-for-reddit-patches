package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.report

import app.morphe.patcher.Fingerprint

/** The post overflow sheet, where tapping Report opens Sync's empty box. */
internal val postMoreSheetFingerprint = Fingerprint(
    name = "onItemClicked",
    custom = { _, classDef -> classDef.sourceFile == "PostMoreBottomSheetFragment.java" },
)
