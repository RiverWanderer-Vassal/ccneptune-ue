package ccue.ui;

import ccue.seat.ComputerSeat;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Runs a module's {@link ComputerSeat} on the Swing thread: it ticks five times a second, thinks on a daemon thread
 * and applies the computer's choice on the Swing thread (cc-ue-core docs/seeding.md, "Computer seat").
 */
public final class ComputerSeatTimer<G, A> {
  private final ComputerSeat<G, A> seat;
  private final Timer timer;
  public ComputerSeatTimer(ComputerSeat.Host<G, A> host, String threadName) {
    seat = ComputerSeat.threaded(host, SwingUtilities::invokeLater, threadName);
    timer = new Timer(200, e -> seat.tick());
  }
  public void start() { if (!timer.isRunning()) timer.start(); }
  public void stop() { timer.stop(); seat.cancel(); }
  /** Forget a choice being made (undo, reload, a new game). */
  public void cancel() { seat.cancel(); }
  public boolean thinking() { return seat.thinking(); }
  public ComputerSeat<G, A> loop() { return seat; }
}
