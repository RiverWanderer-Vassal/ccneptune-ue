// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;
import ccue.engine.Fair;

import ccnepue.engine.Board.*;
import ccnepue.engine.Decision.Kind;
import ccnepue.engine.Types.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/**
 * The rules engine for Neptune (Commands & Colors: Ancients galley battles). A game is fully determined by its scenario text plus the list of
 * encoded actions (each carrying its own recorded randomness), so saves, network play, logs and undo all reduce to replay.
 * Turn sequence (rule book 5): play a Command card, order units and leaders, move, battle, draw a new card.
 */
public final class Game {
  static {   // core's shared pieces, set for this module (cc-ue-core engine split, v0.2.0)
    ccue.engine.Fair.SERVICE_MODULE = "CCNepue";
    ccue.engine.Fair.addKey(System.getProperty("ccnepue.diceKey"));   // the module's own test-key setting
    ccue.engine.Msg.english = m -> Text.EN.render(null, m);
  }
  public enum Phase { CARD, ORDER, MOVE, COMBAT, MOVE2, END, OVER }

  public final Scenario scenario;
  public final Board board;
  final List<Piece> pieces = new ArrayList<>();
  final EnumMap<Side, List<Card>> hands = new EnumMap<>(Side.class);
  final List<Card> deck = new ArrayList<>(), discard = new ArrayList<>();
  final EnumMap<Side, Integer> banners = new EnumMap<>(Side.class);
  final EnumMap<Side, List<Msg>> bannerLog = new EnumMap<>(Side.class);
  /** The card each side played last (as it took effect), and the section a Leadership Any Section leader was in. */
  final EnumMap<Side, Card> lastPlayed = new EnumMap<>(Side.class);
  final EnumMap<Side, Set<Section>> lastLeadershipSections = new EnumMap<>(Side.class);
  /** Sides that played First Strike this turn: they draw first at the end of the turn. */
  final List<Side> firstStrikeDraws = new ArrayList<>();
  final Deque<Proc> procs = new ArrayDeque<>();
  final List<Action> history = new ArrayList<>();
  final List<Integer> stepTurn = new ArrayList<>();   // the turn each history step was taken in (Reset: core standards "Back and Reset")
  final List<Phase> stepPhase = new ArrayList<>();   // the phase each history step was taken in
  final List<String> log = new ArrayList<>();       // English (tests, logs on disk)
  final List<Msg> logMsgs = new ArrayList<>();      // rendered by each client in its own language
  /** For each log line: ' ' no randomness, 'S' from a secured roll or draw, 'U' from an unsecured one, 'R' a re-roll. */
  final List<Character> logMark = new ArrayList<>();
  /** The history step that wrote each log line (-1: none), and the side whose action each step was (the Dice record). */
  final List<Integer> logStep = new ArrayList<>();
  final List<Side> stepActor = new ArrayList<>();
  static final String SEEDED = "SEEDED";
  final Map<String, String> chainHeads = new TreeMap<>();
  public final List<Roll> rolls = new ArrayList<>(); // dice shown to the UI, newest last
  /** The legal way each ship went this turn, hex by hex, as the engine found it when it moved (core standard "Moves along a
   *  legal route", as CCA and CCN UE): from where it began the turn's moving to where its last move, ram or Diekplus ended.
   *  A recording only, for the board's trails and animation: no rule reads it. */
  public final Map<Integer, List<Board.Hex>> routes = new HashMap<>();
  public int turnRollStart, battleRollStart;
  /** Optional rules in force (travel with the START action). */
  final Set<String> options = new TreeSet<>();
  /** Turns each side has completed (scenario rules that start after a side's first turn). */
  final EnumMap<Side, Integer> sideTurns = new EnumMap<>(Side.class);
  /** Scenario objectives already scored (camps captured, extra cards drawn). */
  final Set<String> scored = new TreeSet<>();
  public int sideTurns(Side s) { return sideTurns.getOrDefault(s, 0); }

  Side active; int turn; Phase phase = Phase.CARD; Side winner; boolean draw;
  /** Catch-up (CatchUp): the last turn as it ended, whether a catch-up is under way, the pieces it may not order or
   *  un-order, and what the current turn's start had scored before its card. */
  CatchUp.TurnRecord lastTurn; boolean catchUp; final Set<Integer> catchUpLocked = new TreeSet<>(); int[] turnStartMark;
  /** A catch-up is in progress (the side catching up is the active side). */
  public boolean catchingUp() { return catchUp; }
  /** The side that may catch up now, or null. */
  public Side catchUpSide() { return CatchUp.available(this) ? lastTurn.side : null; }
  /** A catch-up now would leave something to do: a ship to order, move or battle (tried on a copy of the game). */
  public boolean catchUpUseful() {
    if (!CatchUp.available(this)) return false;
    try {
      Game g = again(); g.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", "?"));
      return g.catchUp && g.decision != null && (!g.decision.pieces.isEmpty() || g.continuing() != null);
    } catch (RuntimeException e) { return false; }
  }
  /** The side that would catch up (its last turn), whether or not it may now; null with Catch-up off or no turn ended. */
  public Side catchUpCandidate() { return options.contains(CatchUp.OPTION) && lastTurn != null && solo == null && epic == null && phase != Phase.OVER ? lastTurn.side : null; }
  /** Why the game ended (results recording): banners, sudden-death, concession, draw; null while it goes on. */
  String endReason;
  public String endReason() { return endReason; }
  /** The card played, the card it acts as (Counter Attack), the side's Command when it was played. */
  Card played, effective; int command;
  /** Solitaire card system (CDG Solo System, Power of Three), or null. */
  public Solo solo;
  Decision decision;
  int overrides;
  /** Leadership: the leader the card was issued to (0: none chosen yet; -1: the one-unit alternative). */
  int leadershipLeader;
  /** I Am Spartacus and Rally: the dice rolled, and those still to use (light, medium, heavy, leader). */
  int[] symbolsLeft; List<Face> cardDice = new ArrayList<>();
  /** The "order 1 unit of your choice" alternative is in force for this card. */
  boolean oneUnitChoice;
  /** Epic: the issue (card played) now being ordered; 0 in the standard game. */
  int curIssue;
  /** Epic Ancients II turn state, or null for the standard game. */
  public Epic epic;
  /** The card that ordered this piece (Epic: its own; standard: the turn's card). */
  public Card cardOf(Piece p) { return p.orderCard != null ? p.orderCard : effective; }
  /** The piece was ordered as "1 unit of your choice" (no card effects). */
  public boolean oneUnit(Piece p) { return p.orderCard != null ? p.oneUnit : oneUnitChoice; }
  /** Rolls made when the orders were given: an order can be taken back until anything more is rolled. */
  int rollsAtOrders;

  private Random rng;   // not final: liveDice() gives a game rebuilt from its record real chance again
  private Action current;
  private Consumer<String> logListener;

  /** Dice shown to the players: who rolled, why, the faces, and the result once known. */
  public static final class Roll {
    public final Side side; public final Msg title; public final List<Face> faces; public final int targetId; public Msg result;
    /** Results recording (cc-ue-core docs/results-hooks.md): the faces that would have hit for this roll, as the rules
     *  decided when it was counted (empty for rolls not made for hits, null if not recorded), and the hits and flags
     *  counted (-1 when they don't apply). A recording only: replays are unchanged. */
    public Set<Face> hitFaces; public int hits = -1, flags = -1;
    Roll(Side s, Msg t, List<Face> f, int target) { side = s; title = t; faces = new ArrayList<>(f); targetId = target; }
    @Override public String toString() { return title + ": " + faces + (result == null ? "" : " — " + result); }
  }

  // ------------------------------------------------------------------ construction / replay

  /** Swell cards in play: all movement -1 MP each (NEP.Q18). Set in 0.0.4 when the Weather cards are played. */
  public int swells;
  /** Squall cards in play: battle dice -1 each (NEP.Q18). */
  public int squalls;

  public Game(Scenario s) { this(s, new SecureRandom()); }
  public Game(Scenario s, Random rng) {
    this.scenario = s; this.board = s.buildBoard(); this.rng = rng;
    for (Side sd : Side.values()) { hands.put(sd, new ArrayList<>()); banners.put(sd, 0); bannerLog.put(sd, new ArrayList<>()); }
    int id = 1;
    for (Scenario.UnitDef u : s.units) {
      Piece p = new Piece(id++, u.side, u.kind, null, u.art, u.hex);
      p.blocks = u.blocks; p.startBlocks = u.blocks;   // a scenario may field a unit above or below the normal strength
      p.noRanged = u.noRanged; p.bow = u.bow; p.special = u.special; p.reserve = u.reserve; p.army = u.army; p.fixed = u.fixed; p.confine = u.confine;
      p.elite = u.elite; p.novice = u.novice; p.marines = u.marines; p.corvus = u.corvus; p.fire = u.fire; p.transport = u.transport; p.sails = u.sails;
      pieces.add(p);
    }
    for (Scenario.LeaderDef l : s.leaders) { Piece p = new Piece(id++, l.side, null, l.name, l.art, l.hex); p.reserve = l.reserve; p.army = l.army; p.confine = l.confine; pieces.add(p); }
    boolean epicDeck = s.cols >= 20;   // the Epic battlefield plays with the 100-card Epic Ancients II deck
    for (Card c : Card.values()) for (int i = 0; i < (epicDeck ? c.epicCount : c.count); i++) deck.add(c);
    applyScenarioRules();
    for (Board.Hex h : scenario.scalable) board.removeRamparts(h);   // scalable walls: their own rules, not rampart sides
  }
  /** Order cost (603 Sepeia, option GROVE:side): that side's unit in a forest hex of the Sacred Grove needs two orders
   *  from a Section card. */
  public int orderCost(Piece p) { return !p.isLeader() && option("GROVE:" + p.side) && p.hex != null && board.terrain(p.hex) == Board.Terrain.FOREST ? 2 : 1; }
  /** A hill for battle, or a hex the scenario says counts as one (308: the Gallic camps). */
  /** The number an eliminated ship's banner shows: its strength at the start of the combat that eliminated it (core
   *  v0.206.3), else its starting strength. */
  public int bannerStrength(Piece p) { return p.fightBlocks > 0 ? p.fightBlocks : p.startBlocks; }
  public boolean hill(Board.Hex h) { return h != null && (board.terrain(h) == Board.Terrain.HILL || scenario.hillAlso.contains(h)); }
  /** 308: a hill next to a forest is too steep to climb from that forest, and they do not battle each other. */
  public boolean steepForestHill(Board.Hex hill, Board.Hex forest) {
    return option("HILL_FOREST_STEEP") && hill != null && forest != null && board.terrain(hill) == Board.Terrain.HILL && board.terrain(forest) == Board.Terrain.FOREST && board.adjacent(hill, forest);
  }
  /** A Scalable City Wall hex. */
  public boolean wall(Board.Hex h) { return h != null && scenario.scalable.contains(h); }
  /** CCA's unit-changing scenario switches (legions, hoplites) do not exist at sea. */
  private void applyScenarioRules() {}
  /** Scenario leader rules (option LEADER_DIE:name): +1 Close Combat die, added after terrain maximums, for a unit
   *  the named leader is attached to (Julius Caesar Rule, Alexander). */
  public boolean leaderDie(Piece u) {
    Piece l = attachedLeader(u); if (l == null || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_DIE:") && l.name.contains(o.substring(11).replace('_', ' '))) return true;
    return false;
  }
  /** Scenario veterans (option VETERANS:leader; units special=Veterans; MF14 Coronea, Xenophon's Ten Thousand): a veteran
   *  unit in the named leader's hex or a hex adjacent to it battles with one additional die in Close Combat. */
  public boolean veteranDie(Piece u) {
    if (u.isLeader() || !u.specialIs("Veterans") || u.hex == null) return false;
    for (String o : rules()) if (o.startsWith("VETERANS:")) {
      String name = o.substring(9).replace('_', ' ');
      for (Piece l : pieces) if (l.isLeader() && !l.gone && l.hex != null && l.side == u.side && l.name != null && l.name.contains(name)
        && (l.hex.equals(u.hex) || board.adjacent(l.hex, u.hex))) return true;
    }
    return false;
  }
  /** Poor leadership (option POOR_LEADERS:name,name...; MF17 Granicus, the Persian satraps): the named leaders count
   *  leader symbols only for the unit they are attached to, not adjacent units, and a Leadership card issued to one
   *  orders only the unit he is attached to. He bolsters the morale of his own unit as usual. */
  public boolean poorLeader(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("POOR_LEADERS:")) for (String n : o.substring(13).split(",")) if (!n.isEmpty() && l.name.contains(n.replace('_', ' '))) return true;
    return false;
  }
  /** Named leaders (option NAMED_LEADERS:name,name...; MF20 Hellespont): see {@link #namedLeaderLost}. */
  public boolean namedLeader(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("NAMED_LEADERS:")) for (String n : o.substring(14).split(",")) if (!n.isEmpty() && l.name.equals(n.replace('_', ' '))) return true;
    return false;
  }
  /** Banners a leader is worth (rule LEADER_BANNERS:name=n, e.g. the optional "if Alexander is killed, he is worth 2
   *  Victory Banners"); 1 for every other piece. */
  public int leaderBanners(Piece p) {
    if (!p.isLeader() || p.name == null) return 1;
    for (String o : rules()) if (o.startsWith("LEADER_BANNERS:")) { String[] f = o.substring(15).split("="); if (f.length == 2 && p.name.contains(f[0].replace('_', ' '))) return Integer.parseInt(f[1]); }
    return 1;
  }
  /** Phalanx tactical inflexibility (rule PHALANX_INFLEXIBLE:side, optional in MF18 Issus): that side's heavy infantry,
   *  unsupported (fewer than two adjacent friendly units or leaders), battles with no more than 3 dice in Close Combat. */
  public boolean phalanxInflexible(Piece u) {
    return false;   // CCA phalanx rule: not at sea
  }
  /** Supported: two or more adjacent hexes hold friendly units or leaders (as for bolstered morale). */
  public boolean supported(Piece u) {
    int sup = 0;
    for (Board.Hex h : board.neighbours(u.hex)) { Piece f = unitAt(h), l = leaderAt(h); if ((f != null && f.side == u.side) || (f == null && l != null && l.side == u.side)) sup++; }
    return sup >= 2;
  }
  /** Roman Tactical Flexibility (rule TACTICAL_FLEX:side, optional in 120 Cynoscephalae, 121 Magnesia, 124 Pydna; with
   *  ":open", not when the phalanx stands in broken ground): that side's unsupported heavy infantry battles back against
   *  medium or heavy infantry with no more than 3 dice. */
  public boolean tacticalFlex(Piece phalanx, Piece attacker) { return false; }   // CCA Roman rule: not at sea
  /** A unit of the side has exited the battlefield for banners. */
  boolean exited(Side s) { for (Msg m : bannerLog.get(s)) if (m != null && "banner.exit".equals(m.key)) return true; return false; }
  /** Sunset (optional rule SUNSET, VV02): at the start of each turn two dice are rolled; a pair moves the sun down; the
   *  third ends the battle in a draw. */
  int sunset;
  void sunsetRoll() {
    if (!option("SUNSET") || phase == Phase.OVER) return;
    List<Face> f = rollDice(2);
    showRoll(active, Msg.of("roll.sunset"), f, -1);
    if (f.get(0) == f.get(1)) { sunset++; log("log.sunset", Msg.dice(f), sunset); }
    if (sunset >= 3) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.sunsetDraw"); }
  }
  /** Wagon Laager rule (option LAAGER:side, Expansion 4): the side whose wagon laager hexes they are, or null. */
  public Side laagerSide() { for (Side s : Side.values()) if (option("LAAGER:" + s)) return s; return null; }
  /** A foot unit in its own side's wagon laager. */
  public boolean ownLaager(Piece u) { return !u.isLeader() && u.kind.foot && u.hex != null && board.terrain(u.hex) == Board.Terrain.LAAGER && laagerSide() == u.side; }
  /** Start of a turn: a unit on an enemy wagon laager with no enemy unit next to it destroys it, for a banner. */
  void laagerRaids() {
    Side owner = laagerSide();
    if (owner == null || owner == active) return;
    for (Piece u : units(active)) {
      if (board.terrain(u.hex) != Board.Terrain.LAAGER) continue;
      boolean enemyNear = false;
      for (Board.Hex n : board.neighbours(u.hex)) { Piece e = unitAt(n); if (e != null && e.side != active) enemyNear = true; }
      if (enemyNear) continue;
      board.setTerrain(u.hex, Board.Terrain.CLEAR);
      log("log.laagerDestroyed", Msg.p(u), u.hex);
      if (phase != Phase.OVER) gainBanner(active, Msg.of("banner.camp"));
    }
  }
  /** Fright at First Sight (rule ELEPHANT_FRIGHT:side, 116 Heraclea): that side's infantry may not ignore flags rolled
   *  by an elephant in Close Combat, leader or support notwithstanding. */
  public boolean elephantFright(Piece target, Piece elephant) {
    if (target.isLeader() || !elephant.kind.elephant()) return false;
    if (option("ELEPHANT_FRIGHT_ALL:" + target.side)) return true;   // 417: any Roman unit, the Praetorian Guard too
    return target.kind.foot && !target.kind.warMachine() && option("ELEPHANT_FRIGHT:" + target.side);
  }
  /** Command cards each side has lost with its named leaders (MF20). */
  final EnumMap<Side, Integer> commandLost = new EnumMap<>(Side.class);
  /** Draws a side forgoes at the end of its own turn (a named leader lost during that turn; MF20). */
  final EnumMap<Side, Integer> drawsLost = new EnumMap<>(Side.class);
  /** The army's Command: the scenario's cards less those lost with named leaders. */
  public int commandCards(Side s) { return Math.max(0, scenario.cards.get(s) - commandLost.getOrDefault(s, 0)); }
  /** The Command hand side s is entitled to now, between turns (not the count of the moment): the scenario's cards less
   *  any lost, plus a banner count's extra cards once drawn; solo, the hand size marker. For the hand window's size
   *  (core HandWin.Host.handSize, v0.248.0). */
  public int entitledHand(Side s) {
    if (solo != null && solo.level.get(s) != null) return solo.level.get(s);
    int[] bc = scenario.bannerCards.get(s);
    return commandCards(s) + (bc != null && scored.contains("cards:" + s) ? bc[1] : 0);
  }
  /** MF20: a named leader lost reduces his army's Command by one card. In his own army's turn it draws one card fewer at
   *  the end of the turn; in the opponent's turn one of his army's cards, chosen at random, is discarded. An army that
   *  loses both its named leaders loses the battle at once. */
  void namedLeaderLost(Piece p) {
    if (!namedLeader(p)) return;
    Side s = p.side;
    commandLost.merge(s, 1, Integer::sum);
    if (solo != null) { solo.levelChanged(this, s, Math.max(1, solo.level.get(s) - 1)); log("log.namedLeaderOwnTurn", Msg.p(p), s, solo.level.get(s)); }   // solo systems: the hand size marker (CDG playsheet)
    else if (s == active) { drawsLost.merge(s, 1, Integer::sum); log("log.namedLeaderOwnTurn", Msg.p(p), s, commandCards(s)); }
    else if (!hands.get(s).isEmpty()) { Card c = hands.get(s).remove(rand(hands.get(s).size())); discard.add(c); log("log.namedLeaderDiscard", Msg.p(p), s, c, commandCards(s)); }
    else log("log.namedLeaderOwnTurn", Msg.p(p), s, commandCards(s));
    int named = 0, lost = 0;
    for (Piece l : pieces) if (l.side == s && namedLeader(l)) { named++; if (l.gone) lost++; }
    if (named >= 2 && lost == named && phase != Phase.OVER) { winner = s.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.namedLeadersLost", s, winner); }
  }
  /** Julius Caesar Rule (option LEADER_MOVE2:name): a foot unit (not a war machine) with the named leader attached may
   *  move two hexes and still Close Combat. */
  public boolean leaderMove2(Piece u) {
    if (u.isLeader() || !u.kind.foot || u.kind.warMachine()) return false;
    Piece l = attachedLeader(u); if (l == null || l.name == null) return false;
    for (String o : rules()) if (o.startsWith("LEADER_MOVE2:") && l.name.contains(o.substring(13).replace('_', ' '))) return true;
    return false;
  }

  /** Deals the opening hands. Recorded as the first history entry. */
  public void start() { start(Collections.emptySet()); }
  public void start(Set<String> opts) { apply(startAction(opts)); }
  /** Games from 0.0.49: End turn before the draw (core PlayFlow.askEndTurn, v0.143.0; standard, as CCN 0.1.476): when a
   *  turn's play is over its player presses End turn before the card is drawn, so Back can still take back the last step.
   *  Games saved before go on without it; solo play and Epic keep their own end of turn. */
  public static final String END_DRAW = "END_DRAW";
  /** Touch move (core PlayFlow.undoAllowed, v0.143.0; standard "Touch move", as CCN): a game option chosen at the start;
   *  nothing can be taken back, a Command card's play included. */
  public static final String TOUCH_MOVE = "TOUCH_MOVE";
  /** Confirmed rolls (core docs/confirmed-rolls.md, as CCN, Ancients and Medieval UE): before each roll the side about to
   *  roll presses Ready, and the other side sees each roll coming (the defender stands or answers, and sees a fire,
   *  Archers, a Battle Back or a ram back) before the dice fall. A tick in the browser for a game against a person. */
  public static final String CONFIRM_ROLLS = "CONFIRM_ROLLS";
  public boolean confirmRolls() { return options.contains(CONFIRM_ROLLS); }
  // ------------------------------------------------------------------ the Manual level (as CCA UE #32 / CCN UE #282)
  /** The sides playing in Manual, and those of them Supervised (the rules monitor reports). */
  final java.util.EnumSet<Side> manual = java.util.EnumSet.noneOf(Side.class), supervised = java.util.EnumSet.noneOf(Side.class);
  /** Is side s playing in Manual? */
  public boolean manual(Side s) { return s != null && manual.contains(s); }
  /** Is any side in Manual (the computer does not play then)? */
  public boolean anyManual() { return !manual.isEmpty(); }
  /** The whole table in Manual (every side). */
  public boolean allManual() { return manual.size() == Side.values().length; }
  public boolean supervised(Side s) { return s != null && supervised.contains(s); }
  /** When each side went into Manual (the action count) and its hand then. */
  final Map<Side, Integer> manualFrom = new EnumMap<>(Side.class), manualHand = new EnumMap<>(Side.class);
  /** The spans of actions played with a side in Manual, [first, last] (1-based), for the log and the results. */
  final List<int[]> manualSpans = new ArrayList<>();
  public List<int[]> manualSpans() { List<int[]> l = new ArrayList<>(); for (int[] x : manualSpans) l.add(x.clone()); if (!manual.isEmpty()) { int f = Integer.MAX_VALUE; for (int v : manualFrom.values()) f = Math.min(f, v); l.add(new int[] { f, history.size() }); } return l; }
  /** Back to the rules: what must be put right first (empty when the position is sound): one ship and one Leader a hex,
   *  blocks within strength, and the hand the rules say the side holds now (its Command, less the card in play on its own
   *  turn and an Archers card played in defence this turn, drawn back at the turn's end; Epic: no more than its Command). */
  public List<Msg> returnCheck(Side s) {
    List<Msg> l = new ArrayList<>(); Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : pieces) {
      if (p.gone || p.hex == null) continue;
      (p.isLeader() ? leaders : units).merge(p.hex, 1, Integer::sum);
      if (!p.isLeader() && (p.blocks < 1 || p.blocks > Math.max(p.kind.blocks, p.startBlocks))) l.add(Msg.of("check.blocks", Msg.p(p), p.blocks));
    }
    for (Map.Entry<Hex, Integer> e : units.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackUnits", e.getKey()));
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackLeaders", e.getKey()));
    if (solo != null || hh != null) return l;   // solo card systems and hidden hands: the hand is the system's own
    int n = hands.get(s).size(), cmd = commandCards(s);
    if (epic != null) { if (n > cmd) l.add(Msg.of("check.cardsCommand", s, n, cmd)); return l; }
    int fs = Collections.frequency(firstStrikeDraws, s);
    int want = cmd - (s == active && played != null ? 1 : 0) - fs;
    if (n != want) l.add(Msg.of("check.cardsCommand", s, n, want));
    return l;
  }
  /** A battle (or other procedure) is part-way through: leaving Manual then resumes from the start of the active side's turn. */
  public boolean halfFought() { return !procs.isEmpty(); }
  /** Play resumes at the start of a side's turn: the card in play goes back to its hand, the turn begins again. */
  void resumeTurn(Side s) {
    if (played != null && !hands.get(active).contains(played) && !discard.contains(played)) hands.get(active).add(played);
    procs.clear(); active = s;
    turnRollStart = battleRollStart = rolls.size();
    for (Piece p : pieces) p.resetTurn();
    routes.clear();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); oneUnitChoice = false;
    log("log.resumeTurn", s);
    turnCards();
  }
  /** Back to the rules as the position stands: the step in hand worked out afresh from the board (no procedure under way). */
  void rulesGoOn() {
    if (!procs.isEmpty() || phase == Phase.OVER || phase == Phase.CARD || phase == Phase.END) return;
    if (decision != null && decision.kind != Kind.ORDER && decision.kind != Kind.MOVE && decision.kind != Kind.COMBAT) return;
    phaseDecision();
  }

  /** Combat is over and its finish button draws and ends the turn (the button is named for that). */
  public boolean combatOverDraws() { return Combat.overAndDraws(this); }
  public boolean touchMove() { return !ccue.engine.PlayFlow.undoAllowed(options.contains(TOUCH_MOVE)); }
  public static Action startAction(Set<String> opts) {
    Set<String> o = new TreeSet<>(opts); o.add(SEEDED);
    o.add("FS_PAUSE");   // games from 0.1.3: the First Strike pause keeps hands hidden
    o.add(Combat.AUTO_IGNORE);   // games from 0.0.43: flags ignored without asking when a retreat would only cost blocks
    o.add(Combat.FEWEST_IGNORE);   // games from 0.0.54: only the fewest flags that save blocks (Mark 29 Dec 2026)
    o.add(END_DRAW);   // games from 0.0.49: End turn before the draw
    o.add(Orders.NONE_ON_BOARD);   // games from 0.0.82: "order 1 unit" only with none of the named units on the board (Mark 30 Dec 2026)
    o.add(Combat.ENDS_ITSELF);   // games from 0.0.96: combat ends by itself when no ship can battle (core v0.210.3)
    o.add(Combat.BB_ASK);   // games from 0.0.96: every Battle Back asked, with a Decline (core v0.209.3; Neptune 8 "may Battle Back")
    o.add(CatchUp.OPTION);   // games from 0.0.102: Catch-up in More… (provisional picks, CatchUp)
    o.add(Combat.KNOWN_CARDS);   // games from 0.0.90: pauses count out only the cards both players know (core v0.203.0)
    List<String> a = new ArrayList<>(); a.add("START"); a.addAll(o);
    return new Action(Action.Type.CONCEDE, a.toArray(new String[0]));
  }
  public boolean option(String o) { return options.contains(o) || scenario.option(o) || (options.contains(OPTIONAL_RULES) && scenario.optionals.contains(o)); }
  /** Start option: the scenario's optional rules (its "optional:" keys) are in force. */
  public static final String OPTIONAL_RULES = "OPTIONAL_RULES";
  /** The scenario's rule keys in force: its options, and its optional rules when the players chose them. */
  public List<String> rules() {
    List<String> l = new ArrayList<>(scenario.options);
    if (options.contains(OPTIONAL_RULES)) l.addAll(scenario.optionals);
    return l;
  }
  public Set<String> options() { return Collections.unmodifiableSet(options); }
  // ------------------------------------------------------------------ hidden hands (HiddenHands; as CCN UE)
  /** Hidden hands (option HiddenHands.OPTION with service dice), or null. */
  HiddenHands hh;
  /** The hidden-hands view a replay into this game starts with (restore, replayHidden). */
  transient HiddenHands hhBefore;
  /** Hidden hands are in use: cards nobody has shown are held as stand-ins (HiddenHands). */
  public boolean hiddenHands() { return hh != null; }
  /** Hidden hands: this computer's own cards (k to {card, salt}, or null) and its side, so its own hand shows the cards
   *  they are; omniscient once the game's cards are published. */
  public void hiddenView(java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient; hhBefore = v;
    if (hh != null) hh.keep(v);
  }
  public List<ccue.engine.Hands.Slot> hiddenHeld(Side s) { return hh == null ? Collections.emptyList() : hh.held(s); }
  public ccue.engine.Hands.Slot hiddenSlot(int k) { return hh == null ? null : hh.slots.get(k); }
  public Side hiddenOwner(int k) { return hh == null ? null : hh.owner.get(k); }
  /** Hidden hands: whether the deals are signed with their place in the game (games from 0.0.14), and that place. */
  public boolean hiddenProof() { return hh != null && hh.proof; }
  public String hiddenPlace() { return hh == null ? ccue.engine.Hands.OPENING : hh.place; }
  /** Whether the game has shown card k (played, discarded, drawn face up), or published every card. */
  public boolean hiddenWasShown(int k) { return hh != null && (hh.published || hh.shown.containsKey(k)); }
  public int hiddenLastDeal() { return hh == null ? 0 : hh.lastDeal; }
  /** Hidden hands: the deals asked for so far that this game never used (a turn taken back, or a card asked for early). */
  public int hiddenUnused() { return hh == null ? 0 : hh.unused(); }
  public int hiddenK(Card standIn) { return hh == null ? -1 : hh.kOf(standIn); }
  public Map<Integer, String[]> hiddenShown() { return hh == null ? Collections.emptyMap() : hh.shownCards(); }
  public String hiddenGame() { return hh == null ? null : hh.gameId; }
  public String hiddenModule() { return hh == null ? null : hh.module; }
  public static String hiddenSeat(Side s) { return HiddenHands.seat(s); }
  /** Hidden hands: the card a stand-in is, as this computer knows it (its own cards), else the card as given. */
  public Card seen(Card c) { return hh == null ? c : hh.seen(c); }
  /** Whether side s may hold card c as every computer sees it: in hand, or (hidden hands) among its hidden cards while
   *  not every copy has been seen. The rules ask on this, never on a hidden card itself. */
  boolean mayHold(Side s, Card c) {
    List<Card> h = hands.get(s);
    if (h.contains(c)) return true;
    if (hh == null) return false;
    boolean hidden = false; for (Card x : h) if (x.isHidden()) { hidden = true; break; }
    if (!hidden) return false;
    int seen = Collections.frequency(discard, c) + Collections.frequency(weather, c) + (played == c ? 1 : 0);
    for (Side sd : Side.values()) seen += Collections.frequency(hands.get(sd), c);
    return seen < c.count;
  }
  /** Hidden hands: a stand-in is turned into the card it is wherever it lies (every computer, as the action reveals it). */
  void swapCard(Card ph, Card c) {
    for (Side sd : Side.values()) Collections.replaceAll(hands.get(sd), ph, c);
    if (decision != null) Collections.replaceAll(decision.cards, ph, c);
  }
  /** Replays a history with hidden hands seen by this computer (opener: its own cards, or every card once published). */
  public static Game replayHidden(Scenario s, List<String> encoded, java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient;
    return replay(s, encoded, v);
  }
  public String diceGame() { for (String o : options) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  public int nextServiceSeq() { return lastServiceN() + 1; }
  /** The highest dice-service number used so far in this game's history (numbers taken by undone actions are not
   *  seen here; the service then says which number comes next). */
  public int lastServiceN() { int n = 0; for (Action a : history) n = Math.max(n, a.serviceN()); return n; }
  /** The action being applied came from the dice service with a number after a gap (numbers used by undone actions). */
  transient boolean serviceReroll;

  public static Game replay(Scenario s, List<String> encoded) {
    java.util.function.IntFunction<String[]> pub = HiddenHands.publishedIn(encoded);   // hidden hands, published: every card shown
    if (pub == null) return replay(s, encoded, null);
    HiddenHands v = new HiddenHands("", "", true); v.opener = pub; v.omniscient = true;
    return replay(s, encoded, v);
  }
  /** This game replayed in full; with hidden hands as this computer sees it (its own cards known), so a trial step on the
   *  screen (would it be legal? where would it lead?) is judged as this player's game, not on stand-ins (Napoleonics'
   *  bot test, 31 Dec 2026). */
  public Game again() {
    if (hh == null) return replay(scenario, encodedHistory());
    HiddenHands v = new HiddenHands("", "", true); v.keep(hh);
    return replay(scenario, encodedHistory(), v);
  }
  /** A live game rebuilt from its record (a save or log opened, Back, Reset, a state received) rolls from here on with
   *  real chance, never from replay's fixed Random(0): with it, every roll made here after a rebuild followed the same
   *  sequence (2 Jan 2027, as Medieval's Game.liveDice). Returns this game. */
  public Game liveDice() { rng = new SecureRandom(); return this; }
  /** Would applying a here end the turn (or hand play to the other side)? Tried on a copy with a fresh copy of a, so a
   *  itself carries nothing from the trial: applying a to the copy wrote the copy's fixed dice onto it, and the computer's
   *  real step then rolled them (every bot step made while its card showed, 0.0.91 to 0.0.103; 2 Jan 2027). */
  public boolean endsTurnIfApplied(Action a) {
    Game c = replay(scenario, encodedHistory()); int t = c.turn(); Side act = c.active();
    c.apply(a.fresh());
    return c.turn() != t || c.active() != act;
  }
  /** Hidden hands: the game's cards have been published into it (the game is over). */
  public boolean hiddenPublished() { return hh != null && hh.published; }
  static Game replay(Scenario s, List<String> encoded, HiddenHands view) {
    Game g = new Game(s, new Random(0)); g.hhBefore = view;
    for (String e : encoded) g.applyRecorded(Action.decode(e));
    return g;
  }
  public List<String> encodedHistory() { List<String> l = new ArrayList<>(); for (Action a : history) l.add(a.encode()); return l; }
  public void setLogListener(Consumer<String> l) { logListener = l; }

  // ------------------------------------------------------------------ public queries

  public Decision decision() {
    if (hh != null && decision != null && decision.kind == Kind.RESPOND && hh.viewer == decision.side && hh.viewer != null) {   // hidden hands: a reply only with the card in the seen hand
      List<Card> mine = hh.seen(hands.get(decision.side));
      Decision d = decision.copyWithCards(decision.cards);
      if (!mine.contains(Card.ARCHERS)) d.options.remove("ARCHERS");
      if (!mine.contains(Card.REINFORCED_RAMS)) d.options.remove("RRAMS");
      return d;
    }
    if (hh == null || decision == null || hh.seen(decision.cards) == decision.cards) return decision;
    Decision d = decision.copyWithCards(hh.seen(decision.cards));   // hidden hands: this computer's own cards as they are
    if (d.kind == Kind.PLAY_CARD && d.side != null) {   // a reply card is offered only when the seen hand has nothing else
      boolean other = false; for (Card c : d.cards) if (!c.isHidden() && !reply(c)) other = true;
      if (other) d.cards.removeIf(Game::reply);
    }
    return d;
  }
  public Side active() { return active != null ? active : scenario.first; }
  public int turn() { return turn; }
  public Phase phase() { return phase; }
  public Side winner() { return winner; }
  public boolean isDraw() { return draw; }
  public Card played() { return played; }
  public Card effectiveCard() { return effective; }
  public int command(Side s) { return hands.get(s).size(); }
  /** The hand's size as shown (core standards, "A hand's size keeps the card played this turn"; Mark, 20 Nov 2026): the
   *  cards in s's hand plus the card it played from that hand this turn, until the turn's draw, so playing a card does
   *  not make the count drop by one. Only the turn's card counts (not a reply card or one discarded by a correction);
   *  the solo systems' cards are not played from this hand. */
  public int handShown(Side s) {
    int n = hands.get(s).size();
    if (s != active || played == null || solo != null) return n;
    return phase == Phase.ORDER || phase == Phase.MOVE || phase == Phase.COMBAT || phase == Phase.MOVE2 ? n + 1 : n;
  }
  public List<Card> hand(Side s) { return Collections.unmodifiableList(hh == null ? hands.get(s) : hh.seen(hands.get(s))); }   // (hidden hands: this computer's own cards as they are)
  public int deckSize() { return deck.size(); }
  public int discardSize() { return discard.size(); }
  public List<Card> discardPile() { return Collections.unmodifiableList(discard); }
  public int banners(Side s) { return banners.get(s) + (dynamicBanners() ? heldBanners(s) : 0); }
  public List<Msg> bannerLog(Side s) { return Collections.unmodifiableList(bannerLog.get(s)); }
  public int bannersNeeded() { return scenario.banners; }
  /** The banners a side needs: more once a reserve that raises it has been called in (410 Mons Graupius). */
  public int bannersNeeded(Side s) {
    int n = scenario.banners;
    for (Scenario.Reserve r : scenario.reserves) if (r.side == s && r.extraBanners > 0 && reserveCalled(r.group)) n += r.extraBanners;
    return n;
  }
  /** A reserve group has been called onto the battlefield. */
  public boolean reserveCalled(String group) { for (Piece p : pieces) if (group.equals(p.reserve) && (p.hex != null || p.gone)) return true; return false; }
  public List<String> log() { return Collections.unmodifiableList(log); }
  public List<Msg> logMsgs() { return Collections.unmodifiableList(logMsgs); }
  public int overrideCount() { return overrides; }
  public String sideName(Side s) { return scenario.sideName.get(s); }
  public List<Piece> pieces() { return Collections.unmodifiableList(pieces); }
  public Piece piece(int id) { for (Piece p : pieces) if (p.id == id) return p; throw new IllegalArgumentException("No piece " + id); }
  public int historySize() { return history.size(); }
  /** No Command card played yet (Save scenario saves the battle only up to then). */
  public boolean beforeFirstCard() { for (Action a : history) if (a.type == Action.Type.PLAY_CARD) return false; return true; }
  public List<Face> cardDice() { return Collections.unmodifiableList(cardDice); }
  /** I Am Spartacus and Rally: the symbols rolled and not yet used (light, medium, heavy, leader), or null. */
  public int[] symbolsLeft() { return symbolsLeft == null ? null : symbolsLeft.clone(); }
  /** Did step i roll dice or draw cards (so Undo and Reset never go back past it)? */
  public boolean stepRevealed(int i) { if (i < 0 || i >= history.size()) return false; Action a = history.get(i); return !a.rolls.isEmpty() || a.seed != null || a.hiddenParts(); }
  /** Was step i a Manual correction (an umpire override), which stays? */
  public boolean stepCorrection(int i) { return i >= 1 && i < history.size() && history.get(i).type == Action.Type.OVERRIDE; }
  public Phase stepPhase(int step) { return step >= 0 && step < stepPhase.size() ? stepPhase.get(step) : null; }
  public int stepTurn(int step) { return step >= 0 && step < stepTurn.size() ? stepTurn.get(step) : -1; }
  /** The first action, encoded (the game's identity for Redo and test reports), or null before the start. */
  public String firstAction() { return history.isEmpty() ? null : history.get(0).encode(); }
  public boolean lastStepRevealed() { return !history.isEmpty() && (!history.get(history.size() - 1).rolls.isEmpty() || history.get(history.size() - 1).seed != null); }

  /** Click to Roll: the dice a attacking d would roll now, and the faces that would hit (Combat.diceByRules/hitFaces). */
  public int diceByRules(Piece a, Piece d) { return Combat.diceByRules(this, a, d); }
  public List<Face> hitFaces(Piece a, Piece d) { return Combat.hitFaces(this, a, d); }
  public Piece unitAt(Hex h) { if (h == null) return null; for (Piece p : pieces) if (!p.gone && !p.isLeader() && h.equals(p.hex)) return p; return null; }
  public Piece leaderAt(Hex h) { if (h == null) return null; for (Piece p : pieces) if (!p.gone && p.isLeader() && h.equals(p.hex)) return p; return null; }
  public boolean occupied(Hex h) { return unitAt(h) != null || leaderAt(h) != null; }
  public Piece attachedLeader(Piece unit) { return unit.hex == null || unit.isLeader() ? null : leaderAt(unit.hex); }
  public boolean isLoneLeader(Piece p) { return p.isLeader() && !p.gone && unitAt(p.hex) == null; }
  /** A side's pieces on the battlefield. */
  List<Piece> own(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s) l.add(p); return l; }
  List<Piece> units(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s && !p.isLeader()) l.add(p); return l; }
  /** Pieces waiting off the battlefield to enter (e.g. an ambush force). */
  public List<Piece> reserves(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex == null && p.side == s) l.add(p); return l; }
  /** An enemy unit (not a lone leader) next to this hex. */
  boolean adjacentEnemyUnit(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n); if (u != null && u.side != s) return true; } return false; }
  /** Any enemy piece (unit or lone leader) next to this hex. */
  boolean adjacentEnemy(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n), l = leaderAt(n); if ((u != null && u.side != s) || (u == null && l != null && l.side != s)) return true; } return false; }

  /** Where an ordered piece may move now (destination -> hexes moved). */
  /** Movement signs for the UI: { stops there, no battle after the move } (core MoveSigns). */
  public boolean[] moveSigns(Piece p, Hex to, int n) { return Moves.signs(this, p, to, n); }
  public Map<Hex, Integer> destinations(Piece p) { return Moves.canMove(this, p) ? Moves.destinations(this, p) : Collections.emptyMap(); }
  /** The order on this piece may still be taken back (UNORDER), re-opening the orders if need be. */
  public boolean canUnorder(Piece p) { return Orders.canUnorder(this, p); }
  /** Why an ordered ship of the side on turn cannot battle at all now ("why.<key>[:n]"), or null (core v0.206.0). */
  public String whyNoBattle(Piece p) { return Combat.whyNoBattle(this, p); }
  /**
   * An ordered ship with no legal action left this turn, on the board as it is now (core UnitStates "done goes grey", core
   * v0.129.0): no move, ram or Diekplus left, no target to battle, and no second move to come (Move-Fire-Move). Display
   * only, from the board and the cards played, never a hand. A Leader is never active on his own (NEP.Q9): spent.
   */
  public boolean spent(Piece p) {
    if (!p.ordered || p.gone || p.hex == null || p.side != active) return false;
    if (p.isLeader()) return true;
    boolean second = cardOf(p) == Card.MOVE_FIRE_MOVE && !p.secondMoveDone;   // the second move still to come
    switch (phase) {
      case MOVE:
        if (!destinations(p).isEmpty() || !ramOptions(p).isEmpty() || !diekOptions(p).isEmpty()) return false;
        return !second && Combat.targets(this, p).isEmpty();
      case COMBAT: return !second && Combat.targets(this, p).isEmpty();
      case MOVE2: return destinations(p).isEmpty();
      default: return false;
    }
  }
  /** The unit may leave the battlefield now for banners (MOVE|id|OFF). */
  public boolean canExit(Piece p) { return Moves.canExit(this, p); }
  /** Neptune rams: each enemy ship this ship can ram now, with the hexes it can ram from (NEP.R.RAM). */
  public Map<Hex, List<Hex>> ramOptions(Piece p) { return phase == Phase.MOVE && p.side == active ? Moves.ramOptions(this, p) : Collections.emptyMap(); }
  /** Neptune Diekplus: each enemy ship this ship can pass through now, with the hexes it can approach from (NEP.R.DIEK). */
  public Map<Hex, List<Hex>> diekOptions(Piece p) { return phase == Phase.MOVE && p.side == active ? Moves.diekOptions(this, p) : Collections.emptyMap(); }
  /** The hex a Diekplus from this approach through this enemy hex comes out in. */
  public Hex diekExit(Hex from, Hex enemy) { return Moves.diekExit(this, from, enemy); }
  /** The ship part-way through its move after a Diekplus, or null. */
  public Piece continuing() { return phase == Phase.MOVE ? Moves.continuing(this) : null; }
  /** What an ordered unit may battle now. */
  /** Rules notes (core RulesNote): why the rules refuse a move to the hex, or a battle against it ("why.<key>[:n]"), or null. */
  public String whyNot(Piece p, Hex h) { return phase == Phase.MOVE || phase == Phase.MOVE2 ? Moves.whyNot(this, p, h) : null; }
  /** The hexes blocking the line of sight between two hexes, or null when it is clear (the line of sight thread). */
  public java.util.Set<Hex> losBlockers(Hex from, Hex to) { return Combat.losBlockers(this, from, to); }
  public String whyNoAttack(Piece p, Hex h) { return phase == Phase.COMBAT ? Combat.whyNoAttack(this, p, h) : null; }
  public List<Hex> targets(Piece p) { return phase == Phase.COMBAT ? Combat.targets(this, p) : Collections.emptyList(); }
  /** Battle dice the unit would roll against this target now (before any Evade or First Strike), for the UI. */
  public int previewDice(Piece a, Hex t) {
    Piece d = Combat.enemyAt(this, t, a.side); if (d == null) return 0;
    Combat.Strike s = new Combat.Strike(new Combat.Seq(), a, d, Board.distance(a.hex, t) > 1 ? Combat.Strike.Type.RANGED : Combat.Strike.Type.CLOSE);
    return Math.max(0, s.dice(this, a, d));
  }

  // ------------------------------------------------------------------ action entry

  /** Apply a fresh local action (randomness is generated and recorded). Throws IllegalArgumentException if illegal. */
  public void apply(Action a) {
    if (!a.rolls.isEmpty()) throw new IllegalArgumentException("Fresh actions carry no randomness");
    applyRecorded(a);
  }

  /** Apply an action that may carry recorded randomness (from the network, a log or a save). */
  public void applyRecorded(Action a) {
    List<String> before = encodedHistory();
    try {
      current = a; a.resetDraws();
      if (a.prov == 'P') {
        String[] f = a.proof == null ? new String[0] : a.proof.split(":");
        if (f.length != 3 || !Fair.seed(f[0], f[1], a.core()).equals(a.seed)) throw new IllegalArgumentException("Secure roll does not check out");
        String head = chainHeads.getOrDefault(f[2], f[2]);
        if (Fair.stepsTo(f[1], head, Fair.CHAIN) < 0) throw new IllegalArgumentException("Secure roll does not check out");
        chainHeads.put(f[2], f[1]);
      }
      serviceReroll = false;
      if (a.prov == 'S') {   // from the dice service: proof "n:signature" over this game's id, n, the action's own fingerprint and the seed
        String gid = diceGame();
        if (gid == null && a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) for (String o : a.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        int n = a.serviceN(), last = lastServiceN();
        String sig = a.proof == null || a.proof.indexOf(':') < 0 ? "" : a.proof.substring(a.proof.indexOf(':') + 1);
        // numbers only go up; a jump means numbers were used by actions later undone (shown as a re-roll)
        boolean ok = gid != null && n > last && (last > 0 || n == 1) && Fair.serviceSigned(Fair.serviceMessage(gid, n, Fair.actionHash(a.core()), a.seed), sig);
        if (!ok) throw new IllegalArgumentException("Dice service roll does not check out");
        serviceReroll = n > last + 1;
      }
      if (hh != null) hh.begin(this, a);   // hidden hands: the service's deals checked, revealed cards turned up
      int atTurn = turn; Phase atPhase = phase; Side actor = actorOf(a);
      dispatch(a);
      pump();
      if (dynamicBanners() && phase != Phase.OVER) { checkVictory(); if (phase == Phase.OVER) pump(); }   // held objectives count at once
      if (hh != null) { hh.end(this); if (hh.unusedNow > 0) log("log.handsUnused", hh.unusedNow); hh.moved(a); }   // hidden hands: every deal used, every card that left its owner's hand shown
      history.add(a); stepActor.add(actor); stepTurn.add(atTurn); stepPhase.add(atPhase);
    } catch (RuntimeException ex) {
      restore(before);
      throw ex instanceof IllegalArgumentException ? ex : new IllegalArgumentException(ex.toString(), ex);
    } finally { current = null; }
  }

  /** Put the game back as it was (after a rejected action): replay, then take every field of the replayed game. */
  private void restore(List<String> enc) {
    HiddenHands oldHh = hh != null ? hh : hhBefore;
    Game g = replay(scenario, enc, oldHh);
    try {
      for (Field f : Game.class.getDeclaredFields()) {
        int m = f.getModifiers();
        if (Modifier.isStatic(m)) continue;
        String n = f.getName();
        if (n.equals("scenario") || n.equals("board") || n.equals("rng") || n.equals("current") || n.equals("logListener")) continue;
        Object v = f.get(g);
        if (!Modifier.isFinal(m)) { f.set(this, v); continue; }
        Object mine = f.get(this);
        if (mine instanceof Collection) { ((Collection<Object>) mine).clear(); ((Collection<Object>) mine).addAll((Collection<?>) v); }
        else if (mine instanceof Map) { ((Map<Object, Object>) mine).clear(); ((Map<Object, Object>) mine).putAll((Map<?, ?>) v); }
      }
    } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    board.copyTerrain(g.board);
    if (hh != null) hh.keep(oldHh);   // hidden hands: this computer's key and side stay
  }

  int rand(int n) {
    int v;
    if (current != null && current.rollCursor < current.rolls.size()) {
      v = current.rolls.get(current.rollCursor++);
      if (v < 0 || v >= n) throw new IllegalArgumentException("Recorded random value out of range");
    } else if (current != null && (current.seed != null || options.contains(SEEDED))) {
      if (current.seed == null) { byte[] b = new byte[32]; for (int i = 0; i < 32; i++) b[i] = (byte) rng.nextInt(256); current.withSeed('L', Fair.hex(b), null); }
      current.drew = true;
      v = current.next(n);
    } else {
      v = rng.nextInt(n);
      if (current != null) { current.rolls.add(v); current.rollCursor++; }
    }
    return v;
  }
  Face rollDie() { return Face.DIE[rand(6)]; }
  List<Face> rollDice(int n) { List<Face> l = new ArrayList<>(); for (int i = 0; i < n; i++) l.add(rollDie()); return l; }
  /** A roll shown to the players; rolls not made for hits record no hit faces (results recording). */
  Roll showRoll(Side s, Msg title, List<Face> f, int target) {
    Piece t = null;
    if (target >= 0) try { t = piece(target); } catch (RuntimeException e) { t = null; }
    if (t != null && !t.gone && !t.isLeader() && (t.fightStep != history.size() || t.fightBy != s)) { t.fightBlocks = t.blocks; t.fightStep = history.size(); t.fightBy = s; }
    Roll r = new Roll(s, title, f, target); r.hitFaces = EnumSet.noneOf(Face.class); rolls.add(r); return r;
  }

  void log(String key, Object... args) { log(new Msg(key, args)); }
  void log(Msg m) {
    String s = Text.EN.render(this, m); logMsgs.add(m); log.add(s); logStep.add(current != null ? history.size() : -1);
    logMark.add(current != null && current.drew ? (current.secured() ? (serviceReroll ? 'R' : 'S') : 'U') : ' ');
    if (logListener != null) logListener.accept(s);
  }
  public char logMark(int i) { return i < logMark.size() ? logMark.get(i) : ' '; }
  /** The history step that wrote log line i, or -1. */
  public int logStep(int i) { return i < logStep.size() ? logStep.get(i) : -1; }
  /** The side whose action a history step was, or null. */
  public Side stepActor(int step) { return step >= 0 && step < stepActor.size() ? stepActor.get(step) : null; }
  Side actorOf(Action a) {
    if (a.type == Action.Type.OVERRIDE && !a.args.isEmpty()) { try { return Side.valueOf(a.arg(0)); } catch (RuntimeException e) { } }
    return decision != null ? decision.side : null;
  }
  /** A history step's index as the Dice record shows it ("t4.57": turn 4, step 57; core standards "Dice record"), or null. */
  public String stepIndex(int step) { return step < 0 || step >= stepTurn.size() ? null : "t" + stepTurn.get(step) + "." + step; }
  /** The Fair Play service's roll number of a history step, or 0. */
  public int serviceNAt(int step) { if (step < 0 || step >= history.size()) return 0; Action a = history.get(step); return a.prov == 'S' ? a.serviceN() : 0; }
  /** How a history step's dice or draw were secured: ' ' none rolled or drawn, 'S' secured, 'L' not secured. */
  public char randomAt(int step) { if (!stepRevealed(step)) return ' '; return history.get(step).secured() ? 'S' : 'L'; }
  public boolean secureGame() { for (Action a : history) if (a.secured()) return true; return false; }
  public String en(Msg m) { return Text.EN.render(this, m); }
  Decision dec(Kind k, Side s, String key, Object... args) { Msg m = new Msg(key, args); return new Decision(k, s, m, en(m)); }
  GameError err(String key, Object... args) { Msg m = new Msg(key, args); return new GameError(m, en(m)); }
  void need(boolean ok, String key, Object... args) { if (!ok) throw err(key, args); }

  // ------------------------------------------------------------------ dispatch

  private void dispatch(Action a) {
    if (a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) {
      for (int i = 1; i < a.args.size(); i++) options.add(a.args.get(i));
      doStart(); return;
    }
    if (a.type == Action.Type.OVERRIDE) { Overrides.apply(this, a); return; }
    if (a.type == Action.Type.NOTE) { note(a); return; }
    if (a.type == Action.Type.CONCEDE) {
      Side s = Side.valueOf(a.arg(0)); winner = s.other(); phase = Phase.OVER; endReason = "concession";
      log("log.concedes", s, winner); decision = dec(Kind.GAME_OVER, null, "prompt.gameOver"); procs.clear();
      return;
    }
    need(decision != null && phase != Phase.OVER, "err.gameOver");
    if (!procs.isEmpty()) { need(procs.peek().accept(this, a), "err.notLegalNow"); return; }
    switch (decision.kind) {
      case PLAY_CARD: need(a.type == Action.Type.PLAY_CARD, "err.playCard"); playCard(Card.valueOf(a.arg(0))); break;
      case PLACE_LEADER: placeLeader(a); break;
      case CHAMPION_BLOCK: championBlock(a); break;
      case SOLO_FLIP: solo.acceptFlip(this, a); break;
      case EPIC_PLAY: case EPIC_INITIATIVE: case EPIC_KEEP: case EPIC_ALLOT: epic.accept(this, a); break;
      case SOLO_KEEP: solo.acceptKeep(this, a); endTurn(); break;
      case SOLO_FIRST_STRIKE: solo.acceptPo3Strike(this, a); break;
      case ORDER: Orders.accept(this, a); break;
      case MOVE:
        if (a.type == Action.Type.MOVES_DONE) { need(epic == null || epic.retireDone(this), "err.mustRetire"); Moves.done(this); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        if (a.type == Action.Type.RAM) { Moves.ram(this, piece(a.intArg(0)), Board.parse(a.arg(1)), Board.parse(a.arg(2))); break; }
        if (a.type == Action.Type.DIEKPLUS) { Moves.diekplus(this, piece(a.intArg(0)), Board.parse(a.arg(1)), Board.parse(a.arg(2))); break; }
        if (a.type == Action.Type.DECLINE) { Moves.halt(this); break; }
        need(a.type == Action.Type.MOVE, "err.moveOrFinish");
        if ("OFF".equals(a.arg(1))) { Moves.exit(this, piece(a.intArg(0))); if (phase != Phase.OVER) Moves.decision(this); break; }
        Moves.move(this, piece(a.intArg(0)), Board.parse(a.arg(1)));
        break;
      case COMBAT:
        if (a.type == Action.Type.COMBAT_DONE) { Combat.finish(this); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        need(a.type == Action.Type.ATTACK, "err.battleOrFinish");
        Combat.declare(this, piece(a.intArg(0)), Board.parse(a.arg(1)));
        break;
      default: throw new IllegalArgumentException("Unexpected action " + a);
    }
  }

  /** Table notes (team play): a Field General reports he has finished; a player takes an empty seat or returns to his
   *  own (hot seat). They change nothing in the game. */
  private void note(Action a) {
    need(a.args.size() >= 3 && turn > 0, "err.notLegalNow");
    Side s = Side.valueOf(a.arg(1));
    switch (a.arg(0)) {
      case HiddenHands.PUBLISH:   // hidden hands: the game over, every card published (either computer may record it)
        need(hh != null && phase == Phase.OVER, "err.notLegalNow");
        if (!hh.published) { hh.publish(this, a.arg(2)); log("log.handsPublished"); }
        break;
      case "READY": need(a.arg(2).length() == 1 && "OLCRF".contains(a.arg(2)), "err.notLegalNow"); log("log.seatReady", s, Msg.k("seat.pos." + a.arg(2))); break;
      case "VISIT": {   // the Overall Commander's one talk a turn (Epic Ancients II, section 3)
        need(s == active && a.arg(2).length() == 1 && "LCRF".contains(a.arg(2)) && !option("HISTORICAL_COMMAND") && visits.getOrDefault(s, -1) != turn, "err.notLegalNow");
        visits.put(s, turn);
        log("log.visit", s, Msg.k("seat.pos." + a.arg(2))); break;
      }
      case "SEAT": need(a.args.size() == 5 && a.arg(4).length() == 1 && "OLCRF".contains(a.arg(4)), "err.notLegalNow");
        log(a.arg(3).equals(a.arg(4)) ? "log.seatBack" : "log.seatTaken", s, a.arg(2), Msg.k("seat.pos." + a.arg(4))); break;
      default: throw err("err.notLegalNow");
    }
  }
  /** The turn in which each side's Overall Commander last rode out to a Field General (VISIT note). */
  final EnumMap<Side, Integer> visits = new EnumMap<>(Side.class);
  public boolean visitedThisTurn(Side s) { return visits.getOrDefault(s, -1) == turn; }
  /** Hot seats taken (from the notes): player -> position, per side (a player back in his own seat is not listed). */
  public Map<String, String> hotSeats() {
    Map<String, String> m = new LinkedHashMap<>();
    for (Action a : history) if (a.type == Action.Type.NOTE && a.args.size() == 5 && "SEAT".equals(a.arg(0))) {
      String key = a.arg(1) + "|" + a.arg(2);
      if (a.arg(3).equals(a.arg(4))) m.remove(key); else m.put(key, a.arg(4));
    }
    return m;
  }

  /** Run pending procedures until one needs input; then fall back to the phase decision. */
  void pump() {
    while (!procs.isEmpty() && phase != Phase.OVER) {
      Proc p = procs.peek();
      Decision d = p.run(this);
      if (phase == Phase.OVER) break;
      if (procs.peek() != p) continue;          // a child procedure was pushed: run it first
      if (d != null) { decision = d; return; }
      procs.pop();
    }
    if (phase == Phase.OVER) { procs.clear(); decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (procs.isEmpty()) { phaseDecision(); if (!procs.isEmpty() && phase != Phase.OVER) pump(); }   // a phase that ended at once (End turn before the draw asks)
  }

  // ------------------------------------------------------------------ turn sequence

  private void doStart() {
    need(turn == 0, "err.alreadyStarted");
    if (board.isEpic()) epic = new Epic();
    solo = Solo.of(this);
    if (options.contains(HiddenHands.OPTION) && hh == null) {   // hidden hands: the service deals from here on
      need(diceGame() != null && HiddenHands.supported(this), "err.notLegalNow");
      hh = new HiddenHands(Fair.SERVICE_MODULE, diceGame(), options.contains(HiddenHands.PROOF)); if (options.contains(HiddenHands.ROLLS)) hh.rolls = 0; hh.keep(hhBefore); hh.begin(this, current);
    }
    if (solo != null) solo.deal(this);
    else for (Side s : Side.values()) { int n = scenario.cards.get(s); for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i)); }
    if (scenario.date.isEmpty()) log("log.scenarioName", Msg.k("@scen.name")); else log("log.scenario", Msg.k("@scen.name"), Msg.k("@scen.date"));
    for (int i = 0; i < scenario.specialRules.size(); i++) log("log.specialRule", Msg.k("@scen.rule." + (i + 1)));
    if (touchMove()) log("log.touchMove");
    if (confirmRolls()) log("log.optConfirmRolls");
    if (!scenario.optionals.isEmpty() && options.contains(OPTIONAL_RULES)) log("log.optionalRulesOn");
    if (Seats.players(this) > 2) { log("log.teamGuide", Seats.players(this)); if (option("HISTORICAL_COMMAND")) log("log.teamHistorical"); }
    active = scenario.first; turn = 1;
    if (scenario.champions > 0) { championsBattle(); if (championBlockNext()) return; }
    if (!placeLeaderNext()) turnStart();
  }
  /** Champion blocks each side still has to add to its hoplite units after the Battle of Champions. */
  final EnumMap<Side, Integer> championsLeft = new EnumMap<>(Side.class);
  /** Hoplite units that have had a champion block (one each). */
  final Set<Integer> championed = new TreeSet<>();
  /** Expansion 6, Battle of Champions: both sides roll two dice together until one side has two or fewer champions; a
   *  blue triangle or a sword kills an enemy champion, and two flags disgrace one. More survivors move first. */
  private void championsBattle() {
    int top = scenario.champions, bottom = scenario.champions, round = 0;
    log("log.championsStart", scenario.champions);
    while (top > 2 && bottom > 2 && round++ < 200) {
      List<Face> t = rollDice(2), b = rollDice(2);
      int hitB = 0, hitT = 0;
      for (Face f : t) if (f == Face.MEDIUM || f == Face.SWORD) hitB++;
      if (t.get(0) == Face.FLAG && t.get(1) == Face.FLAG) hitB++;
      for (Face f : b) if (f == Face.MEDIUM || f == Face.SWORD) hitT++;
      if (b.get(0) == Face.FLAG && b.get(1) == Face.FLAG) hitT++;
      top = Math.max(0, top - hitT); bottom = Math.max(0, bottom - hitB);
      showRoll(Side.TOP, Msg.of("roll.champions"), t, -1); showRoll(Side.BOTTOM, Msg.of("roll.champions"), b, -1);
      log("log.championsRound", Side.TOP, Msg.dice(t), Side.BOTTOM, Msg.dice(b), top, bottom);
    }
    Side first = top > bottom ? Side.TOP : bottom > top ? Side.BOTTOM : scenario.championsTie;
    active = first;
    championsLeft.put(Side.TOP, top); championsLeft.put(Side.BOTTOM, bottom);
    log("log.championsEnd", Side.TOP, top, Side.BOTTOM, bottom, first);
  }
  private boolean championBlockNext() {
    for (Side s : new Side[] { active, active.other() }) {
      if (championsLeft.getOrDefault(s, 0) <= 0) continue;
      List<Integer> ok = new ArrayList<>();
      for (Piece u : units(s)) if (u.hoplite && !championed.contains(u.id)) ok.add(u.id);
      if (ok.isEmpty()) { championsLeft.put(s, 0); continue; }
      decision = dec(Kind.CHAMPION_BLOCK, s, "prompt.championBlock", s, championsLeft.get(s));
      decision.pieces.addAll(ok);
      return true;
    }
    return false;
  }
  private void championBlock(Action a) {
    need(a.type == Action.Type.SELECT_PIECE, "err.notLegalNow");
    Piece u = piece(a.intArg(0));
    need(decision.pieces.contains(u.id), "err.notLegalNow");
    u.blocks++; u.startBlocks++; championed.add(u.id);
    championsLeft.merge(decision.side, -1, Integer::sum);
    log("log.championJoins", Msg.p(u), u.blocks);
    if (championBlockNext()) return;
    if (!placeLeaderNext()) turnStart();
  }
  /** Reserves that follow another (reserve ... follows=Group): placed by their side before its next turn once that group
   *  has entered (308: the Roman reinforcement after the Gallic one). Returns true when a placement waits. */
  private boolean placeFollowersNext() {
    for (Scenario.Reserve r : scenario.reserves) {
      if (r.side != active || r.follows == null || !reserveCalled(r.follows) || reserveCalled(r.group)) continue;
      for (Piece p : pieces) if (r.group.equals(p.reserve) && p.hex == null && !p.gone) {
        decision = dec(Kind.PLACE_LEADER, active, "prompt.placeUnit", active, Msg.p(p));
        decision.subject = p.id;
        decision.hexes.addAll(Moves.entryHexes(this, p));
        if (decision.hexes.isEmpty()) continue;
        followerPlacing = true;
        return true;
      }
    }
    return false;
  }
  /** A follower reserve is being placed (the turn then goes on to its card). */
  boolean followerPlacing;
  /** Leaders placed before the first turn (scenario placeleaders): the next one's decision, or false when all are placed. */
  private boolean placeLeaderNext() {
    for (Side s : scenario.placeLeaders) for (Piece p : pieces) if (p.isLeader() && !p.gone && p.hex == null && Scenario.PLACE.equals(p.reserve) && p.side == s) {
      decision = dec(Kind.PLACE_LEADER, s, "prompt.placeLeader", s, Msg.p(p));
      decision.subject = p.id;
      for (Board.Hex h : board.allHexes()) if (placeable(s, h)) decision.hexes.add(h);
      return true;
    }
    return false;
  }
  /** A leader is placed with a friendly unit that has none, or alone on an empty hex next to a friendly unit. */
  private boolean placeable(Side s, Board.Hex h) {
    if (leaderAt(h) != null || board.blocked(h) || board.terrain(h).impassable()) return false;
    Piece u = unitAt(h);
    if (u != null) return u.side == s;
    for (Board.Hex n : board.neighbours(h)) { Piece f = unitAt(n); if (f != null && f.side == s) return true; }
    return false;
  }
  private void placeLeader(Action a) {
    need(a.type == Action.Type.SELECT_HEX, "err.notLegalNow");
    Board.Hex h = Board.parse(a.arg(0));
    need(decision.hexes.contains(h), "err.notLegalNow");
    Piece p = piece(decision.subject);
    p.hex = h;
    if (followerPlacing) {   // a reserve that follows another: it keeps its group (so it counts as called), the turn goes on
      followerPlacing = false;
      log("log.leaderPlaced", Msg.p(p), h);
      if (!placeFollowersNext()) turnCards();
      return;
    }
    p.reserve = null;
    log("log.leaderPlaced", Msg.p(p), h);
    if (!placeLeaderNext()) turnStart();
  }

  /** A card drawn into side s's hand; want: how many this draw is the first of (hidden hands: one deal for them all). */
  Card drawCard(Side s, int want) { return draw(s, want); }
  Card drawCard(Side s) { return draw(s, 1); }
  /** The discards go back into the Command deck (hidden hands: back to the service's deck first). */
  void reshuffleDiscards(String logKey) { if (hh != null) hh.reshuffle(this); deck.addAll(discard); discard.clear(); if (logKey != null) log(logKey); }
  Card drawCard() {
    if (hh != null) throw new IllegalStateException("hidden hands: a draw without its seat");
    return draw(null, 1);
  }
  private Card draw(Side s, int want) {
    while (true) {
      if (deck.isEmpty()) reshuffleDiscards("log.deckExhausted");
      if (deck.isEmpty()) throw new IllegalStateException("No cards left");
      Card c;
      if (hh != null) {   // the service picks the card: the deck here only counts (a weather card is drawn face up)
        c = hh.draw(this, s, Math.min(want, deck.size()));
        deck.remove(deck.size() - 1);   // (hidden hands: the deck here only counts, whatever card it is)
        want = 1;
      } else c = deck.remove(rand(deck.size()));
      if (c.group != Card.Group.WEATHER) return c;
      // Swell and Squall: played at once when drawn and set aside face up, for both sides, for the rest of the battle;
      // the deck is reshuffled (draws are random, so nothing to do) and a replacement drawn (NEP.Q18)
      weather.add(c);
      if (c == Card.SWELL) swells++; else squalls++;
      log("log.weather", c);
    }
  }
  /** Weather cards set aside face up (Swell, Squall). */
  public final List<Card> weather = new ArrayList<>();

  void turnStart() {
    turnRollStart = battleRollStart = rolls.size();
    for (Piece p : pieces) p.resetTurn();
    routes.clear();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); oneUnitChoice = false;
    log("log.turn", active, turnLabel());
    campRaids();
    laagerRaids();
    sunsetRoll();
    if (phase == Phase.OVER) { decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (placeFollowersNext()) return;   // 308: a reinforcement placed before the turn
    turnStartMark = CatchUp.startMark(this);   // a catch-up is possible while nothing more is scored
    turnCards();
  }
  /** The rest of the turn's start: the card phase. */
  void turnCards() {
    if (epic != null) { curIssue = 0; epic.start(this); return; }
    decision = dec(Kind.PLAY_CARD, active, "prompt.playCard", active);
    for (Card c : hands.get(active)) if (playable(c)) decision.cards.add(c);
    if (solo != null) solo.turnStart(this);
  }
  /** Scenario camp raids, before the Command card is played. */
  void campRaids() {
    for (Scenario.CampRaid c : scenario.campRaids) {
      if (c.side != active) continue;
      List<Piece> on = new ArrayList<>();
      for (Piece u : units(active)) if (raidable(c, u.hex)) on.add(u);
      if (on.isEmpty() || on.size() < c.min) continue;
      for (Piece u : on) {
        if (board.terrain(u.hex) == Board.Terrain.CAMP) board.setTerrain(u.hex, Board.Terrain.CLEAR);
        scored.add("raid:" + u.hex);
        int n = campsRaided.merge(active, 1, Integer::sum);
        log("log.campRemoved", Msg.p(u), u.hex);
        if (c.min <= 1 && n >= c.from && (n - c.from + 1) % c.per == 0) for (int i = 0; i < c.banners && phase != Phase.OVER; i++) gainBanner(active, Msg.of("banner.camp"));
      }
      if (c.min > 1) for (int i = 0; i < c.banners && phase != Phase.OVER; i++) gainBanner(active, Msg.of("banner.camp"));   // 211: two or more together, once
    }
  }
  private boolean raidable(Scenario.CampRaid c, Board.Hex h) {
    if (h == null) return false;
    if (c.hexes.isEmpty()) return board.terrain(h) == Board.Terrain.CAMP;
    return c.hexes.contains(h) && !scored.contains("raid:" + h);
  }
  /** Hill control (option HILL_CONTROL, 202 Telamon): the side holding it and its banners. */
  Side hillHolder;
  /** Sections cleared of the enemy (option SECTION_HOLD:side, 219 Foraging Party): a banner each while still clear. */
  final Set<Board.Flank> sectionsHeld = EnumSet.noneOf(Board.Flank.class);
  /** End of a player turn: hill control changes hands (202); the side clears sections (219). */
  void endTurnObjectives() {
    if (option("HILL_CONTROL")) {
      int top = 0, bottom = 0;
      for (Piece u : units(Side.TOP)) if (board.terrain(u.hex) == Board.Terrain.HILL) top++;
      for (Piece u : units(Side.BOTTOM)) if (board.terrain(u.hex) == Board.Terrain.HILL) bottom++;
      Side now = top > bottom ? Side.TOP : bottom > top ? Side.BOTTOM : null;
      if (now != hillHolder) { if (now == null) log("log.hillsLost", hillHolder); else log("log.hillsTaken", now); hillHolder = now; }
    }
    for (Side s : Side.values()) if (option("SECTION_HOLD:" + s) && s == active)
      for (Board.Flank f : Board.Flank.values()) if (!enemyIn(s, f) && sectionsHeld.add(f)) log("log.sectionCleared", s, Msg.k("epic.short." + "LCR".charAt(f.ordinal())));
    checkVictory();
  }
  private boolean enemyIn(Side s, Board.Flank f) {
    for (Piece u : units(s.other())) if (board.flanks(u.hex, s).contains(f)) return true;
    return false;
  }
  /** Banners for objectives held now (scenario hold: lines): they count while a unit stays on them. */
  public int heldBanners(Side s) {
    int n = 0;
    for (Scenario.Hold h : scenario.holds) {
      if (h.side != s) continue;
      int k = 0, e = 0;
      for (Piece u : units(s)) if (h.hexes.isEmpty() ? board.terrain(u.hex) == h.terrain : h.hexes.contains(u.hex)) k++;
      if (h.more) { for (Piece u : units(s.other())) if (h.hexes.contains(u.hex)) e++; n += k > e ? 1 : 0; continue; }
      n += Math.min(k, h.max);
    }
    if (option("HILL_CONTROL") && hillHolder == s) n += 2;
    for (Side g : Side.values()) if (option("GROVE:" + g)) {   // 603: both sides a banner for every two grove-side units in the forest
      int k = 0; for (Piece u : units(g)) if (board.terrain(u.hex) == Board.Terrain.FOREST) k++;
      n += k / 2;
    }
    if (option("SECTION_HOLD:" + s)) {
      for (Iterator<Board.Flank> it = sectionsHeld.iterator(); it.hasNext(); ) if (enemyIn(s, it.next())) it.remove();   // an enemy unit back in the section: the banner is lost
      n += sectionsHeld.size();
    }
    return n;
  }
  /** Objectives that come and go (held hexes, hill control, cleared sections). */
  boolean dynamicBanners() { return !scenario.holds.isEmpty() || option("HILL_CONTROL") || option("SECTION_HOLD:TOP") || option("SECTION_HOLD:BOTTOM") || option("GROVE:TOP") || option("GROVE:BOTTOM"); }
  final EnumMap<Side, Integer> campsRaided = new EnumMap<>(Side.class);
  public String turnLabel() { return String.valueOf((turn + 1) / 2); }
  /** Archers and Reinforced Rams are played only in reply (to a close combat, to a ram), unless only reply cards are
   *  left (then the card played orders nothing). */
  boolean playable(Card c) {
    if (!reply(c)) return true;
    for (Card o : hands.get(active)) if (!reply(o) && !o.isHidden()) return false;   // (hidden hands: a hidden card may be a reply card too)
    return true;
  }
  static boolean reply(Card c) { return c == Card.ARCHERS || c == Card.REINFORCED_RAMS; }

  private void playCard(Card c) {
    List<Card> hand = hands.get(active);
    need(hand.contains(c), "err.cardNotInHand");
    need(playable(c) || (solo != null && decision.cards.contains(c)), "err.firstStrikeOnlyDefending");
    if (solo != null) { need(decision.cards.contains(c), "err.soloNotAllowed"); command = solo.level.get(active); solo.played(this, c); }
    else { command = hand.size(); hand.remove(c); }
    played = c; effective = c; phase = Phase.ORDER;
    log("log.plays", active, c);
    if (reply(c)) { log("log.firstStrikeNoOrders", active); endTurn(); return; }
    if (c == Card.COUNTER_ATTACK) {
      Card opp = lastPlayed.get(active.other());
      // NEP.U8: with no command card of the opponent's own turn to copy, order 1 unit of choice
      if (opp == null || reply(opp) || opp == Card.COUNTER_ATTACK) { log("log.counterNoCopy"); effective = Card.SCOUT; Orders.begin(this); return; }
      effective = opp.mirrored();
      log("log.counterBecomes", effective);
    }
    Orders.begin(this);
  }

  void noOrdersPossible() { log("log.noOrders", active); if (epic != null) { epic.issueDone(this); return; } endTurn(); }

  void phaseDecision() {
    if (phase == Phase.MOVE || phase == Phase.MOVE2) Moves.decision(this);
    else if (phase == Phase.COMBAT) Combat.decision(this);
    else if (phase == Phase.ORDER) Orders.orderDecision(this);
  }

  void endTurn() {
    phase = Phase.END; procs.clear();
    if (catchUp) { CatchUp.end(this); return; }   // a catch-up's turn: no draw, the other side's turn again
    if (options.contains(CatchUp.OPTION) && solo == null && epic == null) lastTurn = new CatchUp.TurnRecord(this);
    // End turn before the draw: the player (or the computer, at once) presses End turn; the draw comes after
    if (solo == null && epic == null && ccue.engine.PlayFlow.askEndTurn(false, false, !options.contains(END_DRAW))) { push(new EndTurnAsk()); return; }
    endTurnDraw();
  }
  /** End turn before the draw: asks once, then the card is drawn (static: a game put back by restore() keeps no other game's). */
  static final class EndTurnAsk implements Proc {
    int stage;
    @Override public Decision run(Game g) {
      if (stage == 0) { Decision d = g.dec(Kind.END_TURN, g.active, "prompt.endTurn", g.active); d.canDecline = true; return d; }
      if (stage == 1) { stage = 2; g.endTurnDraw(); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { if (stage != 0 || a.type != Action.Type.DECLINE) return false; stage = 1; return true; }
  }
  /** The card played is discarded and new cards drawn; the turn passes. */
  void endTurnDraw() {
    if (solo != null && solo.needsKeep(this)) { solo.askKeep(this); return; }   // Power of Three: keep one card
    if (epic != null) { if (epic.endTurnDraw(this)) return; finishEndTurn(); return; }
    if (played != null) {
      discard.add(played);
      lastPlayed.put(active, effective != null ? effective : played);
      if (effective != Card.LEADERSHIP_ANY) lastLeadershipSections.remove(active);
      if (played == Card.NEPTUNES_WRATH) {
        if (solo != null && solo.mode == Solo.Mode.CDG) solo.spartacusReshuffle(this);   // the playsheet: face-down cards go back too
        else reshuffleDiscards(null);
        log("log.spartacusReshuffle");
      }
    }
    Integer grow = scenario.handGrow.get(active);
    if (solo != null) {
      if (solo.mode == Solo.Mode.CDG) solo.refill(this);
      else { for (Side s : firstStrikeDraws) solo.po3Draw(this, s); solo.po3Draw(this, active); }
      firstStrikeDraws.clear();
      if (grow != null && solo.level.get(active) < grow) { solo.levelChanged(this, active, solo.level.get(active) + 1); log("log.handGrows", active, solo.level.get(active)); }
    } else {
      for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }
      firstStrikeDraws.clear();
      if (drawsLost.getOrDefault(active, 0) > 0) { drawsLost.merge(active, -1, Integer::sum); log("log.namedLeaderNoDraw", active); }
      else hands.get(active).add(drawCard(active, grow != null && hands.get(active).size() + 1 < grow ? 2 : 1));
      if (grow != null && hands.get(active).size() < grow) { hands.get(active).add(drawCard(active)); log("log.handGrows", active, hands.get(active).size()); }
    }
    log("log.draws", active);
    finishEndTurn();
  }
  /** The turn passes to the other side. */
  void finishEndTurn() {
    if (option("HILL_CONTROL") || option("SECTION_HOLD:" + active)) { endTurnObjectives(); if (phase == Phase.OVER) { pump(); return; } }
    sideTurns.merge(active, 1, Integer::sum);
    active = active.other(); turn++;
    turnStart();
  }

  // ------------------------------------------------------------------ banners and victory

  /** A unit or leader of side s.other()'s enemy was eliminated: side s gains a Victory Banner. */
  void gainBanner(Side s, Msg why) {
    banners.put(s, banners.get(s) + 1); bannerLog.get(s).add(why);
    log("log.banner", s, banners.get(s), bannersNeeded(s));
    bannerCards(s);
    checkVictory();
  }
  /** Scenario rule: at a number of banners a side draws extra Command cards (its Command grows). */
  void bannerCards(Side s) {
    int[] bc = scenario.bannerCards.get(s);
    if (bc != null && banners.get(s) >= bc[0] && scored.add("cards:" + s)) {
      if (solo != null) solo.levelChanged(this, s, solo.level.get(s) + bc[1]); else for (int i = 0; i < bc[1]; i++) hands.get(s).add(drawCard(s, bc[1] - i));
      log("log.bannerCards", s, bc[1]);
    }
  }
  /** Scenario rule: losing this leader loses the battle at once. */
  void leaderLost(Piece p) {
    if (p.isLeader() && p.name != null && p.name.equals(scenario.loseWith.get(p.side)) && phase != Phase.OVER) { winner = p.side.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.leaderLostBattle", Msg.p(p), winner); }
  }
  void checkVictory() {
    if (phase == Phase.OVER) return;
    boolean top = banners(Side.TOP) >= bannersNeeded(Side.TOP), bottom = banners(Side.BOTTOM) >= bannersNeeded(Side.BOTTOM);
    int margin = 0; for (String o : rules()) if (o.startsWith("VICTORY_MARGIN:")) margin = Integer.parseInt(o.substring(15));
    if ((top || bottom) && margin > 0 && Math.abs(banners(Side.TOP) - banners(Side.BOTTOM)) < margin) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.drawMargin", margin); return; }   // decisive victory needs the margin
    for (Side s : Side.values()) if ((s == Side.TOP ? top : bottom) && option("MUST_EXIT:" + s) && !exited(s)) {   // C3i09: no win without a unit off the far side
      draw = true; phase = Phase.OVER; endReason = "draw"; log("log.drawNoExit", s); return;
    }
    if (top && bottom) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.draw"); }
    else if (top || bottom) { winner = top ? Side.TOP : Side.BOTTOM; phase = Phase.OVER; endReason = "banners"; log("log.wins", winner); }
  }
  /** Simultaneous losses (an elephant's blocked retreat): banners are counted together, so both sides may reach victory. */
  boolean holdVictory;

  /** Remove a unit's blocks; returns the blocks actually removed. Gives the banner when the last block goes. */
  int removeBlocks(Piece u, int n, Msg why) {
    if (n <= 0 || u.gone) return 0;
    int k = Math.min(n, u.blocks);
    u.blocks -= k;
    if (u.blocks <= 0) eliminate(u, why); else log("log.loses", Msg.p(u), k, u.blocks);
    return k;
  }
  void eliminate(Piece p, Msg why) {
    Piece flagLeader = p.isLeader() ? null : attachedLeader(p);   // Neptune: the leader goes down with his ship (NEP.Q9, Q27)
    p.gone = true; p.blocks = 0;
    log(p.isLeader() ? "log.leaderEliminated" : "log.eliminated", Msg.p(p));
    leaderLost(p);
    namedLeaderLost(p);
    if (holdVictory) { banners.put(p.side.other(), banners.get(p.side.other()) + 1); bannerLog.get(p.side.other()).add(Msg.of("banner.piece", Msg.p(p))); log("log.banner", p.side.other(), banners.get(p.side.other()), bannersNeeded(p.side.other())); }
    else gainBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p)));
    for (int i = 1; i < leaderBanners(p) && phase != Phase.OVER; i++) gainBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p)));
    if (!p.isLeader() && p.transport && phase != Phase.OVER) {   // an attached transport is lost with its ship: its own banner (NEP.Q8)
      log("log.transportLost", Msg.p(p));
      gainBanner(p.side.other(), Msg.of("banner.transport", Msg.p(p)));
    }
    p.hex = null;
    if (flagLeader != null && !flagLeader.gone && phase != Phase.OVER) eliminate(flagLeader, why);   // a second banner (NEP.Q27)
  }
  /** Taken off without a banner (a leader evading off the battlefield, a war machine crew that escaped). */
  void removeNoBanner(Piece p, String key) { p.gone = true; p.hex = null; log(key, Msg.p(p)); leaderLost(p); namedLeaderLost(p); }

  // ------------------------------------------------------------------ procedures

  interface Proc {
    /** Advance; return a Decision when input is needed, or null when finished. */
    Decision run(Game g);
    /** Accept input for the current decision; return false if it is not valid. */
    boolean accept(Game g, Action a);
  }
  void push(Proc p) { procs.push(p); }
  Action currentAction() { return current; }
}
