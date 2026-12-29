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
 * Rules flags for turn-based games (service 0.6.8; "detect and record cheating", the middle ground: Mark, 8 Dec 2026).
 * The room never runs the rules; every computer checks each move it receives. When another seat's move fails this
 * computer's check, it is reported once to the room, which keeps it for the game's audit page with this module's
 * version (an older module can refuse what a newer rule allows: a record, not a verdict).
 * Possibly core (a seam: no CCA types here); noted for cc-ue-core docs/seeding.md.
 */
final class RoomFlag {
  private static final Logger LOG = Logger.getLogger(RoomFlag.class.getName());
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private RoomFlag() { }

  /** Reports move n; true when the room kept it (or had it already). An older service, or no network: false, quietly. */
  static boolean report(String game, String seat, RoomLink.SeatToken t, int n, String reason, String version) {
    if (t == null || n < 1) return false;
    String why = reason == null || reason.isEmpty() ? "?" : reason.length() > 300 ? reason.substring(0, 299) + "…" : reason;
    try {
      String body = "{\"seat\":" + RoomText.q(seat) + ",\"token\":" + RoomText.q(t.token) + ",\"n\":" + n
          + ",\"reason\":" + RoomText.q(why) + ",\"version\":" + RoomText.q(version) + "}";
      HttpResponse<Void> r = HTTP.send(HttpRequest.newBuilder(URI.create(DiceService.url.replaceAll("/+$", "") + "/games/" + game + "/room/flag"))
          .timeout(Duration.ofSeconds(15)).header("content-type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.discarding());
      return r.statusCode() == 200 || r.statusCode() == 201;
    } catch (Exception e) { LOG.log(Level.INFO, "room flag", e); return false; }
  }
}
