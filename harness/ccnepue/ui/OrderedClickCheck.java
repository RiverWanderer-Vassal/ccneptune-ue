// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Clicks mean the piece drawn on top, and a click on an ordered ship takes its order back, visibly (core v0.251.0/.1,
 * "pieceHit.core" and "orderedClick.core"; Mark, 2 Jan 2027, all games). On xvfb, with a real GamePanel and battlefield:
 *  1. In every view, at normal zoom and zoomed in twice (Labels, One block flat and tilted, Blocks flat and tilted, Figures flat and tilted where there is
 *     figure art), at an ordering step: every ship and admiral drawn shows at least 15% of itself and 9 square mm at
 *     this zoom; a press at the middle of what shows means that piece; and that press orders it as the rules allow
 *     (ordered where the card offers it, nothing changed otherwise).
 *  2. In many random games, at an ordering step with orders left: a click on an ordered ship dims its outline at once
 *     and, after the double-click time, takes its order back ("Order taken back from ..."); ordering does not end; a
 *     double-click instead drops the take-back. Right-click offers "Take back the order of ...".
 *   xvfb-run java -cp build/harness:$V/* ccnepue.ui.OrderedClickCheck [scenarios dir]
 */
public final class OrderedClickCheck {
  static int fails, oks, tried, pressed;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }
  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccnepue/scenarios");
    List<Path> files = new ArrayList<>(); try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "N*.txt")) { for (Path p : ds) files.add(p); }
    Collections.sort(files);
    { Path art = Paths.get(System.getProperty("ccnepue.art", "art")); if (Files.isDirectory(art)) Art.setLoader(n -> { try { return Files.newInputStream(art.resolve(n)); } catch (java.io.IOException e) { return null; } }); }   // the module's pictures, where the art folder is here
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    Object[][] views = {
      { "Labels", ccue.ui.PieceLook.Style.LABELS, false, false }, { "One block", ccue.ui.PieceLook.Style.COUNTERS, false, false },
      { "One block, tilted", ccue.ui.PieceLook.Style.COUNTERS, true, false }, { "Blocks", ccue.ui.PieceLook.Style.BLOCKS, false, false },
      { "Blocks, tilted", ccue.ui.PieceLook.Style.BLOCKS, true, false }, { "Figures", ccue.ui.PieceLook.Style.BLOCKS, false, true },
      { "Figures, tilted", ccue.ui.PieceLook.Style.BLOCKS, true, true } };
    String text0 = new String(Files.readAllBytes(files.get(0)), java.nio.charset.StandardCharsets.UTF_8);
    ViewOptions.setQuiet(ViewOptions.Opt.WHEEL_ZOOM, true);
    for (Object[] v : views) for (double zoom : new double[] { 1, 2 }) { long t0 = System.currentTimeMillis(); views(text0, v[0] + " x" + (int) zoom, (ccue.ui.PieceLook.Style) v[1], (Boolean) v[2], (Boolean) v[3], files.get(0).getFileName().toString(), zoom); System.out.println("  view " + v[0] + ": " + (System.currentTimeMillis() - t0) + " ms, " + pressed + " presses so far, " + fails + " failures"); }
    ViewOptions.setPieces(ccue.ui.PieceLook.Style.BLOCKS, false); ViewOptions.setQuiet(ViewOptions.Opt.TILT, false); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false);
    if (!Boolean.getBoolean("viewsOnly")) for (Path f : files) for (long seed = 1; seed <= 6; seed++) { System.out.println("  take-back " + f.getFileName() + " " + seed + " (" + tried + " so far)"); one(new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8), seed, f.getFileName() + " seed " + seed); }
    check(tried >= 10, "enough take-backs tried (" + tried + ")");
    check(pressed >= 120, "enough pieces pressed in the views (" + pressed + ")");
    System.out.println(fails == 0 ? "OrderedClickCheck ALL OK (" + oks + " checks, " + pressed + " presses, " + tried + " take-backs)" : "OrderedClickCheck FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }

  static final class Table { Standalone c; GamePanel gp; JFrame fr; }
  static Table table(Game g) throws Exception {
    Table t = new Table(); t.c = new Standalone(g);
    SwingUtilities.invokeAndWait(() -> { t.c.panel = t.gp = new GamePanel(t.c); t.fr = new JFrame("ordered click"); t.fr.setContentPane(t.gp); t.fr.setSize(1440, 900); t.fr.setVisible(true); t.gp.refresh(); });
    return t;
  }
  static void paint(Table t) throws Exception {
    for (int i = 0; i < 2; i++) { SwingUtilities.invokeAndWait(() -> { t.gp.refresh(); BoardCanvas b = t.gp.board(); b.paintImmediately(0, 0, b.getWidth(), b.getHeight()); }); Thread.sleep(40); }
  }
  /** A game at an ordering step (the first reached at random), or null. */
  static Game atOrder(String text, long seed) {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.emptySet());
    RandomPlayer rp = new RandomPlayer(new Random(seed * 17));
    for (int i = 0; i < 400 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision(); if (d == null) return null;
      if (d.kind == Decision.Kind.ORDER && g.epic == null && d.pieces.size() >= 2) return g;
      try { g.apply(rp.choose(g)); } catch (RuntimeException e) { }
    }
    return null;
  }

  /** Painted at this zoom with hex h in the middle (after refresh, which turns the battlefield for the side to play). */
  static void paintAt(Table t, Board.Hex h, double zoom) throws Exception {
    for (int i = 0; i < 2; i++) { SwingUtilities.invokeAndWait(() -> { t.gp.refresh(); BoardCanvas b = t.gp.board(); aimAt(b, h, zoom); b.paintImmediately(0, 0, b.getWidth(), b.getHeight()); }); Thread.sleep(40); }
  }
  /** The battlefield at this zoom, hex h in the middle. */
  static void aimAt(BoardCanvas b, Board.Hex h, double zoom) {
    b.userZoom = zoom; b.panX = b.panY = 0; b.layoutView();
    if (zoom == 1) return;
    java.awt.geom.Point2D c = b.centre(h), sp = b.toScreen(c.getX(), c.getY());
    b.panX = b.getWidth() / 2.0 - sp.getX(); b.panY = (b.getHeight() - b.shelfH()) / 2.0 - sp.getY(); b.layoutView();
  }
  static void views(String text, String name, ccue.ui.PieceLook.Style st, boolean tilt, boolean figs, String file, double zoom) throws Exception {
    SwingUtilities.invokeAndWait(() -> { ViewOptions.setPieces(st, false); ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, figs); });
    Game g0 = atOrder(text, 3); if (g0 == null) { check(false, name + ": no ordering step reached"); return; }
    List<String> hist = g0.encodedHistory();
    Table t = table(Game.replay(g0.scenario, hist)); BoardCanvas b = t.gp.board();
    try {
      final Board.Hex aim = t.c.game.piece(t.c.game.decision().pieces.get(0)).hex;   // zoomed in: the ordering side's ships in the middle
      paintAt(t, aim, zoom); Thread.sleep(1500); paintAt(t, aim, zoom);   // the battlefield settles (its size, the tilted board picture) before anything is measured
      if (tilt && !b.tilting()) { System.out.println("  " + name + ": this view is never tilted"); return; }
      if (figs) { boolean any = false; for (Piece p : t.c.game.pieces()) if (!p.isLeader() && BoardCanvas.figArt(p) != null) any = true; if (!any) { System.out.println("  " + name + ": not in this game (Neptune has no figure art)"); return; } }
      Game gm = t.c.game; Decision d = gm.decision(); Side side = d.side;
      List<Piece> onBoard = new ArrayList<>();
      for (Piece p : gm.pieces()) {   // the pieces on the battlefield whose hex shows whole at this zoom
        if (p.gone || p.hex == null) continue;
        Point2D c = b.centre(p.hex), sp = b.toScreen(c.getX(), c.getY()); double r = BoardCanvas.R * b.scaleAt(c) * 0.9;
        if (sp.getX() - r >= 0 && sp.getY() - r >= 0 && sp.getX() + r <= b.getWidth() && sp.getY() + r <= b.getHeight() - b.shelfH()) onBoard.add(p);
      }
      if (zoom > 1) { int mine = 0; for (Piece p : onBoard) if (p.side == side) mine++; System.out.println("  " + name + ": " + onBoard.size() + " pieces show whole, " + mine + " of the side ordering; aim " + aim); }
      SwingUtilities.invokeAndWait(() -> {
      Set<Integer> drawn = new HashSet<>(b.hit.ids());
      for (Piece p : onBoard) {
        String who = name + " " + file + ": " + (p.isLeader() ? "admiral " : "ship ") + p.id;
        check(drawn.contains(p.id), who + " is recorded as drawn");
        if (!drawn.contains(p.id)) continue;
        double pxPerMm = b.scaleAt(b.centre(p.hex)) * BoardCanvas.UPM;
        double share = b.hit.shownShare(p.id), area = b.hit.shownArea(p.id) / (pxPerMm * pxPerMm);
        check(share >= 0.15, who + " shows " + Math.round(share * 100) + "% (at least 15%)");
        check(area >= 9, who + " can be pressed over " + String.format("%.1f", area) + " sq mm (at least 9)");
        Point2D m = b.hit.middle(p.id); check(m != null && b.hit.at(m.getX(), m.getY()) == p.id, who + ": a press at the middle of what shows means it");
      }
      });
      // each piece of the side ordering, pressed at its middle on a fresh copy of the step: ordered as the rules allow
      for (Piece p0 : onBoard) {
        if (p0.side != side) continue;
        SwingUtilities.invokeAndWait(() -> { t.c.game = Game.replay(g0.scenario, hist); });
        paintAt(t, aim, zoom);
        Game gg = t.c.game; Decision dd = gg.decision(); Piece p = gg.piece(p0.id);
        final Point2D[] mm = new Point2D[1]; SwingUtilities.invokeAndWait(() -> mm[0] = b.hit.middle(p0.id)); Point2D m = mm[0]; if (m == null) continue;
        int before = gg.historySize();
        final Point pt = new Point((int) Math.round(m.getX()), (int) Math.round(m.getY()));
        SwingUtilities.invokeAndWait(() -> { Board.Hex h = b.hexAt(pt); if (h != null) b.click(h, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1)); });
        pressed++;
        Piece after = t.c.game.piece(p.id); String who = name + ": " + (p.isLeader() ? "admiral " : "ship ") + p.id + " pressed";
        boolean offered = dd.pieces.contains(p.id) || (!p.isLeader() && gg.leaderAt(p.hex) != null && dd.pieces.contains(gg.leaderAt(p.hex).id) && !dd.pieces.contains(p.id));
        if (dd.pieces.contains(p.id)) check(after.ordered || after.detached, who + ": ordered (the card offers it)");
        else if (!offered) check(t.c.game.historySize() == before, who + ": nothing changed (no order reaches it)");
      }
    } finally { SwingUtilities.invokeAndWait(t.fr::dispose); }
  }

  static void one(String text, long seed, String what) throws Exception {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.emptySet());
    RandomPlayer rp = new RandomPlayer(new Random(seed * 31));
    Table t = table(g);
    try {
      for (int step = 0; step < 600 && t.c.game.phase() != Game.Phase.OVER; step++) {
        Game gm = t.c.game; Decision d = gm.decision(); if (d == null) break;
        if (d.kind == Decision.Kind.ORDER && gm.epic == null) {
          Piece p = null, q = null;
          for (int id : d.pieces) { Piece x = gm.piece(id); if (!x.ordered && !x.isLeader() && x.hex != null && gm.leaderAt(x.hex) == null) { if (p == null) p = x; else if (q == null) q = x; } }
          if (p != null && q != null && d.max >= 3 && takeBack(t, p.id, q.id, what)) return;
        }
        Action x = rp.choose(t.c.game); if (x == null) break;
        try { t.c.game.apply(x); } catch (RuntimeException e) { }
      }
    } finally { SwingUtilities.invokeAndWait(t.fr::dispose); }
  }

  /** Order p and q; q's order taken back by its menu item; p clicked: its order goes after the wait; then a double-click
   *  on an ordered ship drops the take-back. True once tried. */
  static boolean takeBack(Table t, int pid, int qid, String what) throws Exception {
    Standalone c = t.c; GamePanel gp = t.gp; BoardCanvas b = gp.board();
    c.game.apply(new Action(Action.Type.ORDER, String.valueOf(pid)));
    c.game.apply(new Action(Action.Type.ORDER, String.valueOf(qid)));
    Decision d = c.game.decision();
    if (d == null || d.kind != Decision.Kind.ORDER || !c.game.canUnorder(c.game.piece(pid))) return false;
    paint(t);
    final boolean[] menu = { false };
    SwingUtilities.invokeAndWait(() -> {
      Piece q = c.game.piece(qid); Point pt = b.screenOf(q.hex);
      JPopupMenu m = b.menuFor(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, true, MouseEvent.BUTTON3), q.hex);
      String want = I18n.t("ui.board.takeBackOrder", I18n.piece(c.game, q));
      for (java.awt.Component k : m.getComponents()) if (k instanceof JMenuItem && want.equals(((JMenuItem) k).getText())) { ((JMenuItem) k).doClick(); menu[0] = true; }
    });
    check(menu[0], what + ": the right-click menu offers \"" + I18n.t("ui.board.takeBackOrder", "…") + "\"");
    check(!c.game.piece(qid).ordered, what + ": that menu item takes the order back");
    paint(t);
    int before = c.game.historySize();
    final Point2D[] mm = new Point2D[1]; SwingUtilities.invokeAndWait(() -> mm[0] = b.hit.middle(pid)); Point2D mid = mm[0]; Point pt = mid == null ? b.screenOf(c.game.piece(pid).hex) : new Point((int) Math.round(mid.getX()), (int) Math.round(mid.getY()));
    final boolean[] waiting = { false };
    SwingUtilities.invokeAndWait(() -> { b.click(c.game.piece(pid).hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1)); waiting[0] = b.orderWait.waiting(); });
    tried++;
    check(waiting[0] && c.game.piece(pid).ordered, what + ": the press shows at once and the order waits the double-click time");
    Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 400); SwingUtilities.invokeAndWait(() -> { });
    Game gm = c.game; List<String> h = gm.encodedHistory();
    check(!gm.piece(pid).ordered, what + ": the click took the order back");
    boolean ended = false; for (int i = before; i < h.size(); i++) if (h.get(i).startsWith("ORDERS_DONE")) ended = true;
    check(!ended && gm.decision() != null && gm.decision().kind == Decision.Kind.ORDER, what + ": ordering goes on");
    // a double-click on an ordered ship: the take-back is dropped (the double-click goes on as before)
    c.game.apply(new Action(Action.Type.ORDER, String.valueOf(pid))); paint(t);
    SwingUtilities.invokeAndWait(() -> {
      b.click(c.game.piece(pid).hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1));
      b.click(c.game.piece(pid).hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, pt.x, pt.y, 2, false, MouseEvent.BUTTON1));
    });
    Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 400); SwingUtilities.invokeAndWait(() -> { });
    List<String> h2 = c.game.encodedHistory(); boolean unordered = false; for (int i = h.size(); i < h2.size(); i++) if (h2.get(i).startsWith("UNORDER")) unordered = true;
    check(!unordered, what + ": a double-click drops the take-back");
    return true;
  }
}
