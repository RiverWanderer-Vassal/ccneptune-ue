// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.tournament.*;
import java.nio.file.*;
import java.util.*;

/**
 * The tournaments this module knows (core {@code ccue.tournament}, core v0.162.0, as Medieval's): the approved schedules
 * fetched at most once a day, else those the module was built with (ccnepue/scenarios/tournaments.txt, when the
 * scenarios bring one; there is none yet). Where the player stands is core's (Players); this class keeps what needs
 * Neptune's rules: the tournament log name and the forum post at the end of a tournament game. While no schedule names
 * Neptune, the browser shows no trace of tournaments (core v0.162.0: "Show By tournament only while players.schedules()
 * is not empty"). No Vassal here.
 */
public final class Tournaments {
  private Tournaments() {}
  static String version = "0";
  /** The game's side of the seam: scenario codes and names, side names, option keys. */
  public static final TournamentRules RULES = new TournamentRules() {
    public String game() { return "NEP"; }
    public String version() { return version; }
    public boolean hasScenario(String code) { return Scenarios.text(code) != null; }
    public String scenarioName(String code) { Scenario s = scenario(code); return s == null ? code : ScenarioBrowser.name(s); }
    public String sideName(String code, String side) { Scenario s = scenario(code); return s == null ? side : ScenarioBrowser.army(s, Side.valueOf(side)); }
    /** The settings a schedule may preset (the browser's tick boxes). */
    public boolean knowsOption(String key) { return KEYS.contains(key); }
  };
  static final Set<String> KEYS = new HashSet<>(Arrays.asList(Schedule.SECURE_DICE, Game.TOUCH_MOVE, Game.CONFIRM_ROLLS, ScenarioBrowser.PLAY_MANUAL, ScenarioBrowser.HIDDEN_HANDS, Game.OPTIONAL_RULES));
  static Scenario scenario(String code) { String t = Scenarios.text(code); try { return t == null ? null : Scenario.parse(t); } catch (RuntimeException e) { return null; } }

  /** The tournaments and this player's place in them (core ccue.tournament.Players). */
  public static final Players P = new Players("NEP", RULES, "tournaments.txt", n -> Scenarios.read("ccnepue/scenarios/" + n));
  static { P.userAgent = "CCNeptuneUltimate"; }

  /** Called once at start with the module's version and a folder of its own for fetched schedules. */
  public static void init(String moduleVersion, Path folder) { version = moduleVersion; P.init(folder); }
  /** Fetches the approved schedules if a day has passed (call off the event thread). */
  public static void refresh() { P.refresh(); }
  public static List<Schedule> schedules() { return P.schedules(); }
  public static Schedule byId(String id) { return P.byId(id); }

  /** The game's tournament schedule and option fields, or null for a game outside a tournament. */
  static Object[] of(Game g) {
    String[] f = g == null ? null : Schedule.fromOptions(g.options());
    Schedule s = f == null ? null : byId(f[0]);
    return s == null ? null : new Object[] { s, f };
  }
  /** "NT01-R1-G1-Anna-v-Bob" for a tournament game's log, or null. */
  public static String logName(Game g) {
    Object[] o = of(g); if (o == null) return null;
    Schedule s = (Schedule) o[0]; String[] f = (String[]) o[1];
    Schedule.Pair p = s.pairOf(f); if (p == null) return null;
    Schedule.Round r = s.round(f[1]);
    for (Schedule.Slot sl : s.slots(r, p.a)) if (String.valueOf(sl.game).equals(f[2])) return TournamentText.logName(s, sl);
    return null;
  }
  /** The result as players post it on the forum, once the game is over; null before, or outside a tournament. */
  public static String forumPost(Game g) {
    Object[] o = of(g); if (o == null || g.phase() != Game.Phase.OVER) return null;
    Schedule s = (Schedule) o[0];
    int[] banners = { g.banners(Side.TOP), g.banners(Side.BOTTOM) };
    int[] lost = { blocksLost(g, Side.TOP), blocksLost(g, Side.BOTTOM) };
    Schedule.Result r = s.resultOf((String[]) o[1], banners, lost);
    return r == null ? null : TournamentText.forumPost(s, RULES, r);
  }
  /** Blocks lost as tournaments count them for ties: blocks the enemy took (a ship that sailed off keeps its blocks). */
  public static int blocksLost(Game g, Side s) {
    int lost = 0;
    for (Piece p : g.pieces()) if (p.side == s && !p.isLeader()) lost += Math.max(0, (p.startBlocks > 0 ? p.startBlocks : p.blocks) - p.blocks);
    return lost;
  }
  /** A round's name in the player's language: Training, Round 1, Semi-finals, Final. */
  public static String roundLabel(String id) {
    if (id == null) return "";
    if (id.matches("R\\d+")) return I18n.t("ui.tourn.round.n", id.substring(1));
    switch (id.toLowerCase(Locale.ROOT)) {
      case "training": return I18n.t("ui.tourn.round.training");
      case "sf": return I18n.t("ui.tourn.round.sf");
      case "final": case "f": return I18n.t("ui.tourn.round.final");
      default: return id;
    }
  }
}
