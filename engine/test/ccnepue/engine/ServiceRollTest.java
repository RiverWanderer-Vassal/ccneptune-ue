// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccue.engine.Fair;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * Secure dice from the commandsandcolors dice service (as CCN UE's test), against the live service by default or a
 * local copy (-Dccnepue.diceUrl=http://localhost:8787 -Dccnepue.diceKey=<its public key>). A random game in which every
 * action that rolls or draws, the opening deal included, takes its seed from the service as module "CCNepue"; checks
 * tampering, repeat requests, a re-roll after an undo, the replay, and that another key is refused.
 * Args: a scenario file.
 */
public final class ServiceRollTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static final HttpClient HTTP = HttpClient.newHttpClient();
  static final String URL = System.getProperty("ccnepue.diceUrl", "https://dice.commandsandcolors.workers.dev");
  static String post(String path, String body) throws Exception {
    return HTTP.send(HttpRequest.newBuilder(URI.create(URL + path)).header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString()).body();
  }
  static String f(String json, String k) { Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(\"([^\"]*)\"|(\\d+))").matcher(json); return m.find() ? (m.group(2) != null ? m.group(2) : m.group(3)) : null; }
  static String last; static int high = 1;
  static Action seeded(String gid, int seq, Action a) throws Exception {
    String hash = Fair.actionHash(a.core());
    String b = post("/games/" + gid + "/rolls", "{\"n\":" + seq + ",\"actionHash\":\"" + hash + "\"}"); last = b;
    if (f(b, "seed") == null) return null;
    return a.withSeed('S', f(b, "seed"), f(b, "n") + ":" + f(b, "sig"));
  }
  static boolean refused(Game g, Action a) { try { g.applyRecorded(a); return false; } catch (IllegalArgumentException ex) { return true; } }
  static boolean rolled(Game g, Action a) {
    Game copy = Game.replay(g.scenario, g.encodedHistory());
    try { copy.applyRecorded(Action.decode(a.core())); } catch (IllegalArgumentException ex) { return false; }
    return copy.lastStepRevealed();
  }

  public static void main(String[] args) throws Exception {
    new Game(Scenario.parse(new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8")), new Random(0));   // Game's static block sets the module
    check("CCNepue".equals(Fair.SERVICE_MODULE), "module label CCNepue");
    check(Fair.serviceAvailable(), "a service key is set");
    Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8"));
    String gid = f(post("/games", "{\"module\":\"CCNepue\",\"label\":\"ServiceRollTest (CCNep UE)\"}"), "gameId");
    check(gid != null, "the service makes a game: " + last);
    Set<String> opts = new TreeSet<>(Collections.singleton("DICE:" + gid));
    Game g = new Game(sc, new Random(5));
    g.applyRecorded(seeded(gid, 1, Game.startAction(opts)));
    check(gid.equals(g.diceGame()), "the game knows its service id");
    Random r = new Random(5); RandomPlayer pl = new RandomPlayer(r); int secured = 1, plain = 0; boolean undoDone = false, tamperDone = false;
    for (int step = 0; step < 600 && g.phase() != Game.Phase.OVER; step++) {
      Action a = pl.choose(g);
      if (!rolled(g, a)) { try { g.apply(Action.decode(a.core())); plain++; } catch (IllegalArgumentException ex) { } continue; }
      int seq = Math.max(g.nextServiceSeq(), high + 1);   // as the client does: numbers used by undone actions stay used
      Action x = seeded(gid, seq, Action.decode(a.core()));
      check(x != null && x.proof().startsWith(seq + ":"), "the number asked for is issued: " + seq + " " + last);
      if (x == null) break;
      if (!tamperDone) {
        Action bad = Action.decode(x.encode()); bad.withSeed('S', (x.seed().charAt(0) == 'a' ? "b" : "a") + x.seed().substring(1), x.proof());
        check(refused(g, bad), "a changed seed is refused");
        Action again = seeded(gid, seq, Action.decode(a.core()));   // the same request again (idempotent)
        check(again != null && again.seed().equals(x.seed()), "asking again gives the same seed");
        tamperDone = true;
      }
      g.applyRecorded(x); secured++; high = Math.max(high, seq);
      if (!undoDone && seq > 12) {   // undo, then a different action at the same number: refused; the next number is a re-roll
        List<String> h = g.encodedHistory(); Game u = Game.replay(sc, h.subList(0, h.size() - 1));
        Action other = null;
        for (int tries = 0; tries < 80 && other == null; tries++) {
          Action c = new RandomPlayer(new Random(tries)).choose(u);
          if (!c.core().equals(a.core()) && rolled(u, c)) other = c;
        }
        if (other != null) {
          Action no = seeded(gid, u.nextServiceSeq(), Action.decode(other.core()));
          check(no == null, "a used number is refused for a different action: " + last);
          Action y = seeded(gid, seq + 1, Action.decode(other.core()));
          check(y != null, "the next number is issued"); high = seq + 1;
          int before = u.logMsgs().size(); u.applyRecorded(y);
          boolean marked = false; for (int i = before; i < u.logMsgs().size(); i++) if (u.logMark(i) == 'R') marked = true;
          check(marked, "a re-roll is marked in the log");
          undoDone = true;
        }
      }
    }
    int unsecured = 0; for (int i = 0; i < g.logMsgs().size(); i++) if (g.logMark(i) == 'U') unsecured++;
    check(unsecured == 0, "every roll and draw secured, the opening deal included (" + unsecured + " unsecured lines)");
    check(Game.replay(sc, g.encodedHistory()).log().equals(g.log()), "replays identically");
    Fair.SERVICE_KEYS.clear(); Fair.SERVICE_KEYS.add("00".repeat(32));
    boolean wrongKey = false; try { Game.replay(sc, g.encodedHistory()); } catch (IllegalArgumentException ex) { wrongKey = true; }
    check(wrongKey, "rolls signed by another key are refused");
    System.out.println("game " + gid + " (" + URL + "/games/" + gid + "/audit): secured " + secured + ", other steps " + plain + ", over " + (g.phase() == Game.Phase.OVER) + "; passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // core v0.226.0 tools/test-all.sh
  }
}
