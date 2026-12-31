package ccnepue.vassal;

import ccnepue.engine.Action;
import ccnepue.engine.Decision;
import ccnepue.engine.Game;
import ccnepue.engine.Scenario;
import ccue.engine.Side;
import ccnepue.ui.I18n;
import ccnepue.ui.ScenarioBrowser;
import ccue.table.Identity;
import ccue.vassal.AccountIdentity;
import ccue.vassal.DiceService;
import ccue.vassal.RoomLink;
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
 * <p>Ported from CCN UE's copy (29 Dec 2026, Mark: "a comprehensive update", Discord "with the same level of integration
 * as 12 Days"); copied from CCA 0.1.318 for Neptune (29 Dec 2026); the move into core is a candidate in core's docs/seeding.md. Neptune, like CCA, has no
 * anticipated answers, so every move goes to the room confirmed. Bot games never use the room (core principle: bot
 * games are "here" games).
 */
final class ServerPlay {
  static final Logger LOG = Logger.getLogger(ServerPlay.class.getName());
  static final String PREF_GAMES = "ccnepue.serverGames";

  final CCNepUEModule m;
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
    GameModule.getGameModule().warn(I18n.t(backlog.size() == 1 ? "ui.server.playBack1" : "ui.server.playBack", backlog.size()));
    startPlayer(1200);
  }
  /** Applies the backlog one move at a time, each once the board and the sounds of the one before have finished. */
  void startPlayer(int firstDelay) {
    if (playing != null) playing.stop();
    playing = new javax.swing.Timer(400, e -> {
      if (link == null || m.game == null) { ((javax.swing.Timer) e.getSource()).stop(); backlog.clear(); return; }
      if (m.panel != null && m.panel.board().busy() || ccnepue.ui.Sounds.pending()) return;
      RoomLink.Action a = backlog.poll();
      if (a == null) { ((javax.swing.Timer) e.getSource()).stop(); playing = null; seenNow(); if (m.panel != null) m.panel.refresh(); return; }
      if (a.n <= m.game.historySize()) return;
      if (a.n != m.game.historySize() + 1) { ((javax.swing.Timer) e.getSource()).stop(); playing = null; backlog.clear(); resync(); return; }
      apply(a);
    });
    playing.setInitialDelay(firstDelay); playing.start();
  }
  /** How many moves the last opening played back (tests). */
  int playedBack;
  boolean playingBack() { return playing != null && playing.isRunning(); }
  void seenNow() { if (game != null && m.game != null) seen(game, held(m.game.encodedHistory()).size()); }

  /** The room's state as last seen (timers: due time, out of time, ended). */
  volatile RoomLink.State last;
  /** Set when New game › By email is chosen; the room opens once the game has started. */
  boolean wanted;
  final ExecutorService out = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "ccnepue-room"); t.setDaemon(true); return t; });

  ServerPlay(CCNepUEModule m) { this.m = m; }

  boolean active() { return link != null && m.game != null; }

  // ------------------------------------------------------------ identity and the list of games

  /**
   * This computer's own identity: the games seated with it before the player signed in with Discord (and every game of
   * a player who never does) keep using it. Never the Vassal password.
   */
  static Identity identity() { return AccountIdentity.get().local(); }
  /** Games this computer plays with the account identity (signed in with Discord: the same on every computer). */
  static final String PREF_ACCOUNT_GAMES = "ccnepue.serverGamesAccount";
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
  static String playerSecret() { return AccountIdentity.serviceSecret(AccountIdentity.get().current()); }

  static java.util.Set<String> accountGames() {
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    if (prefs.getOption(PREF_ACCOUNT_GAMES) == null) prefs.addOption(null, new StringConfigurer(PREF_ACCOUNT_GAMES, null, ""));
    java.util.Set<String> out = new java.util.LinkedHashSet<>(); Object v = prefs.getValue(PREF_ACCOUNT_GAMES);
    if (v != null) for (String x : v.toString().split("\\s+")) if (x.matches("[0-9a-f]{32}")) out.add(x);
    return out;
  }
  static synchronized void markAccount(String game, boolean on) {
    java.util.Set<String> g = accountGames();
    if (on ? !g.add(game) : !g.remove(game)) return;
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    prefs.setValue(PREF_ACCOUNT_GAMES, String.join(" ", g)); try { prefs.save(); } catch (Exception e) { /* written again on exit */ }
  }

  /**
   * Checks the Discord sign-in (core AccountIdentity.refresh: the first time, the account identity is taken) and, signed
   * in, moves this computer's turn-based seats held with its own identity onto the account identity, so they follow the
   * player to every computer (service /players/take; the room checks the seat is the account's). The game open now is
   * left until it is closed (its connection would be cut). Off the event thread; never throws.
   */
  static void identityCheck(String openGame) {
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
  static Map<String, String> games() {
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    if (prefs.getOption(PREF_GAMES) == null) prefs.addOption(null, new StringConfigurer(PREF_GAMES, null, ""));
    Map<String, String> g = new LinkedHashMap<>();
    Object v = prefs.getValue(PREF_GAMES);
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
  static List<String> sides(String entry) {
    String[] p = entry == null ? new String[0] : entry.split("\t");
    List<String> out = new ArrayList<>(); if (p.length > 1) for (String x : p[1].split("\\+")) if (!x.trim().isEmpty()) out.add(x.trim());
    return out;
  }
  static void store(Map<String, String> g) {
    StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : g.entrySet()) b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
    VASSAL.preferences.Prefs prefs = GameModule.getGameModule().getPrefs();
    prefs.setValue(PREF_GAMES, b.toString()); try { prefs.save(); } catch (Exception e) { }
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
  static void forget(String game) { Map<String, String> g = games(); if (g.remove(game) != null) store(g); }

  // ------------------------------------------------------------ a new game by email: open its room

  /** Called once the game has started (its START applied and sent). */
  void afterStart() {
    if (!wanted) return;
    wanted = false;
    final Game g = m.game; final Side me = m.mySide();
    if (g == null) return;
    if (me == null || m.computerGame()) { m.saveForEmail(); return; }   // never with Varrobot (a "here" game), nor with no seat: a saved game by email, as before
    final String scen = m.serviceLabel(); final List<String> history = g.encodedHistory();
    final double days = askMoveTimer();
    new Thread(() -> {
      try {
        String id = g.diceGame() != null ? g.diceGame() : DiceService.newGame(scen);
        RoomLink l = new RoomLink(id);
        Map<String, String> seats = new LinkedHashMap<>();
        for (Side s : Side.values()) seats.put(s.name(), g.scenario.sideName.get(s));
        Decision d0 = Game.replay(Scenario.parse(m.scenarioText(scen)), history.subList(0, 0)).decision();
        RoomLink.State st = l.open(CCNepUEModule.VERSION, scen, seats, d0 == null || d0.side == null ? null : d0.side.name(), days);
        RoomLink.SeatToken t = tokenFor(id);
        l.claim(me.name(), t, CCNepUEModule.localName(), RoomLink.Notes.hash(playerSecret()));
        RoomText.put(id, me.name(), t, m.scenarioText(scen));   // for a Guest opponent (service 0.6.6)
        link = l; seat = me.name(); token = t; game = id;
        remember(id, scen, me.name(), m.rosterName(me)); checkedAt = 0;
        // the actions made so far (the START and anything since), each with whose decision followed it
        for (int i = 0; i < history.size(); i++) sendAt(history, i);
        listen();
        String theirs = null; for (Side x : Side.values()) if (x != me) theirs = x.name();
        final String other = theirs;
        // signed in with Discord: invite the opponent by name (Mark, 7 Dec 2026); else, or "Anyone with the code", the code
        SwingUtilities.invokeLater(() -> { timers(st, false); ServerNames.whoAreYouPlaying(this, id, other, m.holder); });
      } catch (Exception e) {
        LOG.log(Level.INFO, "room not opened", e);
        // sign-in needed for Fair Play (offered once a session) or banned (core v0.95.0, docs/fair-play.md rule 14)
        SwingUtilities.invokeLater(() -> { GameModule.getGameModule().warn(I18n.t("ui.server.notOpened", reason(e))); m.saveForEmail(); ccue.vassal.FairPlaySignIn.refused(e, m.holder, I18n::t, null); });
      }
    }, "ccnepue-room-open").start();
  }

  /**
   * The move timer (Mark, 7 Dec 2026: "a timer on games"; as Board Game Arena): how long each player may take over a
   * move. Half way the player to move gets a Discord reminder; when it runs out the opponent may claim the game.
   */
  double askMoveTimer() {
    String fixed = System.getProperty("ccnepue.moveDays");   // tests (harness/ServerPbemHarness): no question
    if (fixed != null) return Double.parseDouble(fixed);
    String[] o = { I18n.t("ui.server.timer1"), I18n.t("ui.server.timer3"), I18n.t("ui.server.timer7"), I18n.t("ui.server.timer30") };
    double[] d = { 1, 3, 7, 30 };   // no "no timer" (Mark, 8 Dec 2026: "allow a 30 day per move option. Don't allow forever.")
    Object pick = JOptionPane.showInputDialog(m.holder, "<html><body style='width:380px'>" + I18n.t("ui.server.timerAsk") + "</body></html>",
        I18n.t("ui.server.timerTitle"), JOptionPane.QUESTION_MESSAGE, null, o, o[1]);
    for (int i = 0; i < o.length; i++) if (o[i].equals(pick)) return d[i];
    return 3;   // closed: the default
  }

  // ------------------------------------------------------------ timers (service 0.5.1)

  static String names(RoomLink.State st, String seat) {
    for (RoomLink.Seat x : st.seats) if (x.seat.equals(seat)) return x.name != null ? x.name : x.army;
    return seat;
  }
  static String when(String iso) {
    try {
      return java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
          .withLocale(java.util.Locale.getDefault()).withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.parse(iso));
    } catch (RuntimeException e) { return iso; }
  }
  /** Says what the room's timers mean for this player: the due time on opening, out of time, the end. On the event thread. */
  void timers(RoomLink.State st, boolean change) {
    RoomLink.State before = last; last = st;
    if (st == null || !st.open) return;
    GameModule gm = GameModule.getGameModule();
    if (st.ended != null) {
      if (before == null || before.ended == null) gm.warn(I18n.t("ui.server.ended", names(st, st.ended.loser), names(st, st.ended.winner)));
      return;
    }
    String out = st.timedOutSeat, was = before == null ? null : before.timedOutSeat;
    if (out != null && !out.equals(was)) {
      if (out.equals(seat)) gm.warn(I18n.t("ui.server.outOfTimeMe"));
      else gm.warn(I18n.t("ui.server.outOfTimeThem", names(st, out)));
    } else if (!change && st.moveDays > 0 && st.moveDue != null)
      gm.warn(I18n.t("ui.server.timerChat", st.moveDays == Math.rint(st.moveDays) ? String.valueOf((int) st.moveDays) : String.valueOf(st.moveDays), when(st.moveDue)));
  }
  /** The opponent ran out of time and the game is not over: this player may claim it. */
  boolean mayClaim() { RoomLink.State st = last; return active() && st != null && st.ended == null && st.timedOutSeat != null && !st.timedOutSeat.equals(seat); }
  void claim(Component near) {
    if (!mayClaim()) return;
    if (JOptionPane.showConfirmDialog(near, I18n.t("ui.server.claimAsk", names(last, last.timedOutSeat)), I18n.t("ui.server.claim"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    final RoomLink l = link; final String s = seat; final RoomLink.SeatToken t = token;
    out.execute(() -> {
      try { RoomLink.State st = l.end(s, t); SwingUtilities.invokeLater(() -> timers(st, true)); }
      catch (Exception e) { fail(near, reason(e)); }
    });
  }

  void showCode(String id) {
    javax.swing.JTextField code = new javax.swing.JTextField(id); code.setEditable(false); code.selectAll();
    JOptionPane.showMessageDialog(m.holder, new Object[] { I18n.t("ui.server.opened"), code }, I18n.t("ui.browser.where.EMAIL"), JOptionPane.INFORMATION_MESSAGE);
  }

  // ------------------------------------------------------------ sending

  /**
   * A local action was just applied and sent to the table (sd: the side of the decision it answered, with "*" when it
   * was an answer assumed for the absent opponent). Sends it to the room, in order.
   */
  void sent(String sd) {
    if (!active()) return;
    final Game g = m.game; final List<String> history = held(g.encodedHistory()); final int n = history.size();
    if (n < g.historySize()) return;   // the finished game's cards: each computer records them itself, the room is closed
    if (game != null) seen(game, n);
    final boolean fixed = g.lastStepRevealed(), assumed = sd != null && sd.endsWith("*");
    final RoomLink.Awaiting next = awaiting(g, seat);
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
  /** A move that did not get through: tried again every half minute (and before the next move) until it does. */
  volatile boolean unsent;
  void failed(Exception e) {
    LOG.log(Level.INFO, "room send", e);
    boolean first = !unsent; unsent = true;
    if (first) SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(I18n.t("ui.server.sendFailed", reason(e))));
    final RoomLink l = link;
    javax.swing.Timer retry = new javax.swing.Timer(30000, ev -> {
      ((javax.swing.Timer) ev.getSource()).stop();
      if (link != l || !unsent || m.game == null) return;
      final List<String> h = held(m.game.encodedHistory());
      out.execute(() -> { try { flush(l, h, h.size()); unsent = false; } catch (DiceService.Refused x) { refused(x); } catch (Exception x) { failed(x); } });
    });
    retry.start();
  }
  /**
   * The moves the room holds: a hidden-hands game's last record, every card once it is over, stays on this computer (the
   * room takes no move after the end, and each player's computer asks for the cards and records them itself; Napoleonics'
   * bot test by email, 31 Dec 2026, found the refusal, which took the cards away again).
   */
  static List<String> held(List<String> h) {
    int n = h.size(); while (n > 0 && h.get(n - 1).startsWith("NOTE|" + ccnepue.engine.HiddenHands.PUBLISH + "|")) n--;
    return n == h.size() ? h : new ArrayList<>(h.subList(0, n));
  }
  /** Sends the first upto actions of history the room does not have yet (whose decision followed each, by replay). */
  void flush(RoomLink l, List<String> history, int upto) throws Exception {
    for (int i = l.state().count; i < upto; i++) sendAt(history, i);
  }

  /** Sends history[i] (opening a room), working out whose decision followed it by replaying up to it. */
  void sendAt(List<String> history, int i) throws Exception {
    Game at = Game.replay(Scenario.parse(m.scenarioText(m.scenarioName)), history.subList(0, i + 1));
    link.send(seat, token, i + 1, history.get(i), at.lastStepRevealed(), false, awaiting(at, seat));
  }

  /** Whose decision comes next in g: the seat, the kind and the turn; null when the game is over. */
  static RoomLink.Awaiting awaiting(Game g, String mover) {
    if (g.winner() != null) return null;
    Decision d = g.decision();
    if (d == null || d.side == null) return new RoomLink.Awaiting(mover, "continue", String.valueOf(g.turn()));
    return new RoomLink.Awaiting(d.side.name(), d.kind.name().toLowerCase(), String.valueOf(g.turn()));
  }

  /** Undo here (Back/Reset): the room takes back the same actions, or refuses (past dice, a draw, an answer). */
  void undone(int size) {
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
    SwingUtilities.invokeLater(() -> { GameModule.getGameModule().warn(I18n.t("ui.server.refused", reason(e))); resync(); });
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
    if (link != l || m.game == null) return;
    Object type = msg.get("type");
    if ("action".equals(type)) {
      RoomLink.Action a = RoomLink.actionOf(msg);
      int have = m.game.historySize();
      if (a.n <= have) return;   // ours, or already here
      if (playingBack()) { backlog.add(a); return; }
      // live moves too wait for the board and the sounds of the move before (the bell after the hits)
      if (a.n == have + 1 && (m.panel != null && m.panel.board().busy() || ccnepue.ui.Sounds.pending())) { backlog.add(a); startPlayer(0); return; }
      if (a.n == have + 1) { apply(a); seenNow(); } else resync();
    } else if ("takeback".equals(type)) resync();
    else if ("state".equals(type)) timers(RoomLink.stateOf(msg), true);
  }

  /** One action from the room, applied as if it came from the table. */
  void apply(RoomLink.Action a) {
    String sd = a.assumedFor != null ? a.assumedFor + "*" : a.seat;
    m.receive(new CCNepUEModule.ActionCmd(sd, a.action));
    String why = m.refusedWhy;
    if (why != null) flag(link, game, seat, token, a, why);
    if (a.assumedFor != null && a.assumedFor.equals(seat)) m.panelFlash(I18n.t("ui.server.assumedForYou"));   // never in CCA (no anticipated answers); kept for a room made elsewhere
  }

  // ------------------------------------------------------------ rules flags (Mark, 8 Dec 2026: "middle ground")

  /**
   * Another seat's move failed this computer's rules check: the player is told, and the room keeps it for the game's
   * audit page (RoomFlag). This computer's own moves are never flagged; each move once per game opened.
   */
  void flag(RoomLink l, String id, String mySeat, RoomLink.SeatToken t, RoomLink.Action a, String why) {
    if (l == null || id == null || mySeat == null || a == null || mySeat.equals(a.seat) || !flagged.add(id + "#" + a.n)) return;
    GameModule.getGameModule().warn(I18n.t("ui.server.flagged", a.n, seatName(a.seat), why));
    String kind; try { kind = Action.decode(a.action).type.name(); } catch (RuntimeException e) { kind = "?"; }
    final String v = CCNepUEModule.VERSION, rec = kind + ": " + why;   // the audit page: what kind of move, and why it was refused
    out.execute(() -> RoomFlag.report(id, mySeat, t, a.n, rec, v));
  }
  private final java.util.Set<String> flagged = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
  /** The rooms' seats (TOP, BOTTOM) by their armies, for the chat: from the game last opened. */
  private final Map<String, String> armies = new java.util.concurrent.ConcurrentHashMap<>();
  private String seatName(String s) {
    String a = s == null ? null : armies.get(s); if (a == null) a = s;
    return a == null || a.isEmpty() ? "?" : a.charAt(0) + a.substring(1).toLowerCase();
  }

  /**
   * The room's moves could not be rebuilt here: find the first one this computer's rules refuse (off the event thread,
   * on a game of its own) and flag it if another seat made it. A move this module cannot read (a newer module's) is not flagged.
   */
  void flagRebuild(RoomLink l, String id, String mySeat, RoomLink.SeatToken t, List<RoomLink.Action> acts, String scen) {
    final String text = m.scenarioText(scen);
    if (text == null || acts == null || acts.isEmpty()) return;
    out.execute(() -> {
      Game g;
      try { g = new Game(Scenario.parse(text)); } catch (RuntimeException e) { return; }
      for (RoomLink.Action a : acts) {
        Action x;
        try { x = Action.decode(a.action); } catch (RuntimeException e) { return; }
        try { g.applyRecorded(x); }
        catch (RuntimeException e) {
          final String why = I18n.err(g, e);
          SwingUtilities.invokeLater(() -> flag(l, id, mySeat, t, a, why));
          return;
        }
      }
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
          if (link != l || m.game == null || h.equals(held(m.game.encodedHistory()))) return;
          String scen = m.scenarioName;
          m.serverOpening = true;
          try { m.loadState(scen, h); } finally { m.serverOpening = false; }
          if (m.rebuildWhy != null) flagRebuild(l, game, s, t, acts, scen);
          if (m.panel != null) m.panel.refresh();
        });
      } catch (Exception e) { LOG.log(Level.INFO, "room resync", e); }
    });
  }

  // ------------------------------------------------------------ games waiting for this player (Mark, 7 Dec 2026)

  /** The player's games on the server whose next decision is theirs (game ids), from the last check; null before it. */
  static volatile List<String> waiting;
  static volatile long checkedAt;

  /**
   * Opening the module (Mark, 7 Dec 2026: "an indication of offline games awaiting attention when you open the
   * module"): ask the room of each remembered game whose decision is next. Only confirmed actions count (a room's
   * public state hides anticipated moves), so a game where the opponent answered a choice for you is waiting for you
   * too. A game that is over or gone is left out; one made with another version counts (opening it says to update).
   * Off the event thread; done on it.
   */
  static void checkWaiting(Runnable done) {
    Map<String, String> g = games();
    CCNepUEModule cm = CCNepUEModule.getInstance(); final String openNow = cm != null && cm.server != null && cm.server.active() ? cm.server.game : null;
    new Thread(() -> {
      identityCheck(openNow);   // signed in with Discord: the account identity, and this computer's seats moved onto it
      List<String> w = new ArrayList<>(), gone = new ArrayList<>();
      // signed in with Discord (service 0.6.0): the account's games on every computer, and invitations, from one call
      RoomLink.Players.Games acc = ServerNames.fetch();
      java.util.Set<String> known = new java.util.HashSet<>();
      // a check that could not reach the service is no answer: the games it could not ask about keep their last count
      // (Mark, 8 Dec 2026: the Dock's "1" went while the Start Screen still said "Your move: 1", with no move made)
      boolean unsure = acc == null && ServerNames.last != null;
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
            String army = st.awaiting.seat; for (RoomLink.Seat x : st.seats) if (x.seat.equals(army)) army = x.army.charAt(0) + x.army.substring(1).toLowerCase();
            remember(e.getKey(), p[0], st.awaiting.seat, army); mine.add(st.awaiting.seat);
          }
          if (st.open && st.ended == null && st.awaiting != null && mine.contains(st.awaiting.seat)) w.add(e.getKey());
          known.add(e.getKey());
        } catch (Exception ex) { unsure = true; LOG.log(Level.INFO, "room state", ex); }
      }
      List<String> before = waiting;
      if (unsure && before != null) for (String id : before) if (!known.contains(id) && !w.contains(id)) w.add(id);
      waiting = w; checkedAt = System.currentTimeMillis();
      if (!gone.isEmpty()) SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(I18n.t("ui.server.removedChat", String.join(", ", gone))));
      if (done != null) SwingUtilities.invokeLater(done);
    }, "ccnepue-room-waiting").start();
  }

  /**
   * The count on the application icon, as Mail shows unread mail (Mark, 7 Dec 2026): the number of games on the server
   * waiting for this player, on the Dock icon on a Mac (and the taskbar button where Windows supports a badge); none
   * at 0. Only while Vassal runs: a closed module asks nobody.
   */
  static void badge(java.awt.Window w) {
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
  void chooseWaiting(Component near) {
    if (ServerNames.last != null) { choose(near); return; }   // signed in: the list, invitations first
    List<String> w = waiting;
    if (w == null || w.isEmpty()) { choose(near); return; }
    if (w.size() == 1) { open(w.get(0), near); return; }
    Map<String, String> g = games();
    List<String> labels = new ArrayList<>(), ids = new ArrayList<>();
    for (String id : w) {
      String v = g.get(id); if (v == null) continue;
      String[] p = v.split("\t");
      labels.add(I18n.t("ui.server.listLine", p[0], p.length > 2 ? p[2].replace("+", " & ") : p.length > 1 ? p[1] : "", id.substring(0, 6))); ids.add(id);
    }
    if (labels.isEmpty()) { choose(near); return; }
    Object pick = JOptionPane.showInputDialog(near, I18n.t("ui.server.pick"), I18n.t("ui.server.waitingTitle"), JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick != null) open(ids.get(labels.indexOf(pick.toString())), near);
  }

  /** The waiting games' scenario names, one per line (the button's tip). */
  static String waitingList() {
    Map<String, String> g = games(); StringBuilder b = new StringBuilder();
    RoomLink.Players.Games acc = ServerNames.last;
    List<String> w = waiting; if (w != null) for (String id : w) {
      String v = g.get(id), name = v != null ? v.split("\t")[0] : null;
      if (acc != null) {
        for (RoomLink.Players.Game x : acc.games) if (x.game.equals(id)) name = x.scenario;
        for (RoomLink.Players.Invite i : acc.invites) if (i.game.equals(id)) name = I18n.t("ui.names.inviteTip", i.who, i.scenario);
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
  void discordNotes(Component near) {
    final String url = DiceService.url, secret = playerSecret();
    javax.swing.JPanel p = new javax.swing.JPanel(new java.awt.GridBagLayout());
    java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = java.awt.GridBagConstraints.WEST; c.insets = new java.awt.Insets(4, 4, 4, 4); c.fill = java.awt.GridBagConstraints.HORIZONTAL;
    javax.swing.JLabel status = new javax.swing.JLabel(I18n.t("ui.discord.checking"));
    ccue.ui.ReadableButton link = new ccue.ui.ReadableButton(I18n.t("ui.discord.link")), unlink = new ccue.ui.ReadableButton(I18n.t("ui.discord.unlink")),
        refresh = new ccue.ui.ReadableButton(I18n.t("ui.discord.refresh")), rename = new ccue.ui.ReadableButton(I18n.t("ui.names.rename"));
    rename.setEnabled(false);
    final String[] myName = { null };
    javax.swing.JPanel row = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0)); row.add(link); row.add(rename); row.add(unlink); row.add(refresh);
    c.gridwidth = 2; p.add(status, c); c.gridy++; p.add(row, c); c.gridy++; c.gridwidth = 1;
    // A player's notes come by DM or not at all (Mark, 8 Dec 2026: "public channels for games, private can be in DMs");
    // a game's public channel is the service's, not a player's choice. A stored "channel" shows, and is saved, as DM.
    String[] modeNames = { I18n.t("ui.discord.modeDm"), I18n.t("ui.discord.modeNone") };
    javax.swing.JComboBox<String> def = new javax.swing.JComboBox<>(modeNames);
    p.add(new javax.swing.JLabel(I18n.t("ui.discord.newGames")), c); c.gridx = 1; p.add(def, c); c.gridx = 0; c.gridy++;
    javax.swing.JComboBox<String> here = null;
    final RoomLink l = link(); final String st = seat; final RoomLink.SeatToken tk = token;
    if (active() && l != null) {
      here = new javax.swing.JComboBox<>(new String[] { I18n.t("ui.discord.modeDefault"), modeNames[0], modeNames[1] });
      p.add(new javax.swing.JLabel(I18n.t("ui.discord.thisGame")), c); c.gridx = 1; p.add(here, c); c.gridx = 0; c.gridy++;
    }
    c.gridwidth = 2;
    p.add(new javax.swing.JLabel("<html><body style='width:420px;color:#555'>" + I18n.t("ui.discord.shareServer") + "</body></html>"), c);
    final javax.swing.JComboBox<String> hereBox = here;
    final boolean[] loading = { true };
    final java.util.function.Consumer<String> saveMode = mode -> new Thread(() -> {
      try { RoomLink.Notes.defaultMode(url, secret, mode); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(I18n.t("ui.discord.failed", reason(ex)))); } }, "ccnepue-discord").start();
    Runnable load = () -> new Thread(() -> {
      try {
        RoomLink.Notes n = RoomLink.Notes.me(url, secret);
        SwingUtilities.invokeLater(() -> {
          loading[0] = true;
          myName[0] = n.name;
          status.setText(!n.enabled ? I18n.t("ui.discord.notSetUp") : n.linked ? (n.name != null ? I18n.t("ui.names.signedInAs", n.name) : I18n.t("ui.discord.linkedAs", n.discordName)) : I18n.t("ui.discord.notLinked"));
          link.setEnabled(n.enabled && !n.linked); unlink.setEnabled(n.linked); rename.setEnabled(n.linked && n.name != null);
          boolean none = "none".equals(n.defaultMode);
          def.setSelectedIndex(none ? 1 : 0);
          loading[0] = false;
          if (n.linked && !none && !"dm".equals(n.defaultMode)) saveMode.accept("dm");   // an old "channel" becomes DM
        });
      } catch (Exception e) { SwingUtilities.invokeLater(() -> { status.setText(I18n.t("ui.discord.failed", reason(e))); link.setEnabled(false); unlink.setEnabled(false); }); }
    }, "ccnepue-discord").start();
    link.addActionListener(e -> new Thread(() -> {
      try { String u = RoomLink.Notes.linkUrl(url, secret, ccue.engine.Fair.SERVICE_MODULE); SwingUtilities.invokeLater(() -> { VASSAL.tools.BrowserSupport.openURL(u); status.setText(I18n.t("ui.discord.linkOpened")); }); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(I18n.t("ui.discord.failed", reason(ex)))); }
    }, "ccnepue-discord").start());
    unlink.addActionListener(e -> new Thread(() -> { try { RoomLink.Notes.unlink(url, secret); } catch (Exception ex) { LOG.log(Level.INFO, "unlink", ex); } load.run(); }, "ccnepue-discord").start());
    refresh.addActionListener(e -> load.run());
    rename.addActionListener(e -> ServerNames.rename(p, myName[0], n -> { myName[0] = n; status.setText(I18n.t("ui.names.signedInAs", n)); }));
    def.addActionListener(e -> { if (!loading[0]) saveMode.accept(def.getSelectedIndex() == 1 ? "none" : "dm"); });
    if (hereBox != null) hereBox.addActionListener(e -> { int i = hereBox.getSelectedIndex(); String mode = i == 0 ? null : i == 1 ? "dm" : "none";
      new Thread(() -> { try { l.notify(st, tk, mode); } catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(I18n.t("ui.discord.failed", reason(ex)))); } }, "ccnepue-discord").start(); });
    load.run();
    JOptionPane.showMessageDialog(near, p, I18n.t("ui.discord.title"), JOptionPane.PLAIN_MESSAGE);
    final String openNow = active() ? game : null;   // signed in (or out) just now: the identity follows at once
    new Thread(() -> identityCheck(openNow), "ccnepue-identity").start();
  }
  RoomLink link() { return link; }

  // ------------------------------------------------------------ opening a game from the server

  /** Turn-based games…: signed in with Discord, the account's games and invitations from the server; else this computer's list. */
  void choose(Component near) { ServerNames.list(this, near); }

  /** This computer's games (not signed in with Discord), or a code from the opponent. */
  void chooseLocal(Component near) {
    Map<String, String> g = games();
    List<String> labels = new ArrayList<>(), ids = new ArrayList<>();
    for (Map.Entry<String, String> e : g.entrySet()) {
      String[] p = e.getValue().split("\t");
      labels.add(I18n.t("ui.server.listLine", p[0], p.length > 2 ? p[2].replace("+", " & ") : p.length > 1 ? p[1] : "", e.getKey().substring(0, 6))); ids.add(e.getKey());
    }
    java.util.Collections.reverse(labels); java.util.Collections.reverse(ids);
    String other = I18n.t("ui.server.enterCode");
    labels.add(other);
    Object pick = JOptionPane.showInputDialog(near, I18n.t("ui.server.pick"), I18n.t("ui.server.menu"), JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick == null) return;
    if (other.equals(pick)) enterCode(near);
    else open(ids.get(labels.indexOf(pick.toString())), near);
  }

  /** A game code from the opponent (no Discord needed: the bare code always works; Mark, 7 Dec 2026). */
  void enterCode(Component near) {
    Object c = JOptionPane.showInputDialog(near, I18n.t("ui.server.codePrompt"), I18n.t("ui.server.menu"), JOptionPane.PLAIN_MESSAGE);
    if (c == null) return;
    String id = c.toString().trim().toLowerCase();
    if (!id.matches("[0-9a-f]{32}")) { JOptionPane.showMessageDialog(near, I18n.t("ui.server.badCode")); return; }
    open(id, near);
  }

  void open(String id, Component near) { open(id, near, null, false); }

  /**
   * Opens a game from the server. wantSeat: the seat when this computer does not know the game yet (an accepted
   * invitation, or the account's game on another computer); takeHere: the account's seat is held by another computer
   * signed in as this player, and moves here (service 0.6.0: the other computer stops following it).
   */
  void open(String id, Component near, String wantSeat, boolean takeHere) {
    List<String> w = waiting; if (w != null && w.contains(id)) { List<String> c = new ArrayList<>(w); c.remove(id); waiting = c; badge(GameModule.getGameModule().getPlayerWindow()); }   // opened: no longer waiting
    new Thread(() -> {
      try {
        RoomLink l = new RoomLink(id);
        RoomLink.State st = l.state();
        if (st.removed) { forget(id); fail(near, I18n.t("ui.server.removed")); return; }
        if (!st.open) { fail(near, I18n.t("ui.server.noRoom")); return; }
        // Backward compatible (Mark, 8 Dec 2026: "Can we start maintaining backward compatibility ??"): a newer module
        // opens and plays on a game begun with an older one (the moves are replayed as saves are); only a game begun
        // with a NEWER module than this one is refused, naming the version it needs.
        if (st.engine != null && st.engine.matches("\\d+(\\.\\d+)*") && CCNepUEModule.compareVersions(st.engine, CCNepUEModule.VERSION) > 0) {
          fail(near, "<html>" + I18n.t("ui.module.needsNewer", CCNepUEModule.MODULE_NAME, st.engine, CCNepUEModule.VERSION) + "</html>"); return; }
        RoomLink.SeatToken t = tokenFor(id);
        // the seat this computer holds; holding both (one computer, two windows), the one whose decision it is
        List<String> held = sides(games().get(id));
        String mine = wantSeat != null ? wantSeat : held.isEmpty() ? null : st.awaiting != null && held.contains(st.awaiting.seat) ? st.awaiting.seat : held.get(0);
        if (takeHere && mine != null) RoomLink.Players.take(DiceService.url, playerSecret(), id, mine, t);
        if (mine == null) {
          // a new game for this player: the seat nobody has claimed (two players; the code came from the other)
          for (RoomLink.Seat s : st.seats) if (!s.claimed) { mine = s.seat; break; }
          if (mine == null) { fail(near, I18n.t("ui.server.full")); return; }
        }
        l.claim(mine, t, CCNepUEModule.localName(), RoomLink.Notes.hash(playerSecret()));
        // The scenario's text: a Guest (no library) takes the room's; a full module gives the room its own once, for Guests
        String text = m.scenarioText(st.scenario);
        if (text == null) { text = RoomText.get(id); if (text != null) m.carried.put(code(st.scenario), text); }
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
        String army = side; for (RoomLink.Seat x : st.seats) { if (x.army != null) armies.put(x.seat, x.army); if (x.seat.equals(side)) army = x.army.charAt(0) + x.army.substring(1).toLowerCase(); }
        remember(id, scen, side, army);
        SwingUtilities.invokeLater(() -> {
          close();
          GameModule gm = GameModule.getGameModule();
          if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true);
          m.serverOpening = true;   // no seat question: the seat is the room's
          try { m.loadState(code(scen), upto); } finally { m.serverOpening = false; }
          if (m.rebuildWhy != null) flagRebuild(l, id, side, t, all.subList(0, upto.size()), scen);
          if (m.game == null) return;
          Side s = Side.valueOf(side);
          m.claimSide(CCNepUEModule.toChoice(m.rosterName(s)), false);
          link = l; seat = side; token = t; closing = false; game = id;
          playBack(later);
          out.execute(this::listen);
          if (assumed != null) gm.warn(I18n.t("ui.server.assumedForYou"));
          last = null; timers(st, false);
          if (m.panel != null) m.panel.refresh();
        });
      } catch (Exception e) { 
        LOG.log(Level.INFO, "room open", e);
        if (ccue.vassal.FairPlaySignIn.signIn(e)) SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.offer(near, I18n::t, () -> open(id, near, wantSeat, takeHere), null));   // both players sign in (Mark, 31 Dec 2026)
        else fail(near, reason(e));
      }
    }, "ccnepue-room-join").start();
  }

  /** The game closed or another opened: stop listening. */
  void close() {
    if (playing != null) { playing.stop(); playing = null; } backlog.clear();
    seenNow(); game = null;
    checkedAt = 0;   // the Start Screen that follows asks the server afresh, so the game just left shows if it waits on this player
    closing = true; link = null; last = null;
    WebSocket w = socket; socket = null;
    if (w != null) try { w.sendClose(WebSocket.NORMAL_CLOSURE, "closed"); } catch (RuntimeException e) { }
  }

  static void fail(Component near, String msg) {
    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(near, msg, I18n.t("ui.server.menu"), JOptionPane.WARNING_MESSAGE));
  }
  /** The scenario's code from a room's label ("001 Akragas": the code, then the battle's name for the game lists). */
  static String code(String label) { return label == null ? null : label.trim().split("\\s+", 2)[0]; }
  static String reason(Exception e) {
    if (ccue.vassal.FairPlaySignIn.signIn(e) || ccue.vassal.FairPlaySignIn.banned(e)) return ccue.vassal.FairPlaySignIn.why(I18n::t, e);
    if (e instanceof DiceService.Refused) return e.getMessage();
    return e instanceof java.net.ConnectException || e instanceof java.net.http.HttpTimeoutException ? I18n.t("ui.server.unreachable") : String.valueOf(e.getMessage());
  }
}
