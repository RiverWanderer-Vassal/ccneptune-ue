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

  public Action(Type t, String... a) { type = t; args = new ArrayList<>(Arrays.asList(a)); rolls = new ArrayList<>(); }
  private Action(Type t, List<String> a, List<Integer> r) { type = t; args = a; rolls = r; }

  public String arg(int i) { return i < args.size() ? args.get(i) : null; }
  public int intArg(int i) { return Integer.parseInt(args.get(i)); }

  public String encode() { return ccue.engine.Wire.encode(type.name(), args, rolls, seed, prov, proof); }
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
    ccue.engine.Wire.Parts w = ccue.engine.Wire.decode(s);
    Action x = new Action(Type.valueOf(w.type), w.args, w.rolls);
    if (w.seed != null) x.withSeed(w.prov, w.seed, w.proof);
    return x;
  }
  /** A copy without recorded randomness (for re-validation). */
  public Action fresh() { return new Action(type, new ArrayList<>(args), new ArrayList<>()); }   // (no seed either)
  @Override public String toString() { return encode(); }
}
