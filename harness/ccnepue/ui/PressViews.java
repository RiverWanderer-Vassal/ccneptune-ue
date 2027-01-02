// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccnepue.engine.*;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * A press means what is drawn there, on every board (core PressCheck, v0.252.0; Mark, 2 Jan 2027: "a pervasive issue
 * with associated mappings not aligning to the geometry of the tilted board"). On xvfb, with a real GamePanel: every
 * pixel of the battlefield pressed through BoardCanvas.hexAt, against what each hex's pieces cover (found by painting the
 * board again without them). At most 1% wrong on drawn pieces and on open ground, in every view (Labels, One block flat
 * and tilted, Blocks flat and tilted; Neptune has no figure art, so no Figures view), tilted at 28, 45 and 70 degrees, on
 * a standard board (Arginusae's opening) and an Epic board (the same fleets twice over, 25 hexes wide). Neptune has no
 * Grand Battle format. Pictures of the wrong presses go to the folder named by -Dpics, if given.
 *   xvfb-run java -cp build/harness:$V/* ccnepue.ui.PressViews [scenarios dir]
 */
public final class PressViews {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else fails++; System.out.println((ok ? "ok    " : "FAIL  ") + what); }

  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccnepue/scenarios");
    { Path art = Paths.get(System.getProperty("ccnepue.art", "art")); if (Files.isDirectory(art)) Art.setLoader(n -> { try { return Files.newInputStream(art.resolve(n)); } catch (java.io.IOException e) { return null; } }); }
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    String std = new String(Files.readAllBytes(dir.resolve("N01.txt")), java.nio.charset.StandardCharsets.UTF_8);
    String pics = System.getProperty("pics");
    Object[][] boards = { { "standard", std }, { "Epic", epic(std) } };
    Object[][] views = {
      { "Labels", ccue.ui.PieceLook.Style.LABELS, 0.0 }, { "One block", ccue.ui.PieceLook.Style.COUNTERS, 0.0 }, { "Blocks", ccue.ui.PieceLook.Style.BLOCKS, 0.0 },
      { "One block, tilted 28", ccue.ui.PieceLook.Style.COUNTERS, 28.0 }, { "One block, tilted 45", ccue.ui.PieceLook.Style.COUNTERS, 45.0 }, { "One block, tilted 70", ccue.ui.PieceLook.Style.COUNTERS, 70.0 },
      { "Blocks, tilted 28", ccue.ui.PieceLook.Style.BLOCKS, 28.0 }, { "Blocks, tilted 45", ccue.ui.PieceLook.Style.BLOCKS, 45.0 }, { "Blocks, tilted 70", ccue.ui.PieceLook.Style.BLOCKS, 70.0 } };
    for (Object[] bd : boards) {
      Game g = new Game(Scenario.parse((String) bd[1]), new Random(1)); g.start(Collections.emptySet());
      check(g.board.isEpic() == "Epic".equals(bd[0]), bd[0] + " board is " + (g.board.isEpic() ? "an Epic" : "a standard") + " board");
      Standalone c = new Standalone(g); GamePanel[] gp = new GamePanel[1]; JFrame[] fr = new JFrame[1];
      SwingUtilities.invokeAndWait(() -> { c.panel = gp[0] = new GamePanel(c); fr[0] = new JFrame("press check"); fr[0].setContentPane(gp[0]); fr[0].setSize(1440, 900); fr[0].setVisible(true); gp[0].refresh(); });
      BoardCanvas b = gp[0].board();
      try {
        for (Object[] v : views) {
          if (System.getProperty("only") != null && !(bd[0] + " " + v[0]).contains(System.getProperty("only"))) continue;
          double deg = (Double) v[2]; ccue.ui.PieceLook.Style st = (ccue.ui.PieceLook.Style) v[1];
          SwingUtilities.invokeAndWait(() -> { ViewOptions.setPieces(st, false); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.TILT, deg > 0); if (deg > 0) b.tilt.setElevation(deg); b.tiltSetup(); b.layoutView(); });
          for (int i = 0; i < 3; i++) { SwingUtilities.invokeAndWait(() -> { gp[0].refresh(); b.paintImmediately(0, 0, b.getWidth(), b.getHeight()); }); Thread.sleep(i == 0 ? 1500 : 200); }   // the tilted board picture is made on a worker
          String what = bd[0] + " board, " + v[0] + ": ";
          if (deg > 0 && !b.tilting()) { check(false, what + "the view did not tilt"); continue; }
          if (deg > 0 && Math.abs(b.tilt.elevation() - deg) > 0.5) { check(false, what + "the camera is at " + b.tilt.elevation() + " degrees"); continue; }
          ccue.ui.PressCheck.Result[] r = new ccue.ui.PressCheck.Result[1]; BufferedImage[] last = new BufferedImage[1];
          BoardCanvas.pressNoShadows = true;
          try { SwingUtilities.invokeAndWait(() -> r[0] = ccue.ui.PressCheck.measure(new ccue.ui.PressCheck.Board<Board.Hex>() {
            @Override public BufferedImage paint() {
              BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
              java.awt.Graphics2D gg = im.createGraphics(); b.paint(gg); gg.dispose(); last[0] = im; return im;
            }
            @Override public List<Board.Hex> occupied() {
              Game gm = c.game; List<Board.Hex> out = new ArrayList<>();
              for (Board.Hex h : gm.board.allHexes()) if (gm.unitAt(h) != null || gm.leaderAt(h) != null) out.add(h);
              out.sort(Comparator.comparingDouble((Board.Hex h) -> b.toScreen(b.centre(h).getX(), b.centre(h).getY()).getY()).reversed());
              return out;
            }
            @Override public void hide(Board.Hex h, boolean hidden) { if (hidden) b.pressHidden.add(h); else b.pressHidden.remove(h); }
            @Override public Board.Hex ground(int x, int y) { return b.groundHex(x + 0.5, y + 0.5); }
            @Override public Board.Hex press(int x, int y) { return b.hexAt(new Point(x, y)); }
            @Override public boolean shadows() { return false; }   // painted without them (no press reads a shadow): every pixel a hex's ships change is theirs (core v0.255.0)
          })); } finally { BoardCanvas.pressNoShadows = false; }
          check(r[0].ok() && r[0].hexes > 0 && r[0].onPiece > 0, what + r[0]);
          if (pics != null) { Files.createDirectories(Paths.get(pics)); javax.imageio.ImageIO.write(ccue.ui.PressCheck.picture(last[0], r[0]), "png", Paths.get(pics, (bd[0] + "-" + v[0]).replaceAll("[^A-Za-z0-9]+", "-") + ".png").toFile()); }
        }
      } finally { SwingUtilities.invokeAndWait(fr[0]::dispose); }
    }
    System.out.println(fails == 0 ? "PressViews ALL OK (" + oks + " checks)" : "PressViews FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }

  /** The scenario on an Epic board (25 hexes wide): every ship and admiral twice, the second fleet 12 hexes to the right. */
  static String epic(String text) {
    StringBuilder sb = new StringBuilder();
    for (String line : text.split("\n")) {
      if (line.startsWith("board:")) { sb.append("board: 25 11\n"); continue; }
      sb.append(line).append('\n');
      if (line.startsWith("unit:") || line.startsWith("leader:")) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+),(\\d+)").matcher(line);
        if (m.find()) sb.append(line.substring(0, m.start())).append(Integer.parseInt(m.group(1)) + 12).append(',').append(m.group(2)).append(line.substring(m.end())).append('\n');
      }
    }
    return sb.toString();
  }
}
