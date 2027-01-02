// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.Game;
import ccnepue.ui.I18n;
import ccnepue.ui.ViewOptions;
import ccue.vassal.ActionComments;
import ccue.vassal.ReportRelay;
import ccue.vassal.TestReport;
import ccue.vassal.TestReportPrompt;
import ccue.engine.Side;
import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * Test reports and comments for the alpha, as CCN UE has them (Mark, 16 Nov 2026: "I need the test reporting support for
 * this module (see CCN ue)"; core's standard: cc-ue-core {@code docs/reporting.md}, "Test reports and comments").
 *
 * <ul>
 * <li>Offered by a prompt (Mark, 6 Dec 2026, core {@code TestReportPrompt}: a summary box, an optional email, Send or Not
 *     now) when a game with actions taken in it here is closed (File › Close, another game, Vassal quit), over or not,
 *     but never at the moment it ends ("Wait for the close of the game or the module itself"); after an error in a game
 *     in play; and at the next start when Vassal died during a game. Never from a log stepped through or with
 *     {@code -Dccnepue.testReports=off}. One report through the report relay (module {@code CCNepue}): the
 *     result, the players' comments, the debug details (every action, so the game replays exactly), a picture of the
 *     battlefield, and a zip of the game's files (its folder: the VASSAL log, timeline, seats). Paths name the home
 *     folder as ~; the text names the sides, never the players.</li>
 * <li>Once per game: once any player has sent it, no one is asked again (a record in the logs folder, then the relay by
 *     the game's key).</li>
 * <li>The alpha's notice, once, before the first game: what is sent and kept, Accept or Quit. Preferences turns the
 *     reports off, and play goes on.</li>
 * <li>Not sent: the zip is kept in the game's folder and the chat says where.</li>
 * <li>Ctrl/Cmd+J (or Shift+F8) or More… › Comment on the last action: a comment into the chat, for everyone, the log and the report.</li>
 * </ul>
 */
final class TestReports {
  private TestReports() {}

  /** The relay's id for this module (fairplay-service src/reports.js MODULES). */
  static final String RELAY_MODULE = "CCNepue";
  static Preferences prefs() { return Preferences.userRoot().node("ccnepue/testReports"); }
  static boolean off() { return "off".equalsIgnoreCase(System.getProperty("ccnepue.testReports", "")); }

  /** An action was played here (live, not a log being stepped through): the game is one to offer a report of at its close. */
  static void acted(CCNepUEModule m) {
    Game g = m.game;
    if (g == null || g.historySize() < 2 || m.replayingLog()) return;
    String key = key(g);
    if (TestReportPrompt.actedIn(key)) return;   // cheap after the first
    TestReportPrompt.acted(HOST, key, title(m, g, key), BugReports.scenario(), AutoLog.current);
  }

  /** The game is closing (File › Close, another game, Vassal quitting), its log written: offer its report when actions
   *  were taken in it here and it has not been reported (modal; Vassal waits for it). Nothing at the moment a game ends
   *  (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself"): a finished game is offered here. */
  static void closed(CCNepUEModule m, File log) {
    Game g = m.game;
    if (g == null || m.replayingLog()) return;
    if (g.historySize() < 2) { TestReportPrompt.forget(HOST, key(g)); return; }
    closingLog = log;
    try { TestReportPrompt.offer(HOST, g.phase() == Game.Phase.OVER ? TestReportPrompt.Reason.OVER : TestReportPrompt.Reason.CLOSED, null); }
    finally { closingLog = null; }
  }
  private static File closingLog;

  /** An error in a game in play: its report, with the error, in place of the error report; false when there is none to offer. */
  static boolean crashed(Throwable thrown) {
    CCNepUEModule m = CCNepUEModule.getInstance();
    if (m == null || m.game == null) return false;
    return TestReportPrompt.offer(HOST, TestReportPrompt.Reason.CRASH, thrown);
  }

  private static boolean startedUp;
  /** Once a session, when the module is open: a game Vassal closed under last time is offered now. */
  static void startUp() {
    if (startedUp) return;
    startedUp = true;
    TestReportPrompt.startUp(HOST);
  }

  /** What core's test-report prompt needs from CCNep UE. */
  static final TestReportPrompt.Host HOST = new TestReportPrompt.Host() {
    @Override public String relayModule() { return RELAY_MODULE; }
    @Override public boolean wanted() {
      CCNepUEModule m = CCNepUEModule.getInstance();
      // every player at the table may report; once one has, no one else is asked (Mark, 6 Dec 2026)
      return !off() && ViewOptions.on(ViewOptions.Opt.TEST_REPORTS) && m != null && !m.isObserver();
    }
    @Override public TestReportPrompt.Draft draft(TestReportPrompt.Reason why) {
      CCNepUEModule m = CCNepUEModule.getInstance();
      Game g = m == null ? null : m.game;
      if (g == null || m.replayingLog() || g.historySize() < 2) return null;
      AutoLog.flush();
      return build(m, g, key(g));
    }
    @Override public File logsFolder() { return record().getParentFile(); }
    @Override public java.awt.Window window() { GameModule gm = GameModule.getGameModule(); return gm == null ? null : gm.getPlayerWindow(); }
    @Override public void chat(String line) { GameModule gm = GameModule.getGameModule(); if (gm != null && gm.getGameState().isGameStarted()) gm.warn(line); }
    @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    @Override public String environment() { return BugReports.environment(); }
  };

  /** The notice's version: a new one (what is sent or kept changes) is asked again. */
  static final String NOTICE = "1";
  static boolean noticeNeeded() { return !off() && !NOTICE.equals(prefs().get("notice", "")); }
  private static boolean noticeOpen;
  /** The alpha's notice: Accept (then {@code accepted} runs) or Quit (the module closes). Modal. */
  static void notice(java.awt.Component owner, Runnable accepted) {
    if (noticeOpen) return;
    noticeOpen = true;
    String[] o = { I18n.t("ui.notice.accept"), I18n.t("ui.notice.quit") };
    JOptionPane op = new JOptionPane("<html><div style='width:540px'>" + esc(I18n.t("ui.notice.text")).replace("\n", "<br>") + "</div></html>",
        JOptionPane.INFORMATION_MESSAGE, JOptionPane.DEFAULT_OPTION, null, o, o[0]);
    JDialog d = op.createDialog(owner, I18n.t("ui.notice.title"));
    d.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    final boolean[] quit = { false };
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { quit[0] = true; d.dispose(); } });
    d.setVisible(true);
    noticeOpen = false;
    Object v = op.getValue();
    if (quit[0] || o[1].equals(v)) {
      GameModule gm = GameModule.getGameModule();
      JFrame w = gm == null ? null : gm.getPlayerWindow();
      if (w != null) SwingUtilities.invokeLater(() -> w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)));
      return;
    }
    if (!o[0].equals(v)) return;   // closed by a program (the harnesses): asked again next time
    prefs().put("notice", NOTICE);
    if (accepted != null) accepted.run();
  }

  /** The issue's title: "[CCNep UE 0.0.8] Test report: Arginusae (N01) #a1b2c3" (the key at the end: the relay knows the game by it). */
  static String title(CCNepUEModule m, Game g, String key) {
    String code = g.scenario.code == null ? "" : g.scenario.code;
    return "[" + BugReports.MODULE + " " + CCNepUEModule.VERSION + "] Test report: " + (g.scenario.name == null || g.scenario.name.isEmpty() ? m.scenarioName : g.scenario.name)
        + (code.isEmpty() ? "" : " (" + code + ")") + " #" + key;
  }

  /** The report, gathered on the event thread: the summary, fields, picture and the game's files. */
  static TestReportPrompt.Draft build(CCNepUEModule m, Game g, String key) {
    String code = g.scenario.code == null ? "" : g.scenario.code;
    TestReportPrompt.Draft d = new TestReportPrompt.Draft();
    d.key = key; d.title = title(m, g, key);
    d.scenario = g.scenario.name == null || g.scenario.name.isEmpty() ? m.scenarioName : g.scenario.name;
    List<String> comments = ActionComments.fromChat(chatLines());
    String end = endLine(g);
    StringBuilder sum = new StringBuilder(end != null ? end : g.phase() == Game.Phase.OVER ? "The game ended." : "The game was not over.").append('\n');
    sum.append("\nSides: ").append(g.scenario.sideName.get(Side.TOP)).append(" v ").append(g.scenario.sideName.get(Side.BOTTOM));
    sum.append("\nPlayed: ").append(where(m, g));
    sum.append("\nLength: ").append((g.turn() + 1) / 2).append(" turns, ").append(g.historySize()).append(" actions");
    sum.append("\nComments: ").append(comments.size());
    Map<String, String> f = ReportRelay.fields();
    f.put("what-happened", sum.toString());
    f.put("comments", comments.isEmpty() ? "_None._" : String.join("\n", comments));
    f.put("scenario", g.scenario.name + (g.scenario.date == null || g.scenario.date.isEmpty() ? "" : " - " + g.scenario.date) + (code.isEmpty() ? "" : " (" + code + ")"));
    f.put("environment", BugReports.environment());
    f.put("game-state", BugReports.state(null) + "\nOptions: " + new java.util.TreeSet<>(g.options()));
    f.put("debug", ccnepue.ui.GamePanel.debugText(g) + "\n\nClick answers (core ClickLatency: kind, count, median, 95%, worst):\n" + ccue.ui.ClickLatency.report());
    f.replaceAll((k, v) -> v == null ? null : TestReport.scrub(v));
    Map<String, String> names = names(m, g);
    f.replaceAll((k, v) -> v == null ? null : anon(v, names));
    d.fields.putAll(f);
    try { ByteArrayOutputStream b = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(picture(m), "jpg", b); d.picture = b.toByteArray(); } catch (Exception | Error e) { }
    // the game's files, read now on the event thread (read later, a log being rewritten came out empty: CCN UE)
    File log = AutoLog.current != null ? AutoLog.current : closingLog;
    File folder = log == null ? null : log.getParentFile();
    String base = log == null ? null : log.getName().replaceAll("\\.vlog$", "");
    File[] in = folder == null ? null : folder.listFiles();
    if (in != null) {
      java.util.Arrays.sort(in);
      long total = 0;
      for (File x : in) {
        if (!x.isFile() || !x.getName().startsWith(base) || x.getName().endsWith(" test report.zip") || total + x.length() > TestReport.ZIP_LIMIT) continue;
        try { d.files.put(x.getName(), java.nio.file.Files.readAllBytes(x.toPath())); total += x.length(); } catch (Exception ignored) { }
      }
    }
    d.keepAt = folder != null ? new File(folder, base + " test report.zip") : new File(AutoLog.folder(m.scenarioName), "CCNep" + code + "-" + key + " test report.zip");
    return d;
  }

  /** Each player's name, as it may appear in the text, and the side it becomes. */
  static Map<String, String> names(CCNepUEModule m, Game g) {
    Map<String, String> n = new LinkedHashMap<>();
    for (VASSAL.build.module.PlayerRoster.PlayerInfo p : players()) {
      if (p.playerName == null || p.playerName.isEmpty()) continue;
      String side = p.getSide(); try { side = g.scenario.sideName.get(Side.valueOf(side)); } catch (RuntimeException ignored) { }
      n.merge(p.playerName, side == null ? "a player" : side, (x, y) -> x.equals(y) ? x : "a player");
    }
    n.putIfAbsent(m.myName(), "a player");
    for (String side : g.scenario.sideName.values()) n.remove(side);
    return n;
  }
  /** The text with each name (as a whole word) replaced by its side; longest names first. */
  static String anon(String text, Map<String, String> names) {
    List<String> keys = new ArrayList<>(names.keySet());
    keys.sort((a, b) -> b.length() - a.length());
    for (String k : keys) {
      if (k.trim().length() < 2) continue;
      text = text.replaceAll("(?<![\\p{L}\\p{N}])" + java.util.regex.Pattern.quote(k) + "(?![\\p{L}\\p{N}])", java.util.regex.Matcher.quoteReplacement(names.get(k)));
    }
    return text;
  }

  /** The log keys that end a battle. */
  static final java.util.Set<String> END = new java.util.HashSet<>(java.util.Arrays.asList("log.wins", "log.draw", "log.concedes", "log.drawMargin", "log.drawNoExit"));
  static String endLine(Game g) {
    List<ccue.engine.Msg> ms = g.logMsgs(); List<String> l = g.log();
    for (int i = Math.min(ms.size(), l.size()) - 1; i >= 0; i--) if (END.contains(ms.get(i).key)) return l.get(i);
    return null;
  }
  static String where(CCNepUEModule m, Game g) {
    if (m.opponentPresent()) return "online";
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
    if (c != null) return "against " + CCNepUEModule.BOT_NAME + ", the computer (" + c.side + ", " + c.level + ")";
    return "on one computer";
  }
  /** The game's key, as in its log's name (CCN's standard, Mark 16 Nov 2026), so every player's report of the game and its
   *  log carry the same one; before the start, the hash of the whole game as before. */
  static String key(Game g) { String k = CCNepUEModule.gameKey(g); return !k.isEmpty() ? k : TestReport.key(String.valueOf(g.scenario.code), g.encodedHistory()); }
  /** The players VASSAL knows at this table (names and sides), for taking names out of the text. */
  static List<VASSAL.build.module.PlayerRoster.PlayerInfo> players() {
    List<VASSAL.build.module.PlayerRoster.PlayerInfo> out = new ArrayList<>();
    try { for (VASSAL.build.module.PlayerRoster r : GameModule.getGameModule().getComponentsOf(VASSAL.build.module.PlayerRoster.class)) out.addAll(java.util.Arrays.asList(r.getPlayers())); } catch (RuntimeException | Error ignored) { }
    return out;
  }
  /** A picture of the battlefield as it is shown now. */
  static java.awt.image.BufferedImage picture(CCNepUEModule m) {
    JComponent board = m.panel.board();
    int w = Math.max(400, board.getWidth()), h = Math.max(300, board.getHeight());
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D g2 = im.createGraphics();
    try { board.paint(g2); } finally { g2.dispose(); }
    return im;
  }
  static File record() { return new File(AutoLog.folder("x").getParentFile(), ".test-reports.txt"); }

  /** This session's chat, line by line (VASSAL's chat window). */
  static List<String> chatLines() {
    List<String> out = new ArrayList<>();
    try {
      VASSAL.build.module.Chatter ch = GameModule.getGameModule().getChatter();
      javax.swing.text.JTextComponent pane = ccue.vassal.VassalHooks.chatPane(ch);
      if (pane == null) return out;
      javax.swing.text.Document d = pane.getDocument();
      for (String s : d.getText(0, d.getLength()).split("\\R")) { s = s.trim(); if (!s.isEmpty()) out.add(s); }
    } catch (Exception | Error ignored) { }
    return out;
  }

  // ---- comments on the last action ----

  /** The position index of the last action: turn, phase and action number (as CCN's t3.2.57). */
  static String index(Game g) { return g.historySize() == 0 ? null : "t" + g.turn() + "." + g.phase().ordinal() + "." + (g.historySize() - 1); }
  /** The last action's last log line (English, or the player's language), or null before the first. */
  static String lastAction(Game g, boolean local) {
    if (g.historySize() == 0) return null;
    List<String> l = g.log(); List<ccue.engine.Msg> ms = g.logMsgs();
    if (l.isEmpty()) return null;
    int at = l.size() - 1;
    String t = l.get(at);
    if (local && at < ms.size()) { try { t = I18n.r(g, ms.get(at)); } catch (RuntimeException e) { } }
    return t.replaceAll("<[^>]+>", "").trim();
  }

  /** The comment window (Ctrl/Cmd+J, the board's comment button, More…): core's CommentWindow (v0.15.0); into the chat as the
   *  player's line. */
  static void comment(CCNepUEModule m) {
    Game g = m.game;
    if (g == null) return;
    String idx = index(g), english = lastAction(g, false), shown = lastAction(g, true);
    ccue.ui.CommentWindow.show(SwingUtilities.getWindowAncestor(m.holder), I18n::t, ActionComments.KINDS, shown, idx, (kind, said) -> {
      String body = ActionComments.line(kind, english, said, idx);
      GameModule gm = GameModule.getGameModule();
      VASSAL.build.module.Chatter ch = gm == null ? null : gm.getChatter();
      if (ch != null) ch.send("<" + m.myName() + "> - " + body);
    });
  }

  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
}
