import java.util.*;
import java.util.function.Supplier;
import java.text.SimpleDateFormat;

class AutoBackupTest {
    static final String PREFIX = "sync_backup_", SUFFIX = ".txt", STAMP = "yyyyMMdd-HHmmss";
    static String user = "one";
    static int local, remote;
    static boolean folderWorks = true, cloudWorks;
    static Map<String,Long> written = new HashMap<>(), sent = new HashMap<>();
    static class Activity {}
    static class SharedPreferences {}
    static class SyncUpSettings { static String account() { return user; } }
    record S3BackupAccount<T>(String account) {}
    static class S3Backup {
        static boolean isPatchIncluded() { return true; }
        static boolean wantedAutomatically() { return true; }
        static S3BackupAccount<SharedPreferences> captureAccount() { return new S3BackupAccount<>(user); }
        static long lastSent(String account) { return sent.getOrDefault(account, 0L); }
        static boolean sendAutomatically(S3BackupAccount<SharedPreferences> owner) {
            remote++;
            if (cloudWorks) sent.put(owner.account(), System.currentTimeMillis());
            return cloudWorks;
        }
    }
    static class h8 { static class a { static boolean c() { return true; } } }
    static class Logger { static void printInfo(Supplier<String> message) {} }
    static class Utils {
        static void runOnBackgroundThread(Runnable run) { run.run(); }
        static Utils getContext() { return new Utils(); }
        Utils getContentResolver() { return this; }
        String getType(DocumentFile doc) { return doc.type; }
    }
    static class DocumentFile {
        String name, type = "text/plain";
        boolean deleted;
        DocumentFile[] children;
        DocumentFile(String name) { this.name = name; }
        String getName() { return name; }
        DocumentFile getUri() { return this; }
        DocumentFile[] listFiles() { return children; }
        boolean delete() { return deleted = true; }
    }
    static boolean isPatchIncluded() { return true; }
    static boolean wanted() { return true; }
    static long every() { return 86400000L; }
    static long lastWritten(String account) { return written.getOrDefault(account, 0L); }
    static void noteWritten(String account, long when) { written.put(account, when); }
    static boolean writeOne(String account) { local++; return folderWorks; }
// include settings/AutoBackup.java|private static final Set<String> checked|private AutoBackup()
// include settings/AutoBackup.java|public static void atAppOpen|/**
// include settings/AutoBackup.java|private static void prune(|// endregion

    public static void main(String[] args) {
        DocumentFile folder = new DocumentFile("folder");
        DocumentFile note = new DocumentFile("sync_backup_000-notes.txt");
        DocumentFile directory = new DocumentFile("sync_backup_20240101-120000.txt");
        directory.type = "vnd.android.document/directory";
        DocumentFile old = new DocumentFile("sync_backup_20250101-120000.txt");
        DocumentFile recent = new DocumentFile("sync_backup_20260101-120000.txt");
        folder.children = new DocumentFile[]{note, directory, old, recent};
        prune(folder, 1);
        assert old.deleted && !recent.deleted && !note.deleted && !directory.deleted : "unsafe retention";
        atAppOpen(null);
        assert local == 1 && remote == 1;
        checked.clear();
        cloudWorks = true;
        atAppOpen(null);
        assert local == 1 && remote == 2 : "local success suppressed S3 retry";
        user = "two";
        folderWorks = false;
        atAppOpen(null);
        assert local == 2 && remote == 3 : "first account blocked the second";
        checked.clear();
        folderWorks = true;
        atAppOpen(null);
        assert local == 3 && remote == 3 : "S3 success suppressed local retry";
        atAppOpen(null);
        assert local == 3 && remote == 3;
        System.out.println("Automatic backup destination, account retry and safe retention checks passed");
    }
}
