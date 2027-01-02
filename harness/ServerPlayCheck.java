// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
import VASSAL.build.GameModule;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import ccnepue.vassal.CCNepUEModule;
import ccue.engine.Side;
import ccue.vassal.RoomLink;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Turn-based games held online (ServerPlay, ported from CCN UE), in the real Vassal Player: two runs, two users with
 * their own Vassal homes, against the fair play service's local dev server (fairplay-service: npm run dev, with a
 * .dev.vars test key). As CCN's harness/ServerPbemHarness, without anticipated answers (Neptune has none).
 *   xvfb-run java -Dccue.diceUrl=http://127.0.0.1:8787 -Duser.home=<home A> -cp ... ServerPlayCheck send <vmod> <out>
 *   xvfb-run java ... -Duser.home=<home B> ... ServerPlayCheck receive <vmod> <out>
 *   then send again with home A: the sender reopens it from its list (the opponent's moves played back), and so on.
 * send: as the Bottom side, start 001 "By email" (held online) and play to the other side's decision; or, with a game
 *   already in this home's list, reopen it from the list and play this side's part.
 * receive: open the game by its code (no file), check it is the sender's game action for action, and play this side's part.
 * Each run checks the room holds every action, in order. Results in <out>/server_<mode>.log, ending ALL OK.
 */
public class ServerPlayCheck {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    if (System.getProperty("ccnepue.testReports") == null) System.setProperty("ccnepue.testReports", "off");
    System.setProperty("ccnepue.moveDays", System.getProperty("ccnepue.moveDays", "3"));
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/server_" + mode + ".log", true), true, "UTF-8");
    NepHarnessDialogs.start(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion() + " service " + ccue.vassal.DiceService.url);
    final String who = mode.equals("send") ? "sender" : "receiver";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw"); });
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 860));
    CCNepUEModule m = CCNepUEModule.getInstance();
    Object server = field(m, "server");
    idle(); Thread.sleep(1500); idle();
    @SuppressWarnings("unchecked") Map<String, String> games = (Map<String, String>) call(server.getClass(), null, "games");
    File codeFile = new File(out, "code.txt");
    if (mode.equals("send") && !games.isEmpty() && codeFile.exists()) mode = "reopen";
    log.println("MODE " + mode + " list " + games);

    if (mode.equals("send")) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      idle(); Thread.sleep(1000); idle();
      SwingUtilities.invokeAndWait(() -> { try {
        Method c = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Bottom");
        Method s = CCNepUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        TreeSet<String> opts = new TreeSet<>(); for (String o : System.getProperty("opts", "").split(",")) if (!o.isEmpty()) opts.add(o);   // e.g. -Dopts=SECURE_DICE (hidden hands with it)
        s.invoke(m, System.getProperty("scen", "001"), opts);
        setField(server, "wanted", true);   // what New game › By email sets (Setup.whereNext)
      } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(800); idle();
      SwingUtilities.invokeAndWait(() -> m.startGame()); idle();
      for (int w = 0; w < 150 && field(server, "link") == null; w++) Thread.sleep(200);
      RoomLink link = (RoomLink) field(server, "link");
      check(link != null, "By email: the game is held online (room opened)");
      if (link == null) { log.println("FAILURES " + fails); Runtime.getRuntime().halt(1); }
      Files.write(codeFile.toPath(), link.game.getBytes("UTF-8"));
      RoomLink.State st = link.state();
      log.println("CODE " + link.game + " seat " + field(server, "seat") + " scenario '" + st.scenario + "' timer " + st.moveDays);
      check(st.scenario.startsWith(System.getProperty("scen", "001") + " "), "the room's label is the code, then the battle's name (" + st.scenario + ")");
      check(st.moveDays == 3, "the move timer chosen at the start is on the room");
      play(m, server, out);
    } else {
      String code = read(out, "code.txt");
      boolean known = games.containsKey(code);
      SwingUtilities.invokeAndWait(() -> call(server.getClass(), server, "open", code, gm.getPlayerWindow()));
      for (int w = 0; w < 150 && (field(server, "link") == null || m.game() == null); w++) Thread.sleep(200);
      idle();
      int pb = (Integer) field(server, "playedBack");
      List<String> h = Arrays.asList(read(out, "last.txt").split("\n"));
      log.println("OPENED at " + (m.game() == null ? -1 : m.game().historySize()) + " of " + h.size() + ", playing back " + pb);
      for (int w = 0; w < 600 && Boolean.TRUE.equals(call(server.getClass(), server, "playingBack")); w++) Thread.sleep(200);
      idle(); Thread.sleep(1000); idle();
      check(m.game() != null && field(server, "link") != null, (known ? "reopened from this computer's list" : "opened by its code, with no file") + ", seat " + field(server, "seat"));
      check(pb > 0, "the opponent's moves since this player last had the game are played back one by one (" + pb + ")");
      check(m.game().encodedHistory().equals(h), "the game is the other player's game, action for action (" + m.game().historySize() + ")");
      Side mine = Side.valueOf((String) field(server, "seat"));
      Object ms = call(CCNepUEModule.class, m, "mySide"); check(ms == mine, "this screen plays the room's seat (" + ms + ")");
      snap(gm, out + "/" + mode + "_opened.png");
      play(m, server, out);
    }
    RoomLink link = (RoomLink) field(server, "link");
    List<String> room = new ArrayList<>(); for (RoomLink.Action x : link.actions(0, (String) field(server, "seat"), (RoomLink.SeatToken) field(server, "token"))) room.add(x.action);
    check(room.equals(m.game().encodedHistory()), "the room holds every action, in order (" + room.size() + ")");
    RoomLink.State st = link.state();
    check(st.awaiting == null || !st.awaiting.seat.equals(field(server, "seat")), "the room now waits for the other seat (" + (st.awaiting == null ? "over" : st.awaiting.seat + " " + st.awaiting.kind) + ")");
    snap(gm, out + "/" + mode + "_end.png");
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  /** Plays this seat's decisions until the other side's own decision (or the end). */
  static void play(CCNepUEModule m, Object server, String out) throws Exception {
    Random r = new Random(Long.getLong("seed", 7) + m.game().historySize()); RandomPlayer rp = new RandomPlayer(r);
    int acts = 0;
    for (int i = 0; i < 300 && m.game().phase() != Game.Phase.OVER; i++) {
      final String[] what = new String[1];
      SwingUtilities.invokeAndWait(() -> {
        Decision d = m.game().decision();
        if (d == null || d.side == null || !m.canAct(d.side)) { what[0] = "THEIRS"; return; }
        Action x = rp.choose(m.game());
        try { m.act(x); what[0] = "ACT"; } catch (IllegalArgumentException e) { what[0] = "REJ"; log.println("REJECTED " + x + ": " + e.getMessage()); }
      });
      
      if ("THEIRS".equals(what[0])) { log.println("THEIR DECISION at " + m.game().historySize() + ": " + m.game().decision()); break; }
      if ("ACT".equals(what[0])) acts++;
      if (acts > 0 && acts % 10 == 0) idle();
    }
    idle(); Thread.sleep(2500);   // the last sends
    log.println("PLAYED " + acts + " actions, history " + m.game().historySize());
    Files.write(Paths.get(out, "last.txt"), String.join("\n", m.game().encodedHistory()).getBytes("UTF-8"));
  }

  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static void snap(GameModule gm, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try {
      JFrame w = gm.getPlayerWindow(); java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new File(f));
    } catch (Exception e) { e.printStackTrace(log); } });
  }
  static String read(String out, String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), "UTF-8").trim(); }
  static Object field(Object o, String name) throws Exception {
    for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { }
    throw new NoSuchFieldException(name);
  }
  static void setField(Object o, String name, Object v) throws Exception { Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); f.set(o, v); }
  static Object call(Class<?> c, Object o, String name, Object... args) {
    for (Method mm : c.getDeclaredMethods()) if (mm.getName().equals(name) && mm.getParameterCount() == args.length) {
      try { mm.setAccessible(true); return mm.invoke(o, args); } catch (Exception e) { e.printStackTrace(log); return null; }
    }
    throw new RuntimeException("no method " + name);
  }
}

/** Answers Vassal's and the module's dialogs so the run never waits (the first enabled OK/Yes/Close; the move timer's default). */
final class NepHarnessDialogs {
  static void start(PrintStream log) {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccnepue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb + texts(d.getContentPane()));
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue|no")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static void buttons(java.awt.Container c, List<JButton> out) { for (java.awt.Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof java.awt.Container) buttons((java.awt.Container) k, out); } }
  static String texts(java.awt.Container c) { StringBuilder sb = new StringBuilder(); for (java.awt.Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(((JLabel) k).getText()).append(" | "); if (k instanceof java.awt.Container) sb.append(texts((java.awt.Container) k)); } return sb.toString(); }
}
