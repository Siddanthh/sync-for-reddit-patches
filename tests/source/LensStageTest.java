import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;

class LensStageTest {
    @interface Nullable {}
    record Context(File getExternalCacheDir) {}
    record Uri(File file) {}
    record ComponentName() {}
    static class Logger {
        static void printInfo(Supplier<String> log) {}
        static void printDebug(Supplier<String> log) {}
    }
    static final int TOO_BIG = 4;
    static final java.util.concurrent.Executor FETCHING = Runnable::run;
    static final ArrayDeque<Runnable> pending = new ArrayDeque<>();
    static final class MAIN {
        static boolean post(Runnable r) { return pending.offer(r); }
    }
    static boolean publish = true, accept = true;
    static int fallback;
    static final List<File> sent = new ArrayList<>();
    static String kindOf(String url) { return "image/png"; }
    static String endingOf(String type) { return ".png"; }
    static ComponentName lensIn(Context c, String type) { return new ComponentName(); }
    static Uri shareable(Context c, File f) { return publish ? new Uri(f) : null; }
    static boolean handedOver(Context c, Uri uri, String kind, ComponentName lens) {
        if (accept) sent.add(uri.file());
        return accept;
    }
// include ui/search/NativeLens.java|public interface Otherwise|/**
// include ui/search/NativeLens.java|public static void searchFor(|/**
// include ui/search/NativeLens.java|private static final class Staged|/**
// include ui/search/NativeLens.java|private static Staged fetched(|/**

    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(s -> s.equals("fixture") ? new URLStreamHandler() {
            protected URLConnection openConnection(URL u) {
                return new HttpURLConnection(u) {
                    public void connect() {}
                    public void disconnect() {}
                    public boolean usingProxy() { return false; }
                    public int getResponseCode() { return 200; }
                    public InputStream getInputStream() {
                        return new ByteArrayInputStream(u.getPath().substring(1).getBytes());
                    }
                };
            }
        } : null);
        File cache = Files.createTempDirectory("lens-test").toFile();
        Context c = new Context(cache);
        Otherwise browser = () -> fallback++;
        searchFor(c, "fixture:/one", browser);
        searchFor(c, "fixture:/two", browser);
        pending.remove().run();
        pending.remove().run();
        assert Files.readString(sent.get(0).toPath()).equals("one") : "earlier Lens URI was overwritten";
        assert Files.readString(sent.get(1).toPath()).equals("two");
        for (String failure : List.of("large", "", "uri", "app")) {
            publish = !failure.equals("uri");
            accept = !failure.equals("app");
            searchFor(c, "fixture:/" + failure, browser);
            pending.remove().run();
            assert new File(cache, "lens").list().length == 2;
        }
        assert fallback == 4 && sent.size() == 2;
        System.out.println("Delayed Lens reads and failed handoff cleanup passed");
    }
}
