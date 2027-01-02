// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.*;
import ccnepue.engine.Game.Phase;
import ccnepue.engine.Types.*;
import java.util.*;

/** Ordering units and leaders with the Command card played (rule book 7 and 18). */
final class Orders {
  private Orders() {}

  // ------------------------------------------------------------------ start of the order phase

  static void begin(Game g) {
    Card c = g.effective; Side s = g.active;
    g.oneUnitChoice = false;
    switch (c) {
      case BOARDING: {
        int n = 0;
        for (Piece u : g.units(s)) if (g.adjacentEnemyUnit(u.hex, s) && epicOk(g, u)) { u.ordered = true; n++; }
        g.log("log.clashOrders", n);
        if (n == 0) { g.noOrdersPossible(); return; }
        if (g.epic != null) { done(g); return; }
        Combat.begin(g); return;
      }
      case FIRE_ATTACK: {   // NEP.Q16: orders every ship that can make a ranged attack (with the card, every ship can);
        int n = 0;          // they may move first, with the moved-dice reduction
        for (Piece u : g.units(s)) if (epicOk(g, u)) { u.ordered = true; n++; }
        if (n == 0) { g.noOrdersPossible(); return; }
        g.log("log.darkenOrders", n);
        done(g); return;
      }
      case SCOUT: g.oneUnitChoice = true; break;   // 1 unit in any section; draw 2, keep 1 at the end of the turn
      case NEPTUNES_WRATH: rollSymbols(g, "roll.spartacus"); break;
      case RALLY: {
        boolean leader = g.epic != null; for (Piece p : g.own(s)) if (p.isLeader()) leader = true;   // Epic Rally needs no leader
        if (!leader) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); break; }
        rollSymbols(g, "roll.rally");
        g.push(new RallyProc());
        return;
      }
      default:
        if (needsFallback(g, c)) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); }
    }
    g.phase = Phase.ORDER;
    autoOrder(g);
  }

  /**
   * As CCN UE: when every eligible unit (and lone leader) can be ordered together, they are ordered for the player. With
   * no attached leader that could be ordered to detach there is nothing to choose, so play moves on; otherwise the
   * orders stay open for the player to confirm or change. The 1-unit alternative and Leadership (a leader to choose)
   * are always left to the player.
   */
  static void autoOrder(Game g) {
    if (g.oneUnitChoice || g.effective.group == Card.Group.LEADERSHIP) { orderDecision(g); return; }
    List<Piece> units = new ArrayList<>(); boolean attached = false;
    for (Piece p : g.own(g.active)) {
      if (p.ordered || p.detached || !canAdd(g, p)) continue;
      if (p.isLeader() && !g.isLoneLeader(p)) { attached = true; continue; }
      units.add(p);
    }
    if (units.isEmpty()) { orderDecision(g); return; }
    List<Piece> done = new ArrayList<>();
    for (Piece p : units) { if (!canAdd(g, p)) break; p.ordered = true; done.add(p); }
    boolean all = done.size() == units.size();
    if (all) for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p) && !(p.isLeader() && !g.isLoneLeader(p))) all = false;
    if (!all) { for (Piece p : done) p.ordered = false; orderDecision(g); return; }
    if (!attached) { g.log("log.autoOrdered", g.active, g.effective, done.size()); done(g); return; }
    g.log("log.preOrdered", g.active, g.effective, done.size());
    orderDecision(g);
  }

  /** Line Command and Double Time order a group: a click orders the unit and the foot units linked to it (Double Time: up to 4). */
  static void orderGroup(Game g, Piece first) {
    if (g.oneUnitChoice || g.effective != Card.METOPON || first.isLeader()) return;
    Deque<Piece> q = new ArrayDeque<>(); Set<Integer> seen = new HashSet<>(); q.add(first); seen.add(first.id);
    int added = 0;
    while (!q.isEmpty()) {
      Piece p = q.poll();
      for (Hex n : g.board.neighbours(p.hex)) {
        Piece u = g.unitAt(n);
        if (u == null || u.side != g.active || !u.kind.foot || !seen.add(u.id)) continue;
        if (!u.ordered) { if (!canAdd(g, u)) continue; u.ordered = true; added++; }
        q.add(u);
      }
    }
    if (added > 0) g.log("log.groupOrdered", added);
  }

  /** Cards whose wording gives "order 1 unit of your choice" only when the side has none of the named units (Mark, 30 Dec
   *  2026: each card as printed). Leadership Any Section and the Inspired Navarchs print it as a plain choice: a single unit
   *  with no eligible leader beside it (leadershipValid); their check here only covers having no leader at all. */
  private static boolean needsFallback(Game g, Card c) {
    java.util.function.Predicate<Piece> f = named(c);
    if (f != null) return none(g, f);
    switch (c) {
      case LEADERSHIP_ANY: case INSPIRED_LEFT: case INSPIRED_CENTER: case INSPIRED_RIGHT: return leadershipLeaders(g).isEmpty();
      default: return false;
    }
  }
  /** The units a card names ("Order Light Ships" orders Light Ships), or null for a card that names none. */
  static java.util.function.Predicate<Piece> named(Card c) {
    switch (c) {
      case ORDER_LIGHT: case MOVE_FIRE_MOVE: return u -> u.kind.weight == Weight.LIGHT;
      case ORDER_MEDIUM: return u -> u.kind.weight == Weight.MEDIUM;
      case ORDER_HEAVY: return u -> u.kind.heavyClass();   // Heavy and Super Heavy Ships, never Transports (NEP.U10, NEP.Q8)
      case ORDER_MOUNTED: case MOUNTED_CHARGE: return u -> u.kind.mounted() || u.hoplite;   // hoplites count (Hoplite Infantry rule)
      // Metopon prints no alternative, so it never orders 1 unit of choice (Mark, 30 Dec 2026: only as the card's wording allows)
      case SHEARING: return u -> u.kind == Kind.LS;   // Light Ships up to Command, else 1 unit (NEP.U9)
      default: return null;
    }
  }
  /** Start option, games from 0.0.82 (Mark, 30 Dec 2026, every game): "order 1 unit of your choice" only when the side
   *  has none of the named units anywhere on the board; in Epic a card naming units can't be issued to sections holding
   *  none of them while the side has any on the board (Epic.plays). Older games: Epic counted only the issued sections. */
  public static final String NONE_ON_BOARD = "NONE_ON_BOARD";
  private static boolean none(Game g, java.util.function.Predicate<Piece> f) {
    boolean board = g.option(NONE_ON_BOARD);
    for (Piece u : g.units(g.active)) if (f.test(u) && (board || epicOk(g, u))) return false;
    return true;
  }
  /** Epic, new games: may a card naming units go to these sections? Not while the side has those units on the board but
   *  none in the sections. */
  static boolean namedIn(Game g, Card c, java.util.EnumSet<Flank> secs) {
    java.util.function.Predicate<Piece> f = named(c);
    if (f == null || !g.option(NONE_ON_BOARD)) return true;
    boolean any = false;
    for (Piece u : g.units(g.active)) {
      if (!f.test(u) || u.hex == null) continue;
      any = true;
      for (Flank x : g.board.flanks(u.hex, g.active)) if (secs.contains(x)) return true;
    }
    return !any;
  }
  /** Epic: the piece is in the sections of the card being issued (always true in the standard game). */
  static boolean epicOk(Game g, Piece p) { return g.epic == null || g.epic.allows(g, p); }

  private static void rollSymbols(Game g, String title) {
    int n = g.command;
    if (g.effective == Card.NEPTUNES_WRATH && g.option("SPARTACUS_SLAVE:" + g.active)) for (Piece l : g.pieces()) if (l.isLeader() && !l.gone && l.hex != null && l.side == g.active && l.name != null && l.name.contains("Spartacus")) { n += 2; break; }   // Expansion 2: 'I Am Spartacus' Slave player rule
    List<Face> f = g.rollDice(n);
    g.cardDice.clear(); g.cardDice.addAll(f);
    g.symbolsLeft = new int[4];
    for (Face x : f) { if (x.weight() != null) g.symbolsLeft[x.weight().ordinal()]++; else if (x == Face.RAM) g.symbolsLeft[3]++; }
    Game.Roll r = g.showRoll(g.active, Msg.of(title), f, -1);
    r.result = Msg.of("result.symbols", g.symbolsLeft[0], g.symbolsLeft[1], g.symbolsLeft[2], g.symbolsLeft[3]);
    g.log("log.cardRoll", g.active, g.effective, Msg.dice(f));
  }

  // ------------------------------------------------------------------ the order decision

  static void orderDecision(Game g) {
    boolean pickLeader = g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader <= 0 && orderedCount(g) == 0;
    g.decision = pickLeader ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderLeadership", g.active, g.effective, g.effective.linkedHexes())
        : g.dec(Decision.Kind.ORDER, g.active, "prompt.order", g.active, g.effective, remainingText(g));
    for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p)) g.decision.pieces.add(p.id);
    if (orderedCount(g) == 0) for (Piece p : g.reserves(g.active)) if (reserveCallable(g, p)) g.decision.pieces.add(p.id);
    g.decision.max = remaining(g);
  }
  /** Orders still available (-1: unlimited within the card's rule). */
  static int remaining(Game g) {
    Card c = g.effective;
    int n = orderedCount(g);
    if (g.oneUnitChoice) return 1 - n;
    switch (c.group) {
      case SECTION: return (c.orders(Flank.LEFT) + c.orders(Flank.CENTER) + c.orders(Flank.RIGHT)) * (g.epic == null ? 1 : g.epic.multiplier(g)) - n;
      case TROOP: return g.command - n;
      case LEADERSHIP: return g.leadershipLeader > 0 ? c.linkedHexes() - linkedOrdered(g) : 1 - n;
      default:
        switch (c) {
          case RAMMING_SPEED: case SHEARING: return g.command - n;
          case PART_RANKS: case RETIRE_REFORM: return 3 - n;
          case MOVE_FIRE_MOVE: case MOUNTED_CHARGE: return g.command - n;
          case NEPTUNES_WRATH: return g.symbolsLeft == null ? 0 : g.symbolsLeft[0] + g.symbolsLeft[1] + g.symbolsLeft[2] + g.symbolsLeft[3] - n;
          default: return -1;
        }
    }
  }
  private static Object remainingText(Game g) { int r = remaining(g); return r < 0 ? Msg.of("orders.group") : (Object) Math.max(0, r); }

  /** Pieces carrying an order of their own: ordered units, ordered lone leaders, leaders ordered to detach. */
  static List<Piece> orderedPieces(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached) && (p.issue == 0 || p.issue == g.curIssue)) l.add(p);
    return l;
  }
  static int orderedCount(Game g) { return orderedPieces(g).size(); }

  static boolean canAdd(Game g, Piece p) {
    if (p.ordered || p.detached) return false;
    if (!epicOk(g, p)) return false;
    // try it: mark, validate, unmark
    if (p.isLeader() && !g.isLoneLeader(p)) { p.detached = true; } else { p.ordered = true; }
    boolean ok;
    int lead = g.leadershipLeader;
    try { ok = valid(g, p); } finally { p.ordered = false; p.detached = false; g.leadershipLeader = lead; }
    return ok;
  }

  /** Is the current set of orders (with p just added) legal for the card? May choose the Leadership leader. */
  private static boolean valid(Game g, Piece added) {
    Card c = g.effective; Side s = g.active;
    List<Piece> ord = orderedPieces(g);
    // An attached leader ordered to detach needs a card with the helmet symbol; Leadership orders its leader whole.
    for (Piece p : ord) if (p.detached && !(c.allowsDetach() && !g.oneUnitChoice)) {
      if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) continue;
      return false;
    }
    if (g.oneUnitChoice) return ord.size() <= 1 && (ord.isEmpty() || !ord.get(0).isLeader());
    if (g.option("ARMIES:" + s)) {   // 210: a card orders units of one army only
      String army = null;
      for (Piece p : ord) if (p.army != null) { if (army == null) army = p.army; else if (!army.equals(p.army)) return false; }
    }
    Epic.Issue is = g.epic == null ? null : g.epic.current(g);
    if (is != null && is.allot != null) {   // team play: each Field General orders no more than the Overall Commander gave him
      List<EnumSet<Flank>> need = new ArrayList<>();
      for (Piece p : ord) need.add(g.board.flanks(p.hex, s));
      if (!assign(need, 0, is.allot.clone())) return false;
    }
    switch (c.group) {
      case SECTION: return sectionFit(g, ord, c);
      case TROOP: {
        if (ord.size() > g.command) return false;
        for (Piece p : ord) {
          if (p.isLeader()) { if (c != Card.ORDER_MOUNTED) return false; continue; }
          if (!troopFits(c, p.kind) && !(c == Card.ORDER_MOUNTED && p.hoplite)) return false;   // Hoplite Infantry rule
        }
        return true;
      }
      case LEADERSHIP: return leadershipValid(g, ord, added, c);
      default: break;
    }
    switch (c) {
      case RAMMING_SPEED: {   // units equal to Command (card)
        if (ord.size() > g.command) return false;
        for (Piece p : ord) if (p.isLeader()) return false;
        return true;
      }
      case SHEARING: {        // Light Ships equal to Command (card)
        if (ord.size() > g.command) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind != Kind.LS) return false;
        return true;
      }
      case METOPON: {
        for (Piece p : ord) if (p.isLeader() || !p.kind.foot) return false;
        return linked(g, ord);
      }
      case MOVE_FIRE_MOVE: {
        if (ord.size() > g.command) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind.weight != Weight.LIGHT) return false;
        return true;
      }
      case MOUNTED_CHARGE: {
        if (ord.size() > g.command) return false;
        for (Piece p : ord) if (p.isLeader() || !(p.kind.mounted() || p.hoplite)) return false;   // Hoplite Infantry rule
        return true;
      }
      case NEPTUNES_WRATH: return spartacusFit(g, ord);
      case PART_RANKS: {   // Epic: 3 or fewer units in one section
        if (ord.size() > 3) return false;
        for (Piece p : ord) if (p.isLeader()) return false;
        return true;
      }
      case RETIRE_REFORM: {   // Epic: 3 or fewer units that can retire 2 hexes; not elephants or chariots
        if (ord.size() > 3) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind.elephant() || p.kind.chariot() || Moves.destinations(g, p).isEmpty()) return false;
        return true;
      }
      default: return false;
    }
  }

  static boolean troopFits(Card c, Kind k) {
    switch (c) {
      case ORDER_LIGHT: return k.weight == Weight.LIGHT;
      case ORDER_MEDIUM: return k.weight == Weight.MEDIUM;
      case ORDER_HEAVY: return k.heavyClass();
      case ORDER_MOUNTED: return k.mounted();
      default: return false;
    }
  }

  /** Section cards: every ordered piece fits one of its sections' allotments (a hex on a dotted line counts in either). */
  private static boolean sectionFit(Game g, List<Piece> ord, Card c) {
    int m = g.epic == null ? 1 : g.epic.multiplier(g);   // Epic Inspired Field General: two identical cards
    int[] cap = { c.orders(Flank.LEFT) * m, c.orders(Flank.CENTER) * m, c.orders(Flank.RIGHT) * m };
    List<EnumSet<Flank>> need = new ArrayList<>();
    for (Piece p : ord) for (int k = 0; k < g.orderCost(p); k++) need.add(g.board.flanks(p.hex, g.active));   // 603: two orders in the Sacred Grove
    return assign(need, 0, cap);
  }
  private static boolean assign(List<EnumSet<Flank>> need, int i, int[] cap) {
    if (i == need.size()) return true;
    for (Flank f : need.get(i)) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; boolean ok = assign(need, i + 1, cap); cap[f.ordinal()]++; if (ok) return true; }
    return false;
  }

  /** Units (or lone leaders) in a chain of adjacent hexes. */
  static boolean linked(Game g, List<Piece> ord) {
    if (ord.size() <= 1) return true;
    Set<Hex> hs = new HashSet<>(); for (Piece p : ord) hs.add(p.hex);
    Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>();
    q.add(ord.get(0).hex); seen.add(ord.get(0).hex);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : g.board.neighbours(h)) if (hs.contains(n) && seen.add(n)) q.add(n); }
    return seen.size() == hs.size();
  }
  /** Double Time: the group may span two sections. */
  private static boolean twoSections(Game g, List<Piece> ord) {
    for (Flank a : Flank.values()) for (Flank b : Flank.values()) {
      boolean all = true;
      for (Piece p : ord) { EnumSet<Flank> f = g.board.flanks(p.hex, g.active); if (!f.contains(a) && !f.contains(b)) { all = false; break; } }
      if (all) return true;
    }
    return false;
  }

  /** I Am Spartacus: each unit takes a symbol of its weight or a leader symbol; leaders take leader symbols. */
  private static boolean spartacusFit(Game g, List<Piece> ord) {
    if (g.symbolsLeft == null) return false;
    int[] n = new int[3]; int leaders = 0;
    for (Piece p : ord) { if (p.isLeader()) leaders++; else n[p.kind.weight.ordinal()]++; }
    int excess = leaders;
    for (int w = 0; w < 3; w++) excess += Math.max(0, n[w] - g.symbolsLeft[w]);
    return excess <= g.symbolsLeft[3];
  }

  /** Leaders a Leadership card may be issued to (Inspired: in its section). */
  static List<Piece> leadershipLeaders(Game g) {
    List<Piece> l = new ArrayList<>();
    Flank f = g.effective.inspiredFlank();
    for (Piece p : g.own(g.active)) if (p.isLeader() && p.hex != null && (f == null || g.board.flanks(p.hex, g.active).contains(f)) && counterSection(g, p.hex) && epicOk(g, p)) l.add(p);
    return l;
  }
  /** Counter Attack on Leadership Any Section: the orders are in the section the opponent chose. */
  private static boolean counterSection(Game g, Hex h) {
    if (g.played != Card.COUNTER_ATTACK || g.effective != Card.LEADERSHIP_ANY) return true;
    Set<Section> secs = g.lastLeadershipSections.get(g.active.other());
    if (secs == null) return true;
    for (Section s : g.board.screenSections(h)) if (secs.contains(s)) return true;
    return false;
  }
  private static boolean inSection(Game g, Hex h) {
    Flank f = g.effective.inspiredFlank();
    return (f == null || g.board.flanks(h, g.active).contains(f)) && counterSection(g, h);
  }

  private static boolean leadershipValid(Game g, List<Piece> ord, Piece added, Card c) {
    // The card's leader: an ordered leader (lone or attached; a Leadership leader never detaches, he moves with his unit).
    Piece leader = null;
    for (Piece p : ord) if (p.isLeader()) { if (leader != null) { if (p.id != g.leadershipLeader && leader.id != g.leadershipLeader) return false; } if (leader == null || p.id == g.leadershipLeader) leader = p; }
    if (leader == null && g.leadershipLeader > 0) leader = g.piece(g.leadershipLeader);
    if (leader == null) {
      // a unit with an attached leader chooses that leader; otherwise the one-unit alternative
      // a unit chosen first takes the card's leader from its own hex, else from a neighbouring hex (the leader is then
      // ordered with it); only a unit with no eligible leader beside it is the "1 unit of your choice" alternative
      if (ord.size() == 1) {
        Piece u = ord.get(0); List<Piece> ls = leadershipLeaders(g);
        Piece l = g.attachedLeader(u);
        if (l == null || !ls.contains(l)) { l = null; for (Piece c2 : ls) if (g.board.adjacent(c2.hex, u.hex) && counterSection(g, u.hex) && !g.poorLeader(c2)) { l = c2; break; } }
        if (l != null) g.leadershipLeader = l.id;
        return true;
      }
      return false;
    }
    if (!leadershipLeaders(g).contains(leader)) return false;
    g.leadershipLeader = leader.id;
    Hex lh = leader.hex;
    List<Piece> others = new ArrayList<>();
    for (Piece p : ord) if (p != leader && !p.hex.equals(lh)) others.add(p);
    if (others.size() > c.linkedHexes()) return false;
    if (!others.isEmpty() && g.poorLeader(leader)) return false;   // MF17: a satrap's Leadership orders only his own unit
    // linked units may be in other sections (rule book 18, Leadership cards); only the leader is in the Inspired card's section
    for (Piece p : others) { if (!counterSection(g, p.hex)) return false; if (p.isLeader() && !g.isLoneLeader(p)) return false; }
    // linked: every hex joins the leader's hex through adjacent ordered hexes
    Set<Hex> hs = new HashSet<>(); for (Piece p : others) hs.add(p.hex);
    Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>(); q.add(lh);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : g.board.neighbours(h)) if (hs.contains(n) && seen.add(n)) q.add(n); }
    return seen.size() == hs.size();
  }
  private static int linkedOrdered(Game g) {
    if (g.leadershipLeader <= 0) return 0;
    Hex lh = g.piece(g.leadershipLeader).hex; int n = 0;
    for (Piece p : orderedPieces(g)) if (p.id != g.leadershipLeader && !p.hex.equals(lh)) n++;
    return n;
  }

  // ------------------------------------------------------------------ input

  static void accept(Game g, Action a) {
    switch (a.type) {
      case ORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.side == g.active && !p.gone, "err.notYours");
        if (p.hex == null) {   // a reserve called in: the card orders its whole force
          g.need(orderedCount(g) == 0 && reserveCallable(g, p), "err.cannotOrder", Msg.p(p), g.effective);
          for (Piece q : g.reserves(g.active)) if (p.reserve.equals(q.reserve)) q.ordered = true;
          g.log("log.reserveCalled", g.active, p.reserve);
          Moves.begin(g); return;
        }
        g.need(canAdd(g, p), "err.cannotOrder", Msg.p(p), g.effective);
        if (p.isLeader() && !g.isLoneLeader(p)) {
          if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) { p.ordered = true; Piece u = g.unitAt(p.hex); if (u != null) u.ordered = true; }
          else p.detached = true;
        } else p.ordered = true;
        if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) {
          valid(g, p);   // fixes the card's leader
          if (g.leadershipLeader > 0) { Piece l = g.piece(g.leadershipLeader); l.ordered = true; Piece u = g.unitAt(l.hex); if (u != null) u.ordered = true; }
        }
        g.log("log.ordered", Msg.p(p));
        orderGroup(g, p);
        if (remaining(g) == 0) { done(g); return; }
        orderDecision(g);
        break;
      }
      case UNORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.ordered || p.detached, "err.notOrdered");
        g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
        p.ordered = false; p.detached = false;
        if (p.id == g.leadershipLeader) { g.leadershipLeader = 0; Piece u = g.unitAt(p.hex); if (u != null) u.ordered = false; }
        if (!orderedPieces(g).isEmpty() && g.effective.group == Card.Group.LEADERSHIP && g.leadershipLeader > 0) g.need(valid(g, null), "err.breaksChain");
        orderDecision(g);
        break;
      }
      case ORDERS_DONE: done(g); break;
      default: throw g.err("err.orderOrFinish");
    }
  }

  /**
   * Mark, 4 Nov 2026: an order may be taken back until the first battle or anything else that rolls dice (a marsh check,
   * say): from the movement or combat phase the orders re-open. A piece that has moved keeps its order; cards that order
   * by themselves (Clash of Shields, Darken the Sky, Rally) and called-in reserves are not re-opened.
   */
  static boolean canUnorder(Game g, Piece p) {
    if (!(p.ordered || p.detached) || p.side != g.active || p.gone || p.hex == null) return false;
    if (g.catchUpLocked.contains(p.id)) return false;   // a catch-up keeps the last turn's orders
    if (g.epic != null && (g.phase != Phase.ORDER || (p.issue != 0 && p.issue != g.curIssue))) return false;   // Epic: while the card is being ordered
    if (p.moved > 0 || p.moveDone || p.secondMoveDone || p.battled) return false;
    if (p.id == g.leadershipLeader) { Piece u = g.unitAt(p.hex); if (u != null && (u.moved > 0 || u.moveDone)) return false; }
    Card c = g.effective;
    if (c == null || c == Card.BOARDING || c == Card.FIRE_ATTACK || c == Card.RALLY) return false;
    if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader > 0 && !keepsChain(g, p)) return false;
    if (g.phase == Phase.ORDER) return true;
    if (g.phase != Phase.MOVE && g.phase != Phase.COMBAT) return false;
    return g.rolls.size() == g.rollsAtOrders && !Combat.anyBattled(g) && g.procs.isEmpty();
  }
  /** Leadership: the remaining orders still form the leader's linked group without this piece. */
  private static boolean keepsChain(Game g, Piece p) {
    boolean o = p.ordered, d = p.detached; int lead = g.leadershipLeader;
    if (p.id == lead) { int others = 0; Hex lh = p.hex; for (Piece q : orderedPieces(g)) if (q != p && !q.hex.equals(lh)) others++; return others == 0; }
    p.ordered = false; p.detached = false;
    try { return orderedPieces(g).isEmpty() || valid(g, null); } finally { p.ordered = o; p.detached = d; g.leadershipLeader = lead; }
  }
  /** Take back an order from the movement or combat phase: the orders re-open. */
  static void reopen(Game g, Action a) {
    Piece p = g.piece(a.intArg(0));
    g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
    g.phase = Phase.ORDER;
    g.log("log.ordersReopened", g.active);
    accept(g, a);
  }

  static void done(Game g) {
    g.rollsAtOrders = g.rolls.size();
    if (g.effective == Card.NEPTUNES_WRATH) for (Piece p : orderedPieces(g)) p.extraDice = 1;
    if (g.effective.group == Card.Group.LEADERSHIP && g.leadershipLeader > 0) {
      Piece l = g.piece(g.leadershipLeader);
      Set<Section> secs = EnumSet.noneOf(Section.class); secs.addAll(g.board.screenSections(l.hex));
      if (g.effective == Card.LEADERSHIP_ANY) g.lastLeadershipSections.put(g.active, secs);
    }
    if (g.epic != null) { if (orderedPieces(g).isEmpty()) g.log("log.noOrders", g.active); g.epic.issueDone(g); return; }
    if (orderedPieces(g).isEmpty()) { g.noOrdersPossible(); return; }
    Moves.begin(g);
  }

  /** A reserve may be called in by one of its cards, after its side's first turns (e.g. Mago's ambush at the Trebbia). */
  static boolean reserveCallable(Game g, Piece p) {
    if (p.reserve == null || p.hex != null || g.oneUnitChoice) return false;
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    return r != null && r.side == p.side && r.cards.contains(g.effective) && g.sideTurns(p.side) >= r.afterTurns && !Moves.entryHexes(g, p).isEmpty();
  }

  // ------------------------------------------------------------------ Rally

  /** Rally: each die rolled restores one block to an under-strength unit in or next to a leader's hex; rallied units are ordered. */
  static final class RallyProc implements Game.Proc {
    @Override public Decision run(Game g) {
      List<Integer> ok = new ArrayList<>();
      for (Piece u : g.units(g.active)) if (rallyable(g, u) && symbolFor(g, u) >= 0) ok.add(u.id);
      if (ok.isEmpty()) { finish(g); return null; }
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.active, "prompt.rally", g.symbolsLeft[0], g.symbolsLeft[1], g.symbolsLeft[2], g.symbolsLeft[3]);
      d.pieces.addAll(ok); d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { g.procs.pop(); finish(g); return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece u = g.piece(a.intArg(0));
      if (u.side != g.active || !rallyable(g, u)) return false;
      int s = symbolFor(g, u); if (s < 0) return false;
      g.symbolsLeft[s]--;
      u.blocks++; u.ordered = true;
      g.log("log.rallied", Msg.p(u), u.blocks);
      return true;
    }
    private void finish(Game g) {
      if (g.epic != null) { Orders.done(g); return; }
      if (Orders.orderedCount(g) == 0) { g.noOrdersPossible(); return; }
      Moves.begin(g);
    }
  }
  static boolean rallyable(Game g, Piece u) {
    if (u.gone || u.isLeader() || u.blocks >= u.startBlocks || u.kind.elephant() || u.kind.chariot()) return false;
    if (g.epic != null) return true;   // Epic Rally: anywhere, no leader needed
    for (Piece l : g.own(g.active)) if (l.isLeader() && (l.hex.equals(u.hex) || g.board.adjacent(l.hex, u.hex))) return true;
    return false;
  }
  /** The symbol a Rally die gives this unit: its own weight first, else a leader symbol; -1 if none left. */
  private static int symbolFor(Game g, Piece u) {
    int w = u.kind.weight.ordinal();
    if (g.symbolsLeft[w] > 0) return w;
    return g.symbolsLeft[3] > 0 ? 3 : -1;
  }
}
