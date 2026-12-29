// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Board;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Game;
import ccnepue.engine.Piece;
import ccnepue.engine.Types.Kind;
import ccue.engine.Side;

import java.awt.Color;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;

/**
 * The scenario browser's Game pieces list (core PiecesList, v0.157.0, as CCN UE's): for each side a heading with its
 * ships and Leaders, then one row of ships, each class's block with its count, and the side's Leaders (named on hover);
 * then the terrain tiles (islands, shoals) with their counts. Counted from the scenario itself, so it always matches the
 * map. The list can be saved as a text file.
 */
final class ScenarioPieces extends ccue.ui.PiecesList {
  // Neptune's ship art is about 100 pixels long (CCN's blocks 122 high): drawn at this one scale, each class keeps its size
  static { BLOCK = 0.62; }
  Game shown;
  void show(Game g) { shown = g; groups.clear(); if (g != null) build(g); revalidate(); repaint(); }

  void build(Game g) {
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Map<Kind, Integer> by = new LinkedHashMap<>(); Map<Kind, Piece> sample = new LinkedHashMap<>(); List<Piece> leaders = new ArrayList<>();
      int ships = 0;
      for (Piece p : g.pieces()) {
        if (p.side != sd || p.gone || p.hex == null || !g.board.onBoard(p.hex)) continue;
        if (p.isLeader()) { leaders.add(p); continue; }
        ships++; by.merge(p.kind, 1, Integer::sum); sample.putIfAbsent(p.kind, p);
      }
      Color c = sd == Side.TOP ? new Color(0x7a3b1d) : new Color(0x1d4f7a);
      String side = I18n.side(g, sd);
      groups.add(new Group(side + " — " + I18n.t("ui.pieces.units", ships) + (leaders.isEmpty() ? "" : " · " + I18n.t("ui.pieces.leaders", leaders.size())), c, true));
      Group gr = new Group("", c, false); groups.add(gr);
      List<Map.Entry<Kind, Integer>> l = new ArrayList<>(by.entrySet());
      l.sort((a, b) -> a.getKey().ordinal() - b.getKey().ordinal());
      for (Map.Entry<Kind, Integer> t : l) {
        String name = I18n.kind(t.getKey());
        gr.entries.add(new Entry(BoardCanvas.art(sample.get(t.getKey())), null, t.getValue(), I18n.t("ui.pieces.count", t.getValue(), name)).asBlock().named(name));
      }
      if (!leaders.isEmpty()) {
        List<String> names = new ArrayList<>(); for (Piece x : leaders) names.add(I18n.piece(g, x));
        Entry e = new Entry(BoardCanvas.art(leaders.get(0)), null, leaders.size(), "<b>" + I18n.t("ui.pieces.leadersOf", side, leaders.size()) + "</b><br>" + String.join("<br>", names)).asBlock().named(I18n.t("ui.pieces.leader"));
        e.names = names; gr.entries.add(e);
      }
    }
    Map<Board.Terrain, Integer> tiles = new LinkedHashMap<>();
    for (Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if (BoardCanvas.tileFor(t) != null) tiles.merge(t, 1, Integer::sum); }
    int n = 0; for (int v : tiles.values()) n += v;
    if (n > 0) {
      groups.add(new Group(I18n.t("ui.pieces.terrain", n), INK, true));
      Group tg = new Group("", INK, false); groups.add(tg);
      for (Map.Entry<Board.Terrain, Integer> t : tiles.entrySet()) {
        String name = I18n.t("terrain." + t.getKey().name());
        BufferedImage im = Art.get(BoardCanvas.tileFor(t.getKey()));
        tg.entries.add(new Entry(im, null, t.getValue(), I18n.t("ui.pieces.count", t.getValue(), name)).asTile().named(name));
      }
    }
  }

  /** The list as plain text, for saving. */
  String text(Game g) {
    List<String> head = new ArrayList<>();
    head.add(I18n.t("ui.pieces.textTitle")); head.add(g.scenario.code + " " + g.scenario.name);
    return text(head, (row, k) -> I18n.t("ui.pieces.leaders", k));
  }
  static void save(Component parent, ScenarioPieces list) {
    Game g = list.shown; if (g == null) return;
    java.io.File f = ccue.ui.FilePicker.save(parent, I18n.t("ui.pieces.saveTitle"), null,
      (g.scenario.code + " " + g.scenario.name).replaceAll("[\\\\/:*?\"<>|]", "").trim() + " - " + I18n.t("ui.pieces.fileName") + ".txt");
    if (f == null) return;
    if (!f.getName().contains(".")) f = new java.io.File(f.getParentFile(), f.getName() + ".txt");
    try { java.nio.file.Files.write(f.toPath(), list.text(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    catch (Exception ex) { JOptionPane.showMessageDialog(parent, I18n.t("ui.pieces.saveFailed", ex.getMessage()), I18n.t("ui.pieces.saveTitle"), JOptionPane.WARNING_MESSAGE); }
  }
}
