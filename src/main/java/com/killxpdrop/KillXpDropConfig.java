package com.killxpdrop;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup(KillXpDropConfig.GROUP)
public interface KillXpDropConfig extends Config
{
	String GROUP = "killxpdrop";

	@ConfigSection(
		name = "Which monsters",
		description = "Only flag kills on some monsters",
		position = 50
	)
	String monstersSection = "monsters";

	enum MonsterFilterMode
	{
		ALL("All monsters"),
		LIST("Only listed monsters"),
		SLAYER_TASK("Only slayer task"),
		LIST_OR_SLAYER_TASK("Listed or slayer task");

		private final String label;

		MonsterFilterMode(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
		keyName = "monsterFilter",
		name = "Flag kills on",
		description = "Which monsters to flag kills on. Slayer task needs RuneLite's Slayer plugin turned on.",
		section = monstersSection,
		position = 51
	)
	default MonsterFilterMode monsterFilter()
	{
		return MonsterFilterMode.ALL;
	}

	@ConfigItem(
		keyName = "monsterList",
		name = "Monster list",
		description = "<html>Monsters to flag, separated by commas or new lines. Each one is either:<br>"
			+ "- an NPC ID, e.g. 3029<br>"
			+ "- a name as a regex, case-insensitive, matching the whole name:<br>"
			+ "&nbsp;&nbsp;Goblin, .*dragon, (Greater|Lesser) demon<br>"
			+ "Regexes can't contain commas.</html>",
		section = monstersSection,
		position = 52
	)
	default String monsterList()
	{
		return "";
	}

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
