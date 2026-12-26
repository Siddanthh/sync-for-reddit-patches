package app.morphe.extension.syncforreddit.ui.links;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.util.List;

import app.morphe.extension.syncforreddit.api.Browsers;

/** Prevent a native external launch from opening the same link in Sync again. */
public final class OpenInBrowser {
    private OpenInBrowser() {}

    private static boolean eligible(Intent intent, Uri uri) {
        return uri != null && uri.getHost() != null
                && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getPackage() == null
                && intent.getComponent() == null && intent.getSelector() == null;
    }

    private static Intent directed(Intent request, String browser) {
        return new Intent(request).setPackage(browser);
    }

    private static Intent choose(Intent request, List<String> browsers) {
        Intent chooser = Intent.createChooser(directed(request, browsers.get(0)), "Open in browser");
        Intent[] alternatives = new Intent[browsers.size() - 1];
        for (int i = 1; i < browsers.size(); i++) {
            alternatives[i - 1] = directed(request, browsers.get(i));
        }
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, alternatives);
        return chooser;
    }

    private static void unavailable(Context context) {
        Toast.makeText(context, "No browser available for this link", Toast.LENGTH_SHORT).show();
    }

    /** The native starter receives a new intent, without mutating its action/data/extras. */
    @Nullable
    public static Intent route(Context context, Intent request) {
        try {
            if (!eligible(request, request.getData()) || !Browsers.comesBack(context, request)) return request;
            List<String> browsers = Browsers.all(context, request);
            if (browsers.isEmpty()) {
                unavailable(context);
                return null;
            }
            String preferred = Browsers.preferred(context, browsers);
            return preferred == null ? choose(request, browsers) : directed(request, preferred);
        } catch (RuntimeException ignored) {
            return request;
        }
    }

    /** True if handled here; otherwise let Sync launch its own custom tab. */
    public static boolean aimTab(Context context, Uri uri, Intent tab) {
        if (!eligible(tab, uri)) return false;
        // A session is tied to its provider. Never send its binder to another browser.
        Bundle extras = tab.getExtras();
        if (extras != null && (extras.getBinder("android.support.customtabs.extra.SESSION") != null
                || extras.containsKey("android.support.customtabs.extra.SESSION_ID"))) return false;
        Intent request = new Intent(tab).setData(uri);
        if (!Browsers.comesBack(context, request)) return false;
        List<String> browsers = Browsers.all(context, request);
        if (browsers.isEmpty()) {
            unavailable(context);
            return true;
        }
        String preferred = Browsers.preferred(context, browsers);
        if (preferred != null) {
            tab.setPackage(preferred);
            return false;
        }
        // Keep custom-tab extras (including the incognito request), rather than turning
        // this into an ordinary ACTION_VIEW. Browser support for those extras can vary.
        Intent chooser = choose(request, browsers);
        if (!(context instanceof Activity)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(chooser);
        return true;
    }
}
