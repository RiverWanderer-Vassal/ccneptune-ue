// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Fair;

import java.util.*;

/**
 * One player input. Encoded as {@code TYPE|arg|arg...|~r1,r2,...} where the optional {@code ~} part carries the
 * random numbers (dice faces, card draws) the originating client generated, so every client and every replay
 * reaches the same state. Games started from 0.1.20 carry a seed instead ({@code |~S<prov>:<seed>[:<proof>]}): every
 * random number of the action is drawn from it, and its provenance says who made it (L: this client alone, P: both
 * players' clients together, S: the dice service), so a roll can be shown as secured or not.
 */
public final class Action {
  public enum Type {
    PLAY_CARD, ORDER, UNORDER, ORDER_SECTION, ORDERS_DONE,
    MOVE, MOVES_DONE,
    /** Neptune: RAM|ship|from hex|target hex; DIEKPLUS|ship|approach hex|enemy hex (NEP.R.RAM, NEP.R.DIEK). */
    RAM, DIEKPLUS,
    ATTACK, COMBAT_DONE,
    RESPOND, IGNORE_FLAGS, RETREAT, LEADER_RETREAT, ADVANCE, DECLINE, BONUS_ATTACK,
    CHOOSE_CARD, SELECT_PIECE, SELECT_HEX,
    ROLL, ALLOT,
    /** A table note, not a game step: NOTE|READY|side|seat (a Field General has finished), NOTE|SEAT|side|player|own position|position taken (hot seat; the same twice: back in his own seat). */
    NOTE,
    OVERRIDE, CONCEDE
  }

  public final Type type;
  public final List<String> args;
  final List<Integer> rolls;        // recorded randomness
  int rollCursor;
  /** The action's random seed (hex), its provenance (L, P, S) and proof (P: the requester's value, the responder's chain link, its commitment). */
  String seed, proof; char prov;
  /** This application drew random numbers (from the seed). */
  boolean drew;
  private ccue.engine.Draws draws;
  /** Hidden hands (HiddenHands): the service's deals made for this action ("d!seat!slots!sig"), the hidden cards it
   *  reveals ("k!card!salt") and the played cards it gave back to the service's deck for a reshuffle ("k,k,..."). Carried
   *  after the seed as {@code |~HD..}, {@code |~HR..} and {@code |~HB..}; not part of core(), which the deals are bound to
   *  (as CCN UE). */
  final List<String> hdeals = new ArrayList<>(), hreveals = new ArrayList<>(); String hback;
  /** Not sent: the place in the game the parts above were asked for (HiddenHands.askAgain). */
  transient String askedAt;

  public Action(Type t, String... a) { type = t; args = new ArrayList<>(Arrays.asList(a)); rolls = new ArrayList<>(); }
  private Action(Type t, List<String> a, List<Integer> r) { type = t; args = a; rolls = r; }

  public String arg(int i) { return i < args.size() ? args.get(i) : null; }
  public int intArg(int i) { return Integer.parseInt(args.get(i)); }

  public String encode() {
    String w = ccue.engine.Wire.encode(type.name(), args, rolls, seed, prov, proof);
    if (hdeals.isEmpty() && hreveals.isEmpty() && hback == null) return w;
    StringBuilder b = new StringBuilder(w);
    for (String d : hdeals) b.append("|~HD").append(d);
    for (String r : hreveals) b.append("|~HR").append(r);
    if (hback != null) b.append("|~HB").append(hback);
    return b.toString();
  }
  /** Hidden hands: this action carries deals, reveals or cards given back. */
  public boolean hiddenParts() { return !hdeals.isEmpty() || !hreveals.isEmpty() || hback != null; }
  public List<String> hiddenDeals() { return Collections.unmodifiableList(hdeals); }
  public List<String> hiddenReveals() { return Collections.unmodifiableList(hreveals); }
  public String hiddenBack() { return hback; }
  /** Adds a deal the service made for this action (HiddenHands.dealText). */
  public Action withDeal(String d) { hdeals.add(d); return this; }
  /** Adds a revealed hidden card (HiddenHands.revealText). */
  public Action withReveal(String r) { if (!hreveals.contains(r)) hreveals.add(r); return this; }
  /** Records the cards given back to the service's deck (their k, comma-separated). */
  public Action withBack(String ks) { hback = ks; return this; }
  /** The action itself, without its randomness (what a secure seed is bound to). */
  public String core() { return ccue.engine.Wire.core(type.name(), args); }
  public String seed() { return seed; }
  public char provenance() { return prov; }
  public String proof() { return proof; }
  /** Attach a seed made outside the engine (both clients together, or the service). */
  public Action withSeed(char prov, String seed, String proof) { this.prov = prov; this.seed = seed; this.proof = proof; draws = null; return this; }
  /** The dice service's number for this action (its proof is "n:signature"), or 0. */
  public int serviceN() { return ccue.engine.Wire.serviceN(prov, proof); }
  /** Secured: made by both clients together or by the service (and checked when applied). */
  public boolean secured() { return seed != null && (prov == 'P' || prov == 'S'); }

  void resetDraws() { rollCursor = 0; draws = null; drew = false; }
  /** The next random number below n from the seed (core's Draws: SHA-256 in counter mode, without bias). */
  int next(int n) { if (draws == null) draws = new ccue.engine.Draws(seed); return draws.next(n); }
  public static Action decode(String s) {
    List<String> hd = new ArrayList<>(), hr = new ArrayList<>(); String hb = null;
    int at = s.indexOf("|~H");
    if (at >= 0) {   // hidden hands' parts come last
      for (String q : s.substring(at + 1).split("\\|")) {
        if (q.startsWith("~HD")) hd.add(q.substring(3)); else if (q.startsWith("~HR")) hr.add(q.substring(3)); else if (q.startsWith("~HB")) hb = q.substring(3);
        else throw new IllegalArgumentException("bad action: " + s);
      }
      s = s.substring(0, at);
    }
    ccue.engine.Wire.Parts w = ccue.engine.Wire.decode(s);
    Action x = new Action(Type.valueOf(w.type), w.args, w.rolls);
    if (w.seed != null) x.withSeed(w.prov, w.seed, w.proof);
    x.hdeals.addAll(hd); x.hreveals.addAll(hr); x.hback = hb;
    return x;
  }
  /** A copy without recorded randomness (for re-validation). */
  public Action fresh() { return new Action(type, new ArrayList<>(args), new ArrayList<>()); }   // (no seed either)
  @Override public String toString() { return encode(); }
}
