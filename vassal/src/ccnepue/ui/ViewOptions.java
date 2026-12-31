package ccnepue.ui;

import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCA Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    QUICK_START(true),
    FIGURES(false),
    /** The tilted 3D battlefield (core TiltView, as CCA UE): seen from the player's chair, the ships standing up. */
    TILT(false),
    STRENGTH(true),
    /** One block per ship: its strength as block icons up the block's side, else a number on its face (core standard
     *  "Strength on a single block", v0.137.0). */
    STRENGTH_ICONS(false),
    ORDER_HINTS(true),
    DICE_PREVIEW(true),
    /** Click to Roll (core RollPreview v0.82.0, as CCA): before an attack is sent, the dice and the symbols that hit. */
    CLICK_TO_ROLL(false),
    /** Movement signs (core MoveSigns, as CCA): Stop and No Battle on the hexes a picked ship may reach. */
    MOVE_SIGNS(true),
    /** Choices beside the unit (core ChoiceBubble, v0.140.0, as CCN UE): a ship's answers (stand or evade, flags, momentum
     *  advance, bonus attack) in a bubble beside it instead of the question strip; off by default. */
    CHOICE_BUBBLE(false),
    /** Clicks move on to the next step (core PlayFlow, v0.143.0; standard, as CCN): with every order given a click on an
     *  ordered ship starts movement with it; in movement a click on an enemy ship one of yours can battle ends movement
     *  and battles it. On by default. */
    CLICK_THROUGH(true),
    COMBAT_WINDOW(true),
    DICE_ON_BOARD(true),
    RING_DICE(false),
    /** The battle close-up (core CloseUpCamera, as CCN UE): each attack zoomed in on, then back to the player's view. Off by default; always in films. */
    BATTLE_CLOSEUP(false),
    /** Victory Banners along the board's edge (core EdgeBanners, as CCN UE), each ship's strength in a badge (sub-option). */
    EDGE_BANNERS(false),
    EDGE_BANNER_STRENGTH(true),
    ARROWS(true),
    MOVE_ANIM(true),
    SOLO_SHOW_HANDS(false),
    /** Pass and play (core HandOver, as CCA UE): two people, both sides, one computer. Off: solo as before. */
    PASS_AND_PLAY(false),
    SOLO_RANDOM_FIRST_STRIKE(false),
    /** Leader names on core's cream plate above the admiral (core v0.199.0 LeaderName): off by default, a new setting
     *  name so the new default reaches everyone (Mark 30 Dec 2026). */
    LEADER_PLATES(false),
    AUTO_LOG(true),
    TEST_REPORTS(true),
    /** The other players' pointer flashes shown while a log is stepped through (core Pointer, as CCA UE): live games' off, email games' on. */
    LOG_POINTERS(false),
    LOG_POINTERS_EMAIL(true),
    PLACE_LABELS(true),
    TOOLTIPS(true),
    SOUND(true),
    ANIMATION(true),
    WHEEL_ZOOM(true),
    ACCESSIBLE_TEXT(HighContrast.on()),
    /** The Match tie-breaks (core GameOver), in their order; in the module's settings and the Match window, not the Display menu. */
    // Mark, 30 Dec 2026: total banners over both games, then blocks lost, are the accepted defaults; the others offered, off, under review
    // named MATCH_BY_ since 30 Dec 2026 (MATCH_TB_ before): Vassal saves every setting at its first save, so new defaults need a new name
    MATCH_BY_BLOCKS(ccue.results.MatchScore.Tie.BLOCKS.standard()),
    MATCH_BY_LUCK(ccue.results.MatchScore.Tie.LUCK.standard()),
    MATCH_BY_OBJECTIVES(ccue.results.MatchScore.Tie.OBJECTIVES.standard()),
    MATCH_BY_LEADERS(ccue.results.MatchScore.Tie.LEADERS.standard());
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() {   // a tie-break says that it is one: "Match tie-break 1. Blocks lost: fewer wins" (core)
      return setupOnly(this) ? ccue.ui.GameOver.tieLabel(I18n::t, ccue.results.MatchScore.Tie.valueOf(name().substring("MATCH_BY_".length())), false) : I18n.t("ui.opt." + name());
    }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  /** The player's own choice, light graphics aside. */
  public static boolean raw(Opt o) { return vals.getOrDefault(o, o.def); }
  /** Is the option in effect now: the player's choice, unless light graphics has it off ({@link #heavyOff}). */
  public static boolean on(Opt o) { return !heavyOff(o) && raw(o); }

  // ---- light graphics on slow computers (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers", as CCA)
  /** The heavy options: off and greyed while this computer is judged too slow, or Settings › Graphics is Light; the
   *  player's saved choice is kept. Never in a film, which is drawn off the screen at its own pace. */
  public static final Set<Opt> HEAVY = EnumSet.of(Opt.TILT, Opt.FIGURES, Opt.DICE_ON_BOARD, Opt.MOVE_ANIM, Opt.ANIMATION, Opt.BATTLE_CLOSEUP);
  public static boolean heavyOff(Opt o) { return HEAVY.contains(o) && ccue.ui.GraphicsPower.light() && !ccue.show.Clock.filming(); }
  public static String lightTip() { return I18n.t(ccue.ui.GraphicsPower.mode() == ccue.ui.GraphicsPower.Mode.LIGHT ? "ui.light.tipSet" : "ui.light.tipSlow"); }
  public static void lightChanged() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }
  /** Sub-options under their parent, marked and greyed while it is off (core standard of 14 Dec 2026, as CCA). */
  public static final Map<Opt, Opt> PARENT = new EnumMap<>(Opt.class);
  static { PARENT.put(Opt.DICE_ON_BOARD, Opt.COMBAT_WINDOW); PARENT.put(Opt.RING_DICE, Opt.COMBAT_WINDOW); PARENT.put(Opt.EDGE_BANNER_STRENGTH, Opt.EDGE_BANNERS); PARENT.put(Opt.STRENGTH_ICONS, Opt.STRENGTH); }
  /** Kept in the module's settings only (the Match tie-breaks), not on the Display menu. */
  public static boolean setupOnly(Opt o) { return o.name().startsWith("MATCH_BY_"); }
  public static boolean parentOn(Opt o) { Opt p = PARENT.get(o); return p == null || on(p); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (raw(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }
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
  // ---- Piece display options (core PieceLook, standard "Piece display options", v0.130.0): what Neptune's art allows.
  // Blocks (the ship stickers on blocks) and Labels (one counter per ship, its type's letters and strength, as the classic
  // counters), and Counters: one block per ship, its strength a number on the face or block icons up the side (core
  // standard "Strength on a single block", v0.137.0). No Figures (Neptune has no figure art).
  public static final ccue.ui.PieceLook.Style[] PIECE_STYLES = { ccue.ui.PieceLook.Style.BLOCKS, ccue.ui.PieceLook.Style.COUNTERS, ccue.ui.PieceLook.Style.LABELS };
  /** The Pieces list as shown (core v0.210.0 "Pieces choices"): One block twice, with a number and with strength icons. */
  public static final ccue.ui.PieceLook.Style[] PIECE_CHOICES = { ccue.ui.PieceLook.Style.BLOCKS, ccue.ui.PieceLook.Style.COUNTERS, ccue.ui.PieceLook.Style.COUNTERS, ccue.ui.PieceLook.Style.LABELS };
  public static final String[] PIECE_KEYS = { "BLOCKS", "COUNTERS", "COUNTERS_ICONS", "LABELS" };
  private static ccue.ui.PieceLook.Style pieces = ccue.ui.PieceLook.Style.BLOCKS;
  private static ccue.ui.PieceLook.Hover hover = ccue.ui.PieceLook.Hover.SUMMARY;   // Unit details: With Shift key (core v0.208.0)
  private static java.util.function.Consumer<Object> lookSaver;
  public static ccue.ui.PieceLook.Style pieces() { return pieces; }
  /** Hover over pieces: none while the hover tick (Quick setup's clean board) is off. */
  public static ccue.ui.PieceLook.Hover hover() { return raw(Opt.TOOLTIPS) ? hover : ccue.ui.PieceLook.Hover.NONE; }
  public static void setPieces(ccue.ui.PieceLook.Style s, boolean save) { pieces = s; for (Runnable r : new ArrayList<>(listeners)) r.run(); if (save && lookSaver != null) lookSaver.accept(s); }
  public static void setHover(ccue.ui.PieceLook.Hover h, boolean save) {
    if (h != ccue.ui.PieceLook.Hover.NONE) hover = h;
    if (raw(Opt.TOOLTIPS) != (h != ccue.ui.PieceLook.Hover.NONE)) { if (save) set(Opt.TOOLTIPS, h != ccue.ui.PieceLook.Hover.NONE); else setQuiet(Opt.TOOLTIPS, h != ccue.ui.PieceLook.Hover.NONE); }
    if (save && lookSaver != null) lookSaver.accept(h);
  }
  public static void setLookSaver(java.util.function.Consumer<Object> s) { lookSaver = s; }
  /** Shown as one of the choices above, not as a tick of its own (no figure art; hover is Hover over pieces). */
  public static boolean asChoice(Opt o) { return o == Opt.FIGURES || o == Opt.TOOLTIPS || o == Opt.STRENGTH_ICONS; }   // strength icons: a Pieces entry (core v0.210.0)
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
