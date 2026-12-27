package ccue.engine;

import java.util.*;

/**
 * The game as it stood after any step of its record, without replaying it from the start each time (the Issus
 * slowness, 22 Nov 2026: every local action replayed the whole game). It keeps a copy of the state every
 * {@code every} steps and replays only from the nearest copy at or before the step asked for. Each copy remembers the
 * steps that led to it, so an undo, a redo or a different record drops only the copies that no longer match.
 * Nothing here is any game's rules: the game supplies the start, a deep copy and how to apply one step.
 * Thread-safe: callers on workers share one cache; each answer is the caller's own copy.
 */
public final class ReplayCache<S> {
  /** The game's side of it. */
  public interface Game<S> {
    /** A new game before step 0 is applied (or with it applied, as the game's record counts). */
    S start();
    /** A deep copy that shares nothing a later step could change. */
    S copy(S s);
    /** Applies one step of the record. */
    void apply(S s, String step);
  }

  private final Game<S> game;
  private final int every;
  private final List<String> steps = new ArrayList<>();   // the record the copies were made from
  private final TreeMap<Integer, S> copies = new TreeMap<>(); // steps applied -> the state after them
  private int replayed;   // steps applied since construction (for tests and timing)

  public ReplayCache(Game<S> game, int every) {
    if (every < 1) throw new IllegalArgumentException("every " + every);
    this.game = game; this.every = every;
  }

  /** The state after the first {@code n} steps of {@code record}, a copy the caller may change. */
  public S at(List<String> record, int n) {
    if (n < 0 || n > record.size()) throw new IndexOutOfBoundsException(n + " of " + record.size());
    int from; S s;
    synchronized (this) {
      int same = 0, lim = Math.min(steps.size(), record.size());
      while (same < lim && steps.get(same).equals(record.get(same))) same++;
      if (same < steps.size()) {   // the record went another way at step `same`: forget what came after it
        steps.subList(same, steps.size()).clear();
        copies.tailMap(same, false).clear();
      }
      Map.Entry<Integer, S> e = copies.floorEntry(n);
      if (e == null) { from = 0; s = game.start(); }
      else { from = e.getKey(); s = game.copy(e.getValue()); }
    }
    for (int i = from; i < n; i++) {
      game.apply(s, record.get(i));
      int k = i + 1;
      if (k % every == 0 && k < n) keep(record, k, s);
    }
    synchronized (this) { replayed += n - from; }
    if (n > 0 && n % every == 0) keep(record, n, s);
    return s;
  }
  /** The state after the whole record. */
  public S last(List<String> record) { return at(record, record.size()); }

  private void keep(List<String> record, int k, S s) {
    S c = game.copy(s);
    synchronized (this) {
      if (copies.containsKey(k)) return;
      int same = 0, lim = Math.min(steps.size(), k);
      while (same < lim && steps.get(same).equals(record.get(same))) same++;
      if (same < steps.size() && same < k) return;   // another caller moved the record meanwhile: keep theirs
      for (int i = steps.size(); i < k; i++) steps.add(record.get(i));
      copies.put(k, c);
    }
  }

  /** A new game or a load: nothing kept applies. */
  public synchronized void clear() { steps.clear(); copies.clear(); }
  /** Copies kept now. */
  public synchronized int kept() { return copies.size(); }
  /** Steps applied since the cache was made (a cold replay of n steps adds n). */
  public synchronized int replayed() { return replayed; }
}
