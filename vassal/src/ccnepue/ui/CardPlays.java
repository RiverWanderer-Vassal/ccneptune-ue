// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.ui.CardLanding;
import ccnepue.engine.Board.Flank;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Card;
import ccnepue.engine.Game;
import ccnepue.ui.ViewOptions.Opt;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * Command cards played, on the battlefield (core v0.122.0 {@code ccue.ui.CardLanding}; core standard "A card played
 * lands where it acts", as CCN UE's CardPlays): a card comes in from its player's edge and lands, large, over the section
 * it orders (the middle for a card that orders several sections or none; Counter Attack moves over the section of the
 * card it copies). Played here solo, against the computer or by this screen's own player online, it is held a moment and
 * flies to the In Play area by itself; the other player's card waits for a click, or a drag onto the card table (a drag
 * elsewhere moves it aside). A new turn sends any card still there on its way. With the Animation option off nothing
 * moves and the card goes straight to the In Play area. Only cards the log names as played are shown: never a hand.
 */
final class CardPlays extends CardLanding<Side, CardPlays.Play> {
  static final class Play extends CardLanding.Play<Side> {
    final Card card; Flank flank;
    Play(BufferedImage im, Side side, Card card) { super(im, side, true); this.card = card; }
  }

  final BoardCanvas bc;
  Game seenGame; int seenLog = -1, seenHist = -1;

  CardPlays(BoardCanvas bc) { this.bc = bc; }

  // ---------------------------------------------------------------- the board's answers
  @Override protected double boardW() { return bc.boardW(); }
  @Override protected double boardH() { return bc.boardH(); }
  @Override protected double hexR() { return BoardCanvas.R; }
  @Override protected boolean down(Side s) { return (s == Side.BOTTOM) != bc.flipped; }
  @Override protected Color sideColor(Side s) { return bc.sideColor(s); }
  @Override protected double placeX(Play p, Set<Long> used) { Game g = bc.g(); return g == null ? bc.boardW() / 2 : sectionX(g, p.side, p.flank); }
  @Override protected int rolls() { Game g = bc.g(); return g == null ? -1 : g.rolls.size(); }
  @Override protected boolean animate() { return ViewOptions.on(Opt.ANIMATION); }
  @Override protected String acknowledgeText() { return I18n.t("ui.cardplay.acknowledge"); }
  @Override protected void repaint() { bc.repaint(); }
  @Override protected void repaintTable() { if (bc.panel != null) bc.panel.table.repaint(); }
  @Override protected boolean hits(Rectangle2D r, Point at) { return bc.hitsUpright(r, at.x, at.y); }
  @Override protected javax.swing.JComponent board() { return bc; }
  @Override protected Point2D toScreen(double x, double y) { return bc.toScreen(x, y); }
  @Override protected double scaleAt(Point2D b) { return bc.scaleAt(b); }
  @Override protected javax.swing.JComponent cornerTarget() { return bc.panel == null ? null : bc.panel.table; }
  /** The In Play place on the card table, in the table's own pixels (it may be drawn smaller in the hand band). */
  @Override protected Rectangle cornerSlot(Play p) {
    if (bc.panel == null) return null;
    GamePanel.CardTable t = bc.panel.table; Rectangle r = t.play;
    return new Rectangle((int) Math.round(r.x * t.k), (int) Math.round(r.y * t.k), (int) Math.round(r.width * t.k), (int) Math.round(r.height * t.k));
  }
  /** At a table of two screens, the card the other player played waits for this player's click. */
  @Override protected boolean theirs(Side s) { return bc.panel != null && !bc.c.isHotSeat() && !bc.c.isObserver() && !bc.c.canAct(s); }
  boolean mineOnline(Side s) { return bc.panel != null && !bc.c.isHotSeat() && bc.c.canAct(s); }
  /** Played from the hand's own window on this screen: straight to the In Play area. */
  boolean ownWindow(Side s) { return bc.panel != null && bc.panel.handWin != null && bc.panel.handWin.isShowing() && bc.c.canAct(s); }

  // ---------------------------------------------------------------- following the log

  /** Called on refresh: the cards named as played in the log lines since the last call. Nothing is shown for lines
   *  already there when a game is opened, stepped through as a log, or jumped (a Back, a long catch-up). */
  void update(Game g, boolean replaying) {
    if (g == null) return;
    List<Msg> lm = g.logMsgs(); int n = lm.size(), h = g.historySize();
    boolean jump = seenLog < 0 || replaying || n < seenLog || h < seenHist || h - seenHist > 3 || g != seenGame && n < seenLog;
    if (jump) { if (n < seenLog || h < seenHist || replaying) { plays.clear(); rects.clear(); } seenGame = g; seenLog = n; seenHist = h; return; }
    boolean anim = animate(); long now = now();
    for (int i = seenLog; i < n; i++) {
      Msg m = lm.get(i); Object[] a = m.args;
      switch (m.key) {
        case "log.turn": sendOffAll(); break;
        case "log.plays":
          if (a.length > 1 && a[0] instanceof Side && a[1] instanceof Card) command((Side) a[0], (Card) a[1], now, anim);
          break;
        case "log.counterBecomes":   // Counter Attack moves over the section of the card it copies
          if (a.length > 0 && a[0] instanceof Card) { Play p = last(Card.COUNTER_ATTACK); if (p != null) { Flank f = sectionOf((Card) a[0]); if (!Objects.equals(p.flank, f)) { moveFrom(p, now, anim); p.flank = f; } } }
          break;
        default:
      }
    }
    seenGame = g; seenLog = n; seenHist = h;
    release(now);
    startTimer();
  }
  void command(Side s, Card c, long now, boolean anim) {
    for (Play p : plays) if (p.offAt == 0 && p.side != s && !p.auto && (!theirs(p.side) || mineOnline(s))) sendOff(p);   // the other side's card has had its turn
    if (ownWindow(s)) return;
    boolean auto = bc.c.isHotSeat() || mineOnline(s);   // solo, against the computer, or this player's own card online: it goes by itself
    if (auto && !anim) return;
    BufferedImage im = CardFaces.image(c); if (im == null) return;
    Play p = new Play(im, s, c);
    p.flank = sectionOf(c);
    p.t0 = anim ? now : now - FLY_MS;
    p.auto = auto;
    plays.add(p);
  }
  Play last(Card c) { for (int i = plays.size() - 1; i >= 0; i--) { Play p = plays.get(i); if (p.card == c && p.offAt == 0) return p; } return null; }
  /** Is card c still on the battlefield (landing, landed, or on its way to the In Play area)? The table leaves it out until then. */
  boolean onBoard(Card c) {
    if (c == null) return false;
    long now = now(); int r = rolls();
    for (Play p : plays) if (p.card == c && !p.done(now, r)) return true;
    return false;
  }
  /** The one section a card orders, or null for several or none. */
  static Flank sectionOf(Card c) {
    if (c == null || !c.section()) return null;
    Flank only = null; int k = 0;
    for (Flank f : Flank.values()) if (c.orders(f) != 0) { only = f; k++; }
    return k == 1 ? only : null;
  }
  /** The x of a section's middle on this screen, as side s names its sections (null: the battlefield's middle). */
  double sectionX(Game g, Side s, Flank f) {
    if (f == null) return bc.boardW() / 2;
    double sum = 0; int n = 0;
    for (Hex h : g.board.allHexes()) { EnumSet<Flank> fl = g.board.flanks(h, s); if (fl.size() == 1 && fl.contains(f)) { sum += bc.centre(h).getX(); n++; } }
    return n == 0 ? bc.boardW() / 2 : sum / n;
  }
}
