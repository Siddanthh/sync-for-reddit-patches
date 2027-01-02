import java.io.*;
import java.nio.file.*;
import java.util.*;

class PictureDragTest {
    record Context(File getExternalCacheDir) {}
    record Uri(File file) {}
    record ClipDescription(String label, String[] types) {}
    record ClipData(ClipDescription description, Item item) { record Item(Uri uri) {} }
    record Shadow(View view, File source, BitmapFactory.Options bounds) {}
    static class BitmapFactory {
        static class Options { boolean inJustDecodeBounds; String outMimeType = "image/png"; }
        static void decodeFile(String path, Options options) {}
    }
    static class Logger { static void printInfo(java.util.function.Supplier<String> text) {} }
    static class NativeLens {
        static boolean publish;
        static Uri shareable(Context c, File file) { return publish ? new Uri(file) : null; }
    }
    static class Haptics {
        static final int DRAG_START = 1, DRAG_OUT = 2;
        static void perform(View v, int a, int b) {}
    }
    static class app { static class morphe { static class extension { static class syncforreddit { static class ui { static class haptics { static class Haptics extends PictureDragTest.Haptics {} } } } } } }
    record View(Context getContext, File source, boolean accept) {
        static final int DRAG_FLAG_GLOBAL = 1, DRAG_FLAG_GLOBAL_URI_READ = 2;
        boolean startDragAndDrop(ClipData data, Shadow shadow, Object state, int flags) {
            assert flags == 3;
            sent = data.item().uri().file();
            return accept;
        }
    }
    static File sent;
    static File sourceOf(View v) { return v.source(); }
// include ui/images/PictureDrag.java|private static final String FOLDER|/** The longest
// include ui/images/PictureDrag.java|private static boolean pickUp(|/** @return The file the viewer
// include ui/images/PictureDrag.java|private static File copied(|/** The picture itself

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("drag-test");
        Path folder = Files.createDirectory(root.resolve(FOLDER));
        Path original = Files.writeString(folder.resolve("picture.png"), "original");
        Path sibling = Files.writeString(folder.resolve("other"), "keep");
        var context = new Context(root.toFile());
        var view = new View(context, original.toFile(), true);
        assert !pickUp(view);
        assert Files.exists(original) && Files.exists(sibling) : "drag removed original or sibling";
        assert folder.toFile().list().length == 2;
        NativeLens.publish = true;
        assert !pickUp(new View(context, original.toFile(), false));
        assert !sent.exists();
        assert pickUp(view);
        assert !Files.isSameFile(original, sent.toPath());
        assert Files.readString(sent.toPath()).equals("original");
        assert Files.readString(original).equals("original") && Files.readString(sibling).equals("keep");
        assert !pickUp(new View(context, root.resolve("missing").toFile(), true));
        assert folder.toFile().list().length == 3;
        System.out.println("Drag ownership, refused publication, declined drag and successful handoff passed");
    }
}
