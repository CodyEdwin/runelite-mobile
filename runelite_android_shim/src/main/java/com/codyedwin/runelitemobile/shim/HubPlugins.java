package com.codyedwin.runelitemobile.shim;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.SwingUtilities;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;

/**
 * Applies the launcher's Plugin Hub list: plugins switched off there are disabled (and stopped),
 * switched on are enabled, removed ones are uninstalled, and runelite.android.hubInstall adds hub
 * plugins (one-time move of the plugins the APK used to bundle).
 */
final class HubPlugins {
    private HubPlugins() {
    }

    private static Set<String> list(String key) {
        Set<String> s = new HashSet<>();
        for (String n : System.getProperty(key, "").split(",")) if (!n.trim().isEmpty()) s.add(n.trim());
        return s;
    }

    static void install() {
        Set<String> off = list("runelite.android.hubOff"), on = list("runelite.android.hubOn"),
                remove = list("runelite.android.hubRemove"), add = list("runelite.android.hubInstall");
        if (off.isEmpty() && on.isEmpty() && remove.isEmpty() && add.isEmpty()) return;
        Thread t = new Thread(() -> {
            try {
                run(off, on, remove, add);
            } catch (Throwable e) {
                System.err.println("HubPlugins: " + e);
            }
        }, "RuneLite-HubPlugins");
        t.setDaemon(true);
        t.start();
    }

    private static void run(Set<String> off, Set<String> on, Set<String> remove, Set<String> add) throws Exception {
        for (int i = 0; i < 600 && RuneLite.getInjector() == null; i++) Thread.sleep(500);
        if (RuneLite.getInjector() == null) return;
        ExternalPluginManager epm = RuneLite.getInjector().getInstance(ExternalPluginManager.class);
        PluginManager pm = RuneLite.getInjector().getInstance(PluginManager.class);
        List<String> installed = epm.getInstalledExternalPlugins();
        for (String n : remove) if (installed.contains(n)) epm.remove(n);
        for (String n : add) if (!installed.contains(n) && !remove.contains(n)) epm.install(n);
        Set<String> done = new HashSet<>();
        for (int i = 0; i < 90; i++) {
            for (Plugin p : pm.getPlugins()) {
                String n = ExternalPluginManager.getInternalName(p.getClass());
                if (n == null || done.contains(n)) continue;
                boolean want;
                if (off.contains(n)) want = false;
                else if (on.contains(n)) want = true;
                else continue;
                done.add(n);
                if (pm.isPluginEnabled(p) == want) continue;
                pm.setPluginEnabled(p, want);
                SwingUtilities.invokeAndWait(() -> {
                    try {
                        if (want) pm.startPlugin(p);
                        else pm.stopPlugin(p);
                    } catch (Exception e) {
                        System.err.println("HubPlugins: " + n + ": " + e);
                    }
                });
                System.out.println("HubPlugins: " + n + (want ? " enabled" : " disabled"));
            }
            Thread.sleep(2000);
        }
    }
}
