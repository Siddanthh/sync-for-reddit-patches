class PickerMimeTest {
    record Uri(String type) {}
    static class Context {
        Context getContentResolver() { return this; }
        String getType(Uri uri) { return uri.type(); }
    }

// include api/RedditUploads.java|private static String kindOf(|private static String read(
    static void check(String reported, String name, String expected) {
        String actual = kindOf(new Context(), new Uri(reported), name);
        if (!expected.equals(actual)) throw new AssertionError(name + " expected " + expected + " got " + actual);
    }

    public static void main(String[] args) {
        check(" Image/PNG ; charset=UTF-8", "résumé + 100% #1", "image/png");
        check("image/webp; profile=\"a;b\"", "unexpected.jpg", "image/webp");
        check("image/*; q=1", "photo.PNG", "image/png");
        check("image/; charset=x", "a.webp", "image/webp");
        check("image/jpeg; ignored\r\nbroken", "document", "image/jpeg");
        check("image/*", "photo.PNG", "image/png");
        check(" IMAGE/PNG ", "document:42", "image/png");
        check("image/", "a.b.webp", "image/webp");
        check("image/jpeg\r\ninvalid", "photo.png", "image/png");
        check("image/svg+xml", "document", "image/svg+xml");
        check("image/heic", "odd name.jpg", "image/heic");
        check(null, "animation.GIF", "image/gif");
        check("application/octet-stream", "document", "image/jpeg");
        System.out.println("Picker MIME normalization and extension fallback passed");
    }
}
