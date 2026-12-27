package ccue.vassal;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.MessageFormat;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * The test-report prompt (docs/reporting.md, "Test reports and comments"; Mark, 6 Dec 2026: "no github account required is
 * the requirement"; "give the player a one stop shop. prompt to report to github when they close a game or the game
 * crashes. Except games that end normally (close) with no actions taken. at that point report everything logged in a
 * single github issue (test report)"; "this should be a prompt - with opportunity to enter email address ... and any
 * summary / further comments on the play test. The report should go automatically if the player confirms"; and "once one
 * player per game reports, stop prompting").
 *
 * <p>When it is offered ({@link Reason}): when a game with actions taken in it this session is closed (File › Close, a
 * new game or log opened, Vassal quit), over ({@code OVER}) or before its end ({@code CLOSED}); never at the moment the
 * game ends (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself"); when the module hits an error in a
 * game in play ({@code CRASH}, from the game's error handler, in place of the error dialog); and at the next start when
 * Vassal died before any of those could ask ({@code LAST_RUN}, from a marker the game's first action leaves in its logs
 * folder). Never twice for one game: not once this computer sent or declined it, and not once any player's computer has
 * sent it (the relay's check by the game's key, {@link ReportRelay#reported}); with the relay unreachable it is offered.
 *
 * <p>The prompt: what happened and what goes, a box for the player's summary and further comments (sent as the report's
 * Summary, above the automatic one), an optional email (remembered on this computer as {@link Feedback}'s, sent privately,
 * never in the issue), the privacy line, and <b>Send</b> (goes at once; the prompt says Sending… and closes when the issue
 * is open) or <b>Not now</b>. Modal, so a closing game or a quitting Vassal waits for the answer and the send.
 *
 * <p>The game's part ({@link Host}): whether reports are wanted (its Game set-up preference, its harness switch, not an
 * observer), the report itself ({@link Draft}: title ending "#key", fields, the game's files read now, the picture), its
 * logs folder, a chat line, and its words (else {@link #EN}). It calls {@link #acted} after each action played here,
 * {@link #offer} at the close (in {@code setup(false)}, after its logs are written: {@code OVER} when the game had ended,
 * else {@code CLOSED}) and from its error handler, and {@link #startUp} once the module is open.
 */
public final class TestReportPrompt {
  private TestReportPrompt() {}

  /** Why the report is offered. */
  public enum Reason { OVER, CLOSED, CRASH, LAST_RUN }

  /** What the prompt needs from the game. */
  public interface Host {
    /** The relay's id for the module (fairplay-service MODULES), e.g. "CCNue". */
    String relayModule();
    /** Reports are wanted here: the Game set-up preference on, no harness switch, a player (not an observer). */
    boolean wanted();
    /** The report of the game in play, built now on the event thread (its files read now); null when there is nothing to
     *  report (no game, a log being stepped through, no action). */
    Draft draft(Reason why);
    /** The module's logs folder (the record of reports sent and the marker of a game in play live there). */
    File logsFolder();
    /** The window the prompt sits over. */
    Window window();
    /** A line in the chat (the issue sent, or where the report was kept); may do nothing with no game. */
    void chat(String line);
    /** The game's words for a key, or null (or the key) when it has none: {@link #EN} then. */
    String text(String key, Object... args);
    /** Module, Vassal, Java and computer details (for a report found at the next start). */
    String environment();
  }

  /** One game's report, as the game builds it. */
  public static final class Draft {
    /** The game's key (six hex digits), the end of the title as "#key". */
    public String key;
    /** "[CCN UE 0.1.327] Test report: Bailén (S101) #a1b2c3". */
    public String title;
    /** what-happened (the automatic summary), comments, scenario, environment, game-state, debug: as the relay's TEST_FIELDS. */
    public Map<String, String> fields = new LinkedHashMap<>();
    /** The game's files by name (its log, chat, battle log, undo record...), read now, scrubbed at the send. */
    public Map<String, byte[]> files = new LinkedHashMap<>();
    /** A picture of the battlefield (JPEG), or null. */
    public byte[] picture;
    /** Where the report is kept when it can't be sent. */
    public File keepAt;
    /** The scenario's name as the prompt shows it. */
    public String scenario;
  }

  // ---------------------------------------------------------------- words

  /** English for every key. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.testPrompt.title", "Send a test report?" },
      { "ui.testPrompt.over", "You are closing a game that is over." },
      { "ui.testPrompt.closed", "You are closing the game before its end." },
      { "ui.testPrompt.crash", "The module has hit an error." },
      { "ui.testPrompt.lastRun", "Vassal closed during your last game ({0}), before it ended." },
      { "ui.testPrompt.ask", "Send a test report of the game to the module''s developers? Everything logged goes as one issue on the public tracker, and no GitHub account is needed: the Vassal log, the chat with every #comment, the battle log, the undo record and the debug details{0}. Players'' names are left out of the issue, and the game files are kept privately for the developers." },
      { "ui.testPrompt.withError", ", with the error''s details" },
      { "ui.testPrompt.summary", "Your summary and any further comments on the play test (optional):" },
      { "ui.testPrompt.off", "You can turn test reports off in the module''s preferences (Game set-up)." },
      { "ui.testPrompt.send", "Send" },
      { "ui.testPrompt.notNow", "Not now" },
      { "ui.testPrompt.sending", "Sending the test report…" },
      { "ui.testPrompt.sent", "Test report sent: issue {0} on the tracker ({1})." },
      { "ui.testPrompt.joined", "Test report sent: it joins the game''s issue on the tracker." },
      { "ui.testPrompt.failed", "The test report could not be sent ({0}). It is kept as {1}." },
      { "ui.testPrompt.close", "Close" },
      { "ui.testPrompt.queued", "No connection to the report service just now ({0}): your test report is kept on this computer and goes by itself the next time the module is online." },
      { "ui.testPrompt.sentLater", "Your test report of {0}, kept while the module was offline, has been sent: issue {1} on the tracker ({2})." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  static Host host;
  /** The game's text for a key, or the English (the email's words are {@link Feedback}'s). */
  public static String t(String key, Object... args) {
    String v = null;
    if (host != null) try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.containsKey(key) ? EN.get(key) : Feedback.EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : MessageFormat.format(en, args);
  }

  // ---------------------------------------------------------------- once per game

  /** Games acted in this session (actions played here): only these are offered at a close or after an error. */
  static final Set<String> ACTED = Collections.synchronizedSet(new HashSet<>());
  /** Games sent or declined this session (also: found reported by another player): never offered again. */
  static final Set<String> DONE = Collections.synchronizedSet(new HashSet<>());
  /** The error that last offered a game's report, by key: its trace goes with a later report of the game too. */
  static final Map<String, String> ERRORS = Collections.synchronizedMap(new HashMap<>());
  private static volatile boolean open;

  /** Has an action been played here in this game this session? (A game checks before building what {@link #acted} takes.) */
  public static boolean actedIn(String key) { return key != null && ACTED.contains(key); }

  /** The record of reports sent from this computer (a line "key TAB issue TAB time"), as before. */
  public static File record(Host h) { return new File(h.logsFolder(), ".test-reports.txt"); }
  /** The marker of a game in play: written at its first action here, removed when its report is offered or it closes. */
  public static File marker(Host h) { return new File(h.logsFolder(), ".test-report-pending.txt"); }

  /**
   * An action was played here in the game with this key (call after each, live play only, never for a log being stepped
   * through). The first one in a session marks the game as acted in, and leaves the marker that offers its report at the
   * next start if Vassal dies before the game ends or closes. Cheap after the first: nothing is written again.
   * @param log the game's log file (its files are named after it), or null
   */
  public static void acted(Host h, String key, String title, String scenario, File log) {
    if (h == null || key == null || key.isEmpty() || ACTED.contains(key)) return;
    host = h;
    if (!safeBool(h::wanted)) return;
    ACTED.add(key);
    String env = safe(h::environment);
    Thread t = new Thread(() -> writeMarker(h, key, title, scenario, env, log), "ccue test report marker");
    t.setDaemon(true); t.start();
  }

  static void writeMarker(Host h, String key, String title, String scenario, String env, File log) {
    try {
      File m = marker(h);
      if (m.getParentFile() != null) m.getParentFile().mkdirs();
      StringBuilder b = new StringBuilder();
      b.append("key\t").append(key).append('\n');
      b.append("title\t").append(one(title)).append('\n');
      b.append("scenario\t").append(one(scenario)).append('\n');
      if (log != null) { b.append("folder\t").append(one(log.getParent())).append('\n'); b.append("base\t").append(one(LogNames.beside(log, "").getName())).append('\n'); }
      b.append("environment\t").append(one(env)).append('\n');
      Files.write(m.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
    } catch (Exception | LinkageError ignored) { }
  }
  /** A value on one line: backslash and newline escaped, tabs as spaces. */
  static String one(String s) { return s == null ? "" : s.replace("\r", "").replace("\\", "\\\\").replace("\n", "\\n").replace("\t", " "); }
  static String unone(String s) {
    if (s == null) return "";
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < s.length()) { char n = s.charAt(++i); b.append(n == 'n' ? '\n' : n); } else b.append(c);
    }
    return b.toString();
  }

  /** The marker's lines, or null with none. */
  static Map<String, String> readMarker(Host h) {
    try {
      File m = marker(h);
      if (!m.isFile()) return null;
      Map<String, String> v = new LinkedHashMap<>();
      for (String l : Files.readAllLines(m.toPath(), StandardCharsets.UTF_8)) { int i = l.indexOf('\t'); if (i > 0) v.put(l.substring(0, i), l.substring(i + 1)); }
      return v.get("key") == null ? null : v;
    } catch (Exception e) { return null; }
  }
  /** Removes the marker when it names this game (or any game, key null). */
  static void clearMarker(Host h, String key) {
    try { Map<String, String> v = readMarker(h); if (v != null && (key == null || key.equals(v.get("key")))) Files.deleteIfExists(marker(h).toPath()); } catch (Exception ignored) { }
  }
  /** The game closed with nothing to report (no action taken): its marker goes. Call from the game's close. */
  public static void forget(Host h, String key) {
    if (h == null) return;
    Thread t = new Thread(() -> clearMarker(h, key), "ccue test report marker"); t.setDaemon(true); t.start();
  }

  // ---------------------------------------------------------------- offering

  /**
   * Offers the game's report, on the event thread, at once (modal: the closing game, or a quitting Vassal, waits for the
   * answer and the send), after a check of at most three and a half seconds that no player has sent it. Only for a game
   * with actions taken in it here this session.
   * @param error the error that offered it (CRASH), or null
   * @return true when the prompt was (or will be) shown; false when there was nothing to offer (the game's error handler
   *         then shows its own error dialog)
   */
  public static boolean offer(Host h, Reason why, Throwable error) {
    if (h == null) return false;
    host = h;
    if (open || !safeBool(h::wanted)) return false;
    Draft d;
    try { d = h.draft(why); } catch (RuntimeException | LinkageError e) { return false; }
    if (d == null || d.key == null || d.key.isEmpty()) return false;
    if (why != Reason.LAST_RUN && !ACTED.contains(d.key)) return false;   // "with no actions taken"
    if (error != null) ERRORS.put(d.key, IssueReporter.trace(error, 11000));
    if (DONE.contains(d.key)) return false;
    if (why != Reason.LAST_RUN) {
      Integer issue = within(() -> alreadySent(h, d.key), 3500);
      if (issue != null && issue >= 0) { settled(h, d.key); return false; }
      ask(h, why, d);
      return true;
    }
    return false;
  }

  /** At start-up: the game Vassal closed under last time, offered now (when its marker is there, its files are, and no
   *  player has sent it). Call once the module's window is up (after any first-run notices). */
  public static void startUp(Host h) {
    if (h == null) return;
    host = h;
    startRetrying(h);   // reports approved while offline go first, whatever the preference now says (they were approved)
    if (!safeBool(h::wanted)) return;
    Thread t = new Thread(() -> {
      Map<String, String> v = readMarker(h);
      if (v == null) return;
      String key = v.get("key");
      if (ACTED.contains(key)) return;   // that game is open again, in play
      Draft d = fromMarker(v);
      if (d.files.isEmpty() || alreadySent(h, key) >= 0) { clearMarker(h, key); return; }
      SwingUtilities.invokeLater(() -> { if (!open && !DONE.contains(key) && !ACTED.contains(key)) ask(h, Reason.LAST_RUN, d); });
    }, "ccue test report at start");
    t.setDaemon(true); t.start();
  }

  /** The report of a game found by its marker: its files from its folder, the details the marker kept. */
  static Draft fromMarker(Map<String, String> v) {
    Draft d = new Draft();
    d.key = v.get("key");
    d.title = unone(v.getOrDefault("title", ""));
    if (!d.title.trim().endsWith("#" + d.key)) d.title = (d.title + " #" + d.key).trim();
    d.scenario = unone(v.getOrDefault("scenario", ""));
    d.fields.put("what-happened", "Vassal closed during the game, before it ended or was closed (the module offered this report at its next start).");
    d.fields.put("scenario", d.scenario);
    d.fields.put("environment", unone(v.getOrDefault("environment", "")));
    String folder = unone(v.get("folder")), base = unone(v.get("base"));
    if (!folder.isEmpty() && !base.isEmpty()) {
      File[] in = new File(folder).listFiles();
      long total = 0;
      if (in != null) {
        java.util.Arrays.sort(in);
        for (File f : in) {
          if (!f.isFile() || !f.getName().startsWith(base) || !TestReport.reportFile(f.getName())) continue;
          if (total + f.length() > TestReport.ZIP_LIMIT) continue;
          try { d.files.put(f.getName(), Files.readAllBytes(f.toPath())); total += f.length(); } catch (Exception ignored) { }
        }
      }
      d.keepAt = new File(folder, base + " test report.zip");
    }
    return d;
  }

  /** The issue a game's report went to (from this computer's record or any player's, by the relay), or -1 when not sent
   *  (or the relay can't say). */
  static int alreadySent(Host h, String key) {
    if (TestReport.sent(record(h), key)) return 0;
    try { return ReportRelay.reported(h.relayModule(), key); } catch (ReportRelay.Failed f) { return -1; }
  }
  /** Sent (here or elsewhere) or declined: never offered again, and its marker goes. */
  static void settled(Host h, String key) { DONE.add(key); forget(h, key); }

  /** Runs job in the background and waits at most ms for it (the event thread keeps working only through a modal dialog's
   *  own loop, so the wait is kept short); null when it took longer or failed. */
  static <T> T within(Callable<T> job, long ms) {
    FutureTask<T> f = new FutureTask<>(job);
    Thread t = new Thread(f, "ccue test report check"); t.setDaemon(true); t.start();
    try { return f.get(ms, TimeUnit.MILLISECONDS); } catch (Exception e) { return null; }
  }

  // ---------------------------------------------------------------- the prompt

  /** The prompt (modal; event thread). */
  static void ask(Host h, Reason why, Draft d) {
    if (open) return;
    open = true;
    try { dialog(h, why, d).setVisible(true); }
    catch (RuntimeException | LinkageError e) { e.printStackTrace(); }
    finally { open = false; }
  }

  /** The prompt's window, built (not shown): tests take a picture of it. */
  static JDialog dialog(Host h, Reason why, Draft d) {
    Window owner = safe(h::window);
    JDialog dlg = new JDialog(owner, t("ui.testPrompt.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    dlg.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(BorderFactory.createEmptyBorder(14, 16, 8, 16));
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
    c.insets = new Insets(0, 0, 6, 0);
    String head = why == Reason.OVER ? t("ui.testPrompt.over") : why == Reason.CLOSED ? t("ui.testPrompt.closed")
        : why == Reason.CRASH ? t("ui.testPrompt.crash") : t("ui.testPrompt.lastRun", d.scenario == null || d.scenario.isEmpty() ? "#" + d.key : d.scenario);
    JLabel hl = wrapped("<b>" + esc(head) + "</b>");
    hl.setFont(hl.getFont().deriveFont(Font.PLAIN, hl.getFont().getSize2D() + 1f));
    p.add(hl, c);
    c.gridy++; c.insets = new Insets(0, 0, 10, 0);
    boolean withError = why == Reason.CRASH || ERRORS.containsKey(d.key);
    p.add(wrapped(esc(t("ui.testPrompt.ask", withError ? t("ui.testPrompt.withError") : ""))), c);
    c.gridy++; c.insets = new Insets(0, 0, 4, 0);
    p.add(wrapped(esc(t("ui.testPrompt.summary"))), c);
    JTextArea summary = new JTextArea(5, 44); summary.setLineWrap(true); summary.setWrapStyleWord(true);
    c.gridy++; c.fill = GridBagConstraints.BOTH; c.weighty = 1; c.insets = new Insets(0, 0, 8, 0);
    p.add(new JScrollPane(summary), c);
    c.gridy++; c.fill = GridBagConstraints.HORIZONTAL; c.weighty = 0; c.gridwidth = 1; c.weightx = 0; c.insets = new Insets(0, 0, 2, 8);
    p.add(new JLabel(t("ui.feedback.email")), c);
    JTextField email = new JTextField(Feedback.rememberedEmail(), 26);
    c.gridx = 1; c.weightx = 1; c.insets = new Insets(0, 0, 2, 0); p.add(email, c);
    c.gridx = 0; c.gridy++; c.gridwidth = 2; c.insets = new Insets(0, 0, 6, 0);
    JLabel en = wrapped(esc(t("ui.feedback.emailNote"))); en.setFont(en.getFont().deriveFont(en.getFont().getSize2D() - 1f)); p.add(en, c);
    c.gridy++; JLabel off = wrapped(esc(t("ui.testPrompt.off"))); off.setFont(off.getFont().deriveFont(off.getFont().getSize2D() - 1f)); p.add(off, c);
    c.gridy++; p.add(ccue.ui.PrivacyNotice.note(k -> t(k), "ui.privacy.reportNote", null), c);
    c.gridy++; JLabel status = wrapped(""); p.add(status, c);

    JButton send = new ccue.ui.ReadableButton(t("ui.testPrompt.send")), later = new ccue.ui.ReadableButton(t("ui.testPrompt.notNow"));
    send.setFont(send.getFont().deriveFont(Font.BOLD));
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(later); buttons.add(send);
    dlg.getRootPane().setDefaultButton(send);
    Runnable decline = () -> { settled(h, d.key); dlg.dispose(); };
    later.addActionListener(e -> decline.run());
    dlg.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosing(java.awt.event.WindowEvent e) { if (later.isEnabled()) decline.run(); }
      @Override public void windowOpened(java.awt.event.WindowEvent e) { summary.requestFocusInWindow(); }
    });
    send.addActionListener(e -> {
      if (!Feedback.emailOk(email.getText())) { status.setText(html(esc(t("ui.feedback.badEmail")))); return; }
      Feedback.rememberEmail(email.getText());
      send.setEnabled(false); later.setEnabled(false); summary.setEditable(false); email.setEditable(false);
      status.setText(html("<i>" + esc(t("ui.testPrompt.sending")) + "</i>"));
      dlg.pack();
      String said = summary.getText().trim(), mail = email.getText().trim();
      Thread th = new Thread(() -> {
        String line; boolean ok;
        try {
          ReportRelay.Result r = send(h, why, d, said, mail);
          TestReport.record(record(h), d.key, r.issue);
          line = r.issue <= 0 ? t("ui.testPrompt.joined") : t("ui.testPrompt.sent", "#" + r.issue, r.url == null ? IssueReporter.REPO + "/issues/" + r.issue : r.url);
          ok = true;
        } catch (ReportRelay.Failed f) {
          // approved but no connection: kept, and sent by itself at the next connection (Mark, 6 Dec 2026: "leave it
          // pending for the next network connect, if approved")
          if (retryable(f) && pend(h, why, d, said, mail)) { line = t("ui.testPrompt.queued", reason(f)); ok = true; startRetrying(h); }
          else {
            String kept = keep(d, why, said);
            line = t("ui.testPrompt.failed", reason(f), kept == null ? "-" : kept);
            ok = false;
          }
        }
        String l = line; boolean sent = ok;
        SwingUtilities.invokeLater(() -> {
          settled(h, d.key);
          try { h.chat(l); } catch (RuntimeException ignored) { }
          if (sent) { dlg.dispose(); return; }
          // not sent: say so and where it was kept, with Close (the chat may be closing with the game)
          status.setText(html(esc(l)));
          buttons.removeAll(); JButton close = new ccue.ui.ReadableButton(t("ui.testPrompt.close")); close.addActionListener(x -> dlg.dispose());
          buttons.add(close); later.setEnabled(true); dlg.pack();
        });
      }, "ccue test report");
      th.setDaemon(true); th.start();
    });
    dlg.getContentPane().add(p, BorderLayout.CENTER); dlg.getContentPane().add(buttons, BorderLayout.SOUTH);
    dlg.pack(); dlg.setMinimumSize(new Dimension(520, dlg.getHeight())); dlg.setLocationRelativeTo(owner);
    return dlg;
  }

  /** The report as it goes: the player's summary above the automatic one, why it was offered, the error's trace. */
  static Map<String, String> fields(Reason why, Draft d, String said) {
    Map<String, String> f = new LinkedHashMap<>(d.fields);
    String auto = f.getOrDefault("what-happened", "");
    StringBuilder w = new StringBuilder();
    if (said != null && !said.isEmpty()) w.append("**The player's summary:**\n\n").append(said).append("\n\n**From the module:**\n\n");
    w.append(auto);
    w.append(auto.endsWith("\n") || auto.isEmpty() ? "" : "\n").append("Offered: ").append(offered(why));
    f.put("what-happened", w.toString());
    String err = ERRORS.get(d.key);
    if (err != null) f.put("error", err);
    return f;
  }
  static String offered(Reason why) {
    switch (why) {
      case OVER: return "when the finished game was closed";
      case CLOSED: return "when the game was closed before its end";
      case CRASH: return "after an error in the module";
      default: return "at the next start, after Vassal closed during the game";
    }
  }

  static ReportRelay.Result send(Host h, Reason why, Draft d, String said, String email) throws ReportRelay.Failed {
    Map<String, String> f = fields(why, d, said);
    byte[] zip;
    try { zip = TestReport.zip(null, null, extras(d, f)); } catch (Exception e) { zip = null; }
    return TestReport.send(h.relayModule(), d.title, f, email, zip, d.picture);
  }
  /** The zip's entries: the game's files, the debug details, the error's details. */
  static Map<String, byte[]> extras(Draft d, Map<String, String> f) {
    Map<String, byte[]> x = new LinkedHashMap<>(d.files);
    if (f.get("debug") != null) x.put("debug details.txt", f.get("debug").getBytes(StandardCharsets.UTF_8));
    if (f.get("error") != null) x.put("error details.txt", f.get("error").getBytes(StandardCharsets.UTF_8));
    return x;
  }
  static String keep(Draft d, Reason why, String said) {
    try { Map<String, String> f = fields(why, d, said); return TestReport.keep(d.keepAt, d.title, f, TestReport.zip(null, null, extras(d, f)), d.picture); }
    catch (Exception e) { return null; }
  }

  // ---------------------------------------------------------------- reports waiting for a connection

  /** Approved reports that could not go for want of a connection, one zip each (the report's text, the player's summary
   *  and email, its game files and picture), in the logs folder; sent by themselves at the next connection. */
  public static File outbox(Host h) { return new File(h.logsFolder(), ".test-reports-to-send"); }
  /** How often a waiting report is tried again while the module runs. */
  static long retryMs = 10 * 60 * 1000L;
  private static Thread retrier;

  /** Worth trying again later: no connection or no answer (0), the service busy or down (5xx), its daily cap (429). */
  static boolean retryable(ReportRelay.Failed f) { return f.status == 0 || f.status == 429 || f.status >= 500; }
  static String reason(ReportRelay.Failed f) { return f.status == 0 ? String.valueOf(f.getMessage()) : f.status + ": " + f.getMessage(); }

  /** Keeps an approved report to send later; false if it could not be written. */
  static boolean pend(Host h, Reason why, Draft d, String said, String email) {
    try {
      Map<String, String> f = fields(why, d, said);
      byte[] zip = TestReport.zip(null, null, extras(d, f));
      java.util.Properties p = new java.util.Properties();
      p.setProperty("module", h.relayModule()); p.setProperty("key", d.key); p.setProperty("title", d.title);
      p.setProperty("scenario", d.scenario == null ? "" : d.scenario);
      if (email != null && !email.isEmpty()) p.setProperty("email", email);
      for (Map.Entry<String, String> e : f.entrySet()) if (e.getValue() != null) p.setProperty("field." + e.getKey(), e.getValue());
      File dir = outbox(h); dir.mkdirs();
      File out = new File(dir, d.key + ".zip"), part = new File(dir, d.key + ".zip.partial");
      try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(part))) {
        z.putNextEntry(new java.util.zip.ZipEntry("report.properties")); p.store(z, "a test report waiting for a connection"); z.closeEntry();
        if (zip != null) { z.putNextEntry(new java.util.zip.ZipEntry("game files.zip")); z.write(zip); z.closeEntry(); }
        if (d.picture != null) { z.putNextEntry(new java.util.zip.ZipEntry("battlefield.jpg")); z.write(d.picture); z.closeEntry(); }
      }
      Files.move(part.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      return true;
    } catch (Exception | LinkageError e) { return false; }
  }

  /** Tries every waiting report once; each sent is recorded, taken out and named in the chat. Off the event thread.
   *  Stops at the first one the network refuses (the rest wait with it). Returns how many are still waiting. */
  static int sendWaiting(Host h) {
    File[] all = outbox(h).listFiles((dir, n) -> n.endsWith(".zip"));
    if (all == null) return 0;
    java.util.Arrays.sort(all);
    int left = all.length;
    for (File f : all) {
      java.util.Properties p = new java.util.Properties(); byte[] zip = null, pic = null;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        java.util.zip.ZipEntry e = z.getEntry("report.properties");
        if (e == null) throw new java.io.IOException("no report.properties");
        try (java.io.InputStream in = z.getInputStream(e)) { p.load(in); }
        e = z.getEntry("game files.zip"); if (e != null) try (java.io.InputStream in = z.getInputStream(e)) { zip = in.readAllBytes(); }
        e = z.getEntry("battlefield.jpg"); if (e != null) try (java.io.InputStream in = z.getInputStream(e)) { pic = in.readAllBytes(); }
      } catch (Exception x) { f.renameTo(new File(f.getPath() + ".unreadable")); left--; continue; }
      Map<String, String> fields = new LinkedHashMap<>();
      for (String n : new java.util.TreeSet<>(p.stringPropertyNames())) if (n.startsWith("field.")) fields.put(n.substring(6), p.getProperty(n));
      String key = p.getProperty("key", ""), title = p.getProperty("title", "");
      try {
        ReportRelay.Result r = TestReport.send(p.getProperty("module", h.relayModule()), title, fields, p.getProperty("email"), zip, pic);
        TestReport.record(record(h), key, r.issue);
        f.delete(); left--;
        String game = p.getProperty("scenario", "").isEmpty() ? title : p.getProperty("scenario");
        String line = t("ui.testPrompt.sentLater", game, "#" + r.issue, r.url == null ? IssueReporter.REPO + "/issues/" + r.issue : r.url);
        SwingUtilities.invokeLater(() -> { try { h.chat(line); } catch (RuntimeException ignored) { } });
      } catch (ReportRelay.Failed x) {
        if (retryable(x)) break;   // still offline: all wait for the next try
        // refused for good (too big, unknown module...): kept beside the logs as a zip, as an unsent report always was
        f.renameTo(new File(h.logsFolder(), (key.isEmpty() ? "test" : key) + " test report (not sent).zip")); left--;
      }
    }
    return left;
  }

  /** A daemon that sends the waiting reports now and then every {@link #retryMs} while any wait (one at a time). */
  static synchronized void startRetrying(Host h) {
    File[] all = outbox(h).listFiles((dir, n) -> n.endsWith(".zip"));
    if (all == null || all.length == 0 || (retrier != null && retrier.isAlive())) return;
    retrier = new Thread(() -> {
      try {
        while (sendWaiting(h) > 0) Thread.sleep(retryMs);
      } catch (InterruptedException ignored) { }
      catch (RuntimeException | LinkageError e) { }
    }, "ccue test reports waiting");
    retrier.setDaemon(true); retrier.start();
  }

  // ---------------------------------------------------------------- bits

  static JLabel wrapped(String html) { return new JLabel(html(html)); }
  static String html(String body) { return "<html><div style='width:470px'>" + body + "</div></html>"; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>"); }
  static <T> T safe(java.util.function.Supplier<T> s) { try { return s.get(); } catch (RuntimeException | LinkageError e) { return null; } }
  static boolean safeBool(java.util.function.BooleanSupplier s) { try { return s.getAsBoolean(); } catch (RuntimeException | LinkageError e) { return false; } }
}
