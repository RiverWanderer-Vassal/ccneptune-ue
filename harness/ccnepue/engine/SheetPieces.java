// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

/** Harness only: lays pieces out by hand for the hex sheets (ccnepue.ui.HexSheet). */
public final class SheetPieces {
  private SheetPieces() {}
  /** Takes every piece off the battlefield. */
  public static void clear(Game g) { for (Piece p : g.pieces) p.hex = null; }
  /** A copy of proto on the battlefield at h with n blocks. */
  public static Piece put(Game g, Piece proto, Board.Hex h, int n) {
    Piece c = proto.copy(); c.hex = h; c.gone = false; if (!c.isLeader()) { c.blocks = n; c.startBlocks = Math.max(n, c.startBlocks); }
    c.ordered = false; c.battled = false; c.moved = 0;
    g.pieces.add(c); return c;
  }
}
