// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.*;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.SwingUtilities;

/**
 * Core v0.247.0 ClaimRetry in Neptune's HiddenPlay: a stand-in dice site answers the claim of the seat's hand with the
 * answers each case lists. A busy site (429, 500, 503, a capacity 409) is asked again by itself a few seconds later,
 * with the same identity, and never brings the "Another computer holds your side's cards" line; a real 403 or 409
 * tries the other identity and then refuses, as before; 401 asks the player to sign in. No Vassal, no art.
 *   java -cp "build/mod:out:$V/*" ccnepue.vassal.ClaimRetryCheck
 */
public final class ClaimRetryCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }

  static final String GAME = "claimretrytest", MODULE = "CCNepue";
  static final Deque<String[]> answers = new ConcurrentLinkedDeque<>();   // {status, body}
  static final List<String> asked = Collections.synchronizedList(new ArrayList<>());   // each claim's pub

  static final class Host implements HiddenPlay.Host {
    final List<Identity> ids = Arrays.asList(Identity.fresh(), Identity.fresh());
    final List<String> flashed = Collections.synchronizedList(new ArrayList<>()); volatile int signIns;
    HiddenPlay hidden; volatile int refreshes;
    @Override public Game game() { return null; }
    @Override public List<Identity> identities() { return ids; }
    @Override public void busy(boolean on) { }
    @Override public void waitsFor(String key) { }
    @Override public void flash(String s) { flashed.add(s); }
    @Override public void warn(String s) { flashed.add(s); }
    @Override public void signIn(Runnable then) { signIns++; }   // (not reached here: needs Vassal's preferences first)
    @Override public void refresh() { refreshes++; hidden.claimIfDue(MODULE, GAME, Side.TOP); }   // as attach does on every refresh
    @Override public Side mySide() { return Side.TOP; }
    @Override public void act(Action a) { }
  }

  static String pubOf(Host h, int i) { return Hands.seatKey(h.ids.get(i).secret(Hands.VERSION), MODULE, GAME).pub; }
  static void run(String name, String[][] script, long waitMs, boolean held, String refused, int claims, boolean allFirstId, boolean flashed, boolean signIn) throws Exception {
    answers.clear(); asked.clear(); for (String[] a : script) answers.add(a);
    Host h = new Host(); h.hidden = new HiddenPlay(h);
    java.lang.reflect.Method sw = HiddenPlay.class.getDeclaredMethod("switchTo", String.class, Side.class); sw.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { sw.invoke(h.hidden, GAME, Side.TOP); } catch (Exception e) { throw new RuntimeException(e); } h.refresh(); });
    long end = System.currentTimeMillis() + waitMs;
    java.lang.reflect.Field kf = HiddenPlay.class.getDeclaredField("key"); kf.setAccessible(true);
    while (System.currentTimeMillis() < end && kf.get(h.hidden) == null && h.hidden.claimRefused == null) Thread.sleep(50);
    Thread.sleep(400);
    String p0 = pubOf(h, 0);
    check((kf.get(h.hidden) != null) == held, name + ": hand " + (held ? "held" : "not held"));
    check(Objects.equals(h.hidden.claimRefused, refused), name + ": refusal " + refused + " (got " + h.hidden.claimRefused + ")");
    check(asked.size() == claims, name + ": " + claims + " claims (got " + asked.size() + ")");
    if (allFirstId) check(asked.stream().allMatch(p0::equals), name + ": every claim with the same identity, never the other");
    check(!h.flashed.isEmpty() == flashed, name + ": " + (flashed ? "" : "no ") + "\"Another computer\" line " + h.flashed);
    check((h.signIns > 0) == signIn, name + ": sign-in " + (signIn ? "offered" : "not offered"));
    System.out.println(name + ": " + asked.size() + " claims, refused=" + h.hidden.claimRefused + ", held=" + (kf.get(h.hidden) != null) + ", flashes=" + h.flashed.size());
  }

  public static void main(String[] args) throws Exception {
    ccue.engine.Fair.SERVICE_MODULE = MODULE;
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/", ex -> {
      String body = new String(ex.getRequestBody().readAllBytes(), "UTF-8");
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"pub\":\"([^\"]*)\"").matcher(body); String pub = m.find() ? m.group(1) : "?";
      asked.add(pub);
      String[] a = answers.poll(); if (a == null) a = new String[] { "500", "{\"error\":\"script ran out\"}" };
      String out = a[1];
      if (a[0].equals("200")) {   // a signed answer: the signature is entered as already checked (the test cannot sign as the site)
        String sig = "testsig"; out = "{\"seat\":\"" + Game.hiddenSeat(Side.TOP) + "\",\"pub\":\"" + pub + "\",\"sig\":\"" + sig + "\",\"held\":[]}";
        try { java.lang.reflect.Field f = ccue.engine.Fair.class.getDeclaredField("CHECKED"); f.setAccessible(true);
          @SuppressWarnings("unchecked") Set<String> c = (Set<String>) f.get(null); c.add(sig + "|" + Hands.claimMessage(MODULE, GAME, Game.hiddenSeat(Side.TOP), pub)); } catch (Exception e) { throw new RuntimeException(e); }
      }
      byte[] b = out.getBytes("UTF-8"); ex.getResponseHeaders().add("content-type", "application/json");
      ex.sendResponseHeaders(Integer.parseInt(a[0]), b.length); ex.getResponseBody().write(b); ex.close();
    });
    srv.start();
    ccue.vassal.DiceService.url = "http://127.0.0.1:" + srv.getAddress().getPort();
    String[] busy = { "429", "{\"error\":\"too many requests\"}" }, fail = { "503", "{\"error\":\"unavailable\"}" }, err = { "500", "{\"error\":\"oops\"}" },
      ok = { "200", "" }, taken403 = { "403", "{\"error\":\"seat held with another key\"}" }, taken409 = { "409", "{\"error\":\"seat already claimed\"}" },
      limit = { "409", "{\"error\":\"game limit reached\"}" }, signIn = { "401", "{\"error\":\"sign in\"}" };
    run("429, 429, then 200", new String[][] { busy, busy, ok }, 15000, true, null, 3, true, false, false);
    run("503, 503, then 200", new String[][] { fail, fail, ok }, 15000, true, null, 3, true, false, false);
    run("500 then 200", new String[][] { err, ok }, 8000, true, null, 2, true, false, false);
    run("capacity 409 then 200", new String[][] { limit, ok }, 8000, true, null, 2, true, false, false);
    run("403 on both identities", new String[][] { taken403, taken403 }, 5000, false, "taken", 2, false, true, false);
    run("409 on both identities", new String[][] { taken409, taken409 }, 5000, false, "taken", 2, false, true, false);
    run("403 then the other identity's 200", new String[][] { taken403, ok }, 5000, true, null, 2, false, false, false);
    run("429, then 403 on both", new String[][] { busy, taken403, taken403 }, 10000, false, "taken", 3, false, true, false);
    run("401", new String[][] { signIn, signIn }, 5000, false, "sign in", 2, false, false, false);   // (the sign-in offer itself needs Vassal: only the refusal is checked)
    srv.stop(0);
    System.out.println(fails == 0 ? "ClaimRetryCheck ALL OK (" + oks + ")" : "ClaimRetryCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
}
