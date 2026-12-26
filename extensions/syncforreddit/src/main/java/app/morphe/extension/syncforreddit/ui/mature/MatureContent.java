package app.morphe.extension.syncforreddit.ui.mature;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.morphe.extension.syncforreddit.api.RedditCredentials;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Turns on mature content for the signed-in account.
 *
 * <p>Reddit hides NSFW posts from apps like Sync unless the account moderates a community. So
 * this turns on the account's own mature content settings, and, where the account moderates
 * nothing yet, makes it a private community named after it, which only it can see. Every step
 * uses permissions Sync already asks for when signing in: {@code account} for the settings and
 * {@code modconfig} for the community. After a confirmed successful run, an account that already
 * moderates something is never given a second community.
 */
public final class MatureContent {
    private MatureContent() {}

    /** Hears each step as it starts, and how it ended. Called on the drawing thread. */
    public interface Listener {
        void step(String doing);

        void done(String said);

        void failed(String why);
    }

    private static final String API = "https://oauth.reddit.com";

    /**
     * Written between "r/" and a community's name, so the two are never broken across lines:
     * Android allows a break after a slash.
     */
    private static final String JOINED = "\u2060";
    private static final int TIMEOUT_MS = 15000;
    private static final int MOST_TRIES = 5;

    private static final ExecutorService WORKING = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "sync-up-mature-content");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** The account signed in, or null where nobody is. */
    @Nullable
    public static String account() {
        try {
            String name = com.laurencedawson.reddit_sync.singleton.a.d().h();
            if (name == null || name.isEmpty() || name.equalsIgnoreCase("Logged out")) {
                return null;
            }
            return name;
        } catch (Throwable ex) {
            return null;
        }
    }

    // Capture the credential and selected account for this confirmed operation.
    private static final class Session {
        final String account;
        final String authorization;
        final String agent;
        Session(String expected) throws Refused {
            account = expected;
            authorization = RedditCredentials.asTheReader();
            agent = RedditCredentials.userAgent();
            if (account == null || authorization == null)
                throw new Refused("Sign in and open your feed first.");
            stillCurrent();
        }
        void stillCurrent() throws Refused {
            if (!account.equalsIgnoreCase(MatureContent.account())
                    || !authorization.equals(RedditCredentials.asTheReader()))
                throw new Refused("Your account or sign-in changed. Check Reddit before trying again.");
        }
        String call(String method, String path, @Nullable String body,
                    @Nullable String type) throws IOException {
            stillCurrent();
            String result = request(this, method, path, body, type);
            stillCurrent();
            return result;
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean BUSY =
            new java.util.concurrent.atomic.AtomicBoolean();

    public static void turnOn(String account, boolean allowCreation, Listener listener) {
        if (!BUSY.compareAndSet(false, true)) {
            MAIN.post(() -> listener.failed("An account change is already in progress."));
            return;
        }
        WORKING.execute(() -> {
            try {
                run(new Session(account), allowCreation, listener);
            } catch (Refused refused) {
                MAIN.post(() -> listener.failed(refused.getMessage()));
            } catch (Throwable ex) {
                MAIN.post(() -> listener.failed("Could not confirm the result. Check your Reddit "
                        + "account settings before trying again; a change may already have succeeded."));
            } finally {
                BUSY.set(false);
            }
        });
    }

    private static void say(Listener listener, String doing) {
        MAIN.post(() -> listener.step(doing));
    }

    private static void run(Session session, boolean allowCreation, Listener listener)
            throws IOException {
        say(listener, "Checking your account…");
        JSONObject me = json(session.call("GET", "/api/v1/me", null, null));
        if (!session.account.equalsIgnoreCase(me.optString("name", "")))
            throw new Refused("Reddit's signed-in account does not match Sync. Refresh your feed.");
        if (!(me.opt("is_mod") instanceof Boolean))
            throw new Refused("Reddit did not report your moderator status. No changes made.");
        boolean moderates = me.optBoolean("is_mod", false);
        if (!moderates && !allowCreation)
            throw new Refused("This account does not moderate a community. No changes made.");
        String made = null;
        if (!moderates) {
            say(listener, "Creating your private community…");
            made = create(session, session.account);
            JSONObject about = json(session.call("GET", "/r/" + made + "/about", null, null))
                    .optJSONObject("data");
            if (about == null || !about.optBoolean("user_is_moderator", false)
                    || !"private".equalsIgnoreCase(about.optString("subreddit_type", "")))
                throw new Refused("A community may have been created, but its privacy or moderator "
                        + "status could not be confirmed. Check Reddit before continuing.");
        }
        say(listener, "Turning on mature content…");
        session.call("PATCH", "/api/v1/me/prefs",
                "{\"over_18\":true,\"search_include_over_18\":true}", "application/json");
        JSONObject prefs = json(session.call("GET", "/api/v1/me/prefs", null, null));
        if (!prefs.optBoolean("over_18", false) || !prefs.optBoolean("search_include_over_18", false))
            throw new Refused("Reddit did not confirm both changes. Check account settings.");
        final String community = made;
        MAIN.post(() -> listener.done(community == null
                ? "Reddit confirmed your mature content settings."
                : "Reddit confirmed your settings and private community r/" + JOINED + community + "."));
    }

    /** Makes the community, trying the next name along where one is taken. */
    private static String create(Session session, String account) throws IOException {
        String base = clean(account);
        if (base.length() < 3) {
            base = "u_" + base;
        }
        for (int i = 0; i < MOST_TRIES; i++) {
            String suffix = i == 0 ? "" : "_" + i;
            String name = base.substring(0, Math.min(base.length(), 21 - suffix.length()))
                    + suffix;
            String form = "api_type=json&type=private&link_type=any&wikimode=disabled"
                    + "&allow_top=false&show_media=true&lang=en"
                    + "&name=" + encode(name) + "&title=" + encode(name)
                    + "&public_description=" + encode("A private community for one.");
            JSONObject answer = json(session.call("POST", "/api/site_admin", form,
                    "application/x-www-form-urlencoded")).optJSONObject("json");
            JSONArray errors = answer == null ? null : answer.optJSONArray("errors");
            if (errors == null) throw new Refused("Reddit did not confirm creation. Check your communities before trying again.");
            if (errors.length() == 0) {
                return name;
            }
            JSONArray first = errors.optJSONArray(0);
            String code = first == null ? "" : first.optString(0, "");
            String words = first == null ? "" : first.optString(1, "");
            switch (code) {
                case "SUBREDDIT_EXISTS":
                    continue;
                case "RATELIMIT":
                    throw new Refused(waitFor(words));
                default:
                    throw new Refused("Reddit refused to create a private community. Check account eligibility.");
            }
        }
        throw new Refused("Every candidate name is taken. Check your communities on reddit.com "
                + "instead, then come back.");
    }

    private static String waitFor(String words) {
        Matcher minutes = Pattern.compile("(\\d+)\\s*minute").matcher(words);
        if (minutes.find()) {
            return "Reddit asks you to wait " + minutes.group(1) + " minutes before trying again.";
        }
        Matcher seconds = Pattern.compile("(\\d+)\\s*second").matcher(words);
        if (seconds.find()) {
            return "Reddit asks you to wait a moment before trying again.";
        }
        return "Reddit asks you to wait a while before trying again.";
    }

    /** A community's name allows letters, digits, and underscores, up to 21 characters. */
    public static String clean(String name) {
        String cleaned = name.replaceAll("[^A-Za-z0-9_]", "_");
        return cleaned.length() > 21 ? cleaned.substring(0, 21) : cleaned;
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8");
    }

    private static JSONObject json(String body) throws IOException {
        try {
            return new JSONObject(body);
        } catch (Exception ex) {
            throw new IOException("Reddit's answer could not be read");
        }
    }

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build();

    /**
     * One request as the reader, on a client of its own. okhttp rather than HttpURLConnection,
     * which refuses PATCH, the method Reddit's settings are changed with.
     */
    private static String request(Session session, String method, String path, @Nullable String body,
                               @Nullable String type) throws IOException {
        Request.Builder building = new Request.Builder()
                .url(API + path)
                .header("Authorization", session.authorization);
        String agent = session.agent;
        if (agent != null) {
            building.header("User-Agent", agent);
        }
        building.method(method, body == null ? null : RequestBody.create(
                body.getBytes(StandardCharsets.UTF_8), MediaType.get(type)));
        try (Response response = CLIENT.newCall(building.build()).execute()) {
            int code = response.code();
            ResponseBody content = response.body();
            String answer = content == null ? "" : content.string();
            if (code == 401) {
                throw new Refused("Your sign-in needs refreshing. Open your feed, then try "
                        + "again.");
            }
            if (code == 403) {
                throw new Refused(answer.toLowerCase(Locale.ROOT).contains("suspend")
                        ? "Reddit says this account is suspended."
                        : "Reddit refused the request. Check your account eligibility and permissions.");
            }
            if (code == 429) {
                throw new Refused("Reddit asks you to wait a while before trying again.");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("Reddit answered " + code);
            }
            return answer;
        }
    }

    /** Reddit said no, in words a reader can act on. */
    public static final class Refused extends IOException {
        Refused(String message) {
            super(message);
        }
    }
}
