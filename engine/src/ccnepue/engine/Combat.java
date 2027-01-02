// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.*;
import ccnepue.engine.Game.Phase;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * Battle (rule book 9 to 14): Ranged Combat, Close Combat with Evade, First Strike, Momentum Advance, bonus Close
 * Combat and Battle Back; hits, leader casualty checks, flags, bolstered morale, retreats and elephant rampages.
 */
final class Combat {
  private Combat() {}

  // =============================================================== the combat phase

  static void begin(Game g) {
    g.phase = Phase.COMBAT;
    decision(g);
  }

  static void decision(Game g) {
    g.decision = g.dec(Decision.Kind.COMBAT, g.active, "prompt.combat", g.active);
    for (Piece p : g.units(g.active)) if (!targets(g, p).isEmpty()) g.decision.pieces.add(p.id);
    // no (more) battles: the turn ends at once only if there was no battle; after one the player ends the turn (Done)
    // games from 0.0.96 (core v0.210.3 "Combat ends by itself when it is over"; Mark, 31 Dec 2026): after a battle too, with
    // no ship left that can battle and nothing else to choose, the Finish combat press is skipped; the turn's end still waits
    if (g.decision.pieces.isEmpty() && g.decision.options.isEmpty() && (!anyBattled(g) || endsItself(g))) finish(g);
  }
  public static final String ENDS_ITSELF = "COMBAT_ENDS";
  /** Only where an End turn press follows (core v0.210.3: arriving at the draw never draws by itself). Solo and Epic games
   *  draw and end the turn at the Finish combat press, so there that press stays. */
  static boolean endsItself(Game g) {
    return g.options.contains(ENDS_ITSELF) && g.solo == null && g.epic == null && ccue.engine.PlayFlow.askEndTurn(false, false, !g.options.contains(Game.END_DRAW));
  }
  /** Combat is over and Finish combat would draw and end the turn at once (solo, Epic, games before End turn): the button
   *  then says so (coordinator, 31 Dec 2026, core v0.210.3: one press, the player's, named for what it does). Display only. */
  static boolean overAndDraws(Game g) {
    Decision d = g.decision;
    if (g.phase != Game.Phase.COMBAT || d == null || d.kind != Decision.Kind.COMBAT || !d.pieces.isEmpty() || !d.options.isEmpty()) return false;
    if (g.epic == null ? (g.effective == Card.MOVE_FIRE_MOVE && !g.oneUnitChoice) : g.epic.anyMoveFireMove(g)) return false;   // movement comes next
    return g.solo != null || g.epic != null || !ccue.engine.PlayFlow.askEndTurn(false, false, !g.options.contains(Game.END_DRAW));
  }
  static boolean anyBattled(Game g) { for (Piece p : g.units(g.active)) if (p.battled) return true; return false; }

  static void finish(Game g) {
    for (Piece p : g.units(g.active)) if (p.mustBattle && !p.battled && !targets(g, p).isEmpty()) throw g.err("err.warriorMustBattle", Msg.p(p));
    if (g.epic == null ? (g.effective == Card.MOVE_FIRE_MOVE && !g.oneUnitChoice) : g.epic.anyMoveFireMove(g)) { g.phase = Phase.MOVE2; Moves.decision(g); return; }
    g.endTurn();
  }

  // =============================================================== eligibility

  static boolean canBattle(Game g, Piece p) {
    if (p.isLeader() || p.gone || !p.ordered || p.noBattle || p.side != g.active) return false;
    if (p.battled) return g.cardOf(p) == Card.FIRE_ATTACK && !g.oneUnit(p) && p.fires < 2;
    return true;
  }
  static boolean rangedAllowed(Game g, Piece p) {
    if (!p.missile()) return false;
    if (g.oneUnit(p)) return true;
    Card c = g.cardOf(p);
    return c != Card.BOARDING && c != Card.RAMMING_SPEED && c != Card.MOUNTED_CHARGE;
  }
  static boolean closeAllowed(Game g, Piece p) {
    if (g.oneUnit(p)) return true;
    Card c = g.cardOf(p);
    return c != Card.MOVE_FIRE_MOVE && c != Card.FIRE_ATTACK;
  }

  /** Legal target hexes for an ordered unit: adjacent enemies (Close Combat), or enemies in range and sight (Ranged). */
  static List<Hex> targets(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!canBattle(g, p)) return l;
    boolean adjUnit = g.adjacentEnemyUnit(p.hex, p.side);
    if (closeAllowed(g, p)) for (Hex n : g.board.neighbours(p.hex)) if (enemyAt(g, n, p.side) != null && !g.steepForestHill(n, p.hex) && !g.steepForestHill(p.hex, n) && !(g.wall(n) && !p.isLeader() && (p.kind.mounted() || p.kind.warMachine()) && p.moved > 0)) l.add(n);   // horse and war machines attack a wall only from where they began
    if (adjUnit || !rangedAllowed(g, p)) return l;   // next to an enemy unit: Close Combat only
    for (Piece e : g.pieces) {
      if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e))) continue;
      int d = Board.distance(p.hex, e.hex);
      if (d >= 2 && d <= p.range() && los(g, p.hex, e.hex)) l.add(e.hex);
    }
    return l;
  }
  /**
   * Why the rules refuse this ship a battle against the enemy in the hex (core RulesNote, as CCA UE's whyNoAttack): a
   * "why.<key>[:n]" text read as targets() reads it (NEP.R.BATTLE), or null where the rules allow it or give no reason.
   */
  static String whyNoAttack(Game g, Piece p, Hex h) {
    if (p == null || h == null || p.hex == null || h.equals(p.hex) || p.isLeader() || p.gone || p.side != g.active) return null;
    Piece e = enemyAt(g, h, p.side); if (e == null) return null;
    if (!p.ordered) return "why.notOrdered";
    if (p.noBattle) return p.kind.moveBattle == 0 ? "why.transportMoved" : p.moved > Moves.battleAllowance(g, p) ? "why.movedFar:" + Moves.battleAllowance(g, p) : null;   // NEP.Q8
    if (!canBattle(g, p)) return p.battled ? "why.battled" : null;
    int d = Board.distance(p.hex, h);
    if (d == 1) return closeAllowed(g, p) ? null : "why.noCloseCard";
    if (g.adjacentEnemyUnit(p.hex, p.side)) return "why.adjFire";
    if (!p.missile()) return "why.noMissile";
    if (!rangedAllowed(g, p)) return "why.noFireCard";
    if (d > p.range()) return "why.range:" + p.range();
    if (!los(g, p.hex, h)) return "why.los";
    return null;
  }
  /**
   * Why an ordered ship of the side on turn cannot battle at all now (core v0.206.0 standard "A unit that can't battle says
   * why", from CCN 0.1.519): a "why.<key>[:n]" text, or null when it has a target.
   */
  public static String whyNoBattle(Game g, Piece p) {
    if (p == null || p.isLeader() || p.gone || p.hex == null || !p.ordered || p.side != g.active) return null;
    if (p.noBattle) return p.kind.moveBattle == 0 ? "why.transportMoved" : "why.movedFar:" + Moves.battleAllowance(g, p);   // NEP.Q8
    if (!canBattle(g, p)) return p.battled ? "why.battled" : null;
    return targets(g, p).isEmpty() ? "why.noTarget" : null;
  }
  /** The enemy piece a battle in this hex would strike: a unit, or a lone leader. */
  static Piece enemyAt(Game g, Hex h, Side s) {
    Piece u = g.unitAt(h); if (u != null) return u.side != s ? u : null;
    Piece l = g.leaderAt(h); return l != null && l.side != s ? l : null;
  }

  // =============================================================== line of sight

  /** Line of sight between hex centres (rule book 10): units, leaders, forests, camps and hills block. */
  static boolean los(Game g, Hex from, Hex to) {
    if (Board.distance(from, to) <= 1) return true;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    return !blockedLine(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny)
        || !blockedLine(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny);
  }
  /** The hexes that block the line of sight from one hex to another (the same rule as {@link #los}, for the line of sight
   *  thread on the battlefield): null when the line is clear. */
  public static Set<Hex> losBlockers(Game g, Hex from, Hex to) {
    if (los(g, from, to)) return null;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    Set<Hex> s = new LinkedHashSet<>();
    s.addAll(blockers(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny));
    s.addAll(blockers(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny));
    return s;
  }
  private static Set<Hex> blockers(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1) {
    Set<Hex> out = new LinkedHashSet<>();
    for (int i = 1; i < 200; i++) {
      double t = i / 200.0;
      Hex h = g.board.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
      if (h == null || h.equals(from) || h.equals(to) || out.contains(h)) continue;
      if (blocks(g, from, to, h)) out.add(h);
    }
    return out;
  }
  /** Whether this hex on the line blocks it (as in blockedLine). */
  private static boolean blocks(Game g, Hex from, Hex to, Hex h) {
    boolean fromHill = g.board.terrain(from) == Terrain.HILL, toHill = g.board.terrain(to) == Terrain.HILL;
    Terrain t = g.board.terrain(h);
    if (t == Terrain.FOREST || t == Terrain.CAMP || t == Terrain.CITY_WALL || t == Terrain.CITY_GATE || t == Terrain.BUILDINGS) return true;
    if ((t == Terrain.LAAGER || t == Terrain.BAGGAGE) && g.laagerSide() != null) return true;
    if (g.wall(h) && !(g.wall(from) && g.wall(to))) return true;
    if (t == Terrain.HILL && !(fromHill && toHill)) return true;
    return g.occupied(h);
  }
  private static boolean blockedLine(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1) {
    int steps = 200;
    Set<Hex> seen = new LinkedHashSet<>();
    for (int i = 1; i < steps; i++) {
      double t = (double) i / steps;
      Hex h = g.board.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
      if (h == null) return true;   // the edge of the battlefield
      if (!h.equals(from) && !h.equals(to)) seen.add(h);
    }
    for (Hex h : seen) if (blocks(g, from, to, h)) return true;   // the same test as the line of sight thread shows
    return false;
  }

  // =============================================================== declaring a battle

  static void declare(Game g, Piece a, Hex t) {
    g.need(a.side == g.active && !a.isLeader(), "err.notYours");
    g.need(targets(g, a).contains(t), "err.badTarget", Msg.p(a), t);
    g.battleRollStart = g.rolls.size();
    g.push(new Battle(a, t, false));
    ready(g, a, enemyAt(g, t, a.side), Board.distance(a.hex, t) > 1);   // Confirmed rolls: the attacker's Ready
  }

  /** Confirmed rolls: the attacker presses Ready before an attack on d (fire when ranged), its dice shown. */
  static void ready(Game g, Piece a, Piece d, boolean ranged) {
    if (g.confirmRolls() && d != null && !d.gone && d.hex != null) g.push(new Confirm(a.side, a.id, d.id, diceByRules(g, a, d), ranged ? "prompt.confirmFire" : "prompt.confirmAttack", "READY"));
  }
  /** Confirmed rolls: side s sees a strike coming (a fire, Archers, a Battle Back) before its dice fall. */
  static void see(Game g, Side s, Strike st, Piece by, Piece at, String key) {
    if (g.confirmRolls()) g.push(new Confirm(s, by.id, at.id, diceOf(g, st, by, at), key, "SEEN"));
  }
  /** Confirmed rolls (Game.CONFIRM_ROLLS; core docs/confirmed-rolls.md, as Ancients UE 0.1.357): one side presses READY
   *  (it is about to roll) or SEEN (it has seen the other side's roll coming): the ship rolling, its target and its dice
   *  are shown first. A logged RESPOND, so replays, undo and online play work as for any other step. */
  static final class Confirm implements Game.Proc {
    final Side side; final int pieceId, targetId, dice; final String key, option; boolean done;
    Confirm(Side side, int pieceId, int targetId, int dice, String key, String option) { this.side = side; this.pieceId = pieceId; this.targetId = targetId; this.dice = dice; this.key = key; this.option = option; }
    @Override public Decision run(Game g) {
      Piece p = g.piece(pieceId), t = g.piece(targetId);
      if (done || p.gone || t.gone || p.hex == null || t.hex == null) return null;
      Decision d = g.dec(Decision.Kind.RESPOND, side, key, Msg.p(p), Msg.p(t), dice);
      d.options.add(option); d.pieces.add(p.id); d.hexes.add(t.hex); d.subject = (p.side == side ? p : t).id;   // the deciding side's own ship (team seats: its commander answers)
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !option.equals(a.arg(0))) return false;
      done = true; return true;
    }
  }
  /** The dice a strike will roll, for its confirmation (0 if they cannot be worked out here). */
  static int diceOf(Game g, Strike s, Piece by, Piece at) { try { return Math.max(0, s.dice(g, by, at)); } catch (RuntimeException e) { return 0; } }
  /** Ram dice for a confirmation (0 if they cannot be worked out here). */
  static int ramDiceOf(Game g, Piece a) { try { return strikeDice(g, a, false); } catch (RuntimeException e) { return 0; } }

  /** Shared by the steps of one combat sequence: one leader casualty check per unit; warriors' strength at its start. */
  static final class Seq {
    final Set<Integer> checked = new HashSet<>();
    final Map<Integer, Boolean> fullAtStart = new HashMap<>();
    boolean full(Piece p) { return fullAtStart.computeIfAbsent(p.id, k -> p.full()); }
  }

  // =============================================================== one battle by an ordered unit

  /** Core v0.203.0 "Known and unknown cards" (Mark, 31 Dec 2026): a pause both players see counts out only the cards both
   *  know (the discards, face-up cards), never one side's hand. New games from 0.0.90; older games keep their count. */
  public static final String KNOWN_CARDS = "KNOWN_CARDS";
  /** Core v0.209.2/3 "Battle back or decline" (Mark, 31 Dec 2026: "Ability to decline battle back is an important tactical
   *  decision"; the rules say the defender "may Battle Back", Neptune 8): every Battle Back is asked, at every play level,
   *  with a red Decline. New games from 0.0.96; older games battle back by themselves as they were played. */
  public static final String BB_ASK = "BB_ASK";
  /** A battle: Ranged Combat, or Close Combat with its Evade/First Strike, advance, bonus combat and Battle Back. */
  static final class Battle implements Game.Proc {
    final int att; final Hex target; final boolean bonus; final Seq seq = new Seq();
    int stage; Strike strike, firstStrike, back; int defId; boolean ranged, evaded, cavExtraOffered, fogTried, wallStruck;
    Hex vacated, attHex;

    Battle(Piece a, Hex t, boolean bonus) { att = a.id; target = t; this.bonus = bonus; }

    @Override public Decision run(Game g) {
      Piece a = g.piece(att);
      switch (stage) {
        case 0: {
          Piece d = enemyAt(g, target, a.side);
          if (d == null) return null;
          defId = d.id; attHex = a.hex;
          ranged = Board.distance(a.hex, target) > 1;
          a.battled = true;
          if (ranged) { a.fires++; seq.full(a); if (!d.isLeader()) seq.full(d); g.log("log.fires", Msg.p(a), Msg.p(d)); strike = new Strike(seq, a, d, Strike.Type.RANGED); stage = 9; g.push(strike); see(g, d.side, strike, a, d, "prompt.seeFire"); return null; }   // Confirmed rolls: the target's side sees it coming
          seq.full(a); if (!d.isLeader()) seq.full(d);
          g.log(bonus ? "log.bonusCombat" : "log.closeCombat", Msg.p(a), Msg.p(d));
          if (d.isLeader()) { strike = new Strike(seq, a, d, Strike.Type.CLOSE); stage = 9; g.push(strike); return null; }
          stage = 1;
          List<String> opts = responses(g, a, d);
          if (opts.size() > 1 || respondPossible(g, a, d) || g.confirmRolls()) {   // pause whenever Archers could be held (hidden hands); Confirmed rolls: the defender always confirms
            Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respond", Msg.p(d), Msg.p(a));
            dd.options.addAll(opts); dd.subject = d.id;
            return dd;
          }
          stage = 2;
          return run(g);
        }
        case 2: {   // stand: the attack
          Piece d = g.piece(defId);
          if (!wallStruck && firstStrike == null && g.wall(d.hex) && !(g.wall(a.hex))) {   // a defender on a scalable wall battles first
            wallStruck = true;
            g.log("log.wallFirst", Msg.p(d));
            firstStrike = new Strike(seq, d, a, Strike.Type.ARCHERS);
            stage = 10; g.push(firstStrike); see(g, a.side, firstStrike, d, a, "prompt.seeFirstStrike"); return null;
          }
          strike = new Strike(seq, a, d, bonus ? Strike.Type.BONUS : Strike.Type.CLOSE);
          stage = 3; g.push(strike); return null;
        }
        case 11: {  // "First Strike?" found none: the defender answers again (stand or evade)
          Piece d = g.piece(defId);
          List<String> opts = responses(g, a, d);
          if (opts.size() > 1 || respondPossible(g, a, d) || g.confirmRolls()) { stage = 1; Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respond", Msg.p(d), Msg.p(a)); dd.options.addAll(opts); dd.subject = d.id; return dd; }
          stage = 2; return run(g);
        }
        case 10: {  // after the defender's First Strike: the attacker, if still in place, attacks as ordered
          if (a.gone || !attHex.equals(a.hex)) { g.log("log.firstStrikeStops", Msg.p(a)); return null; }
          Piece d = g.piece(defId);
          if (d.gone || !target.equals(d.hex)) return null;
          stage = 2; return run(g);
        }
        case 3: {   // after the attack: advance, or Battle Back
          Piece d = g.piece(defId);
          if (a.gone || evaded) return null;
          if (d.gone || !target.equals(d.hex)) {   // eliminated or retreated: successful Close Combat
            if (!canAdvance(g, a, target)) return null;
            stage = 4; vacated = target;
            Decision dd = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.advance", Msg.p(a), target);
            dd.hexes.add(target); dd.canDecline = true; dd.subject = a.id;
            return dd;
          }
          if (firstStrike != null || evaded) return null;
          if (g.options.contains(BB_ASK) && diceOf(g, new Strike(seq, d, a, Strike.Type.BATTLE_BACK), d, a) > 0) {   // may Battle Back: asked (core v0.209.3)
            stage = 12;
            Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.battleBackAsk", Msg.p(d), Msg.p(a));
            dd.options.add("BACK"); dd.options.add("NO_BACK"); dd.pieces.add(d.id); dd.hexes.add(a.hex); dd.subject = d.id;
            return dd;
          }
          return battleBack(g, a, d);
        }
        case 13: {   // the defender chose to Battle Back
          return battleBack(g, a, g.piece(defId));
        }
        case 5: {   // advanced: the cavalry's extra hex
          if (!bonus && a.kind.cavalry() && !cavExtraOffered && cavExtraAllowed(g, a)) {
            cavExtraOffered = true;
            List<Hex> hs = new ArrayList<>();
            for (Hex n : g.board.neighbours(a.hex)) if (Moves.enterable(g, a, n) && g.unitAt(n) == null && (g.leaderAt(n) == null || (g.leaderAt(n).side == a.side && g.attachedLeader(a) == null))) hs.add(n);
            if (!hs.isEmpty()) {
              stage = 6;
              Decision dd = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.cavExtra", Msg.p(a));
              dd.hexes.addAll(hs); dd.canDecline = true; dd.subject = a.id;
              return dd;
            }
          }
          stage = 6; return run(g);
        }
        case 6: {   // bonus Close Combat
          if (bonus || !bonusAllowed(g, a)) return null;
          List<Hex> hs = new ArrayList<>();
          for (Hex n : g.board.neighbours(a.hex)) if (enemyAt(g, n, a.side) != null) hs.add(n);
          if (hs.isEmpty()) return null;
          stage = 7;
          Decision dd = g.dec(Decision.Kind.BONUS_ATTACK, a.side, "prompt.bonus", Msg.p(a));
          dd.hexes.addAll(hs); dd.canDecline = true; dd.subject = a.id;
          return dd;
        }
        default: return null;   // 1, 4, 7, 12: waiting for input (handled in accept); 8, 9: done
      }
    }

    Decision battleBack(Game g, Piece a, Piece d) {
      stage = 8;
      g.log("log.battleBack", Msg.p(d), Msg.p(a));
      back = new Strike(seq, d, a, Strike.Type.BATTLE_BACK);
      g.push(back); see(g, a.side, back, d, a, "prompt.seeBattleBack"); return null;   // Confirmed rolls: the attacker sees the Battle Back coming
    }

    @Override public boolean accept(Game g, Action a) {
      Piece at = g.piece(att);
      switch (stage) {
        case 12: {   // Battle Back or Decline (BB_ASK)
          if (a.type != Action.Type.RESPOND) return false;
          if ("BACK".equals(a.arg(0))) { stage = 13; return true; }
          if ("NO_BACK".equals(a.arg(0))) { g.log("log.noBattleBack", Msg.p(g.piece(defId))); stage = 8; return true; }
          return false;
        }
        case 1: {
          if (a.type != Action.Type.RESPOND) return false;
          Piece d = g.piece(defId);
          String o = a.arg(0);
          if (!responses(g, at, d).contains(o)) return false;
          if (o.equals("EVADE")) { evaded = true; g.log("log.evades", Msg.p(d)); strike = new Strike(seq, at, d, Strike.Type.EVADE); stage = 3; g.push(strike); return true; }
          if (o.equals("FIRST_STRIKE_TRY") && !g.solo.tryFs(g, d.side)) { fogTried = true; stage = 11; return true; }
          if (o.equals("ARCHERS") || o.equals("FIRST_STRIKE_TRY")) {
            if (g.solo != null) { g.solo.removeFs(g, d.side); g.discard.add(Card.ARCHERS); if (g.solo.mode == Solo.Mode.PO3) g.firstStrikeDraws.add(d.side); }
            else { g.need(g.hands.get(d.side).contains(Card.ARCHERS), "err.cardNotInHand"); g.hands.get(d.side).remove(Card.ARCHERS); g.discard.add(Card.ARCHERS); g.firstStrikeDraws.add(d.side); }
            g.log("log.firstStrike", d.side, Msg.p(d));
            firstStrike = new Strike(seq, d, at, Strike.Type.ARCHERS);
            stage = 10; g.push(firstStrike); see(g, at.side, firstStrike, d, at, "prompt.seeFirstStrike"); return true;
          }
          stage = 2; return true;
        }
        case 4: {
          if (a.type == Action.Type.DECLINE) { stage = 8; return true; }
          if (a.type != Action.Type.ADVANCE || !Board.parse(a.arg(0)).equals(vacated)) return false;
          advance(g, at, vacated, "log.momentum");
          stage = 5; return true;
        }
        case 6: {
          if (a.type == Action.Type.DECLINE) { return true; }
          if (a.type != Action.Type.ADVANCE) return false;
          Hex h = Board.parse(a.arg(0));
          if (!g.decision.hexes.contains(h)) return false;
          advance(g, at, h, "log.cavExtra");
          return true;
        }
        case 7: {
          if (a.type == Action.Type.DECLINE) { stage = 8; return true; }
          if (a.type != Action.Type.BONUS_ATTACK) return false;
          Hex h = Board.parse(a.arg(0));
          if (!g.decision.hexes.contains(h)) return false;
          stage = 8;
          g.procs.pop();   // this battle is over; the bonus battle is its own
          g.push(new Battle(at, h, true));
          ready(g, at, enemyAt(g, h, at.side), false);   // Confirmed rolls: Ready for the bonus Close Combat
          return true;
        }
        default: return false;
      }
    }

    /** The defender's choices: stand, Evade (if eligible and it has room), First Strike (if in hand). */
    /**
     * Hidden hands (as CCSB UE, Mark 4 Nov 2026): the defender is asked whenever he could be holding a First Strike as
     * far as BOTH players can see: only copies in the discards or in play are counted out (core v0.202.2, Memoir '44's
     * pattern). Copies in the attacker's hand are not: leaving the pause out for them would tell the defender where they are. New games only (option FS_PAUSE, set when a game starts); solo card
     * systems keep their own First Strike rules.
     */
    private boolean respondPossible(Game g, Piece a, Piece d) {
      if (!g.options.contains("FS_PAUSE") || g.solo != null || g.hands.get(d.side).isEmpty()) return false;
      int fs = g.board.isEpic() ? Card.ARCHERS.epicCount : Card.ARCHERS.count;
      for (Card c : g.discard) if (c == Card.ARCHERS) fs--;
      if (!g.options.contains(KNOWN_CARDS)) for (Card c : g.hands.get(a.side)) if (c == Card.ARCHERS) fs--;   // games before 0.0.90 keep their count
      if (g.epic != null) { for (Card c : g.epic.playedCards) if (c == Card.ARCHERS) fs--; }
      else if (g.played == Card.ARCHERS) fs--;
      return fs > 0;
    }
    private List<String> responses(Game g, Piece a, Piece d) {
      List<String> o = new ArrayList<>(); o.add("STAND");
      if (canEvade(g, d, a)) o.add("EVADE");
      if (g.solo != null) { if (!fogTried) o.addAll(g.solo.fsResponses(g, d.side)); }
      else if (g.mayHold(d.side, Card.ARCHERS)) o.add("ARCHERS");   // (hidden hands: while a hidden card may be one)
      return o;
    }
    private boolean canAdvance(Game g, Piece a, Hex to) {
      if (a.fixed || a.gone || a.hex == null) return false;   // (caltrops may have destroyed the attacker)   // 306: the recruits stay in the camp
      if (!a.kind.advances() || a.transport) return false;   // Light and Medium Ships only; not towing a transport (NEP.Q8)
      if (adjacentEnemyCorvus(g, a)) return false;           // not next to an enemy Corvus ship, judged before advancing (NEP.U13)
      if (g.occupied(to) || !Moves.enterable(g, a, to)) return false;
      Terrain here = g.board.terrain(a.hex);
      if ((here == Terrain.FORDABLE_RIVER || here == Terrain.MARSH) && a.moved > 0) return false;   // only a unit that started there advances out
      return true;
    }
    private boolean cavExtraAllowed(Game g, Piece a) {
      if (a.gone || a.hex == null) return false;
      if (Moves.stops(g, a, a.hex)) return false;
      return true;
    }
    private boolean bonusAllowed(Game g, Piece a) {
      if (a.gone) return false;
      if (a.climbed) return false;
      boolean ok = a.kind.bonusWithoutLeader();   // Light Ships only, with or without a leader (NEP.Q9)
      if (!ok) return false;
      Terrain t = g.board.terrain(a.hex);
      if (t == Terrain.FOREST && !a.kind.forestFighter()) return false;
      if (t == Terrain.BROKEN && a.kind.mounted() && !g.option("DITCH")) return false;
      return true;
    }
    private void advance(Game g, Piece a, Hex to, String key) {
      Piece l = g.attachedLeader(a);
      Hex from = a.hex;
      a.hex = to; if (l != null) l.hex = to;
      g.log(key, Msg.p(a), from, to);
      if (g.option("STEEP_HILLS") && g.board.terrain(to) == Terrain.HILL && g.board.terrain(from) != Terrain.HILL) a.climbed = true;   // 223: no bonus combat after advancing up
      Moves.tearRampart(g, a, to);
      Piece lone = g.leaderAt(to);
      if (lone != null && lone != l) g.log("log.leaderAttaches", Msg.p(lone), Msg.p(a));
      if (g.board.terrain(to) == Terrain.BROKEN) shoalCheck(g, a);   // a Momentum Advance into a shoal stops and rolls (NEP.Q3)
      Moves.capture(g, a);
    }
  }

  // =============================================================== Click to Roll preview

  /** The dice the rules give a attacking d now (ranged when not adjacent), for Click to Roll's preview (core RollPreview). */
  public static int diceByRules(Game g, Piece a, Piece d) {
    if (a == null || d == null || a.hex == null || d.hex == null) return 0;
    boolean ranged = Board.distance(a.hex, d.hex) > 1;
    try { return Math.max(0, new Strike(new Seq(), a, d, ranged ? Strike.Type.RANGED : Strike.Type.CLOSE).dice(g, a, d)); } catch (RuntimeException e) { return 0; }
  }
  /** The die faces that would hit when a attacks d now, as Strike counts them: the target's weight symbol, swords in
   *  close combat for ships whose swords hit, the ram face on a lone Admiral. Strike itself stays the judge. */
  public static List<Face> hitFaces(Game g, Piece a, Piece d) {
    List<Face> r = new ArrayList<>();
    if (a == null || d == null || a.hex == null || d.hex == null) return r;
    if (d.isLeader()) { r.add(Face.RAM); return r; }
    boolean ranged = Board.distance(a.hex, d.hex) > 1;
    r.add(Face.of(d.kind.weight));
    if (!ranged && a.kind.swordHits()) r.add(Face.SWORD);
    return r;
  }

  // =============================================================== Evade eligibility

  static boolean canEvade(Game g, Piece d, Piece a) {
    if (d.isLeader()) return false;
    Kind k = d.kind, ak = a.kind;
    boolean ok;
    // NEP.R.EVADE: Light Ships always; Medium Ships against Heavy and Super Heavy Ships (NEP.Q5); never Heavy, Super
    // Heavy or Transports, nor a ship with an attached transport (NEP.Q8)
    if (d.transport) ok = false;
    else if (k == Kind.LS) ok = true;
    else if (k == Kind.MS) ok = ak != null && ak.heavyClass();
    else ok = false;
    return ok && !evadeSteps(g, d, d.hex).isEmpty();
  }
  /** Hexes an evading (or retreating) unit may step to from h: one row nearer its own side, empty or a lone friendly leader. */
  static List<Hex> evadeSteps(Game g, Piece u, Hex h) {
    List<Hex> l = new ArrayList<>();
    Piece led = g.attachedLeader(u);
    for (Hex n : g.board.rearNeighbours(h, u.side)) {
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || (led != null && ld != led))) continue;
      l.add(n);
    }
    return l;
  }

  // =============================================================== a strike: one roll of battle dice

  static final class Strike implements Game.Proc {
    enum Type { RANGED, CLOSE, BONUS, BATTLE_BACK, ARCHERS, EVADE }
    final Seq seq; final int att, def; final Type type;
    int stage, flags, ignored, maxIgnore, minIgnore, hitsDone; boolean leaderAttachedBefore;
    Hex defHex;

    /** Power of Three First Strike: an attack, so the unit rolls its Close Combat attack dice (Mark, 4 Nov 2026). */
    boolean attackDice;
    Strike(Seq seq, Piece a, Piece d, Type t) { this.seq = seq; att = a.id; def = d.id; type = t; }
    boolean close() { return type != Type.RANGED; }

    @Override public Decision run(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      switch (stage) {
        case 0: {
          stage = 1;
          if (a.gone || d.gone) { stage = 9; return null; }
          defHex = d.hex;
          int n = dice(g, a, d);
          if (n <= 0) { g.log("log.noDice", Msg.p(a)); stage = 9; return null; }
          List<Face> faces = new ArrayList<>();
          int swordIgnore = !d.isLeader() && close() ? swordIgnores(g, a, d) : 0;
          int swordHits = 0, weightHits = 0, leaderHits = 0, caltropHits = 0; flags = 0;
          boolean elephantRolls = close() && a.kind.elephant() && !d.isLeader();
          List<Face> roll = g.rollDice(n);
          Deque<Face> q = new ArrayDeque<>(roll);
          boolean helmetsHit = close() && !d.isLeader() && leaderHelmets(g, a);
          int blueIgnore = !d.isLeader() && close() && d.kind.camel() && a.kind.horse() ? 1 : 0;
          int redIgnore = !d.isLeader() && close() && d.kind.elephant() && a.kind.horse() ? 1 : 0;
          boolean leaderHit = false;
          while (!q.isEmpty()) {
            Face f = q.poll(); faces.add(f);
            if (d.isLeader()) { if (f == Face.RAM) leaderHit = true; continue; }
            if (type == Type.EVADE) {
              if (f == Face.SWORD && caltrops(g, a, d)) caltropHits++;   // Expansion 4 Caltrops: each sword hits the mounted attacker
              if (f.weight() == d.kind.weight) { if (f == Face.MEDIUM && blueIgnore > 0) { blueIgnore--; continue; } weightHits++; }
              continue;
            }
            if (f.weight() != null) {
              if (f.weight() != d.kind.weight) continue;
              if (f == Face.MEDIUM && blueIgnore > 0) { blueIgnore--; continue; }
              if (f == Face.HEAVY && redIgnore > 0) { redIgnore--; continue; }
              weightHits++;
            } else if (f == Face.SWORD) {
              if (!close() || !a.kind.swordHits()) continue;
              if (swordIgnore > 0) { swordIgnore--; continue; }
              swordHits++;
              if (elephantRolls) q.add(g.rollDie());   // an elephant's sword is rolled again
            } else if (f == Face.RAM) { if (helmetsHit) leaderHits++; }
            else if (f == Face.FLAG) flags++;
          }
          Game.Roll r = g.showRoll(a.side, Msg.of(rollTitle(), Msg.p(a), Msg.p(d)), faces, d.id);
          // results recording: the faces that could hit this target with this roll (the rules here, never what was rolled)
          r.hitFaces = EnumSet.noneOf(Face.class);
          if (d.isLeader()) r.hitFaces.add(Face.RAM);
          else {
            r.hitFaces.add(Face.of(d.kind.weight));
            if (type != Type.EVADE && close() && a.kind.swordHits()) r.hitFaces.add(Face.SWORD);
            if (type != Type.EVADE && helmetsHit) r.hitFaces.add(Face.RAM);
          }
          r.hits = d.isLeader() ? (leaderHit ? 1 : 0) : weightHits + swordHits + leaderHits; r.flags = d.isLeader() ? -1 : flags;
          if (d.isLeader()) {
            g.log("log.rollLeader", Msg.p(a), Msg.dice(faces), Msg.p(d));
            if (leaderHit) { r.result = Msg.of("result.leaderHit"); g.eliminate(d, null); stage = 9; return null; }
            r.result = Msg.of("result.leaderMissed");
            stage = 9; g.push(new LeaderEvade(d.id)); return null;
          }
          int hits = weightHits + swordHits + leaderHits;
          r.result = Msg.of("result.hits", hits, flags);
          g.log("log.roll", Msg.p(a), Msg.dice(faces), hits, flags);
          Piece led = g.attachedLeader(d);
          Piece aled = caltropHits > 0 ? g.attachedLeader(a) : null;
          if (caltropHits > 0) g.holdVictory = true;   // the two units' losses are taken together
          int lost = g.removeBlocks(d, hits, null);
          hitsDone = lost;
          if (caltropHits > 0) {
            g.log("log.caltrops", Msg.p(a), caltropHits);
            int alost = g.removeBlocks(a, caltropHits, null);
            g.holdVictory = false; g.checkVictory();
            if (g.phase != Phase.OVER && aled != null && alost > 0) leaderCheck(g, seq, aled, a.gone);
          }
          if (g.phase == Phase.OVER) { stage = 9; return null; }
          if (d.gone) {
            if (led != null) leaderCheck(g, seq, led, true);
            if (type == Type.EVADE && d.kind.warMachine()) { /* eliminated: the banner was given */ }
            stage = 9; return null;
          }
          stage = 5;
          if (lost > 0 && led != null) { int before = g.procs.size(); leaderCheck(g, seq, led, false); if (g.procs.size() > before) return null; }   // the check waits for its roll
          return run(g);
        }
        case 5: {
          if (g.phase == Phase.OVER || d.gone) { stage = 9; return null; }
          if (type == Type.EVADE) { stage = 9; g.push(new EvadeMove(d.id)); return null; }
          if (flags == 0) { stage = 9; return null; }
          maxIgnore = Math.min(flags, bolster(g, a, d));
          stage = 2;
          if (maxIgnore > 0 && g.option(FEWEST_IGNORE)) {   // Mark's rule, 29 Dec 2026 (core v0.152.0 FlagIgnore.fewest): leader, support and SHS ignores are owed only as far as they save blocks
            boolean grappled = close() && a.corvus;   // NEP.U13: every hex not made costs a block
            int[] lost = new int[maxIgnore + 1];
            for (int k = 0; k <= maxIgnore; k++) {
              int hexes = (flags - k) * d.kind.retreat;
              lost[k] = grappled ? hexes : hexes - retreatRoom(g, d, hexes);
            }
            int n = ccue.engine.FlagIgnore.fewest(lost, false, false);
            if (n == flags) { ignored = flags; g.log("log.autoIgnore", Msg.p(d), flags); stage = 9; return null; }
            if (n != ccue.engine.FlagIgnore.ASK && ccue.engine.FlagIgnore.askForMore(n, maxIgnore)) {   // "beyond that, any ignoring is voluntary": asked at once, n the least (core v0.153.0)
              minIgnore = n;
              Decision dd = g.dec(Decision.Kind.IGNORE_FLAGS, d.side, "prompt.ignoreFlags", Msg.p(d), flags, maxIgnore);
              dd.max = maxIgnore; dd.least = n; dd.subject = d.id;
              return dd;
            }
            if (n != ccue.engine.FlagIgnore.ASK) { ignored = n; stage = 3; return run(g); }   // the fewest that save the blocks; the rest retreat as far as is free
          } else if (maxIgnore > 0 && g.option(AUTO_IGNORE)) {   // games from 0.0.43 to 0.0.53 keep their rule   // core FlagIgnore (v0.132.0, from CCN UE): no question when retreating would cost a block
            int hexes = flags * d.kind.retreat;
            boolean grappled = close() && a.corvus;   // NEP.U13: every hex not made costs a block
            int n = ccue.engine.FlagIgnore.auto(flags, maxIgnore, grappled || retreatRoom(g, d, hexes) < hexes, false, false);
            if (n == flags) { ignored = flags; g.log("log.autoIgnore", Msg.p(d), flags); stage = 9; return null; }
            if (n != ccue.engine.FlagIgnore.ASK) { ignored = n; stage = 3; return run(g); }   // as many as it may; the rest retreat
          }
          if (maxIgnore > 0) {
            Decision dd = g.dec(Decision.Kind.IGNORE_FLAGS, d.side, "prompt.ignoreFlags", Msg.p(d), flags, maxIgnore);
            dd.max = maxIgnore; dd.subject = d.id;
            return dd;
          }
          ignored = 0; stage = 3; return run(g);
        }
        case 3: {
          int accepted = flags - ignored;
          stage = 9;
          if (accepted <= 0) return null;
          int hexes = accepted * d.kind.retreat;
          if (close() && d.kind.horse() && (a.kind.camel() || a.kind.elephant())) hexes += accepted;   // horses shy from camels and elephants
          if (ignored > 0) g.log("log.ignoresFlags", Msg.p(d), ignored);
          if (close() && type != Type.EVADE && a.corvus) {   // grappled: no retreat; each hex not made costs a block (NEP.U13)
            g.log("log.corvusHolds", Msg.p(a), Msg.p(d), hexes);
            Piece led = g.attachedLeader(d);
            int lost = g.removeBlocks(d, hexes, null);
            if (!d.gone && lost > 0 && led != null && !led.gone) leaderCheck(g, seq, led, false);   // counts (NEP.Q23)
            return null;
          }
          if (d.kind.elephant()) { g.push(new ElephantRetreat(seq, d.id, a.id, hexes)); g.push(new Rampage(d.id, a.side)); return null; }
          g.push(new Retreat(seq, d.id, hexes));
          return null;
        }
        default: return null;
      }
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage != 2 || a.type != Action.Type.IGNORE_FLAGS) return false;
      int n = a.intArg(0);
      if (n < minIgnore || n > maxIgnore) return false;
      ignored = n; stage = 3; return true;
    }
    private String rollTitle() {
      switch (type) {
        case RANGED: return "roll.ranged"; case BATTLE_BACK: return "roll.battleBack"; case ARCHERS: return "roll.firstStrike";
        case EVADE: return "roll.evade"; case BONUS: return "roll.bonus"; default: return "roll.close";
      }
    }

    /** Battle dice for this strike (rule book 10, 11, 16; card bonuses after the terrain maximum). */
    int dice(Game g, Piece a, Piece d) {
      int n;
      if (!close()) n = Math.max(1, a.rangedDice() - (a.moved > 0 ? 1 : 0));   // NEP.Q25: one fewer die after moving
      else n = (type == Type.BATTLE_BACK || (type == Type.ARCHERS && !attackDice)) ? a.kind.battleBack : a.kind.cc;
      if (close()) {
        if (g.attachedLeader(a) != null) n++;   // the flagship's extra die, battle back included (NEP.Q9)
        if (a.marines) n++;                     // Marines (NEP.CW, NEP.Q11)
        if (a.transport) n++;                   // an attached transport (NEP.Q8)
      }
      // Command card dice add to the maximum (only in the ordered side's own battles)
      if (a.side == g.active && (type == Type.CLOSE || type == Type.BONUS || type == Type.RANGED || type == Type.EVADE) && !g.oneUnit(a)) {
        Card ac = g.cardOf(a);
        if (ac == Card.BOARDING && type != Type.BONUS && close()) n += a.corvus ? 2 : 1;   // NEP.U2: +1, +2 in total with a Corvus
        if (ac == Card.MOUNTED_CHARGE && close() && a.ordered && (a.kind.mounted() || a.hoplite)) n += 1;   // hoplites too
        n += a.extraDice;   // Neptune's Wrath
      }
      return Math.max(1, n - g.squalls);   // Squall: -1 die each, minimum 1 (NEP.Q18)
    }
    /** Caltrops (option CALTROPS:side): that side's light foot evading a mounted attacker strews caltrops. */
    private boolean caltrops(Game g, Piece a, Piece d) {
      return false;   // CCA caltrops: not at sea
    }
    /** Sword hits the defender may ignore: its own (chariots, cataphracts, elephants) and its foot defences (camp, rampart). */
    private int swordIgnores(Game g, Piece a, Piece d) {
      int n = d.kind.ignoresSwords();
      if (d.kind.foot && footCover(g, a, d)) n++;
      if (d.specialSword(g) && close()) n++;
      if (close() && g.ownLaager(d)) n++;   // a foot unit in its own wagon laager disregards one sword
      if (close() && g.wall(d.hex)) n++;      // a unit defending on a scalable wall disregards one sword
      return n;
    }
    /** Hits on leader helmets: a friendly leader attached or adjacent (not for elephants); the Sacred Band always. */
    private boolean leaderHelmets(Game g, Piece a) {
      return false;   // Neptune: no leader face on the dice; leaders are hit only by the casualty check (NEP.Q23)
    }
    /** Foot cover: a fortified camp, or a rampart side between the defender and the attack. */
    private boolean footCover(Game g, Piece a, Piece d) {
      Terrain t = g.board.terrain(d.hex);
      if (t == Terrain.CAMP) return true;
      if (g.board.hasRamparts(d.hex)) {
        if (Board.distance(a.hex, d.hex) == 1) return g.board.rampartsBetween(d.hex, a.hex);
        return g.board.rampartsBetween(d.hex, towards(g, d.hex, a.hex));
      }
      return false;
    }
    /** Flags the target may ignore (rule book 12, Bolster Morale): cumulative. */
    private int bolster(Game g, Piece a, Piece d) {
      if (close() && g.elephantFright(d, a)) return 0;   // 116 Heraclea: Fright at First Sight
      int n = 0;
      boolean el = d.kind.elephant();
      if (!el && g.attachedLeader(d) != null) n++;
      if (!el) {
        int sup = 0;
        for (Hex h : g.board.neighbours(d.hex)) { Piece u = g.unitAt(h), l = g.leaderAt(h); if ((u != null && u.side == d.side) || (u == null && l != null && l.side == d.side)) sup++; }
        if (sup >= 2) n++;
      }
      Terrain t = g.board.terrain(d.hex);
      if (d.kind.foot && (t == Terrain.BRIDGE || footCover(g, a, d))) n++;
      if (d.kind.fullStrengthBonus() && seq.full(d)) n++;
      if (el && close() && a.kind.horse()) n++;
      if (d.specialFlag()) n++;
      n += d.kind.ignoresFlags();   // Super Heavy Ships ignore 1 flag; stacks with leader and support (NEP.Q7)
      if (g.ownLaager(d)) n++;   // ... and one flag (Close and Ranged Combat)
      if (g.wall(d.hex)) n++;    // a unit defending on a scalable wall may disregard one flag
      return n;
    }
  }

  /** The neighbour of h nearest the line to another hex (the hexside a ranged attack comes through). */
  static Hex towards(Game g, Hex h, Hex far) {
    double[] a = Board.centre(h), b = Board.centre(far);
    Hex best = null; double bd = 1e9;
    for (Hex n : g.board.neighbours(h)) {
      double[] c = Board.centre(n);
      double ang = Math.abs(Math.atan2(b[1] - a[1], b[0] - a[0]) - Math.atan2(c[1] - a[1], c[0] - a[0]));
      if (ang > Math.PI) ang = 2 * Math.PI - ang;
      if (ang < bd) { bd = ang; best = n; }
    }
    return best;
  }

  /** Battle dice an elephant rolls against a target. */
  static int elephantDice(Kind target) { return Types.elephantDice(target); }

  // =============================================================== leader casualty checks

  /** Attached leader: two dice (two helmets hit) when his unit loses blocks; one die (a helmet) when it is eliminated. */
  static void leaderCheck(Game g, Seq seq, Piece l, boolean unitEliminated) {
    if (l == null || l.gone) return;
    if (!unitEliminated && seq != null && !seq.checked.add(l.id)) return;
    // one leader casualty check per combat sequence (Leader FAQ 7): a leader already checked just evades when his unit goes
    if (unitEliminated && seq != null && !seq.checked.add(l.id)) { if (g.phase != Phase.OVER) g.push(new LeaderEvade(l.id)); return; }
    if (g.phase != Phase.OVER) g.push(new LeaderCheck(l.id, unitEliminated));
  }
  /**
   * A leader casualty check waits for its roll, so the players see it happen: the other side rolls (Mark, 3 Nov 2026),
   * by a button or a click on the leader (in solo, the solo player).
   */
  static final class LeaderCheck implements Game.Proc {
    final int leader; final boolean unitEliminated; boolean asked;
    LeaderCheck(int leader, boolean unitEliminated) { this.leader = leader; this.unitEliminated = unitEliminated; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (asked || l.gone) return null;
      Decision d = g.dec(Decision.Kind.LEADER_CHECK, l.side.other(), unitEliminated ? "prompt.leaderCheck1" : "prompt.leaderCheck2", Msg.p(l));
      d.subject = l.id; d.pieces.add(l.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.ROLL) return false;
      asked = true;
      rollLeaderCheck(g, g.piece(leader), unitEliminated);
      return true;
    }
  }
  static void rollLeaderCheck(Game g, Piece l, boolean unitEliminated) {
    // Neptune: two dice, the leader is lost on two swords (rules, Leader Casualty Checks). A leader whose ship is
    // eliminated goes down with it (Game.eliminate), so no check is made then.
    List<Face> f = g.rollDice(2);
    int swords = 0; for (Face x : f) if (x == Face.SWORD) swords++;
    boolean hit = swords >= 2;
    Game.Roll r = g.showRoll(l.side.other(), Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id);
    r.hitFaces = EnumSet.of(Face.SWORD); r.hits = hit ? 1 : 0;   // results recording: swords hit (two dice, needing two)
    r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
    g.log("log.leaderCheck", Msg.p(l), Msg.dice(f));
    if (hit) { g.eliminate(l, null); return; }
    if (unitEliminated && g.phase != Phase.OVER) g.push(new LeaderEvade(l.id));
  }

  /** Entering a shoal (NEP.Q3): the opponent rolls 2 dice; each sword sinks a block. No leader casualty check (a loss
   *  that is not from enemy action, NEP.Q23). */
  static void shoalCheck(Game g, Piece p) {
    if (p == null || p.gone || p.isLeader()) return;
    List<Face> f = g.rollDice(2);
    int swords = 0; for (Face x : f) if (x == Face.SWORD) swords++;
    Game.Roll r = g.showRoll(p.side.other(), Msg.of("roll.shoal"), f, p.id);
    r.hitFaces = EnumSet.of(Face.SWORD); r.hits = swords;
    g.log("log.shoalCheck", Msg.p(p), Msg.dice(f));
    if (swords > 0) { r.result = Msg.of("result.hits", swords, 0); g.removeBlocks(p, swords, null); }
    else r.result = Msg.of("result.none");
  }
  // =============================================================== Ram and Diekplus dice (NEP.R.RAM, NEP.R.DIEK)

  /** Ram or Diekplus dice: the striking ship's blocks (Diekplus: 1 per 2, rounded up, NEP.Q24), +1 flagship (NEP.Q9),
   *  +1 Neptune's Wrath (NEP.U7), -1 per Squall, at least 1 (NEP.Q18). */
  static int strikeDice(Game g, Piece a, boolean diekplus) {
    int n = diekplus ? (a.blocks + 1) / 2 : a.blocks;
    if (g.attachedLeader(a) != null) n++;
    if (a.side == g.active && !g.oneUnit(a)) n += a.extraDice;
    return Math.max(1, n - g.squalls);
  }
  /**
   * One ship's ram roll against another: each Ram face hits. A heavier class ignores 1 hit from a lighter class; a
   * Super Heavy Ship then has the remaining hits re-rolled, only Heavy faces counting (NEP.Q10). Returns the hits.
   */
  static int ramRoll(Game g, Piece a, Piece d) {
    List<Face> f = g.rollDice(strikeDice(g, a, false));
    int hits = 0; for (Face x : f) if (x == Face.RAM) hits++;
    Game.Roll r = g.showRoll(a.side, Msg.of("roll.ram", Msg.p(a), Msg.p(d)), f, d.id);
    r.hitFaces = EnumSet.of(Face.RAM);
    g.log("log.ramRoll", Msg.p(a), Msg.dice(f), hits);
    if (hits > 0 && d.kind.shipClass() > a.kind.shipClass()) { hits--; g.log("log.ramIgnored", Msg.p(d)); }   // a heavier class ignores 1
    r.hits = hits; r.result = Msg.of("result.hits", hits, 0);
    if (hits > 0 && d.kind == Kind.SHS) {
      List<Face> rr = g.rollDice(hits);
      int heavy = 0; for (Face x : rr) if (x == Face.HEAVY) heavy++;
      Game.Roll r2 = g.showRoll(a.side, Msg.of("roll.ramReroll", Msg.p(d)), rr, d.id);
      r2.hitFaces = EnumSet.of(Face.HEAVY); r2.hits = heavy; r2.result = Msg.of("result.hits", heavy, 0);
      g.log("log.ramReroll", Msg.p(d), Msg.dice(rr), heavy);
      hits = heavy;
    }
    return hits;
  }
  /** A Diekplus: dice on the ship passed, Ram faces hit, no class ignore or re-roll (NEP.Q10), no evade and no battle
   *  back; a leader casualty check on its losses (NEP.Q23). */
  static void diekplusRoll(Game g, Piece a, Piece d) {
    List<Face> f = g.rollDice(strikeDice(g, a, true));
    int hits = 0; for (Face x : f) if (x == Face.RAM) hits++;
    Game.Roll r = g.showRoll(a.side, Msg.of("roll.diekplus", Msg.p(a), Msg.p(d)), f, d.id);
    r.hitFaces = EnumSet.of(Face.RAM); r.hits = hits; r.result = Msg.of("result.hits", hits, 0);
    g.log("log.ramRoll", Msg.p(a), Msg.dice(f), hits);
    Piece led = g.attachedLeader(d);
    int lost = g.removeBlocks(d, hits, null);
    if (lost > 0 && !d.gone && led != null && g.phase != Phase.OVER) leaderCheck(g, null, led, false);
  }
  /** Ramming with Masts or Sails up: the marker is lost for good and the ship takes 1 hit, after the ram (NEP.U12). */
  static void mastsHit(Game g, Piece p) {
    if (p.gone || p.sails == null || p.kind.transport()) return;
    p.sails = null;
    g.log("log.mastsLost", Msg.p(p));
    g.removeBlocks(p, 1, null);   // a 1-block ship sinks itself: the opponent gains the banner
  }
  /** May this ship evade a ram: a lighter class than the rammer (NEP.Q22), not a Transport or a ship towing one, with
   *  room to evade. */
  static boolean canEvadeRam(Game g, Piece d, Piece a) {
    if (d.kind.transport() || d.transport || d.kind.shipClass() >= a.kind.shipClass()) return false;
    return !evadeSteps(g, d, d.hex).isEmpty();
  }
  /** May this ship answer a ram with Reinforced Rams (NEP.U4): not a Transport or a ship towing one. */
  static boolean canReinforce(Game g, Piece d) { return !d.kind.transport() && !d.transport; }

  /**
   * A ram (NEP.R.RAM): the target may evade (a lighter class), answer with Reinforced Rams (both ram at once, NEP.U4) or
   * stand; then the dice; a ship left empty is entered by the rammer, which stops; Masts or Sails cost the rammer a
   * hit (NEP.U12). Leader casualty checks on ram losses (NEP.Q23).
   */
  static final class Ram implements Game.Proc {
    final int att, def; int stage; boolean reinforced; Hex defHex;
    Ram(int att, int def) { this.att = att; this.def = def; }
    private List<String> responses(Game g, Piece a, Piece d) {
      List<String> o = new ArrayList<>(); o.add("STAND");
      if (canEvadeRam(g, d, a)) o.add("EVADE");
      if (canReinforce(g, d) && g.mayHold(d.side, Card.REINFORCED_RAMS)) o.add("RRAMS");   // (hidden hands: while a hidden card may be one)
      return o;
    }
    /** As for Archers: ask whenever the defender could hold the card as far as both players can see (discards and play only). */
    private boolean pause(Game g, Piece a, Piece d) {
      if (!g.options.contains("FS_PAUSE") || g.solo != null || g.hands.get(d.side).isEmpty() || !canReinforce(g, d)) return false;
      boolean known = g.options.contains(KNOWN_CARDS);
      int n = known && g.board.isEpic() ? Card.REINFORCED_RAMS.epicCount : Card.REINFORCED_RAMS.count;
      for (Card c : g.discard) if (c == Card.REINFORCED_RAMS) n--;
      if (!known) for (Card c : g.hands.get(a.side)) if (c == Card.REINFORCED_RAMS) n--;   // games before 0.0.90 keep their count
      if (known && g.epic != null) { for (Card c : g.epic.playedCards) if (c == Card.REINFORCED_RAMS) n--; }
      else if (g.played == Card.REINFORCED_RAMS) n--;
      return n > 0;
    }
    @Override public Decision run(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      switch (stage) {
        case 0: {
          if (a.gone || d.gone) return null;
          defHex = d.hex;
          List<String> o = responses(g, a, d);
          if (o.size() > 1 || pause(g, a, d) || g.confirmRolls()) {   // Confirmed rolls: the target always confirms
            stage = 1;
            Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respondRam", Msg.p(d), Msg.p(a));
            dd.options.addAll(o); dd.subject = d.id;
            return dd;
          }
          stage = 2; return run(g);
        }
        case 1: return null;   // (answered through accept)
        case 2: {
          stage = 4;
          if (a.gone || d.gone) return null;
          Piece al = g.attachedLeader(a), dl = g.attachedLeader(d);
          int onD = ramRoll(g, a, d), onA = reinforced ? ramRoll(g, d, a) : 0;
          g.holdVictory = reinforced;   // Reinforced Rams: the losses are taken together; both at the last banner is a draw (NEP.U4)
          int lostD, lostA;
          try { lostD = g.removeBlocks(d, onD, null); lostA = g.removeBlocks(a, onA, null); }
          finally { g.holdVictory = false; }
          g.checkVictory();
          if (g.phase == Phase.OVER) return null;
          int before = g.procs.size();
          if (lostA > 0 && !a.gone && al != null) leaderCheck(g, null, al, false);
          if (lostD > 0 && !d.gone && dl != null) leaderCheck(g, null, dl, false);
          if (g.procs.size() > before) return null;   // the checks wait for their rolls; then on
          return run(g);
        }
        case 3: {   // the target evaded: the rammer enters the hex it left and stops (NEP.R.RAM)
          stage = 9;
          if (!a.gone && defHex != null && g.unitAt(defHex) == null && (g.leaderAt(defHex) == null || g.leaderAt(defHex) == g.attachedLeader(a))) Moves.enter(g, a, defHex);
          return null;
        }
        case 4: {
          stage = 9;
          if (g.phase == Phase.OVER) return null;
          if (d.gone && !a.gone && g.unitAt(defHex) == null) Moves.enter(g, a, defHex);   // the rammer takes the emptied hex and stops
          if (g.phase == Phase.OVER) return null;
          g.holdVictory = reinforced;
          try { mastsHit(g, a); if (reinforced) mastsHit(g, d); }
          finally { g.holdVictory = false; }
          g.checkVictory();
          return null;
        }
        default: return null;
      }
    }
    @Override public boolean accept(Game g, Action x) {
      if (stage != 1 || x.type != Action.Type.RESPOND) return false;
      Piece a = g.piece(att), d = g.piece(def);
      String o = x.arg(0);
      if (!g.decision.options.contains(o)) return false;
      if (o.equals("EVADE")) {
        g.log("log.evadesRam", Msg.p(d));   // the ram misses: no dice against the evader (NEP.Q22)
        stage = 3; g.push(new EvadeMove(d.id));
        return true;
      }
      if (o.equals("RRAMS")) {
        g.need(g.hands.get(d.side).contains(Card.REINFORCED_RAMS), "err.cardNotInHand"); g.hands.get(d.side).remove(Card.REINFORCED_RAMS); g.discard.add(Card.REINFORCED_RAMS); g.firstStrikeDraws.add(d.side);   // draws first
        reinforced = true;
        g.log("log.reinforcedRams", d.side, Msg.p(d));
        stage = 2;
        if (g.confirmRolls()) g.push(new Confirm(a.side, d.id, a.id, ramDiceOf(g, d), "prompt.seeRamBack", "SEEN"));   // Confirmed rolls: the rammer sees the ram back coming
        return true;
      }
      stage = 2;
      return true;
    }
  }

  /** An enemy ship with a Corvus is adjacent (NEP.U13: no Momentum Advance; Corvus freeing comes with 0.0.5). */
  static boolean adjacentEnemyCorvus(Game g, Piece p) {
    if (p.hex == null) return false;
    for (Hex n : g.board.neighbours(p.hex)) { Piece e = g.unitAt(n); if (e != null && e.side != p.side && e.corvus) return true; }
    return false;
  }

  /** Entering a marsh: one die; the unit's symbol costs a block, a helmet eliminates a lone leader. */
  static void marshCheck(Game g, Piece p, Msg title) {
    if (p.gone) return;
    Face f = g.rollDie();
    Game.Roll r = g.showRoll(p.side.other(), Msg.of("roll.marsh"), Collections.singletonList(f), p.id);
    g.log("log.marshCheck", Msg.p(p), Msg.dice(Collections.singletonList(f)));
    if (p.isLeader()) {
      if (f == Face.RAM) { r.result = Msg.of("result.leaderHit"); g.eliminate(p, null); } else r.result = Msg.of("result.none");
      return;
    }
    if (f.weight() == p.kind.weight) {
      r.result = Msg.of("result.hits", 1, 0);
      Piece l = g.attachedLeader(p);
      g.removeBlocks(p, 1, null);
      if (l != null) leaderCheck(g, null, l, p.gone);
    } else r.result = Msg.of("result.none");
  }

  // =============================================================== retreat

  static boolean riverBehind(Game g, Piece u) {
    for (Hex n : g.board.rearNeighbours(u.hex, u.side)) if (g.board.terrain(n) == Terrain.RIVER) return true;
    return false;
  }
  /** A unit retreats hex by hex toward its own side (rule book 12); unfulfilled hexes cost a block each. */
  static final class Retreat implements Game.Proc {
    final Seq seq; final int unit; int left; boolean started;
    Retreat(Seq seq, int unit, int hexes) { this.seq = seq; this.unit = unit; left = hexes; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unit);
      if (u.gone) return null;
      if (!started) { started = true; g.log("log.mustRetreat", Msg.p(u), left); }
      while (left > 0) {
        List<Hex> opts = bestSteps(g, u, u.hex, left);
        if (opts.isEmpty()) {
          Piece l = g.attachedLeader(u);
          g.log("log.retreatBlocked", Msg.p(u), left);
          if (g.option("REAR_CUT:" + u.side) && u.hex.r == g.board.baselineRow(u.side)) { g.log("log.rearCut", Msg.p(u)); left = u.blocks; }   // 214: Pompey behind the Slave army
          else if (g.option("RIVER_CUT:" + u.side) && (u.hex.r == g.board.baselineRow(u.side) || riverBehind(g, u))) { g.log("log.rearCut", Msg.p(u)); left = u.blocks; }   // 423: into the river or off the battlefield
          int lost = g.removeBlocks(u, left, null);
          left = 0;
          if (g.phase == Phase.OVER) return null;
          if (l != null && lost > 0) leaderCheck(g, seq, l, u.gone);
          return null;
        }
        if (opts.size() > 1) {
          Decision d = g.dec(Decision.Kind.RETREAT, u.side, "prompt.retreat", Msg.p(u), left);
          d.hexes.addAll(opts); d.subject = u.id;
          return d;
        }
        step(g, u, opts.get(0));
        if (u.gone || g.phase == Phase.OVER) return null;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RETREAT) return false;
      Piece u = g.piece(unit);
      Hex h = Board.parse(a.arg(0));
      if (!bestSteps(g, u, u.hex, left).contains(h)) return false;
      step(g, u, h);
      return true;
    }
    private void step(Game g, Piece u, Hex h) {
      Piece l = g.attachedLeader(u), lone = g.leaderAt(h);
      Hex from = u.hex;
      u.hex = h; if (l != null) l.hex = h;
      left--;
      g.log("log.retreats", Msg.p(u), from, h);
      if (lone != null && lone != l) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(u)); left = 0; }
      if (g.board.terrain(h) == Terrain.MARSH) marshCheck(g, u, Msg.of("roll.marsh"));
    }
  }
  /** Retreat steps that fulfil as much of the retreat as possible (a path without losses must be taken when there is one). */
  /** Start option (games from 0.0.43): flags a retreat would cost are ignored without asking (core FlagIgnore, standard
   *  "Flags a blocked retreat would cost are ignored by themselves"). */
  public static final String AUTO_IGNORE = "AUTO_IGNORE";
  /** Start option (games from 0.0.54): Mark's rule (29 Dec 2026, core v0.152.0): the fewest free flags that lose no more
   *  blocks than ignoring all it may are ignored without asking, then the ship retreats as far as is free; where a full
   *  retreat costs nothing, ignoring is the player's choice. */
  public static final String FEWEST_IGNORE = "FEWEST_IGNORE";
  /** How many of left hexes of retreat unit u can make from where it stands (left: the whole retreat). */
  static int retreatRoom(Game g, Piece u, int left) {
    if (left <= 0 || u.hex == null) return 0;
    int best = 0;
    for (Hex n : evadeSteps(g, u, u.hex)) best = Math.max(best, 1 + reach(g, u, n, left - 1));
    return best;
  }
  static List<Hex> bestSteps(Game g, Piece u, Hex from, int left) {
    List<Hex> steps = evadeSteps(g, u, from);
    int best = -1; List<Hex> out = new ArrayList<>();
    for (Hex h : steps) {
      int v = reach(g, u, h, left - 1) + 1;
      if (v > best) { best = v; out.clear(); }
      if (v == best) out.add(h);
    }
    return out;
  }
  /** Hexes of retreat that can still be made from h (a lone friendly leader ends the retreat in full). */
  private static int reach(Game g, Piece u, Hex h, int left) {
    if (left <= 0) return 0;
    Piece l = g.leaderAt(h); if (l != null && l.side == u.side && l != g.attachedLeader(u)) return left;
    int best = 0;
    for (Hex n : evadeSteps(g, u, h)) best = Math.max(best, 1 + reach(g, u, n, left - 1));
    return best;
  }

  // =============================================================== unit evade

  /** An evading unit moves 2 hexes toward its own side (1 only if that is all it can do). A war machine then leaves. */
  static final class EvadeMove implements Game.Proc {
    final int unit; int done; boolean finished;
    EvadeMove(int unit) { this.unit = unit; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unit);
      if (u.gone) return null;
      while (done < 2) {
        List<Hex> opts = new ArrayList<>();
        for (Hex h : evadeSteps(g, u, u.hex)) {
          if (done == 0) { Piece l = g.leaderAt(h); boolean stop = l != null && l != g.attachedLeader(u); if (stop || !evadeSteps(g, u, h).isEmpty()) opts.add(h); }
          else opts.add(h);
        }
        if (opts.isEmpty() && done == 0) opts.addAll(evadeSteps(g, u, u.hex));   // only one hex possible
        if (opts.isEmpty() || u.gone) break;
        if (opts.size() > 1) { Decision d = g.dec(Decision.Kind.EVADE, u.side, "prompt.evade", Msg.p(u)); d.hexes.addAll(opts); d.subject = u.id; return d; }
        if (step(g, u, opts.get(0))) done = 2;
        if (u.gone || g.phase == Phase.OVER) return null;
      }
      if (finished) return null;
      finished = true;
      finish(g, u);
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RETREAT) return false;
      Piece u = g.piece(unit); Hex h = Board.parse(a.arg(0));
      if (!g.decision.hexes.contains(h)) return false;
      if (step(g, u, h)) done = 2;
      return true;
    }
    /** One evade step; true when it ends the evade (a lone friendly leader joins the unit). */
    private boolean step(Game g, Piece u, Hex h) {
      Piece l = g.attachedLeader(u), lone = g.leaderAt(h);
      Hex from = u.hex; u.hex = h; if (l != null) l.hex = h; done++;
      g.log("log.evadeStep", Msg.p(u), from, h);
      if (g.board.terrain(h) == Terrain.MARSH) marshCheck(g, u, Msg.of("roll.marsh"));
      if (lone != null && lone != l) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(u)); return true; }
      return false;
    }
    private void finish(Game g, Piece u) {
      if (u.gone || !u.kind.warMachine()) return;
      g.removeNoBanner(u, "log.crewEscapes");   // an attached leader stays in the hex, alone
    }
  }

  // =============================================================== leader evade and escape

  /** A leader evades 1, 2 or 3 hexes toward his own side, or off it; through enemy units he must escape (rule book 13). */
  static final class LeaderEvade implements Game.Proc {
    final int leader;
    LeaderEvade(int leader) { this.leader = leader; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (l.gone) return null;
      Map<Hex, List<Hex>> dests = new LinkedHashMap<>(); List<Hex> offPath = new ArrayList<>();
      paths(g, l, l.hex, new ArrayList<>(), dests, offPath);
      if (dests.isEmpty() && offPath.isEmpty()) { g.log("log.leaderCannotEvade", Msg.p(l)); g.eliminate(l, null); return null; }
      Decision d = g.dec(Decision.Kind.LEADER_RETREAT, l.side, "prompt.leaderEvade", Msg.p(l));
      d.hexes.addAll(dests.keySet()); if (!offPath.isEmpty()) d.options.add("OFF"); d.subject = l.id;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.LEADER_RETREAT) return false;
      Piece l = g.piece(leader);
      Map<Hex, List<Hex>> dests = new LinkedHashMap<>(); List<Hex> offPath = new ArrayList<>();
      paths(g, l, l.hex, new ArrayList<>(), dests, offPath);
      boolean off = "OFF".equals(a.arg(0));
      List<Hex> path = off ? offPath : dests.get(Board.parse(a.arg(0)));
      if (path == null || (off && offPath.isEmpty())) return false;
      g.procs.pop();
      Hex from = l.hex;
      for (Hex h : path) {
        Piece e = g.unitAt(h);
        l.hex = h;
        if (e != null && e.side != l.side) {
          int n = escapeDice(e);
          List<Face> f = g.rollDice(n);
          boolean hit = f.contains(Face.RAM);
          Game.Roll r = g.showRoll(e.side, Msg.of("roll.escape", Msg.p(l)), f, l.id);
          r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
          g.log("log.escape", Msg.p(l), Msg.p(e), Msg.dice(f));
          if (hit) { g.eliminate(l, null); return true; }
        } else if (e == null && g.board.terrain(h) == Terrain.MARSH) {
          marshCheck(g, l, Msg.of("roll.marsh"));
          if (l.gone) return true;
        }
      }
      if (off) { g.removeNoBanner(l, "log.leaderOff"); return true; }
      g.log("log.leaderEvades", Msg.p(l), from, l.hex);
      Piece u = g.unitAt(l.hex);
      if (u != null) g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      return true;
    }
    /** Destinations and, for each, the path with the fewest escapes; the shortest path off the battlefield. */
    private static void paths(Game g, Piece l, Hex h, List<Hex> path, Map<Hex, List<Hex>> dests, List<Hex> offPath) {
      if (path.size() >= 3) return;
      List<Hex> rear = g.board.rearNeighbours(h, l.side);
      if (g.board.isBaseline(h, l.side) && (offPath.isEmpty() || escapes(g, l, path) < escapes(g, l, offPath))) { offPath.clear(); offPath.addAll(path); if (offPath.isEmpty()) offPath.add(h); }
      for (Hex n : rear) {
        if (g.board.impassable(n)) continue;
        Piece u = g.unitAt(n), ld = g.leaderAt(n);
        List<Hex> p2 = new ArrayList<>(path); p2.add(n);
        boolean enemy = (u != null && u.side != l.side) || (u == null && ld != null && ld.side != l.side);
        boolean friendLeader = ld != null && ld.side == l.side && ld != l;
        if (!enemy && !friendLeader) {
          List<Hex> cur = dests.get(n);
          if (cur == null || escapes(g, l, p2) < escapes(g, l, cur)) dests.put(n, p2);
        }
        paths(g, l, n, p2, dests, offPath);
      }
    }
    private static int escapes(Game g, Piece l, List<Hex> p) { int n = 0; for (Hex h : p) { Piece u = g.unitAt(h); if (u != null && u.side != l.side) n += 10 + escapeDice(u); } return n; }
    /** An escaping leader faces the dice the unit rolls when it attacks (Leader FAQ): full-strength warriors 4, barbarian chariots 3. */
    static int escapeDice(Piece e) { return e.kind.elephant() ? 1 : e.kind.cc + (e.kind.fullStrengthBonus() && e.full() ? 1 : 0); }
  }

  // =============================================================== elephants

  /** Elephant Rampage: two dice against every unit and lone leader next to the retreating elephant, friend or foe. */
  static final class Rampage implements Game.Proc {
    final int el; final Side causer; boolean done;
    Rampage(int el, Side causer) { this.el = el; this.causer = causer; }
    @Override public Decision run(Game g) {
      if (done) return null;
      done = true;
      Piece e = g.piece(el);
      if (e.gone) return null;
      g.log("log.rampage", Msg.p(e));
      List<Piece> victims = new ArrayList<>();
      for (Hex h : g.board.neighbours(e.hex)) { Piece u = g.unitAt(h); if (u != null) victims.add(u); else { Piece l = g.leaderAt(h); if (l != null) victims.add(l); } }
      // the side that caused the rampage settles the order: the elephant's own side first
      victims.sort(Comparator.comparingInt(p -> p.side == causer ? 1 : 0));
      List<Integer> evaders = new ArrayList<>();
      for (Piece v : victims) {
        if (v.gone || g.phase == Phase.OVER) continue;
        List<Face> f = g.rollDice(2);
        Game.Roll r = g.showRoll(v.side.other(), Msg.of("roll.rampage", Msg.p(v)), f, v.id);
        g.log("log.rampageRoll", Msg.p(v), Msg.dice(f));
        if (v.isLeader()) {
          if (f.contains(Face.RAM)) { r.result = Msg.of("result.leaderHit"); g.eliminate(v, null); }
          else { r.result = Msg.of("result.leaderMissed"); evaders.add(v.id); }
          continue;
        }
        int hits = 0; for (Face x : f) if (x.weight() == v.kind.weight) hits++;
        r.result = Msg.of("result.hits", hits, 0);
        if (hits > 0) {
          Piece l = g.attachedLeader(v);
          g.removeBlocks(v, hits, null);
          if (l != null && g.phase != Phase.OVER) leaderCheck(g, null, l, v.gone);
        }
      }
      for (int id : evaders) if (!g.piece(id).gone) g.push(new LeaderEvade(id));
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  /** An elephant's retreat (1 hex per flag): blocked by units or a lone enemy leader, they lose the blocks instead. */
  static final class ElephantRetreat implements Game.Proc {
    final Seq seq; final int el, causer; int left; boolean started;
    ElephantRetreat(Seq seq, int el, int causer, int hexes) { this.seq = seq; this.el = el; this.causer = causer; left = hexes; }
    @Override public Decision run(Game g) {
      Piece e = g.piece(el);
      if (e.gone) return null;
      if (!started) { started = true; g.log("log.mustRetreat", Msg.p(e), left); }
      while (left > 0) {
        List<Hex> opts = evadeSteps(g, e, e.hex);
        if (opts.isEmpty()) { blocked(g, e); return null; }
        if (opts.size() > 1) { Decision d = g.dec(Decision.Kind.RETREAT, e.side, "prompt.retreat", Msg.p(e), left); d.hexes.addAll(opts); d.subject = e.id; return d; }
        step(g, e, opts.get(0));
        if (e.gone || g.phase == Phase.OVER) return null;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RETREAT) return false;
      Piece e = g.piece(el); Hex h = Board.parse(a.arg(0));
      if (!evadeSteps(g, e, e.hex).contains(h)) return false;
      step(g, e, h);
      return true;
    }
    private void step(Game g, Piece e, Hex h) {
      Piece l = g.attachedLeader(e), lone = g.leaderAt(h);
      Hex from = e.hex; e.hex = h; if (l != null) l.hex = h; left--;
      g.log("log.retreats", Msg.p(e), from, h);
      if (lone != null && lone != l) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(e)); left = 0; }
      if (g.board.terrain(h) == Terrain.MARSH) marshCheck(g, e, Msg.of("roll.marsh"));
    }
    private void blocked(Game g, Piece e) {
      List<Piece> inPath = new ArrayList<>(); List<Piece> leaders = new ArrayList<>();
      for (Hex h : g.board.rearNeighbours(e.hex, e.side)) {
        if (!g.board.onBoard(h)) continue;
        Piece u = g.unitAt(h), l = g.leaderAt(h);
        if (u != null) inPath.add(u); else if (l != null && l.side != e.side) leaders.add(l);
      }
      int k = left; left = 0;
      if (inPath.isEmpty() && leaders.isEmpty()) {   // the battlefield edge or impassable terrain: the elephant loses the blocks
        g.log("log.retreatBlocked", Msg.p(e), k);
        Piece l = g.attachedLeader(e);
        int lost = g.removeBlocks(e, k, null);
        if (l != null && lost > 0 && g.phase != Phase.OVER) leaderCheck(g, seq, l, e.gone);
        return;
      }
      g.log("log.elephantBlocked", Msg.p(e), k);
      g.holdVictory = true;
      try {
        for (Piece l : leaders) g.eliminate(l, null);
        for (Piece u : inPath) { Piece l = g.attachedLeader(u); g.removeBlocks(u, k, null); if (l != null && !l.gone) leaderCheck(g, null, l, u.gone); }
      } finally { g.holdVictory = false; }
      g.checkVictory();
    }
  }
}
