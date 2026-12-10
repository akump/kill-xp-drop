package com.killxpdrop;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws "KILL" on the same line as Customizable XP Drops' killing drop, right after its text, and moves
 * and fades with it. Works out the drop's position the same way that plugin lays out its drops, from its
 * overlay's on-screen box and its settings.
 *
 * Handles its default layout (drops drift left, not force-centered), where each drop's text is
 * right-aligned to the right edge of its overlay box. Other layouts use the movable box instead
 * ({@link KillXpDropAreaOverlay}).
 */
class KillXpDropAttachedOverlay extends Overlay
{
	private final KillXpDropPlugin plugin;
	private final KillXpDropConfig config;
	private final CustomizableXpDropsLink cxd;

	@Inject
	KillXpDropAttachedOverlay(KillXpDropPlugin plugin, KillXpDropConfig config, CustomizableXpDropsLink cxd)
	{
		this.plugin = plugin;
		this.config = config;
		this.cxd = cxd;
		setPosition(OverlayPosition.DYNAMIC);
		// Same layer as Customizable XP Drops, so widgets cover both the same way
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		String text = plugin.dropAreaText;
		if (!config.showDropAreaMarker() || text == null || !cxd.canAttach())
		{
			return null;
		}
		CustomizableXpDropsLink.Style s = cxd.style();
		Rectangle box = cxd.overlayBounds();
		if (s == null || box == null)
		{
			return null;
		}

		float frame = (System.currentTimeMillis() - plugin.dropAreaStartMillis) / CustomizableXpDropsLink.FRAME_MILLIS;
		if (frame >= s.framesPerDrop)
		{
			plugin.dropAreaText = null;
			return null;
		}

		Object previousAa = graphics.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
		graphics.setFont(s.font);
		if (s.builtInFont)
		{
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		}
		FontMetrics fm = graphics.getFontMetrics();

		// Its overlay box: room for the widest number plus the distance a drop drifts.
		int width = fm.stringWidth(CustomizableXpDropsLink.WIDTH_SAMPLE)
			+ (int) Math.abs(s.framesPerDrop * s.xPixelsPerSecond / 50f);
		int height = fm.getHeight() + (int) Math.abs(s.framesPerDrop * s.yPixelsPerSecond / 50f);

		float xOffset = s.xOffset(frame);
		float yOffset = s.yOffset(frame);
		// Baseline of the drop's text, as it computes it
		int baseline = s.up
			? (int) (height + yOffset + fm.getMaxAscent() - fm.getHeight())
			: (int) (yOffset + fm.getMaxAscent());
		// The drop's text ends at the right edge of the box (plus its drift); "KILL" follows after a space.
		int x = box.x + (int) (width + xOffset) + fm.charWidth(' ');
		int y = box.y + baseline;

		Color color = config.killColor();
		int a = Math.max(0, Math.min(255, Math.round(color.getAlpha() * s.alpha(frame))));
		if (s.shadow)
		{
			graphics.setColor(new Color(0, 0, 0, a));
			graphics.drawString(text, x + 1, y + 1);
		}
		graphics.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), a));
		graphics.drawString(text, x, y);

		if (previousAa != null)
		{
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, previousAa);
		}
		return null;
	}
}
