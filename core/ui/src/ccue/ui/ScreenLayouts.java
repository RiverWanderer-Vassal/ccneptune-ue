package ccue.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

/**
 * A layout for each screen arrangement (docs/standards.md, "A layout for each set of screens"; Mark, 26 Nov 2026: "can we
 * do anything to help folks get their preferred laptop and desktop configs auto setup on start?"). The module knows the
 * screens it runs on by their sizes ("1440x900", or "1440x900+2560x1440" with a monitor plugged in) and keeps, for each
 * arrangement it has seen, the layout the player left there: where the chat sits, the main window's bounds, and whatever
 * the game adds ({@link Part}: the battlefield in its own window, the hand layout, the zoom). When the arrangement changes
 * (a monitor plugged in or unplugged, the module opened on the other computer) the layout kept for the new one comes
 * back by itself; an arrangement seen for the first time starts from the Quick setup's Laptop or Desktop answer, which
 * the game applies ({@link #firstTime}).
 *
 * Kept on this computer (java.util.prefs, node {@code <prefix>/screenLayouts}), never in VASSAL's preferences or the
 * game's saves. Watching is a Swing timer on the event thread every two seconds: reading the screens and comparing a few
 * short strings, nothing slow (core standard, nothing slow on the UI thread).
 */
public final class ScreenLayouts {
  private ScreenLayouts() {}

  /** One thing the layout keeps: its current value as a line, and putting a kept line back. */
  public interface Part {
    String key();
    String get();
    void set(String v);
  }

  public static String prefsNode = "ccue/screenLayouts";
  static final List<Part> parts = new ArrayList<>();
  static String current;
  static javax.swing.Timer timer;
  /** Told the new arrangement's signature after a switch (the game may say "Laptop layout" on its status line). */
  public static Consumer<String> onSwitch;
  /** An arrangement seen for the first time: the game sets its starting layout here (from the Quick setup's answer). */
  public static Consumer<String> firstTime;

  public static synchronized void add(Part p) {
    for (Iterator<Part> i = parts.iterator(); i.hasNext(); ) if (i.next().key().equals(p.key())) i.remove();
    parts.add(p);
  }

  /** Starts keeping layouts for the game {@code prefix} ("ccnue"): puts back the layout kept for the screens now (or calls
   *  {@link #firstTime}), then watches for a change of screens. Call on the event thread once the window is laid out. */
  public static void start(String prefix) {
    prefsNode = prefix + "/screenLayouts";
    current = signature();
    if (!restore(current) && firstTime != null) try { firstTime.accept(current); } catch (RuntimeException ignored) { }
    if (timer == null) {
      timer = new javax.swing.Timer(2000, e -> tick());
      timer.setRepeats(true);
      timer.start();
    }
  }
  public static void stop() { if (timer != null) { timer.stop(); timer = null; } if (current != null) save(current); }

  /** Every two seconds: a new arrangement swaps layouts; otherwise the layout now is kept for this one. */
  static void tick() { seen(signature()); }
  /** The screens are {@code s} now: the same as before keeps the layout; new screens put back theirs. */
  static void seen(String s) {
    if (s.equals(current)) { save(current); return; }
    current = s;
    // the layout as it was is already kept (the last tick); the OS may have moved windows since the screens changed
    if (!restore(s) && firstTime != null) try { firstTime.accept(s); } catch (RuntimeException ignored) { }
    if (onSwitch != null) try { onSwitch.accept(s); } catch (RuntimeException ignored) { }
  }

  /** The screens now, by size, largest first: "2560x1440+1440x900". "headless" without a display. */
  public static String signature() {
    try {
      if (GraphicsEnvironment.isHeadless()) return "headless";
      List<String> l = new ArrayList<>();
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle b = d.getDefaultConfiguration().getBounds();
        l.add(b.width + "x" + b.height);
      }
      l.sort(Comparator.comparingInt((String x) -> -area(x)).thenComparing(x -> x));
      return l.isEmpty() ? "none" : String.join("+", l);
    } catch (HeadlessException | Error e) { return "headless"; }
  }
  static int area(String wh) { try { String[] p = wh.split("x"); return Integer.parseInt(p[0]) * Integer.parseInt(p[1]); } catch (RuntimeException e) { return 0; } }

  /** Laptop or desktop, as the screens now look: one screen no wider than 1680 points is a laptop. For the Quick setup's
   *  first answer. */
  public static boolean looksLikeLaptop() { return looksLikeLaptop(signature()); }
  public static boolean looksLikeLaptop(String sig) {
    if (sig == null || sig.equals("headless") || sig.equals("none")) return true;
    if (sig.contains("+")) return false;
    try { return Integer.parseInt(sig.split("x")[0]) <= 1680; } catch (RuntimeException e) { return true; }
  }

  static Preferences node(String sig) { return Preferences.userRoot().node(prefsNode).node(clean(sig)); }
  static String clean(String sig) { String s = sig.replaceAll("[^0-9x+a-z]", ""); return s.length() > 70 ? s.substring(0, 70) : s; }
  /** Has a layout been kept for this arrangement? */
  public static boolean known(String sig) {
    try { return Preferences.userRoot().node(prefsNode).nodeExists(clean(sig)) && node(sig).get("seen", null) != null; } catch (Exception e) { return false; }
  }
  /** The layout now, kept for this arrangement (only the values that changed are written). */
  public static synchronized void save(String sig) {
    if (sig == null) return;
    Preferences n = node(sig);
    for (Part p : parts) {
      String v; try { v = p.get(); } catch (RuntimeException e) { continue; }
      if (v != null && !v.equals(n.get(p.key(), null))) n.put(p.key(), v);
    }
    if (n.get("seen", null) == null) n.put("seen", "1");
  }
  /** Puts back the layout kept for this arrangement; false when there is none. */
  public static synchronized boolean restore(String sig) {
    if (!known(sig)) return false;
    Preferences n = node(sig);
    for (Part p : parts) {
      String v = n.get(p.key(), null);
      if (v == null) continue;
      try { String now = p.get(); if (!v.equals(now)) p.set(v); } catch (RuntimeException ignored) { }
    }
    return true;
  }
  /** Forgets every kept layout (Restore default settings). */
  public static void forget() {
    try { Preferences.userRoot().node(prefsNode).removeNode(); } catch (Exception ignored) { }
  }

  // ------------------------------------------------------------------------------------------------ parts core supplies

  /** Where the chat sits and its sizes ({@link ChatPlace}). */
  public static Part chat() {
    return part("chat", ChatPlace::layoutState, ChatPlace::restoreLayout);
  }
  /** A window's bounds and whether it is maximised ("x,y,w,h,state"); put back only where it is on a screen now. */
  public static Part window(String key, java.util.function.Supplier<Window> w) {
    return part(key, () -> {
      Window x = w.get(); if (x == null || !x.isShowing()) return null;
      Rectangle r = x.getBounds(); int st = x instanceof Frame ? ((Frame) x).getExtendedState() : 0;
      if ((st & Frame.MAXIMIZED_BOTH) != 0 && x instanceof Frame) return "max," + r.x + "," + r.y + "," + r.width + "," + r.height;
      return r.x + "," + r.y + "," + r.width + "," + r.height;
    }, v -> {
      Window x = w.get(); if (x == null) return;
      boolean max = v.startsWith("max,"); String[] p = (max ? v.substring(4) : v).split(",");
      Rectangle r = new Rectangle(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
      if (!ChatPlace.onScreen(r)) return;
      if (x instanceof Frame && (((Frame) x).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 && !max) ((Frame) x).setExtendedState(Frame.NORMAL);
      x.setBounds(r);
      if (max && x instanceof Frame) ((Frame) x).setExtendedState(Frame.MAXIMIZED_BOTH);
    });
  }
  /** A part from a getter and a setter. */
  public static Part part(String key, java.util.function.Supplier<String> get, Consumer<String> set) {
    return new Part() {
      public String key() { return key; }
      public String get() { return get.get(); }
      public void set(String v) { set.accept(v); }
    };
  }
}
