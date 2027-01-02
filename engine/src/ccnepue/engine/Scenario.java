// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;

import ccnepue.engine.Board.*;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * A scenario in a small line-based text format (converted from the v4.3.34 module's set-ups), e.g.
 * <pre>
 * code: 001
 * collection: Core Game
 * name: Akragas
 * date: 406 BC
 * board: 13 11
 * side: TOP Carthaginian cards=5 commander=Himilco colour=brown art=car
 * side: BOTTOM Syracusan cards=6 first commander=Daphnaeus colour=gray art=rom
 * banners: 5
 * terrain: HILL 3,4 5,4
 * river: 4,5 river 2
 * rampart: 6,8 NE NW
 * unit: TOP HI 4,2 art=car_inf_hv blocks=3 special=Sacred_Band
 * leader: TOP Himilco 5,2 art=car_leader
 * rule: The rivers are impassable.
 * </pre>
 * Rules that change play are separate keys (option:, objective:) so the text of the published rule stays as printed.
 */
public final class Scenario {
  public String name = "", date = "", code = "", collection = "Other", campaign = "", designer = "";
  public boolean official = true;
  public int cols = 13, rows = 11, banners = 5;
  public final EnumMap<Side, String> sideName = new EnumMap<>(Side.class);
  public final EnumMap<Side, Integer> cards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> commander = new EnumMap<>(Side.class);
  /** Block colour per side (gray, brown, blue, tan, purple, green, red, orange) and the army's art prefix. */
  public final EnumMap<Side, String> colour = new EnumMap<>(Side.class), art = new EnumMap<>(Side.class);
  public Side first = Side.TOP;
  /** Wind (Crew & Weapons): the direction it blows towards (E, NE, NW, W, SW, SE) and its force; null: no wind set. */
  public String windDir; public Wind wind = Wind.STEADY;
  public enum Wind { BECALMED, LIGHT, STEADY, HEAVY, GALE }
  public final Map<Hex, Terrain> terrain = new LinkedHashMap<>();
  public final Map<Hex, String> labels = new LinkedHashMap<>();
  /** River and coast tiles as drawn: hex -> {image, rotation}. */
  public final Map<Hex, String[]> riverTiles = new LinkedHashMap<>();
  /** Other tiles as drawn (city walls and gates, ramparts): hex -> {image, rotation k = k x 60 degrees clockwise}. */
  public final Map<Hex, String[]> tiles = new LinkedHashMap<>();
  /** Ramparts: hex -> forward-facing hexsides (screen directions E, NE, NW, W, SW, SE). */
  public final Map<Hex, List<String>> ramparts = new LinkedHashMap<>();
  public static final class UnitDef { public Side side; public Kind kind; public Hex hex; public String art = "", special, reserve, army; public int blocks; public boolean noRanged, bow, fixed; public Set<Hex> confine;
    /** Neptune crew and equipment flags: el nv marines corvus fire transport masts sails (spec section 4). */
    public boolean elite, novice, marines, corvus, fire, transport; public Boolean sails; }
  public static final class LeaderDef { public Side side; public String name, art = "", reserve, army; public Hex hex; public Set<Hex> confine; }
  /** Scenario rules: impassable hexes; hand growth (draw 2 a turn up to N cards); extra cards at a banner count;
   *  the leader whose loss loses the battle; exits for banners; captures for banners; reserves entering by a card. */
  public final Set<Hex> impassable = new LinkedHashSet<>();
  public final EnumMap<Side, Integer> handGrow = new EnumMap<>(Side.class);
  public final EnumMap<Side, int[]> bannerCards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> loseWith = new EnumMap<>(Side.class);
  /** Exit for banners over the enemy baseline in the sections named, or from the hexes named (hexes=a/b: 311's valley);
   *  "foot" or "mounted" limits it to those units; "leaders": a lone leader exiting counts too (317). */
  public static final class Exit { public Side side; public Set<Flank> flanks = EnumSet.noneOf(Flank.class); public final Set<Hex> hexes = new LinkedHashSet<>(); public int banners = 1; public boolean footOnly, mountedOnly, leaders, own, fullOnly;
    /** Neptune (Actium): only ships carrying a leader, one banner per leader; the ship must start its move on the edge. */
    public boolean flagships, start; }
  public final List<Exit> exits = new ArrayList<>();
  public static final class Capture { public Side side; public Terrain terrain; public int banners = 1; }
  public final List<Capture> captures = new ArrayList<>();
  /** A reserve called in by one of its cards: on the enemy baseline (default), or "own" baseline, or "forest": on or next
   *  to a vacant forest hex (609); "section=": only in those sections (an Inspired card still names its own); "stay": set on the
   *  baseline and moves no further that turn (it may battle); "banners=+n": its side then needs n more banners (410). */
  public static final class Reserve { public String group; public Side side; public int afterTurns = 1, extraBanners; public boolean own, stay, forest; public final Set<Flank> sections = EnumSet.noneOf(Flank.class); public final Set<Hex> hexes = new LinkedHashSet<>(); public String follows; public Set<Card> cards = EnumSet.noneOf(Card.class); }
  public final List<Reserve> reserves = new ArrayList<>();
  /** Camp raids: a unit of the side on a camp hex at the start of its turn removes the camp; every "per" camps removed
   *  gain a Victory Banner (that cannot be lost). */
  /** Camp raid: a unit of the side on a camp hex at the start of its turn removes it; a banner for every "per" camps
   *  removed ("banners" each time); "min": only when at least that many are occupied together (then all of them);
   *  "hexes": the enemy camp hexes (default every camp hex; a rampart hex may count as a camp, 215). */
  public static final class CampRaid { public Side side; public int per = 1, banners = 1, min = 1, from = 1; public final Set<Hex> hexes = new LinkedHashSet<>(); }
  /** Held objectives (hold: side terrain|hexes=… [max=n]): a banner for each such hex a unit of the side occupies, for as
   *  long as it stays (moved off or eliminated, it no longer counts); at most max together. */
  public static final class Hold { public Side side; public Terrain terrain; public final Set<Hex> hexes = new LinkedHashSet<>(); public int max = 99; public boolean more; }
  public final List<Hold> holds = new ArrayList<>();
  public final List<CampRaid> campRaids = new ArrayList<>();
  public Reserve reserve(String group) { for (Reserve r : reserves) if (r.group.equals(group)) return r; return null; }
  public final List<UnitDef> units = new ArrayList<>();
  public final List<LeaderDef> leaders = new ArrayList<>();
  /** Scenario rule switches, e.g. MARIAN_LEGIONS:BOTTOM, SACRED_BAND, FORDABLE_RIVERS. */
  public final Set<String> options = new TreeSet<>();
  public final List<String> specialRules = new ArrayList<>();
  /** What still needs encoding by hand before the scenario plays as published (TODO lines, odd set-ups). */
  public final List<String> problems = new ArrayList<>();
  /** The scenario plays as published: no TODO left in its conversion, a set-up the rules engine accepts. */
  public boolean ready() { return problems.isEmpty(); }
  public final String source;

  private Scenario(String src) { source = src; }

  public static Scenario parse(String text) {
    Scenario s = new Scenario(text);
    for (String raw : text.split("\n")) {
      String line = raw.trim();
      if (line.startsWith("# TODO")) { s.problems.add(line.substring(7).trim()); continue; }
      if (line.isEmpty() || line.startsWith("#")) continue;
      int k = line.indexOf(':');
      if (k < 0) throw new IllegalArgumentException("Bad scenario line: " + line);
      String key = line.substring(0, k).trim().toLowerCase(Locale.ROOT), val = line.substring(k + 1).trim();
      String[] w = val.split("\\s+");
      switch (key) {
        case "name": s.name = val; break;
        case "date": s.date = val; break;
        case "code": s.code = val; break;
        case "collection": s.collection = val; break;
        case "campaign": s.campaign = val; break;
        case "designer": s.designer = val; break;
        case "official": s.official = !val.equalsIgnoreCase("no"); break;
        case "board": s.cols = Integer.parseInt(w[0]); s.rows = Integer.parseInt(w[1]); break;
        case "banners": { java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)").matcher(w[0]); if (m.find()) s.banners = Integer.parseInt(m.group(1)); else { s.banners = 6; s.problems.add("banners: " + val); } break; }
        case "side": {
          Side sd = Side.valueOf(w[0]);
          s.sideName.put(sd, w[1].replace('_', ' '));
          for (int i = 2; i < w.length; i++) {
            if (w[i].startsWith("cards=")) s.cards.put(sd, Integer.parseInt(w[i].substring(6)));
            else if (w[i].equals("first")) s.first = sd;
            else if (w[i].startsWith("commander=")) s.commander.put(sd, w[i].substring(10).replace('_', ' '));
            else if (w[i].startsWith("colour=")) s.colour.put(sd, w[i].substring(7));
            else if (w[i].startsWith("art=")) s.art.put(sd, w[i].substring(4));
          }
          break;
        }
        case "terrain": {
          Terrain t = Terrain.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) s.terrain.put(Board.parse(w[i]), t);
          break;
        }
        case "river": s.riverTiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "tile": s.tiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "rampart": s.ramparts.put(Board.parse(w[0]), new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break;
        case "label": { int sp = val.indexOf(' '); s.labels.put(Board.parse(val.substring(0, sp)), val.substring(sp + 1).trim()); break; }
        case "unit": {
          UnitDef u = new UnitDef(); u.side = Side.valueOf(w[0]); u.kind = Kind.valueOf(w[1]); u.hex = w[2].equals("off") ? null : Board.parse(w[2]); u.blocks = u.kind.blocks;
          for (int i = 3; i < w.length; i++) {
            if (w[i].startsWith("art=")) u.art = w[i].substring(4);
            else if (w[i].startsWith("blocks=")) u.blocks = Integer.parseInt(w[i].substring(7));
            else if (w[i].startsWith("special=")) u.special = w[i].substring(8).replace('_', ' ');
            else if (w[i].equals("nr")) u.noRanged = true;
            else if (w[i].equals("bow")) u.bow = true;
            else if (w[i].startsWith("reserve=")) u.reserve = w[i].substring(8);
            else if (w[i].startsWith("army=")) u.army = w[i].substring(5);
            else if (w[i].equals("fixed")) u.fixed = true;
            else if (w[i].equals("el")) u.elite = true;
            else if (w[i].equals("nv")) u.novice = true;
            else if (w[i].equals("marines")) u.marines = true;
            else if (w[i].equals("corvus")) u.corvus = true;
            else if (w[i].equals("fire")) u.fire = true;
            else if (w[i].equals("transport")) u.transport = true;
            else if (w[i].equals("masts")) u.sails = false;
            else if (w[i].equals("sails")) u.sails = true;
            else if (w[i].startsWith("confine=")) { u.confine = new HashSet<>(); for (String x : w[i].substring(8).split("/")) u.confine.add(Board.parse(x)); }
          }
          s.units.add(u);
          break;
        }
        case "leader": {
          LeaderDef l = new LeaderDef(); l.side = Side.valueOf(w[0]); l.name = w[1].replace('_', ' '); l.hex = w[2].equals("off") ? null : Board.parse(w[2]);
          for (int i = 3; i < w.length; i++) { if (w[i].startsWith("art=")) l.art = w[i].substring(4); else if (w[i].startsWith("reserve=")) l.reserve = w[i].substring(8); else if (w[i].equals("place")) l.reserve = PLACE; else if (w[i].startsWith("army=")) l.army = w[i].substring(5); else if (w[i].startsWith("confine=")) { l.confine = new HashSet<>(); for (String x : w[i].substring(8).split("/")) l.confine.add(Board.parse(x)); } }
          s.leaders.add(l);
          break;
        }
        case "option": s.options.addAll(Arrays.asList(w)); break;
        case "wind": s.windDir = w[0]; if (w.length > 1) s.wind = Wind.valueOf(w[1].toUpperCase(Locale.ROOT)); break;
        case "optional": s.optionals.addAll(Arrays.asList(w)); break;
        case "placeleaders": for (String x : w) s.placeLeaders.add(Side.valueOf(x)); break;
        case "champions": s.champions = Integer.parseInt(w[0]); for (int i = 1; i < w.length; i++) if (w[i].startsWith("tie=")) s.championsTie = Side.valueOf(w[i].substring(4)); break;
        case "impassable": for (String x : w) s.impassable.add(Board.parse(x)); break;
        case "nomounted": for (String x : w) s.noMounted.add(Board.parse(x)); break;
        case "scalable": for (String x : w) s.scalable.add(Board.parse(x)); break;
        case "hillalso": for (String x : w) s.hillAlso.add(Board.parse(x)); break;
        case "handgrow": s.handGrow.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "bannercards": s.bannerCards.put(Side.valueOf(w[0]), new int[] { Integer.parseInt(w[1]), Integer.parseInt(w[2]) }); break;
        case "losewith": s.loseWith.put(Side.valueOf(w[0]), val.substring(val.indexOf(' ') + 1).replace('_', ' ')); break;
        case "exit": { Exit x = new Exit(); x.side = Side.valueOf(w[0]); for (int i = 1; i < w.length; i++) { if (w[i].startsWith("banners=")) x.banners = Integer.parseInt(w[i].substring(8)); else if (w[i].equals("foot")) x.footOnly = true; else if (w[i].equals("mounted")) x.mountedOnly = true; else if (w[i].equals("leaders")) x.leaders = true; else if (w[i].equals("own")) x.own = true; else if (w[i].equals("full")) x.fullOnly = true; else if (w[i].equals("flagships")) x.flagships = true; else if (w[i].equals("start")) x.start = true; else if (w[i].startsWith("hexes=")) { for (String h : w[i].substring(6).split("/")) x.hexes.add(Board.parse(h)); } else for (String f : w[i].split(",")) x.flanks.add(Flank.valueOf(f)); } s.exits.add(x); break; }
        case "hold": {
          Hold h = new Hold(); h.side = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("max=")) h.max = Integer.parseInt(w[i].substring(4));
            else if (w[i].equals("more")) h.more = true;   // one banner while the side has more units there than the enemy (309's hillock)
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("/")) h.hexes.add(Board.parse(x));
            else h.terrain = Terrain.valueOf(w[i]);
          }
          s.holds.add(h); break;
        }
        case "capture": { Capture c = new Capture(); c.side = Side.valueOf(w[0]); c.terrain = Terrain.valueOf(w[1]); if (w.length > 2) c.banners = Integer.parseInt(w[2]); s.captures.add(c); break; }
        case "reserve": { Reserve r = new Reserve(); r.group = w[0]; r.side = Side.valueOf(w[1]); for (int i = 2; i < w.length; i++) { if (w[i].startsWith("after=")) r.afterTurns = Integer.parseInt(w[i].substring(6)); else if (w[i].equals("own")) r.own = true; else if (w[i].equals("stay")) r.stay = true; else if (w[i].startsWith("section=")) { for (String f : w[i].substring(8).split(",")) r.sections.add(Flank.valueOf(f)); } else if (w[i].equals("forest")) r.forest = true; else if (w[i].startsWith("hexes=")) { for (String x : w[i].substring(6).split("/")) r.hexes.add(Board.parse(x)); } else if (w[i].startsWith("follows=")) r.follows = w[i].substring(8); else if (w[i].startsWith("banners=+")) r.extraBanners = Integer.parseInt(w[i].substring(9)); else for (String c : w[i].split(",")) r.cards.add(Card.valueOf(c)); } s.reserves.add(r); break; }
        case "campraid": {
          CampRaid c = new CampRaid(); c.side = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("per=")) c.per = Integer.parseInt(w[i].substring(4));
            else if (w[i].startsWith("banners=")) c.banners = Integer.parseInt(w[i].substring(8));
            else if (w[i].startsWith("min=")) c.min = Integer.parseInt(w[i].substring(4));
            else if (w[i].startsWith("from=")) c.from = Integer.parseInt(w[i].substring(5));   // 308: no banner for the first camp
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("/")) c.hexes.add(Board.parse(x));
          }
          s.campRaids.add(c); break;
        }
        case "rule": s.specialRules.add(val); break;
        default: break;   // unknown keys are kept in the source only (forward compatible)
      }
    }
    for (Side sd : Side.values()) { s.cards.putIfAbsent(sd, 5); s.sideName.putIfAbsent(sd, sd.name()); }
    Set<Hex> seen = new HashSet<>();
    for (UnitDef u : s.units) {
      if (u.hex == null) { if (u.reserve == null || s.reserve(u.reserve) == null) s.problems.add("unit off the battlefield without a reserve rule"); continue; }
      Terrain t = s.terrain.get(u.hex);
      if (t != null && t.impassable()) s.problems.add("unit on " + t + " at " + u.hex);
      if (!seen.add(u.hex)) s.problems.add("two units at " + u.hex);
    }
    return s;
  }

  public Board buildBoard() {
    Board b = new Board(cols, rows);
    boolean ford = option("FORDABLE_RIVERS");   // "The river is fordable": every river hex is a fordable river hex
    for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) b.setTerrain(e.getKey(), ford && e.getValue() == Terrain.RIVER ? Terrain.FORDABLE_RIVER : e.getValue());
    if (option("IMPASSABLE_HILLS")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.HILL) b.block(e.getKey());   // "The hill hexes are impassable"
    for (Map.Entry<Hex, String> e : labels.entrySet()) b.setLabel(e.getKey(), e.getValue());
    for (Hex h : impassable) b.block(h);
    for (Map.Entry<Hex, List<String>> e : ramparts.entrySet()) for (String d : e.getValue()) { Hex n = Board.step(e.getKey(), d); if (n != null) b.addRampart(e.getKey(), n); }
    return b;
  }
  public boolean option(String o) { return options.contains(o); }
  /** Reserve group of leaders placed by their side before the first turn. */
  public static final String PLACE = "PLACE";
  /** Rule keys of the scenario's optional rules ("optional:" lines), in force only when the players choose them. */
  public final List<String> optionals = new ArrayList<>();
  /** Sides that place their off-board leaders ("leader: ... off ... place") before the first turn, in this order, after
   *  seeing their Command cards (117 Asculum). */
  public final List<Side> placeLeaders = new ArrayList<>();
  /** Hexes impassable to mounted units only (C3i11's watchtower). */
  public final Set<Hex> noMounted = new HashSet<>();
  /** Scalable City Wall hexes (terrain rules, commandsandcolors.net; 308, 309, 603): the wall rules replace rampart sides. */
  public final Set<Hex> scalable = new HashSet<>();
  /** Hexes that count as hills for battle besides their own terrain (308: the Gallic camps). */
  public final Set<Hex> hillAlso = new HashSet<>();
  /** Battle of Champions (602 Thyreatis): champion blocks a side, and who moves first on a tie; 0 when none. */
  public int champions; public Side championsTie = Side.BOTTOM;
}
