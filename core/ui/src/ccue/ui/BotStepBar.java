package ccue.ui;

import ccue.seat.BotSteps;
import java.awt.*;
import java.awt.geom.Path2D;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;
import javax.swing.*;

/**
 * The bar for stepping through the computer's turn (Mark, 7 Dec 2026, from the CCA browser alpha: "Pause, Next and Auto
 * buttons on the bot's turn" with a speed setting): what the computer is doing, then Pause, Next move and Auto, then the
 * pace (Slow, Normal, Fast, the game's existing pace preference). Shown only while the computer has a step to make, or
 * while it is paused. Words wrap, never cut (core standard). Every button a {@link ReadableButton}.
 * <p>It keeps its room while hidden (v0.92.0; Mark, 11 Dec 2026, CCN: the battlefield shrank and grew back each time the bar
 * came and went, "even worse when I mouse over the new auto etc buttons"): the words and buttons go, the bar's height
 * stays, so nothing around it moves. {@link #setKeepRoom(boolean) setKeepRoom(false)} hides it altogether as before.
 *
 * <pre>
 *   BotStepBar bar = new BotStepBar(BotSteps.SHARED, new BotStepBar.Host() { ... });
 *   promptArea.add(bar);  ...  bar.refresh();   // after each step, from the game's refresh
 * </pre>
 */
public final class BotStepBar extends JPanel {
  /** What the bar needs from the game. Called on the display thread. */
  public interface Host {
    /** The computer player's name (VarRobot, Bernabotte...). */
    String botName();
    /** Has the computer a step to make now (its turn, or its answer in the person's turn)? */
    boolean botToPlay();
    /** Is it thinking now? */
    default boolean thinking() { return false; }
    /** Is its chosen step waiting for Next move? */
    default boolean holding() { return false; }
    /** The pace now: 0 Slow, 1 Normal, 2 Fast. */
    default int pace() { return BotSteps.paceIndex(); }
    /** The person chose a pace: set the game's pace preference (it sets {@code SeatPlayers.paceMs}). */
    void setPace(int index);
    /** The game's words for a key, or null (English then, {@link #EN}). */
    default String text(String key, Object... args) { return null; }
  }

  /** English for every key. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.botSteps.playing", "{0} is playing." },
      { "ui.botSteps.thinking", "{0} is thinking…" },
      { "ui.botSteps.held", "{0} has chosen its next step: press Next move to see it." },
      { "ui.botSteps.paused", "{0} is paused: press Next move for its next step, or Auto to let it play on." },
      { "ui.botSteps.pause", "Pause" },
      { "ui.botSteps.next", "Next move" },
      { "ui.botSteps.auto", "Auto" },
      { "ui.botSteps.pauseTip", "Stop {0} after the step it is making, so you can take in each one." },
      { "ui.botSteps.nextTip", "Let {0} make one more step, then pause again." },
      { "ui.botSteps.autoTip", "Let {0} play on by itself at the speed chosen." },
      { "ui.botSteps.speed", "Speed" },
      { "ui.botSteps.slow", "Slow" },
      { "ui.botSteps.normal", "Normal" },
      { "ui.botSteps.fast", "Fast" },
      { "ui.botSteps.speedTip", "How long {0} waits after each step (also in the module''s preferences)." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  private final BotSteps steps;
  private final Host host;
  private final JLabel words = new JLabel();
  private final JPanel bts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
  /** Keep the bar's room while hidden (the default), so the battlefield never moves for it. */
  private boolean keepRoom = true;
  /** Are the words and buttons showing? */
  private boolean shown;
  private final ReadableButton pause, next, auto;
  private final ReadableButton.Toggle[] pace = new ReadableButton.Toggle[3];
  private final JLabel speed = new JLabel();
  private final Runnable onChange = this::refresh;

  public BotStepBar(BotSteps steps, Host host) {
    super(new BorderLayout(10, 0));
    this.steps = steps == null ? BotSteps.SHARED : steps; this.host = host;
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
    words.setFont(words.getFont().deriveFont(Font.BOLD));
    add(words, BorderLayout.CENTER);
    bts.setOpaque(false);
    pause = button(Glyph.PAUSE, () -> this.steps.pause());
    next = button(Glyph.NEXT, () -> this.steps.next());
    auto = button(Glyph.PLAY, () -> this.steps.auto());
    bts.add(pause); bts.add(next); bts.add(auto);
    bts.add(Box.createHorizontalStrut(8)); bts.add(speed);
    ButtonGroup grp = new ButtonGroup();
    for (int i = 0; i < 3; i++) {
      final int k = i;
      pace[i] = new ReadableButton.Toggle();
      pace[i].setFocusable(false);
      pace[i].setMargin(new Insets(2, 6, 2, 6));
      pace[i].addActionListener(e -> { host.setPace(k); refresh(); });
      grp.add(pace[i]); bts.add(pace[i]);
    }
    add(bts, BorderLayout.EAST);
    this.steps.listen(onChange);
    refresh();
  }

  private ReadableButton button(Glyph g, Runnable r) {
    ReadableButton b = new ReadableButton(g);
    b.setFocusable(false); b.setIconTextGap(5);
    b.setMargin(new Insets(2, 8, 2, 8));
    b.addActionListener(e -> { r.run(); refresh(); });
    return b;
  }

  /** The game's words, or the English. */
  String t(String key, Object... args) {
    String v = null;
    try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.get(key);
    if (en == null) return key;
    return args.length == 0 ? en.replace("''", "'") : MessageFormat.format(en, args);
  }

  /** Should the bar be up: the computer has a step to make, or it is paused. */
  public boolean wanted() { return host.botToPlay() || (steps.paused() && host.holding()); }

  /** Bring the words and buttons up to date (and show or hide the bar). Display thread. */
  public void refresh() {
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::refresh); return; }
    String bot = host.botName();
    boolean paused = steps.paused();
    String key = host.holding() ? "ui.botSteps.held" : paused && !steps.granted() ? "ui.botSteps.paused" : host.thinking() ? "ui.botSteps.thinking" : "ui.botSteps.playing";
    words.setText("<html>" + esc(t(key, bot)) + "</html>");   // wraps: never cut
    pause.setText(t("ui.botSteps.pause")); next.setText(t("ui.botSteps.next")); auto.setText(t("ui.botSteps.auto"));
    pause.setToolTipText(t("ui.botSteps.pauseTip", bot)); next.setToolTipText(t("ui.botSteps.nextTip", bot)); auto.setToolTipText(t("ui.botSteps.autoTip", bot));
    pause.setEnabled(!paused || steps.granted());
    auto.setEnabled(paused);
    next.setEnabled(true);
    speed.setText(t("ui.botSteps.speed"));
    String[] pk = "ui.botSteps.slow ui.botSteps.normal ui.botSteps.fast".split(" ");   // not a { "key", "key" } pair: the translation tools read those as English
    int now = Math.max(0, Math.min(2, host.pace()));
    for (int i = 0; i < 3; i++) { pace[i].setText(t(pk[i])); pace[i].setToolTipText(t("ui.botSteps.speedTip", bot)); pace[i].setSelected(i == now); }
    boolean show = wanted();
    shown = show;
    if (words.isVisible() != show) { words.setVisible(show); bts.setVisible(show); }
    boolean vis = show || keepRoom;
    if (isVisible() != vis) setVisible(vis);
    revalidate(); repaint();
  }

  /** Whether the bar keeps its room while hidden (default true): the words and buttons go, its height stays. */
  public void setKeepRoom(boolean keep) { keepRoom = keep; refresh(); }
  /** Are the words and buttons showing (the computer has a step to make, or is paused)? */
  public boolean shown() { return shown; }

  /** The same height shown or hidden: the buttons' row (or the words, when they wrap to more), with the edges. */
  @Override public Dimension getPreferredSize() {
    if (shown || !keepRoom) return super.getPreferredSize();
    Insets in = getInsets(); Dimension b = bts.getPreferredSize(), w = words.getPreferredSize();
    return new Dimension(in.left + in.right + w.width + 10 + b.width, in.top + in.bottom + Math.max(b.height, w.height));
  }

  /** Stop listening (the game closed). */
  public void dispose() { steps.unlisten(onChange); }

  /** The button's words, the label's text for a test. */
  public String words() { String s = words.getText(); return s.replaceAll("<[^>]*>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"); }
  public ReadableButton pauseButton() { return pause; }
  public ReadableButton nextButton() { return next; }
  public ReadableButton autoButton() { return auto; }
  public AbstractButton paceButton(int i) { return pace[i]; }

  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** Drawn icons (no font may lack them): two bars, a triangle and bar, a triangle. */
  enum Glyph implements Icon {
    PAUSE, NEXT, PLAY;
    public int getIconWidth() { return 12; }
    public int getIconHeight() { return 12; }
    public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(c == null ? ReadableButton.TEXT : c.getForeground());
      if (this == PAUSE) { g.fillRect(x + 2, y + 1, 3, 10); g.fillRect(x + 7, y + 1, 3, 10); }
      else {
        Path2D p = new Path2D.Double();
        double w = this == NEXT ? 8 : 10;
        p.moveTo(x + 1, y + 1); p.lineTo(x + 1 + w, y + 6); p.lineTo(x + 1, y + 11); p.closePath();
        g.fill(p);
        if (this == NEXT) g.fillRect(x + 9, y + 1, 2, 10);
      }
      g.dispose();
    }
  }
}
