// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.ChatServerFactory;
import VASSAL.chat.Room;
import VASSAL.chat.node.NodeClientFactory;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.vassal.HandService;
import java.awt.Window;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Hidden hands between two real copies of the module (Napoleonics' HiddenOnlineCheck, ported; Mark, 31 Dec 2026: "can we
 * use the bot to test it ?"): two Vassal players, each with its own home (so its own identity and hand keys), in one game
 * room on a local Vassal server, the cards dealt by the fair play service's local dev server. Varrobot plays each side on
 * its own computer through the module's own act(), from that computer's copy of the game only.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5070 -URL null
 *   xvfb-run -a java -Duser.home=H1 -Dccnepue.hiddenHands=true -Dccue.diceUrl=.. -Dccue.diceKey=.. -cp "out:build/mod:$V/*" ccnepue.vassal.HiddenOnlineCheck host <vmod> <out> 5070 <code> <options,-> <stop>
 *   xvfb-run -a java -Duser.home=H2 ... join <vmod> <out> 5070 <code> <options,-> <stop>
 * stop > 0: after so many actions each writes what its whole memory holds (a heap dump), saves the game and quits. Run
 * again with stop 0 and -Dresume=true: the host opens its save in the room, the other joins, and they play to the end,
 * where both must show every card. Then every card a player could not see at the stop is looked for, by its salt (random
 * bytes known only with the card), in that player's memory and save of that moment: none may be there, while the player's
 * own cards must be (so the search is known to work). -Dmail=true: by email, one visit at a time (see mail()).
 */
public final class HiddenOnlineCheck {
  static PrintStream log; static String out, role; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  static void both(String f, int secs) throws Exception { mark(f + "-" + role); for (int i = 0; i < secs * 4 && !(on(f + "-host") && on(f + "-join")); i++) Thread.sleep(250); }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  /** The game as text: its records (the end record kept on each computer left out), for "both hold the same game". */
  static String digest(Game g) { return String.join("\n", held(g.encodedHistory())); }
  /** As ServerPlay.held (0.0.96): the records without the end record each computer keeps for itself (so this runs on 0.0.95 too). */
  static List<String> held(List<String> h) { int n = h.size(); while (n > 0 && h.get(n - 1).startsWith("NOTE|HANDS|")) n--; return new ArrayList<>(h.subList(0, n)); }

  public static void main(String[] a) throws Exception {
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String code = a[4]; int stop = Integer.parseInt(a[6]);
    Set<String> opts = new TreeSet<>(Arrays.asList(a[5].split(","))); opts.remove("-"); boolean resume = Boolean.getBoolean("resume"), host = role.equals("host");
    if (System.getProperty("ccnepue.testReports") == null) System.setProperty("ccnepue.testReports", "off");
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/" + role + (resume ? "-2" : "-1") + (Boolean.getBoolean("mail") ? "-" + System.currentTimeMillis() : "") + ".log"), true, "UTF-8"); HiddenPlay.WATCH_MS = 3000;
    try { run(vmod, port, code, opts, stop, resume, host); } catch (Throwable t) { t.printStackTrace(log); fails++; }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
  /** Shuts the dialogs a player would click through (OK / Yes / Close), keeping the module's own windows. */
  static void dialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccnepue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;
            if ("Table".equals(d.getTitle()) || ccnepue.ui.I18n.t("ui.diceTray.title").equals(d.getTitle()) || ccnepue.ui.I18n.t("ui.first.hintsTitle").equals(d.getTitle())) continue;
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            JButton pick = null; StringBuilder sb = new StringBuilder();
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); sb.append('[').append(bt).append("] "); if (pick == null && bt.matches("(?i)ok|finish|yes|close|continue")) pick = b; }
            log.println("DIALOG '" + d.getTitle() + "' " + sb);
            final JButton p = pick; SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static void buttons(java.awt.Container c, List<JButton> l) { for (java.awt.Component x : c.getComponents()) { if (x instanceof JButton) l.add((JButton) x); if (x instanceof java.awt.Container) buttons((java.awt.Container) x, l); } }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  static Object call(CCNepUEModule m, String name, Class<?>[] types, Object... args) throws Exception { Method x = CCNepUEModule.class.getDeclaredMethod(name, types); x.setAccessible(true); return x.invoke(m, args); }
  /** The Table's host on this computer (null: none). */
  static ccue.table.TableHost th(CCNepUEModule m) {
    try { java.lang.reflect.Field f = CCNepUEModule.class.getDeclaredField("table"); f.setAccessible(true); Object l = f.get(m); return l == null ? null : ((ccue.vassal.TableLink) l).host(); }
    catch (Exception e) { return null; }
  }
  static int seatedOthers(CCNepUEModule m) { try { return ((Set<?>) call(m, "takenChoices", new Class<?>[0])).size(); } catch (Exception e) { return 0; } }

  static void run(String vmod, int port, String code, Set<String> opts, int stop, boolean resume, boolean host) throws Exception {
    dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCNepUEModule m = CCNepUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, host ? "Mark" : "Nick"); JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875);
      Properties p = new Properties(); p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(2500); idle();
    File save = new File(out, role + ".vsav");
    if (Boolean.getBoolean("mail")) { mail(gm, m, code, opts, host); return; }
    String mySide = host ? "Bottom" : "Top";
    if (host) {
      if (resume) { SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInBackground(save)); for (int i = 0; i < 240 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250); }
      else SwingUtilities.invokeAndWait(() -> { try { m.claimSide(mySide); call(m, "startNew", new Class<?>[] { String.class, Set.class }, code, opts); } catch (Exception e) { e.printStackTrace(log); } });
      idle();
      SwingUtilities.invokeAndWait(() -> { try { call(m, "hostOnline", new Class<?>[0]); } catch (Exception e) { e.printStackTrace(log); } });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && r.getName().contains("'s Game - ")) break; Thread.sleep(300); }
      log.println("HOSTED in room " + (room(gm) == null ? null : room(gm).getName()));
      for (int i = 0; i < 360 && !on((resume ? "again-" : "") + "hello"); i++) { Thread.sleep(500); if (i % 20 == 19) log.println("waiting: room " + room(gm) + ", seated others " + seatedOthers(m)); }
      for (int i = 0; i < 40 && th(m) == null; i++) Thread.sleep(250);
      if (th(m) != null) {   // the Table: the host lays out one a side, both Ready, Start
        for (int i = 0; i < 180 && th(m).record().rows.size() < 2; i++) Thread.sleep(500);
        log.println("TABLE players " + th(m).record().rows.size());
        SwingUtilities.invokeAndWait(() -> { th(m).request(ccue.table.TableMsg.Kind.LAYOUT, "1", "1"); th(m).request(ccue.table.TableMsg.Kind.READY, "1"); });
        for (int i = 0; i < 180 && !th(m).canStart(); i++) Thread.sleep(500);
        log.println("TABLE seats " + th(m).record().encode() + "; blockers " + th(m).startBlockers());
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.START)); Thread.sleep(2500);
      } else {
        for (int i = 0; i < 360 && !on((resume ? "again-" : "") + "seated"); i++) Thread.sleep(500);
        Thread.sleep(2500);
        if (!resume && m.game.historySize() == 0) SwingUtilities.invokeAndWait(() -> m.startGame());
      }
    } else {
      Class<?> lobby = Class.forName("ccnepue.vassal.Lobby");
      Method rm = lobby.getDeclaredMethod("rooms"); rm.setAccessible(true);
      Method cn = lobby.getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      List<Room> rooms = null; long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 90000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> { try { @SuppressWarnings("unchecked") List<Room> l = (List<Room>) rm.invoke(null); got[0] = l; } catch (Exception e) { e.printStackTrace(log); } });
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      check(rooms != null && !rooms.isEmpty(), "the host's room is found"); if (rooms == null || rooms.isEmpty()) return;
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> ((ChatServerConnection) gm.getServer()).setRoom(r0));
      for (int i = 0; i < 120 && m.game == null; i++) Thread.sleep(250);
      mark((resume ? "again-" : "") + "hello");
      for (int i = 0; i < 40 && th(m) == null; i++) Thread.sleep(250);
      if (th(m) != null) {   // the Table: seated by the host's layout, then Ready
        for (int i = 0; i < 240 && (th(m).record().row(th(m).myTag()) == null || !th(m).record().row(th(m).myTag()).seated()); i++) Thread.sleep(250);
        log.println("TABLE seated " + th(m).record().row(th(m).myTag()));
        SwingUtilities.invokeAndWait(() -> th(m).request(ccue.table.TableMsg.Kind.READY, "1"));
      } else {
        Thread.sleep(3000); SwingUtilities.invokeAndWait(() -> { if (m.mySide() == null) m.claimSide(mySide); });
        mark((resume ? "again-" : "") + "seated");
      }
    }
    for (int i = 0; i < 360 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
    check(m.game != null && m.game.hiddenHands(), "the game uses hidden hands (" + (m.game == null ? null : m.game.historySize() + " actions, my side " + m.mySide()) + ")");
    if (m.game == null || !m.game.hiddenHands()) return;
    // Varrobot plays this side on this computer
    Side me0 = m.mySide();
    if (th(m) != null) { ccue.table.SeatRecord.Row tr = th(m).record().row(th(m).myTag()); if (tr != null && tr.army() != null) me0 = Side.valueOf(tr.army()); }
    final Side me = me0; log.println("PLAYS " + me);
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(host ? 1 : 2); RandomPlayer rp = new RandomPlayer(r); int[] n = new int[4]; long quiet = System.currentTimeMillis(); int seen = -1;
    long end = System.currentTimeMillis() + Integer.getInteger("secs", 500) * 1000L;
    while (System.currentTimeMillis() < end) {
      int[] st = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; if (g.phase() == Game.Phase.OVER || stop > 0 && g.historySize() >= stop) { st[0] = 9; return; }
        for (Card c : g.hand(me.other())) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) n[2]++;
        n[3]++;
        Decision d = g.decision(); if (d == null || d.side != me || !m.canActOn(d) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty()) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;   // still being opened
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; st[0] = 1; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (st[0] == 9) break;
      int h = m.game.historySize(); if (h != seen) { if (h / 50 != seen / 50) log.println("at " + h + " actions, " + m.game.phase() + " " + new java.util.Date()); seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 60000) { check(false, "stuck at " + h + " actions: " + m.game.decision() + ", busy " + m.serviceBusy + ", claim " + m.hidden.claimRefused); break; }
      Thread.sleep(st[0] == 1 ? 25 : 60);
    }
    Thread.sleep(3000);
    log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game.historySize() + " in the game, " + m.game.phase());
    check(n[1] == 0, "no step refused"); check(n[2] == 0, "the other side's hand never seen here (" + n[3] + " looks)");
    String gid = m.game.hiddenGame();
    if (stop > 0) {   // quit part-way: what this computer holds now
      StringBuilder un = new StringBuilder(), own = new StringBuilder();
      SwingUtilities.invokeAndWait(() -> { for (Side s : Side.values()) for (Hands.Slot x : m.game.hiddenHeld(s)) (s == me ? own : un).append(x.k).append('\n'); });
      write("unseen-" + role, un); write("own-" + role, own); write("game-" + role, new StringBuilder(digest(m.game)));
      File hp = new File(out, role + ".hprof"); hp.delete();
      java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(hp.getPath(), false);
      SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(3000);
      write("save-" + role, new StringBuilder(new String(Files.readAllBytes(save.toPath()), StandardCharsets.ISO_8859_1)));
      check(save.length() > 1000, "saved (" + save.length() + " bytes)"); both("stopped", 60); String o = read("game-" + (host ? "join" : "host"));
      check(o.equals(read("game-" + role)), "both computers hold the same game"); return;
    }
    check(m.game.phase() == Game.Phase.OVER, "the game was played to its end");
    for (int i = 0; i < 160 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> m.panel.refresh()); Thread.sleep(250); }
    check(m.game.hiddenPublished(), "at the end every card is shown"); both("over", 90); Thread.sleep(1500);
    write("end-" + role, new StringBuilder(digest(m.game))); both("ended", 60);
    check(read("end-host").equals(read("end-join")), "both computers end with the same game");
    if (!on(role + ".hprof")) return;
    Map<String, String> salt = new HashMap<>(); for (Hands.Card c : HandService.published(gid)) salt.put(String.valueOf(c.k), c.salt);
    Set<String> unseen = words(read("unseen-" + role)), mine = words(read("own-" + role));
    Set<String> want = new HashSet<>(); for (String k : unseen) if (salt.get(k) != null) want.add(salt.get(k)); for (String k : mine) if (salt.get(k) != null) want.add(salt.get(k));
    check(!want.isEmpty(), "the cards held at the stop are known by their salts (" + want.size() + ")"); if (want.isEmpty()) return;
    Set<String> held = scan(new File(out, role + ".hprof"), want); int leaks = 0, own = 0;
    for (String k : unseen) if (held.contains(salt.get(k))) { leaks++; log.println("LEAK " + k); } for (String k : mine) if (held.contains(salt.get(k))) own++;
    check(leaks == 0, "none of the " + unseen.size() + " cards unseen at the stop was in this computer's memory"); check(own == mine.size(), "its own " + own + " of " + mine.size() + " were (the search works)");
    String saved = read("save-" + role); int inSave = 0; for (String k : unseen) if (salt.get(k) != null && saved.contains(salt.get(k))) inSave++;
    check(inSave == 0, "no card unseen at the stop was in the saved game");
  }
  static Set<String> words(String s) { Set<String> w = new TreeSet<>(); for (String x : s.trim().split("\n")) if (!x.isEmpty()) w.add(x); return w; }

  /**
   * By email (-Dmail=true): one visit of one player, on their own, the other's copy shut. The host's first visit sets the
   * game out; each visit opens it, plays while it is this side's move, and quits. Run host and join in turn (a shell loop,
   * same <out>); "over" is written once a visit finds the game over. -Dconcede=true: this visit concedes (to reach the end).
   */
  static void mail(GameModule gm, CCNepUEModule m, String code, Set<String> opts, boolean host) throws Exception {
    boolean first = !on("room"), take = Boolean.getBoolean("take");
    if (System.getProperty("discord") != null) {   // signed in (the service's stand-in Discord): with -Dtake=true, the same player on another computer
      String url = ccue.vassal.DiceService.url, state = ccue.vassal.RoomLink.Notes.linkUrl(url, ccue.vassal.ServerPlay.playerSecret()).replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
      int sc = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url + "/discord/callback?code=" + System.getProperty("discord") + "&state=" + state)).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).statusCode();
      check(sc == 200 && ccue.vassal.RoomLink.Notes.me(url, ccue.vassal.ServerPlay.playerSecret()).linked, "signed in with Discord");
    }
    if (first) {
      SwingUtilities.invokeAndWait(() -> { try { m.claimSide("Bottom"); call(m, "startNew", new Class<?>[] { String.class, Set.class }, code, opts); m.server.wanted = true; } catch (Exception e) { e.printStackTrace(log); } });
      idle(); SwingUtilities.invokeLater(() -> m.startGame());
    } else { String id = read("room"); SwingUtilities.invokeLater(() -> m.server.open(id, gm.getPlayerWindow(), host ? "BOTTOM" : "TOP", take)); }
    for (int i = 0; i < 300 && (m.game == null || m.game.historySize() == 0 || m.server.link() == null); i++) Thread.sleep(200);
    check(m.game != null && m.server.link() != null && m.game.hiddenHands(), "the by-email game is open, with hidden hands"); if (m.game == null || m.server.link() == null) return;
    if (first) write("room", new StringBuilder(m.server.link().game)); Thread.sleep(2500);
    Side me = m.mySide();
    if (take || Boolean.getBoolean("look")) { for (int i = 0; i < 40 && m.game.hand(me).stream().anyMatch(Card::isHidden); i++) Thread.sleep(250);
      log.println("HAND " + m.game.hand(me) + ", refused " + m.hidden.claimRefused); }
    for (int i = 0; i < 120 && m.server.playingBack(); i++) Thread.sleep(250);   // the moves since the last visit shown first (act() refuses meanwhile)
    if (Boolean.getBoolean("concede")) SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.CONCEDE, me.name())));
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(m.game.historySize()); RandomPlayer rp = new RandomPlayer(r); int[] n = new int[3]; int from = m.game.historySize(); long quiet = System.currentTimeMillis();
    while (System.currentTimeMillis() - quiet < 6000 && m.game.phase() != Game.Phase.OVER) {
      boolean[] did = { false };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; for (Card c : g.hand(me.other())) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) n[2]++;
        Decision d = g.decision(); if (d == null || d.side != me || !m.canActOn(d) || m.serviceBusy) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x != null) try { m.act(x); n[0]++; did[0] = true; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (did[0]) quiet = System.currentTimeMillis(); Thread.sleep(60);
    }
    Thread.sleep(2500); String mine = digest(m.game); int size = held(m.game.encodedHistory()).size();
    log.println("VISIT me " + me + ", from " + from + " to " + size + ", " + n[0] + " played here, now " + m.game.decision() + " published " + m.game.hiddenPublished());
    check(n[1] == 0 && n[2] == 0, "nothing refused, the other hand never seen");
    boolean stuck = m.game.decision() != null && m.game.decision().side == me && m.game.phase() != Game.Phase.OVER; check(!stuck, "waiting for the other player, not stuck");
    if (m.game.phase() == Game.Phase.OVER) { for (int i = 0; i < 80 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> m.panel.refresh()); Thread.sleep(250); } if (on("over")) check(m.game.hiddenPublished(), "both have seen the end: every card is shown"); mark("over"); }
    else write("at-" + size, new StringBuilder(mine));
    if (!first && on("at-" + from)) log.println("(opened where the other left it)");
  }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }
  /** Which of the words (all of one length, plain ASCII) the file holds, as one-byte or two-byte text. */
  static Set<String> scan(File f, Set<String> words) throws IOException {
    Set<String> got = new HashSet<>(); int len = words.iterator().next().length(); Map<Integer, List<String>> first = new HashMap<>();
    for (String w : words) first.computeIfAbsent(w.charAt(0) << 16 | w.charAt(1) << 8 | w.charAt(2), k -> new ArrayList<>()).add(w);
    byte[] b = new byte[1 << 24]; int keep = 0, r; int over = len * 2;
    try (InputStream in = new FileInputStream(f)) {
      while ((r = in.read(b, keep, b.length - keep)) > 0) {
        int n = keep + r;
        for (int i = 0; i + over <= n; i++) for (int step = 1; step <= 2; step++) {
          List<String> l = first.get((b[i] & 255) << 16 | (b[i + step] & 255) << 8 | (b[i + 2 * step] & 255)); if (l == null) continue;
          for (String w : l) { boolean ok = true; for (int j = 3; j < len && ok; j++) ok = b[i + j * step] == w.charAt(j); if (ok) got.add(w); }
        }
        keep = Math.min(over, n); System.arraycopy(b, n - keep, b, 0, keep);
      }
    }
    return got;
  }
}
