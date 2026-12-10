package ccue.results;

import java.time.Instant;
import java.util.*;

/**
 * Wall-clock times for a game's actions (docs/results-format.md, "Timeline"). Actions carry no times, so each client
 * keeps this beside its auto-log: one line per action, "index \t UTC ms \t L|R", and "RESUME" when a save or log is
 * loaded. Several clients' timelines merge by taking the earliest time seen for each action.
 */
public final class Timeline {
  /** Gaps longer than this count as a break, not play. */
  public static final long GAP_CAP_MS = 10 * 60 * 1000L;

  private final TreeMap<Integer, Long> times = new TreeMap<>();
  /** Action indexes before which a session break (RESUME) happened. */
  private final TreeSet<Integer> resumes = new TreeSet<>();

  public static Timeline parse(String text) {
    Timeline t = new Timeline();
    t.add(text);
    return t;
  }

  /** Merge another client's timeline into this one. */
  public void add(String text) {
    int last = -1;
    for (String line : text.split("\\R")) {
      line = line.trim();
      if (line.isEmpty()) continue;
      if (line.equals("RESUME")) { resumes.add(last + 1); continue; }
      String[] f = line.split("\t");
      if (f.length < 2) continue;
      try {
        int i = Integer.parseInt(f[0]); long ms = Long.parseLong(f[1]);
        times.merge(i, ms, Math::min);
        last = Math.max(last, i);
      } catch (NumberFormatException ignored) { }
    }
  }

  public boolean isEmpty() { return times.isEmpty(); }

  /** Start, end, elapsed and played seconds, and the number of sessions; null fields when there are no times. */
  public Map<String, Object> summary() {
    Map<String, Object> m = new LinkedHashMap<>();
    if (times.isEmpty()) {
      m.put("start", null); m.put("end", null); m.put("elapsedS", null); m.put("playedS", null); m.put("sessions", null);
      return m;
    }
    long start = times.firstEntry().getValue(), end = times.lastEntry().getValue();
    long played = 0; int sessions = 1; Long prev = null; int prevIdx = -1;
    for (Map.Entry<Integer, Long> e : times.entrySet()) {
      boolean resumed = !resumes.subSet(prevIdx + 1, true, e.getKey(), true).isEmpty() && prev != null;
      if (prev != null) {
        if (resumed) sessions++;
        else played += Math.min(Math.max(0, e.getValue() - prev), GAP_CAP_MS);
      }
      prev = e.getValue(); prevIdx = e.getKey();
    }
    m.put("start", Instant.ofEpochMilli(start).toString());
    m.put("end", Instant.ofEpochMilli(end).toString());
    m.put("elapsedS", (end - start) / 1000);
    m.put("playedS", played / 1000);
    m.put("sessions", sessions);
    return m;
  }
}
