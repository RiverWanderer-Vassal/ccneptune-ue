package ccue.engine;

import java.util.*;

/**
 * Player clocks (standards, "Player clocks"; Mark, 16 Nov 2026, built 19 Nov 2026: "Did we add a timer to side on turn -
 * let's do it and make it a core feature"): each side's thinking time, as a chess clock. The game says which side the
 * game waits on after every step ({@link #waitOn}); that side's clock runs and the other's stops. {@link #hold} stops
 * both while the game shows dice or moves, or is over; {@link #pause} is the table's break (either player), which the
 * next step or {@link #resume} ends. Times are shown only: no limits. Sides are the game's own names ("TOP", "BOTTOM").
 * The clocks travel beside the game record, never in it: {@link #encode} / {@link #decode}.
 * Not thread-safe: use it on the event thread. Times are wall-clock milliseconds the caller passes (testable).
 */
public final class PlayerClocks {
  private final Map<String, Long> spent = new TreeMap<>();
  private String running;      // the side whose clock runs, or null
  private long since;          // when it started running
  private boolean held;        // dice or moves on screen, or the game over
  private String pausedBy;     // the table's break: who pressed Pause, or null

  public PlayerClocks(String... sides) { for (String s : sides) spent.put(s, 0L); }

  /** The game now waits on this side (null: on no one). Ends a pause: play has gone on. */
  public void waitOn(String side, long now) {
    if (pausedBy != null) { pausedBy = null; since = now; }   // the break ends here; it counted for no one
    if (Objects.equals(side, running)) return;
    bank(now); running = side; since = now;
  }
  /** Stop both clocks while dice or moves are shown, or the game is over (true); run again (false). */
  public void hold(boolean on, long now) { if (on == held) return; if (pausedBy == null) bank(now); held = on; if (pausedBy == null) since = now; }
  /** The table's break: both clocks stop until {@link #resume} or the next step. */
  public void pause(String who, long now) { if (pausedBy != null) return; bank(now); pausedBy = who == null ? "" : who; since = now; }
  public void resume(long now) { if (pausedBy == null) return; pausedBy = null; since = now; }
  public boolean paused() { return pausedBy != null; }
  public String pausedBy() { return pausedBy; }
  public String running() { return pausedBy != null || held ? null : running; }

  /** A side's time so far, in milliseconds. */
  public long ms(String side, long now) {
    long t = spent.getOrDefault(side, 0L);
    if (side.equals(running()) ) t += Math.max(0, now - since);
    return t;
  }
  /** h:mm:ss, as a chess clock (0:42:07). */
  public static String format(long ms) {
    long s = Math.max(0, ms) / 1000;
    return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
  }

  private void bank(long now) {
    String r = running();
    if (r != null) spent.merge(r, Math.max(0, now - since), Long::sum);
    since = now;
  }

  /** "TOP=1234;BOTTOM=567;run=TOP;paused=Name" with the times as of now (the running clock carries on from load). */
  public String encode(long now) {
    StringBuilder b = new StringBuilder();
    for (String s : spent.keySet()) b.append(s).append('=').append(ms(s, now)).append(';');
    if (running != null) b.append("run=").append(running).append(';');
    if (pausedBy != null) b.append("paused=").append(pausedBy.replace(';', ',').replace('=', '-')).append(';');
    return b.toString();
  }
  /** The clocks from {@link #encode}, running from now; null if the text is not a clock record. */
  public static PlayerClocks decode(String text, long now) {
    if (text == null || text.isEmpty()) return null;
    PlayerClocks c = new PlayerClocks();
    try {
      for (String f : text.split(";")) {
        int i = f.indexOf('='); if (i <= 0) continue;
        String k = f.substring(0, i), v = f.substring(i + 1);
        if (k.equals("run")) c.running = v;
        else if (k.equals("paused")) c.pausedBy = v;
        else c.spent.put(k, Long.parseLong(v));
      }
    } catch (NumberFormatException e) { return null; }
    if (c.spent.isEmpty()) return null;
    c.since = now;
    return c;
  }
}
