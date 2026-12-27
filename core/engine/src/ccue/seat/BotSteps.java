package ccue.seat;

import java.util.ArrayList;
import java.util.List;

/**
 * Stepping through the computer's turn (Mark, 7 Dec 2026, from the CCA browser alpha: "Pause, Next and Auto buttons on the
 * bot's turn"). The person may pause the computer, let it make one more step (Next move), or let it play on by itself
 * (Auto, the default). Nothing here changes the game: it only holds the computer's next step until the person lets it go,
 * so a saved game, a log and an online table see the same steps. The computer still thinks while paused; its choice
 * waits ({@link ComputerSeat} holds it), so Next move plays at once.
 *
 * <p>One per module (a game has one computer loop); {@link #SHARED} is the one the core bar and loop use by default.
 * Called on the display thread.
 */
public final class BotSteps {
  /** AUTO: the computer plays on at its pace. PAUSED: it waits for Next move. */
  public enum Mode { AUTO, PAUSED }

  /** The module's one stepper. */
  public static final BotSteps SHARED = new BotSteps();

  private Mode mode = Mode.AUTO;
  private boolean granted;
  private final List<Runnable> listeners = new ArrayList<>();

  public Mode mode() { return mode; }
  public boolean paused() { return mode == Mode.PAUSED; }
  /** Paused with Next move pressed and not yet used. */
  public boolean granted() { return mode == Mode.PAUSED && granted; }

  /** May the computer make its next step now? */
  public boolean mayStep() { return mode == Mode.AUTO || granted; }
  /** The computer has made a step: a Next move is used up. */
  public void stepped() { if (granted) { granted = false; fire(); } }

  /** Pause: the computer's next step waits. */
  public void pause() { if (mode != Mode.PAUSED || granted) { mode = Mode.PAUSED; granted = false; fire(); } }
  /** Next move: pause after one more step (from Auto too: it plays one more and stops). */
  public void next() { mode = Mode.PAUSED; granted = true; fire(); }
  /** Auto: the computer plays on by itself. */
  public void auto() { if (mode != Mode.AUTO || granted) { mode = Mode.AUTO; granted = false; fire(); } }
  /** Back to Auto with nothing pending (a new game, a game closed). */
  public void reset() { auto(); }

  /** Called on every change (the bar refreshes, the loop wakes). */
  public void listen(Runnable r) { if (r != null) listeners.add(r); }
  public void unlisten(Runnable r) { listeners.remove(r); }
  private void fire() { for (Runnable r : new ArrayList<>(listeners)) try { r.run(); } catch (RuntimeException ignored) { } }

  /** The pace preference's index (0 Slow, 1 Normal, 2 Fast) for the pause now in force. */
  public static int paceIndex() {
    int best = 1; long d = Long.MAX_VALUE;
    for (int i = 0; i < SeatPlayers.PACE_MS.length; i++) { long x = Math.abs((long) SeatPlayers.PACE_MS[i] - SeatPlayers.paceMs); if (x < d) { d = x; best = i; } }
    return best;
  }
}
