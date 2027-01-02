// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Hidden hands (HiddenHands; cc-ue-core docs/fair-play.md rule 13; as CCN UE's HiddenHandsTest) played by two simulated
 * computers and a stand-in dealer that does what the fair play service does (deals from its own deck, shows Swell and
 * Squall as they are drawn, reveals for a rule, takes cards back). Every scenario given is played out at random, each
 * side choosing from what its own computer sees, and after every action:
 * <ul>
 * <li>both computers' games are the same, and neither holds a card of the other side it has not been shown;</li>
 * <li>each computer sees its own hand as the cards the dealer gave it;</li>
 * <li>every card is accounted for (the dealer's held cards are exactly the stand-ins);</li>
 * <li>the history replays to the same game, and once published it replays with no stand-in left.</li>
 * </ul>
 * Also: the wire text round-trips, a reveal that does not match what was dealt is refused, a card played without being
 * shown is refused, a deal not used is refused, and a game started without the option has no stand-in.
 * Run: java ... ccnepue.engine.HiddenHandsTest games steps engine/src/ccnepue/scenarios/N0*.txt
 */
public class HiddenHandsTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 40) System.out.println("FAIL: " + what); } }

  /** The dealer signs as the service does, with a key of its own. */
  static final java.security.PrivateKey SIGN;
  static {
    try {
      java.security.KeyPair p = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair(); SIGN = p.getPrivate();
      byte[] x = p.getPublic().getEncoded(); Fair.addKey(Base64.getEncoder().encodeToString(Arrays.copyOfRange(x, x.length - 32, x.length)));
    } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  static String sign(String m) {
    try { java.security.Signature g = java.security.Signature.getInstance("Ed25519"); g.initSign(SIGN); g.update(m.getBytes(java.nio.charset.StandardCharsets.UTF_8)); return Base64.getEncoder().encodeToString(g.sign()); }
    catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** The service's part, done here: its deck, the cards it dealt, and their salts. */
  static final class Dealer {
    final String gid; final List<String> pool; final Random r; int k, d;
    final Map<Integer, String[]> dealt = new HashMap<>();   // k -> {card, salt, seat}
    final Set<Integer> held = new TreeSet<>();
    /** The weather cards of the last deal, shown as they were drawn (the service's face-up deal). */
    final List<String> faceUp = new ArrayList<>();
    Dealer(String gid, List<String> deck, long seed) { this.gid = gid; pool = new ArrayList<>(deck); r = new Random(seed); }
    /** A game started before 0.0.14: its deals are signed the old way. */
    boolean old;
    String deal(HiddenHands.NeedDeal n, Action a) { return deal(n.side, n.count, n.place, Fair.actionHash(a.core()), n.used, n.back); }
    String signed(int d, String seat, String place, String hash, List<Hands.Slot> sl, String used, String back) {
      return HiddenHands.dealText(d, seat, sl, sign(old ? Hands.dealMessage(Fair.SERVICE_MODULE, gid, d, hash, seat, sl) : Hands.dealMessage(Fair.SERVICE_MODULE, gid, d, place, hash, seat, sl, used, back)));
    }
    String deal(Side s, int n, String place, String hash, String used, String back) {
      List<Hands.Slot> sl = new ArrayList<>(); faceUp.clear();
      for (int i = 0; i < n; i++) {
        String c = pool.remove(r.nextInt(pool.size())); k++;
        String salt = Base64.getEncoder().encodeToString(Fair.sha((gid + "|" + k).getBytes())).substring(0, 22);
        dealt.put(k, new String[] { c, salt, s.name() });
        if (Card.valueOf(c).group == Card.Group.WEATHER) faceUp.add(HiddenHands.revealText(k, c, salt)); else held.add(k);
        sl.add(new Hands.Slot(k, Hands.fingerprint(Hands.context(Fair.SERVICE_MODULE, gid, k, s.name()), c, salt), null));
      }
      return signed(++d, s.name(), place, hash, sl, used, back);
    }
    String[] open(int kk, Side viewer) { String[] x = dealt.get(kk); return x != null && (viewer == null || x[2].equals(viewer.name())) ? new String[] { x[0], x[1] } : null; }
    String reveal(int kk) { held.remove(kk); String[] x = dealt.get(kk); return HiddenHands.revealText(kk, x[0], x[1]); }
    void giveBack(List<String[]> cards) { for (String[] c : cards) { String[] x = dealt.get(Integer.parseInt(c[0])); if (!x[0].equals(c[1]) || !x[1].equals(c[2])) throw new IllegalStateException("give back mismatch"); pool.add(c[1]); } }
  }

  /** Applies a fresh action as the module does: asks the dealer for whatever the game says it needs, then sends it on. */
  static Action play(Game actor, Game other, Dealer dl, Action a) {
    HiddenHands.prepare(actor, a);
    for (int tries = 0; ; tries++) {
      if (tries > 60) throw new IllegalStateException("too many tries: " + a);
      try { actor.applyRecorded(a); break; }
      catch (HiddenHands.Need n) { if (!(n instanceof HiddenHands.NeedDeal) && !(n instanceof HiddenHands.NeedReveal) && !(n instanceof HiddenHands.NeedBack)) throw n; handle(actor, dl, a, n); continue; }
      catch (IllegalArgumentException e) { if (a.hiddenParts()) System.out.println("REFUSED with hidden parts: " + a + " : " + e.getMessage() + " at " + actor.decision); throw e; }
    }
    for (String r : a.hiddenReveals()) dl.held.remove(Integer.parseInt(r.split("!")[0]));
    other.applyRecorded(Action.decode(a.encode()));
    return a;
  }
  static void handle(Game actor, Dealer dl, Action a, HiddenHands.Need n0) {
    for (int tries = 0; tries < 1; tries++) {
      try { throw n0; }
      catch (HiddenHands.NeedDeal n) { a.withDeal(dl.deal(n, a)); for (String f : dl.faceUp) a.withReveal(f); }
      catch (HiddenHands.NeedReveal n) {
        if (!HiddenHands.revealOwn(actor, a, n)) for (int k : n.ks) if (actor.hh.opener.apply(k) == null) a.withReveal(dl.reveal(k));
      }
      catch (HiddenHands.NeedBack n) { dl.giveBack(n.cards); StringBuilder b = new StringBuilder(); for (String[] c : n.cards) { if (b.length() > 0) b.append(','); b.append(c[0]); } a.withBack(b.toString()); }
    }
  }

  static boolean poolWarned;
  static int standIns(Game g, Side s) { int n = 0; for (Card c : g.hands.get(s)) if (c.isHidden()) n++; return n; }

  /** The public state both computers must agree on. */
  static String state(Game g) {
    StringBuilder b = new StringBuilder();
    b.append(g.phase).append('|').append(g.turn).append('|').append(g.active()).append('|').append(g.decision).append('|').append(g.deck.size()).append('\n');
    for (Side s : Side.values()) b.append(s).append(':').append(g.hands.get(s)).append('|').append(g.banners(s)).append('\n');
    b.append(g.discard).append(g.weather).append('\n');
    if (g.hh != null) b.append(g.hh).append('\n');
    for (Piece p : g.pieces()) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks).append(p.gone ? "g" : "").append(';');
    return b.toString();
  }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNepue";
    int games = Integer.parseInt(args[0]), steps = Integer.parseInt(args[1]);
    int played = 0, actions = 0, reveals = 0, backs = 0, deals = 0, weather = 0, published = 0;
    String first = null;
    for (int ai = 2; ai < args.length; ai++) {
      String t = new String(Files.readAllBytes(Paths.get(args[ai])), "UTF-8");
      if (first == null) first = t;
      Scenario sc0 = Scenario.parse(t);
      for (int gi = 0; gi < games; gi++) {
        long seed = 1000L * gi + sc0.code.hashCode();
        String gid = String.format("%016x", seed & 0xffffffffffffL);
        Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION));
        Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), seed);
        dl.old = gi % 3 == 2; if (!dl.old) opts.add(HiddenHands.PROOF);   // every third game as 0.0.13 started it
        Game A = new Game(Scenario.parse(t), new Random(seed)), B = new Game(Scenario.parse(t), new Random(seed + 1));
        A.hiddenView(k -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView(k -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
        String w = sc0.code + " game " + gi;
        Random r = new Random(seed); int refused = 0;
        try {
          play(A, B, dl, Game.startAction(opts));
          check(A.hiddenHands() && B.hiddenHands(), w + ": hidden hands on");
          int n = 0;
          for (; n < steps && A.phase() != Game.Phase.OVER; n++) {
            Decision d = A.decision();
            if (d == null || d.side == null) break;
            Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
            Action a = choose(me, d, r);
            if (a == null) break;
            Action sent;
            try { sent = play(me, them, dl, a); }
            catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; if ("bound must be positive".equals(e.getMessage())) { e.printStackTrace(System.out); throw e; } n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d + ": " + e.getMessage()); continue; }
            actions++; deals += sent.hiddenDeals().size(); reveals += sent.hiddenReveals().size(); if (sent.hiddenBack() != null) backs++;
            String da = state(A), db = state(B);
            check(da.equals(db), w + " step " + n + ": both computers agree" + (da.equals(db) ? "" : "\n A " + da + "\n B " + db + "\n last " + sent));
            for (Game g : new Game[] { A, B }) {
              Side mine = g == A ? Side.TOP : Side.BOTTOM, theirs = mine.other();
              for (Card c : g.hand(mine)) check(!c.isHidden(), w + " step " + n + ": own hand seen as it is");
              for (Card c : g.hand(theirs)) check(c.isHidden() || !g.hands.get(theirs).isEmpty() && g.hands.get(theirs).contains(c), w + " step " + n + ": the other hand stays hidden");
            }
            if (dl.pool.size() != A.deck.size() && !poolWarned) { poolWarned = true; System.out.println(w + " step " + n + ": dealer pool " + dl.pool.size() + " != deck " + A.deck.size() + " after " + sent + "\n discard " + A.discard + " weather " + A.weather + " hands " + A.hands); }
            int held = 0; for (Side s : Side.values()) held += standIns(A, s);
            check(held == dl.held.size(), w + " step " + n + ": stand-ins " + held + " = cards held at the dealer " + dl.held.size());
          }
          weather += A.weather.size();
          Game re = Game.replay(Scenario.parse(t), A.encodedHistory());
          check(state(re).equals(state(A)), w + ": replays to the same game");
          Game pub = Game.replayHidden(Scenario.parse(t), A.encodedHistory(), k -> dl.open(k, null), null, true);
          int left = 0; for (Side s : Side.values()) for (Card c : pub.hand(s)) if (c.isHidden()) left++;
          check(state(pub).equals(state(A)), w + ": published replay is the same game");
          check(left == 0, w + ": published, no stand-in left (" + left + ")");
          if (A.phase() == Game.Phase.OVER) {   // the game over: the service publishes every card, recorded in the game as a note
            Map<Integer, String[]> all = new TreeMap<>(); for (Map.Entry<Integer, String[]> e : dl.dealt.entrySet()) all.put(e.getKey(), new String[] { e.getValue()[0], e.getValue()[1] });
            Map<Integer, String[]> bad = new TreeMap<>(all); Integer k1 = A.hh.live.isEmpty() ? null : A.hh.live.values().iterator().next();
            if (k1 != null) { bad.put(k1, new String[] { all.get(k1)[0], "AAAAAAAAAAAAAAAAAAAAAA" }); boolean refusedBad = false;
              try { A.apply(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, "TOP", HiddenHands.publishText(bad))); } catch (IllegalArgumentException e) { refusedBad = true; }
              check(refusedBad, w + ": a published card that does not match its deal is refused"); }
            Action pa = new Action(Action.Type.NOTE, HiddenHands.PUBLISH, "TOP", HiddenHands.publishText(all));
            A.apply(pa); B.applyRecorded(Action.decode(pa.encode()));
            Action twice = new Action(Action.Type.NOTE, HiddenHands.PUBLISH, "BOTTOM", HiddenHands.publishText(all)); B.apply(twice); A.applyRecorded(Action.decode(twice.encode()));
            check(A.hiddenPublished() && B.hiddenPublished() && state(A).equals(state(B)), w + ": published on both computers, which agree");
            for (Game g : new Game[] { A, B, Game.replay(Scenario.parse(t), A.encodedHistory()) }) for (Side s : Side.values()) for (Card c : g.hands.get(s)) check(!c.isHidden(), w + ": published, every card shown (" + c + ")");
            Game rp = Game.replay(Scenario.parse(t), A.encodedHistory());
            check(rp.hiddenPublished() && state(rp).equals(state(A)), w + ": the published game replays from its own history");
            published++;
          }
          played++;
          System.out.println(w + ": " + n + " steps" + (A.phase() == Game.Phase.OVER ? ", game over" : ""));
        } catch (RuntimeException e) { check(false, w + ": " + e); e.printStackTrace(System.out); }
      }
    }
    wire(); tamper(first); attacks(first); plain(first);
    System.out.println(played + " games, " + actions + " actions, " + deals + " deals, " + reveals + " reveals, " + backs + " reshuffles, " + weather + " weather cards drawn face up, " + published + " finished games published");
    System.out.println(fail == 0 ? "HiddenHandsTest ALL OK (" + pass + ")" : "HiddenHandsTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** A random choice from what this computer sees: its own cards as they are; a reply card only if it holds one. */
  static Action choose(Game me, Decision d, Random r) {
    RandomPlayer rp = new RandomPlayer(r);
    for (int i = 0; i < 20; i++) {
      Action a = rp.choose(me);
      if (a == null) return null;
      if ((a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) && a.arg(0) != null) {
        Card c = Card.valueOf(a.arg(0));
        if (c.isHidden()) { Card s = me.seen(c); if (s.isHidden()) continue; a.args.set(0, s.name()); }
      }
      return a;
    }
    return null;
  }

  static void wire() {
    Action a = new Action(Action.Type.PLAY_CARD, "PROBE_LEFT").withSeed('S', "ab", "3:sig/+=");
    a.withDeal("4!TOP!7:" + "0".repeat(64) + ":-!sig+/=").withReveal("7!PROBE_LEFT!c2FsdA==").withBack("1,2");
    Action b = Action.decode(a.encode());
    check(b.encode().equals(a.encode()) && b.core().equals("PLAY_CARD|PROBE_LEFT") && b.hiddenDeals().size() == 1 && b.hiddenReveals().size() == 1 && "1,2".equals(b.hiddenBack()) && b.seed().equals("ab"), "wire text round-trips: " + b.encode());
    check(Action.decode("PLAY_CARD|PROBE_LEFT").encode().equals("PLAY_CARD|PROBE_LEFT"), "an action without hidden parts is unchanged");
  }

  /** A reveal that is not the card dealt is refused; so is a card played without being shown, and a deal not used. */
  static void tamper(String t) {
    String gid = "00000000deadbeef"; Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION, HiddenHands.PROOF));
    Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), 7);
    Game A = new Game(Scenario.parse(t), new Random(1)), B = new Game(Scenario.parse(t), new Random(2));
    A.hiddenView(k -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView(k -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
    play(A, B, dl, Game.startAction(opts));
    Decision d = A.decision();
    check(d != null && d.kind == Decision.Kind.PLAY_CARD, "a card to play");
    if (d == null || d.kind != Decision.Kind.PLAY_CARD) return;
    Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
    Card ph = null; for (Card c : me.hands.get(d.side)) if (c.isHidden() && !Game.reply(me.seen(c))) { ph = c; break; }
    Card real = me.seen(ph);
    int k = me.hiddenK(ph);
    String[] o = dl.open(k, d.side);
    Card wrong = real == Card.PROBE_CENTER ? Card.ADVANCE_CENTER : Card.PROBE_CENTER;
    Action bad = new Action(Action.Type.PLAY_CARD, wrong.name()).withReveal(HiddenHands.revealText(k, wrong.name(), o[1]));
    String before = state(them);
    boolean refused = false; try { them.applyRecorded(bad); } catch (IllegalArgumentException e) { refused = !(e instanceof HiddenHands.Need); }
    check(refused && state(them).equals(before), "a card played that was not the one dealt is refused");
    Action peek = new Action(Action.Type.PLAY_CARD, real.name());
    refused = false; try { them.applyRecorded(peek); } catch (IllegalArgumentException e) { refused = true; }
    check(refused && state(them).equals(before), "a card played without showing it is refused");
    Action extra = new Action(Action.Type.NOTE, "READY", d.side.name(), "O"); extra.withDeal(dl.deal(d.side, 1, me.hiddenPlace(), Fair.actionHash(extra.core()), "1-2", ""));
    refused = false; try { them.applyRecorded(extra); } catch (IllegalArgumentException e) { refused = true; }
    check(refused && state(them).equals(before), "a deal the action does not use is refused");
  }

  /** What a changed module could try (independent review of 27 Dec 2026): each is refused by the other computer, or shows. */
  static void attacks(String t) {
    String gid = "00000000feedbeef"; Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION, HiddenHands.PROOF));
    Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), 11);
    Game A = new Game(Scenario.parse(t), new Random(1)), B = new Game(Scenario.parse(t), new Random(2));
    A.hiddenView(k -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView(k -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
    play(A, B, dl, Game.startAction(opts));
    Random r = new Random(4); int draws = 0, peeks = 0;
    for (int i = 0; i < 1500 && draws < 3 && A.phase() != Game.Phase.OVER; i++) {
      Decision d = A.decision(); if (d == null) break;
      Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
      String place = me.hiddenPlace(); List<String> before = me.encodedHistory();
      if (peeks < 3 && d.kind == Decision.Kind.PLAY_CARD) {   // finding 1: the opponent's card, got from the service, slipped into an action
        int k = -1; for (Map.Entry<Card, Integer> e : me.hh.live.entrySet()) if (me.hh.owner.get(e.getValue()) != d.side) k = e.getValue();
        String[] c = dl.dealt.get(k); peeks++;
        for (Action a : new Action[] { new Action(Action.Type.NOTE, "READY", d.side.name(), "O"), new Action(Action.Type.NOTE, "READY", d.side.other().name(), "O") }) {
          a.withReveal(HiddenHands.revealText(k, c[0], c[1])); String was = state(them); String why = null;
          try { them.applyRecorded(Action.decode(a.encode())); } catch (IllegalArgumentException e) { why = String.valueOf(e.getMessage()); }
          check(why != null && why.contains("no rule takes") && state(them).equals(was), "the opponent's card shown without a rule is refused: " + why);
        }
      }
      Action a = choose(me, d, r), sent; if (a == null) break;
      try { sent = play(me, them, dl, a); } catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; continue; }
      check(!me.hiddenPlace().equals(place) == (sent.type != Action.Type.NOTE), "every action but a note moves the place on");
      if (sent.hiddenDeals().size() != 1) continue;
      draws++;
      String[] f = sent.hiddenDeals().get(0).split("!", 4); int n = Integer.parseInt(f[0]); List<Hands.Slot> sl = Hands.unwire(f[2]); String hash = Fair.actionHash(sent.core());
      Game at = Game.replay(Scenario.parse(t), before); String used = Hands.numberText(at.hh.used), back = Hands.numberText(at.hh.back);
      Map<String, String> bad = new LinkedHashMap<>();
      bad.put("asked for one action early", dl.signed(n, f[1], placeAt(t, before.subList(0, before.size() - 1)), hash, sl, used, back));
      bad.put("asked for at the opening", dl.signed(n, f[1], Hands.OPENING, hash, sl, used, back));
      bad.put("from another deck (a deal left out)", dl.signed(n, f[1], place, hash, sl, "1", back));
      bad.put("from another deck (a card back)", dl.signed(n, f[1], place, hash, sl, used, "1"));
      bad.put("for another action", dl.signed(n, f[1], place, Fair.actionHash("OTHER"), sl, used, back));
      bad.put("signed the old way", HiddenHands.dealText(n, f[1], sl, sign(Hands.dealMessage(Fair.SERVICE_MODULE, gid, n, hash, f[1], sl))));
      for (Map.Entry<String, String> e : bad.entrySet()) {
        Game g = Game.replay(Scenario.parse(t), before); String why = null;
        try { g.applyRecorded(swapDeal(sent, e.getValue())); } catch (IllegalArgumentException x) { why = x.getMessage(); }
        check(why != null && why.contains("does not check out"), "a deal " + e.getKey() + " is refused: " + why);
      }
      Game g = Game.replay(Scenario.parse(t), before); int logs = g.log().size();   // two peeks first, then the real draw: accepted, and both players are told
      g.applyRecorded(swapDeal(sent, dl.signed(n + 2, f[1], place, hash, sl, used, back)));
      boolean told = false; for (int j = logs; j < g.logMsgs.size(); j++) if ("log.handsUnused".equals(g.logMsgs.get(j).key) && "2".equals(String.valueOf(g.logMsgs.get(j).args[0]))) told = true;
      check(told, "draws asked for and not used are told");
      // the other player acted while this one's draw was asked for: asked again
      Action w = Action.decode(sent.encode()); w.askedAt = Hands.OPENING; HiddenHands.askAgain(at, w); check(w.hiddenDeals().isEmpty(), "a deal for another place is dropped and asked for again");
      w = Action.decode(sent.encode()); w.askedAt = place; HiddenHands.askAgain(at, w); check(w.hiddenDeals().size() == 1, "a deal for this place is kept");
    }
    check(draws == 3 && peeks > 0, "the attacks were tried (" + draws + " draws, " + peeks + " peeks)");
  }
  static String placeAt(String t, List<String> h) { return Game.replay(Scenario.parse(t), h).hiddenPlace(); }
  static Action swapDeal(Action a, String deal) { String d = a.hiddenDeals().get(0); return Action.decode(a.encode().replace(d, deal)); }

  /** Without the option nothing changes: no stand-in, the usual deal. */
  static void plain(String t) {
    Game g = new Game(Scenario.parse(t), new Random(5)); g.start();
    RandomPlayer rp = new RandomPlayer(new Random(5));
    for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER; i++) { try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { } }
    boolean any = false; for (Side s : Side.values()) for (Card c : g.hand(s)) if (c.isHidden()) any = true;
    check(!g.hiddenHands() && !any, "a game without the option has no stand-in");
  }
}
