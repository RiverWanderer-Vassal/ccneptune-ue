package ccue.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import VASSAL.chat.ChatServerConnection;

/**
 * The hidden legacy player's loop in a room, once the game is there: it keeps the room's log ({@link V4Live}), hands the
 * UE player's lines (its standard input) to the game's bridge one after another, tells the bridge when the room's game
 * moved (a forwarded command, or one of its own) and when nothing happened, says who else is in the room, and ends when
 * the stop file appears (Leave the room) or the server connection drops.
 *
 * <p>The protocol (lines): from UE, "ACT &lt;encoded action&gt;" (UE's step; "ACT *..." UE's answer for the legacy player),
 * "DRAW" (the UE player's Draw), anything else the game's; to UE, {@link V4Rooms#say} lines: "log &lt;n&gt;" (the log moved),
 * "players &lt;names&gt;", "drawn", "disconnected", and the game's ("act", "state", "preview", "hits", "note", "seated",
 * "done", "waiting" in CCN).
 *
 * <p>From CCN UE's V4Room (0.1.357-0.1.475, 8-21 Dec 2026), moved to core 21 Dec 2026 for CCA's v4.3 bridge.
 */
public final class V4RoomLoop {
  /** The game's side of the live bridge (CCN: V4Bridge). Each call is made from this loop's thread, one at a time. */
  public interface Bridge {
    /** Whether the game has begun (both hands drawn): before it, {@link #tick} is called every second to see. */
    boolean started();
    /** A line from UE (its step, or the game's own command). */
    void input(String line) throws Exception;
    /** The room's game moved (or, before the start, a second passed): read it again. */
    void tick() throws Exception;
    /** Nothing new for a second, once begun (timed answers for the legacy player: CCN's no reaction after 8 s). */
    void idle() throws Exception;
    /** The UE player pressed Draw (their opening hand, drawn in the legacy module with its own buttons), once. */
    void draw() throws Exception;
  }

  private V4RoomLoop() { }

  /** Runs until the stop file appears or the server drops. bridge null: the room is only watched (its log kept). */
  public static void run(V4Driver p, ChatServerConnection server, V4Live live, Path stop, Bridge bridge) throws Exception {
    BlockingQueue<String> input = new LinkedBlockingQueue<>();
    if (bridge != null) {
      Thread t = new Thread(() -> {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) input.add(l); }
        catch (IOException ignored) { }
      }, "v4bridge-input");
      t.setDaemon(true); t.start();
    }
    int seen = 0, kept = live.kept.size(); String others = ""; boolean drawn = false;
    while (!Files.exists(stop)) {
      String line = input.poll(1, TimeUnit.SECONDS);
      if (line != null && bridge != null && line.equals("DRAW")) {   // the UE player's Draw: their opening hand, drawn in the legacy module
        if (!drawn && !bridge.started()) { drawn = true; bridge.draw(); }
        V4Rooms.say("drawn"); continue;
      }
      if (line != null && bridge != null) { bridge.input(line); continue; }   // the UE player's steps first, one after another
      int k = (Integer) p.onEdt(() -> live.kept.size());
      if (live.incoming != seen || k != kept) {
        seen = live.incoming; kept = k;
        if (bridge != null) bridge.tick(); else live.snapshot();
        V4Rooms.say("log " + seen);
      } else if (bridge != null && !bridge.started()) bridge.tick();
      else if (bridge != null) bridge.idle();
      String now = V4Rooms.others(server);
      if (!now.equals(others)) { others = now; V4Rooms.say("players " + now); }   // who else is in the room (the legacy player arriving)
      if (!server.isConnected()) { V4Rooms.say("disconnected"); break; }
    }
    live.end();
    p.onEdt(() -> { server.setConnected(false); return null; });   // leaves the room cleanly: never two of one player
  }
}
