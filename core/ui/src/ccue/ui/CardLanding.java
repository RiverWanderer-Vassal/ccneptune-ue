package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * Cards played, on the battlefield (core standard "A played card lands on the battlefield"; from CCN {@code CardPlays},
 * Mark 9-17 Nov and 17 Dec 2026). Game-neutral: the game says which cards are played and where they land; this class
 * moves, holds, paints and puts them away.
 * <ul>
 * <li>A <b>command card</b> ({@link Play#command}) comes in from its player's edge and lands, large, at the x the game
 *     gives ({@link #placeX}: over the section it orders, or the middle). It waits for its viewer: a click, or a drag onto
 *     the card table ({@link #cornerTarget}), puts it away; a drag elsewhere moves it aside and it stays where dropped.
 *     With {@link Play#auto} it goes by itself once held long enough, the turn's cards in the order they landed
 *     ({@link #release(long)}). Sent off, it flies to its place on the card table ({@link #cornerSlot}) when that table
 *     is in the same window, else off toward its player's edge.</li>
 * <li>A <b>marker card</b> (a card played on a unit: CCN's Tactician cards) comes in the same way, is held a moment, then
 *     shrinks onto the piece ({@link #pieceCentre}) where it stays until its dice are rolled ({@link Play#rollsAt}) or the
 *     turn ends ({@link Play#turnLong}), or goes off again when played on no piece.</li>
 * </ul>
 * Nothing moves with animation off ({@link #animate}): a command card simply stands where it landed until clicked, and
 * marker cards that do not stay are not shown. The timer runs only while something moves.
 *
 * The game extends this class: it creates {@link Play}s (its own subclass may add the card's identity) as the log names
 * cards played, adds them to {@link #plays}, calls {@link #startTimer}, and answers the board hooks. Board coordinates
 * throughout; the game's board paints {@link #paint} after the pieces.
 *
 * @param <S> the game's side type
 * @param <P> the game's play type
 */
public abstract class CardLanding<S, P extends CardLanding.Play<S>> {
  public static final int FLY_MS = 480, HOLD_MS = 1100, SHRINK_MS = 520, OFF_MS = 620, STAGGER_MS = 700, FILM_HOLD_MS = 3200, RACK_IN_MS = 700, DRAG_PX = 6;
  /** Headless renders and checks: the time painted at (0: the clock). */
  public static long clock;
  /** The clock the cards move by: core {@code ccue.show.Clock} (a film's frame time while it renders); a game with a
   *  clock of its own sets it. */
  public static volatile java.util.function.LongSupplier time = ccue.show.Clock::now;
  /** The time now (the test clock when set). */
  public static long now() { return clock > 0 ? clock : time.getAsLong(); }

  /** One card on its way, landed, or leaving. A game may extend it with the card's identity. */
  public static class Play<S> {
    public final BufferedImage im; public final S side; public final boolean command;
    /** What is drawn (a picture laid over the card, as CCN's Counter-attack with the card it became); im by default. */
    public BufferedImage shown;
    /** The piece a marker card shrinks onto (-1: none), and whether it does. */
    public int pieceId = -1; public boolean shrink;
    /** Where it comes from (null: its player's edge), when it set off, and when it was sent off (0: not yet). */
    public Point2D from; public long t0, offAt;
    /** It goes off by itself, without a click (solo with auto discard, this player's own card online, a film); and when
     *  (0: not yet known, the turn's cards are still being played). */
    public boolean auto; public long autoOffAt;
    /** A marker card set on a unit on this screen: its option while it waits on the unit (null: none). */
    public String localOpt;
    /** The number of rolls when it was played on a unit in combat: it stays on the unit until the next roll (-1: not so). */
    public int rollsAt = -1;
    /** Played on a piece outside combat: it stays on the piece until the turn ends. */
    public boolean turnLong;
    /** Its dice were rolled in the same step as it was played: it goes once it has landed. */
    public boolean rolled;
    /** How long it is held in view once landed. */
    public long hold = HOLD_MS;
    /** The other player's marker card: it waits in view until this player clicks it. */
    public boolean ack;
    /** Where its viewer dragged it to (its centre; null: where it landed). It stays there. */
    public Point2D placed;
    /** Where it stood once landed, and whether it goes from there to its place on the card table. */
    public Rectangle2D landed; public boolean toCorner;
    /** Taken from a rack (CCN Epic's Courier Rack), not played from the hand: a film plays it out of the rack. */
    public boolean rack;
    /** One of the first cards this player ever sees: its put-away hint shows without a hover ({@link #FIRST_CARDS}). */
    public boolean firstHint; boolean hintCounted;
    public Play(BufferedImage im, S side, boolean command) { this.im = im; this.shown = im; this.side = side; this.command = command; }
    /** Gone (rolls: the game's roll count now, or -1 when not known). */
    public boolean done(long now, int rolls) {
      if (offAt > 0) return now - offAt > OFF_MS;
      if (command) return false;
      if (ack) return false;
      if (turnLong) return false;
      if (rollsAt >= 0) return (rolled || rolls >= 0 && rolls != rollsAt) && now > t0 + FLY_MS + hold + SHRINK_MS;
      if (localOpt != null) return false;
      return now > t0 + FLY_MS + hold + (shrink ? SHRINK_MS : OFF_MS);
    }
    public boolean done(long now) { return done(now, -1); }
    /** Moving now (the timer is needed). */
    public boolean moving(long now) { return offAt > 0 || autoOffAt > 0 || now < t0 + FLY_MS || (!command && !ack && (kept() ? now < t0 + FLY_MS + hold + SHRINK_MS : true)); }
    /** It stays on its unit once it has shrunk there. */
    public boolean kept() { return localOpt != null || rollsAt >= 0 || turnLong; }
  }

  public final List<P> plays = new ArrayList<>();
  public final javax.swing.Timer timer;
  /** An initiative roll is on show until then (auto cards wait for it). */
  public long rollShownUntil;
  /** The cards' rectangles as last painted, for clicks. */
  public final Map<P, Rectangle2D> rects = new IdentityHashMap<>();
  /** A film draws each command card's way in itself: this draws it only once landed and lists it in {@link #arriving}. */
  public boolean filmIn;
  /** The cards on their way in, as last painted (filmIn): {play, where it lands, progress (under 0: not yet set off)}. */
  public final List<Object[]> arriving = new ArrayList<>();

  /**
   * The put-away hint ("Click or drag to the In Play area…") under a card waiting for a click (Mark, 31 Dec 2026: "I'm
   * considering that there hints should only show in mouseover", then "build this way, not forgetting card zoom - in
   * that case the hint goes below the ZOOMed card"): {@link Hint#HOVER} (default) shows it while the pointer rests on the
   * card, and for the first {@link #FIRST_CARDS} cards this player ever sees; {@link Hint#ALWAYS}; {@link Hint#OFF}. The
   * game's own {@link #hints()} (its old on/off tick) still turns it off.
   */
  public enum Hint { HOVER, ALWAYS, OFF }
  public static final String[] HINT_MODES = { "HOVER", "ALWAYS", "OFF" };
  public static volatile Hint hint = Hint.HOVER;
  public static Hint parseHint(String v) { if (v != null) for (Hint h : Hint.values()) if (h.name().equalsIgnoreCase(v.trim())) return h; return Hint.HOVER; }
  /** The preference the game keeps the choice in, and the count of cards seen with their hint. */
  public static final String HINT_PREF = "CARD_HINT_MODE", HINT_SEEN_PREF = "CARD_HINT_SEEN";
  /** How many of a player's first cards show their hint without a hover. */
  public static final int FIRST_CARDS = 3;
  /** The count of cards seen with their hint so far, kept by the game across sessions (in memory by default). */
  private static int seenHere;
  public static java.util.function.IntSupplier hintSeen = () -> seenHere;
  public static java.util.function.IntConsumer hintSeenSet = n -> seenHere = n;
  /** The old on/off tick, carried over once: off becomes Off, on becomes On hover. */
  public static Hint fromOldTick(Boolean on) { return Boolean.FALSE.equals(on) ? Hint.OFF : Hint.HOVER; }
  /** The setting's words in English (keys {@code ui.cardHint.*}); games copy them into every language. */
  public static final Map<String, String> HINT_EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.cardHint.label", "Played card: how to put it away");
    m.put("ui.cardHint.HOVER", "On hover");
    m.put("ui.cardHint.ALWAYS", "Always");
    m.put("ui.cardHint.OFF", "Off");
    m.put("ui.cardHint.tip", "The note under a played card saying how to put it away. On hover shows it when you point at the card, and for your first few cards.");
    HINT_EN = Collections.unmodifiableMap(m);
  }
  /** Where the pointer is on the battlefield component, or null (off it). */
  Point pointer;
  /** The game passes every pointer move over the battlefield (null when it leaves): the hint and the enlarged card follow. */
  public void pointer(Point at) {
    P before = hovered(); pointer = at; P now = hovered();
    if (before != now) repaint();
  }
  /** The card the pointer rests on, as last painted, or null. */
  public P hovered() {
    if (pointer == null) return null;
    P hit = null; for (P p : plays) { Rectangle2D r = rects.get(p); if (r != null && p.offAt == 0 && hits(r, pointer)) hit = p; }
    return hit;
  }
  /** Is this card's hint shown now? */
  boolean hintNow(P p) {
    if (!hints()) return false;
    switch (hint) {
      case OFF: return false;
      case ALWAYS: return true;
      default:
        if (!p.hintCounted && !film()) { p.hintCounted = true; int n = hintSeen.getAsInt(); if (n < FIRST_CARDS) { p.firstHint = true; hintSeenSet.accept(n + 1); } }
        return p.firstHint || p == hovered();
    }
  }

  protected CardLanding() { timer = new javax.swing.Timer(25, e -> tick()); }

  // ---------------------------------------------------------------- what the game answers

  /** The battlefield's size and a hex's radius (board coordinates). */
  protected abstract double boardW();
  protected abstract double boardH();
  protected abstract double hexR();
  /** Is this side's edge at the bottom of this screen? */
  protected abstract boolean down(S side);
  /** The side's colour for a card's edge. */
  protected abstract Color sideColor(S side);
  /** Where a landed command card stands across the battlefield (its centre's x); {@code used}: places taken so far. */
  protected abstract double placeX(P p, Set<Long> used);
  /** The centre of the piece a marker card is on, or null when it is gone. */
  protected Point2D pieceCentre(P p) { return null; }
  /** The game's roll count now (marker cards stay until it changes), or -1. */
  protected int rolls() { return -1; }
  /** Animation on? */
  protected abstract boolean animate();
  /** Show "how to put it away" under a waiting card? */
  protected boolean hints() { return true; }
  /** The caption under a waiting card ("Click, or drag to the card table"), in the game's words. */
  protected abstract String acknowledgeText();
  /** A film is rendering (it holds the turn's cards longer). */
  protected boolean film() { return false; }
  /** Repaint the battlefield. */
  protected abstract void repaint();
  /** Repaint the card table (a card arrived there, or one is dragged over it). */
  protected void repaintTable() { }
  /** A tilted board draws each card standing up at its centre; by default a plain copy of g. */
  protected Graphics2D anchored(Graphics2D g, double cx, double cy) { return (Graphics2D) g.create(); }
  /** Is the screen point (on the board component) over this card as drawn? */
  protected boolean hits(Rectangle2D r, Point at) { return r != null && r.contains(at); }
  /** At a table of two screens, the other player's card: it waits for this player's click while the turn lasts (a turn's end sends it off: {@link #sendOffAll}). */
  protected boolean theirs(S side) { return false; }
  /** The battlefield component (for the flights to the card table); null: no flights. */
  protected javax.swing.JComponent board() { return null; }
  /** A board point on the board component (tilt aware), and the scale there. */
  protected Point2D toScreen(double x, double y) { return new Point2D.Double(x, y); }
  protected double scaleAt(Point2D b) { return 1; }
  /** The card table beside the battlefield (the drop place, the corner the cards fly to), or null. */
  protected javax.swing.JComponent cornerTarget() { return null; }
  /** A command card's place on the card table (in its coordinates), or null. */
  protected Rectangle cornerSlot(P p) { return null; }
  /** A card played on the battlefield, at its size there: core {@link CardSizes#landedH(double, double, double)} at the
   *  board's scale on screen (its middle's, tilted), so it is never drawn too small to read. */
  protected double cardH() { return CardSizes.landedH(hexR(), boardH(), scaleAt(new Point2D.Double(boardW() / 2, boardH() / 2))); }
  /** How long a command card stays landed before it goes by itself. */
  protected long holdMs() { return film() ? FILM_HOLD_MS : HOLD_MS; }

  // ---------------------------------------------------------------- time

  public void tick() {
    long now = now();
    for (P p : plays) if (p.autoOffAt > 0 && p.offAt == 0 && now >= p.autoOffAt) sendOff(p);
    int rolls = rolls();
    boolean gone = plays.removeIf(p -> p.done(now, rolls));
    boolean any = false; for (P p : plays) if (p.moving(now)) any = true;
    if (!any) timer.stop();
    repaint();
    if (gone) repaintTable();
    if (overlay != null) overlay.repaint();
  }
  public void startTimer() { if (animate() && !timer.isRunning()) timer.start(); }

  /** Send a card off: to the card table when it can fly there, else toward its player's edge. */
  public void sendOff(P p) {
    if (p.offAt > 0) return;
    if (animate()) { p.toCorner = p.command && p.landed != null && cornerReady(); p.offAt = now(); startTimer(); }
    else p.offAt = now() - OFF_MS - 1;
    repaintTable();
  }
  /**
   * The turn has ended: every card played goes from every screen (Mark, 31 Dec 2026: "played cards should clear from all
   * player screens at a turn end"; this replaces 16 Nov 2026, when the other player's card waited for its viewer's click
   * through a new turn). Command cards waiting for a click, the other player's included, and auto cards still held go
   * off; cards on units, seen or not, go with their turn. A computer seat waits before it ends its turn while its card is
   * still shown ({@link #showing}, {@code ccue.seat.ComputerSeat.Host#cardShown}), so the card is not snatched away.
   */
  public void sendOffAll() {
    for (P p : plays) if (p.command) sendOff(p);
    plays.removeIf(p -> !p.command && p.localOpt == null);   // a card this player has set on a unit and not yet played stays
    if (!animate()) { long n = now(); plays.removeIf(p -> p.done(n)); }
  }
  /** Is a command card of a side matching {@code side} still on show here (landed or on its way in, not yet sent off)? */
  public boolean showing(java.util.function.Predicate<S> side) {
    long n = now(); int r = rolls();
    for (P p : plays) if (p.command && p.offAt == 0 && !p.done(n, r) && side.test(p.side)) return true;
    return false;
  }
  /**
   * The auto cards waiting are given their time to go, in the order they landed, one after another: each is held at
   * least {@link #holdMs} once landed, none goes before an initiative roll has been shown ({@link #rollShownUntil}), and
   * each goes when the one before it has gone. Call it once the turn's cards are all played.
   */
  public void release(long now) {
    long next = Math.max(now, rollShownUntil);
    for (P p : plays) if (p.auto && p.autoOffAt > 0) next = Math.max(next, (p.offAt > 0 ? p.offAt : p.autoOffAt) + OFF_MS);
    boolean any = false;
    for (P p : plays) if (p.command && p.auto && p.autoOffAt == 0 && p.offAt == 0) {
      p.autoOffAt = Math.max(next, (film() ? Math.max(p.t0 + FLY_MS, now) : p.t0 + FLY_MS) + holdMs()); next = p.autoOffAt + OFF_MS; any = true;
    }
    if (any) startTimer();
  }
  /** A card already landed moves to a new place (its section changed): it flies there from where it stands. */
  public void moveFrom(P p, long now, boolean anim) {
    Rectangle2D r = rects.get(p);
    if (r == null && now < p.t0 + FLY_MS) return;   // not yet shown: it simply flies to its new place
    p.from = anim && r != null ? new Point2D.Double(r.getCenterX(), r.getCenterY()) : null;
    if (anim && p.from != null) p.t0 = now; else p.t0 = now - FLY_MS;
  }

  // ---------------------------------------------------------------- acknowledging: a click, or a drag

  /** The landed card being pressed or dragged, the pointer's offset from its centre, and where the press was. */
  public P held; double grabDx, grabDy; Point pressScreen; public boolean moved;
  /** The card is over the card table: dropped there, it is put away. */
  public boolean overTable;

  /** A press (board coordinates; the component point for hits) on a waiting card picks it up. True when one was hit. */
  public boolean grab(double x, double y, Point at) {
    for (int i = plays.size() - 1; i >= 0; i--) {
      P p = plays.get(i); Rectangle2D r = rects.get(p);
      if (!p.command && p.ack && now() >= p.t0 + FLY_MS && hits(r, at)) {   // the other player's marker card: seen
        p.ack = false; p.t0 = now() - FLY_MS - p.hold; startTimer(); repaint(); return true;
      }
      if (p.command && p.offAt == 0 && !p.auto && now() >= p.t0 + FLY_MS && hits(r, at)) {
        held = p; grabDx = x - r.getCenterX(); grabDy = y - r.getCenterY(); pressScreen = at; moved = false; overTable = false;
        return true;
      }
    }
    return false;
  }
  /** The piece whose waiting marker card (set here, not yet played) is at this point, or -1. */
  public int localCardAt(Point at) {
    for (P p : plays) if (p.localOpt != null && p.rollsAt < 0 && hits(rects.get(p), at)) return p.pieceId;
    return -1;
  }
  public boolean holding() { return held != null; }
  /** Dragged: the card follows the pointer anywhere. */
  public void drag(double x, double y, Point at) {
    if (held == null) return;
    if (!moved && pressScreen != null && pressScreen.distance(at) < DRAG_PX) return;
    moved = true;
    held.placed = new Point2D.Double(x - grabDx, y - grabDy);
    boolean ot = onTable(at);
    if (ot != overTable) { overTable = ot; repaintTable(); }
    javax.swing.JComponent b = board(); if (b != null) b.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    repaint();
  }
  /** Released: a click, or a drop on the card table, puts it away; a drop elsewhere leaves it there. */
  public void release(Point at) {
    P p = held; held = null;
    javax.swing.JComponent b = board(); if (b != null) b.setCursor(Cursor.getDefaultCursor());
    if (p == null) return;
    boolean toPile = !moved || onTable(at);
    if (overTable) { overTable = false; repaintTable(); }
    if (toPile) {
      if (moved || !animate()) { plays.remove(p); rects.remove(p); }   // dropped on the pile: it is there already
      else sendOff(p);
    }
    repaint();
  }
  /** Is this point (on the board component) over the card table? */
  public boolean onTable(Point at) {
    javax.swing.JComponent t = cornerTarget(), b = board();
    if (t == null || b == null || !t.isVisible() || t.getParent() == null) return false;
    return t.contains(javax.swing.SwingUtilities.convertPoint(b, at, t));
  }
  /** The card table while a card is dragged over it: a gold edge, and the card shown where it will go. */
  public void paintDropHint(Graphics2D g, Component table, Rectangle play) {
    g.setColor(new Color(240, 200, 60)); g.setStroke(new BasicStroke(4f)); g.drawRoundRect(4, 4, table.getWidth() - 8, table.getHeight() - 8, 14, 14);
    P p = held; if (p == null || p.im == null) return;
    Graphics2D t = (Graphics2D) g.create();
    t.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
    t.drawImage(p.im, play.x, play.y, play.width, play.height, null);
    t.setComposite(AlphaComposite.SrcOver); t.setColor(new Color(240, 200, 60)); t.setStroke(new BasicStroke(3f));
    t.drawRoundRect(play.x - 2, play.y - 2, play.width + 4, play.height + 4, 10, 10);
    t.dispose();
  }

  // ---------------------------------------------------------------- painting (board coordinates)

  public static double ease(double t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }
  /** Off its player's edge at x, for a card h tall. */
  public Point2D edgePoint(S s, double x, double h) { return new Point2D.Double(x, down(s) ? boardH() + h * 0.7 : -h * 0.7); }

  /** Paint every card (after the pieces). */
  public void paint(Graphics2D g0) {
    arriving.clear();
    if (plays.isEmpty()) return;
    long now = now();
    rects.clear();
    double ch = cardH(), gap = hexR() * 0.25;
    // landed command cards over the same place stand side by side
    Map<String, List<P>> groups = new LinkedHashMap<>();
    Map<P, Double> at = new IdentityHashMap<>(); Set<Long> lines = new HashSet<>();
    for (P p : plays) if (p.command && p.placed == null && p.im != null) {
      double x = placeX(p, lines); at.put(p, x);
      groups.computeIfAbsent(p.side + ":" + Math.round(x), k -> new ArrayList<>()).add(p);
    }
    for (List<P> grp : groups.values()) {
      double tw = 0; for (P p : grp) tw += ch * p.im.getWidth() / p.im.getHeight(); tw += gap * (grp.size() - 1);
      double x = at.get(grp.get(0)) - tw / 2;
      x = Math.max(gap, Math.min(boardW() - tw - gap, x));
      for (P p : grp) {
        double cw = ch * p.im.getWidth() / p.im.getHeight();
        paintCommand(g0, p, new Rectangle2D.Double(x, (boardH() - ch) / 2, cw, ch), now);
        x += cw + gap;
      }
    }
    for (P p : plays) if (p.command && p.placed != null && p.im != null) {
      double cw = ch * p.im.getWidth() / p.im.getHeight();
      paintCommand(g0, p, new Rectangle2D.Double(p.placed.getX() - cw / 2, p.placed.getY() - ch / 2, cw, ch), now);
    }
    for (P p : plays) if (!p.command) paintMarker(g0, p, now);
    paintZoom(g0, now);
  }
  /**
   * Card zoom on the battlefield (core CardZoom): a landed card the pointer rests on, drawn too small to read on this
   * screen, is shown enlarged over its place, with its hint below the enlarged card (Mark, 31 Dec 2026).
   */
  protected void paintZoom(Graphics2D g0, long now) {
    P p = hovered(); if (p == null || p.shown == null || film()) return;
    Rectangle2D r = rects.get(p); if (r == null) return;
    Point2D c = new Point2D.Double(r.getCenterX(), r.getCenterY());
    double k = scaleAt(c); if (k <= 0) return;
    if (!CardZoom.enlarge((int) Math.round(r.getWidth() * k))) return;
    double w = CardSizes.ZOOM_W / k, h = w * p.shown.getHeight() / p.shown.getWidth();
    double x = Math.max(4, Math.min(boardW() - w - 4, c.getX() - w / 2)), y = Math.max(4, Math.min(boardH() - h - 4, c.getY() - h / 2));
    Rectangle2D z = new Rectangle2D.Double(x, y, w, h);
    drawCard(g0, p.shown, z, p.command ? sideColor(p.side) : new Color(240, 200, 60), 1f, 3f);
    boolean waiting = p.command ? p.offAt == 0 && !p.auto : p.ack;
    if (waiting && hintNow(p)) caption(g0, z, true, 17);
  }

  /** A command card landing at {@code land}, landed, or leaving. */
  protected void paintCommand(Graphics2D g0, P p, Rectangle2D land, long now) {
    double t = (now - p.t0) / (double) FLY_MS;
    if (filmIn && p.offAt == 0 && p.from == null && t < 1) { arriving.add(new Object[] { p, land, t }); return; }   // the film draws its way in
    Point2D to = new Point2D.Double(land.getCenterX(), land.getCenterY());
    Point2D from = p.from != null ? p.from : edgePoint(p.side, to.getX(), land.getHeight());
    double e = ease(t), sc = p.from != null ? 1 : 0.55 + 0.45 * e, alpha = 1;
    double cx = from.getX() + (to.getX() - from.getX()) * e, cy = from.getY() + (to.getY() - from.getY()) * e;
    if (t >= 1) { cx = to.getX(); cy = to.getY(); p.from = null; }
    if (p.offAt > 0) {   // toward its player's edge (or to the card table: flights)
      double u = Math.min(1, (now - p.offAt) / (double) OFF_MS), k = u * u;
      Point2D edge = edgePoint(p.side, to.getX(), land.getHeight());
      cy = to.getY() + (edge.getY() - to.getY()) * k; sc = 1 - 0.45 * k; alpha = 1 - 0.7 * u;
    }
    double w = land.getWidth() * sc, h = land.getHeight() * sc;
    boolean layered = p.shown != p.im && p.shown != null && p.im != null;
    if (layered) { w *= p.shown.getWidth() / (double) p.im.getWidth(); h *= p.shown.getHeight() / (double) p.im.getHeight(); }
    Rectangle2D r = new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h);
    if (p.offAt == 0) { rects.put(p, r); if (t >= 1) { p.landed = r; landed(p, r); } }
    if (p.offAt > 0 && p.toCorner) return;   // on its way to the card table, drawn over the whole window (flights)
    drawCard(g0, p.shown, r, layered ? null : sideColor(p.side), (float) alpha, 4f);
    if (p == held && moved) {   // in the hand: outlined; gold over the card table
      Graphics2D g = anchored(g0, r.getCenterX(), r.getCenterY());
      g.setColor(overTable ? new Color(240, 200, 60, 230) : new Color(255, 255, 255, 150)); g.setStroke(new BasicStroke(5f));
      g.draw(new RoundRectangle2D.Double(r.getX() - 4, r.getY() - 4, r.getWidth() + 8, r.getHeight() + 8, 14, 14));
      g.dispose();
    }
    if (t >= 1 && p.offAt == 0 && !p.auto && !(p == held && moved) && hintNow(p) && !zoomedNow(p, r)) caption(g0, r, down(p.side), 19);
  }
  /** Is this card shown enlarged now (hovered and too small to read), so its hint goes under the enlarged card? */
  boolean zoomedNow(P p, Rectangle2D r) {
    if (p != hovered() || film()) return false;
    double k = scaleAt(new Point2D.Double(r.getCenterX(), r.getCenterY()));
    return k > 0 && CardZoom.enlarge((int) Math.round(r.getWidth() * k));
  }
  /** A command card has landed at r (the game may note where, e.g. for the card table's order). */
  protected void landed(P p, Rectangle2D r) { }

  /**
   * The "how to put it away" caption below (or above) a card, never over it (Mark, 31 Dec 2026, Medieval tilted: "stop
   * obscuring the card with the hint"). It is drawn in the card's own upright frame, anchored at the card's centre as the
   * card is ({@link #drawCard}): anchored at a point of its own, a tilted board foreshortened the gap and the caption rode
   * up over the card's title. Where there is no room on that side within the board, it goes on the other side.
   */
  protected void caption(Graphics2D g0, Rectangle2D r, boolean below, int size) {
    String cap = acknowledgeText(); if (cap == null || cap.isEmpty()) return;
    Graphics2D g = anchored(g0, r.getCenterX(), r.getCenterY());
    g.setFont(new Font("SansSerif", Font.BOLD, size)); FontMetrics fm = g.getFontMetrics();
    double cw = fm.stringWidth(cap) + 16, chh = fm.getHeight() + 6, x = r.getCenterX() - cw / 2;
    Rectangle2D at = captionRect(r, cw, chh, below, boardH());
    double y = at.getY();
    g.setColor(new Color(20, 24, 18, 200)); g.fill(new RoundRectangle2D.Double(x, y, cw, chh, 10, 10));
    g.setColor(new Color(240, 225, 180)); g.drawString(cap, (float) (x + 8), (float) (y + 3 + fm.getAscent()));
    g.dispose();
  }

  /** Where a caption cw x chh goes for card r: 6 units below it (or above), on the other side when that one would leave
   *  the board (height boardH); never over the card. */
  public static Rectangle2D captionRect(Rectangle2D r, double cw, double chh, boolean below, double boardH) {
    double yb = r.getMaxY() + 6, ya = r.getY() - chh - 6;
    boolean b = below ? (yb + chh <= boardH || ya < 0) : (ya < 0 && yb + chh <= boardH);
    return new Rectangle2D.Double(r.getCenterX() - cw / 2, b ? yb : ya, cw, chh);
  }

  /** A marker card: in, held beside its piece, then onto the piece (kept until its dice or the turn's end) or off. */
  protected void paintMarker(Graphics2D g0, P p, long now) {
    long el = now - p.t0; if (el < 0 || p.im == null) return;
    double R = hexR(), ch = cardH() * 0.85, cw = ch * p.im.getWidth() / p.im.getHeight();
    Point2D unit = p.pieceId >= 0 ? pieceCentre(p) : null;
    double hx = unit != null ? Math.max(cw / 2 + 8, Math.min(boardW() - cw / 2 - 8, unit.getX() + (unit.getX() < boardW() / 2 ? 1 : -1) * (R + cw / 2))) : boardW() / 2;
    double hy = unit != null ? Math.max(ch / 2 + 8, Math.min(boardH() - ch / 2 - 8, unit.getY())) : boardH() / 2;
    Point2D from = p.from != null ? p.from : edgePoint(p.side, hx, ch);
    double cx, cy, w = cw, h = ch; float alpha = 1;
    long hold = p.hold;
    if (p.ack) el = Math.min(el, FLY_MS + hold - 1);   // held in view until its viewer clicks it
    if (p.turnLong && unit == null && el >= FLY_MS + hold) return;   // its piece has gone: so has the card
    if (p.kept() && unit != null && el >= FLY_MS + hold + SHRINK_MS) {   // on its unit: the small card
      Rectangle2D mini = miniRect(unit, R);
      drawCard(g0, p.shown, mini, new Color(240, 200, 60), 1f, 2f);
      rects.put(p, mini);
      return;
    }
    if (el < FLY_MS) { double e = ease(el / (double) FLY_MS); cx = from.getX() + (hx - from.getX()) * e; cy = from.getY() + (hy - from.getY()) * e; w *= 0.55 + 0.45 * e; h *= 0.55 + 0.45 * e; }
    else if (el < FLY_MS + hold) { cx = hx; cy = hy; }
    else if (p.shrink && unit != null) {
      double u = ease((el - FLY_MS - hold) / (double) SHRINK_MS);
      Rectangle2D mini = miniRect(unit, R);
      cx = hx + (mini.getCenterX() - hx) * u; cy = hy + (mini.getCenterY() - hy) * u;
      w = cw + (mini.getWidth() - cw) * u; h = ch + (mini.getHeight() - ch) * u;
      double fade = (el - FLY_MS - hold) / (double) SHRINK_MS; alpha = p.kept() ? 1f : (float) (fade < 0.7 ? 1 : Math.max(0, 1 - (fade - 0.7) / 0.3));
    } else {
      double u = Math.min(1, (el - FLY_MS - hold) / (double) OFF_MS), k = u * u;
      cx = hx; cy = hy + (from.getY() - hy) * k; alpha = (float) (1 - 0.8 * u); w *= 1 - 0.4 * k; h *= 1 - 0.4 * k;
    }
    drawCard(g0, p.shown, new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h), sideColor(p.side), alpha, w > R ? 4f : 2f);
    if (p.ack && el >= FLY_MS) {
      Rectangle2D rr = new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h); rects.put(p, rr);
      if (hintNow(p) && !zoomedNow(p, rr)) caption(g0, rr, true, 17);
    }
    if (unit != null && el >= FLY_MS && el < FLY_MS + hold) {   // a line to the piece it is played on
      Graphics2D gl = onBoardPlane(g0);
      gl.setColor(new Color(240, 200, 60, 200)); gl.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 10, 8 }, 0));
      double ex = cx + (unit.getX() < cx ? -w / 2 : w / 2);
      gl.draw(new Line2D.Double(ex, cy, unit.getX(), unit.getY()));
      Shape ring = pieceRing(unit); if (ring != null) gl.draw(ring);
      gl.dispose();
    }
  }
  /** Graphics, to be disposed of, for what lies on the battlefield and does not stand up: the line to a marker card's piece
   *  and the outline round it (pieceRing). A game with a tilted battlefield returns graphics that draw in perspective;
   *  drawn upright, the hex's outline did not fit its hex (Mark's Marengo game, 2 Jan 2027). */
  protected Graphics2D onBoardPlane(Graphics2D g) { return (Graphics2D) g.create(); }
  /** The outline drawn round the piece a marker card is played on (CCN: its hex), or null. */
  protected Shape pieceRing(Point2D centre) { return null; }

  // ---------------------------------------------------------------- off the battlefield, onto the card table

  /** Is this play still on the battlefield (landing, landed, or on its way to the table)? The table leaves it out till then. */
  public boolean onBoard(P p) { return p != null && !p.done(now(), rolls()); }
  /** The cards flying to the card table now: {play, landed rectangle (board coordinates), progress 0..1}. */
  public List<Object[]> flights() {
    List<Object[]> l = new ArrayList<>(); long now = now();
    for (P p : plays) if (p.command && p.toCorner && p.offAt > 0 && p.landed != null) l.add(new Object[] { p, p.landed, Math.min(1, Math.max(0, (now - p.offAt) / (double) OFF_MS)) });
    return l;
  }
  /** A card flying from rectangle a to rectangle b, u of the way, eased in and out, lifted a little, edged in edge. */
  public static void drawFlight(Graphics2D g0, BufferedImage im, Rectangle2D a, Rectangle2D b, double u, Color edge) {
    if (im == null) return;
    double e = u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
    double cx = a.getCenterX() + (b.getCenterX() - a.getCenterX()) * e, cy = a.getCenterY() + (b.getCenterY() - a.getCenterY()) * e;
    double w = a.getWidth() + (b.getWidth() - a.getWidth()) * e, h = a.getHeight() + (b.getHeight() - a.getHeight()) * e;
    double lift = Math.sin(Math.PI * e) * Math.max(6, h * 0.08);
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    double arc = Math.max(4, w / 14);
    g.setColor(new Color(0, 0, 0, 100)); g.fill(new RoundRectangle2D.Double(cx - w / 2 + 3 + lift * 0.6, cy - h / 2 + 4 + lift, w, h, arc, arc));
    g.drawImage(im, (int) Math.round(cx - w / 2), (int) Math.round(cy - h / 2), (int) Math.round(w), (int) Math.round(h), null);
    if (edge != null) { g.setColor(edge); g.setStroke(new BasicStroke((float) Math.max(1.5, 4 * w / Math.max(1, a.getWidth())))); g.draw(new RoundRectangle2D.Double(cx - w / 2, cy - h / 2, w, h, arc, arc)); }
    g.dispose();
  }
  /** A picture fitted into r (its aspect kept), at r's top left. */
  public static Rectangle2D fitted(BufferedImage im, Rectangle2D r) {
    if (im == null) return r;
    double f = Math.min(r.getWidth() / im.getWidth(), r.getHeight() / im.getHeight());
    return new Rectangle2D.Double(r.getX(), r.getY(), im.getWidth() * f, im.getHeight() * f);
  }
  /** Over the whole window (the battlefield cannot draw beyond its own edge): the cards flying to the card table. */
  public javax.swing.JComponent overlay;
  /** Can a card fly to the card table here: animated, with the card table showing in the battlefield's window. */
  protected boolean cornerReady() {
    javax.swing.JComponent b = board(), t = cornerTarget();
    if (b == null || t == null || !animate() || !b.isShowing() || !t.isShowing()) return false;
    javax.swing.JRootPane rp = javax.swing.SwingUtilities.getRootPane(b);
    if (rp == null || rp != javax.swing.SwingUtilities.getRootPane(t)) return false;
    javax.swing.JLayeredPane lp = rp.getLayeredPane();
    if (overlay == null) {
      overlay = new javax.swing.JComponent() {
        @Override public boolean contains(int x, int y) { return false; }   // never takes the mouse
        @Override protected void paintComponent(Graphics g) { paintFlights((Graphics2D) g, this); }
      };
      overlay.setOpaque(false);
    }
    if (overlay.getParent() != lp) { if (overlay.getParent() != null) overlay.getParent().remove(overlay); lp.add(overlay, javax.swing.JLayeredPane.DRAG_LAYER); }
    overlay.setBounds(0, 0, lp.getWidth(), lp.getHeight());
    return true;
  }
  /** The flights, in component on's coordinates: from the card as it stood on the battlefield to its place on the table. */
  protected void paintFlights(Graphics2D g, Component on) {
    javax.swing.JComponent b = board(), t = cornerTarget(); if (b == null || t == null) return;
    for (Object[] f : flights()) {
      @SuppressWarnings("unchecked") P p = (P) f[0]; Rectangle2D land = (Rectangle2D) f[1];
      Point2D c = toScreen(land.getCenterX(), land.getCenterY()); double k = scaleAt(new Point2D.Double(land.getCenterX(), land.getCenterY()));
      Point a = javax.swing.SwingUtilities.convertPoint(b, (int) Math.round(c.getX()), (int) Math.round(c.getY()), on);
      Rectangle2D from = new Rectangle2D.Double(a.x - land.getWidth() * k / 2, a.y - land.getHeight() * k / 2, land.getWidth() * k, land.getHeight() * k);
      Rectangle slot = cornerSlot(p); if (slot == null) continue;
      Rectangle to = javax.swing.SwingUtilities.convertRectangle(t, slot, on);
      drawFlight(g, p.shown, from, fitted(p.shown, to), (double) f[2], p.shown != p.im ? null : sideColor(p.side));
    }
  }

  /** A card in r with its shadow and an edge (null: none), standing at its centre on a tilted board. */
  public void drawCard(Graphics2D g0, BufferedImage im, Rectangle2D r, Color edge, float alpha, float stroke) {
    drawCard(anchored(g0, r.getCenterX(), r.getCenterY()), im, r, edge, alpha, stroke, true);
  }
  /** As above on g as given (disposed after). */
  public static void drawCard(Graphics2D g, BufferedImage im, Rectangle2D r, Color edge, float alpha, float stroke, boolean dispose) {
    if (im == null || alpha <= 0) { if (dispose) g.dispose(); return; }
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
    double arc = Math.max(4, r.getWidth() / 14);
    if (edge != null) { g.setColor(new Color(0, 0, 0, 110)); g.fill(new RoundRectangle2D.Double(r.getX() + 5, r.getY() + 7, r.getWidth(), r.getHeight(), arc, arc)); }
    g.drawImage(im, (int) Math.round(r.getX()), (int) Math.round(r.getY()), (int) Math.round(r.getWidth()), (int) Math.round(r.getHeight()), null);
    if (edge != null) { g.setColor(edge); g.setStroke(new BasicStroke(stroke)); g.draw(new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), arc, arc)); }
    if (dispose) g.dispose();
  }
  /** Where a marker card shrinks to on its piece: a small card at the hex's upper left (R: the hex's radius). */
  public static Rectangle2D miniRect(Point2D c, double R) {
    double w = R * 0.36, h = w * 87 / 62;
    return new Rectangle2D.Double(c.getX() - R * 0.80, c.getY() - R * 0.66, w, h);
  }
}
