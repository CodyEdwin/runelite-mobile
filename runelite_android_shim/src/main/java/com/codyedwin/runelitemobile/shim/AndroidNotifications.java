package com.codyedwin.runelitemobile.shim;

import java.lang.reflect.Method;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.NotificationFired;

/**
 * Runs inside the RuneLite JVM and forwards RuneLite notifications to Android.
 * The Android side is {@code NotificationUtils.sendGameNotification}, called by
 * reflection so this jar stays independent of the app's dex/classpath layout.
 */
public final class AndroidNotifications {
    private static final boolean NATIVE_AVAILABLE = loadNative();
    private static volatile boolean installed;
    private static volatile Method sendMethod;
    private static volatile boolean sendFailedLogged;

    private AndroidNotifications() {
    }

    private static boolean loadNative() {
        try {
            String dir = System.getProperty("runelite.android.nativeDir");
            if (dir != null) System.load(dir + "/libpojavexec_awt.so");
            else System.loadLibrary("pojavexec_awt");
            return true;
        } catch (Throwable e) {
            System.err.println("AndroidNotifications: native bridge unavailable, falling back to reflection: " + e);
            return false;
        }
    }

    /** Implemented in awt_bridge.c: attaches to the Android VM and calls AwtHost.sendNotification. */
    private static native void nSend(String title, String text);

    public static void install() {
        if (installed) return;
        installed = true;
        Thread t = new Thread(AndroidNotifications::register, "RuneLite-AndroidNotifications");
        t.setDaemon(true);
        t.start();
    }

    private static void register() {
        while (true) {
            try {
                Object injector = Class.forName("net.runelite.client.RuneLite")
                        .getMethod("getInjector").invoke(null);
                if (injector != null) {
                    Class<?> eventBusClass = Class.forName("net.runelite.client.eventbus.EventBus");
                    Object eventBus = injector.getClass()
                            .getMethod("getInstance", Class.class)
                            .invoke(injector, eventBusClass);
                    if (eventBus != null) {
                        eventBus.getClass().getMethod("register", Object.class)
                                .invoke(eventBus, new AndroidNotifications());
                        System.out.println("AndroidNotifications: bridge registered");
                        return;
                    }
                }
            } catch (Throwable ignored) {
                // RuneLite is still starting; retry.
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    @Subscribe
    public void onNotificationFired(NotificationFired event) {
        String message = event.getMessage();
        if (message == null || message.isEmpty()) return;
        String text = stripTags(message);
        if (NATIVE_AVAILABLE) {
            try {
                nSend("RuneLite", text);
                return;
            } catch (Throwable e) {
                if (!sendFailedLogged) {
                    sendFailedLogged = true;
                    System.err.println("AndroidNotifications: native send failed, trying reflection: " + e);
                }
            }
        }
        try {
            Method method = sendMethod;
            if (method == null) {
                Class<?> utils = findClass("com.codyedwin.runelitemobile.utils.NotificationUtils");
                if (utils == null) return;
                method = utils.getMethod("sendGameNotification", String.class, String.class);
                sendMethod = method;
            }
            method.invoke(null, "RuneLite", text);
        } catch (Throwable e) {
            if (!sendFailedLogged) {
                sendFailedLogged = true;
                System.err.println("AndroidNotifications: unable to send: " + e);
            }
        }
    }

    private static Class<?> findClass(String name) {
        ClassLoader[] loaders = {
                Thread.currentThread().getContextClassLoader(),
                AndroidNotifications.class.getClassLoader(),
                ClassLoader.getSystemClassLoader()
        };
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try {
                return Class.forName(name, false, loader);
            } catch (ClassNotFoundException ignored) {
            }
        }
        return null;
    }

    private static String stripTags(String message) {
        return message.replaceAll("<[^>]*>", "");
    }
}
