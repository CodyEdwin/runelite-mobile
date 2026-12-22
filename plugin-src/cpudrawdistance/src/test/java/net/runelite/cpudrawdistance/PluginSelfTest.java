package net.runelite.cpudrawdistance;

import java.awt.event.KeyEvent;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldView;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * Standalone self-test for the CPU View Distance plugin (no JUnit needed).
 * Run with ./test.sh.
 */
public final class PluginSelfTest
{
	private static int passed;

	private PluginSelfTest()
	{
	}

	public static void main(String[] args) throws Exception
	{
		testDescriptor();
		testConfig();
		testClamping();
		testExpandedChunkMath();
		testSceneHooks();
		testFakeSceneApply();
		testStateMachine();
		testPanelAndIcon();
		testHotLoadSafety();
		System.out.println("PluginSelfTest: " + passed + " groups passed");
	}

	private static void testDescriptor()
	{
		PluginDescriptor descriptor = CpuDrawDistancePlugin.class.getAnnotation(PluginDescriptor.class);
		check(descriptor != null, "missing @PluginDescriptor");
		check("CPU View Distance".equals(descriptor.name()), "unexpected name: " + descriptor.name());
		check(descriptor.enabledByDefault(), "should be enabled by default");
		check(descriptor.tags().length >= 4, "expected search tags");
		check(Plugin.class.isAssignableFrom(CpuDrawDistancePlugin.class), "must extend Plugin");
		passed++;
		System.out.println("  descriptor OK: " + descriptor.name());
	}

	private static void testConfig() throws Exception
	{
		ConfigGroup group = CpuDrawDistanceConfig.class.getAnnotation(ConfigGroup.class);
		check(group != null && CpuDrawDistanceConfig.GROUP.equals(group.value()), "config group");
		check("cpudrawdistance".equals(CpuDrawDistanceConfig.GROUP), "config group value");

		CpuDrawDistanceConfig defaults = new CpuDrawDistanceConfig() { };
		check(defaults.enabled(), "enabled default should be true");
		check(defaults.distance() == 90, "distance default should be the 90-tile maximum");

		Method distance = CpuDrawDistanceConfig.class.getMethod("distance");
		Range range = distance.getAnnotation(Range.class);
		check(range != null && range.min() == 25 && range.max() == 90, "distance range 25..90");
		check(CpuSceneDistance.MIN_DISTANCE == 25 && CpuSceneDistance.MAX_DISTANCE == 90, "distance constants");

		Keybind kb = defaults.toggleKey();
		check(kb.getKeyCode() == KeyEvent.VK_F9 && kb.getModifiers() == 0, "toggle key default F9");
		check(Keybind.NOT_SET != null, "Keybind.NOT_SET available");
		passed++;
		System.out.println("  config OK: enabled=true, distance 25..90 default 90, F9 toggle");
	}

	private static void testClamping()
	{
		check(CpuSceneDistance.clamp(25) == 25, "clamp min");
		check(CpuSceneDistance.clamp(60) == 60, "clamp middle");
		check(CpuSceneDistance.clamp(90) == 90, "clamp max");
		check(CpuSceneDistance.clamp(0) == 25, "clamp below min");
		check(CpuSceneDistance.clamp(-500) == 25, "clamp negative");
		check(CpuSceneDistance.clamp(184) == 90, "clamp above max");
		check(CpuSceneDistance.clamp(Integer.MAX_VALUE) == 90, "clamp huge");
		passed++;
		System.out.println("  clamp OK: 25..90");
	}

	private static void testExpandedChunkMath() throws Exception
	{
		check(CpuSceneDistance.requiredExpandedChunks(25) == 0, "25 tiles needs no extra chunks");
		check(CpuSceneDistance.requiredExpandedChunks(48) == 0, "48 tiles fits the base radius");
		check(CpuSceneDistance.requiredExpandedChunks(50) == 1, "50 tiles needs 1 chunk");
		check(CpuSceneDistance.requiredExpandedChunks(56) == 1, "56 tiles needs 1 chunk");
		check(CpuSceneDistance.requiredExpandedChunks(57) == 2, "57 tiles needs 2 chunks");
		check(CpuSceneDistance.requiredExpandedChunks(67) == 3, "67 tiles needs 3 chunks");
		check(CpuSceneDistance.requiredExpandedChunks(73) == 4, "73 tiles needs 4 chunks");
		check(CpuSceneDistance.requiredExpandedChunks(88) == 5, "88 tiles needs 5 chunks");
		check(CpuSceneDistance.requiredExpandedChunks(90) == 5, "90 tiles caps at 5 chunks");

		Client.class.getMethod("getExpandedMapLoading");
		Client.class.getMethod("setExpandedMapLoading", int.class);
		passed++;
		System.out.println("  expanded map loading OK: 0..5 chunks (90 tiles -> 5)");
	}

	private static void testSceneHooks() throws Exception
	{
		// Unknown classes must be rejected cleanly, never throw.
		check(CpuSceneDistance.resolve(null) == null, "null class unsupported");
		check(CpuSceneDistance.resolve(String.class) == null, "unrelated class unsupported");

		// The RuneLite 1.13.x top-level scene class is "eu"; verify the hooks this
		// plugin relies on are present in the runtime jar on the classpath.
		Class<?> eu = Class.forName("eu");
		Method apply = eu.getDeclaredMethod("pf", eu, int.class);
		check(java.lang.reflect.Modifier.isStatic(apply.getModifiers()), "eu.pf must be static");
		check(apply.getReturnType() == void.class, "eu.pf must return void");
		java.lang.reflect.Field field = eu.getDeclaredField("bb");
		check(field.getType() == int.class, "eu.bb must be int");
		check(!java.lang.reflect.Modifier.isStatic(field.getModifiers()), "eu.bb must be per-scene");

		CpuSceneDistance resolved = CpuSceneDistance.resolve(eu);
		check(resolved != null, "CpuSceneDistance.resolve(eu) should succeed");
		passed++;
		System.out.println("  scene hooks OK: " + eu.getName() + ".bb / pf(eu,int) resolved");
	}

	private static void testFakeSceneApply() throws Exception
	{
		FakeScene fake = new FakeScene();
		CpuSceneDistance hooks = CpuSceneDistance.resolve(FakeScene.class);
		check(hooks != null, "fake scene hooks should resolve");
		check(hooks.read(fake) == 25, "fake scene starts at 25");
		hooks.apply(fake, 90);
		check(fake.bb == 90, "apply writes 90");
		hooks.apply(fake, 200);
		check(fake.bb == 90, "apply clamps above max");
		hooks.apply(fake, 1);
		check(fake.bb == 25, "apply clamps below min");
		hooks.apply(fake, 60);
		check(hooks.read(fake) == 60, "read returns applied value");
		passed++;
		System.out.println("  scene bridge OK: read/apply/clamp on test scene");
	}

	/** Test scene with the same field/setter shape as the client's CPU scene. */
	static final class FakeScene
	{
		int bb = 25;

		public static void pf(FakeScene scene, int distance)
		{
			scene.bb = CpuSceneDistance.clamp(distance);
		}
	}

	private static void testStateMachine() throws Exception
	{
		TestScene[] scenes = { new TestScene() };
		int[] expanded = { 0 };
		int[] reloads = { 0 };
		int[] chatMessages = { 0 };
		WorldView worldView = (WorldView) Proxy.newProxyInstance(
			PluginSelfTest.class.getClassLoader(),
			new Class<?>[]{WorldView.class},
			(proxy, method, args) -> "getScene".equals(method.getName())
				? scenes[0]
				: defaultValue(method.getReturnType()));
		Client client = (Client) Proxy.newProxyInstance(
			PluginSelfTest.class.getClassLoader(),
			new Class<?>[]{Client.class},
			(proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "getGameState":
						return GameState.LOGGED_IN;
					case "getTopLevelWorldView":
						return worldView;
					case "isGpu":
						return false;
					case "getExpandedMapLoading":
						return expanded[0];
					case "setExpandedMapLoading":
						expanded[0] = (Integer) args[0];
						return null;
					case "setGameState":
						if (args[0] == GameState.LOADING)
						{
							reloads[0]++;
						}
						return null;
					case "addChatMessage":
						chatMessages[0]++;
						return null;
					case "toString":
						return "FakeClient";
					case "hashCode":
						return System.identityHashCode(proxy);
					case "equals":
						return proxy == args[0];
					default:
						return defaultValue(method.getReturnType());
				}
			});
		FakeConfig cfg = new FakeConfig();
		CpuDrawDistancePlugin plugin = new CpuDrawDistancePlugin();
		setField(plugin, "client", client);
		setField(plugin, "config", cfg);
		setField(plugin, "pluginActive", true);
		Method sync = CpuDrawDistancePlugin.class.getDeclaredMethod("syncNow");
		sync.setAccessible(true);

		// First sync applies the scene distance; map loading waits for confirmation.
		sync.invoke(plugin);
		check(scenes[0].bb == 90, "first sync should apply 90 tiles");
		check(expanded[0] == 0 && reloads[0] == 0, "should not touch map loading before confirming");

		// Next sync confirms the value, then expands map loading and reloads the scene.
		sync.invoke(plugin);
		check(expanded[0] == 5, "90 tiles should request 5 extra map chunks");
		check(reloads[0] == 1, "increasing map loading should reload the scene");

		// The scene reloaded by the client starts at 25; the plugin re-applies.
		TestScene reloaded = new TestScene();
		scenes[0] = reloaded;
		sync.invoke(plugin);
		check(reloaded.bb == 90, "new scene should get 90 tiles again");
		sync.invoke(plugin);
		check(expanded[0] == 5 && reloads[0] == 1, "existing map loading needs no extra reload");

		// Slider preview changes only the scene distance; map loading waits for commit.
		setField(plugin, "previewDistance", 60);
		sync.invoke(plugin);
		check(reloaded.bb == 60, "preview should apply 60 tiles");
		sync.invoke(plugin);
		check(expanded[0] == 5 && reloads[0] == 1, "preview must not change map loading");
		setField(plugin, "previewDistance", -1);
		cfg.distance = 60;
		sync.invoke(plugin);
		check(expanded[0] == 2 && reloads[0] == 1, "commit should shrink map loading to 2 chunks without reload");
		cfg.distance = 90;
		sync.invoke(plugin);
		check(reloaded.bb == 90, "setting distance back to 90 applies");
		sync.invoke(plugin);
		check(expanded[0] == 5 && reloads[0] == 2, "raising map loading back to 5 reloads once");

		// Disabling restores the original scene distance and map loading.
		cfg.enabled = false;
		sync.invoke(plugin);
		check(reloaded.bb == 25, "disable should restore original 25 tiles");
		check(expanded[0] == 0, "disable should restore original map loading");
		check(reloads[0] == 3, "disabling should reload to drop extra map chunks");

		// Conflict: another controller overwrites the value before confirmation.
		cfg.enabled = true;
		sync.invoke(plugin);
		check(reloaded.bb == 90, "re-enable applies 90");
		reloaded.bb = 68; // simulate another draw-distance plugin taking over
		sync.invoke(plugin);
		check(reloaded.bb == 68, "external value should be left alone");
		check(chatMessages[0] == 1, "conflict warning should be shown once");
		check(expanded[0] == 0, "conflict backoff must not touch map loading");
		int writesAfterConflict = reloaded.pfCalls;
		sync.invoke(plugin);
		sync.invoke(plugin);
		check(reloaded.pfCalls == writesAfterConflict, "backoff should not keep rewriting the distance");
		check(chatMessages[0] == 1, "conflict warning should not repeat");
		check(reloaded.bb == 68, "external controller keeps the scene value");

		// Disabling after backing off must not clobber the other controller's value.
		cfg.enabled = false;
		sync.invoke(plugin);
		check(reloaded.bb == 68, "disabling after conflict must not overwrite external value");

		// Retry with a new distance once the other controller is gone.
		cfg.enabled = true;
		cfg.distance = 50;
		reloaded.bb = 25;
		sync.invoke(plugin);
		check(reloaded.bb == 50, "retry applies the new distance");
		sync.invoke(plugin);
		check(expanded[0] == 1, "50 tiles should request 1 extra map chunk");
		check(reloads[0] == 4, "expanding map chunks should reload once");

		// Shutdown restores both the scene distance and map loading.
		Method restore = CpuDrawDistancePlugin.class.getDeclaredMethod("restoreOnShutdown");
		restore.setAccessible(true);
		restore.invoke(plugin);
		check(reloaded.bb == 25, "shutdown restores original scene distance");
		check(expanded[0] == 0, "shutdown restores original map loading");

		passed++;
		System.out.println("  state machine OK: apply/confirm/expand/restore/conflict-backoff");
	}

	private static void testPanelAndIcon() throws Exception
	{
		BufferedImage icon = CpuDrawDistancePlugin.navIcon();
		check(icon.getWidth() == 16 && icon.getHeight() == 16, "nav icon should be 16x16");
		check(icon.getRGB(8, 8) != 0, "nav icon center should be painted");
		check("No extra map loading needed".equals(CpuDrawDistancePanel.chunkSummary(25)), "25 tile summary");
		check("Map loading: +1 chunk".equals(CpuDrawDistancePanel.chunkSummary(50)), "50 tile summary");
		check("Map loading: +2 chunks".equals(CpuDrawDistancePanel.chunkSummary(60)), "60 tile summary");
		check("Map loading: +5 chunks".equals(CpuDrawDistancePanel.chunkSummary(90)), "90 tile summary");

		final Throwable[] failure = new Throwable[1];
		SwingUtilities.invokeAndWait(new Runnable()
		{
			@Override
			public void run()
			{
				try
				{
					runPanelTest();
				}
				catch (Throwable t)
				{
					failure[0] = t;
				}
			}
		});
		if (failure[0] != null)
		{
			if (isFontBackendUnavailable(failure[0]))
			{
				passed++;
				System.out.println("  panel icon/summary OK; Swing construction skipped (no fontconfig on build host)");
				return;
			}
			throw new AssertionError("panel test failed", failure[0]);
		}
		passed++;
		System.out.println("  panel OK: slider preview/commit, toggle button, nav icon");
	}

	private static boolean isFontBackendUnavailable(Throwable failure)
	{
		for (Throwable t = failure; t != null; t = t.getCause())
		{
			String message = t.getMessage();
			if (message != null && (message.contains("Fontconfig head is null") || message.contains("fonts configuration")))
			{
				return true;
			}
		}
		return false;
	}

	private static void runPanelTest() throws Exception
	{
		final int[] preview = { -1 };
		final int[] committed = { -1 };
		final boolean[] enabledCalls = { true };
		CpuDrawDistancePanel.Listener listener = new CpuDrawDistancePanel.Listener()
		{
			@Override
			public void onEnabledChanged(boolean enabled)
			{
				enabledCalls[0] = enabled;
			}

			@Override
			public void onDistancePreview(int distance)
			{
				preview[0] = distance;
			}

			@Override
			public void onDistanceCommitted(int distance)
			{
				committed[0] = distance;
			}
		};
		CpuDrawDistancePanel panel = new CpuDrawDistancePanel(listener, true, 90, "F9", false);
		JSlider slider = (JSlider) getField(panel, "slider");
		JLabel valueLabel = (JLabel) getField(panel, "valueLabel");
		JLabel statusLine = (JLabel) getField(panel, "statusLine");
		JButton toggle = (JButton) getField(panel, "toggleButton");
		PillProbe pill = new PillProbe((JLabel) getField(panel, "statusPill"));

		check(slider.getMinimum() == 25 && slider.getMaximum() == 90, "slider range 25..90");
		check(slider.getValue() == 90, "slider starts at configured distance");
		check("90".equals(valueLabel.getText()), "value readout starts at 90");
		check("ON".equals(pill.text()), "enabled state shows ON");

		panel.updateState(true, 70, "F9", false, false);
		check(slider.getValue() == 70, "updateState moves slider");
		check(preview[0] == -1, "programmatic slider movement must not preview");

		slider.setValue(60);
		check(preview[0] == 60, "slider drag should preview 60");
		check("60".equals(valueLabel.getText()), "readout follows slider");
		check(statusLine.getText().contains("+2 chunk"), "60 tiles should show +2 chunks: " + statusLine.getText());

		Method commit = CpuDrawDistancePanel.class.getDeclaredMethod("commitDistance");
		commit.setAccessible(true);
		commit.invoke(panel);
		check(committed[0] == 60, "commit should send 60 tiles");
		check(preview[0] == 60, "preview unchanged by commit");

		toggle.doClick();
		check(!enabledCalls[0], "toggle button should turn off");
		check("OFF".equals(pill.text()), "disabled state shows OFF");

		panel.updateState(true, 90, "F9", true, false);
		check("BLOCKED".equals(pill.text()), "conflict state shows BLOCKED");
		check(statusLine.getText().contains("Blocked"), "conflict state explains the block");

		panel.updateState(true, 90, "F9", false, false);
		check("ON".equals(pill.text()), "conflict cleared shows ON again");

		panel.updateState(true, 90, "F9", false, true);
		check("GPU".equals(pill.text()), "GPU mode shows GPU");
		check(statusLine.getText().contains("software mode"), "GPU state explains idle");
		panel.dispose();
	}

	private static Object getField(Object target, String name) throws Exception
	{
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(target);
	}

	/** Reads the current text of the panel's status pill via reflection. */
	private static final class PillProbe
	{
		private final JLabel label;

		PillProbe(JLabel label)
		{
			this.label = label;
		}

		String text()
		{
			return label.getText();
		}
	}

	private static void setField(Object target, String name, Object value) throws Exception
	{
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static Object defaultValue(Class<?> type)
	{
		if (!type.isPrimitive())
		{
			return null;
		}
		if (type == boolean.class)
		{
			return false;
		}
		if (type == int.class)
		{
			return 0;
		}
		if (type == long.class)
		{
			return 0L;
		}
		if (type == double.class)
		{
			return 0d;
		}
		if (type == float.class)
		{
			return 0f;
		}
		if (type == short.class)
		{
			return (short) 0;
		}
		if (type == byte.class)
		{
			return (byte) 0;
		}
		if (type == char.class)
		{
			return (char) 0;
		}
		return null;
	}

	static final class FakeConfig implements CpuDrawDistanceConfig
	{
		boolean enabled = true;
		int distance = 90;

		@Override
		public boolean enabled()
		{
			return enabled;
		}

		@Override
		public int distance()
		{
			return distance;
		}

		@Override
		public Keybind toggleKey()
		{
			return new Keybind(KeyEvent.VK_F9, 0);
		}
	}

	private static void testHotLoadSafety()
	{
		// Hot-loaded plugins must not use @Subscribe (RuneLite's annotation scanner uses
		// a LambdaMetafactory that cannot see hot-loaded plugin classes).
		for (Method method : CpuDrawDistancePlugin.class.getDeclaredMethods())
		{
			for (Annotation annotation : method.getAnnotations())
			{
				check(!"net.runelite.client.eventbus.Subscribe".equals(annotation.annotationType().getName()),
					"unexpected @Subscribe on " + method.getName());
			}
		}
		passed++;
		System.out.println("  hot-load safety OK: no @Subscribe methods");
	}

	private static void check(boolean condition, String message)
	{
		if (!condition)
		{
			throw new AssertionError("FAILED: " + message);
		}
	}
}
