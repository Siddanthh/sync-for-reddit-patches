/*
 * Ported from revanced-rif-patches (GPLv3):
 * https://github.com/MojiRS/revanced-rif-patches/commit/1215812d127df410af5baca14c75e8c98bda6eaf
 *
 * The finding is theirs: Reddit marks the pictures of some galleries as failed while the files
 * are still served, and they can be found again by asking i.redd.it for them. What is written
 * here differs in where it is called from and in what it has to write, since Sync reads a
 * gallery entry differently from rif.
 */

package app.morphe.extension.syncforreddit.gallery;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.regex.Matcher;
import java.net.URL;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;

import app.morphe.extension.shared.Logger;

/**
 * Putting a gallery back together where Reddit says its pictures have failed.
 *
 * <p>Reddit answers some galleries with nothing but <code>{"status":"failed"}</code> for every
 * picture: no size, no preview, no address. The files are still there — every one of the six in
 * the gallery this was written for answers at <code>i.redd.it/&lt;media id&gt;.jpeg</code> — so
 * what is missing is the answer rather than the picture.
 *
 * <p>Sync does not throw on such an entry. It writes an empty address for that picture and goes
 * on, so the gallery opens with nothing in it, which is what a reader sees as a gallery that
 * will not load. This finds each picture by asking i.redd.it for it and writes the entry Reddit
 * should have sent.
 *
 * <p>What is written has to be what <em>Sync</em> reads, which is not what rif reads. Sync takes
 * the address from <code>s.mp4</code> or <code>s.u</code>, and then, for anything that is not an
 * mp4, reads <code>p[0].u</code> for the preview without first asking whether <code>p</code> is
 * there — so an entry carrying only <code>s</code>, which is all rif needs, would take the whole
 * gallery down with <em>Could not load gallery</em>. Both are written here.
 *
 * <p>A gallery with nothing wrong is handed back untouched and asks nothing of the network. So
 * is one this cannot mend: where no picture is found, Sync is left with exactly what it was
 * given, and shows whatever it would have shown.
 *
 * @noinspection unused
 */
public final class GalleryRepair {
    private GalleryRepair() {}

    /** A media id is the only thing that is ever put into an address. */
    // Expiry detection adapted from TheLastWallaby's GalleryCompat (GPL-3.0).
    private static final Pattern EXPIRY = Pattern.compile("(?:^|&)(?:expires|exp)=([0-9]{1,13})(?=&|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MEDIA_ID = Pattern.compile("[A-Za-z0-9]+");

    /** Tried in this order, after whichever answered last. */
    private static final String[] EXTENSIONS = {"jpeg", "png", "gif", "webp", "jpg"};

    private static final int TIMEOUT_MS = 3000;

    /**
     * How many pictures may be looked for and found missing before the rest are given up on.
     * A gallery whose files are genuinely gone would otherwise cost one request per picture and
     * per extension, on a thread a reader is waiting behind.
     */
    private static final int MAX_MISSED = 2;

    /** The longest the whole repair may take, however many pictures there are. */
    private static final long MAX_LOOKING_MS = 10_000L;

    /** Galleries are uploaded in one format, so the one that answered last is tried first. */
    private static volatile String lastHit;

    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    /** Whether a picture is really there. Separated so that it can be answered in a test. */
    interface Probe {
        boolean exists(String url);
    }

    /**
     * Called with the gallery response as Sync has just read it, before Sync parses it.
     *
     * @return What Sync should parse: the response it was given, or a mended copy of it.
     */
    public static String process(String response) {
        String repaired = repair(response);
        app.morphe.extension.syncforreddit.ui.missing.MissingAlbums.read(repaired);
        return repaired;
    }

    public static String repair(String response) {
        if (!isPatchIncluded() || response == null || response.isEmpty()) {
            return response;
        }

        // Nothing is parsed for a response that cannot be holding a failed picture, since this
        // runs on every gallery that is opened.
        if (!response.contains("media_metadata") || !(response.contains("failed")
                || response.contains("expires=") || response.contains("Expires=")
                || response.contains("exp="))) {
            return response;
        }

        try {
            return repairOrThrow(response, GalleryRepair::reallyThere);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "gallery: could not mend the gallery: " + ex);
            return response;
        }
    }

    static String repairOrThrow(String response, Probe probe) throws JSONException {
        // A listing is either the object itself or, for a post fetched on its own, an array of
        // listings whose first one holds the post.
        Object root = new JSONTokener(response).nextValue();
        JSONObject listing;
        if (root instanceof JSONObject) {
            listing = (JSONObject) root;
        } else if (root instanceof JSONArray) {
            listing = ((JSONArray) root).getJSONObject(0);
        } else {
            return response;
        }

        JSONObject post = listing.getJSONObject("data").getJSONArray("children")
                .getJSONObject(0).getJSONObject("data");
        JSONObject meta = post.optJSONObject("media_metadata");
        JSONObject galleryData = post.optJSONObject("gallery_data");
        JSONArray items = galleryData == null ? null : galleryData.optJSONArray("items");
        if (meta == null || items == null) {
            return response;
        }

        // A valid image source can stand in for an expired thumbnail, with no network call.
        boolean repairedPreview = false;
        for (Iterator<String> keys = meta.keys(); keys.hasNext();) {
            JSONObject entry = meta.optJSONObject(keys.next());
            repairedPreview |= refreshPreview(entry);
        }

        if (!anythingBroken(meta) && !repairedPreview) {
            return response;
        }

        JSONArray kept = new JSONArray();
        int mended = 0;
        int usable = 0;
        int missed = 0;
        long until = System.nanoTime() + MAX_LOOKING_MS * 1_000_000L;

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            String id = item == null ? null : item.optString("media_id", null);
            if (id == null || !meta.has(id)) {
                // Not ours to mend, and Sync reads the item rather than the entry first.
                if (item != null) {
                    kept.put(item);
                }
                continue;
            }

            JSONObject previous = meta.optJSONObject(id);
            boolean expiredSource = expiredImageSource(previous);
            if (readable(previous) && !expiredSource) {
                usable++;
                kept.put(item);
                continue;
            }

            JSONObject found = null;
            if (missed < MAX_MISSED && System.nanoTime() < until) {
                found = lookFor(id, probe);
                if (found == null) {
                    missed++;
                }
            }

            if (found != null) {
                // Keep the original gallery item's caption and outbound URL;
                // only the media address changes. Preserve known dimensions as well.
                if (expiredSource && previous != null) {
                    JSONObject oldSource = previous.optJSONObject("s");
                    JSONObject newSource = found.optJSONObject("s");
                    if (oldSource != null && newSource != null) {
                        for (String dimension : new String[] {"x", "y"}) {
                            if (oldSource.optInt(dimension) > 0)
                                newSource.put(dimension, oldSource.optInt(dimension));
                        }
                    }
                }
                meta.put(id, found);
                mended++;
                usable++;
                kept.put(item);
            } else if (expiredSource && readable(previous)) {
                // Do not delete an otherwise structurally valid gallery item (or its caption)
                // merely because the direct image could not be recovered.
                usable++;
                kept.put(item);
            } else {
                // Sync asks the metadata for every item it keeps and throws where it is not
                // there, so an item with nothing behind it has to go as well.
                meta.remove(id);
            }
        }

        galleryData.put("items", kept);

        // An entry nothing refers to any more would still be read by anything that walks the
        // metadata rather than the items.
        for (String key : broken(meta)) {
            meta.remove(key);
        }

        if (usable == 0) {
            // Nothing to show. Sync is left with what it was given, so what the reader sees is
            // what they would have seen anyway rather than something of ours.
            return response;
        }

        final int count = mended;
        Logger.printInfo(() -> "gallery: found " + count + " picture(s) Reddit said had failed");
        return root.toString();
    }

    private static boolean anythingBroken(JSONObject meta) {
        if (!broken(meta).isEmpty()) return true;
        for (Iterator<String> keys = meta.keys(); keys.hasNext();) {
            if (expiredImageSource(meta.optJSONObject(keys.next()))) return true;
        }
        return false;
    }

    private static List<String> broken(JSONObject meta) {
        List<String> found = new ArrayList<>();
        Iterator<String> keys = meta.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!readable(meta.optJSONObject(key))) {
                found.add(key);
            }
        }
        return found;
    }

    /**
     * Whether Sync can read the entry without throwing: it takes the address out of {@code s},
     * and the preview out of {@code p} for anything that is not an mp4.
     */
    private static boolean readable(JSONObject entry) {
        if (entry == null) {
            return false;
        }
        JSONObject source = entry.optJSONObject("s");
        if (source == null) {
            return false;
        }
        if (source.has("mp4")) {
            return true;
        }
        JSONArray previews = entry.optJSONArray("p");
        return previews != null && previews.length() > 0;
    }

    /** Shared with preview consumers; identifies an explicitly expired Reddit image URL. */
    public static boolean expired(String url) {
        if (url == null || url.isEmpty()) return false;
        try {
            URI uri = new URI(url.replace("&amp;", "&"));
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null ||
                    !("i.redd.it".equalsIgnoreCase(host) || "preview.redd.it".equalsIgnoreCase(host)
                            || "external-preview.redd.it".equalsIgnoreCase(host))) return false;
            Matcher match = EXPIRY.matcher(uri.getRawQuery() == null ? "" : uri.getRawQuery());
            while (match.find()) {
                long end = Long.parseLong(match.group(1));
                if (match.group(1).length() <= 10) end *= 1000;
                if (end <= System.currentTimeMillis()) return true;
            }
        } catch (RuntimeException | java.net.URISyntaxException ignored) {}
        return false;
    }

    private static boolean expiredImageSource(JSONObject entry) {
        JSONObject source = entry == null ? null : entry.optJSONObject("s");
        // An expired video is not an image and must not be replaced with an arbitrary still.
        return source != null && !source.has("mp4") && expired(source.optString("u", ""));
    }

    private static boolean refreshPreview(JSONObject entry) throws JSONException {
        if (entry == null) return false;
        JSONObject source = entry.optJSONObject("s");
        JSONArray previews = entry.optJSONArray("p");
        if (source == null || source.has("mp4") || previews == null) return false;
        String url = source.optString("u", "");
        if (url.isEmpty() || expired(url)) return false;
        boolean changed = false;
        for (int i = 0; i < previews.length(); i++) {
            JSONObject preview = previews.optJSONObject(i);
            if (preview != null && expired(preview.optString("u", ""))) {
                preview.put("u", url);
                if (source.optInt("x") > 0) preview.put("x", source.optInt("x"));
                if (source.optInt("y") > 0) preview.put("y", source.optInt("y"));
                changed = true;
            }
        }
        return changed;
    }

    /** A Reddit gallery whose ordered items or metadata have been stripped. */
    public static boolean strippedGallery(JSONObject post) {
        if (post == null) return false;
        String id = post.optString("id");
        if (!id.matches("[a-z0-9]{1,13}")) return false;
        try {
            URI uri = new URI(post.optString("url"));
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || !("www.reddit.com".equalsIgnoreCase(host) || "reddit.com".equalsIgnoreCase(host))
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || !(("/gallery/" + id).equals(uri.getPath())
                         || ("/gallery/" + id + "/").equals(uri.getPath()))) return false;
        } catch (java.net.URISyntaxException ex) {
            return false;
        }
        JSONObject gallery = post.optJSONObject("gallery_data");
        JSONArray items = gallery == null ? null : gallery.optJSONArray("items");
        JSONObject meta = post.optJSONObject("media_metadata");
        return items == null || items.length() == 0 || meta == null || meta.length() == 0;
    }

    /**
     * Sync Up (RashKash103/sync-up, a08ec781): recover stripped gallery metadata from
     * the already fetched archive post. Independent of the failed-image repair toggle:
     * this is called only by archive recovery. No additional network requests.
     */
    public static boolean restoreArchivedGallery(JSONObject post, JSONObject archived) throws JSONException {
        if (!strippedGallery(post) || archived == null
                || !post.optString("id").equals(archived.optString("id"))) return false;
        JSONObject archiveGallery = archived.optJSONObject("gallery_data");
        JSONObject archiveMeta = archived.optJSONObject("media_metadata");
        JSONObject liveGallery = post.optJSONObject("gallery_data");
        JSONObject liveMeta = post.optJSONObject("media_metadata");
        JSONArray liveItems = liveGallery == null ? null : liveGallery.optJSONArray("items");
        boolean preserveOrder = liveItems != null && liveItems.length() != 0;
        JSONArray items = preserveOrder ? liveItems
                : archiveGallery == null ? null : archiveGallery.optJSONArray("items");
        if (items == null || items.length() == 0) return false;

        JSONObject keptMeta = liveMeta == null ? new JSONObject() : new JSONObject(liveMeta.toString());
        JSONArray keptItems = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            String mediaId = item == null ? "" : item.optString("media_id");
            if (!MEDIA_ID.matcher(mediaId).matches()) {
                if (preserveOrder) return false;
                continue;
            }
            JSONObject live = keptMeta.optJSONObject(mediaId);
            JSONObject entry = live != null && readable(live) ? live
                    : archiveEntry(mediaId, archiveMeta == null ? null : archiveMeta.optJSONObject(mediaId));
            if (entry == null) {
                // Do not discard any item belonging to an existing native ordered list.
                if (preserveOrder) return false;
                continue;
            }
            keptMeta.put(mediaId, entry);
            keptItems.put(item);
        }
        if (keptItems.length() == 0) return false;
        JSONObject gallery = liveGallery != null ? new JSONObject(liveGallery.toString())
                : archiveGallery != null ? new JSONObject(archiveGallery.toString()) : new JSONObject();
        gallery.put("items", keptItems);
        post.put("is_gallery", true);
        post.put("gallery_data", gallery);
        post.put("media_metadata", keptMeta);
        return true;
    }

    private static JSONObject archiveEntry(String id, JSONObject entry) throws JSONException {
        if (entry == null || !"valid".equals(entry.optString("status", "valid"))) return null;
        JSONObject source = entry.optJSONObject("s");
        if (source == null) return null;
        // Retain genuine animation metadata, not a guessed still image.
        if (source.has("mp4")) return !source.optString("mp4").isEmpty() ? new JSONObject(entry.toString()) : null;
        String mime = entry.optString("m");
        if ("Image".equals(entry.optString("e", "Image"))
                && ("image/jpeg".equals(mime) || "image/png".equals(mime)
                    || "image/webp".equals(mime) || "image/jpg".equals(mime))) {
            String url = "https://i.redd.it/" + id + "." + mime.substring(6);
            JSONObject still = new JSONObject(source.toString()).put("u", url);
            return new JSONObject(entry.toString()).put("s", still)
                    .put("p", new JSONArray().put(new JSONObject(still.toString())));
        }
        JSONArray previews = entry.optJSONArray("p");
        JSONObject first = previews == null ? null : previews.optJSONObject(0);
        return first != null && !first.optString("u").isEmpty() && !source.optString("u").isEmpty()
                ? new JSONObject(entry.toString()) : null;
    }

    /** @return An entry for the picture behind the id, or nothing where it cannot be found. */
    private static JSONObject lookFor(String mediaId, Probe probe) {
        if (!MEDIA_ID.matcher(mediaId).matches()) {
            return null;
        }

        List<String> order = new ArrayList<>();
        String first = lastHit;
        if (first != null) {
            order.add(first);
        }
        for (String extension : EXTENSIONS) {
            if (!extension.equals(first)) {
                order.add(extension);
            }
        }

        for (String extension : order) {
            String url = "https://i.redd.it/" + mediaId + "." + extension;
            boolean there;
            try {
                there = probe.exists(url);
            } catch (Throwable ex) {
                there = false;
            }
            if (!there) {
                continue;
            }
            lastHit = extension;
            try {
                return entryFor(url, extension);
            } catch (JSONException ex) {
                return null;
            }
        }
        return null;
    }

    /**
     * The entry Reddit should have sent, written the way Sync reads one.
     *
     * <p>The sizes are written as zero because the picture has not been fetched and asking for
     * its size would cost another request for something Sync does not read here. The preview is
     * the picture itself, which is what Sync falls back to for an animation anyway.
     */
    static JSONObject entryFor(String url, String extension) throws JSONException {
        boolean animated = extension.equals("gif");

        JSONObject source = new JSONObject();
        source.put("u", url);
        source.put("x", 0);
        source.put("y", 0);

        JSONObject preview = new JSONObject();
        preview.put("u", url);
        preview.put("x", 0);
        preview.put("y", 0);
        JSONArray previews = new JSONArray();
        previews.put(preview);

        JSONObject entry = new JSONObject();
        entry.put("status", "valid");
        entry.put("e", animated ? "AnimatedImage" : "Image");
        entry.put("m", "image/" + (extension.equals("jpg") ? "jpeg" : extension));
        entry.put("s", source);
        entry.put("p", previews);
        return entry;
    }

    /**
     * Asks whether the picture is there without fetching it.
     *
     * <p>Redirects are not followed on purpose: asked for a type it does not hold, i.redd.it
     * answers 307 towards a page rather than saying no, so only a plain 200 counts. This runs on
     * the thread Volley parses a response on, never the drawing thread.
     */
    private static boolean reallyThere(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("HEAD");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("Accept", "image/*");
            return connection.getResponseCode() == 200;
        } catch (Throwable ex) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
