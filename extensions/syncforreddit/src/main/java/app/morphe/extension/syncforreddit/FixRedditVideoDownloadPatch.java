package app.morphe.extension.syncforreddit;

import android.util.Pair;
import androidx.annotation.Nullable;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;


/**
 * @noinspection unused
 */
public class FixRedditVideoDownloadPatch {
    private static @Nullable Pair<Integer, String> getBestMpEntry(Element element) {
        var representations = element.getElementsByTagName("Representation");
        Pair<Integer, String> best = null;

        for (int i = 0; i < representations.getLength(); i++) {
            Element representation = (Element) representations.item(i);
            var bandwidthStr = representation.getAttribute("bandwidth");
            try {
                var bandwidth = Integer.parseInt(bandwidthStr);
                var baseUrl = representation.getElementsByTagName("BaseURL").item(0);
                if (baseUrl == null || bandwidth < 0) continue;
                String url = baseUrl.getTextContent().trim();
                if (!url.isEmpty() && (best == null || bandwidth > best.first))
                    best = new Pair<>(bandwidth, url);
            } catch (NumberFormatException ignored) {
            }
        }

        return best;
    }

    private static String[] parse(byte[] data) throws ParserConfigurationException, IOException, SAXException {
        var adaptionSets = DocumentBuilderFactory
                .newInstance()
                .newDocumentBuilder()
                .parse(new ByteArrayInputStream(data))
                .getElementsByTagName("AdaptationSet");

        String videoUrl = null;
        String audioUrl = null;

        for (int i = 0; i < adaptionSets.getLength(); i++) {
            Element element = (Element) adaptionSets.item(i);
            var contentType = element.getAttribute("contentType");
            if (contentType.isEmpty()) {
                String mime = element.getAttribute("mimeType");
                if (mime.isEmpty()) {
                    Element rep = (Element) element.getElementsByTagName("Representation").item(0);
                    if (rep != null) mime = rep.getAttribute("mimeType");
                }
                if (mime.startsWith("video/")) contentType = "video";
                else if (mime.startsWith("audio/")) contentType = "audio";
            }
            var bestEntry = getBestMpEntry(element);
            if (bestEntry == null) continue;

            if (contentType.equalsIgnoreCase("video")) {
                videoUrl = bestEntry.second;
            } else if (contentType.equalsIgnoreCase("audio")) {
                audioUrl = bestEntry.second;
            }
        }

        return new String[]{videoUrl, audioUrl};
    }

    public static String[] getLinks(byte[] data) {
        try {
            return parse(data);
        } catch (ParserConfigurationException | IOException | SAXException e) {
            return new String[]{null, null};
        }
    }
}
