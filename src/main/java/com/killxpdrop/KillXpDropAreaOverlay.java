package com.killxpdrop;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.inject.Inject;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Shows "KILL" in a movable spot near the XP drops (Alt + drag to place it).
 *
 * Not used when "KILL" can be drawn on Customizable XP Drops' own drop line
 * ({@link KillXpDropAttachedOverlay}). Otherwise, if Customizable XP Drops is on with a layout we can't
 * follow, it still copies that plugin's motion, fade and font; with neither, it shows still text that fades.
 */
class KillXpDropAreaOverlay extends Overlay
{
	/** Ms per game tick: how long the still text stays up. */
	private static final int TICK_MILLIS = 600;
	/** Sample text used to size the overlay box, so it stays draggable even when empty. */
	private static final String SIZING_TEXT = "999 KILL";

	private final KillXpDropPlugin plugin;
	private final KillXpDropConfig config;
	private final CustomizableXpDropsLink cxd;

	@Inject
	KillXpDropAreaOverlay(KillXpDropPlugin plugin, KillXpDropConfig config, CustomizableXpDropsLink cxd)
	{
		this.plugin = plugin;
		this.config = config;
		this.cxd = cxd;
		setPosition(OverlayPosition.TOP_RIGHT);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showDropAreaMarker() || cxd.canAttach())
		{
			return null;
		}

		CustomizableXpDropsLink.Style s = cxd.style();
		Font previousFont = graphics.getFont();
		Object previousAa = graphics.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);

		graphics.setFont(s != null
			? s.font
			: FontManager.getRunescapeBoldFont().deriveFont((float) config.dropAreaFontSize()));
		if (s == null || s.builtInFont)
		{
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		}
		FontMetrics fm = graphics.getFontMetrics();
		// +1 for the shadow offset. The box marks where the text starts; it may then move outside it.
		Dimension size = new Dimension(fm.stringWidth(SIZING_TEXT) + 1, fm.getHeight() + 1);

		String text = plugin.dropAreaText;
		if (text != null)
		{
			long elapsed = System.currentTimeMillis() - plugin.dropAreaStartMillis;
			float dx = 0;
			float dy = 0;
			float alpha;
			boolean shadow = true;
			boolean done;

			if (s != null)
			{
				float frame = elapsed / CustomizableXpDropsLink.FRAME_MILLIS;
				done = frame >= s.framesPerDrop;
				dx = s.xOffset(frame);
				dy = s.yOffset(frame);
				alpha = s.alpha(frame);
				shadow = s.shadow;
			}
			else
			{
				long duration = (long) config.markerTicks() * TICK_MILLIS;
				done = elapsed >= duration;
				float fadeStart = duration * 0.6f;
				alpha = elapsed <= fadeStart ? 1f : 1f - (elapsed - fadeStart) / (duration - fadeStart);
			}

			if (done)
			{
				plugin.dropAreaText = null;
			}
			else
			{
				Color color = config.killColor();
				int a = Math.max(0, Math.min(255, Math.round(color.getAlpha() * alpha)));
				int x = Math.round(dx);
				int y = fm.getAscent() + Math.round(dy);
				if (shadow)
				{
					graphics.setColor(new Color(0, 0, 0, a));
					graphics.drawString(text, x + 1, y + 1);
				}
				graphics.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), a));
				graphics.drawString(text, x, y);
			}
		}

		graphics.setFont(previousFont);
		if (previousAa != null)
		{
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, previousAa);
		}
		// Always report a size, so the box can be found and dragged (Alt) even with no text showing.
		return size;
	}
}
