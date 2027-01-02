// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.*;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.DiceService;
import ccue.vassal.HandService;
import java.util.*;
import javax.swing.SwingUtilities;

/**
 * Hidden hands with the module's own part ({@link HiddenPlay}) on two computers and the real service (fairplay-service
 * on its local dev server, with a high ROLL_LIMITER): seats claimed before the start, the opening, draws, reveals and
 * reshuffles through the service, a finished game published, and the watch's warning when the opponent has a card shown
 * that no rule called for. No Vassal and no art needed.
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=KEY -cp "build/mod:out:$V/*" ccnepue.vassal.HiddenServiceCheck steps new|old engine/src/ccnepue/scenarios/N0*.txt
 */
public final class HiddenServiceCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }

  /** One player's computer. */
  static final class Client implements HiddenPlay.Host {
    final Side side; final Identity id; final HiddenPlay hidden; volatile Game game; Client other;
    volatile boolean busy, waiting; volatile String trouble; final List<String> warned = new ArrayList<>();
    Client(Side s) throws Exception { this(s, Identity.fresh()); }
    Client(Side s, Identity id) { side = s; this.id = id; hidden = new HiddenPlay(this); }
    /** The game saved and opened again on a computer that knows only the player's identity and the file (-Dreopen). */
    Client reopened(String t) {
      Client c = new Client(side, id);
      c.game = Game.replayHidden(Scenario.parse(t), new ArrayList<>(game.encodedHistory()), c.hidden::opener, side, false); return c;
    }
    /** The player has left the seat (Choose side). */ volatile boolean gone;
    @Override public Side mySide() { return gone ? null : side; }
    @Override public Game game() { return game; }
    @Override public List<Identity> identities() { return Collections.singletonList(id); }
    @Override public void busy(boolean on) { busy = on; }
    @Override public void waitsFor(String key) { }
    @Override public void flash(String s) { }
    @Override public void warn(String s) { warned.add(s); }
    @Override public void refresh() { if (game.hiddenHands()) hidden.attach(game, side); }
    /** As CCNUEModule.startWith. */
    void start(Action a) {
      waiting = true;
      try { game.applyRecorded(a); } catch (HiddenHands.Need n) { hidden.resolve(game, gidOf(a), a, n, () -> start(a), e -> { trouble = "start: " + e; waiting = false; }); return; }
      sent(a);
    }
    /** As CCNUEModule.actLocal. */
    @Override public void act(Action a) { long t0 = System.nanoTime(); try { act0(a); } finally { slowest = Math.max(slowest, (System.nanoTime() - t0) / 1000000); } }
    static long slowest;
    void act0(Action a) {
      waiting = true;
      try {
        hidden.attach(game, side); HiddenHands.prepare(game, a);
        game.applyRecorded(a);
      } catch (HiddenHands.Need n) { hidden.resolve(game, game.hiddenGame(), a, n, () -> act(a), e -> { trouble = a.type + ": " + e; waiting = false; }); return; }
      catch (RuntimeException e) { waiting = false; refused = String.valueOf(e.getMessage()); return; }
      sent(a);
    }
    volatile String refused;
    void sent(Action a) { other.game.applyRecorded(Action.decode(a.encode())); refresh(); other.refresh(); waiting = false; }
  }
  /** The deals the game used, or the cards it gave back, as the module tells the service. */
  @SuppressWarnings("unchecked") static String numbers(Game g, String field) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Field f = HiddenHands.class.getDeclaredField(field); f.setAccessible(true);
    return Hands.numberText((Collection<Integer>) f.get(h.get(g)));
  }
  static int rollsOf(Game g) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Field f = HiddenHands.class.getDeclaredField("rolls"); f.setAccessible(true); return f.getInt(h.get(g));
  }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle(Client c) throws Exception { for (int i = 0; i < 6000 && (c.waiting || c.busy); i++) Thread.sleep(5); if (c.trouble != null) throw new IllegalStateException(c.trouble); if (c.waiting) throw new IllegalStateException("still waiting"); }

  static String gidOf(Action start) { for (String o : start.args) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  static final Random R = new Random(9); static final RandomPlayer RP = new RandomPlayer(R);
  /** Varrobot plays (-Dplayer=bot; else random legal choices): from the player's own copy, with only the cards it holds. */
  static final boolean BOT = "bot".equals(System.getProperty("player"));
  static final HeuristicBot HB = new HeuristicBot();
  static final int REOPEN = Integer.getInteger("reopen", 0);   // both players save, quit and open the game again every so many steps
  static Action choose(Client me) { for (int i = 0; i < 20; i++) { Action x = BOT ? HB.choose(me.game, R) : RP.choose(me.game); if (x == null) return null; if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) return x; } return null; }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNepue"; HiddenPlay.WATCH_MS = 0; ccue.vassal.HandWatch.QUIET_MS = 0; HiddenPlay.FINISH_MS = 500;
    int steps = Integer.parseInt(args[0]); boolean old = args[1].equals("old");
    for (int i = 2; i < args.length; i++) game(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[i])), "UTF-8"), steps, old);
    System.out.println("slowest step " + Client.slowest + " ms");
    System.out.println(fails == 0 ? "HiddenServiceCheck ALL OK (" + oks + ")" : "HiddenServiceCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
  static String view(Game g) { StringBuilder b = new StringBuilder(); b.append(g.phase()).append(g.turn()).append(g.active()).append(g.hiddenPlace()).append(g.hiddenLastDeal()); for (Side s : Side.values()) b.append(g.banners(s)).append(g.hiddenHeld(s)); for (Piece p : g.pieces()) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks); return b.toString(); }
  static void game(String t, int steps, boolean old) throws Exception {
    Scenario sc = Scenario.parse(t); Set<String> o = new TreeSet<>();
    Client A = new Client(Side.TOP), B = new Client(Side.BOTTOM); A.other = B; B.other = A; final Client sA = A;
    A.game = new Game(Scenario.parse(t), new Random(1)); B.game = new Game(Scenario.parse(t), new Random(2));
    String gid = DiceService.newGame("hidden hands check"); o.add("DICE:" + gid); o.add(HiddenHands.OPTION); if (!old) o.add(HiddenHands.PROOF);
    HiddenPlay.register(gid, sc, o); final boolean tied = HiddenPlay.tied(gid); if (tied) o.add(HiddenHands.ROLLS);   // each card tied to the dice (service 0.6.72)
    int high = 1;   // (the start may use roll 1)
    if (old) {   // as 0.0.13 registered it, before the service asked for proof: the local database's row set back (-Dservice=folder of the dev server)
      Process p = new ProcessBuilder("npx", "wrangler", "d1", "execute", "commandsandcolors-dice", "--local", "--command", "UPDATE hand_games SET proof = 0, starter = NULL WHERE game_id = '" + gid + "'").directory(new java.io.File(System.getProperty("service"))).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      if (p.waitFor() != 0) throw new IllegalStateException("the row was not set back");
    }
    Hands.SeatKey k = A.hidden.claimNew(gid, Side.TOP);
    edt(() -> { sA.hidden.starting(gid, Side.TOP, k); sA.start(Game.startAction(o)); }); settle(A);
    int n = 0, refused = 0, reopens = 0; long t0 = System.currentTimeMillis();
    for (; n < steps && A.game.phase() != Game.Phase.OVER; n++) {
      if (REOPEN > 0 && n > 0 && n % REOPEN == 0) {
        String was = view(A.game); Client a2 = A.reopened(t), b2 = B.reopened(t); a2.other = b2; b2.other = a2; A = a2; B = b2;
        Client fa = A, fb = B; edt(() -> { fa.refresh(); fb.refresh(); });
        check(view(A.game).equals(was) && view(B.game).equals(was), sc.code + " step " + n + ": the reopened game is the game saved"); reopens++;
      }
      final Client A0 = A, B0 = B;
      Decision d = A0.game.decision(); if (d == null || d.side == null) break;
      Client me = d.side == Side.TOP ? A0 : B0; Action[] a = new Action[1];
      for (int i = 0; i < 400; i++) { boolean[] ok = { true }; edt(() -> { me.refresh(); for (Card c : me.game.hand(me.side)) if (c.isHidden()) ok[0] = false; }); if (ok[0]) break; Thread.sleep(10); }
      edt(() -> { for (Card c : me.game.hand(me.side)) check(!c.isHidden(), sc.code + ": own hand seen"); for (Card c : me.other.game.hand(me.side)) check(c.isHidden() || me.other.game.hiddenShown().values().stream().anyMatch(x -> x[0].equals(c.name())), sc.code + ": the other computer does not see it"); a[0] = choose(me); });
      if (a[0] == null) break;
      if (n % 3 == 0) { edt(() -> HiddenHands.prepare(me.game, a[0])); DiceService.Roll roll = DiceService.roll(gid, ++high, Fair.actionHash(a[0].core())); a[0].withSeed('S', roll.seed, roll.n + ":" + roll.sig); }   // the service's dice, as the module asks for them
      me.refused = null; edt(() -> me.act(a[0])); settle(me);
      if (me.refused != null) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d + ": " + me.refused); continue; }
      check(view(A0.game).equals(view(B0.game)), sc.code + " step " + n + ": both computers agree");
      if (n % 20 == 0) { Client w = d.side == Side.TOP ? A0 : B0; final int at = n; edt(() -> { Game r = w.game.again();   // a trial on the screen replays as this computer sees the game
        check(view(r).equals(view(w.game)), sc.code + " step " + at + ": a trial replay is the game");
        for (Card c : r.hand(w.side)) check(!c.isHidden(), sc.code + " step " + at + ": a trial replay knows the player's own cards"); }); }
    }
    final Client fA = A, fB = B;
    for (int i = 0; i < 20; i++) { edt(() -> { fA.refresh(); fB.refresh(); }); Thread.sleep(25); }
    check(fA.warned.isEmpty() && fB.warned.isEmpty(), sc.code + ": no warning in an honest game " + fA.warned + fB.warned);
    System.out.println(sc.code + (old ? " (started by 0.0.13)" : "") + ": " + n + " steps, " + fA.game.hiddenLastDeal() + " deals, " + fA.game.weather.size() + " weather, " + refused + " refused, " + reopens + " reopened, " + (System.currentTimeMillis() - t0) / 1000 + " s, " + fA.game.phase());
    if (fA.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 1200 && !(fA.game.hiddenPublished() && fB.game.hiddenPublished()); i++) { edt(() -> { fA.refresh(); fB.refresh(); }); Thread.sleep(25); }
      check(fA.game.hiddenPublished() && fB.game.hiddenPublished(), sc.code + ": the finished game shows every card");
      return;
    }
    if (old) return;
    Hands.Slot s = fA.game.hiddenHeld(Side.TOP).get(0);   // the opponent has the service show one of this player's cards: this player is told
    HandService.reveal(gid, s.k, Fair.actionHash("PEEK"), "a look", HandService.Caller.seat("BOTTOM", Hands.seatKey(fB.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid)));
    for (int j = 0; j < 60 && fA.warned.isEmpty() && fA.game.phase() != Game.Phase.OVER; j++) {
      Client me = fA.game.decision().side == Side.TOP ? fA : fB; edt(() -> { Action x = choose(me); if (x != null) me.act(x); }); settle(me);
      for (int i = 0; i < 4; i++) { Thread.sleep(25); edt(fA::refresh); }
    }
    check(fA.warned.size() == 1 && fB.warned.isEmpty(), sc.code + ": the player is warned of the card shown " + fA.warned);
    // a player asks for their next card early (a changed module could): the real draw then leaves a gap, and both are told
    if (fA.game.phase() == Game.Phase.OVER) return;
    int had = fA.warned.size(); boolean top = fA.game.decision().side == Side.TOP; Client asker = top ? fA : fB;
    try { HandService.deal(gid, Fair.actionHash("another place"), Fair.actionHash("EARLY"), top ? "TOP" : "BOTTOM", 1, numbers(fA.game, "used"), numbers(fA.game, "back"), rollsOf(fA.game), -1, HandService.Caller.seat(top ? "TOP" : "BOTTOM", Hands.seatKey(asker.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid))); } catch (ccue.vassal.DiceService.Refused e) { if (String.valueOf(e.getMessage()).contains("left in the deck")) return; throw e; }   // (the deck happens to be empty)
    for (int j = 0; j < 600 && (fA.warned.size() == had || fB.warned.isEmpty()) && fA.game.phase() != Game.Phase.OVER; j++) {
      Client me = fA.game.decision().side == Side.TOP ? fA : fB; edt(() -> { Action x = choose(me); if (x != null) me.act(x); }); settle(me); edt(fA::refresh); edt(fB::refresh); edt(() -> { });
    }
    check(fA.warned.size() == had + 1 && fB.warned.size() == 1 || fA.game.phase() == Game.Phase.OVER && fB.warned.isEmpty(), sc.code + ": both players are told of a card asked for early " + fA.warned + fB.warned + " " + fA.game.phase());
    left(sc, gid, fA, fB);
  }
  /** Seats left by their players' own choice: the next player gets the cards, and learns that the other side has seen them. */
  static void left(Scenario sc, String gid, Client A, Client B) throws Exception {
    if (!HiddenPlay.tied(gid) || A.game.phase() == Game.Phase.OVER) return;
    Client c = new Client(Side.TOP); c.other = B;
    c.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), c.hidden::opener, Side.TOP, false);
    for (int i = 0; i < 30; i++) { edt(c::refresh); Thread.sleep(20); }
    boolean[] sees = new boolean[1]; edt(() -> sees[0] = c.game.hand(Side.TOP).stream().anyMatch(x -> !x.isHidden() && !B.game.hand(Side.TOP).contains(x)));   // (a card every player has seen aside)
    check(!sees[0], sc.code + ": a seat whose player is there can't be taken");
    leave(A); leave(B);   // both leave, and TOP's old player takes the other side
    Client d = new Client(Side.TOP); d.other = B; d.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), d.hidden::opener, Side.TOP, false);
    Client a2 = new Client(Side.BOTTOM, A.id); a2.other = d; a2.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), a2.hidden::opener, Side.BOTTOM, false);
    for (int i = 0; i < 60; i++) { edt(a2::refresh); if (i > 20) edt(d::refresh); Thread.sleep(20); }
    edt(() -> { for (Card x : d.game.hand(Side.TOP)) check(!x.isHidden(), sc.code + ": the next player has the seat's cards"); for (Card x : a2.game.hand(Side.BOTTOM)) check(!x.isHidden(), sc.code + ": and so has the other seat's"); });
    check(d.warned.size() == 1 && a2.warned.isEmpty(), sc.code + ": and is told that the other side held it before " + d.warned + a2.warned);
  }
  static void leave(Client c) throws Exception {
    Runnable[] l = new Runnable[1]; edt(() -> { l[0] = c.hidden.leaving(); c.gone = true; l[0].run(); });
    Thread.sleep(400);
  }
}
