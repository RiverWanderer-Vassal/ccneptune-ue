package ccue.show;

import java.util.PriorityQueue;

/**
 * The time a game's battlefield is shown at: the wall clock at the table, a film's own clock while a video is made (Mark,
 * 22 Nov 2026: "the action sequences need to be shown in full, in real time"). A film starts the clock and moves it on a
 * frame at a time, so every move, volley, dice throw and lost block plays out at its true speed in the video however long
 * each frame takes to draw; only the waits between actions are cut. Lifted from CCN's and CCA's own copies (seeding.md,
 * "Film clock"; review "Cause before effect", 14 Dec 2026); no game types. {@link StepQueue}, {@link Shown} and
 * {@link Beats} take their time from it unless told otherwise.
 */
public final class Clock {
  private Clock() {}
  private static volatile long film = Long.MIN_VALUE;

  /** Now, in milliseconds. */
  public static long now() { long f = film; return f != Long.MIN_VALUE ? f : System.currentTimeMillis(); }
  /** Whether a film is being made (the film clock is running). */
  public static boolean filming() { return film != Long.MIN_VALUE; }

  /** Starts the film clock at {@code t} (ms). */
  public static synchronized void startFilm(long t) { film = t; due.clear(); }

  private static final class Task { final long at; final long seq; final Runnable r; Task(long at, long seq, Runnable r) { this.at = at; this.seq = seq; this.r = r; } }
  private static final PriorityQueue<Task> due = new PriorityQueue<>((a, b) -> a.at != b.at ? Long.compare(a.at, b.at) : Long.compare(a.seq, b.seq));
  private static long seq;

  /** Runs {@code r} once, {@code ms} from now: a Swing timer at the table, the film clock in a film. */
  public static void later(int ms, Runnable r) {
    if (filming()) { synchronized (Clock.class) { due.add(new Task(now() + Math.max(0, ms), seq++, r)); } return; }
    if (ms <= 0) { r.run(); return; }
    javax.swing.Timer t = new javax.swing.Timer(ms, e -> r.run()); t.setRepeats(false); t.start();
  }
  /** Whether a task is still waiting on the film clock. */
  public static synchronized boolean pending() { return !due.isEmpty(); }

  /** Moves the film clock on by {@code ms}, running the tasks that fall due, each at its own time (call on the EDT). */
  public static void advance(long ms) {
    long end = now() + ms;
    while (true) {
      Task t;
      synchronized (Clock.class) { t = due.peek(); if (t == null || t.at > end) break; due.poll(); film = Math.max(film, t.at); }
      t.r.run();
    }
    film = end;
  }

  /** The tasks run so far are forgotten (a film's end). */
  public static synchronized void stopFilm() { film = Long.MIN_VALUE; due.clear(); }
}
