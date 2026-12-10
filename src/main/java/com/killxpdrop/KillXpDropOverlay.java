package com.killxpdrop;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Point;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/** Draws the floating "KILL" / predicted-hit text above the target. */
class KillXpDropOverlay extends Overlay
{
	private final KillXpDropPlugin plugin;
	private final KillXpDropConfig config;

	@Inject
	KillXpDropOverlay(KillXpDropPlugin plugin, KillXpDropConfig config)
	{
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showTargetMarker() || plugin.markers.isEmpty())
		{
			return null;
		}

		Font previous = graphics.getFont();
		graphics.setFont(FontManager.getRunescapeBoldFont());

		for (KillXpDropPlugin.Marker m : plugin.markers)
		{
			Point p = m.npc.getCanvasTextLocation(graphics, m.text, m.npc.getLogicalHeight() + 60);
			if (p != null)
			{
				OverlayUtil.renderTextLocation(graphics, p, m.text, m.color);
			}
		}

		graphics.setFont(previous);
		return null;
	}
}
