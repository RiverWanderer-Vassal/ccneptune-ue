package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Rules OFF: the pieces off the battlefield, as a palette (core standard "Play levels are core"; Mark, 17 Nov 2026):
 * each is dragged onto a hex to bring it back (one taken from the Victory Banner track gives its banner back), grouped
 * by side, a piece from the track marked in gold. Only pieces that have left the battlefield are offered. The drag
 * carries the text {@code <flavor><id>}, which the game's battlefield accepts as a drop. From CCN UE
 * ({@code ccnue.ui.OffBoardWindow}) in core v0.131.0.
 */
public final class OffBoardPalette {
  /** One piece off the battlefield. */
  public static final class Entry {
    public final int id; public final BufferedImage art; public final String code, tip; public final boolean onTrack;
    /** tip: the game's full hover (the piece's name, on the track or not, how to bring it back). */
    public Entry(int id, BufferedImage art, String code, String tip, boolean onTrack) { this.id = id; this.art = art; this.code = code; this.tip = tip; this.onTrack = onTrack; }
  }
  /** One side's pieces. */
  public static final class Group {
    public final String name; public final Color colour; public final List<Entry> pieces;
    public Group(String name, Color colour, List<Entry> pieces) { this.name = name; this.colour = colour; this.pieces = pieces; }
  }
  /** What the game supplies. */
  public interface Host {
    String title();
    /** How to use it (above the pieces). */
    String how();
    /** Nothing off the battlefield. */
    String none();
    /** The sides' pieces off the battlefield, for this player (empty groups left out). */
    List<Group> groups();
    /** The drag's text before the piece's id. */
    String flavor();
  }

  private final Host h;
  private JDialog win;
  private JPanel body;
  public OffBoardPalette(Host h) { this.h = h; }

  public boolean isOpen() { return win != null && win.isShowing(); }
  public void close() { if (win != null) { win.dispose(); win = null; } }
  /** Opens it over owner's window, or closes it. */
  public void toggle(Component owner) {
    if (isOpen()) { close(); return; }
    if (GraphicsEnvironment.isHeadless()) return;
    Window w = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
    win = new JDialog(w, h.title(), Dialog.ModalityType.MODELESS);
    win.setFocusableWindowState(false);
    body = new JPanel(); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS)); body.setBorder(new EmptyBorder(8, 10, 10, 10));
    body.setBackground(new Color(0x2b, 0x30, 0x2a));
    JScrollPane sp = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); sp.setBorder(null); sp.getVerticalScrollBar().setUnitIncrement(16);
    win.setContentPane(sp);
    fill();
    win.setSize(380, 460);
    if (w != null) win.setLocation(w.getX() + 60, w.getY() + 120);
    win.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { win = null; } });
    win.setVisible(true);
  }
  /** Brought up to date (each refresh of the game's panel). */
  public void refresh() { if (isOpen()) fill(); }

  /** The content (tests). */
  public JPanel content() { if (body == null) { body = new JPanel(); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS)); } fill(); return body; }

  void fill() {
    body.removeAll();
    JLabel how = new JLabel("<html><body style='width:290px'>" + h.how() + "</body></html>");
    how.setForeground(new Color(230, 225, 205)); how.setAlignmentX(0f); body.add(how); body.add(Box.createVerticalStrut(8));
    boolean any = false;
    for (Group gr : h.groups()) {
      if (gr.pieces.isEmpty()) continue;
      any = true;
      JLabel head = new JLabel(gr.name); head.setFont(head.getFont().deriveFont(Font.BOLD, 13f));
      head.setForeground(gr.colour); head.setAlignmentX(0f);
      body.add(head);
      JPanel grid = new JPanel(new GridLayout(0, 5, 6, 6)); grid.setOpaque(false);
      for (Entry e : gr.pieces) grid.add(tile(e));
      JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4)); row.setOpaque(false); row.setAlignmentX(0f); row.add(grid);
      row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
      body.add(row); body.add(Box.createVerticalStrut(6));
    }
    if (!any) { JLabel none = new JLabel(h.none()); none.setForeground(new Color(200, 200, 190)); none.setAlignmentX(0f); body.add(none); }
    body.revalidate(); body.repaint();
  }
  JComponent tile(Entry e) {
    JLabel l = new JLabel(e.art == null ? null : SharpIcon.high(e.art, 52));
    if (e.art == null) l.setText(e.code);
    l.setPreferredSize(new Dimension(58, 60)); l.setHorizontalAlignment(SwingConstants.CENTER);
    l.setOpaque(true); l.setBackground(e.onTrack ? new Color(0x5a, 0x4a, 0x20) : new Color(0x3a, 0x40, 0x38));
    l.setBorder(BorderFactory.createLineBorder(e.onTrack ? new Color(0xe0, 0xc0, 0x60) : new Color(0x60, 0x66, 0x5c)));
    l.setToolTipText(Tip.wrap(e.tip));
    l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    String text = h.flavor() + e.id;
    l.setTransferHandler(new TransferHandler() {
      @Override public int getSourceActions(JComponent c) { return COPY; }
      @Override protected java.awt.datatransfer.Transferable createTransferable(JComponent c) { return new java.awt.datatransfer.StringSelection(text); }
    });
    l.addMouseMotionListener(new MouseMotionAdapter() {
      @Override public void mouseDragged(MouseEvent ev) { l.getTransferHandler().exportAsDrag(l, ev, TransferHandler.COPY); }
    });
    return l;
  }
}
