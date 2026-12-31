package ccue.ui;

import ccue.results.LuckShare;
import ccue.results.MatchScore;
import ccue.results.SiteResults;
import ccue.results.MatchScore.Tie;
import java.awt.Component;
import java.text.MessageFormat;
import java.util.*;
import java.util.function.BooleanSupplier;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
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
    /** The same two for a Match begun before core v0.189.0 ({@link MatchScore#begunBefore}): a game with such Matches under
     *  way gives a setting the player never chose its default of then (on). Default: the preference as it is. */
    default boolean tieBefore(Tie t) { return tie(t); }
    default boolean withGuardBefore() { return withGuard(); }
    /** Is the board still showing the last step? The window waits for it (core {@code ccue.show.Shown.busy()}). */
    default boolean busy() { return false; }

    // ---- commandsandcolors.net and the lead-in (Mark, 30 Dec 2026, thread "Prototype a Log result button")

    /** Does this game have scenario pages on commandsandcolors.net (CCN, CCA, CCM, CCSB: yes; Neptune: none)? Without,
     *  the window shows no Top/Bottom Army tags and no Log result button. */
    default boolean sitePages() { return false; }
    /** This scenario's page on commandsandcolors.net, or null when it has none (the Log result button is then greyed). */
    default String scenarioPage() { return null; }
    /** Names the module knows for this game's players (Vassal, Discord, commandsandcolors.net), to find the game in the
     *  page's list of logged games. Default: the two players' names. */
    default Collection<String> knownNames() { List<String> l = new ArrayList<>(); for (int s = 0; s < 2; s++) if (player(s) != null) l.add(player(s)); return l; }
    /** The day the game ended ({@link ccue.results.GameEnd}: its last action's time), or null for today. */
    default java.time.LocalDate endDate() { return null; }
    /** A side as the lead-in's sentences name it, plural where the language needs it ("the French", "the Austrians"):
     *  Napoleonics' side names are adjectives ("Austrian"). Default: {@link #sideName}. */
    default String armyName(int side) { return sideName(side); }
    /** The computer's name when it played a side (Bernabotte, Varrobot), or null. */
    default String botName() { return null; }
    /** Did one player hold both sides (at one table, by hand)? */
    default boolean bothSides() { String a = player(0); return a != null && a.equals(player(1)) && botName() == null; }
    /** Each die a side threw for hits, as its chance of a hit (hit faces over faces, as the game decided for that roll),
     *  for "Luck better than this share of games"; null: the row is left out. */
    default double[] dieChances(int side) { return null; }
    /** The scenario's figures on commandsandcolors.net as the module carries them: {games logged, Top Army wins, Bottom
     *  Army wins}, or null. The live page, when it can be read, takes their place. */
    default int[] siteFigures() { return null; }
    /** The most Victory Banners this side was behind at any point in the game (a comeback), or -1 if unknown. */
    default int worstDeficit(int side) { return -1; }
    /** How the last banner came, from the game's final turn, for the first line under the heading; null: the log's
     *  closing line ({@link #endLine}) as before. */
    default Finish finish() { return null; }
    /** Names this game (any text, e.g. its first action), so each game picks its own wording and a replay reads the same. */
    default String gameKey() { return ""; }
  }

  /**
   * How a game's last banner came (the game reads its final turn): what kind of ending, and the words it needs. Units are
   * named by the game's formal type with their nation ("a British Line Infantry unit"): Mark, 30 Dec 2026, "please always use
   * the formal nomenclature from the game when describing a unit".
   */
  public static final class Finish {
    public enum Kind {
      /** Several banners in the winner's last turn ({@link #banners} of them). */ STORM,
      /** A weakened enemy unit ({@link #unit}) finished off. */ PICKED_OFF,
      /** An enemy unit ({@link #unit}) lost because it could not retreat. */ NO_RETREAT,
      /** Objective banners at the start of the winner's turn ({@link #place}). */ OBJECTIVE,
      /** An enemy Leader lost with the last hit. */ LEADER,
      /** None of these: the winning banner as an attack ({@link #attackers}), or the log's closing line. */ OTHER }
    public final Kind kind;
    /** The unit that gave up the banner, with its article ("a British Line Infantry unit", "an Austrian Leader"); the
     *  objective's name; the banners in the last turn. */
    public String unit, place; public int banners;
    /** The deciding attack: who made it ("French Line Infantry and Heavy Cavalry in melee"), and its chance of scoring
     *  the hit(s) it needed (-1 unknown: {@link LuckShare#atLeast}). */
    public String attackers; public double chance = -1;
    public Finish(Kind kind) { this.kind = kind; }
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
      { "ui.flow.match.noteFixed", "When the banners are level, these tie-breaks decide, in this order. They were fixed when the Match started and are the same for both players." },
      { "ui.flow.match.varies", "This Match does not use the standard tie-break (blocks lost only). For both players, if the banners are level: {0}." },
      { "ui.flow.match.variesNext", "A Match started now uses your own tie-breaks for both players, not the standard one (blocks lost only). If the banners are level: {0}." },
      { "ui.flow.match.noTie", "the Match is drawn" },
      { "ui.flow.match.startTitle", "Match tie-breaks" },
      { "ui.flow.tieName", "Match tie-break {0}" },   // {0}: "1. Blocks lost: fewer wins"
      { "ui.flow.tie.LUCK", "Dice luck (only when it differs by more than 10%): the unluckier player wins" },
      { "ui.flow.tie.OBJECTIVES", "Objective banners (not Time Pressure): more wins" },
      { "ui.flow.tie.LEADERS", "Leaders and Guard infantry or cavalry lost (Old Guard twice): fewer wins" },
      { "ui.flow.tie.BLOCKS", "Blocks lost: fewer wins" },
      { "ui.flow.tie.LEADERS_ONLY", "Leaders lost: fewer wins" },
      { "ui.flow.tieTip.LUCK", "Each player''s hits rolled divided by the hits expected, over both games. This tie-break is used only when the two differ by more than 10% (e.g. 92% against 105%); then the player with the worse luck wins." },
      { "ui.flow.tieTip.OBJECTIVES", "Banners gained for objectives over both games; Time Pressure banners (Scout card) do not count." },
      { "ui.flow.tieTip.LEADERS", "Leaders and Guard infantry or cavalry units eliminated over both games; the Old Guard counts twice. Units that left the battlefield are not lost." },
      { "ui.flow.tieTip.BLOCKS", "Blocks lost over both games, eliminated units included." },
      { "ui.flow.tieTip.LEADERS_ONLY", "Leaders lost over both games, to battle dice or a Leader casualty check." },
      // Top Army / Bottom Army and Log result (Mark, 30 Dec 2026)
      { "ui.flow.top", "↑ Top Army" },
      { "ui.flow.bottom", "↓ Bottom Army" },
      { "ui.flow.topTip", "The {0} are orientated from the top edge on commandsandcolors.net." },
      { "ui.flow.bottomTip", "The {0} are orientated from the bottom edge on commandsandcolors.net." },
      { "ui.flow.btn.log", "Log result…" },
      { "ui.flow.log.tip", "Open this scenario''s page on commandsandcolors.net to log the result: sign in there, press + beside Total Plays, and enter the players and each army''s Victory Banners (VP)." },
      { "ui.flow.log.tipSolo", "Open this scenario''s page on commandsandcolors.net to log the result. You played both sides: tick Solo and choose Both sides (Solo)." },
      { "ui.flow.log.tipBot", "Open this scenario''s page on commandsandcolors.net to log the result. Your opponent was {0}: tick Solo." },
      { "ui.flow.log.checking", "Looking for this game on commandsandcolors.net…" },
      { "ui.flow.log.logged", "Already logged on commandsandcolors.net: {0} ({1}) vs {2} ({3}), {4}." },
      { "ui.flow.log.noPage", "This scenario has no page on commandsandcolors.net, so there is nowhere to log the result." },
      { "ui.flow.log.offline", "commandsandcolors.net can''t be reached just now (offline, or the site is down)." },
      { "ui.flow.row.luckShare", "Luck better than this share of games" },
      { "ui.flow.row.luckShareTip", "Worked out from the dice each side threw: in 100 games with those same dice, how many would have scored fewer hits (a tie counts half). 50%: average luck." },
      { "ui.flow.row.bonus", "Bonus combat dice used" },
      // the lead-in: fixed rules over the game's figures, several wordings each (picked by the game: a replay reads the same)
      { "ui.flow.lead.storm.1", "A barnstorming last turn: the {0} took {2} banners to finish it." },
      { "ui.flow.lead.storm.2", "The {0} finished with a flourish: {2} banners in the final turn." },
      { "ui.flow.lead.storm.3", "{2} banners in the last turn settled it for the {0}." },
      { "ui.flow.lead.pickedOff.1", "The {0} picked off {1}, already down to its last block, for the winning banner." },
      { "ui.flow.lead.pickedOff.2", "The winning banner came from {1}, weakened and finished off." },
      { "ui.flow.lead.pickedOff.3", "Down to its last block, {1} gave the {0} the winning banner." },
      { "ui.flow.lead.noRetreat.1", "The last banner came from {1} that could not retreat." },
      { "ui.flow.lead.noRetreat.2", "Hemmed in with nowhere to retreat, {1} gave up the winning banner." },
      { "ui.flow.lead.noRetreat.3", "With no way back, {1} was lost, and the battle with it." },
      { "ui.flow.lead.objective.1", "The {0} won at the start of their turn, holding {1} for the last banners." },
      { "ui.flow.lead.objective.2", "Holding {1} at the start of their turn gave the {0} the win." },
      { "ui.flow.lead.objective.3", "{1} held: the objective banners at the start of their turn won it for the {0}." },
      { "ui.flow.lead.leader.1", "{1} fell with the last hit, and with him the battle." },
      { "ui.flow.lead.leader.2", "The winning banner was {1}." },
      { "ui.flow.lead.leader.3", "The loss of {1} decided it." },
      { "ui.flow.lead.potshot.1", "A lucky potshot: {0}, {1}." },
      { "ui.flow.lead.potshot.2", "Against the odds, it fell to {0}: {1}." },
      { "ui.flow.lead.overwhelm.1", "An overwhelming attack: {0}." },
      { "ui.flow.lead.overwhelm.2", "There was no escaping it: {0}." },
      { "ui.flow.lead.attack", "It fell to {0}." },
      // the unit that gave up the last banner, where the first line does not name it (Mark, 31 Dec 2026: "what fell?")
      { "ui.flow.lead.last.1", "The last to fall was {1}." },
      { "ui.flow.lead.last.2", "The last loss was {1}." },
      { "ui.flow.lead.attackOnly", "The last blow came from {0}." },
      { "ui.flow.lead.oneIn", "one chance in {0}" },
      { "ui.flow.lead.aboutOneIn", "about one chance in {0}" },
      { "ui.flow.lead.expected.1", "As expected: the {0} have won {1}% of the {2} games logged on commandsandcolors.net." },
      { "ui.flow.lead.expected.2", "The favourites came through: the {0} have won {1}% of the {2} games logged on commandsandcolors.net." },
      { "ui.flow.lead.upset.1", "An upset: the {0} have won {1}% of the {2} games logged on commandsandcolors.net." },
      { "ui.flow.lead.upset.2", "Against the run of history: the {0} have won {1}% of the {2} games logged on commandsandcolors.net." },
      { "ui.flow.lead.luckBig.1", "Luck was a big factor: the dice favoured the {0} ({1}% against {2}%)." },
      { "ui.flow.lead.luckBig.2", "The dice won it for the {0} ({1}% against {2}%)." },
      { "ui.flow.lead.luckBig.3", "Fortune smiled on the {0} ({1}% against {2}%)." },
      { "ui.flow.lead.luckLean.1", "The dice leaned towards the {0} ({1}% against {2}%)." },
      { "ui.flow.lead.luckLean.2", "The {0} had the better of the dice ({1}% against {2}%)." },
      { "ui.flow.lead.luckLean.3", "The rolls ran a little in favour of the {0} ({1}% against {2}%)." },
      { "ui.flow.lead.luckAgainstBig.1", "The {0} won against the dice: the {3} rolled far better ({2}% against {1}%)." },
      { "ui.flow.lead.luckAgainstBig.2", "A win in the teeth of the dice: the {3} rolled far better ({2}% against {1}%)." },
      { "ui.flow.lead.luckAgainstBig.3", "The {0} overcame some cruel dice ({2}% against {1}%)." },
      { "ui.flow.lead.luckAgainst.1", "The {0} won despite the dice: the {3} rolled better ({2}% against {1}%)." },
      { "ui.flow.lead.luckAgainst.2", "The {3} had the better dice ({2}% against {1}%), but not the win." },
      { "ui.flow.lead.luckAgainst.3", "The rolls ran in favour of the {3} ({2}% against {1}%), yet the {0} prevailed." },
      { "ui.flow.lead.luckUsual.1", "The dice did nothing out of the ordinary." },
      { "ui.flow.lead.luckUsual.2", "Just the usual ups and downs of the dice." },
      { "ui.flow.lead.luckUsual.3", "The dice played no special part." },
      { "ui.flow.lead.luckEven.1", "Luck was even." },
      { "ui.flow.lead.luckEven.2", "Neither side could blame the dice." },
      { "ui.flow.lead.luckEven.3", "The dice were fair to both sides." },
      { "ui.flow.lead.comeback.1", "The {0} came back from {1}–{2} down." },
      { "ui.flow.lead.comeback.2", "The {0} recovered from {3} banners behind." },
      { "ui.flow.lead.close.1", "It went to the last banner." },
      { "ui.flow.lead.close.2", "It could not have been closer." },
      { "ui.flow.lead.clear.1", "A clear win." },
      { "ui.flow.lead.clear.2", "A decisive victory." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  final Host host;
  /** The window showing (game over or Match over), or null. */
  JDialog open;
  /** The game the game-over window was shown for, so it opens by itself once. */
  String shownFor;

  /** What the scenario's page on commandsandcolors.net says, for the Log result button and the lead-in. */
  enum SiteState { CHECKING, LIVE, LOGGED, NO_PAGE, OFFLINE }
  volatile SiteState site = SiteState.CHECKING;
  volatile SiteResults siteResults;
  volatile SiteResults.Row loggedRow;

  public GameOver(Host host) {
    this.host = host;
    try { if (host.sitePages()) PrivacyNotice.readsSitePages(); } catch (RuntimeException ignored) { }   // the notice names the site (v0.184.0)
  }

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
    startSiteCheck();
    open = EndDialog.show(host.owner(), overModel(this));
  }

  /** Reads the scenario's page off the event thread (8 s at most), then redraws the window: Log result greyed when the
   *  game is already in the page's list, or the site can't be reached; the lead-in takes the page's figures. */
  void startSiteCheck() {
    if (!host.sitePages()) return;
    String url = host.scenarioPage();
    if (url == null || url.isEmpty()) { site = SiteState.NO_PAGE; return; }
    site = SiteState.CHECKING;
    Thread t = new Thread(() -> {
      SiteResults r = SiteResults.fetch(url, 8000);
      siteDone(r);
      EndDialog.refresh(open);
    }, "ccue-site-results");
    t.setDaemon(true); t.start();
  }

  /** The page was read (null: it could not be). */
  void siteDone(SiteResults r) {
    siteResults = r;
    if (r == null) { site = SiteState.OFFLINE; return; }
    MatchScore.Figures f = host.figures();
    loggedRow = r.logged(f.banners[0], f.banners[1], host.endDate() != null ? host.endDate() : java.time.LocalDate.now(), host.knownNames());
    site = loggedRow != null ? SiteState.LOGGED : SiteState.LIVE;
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
        String end = finishLine(go, f);
        if (end == null) end = h.endLine();
        if (end != null && sameWords(end, heading())) end = null;   // a plain banner win: never the heading twice ("... wins the battle!" too)
        String lead = f.winner < 0 || !leadWanted(h) ? "" : lead(go, f);
        String s = (end == null || end.isEmpty() ? "" : end + "\n") + (lead.isEmpty() ? "" : lead + "\n") + go.t("ui.flow.over.length", h.turns(), h.actions());
        if (match != null) s += "\n" + go.t(second ? "ui.flow.over.match2" : "ui.flow.over.match1");
        return s;
      }
      @Override public String[] columns() {
        if (!h.sitePages()) return new String[] { column(h.sideName(0), h.player(0)), column(h.sideName(1), h.player(1)) };
        return new String[] { column(h.sideName(0), h.player(0), go.t("ui.flow.top"), "#1d7a3a"), column(h.sideName(1), h.player(1), go.t("ui.flow.bottom"), "#b02a2a") };
      }
      @Override public String columnTip(int i) { return h.sitePages() ? go.t(i == 0 ? "ui.flow.topTip" : "ui.flow.bottomTip", h.sideName(i)) : null; }
      @Override public int winnerColumn() { return f.winner; }
      @Override public List<EndDialog.Row> rows() {
        List<EndDialog.Row> r = scoreRows(go, f, h.bannersNeeded(), h.hasGuard());
        int[] share = luckShares(h, f);
        if (share != null) r.add(3, new EndDialog.Row(go.t("ui.flow.row.luckShare"), share[0] + "%", share[1] + "%", null, false, go.t("ui.flow.row.luckShareTip")));   // its own line, under the luck row (Mark, 30 Dec 2026)
        List<EndDialog.Row> more = h.extraRows();
        if (more != null) r.addAll(more);
        return r;
      }
      @Override public String note() {   // tie-breaks that differ from the standard, before a Match starts from here
        String n = h.note(), v = second || !h.canStart() ? null : go.varies(go.nextRule(), match != null ? "ui.flow.match.varies" : "ui.flow.match.variesNext");
        return v == null ? n : n == null || n.isEmpty() ? v : n + "\n" + v;
      }
      @Override public List<EndDialog.Button> buttons() {
        EndDialog.Button exit = new EndDialog.Button(go.t("ui.flow.btn.exit"), go.t("ui.flow.btn.exitTip"), h::saveAndExit, false, true);
        EndDialog.Button close = new EndDialog.Button(go.t("ui.flow.btn.close"), null, () -> { }, false, true);
        EndDialog.Button matchBtn = second
            ? new EndDialog.Button(go.t("ui.flow.btn.matchResult"), null, go::showMatch, true, true)
            : new EndDialog.Button(go.t("ui.flow.btn.swap"), go.t("ui.flow.btn.swapTip"), () -> h.restart(true, true), match == null, true);
        EndDialog.Button log = logButton(go);
        if (!h.canStart() && !second) return EndDialog.buttons(log, exit, close);   // a Guest module never starts a game
        return EndDialog.buttons(
            new EndDialog.Button(go.t("ui.flow.btn.replay"), go.t("ui.flow.btn.replayTip"), () -> h.restart(false, false), false, true),
            matchBtn, log, exit, close);
      }
    };
  }

  /** The same words, ignoring case, spaces and punctuation ("Carthaginian wins the battle!" = the heading without "!"). */
  static boolean sameWords(String a, String b) { return a != null && b != null && a.replaceAll("[^\\p{L}\\p{N}]", "").equalsIgnoreCase(b.replaceAll("[^\\p{L}\\p{N}]", "")); }

  /** The Log result button (null in a game with no site pages): live, or greyed with the reason as its hover. */
  static EndDialog.Button logButton(GameOver go) {
    Host h = go.host;
    if (!h.sitePages()) return null;
    String url = h.scenarioPage();
    String text = go.t("ui.flow.btn.log");
    switch (go.site) {
      case LIVE: {
        String tip = h.bothSides() ? go.t("ui.flow.log.tipSolo") : h.botName() != null ? go.t("ui.flow.log.tipBot", h.botName()) : go.t("ui.flow.log.tip");
        EndDialog.Button b = new EndDialog.Button(text, tip, () -> Boxes.open(url), false, false, true);
        b.blue = true;
        return b;
      }
      case LOGGED: {
        SiteResults.Row r = go.loggedRow;
        return new EndDialog.Button(text, go.t("ui.flow.log.logged", r.top, r.topVp, r.bottom, r.bottomVp, r.date == null ? "" : r.date.toString()), () -> { }, false, false, false);
      }
      case NO_PAGE: return new EndDialog.Button(text, go.t("ui.flow.log.noPage"), () -> { }, false, false, false);
      case OFFLINE: return new EndDialog.Button(text, go.t("ui.flow.log.offline"), () -> { }, false, false, false);
      default: return new EndDialog.Button(text, go.t("ui.flow.log.checking"), () -> { }, false, false, false);
    }
  }

  /** "Luck better than this share of games" for each side, or null when the game gives no dice. */
  static int[] luckShares(Host h, MatchScore.Figures f) {
    double[] a = h.dieChances(0), b = h.dieChances(1);
    if (a == null || b == null) return null;
    int x = LuckShare.betterThan(a, f.hits[0]), y = LuckShare.betterThan(b, f.hits[1]);
    return x < 0 || y < 0 ? null : new int[] { x, y };
  }

  /** One of a line's wordings (keys key.1, key.2 ...), picked from the game: different games read differently, a replay
   *  the same. Falls back to key.1. */
  static String pick(GameOver go, String key, Object... args) {
    int n = 0;
    while (EN.containsKey(key + "." + (n + 1)) || hasWords(go, key + "." + (n + 1))) n++;
    if (n == 0) return go.t(key, args);
    String g = go.host.gameKey() == null ? "" : go.host.gameKey();
    int i = Math.floorMod((g + key).hashCode(), n) + 1;
    return go.t(key + "." + i, args);
  }
  static boolean hasWords(GameOver go, String key) { try { String v = go.host.text(key); return v != null && !v.equals(key); } catch (RuntimeException e) { return false; } }

  /** How the last banner came (Host#finish), with the deciding attack where one decided it; null: none known. */
  static String finishLine(GameOver go, MatchScore.Figures f) {
    Host h = go.host;
    Finish x = f.winner < 0 ? null : h.finish();
    if (x == null) return null;
    String w = h.armyName(f.winner), l = h.armyName(1 - f.winner);
    String first;
    switch (x.kind) {
      case STORM: first = pick(go, "ui.flow.lead.storm", w, l, x.banners); break;
      case PICKED_OFF: first = x.unit == null ? null : pick(go, "ui.flow.lead.pickedOff", w, x.unit); break;
      case NO_RETREAT: first = x.unit == null ? null : pick(go, "ui.flow.lead.noRetreat", w, x.unit); break;
      case OBJECTIVE: first = x.place == null ? null : pick(go, "ui.flow.lead.objective", w, x.place); break;
      case LEADER: first = x.unit == null ? null : pick(go, "ui.flow.lead.leader", w, x.unit); break;
      default: first = null;
    }
    // a storm or a plain last attack does not name the unit lost: name it before "It fell to ..." (Mark, 31 Dec 2026,
    // on "It fell to a British Light Infantry unit in melee.": "what fell?")
    if ((x.kind == Finish.Kind.STORM || x.kind == Finish.Kind.OTHER) && x.unit != null) {
      String last = pick(go, "ui.flow.lead.last", w, x.unit);
      first = first == null ? last : first + " " + last;
    }
    boolean named = first != null && x.kind != Finish.Kind.OBJECTIVE;
    String attack = x.kind == Finish.Kind.OBJECTIVE ? null : named ? attackLine(go, x)
        : x.attackers == null || x.attackers.isEmpty() ? null : go.t("ui.flow.lead.attackOnly", x.attackers);   // no "it" with nothing named
    if (first == null && attack == null) return null;
    return first == null ? attack : attack == null ? first : first + " " + attack;
  }

  /** The deciding attack: under 40% a lucky potshot, over 85% overwhelming, else who made it (Mark, 30 Dec 2026). */
  static String attackLine(GameOver go, Finish x) {
    if (x.attackers == null || x.attackers.isEmpty()) return null;
    if (x.chance >= 0 && x.chance < 0.4) {
      int[] one = LuckShare.oneIn(x.chance);
      return pick(go, "ui.flow.lead.potshot", x.attackers, go.t(one[1] == 1 ? "ui.flow.lead.oneIn" : "ui.flow.lead.aboutOneIn", one[0]));
    }
    if (x.chance > 0.85) return pick(go, "ui.flow.lead.overwhelm", x.attackers);
    return go.t("ui.flow.lead.attack", x.attackers);
  }

  /** Banner gap thresholds for the luck line, in points of "luck better than" (Mark, 30 Dec 2026: under 10 even, 10 to
   *  19 the usual ups and downs; by chance alone the two sides differ by 20 or more in about 64% of games, 50 or more in
   *  about 25%). */
  static final int LUCK_EVEN = 10, LUCK_LEAN = 20, LUCK_BIG = 50;
  /** Favoured side: at least this many games logged, and one army winning at least this share. */
  static final int SITE_GAMES = 10, SITE_FAVOURED = 60;

  /** A game opts in to the lead-in by giving any of its figures (site pages, dice, how it finished): a bump alone changes
   *  nothing on the window (Napoleonics keeps the 12 Days alpha as it was). */
  static boolean leadWanted(Host h) { return h.sitePages() || h.dieChances(0) != null || h.finish() != null || h.worstDeficit(0) >= 0; }

  /** The lead-in under the heading: favoured side, luck, comeback, margin; fixed rules over the game's figures (no AI). */
  static String lead(GameOver go, MatchScore.Figures f) {
    Host h = go.host;
    int w = f.winner, l = 1 - w;
    String W = h.armyName(w), L = h.armyName(l);
    List<String> out = new ArrayList<>();
    int[] site = siteNow(go);
    if (site != null && site[0] >= SITE_GAMES && site[1] + site[2] > 0) {
      int topPct = (int) Math.round(100.0 * site[1] / (site[1] + site[2]));
      int fav = topPct >= 50 ? 0 : 1, favPct = Math.max(topPct, 100 - topPct);
      if (favPct >= SITE_FAVOURED) out.add(pick(go, w == fav ? "ui.flow.lead.expected" : "ui.flow.lead.upset", h.armyName(fav), favPct, site[0]));
    }
    int[] share = luckShares(h, f);
    if (share != null) {
      int gap = share[w] - share[l];
      if (gap >= LUCK_BIG) out.add(pick(go, "ui.flow.lead.luckBig", W, share[w], share[l], L));
      else if (gap >= LUCK_LEAN) out.add(pick(go, "ui.flow.lead.luckLean", W, share[w], share[l], L));
      else if (gap <= -LUCK_BIG) out.add(pick(go, "ui.flow.lead.luckAgainstBig", W, share[w], share[l], L));
      else if (gap <= -LUCK_LEAN) out.add(pick(go, "ui.flow.lead.luckAgainst", W, share[w], share[l], L));
      else if (Math.abs(gap) < LUCK_EVEN) out.add(pick(go, "ui.flow.lead.luckEven"));
      else out.add(pick(go, "ui.flow.lead.luckUsual"));
    }
    int behind = h.worstDeficit(w);
    if (behind >= 2) {
      int[] ws = h instanceof WorstScore ? ((WorstScore) h).worstScore(w) : null;
      out.add(ws != null ? pick(go, "ui.flow.lead.comeback", W, ws[0], ws[1], behind) : go.t("ui.flow.lead.comeback.2", W, 0, 0, behind));
    }
    int m = f.banners[w] - f.banners[l];
    if (m == 1) out.add(pick(go, "ui.flow.lead.close"));
    else if (f.banners[w] > 0 && f.banners[l] * 2 <= f.banners[w]) out.add(pick(go, "ui.flow.lead.clear"));
    return String.join(" ", out);
  }
  /** A Host that can say the score at the winner's worst moment ("came back from 2–5 down"); else "from 2 banners behind". */
  public interface WorstScore { int[] worstScore(int side); }

  /** {games logged, Top Army wins, Bottom Army wins}: the live page when read, else what the module carries. */
  static int[] siteNow(GameOver go) {
    SiteResults r = go.siteResults;
    if (r != null && r.plays > 0 && r.topPct >= 0 && r.bottomPct >= 0) return new int[] { r.plays, r.topPct, r.bottomPct };
    return go.host.siteFigures();
  }

  /** The score rows every game shows, in the Match tie-breaks' order: banners, blocks, luck, objectives, Leaders. */
  public static List<EndDialog.Row> scoreRows(GameOver go, MatchScore.Figures f, int target, boolean guard) {
    List<EndDialog.Row> r = new ArrayList<>();
    r.add(new EndDialog.Row(go.t("ui.flow.row.banners", target), "" + f.banners[0], "" + f.banners[1], null, true, null));
    r.add(new EndDialog.Row(go.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1]));
    r.add(new EndDialog.Row(go.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), null, false, go.t("ui.flow.row.luckTip")));
    r.add(new EndDialog.Row(go.t("ui.flow.row.objective"), "" + f.objective[0], "" + f.objective[1]));
    r.add(new EndDialog.Row(go.t(guard ? "ui.flow.row.leaders" : "ui.flow.row.leadersOnly"), "" + f.leaders[0], "" + f.leaders[1]));
    return r;
  }

  /** The Match-over window: game 1 and game 2 (this one, the players having changed sides). */
  public static EndDialog.Model matchModel(GameOver go, MatchScore.Figures g1, MatchScore.Figures g2, String nameA, String nameB) {
    Host h = go.host;
    Object[] match = MatchScore.parse(h.options());
    boolean before = match != null && MatchScore.begunBefore((String) match[0]);
    MatchScore.Rule fixed = match == null ? null : MatchScore.Rule.of((String) match[0]);   // the Match's own, the same for both players
    List<Tie> order = new ArrayList<>(MatchScore.order(before));
    if (fixed != null) order.retainAll(fixed.ties);
    boolean same = nameA == null || nameA.equals(nameB);
    String[] who = { same ? go.t("ui.flow.match.playerN", 1) : nameA, same ? go.t("ui.flow.match.playerN", 2) : nameB };
    String[] cols = {
      "<html><center>" + esc(who[0]) + "<br><span style='font-weight:normal'>" + esc(go.t("ui.flow.match.sides", h.sideName(0), h.sideName(1))) + "</span></center></html>",
      "<html><center>" + esc(who[1]) + "<br><span style='font-weight:normal'>" + esc(go.t("ui.flow.match.sides", h.sideName(1), h.sideName(0))) + "</span></center></html>" };
    return new EndDialog.Model() {
      MatchScore.Result r() { return fixed != null ? MatchScore.decide(g1, g2, fixed.ties, fixed.guard) : MatchScore.decide(g1, g2, ties(h, before), before ? h.withGuardBefore() : h.withGuard(), before); }
      @Override public String title() { return go.t("ui.flow.match.title"); }
      @Override public String heading() { MatchScore.Result r = r(); return r.winner < 0 ? go.t("ui.flow.match.draw") : go.t("ui.flow.match.wins", who[r.winner]); }
      @Override public String sub() {
        MatchScore.Result r = r();
        String s = go.t("ui.flow.match.sub", r.banners[0], r.banners[1]);
        if (r.decidedBy != null) s += "\n" + go.t("ui.flow.match.byTie", tieText(go::t, r.decidedBy, r.withGuard, before));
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
        for (Tie t : order) {
          String a, b;
          switch (t) {
            case LUCK: a = pct(r.luck(0)); b = pct(r.luck(1)); break;
            case OBJECTIVES: a = "" + r.objective[0]; b = "" + r.objective[1]; break;
            case LEADERS: a = "" + r.lost(0); b = "" + r.lost(1); break;
            default: a = "" + r.blocksLost[0]; b = "" + r.blocksLost[1];
          }
          String k = t == Tie.LEADERS && !r.withGuard ? "LEADERS_ONLY" : t.name();
          l.add(new EndDialog.Row(go.t("ui.flow.tieName", tieText(go::t, t, r.withGuard, before)), a, b, fixed != null ? null : before ? h.tieBefore(t) : h.tie(t), r.decidedBy == t, go.t("ui.flow.tieTip." + k)));
        }
        return l;
      }
      @Override public void ticked(int row, boolean on) { int i = row - 3; if (i >= 0 && i < order.size()) h.setTie(order.get(i), on); }
      @Override public String note() {
        String v = h.canStart() ? go.varies(go.nextRule(), "ui.flow.match.variesNext") : null;   // Play the Match again starts a new one
        return go.t(fixed != null ? "ui.flow.match.noteFixed" : "ui.flow.match.note") + (v == null ? "" : "\n" + v);
      }
      @Override public List<EndDialog.Button> buttons() {
        return EndDialog.buttons(
            new EndDialog.Button(go.t("ui.flow.btn.matchAgain"), go.t("ui.flow.btn.matchAgainTip"), () -> h.restart(true, true), true, true),
            new EndDialog.Button(go.t("ui.flow.btn.exit"), go.t("ui.flow.btn.exitTip"), h::saveAndExit, false, true),
            new EndDialog.Button(go.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }

  /** The tie-breaks ticked, in the order they are tried. */
  public static List<Tie> ties(Host h) { return ties(h, false); }
  /** before: for a Match begun before core v0.189.0. */
  static List<Tie> ties(Host h, boolean before) {
    List<Tie> l = new ArrayList<>();
    for (Tie t : MatchScore.order(before)) if (before ? h.tieBefore(t) : h.tie(t)) l.add(t);
    return l;
  }

  /** A tie-break's place and words: "1. Blocks lost: fewer wins". The number is core's, whatever the game's words begin with. */
  static String tieText(Words w, Tie t, boolean guard, boolean before) {
    String s = w.t("ui.flow.tie." + (t == Tie.LEADERS && !guard ? "LEADERS_ONLY" : t.name()));
    return (MatchScore.order(before).indexOf(t) + 1) + ". " + s.replaceFirst("^\\d+\\.\\s*", "");
  }
  /** A key's words in the player's language. */
  public interface Words { String t(String key, Object... args); }
  /** A tie-break's label wherever it stands alone (the module's settings, a menu): "Match tie-break 1. Blocks lost: fewer
   *  wins". Mark, 30 Dec 2026: "these are tie break options and yet you don't say". */
  public static String tieLabel(Words w, Tie t, boolean guard) { return w.t("ui.flow.tieName", tieText(w, t, guard, false)); }

  // ---------------------------------------------------------------- the next game's options

  /** The tie-breaks of the Match the next game belongs to: this Match's own after its game 1; otherwise a new Match, with
   *  this player's settings, who starts it. Null after game 1 of a Match begun before they were fixed. */
  MatchScore.Rule nextRule() {
    Object[] match = MatchScore.parse(host.options());
    if (match != null && (Integer) match[1] == 1) return MatchScore.Rule.of((String) match[0]);
    return new MatchScore.Rule(ties(host), host.withGuard());
  }
  /** The tie-breaks asked for or agreed to for the Match about to start; null: {@link #nextRule}. */
  private MatchScore.Rule agreed;
  /** What this player was told before the start: a rule's code (agreed to), then the Match's id. */
  private String toldCode;
  private final Set<String> told = new HashSet<>();

  /**
   * This player starts a Match (the game's {@code restart}, before it asks the opponent or sets the game out): their
   * tie-breaks are fixed now, for both players. Returns the end of the request's id ("~tBL", or ""): the opponent's module
   * reads them there ({@link #askMatch}), and an older module only echoes it.
   */
  public String matchTag() {
    agreed = nextRule();
    toldCode = agreed == null ? null : agreed.code();
    return agreed == null ? "" : "~" + agreed.code();
  }
  /** The opponent asks for a Match: the question, with its tie-breaks when they differ from the standard. Keeps them, for the
   *  module that sets the game out for the player who asked. */
  public String askMatch(String question, String requestId) {
    int i = requestId.lastIndexOf('~');
    agreed = i < 0 ? null : MatchScore.Rule.of(requestId.substring(i + 1) + "z");
    toldCode = agreed == null ? null : agreed.code();
    String v = varies(agreed, "ui.flow.match.varies");
    return v == null ? question : question + "\n\n" + wrap(v);
  }
  /** The words for tie-breaks that differ from the standard, or null when there is nothing to tell. */
  String varies(MatchScore.Rule r, String key) {
    if (r == null || r.standard()) return null;
    StringBuilder b = new StringBuilder();
    for (Tie t : MatchScore.order(false)) if (r.ties.contains(t)) b.append(b.length() > 0 ? "; " : "").append(tieText(this::t, t, r.guard, false));
    return t(key, b.length() == 0 ? t("ui.flow.match.noTie") : b.toString());
  }
  /** Lines of 90 characters at most, for a message box (languages without spaces break anywhere). */
  static String wrap(String s) {
    java.text.BreakIterator it = java.text.BreakIterator.getLineInstance(); it.setText(s);
    StringBuilder b = new StringBuilder(); int line = 0;
    for (int a = it.first(), e = it.next(); e != java.text.BreakIterator.DONE; a = e, e = it.next()) {
      String w = s.substring(a, e); int n = 0;
      for (int k = 0; k < w.length(); k++) n += w.charAt(k) > 0x2e80 ? 2 : 1;
      if (line > 0 && line + n > 90) { b.append('\n'); line = 0; }
      b.append(w); line += n;
    }
    return b.toString();
  }

  /**
   * The Match option for the game that follows this one, when it is played as a Match: after game 1, the return game
   * carrying game 1's figures; after game 2, game 1 of a new Match. {@code gameId} names this game (any text; CCN uses
   * a hash of its first action). The game removes this game's own Match option ({@link MatchScore#OPTION}) first.
   */
  public String nextMatchOption(String gameId, MatchScore.Figures now) {
    Object[] match = MatchScore.parse(host.options());
    boolean secondNow = match != null && (Integer) match[1] == 2;
    MatchScore.Rule r = agreed != null ? agreed : nextRule();
    agreed = null;
    String id = match != null && !secondNow ? (String) match[0] : MatchScore.newId(gameId, r);
    told.add(id);   // this player started it, or agreed to it
    return secondNow ? MatchScore.option(id, 1, null) : MatchScore.option(id, 2, now);
  }

  /**
   * After each refresh of a live game (not while a log is stepped through): a Match's game is in its first turn, its
   * tie-breaks differ from the standard, and this player has not been told: a window says so. That is the opponent in a
   * turn-based game, who was not asked. Returns the words shown, or null.
   */
  public String matchBegins() {
    Object[] match = MatchScore.parse(host.options());
    if (match == null || host.turns() > 1 || told.contains(match[0])) return null;
    MatchScore.Rule r = MatchScore.Rule.of((String) match[0]);
    told.add((String) match[0]);
    boolean knew = r != null && r.code().equals(toldCode);
    toldCode = null;
    String v = knew ? null : varies(r, "ui.flow.match.varies");
    if (v != null && !java.awt.GraphicsEnvironment.isHeadless()) SwingUtilities.invokeLater(() -> {
      JDialog d = new JOptionPane(wrap(v), JOptionPane.INFORMATION_MESSAGE).createDialog(host.owner(), t("ui.flow.match.startTitle"));
      d.setModal(false); d.setVisible(true);
    });
    return v;
  }

  // ---------------------------------------------------------------- small helpers

  public static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  static String pct(double v) { return Double.isNaN(v) ? "–" : Math.round(100 * v) + "%"; }
  static String column(String side, String player, String tag, String colour) {
    return "<html><center>" + esc(side) + (player == null ? "" : "<br><span style='font-weight:normal'>" + esc(player) + "</span>")
        + "<br><span style='font-size:90%;color:" + colour + "'>" + esc(tag) + "</span></center></html>";
  }
  static String column(String side, String player) { return "<html><center>" + esc(side) + (player == null ? "" : "<br><span style='font-weight:normal'>" + esc(player) + "</span>") + "</center></html>"; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;"); }
}
