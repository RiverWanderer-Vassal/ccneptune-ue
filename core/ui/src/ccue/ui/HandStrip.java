// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Where a hand's cards and its detach button sit, in every hand layout, the same in every game (Mark, 1 Jan 2027: "do
 * make the hand window / panel handling absolutely core for CCUE"; Ancients lost its detach button on 30 Dec 2026 when its
 * own strip code moved the cards and left the button off the strip). From Napoleonics' hand bar. The game draws each card
 * face at the place given here; this class decides the places, sizes, overlap, the button and which card a point is on.
 * <ul>
 * <li>{@link Kind#BAND} (above the battlefield, or below it as a band): the detach button at the strip's top left, the
 * cards after it in one row, overlapping when short of room.</li>
 * <li>{@link Kind#ROW} (a row along the battlefield): the army's heading box at the left with the button in its corner,
 * the cards after it.</li>
 * <li>{@link Kind#WINDOW} (the hand's own window): the cards fitted to the window both ways, as a centred block
 * ({@link CardSizes#winFit}); no button (the window is out).</li>
 * <li>{@link Kind#COLUMN} (down the left): the heading box at the end nearer the army's own edge of the battlefield, the
 * button in its corner, the cards stacked from there, overlapping when short of room; room kept for what else the
 * game puts in the column ({@link Spec#reserved}).</li>
 * </ul>
 * Cards come in groups (a game's Command cards, then its other cards, each commander's together): a wider gap after the
 * first group, a small one between the others, a separator line where the first group ends. Every card and the button
 * stay inside the strip, whatever its size and however many cards ({@link Layout#problems}: a game's rendered check
 * fails on any).
 */
public final class HandStrip {
  private HandStrip() { }

  public enum Kind { BAND, ROW, COLUMN, WINDOW }

  /** The strip's margin at the top and bottom of a row, in pixels. */
  public static final int Y0 = 7;
  /** The heading box's width in a row, and its height in the column. */
  public static final int HEAD_W = 74, HEAD_H = 34;
  /** The hand window's smallest size (HandWin keeps it at least this big). */
  public static final int WIN_MIN_W = 320, WIN_MIN_H = 140;
  /** The gap after the first group of cards, and between the other groups. */
  public static final int GROUP_GAP = 18, SUB_GAP = 8;

  /** What to lay out. */
  public static final class Spec {
    public final Kind kind; public final int w, h;
    /** The art's card width and height (its shape). */
    public int cw0 = 400, ch0 = 560;
    /** Cards in each group, in order (the first group is the Command cards). */
    public List<Integer> groups = new ArrayList<>();
    /** Whether the detach button shows (the player may take this hand out now). */
    public boolean button = true;
    /** A row: whether it shows the heading box (false: the cards from the left margin). */
    public boolean heading = true;
    /** The column: the card width (the column's width sets it), the heading at the bottom (the army's edge is the
     *  bottom of the screen), room kept for the game's other parts (a rack, a second group's own strip), and whether any
     *  card is face up (face-up cards overlap less, to show their titles). */
    public int colCW, reserved; public boolean fromBottom, faceUp;
    /** The column's step between face-down cards at the column's natural card width (scaled with it). */
    public int colStep = 30;
    public Spec(Kind kind, int w, int h) { this.kind = kind; this.w = w; this.h = h; }
    public Spec groups(int... n) { groups.clear(); for (int x : n) groups.add(x); return this; }
    int all() { int a = 0; for (int x : groups) a += x; return a; }
  }

  /** The places. */
  public static final class Layout {
    public final Kind kind; public final int w, h;
    /** Card size, step from one card to the next, and how far an offered card lifts. */
    public int cw, ch, step, lift;
    /** The detach button, or null. */
    public Rectangle button;
    /** The heading box (row, column), or null. */
    public Rectangle heading;
    /** Each card's resting place, in the order drawn (later cards over earlier ones). */
    public final List<Rectangle> cards = new ArrayList<>();
    /** Separator lines (their top point; a line runs the card's height) between the first group and the rest. */
    public final List<Point> separators = new ArrayList<>();
    /** The window's size that would just hold the cards (WINDOW), for fitting the window as it opens; else null. */
    public Dimension need;
    Layout(Kind kind, int w, int h) { this.kind = kind; this.w = w; this.h = h; }

    /** The card under p (the one drawn last wins), as its index in {@link #cards}, or -1. Lifted cards: their own
     *  rectangles as drawn, if the game passes them; else the resting places. */
    public int cardAt(Point p) { return cardAt(p, cards); }
    public static int cardAt(Point p, List<Rectangle> drawn) {
      for (int i = drawn.size() - 1; i >= 0; i--) if (drawn.get(i).contains(p)) return i;
      return -1;
    }
    /** The part of card i not covered by the next one (its title shows there): its width in a row, height in the column. */
    public int visible(int i) {
      if (i >= cards.size() - 1) return kind == Kind.COLUMN ? ch : cw;
      Rectangle a = cards.get(i), b = cards.get(i + 1);
      if (kind == Kind.COLUMN) return Math.min(ch, Math.abs(b.y - a.y));
      return b.y != a.y ? cw : Math.min(cw, b.x - a.x);
    }
    /** What is wrong with these places on a strip of their size: empty when every card (lifted too) and the button are
     *  inside it and the button covers no card. */
    public List<String> problems() {
      List<String> out = new ArrayList<>();
      Rectangle strip = new Rectangle(0, 0, w, h);
      if (button != null && !strip.contains(button)) out.add("button " + button + " off the strip " + w + "x" + h);
      for (int i = 0; i < cards.size(); i++) {
        Rectangle r = cards.get(i), up = new Rectangle(r.x, kind == Kind.COLUMN ? r.y : r.y - lift, r.width + (kind == Kind.COLUMN ? 8 : 0), r.height);
        if (!strip.contains(up)) out.add("card " + i + " " + up + " off the strip " + w + "x" + h);
        if (button != null && button.intersects(r)) out.add("button over card " + i);
      }
      return out;
    }
  }

  /** The places for a strip. */
  public static Layout layout(Spec s) {
    Layout L = new Layout(s.kind, s.w, s.h);
    int all = s.all(), n = s.groups.isEmpty() ? 0 : s.groups.get(0), nt = all - n, others = 0;
    for (int i = 1; i < s.groups.size(); i++) if (s.groups.get(i) > 0) others++;
    int gap = nt > 0 && n > 0 ? GROUP_GAP : 0, extra = gap + (nt > 0 ? SUB_GAP * others : 0);
    switch (s.kind) {
      case COLUMN: column(s, L, all); return L;
      case WINDOW: window(s, L, all, n, gap, extra); return L;
      default: row(s, L, all, n, gap, extra); return L;
    }
  }

  static void row(Spec s, Layout L, int all, int n, int gap, int extra) {
    int sub = SUB_GAP;
    int CH = Math.max(1, s.h - 2 * Y0), CW = CH * s.cw0 / s.ch0, x;
    boolean head = s.kind == Kind.ROW && s.heading && s.w >= 8 + HEAD_W + 10 + 48;   // too narrow for its heading: the row goes as the band does
    if (s.kind == Kind.BAND || (s.kind == Kind.ROW && s.heading && !head)) {
      x = 30;
      if (s.button) L.button = new Rectangle(6, Y0, HandDock.SIZE, HandDock.SIZE);
    } else if (head) {
      L.heading = new Rectangle(8, Y0, HEAD_W, CH);
      if (s.button) L.button = new Rectangle(8 + HEAD_W - 22, Y0 + 4, 18, 18);
      x = 8 + HEAD_W + 10;
    } else x = 8;
    int avail = s.w - x - 8 - extra;
    boolean two = n > 0 && all > n;   // the first group ends with a whole card before the gap: two whole cards in the row
    if (all > 1 && avail - (all - 1) - (two ? CW : 0) < 8 && extra > 0) { gap = 0; extra = 0; avail = s.w - x - 8; }   // a very narrow strip: no gaps
    int whole = two ? 2 : 1, slivers = Math.max(0, all - whole);
    if (all >= 1 && whole * CW + slivers > avail) { CW = Math.max(4, (avail - slivers) / whole); CH = Math.min(CH, CW * s.ch0 / s.cw0); }   // all inside, each at least a sliver
    // side by side while there is room (Napoleonics' rule), then overlapping down to a sliver of 16 px, below that still inside
    int step = all <= 1 ? CW + 6 : Math.max(16, Math.min(CW + 6, (avail - CW) / (all - 1)));
    int used = all <= 1 ? CW : (two ? (all - 2) * step + 2 * CW : (all - 1) * step + CW);
    if (all > 1 && used > avail) step = Math.max(1, slivers == 0 ? 1 : (avail - whole * CW) / slivers);
    L.cw = CW; L.ch = CH; L.step = step; L.lift = 6;
    for (int k = 0; k < n; k++) L.cards.add(new Rectangle(x + k * step, Y0, CW, CH));
    int tx = x + (n == 0 ? 0 : (n - 1) * step + CW + gap);
    if (n > 0 && all > n) L.separators.add(new Point(tx - gap / 2, Y0));
    int k = 0;
    for (int gi = 1; gi < s.groups.size(); gi++) {
      int m = s.groups.get(gi); if (m <= 0) continue;
      for (int i = 0; i < m; i++) { L.cards.add(new Rectangle(tx + k * step, Y0, CW, CH)); k++; }
      tx += extra == 0 ? 0 : sub;   // a little space between commanders
    }
  }

  static void window(Spec s, Layout L, int all, int n, int gap, int extra) {
    final int rowExtra = 12, gapY = 8;
    int[] f = CardSizes.winFit(all, s.w - 16, s.h - 14, extra, rowExtra, 6, gapY, s.cw0, s.ch0);
    int CH = f[0], CW = CH * s.cw0 / s.ch0, step = f[3], rows = f[1], cols = Math.max(1, f[2]);
    L.cw = CW; L.ch = CH; L.step = step; L.lift = Math.min(rowExtra, Math.max(6, CH / 12));
    int per = Math.min(cols, all);
    if (per > 1 && (per - 1) * step + CW + extra > s.w - 16) { step = Math.max(1, (s.w - 16 - CW - extra) / (per - 1)); L.step = step; }   // still inside the window
    int blockW = (per - 1) * step + CW + extra, blockH = rows * (CH + rowExtra) + (rows - 1) * gapY;
    int bx = 8 + Math.max(0, (s.w - 16 - blockW) / 2), by = 7 + Math.max(0, (s.h - 14 - blockH) / 2) + rowExtra;
    L.need = new Dimension(blockW + 16, blockH + 14 + rowExtra);
    List<Boolean> groupStart = new ArrayList<>(Collections.nCopies(n, false));
    for (int gi = 1; gi < s.groups.size(); gi++) for (int i = 0; i < s.groups.get(gi); i++) groupStart.add(i == 0);
    int row = -1, cx = bx;
    for (int i = 0; i < all; i++) {
      int col = i % cols; if (col == 0) { row++; cx = bx; }
      else { cx += step; if (i == n && n > 0) { cx += gap; L.separators.add(new Point(cx - (gap + step - CW) / 2, by + row * (CH + rowExtra + gapY))); } else if (i > n && groupStart.get(i)) cx += SUB_GAP; }
      L.cards.add(new Rectangle(cx, by + row * (CH + rowExtra + gapY), CW, CH));
    }
  }

  static void column(Spec s, Layout L, int all) {
    int W = s.w, H = s.h, CW = s.colCW > 0 ? s.colCW : Math.max(1, W - 16), CH = CW * s.ch0 / s.cw0;
    int headY = s.fromBottom ? H - 6 - HEAD_H : 6;
    L.heading = new Rectangle(4, headY, W - 8, HEAD_H);
    if (s.button) L.button = new Rectangle(W - 21, headY + 3, 14, 14);
    int x = (W - CW) / 2, y = 6 + HEAD_H + 8;
    int avail = H - y - s.reserved - 6;
    int n = s.groups.isEmpty() ? 0 : s.groups.get(0);
    int natural = s.faceUp ? CH + 6 : s.colStep;
    int step = n <= 1 ? CH : Math.min(natural, (avail - CH) / (n - 1));
    if (n > 1) step = step < 18 ? Math.max(2, step) : step;
    L.cw = CW; L.ch = CH; L.step = step; L.lift = 0;
    for (int q = 0; q < n; q++) L.cards.add(new Rectangle(x, s.fromBottom ? H - 42 - CH - q * step : y + q * step, CW, CH));
    if (s.fromBottom) Collections.reverse(L.cards);   // drawn from the far end back, so a nearer card covers only the next one's bottom
  }

  /** Paints the strip's detach button where the layout put it (nothing when none). */
  public static void paintButton(Graphics2D g, Layout L) { if (L != null && L.button != null) HandDock.paintButton(g, L.button); }
}
