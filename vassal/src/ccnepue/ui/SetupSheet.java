// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Board;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Game;
import ccnepue.engine.Piece;
import ccnepue.engine.Scenario;
import ccue.engine.Side;
import ccue.ui.SheetMap;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * Any scenario's opening position drawn as a printed set-up map (core SheetMap, v0.160.0; Mark, 30 Dec 2026: "GMT-style
 * maps ... Same applies to all other scenarios"). Neptune has no printed maps of its own, so the sheet follows GMT's
 * Ancients scenario-book style: a pale frame, white open sea, the island, coast and shoal tiles, dashed section lines,
 * each side's name on a ribbon, each ship's sticker (its picture on the fleet's colour) with its class code (LS, MS, HS,
 * SHS, TR), Leaders as stars in their fleet's colour with their names in italic, and the scenario's place names.
 */
final class SetupSheet {
  private SetupSheet() { }
  static final double R = BoardCanvas.R;

  static SheetMap.Layout layout(Game g) { return g.board.cols == 13 ? SheetMap.BOOK : SheetMap.EPIC; }

  /** The tan frame in board units: the hexes' extent and the margins. */
  static Rectangle2D frame(BoardCanvas bc) {
    double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (Hex h : bc.g().board.allHexes()) { Point2D c = bc.centre(h); x0 = Math.min(x0, c.getX()); x1 = Math.max(x1, c.getX()); y0 = Math.min(y0, c.getY()); y1 = Math.max(y1, c.getY()); }
    double hw = BoardCanvas.SQ3 / 2 * R;
    SheetMap.Layout lay = layout(bc.g()); double side = lay.frameSide, end = lay.frameEnd;
    return new Rectangle2D.Double(x0 - hw - side * R, y0 - R - end * R, x1 - x0 + 2 * hw + 2 * side * R, y1 - y0 + 2 * R + 2 * end * R);
  }

  /** The opening position as a set-up map, width pixels wide (the battlefield turned round when flip). */
  static BufferedImage render(Game g, int width, boolean flip) {
    BoardCanvas bc = BoardCanvas.previewCanvas(g, 1600, flip);
    Rectangle2D f = frame(bc);
    double scale = width / f.getWidth();
    BufferedImage im = new BufferedImage(width, (int) Math.round(f.getHeight() * scale), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    gr.setColor(layout(g).tan); gr.fillRect(0, 0, im.getWidth(), im.getHeight());
    gr.scale(scale, scale); gr.translate(-f.getX(), -f.getY());
    SheetMap.paint(gr, describe(bc, f));
    gr.dispose();
    return im;
  }

  static SheetMap.Sheet describe(BoardCanvas bc, Rectangle2D f) {
    Game gm = bc.g(); Board b = gm.board; boolean flip = bc.flipped;
    SheetMap.Sheet s = new SheetMap.Sheet(R); SheetMap.Layout lay = layout(gm); s.layout = lay; s.frame = f;
    for (Hex h : b.allHexes()) s.hexes.add(bc.centre(h));
    s.terrain = g -> terrain(bc, g);
    for (int ex : b.sectionLines()) s.sections.add(new double[] { bc.centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX(), f.getY(), f.getMaxY(), 0 });
    for (Hex h : b.allHexes()) {   // the scenario's place names, in black over the hex
      String name = b.label(h); if (name == null || name.isEmpty()) continue;
      Point2D p = bc.centre(h);
      s.labels.add(new SheetMap.Label(name, p.getX(), p.getY() + R * 0.55, 0, lay.placeCap * R, R * 0.04, SheetMap.INK, false, true));
    }
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.isLeader() || !b.onBoard(p.hex)) continue;
      boolean atTop = (p.side == Side.TOP) != flip;
      s.units.add(new SheetMap.Unit(bc.centre(p.hex), sticker(p, bc.sideColor(p.side)), p.kind.name(), SheetMap.INK, atTop));
    }
    for (Piece l : gm.pieces()) {
      if (l.gone || l.hex == null || !l.isLeader() || !b.onBoard(l.hex)) continue;
      boolean atTop = (l.side == Side.TOP) != flip;
      Color c = bc.sideColor(l.side);
      // a numbered stand-in ("Athenian Leader 3") has no name to print, as the sheets print only named Leaders
      String name = l.name == null || l.name.matches(".*\\bLeader \\d+$") ? null : I18n.piece(gm, l);
      s.leaders.add(new SheetMap.Leader(bc.centre(l.hex), gm.unitAt(l.hex) != null, atTop, c, c.darker().darker(), SheetMap.INK, name));
    }
    Scenario sc = gm.scenario;
    for (Side sd : Side.values()) {
      String name = sc.sideName.get(sd); if (name == null || name.isEmpty()) continue;
      Color fill = bc.sideColor(sd);
      boolean atTop = (sd == Side.TOP) != flip;
      double out = (lay.frameEnd - lay.ribbonOut) * R, y = atTop ? f.getY() + out : f.getMaxY() - out;
      boolean light = 0.299 * fill.getRed() + 0.587 * fill.getGreen() + 0.114 * fill.getBlue() > 160;
      s.ribbons.add(new SheetMap.Ribbon(name.toUpperCase(), f.getCenterX(), y, fill, light ? SheetMap.INK : Color.WHITE, fill.darker()));
    }
    return s;
  }

  private static final Map<String, BufferedImage> STICKERS = new HashMap<>();
  /** A ship's sticker: its picture across a 3:2 sticker in the fleet's colour (SheetMap prints every sticker the same
   *  height and as wide as its picture; a ship's own picture, twice as wide as high, would overrun the hex). */
  static synchronized BufferedImage sticker(Piece p, Color side) {
    String key = p.art + "|" + side.getRGB();
    return STICKERS.computeIfAbsent(key, k -> {
      BufferedImage art = BoardCanvas.art(p);
      int W = 150, H = 100;
      BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
      Graphics2D q = im.createGraphics();
      q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      q.setColor(side); q.fillRect(0, 0, W, H);
      if (art != null) {
        double sc = Math.min((W - 6.0) / art.getWidth(), (H - 6.0) / art.getHeight());
        int w = (int) Math.round(art.getWidth() * sc), h = (int) Math.round(art.getHeight() * sc);
        q.drawImage(art, (W - w) / 2, (H - h) / 2, w, h, null);
      }
      q.dispose();
      return im;
    });
  }

  /** The islands, coasts and shoals: the same tiles as the painted battlefield; open sea stays white, as the sheets print
   *  open ground. */
  static void terrain(BoardCanvas bc, Graphics2D g) {
    Board b = bc.g().board; Scenario sc = bc.g().scenario;
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    for (Hex h : b.allHexes()) {
      String base = BoardCanvas.tileFor(b.terrain(h));
      if (base != null) bc.tile(g, h, base, 0);
      String[] ot = sc.tiles.get(h);
      if (ot != null) bc.tile(g, h, ot[0] + ".png", Integer.parseInt(ot[1]));
    }
  }
}
