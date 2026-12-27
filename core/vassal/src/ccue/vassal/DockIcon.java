package ccue.vassal;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Taskbar;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * The module's own icon in the macOS Dock while the module is open (and on Windows and Linux its windows' icons, which
 * those systems show in the taskbar or dock: {@link #installWindowIcons}) (docs/standards.md, "The module's own Dock icon";
 * Mark, 8 Dec 2026, the engine project's handover "standard About and Mac Dock icon, done inside modules", from his
 * VASSAL branch "module-dock-icon"). Every UE module ships a square tile, {@code images/ue_tile.png} (the legacy About
 * Screen's image and the buildFile's {@code aboutImage}), drawn by the game's {@code tools/build_ue_tile.py}; it is shown
 * as a rounded tile on Apple's icon grid with Vassal's badge in the lower right, as VASSAL's {@code ModuleIcon} draws it,
 * so stock VASSAL 3.8 shows the same icon as Mark's Mac build. Where VASSAL sets the Dock icon itself (Mark's Mac build:
 * {@code VASSAL.launch.ModuleDockIcon}, drawn from the legacy About Screen's image) the module leaves it to VASSAL.
 * <pre>  ccue.vassal.DockIcon.install();   // in the module's addTo, beside ModuleAbout.install</pre>
 * <p>Each module runs in its own Player, which ends when the module closes, so the icon never has to be put back.
 * Stock VASSAL never sets the Dock icon, so the module sets it once, and again when the build has finished. A Dock badge
 * (CCN's "Your move" count) is kept: setting the icon does not clear it. A decoration only: nothing here ever stops the
 * module loading.</p>
 * <p>The name the Dock shows on hover ("java" for a Player) is the executable's name: {@link DockName} restarts the
 * Player through a link named after the module.</p>
 */
public final class DockIcon {
  private DockIcon() { }

  /** The module's square tile, in its archive. */
  public static final String TILE = "images/ue_tile.png";
  /** The size the Dock icon is drawn at (the Dock scales it down). */
  static final int SIZE = 512;
  /** Apple's icon grid: the tile is 824 of 1024 px, its corner radius 185. */
  static final double INSET = 100.0 / 1024, RADIUS = 185.0 / 824;

  /** Whether the Dock icon was set by {@link #install} (for checks). */
  static volatile boolean dockSet;
  private static volatile Image dockIcon;

  /** Whether this VASSAL sets a module's Dock icon itself (Mark's Mac build, or a future release). */
  public static boolean engineSetsDockIcon() {
    try { Class.forName("VASSAL.launch.ModuleDockIcon"); return true; }
    catch (ClassNotFoundException | LinkageError e) { return false; }
  }

  /** Shows the open module's tile in the Dock (macOS). Call once, from the module's {@code addTo}. */
  public static void install() {
    try {
      VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
      if (gm == null) return;
      BufferedImage tile;
      try (InputStream in = gm.getDataArchive().getInputStream(TILE)) { tile = javax.imageio.ImageIO.read(in); }
      install(tile);
    }
    catch (Exception | LinkageError e) { /* no tile: VASSAL's icon stays */ }
  }

  /** As {@link #install()}, with the tile given. Does nothing for a null tile. */
  public static void install(BufferedImage tile) {
    if (tile == null || java.awt.GraphicsEnvironment.isHeadless()) return;
    if (!mac()) { installWindowIcons(tile); return; }
    if (engineSetsDockIcon()) return;
    dockIcon = render(tile, SIZE, INSET, vassalLogo());
    apply();
    javax.swing.SwingUtilities.invokeLater(DockIcon::apply);   // again once the build that is running now has finished
  }

  /** Sets the Dock icon. Cheap and idempotent; never throws. */
  static void apply() {
    Image d = dockIcon;
    if (d != null) {
      try {
        if (Taskbar.isTaskbarSupported()) {
          Taskbar t = Taskbar.getTaskbar();
          if (t.isSupported(Taskbar.Feature.ICON_IMAGE)) {
            t.setIconImage(d);
            dockSet = true;
          }
        }
      }
      catch (RuntimeException | LinkageError e) { /* VASSAL's icon stays */ }
    }
  }

  /**
   * The sizes Windows and Linux ask a window's icon for (title bar, taskbar, Alt-Tab, docks), at 100% to 200% scaling;
   * the system picks the nearest, so it never rescales one big picture into a blur.
   */
  static final int[] WINDOW_SIZES = {16, 20, 24, 32, 40, 48, 64, 96, 128, 256};
  /** Below this Vassal's badge is a smudge of a few pixels: the smaller icons go without it. */
  static final int WINDOW_BADGE_MIN = 32;
  private static volatile java.util.List<Image> windowIcons;
  private static volatile boolean windowWatch;

  /**
   * Windows and Linux (Mark, 18 Dec 2026: "Make the vassal icons (Mac Doc) and Vassal+ tools cross-platform"): those
   * systems take the taskbar's, the dock's, Alt-Tab's and the title bar's icon from each window, not from a Dock call.
   * So the module's tile, cropped to the tile's edge (no Apple grid margin) and badged from {@link #WINDOW_BADGE_MIN} px,
   * is set on the Player window and on every frame or dialog opened after it. Each module has its own Player, so every
   * window there is the module's. Never throws.
   */
  static void installWindowIcons(BufferedImage tile) {
    try {
      windowIcons = windowIcons(tile, vassalLogo());
      javax.swing.SwingUtilities.invokeLater(() -> {
        try {
          for (java.awt.Window w : java.awt.Window.getWindows()) applyWindow(w);
          if (!windowWatch) {
            windowWatch = true;
            java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
              if (e.getID() == java.awt.event.WindowEvent.WINDOW_OPENED && e.getSource() instanceof java.awt.Window) applyWindow((java.awt.Window) e.getSource());
            }, java.awt.AWTEvent.WINDOW_EVENT_MASK);
          }
        }
        catch (RuntimeException | LinkageError e) { /* Vassal's icons stay */ }
      });
    }
    catch (RuntimeException | LinkageError e) { /* Vassal's icons stay */ }
  }

  private static void applyWindow(java.awt.Window w) {
    java.util.List<Image> icons = windowIcons;
    if (icons == null || !(w instanceof java.awt.Frame || w instanceof java.awt.Dialog) || icons.equals(w.getIconImages())) return;
    w.setIconImages(icons);
    dockSet = true;
  }

  /** The window icons at each of {@link #WINDOW_SIZES}, drawn once at 512 px and halved down (sharper than one step). */
  public static java.util.List<Image> windowIcons(BufferedImage tile, BufferedImage logo) {
    BufferedImage badged = render(tile, SIZE, 0, logo), plain = render(tile, SIZE, 0, null);
    java.util.List<Image> out = new java.util.ArrayList<>();
    for (int s : WINDOW_SIZES) out.add(scaled(s >= WINDOW_BADGE_MIN && logo != null ? badged : plain, s));
    return java.util.Collections.unmodifiableList(out);
  }

  static BufferedImage scaled(BufferedImage src, int size) {
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= size) cur = resized(cur, cur.getWidth() / 2);
    return cur.getWidth() == size ? cur : resized(cur, size);
  }

  private static BufferedImage resized(BufferedImage src, int size) {
    BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(src, 0, 0, size, size, null);
    }
    finally { g.dispose(); }
    return out;
  }

  static boolean mac() { return System.getProperty("os.name", "").toLowerCase().startsWith("mac"); }

  /** VASSAL's own logo, for the badge; null when it can't be read. */
  public static BufferedImage vassalLogo() {
    try (InputStream in = DockIcon.class.getResourceAsStream("/images/VASSAL-256x256.png")) {
      return in == null ? null : javax.imageio.ImageIO.read(in);
    }
    catch (Exception e) { return null; }
  }

  /**
   * The icon: {@code tile} cropped to fill a rounded square with a soft shadow, {@code inset} (a fraction of
   * {@code size}) of transparent margin round it, and, when {@code logo} is given, Vassal's badge in the lower right.
   */
  public static BufferedImage render(BufferedImage tile, int size, double inset, BufferedImage logo) {
    BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = icon.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      double in = size * inset, t = size - 2 * in, r = t * RADIUS;
      Shape box = new RoundRectangle2D.Double(in, in, t, t, 2 * r, 2 * r);
      if (in > 0) {   // a soft shadow under the tile, as other Dock icons have
        double off = size / 100.0;
        for (int i = 6; i >= 1; i--) {
          double grow = i * size / 256.0;
          g.setColor(new Color(0, 0, 0, 7));
          g.fill(new RoundRectangle2D.Double(in - grow, in - grow + off, t + 2 * grow, t + 2 * grow, 2 * (r + grow), 2 * (r + grow)));
        }
      }
      Shape clip = g.getClip();
      g.clip(box);
      g.setColor(Color.WHITE);
      g.fill(box);
      Image src = smooth(tile, t);
      double s = Math.max(t / tile.getWidth(), t / tile.getHeight()), w = tile.getWidth() * s, h = tile.getHeight() * s;
      g.drawImage(src, (int) Math.round(in + (t - w) / 2), (int) Math.round(in + (t - h) / 2), (int) Math.round(w), (int) Math.round(h), null);
      g.setClip(clip);
      g.setColor(new Color(0, 0, 0, 60));
      g.setStroke(new BasicStroke((float) Math.max(1, size / 256.0)));
      g.draw(box);
      if (logo != null) {
        double br = t * 0.175, cx = in + t - br * 0.95, cy = cx;
        Shape disc = new Ellipse2D.Double(cx - br, cy - br, 2 * br, 2 * br);
        g.setColor(new Color(0, 0, 0, 70));
        g.fill(new Ellipse2D.Double(cx - br + size / 170.0, cy - br + size / 110.0, 2 * br, 2 * br));
        g.setColor(new Color(0xEEF0EA));
        g.fill(disc);
        g.setColor(new Color(0, 0, 0, 50));
        g.setStroke(new BasicStroke((float) Math.max(1, size / 300.0)));
        g.draw(disc);
        double ls = br * 1.6;
        g.drawImage(smooth(logo, ls), (int) Math.round(cx - ls / 2), (int) Math.round(cy - ls / 2), (int) Math.round(ls), (int) Math.round(ls), null);
      }
    }
    finally { g.dispose(); }
    return icon;
  }

  /** The image scaled smoothly towards {@code target} px across when it is much larger (bicubic alone aliases). */
  private static Image smooth(BufferedImage im, double target) {
    int w = im.getWidth();
    if (w <= target * 2) return im;
    int nw = (int) Math.max(1, Math.round(target)), nh = (int) Math.max(1, Math.round(im.getHeight() * target / w));
    return im.getScaledInstance(nw, nh, Image.SCALE_SMOOTH);
  }
}
