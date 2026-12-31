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
    /** The board is still showing something (a roll and its hits): the computer waits for it, up to {@link #HOLD_MAX_MS}.
     *  Answer it from the game's one "shown" signal (core v0.96.0: {@code ccue.show.Shown.busy()}, which counts the steps
     *  still waiting in its {@code StepQueue}), never from a board flag of its own (review "Cause before effect", finding 15). */
    default boolean busy() { return false; }
    /** The step just applied showed dice or a card: the pause after it is doubled. */
    default boolean revealed(G g, A a) { return false; }
    /** A further pause before the next choice (ms), e.g. for each further roll the dice tray shows in turn. */
    default long extraPauseMs(G g) { return 0; }
    /** Something changed (thinking began or ended, a step was applied): refresh the display. */
    default void changed() { }
    /** The computer's reason for the step just applied (English), when the player asked to be told. */
    default void said(String reason) { }
    /** Every step the computer applies, with its reason (English; may be empty) and the step's index in the record, whether
     *  or not the player asked to be told: for the reasons file beside the log ({@code ccue.vassal.GameFiles.why}). */
    default void reasoned(G g, A a, int index, String reason) { }
    /** The computer could not choose (an exception in the bot); it tries again after a longer pause. */
    default void failed(Throwable t) { }
    /** Teach (docs/training-mode.md, "Teach"; CCN #333): pause before each of the computer's steps for the person to
     *  accept it or show another. Not normal play: the game marks itself so. */
    default boolean teach() { return false; }
    /**
     * Teach: show the step the computer means to make and why, and let the person decide. Call {@code decide} once, on
     * the display thread, with the step to play: the computer's own (accepted) or the person's (then record it as a
     * suggestion). Called only when {@link #teach()} is on.
     */
    default void propose(A step, String reason, java.util.function.Consumer<A> decide) { decide.accept(step); }
    /** Does this step end the computer's turn (so the turn's cards go from every screen)? */
    default boolean endsTurn(G g, A a) { return false; }
    /**
     * Is a card the computer played this turn still shown on any other player's screen (Mark, 31 Dec 2026: "the bot
     * should pause for 5 seconds before ending a turn if a card is still displayed on any other player screen")? On this
     * screen: core {@code ccue.ui.CardLanding#showing} for the computer's side. A person at another computer: true (this
     * computer can't see their screen). False once the card has been put away, so there is no wait.
     */
    default boolean cardShown(G g) { return false; }
  }

  /** The longest the computer waits, before it ends its turn, for its card to be put away ({@link Host#cardShown}). */
  public static final long CARD_WAIT_MS = 5000;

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
  /** Teach: a step shown to the person and not yet decided (its generation), or 0. */
  private int proposing;
  /** Stepping through the computer's turn ({@link BotSteps}): its chosen step waiting for Next move or Auto, or null. */
  private Runnable held;
  private BotSteps steps = BotSteps.SHARED;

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
  /** Teach: is a step waiting for the person to accept it or show another? */
  public boolean proposing() { return proposing != 0; }
  /** Is the computer's chosen step waiting for Next move (paused)? */
  public boolean holding() { return held != null; }
  /** The stepper this loop obeys ({@link BotSteps#SHARED} unless set). */
  public BotSteps steps() { return steps; }
  public void setSteps(BotSteps s) { steps = s == null ? BotSteps.SHARED : s; }

  /** Forget any choice being made or shown (the game was undone, reloaded or closed); its result will be dropped. */
  public void cancel() { gen++; thinking = false; proposing = 0; forGame = null; held = null; ending = null; }

  /** Called a few times a second on the display thread. */
  public void tick() {
    if (thinking || proposing != 0) return;
    G g = host.game();
    if (g == null) return;
    long now = clock.getAsLong();
    if (ending != null) {   // its turn's last step waits until its card has been put away, or CARD_WAIT_MS
      if (now < endingBy && host.cardShown(g)) return;
      Runnable r = ending; ending = null; r.run(); return;
    }
    if (held != null) {   // its step waits for Next move; with Next pressed it goes at once (after the board's showing)
      if (!steps.mayStep() || (now < next && !steps.granted()) || waitBusy(now)) return;
      Runnable r = held; held = null; r.run(); return;
    }
    SeatPlayer.Seat<G, A> seat = host.seatFor(g);
    if (seat == null) return;
    boolean go = steps.granted();   // Next move: no pace to wait out
    if (now < next && !go) return;
    if (waitBusy(now)) return;
    if (forGame != g) { forGame = g; afterOwn = waitedAt = -1; }
    final List<String> hist = new ArrayList<>(host.history(g));
    int h = hist.size();
    if (h != afterOwn && h != waitedAt && !go) { waitedAt = h; next = now + SeatPlayers.paceMs + host.extraPauseMs(g); return; }   // a person has just acted: let it be seen first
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
      display.execute(() -> done(mine, live, hist, act, w, fail));
    });
  }

  /** The board is still showing something: wait for it, up to {@link #HOLD_MAX_MS} from when it was first seen busy. */
  private boolean waitBusy(long now) {
    if (!host.busy()) { busyFrom = -1; return false; }
    if (busyFrom < 0) busyFrom = now;
    if (now < busyFrom + HOLD_MAX_MS) return true;
    busyFrom = -1; return false;
  }
  private long busyFrom = -1;

  private void done(int mine, G live, List<String> hist, A act, String why, Throwable fail) {
    final int size = hist.size();
    if (mine != gen) return;   // cancelled meanwhile
    thinking = false;
    if (host.game() != live || host.history(live).size() != size) { host.changed(); return; }   // undone or reloaded meanwhile
    long now = clock.getAsLong();
    next = now + SeatPlayers.paceMs;
    if (act == null) { next += FAIL_PAUSE_MS; if (fail != null) host.failed(fail); host.changed(); return; }
    if (host.teach()) {   // shown first; the person accepts it or shows another step
      proposing = mine;
      host.changed();
      host.propose(act, why, chosen -> {
        if (proposing != mine || mine != gen) return;   // cancelled, or already decided
        proposing = 0;
        if (host.game() != live || host.history(live).size() != size) { host.changed(); return; }
        play(live, chosen == null ? act : chosen, chosen == null || chosen == act ? why : "");
      });
      return;
    }
    if (!steps.mayStep()) {   // paused: the step waits for Next move (or Auto); an undo or a reload drops it
      held = () -> { if (mine != gen) return; if (host.game() != live || !host.history(live).equals(hist)) { host.changed(); return; } play(live, act, why); };   // the record itself: an undo and another step leave its size as it was
      host.changed();
      return;
    }
    play(live, act, why);
  }

  /** The turn-ending step waiting for the computer's card to be put away (or {@link #CARD_WAIT_MS}), or null. */
  private Runnable ending; private long endingBy;
  /** Is the computer waiting, before it ends its turn, for its card to be put away? */
  public boolean waitingForCard() { return ending != null; }

  private void play(G live, A act, String why) {
    if (ending == null && host.endsTurn(live, act) && host.cardShown(live)) {
      final List<String> at = new ArrayList<>(host.history(live)); final int mine = gen;
      endingBy = clock.getAsLong() + CARD_WAIT_MS;
      ending = () -> { if (mine != gen) return; if (host.game() != live || !host.history(live).equals(at)) { host.changed(); return; } doPlay(live, act, why); };
      host.changed();
      return;
    }
    doPlay(live, act, why);
  }
  private void doPlay(G live, A act, String why) {
    steps.stepped();
    try {
      host.apply(act);
      afterOwn = host.history(live).size();
      if (host.revealed(live, act)) next += SeatPlayers.paceMs;   // dice or a card: twice the pause
      next += host.extraPauseMs(live);
      try { host.reasoned(live, act, afterOwn - 1, why == null ? "" : why); } catch (RuntimeException ignored) { }
      if (why != null && !why.isEmpty() && SeatPlayers.sayWhy.getAsBoolean()) host.said(why);
    } catch (RuntimeException ex) { next += REFUSED_PAUSE_MS; }   // refused: it chooses again
    host.changed();
  }
}
