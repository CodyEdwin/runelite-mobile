package com.codyedwin.runelitemobile.shim;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Mirrors the JRE's stdout/stderr to a file on /sdcard so the launcher log can be
 * read outside Android's scoped-storage sandbox. Falls back to the app's user.home
 * if /sdcard is not writable (All files access not granted).
 */
final class LogTee {
    private static final Object LOCK = new Object();
    private static PrintStream tee;

    private LogTee() {
    }

    static void install() {
        if (tee != null || Boolean.getBoolean("runelite.android.noSdcardLog")) return;

        String[] candidates = {
                "/sdcard/RuneLite/latestlog.txt",
                "/storage/emulated/0/RuneLite/latestlog.txt",
                "/sdcard/Download/RuneLite-latestlog.txt"
        };
        OutputStream file = null;
        String path = null;
        for (String candidate : candidates) {
            try {
                File f = new File(candidate);
                File dir = f.getParentFile();
                if (dir != null) dir.mkdirs();
                file = new FileOutputStream(f, false);
                path = candidate;
                break;
            } catch (Throwable ignored) {
            }
        }
        if (file == null) {
            System.err.println("[LogTee] no writable /sdcard log path");
            return;
        }

        final OutputStream target = file;
        final PrintStream originalOut = System.out;
        final PrintStream originalErr = System.err;
        tee = new PrintStream(new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                synchronized (LOCK) {
                    originalOut.write(b);
                    target.write(b);
                    if (b == '\n') {
                        originalOut.flush();
                        target.flush();
                    }
                }
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                synchronized (LOCK) {
                    originalOut.write(b, off, len);
                    target.write(b, off, len);
                    originalOut.flush();
                    target.flush();
                }
            }

            @Override
            public void flush() throws IOException {
                synchronized (LOCK) {
                    originalOut.flush();
                    target.flush();
                }
            }
        }, true, StandardCharsets.UTF_8);
        System.setOut(tee);
        System.setErr(tee);
        System.out.println("[LogTee] logging to " + path);
    }
}
