// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

/**
 * A turn as players name it: each side counts its own turns, and each side's first is its opening turn ("the Macedonian
 * opening turn", "Persian turn 3"), as the scenario books count them ("On turn 2 play one card..."); Mark, 26 Nov 2026:
 * "rationalising the turns to e.g. Macedonian turn 2 / Persian turn 2 ... Don't bother for the first turn - it's
 * obviously opening turns there". For films, reports and the readable log; the game and the log's own references keep
 * their running count. Passed as a message argument: it reads as its label. Possibly core (core standards "Turns are
 * named per side").
 */
public final class TurnRef {
  final String side; final int n;
  public TurnRef(String side, int n) { this.side = side; this.n = n; }
  /** A running turn (1, 2, 3...) of a game whose sides alternate, the side to move in it known. */
  public static TurnRef of(String side, int running) { return new TurnRef(side, (running + 1) / 2); }
  /** Two turns in a row named together, concisely and never like a score line (Mark, 26 Nov 2026): both sides' turns
   *  of one number are "turn 2" (the first two, "the opening turns"); a side's turn and the other's next one are "Persian
   *  turn 2 and the Macedonian response". */
  public static Object pair(Object a, Object b) {
    if (!(a instanceof TurnRef) || !(b instanceof TurnRef)) return a + " / " + b;
    TurnRef x = (TurnRef) a, y = (TurnRef) b;
    if (x.n == y.n) return x.n <= 1 ? I18n.t("ui.turn.bothOpening") : I18n.t("ui.turn.both", x.n);
    return I18n.t("ui.turn.response", x, y.side);
  }
  @Override public String toString() { return n <= 1 ? I18n.t("ui.turn.opening", side) : I18n.t("ui.turn.side", side, n); }
}
