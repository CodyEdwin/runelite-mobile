package com.codyedwin.runelitemobile.shim;

import java.awt.Component;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JRootPane;
import javax.swing.RootPaneContainer;

/**
 * Keeps heavyweight popups (tooltips, popup menus, dialogs) visible above the game canvas.
 *
 * The OSRS client caches the Graphics of its canvas and blits every game frame through it.
 * Caciocavallo computes a window's occlusion clip only when a Graphics is created, so that cached
 * Graphics never learns about windows opened later and the game frame overwrites any popup that
 * overlaps the canvas (sidebar tooltips were cut off at the canvas edge).
 *
 * Fix: on the EDT (RepaintPump tick) snapshot every visible secondary window that overlaps the
 * canvas, and right after each game frame (DrawManager every-frame listener, same thread that just
 * drew the frame) draw the snapshot back through a freshly created window Graphics.
 */
final class PopupOverdraw {
    private static final class Entry {
        final Window window;
        final BufferedImage image;
        final int x, y;
        /** The game canvas in window coordinates: only that part is overdrawn. */
        final Rectangle clip;
        Entry(Window window, BufferedImage image, int x, int y, Rectangle clip) {
            this.window = window;
            this.image = image;
            this.x = x;
            this.y = y;
            this.clip = clip;
        }
    }

    private static volatile List<Entry> sEntries = new ArrayList<>();
    /** Screen bounds of the popups/dialogs showing at the last tick. */
    private static final java.util.Map<Window, Rectangle> sShown = new java.util.HashMap<>();
    private static boolean sInstalled;

    private PopupOverdraw() {
    }

    static void install() {
        if (sInstalled) return;
        try {
            Class<?> runeLite = Class.forName("net.runelite.client.RuneLite");
            Object injector = runeLite.getMethod("getInjector").invoke(null);
            if (injector == null) return;
            Class<?> drawManagerClass = Class.forName("net.runelite.client.ui.DrawManager");
            Object drawManager = Class.forName("com.google.inject.Injector").getMethod("getInstance", Class.class)
                    .invoke(injector, drawManagerClass);
            Runnable listener = PopupOverdraw::afterGameFrame;
            drawManagerClass.getMethod("registerEveryFrameListener", Runnable.class).invoke(drawManager, listener);
            sInstalled = true;
            System.out.println("PopupOverdraw: installed");
        } catch (Throwable t) {
            System.err.println("PopupOverdraw: unable to install: " + t);
        }
    }

    /** EDT: refresh snapshots of secondary windows that overlap the game canvas. */
    static void snapshot() {
        if (!sInstalled) return;
        Rectangle canvas = null;
        Window frame = null;
        for (Window w : Window.getWindows()) {
            if (w instanceof Frame && w.isShowing()) {
                Component c = InputFocus.findCanvas(w);
                if (c != null) {
                    canvas = new Rectangle(c.getLocationOnScreen(), c.getSize());
                    frame = w;
                    break;
                }
            }
        }
        repaintUncovered(frame);
        List<Entry> entries = new ArrayList<>();
        if (canvas != null) {
            for (Window w : Window.getWindows()) {
                if (!w.isShowing() || w instanceof Frame || !(w instanceof RootPaneContainer)) continue;
                if (w.getWidth() <= 0 || w.getHeight() <= 0) continue;
                Rectangle bounds = new Rectangle(w.getLocationOnScreen(), w.getSize());
                if (!bounds.intersects(canvas)) continue;
                // Dialogs have insets (cacio reserves a title bar it never draws): the root pane
                // sits below the window origin, so draw the snapshot there or it is shifted up.
                JRootPane root = ((RootPaneContainer) w).getRootPane();
                if (root.getWidth() <= 0 || root.getHeight() <= 0) continue;
                java.awt.Point at = javax.swing.SwingUtilities.convertPoint(root, 0, 0, w);
                BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                try {
                    root.paint(g);
                } finally {
                    g.dispose();
                }
                Rectangle clip = canvas.intersection(bounds);
                clip.translate(-bounds.x, -bounds.y);
                entries.add(new Entry(w, image, at.x, at.y, clip));
            }
        }
        sEntries = entries;
    }

    /** Client thread, right after the game frame was blitted onto the canvas. */
    private static void afterGameFrame() {
        List<Entry> entries = sEntries;
        if (entries.isEmpty()) return;
        for (Entry e : entries) {
            if (!e.window.isShowing()) continue;
            Graphics g = e.window.getGraphics();
            if (g == null) continue;
            Object lock = LockingRepaintManager.LOCK != null ? LockingRepaintManager.LOCK : g;
            synchronized (lock) {
                try {
                    // Only over the canvas: anywhere else Swing draws the popup itself, and a
                    // snapshot drawn there just after the popup closed would never be cleaned up.
                    g.clipRect(e.clip.x, e.clip.y, e.clip.width, e.clip.height);
                    g.drawImage(e.image, e.x, e.y, null);
                } finally {
                    g.dispose();
                }
            }
        }
    }

    /**
     * When a popup/tooltip/dialog closes or moves, repaint the main window where it was: the
     * expose cacio sends for it does not always reach Swing, which left pieces of it on the sidebar.
     */
    private static void repaintUncovered(Window frame) {
        java.util.Map<Window, Rectangle> now = new java.util.HashMap<>();
        for (Window w : Window.getWindows()) {
            if (w instanceof Frame || !w.isShowing() || w.getWidth() <= 0 || w.getHeight() <= 0) continue;
            now.put(w, new Rectangle(w.getLocationOnScreen(), w.getSize()));
        }
        if (frame instanceof RootPaneContainer) {
            JRootPane root = ((RootPaneContainer) frame).getRootPane();
            java.awt.Point origin = root.isShowing() ? root.getLocationOnScreen() : null;
            for (java.util.Map.Entry<Window, Rectangle> old : sShown.entrySet()) {
                if (origin != null && !old.getValue().equals(now.get(old.getKey()))) {
                    Rectangle r = new Rectangle(old.getValue());
                    r.translate(-origin.x, -origin.y);
                    root.repaint(r.x - 2, r.y - 2, r.width + 4, r.height + 4);
                }
            }
        }
        sShown.clear();
        sShown.putAll(now);
    }
}
