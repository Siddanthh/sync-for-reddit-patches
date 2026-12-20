/*
 * Copyright 2026 humzakh, IMXEren, wchill.
 * https://github.com/humzakh/HK-Morphe-Patches
 * https://gitlab.com/IMXEren/mix-patches
 * https://github.com/wchill/patcheddit
 *
 * See the included NOTICE file for GPLv3 section 7 terms.
 */
package app.mix.extension.syncforreddit.media.video;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared identity and URL mapping for ordinary Reddit videos and nested comment/post assets. */
public final class RedditVideoLinkExtension {
    private static final String HOST = "v.redd.it";
    private static final String HLS = "/HLSPlaylist.m3u8";
    private static final String DASH = "/DASHPlaylist.mpd";
    private static final String ID = "[A-Za-z0-9]{1,64}";
    private static final String FILE = "[A-Za-z0-9_.-]{1,256}";
    private static final Pattern PLAYER = Pattern.compile("/link/(" + ID + ")/video/(" + ID + ")(?:/player)?/?");
    private static final Pattern ASSET = Pattern.compile("/(link/" + ID + "/asset/" + ID + ")(?:/(" + FILE + "))?/?");
    private static final Pattern ORDINARY = Pattern.compile("/(" + ID + ")(?:/(" + FILE + "))?/?");

    private RedditVideoLinkExtension() {}

    private static URI parse(String text) {
        if (text == null || text.length() > 4096) return null;
        try {
            URI uri = new URI(text);
            String scheme = uri.getScheme();
            if (scheme == null || uri.getHost() == null || uri.getRawUserInfo() != null) return null;
            boolean https = scheme.equalsIgnoreCase("https");
            if (!https && !scheme.equalsIgnoreCase("http")) return null;
            int port = uri.getPort();
            if (port != -1 && port != (https ? 443 : 80)) return null;
            return uri;
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return null;
        }
    }

    private static boolean redditHost(String host) {
        switch (host.toLowerCase(Locale.ROOT)) {
            case "reddit.com":
            case "www.reddit.com":
            case "old.reddit.com":
            case "np.reddit.com":
            case "m.reddit.com":
            case "new.reddit.com":
            case "sh.reddit.com":
                return true;
            default:
                return false;
        }
    }

    /** Retain both IDs: v.redd.it/<asset> is not the nested asset endpoint. */
    public static String playerPath(String text) {
        URI uri = parse(text);
        if (uri == null || !redditHost(uri.getHost())) return null;
        Matcher match = PLAYER.matcher(uri.getRawPath());
        return match.matches() ? "link/" + match.group(1) + "/asset/" + match.group(2) : null;
    }

    public static String fixVideoLink(String text) {
        String path = playerPath(text);
        return path == null ? text : hlsUrl(path);
    }

    public static String hlsUrl(String path) {
        return "https://" + HOST + "/" + path + HLS;
    }

    public static String dashUrl(String path) {
        return "https://" + HOST + "/" + path + DASH;
    }

    /** Return the full identity for manifests and direct renditions, or leave native handling alone. */
    public static String videoPath(String text) {
        URI uri = parse(text);
        if (uri == null || !HOST.equalsIgnoreCase(uri.getHost())) return null;
        return videoPath(uri);
    }

    private static String videoPath(URI uri) {
        String path = uri.getRawPath();
        Matcher nested = ASSET.matcher(path);
        if (nested.matches() && validFile(nested.group(2))) return nested.group(1);
        // Do not interpret an incomplete/malformed nested asset as the ordinary video "link".
        if (path.startsWith("/link/") || path.equals("/link")) return null;
        Matcher ordinary = ORDINARY.matcher(path);
        return ordinary.matches() && validFile(ordinary.group(2)) ? ordinary.group(1) : null;
    }

    private static boolean validFile(String file) {
        return file == null || (!".".equals(file) && !"..".equals(file));
    }

    /** Only replace canonical HLS manifests at the native player's final source boundary. */
    public static String playbackSource(String source) {
        URI uri = parse(source);
        if (uri == null || !HOST.equalsIgnoreCase(uri.getHost()) || uri.getRawFragment() != null
                || !uri.getRawPath().endsWith(HLS)) return source;
        String path = videoPath(uri);
        return path == null ? source : dashUrl(path);
    }
}
