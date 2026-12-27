package ccue.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/**
 * A push button whose greyed (disabled) state stays easy to read (docs/standards.md, "Greyed buttons readable"; Mark,
 * 3 Dec 2026, CCN 0.1.309's side panel: "learn how to properly grey out buttons - they should still be readable!!").
 *
 * <p>Enabled, it is the platform's own button, untouched. Disabled, it no longer leaves the look to the platform (the Mac
 * draws a see-through face with light grey text, which on a dark panel is grey on grey, about 1.5:1): it draws a solid
 * muted face ({@link #FACE}, a stone grey clearly unlike the white of an enabled button) with a soft edge and its label in
 * {@link #TEXT}, 5.9:1 against the face (WCAG AA asks 4.5:1). Its picture is kept at {@link #ICON_ALPHA}; an icon that
 * draws its own greyed state ({@link SelfDimming}, such as Undo's and Redo's arrows) is drawn as it asks. A button
 * without a face (no content area or border, such as a link) keeps the platform's drawing but takes a text colour that
 * reads on its panel ({@link #TEXT_ON_DARK} on a dark one). Nothing else changes: it is still disabled (no click, no focus), its hover still says why.
 *
 * <p>Use it everywhere in place of {@code new JButton(…)} (and {@link Toggle} for {@code JToggleButton}); buttons that
 * draw themselves ({@code PromptKit}, {@code BrowserLook.Flat}) already follow the rule. {@code FrontDoor.available}
 * stays for buttons that must keep taking clicks while unavailable.
 */
public class ReadableButton extends JButton {
  /** The face of a greyed button: stone grey, unlike an enabled button's white, on a dark or a light panel. */
  public static final Color FACE = new Color(0xd6d3c9);
  /** The edge of a greyed button's face. */
  public static final Color EDGE = new Color(0xa29e91);
  /** A greyed button's label: 5.9:1 on {@link #FACE}. */
  public static final Color TEXT = new Color(0x4a4944);
  /** A greyed label on a dark panel when the button has no face of its own. */
  public static final Color TEXT_ON_DARK = new Color(0xc4c1b6);
  /** How strongly a greyed button's picture is drawn (a picture that greys itself is drawn as it asks). */
  public static final float ICON_ALPHA = 0.6f;

  /** An icon that draws its own greyed state readably (it reads {@code c.isEnabled()}): drawn at full strength. */
  public interface SelfDimming { }

  public ReadableButton() { super(); }
  public ReadableButton(String text) { super(text); }
  public ReadableButton(Icon icon) { super(icon); }
  public ReadableButton(String text, Icon icon) { super(text, icon); }
  public ReadableButton(Action a) { super(a); }

  @Override protected void paintComponent(Graphics g) { if (!paintGreyed(this, g)) super.paintComponent(g); }
  @Override protected void paintBorder(Graphics g) { if (!greyedFace(this)) super.paintBorder(g); }

  /** A toggle button with the same readable greyed state. */
  public static class Toggle extends JToggleButton {
    public Toggle() { super(); }
    public Toggle(String text) { super(text); }
    public Toggle(String text, boolean selected) { super(text, selected); }
    public Toggle(Icon icon) { super(icon); }
    public Toggle(Action a) { super(a); }
    @Override protected void paintComponent(Graphics g) { if (!paintGreyed(this, g)) super.paintComponent(g); }
    @Override protected void paintBorder(Graphics g) { if (!greyedFace(this)) super.paintBorder(g); }
  }

  /** Whether b is greyed and has a face of its own, so the readable face is drawn in place of the platform's. */
  static boolean greyedFace(AbstractButton b) { return !b.isEnabled() && b.isContentAreaFilled() && b.isBorderPainted(); }

  /** Draws b's greyed state readably; false when b is enabled (the platform draws it). */
  public static boolean paintGreyed(AbstractButton b, Graphics g0) {
    if (b.isEnabled()) return false;
    if (!greyedFace(b)) {   // no face: the platform draws it, in a colour that reads on the panel
      return paintFaceless(b, g0, darkBehind(b) ? TEXT_ON_DARK : TEXT);
    }
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = b.getWidth(), h = b.getHeight();
      int arc = Math.min(12, h - 2);
      g.setColor(FACE); g.fillRoundRect(1, 1, w - 3, h - 3, arc, arc);
      g.setColor(EDGE); g.setStroke(new BasicStroke(1f)); g.drawRoundRect(1, 1, w - 3, h - 3, arc, arc);
      label(b, g, TEXT);
    } finally { g.dispose(); }
    return true;
  }

  static boolean paintFaceless(AbstractButton b, Graphics g, Color want) {
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      if (b.isOpaque()) { g2.setColor(b.getBackground()); g2.fillRect(0, 0, b.getWidth(), b.getHeight()); }
      label(b, g2, want);
    } finally { g2.dispose(); }
    return true;
  }

  /** The label and picture of b, laid out as the platform lays them out, the text in {@code fg}. */
  static void label(AbstractButton b, Graphics2D g, Color fg) {
    Insets in = b.getInsets();
    Rectangle view = new Rectangle(in.left, in.top, b.getWidth() - in.left - in.right, b.getHeight() - in.top - in.bottom);
    Rectangle iconR = new Rectangle(), textR = new Rectangle();
    Icon icon = b.getIcon();
    String text = b.getText();
    Font f = b.getFont(); g.setFont(f);
    FontMetrics fm = b.getFontMetrics(f);
    View html = (View) b.getClientProperty(BasicHTML.propertyKey);
    String shown = SwingUtilities.layoutCompoundLabel(b, fm, text, icon, b.getVerticalAlignment(), b.getHorizontalAlignment(),
        b.getVerticalTextPosition(), b.getHorizontalTextPosition(), view, iconR, textR, text == null ? 0 : b.getIconTextGap());
    if (icon != null) {
      Graphics2D gi = (Graphics2D) g.create();
      if (!(icon instanceof SelfDimming)) gi.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ICON_ALPHA));
      icon.paintIcon(b, gi, iconR.x, iconR.y);
      gi.dispose();
    }
    if (text == null || text.isEmpty()) return;
    if (html != null) {
      // Swing draws an HTML label of a disabled component in its pale disabled colour, whatever it is asked: draw it
      // from a copy laid out for an enabled stand-in in fg (colours the text names itself are kept)
      View v = htmlView(b, text, fg);
      Graphics2D gh = (Graphics2D) g.create();
      v.paint(gh, textR);
      gh.dispose();
      return;
    }
    g.setColor(fg);
    BasicGraphicsUtils.drawStringUnderlineCharAt(b, g, shown, -1, textR.x, textR.y + fm.getAscent());
  }

  static final String HTML_VIEW = "ccue.readable.html";
  /** The HTML label of b drawn as for an enabled component in {@code fg}; kept on b until its text, font or colour change. */
  static View htmlView(AbstractButton b, String text, Color fg) {
    Object[] k = (Object[]) b.getClientProperty(HTML_VIEW);
    if (k != null && text.equals(k[0]) && b.getFont().equals(k[1]) && fg.equals(k[2])) return (View) k[3];
    JLabel standIn = new JLabel(); standIn.setFont(b.getFont()); standIn.setForeground(fg);
    View v = BasicHTML.createHTMLView(standIn, text);
    b.putClientProperty(HTML_VIEW, new Object[] { text, b.getFont(), fg, v });
    return v;
  }

  /** Whether the panel behind b is dark (its first opaque ancestor's background). */
  static boolean darkBehind(Component b) {
    for (Component c = b.getParent(); c != null; c = c.getParent())
      if (c.isOpaque() && c.getBackground() != null) return luminance(c.getBackground()) < 0.35;
    return false;
  }

  /** Relative luminance (WCAG 2), 0 black to 1 white. */
  public static double luminance(Color c) {
    return 0.2126 * lin(c.getRed()) + 0.7152 * lin(c.getGreen()) + 0.0722 * lin(c.getBlue());
  }
  static double lin(int v) { double s = v / 255.0; return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4); }
  /** Contrast ratio (WCAG 2) between two colours, 1 to 21. */
  public static double contrast(Color a, Color b) {
    double x = luminance(a), y = luminance(b);
    return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
  }
}
