# Kill XP Drop (RuneLite plugin)

Turns your XP drop purple (and optionally pops a "KILL" marker over the monster, or next to your
XP drops) when the XP you just got means your attack is going to kill the target, usually a tick
or more before the hitsplat shows up.

## How it works

- Combat XP shows up when your attack is rolled. Melee and ranged always give exactly 4 XP per
  damage across Attack/Strength/Defence/Ranged. Magic adds a base XP per spell, so for magic the
  plugin uses Hitpoints XP instead (1.33 per damage). That can be off by 1.
- When the game's boss health bar at the top of the screen is showing your target (CoX, ToA,
  Gauntlet, Nightmare, quest bosses and others), the plugin uses the exact HP from it. That HP is
  already scaled for party size and raid level.
- Otherwise remaining HP is worked out from the overhead health bar and the monster's max HP, the
  same way RuneLite's Opponent Information does. It also subtracts damage from your earlier attacks
  that hasn't landed yet (arrows or spells still in flight).
- Some monsters give bonus combat XP, which would make hits look bigger than they are. With
  "Learn NPC XP bonuses" on, the plugin compares its predictions with your real hitsplats and
  corrects itself for each monster type after about 20 damage. It goes by your last 12 hits on
  that monster, so it keeps up when bonuses change (raid party size, raid level), and starts over
  each time you enter an instance such as a raid. It forgets everything when you restart RuneLite.
- The XP drop is recolored the same way RuneLite's built-in XP Drop plugin colors drops.

## Using it with Customizable XP Drops

Customizable XP Drops hides the game's XP drops and draws its own, which this plugin can't
recolor. Turn on **Show 'KILL' near XP drops** instead: "KILL" appears on the same line as the
killing drop, right after its number, and rises and fades with it in the same font.

It works this out from Customizable XP Drops' saved settings and where its overlay is on screen
(public RuneLite APIs only, no reflection). It follows that plugin's default layout (drops drift
left, not force-centered). With other layouts, or without Customizable XP Drops, the "KILL" shows
in a box you can place yourself: hold Alt and drag it.

## Settings

| Setting | What it does |
|---|---|
| Recolor XP drop | Turns the game's XP drop the kill color |
| Kill color | Default purple (#C67BE4) |
| Show marker over target | Floating "KILL" above the monster |
| Show predicted hit with KILL | Shows the predicted damage with the KILL text, e.g. "12 KILL" |
| Marker duration (ticks) | How long the KILL text stays up |
| Show 'KILL' near XP drops | Shows KILL next to your XP drops (see above) |
| 'KILL' near XP drops: size | Font size for that text, when not matching Customizable XP Drops |
| Match Customizable XP Drops | Puts the KILL on Customizable XP Drops' own drop line |
| Flag kills on | All monsters, only ones in your list, only your slayer task, or your list plus your task |
| Monster list | NPC IDs and/or names, separated by commas or new lines (see below) |
| Only when certain | Only flags a kill if it beats the *highest* HP the health bar allows (fewer false alarms, some kills missed) |
| Learn NPC XP bonuses | Self-corrects for monsters with bonus XP |

### Monster list

Each entry is either an NPC ID (for example `3029`) or a monster name written as a regex. Names
ignore upper/lower case and must match the whole name:

- `Goblin` matches only "Goblin"
- `.*dragon` matches "Green dragon", "Black dragon" and so on
- `(Greater|Lesser) demon` matches both

Entries are split on commas, so a regex can't contain one. NPC IDs are shown by RuneLite's
developer tools, or on the OSRS Wiki page for the monster.

### Slayer task

"Only slayer task" uses RuneLite's built-in Slayer plugin to know which monsters count for your
task (including ones like Kalphite workers and soldiers, and superiors). That plugin has to be
turned on.

## Running it

Plugins that aren't on the Plugin Hub can only run in a RuneLite you launch yourself in
developer mode:

1. Install **IntelliJ IDEA Community** and a **JDK 11 or newer** (IntelliJ can download one for you).
2. Open this folder in IntelliJ as a Gradle project and let it sync. It downloads RuneLite from
   repo.runelite.net.
3. Run `src/test/java/com/killxpdrop/KillXpDropPluginTest.java`. In its run configuration, add
   `--developer-mode` to program arguments and `-ea` to VM options. Or run the Gradle task
   **runClient**, which already has both.
4. In the RuneLite that opens, turn on "Kill XP Drop" in the plugin list.

**Jagex accounts:** to log in to a client launched from IntelliJ, follow RuneLite's wiki
page "Using Jagex Accounts". It covers launching RuneLite once with `--insecure-write-credentials`
from the Jagex Launcher.

## Known limits

- **Raids and other group fights:** the plugin can't see hits your teammates have rolled that
  haven't landed yet, so "KILL" means "your hit finishes it from its HP right now". Someone else's
  hit may land first. ToB doesn't use the boss health bar, so it uses the overhead bar, whose
  max HP isn't scaled for party size there.
- Monsters with an XP bonus can give too-high predictions (false KILLs) for the first ~20 damage,
  until the plugin has learned them.

- Only works against NPCs, not players.
- Monsters with no known max HP in RuneLite get no kill check.
- Multi-target attacks (chins, barrage, venator bow) give one combined XP drop, so the prediction
  is attributed to the monster you're targeting and will be wrong.
- XP from non-combat sources on the same tick (for example a Slayer task finishing) is ignored. Combat XP from other
  sources (such as a dwarf multicannon) on the same tick would confuse it.
- If RuneLite's built-in XP Drop plugin is coloring drops too (for example by prayer), whichever
  plugin runs last wins. This plugin runs after it, so the kill color should win.
- Lining up with Customizable XP Drops copies how version 1.16.6 lays out its drops. A later
  version that changes that could shift the KILL text slightly.
