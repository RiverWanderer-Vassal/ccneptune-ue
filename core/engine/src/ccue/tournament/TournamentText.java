// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

import java.util.*;

/** Words a tournament game needs outside the game: its log name and the result as players post it on the forum. */
public final class TournamentText {
  private TournamentText() {}

  /** The log's name: MT08-R1-G1-Gileforn-v-gonzo (letters, digits, dot, dash and underscore only). */
  public static String logName(Schedule s, Schedule.Slot slot) {
    String a = slot.pair.a, b = slot.pair.b;
    return safe(s.id) + "-" + safe(slot.round.id) + "-G" + slot.game + "-" + safe(a) + "-v-" + safe(b);
  }
  static String safe(String t) { String r = t == null ? "" : t.trim().replaceAll("[^A-Za-z0-9._-]+", "_"); return r.isEmpty() ? "_" : r; }

  /**
   * The result as a forum post, in the mini-tournament format (round and scenario, then each player with side,
   * banners won and blocks lost); the match so far when the round is two games.
   */
  public static String forumPost(Schedule s, TournamentRules rules, Schedule.Result r) {
    Schedule.Round rd = s.round(r.round);
    String scen = rd == null ? "" : rules.scenarioName(rd.scenario);
    StringBuilder b = new StringBuilder();
    b.append(s.id).append(" ").append(roundLabel(r.round)).append(" - ").append(scen);
    if (rd != null && s.stage(rd) != null && s.stage(rd).bothSides()) b.append(" - Game ").append(r.game);
    b.append('\n');
    for (int i = 0; i < 2; i++) {
      String p = i == 0 ? r.a : r.b, side = r.sides[i] == null || rd == null ? "" : " (" + rules.sideName(rd.scenario, r.sides[i]) + ")";
      b.append(p).append(side).append(": ").append(r.banners[i]).append(r.banners[i] == 1 ? " banner, " : " banners, ").append(r.blocksLost[i]).append(" blocks lost\n");
    }
    return b.toString();
  }
  /** "Round 1" for R1, "Semi-final" for SF, "Final" for F or Final, else the id. */
  public static String roundLabel(String id) {
    if (id == null) return "";
    if (id.matches("R\\d+")) return "Round " + id.substring(1);
    if (id.matches("H\\d+")) return "Heat " + id.substring(1);
    switch (id.toUpperCase(Locale.ROOT)) { case "SF": case "SF1": case "SF2": return "Semi-final"; case "F": case "FINAL": return "Final"; case "QF": return "Quarter-final"; case "TRAINING": return "Training"; default: return id; }
  }
}
