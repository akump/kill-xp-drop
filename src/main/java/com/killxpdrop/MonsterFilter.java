package com.killxpdrop;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.client.plugins.slayer.SlayerPluginService;
import net.runelite.client.util.Text;

/**
 * Decides which monsters the plugin flags kills on: all of them, ones in the user's list (NPC IDs or
 * name regexes), current slayer task monsters, or the list plus the task.
 */
@Slf4j
@Singleton
class MonsterFilter
{
	private final KillXpDropConfig config;
	private final SlayerPluginService slayer;

	// Parsed form of the monster list, rebuilt when the setting's text changes
	private String parsedFrom;
	private final Set<Integer> ids = new HashSet<>();
	private final List<Pattern> names = new ArrayList<>();

	@Inject
	MonsterFilter(KillXpDropConfig config, SlayerPluginService slayer)
	{
		this.config = config;
		this.slayer = slayer;
	}

	boolean matches(NPC npc)
	{
		switch (config.monsterFilter())
		{
			case LIST:
				return inList(npc);
			case SLAYER_TASK:
				return onTask(npc);
			case LIST_OR_SLAYER_TASK:
				return inList(npc) || onTask(npc);
			case ALL:
			default:
				return true;
		}
	}

	private boolean onTask(NPC npc)
	{
		// The Slayer plugin keeps the list of nearby NPCs that count for the current task.
		List<NPC> targets = slayer.getTargets();
		return targets != null && targets.contains(npc);
	}

	private boolean inList(NPC npc)
	{
		parse(config.monsterList());

		NPCComposition transformed = npc.getTransformedComposition();
		if (ids.contains(npc.getId()) || (transformed != null && ids.contains(transformed.getId())))
		{
			return true;
		}

		String name = transformed != null ? transformed.getName() : npc.getName();
		if (name == null)
		{
			return false;
		}
		name = Text.removeTags(name).replace(' ', ' ').trim();
		for (Pattern p : names)
		{
			if (p.matcher(name).matches())
			{
				return true;
			}
		}
		return false;
	}

	private void parse(String text)
	{
		if (text == null)
		{
			text = "";
		}
		if (text.equals(parsedFrom))
		{
			return;
		}
		parsedFrom = text;
		ids.clear();
		names.clear();

		for (String entry : text.split("[,\\n]"))
		{
			entry = entry.trim();
			if (entry.isEmpty())
			{
				continue;
			}
			if (entry.matches("\\d+"))
			{
				try
				{
					ids.add(Integer.parseInt(entry));
				}
				catch (NumberFormatException ignored)
				{
					// too big to be an NPC ID
				}
				continue;
			}
			try
			{
				names.add(Pattern.compile(entry, Pattern.CASE_INSENSITIVE));
			}
			catch (PatternSyntaxException e)
			{
				log.debug("Monster list entry '{}' isn't a valid regex, matching it as plain text", entry);
				names.add(Pattern.compile(Pattern.quote(entry), Pattern.CASE_INSENSITIVE));
			}
		}
	}
}
