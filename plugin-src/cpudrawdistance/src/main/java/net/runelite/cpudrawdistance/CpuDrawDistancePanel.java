package net.runelite.cpudrawdistance;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.plaf.basic.BasicSliderUI;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/**
 * Sidebar panel for CPU View Distance: a large 25-90 tile slider with a live
 * readout, -5/+5 step buttons, an on/off button, and map-loading/status text.
 *
 * <p>While the slider is dragged the distance is previewed in the CPU scene; once
 * the slider is left alone for a moment the value is committed to the plugin
 * config. All UI methods run on the Swing EDT.</p>
 */
final class CpuDrawDistancePanel extends PluginPanel
{
	interface Listener
	{
		void onEnabledChanged(boolean enabled);

		void onDistancePreview(int distance);

		void onDistanceCommitted(int distance);
	}

	private static final Color BG = new Color(0x1B, 0x1B, 0x1B);
	private static final Color CARD = new Color(0x27, 0x27, 0x27);
	private static final Color CARD_ALT = new Color(0x33, 0x33, 0x33);
	private static final Color HOVER = new Color(0x40, 0x40, 0x40);
	private static final Color BORDER = new Color(0x3C, 0x3C, 0x3C);
	private static final Color TEXT = new Color(0xEF, 0xEF, 0xF2);
	private static final Color MUTED = new Color(0xA0, 0xA0, 0xAC);
	private static final Color ACCENT = new Color(0xFF, 0x98, 0x1F);
	private static final Color ACCENT_HOVER = new Color(0xFF, 0xAC, 0x45);
	private static final Color ACCENT_PRESSED = new Color(0xD9, 0x7D, 0x12);
	private static final Color ON_ACCENT = new Color(0x1C, 0x13, 0x05);
	private static final Color GREEN = new Color(0x63, 0xCF, 0x7B);
	private static final Color GREEN_BG = new Color(0x20, 0x35, 0x25);
	private static final Color DANGER = new Color(0xF0, 0x7A, 0x75);
	private static final Color DANGER_BG = new Color(0x3D, 0x22, 0x22);
	private static final Color TRACK = new Color(0x45, 0x45, 0x45);
	private static final int COMMIT_DELAY_MS = 300;
	private static final int STATUS_WIDTH = 164;

	private final Listener listener;
	private final JLabel valueLabel;
	private final JLabel unitLabel;
	private final JLabel statusLine;
	private final JLabel hotkeyLabel;
	private final Pill statusPill;
	private final JSlider slider;
	private final FlatButton minusButton;
	private final FlatButton plusButton;
	private final FlatButton toggleButton;
	private final Timer commitTimer;

	private boolean enabled;
	private boolean conflict;
	private boolean gpuActive;
	private boolean updating;
	private int distance;

	CpuDrawDistancePanel(Listener listener, boolean enabled, int distance, String hotkeyText, boolean gpuActive)
	{
		super();
		this.listener = listener;
		this.enabled = enabled;
		this.gpuActive = gpuActive;
		this.distance = CpuSceneDistance.clamp(distance);

		setLayout(new StackLayout(10));
		setBackground(BG);
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		JLabel title = new JLabel("CPU View Distance");
		title.setFont(font(true, 13.5f));
		title.setForeground(TEXT);
		statusPill = new Pill();
		header.add(title, BorderLayout.WEST);
		header.add(statusPill, BorderLayout.EAST);

		Card hero = new Card(CARD, BORDER, 12, 4, 12);

		JPanel valueRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
		valueRow.setOpaque(false);
		valueLabel = new JLabel(String.valueOf(this.distance));
		valueLabel.setFont(font(true, 32f));
		valueLabel.setForeground(ACCENT);
		unitLabel = new JLabel("tiles");
		unitLabel.setFont(font(false, 12f));
		unitLabel.setForeground(MUTED);
		unitLabel.setBorder(BorderFactory.createEmptyBorder(14, 0, 0, 0));
		valueRow.add(valueLabel);
		valueRow.add(unitLabel);
		hero.add(valueRow);

		statusLine = new JLabel();
		statusLine.setFont(font(false, 11f));
		statusLine.setForeground(MUTED);
		statusLine.setHorizontalAlignment(JLabel.CENTER);
		hero.add(statusLine);

		Card controls = new Card(CARD, BORDER, 12, 9, 12);

		slider = new JSlider(CpuSceneDistance.MIN_DISTANCE, CpuSceneDistance.MAX_DISTANCE, this.distance);
		slider.setUI(new AccentSliderUI(slider));
		slider.setOpaque(false);
		slider.setFocusable(false);
		slider.setBorder(null);
		slider.setPreferredSize(new Dimension(180, 34));
		slider.addChangeListener(new ChangeListener()
		{
			@Override
			public void stateChanged(ChangeEvent e)
			{
				if (updating)
				{
					return;
				}
				onSliderMoved();
			}
		});
		controls.add(slider);

		JPanel rangeRow = new JPanel(new BorderLayout());
		rangeRow.setOpaque(false);
		JLabel minLabel = new JLabel(String.valueOf(CpuSceneDistance.MIN_DISTANCE));
		minLabel.setFont(font(false, 10f));
		minLabel.setForeground(MUTED);
		JLabel midLabel = new JLabel("drag to adjust");
		midLabel.setFont(font(false, 10f));
		midLabel.setForeground(MUTED);
		midLabel.setHorizontalAlignment(JLabel.CENTER);
		JLabel maxLabel = new JLabel(String.valueOf(CpuSceneDistance.MAX_DISTANCE));
		maxLabel.setFont(font(false, 10f));
		maxLabel.setForeground(MUTED);
		rangeRow.add(minLabel, BorderLayout.WEST);
		rangeRow.add(midLabel, BorderLayout.CENTER);
		rangeRow.add(maxLabel, BorderLayout.EAST);
		controls.add(rangeRow);

		JPanel stepRow = new JPanel(new GridLayout(1, 2, 8, 0));
		stepRow.setOpaque(false);
		minusButton = new FlatButton("-5");
		plusButton = new FlatButton("+5");
		minusButton.setPreferredSize(new Dimension(80, 34));
		plusButton.setPreferredSize(new Dimension(80, 34));
		minusButton.setToolTipText("Decrease by 5 tiles");
		plusButton.setToolTipText("Increase by 5 tiles");
		minusButton.setStyle(CARD_ALT, HOVER, HOVER, TEXT, BORDER);
		plusButton.setStyle(CARD_ALT, HOVER, HOVER, TEXT, BORDER);
		minusButton.addActionListener(new ActionListener()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				step(-5);
			}
		});
		plusButton.addActionListener(new ActionListener()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				step(5);
			}
		});
		stepRow.add(minusButton);
		stepRow.add(plusButton);
		controls.add(stepRow);

		toggleButton = new FlatButton("");
		toggleButton.setPreferredSize(new Dimension(180, 38));
		toggleButton.addActionListener(new ActionListener()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				onToggleClicked();
			}
		});
		controls.add(toggleButton);

		hotkeyLabel = new JLabel();
		hotkeyLabel.setFont(font(false, 10f));
		hotkeyLabel.setForeground(MUTED);
		hotkeyLabel.setHorizontalAlignment(JLabel.CENTER);
		hotkeyLabel.setText("Hotkey: " + (hotkeyText == null || hotkeyText.isEmpty() ? "none" : hotkeyText));
		controls.add(hotkeyLabel);

		JLabel hint = new JLabel(html("Higher values load more map and use more CPU. Normal game distance is 25 tiles.", 170, false));
		hint.setFont(font(false, 10.5f));
		hint.setForeground(MUTED);

		add(header);
		add(hero);
		add(controls);
		add(hint);

		commitTimer = new Timer(COMMIT_DELAY_MS, new ActionListener()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				commitDistance();
			}
		});
		commitTimer.setRepeats(false);

		refreshUi();
	}

	/** Refreshes the panel from the plugin/config state. Called on the EDT. */
	void updateState(boolean enabled, int distance, String hotkeyText, boolean conflict, boolean gpuActive)
	{
		this.enabled = enabled;
		this.conflict = conflict;
		this.gpuActive = gpuActive;
		this.distance = CpuSceneDistance.clamp(distance);
		hotkeyLabel.setText("Hotkey: " + (hotkeyText == null || hotkeyText.isEmpty() ? "none" : hotkeyText));

		updating = true;
		try
		{
			if (slider.getValue() != this.distance)
			{
				slider.setValue(this.distance);
			}
		}
		finally
		{
			updating = false;
		}
		refreshUi();
	}

	/** Stops pending UI timers when the plugin shuts down or reloads. */
	void dispose()
	{
		commitTimer.stop();
	}

	private void onSliderMoved()
	{
		distance = slider.getValue();
		refreshUi();
		listener.onDistancePreview(distance);
		commitTimer.restart();
	}

	private void step(int delta)
	{
		int next = CpuSceneDistance.clamp(slider.getValue() + delta);
		if (next != slider.getValue())
		{
			slider.setValue(next);
		}
		else
		{
			commitTimer.restart();
		}
	}

	private void onToggleClicked()
	{
		flushPendingCommit();
		boolean next = !enabled;
		enabled = next;
		if (!next)
		{
			conflict = false;
		}
		refreshUi();
		listener.onEnabledChanged(next);
	}

	private void flushPendingCommit()
	{
		if (commitTimer.isRunning())
		{
			commitTimer.stop();
			commitDistance();
		}
	}

	private void commitDistance()
	{
		distance = slider.getValue();
		refreshUi();
		listener.onDistanceCommitted(distance);
	}

	private void refreshUi()
	{
		valueLabel.setText(String.valueOf(distance));

		if (gpuActive)
		{
			statusPill.setPill("GPU", CARD_ALT, ACCENT);
		}
		else if (conflict)
		{
			statusPill.setPill("BLOCKED", DANGER_BG, DANGER);
		}
		else if (enabled)
		{
			statusPill.setPill("ON", GREEN_BG, GREEN);
		}
		else
		{
			statusPill.setPill("OFF", CARD_ALT, MUTED);
		}

		if (gpuActive)
		{
			setStatusText(enabled
				? "GPU renderer active - CPU distance applies in software mode"
				: "GPU renderer active - CPU distance is off", MUTED);
		}
		else if (conflict)
		{
			setStatusText("Blocked by another draw-distance plugin. Disable it, then turn this off and on.", DANGER);
		}
		else if (enabled)
		{
			setStatusText(chunkSummary(distance), MUTED);
		}
		else
		{
			setStatusText("Off - using the game's normal distance", MUTED);
		}

		if (enabled)
		{
			toggleButton.setText("On - tap to turn off");
			toggleButton.setStyle(ACCENT, ACCENT_HOVER, ACCENT_PRESSED, ON_ACCENT, null);
		}
		else
		{
			toggleButton.setText("Off - tap to turn on");
			toggleButton.setStyle(CARD_ALT, HOVER, HOVER, TEXT, BORDER);
		}

		minusButton.setEnabled(distance > CpuSceneDistance.MIN_DISTANCE);
		plusButton.setEnabled(distance < CpuSceneDistance.MAX_DISTANCE);
		revalidate();
		repaint();
	}

	static String chunkSummary(int distance)
	{
		int chunks = CpuSceneDistance.requiredExpandedChunks(distance);
		return chunks == 0
			? "No extra map loading needed"
			: "Map loading: +" + chunks + " chunk" + (chunks == 1 ? "" : "s");
	}

	private void setStatusText(String text, Color color)
	{
		statusLine.setForeground(color);
		statusLine.setText(html(text, STATUS_WIDTH, true));
	}

	private static String html(String text, int width, boolean center)
	{
		StringBuilder body = new StringBuilder();
		for (int i = 0; i < text.length(); i++)
		{
			char c = text.charAt(i);
			if (c == '&')
			{
				body.append("&amp;");
			}
			else if (c == '<')
			{
				body.append("&lt;");
			}
			else if (c == '>')
			{
				body.append("&gt;");
			}
			else
			{
				body.append(c);
			}
		}
		String content = center ? "<div align='center'>" + body + "</div>" : body.toString();
		return "<html><body style='width:" + width + "px; margin:0; padding:0;'>" + content + "</body></html>";
	}

	private static Font font(boolean bold, float size)
	{
		Font base = null;
		try
		{
			base = bold ? FontManager.getDefaultBoldFont() : FontManager.getDefaultFont();
		}
		catch (Throwable ignored)
		{
			// Fall back to a logical font below.
		}
		if (base == null)
		{
			base = new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, Math.max(9, Math.round(size)));
			return base;
		}
		return base.deriveFont(size);
	}

	private static final class StackLayout implements LayoutManager
	{
		private final int gap;

		StackLayout(int gap)
		{
			this.gap = Math.max(0, gap);
		}

		@Override
		public void addLayoutComponent(String name, Component comp)
		{
		}

		@Override
		public void removeLayoutComponent(Component comp)
		{
		}

		@Override
		public Dimension preferredLayoutSize(Container parent)
		{
			synchronized (parent.getTreeLock())
			{
				Insets insets = parent.getInsets();
				int width = parent.getWidth() > 0 ? parent.getWidth() : PluginPanel.PANEL_WIDTH;
				int height = 0;
				int visible = 0;
				for (Component child : parent.getComponents())
				{
					if (!child.isVisible())
					{
						continue;
					}
					height += child.getPreferredSize().height;
					visible++;
				}
				if (visible > 1)
				{
					height += gap * (visible - 1);
				}
				return new Dimension(width, height + insets.top + insets.bottom);
			}
		}

		@Override
		public Dimension minimumLayoutSize(Container parent)
		{
			return preferredLayoutSize(parent);
		}

		@Override
		public void layoutContainer(Container parent)
		{
			synchronized (parent.getTreeLock())
			{
				Insets insets = parent.getInsets();
				int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
				int y = insets.top;
				for (Component child : parent.getComponents())
				{
					if (!child.isVisible())
					{
						continue;
					}
					int height = child.getPreferredSize().height;
					child.setBounds(insets.left, y, width, height);
					y += height + gap;
				}
			}
		}
	}

	private static final class Card extends JPanel
	{
		private final Color fill;
		private final Color borderColor;
		private final int radius;

		Card(Color fill, Color borderColor, int radius, int gap, int pad)
		{
			super(new StackLayout(gap));
			this.fill = fill;
			this.borderColor = borderColor;
			this.radius = radius;
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			if (w > 0 && h > 0)
			{
				g2.setColor(fill);
				g2.fillRoundRect(0, 0, w - 1, h - 1, radius * 2, radius * 2);
				if (borderColor != null)
				{
					g2.setColor(borderColor);
					g2.drawRoundRect(0, 0, w - 1, h - 1, radius * 2, radius * 2);
				}
			}
			g2.dispose();
		}
	}

	private static final class Pill extends JLabel
	{
		private Color bg = new Color(0, 0, 0, 0);

		Pill()
		{
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
			setFont(font(true, 9.5f));
		}

		void setPill(String text, Color background, Color foreground)
		{
			bg = background;
			setText(text);
			setForeground(foreground);
			revalidate();
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			if (w > 0 && h > 0)
			{
				g2.setColor(bg);
				g2.fillRoundRect(0, 0, w, h, h, h);
			}
			g2.dispose();
			super.paintComponent(g);
		}
	}

	private static final class FlatButton extends JButton
	{
		private Color fill = CARD_ALT;
		private Color hover = HOVER;
		private Color pressed = HOVER;
		private Color borderColor = BORDER;
		private Color normalForeground = TEXT;

		FlatButton(String text)
		{
			super(text);
			setFont(font(true, 12f));
			setForeground(TEXT);
			setFocusPainted(false);
			setFocusable(false);
			setBorderPainted(false);
			setContentAreaFilled(false);
			setOpaque(false);
			setRolloverEnabled(true);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
		}

		void setStyle(Color fill, Color hover, Color pressed, Color foreground, Color borderColor)
		{
			this.fill = fill;
			this.hover = hover;
			this.pressed = pressed;
			this.borderColor = borderColor;
			this.normalForeground = foreground;
			setForeground(isEnabled() ? foreground : MUTED);
			repaint();
		}

		@Override
		public void setEnabled(boolean enabled)
		{
			super.setEnabled(enabled);
			if (normalForeground == null)
			{
				return;
			}
			setForeground(enabled ? normalForeground : MUTED);
			setCursor(enabled
				? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
				: Cursor.getDefaultCursor());
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			Color bg;
			if (!isEnabled())
			{
				bg = dim(fill);
			}
			else
			{
				bg = getModel().isPressed() ? pressed : (getModel().isRollover() ? hover : fill);
			}
			if (w > 0 && h > 0)
			{
				g2.setColor(bg);
				g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
				if (borderColor != null && isEnabled())
				{
					g2.setColor(borderColor);
					g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
				}
			}
			g2.dispose();
			super.paintComponent(g);
		}

		private static Color dim(Color color)
		{
			if (color == null)
			{
				return CARD;
			}
			return new Color(
				Math.round(color.getRed() * 0.55f),
				Math.round(color.getGreen() * 0.55f),
				Math.round(color.getBlue() * 0.55f),
				color.getAlpha());
		}
	}

	private static final class AccentSliderUI extends BasicSliderUI
	{
		AccentSliderUI(JSlider slider)
		{
			super(slider);
		}

		@Override
		protected Dimension getThumbSize()
		{
			return new Dimension(20, 20);
		}

		@Override
		public void paintFocus(Graphics g)
		{
		}

		@Override
		public void paintTrack(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int y = trackRect.y + (trackRect.height - 6) / 2;
			int x1 = trackRect.x;
			int x2 = trackRect.x + trackRect.width;
			int thumbCenter = thumbRect.x + thumbRect.width / 2;
			g2.setColor(TRACK);
			g2.fillRoundRect(x1, y, x2 - x1, 6, 6, 6);
			int filled = Math.max(0, Math.min(x2 - x1, thumbCenter - x1));
			if (filled > 0)
			{
				g2.setColor(ACCENT);
				g2.fillRoundRect(x1, y, filled, 6, 6, 6);
			}
			g2.dispose();
		}

		@Override
		public void paintThumb(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int diameter = Math.max(8, Math.min(thumbRect.width, thumbRect.height) - 2);
			int x = thumbRect.x + (thumbRect.width - diameter) / 2;
			int y = thumbRect.y + (thumbRect.height - diameter) / 2;
			g2.setColor(new Color(0, 0, 0, 90));
			g2.fillOval(x + 1, y + 2, diameter, diameter);
			g2.setColor(ACCENT);
			g2.fillOval(x, y, diameter, diameter);
			g2.setColor(new Color(0xFF, 0xD2, 0x8F));
			g2.setStroke(new BasicStroke(1.6f));
			g2.drawOval(x, y, diameter, diameter);
			g2.dispose();
		}
	}
}
