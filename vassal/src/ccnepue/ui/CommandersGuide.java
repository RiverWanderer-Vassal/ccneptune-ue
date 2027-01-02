// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;

import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import java.awt.*;
import javax.swing.*;

/**
 * The Commander's Guide for team games (Epic Ancients II, 4, 6 or 8 players): who sits where, and the rules' limits on
 * what the Overall Commander may say to his Field Generals (rules section 3, "Overall Commander and Field General
 * Communication"; optional historical command). Shown like the Battle Notes: from More…, from the Battle Notes, and once
 * by itself when a team game starts. The module enforces the seats; the talking is on the players' honour.
 */
public final class CommandersGuide {
  private CommandersGuide() {}
  private static JFrame frame;

  public static boolean applies(Game g) { return g != null && Seats.players(g) > 2; }
  public static boolean historical(Game g) { return g != null && g.option("HISTORICAL_COMMAND"); }

  /** The guide as seen from a seat (side null or pos 0: no seat of one's own, e.g. solo or observer). */
  public static String html(Game g, Side side, char pos) {
    int n = Seats.players(g);
    StringBuilder sb = new StringBuilder("<html><body style='font-family:serif; margin:10px; background:#f6f0dc'>");
    sb.append("<h2 style='margin:0'>").append(I18n.t("guide.title")).append("</h2>");
    sb.append("<i>").append(I18n.t("guide.subtitle", n)).append("</i>");
    if (side != null && pos != 0) sb.append("<p style='background:#e8dcb4; padding:4px'><b>").append(I18n.t("guide.you", BattleNotes.esc(ScenarioBrowser.army(g.scenario, side)), I18n.t("ui.seat." + pos))).append("</b></p>");
    // the table
    sb.append("<h3>").append(I18n.t("guide.table")).append("</h3><ul>");
    for (char p : Seats.positions(n).toCharArray()) {
      StringBuilder secs = new StringBuilder();
      for (char s : Seats.held(n, p).toCharArray()) if (s != 'O') { if (secs.length() > 0) secs.append(", "); secs.append(I18n.t("epic.short." + s)); }
      sb.append("<li><b>").append(I18n.t("ui.seat." + p)).append("</b>");
      if (p == 'O') sb.append(" — ").append(I18n.t("guide.ocJob")).append(secs.length() > 0 ? I18n.t("guide.alsoLeads", secs) : "");
      else sb.append(" — ").append(I18n.t("guide.fgJob", secs));
      sb.append("</li>");
    }
    sb.append("</ul><p><font size=2>").append(I18n.t("guide.experienced")).append("</font></p>");
    // communication
    boolean hist = historical(g);
    sb.append("<h3>").append(I18n.t(hist ? "guide.histTitle" : "guide.talkTitle")).append("</h3>");
    if (hist) list(sb, "guide.hist.", 4);
    else list(sb, "guide.talk.", 6);
    sb.append("<h3>").append(I18n.t("guide.fgTitle")).append("</h3>");
    list(sb, hist ? "guide.fgHist." : "guide.fg.", 3);
    if (!hist) { sb.append("<p><font size=2><i>").append(I18n.t("guide.optional")).append("</i></font></p>"); }
    sb.append("<h3>").append(I18n.t("guide.vassalTitle")).append("</h3>");
    list(sb, hist ? "guide.vassalHist." : "guide.vassal.", 4);
    sb.append("<h3>").append(I18n.t("guide.moduleTitle")).append("</h3>");
    list(sb, "guide.module.", 5);
    sb.append("<p><font size=2>").append(I18n.t("guide.source")).append("</font></p>");
    return sb.append("</body></html>").toString();
  }
  private static void list(StringBuilder sb, String prefix, int count) {
    sb.append("<ul>");
    for (int i = 1; i <= count; i++) if (I18n.has(prefix + i)) sb.append("<li>").append(I18n.t(prefix + i)).append("</li>");
    sb.append("</ul>");
  }

  public static void show(Component near, Controller c) {
    Game g = c.game(); if (!applies(g)) return;
    Side side = null; char pos = 0;
    for (Side s : Side.values()) if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM)) && c.position(s) != 0) { side = s; pos = c.position(s); }
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("guide.title"));
    JEditorPane ep = new JEditorPane("text/html", html(g, side, pos)); ep.setEditable(false); ep.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(ep); sp.getVerticalScrollBar().setUnitIncrement(20);
    frame.add(sp); frame.setSize(640, 760); frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); frame.setVisible(true);
  }
}
