// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

/**
 * Card sizes on screen, as Napoleonics has them (Mark, 30 Dec 2026, with Ancients beside Napoleonics: "played card size
 * is too small in CCA. Please check against the card scaling in CCN. Whatever CCN is doing for card - and piece scaling
 * generally - should be core and taken up by all ccue modules"). Every UE game sizes its cards with these, so a card is
 * the same size in every game on the same screen:
 * <ul>
 * <li><b>In Play</b> (the card table beside the battlefield): {@link #IN_PLAY_W} x {@link #inPlayH(int, int)} screen
 *     pixels, in every hand layout. Never drawn smaller to fit a band: the card table stays at the top of the side
 *     column, as Napoleonics keeps it.</li>
 * <li><b>Landed</b> (a card played, over the section it orders): {@link #landedH(double, double, double)}, 7.56 hex radii
 *     tall, growing and shrinking with the board, never under {@link #LANDED_MIN_PX} screen pixels, at most 60% of the
 *     board's height. Mark, 31 Dec 2026 ("they are so hard to read on a laptop. Maybe they need to be much larger?"),
 *     picked "about twice today" (3.6 radii x 2.1) from pictures at the MacBook's window, 1283 x 720, where it is about
 *     204 x 284 px and every line of the card reads. A tilted board draws it standing, face-on, undistorted.</li>
 * <li><b>The hand column</b>: it starts at {@link #startHandWidth(int)}, 9% of the window's height (at least one sideways
 *     card, at most the zoomed card), a drag is kept on this computer, and its cards fill its width keeping their shape
 *     ({@link #columnCardW}), up to the zoomed size and no taller than lets a full hand show its titles.</li>
 * </ul>
 */
public final class CardSizes {
  private CardSizes() {}
  /** The In Play card's width on the card table, screen pixels (Napoleonics' {@code CardTable.play}, 112 x 157). */
  public static final int IN_PLAY_W = 112;
  /** The narrowest hand column: one sideways card and a small margin. */
  public static final int COLUMN_MIN_W = 84;
  /** The zoomed card's width: hovering shows a card this wide; a hand card never grows past it. */
  public static final int ZOOM_W = 300;
  /** The hand column's share of the window's height at the start (#155: about 190 px on a 4K screen). */
  public static final double COLUMN_SHARE = 0.09;
  /** A landed card's height in hex radii (3.6 until 31 Dec 2026, then 2.1 times that), and its most as a share of the
   *  board's height (0.48 until 31 Dec 2026: it would have held the larger card down on a laptop). */
  public static final double LANDED_R = 3.6 * 2.1, LANDED_MAX_SHARE = 0.6;
  /** The smallest a landed card is drawn, screen pixels tall: readable on a laptop (the MacBook's 284 px). */
  public static final int LANDED_MIN_PX = 284;

  /** The In Play card's height for card art cw x ch (Napoleonics 62 x 87 gives 157). */
  public static int inPlayH(int cw, int ch) { return (int) Math.round(IN_PLAY_W * (double) ch / cw); }
  /** A card played, landed on the battlefield: its height in board units, the board drawn at 1 board unit per pixel. */
  public static double landedH(double hexR, double boardH) { return landedH(hexR, boardH, 1); }
  /** A card played, landed on the battlefield: its height in board units, the board drawn at {@code scale} screen pixels
   *  per board unit (never under {@link #LANDED_MIN_PX} on screen unless the board's share holds it). */
  public static double landedH(double hexR, double boardH, double scale) {
    double h = hexR * LANDED_R;
    if (scale > 0) h = Math.max(h, LANDED_MIN_PX / scale);
    return Math.min(h, boardH * LANDED_MAX_SHARE);
  }
  /** The hand column's starting width for a window this tall (Napoleonics' {@code startHandWidth}). */
  public static int startHandWidth(int windowH) { return Math.max(COLUMN_MIN_W, Math.min(ZOOM_W + 22, (int) Math.round(windowH * COLUMN_SHARE))); }
  /**
   * A hand card's width in a column columnW x columnH (Napoleonics' {@code HandBar.cw}, role 0): the column's width less
   * its margins, up to the zoomed width, and no taller than lets {@code cardsTall} cards' worth of height (seven cards
   * overlapped to their titles: 2.3; with a second deck's strip under them: 3.4) fit in the column less {@code reserved};
   * never under the art's own small size cw0.
   */
  public static int columnCardW(int columnW, int columnH, int cw0, int ch0, double cardsTall, int reserved) {
    int maxCh = columnH <= 0 ? ZOOM_W * ch0 / cw0 : (int) ((columnH - reserved) / cardsTall);
    return Math.max(cw0, Math.min(Math.min(ZOOM_W, columnW - 22), maxCh * cw0 / ch0));
  }

  /** In a hand's own window, the largest card height shown (Napoleonics' art size; never blown up past it). */
  public static final int WIN_MAX_CH = 560;
  /** In a hand's own window, the smallest card height before cards overlap instead of shrinking further. */
  public static final int WIN_MIN_CH = 60;

  /** {@link #winFit(int, int, int, int, int, int, int, int, int, int, int)} with Napoleonics' limits (560 and 60). */
  public static int[] winFit(int n, int w, int h, int extraW, int rowExtra, int gapX, int gapY, int cw0, int ch0) {
    return winFit(n, w, h, extraW, rowExtra, gapX, gapY, cw0, ch0, WIN_MAX_CH, WIN_MIN_CH);
  }

  /**
   * The hand's cards fitted to the hand's own window, both ways, as the window is resized (Napoleonics' HandBar.winFit;
   * Mark, 31 Dec 2026: "the CCM detached hand does not auto scale like the CCN one does"). n cards in a room w x h;
   * extraW is width taken by separators; each row also takes rowExtra (a raised card's lift) and rows are gapY apart,
   * cards gapX apart. The cards are as large as the room lets them be, up to maxCh high, in the fewest rows that reach
   * the largest size; below minCh they keep that size (no smaller than 24, nor taller than the room) and overlap in as
   * few rows as fit. cw0 x ch0 is the card art's shape. Returns { card height, rows, cards per row, step from one card's
   * left edge to the next }.
   */
  public static int[] winFit(int n, int w, int h, int extraW, int rowExtra, int gapX, int gapY, int cw0, int ch0, int maxCh, int minCh) {
    n = Math.max(1, n);
    int best = -1, bestR = 1;
    for (int r = 1; r <= n; r++) {
      int cols = (n + r - 1) / r;
      int chW = (w - extraW - (cols - 1) * gapX) / cols * ch0 / cw0, chH = (h - r * rowExtra - (r - 1) * gapY) / r;
      int ch = Math.min(chW, chH);
      if (ch >= maxCh) { best = maxCh; bestR = r; break; }   // as large as they go: the fewest rows that allow it
      if (ch > best) { best = ch; bestR = r; }
    }
    if (best >= minCh) return new int[] { best, bestR, (n + bestR - 1) / bestR, best * cw0 / ch0 + gapX };
    int ch = Math.max(24, Math.min(minCh, h - rowExtra));
    int rows = Math.max(1, Math.min(n, (h + gapY) / (ch + rowExtra + gapY))), cols = (n + rows - 1) / rows, cw = ch * cw0 / ch0;
    int step = cols <= 1 ? cw + gapX : Math.max(16, Math.min(cw + gapX, (w - extraW - cw) / (cols - 1)));
    return new int[] { ch, rows, cols, step };
  }
}
