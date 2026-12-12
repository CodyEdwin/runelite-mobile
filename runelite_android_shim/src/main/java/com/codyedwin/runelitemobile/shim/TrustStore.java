package com.codyedwin.runelitemobile.shim;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.Enumeration;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * Rebuilds the JVM trust store from the runtime's bundled cacerts plus a current Mozilla CA
 * bundle.
 *
 * <p>The Java runtime on Android is downloaded once and then reused forever, but RuneScape
 * rotates the certificates on its config servers with game updates. When that happens the
 * runtime store is too old to build a path to the new root, so every HTTPS request fails with
 * {@code PKIX path building failed} before the client can even fetch {@code jav_config} and
 * update its gamepack. This class makes that self-healing: the launcher keeps
 * {@code cacert.pem} current, and this merge runs before RuneLite or OkHttp touches TLS.</p>
 *
 * <p>Two things are installed because different clients use different routes:</p>
 * <ul>
 *   <li>a merged JKS file referenced by {@code javax.net.ssl.trustStore*}, which
 *       {@code TrustManagerFactory.init((KeyStore) null)} and therefore OkHttp read;</li>
 *   <li>the default {@link SSLContext}, which {@code SSLContext.getDefault()} users read.</li>
 * </ul>
 *
 * <p>Must be called as the first statement of {@link AndroidRuneLite#main(String[])} so the
 * properties and context are in place before RuneLite creates its HTTP clients.</p>
 */
public final class TrustStore {
    private static final char[] PASSWORD = "changeit".toCharArray();
    private static final String OUT_NAME = "runelite-truststore.jks";

    private TrustStore() {
    }

    public static void install() {
        try {
            KeyStore merged = KeyStore.getInstance("JKS");
            merged.load(null, PASSWORD);

            int runtime = copyRuntimeCerts(merged);
            int mozilla = copyPemCerts(merged, caBundle());
            if (runtime == 0 && mozilla == 0) {
                System.err.println("TrustStore: no certificates found, keeping the runtime store");
                return;
            }

            // For TrustManagerFactory.init((KeyStore) null) and anything that reads the
            // standard trust store system properties (OkHttp on Android does this).
            try {
                File home = new File(System.getProperty("user.home", ".")).getAbsoluteFile();
                //noinspection ResultOfMethodCallIgnored
                home.mkdirs();
                File out = new File(home, OUT_NAME);
                File tmp = new File(home, OUT_NAME + ".tmp");
                try (OutputStream os = new FileOutputStream(tmp)) {
                    merged.store(os, PASSWORD);
                }
                if (!tmp.renameTo(out)) {
                    //noinspection ResultOfMethodCallIgnored
                    out.delete();
                    if (!tmp.renameTo(out)) {
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                        throw new java.io.IOException("cannot replace " + out);
                    }
                }
                System.setProperty("javax.net.ssl.trustStore", out.getAbsolutePath());
                System.setProperty("javax.net.ssl.trustStoreType", merged.getType());
                System.setProperty("javax.net.ssl.trustStorePassword", new String(PASSWORD));
            } catch (Throwable t) {
                System.err.println("TrustStore: could not write the merged store: " + t);
            }

            // For SSLContext.getDefault() users.
            try {
                TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tmf.init(merged);
                SSLContext context = SSLContext.getInstance("TLS");
                context.init(null, tmf.getTrustManagers(), null);
                SSLContext.setDefault(context);
            } catch (Throwable t) {
                System.err.println("TrustStore: could not install the default SSL context: " + t);
            }

            System.out.println("TrustStore: loaded " + runtime + " runtime + " + mozilla
                    + " Mozilla CA certificates");
        } catch (Throwable t) {
            System.err.println("TrustStore: unable to refresh the CA store: " + t);
        }
    }

    private static int copyRuntimeCerts(KeyStore merged) {
        File cacerts = new File(System.getProperty("java.home", ""), "lib/security/cacerts");
        if (!cacerts.isFile()) {
            return 0;
        }
        for (String type : new String[]{"JKS", KeyStore.getDefaultType(), "PKCS12"}) {
            int added = 0;
            try (InputStream in = new FileInputStream(cacerts)) {
                KeyStore source = KeyStore.getInstance(type);
                source.load(in, PASSWORD);
                for (Enumeration<String> aliases = source.aliases(); aliases.hasMoreElements(); ) {
                    String alias = aliases.nextElement();
                    if (!source.isCertificateEntry(alias)) {
                        continue;
                    }
                    Certificate cert = source.getCertificate(alias);
                    if (cert != null && merged.getCertificateAlias(cert) == null) {
                        merged.setCertificateEntry(alias, cert);
                        added++;
                    }
                }
                return added;
            } catch (Exception ignored) {
                // Wrong store type (or a truncated cacerts): try the next one, then the PEM.
            }
        }
        return 0;
    }

    private static int copyPemCerts(KeyStore merged, File pem) {
        if (pem == null || !pem.isFile()) {
            return 0;
        }
        int added = 0;
        try (InputStream in = new FileInputStream(pem)) {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            Collection<? extends Certificate> certs = cf.generateCertificates(in);
            int index = 0;
            for (Certificate cert : certs) {
                if (cert != null && merged.getCertificateAlias(cert) == null) {
                    merged.setCertificateEntry("mozilla-" + (index++), cert);
                    added++;
                }
            }
        } catch (Exception e) {
            System.err.println("TrustStore: could not read " + pem + ": " + e);
        }
        return added;
    }

    private static File caBundle() {
        String path = System.getProperty("runelite.android.caBundle");
        if (path != null) {
            File file = new File(path);
            if (file.isFile()) {
                return file;
            }
        }
        File file = new File(System.getProperty("user.home", "."), "cacert.pem");
        return file.isFile() ? file : null;
    }
}
