/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.extension.syncforreddit.subreddit;

import android.os.SystemClock;
import android.util.Log;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import app.mix.extension.syncforreddit.CurrentAccount;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.mix.extension.syncforreddit.web.WebViewTransport;
import okhttp3.Request;

/**
 * What only the website's subreddit page carries: the weekly visitor and contribution counts and the
 * community highlights. Whichever features use it share one load per subreddit, reused for a while.
 */
final class SubredditPage {
    private static final long TTL_MS = 10 * 60 * 1000;
    private static final long LOAD_TIMEOUT_MS = 20_000;
    private static final long WAIT_MS = 15_000;
    private static final String HOST = "oauth.reddit.com";
    private static final int MAX_PAGES = 20;
    // Cards are named after the highlighted post, e.g. highlight_card_t3_1vmfizy.
    private static final Pattern CARD_ID = Pattern.compile("highlight_card_t3_([a-z0-9]+)");
    private static final long FAILURE_MS = 30_000L;
    private static final ExecutorService LOADER = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(MAX_PAGES));
    private static final Map<String, Load> pages = new LinkedHashMap<>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Load> eldest) {
            return size() > MAX_PAGES;
        }
    };

    final int visitors;
    final int contributions;
    final List<String> highlights;
    final String restrictionTitle;
    final String restrictionReason;

    private SubredditPage(int visitors, int contributions, List<String> highlights,
                          String restrictionTitle, String restrictionReason) {
        this.visitors = visitors;
        this.contributions = contributions;
        this.highlights = highlights;
        this.restrictionTitle = restrictionTitle;
        this.restrictionReason = restrictionReason;
    }

    /** The subreddit an API GET for r/<name>/<resource> is about, or null for any other request. */
    static String subreddit(Request request, String resource) {
        List<String> path = request.url().pathSegments();
        return "GET".equals(request.method()) && HOST.equals(request.url().host()) && path.size() == 3
                && "r".equals(path.get(0)) && resource.equals(path.get(2)) ? path.get(1) : null;
    }

    /** The subreddit's page, joining a load already under way for it or starting one. */
    static SubredditPage get(String subreddit) {
        String account = CurrentAccount.name();
        if (account == null) return null;
        String key = (account + "/" + subreddit).toLowerCase(Locale.ROOT);
        Load entry;
        synchronized (pages) {
            entry = pages.get(key);
            if (entry == null || entry.expired()) {
                try {
                    entry = new Load(account, subreddit);
                } catch (RejectedExecutionException full) {
                    return null;
                }
                pages.put(key, entry);
            }
        }
        try {
            SubredditPage result = entry.page.get(WAIT_MS, TimeUnit.MILLISECONDS);
            return account.equalsIgnoreCase(CurrentAccount.name()) ? result : null;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException error) {
            // A caller timeout must not cancel a request shared with another screen.
            return null;
        }
    }

    private static SubredditPage load(String account, String subreddit) {
        WebViewTransport.Result page = WebViewTransport.pageForAccount(account,
                "https://www.reddit.com/r/" + subreddit + "/", LOAD_TIMEOUT_MS);
        if (page == null || page.status != 200 || page.body == null) {
            Log.w("MixSync", "Subreddit page unavailable: HTTP " + (page == null ? 0 : page.status));
            return null;
        }
        Document document = Jsoup.parse(page.body);
        Element header = document.select("shreddit-subreddit-header").first();
        Set<String> highlights = new LinkedHashSet<>();
        for (Element card : document.select("community-highlight-card")) {
            Matcher id = CARD_ID.matcher(card.id());
            if (id.matches()) highlights.add(id.group(1));
        }
        // Mix's restriction marker, read from the same account-scoped page as weekly
        // stats and highlights. An ordinary failed request is not a restriction.
        Element unavailable = document.select("[data-testid=unavailable-subreddit-message]").first();
        String title = null;
        String reason = null;
        if (unavailable != null) {
            reason = bounded(unavailable.text(), 1000);
            for (Element scope = unavailable.parent(); scope != null && scope != document.body();
                 scope = scope.parent()) {
                Element heading = scope.select("[role=heading]").first();
                if (heading != null) {
                    title = bounded(heading.text(), 280);
                    break;
                }
            }
            if (title == null || title.isEmpty()) title = "This subreddit is unavailable";
        }
        return new SubredditPage(count(header, "weekly-active-users"),
                count(header, "weekly-contributions"),
                Collections.unmodifiableList(new ArrayList<>(highlights)), title, reason);
    }

    private static String bounded(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit) + "…";
    }

    private static int count(Element header, String attribute) {
        if (header == null) return -1;
        try {
            return Integer.parseInt(header.attr(attribute).trim());
        } catch (NumberFormatException error) {
            return -1;
        }
    }

    private static final class Load {
        final Future<SubredditPage> page;
        private volatile long expiresAt;

        Load(String account, String subreddit) {
            long queued = SystemClock.elapsedRealtime();
            page = LOADER.submit(() -> {
                SubredditPage result = null;
                try {
                    if (SystemClock.elapsedRealtime() - queued >= WAIT_MS) return null;
                    result = load(account, subreddit);
                    return result;
                } finally {
                    expiresAt = SystemClock.elapsedRealtime() + (result == null ? FAILURE_MS : TTL_MS);
                }
            });
        }

        boolean expired() {
            return page.isDone() && SystemClock.elapsedRealtime() >= expiresAt;
        }
    }
}
