package app.morphe.extension.syncforreddit.api;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import app.morphe.extension.shared.Logger;

/** Resolve general web browsers separately from apps that claim a particular web host. */
public final class Browsers {
    private Browsers() {}

    private static Intent probe() {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://sync-up.invalid/"))
                .addCategory(Intent.CATEGORY_BROWSABLE);
    }

    @Nullable
    private static String packageOf(@Nullable ResolveInfo info) {
        return info == null || info.activityInfo == null ? null : info.activityInfo.packageName;
    }

    /** Only browsers that also accept the real request, excluding this installation of Sync. */
    public static List<String> all(Context context, Intent request) {
        PackageManager pm = context.getPackageManager();
        LinkedHashSet<String> actual = new LinkedHashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = packageOf(info);
            if (pkg != null && !"android".equals(pkg) && !context.getPackageName().equals(pkg)) {
                actual.add(pkg);
            }
        }
        LinkedHashSet<String> browsers = new LinkedHashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(probe(), PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = packageOf(info);
            if (actual.contains(pkg)) browsers.add(pkg);
        }
        return new ArrayList<>(browsers);
    }

    @Nullable
    public static String preferred(Context context, List<String> candidates) {
        if (candidates.size() == 1) return candidates.get(0);
        String pkg = packageOf(context.getPackageManager().resolveActivity(
                probe(), PackageManager.MATCH_DEFAULT_ONLY));
        return candidates.contains(pkg) ? pkg : null;
    }

    /** True only when Sync is the destination or a candidate in an unresolved chooser. */
    public static boolean comesBack(Context context, Intent request) {
        PackageManager pm = context.getPackageManager();
        String own = context.getPackageName();
        String resolved = packageOf(pm.resolveActivity(request, PackageManager.MATCH_DEFAULT_ONLY));
        if (own.equals(resolved)) return true;
        boolean offered = false;
        for (ResolveInfo info : pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = packageOf(info);
            if (own.equals(pkg)) offered = true;
            else if (pkg != null && pkg.equals(resolved)) return false;
        }
        return offered;
    }

    /** Preserve the existing share action's single-browser selection. */
    @Nullable
    public static String find(Context context) {
        try {
            List<String> candidates = all(context, probe());
            String preferred = preferred(context, candidates);
            return preferred != null ? preferred : candidates.isEmpty() ? null : candidates.get(0);
        } catch (RuntimeException ex) {
            Logger.printInfo(() -> "browsers: could not find one");
            return null;
        }
    }
}
