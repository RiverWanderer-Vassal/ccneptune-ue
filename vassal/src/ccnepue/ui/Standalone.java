// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;

import ccnepue.engine.*;
import ccnepue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Stand-alone hot-seat window for trying the rules outside VASSAL (scenarios and i18n from the class path).
 *   java -Dccnepue.art=&lt;art dir&gt; -cp &lt;classes&gt; ccnepue.ui.Standalone [code]
 * With "--shots &lt;dir&gt; &lt;code&gt; &lt;seed&gt;" it plays a random game headlessly and writes screenshots.
 */
public final class Standalone implements Controller {
  Game game; GamePanel panel;

  Standalone(Game g) { game = g; }
  @Override public Game game() { return game; }
  @Override public boolean canAct(Side s) { return true; }
  /** Testing team play: -Dccnepue.seat=TOP:L plays only that position (the other side's seats are not held here). */
  static String seatProp() { return System.getProperty("ccnepue.seat", ""); }
  /** Click-play team mode: the side and position the clicks are made from (null: every seat). */
  static Side teamSide; static char teamPos;
  @Override public String seats(Side s) {
    if (teamSide != null && game != null) return s == teamSide ? Seats.effective(Seats.players(game), teamPos, "") : "";
    String p = seatProp(); if (p.isEmpty() || game == null) return Seats.ALL;
    String[] f = p.split(":");
    return f[0].equals(s.name()) ? Seats.effective(Seats.players(game), f[1].charAt(0), "") : "";
  }
  @Override public char position(Side s) {
    if (teamSide != null) return s == teamSide ? teamPos : 0;
    String p = seatProp(); if (p.isEmpty()) return 'O';
    String[] f = p.split(":"); return f[0].equals(s.name()) ? f[1].charAt(0) : 0;
  }
  @Override public Side viewSide() { Decision d = game.decision(); return d != null && d.side != null ? d.side : game.active(); }
  @Override public void act(Action a) { game.apply(a); }
  @Override public void requestUndo() {
    List<String> h = game.encodedHistory(); if (h.size() <= 1 || game.lastStepRevealed()) return;
    game = Game.replay(game.scenario, h.subList(0, h.size() - 1)).liveDice(); panel.logShown = Integer.MAX_VALUE; panel.refresh();
  }
  @Override public void requestOverride(Action a) { game.apply(a); }
  /** Start options (tests and the stand-alone window): -Dccnepue.opts=SOLO:CDG,FS_FOG */
  static java.util.Set<String> startOptions() { String o = System.getProperty("ccnepue.opts", ""); return o.isEmpty() ? java.util.Collections.emptySet() : new java.util.TreeSet<>(java.util.Arrays.asList(o.split(","))); }
  @Override public void startGame() { if (game.historySize() == 0) game.start(startOptions()); }
  @Override public boolean tourWanted() { return false; }

  static void setArt(String dir) { Art.setLoader(n -> { try { return new FileInputStream(new File(dir, n)); } catch (IOException e) { return null; } }); }

  public static void main(String[] args) throws Exception {
    setArt(System.getProperty("ccnepue.art", "art"));
    if (args.length > 0 && args[0].equals("--shots")) {   // on the event thread (Swing text layout), then exit
      Exception[] err = new Exception[1];
      SwingUtilities.invokeAndWait(() -> { try { shots(args[1], args[2], Long.parseLong(args[3])); } catch (Exception e) { err[0] = e; } });
      if (err[0] != null) err[0].printStackTrace();
      System.exit(err[0] == null ? 0 : 1);
    }
    Game g = new Game(Scenario.parse(Scenarios.text(args.length > 0 ? args[0] : "001")));
    Standalone s = new Standalone(g);
    SwingUtilities.invokeLater(() -> {
      JFrame f = new JFrame("CCNep UE — " + g.scenario.name);
      s.panel = new GamePanel(s); f.add(s.panel); s.panel.refresh();
      f.setSize(1440, 810); f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); f.setVisible(true);
    });
  }

  /** Headless: render the panel at a few points of a random game. */
  static void shots(String dir, String code, long seed) throws Exception {
    new File(dir).mkdirs();
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);   // still pictures
    Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
    Standalone s = new Standalone(g);
    s.panel = new GamePanel(s);
    snap(s, dir + "/sa_0_setout.png");
    g.start(startOptions());
    snap(s, dir + "/sa_1_start.png");
    Random r = new Random(seed); RandomPlayer rp = new RandomPlayer(r);
    int shot = 1;
    for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER && shot < 7; step++) {
      Decision d = g.decision();
      boolean interesting = (d.kind == Decision.Kind.COMBAT && g.rolls.size() > g.turnRollStart && step > 30) || d.kind == Decision.Kind.RESPOND
        || d.kind == Decision.Kind.RETREAT || d.kind == Decision.Kind.IGNORE_FLAGS || (d.kind == Decision.Kind.MOVE && step > 20 && r.nextInt(30) == 0);
      if (interesting && r.nextInt(3) == 0) {
        if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
        snap(s, dir + "/sa_" + (++shot) + "_" + d.kind + ".png");
        s.panel.board.selected = null;
      }
      g.apply(rp.choose(g));
      s.panel.refresh();
    }
  }
  static void snap(Standalone s, String file) throws Exception {
    GamePanel p = s.panel;
    int w = Integer.getInteger("ccnepue.w", 1440), h = Integer.getInteger("ccnepue.h", 810);
    p.setSize(w, h); layout(p); p.refresh(); layout(p);
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
    ImageIO.write(im, "png", new File(file));
  }
  static void layout(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layout((Container) k); }
}
