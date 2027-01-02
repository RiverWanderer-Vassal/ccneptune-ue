// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Statistics page of the Player aids, as CCA UE's (its GameStats, itself from CCN UE's), with Neptune's own figures:
 * the result so far (Victory Banners by kind, side turns), the dice (hits against expected, each face against its
 * expected count, the rolls by kind, Leader casualty checks), the losses (blocks, ships by class, Leaders) and turn by
 * turn. The figures come from the game's own record replayed off the event thread, each roll counted on the side turn it
 * was thrown in. Only what both players have seen is shown (never a hand). Display only: no rule reads it.
 */
public final class GameStats extends JPanel {
  private final java.util.function.Supplier<Game> game;
  private final JEditorPane pane = new JEditorPane("text/html", "");
  private final javax.swing.Timer timer;
  private Object shownFor; private int shownSize = -1; private String shownLast; private boolean busy;

  GameStats(java.util.function.Supplier<Game> game) {
    super(new BorderLayout());
    this.game = game;
    pane.setEditable(false); pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    pane.setFont(new JLabel().getFont());
    JScrollPane sp = new JScrollPane(pane); sp.getVerticalScrollBar().setUnitIncrement(20); sp.setBorder(null);
    add(sp);
    pane.setText(page(I18n.t("ui.aids.stats.working")));
    timer = new javax.swing.Timer(2000, e -> refresh());   // live while on screen, worked out again when the game has moved on
    addHierarchyListener(e -> { if (isShowing()) { timer.start(); refresh(); } else timer.stop(); });
  }

  void refresh() {
    Game g = game.get();
    if (g == null) { pane.setText(page(I18n.t("ui.aids.stats.noGame"))); shownFor = null; return; }
    String last = g.historySize() == 0 ? "" : g.encodedHistory().get(g.historySize() - 1);
    if (busy || (g == shownFor && g.historySize() == shownSize && last.equals(shownLast))) return;
    busy = true;
    final List<String> hist = g.encodedHistory(); final Scenario sc = g.scenario; final int size = g.historySize();
    new SwingWorker<String, Void>() {
      @Override protected String doInBackground() { return html(sc, hist); }
      @Override protected void done() {
        busy = false;
        try { String h = get(); shownFor = g; shownSize = size; shownLast = last; int y = scrollY(); pane.setText(h); restore(y); }
        catch (Exception ex) { pane.setText(page(I18n.t("ui.aids.stats.failed"))); }
      }
    }.execute();
  }
  int scrollY() { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); return v == null ? 0 : v.getViewPosition().y; }
  void restore(int y) { SwingUtilities.invokeLater(() -> { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); if (v != null) v.setViewPosition(new Point(0, Math.max(0, Math.min(y, pane.getHeight() - v.getHeight())))); }); }

  /** The rolls of the game, each with the side turn it was thrown in (the turn before the action that threw it). */
  static final class Counted { final Game.Roll roll; final int turn; Counted(Game.Roll r, int t) { roll = r; turn = t; } }

  /** The page for a game's record (static: a harness draws it without a window). */
  static String html(Scenario sc, List<String> hist) {
    Game g = new Game(sc, new Random(0));
    List<Counted> rolls = new ArrayList<>();
    Map<Integer, Side> movers = new TreeMap<>();
    for (String e : hist) {
      int t = g.turn(); Side mover = g.active(); int before = g.rolls.size();
      g.applyRecorded(ccnepue.engine.Action.decode(e));
      if (t > 0) movers.putIfAbsent(t, mover);
      for (int i = before; i < g.rolls.size(); i++) rolls.add(new Counted(g.rolls.get(i), t));
    }
    Side[] sides = { Side.TOP, Side.BOTTOM };
    StringBuilder b = new StringBuilder();
    b.append("<h2>").append(esc(I18n.t("ui.aids.stats.heading", sc.name))).append("</h2>");
    b.append("<p class=sub>").append(esc(g.phase() == Game.Phase.OVER ? I18n.t("ui.aids.stats.over", g.turn(), g.historySize())
        : I18n.t("ui.aids.stats.live", I18n.t("ui.aids.stats.turnOf", g.turn(), I18n.side(g, g.active())), g.historySize()))).append("</p>");

    // ---- the result so far
    section(b, I18n.t("ui.aids.stats.result"), g);
    row(b, I18n.t("ui.aids.stats.banners", g.bannersNeeded()), "" + g.banners(Side.TOP), "" + g.banners(Side.BOTTOM), true);
    String[] kinds = { "piece", "transport", "camp", "capture", "exit", "epicInitiative", "manual" };
    int[][] byKind = new int[2][kinds.length]; int[] logged = new int[2];
    int[] units = new int[2], leadersB = new int[2], other = new int[2];
    for (int i = 0; i < 2; i++) for (Msg m : g.bannerLog(sides[i])) {
      logged[i]++;
      String k = m.key == null ? "" : m.key.startsWith("banner.") ? m.key.substring(7) : m.key;
      int at = Arrays.asList(kinds).indexOf(k);
      if (at >= 0) byKind[i][at]++;
      if ("piece".equals(k) && m.args.length > 0 && m.args[0] instanceof Msg.P) {
        Piece p = g.piece(((Msg.P) m.args[0]).id);
        if (p != null && p.isLeader()) leadersB[i]++; else units[i]++;
      }
    }
    sub(b, I18n.t("ui.aids.stats.banner.unit"), units);
    sub(b, I18n.t("ui.aids.stats.banner.leader"), leadersB);
    for (int k = 1; k < kinds.length; k++) sub(b, I18n.t("ui.aids.stats.banner." + kinds[k]), new int[] { byKind[0][k], byKind[1][k] });
    for (int i = 0; i < 2; i++) other[i] = Math.max(0, g.banners(sides[i]) - logged[i]);   // objectives held now, and the like
    sub(b, I18n.t("ui.aids.stats.banner.objective"), other);
    int[] sideTurns = new int[2];
    for (Side s : movers.values()) sideTurns[s == Side.TOP ? 0 : 1]++;
    row(b, I18n.t("ui.aids.stats.sideTurns"), "" + sideTurns[0], "" + sideTurns[1], false);
    b.append("</table>");

    // ---- the dice
    section(b, I18n.t("ui.aids.stats.dice"), g);
    int[] hitRolls = new int[2], hitDice = new int[2], thrown = new int[2];
    double[] hits = new double[2], expected = new double[2];
    int[][] faces = new int[2][Face.values().length];
    Map<String, double[][]> byKey = new LinkedHashMap<>();   // roll kind: per side {rolls, dice, hits, expected}
    int[] checks = new int[2];   // Leader casualty checks rolled
    TreeMap<Integer, double[][]> byTurn = new TreeMap<>();
    for (Counted c : rolls) {
      Game.Roll r = c.roll; int s = r.side == Side.TOP ? 0 : 1;
      thrown[s] += r.faces.size();
      for (Face x : r.faces) faces[s][x.ordinal()]++;
      String key = r.title == null ? "" : r.title.key;
      if ("roll.leaderCheck".equals(key)) { checks[s]++; continue; }
      if (r.hits < 0 || r.hitFaces == null || r.hitFaces.isEmpty() || r.faces.isEmpty()) continue;
      double exp = r.faces.size() * r.hitFaces.size() / 6.0;
      hitRolls[s]++; hitDice[s] += r.faces.size(); hits[s] += r.hits; expected[s] += exp;
      double[] k = byKey.computeIfAbsent(key, x -> new double[2][4])[s];
      k[0]++; k[1] += r.faces.size(); k[2] += r.hits; k[3] += exp;
      double[] t = byTurn.computeIfAbsent(c.turn, x -> new double[2][3])[s];
      t[0] += r.faces.size(); t[1] += r.hits; t[2] += exp;
    }
    row(b, I18n.t("ui.aids.stats.luck"), luck(hits[0], expected[0]), luck(hits[1], expected[1]), true);
    row(b, I18n.t("ui.aids.stats.hitRolls"), hitRolls[0] + " · " + hitDice[0], hitRolls[1] + " · " + hitDice[1], false);
    row(b, I18n.t("ui.aids.stats.thrown"), "" + thrown[0], "" + thrown[1], false);
    for (Face face : Face.DIE) {
      String[] v = new String[2];
      for (int i = 0; i < 2; i++) { int n = faces[i][face.ordinal()]; double exp = thrown[i] / 6.0; v[i] = n + " / " + String.format(Locale.ROOT, "%.1f", exp) + (exp > 0 ? "  (" + Math.round(100 * n / exp) + "%)" : ""); }
      row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.face", I18n.t("face." + face.name()))), v[0], v[1], false, true);
    }
    for (Map.Entry<String, double[][]> e : byKey.entrySet()) {
      String k = "ui.aids.stats.kind." + e.getKey().replace("roll.", "");
      row(b, I18n.has(k) ? I18n.t(k) : e.getKey().replace("roll.", ""), kindCell(e.getValue()[0]), kindCell(e.getValue()[1]), false);
    }
    row(b, I18n.t("ui.aids.stats.leaderChecks"), "" + checks[0], "" + checks[1], false);
    b.append("</table>");

    // ---- the losses
    section(b, I18n.t("ui.aids.stats.losses"), g);
    int[] blocks = new int[2], lostShips = new int[2], leaders = new int[2];
    int[][] byClass = new int[2][Kind.values().length];
    for (Piece p : g.pieces()) {
      int s = p.side == Side.TOP ? 0 : 1;
      if (p.isLeader()) { if (p.gone) leaders[s]++; continue; }
      blocks[s] += Math.max(0, p.startBlocks - (p.gone ? 0 : p.blocks));
      if (p.gone) { lostShips[s]++; byClass[s][p.kind.ordinal()]++; }
    }
    row(b, I18n.t("ui.aids.stats.blocks"), "" + blocks[0], "" + blocks[1], true);
    row(b, I18n.t("ui.aids.stats.ships"), "" + lostShips[0], "" + lostShips[1], false);
    for (Kind k : Kind.values()) if (byClass[0][k.ordinal()] + byClass[1][k.ordinal()] > 0)
      row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("kind." + k.name())), "" + byClass[0][k.ordinal()], "" + byClass[1][k.ordinal()], false, true);
    row(b, I18n.t("ui.aids.stats.leaders"), "" + leaders[0], "" + leaders[1], false);
    row(b, I18n.t("ui.aids.stats.dicePerBlock"), per(hitDice[0], blocks[1]), per(hitDice[1], blocks[0]), false);
    b.append("</table>");

    // ---- turn by turn
    if (!byTurn.isEmpty()) {
      section(b, I18n.t("ui.aids.stats.byTurn"), g);
      double[][] run = new double[2][2];
      for (Map.Entry<Integer, double[][]> e : byTurn.entrySet()) {
        int t = e.getKey(); Side mover = movers.get(t);
        String[] v = new String[2];
        for (int i = 0; i < 2; i++) {
          double[] x = e.getValue()[i];
          run[i][0] += x[1]; run[i][1] += x[2];
          v[i] = x[0] == 0 ? "–" : esc(I18n.t("ui.aids.stats.turnCell", (int) x[0], (int) x[1], String.format(Locale.ROOT, "%.1f", x[2]), pct(x[1], x[2])))
              + "  <span class=soft>" + esc(I18n.t("ui.aids.stats.soFar", pct(run[i][0], run[i][1]))) + "</span>";
        }
        row(b, esc(mover == null ? I18n.t("ui.aids.stats.turnNo", t) : I18n.t("ui.aids.stats.turnOf", t, I18n.side(g, mover))), v[0], v[1], false, true, true);
      }
      b.append("</table><p class=note>").append(esc(I18n.t("ui.aids.stats.turnNote"))).append("</p>");
    }
    b.append("<p class=note>").append(esc(I18n.t("ui.aids.stats.note"))).append("</p>");
    return page(b.toString());
  }

  static void sub(StringBuilder b, String label, int[] v) { if (v[0] + v[1] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(label), "" + v[0], "" + v[1], false, true); }
  static String kindCell(double[] k) {
    if (k == null || k[0] == 0) return "–";
    return I18n.t("ui.aids.stats.kindCell", (int) k[0], (int) k[1], (int) k[2], String.format(Locale.ROOT, "%.1f", k[3])) + (k[3] > 0 ? " (" + Math.round(100 * k[2] / k[3]) + "%)" : "");
  }
  static String page(String body) {
    return "<html><head><style>body{font-family:sans-serif;font-size:12pt;color:#2b2418;background:#fffdf6;margin:10px 16px}"
        + "h2{font-size:16pt;margin:4px 0 2px 0} h3{font-size:13pt;margin:14px 0 4px 0;color:#6b5a37}"
        + "p.sub{color:#6b5a37;margin:0 0 4px 0} p.note{color:#6b5a37;font-size:10pt;font-style:italic;margin:6px 0}"
        + "td{padding:3px 10px 3px 4px;border-bottom:1px solid #e6dcc2} th{padding:3px 10px 3px 4px;border-bottom:2px solid #2b2418;text-align:left}"
        + "td.sub{color:#4a3f2a;font-size:11pt} .soft{color:#8c8577}</style></head><body>" + body + "</body></html>";
  }
  static void section(StringBuilder b, String title, Game g) {
    b.append("<h3>").append(esc(title)).append("</h3><table cellspacing=0 width='100%'><tr><th width='44%'></th><th width='28%'>").append(esc(I18n.side(g, Side.TOP)))
        .append("</th><th width='28%'>").append(esc(I18n.side(g, Side.BOTTOM))).append("</th></tr>");
  }
  static void row(StringBuilder b, String label, String a, String c, boolean bold) { row(b, label, a, c, bold, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub) { row(b, label, a, c, bold, sub, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub, boolean html) {
    String o = bold ? "<b>" : "", x = bold ? "</b>" : "", cls = sub ? " class=sub" : "";
    b.append("<tr><td").append(cls).append('>').append(o).append(label.contains("&nbsp;") || html ? label : esc(label)).append(x).append("</td><td").append(cls).append('>')
        .append(o).append(html || a.contains("<span") ? a : esc(a)).append(x).append("</td><td").append(cls).append('>').append(o).append(html || c.contains("<span") ? c : esc(c)).append(x).append("</td></tr>");
  }
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  static String pct(double hits, double expected) { return expected > 0 ? Math.round(100 * hits / expected) + "%" : "–"; }
  static String per(int dice, int blocks) { return blocks <= 0 ? "–" : String.format(Locale.ROOT, "%.1f", dice / (double) blocks); }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
