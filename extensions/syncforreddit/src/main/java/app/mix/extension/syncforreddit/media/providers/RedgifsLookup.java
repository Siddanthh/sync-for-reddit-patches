package app.mix.extension.syncforreddit.media.providers;

import android.os.SystemClock;
import android.util.LruCache;
import java.util.Locale;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Shared public media metadata only. Each caller still owns its transport. */
public final class RedgifsLookup {
    private static final LruCache<String, RedgifsLookup> cache = new LruCache<>(128);
    private final long expires;
    public final int status;
    public final String hd, sd, poster, thumbnail;

    private RedgifsLookup(int status, JSONObject urls) {
        this.status = status;
        String high = url(urls, "hd");
        String low = url(urls, "sd");
        hd = high == null ? low : high;
        sd = low == null ? high : low;
        poster = url(urls, "poster");
        thumbnail = url(urls, "thumbnail");
        expires = SystemClock.elapsedRealtime() + (status == 200 ? 15 : 60) * 60_000L;
    }

    private static String url(JSONObject urls, String field) {
        if (urls == null) return null;
        String value = urls.optString(field);
        HttpUrl parsed = HttpUrl.parse(value);
        return parsed != null && parsed.isHttps() && parsed.username().isEmpty()
                && parsed.password().isEmpty() ? value : null;
    }

    public static synchronized RedgifsLookup get(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        RedgifsLookup entry = cache.get(key);
        if (entry == null || SystemClock.elapsedRealtime() < entry.expires) return entry;
        cache.remove(key);
        return null;
    }

    public static synchronized RedgifsLookup found(String id, JSONObject urls) {
        RedgifsLookup entry = new RedgifsLookup(200, urls);
        if (entry.hd != null && (entry.poster != null || entry.thumbnail != null)) {
            cache.put(id.toLowerCase(Locale.ROOT), entry);
        }
        return entry;
    }

    public static synchronized void missing(String id, int status) {
        if (status != 404 && status != 410) return;
        RedgifsLookup current = get(id);
        if (current == null) cache.put(id.toLowerCase(Locale.ROOT), new RedgifsLookup(status, null));
    }
}
