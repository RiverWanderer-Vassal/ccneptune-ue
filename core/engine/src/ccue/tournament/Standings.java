// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

import java.util.*;

/**
 * Standings worked out from a schedule's results. Scoring "banners" (mini-tournaments: banners summed, ties by fewer
 * blocks lost), "OT" (Open Tournament, per two-game match: 3 / 2 / 1.5 / 1 / 0, ties by banners) or "wins" (one point
 * a game won, ties by banners). Only played results count; forfeits and referee results are as the organiser writes
 * them in the file.
 */
public final class Standings {
  private Standings() {}

  public static final class Line {
    public final String player, group; public double points; public int banners, blocksLost, played, won;
    Line(String player, String group) { this.player = player; this.group = group; }
  }

  /** One line per player of the stage's rounds (all players, also those who have not played yet), best first. */
  public static List<Line> of(Schedule s, int stage) {
    Map<String, Line> m = new LinkedHashMap<>();
    for (Schedule.Player p : s.players) m.put(p.name, new Line(p.name, p.group));
    Schedule.Stage st = stage < s.stages.size() ? s.stages.get(stage) : null;
    String scoring = st == null ? "banners" : st.scoring;
    Map<String, List<Schedule.Result>> byMatch = new LinkedHashMap<>();
    for (Schedule.Result r : s.results) {
      Schedule.Round rd = s.round(r.round);
      if (rd == null || rd.stage != stage || rd.training) continue;
      for (int i = 0; i < 2; i++) {
        String p = i == 0 ? r.a : r.b; Line l = m.get(p); if (l == null) continue;
        l.played++; l.banners += r.banners[i]; l.blocksLost += r.blocksLost[i];
        if (r.banners[i] > r.banners[1 - i]) l.won++;
        if ("wins".equals(scoring) && r.banners[i] > r.banners[1 - i]) l.points++;
      }
      String key = r.round + "|" + (r.a.compareTo(r.b) < 0 ? r.a + "|" + r.b : r.b + "|" + r.a);
      byMatch.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
    }
    if ("OT".equals(scoring)) for (List<Schedule.Result> g : byMatch.values()) {
      if (g.size() < 2) continue;
      String p = g.get(0).a, q = g.get(0).b;
      int wp = 0, wq = 0, bp = 0, bq = 0;
      for (Schedule.Result r : g) { int[] x = r.of(p), y = r.of(q); bp += x[0]; bq += y[0]; if (x[0] > y[0]) wp++; else if (y[0] > x[0]) wq++; }
      double[] pts = otPoints(wp, wq, bp, bq);
      if (m.containsKey(p)) m.get(p).points += pts[0];
      if (m.containsKey(q)) m.get(q).points += pts[1];
    }
    if ("banners".equals(scoring)) for (Line l : m.values()) l.points = l.banners;
    List<Line> out = new ArrayList<>(m.values());
    out.sort((x, y) -> {
      int c = Double.compare(y.points, x.points); if (c != 0) return c;
      c = Integer.compare(y.banners, x.banners); if (c != 0) return c;
      return Integer.compare(x.blocksLost, y.blocksLost);
    });
    return out;
  }
  /** The Open Tournament's points for a two-game match: games won and banners of each player. */
  static double[] otPoints(int wp, int wq, int bp, int bq) {
    if (wp == 2) return new double[] { 3, 0 };
    if (wq == 2) return new double[] { 0, 3 };
    if (wp == 1 && wq == 1) return bp > bq ? new double[] { 2, 1 } : bq > bp ? new double[] { 1, 2 } : new double[] { 1.5, 1.5 };
    return new double[] { 1, 1 };
  }
  /** The lines of one group, in standing order. */
  public static List<Line> group(List<Line> all, String group) { List<Line> l = new ArrayList<>(); for (Line x : all) if (group.equals(x.group)) l.add(x); return l; }
}
