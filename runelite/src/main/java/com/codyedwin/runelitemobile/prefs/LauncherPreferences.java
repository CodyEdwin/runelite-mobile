package com.codyedwin.runelitemobile.prefs;

import static android.os.Build.VERSION.SDK_INT;
import static android.os.Build.VERSION_CODES.P;

import static com.codyedwin.runelitemobile.Architecture.is32BitsDevice;

import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;

import com.codyedwin.runelitemobile.*;
import com.codyedwin.runelitemobile.multirt.MultiRTUtils;
import com.codyedwin.runelitemobile.utils.FileUtils;
import com.codyedwin.runelitemobile.utils.JREUtils;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;

public class LauncherPreferences {
    public static final String PREF_KEY_CURRENT_PROFILE = "currentProfile";
    public static final String PREF_KEY_SKIP_NOTIFICATION_CHECK = "skipNotificationPermissionCheck";
    /** Opt-in RuneLite performance mode (Stretched Mode for the session: lower resolution, higher FPS). */
    public static final String PREF_KEY_RUNELITE_PERFORMANCE = "runelitePerformanceMode";
    public static final String PREF_KEY_RUNELITE_GPU = "runeliteGpuMode";
    /** Render resolution in percent (100 = full; lower runs Stretched Mode for the session). */
    public static final String PREF_KEY_RUNELITE_RENDER_SCALE = "runeliteRenderScale";
    /** Whole-interface scale in percent (100 = native, 150 = 1.5x inventory/prayer/HUD). */
    public static final String PREF_KEY_RUNELITE_INTERFACE_SCALE = "runeliteInterfaceScale";
    /** In-game FPS / temperature overlay. */
    public static final String PREF_KEY_RUNELITE_STATS_OVERLAY = "runeliteStatsOverlay";
    /** OSRS-mobile style touch: tap click, drag camera, pinch zoom, hold for menu / hold+drag for items. */
    public static final String PREF_KEY_RUNELITE_TOUCH_MODE = "runeliteTouchMode";
    /** Move the game in from the left/right by the screen's corner radius (rounded corners). */
    public static final String PREF_KEY_RUNELITE_CORNER_PAD = "runeliteCornerPadding";
    /** Battery % readout at the top center of the game, colored by level. */
    public static final String PREF_KEY_RUNELITE_BATTERY_OVERLAY = "runeliteBatteryOverlay";
    /** Keyboard shortcut that blocks finger touches (mouse/keyboard still work): "mods:keyCode", "" = off. */
    public static final String PREF_KEY_RUNELITE_TOUCH_LOCK_KEY = "runeliteTouchLockKey";
    public static final int TOUCH_LOCK_MODS = android.view.KeyEvent.META_CTRL_ON | android.view.KeyEvent.META_SHIFT_ON
            | android.view.KeyEvent.META_ALT_ON | android.view.KeyEvent.META_META_ON;
    private static final String TOUCH_LOCK_DEFAULT = (android.view.KeyEvent.META_CTRL_ON | android.view.KeyEvent.META_SHIFT_ON)
            + ":" + android.view.KeyEvent.KEYCODE_L;

    /** @return {mods, keyCode}, or null when the shortcut is off */
    public static int[] touchLockKey(SharedPreferences prefs) {
        String v = prefs.getString(PREF_KEY_RUNELITE_TOUCH_LOCK_KEY, TOUCH_LOCK_DEFAULT);
        try {
            String[] p = v.split(":");
            return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])};
        } catch (Exception e) {
            return null;
        }
    }

    /** Highlight colour (RGB) of the in-game sidebar buttons: open tab, held keys. */
    public static final String PREF_KEY_RUNELITE_ACCENT = "runeliteAccentColor";
    public static final int DEFAULT_ACCENT = 0xF2C85B;

    /** Mouse side buttons: "" = off, "click:awtMask", or "key:mods:keyCode". */
    public static final String PREF_KEY_RUNELITE_MOUSE_BACK = "runeliteMouseBack";
    public static final String PREF_KEY_RUNELITE_MOUSE_FORWARD = "runeliteMouseForward";

    public static String mouseButtonLabel(SharedPreferences prefs, String key) {
        String v = prefs.getString(key, "");
        try {
            String[] p = v.split(":");
            if (p[0].equals("click")) {
                int mask = Integer.parseInt(p[1]);
                if (mask == com.codyedwin.runelitemobile.AWTInputEvent.BUTTON1_DOWN_MASK) return "Left click";
                if (mask == com.codyedwin.runelitemobile.AWTInputEvent.BUTTON2_DOWN_MASK) return "Middle click (camera)";
                if (mask == com.codyedwin.runelitemobile.AWTInputEvent.BUTTON3_DOWN_MASK) return "Right click";
            } else if (p[0].equals("key")) {
                return keyLabel(Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            }
        } catch (Exception ignored) {
        }
        return "Off";
    }

    public static String touchLockLabel(SharedPreferences prefs) {
        int[] k = touchLockKey(prefs);
        if (k == null) return "Off";
        return keyLabel(k[0], k[1]);
    }

    public static String keyLabel(int mods, int keyCode) {
        int[] k = {mods, keyCode};
        StringBuilder sb = new StringBuilder();
        if ((k[0] & android.view.KeyEvent.META_CTRL_ON) != 0) sb.append("Ctrl+");
        if ((k[0] & android.view.KeyEvent.META_ALT_ON) != 0) sb.append("Alt+");
        if ((k[0] & android.view.KeyEvent.META_SHIFT_ON) != 0) sb.append("Shift+");
        if ((k[0] & android.view.KeyEvent.META_META_ON) != 0) sb.append("Meta+");
        return sb.append(android.view.KeyEvent.keyCodeToString(k[1]).replace("KEYCODE_", "")).toString();
    }

    /** In-game RSBuddy start/stop button (shown when rsbuddy.jar is loaded). */
    public static final String PREF_KEY_RUNELITE_RSBUDDY_BUTTON = "runeliteRsbuddyButton";

    public static int renderScale(android.content.SharedPreferences p) {
        return p.getInt(PREF_KEY_RUNELITE_RENDER_SCALE, p.getBoolean(PREF_KEY_RUNELITE_PERFORMANCE, false) ? 65 : 100);
    }

    /** 100 = native; 150 draws the whole game interface 1.5x larger. */
    public static int interfaceScale(android.content.SharedPreferences p) {
        return Math.max(100, Math.min(200, p.getInt(PREF_KEY_RUNELITE_INTERFACE_SCALE, 100)));
    }
    /** Load the sideloaded plugins in /sdcard/RuneLite/plugins (default on). */
    public static final String PREF_KEY_RUNELITE_SIDELOADED = "runeliteLoadSideloadedPlugins";
    /** Last RuneLite profile picked on the launcher screen. */
    public static final String PREF_KEY_RUNELITE_PROFILE = "runeliteProfile";

    public static SharedPreferences DEFAULT_PREF;

	public static boolean PREF_IGNORE_NOTCH = false;
	public static int PREF_NOTCH_SIZE = 0;
	public static float PREF_MOUSESCALE = 1f;
	public static String PREF_CUSTOM_JAVA_ARGS;
    public static boolean PREF_FORCE_ENGLISH = false;
    public static boolean PREF_FORCE_RUSSIAN = false;
    public static int PREF_RAM_ALLOCATION;
    public static String PREF_DEFAULT_RUNTIME;
    public static float PREF_SCALE_FACTOR = 1f;


    public static boolean PREF_FORCE_VSYNC = false;

    public static boolean PREF_DUMP_SHADERS = false;
    public static boolean PREF_BIG_CORE_AFFINITY = false;
    
    public static boolean PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = false;
    public static boolean PREF_VSYNC_IN_ZINK = true;

    public static int PREF_BUTTON_COLOR = 0xFF9649B8;
    public static int PREF_BUTTON_TEXT_COLOR = 0xFFFFFFFF;

    public static void loadPreferences(Context ctx) {
        //Required for CTRLDEF_FILE and MultiRT
        Tools.initStorageConstants(ctx);
        boolean isDevicePowerful = isDevicePowerful(ctx);

        PREF_MOUSESCALE = DEFAULT_PREF.getInt("mousescale", 100)/100f;
        PREF_IGNORE_NOTCH = DEFAULT_PREF.getBoolean("ignoreNotch", false);
        PREF_FORCE_ENGLISH = DEFAULT_PREF.getBoolean("force_english", false);
        PREF_FORCE_RUSSIAN = DEFAULT_PREF.getBoolean("force_russian", false);
        PREF_RAM_ALLOCATION = DEFAULT_PREF.getInt("allocation", findBestRAMAllocation(ctx));
        PREF_CUSTOM_JAVA_ARGS = DEFAULT_PREF.getString("javaArgs", "");
        PREF_SCALE_FACTOR = DEFAULT_PREF.getInt("resolutionRatio", findBestResolution(ctx, isDevicePowerful))/100f;
        PREF_FORCE_VSYNC = DEFAULT_PREF.getBoolean("force_vsync", isDevicePowerful);
        PREF_DUMP_SHADERS = DEFAULT_PREF.getBoolean("dump_shaders", false);
        PREF_BIG_CORE_AFFINITY = DEFAULT_PREF.getBoolean("bigCoreAffinity", false);
        PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = DEFAULT_PREF.getBoolean(PREF_KEY_SKIP_NOTIFICATION_CHECK, false);
        PREF_VSYNC_IN_ZINK = DEFAULT_PREF.getBoolean("vsync_in_zink", true);
        PREF_BUTTON_COLOR = DEFAULT_PREF.getInt("button_color", 0xFF9649B8);
        PREF_BUTTON_TEXT_COLOR = DEFAULT_PREF.getInt("button_text_color", 0xFFFFFFFF);

        String argLwjglLibname = "-Dorg.lwjgl.opengl.libname=";
        for (String arg : JREUtils.parseJavaArguments(PREF_CUSTOM_JAVA_ARGS)) {
            if (arg.startsWith(argLwjglLibname)) {
                // purge arg
                DEFAULT_PREF.edit().putString("javaArgs",
                    PREF_CUSTOM_JAVA_ARGS.replace(arg, "")).apply();
            }
        }
        if(DEFAULT_PREF.contains("defaultRuntime")) {
            PREF_DEFAULT_RUNTIME = DEFAULT_PREF.getString("defaultRuntime","");
        }else{
            if(MultiRTUtils.getInstalledRuntimes().isEmpty()) {
                PREF_DEFAULT_RUNTIME = "";
                return;
            }
            PREF_DEFAULT_RUNTIME = MultiRTUtils.getInstalledRuntimes().get(0).name;
            LauncherPreferences.DEFAULT_PREF.edit().putString("defaultRuntime",LauncherPreferences.PREF_DEFAULT_RUNTIME).apply();
        }
    }

    /**
     * This functions aims at finding the best default RAM amount,
     * according to the RAM amount of the physical device.
     * Put not enough RAM ? Minecraft will lag and crash.
     * Put too much RAM ?
     * The GC will lag, android won't be able to breathe properly.
     * @param ctx Context needed to get the total memory of the device.
     * @return The best default value found.
     */
    private static int findBestRAMAllocation(Context ctx){
        int deviceRam = Tools.getTotalDeviceMemory(ctx);
        if (deviceRam < 1024) return 296;
        if (deviceRam < 1536) return 448;
        if (deviceRam < 2048) return 656;
        // Limit the max for 32 bits devices more harshly
        if (is32BitsDevice()) return 696;

        if (deviceRam < 3064) return 936;
        if (deviceRam < 4096) return 1144;
        if (deviceRam < 6144) return 1536;
        return 2048; //Default RAM allocation for 64 bits
    }

    /// Find a correct resolution for the device
    ///
    /// Some devices are shipped with a ridiculously high resolution, which can cause performance issues
    /// This function will try to find a resolution that is good enough for the device
    private static int findBestResolution(Context context, boolean isDevicePowerful) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int minSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        int targetSide = isDevicePowerful ? 1080 : 720;
        if (minSide <= targetSide) return 100; // No need to scale down

        float ratio = (100f * targetSide / minSide);
        // The value must match the seekbar values
        int increment = context.getResources().getInteger(R.integer.resolution_seekbar_increment);
        return (int) (Math.ceil(ratio / increment) * increment);
    }

    /// Check if the device is considered powerful.
    /// Powerful devices will have some energy saving tweaks enabled by default
    private static boolean isDevicePowerful(Context context) {
        if (SDK_INT < Build.VERSION_CODES.Q) return false;
        if (Tools.getTotalDeviceMemory(context) <= 4096) return false;
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        if (Math.min(metrics.widthPixels, metrics.heightPixels) < 1080) return false;
        if (Runtime.getRuntime().availableProcessors() <= 4) return false;
        if (hasAllCoreSameFreq()) return false;
        return true;
    }

    private static boolean hasAllCoreSameFreq() {
        int coreCount = Runtime.getRuntime().availableProcessors();
        try {
            String freq0 = Tools.read("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq");
            String freqX = Tools.read("/sys/devices/system/cpu/cpu" + (coreCount - 1) + "/cpufreq/cpuinfo_max_freq");
            if(freq0.equals(freqX)) return true;
        } catch (IOException e) {
            Log.e("LauncherPreferences", "Failed to read CPU frequencies", e);
        }
        return false;
    }

    /** Compute the notch size to avoid being out of bounds */
    public static void computeNotchSize(Activity activity) {
        if (Build.VERSION.SDK_INT < P) return;
        try {
            final Rect cutout;
            if(SDK_INT >= Build.VERSION_CODES.S){
                cutout = activity.getWindowManager().getCurrentWindowMetrics().getWindowInsets().getDisplayCutout().getBoundingRects().get(0);
            } else {
                cutout = activity.getWindow().getDecorView().getRootWindowInsets().getDisplayCutout().getBoundingRects().get(0);
            }

            // Notch values are rotation sensitive, handle all cases
            int orientation = activity.getResources().getConfiguration().orientation;
            if (orientation == Configuration.ORIENTATION_PORTRAIT) LauncherPreferences.PREF_NOTCH_SIZE = cutout.height();
            else if (orientation == Configuration.ORIENTATION_LANDSCAPE) LauncherPreferences.PREF_NOTCH_SIZE = cutout.width();
            else LauncherPreferences.PREF_NOTCH_SIZE = Math.min(cutout.width(), cutout.height());

        }catch (Exception e){
            Log.i("NOTCH DETECTION", "No notch detected, or the device if in split screen mode");
            LauncherPreferences.PREF_NOTCH_SIZE = -1;
        }
        Tools.updateWindowSize(activity);
    }
    public static void writeMGRendererSettings() throws IOException {
        LinkedHashMap<String, Object> MGConfigJson = new LinkedHashMap<>();
        // Copying the defaultValues from pref_renderer.xml to use as defaults here too

        // We need to get the string and convert it to int because the android:defaultValues only takes in string-arrays.
        // Using .getInt() leads to a class cast exception and using integer-arrays will just crash the layout/fragment.
        MGConfigJson.put("enableANGLE", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_angle", "0")));
        MGConfigJson.put("enableNoError", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_errorSetting", "0")));
        MGConfigJson.put("fsr1Setting", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_fsr", "0")));

        // These guys are SwitchPreferences so they get special treatment, they need to be converted to ints
        int computeShaderext = DEFAULT_PREF.getBoolean("mg_renderer_computeShaderext", false) ? 1 : 0;
        int angleDepthClearFixMode = DEFAULT_PREF.getBoolean("mg_renderer_setting_angleDepthClearFixMode", false) ? 1 : 0;
        int timerQueryExt = DEFAULT_PREF.getBoolean("mg_renderer_setting_timerQueryExt", false) ? 1 : 0;
        int dsaExt = DEFAULT_PREF.getBoolean("mg_renderer_dsaExt", false) ? 1 : 0;
        MGConfigJson.put("enableExtComputeShader", computeShaderext);
        MGConfigJson.put("angleDepthClearFixMode", angleDepthClearFixMode);
        MGConfigJson.put("enableExtTimerQuery", timerQueryExt);
        MGConfigJson.put("enableExtDirectStateAccess", dsaExt);
        if (DEFAULT_PREF.getBoolean("mg_renderer_multidrawCompute", false)) {
            MGConfigJson.put("multidrawMode", 5); // Special handling for the (special mayhaps) compute emulation
        } else MGConfigJson.put("multidrawMode", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_multidraw", "0")));
        MGConfigJson.put("maxGlslCacheSize", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_glsl_cache_size", "128")));
        File configFile = new File(Tools.DIR_DATA + "/MobileGlues", "config.json");
        FileUtils.ensureParentDirectory(configFile);
        try {
            Tools.write(configFile.getAbsolutePath(),Tools.GLOBAL_GSON.toJson(MGConfigJson));
            Logger.appendToLog("Writing MG configs to " + configFile.getAbsolutePath());
            Logger.appendToLog("MG Config is " + Tools.GLOBAL_GSON.toJson(MGConfigJson));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
