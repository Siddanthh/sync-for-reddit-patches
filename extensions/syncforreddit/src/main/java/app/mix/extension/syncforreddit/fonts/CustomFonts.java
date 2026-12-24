/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.extension.syncforreddit.fonts;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.morphe.extension.shared.Utils;

/**
 * Fonts the user added, offered next to Sync's own in its typeface lists. Each is stored as a file in
 * the app's storage and chosen by an id above Sync's own typeface numbers.
 */
@SuppressWarnings("unused")
public final class CustomFonts {
    private static final String TAG = "MixFonts";
    /** Sync numbers its own typefaces 1 to 15, so added fonts start well clear of them. */
    static final int FIRST_ID = 1000;
    /** Reserved below the imported-font range; never changes stored user font IDs. */
    private static final int GOOGLE_SANS_FLEX = 999;
    private static final String FLEX_ASSET = "sync_up_fonts/googlesansflex.ttf";
    private static final Map<Integer, Typeface> flex = new HashMap<>();
    private static final String STORE = "mix_fonts";
    private static final String KEY = "fonts";
    private static final String DIR = "fonts";
    private static final Map<Integer, Typeface> loaded = new HashMap<>();

    private CustomFonts() {
    }

    static final class Font {
        final int id;
        final String label;
        final String file;

        Font(int id, String label, String file) {
            this.id = id;
            this.label = label;
            this.file = file;
        }
    }

    /** The typeface for Sync's typeface number [id], or null for Sync's own numbers and fonts that don't load. */
    public static Typeface typeface(int id) {
        if (id == GOOGLE_SANS_FLEX) return flex(400, false);
        // Expressive declares this temporary style lock. Without it, native/custom selections
        // are unchanged; explicit imported fonts and non-sans native families are preserved.
        if (id < FIRST_ID && "googlesansflex".equals(
                app.morphe.extension.syncforreddit.settings.SyncUpSettings.word("sync_up_font", "sync"))) {
            switch (id) {
                case 1: return flex(300, false);
                case 9: case 11: return flex(400, false);
                case 2: case 12: return flex(500, false);
                case 3: case 13: return flex(700, false);
                case 8: case 14: return flex(400, true);
                default: break;
            }
        }
        return id < FIRST_ID ? null : load(id);
    }

    private static synchronized Typeface flex(int weight, boolean italic) {
        Context context = Utils.getContext();
        if (context == null) return null;
        int key = weight * 2 + (italic ? 1 : 0);
        if (flex.containsKey(key)) return flex.get(key);
        try {
            Typeface face;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                face = new Typeface.Builder(context.getAssets(), FLEX_ASSET)
                        .setFontVariationSettings("'wght' " + weight)
                        .setWeight(weight).setItalic(italic).build();
            } else {
                face = Typeface.createFromAsset(context.getAssets(), FLEX_ASSET);
                if (italic || weight >= 700) face = Typeface.create(face, italic
                        ? (weight >= 700 ? Typeface.BOLD_ITALIC : Typeface.ITALIC) : Typeface.BOLD);
            }
            if (face != null) flex.put(key, face);
            return face;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * [id], or Sync's first typeface when it names an added font that was removed or no longer loads,
     * so a choice of a removed font reads as Sync's default everywhere, its typeface list included.
     */
    public static int fallback(int id) {
        if (id == GOOGLE_SANS_FLEX) {
            if (flex(400, false) != null) return id;
        } else if (id < FIRST_ID || load(id) != null) return id;
        Context context = Utils.getContext();
        int values = context.getResources().getIdentifier("typeface_values", "array", context.getPackageName());
        try {
            return Integer.parseInt(context.getResources().getStringArray(values)[0]);
        } catch (RuntimeException e) {
            Log.w(TAG, "typeface fallback unreadable: " + e.getClass().getSimpleName());
            return id;
        }
    }

    /** Sync's typeface names followed by the added fonts that load. */
    public static String[] labels(String[] builtIn) {
        List<String> all = new ArrayList<>(java.util.Arrays.asList(builtIn));
        if (flex(400, false) != null) all.add("Google Sans Flex");
        for (Font font : usable()) all.add(font.label);
        return all.toArray(new String[0]);
    }

    /** Sync's typeface numbers followed by those of the added fonts that load, in [labels]'s order. */
    public static String[] values(String[] builtIn) {
        List<String> all = new ArrayList<>(java.util.Arrays.asList(builtIn));
        if (flex(400, false) != null) all.add(Integer.toString(GOOGLE_SANS_FLEX));
        for (Font font : usable()) all.add(Integer.toString(font.id));
        return all.toArray(new String[0]);
    }

    /** The added fonts whose file is there and loads as a typeface. */
    static List<Font> usable() {
        List<Font> usable = new ArrayList<>();
        for (Font font : all()) if (load(font.id) != null) usable.add(font);
        return usable;
    }

    static synchronized List<Font> all() {
        List<Font> fonts = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs().getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                fonts.add(new Font(item.optInt("id"), item.optString("label"), item.optString("file")));
            }
        } catch (JSONException e) {
            Log.w(TAG, "fonts unreadable");
        }
        return fonts;
    }

    /** Adds [file], already in the fonts folder, as [label]. */
    static synchronized void add(String label, File file) {
        List<Font> fonts = all();
        int id = FIRST_ID;
        for (Font font : fonts) id = Math.max(id, font.id + 1);
        fonts.add(new Font(id, label, file.getName()));
        save(fonts);
    }

    static synchronized void rename(int id, String label) {
        List<Font> fonts = all();
        for (int i = 0; i < fonts.size(); i++) {
            Font font = fonts.get(i);
            if (font.id == id) fonts.set(i, new Font(id, label, font.file));
        }
        save(fonts);
    }

    static synchronized void remove(int id) {
        List<Font> fonts = all();
        for (int i = fonts.size() - 1; i >= 0; i--) {
            Font font = fonts.get(i);
            if (font.id != id) continue;
            //noinspection ResultOfMethodCallIgnored
            new File(folder(), font.file).delete();
            fonts.remove(i);
        }
        loaded.remove(id);
        save(fonts);
    }

    private static void save(List<Font> fonts) {
        JSONArray array = new JSONArray();
        try {
            for (Font font : fonts) {
                array.put(new JSONObject().put("id", font.id).put("label", font.label).put("file", font.file));
            }
        } catch (JSONException e) {
            Log.w(TAG, "fonts not saved");
            return;
        }
        prefs().edit().putString(KEY, array.toString()).apply();
    }

    private static synchronized Typeface load(int id) {
        if (loaded.containsKey(id)) return loaded.get(id);
        Typeface typeface = null;
        for (Font font : all()) {
            if (font.id == id) typeface = read(new File(folder(), font.file));
        }
        loaded.put(id, typeface);
        return typeface;
    }

    /**
     * [file] as a typeface, or null when it is missing or not a usable font. Variable fonts load with
     * their default instance.
     */
    static Typeface read(File file) {
        if (!file.isFile() || file.length() == 0) return null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return new Typeface.Builder(file).build();
            Typeface typeface = Typeface.createFromFile(file);
            // Older Android hands back the default typeface when the file isn't a font.
            return typeface == null || typeface.equals(Typeface.DEFAULT) ? null : typeface;
        } catch (RuntimeException e) {
            Log.w(TAG, "font unreadable: " + e.getClass().getSimpleName());
            return null;
        }
    }

    static File folder() {
        File folder = new File(Utils.getContext().getFilesDir(), DIR);
        //noinspection ResultOfMethodCallIgnored
        folder.mkdirs();
        return folder;
    }

    private static SharedPreferences prefs() {
        return Utils.getContext().getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }
}
