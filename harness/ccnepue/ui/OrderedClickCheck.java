package ccnepue.ui;
import ccue.engine.Side;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import java.awt.event.MouseEvent;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * A click on an ordered ship picks it up to move (core v0.250.0 "orderedClick.core"; Mark, 2 Jan 2027, all five games):
 * in many random games, at an ordering step with orders still left, one ship is ordered and then clicked. The order must
 * stay (no take-back), ordering must end, the ship must be selected to move, and the end of ordering must be a step Back
 * takes back (nothing rolled or shown). A second ship's order is then taken back by its right-click menu item. Runs on
 * xvfb (a real GamePanel and battlefield).
 *   xvfb-run java -cp build/harness:$V/* ccnepue.ui.OrderedClickCheck [scenarios dir]
 */
public final class OrderedClickCheck {
  static int fails, oks, tried;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }
  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccnepue/scenarios");
    List<Path> files = new ArrayList<>(); try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "N*.txt")) { for (Path p : ds) files.add(p); }
    Collections.sort(files);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    for (Path f : files) for (long seed = 1; seed <= 6; seed++) one(new String(Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8), seed, f.getFileName() + " seed " + seed);
    check(tried >= 10, "enough ordering steps tried (" + tried + ")");
    System.out.println(fails == 0 ? "OrderedClickCheck ALL OK (" + oks + " checks, " + tried + " clicks)" : "OrderedClickCheck FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void one(String text, long seed, String what) throws Exception {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.emptySet());
    RandomPlayer rp = new RandomPlayer(new Random(seed * 31));
    Standalone c = new Standalone(g);
    final GamePanel[] gp = { null }; final JFrame[] fr = { null };
    SwingUtilities.invokeAndWait(() -> { c.panel = gp[0] = new GamePanel(c); fr[0] = new JFrame("ordered click"); fr[0].setContentPane(gp[0]); fr[0].setSize(1440, 900); fr[0].setVisible(true); gp[0].refresh(); });
    try {
      for (int step = 0; step < 600 && c.game.phase() != Game.Phase.OVER; step++) {
        Game gm = c.game; Decision d = gm.decision(); if (d == null) break;
        if (d.kind == Decision.Kind.ORDER && gm.epic == null) {
          Piece p = null, q = null;
          for (int id : d.pieces) { Piece x = gm.piece(id); if (!x.ordered && !x.isLeader() && x.hex != null && gm.leaderAt(x.hex) == null) { if (p == null) p = x; else if (q == null) q = x; } }
          if (p != null && q != null && d.max >= 3) { if (tryClick(c, gp[0], p, q, what)) return; }
        }
        Action x = rp.choose(c.game); if (x == null) break;
        try { c.game.apply(x); } catch (RuntimeException e) { }
      }
    } finally { SwingUtilities.invokeAndWait(fr[0]::dispose); }
  }

  /** Order p and q, take q's back by its menu item, then click p: true once tried. */
  static boolean tryClick(Standalone c, GamePanel gp, Piece p0, Piece q0, String what) throws Exception {
    int pid = p0.id, qid = q0.id;
    c.game.apply(new Action(Action.Type.ORDER, String.valueOf(pid)));
    c.game.apply(new Action(Action.Type.ORDER, String.valueOf(qid)));
    Decision d = c.game.decision();
    if (d == null || d.kind != Decision.Kind.ORDER) return false;   // the card's orders ran out
    BoardCanvas b = gp.board();
    final boolean[] menu = { false };
    SwingUtilities.invokeAndWait(() -> {
      gp.refresh();
      Piece q = c.game.piece(qid); java.awt.Point pt = b.screenOf(q.hex);
      JPopupMenu m = b.menuFor(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, true, MouseEvent.BUTTON3), q.hex);
      String want = I18n.t("ui.board.takeBackOrder", I18n.piece(c.game, q));
      for (java.awt.Component k : m.getComponents()) if (k instanceof JMenuItem && want.equals(((JMenuItem) k).getText())) { ((JMenuItem) k).doClick(); menu[0] = true; }
    });
    check(menu[0], what + ": the right-click menu offers \"" + I18n.t("ui.board.takeBackOrder", "…") + "\"");
    check(!c.game.piece(qid).ordered, what + ": that menu item takes the order back");
    int before = c.game.historySize();
    SwingUtilities.invokeAndWait(() -> {
      gp.refresh(); Piece p = c.game.piece(pid); java.awt.Point pt = b.screenOf(p.hex);
      b.click(p.hex, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1));
    });
    tried++;
    Game gm = c.game; Decision nd = gm.decision(); List<String> h = gm.encodedHistory();
    check(gm.piece(pid).ordered, what + ": the clicked ship keeps its order");
    boolean took = false; for (int i = before; i < h.size(); i++) if (h.get(i).startsWith("UNORDER")) took = true;
    check(!took, what + ": no take-back from the click");
    if (nd != null && nd.kind == Decision.Kind.MOVE) {
      check(h.size() == before + 1 && h.get(before).startsWith("ORDERS_DONE"), what + ": ordering ended by the click (" + h.subList(before, h.size()) + ")");
      check(!gm.lastStepRevealed(), what + ": ending the ordering rolled nothing and showed no card (Back takes it back)");
      check(Integer.valueOf(pid).equals(b.selected) || !nd.pieces.contains(pid), what + ": the ship is picked up to move");
    } else check(h.size() == before, what + ": left as it was (" + (nd == null ? "none" : nd.kind) + ")");
    return true;
  }
}
