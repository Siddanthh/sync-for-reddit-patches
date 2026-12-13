/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.extension.syncforreddit.media.video;

import android.net.Uri;
import android.util.Log;
import android.view.Menu;
import android.view.View;
import android.widget.PopupMenu;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.Tracks;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.trackselection.TrackSelectionOverride;
import com.google.android.exoplayer2.trackselection.TrackSelectionParameters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class VideoQuality {
    private static final String TAG = "MixSyncVideoQuality";
    private static final int AUTO = 0;
    private static final long SWITCH_LOG_DELAY_MS = 5000;

    private VideoQuality() {}

    public static boolean offered(String source) {
        if (source == null) return false;
        Uri uri = Uri.parse(source);
        return "https".equals(uri.getScheme()) && "v.redd.it".equals(uri.getHost());
    }

    public static ExoPlayer player(View view) {
        throw new UnsupportedOperationException("Sync player bridge not installed");
    }

    public static void show(View anchor, View view) {
        ExoPlayer player = player(view);
        if (player == null) return;
        // Sync's shrunk Guava lacks ImmutableList/Map members.
        List<Tracks.Group> groups = player.getCurrentTracks().getGroups();
        Tracks.Group group = null;
        for (int i = 0; i < groups.size(); i++) {
            Tracks.Group candidate = groups.get(i);
            if (candidate.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int track = 0; track < candidate.length; track++) {
                if (candidate.isTrackSupported(track) && heightOf(candidate.getTrackFormat(track)) > 0) {
                    group = candidate;
                    break;
                }
            }
            if (group != null) break;
        }
        if (group == null) return;
        // HLS repeats each height per codec and audio group.
        TreeMap<Integer, List<Integer>> heights = new TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < group.length; i++) {
            Format format = group.getTrackFormat(i);
            int height = heightOf(format);
            if (!group.isTrackSupported(i) || height <= 0) continue;
            List<Integer> indices = heights.get(height);
            if (indices == null) heights.put(height, indices = new ArrayList<>());
            indices.add(i);
        }
        Integer selected = selectedHeight(player, group);
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        menu.getMenu().add(Menu.NONE, AUTO, Menu.NONE, "Auto").setCheckable(true)
                .setChecked(selected == null);
        for (int height : heights.keySet()) {
            menu.getMenu().add(Menu.NONE, height, Menu.NONE, height + "p").setCheckable(true)
                    .setChecked(selected != null && selected == height);
        }
        Tracks.Group videos = group;
        menu.setOnMenuItemClickListener(item -> {
            TrackSelectionParameters.Builder parameters =
                    player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            if (item.getItemId() != AUTO) {
                parameters.setOverrideForType(new TrackSelectionOverride(
                        videos.getMediaTrackGroup(), heights.get(item.getItemId())));
            }
            player.setTrackSelectionParameters(parameters.build());
            Log.d(TAG, item.getItemId() == AUTO ? "rendition=auto" : "rendition=" + item.getItemId() + "p");
            anchor.postDelayed(() -> {
                Format playing = player.getVideoFormat();
                if (playing != null) Log.d(TAG, "playing=" + Math.min(playing.width, playing.height) + "p");
            }, SWITCH_LOG_DELAY_MS);
            return true;
        });
        menu.show();
    }

    private static int heightOf(Format format) {
        return format.width > 0 ? Math.min(format.width, format.height) : format.height;
    }

    private static Integer selectedHeight(ExoPlayer player, Tracks.Group group) {
        Map<TrackGroup, TrackSelectionOverride> overrides = player.getTrackSelectionParameters().overrides;
        TrackSelectionOverride override = overrides.get(group.getMediaTrackGroup());
        List<Integer> tracks = override == null ? null : override.trackIndices;
        if (tracks == null || tracks.isEmpty()) return null;
        int index = tracks.get(0);
        if (index < 0 || index >= group.length || !group.isTrackSupported(index)) return null;
        return heightOf(group.getTrackFormat(index));
    }
}
