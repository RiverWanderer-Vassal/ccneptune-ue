package ccue.vassal;

import ccue.engine.Fair;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client of the commandsandcolors dice service (https://dice.commandsandcolors.workers.dev, repository
 * RiverWanderer-Vassal/fairplay-service): game ids, and a signed seed for each action that rolls or draws.
 * POST /games {module, label, secret?} -> {gameId}; POST /games/{id}/rolls {n, actionHash} -> {n, seed, sig};
 * GET /games/{id}/audit (?format=json). Numbers run 1, 2, 3 ... per game and each is bound to one action.
 */
public final class DiceService {
  private DiceService() {}
  /** The service's address: a VASSAL preference, or -Dccue.diceUrl for tests. The only place the address is written. */
  /** The service's address (Mark's Cloudflare account). Released modules use it, so it stays; a game's preference may
   *  default to it and change {@link #url} should the service ever move. */
  public static final String HOME = "https://dice.commandsandcolors.workers.dev";
  public static String url = System.getProperty("ccue.diceUrl", HOME);
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public static final class Roll { public int n; public String seed, sig; }
  /** A refusal the module must handle (status and the service's message). */
  public static final class Refused extends Exception {
    public final int status; public Refused(int status, String msg) { super(msg); this.status = status; }
    /** Capacity limits: none of these is cheating; the action may be rolled here, unsecured. Includes the daily shares
     *  per address (service 0.6.16: 429 "... today; try again tomorrow"), which waiting a few seconds does not lift. */
    public boolean capacity() { return status == 503 || (status == 409 && msg().contains("limit")) || daily(); }
    /** A daily share used up (429 that names today): not retried, rolled here. */
    public boolean daily() { return status == 429 && msg().contains("today"); }
    /** The module's games need a player signed in with Discord (service REQUIRE_SIGNIN, 0.6.15): offer the sign-in. */
    public boolean signIn() { return status == 401; }
    /** The player's Discord account is banned from the games server, so from Fair Play (Mark bans in Discord). */
    public boolean banned() { return status == 403 && msg().toLowerCase().contains("banned"); }
    private String msg() { return String.valueOf(getMessage()); }
  }

  /**
   * The player's secret for the service (the one /players/* take: {@link AccountIdentity#serviceSecret} of the account
   * identity), sent with a new game when the player is signed in with Discord so the service knows who started it
   * (fairplay-service 0.6.15, Mark 13 Dec 2026: sign-in and bans). Null when not signed in: nothing is sent. Never the
   * Vassal password. Replaceable for tests.
   */
  public static volatile Supplier<String> player = () -> {
    try { AccountIdentity a = AccountIdentity.get(); return a.signedIn() ? AccountIdentity.serviceSecret(a.account()) : null; }
    catch (Throwable t) { return null; }
  };

  private static String base() { return url.replaceAll("/+$", ""); }
  private static HttpResponse<String> send(HttpRequest.Builder b) throws Exception {
    return HTTP.send(b.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
  }
  private static String post(String path, String body) throws Exception {
    HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create(base() + path)).header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)));
    if (res.statusCode() != 200 && res.statusCode() != 201) throw new Refused(res.statusCode(), error(res.body()));
    return res.body();
  }
  private static String error(String json) { try { return field(json, "error"); } catch (RuntimeException e) { return json; } }
  private static String field(String json, String name) {
    Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|(-?\\d+))").matcher(json);
    if (!m.find()) throw new IllegalStateException("dice service: no " + name);
    return m.group(2) != null ? m.group(2) : m.group(3);
  }
  private static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

  /**
   * A new game (the label, up to 200 characters, is shown on the audit page). Signed in with Discord, the player's
   * secret goes with it ({@link #player}). Refused: {@link Refused#signIn} (the module needs sign-in), {@link
   * Refused#banned}, {@link Refused#capacity}; the caller starts the game without the service, as when it is down.
   */
  public static String newGame(String label) throws Exception { return newGame(label, false); }
  /** solo: one player, or a player against the computer. The service then asks for no sign-in (fairplay-service 0.6.71;
   *  Mark, 31 Dec 2026: sign-in is mandatory "except for solo"); such a game can't take a second player there. */
  public static String newGame(String label, boolean solo) throws Exception {
    String l = label.length() > 200 ? label.substring(0, 200) : label;
    String secret = null;
    try { secret = player.get(); } catch (RuntimeException ignored) { }
    return field(post("/games", "{\"module\":\"" + Fair.SERVICE_MODULE + "\",\"label\":" + quote(l)
        + (secret != null && secret.matches("[0-9a-f]{32,128}") ? ",\"secret\":" + quote(secret) : "") + (solo ? ",\"solo\":true" : "") + "}"), "gameId");
  }

  /**
   * The signed seed for an action: number n if the service agrees it is next, otherwise the number it expects (after an
   * undo the numbers the undone actions took are used up; the session's own record of issued numbers finds it first). Rate limits are waited out and retried with the same number
   * (nothing is used up). Throws Refused for anything else.
   */
  public static Roll roll(String game, int n, String hash) throws Exception {
    hash = hash.toLowerCase();
    // After an undo the module's number is behind the service's. The numbers this session has been issued tell the next
    // free one directly, so the usual case needs no refusal (409) and no audit lookup (cc-ue-core #42). A repeat of an
    // issued number for the same action is still sent as it is: the service answers it with the same seed.
    Map<Integer, String> mine = issued.get(game);
    if (mine != null && !mine.isEmpty()) {
      int last = mine.keySet().stream().mapToInt(Integer::intValue).max().getAsInt();
      if (n <= last && !hash.equals(mine.get(n))) n = last + 1;
    }
    int tries = 0;
    while (true) {
      try {
        String b = post("/games/" + game + "/rolls", "{\"n\":" + n + ",\"actionHash\":\"" + hash + "\"}");
        Roll r = new Roll(); r.n = Integer.parseInt(field(b, "n")); r.seed = field(b, "seed"); r.sig = field(b, "sig");
        issued.computeIfAbsent(game, g -> new ConcurrentHashMap<>()).put(r.n, hash);
        return r;
      } catch (Refused e) {
        if (e.status == 429 && !e.daily() && tries++ < 4) { Thread.sleep(3000L * tries); continue; }
        if (e.status == 409 && !e.capacity() && tries++ < 2) {
          // the number is behind (actions undone after their roll): ask the audit record for the last number issued
          int last = lastIssued(game);
          if (last + 1 != n) { n = last + 1; continue; }
        }
        throw e;
      }
    }
  }
  /** Numbers issued to this session, per game, with the action hash each was issued for. */
  private static final Map<String, Map<Integer, String>> issued = new ConcurrentHashMap<>();

  /** The highest number the service has issued for a game (from its audit record), or 0. */
  public static int lastIssued(String game) throws Exception {
    HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create(base() + "/games/" + game + "/audit?format=json")).GET());
    if (res.statusCode() != 200) throw new Refused(res.statusCode(), error(res.body()));
    int max = 0;
    Matcher m = Pattern.compile("\\{[^{}]*\"n\"\\s*:\\s*(\\d+)[^{}]*\"outcome\"\\s*:\\s*\"issued\"[^{}]*\\}").matcher(res.body());
    while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
    return max;
  }
  /** The audit page of a game (every request, refusals highlighted), for tournament directors. */
  public static String auditUrl(String game) { return base() + "/games/" + game + "/audit"; }
}
