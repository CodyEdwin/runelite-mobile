package net.runelite.cpudrawdistance;

import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;

/**
 * Configuration for the CPU (software renderer) view distance override.
 */
@ConfigGroup(CpuDrawDistanceConfig.GROUP)
public interface CpuDrawDistanceConfig extends Config
{
	String GROUP = "cpudrawdistance";

	@ConfigItem(
		keyName = "enabled",
		name = "Extend CPU draw distance",
		description = "Override the software renderer's map draw distance. Turn this off (or press the toggle key) to restore the normal draw distance.",
		position = 0
	)
	default boolean enabled()
	{
		return true;
	}

	@Range(min = CpuSceneDistance.MIN_DISTANCE, max = CpuSceneDistance.MAX_DISTANCE)
	@ConfigItem(
		keyName = "distance",
		name = "Draw distance (tiles)",
		description = "How far the software renderer draws the map, in tiles. The normal default is 25; the maximum the client supports is 90. Higher values let you see further but cost more CPU.",
		position = 1
	)
	default int distance()
	{
		return CpuSceneDistance.MAX_DISTANCE;
	}

	@ConfigItem(
		keyName = "toggleKey",
		name = "Toggle hotkey",
		description = "Press in game to switch the extended software draw distance on or off.",
		position = 2
	)
	default Keybind toggleKey()
	{
		return new Keybind(KeyEvent.VK_F9, 0);
	}
}
