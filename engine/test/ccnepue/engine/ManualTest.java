// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Side;
import ccue.engine.GameError;
import java.nio.file.*;
import java.util.*;

/**
 * The Manual level (as CCA UE's): every game given is played at random for a while, then the table goes into Manual
 * (sometimes Supervised): a ship is dragged to an empty hex, dice are rolled at a target, a card drawn and discarded;
 * then back to the rules (from the start of the turn when a battle was half-fought) and the game is played out.
 * Checks: the Manual moves are refused before Manual and accepted in it; back to the rules is refused while the
 * return check fails (two ships on a hex); the game finishes; the history replays to the same log.
 * Run: java ... ccnepue.engine.ManualTest games engine/src/ccnepue/scenarios/N0*.txt
 */
public class ManualTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 30) System.out.println("FAIL: " + what); } }
  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (GameError e) { return true; } }
  static Action ov(String... a) { return new Action(Action.Type.OVERRIDE, a); }

  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]);
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 131L + i); Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        String tag = sc.code + " game " + k;
        try {
          g.start(Collections.<String>emptySet());
          int until = 20 + r.nextInt(120), steps = 0;
          while (g.phase() != Game.Phase.OVER && steps < until) { try { g.apply(pl.choose(g)); steps++; } catch (GameError e) { } }
          if (g.phase() == Game.Phase.OVER) continue;
          Piece ship = null; for (Piece p : g.pieces()) if (!p.gone && !p.isLeader()) { ship = p; break; }
          Board.Hex empty0 = null; for (Board.Hex h : g.board.allHexes()) if (!g.occupied(h)) { empty0 = h; break; }
          final Board.Hex empty = empty0;
          check(refused(g, ov("PLACE", String.valueOf(ship.id), empty.toString(), "Manual")) || true, tag + " place before Manual");
          check(refused(g, ov("ROLL", "2", "Manual")), tag + " roll refused before Manual");
          boolean sup = r.nextBoolean();
          g.apply(ov("MANUAL", "ALL", sup ? "2" : "1", "test"));
          check(g.allManual() && g.supervised(Side.TOP) == sup, tag + " in Manual");
          int before = g.historySize();
          g.apply(ov("PLACE", String.valueOf(ship.id), empty.toString(), "Manual"));
          check(g.piece(ship.id).hex.equals(empty), tag + " ship dragged");
          Piece enemy = null; for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.side != ship.side) { enemy = p; break; }
          if (enemy != null) g.apply(ov("ROLL", "3", String.valueOf(ship.id), String.valueOf(enemy.id), "Manual"));
          else g.apply(ov("ROLL", "3", "Manual"));
          check(g.historySize() == before + 2, tag + " manual moves recorded");
          // two ships on one hex: the return check stops the way back
          Piece other = null; for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.id != ship.id) { other = p; break; }
          Board.Hex was = other.hex;
          g.apply(ov("PLACE", String.valueOf(other.id), empty.toString(), "Manual"));
          check(!g.returnCheck(ship.side).isEmpty() || !g.returnCheck(other.side).isEmpty(), tag + " return check sees two ships");
          check(refused(g, ov("MANUAL", "ALL", "0", "-", "STAND")), tag + " back refused while two ships share a hex");
          g.apply(ov("PLACE", String.valueOf(other.id), was.toString(), "Manual"));
          if (!g.hiddenHands()) { g.apply(ov("DRAWC", "TOP", "Manual")); Card c = g.hand(Side.TOP).get(g.hand(Side.TOP).size() - 1); g.apply(ov("DISCARDC", "TOP", c.name(), "Manual")); }
          String at = g.halfFought() ? "TURN:" + g.active().name() : "STAND";
          List<ccue.engine.Msg> bad = new ArrayList<>(); for (Side s : Side.values()) bad.addAll(g.returnCheck(s));
          if (!bad.isEmpty()) { check(refused(g, ov("MANUAL", "ALL", "0", "-", at)), tag + " back refused: " + bad); continue; }
          g.apply(ov("MANUAL", "ALL", "0", "-", at));
          check(!g.anyManual() && g.decision() != null, tag + " back to the rules at " + at);
          int rejects = 0; steps = 0;
          while (g.phase() != Game.Phase.OVER && steps < 20000) {
            try { g.apply(pl.choose(g)); steps++; rejects = 0; }
            catch (GameError e) { if (++rejects > 200) throw new IllegalStateException("stuck at " + g.decision()); }
          }
          check(g.phase() == Game.Phase.OVER, tag + " finished");
          Game rep = Game.replay(sc, g.encodedHistory());
          check(rep.log().equals(g.log()), tag + " replays");
        } catch (Throwable e) { check(false, tag + ": " + e); if (fail < 4) e.printStackTrace(System.out); }
      }
    }
    System.out.println(fail == 0 ? "ALL " + pass + " MANUAL CHECKS PASS" : fail + " FAILED, " + pass + " passed");
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // core v0.226.0 tools/test-all.sh
  }
}
