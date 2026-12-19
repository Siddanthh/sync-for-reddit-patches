package app.morphe.extension.syncforreddit.ui.glass;

import android.os.Bundle;

import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;

/**
 * The Style page: which style the app is drawn in, and a row leading to each style's own
 * settings. Stock is Sync's own, whose settings are Sync's Theme management; Glass is the glass
 * look's page. A style added later is one more choice and one more row.
 *
 * @noinspection unused
 */
public class StyleScreen extends pa.d {
    /** What the rows leading here point at, matching the integer the patch adds. */
    public static final int ID = 8601;

    @Override
    public void C3(Bundle state, String rootKey) {
        t3(ResourceUtils.getIdentifier(ResourceType.XML, "cat_sync_up_style"));
        super.C3(state, rootKey);
    }
}
