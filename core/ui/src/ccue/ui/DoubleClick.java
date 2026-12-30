package ccue.ui;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Double-click on a piece: end this phase and act with that piece in the next (standards "Clicks", "Double-click time",
 * "Ordering ends by itself"; Napoleonics' BoardCanvas.skipToNextPhase, CCN 0.1.84 to 0.1.150; Mark, 30 Dec 2026, from
 * Ancients: "double click to move to next phase is not working in CCA. Again, should be core"). The game says which
 * actions end the phase (while ordering: order this unit if it is not, then Done ordering; while moving: Finish
 * movement; in the side's own card window: Pass) and gives a copy of the game to try them on; this decides.
 * <ul>
 * <li>Setting "Off" ({@code NONE}): never.</li>
 * <li>Ending the ordering always goes ahead, however many orders are left (Mark, 15 Nov 2026): it is what the
 *     Done button does, even where a card is then drawn.</li>
 * <li>Otherwise the piece must be able to act in the next phase (be offered there); if not, nothing happens.</li>
 * <li>If the skip would roll dice or draw a card: with "Next phase (if undoable)" ({@code UNDOABLE}) nothing happens;
 *     with "Next phase (asks first if final)" ({@code ALWAYS}) the player is asked first (Mark, 19 Dec 2026).</li>
 * </ul>
 * A second click more than {@link #MS} after the first is a click of its own, whatever the system's setting
 * ({@link #isDouble}); a double-click's second click never repeats or undoes what its first did.
 */
public final class DoubleClick {
  private DoubleClick() { }

  /** The longest gap between two clicks that still makes a double-click (Napoleonics 0.1.140). */
  public static final int MS = 400;

  /** A double-click: the event's count says so and the second click came within {@link #MS} of the first. */
  public static boolean isDouble(int clickCount, long sinceFirstMs) { return clickCount >= 2 && sinceFirstMs <= MS; }

  /** A copy of the game to try the skip on. */
  public interface Trial<A> {
    /** Apply an action to the copy (throws if the rules refuse it). */
    void apply(A a);
    /** Did the last action applied roll dice or draw/reveal a card? */
    boolean lastRevealed();
  }

  /** What to do. */
  public enum Verdict {
    /** Not a double-click this applies to: the click goes on as a click. */
    PASS,
    /** Taken as the double-click, and nothing is done (the piece could not act next, or the skip is not undoable). */
    NOTHING,
    /** Apply the skip, then give the piece its single click in the new phase. */
    GO,
    /** Ask first ("End this phase? What comes next cannot be taken back."); on OK as GO, else NOTHING. */
    ASK
  }

  /**
   * @param mode       the setting: "NONE", "UNDOABLE" or "ALWAYS"
   * @param skip       the actions that end the phase, in order (empty: PASS)
   * @param endOrders  the skip ends the ordering (always goes ahead)
   * @param copy       a fresh copy of the game, or null when none can be made (PASS)
   * @param actsNext   on the copy after the skip: can the side act there at all (any piece to order, move or battle with)?
   *                   Not only the double-clicked piece (Mark, 30 Dec 2026, on Ancients: a double-click on a unit that had
   *                   just moved and had no target did nothing; he chose "End movement anyway"). The piece still gets its
   *                   single click in the new phase, which does nothing when it cannot act there.
   */
  public static <A, T extends Trial<A>> Verdict judge(String mode, List<A> skip, boolean endOrders, Supplier<T> copy, Predicate<T> actsNext) {
    if (mode == null || "NONE".equals(mode) || skip == null || skip.isEmpty()) return Verdict.PASS;
    T t;
    try { t = copy.get(); } catch (RuntimeException ex) { return Verdict.PASS; }
    if (t == null) return Verdict.PASS;
    boolean irrevocable = false;
    try {
      for (A a : skip) {
        t.apply(a);
        if (!endOrders && t.lastRevealed()) { if ("UNDOABLE".equals(mode)) return Verdict.NOTHING; irrevocable = true; }
      }
    } catch (RuntimeException ex) { return Verdict.PASS; }
    if (!endOrders && !actsNext.test(t)) return Verdict.NOTHING;
    return irrevocable ? Verdict.ASK : Verdict.GO;
  }
}
