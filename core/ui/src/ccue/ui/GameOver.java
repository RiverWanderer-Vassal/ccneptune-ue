package ccue.ui;

import ccue.results.MatchScore;
import ccue.results.MatchScore.Tie;
import java.awt.Component;
import java.text.MessageFormat;
import java.util.*;
import java.util.function.BooleanSupplier;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Game over and what next (core standard; from CCN, where Mark asked for it on 11 Nov 2026): when a game ends, once the
 * board has shown the deciding battle, a window gives who won and how, the score side by side, and Play again, Swap
 * sides (Match), Save and exit, Close. A Match is two games of one scenario with the sides changed for the second; at
 * its end the Match window adds both games up and applies the tie-breaks the player has ticked ({@link MatchScore}).
 *
 * The game supplies a {@link Host}: its side and player names, this game's {@link MatchScore.Figures}, its own extra
 * rows, and what the buttons do (restart, save and exit). Core holds the windows, the order of the rows, the Match
 * arithmetic, the START option that carries game 1's figures into game 2, and the wait for the board.
 *
 * Words: {@link #EN} has the English of every key; the game's {@link Host#text} gives its translation (CCN's
 * {@code ui.flow.*} keys, which all games copy).
 */
public final class GameOver {

  /** What a game supplies. Side 0 and side 1 are the game's own order (CCN: top, bottom). */
  public interface Host {
    /** The game's words for a key, or null (English then, {@link #EN}). */
    default String text(String key, Object... args) { return null; }
    /** The window's owner (the module's main window or panel). */
    Component owner();
    /** A side's name as the scenario gives it ("French"). */
    String sideName(int side);
    /** The player holding a side now, or null. */
    String player(int side);
    /** The heading when side wins ("The French win"), in the game's words. */
    String winsLine(int side);
    /** How it was won (the log's closing line), or null. */
    default String endLine() { return null; }
    /** Turns played (by both sides together: a game turn) and actions taken, for the length line. */
    int turns();
    int actions();
    /** This game's figures (banners, objectives, Leaders, blocks, luck, winner). */
    MatchScore.Figures figures();
    /** Victory Banners needed to win. */
    int bannersNeeded();
    /** Does the game count a Guard (CCN) in the Leaders row and tie-break? */
    default boolean hasGuard() { return false; }
    /** The game's own rows after the core ones (CCN: dice rolled, orders used). */
    default List<EndDialog.Row> extraRows() { return Collections.emptyList(); }
    /** A note under the score (CCN: how the scenario has gone on commandsandcolors.net), or null. */
    default String note() { return null; }
    /** This game's START options (core reads its Match option). */
    Collection<String> options();
    /** May this module start a game? (A Guest module may not: no Play again or Match.) */
    default boolean canStart() { return true; }
    /** Start the scenario again: the sides changed or not, as the next game of a Match or not ({@link #matchOption}). */
    void restart(boolean swap, boolean asMatch);
    /** Save and exit: the game's own dialog. */
    void saveAndExit();
    /** Is the Match tie-break ticked (the game's preference)? */
    boolean tie(Tie t);
    /** The player ticked or unticked a tie-break in the Match window: keep it as the preference. */
    void setTie(Tie t, boolean on);
    /** Does the Leaders tie-break count the Guard too (its own choice)? */
    default boolean withGuard() { return hasGuard(); }
    /** Is the board still showing the last step? The window waits for it (core {@code ccue.show.Shown.busy()}). */
    default boolean busy() { return false; }
  }

  /** English for every key. */
  public static final Map<String, String> EN = new LinkedHashMap<>();
  static {
    String[][] s = {
      { "ui.flow.over.title", "Game over" },
      { "ui.flow.over.draw", "The battle is a draw" },
      { "ui.flow.over.length", "Turns: {0}. Actions: {1}." },
      { "ui.flow.over.match1", "Game 1 of a Match: the players change sides for the return game." },
      { "ui.flow.over.match2", "Game 2 of a Match: see the Match result." },
      { "ui.flow.row.banners", "Victory Banners ({0} to win)" },
      { "ui.flow.row.objective", "Objective banners" },
      { "ui.flow.row.leaders", "Leaders and Guard lost" },
      { "ui.flow.row.leadersOnly", "Leaders lost" },
      { "ui.flow.row.blocks", "Blocks lost" },
      { "ui.flow.row.luck", "Dice: hits / expected (luck)" },
      { "ui.flow.row.luckTip", "Hits rolled against the hits expected from the dice thrown (each face''s chance), as the results summary counts them. Over 100%: luckier than average." },
      { "ui.flow.btn.replay", "Play again" },
      { "ui.flow.btn.replayTip", "Start this scenario again with the same sides and options. This game''s log is kept." },
      { "ui.flow.btn.swap", "Swap sides (Match)" },
      { "ui.flow.btn.swapTip", "Play the return game with the sides changed: a Match, won on Victory Banners over both games." },
      { "ui.flow.btn.matchResult", "Match result…" },
      { "ui.flow.btn.matchAgain", "Play the Match again" },
      { "ui.flow.btn.matchAgainTip", "Start a new Match: game 1 again, with the sides as they were in the first game." },
      { "ui.flow.btn.exit", "Save and exit…" },
      { "ui.flow.btn.exitTip", "Save the game, a picture of the battlefield and a battle report beside the game''s log, then close the game." },
      { "ui.flow.btn.close", "Close" },
      { "ui.flow.match.title", "Match over" },
      { "ui.flow.match.wins", "{0} wins the Match" },
      { "ui.flow.match.draw", "The Match is drawn" },
      { "ui.flow.match.sub", "Victory Banners over both games: {0} – {1}." },
      { "ui.flow.match.byTie", "Level on banners: decided by tie-break {0}." },
      { "ui.flow.match.level", "Level on banners and on every tie-break used." },
      { "ui.flow.match.sides", "({0}, then {1})" },
      { "ui.flow.match.playerN", "Player {0}" },
      { "ui.flow.match.game", "Game {0} banners" },
      { "ui.flow.match.total", "Victory Banners in all" },
      { "ui.flow.match.note", "When the banners are level, the tie-breaks decide in this order. Untick one to leave it out (also in Preferences › Game Setup)." },
      { "ui.flow.tie.LUCK", "1. Dice luck (only when it differs by more than 10%): the unluckier player wins" },
      { "ui.flow.tie.OBJECTIVES", "2. Objective banners (not Time Pressure): more wins" },
      { "ui.flow.tie.LEADERS", "3. Leaders and Guard infantry or cavalry lost (Old Guard twice): fewer wins" },
      { "ui.flow.tie.BLOCKS", "4. Blocks lost: fewer wins" },
      { "ui.flow.tie.LEADERS_ONLY", "3. Leaders lost: fewer wins" },
      { "ui.flow.tieTip.LUCK", "Each player''s hits rolled divided by the hits expected, over both games. This tie-break is used only when the two differ by more than 10% (e.g. 92% against 105%); then the player with the worse luck wins." },
      { "ui.flow.tieTip.OBJECTIVES", "Banners gained for objectives over both games; Time Pressure banners (Scout card) do not count." },
      { "ui.flow.tieTip.LEADERS", "Leaders and Guard infantry or cavalry units eliminated over both games; the Old Guard counts twice. Units that left the battlefield are not lost." },
      { "ui.flow.tieTip.BLOCKS", "Blocks lost over both games, eliminated units included." },
      { "ui.flow.tieTip.LEADERS_ONLY", "Leaders lost over both games, to battle dice or a Leader casualty check." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  final Host host;
  /** The window showing (game over or Match over), or null. */
  JDialog open;
  /** The game the game-over window was shown for, so it opens by itself once. */
  String shownFor;

  public GameOver(Host host) { this.host = host; }

  String t(String key, Object... args) { return t(host, key, args); }
  static String t(Host h, String key, Object... args) {
    String v = null;
    try { v = h.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.equals(key)) return v;
    String p = EN.get(key);
    return p == null ? key : MessageFormat.format(p, args);
  }

  // ---------------------------------------------------------------- when to show it

  /**
   * After each action (not while a log is stepped through): the game is over here. Shows the window once for that game
   * ({@code gameKey}: its first action and length, say), as soon as the board has shown the deciding step (core
   * standard "The board never runs ahead of the game"), or after 9 s at most. Returns true the first time for that game,
   * so the game can do its own once-only work then (post the result, count it).
   */
  public boolean gameEnded(String gameKey) {
    if (gameKey == null || gameKey.equals(shownFor)) return false;
    shownFor = gameKey;
    whenSettled(host::busy, this::showOver);
    return true;
  }

  /** Run once the board is idle, or after 9 s at most (on the event thread). */
  public static void whenSettled(BooleanSupplier busy, Runnable then) {
    final long since = System.currentTimeMillis();
    Timer wait = new Timer(150, null);
    wait.addActionListener(e -> {
      boolean b = false; try { b = busy.getAsBoolean(); } catch (RuntimeException ignored) { }
      if (b && System.currentTimeMillis() - since < 9000) return;
      wait.stop(); then.run();
    });
    wait.setInitialDelay(0); wait.start();
  }

  /** Show the game-over window now (the game's Score… button too). */
  public void showOver() {
    if (java.awt.GraphicsEnvironment.isHeadless()) return;
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::showOver); return; }
    close();
    open = EndDialog.show(host.owner(), overModel(this));
  }

  /** Show the Match-over window (game 2 of a Match is over). */
  public void showMatch() {
    if (java.awt.GraphicsEnvironment.isHeadless()) return;
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::showMatch); return; }
    Object[] match = MatchScore.parse(host.options());
    if (match == null || match[2] == null) return;
    close();
    // player A held side 0 in game 1 and holds side 1 now
    open = EndDialog.show(host.owner(), matchModel(this, (MatchScore.Figures) match[2], host.figures(), host.player(1), host.player(0)));
  }

  /** Close the window if one is showing (a restart closes it). */
  public void close() { if (open != null) { open.dispose(); open = null; } }

  // ---------------------------------------------------------------- the windows' content

  /** The game-over window's content. */
  public static EndDialog.Model overModel(GameOver go) {
    Host h = go.host;
    MatchScore.Figures f = h.figures();
    Object[] match = MatchScore.parse(h.options());
    boolean second = match != null && (Integer) match[1] == 2 && match[2] != null;
    return new EndDialog.Model() {
      @Override public String title() { return go.t("ui.flow.over.title"); }
      @Override public String heading() { return f.winner < 0 ? go.t("ui.flow.over.draw") : h.winsLine(f.winner); }
      @Override public String sub() {
        String end = h.endLine();
        if (end != null && end.trim().equals(heading().trim())) end = null;   // a plain banner win: never the heading twice
        String s = (end == null || end.isEmpty() ? "" : end + "\n") + go.t("ui.flow.over.length", h.turns(), h.actions());
        if (match != null) s += "\n" + go.t(second ? "ui.flow.over.match2" : "ui.flow.over.match1");
        return s;
      }
      @Override public String[] columns() { return new String[] { column(h.sideName(0), h.player(0)), column(h.sideName(1), h.player(1)) }; }
      @Override public int winnerColumn() { return f.winner; }
      @Override public List<EndDialog.Row> rows() {
        List<EndDialog.Row> r = scoreRows(go, f, h.bannersNeeded(), h.hasGuard());
        List<EndDialog.Row> more = h.extraRows();
        if (more != null) r.addAll(more);
        return r;
      }
      @Override public String note() { return h.note(); }
      @Override public List<EndDialog.Button> buttons() {
        EndDialog.Button exit = new EndDialog.Button(go.t("ui.flow.btn.exit"), go.t("ui.flow.btn.exitTip"), h::saveAndExit, false, true);
        EndDialog.Button close = new EndDialog.Button(go.t("ui.flow.btn.close"), null, () -> { }, false, true);
        EndDialog.Button matchBtn = second
            ? new EndDialog.Button(go.t("ui.flow.btn.matchResult"), null, go::showMatch, true, true)
            : new EndDialog.Button(go.t("ui.flow.btn.swap"), go.t("ui.flow.btn.swapTip"), () -> h.restart(true, true), match == null, true);
        if (!h.canStart() && !second) return EndDialog.buttons(exit, close);   // a Guest module never starts a game
        return EndDialog.buttons(
            new EndDialog.Button(go.t("ui.flow.btn.replay"), go.t("ui.flow.btn.replayTip"), () -> h.restart(false, false), false, true),
            matchBtn, exit, close);
      }
    };
  }

  /** The score rows every game shows, in the Match tie-breaks' order: banners, luck, objectives, Leaders, blocks. */
  public static List<EndDialog.Row> scoreRows(GameOver go, MatchScore.Figures f, int target, boolean guard) {
    List<EndDialog.Row> r = new ArrayList<>();
    r.add(new EndDialog.Row(go.t("ui.flow.row.banners", target), "" + f.banners[0], "" + f.banners[1], null, true, null));
    r.add(new EndDialog.Row(go.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), null, false, go.t("ui.flow.row.luckTip")));
    r.add(new EndDialog.Row(go.t("ui.flow.row.objective"), "" + f.objective[0], "" + f.objective[1]));
    r.add(new EndDialog.Row(go.t(guard ? "ui.flow.row.leaders" : "ui.flow.row.leadersOnly"), "" + f.leaders[0], "" + f.leaders[1]));
    r.add(new EndDialog.Row(go.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1]));
    return r;
  }

  /** The Match-over window: game 1 and game 2 (this one, the players having changed sides). */
  public static EndDialog.Model matchModel(GameOver go, MatchScore.Figures g1, MatchScore.Figures g2, String nameA, String nameB) {
    Host h = go.host;
    boolean same = nameA == null || nameA.equals(nameB);
    String[] who = { same ? go.t("ui.flow.match.playerN", 1) : nameA, same ? go.t("ui.flow.match.playerN", 2) : nameB };
    String[] cols = {
      "<html><center>" + esc(who[0]) + "<br><span style='font-weight:normal'>" + esc(go.t("ui.flow.match.sides", h.sideName(0), h.sideName(1))) + "</span></center></html>",
      "<html><center>" + esc(who[1]) + "<br><span style='font-weight:normal'>" + esc(go.t("ui.flow.match.sides", h.sideName(1), h.sideName(0))) + "</span></center></html>" };
    return new EndDialog.Model() {
      MatchScore.Result r() { return MatchScore.decide(g1, g2, ties(h), h.withGuard()); }
      @Override public String title() { return go.t("ui.flow.match.title"); }
      @Override public String heading() { MatchScore.Result r = r(); return r.winner < 0 ? go.t("ui.flow.match.draw") : go.t("ui.flow.match.wins", who[r.winner]); }
      @Override public String sub() {
        MatchScore.Result r = r();
        String s = go.t("ui.flow.match.sub", r.banners[0], r.banners[1]);
        if (r.decidedBy != null) s += "\n" + go.t("ui.flow.match.byTie", go.t("ui.flow.tie." + (r.decidedBy == Tie.LEADERS && !r.withGuard ? "LEADERS_ONLY" : r.decidedBy.name())));
        else if (r.winner < 0) s += "\n" + go.t("ui.flow.match.level");
        return s;
      }
      @Override public String[] columns() { return cols; }
      @Override public int winnerColumn() { return r().winner; }
      @Override public List<EndDialog.Row> rows() {
        MatchScore.Result r = r();
        List<EndDialog.Row> l = new ArrayList<>();
        l.add(new EndDialog.Row(go.t("ui.flow.match.game", 1), "" + g1.banners[0], "" + g1.banners[1]));
        l.add(new EndDialog.Row(go.t("ui.flow.match.game", 2), "" + g2.banners[1], "" + g2.banners[0]));
        l.add(new EndDialog.Row(go.t("ui.flow.match.total"), "" + r.banners[0], "" + r.banners[1], null, r.decidedBy == null && r.winner >= 0, null));
        for (Tie t : Tie.values()) {
          String a, b;
          switch (t) {
            case LUCK: a = pct(r.luck(0)); b = pct(r.luck(1)); break;
            case OBJECTIVES: a = "" + r.objective[0]; b = "" + r.objective[1]; break;
            case LEADERS: a = "" + r.lost(0); b = "" + r.lost(1); break;
            default: a = "" + r.blocksLost[0]; b = "" + r.blocksLost[1];
          }
          String k = t == Tie.LEADERS && !r.withGuard ? "LEADERS_ONLY" : t.name();
          l.add(new EndDialog.Row(go.t("ui.flow.tie." + k), a, b, h.tie(t), r.decidedBy == t, go.t("ui.flow.tieTip." + k)));
        }
        return l;
      }
      @Override public void ticked(int row, boolean on) { int i = row - 3; if (i >= 0 && i < Tie.values().length) h.setTie(Tie.values()[i], on); }
      @Override public String note() { return go.t("ui.flow.match.note"); }
      @Override public List<EndDialog.Button> buttons() {
        return EndDialog.buttons(
            new EndDialog.Button(go.t("ui.flow.btn.matchAgain"), go.t("ui.flow.btn.matchAgainTip"), () -> h.restart(true, true), true, true),
            new EndDialog.Button(go.t("ui.flow.btn.exit"), go.t("ui.flow.btn.exitTip"), h::saveAndExit, false, true),
            new EndDialog.Button(go.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }

  /** The tie-breaks ticked, in the module's order. */
  public static List<Tie> ties(Host h) {
    List<Tie> l = new ArrayList<>();
    for (Tie t : Tie.values()) if (h.tie(t)) l.add(t);
    return l;
  }

  // ---------------------------------------------------------------- the next game's options

  /**
   * The Match option for the game that follows this one, when it is played as a Match: after game 1, the return game
   * carrying game 1's figures; after game 2, game 1 of a new Match. {@code gameId} names this game (any text; CCN uses
   * a hash of its first action). The game removes this game's own Match option ({@link MatchScore#OPTION}) first.
   */
  public static String nextMatchOption(Collection<String> options, String gameId, MatchScore.Figures now) {
    Object[] match = MatchScore.parse(options);
    boolean secondNow = match != null && (Integer) match[1] == 2;
    return secondNow ? MatchScore.option(gameId, 1, null) : MatchScore.option(match != null ? (String) match[0] : gameId, 2, now);
  }

  // ---------------------------------------------------------------- small helpers

  public static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  static String pct(double v) { return Double.isNaN(v) ? "–" : Math.round(100 * v) + "%"; }
  static String column(String side, String player) { return "<html><center>" + esc(side) + (player == null ? "" : "<br><span style='font-weight:normal'>" + esc(player) + "</span>") + "</center></html>"; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;"); }
}
