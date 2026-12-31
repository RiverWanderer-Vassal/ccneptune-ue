// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Fair;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Core standard "Hidden hands protect every card" (hands.allCards, core v0.216.2; Mark, 31 Dec 2026: "Core standard should
 * be to protect all cards"). Neptune has one deck, the Command cards (the Epic battlefield plays the same cards in Epic
 * numbers; Swell and Squall are drawn face up and set aside for all to see), so the hidden cards are the cards in each
 * hand and the draw pile, all dealt by the service. Games are played at random with hidden hands on, by three computers:
 * the TOP player's, the BOTTOM player's and an observer's, each fed only the commands sent (the wire text). At many points,
 * for each of them, every card it has not been shown (another seat's card still held, by the dealer's own record) is
 * looked for:
 * <ul>
 * <li>in the save (the game's records, as the .vsav carries them), the log (the commands as a .vlog keeps them and the
 *     battle log lines), and every command sent: none of its salt, the random text known only with the card;</li>
 * <li>in what the computer knows: each such card is a stand-in on that computer, and a computer that opens the save with
 *     nothing but the file and its own keys knows no more (by email, a visit at a time);</li>
 * <li>on the screen, through {@code ccnepue.ui.HiddenCardsScreen} when given (-Dscreen=true, on the cloud test screen):
 *     the texts of the whole game window for that viewer hold no such salt, and the other hand shows only card backs.</li>
 * </ul>
 * By email: every 20 steps each player's computer is replaced by one that opened the save afresh. A game started without
 * hidden hands plays on as it always did, with no stand-in. Run with the engine's test classes (HiddenHandsTest's dealer):
 *   java -cp "harness-out:test-out:classes:$V/*" ccnepue.engine.HiddenCardsCheck games steps engine/src/ccnepue/scenarios/N0*.txt
 */
public final class HiddenCardsCheck {
  static int pass, fail, looks, screens; static boolean quiet;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 40 && !quiet) System.out.println("FAIL: " + what); } }

  /** The screen's texts for one viewer (set by the screen part when it runs); null skips the screen. */
  public static java.util.function.BiFunction<Game, Side, String[]> screen;

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNepue";
    if (Boolean.getBoolean("screen")) Class.forName("ccnepue.ui.HiddenCardsScreen");   // sets screen
    int games = Integer.parseInt(args[0]), steps = Integer.parseInt(args[1]);
    String first = null;
    for (int ai = 2; ai < args.length; ai++) {
      String t = new String(Files.readAllBytes(Paths.get(args[ai])), "UTF-8"); if (first == null) first = t;
      Scenario sc0 = Scenario.parse(t);
      for (int gi = 0; gi < games; gi++) play(t, sc0, gi, steps);
    }
    plainGame(first);
    System.out.println(looks + " looks (save, log, commands, what each computer knows), " + screens + " screens");
    System.out.println(fail == 0 ? "HiddenCardsCheck ALL OK (" + pass + ")" : "HiddenCardsCheck FAILURES: " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }

  static void play(String t, Scenario sc0, int gi, int steps) {
    long seed = 7000L * gi + sc0.code.hashCode();
    String gid = String.format("%016x", seed & 0xffffffffffffL), w = sc0.code + " game " + gi;
    Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION, HiddenHands.PROOF));
    HiddenHandsTest.Dealer dl = new HiddenHandsTest.Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), seed);
    Game[] comp = new Game[3];   // TOP, BOTTOM, observer
    Side[] seat = { Side.TOP, Side.BOTTOM, null };
    for (int i = 0; i < 3; i++) { comp[i] = new Game(Scenario.parse(t), new Random(seed + i)); final Side s = seat[i]; comp[i].hiddenView(k -> s == null ? null : dl.open(k, s), s, false); }
    List<String> wire = new ArrayList<>();   // every command sent, as sent
    Random r = new Random(seed); int refused = 0;
    try {
      send(comp, -1, dl, Game.startAction(opts), wire, 0);
      check(comp[0].hiddenHands() && comp[1].hiddenHands() && comp[2].hiddenHands(), w + ": hidden hands on");
      int n = 0;
      for (; n < steps && comp[0].phase() != Game.Phase.OVER; n++) {
        Decision d = comp[0].decision(); if (d == null || d.side == null) break;
        int me = d.side == Side.TOP ? 0 : 1;
        Action a = HiddenHandsTest.choose(comp[me], d, r); if (a == null) break;
        try { send(comp, me, dl, a, wire, me); }
        catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d); continue; }
        if (n % 5 == 0) for (int i = 0; i < 3; i++) look(w + " step " + n, t, comp[i], seat[i], dl, wire);
        if (n % 20 == 19) for (int i = 0; i < 2; i++) {   // by email: the player opens the save afresh on the next visit
          final Side s = seat[i];
          comp[i] = Game.replayHidden(Scenario.parse(t), new ArrayList<>(comp[i].encodedHistory()), k -> dl.open(k, s), s, false);
        }
      }
      for (int i = 0; i < 3; i++) look(w + " end", t, comp[i], seat[i], dl, wire);
      if (gi == 0) canary(w, t, comp[2], dl, wire);
      System.out.println(w + ": " + n + " steps" + (comp[0].phase() == Game.Phase.OVER ? ", game over" : ""));
    } catch (RuntimeException e) { check(false, w + ": " + e); e.printStackTrace(System.out); }
  }

  /** Applies a fresh action on the actor's computer (asking the dealer as the module does) and sends its wire text to the others. */
  static void send(Game[] comp, int actor, HiddenHandsTest.Dealer dl, Action a, List<String> wire, int from) {
    Game act = comp[actor < 0 ? 0 : actor];
    HiddenHands.prepare(act, a);
    for (int tries = 0; ; tries++) {
      if (tries > 60) throw new IllegalStateException("too many tries: " + a);
      try { act.applyRecorded(a); break; }
      catch (HiddenHands.Need nd) { if (!(nd instanceof HiddenHands.NeedDeal) && !(nd instanceof HiddenHands.NeedReveal) && !(nd instanceof HiddenHands.NeedBack)) throw nd; HiddenHandsTest.handle(act, dl, a, nd); }
    }
    for (String rv : a.hiddenReveals()) dl.held.remove(Integer.parseInt(rv.split("!")[0]));
    String text = a.encode(); wire.add(text);
    for (Game g : comp) if (g != act) g.applyRecorded(Action.decode(text));
  }

  /** The cards this viewer has not been shown: another seat's cards the dealer still holds (k -> {card, salt, seat}). */
  static List<String[]> unseen(HiddenHandsTest.Dealer dl, Side viewer) {
    List<String[]> u = new ArrayList<>();
    for (int k : dl.held) { String[] x = dl.dealt.get(k); if (viewer == null || !x[2].equals(viewer.name())) u.add(x); }
    return u;
  }

  /** The cards of seat s this computer can only show face down (its view of the hand, own cards opened with its keys). */
  static int seenHidden(Game g, Side s) { int n = 0; for (Card c : g.hand(s)) if (c.isHidden()) n++; return n; }

  static void look(String w, String t, Game g, Side viewer, HiddenHandsTest.Dealer dl, List<String> wire) {
    looks++;
    String who = viewer == null ? "observer" : viewer.name();
    List<String[]> u = unseen(dl, viewer);
    String save = String.join("\n", g.encodedHistory()), log = String.join("\n", g.log()), sent = String.join("\n", wire);
    for (String[] x : u) {
      check(!save.contains(x[1]), w + " (" + who + "): an unseen card's salt is in the save");
      check(!log.contains(x[1]), w + " (" + who + "): an unseen card's salt is in the log");
      check(!sent.contains(x[1]), w + " (" + who + "): an unseen card's salt is in a command sent");
    }
    if (viewer != null) check(seenHidden(g, viewer) == 0, w + " (" + who + "): its own hand is seen as it is");
    // what this computer knows: each unseen card of a seat is a stand-in there
    for (Side s : Side.values()) {
      if (s == viewer) continue;
      int held = 0; for (String[] x : u) if (x[2].equals(s.name())) held++;
      check(seenHidden(g, s) == held, w + " (" + who + "): " + s + " holds " + held + " unseen cards, this computer shows " + seenHidden(g, s) + " face down");
      // the save alone, opened with no keys, knows nothing of them either
      Game re = Game.replayHidden(Scenario.parse(t), new ArrayList<>(g.encodedHistory()), k -> null, viewer, false);
      check(seenHidden(re, s) >= held, w + " (" + who + "): the save opened afresh knows an unseen " + s + " card");
    }
    if (screen != null && (looks % 4 == 0 || w.endsWith("end"))) {
      String[] sc = screen.apply(g, viewer); screens++;
      String all = sc[0];
      for (String[] x : u) check(!all.contains(x[1]), w + " (" + who + "): an unseen card's salt is on the screen");
      if (sc.length > 1 && sc[1] != null) check(sc[1].isEmpty(), w + " (" + who + "): the screen shows another seat's card face up: " + sc[1]);
    }
  }

  /** The search is known to work: a command carrying an unseen card's salt, and a computer that knows an unseen card, are both caught. */
  static void canary(String w, String t, Game obs, HiddenHandsTest.Dealer dl, List<String> wire) {
    List<String[]> u = unseen(dl, null); if (u.isEmpty()) return;
    int f0 = fail, p0 = pass; quiet = true;
    List<String> bad = new ArrayList<>(wire); bad.add("NOTE|LEAK|" + u.get(0)[1]);
    look(w + " canary", t, obs, null, dl, bad);
    boolean caught = fail > f0; fail = f0; pass = p0;
    check(caught, w + ": a salt slipped into a command is caught (the search works)");
    f0 = fail; p0 = pass;
    look(w + " canary 2", t, obs, Side.TOP, dl, wire);   // the observer's computer taken for TOP's: TOP's own cards are stand-ins there, so this must fail
    caught = fail > f0; fail = f0; pass = p0; quiet = false;
    check(caught, w + ": a computer that does not hold what it should is caught");
  }

  /** A game begun without hidden hands plays on as it always did: no stand-in, replays to the same game. */
  static void plainGame(String t) {
    Game g = new Game(Scenario.parse(t), new Random(5)); g.start(Collections.emptySet());
    Random r = new Random(5);
    for (int n = 0; n < 300 && g.phase() != Game.Phase.OVER; n++) { Action a = new RandomPlayer(r).choose(g); if (a == null) break; try { g.apply(a); } catch (IllegalArgumentException e) { } }
    check(!g.hiddenHands(), "plain game: no hidden hands");
    for (Side s : Side.values()) check(HiddenHandsTest.standIns(g, s) == 0, "plain game: no stand-in");
    check(HiddenHandsTest.state(Game.replay(Scenario.parse(t), g.encodedHistory())).equals(HiddenHandsTest.state(g)), "plain game: replays to the same game");
  }
}
