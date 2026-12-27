package ccue.table;

import java.util.*;

/**
 * The Table window's quick layouts (spec "Quick layouts"): 1, 2, 3 or 4 players a side fill the table, first with those
 * who asked for a command, then in the order people joined. In each army the first player is the CiC; with two the
 * other holds every section (free-form); with three or more each other player holds one section and the CiC keeps the
 * sections left over, the middle ones first ("Alexander &amp; Centre"). Players beyond the layout watch. VarRobot's
 * armies are left as they are.
 */
public final class Layouts {
  private Layouts() {}

  public static SeatRecord fill(SeatRecord r, TableGame g, int perSide, boolean hostPlays) {
    List<TableGame.Army> armies = new ArrayList<>();
    for (TableGame.Army a : g.armies()) if (r.row(SeatRecord.robotTag(a.id)) == null) armies.add(a);
    // who plays: those who asked first (in join order), then the rest in join order
    List<SeatRecord.Row> people = new ArrayList<>();
    for (SeatRecord.Row x : r.rows) if (!x.robot && !x.asked.isEmpty() && (hostPlays || !r.isHost(x.tag))) people.add(x);
    for (SeatRecord.Row x : r.rows) if (!x.robot && x.asked.isEmpty() && (hostPlays || !r.isHost(x.tag))) people.add(x);
    Map<String, List<SeatRecord.Row>> side = new LinkedHashMap<>(); for (TableGame.Army a : armies) side.put(a.id, new ArrayList<>());
    List<SeatRecord.Row> left = new ArrayList<>();
    for (SeatRecord.Row x : people) {   // an ask for an army goes there while it has room
      String want = x.asked.isEmpty() ? null : TableGame.armyOf(x.asked);
      if (want != null && side.containsKey(want) && side.get(want).size() < perSide) side.get(want).add(x); else left.add(x);
    }
    for (SeatRecord.Row x : left) {   // the rest to the army with the fewest, in army order
      String best = null; for (Map.Entry<String, List<SeatRecord.Row>> e : side.entrySet()) if (e.getValue().size() < perSide && (best == null || e.getValue().size() < side.get(best).size())) best = e.getKey();
      if (best != null) side.get(best).add(x);
    }
    Map<String, Set<String>> holds = new HashMap<>();
    for (TableGame.Army a : armies) {
      List<SeatRecord.Row> ps = side.get(a.id); if (ps.isEmpty()) continue;
      // within an army, someone who asked for the CiC's command goes first, and each other ask is met where it can be
      ps.sort(Comparator.comparingInt(x -> x.asked.equals(TableGame.key(a.id, a.cic().id)) ? 0 : 1));
      Map<SeatRecord.Row, Set<String>> h = new LinkedHashMap<>(); for (SeatRecord.Row x : ps) h.put(x, new LinkedHashSet<>());
      h.get(ps.get(0)).add(TableGame.key(a.id, a.cic().id));
      List<TableGame.Command> secs = a.sections();
      if (ps.size() == 1) for (TableGame.Command c : secs) h.get(ps.get(0)).add(TableGame.key(a.id, c.id));
      else if (ps.size() == 2) for (TableGame.Command c : secs) h.get(ps.get(1)).add(TableGame.key(a.id, c.id));
      else {
        List<String> free = new ArrayList<>(); for (TableGame.Command c : secs) free.add(TableGame.key(a.id, c.id));
        List<SeatRecord.Row> others = new ArrayList<>(ps.subList(1, ps.size()));
        for (SeatRecord.Row x : new ArrayList<>(others)) if (free.contains(x.asked)) { h.get(x).add(x.asked); free.remove(x.asked); others.remove(x); }
        // the CiC keeps the sections the others cannot cover, the middle ones first
        int keep = Math.max(0, free.size() - others.size());
        for (int i = 0; i < keep; i++) { String mid = free.get(free.size() / 2); h.get(ps.get(0)).add(mid); free.remove(mid); }
        for (SeatRecord.Row x : others) if (!free.isEmpty()) h.get(x).add(free.remove(0));
      }
      // seats in the army's command order
      for (Map.Entry<SeatRecord.Row, Set<String>> e : h.entrySet()) {
        Set<String> ordered = new LinkedHashSet<>(); for (TableGame.Command c : a.commands) { String k = TableGame.key(a.id, c.id); if (e.getValue().contains(k)) ordered.add(k); }
        holds.put(e.getKey().tag, ordered);
      }
    }
    List<SeatRecord.Row> rows = new ArrayList<>();
    for (SeatRecord.Row x : r.rows) {
      if (x.robot) { rows.add(x); continue; }
      Set<String> h = holds.getOrDefault(x.tag, Collections.emptySet());
      rows.add(h.isEmpty() ? x.observer() : x.holds(h).asked(""));
    }
    return r.with(rows);
  }
}
