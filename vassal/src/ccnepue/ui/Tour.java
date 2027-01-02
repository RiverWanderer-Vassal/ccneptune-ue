// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Side;
import ccnepue.engine.*;
import ccnepue.engine.Board.Flank;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Board.Terrain;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.JComponent;

/**
 * The scenario browser's tours, as CCA UE's (its Tour, itself from CCN UE): the Tutorial, Objectives, Ships, Leaders and
 * Terrain, each on its own button under the battlefield. A step lights hexes on the preview and, for a ship, Leader or
 * terrain step, shows that hex's hover card beside the battlefield.
 *
 * Each step: { spec (the hexes to light), text, hex whose card is shown ("" for none), the short text beside the card,
 * card kind ("U" ship, "L" Leader, "T" terrain, "O" objectives) }.
 */
public final class Tour {
  private Tour() {}
  public static final int OBJECTIVES = 0, TUTORIAL = 1, UNITS = 2, LEADERS = 3, TERRAIN = 4;

  public static List<String[]> steps(Game g, int mode) {
    switch (mode) {
      case TUTORIAL: return tutorial(g);
      case UNITS: return units(g);
      case LEADERS: return leaders(g);
      case TERRAIN: return terrain(g);
      default: return objectives(g);
    }
  }
  static String[] step(String spec, String text) { return new String[] { spec, text, "", text, "" }; }
  static String[] objectiveStep(String spec, String text) { return new String[] { spec, text, "", text, "O" }; }
  public static boolean hasCard(String[] st) { return st.length > 4 && !st[2].isEmpty(); }

  static String battleName(Game g) {
    Scenario sc = g.scenario;
    String date = I18n.text().scenarioPart(sc, "date");
    return I18n.text().scenarioPart(sc, "name") + (date == null || date.isEmpty() ? "" : " — " + date);
  }
  static String sideLine(Game g, Side s) {
    Scenario sc = g.scenario;
    int units = 0, leaders = 0; for (Piece p : g.pieces()) if (p.side == s && !p.gone) { if (p.isLeader()) leaders++; else units++; }
    String t = I18n.t("ui.tour.side", I18n.side(g, s), units, leaders, sc.cards.getOrDefault(s, 0));
    String cmd = sc.commander.get(s);
    if (cmd != null && !cmd.isEmpty() && !cmd.equalsIgnoreCase("unknown")) t += " " + I18n.t("ui.tour.commander", cmd);
    return t;
  }

  // ------------------------------------------------------------------ objectives and special rules

  static List<String[]> objectives(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(step("", I18n.t("ui.tour.overview", battleName(g), I18n.side(g, sc.first), sc.banners)));
    Set<Hex> obj = objectiveHexes(sc);
    if (!obj.isEmpty()) l.add(objectiveStep(hexes(obj), I18n.t("ui.tour.t.objectives")));
    l.addAll(rules(g));
    return l;
  }
  static Set<Hex> objectiveHexes(Scenario sc) {
    Set<Hex> s = new LinkedHashSet<>();
    for (Scenario.Exit e : sc.exits) s.addAll(e.hexes);
    for (Scenario.CampRaid c : sc.campRaids) s.addAll(c.hexes);
    return s;
  }
  static String hexes(Collection<Hex> hs) { StringBuilder b = new StringBuilder(); for (Hex h : hs) b.append(b.length() == 0 ? "" : " ").append(h.c).append(',').append(h.r); return b.toString(); }
  static List<String[]> rules(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    if (sc.specialRules.isEmpty()) l.add(step("", I18n.t("ui.tour.noRules")));
    for (int i = 0; i < sc.specialRules.size(); i++) {
      String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
      l.add(step(GamePanel.ruleTerrain(en), I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1)))));
    }
    return l;
  }

  // ------------------------------------------------------------------ tutorial

  static List<String[]> tutorial(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(step("", I18n.t("ui.tour.overview", battleName(g), I18n.side(g, sc.first), sc.banners)));
    l.add(step("SECTIONS", I18n.t("ui.tour.t.sections") + "<br>" + sectionLegend()));
    for (Side s : new Side[] { sc.first, sc.first.other() }) l.add(step("UNITS:" + s.name(), sideLine(g, s) + (s == sc.first ? "<br>" + I18n.t("ui.tour.t.units") : "")));
    boolean anyLeader = false; for (Piece p : g.pieces()) if (p.isLeader() && !p.gone && p.hex != null) anyLeader = true;
    if (anyLeader) l.add(step("LEADERS", I18n.t("ui.tour.t.leaders")));
    Set<Hex> obj = objectiveHexes(sc);
    if (!obj.isEmpty()) l.add(objectiveStep(hexes(obj), I18n.t("ui.tour.t.objectives")));
    for (String[] r : rules(g)) if (!sc.specialRules.isEmpty()) l.add(r);
    l.add(step("", I18n.t("ui.tour.t.end", unitKeys(g).size(), terrainKinds(g).size())));
    return l;
  }
  static String sectionLegend() {
    StringBuilder sb = new StringBuilder();
    for (Flank f : Flank.values()) { Color c = sectionColour(f); sb.append(String.format("<span style='color:#%06x'>&#9632;</span>&nbsp;%s &nbsp; ", c.getRGB() & 0xffffff, I18n.t("ui.tour.section." + f.name()))); }
    return sb.toString();
  }
  static Color sectionColour(Flank f) { return f == Flank.LEFT ? new Color(60, 130, 230) : f == Flank.CENTER ? new Color(240, 190, 40) : new Color(220, 80, 70); }

  // ------------------------------------------------------------------ ships, leaders, terrain

  static String key(Piece p) { return p.side.name() + ":" + p.kind.name() + (p.special == null ? "" : ":" + p.special) + (p.transport ? ":T" : ""); }
  static List<String> unitKeys(Game g) {
    List<String> l = new ArrayList<>();
    for (Side s : new Side[] { g.scenario.first, g.scenario.first.other() }) for (Piece p : g.pieces()) if (p.side == s && !p.gone && !p.isLeader() && p.hex != null) { String k = key(p); if (!l.contains(k)) l.add(k); }
    return l;
  }
  static List<String[]> units(Game g) {
    List<String[]> l = new ArrayList<>();
    for (String k : unitKeys(g)) {
      Piece any = null, open = null; int n = 0; StringBuilder spec = new StringBuilder();
      for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null && key(p).equals(k)) {
        n++; if (any == null) any = p; spec.append(spec.length() == 0 ? "" : " ").append(p.hex.c).append(',').append(p.hex.r);
        if (open == null && g.board.terrain(p.hex) == Terrain.CLEAR && g.leaderAt(p.hex) == null) open = p;   // its card on open sea: the ship alone
      }
      Piece shown = open != null ? open : any;
      String head = I18n.t("ui.tour.unitStep", "<b>" + I18n.piece(g, any) + "</b>", n, any.startBlocks);
      l.add(new String[] { spec.toString(), head, shown.hex.c + "," + shown.hex.r, head, "U" });
    }
    if (l.isEmpty()) l.add(step("", I18n.t("ui.tour.noRules")));
    return l;
  }
  static List<String[]> leaders(Game g) {
    List<String[]> l = new ArrayList<>();
    for (Side s : new Side[] { g.scenario.first, g.scenario.first.other() }) for (Piece p : g.pieces()) {
      if (p.side != s || p.gone || !p.isLeader() || p.hex == null) continue;
      Piece u = g.unitAt(p.hex);
      String nm = I18n.piece(g, p), sd = I18n.side(g, s);
      String txt = (nm.contains(sd) ? "<b>" + nm + "</b>" : I18n.t("ui.tour.leaderStep", "<b>" + nm + "</b>", sd))
          + " " + (u != null && u.side == s ? I18n.t("ui.tour.leaderWith", I18n.piece(g, u)) : I18n.t("ui.tour.leaderAlone"));
      String h = p.hex.c + "," + p.hex.r;
      l.add(new String[] { h, txt, h, txt, "L" });
    }
    if (l.isEmpty()) l.add(step("", I18n.t("ui.tour.noLeaders")));
    return l;
  }
  /** The kinds of terrain on the battlefield (open sea left out). */
  static List<Terrain> terrainKinds(Game g) {
    List<Terrain> l = new ArrayList<>();
    for (Hex h : g.board.allHexes()) { Terrain t = g.board.terrain(h); if (t != Terrain.CLEAR && !l.contains(t)) l.add(t); }
    l.sort(Comparator.comparingInt(Enum::ordinal));
    return l;
  }
  static List<String[]> terrain(Game g) {
    List<String[]> l = new ArrayList<>();
    for (Terrain t : terrainKinds(g)) {
      Hex first = null, empty = null; int n = 0; StringBuilder spec = new StringBuilder();
      for (Hex h : g.board.allHexes()) if (g.board.terrain(h) == t) {
        n++; if (first == null) first = h; if (empty == null && g.unitAt(h) == null && g.leaderAt(h) == null) empty = h;
        spec.append(spec.length() == 0 ? "" : " ").append(h.c).append(',').append(h.r);
      }
      Hex show = empty != null ? empty : first;
      String head = "<b>" + TerrainNames.title(g, first, t) + "</b>: " + I18n.t("ui.tour.terrainStep", n);
      l.add(new String[] { spec.toString(), head, show.c + "," + show.r, head, "T" });
    }
    if (l.isEmpty()) l.add(step("", I18n.t("ui.tour.noTerrain")));
    return l;
  }

  // ------------------------------------------------------------------ highlights and cards

  /** The hexes a step lights. */
  public static List<Hex> hexes(Game g, String spec) {
    List<Hex> l = new ArrayList<>();
    if (spec == null || spec.isEmpty()) return l;
    for (String tok : spec.split("\\s+")) {
      if (tok.matches("\\d+,\\d+")) { Hex h = Board.parse(tok); if (!l.contains(h)) l.add(h); }
      else if (tok.equals("SECTIONS")) l.addAll(g.board.allHexes());
      else if (tok.equals("LEADERS")) { for (Piece p : g.pieces()) if (!p.gone && p.isLeader() && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("T:")) { for (Hex h : g.board.allHexes()) if (GamePanel.terrainToken(tok, g.board.terrain(h)) && !l.contains(h)) l.add(h); }
    }
    return l;
  }
  /** Whether a step's hexes are lit (sections by section, objectives blue), not outlined. */
  public static boolean litStep(String[] st) { return st == null || "SECTIONS".equals(st[0]) || st.length > 4 && "O".equals(st[4]); }
  /** A step's colour for a hex, or null for the tour blue: sections by section, as seen from the bottom. */
  public static Color colour(Game g, String spec, Hex h, Side bottom) {
    if (!"SECTIONS".equals(spec)) return null;
    EnumSet<Flank> f = g.board.flanks(h, bottom);
    return f.isEmpty() ? null : f.size() > 1 ? new Color(150, 150, 150) : sectionColour(f.iterator().next());
  }
  /** The hover card of a step's hex (as on the battlefield) as a picture, drawn at twice its size; null for none. */
  public static BufferedImage card(Game g, String[] st) {
    if (!hasCard(st)) return null;
    Hex h = Board.parse(st[2]); String kind = st[4];
    Piece u = g.unitAt(h), ld = g.leaderAt(h);
    BufferedImage ua = null, la = null; String html;
    switch (kind) {
      case "U": if (u == null) return null; ua = BoardCanvas.art(u); html = "<html>" + MiniAid.unit(g, u) + "</html>"; break;
      case "L": if (ld == null) return null; la = BoardCanvas.art(ld); html = "<html><b>" + I18n.piece(g, ld) + "</b><br><font size=2>" + I18n.t("ui.tour.leaderCard") + "</font></html>"; break;
      default: html = "<html>" + MiniAid.terrain(g, h) + "</html>";
    }
    JComponent c = ccue.ui.Magnifier.piece(ua, la, html);
    Dimension d = c.getPreferredSize(); if (d.width <= 0 || d.height <= 0) return null;
    c.setSize(d); layout(c);
    BufferedImage im = new BufferedImage(d.width * 2, d.height * 2, BufferedImage.TYPE_INT_ARGB);
    Graphics2D gr = im.createGraphics(); gr.scale(2, 2);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    c.printAll(gr); gr.dispose();
    return im;
  }
  static void layout(java.awt.Component c) {
    c.doLayout();
    if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) layout(k);
  }
}
