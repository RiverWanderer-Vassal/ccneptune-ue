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
 * Client of the fair play service's hidden hands (service 0.6.65, src/hands.js; docs/fair-play.md, "Hidden hands"). The
 * service is the dealer: it keeps the deck and sends each card locked to its seat ({@link Hands}). Every call here
 * blocks on the network, so callers run it off the UI thread, as they do {@link DiceService#roll}.
 *
 * <p>Every call but a claim says who asks ({@link Caller}) in a game registered with proof. Numbers: the service numbers
 * the deals 1, 2, 3 ... per game; a deal nobody used leaves a gap every computer sees.
 */
public final class HandService {
  private HandService() {}
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  /** A seat in the game: its name, its army, and whether Varrobot plays it on a player's computer. */
  public static final class Seat { public final String seat, army; public final boolean bot;
    public Seat(String seat, String army, boolean bot) { this.seat = seat; this.army = army; this.bot = bot; } }
  /** A deal as the service answered it. */
  public static final class Deal { public int d, left; public String seat, sig; public List<Hands.Slot> cards = new ArrayList<>(); public boolean repeat;
    /** A deal shown at once (a rule's choice card, service 0.6.74): each card with its salt, else empty. */ public List<Hands.Card> shown = new ArrayList<>();
    /** What is new in the record, when it was asked for ({@link HandWatch#hear}), or null. */ public String news; }
  /** A seat's claim (or new key): its signed public key and the cards it holds, locked to it. */
  public static final class Claim { public String seat, pub, sig; public List<Hands.Slot> held = new ArrayList<>(); }

  /** Who asks: a seat of the game with its token, or the computer that starts it (the opening deals only). */
  public static final class Caller {
    final String asker, token;
    private Caller(String asker, String token) { this.asker = asker; this.token = token; }
    public static Caller seat(String seat, Hands.SeatKey key) { return new Caller(seat, key.token); }
    /** The computer that registered the game, with the token it made for it ({@link #newStarter}). */
    public static Caller starter(String token) { return new Caller("!start", token); }
    private String json() { return ",\"asker\":" + q(asker) + ",\"token\":" + q(token); }
  }
  /** A fresh starter token: 32 random bytes, kept in memory by the computer that starts the game until it is dealt. */
  public static String newStarter() { byte[] b = new byte[32]; new java.security.SecureRandom().nextBytes(b); return Fair.hex(b); }

  /** Registers a game (made with {@link DiceService#newGame}) for hidden hands: its deck (card names, public) and seats,
   *  with proof of who asks for every later call (service 0.6.65; the C&C UE modules can register no other way).
   *  starter: {@link #newStarter}; main: the game whose room and invitations say who sits where, when this one is a
   *  second deck of it, else null. */
  public static void register(String game, List<String> deck, List<Seat> seats, String starter, String main) throws Exception {
    register(game, deck, seats, ",\"v\":2,\"starter\":" + q(Hands.sha256(starter)) + (main == null ? "" : ",\"main\":" + q(main)));
  }
  /** The same, with every card tied to the dice (service 0.6.72; docs/fair-play.md rule 13). True when the service does it:
   *  the game then notes it in its start options, asks for every deal with the number of the last roll it has used, and
   *  checks deals with it. False from an older service: the game is played as before. */
  public static boolean registerByRoll(String game, List<String> deck, List<Seat> seats, String starter, String main) throws Exception {
    return register(game, deck, seats, ",\"v\":2,\"rolls\":true,\"starter\":" + q(Hands.sha256(starter)) + (main == null ? "" : ",\"main\":" + q(main))).contains("\"rolls\":true");
  }
  /** What a registration with card rules gave: whether every card is tied to the dice, and the rules' face-up cards. */
  public static final class Registered {
    public boolean rolls;
    /** The rules' cards dealt face up at registration (deal 0), checked against the rules and the service's signature. */
    public List<Hands.FaceUp> faceUp = new ArrayList<>();
    public String sig;
  }
  /** Registers a game with proof, as {@link #register(String, List, List, String, String)} or {@link #registerByRoll}
   *  when byRoll, together with its scenario's card rules (service 0.6.73, core v0.222.0; docs/fair-play.md rule 13), fixed now and
   *  never named again. null or empty rules register as before. Throws when the service gives cards or a signature
   *  the rules do not explain, or when it does not know card rules (an older service): the game is then played
   *  without hidden hands, never with the rules' cards open. */
  public static Registered register(String game, List<String> deck, List<Seat> seats, String starter, String main, boolean byRoll, Hands.Rules rules) throws Exception {
    boolean with = rules != null && !rules.isEmpty();
    String body = register(game, deck, seats, ",\"v\":2" + (byRoll ? ",\"rolls\":true" : "") + ",\"starter\":" + q(Hands.sha256(starter))
        + (main == null ? "" : ",\"main\":" + q(main)) + (with ? ",\"rules\":" + rulesJson(rules) : ""));
    Registered r = new Registered(); r.rolls = body.contains("\"rolls\":true");
    if (!with) return r;
    int at = body.indexOf("\"rules\":{");
    if (at < 0) throw new IllegalStateException("hand service: card rules not served");
    String part = body.substring(at);
    Matcher m = Pattern.compile("\\{\"k\":(\\d+),\"seat\":\"((?:[^\"\\\\]|\\\\.)*)\",\"card\":\"((?:[^\"\\\\]|\\\\.)*)\",\"salt\":\"([A-Za-z0-9+/=]+)\",\"fp\":\"([0-9a-f]{64})\"\\}").matcher(part);
    while (m.find()) r.faceUp.add(new Hands.FaceUp(Integer.parseInt(m.group(1)), unq(m.group(2)), unq(m.group(3)), m.group(4), m.group(5)));
    Matcher sg = Pattern.compile("\"sig\"\\s*:\\s*\"([A-Za-z0-9+/=]+)\"").matcher(part);
    r.sig = sg.find() ? sg.group(1) : null;
    if (!Hands.rulesSigned(module(), game, rules, r.faceUp, r.sig)) throw new IllegalStateException("hand service: card rules do not check out");
    return r;
  }
  static String rulesJson(Hands.Rules r) {
    StringBuilder b = new StringBuilder("{\"fp\":").append(q(r.fp)).append(",\"faceUp\":[");
    for (int i = 0; i < r.faceUp.size(); i++) { if (i > 0) b.append(','); b.append("{\"seat\":").append(q(r.faceUp.get(i)[0])).append(",\"card\":").append(q(r.faceUp.get(i)[1])).append(",\"when\":\"start\"}"); }
    for (int i = 0; i < r.choice.size(); i++) { if (i > 0 || !r.faceUp.isEmpty()) b.append(','); b.append("{\"seat\":").append(q(r.choice.get(i)[0])).append(",\"card\":").append(q(r.choice.get(i)[1])).append(",\"when\":\"choice\"}"); }   // rule steps (service 0.6.74): taken at the rule's moment
    b.append("],\"out\":[");
    for (int i = 0; i < r.out.size(); i++) { if (i > 0) b.append(','); b.append(q(r.out.get(i))); }
    b.append("],\"notOpening\":[");
    for (int i = 0; i < r.notOpening.size(); i++) { if (i > 0) b.append(','); b.append("{\"seat\":").append(q(r.notOpening.get(i)[0])).append(",\"card\":").append(q(r.notOpening.get(i)[1])).append('}'); }
    return b.append("]").append(r.newHands > 0 ? ",\"newHands\":" + r.newHands : "").append("}").toString();
  }
  private static String unq(String s) { return s.replace("\\\"", "\"").replace("\\\\", "\\"); }
  /** Registers a game without proof (modules the service still allows it for). */
  public static void register(String game, List<String> deck, List<Seat> seats) throws Exception { register(game, deck, seats, ""); }
  private static String register(String game, List<String> deck, List<Seat> seats, String more) throws Exception {
    StringBuilder b = new StringBuilder("{\"deck\":[");
    for (int i = 0; i < deck.size(); i++) { if (i > 0) b.append(','); b.append(q(deck.get(i))); }
    b.append("],\"seats\":[");
    for (int i = 0; i < seats.size(); i++) { Seat s = seats.get(i); if (i > 0) b.append(','); b.append("{\"seat\":").append(q(s.seat)).append(",\"army\":").append(q(s.army)).append(s.bot ? ",\"bot\":true" : "").append('}'); }
    return post("/games/" + game + "/hands", b.append("]").append(more).append("}").toString());
  }

  /** Claims a seat with its key. The first claim wins; another computer's claim on the seat is refused (409). Signed in with
   *  Discord, the player's secret goes with it: a seat taken in the game's room or offered by invitation is that player's
   *  alone (403 for anyone else), who also takes it back from whoever claimed it first. */
  public static Claim claim(String game, String seat, Hands.SeatKey key) throws Exception {
    return claimOf(post("/games/" + game + "/hands/claim", "{\"seat\":" + q(seat) + ",\"pub\":" + q(key.pub) + ",\"tokenHash\":" + q(key.tokenHash) + playerJson() + "}"));
  }
  private static String playerJson() {
    String p = null; try { p = DiceService.player.get(); } catch (RuntimeException ignored) { }
    return p == null ? "" : ",\"player\":" + q(p);
  }

  /** Deals count cards to a seat for an action made at a place in the game ({@link Hands#nextPlace}), from the deck less
   *  the deals used so far plus the cards given back ({@link Hands#numberText}). The service gives the number; the same
   *  request again brings the same deal. */
  public static Deal deal(String game, String place, String actionHash, String seat, int count, String used, String back, Caller by) throws Exception {
    return deal(game, place, actionHash, seat, count, used, back, -1, -1, by);
  }
  /** The same in a game registered with {@link #registerByRoll}: rolls, the number of the last roll the game has used (0:
   *  none; negative: a game not tied to the dice). since: the last event {@link HandWatch} has heard of, so the reply
   *  brings what is new ({@link Deal#news}); negative: not asked for. */
  public static Deal deal(String game, String place, String actionHash, String seat, int count, String used, String back, int rolls, int since, Caller by) throws Exception {
    return deal(game, place, actionHash, seat, count, used, back, rolls, since, false, by);
  }
  /** The same; fresh: a later new hand of the seat, dealt without its notOpening cards (service 0.6.74, rules' newHands;
   *  signed with {@link Hands#FRESH} after it). */
  public static Deal deal(String game, String place, String actionHash, String seat, int count, String used, String back, int rolls, int since, boolean fresh, Caller by) throws Exception {
    return dealTo("/deal", "{\"place\":" + q(place) + ",\"actionHash\":" + q(actionHash.toLowerCase()) + ",\"seat\":" + q(seat) + ",\"count\":" + count
        + ",\"used\":" + q(used) + ",\"back\":" + q(back) + (rolls < 0 ? "" : ",\"rolls\":" + rolls) + (since < 0 ? "" : ",\"since\":" + since) + (fresh ? ",\"fresh\":true" : "") + by.json() + "}", game);
  }
  /** A rule's choice card (service 0.6.74, the rules' choice list, entry i), asked for once by the seat it names at the
   *  rule's moment: the next deal of the game's line, one card, that card from the deck as it is then, shown at once
   *  ({@link Deal#shown}) and signed with {@link Hands#choiceEnding} after it. */
  public static Deal choice(String game, int i, String place, String actionHash, String used, String back, int rolls, int since, Caller by) throws Exception {
    return dealTo("/choice", "{\"i\":" + i + ",\"place\":" + q(place) + ",\"actionHash\":" + q(actionHash.toLowerCase())
        + ",\"used\":" + q(used) + ",\"back\":" + q(back) + (rolls < 0 ? "" : ",\"rolls\":" + rolls) + (since < 0 ? "" : ",\"since\":" + since) + by.json() + "}", game);
  }
  private static Deal dealTo(String path, String json, String game) throws Exception {
    for (int tries = 0; ; ) {
      try { return dealOf(post("/games/" + game + "/hands" + path, json)); }
      catch (DiceService.Refused e) { if (e.status == 429 && tries++ < 4) { Thread.sleep(3000L * tries); continue; } throw e; }
    }
  }
  /** A card the seat holds given back to the deck unseen (service 0.6.74; which card, the game's dice decide): the
   *  service's signature ({@link Hands#putBackMessage}). */
  public static String putBack(String game, int k, String actionHash, Caller by) throws Exception {
    return field(post("/games/" + game + "/hands/putback", "{\"k\":" + k + ",\"actionHash\":" + q(actionHash.toLowerCase()) + by.json() + "}"), "sig");
  }
  static Deal dealOf(String body) {
    Deal r = new Deal(); int n = body.indexOf(",\"news\":{"); if (n >= 0) { r.news = body.substring(n + 1); body = body.substring(0, n) + "}"; }
    r.d = Integer.parseInt(field(body, "d")); r.seat = field(body, "seat"); r.sig = field(body, "sig"); r.left = Integer.parseInt(field(body, "left"));
    r.cards = slots(body, "cards"); r.repeat = body.contains("\"repeat\":true");
    int c = body.indexOf("\"cards\":["); if (c >= 0) {   // a deal shown at once: each card's name and salt too
      Matcher m = Pattern.compile("\\{\"k\":(\\d+),\"fp\":\"[0-9a-f]{64}\",\"locked\":null,\"card\":\"((?:[^\"\\\\]|\\\\.)*)\",\"salt\":\"([A-Za-z0-9+/=]+)\"\\}").matcher(body.substring(c, body.indexOf(']', c) + 1));
      while (m.find()) r.shown.add(new Hands.Card(Integer.parseInt(m.group(1)), m.group(2), m.group(3)));
    }
    return r;
  }
  /** Deals in a game registered without proof: count cards to a seat for an action, numbered d (moved on to the service's next number after an undo). */
  public static Deal deal(String game, int d, String actionHash, String seat, int count) throws Exception {
    String hash = actionHash.toLowerCase();
    for (int tries = 0; ; ) {
      try {
        return dealOf(post("/games/" + game + "/hands/deal", "{\"d\":" + d + ",\"actionHash\":" + q(hash) + ",\"seat\":" + q(seat) + ",\"count\":" + count + "}"));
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
  public static Hands.Card reveal(String game, int k, String actionHash, String reason) throws Exception { return reveal(game, k, actionHash, reason, null); }
  /** The same, by: who asks (null only in a game registered without proof). The record names them. */
  public static Hands.Card reveal(String game, int k, String actionHash, String reason, Caller by) throws Exception {
    String b = post("/games/" + game + "/hands/reveal", "{\"k\":" + k + ",\"actionHash\":" + q(actionHash.toLowerCase()) + ",\"reason\":" + q(reason.length() > 80 ? reason.substring(0, 80) : reason) + (by == null ? "" : by.json()) + "}");
    return new Hands.Card(Integer.parseInt(field(b, "k")), field(b, "card"), field(b, "salt"));
  }
  /** Returns played or revealed cards to the deck (a reshuffle). */
  public static void giveBack(String game, String actionHash, List<Hands.Card> cards) throws Exception { giveBack(game, actionHash, cards, null); }
  public static void giveBack(String game, String actionHash, List<Hands.Card> cards, Caller by) throws Exception {
    StringBuilder b = new StringBuilder("{\"actionHash\":" + q(actionHash.toLowerCase()) + ",\"cards\":[");
    for (int i = 0; i < cards.size(); i++) { Hands.Card c = cards.get(i); if (i > 0) b.append(','); b.append("{\"k\":").append(c.k).append(",\"card\":").append(q(c.card)).append(",\"salt\":").append(q(c.salt)).append('}'); }
    post("/games/" + game + "/hands/return", b.append("]").append(by == null ? "" : by.json()).append("}").toString());
  }
  /** A held card handed to another seat of its side, asked by the seat that holds it: the card's fingerprint for its new
   *  seat, signed ({@link Hands#passMessage}); the new seat's computer fetches it with {@link #held}. */
  public static final class Pass { public int k; public String from, to, fp, sig; }
  public static Pass pass(String game, int k, String to, String actionHash, Caller by) throws Exception {
    String b = post("/games/" + game + "/hands/pass", "{\"k\":" + k + ",\"to\":" + q(to) + ",\"actionHash\":" + q(actionHash.toLowerCase()) + (by == null ? "" : by.json()) + "}");
    Pass p = new Pass(); p.k = Integer.parseInt(field(b, "k")); p.from = field(b, "from"); p.to = field(b, "to"); p.fp = field(b, "fp"); p.sig = field(b, "sig"); return p;
  }
  /** A new key for a seat (CiC handover, a lost key), approved by the seat itself, or by a seat of another army when the
   *  seat's own signed-in player asks. */
  public static Claim relock(String game, String seat, Hands.SeatKey newKey, String approverSeat, Hands.SeatKey approver) throws Exception {
    return claimOf(post("/games/" + game + "/hands/relock", "{\"seat\":" + q(seat) + ",\"pub\":" + q(newKey.pub) + ",\"tokenHash\":" + q(newKey.tokenHash)
        + playerJson() + ",\"approver\":{\"seat\":" + q(approverSeat) + ",\"token\":" + q(approver.token) + "}}"));
  }
  /** This player leaves the seat (Vassal's Retire, or another side chosen in the module) for the next signed-in player who
   *  claims it, who gets its cards (service 0.6.72). Only the computer that holds the seat can: a seat whose player is
   *  merely away can't be taken over (Mark, 31 Dec 2026). An older service refuses (404): the seat stays theirs. */
  public static void release(String game, String seat, Hands.SeatKey key) throws Exception {
    post("/games/" + game + "/hands/release", "{\"seat\":" + q(seat) + ",\"token\":" + q(key.token) + "}");
  }
  /** End game for this seat. True once seats of two armies have pressed it: every card is then published. */
  public static boolean finish(String game, String seat, Hands.SeatKey key) throws Exception {
    return post("/games/" + game + "/hands/finish", "{\"seat\":" + q(seat) + ",\"token\":" + q(key.token) + "}").contains("\"finished\":true");
  }
  /** The public record (JSON): deals and fingerprints during the game, every card and salt once it is over. */
  public static String record(String game) throws Exception { return get("/games/" + game + "/hands"); }
  /** What is new in the record since event number since, for {@link HandWatch#hear}: a few rows where the record is a row
   *  a card. From 0 it lists the deck too. (An older service answers with the whole record, which reads the same.) */
  public static String news(String game, int since) throws Exception { return get("/games/" + game + "/hands?since=" + Math.max(0, since)); }
  /** The published cards of a finished game, or an empty list while it is in progress (its record lists the cards shown
   *  so far, which are not the whole deal: a game that took them for it would record a part of the hands as all). */
  public static List<Hands.Card> published(String game) throws Exception {
    List<Hands.Card> out = new ArrayList<>(); String record = record(game);
    if (!Pattern.compile("\"finished\"\\s*:\\s*\"").matcher(record).find()) return out;   // null until the game is over
    Matcher m = Pattern.compile("\\{\"k\":(\\d+),[^{}]*?\"card\":\"([^\"]*)\",\"salt\":\"([^\"]*)\"[^{}]*\\}").matcher(record);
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
    Matcher m = Pattern.compile("\\{\"k\":(\\d+),\"fp\":\"([0-9a-f]{64})\",\"locked\":(null|\"([A-Za-z0-9+/=]+)\")[,}]").matcher(json.substring(at, end + 1));
    while (m.find()) out.add(new Hands.Slot(Integer.parseInt(m.group(1)), m.group(2), m.group(4)));
    return out;
  }
  private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
  /** The fair play service's module label, for the lock contexts. */
  public static String module() { return Fair.SERVICE_MODULE; }
}
