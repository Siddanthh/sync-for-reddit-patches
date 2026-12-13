/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.extension.syncforreddit.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.XmlResourceParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import app.mix.extension.syncforreddit.web.WebSessionSettingsUi;

import app.morphe.extension.shared.Utils;

@SuppressWarnings("unused")
public final class MorpheSettings {
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    private static final String APP_NS = "http://schemas.android.com/apk/res-auto";
    // Android keeps weak listeners. The value never holds its preference store.
    private static final WeakHashMap<SharedPreferences, Defaults> STORES = new WeakHashMap<>();

    private static final class Defaults implements SharedPreferences.OnSharedPreferenceChangeListener {
        private boolean ready;
        private boolean applying;

        synchronized void ensure(SharedPreferences store) {
            if (ready || applying) return;
            applying = true;
            try {
                seedMissing(store);
                ready = true;
            } finally {
                applying = false;
            }
        }

        @Override
        public synchronized void onSharedPreferenceChanged(SharedPreferences store, String key) {
            if (key == null || (key.startsWith(KEY_PREFIX) && !store.contains(key))) ready = false;
        }
    }
    private static final String KEY_PREFIX = "morphe_";
    // Sync's own Links screen, which lists each custom feed's "Links opened in app" setting.
    private static final String SYNC_LINKS_SCREEN = "cat_links";
    // Sync's own Filters screen, which lists the keyword filter matching settings.
    private static final String SYNC_FILTERS_SCREEN = "cat_filters";

    private MorpheSettings() {
    }

    private enum Screen {
        ROOT(-101, "morphe_settings", "Sync extras"),
        RESTORE(-103, "morphe_restore", "Restore content"),
        WEBVIEW(-104, "morphe_web", "WebView"),
        CUSTOM_FEED(-105, "morphe_custom_feed", "Custom feed"),
        DIAGNOSTICS(-106, "morphe_diagnostics", "Diagnostics"),
        FONTS(-108, "morphe_fonts", "Fonts");

        final int mode;
        final String resource;
        final String title;

        Screen(int mode, String resource, String title) {
            this.mode = mode;
            this.resource = resource;
            this.title = title;
        }

        static Screen from(int mode) {
            for (Screen screen : values()) {
                if (screen.mode == mode) return screen;
            }
            return null;
        }
    }

    public static int screenResource(Context context, int mode) {
        Screen screen = Screen.from(mode);
        return screen == null ? 0 : context.getResources().getIdentifier(
                screen.resource, "xml", context.getPackageName());
    }

    public static String screenTitle(int mode) {
        Screen screen = Screen.from(mode);
        return screen == null ? null : screen.title;
    }

    public static Object createNative(int mode) {
        return switch (mode) {
            case -101 -> new MorpheFragment();
            case -103 -> new RestoreFragment();
            case -104 -> new WebSessionSettingsUi.WebFragment();
            case -105 -> new CustomFeedFragment();
            case -106 -> new DiagnosticsSettingsUi.DiagnosticsFragment();
            case -108 -> new FontsFragment();
            default -> null;
        };
    }

    public static class RestoreFragment {}

    public static class MorpheFragment {
    }

    public static class CustomFeedFragment {
    }

    public static class FontsFragment {
    }

    public static void prepareRestore(JSONObject backup) throws JSONException {
        PreferenceMigrations.prepareRestore(backup);
    }

    public static ArrayList<String> resetKeys(int mode) {
        Set<String> keys = new LinkedHashSet<>();
        Screen screen = Screen.from(mode);
        if (screen != null) collectKeys(Utils.getContext(), screen, keys, new HashSet<>());
        return new ArrayList<>(keys);
    }

    private static void collectKeys(Context context, Screen screen, Set<String> keys, Set<Screen> seen) {
        if (!seen.add(screen)) return;
        int resource = screenResource(context, screen.mode);
        if (resource == 0) return;
        try (XmlResourceParser xml = context.getResources().getXml(resource)) {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                Screen nested = Screen.from(xml.getAttributeIntValue(APP_NS, "preference_ref", 0));
                if (nested != null) collectKeys(context, nested, keys, seen);
                String key = xml.getAttributeValue(ANDROID_NS, "key");
                if (key != null && xml.getAttributeBooleanValue(ANDROID_NS, "persistent", true)) keys.add(key);
            }
        } catch (IOException | XmlPullParserException e) {
            throw new IllegalStateException("Cannot read Sync extras XML", e);
        }
    }

    /**
     * The settings with every unset Morphe checkbox and list given its default from the settings XML, so the XML
     * is the only place a default is written. Read them without a fallback.
     */
    public static SharedPreferences withDefaults(SharedPreferences preferences) {
        Defaults defaults;
        synchronized (STORES) {
            defaults = STORES.get(preferences);
            if (defaults == null) {
                defaults = new Defaults();
                preferences.registerOnSharedPreferenceChangeListener(defaults);
                STORES.put(preferences, defaults);
            }
        }
        defaults.ensure(preferences);
        return preferences;
    }

    private static void seedMissing(SharedPreferences preferences) {
        Context context = Utils.getContext();
        SharedPreferences.Editor editor = null;
        List<String> resources = new ArrayList<>();
        for (Screen screen : Screen.values()) resources.add(screen.resource);
        resources.add(SYNC_LINKS_SCREEN);
        resources.add(SYNC_FILTERS_SCREEN);
        for (String resource : resources) {
            int id = context.getResources().getIdentifier(resource, "xml", context.getPackageName());
            if (id == 0) continue;
            try (XmlResourceParser xml = context.getResources().getXml(id)) {
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                    String key = xml.getAttributeValue(ANDROID_NS, "key");
                    String value = xml.getAttributeValue(ANDROID_NS, "defaultValue");
                    if (key == null || !key.startsWith(KEY_PREFIX) || value == null
                            || !xml.getAttributeBooleanValue(ANDROID_NS, "persistent", true)
                            || preferences.contains(key)) continue;
                    boolean list = xml.getName().endsWith("ListPreference");
                    if (!list && !"true".equals(value) && !"false".equals(value)) continue;
                    if (editor == null) editor = preferences.edit();
                    if (list) editor.putString(key, value);
                    else editor.putBoolean(key, Boolean.parseBoolean(value));
                }
            } catch (IOException | XmlPullParserException e) {
                throw new IllegalStateException("Cannot read settings XML " + resource, e);
            }
        }
        if (editor != null) editor.apply();
    }

}
