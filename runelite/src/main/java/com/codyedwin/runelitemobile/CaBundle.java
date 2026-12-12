package com.codyedwin.runelitemobile;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Keeps a current Mozilla CA bundle next to the RuneLite client.
 *
 * <p>The embedded Java runtime is downloaded once and its {@code cacerts} can be older than the
 * certificates RuneScape and RuneLite start using after a game update. The Android shim's
 * {@code TrustStore} merges this bundle into the JVM store at launch, so a certificate rotation
 * does not need a new APK. The refresh uses Android's own networking (which tracks the system CA
 * store), not the JVM that is currently broken.</p>
 */
public final class CaBundle {
    private static final String TAG = "CaBundle";
    private static final String ASSET = "components/certs/cacert.pem";
    private static final String FILE_NAME = "cacert.pem";
    private static final String STAMP_NAME = ".cacert.refresh";
    private static final String[] SOURCES = {
            "https://curl.se/ca/cacert.pem",
            "https://raw.githubusercontent.com/bagder/ca-bundle/master/ca-bundle.crt"
    };
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final long REFRESH_MS = 7L * DAY_MS;

    private CaBundle() {
    }

    /**
     * @return the bundle the JVM should load, or {@code null} if none could be prepared.
     */
    public static File ensure(Context context) {
        File dir = Tools.getRuneLiteDir();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            Log.w(TAG, "RuneLite directory is not writable: " + dir);
            return null;
        }
        File out = new File(dir, FILE_NAME);
        if (!out.isFile()) {
            try {
                Tools.copyAssetFile(context, ASSET, dir.getAbsolutePath(), FILE_NAME, false);
            } catch (Exception e) {
                Log.w(TAG, "No bundled CA bundle", e);
            }
        }

        long now = System.currentTimeMillis();
        long age = out.isFile() ? now - out.lastModified() : Long.MAX_VALUE;
        File stamp = new File(dir, STAMP_NAME);
        long since = stamp.isFile() ? now - stamp.lastModified() : Long.MAX_VALUE;
        if (age > REFRESH_MS && since > DAY_MS) {
            touch(stamp);
            for (String source : SOURCES) {
                File tmp = new File(dir, FILE_NAME + ".tmp");
                if (!download(source, tmp)) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    continue;
                }
                if (isBundle(tmp)) {
                    //noinspection ResultOfMethodCallIgnored
                    out.delete();
                    if (tmp.renameTo(out)) {
                        Log.i(TAG, "Refreshed CA bundle from " + source);
                        break;
                    }
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
        return out.isFile() ? out : null;
    }

    private static void touch(File file) {
        try {
            //noinspection ResultOfMethodCallIgnored
            file.createNewFile();
            //noinspection ResultOfMethodCallIgnored
            file.setLastModified(System.currentTimeMillis());
        } catch (Exception ignored) {
        }
    }

    private static boolean download(String source, File out) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(source).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "RuneLite-Mobile-CA/1");
            try (InputStream in = connection.getInputStream();
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buffer = new byte[8192];
                int read;
                long total = 0;
                while ((read = in.read(buffer)) != -1) {
                    os.write(buffer, 0, read);
                    total += read;
                    if (total > 8L * 1024 * 1024) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Exception e) {
            Log.w(TAG, "CA bundle refresh failed from " + source, e);
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** A Mozilla bundle has 100+ certificates; reject error pages and truncated downloads. */
    private static boolean isBundle(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            int certs = 0;
            StringBuilder window = new StringBuilder();
            while ((read = in.read(buffer)) != -1) {
                window.append(new String(buffer, 0, read, StandardCharsets.ISO_8859_1));
                int index;
                while ((index = window.indexOf("BEGIN CERTIFICATE")) >= 0) {
                    certs++;
                    window.delete(0, index + "BEGIN CERTIFICATE".length());
                }
                if (window.length() > 4096) {
                    window.delete(0, window.length() - 4096);
                }
            }
            return certs > 50;
        } catch (Exception e) {
            return false;
        }
    }
}
