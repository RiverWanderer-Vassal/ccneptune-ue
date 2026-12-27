package ccue.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * Help › Privacy… (docs/privacy.md, Mark 18 Nov 2026): the privacy notice in a window of its own, scrolling text and a
 * Close button; the small "Privacy" link that opens it (About, the one-line notes); and a one-line note with that link.
 *
 * The same in every UE game (from CCN UE 0.1.183). It knows no game types: the game passes its string lookup, which
 * must answer the keys listed in docs/privacy.md ({@code ui.privacy.*} and {@code ui.about.close}), translated with the
 * game's other strings.
 */
public final class PrivacyNotice {
  /** The notice's sections in order: a heading key (or null) and its text key. */
  static final String[][] SECTIONS = {
    { null, "ui.privacy.intro" },
    { "ui.privacy.fairHead", "ui.privacy.fair" },
    { "ui.privacy.reportHead", "ui.privacy.report" },
    { "ui.privacy.testHead", "ui.privacy.test" },
    { "ui.privacy.learnHead", "ui.privacy.learn" },   // v0.117.0 (Mark, 26 Dec 2026): teaching the computer opponent from game files
    { "ui.privacy.useHead", "ui.privacy.use" },   // v0.41.0 (Mark, 23 Nov 2026); English below until a game translates it
    { "ui.privacy.serverHead", "ui.privacy.server" },
    { "ui.privacy.whyHead", "ui.privacy.why" },
    { "ui.privacy.keptHead", "ui.privacy.kept" },   // v0.115.0 (Mark, 24 Dec 2026: "this is a general feature, not just for 12 days")
    { "ui.privacy.rightsHead", "ui.privacy.rights" },
  };
  /** The game teaches its computer opponent from game files sent for support (v0.117.0; Mark, 26 Dec 2026): only then
   *  are the section "Teaching the computer opponent" ({@code ui.privacy.learnHead}, {@code .learn}) and its summary point
   *  ({@code ui.privacy.sum.learn}) shown. A game that sets it also says so in its {@code ui.privacy.test} text. */
  private static volatile boolean learnsFromGames;
  public static void learnFromGames() { learnsFromGames = true; }
  static boolean shown(String key) {
    return learnsFromGames || !(key.equals("ui.privacy.learn") || key.equals("ui.privacy.sum.learn"));
  }
  /** Sections a module part adds while it runs (the 12 days alpha, v0.106.0), shown before "Your data": heading key,
   *  text key; their English is in NEW_KEYS until the game translates them. */
  static final java.util.List<String[]> EXTRA = new java.util.concurrent.CopyOnWriteArrayList<>();
  public static void addSection(String headKey, String textKey, String enHead, String enText) {
    for (String[] e : EXTRA) if (e[1].equals(textKey)) return;
    NEW_KEYS.put(headKey, enHead); NEW_KEYS.put(textKey, enText);
    EXTRA.add(new String[] { headKey, textKey });
  }
  /** The summary's points, in order (v0.115.0; Mark, 24 Dec 2026: "I need a user-friendly summary of the policy with
   *  the option read the full details"): the window opens on these, with Full details for the notice itself. A section
   *  a module part adds may give its own point (addSummary), shown before the last. */
  static final String[] SUMMARY = { "ui.privacy.sum.sold", "ui.privacy.sum.dice", "ui.privacy.sum.discord", "ui.privacy.sum.kept",
      "ui.privacy.sum.report", "ui.privacy.sum.files", "ui.privacy.sum.learn", "ui.privacy.sum.address", "ui.privacy.sum.ask" };
  static final java.util.List<String> EXTRA_SUMMARY = new java.util.concurrent.CopyOnWriteArrayList<>();
  public static void addSummary(String key, String en) {
    if (!EXTRA_SUMMARY.contains(key)) EXTRA_SUMMARY.add(key);
    NEW_KEYS.put(key, en);
  }
  private static JDialog open;
  /** English for keys added after games first took the notice (v0.41.0), used while a game has no text for them. */
  static final java.util.Map<String, String> NEW_KEYS = new java.util.concurrent.ConcurrentHashMap<>();
  static {
    NEW_KEYS.put("ui.privacy.useHead", "How it is used");
    NEW_KEYS.put("ui.privacy.sumHead", "Privacy in short");
    NEW_KEYS.put("ui.privacy.sum.sold", "Nothing about you is ever sold. What the modules keep is used only to run their features and to improve them.");
    NEW_KEYS.put("ui.privacy.sum.dice", "Secure dice: each game's rolls are kept for 12 months, without your name, so the players can check them.");
    NEW_KEYS.put("ui.privacy.sum.discord", "Turn-based games: you sign in with Discord. Your Discord name and number are kept while you play, and forgotten after a year without use. A game is deleted 60 days after its last move.");
    NEW_KEYS.put("ui.privacy.sum.report", "Reports and feedback go on a public issue. An email you give stays private.");
    NEW_KEYS.put("ui.privacy.sum.files", "Game files you send for support are kept privately, seen only by those fixing the modules.");
    NEW_KEYS.put("ui.privacy.sum.address", "Our server forgets your internet address within 3 days.");
    NEW_KEYS.put("ui.privacy.sum.kept", "Your progress and the GMT boxes you say you own are kept with your Discord sign-in, and deleted once a year passes without use.");
    NEW_KEYS.put("ui.privacy.keptHead", "Kept with your Discord sign-in");
    NEW_KEYS.put("ui.privacy.kept", "When you sign in with Discord, our server keeps your progress (for example, the lessons you finished and the games of a test you played) and the GMT boxes you say you own with your account, so they follow you from computer to computer. They are used only to run these features, never shared, and deleted with your account once a year passes without your using the modules signed in.");
    NEW_KEYS.put("ui.privacy.learnHead", "Teaching the computer opponent");
    NEW_KEYS.put("ui.privacy.learn", "Game files sent for support may also be used to teach the module's computer opponent how people play. Only the moves are used (which units were ordered and where they went), turned into counts with no names, and the counts that go into the module cannot be traced back to any player or game. To give more weight to stronger play, a player's Vassal name may be matched with published league and tournament results while this is done. The files are not used to train any outside AI model, and they are kept no longer than they would be for support. To leave your games out, turn test reports off, or ask through Help › Report an issue (choose \"Request\"); games already counted cannot be taken out, because the counts hold no names.");
    NEW_KEYS.put("ui.privacy.sum.learn", "Game files sent for support may also teach the computer opponent how people play: only the moves are used, as counts with no names.");
    NEW_KEYS.put("ui.privacy.sum.ask", "Questions about your data? Ask through Help › Report an issue (choose \"Request\").");
    NEW_KEYS.put("ui.privacy.full", "Full details");
    NEW_KEYS.put("ui.privacy.back", "Back to the summary");
    NEW_KEYS.put("ui.privacy.use", "What you send is never sold. It is used only to improve the modules and to help you with what you reported, and, in anonymised form with nothing that identifies you, to share what is learned with the community of players.");
  }
  static Function<String, String> withNew(Function<String, String> t) {
    return k -> { String v = t.apply(k); return (v == null || v.isEmpty() || v.equals(k)) && NEW_KEYS.containsKey(k) ? NEW_KEYS.get(k) : v; };
  }

  /** The notice as HTML (for the window, and for checks). */
  public static String html(Function<String, String> game) {
    Function<String, String> t = withNew(game);
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:12pt;margin:10px'>");
    b.append("<h2 style='margin-top:0'>").append(esc(t.apply("ui.privacy.title"))).append("</h2>");
    java.util.List<String[]> all = new java.util.ArrayList<>(java.util.Arrays.asList(SECTIONS));
    all.addAll(all.size() - 1, EXTRA);   // before "Your data"
    for (String[] s : all) {
      if (!shown(s[1])) continue;
      b.append("<p>");
      if (s[0] != null) b.append("<b>").append(esc(t.apply(s[0]))).append(".</b> ");
      b.append(esc(t.apply(s[1]))).append("</p>");
    }
    b.append("<p><i>").append(esc(t.apply("ui.privacy.updated"))).append("</i></p></body></html>");
    return b.toString();
  }

  /** The summary as HTML: a short list, then a line saying the full details follow the button. */
  public static String summaryHtml(Function<String, String> game) {
    Function<String, String> t = withNew(game);
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:13pt;margin:10px'>");
    b.append("<h2 style='margin-top:0'>").append(esc(t.apply("ui.privacy.sumHead"))).append("</h2><ul>");
    java.util.List<String> all = new java.util.ArrayList<>(java.util.Arrays.asList(SUMMARY));
    all.addAll(all.size() - 1, EXTRA_SUMMARY);   // before "Questions about your data?"
    for (String k : all) if (shown(k)) b.append("<li style='margin-bottom:8px'>").append(esc(t.apply(k))).append("</li>");
    b.append("</ul><p><i>").append(esc(t.apply("ui.privacy.updated"))).append("</i></p></body></html>");
    return b.toString();
  }
  /** Opens the window on the summary, with Full details (one at a time; a second call brings it to the front). */
  public static void show(Window owner, Function<String, String> t) {
    if (open != null && open.isDisplayable()) { open.toFront(); return; }
    JDialog d = new JDialog(owner, t.apply("ui.privacy.title"), java.awt.Dialog.ModalityType.MODELESS);
    final Function<String, String> tn = withNew(t);
    final String summary = summaryHtml(t), full = html(t);
    JEditorPane text = new JEditorPane("text/html", summary);
    text.setEditable(false); text.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(text); sp.setPreferredSize(new Dimension(620, 520));
    JButton close = new ReadableButton(t.apply("ui.about.close")); close.addActionListener(e -> d.dispose());
    JButton more = new ReadableButton(tn.apply("ui.privacy.full"));
    final boolean[] showingFull = { false };
    more.addActionListener(e -> {
      boolean toFull = !showingFull[0]; showingFull[0] = toFull;
      text.setText(toFull ? full : summary); text.setCaretPosition(0);
      more.setText(tn.apply(toFull ? "ui.privacy.back" : "ui.privacy.full"));
      SwingUtilities.invokeLater(() -> text.scrollRectToVisible(new java.awt.Rectangle(0, 0, 1, 1)));
    });
    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT)); south.add(more); south.add(close);
    JPanel p = new JPanel(new BorderLayout()); p.add(sp, BorderLayout.CENTER); p.add(south, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(close);
    open = d;
    d.setVisible(true);
    SwingUtilities.invokeLater(() -> text.scrollRectToVisible(new java.awt.Rectangle(0, 0, 1, 1)));
  }

  /** A link-style "Privacy" button that opens the window. */
  public static JButton link(Function<String, String> t, Color colour) {
    JButton b = new ReadableButton("<html><u>" + esc(t.apply("ui.privacy.link")) + "</u></html>");
    if (colour != null) b.setForeground(colour);
    b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false); b.setOpaque(false);
    b.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
    b.setFont(b.getFont().deriveFont(Font.PLAIN));
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    b.addActionListener(e -> show(SwingUtilities.getWindowAncestor(b), t));
    return b;
  }

  /**
   * A one-line note with its Privacy link (docs/privacy.md, "Where it is shown"): {@code ui.privacy.fairNote} under the
   * start button of the first Fair Play game, {@code ui.privacy.reportNote} in the report dialogs. Slightly smaller than
   * the surrounding text; colour null keeps the look and feel's.
   */
  public static javax.swing.JComponent note(Function<String, String> t, String key, Color colour) {
    JPanel p = new JPanel(new BorderLayout(4, 0)); p.setOpaque(false);
    javax.swing.JLabel l = new javax.swing.JLabel("<html>" + esc(t.apply(key)) + "</html>");
    l.setFont(l.getFont().deriveFont(Font.PLAIN, l.getFont().getSize2D() - 1f));
    if (colour != null) l.setForeground(colour);
    JButton b = link(t, colour); b.setFont(b.getFont().deriveFont(l.getFont().getSize2D()));
    p.add(l, BorderLayout.CENTER); p.add(b, BorderLayout.EAST);
    return p;
  }

  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  private PrivacyNotice() { }
}
