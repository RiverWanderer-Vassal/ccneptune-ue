// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Side;
import ccnepue.engine.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * The Manual level (core OffBoardPalette, v0.131.0, as CCN UE): the ships and Leaders off the battlefield, as a palette:
 * each is dragged onto a hex to bring it back (OVERRIDE|BACK). Only pieces of a side in Manual that this player holds.
 */
final class OffBoardWindow {
  static final String FLAVOR = "ccnepue-recall:";
  private static ccue.ui.OffBoardPalette win;
  private static GamePanel panel;

  static boolean isOpen() { return win != null && win.isOpen(); }
  static void toggle(GamePanel p) {
    if (isOpen()) { win.close(); win = null; return; }
    panel = p;
    win = new ccue.ui.OffBoardPalette(new ccue.ui.OffBoardPalette.Host() {
      @Override public String title() { return I18n.t("ui.rulesOff.offBoard"); }
      @Override public String how() { return I18n.t("ui.rulesOff.offBoardHow"); }
      @Override public String none() { return I18n.t("ui.rulesOff.offBoardNone"); }
      @Override public String flavor() { return FLAVOR; }
      @Override public List<ccue.ui.OffBoardPalette.Group> groups() { return OffBoardWindow.groups(); }
    });
    win.toggle(p);
  }
  /** Brought up to date (each refresh of the panel); closed when the rules are back on. */
  static void refresh(GamePanel p) {
    if (!isOpen()) return;
    Game g = p.c.game();
    if (g == null || !g.anyManual()) { win.close(); win = null; return; }
    win.refresh();
  }
  /** Only pieces that have left the battlefield, by side. */
  static List<ccue.ui.OffBoardPalette.Group> groups() {
    List<ccue.ui.OffBoardPalette.Group> out = new ArrayList<>();
    Game g = panel.c.game(); if (g == null) return out;
    for (Side s : Side.values()) {
      if (!panel.c.canCorrect(s)) continue;
      List<ccue.ui.OffBoardPalette.Entry> gone = new ArrayList<>();
      for (Piece p : g.pieces()) if (p.gone && p.side == s) {
        BufferedImage im = BoardCanvas.art(p);
        String code = p.isLeader() ? "LDR" : p.kind.name();
        gone.add(new ccue.ui.OffBoardPalette.Entry(p.id, im, code, I18n.piece(g, p) + "<br>" + I18n.t("ui.rulesOff.dragOn"), false));
      }
      if (!gone.isEmpty()) out.add(new ccue.ui.OffBoardPalette.Group(I18n.side(g, s), panel.board.sideColor(s).brighter(), gone));
    }
    return out;
  }
}
