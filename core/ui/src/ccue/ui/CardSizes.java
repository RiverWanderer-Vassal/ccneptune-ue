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
 * <li><b>Landed</b> (a card played, over the section it orders): {@link #landedH(double, double)}, 3.6 hex radii tall
 *     (a third larger than before 15 Nov 2026), at most 48% of the board's height.</li>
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
  /** A landed card's height in hex radii, and its most as a share of the board's height. */
  public static final double LANDED_R = 3.6, LANDED_MAX_SHARE = 0.48;

  /** The In Play card's height for card art cw x ch (Napoleonics 62 x 87 gives 157). */
  public static int inPlayH(int cw, int ch) { return (int) Math.round(IN_PLAY_W * (double) ch / cw); }
  /** A card played, landed on the battlefield: its height in board units. */
  public static double landedH(double hexR, double boardH) { return Math.min(hexR * LANDED_R, boardH * LANDED_MAX_SHARE); }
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
}
