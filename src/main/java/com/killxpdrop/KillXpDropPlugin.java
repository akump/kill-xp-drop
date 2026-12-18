package com.killxpdrop;

import com.google.inject.Provides;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.Skill;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.NPCManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.slayer.SlayerPlugin;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Combat XP is awarded when your attack is rolled, which is usually a tick or more before the
 * hitsplat appears. XP per damage is fixed (4 XP per damage across Attack/Strength/Defence/Ranged,
 * 1.33 Hitpoints XP per damage), so the XP drop tells us the hit before it lands. This plugin
 * compares that predicted hit to the target's remaining HP and flags hits that will kill.
 */
@Slf4j
@PluginDescriptor(
	name = "Kill XP Drop",
	description = "Recolors your XP drop when your attack is going to kill the target",
	tags = {"xp", "drop", "kill", "predict", "hit", "combat"}
)
// Loads RuneLite's Slayer plugin so its task-target list can be used for the slayer task filter
@PluginDependency(SlayerPlugin.class)
public class KillXpDropPlugin extends Plugin
{
	private static final Skill[] MELEE_RANGED_SKILLS = {Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED};

	/** How many client ticks (20ms each) around a kill prediction an XP drop still counts as "this hit". */
	private static final int DROP_WINDOW_CLIENT_TICKS = 6;
	/** Give up waiting for a predicted hit's hitsplat after this many game ticks. */
	private static final int PREDICTION_EXPIRY_TICKS = 8;
	/** Need this much total damage seen before trusting a learned XP modifier. */
	private static final int MIN_LEARN_DAMAGE = 20;
	/**
	 * Learn from only this many recent hits per monster, so the modifier follows changes (raid party
	 * size, raid level) instead of averaging everything since RuneLite started.
	 */
	private static final int LEARN_WINDOW_HITS = 12;
	/** Largest XP-per-damage ratio believed when learning. Monster XP bonuses go up to +187.5% (2.875x). */
	private static final double MAX_LEARN_RATIO = 4.0;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private KillXpDropConfig config;

	@Inject
	private NPCManager npcManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private KillXpDropOverlay overlay;

	@Inject
	private KillXpDropAreaOverlay dropAreaOverlay;

	@Inject
	private KillXpDropAttachedOverlay attachedOverlay;

	@Inject
	private MonsterFilter monsterFilter;

	// --- XP tracking ---
	private final Map<Skill, Integer> lastXp = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> tickXpDelta = new EnumMap<>(Skill.class);

	// --- XP drop widgets seen recently: widgetId -> client tick it was created ---
	private final Map<Integer, Integer> recentDrops = new HashMap<>();
	// widgets we recolored, with the color they had before
	private final Map<Integer, Integer> recoloredOriginal = new HashMap<>();
	private int clientTicks;
	private int killWindowEnd = -1;

	// --- predictions waiting for their hitsplat ---
	private final List<Prediction> inFlight = new ArrayList<>();

	// --- learned XP modifiers per NPC id: recent hits as [raw damage-from-xp, real damage] ---
	private final Map<Integer, Deque<double[]>> learned = new HashMap<>();
	// Entering an instance (a raid, most boss rooms) starts learning over: bonuses there can differ.
	private boolean wasInInstance;

	// --- markers drawn by the overlay ---
	final List<Marker> markers = new ArrayList<>();

	// --- text drawn by the drop-area overlay (read on the render thread) ---
	volatile String dropAreaText;
	volatile long dropAreaStartMillis;

	// my hitsplats this tick that had no prediction yet: NPC -> damage
	private final Map<NPC, Integer> unmatchedHitsplats = new HashMap<>();

	private NPC lastTarget;
	private int lastTargetTick;

	static final class Prediction
	{
		NPC npc;
		int npcId;
		int damage;
		double rawDamage; // damage implied by XP before any NPC modifier
		int createdTick;
		int landedTick = -1;
		int landedDamage;
	}

	static final class Marker
	{
		NPC npc;
		String text;
		Color color;
		int expireTick;
	}

	@Provides
	KillXpDropConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(KillXpDropConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		overlayManager.add(dropAreaOverlay);
		overlayManager.add(attachedOverlay);
		clientThread.invoke(this::resetXpBaseline);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		overlayManager.remove(dropAreaOverlay);
		overlayManager.remove(attachedOverlay);
		clientThread.invoke(this::restoreAllColors);
		lastXp.clear();
		tickXpDelta.clear();
		recentDrops.clear();
		recoloredOriginal.clear();
		inFlight.clear();
		markers.clear();
		dropAreaText = null;
		lastTarget = null;
	}

	private void resetXpBaseline()
	{
		lastXp.clear();
		tickXpDelta.clear();
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			for (Skill skill : Skill.values())
			{
				lastXp.put(skill, client.getSkillExperience(skill));
			}
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING || state == GameState.LOGGING_IN)
		{
			// The login burst of StatChanged events must not look like XP gains.
			lastXp.clear();
			tickXpDelta.clear();
			inFlight.clear();
			markers.clear();
			dropAreaText = null;
			lastTarget = null;
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		int xp = event.getXp();
		Integer prev = lastXp.put(skill, xp);
		if (prev == null || xp <= prev)
		{
			return;
		}
		tickXpDelta.merge(skill, xp - prev, Integer::sum);
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		clientTicks++;
		// Keep the drop map small
		if (recentDrops.size() > 32)
		{
			recentDrops.values().removeIf(t -> clientTicks - t > 100);
		}
	}

	// Lower priority = runs after other subscribers, so the built-in XP Drop plugin (which resets the
	// text color on every drop) can't overwrite our kill color.
	@Subscribe(priority = -1)
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() != ScriptID.XPDROPS_SETDROPSIZE)
		{
			return;
		}

		// Runs before the script, so its arguments are still on the stack; the first is the drop widget.
		// (Same technique RuneLite's built-in XP Drop plugin uses to recolor drops.)
		final int[] intStack = client.getIntStack();
		final int intStackSize = client.getIntStackSize();
		if (intStackSize < 4)
		{
			return;
		}
		final int widgetId = intStack[intStackSize - 4];
		recentDrops.put(widgetId, clientTicks);

		if (config.recolorXpDrop() && clientTicks <= killWindowEnd)
		{
			recolor(widgetId);
		}
		else
		{
			// The game reuses drop widgets; undo our color if this one was recolored earlier.
			restoreColor(widgetId);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		final int tick = client.getTickCount();

		// Expire old stuff
		markers.removeIf(m -> tick >= m.expireTick);
		for (Iterator<Prediction> it = inFlight.iterator(); it.hasNext(); )
		{
			Prediction p = it.next();
			if (p.landedTick >= 0 && tick > p.landedTick)
			{
				learn(p);
				it.remove();
			}
			else if (tick - p.createdTick > PREDICTION_EXPIRY_TICKS)
			{
				it.remove();
			}
		}

		boolean inInstance = client.getTopLevelWorldView().isInstance();
		if (inInstance && !wasInInstance)
		{
			learned.clear();
		}
		wasInInstance = inInstance;

		trackTarget(tick);

		try
		{
			processTickXp(tick);
		}
		finally
		{
			tickXpDelta.clear();
			unmatchedHitsplats.clear();
		}
	}

	private void processTickXp(int tick)
	{
		if (tickXpDelta.isEmpty())
		{
			return;
		}

		double raw = rawDamageFromXp();
		if (raw <= 0)
		{
			return;
		}

		NPC target = currentTarget(tick);
		if (target == null)
		{
			return;
		}

		int npcId = target.getId();
		int damage = (int) Math.round(raw / modifierFor(npcId));

		Prediction p = new Prediction();
		p.npc = target;
		p.npcId = npcId;
		p.damage = damage;
		p.rawDamage = raw;
		p.createdTick = tick;

		Integer alreadyLanded = unmatchedHitsplats.get(target);
		if (alreadyLanded != null)
		{
			// The hitsplat (and health bar update) came in this same tick, so the HP we can read
			// already includes this hit. It killed if the bar is now empty.
			p.landedTick = tick;
			p.landedDamage = alreadyLanded;
			inFlight.add(p);
			int[] hp = estimateHp(target);
			boolean kill = target.isDead() || (hp != null && hp[0] == 0);
			flag(target, damage, kill && monsterFilter.matches(target), tick);
			return;
		}

		// Damage from earlier attacks still in flight hasn't come off the health bar yet.
		int pendingDamage = 0;
		for (Prediction other : inFlight)
		{
			if (other.npc == target && other.landedTick < 0)
			{
				pendingDamage += other.damage;
			}
		}
		inFlight.add(p);

		int[] hp = estimateHp(target);
		if (hp == null)
		{
			return;
		}

		int hpToCompare = config.onlyWhenCertain() ? hp[1] : hp[0];
		boolean kill = damage > 0 && damage + pendingDamage >= hpToCompare;

		log.debug("Predicted hit {} (+{} in flight) on {} with ~{} hp (max possible {}) -> kill={}",
			damage, pendingDamage, target.getName(), hp[0], hp[1], kill);

		flag(target, damage, kill && monsterFilter.matches(target), tick);
	}

	private void flag(NPC target, int damage, boolean kill, int tick)
	{
		if (kill)
		{
			killWindowEnd = clientTicks + DROP_WINDOW_CLIENT_TICKS;
			if (config.recolorXpDrop())
			{
				// Drops created a moment before we finished adding up this tick's XP
				for (Map.Entry<Integer, Integer> e : recentDrops.entrySet())
				{
					if (clientTicks - e.getValue() <= DROP_WINDOW_CLIENT_TICKS)
					{
						recolor(e.getKey());
					}
				}
			}
			String text = config.showPredictedHit() ? damage + " KILL" : "KILL";
			if (config.showTargetMarker())
			{
				addMarker(target, text, config.killColor(), tick);
			}
			if (config.showDropAreaMarker())
			{
				dropAreaStartMillis = System.currentTimeMillis();
				dropAreaText = text;
			}
		}
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (!event.getHitsplat().isMine() || !(event.getActor() instanceof NPC))
		{
			return;
		}
		NPC npc = (NPC) event.getActor();
		int tick = client.getTickCount();

		// Attribute this hitsplat to the oldest unresolved prediction on this NPC.
		// Extra hitsplats in the same tick (scythe, dark bow, etc.) go to the same prediction.
		Prediction match = null;
		for (Prediction p : inFlight)
		{
			if (p.npc != npc)
			{
				continue;
			}
			if (p.landedTick == tick)
			{
				match = p;
				break;
			}
			if (p.landedTick < 0 && p.createdTick < tick)
			{
				match = p;
				break;
			}
		}
		if (match == null)
		{
			// Hitsplat arrived before this tick's XP was processed (common for melee)
			unmatchedHitsplats.merge(npc, event.getHitsplat().getAmount(), Integer::sum);
			return;
		}
		match.landedTick = tick;
		match.landedDamage += event.getHitsplat().getAmount();
	}

	/** Called once a prediction's hitsplats are all in: learn this NPC's XP-per-damage ratio. */
	private void learn(Prediction p)
	{
		if (!config.learnXpModifiers() || p.landedDamage <= 0)
		{
			return;
		}
		double ratio = p.rawDamage / p.landedDamage;
		// Ignore implausible pairings (e.g. a hitsplat from a different attack)
		if (ratio >= 0.9 && ratio <= MAX_LEARN_RATIO)
		{
			Deque<double[]> hits = learned.computeIfAbsent(p.npcId, k -> new ArrayDeque<>());
			hits.addLast(new double[]{p.rawDamage, p.landedDamage});
			while (hits.size() > LEARN_WINDOW_HITS)
			{
				hits.removeFirst();
			}
		}
	}

	/** Damage implied by this tick's combat XP, before any NPC-specific XP bonus. */
	private double rawDamageFromXp()
	{
		int magic = tickXpDelta.getOrDefault(Skill.MAGIC, 0);
		int meleeRanged = 0;
		for (Skill s : MELEE_RANGED_SKILLS)
		{
			meleeRanged += tickXpDelta.getOrDefault(s, 0);
		}
		int hitpoints = tickXpDelta.getOrDefault(Skill.HITPOINTS, 0);

		if (magic == 0 && meleeRanged > 0)
		{
			// Melee and ranged always give 4 XP per damage in total across these skills (exact integers).
			return meleeRanged / 4.0;
		}
		if (hitpoints > 0)
		{
			// Magic has a base XP per spell, so use Hitpoints: 1.33 XP per damage. Can be off by 1.
			return hitpoints * 0.75;
		}
		return 0;
	}

	private double modifierFor(int npcId)
	{
		Deque<double[]> hits = learned.get(npcId);
		if (hits == null)
		{
			return 1.0;
		}
		double raw = 0;
		double real = 0;
		for (double[] h : hits)
		{
			raw += h[0];
			real += h[1];
		}
		return real < MIN_LEARN_DAMAGE ? 1.0 : raw / real;
	}

	private void trackTarget(int tick)
	{
		Player local = client.getLocalPlayer();
		if (local == null)
		{
			return;
		}
		Actor interacting = local.getInteracting();
		if (interacting instanceof NPC)
		{
			lastTarget = (NPC) interacting;
			lastTargetTick = tick;
		}
	}

	private NPC currentTarget(int tick)
	{
		Player local = client.getLocalPlayer();
		if (local != null && local.getInteracting() instanceof NPC)
		{
			return (NPC) local.getInteracting();
		}
		// You can stop interacting the same tick your attack goes out; allow a short grace period.
		if (lastTarget != null && tick - lastTargetTick <= 2)
		{
			return lastTarget;
		}
		return null;
	}

	/**
	 * Exact HP from the game's boss health bar at the top of the screen (CoX, ToA, Gauntlet, Nightmare,
	 * quest bosses and others), if it is showing this NPC. Unlike the overhead health bar, this is exact
	 * and already scaled for party size and raid level. Same check as RuneLite's Opponent Information.
	 *
	 * @return {current, current}, or null if the boss bar isn't tracking this NPC.
	 */
	private int[] bossBarHp(NPC npc)
	{
		if (client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) != 0)
		{
			return null;
		}
		int hudNpcId = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		if (hudNpcId == -1)
		{
			return null;
		}
		boolean same = hudNpcId == npc.getId()
			|| (npc.getComposition() != null && hudNpcId == npc.getComposition().getId());
		if (!same)
		{
			return null;
		}
		int maxHp = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		if (maxHp <= 0)
		{
			return null;
		}
		int hp = Math.max(0, client.getVarbitValue(VarbitID.HPBAR_HUD_HP));
		return new int[]{hp, hp};
	}

	/**
	 * @return {best estimate, highest possible} current HP, or null if the max HP is unknown.
	 * Same health-bar math as RuneLite's Opponent Information plugin.
	 */
	private int[] estimateHp(NPC npc)
	{
		int[] exact = bossBarHp(npc);
		if (exact != null)
		{
			return exact;
		}

		Integer maxHpObj = npcManager.getHealth(npc.getId());
		if (maxHpObj == null || maxHpObj <= 0)
		{
			return null;
		}
		int maxHp = maxHpObj;
		int ratio = npc.getHealthRatio();
		int scale = npc.getHealthScale();

		if (ratio < 0 || scale <= 0)
		{
			// No health bar showing yet: assume full HP.
			return new int[]{maxHp, maxHp};
		}
		if (ratio == 0)
		{
			return new int[]{0, 0};
		}

		int minHealth = 1;
		int maxHealth;
		if (scale > 1)
		{
			if (ratio > 1)
			{
				minHealth = (maxHp * (ratio - 1) + scale - 2) / (scale - 1);
			}
			maxHealth = (maxHp * ratio - 1) / (scale - 1);
			if (maxHealth > maxHp)
			{
				maxHealth = maxHp;
			}
		}
		else
		{
			maxHealth = maxHp;
		}
		int estimate = (minHealth + maxHealth + 1) / 2;
		return new int[]{estimate, maxHealth};
	}

	private void addMarker(NPC npc, String text, Color color, int tick)
	{
		markers.removeIf(m -> m.npc == npc);
		Marker m = new Marker();
		m.npc = npc;
		m.text = text;
		m.color = color;
		m.expireTick = tick + config.markerTicks();
		markers.add(m);
	}

	private Widget dropText(int widgetId)
	{
		Widget drop = client.getWidget(widgetId);
		if (drop == null)
		{
			return null;
		}
		Widget[] children = drop.getChildren();
		if (children == null || children.length == 0 || children[0] == null)
		{
			return null;
		}
		// Child 0 is the XP text; the rest are skill icons.
		return children[0];
	}

	private void recolor(int widgetId)
	{
		Widget text = dropText(widgetId);
		if (text == null)
		{
			return;
		}
		int killRgb = config.killColor().getRGB() & 0xFFFFFF;
		if (text.getTextColor() != killRgb)
		{
			recoloredOriginal.putIfAbsent(widgetId, text.getTextColor());
		}
		text.setTextColor(killRgb);
	}

	private void restoreColor(int widgetId)
	{
		Integer original = recoloredOriginal.remove(widgetId);
		if (original == null)
		{
			return;
		}
		Widget text = dropText(widgetId);
		// Only restore if nobody else (e.g. the built-in XP Drop plugin) has set a color since.
		if (text != null && text.getTextColor() == (config.killColor().getRGB() & 0xFFFFFF))
		{
			text.setTextColor(original);
		}
	}

	private void restoreAllColors()
	{
		for (Integer id : new ArrayList<>(recoloredOriginal.keySet()))
		{
			restoreColor(id);
		}
		recoloredOriginal.clear();
	}
}
