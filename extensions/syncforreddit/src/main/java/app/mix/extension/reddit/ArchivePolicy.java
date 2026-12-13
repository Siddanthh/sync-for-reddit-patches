package app.mix.extension.reddit;

import java.util.concurrent.TimeUnit;

/** Shared by Arctic Shift JSON, per-ID storage and the restoration memory cache. */
public final class ArchivePolicy {
    private ArchivePolicy() {}
    public static String cacheMinutes() { return "60"; }
    public static String listingRetries() { return "2"; }
    public static final long HIT_MS = TimeUnit.MINUTES.toMillis(Long.parseLong(cacheMinutes()));
    public static final long MISS_MS = Math.min(HIT_MS, TimeUnit.MINUTES.toMillis(10));
}
