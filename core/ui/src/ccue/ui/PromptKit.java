package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The prompt strip's buttons and tag (core standard "Prompt buttons", Mark, 1 Dec 2026: "your prompts are too discreet.
 * Bigger buttons in the prompt area and colour coding would help"; "it's GO!!! apply the principles to core as well!").
 *
 * <p>Four roles, each with its own colour, shape and place, so colour is never the only signal:
 * <ul>
 * <li>{@link Role#GO}: the step's main way on. Solid green, white bold; first after the sentence; a tick when it ends a step.
 * <li>{@link Role#OPTIONAL}: spends a card or counter, or adds something. Solid blue, white bold; last in the row.
 * <li>{@link Role#DECLINE}: Cancel, Stay, Not now, Back. Hollow parchment with a brown edge, dark brown bold.
 * <li>{@link Role#COSTLY}: gives something up (ends a phase with units still able to act). Solid red, white bold, the
 *     white octagon with "!" of {@link EndTurnCue}; its words say what is lost.
 * </ul>
 * Buttons are {@link #HEIGHT} px high, short (the explanation goes in the hover; Mark: "I don't like long buttons"), and a
 * label too wide wraps inside its button, never cut. Icons on spend buttons are scaled to {@link #iconHeight()}.
 * A button that cannot be used now stays readable: use {@link FrontDoor#available}, never {@code setEnabled(false)}.
 *
 * <p>The {@link Tag} goes before the sentence: YOUR MOVE (a forced step), YOUR CHOICE (an optional one), WAITING, NO CHOICE
 * (the game acts unasked and says so); with both sides held on one screen, the side's own name ("SPANISH CHOICE"),
 * tinted in that army's colour. Once the tag says the step is yours, the sentence does not start with the side's name.
 */
public final class PromptKit {
  private PromptKit() {}

  public enum Role { GO, OPTIONAL, DECLINE, COSTLY }

  public static final Color GO = new Color(0x2e6b2e), OPTIONAL = new Color(0x2f5d8a), COSTLY = new Color(0xa3261c);
  public static final Color DECLINE_FACE = new Color(0xfbf5e3), DECLINE_EDGE = new Color(0x8c7a52), DECLINE_TEXT = new Color(0x3d2e14);
  /** Button height, side padding, corner radius and the gap between buttons (px, before any UI scale). */
  public static final int HEIGHT = 34, PAD = 16, CORNER = 7, GAP = 10;
  /** A greyed prompt button: solid stone face, label 6:1 (as {@code ReadableButton}; Mark, 3 Dec 2026). */
  public static final Color OFF_FACE = new Color(0xd6d3c9), OFF_EDGE = new Color(0xa29e91), OFF_TEXT = new Color(0x4a4944);
  /** The widest a label runs before it wraps inside its button. */
  public static final int MAX_LABEL_W = 280;
  static final String ROLE = "ccue.promptKit.role", TICK = "ccue.promptKit.tick", PLAIN = "ccue.promptKit.text";

  /** The icon height on a button: about two thirds of the button. */
  public static int iconHeight() { return Math.round(HEIGHT * 2 / 3f); }

  /** A prompt button. {@code icon} may be null. */
  public static JButton button(String text, Role role, Icon icon, Runnable action) {
    JButton b = new Btn();
    b.setIcon(icon); b.setIconTextGap(7);
    setText(b, text);
    setRole(b, role, false);
    if (action != null) b.addActionListener(e -> action.run());
    return b;
  }

  /** Changes a button's role (an end-turn button turning from Costly to Go with a tick when nothing is left). */
  public static void setRole(JButton b, Role role, boolean tick) {
    b.putClientProperty(ROLE, role); b.putClientProperty(TICK, tick && role == Role.GO);
    b.setFont(b.getFont().deriveFont(Font.BOLD, role == Role.GO ? 15f : 14f));
    if (role == Role.COSTLY) b.setIcon(EndTurnCue.icon(true, 14));
    else if (Boolean.TRUE.equals(b.getClientProperty(TICK))) b.setIcon(EndTurnCue.icon(false, 14));
    else if (b.getIcon() != null && b.getIcon().getClass().getEnclosingClass() == EndTurnCue.class) b.setIcon(null);
    setText(b, text(b));
    b.revalidate(); b.repaint();
  }
  public static Role role(JButton b) { Object r = b.getClientProperty(ROLE); return r instanceof Role ? (Role) r : null; }
  /** The button's plain label (without the wrapping markup). */
  public static String text(JButton b) { Object t = b.getClientProperty(PLAIN); return t instanceof String ? (String) t : b.getText(); }

  /** Sets the label, wrapping it inside the button when wider than {@link #MAX_LABEL_W} (wrap, never truncate). */
  public static void setText(JButton b, String text) {
    b.putClientProperty(PLAIN, text);
    if (text == null) { b.setText(null); return; }
    FontMetrics fm = b.getFontMetrics(b.getFont());
    if (fm.stringWidth(text) <= MAX_LABEL_W || text.startsWith("<html>")) b.setText(text);
    else b.setText("<html><div style='width:" + MAX_LABEL_W + "px;text-align:center'>" + esc(text) + "</div></html>");
  }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** Lays out the strip's buttons in place: Go first, Decline and Costly next, Optional last (the order given within). */
  public static java.util.List<JButton> ordered(java.util.List<JButton> bs) {
    java.util.List<JButton> out = new java.util.ArrayList<>();
    for (Role r : new Role[] { Role.GO, Role.DECLINE, Role.COSTLY, Role.OPTIONAL, null })
      for (JButton b : bs) if (role(b) == r) out.add(b);
    return out;
  }

  /** The button's face colour for its role (null: hollow). */
  static Color face(Role r) { return r == Role.GO ? GO : r == Role.OPTIONAL ? OPTIONAL : r == Role.COSTLY ? COSTLY : null; }

  static final class Btn extends JButton {
    Btn() {
      setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false); setOpaque(false);
      setRolloverEnabled(true);
      setMargin(new Insets(0, PAD, 0, PAD));
      setBorder(BorderFactory.createEmptyBorder(3, PAD, 3, PAD));
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    @Override public void updateUI() { setUI(new javax.swing.plaf.basic.BasicButtonUI() {
      // greyed labels in the button's own colour (Swing's default is an embossed pale grey nobody can read)
      @Override protected void paintText(Graphics g, JComponent c, Rectangle tr, String text) {
        AbstractButton b = (AbstractButton) c; FontMetrics fm = c.getFontMetrics(c.getFont());
        g.setColor(b.getForeground());
        Graphics2D g2 = (Graphics2D) g; g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(c.getFont()); g2.drawString(text, tr.x + getTextShiftOffset(), tr.y + fm.getAscent() + getTextShiftOffset());
      }
    }); }
    @Override public Dimension getPreferredSize() {
      Dimension d = super.getPreferredSize();
      return new Dimension(Math.max(d.width, PromptKit.HEIGHT + 20), Math.max(PromptKit.HEIGHT, d.height));
    }
    @Override public Dimension getMinimumSize() { return getPreferredSize(); }
    @Override public Dimension getMaximumSize() { return getPreferredSize(); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Role r = role(this); boolean off = FrontDoor.suppressed(this) || !isEnabled();
      Color face = face(r);
      ButtonModel m = getModel();
      RoundRectangle2D box = new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, CORNER * 2, CORNER * 2);
      Color fill = face != null ? face : DECLINE_FACE, edge = face != null ? face.darker() : DECLINE_EDGE;
      if (off) { fill = OFF_FACE; edge = OFF_EDGE; }   // the readable greyed look (standard "Greyed buttons readable everywhere")
      else if (m.isPressed()) fill = face != null ? face.darker() : mix(DECLINE_FACE, DECLINE_EDGE, 0.25);
      else if (m.isRollover()) fill = face != null ? mix(face, Color.WHITE, 0.12) : mix(DECLINE_FACE, DECLINE_EDGE, 0.12);
      g.setColor(fill); g.fill(box);
      g.setColor(edge); g.setStroke(new BasicStroke(face != null ? 1.5f : 2f)); g.draw(box);
      if (isFocusOwner() && !off) {
        g.setColor(new Color(0xd4af37)); g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(3, 3, getWidth() - 6, getHeight() - 6, CORNER * 2 - 2, CORNER * 2 - 2));
      }
      g.dispose();
      // text colour: white on a solid face, dark brown on the hollow one; dimmed but readable when unavailable
      Color fg = face != null ? Color.WHITE : DECLINE_TEXT;
      if (off) fg = OFF_TEXT;
      setForeground(fg);
      super.paintComponent(g0);
      if (off) ReadableButton.mask(this, g0, CORNER * 2);   // the greyed mask over face, picture and label (Mark, 31 Dec 2026)
    }
    @Override public void setForeground(Color c) { if (c != null && !c.equals(getForeground())) super.setForeground(c); }
  }

  static Color mix(Color a, Color b, double t) {
    return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }

  // ---------------------------------------------------------------- icons

  /** A picture scaled to the button's icon height (its shape kept), e.g. a Tactician card, a counter. */
  public static Icon picture(Image im) {
    if (im == null) return null;
    int h = iconHeight(), w0 = im.getWidth(null), h0 = im.getHeight(null);
    if (w0 <= 0 || h0 <= 0) return null;
    int w = Math.max(1, Math.round((float) w0 * h / h0));
    BufferedImage out = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_ARGB);   // drawn at 2x, shown at 1x: crisp on Retina
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(im, 0, 0, w * 2, h * 2, null); g.dispose();
    return new HalfIcon(out);
  }

  /** The game's own "May Ignore" art (the official mark, cut from the publisher's reference card), or null. */
  private static volatile Image ignoreFlagArt;
  /**
   * Supply the official "May Ignore" mark (Mark, 1 Dec 2026: "use the official GMT ignore flag icon please"): each game
   * sets it from its own art at start-up (core holds no publisher art); until then the drawn mark stands in. Games draw
   * the same image on the battlefield's retreat labels (ignoreFlagArt()).
   */
  public static void setIgnoreFlagArt(Image im) { ignoreFlagArt = im; }
  /** The official "May Ignore" mark the game supplied, or null. */
  public static Image ignoreFlagArt() { return ignoreFlagArt; }

  /** The "May Ignore" mark of the reference cards, at the icon height: the game's official art on a white tile (as on the
   *  card) when supplied, otherwise a drawn stand-in (a black flag struck through with a red cross). */
  public static Icon ignoreFlag() {
    final Image art = ignoreFlagArt;
    if (art != null && art.getWidth(null) > 0 && art.getHeight(null) > 0) {
      final int h = iconHeight(), w = Math.max(h, Math.round((float) h * art.getWidth(null) / art.getHeight(null)));
      return new Icon() {
        public int getIconWidth() { return w; }
        public int getIconHeight() { return h; }
        public void paintIcon(Component c, Graphics g0, int x, int y) {
          Graphics2D g = (Graphics2D) g0.create();
          g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
          g.translate(x, y);
          g.setColor(Color.WHITE); g.fill(new RoundRectangle2D.Double(0, 0, w, h, 4, 4));
          int pad = Math.max(1, h / 12), ih = h - 2 * pad, iw = Math.round((float) ih * art.getWidth(null) / art.getHeight(null));
          g.drawImage(art, (w - iw) / 2, pad, iw, ih, null);
          g.dispose();
        }
      };
    }
    final int h = iconHeight(), w = Math.round(h * 1.15f);
    return new Icon() {
      public int getIconWidth() { return w; }
      public int getIconHeight() { return h; }
      public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(x, y);
        g.setColor(Color.WHITE); g.fill(new RoundRectangle2D.Double(0, 0, w, h, 4, 4));
        g.setColor(new Color(0x1a1a1a));
        g.setStroke(new BasicStroke(Math.max(1.5f, h / 12f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(w * 0.22, h * 0.14, w * 0.22, h * 0.9));   // the staff
        Path2D f = new Path2D.Double();   // the flag, a little waved
        f.moveTo(w * 0.24, h * 0.16); f.curveTo(w * 0.45, h * 0.06, w * 0.6, h * 0.26, w * 0.84, h * 0.16);
        f.lineTo(w * 0.84, h * 0.56); f.curveTo(w * 0.6, h * 0.66, w * 0.45, h * 0.46, w * 0.24, h * 0.56); f.closePath();
        g.fill(f);
        g.setColor(new Color(0xd0021b)); g.setStroke(new BasicStroke(Math.max(1.8f, h / 9f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(w * 0.12, h * 0.1, w * 0.9, h * 0.9)); g.draw(new Line2D.Double(w * 0.9, h * 0.1, w * 0.12, h * 0.9));
        g.dispose();
      }
    };
  }

  /** Icons with counts side by side, as on the reference cards: e.g. the crossed flag ×2 and an Iron Will counter ×1. A
   *  count of 0 or less shows the icon alone. Text in the button's own colour. */
  public static Icon counts(Object... iconThenCount) {
    final java.util.List<Icon> icons = new java.util.ArrayList<>(); final java.util.List<Integer> ns = new java.util.ArrayList<>();
    for (int i = 0; i + 1 < iconThenCount.length; i += 2) { if (iconThenCount[i] != null) { icons.add((Icon) iconThenCount[i]); ns.add((Integer) iconThenCount[i + 1]); } }
    final Font f = new JLabel().getFont().deriveFont(Font.BOLD, 14f);
    final FontMetrics fm = new JLabel().getFontMetrics(f);
    int w = 0, h = iconHeight();
    for (int i = 0; i < icons.size(); i++) { w += icons.get(i).getIconWidth() + (ns.get(i) > 0 ? 4 + fm.stringWidth("×" + ns.get(i)) : 0) + (i > 0 ? 10 : 0); h = Math.max(h, icons.get(i).getIconHeight()); }
    final int W = w, H = h;
    return new Icon() {
      public int getIconWidth() { return W; }
      public int getIconHeight() { return H; }
      public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int cx = x;
        for (int i = 0; i < icons.size(); i++) {
          if (i > 0) cx += 10;
          Icon ic = icons.get(i); ic.paintIcon(c, g, cx, y + (H - ic.getIconHeight()) / 2); cx += ic.getIconWidth();
          if (ns.get(i) > 0) {
            g.setFont(f); g.setColor(c != null ? c.getForeground() : Color.WHITE);
            cx += 4; g.drawString("×" + ns.get(i), cx, y + (H + fm.getAscent() - fm.getDescent()) / 2); cx += fm.stringWidth("×" + ns.get(i));
          }
        }
        g.dispose();
      }
    };
  }

  /** An image drawn at half its pixel size (made at 2x for sharp scaling). */
  static final class HalfIcon implements Icon {
    final BufferedImage im; HalfIcon(BufferedImage im) { this.im = im; }
    public int getIconWidth() { return im.getWidth() / 2; }
    public int getIconHeight() { return im.getHeight() / 2; }
    public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.drawImage(im, x, y, getIconWidth(), getIconHeight(), null); g.dispose();
    }
  }

  // ---------------------------------------------------------------- the tag

  /** What the step is for the player at this screen. */
  public enum Step { MOVE, CHOICE, WAITING, NO_CHOICE }
  public static final Color TAG_MOVE = new Color(0x9a5a00), TAG_CHOICE = new Color(0x2f5d8a), TAG_WAITING = new Color(0x707070), TAG_NO_CHOICE = new Color(0x5e5e5e);

  /** The tag before the prompt's sentence. Hidden until {@link #set} is called. */
  public static final class Tag extends JLabel {
    Color bg = TAG_CHOICE;
    public Tag() {
      setFont(getFont().deriveFont(Font.BOLD, 12f)); setForeground(Color.WHITE);
      setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9)); setVisible(false); setName("prompt.tag");
    }
    /**
     * Shows the tag. {@code words}: the words for MOVE, CHOICE, WAITING and NO_CHOICE in the game's language (e.g. "YOUR
     * MOVE", or with both sides held here "SPANISH CHOICE": the scenario's own side name); {@code tint}: the army's colour
     * when a side is named, else null for the step's own colour.
     */
    public void set(Step step, String words, Color tint) {
      if (step == null || words == null) { setVisible(false); return; }
      Color base = step == Step.MOVE ? TAG_MOVE : step == Step.CHOICE ? TAG_CHOICE : step == Step.WAITING ? TAG_WAITING : TAG_NO_CHOICE;
      bg = tint != null && (step == Step.MOVE || step == Step.CHOICE) ? readable(tint) : base;
      setText(words.toUpperCase(getLocale())); setVisible(true); repaint();
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(bg); g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 6, 6)); g.dispose();
      super.paintComponent(g0);
    }
  }

  /** An army colour darkened until white text on it reads (contrast at least 4.5:1). */
  public static Color readable(Color c) {
    Color x = c;
    for (int i = 0; i < 12 && contrast(x, Color.WHITE) < 4.5; i++) x = mix(x, Color.BLACK, 0.15);
    return x;
  }
  static double lum(Color c) {
    double[] v = { c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0 };
    for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
    return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
  }
  public static double contrast(Color a, Color b) { double x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }
}
