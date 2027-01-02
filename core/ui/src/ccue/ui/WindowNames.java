package ccue.ui;

import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;
import java.beans.PropertyChangeListener;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * One short game id at the end of every window of ours (Mark, 2 Jan 2027: "Any window should probably be ... suffixed
 * with the game id - e.g. "Chat" may well not be a unique window name, but on the other hand the other window name is
 * uneccessarily long"). A window's name is its own word first, then " · " and the id: "Chat · CCM WOTR01 b0fa9e" while a
 * battle is open, "Chat · CCM" when none is. The game says its short name and, while a battle is open, that battle's
 * code and id ({@link #setGame}); the windows keep their own words and call {@link #tag} once.
 *
 * Tagged windows stay named whoever sets their title later (a chat counting new lines, a hand changing side): the
 * title is watched and the id put back. The main window is Vassal's: Vassal writes its title itself and never reads it
 * back (VASSAL 3.8.1 GameModule.updateTitleBar only calls setTitle), so {@link #tagMain} may replace it while a battle
 * is open ("First Battle of St Albans · CCM WOTR01 b0fa9e") and hands it back to Vassal's own words when none is.
 *
 * The Window menu shows {@link #menuName}: the name cut at the end with an ellipsis, never in the middle, so the part
 * that tells windows apart always shows.
 */
public final class WindowNames {
  private WindowNames() {}

  /** Between a window's own word and the game id. */
  public static final String SEP = " \u00b7 ";
  /** The longest name the Window menu shows before cutting it. */
  public static final int MENU_MAX = 50;

  private static volatile String game = "";
  private static volatile String fullTitle = "";
  private static volatile Supplier<String> mainNote = () -> null;
  private static final java.util.Set<Window> leave = java.util.Collections.newSetFromMap(new WeakHashMap<>());
  private static boolean installed;
  private static volatile Supplier<String> battle = () -> null;
  private static volatile Supplier<String> mainName = () -> null;
  private static final Map<Window, String> own = new WeakHashMap<>();
  private static final Map<Window, String> vassals = new WeakHashMap<>();
  private static Window main;
  private static boolean setting;

  /** The game's short name ("CCM") and, while a battle is open, its code and id ("WOTR01 b0fa9e", else null). */
  public static void setGame(String shortName, Supplier<String> battleId) { setGame(shortName, null, battleId); }

  /**
   * As {@link #setGame(String, Supplier)}, with the module's full title ("Commands & Colors: Medieval UE"): a window
   * title that starts with it loses it, so "Commands & Colors: Medieval UE guide" is "Guide · CCM".
   */
  public static void setGame(String shortName, String moduleTitle, Supplier<String> battleId) {
    fullTitle = moduleTitle == null ? "" : moduleTitle.trim();
    game = shortName == null ? "" : shortName.trim();
    battle = battleId == null ? () -> null : battleId;
    refresh();
  }

  /** "CCM WOTR01 b0fa9e", or "CCM" with no battle open, or "" before the game says its name. */
  public static String id() {
    String b = null;
    try { b = battle.get(); } catch (RuntimeException e) { b = null; }
    b = b == null ? "" : b.trim();
    return b.isEmpty() ? game : game.isEmpty() ? b : game + " " + b;
  }

  /** The window's own word with the id after it. Safe to call on a name that already carries an id. */
  public static String name(String own) {
    String base = base(own);
    String id = id();
    return id.isEmpty() ? base : base.isEmpty() ? id : base + SEP + id;
  }

  /** A title without the id this module put after it. */
  public static String base(String title) {
    if (title == null) return "";
    title = dropModuleTitle(title);
    String g = game;
    if (!g.isEmpty()) {
      int at = title.lastIndexOf(SEP + g);
      if (at >= 0 && (at + SEP.length() + g.length() == title.length() || title.charAt(at + SEP.length() + g.length()) == ' '))
        return title.substring(0, at);
    }
    return title;
  }

  /** The title without the module's full title in front ("Commands & Colors: Medieval UE - Battle log" is "Battle log"). */
  static String dropModuleTitle(String title) {
    String f = fullTitle;
    if (f.isEmpty() || !title.regionMatches(true, 0, f, 0, f.length())) return title;
    String rest = title.substring(f.length()).replaceFirst("^(\\s*(\\d+(\\.\\d+)*)?\\s*[-:\u00b7\u2013\u2014|]?\\s*)", "").trim();
    if (rest.isEmpty()) return title;
    return Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
  }

  /**
   * Names every window this module opens from now on (each titled window, when it first shows), except the main window
   * ({@link #tagMain}) and those passed to {@link #leaveAlone}. Vassal runs one module per program, so every window here
   * is this module's or Vassal's for it; Vassal never reads a window's title back.
   */
  public static synchronized void install() {
    if (installed) return;
    installed = true;
    try {
      java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
        if (e.getID() != java.awt.event.WindowEvent.WINDOW_OPENED) return;
        Object src = e.getSource();
        if (src instanceof Window) { Window w = (Window) src; if (shouldTag(w)) tag(w); }
      }, java.awt.AWTEvent.WINDOW_EVENT_MASK);
    } catch (SecurityException | java.awt.HeadlessException ignored) { }
  }

  /** Whether {@link #install} names w: titled, not the main window, not left alone. */
  static synchronized boolean shouldTag(Window w) {
    if (w == null || w == main || leave.contains(w)) return false;
    String t = title(w);
    return t != null && !t.trim().isEmpty();
  }

  /** A window that keeps its own title (the 12 Days window). */
  public static synchronized void leaveAlone(Window w) {
    if (w == null) return;
    leave.add(w);
    String b = own.remove(w);
    if (b != null) { w.removePropertyChangeListener("title", retitle); set(w, b); }
  }

  /**
   * A few words after the main window's name while a battle is open, or null for none: the game passes " · not logging"
   * words when Vassal is not logging the game (the information Vassal's own title gave).
   */
  public static void setMainNote(Supplier<String> note) { mainNote = note == null ? () -> null : note; refresh(); }

  /** What the Window menu shows: the name, cut at the end with "…" when longer than {@code max}. */
  public static String menuName(String title, int max) {
    if (title == null) return "";
    String t = title.trim();
    if (t.length() <= max || max < 2) return t;
    String cut = t.substring(0, max - 1);
    if (Character.isLowSurrogate(cut.charAt(cut.length() - 1))) cut = cut.substring(0, cut.length() - 1);
    return cut.replaceAll("[\\s\\u00b7]+$", "") + "\u2026";
  }
  public static String menuName(String title) { return menuName(title, MENU_MAX); }

  /** Names w now and keeps it named when its title changes. */
  public static synchronized void tag(Window w) {
    if (w == null || own.containsKey(w)) { apply(w); return; }
    own.put(w, base(title(w)));
    w.addPropertyChangeListener("title", retitle);
    apply(w);
  }

  /**
   * The main window: while a battle is open its title is {@code battleName}'s answer with the id ("First Battle of St
   * Albans · CCM WOTR01 b0fa9e"); with none open, Vassal's own title. Vassal may set its title at any time; it is
   * replaced again at once while a battle is open.
   */
  public static synchronized void tagMain(Window w, Supplier<String> battleName) {
    if (w == null) return;
    mainName = battleName == null ? () -> null : battleName;
    if (main != w) { main = w; vassals.put(w, title(w)); w.addPropertyChangeListener("title", retitle); }
    applyMain();
  }

  /** Names every tagged window again (a battle opened or closed). */
  public static synchronized void refresh() {
    for (Window w : own.keySet().toArray(new Window[0])) apply(w);
    applyMain();
  }

  private static final PropertyChangeListener retitle = e -> {
    if (setting) return;
    Object src = e.getSource();
    if (!(src instanceof Window)) return;
    Window w = (Window) src;
    synchronized (WindowNames.class) {
      String t = e.getNewValue() == null ? "" : e.getNewValue().toString();
      if (w == main) { vassals.put(w, t); applyMain(); return; }
      own.put(w, base(t));
      apply(w);
    }
  };

  private static void apply(Window w) {
    if (w == null) return;
    String base = own.get(w);
    if (base == null) return;
    set(w, name(base));
  }

  private static void applyMain() {
    Window w = main;
    if (w == null) return;
    String b = null;
    try { b = mainName.get(); } catch (RuntimeException e) { b = null; }
    String battleId = null;
    try { battleId = battle.get(); } catch (RuntimeException e) { battleId = null; }
    boolean open = b != null && !b.trim().isEmpty() && battleId != null && !battleId.trim().isEmpty();
    String v = vassals.get(w);
    String note = null;
    try { note = mainNote.get(); } catch (RuntimeException e) { note = null; }
    String named = open ? name(b.trim()) + (note == null || note.trim().isEmpty() ? "" : SEP + note.trim()) : null;
    set(w, open ? named : v == null ? title(w) : v);
  }

  private static void set(Window w, String t) {
    if (t == null || t.equals(title(w))) return;
    setting = true;
    try {
      if (w instanceof Frame) ((Frame) w).setTitle(t);
      else if (w instanceof Dialog) ((Dialog) w).setTitle(t);
    } finally { setting = false; }
  }

  static String title(Window w) {
    if (w instanceof Frame) return ((Frame) w).getTitle();
    if (w instanceof Dialog) return ((Dialog) w).getTitle();
    return null;
  }

  /** For tests: forget every window and the game. */
  static synchronized void reset() {
    for (Window w : own.keySet()) w.removePropertyChangeListener("title", retitle);
    if (main != null) main.removePropertyChangeListener("title", retitle);
    own.clear(); vassals.clear(); leave.clear(); main = null; game = ""; fullTitle = ""; battle = () -> null; mainName = () -> null; mainNote = () -> null;
  }
}
