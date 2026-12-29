import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.ChatServerFactory;
import VASSAL.chat.Room;
import VASSAL.chat.node.NodeClientFactory;
import ccnepue.engine.*;
import ccnepue.vassal.CCNepUEModule;
import ccue.engine.Side;
import java.io.*;
import java.lang.reflect.Method;
import java.util.*;
import javax.swing.*;

/**
 * Two Vassal clients on a local game server (as CCA UE's LobbyHarness): one hosts with New game › Online, the other
 * joins the room. Checks the room is made and found, the joiner receives the set-out battle and takes the other side,
 * both see the same game once it starts, each plays its own side's decisions, and the records stay equal. With the
 * Table (when the module has one): the joiner is seated by the host's layout, both press Ready, the host starts.
 *   java -cp &lt;VASSAL lib&gt;/* VASSAL.chat.node.Server -port 5051 -URL null &amp;
 *   xvfb-run java -Drole=host -Duser.home=&lt;home A&gt; -cp &lt;VASSAL lib&gt;/*:build/harness LobbyHarness &lt;vmod&gt; &lt;out&gt; &lt;steps&gt;
 *   xvfb-run java -Drole=join -Duser.home=&lt;home B&gt; ... (the same)
 * Each home needs the module's preferences with a player name and password (RealName=, SecretName=).
 * -Dpointer=true: the host turns its pointer on (Alt + click) and moves it; the joiner must see the finger.
 */
public class LobbyHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccnepue.testReports") == null) System.setProperty("ccnepue.testReports", "off");
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    String role = System.getProperty("role", "host"); boolean host = role.equals("host");
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/lobby-" + role + ".log"), true, "UTF-8");
    CCNepHarness.log = log;
    CCNepHarness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule(); CCNepUEModule m = CCNepUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0); });
    Properties p = new Properties();
    p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
    p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, System.getProperty("port", "5051"));
    SwingUtilities.invokeAndWait(() -> VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p));   // this test's own home folder: nothing real changes
    Thread.sleep(2500); CCNepHarness.idle();
    String code = System.getProperty("scen", "N01");
    String hostSide = System.getProperty("hostSide", "Bottom"), joinSide = hostSide.equals("Bottom") ? "Top" : "Bottom";
    Class<?> lobby = Class.forName("ccnepue.vassal.Lobby");
    if (host) {
      // New game › (Bottom) › Where: Online: set out, then host the room
      SwingUtilities.invokeAndWait(() -> { try {
        Method c = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, hostSide);
        Method s = CCNepUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, code, new TreeSet<String>());
        Method bn = CCNepUEModule.class.getDeclaredMethod("battleName"); bn.setAccessible(true);
        Method h = lobby.getDeclaredMethod("host", java.awt.Component.class, String.class, Runnable.class); h.setAccessible(true);
        h.invoke(null, gm.getPlayerWindow(), bn.invoke(m), (Runnable) () -> log.println("HOST in the room"));
      } catch (Exception e) { e.printStackTrace(log); } });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && r.getName().contains("'s Game - ")) break; Thread.sleep(300); }
      log.println("HOSTED in room: " + (room(gm) == null ? null : room(gm).getName()));
      Thread.sleep(1500); CCNepHarness.idle();
      CCNepHarness.snap(gm, out + "/3_waiting.png");
      tw = System.currentTimeMillis();
      if (th(m) != null) {   // the Table: the joiner says hello, the host lays out the seats, everyone Ready, Start
        log.println("TABLE window: " + (th(m).isHost() ? "host" : "not host") + "; rows " + th(m).record().rows.size());
        while (System.currentTimeMillis() - tw < 90000 && th(m).record().rows.size() < 2) Thread.sleep(500);
        log.println("TABLE players: " + th(m).record().rows.size());
        SwingUtilities.invokeAndWait(() -> { th(m).request(ccue.table.TableMsg.Kind.LAYOUT, "1", "1"); th(m).request(ccue.table.TableMsg.Kind.READY, "1"); });
        while (System.currentTimeMillis() - tw < 90000 && !th(m).canStart()) Thread.sleep(500);
        log.println("TABLE seats: " + th(m).record().encode() + "; blockers " + th(m).startBlockers());
        CCNepHarness.snap(gm, out + "/3a_table.png");
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.START));
        Thread.sleep(2500);
        log.println("TABLE started: " + th(m).record().started + "; my seats " + m.seats(Side.TOP) + "/" + m.seats(Side.BOTTOM));
      }
      while (th(m) == null && System.currentTimeMillis() - tw < 90000) { Room r = room(gm); if (r != null && r.getPlayerList().size() >= 2 && seatedOthers(m) >= 1) break; Thread.sleep(500); }
      log.println("OTHER PLAYER in: " + (room(gm) == null ? 0 : room(gm).getPlayerList().size()) + " players; seated others " + seatedOthers(m));
      Thread.sleep(1500);
      if (m.game().historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && m.game().historySize() == 0) Thread.sleep(300);
      log.println("STARTED history " + m.game().historySize());
    } else {
      Method rm = lobby.getDeclaredMethod("rooms"); rm.setAccessible(true);
      Method cn = lobby.getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      List<Room> rooms = new ArrayList<>(); long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 60000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> { try { @SuppressWarnings("unchecked") List<Room> l = (List<Room>) rm.invoke(null); got[0] = l; } catch (Exception e) { e.printStackTrace(log); } });
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      log.println("JOIN sees rooms: " + (rooms == null ? null : rooms.size()) + (rooms == null || rooms.isEmpty() ? "" : " first " + rooms.get(0).getName()));
      if (rooms == null || rooms.isEmpty()) { log.println("RESULT FAIL no room"); Runtime.getRuntime().halt(1); }
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> ((ChatServerConnection) gm.getServer()).setRoom(r0));
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && m.game() == null) Thread.sleep(300);
      log.println("JOINED: battle received " + (m.game() == null ? null : m.game().scenario.name));
      Thread.sleep(2000);
      for (int i = 0; i < 30 && th(m) == null; i++) Thread.sleep(300);
      if (th(m) != null) {   // the Table: seated by the host's layout, then Ready
        long tt = System.currentTimeMillis();
        while (System.currentTimeMillis() - tt < 60000 && (th(m).record().row(th(m).myTag()) == null || !th(m).record().row(th(m).myTag()).seated())) Thread.sleep(300);
        log.println("JOINER seated at the Table: " + th(m).record().row(th(m).myTag()));
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.READY, "1"));
        CCNepHarness.snap(gm, out + "/3j_table.png");
        tt = System.currentTimeMillis();
        while (System.currentTimeMillis() - tt < 60000 && !th(m).record().started) Thread.sleep(300);
        log.println("JOINER sees Table started: " + th(m).record().started + "; my seats " + m.seats(Side.TOP) + "/" + m.seats(Side.BOTTOM) + "; roster " + VASSAL.build.module.PlayerRoster.getMySide());
      } else
        SwingUtilities.invokeAndWait(() -> { try { Method c = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, joinSide); } catch (Exception e) { e.printStackTrace(log); } });
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 90000 && (m.game() == null || m.game().historySize() == 0)) Thread.sleep(300);
      log.println("SAW START: history " + (m.game() == null ? -1 : m.game().historySize()));
      CCNepHarness.snap(gm, out + "/4_joined.png");
    }
    // each plays its own side
    Side me = Side.valueOf((host ? hostSide : joinSide).toUpperCase());
    if (th(m) != null) { ccue.table.SeatRecord.Row r = th(m).record().row(th(m).myTag()); if (r != null && r.army() != null) me = Side.valueOf(r.army()); }
    final Side mine0 = me;
    log.println("PLAYS " + me + "; canAct mine " + m.canAct(me) + ", other " + m.canAct(me.other()));
    RandomPlayer rp = new RandomPlayer(new Random(host ? 7 : 11));
    long tp = System.currentTimeMillis(); int mine = 0; final int[] rejected = { 0 };
    while (m.game() != null && m.game().historySize() < steps && m.game().phase() != Game.Phase.OVER && System.currentTimeMillis() - tp < 240000) {
      Decision d = m.game().decision();
      if (d != null && d.side == mine0 && m.canActOn(d)) {
        SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { if (rejected[0]++ < 5) log.println("REJECTED " + e.getMessage()); } });
        mine++; Thread.sleep(120);
      } else Thread.sleep(200);
    }
    { long s0 = System.currentTimeMillis(), quiet = s0; String last = "";   // settle: quiet for 10 s, at most 60 s
      while (System.currentTimeMillis() - s0 < 60000 && System.currentTimeMillis() - quiet < 10000) {
        List<String> h = m.game() == null ? Collections.emptyList() : m.game().encodedHistory();
        String now = h.size() + ":" + (h.isEmpty() ? "" : h.get(h.size() - 1)); if (!now.equals(last)) { last = now; quiet = System.currentTimeMillis(); } Thread.sleep(250); } }
    if (Boolean.getBoolean("pointer") && m.game() != null) {   // the pointer: the host's finger on the joiner's screen
      java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) pf.get(m);
      if (host) {
        final JComponent b = gp.board();
        for (int k = 0; k < 26; k++) {
          final int kk = k;
          SwingUtilities.invokeAndWait(() -> {
            long t = System.currentTimeMillis(); int x = b.getWidth() / 3 + kk * 4, y = b.getHeight() / 2;
            java.awt.event.MouseEvent e = kk == 0 ? new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_CLICKED, t, java.awt.event.InputEvent.ALT_DOWN_MASK | java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1)
              : new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_MOVED, t, 0, x, y, 0, false);
            java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e);
          });
          if (k == 0) { Thread.sleep(300); log.println("POINTER host on: " + ccue.ui.Pointer.isOn()); }
          Thread.sleep(1000);
        }
      } else {
        String seen = null; long tw = System.currentTimeMillis();
        while (seen == null && System.currentTimeMillis() - tw < 40000) {
          final String[] s = { null };
          SwingUtilities.invokeAndWait(() -> { java.util.Map<String, String> pt = ccue.ui.Pointer.pointing(); if (!pt.isEmpty()) s[0] = pt.toString(); });
          seen = s[0]; Thread.sleep(250);
        }
        log.println("POINTER joiner sees the host's finger: " + (seen != null ? "yes " + seen : "no"));
        if (seen != null) CCNepHarness.snap(gm, out + "/5_pointer_joiner.png");
      }
    }
    List<String> h = m.game() == null ? Collections.<String>emptyList() : m.game().encodedHistory();
    try (PrintWriter pw = new PrintWriter(out + "/history-" + role + ".txt", "UTF-8")) { for (String x : h) pw.println(x); }
    log.println("PLAYED " + mine + " own steps (" + rejected[0] + " refused); history " + h.size());
    log.println("RESULT DONE");
    Thread.sleep(3000);
    Runtime.getRuntime().halt(0);
  }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  /** The Table's host on this computer (null: none, or the module has no Table). */
  static ccue.table.TableHost th(CCNepUEModule m) {
    if (Boolean.getBoolean("noTable")) return null;
    try { java.lang.reflect.Field f = CCNepUEModule.class.getDeclaredField("table"); f.setAccessible(true); Object l = f.get(m); return l == null ? null : ((ccue.vassal.TableLink) l).host(); }
    catch (Exception e) { return null; }
  }
  static int seatedOthers(CCNepUEModule m) {
    try { Method t = CCNepUEModule.class.getDeclaredMethod("takenChoices"); t.setAccessible(true); return ((Set<?>) t.invoke(m)).size(); } catch (Exception e) { return 0; }
  }
}
