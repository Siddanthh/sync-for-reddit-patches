package app.syncit.extension;

/** Bridge to the bundle's account-aware preference reader, bound once at patch time. */
public final class RuntimeSettings {
    private RuntimeSettings() {}

    public static boolean enabled(String key) {
        return false;
    }

    public static int number(String key, int fallback) {
        return fallback;
    }
}
