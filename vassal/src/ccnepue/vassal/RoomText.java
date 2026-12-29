package ccnepue.vassal;

import ccue.vassal.DiceService;
import ccue.vassal.RoomLink;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The scenario text a turn-based game's room keeps (service 0.6.6), so a Guest module, which has no scenario library,
 * can join and play a game a full module began (Mark, 8 Dec 2026). Write-once by a seat; read with the game's code.
 * Possibly core (a seam: no CCA types here); noted for cc-ue-core docs/seeding.md.
 */
final class RoomText {
  private static final Logger LOG = Logger.getLogger(RoomText.class.getName());
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private RoomText() { }

  private static String url(String game) { return DiceService.url.replaceAll("/+$", "") + "/games/" + game + "/room/text"; }

  /** The room's text, or null (none yet, or the service could not be reached). */
  static String get(String game) {
    try {
      HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url(game))).timeout(Duration.ofSeconds(15)).GET().build(),
          HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      return r.statusCode() == 200 && !r.body().isEmpty() ? r.body() : null;
    } catch (Exception e) { LOG.log(Level.INFO, "room text", e); return null; }
  }

  /** Gives the room this seat's text, once; a room that has it already, or an older service, is fine. */
  static void put(String game, String seat, RoomLink.SeatToken t, String text) {
    if (text == null || text.isEmpty() || t == null) return;
    try {
      String body = "{\"seat\":" + q(seat) + ",\"token\":" + q(t.token) + ",\"text\":" + q(text) + "}";
      HTTP.send(HttpRequest.newBuilder(URI.create(url(game))).timeout(Duration.ofSeconds(15)).header("content-type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.discarding());
    } catch (Exception e) { LOG.log(Level.INFO, "room text", e); }
  }

  static String q(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : s.toCharArray()) {
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default: if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
      }
    }
    return b.append('"').toString();
  }
}
