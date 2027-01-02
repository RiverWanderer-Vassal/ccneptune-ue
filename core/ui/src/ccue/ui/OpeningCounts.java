package ccue.ui;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Before a battle starts, the side bars show each side's opening counts (Command cards, Tactician or other cards, counters
 * such as Battalion Mass) by their icons, as the battle will begin; the Command size stays shown throughout (Mark,
 * 2 Jan 2027, 08:29: "same principle of using the card/tokens icons to show starting counts and for Command to keep
 * displaying the COmmand size apply to all C&amp;C Modules - ie make this core"; Napoleonics #223). The game supplies the
 * opening deal made on a copy of the battle; this keeps that copy while the set-up (the key) is unchanged, and hands back
 * the game itself once it has started. Only the numbers are read from the copy: its cards are never the game's.
 */
public final class OpeningCounts<G> {
  private Object key; private G copy; private G from;

  /**
   * @param game    the game being shown
   * @param started true once the battle has begun (the game's own counts then)
   * @param setUp   what the opening deal depends on (the game and its chosen options): a new copy when it changes
   * @param deal    makes a copy of the battle with its opening deal done (null or an exception: the game itself)
   */
  public synchronized G of(G game, boolean started, Object setUp, Supplier<G> deal) {
    if (started || game == null) return game;
    if (from != game || !Objects.equals(key, setUp)) {
      from = game; key = setUp; copy = null;
      try { copy = deal.get(); } catch (RuntimeException e) { copy = null; }
    }
    return copy != null ? copy : game;
  }
  /** Forget the copy (a new battle chosen). */
  public synchronized void clear() { key = null; copy = null; from = null; }
}
