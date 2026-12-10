package com.killxpdrop;

import java.awt.Font;
import java.awt.Rectangle;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.FontType;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Reads how the Customizable XP Drops plugin draws its drops, using only public RuneLite APIs: its
 * saved settings (ConfigManager) and its overlay's on-screen box (OverlayManager). No reflection.
 *
 * The animation and layout constants below match Customizable XP Drops 1.16.6.
 */
@Singleton
class CustomizableXpDropsLink
{
	static final String GROUP = "CustomizableXPDrops";
	/** It advances drops at 50 frames per second. */
	static final float FRAME_MILLIS = 20f;
	/** It fades drops over the last 34% of their frames. */
	static final float FADE_START = 0.66f;
	/** It sizes its overlay box to fit this text, plus the distance a drop drifts. */
	static final String WIDTH_SAMPLE = "###,###,###";

	private static final long REFRESH_MILLIS = 1000;

	private final ConfigManager configManager;
	private final OverlayManager overlayManager;
	private final KillXpDropConfig config;

	private Style cached;
	private Overlay cachedOverlay;
	private long readMillis;

	@Inject
	CustomizableXpDropsLink(ConfigManager configManager, OverlayManager overlayManager, KillXpDropConfig config)
	{
		this.configManager = configManager;
		this.overlayManager = overlayManager;
		this.config = config;
	}

	static final class Style
	{
		Font font;
		boolean builtInFont;
		/** Signed: negative = drifting left / rising. */
		float xPixelsPerSecond;
		float yPixelsPerSecond;
		boolean left;
		boolean up;
		boolean forceCentered;
		int framesPerDrop;
		boolean fadeOut;
		boolean shadow;

		float xOffset(float frame)
		{
			return frame * xPixelsPerSecond / 50f;
		}

		float yOffset(float frame)
		{
			return frame * yPixelsPerSecond / 50f;
		}

		/** Opacity 0..1 at this frame, as Customizable XP Drops computes it. */
		float alpha(float frame)
		{
			int fadeStart = (int) (FADE_START * framesPerDrop);
			int fadeFrames = framesPerDrop - fadeStart;
			if (!fadeOut || frame <= fadeStart || fadeFrames <= 0)
			{
				return 1f;
			}
			return 1f - Math.min(1f, (frame - fadeStart) / fadeFrames);
		}
	}

	/** Its drop style, or null if it isn't in use (or matching is turned off). Refreshed once a second. */
	Style style()
	{
		refresh();
		return cached;
	}

	/**
	 * Its XP drop overlay's on-screen box, or null if it isn't found / not drawn yet. Only meaningful when
	 * {@link #style()} is not null.
	 */
	Rectangle overlayBounds()
	{
		refresh();
		if (cachedOverlay == null)
		{
			return null;
		}
		Rectangle b = cachedOverlay.getBounds();
		return b == null || b.width <= 0 || b.height <= 0 ? null : b;
	}

	/** True when the 'KILL' can be put on the drop's own line (the layout we know how to follow). */
	boolean canAttach()
	{
		Style s = style();
		return s != null && s.left && !s.forceCentered && overlayBounds() != null;
	}

	private void refresh()
	{
		long now = System.currentTimeMillis();
		if (now - readMillis < REFRESH_MILLIS)
		{
			return;
		}
		readMillis = now;
		cached = readStyle();
		cachedOverlay = cached == null ? null : findOverlay();
	}

	private Overlay findOverlay()
	{
		AtomicReference<Overlay> found = new AtomicReference<>();
		// anyMatch is the public way to look through the registered overlays.
		overlayManager.anyMatch(o ->
		{
			if ("XpDropOverlay".equals(o.getName())
				&& o.getPlugin() != null
				&& "CustomizableXpDropsPlugin".equals(o.getPlugin().getClass().getSimpleName()))
			{
				found.set(o);
				return true;
			}
			return false;
		});
		return found.get();
	}

	private Style readStyle()
	{
		if (!config.matchCustomizableXpDrops()
			|| !"true".equals(configManager.getConfiguration("runelite", "customizablexpdropsplugin"))
			|| "false".equals(configManager.getConfiguration(GROUP, "useCustomizableXpDrops")))
		{
			return null;
		}
		Style s = new Style();
		s.framesPerDrop = intSetting("framesPerDrop", 0);
		if (s.framesPerDrop <= 0)
		{
			return null;
		}
		s.left = "LEFT".equals(configManager.getConfiguration(GROUP, "xDirection"));
		s.up = !"DOWN".equals(configManager.getConfiguration(GROUP, "yDirection"));
		s.xPixelsPerSecond = (s.left ? -1 : 1) * intSetting("xPixelsPerSecond", 0);
		s.yPixelsPerSecond = (s.up ? -1 : 1) * intSetting("yPixelsPerSecond", 0);
		s.forceCentered = "true".equals(configManager.getConfiguration(GROUP, "xpDropForceCentered"));
		s.fadeOut = !"false".equals(configManager.getConfiguration(GROUP, "fadeOut"));
		String background = configManager.getConfiguration(GROUP, "xpDropBackground");
		s.shadow = background == null || "SHADOW".equals(background);

		FontType fontType = null;
		try
		{
			fontType = configManager.getConfiguration(GROUP, "xpDropFontType", FontType.class);
		}
		catch (RuntimeException ignored)
		{
			// unreadable font setting: fall back below
		}
		if (fontType == null || fontType.getFamily() == null)
		{
			fontType = FontType.REGULAR;
		}
		// Same choice it makes: its bold RuneScape font for "RuneScape" + bold.
		boolean runescape = FontManager.getRunescapeFont().getFamily().equals(fontType.getFamily());
		if (runescape && fontType.isBold())
		{
			s.font = FontManager.getRunescapeBoldFont().deriveFont(
				fontType.isItalic() ? Font.ITALIC : Font.PLAIN, (float) fontType.getSize());
		}
		else
		{
			s.font = fontType.getFont();
		}
		s.builtInFont = FontManager.getBuiltInFonts().contains(s.font.getFamily());
		return s;
	}

	private int intSetting(String key, int fallback)
	{
		try
		{
			String v = configManager.getConfiguration(GROUP, key);
			return v == null ? fallback : Integer.parseInt(v.trim());
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}
}
