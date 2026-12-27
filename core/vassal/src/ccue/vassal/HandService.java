package ccue.vassal;

import ccue.engine.Fair;
import ccue.engine.Hands;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client of the fair play service's hidden hands (service 0.3.0, src/hands.js; docs/fair-play.md, "Hidden hands"). The
 * service is the dealer: it keeps the deck and sends each card locked to its seat ({@link Hands}). Every call here
 * blocks on the network, so callers run it off the UI thread, as they do {@link DiceService#roll}.
 *
 * <p>Numbers: deals run 1, 2, 3 ... per game, each bound to one action hash, like rolls; an undone deal's number stays
 * used, and {@link #deal} moves on to the number the service expects.
 */
public final class HandService {
  private HandService() {}
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  /** A seat in the game: its name, its army, and whether VarRobot plays it on a player's computer. */
  public static final class Seat { public final String seat, army; public final boolean bot;
    public Seat(String seat, String army, boolean bot) { this.seat = seat; this.army = army; this.bot = bot; } }
  /** A deal as the service answered it. */
  public static final class Deal { public int d, left; public String seat, sig; public List<Hands.Slot> cards = new ArrayList<>(); public boolean repeat; }
  /** A seat's claim (or new key): its signed public key and the cards it holds, locked to it. */
  public static final class Claim { public String seat, pub, sig; public List<Hands.Slot> held = new ArrayList<>(); }

  /** Registers a game (made with {@link DiceService#newGame}) for hidden hands: its deck (card names, public) and seats. */
  public static void register(String game, List<String> deck, List<Seat> seats) throws Exception {
    StringBuilder b = new StringBuilder("{\"deck\":[");
    for (int i = 0; i < deck.size(); i++) { if (i > 0) b.append(','); b.append(q(deck.get(i))); }
    b.append("],\"seats\":[");
    for (int i = 0; i < seats.size(); i++) { Seat s = seats.get(i); if (i > 0) b.append(','); b.append("{\"seat\":").append(q(s.seat)).append(",\"army\":").append(q(s.army)).append(s.bot ? ",\"bot\":true" : "").append('}'); }
    post("/games/" + game + "/hands", b.append("]}").toString());
  }

  /** Claims a seat with its key. The first claim wins; another computer's claim on the seat is refused (409). */
  public static Claim claim(String game, String seat, Hands.SeatKey key) throws Exception {
    return claimOf(post("/games/" + game + "/hands/claim", "{\"seat\":" + q(seat) + ",\"pub\":" + q(key.pub) + ",\"tokenHash\":" + q(key.tokenHash) + "}"));
  }

  /** Deals count cards to a seat for an action, numbered d (moved on to the service's next number after an undo). */
  public static Deal deal(String game, int d, String actionHash, String seat, int count) throws Exception {
    String hash = actionHash.toLowerCase();
    for (int tries = 0; ; ) {
      try {
        String body = post("/games/" + game + "/hands/deal", "{\"d\":" + d + ",\"actionHash\":" + q(hash) + ",\"seat\":" + q(seat) + ",\"count\":" + count + "}");
        Deal r = new Deal();
        r.d = Integer.parseInt(field(body, "d")); r.seat = field(body, "seat"); r.sig = field(body, "sig"); r.left = Integer.parseInt(field(body, "left"));
        r.cards = slots(body, "cards"); r.repeat = body.contains("\"repeat\":true");
        return r;
      } catch (DiceService.Refused e) {
        if (e.status == 429 && tries++ < 4) { Thread.sleep(3000L * tries); continue; }
        Matcher m = Pattern.compile("expected deal (\\d+)").matcher(String.valueOf(e.getMessage()));
        if (e.status == 409 && m.find() && tries++ < 2) { d = Integer.parseInt(m.group(1)); continue; }
        // the number was used by an action since undone: carry on from the last deal the service made
        if (e.status == 409 && String.valueOf(e.getMessage()).contains("different action") && tries++ < 2) { d = lastDeal(game) + 1; continue; }
        throw e;
      }
    }
  }

  /** The highest deal number the service has made for a game (from its public record), or 0. */
  public static int lastDeal(String game) throws Exception {
    int max = 0; Matcher m = Pattern.compile("\"d\":(\\d+)").matcher(record(game));
    while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
    return max;
  }
  /** The seat's cards held now, freshly locked to its key (a reload, another computer). */
  public static List<Hands.Slot> held(String game, String seat) throws Exception {
    return slots(get("/games/" + game + "/hands/seat/" + seat), "held");
  }
  /** Reveals card k for a rule that needs a card nobody has played (logged on the audit page). */
  public static Hands.Card reveal(String game, int k, String actionHash, String reason) throws Exception {
    String b = post("/games/" + game + "/hands/reveal", "{\"k\":" + k + ",\"actionHash\":" + q(actionHash.toLowerCase()) + ",\"reason\":" + q(reason.length() > 80 ? reason.substring(0, 80) : reason) + "}");
    return new Hands.Card(Integer.parseInt(field(b, "k")), field(b, "card"), field(b, "salt"));
  }
  /** Returns played or revealed cards to the deck (a reshuffle). */
  public static void giveBack(String game, String actionHash, List<Hands.Card> cards) throws Exception {
    StringBuilder b = new StringBuilder("{\"actionHash\":" + q(actionHash.toLowerCase()) + ",\"cards\":[");
    for (int i = 0; i < cards.size(); i++) { Hands.Card c = cards.get(i); if (i > 0) b.append(','); b.append("{\"k\":").append(c.k).append(",\"card\":").append(q(c.card)).append(",\"salt\":").append(q(c.salt)).append('}'); }
    post("/games/" + game + "/hands/return", b.append("]}").toString());
  }
  /** A new key for a seat (CiC handover, a lost key), approved by the seat itself or by a seat of another army. */
  public static Claim relock(String game, String seat, Hands.SeatKey newKey, String approverSeat, Hands.SeatKey approver) throws Exception {
    return claimOf(post("/games/" + game + "/hands/relock", "{\"seat\":" + q(seat) + ",\"pub\":" + q(newKey.pub) + ",\"tokenHash\":" + q(newKey.tokenHash)
        + ",\"approver\":{\"seat\":" + q(approverSeat) + ",\"token\":" + q(approver.token) + "}}"));
  }
  /** End game for this seat. True once seats of two armies have pressed it: every card is then published. */
  public static boolean finish(String game, String seat, Hands.SeatKey key) throws Exception {
    return post("/games/" + game + "/hands/finish", "{\"seat\":" + q(seat) + ",\"token\":" + q(key.token) + "}").contains("\"finished\":true");
  }
  /** The public record (JSON): deals and fingerprints during the game, every card and salt once it is over. */
  public static String record(String game) throws Exception { return get("/games/" + game + "/hands"); }
  /** The published cards of a finished game, or an empty list while it is in progress. */
  public static List<Hands.Card> published(String game) throws Exception {
    List<Hands.Card> out = new ArrayList<>();
    Matcher m = Pattern.compile("\\{\"k\":(\\d+),[^{}]*?\"card\":\"([^\"]*)\",\"salt\":\"([^\"]*)\"[^{}]*\\}").matcher(record(game));
    while (m.find()) out.add(new Hands.Card(Integer.parseInt(m.group(1)), m.group(2), m.group(3)));
    return out;
  }

  // ---------------------------------------------------------------- plumbing (as DiceService)

  private static String base() { return DiceService.url.replaceAll("/+$", ""); }
  private static String post(String path, String body) throws Exception {
    return check(HTTP.send(HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofSeconds(10)).header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString()));
  }
  private static String get(String path) throws Exception {
    return check(HTTP.send(HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString()));
  }
  private static String check(HttpResponse<String> res) throws DiceService.Refused {
    if (res.statusCode() != 200 && res.statusCode() != 201) {
      Matcher m = Pattern.compile("\"error\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(res.body());
      throw new DiceService.Refused(res.statusCode(), m.find() ? m.group(1) : res.body());
    }
    return res.body();
  }
  private static Claim claimOf(String body) {
    Claim c = new Claim(); c.seat = field(body, "seat"); c.pub = field(body, "pub"); c.sig = field(body, "sig"); c.held = slots(body, "held"); return c;
  }
  private static String field(String json, String name) {
    Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|(-?\\d+))").matcher(json);
    if (!m.find()) throw new IllegalStateException("hand service: no " + name);
    return m.group(2) != null ? m.group(2) : m.group(3);
  }
  /** The slots in the named array: [{"k":1,"fp":"..","locked":".."|null}, ...]. */
  static List<Hands.Slot> slots(String json, String name) {
    List<Hands.Slot> out = new ArrayList<>();
    int at = json.indexOf("\"" + name + "\":[");
    if (at < 0) return out;
    int end = json.indexOf(']', at);
    Matcher m = Pattern.compile("\\{\"k\":(\\d+),\"fp\":\"([0-9a-f]{64})\",\"locked\":(null|\"([A-Za-z0-9+/=]+)\")\\}").matcher(json.substring(at, end + 1));
    while (m.find()) out.add(new Hands.Slot(Integer.parseInt(m.group(1)), m.group(2), m.group(4)));
    return out;
  }
  private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
  /** The fair play service's module label, for the lock contexts. */
  public static String module() { return Fair.SERVICE_MODULE; }
}
