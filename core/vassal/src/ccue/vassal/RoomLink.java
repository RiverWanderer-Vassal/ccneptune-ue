package ccue.vassal;

import ccue.engine.Fair;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Client of a shared game room (fair play service 0.4.0, src/rooms.js; scope doc "Shared UE game rooms", Mark's go of
 * 7 Dec 2026). One room per game, keyed by the dice game id ({@link DiceService#newGame}), holds the game's one true
 * action list. The rules run here: the game replays the room's actions through its engine and checks each one, as it
 * does online today. Every call blocks on the network, so callers run it off the UI thread.
 *
 * <p>Play by email on the server: open the game ({@link #state}, {@link #actions}), replay, play your part, sending
 * each action with {@link #send} (n = the room's count + 1) and saying whose decision comes next. No file is swapped.
 *
 * <p>Anticipated moves (Mark, 7 Dec 2026): a draft stays on this computer; only an answer the player confirmed goes to
 * the room ({@link #confirm}), which holds it sealed: nobody else can read it, not the opponent, not an observer. When
 * its decision comes up the room appends it as this seat's action (marked {@link Action#answer}); the mover's
 * computer checks it and may {@link #reject} it. Never in bot games: they stay on one computer and use no room.
 *
 * <p>Seat tokens come from the player's table identity ({@code Identity.secret(PURPOSE)}), never from Vassal's
 * password (fair-play rule 11), so the same player can open the game on another computer.
 */
public final class RoomLink {
  public static final String PURPOSE = "ccroom1";
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public final String game;
  private final String base;

  public RoomLink(String game) { this(DiceService.url, game); }
  public RoomLink(String serviceUrl, String game) {
    if (game == null || !game.matches("[0-9a-f]{32}")) throw new IllegalArgumentException("not a game id");
    this.base = serviceUrl.replaceAll("/+$", "");
    this.game = game;
  }

  // ------------------------------------------------------------ data

  /** Whose decision comes next: a seat, a kind ("turn", "reply", "battleback", "retreat" ... the game's names), the turn. */
  public static final class Awaiting {
    public final String seat, kind, turn;
    public Awaiting(String seat, String kind, String turn) { this.seat = seat; this.kind = kind; this.turn = turn; }
    Map<String, Object> json() { Map<String, Object> m = new LinkedHashMap<>(); m.put("seat", seat); m.put("kind", kind); if (turn != null) m.put("turn", turn); return m; }
    static Awaiting of(Object o) {
      if (!(o instanceof Map)) return null;
      Map<?, ?> m = (Map<?, ?>) o;
      return new Awaiting((String) m.get("seat"), (String) m.get("kind"), m.get("turn") == null ? null : String.valueOf(m.get("turn")));
    }
    @Override public String toString() { return seat + ":" + kind + (turn == null ? "" : "@" + turn); }
  }

  /**
   * An action in the room's list. answer: a released standing answer. assumedFor: an answer the mover assumed for that
   * seat (play by email). pending: not yet confirmed by its owner, so only the players see it. fixed: dice, a draw or
   * a reveal (no take-back).
   */
  public static final class Action {
    public final int n; public final String seat, action, at, assumedFor; public final boolean fixed, answer, pending; public final Awaiting awaiting;
    Action(Map<?, ?> m) {
      n = num(m.get("n")); seat = (String) m.get("seat"); action = (String) m.get("action"); at = (String) m.get("at");
      fixed = Boolean.TRUE.equals(m.get("fixed")); answer = Boolean.TRUE.equals(m.get("answer")); awaiting = Awaiting.of(m.get("awaiting"));
      assumedFor = (String) m.get("assumedFor"); pending = Boolean.TRUE.equals(m.get("pending"));
    }
  }

  /** A seat of the room: its army, the player's name, whether it is claimed and whether its player is connected now. */
  public static final class Seat {
    public final String seat, army, name; public final boolean claimed, live;
    Seat(Map<?, ?> m) { seat = (String) m.get("seat"); army = (String) m.get("army"); name = (String) m.get("name"); claimed = Boolean.TRUE.equals(m.get("claimed")); live = Boolean.TRUE.equals(m.get("live")); }
  }

  /**
   * The room's public state. open is false while the game has no room; removed is true once the service removed it
   * (service 0.5.1, Mark 7 Dec 2026: unjoined rooms after 7 days, others 60 days after their last activity; removedWhy
   * says why). Timers: removeAfter (ISO time), moveDays (0: no move timer), moveDue, timedOutSeat (the seat to move ran
   * out of time: another seat may {@link #end}), and ended (the game was claimed on time: winner, loser, reason).
   */
  public static final class State {
    public boolean open, pending, discordChannel, removed; public String engine, scenario, module, removedWhy, removeAfter, moveDue, timedOutSeat;
    public double moveDays; public Ended ended;
    public int count; public Awaiting awaiting; public List<Seat> seats = new ArrayList<>();
    static State of(Map<?, ?> m) {
      State s = new State();
      s.open = Boolean.TRUE.equals(m.get("room"));
      if (!s.open) return s;
      s.removeAfter = (String) m.get("removeAfter"); s.moveDue = (String) m.get("moveDue");
      s.moveDays = m.get("moveDays") instanceof Number ? ((Number) m.get("moveDays")).doubleValue() : 0;
      if (m.get("timedOut") instanceof Map) s.timedOutSeat = (String) ((Map<?, ?>) m.get("timedOut")).get("seat");
      if (m.get("ended") instanceof Map) s.ended = new Ended((Map<?, ?>) m.get("ended"));
      s.engine = (String) m.get("engine"); s.scenario = (String) m.get("scenario"); s.module = (String) m.get("module");
      s.count = num(m.get("count")); s.awaiting = Awaiting.of(m.get("awaiting")); s.pending = Boolean.TRUE.equals(m.get("pending"));
      s.discordChannel = Boolean.TRUE.equals(m.get("discordChannel"));
      for (Object o : list(m.get("seats"))) s.seats.add(new Seat((Map<?, ?>) o));
      return s;
    }
  }

  /** A game claimed on time: who won, who ran out of time, and the room's sentence for it. */
  public static final class Ended {
    public final String winner, loser, reason, at;
    Ended(Map<?, ?> m) { winner = (String) m.get("winner"); loser = (String) m.get("loser"); reason = (String) m.get("reason"); at = (String) m.get("at"); }
  }

  /** An anticipated move the player confirmed. turn null + standing: until dropped; turn set: lapses when the turn moves on. */
  public static final class Answer {
    public final String id, kind, turn, action; public final boolean standing;
    public Answer(String id, String kind, String turn, String action, boolean standing) { this.id = id; this.kind = kind; this.turn = turn; this.action = action; this.standing = standing; }
    Map<String, Object> json() {
      Map<String, Object> m = new LinkedHashMap<>(); m.put("id", id); m.put("kind", kind); if (turn != null) m.put("turn", turn);
      m.put("action", action); if (standing) m.put("standing", true); return m;
    }
  }

  /** The room's answer to a sent action: the new count, any anticipated moves it released, and whose decision is next. */
  public static final class Sent { public int count; public boolean repeat; public List<Action> released = new ArrayList<>(); public Awaiting awaiting; }

  /** A seat's token and its hash, from the player's root secret and the game. */
  public static final class SeatToken {
    public final String token, hash;
    SeatToken(String token) { this.token = token; this.hash = Fair.hex(Fair.sha(token.getBytes(StandardCharsets.UTF_8))); }
  }

  /** The seat token for this game: HMAC-SHA256 of the game id under the identity's room secret. */
  public static SeatToken token(byte[] root, String game) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(root, "HmacSHA256"));
      return new SeatToken(Fair.hex(mac.doFinal((PURPOSE + "|" + game).getBytes(StandardCharsets.UTF_8))));
    } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  // ------------------------------------------------------------ calls

  /** Opens the room: engine version (a pin: every computer must run it), scenario, seats (seat to army), first to act. */
  public State open(String engine, String scenario, Map<String, String> seats, String first) throws Exception { return open(engine, scenario, seats, first, 0); }

  /** As {@link #open(String, String, Map, String)}, with a move timer of moveDays (up to 30; 0: none). */
  public State open(String engine, String scenario, Map<String, String> seats, String first, double moveDays) throws Exception {
    Map<String, Object> b = new LinkedHashMap<>();
    if (moveDays > 0) b.put("moveDays", moveDays);
    b.put("engine", engine); if (scenario != null) b.put("scenario", scenario);
    List<Object> ss = new ArrayList<>();
    for (Map.Entry<String, String> e : seats.entrySet()) { Map<String, Object> s = new LinkedHashMap<>(); s.put("seat", e.getKey()); s.put("army", e.getValue()); ss.add(s); }
    b.put("seats", ss); if (first != null) b.put("first", first);
    return State.of(obj(post("", b)));
  }

  /** The room's public state. */
  public State state() throws Exception {
    try { return State.of(obj(get(""))); }
    catch (DiceService.Refused e) {
      if (e.status != 410) throw e;
      State s = new State(); s.removed = true; s.removedWhy = e.getMessage(); return s;
    }
  }

  /** Claims the game for this seat when the seat to move ran out of time (state's timedOutSeat); the game ends. */
  public State end(String seat, SeatToken t) throws Exception { return State.of(obj(post("/end", auth(seat, t)))); }

  /** Claims a seat for this computer's player. The first claim wins; another player's claim is refused (409). */
  public void claim(String seat, SeatToken t, String name) throws Exception { claim(seat, t, name, null); }

  /** Claims a seat and names its player (the hash of {@link Notes#secret}), so the room can send them Discord notes. */
  public void claim(String seat, SeatToken t, String name, String playerHash) throws Exception {
    Map<String, Object> b = new LinkedHashMap<>(); b.put("seat", seat); b.put("tokenHash", t.hash); if (name != null) b.put("name", name);
    if (playerHash != null) b.put("player", playerHash);
    post("/claim", b);
  }

  /** This seat's Discord notes: "dm", "channel", "none", or null for the player's default. */
  public void notify(String seat, SeatToken t, String mode) throws Exception {
    Map<String, Object> b = auth(seat, t); b.put("mode", mode); post("/notify", b);
  }

  /** Every confirmed action after the first from (0 for all), paged through: what an observer or spectator sees. */
  public List<Action> actions(int from) throws Exception { return actions(from, null, null); }

  /** Every action after the first from, assumed answers still pending included: what a player sees (seat and token). */
  public List<Action> actions(int from, String seat, SeatToken t) throws Exception {
    List<Action> out = new ArrayList<>();
    while (true) {
      Map<String, Object> b = seat == null ? null : auth(seat, t);
      if (b != null) b.put("from", from);
      Map<?, ?> m = obj(b == null ? get("/actions?from=" + from) : post("/actions/list", b));
      List<?> page = list(m.get("actions"));
      for (Object o : page) out.add(new Action((Map<?, ?>) o));
      if (page.isEmpty() || out.isEmpty() || out.get(out.size() - 1).n >= num(m.get("count"))) return out;
      from = out.get(out.size() - 1).n;
    }
  }

  /** Sends action n (the room's count + 1). fixed: it rolled dice, drew or showed a card. next: whose decision follows (null at the end). */
  public Sent send(String seat, SeatToken t, int n, String action, boolean fixed, Awaiting next) throws Exception { return send(seat, t, n, action, fixed, false, next); }

  /**
   * Sends action n. assumed: an answer this player assumes for the absent owner of the decision (play by email; only
   * choices that need no hidden card; refused if that player is connected). It and everything after it stay pending,
   * seen by the players only, until the owner confirms them ({@link #confirm(String, SeatToken)}, or by acting) or
   * answers differently ({@link #answerDifferently}).
   */
  public Sent send(String seat, SeatToken t, int n, String action, boolean fixed, boolean assumed, Awaiting next) throws Exception {
    Map<String, Object> b = auth(seat, t); b.put("n", n); b.put("action", action); if (fixed) b.put("fixed", true); if (assumed) b.put("assumed", true); b.put("awaiting", next == null ? null : next.json());
    Map<?, ?> m = obj(post("/actions", b));
    Sent s = new Sent(); s.count = num(m.get("count")); s.repeat = Boolean.TRUE.equals(m.get("repeat")); s.awaiting = Awaiting.of(m.get("awaiting"));
    for (Object o : list(m.get("released"))) s.released.add(new Action((Map<?, ?>) o));
    return s;
  }

  /** Takes back this seat's actions from n on (refused once the other side has answered, or past dice, a draw or a reveal). */
  public void takeBack(String seat, SeatToken t, int n) throws Exception { Map<String, Object> b = auth(seat, t); b.put("n", n); post("/takeback", b); }

  /** Rejects the released anticipated move n (it failed this computer's check); the decision then waits for its owner. */
  public void reject(String seat, SeatToken t, int n, String reason) throws Exception {
    Map<String, Object> b = auth(seat, t); b.put("n", n); b.put("reason", reason.length() > 300 ? reason.substring(0, 300) : reason); post("/reject", b);
  }

  /** Accepts the answers assumed for this seat: they and what followed become public. Returns how many. */
  public int confirm(String seat, SeatToken t) throws Exception { return num(obj(post("/confirm", auth(seat, t))).get("confirmed")); }

  /** Answers differently: drops the answer assumed for this seat at n and every action after it; this player then answers. */
  public int answerDifferently(String seat, SeatToken t, int n) throws Exception { Map<String, Object> b = auth(seat, t); b.put("n", n); return num(obj(post("/fork", b)).get("dropped")); }

  /** Confirms standing answers set ahead (replacing any with the same id). Returns any the room used at once. */
  public List<Action> confirm(String seat, SeatToken t, List<Answer> answers) throws Exception {
    Map<String, Object> b = auth(seat, t); List<Object> as = new ArrayList<>(); for (Answer a : answers) as.add(a.json()); b.put("answers", as);
    List<Action> out = new ArrayList<>(); for (Object o : list(obj(post("/answers", b)).get("released"))) out.add(new Action((Map<?, ?>) o));
    return out;
  }

  /** This seat's confirmed anticipated moves, still waiting (only this seat's token can read them). */
  public List<Answer> answers(String seat, SeatToken t) throws Exception {
    List<Answer> out = new ArrayList<>();
    for (Object o : list(obj(post("/answers/list", auth(seat, t))).get("answers"))) {
      Map<?, ?> m = (Map<?, ?>) o;
      out.add(new Answer((String) m.get("id"), (String) m.get("kind"), m.get("turn") == null ? null : String.valueOf(m.get("turn")), (String) m.get("action"), num(m.get("standing")) == 1));
    }
    return out;
  }

  /** Withdraws anticipated moves by id. */
  public void drop(String seat, SeatToken t, List<String> ids) throws Exception { Map<String, Object> b = auth(seat, t); b.put("ids", new ArrayList<>(ids)); post("/answers/drop", b); }

  /**
   * Live updates (a WebSocket): each message is handed on as parsed JSON, {type: "action", action: {...}} or
   * {type: "takeback", from, state} or {type: "state", state}. seat null: a spectator. Close the returned socket to stop.
   */
  public WebSocket live(String seat, SeatToken t, Consumer<Map<?, ?>> onMessage, Consumer<Throwable> onClosed) throws Exception {
    String q = seat == null ? "" : "?seat=" + enc(seat) + "&token=" + enc(t.token);
    URI uri = URI.create(base.replaceFirst("^http", "ws") + "/games/" + game + "/room/ws" + q);
    return HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(uri, new WebSocket.Listener() {
      final StringBuilder part = new StringBuilder();
      @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        part.append(data);
        if (last) { String s = part.toString(); part.setLength(0); if (s.startsWith("{")) { try { onMessage.accept(obj(s)); } catch (RuntimeException e) { /* a bad message is skipped */ } } }
        ws.request(1); return null;
      }
      @Override public CompletionStage<?> onClose(WebSocket ws, int code, String reason) { if (onClosed != null) onClosed.accept(null); return null; }
      @Override public void onError(WebSocket ws, Throwable e) { if (onClosed != null) onClosed.accept(e); }
    }).get();
  }

  /** Parses a live message's action. */
  public static Action actionOf(Map<?, ?> message) { return new Action((Map<?, ?>) message.get("action")); }
  /** Parses a live message's state. */
  public static State stateOf(Map<?, ?> message) { return State.of((Map<?, ?>) message.get("state")); }

  // ------------------------------------------------------------ Discord notes (service 0.5.0; docs/rooms.md)

  /**
   * The player's Discord notes, across all their games (Mark, 7 Dec 2026: "Discord only. To individual users or the
   * vassal pbem server game channels"). A player is known to the service only by the hash of {@link #secret}, which comes
   * from the table identity ({@code Identity.secret(Notes.PURPOSE)}), never from Vassal's password.
   */
  public static final class Notes {
    public static final String PURPOSE = "ccplayer1";
    public boolean enabled, linked; public String discordName, defaultMode, invite;
    /** The account's player name and Discord username (service 0.6.0; null when not signed in). */
    public String name, username;
    /** The secret the service knows this player by (hex of the identity's ccplayer1 secret). */
    public static String secret(byte[] purposeSecret) { return Fair.hex(purposeSecret); }
    /** Its hash: what a room's seat records (claim). */
    public static String hash(String secret) { return Fair.hex(Fair.sha(secret.getBytes(StandardCharsets.UTF_8))); }
    static Notes of(Map<?, ?> m) {
      Notes n = new Notes(); n.enabled = Boolean.TRUE.equals(m.get("enabled")); n.linked = Boolean.TRUE.equals(m.get("linked"));
      n.discordName = (String) m.get("discordName"); n.defaultMode = m.get("defaultMode") == null ? "dm" : String.valueOf(m.get("defaultMode"));
      n.invite = (String) m.get("invite"); n.name = (String) m.get("name"); n.username = (String) m.get("username"); return n;
    }
    /** What the service holds for this player. */
    public static Notes me(String serviceUrl, String secret) throws Exception { return of(obj(service(serviceUrl, "/players/me", body(secret)))); }
    /** The Discord sign-in page to open in the browser; Discord sends the player back to the service, which links them. */
    public static String linkUrl(String serviceUrl, String secret) throws Exception { return String.valueOf(obj(service(serviceUrl, "/players/link", body(secret))).get("url")); }
    /** As {@link #linkUrl(String, String)}, saying which module the sign-in starts from (service 0.6.59): its "Join the
     *  Discord server" link then leads to that module's own invite, which gives the module's role on the server. */
    public static String linkUrl(String serviceUrl, String secret, String module) throws Exception {
      Map<String, Object> b = body(secret);
      if (module != null && !module.isEmpty()) b.put("module", module);
      return String.valueOf(obj(service(serviceUrl, "/players/link", b)).get("url"));
    }
    public static Notes unlink(String serviceUrl, String secret) throws Exception { return of(obj(service(serviceUrl, "/players/unlink", body(secret)))); }
    /** The mode a new game uses: "dm", "channel" or "none". */
    public static Notes defaultMode(String serviceUrl, String secret, String mode) throws Exception {
      Map<String, Object> b = body(secret); b.put("defaultMode", mode); return of(obj(service(serviceUrl, "/players/prefs", b)));
    }
    private static Map<String, Object> body(String secret) { Map<String, Object> b = new LinkedHashMap<>(); b.put("secret", secret); return b; }
  }

  // ------------------------------------------------------------ Player names (service 0.6.0; docs/rooms.md, "Player names")

  /**
   * Player names, the game list and invitations for Turn-based games (Mark, 7 Dec 2026: "discord mandatory"). Every
   * call is signed in by the {@link Notes#secret}; a computer not signed in with Discord gets 401 (the bare game code
   * still works without any of this).
   */
  public static final class Players {
    private Players() { }

    /** One of the account's games, as the service's list holds it. */
    public static final class Game {
      public String game, module, scenario, seat, army, moveDue, lastSeat, lastAt, removeAfter; public boolean here, myMove, timedOut;
      public Awaiting awaiting; public Ended ended; public List<Seat> opponents = new ArrayList<>();
      /** The first opponent's name, or null while their seat is open. */
      public String opponent() { for (Seat s : opponents) if (s.claimed && s.name != null) return s.name; return null; }
    }
    /** An invitation: {@code who} is the inviter for one received, the invited player for one sent. */
    public static final class Invite {
      public String id, game, module, scenario, seat, army, who, at;
    }
    /** The account's list. */
    public static final class Games {
      public String name; public List<Game> games = new ArrayList<>(); public List<Invite> invites = new ArrayList<>(), sent = new ArrayList<>();
      public List<String> opponents = new ArrayList<>();
    }
    /** An answered invitation: where the module goes next. */
    public static final class Answer { public String answered, game, seat, army, module, scenario, with; }

    public static String rename(String serviceUrl, String secret, String name) throws Exception {
      Map<String, Object> b = body(secret); b.put("name", name); return (String) obj(service(serviceUrl, "/players/name", b)).get("name");
    }
    /** The account's player identity seed (service 0.6.7): the same on every computer signed in as the player. */
    public static byte[] identitySeed(String serviceUrl, String secret) throws Exception {
      Object seed = obj(service(serviceUrl, "/players/identity", body(secret))).get("seed");
      if (!(seed instanceof String) || !((String) seed).matches("[0-9a-f]{64}")) throw new IllegalStateException("no identity seed");
      String h = (String) seed; byte[] b = new byte[32]; for (int i = 0; i < 32; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16);
      return b;
    }
    /** Links the identity made from the seed (its secret) to the account this computer is signed in as. */
    public static void adopt(String serviceUrl, String secret, String newSecret) throws Exception {
      Map<String, Object> b = body(secret); b.put("newSecret", newSecret); service(serviceUrl, "/players/adopt", b);
    }
    /** The exact name of the player with this name or Discord username; refused (404) when there is none. */
    public static String find(String serviceUrl, String secret, String name) throws Exception {
      Map<String, Object> b = body(secret); b.put("name", name); return (String) obj(service(serviceUrl, "/players/find", b)).get("name");
    }
    public static Games games(String serviceUrl, String secret) throws Exception {
      Map<?, ?> m = obj(service(serviceUrl, "/players/games", body(secret)));
      Games g = new Games(); g.name = (String) m.get("name");
      for (Object o : list(m.get("games"))) {
        Map<?, ?> x = (Map<?, ?>) o; Game e = new Game();
        e.game = str(x, "game"); e.module = str(x, "module"); e.scenario = str(x, "scenario"); e.seat = str(x, "seat"); e.army = str(x, "army");
        e.here = Boolean.TRUE.equals(x.get("here")); e.moveDue = str(x, "moveDue"); e.lastSeat = str(x, "lastSeat"); e.lastAt = str(x, "lastAt");
        e.removeAfter = str(x, "removeAfter"); e.timedOut = x.get("timedOut") != null;
        Map<?, ?> a = x.get("awaiting") instanceof Map ? (Map<?, ?>) x.get("awaiting") : null;
        if (a != null) { e.awaiting = new Awaiting(str(a, "seat"), str(a, "kind"), null); e.myMove = Boolean.TRUE.equals(a.get("mine")); }
        if (x.get("ended") instanceof Map) e.ended = new Ended((Map<?, ?>) x.get("ended"));
        for (Object so : list(x.get("opponents"))) e.opponents.add(new Seat((Map<?, ?>) so));
        g.games.add(e);
      }
      for (Object o : list(m.get("invites"))) g.invites.add(invite((Map<?, ?>) o, "from"));
      for (Object o : list(m.get("sent"))) g.sent.add(invite((Map<?, ?>) o, "to"));
      for (Object o : list(m.get("opponents"))) g.opponents.add(String.valueOf(o));
      return g;
    }
    /** Invites the player with this name to the open seat; the seat is kept for them. Returns their exact name. */
    public static String invite(String serviceUrl, String secret, String game, String seat, String to) throws Exception {
      Map<String, Object> b = body(secret); b.put("game", game); b.put("seat", seat); b.put("to", to);
      return (String) obj(service(serviceUrl, "/players/invite", b)).get("to");
    }
    public static Answer answer(String serviceUrl, String secret, String id, boolean accept) throws Exception {
      Map<String, Object> b = body(secret); b.put("id", id); b.put("accept", accept); return answerOf(obj(service(serviceUrl, "/players/answer", b)));
    }
    public static Answer cancel(String serviceUrl, String secret, String id) throws Exception {
      Map<String, Object> b = body(secret); b.put("id", id); return answerOf(obj(service(serviceUrl, "/players/cancel", b)));
    }
    /** Moves the account's seat to this computer: t is this computer's token for the game; the old computer's stops working. */
    public static boolean take(String serviceUrl, String secret, String game, String seat, SeatToken t) throws Exception {
      Map<String, Object> b = body(secret); b.put("game", game); b.put("seat", seat); b.put("tokenHash", t.hash);
      return Boolean.TRUE.equals(obj(service(serviceUrl, "/players/take", b)).get("moved"));
    }

    private static Invite invite(Map<?, ?> x, String who) {
      Invite i = new Invite(); i.id = str(x, "id"); i.game = str(x, "game"); i.module = str(x, "module"); i.scenario = str(x, "scenario");
      i.seat = str(x, "seat"); i.army = str(x, "army"); i.who = str(x, who); i.at = str(x, "at"); return i;
    }
    private static Answer answerOf(Map<?, ?> x) {
      Answer a = new Answer(); a.answered = str(x, "answered"); a.game = str(x, "game"); a.seat = str(x, "seat"); a.army = str(x, "army");
      a.module = str(x, "module"); a.scenario = str(x, "scenario"); a.with = str(x, "with"); return a;
    }
    private static String str(Map<?, ?> m, String k) { Object o = m.get(k); return o == null ? null : String.valueOf(o); }
    private static Map<String, Object> body(String secret) { Map<String, Object> b = new LinkedHashMap<>(); b.put("secret", secret); return b; }
  }

  private static String service(String serviceUrl, String path, Map<String, Object> body) throws Exception {
    return check(HTTP.send(HttpRequest.newBuilder(URI.create(serviceUrl.replaceAll("/+$", "") + path)).timeout(Duration.ofSeconds(15))
        .header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(write(body))).build(), HttpResponse.BodyHandlers.ofString()));
  }

  // ------------------------------------------------------------ plumbing

  private Map<String, Object> auth(String seat, SeatToken t) { Map<String, Object> b = new LinkedHashMap<>(); b.put("seat", seat); b.put("token", t.token); return b; }
  private String url(String path) { return base + "/games/" + game + "/room" + path; }
  private String post(String path, Map<String, Object> body) throws Exception {
    return check(HTTP.send(HttpRequest.newBuilder(URI.create(url(path))).timeout(Duration.ofSeconds(15)).header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(write(body))).build(), HttpResponse.BodyHandlers.ofString()));
  }
  private String get(String path) throws Exception {
    return check(HTTP.send(HttpRequest.newBuilder(URI.create(url(path))).timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString()));
  }
  private static String check(HttpResponse<String> res) throws DiceService.Refused {
    if (res.statusCode() == 200 || res.statusCode() == 201) return res.body();
    Object e = null; try { e = obj(res.body()).get("error"); } catch (RuntimeException ignored) { }
    throw new DiceService.Refused(res.statusCode(), e != null ? String.valueOf(e) : res.body());
  }
  private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
  static int num(Object o) { return o instanceof Number ? ((Number) o).intValue() : o == null ? 0 : Integer.parseInt(String.valueOf(o)); }
  static List<?> list(Object o) { return o instanceof List ? (List<?>) o : new ArrayList<>(); }
  static Map<?, ?> obj(String json) { Object o = new Parser(json).value(); if (!(o instanceof Map)) throw new IllegalStateException("room: not a JSON object"); return (Map<?, ?>) o; }

  // A small JSON reader and writer: actions are free text, so they need real escaping both ways (Vassal has no JSON library).
  static String write(Object v) { StringBuilder b = new StringBuilder(); write(b, v); return b.toString(); }
  private static void write(StringBuilder b, Object v) {
    if (v == null) b.append("null");
    else if (v instanceof String) quote(b, (String) v);
    else if (v instanceof Number || v instanceof Boolean) b.append(v);
    else if (v instanceof Map) {
      b.append('{'); boolean first = true;
      for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) { if (!first) b.append(','); first = false; quote(b, String.valueOf(e.getKey())); b.append(':'); write(b, e.getValue()); }
      b.append('}');
    } else if (v instanceof List) {
      b.append('['); boolean first = true;
      for (Object o : (List<?>) v) { if (!first) b.append(','); first = false; write(b, o); }
      b.append(']');
    } else quote(b, String.valueOf(v));
  }
  private static void quote(StringBuilder b, String s) {
    b.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default: if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
      }
    }
    b.append('"');
  }

  static final class Parser {
    private final String s; private int i;
    Parser(String s) { this.s = s; }
    Object value() {
      ws();
      if (i >= s.length()) throw new IllegalStateException("room: JSON ends early");
      char c = s.charAt(i);
      if (c == '{') {
        i++; Map<String, Object> m = new LinkedHashMap<>(); ws();
        if (peek('}')) { i++; return m; }
        while (true) { ws(); String k = string(); ws(); expect(':'); m.put(k, value()); ws(); if (peek(',')) { i++; continue; } expect('}'); return m; }
      }
      if (c == '[') {
        i++; List<Object> l = new ArrayList<>(); ws();
        if (peek(']')) { i++; return l; }
        while (true) { l.add(value()); ws(); if (peek(',')) { i++; continue; } expect(']'); return l; }
      }
      if (c == '"') return string();
      if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
      if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
      if (s.startsWith("null", i)) { i += 4; return null; }
      int st = i; while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
      String n = s.substring(st, i);
      if (n.isEmpty()) throw new IllegalStateException("room: bad JSON at " + st);
      if (n.contains(".") || n.contains("e") || n.contains("E")) return Double.parseDouble(n);
      return Long.parseLong(n);
    }
    private String string() {
      expect('"'); StringBuilder b = new StringBuilder();
      while (true) {
        char c = s.charAt(i++);
        if (c == '"') return b.toString();
        if (c != '\\') { b.append(c); continue; }
        char e = s.charAt(i++);
        switch (e) {
          case 'n': b.append('\n'); break; case 'r': b.append('\r'); break; case 't': b.append('\t'); break;
          case 'b': b.append('\b'); break; case 'f': b.append('\f'); break;
          case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
          default: b.append(e);
        }
      }
    }
    private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
    private boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }
    private void expect(char c) { if (!peek(c)) throw new IllegalStateException("room: expected '" + c + "' at " + i); i++; }
  }
}
