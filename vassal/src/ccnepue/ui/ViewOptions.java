package ccnepue.ui;

import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCA Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    QUICK_START(true),
    FIGURES(false),
    STRENGTH(true),
    ORDER_HINTS(true),
    DICE_PREVIEW(true),
    COMBAT_WINDOW(true),
    DICE_ON_BOARD(true),
    RING_DICE(false),
    ARROWS(true),
    MOVE_ANIM(true),
    SOLO_SHOW_HANDS(false),
    SOLO_RANDOM_FIRST_STRIKE(false),
    LEADER_NAMES(true),
    AUTO_LOG(true),
    TEST_REPORTS(true),
    PLACE_LABELS(true),
    TOOLTIPS(true),
    CARD_ZOOM(true),
    SOUND(true),
    ANIMATION(true),
    WHEEL_ZOOM(true),
    ACCESSIBLE_TEXT(HighContrast.on());
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() { return I18n.t("ui.opt." + name()); }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  public static boolean on(Opt o) { return vals.getOrDefault(o, o.def); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (on(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }
  public static void setSaver(BiConsumer<Opt, Boolean> s) { saver = s; }
  /** Hover delay before the enlarged piece and details appear (ms); the host may set it (VASSAL: its stack-viewer delay setting). */
  private static int hoverDelay = 450;
  public static int hoverDelay() { return hoverDelay; }
  public static void setHoverDelay(int ms) { hoverDelay = Math.max(0, Math.min(5000, ms)); }
  /** Double-click on a piece: NONE (no effect), ALWAYS (skip to the next phase) or UNDOABLE (skip only when the skip can
   *  be undone, i.e. nothing hidden is revealed: no dice, no cards drawn). */
  public static final String[] DOUBLE_CLICK_MODES = { "NONE", "ALWAYS", "UNDOABLE" };
  private static String doubleClick = "UNDOABLE";
  private static java.util.function.Consumer<String> dcSaver;
  public static String doubleClick() { return doubleClick; }
  public static void setDoubleClick(String m, boolean save) { doubleClick = m; if (save && dcSaver != null) dcSaver.accept(m); }
  public static void setDoubleClickSaver(java.util.function.Consumer<String> s) { dcSaver = s; }
  public static void addListener(Runnable r) { listeners.add(r); }
  /** Where the hand goes (a display choice, kept on this computer): AUTO (Epic: a band across the top; otherwise the
   *  column down the left), BAND or COLUMN. A hand window is opened from the same menu. */
  public static final String[] HAND_LAYOUTS = { "AUTO", "BAND", "COLUMN" };
  public static String handLayout() { try { return java.util.prefs.Preferences.userRoot().node("ccnepue/hand").get("layout", "AUTO"); } catch (RuntimeException e) { return "AUTO"; } }
  public static void setHandLayout(String m) { try { java.util.prefs.Preferences.userRoot().node("ccnepue/hand").put("layout", m); } catch (RuntimeException e) { } }

  /** Accessibility defaults follow the operating system's high-contrast setting. */
  static final class HighContrast {
    static boolean on() {
      try { return Boolean.TRUE.equals(java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("win.highContrast.on")); } catch (Throwable t) { return false; }
    }
  }
}
