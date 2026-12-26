package app.morphe.extension.syncforreddit.http;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import app.morphe.extension.syncforreddit.RedirectGfycatPatch;
import app.morphe.extension.syncforreddit.http.comments.FixMoreCommentsPatch;
import app.morphe.extension.syncforreddit.http.comments.PlayCommentVideoPatch;
import app.morphe.extension.syncforreddit.http.instagram.InstagramPatch;
import app.morphe.extension.syncforreddit.http.imgur.FixImgurProxyPatch;
import app.morphe.extension.syncforreddit.http.posts.FixPostLookupPatch;
import app.morphe.extension.syncforreddit.http.submit.InsertPicturePatch;
import app.morphe.extension.syncforreddit.http.submit.SubmitPicturePatch;
import app.morphe.extension.syncforreddit.http.posts.SuperscriptBracketsPatch;
import app.morphe.extension.syncforreddit.http.posts.TappableLinksPatch;
import app.morphe.extension.syncforreddit.http.posts.WebsitePreviewImagePatch;
import app.morphe.extension.syncforreddit.redirects.imgur.ImgurUnblock;
import app.morphe.extension.syncforreddit.ui.banner.SubredditBannerPatch;
import app.morphe.extension.syncforreddit.ui.comments.CommentMediaSizes;
import app.morphe.extension.syncforreddit.http.profile.ArchivedProfilePatch;
import app.morphe.extension.syncforreddit.http.imgur.RecoverThumbnailsPatch;
import app.morphe.extension.syncforreddit.mirror.MirrorTls;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;

/**
 * Sync bundles a modified Volley whose BasicNetwork issues okhttp3 calls directly, so a single
 * interceptor placed on the client it uses sees every Reddit API request.
 *
 * <p>Each interceptor here belongs to a patch of its own and passes requests straight through
 * unless that patch was included, so registering them all is harmless.
 *
 * @noinspection unused
 */
public final class OkHttpRequestHook {
    // A getter, Volley and Glide can each hand us the source or either derived client.
    // Always build siblings from the same source, never by wrapping one another.
    private static final Map<OkHttpClient, Clients> clients = new IdentityHashMap<>();

    private static final class Clients {
        final OkHttpClient source;
        OkHttpClient regular;
        OkHttpClient images;

        Clients(OkHttpClient source) {
            this.source = source;
        }
    }

    private OkHttpRequestHook() {}

    /**
     * Gives a client the interceptors and, where a mirrored site wants one, the means to offer
     * its client certificate.
     *
     * <p><b>The certificate is why this is here and not only on our own connections.</b> Sync
     * hands Glide a client of its own, so every picture and every profile picture on an
     * instance behind mutual TLS failed the handshake while the words of the post arrived
     * perfectly — which reads as the instance half-working. The factory offers it to the
     * reader's own instance and to nothing else, so a client that also talks to Reddit gives
     * nothing away.
     */
    private static void addInterceptors(OkHttpClient.Builder builder) {
        for (Interceptor interceptor : getInterceptors()) {
            builder.addInterceptor(interceptor);
        }
        // **After the interceptors, not before.** Each mirrored site registers itself as its
        // own class is first loaded, and it is building the interceptors that loads them -- so
        // asked any earlier the register is empty, no site is found to have a certificate, and
        // the client is built without one. Measured: not one line logged and every picture
        // still refused.
        MirrorTls.offerOn(builder);
        MirrorTls.offerEverywhere();
        // Added after the URL handlers so it sees the
        // request as it will go out: one that another of ours rewrote to the instance is
        // stamped too, whichever of them made it.
        builder.addInterceptor(MirrorTls.theirPassword());
        MirrorTls.answerChallenges();
    }

    /** Internal hint used to choose a still image instead of the video at the same URL. */
    public static final String IMAGE_REQUEST = "X-Sync-Up-Image";

    public static OkHttpClient installForImages(OkHttpClient client) {
        return variant(client, true);
    }

    public static OkHttpClient install(OkHttpClient client) {
        return variant(client, false);
    }

    private static synchronized OkHttpClient variant(OkHttpClient client, boolean images) {
        if (client == null) return null;
        Clients group = clients.get(client);
        if (group == null) group = new Clients(client);
        OkHttpClient existing = images ? group.images : group.regular;
        if (existing != null) return existing;

        OkHttpClient.Builder builder = group.source.newBuilder();
        if (images) {
            builder.addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                    .header(IMAGE_REQUEST, "1").build()));
        }
        addInterceptors(builder);
        if (images) {
            // The hint belongs to local handlers only. Strip it before network dispatch.
            builder.addInterceptor(chain -> {
                okhttp3.Request request = chain.request();
                if (request.header(IMAGE_REQUEST) != null) {
                    request = request.newBuilder().removeHeader(IMAGE_REQUEST).build();
                }
                return chain.proceed(request);
            });
        }
        OkHttpClient derived = builder.build();
        if (images) group.images = derived;
        else group.regular = derived;
        clients.put(group.source, group);
        clients.put(derived, group);
        return derived;
    }

    private static List<Interceptor> getInterceptors() {
        List<Interceptor> interceptors = new ArrayList<>();
        // First, so that it is the outermost and answers without anything below it running. A
        // mirrored post is not Reddit's and never reaches Reddit, so there is nothing for the
        // undelete to look for in it and nothing for the rest to correct — and the first
        // interceptor added is the one that gets to short-circuit the chain.
        interceptors.add(new InstagramPatch());
        // Beside the Instagram mirror and for the same reason: a mirrored post is not
        // Reddit's and never reaches it, so nothing below has anything to say about one.
        interceptors.add(new app.morphe.extension.syncforreddit.http.x.XPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.ui.previews.GalleryCounts());
        interceptors.add(new PlayCommentVideoPatch());
        interceptors.add(new TappableLinksPatch());
        // Below the one that writes bare addresses as links: both rewrite the same words, and
        // this one takes a backslash off a bracket rather than adding any, so neither can make
        // work for the other whichever order they run in.
        interceptors.add(new SuperscriptBracketsPatch());
        interceptors.add(new ArchivedProfilePatch());
        // Ahead of the undelete: both of these answer by reissuing the request against an
        // ordinary Imgur address, and a request reissued from here carries on down the chain
        // rather than starting again at the top. An image linked in a comment goes through the
        // proxy, which is why one has never been recovered.
        interceptors.add(new FixImgurProxyPatch());
        // Below the proxy fix, which is what turns Sync's own dead proxy addresses into
        // ordinary Imgur ones: a request it reissues carries on down the chain from there, so
        // this is where an Imgur address is finally what it appears to be. Above the undelete,
        // so that where no route answers the original request still reaches the archive.
        interceptors.add(new ImgurUnblock());
        interceptors.add(new RecoverThumbnailsPatch());
        interceptors.add(RedirectGfycatPatch.get());
        interceptors.add(new WebsitePreviewImagePatch());
        interceptors.add(new SubredditBannerPatch());
        interceptors.add(new CommentMediaSizes());
        // Last, so that the listing it builds is seen by everything above that reads one,
        // exactly as the response it stands in for would have been.
        interceptors.add(new FixPostLookupPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.http.posts.CrosspostGalleriesPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.ui.haptics.HapticsInterceptor());
        interceptors.add(new app.morphe.extension.syncforreddit.http.posts.FlairListPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.http.comments.PostedCommentPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.http.imgbb.ImgbbFullSizePatch());
        interceptors.add(new app.morphe.extension.syncforreddit.ui.mature.MatureNotice());
        interceptors.add(new FixMoreCommentsPatch());
        interceptors.add(new app.morphe.extension.syncforreddit.http.random.RandomSubredditPatch());
        interceptors.add(new SubmitPicturePatch());
        interceptors.add(new InsertPicturePatch());
        return interceptors;
    }
}
