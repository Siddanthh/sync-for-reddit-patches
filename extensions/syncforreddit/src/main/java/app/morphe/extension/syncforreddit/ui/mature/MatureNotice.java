package app.morphe.extension.syncforreddit.ui.mature;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;

import app.morphe.extension.shared.requests.PatchedditInterceptor;
import okhttp3.HttpUrl;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Explain only the exact successful, single-post mature-content placeholder. */
public class MatureNotice extends PatchedditInterceptor {
    private static final long LIMIT = 128 * 1024;
    @Override public boolean isPatchIncluded() { return false; }
    @NonNull @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        okhttp3.Request request = chain.request();
        Response response = chain.proceed(request);
        if (!"GET".equals(request.method()) || !response.isSuccessful()
                || !feed(request.url()) || response.body() == null) return response;
        try (ResponseBody sample = response.peekBody(8192)) {
            if (!sample.string().contains("14m5j89")) return response;
        } catch (Exception ignored) {
            return response;
        }
        try (ResponseBody peek = response.peekBody(LIMIT + 1)) {
            if (peek.contentLength() > LIMIT) return response;
            JSONObject listing = new JSONObject(peek.string());
            JSONObject data = listing.optJSONObject("data");
            JSONArray children = data == null ? null : data.optJSONArray("children");
            if (children == null || children.length() != 1) return response;
            JSONObject post = children.optJSONObject(0);
            JSONObject fields = post == null ? null : post.optJSONObject("data");
            if (fields == null || !"t3_14m5j89".equals(fields.optString("name"))
                    || !"u_redditmaturecontent".equalsIgnoreCase(fields.optString("subreddit"))
                    || !"redditmaturecontent".equalsIgnoreCase(fields.optString("author")))
                return response;
            fields.put("title", "Reddit is hiding this community's mature posts from Sync");
            fields.put("selftext", "Reddit limits mature posts in third-party apps. "
                    + "If you are 18 or older, see Settings, Filters, Show mature content.");
            fields.remove("selftext_html");
            Response updated = response.newBuilder().removeHeader("Content-Length")
                    .removeHeader("Content-Encoding")
                    .body(ResponseBody.create(listing.toString(), response.body().contentType()))
                    .build();
            response.close();
            return updated;
        } catch (Exception ignored) {
            return response;
        }
    }
    private static boolean feed(HttpUrl url) {
        if (!"https".equals(url.scheme()) || !"oauth.reddit.com".equals(url.host())) return false;
        List<String> parts = url.pathSegments();
        if (parts.size() < 2 || parts.size() > 3 || !"r".equals(parts.get(0))) return false;
        String name = parts.get(1).replaceFirst("\\.json$", "");
        if (!name.matches("[A-Za-z0-9_]{1,21}") || name.startsWith("u_")) return false;
        String after = url.queryParameter("after");
        if (after != null && !after.isEmpty() && !"null".equals(after)) return false;
        return parts.size() == 2 || parts.get(2).matches("(?:hot|new|top|rising|controversial|best|gilded)?(?:\\.json)?");
    }
}
