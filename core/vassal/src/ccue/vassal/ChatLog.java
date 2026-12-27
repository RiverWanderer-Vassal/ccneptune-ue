package ccue.vassal;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyledDocument;
import javax.swing.text.html.CSS;
import javax.swing.text.html.StyleSheet;

/**
 * The chat, indexed and saved (Mark, 11 Nov 2026: "index the chat log so that you can correlate it with actions in the
 * main log and battle log ... save chat log at game close / end into the game log files folder").
 *
 * <ul>
 * <li>Each line a player types goes out with the game's position at its end ("the hill?  [t3.2.57]": the side's turn 3,
 *     phase 2, action 57; Mark, 11 Nov 2026: "best as suffix"), so every client, the VASSAL log and the saved chat show
 *     the same index. Console commands ("/...") and lines that already carry one are sent as typed.</li>
 * <li>The index shows small and grey in the chat window.</li>
 * <li>While a game is being logged, every chat line (players' lines and the module's own messages) is appended to
 *     "&lt;log name&gt; chat.txt" beside the log as it arrives, each line ending with its index; so the file is complete
 *     whenever the game ends or is closed, or VASSAL is quit.</li>
 * </ul>
 *
 * In core from v0.10.0 (from CCN UE; cc-ue-core docs/seeding.md, audit of 16 Nov 2026): it knows no game. The game supplies its position
 * as text ({@link #position}); everything else is VASSAL's chat.
 */
public final class ChatLog {
  private ChatLog() {}

  /** A game-position index: t&lt;turn&gt;.&lt;phase&gt;.&lt;action&gt; (bare, as lines sent before 11 Nov 2026 began, or in brackets). */
  public static final Pattern INDEX = Pattern.compile("\\bt\\d+\\.\\d+\\.(?:\\d+|-)(?![\\w.])");
  /** The index as a line's end: two spaces, then [t3.2.57]. */
  public static final Pattern SUFFIX = Pattern.compile("\\s*\\[(t\\d+\\.\\d+\\.(?:\\d+|-))\\]\\s*$");
  /** The index as the start of a line (lines sent by a client before the suffix). */
  static final Pattern PREFIX = Pattern.compile("^(t\\d+\\.\\d+\\.(?:\\d+|-))\\s+");
  /** The index as a line's end. */
  public static String suffix(String idx) { return "  [" + idx + "]"; }
  /** A player's chat line as VASSAL shows it: "&lt;name&gt; - text". */
  static final Pattern PLAYER = Pattern.compile("^(<[^>]*>) - (.*)$", Pattern.DOTALL);
  /** The index colour in the chat window: discrete, readable on VASSAL's white chat. */
  static final String GREY = "#8c8c8c";

  /** The game's position now (null before a game has started): set by the module. */
  public static Supplier<String> position = () -> null;
  /** The file the chat is being saved to, or null. */
  static Path file;
  private static JTextPane pane;
  private static int seen;
  private static boolean scanQueued;
  /** Lines saved for the current game (tests and the battle report). */
  static final List<String> saved = new ArrayList<>();
  /** The lines saved since the file was set. */
  public static List<String> saved() { return new ArrayList<>(saved); }

  /** Hook into VASSAL's chat: index outgoing lines, grey the index, and record lines while a file is set. */
  public static void install(Container chatter) {
    if (chatter == null || pane != null) return;
    JTextField input = find(chatter, JTextField.class);
    pane = find(chatter, JTextPane.class);
    if (input != null) input.addKeyListener(new KeyAdapter() {
      // runs before the field's own Enter binding sends the line (key listeners come before key bindings)
      @Override public void keyPressed(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.VK_ENTER) return;
        String t = input.getText(), idx;
        try { idx = position.get(); } catch (RuntimeException ex) { idx = null; }
        String with = indexed(t, idx);
        if (!with.equals(t)) input.setText(with);
      }
    });
    if (pane != null) {
      Document d = pane.getDocument();
      seen = done(lines(d));
      d.addDocumentListener(new DocumentListener() {
        @Override public void insertUpdate(DocumentEvent e) { queueScan(); }
        @Override public void removeUpdate(DocumentEvent e) { queueScan(); }
        @Override public void changedUpdate(DocumentEvent e) { }
      });
    }
  }

  /** The line a player typed, with the position at its end; console commands, blank lines and lines that already
   *  carry an index (at either end) are left as typed. */
  public static String indexed(String typed, String idx) {
    if (typed == null || idx == null || typed.trim().isEmpty() || typed.startsWith("/") || PREFIX.matcher(typed).find() || SUFFIX.matcher(typed).find()) return typed == null ? "" : typed;
    return typed.replaceAll("\\s+$", "") + suffix(idx);
  }

  /**
   * A chat window line as saved: its index at the end. A player's line carries the index it was sent with
   * ("&lt;Mark&gt; - text  [t3.2.57]" is saved as it is; one sent at the start by an older client, "&lt;Mark&gt; - t3.2.57 text",
   * is saved as "&lt;Mark&gt; - text  [t3.2.57]"); any other line (the module's messages, players joining) takes the
   * position now.
   */
  public static String normalise(String line, String now) {
    String l = line.replaceAll("\\s+$", "");
    Matcher p = PLAYER.matcher(l);
    if (p.matches()) {
      Matcher s = SUFFIX.matcher(p.group(2));
      if (s.find()) return p.group(1) + " - " + p.group(2).substring(0, s.start()).trim() + suffix(s.group(1));
      Matcher m = PREFIX.matcher(p.group(2));
      if (m.find()) return p.group(1) + " - " + p.group(2).substring(m.end()).trim() + suffix(m.group(1));
    }
    return l + suffix(now == null ? "t0.0.-" : now);
  }

  /** Save the chat to this file from now on (null: stop). Lines already in the window before now are not saved. */
  public static void saveTo(Path f) {
    file = f; saved.clear();
    if (pane != null) seen = done(lines(pane.getDocument()));
  }

  /** The chat file was renamed (the log's folder took a player's name): later lines go to it; nothing is written again
   *  and the lines kept so far stay (CCN UE 0.1.157). */
  public static void moveTo(Path f) { file = f; }

  /** Append a line to the file now (what the chat window shows goes through here too). */
  static void record(String line) {
    String idx; try { idx = position.get(); } catch (RuntimeException ex) { idx = null; }
    String out = normalise(line, idx);
    saved.add(out);
    Path f = file; if (f == null) return;
    try { Files.write(f, (out + System.lineSeparator()).getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND); }
    catch (Exception ignored) { /* the log folder went away: the game goes on */ }
  }

  private static void queueScan() {
    if (scanQueued) return;
    scanQueued = true;
    SwingUtilities.invokeLater(() -> { scanQueued = false; scan(); });
  }
  /** New lines in the chat window: grey their index, and save them. */
  static void scan() {
    if (pane == null) return;
    Document d = pane.getDocument();
    String[] ls = lines(d);
    if (done(ls) < seen) seen = done(ls);   // the window was cleared
    for (int i = seen; i < done(ls); i++) if (!ls[i].trim().isEmpty() && file != null) record(ls[i]);
    int now = done(ls);
    if (now > seen) grey(d, seen);
    seen = now;
  }
  /** Lines complete so far: all but a last empty one (the next line is inserted there). */
  static int done(String[] ls) { return ls.length > 0 && ls[ls.length - 1].trim().isEmpty() ? ls.length - 1 : ls.length; }
  static String[] lines(Document d) {
    try { return d.getText(0, d.getLength()).split("\n", -1); } catch (BadLocationException e) { return new String[0]; }
  }
  /** Each index from line "from" on shown small and grey (character attributes only: the text stays as sent). */
  static void grey(Document d, int from) {
    if (!(d instanceof StyledDocument)) return;
    try {
      String t = d.getText(0, d.getLength());
      int off = 0; for (int i = 0; i < from && off >= 0; i++) off = t.indexOf('\n', off) + 1;
      if (off < 0) return;
      Matcher m = GREYED.matcher(t); m.region(off, t.length());
      AttributeSet a = greyStyle();
      while (m.find()) ((StyledDocument) d).setCharacterAttributes(m.start(), m.end() - m.start(), a, false);
    } catch (BadLocationException ignored) { }
  }
  /** What shows grey in the chat window: an index with its brackets, or a bare one (lines from older clients). */
  static final Pattern GREYED = Pattern.compile("\\[t\\d+\\.\\d+\\.(?:\\d+|-)\\]|\\bt\\d+\\.\\d+\\.\\d+\\b");
  static AttributeSet greyStyle() {
    MutableAttributeSet a = new SimpleAttributeSet();
    StyleSheet ss = new StyleSheet();
    ss.addCSSAttribute(a, CSS.Attribute.COLOR, GREY);
    ss.addCSSAttribute(a, CSS.Attribute.FONT_SIZE, "90%");
    javax.swing.text.StyleConstants.setForeground(a, Color.decode(GREY));
    return a;
  }

  static <T> T find(Component c, Class<T> k) {
    if (k.isInstance(c)) return k.cast(c);
    if (c instanceof Container) for (Component x : ((Container) c).getComponents()) { T t = find(x, k); if (t != null) return t; }
    if (c instanceof javax.swing.JScrollPane) { Component v = ((javax.swing.JScrollPane) c).getViewport().getView(); if (v != null) return find(v, k); }
    return null;
  }
}
