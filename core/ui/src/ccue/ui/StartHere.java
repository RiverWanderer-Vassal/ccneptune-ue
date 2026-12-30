package ccue.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/**
 * The First battle path (core standard "First battle path (Start here)"; CCN UE, Mark, 13 Dec 2026: "full release ...
 * it's a beast, so I think players need an 'easy in'"; for every module from the 29 Dec 2026 review): the Start
 * Screen's <b>Start here</b> (framed in gold) opens three steps to a first battle against the computer: the rules
 * lessons, the module course, then a small even battle from the base game; that battle shows a hint for each step of
 * the player's turn in a small window of its own over the lower part of the battle log (never in the prompt area: core
 * "Steady battlefield"). Both end once the player has finished a battle against the computer. Players who chose a
 * classic look are never shown Start here. The game supplies the starter battles, the lessons' state, the hint text and
 * its words ({@code ui.first.*}).
 */
public final class StartHere {
  private StartHere() {}
  public static final Color INK = new Color(0x2b2418), PAPER = new Color(0xf8f3e4), LINE = new Color(0xc9b88f), BROWN = new Color(0x6b5a37),
      DONE = new Color(0x2e6b2e), TINT = new Color(0xf0e6c8), GOLD = new Color(0xe8c870);

  /** The game's words. */
  public interface Words { String t(String key, Object... args); }

  /** The step suggested (1 to 3), as the Start Screen's "Start here · step N of 3" says: the module course for those who
   *  know the board game, else the rules; the battle once both are done. */
  public static int suggested(boolean rulesDone, boolean moduleDone, boolean knowsBoardGame) {
    return knowsBoardGame || rulesDone ? (moduleDone ? 3 : 2) : 1;
  }

  /** The Start Screen's Start here button framed in gold (Mark, 15 Dec 2026: "gold then"): a frame round the button, the
   *  button's own face untouched (a border of its own changes the Mac's button). Twice is the same as once. */
  public static void goldFrame(Container page, String label) {
    JButton b = findButton(page, label);
    if (b == null || b.getParent() == null || "first.gold".equals(b.getParent().getName())) return;
    Container row = b.getParent(); int at = -1;
    for (int i = 0; i < row.getComponentCount(); i++) if (row.getComponent(i) == b) at = i;
    JPanel frame = new JPanel(new BorderLayout()) {
      @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(GOLD); g2.setStroke(new BasicStroke(3f));
        g2.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 12, 12); g2.dispose();
      }
    };
    frame.setName("first.gold"); frame.setOpaque(false); frame.setBorder(new EmptyBorder(4, 4, 4, 4));
    row.remove(b); frame.add(b); row.add(frame, at);
    row.revalidate(); row.repaint();
  }
  public static JButton findButton(Container c, String label) {
    for (Component k : c.getComponents()) {
      if (k instanceof JButton && label.equals(((JButton) k).getText())) return (JButton) k;
      if (k instanceof Container) { JButton b = findButton((Container) k, label); if (b != null) return b; }
    }
    return null;
  }

  /** A starter battle: its code and its button's label (html). */
  public static final class Starter {
    public final String code, labelHtml;
    public Starter(String code, String labelHtml) { this.code = code; this.labelHtml = labelHtml; }
  }
  /** What the Start here window needs from the module. */
  public static class Host {
    public Words words = (k, a) -> k;
    /** The player said they know the board game (Quick setup). */
    public boolean knowsBoardGame, rulesDone, moduleDone;
    public List<Starter> starters = Collections.emptyList();
    /** "base" (the rules) or "module", started at its first lesson not done. */
    public Consumer<String> openCourse = c -> { };
    /** Open the scenario browser on this starter, a side at random, against the computer. */
    public Consumer<String> play = c -> { };
    /** Start this starter's battle at once, a side at random, against the computer (core v0.167.0; the 30 Dec 2026
     *  review: "Start here stops one page short", the player still had to find Start in the browser). When set it is
     *  used in place of {@link #play}: Start here ends in the battle. */
    public Consumer<String> start;
    public BooleanSupplier hintsOn = () -> true;
    public Consumer<Boolean> setHints = v -> { };
    /** "Don't show Start here again". */
    public Runnable never = () -> { };
    /** The OneWindow key, for one at a time across the module's windows (null: none). */
    public String windowKey;
    /** Leave a step out when the module has no such course (core v0.150.0; CCSB, CCM and Neptune have no lessons): the
     *  steps left are shown in order, and the game's own words (ui.first.intro, ui.first.stepN) number them, e.g. with
     *  neither course the battle alone, under the game's "Your first battle" words. */
    public boolean rulesStep = true, moduleStep = true;
  }

  /** A battle the game could offer as a first battle, with what the rule needs to know (core v0.167.0; the 30 Dec 2026
   *  review: Medieval offered a new player a tournament round that needs the Crusades box). */
  public static final class Candidate {
    public final String code, labelHtml;
    /** Whether it can be played against the computer, whether it is a tournament round (or a special event), whether
     *  the player owns every box it needs. */
    public final boolean vsComputer, tournament, boxesOwned;
    /** Its size (units on the board, or any measure where smaller is easier), and how even it is: 0 for even, larger
     *  the more one side is favoured (for example |wins A - wins B| / games), unknown as 0.5. */
    public final int size; public final double lopsided;
    public Candidate(String code, String labelHtml, boolean vsComputer, boolean tournament, boolean boxesOwned, int size, double lopsided) {
      this.code = code; this.labelHtml = labelHtml; this.vsComputer = vsComputer; this.tournament = tournament;
      this.boxesOwned = boxesOwned; this.size = size; this.lopsided = lopsided;
    }
  }
  /** The first battles by rule, the same in every game: only battles that can be played against the computer, that are
   *  not tournament rounds, and whose boxes the player owns (the base game's always); of those the most even, then the
   *  smallest, then by code; at most {@code max}. A game may name its own starters ahead of the rest ({@code first},
   *  each still checked against the rule). */
  public static List<Starter> starters(List<Candidate> all, List<String> first, int max) {
    List<Candidate> ok = new ArrayList<>();
    for (Candidate c : all) if (c.vsComputer && !c.tournament && c.boxesOwned) ok.add(c);
    List<Candidate> named = new ArrayList<>();
    if (first != null) for (String code : first) for (Candidate c : ok) if (c.code.equals(code) && !named.contains(c)) named.add(c);
    List<Candidate> rest = new ArrayList<>(ok); rest.removeAll(named);
    rest.sort(Comparator.<Candidate>comparingDouble(c -> Math.round(c.lopsided * 10) / 10.0).thenComparingInt(c -> c.size).thenComparing(c -> c.code));
    List<Starter> out = new ArrayList<>();
    for (Candidate c : named) if (out.size() < max) out.add(new Starter(c.code, c.labelHtml));
    for (Candidate c : rest) if (out.size() < max) out.add(new Starter(c.code, c.labelHtml));
    return out;
  }

  /** How many steps the window shows (1 to 3), for the Start Screen's "step N of M". */
  public static int steps(Host h) { return 1 + (h.rulesStep ? 1 : 0) + (h.moduleStep ? 1 : 0); }
  /** The step suggested, counted among the steps shown (1 .. steps(h)). */
  public static int suggested(Host h) {
    int full = suggested(h.rulesDone || !h.rulesStep, h.moduleDone || !h.moduleStep, h.knowsBoardGame);   // 1..3, a step left out counts as done
    return full - (full > 1 && !h.rulesStep ? 1 : 0) - (full > 2 && !h.moduleStep ? 1 : 0);
  }

  /** The Start here window now open, if any. */
  public static JDialog open;

  /** The Start here window (one at a time); every way on closes it first. */
  public static JDialog show(Window owner, Host h) {
    if (open != null && open.isDisplayable()) { open.toFront(); return open; }
    Words w = h.words;
    JDialog d = new JDialog(owner, w.t("ui.first.title"), Dialog.ModalityType.MODELESS);
    open = d;
    JPanel root = new JPanel(); root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
    root.setBackground(PAPER); root.setBorder(new EmptyBorder(16, 20, 14, 20));
    root.add(text("<b style='font-size:15pt'>" + w.t("ui.first.title") + "</b><br>" + w.t("ui.first.intro"), 640));
    root.add(Box.createVerticalStrut(10));
    int suggest = suggested(h), at = 0;
    if (h.rulesStep) {
      at++;
      root.add(step(w, w.t("ui.first.step1"), w.t("ui.first.step1Text"), h.rulesDone, suggest == at, button(w.t("ui.first.startRules"), () -> { d.dispose(); h.openCourse.accept("base"); })));
      root.add(Box.createVerticalStrut(8));
    }
    if (h.moduleStep) {
      at++;
      root.add(step(w, w.t("ui.first.step2"), w.t("ui.first.step2Text"), h.moduleDone, suggest == at, button(w.t("ui.first.startModule"), () -> { d.dispose(); h.openCourse.accept("module"); })));
      root.add(Box.createVerticalStrut(8));
    }
    at++;
    JPanel battles = new JPanel(new GridLayout(0, 1, 0, 4)); battles.setOpaque(false);
    for (Starter s : h.starters) {
      JButton b = button(s.labelHtml, () -> { d.dispose(); (h.start != null ? h.start : h.play).accept(s.code); });
      b.setName("first.play." + s.code); b.setHorizontalAlignment(SwingConstants.LEFT);
      battles.add(b);
    }
    root.add(step(w, w.t("ui.first.step3"), w.t("ui.first.step3Text"), false, suggest == at, battles));
    root.add(Box.createVerticalStrut(10));
    JCheckBox hints = new JCheckBox(w.t("ui.first.hints"), h.hintsOn.getAsBoolean()); hints.setOpaque(false);
    hints.addActionListener(e -> h.setHints.accept(hints.isSelected()));
    JPanel foot = new JPanel(new BorderLayout(10, 0)); foot.setOpaque(false); foot.setAlignmentX(0f);
    JPanel left = new JPanel(new GridLayout(0, 1)); left.setOpaque(false); left.add(hints);
    JCheckBox never = new JCheckBox(w.t("ui.first.never")); never.setOpaque(false);
    never.addActionListener(e -> { if (never.isSelected()) h.never.run(); });
    left.add(never);
    foot.add(left, BorderLayout.CENTER);
    JButton close = button(w.t("ui.first.close"), d::dispose);
    JPanel cp = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); cp.setOpaque(false); cp.add(close);
    foot.add(cp, BorderLayout.EAST);
    root.add(foot);
    d.setContentPane(root); d.getRootPane().setDefaultButton(close);
    d.pack(); d.setResizable(false); d.setLocationRelativeTo(owner);
    if (h.windowKey != null) OneWindow.track(h.windowKey, d);
    d.setVisible(true);
    return d;
  }

  static JComponent step(Words w, String head, String body, boolean done, boolean suggested, JComponent action) {
    JPanel p = new JPanel(new BorderLayout(0, 6)); p.setAlignmentX(0f);
    p.setBackground(suggested ? TINT : PAPER);
    p.setBorder(new CompoundBorder(new LineBorder(suggested ? BROWN : LINE, suggested ? 2 : 1, true), new EmptyBorder(8, 12, 10, 12)));
    String tag = done ? " &nbsp;<span style='color:#2e6b2e'>\u2713 " + w.t("ui.first.done") + "</span>"
        : suggested ? " &nbsp;<span style='color:#6b5a37'>" + w.t("ui.first.suggested") + "</span>" : "";
    p.add(text("<b style='font-size:12pt'>" + head + "</b>" + tag + "<br>" + body, 470), BorderLayout.NORTH);
    JPanel a = new JPanel(new BorderLayout()); a.setOpaque(false); a.add(action, action instanceof JPanel ? BorderLayout.CENTER : BorderLayout.WEST);
    p.add(a, BorderLayout.CENTER);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
    return p;
  }
  static JLabel text(String html, int width) {
    JLabel l = new JLabel("<html><body style='width:" + width + "px'>" + html + "</body></html>");
    l.setForeground(INK); l.setAlignmentX(0f);
    return l;
  }
  static JButton button(String label, Runnable r) {
    JButton b = new ReadableButton(label); b.setFocusable(true);
    b.addActionListener(e -> r.run());
    return b;
  }

  /**
   * The hint window of a first battle: a short, narrow window over the lower part of the battle log (as wide as it; the
   * screen's right edge without one), in front of its game window only while that window is active, never taking the
   * keyboard; it follows the game five times a second and closes when text() gives null (the game gone or another) or
   * the game window is no longer shown. Hide closes it; Stop hints also runs stopAll.
   */
  public static final class Hints {
    public final JDialog win; final JLabel body = new JLabel(); final Supplier<String> text; final BooleanSupplier over;
    final Runnable onOver, onClose; final String logPane; final javax.swing.Timer timer; String shown; boolean overTold; Point placedAt;

    public Hints(Window owner, Words w, Supplier<String> text, BooleanSupplier over, Runnable onOver, Runnable stopAll, String logPane, Runnable onClose) {
      this.text = text; this.over = over; this.onOver = onOver; this.logPane = logPane; this.onClose = onClose;
      win = new JDialog(owner, w.t("ui.first.hintsTitle"), Dialog.ModalityType.MODELESS);
      win.setFocusableWindowState(false);
      JPanel root = new JPanel(new BorderLayout(0, 8)); root.setBackground(PAPER); root.setBorder(new EmptyBorder(10, 12, 10, 12));
      body.setForeground(INK); body.setVerticalAlignment(SwingConstants.TOP);
      root.add(body, BorderLayout.CENTER);
      JPanel bp = new JPanel(new GridLayout(0, 1, 0, 4)); bp.setOpaque(false);
      bp.add(button(w.t("ui.first.hide"), this::close));
      bp.add(button(w.t("ui.first.stop"), () -> { stopAll.run(); close(); }));
      root.add(bp, BorderLayout.SOUTH);
      win.setContentPane(root);
      timer = new javax.swing.Timer(200, e -> follow());
    }
    public void start() { timer.start(); follow(); }
    public void close() { timer.stop(); win.dispose(); if (onClose != null) onClose.run(); }
    public void follow() {
      String t = owner() == null || !owner().isShowing() ? null : text.get();
      if (t == null) { close(); return; }
      boolean front = owner().isActive();
      if (win.isAlwaysOnTop() != front) win.setAlwaysOnTop(front);
      if (over.getAsBoolean() && !overTold) { overTold = true; onOver.run(); }
      if (t.equals(shown)) return;
      shown = t;
      Component lp = logPane == null ? null : find(owner(), logPane);
      Rectangle lr = lp != null && lp.isShowing() ? new Rectangle(lp.getLocationOnScreen(), lp.getSize()) : null;
      int textW = lr != null ? Math.max(150, lr.width - 64) : 290;
      body.setText("<html><body style='width:" + textW + "px;font-size:12px'>" + t + "</body></html>");
      win.pack();
      boolean moved = placedAt != null && !placedAt.equals(win.getLocation());   // the player moved it: it stays there
      if (!win.isVisible() || !moved) {
        Rectangle scr = owner().getGraphicsConfiguration().getBounds();
        Point at = lr != null ? new Point(lr.x + lr.width - win.getWidth(), lr.y + lr.height - win.getHeight() - 4)
            : new Point(scr.x + scr.width - win.getWidth() - 12, scr.y + 110);
        win.setLocation(at); placedAt = win.getLocation();
        if (!win.isVisible()) win.setVisible(true);
      }
    }
    static Component find(Container c, String name) {
      if (c == null) return null;
      for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; if (k instanceof Container) { Component f = find((Container) k, name); if (f != null) return f; } }
      return null;
    }
    Window owner() { return win.getOwner(); }
  }
}
