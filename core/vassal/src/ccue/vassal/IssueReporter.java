package ccue.vassal;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.RootPaneContainer;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameState;
import VASSAL.build.module.metadata.SaveMetaData;
import VASSAL.tools.BrowserSupport;
import VASSAL.tools.io.ZipWriter;

/**
 * Help › Report an issue…, and the Report button of the error dialog: one flow for every UE module.
 *
 * The player picks a problem or a rules question/request, writes what happened, and ticks which of the module's own
 * files go with it: this game's log and a saved game of it now (zipped together, with the debug details), and a picture
 * of the module window. Send report sends it through the report relay (fairplay-service), which opens the issue on the
 * public tracker: no GitHub account is needed.
 *
 * Only the module sends reports, and only files the module makes (Mark, 13 Dec 2026: "I don't want to entertain the
 * possibility of malicious attachments"): no GitHub form in the browser, and no files the player picks. The relay checks
 * every file again. If the report can't be sent, its files are kept in the report folder and Try again sends it later.
 *
 * Module-neutral: everything about the module comes from {@link Host}, and every word the player sees from the
 * module's i18n file (keys {@code ui.report.*}, and {@code ui.privacy.*} for the dialog's privacy note), in English
 * from {@link #EN} where the module has no word yet.
 *
 * In core from v0.12.0 (Mark, 19 Nov 2026: "move it to core then"). Relay only from v0.93.0. Rules: docs/reporting.md.
 */
public final class IssueReporter {
  /** The shared public tracker for all UE modules (issues are opened there by the relay; links to them). */
  static final String REPO = "https://github.com/RiverWanderer-Vassal/vassal-module-issues";
  static final int TRACE_CHARS = 3000;

  /** What the reporter needs from the module. */
  public interface Host {
    /** Short name used in titles, e.g. "CCM UE". */
    String shortName();
    /** Full name, as the tracker's categories list it, e.g. "Commands & Colors: Medieval UE". */
    String fullName();
    String version();
    /** No longer used (core v0.53.2). Kept so games compile unchanged; return anything. */
    default String form() { return null; }
    /** Module, VASSAL, Java and computer details. */
    String environment();
    /** Scenario name and code, or a note that no game is open. */
    String scenario();
    /** Action count, what was happening and the log's path. */
    String gameState(String context);
    /** This game's automatic log, saved up to the last action, or null. */
    File gameLog();
    /** Where report folders go (e.g. Documents/C&C Ultimate Edition for Vassal/Medieval/Reports). */
    File reportsFolder();
    boolean gameOpen();
    String text(String key, Object... args);
    Window window();
    /**
     * Debug details (CCN UE 0.1.69, Mark 5 Nov 2026): the module and computer, the decision in hand, the last log lines
     * and every action, from which the game replays exactly; null with no game open.
     */
    default String debugDetails() { return null; }
    /** The report relay's id for this module (fairplay-service MODULES, e.g. "CCMue"). Every module needs one: the relay
     *  is the only way a report goes (v0.93.0). */
    default String relayModule() { return null; }
  }

  // ---------------------------------------------------------------- words

  /** English for the keys a module may not have yet (and for words that changed when the GitHub form went). */
  public static final java.util.Map<String, String> EN = new java.util.HashMap<>();
  static {
    String[][] s = {
      { "ui.report.title", "Report an issue" },
      { "ui.report.kindProblem", "Something went wrong (a fault, crash or wrong result)" },
      { "ui.report.kindRequest", "A rules question, or something you would like added or changed" },
      { "ui.report.introSend", "Say what happened and press Send report. The report goes to the modules'' public issue tracker with the files ticked below and the debug details (every action of this game, so it can be replayed). No GitHub account is needed; you get a link to follow it. Only files the module makes can go with it. Your home folder''s name is left out of the text." },
      { "ui.report.titleLabel", "Title (optional):" },
      { "ui.report.whatHappened", "What happened? (and what you expected)" },
      { "ui.report.steps", "Steps to make it happen again (optional):" },
      { "ui.report.requestText", "Your question or request:" },
      { "ui.report.log", "Game log ({0}) and its companion files (the computer opponent''s reasons, times, chat): replays the game exactly, every roll included" },
      { "ui.report.noLog", "Game log: none for this game (automatic logging is off, or no game is open)" },
      { "ui.report.save", "Saved game: the game as it is now" },
      { "ui.report.noGame", "Saved game: no game is open" },
      { "ui.report.screenshot", "Picture of the module window" },
      { "ui.report.needText", "Please say what happened (or what you would like) first." },
      { "ui.report.send", "Send report" },
      { "ui.report.copy", "Copy details" },
      { "ui.report.cancel", "Cancel" },
      { "ui.report.sending", "Sending your report…" },
      { "ui.report.sent", "Report sent: issue {0}, {1}" },
      { "ui.report.sentLong", "Thank you: your report is issue {0} on the public tracker:\n{1}\nAnyone can follow it there, with or without a GitHub account." },
      { "ui.report.openIssue", "Open the issue" },
      { "ui.report.sendKept", "The report could not be sent ({0}). Its files are kept in {1}. Press Try again when you are back online." },
      { "ui.report.retry", "Try again" },
      { "ui.report.tooBigRelay", "{0} is larger than the report service takes ({1} MB), so it was left out." },
      { "ui.report.prepareFailed", "The files could not all be prepared: {0}" },
      { "ui.report.noRelay", "This module cannot send reports yet." },
      { "ui.bug.close", "Close" },
      { "ui.bug.autoWhat", "The module hit an error and reported it itself." },
      { "ui.bug.autoReported", "The module hit an error and reported it itself: issue {0}, {1}. Play on, or undo the last step if something looks wrong." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
    EN.put("ui.report.kindTranslation", "Translation");
    for (String[] e : TranslationReport.EN) EN.put(e[0], e[1]);
  }
  /** The module's word for key, else English. */
  static String t(Host host, String key, Object... args) {
    String v = null;
    try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key) && !v.startsWith("!")) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : java.text.MessageFormat.format(en, args);
  }

  /** Open the report dialog: thrown is null from the Help menu, the error from the error dialog. */
  public static void open(Host host, Throwable thrown, String context) { open(host, thrown, context, false, ""); }

  /**
   * The dialog with Request chosen and a title begun (e.g. "[Scenario] "): for a module's own request items, such as
   * CCN's Help › Submit (a scenario, a variation, a feature), which once opened GitHub's forms.
   */
  public static void openRequest(Host host, String titleStart) { open(host, null, null, true, titleStart == null ? "" : titleStart); }

  static void open(Host host, Throwable thrown, String context, boolean asRequest, String titleStart) {
    Window owner = host.window();
    if (host.relayModule() == null) {
      JOptionPane.showMessageDialog(owner, t(host, "ui.report.noRelay"), t(host, "ui.report.title"), JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    BufferedImage shot = capture(owner);   // before the dialog covers anything
    JDialog d = new JDialog(owner, t(host, "ui.report.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

    JRadioButton problem = new JRadioButton(t(host, "ui.report.kindProblem"), !asRequest);
    JRadioButton request = new JRadioButton(t(host, "ui.report.kindRequest"), asRequest);
    JRadioButton translation = new JRadioButton(t(host, "ui.report.kindTranslation"), false);   // TranslationReport (Mark, 20 Dec 2026)
    ButtonGroup kind = new ButtonGroup(); kind.add(problem); kind.add(request); kind.add(translation);
    if (thrown != null) { request.setEnabled(false); translation.setEnabled(false); }
    p.add(left(problem)); p.add(left(request));
    if (!"en".equals(TranslationReport.language())) p.add(left(translation));   // English is the definitive text (Mark, 22 Dec 2026)
    p.add(Box.createVerticalStrut(8));
    p.add(left(new JLabel("<html><div style='width:430px'>" + t(host, "ui.report.introSend") + "</div></html>")));
    p.add(Box.createVerticalStrut(4));
    // what is made public, with the Privacy link (docs/privacy.md, "Where it is shown")
    p.add(left(ccue.ui.PrivacyNotice.note(k -> host.text(k), "ui.privacy.reportNote", null)));
    p.add(Box.createVerticalStrut(8));
    javax.swing.JTextField title = new javax.swing.JTextField(titleStart, 36);
    javax.swing.JTextArea what = new javax.swing.JTextArea(5, 36), steps = new javax.swing.JTextArea(3, 36);
    for (javax.swing.JTextArea ta : new javax.swing.JTextArea[] { what, steps }) { ta.setLineWrap(true); ta.setWrapStyleWord(true); }
    JLabel whatLabel = new JLabel(t(host, asRequest ? "ui.report.requestText" : "ui.report.whatHappened")), stepsLabel = new JLabel(t(host, "ui.report.steps"));
    JScrollPane stepsPane = new JScrollPane(steps);
    stepsLabel.setVisible(!asRequest); stepsPane.setVisible(!asRequest);
    String lang = TranslationReport.language();
    TranslationReport.Boxes tr = new TranslationReport.Boxes(k -> t(host, k), lang);
    tr.panel.setVisible(false); p.add(left(tr.panel));
    JLabel titleLabel = new JLabel(t(host, "ui.report.titleLabel"));
    p.add(left(titleLabel)); p.add(left(title));
    p.add(Box.createVerticalStrut(4)); p.add(left(whatLabel)); p.add(left(new JScrollPane(what)));
    p.add(Box.createVerticalStrut(4)); p.add(left(stepsLabel)); p.add(left(stepsPane));
    java.awt.event.ItemListener kl = e -> {
      boolean tl = translation.isSelected(), req = request.isSelected() || tl;
      whatLabel.setText(t(host, tl ? "ui.translate.note" : req ? "ui.report.requestText" : "ui.report.whatHappened")); stepsLabel.setVisible(!req); stepsPane.setVisible(!req);
      tr.panel.setVisible(tl); titleLabel.setVisible(!tl); title.setVisible(!tl); d.pack(); };
    problem.addItemListener(kl); request.addItemListener(kl); translation.addItemListener(kl);
    p.add(Box.createVerticalStrut(12));

    // only files the module makes (Mark, 13 Dec 2026): no Add… for the player's own files
    File log = host.gameLog();
    JCheckBox cLog = new JCheckBox(log == null ? t(host, "ui.report.noLog") : t(host, "ui.report.log", log.getName()), log != null);
    cLog.setEnabled(log != null);
    JCheckBox cSave = new JCheckBox(host.gameOpen() ? t(host, "ui.report.save") : t(host, "ui.report.noGame"), host.gameOpen());
    cSave.setEnabled(host.gameOpen());
    JCheckBox cShot = new JCheckBox(t(host, "ui.report.screenshot"), shot != null);
    cShot.setEnabled(shot != null);
    p.add(left(cLog)); p.add(left(cSave)); p.add(left(cShot));

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton send = new ccue.ui.ReadableButton(t(host, "ui.report.send"));
    JButton copy = new ccue.ui.ReadableButton(t(host, "ui.report.copy"));
    JButton cancel = new ccue.ui.ReadableButton(t(host, "ui.report.cancel"));
    buttons.add(copy); buttons.add(cancel); buttons.add(send);
    send.addActionListener(e -> {
      if (translation.isSelected()) {   // the words shown and suggested, as a request the tracker's check reads
        if (!tr.filled()) { JOptionPane.showMessageDialog(d, t(host, "ui.translate.needBoth"), t(host, "ui.report.title"), JOptionPane.INFORMATION_MESSAGE); tr.shown.requestFocusInWindow(); return; }
        d.dispose();
        send(host, true, null, context, "Translation (" + TranslationReport.titlePart(lang, tr.shown.getText()) + ")",
          TranslationReport.block(lang, tr.shown.getText(), tr.suggested.getText(), what.getText()), "", cLog.isSelected() ? log : null, false, cShot.isSelected() ? shot : null);
        return;
      }
      if (what.getText().trim().isEmpty()) { JOptionPane.showMessageDialog(d, t(host, "ui.report.needText"), t(host, "ui.report.title"), JOptionPane.INFORMATION_MESSAGE); what.requestFocusInWindow(); return; }
      d.dispose();
      String tt = title.getText().trim(); if (tt.equals(titleStart.trim())) tt = titleStart.isEmpty() ? "" : titleStart.trim() + " " + firstLine(what.getText().trim(), 70);
      send(host, request.isSelected(), thrown, context, tt, what.getText().trim(), steps.getText().trim(), cLog.isSelected() ? log : null, cSave.isSelected(), cShot.isSelected() ? shot : null);
    });
    copy.addActionListener(e -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
      new java.awt.datatransfer.StringSelection(details(host, thrown, context)), null));
    cancel.addActionListener(e -> d.dispose());
    d.getRootPane().setDefaultButton(send);
    d.getContentPane().add(p, BorderLayout.CENTER);
    d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.pack();
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  private static Component left(javax.swing.JComponent c) { c.setAlignmentX(Component.LEFT_ALIGNMENT); return c; }

  /** The relay's limits (fairplay-service reports.js): at most 4 files, a zip up to 5 MB, pictures up to 2 MB. */
  static final int RELAY_FILES = 4; static final long RELAY_ZIP = 5L << 20, RELAY_PICTURE = 2L << 20;

  /**
   * Send report (docs/reporting.md): the files made (only the module's own), then the report sent through the relay,
   * which opens the issue on the tracker; no account needed. Sending runs in the background; the result comes back in a
   * message with the issue's link. If the relay can't be reached, the folder is kept and Try again sends the same report.
   */
  static void send(Host host, boolean isRequest, Throwable thrown, String context, String title, String what, String steps,
                   File log, boolean save, BufferedImage shot) {
    send(host, isRequest, thrown, context, title, what, steps, log, save, shot, null);
  }
  /**
   * An error reports itself (Mark, 19 Nov 2026: "it should have been reported on GitHub"): the same report, sent through
   * the relay at once with the game files, the debug details and a picture, no dialog first. The chat names the issue;
   * if it can't be sent, fallback runs (the error dialog, which offers the report by hand).
   */
  public static void autoSend(Host host, Throwable thrown, String context, Runnable fallback) {
    BufferedImage shot = capture(host.window());
    String what = t(host, "ui.bug.autoWhat") + (context == null ? "" : "\n" + context);
    send(host, false, thrown, context, "", what, "", host.gameLog(), host.gameOpen(), shot, fallback);
  }
  /** auto: null for a report the player sent; else an error's own report, whose failure runs auto instead of the dialogs. */
  static void send(Host host, boolean isRequest, Throwable thrown, String context, String title, String what, String steps,
                   File log, boolean save, BufferedImage shot, Runnable auto) {
    List<String> notes = new ArrayList<>();
    File dir = null; File zipFile = null; List<File> pictures = new ArrayList<>();
    try {
      dir = new File(host.reportsFolder(), new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date()));
      if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(dir.getPath());
      List<File> zipped = new ArrayList<>(); File tmpSave = null;
      if (log != null && log.isFile()) { zipped.add(log); zipped.addAll(companions(log)); }
      if (save) { tmpSave = new File(dir, "Saved game.vsav"); writeSave(tmpSave); zipped.add(tmpSave); }
      if (shot != null) pictures.add(picture(shot, dir));
      String debug = isRequest ? null : host.debugDetails();
      if (debug != null) { File dt = new File(dir, "Debug details.txt"); Files.write(dt.toPath(), debug.getBytes(StandardCharsets.UTF_8)); zipped.add(dt); }
      if (!zipped.isEmpty()) {
        zipFile = new File(dir, host.shortName().replace(' ', '-') + " game files.zip"); zip(zipped, zipFile);
        if (tmpSave != null) tmpSave.delete();
        if (zipFile.length() > RELAY_ZIP) { notes.add(t(host, "ui.report.tooBigRelay", zipFile.getName(), "5")); zipFile = null; }
      }
    } catch (Exception | LinkageError e) { notes.add(t(host, "ui.report.prepareFailed", String.valueOf(e.getMessage()))); }
    String head = "[" + host.shortName() + " " + host.version() + "] ";
    String fullTitle = head + (title.isEmpty() ? (thrown != null ? thrown.getClass().getSimpleName() + ": " : "") + firstLine(what, 80) : title);
    java.util.Map<String, String> f = new java.util.LinkedHashMap<>();
    if (isRequest) {
      f.put("request", what);
      f.put("environment", host.environment() + "\n\nScenario: " + host.scenario() + "\n" + host.gameState(null));
    } else {
      f.put("what-happened", what); if (!steps.isEmpty()) f.put("steps", steps);
      f.put("scenario", host.scenario()); f.put("environment", host.environment()); f.put("game-state", host.gameState(context));
      if (thrown != null) f.put("error", trace(thrown, 11000));
      String debug = host.debugDetails(); if (debug != null) f.put("debug", debug.length() > 39000 ? debug.substring(0, 39000) + "\n… (the rest is in the zip)" : debug);
    }
    String home = System.getProperty("user.home");
    if (home != null && home.length() > 1) f.replaceAll((k, v) -> v == null ? null : v.replace(home, "~"));   // the tracker is public
    List<ccue.vassal.ReportRelay.Attachment> att = new ArrayList<>();
    try {
      if (zipFile != null) att.add(new ccue.vassal.ReportRelay.Attachment(zipFile.getName(), Files.readAllBytes(zipFile.toPath())));
      for (File pic : pictures) if (att.size() < RELAY_FILES) att.add(new ccue.vassal.ReportRelay.Attachment(pic.getName(), Files.readAllBytes(pic.toPath())));
    } catch (IOException e) { notes.add(t(host, "ui.report.prepareFailed", String.valueOf(e.getMessage()))); }
    deliver(host, isRequest ? "request" : "problem", fullTitle, f, att, notes, dir, auto);
  }

  /** Sends a prepared report in the background; a failure offers Try again with the same report (never a GitHub form). */
  static void deliver(Host host, String kind, String fullTitle, java.util.Map<String, String> f, List<ccue.vassal.ReportRelay.Attachment> att,
                      List<String> notes, File folder, Runnable auto) {
    GameModule gm = GameModule.getGameModule();
    if (gm != null && auto == null) gm.warn(t(host, "ui.report.sending"));
    Thread th = new Thread(() -> {
      ccue.vassal.ReportRelay.Result res = null; String err = null;
      try { res = ccue.vassal.ReportRelay.send(host.relayModule(), kind, fullTitle, f, att); }
      catch (ccue.vassal.ReportRelay.Failed x) { err = x.status == 0 ? x.getMessage() : x.status + ": " + x.getMessage(); }
      final ccue.vassal.ReportRelay.Result r = res; final String why = err;
      javax.swing.SwingUtilities.invokeLater(() -> {
        GameModule g2 = GameModule.getGameModule();
        if (auto != null) {   // an error's own report: a line in the chat, or the error dialog if it could not go
          if (r != null) { if (g2 != null) g2.warn(t(host, "ui.bug.autoReported", "#" + r.issue, r.url != null ? r.url : REPO + "/issues/" + r.issue)); }
          else auto.run();
          return;
        }
        if (r != null) {
          String url = r.url != null ? r.url : REPO + "/issues/" + r.issue;
          if (g2 != null) g2.warn(t(host, "ui.report.sent", "#" + r.issue, url));
          String[] o = { t(host, "ui.report.openIssue"), t(host, "ui.bug.close") };
          int c = JOptionPane.showOptionDialog(host.window(), t(host, "ui.report.sentLong", "#" + r.issue, url) + (notes.isEmpty() ? "" : "\n\n" + String.join("\n", notes)),
            t(host, "ui.report.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, o, o[0]);
          if (c == 0) BrowserSupport.openURL(url);
        } else {
          String msg = t(host, "ui.report.sendKept", why, folder == null ? "-" : folder.getAbsolutePath());
          if (g2 != null) g2.warn(msg);
          String[] o = { t(host, "ui.report.retry"), t(host, "ui.bug.close") };
          int c = JOptionPane.showOptionDialog(host.window(), msg, t(host, "ui.report.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, o, o[0]);
          if (c == 0) deliver(host, kind, fullTitle, f, att, notes, folder, null);
        }
      });
    }, "report relay");
    th.setDaemon(true); th.start();
  }
  /** The screenshot for the relay: PNG, or JPEG if the PNG is over the relay's 2 MB. */
  static File picture(BufferedImage shot, File dir) throws IOException {
    File s = unique(new File(dir, "Screenshot.png")); ImageIO.write(shot, "png", s);
    if (s.length() <= RELAY_PICTURE) return s;
    File j = unique(new File(dir, "Screenshot.jpg"));
    BufferedImage rgb = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB); rgb.getGraphics().drawImage(shot, 0, 0, null);
    ImageIO.write(rgb, "jpg", j); s.delete(); return j;
  }
  static String firstLine(String s, int n) { String l = s.split("\\R", 2)[0].trim(); return l.length() <= n ? l : l.substring(0, n - 1) + "…"; }

  public static String details(Host host, Throwable thrown, String context) {
    return "[" + host.shortName() + " " + host.version() + "]\n" + host.environment() + "\n\nScenario: " + host.scenario()
      + "\n" + host.gameState(context) + (thrown == null ? "" : "\n\n" + trace(thrown, Integer.MAX_VALUE))
      + (host.debugDetails() == null ? "" : "\n\n" + host.debugDetails());
  }

  /** The module window as the player sees it (painted, so no screen-recording permission is needed). */
  static BufferedImage capture(Window w) {
    try {
      if (!(w instanceof RootPaneContainer) || w.getWidth() <= 0 || w.getHeight() <= 0) return null;
      javax.swing.JRootPane rp = ((RootPaneContainer) w).getRootPane();
      BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics();
      rp.paint(g);
      g.dispose();
      return im;
    } catch (RuntimeException | LinkageError e) { return null; }
  }

  /**
   * A saved game of the game as it is now, written as VASSAL's Save Game writes it, without changing the game's own
   * save file or VASSAL's "saved" state (GameState.saveGame(File) would mark the game as saved to this copy).
   */
  static void writeSave(File f) throws Exception {
    GameState gs = GameModule.getGameModule().getGameState();
    String s = VassalHooks.saveString(gs);
    if (s == null) throw new IllegalStateException("Vassal's saveString is not available");
    Object prompt = GameModule.getGameModule().getPrefs().getValue(SaveMetaData.PROMPT_LOG_COMMENT);
    SaveMetaData meta;
    try { GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, Boolean.FALSE); meta = new SaveMetaData(); }
    finally { if (prompt != null) GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, prompt); }
    ZipWriter zw = new ZipWriter(f);
    try {
      try (OutputStream out = GameState.compressSavedGame(new BufferedOutputStream(zw.write(GameState.SAVEFILE_ZIP_ENTRY)))) {
        out.write(s.getBytes(StandardCharsets.UTF_8));
      }
      meta.save(zw);
    } finally { zw.close(); }
  }

  /**
   * The log's companion files that go with it (Mark, 18 Dec 2026: the computer opponent's reasons must reach the bot's
   * developers): the files beside the log named after it, of a {@link TestReport#reportFile} kind, such as
   * "&lt;game&gt;.why" (the computer's reasons for each of its choices), ".times", ".seats", ".undo" and " chat.txt", as a
   * test report carries them; never the v4 copy, the film, pictures or a kept report. When the log is a session of a game
   * in the game's own folder ("&lt;game&gt;/&lt;game&gt;-2.vlog", a game opened again to play on), the game's earlier sessions
   * and their companions go too: the computer's reasons are in the session it played. This session's files first, then
   * the others; within {@link TestReport#ZIP_LIMIT} with the log, so the zip stays under the relay's limit.
   */
  static List<File> companions(File log) {
    List<File> out = new ArrayList<>();
    File dir = log.getParentFile();
    File[] in = dir == null ? null : dir.listFiles();
    if (in == null) return out;
    java.util.Arrays.sort(in);
    String base = LogNames.beside(log, "").getName(), game = dir.getName();
    boolean ownFolder = base.equals(game) || base.matches(java.util.regex.Pattern.quote(game) + "-\\d+");
    List<File> later = new ArrayList<>();
    for (File f : in) {
      String n = f.getName();
      if (!f.isFile() || f.equals(log) || !TestReport.reportFile(n)) continue;
      if (named(n, base)) out.add(f);
      else if (ownFolder && named(n, game)) later.add(f);   // an earlier session of the same game
    }
    out.addAll(later);
    long total = log.length();
    List<File> kept = new ArrayList<>();
    for (File f : out) if (total + f.length() <= TestReport.ZIP_LIMIT) { kept.add(f); total += f.length(); }
    return kept;
  }
  /** Is n a file of the game or session named base: "G1.why", "G1 chat.txt", "G1-2.vlog"; not another game's "G10.vlog". */
  static boolean named(String n, String base) {
    if (!n.startsWith(base) || n.length() == base.length()) return false;
    char next = n.charAt(base.length());
    return next == '.' || next == ' ' || next == '_' || (next == '-' && n.length() > base.length() + 1 && Character.isDigit(n.charAt(base.length() + 1)));
  }

  static void zip(List<File> files, File z) throws IOException {
    try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(z.toPath()))) {
      List<String> names = new ArrayList<>();
      for (File f : files) {
        String n = f.getName(); int k = 2;
        while (names.contains(n)) n = f.getName().replaceFirst("(\\.[^.]*)?$", " (" + (k++) + ")$1");
        names.add(n);
        out.putNextEntry(new ZipEntry(n));
        out.write(TestReport.scrub(n, Files.readAllBytes(f.toPath())));   // the players' VASSAL passwords out of game files (fair-play.md rule 11), the home folder out of text files
        out.closeEntry();
      }
    }
  }

  static File unique(File f) {
    if (!f.exists()) return f;
    String n = f.getName(), base = n.replaceFirst("\\.[^.]*$", ""), ext = n.substring(base.length());
    for (int k = 2; ; k++) { File t = new File(f.getParentFile(), base + " (" + k + ")" + ext); if (!t.exists()) return t; }
  }

  public static String trace(Throwable thrown, int max) {
    StringWriter w = new StringWriter();
    thrown.printStackTrace(new PrintWriter(w));
    String s = w.toString();
    return s.length() <= max ? s : s.substring(0, max) + "\n…";
  }

  static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

  private IssueReporter() { }
}
