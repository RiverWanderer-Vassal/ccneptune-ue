package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Click to Roll (Mark, 7 Dec 2026, from the CCA browser alpha: "an optional Click to Roll"): before a combat's dice are
 * rolled, the player sees the dice about to roll and which symbols will hit, then presses Roll (or Cancel, and nothing is
 * rolled or sent). A preference of the player's own (a play-level choice, on at Hands on): it changes nothing in the
 * game, its log or the other player's screen, only when this player's attack is sent. The game supplies the count, the
 * hitting symbols (its own die faces) and the reasons; the preview places itself by the target, clear of it.
 *
 * <pre>
 *   RollPreview.Spec s = new RollPreview.Spec(title, dice).hit(icon, "Infantry").hit(icon, "Sword").why("Leader: +1 die");
 *   RollPreview.show(board, targetCentre, s, strings, () -&gt; act(attack), () -&gt; note("No battle"));
 * </pre>
 */
public final class RollPreview extends JPanel {
  /** One combat's preview. */
  public static final class Spec {
    /** "Light Infantry attacks Medium Cavalry": the attack, as the game words it. */
    public final String title;
    /** The dice to roll (0 is allowed: a card that cancels the roll; the button then reads Battle). */
    public final int dice;
    /** The symbols that hit: each die face's picture and name. */
    public final List<Icon> hitIcons = new ArrayList<>();
    public final List<String> hitNames = new ArrayList<>();
    /** The reasons for the count ("2 blocks", "Hill: −1 die", "Leader: swords hit"), each on a line. */
    public final List<String> why = new ArrayList<>();
    /** A line under the hits (flags, ignored flags), or null. */
    public String flags;
    public Spec(String title, int dice) { this.title = title; this.dice = Math.max(0, dice); }
    public Spec hit(Icon face, String name) { hitIcons.add(face); hitNames.add(name); return this; }
    public Spec why(String reason) { if (reason != null && !reason.isEmpty()) why.add(reason); return this; }
    public Spec flags(String s) { flags = s; return this; }
  }

  /** English for every key. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.rollPreview.heading", "Click to Roll" },
      { "ui.rollPreview.dice", "{0,choice,0#No dice|1#1 die|1<{0} dice} to roll" },
      { "ui.rollPreview.hits", "Hits on:" },
      { "ui.rollPreview.roll", "{0,choice,0#Battle|1#Roll 1 die|1<Roll {0} dice}" },
      { "ui.rollPreview.cancel", "Cancel" },
      { "ui.rollPreview.cancelTip", "Nothing is rolled: choose another target, or another unit." },
      { "ui.rollPreview.pref", "Click to Roll: see the dice and the symbols that hit before each of your attacks is rolled" },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  /** The game's words (its I18n), or null for English. */
  static String t(Strings game, String key, Object... args) {
    String v = null;
    if (game != null) try { v = game.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.get(key);
    if (en == null) return key;
    return MessageFormat.format(en, args);
  }

  final JButton roll, cancel;
  private Runnable onRoll, onCancel;
  private boolean answered;

  /** The panel (for a game that places it itself). {@code roll} and {@code cancel} run once, on the display thread. */
  public RollPreview(Spec s, Strings words, Runnable roll, Runnable cancel) {
    super(new BorderLayout(0, 6));
    this.onRoll = roll; this.onCancel = cancel;
    setBackground(new Color(0xfbf5e3));
    setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x8c7a52), 2), BorderFactory.createEmptyBorder(8, 12, 10, 12)));
    JPanel body = new JPanel(); body.setOpaque(false); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.add(line("<b>" + esc(t(words, "ui.rollPreview.heading")) + "</b>" + (s.title == null ? "" : "<br>" + esc(s.title)), 13f));
    body.add(Box.createVerticalStrut(4));
    body.add(line("<span style='font-size:15pt'><b>" + esc(t(words, "ui.rollPreview.dice", s.dice)) + "</b></span>", 13f));
    if (!s.hitIcons.isEmpty()) {
      JPanel hits = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2)); hits.setOpaque(false); hits.setAlignmentX(0f);
      JLabel hl = new JLabel(t(words, "ui.rollPreview.hits")); hits.add(hl);
      for (int i = 0; i < s.hitIcons.size(); i++) {
        JLabel f = new JLabel(s.hitNames.get(i), s.hitIcons.get(i), SwingConstants.LEFT);
        f.setIconTextGap(4); hits.add(f);
      }
      body.add(hits);
    }
    if (s.flags != null) body.add(line(esc(s.flags), 12f));
    if (!s.why.isEmpty()) {
      StringBuilder b = new StringBuilder();
      for (String w : s.why) b.append(b.length() == 0 ? "" : "<br>").append("• ").append(esc(w));
      body.add(line("<span style='color:#5a4a2a'>" + b + "</span>", 12f));
    }
    add(body, BorderLayout.CENTER);
    this.roll = PromptKit.button(t(words, "ui.rollPreview.roll", s.dice), PromptKit.Role.GO, null, () -> answer(true));
    this.cancel = PromptKit.button(t(words, "ui.rollPreview.cancel"), PromptKit.Role.DECLINE, null, () -> answer(false));
    this.cancel.setToolTipText(t(words, "ui.rollPreview.cancelTip"));
    JPanel bts = new JPanel(new FlowLayout(FlowLayout.LEFT, PromptKit.GAP, 0)); bts.setOpaque(false);
    bts.add(this.roll); bts.add(this.cancel);
    add(bts, BorderLayout.SOUTH);
  }

  /** A wrapping line (never cut), at most about 320 px wide. */
  static JComponent line(String html, float size) {
    JLabel l = new JLabel("<html><div style='width:300px'>" + html + "</div></html>");
    l.setFont(l.getFont().deriveFont(Font.PLAIN, size)); l.setAlignmentX(0f);
    return l;
  }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  void answer(boolean go) {
    if (answered) return;
    answered = true;
    Window w = SwingUtilities.getWindowAncestor(this);
    if (w != null && w == shown) { shown = null; w.dispose(); }
    Runnable r = go ? onRoll : onCancel;
    onRoll = onCancel = null;
    if (r != null) r.run();
  }
  /** Press Roll (a test, or the game's own key). */
  public void pressRoll() { roll.doClick(0); }
  /** Press Cancel. */
  public void pressCancel() { cancel.doClick(0); }
  public JButton rollButton() { return roll; }

  // ---------------------------------------------------------------- one at a time, by the target

  private static Window shown;
  private static RollPreview showing;

  /**
   * Show the preview in a small window of its own by {@code near} (a point on {@code over}, e.g. the target hex's centre),
   * clear of it, inside the screen. A preview still up is cancelled first. Esc cancels; nothing else is a key.
   */
  public static RollPreview show(Component over, Point near, Spec s, Strings words, Runnable roll, Runnable cancel) {
    close();
    RollPreview p = new RollPreview(s, words, roll, cancel);
    Window owner = over == null ? null : SwingUtilities.getWindowAncestor(over);
    JWindow w = new JWindow(owner);
    w.setFocusableWindowState(true);
    w.getContentPane().add(p);
    w.pack();
    Point at = new Point(near == null ? 0 : near.x, near == null ? 0 : near.y);
    if (over != null && over.isShowing()) SwingUtilities.convertPointToScreen(at, over);
    Rectangle scr = screenOf(at);
    int x = at.x + 40, y = at.y - w.getHeight() / 2;   // to the right of the target, clear of it
    if (x + w.getWidth() > scr.x + scr.width) x = at.x - 40 - w.getWidth();   // or to its left
    x = Math.max(scr.x, Math.min(x, scr.x + scr.width - w.getWidth()));
    y = Math.max(scr.y, Math.min(y, scr.y + scr.height - w.getHeight()));
    w.setLocation(x, y);
    p.registerKeyboardAction(e -> p.answer(false), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    shown = w; showing = p;
    w.setVisible(true);
    p.roll.requestFocusInWindow();
    return p;
  }
  /** Cancel and close a preview still up (the game moved on, was undone or closed). */
  public static void close() { RollPreview p = showing; showing = null; if (p != null && !p.answered) p.answer(false); if (shown != null) { shown.dispose(); shown = null; } }
  /** Is a preview up now? */
  public static boolean up() { return showing != null && !showing.answered; }

  static Rectangle screenOf(Point p) {
    try {
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle b = d.getDefaultConfiguration().getBounds(); if (b.contains(p)) return b;
      }
      return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
    } catch (HeadlessException e) { return new Rectangle(0, 0, 1440, 900); }
  }
}
