// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.*;

/**
 * Choosing a card without a button for each (Mark, 2 Jan 2027: "You can't use buttons to select from what can be large
 * lists of cards. Instead, have one button that, when pressed, presents the cards in a drop down list. Make the equivalent
 * functionality work directly from hand by clicking on a card, without using buttons. like a click menu"; "you should
 * always positively see the card that you are basing the decision on").
 *
 * <ul>
 * <li>{@link #button}: the prompt's one answer for a choice among cards. Two or more: "Discard a card… ▾" opens a list
 *     under it, each card with its small picture, name and a few words, and the whole card beside the list from the moment
 *     it opens. Exactly one: the button names that card and plays it with one click, and {@link #single} shows the whole
 *     card under the button as soon as the question is asked.</li>
 * <li>{@link #menu}: a click on a card in the hand: the whole card, and beside it what can be done with it and Cancel.</li>
 * </ul>
 * All of it lies over the window (its popup layer), so the battlefield never changes size. One is open at a time; it
 * closes when a card is picked, on Escape, on a click elsewhere and when the choice is no longer the one asked
 * ({@link #begin}, called first in every refresh of the prompt; {@link #close} at a hand-over). Arrows and Enter work
 * in an open list or menu; no key does anything while none is open. Game-neutral: the game gives pictures and words.
 */
public final class CardPick {
  private CardPick() { }

  /** A card offered, or one thing to do with a card. */
  public static final class Offer {
    final BufferedImage face; final String name, detail, action; final Runnable pick;
    /**
     * @param face   the whole card (its small picture is made from it)
     * @param name   the card's name
     * @param detail a few words under the name (its cost, when it is played), or null
     * @param action what picking it does, at the line's end ("+1 Honor &amp; Fortune", "Keep"), or null
     */
    public Offer(BufferedImage face, String name, String detail, String action, Runnable pick) {
      this.face = face; this.name = name; this.detail = detail; this.action = action; this.pick = pick;
    }
  }

  static final Color PAPER = new Color(0xf8f2df), EDGE = new Color(0xa08a5a), INK = new Color(0x1c1710), SOFT = new Color(0x4a4130), LIT = new Color(0xdbe6f2), BLUE = new Color(0x2b5f92);
  static final int ROW_H = 54, GAP = 8;
  static final String KEY = "ccue.cardPick", OFFERS = "ccue.cardPick.offers";

  private static Popup popup; private static JComponent shown; private static Object sig; private static Window window;
  private static List<Row> rows = new ArrayList<>(); private static int at; private static JLabel big; private static int bigH;
  private static boolean listOpen;   // a list (not the hand's menu)
  private static Object singleSig, dismissed; private static Popup singlePopup; private static JComponent singleShown;
  private static final AWTEventListener OUTSIDE = CardPick::outside;
  private static final KeyEventDispatcher KEYS = CardPick::key;

  // ------------------------------------------------------------------ the prompt's button

  /**
   * The prompt's answer for these cards: put it where the game's other answers go, before the decline button.
   * @param many  its words with two or more cards ("Discard a card…")
   * @param one   its words with exactly one ("Discard Strike Fear")
   * @param sig   the choice asked (the same object value each refresh while it is the same choice)
   */
  public static JButton button(String many, String one, PromptKit.Role role, List<Offer> offers, Object sig) {
    if (offers.size() == 1) {
      Offer o = offers.get(0);
      JButton b = PromptKit.button(one, role, PromptKit.picture(o.face), () -> { close(); o.pick.run(); });
      b.putClientProperty(KEY, sig); b.putClientProperty(OFFERS, offers);
      if (o.face != null) b.addMouseListener(new MouseAdapter() {   // folded away by a click on it: back while the mouse is on the button
        @Override public void mouseEntered(MouseEvent e) { if (singlePopup == null && b.isShowing()) showSingle(b, o.face, sig); }
      });
      return b;
    }
    JButton[] self = new JButton[1];
    self[0] = PromptKit.button(many + " \u25be", role, null, () -> { if (isOpen(sig) && listOpen) close(); else list(self[0], offers, sig); });
    self[0].putClientProperty(KEY, sig); self[0].putClientProperty(OFFERS, offers);
    return self[0];
  }

  /** The whole card of a one-card choice, under its button, as soon as the question is asked: call after the prompt is laid
   *  out. It stays until the choice is made, or the player clicks it away (then while the mouse is on the button). */
  public static void single(JButton b, BufferedImage face, Object sig) {
    if (face == null || !b.isShowing() || Objects.equals(sig, dismissed)) return;
    showSingle(b, face, sig);
  }
  private static void showSingle(JButton b, BufferedImage face, Object sig) {
    hideSingle();
    int h = cardHeight(b); JLabel l = new JLabel(SharpIcon.of(face, width(face, h), h));
    JPanel p = paper(); p.add(l); p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    p.addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { dismissed = sig; hideSingle(); } });
    Point o = b.getLocationOnScreen(); Dimension d = p.getPreferredSize();
    Rectangle in = Magnifier.inWindow(b, d);
    Point pt = place(in, d, o.x + b.getWidth() / 2 - d.width / 2, o.y + b.getHeight() + GAP);
    singleShown = p; singleSig = sig; singlePopup = Magnifier.popupAt(b, p, pt.x, pt.y); singlePopup.show();
  }
  private static void hideSingle() { if (singlePopup != null) singlePopup.hide(); singlePopup = null; singleShown = null; singleSig = null; }

  /** The cards a prompt button offers, by name, or null when it is not a card button (a game's click tests). */
  @SuppressWarnings("unchecked")
  public static List<String> names(AbstractButton b) {
    List<Offer> l = (List<Offer>) b.getClientProperty(OFFERS); if (l == null) return null;
    List<String> out = new ArrayList<>(); for (Offer o : l) out.add(o.name); return out;
  }
  /** Picks a card of a prompt button as a click on its line does (a game's click tests). */
  @SuppressWarnings("unchecked")
  public static void choose(AbstractButton b, int i) { Runnable go = ((List<Offer>) b.getClientProperty(OFFERS)).get(i).pick; close(); go.run(); }

  // ------------------------------------------------------------------ open, close

  /** First in every refresh of the prompt, with the choice now asked (null: none): what belongs to another choice closes. */
  public static void begin(Object now) {
    if (shown != null && !Objects.equals(now, sig)) close();
    if (singlePopup != null) hideSingle();   // shown again at its button's new place by single()
    if (dismissed != null && !Objects.equals(now, dismissed)) dismissed = null;
  }
  /** Close whatever is open (a card picked, a hand-over). */
  public static void close() {
    if (popup != null) {
      popup.hide(); popup = null;
      Toolkit.getDefaultToolkit().removeAWTEventListener(OUTSIDE);
      KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(KEYS);
    }
    shown = null; sig = null; window = null; listOpen = false; rows = new ArrayList<>(); big = null;
    hideSingle();
  }
  /** Whether a list or menu is open (Escape then closes it, before it does anything else). */
  public static boolean isOpen() { return shown != null; }
  static boolean isOpen(Object s) { return shown != null && Objects.equals(s, sig); }
  /** Whether the whole card of a one-card choice is showing. */
  public static boolean singleShowing() { return singlePopup != null; }

  /** The list under its button. */
  public static void list(JComponent anchor, List<Offer> offers, Object s) {
    if (offers.isEmpty() || !anchor.isShowing()) return;
    close(); Magnifier.hide();
    Rectangle win = Magnifier.inWindow(anchor, new Dimension(0, 0)); Point a = anchor.getLocationOnScreen();
    int below = win.y + win.height - (a.y + anchor.getHeight()) - 2 * GAP;
    JPanel col = column(); List<Row> rs = new ArrayList<>();
    for (Offer o : offers) { Row r = new Row(o, true); rs.add(r); col.add(r); }
    fill(col, rs);
    JComponent body = col;
    if (col.getPreferredSize().height + 16 > below) {   // more cards than the window is high: the list scrolls, nothing is lost
      JScrollPane sp = new JScrollPane(col, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
      sp.setBorder(null); sp.getViewport().setBackground(PAPER); sp.getVerticalScrollBar().setUnitIncrement(ROW_H);
      sp.setPreferredSize(new Dimension(col.getPreferredSize().width + sp.getVerticalScrollBar().getPreferredSize().width, Math.max(2 * ROW_H, below - 16)));
      body = sp;
    }
    JPanel box = paper(); box.add(body);
    JPanel all = beside(anchor, offers.get(0).face, box, Math.min(cardHeight(anchor), Math.max(160, below - 16)));
    Dimension d = all.getPreferredSize();
    open(anchor, all, place(win, d, a.x + anchor.getWidth() - d.width, a.y + anchor.getHeight() + GAP), rs, s);
    listOpen = true;
  }

  /**
   * The menu of a card clicked in the hand: the whole card, and beside it what can be done with it, then Cancel.
   * @param hand   the component clicked, {@code card} the card's rectangle in it
   * @param ways   what can be done ({@link Offer#name} is the line's words), in order
   */
  public static void menu(JComponent hand, Rectangle card, BufferedImage face, String title, List<Offer> ways, String cancel, Object s) {
    if (ways.isEmpty() || !hand.isShowing()) return;
    close(); Magnifier.hide();
    JPanel col = column(); List<Row> rs = new ArrayList<>();
    JLabel t = new JLabel(title); t.setFont(new Font("SansSerif", Font.BOLD, 13)); t.setForeground(SOFT);
    t.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, new Color(0xd5c79e)), new EmptyBorder(4, 10, 6, 10))); col.add(t);
    for (Offer o : ways) { Row r = new Row(o, false); rs.add(r); col.add(r); }
    Row c = new Row(new Offer(null, cancel, null, null, () -> { }), false); rs.add(c); col.add(c);
    fill(col, rs); t.setMaximumSize(new Dimension(Integer.MAX_VALUE, t.getPreferredSize().height)); t.setAlignmentX(0);
    JPanel box = paper(); box.add(col);
    JPanel all = beside(hand, face, box, cardHeight(hand));
    Dimension d = all.getPreferredSize(); Point p = new Point(card.x, card.y); SwingUtilities.convertPointToScreen(p, hand);
    // the whole card comes up over the card clicked, so the second click of a double click lands on it and does nothing
    Rectangle in = Magnifier.inWindow(hand, d);
    open(hand, all, place(in, d, p.x, p.y), rs, s);
  }

  private static void open(JComponent owner, JComponent all, Point p, List<Row> rs, Object s) {
    shown = all; sig = s; rows = rs; window = SwingUtilities.getWindowAncestor(owner);
    popup = Magnifier.popupAt(owner, all, p.x, p.y);
    if (!(popup instanceof Magnifier.InLayer)) { all.setOpaque(true); all.setBackground(PAPER); }   // a window of its own (from a small hand window): no see-through corner
    popup.show();
    light(0);
    Toolkit.getDefaultToolkit().addAWTEventListener(OUTSIDE, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.WINDOW_EVENT_MASK);
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(KEYS);
  }
  private static void light(int i) {
    if (rows.isEmpty()) return;
    at = Math.max(0, Math.min(i, rows.size() - 1));
    for (int k = 0; k < rows.size(); k++) rows.get(k).lit(k == at);
    Row r = rows.get(at);
    if (big != null && r.o.face != null) big.setIcon(SharpIcon.of(r.o.face, width(r.o.face, bigH), bigH));
    r.scrollRectToVisible(new Rectangle(0, 0, r.getWidth(), r.getHeight()));
  }
  private static void pick(Row r) { Runnable go = r.o.pick; close(); go.run(); }

  private static void outside(AWTEvent e) {
    if (shown == null) return;
    if (e.getID() == WindowEvent.WINDOW_CLOSING || e.getID() == WindowEvent.WINDOW_ICONIFIED) { if (e.getSource() == window) close(); return; }
    if (e.getID() != MouseEvent.MOUSE_PRESSED || !(e.getSource() instanceof Component)) return;
    Component c = (Component) e.getSource();
    if (c == shown || SwingUtilities.isDescendingFrom(c, shown)) return;
    if (c instanceof JComponent && Objects.equals(sig, ((JComponent) c).getClientProperty(KEY))) return;   // its own button closes it
    close();
  }
  private static boolean key(KeyEvent e) {
    if (shown == null) return false;
    int k = e.getKeyCode();
    if (k != KeyEvent.VK_UP && k != KeyEvent.VK_DOWN && k != KeyEvent.VK_ENTER && k != KeyEvent.VK_ESCAPE) return false;
    if (e.getID() != KeyEvent.KEY_PRESSED) return k != KeyEvent.VK_ESCAPE;
    if (k == KeyEvent.VK_UP) light(at - 1); else if (k == KeyEvent.VK_DOWN) light(at + 1); else if (k == KeyEvent.VK_ESCAPE) close(); else pick(rows.get(at));
    e.consume(); return true;
  }

  // ------------------------------------------------------------------ parts

  /** The height the whole card is shown at: readable, within its window. */
  static int cardHeight(Component owner) { Window w = SwingUtilities.getWindowAncestor(owner); return Math.max(260, Math.min(340, w == null ? 300 : w.getHeight() * 2 / 5)); }
  private static int width(BufferedImage im, int h) { return Math.max(1, Math.round(im.getWidth() * (float) h / im.getHeight())); }
  private static Point place(Rectangle in, Dimension d, int x, int y) {
    return new Point(Math.max(in.x + 2, Math.min(x, in.x + in.width - d.width - 2)), Math.max(in.y + 2, Math.min(y, in.y + in.height - d.height - 2)));
  }
  private static JPanel paper() {
    JPanel p = new JPanel(new BorderLayout()); p.setBackground(PAPER); p.setBorder(new CompoundBorder(new LineBorder(EDGE, 2, true), new EmptyBorder(5, 5, 5, 5)));
    p.addMouseListener(new MouseAdapter() { });   // a click on it goes no further
    return p;
  }
  private static JPanel column() { JPanel c = new JPanel(); c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS)); c.setBackground(PAPER); return c; }
  private static void fill(JPanel col, List<Row> rs) {
    int w = 220; for (Row r : rs) w = Math.max(w, r.getPreferredSize().width);
    for (Row r : rs) { Dimension d = new Dimension(w, r.getPreferredSize().height); r.setPreferredSize(d); r.setMaximumSize(new Dimension(Integer.MAX_VALUE, d.height)); r.setAlignmentX(0); }
  }
  /** The whole card at the left, the list or menu at the right, each on its own paper. */
  private static JPanel beside(JComponent owner, BufferedImage face, JPanel box, int h) {
    JPanel all = new JPanel();
    all.setLayout(new BoxLayout(all, BoxLayout.X_AXIS)); all.setOpaque(false);
    big = null; bigH = h;
    if (face != null) { big = new JLabel(SharpIcon.of(face, width(face, h), h)); JPanel p = paper(); p.add(big); p.setMaximumSize(p.getPreferredSize()); p.setAlignmentY(0); all.add(p); all.add(Box.createHorizontalStrut(4)); }
    box.setMaximumSize(box.getPreferredSize()); box.setAlignmentY(0); all.add(box);
    return all;
  }

  /** One line: the small card, its name and words, what picking it does. */
  static final class Row extends JPanel {
    final Offer o; final boolean card; boolean lit; final JLabel name, action; JLabel words;
    Row(Offer o, boolean card) {
      super(new BorderLayout(10, 0)); this.o = o; this.card = card;
      setBackground(PAPER); setBorder(new EmptyBorder(card ? 3 : 8, 10, card ? 3 : 8, 10)); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      if (card && o.face != null) { int h = ROW_H - 8; add(new JLabel(SharpIcon.of(o.face, width(o.face, h), h)), BorderLayout.WEST); }
      name = new JLabel(o.name); name.setFont(new Font("SansSerif", Font.BOLD, 14)); name.setForeground(INK);
      JPanel mid = new JPanel(new GridBagLayout()); mid.setOpaque(false); GridBagConstraints g = new GridBagConstraints(); g.gridx = 0; g.anchor = GridBagConstraints.LINE_START; g.weightx = 1;
      mid.add(name, g);
      if (o.detail != null && !o.detail.isEmpty()) { JLabel d = new JLabel(o.detail); d.setFont(new Font("SansSerif", Font.PLAIN, 12)); d.setForeground(SOFT); mid.add(d, g); words = d; }
      add(mid, BorderLayout.CENTER);
      action = o.action == null ? null : new JLabel(o.action);
      if (action != null) { action.setFont(new Font("SansSerif", Font.BOLD, 13)); action.setForeground(BLUE); action.setBorder(new EmptyBorder(0, 14, 0, 0)); add(action, BorderLayout.EAST); }
      if (card) setPreferredSize(new Dimension(getPreferredSize().width, ROW_H));
      getAccessibleContext().setAccessibleName(o.name);
      addMouseListener(new MouseAdapter() {
        @Override public void mouseEntered(MouseEvent e) { int i = rows.indexOf(Row.this); if (i >= 0) light(i); }
        @Override public void mouseReleased(MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e) && contains(e.getPoint()) && rows.contains(Row.this)) pick(Row.this); }
      });
    }
    void lit(boolean on) {
      lit = on; setBackground(!on ? PAPER : card ? LIT : BLUE); if (!card) { name.setForeground(on ? Color.WHITE : INK); if (words != null) words.setForeground(on ? Color.WHITE : SOFT); } repaint();
    }
  }
}
