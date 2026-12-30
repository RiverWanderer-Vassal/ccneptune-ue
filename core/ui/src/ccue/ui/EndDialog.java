package ccue.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;

/**
 * The window at the end of a game or a Match (Mark, 11 Nov 2026): who won and how, the score side by side, and what
 * next (play again, change sides and play it as a Match, save and exit). The content comes from a {@link Model}, which
 * is asked again whenever a tick in it changes (the Match tie-breaks), so the result follows the choice at once.
 *
 * Core (from CCN, 29 Dec 2026): it holds no game types; the game supplies the text, the rows and the buttons
 * ({@link GameOver} builds the usual game-over and Match-over content from a game's figures).
 */
public final class EndDialog {
  private EndDialog() {}

  /** A score row: label, value for each column, a tick when it can be switched (null: none), bold when it decided. */
  public static final class Row {
    public final String label, a, b; public final Boolean tick; public final boolean decided; public final String tip;
    public Row(String label, String a, String b, Boolean tick, boolean decided, String tip) { this.label = label; this.a = a; this.b = b; this.tick = tick; this.decided = decided; this.tip = tip; }
    public Row(String label, String a, String b) { this(label, a, b, null, false, null); }
  }
  /** A button: its text, what it does, whether it is the main choice, and whether the window closes after it. */
  static final Color BLUE = new Color(0x2f6db5);
  /** The lines under the heading wrap at this width (the table and buttons set the rest). */
  static final int SUB_WIDTH = 560;
  public static final class Button {
    public final String text, tip; public final Runnable run; public final boolean primary, closes, enabled;
    /** Drawn blue, as a link out of the module (Log result… opens commandsandcolors.net). */
    public boolean blue;
    public Button(String text, String tip, Runnable run, boolean primary, boolean closes) { this(text, tip, run, primary, closes, true); }
    /** A button that may be greyed: a greyed one still shows its hover (why it is greyed). */
    public Button(String text, String tip, Runnable run, boolean primary, boolean closes, boolean enabled) { this.text = text; this.tip = tip; this.run = run; this.primary = primary; this.closes = closes; this.enabled = enabled; }
  }
  /** What the window shows; asked again after each tick. */
  public interface Model {
    String title();
    String heading();
    /** One or two lines under the heading (how it was won); may be empty. */
    String sub();
    /** The two columns' headings (sides or players), and which one won (0, 1, or -1). */
    String[] columns();
    int winnerColumn();
    List<Row> rows();
    /** A note under the table (e.g. how the tie-breaks work), or null. */
    String note();
    List<Button> buttons();
    /** A tick in row i changed. */
    default void ticked(int row, boolean on) { }
    /** The hover on column i's heading, or null. */
    default String columnTip(int i) { return null; }
  }

  static final Color PARCH = new Color(0xf3ecd6), INK = new Color(0x2e2414), DARK = new Color(0x2f3b2a), GOLD = new Color(0xd9a520), LINE = new Color(0xcdbf98), WIN = new Color(0xf7e4a8);

  /** Show the window (modeless) over the owner; returns it. */
  public static JDialog show(Component owner, Model m) {
    Window w = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
    JDialog d = new JDialog(w, m.title(), Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    JPanel root = new JPanel(new BorderLayout());
    d.setContentPane(root);
    Runnable[] fill = new Runnable[1];
    fill[0] = () -> { root.removeAll(); root.add(content(d, m, fill[0])); root.revalidate(); root.repaint(); };
    fill[0].run();
    d.getRootPane().putClientProperty(REFILL, fill[0]);
    d.pack();
    d.setMinimumSize(new Dimension(Math.max(520, d.getWidth()), d.getHeight()));
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
    return d;
  }

  static final String REFILL = "ccue.endDialog.refill";
  /** Ask the model again and redraw (something it shows arrived later, e.g. a web page read off the event thread). */
  public static void refresh(JDialog d) {
    if (d == null) return;
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(() -> refresh(d)); return; }
    Object r = d.getRootPane().getClientProperty(REFILL);
    if (r instanceof Runnable && d.isDisplayable()) { ((Runnable) r).run(); Dimension was = d.getSize(); d.pack(); d.setSize(Math.max(was.width, d.getWidth()), Math.max(was.height, d.getHeight())); }
  }

  /** The window's content (also used to draw it for checks and screenshots). */
  public static JComponent content(JDialog d, Model m, Runnable refill) {
    JPanel p = new JPanel(new BorderLayout(0, 10));
    p.setBackground(PARCH); p.setBorder(new EmptyBorder(16, 20, 14, 20));

    JPanel top = new JPanel(); top.setOpaque(false); top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
    JLabel h = new JLabel(m.heading()); h.setFont(h.getFont().deriveFont(Font.BOLD, 22f)); h.setForeground(INK); h.setAlignmentX(0);
    top.add(h);
    String sub = m.sub();
    if (sub != null && !sub.isEmpty()) {   // wrapped: a long lead-in line must not widen the window (Mark, 30 Dec 2026)
      JLabel s = new JLabel("<html><div style='width:" + SUB_WIDTH + "px'>" + sub.replace("\n", "<br>") + "</div></html>"); s.setFont(s.getFont().deriveFont(Font.PLAIN, 13f)); s.setForeground(INK.brighter()); s.setAlignmentX(0);
      s.setBorder(new EmptyBorder(4, 0, 0, 0)); top.add(s);
    }
    p.add(top, BorderLayout.NORTH);

    JPanel t = new JPanel(new GridBagLayout()); t.setOpaque(false);
    String[] cols = m.columns(); int win = m.winnerColumn();
    GridBagConstraints c = new GridBagConstraints(); c.gridy = 0; c.fill = GridBagConstraints.BOTH; c.insets = new Insets(0, 0, 0, 0);
    c.gridx = 0; c.weightx = 1; t.add(cell("", false, false, true), c);
    for (int i = 0; i < 2; i++) {
      c.gridx = 1 + i; c.weightx = 0;
      JComponent hd = cell(cols[i], true, i == win, true);
      String tip = m.columnTip(i); if (tip != null) hd.setToolTipText(Tip.wrap(tip));
      t.add(hd, c);
    }
    List<Row> rows = m.rows();
    for (int r = 0; r < rows.size(); r++) {
      Row row = rows.get(r); c.gridy = r + 1;
      JComponent lab;
      if (row.tick != null) {
        JCheckBox cb = new JCheckBox(row.label, row.tick); cb.setOpaque(false); cb.setForeground(INK); cb.setFont(cb.getFont().deriveFont(row.decided ? Font.BOLD : Font.PLAIN, 13f));
        final int ri = r;
        cb.addActionListener(e -> { m.ticked(ri, cb.isSelected()); if (refill != null) refill.run(); if (d != null) d.pack(); });
        JPanel w = new JPanel(new BorderLayout()); w.setOpaque(false); w.setBorder(new MatteBorder(0, 0, 1, 0, LINE)); w.add(cb); lab = w;
      } else lab = cell(row.label, row.decided, false, false);
      if (row.tip != null) lab.setToolTipText(Tip.wrap(row.tip));
      c.gridx = 0; c.weightx = 1; t.add(lab, c);
      c.gridx = 1; c.weightx = 0; t.add(cell(row.a, row.decided, win == 0, false), c);
      c.gridx = 2; t.add(cell(row.b, row.decided, win == 1, false), c);
    }
    JPanel mid = new JPanel(new BorderLayout(0, 8)); mid.setOpaque(false); mid.add(t, BorderLayout.NORTH);
    String note = m.note();
    if (note != null && !note.isEmpty()) {
      JLabel n = new JLabel("<html><div style='width:460px'>" + note.replace("\n", "<br>") + "</div></html>"); n.setFont(n.getFont().deriveFont(Font.ITALIC, 11.5f)); n.setForeground(new Color(0x6b5d40));
      mid.add(n, BorderLayout.CENTER);
    }
    p.add(mid, BorderLayout.CENTER);

    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); b.setOpaque(false);
    for (Button x : m.buttons()) {
      JButton jb = !x.blue ? new ReadableButton(x.text) : new ReadableButton(x.text) {
        @Override protected void paintComponent(Graphics g0) {
          if (!isEnabled()) { super.paintComponent(g0); return; }
          Graphics2D g = (Graphics2D) g0.create();
          try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight(), arc = Math.min(12, h - 2);
            g.setColor(getModel().isPressed() ? BLUE.darker() : getModel().isRollover() ? BLUE.brighter() : BLUE);
            g.fillRoundRect(1, 1, w - 3, h - 3, arc, arc);
            g.setColor(BLUE.darker()); g.drawRoundRect(1, 1, w - 3, h - 3, arc, arc);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ReadableButton.label(this, g, Color.WHITE);
          } finally { g.dispose(); }
        }
        @Override protected void paintBorder(Graphics g) { if (!isEnabled()) super.paintBorder(g); }
      };
      if (x.tip != null) jb.setToolTipText(Tip.wrap(x.tip));
      jb.setEnabled(x.enabled);
      if (x.blue) jb.setRolloverEnabled(true);
      if (x.primary) { jb.setFont(jb.getFont().deriveFont(Font.BOLD)); if (d != null) d.getRootPane().setDefaultButton(jb); }
      jb.addActionListener(e -> { if (x.closes && d != null) d.dispose(); x.run.run(); });
      b.add(jb);
    }
    p.add(b, BorderLayout.SOUTH);
    return p;
  }

  static JComponent cell(String text, boolean bold, boolean winner, boolean head) {
    JLabel l = new JLabel(text == null ? "" : text);
    l.setFont(l.getFont().deriveFont(bold || head ? Font.BOLD : Font.PLAIN, head ? 13.5f : 13f));
    l.setForeground(INK);
    l.setBorder(new javax.swing.border.CompoundBorder(new MatteBorder(0, 0, head ? 2 : 1, 0, head ? INK : LINE), new EmptyBorder(5, 10, 5, 10)));
    l.setHorizontalAlignment(head || !text.isEmpty() && Character.isDigit(text.charAt(0)) || text.startsWith("–") ? SwingConstants.CENTER : SwingConstants.LEADING);
    if (winner) { l.setOpaque(true); l.setBackground(WIN); }
    return l;
  }

  /** A list of buttons (helper for models). */
  public static List<Button> buttons(Button... b) { List<Button> l = new ArrayList<>(); for (Button x : b) if (x != null) l.add(x); return l; }
  /** Draw a model's window content at the given size (screenshots and checks: no window needed). */
  public static java.awt.image.BufferedImage render(Model m, int w) {
    JComponent c = content(null, m, null);
    JPanel frame = new JPanel(new BorderLayout()); frame.add(c);
    Dimension pref = frame.getPreferredSize(); frame.setSize(Math.max(w, pref.width), pref.height); layout(frame);
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); frame.printAll(g); g.dispose();
    return im;
  }
  static void layout(Component c) { c.doLayout(); if (c instanceof Container) for (Component x : ((Container) c).getComponents()) layout(x); }
}
