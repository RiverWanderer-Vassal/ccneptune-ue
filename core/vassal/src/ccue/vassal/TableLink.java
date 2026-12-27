package ccue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.SimplePlayer;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.configure.StringConfigurer;
import ccue.table.*;
import ccue.ui.Strings;
import ccue.ui.TableWindow;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;

/**
 * The Table in VASSAL (spec "Underneath"; docs/table.md). VASSAL sides are plumbing: the player never picks one.
 * <ul>
 *   <li>Table messages go to the room as a command sent to the others and not logged ({@code UETM}).</li>
 *   <li>The seat record rides in the save as this component's restore command ({@code UETR}), so a reloaded game keeps
 *       its table and a late arrival receives it with the game.</li>
 *   <li>When the record changes the player's PlayerRoster side follows silently ({@link TableGame#vassalSide}; Solo
 *       for one player on both armies offline, Observer for none), the room's player list shows his seat names
 *       ({@code setUserInfo}; his Name preference is untouched), and VASSAL's Retire button and side step are hidden.</li>
 *   <li>Every seat, host, CiC and VarRobot change goes to the log ({@code UETE}, shown in each player's own language)
 *       and, on the deciding computer, to the game's .seats file ({@link #seatsFile}).</li>
 *   <li>{@link #broadcast} carries a game's own notes (CCA's Ask CiC notes) to the room ({@code UETN}).</li>
 * </ul>
 * A module installs it once ({@link #install}) and then tells it about new games ({@link #newGame}); a game opened from
 * a file or received in a room is told by the save itself. VASSAL's getUserId() (the player's password) is used only in
 * VASSAL's own roster commands, as VASSAL requires, and never sent anywhere else (docs/fair-play.md rule 11).
 */
public final class TableLink implements CommandEncoder, GameComponent {
  static final String MSG = "UETM\t", REC = "UETR\t", EVENT = "UETE\t", NOTE = "UETN\t";

  private final TableGame game; private final Strings strings; private final String module;
  private final Identity identity;
  private TableHost host; private TableWindow window;
  private final javax.swing.Timer timer;
  private String lastSide, lastRoomName;
  /** Where the game's .seats file goes (beside its save), or null for none. */
  public volatile Supplier<Path> seatsFile = () -> null;
  /** Whether this game is online (connected, in a game room): VASSAL's server and a room other than the lobby. */
  public volatile BooleanSupplier online = TableLink::inGameRoom;
  /** A game's own notes from the room (CCA's Ask CiC notes): the text as broadcast. */
  public final List<Consumer<String>> onBroadcast = new CopyOnWriteArrayList<>();
  /** Told each time the table changes (a new host, a new record): the module refreshes its seats from it. */
  public final List<Consumer<TableHost>> onTable = new CopyOnWriteArrayList<>();

  private TableLink(TableGame game, Strings strings, String module, Identity identity) {
    this.game = game; this.strings = strings; this.module = module; this.identity = identity;
    timer = new javax.swing.Timer(1000, e -> { TableHost h = host; if (h != null) h.tick(); });
    timer.start();
  }

  /** Installs the Table in the running module: its commands, its game component, and the player's identity. */
  public static TableLink install(TableGame game, Strings strings, String moduleVersion) {
    GameModule gm = GameModule.getGameModule();
    VASSAL.preferences.Prefs prefs = gm.getPrefs();
    if (prefs.getOption(Identity.PREF) == null) prefs.addOption(null, new StringConfigurer(Identity.PREF, null, ""));   // hidden: no tab, no editor
    Identity id = Identity.load(k -> { Object v = prefs.getValue(k); return v == null ? null : v.toString(); },
      (k, v) -> { prefs.setValue(k, v); try { prefs.save(); } catch (Exception e) { /* written again on exit */ } });
    TableLink l = new TableLink(game, strings, moduleVersion, id);
    gm.addCommandEncoder(l);
    gm.getGameState().addGameComponent(l);
    if (gm.getServer() != null) {
      java.beans.PropertyChangeListener again = e -> SwingUtilities.invokeLater(() -> { l.lastRoomName = null; l.follow(); });   // a new connection or room: the name again
      gm.getServer().addPropertyChangeListener(VASSAL.build.module.ServerConnection.CONNECTED, again);
      gm.getServer().addPropertyChangeListener(ChatServerConnection.ROOM, again);
    }
    hideSideControls();
    return l;
  }

  public TableHost host() { return host; }
  public Identity identity() { return identity; }

  private String myName() { Object n = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return n == null || n.toString().isEmpty() ? "Player" : n.toString(); }

  private TableHost fresh() {
    if (window != null) { window.dispose(); window = null; }
    TableHost h = new TableHost(game, identity, myName(), module, System::currentTimeMillis, this::send);
    h.onRecord.add(r -> SwingUtilities.invokeLater(this::follow));
    h.onEvent.add(this::logged);
    host = h;
    for (Consumer<TableHost> c : onTable) c.accept(h);
    return h;
  }

  /** A new game set out here: online I host it (and the Table window opens); offline I seat myself. */
  public void newGame() {
    TableHost h = fresh();
    if (online.getAsBoolean()) { h.hostNew(); showWindow(); } else h.offline(null);
  }
  /** A game opened from a save or log, or received in a room (the save's record runs this). */
  void restored(SeatRecord saved, boolean local) {
    TableHost h = fresh();
    if (local) {
      if (online.getAsBoolean()) { h.hostSaved(saved); showWindow(); } else h.offline(saved);   // offline: the window does not reopen on each reload
    } else { h.preview(saved); h.join(); if (!saved.started) showWindow(); }
  }
  /** Joining a game in a room that has no record yet (an older module's save): say hello. */
  public void join() { TableHost h = host != null ? host : fresh(); h.join(); }

  public void showWindow() {
    if (host == null) return;
    if (window == null) window = new TableWindow(GameModule.getGameModule().getPlayerWindow(), host, game, strings);
    window.refresh(); window.setVisible(true); window.toFront();
  }

  /** A game's own note to everyone in the room (not logged). */
  public void broadcast(String text) {
    GameModule gm = GameModule.getGameModule();
    if (gm.getServer() != null && gm.getServer().isConnected()) gm.getServer().sendToOthers(new NoteCmd(this, text));
  }

  // ---------------------------------------------------------------- VASSAL follows the record

  private void send(TableMsg m) {
    GameModule gm = GameModule.getGameModule();
    if (gm != null && gm.getServer() != null && gm.getServer().isConnected()) gm.getServer().sendToOthers(new MsgCmd(this, m.encode()));
  }

  /** The player's VASSAL side and room name follow his seats (silently), and VASSAL's side controls stay hidden. */
  void follow() {
    TableHost h = host; GameModule gm = GameModule.getGameModule(); if (h == null || gm == null) return;
    hideSideControls();
    SeatRecord rec = h.record(); SeatRecord.Row me = rec.row(h.myTag());
    String side = PlayerRoster.OBSERVER;
    List<String> seatNames = new ArrayList<>();
    if (me != null && me.seated()) {
      Set<String> armies = new LinkedHashSet<>(); for (String k : me.holds) { armies.add(TableGame.armyOf(k)); seatNames.add(h.label(k)); }
      if (armies.size() > 1) side = PlayerRoster.SOLO;
      else { String a = armies.iterator().next(); side = game.vassalSide(a, rec.commandsOf(h.myTag(), a)); }
    }
    PlayerRoster pr = roster();
    if (pr != null && !side.equals(PlayerRoster.getMySide()) && !side.equals(lastSide)) {
      lastSide = side;
      String uid = GameModule.getUserId();   // VASSAL's own roster key (the password): only inside VASSAL's roster commands
      Command c = new PlayerRoster.Remove(pr, uid).append(new PlayerRoster.Add(pr, uid, myName(), side));
      c.execute(); gm.sendAndLog(c);
    }
    // the room's player list shows the seats: "Mark (Macedonian command cards & Macedonian Centre)"
    VASSAL.build.module.ServerConnection sc = gm.getServer();
    if (sc instanceof ChatServerConnection && sc.isConnected()) {
      ChatServerConnection s = (ChatServerConnection) sc; Player p = s.getUserInfo();
      String name = myName() + (seatNames.isEmpty() ? "" : " (" + String.join(" & ", seatNames) + ")");
      if (p != null && !name.equals(p.getName()) && !name.equals(lastRoomName)) { lastRoomName = name; s.setUserInfo(new SimplePlayer(p.getId(), name, p.getStatus())); }
    }
    if (window != null && window.isShowing()) window.refresh();
  }

  static PlayerRoster roster() { List<PlayerRoster> l = GameModule.getGameModule().getComponentsOf(PlayerRoster.class); return l.isEmpty() ? null : l.get(0); }

  /** VASSAL's own side controls out of sight: its "Choose side" step and its Retire / Switch Side button. */
  public static void hideSideControls() {
    try {
      GameModule gm = GameModule.getGameModule();
      for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) gm.getGameState().removeGameSetupStep(r);
      for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) { Object b = VassalHooks.retireButton(r); if (b instanceof JComponent && ((JComponent) b).isVisible()) { ((JComponent) b).setVisible(false); gm.getToolBar().revalidate(); } }
    } catch (Exception e) { /* VASSAL shows them */ }
  }

  static boolean inGameRoom() {
    GameModule gm = GameModule.getGameModule(); if (gm == null || !(gm.getServer() instanceof ChatServerConnection)) return false;
    ChatServerConnection s = (ChatServerConnection) gm.getServer(); if (!s.isConnected()) return false;
    Room r = s.getRoom(); return r != null && !ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName());
  }

  private void logged(TableEvent e) {
    if (!e.logged()) return;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    Command c = new EventCmd(this, e.key(), e.args);
    c.execute(); gm.sendAndLog(c);
    try { Path p = seatsFile.get(); if (p != null) SeatsFile.append(p, e); } catch (Exception x) { /* the log has it */ }
  }

  // ---------------------------------------------------------------- GameComponent and CommandEncoder

  @Override public void setup(boolean gameStarting) {
    if (!gameStarting) { if (window != null) { window.dispose(); window = null; } host = null; lastSide = null; }
  }
  @Override public Command getRestoreCommand() {
    TableHost h = host; return h == null || h.record().rows.isEmpty() ? null : new RecCmd(this, h.record().encode());
  }

  @Override public Command decode(String s) {
    if (s.startsWith(MSG)) return new MsgCmd(this, s.substring(MSG.length()));
    if (s.startsWith(REC)) return new RecCmd(this, s.substring(REC.length()));
    if (s.startsWith(NOTE)) return new NoteCmd(this, s.substring(NOTE.length()));
    if (s.startsWith(EVENT)) {
      String[] p = s.substring(EVENT.length()).split("\t", -1);
      List<String> a = new ArrayList<>(); for (int i = 1; i < p.length; i++) a.add(SeatText.dec(p[i]));
      return new EventCmd(this, p[0], a);
    }
    return null;
  }
  @Override public String encode(Command c) {
    if (c instanceof MsgCmd) return MSG + ((MsgCmd) c).text;
    if (c instanceof RecCmd) return REC + ((RecCmd) c).text;
    if (c instanceof NoteCmd) return NOTE + ((NoteCmd) c).text.replace('\t', ' ').replace('\u001b', ' ');
    if (c instanceof EventCmd) { StringBuilder b = new StringBuilder(EVENT).append(((EventCmd) c).key); for (String a : ((EventCmd) c).args) b.append('\t').append(SeatText.enc(a)); return b.toString(); }
    return null;
  }

  /** Field text in an event line (no tabs, newlines or ESC). */
  static final class SeatText {
    static String enc(String s) { return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8); }
    static String dec(String s) { return java.net.URLDecoder.decode(s, java.nio.charset.StandardCharsets.UTF_8); }
  }

  static final class MsgCmd extends Command {
    final TableLink l; final String text; MsgCmd(TableLink l, String t) { this.l = l; text = t; }
    @Override protected void executeCommand() {
      TableHost h = l.host; if (h == null) return;
      try { TableMsg m = TableMsg.decode(text); SwingUtilities.invokeLater(() -> { if (l.host == h) h.receive(m); }); } catch (RuntimeException e) { /* not ours */ }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  static final class RecCmd extends Command {
    final TableLink l; final String text; RecCmd(TableLink l, String t) { this.l = l; text = t; }
    @Override protected void executeCommand() {
      SeatRecord r; try { r = SeatRecord.decode(text); } catch (RuntimeException e) { return; }
      boolean local = GameModule.getGameModule().getGameState().isLoadingInBackground();   // a file opened here, not a game received
      SwingUtilities.invokeLater(() -> l.restored(r, local));
    }
    @Override protected Command myUndoCommand() { return null; }
  }
  static final class EventCmd extends Command {
    final TableLink l; final String key; final List<String> args; EventCmd(TableLink l, String k, List<String> a) { this.l = l; key = k; args = a; }
    @Override protected void executeCommand() {
      GameModule gm = GameModule.getGameModule(); Chatter ch = gm == null ? null : gm.getChatter();
      if (ch != null) ch.show("* " + TableStrings.t((k, x) -> l.strings.t(k, x), key, args.toArray()));
    }
    @Override protected Command myUndoCommand() { return null; }
  }
  static final class NoteCmd extends Command {
    final TableLink l; final String text; NoteCmd(TableLink l, String t) { this.l = l; text = t; }
    @Override protected void executeCommand() { for (Consumer<String> c : l.onBroadcast) c.accept(text); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
}
