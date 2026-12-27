package ccue.legacy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.function.IntSupplier;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Room;

/**
 * The hidden legacy player in a Vassal room: connecting under the legacy module's own name (Vassal keeps rooms per module
 * name, so the hidden player must run the certified legacy module itself), joining a room and taking the game its owner
 * sends, or opening a room, locking it while the game is set up, and waiting to be made its owner. Also the stand-in
 * logger that keeps the hidden player's own commands in the room's log ({@link V4Live}), the other players in the room,
 * and the line protocol to the UE parent ("V4ROOM ..." lines on the child's output).
 *
 * <p>The game's own steps stay game-side: the scenario set-up from the module's New Game menu and its set-up screen
 * (CCN: V4Play.loadSetup, chooseDeck; CCA v4.3: its "Deal hands &amp; start game" button), and what the bridge does.
 *
 * <p>Found in CCN UE's live tests (8-21 Dec 2026): connecting puts a client in the Main Room, which closes its game, so a
 * host opens its room before setting the game up; the room is locked while it is set up (a player let in early is sent a
 * half-made game); Vassal refuses a new game until the server has made this player the room's owner; a big game takes
 * minutes to arrive on an older Mac and must not be asked for again meanwhile. From CCN UE's V4Room, moved to core
 * 21 Dec 2026 for CCA's v4.3 bridge.
 */
public final class V4Rooms {
  private V4Rooms() { }

  /** The parent's line from the child: "V4ROOM " + text. */
  public static final String PREFIX = "V4ROOM ";
  public static void say(String s) { System.out.println(PREFIX + s); System.out.flush(); }

  /**
   * The player's own Vassal password, handed over in a private file that is read once and deleted (never on a command
   * line or in any output; Mark, 8 Dec 2026), or null when no file was given. Property: the system property naming it.
   */
  public static String readSecret(String property) throws IOException {
    String sf = System.getProperty(property);
    if (sf == null) return null;
    Path f = Paths.get(sf);
    try { String pw = new String(Files.readAllBytes(f), StandardCharsets.UTF_8).trim(); return pw.isEmpty() ? null : pw; }
    finally { Files.deleteIfExists(f); }
  }

  /** Connects the driver's Vassal (started) to the server under name, with its secret; alt "host:port" for a private
   *  server (tests run a local one), else the official one. */
  public static ChatServerConnection connect(V4Driver p, String name, String alt) throws Exception {
    GameModule gm = p.gm;
    p.onEdt(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, name); gm.getPrefs().setValue(GameModule.SECRET_NAME, p.secret); return null; });   // the name the room shows
    ChatServerConnection server = (ChatServerConnection) gm.getServer();
    if (alt != null && server instanceof VASSAL.chat.HybridClient) {
      Properties sp = new Properties(); sp.setProperty("type", "private");
      sp.setProperty("nodeHost", alt.substring(0, alt.lastIndexOf(':'))); sp.setProperty("nodePort", alt.substring(alt.lastIndexOf(':') + 1));
      p.onEdt(() -> { ((VASSAL.chat.HybridClient) server).setDelegate(VASSAL.chat.ChatServerFactory.build(sp)); return null; });
    }
    // (Vassal's own client rebuilds its server from the address book when connecting: a private one is connected direct)
    p.onEdt(() -> { if (alt != null && server instanceof VASSAL.chat.HybridClient) ((VASSAL.chat.HybridClient) server).getDelegate().setConnected(true); else server.setConnected(true); return null; });
    for (int i = 0; i < 150 && !server.isConnected(); i++) Thread.sleep(200);
    if (!server.isConnected()) throw new IOException("could not connect to the Vassal server");
    say("connected");
    return server;
  }

  /** Joins a room another player opened, and takes the game its owner sends. boardCount: the pieces on the module's main
   *  map (on the EDT), so the game counts as arrived once it is started and the board has been still a while. */
  public static void join(V4Driver p, ChatServerConnection server, String roomName, IntSupplier boardCount) throws Exception {
    GameModule gm = p.gm;
    Room room = null;
    for (int i = 0; i < 300 && room == null; i++) {   // up to a minute for the room list (and for the room to be opened)
      Thread.sleep(200);
      Room[] rs = server.getAvailableRooms();
      if (rs != null) for (Room r : rs) if (r.getName().trim().equalsIgnoreCase(roomName.trim())) room = r;
      if (i % 25 == 0 && rs != null) { StringBuilder b = new StringBuilder(); for (Room r : rs) b.append(r.getName()).append(" | "); say("rooms " + b); }
    }
    if (room == null) throw new IOException("no room named \"" + roomName + "\" in " + gm.getGameName());
    final Room join = room;
    p.onEdt(() -> { server.setRoom(join); return null; });
    say("joined " + join.getName());
    final int[] heard = { 0 }; final long[] arriving = { 0 };
    java.beans.PropertyChangeListener hear = e -> {
      heard[0]++;
      String m = String.valueOf(e.getNewValue());
      if (m.startsWith("begin_save")) { arriving[0] = System.currentTimeMillis(); say("loading"); }   // the owner's game, on its way in
      if (Boolean.getBoolean("v4room.trace")) say("heard " + m.length() + " " + m.replace('\n', ' ').replace('\t', ' ').substring(0, Math.min(90, m.length())));
    };
    server.addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, hear);
    // The room's owner sends the game (Vassal asks on joining); it has arrived once the game is started and the board has
    // been still a while. A big game takes minutes to set up on an older Mac: while one is arriving it is never asked for
    // again (each answer starts the set-up over). Up to 10 minutes in all.
    long t0 = System.currentTimeMillis(), lastAsk = t0;
    for (int quiet = 0, last = -1; quiet < 15 && System.currentTimeMillis() - t0 < 600_000; ) {
      Thread.sleep(200);
      boolean started = (Boolean) p.onEdt(() -> gm.getGameState().isGameStarted());
      long now = System.currentTimeMillis();
      if (!started && arriving[0] == 0 && now - lastAsk > 20_000 && join instanceof VASSAL.chat.node.NodeRoom) {
        lastAsk = now;
        VASSAL.chat.Player owner = ((VASSAL.chat.node.NodeRoom) join).getOwningPlayer();
        Room cur = server.getRoom();
        if (cur instanceof VASSAL.chat.node.NodeRoom && ((VASSAL.chat.node.NodeRoom) cur).getOwningPlayer() != null) owner = ((VASSAL.chat.node.NodeRoom) cur).getOwningPlayer();
        say("asking " + owner + " for the game");
        if (owner != null) { final VASSAL.chat.Player o = owner; p.onEdt(() -> { new VASSAL.chat.ui.SynchAction(o, server).actionPerformed(null); return null; }); }
      }
      if (!started && arriving[0] != 0 && now - arriving[0] > 240_000) arriving[0] = 0;   // nothing came of it after 4 minutes: ask again
      int n = started ? (Integer) p.onEdt(boardCount::getAsInt) : -1;
      quiet = started && n > 0 && n == last ? quiet + 1 : 0; last = n;
    }
    if (!(Boolean) p.onEdt(() -> gm.getGameState().isGameStarted()))
      throw new IOException(arriving[0] != 0 ? "the room's game did not finish loading in 10 minutes" : "the room's owner sent no game (heard " + heard[0] + " messages)");
  }

  /**
   * Opens the room, locks it and waits until the server has made this player its owner: then the game may be set up in
   * it (the game's own New Game steps), and {@link #lock} opens it once ready.
   */
  public static void open(V4Driver p, ChatServerConnection server, String roomName) throws Exception {
    p.onEdt(() -> { server.setRoom(new VASSAL.chat.SimpleRoom(roomName)); return null; });
    for (int i = 0; i < 100; i++) { Thread.sleep(200); Room r = server.getRoom(); if (r != null && r.getName().trim().equalsIgnoreCase(roomName.trim())) break; }
    Room r = server.getRoom();
    if (r == null || !r.getName().trim().equalsIgnoreCase(roomName.trim())) throw new IOException("could not open the room \"" + roomName + "\"");
    if (r.getPlayerList().size() > 1) throw new IOException("a room named \"" + roomName + "\" is already open");
    say("opened " + r.getName());
    lock(p, server, true);
    ChatServerConnection direct = server instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) server).getDelegate() : server;
    boolean owner = !(direct instanceof VASSAL.chat.node.NodeClient);
    for (int i = 0; i < 150 && !owner; i++) { Thread.sleep(200); owner = (Boolean) p.onEdt(() -> ((VASSAL.chat.node.NodeClient) direct).isOwner()); }
    if (!owner) throw new IOException("the server did not make this player the owner of the room \"" + roomName + "\"");
    Thread.sleep(1000);
  }

  /** Locks or unlocks this player's own room (Vassal's room lock: nobody else can come in while it is locked). */
  public static void lock(V4Driver p, ChatServerConnection server, boolean on) throws Exception {
    p.onEdt(() -> {
      ChatServerConnection c = server instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) server).getDelegate() : server;
      Room r = server.getRoom();
      if (c instanceof VASSAL.chat.LockableChatServerConnection && r instanceof VASSAL.chat.node.NodeRoom && ((VASSAL.chat.node.NodeRoom) r).isLocked() != on)
        ((VASSAL.chat.LockableChatServerConnection) c).lockRoom((VASSAL.chat.node.NodeRoom) r);
      return null;
    });
    say(on ? "locked" : "unlocked");
  }

  /** What the hidden player itself does (its cards, chat lines) is kept in the room's log too, beside what the room
   *  forwards: Vassal's logger is given a stand-in that notes each of its own commands first. A command the room forwarded
   *  is logged by Vassal's own decoder as well, so those are left to V4Live's listener. */
  public static void ownCommands(GameModule gm, V4Live live) throws Exception {
    java.lang.reflect.Field f = GameModule.class.getDeclaredField("logger"); f.setAccessible(true);
    VASSAL.command.Logger was = (VASSAL.command.Logger) f.get(gm);
    f.set(gm, (VASSAL.command.Logger) c -> {
      boolean forwarded = false;
      for (StackTraceElement e : new Throwable().getStackTrace()) if (e.getClassName().startsWith("VASSAL.chat.CommandDecoder")) { forwarded = true; break; }
      if (!forwarded) live.own(c);
      if (was != null) was.log(c);
    });
  }

  /** The other players in this player's room, by name. */
  public static String others(ChatServerConnection server) {
    Room r = server.getRoom(); if (r == null) return "";
    VASSAL.chat.Player me = server.getUserInfo();
    java.util.List<String> l = new java.util.ArrayList<>();
    for (VASSAL.chat.Player x : r.getPlayerList()) if (x != null && (me == null || !x.equals(me))) l.add(x.getName());
    java.util.Collections.sort(l);
    return String.join(", ", l);
  }

  /** The side this player holds in the room's game (Vassal's roster), or null. */
  public static String mySide(V4Driver p) throws Exception {
    Object s = p.onEdt(() -> VASSAL.build.module.PlayerRoster.getMySide());
    return s == null ? null : String.valueOf(s);
  }
}
