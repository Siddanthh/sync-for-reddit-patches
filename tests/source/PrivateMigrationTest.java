import java.util.*;

class PrivateMigrationTest {
    @interface Nullable {}
    static final Map<String,String> REGISTERED = Map.of("key", "private");
    static class Logger {
        static void printInfo(java.util.function.Supplier<String> message) { throw new AssertionError(message.get()); }
    }
    record Context(SharedPreferences prefs) {
        static final int MODE_PRIVATE = 0;
        SharedPreferences getSharedPreferences(String file, int mode) { return prefs; }
    }
// include settings/PrivateSettings.java|public static synchronized void put(Context|/**

    // A failed Android commit can update memory without updating disk.
    static class SharedPreferences extends Store {}
    static class Store {
        class Editor {
            Editor remove(String k) { memory.remove(k); return this; }
            Editor putString(String k, String v) { memory.put(k,v); return this; }
            void apply() { Store.this.apply(); }
            boolean commit() { return Store.this.commit(); }
        }
        final Map<String,String> disk = new HashMap<>(), memory = new HashMap<>();
        boolean fail;
        boolean contains(String key) { return memory.containsKey(key); }
        Map<String,String> getAll() { return memory; }
        String getString(String key, String fallback) { return memory.getOrDefault(key, fallback); }

        Editor edit() { return new Editor(); }
        Store putString(String key, String value) { memory.put(key, value); return this; }
        boolean commit() {
            if (fail) return false;
            disk.clear();
            disk.putAll(memory);
            return true;
        }
        void apply() { commit(); }
        void restart() { memory.clear(); memory.putAll(disk); }
    }

// include settings/PrivateSettings.java|private static final java.util.Set<String> deferredKeys|/** The signed-in account
    public static void main(String[] args) {
        var source = new SharedPreferences();
        var target = new SharedPreferences();
        source.putString("key", " legacy ").apply();
        target.fail = true;
        assert moveOut(source, target, "key").equals("legacy");
        assert source.disk.containsKey("key") : "lost the only durable copy";
        assert moveOut(source, target, "key").equals("legacy");
        assert source.disk.containsKey("key") : "mistook memory for durable state";
        deferredKeys.clear(); // Fresh process.
        source.restart();
        target.restart();
        target.fail = false;
        assert moveOut(source, target, "key").equals("legacy");
        assert "legacy".equals(target.disk.get("key"));
        assert !source.disk.containsKey("key");
        source.putString("key", "older").apply();
        assert moveOut(source, target, "key").equals("legacy");
        assert "legacy".equals(target.disk.get("key"));
        assert !source.disk.containsKey("key");
        var legacy = new SharedPreferences();
        var destination = new SharedPreferences();
        legacy.putString("key", "old").apply();
        destination.fail = true;
        assert moveOut(legacy, destination, "key").equals("old");
        destination.fail = false;
        put(new Context(destination), "key", "  ");
        deferredKeys.clear();
        legacy.restart();
        destination.restart();
        assert moveOut(legacy, destination, "key").isEmpty() : "cleared secret returned on restart";
        assert !legacy.contains("key");
        put(new Context(destination), "key", " new ");
        assert destination.getString("key", "").equals("new");
        System.out.println("Private settings migration and restart checks passed");
    }
}
