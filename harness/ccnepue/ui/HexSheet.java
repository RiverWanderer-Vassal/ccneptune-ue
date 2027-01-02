// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccnepue.engine.Types.Kind;
import ccue.engine.Side;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Sheets of Neptune's hex mixes in each pieces view, for Mark to look at (core OneBlockLayout / LabelLayout / FlatBlocks,
 * 1 Jan 2027): java ccnepue.ui.HexSheet out.png [scenario]. Rows: Labels, One block flat, One block tilted, Blocks flat,
 * Blocks tilted; columns: the mixes below. Run under xvfb only.
 */
public final class HexSheet {
  static final String[] COLS = { "1 block", "2 blocks", "3 blocks", "4 blocks", "Admiral alone", "1 block + admiral", "2 blocks + admiral", "3 blocks + admiral", "4 blocks + admiral" };
  static final int[] BLOCKS = { 1, 2, 3, 4, 0, 1, 2, 3, 4 };
  static final boolean[] ADM = { false, false, false, false, true, true, true, true, true };

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    String out = a[0], code = a.length > 1 ? a[1] : "N01";
    Object[][] rows = {
      { "Labels", ccue.ui.PieceLook.Style.LABELS, false },
      { "One block", ccue.ui.PieceLook.Style.COUNTERS, false },
      { "One block, tilted", ccue.ui.PieceLook.Style.COUNTERS, true },
      { "Blocks", ccue.ui.PieceLook.Style.BLOCKS, false },
      { "Blocks, tilted", ccue.ui.PieceLook.Style.BLOCKS, true },
    };
    int cell = 260, lab = 30, left = 170;
    BufferedImage sheet = new BufferedImage(left + COLS.length * cell, lab + rows.length * (cell + lab), BufferedImage.TYPE_INT_RGB);
    Graphics2D sg = sheet.createGraphics();
    sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    sg.setColor(Color.WHITE); sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
    sg.setColor(Color.BLACK); sg.setFont(new Font("SansSerif", Font.BOLD, 17));
    for (int c = 0; c < COLS.length; c++) { FontMetrics fm = sg.getFontMetrics(); sg.drawString(COLS[c], left + c * cell + (cell - fm.stringWidth(COLS[c])) / 2, 22); }
    for (int r = 0; r < rows.length; r++) {
      final Object[] row = rows[r]; final int rr = r;
      SwingUtilities.invokeAndWait(() -> {
        try {
          ViewOptions.setPieces((ccue.ui.PieceLook.Style) row[1], false);
          ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false);
          ViewOptions.setQuiet(ViewOptions.Opt.TILT, (Boolean) row[2]);
          Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(5));
          Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
          g.start(Collections.<String>emptySet());
          List<Piece> ships = new ArrayList<>(), adms = new ArrayList<>();
          for (Piece q : g.pieces()) (q.isLeader() ? adms : ships).add(q);
          Piece shipA = null, shipB = null, admA = null, admB = null;
          for (Piece q : ships) { if (q.side == Side.BOTTOM && (shipA == null || q.kind == Kind.MS)) shipA = shipA != null && shipA.kind == Kind.MS ? shipA : q; if (q.side == Side.TOP && (shipB == null || q.kind == Kind.HS)) shipB = shipB != null && shipB.kind == Kind.HS ? shipB : q; }
          for (Piece q : adms) { if (q.side == Side.BOTTOM && admA == null) admA = q; if (q.side == Side.TOP && admB == null) admB = q; }
          SheetPieces.clear(g);
          List<Board.Hex> hs = new ArrayList<>(g.board.allHexes());
          BoardCanvas bc = p.board();
          hs.sort(Comparator.comparingDouble((Board.Hex h) -> bc.centre(h).getY()).thenComparingDouble(h -> bc.centre(h).getX()));
          // the middle row of the board, every other hex
          double midY = bc.centre(hs.get(hs.size() / 2)).getY();
          List<Board.Hex> at = new ArrayList<>();
          for (double dy : new double[] { -BoardCanvas.R * 1.5, BoardCanvas.R * 1.5 }) {   // two rows, one between them, every other hex
            List<Board.Hex> row0 = new ArrayList<>();
            for (Board.Hex h : hs) if (Math.abs(bc.centre(h).getY() - midY - dy) < 1) row0.add(h);
            for (int i = 1; i < row0.size() - 1 && at.size() < COLS.length; i += 2) at.add(row0.get(i));
          }
          for (int c = 0; c < COLS.length && c < at.size(); c++) {
            boolean b = c % 2 == 1;
            if (BLOCKS[c] > 0) SheetPieces.put(g, b ? shipB : shipA, at.get(c), BLOCKS[c]);
            if (ADM[c]) SheetPieces.put(g, b ? admB : admA, at.get(c), 0);
          }
          p.setSize(2400, 1400); Standalone.layout(p); p.refresh(); p.doLayout(); p.validate();
          bc.setSize(2400, 1400);
          BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
          Graphics2D gr = im.createGraphics(); bc.printAll(gr); gr.dispose();
          Graphics2D sg2 = sheet.createGraphics();
          sg2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          sg2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
          sg2.setColor(Color.BLACK); sg2.setFont(new Font("SansSerif", Font.BOLD, 17));
          int y0 = lab + rr * (cell + lab);
          sg2.drawString((String) row[0], 8, y0 + cell / 2);
          for (int c = 0; c < at.size(); c++) {
            Point2D ctr = bc.centre(at.get(c)), sc = bc.toScreen(ctr.getX(), ctr.getY());
            double half = BoardCanvas.R * 1.12 * bc.scaleAt(ctr);
            int x0 = (int) (sc.getX() - half), yy = (int) (sc.getY() - half * 1.05), w = (int) (2 * half);
            sg2.drawImage(im, left + c * cell, y0, left + (c + 1) * cell, y0 + cell, x0, yy, x0 + w, yy + w, null);
          }
          sg2.dispose();
          System.out.println(row[0] + ": tilting=" + bc.tilting() + " scale=" + bc.scale + " hexes=" + at.size());
        } catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    sg.dispose();
    javax.imageio.ImageIO.write(sheet, "png", new File(out));
    System.exit(0);
  }
}
