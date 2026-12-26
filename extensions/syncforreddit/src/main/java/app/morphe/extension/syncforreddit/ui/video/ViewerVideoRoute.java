package app.morphe.extension.syncforreddit.ui.video;

import androidx.annotation.Nullable;
import app.morphe.extension.syncforreddit.mirrored.MirroredViews;

/** A single native viewer route for mirrored files and Reddit GIF MP4s. */
public final class ViewerVideoRoute {
    private ViewerVideoRoute() {}
    public static boolean mirroredIncluded() { return false; }
    @Nullable public static String source(@Nullable String address) {
        try {
            if (mirroredIncluded() && MirroredViews.playsDirectly(address)) return address;
            return GifVideos.video(address);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
