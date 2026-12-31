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
  // written as calls, not { "key", "key" } pairs: the games' translation tools read every { "key", "words" } pair in core
  // as English (CCM/CCSB showed key names, 29 Dec 2026)
  private static String[] sec(String head, String text) { return new String[] { head, text }; }
  private static String[][] sections(String[]... s) { return s; }
  static final String[][] SECTIONS = sections(
    sec(null, "ui.privacy.intro"),
    sec("ui.privacy.fairHead", "ui.privacy.fair"),
    sec("ui.privacy.tournHead", "ui.privacy.sum.tourn"),   // v0.168.0: only in a game that fetches tournament schedules
    sec("ui.privacy.siteHead", "ui.privacy.site"),   // v0.184.0 (Mark, 30 Dec 2026): only in a game that reads commandsandcolors.net pages
    sec("ui.privacy.reportHead", "ui.privacy.report"),
    sec("ui.privacy.testHead", "ui.privacy.test"),
    sec("ui.privacy.learnHead", "ui.privacy.learn"),   // v0.117.0 (Mark, 26 Dec 2026): teaching the computer opponent from game files
    sec("ui.privacy.useHead", "ui.privacy.use"),   // v0.41.0 (Mark, 23 Nov 2026); English below until a game translates it
    sec("ui.privacy.serverHead", "ui.privacy.server"),
    sec("ui.privacy.whyHead", "ui.privacy.why"),
    sec("ui.privacy.keptHead", "ui.privacy.kept"),   // v0.115.0 (Mark, 24 Dec 2026: "this is a general feature, not just for 12 days")
    sec("ui.privacy.rightsHead", "ui.privacy.rights")
  );
  /** The game teaches its computer opponent from game files sent for support (v0.117.0; Mark, 26 Dec 2026): only then
   *  are the section "Teaching the computer opponent" ({@code ui.privacy.learnHead}, {@code .learn}) and its summary point
   *  ({@code ui.privacy.sum.learn}) shown. A game that sets it also says so in its {@code ui.privacy.test} text. */
  private static volatile boolean learnsFromGames;
  public static void learnFromGames() { learnsFromGames = true; }
  /** The game reads public pages on commandsandcolors.net (v0.184.0; Mark, 30 Dec 2026): the game-over window's Log
   *  result check and the tournament sign-up check. Only then is the section "commandsandcolors.net"
   *  ({@code ui.privacy.siteHead}, {@code .site}) shown, in the full notice only (no summary point). GameOver sets it
   *  for a game whose Host has site pages, so no game calls it itself. */
  private static volatile boolean readsSite;
  public static void readsSitePages() { readsSite = true; }
  static boolean shown(String key) {
    if (key.equals("ui.privacy.sum.tourn") || key.equals("ui.privacy.tournHead")) return tournaments();
    if (key.equals("ui.privacy.site") || key.equals("ui.privacy.siteHead")) return readsSite;
    return learnsFromGames || !(key.equals("ui.privacy.learn") || key.equals("ui.privacy.sum.learn"));
  }
  /** The game fetches tournament schedules once a day (v0.168.0; Samurai Battles found its notice did not say so): true
   *  once it has made a {@code ccue.tournament.Feed} (core Players does), so no game writes its own line. */
  static boolean tournaments() { return ccue.tournament.Feed.inUse; }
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
  static final java.util.List<String> SUMMARY = java.util.Arrays.asList("ui.privacy.sum.sold", "ui.privacy.sum.dice", "ui.privacy.sum.tourn", "ui.privacy.sum.discord",
      "ui.privacy.sum.kept", "ui.privacy.sum.report", "ui.privacy.sum.files", "ui.privacy.sum.learn", "ui.privacy.sum.address", "ui.privacy.sum.ask");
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
    NEW_KEYS.put("ui.privacy.sum.dice", "Game data: what our server keeps of a game, such as its rolls, is deleted 12 months after the game ends. Players can check the rolls from the Dice record in their game. No names are shown.");
    NEW_KEYS.put("ui.privacy.sum.tourn", "Tournaments: once a day the module downloads the tournament schedules from GitHub. Nothing about you is sent with it.");
    NEW_KEYS.put("ui.privacy.tournHead", "Tournament schedules");
    NEW_KEYS.put("ui.privacy.siteHead", "commandsandcolors.net");
    NEW_KEYS.put("ui.privacy.site", "When a game ends, the module reads that battle's public page on commandsandcolors.net (a site we don't run) to show its results and see whether your game is already logged, and for a tournament you've signed up for it reads the sign-up page to find your code; nothing about you or your game is sent, but like any website the site sees your internet address.");
    NEW_KEYS.put("ui.privacy.sum.discord", "Turn-based games: you sign in with Discord. Your Discord name and number are kept while you play, and forgotten after a year without use. A game is deleted 90 days after its last move.");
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
    NEW_KEYS.put("ui.about.close", "Close");
    NEW_KEYS.put("ui.privacy.title", "Privacy");
    NEW_KEYS.put("ui.privacy.link", "Privacy");
    NEW_KEYS.put("ui.privacy.use", "What you send is never sold. It is used only to improve the modules and to help you with what you reported, and, in anonymised form with nothing that identifies you, to share what is learned with the community of players.");
  }
  static Function<String, String> withNew(Function<String, String> t) {
    return k -> { String v = t.apply(k); return missingWords(k, v) && NEW_KEYS.containsKey(k) ? NEW_KEYS.get(k) : v; };
  }
  /** No words: empty, the key itself, or any key name (a translation tool once wrote key names as words). */
  static boolean missingWords(String k, String v) {
    return v == null || v.trim().isEmpty() || v.equals(k) || v.matches("ui\\.[A-Za-z0-9_.]+");
  }
  /** Every key the window can show (for a game's check that each language gives words; CCSB PrivacyTextsCheck). */
  public static java.util.List<String> keys() {
    java.util.List<String> k = new java.util.ArrayList<>(java.util.Arrays.asList("ui.privacy.title", "ui.privacy.link", "ui.privacy.updated",
        "ui.privacy.sumHead", "ui.privacy.full", "ui.privacy.back", "ui.about.close"));
    java.util.List<String[]> all = new java.util.ArrayList<>(java.util.Arrays.asList(SECTIONS)); all.addAll(EXTRA);
    for (String[] s : all) { if (s[0] != null) k.add(s[0]); k.add(s[1]); }
    k.addAll(SUMMARY); k.addAll(EXTRA_SUMMARY);
    return k;
  }
  /** The keys the window would show as key names (no words, and no English of core's) with the game's lookup t. */
  public static java.util.List<String> missing(Function<String, String> t) {
    Function<String, String> tn = withNew(t); java.util.List<String> m = new java.util.ArrayList<>();
    for (String k : keys()) if (shown(k) && missingWords(k, tn.apply(k))) m.add(k);
    return m;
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
    java.util.List<String> all = new java.util.ArrayList<>(SUMMARY);
    all.addAll(all.size() - 1, EXTRA_SUMMARY);   // before "Questions about your data?"
    for (String k : all) if (shown(k)) b.append("<li style='margin-bottom:8px'>").append(esc(t.apply(k))).append("</li>");
    b.append("</ul><p><i>").append(esc(t.apply("ui.privacy.updated"))).append("</i></p></body></html>");
    return b.toString();
  }
  /** Opens the window on the summary, with Full details (one at a time; a second call brings it to the front). */
  public static void show(Window owner, Function<String, String> t) {
    if (open != null && open.isDisplayable()) { open.toFront(); return; }
    final Function<String, String> tn = withNew(t);
    JDialog d = new JDialog(owner, tn.apply("ui.privacy.title"), java.awt.Dialog.ModalityType.MODELESS);
    final String summary = summaryHtml(t), full = html(t);
    JEditorPane text = new JEditorPane("text/html", summary);
    text.setEditable(false); text.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(text); sp.setPreferredSize(new Dimension(620, 520));
    JButton close = new ReadableButton(tn.apply("ui.about.close")); close.addActionListener(e -> d.dispose());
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
    JButton b = new ReadableButton("<html><u>" + esc(withNew(t).apply("ui.privacy.link")) + "</u></html>");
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
