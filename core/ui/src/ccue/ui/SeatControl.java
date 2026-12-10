package ccue.ui;

/**
 * The thin seat interface every UE view uses (standard S10, narrowed 4 Nov 2026). It asks only who may do what; it
 * holds no seat model and no Epic or Grand Battle rules. Each game answers these questions from its own model
 * (CCA {@code Seats}/{@code Epic}; CCN {@code seatNow}/{@code epicSeat} and Grand Battles). In a two-player game the
 * defaults below are all a game needs: whoever may act for a side holds every seat there.
 *
 * <p>Type parameters are the game's own types until the engine split gives core neutral ones:
 * {@code S} a side, {@code D} a decision, {@code P} a piece.
 */
public interface SeatControl<S, D, P> {
  /** All seats at a side's table, in the game's own seat letters (CCA: "OLCRF"). */
  String ALL = "*";

  /** May the local user act for this side at all? (Solo and hot seat: both sides; observers: neither.) */
  boolean canAct(S side);

  /** The seats the local player holds at a side's table now: {@link #ALL}, a game-defined string of seat letters, or "" for none. */
  default String seats(S side) { return canAct(side) ? ALL : ""; }

  /** May the local player answer this decision through one of his seats? */
  default boolean canActOn(D decision) { return decision != null && sideOf(decision) != null && canAct(sideOf(decision)); }

  /** May he end this step (done ordering, end movement, end battles)? */
  default boolean canFinish(D decision) { return canActOn(decision); }

  /** May he act on this piece for this decision? */
  default boolean canActPiece(D decision, P piece) { return piece != null && canActOn(decision); }

  /** May he see this side's hand? */
  default boolean canSeeHand(S side) { return canAct(side); }

  /** The side a decision belongs to (the game knows its own Decision type). */
  S sideOf(D decision);
}
