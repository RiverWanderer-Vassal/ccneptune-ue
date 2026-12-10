package ccnepue.results;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import ccnepue.ui.Scenarios;
import ccue.results.ResultsHooks;
import ccue.results.RollInfo;
import java.util.*;

/**
 * CCNep UE's answers to the core results summariser (cc-ue-core docs/results-hooks.md). Game-only: every rules answer
 * comes from the engine's own records (the faces that could hit are recorded where Combat counts the hits; the end
 * reason where the game ends), so nothing here re-implements a rule.
 *
 * <p>Built and run against a cc-ue-core checkout (`tools/results.sh`), not packaged in the module until the game builds
 * against core.
 */
public final class CCAResults implements ResultsHooks<Game> {
  public CCAResults() { }

  @Override public String module() { return "CCNepue"; }
  @Override public String version() { return ccnepue.vassal.CCNepUEModule.VERSION; }
  @Override public String stateTag() { return "CCNEPUES"; }
  @Override public String actionTag() { return "CCNEPUEA"; }

  @Override public Game newGame(String scenarioRef) {
    String text = Scenarios.text(scenarioRef);
    if (text == null) throw new IllegalArgumentException("unknown scenario " + scenarioRef);
    return new Game(Scenario.parse(text), new Random(0));
  }
  @Override public void apply(Game game, String encodedAction) { game.applyRecorded(Action.decode(encodedAction)); }

  static final List<String> DIE = Collections.unmodifiableList(Arrays.asList("LIGHT", "MEDIUM", "HEAVY", "LEADER", "FLAG", "SWORD"));
  @Override public List<String> die() { return DIE; }

  @Override public Map<String, Object> scenario(Game g) {
    Scenario s = g.scenario;
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("code", s.code); m.put("name", s.name); m.put("date", s.date.isEmpty() ? null : s.date);
    m.put("collection", s.collection);
    m.put("official", s.collection.startsWith("Base") || s.collection.startsWith("Expansion") || s.collection.startsWith("Epic battles (GMT"));
    return m;
  }
  @Override public Map<String, Object> format(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("format", g.board.isEpic() ? "epic" : "standard");
    m.put("players", Seats.players(g));
    return m;
  }
  @Override public Map<String, Object> options(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    List<String> o = new ArrayList<>(); for (String x : g.options()) if (!x.startsWith("DICE:")) o.add(x);
    m.put("options", o);
    m.put("deck", g.board.isEpic() ? "epic100" : "standard");
    String opp = g.solo != null ? "solo" : "human";
    Map<String, String> k = new LinkedHashMap<>(); for (Side s : Side.values()) k.put(s.name(), opp);
    m.put("opponents", k);
    return m;
  }
  @Override public List<String> sides() { return Arrays.asList("TOP", "BOTTOM"); }
  @Override public String sideName(Game g, String side) { return g.sideName(Side.valueOf(side)); }

  @Override public Forces forces(Game g, String side) {
    Side s = Side.valueOf(side); int units = 0, blocks = 0, leaders = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || p.gone) continue;
      if (p.isLeader()) leaders++; else { units++; blocks += p.blocks; }
    }
    return new Forces(units, blocks, leaders);
  }

  @Override public int rollCount(Game g) { return g.rolls.size(); }
  @Override public RollInfo roll(Game g, int i) {
    Game.Roll r = g.rolls.get(i);
    List<String> faces = new ArrayList<>(); for (Face f : r.faces) faces.add(f.name());
    Set<String> hit = null;
    if (r.hitFaces != null) { hit = new LinkedHashSet<>(); for (Face f : r.hitFaces) hit.add(f.name()); }
    String key = r.title == null ? "" : r.title.key;
    return new RollInfo(r.side == null ? null : r.side.name(), purpose(key), key, faces, hit, r.hits, r.flags);
  }
  /** Shared purpose words for this engine's roll titles. */
  static String purpose(String key) {
    switch (key) {
      case "roll.ranged": return "ranged";
      case "roll.close": return "melee";
      case "roll.battleBack": return "battle-back";
      case "roll.firstStrike": return "first-strike";
      case "roll.bonus": return "bonus";
      case "roll.evade": return "evade";
      case "roll.leaderCheck": return "leader-check";
      case "roll.epicInitiative": return "initiative";
      case "roll.rally": case "roll.spartacus": return "card";
      default: return "special";   // roll.marsh, roll.escape, roll.rampage
    }
  }

  @Override public int sideTurn(Game g) { return Math.max(1, g.turn()); }
  @Override public String sideOnTurn(Game g) { return g.active().name(); }
  @Override public String cardPlayed(Game g, String encodedAction) {
    Action a = Action.decode(encodedAction);
    return a.type == Action.Type.PLAY_CARD ? a.arg(0) : null;
  }

  @Override public Outcome outcome(Game g) {
    if (g.phase() != Game.Phase.OVER) return null;
    List<Msg> log = g.logMsgs();
    String last = null;
    for (int i = log.size() - 1; i >= 0 && last == null; i--) {
      String k = log.get(i).key;
      if (k.equals("log.wins") || k.equals("log.draw") || k.equals("log.drawMargin") || k.equals("log.leaderLostBattle") || k.equals("log.concedes")) last = k;
    }
    String reason = g.endReason() != null ? g.endReason() : last == null ? null
      : last.equals("log.wins") ? "banners" : last.startsWith("log.draw") ? "draw" : last.equals("log.leaderLostBattle") ? "sudden-death" : "concession";
    return new Outcome(g.winner() == null ? null : g.winner().name(), g.isDraw(), reason, last);
  }
  @Override public int banners(Game g, String side) { return g.banners(Side.valueOf(side)); }
  @Override public int target(Game g) { return g.bannersNeeded(); }
  @Override public Map<String, Integer> bannerReasons(Game g, String side) {
    Map<String, Integer> m = new TreeMap<>();
    for (Msg why : g.bannerLog(Side.valueOf(side))) m.merge(reason(g, why), 1, Integer::sum);
    return m;
  }
  static String reason(Game g, Msg why) {
    if (why == null) return "other";
    switch (why.key) {
      case "banner.piece": {
        for (Object o : why.args) if (o instanceof Msg.P) return g.piece(((Msg.P) o).id).isLeader() ? "leader" : "unit";
        return "unit";
      }
      case "banner.epicInitiative": return "unit";
      case "banner.camp": case "banner.capture": return "objective";
      case "banner.exit": return "exit";
      default: return "other";
    }
  }

  @Override public Map<String, Object> extra(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    if (g.solo != null) m.put("solo", g.solo.mode.name());
    if (g.board.isEpic()) {
      m.put("players", Seats.players(g));
      if (g.option("HISTORICAL_COMMAND")) m.put("historicalCommand", true);
      if (!g.hotSeats().isEmpty()) m.put("hotSeats", g.hotSeats().size());
    }
    return m;
  }
}
