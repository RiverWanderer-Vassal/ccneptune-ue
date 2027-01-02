// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Side;
import ccnepue.engine.Board.Flank;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * The AI opponent, first level, for CCA (cc-ue-core {@code docs/ai-opponent.md}; built on core's {@code ccue.ai.Bot}
 * seam, like CCN's HeuristicBot). A heuristic player for the standard two-player game that answers every decision:
 * <ul>
 * <li>cards by what they could order (units in the named sections, troop types, a leader's group, the tactic's
 *     effect), each unit judged by the expected hits it could make this turn;</li>
 * <li>orders to the units with the most potential; moves weighing the best attack from a hex against what the
 *     enemy could put on it, support from friends, and ground gained;</li>
 * <li>battles by expected hits and the chance of a banner, less the battle back; Close Combat against a unit that may
 *     evade is worth less;</li>
 * <li>the defender's choices: First Strike when its battle back would hurt, evasion when the attack would cost more
 *     than evading; flags ignored, retreats and evasions toward safety and friends, leaders onto friendly units,
 *     Momentum Advances and bonus Close Combats when they gain.</li>
 * </ul>
 * Expected hits come from the engine's own dice count ({@code Combat.Strike.dice}) and the die's faces (rule book:
 * the target's colour, swords in Close Combat for units that hit on them, leader helmets with a leader beside),
 * never re-derived. It sees only its own hand. Epic, the solo card systems and anything else it has no rule for get a
 * random legal answer, with an empty {@link #reason()} (the harness counts those).
 */
public final class HeuristicBot implements ccue.ai.Bot<Game, Action> {
  static double w(String k, double d) { String v = System.getProperty("ai." + k); return v == null ? d : Double.parseDouble(v); }
  static final double W_DANGER = w("danger", 0.6), W_SUPPORT = w("support", 0.15), W_CLOSER = w("closer", 0.08), W_BANNER = w("banner", 2.5),
    W_BACK = w("back", 0.9), MIN_ATTACK = w("minAttack", -0.3),
    W_URGE = w("urge", 0.03), URGE_FROM = w("urgeFrom", 8);
  /** Ships far from the enemy close in (Neptune 0.0.105, first turns: ships ordered and none moved, Arginusae games 1a088b,
   *  889375, ad2642). The pull toward the enemy stopped at 8 hexes, and Neptune's fleets start 9 or more apart, so no move
   *  gained anything, while leaving the line cost its support. Now the pull runs to {@code ai.farCap} hexes (16) and support
   *  counts only within {@code ai.supportReach} hexes of an enemy (5), where it matters. {@code ai.farPull=0} is the old way. */
  static final double FAR_CAP = w("farCap", 16), SUPPORT_REACH = w("supportReach", 5);
  public boolean farPull = !"0".equals(System.getProperty("ai.farPull", "1"));

  private String reason = "";
  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    reason = "";
    try {
      Action a = decide(g, r);
      if (a != null) return a;
    } catch (RuntimeException e) { /* a rule it does not know: random below */ }
    reason = "";
    return new RandomPlayer(r).choose(g);
  }

  private Action decide(Game g, Random r) {
    Decision d = g.decision(); if (d == null) return null;
    if (g.epic != null || g.solo != null) return null;   // first level: the standard game only
    switch (d.kind) {
      case PLAY_CARD: return playCard(g, d);
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case RESPOND: if (d.options.size() == 1 && (d.options.contains("READY") || d.options.contains("SEEN"))) return new Action(Action.Type.RESPOND, d.options.get(0)); return respond(g, d);   // Confirmed rolls: the bot goes on at once
      case IGNORE_FLAGS: reason = "ignores " + d.max + " flag(s)"; return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
      case RETREAT: case EVADE: return retreat(g, d);
      case LEADER_RETREAT: return leaderRetreat(g, d);
      case ADVANCE: return advance(g, d);
      case BONUS_ATTACK: return bonus(g, d);
      case LEADER_CHECK: reason = "rolls the leader check"; return new Action(Action.Type.ROLL);
      case END_TURN: reason = "ends the turn"; return new Action(Action.Type.DECLINE);
      case SELECT_PIECE: return selectPiece(g, d);
      case PLACE_LEADER: return placeLeader(g, d);
      case CHAMPION_BLOCK: return champion(g, d);
      default: return null;
    }
  }

  // ================================================================ dice and hits

  /** The engine's dice for a strike by {@code a} standing on {@code from} (moved there if it is not its hex) at {@code d}. */
  static int dice(Game g, Piece a, Hex from, Piece d, Combat.Strike.Type type) {
    Hex ah = a.hex; int am = a.moved;
    try {
      if (!from.equals(ah)) { a.hex = from; a.moved = Math.max(1, am + Board.distance(ah, from)); }
      return Math.max(0, new Combat.Strike(new Combat.Seq(), a, d, type).dice(g, a, d));
    } finally { a.hex = ah; a.moved = am; }
  }
  /** Chance one die hits {@code d}: its colour; swords in Close Combat (less what it ignores); helmets with a leader by. */
  static double hitP(Game g, Piece a, Piece d, boolean close) {
    if (d.isLeader()) return 1 / 6.0;
    double p = 1 / 6.0;
    if (close && a.kind.swordHits()) { int ig = d.kind.ignoresSwords(); p += ig >= 99 ? 0 : ig > 0 ? 1 / 12.0 : 1 / 6.0; }
    if (close && helmets(g, a)) p += 1 / 6.0;
    return p;
  }
  static boolean helmets(Game g, Piece a) {
    if (a.leaderHitsAlways()) return true;
    if (a.kind.elephant() || a.hex == null) return false;
    if (g.attachedLeader(a) != null) return true;
    for (Hex n : g.board.neighbours(a.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == a.side) return true; }
    return false;
  }
  /** Chance of at least k hits from n dice of probability p each. */
  static double atLeast(int n, double p, int k) {
    if (k <= 0) return 1; if (k > n) return 0;
    double t = 0;
    for (int i = k; i <= n; i++) t += choose(n, i) * Math.pow(p, i) * Math.pow(1 - p, n - i);
    return t;
  }
  static double choose(int n, int k) { double c = 1; for (int i = 1; i <= k; i++) c = c * (n - k + i) / i; return c; }

  /** A strike's worth to the attacker: hits (capped at the blocks), a banner's chance, less the battle back and its banner. */
  static double attackValue(Game g, Piece a, Hex from, Piece d) {
    Hex ah = a.hex; int am = a.moved;
    try {
      if (!from.equals(ah)) { a.hex = from; a.moved = Math.max(1, am + Board.distance(ah, from)); }
      boolean close = Board.distance(from, d.hex) == 1;
      int n = Math.max(0, new Combat.Strike(new Combat.Seq(), a, d, close ? Combat.Strike.Type.CLOSE : Combat.Strike.Type.RANGED).dice(g, a, d));
      if (n == 0) return -0.5;
      double p = hitP(g, a, d, close);
      int blocks = d.isLeader() ? 1 : d.blocks;
      double kill = atLeast(n, p, blocks), hits = Math.min(n * p, blocks);
      double v = (d.isLeader() ? 0 : hits) + W_BANNER * kill + 0.15 * n / 6.0;   // flags push it back
      Piece lead = d.isLeader() ? null : g.attachedLeader(d);
      if (lead != null) v += 0.3 * kill;   // its leader may fall with it
      if (close && !d.isLeader()) {
        if (Combat.canEvade(g, d, a)) v *= 0.55;   // it may evade (fewer hits; the attacker may still advance)
        else {
          int bb = Math.max(0, new Combat.Strike(new Combat.Seq(), d, a, Combat.Strike.Type.BATTLE_BACK).dice(g, d, a));
          double bp = hitP(g, d, a, true), survive = 1 - kill;
          // after the hits it may have fewer blocks, and flags may push it back: battle back about two times in three
          double back = survive * 0.65 * (Math.min(bb * bp, a.blocks) + W_BANNER * atLeast(bb, bp, a.blocks));
          v -= W_BACK * back;
        }
      }
      return v;
    } finally { a.hex = ah; a.moved = am; }
  }

  /** The best strike a unit could make from a hex (Close Combat if an enemy is next to it, else ranged), and at whom. */
  static double bestShot(Game g, Piece p, Hex h, boolean mayBattle, Piece[] at) {
    if (!mayBattle || p.isLeader() || p.kind == null) return 0;
    double best = 0; boolean adj = false;
    for (Hex n : g.board.neighbours(h)) {
      Piece e = Combat.enemyAt(g, n, p.side); if (e == null) continue;
      if (!e.isLeader()) adj = true;
      if (!Combat.closeAllowed(g, p) && p.ordered) continue;
      double v = attackValue(g, p, h, e); if (v > best) { best = v; if (at != null) at[0] = e; }
    }
    if (adj || !p.missile()) return best;
    if (p.ordered && !Combat.rangedAllowed(g, p)) return best;
    Hex ph = p.hex;
    try {
      p.hex = h;
      for (Piece e : g.pieces) {
        if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e))) continue;
        int dist = Board.distance(h, e.hex);
        if (dist < 2 || dist > p.range() || !Combat.los(g, h, e.hex)) continue;
        p.hex = ph; double v = attackValue(g, p, h, e); p.hex = h;
        if (v > best) { best = v; if (at != null) at[0] = e; }
      }
    } finally { p.hex = ph; }
    return best;
  }

  /** What the enemy could put on this unit standing on {@code h} next turn (hits, and banner risk), roughly. */
  static double danger(Game g, Piece p, Hex h) {
    if (p.isLeader()) return 0;
    Hex ph = p.hex; double t = 0;
    try {
      p.hex = h;
      for (Piece e : g.units(p.side.other())) {
        int dist = Board.distance(e.hex, h); double hits;
        if (dist == 1) { int n = dice(g, e, e.hex, p, Combat.Strike.Type.CLOSE); hits = n * hitP(g, e, p, true); t += Math.min(hits, p.blocks) + W_BANNER * atLeast(n, hitP(g, e, p, true), p.blocks); continue; }
        if (e.missile() && dist <= e.range() && Combat.los(g, e.hex, h)) { hits = 2 / 6.0; t += 0.8 * hits; continue; }
        int reach = e.kind.moveBattle + 1;
        if (dist <= reach && !e.kind.warMachine() && e.kind.cc > 0) { hits = e.kind.cc * hitP(g, e, p, true); t += 0.45 * (Math.min(hits, p.blocks) + W_BANNER * atLeast(e.kind.cc, hitP(g, e, p, true), p.blocks)); }
      }
    } finally { p.hex = ph; }
    return 0.5 * t;   // the enemy orders only some of its units
  }
  static int distEnemy(Game g, Hex h, Side s) { int d = 99; for (Piece e : g.units(s.other())) d = Math.min(d, Board.distance(e.hex, h)); return d; }
  static int friends(Game g, Hex h, Side s, Piece self) { int n = 0; for (Hex x : g.board.neighbours(h)) { Piece u = g.unitAt(x); if (u != null && u.side == s && u != self) n++; } return n; }

  /**
   * The pull toward the enemy grows after the opening: tournament players finish in about 9 turns a side, and two
   * cautious bots can otherwise face each other for ever (a 3,000-turn stand-off in 002 Crimissos River).
   */
  static double closer(Game g, Side s) { return W_CLOSER + W_URGE * Math.max(0, g.sideTurns(s) - URGE_FROM); }
  /** A hex's worth to a unit: its best strike less the danger, with support and ground gained. */
  double hexValue(Game g, Piece p, Hex h, boolean mayBattle) {
    int de = distEnemy(g, h, p.side);
    double v = bestShot(g, p, h, mayBattle, null) - W_DANGER * danger(g, p, h);
    if (!farPull || de <= SUPPORT_REACH) v += W_SUPPORT * Math.min(2, friends(g, h, p.side, p));
    if (!(p.missile() && de >= 2 && de <= p.range())) v -= closer(g, p.side) * Math.min(farPull ? FAR_CAP : 8, de);
    if (p.blocks <= 1) v -= 0.3 * Math.max(0, 4 - de);   // a unit near its end keeps away
    return v;
  }

  // ================================================================ cards and orders

  /** A unit's worth to order this turn: the best strike it could reach, or getting a weak unit out of danger. */
  double unitPotential(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || p.kind == null) return 0;
    double here = bestShot(g, p, p.hex, true, null), best = here;
    int move = Math.max(1, p.kind.moveBattle);
    for (Piece e : g.units(p.side.other())) {
      int dist = Board.distance(p.hex, e.hex);
      if (dist >= 2 && dist <= move + 1) {
        double v = 0.75 * p.kind.cc * hitP(g, p, e, true) + W_BANNER * 0.5 * atLeast(p.kind.cc, hitP(g, p, e, true), e.blocks);
        best = Math.max(best, v);
      }
      if (p.missile() && dist > p.range() && dist <= p.range() + p.kind.move) best = Math.max(best, 0.6 * 1 / 6.0 * 1);
    }
    double esc = p.blocks <= 2 ? 0.4 * danger(g, p, p.hex) : 0;
    return Math.max(best, esc) + 0.1;
  }

  /** The best n of these units' potentials, added. */
  static double topSum(List<Double> vals, int n) { vals.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, vals.size()); i++) t += vals.get(i); return t; }

  double cardScore(Game g, Side s, Card c, Map<Piece, Double> pot) {
    List<Piece> us = g.units(s);
    int cmd = g.commandCards(s);
    switch (c.group) {
      case SECTION: {
        double t = 0; Set<Piece> used = new HashSet<>();
        for (Flank f : Flank.values()) {
          int n = c.orders(f); if (n == 0) continue;
          List<Piece> in = new ArrayList<>(); for (Piece p : us) if (!used.contains(p) && g.board.flanks(p.hex, s).contains(f)) in.add(p);
          in.sort((a, b) -> Double.compare(pot.get(b), pot.get(a)));
          for (int i = 0; i < Math.min(n, in.size()); i++) { t += pot.get(in.get(i)); used.add(in.get(i)); }
          if (in.isEmpty()) t += 0;
        }
        return t;
      }
      case TROOP: {
        List<Double> v = new ArrayList<>(); for (Piece p : us) if (Orders.troopFits(c, p.kind)) v.add(pot.get(p));
        return topSum(v, cmd);
      }
      case LEADERSHIP: {
        double best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader()) continue;
          Flank need = c.inspiredFlank(); if (need != null && !g.board.flanks(l.hex, s).contains(need)) continue;
          List<Double> v = new ArrayList<>(); for (Piece p : us) if (Board.distance(p.hex, l.hex) <= 2) v.add(pot.get(p) * (Board.distance(p.hex, l.hex) <= 1 ? 1 : 0.8));
          best = Math.max(best, topSum(v, c.linkedHexes() + 1));
        }
        return best;
      }
      default:
    }
    switch (c) {
      case BOARDING: { double t = 0; for (Piece p : us) if (g.adjacentEnemyUnit(p.hex, s)) t += pot.get(p) * 1.6 + 0.2; return t; }
      case FIRE_ATTACK: { double t = 0; for (Piece p : us) if (p.missile()) { Piece[] at = new Piece[1]; t += 1.6 * bestShot(g, p, p.hex, true, at); } return t; }
      case MOUNTED_CHARGE: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.kind.mounted() || p.hoplite) v.add(pot.get(p) * 1.3); return topSum(v, cmd); }
      case MOVE_FIRE_MOVE: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.missile()) v.add(pot.get(p) * 0.9 + 0.2); return topSum(v, cmd); }
      case RAMMING_SPEED: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.kind.foot) v.add(pot.get(p) * 1.1); return topSum(v, 4); }
      case METOPON: { List<Double> v = new ArrayList<>(); for (Piece p : us) if (p.kind.foot) v.add(pot.get(p) * 0.6); return topSum(v, 5); }
      case NEPTUNES_WRATH: { List<Double> v = new ArrayList<>(); for (Piece p : us) v.add(pot.get(p) * 1.2); return topSum(v, 2); }
      case RALLY: { double t = 0; for (Piece p : us) t += 0.35 * Math.max(0, p.startBlocks - p.blocks); return Math.min(t, 0.8 * cmd); }
      case COUNTER_ATTACK: { Card last = g.played(); return last == null || last == Card.COUNTER_ATTACK ? 0.5 : 0.9 * cardScore(g, s, last.mirrored(), pot); }
      case PART_RANKS: case RETIRE_REFORM: { List<Double> v = new ArrayList<>(); for (Piece p : us) v.add(pot.get(p) * 0.5); return topSum(v, 3); }
      case ARCHERS: return 0.05;   // kept for the reaction it is made for
      default: return 0.3;
    }
  }

  Action playCard(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    Card best = null; double bv = -1e9;
    for (Card c : d.cards) { double v = cardScore(g, s, c, pot); if (v > bv) { bv = v; best = c; } }
    if (best == null) return null;
    reason = String.format(Locale.ROOT, "plays %s (worth %.1f)", best.title, bv);
    return new Action(Action.Type.PLAY_CARD, best.name());
  }

  Action order(Game g, Decision d) {
    boolean leadership = d.msg != null && "prompt.orderLeadership".equals(d.msg.key);
    Piece best = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id); double v;
      if (p.hex == null) v = 0.4;   // a reserve called in
      else if (leadership && p.isLeader()) { v = 0; for (Piece u : g.units(p.side)) if (Board.distance(u.hex, p.hex) <= 2) v += unitPotential(g, u); }
      else if (p.isLeader()) v = g.isLoneLeader(p) && distEnemy(g, p.hex, p.side) > 1 ? 0.15 : -1;
      else v = unitPotential(g, p);
      if (v > bv) { bv = v; best = p; }
    }
    if (best == null || bv < 0.05) { reason = "orders done"; return new Action(Action.Type.ORDERS_DONE); }
    reason = String.format(Locale.ROOT, "orders %s (potential %.1f)", label(best), bv);
    return new Action(Action.Type.ORDER, String.valueOf(best.id));
  }

  Action move(Game g, Decision d) {
    Piece bp = null; Hex bh = null; double gain = 0.05;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (p.hex == null) continue;
      Map<Hex, Integer> dests = g.destinations(p);
      if (p.isLeader()) {   // a lone leader joins a unit nearer the fight
        Hex best = null; int bd = 99;
        for (Hex h : dests.keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != p.side) continue; int v = distEnemy(g, h, p.side); if (v < bd) { bd = v; best = h; } }
        if (best != null && 1.0 > gain) { gain = 1.0; bp = p; bh = best; }
        continue;
      }
      int battle = Moves.battleAllowance(g, p);
      double here = hexValue(g, p, p.hex, true);
      for (Map.Entry<Hex, Integer> e : dests.entrySet()) {
        if (e.getKey().equals(p.hex)) continue;
        double v = hexValue(g, p, e.getKey(), e.getValue() <= battle) - here;
        if (v > gain) { gain = v; bp = p; bh = e.getKey(); }
      }
    }
    if (bp == null) { reason = "moves done"; return new Action(Action.Type.MOVES_DONE); }
    reason = String.format(Locale.ROOT, "moves %s to %s (gain %.1f)", label(bp), bh, gain);
    return new Action(Action.Type.MOVE, String.valueOf(bp.id), bh.toString());
  }

  Action combat(Game g, Decision d) {
    Piece ba = null; Hex bt = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      boolean must = p.mustBattle && !p.battled;
      for (Hex t : g.targets(p)) {
        Piece e = Combat.enemyAt(g, t, p.side); if (e == null) continue;
        double v = attackValue(g, p, p.hex, e) + (must ? 100 : 0);
        if (v > bv) { bv = v; ba = p; bt = t; }
      }
    }
    if (ba == null || bv < MIN_ATTACK) { reason = "combat done"; return new Action(Action.Type.COMBAT_DONE); }
    Piece e = Combat.enemyAt(g, bt, ba.side);
    reason = String.format(Locale.ROOT, "%s battles %s (worth %.1f)", label(ba), label(e), bv >= 50 ? bv - 100 : bv);
    return new Action(Action.Type.ATTACK, String.valueOf(ba.id), bt.toString());
  }

  // ================================================================ the defender

  Action respond(Game g, Decision d) {
    // Battle Back or Decline (BB_ASK): a Battle Back costs the defender nothing in Neptune (no hits come back from it), so the
    // bot always battles back
    if (d.options.contains("BACK")) { reason = "battles back"; return new Action(Action.Type.RESPOND, "BACK"); }
    Piece me = d.subject > 0 ? g.piece(d.subject) : null;
    Piece att = null;
    if (me != null) for (Hex n : g.board.neighbours(me.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != me.side && u.ordered) { att = u; break; } }
    if (me == null || att == null) { reason = "stands"; return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0)); }
    int in = dice(g, att, att.hex, me, Combat.Strike.Type.CLOSE); double ip = hitP(g, att, me, true);
    double cost = Math.min(in * ip, me.blocks) + W_BANNER * atLeast(in, ip, me.blocks);
    for (String o : d.options) if (o.startsWith("ARCHERS")) {
      int bb = dice(g, me, me.hex, att, Combat.Strike.Type.BATTLE_BACK); double bp = hitP(g, me, att, true);
      double gainFs = Math.min(bb * bp, att.blocks) + W_BANNER * atLeast(bb, bp, att.blocks);
      if (gainFs >= 1.0 || atLeast(bb, bp, att.blocks) >= 0.25) { reason = String.format(Locale.ROOT, "plays First Strike (%.1f hits first)", gainFs); return new Action(Action.Type.RESPOND, o); }
    }
    if (d.options.contains("EVADE")) {
      double evadeCost = Math.min(in / 6.0, me.blocks) + W_BANNER * atLeast(in, 1 / 6.0, me.blocks);
      if (cost - evadeCost >= 0.5 || me.kind.weight == Weight.LIGHT) { reason = String.format(Locale.ROOT, "evades (%.1f expected if it stands, %.1f evading)", cost, evadeCost); return new Action(Action.Type.RESPOND, "EVADE"); }
    }
    reason = String.format(Locale.ROOT, "stands (%.1f expected)", cost);
    return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0));
  }

  Action retreat(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      double v = u == null ? 0 : -danger(g, u, h) + 0.3 * friends(g, h, u.side, u) + 0.05 * distEnemy(g, h, u.side);
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) return null;
    reason = (d.kind == Decision.Kind.EVADE ? "evades" : "retreats") + " to " + best + " (the safest step)";
    return new Action(Action.Type.RETREAT, best.toString());
  }

  Action leaderRetreat(Game g, Decision d) {
    Piece l = d.subject > 0 ? g.piece(d.subject) : null; Side s = l != null ? l.side : d.side;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      Piece u = g.unitAt(h);
      double v = (u != null && u.side == s ? 3 : 0) + 0.2 * Math.min(6, distEnemy(g, h, s));
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) { reason = "leader leaves the battlefield"; return new Action(Action.Type.LEADER_RETREAT, d.options.get(0)); }
    reason = "leader goes to " + best + (g.unitAt(best) != null ? " (joins a unit)" : "");
    return new Action(Action.Type.LEADER_RETREAT, best.toString());
  }

  Action advance(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    if (u == null || u.isLeader()) { reason = "declines the advance"; return new Action(Action.Type.DECLINE); }
    double here = hexValue(g, u, u.hex, true);
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { double v = hexValue(g, u, h, true) + (u.kind.bonusWithoutLeader() || g.attachedLeader(u) != null ? 0.6 : 0.1); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < here) { reason = "declines the advance (better where it stands)"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "advances to %s (%.1f against %.1f)", best, bv, here);
    return new Action(Action.Type.ADVANCE, best.toString());
  }

  Action bonus(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { Piece e = Combat.enemyAt(g, h, u == null ? d.side : u.side); if (e == null || u == null) continue; double v = attackValue(g, u, u.hex, e); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < MIN_ATTACK) { reason = "declines the bonus Close Combat"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "bonus Close Combat at %s (worth %.1f)", best, bv);
    return new Action(Action.Type.BONUS_ATTACK, best.toString());
  }

  Action selectPiece(Game g, Decision d) {
    Piece best = null; double bv = 0;
    for (int id : d.pieces) { Piece p = g.piece(id); if (p.isLeader() || p.kind == null) continue; double v = (p.startBlocks - p.blocks) + 0.1 * unitPotential(g, p); if (v > bv) { bv = v; best = p; } }
    if (best == null) { if (d.canDecline || d.pieces.isEmpty()) { reason = "declines"; return new Action(Action.Type.DECLINE); } return null; }
    reason = "picks " + label(best) + " (" + (best.startBlocks - best.blocks) + " blocks lost)";
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(best.id));
  }

  Action placeLeader(Game g, Decision d) {
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { Piece u = g.unitAt(h); double v = u != null && u.side == d.side ? 1 + unitPotential(g, u) : 0; if (v > bv) { bv = v; best = h; } }
    if (best == null) return null;
    reason = "places the leader at " + best;
    return new Action(Action.Type.SELECT_HEX, best.toString());
  }

  Action champion(Game g, Decision d) {
    Piece best = null; int bv = -1;
    for (int id : d.pieces) { Piece p = g.piece(id); int v = p.startBlocks - p.blocks; if (v > bv) { bv = v; best = p; } }
    if (best == null) return null;
    reason = "adds the champion block to " + label(best);
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(best.id));
  }

  static String label(Piece p) { return p == null ? "?" : p.isLeader() ? p.name : p.kind.name + " [" + p.blocks + "] at " + p.hex; }
}
