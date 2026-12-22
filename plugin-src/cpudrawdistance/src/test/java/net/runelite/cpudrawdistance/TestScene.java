package net.runelite.cpudrawdistance;

import net.runelite.api.GameObject;
import net.runelite.api.Model;
import net.runelite.api.Node;
import net.runelite.api.Scene;
import net.runelite.api.Tile;

/**
 * Minimal {@link Scene} implementation with the same {@code bb} field and static
 * {@code pf(TestScene, int)} setter shape as RuneLite 1.13.x's CPU scene, for
 * exercising the plugin state machine on the JVM.
 */
final class TestScene implements Scene
{
	int bb = 25;
	int pfCalls;

	public static void pf(TestScene scene, int distance)
	{
		scene.pfCalls++;
		scene.bb = CpuSceneDistance.clamp(distance);
	}

	@Override
	public Node getNext()
	{
		return null;
	}

	@Override
	public Node getPrevious()
	{
		return null;
	}

	@Override
	public long getHash()
	{
		return 0;
	}

	@Override
	public Model getModel()
	{
		return null;
	}

	@Override
	public int getModelHeight()
	{
		return 0;
	}

	@Override
	public void setModelHeight(int modelHeight)
	{
	}

	@Override
	public int getAnimationHeightOffset()
	{
		return 0;
	}

	@Override
	public int getRenderMode()
	{
		return 0;
	}

	@Override
	public Tile[][][] getTiles()
	{
		return null;
	}

	@Override
	public Tile[][][] getExtendedTiles()
	{
		return null;
	}

	@Override
	public byte[][][] getExtendedTileSettings()
	{
		return null;
	}

	@Override
	public int getDrawDistance()
	{
		return bb;
	}

	@Override
	public void setDrawDistance(int drawDistance)
	{
		bb = drawDistance;
	}

	@Override
	public int getWorldViewId()
	{
		return 0;
	}

	@Override
	public int getMinLevel()
	{
		return 0;
	}

	@Override
	public void setMinLevel(int minLevel)
	{
	}

	@Override
	public void removeTile(Tile tile)
	{
	}

	@Override
	public void removeGameObject(GameObject gameObject)
	{
	}

	@Override
	public void buildRoofs()
	{
	}

	@Override
	public int[][][] getRoofs()
	{
		return null;
	}

	@Override
	public void setRoofRemovalMode(int mode)
	{
	}

	@Override
	public int getRoofRemovalMode()
	{
		return 0;
	}

	@Override
	public short[][][] getUnderlayIds()
	{
		return null;
	}

	@Override
	public short[][][] getOverlayIds()
	{
		return null;
	}

	@Override
	public byte[][][] getTileShapes()
	{
		return null;
	}

	@Override
	public int[][][] getTileHeights()
	{
		return null;
	}

	@Override
	public int getBaseX()
	{
		return 0;
	}

	@Override
	public int getBaseY()
	{
		return 0;
	}

	@Override
	public boolean isInstance()
	{
		return false;
	}

	@Override
	public int[][][] getInstanceTemplateChunks()
	{
		return null;
	}

	@Override
	public int[] getMapRegions()
	{
		return null;
	}

	@Override
	public byte getOverrideAmount()
	{
		return 0;
	}

	@Override
	public byte getOverrideHue()
	{
		return 0;
	}

	@Override
	public byte getOverrideSaturation()
	{
		return 0;
	}

	@Override
	public byte getOverrideLuminance()
	{
		return 0;
	}

	@Override
	public Model getSkybox()
	{
		return null;
	}
}
