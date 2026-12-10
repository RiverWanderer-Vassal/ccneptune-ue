package ccue.results;

import java.util.*;

/**
 * Makes a game's results summary (format "results/1", docs/results-format.md) by replaying its history in the game's
 * own engine through its hooks. Used by the offline batch job and for the in-game end-of-battle summary.
 * Holds no game rules: every rules answer comes from the hooks.
 */
public final class Summariser {
  public static final String FORMAT = "results/1";

  private Summariser() {}

  /**
   * @param hooks     the game's hooks
   * @param scenario  the scenario reference as stored in the save
   * @param history   the encoded actions, in order (action 0 is START)
   * @param timeline  merged timeline, or null (imported games)
   * @param gameId    the game id (dice-service id, or the hash id)
   * @param seats     the side/seat holders, as {side: [{seats, from, player}]} (may be empty)
   */
  public static <G> Map<String, Object> summarise(ResultsHooks<G> hooks, String scenario, List<String> history,
                                                  Timeline timeline, String gameId, Map<String, List<Map<String, Object>>> seats) {
    G g = hooks.newGame(scenario);
    List<String> sides = hooks.sides();
    Map<String, Dice> dice = new LinkedHashMap<>();
    Map<String, Map<String, Integer>> cards = new LinkedHashMap<>();
    for (String s : sides) { dice.put(s, new Dice(hooks.die())); cards.put(s, new TreeMap<>()); }
    Map<String, ResultsHooks.Forces> startForces = null;
    int rollsSeen = 0;

    for (int a = 0; a < history.size(); a++) {
      String act = history.get(a);
      String onTurn = a == 0 ? null : hooks.sideOnTurn(g);
      hooks.apply(g, act);
      if (a == 0) {   // after START: the starting forces
        startForces = new LinkedHashMap<>();
        for (String s : sides) startForces.put(s, hooks.forces(g, s));
      }
      String card = hooks.cardPlayed(g, act);
      int turn = hooks.sideTurn(g);
      int n = hooks.rollCount(g);
      for (int i = rollsSeen; i < n; i++) {
        RollInfo r = hooks.roll(g, i);
        Dice d = dice.get(r.side);
        if (d != null) d.add(r, turn);
      }
      rollsSeen = n;
      if (card != null && onTurn != null && cards.containsKey(onTurn)) cards.get(onTurn).merge(card, 1, Integer::sum);
    }

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("format", FORMAT);
    Map<String, Object> game = new LinkedHashMap<>();
    game.put("id", gameId);
    game.put("module", hooks.module());
    game.put("version", hooks.version());
    game.put("scenario", hooks.scenario(g));
    game.putAll(hooks.format(g));
    game.put("options", hooks.options(g));
    game.put("actions", history.size());
    out.put("game", game);
    out.put("time", timeline == null ? new Timeline().summary() : timeline.summary());

    Map<String, Object> sideMap = new LinkedHashMap<>();
    for (String s : sides) {
      Map<String, Object> sm = new LinkedHashMap<>();
      sm.put("name", hooks.sideName(g, s));
      sm.put("players", seats == null ? List.of() : seats.getOrDefault(s, List.of()));
      sideMap.put(s, sm);
    }
    out.put("sides", sideMap);

    ResultsHooks.Outcome o = hooks.outcome(g);
    Map<String, Object> result = new LinkedHashMap<>();
    if (o == null) { result.put("outcome", "abandoned"); result.put("winner", null); result.put("reason", "abandoned"); result.put("reasonKey", null); }
    else {
      result.put("outcome", o.draw ? "draw" : "win");
      result.put("winner", o.draw ? null : o.winner);
      result.put("reason", o.reason);
      result.put("reasonKey", o.reasonKey);
    }
    result.put("target", hooks.target(g));
    Map<String, Object> banners = new LinkedHashMap<>(), reasons = new LinkedHashMap<>();
    for (String s : sides) { banners.put(s, hooks.banners(g, s)); reasons.put(s, hooks.bannerReasons(g, s)); }
    result.put("banners", banners);
    result.put("bannerReasons", reasons);
    result.put("sideTurns", hooks.sideTurn(g));
    out.put("result", result);

    Map<String, Object> forces = new LinkedHashMap<>();
    for (String s : sides) {
      ResultsHooks.Forces st = startForces == null ? hooks.forces(g, s) : startForces.get(s), en = hooks.forces(g, s);
      Map<String, Object> f = new LinkedHashMap<>();
      f.put("start", forcesMap(st));
      f.put("end", forcesMap(en));
      Map<String, Object> lost = new LinkedHashMap<>();
      lost.put("units", st.units - en.units); lost.put("blocks", st.blocks - en.blocks); lost.put("leaders", st.leaders - en.leaders);
      f.put("lost", lost);
      forces.put(s, f);
    }
    out.put("forces", forces);

    Map<String, Object> diceOut = new LinkedHashMap<>();
    for (String s : sides) diceOut.put(s, dice.get(s).toMap());
    out.put("dice", diceOut);
    Map<String, Object> cardsOut = new LinkedHashMap<>();
    for (String s : sides) { Map<String, Object> c = new LinkedHashMap<>(); c.put("played", cards.get(s)); cardsOut.put(s, c); }
    out.put("cards", cardsOut);
    out.put("extra", hooks.extra(g));
    return out;
  }

  private static Map<String, Object> forcesMap(ResultsHooks.Forces f) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("units", f.units); m.put("blocks", f.blocks); m.put("leaders", f.leaders);
    return m;
  }

  /** Dice figures for one side. */
  static final class Dice {
    final List<String> die;
    int rolls, dice, hits, flagsRolled, leaderChecks, leaderCheckHits;
    double expected;
    boolean expectedKnown = true;
    final Map<String, Integer> faces = new LinkedHashMap<>();
    final Map<String, double[]> byPurpose = new LinkedHashMap<>();   // rolls, dice, hits, expected
    final TreeMap<Integer, double[]> byTurn = new TreeMap<>();        // dice, hits, expected
    final Set<String> unmapped = new TreeSet<>();

    Dice(List<String> die) { this.die = die; for (String f : die) faces.putIfAbsent(f, 0); }

    void add(RollInfo r, int turn) {
      for (String f : r.faces) faces.merge(f, 1, Integer::sum);
      if ("leader-check".equals(r.purpose)) { leaderChecks++; if (r.hits > 0) leaderCheckHits++; return; }
      // a title the game's hooks don't know comes as "unmapped": listed in the summary, counted with the special rolls
      String purpose = r.purpose;
      if ("unmapped".equals(purpose)) { unmapped.add(r.titleKey); purpose = "special"; }
      if (r.hits < 0) return;   // not a roll for hits (initiative, rally ...)
      double exp = r.expectedHits(die);
      rolls++; dice += r.faces.size(); hits += r.hits;
      if (Double.isNaN(exp)) expectedKnown = false; else expected += exp;
      if (r.flags > 0) flagsRolled += r.flags;
      double[] p = byPurpose.computeIfAbsent(purpose, k -> new double[4]);
      p[0]++; p[1] += r.faces.size(); p[2] += r.hits; p[3] += Double.isNaN(exp) ? 0 : exp;
      double[] t = byTurn.computeIfAbsent(turn, k -> new double[3]);
      t[0] += r.faces.size(); t[1] += r.hits; t[2] += Double.isNaN(exp) ? 0 : exp;
    }

    Map<String, Object> toMap() {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("rolls", rolls); m.put("dice", dice); m.put("hits", hits);
      m.put("expectedHits", expectedKnown ? round(expected) : null);
      m.put("luck", expectedKnown ? round(hits - expected) : null);
      m.put("luckPer100Dice", expectedKnown && dice > 0 ? round(100.0 * (hits - expected) / dice) : null);
      m.put("faces", faces);
      Map<String, Object> bp = new LinkedHashMap<>();
      for (Map.Entry<String, double[]> e : byPurpose.entrySet()) {
        Map<String, Object> x = new LinkedHashMap<>();
        x.put("rolls", (int) e.getValue()[0]); x.put("dice", (int) e.getValue()[1]); x.put("hits", (int) e.getValue()[2]);
        x.put("expectedHits", round(e.getValue()[3]));
        bp.put(e.getKey(), x);
      }
      m.put("byPurpose", bp);
      List<Object> bt = new ArrayList<>();
      for (Map.Entry<Integer, double[]> e : byTurn.entrySet()) {
        Map<String, Object> x = new LinkedHashMap<>();
        x.put("sideTurn", e.getKey()); x.put("dice", (int) e.getValue()[0]); x.put("hits", (int) e.getValue()[1]);
        x.put("expectedHits", round(e.getValue()[2]));
        bt.add(x);
      }
      m.put("byTurn", bt);
      Map<String, Object> lc = new LinkedHashMap<>();
      lc.put("rolled", leaderChecks); lc.put("leadersHit", leaderCheckHits);
      m.put("leaderChecks", lc);
      m.put("flagsRolled", flagsRolled);
      if (!unmapped.isEmpty()) m.put("unmappedTitles", new ArrayList<>(unmapped));
      return m;
    }

    static double round(double v) { return Math.round(v * 100) / 100.0; }
  }
}
