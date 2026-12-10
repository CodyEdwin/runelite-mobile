package com.codyedwin.runelitemobile.runeliteupdate;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.codyedwin.runelitemobile.views.ProgressLayout;

import com.codyedwin.runelitemobile.Tools;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;

/** Android side of {@link RuneLiteBootstrap}: launch-time update, settings dialog. */
public final class RuneLiteUpdates {
    private static final String TAG = "RuneLiteUpdates";
    private static final String CERT_ASSET = "runelite-update/runelite.crt";
    private static final String BUNDLED_VERSION_ASSET = "components/runelite/version";

    private RuneLiteUpdates() {
    }

    public static RuneLiteBootstrap bootstrap(Context context) throws IOException {
        try (InputStream cert = context.getAssets().open(CERT_ASSET)) {
            RuneLiteBootstrap b = new RuneLiteBootstrap(Tools.getRuneLiteDir(), cert, Tools.getRuneLiteAndroidJar());
            b.setUserAgent("RuneLite-Android-Launcher/" + Tools.APP_NAME);
            return b;
        }
    }

    /** "4e8b0bc5f-1.13.7-SNAPSHOT" -> "1.13.7-SNAPSHOT" */
    public static String bundledVersion(Context context) {
        try (InputStream in = context.getAssets().open(BUNDLED_VERSION_ASSET)) {
            String v = Tools.read(in).trim();
            int dash = v.indexOf('-');
            if (dash > 0 && v.substring(0, dash).matches("[0-9a-fA-F]{6,40}")) v = v.substring(dash + 1);
            return v;
        } catch (IOException e) {
            return "bundled";
        }
    }

    /**
     * Run on a background thread right before RuneLite starts: update if the mode asks for it
     * (failures, e.g. offline, just keep the installed version) and pick the client to launch.
     */
    public static RuneLiteBootstrap.LaunchPlan prepareLaunch(Activity activity) {
        UpdaterStatus.begin();
        try {
            RuneLiteBootstrap b = bootstrap(activity);

            // RuneLite 1.13.10 replaced the Sidebar and broke the custom plugin stack
            // (zero-size sidebar, ClientToolbar NPE, missing gameval classes, lambda
            // failures). Use the last official release with the old sidebar, so the
            // original UI works exactly. This is still an official client, never the
            // bundled copy. The 1.13.9 jars are downloaded from repo.runelite.net on
            // first use; the normal bootstrap only carries the latest release.
            RuneLiteBootstrap.Manifest old = b.loadManifest("1.13.9");
            boolean oldBroken = old == null || !old.compatible;
            if (!oldBroken)
            {
                // Older 1.13.9 installs used RuneLite's "runtime" API jar, which has no
                // gameval classes (VarbitID etc.), so several plugins failed to load.
                // Our asset uses the full runelite-api jar; reinstall when it is missing.
                boolean hasFullApi = false;
                for (RuneLiteBootstrap.Artifact artifact : old.classpath)
                {
                    if ("runelite-api-1.13.9.jar".equals(artifact.name))
                    {
                        hasFullApi = true;
                        break;
                    }
                }
                oldBroken = !hasFullApi;
            }
            if (!oldBroken)
            {
                try
                {
                    oldBroken = b.verifyFiles(old, true) != null;
                }
                catch (Exception e)
                {
                    oldBroken = true;
                }
            }
            if (oldBroken)
            {
                try (InputStream in = activity.getAssets().open("runelite-update/1.13.9.json"))
                {
                    UpdaterStatus.log("installing the official 1.13.9 client for the original mobile sidebar");
                    old = b.installManifest(Tools.read(in), (msg, pct) ->
                            ProgressLayout.setProgress(ProgressLayout.DOWNLOAD_RUNELITE, pct, msg));
                }
                catch (Exception e)
                {
                    Log.w(TAG, "Could not install RuneLite 1.13.9", e);
                    UpdaterStatus.log("couldn't install RuneLite 1.13.9 (" + UpdaterStatus.reason(e) + ")");
                    toast(activity, "Couldn't install the original-sidebar RuneLite 1.13.9: " + e.getMessage());
                    old = null;
                }
                finally
                {
                    ProgressLayout.clearProgress(ProgressLayout.DOWNLOAD_RUNELITE);
                }
            }
            if (old != null && old.compatible)
            {
                b.pin("1.13.9");
                RuneLiteBootstrap.LaunchPlan oldPlan = b.planLaunch(null);
                if (!oldPlan.isBundled())
                {
                    UpdaterStatus.log("using official RuneLite 1.13.9 for the original mobile sidebar");
                    Log.i(TAG, "Launching RuneLite 1.13.9 (official, original sidebar)");
                    return oldPlan;
                }
            }

            // No usable 1.13.9: use the latest official release. Never the bundled copy.
            b.setMode(RuneLiteBootstrap.MODE_OFFICIAL);
            UpdaterStatus.log("client mode latest official");
            try {
                RuneLiteBootstrap.UpdateResult r = b.checkForUpdate((msg, pct) ->
                        ProgressLayout.setProgress(ProgressLayout.DOWNLOAD_RUNELITE, pct, msg));
                Log.i(TAG, r.message + (r.compat != null ? "\n" + r.compat : ""));
                UpdaterStatus.log(r.message + (r.downloaded ? " (" + UpdaterStatus.bytes(r.bytesDownloaded) + " downloaded)" : ""));
                if (r.downloaded || (r.compat != null && !r.compat.isCompatible())) toast(activity, r.message);
            } catch (IOException e) {
                Log.w(TAG, "RuneLite update check failed", e);
                UpdaterStatus.log("couldn't check for updates (" + UpdaterStatus.reason(e) + ")");
                toast(activity, "Couldn't check for RuneLite updates: " + e.getMessage());
            } finally {
                ProgressLayout.clearProgress(ProgressLayout.DOWNLOAD_RUNELITE);
            }

            RuneLiteBootstrap.LaunchPlan plan = b.planLaunch(null);
            if (plan.isBundled()) {
                throw new IOException("No official RuneLite release is installed and it could not be downloaded");
            }
            if (plan.note != null) {
                Log.i(TAG, plan.note);
                toast(activity, plan.note);
            }
            Log.i(TAG, "Launching RuneLite " + plan.version + " (official)");
            UpdaterStatus.log("launching RuneLite " + plan.version + " (official)");
            return plan;
        } catch (Exception e) {
            Log.w(TAG, "No official RuneLite available", e);
            UpdaterStatus.log("no official RuneLite available: " + UpdaterStatus.reason(e));
            throw new RuntimeException("RuneLite Mobile only runs official RuneLite releases. "
                    + "Connect to the internet so it can download the latest one, then press PLAY again.", e);
        }
    }

    /** Where the shim confirms that {@code version} started (see LaunchConfirm in the shim). */
    public static File okFile(Context context, String version) throws IOException {
        return new File(bootstrap(context).getOkDir(), RuneLiteBootstrap.safeName(version));
    }

    /* ------------------------------------------------------------------ dialog */

    public static void showDialog(Activity activity) {
        final RuneLiteBootstrap b;
        try {
            b = bootstrap(activity);
        } catch (IOException e) {
            Tools.showError(activity, e);
            return;
        }
        RuneLiteBootstrap.State state = b.loadState();
        new AlertDialog.Builder(activity)
                .setTitle("RuneLite client\n" + statusLine(state))
                .setMessage("Always the latest official RuneLite release. The bundled client is never used.")
                .setPositiveButton("Check for RuneLite updates", (d, w) -> checkNow(activity, b))
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private static String statusLine(RuneLiteBootstrap.State state) {
        StringBuilder sb = new StringBuilder();
        sb.append("Official installed: ").append(state.current != null ? state.current : "none");
        if (state.previous != null) sb.append(" (fallback ").append(state.previous).append(')');
        if (state.latestSeen != null && !state.latestSeen.equals(state.current)) sb.append("\nLatest release: ").append(state.latestSeen);
        if (state.lastCheck > 0) sb.append("\nLast check: ").append(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(state.lastCheck)));
        if (state.lastError != null) sb.append("\n").append(state.lastError);
        return sb.toString();
    }

    private static void checkNow(Activity activity, RuneLiteBootstrap b) {
        toast(activity, "Checking for RuneLite updates…");
        new Thread(() -> {
            String message;
            try {
                RuneLiteBootstrap.UpdateResult r = b.checkForUpdate((msg, pct) ->
                        ProgressLayout.setProgress(ProgressLayout.DOWNLOAD_RUNELITE, pct, msg));
                message = r.message;
                if (r.compat != null) Log.i(TAG, r.compat.toString());
            } catch (IOException e) {
                Log.w(TAG, "RuneLite update check failed", e);
                message = "RuneLite update check failed: " + e.getMessage();
            } finally {
                ProgressLayout.clearProgress(ProgressLayout.DOWNLOAD_RUNELITE);
            }
            final String text = message;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                new AlertDialog.Builder(activity)
                        .setTitle("RuneLite client")
                        .setMessage(text)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        }, "RuneLiteUpdateCheck").start();
    }

    private static void toast(Activity activity, String text) {
        activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_LONG).show());
    }
}
