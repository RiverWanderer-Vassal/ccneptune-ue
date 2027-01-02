// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;

import ccnepue.engine.Board.Hex;
import ccnepue.engine.Types.*;

/** A unit (group of blocks) or a leader block. */
public final class Piece implements ccue.engine.Msg.Ref {
  @Override public int id() { return id; }
  public final int id;
  public final Side side;
  public final Kind kind;       // null for a leader
  public final String name;     // leader name (or null for a unit)
  /** Image name (without .png) from the scenario: the army's sticker art. */
  public final String art;
  public Hex hex;               // null when off the battlefield
  public int blocks;
  /** Blocks the unit started the battle with (Rally restores up to this). */
  public int startBlocks;
  /** Its blocks at the start of the latest combat it was rolled against (core v0.206.3 banners.strengthAtStart: an
   *  eliminated ship's banner shows this, before that combat's hits and any retreat losses). Display only. */
  public int fightBlocks = -1;
  /** The step and rolling side of that combat: later rolls at it in the same step by the same side (a ram re-roll) are
   *  the same combat; -1 if none yet. */
  int fightStep = -1; Side fightBy;
  public boolean gone;          // eliminated, evaded off, or a war machine crew that escaped
  /** Scenario flags: no ranged weapons ("NR"), auxilia with bows (range 3), special unit name (e.g. Sacred Band). */
  public boolean noRanged, bow;
  public String special;
  /** The army a piece belongs to when a side has two (option ARMIES:side, 210 Picenum: Lentulus' and Gellius'). */
  public String army;
  /** May not move or advance (306 Bibracte: the recruits left in the camp); may battle. */
  public boolean fixed;
  /** Hexes the piece may not leave (603: the women and children and their leader stay in Argos), or null. */
  public java.util.Set<Board.Hex> confine;
  /** Roman legion rules (Marius, Imperial, Julian Legions): heavy and medium infantry armed with pilum and sword
   *  (missile capable, range 2, 1 die whether holding or moving); Julian legions may also move 2 hexes without battling. */
  public boolean pilum, julian;
  /** Hoplite Infantry rule: a Medium Infantry hoplite may also be ordered by Order Mounted and Mounted Charge. */
  public boolean hoplite;
  /** Neptune crew and equipment, set by the scenario (NEP.CW; spec section 4): Elite (+1 MP), Novice (-1 MP), Marines
   *  (+1 close-combat die), Corvus, Fire; an attached (towed) Transport, set up with its ship and lost with it (NEP.Q8). */
  public boolean elite, novice, marines, corvus, fire, transport;
  /** Masts and Sails: null = neither; false = Masts; true = under Sail (Transports always, NEP.Q8). Lost for good on
   *  ramming (Crew &amp; Weapons). */
  public Boolean sails;
  public boolean underSail() { return Boolean.TRUE.equals(sails) || (kind != null && kind.transport()); }
  /** The reserve group a piece waits off the battlefield in (null: on the battlefield from the start). */
  public String reserve;

  // ---- per-turn state (reset at the start of each turn) ----
  public boolean ordered;
  public int moved;             // hexes moved this turn
  public boolean moveDone;      // may not move (again) this turn
  public boolean battled;       // has had its battle this turn (ranged or close)
  public boolean climbed;       // advanced from lower ground onto a very steep hill this turn (223): no bonus combat
  public boolean noBattle;      // may not battle this turn (terrain, auxilia moved 2, war machine moved, joined by a leader...)
  public boolean mustBattle;    // warriors (or Double Time warriors) that charged 2+ hexes
  public boolean detached;      // a leader ordered to detach and move alone
  public boolean leaderJoined;  // a moving leader attached to this unit: it may move no further this turn
  public int fires;             // Darken the Sky: ranged combats made (2 allowed)
  public int extraDice;         // I Am Spartacus (+1) this turn
  public boolean secondMoveDone;// Move-Fire-Move: the second move has been made
  public int firstMove;         // Move-Fire-Move: hexes moved before firing
  public boolean enteredMarshThisMove;
  /** Neptune move state (NEP.R.RAM, NEP.R.DIEK): MP still to spend after a Diekplus (-1: not continuing), MP spent this
   *  move, the Ramming Speed die rolled, a Diekplus made. */
  public int cont = -1, spent; public boolean rsRolled, diek;
  /** Epic: the card that ordered this piece this turn (null in the standard game: the turn's one card), the issue (card
   *  played) it belongs to, and whether that card was used as "1 unit of your choice". */
  public Card orderCard; public int issue; public boolean oneUnit;
  /** Epic team play: the Field General seat(s) commanding this piece this turn ("L", "LC"...), or "". */
  public String seat = "";

  Piece(int id, Side side, Kind kind, String name, String art, Hex hex) {
    this.id = id; this.side = side; this.kind = kind; this.name = name; this.art = art; this.hex = hex;
    this.blocks = kind == null ? 1 : kind.blocks; this.startBlocks = blocks;
  }
  public boolean isLeader() { return kind == null; }
  /** Special units (expansions 1, 2, 4, 6; commandsandcolors.net unit pages): hits on leader symbols in Close Combat
   *  (Sacred Band, Silver Shields, Praetorian Guard, Skiritae); may ignore one flag (those and the Companions); ignore one
   *  sword in Close Combat (Companions); move two hexes and battle (Skiritae); bows, range 3 (Immortals). */
  public boolean specialIs(String... names) { if (special == null) return false; String s = special.replace('_', ' '); for (String n : names) if (s.equalsIgnoreCase(n)) return true; return false; }
  public boolean leaderHitsAlways() { return specialIs("Sacred Band", "Silver Shields", "Praetorian Guard", "Skiritae"); }
  public boolean specialFlag() { return specialIs("Sacred Band", "Silver Shields", "Praetorian Guard", "Skiritae", "Companions"); }
  public boolean specialSword() { return specialIs("Companions"); }
  /** Scenario option SPECIAL_SWORD:name — that special unit also ignores one sword in Close Combat. */
  public boolean specialSword(Game g) { if (specialSword()) return true; for (String o : g.rules()) if (o.startsWith("SPECIAL_SWORD:") && specialIs(o.substring(14))) return true; return false; }
  public boolean full() { return kind != null && blocks >= startBlocks; }
  /** Ranged weapons (scenario flags may take them away, or add them to auxilia bows). */
  /** Ranged weapons: the type's, or an attached transport's 2 dice at range 2 (NEP.Q8). */
  public boolean missile() { return kind != null && (kind.missile() || transport) && !noRanged; }
  public int range() { return kind == null ? 0 : Math.max(kind.range, transport ? 2 : 0); }
  /** Ranged dice when holding: the type's, or an attached transport's 2 (an alternative, never added: NEP.Q8). */
  public int rangedDice() { return kind == null ? 0 : Math.max(kind.rangedDice, transport ? 2 : 0); }
  public void resetTurn() {
    ordered = false; moved = 0; moveDone = battled = noBattle = mustBattle = detached = leaderJoined = climbed = false;
    fires = 0; extraDice = 0; secondMoveDone = false; firstMove = 0; enteredMarshThisMove = false;
    cont = -1; spent = 0; rsRolled = diek = false;
    orderCard = null; issue = 0; oneUnit = false; seat = "";
  }
  /** The per-turn state of another copy of this piece (a catch-up puts back the turn as it ended). */
  void copyTurn(Piece q) {
    ordered = q.ordered; moved = q.moved; moveDone = q.moveDone; battled = q.battled; noBattle = q.noBattle; mustBattle = q.mustBattle;
    detached = q.detached; leaderJoined = q.leaderJoined; climbed = q.climbed; fires = q.fires; extraDice = q.extraDice;
    secondMoveDone = q.secondMoveDone; firstMove = q.firstMove; enteredMarshThisMove = q.enteredMarshThisMove;
    cont = q.cont; spent = q.spent; rsRolled = q.rsRolled; diek = q.diek; orderCard = q.orderCard; issue = q.issue; oneUnit = q.oneUnit; seat = q.seat;
  }
  Piece copy() {
    Piece p = new Piece(id, side, kind, name, art, hex);
    p.blocks = blocks; p.startBlocks = startBlocks; p.gone = gone; p.reserve = reserve; p.noRanged = noRanged; p.bow = bow; p.special = special; p.army = army; p.fixed = fixed; p.confine = confine;
    p.pilum = pilum; p.julian = julian; p.hoplite = hoplite;
    p.elite = elite; p.novice = novice; p.marines = marines; p.corvus = corvus; p.fire = fire; p.transport = transport; p.sails = sails;
    p.ordered = ordered; p.moved = moved; p.moveDone = moveDone; p.battled = battled; p.noBattle = noBattle; p.mustBattle = mustBattle;
    p.detached = detached; p.leaderJoined = leaderJoined; p.fires = fires; p.extraDice = extraDice; p.secondMoveDone = secondMoveDone;
    p.firstMove = firstMove; p.enteredMarshThisMove = enteredMarshThisMove; p.climbed = climbed;
    p.cont = cont; p.spent = spent; p.rsRolled = rsRolled; p.diek = diek;
    p.orderCard = orderCard; p.issue = issue; p.oneUnit = oneUnit; p.seat = seat;
    p.fightBlocks = fightBlocks; p.fightStep = fightStep; p.fightBy = fightBy;
    return p;
  }
  @Override public String toString() { return "#" + id + " " + (isLeader() ? name : side + " " + kind) + (hex == null ? "" : " @" + hex); }
}
