package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.text.html.HTMLEditorKit;

/**
 * The credits window (Mark, 13 Nov 2026: "pretty up the list of credits, if it exceeds the window panel height have the
 * text scroll after a brief delay, when it's done offer a scroll bar for that panel"). The credits are shown on the
 * About page's colours. When they are taller than the panel, they wait {@link #DELAY_MS}, then roll up slowly with no
 * scroll bar, always to the end (Mark, 20 Nov 2026: "Scroll credits to the end"): the reader's wheel or trackpad moves
 * them on or back and the roll carries on from there, and a click or a key does not stop it (a resting finger on a
 * trackpad stopped it part way). At the end the scroll bar appears. From CCN UE (#320) into cc-ue-core v0.8.0
 * (docs/standards.md, "Credits"); no game types.
 */
public final class ScrollingCredits {
  private ScrollingCredits() {}
  public static final int DELAY_MS = 1500, STEP_MS = 40;
  /** Pixels moved each step: about 30 px a second. */
  public static final int STEP_PX = 1;
  public static final Color BG = new Color(16, 28, 64), FG = new Color(0xf2ead8), GOLD = new Color(0xe8c870), DIM = new Color(0xb9b2a4);

  /** The style sheet for the credits' HTML: h1 the module, h2 a section, p.names the names, p.note a small line. */
  public static String css() {
    return "body { font-family: sans-serif; font-size: 12pt; color: #f2ead8; margin: 14px 22px; text-align: center; }"
      + "h1 { font-size: 17pt; color: #e8c870; margin: 6px 0 2px 0; }"
      + "h2 { font-size: 12pt; color: #e8c870; margin: 16px 0 3px 0; }"
      + "p { margin: 2px 0; }"
      + "p.sub { color: #d8d0bf; }"
      + "p.names { color: #f2ead8; }"
      + "p.note { color: #b9b2a4; font-size: 10pt; margin-top: 4px; }"
      + "hr { color: #3a4a78; }";
  }

  /** Shows the credits (body HTML, without html/body tags) in a modal window over owner. */
  public static void show(Window owner, String title, String bodyHtml, String closeLabel) {
    JDialog d = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
    JEditorPane pane = new JEditorPane();
    // the styles go in this document only: HTMLEditorKit.getStyleSheet() is the one shared by every HTML pane in the
    // program, so adding them there gave every later window the credits' pale, centred text (CCN UE: Battle notes)
    pane.setEditorKit(new HTMLEditorKit()); pane.setEditable(false); pane.setOpaque(true); pane.setBackground(BG);
    pane.setText("<html><head><style>" + css() + "</style></head><body>" + bodyHtml + "</body></html>");
    pane.setCaretPosition(0);   // from the top (setText leaves the caret, and the view, at the end)
    int w = 540, sbw = UIManager.getInt("ScrollBar.width") > 0 ? UIManager.getInt("ScrollBar.width") : 15;
    pane.setSize(new Dimension(w, Short.MAX_VALUE));
    int contentH = pane.getPreferredSize().height;
    Rectangle screen = owner != null && owner.getGraphicsConfiguration() != null ? owner.getGraphicsConfiguration().getBounds() : new Rectangle(0, 0, 1440, 875);
    int maxH = Math.min(560, Math.max(260, (owner != null && owner.isShowing() ? owner.getHeight() : screen.height) - 180));
    int h = Math.min(contentH, maxH);
    JScrollPane sp = new JScrollPane(pane, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setBorder(BorderFactory.createEmptyBorder()); sp.getViewport().setBackground(BG);
    // the text keeps its width when the scroll bar comes: the bar's room is kept free from the start
    pane.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, sbw));
    sp.setPreferredSize(new Dimension(w + sbw, h));
    sp.getVerticalScrollBar().setUnitIncrement(16);
    JButton close = new ReadableButton(closeLabel); close.addActionListener(e -> d.dispose());
    JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8)); south.setBackground(BG); south.add(close);
    JPanel root = new JPanel(new BorderLayout()); root.setBackground(BG);
    root.add(sp, BorderLayout.CENTER); root.add(south, BorderLayout.SOUTH);
    d.setContentPane(root);
    d.getRootPane().setDefaultButton(close);
    d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    if (contentH > h) roll(pane, sp, d, sbw);
    d.pack(); d.setResizable(false); d.setLocationRelativeTo(owner);
    SwingUtilities.invokeLater(() -> pane.scrollRectToVisible(new Rectangle(0, 0, 1, 1)));
    d.setVisible(true);
  }

  /** The slow roll, to the end; then the scroll bar. */
  static void roll(JEditorPane pane, JScrollPane sp, JDialog d, int sbw) {
    JViewport vp = sp.getViewport();
    Timer[] t = new Timer[1];
    Runnable done = () -> {
      if (t[0] != null) t[0].stop();
      if (sp.getVerticalScrollBarPolicy() != ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS) {
        Point at = vp.getViewPosition();
        pane.setBorder(BorderFactory.createEmptyBorder());
        sp.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS); sp.revalidate(); sp.repaint();
        SwingUtilities.invokeLater(() -> vp.setViewPosition(at));
      }
    };
    t[0] = new Timer(STEP_MS, e -> {
      int max = pane.getHeight() - vp.getExtentSize().height;
      Point p = vp.getViewPosition();
      if (p.y >= max) { done.run(); return; }
      vp.setViewPosition(new Point(p.x, Math.min(max, p.y + STEP_PX)));
    });
    t[0].setInitialDelay(DELAY_MS);
    // the reader's wheel moves the credits (the bar is hidden, so the scroll pane would not) and the roll goes on from there
    pane.addMouseWheelListener(e -> {
      if (sp.getVerticalScrollBarPolicy() == ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS) { sp.dispatchEvent(SwingUtilities.convertMouseEvent(pane, e, sp)); return; }
      int max = Math.max(0, pane.getHeight() - vp.getExtentSize().height);
      double by = e.getPreciseWheelRotation() * 16 * Math.max(1, e.getScrollAmount());
      Point p = vp.getViewPosition();
      vp.setViewPosition(new Point(p.x, (int) Math.max(0, Math.min(max, p.y + by))));
    });
    d.addWindowListener(new WindowAdapter() {
      @Override public void windowOpened(WindowEvent e) { t[0].start(); }
      @Override public void windowClosed(WindowEvent e) { t[0].stop(); }
    });
  }
}
