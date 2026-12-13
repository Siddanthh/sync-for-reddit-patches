package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink

import app.morphe.patcher.Fingerprint

internal val linkHelperOpenLinkFingerprint = Fingerprint(
    strings = listOf("Link title: ", "Opening link: "),
    returnType = "Z",
    custom = { method, owner ->
        owner.sourceFile == "LinkHelper.java" &&
            method.parameterTypes.getOrNull(3)?.toString() == "Ljava/lang/String;" &&
            com.android.tools.smali.dexlib2.AccessFlags.STATIC.isSet(method.accessFlags)
    },
)

internal val setAuthorizationHeaderFingerprint = Fingerprint(
    definingClass = "Lcom/laurencedawson/reddit_sync/singleton/a;",
    returnType = "Ljava/util/HashMap;",
    strings = listOf("Authorization", "bearer "),
)
