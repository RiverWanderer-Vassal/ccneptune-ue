package ccue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.function.Supplier;
import javax.swing.*;

/**
 * A player aid sheet, shown whole (Mark, 29 Dec 2026: "I don't want individual "cards" but the whole player aid in
 * tip-top resolution, easily zoomed in etc."). It opens fitted to the window with the whole sheet in view; the wheel zooms
 * at the pointer, a drag moves the sheet, double-click fits it again, and buttons give zoom out, zoom in, whole sheet and
 * full width (keys + / - / 0 too). Sharp at every size: drawn from the full-resolution scan with area-averaged scaling, at
 * the screen's own pixel size on a scaled (HiDPI) screen. The scan and its scaled copy are held softly (a 300 dpi page is
 * about 25 MB decoded) and read again when needed. From CCN UE's PlayerAids.Page (core v0.156.0).
 *
 * <p>Game-free: the game gives the sheet's size and how to load it (its art), and its words through {@link Strings}
 * (keys in {@link #EN}; null: English).
 */
public final class AidViewer extends JPanel {
  /** The English words, for the games' language files. */
  public static final String[][] EN = {
      { "ui.aidview.out", "Zoom out" }, { "ui.aidview.in", "Zoom in" },
      { "ui.aidview.whole", "Whole sheet" }, { "ui.aidview.width", "Full width" },
      { "ui.aidview.hint", "Wheel to zoom at the pointer, drag to move, double-click for the whole sheet." },
  };
  static String en(String k) { for (String[] e : EN) if (e[0].equals(k)) return e[1]; return k; }

  /** The sheet itself (in a scroll pane). */
  public final Sheet sheet;
  final JScrollPane scroll;

  /**
   * @param size the sheet's size in pixels at full resolution
   * @param load reads the full-resolution sheet (null when it cannot)
   * @param words the game's words (null: English)
   */
  public AidViewer(Dimension size, Supplier<BufferedImage> load, Strings words) {
    super(new BorderLayout());
    Strings w = words != null ? words : (k, a) -> en(k);
    sheet = new Sheet(size, load);
    scroll = new JScrollPane(sheet);
    scroll.getVerticalScrollBar().setUnitIncrement(24); scroll.getHorizontalScrollBar().setUnitIncrement(24);
    scroll.setWheelScrollingEnabled(false);   // the wheel zooms
    scroll.getViewport().addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { sheet.revalidate(); sheet.repaint(); } });
    add(scroll, BorderLayout.CENTER);
    JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
    bar.add(button("\u2212", w.t("ui.aidview.out"), () -> sheet.zoomAt(1 / STEP, null)));
    bar.add(button("+", w.t("ui.aidview.in"), () -> sheet.zoomAt(STEP, null)));
    bar.add(button(w.t("ui.aidview.whole"), null, () -> sheet.fit(Fit.WHOLE)));
    bar.add(button(w.t("ui.aidview.width"), null, () -> sheet.fit(Fit.WIDTH)));
    JLabel hint = new JLabel("  " + w.t("ui.aidview.hint")); hint.setFont(hint.getFont().deriveFont(11f));
    bar.add(hint);
    add(bar, BorderLayout.NORTH);
  }

  static final double STEP = 1.2;
  static JButton button(String text, String tip, Runnable r) {
    JButton b = new ReadableButton(); b.setText(text); if (tip != null) b.setToolTipText(tip);
    b.setFocusable(false); b.addActionListener(e -> r.run()); return b;
  }

  /** How the sheet is fitted when no zoom is set. */
  public enum Fit { WHOLE, WIDTH }

  /** The sheet: fitted (whole or width) until zoomed, then at its own zoom. */
  public static final class Sheet extends JComponent {
    final int w, h; final Supplier<BufferedImage> load;
    Fit fit = Fit.WHOLE; double zoom = 0;   // 0: fitted
    private java.lang.ref.SoftReference<BufferedImage> full = new java.lang.ref.SoftReference<>(null), scaled = new java.lang.ref.SoftReference<>(null);
    private Point dragFrom;

    Sheet(Dimension size, Supplier<BufferedImage> load) {
      this.w = Math.max(1, size.width); this.h = Math.max(1, size.height); this.load = load;
      addMouseWheelListener(e -> zoomAt(Math.pow(1.12, -e.getPreciseWheelRotation()), e.getPoint()));
      MouseAdapter m = new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) { dragFrom = SwingUtilities.convertPoint(Sheet.this, e.getPoint(), getParent()); requestFocusInWindow(); }
        @Override public void mouseReleased(MouseEvent e) { dragFrom = null; setCursor(Cursor.getDefaultCursor()); }
        @Override public void mouseDragged(MouseEvent e) {
          if (dragFrom == null || !(getParent() instanceof JViewport)) return;
          JViewport v = (JViewport) getParent(); Point now = SwingUtilities.convertPoint(Sheet.this, e.getPoint(), v);
          Point p = v.getViewPosition(); p.translate(dragFrom.x - now.x, dragFrom.y - now.y); dragFrom = now;
          setView(v, p); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) fit(Fit.WHOLE); }
      };
      addMouseListener(m); addMouseMotionListener(m);
      setFocusable(true);
      addKeyListener(new KeyAdapter() {
        @Override public void keyTyped(KeyEvent e) {
          char c = e.getKeyChar();
          if (c == '+' || c == '=') zoomAt(STEP, null);
          else if (c == '-') zoomAt(1 / STEP, null);
          else if (c == '0') fit(Fit.WHOLE);
        }
      });
    }
    static void setView(JViewport v, Point p) {
      Dimension e = v.getExtentSize(), s = v.getView().getPreferredSize();
      p.x = Math.max(0, Math.min(p.x, s.width - e.width)); p.y = Math.max(0, Math.min(p.y, s.height - e.height));
      v.setViewPosition(p);
    }
    Dimension view() { Container v = getParent(); return v == null || v.getWidth() <= 0 ? new Dimension(900, 1100) : v.getSize(); }
    /** The fitted scale. */
    public double fitted() {
      Dimension v = view(); double sw = (v.width - 4) / (double) w;
      return Math.max(0.05, fit == Fit.WIDTH ? sw : Math.min(sw, (v.height - 4) / (double) h));
    }
    /** The scale shown now. */
    public double scale() { return zoom > 0 ? zoom : fitted(); }
    /** Fitted again, whole or to the width. */
    public void fit(Fit f) { fit = f; zoom = 0; revalidate(); repaint(); }
    /** Zoom by a factor, keeping the point under the pointer still (null: the middle of the view). */
    public void zoomAt(double by, Point at) {
      double old = scale(), z = Math.max(Math.min(0.1, fitted()), Math.min(3, old * by));
      if (Math.abs(z - old) < 1e-6) return;
      JViewport v = getParent() instanceof JViewport ? (JViewport) getParent() : null;
      Point pos = v == null ? new Point() : v.getViewPosition();
      if (at == null) { Dimension e = v == null ? view() : v.getExtentSize(); at = new Point(pos.x + e.width / 2, pos.y + e.height / 2); }
      int offX = at.x - pos.x, offY = at.y - pos.y;
      double fx = (at.x - left(old)) / old, fy = at.y / old;   // the sheet point under the pointer, at full size
      zoom = z; revalidate();
      if (v != null) { v.validate(); setView(v, new Point((int) Math.round(fx * z + left(z)) - offX, (int) Math.round(fy * z) - offY)); }
      repaint();
    }
    /** Where the sheet starts across, at this scale: centred while narrower than the view. */
    int left(double z) { return Math.max(0, (Math.max(getWidth(), view().width) - (int) (w * z)) / 2); }
    @Override public Dimension getPreferredSize() { double z = scale(); return new Dimension((int) (w * z), (int) (h * z)); }
    /** The sheet at this size, from the full scan with area-averaged scaling, kept while there is memory. */
    BufferedImage at(int sw, int sh) {
      BufferedImage s = scaled.get();
      if (s != null && s.getWidth() == sw && s.getHeight() == sh) return s;
      BufferedImage im = full.get();
      if (im == null) { im = load == null ? null : load.get(); if (im == null) return null; full = new java.lang.ref.SoftReference<>(im); }
      if (sw == im.getWidth() && sh == im.getHeight()) return im;
      s = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = s.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      if (sw < im.getWidth()) g.drawImage(im.getScaledInstance(sw, sh, Image.SCALE_SMOOTH), 0, 0, null);   // small print stays sharp when reduced
      else g.drawImage(im, 0, 0, sw, sh, null);
      g.dispose();
      scaled = new java.lang.ref.SoftReference<>(s);
      return s;
    }
    @Override protected void paintComponent(Graphics g0) {
      double z = scale();
      int sw = Math.max(1, (int) (w * z)), sh = Math.max(1, (int) (h * z));
      int x0 = Math.max(0, (getWidth() - sw) / 2);   // centred while narrower than the view
      double ds = g0 instanceof Graphics2D ? ((Graphics2D) g0).getTransform().getScaleX() : 1;
      if (ds > 1.05 && sw < w) {   // scaled screen: made at the screen's own pixels (never past the scan's)
        BufferedImage s = at(Math.min(w, (int) Math.round(sw * ds)), Math.min(h, (int) Math.round(sh * ds)));
        if (s != null) {
          Graphics2D g2 = (Graphics2D) g0.create();
          g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          g2.drawImage(s, x0, 0, sw, sh, null); g2.dispose();
        }
        return;
      }
      BufferedImage s = at(sw, sh);
      if (s != null) g0.drawImage(s, x0, 0, null);
    }
  }
}
