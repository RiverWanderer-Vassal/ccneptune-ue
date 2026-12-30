// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Side;
import ccnepue.engine.Decision;
import ccnepue.engine.Game;
import ccnepue.engine.Scenario;
import java.awt.Container;
import java.awt.Window;
import java.util.*;
import javax.swing.JDialog;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The First battle path for Neptune (core StartHere, standard "First battle path", v0.146.0 / v0.150.0, as CCN UE's
 * FirstBattle): the Start Screen's <b>Start here</b> opens one step, a first battle against the computer from the
 * battles Neptune has, a side drawn at random; that battle shows a hint for each step of the player's turn in a small
 * window of its own beside the game (never in the question strip: the battlefield keeps its size). Neptune has no rules
 * lessons or module course, so only the battle step shows (core StartHere.Host rulesStep/moduleStep false). Both end
 * once the player has finished a battle against the computer, or says not to show Start here again.
 */
public final class FirstBattle {
  private FirstBattle() {}

  /** The starter battles by core's rule (StartHere.starters, core v0.167.0): Neptune's own battles that play as published
   *  against the computer, never a tournament round, the smallest first (size = banners to win, then ships). Only small
   *  ones (six banners or fewer; review of 30 Dec 2026: Ecnomus, ten banners, is no first battle). No box is needed and
   *  no balance is known, so every battle counts as owned and as even as the next. */
  public static List<Scenario> starters(Collection<Scenario> all) {
    Set<String> rounds = new HashSet<>();
    for (ccue.tournament.Schedule t : Tournaments.schedules()) for (ccue.tournament.Schedule.Round r : t.rounds) rounds.add(r.scenario);
    Map<String, Scenario> by = new LinkedHashMap<>();
    List<ccue.ui.StartHere.Candidate> c = new ArrayList<>();
    for (Scenario s : all) {
      if (!s.code.startsWith("N") || s.banners > 6) continue;
      by.put(s.code, s);
      c.add(new ccue.ui.StartHere.Candidate(s.code, label(s), s.ready(), rounds.contains(s.code), true, s.banners * 100 + s.units.size(), 0.5));
    }
    List<Scenario> l = new ArrayList<>();
    for (ccue.ui.StartHere.Starter st : ccue.ui.StartHere.starters(c, null, 3)) l.add(by.get(st.code));
    return l;
  }
  static String label(Scenario s) { return "<html><b>" + BattleNotes.esc(ScenarioBrowser.name(s)) + "</b> &nbsp;·&nbsp; " + I18n.t("ui.first.scenario", s.banners) + "</html>"; }

  /** What the Start here window needs from the module. */
  public static final class Host {
    public Collection<Scenario> scenarios = new ArrayList<>();
    /** Open the scenario browser on this starter, a side at random, against the computer. */
    public Consumer<String> play = c -> { };
    /** Start this starter's battle at once, a side at random, against the computer (core StartHere.Host.start, v0.167.0). */
    public Consumer<String> start;
    public BooleanSupplier hintsOn = () -> true;
    public Consumer<Boolean> setHints = v -> { };
    /** "Don't show Start here again". */
    public Runnable never = () -> { };
  }

  /** The Start Screen's Start here button framed in gold (core StartHere.goldFrame). */
  public static void goldFrame(Container page, String label) { ccue.ui.StartHere.goldFrame(page, label); }

  /** The Start here window (one at a time): the battle step alone. */
  public static JDialog show(Window owner, Host h) {
    ccue.ui.StartHere.Host c = new ccue.ui.StartHere.Host();
    c.words = I18n::t; c.rulesStep = false; c.moduleStep = false;
    List<ccue.ui.StartHere.Starter> st = new ArrayList<>();
    for (Scenario s : starters(h.scenarios)) st.add(new ccue.ui.StartHere.Starter(s.code, label(s)));
    c.starters = st; c.play = h.play; c.start = h.start; c.hintsOn = h.hintsOn; c.setHints = h.setHints; c.never = h.never; c.windowKey = "ccnep.firstBattle";
    return ccue.ui.StartHere.show(owner, c);
  }

  // ------------------------------------------------------------------ the hints in the first battles (core StartHere.Hints)

  /** The hint for the step the game is at, as this screen's player sees it: the goal, then what to do now. */
  public static String text(Game g, Side me) {
    Decision d = g.decision();
    String now;
    if (g.phase() == Game.Phase.OVER || d != null && d.kind == Decision.Kind.GAME_OVER) now = I18n.t("ui.first.hint.OVER");
    else if (d == null || me == null || d.side != me) now = I18n.t("ui.first.hint.WAIT");
    else {
      String k = "ui.first.hint." + d.kind.name();
      now = I18n.has(k) ? I18n.t(k) : I18n.t("ui.first.hint.OTHER");
    }
    return "<span style='color:#6b5a37'>" + I18n.t("ui.first.goal", g.bannersNeeded(me == null ? Side.BOTTOM : me)) + "</span><br><br>" + now;
  }

  static ccue.ui.StartHere.Hints current;
  static Game lastGame;
  /** The module's game and side, for the hint window to follow. */
  public static Supplier<Game> currentGame; public static Supplier<Side> mySide;

  /**
   * Called five times a second by the module: opens the hint window when a battle against the computer is on screen,
   * the player has not finished one yet and hints are on; once a game, so Hide keeps it closed for that game. It
   * follows the game by its first action, not the object (the module rebuilds its Game at Back and Reset).
   */
  public static void watch(Window owner, Game g, Side me, boolean againstComputer, Runnable onOver, Runnable stopAll) {
    if (g == null || !againstComputer || me == null || owner == null || !owner.isShowing()) return;
    if (current != null || lastGame != null && same(g, lastGame)) return;
    lastGame = g;
    Game[] forGame = { g };
    ccue.ui.StartHere.Hints[] h = new ccue.ui.StartHere.Hints[1];
    h[0] = new ccue.ui.StartHere.Hints(owner, I18n::t, () -> {
      Game now = currentGame == null ? null : currentGame.get();
      if (now == null || forGame[0] != null && !same(now, forGame[0])) return null;
      forGame[0] = now;
      return text(now, mySide == null ? null : mySide.get());
    }, () -> forGame[0] != null && forGame[0].phase() == Game.Phase.OVER, onOver, stopAll, "ccnep.battleLog", () -> { if (current == h[0]) current = null; });
    current = h[0];
    current.start();
  }
  /** The same game: the same object, or a rebuild of it (the same scenario and first action). */
  static boolean same(Game a, Game b) {
    if (a == b) return true;
    if (a == null || b == null || a.scenario == null || b.scenario == null || !a.scenario.name.equals(b.scenario.name)) return false;
    String fa = a.firstAction(), fb = b.firstAction();
    return fa == null || fb == null || fa.equals(fb);
  }
  /** Closes the hint window (the module closing, hints switched off). */
  public static void closeHints() { if (current != null) current.close(); }
  /** The hint window is open (tests). */
  public static boolean hintsShowing() { return current != null && current.win.isShowing(); }
}
