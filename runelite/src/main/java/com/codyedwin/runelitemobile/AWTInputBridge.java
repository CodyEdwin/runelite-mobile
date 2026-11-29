package com.codyedwin.runelitemobile;

public class AWTInputBridge {
    public static final int EVENT_TYPE_CHAR = 1000;
    public static final int EVENT_TYPE_CURSOR_POS = 1003;
    public static final int EVENT_TYPE_KEY = 1005;
    public static final int EVENT_TYPE_MOUSE_BUTTON = 1006;
    public static final int EVENT_TYPE_SCROLL = 1007;
    public static final int EVENT_TYPE_POINTER_DELTA = 1010;
    public static final int EVENT_TYPE_POINTER_LOCK = 1011;

    /** Locked-mouse motion for FPS Mode; it never moves the AWT cursor. */
    public static void sendPointerDelta(int dx, int dy, int androidButtons) {
        nativeSendData(EVENT_TYPE_POINTER_DELTA, dx, dy, androidButtons, 0);
    }

    public static void sendPointerLocked(boolean locked) {
        nativeSendData(EVENT_TYPE_POINTER_LOCK, locked ? 1 : 0, 0, 0, 0);
    }
    
    public static void sendKey(char keychar, int keycode) {
        // TODO: Android -> AWT keycode mapping
        nativeSendData(EVENT_TYPE_KEY, (int) keychar, keycode, 1, 0);
        nativeSendData(EVENT_TYPE_KEY, (int) keychar, keycode, 0, 0);
    }

    public static void sendKey(char keychar, int keycode, int state) {
        // TODO: Android -> AWT keycode mapping
        nativeSendData(EVENT_TYPE_KEY, (int) keychar, keycode, state, 0);
    }

    public static void sendChar(char keychar){
        nativeSendData(EVENT_TYPE_CHAR, (int) keychar, 0, 0, 0);
    }
    
    public static void sendMousePress(int awtButtons, boolean isDown) {
        nativeSendData(EVENT_TYPE_MOUSE_BUTTON, awtButtons, isDown ? 1 : 0, 0, 0);
    }
    
    /** A press from a real mouse: Touch Mode's drag routing leaves its middle button alone. */
    public static void sendHardwareMousePress(int awtButtons, boolean isDown) {
        nativeSendData(EVENT_TYPE_MOUSE_BUTTON, awtButtons, isDown ? 1 : 0, 1, 0);
    }

    public static void sendMousePress(int awtButtons) {
        sendMousePress(awtButtons, true);
        sendMousePress(awtButtons, false);
    }
    
    /** @param notches wheel notches, positive = away from the user (scroll up / zoom in) */
    public static void sendScroll(int notches) {
        if (notches != 0) nativeSendData(EVENT_TYPE_SCROLL, notches, 0, 0, 0);
    }

    public static void sendMousePos(int x, int y) {
        sendMousePos(x, y, false);
    }

    /** @param hardware true for a real mouse (hover tooltips stay on), false for touch */
    public static void sendMousePos(int x, int y, boolean hardware) {
        nativeSendData(EVENT_TYPE_CURSOR_POS, x, y, hardware ? 1 : 0, 0);
    }
    
    static {
        System.loadLibrary("pojavexec_awt");
    }
    
    public static native void nativeSendData(int type, int i1, int i2, int i3, int i4);
    public static native void nativeClipboardReceived(String data, String mimeTypeSub);
    public static native void nativeMoveWindow(int xoff, int yoff);
}
