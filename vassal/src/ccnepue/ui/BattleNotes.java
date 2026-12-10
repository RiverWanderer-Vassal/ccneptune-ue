package ccnepue.ui;
import ccue.engine.Side;

import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import java.awt.*;
import javax.swing.*;

/** The scenario's Battle Notes: armies, commanders, cards, who moves first, victory, special rules and the published notes. */
public final class BattleNotes {
  private BattleNotes() {}
  private static JFrame frame; private static Object shownFor;

  public static String html(Game g) { return html(g.scenario, g); }
  /** The notes of a scenario (g may be null: the scenario browser). */
  public static String html(Scenario sc, Game g) {
    Text t = I18n.text();
    StringBuilder sb = new StringBuilder("<html><body style='font-family:serif; margin:10px; background:#f6f0dc'>");
    sb.append("<h2 style='margin:0'>").append(esc(t.scenarioPart(sc, "name"))).append("</h2>");
    if (!sc.date.isEmpty()) sb.append("<i>").append(esc(t.scenarioPart(sc, "date"))).append("</i>");
    sb.append("<br><font size=2>").append(esc(sc.collection)).append(sc.code.isEmpty() ? "" : " · " + esc(sc.code)).append("</font>");
    if (!sc.ready()) {
      sb.append("<p style='color:#a01010'><b>").append(I18n.t("ui.notes.notReady")).append("</b></p><ul>");
      for (String p : sc.problems) sb.append("<li><font size=2>").append(esc(p)).append("</font></li>");
      sb.append("</ul>");
    }
    sb.append("<h3>").append(I18n.t("ui.notes.battleNotes")).append("</h3><table cellpadding=4><tr>");
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      sb.append("<td valign=top width=50%><b>").append(I18n.t("ui.notes.army", esc(ScenarioBrowser.army(sc, s)))).append("</b> <font size=2>(")
        .append(I18n.t(s == Side.TOP ? "ui.notes.top" : "ui.notes.bottom")).append(")</font><br>");
      String cmd = sc.commander.get(s); if (cmd != null && !cmd.isEmpty()) sb.append("• ").append(I18n.t("ui.notes.commander", esc(cmd))).append("<br>");
      sb.append("• ").append(I18n.t("ui.notes.cards", sc.cards.get(s))).append("<br>");
      if (sc.first == s) sb.append("• <b>").append(I18n.t("ui.notes.moveFirst")).append("</b><br>");
      sb.append("</td>");
    }
    sb.append("</tr></table>");
    sb.append("<h3>").append(I18n.t("ui.notes.victory")).append("</h3>").append(I18n.t("ui.notes.banners", sc.banners));
    sb.append("<h3>").append(I18n.t("ui.notes.specialRules")).append("</h3>");
    if (sc.specialRules.isEmpty()) sb.append(I18n.t("ui.notes.none"));
    else { sb.append("<ul>"); for (int i = 1; i <= sc.specialRules.size(); i++) sb.append("<li>").append(esc(t.scenarioPart(sc, "rule." + i))).append("</li>"); sb.append("</ul>"); }
    // the historical background from the scenario's page on commandsandcolors.net (as CCN UE; Mark, 4 Nov 2026)
    String hist = Scenarios.notes(sc.code).trim();
    if (!hist.isEmpty()) {
      sb.append("<h3>").append(I18n.t("ui.notes.history")).append("</h3>");
      for (String p : hist.split("\n\\s*\n")) sb.append("<p>").append(esc(p.trim()).replace("\n", "<br>")).append("</p>");
    }
    if (g != null && CommandersGuide.applies(g)) sb.append("<h3>").append(I18n.t("ui.notes.teamTitle")).append("</h3>").append(I18n.t("ui.notes.team", Seats.players(g)));
    String url = scenarioUrl(sc);
    if (url != null) sb.append("<p><a href='").append(url).append("'>").append(I18n.t("ui.notes.online")).append("</a></p>");
    return sb.append("</body></html>").toString();
  }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  /** commandsandcolors.net scenario page (by the scenario's code), or null. */
  public static String scenarioUrl(Scenario sc) {
    if (sc.code.isEmpty()) return null;
    String page = Scenarios.page(sc.code);   // numbered scenarios: their real address (maps/<number>.html can be another page)
    if (page != null) return page;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([A-Za-z]*[0-9]+)(_EPIC_.*)?$").matcher(sc.code);   // MF Epic files: the MF code
    if (!m.matches()) return null;
    return "https://www.commandsandcolors.net/ancients/maps/" + m.group(1) + ".html";
  }
  static JEditorPane pane(Scenario sc, Game g) {
    JEditorPane ep = new JEditorPane("text/html", html(sc, g)); ep.setEditable(false); ep.setCaretPosition(0);
    ep.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) try { Desktop.getDesktop().browse(e.getURL().toURI()); } catch (Exception ignored) { } });
    return ep;
  }

  public static void show(Component near, Game g) {
    if (g == null) return;
    // already open for this battle: bring it forward rather than open another
    if (frame != null && frame.isDisplayable() && shownFor == g.scenario) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }
    if (frame != null) frame.dispose();
    shownFor = g.scenario;
    frame = new JFrame(I18n.t("ui.panel.battleNotes"));
    JScrollPane sp = new JScrollPane(pane(g.scenario, g)); sp.getVerticalScrollBar().setUnitIncrement(20);
    frame.add(sp); frame.setSize(640, 760); frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); frame.setVisible(true);
  }
}
