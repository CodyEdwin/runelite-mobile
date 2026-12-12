package net.runelite.hiddenexamine;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Consumer;
import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
	name = "Hidden Examine",
	description = "Highlights objects whose Examine option is hidden and lets you examine them with left click",
	tags = {"examine", "object", "hidden", "highlight", "scenery"},
	enabledByDefault = true
)
public class HiddenExaminePlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private HiddenExamineConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private EventBus eventBus;

	private HiddenExamineOverlay overlay;
	private final List<EventBus.Subscriber> subscriptions = new ArrayList<>();

	private static final String SYNTHETIC_MARK = "<col=ff00ff>";

	/** Object IDs that have been observed with a native Examine menu entry. */
	private final Set<Integer> nativeExamine = new HashSet<>();
	/** Object ID -> hidden examine text, bundled from the current object examine dump. */
	private final Map<Integer, String> examineTexts = new HashMap<>();
	private static final int[] DEFAULT_IGNORED = {57554, 57555, 57556, 57557, 57558, 57559, 57560};
	private List<TileObject> cache = new ArrayList<>();
	private long cacheAt;
	private int cachePlane = -1;
	private int clickLogs;
	private int candidateLogs;
	private int lastCandidateCount = -1;

	private void loadExamines()
	{
		try (InputStream in = HiddenExaminePlugin.class.getResourceAsStream("hidden-examine.tsv"))
		{
			if (in == null)
			{
				System.out.println("HiddenExamine: hidden-examine.tsv missing");
				return;
			}
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
			{
				String line;
				while ((line = reader.readLine()) != null)
				{
					int tab = line.indexOf('\t');
					if (tab <= 0) continue;
					try
					{
						examineTexts.put(Integer.parseInt(line.substring(0, tab)), line.substring(tab + 1));
					}
					catch (NumberFormatException ignored)
					{
					}
				}
			}
		}
		catch (Exception e)
		{
			System.out.println("HiddenExamine: can't load examine data: " + e);
		}
		System.out.println("HiddenExamine: loaded " + examineTexts.size() + " hidden examine objects");
	}

	@Provides
	HiddenExamineConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(HiddenExamineConfig.class);
	}

	@Override
	protected void startUp()
	{
		loadExamines();
		overlay = new HiddenExamineOverlay(this, client, config);
		overlayManager.add(overlay);

		// RuneLite's @Subscribe scanner uses LambdaMetafactory from the RuneLite classloader,
		// which cannot create listeners for a hot-loaded plugin class. Register plain
		// Consumer instances instead; they are defined in this plugin's own classloader.
		subscriptions.add(eventBus.register(GameStateChanged.class, new Consumer<GameStateChanged>()
		{
			@Override
			public void accept(GameStateChanged event)
			{
				onGameStateChanged(event);
			}
		}, 0));
		subscriptions.add(eventBus.register(MenuEntryAdded.class, new Consumer<MenuEntryAdded>()
		{
			@Override
			public void accept(MenuEntryAdded event)
			{
				onMenuEntryAdded(event);
			}
		}, 0));
		subscriptions.add(eventBus.register(MenuOptionClicked.class, new Consumer<MenuOptionClicked>()
		{
			@Override
			public void accept(MenuOptionClicked event)
			{
				onMenuOptionClicked(event);
			}
		}, 0));

		System.out.println("HiddenExamine: started");
	}

	@Override
	protected void shutDown()
	{
		for (EventBus.Subscriber subscription : subscriptions)
		{
			eventBus.unregister(subscription);
		}
		subscriptions.clear();
		if (overlay != null)
		{
			overlayManager.remove(overlay);
			overlay = null;
		}
		nativeExamine.clear();
		cache.clear();
		System.out.println("HiddenExamine: stopped");
	}

	public void onGameStateChanged(GameStateChanged event)
	{
		cacheAt = 0;
	}

	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (event.getMenuAction() == MenuAction.EXAMINE_OBJECT && "Examine".equals(event.getMenuOption()))
		{
			String examine = examineTexts.get(event.getId());
			if (examine != null && config.localExamineText())
			{
				// The client can't show the server's examine text for an object with no
				// native Examine option, so print the known text to chat ourselves.
				event.consume();
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", examine, null);
			}
			if (clickLogs++ < 30)
			{
				System.out.println("HiddenExamine: examine id=" + event.getId()
					+ " params=" + event.getParam0() + "," + event.getParam1()
					+ " target=" + event.getMenuTarget()
					+ (examine == null ? "" : " text=" + examine));
			}
		}
	}

	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (event.getType() == MenuAction.EXAMINE_OBJECT.getId())
		{
			if (event.getTarget() != null && event.getTarget().startsWith(SYNTHETIC_MARK))
			{
				// One of our own entries; not a native Examine option.
				return;
			}
			// The client generated a real Examine entry for this object ID.
			int id = event.getIdentifier();
			nativeExamine.add(id);
			// If we already inserted our own entry for this menu, remove it now.
			MenuEntry[] all = client.getMenu().getMenuEntries().clone();
			for (MenuEntry entry : all)
			{
				if (entry.getType() == MenuAction.EXAMINE_OBJECT && entry.getIdentifier() == id
					&& entry.getTarget() != null && entry.getTarget().startsWith(SYNTHETIC_MARK))
				{
					client.getMenu().removeMenuEntry(entry);
				}
			}
			return;
		}

		WorldView wv = client.getTopLevelWorldView();
		Tile tile = wv != null ? wv.getSelectedSceneTile() : client.getSelectedSceneTile();
		if (tile == null)
		{
			return;
		}

		List<TileObject> objects = objectsOn(tile);
		if (objects.isEmpty())
		{
			return;
		}

		MenuEntry[] entries = client.getMenu().getMenuEntries();
		int sceneX = tile.getSceneLocation().getX();
		int sceneY = tile.getSceneLocation().getY();
		boolean first = true;
		for (TileObject object : objects)
		{
			if (!isCandidate(object))
			{
				continue;
			}
			if (hasNativeExamineEntry(entries, object.getId()))
			{
				nativeExamine.add(object.getId());
				continue;
			}
			if (hasSyntheticEntry(entries, object.getId()))
			{
				continue;
			}

			String target = SYNTHETIC_MARK + displayName(object) + "</col>";
			MenuEntry entry = client.createMenuEntry(-1)
				.setOption("Examine")
				.setTarget(target)
				.setType(MenuAction.EXAMINE_OBJECT)
				.setIdentifier(object.getId())
				.setParam0(sceneX)
				.setParam1(sceneY)
				.setWorldViewId(object.getWorldView() == null ? 0 : object.getWorldView().getId());
			if (first && config.leftClickExamine())
			{
				entry.setForceLeftClick(true);
			}
			first = false;
		}
	}

	private boolean hasNativeExamineEntry(MenuEntry[] entries, int id)
	{
		if (entries == null)
		{
			return false;
		}
		for (MenuEntry entry : entries)
		{
			if (entry.getType() == MenuAction.EXAMINE_OBJECT && entry.getIdentifier() == id
				&& (entry.getTarget() == null || !entry.getTarget().startsWith(SYNTHETIC_MARK)))
			{
				return true;
			}
		}
		return false;
	}

	private boolean hasSyntheticEntry(MenuEntry[] entries, int id)
	{
		if (entries == null)
		{
			return false;
		}
		for (MenuEntry entry : entries)
		{
			if (entry.getType() == MenuAction.EXAMINE_OBJECT && entry.getIdentifier() == id
				&& entry.getTarget() != null && entry.getTarget().startsWith(SYNTHETIC_MARK))
			{
				return true;
			}
		}
		return false;
	}

	private List<TileObject> objectsOn(Tile tile)
	{
		List<TileObject> list = new ArrayList<>();
		WallObject wall = tile.getWallObject();
		if (wall != null) list.add(wall);
		DecorativeObject deco = tile.getDecorativeObject();
		if (deco != null) list.add(deco);
		GroundObject ground = tile.getGroundObject();
		if (ground != null) list.add(ground);
		GameObject[] gameObjects = tile.getGameObjects();
		if (gameObjects != null)
		{
			for (GameObject go : gameObjects)
			{
				if (go != null) list.add(go);
			}
		}
		return list;
	}

	/** Cached scene scan used by the overlay (and refreshed while the scene changes). */
	List<TileObject> candidates()
	{
		long now = System.currentTimeMillis();
		int plane = client.getPlane();
		if (now - cacheAt < 500 && plane == cachePlane)
		{
			return cache;
		}
		cacheAt = now;
		cachePlane = plane;
		cache = scan(plane);
		if (candidateLogs++ < 20 && cache.size() != lastCandidateCount)
		{
			lastCandidateCount = cache.size();
			StringBuilder ids = new StringBuilder();
			for (int i = 0; i < Math.min(8, cache.size()); i++)
			{
				if (i > 0) ids.append(',');
				ids.append(cache.get(i).getId());
			}
			System.out.println("HiddenExamine: candidates=" + cache.size() + " ids=" + ids);
		}
		return cache;
	}

	private List<TileObject> scan(int plane)
	{
		List<TileObject> out = new ArrayList<>();
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null) return out;
		Scene scene = wv.getScene();
		if (scene == null) return out;
		Tile[][][] tiles = scene.getTiles();
		if (tiles == null || plane < 0 || plane >= tiles.length) return out;
		Tile[][] planeTiles = tiles[plane];
		if (planeTiles == null) return out;
		Set<Long> seen = new HashSet<>();
		Set<Long> npcTiles = new HashSet<>();
		if (config.skipNpcTiles())
		{
			for (NPC npc : client.getNpcs())
			{
				if (npc == null) continue;
				addActorTiles(npcTiles, npc.getWorldLocation());
			}
			for (Player other : client.getPlayers())
			{
				if (other == null) continue;
				addActorTiles(npcTiles, other.getWorldLocation());
			}
		}
		WorldPoint player = client.getLocalPlayer() == null ? null : client.getLocalPlayer().getWorldLocation();
		int maxDistance = Math.max(0, config.maxDistance());
		for (Tile[] row : planeTiles)
		{
			if (row == null) continue;
			for (Tile tile : row)
			{
				if (tile == null) continue;
				for (TileObject object : objectsOn(tile))
				{
					long hash = object.getHash();
					if (!seen.add(hash == 0 ? System.identityHashCode(object) : hash))
					{
						continue;
					}
					WorldPoint pos = object.getWorldLocation();
					if (pos == null || object.getPlane() != plane || !isCandidate(object))
					{
						continue;
					}
					if (maxDistance > 0 && player != null && player.distanceTo2D(pos) > maxDistance)
					{
						continue;
					}
					if (config.skipNpcTiles() && npcTiles.contains(tileKey(pos.getPlane(), pos.getX(), pos.getY())))
					{
						continue;
					}
					out.add(object);
				}
			}
		}
		if (player != null)
		{
			WorldPoint origin = player;
			out.sort(Comparator.comparingInt(o -> origin.distanceTo2D(o.getWorldLocation())));
		}
		int maxObjects = Math.max(1, config.maxObjects());
		if (out.size() > maxObjects)
		{
			out = new ArrayList<>(out.subList(0, maxObjects));
		}
		return out;
	}

	boolean isCandidate(TileObject object)
	{
		if (object == null || nativeExamine.contains(object.getId()))
		{
			return false;
		}
		ObjectComposition comp = composition(object);
		if (comp == null)
		{
			return false;
		}

		if (!examineTexts.containsKey(object.getId()) || ignored(object.getId()))
		{
			return false;
		}
		String name = comp.getName();
		return name == null || name.trim().isEmpty() || "null".equalsIgnoreCase(name);
	}

	private boolean ignored(int id)
	{
		if (config.ignoreSailingEffects() && id >= 57554 && id <= 57560)
		{
			return true;
		}
		String ids = config.ignoreIds();
		if (ids == null || ids.isEmpty())
		{
			return false;
		}
		for (String part : ids.split(","))
		{
			try
			{
				if (Integer.parseInt(part.trim()) == id)
				{
					return true;
				}
			}
			catch (NumberFormatException ignored)
			{
			}
		}
		return false;
	}

	private static void addActorTiles(Set<Long> tiles, WorldPoint p)
	{
		if (p == null) return;
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				tiles.add(tileKey(p.getPlane(), p.getX() + dx, p.getY() + dy));
			}
		}
	}

	private static long tileKey(int plane, int x, int y)
	{
		return ((long) plane << 42) | ((long) (x & 0x3fff) << 14) | (y & 0x3fff);
	}

	ObjectComposition composition(TileObject object)
	{
		ObjectComposition comp = client.getObjectDefinition(object.getId());
		if (comp == null)
		{
			return null;
		}
		try
		{
			if (comp.getImpostorIds() != null)
			{
				ObjectComposition impostor = comp.getImpostor();
				if (impostor != null)
				{
					return impostor;
				}
			}
		}
		catch (RuntimeException ignored)
		{
		}
		return comp;
	}

	String displayName(TileObject object)
	{
		ObjectComposition comp = composition(object);
		String name = comp == null ? null : comp.getName();
		if (name == null || name.trim().isEmpty() || "null".equalsIgnoreCase(name))
		{
			return "#" + object.getId();
		}
		return name;
	}

	Color color()
	{
		Color c = config.highlightColor();
		return c == null ? Color.MAGENTA : c;
	}
}
