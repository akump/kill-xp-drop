package com.killxpdrop;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(KillXpDropConfig.GROUP)
public interface KillXpDropConfig extends Config
{
	String GROUP = "killxpdrop";

	@ConfigItem(
		keyName = "recolorXpDrop",
		name = "Recolor XP drop",
		description = "Recolor the game's own XP drop when the hit will kill. Has no effect on drops drawn "
			+ "by other plugins such as Customizable XP Drops; use the target marker with those.",
		position = 1
	)
	default boolean recolorXpDrop()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "killColor",
		name = "Kill color",
		description = "Color used when the hit will kill the target",
		position = 2
	)
	default Color killColor()
	{
		return new Color(0xC6, 0x7B, 0xE4); // #C67BE4
	}

	@ConfigItem(
		keyName = "showTargetMarker",
		name = "Show marker over target",
		description = "Show a floating 'KILL' (or the predicted hit) above the target",
		position = 3
	)
	default boolean showTargetMarker()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showPredictedHit",
		name = "Show predicted hit with KILL",
		description = "Show the predicted damage next to the KILL text, e.g. '12 KILL'",
		position = 4
	)
	default boolean showPredictedHit()
	{
		return false;
	}

	@Range(min = 1, max = 10)
	@ConfigItem(
		keyName = "markerTicks",
		name = "Marker duration (ticks)",
		description = "How many game ticks the marker stays up",
		position = 6
	)
	default int markerTicks()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "showDropAreaMarker",
		name = "Show 'KILL' near XP drops",
		description = "Show a 'KILL' text in a fixed spot (top right by default, near the XP drops). "
			+ "Hold Alt and drag it to move it next to your XP drops. Useful with Customizable XP Drops.",
		position = 9
	)
	default boolean showDropAreaMarker()
	{
		return false;
	}

	@Range(min = 1, max = 30)
	@ConfigItem(
		keyName = "dropAreaFontSize",
		name = "'KILL' near XP drops: size",
		description = "Font size of the 'KILL' text shown near the XP drops "
			+ "(ignored while matching Customizable XP Drops, which uses its font)",
		position = 10
	)
	default int dropAreaFontSize()
	{
		return 16;
	}

	@ConfigItem(
		keyName = "matchCustomizableXpDrops",
		name = "Match Customizable XP Drops",
		description = "When Customizable XP Drops is on, put 'KILL' on the same line as its killing drop, "
			+ "right after the number, moving and fading with it.",
		position = 11
	)
	default boolean matchCustomizableXpDrops()
	{
		return true;
	}

	@ConfigItem(
		keyName = "onlyWhenCertain",
		name = "Only when certain",
		description = "Only flag a kill when the predicted hit beats the HIGHEST HP the target could have "
			+ "(health bars are approximate). Off = use the best HP estimate.",
		position = 7
	)
	default boolean onlyWhenCertain()
	{
		return false;
	}

	@ConfigItem(
		keyName = "learnXpModifiers",
		name = "Learn NPC XP bonuses",
		description = "Some monsters give bonus combat XP. Learn each monster's XP-per-damage ratio "
			+ "by comparing predictions with the real hitsplats.",
		position = 8
	)
	default boolean learnXpModifiers()
	{
		return true;
	}
}
