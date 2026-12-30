package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.*;

/**
 * Choose a card by its picture (standards, "Choose a card by its picture"; Mark, 20 Nov 2026, CCA Issus Game 011: "Order 1 -
 * just give the 3 card options. Do it by image of each card. Don't worry if it is a duplicate or not. Present the card in a
 * window that i can move around the screen and that shows the cards at a readable size. This will be a standard (core) for
 * similar choose card actions in other c&c games").
 *
 * A window of its own, not modal, that the player moves anywhere (it opens where it was last left, per kind of choice):
 * the prompt, then every card offered side by side as its own picture, a duplicate as a card of its own, at a readable
 * height. A click on a card picks it ({@code onPick} gets its index in the list given); the game then shows the next
 * choice with {@link #show} again (the same window, refreshed; the same choice again leaves it as it is) or closes it with
 * {@link #close}. Closed by the player, it stays closed for that choice until {@link #reopen}. Cards not on offer
 * may be shown greyed ({@code enabled}). Game-neutral: the game passes the pictures, names and words.
 */
public final class CardChooser {
  private CardChooser() {}
  private static final Map<String, Point> PLACES = new HashMap<>();
  private static JDialog open; private static String openKey, openSig;
  private static boolean dismissed;   // the player closed it: not shown again until reopened or the choice changes

  /** The height a card is shown at: readable, within the screen (a third of its height, 260 to 420 pixels). */
  public static int cardHeight(Component owner) {
    GraphicsConfiguration gc = owner == null ? null : owner.getGraphicsConfiguration();
    Rectangle sb = gc == null ? new Rectangle(0, 0, 1440, 875) : gc.getBounds();
    return Math.max(260, Math.min(420, sb.height / 3));
  }

  /** The least card height before the cards go onto a second row. */
  public static final int MIN_H = 200, GAP = 12, MARGIN = 40;

  /** The card height for these cards (each {width, height}) so that one row fits {@code screenW * 0.95} (Samurai Battles,
   *  30 Dec 2026: six Dragon cards at a third of a 1200 px screen made a 2401 px window, the last card off the screen);
   *  never under {@link #MIN_H}, where {@link #perRow} puts them on more rows instead. */
  public static int fitHeight(int h, List<int[]> sizes, int screenW) {
    double room = screenW * 0.95 - MARGIN, ratio = 0; int n = 0;
    for (int[] d : sizes) { if (d == null || d[1] <= 0) continue; ratio += d[0] / (double) d[1]; n++; }
    if (n == 0) return h;
    int fit = (int) Math.floor((room - (GAP + 4) * n - GAP) / ratio);   // each button adds its 2 px edges and a gap
    return Math.max(Math.min(MIN_H, h), Math.min(h, fit));
  }
  /** How many cards a row holds at card height {@code h} within {@code screenW * 0.95} (at least one). */
  public static int perRow(int h, List<int[]> sizes, int screenW) {
    double room = screenW * 0.95 - MARGIN, used = GAP; int k = 0, most = 0;
    for (int[] d : sizes) {
      if (d == null || d[1] <= 0) continue;
      double cw = d[0] * (double) h / d[1] + 4 + GAP;   // the button's edge and the gap
      if (used + cw > room && k > 0) { most = Math.max(most, k); k = 0; used = GAP; }
      used += cw; k++;
    }
    return Math.max(1, Math.max(most, k));
  }

  /**
   * Show (or refresh) the chooser.
   * @param key      the kind of choice ("keep", "discard"...): the window opens where this kind was last left
   * @param owner    the game's window
   * @param title    the window's title
   * @param prompt   what to do (plain text or HTML)
   * @param faces    the cards' pictures, in order (a duplicate is listed again)
   * @param names    the cards' names, for the hover (same order)
   * @param enabled  which may be picked (null: all)
   * @param onPick   given the index picked
   */
  public static void show(String key, Component owner, String title, String prompt, List<BufferedImage> faces, List<String> names, boolean[] enabled, IntConsumer onPick) {
    if (GraphicsEnvironment.isHeadless()) return;
    if (open != null && !key.equals(openKey)) close();
    String sig = key + "|" + title + "|" + prompt + "|" + names + "|" + Arrays.toString(enabled) + "|" + faces.size();
    if (sig.equals(openSig) && (dismissed || open != null && open.isShowing())) return;   // nothing new: leave it as it is
    dismissed = false; openSig = sig;
    Window w = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
    if (open == null) {
      open = new JDialog(w, title, Dialog.ModalityType.MODELESS); openKey = key;
      open.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
      open.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { dismissed = true; } });
      open.addComponentListener(new ComponentAdapter() { @Override public void componentMoved(ComponentEvent e) { if (open != null && open.isShowing()) PLACES.put(openKey, open.getLocation()); } });
    }
    open.setTitle(title);
    GraphicsConfiguration gc = owner == null ? null : owner.getGraphicsConfiguration();
    Rectangle screen = gc == null ? new Rectangle(0, 0, 1440, 875) : gc.getBounds();
    List<int[]> sizes = new ArrayList<>(); for (BufferedImage im : faces) sizes.add(im == null ? null : new int[] { im.getWidth(), im.getHeight() });
    int h = fitHeight(cardHeight(owner), sizes, screen.width);
    int across = perRow(h, sizes, screen.width), shown = 0; for (BufferedImage im : faces) if (im != null) shown++;
    JPanel row = across >= shown ? new JPanel(new FlowLayout(FlowLayout.CENTER, GAP, 8)) : new JPanel(new GridLayout(0, across, GAP, 8));
    row.setBorder(BorderFactory.createEmptyBorder(8, GAP, 8, GAP));
    for (int i = 0; i < faces.size(); i++) {
      BufferedImage im = faces.get(i); if (im == null) continue;
      int cw = Math.max(1, im.getWidth() * h / im.getHeight());
      boolean ok = enabled == null || (i < enabled.length && enabled[i]);
      JButton b = new ReadableButton(SharpIcon.of(im, cw, h));   // sharp on a scaled screen
      b.setDisabledIcon(SharpIcon.disabled(im, cw, h));
      b.setMargin(new Insets(2, 2, 2, 2)); b.setFocusPainted(false); b.setContentAreaFilled(false);
      b.setBorder(BorderFactory.createLineBorder(new Color(0x8c, 0x5a, 0x2a), 2));
      b.setCursor(Cursor.getPredefinedCursor(ok ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
      b.setEnabled(ok);
      if (names != null && i < names.size()) b.setToolTipText(names.get(i));
      final int k = i;
      b.addActionListener(e -> onPick.accept(k));
      b.addMouseListener(new MouseAdapter() {
        @Override public void mouseEntered(MouseEvent e) { if (b.isEnabled()) b.setBorder(BorderFactory.createLineBorder(new Color(0xd4, 0xaf, 0x37), 4)); }
        @Override public void mouseExited(MouseEvent e) { b.setBorder(BorderFactory.createLineBorder(new Color(0x8c, 0x5a, 0x2a), 2)); }
      });
      row.add(b);
    }
    JLabel p = new JLabel("<html><body style='width:" + Math.max(300, row.getPreferredSize().width - 40) + "px'>" + prompt + "</body></html>");
    p.setBorder(BorderFactory.createEmptyBorder(10, 14, 2, 14)); p.setFont(p.getFont().deriveFont(Font.BOLD, 14f));
    JPanel all = new JPanel(new BorderLayout()); all.add(p, BorderLayout.NORTH); all.add(row, BorderLayout.CENTER);
    open.setContentPane(all); open.pack();
    Point at = PLACES.get(key);
    if (at != null) open.setLocation(at); else open.setLocationRelativeTo(w);
    Rectangle r = open.getBounds();   // all of it on the screen
    open.setLocation(Math.max(screen.x, Math.min(r.x, screen.x + screen.width - r.width)), Math.max(screen.y, Math.min(r.y, screen.y + screen.height - r.height)));
    if (!open.isShowing()) open.setVisible(true);
    open.revalidate(); open.repaint();
  }
  /** Close the chooser (the choice is made, or no longer asked). */
  public static void close() {
    if (open == null) return;
    if (open.isShowing()) PLACES.put(openKey, open.getLocation());
    open.dispose(); open = null; openKey = null; openSig = null; dismissed = false;
  }
  /** Show the chooser again after the player closed it (the game's own button for the choice). */
  public static void reopen() { dismissed = false; openSig = null; }
  /** Whether a chooser of this kind is showing. */
  public static boolean showing(String key) { return open != null && open.isShowing() && key.equals(openKey); }
}
