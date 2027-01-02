// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;

/**
 * Where a press lands, against what is drawn there (core standard "A press means what is drawn there, on every board";
 * Mark, 2 Jan 2027, "a pervasive issue with associated mappings not aligning to the geometry of the tilted board", and his
 * choice "Quick fixes, then core view"). Made from the tilted-board review's tool: what a hex's pieces cover is found from
 * the picture itself, by painting the board again with that hex's pieces taken away; the pixels that change (other than by
 * a shadow lifting) are that hex's pieces. Every pixel is then pressed through the game's own press answer: on a drawn
 * piece it must give that piece's hex, on open ground the hex of the ground there. Each game runs it in every view, flat
 * and tilted at 28, 45 and 70 degrees, on a standard, an Epic and a Grand Battle board; above {@link #LIMIT} wrong in
 * either class, the build fails.
 * @param <H> the game's hex
 */
public final class PressCheck<H> {
  /** The most a view may get wrong, in either class: 1%. */
  public static final double LIMIT = 0.01;

  /** The game's board, as the check needs it. */
  public interface Board<H> {
    /** The board painted as the player sees it (the same size each time). */
    BufferedImage paint();
    /** The hexes with pieces on them, nearest the player first (as drawn last). */
    List<H> occupied();
    /** Take this hex's pieces away for the next paint, or put them back. */
    void hide(H hex, boolean hidden);
    /** The hex of the ground at this pixel (the board's own mapping, pieces ignored), or null off the board. */
    H ground(int x, int y);
    /** False when this view draws no shadows under its pieces: every changed pixel is then a piece, and a dark side face
     *  on a ground of much the same hue is not mistaken for a shadow (Neptune's brown ships on a sand sea, 2 Jan 2027). */
    default boolean shadows() { return true; }
    /** What the game's press answer gives for this pixel (its hexAt, pieces and all), or null. */
    H press(int x, int y);
  }

  /** What was measured. */
  public static final class Result {
    public long onPiece, onPieceWrong, open, openWrong;
    public int hexes;
    /** The pixels pressed wrongly, for a picture: 1 on a piece, 2 on open ground (row by row), or null. */
    public byte[] wrong;
    public int width, height;
    public double pieceShare() { return onPiece == 0 ? 0 : (double) onPieceWrong / onPiece; }
    public double openShare() { return open == 0 ? 0 : (double) openWrong / open; }
    public boolean ok() { return pieceShare() <= LIMIT && openShare() <= LIMIT; }
    @Override public String toString() {
      return String.format(java.util.Locale.ROOT, "on a drawn piece: %d px, %.1f%% go to another hex | open ground: %d px, %.1f%% go to another hex | hexes with pieces %d",
        onPiece, 100 * pieceShare(), open, 100 * openShare(), hexes);
    }
  }

  private PressCheck() { }

  /** Measure one view. */
  public static <H> Result measure(Board<H> b) {
    BufferedImage base = b.paint(); int w = base.getWidth(), h = base.getHeight();
    int[] px0 = base.getRGB(0, 0, w, h, null, 0, w);
    List<H> occ = b.occupied();
    int[] owner = new int[w * h]; java.util.Arrays.fill(owner, -1); boolean sh = b.shadows();
    for (int k = 0; k < occ.size(); k++) {
      H hx = occ.get(k);
      b.hide(hx, true);
      BufferedImage wo; try { wo = b.paint(); } finally { b.hide(hx, false); }
      int[] px1 = wo.getRGB(0, 0, w, h, null, 0, w);
      for (int i = 0; i < w * h; i++) if (owner[i] < 0 && (sh ? piece(px0[i], px1[i]) : changed(px0[i], px1[i]))) owner[i] = k;
    }
    b.paint();   // the whole board once more: the game's press answer reads what the last paint drew
    Result r = new Result(); r.hexes = occ.size(); r.width = w; r.height = h; r.wrong = new byte[w * h];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int i = y * w + x; boolean on = owner[i] >= 0;
      H truth = on ? occ.get(owner[i]) : b.ground(x, y);
      if (truth == null) continue;
      H got = b.press(x, y);
      if (on) r.onPiece++; else r.open++;
      if (Objects.equals(truth, got)) continue;
      if (on) r.onPieceWrong++; else r.openWrong++;
      r.wrong[i] = (byte) (on ? 1 : 2);
    }
    return r;
  }

  /** The pixel changed when the hex's pieces went, by more than a shadow lifting: it is part of those pieces. */
  /** A pixel that a hex's pieces change by more than rounding (no shadow allowance). */
  static boolean changed(int with, int without) {
    if (with == without) return false;
    int r1 = (with >> 16) & 255, g1 = (with >> 8) & 255, b1 = with & 255, r0 = (without >> 16) & 255, g0 = (without >> 8) & 255, b0 = without & 255;
    return Math.abs(r1 - r0) + Math.abs(g1 - g0) + Math.abs(b1 - b0) >= 36;
  }
  static boolean piece(int with, int without) {
    if (with == without) return false;
    int r1 = (with >> 16) & 255, g1 = (with >> 8) & 255, b1 = with & 255, r0 = (without >> 16) & 255, g0 = (without >> 8) & 255, b0 = without & 255;
    if (Math.abs(r1 - r0) + Math.abs(g1 - g0) + Math.abs(b1 - b0) < 36) return false;
    if (r1 <= r0 && g1 <= g0 && b1 <= b0) {   // only darker, every channel by much the same share: a shadow on the ground
      double qr = (r1 + 4.0) / (r0 + 4.0), qg = (g1 + 4.0) / (g0 + 4.0), qb = (b1 + 4.0) / (b0 + 4.0);
      if (Math.max(qr, Math.max(qg, qb)) - Math.min(qr, Math.min(qg, qb)) < 0.12) return false;
    }
    return true;
  }

  /** A picture of the result: the board, presses on a piece that go wrong in orange, on open ground in purple. */
  public static BufferedImage picture(BufferedImage board, Result r) {
    BufferedImage ov = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_RGB);
    ov.getGraphics().drawImage(board, 0, 0, null);
    for (int i = 0; i < r.wrong.length; i++) {
      if (r.wrong[i] == 0) continue;
      int x = i % r.width, y = i / r.width, rgb = ov.getRGB(x, y), rr = (rgb >> 16) & 255, gg = (rgb >> 8) & 255, bb = rgb & 255;
      if (r.wrong[i] == 1) { rr = (rr + 510) / 3; gg = (gg + 280) / 3; bb = bb / 3; } else { rr = (rr + 510) / 3; gg = gg / 3; bb = (bb + 400) / 3; }
      ov.setRGB(x, y, (rr << 16) | (gg << 8) | bb);
    }
    return ov;
  }

  /**
   * The one press answer every game uses (core PieceHit first, then the ground): the hex of the topmost piece drawn at the
   * point, else the ground's hex there. Presses, hover, tooltips and the tour all read it.
   */
  public static <H> H hexAt(PieceHit hits, java.util.function.IntFunction<H> hexOfPiece, java.util.function.BiFunction<Double, Double, H> ground, double x, double y) {
    int id = hits == null || hits.isEmpty() ? -1 : hits.at(x, y);
    H h = id < 0 ? null : hexOfPiece.apply(id);
    return h != null ? h : ground.apply(x, y);
  }
}
