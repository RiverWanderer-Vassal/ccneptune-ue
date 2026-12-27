package ccue.film;

import java.util.*;

/**
 * A game's story, read from its record once before a film is made (Mark, 23 Nov 2026: "you want to give viewers a different
 * experience for each different game"): the score as it went, the lead changes, the turning point, the kind of battle,
 * the units and leaders that mattered, and the moments worth a highlights film. Generic: sides, units and events are
 * plain strings and numbers that the game's reader supplies; the wording comes in through {@link Words}. From CCA UE
 * (ccaue.story.Story, 0.1.153), used by CCA and CCN, moved to core with the shared film maker (Mark, 2 Dec 2026).
 */
public final class Story {
  public enum Kind { TURN, CARD, ATTACK, HITS, RETREAT, UNIT_LOST, LEADER_LOST, BANNER, LUCKY, UNLUCKY, FIRST_STRIKE, WIN, SLIP }
  /** One thing that happened: at history step {@code step} in turn {@code turn}; {@code side} is the side it is about
   *  (for a loss, the side that lost the unit), {@code a} the acting unit (or card), {@code b} the unit acted on, {@code n}
   *  a number (a banner total, hits). */
  public static final class Event {
    public final int step, turn; public final String side; public final Kind kind; public final String a, b; public final int n;
    /** Where on the battlefield (an attack): the game's own word for the part of the line, from the acting side's view
     *  ("left", "centre", "right"), or null. */
    public String where;
    public Event(int step, int turn, String side, Kind kind, String a, String b, int n) { this.step = step; this.turn = turn; this.side = side; this.kind = kind; this.a = a; this.b = b; this.n = n; }
    @Override public String toString() { return step + "/" + turn + " " + side + " " + kind + " " + a + " " + b + " " + n; }
  }
  /** The kinds of battle a film and a report can tell differently. */
  public enum Shape { ROUT, COMEBACK, LAST_BANNER, SEESAW, STEADY, UNFINISHED }

  public final String[] sides; public final int target; public final int steps;
  public final List<Event> events = new ArrayList<>();
  public String winner;
  public final long seed;

  public Story(String sideA, String sideB, int target, int steps, long seed) { this.sides = new String[] { sideA, sideB }; this.target = target; this.steps = steps; this.seed = seed; }
  public void add(Event e) { events.add(e); if (e.kind == Kind.WIN) winner = e.side; }
  public String other(String s) { return sides[0].equals(s) ? sides[1] : sides[0]; }

  // ---------------------------------------------------------------- the score

  /** Banners each side holds once step {@code step} has been taken. */
  public int score(String side, int step) { int n = 0; for (Event e : events) if (e.kind == Kind.BANNER && e.step <= step && e.side.equals(side)) n = e.n; return n; }
  public int finalScore(String side) { return score(side, Integer.MAX_VALUE); }
  /** The side ahead at the end (the winner, or whoever holds more banners), null if level. */
  public String ahead() {
    if (winner != null) return winner;
    int a = finalScore(sides[0]), b = finalScore(sides[1]);
    return a == b ? null : a > b ? sides[0] : sides[1];
  }
  /** The banner from which the side ahead at the end was never caught again: its step, or -1. */
  public int turningPoint() {
    String w = ahead(); if (w == null) return -1;
    String l = other(w); int tp = -1, sw = 0, sl = 0;
    for (Event e : events) {
      if (e.kind != Kind.BANNER) continue;
      if (e.side.equals(w)) sw = e.n; else sl = e.n;
      if (sw > sl) { if (tp < 0) tp = e.step; } else tp = -1;
    }
    return tp;
  }
  /** How far the side ahead at the end was ever behind. */
  public int worstDeficit() {
    String w = ahead(); if (w == null) return 0;
    int sw = 0, sl = 0, worst = 0;
    for (Event e : events) if (e.kind == Kind.BANNER) { if (e.side.equals(w)) sw = e.n; else sl = e.n; worst = Math.max(worst, sl - sw); }
    return worst;
  }
  public int leadChanges() {
    int sa = 0, sb = 0, last = 0, n = 0;
    for (Event e : events) {
      if (e.kind != Kind.BANNER) continue;
      if (e.side.equals(sides[0])) sa = e.n; else sb = e.n;
      int lead = Integer.signum(sa - sb);
      if (lead != 0 && last != 0 && lead != last) n++;
      if (lead != 0) last = lead;
    }
    return n;
  }
  public Shape shape() {
    String w = ahead(); if (winner == null) return Shape.UNFINISHED;
    int sw = finalScore(w), sl = finalScore(other(w));
    if (worstDeficit() >= 2 && sw - sl <= worstDeficit() + 1) return Shape.COMEBACK;   // a 13-6 win is no comeback
    if (leadChanges() >= 2) return Shape.SEESAW;
    if (sw - sl == 1) return Shape.LAST_BANNER;
    if (sl == 0 || sw - sl >= Math.max(3, (sw + 1) / 2)) return Shape.ROUT;
    return Shape.STEADY;
  }
  public int turns() { int t = 0; for (Event e : events) t = Math.max(t, e.turn); return t; }

  // ---------------------------------------------------------------- who mattered

  /** The unit (or leader) of a side that won it most: banners its attacks won, then hits. Null if none. */
  public String hero(String side) {
    Map<String, int[]> m = new LinkedHashMap<>(); String att = null, attSide = null;
    for (Event e : events) {
      if (e.kind == Kind.ATTACK) { att = e.a; attSide = e.side; }
      else if (e.kind == Kind.HITS && att != null && side.equals(attSide)) m.computeIfAbsent(att, k -> new int[2])[1] += e.n;
      else if ((e.kind == Kind.UNIT_LOST || e.kind == Kind.LEADER_LOST) && att != null && side.equals(attSide) && !e.side.equals(side)) m.computeIfAbsent(att, k -> new int[2])[0]++;
    }
    String best = null; int[] bv = null;
    for (Map.Entry<String, int[]> x : m.entrySet()) if (bv == null || x.getValue()[0] > bv[0] || x.getValue()[0] == bv[0] && x.getValue()[1] > bv[1]) { best = x.getKey(); bv = x.getValue(); }
    return bv == null || bv[0] + bv[1] == 0 ? null : best;
  }
  public int kills(String side, String unit) {
    int n = 0; String att = null, attSide = null;
    for (Event e : events) {
      if (e.kind == Kind.ATTACK) { att = e.a; attSide = e.side; }
      else if ((e.kind == Kind.UNIT_LOST || e.kind == Kind.LEADER_LOST) && unit.equals(att) && side.equals(attSide) && !e.side.equals(side)) n++;
    }
    return n;
  }
  /** Where the banner was won: the place of the last attack the side made before it, or null. */
  public String where(Event banner) {
    String w = null;
    for (Event e : events) { if (e.step > banner.step) break; if (e.kind == Kind.ATTACK && e.side.equals(banner.side)) w = e.where; }
    return w;
  }
  /** A side's main push (Mark, 24 Nov 2026, on a report that missed it: "the Persian centre attack sustained through much
   *  of the mid-late game and nearly won"): the part of the line where it won most banners, if at least half the banners
   *  needed to win and half of all it won; {where, banners there, first turn, last turn}, or null. */
  public Object[] push(String side) {
    Map<String, int[]> m = new LinkedHashMap<>(); int all = 0;
    for (Event e : events) {
      if (e.kind != Kind.BANNER || !e.side.equals(side)) continue;
      all++; String w = where(e); if (w == null) continue;
      int[] v = m.computeIfAbsent(w, k -> new int[] { 0, e.turn, e.turn }); v[0]++; v[2] = e.turn;
    }
    Map.Entry<String, int[]> best = null;
    for (Map.Entry<String, int[]> x : m.entrySet()) if (best == null || x.getValue()[0] > best.getValue()[0]) best = x;
    if (best == null || best.getValue()[0] < Math.max(3, (target + 1) / 2) || best.getValue()[0] * 2 < all) return null;   // a real push: half the banners to win, there
    int[] v = best.getValue(); return new Object[] { best.getKey(), v[0], v[1], v[2] };
  }
  /** How close a side came to winning: {its best score, the other side's score then, the turn}; the first time it reached it. */
  public int[] closest(String side) {
    int sa = 0, so = 0; int[] best = { 0, 0, 0 };
    for (Event e : events) {
      if (e.kind != Kind.BANNER) continue;
      if (e.side.equals(side)) sa = e.n; else so = e.n;
      if (e.side.equals(side) && sa > best[0]) best = new int[] { sa, so, e.turn };
    }
    return best;
  }
  /** Each side's lucky and unlucky rolls: {lucky, unlucky}. */
  public int[] luck(String side) {
    int[] l = new int[2];
    for (Event e : events) if (side.equals(e.side)) { if (e.kind == Kind.LUCKY) l[0]++; else if (e.kind == Kind.UNLUCKY) l[1]++; }
    return l;
  }
  public List<Event> of(Kind k) { List<Event> l = new ArrayList<>(); for (Event e : events) if (e.kind == k) l.add(e); return l; }

  // ---------------------------------------------------------------- highlights

  /** How much a step is worth showing in a highlights film. */
  public int weight(int step) {
    int w = 0, tp = turningPoint();
    for (Event e : events) {
      if (e.step != step) continue;
      switch (e.kind) {
        case BANNER: w += 3; if (e.step == tp) w += 5; if (e.n >= target - 1) w += 2; break;
        case LEADER_LOST: w += 4; break;
        case LUCKY: case UNLUCKY: case FIRST_STRIKE: w += 2; break;
        case WIN: w += 10; break;
        default: break;
      }
    }
    return w;
  }
  /**
   * The stretches of a highlights film, as history steps {from, to} (to exclusive): the opening, the best {@code moments}
   * moments (each with the steps that lead into it), and the finish, merged where they meet.
   */
  public List<int[]> highlights(int moments, int lead, int after) {
    Map<Integer, Integer> w = new TreeMap<>();
    for (Event e : events) w.merge(e.step, 0, Integer::sum);
    List<Integer> st = new ArrayList<>(w.keySet()); Map<Integer, Integer> score = new HashMap<>();
    for (int s : st) score.put(s, weight(s));
    st.removeIf(s -> score.get(s) == 0);
    st.sort((x, y) -> score.get(y) - score.get(x) != 0 ? score.get(y) - score.get(x) : x - y);
    List<int[]> segs = new ArrayList<>();
    int firstTurnEnd = steps; for (Event e : events) if (e.kind == Kind.TURN && e.turn == 2) { firstTurnEnd = e.step; break; }
    segs.add(new int[] { 0, Math.min(firstTurnEnd, lead * 2) });
    for (int i = 0; i < st.size() && i < moments; i++) { int s = st.get(i); segs.add(new int[] { Math.max(0, s - lead), Math.min(steps, s + after) }); }
    segs.add(new int[] { Math.max(0, steps - lead * 2), steps });
    segs.sort(Comparator.comparingInt(x -> x[0]));
    List<int[]> out = new ArrayList<>();
    for (int[] s : segs) { if (!out.isEmpty() && s[0] <= out.get(out.size() - 1)[1] + 2) out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], s[1]); else out.add(s.clone()); }
    return out;
  }

  /**
   * The stretches a film shows, as history steps {from, to} (to exclusive) (Mark, 25 Nov 2026: "start at the beginning
   * always even for the summary - only transition after showing the first plays - skip long periods of minimal action"):
   * the opening (each army's first turn, at least 10 steps and at most 40), every banner won, leader lost and the win
   * (with {@code lead} steps before and {@code after} after; with {@code minor}, the lucky and unlucky rolls and First
   * Strikes too), and the finish. A gap of {@code quiet} steps or fewer between two is shown as well: only a long quiet
   * stretch is left out.
   */
  public List<int[]> filmStretches(int lead, int after, int quiet, boolean minor) {
    List<int[]> segs = new ArrayList<>();
    int open = steps; for (Event e : events) if (e.kind == Kind.TURN && e.turn == 3) { open = e.step; break; }
    segs.add(new int[] { 0, Math.min(steps, Math.max(10, Math.min(40, open))) });
    for (Event e : events) {
      boolean key = e.kind == Kind.BANNER || e.kind == Kind.LEADER_LOST || e.kind == Kind.WIN || e.kind == Kind.SLIP   // a log slip is always seen where it happens (Mark, 30 Nov 2026)
          || minor && (e.kind == Kind.LUCKY || e.kind == Kind.UNLUCKY || e.kind == Kind.FIRST_STRIKE);
      if (key) segs.add(new int[] { Math.max(0, e.step - lead), Math.min(steps, e.step + 1 + after) });
    }
    segs.add(new int[] { Math.max(0, steps - lead * 2), steps });
    segs.sort(Comparator.comparingInt(x -> x[0]));
    List<int[]> out = new ArrayList<>();
    for (int[] x : segs) { if (!out.isEmpty() && x[0] <= out.get(out.size() - 1)[1] + quiet) out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], x[1]); else out.add(x.clone()); }
    return out;
  }

  // ---------------------------------------------------------------- wording

  /** The game's words: text for a key, or null if there is none. Variants of a line are key.1, key.2, ...; {@link #say}
   *  picks one by the game's seed and the place, so a game always reads the same and two games read differently. */
  public interface Words { String text(String key, Object... args); }
  public String say(Words w, String key, int salt, Object... args) {
    List<String> v = new ArrayList<>();
    for (int i = 1; i < 10; i++) { String t = w.text(key + "." + i, args); if (t == null) break; v.add(t); }
    if (v.isEmpty()) return w.text(key, args);
    long h = seed * 31 + key.hashCode() * 17L + salt; h ^= (h >>> 17); h *= 0x9E3779B97F4A7C15L; h ^= (h >>> 29);
    return v.get((int) Math.floorMod(h, (long) v.size()));
  }
}
