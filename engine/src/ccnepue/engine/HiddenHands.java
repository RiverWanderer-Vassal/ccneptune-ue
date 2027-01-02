// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Hidden hands (cc-ue-core docs/fair-play.md rule 13; design agreed by Mark 22 Nov 2026; ported from CCN UE's
 * HiddenHands, ccnapoleonics-ue PR 262, 27 Dec 2026). The fair play service is the dealer: it keeps the Command deck and
 * sends each card it deals locked to the seat that owns it. Every computer's game is the same public view: a card nobody
 * has shown is held as a stand-in ({@link Card#isHidden()}, H01..H65), bound here to the service's card number k and its
 * fingerprint. Only the owner's computer knows what it is ({@link #opener}); the rules decide everything on public
 * information.
 *
 * <p>Each action carries what the service did for it (Action: {@code |~HD} deals, {@code |~HR} reveals, {@code |~HB}
 * cards given back), so every computer and every replay reaches the same state. A fresh action that needs one of these
 * is refused with a {@link Need} naming it: the module asks the service, adds it to the action and applies it again (the
 * game restores itself after a refused action, as always).
 * <ul>
 * <li>A draw needs a deal for that side ({@link NeedDeal}); the action records the deal and every computer checks the
 *     service's signature. What is signed names the place in the game ({@link #place}), the deals used so far and the
 *     cards given back, so a deal asked for early or anywhere else is refused, and one asked for and not used leaves a gap
 *     in the numbers that both players are told of (review of 27 Dec 2026; as CCN UE). A game started by 0.0.13 or before
 *     (no {@link #PROOF}) goes on with its deals signed as they were.</li>
 * <li>A card that leaves its owner's hand must be shown ({@link NeedReveal}): played or discarded by its owner (who
 *     reveals it), or taken at random by a rule (the service reveals it, logged on its audit page). Every computer checks
 *     the card against its fingerprint before the rules run.</li>
 * <li>A card shown in the same action that deals it is drawn face up: Neptune's Swell and Squall, played at once when
 *     drawn (NEP.Q18).</li>
 * <li>A reshuffle needs the played cards given back to the service's deck ({@link NeedBack}).</li>
 * </ul>
 * Neptune's only private place is the hand (no Scout draw, no square track). Off in bot, solo, hot-seat and offline
 * games and in Epic ({@link #supported}). Older games never carry the option and replay as they were.
 */
public final class HiddenHands {
  /** The start option. */
  public static final String OPTION = "HIDDEN_HANDS";
  /** The start option of games whose deals are signed with their place in the game (from 0.0.14). */
  public static final String PROOF = "HANDS_PROOF";
  /** The start option of a game whose cards are tied to the dice as well (Mark, 31 Dec 2026; core v0.213.0): each deal
   *  depends on the number of the last service roll the game has used, so a card asked for before a turn's dice is not the
   *  card the game draws. Games without it go on as they were. */
  public static final String ROLLS = "HANDS_ROLLS";
  /** The number of the last service roll used (0: none yet), or -1 in a game not tied to the dice. */
  int rolls = -1;
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  final String module, gameId; final boolean proof;
  /** Each stand-in held now and the card number k it stands for. */
  final EnumMap<Card, Integer> live = new EnumMap<>(Card.class);
  /** Every card dealt: its slot (fingerprint and the locked copy), its seat, and once shown its card and salt. */
  final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
  final TreeMap<Integer, Side> owner = new TreeMap<>();
  final TreeMap<Integer, String[]> shown = new TreeMap<>();
  /** Shown cards given back to the service's deck (a reshuffle). */
  final TreeSet<Integer> back = new TreeSet<>();
  /** The highest deal number applied. */
  int lastDeal;
  /** The deals used, by number. */
  final TreeSet<Integer> used = new TreeSet<>();
  /** Where the game is: the sum of the actions so far ({@link Hands#nextPlace}), but notes, which either player may record
   *  at any moment. Zeros until the opening deal is made. */
  String place = Hands.OPENING;
  /** An action recorded: the game is at its next place. */
  void moved(Action a) {
    if (a.type == Action.Type.NOTE) return;
    place = Hands.nextPlace(place, a.core() + "|" + (a.seed == null ? "" : a.seed));
    if (rolls >= 0) rolls = Math.max(rolls, a.serviceN());
  }
  /** Deals asked of the service and used by no action, found by the action being applied (both players are told). */
  int unusedNow;
  /** The deals the service has numbered so far that this game never used. */
  int unused() { return lastDeal - used.size(); }

  /** This computer's own cards (and every card once the game is published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> opener;
  /** The side this computer plays (its hand is shown as the cards they are), or null. Not state. */
  transient Side viewer;
  /** The game is over and published: every view shows the cards as they are. Not state. */
  transient boolean omniscient;

  // the action being applied
  private transient Deque<Object[]> pending;   // {d, Side, List<Slot>, int[] next, action hash, signature}
  private transient String backNow;
  /** This action's reveals of cards it deals itself (drawn face up): k to {card, salt}. */
  private transient Map<Integer, String[]> faceUp;

  /** Cards of the other side this action shows, and how many of each that side held as it began: a rule must take them. */
  private transient Map<Side, List<Card>> others; private transient Map<Card, Integer> heldBefore;

  HiddenHands(String module, String gameId, boolean proof) { this.module = module; this.gameId = gameId; this.proof = proof; }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId, proof);
    h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal; h.used.addAll(used); h.place = place; h.rolls = rolls; h.published = published;
    h.opener = opener; h.viewer = viewer; h.omniscient = omniscient;
    return h;
  }
  /** Takes the transient parts (this computer's key, side) from the game's previous state (a restore). */
  void keep(HiddenHands old) { if (old != null) { opener = old.opener; viewer = old.viewer; omniscient = old.omniscient; } }

  /** Whether hidden hands can be used in this game (start options set): two Command hands, no solo system, no Epic. */
  public static boolean supported(Game g) { return g.solo == null && g.epic == null && !g.board.isEpic(); }

  /** The Command deck a game deals from (card names, as the service registers it). */
  public static List<String> deckOf(Scenario sc, Set<String> startOptions) {
    List<String> l = new ArrayList<>();
    for (Card c : Card.values()) for (int i = 0; i < c.count; i++) l.add(c.name());
    return l;
  }
  /** The seat name a side's cards are dealt to. */
  static String seat(Side s) { return s.name(); }
  String context(int k, Side s) { return Hands.context(module, gameId, k, seat(s)); }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied. */
  public abstract static class Need extends IllegalArgumentException { Need(String m) { super(m); } }
  /** count cards dealt to side. */
  public static final class NeedDeal extends Need { public final Side side; public final int count;
    /** Where the deal is made, the deals used before it and the cards given back: the service signs them. */
    public final String place, used, back; /** The last roll used, or -1 ({@link #ROLLS}). */ public final int rolls;
    NeedDeal(Side s, int n, String place, String used, String back, int rolls) { super("hidden hands: a deal of " + n + " to " + s + " is needed"); side = s; count = n; this.place = place; this.used = used; this.back = back; this.rolls = rolls; } }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<Side> owners; public final String reason;
    NeedReveal(List<Integer> ks, List<Side> owners, String reason) { super("hidden hands: cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}. */
  public static final class NeedBack extends Need { public final List<String[]> cards;
    NeedBack(List<String[]> c) { super("hidden hands: " + c.size() + " cards must go back to the deck"); cards = c; } }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every held card it reveals into the card it is. */
  void begin(Game g, Action a) {
    others = new EnumMap<>(Side.class); heldBefore = new HashMap<>(); unusedNow = 0;
    Side actor = a.type == Action.Type.NOTE || a.type == Action.Type.OVERRIDE || g.decision == null ? null : g.decision.side;   // (a note or a change of the rules names any side: no card is shown on its word)
    pending = new ArrayDeque<>(); backNow = a.hback; faceUp = new HashMap<>();
    String hash = Fair.actionHash(a.core());
    int d0 = lastDeal; Set<Integer> dealtNow = new HashSet<>();
    for (String t : a.hdeals) {
      String[] f = t.split("!", 4);
      if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
      int d = Integer.parseInt(f[0]); Side s = Side.valueOf(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
      if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
      for (Hands.Slot x : sl) { if (slots.containsKey(x.k) || !dealtNow.add(x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice"); }
      if (verify && !proof && !Hands.dealSigned(module, gameId, d, hash, seat(s), sl, f[3])) throw new IllegalArgumentException("hidden hands: deal " + d + " does not check out");
      d0 = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3] });   // (with proof its signature is checked as it is drawn: draw)
    }
    for (String t : a.hreveals) {
      String[] f = t.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad reveal");
      int k = Integer.parseInt(f[0]); Card c = Card.valueOf(f[1]);
      if (c.isHidden()) throw new IllegalArgumentException("hidden hands: card " + k + " is not a card");
      if (dealtNow.contains(k)) { faceUp.put(k, new String[] { f[1], f[2] }); continue; }   // dealt by this action: drawn face up
      Card ph = standIn(k);
      if (ph == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
      if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
      g.swapCard(ph, c);
      if (owner.get(k) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
    }
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue()) heldBefore.put(c, Collections.frequency(g.hands.get(e.getKey()), c));
  }
  /** The stand-in held for card k, or null. */
  Card standIn(int k) { for (Map.Entry<Card, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

  /** A card drawn for side s: the next card of this action's deal to s (its stand-in, or the card itself when the action
   *  shows it as it is drawn). */
  Card draw(Game g, Side s, int want) {
    if (s == null) throw new IllegalStateException("hidden hands: a draw without its seat");
    Object[] d = pending.peek();
    if (d == null || d[1] != s) throw new NeedDeal(s, Math.max(1, want), place, Hands.numberText(used), Hands.numberText(back), rolls);
    @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
    if (next[0] == 0 && proof) {   // the deal was made here in the game, from this deck, for this action
      if (verify && !Hands.dealSigned(module, gameId, (Integer) d[0], place, (String) d[4], seat(s), sl, Hands.numberText(used), Hands.numberText(back), rolls, (String) d[5]))
        throw new IllegalArgumentException("hidden hands: deal " + d[0] + " does not check out");
      unusedNow += (Integer) d[0] - lastDeal - 1;
    }
    Hands.Slot x = sl.get(next[0]++);
    if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; used.add(lastDeal); }
    slots.put(x.k, x); owner.put(x.k, s);
    String[] up = faceUp.remove(x.k);
    if (up != null) {   // shown as it is drawn (Swell, Squall)
      if (!x.fp.equals(Hands.fingerprint(context(x.k, s), up[0], up[1]))) throw new IllegalArgumentException("hidden hands: card " + x.k + " does not match what was dealt");
      shown.put(x.k, up);
      return Card.valueOf(up[0]);
    }
    for (Card c : Card.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, x.k); return c; }
    throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
  }

  /** The discards go back into the deck: the service must have them back first. */
  void reshuffle(Game g) {
    // a card discarded by this same step is still face down here: shown first, or the cards given back would change once it is (31 Dec 2026)
    List<Integer> down = new ArrayList<>(); List<Side> whose = new ArrayList<>();
    for (Card c : g.discard) if (c.isHidden() && live.containsKey(c)) { down.add(live.get(c)); whose.add(owner.get(live.get(c))); }
    if (!down.isEmpty()) throw new NeedReveal(down, whose, "a card leaves the hand");
    List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>();
    for (Card c : g.discard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
      if (!back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name()) && !live.containsValue(e.getKey()) && !inHand(g, e.getKey(), c)) {
        used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
    if (give.isEmpty()) return;
    StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
    if (!ks.toString().equals(backNow)) throw new NeedBack(give);
    for (String[] x : give) back.add(Integer.parseInt(x[0]));
    backNow = null;
  }
  /** Shown card k is still one of the copies of c held in a hand (shown there, not yet played). */
  private boolean inHand(Game g, int k, Card c) {
    Side s = owner.get(k); if (s == null || !g.hands.get(s).contains(c)) return false;
    int held = Collections.frequency(g.hands.get(s), c), later = 0;   // the hand's copies are the latest shown copies of c owned by s
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet()) if (owner.get(e.getKey()) == s && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey())) { if (e.getKey() == k) return later < held; later++; }
    return false;
  }

  /** After the rules: every deal used, and every hidden card still in its owner's hand. */
  void end(Game g) {
    if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
    if (!faceUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a card shown that was not drawn");
    if (backNow != null) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue())
      if (heldBefore.get(c) - Collections.frequency(g.hands.get(e.getKey()), c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a card of the other side shown that no rule takes");
    List<Integer> ks = new ArrayList<>(); List<Side> who = new ArrayList<>();
    for (Map.Entry<Card, Integer> e : live.entrySet()) {
      Side s = owner.get(e.getValue());
      if (!g.hands.get(s).contains(e.getKey())) { ks.add(e.getValue()); who.add(s); }
    }
    if (!ks.isEmpty()) throw new NeedReveal(ks, who, "a card leaves the hand");
    pending = null; faceUp = null;
  }

  // ---------------------------------------------------------------- the game over: every card published

  /** The table note that records every card once the service has published them (the game is over):
   *  "NOTE|HANDS|side|k!card!salt;..". Saves and logs then carry every card, so replays, films and reports show them
   *  without the service (as CCN UE, PR 264). */
  public static final String PUBLISH = "HANDS";
  /** The publish note's text: every card dealt. cards: k to {card, salt}. */
  public static String publishText(Map<Integer, String[]> cards) {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, String[]> c : new TreeMap<>(cards).entrySet()) {
      if (b.length() > 0) b.append(';');
      b.append(revealText(c.getKey(), c.getValue()[0], c.getValue()[1]));
    }
    return b.toString();
  }
  static Map<Integer, String[]> parsePublish(String text) {
    Map<Integer, String[]> m = new HashMap<>();
    if (text == null || text.isEmpty()) return m;
    for (String e : text.split(";")) {
      String[] f = e.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad published card");
      m.put(Integer.parseInt(f[0]), new String[] { f[1], f[2] });
    }
    return m;
  }
  /** Every card in a recorded history's publish note, as an opener (null if it has none): replays then show them all. */
  static IntFunction<String[]> publishedIn(List<String> encoded) {
    Map<Integer, String[]> all = null;
    for (String e : encoded) if (e.startsWith("NOTE|" + PUBLISH + "|")) all = parsePublish(Action.decode(e).arg(2));
    if (all == null) return null;
    final Map<Integer, String[]> m = all;
    return m::get;
  }
  /** Applies a publish note: each card still hidden is checked against what was dealt and turned into the card it is. */
  void publish(Game g, String text) {
    Map<Integer, String[]> m = parsePublish(text);
    for (Map.Entry<Card, Integer> e : new ArrayList<>(live.entrySet())) {
      int k = e.getValue(); String[] c = m.get(k);
      if (c == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not among the published cards");
      Card real;
      try { real = Card.valueOf(c[0]); } catch (IllegalArgumentException x) { throw new IllegalArgumentException("hidden hands: card " + k + " is not a card"); }
      if (real.isHidden() || !slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), c[0], c[1]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(e.getKey()); shown.put(k, c); g.swapCard(e.getKey(), real);
    }
    published = true;
  }
  /** The cards have been published into the game (state). */
  boolean published;

  // ---------------------------------------------------------------- this computer's fresh actions

  /** The game went on after this action asked the service for something: its deals are for another place now, so they are
   *  dropped and asked for again (with the cards shown as they were dealt). */
  static void askAgain(Game g, Action a) {
    String now = g.hh == null ? Hands.OPENING : g.hh.place;
    if (a.askedAt != null && !a.askedAt.equals(now)) {
      Set<String> dealt = new HashSet<>(); for (String d : a.hdeals) for (Hands.Slot x : Hands.unwire(d.split("!", 4)[2])) dealt.add(String.valueOf(x.k));
      a.hreveals.removeIf(x -> dealt.contains(x.substring(0, x.indexOf('!')))); a.hdeals.clear(); a.hback = null;
    }
    a.askedAt = now;
  }
  /** Readies a fresh action of this computer's player: the hidden card it names (a card played, chosen or used to react)
   *  is revealed from this computer's own cards. */
  public static Action prepare(Game g, Action a) {
    HiddenHands h = g.hh;
    if (h != null && h.proof) askAgain(g, a);
    if (h == null || h.opener == null || h.viewer == null) return a;
    Decision d = g.decision;
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
      else if (a.type == Action.Type.RESPOND) named = cardOfResponse(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    Side me = h.viewer;
    if (g.hands.get(me).contains(named)) return a;   // shown already
    for (Card c : g.hands.get(me)) if (c.isHidden() && h.seen(c) == named) {
      int k = h.live.get(c); String[] o = h.opener.apply(k);
      a.withReveal(revealText(k, o[0], o[1])); return a;
    }
    return a;
  }
  /** The card a reaction plays (Neptune: ARCHERS and RRAMS name their cards), or null. */
  static Card cardOfResponse(String r) {
    if ("ARCHERS".equals(r)) return Card.ARCHERS;
    if ("RRAMS".equals(r)) return Card.REINFORCED_RAMS;
    return null;
  }
  /** Adds to the action the reveals of this computer's own cards among those needed; true when no other is needed. */
  public static boolean revealOwn(Game g, Action a, NeedReveal n) {
    HiddenHands h = g.hh; boolean all = true;
    for (int k : n.ks) {
      String[] o = h == null || h.opener == null ? null : h.opener.apply(k);
      if (o != null && h.slots.containsKey(k) && h.slots.get(k).fp.equals(Hands.fingerprint(h.context(k, h.owner.get(k)), o[0], o[1]))) a.withReveal(revealText(k, o[0], o[1]));
      else all = false;
    }
    return all;
  }

  // ---------------------------------------------------------------- views

  /** The card a stand-in is, as this computer knows it (its own cards; every card once published), else the stand-in. */
  Card seen(Card c) {
    if (c == null || !c.isHidden() || opener == null) return c;
    Integer k = live.get(c); if (k == null) return c;
    if (!omniscient && viewer != owner.get(k) && viewer != null) return c;
    String[] o = opener.apply(k);
    return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Card.valueOf(o[0]) : c;
  }
  List<Card> seen(List<Card> l) {
    boolean any = false; for (Card c : l) if (c.isHidden()) { any = true; break; }
    if (!any) return l;
    List<Card> out = new ArrayList<>(l.size()); for (Card c : l) out.add(seen(c)); return out;
  }
  int kOf(Card ph) { Integer k = live.get(ph); return k == null ? -1 : k; }
  List<Hands.Slot> held(Side s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (owner.get(k) == s) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return live + "|" + shown.keySet() + "|" + back + "|" + lastDeal + (proof ? "|" + Hands.numberText(used) + "@" + place : "") + (published ? "|published" : ""); }
}
