import java.nio.ByteBuffer;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import org.json.*;

class BackupRestoreTest {
    static class Held { String account = "demo", key = "fixture"; }
    static class S3BackupAccount<T> { String account() { return "demo"; } }
    static class S3Client {
        static class Failure extends Exception { Failure(String message) { super(message); } }
        static S3Client fromSettings() { return new S3Client(); }
        byte[] get(String key) { duringRead.run(); return payload; }
    }
    static class S3Settings {
        static boolean perAccount() { return true; }
        static String passphrase() { return ""; }
    }
    static class S3Crypt {
        static boolean isEncrypted(byte[] b) { return false; }
        static byte[] decrypt(byte[] b, String key) throws GeneralSecurityException { return null; }
    }
    static class Logger { static void printInfo(java.util.function.Supplier<String> ignored) {} }
    static class pa { static class q { static boolean j4(String k) { return k.equals("username"); } } }
    static class PrivateSettings { static boolean isPrivate(String k) { return k.equals("secret"); } }
    static class CompleteBackups {
        static Object defaultFor(String key) { return key.equals("scale") ? 1f : null; }
    }
    static class SharedPreferences {
        Map<String, Object> data = new HashMap<>();
        boolean writable = true;
        int writes;
        Map<String, ?> getAll() { return new HashMap<>(data); }
        Editor edit() { return new Editor(); }
        class Editor {
            Map<String, Object> changes = new HashMap<>();
            void putInt(String k, int v) { changes.put(k,v); }
            void putLong(String k, long v) { changes.put(k,v); }
            void putFloat(String k, float v) { changes.put(k,v); }
            void putBoolean(String k, boolean v) { changes.put(k,v); }
            void putString(String k, String v) { changes.put(k,v); }
            void putStringSet(String k, Set<String> v) { changes.put(k,v); }
            void apply() { writes++; data.putAll(changes); }
            boolean commit() { apply(); return writable; }
        }
    }
    static SharedPreferences store = new SharedPreferences();
    static byte[] payload;
    static Runnable duringRead = () -> {};
    static SharedPreferences requireRestoreStore(S3BackupAccount<SharedPreferences> target) { return store; }
// include S3Backup|private static int restore(|private static SharedPreferences currentStore(

    static int run(String json) throws Exception {
        payload = json.getBytes(StandardCharsets.UTF_8);
        return restore(new Held(), new S3BackupAccount<>());
    }
    static void fail(String json) throws Exception {
        try { run(json); throw new AssertionError("accepted " + json); }
        catch (S3Client.Failure expected) {}
    }
    public static void main(String[] args) throws Exception {
        store.data.put("flag", true);
        store.data.put("days", 8L);
        store.data.put("untouched", "local");
        fail("{\"flag\":false,\"bad\":[1]}");
        fail("{\"flag\":false} trailing");
        fail("{\"flag\":false,\"bad\":null}");
        fail("{\"flag\":\"false\"}");
        fail("{}");
        assert store.writes == 0;
        assert run("{\"days\":3,\"scale\":2,\"optional\":true,\"items\":[\"a\",\"b\"],\"username\":\"other\",\"secret\":\"x\"}") == 4;
        assert store.data.get("days").equals(3L) && store.data.get("scale").equals(2f);
        assert store.data.get("items").equals(Set.of("a","b"));
        assert !store.data.containsKey("username") && !store.data.containsKey("secret");
        assert store.data.get("untouched").equals("local") && store.data.get("flag").equals(true);
        assert run("{\"scale\":1.25}") == 1 && store.data.get("scale").equals(1.25f);
        duringRead = () -> store.data.put("days", 9L);
        fail("{\"days\":1}");
        assert store.data.get("days").equals(9L);
        duringRead = () -> {};
        store.writable = false;
        fail("{\"flag\":false}");
        System.out.println("S3 partial merge, malformed input, type, concurrent edit and disk failure checks passed");
    }
}
