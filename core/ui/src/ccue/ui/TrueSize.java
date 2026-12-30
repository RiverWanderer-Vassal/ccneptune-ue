// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

/**
 * Pieces at true size, as Napoleonics draws them (core standard "Pieces at true size", Mark 29 Nov and 2 Dec 2026; made a
 * core part on Mark's word of 30 Dec 2026: "Whatever CCN is doing for card - and piece scaling generally - should be
 * core and taken up by all ccue modules"). Every block is its printed size against the hex it stands in, the same in
 * every unit: more blocks make a deeper formation, never smaller blocks. Only the tilted view's perspective changes a
 * size. A game gives its hex radius in board units and the printed hex's width across the flats in millimetres; this
 * gives board units a millimetre, and the scale that draws a picture of a block at its printed width.
 */
public final class TrueSize {
  private TrueSize() {}
  /** A GMT Commands & Colors board's hex, across the flats (Napoleonics' 54 mm). */
  public static final double GMT_HEX_MM = 54;
  /** Board units a millimetre for a hex of radius hexR (board units, centre to corner) printed hexMm across the flats. */
  public static double unitsPerMm(double hexR, double hexMm) { return 2 * hexR * Math.cos(Math.PI / 6) / hexMm; }
  /** The scale that draws a picture whose block face is facePx wide at mm millimetres (null or 0 wide: fallback). */
  public static double scale(double mm, double facePx, double unitsPerMm, double fallback) { return facePx <= 0 ? fallback : mm * unitsPerMm / facePx; }
  /** A block mm wide in board units. */
  public static double units(double mm, double unitsPerMm) { return mm * unitsPerMm; }
}
