package ccue.ui;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * How long the screen takes to answer a click or a key (the 22 Nov 2026 review: nothing measured it; docs/standards.md,
 * "Use every core; nothing slow on the event thread"). For each mouse release and key press anywhere in the module it
 * times the event thread from the event until it is free again (the click handled and everything it queued drawn), by
 * kind of control: the control's name if it has one, else its class. A click that takes longer than {@link #SLOW_MS}
 * is reported to {@link #onSlow}. Work a click hands to a worker ({@link Busy}) is not counted here: the screen has
 * already answered it. Install once at start-up; it costs one timestamp and one queued task per event.
 */
public final class ClickLatency {
  private ClickLatency() { }

  /** Longer than this is a slow answer (the standard: a click is acknowledged at once). */
  public static int SLOW_MS = 150;
  /** Told of each slow answer: "kind 420 ms". Null: printed to the error stream. */
  public static Consumer<String> onSlow;

  private static final Map<String, List<Long>> TIMES = new TreeMap<>();
  private static AWTEventListener listener;

  /** Starts measuring (again: no effect). */
  public static synchronized void install() {
    if (listener != null) return;
    listener = e -> {
      if (e.getID() != MouseEvent.MOUSE_RELEASED && e.getID() != KeyEvent.KEY_PRESSED) return;
      long t0 = System.nanoTime();
      String kind = kind(e);
      SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(() -> done(kind, t0)));   // after the handler and the repaint it queued
    };
    Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
  }
  /** Stops measuring; what was measured is kept. */
  public static synchronized void uninstall() {
    if (listener != null) Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
    listener = null;
  }

  static String kind(AWTEvent e) {
    Object s = e.getSource();
    String what = e instanceof KeyEvent ? "key" : "click";
    if (!(s instanceof Component)) return what;
    Component c = (Component) s;
    String n = c.getName();
    return what + " " + (n != null && !n.isEmpty() ? n : c.getClass().getSimpleName().isEmpty() ? c.getClass().getName() : c.getClass().getSimpleName());
  }

  /** Records one answer of {@code ms} for {@code kind} (the listener does; tests may). */
  public static void record(String kind, long ms) {
    synchronized (TIMES) { TIMES.computeIfAbsent(kind, k -> new ArrayList<>()).add(ms); }
    if (ms > SLOW_MS) {
      String line = kind + " " + ms + " ms";
      if (onSlow != null) onSlow.accept(line); else System.err.println("slow answer: " + line);
    }
  }
  private static void done(String kind, long t0) { record(kind, (System.nanoTime() - t0) / 1_000_000); }

  /** The figures so far, one line per kind, slowest first: count, median, 95th percentile and worst, in ms. */
  public static String report() {
    List<String[]> rows = new ArrayList<>();
    synchronized (TIMES) {
      for (Map.Entry<String, List<Long>> e : TIMES.entrySet()) {
        List<Long> l = new ArrayList<>(e.getValue()); Collections.sort(l);
        long p50 = l.get(l.size() / 2), p95 = l.get(Math.min(l.size() - 1, (int) Math.ceil(l.size() * 0.95) - 1)), max = l.get(l.size() - 1);
        rows.add(new String[] { e.getKey(), String.valueOf(l.size()), String.valueOf(p50), String.valueOf(p95), String.valueOf(max) });
      }
    }
    rows.sort((a, b) -> Long.compare(Long.parseLong(b[3]), Long.parseLong(a[3])));
    StringBuilder sb = new StringBuilder("kind\tcount\tmedian ms\t95% ms\tworst ms\n");
    for (String[] r : rows) sb.append(String.join("\t", r)).append('\n');
    return sb.toString();
  }
  /** The worst answer so far for a kind, or -1. */
  public static long worst(String kind) {
    synchronized (TIMES) { List<Long> l = TIMES.get(kind); return l == null ? -1 : Collections.max(l); }
  }
  /** Forgets what was measured (a new game). */
  public static void clear() { synchronized (TIMES) { TIMES.clear(); } }
}
