package ccue.vassal;

import java.awt.Desktop;
import java.awt.Window;
import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;

/**
 * The module's About where each system expects it (docs/standards.md, "About where the system puts it"; Mark,
 * 20 Nov 2026: "about About - can we just make Mac conform for the C&amp;C UE family ... and also windows etc").
 * <ul>
 * <li><b>macOS:</b> the application menu. VASSAL starts each module's Player with the module's own name for that menu
 * ({@code -Xdock:name}), and its "About" item opened VASSAL's About; it now opens the module's About, and Help carries
 * no About of the module's. The module's About page shows VASSAL's logo and version, small, at the right of its footer
 * ({@link #footer}, {@link #vassalBadge}; Mark, 20 Nov 2026), opening VASSAL's release page on GitHub.</li>
 * <li><b>Windows and Linux:</b> the last item of Help, "About &lt;module&gt;", in place of VASSAL's "About VASSAL" (8 Dec 2026).</li>
 * </ul>
 * <pre>  Object item = ModuleAbout.install(label, this::showAbout);
 *  if (item != null) MenuManager.getInstance().addToSection("Documentation.Module", (MenuItemProxy) item);</pre>
 * A game calls it once the module's menus are built (after VASSAL has set its own About handler).
 */
public final class ModuleAbout {
  private ModuleAbout() { }

  /** Whether the system has an application menu with its own About (macOS). */
  public static boolean inAppMenu() {
    try { return System.getProperty("os.name", "").toLowerCase().startsWith("mac") && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_ABOUT); }
    catch (RuntimeException | LinkageError e) { return false; }
  }

  /** VASSAL's key for its About entry (the application menu's on macOS). */
  static final String VASSAL_ABOUT_KEY = "AboutScreen.about_vassal";

  /**
   * Whether this VASSAL keeps a single About entry of its own for the module (Mark's VASSAL branch
   * "about-screen-rationalisation", 3.8.3: the application menu's About on macOS, the last item of Help elsewhere, named
   * after the module): then the module's About takes that entry rather than adding its own.
   */
  public static boolean vassalSingleAbout() {
    try { VASSAL.build.module.documentation.AboutScreen.class.getMethod("getModuleAboutMenuText", VASSAL.build.GameModule.class); return true; }
    catch (NoSuchMethodException | RuntimeException | LinkageError e) { return false; }
  }

  /** VASSAL's key for the legacy About Screen's Help item ("About Module"). */
  static final String LEGACY_ABOUT_KEY = "Documentation.about_module";

  /**
   * Puts the module's About in its place, on every system (Mark, 8 Dec 2026, the engine project's handover "standard
   * About and Mac Dock icon, done inside modules"): VASSAL's own About entry ({@code AboutScreen.about_vassal}) opens
   * {@code show} and is named {@code label}. On macOS that is the application menu's About; on Windows and Linux it is
   * the last item of the game window's Help, so Help ends with one "About &lt;module&gt;" and no "About VASSAL" (the
   * Module Manager keeps VASSAL's). The legacy About Screen's Help item (kept in the buildFile, pointing at the square
   * tile, because Mark's Mac build of VASSAL reads its Dock icon from it) is hidden. The result is always null: nothing
   * for the game to add to Help (it is an Object so that older games' {@code if (item != null)} still compile).
   * <p>VASSAL may set its own About after the module's components are built (3.8.3's GameModule.build does; Mark's Mac,
   * 20 Nov 2026: "the vassal about is not displaced"), so the module's is set again once the build has finished and each
   * time the module's window becomes active.</p>
   */
  public static Object install(String label, Runnable show) {
    javax.swing.Action act = new AbstractAction(label) { @Override public void actionPerformed(ActionEvent e) { show.run(); } };
    Runnable claim = () -> {
      try {
        VASSAL.tools.menu.MenuManager mm = VASSAL.tools.menu.MenuManager.getInstance();
        mm.addAction(VASSAL_ABOUT_KEY, act);   // macOS: the application menu's About handler; elsewhere Help's last item, relabelled
        mm.removeAction(LEGACY_ABOUT_KEY);     // hides the legacy About Screen's "About Module"
      }
      catch (RuntimeException | LinkageError e) { /* below */ }
      if (inAppMenu()) {
        try { Desktop.getDesktop().setAboutHandler(e -> show.run()); } catch (RuntimeException | LinkageError e) { /* VASSAL's stays */ }
      }
    };
    claim.run();
    javax.swing.SwingUtilities.invokeLater(claim);   // after the build that is running now
    reclaimOnActivation(claim);
    return null;
  }
  /** Runs {@code claim} when the module's window opens and each time it becomes active (cheap, and idempotent). */
  static void reclaimOnActivation(Runnable claim) {
    Runnable hook = () -> {
      try {
        VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
        Window w = gm == null ? null : gm.getPlayerWindow();
        if (w == null) return;
        w.addWindowListener(new java.awt.event.WindowAdapter() {
          @Override public void windowOpened(java.awt.event.WindowEvent e) { claim.run(); }
          @Override public void windowActivated(java.awt.event.WindowEvent e) { claim.run(); }
        });
      } catch (RuntimeException | LinkageError e) { /* the claims already made stand */ }
    };
    javax.swing.SwingUtilities.invokeLater(hook);
  }

  /** VASSAL's release page on GitHub for the running version (tags are the bare version, "3.8.1"); the releases list
   *  when the version is not known. */
  public static String releaseUrl() {
    String v = vassalVersion();
    return v.matches("\\d+(\\.\\d+)+") ? "https://github.com/vassalengine/vassal/releases/tag/" + v : "https://github.com/vassalengine/vassal/releases";
  }

  /**
   * The About page's footer (Mark, 20 Nov 2026: "the vassal moniker needs to be on the righthand side, right justified on
   * the footer - same Y as the "turn off" box. Click through to Vassal 3.8 release page (GitHub)"): {@code left} (the
   * start-up page's "Don't display again" tick box, or null) at the left, VASSAL's badge right-justified on the same line.
   */
  public static javax.swing.JPanel footer(javax.swing.JComponent left, java.awt.Color fg) {
    javax.swing.JPanel r = new javax.swing.JPanel(new java.awt.BorderLayout()); r.setOpaque(false);
    r.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 10, 4, 12));
    if (left != null) r.add(left, java.awt.BorderLayout.WEST);
    javax.swing.JComponent b = vassalBadge(fg);
    javax.swing.JPanel east = new javax.swing.JPanel(new java.awt.GridBagLayout()); east.setOpaque(false); east.add(b);   // centred on the tick box's line
    r.add(east, java.awt.BorderLayout.EAST);
    return r;
  }

  /** VASSAL's logo (VASSAL's own images/VASSAL-256x256.png, 18 px) and "Vassal 3.8.1" (standards, "Vassal, not VASSAL") in small {@code fg} text, for the
   *  right of the About page's footer ({@link #footer}); a click opens VASSAL's release page ({@link #releaseUrl}). */
  public static javax.swing.JComponent vassalBadge(java.awt.Color fg) {
    String v = vassalVersion();
    javax.swing.JLabel l = new javax.swing.JLabel(("Vassal " + v).trim());
    java.awt.image.BufferedImage im = vassalLogo();
    if (im != null) l.setIcon(ccue.ui.SharpIcon.of(im, 18, 18));   // sharp on a scaled screen
    l.setForeground(fg); l.setFont(l.getFont().deriveFont(java.awt.Font.PLAIN, 10f)); l.setIconTextGap(5);
    String url = releaseUrl();
    l.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)); l.setToolTipText(url);
    ccue.ui.Clicks.on(l, () -> VASSAL.tools.BrowserSupport.openURL(url));
    return l;
  }

  /** VASSAL's logo from VASSAL's own jar (VASSAL's class first: the module's class loader did not find it on a Mac with
   *  VASSAL 3.8.2, where the badge showed its words alone), or null. */
  static java.awt.image.BufferedImage vassalLogo() {
    String[] names = { "/images/VASSAL-256x256.png", "/images/VASSAL.png", "/images/VASSAL-128x128.png" };
    ClassLoader[] cls = { VASSAL.Info.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ModuleAbout.class.getClassLoader() };
    for (String n : names) {
      try (java.io.InputStream in = VASSAL.Info.class.getResourceAsStream(n)) { if (in != null) { java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(in); if (im != null) return im; } }
      catch (java.io.IOException | RuntimeException | LinkageError e) { /* next */ }
      for (ClassLoader cl : cls) {
        if (cl == null) continue;
        try (java.io.InputStream in = cl.getResourceAsStream(n.substring(1))) { if (in != null) { java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(in); if (im != null) return im; } }
        catch (java.io.IOException | RuntimeException e) { /* next */ }
      }
    }
    return null;
  }

  /** VASSAL's version, from its own jar's git.properties ("git.version=3.8.1"); {@code VASSAL.Info.getVersion()} gave
   *  "1.2.3" outside VASSAL's launcher, so it is only the fallback. */
  public static String vassalVersion() {
    try (java.io.InputStream in = VASSAL.Info.class.getResourceAsStream("/git.properties")) {
      if (in != null) { java.util.Properties p = new java.util.Properties(); p.load(in); String v = p.getProperty("git.version"); if (v != null && !v.isEmpty()) return v.trim(); }
    } catch (java.io.IOException | RuntimeException | LinkageError e) { /* fall back */ }
    try { return VASSAL.Info.getVersion(); } catch (RuntimeException | LinkageError e) { return ""; }
  }

  /** VASSAL's own About window. Not for a button on the module's page: opened from a modal page it could not be closed
   *  (Mark, 20 Nov 2026); use {@link #vassalBadge}. */
  @Deprecated
  public static void aboutVassal(Window owner) {
    new VASSAL.launch.AboutVASSALAction(owner).actionPerformed(new ActionEvent(owner == null ? new Object() : owner, ActionEvent.ACTION_PERFORMED, "about"));
  }
}
