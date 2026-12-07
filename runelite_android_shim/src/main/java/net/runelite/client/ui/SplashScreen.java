/*
 * Copyright (c) 2026, reich
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.client.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Container;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicProgressBarUI;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.util.ImageUtil;

/**
 * Android shim override of RuneLite's splash screen.
 *
 * <p>Same window and progress API as the stock splash, but the static logo is replaced with an
 * animated version: the orange flames are hue-shifted to violet and emit little crabs, gems,
 * blowpipe darts and fire capes while the client loads.</p>
 */
public class SplashScreen extends JFrame implements ActionListener
{
	private static final int WIDTH = 200;
	private static final int PAD = 10;

	private static SplashScreen INSTANCE;

	private final JLabel action = new JLabel("Loading");
	private final JProgressBar progress = new JProgressBar();
	private final JLabel subAction = new JLabel();
	private final Timer timer;
	private final SplashAnimation animation;

	private volatile double overallProgress = 0;
	private volatile String actionText = "Loading";
	private volatile String subActionText = "";
	private volatile String progressText = null;

	private SplashScreen()
	{
		setTitle("RuneLite Launcher");

		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		setUndecorated(true);
		setIconImages(Arrays.asList(ClientUI.ICON_128, ClientUI.ICON_16));
		setLayout(null);
		Container pane = getContentPane();
		pane.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		Font font = new Font(Font.DIALOG, Font.PLAIN, 12);

		BufferedImage logo = ImageUtil.loadImageResource(SplashScreen.class, "runelite_splash.png");
		animation = new SplashAnimation(logo);
		pane.add(animation);
		animation.setBounds(0, 0, WIDTH, WIDTH);

		int y = WIDTH;

		pane.add(action);
		action.setForeground(Color.WHITE);
		action.setBounds(0, y, WIDTH, 16);
		action.setHorizontalAlignment(SwingConstants.CENTER);
		action.setFont(font);
		y += action.getHeight() + PAD;

		pane.add(progress);
		progress.setForeground(ColorScheme.BRAND_ORANGE);
		progress.setBackground(ColorScheme.BRAND_ORANGE.darker().darker());
		progress.setBorder(new EmptyBorder(0, 0, 0, 0));
		progress.setBounds(0, y, WIDTH, 14);
		progress.setFont(font);
		progress.setUI(new BasicProgressBarUI()
		{
			@Override
			protected Color getSelectionBackground()
			{
				return Color.BLACK;
			}

			@Override
			protected Color getSelectionForeground()
			{
				return Color.BLACK;
			}
		});
		y += 12 + PAD;

		pane.add(subAction);
		subAction.setForeground(Color.LIGHT_GRAY);
		subAction.setBounds(0, y, WIDTH, 16);
		subAction.setHorizontalAlignment(SwingConstants.CENTER);
		subAction.setFont(font);
		y += subAction.getHeight() + PAD;

		setSize(WIDTH, y);
		setLocationRelativeTo(null);

		timer = new Timer(100, this);
		timer.setRepeats(true);
		timer.start();

		setVisible(true);
	}

	@Override
	public void actionPerformed(ActionEvent e)
	{
		action.setText(actionText);
		subAction.setText(subActionText);
		progress.setMaximum(1000);
		progress.setValue((int) (overallProgress * 1000));

		String progressText = this.progressText;
		if (progressText == null)
		{
			progress.setStringPainted(false);
		}
		else
		{
			progress.setStringPainted(true);
			progress.setString(progressText);
		}
	}

	public static boolean isOpen()
	{
		return INSTANCE != null;
	}

	public static void init()
	{
		try
		{
			SwingUtilities.invokeAndWait(() ->
			{
				if (INSTANCE != null)
				{
					return;
				}

				try
				{
					boolean hasLAF = UIManager.getLookAndFeel() instanceof RuneLiteLAF;
					if (!hasLAF)
					{
						UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
					}
					INSTANCE = new SplashScreen();
				}
				catch (Exception e)
				{
					System.err.println("Unable to start splash screen: " + e);
				}
			});
		}
		catch (InterruptedException | InvocationTargetException bs)
		{
			throw new RuntimeException(bs);
		}
	}

	public static void stop()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (INSTANCE == null)
			{
				return;
			}

			INSTANCE.timer.stop();
			INSTANCE.animation.stop();
			INSTANCE.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
			INSTANCE.dispose();
			INSTANCE = null;
		});
	}

	public static void stage(double overallProgress, String actionText, String subActionText)
	{
		stage(overallProgress, actionText, subActionText, null);
	}

	public static void stage(double startProgress, double endProgress,
		String actionText, String subActionText,
		int done, int total, boolean mib)
	{
		String progress;
		if (mib)
		{
			final double MiB = 1024 * 1024;
			final double CEIL = 1.d / 10.d;
			progress = String.format("%.1f / %.1f MiB", done / MiB, (total / MiB) + CEIL);
		}
		else
		{
			progress = done + " / " + total;
		}
		stage(startProgress + ((endProgress - startProgress) * done / total), actionText, subActionText, progress);
	}

	public static void stage(double overallProgress, String actionText, String subActionText, String progressText)
	{
		if (INSTANCE != null)
		{
			INSTANCE.overallProgress = overallProgress;
			if (actionText != null)
			{
				INSTANCE.actionText = actionText;
			}
			INSTANCE.subActionText = subActionText;
			INSTANCE.progressText = progressText;
		}
	}

	/** Animated logo: recoloured flames plus rising item particles. */
	private static final class SplashAnimation extends JComponent
	{
		private static final int GEM = 0;
		private static final int CRAB = 1;
		private static final int DART = 2;
		private static final int CAPE = 3;

		private static final Color[] GEM_COLORS = {
			new Color(0x6FA8FF), new Color(0x6FE3A0), new Color(0xFF7A9A),
			new Color(0xC9A6FF), new Color(0xFFD23F)};

		private final BufferedImage logo;
		private final List<Particle> particles = new ArrayList<>();
		private final Random random = new Random();
		private final Timer timer;
		private final long startNs = System.nanoTime();
		private long nextSpawnAt = System.currentTimeMillis() + 350;

		SplashAnimation(BufferedImage source)
		{
			this.logo = twistFlames(source);
			setOpaque(false);
			timer = new Timer(33, e ->
			{
				update();
				repaint();
			});
			timer.start();
		}

		void stop()
		{
			timer.stop();
			particles.clear();
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			g.drawImage(logo, 0, 0, getWidth(), getHeight(), null);
			drawFlames(g);
			for (Particle particle : particles)
			{
				particle.draw(g);
			}
			g.dispose();
		}

		private void update()
		{
			long now = System.currentTimeMillis();
			if (now >= nextSpawnAt && particles.size() < 26)
			{
				nextSpawnAt = now + 110 + random.nextInt(120);
				spawnParticle();
			}

			for (int i = particles.size() - 1; i >= 0; i--)
			{
				if (!particles.get(i).update())
				{
					particles.remove(i);
				}
			}
		}

		private void spawnParticle()
		{
			Particle p = new Particle();
			p.type = random.nextInt(4);
			p.x = 100 + random.nextInt(82);
			p.y = 150 + random.nextInt(24);
			p.vx = -10 + random.nextDouble() * 20;
			p.vy = -22 - random.nextDouble() * 26;
			p.size = 7 + random.nextDouble() * 6;
			p.rotation = random.nextDouble() * Math.PI * 2;
			p.spin = (random.nextDouble() - 0.5) * 3;
			p.maxLife = 1.1 + random.nextDouble() * 0.9;
			p.color = GEM_COLORS[random.nextInt(GEM_COLORS.length)];
			particles.add(p);
		}

		private void drawFlames(Graphics2D g)
		{
			double t = (System.nanoTime() - startNs) / 1_000_000_000.0;
			int baseY = 168;
			for (int i = 0; i < 8; i++)
			{
				double phase = t * 2.4 + i * 0.9;
				int x = 104 + i * 11;
				int height = 34 + (int) (16 * Math.sin(phase)) + (i % 3) * 5;
				int width = 10 + (i % 2) * 4;
				Path2D.Double flame = new Path2D.Double();
				flame.moveTo(x, baseY);
				flame.curveTo(x - width, baseY - height * 0.4,
					x + Math.sin(phase) * 9, baseY - height * 0.8,
					x + Math.sin(phase * 0.7) * 6, baseY - height);
				flame.curveTo(x + width, baseY - height * 0.5,
					x + width * 0.6, baseY - height * 0.2,
					x, baseY);
				flame.closePath();

				Color hot = new Color(216, 160, 255, 130);
				Color cold = new Color(92, 24, 190, 0);
				g.setPaint(new GradientPaint(x, baseY, hot, x, baseY - height, cold));
				g.fill(flame);
			}

			// Rising embers.
			for (int i = 0; i < 14; i++)
			{
				double phase = t * 1.7 + i * 0.77;
				double life = (phase % 1.0);
				int x = 106 + (i * 37) % 84 + (int) (Math.sin(phase) * 5);
				int y = baseY - (int) (life * 90);
				int alpha = (int) (150 * (1.0 - life));
				g.setColor(new Color(200, 140, 255, Math.max(0, alpha)));
				int size = 2 + (i % 3);
				g.fillOval(x, y, size, size);
			}
		}

		/** Recolour the logo's orange/yellow flame pixels to violet. */
		private static BufferedImage twistFlames(BufferedImage source)
		{
			int w = source.getWidth();
			int h = source.getHeight();
			BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			float[] hsb = new float[3];
			for (int y = 0; y < h; y++)
			{
				for (int x = 0; x < w; x++)
				{
					int argb = source.getRGB(x, y);
					int a = (argb >>> 24) & 0xFF;
					if (a == 0)
					{
						out.setRGB(x, y, argb);
						continue;
					}
					int r = (argb >> 16) & 0xFF;
					int g = (argb >> 8) & 0xFF;
					int b = argb & 0xFF;
					Color.RGBtoHSB(r, g, b, hsb);
					float hue = hsb[0];
					boolean fire = hsb[1] > 0.42f && hsb[2] > 0.55f && (hue < 0.17f || hue > 0.94f);
					if (fire)
					{
						float violet = 0.73f + (hue % 0.05f) * 2.0f;
						int rgb = Color.HSBtoRGB(violet, Math.min(1f, hsb[1] * 0.92f), hsb[2]);
						out.setRGB(x, y, (a << 24) | (rgb & 0xFFFFFF));
					}
					else
					{
						out.setRGB(x, y, argb);
					}
				}
			}
			return out;
		}

		private final class Particle
		{
			int type;
			double x, y, vx, vy, size, rotation, spin, maxLife, life;
			Color color;

			boolean update()
			{
				double dt = 0.033;
				x += vx * dt;
				y += vy * dt;
				vy -= 6 * dt; // keep accelerating upward
				rotation += spin * dt;
				life += dt;
				return life < maxLife;
			}

			void draw(Graphics2D graphics)
			{
				float progress = (float) Math.min(1.0, life / maxLife);
				int alpha = Math.round(255 * (1f - progress));
				if (alpha <= 0)
				{
					return;
				}
				Graphics2D g = (Graphics2D) graphics.create();
				g.setComposite(AlphaComposite.SrcOver.derive(alpha / 255f));
				g.translate(x, y);
				g.rotate(rotation);
				int s = (int) Math.round(size);
				switch (type)
				{
					case GEM:
						drawGem(g, s);
						break;
					case CRAB:
						drawCrab(g, s);
						break;
					case DART:
						drawDart(g, s);
						break;
					default:
						drawCape(g, s);
						break;
				}
				g.dispose();
			}

			private void drawGem(Graphics2D g, int s)
			{
				Path2D.Double gem = new Path2D.Double();
				gem.moveTo(0, -s);
				gem.lineTo(s * 0.75, 0);
				gem.lineTo(0, s);
				gem.lineTo(-s * 0.75, 0);
				gem.closePath();
				g.setColor(color);
				g.fill(gem);
				g.setColor(Color.WHITE);
				g.fillOval(-s / 4, -s / 2, Math.max(2, s / 3), Math.max(2, s / 3));
				g.setColor(new Color(255, 255, 255, 120));
				g.draw(gem);
			}

			private void drawCrab(Graphics2D g, int s)
			{
				g.setColor(new Color(0xFF5A4A));
				g.fillOval(-s / 2, -s / 3, s, (int) (s * 0.7));
				g.fillOval(-s, -s / 4, s / 2, s / 2);
				g.fillOval(s / 2, -s / 4, s / 2, s / 2);
				g.setColor(Color.WHITE);
				g.fillOval(-s / 4, -s / 3, s / 4, s / 3);
				g.fillOval(s / 8, -s / 3, s / 4, s / 3);
				g.setColor(Color.BLACK);
				g.fillOval(-s / 8, -s / 4, 2, 2);
				g.fillOval(s / 4, -s / 4, 2, 2);
			}

			private void drawDart(Graphics2D g, int s)
			{
				g.setColor(new Color(0xD8D8E0));
				g.fillRect(-s, -1, s * 2, 3);
				g.setColor(new Color(0xB57CFF));
				Path2D.Double tip = new Path2D.Double();
				tip.moveTo(s, -s / 3);
				tip.lineTo(s + s / 2, 0);
				tip.lineTo(s, s / 3);
				tip.closePath();
				g.fill(tip);
				g.setColor(new Color(0xFF8A70));
				g.fillRect(-s - s / 3, -s / 3, s / 3, (int) (s * 0.66));
			}

			private void drawCape(Graphics2D g, int s)
			{
				Path2D.Double cape = new Path2D.Double();
				cape.moveTo(-s / 2, -s / 2);
				cape.lineTo(s / 2, -s / 2);
				cape.lineTo(s / 3, s / 2);
				cape.lineTo(0, s / 3);
				cape.lineTo(-s / 3, s / 2);
				cape.closePath();
				g.setColor(new Color(0xFF5A2A));
				g.fill(cape);
				g.setColor(new Color(0xFFD23F));
				g.draw(cape);
			}
		}
	}
}
