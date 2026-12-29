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
    Client(Side s) throws Exception { side = s; id = Identity.fresh(); hidden = new HiddenPlay(this); }
    @Override public Game game() { return game; }
    @Override public List<Identity> identities() { return Collections.singletonList(id); }
    @Override public void busy(boolean on) { busy = on; }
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
    @Override public void act(Action a) {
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
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle(Client c) throws Exception { for (int i = 0; i < 6000 && (c.waiting || c.busy); i++) Thread.sleep(5); if (c.trouble != null) throw new IllegalStateException(c.trouble); if (c.waiting) throw new IllegalStateException("still waiting"); }

  static String gidOf(Action start) { for (String o : start.args) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  static final Random R = new Random(9); static final RandomPlayer RP = new RandomPlayer(R);
  static Action choose(Client me) { for (int i = 0; i < 20; i++) { Action x = RP.choose(me.game); if (x == null) return null; if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) return x; } return null; }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNepue"; HiddenPlay.WATCH_MS = 0; HiddenPlay.FINISH_MS = 500;
    int steps = Integer.parseInt(args[0]); boolean old = args[1].equals("old");
    for (int i = 2; i < args.length; i++) game(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[i])), "UTF-8"), steps, old);
    System.out.println(fails == 0 ? "HiddenServiceCheck ALL OK (" + oks + ")" : "HiddenServiceCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
  static String view(Game g) { StringBuilder b = new StringBuilder(); b.append(g.phase()).append(g.turn()).append(g.active()).append(g.hiddenPlace()).append(g.hiddenLastDeal()); for (Side s : Side.values()) b.append(g.banners(s)).append(g.hiddenHeld(s)); for (Piece p : g.pieces()) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks); return b.toString(); }
  static void game(String t, int steps, boolean old) throws Exception {
    Scenario sc = Scenario.parse(t); Set<String> o = new TreeSet<>();
    Client A = new Client(Side.TOP), B = new Client(Side.BOTTOM); A.other = B; B.other = A;
    A.game = new Game(Scenario.parse(t), new Random(1)); B.game = new Game(Scenario.parse(t), new Random(2));
    String gid = DiceService.newGame("hidden hands check"); o.add("DICE:" + gid); o.add(HiddenHands.OPTION); if (!old) o.add(HiddenHands.PROOF);
    HiddenPlay.register(gid, sc, o);
    if (old) {   // as 0.0.13 registered it, before the service asked for proof: the local database's row set back (-Dservice=folder of the dev server)
      Process p = new ProcessBuilder("npx", "wrangler", "d1", "execute", "commandsandcolors-dice", "--local", "--command", "UPDATE hand_games SET proof = 0, starter = NULL WHERE game_id = '" + gid + "'").directory(new java.io.File(System.getProperty("service"))).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      if (p.waitFor() != 0) throw new IllegalStateException("the row was not set back");
    }
    Hands.SeatKey k = A.hidden.claimNew(gid, Side.TOP);
    edt(() -> { A.hidden.starting(gid, Side.TOP, k); A.start(Game.startAction(o)); }); settle(A);
    int n = 0, refused = 0; long t0 = System.currentTimeMillis();
    for (; n < steps && A.game.phase() != Game.Phase.OVER; n++) {
      Decision d = A.game.decision(); if (d == null || d.side == null) break;
      Client me = d.side == Side.TOP ? A : B; Action[] a = new Action[1];
      for (int i = 0; i < 400; i++) { boolean[] ok = { true }; edt(() -> { me.refresh(); for (Card c : me.game.hand(me.side)) if (c.isHidden()) ok[0] = false; }); if (ok[0]) break; Thread.sleep(10); }
      edt(() -> { for (Card c : me.game.hand(me.side)) check(!c.isHidden(), sc.code + ": own hand seen"); for (Card c : me.other.game.hand(me.side)) check(c.isHidden() || me.other.game.hiddenShown().values().stream().anyMatch(x -> x[0].equals(c.name())), sc.code + ": the other computer does not see it"); a[0] = choose(me); });
      if (a[0] == null) break;
      me.refused = null; edt(() -> me.act(a[0])); settle(me);
      if (me.refused != null) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d + ": " + me.refused); continue; }
      check(view(A.game).equals(view(B.game)), sc.code + " step " + n + ": both computers agree");
    }
    for (int i = 0; i < 20; i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
    check(A.warned.isEmpty() && B.warned.isEmpty(), sc.code + ": no warning in an honest game " + A.warned + B.warned);
    System.out.println(sc.code + (old ? " (started by 0.0.13)" : "") + ": " + n + " steps, " + A.game.hiddenLastDeal() + " deals, " + A.game.weather.size() + " weather, " + refused + " refused, " + (System.currentTimeMillis() - t0) / 1000 + " s, " + A.game.phase());
    if (A.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 1200 && !(A.game.hiddenPublished() && B.game.hiddenPublished()); i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
      check(A.game.hiddenPublished() && B.game.hiddenPublished(), sc.code + ": the finished game shows every card");
      return;
    }
    if (old) return;
    Hands.Slot s = A.game.hiddenHeld(Side.TOP).get(0);   // the opponent has the service show one of this player's cards: this player is told
    HandService.reveal(gid, s.k, Fair.actionHash("PEEK"), "a look", HandService.Caller.seat("BOTTOM", Hands.seatKey(B.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid)));
    for (int j = 0; j < 60 && A.warned.isEmpty() && A.game.phase() != Game.Phase.OVER; j++) {
      Client me = A.game.decision().side == Side.TOP ? A : B; edt(() -> { Action x = choose(me); if (x != null) me.act(x); }); settle(me);
      for (int i = 0; i < 4; i++) { Thread.sleep(25); edt(A::refresh); }
    }
    check(A.warned.size() == 1 && B.warned.isEmpty(), sc.code + ": the player is warned of the card shown " + A.warned);
  }
}
