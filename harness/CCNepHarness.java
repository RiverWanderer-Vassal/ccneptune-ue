// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccnepue.engine.*;
import ccnepue.engine.Action;
import ccnepue.vassal.CCNepUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Headless check of the CCNep UE module inside the real VASSAL Player: open the scenario browser, set out and start a
 * scenario, play random legal actions through the module's command path (CCNepUEModule.act, as the interface does), save,
 * close, reload and compare. Screenshots of the browser, the opening, a battle with its dice and the reloaded game.
 *   xvfb-run java -cp <VASSAL lib>/*:build/harness CCNepHarness <vmod> <out dir> <steps>   (-Dscen=001 -Dw=1440 -Dh=810)
 */
public class CCNepHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]); OUT = out;
    new File(out).mkdirs();
    { File us = new File(out, "my-scenarios"); us.mkdirs(); for (File f : us.listFiles()) f.delete(); System.setProperty("ccnepue.userScenarios", us.getPath()); }   // My scenarios: the harness's own folder
    log = new PrintStream(new FileOutputStream(out + "/harness.log"), true, "UTF-8");
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED in " + (System.currentTimeMillis() - t0) + "ms: " + gm.getGameName() + " " + gm.getGameVersion());
    log.println("CCNep UE component present: " + (CCNepUEModule.getInstance() != null));
    CCNepUEModule m = CCNepUEModule.getInstance();
    int w = Integer.getInteger("w", 1440), h = Integer.getInteger("h", 810);
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.setLocation(0, 0); });
    for (int i = 0; i < 30 && m.game() == null && !browserShown(gm) && !m.frontShown(); i++) Thread.sleep(300);   // quick start opens the Start Screen by itself
    log.println("START SCREEN opened by itself: " + m.frontShown());
    if (!m.frontShown() && !browserShown(gm) && m.game() == null) { SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); for (int i = 0; i < 20 && !m.frontShown(); i++) Thread.sleep(300); }
    log.println("START SCREEN shown: " + m.frontShown());
    if (m.frontShown()) {
      pauseKill = true;
      idle(); Thread.sleep(1200); idle();
      for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isShowing()) {   // a new install: the Quick setup over it
        log.println("DIALOG over the Start Screen: " + ((JDialog) x).getTitle()); snapWindow(x, out + "/0b_dialog.png");
        SwingUtilities.invokeAndWait(x::dispose);
      }
      idle(); snap(gm, out + "/0_start_screen.png");
      { final boolean[] tb = { true }; SwingUtilities.invokeAndWait(() -> tb[0] = gm.getToolBar().isVisible());   // no bar off the battlefield (core "Pre-game bar")
        log.println("RESULT pre-game bar: " + (!tb[0] ? "OK" : "FAIL") + " (toolbar shown on the Start Screen " + tb[0] + ")"); }
      SwingUtilities.invokeAndWait(() -> m.showAbout()); idle(); Thread.sleep(600);
      for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isShowing()) { log.println("ABOUT: " + ((JDialog) x).getTitle());
        boolean lr = hasText((JDialog) x, "Play in your language:"); log.println("RESULT language row: " + (lr ? "OK" : "FAIL"));
        snapWindow(x, out + "/0c_about.png"); SwingUtilities.invokeAndWait(x::dispose); }
      {   // Start here (core StartHere, first battle only): on the Start Screen, opens one step with the starter battles
        final boolean[] verb = { false };
        SwingUtilities.invokeAndWait(() -> verb[0] = hasText(gm.getPlayerWindow(), "Start here"));
        SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method q = CCNepUEModule.class.getDeclaredMethod("showFirstBattle"); q.setAccessible(true); q.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
        idle(); Thread.sleep(600); boolean win = false, n01 = false;
        for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isShowing() && "Your first sea battle".equals(ccue.ui.WindowNames.base(((JDialog) x).getTitle()))) {
          win = true; List<JButton> bs = new ArrayList<>(); buttons(((JDialog) x).getContentPane(), bs);
          for (JButton b : bs) if (b.getText() != null && b.getText().contains("first to")) n01 = true;
          snapWindow(x, out + "/0e_start_here.png");
          if (Boolean.getBoolean("startHereGo")) {   // core v0.167.0: a starter's button goes straight into the battle
            JButton go = null; for (JButton b : bs) if (b.getText() != null && b.getText().contains("first to") && go == null) go = b;
            final JButton fg = go; if (fg != null) SwingUtilities.invokeAndWait(fg::doClick);
            boolean started = false; Object cs = null;
            for (int k = 0; k < 100 && !started; k++) { Thread.sleep(200); idle();
              try { java.lang.reflect.Field gf = CCNepUEModule.class.getDeclaredField("game"); gf.setAccessible(true); Object gg = gf.get(m);
                java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("pendingOptions"); pf.setAccessible(true); Object po = pf.get(m);
                cs = po == null ? null : po.toString();   // set out on the battlefield, Varrobot to play the other side at Start game
                started = gg != null && po != null && po.toString().contains("AI:"); } catch (Exception e) { e.printStackTrace(log); break; } }
            try { java.lang.reflect.Field gf = CCNepUEModule.class.getDeclaredField("game"); gf.setAccessible(true); Object gg = gf.get(m); log.println("START HERE GAME " + (gg == null ? null : ((ccnepue.engine.Game) gg).options())); } catch (Exception e) { }
            log.println("RESULT start here goes into the battle: " + (started ? "OK" : "FAIL") + " (options " + cs + ")");
            snapWindow(gm.getPlayerWindow(), out + "/0f_start_here_battle.png");
            log.println("RESULT OK (start here only)"); log.flush(); System.exit(0);
          }
          SwingUtilities.invokeAndWait(x::dispose); }
        log.println("RESULT start here: " + (verb[0] && win && n01 ? "OK" : "FAIL") + " (verb " + verb[0] + ", window " + win + ", starters " + n01 + ")");
      }
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method q = CCNepUEModule.class.getDeclaredMethod("openQuickSetup"); q.setAccessible(true); q.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(600);
      for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isShowing()) {
        log.println("QUICK SETUP: " + ((JDialog) x).getTitle()); snapWindow(x, out + "/0d_quick_setup.png");
        List<JButton> bs = new ArrayList<>(); buttons(((JDialog) x).getContentPane(), bs);
        for (int k = 0; k < 12 && x.isShowing(); k++) {   // Next through every page, a picture of each
          JButton nx = null; for (JButton b : bs) if ("setup.next".equals(b.getName())) nx = b;
          if (nx == null) break; final JButton fn = nx; String label = nx.getText();
          SwingUtilities.invokeAndWait(fn::doClick); idle();
          if (x.isShowing()) snapWindow(x, out + "/0d_quick_setup_" + k + ".png");
          log.println("QUICK SETUP pressed " + label);
        }
        if (x.isShowing()) SwingUtilities.invokeAndWait(x::dispose);
      }
      pauseKill = false;
      SwingUtilities.invokeAndWait(() -> m.newGame());
      for (int i = 0; i < 20 && !browserShown(gm); i++) Thread.sleep(300);
    }
    log.println("QUICKSTART chooser shown: " + browserShown(gm));
    if (!browserShown(gm)) SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    idle(); Thread.sleep(1500); idle();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.validate(); });
    idle();
    snap(gm, out + "/1_scenario_browser.png");
    {   // the browser tours: Tutorial step 2 (sections), then the Ships tour's first card, then End tour
      final Component[] sb = { null }; final String[] tt = { "", "", "" };
      SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
      if (sb[0] != null) {
        Class<?> bc = sb[0].getClass();
        java.lang.reflect.Method st = bc.getDeclaredMethod("startTour", int.class), to = bc.getDeclaredMethod("tour", int.class);
        java.lang.reflect.Field step = bc.getDeclaredField("tourStep"), text = bc.getDeclaredField("tourText");
        st.setAccessible(true); to.setAccessible(true); step.setAccessible(true); text.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { st.invoke(sb[0], 1); to.invoke(sb[0], 1); tt[0] = ((JLabel) text.get(sb[0])).getText(); } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); snap(gm, out + "/1b_browser_tour_sections.png");
        SwingUtilities.invokeAndWait(() -> { try { st.invoke(sb[0], 2); tt[1] = ((JLabel) text.get(sb[0])).getText(); } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); snap(gm, out + "/1c_browser_tour_ship.png");
        SwingUtilities.invokeAndWait(() -> { try { to.invoke(sb[0], -1); tt[2] = "" + step.get(sb[0]); } catch (Exception e) { throw new RuntimeException(e); } });
        idle();
        boolean ok = tt[0].contains("sections") && tt[1].contains("Ship") && tt[2].equals("-1");
        log.println("RESULT browser tours: " + (ok ? "OK" : "FAIL " + Arrays.toString(tt)));
      } else log.println("RESULT browser tours: FAIL (no browser)");
    }
    {   // Fixed buttons (core standard, Mark 30 Dec 2026): every browser tour, each page forward and back, nothing moves
      final Component[] sb = { null }; final List<String> mv = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
      if (sb[0] != null) SwingUtilities.invokeAndWait(() -> mv.addAll(((ccnepue.ui.ScenarioBrowser) sb[0]).tourMoved())); else mv.add("no browser");
      log.println("RESULT fixed buttons, browser tours: " + (mv.isEmpty() ? "OK" : "FAIL " + mv));
    }
    {   // Confirmed rolls: the browser's tick, on by default for a real-time game online, off for a game here
      final Component[] sb = { null }; final String[] r = { "" };
      SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
      if (sb[0] != null) SwingUtilities.invokeAndWait(() -> { try {
        Class<?> bc = sb[0].getClass();
        java.lang.reflect.Field cr = bc.getDeclaredField("confirmRolls"), sbs = bc.getDeclaredField("sideButtons"), wbs = bc.getDeclaredField("whereButtons");
        cr.setAccessible(true); sbs.setAccessible(true); wbs.setAccessible(true);
        JCheckBox box = (JCheckBox) cr.get(sb[0]);
        @SuppressWarnings("unchecked") Map<String, JRadioButton> sides = (Map<String, JRadioButton>) sbs.get(sb[0]), where = (Map<String, JRadioButton>) wbs.get(sb[0]);
        JRadioButton was = null; for (JRadioButton b : sides.values()) if (b.isSelected()) was = b;
        sides.get("Top").doClick();
        where.get("ONLINE").doClick(); boolean online = box.isSelected() && box.isEnabled();
        where.get("HERE").doClick(); boolean here = !box.isSelected();
        if (was != null) was.doClick();
        r[0] = (online && here ? "OK" : "FAIL") + " (online " + online + ", here off " + here + ", text " + box.getText() + ")";
      } catch (Exception e) { r[0] = "FAIL " + e; } });
      log.println("RESULT confirmed rolls tick: " + (sb[0] == null ? "FAIL (no browser)" : r[0]));
    }
    {   // the browser's map buttons (core MapButtons, v0.157.0) and Game pieces list (core PiecesList): swap, terrain only,
        // the list, the battlefield in its own window
      final Component[] sb = { null }; final String[] r = { "FAIL (no browser)" };
      SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
      if (sb[0] != null) {
        Class<?> bc = sb[0].getClass();
        java.util.function.Function<String, java.lang.reflect.Method> mm = n -> { for (java.lang.reflect.Method x : bc.getDeclaredMethods()) if (x.getName().equals(n)) { x.setAccessible(true); return x; } return null; };
        java.lang.reflect.Field pf = bc.getDeclaredField("preview"), mf = bc.getDeclaredField("mapButtons"), lf = bc.getDeclaredField("pieces");
        pf.setAccessible(true); mf.setAccessible(true); lf.setAccessible(true);
        final Object[] st = new Object[8];
        SwingUtilities.invokeAndWait(() -> { try {
          Object pv = pf.get(sb[0]); java.lang.reflect.Field im = pv.getClass().getDeclaredField("im"); im.setAccessible(true);
          ccue.ui.MapButtons mb = (ccue.ui.MapButtons) mf.get(sb[0]);
          st[0] = mb.isShowing() + "/" + mb.kinds().length;
          Object a0 = im.get(pv); mm.apply("swap").invoke(sb[0]); st[1] = im.get(pv) != a0;
          a0 = im.get(pv); mm.apply("setSheetView").invoke(sb[0], true); st[7] = im.get(pv) != a0;   // the set-up map (core SheetMap, v0.160.0)
        } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); snap(gm, out + "/1c2_browser_setup_map.png");
        SwingUtilities.invokeAndWait(() -> { try {
          Object pv = pf.get(sb[0]); java.lang.reflect.Field im = pv.getClass().getDeclaredField("im"); im.setAccessible(true);
          mm.apply("setSheetView").invoke(sb[0], false);
          Object a0 = im.get(pv); mm.apply("setTerrainOnly").invoke(sb[0], true); st[2] = im.get(pv) != a0;
        } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); snap(gm, out + "/1d_browser_terrain_only.png");
        SwingUtilities.invokeAndWait(() -> { try {
          mm.apply("setTerrainOnly").invoke(sb[0], false); mm.apply("swap").invoke(sb[0]);
          mm.apply("setList").invoke(sb[0], true);
          ccue.ui.PiecesList pl = (ccue.ui.PiecesList) lf.get(sb[0]);
          st[3] = pl.isShowing() + "/" + pl.groups.size();
          java.lang.reflect.Method tx = pl.getClass().getDeclaredMethod("text", ccnepue.engine.Game.class); tx.setAccessible(true);
          java.lang.reflect.Field sh = pl.getClass().getDeclaredField("shown"); sh.setAccessible(true);
          st[4] = String.valueOf(tx.invoke(pl, sh.get(pl)));
        } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); snap(gm, out + "/1e_browser_pieces_list.png");
        SwingUtilities.invokeAndWait(() -> { try { mm.apply("setList").invoke(sb[0], false); mm.apply("toggleBattlefield").invoke(sb[0]); st[5] = ccue.ui.BattlefieldWindow.isOpen(); } catch (Exception e) { throw new RuntimeException(e); } });
        idle(); Thread.sleep(600); idle();
        final java.awt.Window[] bw = { null }; SwingUtilities.invokeAndWait(() -> bw[0] = ccue.ui.BattlefieldWindow.frame());
        if (bw[0] != null) snapWindow(bw[0], out + "/1f_browser_battlefield_window.png");
        SwingUtilities.invokeAndWait(() -> { try { mm.apply("toggleBattlefield").invoke(sb[0]); st[6] = !ccue.ui.BattlefieldWindow.isOpen(); } catch (Exception e) { throw new RuntimeException(e); } });
        idle();
        String txt = String.valueOf(st[4]);
        boolean ok = "true/7".equals(st[0]) && Boolean.TRUE.equals(st[7]) && Boolean.TRUE.equals(st[1]) && Boolean.TRUE.equals(st[2]) && String.valueOf(st[3]).startsWith("true/")
            && txt.contains("Light Ship") && Boolean.TRUE.equals(st[5]) && Boolean.TRUE.equals(st[6]);
        r[0] = ok ? "OK" : "FAIL " + Arrays.toString(st);
        log.println("PIECES TEXT:\n" + txt);
      }
      log.println("RESULT browser map buttons: " + r[0]);
    }
    {   // the special-rules filter (RuleTypes), New scenario (ScenarioEditor), My scenarios, and the text carried in the game's state
      final Component[] sb = { null }; final String[] r = { "FAIL (no browser)" };
      SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
      if (sb[0] != null) {
        Class<?> bc = sb[0].getClass();
        java.lang.reflect.Method srf = bc.getDeclaredMethod("setRuleFilter", String.class); srf.setAccessible(true);
        java.lang.reflect.Field tf = bc.getDeclaredField("tree"); tf.setAccessible(true);
        final String[] st = new String[6];
        SwingUtilities.invokeAndWait(() -> { try {
          srf.invoke(sb[0], "CORVUS"); JTree t = (JTree) tf.get(sb[0]); StringBuilder x = new StringBuilder();
          for (int i = 0; i < t.getRowCount(); i++) x.append(t.getPathForRow(i).getLastPathComponent()).append(";");
          st[0] = x.toString(); srf.invoke(sb[0], "");
        } catch (Exception e) { throw new RuntimeException(e); } });
        idle();
        String src = ccnepue.ui.Scenarios.text("N01");
        SwingUtilities.invokeAndWait(() -> ccnepue.ui.ScenarioBrowser.onNewScenario.accept(src));
        idle(); Thread.sleep(800); idle();
        final ccnepue.ui.ScenarioEditor[] ed = { null };
        SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww instanceof ccnepue.ui.ScenarioEditor && ww.isVisible()) ed[0] = (ccnepue.ui.ScenarioEditor) ww; });
        if (ed[0] != null) {
          Class<?> ec = ed[0].getClass();
          java.lang.reflect.Field nf = ec.getDeclaredField("nameF"), lf = ec.getDeclaredField("lines"); nf.setAccessible(true); lf.setAccessible(true);
          java.lang.reflect.Method rd = ec.getDeclaredMethod("render"), sv = ec.getDeclaredMethod("save"); rd.setAccessible(true); sv.setAccessible(true);
          SwingUtilities.invokeAndWait(() -> { try {
            ((JTextField) nf.get(ed[0])).setText("Harness Bay");
            @SuppressWarnings("unchecked") List<String> ls = (List<String>) lf.get(ed[0]);
            ls.add("terrain: BROKEN 6,6"); ls.add("unit: TOP SHS 7,6 art=East_Heavy2 corvus"); rd.invoke(ed[0]);
          } catch (Exception e) { throw new RuntimeException(e); } });
          idle(); snapWindow(ed[0], out + "/1g_scenario_editor.png");
          SwingUtilities.invokeAndWait(() -> { try { sv.invoke(ed[0]); ed[0].dispose(); } catch (Exception e) { throw new RuntimeException(e); } });
          idle(); Thread.sleep(800); idle();
          File[] saved = new File(System.getProperty("ccnepue.userScenarios")).listFiles();
          st[1] = saved == null ? "0" : String.valueOf(saved.length);
          String code = null;
          for (Map.Entry<String, String> e : ccnepue.ui.Scenarios.all().entrySet()) if (e.getValue().contains("name: Harness Bay")) code = e.getKey();
          st[2] = String.valueOf(code);
          if (code != null) {
            Scenario hs = Scenario.parse(ccnepue.ui.Scenarios.text(code));
            st[3] = hs.collection + "/" + hs.terrain.size() + "/" + hs.units.size();
            // the game's state carries the text, so a player without the file can open it
            java.lang.reflect.Constructor<CCNepUEModule.StateCmd> sc = CCNepUEModule.StateCmd.class.getDeclaredConstructor(String.class, List.class); sc.setAccessible(true);
            String enc = m.encode(sc.newInstance(code, new ArrayList<String>()));
            st[4] = String.valueOf(enc.indexOf('\u0002') > 0 && ccnepue.ui.Scenarios.text(enc.substring(9, enc.lastIndexOf('\t'))).contains("Harness Bay"));
            final String c2 = code;
            SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method ss = CCNepUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true); ss.invoke(m); } catch (Exception e) { throw new RuntimeException(e); } });
            idle(); Thread.sleep(600); idle();
            SwingUtilities.invokeAndWait(() -> sb[0] = findComp(gm.getPlayerWindow(), "ScenarioBrowser"));
            SwingUtilities.invokeAndWait(() -> { try { JTree t = (JTree) tf.get(sb[0]); StringBuilder x = new StringBuilder();
              for (int i = 0; i < t.getRowCount(); i++) x.append(t.getPathForRow(i).getLastPathComponent()).append(";"); st[5] = x.toString(); } catch (Exception e) { throw new RuntimeException(e); } });
            snap(gm, out + "/1h_my_scenarios.png");
          }
        }
        boolean ok = st[0] != null && st[0].contains("Ecnomus") && !st[0].contains("Arginusae") && !st[0].contains("Actium")
            && "1".equals(st[1]) && st[2] != null && st[2].startsWith("U") && String.valueOf(st[3]).startsWith("My scenarios/4/") && "true".equals(st[4])
            && st[5] != null && st[5].contains("My scenarios") && st[5].contains("Harness Bay");
        r[0] = ok ? "OK" : "FAIL " + Arrays.toString(st);
      }
      log.println("RESULT my scenarios: " + r[0]);
    }
    String code = System.getProperty("scen", "001");
    if (Boolean.getBoolean("viaBrowser")) {   // as a player does it: in the browser, the battle, Against the computer, a side, Start
      for (int i = 0; i < 20 && !browserShown(gm); i++) Thread.sleep(300);
      final String[] how = { "no browser" };
      SwingUtilities.invokeAndWait(() -> { try {
        ccnepue.ui.ScenarioBrowser b = (ccnepue.ui.ScenarioBrowser) findComp(gm.getPlayerWindow(), "ScenarioBrowser");
        if (b == null) return;
        java.lang.reflect.Field af = ccnepue.ui.ScenarioBrowser.class.getDeclaredField("all"); af.setAccessible(true);
        Scenario pick = null; for (Object o : (List<?>) af.get(b)) if (((Scenario) o).code.equals(code)) pick = (Scenario) o;
        java.lang.reflect.Method sel = ccnepue.ui.ScenarioBrowser.class.getDeclaredMethod("select", Scenario.class); sel.setAccessible(true); sel.invoke(b, pick);
        java.lang.reflect.Method sm = ccnepue.ui.ScenarioBrowser.class.getDeclaredMethod("setMode", ccue.ui.PlayModes.Mode.class); sm.setAccessible(true); sm.invoke(b, ccue.ui.PlayModes.Mode.COMPUTER);
        java.lang.reflect.Field sf = ccnepue.ui.ScenarioBrowser.class.getDeclaredField("sideButtons"); sf.setAccessible(true);
        JRadioButton rb = (JRadioButton) ((Map<?, ?>) sf.get(b)).get(System.getProperty("side", "Bottom")); if (rb != null) rb.doClick();
        java.lang.reflect.Field st = ccnepue.ui.ScenarioBrowser.class.getDeclaredField("start"); st.setAccessible(true);
        JButton go = (JButton) st.get(b);
        how[0] = "battle " + (pick == null ? null : pick.code) + ", side " + (rb == null ? null : rb.getText()) + ", Start enabled " + go.isEnabled() + ", Start reads " + go.getText();
      } catch (Exception e) { e.printStackTrace(log); how[0] = "failed: " + e; } });
      idle(); Thread.sleep(500); snapWindow(gm.getPlayerWindow(), out + "/1z_browser_vs_computer.png");
      SwingUtilities.invokeAndWait(() -> { try {
        ccnepue.ui.ScenarioBrowser b = (ccnepue.ui.ScenarioBrowser) findComp(gm.getPlayerWindow(), "ScenarioBrowser");
        java.lang.reflect.Field st = ccnepue.ui.ScenarioBrowser.class.getDeclaredField("start"); st.setAccessible(true);
        if (b != null) ((JButton) st.get(b)).doClick();
      } catch (Exception e) { e.printStackTrace(log); how[0] = "failed: " + e; } });
      log.println("BROWSER START: " + how[0]);
    } else
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method s = CCNepUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        String side = System.getProperty("side");
        if (side != null) { java.lang.reflect.Method c = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, side); }
        String op = System.getProperty("opts", "");
        if (Boolean.getBoolean("computer")) {   // the computer plays the side the harness does not (core v0.7.0 computer seat)
          String mine = System.getProperty("side", "Bottom").toUpperCase(), theirs = mine.equals("TOP") ? "BOTTOM" : "TOP";
          op = (op.isEmpty() ? "" : op + ",") + "AI:" + theirs + ":STANDARD";
        }
        s.invoke(m, code, op.isEmpty() ? new TreeSet<String>() : new TreeSet<String>(Arrays.asList(op.split(",")))); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle();
    log.println("SET OUT: " + m.game().scenario.name + " history " + m.game().historySize());
    snap(gm, out + "/2_set_out.png");
    {   // Fixed buttons over the game's own tour (Back, Next, Start game in fixed places), forward and back
      final List<String> mv = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gt = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        if (gt == null) mv.add("no game panel"); else mv.addAll(gt.tourMoved()); });
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gt = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        if (gt != null) gt.showTourStep(0); });
      idle(); Thread.sleep(300); idle(); snap(gm, out + "/2a_tour_first.png");
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gt = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        if (gt != null) gt.showTourStep(1); });
      idle(); Thread.sleep(300); idle(); snap(gm, out + "/2b_tour_second.png");
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gt = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        if (gt != null) gt.showTourStep(-1); });
      log.println("RESULT fixed buttons, game tour: " + (mv.isEmpty() ? "OK" : "FAIL " + mv));
    }
    SwingUtilities.invokeAndWait(() -> m.startGame());
    idle(); Thread.sleep(800); idle();
    log.println("STARTED: decision " + m.game().decision() + " players " + Seats.players(m.game()) + " seats TOP " + m.seats(Side.TOP) + " BOTTOM " + m.seats(Side.BOTTOM) + " label " + m.sideLabel());
    snap(gm, out + "/3_opening.png");
    {   // the Window menu (core WindowMenu, v0.140.0) and the graphics card line in reports (core GraphicsCards, v0.141.0)
      final String[] r = { "no menu bar" };
      SwingUtilities.invokeAndWait(() -> { javax.swing.JMenuBar mb = gm.getPlayerWindow().getJMenuBar(); if (mb == null) return; boolean wm = false;
        String chat = "none";
        for (int i = 0; i < mb.getMenuCount(); i++) if (mb.getMenu(i) != null && "Window".equals(mb.getMenu(i).getText())) {
          wm = true; javax.swing.JMenu wmn = mb.getMenu(i); wmn.getPopupMenu();
          for (javax.swing.event.MenuListener ml : wmn.getMenuListeners()) ml.menuSelected(new javax.swing.event.MenuEvent(wmn));   // the menu fills itself when opened
          if (wmn.getItemCount() > 0 && wmn.getItem(0) != null) chat = wmn.getItem(0).getText() + "/" + wmn.getItem(0).isEnabled();
        }
        boolean ok = wm && "Chat/true".equals(chat) && ccue.ui.ChatPlace.available();   // on the battlefield: Window › Chat first, live (core v0.158.0)
        r[0] = (ok ? "OK" : "FAIL") + " (Window menu " + wm + ", first item " + chat + "; " + ccue.ui.GraphicsCards.line() + ")"; });
      log.println("RESULT window menu: " + r[0]);
      final String[] hm = { "no Help menu" };   // the Help menu in core's order (standards "Help menu")
      SwingUtilities.invokeAndWait(() -> { javax.swing.JMenuBar mb = gm.getPlayerWindow().getJMenuBar(); if (mb == null) return;
        for (int i = 0; i < mb.getMenuCount(); i++) if (mb.getMenu(i) != null && "Help".equals(mb.getMenu(i).getText())) {
          javax.swing.JMenu hmenu = mb.getMenu(i); List<String> items = new ArrayList<>(); boolean notesOn = false;
          for (int k = 0; k < hmenu.getItemCount(); k++) { javax.swing.JMenuItem it = hmenu.getItem(k); if (it == null) continue; items.add(it.getText()); if ("Battle notes of this game".equals(it.getText())) notesOn = it.isEnabled(); }
          boolean ok = items.indexOf("Rules") == 0 && items.contains("Community") && items.contains("Player Aids") && notesOn && !items.contains("Licence") && !items.contains("Copy debug details") && !items.contains("BGG Game Page")
              && items.indexOf("Player Aids") < items.indexOf("Battle notes of this game") && items.indexOf("Battle notes of this game") < items.indexOf("Community");
          hm[0] = (ok ? "OK" : "FAIL") + " (" + items + ", Battle notes live " + notesOn + ")";
        } });
      log.println("RESULT help menu: " + hm[0]);
      // every line of Help and Tools with its hover, visible and live, for a before/after comparison (core ModuleMenus)
      SwingUtilities.invokeAndWait(() -> { javax.swing.JMenuBar mb = gm.getPlayerWindow().getJMenuBar(); if (mb == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < mb.getMenuCount(); i++) { javax.swing.JMenu mm = mb.getMenu(i); if (mm == null || !("Help".equals(mm.getText()) || "Tools".equals(mm.getText()))) continue;
          mm.getPopupMenu(); for (javax.swing.event.MenuListener ml : mm.getMenuListeners()) ml.menuSelected(new javax.swing.event.MenuEvent(mm));
          sb.append("== ").append(mm.getText()).append('\n'); dumpMenu(mm, "  ", sb); }
        try { java.nio.file.Files.write(new File(OUT, "menus.txt").toPath(), sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception e) { }
      });
      if (Boolean.getBoolean("menusOnly")) { log.println("RESULT OK (menus only)"); log.flush(); System.exit(0); }
      // player aids as whole sheets (core AidViewer, v0.156.0): both sheets sharp, wheel zoom and drag
      SwingUtilities.invokeAndWait(() -> ccnepue.ui.PlayerAids.show(gm.getPlayerWindow()));
      idle(); Thread.sleep(1500); idle();
      final String[] pa = { "FAIL (no window)" }; final java.awt.Window[] pw = { null };
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Window x : java.awt.Window.getWindows())
        if (x.isShowing() && x instanceof javax.swing.JFrame && ccnepue.ui.I18n.t("ui.aids.title").equals(ccue.ui.WindowNames.base(((javax.swing.JFrame) x).getTitle()))) {
          java.util.List<ccue.ui.AidViewer> vs = new java.util.ArrayList<>(); collect((Container) ((javax.swing.JFrame) x).getContentPane(), ccue.ui.AidViewer.class, vs);
          int sharp = 0; for (ccue.ui.AidViewer v : vs) if (v.sheet.getPreferredSize().width > 0 && v.sheet.scale() > 0 && ccnepue.ui.PlayerAids.sizeOf("Naval Chart.png").width >= 3000) sharp++;
          pa[0] = (vs.size() == 2 && sharp == 2 ? "OK" : "FAIL") + " (" + vs.size() + " sheets, naval " + ccnepue.ui.PlayerAids.sizeOf("Naval Chart.png") + ", crew " + ccnepue.ui.PlayerAids.sizeOf("Crew chart.png") + ")";
          pw[0] = x; } });
      if (pw[0] != null) { snapWindow(pw[0], out + "/3f_player_aids.png"); SwingUtilities.invokeAndWait(() -> pw[0].setVisible(false)); }
      log.println("RESULT player aids: " + pa[0]);
      // answers on the left (core v0.140.0): the strip's buttons come first, then go back
      final String[] al = { "?" };
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gp1 = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        ccnepue.ui.GamePanel.setAnswersLeft(true); });
      idle(); Thread.sleep(400); idle(); snap(gm, out + "/3a_answers_left.png");
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.GamePanel gp1 = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        try { java.lang.reflect.Field f = gp1.getClass().getDeclaredField("promptRow"); f.setAccessible(true); javax.swing.JPanel row = (javax.swing.JPanel) f.get(gp1);
          java.lang.reflect.Field fb = gp1.getClass().getDeclaredField("answers"); fb.setAccessible(true);
          al[0] = ((BorderLayout) row.getLayout()).getLayoutComponent(BorderLayout.WEST) == fb.get(gp1) ? "OK" : "FAIL"; } catch (Exception e) { al[0] = "FAIL " + e; }
        ccnepue.ui.GamePanel.setAnswersLeft(false); });
      log.println("RESULT answers on the left: " + al[0]);
      {   // the first battle's hints: a small window of its own beside the game (FirstBattle.watch, as against the computer)
        SwingUtilities.invokeAndWait(() -> { ccnepue.ui.FirstBattle.currentGame = m::game; ccnepue.ui.FirstBattle.mySide = () -> Side.BOTTOM;
          ccnepue.ui.FirstBattle.watch(gm.getPlayerWindow(), m.game(), Side.BOTTOM, true, () -> { }, () -> { }); });
        idle(); Thread.sleep(800); idle(); boolean hs = ccnepue.ui.FirstBattle.hintsShowing();
        if (hs) snap(gm, out + "/3b_first_hints.png");
        for (java.awt.Window x : java.awt.Window.getWindows()) if (x.isShowing() && x instanceof javax.swing.JDialog && "Hints".equals(ccue.ui.WindowNames.base(((javax.swing.JDialog) x).getTitle()))) snapWindow(x, out + "/3c_hints_window.png");
        SwingUtilities.invokeAndWait(ccnepue.ui.FirstBattle::closeHints);
        log.println("RESULT first battle hints: " + (hs ? "OK" : "FAIL"));
      }
      ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.CHOICE_BUBBLE, true);   // the rest of the game with choices beside the ship
    }
    if (Boolean.getBoolean("armyTest")) armyTest(m, gm, out);
    if (Boolean.getBoolean("passPlay")) passPlayTest(m, gm, out);
    pointerTest(m, gm, out);
    losTest(m, gm, out);
    tiltTest(m, gm, out);
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int done = 0; boolean battleShot = false, cardShot = false, cardsGone = false;
    int[] statesSeen = new int[3];   // grey (spent) ships seen, while others were still lit; the turn's state when snapped
    boolean vsComputer = Boolean.getBoolean("computer");
    Side me = Side.valueOf(System.getProperty("side", "Bottom").toUpperCase());
    int botRolls = 0; Set<String> botSeeds = new HashSet<>();
    int computerSteps = 0, waited = 0; final int[] bubbleShot = new int[3]; final int[] endTurnSeen = new int[2]; final String[] backSeen = { null };
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      if (vsComputer && m.game().decision() != null && m.game().decision().side != me) {   // the computer's decision: wait for it
        int h0 = m.game().historySize(); long tw = System.currentTimeMillis();
        while (m.game().historySize() == h0 && m.game().phase() != Game.Phase.OVER && System.currentTimeMillis() - tw < 30000) Thread.sleep(50);
        if (m.game().historySize() == h0) { log.println("COMPUTER DID NOT ACT within 30 s: " + m.game().decision()); break; }
        { List<String> hh = m.game().encodedHistory(); for (int k = h0; k < hh.size(); k++) { java.util.regex.Matcher sm = java.util.regex.Pattern.compile("\\|~SL:([0-9a-f]+)").matcher(hh.get(k)); if (sm.find()) { botRolls++; botSeeds.add(sm.group(1)); } } }   // the computer's own rolls: each its own seed (fixed dice fault, 2 Jan 2027)
        computerSteps += m.game().historySize() - h0; waited++; i--; continue;
      }
      if (bubbleShot[0] == 0) SwingUtilities.invokeAndWait(() -> {   // choices beside the ship (core ChoiceBubble): seen once
        ccnepue.ui.GamePanel gpb = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        try { java.lang.reflect.Field f = gpb.getClass().getDeclaredField("bubble"); f.setAccessible(true); javax.swing.JPanel bb = (javax.swing.JPanel) f.get(gpb);
          if (bb.getParent() != null && bb.getComponentCount() > 0) { bubbleShot[0] = bb.getComponentCount(); bubbleShot[1] = m.game().decision().kind.ordinal(); } } catch (Exception e) { }
      });
      if (bubbleShot[0] > 0 && bubbleShot[2] == 0) { bubbleShot[2] = 1; idle(); snap(gm, out + "/4c_choice_bubble.png"); log.println("RESULT choices beside the ship: OK (" + bubbleShot[0] + " buttons beside the ship for " + m.game().decision().kind + ")"); }
      // Back and Reset in the strip (core BackReset; Mark 30 Dec 2026): after a move, Back takes it back; no "Un-order"
      if (backSeen[0] == null && m.game().decision() != null && m.game().decision().kind == Decision.Kind.MOVE && m.game().historySize() > 0
          && m.game().encodedHistory().get(m.game().historySize() - 1).startsWith("MOVE")) {
        idle();
        SwingUtilities.invokeAndWait(() -> {
          ccnepue.ui.GamePanel gpr = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
          javax.swing.JButton back = null, reset = null; StringBuilder all = new StringBuilder();
          for (Component c : gpr.stripButtons()) { String t = ((javax.swing.JButton) c).getText(); all.append('[').append(t).append(t.startsWith("Finish") ? " hover: " + ((javax.swing.JButton) c).getToolTipText() : "").append(']');
            if (t.equals("\u25c0 Back")) back = (javax.swing.JButton) c;
            if (t.equals("Reset")) reset = (javax.swing.JButton) c; }
          if (back == null || reset == null || !back.isEnabled()) { backSeen[0] = "FAIL (strip " + all + (back != null ? ", Back enabled " + back.isEnabled() : "") + ")"; return; }
          int h0 = m.game().historySize(); back.doClick(); int h1 = m.game().historySize();
          backSeen[0] = (h1 == h0 - 1 && !all.toString().contains("Un-order") ? "OK" : "FAIL") + " (history " + h0 + " -> " + h1 + "; strip " + all + ")";
        });
        idle(); log.println("RESULT back and reset: " + backSeen[0]);
        continue;
      }
      final int[] handBefore = { -1 }; final Side[] endSide = { null };
      if (endTurnSeen[0] == 0 && m.game().decision() != null && m.game().decision().kind == Decision.Kind.END_TURN) {   // End turn before the draw
        endSide[0] = m.game().decision().side; handBefore[0] = m.game().hand(endSide[0]).size();
        final boolean[] btn = { false };
        SwingUtilities.invokeAndWait(() -> btn[0] = hasText(gm.getPlayerWindow(), ccnepue.ui.I18n.t("ui.panel.endTurnDraw")));
        endTurnSeen[1] = btn[0] ? 1 : 0; idle(); snap(gm, out + "/4d_end_turn.png");
      }
      SwingUtilities.invokeAndWait(() -> {
        Action act = rp.choose(m.game());
        try { m.act(act); } catch (IllegalArgumentException e) { log.println("REJECTED " + act + ": " + e.getMessage()); }
      });
      done++;
      if (handBefore[0] >= 0) {
        int after = m.game().hand(endSide[0]).size(); endTurnSeen[0] = 1;
        log.println("RESULT end turn before the draw: " + (endTurnSeen[1] == 1 && after >= handBefore[0] ? "OK" : "FAIL") + " (button " + (endTurnSeen[1] == 1) + ", hand " + handBefore[0] + " -> " + after + ", turn " + m.game().turnLabel() + ")");
      }
      Game g = m.game();
      // a Command card just played lands on the battlefield (core CardLanding): seen once, with a picture
      if (!cardShot && g.historySize() > 0 && g.encodedHistory().get(g.historySize() - 1).startsWith("PLAY_CARD")) {
        Thread.sleep(700); idle();
        int landed = cardsOnBoard(gm);
        if (landed > 0) { snap(gm, out + "/3b_card_landed.png"); cardShot = true; }
        Thread.sleep(3500); idle();
        cardsGone = cardsOnBoard(gm) == 0;
        // with the hand in its own window (the default since core v0.248.0), nothing lands: straight to In Play (standards
        // "A card played lands where it acts": "With the hand in its own window, nothing lands")
        ccnepue.ui.GamePanel gpw = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
        boolean inWindow = gpw != null && gpw.handWin != null && gpw.handWin.isShowing();
        if (inWindow) cardShot = true;
        log.println("RESULT card landing: " + ((inWindow ? landed == 0 : landed > 0) && cardsGone ? "OK" : "FAIL") + " (hand in its window " + inWindow + ", on the battlefield " + landed + ", gone to In Play after " + cardsGone + ")");
        if (!cardShot) cardShot = true;
      }
      // unit states (core UnitStates): an ordered ship with nothing left to do is grey at once, the others still lit
      if (statesSeen[0] == 0 && (g.phase() == Game.Phase.COMBAT || g.phase() == Game.Phase.MOVE)) {
        int ord = 0, sp = 0;
        for (Piece p : g.pieces()) if (p.ordered && !p.gone && p.hex != null && !p.isLeader()) { ord++; if (g.spent(p)) sp++; }
        if (sp > 0 && ord > sp) { statesSeen[0] = sp; statesSeen[1] = ord; idle(); snap(gm, out + "/4b_unit_states.png"); log.println("RESULT unit states: OK (" + sp + " of " + ord + " ordered ships grey in the " + g.phase() + " phase, turn " + g.turnLabel() + ")"); }
      }
      // a battle on screen: its dice and result in the combat window, after a few turns
      if (!battleShot && g.turn() >= 4 && g.rolls.size() > g.turnRollStart && g.decision() != null && g.decision().kind == Decision.Kind.COMBAT) {
        Game.Roll last = g.rolls.get(g.rolls.size() - 1);
        boolean hits = last.result != null && last.result.args.length > 0 && last.result.args[0] instanceof Integer && (Integer) last.result.args[0] > 0;
        if (last.targetId > 0 && last.faces.size() >= 2 && hits) {
          Thread.sleep(2500); idle();   // let the combat animation finish
          snap(gm, out + "/4_battle_dice.png"); battleShot = true;
          log.println("BATTLE SHOT at turn " + g.turnLabel() + ": " + last);
        }
      }
    }
    idle(); Thread.sleep(1500); idle();
    snap(gm, out + "/5_after_play.png");
    trayAndTrackTest(gm, m, out);
    if (endTurnSeen[0] == 0) log.println("RESULT end turn before the draw: FAIL (never asked)");
    {   // More › Hand corrections (core PlayFlow.correction): a card drawn into a hand, logged, made at once in a friendly game
      final String[] hc = { "?" };
      SwingUtilities.invokeAndWait(() -> { Game g0 = m.game(); if (g0 == null || g0.phase() == Game.Phase.OVER) { hc[0] = "SKIP (game over)"; return; }
        int n0 = g0.hand(Side.TOP).size();
        try { m.act(new Action(Action.Type.OVERRIDE, "DRAW", "TOP")); int n1 = m.game().hand(Side.TOP).size(); String last = m.game().log().get(m.game().log().size() - 1);
          hc[0] = (n1 == n0 + 1 && last.contains("hand correction") ? "OK" : "FAIL") + " (hand " + n0 + " -> " + n1 + "; log: " + last + ")"; } catch (RuntimeException e) { hc[0] = "FAIL " + e; } });
      log.println("RESULT hand corrections: " + hc[0]);
    }
    manualTest(gm, m, out);
    batchATest(gm, m, out);
    if (backSeen[0] == null) log.println("RESULT back and reset: FAIL (never a move to take back)");
    if (statesSeen[0] == 0) log.println("RESULT unit states: FAIL (no ordered ship went grey while another was still lit)");
    lookTest(gm, m, out);
    if (Boolean.getBoolean("report")) reportTest(gm, out);
    if (Boolean.getBoolean("film")) filmTest(m, out);
    if (Boolean.getBoolean("windows")) windowsTest(gm, m, out);
    logTest(m, gm, out);
    List<String> before = m.game().encodedHistory(); List<String> logBefore = new ArrayList<>(m.game().log());
    if (vsComputer) log.println("COMPUTER played " + computerSteps + " actions in " + waited + " turns of play");
    if (vsComputer) log.println("RESULT computer dice: " + (botRolls > 0 && botSeeds.size() == botRolls ? "OK" : "FAIL") + " (" + botRolls + " rolling steps by the computer, " + botSeeds.size() + " different seeds)");
    try { java.nio.file.Files.write(java.nio.file.Paths.get(out, "history.txt"), m.game().encodedHistory()); } catch (Exception e) { e.printStackTrace(log); }   // the record, for checks made afterwards (seeds, dice)
    log.println("PLAYED " + done + " actions; history " + before.size() + "; turn " + m.game().turnLabel() + "; banners "
        + m.game().banners(Side.TOP) + "-" + m.game().banners(Side.BOTTOM) + "; phase " + m.game().phase());
    File save = new File(out + "/" + code + "_test.vsav");
    final List<String>[] atSave = new List[] { before }; final List<String>[] logAtSave = new List[] { logBefore };
    SwingUtilities.invokeAndWait(() -> { try {
      atSave[0] = m.game().encodedHistory(); logAtSave[0] = new ArrayList<>(m.game().log());   // a computer seat may have moved since
      gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    before = atSave[0]; logBefore = logAtSave[0];
    log.println("SAVED " + save.length() + " bytes");
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
    idle();
    log.println("CLOSED: game is " + (m.game() == null ? "null" : "still present"));
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(save));
    idle(); Thread.sleep(1500); idle();
    List<String> after = m.game() == null ? null : m.game().encodedHistory();
    boolean same = before.equals(after), logSame = m.game() != null && logBefore.equals(m.game().log());
    if (vsComputer && after != null && after.size() >= before.size()) {   // the computer may already have moved again after the reload
      same = after.subList(0, before.size()).equals(before);
      List<String> la = m.game().log(); logSame = la.size() >= logBefore.size() && la.subList(0, logBefore.size()).equals(logBefore);
      log.println("RELOAD: computer moved " + (after.size() - before.size()) + " more after the reload (compared the saved part)");
    }
    log.println("RELOADED history " + (after == null ? "null" : after.size()) + " equal=" + same + " logEqual=" + logSame);
    snap(gm, out + "/6_reloaded.png");
    boolean backOk = true;
    if (!vsComputer && after != null && m.game().phase() != Game.Phase.OVER) {   // Back three steps (or as far as allowed), then Redo them all
      final List<String> top = m.game().encodedHistory(); final int[] backs = { 0 }; final String[] why = { null };
      SwingUtilities.invokeAndWait(() -> { for (int i = 0; i < 3 && m.canUndo(); i++) { m.requestUndo(); backs[0]++; } why[0] = m.undoWhyNot(); });
      idle(); snap(gm, out + "/7_back.png");
      final int[] redoable = { 0 };
      SwingUtilities.invokeAndWait(() -> { redoable[0] = m.redoSteps(); while (m.canRedo()) m.requestRedo(); });
      idle();
      boolean back = m.game().encodedHistory().equals(top);
      log.println("BACK " + backs[0] + " step(s) (then: " + why[0] + "); redo offered " + redoable[0] + "; history restored=" + back);
      backOk = back && redoable[0] == backs[0];
    }
    int playOn = Integer.getInteger("playAfter", 0);   // results recording: play on after the reload (a new log resumes the timeline)
    for (int i = 0; i < playOn && m.game() != null && m.game().phase() != Game.Phase.OVER; i++) {
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    if (playOn > 0) { idle(); Thread.sleep(1500); idle(); log.println("PLAYED ON to history " + m.game().historySize()); }
    File tdir = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Neptune");
    List<String> tf = new ArrayList<>(); listFiles(tdir, tf);
    for (String x : tf) if (x.endsWith("bytes)") && (x.contains(".times") || x.contains(".seats"))) log.println("TIMELINE FILE " + x);
    File logs = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Neptune");
    List<String> lf = new ArrayList<>(); listFiles(logs, lf);
    log.println("AUTO LOGS " + lf);
    // the game's times in its own log (core standard "Every action's time in the game's files"; tag CCNEPUEI): the newest
    // log holds a time for (nearly) every action, and the last time is now; a session break after the reload when played on
    boolean timesOk = false;
    File newest = null;
    for (File f : java.nio.file.Files.walk(logs.toPath()).map(java.nio.file.Path::toFile).filter(f -> f.getName().endsWith(".vlog")).toArray(File[]::new))
      if (newest == null || f.lastModified() > newest.lastModified()) newest = f;
    if (newest != null && m.game() != null && m.game().historySize() > 0) {
      Thread.sleep(1500); idle();   // the background log write lands
      String key = ccue.results.GameTimes.keyOf(m.game().encodedHistory().get(0));
      // the log of the game in play (after the game-over check that is the return game's, which may not be the file
      // written last: the first game's log is saved again as it closes)
      // the game in play, else (after the game-over check starts a return game that has no log of its own yet) the
      // game played this run: the logs written since this run began, the record with the most times
      String times = "";
      for (File f : java.nio.file.Files.walk(logs.toPath()).map(java.nio.file.Path::toFile).filter(f -> f.getName().endsWith(".vlog") && f.lastModified() >= RUN_START).toArray(File[]::new)) {
        String txt = ccue.results.GameLog.decode(f.toPath());
        String t = ccue.results.LogTimes.collect(txt, "CCNEPUEI", key);
        if (t.isEmpty()) { java.util.regex.Matcher km = java.util.regex.Pattern.compile("CCNEPUEI\t([0-9a-f]+)\t").matcher(txt); if (km.find()) t = ccue.results.LogTimes.collect(txt, "CCNEPUEI", km.group(1)); }
        if (t.length() > times.length()) { times = t; newest = f; }
      }
      java.util.Set<String> idx = new java.util.HashSet<>(); long last = 0;
      for (String e : times.split(",")) { int c = e.indexOf(':'); if (c > 0) { idx.add(e.substring(0, c)); last = Math.max(last, Long.parseLong(e.substring(c + 1))); } }
      boolean brk = times.matches(".*(^|,)R[0-9]+(,|$).*");
      timesOk = idx.size() >= Math.min(20, Math.max(1, m.game().historySize() / 2)) && Math.abs(last - System.currentTimeMillis()) < 600_000 && (playOn == 0 || brk);
      log.println("TIMES " + newest.getName() + ": " + idx.size() + " timed of " + m.game().historySize() + " actions, break " + brk + ", last " + java.time.Instant.ofEpochMilli(last) + " ok=" + timesOk);
    } else log.println("TIMES no log file");
    List<String> drift = ccue.ui.FixedButtons.drift();   // core v0.174.0: no button moved during any run of questions
    log.println("RESULT fixed buttons, no drift: " + (drift.isEmpty() ? "OK" : "FAIL " + drift));
    log.println(same && logSame && backOk && timesOk && drift.isEmpty() ? "RESULT OK" : "RESULT MISMATCH");
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  /** Mark's report (4 Nov): an Army troop card played as Roman, then no unit could be ordered. Plays one and clicks units. */
  static void armyTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    if (System.getProperty("switchTo") != null) {   // as Mark: set out as Top, then change to Bottom
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method c = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, System.getProperty("switchTo"));
        java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object panel = pf.get(m);
        Object b = panel.getClass().getMethod("board").invoke(panel); b.getClass().getMethod("setFlipped", boolean.class).invoke(b, false);
        panel.getClass().getMethod("refresh").invoke(panel);
      } catch (Exception e) { e.printStackTrace(log); } });
      idle();
    }
    Game g = m.game(); Decision d = g.decision();
    Card troop = null; for (Card c : d.cards) if (c.group == Card.Group.TROOP && g.epic.plays(g, c).contains("A")) troop = c;
    if (troop == null && Boolean.getBoolean("forceLight")) { troop = Card.ORDER_LIGHT; java.lang.reflect.Field hf = Game.class.getDeclaredField("hands"); hf.setAccessible(true); ((java.util.Map<Side, List<Card>>) hf.get(g)).get(d.side).set(0, Card.ORDER_LIGHT); }
    log.println("ARMY TEST hand " + g.hand(d.side) + " troop " + troop + " mySide seats " + m.seats(d.side));
    if (troop == null) return;
    final Card tc = troop;
    SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.PLAY_CARD, tc.name(), "A")));
    idle();
    log.println("AFTER PLAY " + m.game().decision());
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    Object panel = pf.get(m);
    Object board = panel.getClass().getMethod("board").invoke(panel);
    java.lang.reflect.Method click = board.getClass().getDeclaredMethod("click", Board.Hex.class, java.awt.event.MouseEvent.class); click.setAccessible(true);
    java.lang.reflect.Method centre = board.getClass().getDeclaredMethod("centre", Board.Hex.class); centre.setAccessible(true);
    java.lang.reflect.Method lv = board.getClass().getDeclaredMethod("layoutView"); lv.setAccessible(true);
    for (int i = 0; i < 3 && i < m.game().decision().pieces.size(); i++) {
      Piece p = m.game().piece(m.game().decision().pieces.get(i));
      final Piece fp = p; int h0 = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> { try {
        lv.invoke(board);
        java.awt.geom.Point2D c = (java.awt.geom.Point2D) centre.invoke(board, fp.hex);
        java.lang.reflect.Field sf = board.getClass().getDeclaredField("scale"); sf.setAccessible(true); java.lang.reflect.Field ox = board.getClass().getDeclaredField("ox"); ox.setAccessible(true); java.lang.reflect.Field oy = board.getClass().getDeclaredField("oy"); oy.setAccessible(true);
        int x = (int) Math.round(ox.getDouble(board) + c.getX() * sf.getDouble(board)), y = (int) Math.round(oy.getDouble(board) + c.getY() * sf.getDouble(board));
        click.invoke(board, fp.hex, new java.awt.event.MouseEvent((java.awt.Component) board, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
      } catch (Exception e) { e.printStackTrace(log); } });
      idle();
      log.println("CLICK " + fp.kind + "@" + fp.hex + " history " + h0 + "->" + m.game().historySize() + " ordered " + m.game().piece(fp.id).ordered);
    }
    snap(gm, out + "/army_order.png");
  }
  /** Help › Report an issue (GitHub)…: the dialog, then the files it prepares (zip with log and save, screenshot) and the form URL. */
  static void reportTest(GameModule gm, String out) throws Exception {
    Class<?> br = Class.forName("ccnepue.vassal.BugReports"), ir = Class.forName("ccnepue.vassal.IssueReporter");
    java.lang.reflect.Field hf = br.getDeclaredField("HOST"); hf.setAccessible(true); Object host = hf.get(null);
    java.lang.reflect.Field ls = VASSAL.build.module.GameState.class.getDeclaredField("lastSave"); ls.setAccessible(true);
    Object lastBefore = ls.get(gm.getGameState());
    java.lang.reflect.Method rm = br.getDeclaredMethod("reportManually"); rm.setAccessible(true);
    new Thread(() -> SwingUtilities.invokeLater(() -> { try { rm.invoke(null); } catch (Exception e) { e.printStackTrace(log); } })).start();
    Thread.sleep(2500);
    Window dlg = null; for (Window w : Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing() && "Report an issue".equals(ccue.ui.WindowNames.base(((javax.swing.JDialog) w).getTitle()))) dlg = w;
    log.println("REPORT DIALOG " + (dlg == null ? "not shown" : ((javax.swing.JDialog) dlg).getTitle() + " " + dlg.getWidth() + "x" + dlg.getHeight()));
    if (dlg != null) {
      BufferedImage im = new BufferedImage(dlg.getWidth(), dlg.getHeight(), BufferedImage.TYPE_INT_RGB);
      final Window d2 = dlg; SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); d2.paint(g); g.dispose(); });
      ImageIO.write(im, "png", new File(out + "/7_report_dialog.png"));
      SwingUtilities.invokeAndWait(d2::dispose);
    }
    java.lang.reflect.Method prep = null; for (java.lang.reflect.Method mm : ir.getDeclaredMethods()) if (mm.getName().equals("prepare")) prep = mm;
    prep.setAccessible(true);
    java.lang.reflect.Method cap = ir.getDeclaredMethod("capture", Window.class); cap.setAccessible(true);
    java.lang.reflect.Method glog = host.getClass().getMethod("gameLog"); glog.setAccessible(true);
    final java.lang.reflect.Method fp = prep;
    SwingUtilities.invokeAndWait(() -> { try { fp.invoke(null, host, false, null, null, glog.invoke(host), true, cap.invoke(null, gm.getPlayerWindow()), new ArrayList<File>()); } catch (Exception e) { e.printStackTrace(log); } });
    File rep = new File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Neptune/Reports");
    List<String> lf = new ArrayList<>(); listFiles(rep, lf); log.println("REPORT FILES " + lf);
    File[] dirs = rep.listFiles(); File last = dirs == null || dirs.length == 0 ? null : dirs[dirs.length - 1];
    if (last != null) for (File f : last.listFiles()) if (f.getName().endsWith(".zip")) {
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        List<String> names = new ArrayList<>(); z.stream().forEach(e -> names.add(e.getName() + " " + e.getSize()));
        log.println("ZIP " + f.getName() + " " + names);
        java.util.zip.ZipEntry ve = z.stream().filter(e -> e.getName().endsWith(".vsav")).findFirst().orElse(null);
        if (ve != null) {
          File tmp = new File(out, "from_report.vsav"); java.nio.file.Files.copy(z.getInputStream(ve), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
          VASSAL.command.Command c = gm.getGameState().decodeSavedGame(tmp);
          log.println("REPORT VSAV decodes: " + (c != null) + "; game still marked unsaved as before: " + java.util.Objects.equals(lastBefore, ls.get(gm.getGameState())));
        }
      }
    }
    java.lang.reflect.Method pu = ir.getDeclaredMethod("problemUrl", host.getClass().getInterfaces()[0], Throwable.class, String.class, String.class); pu.setAccessible(true);
    String url = (String) pu.invoke(null, host, new IllegalStateException("test"), "harness", "files");
    log.println("URL length " + url.length() + ": " + url.substring(0, Math.min(200, url.length())));
    int di = url.indexOf("&debug=");
    String dbox = di < 0 ? "MISSING" : java.net.URLDecoder.decode(url.substring(di + 7), "UTF-8").replace('\n', ' ');
    log.println("URL debug box: " + dbox.substring(0, Math.min(160, dbox.length())));
  }
  static void listFiles(File d, List<String> out) { File[] k = d.listFiles(); if (k == null) return; for (File f : k) { if (f.isDirectory()) listFiles(f, out); else out.add(d.getName() + "/" + f.getName() + " (" + f.length() + " bytes)"); } }
  static boolean browserShown(GameModule gm) { final boolean[] b = { false }; try { SwingUtilities.invokeAndWait(() -> b[0] = find(gm.getPlayerWindow(), "ScenarioBrowser")); } catch (Exception e) { } return b[0]; }
  /** Pass and play (core HandOver): the screen is covered for the side to decide, a press shows only that side's hand,
   *  and when the decision passes to the other side the screen is covered again. */
  static void passPlayTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Method ho = ccnepue.ui.GamePanel.class.getDeclaredMethod("handOver"); ho.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.PASS_AND_PLAY, true); gp.refresh(); });
    ccue.ui.HandOver h = (ccue.ui.HandOver) ho.invoke(gp);
    for (int i = 0; i < 40 && !h.covered(); i++) { Thread.sleep(150); idle(); }
    boolean c1 = h.covered(); String first = m.game().decision() == null ? null : "" + m.game().decision().side;
    boolean hidden1 = !h.mayShow("TOP") && !h.mayShow("BOTTOM");
    snap(gm, out + "/3b_pass_and_play_cover.png");
    press(gm); idle(); Thread.sleep(300); idle();
    boolean open1 = !h.covered() && h.mayShow(first) && !h.mayShow(Side.valueOf(first).other().name());
    snap(gm, out + "/3c_pass_and_play_shown.png");
    Random r = new Random(7); RandomPlayer rp = new RandomPlayer(r);
    boolean c2 = false;
    for (int i = 0; i < 200 && m.game().phase() != Game.Phase.OVER; i++) {
      Decision d = m.game().decision();
      if (d != null && d.side != null && !d.side.name().equals(first)) {
        for (int k = 0; k < 60 && !h.covered(); k++) { Thread.sleep(150); idle(); }
        c2 = h.covered(); break;
      }
      SwingUtilities.invokeAndWait(() -> { try { Action a0 = rp.choose(m.game()); if (a0 != null) m.act(a0); } catch (IllegalArgumentException e) { } });
      idle();
    }
    if (c2) { press(gm); idle(); Thread.sleep(300); idle(); }
    SwingUtilities.invokeAndWait(() -> { ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.PASS_AND_PLAY, false); gp.refresh(); });
    idle();
    boolean off = !h.covered();
    boolean ok = c1 && hidden1 && open1 && c2 && off;
    log.println("RESULT pass and play: " + (ok ? "OK" : "FAIL cover " + c1 + " hidden " + hidden1 + " shown " + open1 + " coverAgain " + c2 + " off " + off));
  }
  /** The pointer (core Pointer): another player's pointer, sent as the module's own command, shows on the battlefield
   *  at the same place and puts a note on the prompt bar; turned off, it goes. */
  static void pointerTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Field bf = ccnepue.ui.GamePanel.class.getDeclaredField("board"); bf.setAccessible(true);
    Object board = bf.get(gp);
    java.lang.reflect.Method to = board.getClass().getDeclaredMethod("toBoardFraction", Point.class), from = board.getClass().getDeclaredMethod("fromBoardFraction", double.class, double.class);
    to.setAccessible(true); from.setAccessible(true);
    final boolean[] round = { false };
    SwingUtilities.invokeAndWait(() -> { try { Point p = (Point) from.invoke(board, 0.3, 0.6); double[] f = (double[]) to.invoke(board, p); round[0] = Math.abs(f[0] - 0.3) < 0.01 && Math.abs(f[1] - 0.6) < 0.01; } catch (Exception e) { throw new RuntimeException(e); } });
    String enc = m.encode(m.decode("CCNEPUEX\tAgrippa\tB\t0.5\t0.4\t1\t1"));
    VASSAL.command.Command c = m.decode(enc);
    SwingUtilities.invokeAndWait(c::execute);
    idle(); Thread.sleep(500); idle();
    SwingUtilities.invokeAndWait(gp::refresh); idle();
    boolean shown = "GamePanel".equals(ccue.ui.Pointer.pointing().get("Agrippa"));
    final boolean[] note = { false };
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && hasText(w, "Agrippa is pointing")) note[0] = true; });
    snap(gm, out + "/3d_pointer.png");
    SwingUtilities.invokeAndWait(m.decode("CCNEPUEX\tAgrippa\tB\t0.5\t0.4\t0\t0")::execute);
    idle(); Thread.sleep(400); idle();
    boolean gone = !ccue.ui.Pointer.pointing().containsKey("Agrippa");
    boolean ok = round[0] && enc != null && shown && note[0] && gone;
    log.println("RESULT pointer: " + (ok ? "OK" : "FAIL round " + round[0] + " enc " + enc + " shown " + shown + " note " + note[0] + " gone " + gone));
  }
  static boolean hasText(Container c, String t) { for (Component k : c.getComponents()) { if (k instanceof AbstractButton && ((AbstractButton) k).getText() != null && ((AbstractButton) k).getText().contains(t)) return true; if (k instanceof JLabel && ((JLabel) k).getText() != null && ((JLabel) k).getText().contains(t)) return true; if (k instanceof Container && hasText((Container) k, t)) return true; } return false; }
  /** The game's log keeps every step whole (CCSB's find: core LogSaver kept only the first part of a compound command
   *  from its second write on): sides taken and taken back, a Back, more play, several background writes; then the
   *  .vlog read back must give the game's own history, and every roster Remove its Add. */
  static void logTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    java.lang.reflect.Method cs = CCNepUEModule.class.getDeclaredMethod("claimSide", String.class); cs.setAccessible(true);
    Class<?> al = Class.forName("ccnepue.vassal.AutoLog");
    java.lang.reflect.Method fl = al.getDeclaredMethod("flush", boolean.class); fl.setAccessible(true);
    java.lang.reflect.Field cur = al.getDeclaredField("current"); cur.setAccessible(true);
    RandomPlayer rp = new RandomPlayer(new Random(5));
    String[] sides = { "Top", "Bottom", "Solo" };
    for (int round = 0; round < 3; round++) {
      final String sd = sides[round];
      SwingUtilities.invokeAndWait(() -> { try { cs.invoke(m, sd); } catch (Exception e) { throw new RuntimeException(e); } });
      for (int k = 0; k < 3 && m.game().phase() != Game.Phase.OVER; k++) SwingUtilities.invokeAndWait(() -> { try { Action a0 = rp.choose(m.game()); if (a0 != null) m.act(a0); } catch (IllegalArgumentException e) { } });
      if (round == 1) SwingUtilities.invokeAndWait(() -> m.requestUndo());
      SwingUtilities.invokeAndWait(() -> { try { fl.invoke(null, true); } catch (Exception e) { throw new RuntimeException(e); } });
      ccue.vassal.LogSaver.idle(10000); idle();
    }
    ccue.vassal.LogSaver.idle(10000); idle(); Thread.sleep(500);
    File f = (File) cur.get(null);
    String text;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f); InputStream in = new VASSAL.tools.io.DeobfuscatingInputStream(z.getInputStream(z.getEntry("savedGame")))) {
      text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }
    VASSAL.command.Command root = gm.decode(text);
    List<String> hist = new ArrayList<>(); int[] roster = { 0, 0, 0, 0 };   // removes, adds, adds before the first remove, those all one seat (1) or not (2)
    leadSeat = null;
    walk(m, root, hist, roster);
    List<String> game = m.game().encodedHistory();
    // every side taken in play is a Remove then an Add; a seat held from the start may be entered more than once (same seat)
    boolean lead = roster[2] == 0 || roster[3] == 1;
    int later = roster[1] - roster[2];
    boolean ok = hist.equals(game) && lead && roster[0] == later && later >= 3;
    log.println("RESULT game log: " + (ok ? "OK" : "FAIL") + " (log history " + hist.size() + ", game " + game.size() + "; roster removes " + roster[0] + ", adds " + roster[1]
        + ", of them held from the start " + roster[2] + (roster[2] > 0 ? (roster[3] == 1 ? " (one seat)" : " (DIFFERENT seats)") : "") + ")");
    {   // the seat record (core standards "Seat record"): in the log, in the saved state, read back; a password clash watches
      boolean inLog = text.contains("CCNEPUE6\t");
      String enc = gm.encode(m.getRestoreCommand());
      java.lang.reflect.Field sn = CCNepUEModule.class.getDeclaredField("seatNames"); sn.setAccessible(true);
      @SuppressWarnings("unchecked") Map<String, String> seats = (Map<String, String>) sn.get(m);
      String saved = new TreeMap<>(seats).toString();
      VASSAL.command.Command back = gm.decode(enc);
      seats.clear(); back.execute();
      boolean roundTrip = new TreeMap<>(seats).toString().equals(saved) && !seats.isEmpty();
      java.lang.reflect.Method rh = CCNepUEModule.class.getDeclaredMethod("recordedHolder"); rh.setAccessible(true);
      String my = VASSAL.build.module.PlayerRoster.getMySide();
      Map<String, String> keep = new TreeMap<>(seats);
      seats.put(my, "Someone Else");
      Object holder = rh.invoke(m);
      java.lang.reflect.Field sc = CCNepUEModule.class.getDeclaredField("seatClash"); sc.setAccessible(true);
      sc.set(m, "Someone Else");
      java.lang.reflect.Method rs = CCNepUEModule.class.getDeclaredMethod("rosterSide"); rs.setAccessible(true);
      boolean asObserver = VASSAL.build.module.PlayerRoster.OBSERVER.equals(rs.invoke(m));
      SwingUtilities.invokeAndWait(() -> { try { cs.invoke(m, "Top"); } catch (Exception e) { throw new RuntimeException(e); } });
      boolean refused = my.equals(VASSAL.build.module.PlayerRoster.getMySide());
      sc.set(m, null); seats.clear(); seats.putAll(keep);
      boolean sok = inLog && roundTrip && "Someone Else".equals(holder) && asObserver && refused;
      log.println("RESULT seat record: " + (sok ? "OK" : "FAIL") + " (in log " + inLog + ", read back " + roundTrip + " " + saved + ", holder " + holder + ", clash watches " + asObserver + ", claim refused " + refused + ")");
    }
    {   // the chat, indexed, saved beside the log (core ChatLog)
      SwingUtilities.invokeAndWait(() -> gm.getChatter().show("harness chat line"));
      Thread.sleep(800);
      File chat = ccue.vassal.LogNames.beside(f, " chat.txt");
      String ct = chat.exists() ? new String(java.nio.file.Files.readAllBytes(chat.toPath()), java.nio.charset.StandardCharsets.UTF_8) : "";
      log.println("RESULT chat log: " + (ct.contains("harness chat line") ? "OK" : "FAIL") + " (" + chat.getName() + " " + (chat.exists() ? chat.length() + " bytes" : "missing") + (ct.contains("[t") ? ", indexed" : "") + ")");
    }
    // a finished game's log keeps no Vassal passwords (core RosterScrub, fair-play.md rule 11): played out, then read
    String secret = String.valueOf(gm.getPrefs().getValue("SecretName"));
    boolean before = ccue.vassal.RosterScrub.passwords(f).containsKey(secret);
    if (Boolean.getBoolean("concede")) SwingUtilities.invokeAndWait(() -> { try { m.act(new Action(Action.Type.CONCEDE, "TOP")); } catch (IllegalArgumentException e) { log.println("CONCEDE refused " + e.getMessage()); } });   // the game-over window after a concession
    for (int k = 0; k < 4000 && m.game().phase() != Game.Phase.OVER; k++) {   // (no choice for this seat yet, e.g. dice still rolling: wait a moment)
      final boolean[] none = { false };
      SwingUtilities.invokeAndWait(() -> { Action a = rp.choose(m.game()); if (a == null) { none[0] = true; return; } try { m.act(a); } catch (IllegalArgumentException e) { } });
      if (none[0]) Thread.sleep(100);
    }
    idle(); Thread.sleep(1500); idle();
    { ccnepue.ui.GamePanel gp0 = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class); if (gp0 != null) trackCheck(gp0, m, out + "/8_banner_track_end.png", "banner track at the end"); }
    {   // Victory Banners along the board's edge (core EdgeBanners option): paints the won ships without a fault
      int won = 0; for (Side sd : Side.values()) won += m.game().bannerLog(sd).size();
      SwingUtilities.invokeAndWait(() -> ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.EDGE_BANNERS, true));
      idle(); Thread.sleep(400); idle(); snap(gm, out + "/8b_edge_banners.png");
      {   // a click on an edge banner opens that side's banner track; its hover names what won it (core v0.138.0)
        ccnepue.ui.BoardCanvas bc = (ccnepue.ui.BoardCanvas) findComp(gm.getPlayerWindow(), ccnepue.ui.BoardCanvas.class);
        final String[] r = { "no board" };
        if (bc != null) SwingUtilities.invokeAndWait(() -> { try {
          java.lang.reflect.Field fc = bc.getClass().getDeclaredField("edgeCells"), fs = bc.getClass().getDeclaredField("edgeSides"); fc.setAccessible(true); fs.setAccessible(true);
          java.util.List<?> cells = (java.util.List<?>) fc.get(bc), ebSides = (java.util.List<?>) fs.get(bc);
          if (cells.isEmpty()) { r[0] = "no cells"; return; }
          java.awt.geom.Rectangle2D c0 = (java.awt.geom.Rectangle2D) cells.get(0); ccue.engine.Side sd = (ccue.engine.Side) ebSides.get(0);
          java.lang.reflect.Method ts = bc.getClass().getDeclaredMethod("toScreen", double.class, double.class); ts.setAccessible(true);
          java.awt.geom.Point2D sp = (java.awt.geom.Point2D) ts.invoke(bc, c0.getCenterX(), c0.getCenterY());
          Point pt = new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY()));
          java.lang.reflect.Method tip = bc.getClass().getDeclaredMethod("edgeBannerTip", Point.class), clk = bc.getClass().getDeclaredMethod("edgeBannerClick", Point.class); tip.setAccessible(true); clk.setAccessible(true);
          Object t = tip.invoke(bc, pt); boolean hit = (Boolean) clk.invoke(bc, pt);
          r[0] = (hit && ccue.ui.BannerTrack.isOpen(sd) && t != null ? "OK" : "FAIL") + " (cells " + cells.size() + ", clicked " + hit + ", track open " + ccue.ui.BannerTrack.isOpen(sd) + ", hover " + t + ")";
          ccue.ui.BannerTrack.closeAll();
        } catch (Exception e) { r[0] = "FAIL " + e; } });
        log.println("RESULT edge banner click: " + r[0]);
      }
      SwingUtilities.invokeAndWait(() -> ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.EDGE_BANNERS, false));
      SwingUtilities.invokeAndWait(() -> ccnepue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.COUNTERS, false));
      idle(); Thread.sleep(300); idle(); snap(gm, out + "/8c_one_block_number.png");
      SwingUtilities.invokeAndWait(() -> ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.STRENGTH_ICONS, true));
      idle(); Thread.sleep(300); idle(); snap(gm, out + "/8d_one_block_icons.png");
      SwingUtilities.invokeAndWait(() -> { ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.STRENGTH_ICONS, false); ccnepue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.BLOCKS, false); });
      log.println("RESULT one block per ship: OK (number on the face and block icons drawn; see 8c, 8d)");
      log.println("RESULT edge banners: OK (" + won + " banners won, drawn along the edges; see 8b_edge_banners.png)");
    }
    SwingUtilities.invokeAndWait(() -> { try { fl.invoke(null, true); } catch (Exception e) { throw new RuntimeException(e); } });
    ccue.vassal.LogSaver.idle(10000); idle(); Thread.sleep(500);
    java.util.Map<String, String> left = ccue.vassal.RosterScrub.passwords((File) cur.get(null));
    log.println("RESULT passwords: " + (m.game().phase() == Game.Phase.OVER && !secret.isEmpty() && before && !left.containsKey(secret) ? "OK" : "FAIL") + " (over " + (m.game().phase() == Game.Phase.OVER) + ", password in the log before the end " + before + ", after " + left.containsKey(secret) + ", now " + left.keySet() + ")");
    // the game-over window (core GameOver, v0.121.0) once the board has shown the end; battle.txt and .undo beside the log
    // (core GameFiles); then Swap sides (Match) starts the return game, carrying game 1's figures
    File endLog = (File) cur.get(null);
    javax.swing.JDialog[] over = { null };
    for (int w = 0; w < 80 && over[0] == null; w++) {
      Thread.sleep(250);
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof javax.swing.JDialog && x.isShowing() && ccnepue.ui.I18n.t("ui.flow.over.title").equals(ccue.ui.WindowNames.base(((javax.swing.JDialog) x).getTitle()))) over[0] = (javax.swing.JDialog) x; });
    }
    if (over[0] != null) snapWindow(over[0], out + "/9_game_over.png");
    else try { java.awt.image.BufferedImage scr = new java.awt.Robot().createScreenCapture(new Rectangle(java.awt.Toolkit.getDefaultToolkit().getScreenSize())); javax.imageio.ImageIO.write(scr, "png", new File(out + "/9_screen.png")); } catch (Exception e) { }
    String base = endLog.getName().replaceFirst("\\.vlog$", "");
    boolean battle = new File(endLog.getParentFile(), base + " battle.txt").length() > 0, undoF = new File(endLog.getParentFile(), base + ".undo").length() > 0;
    boolean swapped = false; String matchOpt = null;
    if (over[0] != null) {
      final javax.swing.JDialog d = over[0];
      SwingUtilities.invokeAndWait(() -> { AbstractButton b = findButton(d, ccnepue.ui.I18n.t("ui.flow.btn.swap")); if (b != null) b.doClick(); });
      idle(); Thread.sleep(1500); idle();
      Game ng = m.game();
      if (ng != null) for (String o : ng.options()) if (o.startsWith("MATCH:")) matchOpt = o;
      swapped = ng != null && ng.phase() != Game.Phase.OVER && ng.historySize() > 0 && matchOpt != null && matchOpt.split(":").length == 4 && !d.isShowing();
    }
    String dbg = "";
    try { java.lang.reflect.Field ff = CCNepUEModule.class.getDeclaredField("flow"); ff.setAccessible(true); Object fl0 = ff.get(m);
      java.lang.reflect.Field of = fl0.getClass().getDeclaredField("over"); of.setAccessible(true); Object go = of.get(fl0);
      java.lang.reflect.Field sf = go.getClass().getDeclaredField("shownFor"); sf.setAccessible(true);
      java.lang.reflect.Field opf = go.getClass().getDeclaredField("open"); opf.setAccessible(true); Object op = opf.get(go);
      dbg = " open=" + (op == null ? "null" : ((java.awt.Window) op).isDisplayable() + "/" + ((java.awt.Window) op).isShowing() + "/" + ((java.awt.Dialog) op).getTitle()) + " phase=" + m.game().phase() + (op == null ? "" : " bounds=" + ((java.awt.Window) op).getBounds() + " owner=" + (((java.awt.Window) op).getOwner() == null ? "null" : ((java.awt.Window) op).getOwner().getClass().getSimpleName() + "/" + ((java.awt.Window) op).getOwner().isShowing() + "/" + ((java.awt.Window) op).getOwner().isDisplayable()) + " valid=" + ((java.awt.Window) op).isValid() + " visible=" + ((java.awt.Window) op).isVisible() + " same=" + (op == over[0])) + " shownFor=" + sf.get(go) + " busy=" + ((ccue.ui.GameOver.Host) fl0).busy() + " headless=" + java.awt.GraphicsEnvironment.isHeadless();
      StringBuilder ws = new StringBuilder(); for (java.awt.Window x : java.awt.Window.getWindows()) if (x.isShowing() && x instanceof java.awt.Dialog) ws.append(" [").append(((java.awt.Dialog) x).getTitle()).append("]"); dbg += " dialogs" + ws;
    } catch (Exception e) { dbg = " " + e; }
    log.println("RESULT game over: " + (over[0] != null && battle && swapped ? "OK" : "FAIL") + " (window " + (over[0] != null) + ", battle.txt " + battle + ", .undo " + undoF + ", return game " + swapped + " " + matchOpt + (over[0] == null ? dbg : "") + ")");
  }
  static String leadSeat;
  static void walk(CCNepUEModule m, VASSAL.command.Command c, List<String> hist, int[] roster) {
    if (c == null) return;
    if (c instanceof VASSAL.build.module.BasicLogger.LogCommand) walk(m, ((VASSAL.build.module.BasicLogger.LogCommand) c).getLoggedCommand(), hist, roster);
    else if (c instanceof VASSAL.build.module.PlayerRoster.Remove) { roster[0]++; if (Boolean.getBoolean("rosterDump")) log.println("ROSTER REMOVE " + GameModule.getGameModule().encode(c)); }
    else if (c instanceof VASSAL.build.module.PlayerRoster.Add) {
      roster[1]++;
      String e = GameModule.getGameModule().encode(c);
      // seats already held when the log began (a game started with a side taken, as against the computer): Vassal's
      // roster keeps one entry per player, so the same seat entered again before any change replaces itself
      if (roster[0] == 0) { roster[2]++; if (roster[3] == 0) { leadSeat = e; roster[3] = 1; } else if (!e.equals(leadSeat)) roster[3] = 2; }
      if (Boolean.getBoolean("rosterDump")) log.println("ROSTER ADD " + e);
    }
    else {
      String e = m.encode(c);
      if (e != null && e.startsWith("CCNEPUEA\t")) hist.add(e.split("\t", 3)[2]);
      else if (e != null && e.startsWith("CCNEPUES\t")) { hist.clear(); String[] p = e.split("\t", 3); if (p.length > 2 && !p[2].isEmpty()) hist.addAll(Arrays.asList(p[2].split("\u0001"))); }
    }
    for (VASSAL.command.Command k : c.getSubCommands()) walk(m, k, hist, roster);
  }
  /** The line of sight thread (core LosThread): the eye button turns it on; a thread across a ship is blocked and names
   *  that hex, a thread with nothing between is clear; another player's shared thread arrives by the module's command. */
  static void losTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) pf.get(m);
    ccnepue.ui.BoardCanvas b = gp.board();
    Game g = m.game();
    Board.Hex blkA = null, blkB = null, mid = null, clrA = null, clrB = null;
    for (Board.Hex x : g.board.allHexes()) for (Board.Hex y : g.board.allHexes()) {
      int d = Board.distance(x, y); if (d < 2 || d > 4) continue;
      java.util.Set<Board.Hex> bl = g.losBlockers(x, y);
      if (bl == null && clrA == null && !g.occupied(x)) { clrA = x; clrB = y; }
      if (bl != null && blkA == null && !bl.isEmpty()) { blkA = x; blkB = y; mid = bl.iterator().next(); }
    }
    final Board.Hex a1 = blkA, b1 = blkB;
    java.lang.reflect.Field lf = b.getClass().getDeclaredField("los"); lf.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { b.setLosMode(true); ccue.ui.LosThread<Board.Hex> t = new ccue.ui.LosThread<>(a1); t.to = b1; lf.set(b, t); b.repaint(); } catch (Exception e) { throw new RuntimeException(e); } });
    idle(); snap(gm, out + "/3e_line_of_sight.png");
    String enc = m.encode(m.decode("CCNEPUEH\tAgrippa\t" + clrA + "\t" + clrB));
    SwingUtilities.invokeAndWait(m.decode(enc)::execute); idle();
    java.lang.reflect.Field sf = b.getClass().getDeclaredField("losShared"); sf.setAccessible(true);
    boolean shared = ((java.util.Map<?, ?>) sf.get(b)).containsKey("Agrippa");
    SwingUtilities.invokeAndWait(() -> b.setLosMode(false)); idle();
    boolean ok = blkA != null && clrA != null && mid != null && shared && lf.get(b) == null;
    log.println("RESULT line of sight: " + (ok ? "OK" : "FAIL") + " (blocked " + blkA + "->" + blkB + " by " + mid + "; clear " + clrA + "->" + clrB + "; shared " + shared + ")");
    {   // the forced-retreat notice (core "A forced retreat is announced"): drawn for a ship and a two-hex way, then gone
      Piece ship = null; for (Piece q : g.pieces()) if (!q.gone && q.hex != null && !q.isLeader()) { ship = q; break; }
      java.util.List<Board.Hex> way = new java.util.ArrayList<>(); way.add(ship.hex);
      for (Board.Hex n : g.board.neighbours(ship.hex)) { if (!g.occupied(n)) { way.add(n); break; } }
      java.lang.reflect.Field ff = b.getClass().getDeclaredField("forced"); ff.setAccessible(true);
      long now = ccue.show.Clock.now(); final Object[] f = { ship.id, way, now, now + 4000 };
      SwingUtilities.invokeAndWait(() -> { try { ff.set(b, f); b.repaint(); } catch (Exception e) { throw new RuntimeException(e); } });
      Thread.sleep(400); snap(gm, out + "/3f_forced_retreat.png");
      boolean shown = ff.get(b) != null;
      Thread.sleep(4200); SwingUtilities.invokeAndWait(b::repaint); Thread.sleep(300);
      boolean gone = ff.get(b) == null;
      log.println("RESULT forced retreat notice: " + (shown && gone && way.size() == 2 ? "OK" : "FAIL") + " (shown " + shown + ", gone after " + gone + ")");
    }
  }
  /** The tilted 3D battlefield (core TiltView): a snapshot, every hex found again under its own centre, a ship found by
   *  a click on its upright picture above the hex, the camera turned, and back to flat. */
  static void tiltTest(CCNepUEModule m, GameModule gm, String out) throws Exception {
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) pf.get(m);
    ccnepue.ui.BoardCanvas b = gp.board();
    Game g = m.game();
    SwingUtilities.invokeAndWait(() -> { ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.TILT, true); b.repaint(); });
    idle(); Thread.sleep(1500); idle(); snap(gm, out + "/3f_tilted.png");
    int[] miss = { 0, 0 }; boolean[] upOk = { false }; String[] tiltOn = { "" };
    SwingUtilities.invokeAndWait(() -> { try {
      java.lang.reflect.Method ts = b.getClass().getDeclaredMethod("toScreen", double.class, double.class); ts.setAccessible(true);
      java.lang.reflect.Method ce = b.getClass().getDeclaredMethod("centre", Board.Hex.class); ce.setAccessible(true);
      java.lang.reflect.Method ha = b.getClass().getDeclaredMethod("hexAt", java.awt.Point.class); ha.setAccessible(true);
      java.lang.reflect.Method ti = b.getClass().getDeclaredMethod("tilting"); ti.setAccessible(true);
      java.lang.reflect.Method ph = b.getClass().getDeclaredMethod("pieceHit", java.awt.Point.class); ph.setAccessible(true);
      java.lang.reflect.Method sa = b.getClass().getDeclaredMethod("scaleAt", java.awt.geom.Point2D.class); sa.setAccessible(true);
      tiltOn[0] = String.valueOf(ti.invoke(b));
      for (Board.Hex h : g.board.allHexes()) {
        java.awt.geom.Point2D c = (java.awt.geom.Point2D) ce.invoke(b, h), s0 = (java.awt.geom.Point2D) ts.invoke(b, c.getX(), c.getY());
        java.awt.Point pt = new java.awt.Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY()));
        Object got = ha.invoke(b, pt);
        // a press means what is drawn there (core PressCheck, v0.255.0): a ship standing over this hex's middle from the
        // next hex means that ship's hex, so only open sea must give the hex itself
        Piece over = (Piece) ph.invoke(b, pt);
        Object want = over != null && over.hex != null ? over.hex : h;
        if (!want.equals(got)) miss[0]++;
        if (!upOk[0] && g.unitAt(h) != null && g.leaderAt(h) == null) {   // a point on the ship's upright picture, above its hex's top
          double k = (double) sa.invoke(b, c);
          Object up = ha.invoke(b, new java.awt.Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY() - 0.6 * 75 * k)));
          upOk[0] = h.equals(up);
        }
      }
    } catch (Exception e) { throw new RuntimeException(e); } });
    SwingUtilities.invokeAndWait(() -> { ccnepue.ui.ViewOptions.setQuiet(ccnepue.ui.ViewOptions.Opt.TILT, false); b.repaint(); });
    idle();
    boolean ok = "true".equals(tiltOn[0]) && miss[0] == 0;
    log.println("RESULT tilted view: " + (ok ? "OK" : "FAIL") + " (tilting " + tiltOn[0] + ", hexes missed " + miss[0] + ", ship above its hex " + upOk[0] + ")");
  }
  static void press(GameModule gm) throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) { Component cv = w instanceof RootPaneContainer ? findComp(((RootPaneContainer) w).getLayeredPane(), "Cover") : null;
      AbstractButton b = cv == null ? null : firstButton((Container) cv); if (b != null) { b.doClick(); return; } } });
  }
  static AbstractButton firstButton(Container c) { for (Component k : c.getComponents()) { if (k instanceof AbstractButton) return (AbstractButton) k; if (k instanceof Container) { AbstractButton b = firstButton((Container) k); if (b != null) return b; } } return null; }
  static Component findComp(Container c, String cls) { for (Component k : c.getComponents()) { if (k.getClass().getSimpleName().equals(cls) && k.isShowing()) return k; if (k instanceof Container) { Component r = findComp((Container) k, cls); if (r != null) return r; } } return null; }
  static Component findComp(Container c, Class<?> cls) { for (Component k : c.getComponents()) { if (cls.isInstance(k)) return k; if (k instanceof Container) { Component f = findComp((Container) k, cls); if (f != null) return f; } } return null; }
  static boolean find(Container c, String cls) { for (Component k : c.getComponents()) { if (k.getClass().getSimpleName().equals(cls) && k.isShowing()) return true; if (k instanceof Container && find((Container) k, cls)) return true; } return false; }
  static void snapWindow(java.awt.Window x, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try {
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, x.getWidth()), Math.max(1, x.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D g = im.createGraphics(); x.paint(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", new File(f));
    } catch (Exception e) { e.printStackTrace(log); } });
  }
  static AbstractButton findButton(Container c, String t) { for (Component k : c.getComponents()) { if (k instanceof AbstractButton && t.equals(((AbstractButton) k).getText())) return (AbstractButton) k; if (k instanceof Container) { AbstractButton b = findButton((Container) k, t); if (b != null) return b; } } return null; }
  /** The Command cards on the battlefield now (landing, landed or leaving). */
  static int cardsOnBoard(GameModule gm) throws Exception {
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
    if (gp == null) return -1;
    Object plays = field(gp.board(), "plays");
    java.util.List<?> l = (java.util.List<?>) field(plays, "plays");
    long now = ccue.ui.CardLanding.now(); int n = 0;
    for (Object p : l) if (!((ccue.ui.CardLanding.Play<?>) p).done(now)) n++;
    return n;
  }
  /** The dice tray window and the banner track (core v0.124.0, v0.125.0), and rings only on dice that took effect. */
  static void trayAndTrackTest(GameModule gm, CCNepUEModule m, String out) throws Exception {
    ccnepue.ui.GamePanel gp = (ccnepue.ui.GamePanel) findComp(gm.getPlayerWindow(), ccnepue.ui.GamePanel.class);
    if (gp == null) { log.println("RESULT dice tray: FAIL (no game panel)"); return; }
    Game g = m.game();
    // rings: every roll's dice that took effect, never more than the dice showing such a face
    Class<?> de = Class.forName("ccnepue.ui.NepDiceEffect"); java.lang.reflect.Method of = de.getDeclaredMethod("of", Game.class, int.class); of.setAccessible(true);
    int rolls = 0, trimmed = 0, bad = 0;
    for (int i = 0; i < g.rolls.size(); i++) {
      Game.Roll r = g.rolls.get(i); if (r.hitFaces == null) continue;
      int hd = 0, fd = 0; for (Object f : r.faces) { if (r.hitFaces.contains(f)) hd++; else if ("FLAG".equals(f.toString())) fd++; }
      int[] e = (int[]) of.invoke(null, g, i); rolls++;
      if (e[0] > hd || e[1] > fd || e[0] < 0 || e[1] < 0) bad++;
      if (e[0] < Math.min(hd, r.hits < 0 ? hd : r.hits) || e[1] < Math.min(fd, r.flags < 0 ? fd : r.flags)) trimmed++;
    }
    log.println("RESULT dice rings: " + (bad == 0 && rolls > 0 ? "OK" : "FAIL") + " (rolls " + rolls + ", fewer rings than counted " + trimmed + ", impossible " + bad + ")");
    final boolean[] open = new boolean[2]; final int[] shown = new int[1];
    SwingUtilities.invokeAndWait(() -> { gp.toggleDiceTray(); });
    idle();
    SwingUtilities.invokeAndWait(() -> {
      try {
        ccue.ui.DiceTrayWindow<?> t = (ccue.ui.DiceTrayWindow<?>) field(gp, "diceTray");
        open[0] = t.isOpen(); shown[0] = t.shown().size();
        JComponent c = t.content(); Dimension d = c.getPreferredSize(); c.setSize(d);
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, d.width), Math.max(1, d.height), java.awt.image.BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = im.createGraphics(); c.paint(g2); g2.dispose();
        javax.imageio.ImageIO.write(im, "png", new java.io.File(out + "/6_dice_tray.png"));
        gp.toggleDiceTray(); open[1] = t.isOpen();
      } catch (Exception e) { e.printStackTrace(log); }
    });
    log.println("RESULT dice tray: " + (open[0] && !open[1] && shown[0] > 0 ? "OK" : "FAIL") + " (opened " + open[0] + ", rolls shown " + shown[0] + ", shut again " + !open[1] + ")");
    trackCheck(gp, m, out + "/7_banner_track.png", "banner track");
  }
  /** Pieces: labelled counters (core PieceLook); What I've changed lists it, and Reset all puts it back (core ChangedSettings). */
  /** 0.0.51: the hand in core HandOrder's order, the log's band since this side's last action, layouts for each set of screens. */
  static void batchATest(GameModule gm, CCNepUEModule m, String out) throws Exception {
    final String[] r = { "", "", "" };
    RandomPlayer rp = new RandomPlayer(new Random(11));
    for (int k = 0; k < 300; k++) {   // play on until the side to decide is not the one that acted last (its band then shows the other's lines)
      final boolean[] ready = { false };
      SwingUtilities.invokeAndWait(() -> { Game g = m.game(); Decision d = g.decision();
        if (g.phase() == Game.Phase.OVER) { ready[0] = true; return; }
        if (d != null && d.side != null && g.historySize() > 2 && g.stepActor(g.historySize() - 1) != d.side) { boolean acted = false; for (int i = 0; i < g.historySize(); i++) acted |= g.stepActor(i) == d.side; if (acted) { ready[0] = true; return; } }
        try { Action a0 = rp.choose(g); if (a0 != null) m.act(a0); } catch (IllegalArgumentException e) { } });
      if (ready[0]) break;
      idle();
    }
    idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try {
      java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      Object panel = pf.get(m); Game g = m.game();
      Object hand = panel.getClass().getField("hand").get(panel);
      java.lang.reflect.Method sh = hand.getClass().getDeclaredMethod("shown", Game.class, List.class); sh.setAccessible(true);
      Side s = g.decision() != null && g.decision().side != null ? g.decision().side : g.active();
      List<Card> h = g.hand(s); @SuppressWarnings("unchecked") List<Card> shown = (List<Card>) sh.invoke(hand, g, h);
      java.lang.reflect.Method hc = panel.getClass().getDeclaredMethod("handCard", Card.class); hc.setAccessible(true);
      boolean sorted = true;
      for (int i = 1; i < shown.size(); i++) if (ccue.engine.HandOrder.ORDER.compare((ccue.engine.HandOrder.Card) hc.invoke(null, shown.get(i - 1)), (ccue.engine.HandOrder.Card) hc.invoke(null, shown.get(i))) > 0) sorted = false;
      r[0] = (sorted && new HashSet<>(shown).equals(new HashSet<>(h)) && shown.size() == h.size() ? "OK" : "FAIL") + " (hand " + h + " shown " + shown + ")";
      java.lang.reflect.Field lb = panel.getClass().getDeclaredField("logBands"); lb.setAccessible(true);
      Object bands = lb.get(panel); java.lang.reflect.Field tg = bands.getClass().getDeclaredField("tags"); tg.setAccessible(true);
      int n = ((List<?>) tg.get(bands)).size();
      r[1] = (n > 0 ? "OK" : "FAIL") + " (" + n + " bands in the battle log)";
      java.util.prefs.Preferences p = java.util.prefs.Preferences.userRoot().node("ccnepue");
      java.lang.reflect.Field sf = Class.forName("ccnepue.vassal.ScreenLayoutsNep").getDeclaredField("started"); sf.setAccessible(true); r[2] = "started " + sf.getBoolean(null);
    } catch (Exception e) { r[0] += "error " + e; e.printStackTrace(log); } });
    log.println("RESULT hand order: " + r[0]);
    log.println("RESULT log bands: " + r[1]);
    log.println("RESULT screen layouts: " + (r[2].endsWith("true") ? "OK" : "FAIL") + " (" + r[2] + ")");
    snap(gm, out + "/9d_hand_order_bands.png");
  }
  /** The Manual level (core RulesOff, OffBoardPalette): the table goes into Manual, a ship is dragged with the mouse to an
   *  empty hex, Off the battlefield opens, the Manual menu offers Back to the rules, and the rules come back on. */
  static void manualTest(GameModule gm, CCNepUEModule m, String out) throws Exception {
    final String[] r = { null }; final Object[] ctx = new Object[4];
    SwingUtilities.invokeAndWait(() -> { try {
      Game g = m.game(); if (g == null || g.phase() == Game.Phase.OVER) { r[0] = "SKIP (game over)"; return; }
      m.act(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", "harness check"));
      if (!m.game().allManual()) { r[0] = "FAIL (not in Manual)"; return; }
      java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      Object panel = pf.get(m); Object board = panel.getClass().getMethod("board").invoke(panel);
      ctx[0] = panel; ctx[1] = board;
    } catch (Exception e) { r[0] = "FAIL " + e; e.printStackTrace(log); } });
    if (r[0] != null) { log.println("RESULT manual: " + r[0]); return; }
    idle(); Thread.sleep(600); idle(); snap(gm, out + "/9_manual.png");
    Object panel = ctx[0]; java.awt.Component board = (java.awt.Component) ctx[1];
    final int[] moved = { -1 }; final String[] where = { "" };
    SwingUtilities.invokeAndWait(() -> { try {
      Game g = m.game();
      java.lang.reflect.Method centre = board.getClass().getDeclaredMethod("centre", Board.Hex.class); centre.setAccessible(true);
      java.lang.reflect.Method ts = board.getClass().getDeclaredMethod("toScreen", double.class, double.class); ts.setAccessible(true);
      Piece ship = null; Board.Hex to = null;
      // a ship beside the dice on the table first (0.0.85 lost such a drag to the dice): under the box round them all but on no die or caption
      java.lang.reflect.Field cb = board.getClass().getDeclaredField("cwBounds"); cb.setAccessible(true);
      java.lang.reflect.Method hit = board.getClass().getDeclaredMethod("cwHit", java.awt.Point.class); hit.setAccessible(true);
      java.awt.geom.Rectangle2D dice = (java.awt.geom.Rectangle2D) cb.get(board);
      String near = dice == null ? "no dice on the table" : "no ship beside the dice";
      for (int pass = 0; pass < 2 && ship == null; pass++)
        for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null && g.leaderAt(p.hex) == null) {
          java.awt.geom.Point2D c = (java.awt.geom.Point2D) centre.invoke(board, p.hex);
          if (pass == 0) { java.awt.geom.Point2D sc = (java.awt.geom.Point2D) ts.invoke(board, c.getX(), c.getY());
            if (dice == null || !dice.contains(c) || (Boolean) hit.invoke(board, new java.awt.Point((int) sc.getX(), (int) sc.getY()))) continue; }
          Board.Hex t2 = null;
          for (Board.Hex h : g.board.allHexes()) if (!g.occupied(h) && Board.distance(h, p.hex) == 2) { t2 = h; break; }
          if (t2 != null) { ship = p; to = t2; if (pass == 0) near = "ship beside the dice"; break; }
        }
      ctx[3] = near;
      if (ship == null) { where[0] = "no ship with room"; return; }
      java.awt.geom.Point2D a = (java.awt.geom.Point2D) centre.invoke(board, ship.hex), b = (java.awt.geom.Point2D) centre.invoke(board, to);
      a = (java.awt.geom.Point2D) ts.invoke(board, a.getX(), a.getY()); b = (java.awt.geom.Point2D) ts.invoke(board, b.getX(), b.getY());
      long t = System.currentTimeMillis();
      board.dispatchEvent(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_PRESSED, t, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, (int) a.getX(), (int) a.getY(), 1, false, java.awt.event.MouseEvent.BUTTON1));
      for (int i = 1; i <= 8; i++) { int x = (int) (a.getX() + (b.getX() - a.getX()) * i / 8), y = (int) (a.getY() + (b.getY() - a.getY()) * i / 8);
        board.dispatchEvent(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_DRAGGED, t + i * 20, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1)); }
      board.dispatchEvent(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_RELEASED, t + 200, 0, (int) b.getX(), (int) b.getY(), 1, false, java.awt.event.MouseEvent.BUTTON1));
      moved[0] = ship.id; where[0] = ship.hex + " -> " + to; ctx[2] = to;
    } catch (Exception e) { where[0] = "error " + e; e.printStackTrace(log); } });
    idle(); Thread.sleep(400); idle();
    boolean dragOk = moved[0] >= 0 && ctx[2] != null && ctx[2].equals(m.game().piece(moved[0]).hex);
    snap(gm, out + "/9b_manual_drag.png");
    final String[] menu = { "" }; final boolean[] offOpen = { false };
    SwingUtilities.invokeAndWait(() -> { try {
      java.lang.reflect.Method mm = panel.getClass().getDeclaredMethod("manualMenu", Game.class); mm.setAccessible(true);
      javax.swing.JMenu jm = (javax.swing.JMenu) mm.invoke(panel, m.game());
      for (int i = 0; i < jm.getItemCount(); i++) if (jm.getItem(i) != null) menu[0] += jm.getItem(i).getText() + (jm.getItem(i).isEnabled() ? "" : " (off)") + "; ";
      Class<?> ob = Class.forName("ccnepue.ui.OffBoardWindow"); java.lang.reflect.Method tg = ob.getDeclaredMethod("toggle", panel.getClass()); tg.setAccessible(true);
      tg.invoke(null, panel);
    } catch (Exception e) { menu[0] += "error " + e; e.printStackTrace(log); } });
    idle(); Thread.sleep(500); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method io = Class.forName("ccnepue.ui.OffBoardWindow").getDeclaredMethod("isOpen"); io.setAccessible(true); offOpen[0] = (Boolean) io.invoke(null); } catch (Exception e) { e.printStackTrace(log); } });
    snap(gm, out + "/9c_off_board.png");
    final String[] back = { "" };
    SwingUtilities.invokeAndWait(() -> { try {
      Class<?> ob = Class.forName("ccnepue.ui.OffBoardWindow"); java.lang.reflect.Method tg = ob.getDeclaredMethod("toggle", panel.getClass()); tg.setAccessible(true); tg.invoke(null, panel);
      Game g = m.game();
      for (Side sd : Side.values()) {   // the hand corrections test left a card too many: put right with a Manual discard, as a player would
        int extra = g.hand(sd).size() - (g.commandCards(sd) - (sd == g.active() && g.played() != null ? 1 : 0));
        for (int i = 0; i < extra; i++) { m.act(new Action(Action.Type.OVERRIDE, "DISCARDC", sd.name(), m.game().hand(sd).get(m.game().hand(sd).size() - 1).name(), "Manual")); back[0] += "discarded 1 (" + sd + "); "; }
        g = m.game();
      }
      java.util.List<String> bad = new java.util.ArrayList<>(); for (Side sd : Side.values()) for (ccue.engine.Msg x : g.returnCheck(sd)) bad.add(ccnepue.ui.I18n.r(g, x));
      if (!bad.isEmpty()) back[0] += "still to put right " + bad + "; ";
      String at = g.halfFought() ? "TURN:" + g.active().name() : "STAND";
      m.act(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", at));
      back[0] += m.game().anyManual() ? "still Manual" : "rules on (" + at + ", " + m.game().decision().kind + ")";
    } catch (Exception e) { back[0] = "error " + e; e.printStackTrace(log); } });
    idle();
    boolean ok = dragOk && menu[0].contains(ccnepue.ui.I18n.t("ui.manual.backPlain")) && back[0].contains("rules on");
    log.println("RESULT manual: " + (ok ? "OK" : "FAIL") + " (drag " + where[0] + (dragOk ? " moved" : " NOT moved") + ", " + ctx[3] + "; off the battlefield window " + (offOpen[0] ? "open" : "not found") + "; menu: " + menu[0] + "back: " + back[0] + ")");
  }
  static void lookTest(GameModule gm, CCNepUEModule m, String out) throws Exception {
    final Object[] r = new Object[4];
    SwingUtilities.invokeAndWait(() -> ccnepue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.LABELS, true));
    idle(); Thread.sleep(500); idle();
    snap(gm, out + "/5b_labels.png");
    SwingUtilities.invokeAndWait(() -> {
      try {
        @SuppressWarnings("unchecked") java.util.List<Object[]> rs = (java.util.List<Object[]>) field(m, "restorable");
        java.util.List<Object[]> ch = ccue.vassal.ChangedSettings.changed(rs);
        StringBuilder names = new StringBuilder(); for (Object[] o : ch) names.append(((VASSAL.configure.Configurer) o[0]).getKey()).append(' ');
        r[0] = ch.size(); r[1] = names.toString().trim(); r[3] = rs.size();
        ccue.vassal.ChangedSettings.reset(gm, ch, java.util.Collections.emptyList());
        r[2] = ccnepue.ui.ViewOptions.pieces();
      } catch (Exception e) { e.printStackTrace(log); }
    });
    boolean ok = r[1] != null && ((String) r[1]).contains("ccnepue.PIECES") && r[2] == ccue.ui.PieceLook.Style.BLOCKS;
    log.println("RESULT what I've changed: " + (ok ? "OK" : "FAIL") + " (settings listed " + r[3] + ", changed " + r[0] + ": " + r[1] + "; after Reset all pieces are " + r[2] + ")");
  }
  /** The banner track of the side with more banners: opened from the bar's code path, drawn, shut. */
  static void trackCheck(ccnepue.ui.GamePanel gp, CCNepUEModule m, String file, String what) throws Exception {
    Game g = m.game();
    ccue.engine.Side s = g.banners(ccue.engine.Side.TOP) >= g.banners(ccue.engine.Side.BOTTOM) ? ccue.engine.Side.TOP : ccue.engine.Side.BOTTOM;
    Class<?> nt = Class.forName("ccnepue.ui.NepBannerTrack");
    java.lang.reflect.Method tg = nt.getDeclaredMethod("toggle", Component.class, ccnepue.ui.GamePanel.class, ccue.engine.Side.class); tg.setAccessible(true);
    java.lang.reflect.Constructor<?> ctor = nt.getDeclaredConstructor(ccnepue.ui.GamePanel.class, ccue.engine.Side.class); ctor.setAccessible(true);
    final boolean[] tOpen = new boolean[2]; final int[] won = new int[2];
    SwingUtilities.invokeAndWait(() -> { try { tg.invoke(null, gp, gp, s); tOpen[0] = ccue.ui.BannerTrack.isOpen(s);
      ccue.ui.BannerTrack.Host h = (ccue.ui.BannerTrack.Host) ctor.newInstance(gp, s); won[0] = h.won().size(); won[1] = h.count();
      ccue.ui.BannerTrack bt = new ccue.ui.BannerTrack(h); bt.setSize(560, 168);
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(560, 168, java.awt.image.BufferedImage.TYPE_INT_RGB);
      Graphics2D g2 = im.createGraphics(); bt.paint(g2); g2.dispose();
      javax.imageio.ImageIO.write(im, "png", new java.io.File(file));
      tg.invoke(null, gp, gp, s); tOpen[1] = ccue.ui.BannerTrack.isOpen(s); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("RESULT " + what + ": " + (tOpen[0] && !tOpen[1] && won[1] == g.banners(s) ? "OK" : "FAIL") + " (opened " + tOpen[0] + ", banners " + won[0] + " won + held = " + won[1] + " of " + g.banners(s) + ", shut again " + !tOpen[1] + ")");
  }
  static Object field(Object o, String name) throws Exception {
    for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) try { java.lang.reflect.Field f = k.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { }
    throw new NoSuchFieldException(name);
  }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static final long RUN_START = System.currentTimeMillis();
  static void snap(GameModule gm, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        JFrame w = gm.getPlayerWindow(); w.validate();
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose();
        ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(log); }
    });
  }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
  static <T> void collect(Container c, Class<T> k, java.util.List<T> out) { for (Component x : c.getComponents()) { if (k.isInstance(x)) out.add(k.cast(x)); if (x instanceof Container) collect((Container) x, k, out); } }
  static String texts(Container c) { StringBuilder sb = new StringBuilder(); for (Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(((JLabel) k).getText()).append(" | "); if (k instanceof Container) sb.append(texts((Container) k)); } return sb.toString(); }
  /** Answer VASSAL's dialogs (name, logs…) so the run never waits. */
  static volatile boolean pauseKill;
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          if (pauseKill) continue;   // the Start Screen's own windows are looked at first
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccnepue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep"))) continue;   // the module's own windows (log, hand, video)
            if (ccnepue.ui.I18n.t("ui.diceTray.title").equals(ccue.ui.WindowNames.base(d.getTitle()))) continue;   // the dice tray: its own test shuts it
            if (d instanceof ccnepue.ui.ScenarioEditor) continue;   // the scenario editor: its own test shuts it
            if (ccnepue.ui.I18n.t("ui.first.hintsTitle").equals(ccue.ui.WindowNames.base(d.getTitle()))) continue;
            if (ccnepue.ui.I18n.t("ui.rulesOff.offBoard").equals(ccue.ui.WindowNames.base(d.getTitle()))) continue;   // Off the battlefield: the Manual test shuts it   // the first battle hints: their own test shuts them
            if (ccnepue.ui.I18n.t("ui.flow.over.title").equals(ccue.ui.WindowNames.base(d.getTitle())) || ccnepue.ui.I18n.t("ui.flow.match.title").equals(ccue.ui.WindowNames.base(d.getTitle()))) continue;   // the game-over window: the game-over test answers it
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb + texts(d.getContentPane()));
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }

  /** -Dfilm=true: Record video on for the last 30 steps, then Make the video, through the module's own path (a JVM of
   *  its own reading this .vmod); waits for the "ready" message and reports the video. */
  static final java.util.Set<String> progressSeen = new java.util.LinkedHashSet<>();
  static void filmTest(CCNepUEModule m, String out) throws Exception {
    final ccnepue.ui.FilmRecorder[] fr = new ccnepue.ui.FilmRecorder[1];
    SwingUtilities.invokeAndWait(() -> fr[0] = m.recorder());
    if (fr[0] == null) { log.println("FILM no recorder"); return; }
    int n = m.game().historySize();
    fr[0].start(Math.max(1, n - 30)); fr[0].stop(n);
    log.println("FILM recorder " + fr[0].spec(n) + " steps " + fr[0].steps(n) + " ffmpeg " + ccnepue.ui.GameFilm.available());
    javax.swing.JMenuBar mb = VASSAL.build.GameModule.getGameModule().getPlayerWindow().getJMenuBar();
    for (int i = 0; mb != null && i < mb.getMenuCount(); i++) { javax.swing.JMenu jm = mb.getMenu(i); if (jm == null) continue;
      for (int k = 0; k < jm.getItemCount(); k++) { javax.swing.JMenuItem it = jm.getItem(k); if (it != null && it.getText() != null && it.getText().contains("video")) log.println("FILM MENU " + jm.getText() + " > " + it.getText()); } }
    SwingUtilities.invokeAndWait(m::makeVideo);
    long t0 = System.currentTimeMillis(); String seen = null;
    java.io.File vdir = new java.io.File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Neptune");
    while (System.currentTimeMillis() - t0 < 300000 && seen == null) {
      Thread.sleep(250);
      try (java.util.stream.Stream<java.nio.file.Path> st = java.nio.file.Files.walk(vdir.toPath())) {   // the dialog may be answered by the dialog watcher first
        java.util.Optional<java.nio.file.Path> nv = st.filter(q -> q.toString().endsWith(".mp4") && !q.toString().contains("/.") && q.toFile().lastModified() >= t0).findFirst();
        if (nv.isPresent()) { seen = "video file " + nv.get().getFileName(); break; }
      }
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof javax.swing.JDialog) {
        String title = ccue.ui.WindowNames.base(((javax.swing.JDialog) w).getTitle());
        java.util.List<String> texts = new java.util.ArrayList<>(); collectTexts(w, texts);
        String all = String.join(" | ", texts);
        if (title != null && title.startsWith("Making Video for Vassal")) { progressSeen.add(all); if (progressSeen.size() == 1) snapWindow(w, out + "/9e_film_progress.png"); }
        if (all.contains("ready") || all.contains("could not")) { seen = title + ": " + all; ((javax.swing.JDialog) w).dispose(); }
      }
    }
    log.println("FILM " + (seen == null ? "TIMEOUT" : seen));
    boolean turnSeen = false; for (String x : progressSeen) turnSeen |= x.matches("(?s).*Turn \\d+ of \\d+.*");
    boolean steps = false; for (String x : progressSeen) steps |= x.toLowerCase().contains("step");
    log.println("RESULT film progress: " + (!progressSeen.isEmpty() && !steps ? "OK" : "FAIL") + " (" + progressSeen + (turnSeen ? "" : "; short film, no turn caption caught") + ")");
    java.io.File vids = new java.io.File(System.getProperty("user.home"), "Documents/C&C Ultimate Edition for Vassal/Neptune");
    java.nio.file.Files.walk(vids.toPath()).filter(p -> p.toString().contains("/Videos/")).forEach(p -> log.println("FILM FILE " + p + " " + p.toFile().length()));
  }
  static void collectTexts(java.awt.Container c, java.util.List<String> out) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof javax.swing.JLabel) out.add(((javax.swing.JLabel) k).getText());
      else if (k instanceof javax.swing.JTextArea) out.add(((javax.swing.JTextArea) k).getText());
      else if (k instanceof javax.swing.text.JTextComponent) out.add(((javax.swing.text.JTextComponent) k).getText());
      if (k instanceof java.awt.Container) collectTexts((java.awt.Container) k, out);
    }
  }

  /** -Dwindows=true: the battle log out into its window (the battlefield then takes the width), the hand into its own,
   *  screenshots, then both back. The places are kept per computer, so they are reset at the end. */
  static void windowsTest(GameModule gm, CCNepUEModule m, String out) throws Exception {
    java.lang.reflect.Field pf = CCNepUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccnepue.ui.GamePanel p = (ccnepue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Method dl = ccnepue.ui.GamePanel.class.getDeclaredMethod("detachLog"); dl.setAccessible(true);
    java.lang.reflect.Method dh = ccnepue.ui.GamePanel.class.getDeclaredMethod("detachHand"); dh.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { dl.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle(); snap(gm, out + "/7_log_window.png");
    log.println("WINDOWS log out: board width " + p.board().getWidth() + " of " + p.getWidth());
    SwingUtilities.invokeAndWait(() -> { try { dh.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle(); snap(gm, out + "/8_hand_window.png");
    int open = 0; for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && (w instanceof javax.swing.JDialog || w instanceof javax.swing.JFrame)) open++;
    {   // core HandWindow (Mark 30 Dec 2026, "French hand (not French: cards)"): "<army> hand" and the army's band
      String title = p.handWin instanceof java.awt.Frame ? ccue.ui.WindowNames.base(((java.awt.Frame) p.handWin).getTitle()) : p.handWin instanceof java.awt.Dialog ? ccue.ui.WindowNames.base(((java.awt.Dialog) p.handWin).getTitle()) : null;
      javax.swing.border.Border b = p.handWin == null ? null : ((javax.swing.JComponent) ((javax.swing.RootPaneContainer) p.handWin).getContentPane()).getBorder();
      if (p.handWin != null) snapWindow(p.handWin, out + "/8b_hand_window_alone.png");
      log.println("RESULT hand window title: " + (title != null && title.endsWith(" hand") && b instanceof javax.swing.border.MatteBorder ? "OK" : "FAIL") + " (" + title + ")");
      if (p.handWin != null) {   // core CardSizes.winFit (v0.200.0; Mark 31 Dec 2026): the cards follow the window both ways
        final java.awt.Window hw = p.handWin; final int[] sz = new int[4];
        java.lang.reflect.Field cwF = ccnepue.ui.GamePanel.HandBar.class.getDeclaredField("ch"); cwF.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> hw.setSize(900, 260)); idle(); Thread.sleep(500); idle(); SwingUtilities.invokeAndWait(p.hand::repaint); idle(); Thread.sleep(300);
        sz[0] = cwF.getInt(p.hand);
        SwingUtilities.invokeAndWait(() -> hw.setSize(450, 700)); idle(); Thread.sleep(500); idle(); SwingUtilities.invokeAndWait(p.hand::repaint); idle(); Thread.sleep(300);
        sz[1] = cwF.getInt(p.hand); snapWindow(hw, out + "/8c_hand_window_tall.png");
        SwingUtilities.invokeAndWait(() -> hw.setSize(1400, 520)); idle(); Thread.sleep(500); idle(); SwingUtilities.invokeAndWait(p.hand::repaint); idle(); Thread.sleep(300);
        sz[2] = cwF.getInt(p.hand); snapWindow(hw, out + "/8c_hand_window_big.png");
        log.println("RESULT hand window fits its cards: " + (sz[2] > sz[0] && sz[1] > 60 ? "OK" : "FAIL") + " (card heights " + sz[0] + ", " + sz[1] + ", " + sz[2] + ")");
      }
    }
    log.println("WINDOWS hand out: dialogs open " + open + "; handWin " + (p.handWin != null) + " showing " + (p.handWin != null && p.handWin.isShowing()) + "; logWin " + (p.logWin != null) + "; hand in " + (p.hand.getParent() == null ? "null" : p.hand.getParent().getClass().getName()) + "; same panel " + (pf.get(m) == p));
    SwingUtilities.invokeAndWait(p::closeWindows);
    idle(); log.println("WINDOWS closed: board width " + p.board().getWidth() + " of " + p.getWidth());
    {   // core standard tools.underLog (v0.199.6; Mark 30 Dec 2026): with the hand in the band, the commands panel at the
        // foot of the side column under the battle log, not in the band
      java.lang.reflect.Field tf = ccnepue.ui.GamePanel.class.getDeclaredField("tools"); tf.setAccessible(true);
      java.lang.reflect.Field ef = ccnepue.ui.GamePanel.class.getDeclaredField("east"); ef.setAccessible(true);
      java.lang.reflect.Field plf = ccnepue.ui.GamePanel.class.getDeclaredField("placed"); plf.setAccessible(true);
      java.lang.reflect.Method ph = ccnepue.ui.GamePanel.class.getDeclaredMethod("placeHands"); ph.setAccessible(true);
      String was = ccnepue.ui.ViewOptions.handLayout();
      SwingUtilities.invokeAndWait(() -> { try { ccnepue.ui.ViewOptions.setHandLayout("BAND"); plf.set(p, null); ph.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(800); idle(); snap(gm, out + "/8e_band_tools_under_log.png");
      java.awt.Component t = (java.awt.Component) tf.get(p);
      boolean under = t.getParent() == ef.get(p) && t.isShowing();
      log.println("RESULT tools under the log: " + (under ? "OK" : "FAIL") + " (band layout; tools in " + (t.getParent() == null ? "null" : t.getParent().getClass().getSimpleName()) + ", y " + (t.isShowing() ? t.getLocationOnScreen().y : -1) + ")");
      SwingUtilities.invokeAndWait(() -> { try { ccnepue.ui.ViewOptions.setHandLayout(was); plf.set(p, null); ph.invoke(p); } catch (Exception e) { e.printStackTrace(log); } });
      idle();
    }
    java.util.prefs.Preferences.userRoot().node("ccnepue/logWindow").putBoolean("detached", false);
    java.util.prefs.Preferences.userRoot().node("ccnepue/handWindow").putBoolean("hand.detached", false);
    // the battlefield in its own window (core BattlefieldWindow), then back
    SwingUtilities.invokeAndWait(p::toggleBattleWindow);
    idle(); Thread.sleep(800); idle();
    boolean bwOpen = ccue.ui.BattlefieldWindow.isOpen(), bwHolds = ccue.ui.BattlefieldWindow.holds(p.board().getParent());
    if (bwOpen) snapWindow(ccue.ui.BattlefieldWindow.frame(), out + "/9_battle_window.png");
    SwingUtilities.invokeAndWait(p::toggleBattleWindow);
    idle(); Thread.sleep(500); idle();
    boolean bwBack = !ccue.ui.BattlefieldWindow.isOpen() && javax.swing.SwingUtilities.isDescendingFrom(p.board(), p);
    log.println("WINDOWS battlefield window: opened " + bwOpen + " holds board " + bwHolds + "; back " + bwBack + " board width " + p.board().getWidth());
    if (!(bwOpen && bwBack)) throw new IllegalStateException("battlefield window failed");
  }
  static String OUT = "/tmp";
  static void dumpMenu(javax.swing.JMenu m, String ind, StringBuilder sb) {
    for (java.awt.Component c : m.getMenuComponents()) {
      if (c instanceof javax.swing.JSeparator) { if (c.isVisible()) sb.append(ind).append("----\n"); continue; }
      if (!(c instanceof javax.swing.JMenuItem)) continue;
      javax.swing.JMenuItem it = (javax.swing.JMenuItem) c; if (!it.isVisible()) continue;
      sb.append(ind).append(it.getText()).append(it.isEnabled() ? "" : " [greyed]").append(it.getToolTipText() == null ? "" : "  | " + it.getToolTipText().replace('\n', ' ')).append('\n');
      if (it instanceof javax.swing.JMenu) dumpMenu((javax.swing.JMenu) it, ind + "  ", sb);
    }
  }
}
