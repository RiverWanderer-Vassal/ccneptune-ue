// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;

import java.util.*;

/**
 * Core enums and unit data for Neptune, the Commands & Colors: Ancients galley-battle variant (Neptune rules, Crew &amp;
 * Weapons and the Naval Unit Chart, Nov 2026), with Mark Benson's rulings of 12 Nov 2026 (rules spec, section 17).
 */
public final class Types {
  private Types() {}

  /** Unit weight class: the colour of the unit's symbol (green circle, blue triangle, red square). NEP.R.UNITS */
  public enum Weight { LIGHT, MEDIUM, HEAVY }

  /** Battle die faces, one of each: Light, Medium, Heavy, Ram, Flag (banner), Swords. The Ram face takes the place of
   *  CCA's leader helmet. NEP.R.DICE */
  public enum Face {
    LIGHT, MEDIUM, HEAVY, RAM, FLAG, SWORD;
    public static final Face[] DIE = { LIGHT, MEDIUM, HEAVY, RAM, FLAG, SWORD };
    public static Face of(Weight w) { return w == Weight.LIGHT ? LIGHT : w == Weight.MEDIUM ? MEDIUM : HEAVY; }
    public Weight weight() { return this == LIGHT ? Weight.LIGHT : this == MEDIUM ? Weight.MEDIUM : this == HEAVY ? Weight.HEAVY : null; }
  }

  /**
   * A ship unit type (Naval Unit Chart; rules "Ship Units" and "Ship Unit Combat"; NEP.Q6–Q8).
   * move = movement points; moveBattle = hexes it may move and still battle (Transports: move or battle, NEP.Q8);
   * cc = close-combat dice; range/ranged = missile range and dice when holding; retreat = hexes per flag.
   */
  public enum Kind {
    //                         name                   weight         blk mv mvB cc bb  rng rd retreat
    LS("Light Ships",          Weight.LIGHT,  4, 4, 4, 2, 2,  0, 0, 2),
    MS("Medium Ships",         Weight.MEDIUM, 4, 3, 3, 3, 3,  0, 0, 1),
    HS("Heavy Ships",          Weight.HEAVY,  3, 2, 2, 4, 4,  2, 2, 1),
    SHS("Super Heavy Ships",   Weight.HEAVY,  1, 1, 1, 5, 5,  3, 3, 1),
    TR("Transport",            Weight.HEAVY,  1, 2, 0, 3, 3,  2, 2, 1);

    public final String name; public final Weight weight;
    public final int blocks, move, moveBattle, cc, battleBack, range, rangedDice, retreat;
    /** Ships are all treated as "foot" by the inherited CCA code (no mounted rules apply at sea). */
    public final boolean foot = true;
    Kind(String n, Weight w, int blocks, int move, int moveBattle, int cc, int bb, int range, int rangedDice, int retreat) {
      name = n; this.weight = w; this.blocks = blocks; this.move = move; this.moveBattle = moveBattle;
      this.cc = cc; battleBack = bb; this.range = range; this.rangedDice = rangedDice; this.retreat = retreat;
    }
    public boolean mounted() { return false; }
    public boolean ship() { return this != TR; }
    public boolean transport() { return this == TR; }
    /** Class order for "lighter class" (ram ignores, evading a ram: NEP.R.RAM, NEP.Q22). Transports are not a ship class. */
    public int shipClass() { return this == LS ? 1 : this == MS ? 2 : this == HS ? 3 : this == SHS ? 4 : 0; }
    /** Heavy for ordering and hits: Heavy and Super Heavy Ships (rules; NEP.U10), never Transports (NEP.Q8). */
    public boolean heavyClass() { return this == HS || this == SHS; }
    /** Missile weapons: Heavy and Super Heavy Ships, Transports. */
    public boolean missile() { return range > 0; }
    /** Hits on swords in Close Combat: every type except Light Ships. */
    public boolean swordHits() { return this != LS; }
    /** Sword hits ignored in battle: Super Heavy Ships 1, Fire included (NEP.Q7). */
    public int ignoresSwords() { return this == SHS ? 1 : 0; }
    /** Flags ignored: Super Heavy Ships 1 (NEP.Q7). */
    public int ignoresFlags() { return this == SHS ? 1 : 0; }
    /** Bonus Close Combat after a Momentum Advance: Light Ships only (NEP.Q9). */
    public boolean bonusWithoutLeader() { return this == LS; }
    /** Momentum Advance: Light and Medium Ships. */
    public boolean advances() { return this == LS || this == MS; }

    // ---- inherited CCA predicates: no Neptune unit has these ----
    public boolean lightFoot() { return false; }
    public boolean lightFootOrAux() { return false; }
    public boolean warMachine() { return false; }
    public boolean cavalry() { return false; }
    public boolean chariot() { return false; }
    public boolean camel() { return false; }
    public boolean elephant() { return false; }
    public boolean horse() { return false; }
    public boolean fullStrengthBonus() { return false; }
    public boolean forestFighter() { return false; }
  }

  /** CCA elephant dice: no elephants at sea; kept so inherited code compiles. */
  public static int elephantDice(Kind target) { return target.cc; }
}
