package ccue.seat;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

/**
 * The shared computer-opponent loop (cc-ue-core docs/seeding.md, "Computer seat"; taken from CCN UE's
 * {@code CCNUEModule.aiStep}). The host calls {@link #tick()} a few times a second (core's
 * {@code ccue.ui.ComputerSeatTimer} does it on the Swing thread). When the decision in hand is a computer seat's, the
 * loop:
 * <ol>
 * <li>first waits one pace after the person's own step, so it can be seen (and longer while the board still shows a
 *     roll: {@link Host#busy});</li>
 * <li>chooses on a private copy of the game, away from the display thread, with a Random made from the game record
 *     ({@link SeatPlayer.Seat#random}), so a saved game or log replays the choice;</li>
 * <li>applies the choice on the display thread through the host, exactly as a player's own action (it is logged,
 *     sent online and uses the dice service like any other), then waits one pace (two after dice or a card);</li>
 * <li>drops the choice if the game moved meanwhile (an undo, a reload, a new game), and tries again after a refusal.</li>
 * </ol>
 * The host decides whose seat it is ({@link Host#seatFor}): never one a person holds, and nothing while a log is
 * replaying or the game is over. Nothing here is any game's rules.
 */
public final class ComputerSeat<G, A> {
  /** What the loop needs from the game's module. Called on the display thread, except {@link #copy}. */
  public interface Host<G, A> {
    /** The live game, or null. */
    G game();
    /** The computer seat that must answer the decision in hand now, or null: no decision, a person's decision, the game
     *  over, a log replaying, the game not yet started, or a request (an option or roll) still being agreed. */
    SeatPlayer.Seat<G, A> seatFor(G g);
    /** The game's record so far (its encoded actions, the start first). */
    List<String> history(G g);
    /** A private replay of the game at that record, for the computer to think on (called off the display thread). */
    G copy(G g, List<String> history);
    /** Apply the computer's choice here and send it to everyone, as a player's own action. Throws if it is refused. */
    void apply(A a);
    /** The board is still showing something (a roll and its hits): the computer waits for it, up to {@link #HOLD_MAX_MS}. */
    default boolean busy() { return false; }
    /** The step just applied showed dice or a card: the pause after it is doubled. */
    default boolean revealed(G g, A a) { return false; }
    /** A further pause before the next choice (ms), e.g. for each further roll the dice tray shows in turn. */
    default long extraPauseMs(G g) { return 0; }
    /** Something changed (thinking began or ended, a step was applied): refresh the display. */
    default void changed() { }
    /** The computer's reason for the step just applied (English), when the player asked to be told. */
    default void said(String reason) { }
    /** The computer could not choose (an exception in the bot); it tries again after a longer pause. */
    default void failed(Throwable t) { }
  }

  /** The longest the computer waits for the board to finish showing something. */
  public static final long HOLD_MAX_MS = 6000;
  /** The pause after a choice that could not be made. */
  public static final long FAIL_PAUSE_MS = 3000;
  /** The pause after a choice that was refused (the bot's own fallback then picks another legal answer). */
  public static final long REFUSED_PAUSE_MS = 500;

  private final Host<G, A> host;
  private final Executor worker, display;
  private final LongSupplier clock;
  private boolean thinking;
  private int gen;
  private long next;
  private G forGame;
  private int afterOwn = -1, waitedAt = -1;

  /**
   * @param worker  runs the thinking (a new background thread for each choice, in a module)
   * @param display runs the result on the display thread (SwingUtilities::invokeLater, in a module)
   * @param clock   the time in ms (System::currentTimeMillis)
   */
  public ComputerSeat(Host<G, A> host, Executor worker, Executor display, LongSupplier clock) {
    this.host = host; this.worker = worker; this.display = display; this.clock = clock;
  }
  /** A loop for a module: thinks on a daemon thread, applies through {@code display}. */
  public static <G, A> ComputerSeat<G, A> threaded(Host<G, A> host, Executor display, String threadName) {
    return new ComputerSeat<>(host, r -> { Thread t = new Thread(r, threadName); t.setDaemon(true); t.start(); }, display, System::currentTimeMillis);
  }

  /** Is the computer choosing now? (The opponent note: "the computer is thinking".) */
  public boolean thinking() { return thinking; }

  /** Forget any choice being made (the game was undone, reloaded or closed); its result will be dropped. */
  public void cancel() { gen++; thinking = false; forGame = null; }

  /** Called a few times a second on the display thread. */
  public void tick() {
    if (thinking) return;
    G g = host.game();
    if (g == null) return;
    SeatPlayer.Seat<G, A> seat = host.seatFor(g);
    if (seat == null) return;
    long now = clock.getAsLong();
    if (now < next) return;
    if (host.busy() && now < next + HOLD_MAX_MS) return;
    if (forGame != g) { forGame = g; afterOwn = waitedAt = -1; }
    final List<String> hist = new ArrayList<>(host.history(g));
    int h = hist.size();
    if (h != afterOwn && h != waitedAt) { waitedAt = h; next = now + SeatPlayers.paceMs + host.extraPauseMs(g); return; }   // a person has just acted: let it be seen first
    thinking = true;
    final int mine = ++gen; final G live = g;
    host.changed();
    worker.execute(() -> {
      A a = null; String why = ""; Throwable err = null;
      try {
        G copy = host.copy(live, hist);
        Random rnd = seat.random(hist);
        a = seat.choose(copy, rnd);
        why = seat.reason();
      } catch (Throwable x) { err = x; }
      final A act = a; final String w = why; final Throwable fail = err;
      display.execute(() -> done(mine, live, hist.size(), act, w, fail));
    });
  }

  private void done(int mine, G live, int size, A act, String why, Throwable fail) {
    if (mine != gen) return;   // cancelled meanwhile
    thinking = false;
    if (host.game() != live || host.history(live).size() != size) { host.changed(); return; }   // undone or reloaded meanwhile
    long now = clock.getAsLong();
    next = now + SeatPlayers.paceMs;
    if (act == null) { next += FAIL_PAUSE_MS; if (fail != null) host.failed(fail); host.changed(); return; }
    try {
      host.apply(act);
      afterOwn = host.history(live).size();
      if (host.revealed(live, act)) next += SeatPlayers.paceMs;   // dice or a card: twice the pause
      next += host.extraPauseMs(live);
      if (why != null && !why.isEmpty() && SeatPlayers.sayWhy.getAsBoolean()) host.said(why);
    } catch (RuntimeException ex) { next += REFUSED_PAUSE_MS; }   // refused: it chooses again
    host.changed();
  }
}
