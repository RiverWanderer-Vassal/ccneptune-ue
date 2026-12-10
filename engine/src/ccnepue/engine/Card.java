package ccnepue.engine;

import ccnepue.engine.Board.Flank;

/** The Neptune Command cards (65; the v5 module's deck, NEP.Q17). Section orders are {left, center, right}. */
public enum Card {
  // Neptune Command deck (65 cards, as in the v5 module; NEP.Q17). Counts: standard deck; the Epic counts are unused.
  //                                    n  epic  L  C  R
  ORDER_1_LEFT("Order One Unit Left", 0, 0, 1, 0, 0, Group.SECTION),        // not in the Neptune deck
  ORDER_1_CENTER("Order One Unit Center", 0, 0, 0, 1, 0, Group.SECTION),    // not in the Neptune deck
  ORDER_1_RIGHT("Order One Unit Right", 0, 0, 0, 0, 1, Group.SECTION),      // not in the Neptune deck
  PROBE_LEFT("Probe Left", 3, 3, 2, 0, 0, Group.SECTION),
  PROBE_CENTER("Probe Center", 4, 4, 0, 2, 0, Group.SECTION),
  PROBE_RIGHT("Probe Right", 3, 3, 0, 0, 2, Group.SECTION),
  ADVANCE_LEFT("Advance Left", 3, 3, 3, 0, 0, Group.SECTION),
  ADVANCE_CENTER("Advance Center", 4, 4, 0, 3, 0, Group.SECTION),
  ADVANCE_RIGHT("Advance Right", 3, 3, 0, 0, 3, Group.SECTION),
  ASSAULT_LEFT("Assault Left", 1, 1, 4, 0, 0, Group.SECTION),
  ASSAULT_CENTER("Assault Center", 1, 1, 0, 4, 0, Group.SECTION),
  ASSAULT_RIGHT("Assault Right", 1, 1, 0, 0, 4, Group.SECTION),
  TRIDENT("Trident", 2, 2, 1, 1, 1, Group.SECTION),
  FORWARD("Forward", 2, 2, 2, 2, 2, Group.SECTION),
  PERIPLOUS("Periplous", 2, 2, 2, 0, 2, Group.SECTION),
  // Ship cards: orders equal to Command; with none of that type, 1 unit of choice
  ORDER_LIGHT("Order Light Ships", 2, 2, Group.TROOP),
  ORDER_MEDIUM("Order Medium Ships", 2, 2, Group.TROOP),
  ORDER_HEAVY("Order Heavy Ships", 2, 2, Group.TROOP),
  ORDER_MOUNTED("Order Mounted Troops", 0, 0, Group.TROOP),                 // not in the Neptune deck
  // Leadership cards: a leader's hex plus 3 (Any Section) or 4 (Inspired Navarch) adjacent linked hexes
  LEADERSHIP_ANY("Leadership Any Section", 3, 3, Group.LEADERSHIP),
  INSPIRED_LEFT("Inspired Left Navarch", 1, 1, Group.LEADERSHIP),
  INSPIRED_CENTER("Inspired Centre Navarch", 1, 1, Group.LEADERSHIP),
  INSPIRED_RIGHT("Inspired Right Navarch", 1, 1, Group.LEADERSHIP),
  // Tactic cards
  BOARDING("Boarding", 2, 2, Group.TACTIC),
  RAMMING_SPEED("Ramming Speed", 2, 2, Group.TACTIC),
  ARCHERS("Archers", 2, 2, Group.TACTIC),
  COUNTER_ATTACK("Counter Attack", 2, 2, Group.TACTIC),
  FIRE_ATTACK("Fire Attack", 2, 2, Group.TACTIC),
  NEPTUNES_WRATH("Neptune's Wrath", 1, 1, Group.TACTIC),
  METOPON("Metopon", 3, 3, Group.TACTIC),
  MOUNTED_CHARGE("Mounted Charge", 0, 0, Group.TACTIC),                     // not in the Neptune deck
  RALLY("Rally", 1, 1, Group.TACTIC),
  PART_RANKS("Part Ranks and Pass Through", 0, 0, Group.TACTIC),            // not in the Neptune deck
  RETIRE_REFORM("Retire and Reform", 0, 0, Group.TACTIC),                   // not in the Neptune deck
  MOVE_FIRE_MOVE("Move-Fire-Move", 0, 0, Group.TACTIC),                     // not in the Neptune deck
  SCOUT("Scout", 3, 3, Group.TACTIC),
  SHEARING("Shearing", 2, 2, Group.TACTIC),
  REINFORCED_RAMS("Reinforced Rams", 2, 2, Group.TACTIC),
  // Weather: played at once when drawn and set aside (NEP.Q18)
  SWELL("Swell", 1, 1, Group.WEATHER),
  SQUALL("Squall", 1, 1, Group.WEATHER);

  public enum Group { SECTION, TROOP, LEADERSHIP, TACTIC, WEATHER }

  /** Copies in the deck (65); epicCount is unused in Neptune. */
  public final String title; public final int count, epicCount; public final Group group;
  private final int left, center, right;
  Card(String t, int n, int e, int l, int c, int r, Group g) { title = t; count = n; epicCount = e; left = l; center = c; right = r; group = g; }
  Card(String t, int n, int e, Group g) { this(t, n, e, 0, 0, 0, g); }

  public boolean section() { return group == Group.SECTION; }
  public int orders(Flank f) { return f == Flank.LEFT ? left : f == Flank.CENTER ? center : right; }
  /** Leaders never detach from their flagship in Neptune (NEP.Q9). */
  public boolean allowsDetach() { return false; }
  /** Inspired Leadership: the section its leader and units must be in (null: Leadership Any Section). */
  public Flank inspiredFlank() { return this == INSPIRED_LEFT ? Flank.LEFT : this == INSPIRED_CENTER ? Flank.CENTER : this == INSPIRED_RIGHT ? Flank.RIGHT : null; }
  /** Linked hexes a Leadership card orders besides the leader's own hex. */
  public int linkedHexes() { return this == LEADERSHIP_ANY ? 3 : 4; }

  /** The mirror card used by Counter Attack: left and right swap. */
  public Card mirrored() {
    switch (this) {
      case ORDER_1_LEFT: return ORDER_1_RIGHT; case ORDER_1_RIGHT: return ORDER_1_LEFT;
      case PROBE_LEFT: return PROBE_RIGHT; case PROBE_RIGHT: return PROBE_LEFT;
      case ADVANCE_LEFT: return ADVANCE_RIGHT; case ADVANCE_RIGHT: return ADVANCE_LEFT;
      case ASSAULT_LEFT: return ASSAULT_RIGHT; case ASSAULT_RIGHT: return ASSAULT_LEFT;
      case INSPIRED_LEFT: return INSPIRED_RIGHT; case INSPIRED_RIGHT: return INSPIRED_LEFT;
      default: return this;
    }
  }
  /** Epic Ancients II: how a card may be played — FIELD (issued to Field Generals), ARMY, or both (troop cards,
   *  Counter Attack); First Strike is a reaction card. */
  public boolean epicField() { return this != NEPTUNES_WRATH && this != RALLY && this != ARCHERS && this != REINFORCED_RAMS && group != Group.WEATHER; }
  public boolean epicArmy() { return group == Group.TROOP || this == NEPTUNES_WRATH || this == RALLY || this == COUNTER_ATTACK; }
  /** The section a section card names (null for cards that name none or several). */
  public Flank namedFlank() {
    if (!section() || this == TRIDENT || this == FORWARD || this == PERIPLOUS) return null;
    return left > 0 ? Flank.LEFT : center > 0 ? Flank.CENTER : Flank.RIGHT;
  }
  public boolean orderOne() { return this == ORDER_1_LEFT || this == ORDER_1_CENTER || this == ORDER_1_RIGHT; }
  @Override public String toString() { return title; }
}

