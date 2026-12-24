package app.morphe.extension.syncforreddit.http.comments;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.mix.extension.syncforreddit.media.video.RedditVideoLinkExtension;
import app.morphe.extension.shared.requests.PatchedditInterceptor;
import app.morphe.extension.syncforreddit.FixRedditVideoDownloadPatch;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Points comment video links at a playable, native-previewable rendition of the same nested asset. */
public class PlayCommentVideoPatch extends PatchedditInterceptor {
    private static final int MAX_LISTING_BYTES = 4 * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 256 * 1024;
    private static final int TIMEOUT_MS = 2500;
    private static final int MAX_LOOKUPS_PER_RESPONSE = 2;
    private static final int CACHE_SIZE = 64;

    // Both ordinary and JSON-escaped slashes. Only rewrite complete query-free player links
    // here, avoiding ambiguous HTML/Markdown suffixes. The tap router handles queries instead.
    private static final String SLASH = "\\\\?/";
    private static final Pattern PLAYER_LINK = Pattern.compile(
            "(?<![A-Za-z0-9_/@])https?:" + SLASH + SLASH + "[A-Za-z0-9.-]+"
                    + SLASH + "link" + SLASH + "[A-Za-z0-9]{1,64}"
                    + SLASH + "video" + SLASH + "[A-Za-z0-9]{1,64}"
                    + "(?:" + SLASH + "player)?(?:" + SLASH + ")?"
                    + "(?![A-Za-z0-9_./?#:%-]|" + SLASH + ")", Pattern.CASE_INSENSITIVE);

    private static final class Preview {
        final String url;
        final long until;
        Preview(String url, boolean found) {
            this.url = url;
            until = System.nanoTime() + TimeUnit.SECONDS.toNanos(found ? 300 : 30);
        }
    }

    private static final Map<String, Preview> previews =
            new LinkedHashMap<String, Preview>(CACHE_SIZE, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Preview> eldest) {
                    return size() > CACHE_SIZE;
                }
            };

    /** No Reddit account cookies/headers/interceptors are attached to public manifest requests. */
    private static final class Client {
        static final OkHttpClient INSTANCE = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false)
                .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build();
    }

    @Override
    public boolean isPatchIncluded() {
        return false; // Overridden by patch.
    }

    @NonNull
    @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        HttpUrl url = request.url();
        Response response = chain.proceed(request);
        if (!response.isSuccessful() || response.body() == null
                || !(url.host().equals("reddit.com") || url.host().endsWith(".reddit.com"))) return response;
        MediaType type = response.body().contentType();
        if (!worthReading(type) || response.body().contentLength() > MAX_LISTING_BYTES) return response;

        // Do not consume large listings or unchanged responses; leave their native bytes alone.
        String original;
        try (ResponseBody peek = response.peekBody(MAX_LISTING_BYTES + 1L)) {
            if (peek.contentLength() > MAX_LISTING_BYTES) return response;
            original = peek.string();
        } catch (IOException | RuntimeException | LinkageError ignored) {
            return response;
        }

        // Reddit sometimes labels JSON as text; never rewrite an actual HTML page or binary payload.
        String trimmed = original.trim();
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return response;
        Matcher player = PLAYER_LINK.matcher(original);
        if (!player.find()) return response;
        StringBuffer rewritten = new StringBuffer(original.length());
        int remaining = MAX_LOOKUPS_PER_RESPONSE;
        boolean changed = false;
        player.reset();
        while (player.find()) {
            String path = RedditVideoLinkExtension.playerPath(player.group().replace("\\/", "/"));
            if (path == null) {
                player.appendReplacement(rewritten, Matcher.quoteReplacement(player.group()));
                continue;
            }
            String replacement = cached(path);
            if (replacement == null && remaining > 0) {
                remaining--;
                replacement = lookup(path);
            }
            if (replacement == null) replacement = RedditVideoLinkExtension.hlsUrl(path);
            player.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
            changed = true;
        }
        if (!changed) return response;
        player.appendTail(rewritten);
        ResponseBody updated = ResponseBody.create(rewritten.toString(), type);
        response.close();
        return response.newBuilder()
                .body(updated)
                .removeHeader("Content-Length")
                .build();
    }

    private static boolean worthReading(@Nullable MediaType type) {
        return type == null || "text".equals(type.type()) || type.subtype().contains("json");
    }

    private static String cached(String path) {
        synchronized (previews) {
            Preview value = previews.get(path);
            if (value == null) return null;
            if (System.nanoTime() - value.until >= 0) {
                previews.remove(path);
                return null;
            }
            return value.url;
        }
    }

    /** Called on the bounded poster worker. Reuse the same rendition selector and nested identity. */
    public static String posterSource(String link) {
        String path = RedditVideoLinkExtension.videoPath(link);
        if (path == null) path = RedditVideoLinkExtension.playerPath(link);
        if (path == null) return null;
        String source = cached(path);
        if (source == null) source = lookup(path);
        // The fallback is a streaming playlist, not a bounded seekable video file.
        if (source != null && source.split("[?#]", 2)[0].endsWith(".mp4")) return source;
        if (link.startsWith("https://v.redd.it/") && link.split("[?#]", 2)[0].endsWith(".mp4")) return link;
        return null;
    }

    private static String lookup(String path) {
        String fallback = RedditVideoLinkExtension.hlsUrl(path);
        String manifest = RedditVideoLinkExtension.dashUrl(path);
        String preview = null;
        try (Response response = Client.INSTANCE.newCall(new Request.Builder().url(manifest).get().build()).execute()) {
            ResponseBody body = response.body();
            if (response.isSuccessful() && body != null && body.contentLength() <= MAX_MANIFEST_BYTES) {
                try (InputStream in = body.byteStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    for (int n; (n = in.read(buffer)) != -1; ) {
                        if (n > MAX_MANIFEST_BYTES - out.size()) throw new IOException("Oversized video manifest");
                        out.write(buffer, 0, n);
                    }
                    preview = FixRedditVideoDownloadPatch.previewLink(out.toByteArray(), manifest);

                }
            }
        } catch (IOException | RuntimeException | LinkageError ignored) {
            // The tap still plays the complete asset even if no single-file preview is available.
        }
        synchronized (previews) {
            previews.put(path, new Preview(preview == null ? fallback : preview, preview != null));
        }
        return preview == null ? fallback : preview;
    }
}
