package net.runelite.hiddenexamine;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("hiddenexamine")
public interface HiddenExamineConfig extends Config
{
	@ConfigItem(
		keyName = "highlightColor",
		name = "Highlight color",
		description = "Color used for the object hull and label",
		position = 1
	)
	default Color highlightColor()
	{
		return new Color(255, 0, 255);
	}

	@ConfigItem(
		keyName = "borderWidth",
		name = "Border width",
		description = "Hull outline width",
		position = 2
	)
	default int borderWidth()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "highlightHull",
		name = "Highlight hull",
		description = "Draw the object's convex hull",
		position = 3
	)
	default boolean highlightHull()
	{
		return true;
	}

	@ConfigItem(
		keyName = "maxDistance",
		name = "Max distance",
		description = "Only highlight hidden objects within this many tiles of you (0 = no limit)",
		position = 4
	)
	default int maxDistance()
	{
		return 20;
	}

	@ConfigItem(
		keyName = "skipNpcTiles",
		name = "Skip NPC tiles",
		description = "Don't highlight hidden objects on or next to an NPC (stops NPC-looking hulls)",
		position = 5
	)
	default boolean skipNpcTiles()
	{
		return true;
	}

	@ConfigItem(
		keyName = "highlightTile",
		name = "Highlight tile",
		description = "Also draw the tile the object stands on",
		position = 4
	)
	default boolean highlightTile()
	{
		return false;
	}

	@ConfigItem(
		keyName = "maxObjects",
		name = "Max highlighted objects",
		description = "Cap the number of hidden objects drawn at once",
		position = 6
	)
	default int maxObjects()
	{
		return 80;
	}

	@ConfigItem(
		keyName = "showNames",
		name = "Show names",
		description = "Draw the object name or ID above the hull",
		position = 5
	)
	default boolean showNames()
	{
		return false;
	}

	@ConfigItem(
		keyName = "leftClickExamine",
		name = "Left-click Examine",
		description = "Make Examine the left-click action for hidden-examine objects",
		position = 6
	)
	default boolean leftClickExamine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "ignoreSailingEffects",
		name = "Ignore Sailing petal effects",
		description = "Skip the Sailing flower/thorn effect objects that overlap NPCs and look like NPC hulls",
		position = 10
	)
	default boolean ignoreSailingEffects()
	{
		return true;
	}

	@ConfigItem(
		keyName = "ignoreIds",
		name = "Ignore object IDs",
		description = "Comma-separated object IDs that should never be highlighted (default: Sailing petal effects that look like NPCs)",
		position = 9
	)
	default String ignoreIds()
	{
		return "57554,57555,57556,57557,57558,57559,57560";
	}

	@ConfigItem(
		keyName = "localExamineText",
		name = "Show examine text in chat",
		description = "Print the hidden examine text to chat when you click Examine",
		position = 7
	)
	default boolean localExamineText()
	{
		return true;
	}

}
