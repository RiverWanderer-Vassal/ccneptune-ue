// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The player aids: this battle's notes, the CCA reference sheets, the Terrain Chart and the expansions' reference
 * cards (the GMT sheets of the v4 module). One window, a tab per sheet, fit-to-width with zoom.
 */
public final class PlayerAids {
  private PlayerAids() {}
  private static JFrame frame;

  static void add(JTabbedPane t, String title, Component c) { if (c != null) t.addTab(title, c); }
  /** One whole sheet in core's AidViewer (standards "Player aids are whole sheets", core v0.156.0): opens with the whole
   *  sheet in view, wheel zooms at the pointer, drag moves, double-click fits; read from the art, held softly. */
  static Component page(String img) {
    Dimension size = sizeOf(img); if (size == null) return null;
    return new ccue.ui.AidViewer(size, () -> { try (java.io.InputStream in = Art.stream(img)) { return in == null ? null : javax.imageio.ImageIO.read(in); } catch (Exception e) { return null; } }, I18n::t);
  }
  /** A sheet's size without decoding it. */
  public static Dimension sizeOf(String img) {
    try (java.io.InputStream in = Art.stream(img); javax.imageio.stream.ImageInputStream iis = in == null ? null : javax.imageio.ImageIO.createImageInputStream(in)) {
      if (iis == null) return null;
      java.util.Iterator<javax.imageio.ImageReader> rs = javax.imageio.ImageIO.getImageReaders(iis); if (!rs.hasNext()) return null;
      javax.imageio.ImageReader r = rs.next(); try { r.setInput(iis); return new Dimension(r.getWidth(0), r.getHeight(0)); } finally { r.dispose(); }
    } catch (Exception e) { return null; }
  }

  /** The game whose Battle Notes head the aids (set by the host). */
  public static java.util.function.Supplier<ccnepue.engine.Game> game = () -> null;
  private static Object shownFor;
  /** F1: the aids opened, or closed when they are in front (core standards, "Function keys work wherever the focus is"). */
  public static void toggle(Component near) {
    if (frame != null && frame.isDisplayable() && frame.isVisible() && frame.isActive()) { frame.setVisible(false); return; }
    show(near);
  }
  /** Esc in the game: the aids closed when they are open, else opened (Mark, 22 Nov 2026). */
  public static void escape(Component near) {
    if (frame != null && frame.isDisplayable() && frame.isVisible()) { frame.setVisible(false); return; }
    show(near);
  }
  public static void show(Component near) {
    ccnepue.engine.Game cur = game.get(); Object key = cur == null ? "" : cur.scenario;
    if (frame != null && frame.isDisplayable() && shownFor == key) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }   // already open: bring it forward
    shownFor = key;
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("ui.aids.title"));
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    if (cur != null) { JScrollPane sp = new JScrollPane(BattleNotes.pane(cur.scenario, cur)); sp.getVerticalScrollBar().setUnitIncrement(20); tabs.addTab(I18n.t("ui.panel.battleNotes"), sp); }
    add(tabs, I18n.t("ui.aids.naval"), page("Naval Chart.png"));   // Mark McGilchrist's Naval Unit Chart, rendered sharp (29 Dec 2026)
    add(tabs, I18n.t("ui.aids.crew"), page("Crew chart.png"));      // and his Crew & Weapons sheet
    if (cur != null) tabs.addTab(I18n.t("ui.aids.tabStats"), new GameStats(game));   // the game's figures, live (as CCA and CCN UE)
    if (tabs.getTabCount() == 0) tabs.addTab(I18n.t("ui.aids.tab"), new JLabel(I18n.t("ui.aids.missing"), SwingConstants.CENTER));
    frame.add(tabs);
    Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(1000, sc.width - 80), Math.min(1000, sc.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
    frame.setVisible(true);
  }
}
