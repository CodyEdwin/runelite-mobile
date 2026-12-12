package net.runelite.hiddenexamine;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Shape;
import java.awt.Stroke;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

final class HiddenExamineOverlay extends Overlay
{
	private final HiddenExaminePlugin plugin;
	private final Client client;
	private final HiddenExamineConfig config;

	HiddenExamineOverlay(HiddenExaminePlugin plugin, Client client, HiddenExamineConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.client = client;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(PRIORITY_LOW);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Color color = plugin.color();
		Color fill = new Color(color.getRed(), color.getGreen(), color.getBlue(), 40);
		Stroke stroke = new BasicStroke(Math.max(1, config.borderWidth()));
		graphics.setFont(FontManager.getRunescapeFont());

		for (TileObject object : new java.util.ArrayList<>(plugin.candidates()))
		{
			if (object.getPlane() != client.getPlane())
			{
				continue;
			}
			if (config.highlightHull())
			{
				renderHull(graphics, object, color, fill, stroke);
			}
			if (config.highlightTile())
			{
				Polygon tile = object.getCanvasTilePoly();
				if (tile != null)
				{
					OverlayUtil.renderPolygon(graphics, tile, color, fill, stroke);
				}
			}
			if (config.showNames())
			{
				String label = plugin.displayName(object);
				Point point = object.getCanvasTextLocation(graphics, label, 0);
				if (point == null)
				{
					point = object.getCanvasLocation();
				}
				if (point != null)
				{
					OverlayUtil.renderTextLocation(graphics, point, label, color);
				}
			}
		}
		return null;
	}

	private void renderHull(Graphics2D graphics, TileObject object, Color color, Color fill, Stroke stroke)
	{
		Shape hull = null;
		Shape hull2 = null;
		if (object instanceof GameObject)
		{
			hull = ((GameObject) object).getConvexHull();
		}
		else if (object instanceof WallObject)
		{
			hull = ((WallObject) object).getConvexHull();
			hull2 = ((WallObject) object).getConvexHull2();
		}
		else if (object instanceof DecorativeObject)
		{
			hull = ((DecorativeObject) object).getConvexHull();
			hull2 = ((DecorativeObject) object).getConvexHull2();
		}
		else if (object instanceof GroundObject)
		{
			hull = ((GroundObject) object).getConvexHull();
		}
		if (hull != null)
		{
			OverlayUtil.renderPolygon(graphics, hull, color, fill, stroke);
		}
		if (hull2 != null)
		{
			OverlayUtil.renderPolygon(graphics, hull2, color, fill, stroke);
		}
		if (hull == null && hull2 == null)
		{
			Shape clickbox = object.getClickbox();
			if (clickbox != null)
			{
				OverlayUtil.renderPolygon(graphics, clickbox, color, fill, stroke);
			}
		}
	}
}
