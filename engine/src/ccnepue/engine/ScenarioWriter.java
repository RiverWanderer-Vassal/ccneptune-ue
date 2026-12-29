// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Save scenario (core standards, "Save scenario and New scenario"; as CCA UE): the battle as it stands, before the first
 * Command card, written back as scenario text that the scenario browser reads like any other. Every line of the scenario
 * played is kept (terrain, sides, rules, exits) except its unit: and leader: lines, which are written again from the
 * ships and Leaders: where each now stands, its strength, and the crew and equipment it set up with. The header names
 * the new scenario and its designer; it is never official. No players, seats or game options are saved.
 */
public final class ScenarioWriter {
  private ScenarioWriter() { }

  /** The collection the browser lists saved scenarios under. */
  public static final String COLLECTION = "My scenarios";

  /** Is this one of the player's own (saved) scenarios? */
  public static boolean saved(Scenario s) { return s != null && !s.official && COLLECTION.equals(s.collection); }

  /** Keys written again from the game: the header the player names, and the pieces. */
  private static boolean replaced(String key) {
    switch (key) {
      case "code": case "name": case "designer": case "official": case "collection": case "campaign": case "unit": case "leader": return true;
      default: return false;
    }
  }
  private static String key(String line) { int k = line.indexOf(':'); return k < 0 ? "" : line.substring(0, k).trim().toLowerCase(Locale.ROOT); }

  /** The scenario text: header (code, collection "My scenarios", name, designer, not official), then the scenario's own
   *  lines (pieces left out), then a unit: line for each ship on the battlefield or in reserve and a leader: line for
   *  each Leader. */
  public static String write(Game g, String code, String name, String designer) {
    Scenario s = g.scenario;
    StringBuilder b = new StringBuilder();
    b.append("code: ").append(clean(code)).append('\n');
    b.append("collection: ").append(COLLECTION).append('\n');
    b.append("name: ").append(clean(name)).append('\n');
    if (designer != null && !designer.trim().isEmpty()) b.append("designer: ").append(clean(designer)).append('\n');
    b.append("official: no\n");
    b.append("# Saved from ").append(clean(s.name)).append(s.code.isEmpty() ? "" : " (" + s.code + ")").append('\n');
    for (String raw : s.source.split("\n")) {
      String line = raw.trim();
      if (!line.isEmpty() && !line.startsWith("#") && replaced(key(line))) continue;
      b.append(raw.replaceAll("\\s+$", "")).append('\n');
    }
    for (String l : pieceLines(g)) b.append(l).append('\n');
    return b.toString();
  }

  /** unit: and leader: lines for the pieces as they stand (an eliminated piece is left out). */
  public static List<String> pieceLines(Game g) {
    List<String> units = new ArrayList<>(), leaders = new ArrayList<>();
    for (Piece p : g.pieces) {
      if (p.gone) continue;
      if (p.hex == null && p.reserve == null) continue;   // off the battlefield with no way back on
      String where = p.hex != null ? p.hex.toString() : "off";
      List<String> w = new ArrayList<>();
      if (p.isLeader()) {
        w.add("leader:"); w.add(p.side.name()); w.add(p.name.replace(' ', '_')); w.add(where);
        if (p.art != null && !p.art.isEmpty()) w.add("art=" + p.art);
        if (Scenario.PLACE.equals(p.reserve)) { if (p.hex == null) w.add("place"); }
        else if (p.reserve != null) w.add("reserve=" + p.reserve);
        if (p.army != null) w.add("army=" + p.army);
        if (p.confine != null) w.add("confine=" + hexes(p.confine));
        leaders.add(String.join(" ", w));
        continue;
      }
      w.add("unit:"); w.add(p.side.name()); w.add(p.kind.name()); w.add(where);
      if (p.art != null && !p.art.isEmpty()) w.add("art=" + p.art);
      if (p.blocks != p.kind.blocks) w.add("blocks=" + p.blocks);
      if (p.special != null) w.add("special=" + p.special.replace(' ', '_'));
      if (p.noRanged) w.add("nr");
      if (p.bow) w.add("bow");
      if (p.elite) w.add("el");
      if (p.novice) w.add("nv");
      if (p.marines) w.add("marines");
      if (p.corvus) w.add("corvus");
      if (p.fire) w.add("fire");
      if (p.transport) w.add("transport");
      if (p.sails != null) w.add(p.sails ? "sails" : "masts");
      if (p.reserve != null && !Scenario.PLACE.equals(p.reserve)) w.add("reserve=" + p.reserve);
      if (p.army != null) w.add("army=" + p.army);
      if (p.fixed) w.add("fixed");
      if (p.confine != null) w.add("confine=" + hexes(p.confine));
      units.add(String.join(" ", w));
    }
    units.addAll(leaders);
    return units;
  }
  private static String hexes(java.util.Set<Board.Hex> hs) {
    List<String> l = new ArrayList<>(); for (Board.Hex h : hs) l.add(h.toString()); java.util.Collections.sort(l); return String.join("/", l);
  }

  /** A scenario code for a saved scenario: "U" and the date and time, unique enough for one player's folder. */
  public static String newCode(java.time.LocalDateTime t) {
    return String.format(Locale.ROOT, "U%04d%02d%02d%02d%02d%02d", t.getYear(), t.getMonthValue(), t.getDayOfMonth(), t.getHour(), t.getMinute(), t.getSecond());
  }
  private static String clean(String x) { return x == null ? "" : x.replace('\n', ' ').replace('\r', ' ').trim(); }
}
