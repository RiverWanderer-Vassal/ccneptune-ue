// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccnepue.engine.Board.*;
import ccnepue.engine.Game.Phase;
import ccnepue.engine.Types.*;
import java.util.*;

/** Movement (Neptune rules, "Move"; terrain). Each ordered ship makes one move, chosen by its destination, or a move
 *  that ends in a ram, or a move through an enemy ship (Diekplus) after which it may go on moving. */
final class Moves {
  private Moves() {}

  static void begin(Game g) {
    g.phase = Phase.MOVE;
    if (g.epic == null && g.effective == Card.BOARDING) { Combat.begin(g); return; }
    decision(g);
  }

  static void decision(Game g) {
    Piece c = continuing(g);
    if (c != null) {   // after a Diekplus the ship goes on moving (or rams, or stops) before any other ship moves (NEP.Q24)
      g.decision = g.dec(Decision.Kind.MOVE, g.active, "prompt.moveOn", Msg.p(c));
      g.decision.pieces.add(c.id); g.decision.subject = c.id; g.decision.canDecline = true;
      return;
    }
    g.decision = g.dec(Decision.Kind.MOVE, g.active, g.phase == Phase.MOVE2 ? "prompt.move2" : "prompt.move", g.active);
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && canMove(g, p) && (!destinations(g, p).isEmpty() || canExit(g, p) || !ramOptions(g, p).isEmpty() || !diekOptions(g, p).isEmpty())) g.decision.pieces.add(p.id);
    // nothing (more) to move: on at once only if nothing has moved yet; after a move the player ends the phase (Done)
    if (g.decision.pieces.isEmpty() && !anyMoved(g)) done(g);
  }
  static boolean anyMoved(Game g) {
    for (Piece p : g.pieces) if (p.side == g.active && (g.phase == Phase.MOVE2 ? p.secondMoveDone : p.moveDone)) return true;
    return false;
  }

  static void done(Game g) {
    for (Piece p : g.pieces) if (p.cont >= 0) { p.cont = -1; p.moveDone = true; }
    if (g.phase == Phase.MOVE2) { g.endTurn(); return; }
    Combat.begin(g);
  }

  /** Ordered and still free to move (an attached leader moves with his unit; a leader ordered to detach moves alone). */
  static boolean canMove(Game g, Piece p) {
    if (p.gone || p.side != g.active) return false;
    boolean second = g.phase == Phase.MOVE2;
    if (second ? p.secondMoveDone : p.moveDone) return false;
    if (p.leaderJoined || p.fixed) return false;
    Card pc = g.cardOf(p);
    if (!g.oneUnit(p) && pc == Card.BOARDING) return false;   // Boarding: no movement before close combat (NEP.U2)
    if (second && g.epic != null && (pc != Card.MOVE_FIRE_MOVE || g.oneUnit(p))) return false;   // Epic: only Move-Fire-Move units move again
    if (p.isLeader()) return false;   // leaders are flagships and never move alone (NEP.Q9)
    return p.ordered;
  }

  /**
   * Movement points for this move (NEP.R.MOVE): the type's allowance, Elite +1, Novice -1 (NEP.CW), a Leadership card +1
   * (Leadership Any Section and the Inspired Navarch cards, their fallback unit included: NEP.Q13), Ramming Speed +1
   * (NEP.U5), Swell -1 per card in play (NEP.Q18); never below 1 (NEP.Q18, NEP.U16). Metopon: 1 hex at most.
   */
  static int allowance(Game g, Piece p) {
    if (p.isLeader()) return 0;   // leaders are flagships: they move only with their ship (NEP.Q9)
    int m = p.kind.move + bonus(g, p);
    if (!g.oneUnit(p) && g.cardOf(p) == Card.METOPON) m = 1;
    return Math.max(1, m);
  }
  /** Movement points a unit may spend and still battle: Transports move or battle (NEP.Q8). */
  static int battleAllowance(Game g, Piece p) {
    if (p.kind.moveBattle == 0) return 0;
    if (!g.oneUnit(p) && g.cardOf(p) == Card.METOPON) return 1;
    return Math.max(1, p.kind.moveBattle + bonus(g, p));
  }
  /** The modifiers shared by both allowances. */
  static int bonus(Game g, Piece p) {
    int b = 0;
    if (p.elite) b++;
    if (p.novice) b--;
    if (p.transport && g.option("TOWING_SLOW")) b--;   // Ecnomus (Mark-McG 2020; Mark, 12 Nov 2026): towing a transport, 1 MP less
    Card c = g.cardOf(p);
    if (c != null && c.group == Card.Group.LEADERSHIP) b++;
    if (c == Card.RAMMING_SPEED && !g.oneUnit(p)) b++;
    b -= g.swells;
    return b;
  }

  /** May this unit pass through friendly units (light foot and auxilia on Order Light Troops and Move-Fire-Move)? */
  private static boolean passThrough(Game g, Piece p) {
    if (p.isLeader() || g.oneUnit(p)) return false;
    Card c = g.cardOf(p);
    return p.kind == Kind.LS && c == Card.ORDER_LIGHT;   // Order Light Ships: through friendly units (NEP.Q14)
  }

  /** Movement stops on entering this hex: shoals stop every ship (NEP.Q3). */
  /** Movement signs (core MoveSigns; as CCA): { the move ends there (a shoal), it could not battle after moving n
   *  hexes there }, read as move() reads them, with the ship (and its Leader) put there for the moment. */
  static boolean[] signs(Game g, Piece p, Hex to, int n) {
    boolean stop = n > 0 && stops(g, p, to);
    boolean bar = p.noBattle;
    if (!p.isLeader() && !bar && g.phase != Phase.MOVE2 && n > 0) {
      Piece led = g.attachedLeader(p); Hex from = p.hex, lh = led == null ? null : led.hex;
      try {
        p.hex = to; if (led != null) led.hex = to;
        Kind k = p.kind; Terrain t = g.board.terrain(to);
        bar = n > battleAllowance(g, p) || g.cardOf(p) == Card.RETIRE_REFORM && !g.oneUnit(p) || k.warMachine()
            || t == Terrain.FOREST && !k.forestFighter() || t == Terrain.BROKEN && k.mounted() && !g.option("DITCH")
            || g.option("STEEP_HILLS") && t == Terrain.HILL && from != null && g.board.terrain(from) != Terrain.HILL;
      } finally { p.hex = from; if (led != null) led.hex = lh; }
    }
    return new boolean[] { stop, !p.isLeader() && bar };
  }
  static boolean stops(Game g, Piece p, Hex h) {
    return g.board.terrain(h) == Terrain.BROKEN;
  }
  /** 223: a rampart is torn down when a unit of the side (option RAMPART_BREAK:side) occupies it. */
  static void tearRampart(Game g, Piece p, Hex h) {
    if (p.isLeader() || h == null || !g.board.hasRamparts(h) || !g.option("RAMPART_BREAK:" + p.side)) return;
    g.board.removeRamparts(h);
    g.log("log.rampartTorn", Msg.p(p), h);
  }
  static boolean enterable(Game g, Piece p, Hex h) {
    Terrain t = g.board.terrain(h);
    if (!g.board.onBoard(h) || g.board.impassable(h)) return false;
    if (!p.isLeader() && p.kind.mounted() && g.scenario.noMounted.contains(h)) return false;   // C3i11: Agathocles' tower
    if (g.wall(h) && !p.isLeader() && (p.kind.mounted() || p.kind.warMachine())) return false;   // scalable walls: no horse or war machine
    if (p.confine != null && !p.confine.contains(h)) return false;
    if (!p.isLeader() && p.kind.warMachine() && (t == Terrain.BROKEN || t == Terrain.MARSH)) return false;
    return true;
  }

  /** Legal destinations, with the number of hexes moved to reach each. */
  static Map<Hex, Integer> destinations(Game g, Piece p) {
    return destinations(g, p, p.cont >= 0 ? p.cont : allowance(g, p));
  }
  /** Legal destinations within max movement points. */
  static Map<Hex, Integer> destinations(Game g, Piece p, int max) { return destinations(g, p, max, null); }
  /** As above, noting in {@code prev} (when not null) the hex each hex was reached from. */
  static Map<Hex, Integer> destinations(Game g, Piece p, int max, Map<Hex, Hex> prev) {
    Map<Hex, Integer> out = new LinkedHashMap<>();
    if (max <= 0) return out;
    boolean leader = p.isLeader(), through = passThrough(g, p);
    Piece myLeader = leader ? null : g.attachedLeader(p);
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    if (p.hex == null) {   // a reserve entering: set onto an empty hex of the enemy baseline (the first hex of its move)
      Scenario.Reserve rv = p.reserve == null ? null : g.scenario.reserve(p.reserve);
      for (Hex e : entryHexes(g, p)) { dist.put(e, 1); out.put(e, 1); if (rv == null || !rv.stay) q.add(e); }   // 410: set on the baseline, no further
    } else { dist.put(p.hex, 0); q.add(p.hex); }
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d >= max) continue;
      if (d > 0 && stops(g, p, h)) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || !enterable(g, p, n)) continue;
        if (g.steepForestHill(n, h)) continue;   // 308: no climbing from the forest
        if (g.wall(n) && (d > 0 || p.hex == null)) continue;   // a scalable wall is climbed only from a hex next to it, at the start of the move
        Piece u = g.unitAt(n), l = g.leaderAt(n);
        if (leader) {
          if (u != null && u.side != p.side) continue;
          if (u == null && l != null && l.side != p.side) continue;
          dist.put(n, d + 1); if (prev != null) prev.put(n, h);
          boolean end = (l == null || l == p);   // may not end on another friendly leader
          if (end) out.put(n, d + 1);
          q.add(n);   // leaders move through friendly units and leaders
          continue;
        }
        if (u != null) {
          if (u.side == p.side && through && d + 1 < max && !(g.cardOf(p) == Card.PART_RANKS && u.ordered)) { dist.put(n, d + 1); if (prev != null) prev.put(n, h); q.add(n); }   // pass through, may not stop (Part Ranks: not through an ordered unit)
          continue;
        }
        if (l != null) {
          if (l.side != p.side) continue;
          if (myLeader == null) { dist.put(n, d + 1); if (prev != null) prev.put(n, h); out.put(n, d + 1); }   // joins a lone friendly leader and stops
          continue;
        }
        dist.put(n, d + 1); if (prev != null) prev.put(n, h); out.put(n, d + 1);
        if (g.option("STEEP_HILLS") && g.board.terrain(n) == Terrain.HILL && g.board.terrain(h) != Terrain.HILL) continue;   // 223: climbing a steep hill stops the unit
        if (g.wall(n)) continue;   // entering a scalable wall stops the unit
        q.add(n);
      }
    }
    if (p.hex != null) out.remove(p.hex);
    // Epic Retire and Reform: exactly 2 hexes toward the own baseline
    if (!leader && !g.oneUnit(p) && g.cardOf(p) == Card.RETIRE_REFORM && p.hex != null) out.keySet().removeIf(h -> (h.r - p.hex.r) * p.side.homeStep() != 2 || out.get(h) != 2);
    return out;
  }

  /** The legal way the ship would go to the hex within max movement points, hex by hex from where it is (as CCA UE's
   *  Moves.route), or null. */
  static List<Hex> route(Game g, Piece p, Hex to, int max) {
    if (p.hex == null || to == null) return null;
    if (to.equals(p.hex)) return new ArrayList<>(Collections.singletonList(to));
    Map<Hex, Hex> prev = new HashMap<>();
    if (!destinations(g, p, max, prev).containsKey(to)) return null;
    LinkedList<Hex> r = new LinkedList<>();
    for (Hex h = to; h != null && r.size() < 64; h = prev.get(h)) { r.addFirst(h); if (h.equals(p.hex)) return new ArrayList<>(r); }
    return null;
  }
  /** Adds a stretch to the ship's (and its Leader's) way this turn (Game.routes): on from where the last stretch ended,
   *  or afresh. A recording only. */
  static void trail(Game g, Piece p, List<Hex> way) {
    if (way == null || way.isEmpty()) return;
    List<Hex> had = g.routes.get(p.id);
    List<Hex> now = had != null && !had.isEmpty() && had.get(had.size() - 1).equals(way.get(0)) ? new ArrayList<>(had) : new ArrayList<>(way.subList(0, 1));
    now.addAll(way.subList(1, way.size()));
    g.routes.put(p.id, now);
    Piece led = g.attachedLeader(p); if (led != null) g.routes.put(led.id, new ArrayList<>(now));
  }

  /**
   * Why the rules refuse this ship the empty hex (core RulesNote, as CCA UE's whyNot): a "why.<key>[:n]" text read as
   * destinations() reads the move (NEP.R.MOVE), or null where the rules allow it or give no reason. Display only.
   */
  static String whyNot(Game g, Piece p, Hex h) {
    if (p == null || h == null || p.hex == null || h.equals(p.hex) || !g.board.onBoard(h)) return null;
    if (p.isLeader()) return "why.flagship";   // leaders are flagships (NEP.Q9)
    if (!p.ordered) return "why.notOrdered";
    if (!g.oneUnit(p) && g.cardOf(p) == Card.BOARDING) return "why.boardingNoMove";   // NEP.U2
    if (!canMove(g, p)) return null;
    if (!enterable(g, p, h)) return "why.terrain";
    if (g.unitAt(h) != null || g.leaderAt(h) != null && g.leaderAt(h).side != p.side) return "why.occupied";
    int max = p.cont >= 0 ? p.cont : allowance(g, p);
    Integer d = destinations(g, p, 99).get(h);
    if (d == null) return "why.blocked";
    if (d > max) return "why.far:" + max;
    return null;
  }

  /** Scenario exits: the unit may leave the battlefield over the enemy baseline (in the sections named) for banners. */
  static Scenario.Exit exitRule(Game g, Piece p) {
    for (Scenario.Exit x : g.scenario.exits) {
      if (x.side != p.side) continue;
      if (p.isLeader()) { if (x.leaders && g.isLoneLeader(p)) return x; continue; }
      if ((!x.footOnly || p.kind.foot) && (!x.mountedOnly || p.kind.mounted()) && (!x.fullOnly || p.blocks >= p.startBlocks)) return x;
    }
    return null;
  }
  static boolean canExit(Game g, Piece p) {
    Scenario.Exit x = exitRule(g, p);
    if (x == null || p.hex == null || g.phase != Phase.MOVE || !canMove(g, p)) return false;
    int max = p.cont >= 0 ? p.cont : allowance(g, p), enemyBase = g.board.baselineRow(x.own ? p.side : p.side.other());   // 421: off their own side
    Map<Hex, Integer> d = new HashMap<>(destinations(g, p)); d.put(p.hex, 0);
    if (x.flagships && g.attachedLeader(p) == null) return false;   // Actium: a ship carrying a leader
    if (x.start) d.keySet().retainAll(Collections.singleton(p.hex));  // Actium: it must start its move on the edge
    for (Map.Entry<Hex, Integer> e : d.entrySet()) {
      Hex h = e.getKey();
      if (e.getValue() >= max || (e.getValue() > 0 && stops(g, p, h)) || g.leaderAt(h) != null && !h.equals(p.hex) && !p.isLeader()) continue;
      if (!x.hexes.isEmpty()) { if (x.hexes.contains(h)) return true; continue; }   // 311: from the hexes named
      if (h.r != enemyBase) continue;
      for (Flank f : g.board.flanks(h, p.side)) if (x.flanks.contains(f)) return true;
    }
    return false;
  }
  static void exit(Game g, Piece p) {
    g.need(p.side == g.active && canExit(g, p), "err.cannotExit", Msg.p(p));
    Scenario.Exit x = exitRule(g, p);
    Piece led = g.attachedLeader(p);
    p.moveDone = true;
    g.log("log.exits", Msg.p(p));
    p.gone = true; p.hex = null;
    if (led != null) { led.hex = null; led.gone = true; g.log("log.exits", Msg.p(led)); }
    for (int i = 0; i < x.banners && g.phase != Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.exit", Msg.p(p)));
  }

  /** Reserve entry hexes: empty hexes of the enemy baseline (or the reserve's own, or around a forest), in the section the
   *  card names (any for Leadership Any Section, unless the reserve names its sections). */
  static List<Hex> entryHexes(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    Scenario.Reserve rv = p.reserve == null ? null : g.scenario.reserve(p.reserve);
    int row = g.board.baselineRow(rv != null && rv.own ? p.side : p.side.other());
    Card pc = g.cardOf(p);
    Flank f = pc == null ? null : pc.inspiredFlank();
    for (Hex h : g.board.allHexes()) {
      if (g.unitAt(h) != null || !enterable(g, p, h)) continue;
      if (rv != null && !rv.hexes.isEmpty()) { if (!rv.hexes.contains(h)) continue; }   // 308: the hexes named (G1-G5)
      else if (rv != null && rv.forest) { if (!forestOrBeside(g, h)) continue; }
      else if (h.r != row) continue;
      Piece ld = g.leaderAt(h); if (ld != null && (ld.side != p.side || p.isLeader())) continue;
      if (f != null && (rv == null || rv.hexes.isEmpty()) && !g.board.flanks(h, p.side).contains(f)) continue;   // named entry hexes: any Leadership card
      if (rv != null && !rv.sections.isEmpty()) { boolean in = false; for (Flank x : g.board.flanks(h, p.side)) if (rv.sections.contains(x)) in = true; if (!in) continue; }
      l.add(h);
    }
    return l;
  }
  private static boolean forestOrBeside(Game g, Hex h) {
    if (g.board.terrain(h) == Terrain.FOREST) return true;
    for (Hex n : g.board.neighbours(h)) if (g.board.terrain(n) == Terrain.FOREST) return true;
    return false;
  }

  static void move(Game g, Piece p, Hex to) {
    g.need(p.side == g.active && canMove(g, p), "err.cannotMove", Msg.p(p));
    Map<Hex, Integer> d = destinations(g, p);
    g.need(d.containsKey(to), "err.badDestination", Msg.p(p), to);
    int n = d.get(to);
    Hex from = p.hex;
    if (!p.isLeader() && from != null) { List<Hex> way = route(g, p, to, p.cont >= 0 ? p.cont : allowance(g, p)); trail(g, p, way != null ? way : Arrays.asList(from, to)); }   // the legal way it went
    boolean second = g.phase == Phase.MOVE2;
    if (second) p.secondMoveDone = true; else p.moveDone = true;
    p.cont = -1;   // a move after a Diekplus ends the ship's move
    if (p.isLeader()) { moveLeader(g, p, to, n); return; }
    Piece led = g.attachedLeader(p);
    p.hex = to; p.moved += n; p.spent += n;
    if (!second) p.firstMove = n;
    if (led != null) { led.hex = to; led.moveDone = true; led.detached = false; }
    if (from == null) g.log("log.enters", Msg.p(p), to); else g.log("log.moves", Msg.p(p), from, to);
    tearRampart(g, p, to);
    // after the move: battle restrictions
    if (!second) {
      Kind k = p.kind;
      if (n > battleAllowance(g, p)) p.noBattle = true;
      if (g.cardOf(p) == Card.RETIRE_REFORM && !g.oneUnit(p)) {   // Epic: no battle; the unit reforms (one lost block back)
        p.noBattle = true;
        if (p.blocks < p.startBlocks) { p.blocks++; g.log("log.reformed", Msg.p(p), p.blocks); }
      }
      if (k.warMachine()) p.noBattle = true;
      Terrain t = g.board.terrain(to);
      if (t == Terrain.FOREST && !k.forestFighter()) p.noBattle = true;
      if (t == Terrain.BROKEN && k.mounted() && !g.option("DITCH")) p.noBattle = true;
      if (g.option("STEEP_HILLS") && t == Terrain.HILL && from != null && g.board.terrain(from) != Terrain.HILL) p.noBattle = true;   // 223: climbed: no battle
    }
    Piece lone = g.leaderAt(to);
    if (lone != null && lone != led) { g.log("log.leaderAttaches", Msg.p(lone), Msg.p(p)); }
    if (rammingSpeedCheck(g, p)) return;
    if (g.board.terrain(to) == Terrain.BROKEN) Combat.shoalCheck(g, p);   // entering a shoal: the opponent rolls 2 dice (NEP.Q3)
    capture(g, p);
  }

  // ================================================================ Ram and Diekplus

  /** The ship that is part-way through its move after a Diekplus, or null. */
  static Piece continuing(Game g) {
    for (Piece p : g.pieces) if (!p.gone && p.cont >= 0 && p.side == g.active) return p;
    return null;
  }
  static boolean adjacentEnemy(Game g, Hex h, Side s) {
    for (Hex n : g.board.neighbours(h)) { Piece e = g.unitAt(n); if (e != null && e.side != s) return true; }
    return false;
  }
  /** Rams and Diekplus are made in the move phase by an ordered warship (not a Transport, not one towing a transport:
   *  NEP.Q8, NEP.U4) that did not start its move next to an enemy (NEP.R.RAM, NEP.R.DIEK). */
  private static boolean strikes(Game g, Piece p) {
    if (p.isLeader() || p.gone || p.hex == null || g.phase != Phase.MOVE || !canMove(g, p)) return false;
    if (p.kind.transport() || p.transport) return false;
    return p.cont >= 0 || !adjacentEnemy(g, p.hex, p.side);   // after a Diekplus the exit counts as moving adjacent (NEP.Q24)
  }
  /** Shearing: Light Ships ordered by the card have 2 more MP in a move that completes a Diekplus (NEP.U9). */
  static int shearing(Game g, Piece p) {
    return g.cardOf(p) == Card.SHEARING && !g.oneUnit(p) && p.kind == Kind.LS ? 2 : 0;
  }
  /** The hexes a ship can be in, with the MP spent to reach them, before a ram or Diekplus: not a shoal (entering one
   *  ends the move, NEP.Q3). */
  private static Map<Hex, Integer> approaches(Game g, Piece p, int max) {
    Map<Hex, Integer> m = new LinkedHashMap<>();
    if (p.cont >= 0) m.put(p.hex, 0);
    for (Map.Entry<Hex, Integer> e : destinations(g, p, max).entrySet()) if (!stops(g, p, e.getKey())) m.put(e.getKey(), e.getValue());
    return m;
  }
  /** Ram choices: each enemy ship that can be rammed, with the hexes the ship can ram it from (move adjacent, 1 MP
   *  more: NEP.R.RAM). Metopon: no ram (NEP.Q15). */
  static Map<Hex, List<Hex>> ramOptions(Game g, Piece p) {
    Map<Hex, List<Hex>> out = new LinkedHashMap<>();
    if (!strikes(g, p) || g.cardOf(p) == Card.METOPON) return out;
    int max = p.cont >= 0 ? p.cont : allowance(g, p);
    for (Map.Entry<Hex, Integer> e : approaches(g, p, max).entrySet()) {
      if (e.getValue() + 1 > max) continue;
      for (Hex n : g.board.neighbours(e.getKey())) { Piece t = g.unitAt(n); if (t != null && t.side != p.side) out.computeIfAbsent(n, k -> new ArrayList<>()).add(e.getKey()); }
    }
    return out;
  }
  /** Diekplus choices: each enemy ship the ship can pass through, with the hexes it can approach from (1 MP into the
   *  enemy hex, 1 MP out into the vacant hex directly opposite: NEP.R.DIEK). One per move (NEP.Q24). */
  static Map<Hex, List<Hex>> diekOptions(Game g, Piece p) {
    Map<Hex, List<Hex>> out = new LinkedHashMap<>();
    if (!strikes(g, p) || p.cont >= 0 || p.diek) return out;
    int max = allowance(g, p) + shearing(g, p);
    for (Map.Entry<Hex, Integer> e : approaches(g, p, max).entrySet()) {
      if (e.getValue() + 2 > max) continue;
      for (Hex n : g.board.neighbours(e.getKey())) {
        Piece t = g.unitAt(n);
        if (t == null || t.side == p.side) continue;
        Hex x = diekExit(g, e.getKey(), n);
        if (x != null && g.unitAt(x) == null && g.leaderAt(x) == null && enterable(g, p, x)) out.computeIfAbsent(n, k -> new ArrayList<>()).add(e.getKey());
      }
    }
    return out;
  }
  /** The hex directly opposite the approach across the enemy hex, or null off the board. */
  static Hex diekExit(Game g, Hex from, Hex enemy) {
    double[] a = Board.centre(from), e = Board.centre(enemy);
    double x = 2 * e[0] - a[0], y = 2 * e[1] - a[1];
    for (Hex n : g.board.neighbours(enemy)) { double[] c = Board.centre(n); if (Math.abs(c[0] - x) < 1e-6 && Math.abs(c[1] - y) < 1e-6) return n; }
    return null;
  }
  /** The ship goes to the hex it strikes from (its attached leader with it). */
  private static void travel(Game g, Piece p, Hex to, int n, int max) {
    if (to.equals(p.hex)) return;
    Hex from = p.hex; Piece led = g.attachedLeader(p);
    List<Hex> way = route(g, p, to, max); trail(g, p, way != null ? way : Arrays.asList(from, to));   // the legal way to the hex it strikes from
    p.hex = to; p.moved += n; p.spent += n;
    if (led != null) { led.hex = to; led.moveDone = true; }
    g.log("log.moves", Msg.p(p), from, to);
  }
  /** A ship moves into a hex the ram emptied, or out of a Diekplus: it may be a shoal. */
  static void enter(Game g, Piece p, Hex to) {
    Hex from = p.hex; Piece led = g.attachedLeader(p);
    if (from != null) trail(g, p, Arrays.asList(from, to));
    p.hex = to; if (led != null) led.hex = to;
    g.log("log.moves", Msg.p(p), from, to);
    if (g.board.terrain(to) == Terrain.BROKEN) Combat.shoalCheck(g, p);   // NEP.Q3: also on entering by a ram or a Diekplus exit
    capture(g, p);
  }
  /**
   * Ramming Speed (NEP.U5): a Medium, Heavy or Super Heavy Ship that uses the card's extra MP rolls 1 die when it does,
   * before any ram or Diekplus; a sword or a flag costs it a block (no leader check, NEP.Q23). True if the ship sank.
   */
  static boolean rammingSpeedCheck(Game g, Piece p) {
    if (p.rsRolled || p.gone || g.cardOf(p) != Card.RAMMING_SPEED || g.oneUnit(p)) return false;
    if (p.kind != Kind.MS && !p.kind.heavyClass()) return false;
    int without = Math.max(1, p.kind.move + bonus(g, p) - 1);
    if (p.spent <= without) return false;
    p.rsRolled = true;
    Face f = g.rollDie();
    boolean hit = f == Face.SWORD || f == Face.FLAG;
    Game.Roll r = g.showRoll(p.side.other(), Msg.of("roll.rammingSpeed", Msg.p(p)), Collections.singletonList(f), p.id);
    r.hitFaces = EnumSet.of(Face.SWORD, Face.FLAG); r.hits = hit ? 1 : 0; r.result = hit ? Msg.of("result.hits", 1, 0) : Msg.of("result.none");
    g.log("log.rammingSpeed", Msg.p(p), Msg.dice(Collections.singletonList(f)));
    if (hit) g.removeBlocks(p, 1, null);   // a 1-block ship sinks: the opponent gains the banner
    return p.gone;
  }

  /** RAM|ship|from|target: the ship moves to the hex it rams from, then rams (Combat.Ram). The move ends. */
  static void ram(Game g, Piece p, Hex from, Hex target) {
    g.need(p.side == g.active && canMove(g, p), "err.cannotMove", Msg.p(p));
    Map<Hex, List<Hex>> o = ramOptions(g, p);
    g.need(o.containsKey(target) && o.get(target).contains(from), "err.cannotRam", Msg.p(p), target);
    int max = p.cont >= 0 ? p.cont : allowance(g, p);
    int n = from.equals(p.hex) ? 0 : destinations(g, p, max).get(from);
    travel(g, p, from, n, max);
    p.spent += 1; p.moveDone = true; p.cont = -1;   // the ram costs 1 MP and ends the move
    Piece t = g.unitAt(target);
    g.log("log.rams", Msg.p(p), Msg.p(t));
    if (rammingSpeedCheck(g, p)) return;
    g.push(new Combat.Ram(p.id, t.id));
    if (g.confirmRolls() && !p.gone && !t.gone) g.push(new Combat.Confirm(p.side, p.id, t.id, Combat.ramDiceOf(g, p), "prompt.confirmRam", "READY"));   // Confirmed rolls: the rammer's Ready
  }

  /** DIEKPLUS|ship|approach|enemy: through the enemy hex into the hex opposite; dice on the way; the ship may go on. */
  static void diekplus(Game g, Piece p, Hex from, Hex enemy) {
    g.need(p.side == g.active && canMove(g, p), "err.cannotMove", Msg.p(p));
    Map<Hex, List<Hex>> o = diekOptions(g, p);
    g.need(o.containsKey(enemy) && o.get(enemy).contains(from), "err.cannotDiekplus", Msg.p(p), enemy);
    int max = allowance(g, p) + shearing(g, p);
    int n = destinations(g, p, max).get(from);
    Hex exit = diekExit(g, from, enemy);
    travel(g, p, from, n, max);
    p.spent += 2; p.moved += 2; p.diek = true; p.moveDone = true;
    Piece t = g.unitAt(enemy);
    g.log("log.diekplus", Msg.p(p), Msg.p(t), exit);
    if (rammingSpeedCheck(g, p)) return;
    Combat.diekplusRoll(g, p, t);
    if (p.gone || g.phase == Phase.OVER) return;
    enter(g, p, exit);
    List<Hex> wy = g.routes.get(p.id);   // through the enemy's hex, not round it
    if (wy != null && wy.size() >= 2) { wy.add(wy.size() - 1, enemy); Piece ld = g.attachedLeader(p); if (ld != null) g.routes.put(ld.id, new ArrayList<>(wy)); }
    if (p.gone || g.phase == Phase.OVER) return;
    int left = max - p.spent;
    if (left > 0 && !stops(g, p, exit)) { p.cont = left; p.moveDone = false; }   // goes on (Anastrophe); a shoal stops it
  }
  /** The ship part-way through its move after a Diekplus stops where it is. */
  static void halt(Game g) {
    Piece c = continuing(g);
    g.need(c != null, "err.moveOrFinish");
    c.cont = -1; c.moveDone = true;
    g.log("log.halts", Msg.p(c));
  }

  /** Scenario captures: a unit that stops on (or advances onto) an objective tile gains banners, once per hex. */
  static void capture(Game g, Piece p) {
    if (p.gone || p.isLeader() || p.hex == null) return;
    for (Scenario.Capture c : g.scenario.captures) {
      if (c.side != p.side || g.board.terrain(p.hex) != c.terrain || !g.scored.add("capture:" + p.hex)) continue;
      g.log("log.captures", Msg.p(p), p.hex);
      for (int i = 0; i < c.banners && g.phase != Game.Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.capture", p.hex));
    }
  }

  private static void moveLeader(Game g, Piece l, Hex to, int n) {
    Hex from = l.hex;
    l.hex = to; l.moved += n;
    if (from == null) g.log("log.enters", Msg.p(l), to); else g.log("log.moves", Msg.p(l), from, to);
    Piece u = g.unitAt(to);
    if (u != null) {
      g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      if (!u.moveDone) { u.moveDone = true; u.leaderJoined = true; }
      else u.leaderJoined = true;
    }
    if (g.board.terrain(to) == Terrain.MARSH && u == null) Combat.marshCheck(g, l, Msg.of("roll.marsh"));
  }
}
