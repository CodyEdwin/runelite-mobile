package com.codyedwin.runelitemobile.launcher;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.codyedwin.runelitemobile.Tools;
import com.codyedwin.runelitemobile.prefs.LauncherPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Two lists: sideloaded plugins (only the jars in /sdcard/RuneLite/plugins) and Plugin Hub plugins
 * (installed from the hub in game). Each plugin can be switched off for the next start or removed.
 */
public class RuneLitePluginsActivity extends AppCompatActivity {
    public static final String EXTRA_HUB = "hub";
    private SharedPreferences prefs;
    private LinearLayout list;
    private boolean hub;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hub = getIntent().getBooleanExtra(EXTRA_HUB, false);
        setTitle(hub ? "Plugin Hub plugins" : "Sideloaded plugins");
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));
        root.setBackgroundColor(0xFF1B1B1B);

        TextView hint = new TextView(this);
        hint.setTextColor(0xFFAAAAAA);
        boolean master = prefs.getBoolean(LauncherPreferences.PREF_KEY_RUNELITE_SIDELOADED, true);
        hint.setText(hub
                ? "Plugins you installed from the Plugin Hub in RuneLite. Switches and removals apply the next time you press PLAY."
                : (master ? "" : "'Load sideloaded plugins' is OFF in the launcher, so none of these load right now.\n")
                + "Jars in " + Tools.getSdcardPluginDir() + ". Switching one off skips it at PLAY; Remove deletes the jar "
                + "and the plugin updater won't download it again.");
        hint.setPadding(0, 0, 0, dp(12));
        root.addView(hint);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        fill();
    }

    private void fill() {
        list.removeAllViews();
        if (hub) fillHub();
        else fillSideloaded();
        if (list.getChildCount() == 0) {
            TextView none = new TextView(this);
            none.setTextColor(Color.WHITE);
            none.setText(hub ? "No Plugin Hub plugins installed." : (Tools.hasAllFilesAccess()
                    ? "No jars in " + Tools.getSdcardPluginDir() + ". Use Update my plugins or Import plugin."
                    : "RuneLite Mobile needs All files access to read " + Tools.getSdcardPluginDir() + "."));
            list.addView(none);
        }
    }

    private void fillSideloaded() {
        File[] jars = Tools.getSdcardPluginDir().listFiles((d, n) -> n.endsWith(".jar"));
        TreeMap<String, File> sorted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (jars != null) for (File f : jars) sorted.put(friendly(f.getName()) + "\u0000" + f.getName(), f);
        for (File f : sorted.values()) {
            String key = Tools.runeLitePluginOffKey(f.getName());
            list.addView(row(friendly(f.getName()) + "\n" + f.getName(), !prefs.getBoolean(key, false),
                    on -> prefs.edit().putBoolean(key, !on).commit(),
                    () -> confirm(friendly(f.getName()), () -> {
                        if (!f.delete() && f.exists()) {
                            Toast.makeText(this, "Could not delete " + f, Toast.LENGTH_LONG).show();
                            return;
                        }
                        prefs.edit().remove(key).putBoolean(Tools.runeLitePluginRemovedKey(f.getName()), true).apply();
                        fill();
                    })));
        }
        List<String> removed = new ArrayList<>();
        for (String k : prefs.getAll().keySet()) {
            if (k.startsWith("runelitePluginRemoved:") && prefs.getBoolean(k, false)) removed.add(k.substring("runelitePluginRemoved:".length()));
        }
        java.util.Collections.sort(removed, String.CASE_INSENSITIVE_ORDER);
        for (String name : removed) {
            if (new File(Tools.getSdcardPluginDir(), name).exists()) continue;
            android.widget.Button restore = button("Restore " + friendly(name) + " (next Update downloads it)");
            restore.setOnClickListener(v -> {
                prefs.edit().remove(Tools.runeLitePluginRemovedKey(name)).apply();
                fill();
            });
            list.addView(restore);
        }
    }

    private void fillHub() {
        File[] jars = Tools.getHubPluginDir().listFiles((d, n) -> n.endsWith(".jar"));
        TreeMap<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (jars != null) for (File f : jars) {
            String n = Tools.hubInternalName(f.getName());
            if (n != null) names.put(friendly(n), n);
        }
        java.util.Set<String> remove = new java.util.HashSet<>(prefs.getStringSet(Tools.PREF_HUB_REMOVE, java.util.Collections.emptySet()));
        for (java.util.Map.Entry<String, String> e : names.entrySet()) {
            String n = e.getValue(), key = Tools.hubStateKey(n);
            if (remove.contains(n)) {
                android.widget.Button undo = button(e.getKey() + ": removed at next PLAY (tap to undo)");
                undo.setOnClickListener(v -> {
                    java.util.Set<String> r = new java.util.HashSet<>(prefs.getStringSet(Tools.PREF_HUB_REMOVE, java.util.Collections.emptySet()));
                    r.remove(n);
                    prefs.edit().putStringSet(Tools.PREF_HUB_REMOVE, r).apply();
                    fill();
                });
                list.addView(undo);
                continue;
            }
            list.addView(row(e.getKey() + "\n" + n, !"off".equals(prefs.getString(key, null)),
                    on -> prefs.edit().putString(key, on ? "on" : "off").commit(),
                    () -> confirm(e.getKey(), () -> {
                        java.util.Set<String> r = new java.util.HashSet<>(prefs.getStringSet(Tools.PREF_HUB_REMOVE, java.util.Collections.emptySet()));
                        r.add(n);
                        prefs.edit().putStringSet(Tools.PREF_HUB_REMOVE, r).remove(key).apply();
                        fill();
                    })));
        }
    }

    private interface Toggle {
        boolean set(boolean on);
    }

    private void confirm(String name, Runnable yes) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Remove " + name + "?")
                .setPositiveButton("Remove", (d, w) -> yes.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private android.widget.Button button(String text) {
        android.widget.Button b = new android.widget.Button(this);
        b.setAllCaps(false);
        b.setText(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private android.view.View row(String label, boolean checked, Toggle toggle, Runnable remove) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF2B2B2B);
        bg.setCornerRadius(dp(8));
        row.setBackground(bg);
        TapSwitch s = new TapSwitch(this);
        s.setText(label);
        s.setTextColor(Color.WHITE);
        s.setTextSize(15);
        s.setPadding(dp(16), dp(6), dp(8), dp(6));
        s.setMinHeight(dp(56));
        s.setChecked(checked);
        s.setOnCheckedChangeListener((b, on) -> {
            if (!toggle.set(on)) Toast.makeText(this, "Could not save the setting", Toast.LENGTH_LONG).show();
        });
        row.addView(s, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Button del = new android.widget.Button(this);
        del.setAllCaps(false);
        del.setText("Remove");
        del.setOnClickListener(v -> remove.run());
        row.addView(del, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    /** "quest-helper_CIIM2N...BU.jar" -> "Quest Helper" (Plugin Hub jars carry a hash suffix). */
    static String friendly(String file) {
        String n = file.endsWith(".jar") ? file.substring(0, file.length() - 4) : file;
        n = n.replaceFirst("_[A-Za-z0-9_-]{40,}$", "");
        List<String> words = new ArrayList<>();
        for (String w : n.split("[-_\\s]+")) {
            if (w.isEmpty()) continue;
            words.add(w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1));
        }
        return words.isEmpty() ? file : String.join(" ", words);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
