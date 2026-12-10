package com.codyedwin.runelitemobile.shim;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

/**
 * Mobile look for RuneLite's right-hand icon strip: a darker, roomier strip with large touch
 * targets and sticky Shift / Alt keys at the top (tap once to hold the key, tap again to release),
 * since a phone has no physical modifier keys for shift-click drop or overlay dragging.
 */
final class SideBarStyle {
    private static final Color STRIP = new Color(0x16, 0x16, 0x16);
    // Medieval look: dark stone buttons with bronze trim, gold when held/open.
    private static final Color STONE_TOP = new Color(0x3C, 0x34, 0x2A);
    private static final Color STONE_BOTTOM = new Color(0x1E, 0x1A, 0x15);
    // Highlight colour chosen in the launcher (default gold); the trim and lit stone derive from it.
    private static final Color GOLD = accent();
    private static final Color STONE_ON_TOP = scale(GOLD, 0.37f);
    private static final Color STONE_ON_BOTTOM = scale(GOLD, 0.18f);
    private static final Color BRONZE = scale(GOLD, 0.5f);
    private static final Color KEY_TEXT = scale(GOLD, 0.93f);
    private static final Color KEY_ON = new Color((GOLD.getRed() + 255) / 2, (GOLD.getGreen() + 255) / 2, (GOLD.getBlue() + 255) / 2);

    private static Color accent() {
        try {
            return new Color(Integer.parseInt(System.getProperty("runelite.android.accent", "F2C85B"), 16));
        } catch (RuntimeException e) {
            return new Color(0xF2C85B);
        }
    }

    private static Color scale(Color c, float f) {
        return new Color(Math.round(c.getRed() * f), Math.round(c.getGreen() * f), Math.round(c.getBlue() * f));
    }

    private SideBarStyle() {
    }

    /** RuneLite 1.13.10+ paints its own Sidebar; give it the old dark strip colours. */
    static void applyNewSidebar(JComponent sidebar) {
        if (Boolean.getBoolean("runelite.android.classicSidebar")) return;
        try {
            setColor(sidebar, "backgroundColor", STRIP);
            setColor(sidebar, "contentAreaColor", STRIP);
            setColor(sidebar, "overflowBackgroundColor", STRIP);
            setColor(sidebar, "underlineColor", GOLD);
            setColor(sidebar, "hoverColor", scale(GOLD, 0.12f));
        } catch (Throwable t) {
            System.err.println("SideBarStyle: new sidebar colours: " + t);
        }
        sidebar.setBackground(STRIP);
        sidebar.setOpaque(true);
        sidebar.repaint();
        System.out.println("SideBarStyle: styled new sidebar " + sidebar.getClass().getName()
                + " bounds=" + sidebar.getBounds() + " visible=" + sidebar.isVisible()
                + " bg=" + sidebar.getBackground());
    }

    private static void setColor(Object target, String field, Color color) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, color);
    }

    static void apply(JComponent sidebar) {
        if (Boolean.getBoolean("runelite.android.classicSidebar")) return;
        sidebar.setBackground(STRIP);
        if (sidebar instanceof javax.swing.JTabbedPane) {
            // One scrollable column instead of RuneLite's wrapped multi-column grid.
            ((javax.swing.JTabbedPane) sidebar).setTabLayoutPolicy(javax.swing.JTabbedPane.SCROLL_TAB_LAYOUT);
            sidebar.putClientProperty("JTabbedPane.scrollButtonsPolicy", "never");
            sidebar.putClientProperty("JTabbedPane.tabsPopupPolicy", "never");
        }
        sidebar.putClientProperty("FlatLaf.style",
                "tabInsets: 3,4,3,4; minimumTabWidth: 72; maximumTabWidth: 72; showContentSeparator: false; tabHeight: 52;"
                        + " tabAreaInsets: 4,0,4,0; background: #161616; selectedBackground: #161616; hoverColor: #161616;"
                        + " focusColor: #161616; underlineColor: #161616; inactiveUnderlineColor: #161616; tabSelectionHeight: 0");
        JPanel list = new JPanel();
        list.setOpaque(true);
        list.setBackground(STRIP);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        String[] pins = System.getProperty("runelite.android.pinnedKeys", "Shift,Ctrl,Alt,Space,1,2,3,4").split(",");
        for (String pin : pins) {
            int code = keyCode(pin.trim());
            if (code == KeyEvent.VK_UNDEFINED) continue;
            list.add(javax.swing.Box.createVerticalStrut(4));
            list.add(code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_ALT || code == KeyEvent.VK_CONTROL
                    ? key(pin.trim(), code, sidebar) : tap(pin.trim(), code));
        }
        list.setVisible(false);
        JToggleButton toggle = key("+", KeyEvent.VK_UNDEFINED, null);
        toggle.setToolTipText("Keys");
        for (java.awt.event.ActionListener l : toggle.getActionListeners()) toggle.removeActionListener(l);
        toggle.addActionListener(e -> {
            boolean skip = debounced(toggle);
            toggle.setText(toggle.isSelected() ? "-" : "+");
            if (skip) return;
            if (!toggle.isSelected()) {
                // Closing the key list must not leave hidden modifiers held.
                for (Component c : list.getComponents()) {
                    if (c instanceof JToggleButton && ((JToggleButton) c).isSelected()) ((JToggleButton) c).doClick(0);
                }
            }
            list.setVisible(toggle.isSelected());
            relayout(sidebar);
        });
        JPanel keys = new JPanel();
        keys.setOpaque(true);
        keys.setBackground(STRIP);
        keys.setLayout(new BoxLayout(keys, BoxLayout.Y_AXIS));
        keys.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        keys.add(toggle);
        keys.add(list);
        sidebar.putClientProperty("JTabbedPane.leadingComponent", keys);
        // Start with the strip showing even if RuneLite saved the sidebar as closed; hiding later still works.
        if (!sidebar.isVisible()) keepStrip(sidebar);
        if (sidebar instanceof javax.swing.JTabbedPane) {
            javax.swing.JTabbedPane tabs = (javax.swing.JTabbedPane) sidebar;
            tabs.addChangeListener(e -> {
                fitStrip(tabs);
                tabs.repaint();
            });
            fitStrip(tabs);
            decorateTabs(tabs);
            tabs.addContainerListener(new java.awt.event.ContainerAdapter() {
                @Override
                public void componentAdded(java.awt.event.ContainerEvent e) {
                    EventQueue.invokeLater(() -> decorateTabs(tabs));
                }
            });
        }
        sidebar.revalidate();
        sidebar.repaint();
        System.out.println("SideBarStyle: applied to " + sidebar.getClass().getName() + ", showing=" + sidebar.isShowing());
    }

    private static JToggleButton key(String label, int keyCode, JComponent sidebar) {
        JToggleButton button = new JToggleButton(label) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                boolean on = isSelected();
                paintFrame(g2, getWidth(), getHeight(), on || getModel().isPressed());
                String text = getText();
                boolean symbol = text.equals("+") || text.equals("-");
                g2.setFont(new Font(Font.SERIF, Font.BOLD, symbol ? 26 : 16));
                g2.setColor(on ? KEY_ON : KEY_TEXT);
                int tw = g2.getFontMetrics().stringWidth(text);
                g2.drawString(text, (getWidth() - tw) / 2,
                        (getHeight() + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2);
                g2.dispose();
            }
        };
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        button.setFocusable(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        Dimension size = new Dimension(64, 42);
        button.setPreferredSize(size);
        button.setMaximumSize(size);
        button.setMinimumSize(size);
        button.addActionListener(e -> {
            if (debounced(button)) return;
            boolean down = button.isSelected();
            int mask = modifierMask(keyCode);
            sHeld = down ? sHeld | mask : sHeld & ~mask;
            System.out.println("SideBarStyle: " + label + (down ? " held" : " released") + ", held mask " + sHeld);
            sendKey(keyCode, down);
            button.paintImmediately(button.getVisibleRect());
        });
        return button;
    }

    /** Stone button with a bronze bevelled rim and corner studs; gold rim and glow when on. */
    static void paintFrame(Graphics2D g2, int width, int height, boolean on) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int x = 2, y = 2, w = width - 5, h = height - 5, arc = 8;
        if (on) {
            for (int i = 3; i >= 1; i--) {
                g2.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), 28 * (4 - i)));
                g2.setStroke(new BasicStroke(i * 1.5f));
                g2.drawRoundRect(x, y, w, h, arc, arc);
            }
        }
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRoundRect(x + 1, y + 2, w, h, arc, arc);
        g2.setPaint(new java.awt.GradientPaint(0, y, on ? STONE_ON_TOP : STONE_TOP, 0, y + h, on ? STONE_ON_BOTTOM : STONE_BOTTOM));
        g2.fillRoundRect(x, y, w, h, arc, arc);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(on ? GOLD : BRONZE);
        g2.drawRoundRect(x, y, w, h, arc, arc);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(255, 230, 160, on ? 110 : 55));
        g2.drawLine(x + 4, y + 3, x + w - 4, y + 3);
        g2.setColor(new Color(0, 0, 0, 120));
        g2.drawLine(x + 4, y + h - 3, x + w - 4, y + h - 3);
        g2.setColor(on ? GOLD : BRONZE.brighter());
        int d = 3;
        g2.fillOval(x + 3, y + 3, d, d);
        g2.fillOval(x + w - 3 - d, y + 3, d, d);
        g2.fillOval(x + 3, y + h - 3 - d, d, d);
        g2.fillOval(x + w - 3 - d, y + h - 3 - d, d, d);
    }

    /** Each sidebar tab drawn as its own framed button holding the plugin icon. */
    private static final class TabFace extends JComponent {
        private final javax.swing.JTabbedPane tabs;

        TabFace(javax.swing.JTabbedPane tabs) {
            this.tabs = tabs;
            setOpaque(false);
            setPreferredSize(new Dimension(62, 46));
            // Registering for tooltips makes this component take the mouse events, so pass the
            // clicks on to the tabbed pane, which selects/collapses tabs.
            setToolTipText("");
            java.awt.event.MouseAdapter forward = new java.awt.event.MouseAdapter() {
                @Override
                public void mousePressed(java.awt.event.MouseEvent e) {
                    pass(e);
                }

                @Override
                public void mouseReleased(java.awt.event.MouseEvent e) {
                    pass(e);
                }

                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    pass(e);
                }
            };
            addMouseListener(forward);
        }

        private void pass(java.awt.event.MouseEvent e) {
            tabs.dispatchEvent(javax.swing.SwingUtilities.convertMouseEvent(this, e, tabs));
        }

        @Override
        public String getToolTipText(java.awt.event.MouseEvent e) {
            int idx = tabs.indexOfTabComponent(this);
            if (idx < 0) return null;
            String tip = tabs.getToolTipTextAt(idx);
            return tip != null ? tip : tabs.getTitleAt(idx);
        }

        @Override
        protected void paintComponent(Graphics g) {
            int idx = tabs.indexOfTabComponent(this);
            if (idx < 0) return;
            Graphics2D g2 = (Graphics2D) g.create();
            paintFrame(g2, getWidth(), getHeight(), tabs.getSelectedIndex() == idx);
            javax.swing.Icon icon = tabs.getIconAt(idx);
            if (icon != null) icon.paintIcon(this, g2, (getWidth() - icon.getIconWidth()) / 2, (getHeight() - icon.getIconHeight()) / 2);
            g2.dispose();
        }
    }

    private static void decorateTabs(javax.swing.JTabbedPane tabs) {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (!(tabs.getTabComponentAt(i) instanceof TabFace)) tabs.setTabComponentAt(i, new TabFace(tabs));
        }
    }

    /** With no panel open, the sidebar is only as wide as its strip (no empty panel area). */
    private static void fitStrip(javax.swing.JTabbedPane tabs) {
        if (tabs.getSelectedIndex() >= 0 || tabs.getTabCount() == 0) {
            tabs.setPreferredSize(null);
        } else {
            // Exactly the strip width (72px: 64px buttons + 4px each side), no empty content area.
            java.awt.Insets in = tabs.getInsets();
            tabs.setPreferredSize(new Dimension(72 + in.left + in.right, tabs.getHeight()));
        }
        if (tabs.getParent() != null) tabs.getParent().revalidate();
    }

    private static final String TRAILING = "rlm-trailing";

    /** Replaces the bottom toolbar with a compact panel holding only the screenshot button. */
    static void trimToolbar(JComponent sidebar) {
        Object trailing = sidebar.getClientProperty("JTabbedPane.trailingComponent");
        if (!(trailing instanceof java.awt.Container) || TRAILING.equals(((Component) trailing).getName())) return;
        javax.swing.AbstractButton shot = find((java.awt.Container) trailing);
        if (shot == null) return;
        shot.getParent().remove(shot);
        shot.setVisible(true);
        JPanel panel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 0, 4));
        panel.setName(TRAILING);
        panel.setOpaque(true);
        panel.setBackground(STRIP);
        panel.add(styledButton(shot));
        panel.setMaximumSize(panel.getPreferredSize());
        sidebar.putClientProperty("JTabbedPane.trailingComponent", panel);
        sidebar.revalidate();
        sidebar.repaint();
    }

    /** A framed stone button showing {@code original}'s icon that clicks it. */
    private static javax.swing.JButton styledButton(javax.swing.AbstractButton original) {
        javax.swing.JButton button = new javax.swing.JButton() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                paintFrame(g2, getWidth(), getHeight(), getModel().isPressed());
                javax.swing.Icon icon = original.getIcon();
                if (icon != null) icon.paintIcon(this, g2, (getWidth() - icon.getIconWidth()) / 2, (getHeight() - icon.getIconHeight()) / 2);
                g2.dispose();
            }
        };
        button.setToolTipText(original.getToolTipText());
        button.setFocusable(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        Dimension size = new Dimension(64, 42);
        button.setPreferredSize(size);
        button.setMaximumSize(size);
        button.setMinimumSize(size);
        button.addActionListener(e -> {
            if (!debounced(button)) original.doClick(0);
        });
        return button;
    }

    private static javax.swing.AbstractButton find(java.awt.Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof javax.swing.AbstractButton) {
                String tip = ((javax.swing.AbstractButton) child).getToolTipText();
                if (tip != null && tip.toLowerCase().contains("screenshot")) return (javax.swing.AbstractButton) child;
            } else if (child instanceof java.awt.Container) {
                javax.swing.AbstractButton b = find((java.awt.Container) child);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static void keepStrip(JComponent sidebar) {
        if (sidebar.isVisible()) return;
        if (sidebar instanceof javax.swing.JTabbedPane) ((javax.swing.JTabbedPane) sidebar).setSelectedIndex(-1);
        sidebar.setVisible(true);
        if (sidebar.getParent() != null) sidebar.getParent().revalidate();
        sidebar.repaint();
    }

    private static int keyCode(String name) {
        switch (name) {
            case "Shift": return KeyEvent.VK_SHIFT;
            case "Ctrl": return KeyEvent.VK_CONTROL;
            case "Alt": return KeyEvent.VK_ALT;
            case "Space": return KeyEvent.VK_SPACE;
            case "Enter": return KeyEvent.VK_ENTER;
            case "Esc": return KeyEvent.VK_ESCAPE;
            default:
                return name.length() == 1 && Character.isDigit(name.charAt(0))
                        ? KeyEvent.VK_0 + (name.charAt(0) - '0') : KeyEvent.VK_UNDEFINED;
        }
    }

    /** A one-shot key: press and release, with the key's character for typed input. */
    private static JToggleButton tap(String label, int keyCode) {
        JToggleButton button = key(label, keyCode, null);
        button.putClientProperty("rlm-kind", "tap");
        for (java.awt.event.ActionListener l : button.getActionListeners()) button.removeActionListener(l);
        button.addActionListener(e -> {
            button.setSelected(false);
            if (debounced(button)) return;
            System.out.println("SideBarStyle: tap " + label);
            sendKey(keyCode, true);
            char c = keyCode == KeyEvent.VK_SPACE ? ' ' : keyCode == KeyEvent.VK_ENTER ? '\n'
                    : keyCode >= KeyEvent.VK_0 && keyCode <= KeyEvent.VK_9 ? (char) ('0' + keyCode - KeyEvent.VK_0) : 0;
            Component canvas = gameCanvas();
            if (c != 0 && canvas != null) {
                Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(new KeyEvent(canvas, KeyEvent.KEY_TYPED,
                        System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, c));
            }
            sendKey(keyCode, false);
        });
        return button;
    }

    /** Presses or releases a key on the game canvas, as a hardware keyboard would. */
    private static void sendKey(int keyCode, boolean down) {
        Component canvas = gameCanvas();
        if (canvas == null) return;
        int modifier = modifierMask(keyCode);
        // Modifiers reflect every key still held (e.g. Shift stays in the mask while Ctrl is pressed).
        KeyEvent event = new KeyEvent(canvas, down ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED,
                System.currentTimeMillis(), down ? sHeld | modifier : sHeld & ~modifier, keyCode, KeyEvent.CHAR_UNDEFINED,
                modifier != 0 ? KeyEvent.KEY_LOCATION_LEFT : KeyEvent.KEY_LOCATION_STANDARD);
        EventQueue queue = Toolkit.getDefaultToolkit().getSystemEventQueue();
        queue.postEvent(event);
    }

    private static volatile int sHeld;

    private static int modifierMask(int keyCode) {
        return keyCode == KeyEvent.VK_SHIFT ? KeyEvent.SHIFT_DOWN_MASK
                : keyCode == KeyEvent.VK_ALT ? KeyEvent.ALT_DOWN_MASK
                : keyCode == KeyEvent.VK_CONTROL ? KeyEvent.CTRL_DOWN_MASK : 0;
    }

    /**
     * A touch can arrive as two clicks in quick succession, which toggles a key on and straight
     * back off (or vice versa). Ignore a second action on the same button within 300 ms.
     */
    private static boolean debounced(javax.swing.AbstractButton button) {
        long now = System.currentTimeMillis();
        Object last = button.getClientProperty("rlm-last");
        button.putClientProperty("rlm-last", now);
        if (last instanceof Long && now - (Long) last < 300) {
            if (button instanceof JToggleButton && !"tap".equals(button.getClientProperty("rlm-kind"))) {
                button.setSelected(!button.isSelected());
            }
            return true;
        }
        return false;
    }

    private static void relayout(JComponent sidebar) {
        sidebar.revalidate();
        java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(sidebar);
        if (w != null) w.validate();
        sidebar.paintImmediately(0, 0, sidebar.getWidth(), sidebar.getHeight());
    }

    private static Component gameCanvas() {
        try {
            Object injector = Class.forName("net.runelite.client.RuneLite").getMethod("getInjector").invoke(null);
            Object client = Class.forName("com.google.inject.Injector").getMethod("getInstance", Class.class)
                    .invoke(injector, Class.forName("net.runelite.api.Client"));
            return (Component) client.getClass().getMethod("getCanvas").invoke(client);
        } catch (Throwable t) {
            System.err.println("SideBarStyle: no game canvas: " + t);
            return null;
        }
    }
}
