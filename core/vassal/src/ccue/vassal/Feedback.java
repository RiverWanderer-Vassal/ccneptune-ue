package ccue.vassal;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Feedback from the tutorial and the scenario browser (the maps catalogue), sent as an issue on the public tracker
 * (docs/reporting.md, "Feedback"; Mark, 23 Nov 2026: "in tutorials - also on the maps catalogue - have the comment button
 * for feedback - via github issues. offer categorisation (suitable for the context). Offer a field to put in an email
 * address - which is then stored on the local machine from submission to submission").
 *
 * A Feedback… button beside the lesson's or the browser's own buttons opens a small window: where the player is (the
 * lesson and step, the scenario), what the feedback is about (the categories of that place), the text, an optional email
 * and a picture of the window. Send goes through the report relay ({@link ReportRelay}, kind {@code feedback}), so no
 * GitHub account is needed; a relay from before feedback gets it as a request. If the relay can't be reached the text is
 * put on the clipboard and the request form on GitHub is offered.
 *
 * The email is remembered on this computer (Java preferences, node {@code ccue/feedback}, shared by the UE modules) and
 * filled in next time; clearing the box forgets it. It goes to the relay privately and never into the issue.
 *
 * Module-neutral: the game calls {@link #install(Host)} once, then {@link #button} where it wants the button. Words come
 * from the game's strings ({@code ui.feedback.*}, and {@code ui.privacy.reportNote}/{@code .link} for the privacy line),
 * with English from {@link #EN} for any key the game has not translated yet.
 */
public final class Feedback {
  private Feedback() {}

  /** What feedback needs from the module. */
  public interface Host {
    /** The relay's id for this module (fairplay-service MODULES), e.g. "CCNue"; null sends nothing (GitHub only). */
    String relayModule();
    /** Short name used in titles, e.g. "CCN UE". */
    String shortName();
    /** Full name, as in the request form's module list, e.g. "Commands & Colors: Napoleonics UE". */
    String fullName();
    String version();
    /** Module, VASSAL, Java and computer details. */
    String environment();
    /** The game's string for a key, or null (or the key itself) when it has none. */
    String text(String key, Object... args);
  }

  /** Where the feedback comes from: its id (sent, and a label on the tracker) and its categories, the last the default. */
  public static final String TUTORIAL = "tutorial", CATALOGUE = "catalogue";
  public static final String[] TUTORIAL_KINDS = { "unclear", "mistake", "stuck", "display", "pace", "translation", "idea", "other" };
  public static final String[] CATALOGUE_KINDS = { "map", "setup", "notes", "missing", "display", "translation", "idea", "other" };
  /** The category of a wrong translation ({@link TranslationReport}; Mark, 20 Dec 2026). */
  public static final String TRANSLATION = "translation";
  public static String[] kinds(String area) { return CATALOGUE.equals(area) ? CATALOGUE_KINDS : TUTORIAL_KINDS; }

  static Host host;
  /** Called once by the module at start-up. */
  public static void install(Host h) { host = h; }
  public static boolean installed() { return host != null; }

  // ---------------------------------------------------------------- words

  /** English for every key (the tracker's language too: the issue names the area and category in English). */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.feedback.button", "Feedback…" },
      { "ui.feedback.buttonTip", "Tell us what is unclear, wrong or missing here. It goes to the modules'' public issue tracker." },
      { "ui.feedback.title", "Send feedback" },
      { "ui.feedback.where", "About: {0}" },
      { "ui.feedback.kind", "What is it about?" },
      { "ui.feedback.text", "Your feedback:" },
      { "ui.feedback.email", "Your email (optional):" },
      { "ui.feedback.emailNote", "Only if you would like an answer. It is never shown on the tracker, and this computer remembers it for next time (clear the box to forget it)." },
      { "ui.feedback.picture", "Include a picture of this window" },
      { "ui.feedback.send", "Send" },
      { "ui.feedback.cancel", "Cancel" },
      { "ui.feedback.empty", "Please say what you would like us to know." },
      { "ui.feedback.badEmail", "That email address doesn''t look right." },
      { "ui.feedback.sent", "Thank you. Your feedback is issue {0} on the tracker:\n{1}" },
      { "ui.feedback.openIssue", "Open the issue" },
      { "ui.feedback.close", "Close" },
      { "ui.feedback.notSent", "Your feedback could not be sent ({0}).\nYour text is also on the clipboard. Press Try again when you are back online." },
      { "ui.feedback.retry", "Try again" },
      { "ui.feedback.area.tutorial", "Tutorial" },
      { "ui.feedback.area.catalogue", "Scenarios and maps" },
      { "ui.feedback.kind.unclear", "Something is unclear" },
      { "ui.feedback.kind.mistake", "A mistake in the lesson" },
      { "ui.feedback.kind.stuck", "I got stuck" },
      { "ui.feedback.kind.pace", "Too fast, too slow or too hard" },
      { "ui.feedback.kind.map", "The map or terrain is wrong" },
      { "ui.feedback.kind.setup", "Units or set-up are wrong" },
      { "ui.feedback.kind.notes", "Notes, victory or special rules" },
      { "ui.feedback.kind.missing", "A scenario is missing" },
      { "ui.feedback.kind.display", "The display" },
      { "ui.feedback.kind.idea", "An idea" },
      { "ui.feedback.kind.other", "Something else" },
      { "ui.feedback.kind.translation", "Translation" },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
    for (String[] e : TranslationReport.EN) EN.put(e[0], e[1]);
  }

  /** The game's text for a key, or the English. */
  public static String t(String key, Object... args) {
    String v = null;
    if (host != null) try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : MessageFormat.format(en, args);
  }
  static String en(String key) { return EN.getOrDefault(key, key).replace("''", "'"); }

  // ---------------------------------------------------------------- the remembered email

  static Preferences prefs() { return Preferences.userRoot().node("ccue/feedback"); }
  /** The email given last time on this computer, or "". */
  public static String rememberedEmail() { try { return prefs().get("email", ""); } catch (RuntimeException | LinkageError e) { return ""; } }
  /** Remembers the email for next time; blank forgets it. */
  public static void rememberEmail(String email) {
    try { if (email == null || email.trim().isEmpty()) prefs().remove("email"); else prefs().put("email", email.trim()); prefs().flush(); }
    catch (Exception | LinkageError ignored) { }
  }
  /** As the relay checks it. */
  public static boolean emailOk(String s) { return s == null || s.trim().isEmpty() || s.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") && s.trim().length() <= 254; }

  // ---------------------------------------------------------------- the button and the window

  /**
   * The Feedback… button for a place.
   * @param area  {@link #TUTORIAL} or {@link #CATALOGUE}
   * @param where what the player is looking at when pressed, e.g. "Lesson 2, Infantry: step 4 of 9" or "Quatre Bras (101)"
   */
  public static JButton button(String area, Supplier<String> where) {
    JButton b = new ccue.ui.ReadableButton(t("ui.feedback.button"));
    b.setToolTipText(t("ui.feedback.buttonTip"));
    b.addActionListener(e -> open(SwingUtilities.getWindowAncestor(b), area, where == null ? null : where.get()));
    return b;
  }

  /** The feedback window (modal; event thread). */
  public static void open(Window owner, String area, String where) {
    BufferedImage shot = IssueReporter.capture(owner);   // before the window covers anything
    // Translation only for a module shown in another language: English is the definitive text, so a mistake in it goes
    // under the other categories (Mark, 22 Dec 2026: "English is definitive, so presumably we aren't capturing english errors here ?")
    String[] kinds = java.util.Arrays.stream(kinds(area)).filter(k -> !TRANSLATION.equals(k) || !"en".equals(TranslationReport.language())).toArray(String[]::new);
    JDialog d = new JDialog(owner, t("ui.feedback.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(0, 0, 8, 0); c.weightx = 1;
    String head = t("ui.feedback.area." + area) + (where == null || where.isEmpty() ? "" : " · " + where);
    p.add(new JLabel("<html><div style='width:400px'><b>" + esc(t("ui.feedback.where", head)) + "</b></div></html>"), c);
    c.gridy++; c.gridwidth = 1; c.weightx = 0; c.insets = new Insets(0, 0, 6, 8);
    p.add(new JLabel(t("ui.feedback.kind")), c);
    JComboBox<String> kind = new JComboBox<>();
    for (String k : kinds) kind.addItem(t("ui.feedback.kind." + k));
    kind.setSelectedIndex(kinds.length - 1);
    c.gridx = 1; c.weightx = 1; c.insets = new Insets(0, 0, 6, 0); p.add(kind, c);
    // a wrong translation: the words shown and the words suggested (TranslationReport), under the category
    String lang = TranslationReport.language();
    TranslationReport.Boxes tr = new TranslationReport.Boxes(k -> t(k), lang);
    c.gridx = 0; c.gridy++; c.gridwidth = 2; c.insets = new Insets(2, 0, 6, 0); p.add(tr.panel, c); tr.panel.setVisible(false);
    JLabel textLabel = new JLabel(t("ui.feedback.text"));
    c.gridy++; c.insets = new Insets(0, 0, 6, 0); p.add(textLabel, c);
    JTextArea text = new JTextArea(6, 40); text.setLineWrap(true); text.setWrapStyleWord(true);
    c.gridy++; c.fill = GridBagConstraints.BOTH; c.weighty = 1; p.add(new JScrollPane(text), c);
    c.gridy++; c.fill = GridBagConstraints.HORIZONTAL; c.weighty = 0; c.gridwidth = 1; c.weightx = 0; c.insets = new Insets(6, 0, 2, 8);
    p.add(new JLabel(t("ui.feedback.email")), c);
    JTextField email = new JTextField(rememberedEmail(), 26);
    c.gridx = 1; c.weightx = 1; c.insets = new Insets(6, 0, 2, 0); p.add(email, c);
    c.gridx = 0; c.gridy++; c.gridwidth = 2; c.insets = new Insets(0, 0, 6, 0);
    JLabel en = new JLabel("<html><div style='width:400px'>" + esc(t("ui.feedback.emailNote")) + "</div></html>");
    en.setFont(en.getFont().deriveFont(en.getFont().getSize2D() - 1f)); p.add(en, c);
    JCheckBox pic = new JCheckBox(t("ui.feedback.picture"), shot != null); pic.setEnabled(shot != null);
    c.gridy++; p.add(pic, c);
    c.gridy++; p.add(ccue.ui.PrivacyNotice.note(Feedback::t, "ui.privacy.reportNote", null), c);

    JButton send = new ccue.ui.ReadableButton(t("ui.feedback.send")), cancel = new ccue.ui.ReadableButton(t("ui.feedback.cancel"));
    JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT)); buttons.add(cancel); buttons.add(send);
    cancel.addActionListener(e -> d.dispose());
    send.addActionListener(e -> {
      String said = text.getText().trim();
      boolean tl = TRANSLATION.equals(kinds[Math.max(0, kind.getSelectedIndex())]);
      if (tl && !tr.filled()) { JOptionPane.showMessageDialog(d, t("ui.translate.needBoth"), t("ui.feedback.title"), JOptionPane.WARNING_MESSAGE); return; }
      if (tl) said = TranslationReport.block(lang, tr.shown.getText(), tr.suggested.getText(), said);
      if (said.isEmpty()) { JOptionPane.showMessageDialog(d, t("ui.feedback.empty"), t("ui.feedback.title"), JOptionPane.WARNING_MESSAGE); return; }
      if (!emailOk(email.getText())) { JOptionPane.showMessageDialog(d, t("ui.feedback.badEmail"), t("ui.feedback.title"), JOptionPane.WARNING_MESSAGE); return; }
      rememberEmail(email.getText());
      String k = kinds[Math.max(0, kind.getSelectedIndex())];
      d.dispose();
      send(owner, area, where, k, said, email.getText().trim(), pic.isSelected() ? shot : null);
    });
    kind.addActionListener(e -> {
      boolean tl = TRANSLATION.equals(kinds[Math.max(0, kind.getSelectedIndex())]);
      tr.panel.setVisible(tl); textLabel.setText(t(tl ? "ui.translate.note" : "ui.feedback.text")); text.setRows(tl ? 3 : 6);
      d.pack(); d.setMinimumSize(new Dimension(480, d.getHeight()));
    });
    d.getContentPane().add(p, BorderLayout.CENTER); d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowOpened(java.awt.event.WindowEvent e) { text.requestFocusInWindow(); } });
    d.pack(); d.setMinimumSize(new Dimension(480, d.getHeight())); d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  // ---------------------------------------------------------------- sending

  /** The issue's title: "[CCN UE 0.1.230] Tutorial feedback (Something is unclear): first line of the text". */
  static String title(String area, String kind, String text) {
    String v = host == null ? "" : host.shortName() + " " + host.version();
    String what = TRANSLATION.equals(kind) && text.startsWith(TranslationReport.MARK) ? translationTitle(text) : firstLine(text, 80);
    return "[" + v + "] " + en("ui.feedback.area." + area) + " feedback (" + en("ui.feedback.kind." + kind) + "): " + what;
  }

  /** "de: “the words shown”" from a translation block. */
  static String translationTitle(String block) {
    java.util.regex.Matcher l = java.util.regex.Pattern.compile("\\*\\*Language:\\*\\* (\\S+)").matcher(block);
    java.util.regex.Matcher w = java.util.regex.Pattern.compile("\\*\\*Shown now:\\*\\*\\n`{3,}text\\n([\\s\\S]*?)\\n`{3,}").matcher(block);
    return TranslationReport.titlePart(l.find() ? l.group(1) : "?", w.find() ? w.group(1) : "");
  }
  /** The relay's fields for kind {@code feedback} (fairplay-service FEEDBACK_FIELDS). */
  static Map<String, String> fields(String area, String where, String kind, String text) {
    Map<String, String> f = ReportRelay.fields();
    f.put("feedback", text);
    f.put("category", en("ui.feedback.kind." + kind));
    f.put("area", en("ui.feedback.area." + area));
    if (where != null && !where.isEmpty()) f.put("where", where);
    if (host != null) f.put("environment", host.environment());
    String home = System.getProperty("user.home");
    if (home != null && home.length() > 1) f.replaceAll((k, v) -> v == null ? null : v.replace(home, "~"));   // the tracker is public
    return f;
  }

  /** The same as one request, for a relay from before feedback (it answers 400 to the kind). */
  static Map<String, String> asRequest(Map<String, String> f) {
    Map<String, String> r = ReportRelay.fields();
    StringBuilder b = new StringBuilder("**").append(f.get("area")).append(" feedback: ").append(f.get("category")).append("**");
    if (f.get("where") != null) b.append("\n\nWhere: ").append(f.get("where"));
    b.append("\n\n").append(f.get("feedback"));
    r.put("request", b.toString());
    if (f.get("environment") != null) r.put("environment", f.get("environment"));
    return r;
  }

  static void send(Window owner, String area, String where, String kind, String text, String email, BufferedImage shot) {
    String title = title(area, kind, text);
    Map<String, String> f = fields(area, where, kind, text);
    List<ReportRelay.Attachment> files = new ArrayList<>();
    if (shot != null) try { files.add(picture(shot)); } catch (IOException | RuntimeException ignored) { }
    String module = host == null ? null : host.relayModule();
    Thread th = new Thread(() -> {
      ReportRelay.Result res = null; String err = null;
      if (module == null) err = "no relay";
      else try {
        try { res = ReportRelay.send(module, "feedback", title, f, email, files); }
        catch (ReportRelay.Failed x) {
          if (x.status != 400 || x.getMessage() == null || !x.getMessage().contains("kind")) throw x;
          res = ReportRelay.send(module, "request", title, asRequest(f), email, files);   // a relay from before feedback
        }
      } catch (ReportRelay.Failed x) { err = x.status == 0 ? x.getMessage() : x.status + ": " + x.getMessage(); }
      final ReportRelay.Result r = res; final String why = err;
      SwingUtilities.invokeLater(() -> done(owner, area, where, kind, text, r, why, () -> send(owner, area, where, kind, text, email, shot)));
    }, "feedback relay");
    th.setDaemon(true); th.start();
  }

  static void done(Window owner, String area, String where, String kind, String text, ReportRelay.Result r, String why, Runnable retry) {
    if (r != null) {
      String url = r.url != null ? r.url : IssueReporter.REPO + "/issues/" + r.issue;
      String[] o = { t("ui.feedback.openIssue"), t("ui.feedback.close") };
      int c = JOptionPane.showOptionDialog(owner, t("ui.feedback.sent", "#" + r.issue, url), t("ui.feedback.title"),
        JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, o, o[1]);
      if (c == 0) VASSAL.tools.BrowserSupport.openURL(url);
      return;
    }
    // only the module sends (Mark, 13 Dec 2026): no GitHub form; the text goes on the clipboard and Try again resends
    String body = asRequest(fields(area, where, kind, text)).get("request");
    try { java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(body), null); } catch (RuntimeException | LinkageError ignored) { }
    String[] o = { t("ui.feedback.retry"), t("ui.feedback.close") };
    int c = JOptionPane.showOptionDialog(owner, t("ui.feedback.notSent", why), t("ui.feedback.title"),
      JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, o, o[0]);
    if (c == 0 && retry != null) retry.run();
  }

  /** The window's picture for the relay: PNG, or JPEG when the PNG is over the relay's 2 MB. */
  static ReportRelay.Attachment picture(BufferedImage shot) throws IOException {
    ByteArrayOutputStream png = new ByteArrayOutputStream();
    ImageIO.write(shot, "png", png);
    if (png.size() <= 2_000_000) return new ReportRelay.Attachment("window.png", png.toByteArray());
    BufferedImage rgb = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB);
    rgb.getGraphics().drawImage(shot, 0, 0, null);
    ByteArrayOutputStream jpg = new ByteArrayOutputStream();
    ImageIO.write(rgb, "jpg", jpg);
    return new ReportRelay.Attachment("window.jpg", jpg.toByteArray());
  }

  static String firstLine(String s, int n) { String l = s.split("\\R", 2)[0].trim(); return l.length() <= n ? l : l.substring(0, n - 1) + "…"; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>"); }
}
