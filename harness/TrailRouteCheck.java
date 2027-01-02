// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccnepue.engine.Board.Hex;
import java.nio.file.*;
import java.util.*;

/**
 * Movement trails are traced hex by hex along the legal route the engine recorded (core standard "Moves along a legal
 * route"; as CCN UE's TrailRouteCheck, PR 295). Plays random games and, after every action, for every ship that has moved
 * this turn, checks the trail the board draws (BoardCanvas.trailHexes: the movement arrows) runs from where the ship
 * started the turn to where it is through adjacent hexes only, and that the recorded route (Game.routes) of a plain move
 * runs through as many hexes as the move counted. Before the fix every arrow was one straight line from start to end.
 *   java -cp "build/mod:$V/*:out" ccnepue.ui.TrailRouteCheck games engine/src/ccnepue/scenarios/N0*.txt
 */
public final class TrailRouteCheck {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]), checked = 0, longer = 0, bad = 0, routed = 0;
    for (int f = 1; f < a.length; f++) {
      Scenario s = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[f])), "UTF-8"));
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 31L + f); Game g = new Game(s, r); g.start(); RandomPlayer pl = new RandomPlayer(r);
        Map<Integer, Hex> start = new HashMap<>(); int turn = -1, rej = 0;
        for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && rej < 200; i++) {
          if (g.turn() != turn) { turn = g.turn(); start.clear(); for (Piece p : g.pieces()) if (!p.gone && p.hex != null) start.put(p.id, p.hex); }
          Action x = pl.choose(g);
          try { g.apply(x); rej = 0; } catch (RuntimeException e) { rej++; continue; }
          if (g.turn() != turn) continue;
          for (Piece p : g.pieces()) {
            Hex from = start.get(p.id);
            if (p.gone || p.hex == null || from == null || from.equals(p.hex)) continue;
            List<Hex> way = BoardCanvas.trailHexes(g, p, from, p.hex);
            String why = null;
            if (!way.get(0).equals(from) || !way.get(way.size() - 1).equals(p.hex)) why = "does not run from its start to where it is";
            for (int q = 1; why == null && q < way.size(); q++) if (!way.get(q).equals(way.get(q - 1)) && Board.distance(way.get(q - 1), way.get(q)) != 1) why = "jumps " + way.get(q - 1) + " to " + way.get(q);
            List<Hex> took = g.routes.get(p.id);
            if (took != null && took.get(0).equals(from)) routed++;
            if (why == null && x.type == Action.Type.MOVE && String.valueOf(p.id).equals(x.args.get(0)) && took != null && !p.isLeader() && took.get(0).equals(from) && took.get(took.size() - 1).equals(p.hex) && !p.diek && took.size() - 1 != p.moved)
              why = "route has " + (took.size() - 1) + " steps for a move of " + p.moved;
            checked++;
            if (way.size() - 1 > Board.distance(from, p.hex)) longer++;
            if (why != null) { bad++; if (bad < 10) System.out.println("BAD " + s.code + " game " + k + " step " + i + ": " + p + " trail " + way + " " + why); }
          }
        }
      }
    }
    System.out.println("trails checked: " + checked + ", from the recorded route: " + routed + ", longer than the straight line: " + longer + ", bad: " + bad);
    System.out.println(bad == 0 ? "TrailRouteCheck ALL OK" : "TrailRouteCheck FAILED");
    if (bad > 0) System.exit(1);
  }
}
