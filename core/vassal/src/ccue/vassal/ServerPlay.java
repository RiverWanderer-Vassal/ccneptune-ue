package ccue.vassal;

import ccue.table.Identity;
import ccue.ui.Strings;
import java.awt.Component;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import VASSAL.build.GameModule;
import VASSAL.configure.StringConfigurer;

/**
 * Play by email held on the server (core {@link RoomLink}; scope doc "Shared UE game rooms", Mark's go of 7 Dec 2026).
 * A game started "By email" opens a room on the fair play service: every action is sent there as it is made, and the
 * opponent opens the game from the server (Games on the server…) with no file to swap. While both have the game open,
 * actions also arrive live. The game's log is still written here as before.
 *
 * <p>Anticipated moves are kept as UE play by email has them: an answer assumed for the absent opponent goes to the
 * room marked assumed. It and what follows stay pending, seen by the two players only (never by observers or
 * spectator links), until the opponent confirms it (by playing on) or answers differently, which drops it and what
 * followed. Bot games never use the server (core principle: bot games are "here" games).
 *
 * <p>In core since v0.240.0 (shared services, step 2, docs/plans/shared-services-move.md): it was copied into every game
 * from Napoleonics'. The game gives its words, its game and its window through {@link Host}. One module runs in a
 * Vassal process, so the games list, the waiting count and the player names are kept once ({@link #HOST}).
 */
public final class ServerPlay {
  public static final Logger LOG = Logger.getLogger(ServerPlay.class.getName());

  /** What is the game's: its words, the game open now, its window. Everything is asked on the event thread unless said. */
  public interface Host {
    /** The package-style prefix ("ccnue"): the preference names ({@code <prefix>.serverGames}), threads, the tests' {@code <prefix>.moveDays}. */
    String prefix();
    /** An army's name as players read it, from the seat's army: by default a Napoleonics-style nation name, "FRENCH" to
     *  "French"; a game whose armies are the scenario's own side names ("Sassanid Persian") returns it unchanged. */
    default String armyName(String army) { return army == null || army.isEmpty() ? army : army.charAt(0) + army.substring(1).toLowerCase(); }
    Strings words();
    /** The module's window, for the dialogs. */
    Component holder();
    /** This module's version ("0.1.560") and name. */
    String version();
    String moduleName();
    /** The player's name as Vassal has it. */
    String localName();
    /** Whether a game is open. */
    boolean gameOpen();
    /** The open game's actions (encoded, as saved), and how many it has (a finished game's last card records included). */
    List<String> history();
    int historySize();
    /** Whether the open game's last step revealed something (dice, a card): the room cannot take it back. */
    boolean lastStepRevealed();
    /** Whose decision comes next in the open game (seat, kind, turn); null when it is over. mover: the seat that just moved. */
    RoomLink.Awaiting awaiting(String mover);
    /** The game replayed from the scenario's text through these actions: whether its last step revealed something, and
     *  whose decision follows (as {@link #awaiting}). Off the event thread. */
    Step replayed(String scenarioText, List<String> actions, String mover);
    /** The seat of the first decision of a new game of this scenario (after no actions), or null. Off the event thread. */
    String firstSeat(String scenarioText);
    /** A record at the end of the history that stays on this computer (a hidden-hands game's cards once it is over). */
    boolean keptHere(String action);
    /** The kind of an action, for the room's audit page ("MOVE"), or "?". */
    String actionKind(String action);
    /** The first of these actions this module's rules refuse, from the scenario's start: {its index, why}; null if none
     *  (or one this module cannot read). Off the event thread. */
    String[] firstRefused(String scenarioText, List<String> actions);
    /** The board is still showing the last move (animations, dice) or its sounds play: the next waits. */
    boolean busy();
    /** Redraw the board and panels. */
    void refresh();
    /** The seat this computer plays ("TOP"), or null. */
    String mySeat();
    /** A game against a bot (never on the server: bot games are "here" games). */
    boolean botGame();
    /** No room opens for this game (a bot game, or no seat): what the game does instead (a saved game by email). */
    default void noRoom() {}
    /** The room could not be opened (after the chat note): what to do instead (by email as before; the Fair Play sign-in). */
    void notOpened(Exception e);
    /** The name the service knows the game's scenario by, and the game's dice game when it has one (else null). */
    String serviceLabel();
    String diceGame();
    /** The seats and their armies for the room ("TOP" -> "FRENCH"), in seat order. */
    Map<String, String> seatArmies();
    /** A seat's army as the game lists it ("French"). */
    String rosterName(String seat);
    /** The open game's scenario (its name), and a scenario's text (null when this module has none: a Guest). */
    String scenarioName();
    String scenarioText(String scenario);
    /** Keep a scenario's text that came with the room (a Guest). */
    void carry(String scenario, String text);
    /** Apply an action from the room as if from the table (sd: the seat, with "*" for an answer assumed for the absent
     *  opponent); the reason this computer's rules refused it, or null. */
    String receive(String sd, String action);
    /** A short note over the board. */
    void flash(String text);
    /** Load the game from the scenario through these actions with no side question (the seat is the room's), keeping
     *  the room's carried text when asked; the reason the moves could not all be rebuilt, or null. */
    String load(String scenario, List<String> actions, boolean keepCarried);
    /** Take this seat (the room's) without asking. */
    void claimSide(String seat);
    /** A refusal in the player's words when the game words it itself (Fair Play sign-in, a ban); null: core's. */
    default String refusalWhy(Exception e) { return null; }
    /** The game code dialog's title ("By email"). */
    default String emailTitle() { return words().t("ui.where.EMAIL"); }
    /** A short note in the module's chat. */
    default void warn(String text) { GameModule.getGameModule().warn(text); }
  }
  /** A replayed game's last step: whether it revealed something, and whose decision follows. */
  public static final class Step {
    public final boolean revealed; public final RoomLink.Awaiting next;
    public Step(boolean revealed, RoomLink.Awaiting next) { this.revealed = revealed; this.next = next; }
  }

  /** The module's host (one module to a Vassal process). */
  static volatile Host HOST;
  /** An army's name by the module's Host (the default before the module made one). */
  static String armyOf(String army) {
    Host h = HOST;
    if (h != null) return h.armyName(army);
    return army == null || army.isEmpty() ? army : army.charAt(0) + army.substring(1).toLowerCase();
  }
  static Strings w() { return HOST.words(); }
  static String t(String key, Object... args) { return HOST.words().t(key, args); }
  /** The preference that lists this computer's games on the server. */
  public static String prefGames() { return HOST.prefix() + ".serverGames"; }

  final Host m;
  RoomLink link; String seat; RoomLink.SeatToken token; volatile WebSocket socket; volatile boolean closing;
  /** The game open from the server (its id), and the actions still to play back since this player last had it. */
  String game; final java.util.ArrayDeque<RoomLink.Action> backlog = new java.util.ArrayDeque<>(); javax.swing.Timer playing;

  /**
   * Plays back the opponent's moves since this player last had the game, one at a time, each once the board has
   * finished the last (its animations, dice and log lines as in live play). Live actions that arrive meanwhile join
   * the queue. On the event thread.
   */
  void playBack(List<RoomLink.Action> later) {
    backlog.clear(); backlog.addAll(later); playedBack = later.size();
    if (backlog.isEmpty()) { seenNow(); return; }
    m.warn(t(backlog.size() == 1 ? "ui.server.playBack1" : "ui.server.playBack", backlog.size()));
    startPlayer(1200);
  }
  /** Applies the backlog one move at a time, each once the board and the sounds of the one before have finished. */
  void startPlayer(int firstDelay) {
    if (playing != null) playing.stop();
    playing = new javax.swing.Timer(400, e -> {
      if (link == null || !m.gameOpen()) { ((javax.swing.Timer) e.getSource()).stop(); backlog.clear(); return; }
      if (m.busy()) return;
      RoomLink.Action a = backlog.poll();
      if (a == null) { ((javax.swing.Timer) e.getSource()).stop(); playing = null; seenNow(); m.refresh(); return; }
      if (a.n <= m.historySize()) return;
      if (a.n != m.historySize() + 1) { ((javax.swing.Timer) e.getSource()).stop(); playing = null; backlog.clear(); resync(); return; }
      apply(a);
    });
    playing.setInitialDelay(firstDelay); playing.start();
  }
  /** How many moves the last opening played back (tests). */
  public int playedBack;
  public boolean playingBack() { return playing != null && playing.isRunning(); }
  void seenNow() { if (game != null && m.gameOpen()) seen(game, held(m.history()).size()); }

  /** The room's state as last seen (timers: due time, out of time, ended). */
  public volatile RoomLink.State last;
  /** Set when New game › By email is chosen; the room opens once the game has started. */
  public boolean wanted;
  final ExecutorService out = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, HOST.prefix() + "-room"); t.setDaemon(true); return t; });

  /** The module's one ServerPlay (the latest made), for the player names' calls back. */
  static volatile ServerPlay CURRENT;
  public ServerPlay(Host m) { this.m = m; HOST = m; CURRENT = this; }
  /** Player names, invitations and the game list (core ServerNames, v0.236.0; shared services, step 1). Its calls back
   *  reach the module's own ServerPlay. */
  public static final ServerNames NAMES = new ServerNames(new ServerNames.Host() {
    ServerPlay sp() { return CURRENT; }
    @Override public String prefix() { return HOST.prefix(); }
    @Override public Strings words() { return (k, a) -> HOST.words().t(k, a); }   // asked when the names first speak, after the host is set
    @Override public String playerSecret() { return ServerPlay.playerSecret(); }
    @Override public String reason(Exception e) { return ServerPlay.reason(e); }
    @Override public void fail(Component near, String why) { ServerPlay.fail(near, why); }
    @Override public String when(String iso) { return ServerPlay.when(iso); }
    @Override public void showCode(String id) { ServerPlay s = sp(); if (s != null) s.showCode(id); }
    @Override public void chooseLocal(Component near) { ServerPlay s = sp(); if (s != null) s.chooseLocal(near); }
    @Override public void open(String game, Component near, String seat, boolean elsewhere) { ServerPlay s = sp(); if (s != null) s.open(game, near, seat, elsewhere); }
    @Override public void enterCode(Component near) { ServerPlay s = sp(); if (s != null) s.enterCode(near); }
    @Override public java.util.logging.Logger log() { return LOG; }
  });

  public boolean active() { return link != null && m.gameOpen(); }

  // ------------------------------------------------------------ identity and the list of games

  /**
   * This computer's own identity: the games seated with it before the player signed in with Discord (and every game of
   * a player who never does) keep using it. Never the Vassal password.
   */
  public static Identity identity() { return AccountIdentity.get().local(); }
  /** Games this computer plays with the account identity (signed in with Discord: the same on every computer). */
  static String prefAccountGames() { return HOST.prefix() + ".serverGamesAccount"; }
  /**
   * The identity a game's seat is held with (Mark, 8 Dec 2026, "Use Discord sign-in as player identity"): the account's
   * for a game seated with it (or moved onto it); this computer's own for a game it already had; for a game new to this
   * computer, the one new seats are taken with now ({@link AccountIdentity#current}).
   */
  static Identity identityFor(String game) {
    AccountIdentity ai = AccountIdentity.get();
    if (ai.account() != null && accountGames().contains(game)) return ai.account();
    if (games().containsKey(game) || !ai.signedIn()) return ai.local();
    markAccount(game, true);
    return ai.account();
  }
  static RoomLink.SeatToken tokenFor(String game) { return RoomLink.token(identityFor(game).secret(RoomLink.PURPOSE), game); }
  /** The secret the service knows this player by, for Discord notes, names and the game list: the account identity's
   *  when signed in (linked to the same Discord account on every computer), else this computer's own. Never the Vassal password. */
  public static String playerSecret() { return AccountIdentity.serviceSecret(AccountIdentity.get().current()); }

  static java.util.Set<String> accountGames() {
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    String key = prefAccountGames();
    if (prefs.getOption(key) == null) prefs.addOption(null, new StringConfigurer(key, null, ""));
    java.util.Set<String> out = new java.util.LinkedHashSet<>(); Object v = prefs.getValue(key);
    if (v != null) for (String x : v.toString().split("\\s+")) if (x.matches("[0-9a-f]{32}")) out.add(x);
    return out;
  }
  static synchronized void markAccount(String game, boolean on) {
    java.util.Set<String> g = accountGames();
    if (on ? !g.add(game) : !g.remove(game)) return;
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    prefs.setValue(prefAccountGames(), String.join(" ", g)); try { prefs.save(); } catch (Exception e) { /* written again on exit */ }
  }

  /**
   * Checks the Discord sign-in (core AccountIdentity.refresh: the first time, the account identity is taken) and, signed
   * in, moves this computer's turn-based seats held with its own identity onto the account identity, so they follow the
   * player to every computer (service /players/take; the room checks the seat is the account's). The game open now is
   * left until it is closed (its connection would be cut). Off the event thread; never throws.
   */
  public static void identityCheck(String openGame) {
    try {
      AccountIdentity ai = AccountIdentity.get();
      ai.refresh(DiceService.url);
      if (!ai.signedIn()) return;
      java.util.Set<String> acc = accountGames(); String secret = AccountIdentity.serviceSecret(ai.account());
      for (Map.Entry<String, String> e : games().entrySet()) {
        String id = e.getKey(); if (acc.contains(id) || id.equals(openGame)) continue;
        boolean all = true;
        for (String seat : sides(e.getValue())) {
          try { RoomLink.Players.take(DiceService.url, secret, id, seat, RoomLink.token(ai.account().secret(RoomLink.PURPOSE), id)); }
          catch (Exception ex) { all = false; LOG.log(Level.FINE, "seat not moved to the account: " + id, ex); }
        }
        if (all && !sides(e.getValue()).isEmpty()) markAccount(id, true);
      }
    } catch (Exception e) { LOG.log(Level.FINE, "Discord identity check", e); }
  }

  /** This player's games on the server: game id → "scenario\tside\tarmy". */
  public static Map<String, String> games() {
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs(); String key = prefGames();
    if (prefs.getOption(key) == null) prefs.addOption(null, new StringConfigurer(key, null, ""));
    Map<String, String> g = new LinkedHashMap<>();
    Object v = prefs.getValue(key);
    if (v != null) for (String line : v.toString().split("\n")) { String[] p = line.split("\t", 2); if (p.length == 2 && p[0].matches("[0-9a-f]{32}")) g.put(p[0], p[1]); }
    return g;
  }
  /**
   * Keeps a game in this computer's list. Both seats of a game can be played from one computer (two Vassal windows, as
   * Mark tests: 7 Dec 2026), and they share one preferences file: the sides are joined ("TOP+BOTTOM"), never replaced,
   * or the first seat's game stopped counting as waiting for it.
   */
  static void remember(String game, String scenario, String side, String army) {
    Map<String, String> g = games(); String[] old = g.containsKey(game) ? g.get(game).split("\t") : new String[0];
    String sides = side, armies = army;
    if (old.length > 2 && !sides(g.get(game)).contains(side)) { sides = old[1].trim() + "+" + side; armies = old[2].trim() + "+" + army; }
    else if (old.length > 2) { sides = old[1].trim(); armies = old[2].trim(); }
    g.remove(game); g.put(game, scenario + "\t" + sides + "\t" + armies + (old.length > 3 ? "\t" + old[3] : ""));
    store(g);
  }
  /** Whether the room accepts this computer's token for that seat (it holds the seat). Off the event thread. */
  static boolean holds(String game, String seat) {
    try { new RoomLink(game).actions(0, seat, tokenFor(game)); return true; } catch (Exception e) { return false; }
  }
  /** The seats this computer holds in a game, from its list entry ("scenario\tTOP+BOTTOM\t..."). */
  public static List<String> sides(String entry) {
    String[] p = entry == null ? new String[0] : entry.split("\t");
    List<String> out = new ArrayList<>(); if (p.length > 1) for (String x : p[1].split("\\+")) if (!x.trim().isEmpty()) out.add(x.trim());
    return out;
  }
  static void store(Map<String, String> g) {
    StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : g.entrySet()) b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    prefs.setValue(prefGames(), b.toString()); try { prefs.save(); } catch (Exception e) { }
  }
  /** How far this player has seen the game (actions), for playing back the opponent's moves on opening (Mark, 7 Dec 2026). */
  static void seen(String game, int n) {
    Map<String, String> g = games(); String v = g.get(game); if (v == null) return;
    String[] p = v.split("\t"); if (p.length < 3) return;
    String nv = p[0] + "\t" + p[1] + "\t" + p[2] + "\t" + n;
    if (!nv.equals(v)) { g.put(game, nv); store(g); }
  }
  static int seenOf(String game) {
    String v = games().get(game); if (v == null) return -1;
    String[] p = v.split("\t"); try { return p.length > 3 ? Integer.parseInt(p[3].trim()) : -1; } catch (NumberFormatException e) { return -1; }
  }
  /** A game the server removed (service 0.5.1: unjoined after 7 days, others 90 days after their last move) leaves the list. */
  public static void forget(String game) { Map<String, String> g = games(); if (g.remove(game) != null) store(g); }

  // ------------------------------------------------------------ a new game by email: open its room

  /** Called once the game has started (its START applied and sent). */
  public void afterStart() {
    if (!wanted) return;
    wanted = false;
    if (!m.gameOpen()) return;
    final String me = m.mySeat();
    if (me == null || m.botGame()) { m.noRoom(); return; }   // never with a bot
    final String scen = m.serviceLabel(); final List<String> history = m.history(); final String dice = m.diceGame();
    final Map<String, String> seats = new LinkedHashMap<>(m.seatArmies()); final String text = m.scenarioText(scen);
    final double days = askMoveTimer();
    new Thread(() -> {
      try {
        String id = dice != null ? dice : DiceService.newGame(scen);
        RoomLink l = new RoomLink(id);
        RoomLink.State st = l.open(m.version(), scen, seats, m.firstSeat(text), days);
        RoomLink.SeatToken t = tokenFor(id);
        l.claim(me, t, m.localName(), RoomLink.Notes.hash(playerSecret()));
        RoomText.put(id, me, t, text);   // for a Guest opponent (service 0.6.6)
        link = l; seat = me; token = t; game = id;
        remember(id, scen, me, m.rosterName(me)); checkedAt = 0;
        // the actions made so far (the START and anything since), each with whose decision followed it
        for (int i = 0; i < history.size(); i++) sendAt(history, i);
        listen();
        String theirs = null; for (String x : seats.keySet()) if (!x.equals(me)) theirs = x;
        final String other = theirs;
        // signed in with Discord: invite the opponent by name (Mark, 7 Dec 2026); else, or "Anyone with the code", the code
        SwingUtilities.invokeLater(() -> { timers(st, false); NAMES.whoAreYouPlaying(id, other, m.holder()); });
      } catch (Exception e) {
        LOG.log(Level.INFO, "room not opened", e);
        // sign-in needed for Fair Play (offered once a session) or banned (core v0.95.0, docs/fair-play.md rule 14)
        SwingUtilities.invokeLater(() -> { m.warn(t("ui.server.notOpened", reason(e))); m.notOpened(e); });
      }
    }, HOST.prefix() + "-room-open").start();
  }

  /**
   * The move timer (Mark, 7 Dec 2026: "a timer on games"; as Board Game Arena): how long each player may take over a
   * move. Half way the player to move gets a Discord reminder; when it runs out the opponent may claim the game.
   */
  double askMoveTimer() {
    String fixed = System.getProperty(HOST.prefix() + ".moveDays");   // tests (harness/ServerPbemHarness): no question
    if (fixed != null) return Double.parseDouble(fixed);
    String[] o = { t("ui.server.timer1"), t("ui.server.timer3"), t("ui.server.timer7"), t("ui.server.timer30") };
    double[] d = { 1, 3, 7, 30 };   // no "no timer" (Mark, 8 Dec 2026: "allow a 30 day per move option. Don't allow forever.")
    Object pick = JOptionPane.showInputDialog(m.holder(), "<html><body style='width:380px'>" + t("ui.server.timerAsk") + "</body></html>",
        t("ui.server.timerTitle"), JOptionPane.QUESTION_MESSAGE, null, o, o[1]);
    for (int i = 0; i < o.length; i++) if (o[i].equals(pick)) return d[i];
    return 3;   // closed: the default
  }

  // ------------------------------------------------------------ timers (service 0.5.1)

  static String names(RoomLink.State st, String seat) {
    for (RoomLink.Seat x : st.seats) if (x.seat.equals(seat)) return x.name != null ? x.name : x.army;
    return seat;
  }
  public static String when(String iso) {
    try {
      return java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
          .withLocale(java.util.Locale.getDefault()).withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.parse(iso));
    } catch (RuntimeException e) { return iso; }
  }
  /** Says what the room's timers mean for this player: the due time on opening, out of time, the end. On the event thread. */
  void timers(RoomLink.State st, boolean change) {
    RoomLink.State before = last; last = st;
    if (st == null || !st.open) return;
    Host gm = m;
    if (st.ended != null) {
      if (before == null || before.ended == null) gm.warn(t("ui.server.ended", names(st, st.ended.loser), names(st, st.ended.winner)));
      return;
    }
    String out = st.timedOutSeat, was = before == null ? null : before.timedOutSeat;
    if (out != null && !out.equals(was)) {
      if (out.equals(seat)) gm.warn(t("ui.server.outOfTimeMe"));
      else gm.warn(t("ui.server.outOfTimeThem", names(st, out)));
    } else if (!change && st.moveDays > 0 && st.moveDue != null)
      gm.warn(t("ui.server.timerChat", st.moveDays == Math.rint(st.moveDays) ? String.valueOf((int) st.moveDays) : String.valueOf(st.moveDays), when(st.moveDue)));
  }
  /** The opponent ran out of time and the game is not over: this player may claim it. */
  public boolean mayClaim() { RoomLink.State st = last; return active() && st != null && st.ended == null && st.timedOutSeat != null && !st.timedOutSeat.equals(seat); }
  public void claim(Component near) {
    if (!mayClaim()) return;
    if (JOptionPane.showConfirmDialog(near, t("ui.server.claimAsk", names(last, last.timedOutSeat)), t("ui.server.claim"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try { RoomLink.State st = l.end(s, t); SwingUtilities.invokeLater(() -> timers(st, true)); }
      catch (Exception e) { fail(near, reason(e)); }
    });
  }

  public void showCode(String id) {
    javax.swing.JTextField code = new javax.swing.JTextField(id); code.setEditable(false); code.selectAll();
    JOptionPane.showMessageDialog(m.holder(), new Object[] { t("ui.server.opened"), code }, m.emailTitle(), JOptionPane.INFORMATION_MESSAGE);
  }

  // ------------------------------------------------------------ sending

  /**
   * A local action was just applied and sent to the table (sd: the side of the decision it answered, with "*" when it
   * was an answer assumed for the absent opponent). Sends it to the room, in order.
   */
  public void sent(String sd) {
    if (!active()) return;
    final List<String> history = held(m.history()); final int n = history.size();
    if (n < m.historySize()) return;   // the finished game's cards: each computer records them itself, the room is closed
    if (game != null) seen(game, n);
    final boolean fixed = m.lastStepRevealed(), assumed = sd != null && sd.endsWith("*");
    final RoomLink.Awaiting next = m.awaiting(seat);
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try {
        if (unsent) flush(l, history, n - 1);   // earlier moves that did not get through go first
        l.send(s, t, n, history.get(n - 1), fixed, assumed, next);
        unsent = false;
      }
      catch (DiceService.Refused e) { refused(e); }
      catch (Exception e) { failed(e); }
    });
  }
  /**
   * The moves the room holds: a hidden-hands game's last record, every card once it is over, stays on this computer (the
   * room takes no move after the end, and each player's computer asks for the cards and records them itself; the bot test
   * by email of 31 Dec 2026 found the refusal, which took the cards away again).
   */
  List<String> held(List<String> h) {
    int n = h.size(); while (n > 0 && m.keptHere(h.get(n - 1))) n--;
    return n == h.size() ? h : new ArrayList<>(h.subList(0, n));
  }
  /** A move that did not get through: tried again every half minute (and before the next move) until it does. */
  volatile boolean unsent;
  void failed(Exception e) {
    LOG.log(Level.INFO, "room send", e);
    boolean first = !unsent; unsent = true;
    if (first) SwingUtilities.invokeLater(() -> m.warn(t("ui.server.sendFailed", reason(e))));
    final RoomLink l = link;
    javax.swing.Timer retry = new javax.swing.Timer(30000, ev -> {
      ((javax.swing.Timer) ev.getSource()).stop();
      if (link != l || !unsent || !m.gameOpen()) return;
      final List<String> h = held(m.history());
      out.execute(() -> { try { flush(l, h, h.size()); unsent = false; } catch (DiceService.Refused x) { refused(x); } catch (Exception x) { failed(x); } });
    });
    retry.start();
  }
  /** Sends the first upto actions of history the room does not have yet (whose decision followed each, by replay). */
  void flush(RoomLink l, List<String> history, int upto) throws Exception {
    for (int i = l.state().count; i < upto; i++) sendAt(history, i);
  }

  /** Sends history[i] (opening a room), working out whose decision followed it by replaying up to it. */
  void sendAt(List<String> history, int i) throws Exception {
    Step at = m.replayed(m.scenarioText(m.scenarioName()), history.subList(0, i + 1), seat);
    link.send(seat, token, i + 1, history.get(i), at.revealed, false, at.next);
  }

  /** Undo here (Back/Reset): the room takes back the same actions, or refuses (past dice, a draw, an answer). */
  public void undone(int size) {
    if (!active()) return;
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try { if (l.state().count > size) l.takeBack(s, t, size + 1); }
      catch (DiceService.Refused e) { refused(e); }
      catch (Exception e) { LOG.log(Level.INFO, "room takeback", e); }
    });
  }

  void refused(DiceService.Refused e) {
    LOG.info("room refused: " + e.status + " " + e.getMessage());
    SwingUtilities.invokeLater(() -> { m.warn(t("ui.server.refused", reason(e))); resync(); });
  }

  // ------------------------------------------------------------ receiving

  /** Live updates while the game is open here; reconnects after a drop. */
  void listen() {
    if (link == null || closing) return;
    try {
      final RoomLink l = link;
      socket = l.live(seat, token, msg -> SwingUtilities.invokeLater(() -> onMessage(l, msg)), err -> {
        if (closing || link != l) return;
        new javax.swing.Timer(10000, e -> { ((javax.swing.Timer) e.getSource()).stop(); if (link == l && !closing) out.execute(this::listen); }).start();
      });
    } catch (Exception e) { LOG.log(Level.INFO, "room live", e); }
  }

  void onMessage(RoomLink l, Map<?, ?> msg) {
    if (link != l || !m.gameOpen()) return;
    Object type = msg.get("type");
    if ("action".equals(type)) {
      RoomLink.Action a = RoomLink.actionOf(msg);
      int have = m.historySize();
      if (a.n <= have) return;   // ours, or already here
      if (playingBack()) { backlog.add(a); return; }
      // live moves too wait for the board and the sounds of the move before (the bell after the hits)
      if (a.n == have + 1 && m.busy()) { backlog.add(a); startPlayer(0); return; }
      if (a.n == have + 1) { apply(a); seenNow(); } else resync();
    } else if ("takeback".equals(type)) resync();
    else if ("state".equals(type)) timers(RoomLink.stateOf(msg), true);
  }

  /** One action from the room, applied as if it came from the table. */
  void apply(RoomLink.Action a) {
    String sd = a.assumedFor != null ? a.assumedFor + "*" : a.seat;
    String why = m.receive(sd, a.action);
    if (why != null) flag(link, game, seat, token, a, why);
    if (a.assumedFor != null && a.assumedFor.equals(seat)) m.flash(t("ui.server.assumedForYou"));
  }

  // ------------------------------------------------------------ rules flags (Mark, 8 Dec 2026: "middle ground")

  /**
   * Another seat's move failed this computer's rules check: the player is told, and the room keeps it for the game's
   * audit page (RoomFlag). This computer's own moves are never flagged; each move once per game opened.
   */
  void flag(RoomLink l, String id, String mySeat, RoomLink.SeatToken t, RoomLink.Action a, String why) {
    if (l == null || id == null || mySeat == null || a == null || mySeat.equals(a.seat) || !flagged.add(id + "#" + a.n)) return;
    m.warn(t("ui.server.flagged", a.n, seatName(a.seat), why));
    String kind; try { kind = m.actionKind(a.action); } catch (RuntimeException e) { kind = "?"; }
    final String v = m.version(), rec = kind + ": " + why;   // the audit page: what kind of move, and why it was refused
    out.execute(() -> RoomFlag.report(id, mySeat, t, a.n, rec, v));
  }
  private final java.util.Set<String> flagged = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
  /** The rooms' seats (TOP, BOTTOM) by their armies, for the chat: from the game last opened. */
  private final Map<String, String> armies = new java.util.concurrent.ConcurrentHashMap<>();
  private String seatName(String s) {
    String a = s == null ? null : armies.get(s); if (a == null) a = s;
    return a == null || a.isEmpty() ? "?" : m.armyName(a);
  }

  /**
   * The room's moves could not be rebuilt here: find the first one this computer's rules refuse (off the event thread,
   * on a game of its own) and flag it if another seat made it. A move this module cannot read (a newer module's) is not flagged.
   */
  void flagRebuild(RoomLink l, String id, String mySeat, RoomLink.SeatToken t, List<RoomLink.Action> acts, String scen) {
    final String text = m.scenarioText(scen);
    if (text == null || acts == null || acts.isEmpty()) return;
    out.execute(() -> {
      List<String> h = new ArrayList<>(); for (RoomLink.Action a : acts) h.add(a.action);
      String[] r;
      try { r = m.firstRefused(text, h); } catch (RuntimeException e) { return; }
      if (r == null) return;
      final RoomLink.Action a = acts.get(Integer.parseInt(r[0])); final String why = r[1];
      SwingUtilities.invokeLater(() -> flag(l, id, mySeat, t, a, why));
    });
  }

  /** Brings this game into line with the room (after a refusal, a take-back, or a gap). */
  void resync() {
    if (!active()) return;
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try {
        List<RoomLink.Action> acts = l.actions(0, s, t);
        List<String> h = new ArrayList<>(); for (RoomLink.Action a : acts) h.add(a.action);
        SwingUtilities.invokeLater(() -> {
          if (link != l || !m.gameOpen() || h.equals(held(m.history()))) return;
          String scen = m.scenarioName();
          if (m.load(scen, h, false) != null) flagRebuild(l, game, s, t, acts, scen);
          m.refresh();
        });
      } catch (Exception e) { LOG.log(Level.INFO, "room resync", e); }
    });
  }

  // ------------------------------------------------------------ games waiting for this player (Mark, 7 Dec 2026)

  /** The player's games on the server whose next decision is theirs (game ids), from the last check; null before it. */
  public static volatile List<String> waiting;
  public static volatile long checkedAt;

  /**
   * Opening the module (Mark, 7 Dec 2026: "an indication of offline games awaiting attention when you open the
   * module"): ask the room of each remembered game whose decision is next. Only confirmed actions count (a room's
   * public state hides anticipated moves), so a game where the opponent answered a choice for you is waiting for you
   * too. A game that is over or gone is left out; one made with another version counts (opening it says to update).
   * Off the event thread; done on it.
   */
  public static void checkWaiting(Runnable done) {
    Map<String, String> g = games();
    ServerPlay cur = CURRENT; final String openNow = cur != null && cur.active() ? cur.game : null;
    new Thread(() -> {
      identityCheck(openNow);   // signed in with Discord: the account identity, and this computer's seats moved onto it
      List<String> w = new ArrayList<>(), gone = new ArrayList<>();
      // signed in with Discord (service 0.6.0): the account's games on every computer, and invitations, from one call
      RoomLink.Players.Games acc = NAMES.fetch();
      java.util.Set<String> known = new java.util.HashSet<>();
      // a check that could not reach the service is no answer: the games it could not ask about keep their last count
      // (Mark, 8 Dec 2026: the Dock's "1" went while the Start Screen still said "Your move: 1", with no move made)
      boolean unsure = acc == null && NAMES.last != null;
      if (acc != null) {
        for (RoomLink.Players.Game x : acc.games) {
          if (!ccue.engine.Fair.SERVICE_MODULE.equals(x.module)) continue;
          known.add(x.game);
          if (x.myMove && x.ended == null) w.add(x.game);
        }
        for (RoomLink.Players.Invite i : acc.invites) if (ccue.engine.Fair.SERVICE_MODULE.equals(i.module) && !w.contains(i.game)) w.add(i.game);
      }
      for (Map.Entry<String, String> e : g.entrySet()) {
        if (known.contains(e.getKey())) continue;
        try {
          String[] p = e.getValue().split("\t");
          List<String> mine = sides(e.getValue());
          RoomLink.State st = new RoomLink(e.getKey()).state();
          if (st.removed) { gone.add(p[0]); known.add(e.getKey()); forget(e.getKey()); continue; }
          if (st.open && st.ended == null && st.awaiting != null && !mine.contains(st.awaiting.seat) && holds(e.getKey(), st.awaiting.seat)) {
            // this computer holds the seat to move too (both seats played here; an older module kept only the last
            // seat it opened, Mark's ShinyMac 7 Dec 2026): the room accepts its token, so the list is repaired
            String army = st.awaiting.seat; for (RoomLink.Seat x : st.seats) if (x.seat.equals(army)) army = armyOf(x.army);
            remember(e.getKey(), p[0], st.awaiting.seat, army); mine.add(st.awaiting.seat);
          }
          if (st.open && st.ended == null && st.awaiting != null && mine.contains(st.awaiting.seat)) w.add(e.getKey());
          known.add(e.getKey());
        } catch (Exception ex) { unsure = true; LOG.log(Level.INFO, "room state", ex); }
      }
      List<String> before = waiting;
      if (unsure && before != null) for (String id : before) if (!known.contains(id) && !w.contains(id)) w.add(id);
      waiting = w; checkedAt = System.currentTimeMillis();
      if (!gone.isEmpty()) SwingUtilities.invokeLater(() -> HOST.warn(t("ui.server.removedChat", String.join(", ", gone))));
      if (done != null) SwingUtilities.invokeLater(done);
    }, HOST.prefix() + "-room-waiting").start();
  }

  /**
   * The count on the application icon, as Mail shows unread mail (Mark, 7 Dec 2026): the number of games on the server
   * waiting for this player, on the Dock icon on a Mac (and the taskbar button where Windows supports a badge); none
   * at 0. Only while Vassal runs: a closed module asks nobody.
   */
  public static void badge(java.awt.Window w) {
    List<String> l = waiting; int n = l == null ? 0 : l.size();
    try {
      if (!java.awt.Taskbar.isTaskbarSupported()) return;
      java.awt.Taskbar t = java.awt.Taskbar.getTaskbar();
      if (t.isSupported(java.awt.Taskbar.Feature.ICON_BADGE_NUMBER)) t.setIconBadge(n > 0 ? Integer.toString(n) : null);
      else if (w != null && t.isSupported(java.awt.Taskbar.Feature.ICON_BADGE_IMAGE_WINDOW)) t.setWindowIconBadge(w, n > 0 ? badgeImage(n) : null);
    } catch (Throwable e) { LOG.log(Level.FINE, "badge", e); }
  }
  static java.awt.Image badgeImage(int n) {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    java.awt.Graphics2D g = im.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new java.awt.Color(0xd0, 0x2a, 0x1e)); g.fillOval(0, 0, 16, 16);
    g.setColor(java.awt.Color.WHITE); g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, n > 9 ? 9 : 11));
    String s = n > 9 ? "9+" : Integer.toString(n); java.awt.FontMetrics fm = g.getFontMetrics();
    g.drawString(s, (16 - fm.stringWidth(s)) / 2, (16 + fm.getAscent() - fm.getDescent()) / 2); g.dispose();
    return im;
  }

  /** Games on the server… limited to the games waiting for this player (the Start Screen's button). */
  public void chooseWaiting(Component near) {
    if (NAMES.last != null) { choose(near); return; }   // signed in: the list, invitations first
    List<String> w = waiting;
    if (w == null || w.isEmpty()) { choose(near); return; }
    if (w.size() == 1) { open(w.get(0), near); return; }
    Map<String, String> g = games();
    List<String> labels = new ArrayList<>(), ids = new ArrayList<>();
    for (String id : w) {
      String v = g.get(id); if (v == null) continue;
      String[] p = v.split("\t");
      labels.add(t("ui.server.listLine", p[0], p.length > 2 ? p[2].replace("+", " & ") : p.length > 1 ? p[1] : "", id.substring(0, 6))); ids.add(id);
    }
    if (labels.isEmpty()) { choose(near); return; }
    Object pick = JOptionPane.showInputDialog(near, t("ui.server.pick"), t("ui.server.waitingTitle"), JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick != null) open(ids.get(labels.indexOf(pick.toString())), near);
  }

  /** The waiting games' scenario names, one per line (the button's tip). */
  public static String waitingList() {
    Map<String, String> g = games(); StringBuilder b = new StringBuilder();
    RoomLink.Players.Games acc = NAMES.last;
    List<String> w = waiting; if (w != null) for (String id : w) {
      String v = g.get(id), name = v != null ? v.split("\t")[0] : null;
      if (acc != null) {
        for (RoomLink.Players.Game x : acc.games) if (x.game.equals(id)) name = x.scenario;
        for (RoomLink.Players.Invite i : acc.invites) if (i.game.equals(id)) name = t("ui.names.inviteTip", i.who, i.scenario);
      }
      if (name != null) b.append(b.length() > 0 ? "<br>" : "").append(name);
    }
    return b.toString();
  }

  // ------------------------------------------------------------ Discord notes (Mark, 7 Dec 2026: "let's progress discord")

  static final String[] MODES = { "dm", "channel", "none" };

  /**
   * Discord notes…: link this player's Discord (the browser opens Discord's own approval page), choose how new games
   * send their notes (a direct message, the game's channel on the Vassal PBEM server, or none) and, in a turn-based game,
   * this game's choice; with the /ue game command to type in the game's channel. The server talks to Discord; this
   * window only shows and sets the choices. Everything over the network runs off the event thread.
   */
  public void discordNotes(Component near) {
    final String url = DiceService.url, secret = playerSecret();
    javax.swing.JPanel p = new javax.swing.JPanel(new java.awt.GridBagLayout());
    java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = java.awt.GridBagConstraints.WEST; c.insets = new java.awt.Insets(4, 4, 4, 4); c.fill = java.awt.GridBagConstraints.HORIZONTAL;
    javax.swing.JLabel status = new javax.swing.JLabel(t("ui.discord.checking"));
    ccue.ui.ReadableButton link = new ccue.ui.ReadableButton(t("ui.discord.link")), unlink = new ccue.ui.ReadableButton(t("ui.discord.unlink")),
        refresh = new ccue.ui.ReadableButton(t("ui.discord.refresh")), rename = new ccue.ui.ReadableButton(t("ui.names.rename"));
    rename.setEnabled(false);
    final String[] myName = { null };
    javax.swing.JPanel row = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0)); row.add(link); row.add(rename); row.add(unlink); row.add(refresh);
    c.gridwidth = 2; p.add(status, c); c.gridy++; p.add(row, c); c.gridy++; c.gridwidth = 1;
    // A player's notes come by DM or not at all (Mark, 8 Dec 2026: "public channels for games, private can be in DMs");
    // a game's public channel is the service's, not a player's choice. A stored "channel" shows, and is saved, as DM.
    String[] modeNames = { t("ui.discord.modeDm"), t("ui.discord.modeNone") };
    javax.swing.JComboBox<String> def = new javax.swing.JComboBox<>(modeNames);
    p.add(new javax.swing.JLabel(t("ui.discord.newGames")), c); c.gridx = 1; p.add(def, c); c.gridx = 0; c.gridy++;
    javax.swing.JComboBox<String> here = null;
    final RoomLink l = link(); final String st = seat; final RoomLink.SeatToken tk = token;
    if (active() && l != null) {
      here = new javax.swing.JComboBox<>(new String[] { t("ui.discord.modeDefault"), modeNames[0], modeNames[1] });
      p.add(new javax.swing.JLabel(t("ui.discord.thisGame")), c); c.gridx = 1; p.add(here, c); c.gridx = 0; c.gridy++;
    }
    c.gridwidth = 2;
    p.add(new javax.swing.JLabel("<html><body style='width:420px;color:#555'>" + t("ui.discord.shareServer") + "</body></html>"), c);
    final javax.swing.JComboBox<String> hereBox = here;
    final boolean[] loading = { true };
    final java.util.function.Consumer<String> saveMode = mode -> new Thread(() -> {
      try { RoomLink.Notes.defaultMode(url, secret, mode); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("ui.discord.failed", reason(ex)))); } }, HOST.prefix() + "-discord").start();
    Runnable load = () -> new Thread(() -> {
      try {
        RoomLink.Notes n = RoomLink.Notes.me(url, secret);
        SwingUtilities.invokeLater(() -> {
          loading[0] = true;
          myName[0] = n.name;
          status.setText(!n.enabled ? t("ui.discord.notSetUp") : n.linked ? (n.name != null ? t("ui.names.signedInAs", n.name) : t("ui.discord.linkedAs", n.discordName)) : t("ui.discord.notLinked"));
          link.setEnabled(n.enabled && !n.linked); unlink.setEnabled(n.linked); rename.setEnabled(n.linked && n.name != null);
          boolean none = "none".equals(n.defaultMode);
          def.setSelectedIndex(none ? 1 : 0);
          loading[0] = false;
          if (n.linked && !none && !"dm".equals(n.defaultMode)) saveMode.accept("dm");   // an old "channel" becomes DM
        });
      } catch (Exception e) { SwingUtilities.invokeLater(() -> { status.setText(t("ui.discord.failed", reason(e))); link.setEnabled(false); unlink.setEnabled(false); }); }
    }, HOST.prefix() + "-discord").start();
    link.addActionListener(e -> new Thread(() -> {
      try { String u = RoomLink.Notes.linkUrl(url, secret, ccue.engine.Fair.SERVICE_MODULE); SwingUtilities.invokeLater(() -> { VASSAL.tools.BrowserSupport.openURL(u); status.setText(t("ui.discord.linkOpened")); }); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("ui.discord.failed", reason(ex)))); }
    }, HOST.prefix() + "-discord").start());
    unlink.addActionListener(e -> new Thread(() -> { try { RoomLink.Notes.unlink(url, secret); } catch (Exception ex) { LOG.log(Level.INFO, "unlink", ex); } load.run(); }, HOST.prefix() + "-discord").start());
    refresh.addActionListener(e -> load.run());
    rename.addActionListener(e -> NAMES.rename(p, myName[0], n -> { myName[0] = n; status.setText(t("ui.names.signedInAs", n)); }));
    def.addActionListener(e -> { if (!loading[0]) saveMode.accept(def.getSelectedIndex() == 1 ? "none" : "dm"); });
    if (hereBox != null) hereBox.addActionListener(e -> { int i = hereBox.getSelectedIndex(); String mode = i == 0 ? null : i == 1 ? "dm" : "none";
      new Thread(() -> { try { l.notify(st, tk, mode); } catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t("ui.discord.failed", reason(ex)))); } }, HOST.prefix() + "-discord").start(); });
    load.run();
    JOptionPane.showMessageDialog(near, p, t("ui.discord.title"), JOptionPane.PLAIN_MESSAGE);
    final String openNow = active() ? game : null;   // signed in (or out) just now: the identity follows at once
    new Thread(() -> identityCheck(openNow), HOST.prefix() + "-identity").start();
  }
  public RoomLink link() { return link; }

  // ------------------------------------------------------------ opening a game from the server

  /** Turn-based games…: signed in with Discord, the account's games and invitations from the server; else this computer's list. */
  public void choose(Component near) { NAMES.list(near); }

  /** This computer's games (not signed in with Discord), or a code from the opponent. */
  public void chooseLocal(Component near) {
    Map<String, String> g = games();
    List<String> labels = new ArrayList<>(), ids = new ArrayList<>();
    for (Map.Entry<String, String> e : g.entrySet()) {
      String[] p = e.getValue().split("\t");
      labels.add(t("ui.server.listLine", p[0], p.length > 2 ? p[2].replace("+", " & ") : p.length > 1 ? p[1] : "", e.getKey().substring(0, 6))); ids.add(e.getKey());
    }
    java.util.Collections.reverse(labels); java.util.Collections.reverse(ids);
    String other = t("ui.server.enterCode");
    labels.add(other);
    Object pick = JOptionPane.showInputDialog(near, t("ui.server.pick"), t("ui.server.menu"), JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick == null) return;
    if (other.equals(pick)) enterCode(near);
    else open(ids.get(labels.indexOf(pick.toString())), near);
  }

  /** A game code from the opponent (no Discord needed: the bare code always works; Mark, 7 Dec 2026). */
  public void enterCode(Component near) {
    Object c = JOptionPane.showInputDialog(near, t("ui.server.codePrompt"), t("ui.server.menu"), JOptionPane.PLAIN_MESSAGE);
    if (c == null) return;
    String id = c.toString().trim().toLowerCase();
    if (!id.matches("[0-9a-f]{32}")) { JOptionPane.showMessageDialog(near, t("ui.server.badCode")); return; }
    open(id, near);
  }

  public void open(String id, Component near) { open(id, near, null, false); }

  /**
   * Opens a game from the server. wantSeat: the seat when this computer does not know the game yet (an accepted
   * invitation, or the account's game on another computer); takeHere: the account's seat is held by another computer
   * signed in as this player, and moves here (service 0.6.0: the other computer stops following it).
   */
  public void open(String id, Component near, String wantSeat, boolean takeHere) {
    List<String> w = waiting; if (w != null && w.contains(id)) { List<String> c = new ArrayList<>(w); c.remove(id); waiting = c; badge(GameModule.getGameModule().getPlayerWindow()); }   // opened: no longer waiting
    new Thread(() -> {
      try {
        RoomLink l = new RoomLink(id);
        RoomLink.State st = l.state();
        if (st.removed) { forget(id); fail(near, t("ui.server.removed")); return; }
        if (!st.open) { fail(near, t("ui.server.noRoom")); return; }
        // Backward compatible (Mark, 8 Dec 2026: "Can we start maintaining backward compatibility ??"): a newer module
        // opens and plays on a game begun with an older one (the moves are replayed as saves are); only a game begun
        // with a NEWER module than this one is refused, naming the version it needs.
        if (st.engine != null && st.engine.matches("\\d+(\\.\\d+)*") && ccue.ui.FrontDoor.compareVersions(st.engine, m.version()) > 0) {
          fail(near, "<html>" + t("ui.module.needsNewer", m.moduleName(), st.engine, m.version()) + "</html>"); return; }
        RoomLink.SeatToken t = tokenFor(id);
        // the seat this computer holds; holding both (one computer, two windows), the one whose decision it is
        List<String> held = sides(games().get(id));
        String mine = wantSeat != null ? wantSeat : held.isEmpty() ? null : st.awaiting != null && held.contains(st.awaiting.seat) ? st.awaiting.seat : held.get(0);
        if (takeHere && mine != null) RoomLink.Players.take(DiceService.url, playerSecret(), id, mine, t);
        if (mine == null) {
          // a new game for this player: the seat nobody has claimed (two players; the code came from the other)
          for (RoomLink.Seat s : st.seats) if (!s.claimed) { mine = s.seat; break; }
          if (mine == null) { fail(near, t("ui.server.full")); return; }
        }
        l.claim(mine, t, m.localName(), RoomLink.Notes.hash(playerSecret()));
        // The scenario's text: a Guest (no library) takes the room's; a full module gives the room its own once, for Guests
        String text = m.scenarioText(st.scenario);
        if (text == null) { text = RoomText.get(id); if (text != null) m.carry(st.scenario, text); }
        else RoomText.put(id, mine, t, text);
        List<String> h = new ArrayList<>(); RoomLink.Action lastAssumed = null; List<RoomLink.Action> all = l.actions(0, mine, t); int lastMine = 0;
        for (RoomLink.Action a : all) { h.add(a.action); if (a.pending && mine.equals(a.assumedFor)) lastAssumed = a; if (mine.equals(a.seat)) lastMine = a.n; }
        // What happened since this player last had the game is played back, move by move, as it would have come live
        // (Mark, 7 Dec 2026: "turn based gives me no opportunity to see what happened"): from where this computer last
        // saw it, or else from this player's own last action.
        int seenAt = seenOf(id); int from = Math.max(1, seenAt >= 0 && seenAt <= all.size() ? seenAt : lastMine);   // the START always loads
        final List<RoomLink.Action> later = new ArrayList<>(all.subList(Math.min(from, all.size()), all.size()));
        final List<String> upto = new ArrayList<>(h.subList(0, Math.min(from, h.size())));
        final String side = mine, scen = st.scenario; final RoomLink.Action assumed = lastAssumed;
        String army = side; for (RoomLink.Seat x : st.seats) { if (x.army != null) armies.put(x.seat, x.army); if (x.seat.equals(side)) army = m.armyName(x.army); }
        remember(id, scen, side, army);
        SwingUtilities.invokeLater(() -> {
          close();
          GameModule gm = GameModule.getGameModule();
          if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true);
          // no side question: the seat is the room's
          if (m.load(scen, upto, true) != null) flagRebuild(l, id, side, t, all.subList(0, upto.size()), scen);
          if (!m.gameOpen()) return;
          m.claimSide(side);
          link = l; seat = side; token = t; closing = false; game = id;
          playBack(later);
          out.execute(this::listen);
          if (assumed != null) m.warn(t("ui.server.assumedForYou"));
          last = null; timers(st, false);
          m.refresh();
        });
      } catch (Exception e) { 
        LOG.log(Level.INFO, "room open", e);
        if (FairPlaySignIn.signIn(e)) SwingUtilities.invokeLater(() -> FairPlaySignIn.offer(near, w(), () -> open(id, near, wantSeat, takeHere), null));   // both players sign in (Mark, 31 Dec 2026)
        else fail(near, reason(e));
      }
    }, HOST.prefix() + "-room-join").start();
  }

  /** Answer differently: drop the answer assumed for this player (the latest pending one) and what followed it. */
  public void answerDifferently(Component near) {
    if (!active()) return;
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try {
        RoomLink.Action at = null;
        for (RoomLink.Action a : l.actions(0, s, t)) if (a.pending && s.equals(a.assumedFor)) { at = a; break; }
        if (at == null) { fail(near, t("ui.server.nothingAssumed")); return; }
        l.answerDifferently(s, t, at.n);
        resync();
      } catch (Exception e) { fail(near, reason(e)); }
    });
  }

  /** The game closed or another opened: stop listening. */
  public void close() {
    if (playing != null) { playing.stop(); playing = null; } backlog.clear();
    seenNow(); game = null;
    checkedAt = 0;   // the Start Screen that follows asks the server afresh, so the game just left shows if it waits on this player
    closing = true; link = null; last = null;
    WebSocket w = socket; socket = null;
    if (w != null) try { w.sendClose(WebSocket.NORMAL_CLOSURE, "closed"); } catch (RuntimeException e) { }
  }

  public static void fail(Component near, String msg) {
    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(near, msg, t("ui.server.menu"), JOptionPane.WARNING_MESSAGE));
  }
  public static String reason(Exception e) {
    String own = HOST.refusalWhy(e); if (own != null) return own;
    if (FairPlaySignIn.signIn(e) || FairPlaySignIn.banned(e)) return FairPlaySignIn.why(w(), e);
    if (e instanceof DiceService.Refused) return e.getMessage();
    return e instanceof java.net.ConnectException || e instanceof java.net.http.HttpTimeoutException ? t("ui.server.unreachable") : String.valueOf(e.getMessage());
  }
}
