package ccue.ui;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import javax.swing.JButton;

/**
 * Back and Reset in the prompt strip (standards "Back and Reset"; Mark, 1 Dec 2026, as changed 3 Dec 2026: "Back should
 * go back one action. Reset goes back to the last checkpoint or start of current / previous (if just transitioned)
 * phase"; and 30 Dec 2026, on Ancients' "Un-order <unit>" buttons: "the unorder buttons are not helpful. Look for the
 * Back / Reset button approach used by CCN. Make it core", then on the picture "back-reset. approved.").
 * Napoleonics' strip buttons (CCN 0.1.312, GamePanel.backAndReset) with Ancients' game-neutral PhaseReset logic.
 * Reset then ◀ Back, beside the way on, while ordering, moving, battling or choosing a card; a button that can do
 * nothing stays greyed and its hover says why. Back takes back the last step; Reset this phase's steps, or the previous
 * phase's when nothing has been done in this one yet. Never past a step that rolled dice, drew cards or was a Manual
 * correction, nor past what the game's Undo refuses (the other side's answer online or against the computer).
 * The "Un-order <unit>" buttons go: a second click on a unit still takes its order back, and Back the last step.
 */
public final class BackReset {
  private BackReset() { }

  /** The game, as Back and Reset need it. Step indexes count the game's record (0 = the start, never taken back). */
  public interface Host {
    /** Steps in the record. */
    int size();
    /** Step i's phase key: anything equal for steps of the same turn and phase (e.g. "12:MOVE"). */
    Object stepKey(int i);
    /** The phase key now. */
    Object nowKey();
    /** Did step i roll dice or draw/reveal cards? */
    boolean revealed(int i);
    /** Was step i a Manual correction (never taken back)? */
    default boolean fixed(int i) { return false; }
    /** The shortest record the game's Undo allows (online: not past the other side's answer). */
    default int undoFloor() { return 1; }
    boolean canUndo();
    /** Undo one step (the game's own Undo). */
    void undo();
    /** Why Undo can't be used now, in the player's words, or null. */
    default String undoWhyNot() { return null; }
    /** A move shown on the battlefield but not yet sent: Back takes that back first. Its hover, or null for none. */
    default String tentative() { return null; }
    default void undoTentative() { }
    /** Nothing taken yet that Back or Reset could take back (the hover says "Nothing to take back yet."): by default only
     *  the start; Napoleonics also counts the set-up steps before the first turn. */
    default boolean nothingYet() { return size() <= 1; }
  }

  // ------------------------------------------------------------------ the rules (pure)

  /** Where the phase now running began: the first of the trailing steps whose key is {@code now} ({@code size} when none). */
  public static int phaseStart(int size, IntFunction<Object> key, Object now) {
    int i = size;
    while (i > 1 && Objects.equals(key.apply(i - 1), now)) i--;
    return i;
  }

  /** Where Reset goes: the current phase's start, or the previous phase's when nothing has been done in this one yet;
   *  never below {@code floor}. Equal to {@code size} when there is nothing to take back. */
  public static int target(int size, IntFunction<Object> key, Object now, int floor) {
    int start = phaseStart(size, key, now);
    if (start >= size && size > 1) {
      Object k = key.apply(size - 1);
      int i = size - 1;
      while (i > 1 && Objects.equals(key.apply(i - 1), k)) i--;
      start = i;
    }
    return Math.min(size, Math.max(start, floor));
  }

  /** Was Reset's target the previous phase (nothing done in this one yet)? */
  public static boolean previous(int size, IntFunction<Object> key, Object now) { return phaseStart(size, key, now) >= size; }

  /** The shortest record Back and Reset may go to: never past the last step that revealed something or was a correction,
   *  nor below {@code undoFloor} (step 0, the start, always stays). */
  public static int floor(int size, IntPredicate revealed, IntPredicate fixed, int undoFloor) {
    int f = 1;
    for (int i = size - 1; i >= 1; i--) if (revealed.test(i) || (fixed != null && fixed.test(i))) { f = i + 1; break; }
    return Math.max(Math.max(1, undoFloor), f);
  }

  /** Undo, step by step, until the record has {@code target} steps; stops as soon as Undo refuses or a step does not go. */
  public static void undoTo(int target, IntSupplier size, BooleanSupplier canUndo, Runnable undo) {
    for (int guard = 0; guard < 500 && size.getAsInt() > target && canUndo.getAsBoolean(); guard++) {
      int before = size.getAsInt();
      undo.run();
      if (size.getAsInt() >= before) break;
    }
  }

  public static int floor(Host h) { return floor(h.size(), h::revealed, h::fixed, h.undoFloor()); }
  public static int resetTarget(Host h) { return target(h.size(), h::stepKey, h.nowKey(), floor(h)); }
  public static boolean canReset(Host h) { return resetTarget(h) < h.size() && h.canUndo(); }
  public static boolean canBack(Host h) { int n = h.size(); return h.tentative() != null || (n - 1 >= floor(h) && n > 1 && h.canUndo()); }
  /** Reset pressed. */
  public static void reset(Host h) { undoTo(resetTarget(h), h::size, h::canUndo, h::undo); }
  /** Back pressed. */
  public static void back(Host h) { if (h.tentative() != null) { h.undoTentative(); return; } undoTo(h.size() - 1, h::size, h::canUndo, h::undo); }

  // ------------------------------------------------------------------ the strip's buttons

  /**
   * Adds Reset then ◀ Back to the prompt strip through the game's own button maker ({@code button.apply(label, action)},
   * a Decline-role button, placed before the way on), each greyed with its reason when it can do nothing. Call it while
   * the player orders, moves, battles or chooses a card, not while a card waits for its target (its Cancel is the one
   * button then). {@code after} runs once a press has undone what it can (the game's refresh). Returns {reset, back}.
   */
  public static JButton[] add(Host h, Strings words, BiFunction<String, Runnable, JButton> button, Runnable after) {
    int n = h.size(), fl = floor(h), rt = target(n, h::stepKey, h.nowKey(), fl);
    String why = h.undoWhyNot();
    boolean resetOn = rt < n && h.canUndo();
    boolean prev = previous(n, h::stepKey, h.nowKey());
    JButton rb = button.apply(t(words, "ui.panel.resetPhase"), () -> { reset(h); if (after != null) after.run(); });
    String rtip = resetOn ? t(words, prev ? "ui.panel.resetPrevTip" : rt > phaseStart(n, h::stepKey, h.nowKey()) ? "ui.panel.resetPhasePartTip" : "ui.panel.resetPhaseTip")
        : h.nothingYet() ? t(words, "ui.panel.resetPhaseNone") : why != null && !why.isEmpty() ? why : t(words, "ui.panel.backLimit");
    FrontDoor.available(rb, resetOn, Tip.wrap(rtip)); rb.setToolTipText(Tip.wrap(rtip));
    String tent = h.tentative();
    boolean backOn = canBack(h);
    JButton bb = button.apply(t(words, "ui.panel.backPhase"), () -> { back(h); if (after != null) after.run(); });
    String btip = tent != null ? tent : backOn ? t(words, "ui.panel.backPhaseTip") : h.nothingYet() ? t(words, "ui.panel.resetPhaseNone") : why != null && !why.isEmpty() ? why : t(words, "ui.panel.backLimit");
    FrontDoor.available(bb, backOn, Tip.wrap(btip)); bb.setToolTipText(Tip.wrap(btip));
    return new JButton[] { rb, bb };
  }

  /** English for every key (Napoleonics' words, CCN 0.1.312). */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.panel.backPhase", "\u25c0 Back" },
      { "ui.panel.backPhaseTip", "Take back your last step." },
      { "ui.panel.resetPhase", "Reset" },
      { "ui.panel.resetPhaseTip", "Take back every step of this phase: it starts again." },
      { "ui.panel.resetPhasePartTip", "Take back this phase's steps as far as allowed: dice were rolled, a card drawn or the other side answered since it began." },
      { "ui.panel.resetPhaseNone", "Nothing to take back yet." },
      { "ui.panel.resetPrevTip", "Nothing done in this phase yet: take back the previous phase's steps, as far as allowed, so it starts again." },
      { "ui.panel.backLimit", "Can't go back: dice were rolled, a card drawn or the other side answered since then." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  static String t(Strings game, String key, Object... args) {
    String v = null;
    if (game != null) try { v = game.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key)) return v;
    String en = EN.get(key);
    return en == null ? key : MessageFormat.format(en.replace("'", "''"), args);
  }
}
