// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Msg;
import ccue.engine.Side;

import ccnepue.engine.Board.*;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * Neptune rule checks with forced dice. Faces are given as letters: L light, M medium, H heavy, R ram, F flag, S sword.
 * Each check names the rule or ruling it covers (rules spec: NEP.R.x for the rules, NEP.Qn / NEP.Un for Mark's rulings of
 * 12 Nov 2026). Units, movement, terrain, orders, Weather cards (0.0.1) and combat (0.0.4).
 */
public final class ScriptedRules {
  static int pass, fail;

  public static void main(String[] a) {
    units();
    movement();
    crew();
    terrain();
    cardsMovement();
    orderShipCards();
    weather();
    combatHits();
    leaders();
    flagsAndRetreats();
    fewestFlags();
    advances();
    ranged();
    corvusAndShoals();
    actiumExit();
    rams();
    confirmedRolls();
    handShown();
    diekplus();
    noneOnBoard();
    reactionPause();
    whyNoBattle();
    bannerStrength();
    battleBackAsk();
    combatEndsItself();
    catchUp();
    scenarios();
    System.out.println(fail == 0 ? "ALL " + pass + " RULE CHECKS PASS" : fail + " FAILED, " + pass + " passed");
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // core v0.226.0 tools/test-all.sh
  }

  /** Core v0.202.2 (Mark, 31 Dec 2026: "just follow the memoir 44 pattern"): the defender's pause for Archers counts out
   *  only what both players can see (the discards, cards in play); copies in the attacker's hand still pause, or leaving
   *  the pause out would tell the defender where they are. */
  /** Core v0.206.3 banners.strengthAtStart: an eliminated ship's banner shows its strength at the start of the combat
   *  that eliminated it. */
  static void bannerStrength() {
    Game g = gameWith("KNOWN_CARDS", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
    noReplyCards(g);
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    d.blocks = 3;   // it had already lost a block
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "MMM");
    yes("The target is eliminated", d.gone);
    eq("Banner strength: 3 at the start of the fatal combat, not 4 at the start of the game", 3, g.bannerStrength(d));
  }
  /** Core v0.209.3 "Battle back or decline" (Neptune 8: the defender "may Battle Back"): new games ask, with Decline. */
  static void battleBackAsk() {
    for (int k = 0; k < 3; k++) {
      Game g = gameWith(k == 2 ? "KNOWN_CARDS" : "KNOWN_CARDS|BB_ASK", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
      noReplyCards(g);
      Piece a = at(g, "6,6"), d = at(g, "6,5");
      play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
      attack(g, a, "6,5", "LLLL");   // no hits: the target stays
      boolean asked = g.decision() != null && g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("BACK") && g.decision().side == Side.TOP;
      if (k == 2) { eq("Battle back: a game from before 0.0.96 battles back without asking", false, asked); continue; }
      yes("Battle back: the defender is asked, with Decline", asked && g.decision().options.contains("NO_BACK"));
      int before = a.blocks;
      if (k == 0) { act(g, "RESPOND|NO_BACK"); eq("Battle back declined: the attacker takes no roll", before, a.blocks); yes("Battle back declined: the attacker's side goes on", g.decision() != null && g.decision().side == Side.BOTTOM); }
      else { act(g, "RESPOND|BACK", "MMMM"); yes("Battle back taken: the attacker loses blocks", a.gone || a.blocks < before); }
    }
  }
  /** Core v0.210.3 "Combat ends by itself when it is over": no ship left that can battle, the Finish combat press is
   *  skipped and the End turn question comes (it still waits); older games keep the press. */
  /** Catch-up (core InGameRules; provisional Neptune picks in CatchUp, coordinator 1 Jan 2027): the side whose turn just
   *  ended completes what its card still allowed, until the other side plays; no draw, the moved ship stays moved. */
  static void catchUp() {
    Game g = gameWith("KNOWN_CARDS|CATCH_UP", "unit: BOTTOM MS 6,8", "unit: BOTTOM MS 7,8", "unit: BOTTOM MS 5,8", "unit: TOP MS 6,1");
    noReplyCards(g);
    Piece a = at(g, "6,8"), b = at(g, "7,8");
    eq("Catch-up: nothing to catch up before any turn ended", null, g.catchUpSide());
    play(g, Card.PROBE_CENTER); order(g, a); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); move(g, a, "6,7"); movesDone(g);
    eq("Catch-up: the other side's turn has begun", Side.TOP, g.active());
    eq("Catch-up: offered to the side whose turn ended", Side.BOTTOM, g.catchUpSide());
    yes("Catch-up: something left to do (a Probe order unused)", g.catchUpUseful());
    int hand = g.hands.get(Side.BOTTOM).size(), disc = g.discard.size(), deck = g.deck.size();
    act(g, "OVERRIDE|CATCHUP|forgot a ship");
    yes("Catch-up: under way", g.catchingUp());
    eq("Catch-up: the side catching up is on", Side.BOTTOM, g.active());
    eq("Catch-up: the unused order can be given", Game.Phase.ORDER, g.phase());
    eq("Catch-up: the ship already ordered stays ordered", false, g.canUnorder(pc(g, a)));
    yes("Catch-up: the ship that moved doesn't move again", g.destinations(pc(g, a)).isEmpty());
    order(g, pc(g, b)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    move(g, pc(g, b), "7,7"); movesDone(g);
    eq("Catch-up ended: the other side's turn again", Side.TOP, g.active());
    eq("Catch-up ended: no longer catching up", false, g.catchingUp());
    eq("Catch-up ended: no card drawn (pick 4)", hand, g.hands.get(Side.BOTTOM).size());
    eq("Catch-up ended: discards as they were", disc, g.discard.size());
    eq("Catch-up ended: deck as it was", deck, g.deck.size());
    eq("Catch-up ended: the caught-up ship moved", "7,7", pc(g, b).hex.toString());
    Game old = gameWith("KNOWN_CARDS", "unit: BOTTOM MS 6,8", "unit: TOP MS 6,1");
    noReplyCards(old); play(old, Card.PROBE_CENTER); order(old, at(old, "6,8")); if (old.phase() == Game.Phase.ORDER) old.apply(new Action(Action.Type.ORDERS_DONE)); movesDone(old);
    eq("Catch-up: not in games started without it", null, old.catchUpSide());
    Game r = gameWith("KNOWN_CARDS|CATCH_UP", "unit: BOTTOM MS 6,8", "unit: BOTTOM MS 7,8", "unit: TOP MS 6,1");
    noReplyCards(r); play(r, Card.RALLY);
    for (int i = 0; i < 5 && r.active() == Side.BOTTOM && r.decision() != null; i++) { Decision d = r.decision(); if (d.canDecline) act(r, "DECLINE"); else if (d.kind == Decision.Kind.ORDER) r.apply(new Action(Action.Type.ORDERS_DONE)); else if (d.kind == Decision.Kind.MOVE) movesDone(r); else break; }
    if (r.active() == Side.TOP) eq("Catch-up after Rally: no further orders, nothing to do (pick 2)", false, r.catchUpUseful());
  }
  static void combatEndsItself() {
    for (int k = 0; k < 3; k++) {
      Game g = gameWith(k == 0 ? "KNOWN_CARDS|END_DRAW|COMBAT_ENDS" : k == 1 ? "KNOWN_CARDS|END_DRAW" : "KNOWN_CARDS", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
      noReplyCards(g);
      Piece a = at(g, "6,6"); at(g, "6,5").blocks = 3;
      play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
      attack(g, a, "6,5", "MMM");   // sunk: no battle back
      for (int i = 0; i < 3 && g.decision() != null && (dk(g) == Decision.Kind.ADVANCE || dk(g) == Decision.Kind.BONUS_ATTACK); i++) act(g, "DECLINE");
      Decision d = g.decision();
      if (k == 0) eq("Combat over: straight to End turn, which still waits", Decision.Kind.END_TURN, d == null ? null : d.kind);
      else eq("Combat over in a game from before 0.0.96: Finish combat still pressed", Decision.Kind.COMBAT, d == null ? null : d.kind);
      if (k == 1) eq("Combat over, End turn still to come: the button says Finish combat", false, g.combatOverDraws());
      if (k == 2) eq("Combat over and the press draws (no End turn step): the button says End turn (draw)", true, g.combatOverDraws());
    }
  }
  static void whyNoBattle() {
    Game g = gameWith("FS_PAUSE|KNOWN_CARDS", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5", "unit: BOTTOM TR 7,9");
    noReplyCards(g);
    Piece a = at(g, "6,6"), t = at(g, "7,9");
    play(g, Card.PROBE_CENTER); order(g, a, t); move(g, t, "7,8"); movesDone(g);
    eq("A ship that can't battle says why: a Transport that moved", "why.transportMoved", g.whyNoBattle(t));
    eq("A ship with a target has no reason given", null, g.whyNoBattle(a));
  }
  static void reactionPause() {
    for (int k = 0; k < 3; k++) {
      Game g = gameWith(k == 2 ? "FS_PAUSE" : "FS_PAUSE|KNOWN_CARDS", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
      noReplyCards(g);
      g.deck.removeIf(c -> c == Card.ARCHERS);
      if (k != 1) { g.hands.get(Side.BOTTOM).set(1, Card.ARCHERS); g.hands.get(Side.BOTTOM).set(2, Card.ARCHERS); }
      else { g.discard.add(Card.ARCHERS); g.discard.add(Card.ARCHERS); }
      Piece a = at(g, "6,6");
      play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
      attack(g, a, "6,5", "");
      boolean asked = g.decision() != null && g.decision().kind == Decision.Kind.RESPOND && g.decision().side == Side.TOP;
      if (k == 0) yes("Reaction pause: both Archers in the attacker's hand, the defender is still asked", asked);
      else if (k == 1) eq("Reaction pause: both Archers in the discards, no question", false, asked);
      else eq("Reaction pause: a game from before 0.0.90 keeps its count (attacker's hand counted out)", false, asked);
    }
  }

  /** Mark, 30 Dec 2026 (every game): "order 1 unit" only with none of the named units on the board; in Epic a card naming
   *  units can't go to sections with none of them while the side has any. New games (NONE_ON_BOARD) only. */
  static void noneOnBoard() {
    for (boolean on : new boolean[] { true, false }) {
      StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 25 11\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
      sb.append("unit: BOTTOM LS 2,10\nunit: BOTTOM MS 22,10\nunit: TOP MS 12,1\n");
      Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
      g.applyRecorded(Action.decode("CONCEDE|START" + (on ? "|" + Orders.NONE_ON_BOARD : "")));
      Board.Flank lsAt = g.board.flanks(Board.parse("2,10"), Side.BOTTOM).iterator().next();
      boolean bad = false, some = false;
      for (String pl : g.epic.plays(g, Card.ORDER_LIGHT)) {
        if (!pl.startsWith("F:")) continue;
        some = true;
        if (!Epic.secs(pl.split(":")[1]).contains(lsAt)) bad = true;
      }
      if (on) { yes("Epic, new games: Order Light Ships only to a section with a Light Ship", some && !bad); }
      else yes("Epic, older games: Order Light Ships to any section", bad);
    }
    Game g = gameWith(Orders.NONE_ON_BOARD, "unit: BOTTOM MS 5,10", "unit: TOP MS 7,1");
    play(g, Card.ORDER_LIGHT);
    yes("No Light Ship on the board: 1 unit of choice", g.oneUnitChoice);
  }

  // ------------------------------------------------------------------ helpers

  /** A test game with start options (e.g. FEWEST_IGNORE). */
  static Game gameWith(String opts, String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 11\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START|" + opts));
    return g;
  }
  static Game game(String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 13 11\nside: TOP Carthaginian cards=4\nside: BOTTOM Roman cards=4 first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START"));   // no seed: the tests give the dice
    return g;
  }
  static String rolls(String faces) {
    StringBuilder sb = new StringBuilder("|~");
    for (int i = 0; i < faces.length(); i++) { if (i > 0) sb.append(','); sb.append("LMHRFS".indexOf(faces.charAt(i))); }
    return sb.toString();
  }
  /** Put a card in the active hand and play it. */
  static void play(Game g, Card c) { g.hands.get(g.active).set(0, c); g.apply(new Action(Action.Type.PLAY_CARD, c.name())); }
  /** Order these (orders may already have been filled in automatically, as CCN UE does). */
  static void order(Game g, Piece... ps) { for (Piece p : ps) if (g.phase() == Game.Phase.ORDER && !p.ordered) g.apply(new Action(Action.Type.ORDER, "" + p.id)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); }
  static void move(Game g, Piece p, String hex) { g.apply(new Action(Action.Type.MOVE, "" + p.id, hex)); }
  static void movesDone(Game g) { if (g.phase() == Game.Phase.MOVE) g.apply(new Action(Action.Type.MOVES_DONE)); }
  static void attack(Game g, Piece p, String hex, String faces) { g.applyRecorded(Action.decode("ATTACK|" + p.id + "|" + hex + (faces.isEmpty() ? "" : rolls(faces)))); }
  static void act(Game g, String enc) { g.applyRecorded(Action.decode(enc)); }
  static void act(Game g, String enc, String faces) { g.applyRecorded(Action.decode(enc + rolls(faces))); }
  static Piece at(Game g, String hex) { Piece p = g.unitAt(Board.parse(hex)); return p != null ? p : g.leaderAt(Board.parse(hex)); }
  static void eq(String what, Object want, Object got) {
    if (Objects.equals(want, got)) pass++;
    else { fail++; System.out.println("FAIL " + what + ": wanted " + want + ", got " + got); new Throwable().getStackTrace(); }
  }
  static void yes(String what, boolean b) { eq(what, true, b); }
  static void fails(String what, Runnable r) { try { r.run(); fail++; System.out.println("FAIL " + what + ": no error"); } catch (IllegalArgumentException e) { pass++; } }
  static Decision.Kind dk(Game g) { return g.decision().kind; }

  /** The farthest a unit can move from its hex this turn (with the card already played and the unit ordered). */
  static int reach(Game g, Piece p) { int m = 0; for (int d : Moves.destinations(g, p).values()) m = Math.max(m, d); return m; }
  /** Order a unit with a card and return how far it may move. */
  static int reachWith(Game g, Card c, Piece p) { play(g, c); order(g, p); return reach(g, p); }

  // ------------------------------------------------------------------ checks

  /** NEP.R.UNITS, Naval Unit Chart, NEP.Q6–Q8. */
  static void units() {
    eq("LS blocks", 4, Kind.LS.blocks); eq("MS blocks", 4, Kind.MS.blocks); eq("HS blocks", 3, Kind.HS.blocks);
    eq("SHS blocks", 1, Kind.SHS.blocks); eq("TR blocks", 1, Kind.TR.blocks);
    eq("LS close dice", 2, Kind.LS.cc); eq("MS close dice", 3, Kind.MS.cc); eq("HS close dice", 4, Kind.HS.cc);
    eq("SHS close dice", 5, Kind.SHS.cc); eq("TR close dice (NEP.Q8: 3, unit text)", 3, Kind.TR.cc);
    eq("HS ranged 2 at 2", "2/2", Kind.HS.rangedDice + "/" + Kind.HS.range); eq("SHS ranged 3 at 3", "3/3", Kind.SHS.rangedDice + "/" + Kind.SHS.range);
    eq("LS retreat 2 per flag", 2, Kind.LS.retreat); eq("MS retreat 1", 1, Kind.MS.retreat);
    yes("LS no sword hits", !Kind.LS.swordHits()); yes("MS sword hits", Kind.MS.swordHits());
    eq("SHS ignores 1 sword (NEP.Q7)", 1, Kind.SHS.ignoresSwords()); eq("SHS ignores 1 flag (NEP.Q7)", 1, Kind.SHS.ignoresFlags());
    yes("SHS is Heavy class (NEP.U10)", Kind.SHS.heavyClass()); yes("TR not Heavy class (NEP.Q8)", !Kind.TR.heavyClass());
    yes("only LS take the bonus combat (NEP.Q9)", Kind.LS.bonusWithoutLeader() && !Kind.MS.bonusWithoutLeader());
    eq("die faces: Ram replaces the helmet (NEP.R.DICE)", "[LIGHT, MEDIUM, HEAVY, RAM, FLAG, SWORD]", Arrays.toString(Face.DIE));
    int n = 0; for (Card c : Card.values()) n += c.count;
    eq("deck of 65 (NEP.Q17)", 65, n);
  }

  /** NEP.R.MOVE: LS 4, MS 3, HS 2, SHS 1 (NEP.Q6). */
  static void movement() {
    Game g = game("unit: BOTTOM LS 2,10", "unit: BOTTOM MS 5,10", "unit: BOTTOM HS 8,10", "unit: BOTTOM SHS 11,10", "unit: TOP MS 7,1");
    play(g, Card.FORWARD); order(g, at(g, "2,10"), at(g, "5,10"), at(g, "8,10"), at(g, "11,10"));
    eq("Light Ships move 4", 4, reach(g, at(g, "2,10")));
    eq("Medium Ships move 3", 3, reach(g, at(g, "5,10")));
    eq("Heavy Ships move 2", 2, reach(g, at(g, "8,10")));
    eq("Super Heavy Ships move 1 (NEP.Q6)", 1, reach(g, at(g, "11,10")));
  }

  /** NEP.CW: Elite +1, Novice -1, never below 1 (NEP.U16); Marines do not move (NEP.Q11). */
  static void crew() {
    Game g = game("unit: BOTTOM MS 2,10 el", "unit: BOTTOM MS 5,10 nv", "unit: BOTTOM SHS 8,10 nv", "unit: BOTTOM MS 11,10 marines", "unit: TOP MS 7,1");
    play(g, Card.FORWARD); order(g, at(g, "2,10"), at(g, "5,10"), at(g, "8,10"), at(g, "11,10"));
    eq("Elite Medium Ship moves 4", 4, reach(g, at(g, "2,10")));
    eq("Novice Medium Ship moves 2", 2, reach(g, at(g, "5,10")));
    eq("Novice Super Heavy still moves 1 (NEP.U16)", 1, reach(g, at(g, "8,10")));
    eq("Marines do not change movement (NEP.Q11)", 3, reach(g, at(g, "11,10")));
  }

  /** Islands (Hill tiles) and coast impassable; shoals (Broken Ground) stop a ship (NEP.Q3). */
  static void terrain() {
    Game g = game("unit: BOTTOM LS 2,10", "unit: BOTTOM LS 9,10", "unit: TOP MS 7,1", "terrain: HILL 2,9 3,9 1,9", "terrain: BROKEN 9,9 10,9 8,9");
    play(g, Card.FORWARD); order(g, at(g, "2,10"), at(g, "9,10"));
    Map<Hex, Integer> d = Moves.destinations(g, at(g, "2,10"));
    yes("island is impassable", !d.containsKey(Board.parse("2,9")));
    Map<Hex, Integer> s = Moves.destinations(g, at(g, "9,10"));
    yes("a ship may enter a shoal", s.containsKey(Board.parse("9,9")));
    yes("a shoal stops the ship (NEP.Q3)", !s.containsKey(Board.parse("9,8")) || s.get(Board.parse("9,8")) > 1);
    yes("islands are impassable to every move (Board)", g.board.impassable(Board.parse("2,9")));
  }

  /** Leadership +1 MP (NEP.Q13), Ramming Speed +1 (NEP.U5), Metopon 1 hex. */
  static void cardsMovement() {
    Game g = game("unit: BOTTOM MS 5,10", "unit: TOP MS 7,1");
    eq("Ramming Speed: Medium Ship moves 4 (NEP.U5)", 4, reachWith(g, Card.RAMMING_SPEED, at(g, "5,10")));
    g = game("unit: BOTTOM MS 5,10", "unit: BOTTOM MS 6,10", "unit: TOP MS 7,1");
    play(g, Card.METOPON); order(g, at(g, "5,10"));
    eq("Metopon: 1 hex", 1, reach(g, at(g, "5,10")));
    g = game("unit: BOTTOM MS 5,10", "leader: BOTTOM Admiral 5,10", "unit: TOP MS 7,1");
    play(g, Card.LEADERSHIP_ANY);
    if (g.phase() == Game.Phase.ORDER) { try { g.apply(new Action(Action.Type.ORDER, "" + at(g, "5,10").id)); } catch (RuntimeException e) { } }
    if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    eq("Leadership: Medium Ship with its flagship moves 4 (NEP.Q13)", 4, reach(g, g.unitAt(Board.parse("5,10"))));
    yes("the flagship never moves alone (NEP.Q9)", !Moves.canMove(g, g.leaderAt(Board.parse("5,10"))));
  }

  /** Order Heavy Ships: Heavy and Super Heavy, never Transports (NEP.U10, NEP.Q8); Order Light Ships through friends (NEP.Q14). */
  static void orderShipCards() {
    Game g = game("unit: BOTTOM HS 3,10", "unit: BOTTOM SHS 5,10", "unit: BOTTOM TR 7,10", "unit: TOP MS 7,1");
    play(g, Card.ORDER_HEAVY);
    if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    yes("Order Heavy Ships orders the Heavy Ship", at(g, "3,10").ordered);
    yes("Order Heavy Ships orders the Super Heavy Ship", at(g, "5,10").ordered);
    yes("Order Heavy Ships does not order a Transport", !at(g, "7,10").ordered);
    g = game("unit: BOTTOM LS 5,10", "unit: BOTTOM MS 5,9", "unit: TOP MS 7,1");
    play(g, Card.ORDER_LIGHT); order(g, at(g, "5,10"));
    yes("Order Light Ships: through a friendly ship (NEP.Q14)", Moves.destinations(g, at(g, "5,10")).containsKey(Board.parse("5,8")));
    yes("but not ending on it", !Moves.destinations(g, at(g, "5,10")).containsKey(Board.parse("5,9")));
  }

  /** Swell and Squall: played when drawn, both sides, for the rest of the battle (NEP.Q18). */
  static void weather() {
    Game g = game("unit: BOTTOM MS 5,10", "unit: TOP MS 7,1");
    int before = g.deck.size();
    g.deck.clear(); g.deck.add(Card.SWELL); g.discard.clear(); g.discard.add(Card.PROBE_LEFT);
    Card c = g.drawCard();
    eq("the Swell is set aside and a replacement drawn", Card.PROBE_LEFT, c);
    eq("one Swell in play", 1, g.swells);
    g = game("unit: BOTTOM MS 5,10", "unit: TOP MS 7,1");
    play(g, Card.FORWARD); order(g, at(g, "5,10")); g.swells = 1;   // (state is rebuilt by replay on each action: set it last)
    eq("Swell: Medium Ship moves 2 (NEP.Q18)", 2, reach(g, at(g, "5,10")));
    g = game("unit: BOTTOM SHS 5,10", "unit: TOP MS 7,1");
    play(g, Card.FORWARD); order(g, at(g, "5,10")); g.swells = 1;
    eq("Swell: never below 1 MP (NEP.Q18)", 1, reach(g, at(g, "5,10")));
    yes("deck was full before", before > 0);
  }


  static Piece pc(Game g, Piece p) { return g.piece(p.id); }
  /** Attack and, if the defender is asked (evade, or a reply card it could hold), stand: the dice then ride on that answer. */
  static void strike(Game g, Piece a, String hex, String faces) {
    attack(g, a, hex, faces);
    if (g.decision() != null && g.decision().kind == Decision.Kind.RESPOND) act(g, "RESPOND|STAND", faces);
  }
  /** The dice of the most recent roll made by this piece. */
  static int diceOf(Game g, Piece p) { for (int i = g.rolls.size() - 1; i >= 0; i--) if (g.rolls.get(i).title.args.length > 0 && String.valueOf(g.rolls.get(i).title.args[0]).equals(String.valueOf(Msg.p(p)))) return g.rolls.get(i).faces.size(); return -1; }
  static Game battle(String card, String... lines) { Game g = game(lines); return g; }

  /** Close combat hits: target colour, swords except by Light Ships; the Ram face hits nothing in battle (NEP.R.BATTLE). */
  static void combatHits() {
    Game g = game("unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MSRL");
    eq("Medium Ship: a blue and a sword hit, the Ram does not (NEP.R.BATTLE)", 2, pc(g, d).blocks);
    g = game("unit: BOTTOM LS 6,6", "unit: TOP LS 6,5");
    a = at(g, "6,6"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "LS");
    eq("Light Ships score no swords (NEP.R.BATTLE)", 3, pc(g, d).blocks);
    g = game("unit: BOTTOM HS 6,6", "unit: TOP SHS 6,5");
    a = at(g, "6,6"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "SLLL");
    yes("Super Heavy Ship ignores 1 sword (NEP.Q7)", !pc(g, d).gone);
    g = game("unit: BOTTOM MS 6,6 marines", "unit: TOP MS 6,5");
    a = at(g, "6,6"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MMMM");
    eq("Marines: 4 dice for a Medium Ship (NEP.Q11)", 4, g.rolls.get(0).faces.size());
  }

  /** Leaders: 2 dice, two swords hit (NEP.Q23); lost with their ship, for 2 banners (NEP.Q27); +1 die (NEP.Q9). */
  static void leaders() {
    Game g = game("unit: BOTTOM HS 6,6", "unit: TOP MS 6,5", "leader: TOP Admiral 6,5");
    Piece a = at(g, "6,6"), d = g.unitAt(Board.parse("6,5")), l = g.leaderAt(Board.parse("6,5"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    eq("a leader casualty check is asked", Decision.Kind.LEADER_CHECK, dk(g));
    act(g, "ROLL", "SL");
    yes("one sword: the leader survives", !pc(g, l).gone);
    g = game("unit: BOTTOM HS 6,6", "unit: TOP MS 6,5", "leader: TOP Admiral 6,5");
    a = at(g, "6,6"); l = g.leaderAt(Board.parse("6,5"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    act(g, "ROLL", "SS");
    yes("two swords: the leader is lost (NEP.Q23)", pc(g, l).gone);
    g = game("unit: BOTTOM HS 6,6", "unit: TOP MS 6,5 blocks=1", "leader: TOP Admiral 6,5");
    a = at(g, "6,6"); l = g.leaderAt(Board.parse("6,5"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    yes("the leader goes down with his ship (NEP.Q9)", pc(g, l).gone);
    eq("two banners: ship and leader (NEP.Q27)", 2, g.banners(Side.BOTTOM));
    g = game("unit: BOTTOM MS 6,6", "leader: BOTTOM Admiral 6,6", "unit: TOP HS 6,5");
    a = g.unitAt(Board.parse("6,6"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "HHHH");
    eq("the flagship's extra die: 4 dice for a Medium Ship (NEP.Q9)", 4, g.rolls.get(0).faces.size());
  }

  /** Retreats: Light Ships 2 hexes a flag, others 1 (NEP.R.RETREAT); Super Heavy ignores 1 flag (NEP.Q7). */
  static void flagsAndRetreats() {
    Game g = game("unit: BOTTOM MS 6,6", "unit: TOP LS 6,5");
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "FMM");
    eq("retreat asked", Decision.Kind.RETREAT, dk(g));
    while (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("a Light Ship retreats 2 hexes for a flag", 3, pc(g, d).hex.r);
    g = game("unit: BOTTOM HS 6,6", "unit: TOP SHS 6,5");
    a = at(g, "6,6"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "FMLL");
    eq("Super Heavy Ship may ignore the flag (NEP.Q7)", Decision.Kind.IGNORE_FLAGS, dk(g));
    eq("one flag", 1, g.decision().max);
  }

  /** Mark's flags rule (29 Dec 2026, core v0.152.0): leader, support and SHS ignores are taken without asking only as far
   *  as they save blocks; then the ship retreats as far as is free; a free full retreat leaves ignoring to the player. */
  static void fewestFlags() {
    Game g = gameWith("FEWEST_IGNORE", "unit: BOTTOM HS 6,2", "unit: TOP SHS 6,1");
    Piece a = at(g, "6,2"), d = at(g, "6,1");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,1", "FMLL");
    yes("SHS on its baseline ignores the flag without asking", g.decision() == null || dk(g) != Decision.Kind.IGNORE_FLAGS);
    eq("and keeps its block", false, pc(g, d).gone);
    eq("and holds", 1, pc(g, d).hex.r);
    g = gameWith("FEWEST_IGNORE", "unit: BOTTOM HS 6,6", "unit: TOP SHS 6,5");
    a = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "FMLL");
    eq("free full retreat: ignoring is the player's choice", Decision.Kind.IGNORE_FLAGS, dk(g));
    g = gameWith("FEWEST_IGNORE", "unit: BOTTOM MS 6,3", "unit: TOP MS 6,2", "leader: TOP Navarch 6,2", "unit: TOP MS 5,2", "unit: TOP MS 7,2");
    a = at(g, "6,3"); d = g.unitAt(Board.parse("6,2"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,2", "FFL");
    eq("two flags, room for one: asked only about the second (core v0.153.0)", 1, g.decision().least);
    act(g, "IGNORE_FLAGS|1");
    while (g.decision() != null && dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("ignores one, retreats the free hex", 1, pc(g, d).hex.r);
    eq("no block lost", 4, pc(g, d).blocks);
    // nothing more to ignore than is owed: no question (core v0.153.0)
    g = gameWith("FEWEST_IGNORE", "unit: BOTTOM MS 6,2", "unit: TOP MS 6,1", "leader: TOP Navarch 6,1", "unit: TOP MS 5,1", "unit: TOP MS 7,1");
    a = at(g, "6,2"); d = g.unitAt(Board.parse("6,1"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,1", "FFL");
    yes("both flags owed: not asked", g.decision() == null || dk(g) != Decision.Kind.IGNORE_FLAGS);
    eq("holds with every block", 4, pc(g, d).blocks);
  }

  /** Momentum Advance: Light and Medium Ships; bonus close combat Light Ships only (NEP.Q9, Q26); not Heavy. */
  static void advances() {
    Game g = game("unit: BOTTOM HS 6,6", "unit: TOP MS 6,5 blocks=1");
    Piece a = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    yes("no Momentum Advance for a Heavy Ship", dk(g) != Decision.Kind.ADVANCE);
    g = game("unit: BOTTOM MS 6,6", "leader: BOTTOM Admiral 6,6", "unit: TOP MS 6,5 blocks=1", "unit: TOP MS 7,4");
    a = g.unitAt(Board.parse("6,6"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    eq("a Medium Ship may advance", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,5");
    yes("no bonus combat for a Medium Ship, leader or not (NEP.Q9)", dk(g) != Decision.Kind.BONUS_ATTACK);
    g = game("unit: BOTTOM LS 6,6", "unit: TOP LS 6,5 blocks=1", "unit: TOP MS 6,4");
    a = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "LL");
    act(g, "ADVANCE|6,5");
    eq("a Light Ship: bonus close combat", Decision.Kind.BONUS_ATTACK, dk(g));
    g = game("unit: BOTTOM MS 6,6", "unit: TOP MS 6,5 blocks=1", "unit: TOP MS 5,6 corvus");
    a = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MLLL");
    yes("no Momentum Advance next to an enemy Corvus (NEP.U13)", dk(g) != Decision.Kind.ADVANCE);
  }

  /** Ranged: Heavy 2 dice at 2, one fewer after moving (NEP.Q25); colour hits only; an attached transport fires 2 at 2 (NEP.Q8). */
  static void ranged() {
    Game g = game("unit: BOTTOM HS 6,7", "unit: TOP MS 6,5");
    Piece a = at(g, "6,7"), d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "MS");
    eq("Heavy Ship: 2 dice at range 2", 2, g.rolls.get(0).faces.size());
    eq("ranged: only the colour hits", 3, pc(g, d).blocks);
    g = game("unit: BOTTOM HS 6,8", "unit: TOP MS 6,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a); move(g, a, "6,7"); movesDone(g);
    strike(g, pc(g, a), "6,5", "M");
    eq("after moving: 1 die (NEP.Q25)", 1, g.rolls.get(0).faces.size());
    g = game("unit: BOTTOM MS 6,7 transport", "unit: TOP MS 6,5");
    a = at(g, "6,7");
    yes("a ship with an attached transport has ranged weapons (NEP.Q8)", a.missile() && a.range() == 2);
    g = game("unit: BOTTOM TR 6,8", "unit: TOP MS 6,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a); move(g, a, "6,7"); movesDone(g);
    yes("a Transport that moved may not battle (NEP.Q8)", Combat.targets(g, pc(g, a)).isEmpty());
  }

  /** Corvus: no retreat, flags are hits (NEP.U13); shoals: the opponent rolls 2 dice, swords sink (NEP.Q3). */
  static void corvusAndShoals() {
    Game g = game("unit: BOTTOM MS 6,6 corvus", "unit: TOP MS 6,5");
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    strike(g, a, "6,5", "FLL");
    eq("Corvus: the flag costs a block, no retreat", 3, pc(g, d).blocks);
    eq("still in its hex", "6,5", pc(g, d).hex.toString());
    g = game("unit: BOTTOM MS 6,8", "unit: TOP MS 7,1", "terrain: BROKEN 6,7");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    g.applyRecorded(Action.decode("MOVE|" + a.id + "|6,7" + rolls("SL")));
    eq("a shoal: one sword sinks a block (NEP.Q3)", 3, pc(g, a).blocks);
    eq("and the ship stopped", "6,7", pc(g, a).hex.toString());
  }

  /** Actium: a ship carrying a leader, ordered, starting on the Octavian edge, moves off for a banner (2020 post). */
  // ------------------------------------------------------------------ rams and Diekplus (0.0.5)

  static void ram(Game g, Piece a, String from, String target, String faces) { act(g, "RAM|" + a.id + "|" + from + "|" + target, faces); }
  static String ls(int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append('L'); return b.toString(); }
  static void noReplyCards(Game g) { for (Side sd : Side.values()) { g.hands.get(sd).removeIf(c -> c == Card.ARCHERS || c == Card.REINFORCED_RAMS); while (g.hands.get(sd).size() < 4) { Card c = g.deck.remove(0); if (c != Card.ARCHERS && c != Card.REINFORCED_RAMS) g.hands.get(sd).add(c); else g.deck.add(c); } } }
  /** Confirmed rolls (CONFIRM_ROLLS, core docs/confirmed-rolls.md, as Ancients UE): the attacker's Ready, the defender's
   *  answer, the Battle Back seen; a fire seen by the target's side; a ram: Ready, the target's answer, a ram back seen;
   *  the bot goes on at once; a replay plays alike; without the option nothing changes. */
  static void confirmedRolls() {
    Game g = gameWith("CONFIRM_ROLLS", "unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
    noReplyCards(g);
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    yes("Confirmed rolls: said in the log", String.join("\n", g.log()).contains("Confirmed rolls"));
    play(g, Card.PROBE_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "");
    eq("Confirmed rolls: the attacker is asked first: Ready", List.of("READY"), g.decision().options);
    eq("Confirmed rolls: the attacker's Ready", Side.BOTTOM, g.decision().side);
    eq("Confirmed rolls: the attacker's dice shown", Combat.diceByRules(g, a, d), ((Number) g.decision().msg.args[2]).intValue());
    yes("Confirmed rolls: no dice before Ready", g.rolls.isEmpty());
    eq("Confirmed rolls: the bot presses Ready at once", "READY", new HeuristicBot().choose(g, new Random(1)).arg(0));
    act(g, "RESPOND|READY");
    eq("Confirmed rolls: then the defender answers, even with only Stand", List.of("STAND"), g.decision().options);
    eq("Confirmed rolls: the defender's answer", Side.TOP, g.decision().side);
    act(g, "RESPOND|STAND", ls(Combat.diceByRules(g, a, d)));
    eq("Confirmed rolls: the Battle Back seen by the attacker", List.of("SEEN"), g.decision().options);
    eq("Confirmed rolls: seen by the attacking side", Side.BOTTOM, g.decision().side);
    int bb = ((Number) g.decision().msg.args[2]).intValue(), before = g.rolls.size();
    act(g, "RESPOND|SEEN", ls(bb));
    eq("Confirmed rolls: the Battle Back rolls the dice shown", bb, g.rolls.get(before).faces.size());
    eq("Confirmed rolls: replayed alike", g.encodedHistory(), Game.replay(g.scenario, g.encodedHistory()).encodedHistory());

    Game f = gameWith("CONFIRM_ROLLS", "unit: BOTTOM HS 6,7", "unit: TOP MS 6,5");
    noReplyCards(f);
    play(f, Card.PROBE_CENTER); order(f, at(f, "6,7")); movesDone(f);
    attack(f, at(f, "6,7"), "6,5", "");
    eq("Confirmed rolls: Ready before a fire", List.of("READY"), f.decision().options);
    act(f, "RESPOND|READY");
    eq("Confirmed rolls: the fire seen by the target's side", List.of("SEEN"), f.decision().options);
    eq("Confirmed rolls: seen by the target's side", Side.TOP, f.decision().side);
    eq("Confirmed rolls: the bot sees it at once", "SEEN", new HeuristicBot().choose(f, new Random(1)).arg(0));
    act(f, "RESPOND|SEEN", "MS");
    eq("Confirmed rolls: the fire rolled", 2, f.rolls.get(f.rolls.size() - 1).faces.size());

    Game r = gameWith("CONFIRM_ROLLS", "unit: BOTTOM MS 6,8", "unit: TOP MS 6,5");
    noReplyCards(r);
    Piece ra = at(r, "6,8");
    play(r, Card.PROBE_CENTER); order(r, ra);
    act(r, "RAM|" + ra.id + "|6,6|6,5");
    eq("Confirmed rolls: Ready before a ram", List.of("READY"), r.decision().options);
    eq("Confirmed rolls: the rammer's Ready", Side.BOTTOM, r.decision().side);
    yes("Confirmed rolls: no ram dice before Ready", r.rolls.isEmpty());
    act(r, "RESPOND|READY");
    eq("Confirmed rolls: the rammed ship answers, even with only Stand", List.of("STAND"), r.decision().options);
    eq("Confirmed rolls: the target's answer", Side.TOP, r.decision().side);
    act(r, "RESPOND|STAND", "RLLL");
    eq("Confirmed rolls: the ram rolled", 1, r.rolls.size());
    // Reinforced Rams: the rammer sees the ram back coming
    Game rr = gameWith("CONFIRM_ROLLS", "unit: BOTTOM MS 6,8", "unit: TOP MS 6,5");
    noReplyCards(rr); rr.hands.get(Side.TOP).set(0, Card.REINFORCED_RAMS);
    Piece rra = at(rr, "6,8");
    play(rr, Card.PROBE_CENTER); order(rr, rra);
    act(rr, "RAM|" + rra.id + "|6,6|6,5");
    act(rr, "RESPOND|READY");
    yes("Confirmed rolls: Reinforced Rams offered", rr.decision().options.contains("RRAMS"));
    act(rr, "RESPOND|RRAMS");
    eq("Confirmed rolls: the ram back seen by the rammer", List.of("SEEN"), rr.decision().options);
    eq("Confirmed rolls: seen by the rammer's side", Side.BOTTOM, rr.decision().side);
    act(rr, "RESPOND|SEEN", "LLLLLLLL");
    eq("Confirmed rolls: both rams rolled", 2, rr.rolls.size());

    Game n = game("unit: BOTTOM HS 6,7", "unit: TOP MS 6,5");
    noReplyCards(n);
    play(n, Card.PROBE_CENTER); order(n, at(n, "6,7")); movesDone(n);
    strike(n, at(n, "6,7"), "6,5", "MS");
    yes("Confirmed rolls off: the fire rolls at once", !n.rolls.isEmpty());
  }
  /** Core standard "A hand's size keeps the card played this turn": the count shown holds the turn's card until the draw. */
  static void handShown() {
    Game g = game("unit: BOTTOM MS 6,6", "unit: TOP MS 6,2");
    int n = g.hands.get(Side.BOTTOM).size();
    eq("hand shown before the card: the hand", n, g.handShown(Side.BOTTOM));
    play(g, Card.PROBE_CENTER);
    eq("hand shown after the card is played: the same count", n, g.handShown(Side.BOTTOM));
    eq("the hand itself is one smaller", n - 1, g.hands.get(Side.BOTTOM).size());
    order(g, at(g, "6,6")); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE));
    while (g.active() == Side.BOTTOM && g.phase() != Game.Phase.OVER && g.decision() != null && g.decision().canDecline) g.apply(new Action(Action.Type.DECLINE));
    eq("after the draw: the hand again", g.hands.get(Side.BOTTOM).size(), g.handShown(Side.BOTTOM));
    eq("the other side: its hand", g.hands.get(Side.TOP).size(), g.handShown(Side.TOP));
  }
  static void rams() {
    Game g = game("unit: BOTTOM MS 6,8", "unit: TOP MS 6,5");
    Piece a = at(g, "6,8"), d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("a ram from 2 hexes away: 2 MP + 1 (NEP.R.RAM)", g.ramOptions(a).getOrDefault(Board.parse("6,5"), List.of()).contains(Board.parse("6,6")));
    ram(g, a, "6,6", "6,5", "RRLS");
    eq("each Ram face hits; swords do not", 2, pc(g, d).blocks);
    eq("the rammer stays adjacent", "6,6", pc(g, a).hex.toString());
    yes("the ram ends the move", pc(g, a).moveDone);
    yes("no battle back (NEP.R.RAM)", g.rolls.size() == 1);

    g = game("unit: BOTTOM MS 6,6", "unit: TOP MS 6,5");
    a = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("no ram by a ship that starts next to an enemy (NEP.R.RAM)", g.ramOptions(pc(g, a)).isEmpty());
    Game g1 = g; Piece a1 = a;
    fails("the ram is refused", () -> ram(g1, a1, "6,6", "6,5", "RRRR"));

    g = game("unit: BOTTOM HS 6,9", "unit: TOP MS 6,5", "unit: TOP MS 7,7");
    a = at(g, "6,9");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("HS (2 MP): no ram that needs 2 hexes of movement", !g.ramOptions(a).containsKey(Board.parse("6,5")));
    yes("HS: a ram after 1 hex", g.ramOptions(a).containsKey(Board.parse("7,7")));

    g = game("unit: BOTTOM MS 6,8", "unit: TOP HS 6,5");
    a = at(g, "6,8"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "RRLL");
    eq("a heavier class ignores 1 ram hit from a lighter one", 2, pc(g, d).blocks);

    g = game("unit: BOTTOM MS 6,8", "unit: TOP SHS 6,5");
    a = at(g, "6,8"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "RRRLLL");
    yes("SHS: 1 ignored, the rest re-rolled, only Heavy faces hit (NEP.Q10)", !pc(g, d).gone);
    g = game("unit: BOTTOM MS 6,8", "unit: TOP SHS 6,5");
    a = at(g, "6,8"); d = at(g, "6,5");
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "RRRLHL");
    yes("SHS: a Heavy face on the re-roll sinks it", pc(g, d).gone);
    eq("the rammer enters the emptied hex and stops", "6,5", pc(g, a).hex.toString());

    g = game("unit: BOTTOM HS 6,8 el", "unit: TOP MS 6,6");
    a = at(g, "6,8"); d = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a);
    act(g, "RAM|" + a.id + "|6,7|6,6");
    eq("a lighter class may evade the ram (NEP.Q22)", List.of("STAND", "EVADE"), g.decision().options);
    act(g, "RESPOND|EVADE");
    while (dk(g) == Decision.Kind.EVADE) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("the evader is not rolled against", 4, pc(g, d).blocks);
    eq("it evades 2 hexes towards its baseline", 4, pc(g, d).hex.r);
    eq("the rammer enters the vacated hex and stops", "6,6", pc(g, a).hex.toString());

    g = game("unit: BOTTOM LS 6,8", "unit: TOP LS 6,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "LLLL");
    yes("Light v Light: no evade (NEP.Q22)", pc(g, at(g, "6,5")).blocks == 4 && dk(g) != Decision.Kind.RESPOND);

    g = game("unit: BOTTOM MS 6,8", "unit: TOP MS 6,5");
    a = at(g, "6,8"); d = at(g, "6,5");
    g.hands.get(Side.TOP).set(0, Card.REINFORCED_RAMS);
    play(g, Card.PROBE_CENTER); order(g, a);
    act(g, "RAM|" + a.id + "|6,6|6,5");
    eq("Reinforced Rams is offered", List.of("STAND", "RRAMS"), g.decision().options);
    act(g, "RESPOND|RRAMS", "RLLLRRLL");
    eq("Reinforced Rams: the target loses its hits", 3, pc(g, d).blocks);
    eq("... and the rammer is rammed at the same time (NEP.U4)", 2, pc(g, a).blocks);
    yes("the replying player draws first", g.firstStrikeDraws.contains(Side.TOP));

    g = game("banners: 1", "unit: BOTTOM SHS 6,7 el", "unit: TOP SHS 6,5");
    a = at(g, "6,7"); d = at(g, "6,5");
    g.hands.get(Side.TOP).set(0, Card.REINFORCED_RAMS);
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("an Elite SHS has the MP to ram (NEP.Q6)", g.ramOptions(a).containsKey(Board.parse("6,5")));
    act(g, "RAM|" + a.id + "|6,6|6,5");
    act(g, "RESPOND|RRAMS", "RHRH");
    yes("both sides at their last banner at once: a draw (NEP.U4)", g.isDraw());

    g = game("unit: BOTTOM MS 6,8 masts", "unit: TOP MS 6,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "LLLL");
    eq("ramming with Masts up: they are lost and the rammer takes 1 hit (NEP.U12)", 3, pc(g, a).blocks);
    yes("the marker is gone for good", pc(g, a).sails == null);

    g = game("unit: BOTTOM MS 6,8", "unit: TOP MS 6,5", "leader: TOP Admiral 6,5");
    a = at(g, "6,8"); Piece l = g.leaderAt(Board.parse("6,5"));
    play(g, Card.PROBE_CENTER); order(g, a);
    ram(g, a, "6,6", "6,5", "RLLLL");
    eq("a leader casualty check on ram losses (NEP.Q23)", Decision.Kind.LEADER_CHECK, dk(g));
    act(g, "ROLL", "SS");
    yes("two swords: lost", pc(g, l).gone);

    g = game("unit: BOTTOM MS 6,9", "unit: TOP MS 6,5");
    a = at(g, "6,9"); d = at(g, "6,5");
    play(g, Card.RAMMING_SPEED); order(g, a);
    yes("Ramming Speed's extra MP may be used to ram (NEP.U5)", g.ramOptions(a).containsKey(Board.parse("6,5")));
    ram(g, a, "6,6", "6,5", "SRLL");
    eq("using the extra MP: a sword on the Ramming Speed die costs a block", 3, pc(g, a).blocks);
    eq("... rolled before the ram, which has 3 dice", 3, pc(g, d).blocks);

    g = game("unit: BOTTOM MS 6,8", "unit: TOP MS 6,5");
    a = at(g, "6,8");
    play(g, Card.METOPON); order(g, a);
    yes("Metopon: no ram (NEP.Q15)", g.ramOptions(pc(g, a)).isEmpty());
    g = game("unit: BOTTOM MS 6,8 transport", "unit: TOP MS 6,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("towing a transport: no ram, no Diekplus (NEP.Q8)", g.ramOptions(a).isEmpty() && g.diekOptions(a).isEmpty());
  }

  static void diekplus() {
    Game g = game("unit: BOTTOM LS 6,8", "unit: TOP MS 6,6");
    Piece a = at(g, "6,8"), d = at(g, "6,6");
    play(g, Card.PROBE_CENTER); order(g, a);
    eq("the exit is the hex directly opposite the approach", "7,5", g.diekExit(Board.parse("6,7"), Board.parse("6,6")).toString());
    act(g, "DIEKPLUS|" + a.id + "|6,7|6,6", "RL");
    eq("Diekplus: 1 die per 2 blocks, Ram faces hit (NEP.R.DIEK)", 3, pc(g, d).blocks);
    eq("the ship is out on the far side", "7,5", pc(g, a).hex.toString());
    eq("and may go on moving (NEP.Q24)", a.id, g.decision().subject);
    yes("... with what is left: no second Diekplus", g.diekOptions(pc(g, a)).isEmpty());
    yes("... a ram on the ship just passed, from the exit hex", g.ramOptions(pc(g, a)).getOrDefault(Board.parse("6,6"), List.of()).contains(Board.parse("7,5")));
    ram(g, pc(g, a), "7,5", "6,6", "RRLL");
    eq("LS v MS: 1 of the 2 hits ignored", 2, pc(g, d).blocks);

    g = game("unit: BOTTOM LS 6,8", "unit: TOP MS 6,6");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    act(g, "DIEKPLUS|" + a.id + "|6,7|6,6", "LL");
    act(g, "DECLINE");
    yes("the ship may stop after a Diekplus", pc(g, a).moveDone && g.continuing() == null);

    g = game("unit: BOTTOM LS 6,8", "unit: TOP MS 6,6", "unit: TOP MS 7,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("the exit hex must be vacant", !g.diekOptions(a).getOrDefault(Board.parse("6,6"), List.of()).contains(Board.parse("6,7")));

    g = game("unit: BOTTOM HS 6,8 el", "unit: TOP MS 6,6");
    a = at(g, "6,8");
    play(g, Card.ORDER_HEAVY); order(g, a);
    act(g, "DIEKPLUS|" + a.id + "|6,7|6,6", "LLL");
    eq("an Elite HS (3 blocks): 2 dice, rounded up (NEP.Q24)", 2, g.rolls.get(g.rolls.size() - 1).faces.size());

    g = game("unit: BOTTOM LS 6,11", "unit: TOP MS 6,6");
    a = at(g, "6,11");
    play(g, Card.PROBE_CENTER); order(g, a);
    yes("without Shearing: no Diekplus 4 hexes away", !g.diekOptions(a).containsKey(Board.parse("6,6")));
    g = game("unit: BOTTOM LS 6,11", "unit: TOP MS 6,6");
    a = at(g, "6,11");
    play(g, Card.SHEARING); order(g, a);
    yes("Shearing: +2 MP in a move that completes a Diekplus (NEP.U9)", g.diekOptions(a).containsKey(Board.parse("6,6")));
    eq("... but not for a plain move", 4, reach(g, a));

    g = game("unit: BOTTOM LS 6,8", "unit: TOP MS 6,6", "terrain: BROKEN 7,5");
    a = at(g, "6,8");
    play(g, Card.PROBE_CENTER); order(g, a);
    act(g, "DIEKPLUS|" + a.id + "|6,7|6,6", "LLSL");
    eq("out into a shoal: it stops and rolls (NEP.Q3)", 3, pc(g, a).blocks);
    yes("the move is over", g.continuing() == null && pc(g, a).moveDone);
  }

  static void actiumExit() {
    Game g = game("unit: TOP MS 6,11", "leader: TOP Antony 6,11", "unit: TOP MS 8,11", "unit: BOTTOM MS 2,1", "exit: TOP flagships start banners=1 LEFT,CENTER,RIGHT");
    Piece f = g.unitAt(Board.parse("6,11")), o = g.unitAt(Board.parse("8,11"));
    if (g.active != Side.TOP) { play(g, Card.PROBE_LEFT); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); movesDone(g); if (g.phase() == Game.Phase.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE)); }
    play(g, Card.FORWARD); order(g, f, o);
    yes("the flagship may exit", Moves.canExit(g, pc(g, f)));
    yes("a ship without a leader may not", !Moves.canExit(g, pc(g, o)));
  }

  /** The converted scenarios load and set up (NEP.Q28). */
  static void scenarios() {
    for (String code : new String[] { "N01", "N02", "N05" }) {
      try {
        String t = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccnepue/scenarios/" + code + ".txt")), "UTF-8");
        Scenario s = Scenario.parse(t);
        Game g = new Game(s, new Random(1)); g.applyRecorded(Action.decode("CONCEDE|START"));
        yes(code + " sets up on a 13 x 11 board", g.board.rows == 11 && g.board.cols == 13);
      } catch (Exception e) { fail++; System.out.println("FAIL " + code + ": " + e); }
    }
    Scenario e = Scenario.parse(read("N02"));
    int t = 0, c = 0; for (Scenario.UnitDef u : e.units) { if (u.transport) t++; if (u.corvus) c++; }
    eq("Ecnomus: five Roman ships towing transports", 5, t);
    eq("Ecnomus: every Roman Medium Ship has a Corvus", 15, c);
    yes("Ecnomus is rules-complete", e.ready());
    Game g = game("option: TOWING_SLOW", "unit: BOTTOM MS 5,10 transport", "unit: BOTTOM MS 8,10", "unit: TOP MS 7,1");
    play(g, Card.FORWARD); order(g, at(g, "5,10"), at(g, "8,10"));
    eq("Ecnomus: a ship towing a transport moves 1 less (2)", 2, reach(g, at(g, "5,10")));
    eq("Ecnomus: a ship without one moves 3", 3, reach(g, at(g, "8,10")));
  }
  static String read(String code) { try { return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccnepue/scenarios/" + code + ".txt")), "UTF-8"); } catch (Exception x) { throw new RuntimeException(x); } }
}
