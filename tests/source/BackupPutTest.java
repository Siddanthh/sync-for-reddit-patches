import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLException;

class BackupPutTest {
    static class S3Signer {
// include settings/S3Signer.java|public static final String ALGORITHM|
    }
    static class S3Client {
// include settings/S3Client.java|private static final int CONNECTING|/** @return A client
// include settings/S3Client.java|void put(String key|/** @return Every object
// include settings/S3Client.java|private byte[] request(|private static String check
        static String check(String advice) { return advice; }
        String explain(int code, byte[] error) { return String.valueOf(code); }
    }

    static byte[] saved;
    static int rejection, attempts;
    static class Storage extends HttpURLConnection {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        Storage(URL url) { super(url); }
        public void disconnect() {}
        public void connect() {}
        public boolean usingProxy() { return false; }
        public OutputStream getOutputStream() { return out; }
        public InputStream getInputStream() {
            return new ByteArrayInputStream(method.equals("GET") ? saved : new byte[0]);
        }
        public int getResponseCode() {
            String condition = getRequestProperty("If-None-Match");
            if (method.equals("PUT")) {
                attempts++;
                assert "*".equals(condition);
                assert getRequestProperty("Authorization").contains(
                        "SignedHeaders=host;if-none-match;x-amz-content-sha256;x-amz-date,");
                if (rejection != 0) return rejection;
                if (saved != null && "*".equals(condition)) return 412;
                saved = out.toByteArray();
            } else {
                assert condition == null;
                assert !getRequestProperty("Authorization").contains("if-none-match");
            }
            return 200;
        }
    }

    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> protocol.equals("fixture") ? new URLStreamHandler() {
            protected URLConnection openConnection(URL url) { return new Storage(url); }
        } : null);
        var client = new S3Client("fixture://local", "region", "bucket", true, "id", "dummy");
        String key = "account/sync_backup_20260101-120000.txt";
        client.put(key, new byte[]{1}, "text/plain");
        try {
            client.put(key, new byte[]{2}, "text/plain");
            throw new AssertionError("same-second PUT replaced an existing backup");
        } catch (S3Client.Failure expected) {
            assert expected.getMessage().contains("already exists");
        }
        assert Arrays.equals(client.get(key), new byte[]{1});
        // A concurrent operation or an endpoint refusing conditional uploads must
        // never cause an unconditional retry, including for encrypted backups.
        for (int code : new int[]{409, 501}) {
            rejection = code;
            int before = attempts;
            try {
                client.put(key + ".enc", new byte[]{3}, "application/octet-stream");
                throw new AssertionError("refused upload reported success");
            } catch (S3Client.Failure expected) {
                assert expected.getMessage().equals(String.valueOf(code));
            }
            assert attempts == before + 1;
            assert Arrays.equals(client.get(key), new byte[]{1});
        }
        System.out.println("Conditional backup creation and unchanged download passed");
    }
}
