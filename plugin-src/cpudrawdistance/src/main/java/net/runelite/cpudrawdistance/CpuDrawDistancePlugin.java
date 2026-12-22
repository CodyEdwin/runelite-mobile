package net.runelite.cpudrawdistance;

import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Scene;
import net.runelite.api.WorldView;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WorldViewLoaded;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Extends the map view distance of RuneLite's normal software (CPU, non-GPU)
 * renderer.
 *
 * <p>The CPU renderer takes its draw distance from the scene's own {@code bb}
 * value (default 25 tiles) and the client's {@code eu.pf(scene, distance)} setter
 * clamps it to 25..90. This plugin saves the scene's original distance, applies the
 * configured distance while enabled, raises RuneLite's expanded map loading so the
 * map actually exists out to that distance, and restores both when disabled, when
 * the hotkey toggles it off, or when the plugin shuts down. It only touches the CPU
 * scene state; the GPU renderer has its own draw distance setting.</p>
 *
 * <p>After writing the draw distance the plugin verifies on the next tick that the
 * value stuck. If another plugin (for example Map Distance) overwrites it, the
 * plugin backs off and reports the conflict instead of rewriting the same scene
 * state every tick.</p>
 *
 * <p>Hot-load safe: all event subscribers are plain {@link Consumer} instances
 * registered manually in {@link #startUp()} and unregistered in {@link #shutDown()}
 * (no {@code @Subscribe} methods), and the scene hook is resolved reflectively so
 * the plugin works on RuneLite 1.13.8/1.13.9 without referencing obfuscated classes
 * at compile time.</p>
 */
@PluginDescriptor(
	name = "CPU View Distance",
	description = "Extends the software renderer's map draw distance (25-90 tiles) with a toggle and adjustable distance",
	tags = {"cpu", "software", "renderer", "draw", "distance", "view", "fog", "map", "performance"},
	enabledByDefault = true
)
public class CpuDrawDistancePlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(CpuDrawDistancePlugin.class);
	private static final int TICK_CHECK_INTERVAL = 10;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ConfigManager configManager;

	@Inject
	private CpuDrawDistanceConfig config;

	@Inject
	private EventBus eventBus;

	@Inject
	private KeyManager keyManager;

	@Inject
	private ClientToolbar clientToolbar;

	private final List<EventBus.Subscriber> subscriptions = new ArrayList<>();
	private volatile boolean pluginActive;
	private volatile CpuDrawDistancePanel panel;
	private NavigationButton navButton;

	// All fields below are only read or written on the client thread.
	private Scene trackedScene;
	private CpuSceneDistance sceneDistance;
	private int originalDistance = -1;
	private boolean overrideApplied;
	private int appliedDistance = -1;
	private boolean confirmed;
	// Global client settings used for expanded map loading, preserved from before
	// this plugin first changes them so they can be restored on disable/shutdown.
	private int originalExpandedChunks = -1;
	private int appliedExpandedChunks = -1;
	private boolean externalControlDetected;
	private boolean conflictWarned;
	private boolean lastGpuActive;
	private int previewDistance = -1;
	private int ticks;
	private boolean unsupportedLogged;

	private final CpuDrawDistancePanel.Listener panelListener = new CpuDrawDistancePanel.Listener()
	{
		@Override
		public void onEnabledChanged(final boolean enabled)
		{
			clientThread.invokeLater(new Runnable()
			{
				@Override
				public void run()
				{
					if (!pluginActive)
					{
						return;
					}
					externalControlDetected = false;
					previewDistance = -1;
					configManager.setConfiguration(CpuDrawDistanceConfig.GROUP, "enabled", enabled);
					syncNow();
					notifyPanelState();
				}
			});
		}

		@Override
		public void onDistancePreview(final int distance)
		{
			clientThread.invokeLater(new Runnable()
			{
				@Override
				public void run()
				{
					if (!pluginActive || !config.enabled())
					{
						return;
					}
					previewDistance = CpuSceneDistance.clamp(distance);
					syncNow();
				}
			});
		}

		@Override
		public void onDistanceCommitted(final int distance)
		{
			clientThread.invokeLater(new Runnable()
			{
				@Override
				public void run()
				{
					if (!pluginActive)
					{
						return;
					}
					previewDistance = -1;
					externalControlDetected = false;
					configManager.setConfiguration(CpuDrawDistanceConfig.GROUP, "distance", CpuSceneDistance.clamp(distance));
					syncNow();
					notifyPanelState();
				}
			});
		}
	};

	private final KeyListener toggleKeyListener = new KeyListener()
	{
		@Override
		public void keyTyped(KeyEvent e)
		{
		}

		@Override
		public void keyPressed(KeyEvent e)
		{
			CpuDrawDistanceConfig cfg = config;
			if (cfg == null)
			{
				return;
			}
			Keybind keybind = cfg.toggleKey();
			if (keybind == null || keybind.equals(Keybind.NOT_SET) || !keybind.matches(e))
			{
				return;
			}
			e.consume();
			clientThread.invokeLater(new Runnable()
			{
				@Override
				public void run()
				{
					if (pluginActive)
					{
						toggleWithHotkey();
					}
				}
			});
		}

		@Override
		public void keyReleased(KeyEvent e)
		{
		}
	};

	@Provides
	CpuDrawDistanceConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CpuDrawDistanceConfig.class);
	}

	@Override
	protected void startUp()
	{
		pluginActive = true;
		lastGpuActive = client.isGpu();

		subscriptions.add(eventBus.register(GameStateChanged.class, new Consumer<GameStateChanged>()
		{
			@Override
			public void accept(GameStateChanged event)
			{
				if (pluginActive && event.getGameState() == GameState.LOGGED_IN)
				{
					syncNow();
				}
			}
		}, 0));

		subscriptions.add(eventBus.register(WorldViewLoaded.class, new Consumer<WorldViewLoaded>()
		{
			@Override
			public void accept(WorldViewLoaded event)
			{
				if (pluginActive)
				{
					syncNow();
				}
			}
		}, 0));

		subscriptions.add(eventBus.register(GameTick.class, new Consumer<GameTick>()
		{
			@Override
			public void accept(GameTick event)
			{
				if (!pluginActive)
				{
					return;
				}
				ticks++;
				// While waiting to confirm a freshly applied distance, check every
				// tick so an external override is noticed immediately; otherwise poll
				// periodically to catch new scenes or external changes.
				if ((overrideApplied && !confirmed) || ticks % TICK_CHECK_INTERVAL == 0)
				{
					syncNow();
				}
			}
		}, 0));

		subscriptions.add(eventBus.register(ConfigChanged.class, new Consumer<ConfigChanged>()
		{
			@Override
			public void accept(ConfigChanged event)
			{
				if (!pluginActive || !CpuDrawDistanceConfig.GROUP.equals(event.getGroup()))
				{
					return;
				}
				final boolean retry = "enabled".equals(event.getKey()) || "distance".equals(event.getKey());
				final boolean refreshPanel = retry || "toggleKey".equals(event.getKey());
				// Applying the scene distance must happen on the client thread.
				clientThread.invokeLater(new Runnable()
				{
					@Override
					public void run()
					{
						if (pluginActive)
						{
							if (retry)
							{
								externalControlDetected = false;
								previewDistance = -1;
							}
							syncNow();
							if (refreshPanel)
							{
								notifyPanelState();
							}
						}
					}
				});
			}
		}, 0));

		keyManager.registerKeyListener(toggleKeyListener);

		CpuDrawDistancePanel newPanel = new CpuDrawDistancePanel(panelListener, config.enabled(),
			CpuSceneDistance.clamp(config.distance()), keybindText(config.toggleKey()), lastGpuActive);
		panel = newPanel;
		navButton = NavigationButton.builder()
			.tooltip("CPU View Distance")
			.icon(navIcon())
			.priority(6)
			.panel(newPanel)
			.build();
		clientToolbar.addNavigation(navButton);

		// If the plugin is hot-loaded while already logged in, apply immediately.
		clientThread.invokeLater(new Runnable()
		{
			@Override
			public void run()
			{
				if (pluginActive)
				{
					syncNow();
				}
			}
		});
		log.info("CPU View Distance started (enabled: {}, distance: {} tiles)",
			config.enabled(), CpuSceneDistance.clamp(config.distance()));
	}

	@Override
	protected void shutDown()
	{
		pluginActive = false;
		keyManager.unregisterKeyListener(toggleKeyListener);
		for (EventBus.Subscriber subscription : subscriptions)
		{
			eventBus.unregister(subscription);
		}
		subscriptions.clear();

		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		CpuDrawDistancePanel oldPanel = panel;
		panel = null;
		if (oldPanel != null)
		{
			oldPanel.dispose();
		}

		// Put the scene's normal CPU draw distance back before the plugin goes away.
		clientThread.invokeLater(new Runnable()
		{
			@Override
			public void run()
			{
				restoreOnShutdown();
			}
		});
	}

	// ------------------------------------------------------------------
	// Client-thread logic
	// ------------------------------------------------------------------

	private void toggleWithHotkey()
	{
		boolean enable = !config.enabled();
		previewDistance = -1;
		configManager.setConfiguration(CpuDrawDistanceConfig.GROUP, "enabled", enable);
		if (enable)
		{
			externalControlDetected = false;
		}
		syncNow();

		String message;
		if (enable)
		{
			if (externalControlDetected)
			{
				message = "<col=ffb000>CPU view distance:</col> another plugin is controlling the draw distance";
			}
			else
			{
				message = "<col=ffb000>CPU view distance:</col> ON (" + CpuSceneDistance.clamp(config.distance()) + " tiles)";
			}
		}
		else
		{
			String restored = originalDistance > 0 ? originalDistance + " tiles" : "default distance";
			message = "<col=ffb000>CPU view distance:</col> OFF (restored " + restored + ")";
		}
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", message, null);
		notifyPanelState();
	}

	private Scene currentScene()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}
		WorldView worldView = client.getTopLevelWorldView();
		return worldView == null ? null : worldView.getScene();
	}

	/**
	 * Aligns the scene's CPU draw distance and map loading with the current
	 * configuration. Runs on the client thread.
	 */
	private void syncNow()
	{
		if (!pluginActive)
		{
			return;
		}
		final boolean gpu = client.isGpu();
		if (gpu != lastGpuActive)
		{
			lastGpuActive = gpu;
			if (gpu)
			{
				// The GPU renderer ignores the CPU distance and other CPU plugins idle.
				externalControlDetected = false;
				conflictWarned = false;
				previewDistance = -1;
			}
			notifyPanelState();
		}
		final boolean enabled = config.enabled();
		Scene scene = currentScene();

		if (scene == null)
		{
			resetSceneState();
			if (!enabled)
			{
				previewDistance = -1;
				externalControlDetected = false;
				conflictWarned = false;
				restoreExpandedMapLoading();
			}
			return;
		}

		if (scene != trackedScene)
		{
			// A new scene starts with the game's normal draw distance, so forget the old one.
			trackedScene = scene;
			sceneDistance = CpuSceneDistance.resolve(scene.getClass());
			originalDistance = -1;
			overrideApplied = false;
			appliedDistance = -1;
			confirmed = false;
			if (sceneDistance == null)
			{
				logUnsupportedOnce(scene.getClass());
				if (!enabled)
				{
					externalControlDetected = false;
					restoreExpandedMapLoading();
				}
				return;
			}
			try
			{
				originalDistance = sceneDistance.read(scene);
			}
			catch (ReflectiveOperationException | RuntimeException e)
			{
				logUnsupportedOnce(scene.getClass());
				sceneDistance = null;
				if (!enabled)
				{
					externalControlDetected = false;
					restoreExpandedMapLoading();
				}
				return;
			}
		}

		if (sceneDistance == null)
		{
			if (!enabled)
			{
				externalControlDetected = false;
				restoreExpandedMapLoading();
			}
			return;
		}

		final int current;
		try
		{
			current = sceneDistance.read(scene);
		}
		catch (ReflectiveOperationException | RuntimeException e)
		{
			log.warn("Unable to read CPU draw distance; restoring on next unload", e);
			sceneDistance = null;
			return;
		}

		if (!enabled)
		{
			previewDistance = -1;
			if (overrideApplied)
			{
				if (originalDistance >= 0 && current == appliedDistance && current != originalDistance)
				{
					try
					{
						sceneDistance.apply(scene, originalDistance);
					}
					catch (ReflectiveOperationException | RuntimeException e)
					{
						log.warn("Unable to restore CPU draw distance", e);
					}
				}
				overrideApplied = false;
				appliedDistance = -1;
				confirmed = false;
			}
			restoreExpandedMapLoading();
			externalControlDetected = false;
			conflictWarned = false;
			// Track the currently active normal distance for the next enable.
			try
			{
				originalDistance = sceneDistance.read(scene);
			}
			catch (ReflectiveOperationException | RuntimeException ignored)
			{
				// Keep the previous saved value for a later restore attempt.
			}
			return;
		}

		if (externalControlDetected)
		{
			return;
		}

		final int desired = CpuSceneDistance.clamp(previewDistance >= 0 ? previewDistance : config.distance());

		if (!overrideApplied)
		{
			originalDistance = current;
			if (current != desired)
			{
				try
				{
					sceneDistance.apply(scene, desired);
					overrideApplied = true;
					appliedDistance = desired;
					confirmed = false;
					// Confirm on the next tick before also changing global map loading.
					return;
				}
				catch (ReflectiveOperationException | RuntimeException e)
				{
					log.warn("Unable to apply CPU draw distance", e);
					sceneDistance = null;
					return;
				}
			}
			// Already at the requested distance; manage map loading right away.
			overrideApplied = true;
			appliedDistance = desired;
			confirmed = true;
		}
		else if (!confirmed)
		{
			if (current != appliedDistance)
			{
				onExternalOverride(appliedDistance, current);
				return;
			}
			confirmed = true;
			conflictWarned = false;
		}
		else if (current != appliedDistance)
		{
			if (appliedDistance == desired)
			{
				onExternalOverride(appliedDistance, current);
				return;
			}
			// The configured distance changed; re-apply and confirm next tick.
			try
			{
				sceneDistance.apply(scene, desired);
				appliedDistance = desired;
				confirmed = false;
				return;
			}
			catch (ReflectiveOperationException | RuntimeException e)
			{
				log.warn("Unable to apply CPU draw distance", e);
				sceneDistance = null;
				return;
			}
		}

		if (appliedDistance != desired)
		{
			try
			{
				sceneDistance.apply(scene, desired);
				appliedDistance = desired;
				confirmed = false;
				return;
			}
			catch (ReflectiveOperationException | RuntimeException e)
			{
				log.warn("Unable to apply CPU draw distance", e);
				sceneDistance = null;
				return;
			}
		}

		if (previewDistance < 0)
		{
			ensureExpandedMapLoading(desired);
		}
	}

	/**
	 * Called when another plugin overwrote the draw distance after this plugin
	 * applied it. Back off instead of rewriting the scene value every tick.
	 */
	private void onExternalOverride(int wanted, int actual)
	{
		externalControlDetected = true;
		overrideApplied = false;
		appliedDistance = -1;
		confirmed = false;
		previewDistance = -1;
		restoreExpandedMapLoading();
		if (!conflictWarned)
		{
			conflictWarned = true;
			log.warn("CPU draw distance was changed by another controller (wanted {} tiles, found {}); backing off. "
				+ "Disable the other draw-distance plugin, then re-toggle CPU View Distance.", wanted, actual);
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
					"<col=ffb000>CPU view distance:</col> another plugin is controlling the draw distance; backing off. "
						+ "Disable it, then toggle CPU View Distance (F9) to retry.", null);
			}
		}
		notifyPanelState();
	}

	/**
	 * Raises the client's expanded map loading so the world map is actually loaded
	 * out to the configured tile distance. The GPU plugin manages this itself, so
	 * it is left alone in GPU mode.
	 */
	private void ensureExpandedMapLoading(int desired)
	{
		if (client.isGpu())
		{
			return;
		}
		int current = client.getExpandedMapLoading();
		if (originalExpandedChunks < 0)
		{
			originalExpandedChunks = current;
		}
		int target = Math.max(originalExpandedChunks, CpuSceneDistance.requiredExpandedChunks(desired));
		if (current == target)
		{
			return;
		}
		if (target < current && appliedExpandedChunks != current)
		{
			// Something else raised map loading above our target; don't lower it.
			return;
		}
		boolean increased = target > current;
		try
		{
			client.setExpandedMapLoading(target);
			appliedExpandedChunks = target;
			log.info("CPU view distance active: {} tiles, expanded map loading {} -> {} chunk(s)", desired, current, target);
			if (increased && client.getGameState() == GameState.LOGGED_IN)
			{
				// Reload the scene so the extra map chunks are requested.
				client.setGameState(GameState.LOADING);
			}
		}
		catch (RuntimeException e)
		{
			log.warn("Unable to update expanded map loading", e);
		}
	}

	/**
	 * Restores the expanded map loading value this plugin changed, but only if it
	 * still holds that value (another plugin or the GPU plugin may own it now).
	 */
	private void restoreExpandedMapLoading()
	{
		if (appliedExpandedChunks < 0)
		{
			originalExpandedChunks = -1;
			return;
		}
		int previous = appliedExpandedChunks;
		int restore = originalExpandedChunks;
		appliedExpandedChunks = -1;
		originalExpandedChunks = -1;
		if (client.isGpu() || restore < 0 || client.getExpandedMapLoading() != previous || previous == restore)
		{
			return;
		}
		try
		{
			client.setExpandedMapLoading(restore);
			log.info("Restored expanded map loading {} -> {} chunk(s)", previous, restore);
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				// Reload the scene so the extra chunks are dropped.
				client.setGameState(GameState.LOADING);
			}
		}
		catch (RuntimeException e)
		{
			log.warn("Unable to restore expanded map loading", e);
		}
	}

	private void restoreOnShutdown()
	{
		Scene scene = currentScene();
		if (scene != null && scene == trackedScene && sceneDistance != null && overrideApplied)
		{
			try
			{
				int current = sceneDistance.read(scene);
				if (originalDistance >= 0 && current == appliedDistance && current != originalDistance)
				{
					sceneDistance.apply(scene, originalDistance);
				}
			}
			catch (ReflectiveOperationException | RuntimeException e)
			{
				log.warn("Unable to restore CPU draw distance on shutdown", e);
			}
		}
		restoreExpandedMapLoading();
		resetSceneState();
		previewDistance = -1;
		externalControlDetected = false;
		conflictWarned = false;
	}

	/** Pushes the committed config/conflict state to the sidebar panel on the EDT. */
	private void notifyPanelState()
	{
		final CpuDrawDistancePanel target = panel;
		if (target == null)
		{
			return;
		}
		final boolean enabled = config.enabled();
		final int distance = CpuSceneDistance.clamp(config.distance());
		final String keybind = keybindText(config.toggleKey());
		final boolean conflict = externalControlDetected;
		final boolean gpu = client.isGpu();
		SwingUtilities.invokeLater(new Runnable()
		{
			@Override
			public void run()
			{
				if (panel == target)
				{
					target.updateState(enabled, distance, keybind, conflict, gpu);
				}
			}
		});
	}

	private static String keybindText(Keybind keybind)
	{
		if (keybind == null || keybind.equals(Keybind.NOT_SET))
		{
			return "none";
		}
		return keybind.toString();
	}

	/** Small sidebar tab icon: a view circle with a centre dot and range ticks. */
	static BufferedImage navIcon()
	{
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			Color accent = new Color(0xFF, 0x98, 0x1F);
			g.setColor(accent);
			g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.drawOval(2, 2, 11, 11);
			g.drawLine(8, 0, 8, 2);
			g.drawLine(8, 13, 8, 15);
			g.drawLine(0, 8, 2, 8);
			g.drawLine(13, 8, 15, 8);
			g.setColor(new Color(0xFF, 0xD2, 0x8F));
			g.fillOval(6, 6, 4, 4);
		}
		finally
		{
			g.dispose();
		}
		return image;
	}

	private void resetSceneState()
	{
		trackedScene = null;
		sceneDistance = null;
		originalDistance = -1;
		overrideApplied = false;
		appliedDistance = -1;
		confirmed = false;
	}

	private void logUnsupportedOnce(Class<?> sceneClass)
	{
		if (!unsupportedLogged)
		{
			unsupportedLogged = true;
			log.warn("CPU view distance hooks not found on scene class {}; this client build is not supported (expected RuneLite 1.13.x)", sceneClass.getName());
		}
	}
}
