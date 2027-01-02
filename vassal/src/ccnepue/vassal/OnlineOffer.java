// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.Scenario;
import ccnepue.ui.I18n;
import ccue.vassal.OfferChannel;
import ccue.vassal.OfferScreen;
import VASSAL.build.GameModule;
import VASSAL.build.module.ServerConnection;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.SimpleRoom;
import java.awt.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Find an opponent (core v0.145.0 Offer and Join, from CCN UE's UeChannel): Neptune's online room as an Offer channel.
 *  The battle on this board goes up in a room of its own on the Vassal server, named after the battle; the first player
 *  to come into the room is the opponent (Vassal sends them the game). Withdrawn, this player goes back to the server's
 *  Main Room, or off the server if the offer connected to it. Tools › Find an opponent…. */
final class OnlineOffer implements OfferChannel<Scenario> {
  private Timer watch;
  private String room;
  private boolean seated, withdrawn, wasConnected, lost, hosted;

  /** The channels this player has (the online room, where Vassal's server is not a Direct Connection). */
  static List<OfferChannel<Scenario>> channels() {
    List<OfferChannel<Scenario>> l = new ArrayList<>();
    if (GameModule.getGameModule() != null && server() != null && !direct()) l.add(new OnlineOffer());
    return l;
  }

  /** Opens the Offer screen for the battle on the board, the player at the side given (BOTTOM 0, TOP 1). */
  static void open(Component owner, Scenario sc, int side) {
    List<OfferChannel<Scenario>> ch = channels();
    boolean any = false; for (OfferChannel<Scenario> c : ch) any |= c.canPlay(sc, side);
    if (!any) { javax.swing.JOptionPane.showMessageDialog(owner, I18n.t("ui.offer.none"), I18n.t("ui.offer.title"), javax.swing.JOptionPane.INFORMATION_MESSAGE); return; }
    new OfferScreen<>(owner, sc, side, ch, new OfferScreen.Host<Scenario>() {
      @Override public String t(String key, Object... args) { return I18n.t(key, args); }
      @Override public String name(Scenario s) { return s.name; }
      @Override public Set<String> off() { return OnlineOffer.off(); }
      @Override public void setOff(Set<String> o) { OnlineOffer.setOff(o); }
    }).start();
  }

  // the unticked channels, by id, in the module's own settings (hidden: no row in the Settings window)
  static VASSAL.configure.StringConfigurer offPref() {
    GameModule gm = GameModule.getGameModule();
    if (gm == null) return null;
    VASSAL.configure.Configurer c = gm.getPrefs().getOption("ccnepue.OFFER_OFF");
    if (c instanceof VASSAL.configure.StringConfigurer) return (VASSAL.configure.StringConfigurer) c;
    VASSAL.configure.StringConfigurer s = new VASSAL.configure.StringConfigurer("ccnepue.OFFER_OFF", null, "");
    gm.getPrefs().addOption(null, s);
    return s;
  }
  static Set<String> off() {
    VASSAL.configure.StringConfigurer s = offPref(); Set<String> o = new HashSet<>();
    if (s != null && s.getValueString() != null) for (String x : s.getValueString().split(",")) if (!x.trim().isEmpty()) o.add(x.trim());
    return o;
  }
  static void setOff(Set<String> o) { VASSAL.configure.StringConfigurer s = offPref(); if (s == null) return; s.setValue(String.join(",", new TreeSet<>(o))); try { GameModule.getGameModule().getPrefs().save(); } catch (java.io.IOException ignored) { } }

  static ChatServerConnection server() {
    ServerConnection s = GameModule.getGameModule().getServer();
    return s instanceof ChatServerConnection ? (ChatServerConnection) s : null;
  }
  static ChatServerConnection inner() { ChatServerConnection s = server(); return s instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) s).getDelegate() : s; }
  /** Peer to peer (Vassal's Direct Connection): no rooms. */
  static boolean direct() { ChatServerConnection s = inner(); return s != null && s.getClass().getName().contains("peer2peer"); }
  /** Vassal's Main Room, which is never a game. */
  static boolean lobby(Room r) {
    ChatServerConnection c = inner();
    if (c instanceof VASSAL.chat.node.NodeClient) return ((VASSAL.chat.node.NodeClient) c).isDefaultRoom(r);
    return ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName());
  }
  /** "Name's Game: Battle", with a number after it when that room is already open. */
  static String roomName(String battle, String me, Set<String> taken) {
    String base = me + "'s Game: " + battle, n = base;
    for (int i = 2; taken.contains(n); i++) n = base + " (" + i + ")";
    return n;
  }

  @Override public String id() { return "ue"; }
  @Override public String name() { return I18n.t("ui.offer.chanUE"); }
  @Override public boolean canPlay(Scenario sc, int side) { return sc != null; }

  @Override public void offer(Scenario sc, int side, Listener l) {
    ChatServerConnection s0 = server(); wasConnected = s0 != null && s0.isConnected();
    if (s0 == null) { l.failed(I18n.t("ui.offer.noServer")); return; }
    final long since = System.currentTimeMillis();
    if (!wasConnected) try { s0.setConnected(true); } catch (RuntimeException e) { l.failed(I18n.t("ui.offer.noServer")); return; }
    // connect, then make the room, then watch it (the server answers in its own time: looked at every half second)
    watch = new Timer(500, e -> {
      ChatServerConnection c = server();
      if (c == null) { stopWatch(); l.failed(I18n.t("ui.offer.noServer")); return; }
      if (!hosted) {
        if (!c.isConnected()) { if (System.currentTimeMillis() - since > 20000) { stopWatch(); l.failed(I18n.t("ui.offer.noServer")); } return; }
        Set<String> taken = new HashSet<>(); for (Room r : c.getAvailableRooms()) if (r != null && r.getName() != null) taken.add(r.getName());
        c.setRoom(new SimpleRoom(roomName(sc.name, String.valueOf(GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME)), taken)));
        hosted = true; return;
      }
      Room now = c.isConnected() ? c.getRoom() : null;
      if (room == null) {
        if (now != null && !lobby(now)) { room = now.getName(); l.opened(new Invitation(this, room)); ((Timer) e.getSource()).setDelay(1500); }
        else if (System.currentTimeMillis() - since > 25000) { stopWatch(); l.failed(I18n.t("ui.offer.noServer")); }
        return;
      }
      if (now == null || !room.equals(now.getName())) { stopWatch(); if (!seated) l.failed(I18n.t("ui.offer.leftRoom")); return; }
      Player self = c.getUserInfo(); String me = String.valueOf(GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME)), who = null;   // the first player who comes into the room
      for (Player p : now.getPlayerList()) if (p != null && (self == null ? !me.equals(p.getName()) : !p.equals(self))) { who = p.getName(); break; }
      if (who != null && !seated) { seated = true; l.seated(who); l.begun(); stopWatch(); }
    });
    watch.start();
  }

  @Override public void join(Invitation inv, int side, Listener l) {
    l.failed(I18n.t("ui.offer.joinHere"));   // (a room is joined from Vassal's server panel, Tools › Play online…)
  }

  @Override public void withdraw() { withdrawn = true; stopWatch(); if (hosted) leave(); }
  @Override public void lost() { lost = true; withdraw(); }
  /** Out of the room: off the server if this offer connected to it (or another place won), else back to the Main Room. */
  private void leave() {
    ChatServerConnection s = server();
    if (s == null || !s.isConnected()) return;
    if (!wasConnected || lost) { s.setConnected(false); return; }
    Room now = s.getRoom();
    if (now != null && lobby(now)) return;
    for (Room r : s.getAvailableRooms()) if (r != null && lobby(r)) { s.setRoom(r); return; }
  }
  private void stopWatch() { if (watch != null) { watch.stop(); watch = null; } }
}
