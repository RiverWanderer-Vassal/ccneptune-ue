package ccue.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * The About page, which is also the module's front door (docs/standards.md, "Starting up" and "The About page";
 * from CCN UE's {@code showAbout}, Mark 9–14 Nov 2026; one piece for every game, Mark 19 Nov 2026: "The design rules
 * SHOULD all be in core").
 *
 * The module's picture at its own size (900 px wide in every UE game; scaled down only when the screen cannot hold the
 * page), the title line under it ("Ultimate Edition for Vassal · vX.Y.Z", letter-spaced), What's new for this version,
 * the Privacy link, the verbs (large, bold; all but those marked {@code always} greyed while a game is in progress),
 * then Credits, Buy the game, Licence, and Quit at start-up or Close from Help › About, and "Don't display again" on
 * the start-up page only. The same page at start-up and from Help › About: only the last button and the tick box differ.
 *
 * It knows no game types: the game passes its strings and what each button does. The string lookup must answer
 * {@code ui.privacy.*} (docs/privacy.md).
 */
public final class FrontDoor {
  /** The page's colours (GMT navy, the credits' cream and gold). */
  public static final Color NAVY = new Color(16, 28, 64), CREAM = new Color(0xf2ead8), GOLD = new Color(0xe8c870);
  /** Room kept under the picture for the lines and buttons, when the picture has to shrink to fit a small screen. */
  static final int BELOW = 250;

  /** A button on the page. {@code run} gets the page's window (null when the page is not in a dialog of its own) and the
   *  button, so a verb can open a menu under it; {@link #closing} makes one that closes the dialog first. */
  public static final class Action {
    final String label, tip; final BiConsumer<Window, JButton> run; boolean enabled = true, always;
    public Action(String label, String tip, BiConsumer<Window, JButton> run) { this.label = label; this.tip = tip; this.run = run; }
    /** A button that closes the page's dialog, then runs. */
    public static Action closing(String label, String tip, Runnable r) { return new Action(label, tip, (w, b) -> { if (w instanceof JDialog) w.dispose(); r.run(); }); }
    /** A button that leaves the page open. */
    public static Action staying(String label, String tip, Runnable r) { return new Action(label, tip, (w, b) -> r.run()); }
    public Action enabled(boolean on) { enabled = on; return this; }
    /** Not greyed while a game is in progress (Learn). */
    public Action always() { always = true; return this; }
  }

  /** What the page shows. Set the fields, then {@link #dialog} or {@link #panel}. */
  public static final class Spec {
    /** The string lookup (the game's I18n::t): {@code ui.privacy.*}. */
    public Function<String, String> t;
    /** The window title (Help › About's, "About Commands & Colors: Ancients UE"). */
    public String title;
    /** The module's picture (images/about.png), or null for {@link #name} in gold. */
    public BufferedImage picture;
    public String name;
    /** The game's page at its publisher (the base game's GMT page), opened when the picture is clicked, and the picture's
     *  hover (Mark, 20 Nov 2026: "link the game image from the main splash to its GMT page (no implication of buy)");
     *  null: the picture is not a link. Superseded by {@link #pictureAreas} (Mark, 21 Nov 2026: the background must not
     *  link): used only when no areas are given. */
    public String pictureUrl, pictureTip;
    /** The parts of the picture that open their own pages (the box art), in the picture's own pixels; the rest of the
     *  picture does nothing (Mark, 21 Nov 2026: "the general area of the about screen - eg the background to the box art
     *  fanfold - should not link anyway. only the box art and specific buttons or requested links should do anything"). */
    public List<Area> pictureAreas;
    /** "Ultimate Edition for Vassal · vX.Y.Z", or null when the picture carries it. */
    public String versionLine;
    /** The What's new link's label and this version's change log entry (null: no link). */
    public String whatsNewLabel, whatsNew;
    /** The verbs, left to right; the first is the default (Enter) unless {@link #defaultVerb} says otherwise. */
    public final List<Action> verbs = new ArrayList<>();
    public int defaultVerb = 0;
    /** Credits, Buy the game, Licence: the About page's own buttons. */
    public final List<Action> buttons = new ArrayList<>();
    /** A game is in progress: verbs not marked {@code always} are greyed, with {@link #busyTip} as their hover. */
    public boolean busy; public String busyTip;
    /** At start-up (the front door): {@link #quit} (its label and what it does) and the tick box. From Help › About: Close. */
    public boolean intro; public Action quit; public String closeLabel;
    /** "Don't display again" (start-up page only): its label, whether it is ticked, and what a change does. */
    public String dontShowLabel; public boolean dontShow; public Consumer<Boolean> onDontShow;
    /** Right-justified on the footer's line, level with the tick box: VASSAL's badge ({@code ModuleAbout.vassalBadge}). */
    public JComponent footerRight;
    /** The Privacy link under What's new. The Start Screen leaves it to About (Mark, 26 Nov 2026), so false there. */
    public boolean privacy = true;
    /** A newer version is out: the gold line at the top ("v0.1.258 is available. Update this module…"); null: none. */
    public String updateText, updateLink; public Runnable onUpdate;
  }

  /** The slim About page (Mark, 26 Nov 2026: "About could have the credits and licence links, so those can be removed
   *  from the initial panel"): the module's name and version, one line on what it is, and Credits, Find a copy, Licence,
   *  Privacy and Close, with Vassal's badge at the right of the footer. */
  public static final class AboutSpec {
    public Function<String, String> t;
    public String title, name, versionLine, line, closeLabel;
    /** The About picture, shown at half its size; null: the name in gold. */
    public BufferedImage picture;
    public List<Area> pictureAreas;
    public final List<Action> buttons = new ArrayList<>();
    public JComponent footerRight;
  }

  /** The slim About page in a modeless dialog of its own. */
  public static JDialog about(Window owner, AboutSpec s) {
    JDialog dlg = new JDialog(owner, s.title, java.awt.Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setBackground(NAVY);
    p.setBorder(BorderFactory.createEmptyBorder(18, 24, 8, 24));
    if (s.picture != null) {
      double f = 0.5 * Math.min(1, fit(s.picture.getWidth(), s.picture.getHeight()));
      JLabel l = new JLabel(SharpIcon.of(s.picture, (int) Math.round(s.picture.getWidth() * f), (int) Math.round(s.picture.getHeight() * f)));   // sharp on a scaled screen
      if (s.pictureAreas != null) link(l, s.pictureAreas, f, null, null);
      JPanel r = row(0, 0); r.add(l); p.add(r);
    } else if (s.name != null) {
      JLabel n = new JLabel(s.name, SwingConstants.CENTER); n.setForeground(GOLD); n.setFont(n.getFont().deriveFont(Font.BOLD, 24f));
      JPanel r = row(0, 2); r.add(n); p.add(r);
    }
    if (s.versionLine != null) {
      JLabel v = new JLabel(s.versionLine, SwingConstants.CENTER); v.setForeground(CREAM);
      Map<TextAttribute, Object> a = new HashMap<>(); a.put(TextAttribute.TRACKING, 0.04f);
      v.setFont(v.getFont().deriveFont(Font.PLAIN, 14f).deriveFont(a));
      JPanel r = row(0, 4); r.add(v); p.add(r);
    }
    if (s.line != null) {
      JLabel l = new JLabel("<html><body style='width:420px;text-align:center'>" + s.line + "</body></html>", SwingConstants.CENTER);
      l.setForeground(new Color(0x9aa4c0)); JPanel r = row(0, 6); r.add(l); p.add(r);
    }
    JPanel bs = row(10, 8);
    for (Action a : s.buttons) bs.add(button(a, dlg));
    if (s.t != null) { JButton pv = new ReadableButton(s.t.apply("ui.privacy.link")); pv.addActionListener(e -> PrivacyNotice.show(dlg, s.t)); bs.add(pv); }
    p.add(bs);
    JPanel cs = row(10, 4); JButton close = new ReadableButton(s.closeLabel == null ? "Close" : s.closeLabel); close.addActionListener(e -> dlg.dispose()); cs.add(close); p.add(cs);
    if (s.footerRight != null) {
      JPanel r = new JPanel(new BorderLayout()); r.setOpaque(false); r.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
      JPanel e = new JPanel(new GridBagLayout()); e.setOpaque(false); e.add(s.footerRight); r.add(e, BorderLayout.EAST); p.add(r);
    }
    dlg.setContentPane(p); dlg.pack(); dlg.setResizable(false); dlg.setLocationRelativeTo(owner);
    dlg.getRootPane().setDefaultButton(close);
    dlg.setVisible(true);
    return dlg;
  }

  /** The button that goes back to the Start Screen (the scenario browser's top left; Mark, 26 Nov 2026), in the Start
   *  Screen's own colours so it reads as the way back. */
  public static JButton backButton(String label, String tip, Runnable r) {
    JButton b = new ReadableButton(label); b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
    b.setForeground(GOLD); b.setBackground(NAVY); b.setOpaque(true); b.setContentAreaFilled(true); b.setFocusPainted(false);
    b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GOLD), BorderFactory.createEmptyBorder(3, 10, 3, 10)));
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    if (tip != null) b.setToolTipText(wrap(tip));
    b.addActionListener(e -> r.run());
    return b;
  }

  /** The page in a modeless dialog of its own over {@code owner}, at its own size; shown before it returns. */
  public static JDialog dialog(Window owner, Spec s) {
    JDialog dlg = new JDialog(owner, s.title, java.awt.Dialog.ModalityType.MODELESS);
    JPanel p = panel(s, dlg);
    dlg.setContentPane(p); dlg.pack(); dlg.setResizable(false); dlg.setLocationRelativeTo(owner);
    JButton def = defaultButton(p);
    if (def != null) dlg.getRootPane().setDefaultButton(def);
    dlg.setVisible(true);
    if (def != null) SwingUtilities.invokeLater(def::requestFocusInWindow);
    return dlg;
  }

  /** The page centred on a navy panel that fills its place (a card in the module's own window); {@code window} is
   *  passed to the buttons (null: the module's window, which is not closed). */
  public static JPanel card(Spec s, Window window) {
    JPanel outer = new JPanel(new GridBagLayout()); outer.setBackground(NAVY);
    outer.add(panel(s, window));
    return outer;
  }

  /** The page itself. */
  public static JPanel panel(Spec s, Window window) {
    JPanel p = new JPanel(new BorderLayout()); p.setBackground(NAVY);
    p.add(picture(s), BorderLayout.CENTER);
    JPanel south = new JPanel(); south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS)); south.setOpaque(false);
    if (s.versionLine != null) {
      JLabel v = new JLabel(s.versionLine, SwingConstants.CENTER); v.setForeground(CREAM);
      Map<TextAttribute, Object> a = new HashMap<>(); a.put(TextAttribute.TRACKING, 0.04f);
      v.setFont(v.getFont().deriveFont(Font.PLAIN, 15f).deriveFont(a));
      JPanel r = row(0, 2); r.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0)); r.add(v); south.add(r);
    }
    if (s.updateText != null) {   // a newer version is out (Mark, 26 Nov 2026): one gold line, its link opens Update this module
      JPanel r = row(4, 2); r.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
      JLabel u = new JLabel(s.updateText); u.setForeground(GOLD); r.add(u);
      if (s.updateLink != null && s.onUpdate != null) { JButton l = linkButton("<html><u>" + s.updateLink + "</u></html>", GOLD); l.addActionListener(e -> s.onUpdate.run()); r.add(l); }
      south.add(r);
    }
    if (s.whatsNew != null && s.whatsNewLabel != null) {
      JButton wn = linkButton(s.whatsNewLabel, GOLD);
      wn.addActionListener(e -> { JTextArea ta = new JTextArea(s.whatsNew, 18, 76); ta.setEditable(false); ta.setLineWrap(true); ta.setWrapStyleWord(true); ta.setCaretPosition(0);
        JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(wn), new JScrollPane(ta), s.whatsNewLabel, JOptionPane.PLAIN_MESSAGE); });
      JPanel r = row(0, 0); r.add(wn);
      if (s.versionLine == null) r.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));   // the first row under the picture (the version is in the picture's title)
      south.add(r);
    }
    if (s.t != null && s.privacy) { JPanel r = row(0, 0); r.add(PrivacyNotice.link(s.t, CREAM)); south.add(r); }
    JPanel verbs = row(10, 8);
    for (int i = 0; i < s.verbs.size(); i++) {
      Action a = s.verbs.get(i); JButton b = button(a, window);
      b.setFont(b.getFont().deriveFont(Font.BOLD, 15f)); b.setMargin(new Insets(6, 16, 6, 16));
      if (s.busy && !a.always) suppress(b, s.busyTip);
      if (i == (s.busy ? indexOfAlways(s) : s.defaultVerb)) b.putClientProperty(DEFAULT, Boolean.TRUE);
      verbs.add(b);
    }
    south.add(verbs);
    JPanel bs = row(10, 6);
    for (Action a : s.buttons) bs.add(button(a, window));
    if (s.intro && s.quit != null) bs.add(button(s.quit, window));
    else if (!s.intro && s.closeLabel != null && window != null) { JButton c = new ReadableButton(s.closeLabel); c.addActionListener(e -> window.dispose()); bs.add(c); }
    south.add(bs);
    JCheckBox dont = null;
    if (s.intro && s.dontShowLabel != null) {
      JCheckBox d = new JCheckBox(s.dontShowLabel, s.dontShow); d.setOpaque(false); d.setForeground(CREAM);
      d.addActionListener(e -> { if (s.onDontShow != null) s.onDontShow.accept(d.isSelected()); });
      dont = d;
    }
    if (dont != null || s.footerRight != null) {   // the footer: the tick box at the left, the badge right-justified level with it
      JPanel r = new JPanel(new BorderLayout()); r.setOpaque(false); r.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 12));
      if (dont != null) r.add(dont, BorderLayout.WEST);
      if (s.footerRight != null) { JPanel e = new JPanel(new GridBagLayout()); e.setOpaque(false); e.add(s.footerRight); r.add(e, BorderLayout.EAST); }
      south.add(r);
    }
    south.add(Box.createVerticalStrut(4));
    p.add(south, BorderLayout.SOUTH);
    return p;
  }

  static final String DEFAULT = "ccue.frontDoor.default";
  static int indexOfAlways(Spec s) { for (int i = 0; i < s.verbs.size(); i++) if (s.verbs.get(i).always) return i; return -1; }
  /** The verb that Enter presses (the default, or Learn while a game is in progress). */
  public static JButton defaultButton(JComponent page) {
    List<JComponent> all = new ArrayList<>(); walk(page, all);
    for (JComponent c : all) if (c instanceof JButton && Boolean.TRUE.equals(c.getClientProperty(DEFAULT))) return (JButton) c;
    return null;
  }
  static void walk(JComponent c, List<JComponent> out) { out.add(c); for (java.awt.Component k : c.getComponents()) if (k instanceof JComponent) walk((JComponent) k, out); }

  /** The picture at its own size; smaller only when the screen is too small to hold it with the lines below. */
  static JComponent picture(Spec s) {
    if (s.picture == null) {
      JLabel t = new JLabel(s.name == null ? "" : s.name, SwingConstants.CENTER); t.setForeground(GOLD); t.setFont(t.getFont().deriveFont(Font.BOLD, 26f));
      t.setBorder(BorderFactory.createEmptyBorder(24, 40, 12, 40)); return t;
    }
    BufferedImage im = s.picture; double f = fit(im.getWidth(), im.getHeight());
    JLabel l = f >= 1 ? new JLabel(new ImageIcon(im))
        : new JLabel(SharpIcon.of(im, (int) Math.round(im.getWidth() * f), (int) Math.round(im.getHeight() * f)));   // sharp on a scaled screen
    if (s.pictureAreas != null) link(l, s.pictureAreas, f >= 1 ? 1 : f, null, null); else link(l, s.pictureUrl, s.pictureTip);
    return l;
  }
  /** Makes {@code c} open {@code url} when clicked (a hand cursor and {@code tip} as its hover); nothing when url is null. */
  public static void link(JComponent c, String url, String tip) {
    if (url == null || url.isEmpty()) return;
    c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); if (tip != null) c.setToolTipText(tip);
    Clicks.on(c, () -> Boxes.open(url));
  }
  /** A part of a picture that opens its own page: {@code shape} in the picture's own pixels (Mark, 20 Nov 2026: "individual
   *  box segments should link to the gmt game page for that box"). The first area under the pointer wins, so list the
   *  front-most first. */
  public static final class Area {
    public final java.awt.Shape shape; public final String url, tip;
    public Area(java.awt.Shape shape, String url, String tip) { this.shape = shape; this.url = url; this.tip = tip; }
  }
  /** Makes each area of the picture on {@code label} (an icon, possibly scaled by {@code scale}, centred as a JLabel
   *  draws it) open its own page, with its own hover and a hand cursor. Elsewhere the picture does nothing (Mark, 21 Nov
   *  2026: only the box art links, never the background); {@code url} and {@code tip} are no longer used. */
  public static void link(JLabel label, List<Area> areas, double scale, String url, String tip) {
    java.util.function.Function<java.awt.Point, Area> at = p -> {
      javax.swing.Icon ic = label.getIcon(); if (ic == null) return null;
      double x = (p.x - (label.getWidth() - ic.getIconWidth()) / 2.0) / scale, y = (p.y - (label.getHeight() - ic.getIconHeight()) / 2.0) / scale;
      for (Area a : areas) if (a.shape.contains(x, y)) return a;
      return null;
    };
    java.awt.event.MouseAdapter m = new java.awt.event.MouseAdapter() {
      @Override public void mouseMoved(java.awt.event.MouseEvent e) {
        Area a = at.apply(e.getPoint()); String t = a != null ? a.tip : null;
        label.setCursor(Cursor.getPredefinedCursor(a != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        if (!java.util.Objects.equals(t, label.getToolTipText())) label.setToolTipText(t);
      }
    };
    label.addMouseListener(m); label.addMouseMotionListener(m);
    Clicks.on(label, e -> {
      Area a = at.apply(e.getPoint());
      if (a != null) Boxes.open(a.url);
    });
  }
  /** A box drawn rotated: its outline, centred at (cx, cy), w by h, turned by {@code degrees} (+ clockwise). */
  public static java.awt.Shape rotatedBox(double cx, double cy, double w, double h, double degrees) {
    java.awt.geom.AffineTransform t = java.awt.geom.AffineTransform.getRotateInstance(Math.toRadians(degrees), cx, cy);
    return t.createTransformedShape(new java.awt.geom.Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h));
  }
  /** The scale the picture is shown at: 1 (its own size) unless the screen's usable area is smaller. */
  public static double fit(int w, int h) {
    if (GraphicsEnvironment.isHeadless()) return 1;
    Rectangle r = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    return Math.min(1, Math.min((r.width - 40.0) / w, (r.height - BELOW - 40.0) / h));
  }

  static JPanel row(int hgap, int vgap) { JPanel r = new JPanel(new FlowLayout(FlowLayout.CENTER, hgap, vgap)); r.setOpaque(false); return r; }
  static JButton button(Action a, Window window) {
    JButton b = new ReadableButton(a.label);
    if (a.tip != null) b.setToolTipText(wrap(a.tip));
    b.addActionListener(e -> a.run.accept(window, b));
    if (!a.enabled) suppress(b, null);
    return b;
  }

  /** The text colour of a button that cannot be used now: dimmed, still easy to read on the button's own face. */
  public static final Color SUPPRESSED_TEXT = new Color(0x6a, 0x6f, 0x80);
  static final String SUPPRESSED = "ccue.frontDoor.suppressed";
  /**
   * A button that cannot be used now, still readable (Mark, 20 Nov 2026: "suppressed buttons should still be readable!",
   * after the macOS look drew greyed buttons' text grey on grey): the button keeps its own face, its text dimmed to
   * {@link #SUPPRESSED_TEXT}; a click does nothing and it takes no focus; {@code tip} (or its own hover) says why. Use it in
   * place of {@code setEnabled(false)} wherever a page greys a button (docs/standards.md, "Unavailable buttons readable").
   */
  public static void suppress(JButton b, String tip) {
    javax.swing.ButtonModel old = b.getModel();
    javax.swing.DefaultButtonModel m = new javax.swing.DefaultButtonModel() {
      @Override protected void fireActionPerformed(java.awt.event.ActionEvent e) { }   // a click does nothing
      @Override public void setArmed(boolean x) { super.setArmed(false); }
      @Override public void setPressed(boolean x) { super.setPressed(false); }
      @Override public void setRollover(boolean x) { super.setRollover(false); }
    };
    m.setMnemonic(old.getMnemonic());
    b.setModel(m);
    b.setForeground(SUPPRESSED_TEXT); b.setFocusable(false);
    b.putClientProperty(SUPPRESSED, Boolean.TRUE);
    // the greyed mask over the whole button (Mark, 31 Dec 2026), drawn by its border; PromptKit's buttons and faceless
    // links draw or skip it themselves
    if (!(b instanceof PromptKit.Btn) && b.isBorderPainted() && !(b.getBorder() instanceof ReadableButton.MaskBorder)) {
      b.putClientProperty(MASK_WAS, b.getBorder() == null ? NO_BORDER : b.getBorder());
      b.setBorder(new ReadableButton.MaskBorder(b.getBorder()));
    }
    if (tip != null) b.setToolTipText(wrap(tip));
  }
  static final String SUPPRESSED_WAS = "ccue.frontDoor.suppressedWas", MASK_WAS = "ccue.frontDoor.maskWas";
  static final Object NO_BORDER = new Object();
  static void unmask(JButton b) {
    Object was = b.getClientProperty(MASK_WAS);
    if (was == null) return;
    b.putClientProperty(MASK_WAS, null);
    b.setBorder(was == NO_BORDER ? null : (javax.swing.border.Border) was);
  }
  /**
   * The readable replacement for {@code b.setEnabled(on)} on a button that greys and ungreys as a page changes (Mark,
   * 1 Dec 2026: "bad styling of a button when disabled - text cannot be read", Quick setup's Back on the Mac): off, it is
   * {@link #suppress}ed (its text dimmed to {@link #SUPPRESSED_TEXT}, a click does nothing, {@code tip} says why); on, its
   * own model, colour, focus and hover come back. {@code isEnabled()} stays true either way: ask {@link #suppressed}.
   */
  public static void available(JButton b, boolean on, String tip) {
    if (on == !suppressed(b)) { if (!on && tip != null) b.setToolTipText(wrap(tip)); return; }
    if (!on) {
      b.putClientProperty(SUPPRESSED_WAS, new Object[] { b.getModel(), b.getForeground(), b.isFocusable(), b.getToolTipText() });
      suppress(b, tip);
      return;
    }
    Object[] was = (Object[]) b.getClientProperty(SUPPRESSED_WAS);
    b.putClientProperty(SUPPRESSED, null); b.putClientProperty(SUPPRESSED_WAS, null); unmask(b);
    if (was == null) { b.setModel(new javax.swing.DefaultButtonModel()); b.setForeground(null); b.setFocusable(true); return; }
    b.setModel((javax.swing.ButtonModel) was[0]); b.setForeground((Color) was[1]); b.setFocusable((Boolean) was[2]);
    b.setToolTipText((String) was[3]);
  }
  /** Whether {@link #suppress} was applied to b. */
  public static boolean suppressed(JButton b) { return Boolean.TRUE.equals(b.getClientProperty(SUPPRESSED)); }
  static JButton linkButton(String text, Color c) {
    JButton b = new ReadableButton(text); b.setForeground(c); b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); return b;
  }
  static String wrap(String tip) { return tip.startsWith("<html>") ? tip : "<html><body style='width:300px'>" + tip + "</body></html>"; }

  /** This version's entry from a change log whose entries start "X.Y.Z (date) - …" at the line's start (newest first or
   *  last), up to the next entry; null if there is none. */
  public static String whatsNew(String changelog, String version) {
    if (changelog == null) return null;
    StringBuilder b = null;
    for (String line : changelog.split("\\r?\\n")) {
      boolean head = line.matches("^v?\\d+\\.\\d+\\.\\d+[ (].*");
      if (b != null && head) break;
      if (b == null && head && line.replaceFirst("^v", "").startsWith(version + " ")) b = new StringBuilder();
      if (b != null) b.append(line).append('\n');
    }
    return b == null ? null : b.toString().trim();
  }

  /** What's new (Mark, 20 Nov 2026: "What's new should list previous versions in descending order"): this version's
   *  entry first, then every earlier version's, newest first, whichever order the change log keeps them in; a blank line
   *  between entries. Versions after {@code version} (a change log ahead of the module) are left out. Null if the change
   *  log has no entry for {@code version}. */
  public static String whatsNewAll(String changelog, String version) {
    if (changelog == null || whatsNew(changelog, version) == null) return null;
    java.util.List<String[]> entries = new java.util.ArrayList<>();
    StringBuilder b = null; String v = null;
    for (String line : changelog.split("\\r?\\n")) {
      boolean head = line.matches("^v?\\d+\\.\\d+\\.\\d+[ (].*");
      if (head) { if (b != null) entries.add(new String[] { v, b.toString().trim() }); b = new StringBuilder(); v = line.replaceFirst("^v", "").replaceFirst("[ (].*", ""); }
      if (b != null) b.append(line).append('\n');
    }
    if (b != null) entries.add(new String[] { v, b.toString().trim() });
    entries.removeIf(e -> compareVersions(e[0], version) > 0);
    entries.sort((x, y) -> compareVersions(y[0], x[0]));
    StringBuilder out = new StringBuilder();
    for (String[] e : entries) { if (out.length() > 0) out.append("\n\n"); out.append(e[1]); }
    return out.toString();
  }
  /** Compares dotted version numbers by their parts (0.1.99 before 0.1.100). */
  public static int compareVersions(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  static int num(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (NumberFormatException e) { return 0; } }

  public static Dimension size(Spec s) { return panel(s, null).getPreferredSize(); }
  private FrontDoor() {}
}
