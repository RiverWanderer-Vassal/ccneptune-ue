package ccue.show;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * The beat recorder (review "Cause before effect", 14 Dec 2026): a game logs each beat of a step as it starts and ends
 * (the throw of a roll, its hits, a block falling, a move, a banner counted, a prompt's buttons, a sound) and names the
 * beat that causes it. {@link #faults()} lists every beat that started before its cause had ended, and every cause named
 * but never recorded. A game's check plays random games through every intake and asserts there are none; off, it costs
 * nothing ({@link #on}).
 *
 * <p>Beats are named by the game ("s212.roll1.throw", "s212.roll1.hits"); core holds no game types.
 */
public final class Beats {
  /** One beat: its name, the beat that causes it (null: none), when it started and ended (-1: not yet ended). */
  public static final class Beat {
    public final String id, cause; public final long start; long end = -1;
    Beat(String id, String cause, long start) { this.id = id; this.cause = cause; this.start = start; }
    public long end() { return end; }
    @Override public String toString() { return id + (cause == null ? "" : " <- " + cause) + " [" + start + ".." + end + "]"; }
  }
  /** Whether beats are recorded (a check turns it on; at the table it stays off). */
  public volatile boolean on;
  private final Map<String, Beat> beats = new LinkedHashMap<>();
  private final LongSupplier now;

  public Beats() { this(Clock::now); }
  public Beats(LongSupplier now) { this.now = now; }

  /** Beat {@code id} starts now, caused by {@code cause} (null: none). */
  public synchronized void start(String id, String cause) { start(id, cause, now.getAsLong()); }
  private synchronized void start(String id, String cause, long at) { if (on) beats.put(id, new Beat(id, cause, at)); }
  /** Beat {@code id} ends now. Only what is seen as it happens is recorded (from the paint or the animation's own
   *  end), never a time planned ahead, so the check tests the screen, not the plan. */
  public synchronized void end(String id) { Beat b = on ? beats.get(id) : null; if (b != null) b.end = now.getAsLong(); }
  /** A beat that starts and ends at once (a count changed, a prompt's buttons offered). */
  public synchronized void instant(String id, String cause) { start(id, cause); end(id); }

  /** What has been recorded, in order of starting. */
  public synchronized List<Beat> all() { return Collections.unmodifiableList(new ArrayList<>(beats.values())); }
  public synchronized void clear() { beats.clear(); }

  /**
   * Every fault: a beat that started before its cause ended (or whose cause has not ended), and a cause that was never
   * recorded. {@code slackMs}: how early a beat may start and still count as after its cause (a frame's rounding).
   */
  public synchronized List<String> faults(long slackMs) {
    List<String> out = new ArrayList<>();
    for (Beat b : beats.values()) {
      if (b.cause == null) continue;
      Beat c = beats.get(b.cause);
      if (c == null) { out.add(b.id + ": its cause " + b.cause + " was never shown"); continue; }
      if (c.end < 0) { out.add(b.id + ": started at " + b.start + " while its cause " + c.id + " had not ended"); continue; }
      if (b.start + slackMs < c.end) out.add(b.id + ": started " + (c.end - b.start) + " ms before its cause " + c.id + " ended");
    }
    return out;
  }
}
