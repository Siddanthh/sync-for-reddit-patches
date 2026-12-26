/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 * See included NOTICE for GPLv3 §7(b) and §7(c) terms.
 */
package app.mix.extension.syncforreddit.subreddit;

import androidx.annotation.NonNull;
import org.json.JSONObject;
import java.io.IOException;
import java.util.List;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Attach a confirmed restriction to an initial subreddit error, without changing its status. */
public final class SubredditRestrictionInterceptor implements Interceptor {
    static final String TITLE = "mix_restriction_title";
    static final String REASON = "mix_restriction_reason";

    public static OkHttpClient.Builder install(OkHttpClient.Builder builder) {
        return builder.addInterceptor(new SubredditRestrictionInterceptor());
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        Response response = chain.proceed(request);
        if (response.isSuccessful() || chain.call().isCanceled() || !"GET".equals(request.method())
                || !"oauth.reddit.com".equals(request.url().host())) return response;
        List<String> path = request.url().pathSegments();
        if (path.size() < 2 || path.size() > 3 || !"r".equals(path.get(0))) return response;
        String subreddit = path.get(1).replaceFirst("\\.json$", "");
        if (!subreddit.matches("[A-Za-z0-9_]{1,21}")) return response;
        String after = request.url().queryParameter("after");
        if (after != null && !after.isEmpty() && !"null".equals(after)) return response;
        String resource = path.size() == 2 ? "" : path.get(2);
        boolean about = "about.json".equals(resource);
        boolean listing = resource.isEmpty() || resource.matches(
                "(?:new|hot|top|best|rising|controversial)?\\.json");
        if (!about && !listing) return response;
        try {
            JSONObject json;
            try {
                json = new JSONObject(response.peekBody(65536).string());
            } catch (Exception ignored) {
                json = new JSONObject();
            }
            if ((response.code() == 403 || response.code() == 404 || response.code() == 410)
                    && "banned".equals(json.optString("reason"))) {
                json.put(TITLE, "This community has been banned");
                json.put(REASON, "");
            } else if (response.code() >= 500 && about) {
                SubredditPage page = SubredditPage.get(subreddit);
                if (page == null || page.restrictionTitle == null || chain.call().isCanceled()) return response;
                json.put(TITLE, page.restrictionTitle);
                json.put(REASON, page.restrictionReason == null ? "" : page.restrictionReason);
            } else {
                return response;
            }
            Response marked = Responses.replace(response, json.toString());
            response.close();
            return marked;
        } catch (Exception ignored) {
            // Retain the original failure and let the ordinary native error path run.
            return response;
        }
    }
}
