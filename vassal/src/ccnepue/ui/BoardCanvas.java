// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;

import ccnepue.engine.*;
import ccnepue.engine.Action;
import ccnepue.engine.Board.*;
import ccnepue.engine.Decision.Kind;
import ccnepue.engine.Types.*;
import ccnepue.ui.ViewOptions.Opt;
import ccue.ui.Magnifier;
import ccue.ui.LosThread;
import ccue.ui.TiltView;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The battlefield: the GMT board, terrain tiles, the blocks, highlights, arrows, dice and combat animation. */
public final class BoardCanvas extends JComponent {
  static final double R = 75, SQ3 = Math.sqrt(3);
  /** The Neptune v5 module's sea board (ccn_map_hq.png, 1800 × 1450, 13 × 11): hex centres x = 97 + 133.5 (c−1) on odd
   *  rows, 164 + 133.5 (c−1) on even rows, y = 145.5 + 115.5 (r−1). In doubled x: x0 + x·xstep. */
  static final String BOARD_ART = "ccn_map_hq.png", EPIC_ART = "cca_epicmap_hq.jpg";
  static final double XSTEP = 66.75, S = R / (115.5 / 1.5);
  /** The battlefield art: the standard map (1800 x 1200), or the v4 module's EPIC map cropped to the battlefield
   *  (y 150..1372 of 3533 x 2120; hex centres x = 111 + 132.5 (c-1) on odd rows, 177 + 132.5 (c-1) on even rows,
   *  y = 299 + 116.5 (r-1)). */
  boolean epicBoard() { Game gm = g(); boolean e = gm != null && gm.board.isEpic(); CardFaces.epic = e; return e; }
  double artW() { return epicBoard() ? 3533 : 1800; }
  double artH() { return epicBoard() ? 1222 : 1450; }
  double x0() { return epicBoard() ? 44.75 : 30.25; }
  double y1() { return epicBoard() ? 149 : 145.5; }
  double ystep() { return epicBoard() ? 116.5 : 115.5; }
  private static BufferedImage epicCrop;
  BufferedImage boardArt() {
    if (!epicBoard()) return cleanBoard();
    if (epicCrop == null) { BufferedImage full = Art.get(EPIC_ART); if (full != null) epicCrop = full.getSubimage(0, 150, Math.min(3533, full.getWidth()), Math.min(1222, full.getHeight() - 150)); }
    return epicCrop;
  }
  /** The sea board, drawn clean. The v5 module's art (ccn_map_hq.png) is CCA's land board recoloured, which left brown
   *  specks of the grass all over the sea, bright blue river remnants, and white specks of the wood grain in the black
   *  surround (coordinator, 31 Dec 2026). So the board is drawn afresh on the art's own geometry: black surround, open sea
   *  in every hex (rows 1-11; 13 hexes on odd rows, 12 on even), the art's olive hex outlines and the two dotted section
   *  lines. Only the printed GMT logo is copied from the art. The flank letters (L, R) go with the surround, as Mark asked
   *  (31 Dec 2026, as Medieval 0.0.141). */
  static BufferedImage cleanBoard() {
    BufferedImage src = Art.get(BOARD_ART);
    if (src == null) return null;
    if (cleanFor == src) return clean;
    double k = src.getWidth() / 1800.0;
    int w = src.getWidth(), h = src.getHeight();
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g.setColor(Color.BLACK); g.fillRect(0, 0, w, h);
    int lx0 = (int) Math.round(1748 * k), ly0 = (int) Math.round(60 * k), lx1 = (int) Math.round(1792 * k), ly1 = (int) Math.round(102 * k);
    if (lx1 <= w && ly1 <= h) g.drawImage(src.getSubimage(lx0, ly0, lx1 - lx0, ly1 - ly0), lx0, ly0, null);   // the GMT logo
    double rad = 133.5 / Math.sqrt(3) * k;
    List<Path2D> hexes = new ArrayList<>();
    Area field = new Area();
    for (int r = 1; r <= 11; r++)
      for (int c = 1; c <= (r % 2 == 1 ? 13 : 12); c++) {
        double cx = ((r % 2 == 1 ? 97 : 164) + 133.5 * (c - 1)) * k, cy = (145.5 + 115.5 * (r - 1)) * k;
        Path2D hp = new Path2D.Double();
        for (int i = 0; i < 6; i++) {
          double an = Math.toRadians(90 + 60 * i), x = cx + rad * Math.cos(an), y = cy - rad * Math.sin(an);
          if (i == 0) hp.moveTo(x, y); else hp.lineTo(x, y);
        }
        hp.closePath(); hexes.add(hp); field.add(new Area(hp));
      }
    g.setColor(new Color(153, 217, 234)); g.fill(field);   // the art's sea
    g.setClip(field);
    g.setColor(new Color(102, 113, 50)); g.setStroke(new BasicStroke((float) (1.3 * k)));
    for (Path2D hp : hexes) g.draw(hp);
    g.setColor(new Color(30, 36, 4));
    g.setStroke(new BasicStroke((float) (1.5 * k), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { (float) (6 * k), (float) (3 * k) }, 0f));
    for (double x : new double[] { 631.5, 1165.5 }) g.draw(new Line2D.Double(x * k, 0, x * k, h));   // the section lines
    g.dispose();
    clean = im; cleanFor = src;
    return im;
  }
  private static BufferedImage clean, cleanFor;
  /** Side-colour bands above and below the board art, with the army names. */
  static final double BAND = 28;
  /** Board units per art pixel for the blocks: foot 90 px, cavalry 100, elephants and chariots 110, leaders 57. */
  static final double BLOCK = 0.70;
  static final Color FRAME = new Color(0x2b2a33);

  /** A side's block colour (the scenario's colour=), toned for bands and text. */
  public static Color colour(String name) {
    if (name == null) return new Color(0x6f6f6f);
    switch (name) {
      case "gray": return new Color(0x77777a); case "brown": return new Color(0x7a4f33); case "blue": return new Color(0x3d64c4);
      case "tan": return new Color(0xa0804f); case "purple": return new Color(0x6a3f8f); case "green": return new Color(0x3f7a38);
      case "red": return new Color(0xa3282a); case "orange": return new Color(0xc0661a); default: return new Color(0x6f6f6f);
    }
  }
  /** The Victory Banner block of a side's army (its art prefix). */
  /**
   * The side's emblem in the status strip (Mark, 4 Nov 2026): the CCA label portrait of Caesar or Alexander when he leads
   * the side, otherwise the side's banner. No other portraits.
   */
  public static BufferedImage sideEmblem(Game gm, Side s) {
    if (gm != null) {
      String cmd = gm.scenario.commander.getOrDefault(s, "");
      for (Scenario.LeaderDef l : gm.scenario.leaders) {
        if (l.side != s) continue;
        if ("caesar".equals(l.art) && cmd.contains("Caesar")) { BufferedImage im = Art.get("caesar.png"); if (im != null) return im; }
        if ("alex".equals(l.art) && cmd.contains("Alexander")) { BufferedImage im = Art.get("alex.png"); if (im != null) return im; }
      }
    }
    return bannerImage(gm, s);
  }
  public static BufferedImage bannerImage(Game gm, Side s) {
    String a = gm == null ? null : gm.scenario.art.get(s);
    String f = a == null ? "banner.png" : a.equals("car") ? "carth banner.png" : a.equals("rom") ? "roman banner.png" : a.equals("greek") ? "grk_banner.png" : a + "_banner.png";
    BufferedImage im = Art.get(f);
    return im != null ? im : Art.get("banner.png");
  }

  final GamePanel panel;
  /** Command cards played, landing on the battlefield (core CardLanding). */
  final CardPlays plays = new CardPlays(this);
  /** The ship whose reason for no battle was just said: a second click on it does what a click otherwise does. */
  Integer whyShownFor;
  /** A command card of side s still on show on this screen (core CardLanding.showing, v0.204.0: the computer waits for it). */
  public boolean cardShowing(ccue.engine.Side s) { return plays.showing(x -> x == s); }
  final Controller c;
  boolean flipped;
  public void setFlipped(boolean f) { flipped = f; repaint(); }
  Integer selected;            // piece selected to move or battle
  /** Neptune: an enemy ship picked to ram or Diekplus, waiting for the hex to strike from. */
  Hex strikeTarget; boolean strikeDiek;
  Hex hover;
  double scale = 1, ox, oy;
  final Map<Integer, Hex> turnStart = new HashMap<>();
  int turnSeen = -1;
  String overrideMovePiece;    // piece id awaiting an override destination click
  // the Manual level (as CCA UE #32 / CCN UE #282): pieces of a side in Manual are changed by hand, each a logged override
  String manualMovePiece;      // piece id awaiting its Manual destination click
  Integer manualDrag; Point manualDragAt;   // a piece dragged in Manual (a ship; with Shift, its Leader)
  Integer manualAttacker;      // Attack… in Manual, waiting for the target's click
  /** The Rules OFF strip as last drawn (screen), or null. */
  Rectangle rulesStrip;
  final Set<Integer> aids = new LinkedHashSet<>();   // units with a pinned aid
  Point lastMouse = new Point();
  final List<CombatAnim> anims = new ArrayList<>();
  final javax.swing.Timer animTimer = new javax.swing.Timer(33, e -> { anims.removeIf(CombatAnim::done); if (anims.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  private int rollsSeen = -1; private Game rollsGame;

  // ---------------------------------------------------------------- move animation (hex by hex)

  final Map<Integer, Hex> lastPos = new HashMap<>();
  int lastPosHistory = -1;
  /** pieceId -> {path of hex centres, start time} */
  final Map<Integer, Object[]> moving = new HashMap<>();
  static final int HEX_MS = 230;
  final javax.swing.Timer moveTimer = new javax.swing.Timer(30, e -> {
    long now = ccue.show.Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) HEX_MS * (((List<?>) m[0]).size() - 1));
    follow();
    if (moving.isEmpty()) { followId = null; ((javax.swing.Timer) e.getSource()).stop(); }
    repaint();
  });
  // ---------------------------------------------------------------- lost blocks lift away and fade

  final Map<Integer, Integer> lastBlocks = new HashMap<>();
  /** {image, x, y, start ms, scale} */
  final List<Object[]> losses = new ArrayList<>();
  static final int LOSS_MS = 1100;
  final javax.swing.Timer lossTimer = new javax.swing.Timer(30, e -> {
    long now = ccue.show.Clock.now();
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    if (losses.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  void noteLosses(Game gm, boolean animate) {
    for (Piece p : gm.pieces()) {
      if (p.isLeader()) continue;
      int now = p.gone ? 0 : p.blocks; Integer was = lastBlocks.get(p.id);
      Hex at = p.hex != null ? p.hex : lastPos.get(p.id);
      if (animate && was != null && now < was && at != null && ViewOptions.on(Opt.ANIMATION)) {
        BufferedImage fig = figArt(p);
        BufferedImage im = fig != null ? fig : Art.get(p.art + ".png");
        if (im != null) {
          Point2D c = centre(at);
          double sc = fig != null ? figHeight(p) / fig.getHeight() : BLOCK;   // figures: the lost group, at its board size
          for (int k = 0; k < was - now; k++) {
            double ox = (k - (was - now - 1) / 2.0) * R * 0.35;
            losses.add(new Object[] { im, c.getX() + ox, c.getY() + R * 0.1, ccue.show.Clock.now() + k * 180L, sc });
          }
          lossTimer.start();
        }
      }
      lastBlocks.put(p.id, now);
    }
  }
  void paintLosses(Graphics2D g0) {
    long now = ccue.show.Clock.now();
    for (Object[] o : losses) {
      double t = (now - (Long) o[3]) / (double) LOSS_MS; if (t < 0) continue;
      t = Math.min(1, t);
      BufferedImage im = (BufferedImage) o[0]; double sc = (Double) o[4];
      double w = im.getWidth() * sc, h = im.getHeight() * sc, x = (Double) o[1], y = (Double) o[2];
      Graphics2D g = (Graphics2D) g0.create();
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, 1 - Math.max(0, t - 0.35) / 0.65)));
      g.translate(x, y - 40 * t); double z = 1 + 0.25 * t;
      g.drawImage(im, (int) (-w * z / 2), (int) (-h * z / 2), (int) (w * z), (int) (h * z), null);
      g.dispose();
    }
  }

  /** Stay without the button (core "Stay with a click", Mark, 19 Nov 2026; as Ancients UE): when a ship may take the
   *  hex or make a bonus Close Combat, a click on the ship itself stays, and a click on the next ship to fight stays and
   *  picks that ship. */
  void stayByClick(Decision d, Piece u) {
    if (u == null || !d.canDecline) return;
    boolean self = u.id == d.subject;
    Game before = g();
    if (!self) { Piece s = before.piece(d.subject); if (s == null || u.side != s.side || !u.ordered) return; }
    act(new Action(Action.Type.DECLINE));
    Game gm = g(); Decision next = gm == null ? null : gm.decision();
    if (!self && next != null && next.kind == Kind.COMBAT && next.pieces.contains(u.id) && c.canActPiece(next, u)) { selected = u.id; repaint(); if (panel != null) panel.refresh(); }
  }
  /** Called on refresh: pieces that changed hex since the last refresh slide there hex by hex. */
  void animateMoves() {
    Game gm = g(); if (gm == null) return;
    int hs = gm.historySize();
    boolean small = lastPosHistory >= 0 && hs > lastPosHistory && hs - lastPosHistory <= 3;
    noteLosses(gm, small);
    if (small && ViewOptions.on(Opt.MOVE_ANIM)) {
      Integer mover = null; long moveStart = ccue.show.Clock.now();
      // a retreat the game makes without asking (one way open): announced before it moves (core "A forced retreat is
      // announced"; Mark, 1 Dec 2026: never "done without the players knowledge"): ring, way and end hex for FORCED_MS
      Action.Type lastType = null; try { List<String> eh = gm.encodedHistory(); if (!eh.isEmpty()) lastType = Action.decode(eh.get(eh.size() - 1)).type; } catch (RuntimeException ex) { lastType = null; }
      boolean pushStep = !film && hs == lastPosHistory + 1 && (lastType == Action.Type.ROLL || lastType == Action.Type.ATTACK || lastType == Action.Type.BONUS_ATTACK || lastType == Action.Type.IGNORE_FLAGS || lastType == Action.Type.RESPOND);
      forced = null;
      if (pushStep) for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex) || p.isLeader()) continue;
        if (p.side == gm.active() && lastType != Action.Type.IGNORE_FLAGS && lastType != Action.Type.ROLL) continue;
        List<Hex> way = animHexes(gm, p, was); if (way.size() < 2) continue;
        moveStart = Math.max(moveStart, lossesUntil());
        forced = new Object[] { p.id, way, moveStart, moveStart + FORCED_MS };
        moveStart += FORCED_MS; if (!moveTimer.isRunning()) moveTimer.start(); break;
      }
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex)) continue;
        List<Point2D> pts = new ArrayList<>(); for (Hex h : animHexes(gm, p, was)) pts.add(centre(h));   // along the legal route the engine recorded
        moving.put(p.id, new Object[] { pts, moveStart });
        if (mover == null || !p.isLeader()) mover = p.id;
      }
      if (mover != null && camera.active()) closeUpRetreat(mover, moveStart);   // the zoom back starts with the retreat
      if (!moving.isEmpty()) moveTimer.start();
    }
    lastPos.clear(); for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) lastPos.put(p.id, p.hex);
    lastPosHistory = hs;
  }
  /** The hexes to animate a piece through from where it was drawn: the tail of the legal route the engine recorded as it
   *  moved (Game.routes; core standard "Moves along a legal route"), else a shortest path (a retreat, an advance). */
  static List<Hex> animHexes(Game gm, Piece p, Hex was) {
    List<Hex> took = gm.routes.get(p.id);
    if (took != null && !took.isEmpty() && took.get(took.size() - 1).equals(p.hex)) {
      int i = took.lastIndexOf(was);
      if (i >= 0 && i < took.size() - 1) return new ArrayList<>(took.subList(i, took.size()));
    }
    return hexPath(gm, was, p.hex, p);
  }
  /** The hexes a piece went through from {@code from} (where it started the turn) to {@code to} (where it is): the legal
   *  route the engine recorded (Game.routes), then, when it has been displaced since (a retreat), on from that route's end
   *  the way it was displaced. Hex by hex, never a straight line across (as CCN UE PR 295; core "Moves along a legal route"). */
  static List<Hex> trailHexes(Game gm, Piece p, Hex from, Hex to) {
    List<Hex> took = gm.routes.get(p.id);
    if (took != null && took.size() > 1 && took.get(0).equals(from)) {
      Hex end = took.get(took.size() - 1);
      if (end.equals(to)) return took;
      List<Hex> way = new ArrayList<>(took), on = hexPath(gm, end, to, p);
      way.addAll(on.subList(1, on.size()));
      return way;
    }
    return hexPath(gm, from, to, p);
  }
  /** The centres of {@link #trailHexes}, a pause (a hex twice over) left out. */
  List<Point2D> trailPoints(Game gm, Piece p, Hex from, Hex to) {
    List<Point2D> pts = new ArrayList<>(); Hex last = null;
    for (Hex h : trailHexes(gm, p, from, to)) { if (!h.equals(last)) pts.add(centre(h)); last = h; }
    return pts;
  }
  /** A plausible route for the animation: shortest path over passable hexes not held by other units. */
  static List<Hex> hexPath(Game gm, Hex from, Hex to, Piece p) {
    Map<Hex, Hex> prev = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); prev.put(from, from); q.add(from);
    while (!q.isEmpty()) {
      Hex h = q.poll(); if (h.equals(to)) break;
      for (Hex n : gm.board.neighbours(h)) {
        if (prev.containsKey(n)) continue;
        if (!n.equals(to) && (gm.board.terrain(n).impassable() || (gm.unitAt(n) != null && gm.unitAt(n) != p))) continue;
        prev.put(n, h); q.add(n);
      }
    }
    LinkedList<Hex> path = new LinkedList<>();
    if (!prev.containsKey(to)) { path.add(from); path.add(to); return path; }
    for (Hex h = to; ; h = prev.get(h)) { path.addFirst(h); if (h.equals(from)) break; }
    return path;
  }
  /** Where a moving piece is drawn now (null when it is not animating). */
  Point2D movingAt(int id) {
    Object[] m = moving.get(id); if (m == null) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0];
    if (pts.size() < 2) return null;
    double t = (ccue.show.Clock.now() - (Long) m[1]) / (double) HEX_MS;
    if (t <= 0) return pts.get(0);   // waiting its turn (a forced retreat's notice)
    int i = Math.min(pts.size() - 2, (int) t); if (i < 0) return pts.get(0);
    double f = Math.min(1, t - i);
    f = f * f * (3 - 2 * f);
    Point2D a = pts.get(i), b = pts.get(i + 1);
    return new Point2D.Double(a.getX() + (b.getX() - a.getX()) * f, a.getY() + (b.getY() - a.getY()) * f);
  }

  /** Delayed combat animations still to start. */
  int pendingAnims;
  /** Something is still being animated (moves, combat volleys, lost blocks): the battlefield must not be turned yet. */
  /** The dice thrown onto the battlefield are still rolling (as last drawn). */
  boolean diceRolling;
  /** A film's frame (core FilmRun.Host.tick): what has finished on the film clock is let go; true while anything still
   *  moves (a ship along its route, a volley, lost blocks, dice rolling, an animation still to start). */
  public boolean filmTick() {
    long now = ccue.show.Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) HEX_MS * (((List<?>) m[0]).size() - 1));
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    anims.removeIf(CombatAnim::done);
    follow(); if (moving.isEmpty()) followId = null;
    if (camera.active()) { camera.timer().stop(); camera.tick(); }
    return busy() || diceRolling || camera.active();
  }
  /** A film jumps ahead (an interlude): nothing of the steps before is still animated. */
  public void forgetShown() { moving.clear(); losses.clear(); anims.clear(); diceRolling = false; closeUpCancel(); followId = null; }
  /** The board has taken in the last step applied (its refresh has run): a step queue's gate (ShowSteps). */
  public boolean caughtUp() { Game gm = g(); return gm == null || lastPosHistory == gm.historySize(); }
  public boolean busy() { return !anims.isEmpty() || !moving.isEmpty() || !losses.isEmpty() || pendingAnims > 0; }

  /** A game's first action (which game it is, for DiceSeen), or null. */
  static String firstAction(Game g) { if (g == null || g.historySize() == 0) return null; List<String> h = g.encodedHistory(); return h.isEmpty() ? null : h.get(0); }
  void animateNewRolls() {
    Game gm = g(); if (gm == null) return;
    int n = gm.rolls.size();
    // dice already seen are not thrown again after a resync, a copy or an undo (core DiceSeen, v0.142.0, as CCN UE)
    boolean same = gm == rollsGame || rollsGame != null && ccue.ui.DiceSeen.sameTable(firstAction(rollsGame), firstAction(gm), rollsSeen, n);
    if (ccue.ui.DiceSeen.decide(same, rollsSeen, n, false) != ccue.ui.DiceSeen.NEW || !ViewOptions.on(Opt.ANIMATION) && !ViewOptions.on(Opt.BATTLE_CLOSEUP)) { rollsGame = gm; rollsSeen = n; return; }
    rollsGame = gm;
    long delay = 0; boolean cuAsked = false;
    for (int i = rollsSeen; i < n; i++) {
      Point2D[] ends = CombatAnim.ends(gm, gm.rolls.get(i), this::centre);
      if (ends != null && !cuAsked) {   // the battle close-up (core "Combat zoom", as CCN): the battlefield zooms in on it, then the fire begins
        cuAsked = true; boolean was = !camera.active(); closeUpStart(ends[0], ends[1]);
        if (was && camera.zoomingIn()) delay = CU_IN;
      }
      CombatAnim a = ViewOptions.on(Opt.ANIMATION) ? CombatAnim.of(gm, gm.rolls.get(i), this::centre) : null;
      if (a == null) continue;
      if (delay == 0) anims.add(a);
      else { pendingAnims++; ccue.show.Clock.later((int) delay, () -> { pendingAnims--; anims.add(a.again()); animTimer.start(); }); }   // the film clock in a film
      delay += 900;
    }
    rollsSeen = n;
    if (!anims.isEmpty()) animTimer.start();
  }
  final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showHover());
  { ccue.ui.UnitDetails.install();   // Unit details: Shift on its own shows the full details (core v0.208.0)
    ccue.ui.UnitDetails.listen(() -> { if (hover != null && isShowing()) { Magnifier.hide(); hoverTimer.stop(); showHover(); } }); }

  /** Render a scenario's opening position as a picture (scenario browser preview). */
  public static BufferedImage preview(Game g, int width) { return preview(g, width, false, null, null); }
  /** The chooser's preview (as CCN UE 0.1.59): turned so the army being chosen is at the bottom, and with team play the
   *  sections the chosen seat commands lit, the rest shaded. */
  /** The browser tour's step on the preview (as CCA UE's lit preview): the step's hexes lit in the tour blue (sections in
   *  their colours), or outlined, and the step's hover card in the top corner (core TourHighlight). */
  public static BufferedImage previewLit(Game g, int width, boolean flip, List<Hex> lit, String spec, boolean outlined, BufferedImage card) {
    BufferedImage im = preview(g, width, flip, null, null);
    BoardCanvas bc = previewCanvas(g, width, flip);
    int h = im.getHeight();
    Graphics2D gr = im.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Graphics2D gb = (Graphics2D) gr.create(); gb.translate(bc.ox, bc.oy); gb.scale(bc.scale, bc.scale);
    for (Hex hx : lit) {
      Path2D hp = hexPath(bc.centre(hx), R - 3);
      Color k = Tour.colour(g, spec, hx, flip ? Side.TOP : Side.BOTTOM);
      if (k != null) { gb.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 110)); gb.fill(hp); }
      else if (outlined) ccue.ui.TourHighlight.outline(gb, hp, 1f);
      else ccue.ui.TourHighlight.light(gb, hp);
    }
    gb.dispose();
    if (card != null) {   // the card at its own size against the preview's width (drawn at twice its size)
      double k = Math.min(width * 0.46 / card.getWidth(), h * 0.42 / card.getHeight());   // readable when the preview is small
      int cw = (int) (card.getWidth() * k), ch = (int) (card.getHeight() * k);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      // top right, unless it would hide a lit hex there and the bottom right hides fewer
      int x = width - cw - 14, yTop = 18, yBot = h - ch - 18, top = 0, bot = 0;
      for (Hex hx : lit) {
        Point2D c = bc.centre(hx); double px = bc.ox + c.getX() * bc.scale, py = bc.oy + c.getY() * bc.scale;
        if (px > x - 20) { if (py < yTop + ch + 20) top++; if (py > yBot - 20) bot++; }
      }
      int y = top > bot ? yBot : yTop;
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(x - 4, y - 4, cw + 8, ch + 8, 10, 10);
      gr.drawImage(card, x, y, cw, ch, null);
    }
    gr.dispose();
    return im;
  }
  /** A canvas laid out as the preview of this width (the scenario editor finds the hex under the mouse with it). */
  static BoardCanvas probe(Game g, int width) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action a) { }
      public void requestUndo() { }
      public void requestOverride(Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.setSize(width, (int) Math.round(width * bc.viewH() / bc.viewW()));
    bc.layoutView();
    return bc;
  }
  static BoardCanvas previewCanvas(Game g, int width, boolean flip) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action a) { }
      public void requestUndo() { }
      public void requestOverride(Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.flipped = flip;
    bc.setSize(width, (int) Math.round(width * bc.boardH() / bc.boardW()));
    bc.layoutView();
    return bc;
  }
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs) { return preview(g, width, flip, seatSide, seatSecs, false); }
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs, boolean tilt) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action a) { }
      public void requestUndo() { }
      public void requestOverride(Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.flipped = flip; bc.tiltPreview = tilt;
    int h = (int) Math.round(width * bc.viewH() / bc.viewW());
    bc.setSize(width, h);
    BufferedImage im = new BufferedImage(width, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); bc.paintComponent(gr);
    if (!tilt && seatSide != null && seatSecs != null && !seatSecs.isEmpty()) {
      bc.layoutView();
      gr.translate(bc.ox, bc.oy); gr.scale(bc.scale, bc.scale);
      gr.setColor(new Color(0, 0, 0, 115));
      for (Hex hx : g.board.allHexes()) {
        boolean mine = false;
        for (Board.Flank f : g.board.flanks(hx, seatSide)) if (seatSecs.indexOf("LCR".charAt(f.ordinal())) >= 0) mine = true;
        if (!mine) gr.fill(hexPath(bc.centre(hx), R));
      }
    }
    gr.dispose();
    return im;
  }

  BoardCanvas(GamePanel panel, Controller c) {
    this.panel = panel; this.c = c;
    setOpaque(true);
    MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) {
        lastMouse = e.getPoint();
        if (panel != null && !film) plays.pointer(e.getPoint());   // the played card's put-away hint and its enlargement follow the pointer (core v0.207.0)
        String bt = panel != null && !film ? buttonTip(e.getPoint()) : null;   // the board's buttons (core BoardButtons, as CCA UE)
        setToolTipText(bt);
        if (bt != null) { if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; }
        if (shelfHover(e.getPoint())) return;
        Hex h = hexAt(e.getPoint());
        if (panel != null && !film) { String rn = ruleNoteAt(h); if (rn == null) rn = takeBackHint(h, e); setToolTipText(rn); }   // a picked ship over a hex the rules refuse it: why not (core RulesNote); over an ordered ship: what a click does (core v0.251.1)
        if (!Objects.equals(h, hover)) { hover = h; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
      }
      @Override public void mouseExited(MouseEvent e) { plays.pointer(null); if (Magnifier.dodge()) return; hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); }
      @Override public void mousePressed(MouseEvent e) {
        hoverTimer.stop(); Magnifier.hide();
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift-click picks: not the details
        if (panel != null && panel.selectedCard != null) { panel.selectedCard = null; panel.refresh(); return; }   // a card waiting for its section: a click elsewhere puts it back
        cwPress = null;
        if (panel != null && !film && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { Point2D b = toBoard(e.getX(), e.getY()); if (plays.grab(b.getX(), b.getY(), e.getPoint())) { pressAt = null; return; } }   // a card played: clicked or dragged
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && cwHit(e.getPoint())) { cwPress = e.getPoint(); cwMoved = false; pressAt = null; return; }   // the combat window: drag it, or click to close
        Hex h = hexAt(e.getPoint());
        if (SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e))) return;   // pan
        if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { contextMenu(e, h); return; }
        if (SwingUtilities.isLeftMouseButton(e) && rulesStrip != null && rulesStrip.contains(e.getPoint())) { pressAt = null; panel.offerRulesBack(); return; }   // the Rules OFF strip: the rules back on
        if (SwingUtilities.isLeftMouseButton(e) && manualAttacker == null && manualMovePiece == null) { Piece mp = manualPiece(h, e); if (mp != null) { manualDrag = mp.id; manualDragAt = null; pressAt = e.getPoint(); dragged = false; return; } }   // Manual: a press may start a drag
        if (SwingUtilities.isLeftMouseButton(e) && zoomClick(e.getPoint())) { pressAt = null; return; }
        if (SwingUtilities.isLeftMouseButton(e) && edgeBannerClick(e.getPoint())) { pressAt = null; return; }
        if (losMode && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() >= 2) { pressAt = null; losDragging = false; setLosMode(false); return; }   // a double-click ends the line of sight tool
        if (losMode && SwingUtilities.isLeftMouseButton(e)) { pressAt = null; losDragging = true; los = h == null ? null : new LosThread<>(h); losModifiers(e); repaint(); return; }   // the thread: from the hex pressed to the hex released on
        pressAt = e.getPoint(); dragged = false;   // a left press acts on release, unless the map was dragged meanwhile
      }
      @Override public void mouseReleased(MouseEvent e) {
        if (plays.holding()) { plays.release(e.getPoint()); return; }
        if (manualDrag != null) {   // Manual: dropped on a hex, as one logged move; not moved: a click
          Piece p = g().piece(manualDrag); Point at = manualDragAt; manualDrag = null; manualDragAt = null; setCursor(Cursor.getDefaultCursor());
          if (at != null) { Hex to = hexAt(e.getPoint()); pressAt = null; dragged = false; if (to != null && p != null && !to.equals(p.hex)) manual("PLACE", String.valueOf(p.id), to.toString()); repaint(); return; }
        }
        if (cwPress != null) { if (!cwMoved) cwClosedAt = rollsKey(); cwPress = null; setCursor(Cursor.getDefaultCursor()); repaint(); return; }
        if (losDragging) { losDragging = false; losReleased(e); return; }
        if (pressAt == null || !SwingUtilities.isLeftMouseButton(e) || e.isAltDown()) { pressAt = null; return; }
        boolean was = dragged; pressAt = null; dragged = false;
        if (was) return;
        Hex h = hexAt(e.getPoint());
        if (h != null) click(h, e);
      }
    };
    addMouseListener(m); addMouseMotionListener(m);
    MouseAdapter zoom = new MouseAdapter() {
      Point drag;
      boolean panButton(MouseEvent e) { return SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e)); }
      @Override public void mouseWheelMoved(MouseWheelEvent e) {
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift + wheel slides the map: not the details
        if (!ViewOptions.on(Opt.WHEEL_ZOOM) || g() == null) return;
        // wheel / two-finger scroll moves the map (Shift: sideways); Ctrl or Cmd + wheel zooms about the pointer
        if (tilting() && e.isAltDown()) {   // the tilted battlefield: Alt / Option + wheel turns the camera (3 degrees a step)
          tiltSetup();
          if (tilt.setElevation(tilt.elevation() - e.getPreciseWheelRotation() * 3)) { tiltSetup(); layoutView(); Magnifier.hide(); repaint(); }
          return;
        }
        if (!(e.isControlDown() || e.isMetaDown())) {
          double d = e.getPreciseWheelRotation() * 36;
          closeUpCancel(); if (e.isShiftDown()) panX -= d; else panY -= d;
          layoutView(); Magnifier.hide(); repaint(); return;
        }
        closeUpCancel();
        double old = scale, z = Math.max(1, Math.min(4, userZoom * Math.pow(1.12, -e.getPreciseWheelRotation())));
        if (z == userZoom) return;
        double bx = (e.getX() - ox) / old, by = (e.getY() - oy) / old;
        userZoom = z; layoutView();
        panX += e.getX() - (ox + bx * scale); panY += e.getY() - (oy + by * scale);
        layoutView(); Magnifier.hide(); repaint();
      }
      @Override public void mousePressed(MouseEvent e) {
        if (cwPress != null || plays.holding()) return;
        if (manualDrag != null) return;   // a piece dragged in Manual, not the map
        if (panButton(e) || SwingUtilities.isLeftMouseButton(e)) drag = e.getPoint();
        if (SwingUtilities.isMiddleMouseButton(e) && e.getClickCount() == 2) { userZoom = 1; panX = panY = 0; repaint(); }
      }
      @Override public void mouseDragged(MouseEvent e) {
        if (plays.holding()) { Point2D b = toBoard(e.getX(), e.getY()); plays.drag(b.getX(), b.getY(), e.getPoint()); return; }
        if (manualDrag != null) {   // Manual: the piece follows the pointer (a few pixels first, so a click stays a click)
          if (manualDragAt == null && pressAt != null && pressAt.distance(e.getPoint()) < 6) return;
          manualDragAt = e.getPoint(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); repaint(); return;
        }
        if (cwPress != null && cwBounds != null) {   // move the combat window (it stays where it is put)
          if (!cwMoved && cwPress.distance(e.getPoint()) < 4) return;
          cwMoved = true; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
          cwPos = new Point2D.Double(cwBounds.getX() + (e.getX() - cwPress.x) / scale, cwBounds.getY() + (e.getY() - cwPress.y) / scale);
          cwPress = e.getPoint(); repaint(); return;
        }
        if (losDragging) { if (los != null) { Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h; losModifiers(e); } repaint(); return; }
        if (losMode && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) return;   // the thread, not a pan
        if (drag == null) return;
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && !dragged) {
          if (pressAt == null || pressAt.distance(e.getPoint()) < 6) return;
          dragged = true; closeUpCancel(); Magnifier.hide(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        panX += e.getX() - drag.x; panY += e.getY() - drag.y; drag = e.getPoint(); layoutView(); repaint();
      }
      @Override public void mouseReleased(MouseEvent e) { drag = null; setCursor(losMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor()); }
    };
    addMouseWheelListener(zoom); addMouseListener(zoom); addMouseMotionListener(zoom);
    // Manual: a piece dragged in from the Off the battlefield window (OffBoardWindow) is brought back where it is dropped
    setTransferHandler(new TransferHandler() {
      @Override public boolean canImport(TransferHandler.TransferSupport ts) { return ts.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor); }
      @Override public boolean importData(TransferHandler.TransferSupport ts) {
        try {
          String v = (String) ts.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.stringFlavor);
          if (v == null || !v.startsWith(OffBoardWindow.FLAVOR) || g() == null) return false;
          Piece p = g().piece(Integer.parseInt(v.substring(OffBoardWindow.FLAVOR.length())));
          Hex to = hexAt(ts.getDropLocation().getDropPoint());
          if (to == null || p == null || !p.gone || !c.canCorrect(p.side)) return false;
          manual("BACK", String.valueOf(p.id), to.toString()); return true;
        } catch (Exception ex) { return false; }
      }
    });
    for (int mask : new int[] { InputEvent.CTRL_DOWN_MASK, InputEvent.META_DOWN_MASK })
      getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_0, mask), "ccnepuefit");
    getActionMap().put("ccnepuefit", new AbstractAction() {
      @Override public void actionPerformed(ActionEvent e) { closeUpCancel(); userZoom = 1; panX = panY = 0; layoutView(); repaint(); }
    });
    hoverTimer.setRepeats(false);
  }

  Game g() { return c.game(); }

  /** Wheel zoom (1 = fit the window) and pan offsets in screen pixels. */
  double userZoom = 1, panX, panY;
  Point pressAt; boolean dragged;
  /** Fit the board to the window, apply the wheel zoom and keep the board in view when zoomed. */
  void layoutView() {
    if (!ViewOptions.on(Opt.WHEEL_ZOOM) && !camera.active()) { userZoom = 1; panX = panY = 0; }
    int sh = shelfH();
    double fit = Math.min(getWidth() / viewW(), (getHeight() - sh) / viewH());
    scale = fit * userZoom;
    double w = viewW() * scale, h = viewH() * scale;
    double cx = (getWidth() - w) / 2, cy = sh > 0 ? getHeight() - sh - h : (getHeight() - h) / 2;   // Epic: the board sits on its card shelf
    panX = clampPan(panX, cx, w, getWidth()); panY = clampPan(panY, cy, h, getHeight());
    if (camera.active()) { panX = cover(panX, cx, w, getWidth()); panY = cover(panY, cy, h, getHeight() - sh); }   // a close-up by an edge: no empty sea beyond the battlefield
    ox = cx + panX; oy = cy + panY;
  }
  // ---------------------------------------------------------------- the battle close-up (core CloseUpCamera, as CCN UE)
  /**
   * The battle close-up (core standard "Combat zoom"; option BATTLE_CLOSEUP, always in films): for each attack the
   * battlefield zooms in on the two ships, holds while the dice and hits play, then eases back to the player's own view.
   * A ship that retreats out of it starts the zoom back as it moves, and the map keeps it in sight. A wheel zoom, a drag
   * or a zoom button meanwhile puts the player's own view back at once. Not while the battlefield is tilted.
   */
  final ccue.ui.CloseUpCamera camera = new ccue.ui.CloseUpCamera(new ccue.ui.CloseUpCamera.View() {
    @Override public double zoom() { return userZoom; }
    @Override public double panX() { return panX; }
    @Override public double panY() { return panY; }
    @Override public void set(double z, double px, double py) { userZoom = z; panX = px; panY = py; layoutView(); }
    @Override public int width() { return getWidth(); }
    @Override public int height() { return getHeight() - shelfH(); }
    @Override public double boardW() { return BoardCanvas.this.boardW(); }
    @Override public double boardH() { return BoardCanvas.this.boardH(); }
    @Override public double hexR() { return R; }
    @Override public void repaint() { BoardCanvas.this.repaint(); }
  }, () -> !anims.isEmpty() || pendingAnims > 0 || (BoardCanvas.this.film ? !losses.isEmpty() : lossTimer.isRunning()));
  static final int CU_IN = ccue.ui.CloseUpCamera.IN_MS;
  boolean closeUp() { return camera.active(); }
  /** The close-up's phase, for the harness: 0 none, 1 zooming in, 2 holding, 3 zooming out. */
  int cuPhase() { return camera.zoomingIn() ? 1 : camera.closing() ? 2 : camera.returning() ? 3 : 0; }
  void closeUpStart(Point2D a, Point2D b) {
    if (!ViewOptions.on(Opt.BATTLE_CLOSEUP) || tilting() || getWidth() <= 0 || getHeight() <= 0 || a == null || b == null) return;
    camera.start(a, b, CombatAnim.DUR);
    Magnifier.hide();
  }
  void closeUpRetreat(int id, long moveStart) { followId = id; camera.retreat(moveStart); }
  /** The ship the map follows while it moves (a retreat out of a close-up), or null. */
  Integer followId;
  /** Keeps the followed ship in sight: when it nears the edge of the view the map moves with it, at the player's zoom. */
  void follow() {
    if (followId == null) return;
    Point2D b = movingAt(followId); if (b == null) return;
    camera.follow(new Point2D.Double(ox + b.getX() * scale, oy + b.getY() * scale), R * scale);
  }
  void closeUpCancel() { camera.cancel(); }

  /** A pan that keeps the battlefield over the whole view along one axis, where it is bigger than the view. */
  static double cover(double pan, double centred, double size, double view) {
    return size < view ? pan : Math.max(view - size - centred, Math.min(-centred, pan));
  }
  static double clampPan(double pan, double centred, double size, double view) {
    double keep = Math.min(size, view) / 3;
    double lo = keep - size - centred, hi = view - keep - centred;
    return Math.max(lo, Math.min(hi, pan));
  }

  // ---------------------------------------------------------------- geometry

  double boardW() { return artW() * S; }
  /** The fraction of the battlefield under a point on this canvas, as the other players' screens can find it whatever
   *  their zoom, pan or view side (core Pointer, as CCA UE); null when no game is shown. */
  double[] toBoardFraction(Point c) {
    if (g() == null || scale <= 0) return null;
    Point2D b0 = toBoard(c.x, c.y); double bx = b0.getX(), by = b0.getY(), w = boardW(), h = boardH();
    if (flipped) { bx = w - bx; by = h - by; }
    return new double[] { bx / w, by / h };
  }
  /** The point on this canvas for a fraction of the battlefield (the other players' pointers). */
  Point fromBoardFraction(double fx, double fy) {
    if (g() == null || scale <= 0) return null;
    double w = boardW(), h = boardH(), bx = fx * w, by = fy * h;
    if (flipped) { bx = w - bx; by = h - by; }
    Point2D s = toScreen(bx, by); return new Point((int) Math.round(s.getX()), (int) Math.round(s.getY()));
  }
  double boardH() { return artH() * S + 2 * BAND; }

  Point2D centre(Hex h) {
    double x = (x0() + h.x() * XSTEP) * S, y = BAND + (y1() + (h.r - 1) * ystep()) * S;
    if (flipped) { x = boardW() - x; y = boardH() - y; }
    return new Point2D.Double(x, y);
  }
  static Path2D hexPath(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.toRadians(60 * i - 30);
      double x = p.getX() + rr * Math.cos(a), y = p.getY() + rr * Math.sin(a);
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.closePath();
    return path;
  }
  Hex hexAt(Point pt) {
    if (g() == null) return null;
    // the one press answer (core PressCheck, v0.252.0): the topmost ship or admiral drawn there (core PieceHit), which
    // means its own hex even where it stands over the hex behind; else the hex of the ground (hover, tooltips, the tour)
    // the pointer's pixel is the square from (x, y) to (x + 1, y + 1): what is drawn there is what covers its middle
    return ccue.ui.PressCheck.hexAt(hit, this::pieceHex, (x, y) -> groundHex(x, y), pt.x + 0.5, pt.y + 0.5);
  }
  /** The hex of the live piece with this id, or null. */
  Hex pieceHex(int id) { Piece p = pieceHit(id); return p == null ? null : p.hex; }
  /** The hex of the ground at a screen point, the pieces ignored (tilted: the tilt undone onto the board's plane), or null
   *  off the board. */
  Hex groundHex(double sx, double sy) {
    if (g() == null) return null;
    Point2D b0 = toBoard(sx, sy); double x = b0.getX(), y = b0.getY();
    Hex best = null; double bd = R * R;
    for (Hex h : g().board.allHexes()) { Point2D p = centre(h); double d = p.distanceSq(x, y); if (d < bd) { bd = d; best = h; } }
    return best;
  }

  // ---------------------------------------------------------------- zoom buttons (top right of the battlefield)

  /** Drawn for a film (GameFilm): no controls on the battlefield. */
  boolean film;
  // ---------------------------------------------------------------- Epic card shelf (Mark, 11 Nov 2026)
  /**
   * Under the battlefield, the Command cards issued this turn, each below the section it was issued to (a card for two
   * sections between them, an Army card in the middle). At the end of the turn they move aside in their section and are
   * greyed: a picture of the opponent's last cards, for Counter-Attack. In game terms they are discarded; this is only
   * a reminder. Hover a card for it full size.
   */
  int shelfH() {
    Game gm = g();
    if (gm == null || gm.epic == null || panel == null) return 0;
    return (int) Math.max(80, Math.min(170, getHeight() * 0.2));
  }
  private final List<Object[]> shelfHits = new ArrayList<>();   // {Rectangle, Card}
  private final Map<Card, BufferedImage> greyCards = new HashMap<>();
  private Object shelfKey;
  /** The screen x range of a section (the board as drawn, turned or not). */
  double[] sectionRange(Section sec) {
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    for (Hex h : g().board.allHexes()) {
      EnumSet<Section> ss = g().board.screenSections(h);
      if (!ss.contains(sec)) continue;
      double x = centre(h).getX(); double half = ss.size() > 1 ? 0 : R;
      lo = Math.min(lo, x - half); hi = Math.max(hi, x + half);
    }
    if (lo > hi) { lo = 0; hi = boardW(); }
    return new double[] { ox + lo * scale, ox + hi * scale };
  }
  static Section sectionFor(Flank f, Side side) {
    if (f == Flank.CENTER) return Section.CENTRE;
    return (f == Flank.LEFT) == (side == Side.BOTTOM) ? Section.SCREEN_LEFT : Section.SCREEN_RIGHT;
  }
  void paintShelf(Graphics2D g) {
    shelfHits.clear();
    int sh = shelfH(); Game gm = g();
    if (sh == 0) return;
    int top = getHeight() - sh, ch = sh - 14, cw = ch * 400 / 585;
    g.setColor(new Color(255, 255, 255, 14)); g.fillRect(0, top, getWidth(), sh);
    EnumMap<Section, double[]> cols = new EnumMap<>(Section.class);
    for (Section sec : Section.values()) cols.put(sec, sectionRange(sec));
    g.setColor(new Color(255, 255, 255, 60)); g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[] { 5, 5 }, 0));
    for (Section sec : new Section[] { Section.SCREEN_LEFT, Section.SCREEN_RIGHT }) {   // the board's section lines carried down
      double[] r = cols.get(Section.CENTRE); double x = sec == Section.SCREEN_LEFT ? Math.min(r[0], r[1]) : Math.max(r[0], r[1]);
      g.draw(new Line2D.Double(x, top + 4, x, getHeight() - 4));
    }
    g.setStroke(new BasicStroke(1f));
    Side act = gm.active(), opp = act.other();
    // last turn's (the opponent's): greyed, moved to the outer side of their section
    List<Epic.Issue> last = gm.epic.lastIssues.getOrDefault(opp, Collections.emptyList());
    Map<String, Integer> stack = new HashMap<>();
    for (Epic.Issue is : last) {
      double[] r = place(is, opp, cols); double x = Math.max(r[0], r[1]) - cw - 6;
      String k = "L" + Math.round(x); int n = stack.merge(k, 1, Integer::sum) - 1;
      drawShelfCard(g, is, opp, (int) Math.round(x - n * cw * 0.45), top + 7, cw, ch, true);
    }
    // this turn's: below the middle of their section(s)
    stack.clear();
    for (Epic.Issue is : gm.epic.issues) {
      double[] r = place(is, act, cols); double x = (r[0] + r[1]) / 2 - cw / 2.0;
      String k = "C" + Math.round(x); int n = stack.merge(k, 1, Integer::sum) - 1;
      drawShelfCard(g, is, act, (int) Math.round(x + n * cw * 0.55), top + 7, cw, ch, false);
    }
  }
  /** Where a card goes: the span of the sections it was issued to (an Army card: the centre section). */
  double[] place(Epic.Issue is, Side side, EnumMap<Section, double[]> cols) {
    if (is.army || is.secs.isEmpty()) return cols.get(Section.CENTRE);
    double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    for (Flank f : is.secs) { double[] r = cols.get(sectionFor(f, side)); lo = Math.min(lo, Math.min(r[0], r[1])); hi = Math.max(hi, Math.max(r[0], r[1])); }
    return new double[] { lo, hi };
  }
  void drawShelfCard(Graphics2D g, Epic.Issue is, Side side, int x, int y, int w, int h, boolean grey) {
    Card shown = is.card;
    BufferedImage im = CardFaces.image(shown); if (im == null) return;
    if (grey) im = greyCards.computeIfAbsent(shown, k -> {
      BufferedImage src = CardFaces.image(k);
      BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
      new java.awt.image.ColorConvertOp(java.awt.color.ColorSpace.getInstance(java.awt.color.ColorSpace.CS_GRAY), null).filter(src, out);
      return out;
    });
    Composite was = g.getComposite();
    if (grey) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
    g.drawImage(im, x, y, w, h, null);
    g.setComposite(was);
    g.setColor(sideColor(side)); g.fillRect(x, y + h - 4, w, 4);   // whose card
    g.setColor(new Color(0, 0, 0, 120)); g.drawRect(x, y, w - 1, h - 1);
    if (is.inspired && !grey) { g.setFont(new Font("SansSerif", Font.BOLD, 11)); g.setColor(new Color(0xffe18c)); g.drawString("×2", x + w - 18, y + 14); }
    shelfHits.add(new Object[] { new Rectangle(x, y, w, h), shown, grey });
  }
  boolean shelfHover(Point p) {
    for (int i = shelfHits.size() - 1; i >= 0; i--) {
      Object[] o = shelfHits.get(i);
      if (((Rectangle) o[0]).contains(p)) {
        if (!Objects.equals(o[1], shelfKey)) {
          shelfKey = o[1]; hover = null; Magnifier.hide();
          BufferedImage im = CardFaces.image((Card) o[1]);
          Point sp = new Point(p); SwingUtilities.convertPointToScreen(sp, this);
          if (im != null && ccue.ui.CardZoom.enlarge(((Rectangle) o[0]).width)) Magnifier.show(this, o[1], Magnifier.card(im, 300), new Point(sp.x + 20, sp.y - 460));   // Enlarge cards on hover (core v0.205.0)
        }
        return true;
      }
    }
    if (shelfKey != null) { shelfKey = null; Magnifier.hide(); }
    return false;
  }

  /** Record video is on: a red dot and REC at the top left of the battlefield (never in the film itself). */
  void paintRec(Graphics2D g) {
    g.setFont(new Font("SansSerif", Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
    String t = I18n.t("ui.film.rec"); int w = fm.stringWidth(t) + 30;
    g.setColor(new Color(0, 0, 0, 150)); g.fillRoundRect(10, 10, w, 24, 12, 12);
    g.setColor(new Color(0xe53935)); g.fillOval(18, 16, 12, 12);
    g.setColor(Color.WHITE); g.drawString(t, 36, 10 + (24 + fm.getAscent() - fm.getDescent()) / 2);
  }
  /** The rules note for the hex under the pointer: the picked ship's move or battle, or the retreating ship's step, that
   *  the rules refuse there (core RulesNote, cached while the pointer stays on the hex); null otherwise. */
  final ccue.engine.RulesNote.Hover<Game, Piece, Hex> ruleHover = new ccue.engine.RulesNote.Hover<>(RuleNotes.SOURCE);
  String ruleNoteAt(Hex h) {
    Game gm = g(); if (gm == null || h == null || film) return null;
    Decision d = gm.decision(); if (d == null) return null;
    Piece p = null;
    if (d.kind == Kind.RETREAT || d.kind == Kind.EVADE) { if (d.subject > 0 && !d.hexes.contains(h)) p = gm.piece(d.subject); }
    else if (selected != null) { p = gm.piece(selected); Piece there = gm.unitAt(h); if (d.kind == Kind.MOVE && (there != null || gm.leaderAt(h) != null)) p = null; if (d.kind == Kind.COMBAT && (there == null || there.side == p.side)) p = null; }
    return p == null ? null : ruleHover.at(gm, p, RuleNotes.kindNow(gm), h, gm.historySize());
  }
  Rectangle zoomButton(int i) { return new Rectangle(getWidth() - 40, 10 + i * 36, 30, 30); }
  /** Zoom in, out, whole battlefield and the battlefield's own window (core BoardButtons, as CCA and CCN UE). */
  /** Zoom in, out, whole battlefield and the window (core BoardButtons); then the line of sight thread's eye, lit while
   *  it is on (as CCA UE). */
  static final int LOS_BUTTON = 4;
  void paintZoomButtons(Graphics2D g) {
    ccue.ui.BoardButtons.paint(g, getWidth(), ccue.ui.BattlefieldWindow.isOpen(), false);
    if (panel != null) {
      Rectangle r = zoomButton(LOS_BUTTON);
      g.setColor(losMode ? new Color(255, 214, 120, 235) : new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(losMode ? new Color(0xb0402a) : new Color(0x8c7a52)); g.setStroke(new BasicStroke(losMode ? 2.2f : 1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      LosThread.icon(g, r, losMode);
      // the dice tray in a window of its own, lit while it is open (core DiceTrayWindow, as CCN UE)
      Rectangle d = zoomButton(DICE_BUTTON);
      ccue.ui.BoardButtons.lit(g, d, panel.diceTray.isOpen()); ccue.ui.BoardButtons.diceIcon(g, d);   // core v0.138.0
    }
    // then, as Ancients, Medieval and Samurai Battles have them: a comment on the last action for the test report, a photo
    // of the battlefield now (faded once this moment's is taken; "END" on the last), the game's report once it is over
    if (commentButton()) { Rectangle r = zoomButton(COMMENT_BUTTON); ccue.ui.BoardButtons.lit(g, r, false); ccue.ui.BoardButtons.commentIcon(g, r); }
    java.io.File pf = photoFile();
    if (pf != null) {
      Rectangle r = zoomButton(PHOTO_BUTTON); boolean taken = pf.exists();
      ccue.ui.BoardButtons.lit(g, r, false); ccue.ui.BoardButtons.cameraIcon(g, r, taken, pf.getName().endsWith(" end.jpg"));
      if (taken) { g.setColor(new Color(255, 250, 235, 120)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8); }
    }
    if (reportButton()) { Rectangle r = zoomButton(REPORT_BUTTON); ccue.ui.BoardButtons.lit(g, r, false); ccue.ui.BoardButtons.filmIcon(g, r); }
  }
  static final int DICE_BUTTON = 5, COMMENT_BUTTON = 6, PHOTO_BUTTON = 7, REPORT_BUTTON = 8;
  boolean commentButton() { return panel != null && !film && GamePanel.comment != null && g() != null && g().historySize() > 0; }
  java.io.File photoFile() { return panel == null || film || c == null ? null : c.photoFile(); }
  boolean reportButton() { Game gm = g(); return panel != null && !film && gm != null && gm.phase() == Game.Phase.OVER; }


  // ---------------------------------------------------------------- the line of sight thread (core LosThread, as CCA UE)

  /** The tool is on (the eye under the zoom buttons); Esc, a double-click or the button again turns it off. */
  public boolean losMode;
  /** This player's thread, and while it is being drawn. */
  LosThread<Hex> los; boolean losDragging;
  /** Other players' shared threads, by who drew them; each fades after LosThread.SHOWN_MS. */
  final Map<String, LosThread<Hex>> losShared = new LinkedHashMap<>();
  final javax.swing.Timer losTimer = new javax.swing.Timer(250, e -> {
    long now = System.currentTimeMillis(); losShared.values().removeIf(t -> now - t.at > LosThread.SHOWN_MS);
    if (losShared.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  public void setLosMode(boolean on) {
    losMode = on; losDragging = false; if (!on) los = null;
    setCursor(on ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
    if (panel != null) panel.note(I18n.t(on ? "ui.los.on" : "ui.los.off", LosThread.shareKeyName()));
    repaint();
  }
  void losModifiers(MouseEvent e) { if (los != null) los.shared = LosThread.shareDown(e); }
  /** The drag ends: a thread from hex to hex stays shown (and goes to the other players when shared); a click clears it. */
  void losReleased(MouseEvent e) {
    if (los == null) { repaint(); return; }
    Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h;
    losModifiers(e);
    if (los.to == null) los = null;
    else if (los.shared) c.shareLos(los.from, los.to);
    repaint();
  }
  /** Another player's shared thread. */
  public void losFrom(String who, Hex from, Hex to) {
    String k = who == null ? "" : who;
    losShared.remove(k);
    if (from != null && to != null) { losShared.put(k, new LosThread<>(from, to, true, k)); losTimer.start(); }
    repaint();
  }
  void paintLosThreads(Graphics2D g) {
    long now = System.currentTimeMillis();
    for (LosThread<Hex> t : losShared.values()) paintLosThread(g, t, Math.min(1f, (LosThread.SHOWN_MS - (now - t.at)) / 1500f));
    if (los != null) paintLosThread(g, los, 1f);
  }
  void paintLosThread(Graphics2D g, LosThread<Hex> t, float alpha) {
    Game gm = g(); if (gm == null || t.from == null) return;
    Point2D a = centre(t.from), b = t.to == null ? null : centre(t.to);
    Set<Hex> bl = t.to == null ? null : gm.losBlockers(t.from, t.to);
    List<Shape> shapes = new ArrayList<>(); List<Point2D> crosses = new ArrayList<>();
    if (bl != null) for (Hex h : bl) {
      Point2D c0 = centre(h); shapes.add(hexPath(c0, R - 3));
      double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), u = ((c0.getX() - a.getX()) * dx + (c0.getY() - a.getY()) * dy) / (dx * dx + dy * dy);
      crosses.add(new Point2D.Double(a.getX() + u * dx, a.getY() + u * dy));   // an x where the line crosses that hex, nearest its centre
    }
    String label = null;
    if (t.to != null) {
      label = I18n.t(bl == null ? "ui.los.clear" : "ui.los.blocked", Board.distance(t.from, t.to));
      if (t.who != null) label = I18n.t("ui.los.from", t.who) + "\n" + label;
      else if (t.shared) label += "\n" + I18n.t("ui.los.shared");
    }
    LosThread.paint(g, a, b, bl != null, shapes, crosses, hexPath(a, R - 4), b == null ? null : hexPath(b, R - 4), false, label, R, alpha);
  }
  String buttonTip(Point pt) {
    if (zoomButton(0).contains(pt)) return I18n.t("ui.mapTip.zoomIn");
    if (zoomButton(1).contains(pt)) return I18n.t("ui.mapTip.zoomOut");
    if (zoomButton(2).contains(pt)) return I18n.t("ui.mapTip.fit");
    if (zoomButton(3).contains(pt)) return I18n.t(ccue.ui.BattlefieldWindow.isOpen() ? "ui.mapTip.windowBack" : "ui.mapTip.window");
    if (panel != null && zoomButton(LOS_BUTTON).contains(pt)) return I18n.t(losMode ? "ui.mapTip.losOff" : "ui.mapTip.los");
    if (panel != null && zoomButton(DICE_BUTTON).contains(pt)) return I18n.t("ui.mapTip.diceTray");
    if (commentButton() && zoomButton(COMMENT_BUTTON).contains(pt)) return I18n.t("ui.mapTip.comment");
    java.io.File pf = photoFile();
    if (pf != null && zoomButton(PHOTO_BUTTON).contains(pt)) return I18n.t(pf.exists() ? "ui.mapTip.photoTaken" : "ui.mapTip.photo");
    if (reportButton() && zoomButton(REPORT_BUTTON).contains(pt)) return I18n.t("ui.mapTip.video");
    String eb = edgeBannerTip(pt); if (eb != null) return eb;
    return null;
  }
  boolean zoomClick(Point pt) {
    if (panel != null && ccue.ui.BoardButtons.hit(getWidth(), pt, false) == ccue.ui.BoardButtons.WINDOW) { Magnifier.hide(); panel.toggleBattleWindow(); return true; }
    if (panel != null && zoomButton(LOS_BUTTON).contains(pt)) { Magnifier.hide(); setLosMode(!losMode); return true; }
    if (panel != null && zoomButton(DICE_BUTTON).contains(pt)) { Magnifier.hide(); panel.toggleDiceTray(); return true; }
    if (commentButton() && zoomButton(COMMENT_BUTTON).contains(pt)) { Magnifier.hide(); SwingUtilities.invokeLater(GamePanel.comment); return true; }
    if (photoFile() != null && zoomButton(PHOTO_BUTTON).contains(pt)) { Magnifier.hide(); java.io.File f = photoFile(); if (f.exists()) panel.note(I18n.t("ui.photo.taken", f.getName())); else c.takePhoto(); return true; }
    if (reportButton() && zoomButton(REPORT_BUTTON).contains(pt)) { Magnifier.hide(); SwingUtilities.invokeLater(c::gameReport); return true; }
    for (int i = 0; i < 3; i++) if (zoomButton(i).contains(pt)) {
      closeUpCancel();
      if (i == 2) { userZoom = 1; panX = panY = 0; }
      else {
        double old = scale, z = Math.max(1, Math.min(4, userZoom * (i == 0 ? 1.25 : 0.8)));
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0, bx = (cx - ox) / old, by = (cy - oy) / old;
        userZoom = z; layoutView(); panX += cx - (ox + bx * scale); panY += cy - (oy + by * scale);
      }
      layoutView(); Magnifier.hide(); repaint(); return true;
    }
    return false;
  }

  // ---------------------------------------------------------------- painting

  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(FRAME); g.fillRect(0, 0, getWidth(), getHeight());
    if (g() == null) { g.dispose(); return; }
    if (panel != null) panel.positionBubble();   // the choices beside the unit follow a zoom or a pan
    trackTurn();
    layoutView();
    hitLive = panel != null && !film;   // the pieces as drawn, for clicks (core PieceHit): the live battlefield only
    if (hitLive) { try { hitBase = g.getTransform().createInverse(); } catch (java.awt.geom.NoninvertibleTransformException ex) { hitLive = false; } }
    g.translate(ox, oy); g.scale(scale, scale);
    if (tilting()) { paintTilted(g); g.dispose(); paintScreenLayer(g0); return; }
    paintBoard(g);
    if (ViewOptions.on(Opt.EDGE_BANNERS)) paintEdgeBanners(g);
    paintHighlights(g);
    paintStillToMove(g); paintOrderSwap(g);
    if (ViewOptions.on(Opt.ARROWS)) paintArrows(g);
    paintPieces(g);
    paintLosses(g);
    paintLabels(g);
    if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(g);
    if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(g);
    for (CombatAnim a : anims) a.paint(g, R);
    paintRetreatLabels(g);
    paintCombatWindow(g);
    if (panel != null && !film) plays.paint(g);   // the cards played (core CardLanding)
    if (panel != null && !film) paintLosThreads(g);   // last: the line of sight on top (core standard, Mark 17 Dec 2026)
    g.dispose();
    paintScreenLayer(g0);
  }
  void paintScreenLayer(Graphics g0) {
    Graphics2D sg = (Graphics2D) g0.create();   // pinned aids at screen scale, always readable
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    paintShelf(sg);
    paintAids(sg);
    if (panel != null && !film) paintZoomButtons(sg);   // not on the scenario browser's preview
    if (manualDrag != null && manualDragAt != null && g() != null) {   // Manual: the piece being dragged, under the pointer
      Piece p = g().piece(manualDrag); int r = (int) Math.max(14, 26 * scale);
      sg.setColor(new Color(255, 215, 90, 150)); sg.fillOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setColor(Color.BLACK); sg.setStroke(new BasicStroke(2f)); sg.drawOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setFont(new Font("SansSerif", Font.BOLD, 11)); String t = I18n.piece(g(), p); sg.drawString(t, manualDragAt.x - sg.getFontMetrics().stringWidth(t) / 2, manualDragAt.y + r + 13);
    }
    rulesStrip = null;
    if (panel != null && !film && g() != null && g().anyManual()) {   // the mode shown: Manual (core RulesOff: red edge and strip)
      StringBuilder why = new StringBuilder();
      for (Side s0 : Side.values()) if (g().manual(s0) && g().supervised(s0)) { why.append(I18n.t("ui.manual.supervised")); break; }
      rulesStrip = ccue.ui.RulesOff.paint(sg, getWidth(), getHeight(), I18n.t("ui.rulesOff.strip"), why.length() == 0 ? null : why.toString());
    }
    if (panel != null && !film && c.recorder() != null && c.recorder().recording()) paintRec(sg);
    sg.dispose();
  }

  // ---------------------------------------------------------------- the tilted battlefield (core TiltView, as CCA UE)

  /** The tilted view's camera and board pictures. */
  final TiltView tilt = new TiltView();
  /** Drawing tilted now: the option is on, in a game window (never the scenario browser's preview or a film). */
  boolean tilting() { return g() != null && ccue.ui.PieceSizes.tiltFor(ViewOptions.pieces().name()) && (tiltPreview || panel != null && !film && ViewOptions.on(Opt.TILT)); }   // Blocks, Figures and One block; Labels always flat (core PieceSizes.tiltFor, v0.237.0)
  /** A scenario browser preview drawn tilted (its own choice, whatever the battlefield's setting; as CCA UE). */
  boolean tiltPreview;
  double viewW() { if (!tilting()) return boardW(); tiltSetup(); return tilt.width(); }
  double viewH() { if (!tilting()) return boardH(); tiltSetup(); return tilt.height(); }
  void tiltSetup() { tilt.setup(boardW(), boardH(), R * 1.3, R); }
  /** A point on this canvas, in board units (on the board's plane when tilted). */
  Point2D toBoard(double sx, double sy) {
    double x = (sx - ox) / scale, y = (sy - oy) / scale;
    if (!tilting()) return new Point2D.Double(x, y);
    tiltSetup(); return tilt.toBoard(x, y);
  }
  /** Side s's pieces on the battlefield as rectangles on the screen (a hex across each), for placing the hand's window
   *  where it hides the fewest (core HandWin.Host.ownPieces, v0.248.0), with the battlefield turned as it will be shown
   *  (asFlipped: hot seat turns it for the side to play just after the deal; core v0.249.0). */
  List<Rectangle> ownPieces(Side s, boolean asFlipped) {
    List<Rectangle> out = new ArrayList<>(); Game gm = g();
    if (gm == null || s == null || !isShowing() || scale <= 0) return out;
    Point on = getLocationOnScreen(); boolean was = flipped; flipped = asFlipped;
    try { for (Piece p : gm.pieces()) {
      if (p.side != s || p.hex == null || p.gone) continue;
      Point2D c = centre(p.hex), t = toScreen(c.getX(), c.getY()); double r = R * scaleAt(c);
      out.add(new Rectangle((int) Math.round(on.x + t.getX() - r), (int) Math.round(on.y + t.getY() - r), (int) Math.round(2 * r), (int) Math.round(2 * r)));
    } } finally { flipped = was; }
    return out;
  }
  /** A point in board units, on this canvas. */
  Point2D toScreen(double bx, double by) {
    if (tilting()) { tiltSetup(); Point2D t = tilt.toTilt(bx, by); bx = t.getX(); by = t.getY(); }
    return new Point2D.Double(ox + bx * scale, oy + by * scale);
  }
  /** How many screen pixels one board unit is at this board point. */
  double scaleAt(Point2D b) { if (!tilting()) return scale; tiltSetup(); return scale * tilt.scaleAt(b.getX(), b.getY()); }
  /** A click, in board units, on the upright pieces drawn at board point a (the inverse of what paintPieces draws). */
  Point2D toBoardUpright(double sx, double sy, Point2D a) {
    if (!tilting()) return toBoard(sx, sy);
    tiltSetup(); return tilt.toBoardUpright((sx - ox) / scale, (sy - oy) / scale, a);
  }
  /** A screen point is on this box (board units) as drawn: lying flat, or standing up at its centre when tilted. */
  boolean hitsUpright(Rectangle2D r, double sx, double sy) {
    if (r == null) return false;
    return r.contains(toBoardUpright(sx, sy, new Point2D.Double(r.getCenterX(), r.getCenterY())));
  }
  /** What the board picture shows that can change: the scenario, the side the board is seen from, the ramparts. */
  Object layerKey() {
    Game gm = g(); int ramp = 0;
    for (Hex h : gm.board.allHexes()) if (gm.board.hasRamparts(h)) ramp = ramp * 31 + h.hashCode();
    return Arrays.asList(System.identityHashCode(gm.scenario), flipped, boardW(), boardH(), ramp, boardArt() == null, ViewOptions.on(Opt.EDGE_BANNERS));
  }
  /**
   * The battlefield tilted (as CCA UE): g is in tilt units. The board picture comes warped from TiltView; what lies on the
   * board is drawn through a PLANE ProjectingGraphics; the ships stand up (paintPieces); what is held up to the player
   * (signs, dice, the combat window, animations) is drawn UPRIGHT; the line of sight last, lying on the board.
   */
  void paintTilted(Graphics2D g) {
    tiltSetup();
    Rectangle2D view = new Rectangle2D.Double(-ox / scale, -oy / scale, getWidth() / scale, getHeight() / scale);
    tilt.paintBoard(g, layerKey(), this::paintBoard, -R, -R, boardW() + R, boardH() + R, view, this::repaint);
    ccue.ui.ProjectingGraphics pg = new ccue.ui.ProjectingGraphics((Graphics2D) g.create(), tilt, ccue.ui.ProjectingGraphics.Mode.PLANE);
    try {
      if (ViewOptions.on(Opt.EDGE_BANNERS)) paintEdgeBanners(pg);
      paintHighlights(pg);
      paintStillToMove(pg); paintOrderSwap(pg);
      if (ViewOptions.on(Opt.ARROWS)) paintArrows(pg);
      paintLabels(pg);
    } finally { pg.dispose(); }
    paintPieces(g);
    ccue.ui.ProjectingGraphics ug = new ccue.ui.ProjectingGraphics((Graphics2D) g.create(), tilt, ccue.ui.ProjectingGraphics.Mode.UPRIGHT);
    try {
      paintLosses(ug);
      if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(ug);
      if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(ug);
      for (CombatAnim a : anims) a.paint(ug, R);
      paintRetreatLabels(ug);
      paintCombatWindow(ug);
      if (panel != null && !film) plays.paint(ug);
    } finally { ug.dispose(); }
    if (panel != null && !film) {   // uppermost, lying on the board (core standard "The line of sight on top")
      ccue.ui.ProjectingGraphics lg = new ccue.ui.ProjectingGraphics((Graphics2D) g.create(), tilt, ccue.ui.ProjectingGraphics.Mode.PLANE);
      try { paintLosThreads(lg); } finally { lg.dispose(); }
    }
  }

  void trackTurn() {
    Game gm = g();
    if (gm.turn() != turnSeen) {
      turnSeen = gm.turn(); turnStart.clear();
      for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) turnStart.put(p.id, p.hex);
      selected = null;
    }
  }

  Color sideColor(Side s) {
    Game gm = g();
    if (gm == null) return s == Side.BOTTOM ? new Color(0x77777a) : new Color(0x7a4f33);
    return colour(gm.scenario.colour.get(s));
  }

  void paintBoard(Graphics2D g) {
    Game gm = g(); Board b = gm.board;
    for (Side sd : Side.values()) {   // army names on the board's edges (core EdgeBands, v0.127.0): the army whose baseline each band borders
      boolean top = (sd == Side.TOP) != flipped;
      double y = top ? 0 : boardH() - BAND;
      if (!ViewOptions.on(Opt.EDGE_BANNERS)) ccue.ui.EdgeBands.band(g, new Rectangle2D.Double(0, y, boardW(), BAND), I18n.side(gm, sd), sideColor(sd));
      else {   // banners along the edge: the band tinted, the name on a plate at its left end (core EdgeBands.plate, as CCN UE)
        ccue.ui.EdgeBands.band(g, new Rectangle2D.Double(0, y, boardW(), BAND), null, sideColor(sd));
        ccue.ui.EdgeBands.plate(g, R * 0.12, y + BAND / 2, BAND * 0.78, I18n.side(gm, sd), sideColor(sd).darker(), false);
      }
    }
    BufferedImage art = boardArt();
    if (art != null) {
      AffineTransform at = new AffineTransform();
      if (flipped) { at.translate(boardW(), boardH() - BAND); at.rotate(Math.PI); } else at.translate(0, BAND);
      at.scale(artW() * S / art.getWidth(), artH() * S / art.getHeight());
      g.drawImage(art, at, null);
    } else {
      g.setColor(new Color(0xd8c48a)); g.fill(new Rectangle2D.Double(0, BAND, boardW(), artH() * S));
      g.setColor(new Color(0x8a7a50)); g.setStroke(new BasicStroke(1.5f));
      for (Hex h : b.allHexes()) g.draw(hexPath(centre(h), R));
    }
    Scenario sc = gm.scenario;
    for (Hex h : b.allHexes()) {
      Terrain t = b.terrain(h);
      String[] rt = sc.riverTiles.get(h);
      if (rt != null) tile(g, h, rt[0] + ".png", Integer.parseInt(rt[1]));
      else if (t == Terrain.WATER) tile(g, h, "water.png", 0);
      String base = tileFor(t);
      if (base != null) tile(g, h, base, 0);
      if (t == Terrain.BRIDGE) tile(g, h, "bridge01-trasp.png", rt == null ? 0 : Integer.parseInt(rt[1]));
      String[] ot = sc.tiles.get(h);
      if (ot != null && (!ot[0].startsWith("rampart") || b.hasRamparts(h))) tile(g, h, ot[0] + ".png", Integer.parseInt(ot[1]));   // a torn-down rampart is gone (223)
      else if (b.hasRamparts(h)) paintRampartSides(g, h);
    }
  }
  /**
   * Victory Banners along the board's edge (option; core EdgeBanners, standard "Victory Banners along the board's edge",
   * as CCN UE): in the margin between each side's home row of hexes and the table's edge, in the notch after each hex, in
   * the order won: the block of each enemy ship sunk (its strength in a badge, sub-option) or admiral lost, the side's
   * banner for any other; then the objective banners held now, with the hourglass.
   */
  /** The edge banners' cells as last drawn (board units) and whose they are: a click on one opens that side's banner
   *  track (core EdgeBanners.at, standard "Victory Banners along the board's edge", v0.138.0). */
  final List<Rectangle2D> edgeCells = new ArrayList<>(); final List<Side> edgeSides = new ArrayList<>();
  boolean edgeBannerClick(Point pt) {
    if (panel == null || !ViewOptions.on(Opt.EDGE_BANNERS) || edgeCells.isEmpty()) return false;
    Point2D b = toBoard(pt.getX(), pt.getY()); if (b == null) return false;
    int i = ccue.ui.EdgeBanners.at(edgeCells, b.getX(), b.getY());
    if (i < 0) return false;
    Magnifier.hide(); NepBannerTrack.toggle(this, panel, edgeSides.get(i)); return true;
  }
  /** An edge banner's hover: what won it and in which turn (as the banner track says it). */
  String edgeBannerTip(Point pt) {
    if (panel == null || !ViewOptions.on(Opt.EDGE_BANNERS) || edgeCells.isEmpty()) return null;
    Point2D b = toBoard(pt.getX(), pt.getY()); if (b == null) return null;
    int i = ccue.ui.EdgeBanners.at(edgeCells, b.getX(), b.getY());
    if (i < 0) return null;
    Side sd = edgeSides.get(i); int k = 0; for (int j = 0; j < i; j++) if (edgeSides.get(j) == sd) k++;
    NepBannerTrack t = new NepBannerTrack(panel, sd);
    List<ccue.ui.BannerTrack.Slot> l = new ArrayList<>(t.won()); l.addAll(t.held());
    if (k >= l.size()) return null;
    ccue.ui.BannerTrack.Slot sl = l.get(k);
    return sl.under == null ? sl.tip : sl.tip + " (" + sl.under + ")";
  }
  void paintEdgeBanners(Graphics2D g) {
    Game gm = g(); if (gm == null) return;
    edgeCells.clear(); edgeSides.clear();
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { double y = centre(h).getY(); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    List<Double> topX = new ArrayList<>(), botX = new ArrayList<>();
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); if (Math.abs(c.getY() - minY) < 1) topX.add(c.getX()); if (Math.abs(c.getY() - maxY) < 1) botX.add(c.getX()); }
    Collections.sort(topX); Collections.sort(botX);
    for (Side sd : Side.values()) {
      List<ccue.engine.Msg> won = gm.bannerLog(sd);
      int held = Math.max(0, gm.banners(sd) - won.size());
      if (won.isEmpty() && held == 0) continue;
      boolean bottom = (sd == Side.BOTTOM) != flipped;
      List<Double> ax = bottom ? botX : topX;
      double apex = bottom ? maxY + R / 2 : minY - R / 2, edge = bottom ? boardH() : 0;
      ccue.ui.EdgeBanners.Layout lay = ccue.ui.EdgeBanners.layout(ax, apex, edge, Math.max(gm.bannersNeeded(sd), won.size() + held), R);
      if (lay == null) continue;
      BufferedImage vb = bannerImage(gm, sd);
      Font f = lay.badgeFont();
      for (int i = 0; i < won.size() + held; i++) {
        Rectangle2D r = lay.cell(i); edgeCells.add(r); edgeSides.add(sd);
        if (i >= won.size()) { ccue.ui.EdgeBanners.objective(g, null, vb, r, true); continue; }
        ccue.engine.Msg m = won.get(i);
        Piece p = null;
        if (m != null && "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof ccue.engine.Msg.P) try { p = gm.piece(((ccue.engine.Msg.P) m.args[0]).id); } catch (RuntimeException e) { p = null; }
        BufferedImage im = p == null ? vb : art(p);
        if (im == null) continue;
        double k = Math.min(r.getWidth() / im.getWidth(), r.getHeight() / im.getHeight()) * (p == null ? 0.62 : 1), w = im.getWidth() * k, h = im.getHeight() * k;
        g.drawImage(im, (int) Math.round(r.getCenterX() - w / 2), (int) Math.round(r.getCenterY() - h / 2), (int) Math.round(w), (int) Math.round(h), null);
        if (p != null && !p.isLeader() && ViewOptions.on(Opt.EDGE_BANNER_STRENGTH)) {
          ccue.ui.BannerTrack.badge(g, String.valueOf(gm.bannerStrength(p)), r.getBounds(), f, numeralView());   // as the board shows it (core v0.197.0)
        }
      }
    }
  }
  /** A terrain tile (130 × 150, pointy-topped) on a hex, turned k × 60° clockwise (half a turn more on a turned board). */
  void tile(Graphics2D g, Hex h, String file, int k) {
    BufferedImage im = Art.get(file);
    if (im == null) im = Art.get(file.replace('_', ' '));   // scenario names carry '_' for spaces ("Rampart_Inner")
    if (im == null) return;
    Point2D p = centre(h);
    Graphics2D g2 = (Graphics2D) g.create();
    int rot = Math.floorMod(k + (flipped ? 3 : 0), 6);
    if (rot != 0) g2.rotate(rot * Math.PI / 3, p.getX(), p.getY());
    double w = SQ3 * R * 1.005, hh = 2 * R * 1.005;   // the art's hex is a hair smaller than the board's
    if (im.getWidth() != 130) { w = im.getWidth() * S; hh = im.getHeight() * S; }   // laager, baggage: a block on the hex
    g2.drawImage(im, (int) Math.round(p.getX() - w / 2), (int) Math.round(p.getY() - hh / 2), (int) Math.round(w), (int) Math.round(hh), null);
    g2.dispose();
  }
  static String tileFor(Terrain t) {
    switch (t) {
      case HILL: return "terrain-hill.png"; case FOREST: return "woods.png"; case BROKEN: return "terrain-brokenground.png"; case MARSH: return "marsh.png";
      case CAMP: return "camp.png"; case BUILDINGS: return "buildings.png"; case LAAGER: return "laager.png"; case BAGGAGE: return "baggage.png";
      default: return null;
    }
  }
  /** Ramparts without a tile of their own: an earth bank along each fortified hexside. */
  void paintRampartSides(Graphics2D g, Hex h) {
    Board b = g().board; Point2D p = centre(h);
    for (Hex n : b.ramparts(h)) {
      Point2D q = centre(n);
      double a = Math.atan2(q.getY() - p.getY(), q.getX() - p.getX()), rr = R - 8;
      Point2D c1 = new Point2D.Double(p.getX() + rr * Math.cos(a - Math.PI / 6), p.getY() + rr * Math.sin(a - Math.PI / 6));
      Point2D c2 = new Point2D.Double(p.getX() + rr * Math.cos(a + Math.PI / 6), p.getY() + rr * Math.sin(a + Math.PI / 6));
      g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(110, 60, 30, 230)); g.draw(new Line2D.Double(c1, c2));
      g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(176, 120, 70)); g.draw(new Line2D.Double(c1, c2));
    }
  }

  /** Place names, drawn above the pieces along the hex's lower edge. */
  void paintLabels(Graphics2D g) {
    if (!ViewOptions.on(Opt.PLACE_LABELS)) return;
    Game gm = g(); Board b = gm.board;
    g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 14)); g.setColor(new Color(0x2a1d0a));
    for (Hex h : b.allHexes()) {
      String l = b.label(h); if (l == null || l.isEmpty()) continue;
      Point2D p = centre(h);
      drawCentred(g, I18n.text().scenarioText(gm, "label." + h, l), p.getX(), p.getY() + R * 0.92, 3);
    }
  }

  /** Movement signs (core standards, MoveSigns; as CCA): while a picked ship's reachable hexes show, each carries at its
   *  upper right a Stop sign where the move ends (a shoal) and a No Battle sign where it could not battle after moving there. */
  void paintMoveSigns(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.MOVE || selected == null || film || !c.canActOn(d) || (panel != null && !panel.tourHexes().isEmpty())) return;
    Piece p = g().piece(selected);
    if (p == null) return;
    for (Map.Entry<Hex, Integer> e : g().destinations(p).entrySet()) {
      if (e.getValue() == 0) continue;
      boolean[] s = g().moveSigns(p, e.getKey(), e.getValue());
      if (!s[0] && !s[1]) continue;
      Point2D ct = centre(e.getKey());
      ccue.ui.MoveSigns.paint(g, ct.getX(), ct.getY(), R, s[0], s[1]);
    }
  }
  /** A film's battlefield tour: the hexes its stop lights (FilmTour), or null. */
  public List<Hex> filmLit;
  /** The lit retreat hexes' labels (how far, or Stay), drawn over the pieces (core HexLabel). */
  final Map<Hex, String> retreatLabels = new LinkedHashMap<>();
  void paintRetreatLabels(Graphics2D g) {
    for (Map.Entry<Hex, String> e : retreatLabels.entrySet()) { Point2D ct = centre(e.getKey()); ccue.ui.HexLabel.paint(g, ct.getX(), ct.getY() - R * 0.80, R * 0.40, null, e.getValue(), null); }
    paintForced(g);
  }
  /** A forced retreat being announced: {ship id, its way (hexes), from, until (clock)}; null when none. */
  Object[] forced;
  static final int FORCED_MS = 1500;
  /** When the blocks now lifting away have gone (a forced retreat's notice waits for them). */
  long lossesUntil() { long u = 0; for (Object[] o : losses) u = Math.max(u, (Long) o[3] + LOSS_MS); return u; }
  /** The forced-retreat notice (as Ancients UE): the ship ringed, its one way drawn, its end hex lit, and the words over it. */
  void paintForced(Graphics2D g) {
    Object[] f = forced; if (f == null || g() == null) return;
    long now = ccue.show.Clock.now(); if (now > (Long) f[3]) { forced = null; return; }
    if (now < (Long) f[2]) { repaint(); return; }
    @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) f[1]; if (way == null || way.size() < 2) return;
    Piece p = g().piece((Integer) f[0]);
    Hex end = way.get(way.size() - 1), from = way.get(0);
    Path2D hp = hexPath(centre(end), R - 3);
    g.setColor(new Color(255, 160, 40, 150)); g.fill(hp); g.setColor(new Color(255, 160, 40).darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    Path2D line = new Path2D.Double(); Point2D p0 = centre(from); line.moveTo(p0.getX(), p0.getY());
    for (int k = 1; k < way.size(); k++) { Point2D q = centre(way.get(k)); line.lineTo(q.getX(), q.getY()); }
    g.setColor(new Color(120, 60, 0, 220)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
    g.setColor(new Color(255, 230, 90, 230)); g.setStroke(new BasicStroke(4f)); g.draw(hexPath(p0, R - 5));
    ccue.ui.HexLabel.paint(g, p0.getX(), p0.getY() - R * 0.80, R * 0.40, null, I18n.t("ui.board.forcedRetreat", I18n.piece(g(), p), way.size() - 1), null);
    repaint();
  }
  void paintHighlights(Graphics2D g) {
    retreatLabels.clear();
    List<Hex> tour = filmLit != null ? filmLit : panel == null ? Collections.emptyList() : panel.tourHexes();
    if (!tour.isEmpty()) {
      for (Hex h : tour) {
        Path2D hp = hexPath(centre(h), R - 3);
        ccue.ui.TourHighlight.light(g, hp);   // medium blue (core standard "Tour and tutorial highlights are medium blue")
      }
      return;
    }
    paintStates(g);
    Decision d = g().decision(); if (d == null) return;
    boolean mine = c.canActOn(d);
    Color col = null;
    List<Hex> hs = new ArrayList<>();
    if (d.kind == Kind.MOVE && mine && selected == null && d.canDecline && d.subject > 0) selected = d.subject;   // after a Diekplus: the ship going on
    if ((d.kind == Kind.MOVE) && selected != null && mine) {
      Piece sp = g().piece(selected);
      if (strikeTarget != null) { paintHexes(g, strikeApproaches(sp), new Color(255, 160, 40, 130)); paintHexes(g, Collections.singletonList(strikeTarget), new Color(230, 60, 40, 150)); }
      else {
        Set<Hex> strike = new LinkedHashSet<>(g().ramOptions(sp).keySet()); strike.addAll(g().diekOptions(sp).keySet());
        paintHexes(g, new ArrayList<>(strike), new Color(230, 60, 40, 120));   // enemy ships it can ram or Diekplus
        hs.addAll(g().destinations(sp).keySet()); col = new Color(80, 200, 90, 110);
      }
    }
    else if (d.kind == Kind.COMBAT && selected != null && mine) { hs.addAll(g().targets(g().piece(selected))); col = new Color(230, 60, 40, 120); }
    else if (d.kind == Kind.SOLO_FIRST_STRIKE && selected != null && mine) { hs.addAll(soloFsTargets(g(), g().piece(selected))); col = new Color(230, 60, 40, 120); }
    else if (!d.hexes.isEmpty() && mine) {
      hs.addAll(d.hexes);
      // core "Point-and-click retreats": each lit hex labelled with how far the ship goes, in the hex labels' look
      Piece rp = d.subject > 0 ? g().piece(d.subject) : null;
      if ((d.kind == Kind.RETREAT || d.kind == Kind.EVADE || d.kind == Kind.LEADER_RETREAT) && rp != null && rp.hex != null)
        for (Hex h : d.hexes) retreatLabels.put(h, h.equals(rp.hex) ? I18n.t("ui.board.stay") : I18n.t("ui.board.retreatHexes", Board.distance(rp.hex, h)));
      col = d.kind == Kind.RETREAT || d.kind == Kind.EVADE || d.kind == Kind.LEADER_RETREAT ? new Color(255, 160, 40, 130) : d.kind == Kind.BONUS_ATTACK ? new Color(230, 60, 40, 120) : new Color(80, 200, 90, 110);
    }
    if (col != null) for (Hex h : hs) {
      Path2D hp = hexPath(centre(h), R - 3);
      g.setColor(col); g.fill(hp);
      g.setColor(col.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    }
    if (d.subject > 0) {   // the unit the decision is about (the retreating unit, the defender…)
      Piece s = g().piece(d.subject);
      if (s.hex != null) { g.setColor(new Color(255, 230, 90, 220)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 6 }, 0)); g.draw(hexPath(centre(s.hex), R - 5)); }
    }
    if (hover != null) { g.setColor(new Color(255, 255, 255, 120)); g.setStroke(new BasicStroke(3f)); g.draw(hexPath(centre(hover), R - 2)); }
  }

  private void paintHexes(Graphics2D g, List<Hex> hs, Color col) {
    for (Hex h : hs) { Path2D hp = hexPath(centre(h), R - 3); g.setColor(col); g.fill(hp); g.setColor(col.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp); }
  }
  /** The hexes the selected ship can strike the picked enemy from. */
  private List<Hex> strikeApproaches(Piece p) {
    Map<Hex, List<Hex>> o = strikeDiek ? g().diekOptions(p) : g().ramOptions(p);
    return o.getOrDefault(strikeTarget, Collections.emptyList());
  }
  /** Ram or Diekplus the enemy ship at t: the hex to strike from is asked for when there is more than one. */
  private void strike(int id, Hex t, boolean diek) {
    List<Hex> from = (diek ? g().diekOptions(g().piece(id)) : g().ramOptions(g().piece(id))).get(t);
    if (from == null || from.isEmpty()) return;
    if (from.size() == 1) { sendStrike(id, from.get(0), t, diek); return; }
    strikeTarget = t; strikeDiek = diek;
    panel.flash(I18n.t("ui.panel.pickApproach")); repaint();
  }
  private void sendStrike(int id, Hex from, Hex t, boolean diek) {
    strikeTarget = null; selected = null;
    act(new Action(diek ? Action.Type.DIEKPLUS : Action.Type.RAM, String.valueOf(id), from.toString(), t.toString()));
    Decision nd = g().decision();
    if (nd != null && nd.kind == Kind.MOVE && nd.canDecline && nd.subject == id) selected = id;   // goes on after the Diekplus
    repaint();
  }

  void paintArrows(Graphics2D g) {
    Game gm = g();
    for (Piece p : gm.pieces()) {
      Hex s = turnStart.get(p.id);
      if (p.gone || p.hex == null || s == null || s.equals(p.hex) || p.side != gm.active() || moving.containsKey(p.id)) continue;
      if (p.isLeader() && gm.unitAt(p.hex) != null && s.equals(turnStart.get(gm.unitAt(p.hex).id))) continue;
      Color sc = sideColor(p.side);
      drawArrow(g, trailPoints(gm, p, s, p.hex), new Color(sc.getRed(), sc.getGreen(), sc.getBlue(), 90), 5);   // hex by hex along the way it went
    }
  }
  /** An arrow along a route of hex centres: the line from just past the first to short of the last, the head on the last
   *  step (as CCN UE: movement arrows follow the way the piece went, hex by hex). */
  static void drawArrow(Graphics2D g, List<Point2D> pts, Color col, float w) {
    if (pts.size() < 2) return;
    if (pts.size() == 2) { drawArrow(g, pts.get(0), pts.get(1), col, w); return; }
    Point2D a = pts.get(0), a1 = pts.get(1), y = pts.get(pts.size() - 2), b = pts.get(pts.size() - 1);
    double sx = a1.getX() - a.getX(), sy = a1.getY() - a.getY(), sl = Math.hypot(sx, sy);
    double dx = b.getX() - y.getX(), dy = b.getY() - y.getY(), len = Math.hypot(dx, dy);
    if (sl < 1 || len < 1) return;
    double ux = dx / len, uy = dy / len, end = len - 34;
    double bx = y.getX() + ux * end, by = y.getY() + uy * end;
    Path2D line = new Path2D.Double();
    line.moveTo(a.getX() + sx / sl * 20, a.getY() + sy / sl * 20);
    for (int i = 1; i < pts.size() - 1; i++) line.lineTo(pts.get(i).getX(), pts.get(i).getY());
    line.lineTo(bx - ux * 10, by - uy * 10);
    g.setColor(col); g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(line);
    Path2D head = new Path2D.Double();
    double hs = Math.max(6, w * 1.6);
    head.moveTo(bx + ux * hs, by + uy * hs); head.lineTo(bx - ux * hs - uy * hs, by - uy * hs + ux * hs); head.lineTo(bx - ux * hs + uy * hs, by - uy * hs - ux * hs); head.closePath();
    g.fill(head);
  }
  static void drawArrow(Graphics2D g, Point2D a, Point2D b, Color col, float w) {
    double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), len = Math.hypot(dx, dy);
    if (len < 1) return;
    double ux = dx / len, uy = dy / len, end = len - 34;
    double bx = a.getX() + ux * end, by = a.getY() + uy * end;
    g.setColor(col); g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(a.getX() + ux * 20, a.getY() + uy * 20, bx - ux * 10, by - uy * 10));
    Path2D head = new Path2D.Double();
    double hs = Math.max(6, w * 1.6);
    head.moveTo(bx + ux * hs, by + uy * hs); head.lineTo(bx - ux * hs - uy * hs, by - uy * hs + ux * hs); head.lineTo(bx - ux * hs + uy * hs, by - uy * hs - ux * hs); head.closePath();
    g.fill(head);
  }

  // ---------------------------------------------------------------- blocks

  /** The block picture of a piece (its sticker on a block of its army's colour). */
  static BufferedImage art(Piece p) { BufferedImage im = Art.get(p.art + ".png"); return im; }
  /** Figures view: the unit's figures cut out of its sticker (made 2x the sticker's size, see tools/fig), or null. */
  static BufferedImage figArt(Piece p) {
    return p.isLeader() || !ViewOptions.on(Opt.FIGURES) ? null : Art.get("fig_" + p.art + ".png");
  }
  static boolean figures() { return ViewOptions.on(Opt.FIGURES); }
  /** Figures stand a little larger than the picture on the block, and spread wider than blocks. */
  static final double FIG_SIZE = 1.18, FIG_SPREAD_X = 1.30, FIG_SPREAD_Y = 1.20;
  private static final Map<String, Color> frameColours = new HashMap<>();
  /** The colour of an army's blocks, read off the sticker's frame (left edge, half way down). */
  Color armyColour(Piece p) {
    return frameColours.computeIfAbsent(p.art, k -> {
      BufferedImage im = Art.get(k + ".png");
      if (im == null) return sideColor(p.side);
      int y = im.getHeight() / 2; long r = 0, gg = 0, b = 0; int n = 0;
      for (int x = 1; x < Math.max(2, im.getWidth() / 30); x++) { int c = im.getRGB(x, y); if ((c >>> 24) < 128) continue; r += (c >> 16) & 255; gg += (c >> 8) & 255; b += c & 255; n++; }
      return n == 0 ? sideColor(p.side) : new Color((int) (r / n), (int) (gg / n), (int) (b / n));
    });
  }
  /** Foot units stand two up (two files side by side); mounted units, chariots and elephants in one file. */
  static boolean twoUp(Piece u) { return u.kind.foot && u.blocks >= 2; }
  static final double FILE_DX = 0.27, FILE_DY = 0.21, TWO_UP_GAP = 0.98;
  /** The size (board units) a unit's blocks are drawn at: the art's own proportions, smaller if the formation would
   *  not fit the hex. */
  static double blockScale(Piece u, BufferedImage im) {
    int n = Math.max(1, Math.min(u.blocks, 6)); boolean two = twoUp(u);
    int deep = two ? (n + 1) / 2 : n;
    double across = two ? 1 + TWO_UP_GAP : 1;
    double w = im.getWidth() * (across + (deep - 1) * FILE_DX), max = R * 1.70;
    return Math.min(BLOCK, max / w);
  }
  /** The Blocks view (core FlatBlocks, standards "Flat Blocks layout", core v0.241.0; the nearest match to Mark's
   *  approved sheets, 1 Jan 2027): each block at its true size, the ship's face SHIP_MM wide (as on the tilted board), its
   *  top and right side drawn DEPTH_MM/2 back at 30 degrees; a ship as Ancients' wide blocks (elephant, chariot, cavalry):
   *  one file, each block behind stepped up and to the right, spread as far as the hex allows (a little over its edge at
   *  most), the admiral behind on the left, the group centred in the hex. */
  static final double BLOCK_DX_MM = BoardCanvas.DEPTH_MM / 2.0 * Math.cos(Math.toRadians(30)), BLOCK_DY_MM = BoardCanvas.DEPTH_MM / 2.0 * Math.sin(Math.toRadians(30));
  static final ccue.ui.FlatBlocks FLAT = new ccue.ui.FlatBlocks(flatSpec());
  static ccue.ui.FlatBlocks.Spec flatSpec() {
    ccue.ui.FlatBlocks.Spec s = new ccue.ui.FlatBlocks.Spec();
    s.hexMm = HEX_MM;
    s.stepXmm = 0; s.stepYmm = 0; s.stepXshare = FILE_DX; s.stepYshare = FILE_DY;
    s.kMax = 2.1; s.kMaxMounted = 2.1; s.fit = true; s.fitMarginMm = -2.5;   // up to about 3 mm over the hex's edge (Mark, One block rules)
    s.centreGroup = true;
    s.leaderFollowsSpread = false; s.leaderFileX = 0.60; s.leaderFileY = 0.30;   // left of the front block, up: most of his face shows (as the tilted Blocks view)
    return s;
  }
  /** A block's face in the Blocks view (mm): a ship SHIP_MM wide, an admiral LEADER_MM wide, the art's own proportions. */
  static double[] faceMm(BufferedImage im, boolean leader) {
    double w = leader ? LEADER_MM : SHIP_MM;
    return new double[] { w, im == null ? w * (leader ? 1.28 : 0.5) : w * im.getHeight() / im.getWidth() };
  }
  /** The Blocks view's layout of u's hex (mm from the hex centre, picture centres: face plus drawn side), or null. */
  ccue.ui.FlatBlocks.Layout flatLayout(Piece u) {
    if (u == null) return null;
    double[] f = faceMm(art(u), false);
    ccue.ui.FlatBlocks.Ask a = new ccue.ui.FlatBlocks.Ask();
    a.n = Math.max(1, Math.min(u.blocks, 6)); a.faceW = f[0]; a.sideX = BLOCK_DX_MM; a.picW = f[0] + BLOCK_DX_MM; a.picH = f[1] + BLOCK_DY_MM; a.clear = 0.2;
    a.twoUp = false; a.mounted = true;   // one file, as Ancients' wide blocks
    Piece l = u.hex == null || g() == null ? null : g().leaderAt(u.hex);
    if (l != null) { double[] lf = faceMm(art(l), true); a.leaderW = lf[0] + BLOCK_DX_MM; a.leaderH = lf[1] + BLOCK_DY_MM; }
    ccue.ui.FlatBlocks.Layout out = FLAT.solve(a);
    if (out.leader == null) return out;
    double lx = out.leader[0], ly = out.leader[1];   // the admiral no more than about 3 mm over the hex's edge: down and right, behind the blocks
    for (int i = 0; i < 80 && !FLAT.inside(lx, ly, a.leaderW / 2, a.leaderH / 2, -LEADER_OVER_MM); i++) { lx += 0.15; ly += 0.25; }
    if (lx == out.leader[0] && ly == out.leader[1]) return out;
    ccue.ui.FlatBlocks.Layout c = new ccue.ui.FlatBlocks.Layout();   // (the solver's layout is cached: change a copy)
    c.blocks = out.blocks; c.marker = out.marker; c.base = out.base; c.k = out.k; c.leader = new double[] { lx, ly };
    return c;
  }
  /** How far the admiral's block may stand over the hex's edge in the Blocks view (mm). */
  static final double LEADER_OVER_MM = 3;
  /** Block centres (board units, from the hex centre), back block first: core FlatBlocks. */
  double[][] formation(Piece u) {
    ccue.ui.FlatBlocks.Layout fl = flatLayout(u);
    if (fl == null) return new double[][] { { 0, 0 } };
    double[][] f = new double[fl.blocks.length][];
    for (int i = 0; i < f.length; i++) f[i] = new double[] { fl.blocks[i][0] * UPM, fl.blocks[i][1] * UPM };
    return f;
  }
  /** Where an attached leader stands (offset from the hex centre): tucked in behind the unit, its top showing (core FlatBlocks). */
  Point2D leaderOffset(Piece u) {
    ccue.ui.FlatBlocks.Layout fl = flatLayout(u);
    if (fl == null || fl.leader == null) return new Point2D.Double(-R * 0.45, -R * 0.42);
    return new Point2D.Double(fl.leader[0] * UPM, fl.leader[1] * UPM);
  }
  /** Labels and One block at GMT's sizes (core PieceSizes v0.195.0; Mark 30 Dec 2026 chose "GMT sizes, admiral behind"):
   *  a ship as GMT's wide block, 26 x 21 mm, the admiral 21 x 26 mm behind his ship at its upper right. */
  static boolean gmtSizes() { return ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS || ViewOptions.pieces() == ccue.ui.PieceLook.Style.COUNTERS; }
  static final ccue.ui.PieceSizes.Kind SHIP_KIND = ccue.ui.PieceSizes.Kind.WIDE, ADMIRAL_KIND = ccue.ui.PieceSizes.Kind.LEADER;
  /** One block and Labels: where a hex's ship and admiral stand, as drawn (board units; face centres): core
   *  OneBlockLayout (standards "One block layout", flat and tilted, core v0.243.0) or LabelLayout (standards "Labels
   *  layout", core v0.244.0) for the hex's mix: the ship as the wide block, the admiral as a Leader (Neptune has no
   *  markers, counters or base blocks on the battlefield). On the tilted board the core places are each block's x and the
   *  ground under its front face's foot; oneGround stands the block there. [0] the ship, [1] the admiral; a piece the mix
   *  lacks (or a mix core has no answer for) stands at p. */
  Point2D[] spots(Piece u, boolean admiral, Point2D p) {
    boolean tl = tilting() && !labelSizes();
    ccue.ui.OneBlockLayout.Mix m = new ccue.ui.OneBlockLayout.Mix(u == null ? null : SHIP_KIND, admiral, ccue.ui.OneBlockLayout.Marker.NONE, false, false, tl);
    ccue.ui.OneBlockLayout.Places pl = labelSizes() ? ccue.ui.LabelLayout.get(m) : ccue.ui.OneBlockLayout.get(m);
    if (pl == null && labelSizes() && u != null) {   // no answer in core's table: the older Labels places (core PieceSizes.labelPlaces, v0.215.0)
      ccue.ui.PieceSizes.Places o = ccue.ui.PieceSizes.labelPlaces(SHIP_KIND, ADMIRAL_KIND);
      Point2D ou = admiral ? o.unit(UPM) : new Point2D.Double(), ol = o.leader(UPM);
      return new Point2D[] { new Point2D.Double(p.getX() + ou.getX(), p.getY() + ou.getY()), new Point2D.Double(p.getX() + ol.getX(), p.getY() + ol.getY()) };
    }
    Point2D su = pl == null || pl.unit == null ? p : spot(pl.unit, tl ? shipH() : 0, p);
    Point2D sl = pl == null || pl.leader == null ? p : spot(pl.leader, tl ? admH() : 0, p);
    return new Point2D[] { su, sl };
  }
  private Point2D spot(double[] mm, double hMm, Point2D p) {
    Point2D c = new Point2D.Double(p.getX() + mm[0] * UPM, p.getY() + (mm[1] - hMm / 2) * UPM);
    return hMm > 0 ? oneGround(c, hMm * UPM, p) : c;
  }
  /** The face centre c (h high) of a One block piece as drawn on the tilted board: its bottom edge standing on the ground
   *  under it, in the upright picture drawn at anchor (core v0.237.0: "keeps its thickness and stands with its bottom
   *  edge on the board"); flat, c itself. As Medieval's. */
  Point2D oneGround(Point2D c, double h, Point2D anchor) {
    if (anchor == null || !tilting()) return c;
    tiltSetup();
    Point2D ta = tilt.toTilt(anchor.getX(), anchor.getY()), tb = tilt.toTilt(c.getX(), c.getY() + h / 2);
    double k = tilt.scaleAt(anchor.getX(), anchor.getY());
    return new Point2D.Double(anchor.getX() + (tb.getX() - ta.getX()) / k, anchor.getY() + (tb.getY() - ta.getY()) / k - h / 2);
  }
  /** The Labels view's own sizes (core v0.215.0, standard labels.sizes; Mark, 31 Dec 2026: "Cav is standard for cav ...
   *  others are in proportion"): a ship as the wide block scaled with the mounted label, the admiral with it. One block
   *  at 85% of them, its thickness Kind.oneD (core v0.238.0, standard one.sizes). */
  static boolean labelSizes() { return ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS; }
  static double shipW() { return labelSizes() ? SHIP_KIND.labelW() : SHIP_KIND.oneW(); }
  static double shipH() { return labelSizes() ? SHIP_KIND.labelH() : SHIP_KIND.oneH(); }
  static double admW() { return labelSizes() ? ADMIRAL_KIND.labelW() : ADMIRAL_KIND.oneW(); }
  static double admH() { return labelSizes() ? ADMIRAL_KIND.labelH() : ADMIRAL_KIND.oneH(); }
  /** An attached admiral's half width (board units) for clicks: his drawn size. */
  double leaderHalf(Piece l) {
    if (gmtSizes()) return admW() * UPM / 2;
    if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.BLOCKS && !figures()) return LEADER_MM * UPM / 2;
    BufferedImage im = art(l); return (im == null ? 57 : im.getWidth()) * LEADER_ATTACHED / 2;
  }
  Point2D leaderSpot(Point2D p, Piece u) {
    if (u == null) return p;
    if (gmtSizes()) return spots(u, true, p)[1];
    if (figures()) return new Point2D.Double(p.getX() - R * 0.58, p.getY() - R * 0.50);   // figures: the leader stands above the unit, to the left
    Point2D o = leaderOffset(u);
    return new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY());
  }
  static final double LEADER_ATTACHED = 0.85, LEADER_ALONE = 1.05;
  /** True when a click lands on the attached leader's block rather than the unit. */
  boolean onLeader(Hex h, MouseEvent e) {
    Piece u = g().unitAt(h), l = g().leaderAt(h);
    if (l == null) return false;
    if (u == null) return true;
    if (!hit.isEmpty()) { Piece hp = pieceHit(e.getPoint()); return hp != null && hp.id == l.id; }   // the one drawn on top there (core PieceHit, v0.251.1); nothing drawn there: the ship
    Point2D c0 = leaderSpot(centre(h), u);
    double half = leaderHalf(l) + 3;
    Point2D up = toBoardUpright(e.getX(), e.getY(), centre(h)); double x = up.getX(), y = up.getY();
    if (gmtSizes()) return Math.abs(x - c0.getX()) < half && Math.abs(y - c0.getY()) < admH() * UPM / 2 + 3 && !onShip(h, u, x, y);
    return Math.abs(x - c0.getX()) < half && y > c0.getY() - half && y < c0.getY() + (figures() ? half : -half * 0.1);
  }

  /** GMT sizes: the board point (x, y) is on the ship's own face, which stands in front of its admiral. */
  boolean onShip(Hex h, Piece u, double x, double y) {
    Point2D c = spots(u, true, centre(h))[0];
    return Math.abs(x - c.getX()) < shipW() * UPM / 2 && Math.abs(y - c.getY()) < shipH() * UPM / 2;
  }

  /** Power of Three First Strike: the enemy units next to the chosen unit. */
  static List<Hex> soloFsTargets(Game gm, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (p == null || p.hex == null) return l;
    for (Hex n : gm.board.neighbours(p.hex)) { Piece e = gm.unitAt(n); if (e != null && e.side != p.side) l.add(n); }
    return l;
  }

  /**
   * What a click on the battlefield means (core PieceHit, v0.251.0/.1; Mark, 2 Jan 2027: "do this by which drawn layer
   * occurs first (highest) at the click point"): every ship block, label, figure group and admiral is recorded as it is
   * painted, in paint order, in click coordinates, flat or tilted; a click means the topmost drawn there. Only the pieces
   * themselves: bases, order outlines, numbers and markers are not recorded.
   */
  final ccue.ui.PieceHit hit = new ccue.ui.PieceHit(1);   // a pixel round an admiral: core's 3 sent presses on the open sea behind a standing admiral to his hex (core PressCheck)
  private AffineTransform hitBase; private boolean hitLive;
  private AffineTransform toClick(Graphics2D g) { AffineTransform t = new AffineTransform(hitBase); t.concatenate(g.getTransform()); return t; }
  private static ccue.ui.PieceHit.Role hitRole(Piece p) { return p.isLeader() ? ccue.ui.PieceHit.Role.LEADER : ccue.ui.PieceHit.Role.UNIT; }
  /** A piece drawn as a plain shape (in g's own units). */
  void hitShape(Graphics2D g, Piece p, Shape s) {
    if (!hitLive || p == null || s == null) return;
    Shape c = toClick(g).createTransformedShape(s);
    hit.add(p.id, hitRole(p), c);
    hit.add(p.id, hitRole(p), HIT_EDGE.createStrokedShape(c));   // its smoothed edge, half a pixel either side, is drawn too (core PressCheck)
  }
  private static final BasicStroke HIT_EDGE = new BasicStroke(1f);
  /** A piece drawn as a picture at (x, y), w by h (the numbers given to drawImage): only its drawn pixels count. */
  void hitImage(Graphics2D g, Piece p, BufferedImage im, double x, double y, double w, double h) {
    if (!hitLive || p == null) return;
    if (im == null) { hitShape(g, p, new Rectangle2D.Double(x, y, w, h)); return; }
    AffineTransform t = toClick(g); t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
    hit.addImage(p.id, hitRole(p), im, t);
  }
  /** A block as drawn: its face (x, y, w, h) with its top and right side dx, dy up and to the right. */
  static Shape blockShape(double x, double y, double w, double h, double dx, double dy) {
    Path2D b = new Path2D.Double(); b.moveTo(x, y + h); b.lineTo(x, y); b.lineTo(x + dx, y - dy); b.lineTo(x + w + dx, y - dy); b.lineTo(x + w + dx, y + h - dy); b.lineTo(x + w, y + h); b.closePath();
    return b;
  }
  /** Hexes whose pieces the press check (core PressCheck.measure) has taken away for its next paint; empty in play. */
  final Set<Hex> pressHidden = new HashSet<>();
  /** The piece drawn at a point at the last live paint (core PieceHit), or null for none or before the first paint. */
  Piece pieceHit(Point pt) { return pieceHit(hit.at(pt.x + 0.5, pt.y + 0.5)); }   // the middle of the pointer's pixel
  /** The live piece with this id, or null. */
  Piece pieceHit(int id) {
    if (id < 0 || g() == null) return null;
    try { Piece p = g().piece(id); return p == null || p.gone ? null : p; } catch (RuntimeException ex) { return null; }
  }

  void paintPieces(Graphics2D g0) {
    Game gm = g(); Decision d = gm.decision();
    if (hitLive) hit.clear();
    List<Hex> hexes = new ArrayList<>(gm.board.allHexes());
    hexes.sort(Comparator.comparingDouble(h -> centre(h).getY()));
    boolean tilted = tilting();
    for (Hex h : hexes) {
      Piece u = gm.unitAt(h), l = gm.leaderAt(h);
      if (u == null && l == null || pressHidden.contains(h)) continue;
      Point2D p = centre(h);
      Point2D mv = u != null ? movingAt(u.id) : movingAt(l.id);
      if (mv != null) p = mv;
      Graphics2D g = g0;
      if (tilted) { g = (Graphics2D) g0.create(); g.transform(tilt.upright(p)); }   // tilted: each hex's ship standing up at its own place and size
      try {
      if (tilted && standingLook()) { paintStanding(g, u, l, p, d); continue; }   // tilted blocks: each standing on the ground of its hex (core StandingBlocks)
      if (u != null && l != null && !figures()) paintLeader(g, l, leaderSpot(p, u), true, d);   // behind the unit's blocks
      if (u != null) {
        Point2D pu = p;
        if (gmtSizes()) pu = spots(u, l != null, p)[0];   // core OneBlockLayout / LabelLayout, the ship alone too
        for (CombatAnim a : anims) if (a.shooterId == u.id) { Point2D o = a.lunge(); pu = new Point2D.Double(pu.getX() + o.getX(), pu.getY() + o.getY()); }
        paintUnit(g, u, pu, d);
        if (l != null && figures()) paintLeader(g, l, leaderSpot(p, u), true, d);   // figures: the leader stands above the unit
      } else paintLeader(g, l, gmtSizes() ? spots(null, true, p)[1] : p, false, d);
      } finally { if (g != g0) g.dispose(); }
    }
  }

  /** The base cue: the front half of an elliptical base, outlined by state (ordered, can act, selected). */
  void base(Graphics2D g, Piece p, Point2D c0, double w, double hgt, Decision d) {
    Arc2D front = new Arc2D.Double(c0.getX() - w / 2, c0.getY() - hgt / 2, w, hgt, 180, 180, Arc2D.OPEN);
    boolean cand = d != null && d.pieces.contains(p.id) && c.canActPiece(d, p) && ViewOptions.on(Opt.ORDER_HINTS);
    boolean sel = selected != null && selected == p.id;
    if (p.detached && !p.ordered) { g.setColor(new Color(255, 205, 60)); g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front); }
    if (cand && !p.ordered) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(front); }
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front); }
  }

  /**
   * The ordered ships' outlines (core UnitStates, standard "Unit states as outlines", v0.129.0): ordered mid-blue, moved
   * light blue, and grey as soon as the ship has nothing left to do this turn (Game.spent), lit again if the board gives
   * it something; a Leader goes with an ordered ship in his hex that can still act.
   */
  void paintStates(Graphics2D g) {
    Game gm = g(); if (gm == null || gm.phase() == Game.Phase.OVER) return;
    Map<Hex, ccue.ui.UnitStates.State> at = new LinkedHashMap<>(); Set<Hex> sel = new HashSet<>();
    for (Piece p : gm.pieces()) {
      if (!p.ordered || p.gone || p.hex == null || p.isLeader()) continue;
      boolean done = ccue.ui.UnitStates.done(true, gm.spent(p), false);
      ccue.ui.UnitStates.State st = done ? ccue.ui.UnitStates.State.DONE
        : gm.phase() == Game.Phase.COMBAT ? (p.moved > 0 ? ccue.ui.UnitStates.State.CAN_BATTLE_MOVED : ccue.ui.UnitStates.State.CAN_BATTLE)
        : p.moved > 0 ? ccue.ui.UnitStates.State.MOVED : ccue.ui.UnitStates.State.ORDERED;
      at.put(p.hex, st);
      if (selected != null && selected == p.id) sel.add(p.hex);
    }
    for (Piece l : gm.pieces()) {   // an ordered Leader alone in his hex (a unit in it speaks for both)
      if (!l.ordered || l.gone || l.hex == null || !l.isLeader() || at.containsKey(l.hex)) continue;
      at.put(l.hex, ccue.ui.UnitStates.State.DONE);
    }
    Hex waiting = null;   // a take-back waiting (core OrderedClick.Pending): its outline dims at once, so the press shows
    if (orderWait.waiting()) { try { waiting = gm.piece(orderWait.piece()).hex; } catch (RuntimeException ex) { waiting = null; } }
    for (Map.Entry<Hex, ccue.ui.UnitStates.State> e : at.entrySet()) {
      Composite oc = g.getComposite();
      if (e.getKey().equals(waiting)) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
      ccue.ui.UnitStates.paint(g, hexPath(centre(e.getKey()), R - 1), e.getValue(), sel.contains(e.getKey()), false, R);
      g.setComposite(oc);
    }
  }
  // ---------------------------------------------------------------- blocks standing on the tilted sea (core StandingBlocks, v0.159.0)
  /**
   * The tilted Blocks view as on the GMT box (Napoleonics' look, Mark 29 Dec 2026: "those can be core too - with a
   * presentation option - per module design - standard or block, that depends on available art"): each ship's blocks
   * stand on the ground of its hex, solid blocks in the side's colour with the ship's picture on the face, back blocks
   * smaller, each with a crisp shadow up and to the right. Neptune's Leaders have portrait art, so their look is the
   * block (core LeaderMark.Look.BLOCK): an attached Leader stands on his own block behind the ship, as in Napoleonics.
   * Ships stand in one file (a ship sticker is too wide for two files in a 54 mm hex). Flat views keep the counters.
   */
  static final ccue.ui.LeaderMark.Look LEADER_LOOK = ccue.ui.LeaderMark.Look.BLOCK;
  static final double HEX_MM = 54, SHIP_MM = 26, LEADER_MM = 14, PX_MM = 5, DEPTH_MM = 8;
  static final ccue.ui.StandingBlocks STANDING = new ccue.ui.StandingBlocks(standingSpec());
  static ccue.ui.StandingBlocks.Spec standingSpec() {
    ccue.ui.StandingBlocks.Spec sp = new ccue.ui.StandingBlocks.Spec();
    sp.hexR = R; sp.unitsPerMm = ccue.ui.TrueSize.unitsPerMm(R, HEX_MM);   // core TrueSize (v0.179.0): the same scale as before sp.pxPerMm = PX_MM; sp.depthMm = DEPTH_MM;
    sp.depthX = DEPTH_MM / 2.0 * Math.cos(Math.toRadians(30)) * PX_MM; sp.depthY = DEPTH_MM / 2.0 * Math.sin(Math.toRadians(30)) * PX_MM;
    sp.clear = 1; sp.padW = (int) Math.ceil(sp.depthX) + 2; sp.padH = (int) Math.ceil(sp.depthY) + 2; sp.leaderMm = LEADER_MM;
    return sp;
  }
  /** Standing blocks: the tilted battlefield in the Blocks look (not labels, one block per ship, or figures). */
  boolean standingLook() { return ViewOptions.pieces() == ccue.ui.PieceLook.Style.BLOCKS && !figures() && g() != null; }
  private static final Map<String, BufferedImage> STAND_PICS = new HashMap<>();
  /** A block's picture for standing: the art on the face, faceMm wide, a block's depth drawn right of and above it in
   *  the side's colour (the cabinet projection StandingBlocks expects). Made once per art and colour. */
  static synchronized BufferedImage standPic(BufferedImage art, Color side, double faceMm) {
    String key = System.identityHashCode(art) + "|" + side.getRGB() + "|" + faceMm;
    BufferedImage got = STAND_PICS.get(key); if (got != null) return got;
    ccue.ui.StandingBlocks.Spec sp = STANDING.spec;
    int fw = (int) Math.round(faceMm * PX_MM), fh = art == null ? fw : (int) Math.round(fw * art.getHeight() / (double) art.getWidth());
    BufferedImage im = new BufferedImage(fw + sp.padW, fh + sp.padH, BufferedImage.TYPE_INT_ARGB);
    Graphics2D q = im.createGraphics();
    q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    double x = sp.clear, y = sp.padH - sp.clear, dx = sp.depthX, dy = sp.depthY;
    Path2D top = new Path2D.Double(); top.moveTo(x, y); top.lineTo(x + dx, y - dy); top.lineTo(x + fw + dx, y - dy); top.lineTo(x + fw, y); top.closePath();
    Path2D right = new Path2D.Double(); right.moveTo(x + fw, y); right.lineTo(x + fw + dx, y - dy); right.lineTo(x + fw + dx, y + fh - dy); right.lineTo(x + fw, y + fh); right.closePath();
    q.setColor(side.brighter()); q.fill(top); q.setColor(side.darker()); q.fill(right);
    q.setColor(side); q.fill(new Rectangle2D.Double(x, y, fw, fh));
    if (art != null) {   // the label fills the face less 1 mm all round, no outline (core v0.198.0, Mark 30 Dec 2026)
      int m = (int) Math.round(ccue.ui.PieceSizes.BLOCK_MARGIN_MM * PX_MM);
      q.drawImage(labelFor(art, faceMm, fh / (double) PX_MM), (int) Math.round(x + m), (int) Math.round(y + m), fw - 2 * m, fh - 2 * m, null);
    }
    q.setColor(side.darker().darker()); q.setStroke(new BasicStroke(1f)); q.draw(top); q.draw(right);
    q.dispose();
    STAND_PICS.put(key, im);
    return im;
  }
  /** One hex tilted: the ship's blocks and its Leader standing on the ground (or a Leader alone on his block). */
  void paintStanding(Graphics2D g, Piece u, Piece l, Point2D p, Decision d) {
    double sc = STANDING.spec.unitsPerMm / PX_MM;   // a picture pixel in board units
    if (u == null) {   // a Leader alone: his block at the hex's centre
      BufferedImage lp = standPic(art(l), sideColor(l.side), LEADER_MM);
      double[] at = STANDING.standOn(tilt, p, p, STANDING.ground(1, false, LEADER_MM, false, 0, 1)[0], lp, sc);
      base(g, l, new Point2D.Double(p.getX(), p.getY() + R * 0.28), R * 0.9, R * 0.4, d);
      drawStanding(g, lp, at); hitStanding(g, l, lp, at); leaderName(g, l, at, lp, false);
      return;
    }
    BufferedImage im = standPic(art(u), sideColor(u.side), SHIP_MM);
    int n = Math.max(1, Math.min(u.blocks, 6));
    double[][] ground = STANDING.ground(n, false, SHIP_MM, l != null, 0, 1.6);
    base(g, u, new Point2D.Double(p.getX(), p.getY() + R * 0.42), R * 1.6, R * 0.5, d);
    Composite old = g.getComposite();
    if (u.battled) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
    double[] leaderAt = null; BufferedImage lp = null;
    // the Leader's place is last in the list but furthest back: draw him first, then the ship's blocks back to front
    if (l != null) { lp = standPic(art(l), sideColor(l.side), LEADER_MM); leaderAt = STANDING.standOn(tilt, p, p, admiralFoot(ground, n, im, lp, p, sc), lp, sc); drawStanding(g, lp, leaderAt); hitStanding(g, l, lp, leaderAt); }
    double[] front = null;
    for (int i = 0; i < n; i++) { double[] at = STANDING.standOn(tilt, p, p, ground[i], im, sc); drawStanding(g, im, at); hitStanding(g, u, im, at); front = at; }
    g.setComposite(old);
    if (front != null) {
      double w = im.getWidth() * front[2], h = im.getHeight() * front[2], fx = front[0] - w / 2, fy = front[1] - h / 2;
      double faceW = STANDING.spec.faceWidth(im) * front[2], faceH = (im.getHeight() - STANDING.spec.padH) * front[2];
      double faceX = fx + STANDING.spec.clear * front[2], faceY = fy + h - STANDING.spec.clear * front[2] - faceH;
      paintUnitMarks(g, u, faceW, faceH, faceX + faceW / 2, faceY + faceH / 2, u.blocks, front[2] * PX_MM);   // art is PX_MM px a mm; front[2] = board units per px there
    }
    if (l != null) leaderName(g, l, leaderAt, lp, true);
  }
  /** The attached admiral's foot (mm from the hex's middle): his place in the file, moved left where the ships in front
   *  would hide much of him (the overlap of the pictures' boxes over 30%, about half of the block itself). Far up the tilted battlefield the file's rows close up and the blocks in front,
   *  which reach left across his front, covered up to 95% of him: hard to see and to click (core v0.251.0, a piece shows
   *  at least 15% of itself; found by OrderedClickCheck). He moves no further than 3 mm over the hex's left edge (Mark,
   *  1 Jan 2027: "up to 3 mm over the edge ok, not routine"). */
  double[] admiralFoot(double[][] ground, int n, BufferedImage ship, BufferedImage adm, Point2D p, double sc) {
    double[] foot = ground[n];
    double leftMost = -(R * SQ3 / 2) / STANDING.spec.unitsPerMm + LEADER_MM / 2 - 3;   // his block's left edge 3 mm over the hex's left side
    java.awt.geom.Area ships = new java.awt.geom.Area();
    for (int i = 0; i < n; i++) ships.add(new java.awt.geom.Area(standRect(STANDING.standOn(tilt, p, p, ground[i], ship, sc), ship)));
    for (double dx = 0; foot[0] - dx >= leftMost - 1e-9; dx += 0.5) {
      double[] f = { foot[0] - dx, foot[1] };
      java.awt.geom.Rectangle2D r = standRect(STANDING.standOn(tilt, p, p, f, adm, sc), adm);
      java.awt.geom.Area hid = new java.awt.geom.Area(r); hid.intersect(ships);
      java.awt.geom.Rectangle2D hb = hid.getBounds2D();
      double covered = hid.isEmpty() ? 0 : hb.getWidth() * hb.getHeight();   // rectangles: the bounds of their overlap are near enough
      if (covered <= r.getWidth() * r.getHeight() * 0.3) return dx == 0 ? foot : f;
    }
    return new double[] { Math.min(foot[0], leftMost), foot[1] };
  }
  /** A standing block's face and top as drawn at {centre x, y, scale} (its picture without the shadow padding). */
  static java.awt.geom.Rectangle2D standRect(double[] at, BufferedImage im) {
    double w = im.getWidth() * at[2], h = im.getHeight() * at[2];
    return new java.awt.geom.Rectangle2D.Double(at[0] - w / 2, at[1] - h / 2, w, h);
  }
  /** A standing block as drawn (drawStanding's numbers), for clicks. */
  void hitStanding(Graphics2D g, Piece p, BufferedImage im, double[] at) { double w = im.getWidth() * at[2], h = im.getHeight() * at[2]; hitImage(g, p, im, at[0] - w / 2, at[1] - h / 2, w, h); }
  /** A standing block's picture at {centre x, y, scale} (StandingBlocks.standOn), its shadow first. */
  static void drawStanding(Graphics2D g, BufferedImage im, double[] at) {
    double w = im.getWidth() * at[2], h = im.getHeight() * at[2], x = at[0] - w / 2, y = at[1] - h / 2;
    if (!pressNoShadows) STANDING.shadow(g, im, x, y, at[2]);
    ccue.ui.StandingBlocks.drawArt(g, im, x, y, w, h);
  }
  /** The press check (core PressCheck.measure) paints without shadows, which no press reads, so that every pixel a hex's
   *  pieces change is theirs (core v0.255.0, Board.shadows). Always false in play. */
  static boolean pressNoShadows;
  /** A standing Leader's name on core's cream plate above his block (core v0.199.0 LeaderName; off by default). */
  void leaderName(Graphics2D g, Piece l, double[] at, BufferedImage im, boolean attached) {
    if (at == null || !ViewOptions.on(Opt.LEADER_PLATES) || l.name == null || l.name.isEmpty()) return;
    double h = im.getHeight() * at[2];
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), at[0], at[1] - h / 2, at[2] * PX_MM, null);
  }

  void paintUnit(Graphics2D g, Piece u, Point2D p, Decision d) {
    if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS) { paintLabel(g, u, p, d); return; }
    BufferedImage im = art(u);
    int n = u.blocks;
    double sc = im == null ? BLOCK : blockScale(u, im);
    double iw = im == null ? 50 : im.getWidth() * sc, ih = im == null ? 50 : im.getHeight() * sc;
    if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.COUNTERS) { paintSingle(g, u, p, d, im, iw, ih); return; }
    double[][] f = formation(u);
    double minY = 0, maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
    BufferedImage fig = figArt(u);
    if (fig != null) {   // figures: spread the formation out; each block is one group of figures
      for (double[] o : f) { o[0] *= FIG_SPREAD_X; o[1] *= FIG_SPREAD_Y; }
      minY = 0; maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
      paintFigures(g, u, p, d, im, fig, sc, iw, ih, f, maxY);
      return;
    }
    double[] fm = faceMm(im, false);
    iw = fm[0] * UPM; ih = fm[1] * UPM;
    double ddx = BLOCK_DX_MM * UPM, ddy = BLOCK_DY_MM * UPM;
    base(g, u, new Point2D.Double(p.getX(), p.getY() + maxY + ih * 0.42), Math.min(R * 1.65, iw * 1.6), R * 0.5, d);
    Composite old = g.getComposite();
    if (u.battled) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
    double frontX = Double.NaN, frontY = 0;   // no shadow in flat views (Mark 30 Dec 2026: "No shadows for flat (ie not 3d) views")
    Color sc0 = sideColor(u.side);
    for (double[] o : f) {   // each block's picture centre; its face at the lower left, its top and side up and to the right
      double bx = p.getX() + o[0] - ddx / 2, by = p.getY() + o[1] + ddy / 2;
      blockSides(g, sc0, bx - iw / 2, by - ih / 2, iw, ih, ddx, ddy);
      onBlockFace(g, im, sc0, bx - iw / 2, by - ih / 2, iw, ih);   // label less 1 mm, no outline (core v0.198.0)
      hitShape(g, u, blockShape(bx - iw / 2, by - ih / 2, iw, ih, ddx, ddy));
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    paintUnitMarks(g, u, iw, ih, frontX, frontY, n, UPM);
  }

  /**
   * Pieces: Counters, one block per ship (core standard "Strength on a single block", v0.137.0): the ship's block, a
   * little larger than one of its blocks, with a dark side face; its strength a number on the face (core
   * PieceSizes.numeralMm, Medieval's numeral at one size, v0.199.0) or, by choice, block icons up the side
   * (PieceLook.strengthIcons).
   */
  void paintSingle(Graphics2D g, Piece u, Point2D p, Decision d, BufferedImage im, double iw0, double ih0) {
    double iw = shipW() * UPM, ih = shipH() * UPM, dep = SHIP_KIND.oneD() * UPM;   // the wide block at 85% of its Labels size, Kind.oneD thick (core v0.238.0)
    double x = p.getX() - iw / 2, y = p.getY() - ih / 2;   // p is the face's centre (core OneBlockLayout)
    base(g, u, new Point2D.Double(p.getX() + dep / 2, y + ih), Math.min(R * 1.65, iw * 1.6), R * 0.5, d);
    Composite old = g.getComposite();
    if (u.battled) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
    Color sc = sideColor(u.side);
    blockSides(g, sc, x, y, iw, ih, dep);
    double[] lab = onBlockFace(g, im, sc, x, y, iw, ih);
    hitShape(g, u, blockShape(x, y, iw, ih, dep, dep));
    g.setComposite(old);
    paintMarkers(g, u, x + 2, y + 2);   // One block: always its number or icons (core v0.210.0: the strength tick is for Blocks and Figures)
    Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (ViewOptions.on(Opt.STRENGTH_ICONS)) ccue.ui.PieceLook.strengthIcons(g, u.blocks, x + iw, y, ih, ih, dep);
    else ccue.ui.PieceSizes.numeralMm(g, u.blocks, lab[0], lab[1], lab[2], lab[3], UPM);   // Medieval's numeral at one size (core v0.199.0)
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** One block: a block's top and right side, dep deep, drawn up and to the right of its face (x, y, w, h). */
  static void blockSides(Graphics2D g, Color sc, double x, double y, double iw, double ih, double dep) { blockSides(g, sc, x, y, iw, ih, dep, dep); }
  static void blockSides(Graphics2D g, Color sc, double x, double y, double iw, double ih, double dx, double dy) {
    java.awt.geom.Path2D sideFace = new java.awt.geom.Path2D.Double();   // the block's right-hand side, slanted back
    sideFace.moveTo(x + iw, y); sideFace.lineTo(x + iw + dx, y - dy); sideFace.lineTo(x + iw + dx, y + ih - dy); sideFace.lineTo(x + iw, y + ih); sideFace.closePath();
    java.awt.geom.Path2D topFace = new java.awt.geom.Path2D.Double();
    topFace.moveTo(x, y); topFace.lineTo(x + dx, y - dy); topFace.lineTo(x + iw + dx, y - dy); topFace.lineTo(x + iw, y); topFace.closePath();
    g.setColor(sc.darker()); g.fill(sideFace); g.setColor(sc); g.fill(topFace);
  }
  /** One block: the block's face (x, y, w, h) in its army colour and the label on it, the face less 1 mm all round with
   *  no outline, so the block's colour is the margin (core v0.198.0; Mark 30 Dec 2026 18:30: "labels should fill the
   *  block with a standard margin - there is no required for the label outline in this case, the margin should be
   *  real-scale 1mm around"). Returns the label's rect. */
  double[] onBlockFace(Graphics2D g, BufferedImage im, Color face, double x, double y, double w, double h) {
    g.setColor(face); g.fill(new Rectangle2D.Double(x, y, w, h));
    double[] r = ccue.ui.PieceSizes.labelOnBlock(x, y, w, h, UPM);
    if (im != null) {
      String k = System.identityHashCode(im) + ":" + Math.round(w * 10) + "x" + Math.round(h * 10);
      BufferedImage lab = ON_BLOCK.computeIfAbsent(k, kk -> labelFor(im, w / UPM, h / UPM));
      g.drawImage(lab, (int) Math.round(r[0]), (int) Math.round(r[1]), (int) Math.round(r[2]), (int) Math.round(r[3]), null);
    }
    return r;
  }
  /** The label for a block face of wMm x hMm: core's onBlock when the picture is near the face's shape (an admiral);
   *  a ship's long picture on a GMT wide block is fitted whole, centred, the block's colour above and below it, since
   *  core's even trim would cut off the bow and stern. */
  static BufferedImage labelFor(BufferedImage im, double wMm, double hMm) {
    double[] lm = ccue.ui.PieceSizes.labelOnBlockMm(wMm, hMm);
    double want = lm[0] / lm[1], have = im.getWidth() / (double) im.getHeight();
    if (Math.abs(have / want - 1) <= 0.2 || have < want) return ccue.ui.PieceSizes.onBlock(im, wMm, hMm);
    BufferedImage in = ccue.ui.PieceSizes.unframed(im);
    int W = Math.max(60, in.getWidth() * 2), H = (int) Math.round(W / want);
    BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D q = out.createGraphics();
    q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int dh = (int) Math.round(W * in.getHeight() / (double) in.getWidth());
    q.drawImage(in, 0, (H - dh) / 2, W, dh, null);
    q.dispose();
    return out;
  }
  /** Labels made ready for a block face (core PieceSizes.onBlock), by picture and face size. */
  static final Map<String, BufferedImage> ON_BLOCK = new java.util.concurrent.ConcurrentHashMap<>();

  /**
   * Pieces: Labels (core PieceLook, as the classic counters): one counter per ship, its sticker in a frame of its army's
   * colour, the ship type's letters on the top band (LS, MS, HS, SHS, TR, as the rules name them) and its strength in
   * Medieval's numeral at the picture's lower right (core PieceSizes.numeralMm, v0.199.0).
   */
  void paintLabel(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = art(u);
    double w = shipW() * UPM, side = w * 2 / 57.0, band = w * 10 / 57.0, h = shipH() * UPM;   // the wide block at the Labels size (core v0.215.0)
    double x = p.getX() - w / 2, y = p.getY() - h / 2;   // p is the label's centre (core LabelLayout)
    base(g, u, new Point2D.Double(p.getX(), y + h + R * 0.04), R * 1.55, R * 0.5, d);
    Composite old = g.getComposite();
    if (u.battled) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
    ccue.ui.PieceLook.labelCounterBevelled(g, im, sideColor(u.side), x, y, w, h, side, band, ccue.ui.PieceLook.PLAIN);   // face-on, bevelled, no drop shadow (core v0.244.0, standard labels.bevel)
    hitShape(g, u, new Rectangle2D.Double(x, y, w, h));
    Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (u.kind != null) ccue.ui.PieceSizes.codeMm(g, u.kind.name(), p.getX(), y + band / 2, UPM);   // the ship's code in the numeral's form, centred on the top band (core v0.215.0, labels.code)
    ccue.ui.PieceSizes.numeralMm(g, u.blocks, x + side, y + band, w - 2 * side, h - band - side, UPM);   // Labels always numbered (core v0.210.0); Medieval's numeral at one size (core v0.199.0)
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    g.setComposite(old);
    paintMarkers(g, u, x + side + 2, y + band + 2);
  }

  /** Figures view: where each block's figure group stands (board units from the hex centre), back first: a back row
   *  and a front row, inside the hex. */
  static double[][] figLayout(Piece u, double figW) {
    int n = Math.max(1, Math.min(u.blocks, 6));
    int back = n / 2, front = n - back;
    double step = Math.min(figW * 0.80, R * (front >= 3 ? 0.50 : 0.66));
    List<double[]> l = new ArrayList<>();
    double by = n == 1 ? -R * 0.05 : -R * 0.26, fy = n == 1 ? -R * 0.05 : R * 0.12;
    for (int i = 0; i < back; i++) l.add(new double[] { (i - (back - 1) / 2.0) * step + (back == front ? step * 0.30 : 0), by });
    for (int i = 0; i < front; i++) l.add(new double[] { (i - (front - 1) / 2.0) * step - (back == front ? step * 0.30 : 0), fy });
    return l.toArray(new double[0][]);
  }
  /** Figures view: the height a unit's figures are drawn at (board units). */
  static double figHeight(Piece u) {
    if (u.kind.elephant()) return R * 1.08;
    if (u.kind.chariot()) return R * 0.86;
    return u.kind.foot ? R * 0.82 : R * 0.96;
  }

  /** Figures view: a base in the army's block colour, then the figures (back first) with a soft shadow at their feet. */
  void paintFigures(Graphics2D g, Piece u, Point2D p, Decision d, BufferedImage im, BufferedImage fig, double sc, double iw, double ih, double[][] unused, double unusedY) {
    double fh = figHeight(u), fw = fig.getWidth() * fh / fig.getHeight();
    if (fw > R * 1.30) { fw = R * 1.30; fh = fig.getHeight() * fw / fig.getWidth(); }   // wide chariots and elephants
    double[][] f = figLayout(u, fw);
    double minX = 0, maxX = 0; for (double[] o : f) { minX = Math.min(minX, o[0]); maxX = Math.max(maxX, o[0]); }
    double bw = Math.min(R * 1.62, (maxX - minX) + fw * 0.90), bh = R * 0.66;
    Color ac = armyColour(u);
    Ellipse2D baseE = new Ellipse2D.Double(p.getX() - bw / 2, p.getY() + R * 0.22 - bh / 2, bw, bh);
    g.setColor(new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 105)); g.fill(baseE);
    g.setColor(ac.darker()); g.setStroke(new BasicStroke(2.4f)); g.draw(baseE);
    base(g, u, new Point2D.Double(p.getX(), baseE.getCenterY()), bw + 8, bh + 8, d);
    Composite old = g.getComposite();
    if (u.battled) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
    double frontX = Double.NaN, frontY = 0;
    for (double[] o : f) {
      double bx = p.getX() + o[0], by = p.getY() + o[1];
      g.setColor(new Color(20, 20, 0, 70)); g.fill(new Ellipse2D.Double(bx - fw * 0.40, by + fh * 0.42, fw * 0.80, fh * 0.12));
      g.drawImage(fig, (int) (bx - fw / 2), (int) (by - fh / 2), (int) fw, (int) fh, null);
      hitImage(g, u, fig, (int) (bx - fw / 2), (int) (by - fh / 2), (int) fw, (int) fh);   // the figures' drawn pixels only (core v0.251.1: never padded)
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    paintUnitMarks(g, u, fw, fh, frontX, frontY, u.blocks, UPM);
  }

  /** Markers on the front block (special unit gold star, no ranged weapons, bows) and the block count. */
  /** The strength is Medieval's numeral at one size in Labels, One block and the block views; Figures keep the disc (core v0.199.0). */
  static boolean numeralView() { return ViewOptions.pieces() != ccue.ui.PieceLook.Style.FIGURES; }
  /** Board units per mm in the flat views (the 54 mm hex, core TrueSize). */
  static final double UPM = ccue.ui.TrueSize.unitsPerMm(R, HEX_MM);
  /** A unit's markers and its strength on the front block: Medieval's numeral at one size (6.3 mm) on the label, the
   *  face less 1 mm (core v0.199.0 PieceSizes.numeralMm; Mark 30 Dec 2026); in Figures the small black disc at the front
   *  group's corner (strengthBadge). upm = board units per mm at that block (smaller further back in the tilted view). */
  void paintUnitMarks(Graphics2D g, Piece u, double iw, double ih, double frontX, double frontY, int n, double upm) {
    paintMarkers(g, u, frontX - iw / 2 + 2, frontY - ih / 2 + 2);
    if (!ViewOptions.on(Opt.STRENGTH) || Double.isNaN(frontX)) return;
    if (figures()) { ccue.ui.PieceSizes.strengthBadge(g, n, frontX + iw / 2, frontY + ih / 2, upm); return; }
    double[] r = ccue.ui.PieceSizes.labelOnBlock(frontX - iw / 2, frontY - ih / 2, iw, ih, upm);
    ccue.ui.PieceSizes.numeralMm(g, n, r[0], r[1], r[2], r[3], upm);
  }
  /** A unit's markers from (mx, my) rightwards: its special star, No Ranged, bow. */
  void paintMarkers(Graphics2D g, Piece u, double mx, double my) {
    if (u.special != null) { star(g, mx + 9, my + 9, 9); mx += 18; }
    for (String mk : new String[] { u.noRanged ? "marker-NoRanged-circle.png" : null, u.bow ? "marker-bow-circle.png" : null }) {
      BufferedImage m = mk == null ? null : Art.get(mk);
      if (m != null) { g.drawImage(m, (int) mx, (int) my, 18, 18, null); mx += 19; }
    }
  }
  static void star(Graphics2D g, double x, double y, double r) {
    Path2D s = new Path2D.Double();
    for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45; if (i == 0) s.moveTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); else s.lineTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); }
    s.closePath();
    g.setColor(new Color(255, 205, 50)); g.fill(s); g.setColor(new Color(90, 60, 0)); g.setStroke(new BasicStroke(1.2f)); g.draw(s);
  }

  void paintLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d) {
    BufferedImage im = art(l);
    double sc = attached ? LEADER_ATTACHED : LEADER_ALONE;
    double iw = (im == null ? 57 : im.getWidth()) * sc, ih = (im == null ? 57 : im.getHeight()) * sc;
    if (gmtSizes()) { iw = admW() * UPM; ih = admH() * UPM; }
    boolean flatBlock = ViewOptions.pieces() == ccue.ui.PieceLook.Style.BLOCKS && !figures();
    if (flatBlock) { double[] lf = faceMm(im, true); iw = lf[0] * UPM; ih = lf[1] * UPM; p = new Point2D.Double(p.getX() - BLOCK_DX_MM * UPM / 2, p.getY() + BLOCK_DY_MM * UPM / 2); }   // true size; p was his picture's centre
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.6, R * 0.4, d);
    else if (l.detached || (selected != null && selected == l.id) || (d != null && d.pieces.contains(l.id) && c.canActPiece(d, l) && d.kind != Kind.ORDER && ViewOptions.on(Opt.ORDER_HINTS)))
      base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.4, 16, d);
    if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS) {   // his label, bevelled as the ship's (core v0.244.0), a thin frame of his side's colour
      double side = iw * 2 / 57.0;
      ccue.ui.PieceLook.labelCounterBevelled(g, im, sideColor(l.side), p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, side, side, ccue.ui.PieceLook.PLAIN);
      hitShape(g, l, new Rectangle2D.Double(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih));
    } else if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.COUNTERS) {   // his block at the One block size, Kind.oneD thick (core v0.238.0)
      blockSides(g, sideColor(l.side), p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, ADMIRAL_KIND.oneD() * UPM);
      onBlockFace(g, im, sideColor(l.side), p.getX() - iw / 2, p.getY() - ih / 2, iw, ih);
      hitShape(g, l, blockShape(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, ADMIRAL_KIND.oneD() * UPM, ADMIRAL_KIND.oneD() * UPM));
    } else if (flatBlock) {   // his block at true size, its top and side as the ships' (core FlatBlocks sheets)
      blockSides(g, sideColor(l.side), p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, BLOCK_DX_MM * UPM, BLOCK_DY_MM * UPM);
      onBlockFace(g, im, sideColor(l.side), p.getX() - iw / 2, p.getY() - ih / 2, iw, ih);   // label less 1 mm, no outline (core v0.198.0)
      hitShape(g, l, blockShape(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih, BLOCK_DX_MM * UPM, BLOCK_DY_MM * UPM));
    }
    else if (im != null) { g.drawImage(im, (int) (p.getX() - iw / 2), (int) (p.getY() - ih / 2), (int) iw, (int) ih, null); hitImage(g, l, im, (int) (p.getX() - iw / 2), (int) (p.getY() - ih / 2), (int) iw, (int) ih); }
    else { g.setColor(sideColor(l.side)); g.fill(new Rectangle2D.Double(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih)); hitShape(g, l, new Rectangle2D.Double(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih)); }
    if (!ViewOptions.on(Opt.LEADER_PLATES) || l.name == null || l.name.isEmpty()) return;
    Shape room = tilting() || l.hex == null ? null : hexPath(centre(l.hex), R);   // v0.199.2: small, and inside his own hex
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), p.getX(), p.getY() - ih / 2, UPM, null, room);   // core's cream plate above him (v0.199.0)
  }

  void paintTargetsInfo(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.COMBAT || selected == null || !c.canActOn(d)) return;
    Piece a = g().piece(selected);
    for (Hex h : g().targets(a)) {
      int n = g().previewDice(a, h);
      Point2D p = centre(h);
      double x = p.getX() + R * 0.5, y = p.getY() + R * 0.45;
      g.setColor(new Color(170, 20, 20)); g.fill(new Ellipse2D.Double(x - 15, y - 15, 30, 30));
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2f)); g.draw(new Ellipse2D.Double(x - 15, y - 15, 30, 30));
      g.setFont(new Font("SansSerif", Font.BOLD, 16)); drawCentred(g, String.valueOf(n), x, y + 6, 0);
    }
  }

  // ---------------------------------------------------------------- dice

  /** The die face pictures of the Neptune v5 module (the Ram face replaces CCA's leader helmet). */
  public static BufferedImage face(Face f) {
    switch (f) {
      case LIGHT: return Art.get("dice-light.png"); case MEDIUM: return Art.get("dice-medium.png"); case HEAVY: return Art.get("dice-heavy.png");
      case RAM: return Art.get("ram die.png"); case FLAG: return Art.get("dice-banner.png"); default: return Art.get("dice-sword.png");
    }
  }
  // ---------------------------------------------------------------- dice thrown onto the battlefield (as CCN UE #189)
  /** When each roll was first shown (roll index -> ms), for the throw; a roll already on show when the game was drawn
   *  (a load, a replay) lies at rest. */
  private final Map<Integer, Long> thrownAt = new HashMap<>(); private Game thrownGame;
  private final javax.swing.Timer diceTimer = new javax.swing.Timer(33, e -> { repaint(); this.diceFlight.stopWhenDown((javax.swing.Timer) e.getSource()); });   // stops once the dice are down, painted or not (core v0.245.0)
  /** Whether the thrown dice are in the air, from the throw's own times (core DiceFlight, v0.245.0), never from the dice
   *  being painted: light graphics switched on in mid-throw no longer keep the repaint timer running. */
  final ccue.ui.DiceFlight diceFlight = new ccue.ui.DiceFlight();
  /**
   * The battle's dice thrown onto the battlefield instead of the combat window (Mark, 12 Nov 2026; CCN UE #189): each
   * roll flies from the unit that rolled it, tumbles and settles beside its target with the rolled faces up, true to
   * size (18 mm on the hex, never under about 30 px); a battle back's dice land beside the attacker. The scoring dice
   * can be ringed (an option, off by default): a hit red, a flag yellow. The caption says who rolls while they fly and
   * the result once they have settled. They stay until the next roll; a click clears them, a drag moves them.
   */
  void paintBoardDice(Graphics2D g, Game gm, List<Game.Roll> show, int from) {
    if (show.isEmpty()) return;
    if (gm != thrownGame) {   // a rebuilt game: the same table goes on as it was (core DiceSeen), any other shows its dice at rest
      boolean same = thrownGame != null && ccue.ui.DiceSeen.sameTable(firstAction(thrownGame), firstAction(gm), thrownGame.rolls.size(), gm.rolls.size());
      thrownGame = gm;
      if (!same) { thrownAt.clear(); for (int i = 0; i < gm.rolls.size(); i++) thrownAt.put(i, 0L); }
    }
    long now = ccue.show.Clock.now();
    boolean rings = ViewOptions.on(Opt.RING_DICE), anim = ViewOptions.on(Opt.ANIMATION) && (!film || ccue.show.Clock.filming());   // a film throws them on its own clock
    double hexMm = ccue.ui.TrueSize.GMT_HEX_MM, unitsPerMm = ccue.ui.TrueSize.unitsPerMm(R, hexMm);
    // where they land, their rings and caption: core DiceLanding (v0.132.0, standard "Dice on the battlefield", from CCN UE)
    ccue.ui.DiceLanding.Size sz = ccue.ui.DiceLanding.size(18 * unitsPerMm, scale, rings);
    double dieU = sz.dieU;
    Rectangle2D visible = null;
    if (panel != null && !film && getWidth() > 0) { Point2D a = toBoard(0, 0), z = toBoard(getWidth(), getHeight()); visible = new Rectangle2D.Double(Math.min(a.getX(), z.getX()), Math.min(a.getY(), z.getY()), Math.abs(z.getX() - a.getX()), Math.abs(z.getY() - a.getY())); }
    final Rectangle2D seen = visible;
    Rectangle2D all = null; boolean moving = false; long prevEnd = 0, landAt = 0; List<Rectangle2D> parts = new ArrayList<>();
    for (int b = 0; b < show.size(); b++) {
      Game.Roll r = show.get(b); int idx = from + b;
      Long t0 = thrownAt.get(idx);
      if (t0 == null) { t0 = anim ? Math.max(now, prevEnd) : 0L; thrownAt.put(idx, t0); }   // rolls of one step land one after another
      double t = t0 == 0 ? 99 : (now - t0) / 1000.0;
      if (t < 0) { moving = true; landAt = Math.max(landAt, t0 + 3000); continue; }   // (its flight not yet worked out: a generous landing)
      List<Face> dice = r.faces;
      Hex th = null, sh = null;
      if (r.targetId > 0) { Piece tp = gm.piece(r.targetId); th = tp.hex != null ? tp.hex : lastPos.get(tp.id); }
      Point2D src = null;
      if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof ccue.engine.Msg.Ref) {
        try { Piece pc = gm.piece(((ccue.engine.Msg.Ref) r.title.args[0]).id()); sh = pc.hex != null ? pc.hex : lastPos.get(pc.id); if (sh != null) src = centre(sh); } catch (RuntimeException ignored) { }
      }
      // the fight's hexes (the target's and the roller's): never a die near the middle of one
      List<Point2D> fight = new ArrayList<>(); List<Shape> fightShapes = new ArrayList<>();
      for (Hex fh : new Hex[] { th, sh }) if (fh != null) { fight.add(centre(fh)); fightShapes.add(hexPath(centre(fh), R)); }
      List<Point2D> cands = new ArrayList<>();
      if (cwPos != null) cands.add(new Point2D.Double(cwPos.getX() + R, cwPos.getY() + R));   // dragged there by the player
      else if (th == null) cands.add(src != null ? src : new Point2D.Double(boardW() / 2, boardH() / 2));
      else {   // beside the target, the neighbouring hexes best first (DiceLanding.score)
        final Hex tgt = th, rol = sh; final Point2D from0 = src;
        List<Hex> nbs = new ArrayList<>(gm.board.neighbours(th));
        if (sh != null) for (Hex nb : gm.board.neighbours(sh)) if (!nbs.contains(nb) && !nb.equals(th)) nbs.add(nb);
        nbs.remove(sh);
        nbs.sort(Comparator.comparingDouble(nb -> ccue.ui.DiceLanding.score(nb.equals(tgt) || nb.equals(rol), gm.unitAt(nb) != null, gm.leaderAt(nb) != null,
          Board.distance(nb, tgt) == 1, from0 != null ? centre(nb).distance(from0) : 0)));
        for (Hex nb : nbs) cands.add(centre(nb));
        if (cands.isEmpty()) cands.add(centre(th));
      }
      int n = dice.size();
      ccue.ui.DiceLanding.Landing landing = ccue.ui.DiceLanding.place(cands, n, b, from, sz, R, boardW(), boardH(), seen, 0, 0, fight,
        q -> { if (seen == null) return true; for (int k = 0; k < n; k++) if (!seen.contains(q[k][0], q[k][1])) return false; return true; });
      Point2D land = landing.land;
      if (src == null) src = new Point2D.Double(land.getX() + R * 2, land.getY() - R);
      src = new Point2D.Double(Math.max(dieU, Math.min(boardW() - dieU, src.getX())), Math.max(dieU * 1.3, Math.min(boardH() - dieU, src.getY())));
      List<Dice3D.Throw> throwsL = new ArrayList<>(); double end = 0;
      for (int i = 0; i < n; i++) {
        double lx = landing.pos[i][0], ly = landing.pos[i][1];
        Dice3D.Throw d = new Dice3D.Throw(dice.get(i), src.getX(), src.getY(), lx, ly, idx * 104729L + i, i * 0.06);
        throwsL.add(d); end = Math.max(end, d.end());
      }
      if (t0 > 0) prevEnd = t0 + (long) ((end + 0.4) * 1000);
      List<Dice3D.Throw> order = new ArrayList<>(throwsL); final double tt = t; order.sort(Comparator.comparingDouble(d -> d.landed(tt) ? 0 : 1));
      Graphics2D gd = (Graphics2D) g.create();
      gd.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      boolean settled = t >= end + 0.15;
      if (!settled) { moving = true; landAt = Math.max(landAt, t0 + (long) ((end + 0.15) * 1000)); }
      if (settled && rings && r.hitFaces != null) {   // the dice that counted, ringed on the table round their base
        int[] eff = effect(gm, r);   // only the dice that took effect (core DiceEffect, v0.125.0)
        int hitsLeft = eff[0], flagsLeft = eff[1];
        for (Dice3D.Throw d : throwsL) {
          boolean hit = r.hitFaces.contains(d.face), flag = !hit && d.face == Face.FLAG;
          if (hit) { if (hitsLeft <= 0) continue; hitsLeft--; } else if (flag) { if (flagsLeft <= 0) continue; flagsLeft--; } else continue;
          ccue.ui.DiceLanding.ring(gd, d.lx, d.ly, dieU, hit);
        }
      }
      for (Dice3D.Throw d : order) Dice3D.paint(gd, d, t, dieU);
      String cap; try { cap = settled && r.result != null ? I18n.r(gm, r.result) : r.title != null ? I18n.r(gm, r.title) : ""; } catch (RuntimeException e) { cap = ""; }
      Rectangle2D box = null;   // round the dice (each group)
      for (int k = 0; k < n; k++) { Rectangle2D one = new Rectangle2D.Double(landing.pos[k][0] - dieU * 0.9, landing.pos[k][1] - dieU * 0.9, dieU * 1.8, dieU * 1.8); parts.add(one); if (box == null) box = one.getBounds2D(); else box.add(one); }
      if (box == null) { box = new Rectangle2D.Double(land.getX() - dieU, land.getY() - dieU, dieU * 2, dieU * 2); parts.add(box.getBounds2D()); }
      if (cap != null && !cap.isEmpty()) { Rectangle2D cr = ccue.ui.DiceLanding.caption(gd, cap, land.getX(), box, fightShapes, boardH(), sideColor(r.side), R, scale); if (cr != null) { parts.add(cr.getBounds2D()); box.add(cr); } }
      gd.dispose();
      if (all == null) all = box; else all.add(box);
    }
    cwBounds = all; cwParts = parts;   // a click clears them (until the next roll), a drag moves them, as the combat window
    diceRolling = moving;
    if (moving && !film) diceFlight.thrown(Math.max(0, landAt - now)); else if (!film) diceFlight.landed();
    if (moving) { if (!diceTimer.isRunning()) diceTimer.start(); } else diceTimer.stop();
  }
  /** The combat window: every roll of the current battle (attack, battle back, leader checks…), stacked beside the target. */
  /** The combat window's place (board units) while painted, a position the player dragged it to, and the rolls it was closed at. */
  Rectangle2D cwBounds; Point2D cwPos; String cwClosedAt; Point cwPress; boolean cwMoved;
  /** Identifies what the window shows: closing hides it until another roll is made. */
  String rollsKey() { Game gm = g(); return gm == null ? "" : gm.historySize() > 0 ? gm.rolls.size() + "@" + gm.turnRollStart : ""; }
  /** Each die and each caption on the table, apart: only these take a press, never the board between them (one box
   *  round every roll covered the ships beside and between the dice, so pressing such a ship moved the dice instead). */
  List<Rectangle2D> cwParts;
  boolean cwHit(Point p) {
    if (cwParts == null) return hitsUpright(cwBounds, p.x, p.y);
    for (Rectangle2D r : cwParts) if (hitsUpright(r, p.x, p.y)) return true;
    return false;
  }
  void paintCombatWindow(Graphics2D g) {
    Game gm = g();
    cwBounds = null; cwParts = null;
    if (!ViewOptions.on(Opt.COMBAT_WINDOW)) return;
    if (rollsKey().equals(cwClosedAt)) return;   // closed by the player until the next roll
    int from = Math.max(gm.battleRollStart, gm.turnRollStart);
    if (from >= gm.rolls.size()) {               // nothing rolled yet in this battle: keep the previous roll of this turn on show
      if (gm.rolls.size() <= gm.turnRollStart) return;
      from = gm.rolls.size() - 1;
    }
    List<Game.Roll> show = gm.rolls.subList(Math.max(from, gm.rolls.size() - 4), gm.rolls.size());
    if (ViewOptions.on(Opt.DICE_ON_BOARD)) { paintBoardDice(g, gm, show, gm.rolls.size() - show.size()); return; }
    Game.Roll first = show.get(0);
    Point2D at = new Point2D.Double(boardW() / 2, boardH() / 2);
    if (first.targetId > 0) { Piece t = gm.piece(first.targetId); Hex th = t.hex != null ? t.hex : lastPos.get(t.id); if (th != null) at = centre(th); }
    int dw = 46, maxN = 1; for (Game.Roll r : show) maxN = Math.max(maxN, r.faces.size());
    double w = Math.max(440, maxN * (dw + 6) + 30), h = 124, total = h * show.size() + 6 * (show.size() - 1);
    Point2D best = clearSpot(gm, show, at, w, total);
    double x = best.getX(), y = best.getY();
    if (cwPos != null) { x = Math.max(-w + 60, Math.min(cwPos.getX(), boardW() - 60)); y = Math.max(0, Math.min(cwPos.getY(), boardH() - 40)); }
    cwBounds = new Rectangle2D.Double(x, y, w, total);
    double y0 = y;
    for (Game.Roll r : show) { paintRollBox(g, r, x, y, w, h, dw); y += h + 6; }
    // close mark (the whole window closes on a click; drag it by any part to move it)
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2.4f));
    double cx = x + w - 20, cy = y0 + 15;
    g.draw(new Line2D.Double(cx - 6, cy - 6, cx + 6, cy + 6)); g.draw(new Line2D.Double(cx - 6, cy + 6, cx + 6, cy - 6));
  }
  /** Where the combat window goes: clear of every unit and leader in or near the battle (the targets and their
   *  neighbours, the ordered pieces, the hexes and pieces the current decision offers), as near the target as possible. */
  private String cwSpotKey; private Point2D cwSpot;
  Point2D clearSpot(Game gm, List<Game.Roll> show, Point2D at, double w, double h) {
    Decision d = gm.decision();
    String key = gm.historySize() + "|" + gm.rolls.size() + "|" + (d == null ? "" : d.kind + "" + d.hexes + d.pieces) + "|" + selected + "|" + flipped + "|" + (int) w + "x" + (int) h;
    if (key.equals(cwSpotKey)) return cwSpot;
    Set<Hex> busy = new HashSet<>();
    for (Game.Roll r : show) if (r.targetId > 0) {
      Piece t = gm.piece(r.targetId); Hex th = t.hex != null ? t.hex : lastPos.get(t.id);
      if (th != null) { busy.add(th); busy.addAll(gm.board.neighbours(th)); }
    }
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && (p.ordered || p.detached || (selected != null && p.id == selected))) {
      busy.add(p.hex);
      if (!p.isLeader() && p.side == gm.active()) try { busy.addAll(gm.targets(p)); } catch (RuntimeException e) { /* not in a battle phase */ }
    }
    if (d != null) {
      busy.addAll(d.hexes);
      for (int id : d.pieces) { Piece p = gm.piece(id); if (p.hex != null) busy.add(p.hex); }
      if (d.subject > 0) { Piece p = gm.piece(d.subject); if (p.hex != null) { busy.add(p.hex); busy.addAll(gm.board.neighbours(p.hex)); } }
    }
    List<Point2D> discs = new ArrayList<>(); for (Hex hx : busy) discs.add(centre(hx));
    List<Point2D> others = new ArrayList<>();   // other pieces: avoided too where the board allows
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && !busy.contains(p.hex)) others.add(centre(p.hex));
    double rr = R * 0.9, bestScore = Double.MAX_VALUE; Point2D best = new Point2D.Double(10, 10);
    double maxX = Math.max(10, boardW() - w - 10), maxY = Math.max(BAND, boardH() - h - BAND);
    for (double y = BAND; y <= maxY + 0.1; y += 16) for (double x = 10; x <= maxX + 0.1; x += 16) {
      int hits = 0;
      for (Point2D c : discs) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr) hits++;
      }
      int near = 0;
      for (Point2D c : others) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr * 0.6) near++;
      }
      double cx = x + w / 2, cy = y + h / 2;
      double score = hits * 1e7 + near * 1e4 + at.distance(cx, cy);
      if (score < bestScore) { bestScore = score; best = new Point2D.Double(x, y); }
    }
    cwSpotKey = key; cwSpot = best;
    return best;
  }
  /** {hits, flags} of roll r that took effect (NepDiceEffect), or the roll's own counts if it is not in the game's list. */
  static int[] effect(Game gm, Game.Roll r) {
    int i = gm.rolls.indexOf(r);
    if (i < 0) return new int[] { r.hits < 0 ? Integer.MAX_VALUE : r.hits, r.flags < 0 ? Integer.MAX_VALUE : r.flags };
    try { return NepDiceEffect.of(gm, i); } catch (RuntimeException e) { return new int[] { r.hits < 0 ? Integer.MAX_VALUE : r.hits, r.flags < 0 ? Integer.MAX_VALUE : r.flags }; }
  }
  void paintRollBox(Graphics2D g, Game.Roll r, double x, double y, double w, double h, int dw) {
    RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, h, 16, 16);
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(x + 5, y + 6, w, h, 16, 16));
    g.setColor(new Color(0xf6f0dc)); g.fill(box);
    Color sc = r.side == null ? Color.DARK_GRAY : sideColor(r.side);
    g.setColor(sc); g.fill(new RoundRectangle2D.Double(x, y, w, 30, 16, 16)); g.fill(new Rectangle2D.Double(x, y + 15, w, 15));
    g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(2f)); g.draw(box);
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 13));
    drawWrapped(g, I18n.r(g(), r.title), x + 12, y + 20, w - 44, false);
    double dx = x + 15;
    for (Face f : r.faces) {
      BufferedImage im = face(f);
      if (im != null) g.drawImage(im, (int) dx, (int) (y + 38), dw, dw, null);
      else { g.setColor(Color.GRAY); g.fillRect((int) dx, (int) (y + 38), dw, dw); }
      dx += dw + 6;
    }
    if (r.faces.isEmpty()) { g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.ITALIC, 13)); g.drawString(I18n.t("ui.board.noDice"), (float) x + 15, (float) y + 66); }
    g.setColor(new Color(0x3a2a10)); g.setFont(new Font("SansSerif", Font.BOLD, 13));
    drawWrapped(g, I18n.r(g(), r.result), x + 15, y + h - 13, w - 30, true);
  }

  /** A line of the combat window: smaller type, then onto two lines (upwards from a foot line), never cut (core TextFit). */
  static void drawWrapped(Graphics2D g, String s, double x, double y, double w, boolean up) {
    g.setFont(ccue.ui.TextFit.fitLines(g, ccue.ui.TextFit.shrink(g, g.getFont(), s, (int) w, 10), s, (int) w, 2, 9));
    FontMetrics fm = g.getFontMetrics(); int n = ccue.ui.TextFit.count(fm, s, (int) w);
    ccue.ui.TextFit.draw(g, s, x, up ? y - (n - 1) * fm.getHeight() : y, w, -1);
  }
  static void drawCentred(Graphics2D g, String s, double x, double y, int halo) {
    FontMetrics fm = g.getFontMetrics(); float sx = (float) (x - fm.stringWidth(s) / 2.0);
    Color c0 = g.getColor();
    if (halo > 0) {
      g.setColor(new Color(255, 255, 240, 210));
      for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(s, sx + dx * 1.6f, (float) y + dy * 1.6f);
    }
    g.setColor(c0);
    g.drawString(s, sx, (float) y);
  }

  // ---------------------------------------------------------------- pinned aids (right-click › Show the unit's aid)

  void paintAids(Graphics2D g) {
    Game gm = g();
    for (Iterator<Integer> it = aids.iterator(); it.hasNext();) {
      Piece u = gm.piece(it.next());
      if (u.gone || u.hex == null) { it.remove(); continue; }
      JLabel lab = new JLabel("<html>" + MiniAid.unit(gm, u) + "<br><font size=2>" + I18n.t("ui.board.aidCloseHint") + "</font></html>");
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor(u.side), 3), BorderFactory.createEmptyBorder(2, 4, 2, 4)));
      BufferedImage sticker = art(u);
      Dimension d = lab.getPreferredSize();
      int iw = sticker == null ? 0 : 58;
      Point2D bp = centre(u.hex);
      Point2D p = toScreen(bp.getX(), bp.getY());
      double rr = R * scaleAt(bp);
      double w = d.width + iw, h = Math.max(d.height, iw);
      double x = p.getX() + rr * 0.9, y = p.getY() - h / 2;
      if (x + w > getWidth() - 4) x = p.getX() - rr * 0.9 - w;
      y = Math.max(4, Math.min(y, getHeight() - h - 4));
      g.setColor(new Color(0, 0, 0, 80)); g.fill(new Rectangle2D.Double(x + 4, y + 5, w, h));
      g.setColor(new Color(0xf6f0dc)); g.fill(new Rectangle2D.Double(x, y, w, h));
      if (sticker != null) g.drawImage(sticker, (int) x + 3, (int) (y + (h - 52) / 2), 52, 52 * sticker.getHeight() / sticker.getWidth(), null);
      lab.setSize(d);
      Graphics2D lg = (Graphics2D) g.create((int) (x + iw), (int) y, d.width, d.height);
      lab.paint(lg); lg.dispose();
    }
  }

  // ---------------------------------------------------------------- hover

  String hoverHtml(Hex at) {
    Game gm = g();
    if (!ccue.ui.UnitDetails.full()) {   // Unit summary on hover (core v0.224.0): the small label (side, ship type, strength); Shift for the full details
      Piece su = gm.unitAt(at), sl = gm.leaderAt(at);
      String hint = ccue.ui.UnitDetails.hint() ? "<br><font size=2 color='#8a8a8a'>" + I18n.t("ui.unitDetails.hint") + "</font>" : "";   // until Shift has been used three times
      if (su != null) return "<html><b>" + I18n.cap(I18n.piece(gm, su)) + "</b><br>" + I18n.t("ui.hover.blocks", su.blocks) + (sl != null ? "<br>" + I18n.piece(gm, sl) : "") + hint + "</html>";
      if (sl != null) return "<html><b>" + I18n.cap(I18n.piece(gm, sl)) + "</b>" + hint + "</html>";
      boolean plain = gm.board.terrain(at) == Board.Terrain.CLEAR && (gm.board.label(at) == null || gm.board.label(at).isEmpty()) && !gm.board.hasRamparts(at);
      return plain ? null : "<html><b>" + I18n.cap(I18n.place(gm, at)) + "</b></html>";
    }
    StringBuilder sb = new StringBuilder("<html>");
    boolean full = ViewOptions.on(Opt.ACCESSIBLE_TEXT);
    Piece u = gm.unitAt(at), l = gm.leaderAt(at);
    // core standard "Hover leaves out open ground" (v0.132.0): plain open sea, with nothing in the hex that changes it, is not named
    boolean plain = gm.board.terrain(at) == Board.Terrain.CLEAR && (gm.board.label(at) == null || gm.board.label(at).isEmpty()) && !gm.board.hasRamparts(at);
    if (plain && u == null && l == null) return null;
    if (!plain) sb.append("<b>").append(I18n.cap(full ? I18n.describe(gm, at) : I18n.place(gm, at))).append("</b><br>");
    if (u != null) {
      sb.append(MiniAid.unit(gm, u));
      if (u.ordered) sb.append("<br><font size=2>").append(I18n.t("ui.board.hover.ordered")).append(u.moved > 0 ? I18n.t("ui.board.stateMoved", u.moved) : "")
        .append(u.battled ? I18n.t("ui.board.stateBattled") : u.noBattle ? I18n.t("ui.board.stateMayNotBattle") : "").append("</font>");
    } else if (l != null) sb.append(I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l))).append(l.ordered ? I18n.t("ui.board.hover.leaderOrdered") : "");
    if (!plain) sb.append("<hr>").append(MiniAid.terrain(gm, at));
    Decision d = gm.decision();
    if (d != null && d.kind == Kind.COMBAT && selected != null) {
      Piece a = gm.piece(selected);
      if (gm.targets(a).contains(at)) sb.append("<br><font color='#aa1111'><b>").append(I18n.t("ui.dice", gm.previewDice(a, at))).append("</b></font>");
    }
    return sb.append("</html>").toString();
  }

  void showHover() {
    if (hover == null || g() == null || !isShowing() || (!ccue.ui.UnitDetails.summary() && !ccue.ui.UnitDetails.full())) return;   // Shift always works (core v0.224.0)
    Game gm = g();
    Piece u = gm.unitAt(hover), l = gm.leaderAt(hover);
    Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
    String html = hoverHtml(hover);
    if (html == null) { Magnifier.hide(); return; }   // plain open sea: nothing to say
    boolean full = ccue.ui.UnitDetails.full();
    JComponent card = Magnifier.piece(u == null ? null : art(u), l == null ? null : art(l), html);
    Window w = SwingUtilities.getWindowAncestor(this);
    if (full && (u != null || l != null) && w != null && w.isShowing()) {   // a ship's full details: beside its hex and its neighbours, never over them (core UnitDetails)
      Point2D cc = centre(hover), ts = toScreen(cc.getX(), cc.getY()); Point us = new Point((int) Math.round(ts.getX()), (int) Math.round(ts.getY()));
      SwingUtilities.convertPointToScreen(us, this);
      Point place = ccue.ui.UnitDetails.place(card.getPreferredSize(), us, R * scaleAt(cc), new Rectangle(w.getLocationOnScreen(), w.getSize()));
      Magnifier.show(this, "shift" + hover, card, place);
      ccue.ui.UnitDetails.shownFull();   // counts towards the Shift hint going (core v0.224.0)
      return;
    }
    Magnifier.show(this, hover, card, new Point(sp.x + 22, sp.y + 22));
  }

  // ---------------------------------------------------------------- input

  void click(Hex h, MouseEvent e) {
    flushOrderWait(e == null || e.getClickCount() < 2);   // a take-back waiting: a double-click drops it, any other click makes it first
    Game gm = g(); Decision d = gm.decision();
    if (d == null) return;
    if (overrideMovePiece != null) { String id = overrideMovePiece; overrideMovePiece = null; panel.overrideWithReason("PLACE", id, h.toString()); return; }
    if (manualClick(gm, h, e)) return;   // the Manual level: a piece of a side in Manual
    if (!c.canActOn(d)) return;
    if (e.getClickCount() >= 2 && skipToNextPhase(gm, d, h, e)) return;   // double-click: on to the next phase
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    boolean leaderClick = l != null && onLeader(h, e);
    switch (d.kind) {
      case ORDER: {
        // the hex orders its unit (an attached leader goes with it); a click on the leader's own block orders the leader
        // separately (to detach)
        Piece p = leaderClick ? l : u != null ? u : l;
        if (p == null) return;
        if (!p.ordered && !p.detached && !d.pieces.contains(p.id)) {
          if (p == u && l != null && d.pieces.contains(l.id)) p = l;   // only the leader can take an order
          else { if (p.side == d.side && c.canAct(d.side)) panel.flash(I18n.t("ui.order.cannot", I18n.piece(gm, p))); return; }   // never a silent click (core v0.251.0)
        }
        if (!c.canActPiece(d, p)) { panel.flash(I18n.t("ui.panel.notYourSection")); return; }
        if (orderSwap != null && fullOrdersClick(gm, d, p)) return;   // a swap waiting for its ordered ship
        if (p.ordered || p.detached) { orderedClick(gm, d, p, e); return; }   // core OrderedClick (v0.251.0): take the order back, visibly
        if (ordersFull(gm, d) && fullOrdersClick(gm, d, p)) return;   // every order given: a swap
        toggleOrder(p); return;
      }
      case MOVE: {
        if (selected == null && d.canDecline && d.subject > 0) selected = d.subject;
        if (selected != null && strikeTarget != null) {   // the hex to ram or Diekplus from
          int id = selected; boolean dk = strikeDiek; Hex t = strikeTarget;
          if (strikeApproaches(gm.piece(id)).contains(h)) { sendStrike(id, h, t, dk); return; }
          strikeTarget = null; repaint();
          if (h.equals(t)) return;
        }
        if (selected != null) {   // an enemy ship: ram it, or pass through it (Diekplus)
          int id = selected; Piece sp = gm.piece(id);
          boolean ram = gm.ramOptions(sp).containsKey(h), diek = gm.diekOptions(sp).containsKey(h);
          if (ram && diek) {
            JPopupMenu m = new JPopupMenu();
            m.add(item(I18n.t("ui.panel.ram"), () -> strike(id, h, false)));
            m.add(item(I18n.t("ui.panel.diekplus"), () -> strike(id, h, true)));
            m.show(this, e.getX(), e.getY()); return;
          }
          if (ram || diek) { strike(id, h, diek); return; }
        }
        if (selected != null && gm.destinations(gm.piece(selected)).containsKey(h)) {
          int id = selected; selected = null;
          act(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()));
          Decision nd = g().decision();   // the unit can move on (Move-Fire-Move, a leader joining…): keep it picked
          if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id) && !g().destinations(g().piece(id)).isEmpty()) selected = id;
          repaint(); return;
        }
        if (d.subject == 0 && enemyClick(gm, d, h, u, l, e)) return;   // an enemy one of the ordered ships can battle: on to combat (CLICK_THROUGH)
        if (selected != null && u == null && l == null) { String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.MOVE, h); if (rn != null) panel.flash(rn); }   // why not (core RulesNote)
        Integer pick = null;
        if (leaderClick && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        else if (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u))) pick = u.id;
        else if (l != null && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        if (pick != null && !c.canActPiece(d, gm.piece(pick))) { panel.flash(I18n.t("ui.panel.notYourSection")); pick = null; }
        if (d.canDecline && d.subject > 0 && pick == null) return;   // after a Diekplus only that ship moves
        selected = Objects.equals(pick, selected) ? null : pick; strikeTarget = null; repaint(); panel.refresh(); return;
      }
      case COMBAT: {
        if (selected != null && gm.targets(gm.piece(selected)).contains(h)) { attack(selected, h); return; }
        if (u != null && u.side == gm.active() && u.ordered && !Objects.equals(whyShownFor, u.id)) {   // an ordered ship with no battle: why, and what a second click does (core v0.206.0)
          String why = RuleNotes.rule(gm.whyNoBattle(u));
          if (why != null) { whyShownFor = u.id; selected = null; panel.flash(why + "." + (gm.canUnorder(u) ? " " + I18n.t("ui.panel.noBattleAgainUnorder") : "")); repaint(); panel.refresh(); return; }
        }
        whyShownFor = null;
        if (selected != null && (u != null || l != null)) { String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.ATTACK, h); if (rn != null) panel.flash(rn); }   // why not (core RulesNote)
        selected = (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u)) && !Objects.equals(selected, u.id)) ? u.id : null;   // an ordered unit may be picked to take its order back
        if (selected != null && !c.canActPiece(d, u)) { panel.flash(I18n.t("ui.panel.notYourSection")); selected = null; }
        repaint(); panel.refresh(); return;
      }
      case EPIC_INITIATIVE: {   // Field General's Initiative: the unit (or leader) the result applies to
        Piece p = u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
        if (p != null) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
        return;
      }
      case SOLO_FIRST_STRIKE: {   // Power of Three: the First Strike unit, then its adjacent target
        if (selected != null && soloFsTargets(gm, gm.piece(selected)).contains(h)) { attack(selected, h); return; }
        selected = (u != null && d.pieces.contains(u.id) && !Objects.equals(selected, u.id)) ? u.id : null;
        repaint(); panel.refresh(); return;
      }
      case RESPOND: {
        if (u == null || u.id != d.subject) return;
        JPopupMenu m = new JPopupMenu();
        for (String o : d.options) m.add(item(GamePanel.respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o))));
        m.show(this, e.getX(), e.getY()); return;
      }
      case IGNORE_FLAGS: if (u != null && u.id == d.subject) ignoreMenu(d, e); return;
      case RETREAT: case EVADE: if (d.hexes.contains(h)) act(new Action(Action.Type.RETREAT, h.toString())); else if (d.subject > 0) { String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(d.subject), ccue.engine.RulesNote.Kind.RETREAT, h); if (rn != null) panel.flash(rn); } return;
      case LEADER_RETREAT: if (d.hexes.contains(h)) act(new Action(Action.Type.LEADER_RETREAT, h.toString())); return;
      case PLACE_LEADER: if (d.hexes.contains(h)) act(new Action(Action.Type.SELECT_HEX, h.toString())); return;
      case ADVANCE: if (d.hexes.contains(h)) { act(new Action(Action.Type.ADVANCE, h.toString())); return; } stayByClick(d, u); return;
      case BONUS_ATTACK: if (d.hexes.contains(h)) { act(new Action(Action.Type.BONUS_ATTACK, h.toString())); return; } stayByClick(d, u); return;
      case LEADER_CHECK: if (l != null && l.id == d.subject) act(new Action(Action.Type.ROLL)); return;
      case CHAMPION_BLOCK:
      case SELECT_PIECE: {
        Piece p = u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
        if (p != null && c.canActPiece(d, p)) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
        return;
      }
      default:
    }
  }

  /** The unit's menu when it must decide on flags: retreat in full, or ignore 1 or more (as the prompt's buttons). */
  void ignoreMenu(Decision d, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    for (int i = d.least; i <= d.max; i++) { final int n = i; m.add(item(i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))))); }
    m.show(this, e.getX(), e.getY());
  }

  /**
   * Double-click on a piece (setting "Double-click"): end the current phase where that is legitimate (orders are done,
   * movement ends), but only if the piece can act in the next phase; then the piece gets its single click there. The
   * skip is tried on a copy of the game first: if the piece could not act, or (setting "only if it can be undone") the
   * skip would roll dice or draw cards, nothing happens.
   */
  /** A copy of the game to try a double-click's skip on (core DoubleClick.Trial). */
  static final class Trial implements ccue.ui.DoubleClick.Trial<Action> {
    final Game g; Trial(Game g) { this.g = g; }
    public void apply(Action a) { g.apply(a.fresh()); }   // a fresh copy: the skip's actions, applied for real afterwards, keep none of the trial's dice
    public boolean lastRevealed() { return g.lastStepRevealed(); }
  }
  boolean skipToNextPhase(Game gm, Decision d, Hex h, MouseEvent e) {
    String mode = ViewOptions.doubleClick();
    if ("NONE".equals(mode) || !c.canFinish(d)) return false;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = u != null && !(l != null && onLeader(h, e)) ? u : l;
    if (p == null || p.side != d.side) return false;
    List<Action> skip = new ArrayList<>();
    switch (d.kind) {
      case ORDER: if (!p.ordered && d.pieces.contains(p.id)) skip.add(new Action(Action.Type.ORDER, String.valueOf(p.id))); skip.add(new Action(Action.Type.ORDERS_DONE)); break;
      case MOVE: skip.add(new Action(Action.Type.MOVES_DONE)); break;
      default: return false;
    }
    // core DoubleClick (v0.183.0; Mark, 30 Dec 2026, "End movement anyway"): ordering always ends; movement ends
    // whenever the side can battle at all, the piece then gets its single click in the new phase
    final Game base = gm;
    ccue.ui.DoubleClick.Verdict v = ccue.ui.DoubleClick.judge(mode, skip, d.kind == Kind.ORDER, () -> new Trial(base.again()),
        t -> { Decision nd = t.g.decision(); return nd != null && (nd.kind == Kind.MOVE || nd.kind == Kind.COMBAT) && !nd.pieces.isEmpty(); });
    if (v == ccue.ui.DoubleClick.Verdict.PASS) return false;
    if (v == ccue.ui.DoubleClick.Verdict.NOTHING) return true;
    if (v == ccue.ui.DoubleClick.Verdict.ASK && JOptionPane.showConfirmDialog(this, I18n.t("ui.dblclick.confirm"), I18n.t("ui.dblclick.confirmTitle"),
        JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) return true;
    for (Action a : skip) act(a);
    Decision now = g().decision();
    if (now != null && c.canActOn(now)) { selected = null; click(h, new MouseEvent(this, MouseEvent.MOUSE_CLICKED, e.getWhen(), e.getModifiersEx(), e.getX(), e.getY(), 1, false, e.getButton())); }
    return true;
  }

  // ---------------------------------------------------------------- clicks move on to the next step (core PlayFlow, v0.143.0)
  /** The ordered ships that have not moved and could not battle from where they stand, outlined after an enemy was
   *  clicked in movement (a second click on that enemy battles anyway); when, and the enemy's hex. Also the ships that
   *  could battle a clicked enemy, when more than one could. */
  List<Integer> stillToMove = new ArrayList<>(); long stillAt; Hex stillEnemy;
  static final long STILL_MS = 6000;
  final javax.swing.Timer stillTimer = new javax.swing.Timer(60, ev -> { if (System.currentTimeMillis() - stillAt > STILL_MS) { stillToMove.clear(); ((javax.swing.Timer) ev.getSource()).stop(); } repaint(); });
  /** A ship waiting to take an order given to another (a swap, with every order given), or null. */
  Integer orderSwap;
  /** No further order can be given: none left on the card, or every ship that could take one has it. */
  static boolean ordersFull(Game g, Decision d) {
    if (d.max == 0) return true;
    for (int id : d.pieces) if (!g.piece(id).ordered) return false;
    return true;
  }
  /**
   * Every order given (standard "Clicks move on to the next step", as CCN; option CLICK_THROUGH): a click on an ordered
   * piece ends the ordering and picks it up to move; on an unordered one, a swap (its order from the next ordered piece
   * clicked; the same piece again keeps the orders as they are).
   */
  boolean fullOrdersClick(Game gm, Decision d, Piece p) {
    if (!ViewOptions.on(ViewOptions.Opt.CLICK_THROUGH) || p == null || p.side != d.side || !c.canAct(d.side)) return false;
    if (orderSwap != null) {
      Piece nw = gm.piece(orderSwap); orderSwap = null;
      if (nw == null || p.id == nw.id || !p.ordered) { panel.flash(I18n.t("ui.board.swapKept")); repaint(); return true; }
      act(new Action(Action.Type.UNORDER, String.valueOf(p.id)));
      act(new Action(Action.Type.ORDER, String.valueOf(nw.id)));
      Game ng = g(); Piece got = ng == null ? null : ng.piece(nw.id);
      if (got != null && got.ordered) panel.note(I18n.t("ui.board.swapDone", I18n.piece(ng, ng.piece(p.id)), I18n.piece(ng, got)));
      repaint(); return true;
    }
    if (p.ordered) {   // on to movement, this piece picked up
      act(new Action(Action.Type.ORDERS_DONE));
      Game ng = g(); Decision nd = ng == null ? null : ng.decision();
      if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(p.id)) selected = p.id;
      repaint(); panel.refresh(); return true;
    }
    // an unordered piece: could it take an order in place of one given? (tried on a copy)
    boolean ok = false;
    for (Piece q : gm.pieces()) {
      if (!q.ordered || q.side != d.side || !gm.canUnorder(q)) continue;
      try { Game t = gm.again(); t.apply(new Action(Action.Type.UNORDER, String.valueOf(q.id))); t.apply(new Action(Action.Type.ORDER, String.valueOf(p.id))); ok = t.piece(p.id).ordered; } catch (RuntimeException ex) { ok = false; }
      break;
    }
    if (!ok) return false;
    orderSwap = p.id;
    panel.note(I18n.t("ui.board.swapOrder", I18n.piece(gm, p)));
    repaint(); return true;
  }
  /**
   * Movement, an enemy clicked (standard "Clicks move on to the next step"; core PlayFlow.enemyClick): when an ordered
   * ship could battle it once movement ends, movement ends and that attack is made as the same click would in the
   * combat phase. Ships that have not moved and could not battle from where they stand are outlined first; a second
   * click on the enemy goes on anyway. With more than one possible attacker, they are outlined to pick from. A ram or
   * Diekplus on the enemy is tried first (the click handler's own), so this never takes one away.
   */
  boolean enemyClick(Game gm, Decision d, Hex h, Piece u, Piece l, MouseEvent e) {
    if (!ViewOptions.on(ViewOptions.Opt.CLICK_THROUGH) || e == null || !c.canAct(d.side)) return false;
    Piece en = u != null ? u : l;
    if (en == null || en.side == d.side) return false;
    Game t;
    try { t = gm.again(); t.apply(new Action(Action.Type.MOVES_DONE)); } catch (RuntimeException ex) { return false; }
    if (t.lastStepRevealed()) return false;   // ending movement would roll or draw: not on a click
    Decision td = t.decision();
    if (td == null || td.kind != Kind.COMBAT || !c.canAct(td.side)) return false;
    List<Integer> att = new ArrayList<>();
    for (int id : td.pieces) { Piece a = t.piece(id); if (a != null && !a.isLeader() && t.targets(a).contains(h)) att.add(id); }
    if (att.isEmpty()) { panel.flash(I18n.t("ui.board.noneCanBattle", I18n.piece(gm, en))); return true; }
    List<Integer> still = new ArrayList<>();
    for (int id : d.pieces) {
      Piece q = gm.piece(id), tq = t.piece(id);
      if (q == null || q.isLeader() || q.moved > 0 || tq == null || !t.targets(tq).isEmpty()) continue;
      still.add(id);
    }
    boolean again = h.equals(stillEnemy) && System.currentTimeMillis() - stillAt < STILL_MS;
    if (ccue.engine.PlayFlow.enemyClick(still.size(), again) == ccue.engine.PlayFlow.OUTLINE) {
      stillToMove = still; stillAt = System.currentTimeMillis(); stillEnemy = h; stillTimer.restart();
      List<String> names = new ArrayList<>(); for (int id : still) names.add(I18n.piece(gm, gm.piece(id)));
      panel.note(I18n.t("ui.board.stillToMove", String.join(", ", names), I18n.t(still.size() == 1 ? "ui.board.stillHas" : "ui.board.stillHave"), I18n.piece(gm, en)));
      repaint(); return true;
    }
    stillToMove = new ArrayList<>(); stillEnemy = null; stillTimer.stop();
    selected = null;
    act(new Action(Action.Type.MOVES_DONE));
    Game ng = g(); Decision nd = ng == null ? null : ng.decision();
    if (nd == null || nd.kind != Kind.COMBAT) { repaint(); return true; }
    if (att.size() > 1) {   // the player picks the attacker: the ships that could are outlined
      stillToMove = new ArrayList<>(att); stillAt = System.currentTimeMillis(); stillEnemy = null; stillTimer.restart();
      panel.note(I18n.t("ui.board.pickWhich", I18n.piece(ng, en))); repaint(); return true;
    }
    selected = att.get(0);
    click(h, e);   // as the click on the target in the combat phase
    return true;
  }
  /** The ships still to move (or the possible attackers), outlined, pulsing, for a moment. */
  void paintStillToMove(Graphics2D g) {
    if (stillToMove.isEmpty() || g() == null) return;
    double ph = (System.currentTimeMillis() - stillAt) / 500.0, a = 0.55 + 0.45 * Math.abs(Math.sin(ph * Math.PI));
    for (int id : stillToMove) {
      Piece q = g().piece(id); if (q == null || q.hex == null) continue;
      Path2D hp = hexPath(centre(q.hex), R - 2);
      g.setColor(new Color(255, 150, 20, (int) (90 * a))); g.fill(hp);
      g.setColor(new Color(255, 120, 0, (int) (255 * a))); g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, (float) (ph * 8))); g.draw(hp);
    }
  }
  /**
   * A single click on a ship (or admiral) that has its order, while ordering (core OrderedClick, v0.251.0; Mark, 2 Jan
   * 2027, all games: "Take the order back, visibly"). Every order given (and clicks move on): on to movement, this ship
   * picked up, as before. Otherwise, where the rules let it go: its outline dims at once, and after the double-click time
   * (a second click is the double-click instead) the order is taken back and the game says so; where the rules keep it,
   * nothing changes and the game says why.
   */
  void orderedClick(Game gm, Decision d, Piece p, MouseEvent e) {
    boolean allGiven = ordersFull(gm, d) && ViewOptions.on(ViewOptions.Opt.CLICK_THROUGH);
    switch (ccue.ui.OrderedClick.judge(allGiven, takeBackWorks(gm, p))) {
      case MOVE_ON: fullOrdersClick(gm, d, p); return;
      case REFUSE: panel.flash(keptWhy(gm, p)); return;
      default:
    }
    final int id = p.id, step = gm.historySize(); final Hex at = p.hex;
    Runnable back = () -> {   // checked again when the wait ends: the same step, the ship still there and still ordered
      Game now = g(); if (now == null || now.historySize() != step) return;
      Piece q; try { q = now.piece(id); } catch (RuntimeException ex) { return; }
      if (q == null || !Objects.equals(q.hex, at) || !(q.ordered || q.detached)) return;
      toggleOrder(q);
      Game ng = g(); if (ng != null && !ng.piece(id).ordered && !ng.piece(id).detached) panel.note(I18n.t("ui.order.takenBack", I18n.piece(ng, ng.piece(id))));
    };
    if (e != null && e.getClickCount() == 1 && !"NONE".equals(ViewOptions.doubleClick()) && c.canFinish(d)) {   // a second click within the wait is the double-click
      pendingRun = back;
      orderWait.start(id, () -> { Runnable r = pendingRun; pendingRun = null; if (r != null) r.run(); repaint(); });
      repaint(); return;
    }
    back.run(); repaint();
  }
  /** The take-back waiting for the double-click time (core OrderedClick.Pending). */
  final ccue.ui.OrderedClick.Pending orderWait = new ccue.ui.OrderedClick.Pending(); private Runnable pendingRun;
  /** Any other click first: the waiting take-back is made now; a double-click: it is dropped (the double-click goes on). */
  void flushOrderWait(boolean run) { if (!orderWait.waiting()) return; orderWait.cancel(); Runnable r = pendingRun; pendingRun = null; if (run && r != null) r.run(); repaint(); }
  /** The rules let this ship's order be taken back now (tried on a copy). */
  boolean takeBackWorks(Game gm, Piece p) {
    if (!gm.canUnorder(p)) return false;
    try { Game t = gm.again(); t.apply(new Action(Action.Type.UNORDER, String.valueOf(p.id))); return true; } catch (RuntimeException ex) { return false; }
  }
  /** Why the rules keep a piece's order (never a silent click). */
  String keptWhy(Game gm, Piece p) {
    String n = I18n.piece(gm, p);
    if (p.isLeader()) return I18n.t("ui.order.keptLeader", n);
    Piece l = p.hex == null ? null : gm.leaderAt(p.hex);
    if (l != null && l.ordered) return I18n.t("ui.order.keptLeaderUnit", n, I18n.piece(gm, l));
    return I18n.t("ui.order.fixed", n);
  }
  private String hintKey; private boolean hintTakes;
  /** Over an ordered ship while orders remain: "Take back this order", or why the rules keep it (core v0.251.1); null otherwise. */
  String takeBackHint(Hex h, MouseEvent e) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (h == null || d == null || d.kind != Kind.ORDER || !c.canActOn(d)) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h), p = l != null && onLeader(h, e) ? l : u != null ? u : l;
    if (p == null || !(p.ordered || p.detached) || !c.canActPiece(d, p)) return null;
    String key = System.identityHashCode(gm) + "|" + gm.historySize() + "|" + p.id;   // tried on a copy once per step and ship, not at every mouse move
    if (!key.equals(hintKey)) { hintKey = key; hintTakes = takeBackWorks(gm, p); }
    switch (ccue.ui.OrderedClick.judge(ordersFull(gm, d) && ViewOptions.on(ViewOptions.Opt.CLICK_THROUGH), hintTakes)) {
      case TAKE_BACK: return I18n.t("ui.order.takeBackHint");
      case REFUSE: return keptWhy(gm, p);
      default: return null;
    }
  }
  /** The swap waiting: the piece to take an order ringed. */
  void paintOrderSwap(Graphics2D g) {
    if (orderSwap == null || g() == null) return;
    Decision d = g().decision(); if (d == null || d.kind != Kind.ORDER) { orderSwap = null; return; }
    Piece p = g().piece(orderSwap); if (p == null || p.hex == null) return;
    Path2D hp = hexPath(centre(p.hex), R - 2);
    g.setColor(new Color(255, 150, 20, 70)); g.fill(hp);
    g.setColor(new Color(255, 120, 0)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, 0)); g.draw(hp);
  }

  void toggleOrder(Piece p) {
    act(new Action(p.ordered || p.detached ? Action.Type.UNORDER : Action.Type.ORDER, String.valueOf(p.id)));
    if (p.detached) panel.note(I18n.t("ui.panel.detached", I18n.piece(g(), p)));   // make a detach order unmistakable
  }
  void attack(int att, Hex h) {
    selected = null;
    Action a = new Action(Action.Type.ATTACK, String.valueOf(att), h.toString());
    if (clickToRoll(att, h, () -> act(a))) return;
    act(a);
  }
  /** The history size when a Click to Roll preview went up (the preview goes if the game moves on). */
  int previewAt = -1;
  /** Click to Roll (core RollPreview, v0.82.0; as CCA): the dice and the symbols that hit, by the target, before the
   *  attack is sent; Cancel sends nothing and leaves the ship picked. False: not wanted here (the attack goes at once). */
  boolean clickToRoll(int att, Hex h, Runnable go) {
    Game gm = g();
    if (panel == null || film || gm == null || !ViewOptions.on(ViewOptions.Opt.CLICK_TO_ROLL) || java.awt.GraphicsEnvironment.isHeadless()) return false;
    Piece a = gm.piece(att), d = gm.unitAt(h); if (d == null) d = gm.leaderAt(h);
    if (a == null || d == null || a.hex == null) return false;
    int n = gm.diceByRules(a, d), dist = Board.distance(a.hex, h);
    boolean close = dist <= 1;
    ccue.ui.RollPreview.Spec s = new ccue.ui.RollPreview.Spec(close ? I18n.t("ui.roll.preview.close", I18n.piece(gm, a), I18n.piece(gm, d)) : I18n.t("ui.roll.preview.ranged", I18n.piece(gm, a), I18n.piece(gm, d), dist), n);
    for (Face f : gm.hitFaces(a, d)) s.hit(ccue.ui.SharpIcon.of(face(f), 22, 22), I18n.t("face." + f.name()));
    if (d.isLeader()) s.why(I18n.t("ui.roll.preview.leader"));
    else if (d.kind != null) s.flags(I18n.t("ui.roll.preview.flags", I18n.piece(gm, d), d.kind.retreat));
    previewAt = gm.historySize();
    final int stepAt = previewAt, id = att;
    Point2D c0 = centre(h);
    Point2D s0 = toScreen(c0.getX(), c0.getY()); Point at = new Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY()));
    ccue.ui.RollPreview.show(this, at, s, I18n::t, go, () -> { Game now = g(); if (now != null && now.historySize() == stepAt) { selected = id; repaint(); if (panel != null) panel.refresh(); } });
    return true;
  }
  void act(Action a) {
    try { c.act(a); } catch (IllegalArgumentException ex) { panel.flash(I18n.err(g(), ex)); }
    panel.refresh();
  }
  static JMenuItem item(String s, Runnable r) { JMenuItem i = new JMenuItem(s); i.addActionListener(ev -> r.run()); return i; }

  // ---------------------------------------------------------------- the Manual level (as CCA UE #32 / CCN UE #282)
  /** The piece at h this player may change by hand in Manual (a ship; with Shift, or alone there, its Leader), or null. */
  Piece manualPiece(Hex h, MouseEvent e) {
    Game gm = g(); if (gm == null || h == null || panel == null || film || !gm.anyManual()) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = l != null && (e.isShiftDown() || u == null) ? l : u;
    return p != null && c.canCorrect(p.side) ? p : null;
  }
  /** A click in Manual: the target of Attack…, the hex of Move to…, or a piece of a side in Manual: ordered by the first
   *  click, marked to attack by the second (then the target's click), its order cancelled by a third. False: not Manual's. */
  boolean manualClick(Game gm, Hex h, MouseEvent e) {
    if (panel == null || film || !gm.anyManual()) { manualAttacker = null; manualMovePiece = null; return false; }
    if (manualMovePiece != null) { String id = manualMovePiece; manualMovePiece = null; manual("PLACE", id, h.toString()); return true; }
    if (manualAttacker != null) {
      int at = manualAttacker; manualAttacker = null;
      Piece t = gm.unitAt(h) != null ? gm.unitAt(h) : gm.leaderAt(h);
      if (t != null && t.id == at) { manual("ORDER", String.valueOf(at), "0"); return true; }   // a third click cancels its order
      if (t != null && t.side != gm.piece(at).side) panel.manualCombat(gm.piece(at), t); else panel.flash(I18n.t("ui.manual.noTarget"));
      return true;
    }
    Piece mp = manualPiece(h, e);
    if (mp == null) return false;
    if (!mp.ordered) manual("ORDER", String.valueOf(mp.id), "1");
    else if (!mp.isLeader()) { manualAttacker = mp.id; panel.flash(I18n.t("ui.manual.clickTarget", I18n.piece(gm, mp))); }
    else manual("ORDER", String.valueOf(mp.id), "0");
    return true;
  }
  /** A change made in Manual: at once, logged, with "Manual" as its reason. */
  void manual(String op, String... args) {
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual");
    act(new Action(Action.Type.OVERRIDE, a.toArray(new String[0])));
    repaint();
  }
  /** Right-click: the unit's aid and umpire overrides. */
  void contextMenu(MouseEvent e, Hex h) { JPopupMenu m = menuFor(e, h); if (m != null) m.show(this, e.getX(), e.getY()); }
  /** The right-click menu for a hex (null: none). */
  JPopupMenu menuFor(MouseEvent e, Hex h) {
    if (h == null || g() == null) return null;
    Game gm = g();
    JPopupMenu m = new JPopupMenu();
    JMenuItem title = new JMenuItem(I18n.cap(I18n.describe(gm, h))); title.setEnabled(false); m.add(title);
    Piece au = gm.unitAt(h);
    // the ship's actions in its menu (core UnitMenu, v0.183.0; Mark, 30 Dec 2026, "right-click, choose option, release"):
    // one of my ships while I move is selected as by a click, and the strip's buttons for it are offered here too
    Decision dd = gm.decision();
    if (panel != null && au != null && dd != null && dd.kind == Kind.MOVE && au.side == dd.side && c.canActOn(dd) && dd.pieces.contains(au.id)) {
      selected = au.id; repaint(); panel.refresh();
      ccue.ui.UnitMenu.mirror(m, panel.answers);
    }
    if (panel != null && dd != null && dd.kind == Kind.ORDER && c.canActOn(dd))   // core v0.250.0: an order is taken back here (or by Back), never by a click
      for (Piece p : new Piece[] { au, gm.leaderAt(h) })
        if (p != null && gm.canUnorder(p) && c.canActPiece(dd, p)) m.add(item(I18n.t("ui.board.takeBackOrder", I18n.piece(gm, p)), () -> toggleOrder(p)));
    if (au != null) m.add(item(I18n.t(aids.contains(au.id) ? "ui.board.hideAid" : "ui.board.showAid"), () -> { if (!aids.remove(au.id)) aids.add(au.id); repaint(); }));
    // Manual: this side's pieces are changed at once, each a logged override, no reason asked and no agreement
    if (panel != null && gm.historySize() > 0 && gm.anyManual()) {
      for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) {
        if (p == null || !c.canCorrect(p.side)) continue;
        String id = String.valueOf(p.id), who = I18n.piece(gm, p);
        m.addSeparator();
        if (!p.isLeader()) {
          m.add(item(I18n.t("ui.manual.takeHit", who), () -> { if (p.blocks <= 1) manual("REMOVE", id); else manual("BLOCKS", id, String.valueOf(p.blocks - 1)); }));
          JMenuItem rec = item(I18n.t("ui.manual.recoverHit", who), () -> manual("BLOCKS", id, String.valueOf(p.blocks + 1)));
          rec.setEnabled(p.blocks < Math.max(p.kind.blocks, p.startBlocks)); m.add(rec);
        }
        m.add(item(I18n.t(p.ordered ? "ui.manual.unorder" : "ui.manual.order", who), () -> manual("ORDER", id, p.ordered ? "0" : "1")));
        m.add(item(I18n.t("ui.manual.moveTo", who), () -> { manualMovePiece = id; panel.flash(I18n.t("ui.board.clickToPlace", who)); }));
        m.add(item(I18n.t("ui.manual.eliminate", who), () -> manual("REMOVE", id)));
        if (!p.isLeader()) m.add(item(I18n.t("ui.manual.attack", who), () -> { manualAttacker = p.id; panel.flash(I18n.t("ui.manual.clickTarget", who)); }));
      }
      if (gm.unitAt(h) == null || gm.leaderAt(h) == null) {   // a lost piece of a side in Manual brought back here
        JMenu back = new JMenu(I18n.t("ui.manual.bringBack"));
        for (Piece p : gm.pieces()) if (p.gone && c.canCorrect(p.side) && (p.isLeader() ? gm.leaderAt(h) == null : gm.unitAt(h) == null)) back.add(item(I18n.piece(gm, p), () -> manual("BACK", String.valueOf(p.id), h.toString())));
        if (back.getItemCount() > 0) { m.addSeparator(); m.add(back); }
      }
    }
    if (panel != null && gm.historySize() > 0 && !gm.anyManual() && (c.canAct(Side.TOP) || c.canAct(Side.BOTTOM))) for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) {
      if (p == null) continue;
      JMenu o = new JMenu(I18n.t("ui.board.override", I18n.piece(gm, p)));
      String id = String.valueOf(p.id);
      o.add(item(I18n.t("ui.board.placeElsewhere"), () -> { overrideMovePiece = id; panel.flash(I18n.t("ui.board.clickToPlace", I18n.piece(gm, p))); }));
      if (!p.isLeader()) {
        JMenu bl = new JMenu(I18n.t("ui.board.setBlocks"));
        for (int i = 1; i <= Math.max(p.kind.blocks, p.startBlocks); i++) { final int n = i; bl.add(item(n == p.blocks ? I18n.t("ui.board.blocksCurrent", n) : String.valueOf(n), () -> panel.overrideWithReason("BLOCKS", id, String.valueOf(n)))); }
        o.add(bl);
      }
      o.add(item(I18n.t("ui.board.remove"), () -> panel.overrideWithReason("REMOVE", id)));
      m.add(o);
    }
    return m;
  }
  /** A hex's middle on this canvas. */
  Point screenOf(Hex h) { Point2D c = centre(h), s = toScreen(c.getX(), c.getY()); return new Point((int) Math.round(s.getX()), (int) Math.round(s.getY())); }
}
