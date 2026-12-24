package app.morphe.extension.syncforreddit.http.comments;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;

import app.morphe.extension.shared.requests.PatchedditInterceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Normalizes confirmed compact comment/edit responses, preserving the original JSON fields.
 * The native parser accepts either whitespace format via the companion Mix hook.
 * @noinspection unused
 */
public class PostedCommentPatch extends PatchedditInterceptor {
    private static final long MAX_RESPONSE = 2L * 1024 * 1024;

    @Override
    public boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    @NonNull
    @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        String path = request.url().encodedPath();
        boolean comment = path.endsWith("/api/comment");
        if (!"POST".equals(request.method()) || !(request.url().host().equals("reddit.com") || request.url().host().endsWith(".reddit.com"))
                || !(comment || path.endsWith("/api/editusertext"))) {
            return chain.proceed(request);
        }
        Response response = chain.proceed(request);
        if (!response.isSuccessful() || response.body() == null) {
            return response;
        }
        try {
            if (response.body().contentLength() > MAX_RESPONSE) return response;
            ResponseBody peek = response.peekBody(MAX_RESPONSE + 1);
            if (peek.contentLength() > MAX_RESPONSE) return response;
            String reshaped = reshaped(peek.string(), comment);
            if (reshaped == null) return response;
            MediaType type = response.body().contentType();
            Response updated = response.newBuilder()
                    .removeHeader("Content-Length")
                    .body(ResponseBody.create(reshaped, type))
                    .build();
            response.close();
            return updated;
        } catch (Exception ex) {
            // Do not consume the original response when normalization is impossible.
            return response;
        }
    }

    /**
     * @param comment Whether it is a new comment, which Reddit counts as upvoted by its author.
     * @return The answer in the shape Sync reads, or null where it needs nothing.
     */
    @Nullable
    static String reshaped(String answer, boolean comment) {
        try {
            JSONObject root = new JSONObject(answer);
            JSONObject json = root.optJSONObject("json");
            if (json == null) return null;
            JSONArray errors = json.optJSONArray("errors");
            // An explicitly malformed or nonempty error value is not success.
            if (json.has("errors") && (errors == null || errors.length() != 0)) return null;
            JSONObject data = json.optJSONObject("data");
            JSONArray things = data == null ? null : data.optJSONArray("things");
            if (things == null || things.length() == 0) return null;
            JSONObject thing = things.optJSONObject(0);
            JSONObject fields = thing == null ? null : thing.optJSONObject("data");
            if (fields == null || !"t1".equals(thing.optString("kind"))
                    || fields.optString("id", "").isEmpty()) return null;
            boolean changed = false;
            if (errors == null) {
                json.put("errors", new JSONArray());
                changed = true;
            }
            if (comment && fields.isNull("likes")) {
                fields.put("likes", true);
                changed = true;
            }
            return changed ? root.toString() : null;
        } catch (Exception ex) {
            return null;
        }
    }
}
