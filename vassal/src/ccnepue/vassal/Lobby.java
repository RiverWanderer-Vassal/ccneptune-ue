// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.ServerConnection;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.HybridClient;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.SimpleRoom;
import ccnepue.ui.I18n;
import java.awt.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Starting and joining games online in one step (ccnapoleonics-ue #352, "Starting up: Learn, New game, Join, Open";
 * built first in CCA, 14 Nov 2026). Uses the connection the player chose in VASSAL (the game server or Direct
 * Connection, peer to peer) and never changes VASSAL's settings.
 * <ul>
 * <li>Hosting: connect if not connected, then make a room named for the game and go into it (server); on Direct
 *     Connection there are no rooms: the host is shown his address to pass on.</li>
 * <li>Joining: the open rooms on this module's server, the player's own first; one click goes in,
 *     and VASSAL synchronises from the players already there. On Direct Connection: the host's address.</li>
 * </ul>
 * Copied from CCA for Neptune (29 Dec 2026). Possibly core: nothing here is the game's but the strings.
 */
final class Lobby {
  private Lobby() {}
  /** Every room this module makes starts with this, so Join lists only Neptune UE games. */
  static final String PREFIX = "CCAUE ";

  static ServerConnection server() { return GameModule.getGameModule().getServer(); }
  static ChatServerConnection chat() {
    ServerConnection s = server();
    return s instanceof ChatServerConnection ? (ChatServerConnection) s : null;
  }
  /** The connection the player chose in VASSAL is Direct Connection (peer to peer: no rooms, no server). */
  static boolean direct() {
    try {   // VASSAL builds the connection afresh on each connect from the server chosen in its preferences
      Properties p = ccue.vassal.VassalHooks.serverProperties(VASSAL.chat.ServerAddressBook.getInstance());
      if (p != null && p.getProperty(VASSAL.chat.ChatServerFactory.TYPE_KEY) != null) return VASSAL.chat.peer2peer.P2PClientFactory.P2P_TYPE.equals(p.getProperty(VASSAL.chat.ChatServerFactory.TYPE_KEY));
    } catch (Exception | LinkageError e) { }
    ServerConnection s = server();
    Object d = s instanceof HybridClient ? ((HybridClient) s).getDelegate() : s;
    return d instanceof VASSAL.chat.peer2peer.P2PClient;
  }
  /** Direct Connection's listening port: the one VASSAL is listening on once connected, else as chosen in VASSAL. */
  static String listenPort() {
    try {
      ChatServerConnection c = chat(); Object d = c instanceof HybridClient ? ((HybridClient) c).getDelegate() : c;
      if (d instanceof VASSAL.chat.peer2peer.P2PClient && ((VASSAL.chat.peer2peer.P2PClient) d).isConnected()) {
        Player me = ((VASSAL.chat.peer2peer.P2PClient) d).getUserInfo();
        if (me instanceof VASSAL.chat.peer2peer.P2PPlayer && ((VASSAL.chat.peer2peer.P2PPlayer) me).getInfo() != null && ((VASSAL.chat.peer2peer.P2PPlayer) me).getInfo().getPort() > 0) return String.valueOf(((VASSAL.chat.peer2peer.P2PPlayer) me).getInfo().getPort());
      }
    } catch (RuntimeException | LinkageError e) { }
    try {
      Properties p = ccue.vassal.VassalHooks.serverProperties(VASSAL.chat.ServerAddressBook.getInstance());
      String v = p == null ? null : p.getProperty(VASSAL.chat.peer2peer.P2PClientFactory.P2P_LISTEN_PORT);
      if (v != null && !v.isEmpty()) return v;
    } catch (Exception | LinkageError e) { }
    return "5050";
  }
  /** The other players at this table (my room, the Main Room aside). */
  static List<VASSAL.chat.Player> others() {
    List<VASSAL.chat.Player> l = new ArrayList<>(); ChatServerConnection s = chat(); if (s == null || !connected()) return l;
    VASSAL.chat.Room here = s.getRoom(); if (here == null || inMainRoom()) return l;
    VASSAL.chat.Player me = s.getUserInfo();
    for (VASSAL.chat.Player p : here.getPlayerList()) if (me == null || !p.getId().equals(me.getId())) l.add(p);
    return l;
  }
  /** Among these players, the room's owner (the host), else the first. */
  static VASSAL.chat.Player hostOf(List<VASSAL.chat.Player> others) {
    ChatServerConnection s = chat(); VASSAL.chat.Room here = s == null ? null : s.getRoom();
    String owner = here instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) here).getOwner() : null;
    for (VASSAL.chat.Player p : others) if (p.getId().equals(owner)) return p;
    return others.get(0);
  }
  /** Get the game from… (#50): this copy replaced by another player's through VASSAL's synchronise (as CCN's OnlineTable). */
  static void pullFrom(VASSAL.chat.Player from) {
    ChatServerConnection s = chat(); if (s == null || from == null) return;
    VASSAL.chat.ui.SynchAction.clearSynchRoom();   // VASSAL holds back a second synchronisation with the same room within 15 s
    GameModule.getGameModule().getGameState().setModified(false);   // replaced by the table's copy: no "Save game?"
    new VASSAL.chat.ui.SynchAction(from, s).actionPerformed(null);
  }
  /** Connected to a server and in its Main Room (#43): a game started there is sent to no one. */
  static boolean inMainRoom() {
    ChatServerConnection c = chat(); if (c == null || !connected() || direct()) return false;
    VASSAL.chat.Room r = c.getRoom(); if (r == null) return false;
    return lobby(r);
  }
  /** The server's Main Room (where everyone arrives), not a game's room. */
  static boolean lobby(Room r) {
    ChatServerConnection c = chat();
    if (c instanceof VASSAL.chat.node.NodeClient) return ((VASSAL.chat.node.NodeClient) c).isDefaultRoom(r);
    return ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName());
  }
  /** Leave the server (the start page's Disconnect, as CCN's: Mark, 20 Nov 2026, could not start a game against the computer from the Main Room). */
  static void disconnect() { ServerConnection s = server(); if (s != null && s.isConnected()) s.setConnected(false); }
  static boolean connected() { ServerConnection s = server(); return s != null && s.isConnected(); }

  /** Connect (off the screen's thread), then run {@code then} on it; a failure is said in the chat. */
  static void connect(Runnable then) {
    ServerConnection s = server();
    if (s == null) return;
    if (s.isConnected()) { then.run(); return; }
    GameModule.getGameModule().warn(I18n.t("ui.lobby.connecting"));
    new Thread(() -> {
      try { s.setConnected(true); } catch (RuntimeException e) { /* reported below */ }
      long t0 = System.currentTimeMillis();
      while (!s.isConnected() && System.currentTimeMillis() - t0 < 20000) try { Thread.sleep(200); } catch (InterruptedException e) { return; }
      SwingUtilities.invokeLater(() -> {
        if (s.isConnected()) then.run();
        else GameModule.getGameModule().warn(I18n.t("ui.lobby.cannotConnect"));
      });
    }, "ccnepue-connect").start();
  }

  /** The room for a game (CCN's standard, Mark 14 Nov 2026): "&lt;host&gt;'s Game - &lt;battle&gt;", with " (n)" after "Game",
   *  from 1, only when that name is already open on the server. The battle is the scenario's name, without its date. */
  static String roomName(String battle, String host, java.util.Collection<String> taken) {
    String who = host.replace('/', ' ').trim(), what = battle == null ? "" : battle.replace('/', ' ').replaceAll("\\s+", " ").trim();
    String name = who + "'s Game - " + what;
    for (int n = 1; taken.contains(name); n++) name = who + "'s Game (" + n + ") - " + what;
    return name;
  }
  /** The names of the rooms open on the server now. */
  static java.util.Set<String> openRooms() {
    java.util.Set<String> t = new java.util.HashSet<>(); ChatServerConnection c = chat();
    Room[] rs = null; try { rs = c == null ? null : c.getAvailableRooms(); } catch (RuntimeException e) { }
    if (rs != null) for (Room r : rs) if (r != null && r.getName() != null) t.add(r.getName());
    return t;
  }

  /** Host a game: connect, then go into a room of its own (server), or show the address to pass on (Direct). */
  static void host(Component near, String battle, Runnable whenIn) {
    connect(() -> {
      if (direct()) { showAddress(near); whenIn.run(); return; }
      ChatServerConnection c = chat(); if (c == null) return;
      String name = roomName(battle, GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME) == null ? I18n.t("ui.lobby.anonHost") : CCNepUEModule.shownName(), openRooms());
      c.setRoom(new SimpleRoom(name));
      GameModule.getGameModule().warn(I18n.t("ui.lobby.hosting", name));
      whenIn.run();
    });
  }

  /** This computer's address for Direct Connection, as the other player types it (address:port). */
  static String myAddress() {
    try {   // VASSAL's own lookup: the address the internet sees, else this computer's own
      String ext = VASSAL.chat.ServerAddressBook.getExternalAddress();
      String loc = VASSAL.chat.ServerAddressBook.getLocalAddress();
      String a = ext != null && !ext.isEmpty() && !ext.contains("?") ? ext : loc;
      if (a != null && !a.isEmpty()) return a + ":" + listenPort() + (loc != null && !loc.equals(a) ? "   (" + I18n.t("ui.lobby.sameNetwork", loc + ":" + listenPort()) + ")" : "");
    } catch (RuntimeException | LinkageError e) { }
    try {
      ChatServerConnection c = chat(); Object d = c instanceof HybridClient ? ((HybridClient) c).getDelegate() : c;
      if (d instanceof VASSAL.chat.peer2peer.P2PClient) {
        Player me = ((VASSAL.chat.peer2peer.P2PClient) d).getUserInfo();
        if (me instanceof VASSAL.chat.peer2peer.P2PPlayer) {
          org.litesoft.p2pchat.PeerInfo pi = ((VASSAL.chat.peer2peer.P2PPlayer) me).getInfo();
          if (pi != null && pi.getAddresses() != null) return pi.getAddresses() + ":" + pi.getPort();
        }
      }
    } catch (RuntimeException | LinkageError e) { }
    return null;
  }
  static void showAddress(Component near) {
    JTextField f = new JTextField(I18n.t("ui.lobby.findingAddress"), 30); f.setEditable(false);
    new Thread(() -> { String a = myAddress(); SwingUtilities.invokeLater(() -> { f.setText(a == null ? I18n.t("ui.lobby.addressUnknown") : a); f.selectAll(); }); }, "ccnepue-address").start();   // VASSAL asks the internet for it: off the screen's thread
    JPanel p = new JPanel(new BorderLayout(0, 6)); p.add(new JLabel("<html><body style='width:360px'>" + I18n.t("ui.lobby.directHost") + "</body></html>"), BorderLayout.NORTH); p.add(f, BorderLayout.CENTER);
    JOptionPane.showMessageDialog(near, p, I18n.t("ui.lobby.title"), JOptionPane.INFORMATION_MESSAGE);
  }

  /** Direct Connection: connect to the host at this address (address:port, the port 5050 if left out). */
  static boolean joinDirect(String address) {
    try {
      String a = address.trim(); if (a.isEmpty()) return false;
      if (!a.contains(":")) a = a + ":5050";
      ChatServerConnection c = chat(); Object d = c instanceof HybridClient ? ((HybridClient) c).getDelegate() : c;
      if (!(d instanceof VASSAL.chat.peer2peer.P2PClient)) return false;
      org.litesoft.p2pchat.PendingPeerManager ppm = (org.litesoft.p2pchat.PendingPeerManager) ccue.vassal.VassalHooks.pendingPeers(d);
      if (ppm == null) return false;
      ppm.addNewPeer(org.litesoft.p2pchat.PeerInfo.deFormat(a + " " + a));
      GameModule.getGameModule().warn(I18n.t("ui.lobby.directSent", a));
      return true;
    } catch (Exception | LinkageError e) { return false; }
  }

  /** This module's open rooms, the player's own first (a room he is named in, to rejoin after a dropped line). */
  static List<Room> rooms() {
    List<Room> l = new ArrayList<>();
    ChatServerConnection c = chat(); if (c == null) return l;
    Room[] rs; try { rs = c.getAvailableRooms(); } catch (RuntimeException e) { return l; }
    if (rs == null) return l;
    String me = CCNepUEModule.shownName();
    for (Room r : rs) if (r != null && r.getName() != null && !lobby(r)) l.add(r);   // every game room (the server's rooms are this module's)
    l.sort(Comparator.comparing((Room r) -> !(r.getName().startsWith(me + "'s Game") || r.getName().contains(" - " + me + " - "))).thenComparing(Room::getName));
    return l;
  }
  static String roomText(Room r) {
    String n = r.getName().startsWith(PREFIX) ? r.getName().substring(PREFIX.length()) : r.getName();   // rooms named before 0.1.101 began "CCAUE "
    List<Player> ps = r.getPlayerList();
    StringBuilder who = new StringBuilder();
    if (ps != null) for (Player p : ps) who.append(who.length() > 0 ? ", " : "").append(p.getName());
    String v = hostVersion(r);   // #47: the host's module version, from the status VASSAL sends with each player
    return "<html><b>" + esc(n) + "</b>" + (v == null ? "" : " &nbsp;<font size=-1>" + esc(I18n.t("ui.lobby.version", v)) + "</font>")
        + "<br><font size=-1>" + I18n.t("ui.lobby.players", ps == null ? 0 : ps.size(), esc(who.toString())) + "</font></html>";
  }
  /** A player's module version, from his VASSAL status, or null. */
  static String versionOf(Player p) {
    try { VASSAL.chat.PlayerStatus st = p.getStatus(); if (st instanceof VASSAL.chat.SimpleStatus) { String v = ((VASSAL.chat.SimpleStatus) st).getModuleVersion(); return v == null || v.isEmpty() ? null : v; } } catch (RuntimeException e) { }
    return null;
  }
  /** The version of the module the room's host (its owner, else its first player) is using. */
  static String hostVersion(Room r) {
    String owner = r instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) r).getOwner() : null;
    Player h = null; List<Player> ps = r.getPlayerList(); if (ps != null) for (Player p : ps) { if (h == null) h = p; if (p.getId().equals(owner)) h = p; }
    return h == null ? null : versionOf(h);
  }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }

  /** Join: this module's games on the server (or, on Direct Connection, the host's address). {@code watch} is told
   *  whether the player chose Watch (to look on) instead of Join. */
  static void showJoin(Component near, Consumer<Boolean> joined) {
    connect(() -> {
      if (direct()) {
        String a = JOptionPane.showInputDialog(near, I18n.t("ui.lobby.directJoin"), I18n.t("ui.lobby.title"), JOptionPane.QUESTION_MESSAGE);
        if (a != null && joinDirect(a)) joined.accept(false);
        return;
      }
      Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
      if (ccue.ui.OneWindow.front("ccnepue.lobby.join")) return;   // one window of each kind (core standards)
      JDialog d = new JDialog(w, I18n.t("ui.lobby.joinTitle"), Dialog.ModalityType.MODELESS); ccue.ui.OneWindow.track("ccnepue.lobby.join", d);
      DefaultListModel<Room> model = new DefaultListModel<>();
      JList<Room> list = new JList<>(model);
      list.setCellRenderer((lst, r, i, sel, foc) -> { JLabel l = new JLabel(roomText(r)); l.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6)); l.setOpaque(true); l.setBackground(sel ? new Color(0xc9d6f0) : Color.WHITE); return l; });
      JLabel none = new JLabel(I18n.t("ui.lobby.none"), SwingConstants.CENTER);
      Runnable fill = () -> { Room keep = list.getSelectedValue(); model.clear(); for (Room r : rooms()) model.addElement(r); if (keep != null) for (int i = 0; i < model.size(); i++) if (model.get(i).getName().equals(keep.getName())) list.setSelectedIndex(i); if (list.getSelectedIndex() < 0 && !model.isEmpty()) list.setSelectedIndex(0); none.setVisible(model.isEmpty()); };
      JButton join = new ccue.ui.ReadableButton(I18n.t("ui.lobby.join")), watch = new ccue.ui.ReadableButton(I18n.t("ui.lobby.watch")), refresh = new ccue.ui.ReadableButton(I18n.t("ui.lobby.refresh")), close = new ccue.ui.ReadableButton(I18n.t("ui.module.close"));
      join.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.lobby.joinTip"))); watch.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.lobby.watchTip")));
      Consumer<Boolean> go = w8 -> { Room r = list.getSelectedValue(); if (r == null) return; ChatServerConnection c = chat(); if (c == null) return; c.setRoom(r); d.dispose(); joined.accept(w8); };
      join.addActionListener(e -> go.accept(false)); watch.addActionListener(e -> go.accept(true));
      refresh.addActionListener(e -> fill.run()); close.addActionListener(e -> d.dispose());
      list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.accept(false); } });
      javax.swing.Timer t = new javax.swing.Timer(3000, e -> fill.run()); t.start();   // rooms come and go
      d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });
      JPanel p = new JPanel(new BorderLayout(6, 6)); p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
      p.add(new JLabel(I18n.t("ui.lobby.joinHead")), BorderLayout.NORTH);
      JPanel mid = new JPanel(new BorderLayout()); mid.add(new JScrollPane(list), BorderLayout.CENTER); mid.add(none, BorderLayout.SOUTH);
      p.add(mid, BorderLayout.CENTER);
      JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      // (no classic-module rooms for Neptune: CCA's LegacyRooms is not ported)
      b.add(refresh); b.add(watch); b.add(join); b.add(close);
      p.add(b, BorderLayout.SOUTH);
      d.setContentPane(p); d.setSize(560, 420); d.setLocationRelativeTo(near);
      fill.run();
      d.getRootPane().setDefaultButton(join);
      d.setVisible(true);
    });
  }

  /** The games most recently played here (logs and saves under the logs folder), newest first. */
  static List<File> recentGames(File logsRoot, int max) {
    List<File> l = new ArrayList<>();
    File[] dirs = logsRoot.listFiles(File::isDirectory);
    if (dirs != null) for (File dir : dirs) {
      File[] fs = dir.listFiles((x, n) -> n.endsWith(".vlog") || n.endsWith(".vsav"));
      if (fs != null) Collections.addAll(l, fs);
      File[] games = dir.listFiles(f -> f.isDirectory() && !f.getName().equals("Videos"));   // one folder per game: "Game NNN" (from 0.1.45), by Game ID (from 0.1.101)
      if (games != null) for (File g : games) { File[] gs = g.listFiles((x, n) -> n.endsWith(".vlog") || n.endsWith(".vsav")); if (gs != null) Collections.addAll(l, gs); }
    }
    l.sort(Comparator.comparingLong(File::lastModified).reversed());
    return l.size() > max ? new ArrayList<>(l.subList(0, max)) : l;
  }
  /** Open: the recent games, or any save or log through VASSAL's own file chooser. */
  static void showOpen(Component near, File logsRoot) {
    List<File> recent = recentGames(logsRoot, 12);
    Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
    JDialog d = new JDialog(w, I18n.t("ui.lobby.openTitle"), Dialog.ModalityType.APPLICATION_MODAL);
    DefaultListModel<File> model = new DefaultListModel<>(); for (File f : recent) model.addElement(f);
    JList<File> list = new JList<>(model);
    SimpleDateFormat df = new SimpleDateFormat("d MMM yyyy HH:mm");
    list.setCellRenderer((lst, f, i, sel, foc) -> {
      File sc = f.getParentFile().getParentFile() != null && !f.getParentFile().getParentFile().equals(logsRoot) ? f.getParentFile().getParentFile() : f.getParentFile();   // the scenario's folder (a game's own folder inside it)
      JLabel l = new JLabel("<html><b>" + esc(sc.getName()) + "</b> · " + esc(f.getName()) + "<br><font size=-1>" + df.format(new Date(f.lastModified())) + "</font></html>");
      l.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6)); l.setOpaque(true); l.setBackground(sel ? new Color(0xc9d6f0) : Color.WHITE); return l;
    });
    if (!model.isEmpty()) list.setSelectedIndex(0);
    JButton open = new ccue.ui.ReadableButton(I18n.t("ui.lobby.open")), other = new ccue.ui.ReadableButton(I18n.t("ui.lobby.openOther")), close = new ccue.ui.ReadableButton(I18n.t("ui.module.close"));
    Runnable go = () -> { File f = list.getSelectedValue(); if (f == null) return; d.dispose(); GameModule.getGameModule().getGameState().loadGameInBackground(f); };
    open.addActionListener(e -> go.run());
    other.addActionListener(e -> { d.dispose(); GameModule.getGameModule().getGameState().loadGame(false); });   // VASSAL's "Load Game or Log", never the legacy continuation (Mark, 20 Nov 2026; loadGame() means continuation)
    close.addActionListener(e -> d.dispose());
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });
    JPanel p = new JPanel(new BorderLayout(6, 6)); p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    p.add(new JLabel(I18n.t(recent.isEmpty() ? "ui.lobby.noRecent" : "ui.lobby.recent")), BorderLayout.NORTH);
    p.add(new JScrollPane(list), BorderLayout.CENTER);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT)); b.add(other); b.add(open); b.add(close);
    p.add(b, BorderLayout.SOUTH);
    ccue.ui.FrontDoor.available(open, !recent.isEmpty(), null);
    d.setContentPane(p); d.setSize(560, 440); d.setLocationRelativeTo(near);
    d.getRootPane().setDefaultButton(recent.isEmpty() ? other : open);
    d.setVisible(true);
  }

  /** The waiting room: who is in the host's room, refreshed, until the game starts or the host closes it. */
  static JDialog waiting(Component near, java.util.function.Supplier<String> seats, java.util.function.BooleanSupplier started) {
    Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
    Window open = ccue.ui.OneWindow.get("ccnepue.lobby.waiting");
    if (open instanceof JDialog) { ccue.ui.OneWindow.front("ccnepue.lobby.waiting"); return (JDialog) open; }   // one window of each kind (core standards)
    JDialog d = new JDialog(w, I18n.t("ui.lobby.waitingTitle"), Dialog.ModalityType.MODELESS); ccue.ui.OneWindow.track("ccnepue.lobby.waiting", d);
    JLabel body = new JLabel(); body.setVerticalAlignment(SwingConstants.TOP); body.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
    Runnable fill = () -> {
      ChatServerConnection c = chat(); Room r = c == null ? null : c.getRoom();
      StringBuilder sb = new StringBuilder("<html><body style='width:340px'><b>" + I18n.t("ui.lobby.waitingHead") + "</b>");
      if (r != null && !direct()) sb.append("<br><font size=-1>").append(esc(r.getName().startsWith(PREFIX) ? r.getName().substring(PREFIX.length()) : r.getName())).append("</font>");
      sb.append("<br><br>").append(seats.get()).append("<br><br><i>").append(I18n.t("ui.lobby.waitingNote")).append("</i></body></html>");
      body.setText(sb.toString());
    };
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.module.close")); close.addActionListener(e -> d.dispose());
    JPanel p = new JPanel(new BorderLayout()); p.add(body, BorderLayout.CENTER);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT)); b.add(close); p.add(b, BorderLayout.SOUTH);
    d.setContentPane(p); fill.run(); d.pack(); d.setSize(Math.max(400, d.getWidth()), Math.max(230, d.getHeight()));
    if (near != null && near.isShowing()) { Point pt = near.getLocationOnScreen(); d.setLocation(pt.x + near.getWidth() - d.getWidth() - 30, pt.y + 60); }
    javax.swing.Timer t = new javax.swing.Timer(2000, e -> { if (started.getAsBoolean()) d.dispose(); else { fill.run(); } });
    t.start();
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });
    d.setVisible(true);
    return d;
  }
}
