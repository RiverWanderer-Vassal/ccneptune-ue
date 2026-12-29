// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Side;
import ccnepue.engine.Decision;
import ccnepue.engine.Game;
import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.util.*;
import java.util.List;
import javax.swing.JTextPane;
import javax.swing.text.*;

/**
 * What happened since your last action, in the log (from CCN UE #183 via CCA UE 0.1.68 and CCM UE; Mark, 10 Nov 2026).
 * <ul>
 * <li>The lines written since the viewer's last action, by the other side's actions, sit on a soft band; after his next
 *     action the band is fainter, after the one after it gone ("the band fades away over the next action or two").</li>
 * <li>The significant lines (cards played, Victory Banners, units and Leaders lost, retreats that cost blocks) are bold,
 *     for good.</li>
 * </ul>
 * The viewer is the side this screen plays; in solo and hot-seat play the side deciding now; observers get no band (the
 * last action stays highlighted for them, as before). Which action wrote each line is the game's own record
 * ({@link Game#logStep}, {@link Game#stepActor}), so a game opened from a save shows the same bands.
 * Possibly core: the band painter and the step arithmetic are game-neutral; the significant keys are this game's.
 */
final class LogBands {
  /** Lines in bold for good: they change the game's course. */
  static final Set<String> SIGNIFICANT = new HashSet<>(Arrays.asList(
      "log.plays", "log.counterBecomes", "log.banner", "log.wins", "log.draw", "log.eliminated", "log.leaderEliminated", "log.leaderLostBattle", "log.retreatBlocked", "log.captures", "log.exits", "log.mastsLost", "log.transportLost", "log.epicArmy", "log.epicField", "log.epicInspired"));
  static boolean significant(String key) { return SIGNIFICANT.contains(key); }

  static final Color NEW = new Color(255, 214, 110, 120), OLDER = new Color(255, 214, 110, 52);
  final JTextPane pane;
  final List<Object> tags = new ArrayList<>();
  LogBands(JTextPane pane) { this.pane = pane; }

  /** The side whose "last action" the bands count from (null: none). */
  static Side viewer(Controller c, Game g) {
    if (g == null || c.isObserver()) return null;
    boolean top = c.canAct(Side.TOP), bottom = c.canAct(Side.BOTTOM);
    if (top != bottom) return top ? Side.TOP : Side.BOTTOM;
    if (!top) return null;
    Decision d = g.decision();
    return d != null && d.side != null ? d.side : g.active();
  }

  /** Has the viewer acted yet (else there is no band, and the caller keeps its last-action highlight)? */
  static boolean hasActed(Game g, Side viewer) {
    if (g == null || viewer == null) return false;
    for (int s = g.historySize() - 1; s >= 0; s--) if (g.stepActor(s) == viewer) return true;
    return false;
  }

  /** The bands again, for the lines as laid out in the pane ({offset, message index} spans). */
  void apply(Game g, Side viewer, List<int[]> spans) {
    Highlighter hl = pane.getHighlighter();
    for (Object t : tags) hl.removeHighlight(t);
    tags.clear();
    if (g == null || viewer == null) return;
    int t1 = -1, t2 = -1;   // the viewer's last two actions (history steps)
    for (int s = g.historySize() - 1; s >= 0 && t2 < 0; s--) if (g.stepActor(s) == viewer) { if (t1 < 0) t1 = s; else t2 = s; }
    if (t1 < 0) return;   // he has not acted yet: everything would be new
    int len = pane.getDocument().getLength();
    int runStart = -1, runEnd = -1; Color runCol = null;
    for (int j = 0; j <= spans.size(); j++) {
      Color col = null; int start = len, end = len;
      if (j < spans.size()) {
        int[] sp = spans.get(j); start = sp[0]; end = j + 1 < spans.size() ? spans.get(j + 1)[0] : len;
        if (sp[1] >= 0) {
          int step = g.logStep(sp[1]);
          if (step > t1) col = NEW; else if (step > t2 && step < t1 && g.stepActor(step) != viewer) col = OLDER;
        }
      }
      if (col != runCol || (col != null && start != runEnd)) {
        if (runCol != null) add(hl, runStart, runEnd, runCol);
        runCol = col; runStart = start;
      }
      runEnd = end;
    }
  }
  void add(Highlighter hl, int a, int b, Color col) {
    try { tags.add(hl.addHighlight(a, Math.max(a, b - 1), new Band(col))); } catch (BadLocationException ignored) { }
  }

  /** A band the width of the pane behind a run of lines. */
  static final class Band implements Highlighter.HighlightPainter {
    final Color col; Band(Color col) { this.col = col; }
    @Override public void paint(Graphics g0, int p0, int p1, Shape bounds, JTextComponent c) {
      try {
        Rectangle2D r0 = c.modelToView2D(p0), r1 = c.modelToView2D(p1);
        if (r0 == null || r1 == null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(col);
        int y0 = (int) r0.getY(), y1 = (int) (r1.getY() + r1.getHeight());
        g.fillRect(0, y0, c.getWidth(), y1 - y0);
        g.setColor(col.darker()); g.fillRect(0, y0, 3, y1 - y0);   // a mark at the edge, readable on any background
        g.dispose();
      } catch (BadLocationException ignored) { }
    }
  }
}
