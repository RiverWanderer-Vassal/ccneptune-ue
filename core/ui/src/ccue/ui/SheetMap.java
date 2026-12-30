package ccue.ui;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;

/**
 * A battlefield drawn as on GMT's printed setup sheets (Mark, 10 Nov 2026: the EPIC and Grand Battle sheets): a tan
 * frame, white hexes with thin grey outlines, the official terrain tiles, black dashed section lines, each side's name on
 * a ribbon at its edge, each unit as its block sticker with its type code in capitals beside it, each Leader as a star in
 * his army's colour with his name in italic, place names in a serif.
 *
 * <p>Core since v0.160.0 (from CCN UE; Mark, 30 Dec 2026: GMT-style maps for every game's scenarios, as Napoleonics
 * draws them): every game draws its scenarios' sheets with it, Community
 * ones included, printed sheet or not. Nothing here knows a game's types: the game fills a {@link Sheet} (where the hexes are, its terrain as a painter, the pieces
 * with their art, codes and colours) and {@link #paint} draws it. Geometry is pointy-top hexes of radius r in the
 * caller's units.
 */
public final class SheetMap {
  private SheetMap() {}
  /** Every sheet's {@link Sheet#clashes} added up since start (for a game's sweep over all its scenarios). */
  /** -Dccue.sheetDebug=true: each clash counted is printed with the Leaders' names (games' sheet sweeps). */
  static final boolean DEBUG = Boolean.getBoolean("ccue.sheetDebug");
  public static final java.util.concurrent.atomic.AtomicInteger CLASHES = new java.util.concurrent.atomic.AtomicInteger();
  /** Leaders' names placed away from their own star (see stray), counted for the games' sheet sweeps. */
  public static final java.util.concurrent.atomic.AtomicInteger STRAYS = new java.util.concurrent.atomic.AtomicInteger();

  // ---------------------------------------------------------------- palette (measured from the printed sheets)
  public static final Color TAN = new Color(0xC4A26C), TAN_EDGE = new Color(0x5A4B33), PAPER = Color.WHITE, GRID = new Color(0xBDB8B6);
  public static final Color INK = new Color(0x2B2928), SUB_LINE = new Color(0x77736F);

  /** The whole sheet, as the game describes it. */
  public static final class Sheet {
    /** The hex radius, in the caller's units. */
    public final double r;
    /** The tan frame round the battlefield. */
    public Rectangle2D frame;
    /** Each hex's centre (drawn white with a grey outline under the terrain). */
    public final List<Point2D> hexes = new ArrayList<>();
    /** The game's terrain over the white hexes: its tiles, watercourses, works. */
    public Consumer<Graphics2D> terrain;
    /** Section lines: x, top, bottom, and 1 for a lighter sub-section line. */
    public final List<double[]> sections = new ArrayList<>();
    public final List<Ribbon> ribbons = new ArrayList<>();
    public final List<Unit> units = new ArrayList<>();
    public final List<Leader> leaders = new ArrayList<>();
    public final List<Label> labels = new ArrayList<>();
    /** Anything the game draws over the pieces (a closed area, say). */
    public Consumer<Graphics2D> over;
    /** The measurements to draw it by: the EPIC sheets' (the default) or a 13 x 9 scenario book's. */
    public Layout layout = EPIC;
    /** How light the battlefield is at a point, 0 (black) to 1 (white), as painted under the names (the white hexes, the
     *  tiles, the water), or null: so a name is set where it can be read and in an ink that shows on what is under it
     *  (Mark, 18 Dec 2026: labels "white on white" where GMT prints black on the white). */
    public java.util.function.ToDoubleFunction<Point2D> shade;
    /** After {@link SheetMap#paint}: how many Leaders' names still cover a unit's type code or another name (0 on a
     *  good sheet). */
    public int clashes;
    /** Leaders' names that read as not theirs: more than half a hex from the star, or nearer another star or an enemy unit. */
    public int strays;
    public Sheet(double r) { this.r = r; }
  }
  /** A side's name on a ribbon, centred on (x, y). */
  public static final class Ribbon {
    public final String text; public final double x, y; public final Color fill, ink, edge;
    public Ribbon(String text, double x, double y, Color fill, Color ink, Color edge) { this.text = text; this.x = x; this.y = y; this.fill = fill; this.ink = ink; this.edge = edge; }
  }
  /** A unit: its sticker centred in the hex, its type code above it (a side at the top of the sheet) or below. */
  public static final class Unit {
    public final Point2D at; public final BufferedImage art; public final String code; public final Color ink; public final boolean codeAbove;
    /** A dashed frame round the sticker (the sheets' Portuguese, on another army's blocks). */
    public boolean dashed;
    /** A round counter printed beside the sticker, overlapping its edge (CCN: the French Conscript counter), or null;
     *  on the sticker's left when badgeLeft, else its right. */
    public BufferedImage badge;
    public boolean badgeLeft;
    public Unit(Point2D at, BufferedImage art, String code, Color ink, boolean codeAbove) { this.at = at; this.art = art; this.code = code; this.ink = ink; this.codeAbove = codeAbove; }
  }
  /** A Leader: a star in the hex (beside the unit's sticker when he is with one) and his name in italic. */
  public static final class Leader {
    public final Point2D at; public final boolean withUnit, top; public final Color fill, edge, ink; public final String name;
    public Leader(Point2D at, boolean withUnit, boolean top, Color fill, Color edge, Color ink, String name) { this.at = at; this.withUnit = withUnit; this.top = top; this.fill = fill; this.edge = edge; this.ink = ink; this.name = name; }
  }
  /** A place name centred on (x, y), turned by angle; spacing: extra room between letters (a hill or a stream's name);
   *  a line break ("\n") sets it on two lines (a lake's name). size is its capital height. */
  public static final class Label {
    public final String text; public final double x, y, angle, size, spacing; public final Color ink; public final boolean italic, halo;
    /** Other places the name may go, in order of preference, when (x, y) is not clear of the pieces and the names before it. */
    public final List<Point2D> spots = new ArrayList<>();
    /** The name's words at each of those places (null: as text): a long name over two lines where one hex holds it. */
    public final List<String> spotText = new ArrayList<>();
    /** Placed by the white under it (Mark, 18 Dec 2026: "near to the location but ideally in white space, so that plain
     *  black text can be read"): of its clear places, the one over the most white, the nearer ones first on a tie. */
    public boolean preferWhite;
    /** The place's own hex centre, for how near each place is (null: the order alone). */
    public Point2D home;
    /** A water's name where it cannot be set on its own water (clear of the pieces, wholly on the blue): this name instead,
     *  placed by the white (GMT's blue italic beside the canal; Mark, 18 Dec 2026, GB10's Canal of Languedoc). */
    public Label fallback;
    /** Set across a gap (between a water's stretches): its width is no cost. */
    public boolean across;
    Label as(String t) { Label l = new Label(t, x, y, angle, size, spacing, ink, italic, halo); return l; }
    public Label(String text, double x, double y, double angle, double size, double spacing, Color ink, boolean italic, boolean halo) {
      this.text = text; this.x = x; this.y = y; this.angle = angle; this.size = size; this.spacing = spacing; this.ink = ink; this.italic = italic; this.halo = halo;
    }
  }

  // ---------------------------------------------------------------- the GMT layout (measured from GMT's printed sheets)
  /*
   * Measured from GMT's printed EPIC and Grand Battle setup sheets (Mark's scans, 22 EPIC and the Austerlitz Grand
   * Battle; Nov 2026): medians over every piece found, as fractions of the hex radius r, offsets from the hex centre
   * (y down). "Top" is a side whose baseline is at the top of the sheet; a side at the bottom is the mirror image.
   * 1,337 stickers, 705 type codes, 249 stars, 133 names.
   */
  /** A sticker's side (its width; the stickers are square). */
  public static final double STICKER = 0.98;
  /** The sticker's centre below the hex centre (a side at the top: its code goes above it). */
  public static final double STICKER_DROP = 0.10;
  /** A type code's capital height, and its centre above the hex centre (a side at the top; below for the bottom side). */
  public static final double CODE_CAP = 0.23, CODE_RISE = 0.63;
  /** A round counter beside a sticker (the EPIC11 Orthez sheet's three French Conscript counters, against its hex
   *  pitch): its diameter, and its centre from the sticker's centre, across (either side) and towards the middle of the
   *  battlefield (up for a side at the bottom of the sheet). It is printed over the sticker's edge. */
  public static final double BADGE = 0.96, BADGE_DX = 0.62, BADGE_DY = 0.20;
  /** A Leader's star (outer radius). */
  public static final double STAR = 0.36;
  /** The star of a Leader with a unit: beside the sticker, overlapping its edge, a little towards the middle of the
   *  battlefield (a side at the top: below the hex centre); on the sticker's left, else its right where that is clear
   *  (the sheets: 63% left). */
  public static final double STAR_UNIT_DX = 0.61, STAR_UNIT_DY_TOP = 0.14, STAR_UNIT_DY_BOTTOM = 0.035;
  /** The star of a Leader on his own: a little towards the middle of the battlefield. */
  public static final double STAR_ALONE_DY = 0.20;
  /** A Leader's name: its capital height, and its centre from the star's: beyond the star away from the sticker
   *  (with a unit), towards his own baseline (alone). */
  public static final double NAME_CAP = 0.23, NAME_DY = 0.62;
  /** A place name's capital height. */
  public static final double PLACE_CAP = 0.25;
  /** The tan frame: beside the hexes, and above and below them (where the side ribbons sit, clear of the hexes). */
  public static final double FRAME_SIDE = 0.48, FRAME_END = 0.62;
  /** A side ribbon: height, least width, capital height, letter spacing. */
  public static final double RIBBON_H = 0.5, RIBBON_W = 4.5, RIBBON_CAP = 0.29, RIBBON_SPACING = 0.05;
  /** Section lines: fine black dashes. */
  public static final double SECTION_W = 0.04, SECTION_DASH = 0.23, SECTION_GAP = 0.14;

  /**
   * A set of the measurements above, so a sheet can be drawn by a printing whose layout differs: the EPIC sheets'
   * ({@link #EPIC}, the constants above) or the 13 x 9 scenario books' ({@link #BOOK}, {@link #BOOK_2012}). All as
   * fractions of the hex radius r.
   */
  public static final class Layout {
    public final String name;
    public final double sticker, stickerDrop, codeCap, codeRise, star, starUnitDx, starUnitDyTop, starUnitDyBottom, starAloneDy, nameCap, nameDy, placeCap;
    public final double frameSide, frameEnd, ribbonH, ribbonW, ribbonCap, ribbonSpacing;
    /** The ribbon's centre from the hexes' edge, outwards (EPIC: in the middle of the tan band, clear of the hexes;
     *  the books: on the hexes' edge, over the points of the first row). */
    public final double ribbonOut;
    public final double sectionW; public final Color sectionInk;
    /** The section line's dash pattern, in r (dash, gap, dash, gap...): the books' dash-dot or dashes. */
    public final double[] sectionDash;
    /** A town's name: its gap beside the hex (from the hex centre to the name's near end), and above or below it (from
     *  the hex centre to the name's middle), and its near end's offset across when above or below. */
    public final double placeBeside, placeAbove, placeAcross;
    /** A town's name above the hex before beside it (the books), or beside it first (EPIC: up right, up left, left, right). */
    public final boolean placeAboveFirst;
    /** The frame's colour (the EPIC sheets' tan; the books' pale beige). */
    public final Color tan;
    Layout(String name, Color tan, double[] p, double ribbonOut, double sectionW, Color sectionInk, double[] sectionDash, double placeBeside, double placeAbove, double placeAcross, boolean placeAboveFirst) {
      this.name = name; this.tan = tan;
      sticker = p[0]; stickerDrop = p[1]; codeCap = p[2]; codeRise = p[3]; star = p[4]; starUnitDx = p[5]; starUnitDyTop = p[6]; starUnitDyBottom = p[7]; starAloneDy = p[8];
      nameCap = p[9]; nameDy = p[10]; placeCap = p[11]; frameSide = p[12]; frameEnd = p[13]; ribbonH = p[14]; ribbonW = p[15]; ribbonCap = p[16]; ribbonSpacing = p[17];
      this.ribbonOut = ribbonOut; this.sectionW = sectionW; this.sectionInk = sectionInk; this.sectionDash = sectionDash;
      this.placeBeside = placeBeside; this.placeAbove = placeAbove; this.placeAcross = placeAcross; this.placeAboveFirst = placeAboveFirst;
    }
  }
  /** GMT's EPIC and Grand Battle setup sheets (the constants above). */
  public static final Layout EPIC = new Layout("EPIC", TAN, new double[] { STICKER, STICKER_DROP, CODE_CAP, CODE_RISE, STAR, STAR_UNIT_DX, STAR_UNIT_DY_TOP, STAR_UNIT_DY_BOTTOM,
      STAR_ALONE_DY, NAME_CAP, NAME_DY, PLACE_CAP, FRAME_SIDE, FRAME_END, RIBBON_H, RIBBON_W, RIBBON_CAP, RIBBON_SPACING }, FRAME_END / 2, SECTION_W, INK,
      new double[] { SECTION_DASH, SECTION_GAP }, 0.9, 1.0, 0.35, false);
  /*
   * The 13 x 9 maps of GMT's scenario books, measured (Nov 2026) from the 2026 reprint's Base Game scenario booklet (15
   * maps) and the Russian (20) and Austrian (20) expansion rule books, each map's hex grid fitted and every piece found
   * on it (1,487 stickers, 950 type codes, 280 stars, 127 Leader names, 101 place names); the same measuring run over
   * our own sheets of these scenarios gave the bias taken out. Medians, as fractions of r. As the EPIC sheets: the
   * sticker, its code, a lone Leader's star and the names. Unlike them: the sticker a shade larger (1.01); a Leader's
   * star with a unit sits higher on the page for both sides (the commonest place: the sticker's upper left; a side at
   * the top 0.17 up, a side at the bottom 0.35 up); place names smaller (0.23), set further from the town (1.05 beside,
   * 1.16 above or below) and above it first (above 27, beside right 21, below 15, beside left 11); a thinner frame at
   * the sides. The books print the side ribbons on the hexes' edge, over the first row's points, with a frame of only
   * 0.43 (2026) or 0.51 (2012-13) above and below, in a pale beige (#DED4BE, #DACEBE) where the EPIC sheets' is tan; here they stay in the tan band clear of the hexes, as Mark asked
   * for the sheets (10 Nov 2026), so the frame keeps the EPIC sheets' depth there.
   */
  /** The 2026 Base Game scenario booklet: a thin frame at the sides, ribbons 0.49 high, black dash-dot section lines (dash 0.22, dot 0.04, gaps 0.09). */
  public static final Layout BOOK = new Layout("BOOK", new Color(0xDED4BE), new double[] { 1.01, STICKER_DROP, CODE_CAP, CODE_RISE, STAR, STAR_UNIT_DX, -0.17, 0.35,
      STAR_ALONE_DY, NAME_CAP, NAME_DY, 0.23, 0.44, FRAME_END, 0.49, 4.46, 0.31, RIBBON_SPACING }, FRAME_END / 2, 0.03, INK,
      new double[] { 0.22, 0.09, 0.04, 0.09 }, 1.05, 1.16, 0.3, true);
  /** The 2012-13 expansion rule books (Russian, Austrian): a slightly wider frame at the sides, ribbons 0.57 high, mid-grey dashed
   *  section lines (dash 0.19, gap 0.17). */
  public static final Layout BOOK_2012 = new Layout("BOOK_2012", new Color(0xDACEBE), new double[] { 1.01, STICKER_DROP, CODE_CAP, CODE_RISE, STAR, STAR_UNIT_DX, -0.17, 0.35,
      STAR_ALONE_DY, NAME_CAP, NAME_DY, 0.23, 0.56, FRAME_END, 0.57, 4.5, 0.31, RIBBON_SPACING }, FRAME_END / 2, 0.03, new Color(0x969696),
      new double[] { 0.19, 0.17 }, 1.05, 1.16, 0.3, true);

  /** The sheet, in layers: frame, hexes, terrain, section lines, units, Leaders, the game's overlay, place names, ribbons. */
  public static void paint(Graphics2D g, Sheet s) {
    double r = s.r; Layout lay = s.layout;
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    if (s.frame != null) { g.setColor(lay.tan); g.fill(s.frame); }
    g.setColor(PAPER); for (Point2D p : s.hexes) g.fill(hex(p, r));
    g.setColor(GRID); g.setStroke(new BasicStroke((float) (r * 0.022)));
    for (Point2D p : s.hexes) g.draw(hex(p, r));
    if (s.terrain != null) { Graphics2D q = (Graphics2D) g.create(); s.terrain.accept(q); q.dispose(); }
    for (double[] l : s.sections) { if (l.length > 4 && l[4] > 0) sectionLineAcross(g, lay, l[0], l[1], l[2], r); else sectionLine(g, lay, l[0], l[1], l[2], r, l.length > 3 && l[3] > 0); }
    // the pieces' places first, then each name where it is clear of them (as the sheets set them); the names are drawn
    // last, so nothing covers one
    List<Rectangle2D> taken = new ArrayList<>();
    for (Ribbon rb : s.ribbons) taken.add(ribbonBounds(g, lay, rb, r));
    List<Rectangle2D[]> ul = new ArrayList<>(), ll = new ArrayList<>();
    for (Unit u : s.units) { Rectangle2D[] b = unitLayout(g, lay, u, r); ul.add(b); for (Rectangle2D x : b) if (x != null) taken.add(x); }
    for (Leader l : s.leaders) { Rectangle2D[] b = leaderLayout(g, lay, l, r, null, s); ll.add(b); taken.add(b[0]); }   // the stars first
    // a watercourse's or a feature's name keeps its own place (along the water, over the hill): the Leaders' names keep
    // clear of it where they can (EPIC19: D'Armagnac's name over the Canal of Languedoc)
    List<Rectangle2D> fixed = new ArrayList<>();
    for (Label l : s.labels) if (l.angle != 0 || l.spacing > 0) fixed.add(labelBounds(g, l, new Point2D.Double(l.x, l.y)));
    taken.addAll(fixed);
    List<Rectangle2D> hard = new ArrayList<>();   // what a name must never cover: the codes, the names placed
    for (Rectangle2D[] u : ul) if (u.length > 1 && u[1] != null) hard.add(u[1]);
    for (int i = 0; i < ll.size(); i++) STARS.put(s.leaders.get(i), new Point2D.Double(ll.get(i)[0].getCenterX(), ll.get(i)[0].getCenterY()));
    for (int i = 0; i < s.leaders.size(); i++) {   // then each Leader's name where it is clear
      taken.remove(ll.get(i)[0]);
      Rectangle2D[] b = leaderLayout(g, lay, s.leaders.get(i), r, taken, s, hard); ll.set(i, b); taken.add(b[0]);
      STARS.put(s.leaders.get(i), new Point2D.Double(b[0].getCenterX(), b[0].getCenterY())); if (b[1] != null) { taken.add(b[1]); hard.add(b[1]); }
    }
    taken.removeAll(fixed);
    List<Point2D> at = new ArrayList<>(); List<Label> shown = new ArrayList<>();
    for (Label l : s.labels) { at.add(null); shown.add(null); }
    // the places' names first, then a water's name that may have to leave its water (it takes what room is left)
    List<Integer> order = new ArrayList<>(); for (int i = 0; i < s.labels.size(); i++) order.add(i);
    order.sort(java.util.Comparator.comparingInt(i -> s.labels.get(i).fallback != null ? 1 : 0));
    for (int i : order) { Label l = s.labels.get(i);
      Object[] c = l.preferWhite ? placeWhite(g, l, taken, s.frame, s) : new Object[] { place(g, l, taken, s.frame, s), l };
      // a water's name is white on its water (Mark, 18 Dec 2026: "watercourse name should generally be white text on the
      // river tile, consistently"): where it does not fit there as set, closer letters, then a smaller size
      if (light(l.ink) && !onOwnWater(g, l, (Point2D) c[0], taken, s)) {
        Object[] fit = l.fallback != null ? null : fitOnWater(g, l, taken, s);
        if (fit != null) c = fit;
        else if (l.fallback != null) c = placeWhite(g, l.fallback, taken, s.frame, s);   // a canal in stretches: across the gap (Mark)
      }
      Point2D p = (Point2D) c[0]; Label v = (Label) c[1]; at.set(i, p); shown.set(i, v); taken.add(labelBounds(g, v, p));
    }
    for (int i = 0; i < ll.size(); i++) STARS.put(s.leaders.get(i), new Point2D.Double(ll.get(i)[0].getCenterX(), ll.get(i)[0].getCenterY()));
    s.clashes = 0;   // Leaders' names that still cover a unit's code or another name (checked by the games' sheet sweeps)
    for (int i = 0; i < ll.size(); i++) { Rectangle2D nb = ll.get(i)[1]; if (nb == null) continue;
      for (Rectangle2D[] u : ul) if (u.length > 1 && u[1] != null && u[1].intersects(nb)) { s.clashes++; if (DEBUG) System.out.println("  code clash: " + s.leaders.get(i).name); }
      for (int j = i + 1; j < ll.size(); j++) if (ll.get(j)[1] != null && ll.get(j)[1].intersects(nb)) { s.clashes++; if (DEBUG) System.out.println("  name clash: " + s.leaders.get(i).name + " / " + s.leaders.get(j).name); } }
    CLASHES.addAndGet(s.clashes);
    s.strays = 0;
    for (int i = 0; i < ll.size(); i++) { Rectangle2D nb = ll.get(i)[1]; if (nb == null) continue;
      String why = stray(s, s.leaders.get(i), ll.get(i)[0], nb);
      if (why != null) { s.strays++; STRAYS.incrementAndGet(); if (DEBUG) System.out.println("  stray name: " + s.leaders.get(i).name + " (" + why + ")"); } }
    for (int i = 0; i < s.units.size(); i++) unit(g, lay, s.units.get(i), ul.get(i), r, s);
    for (int i = 0; i < s.leaders.size(); i++) leader(g, lay, s.leaders.get(i), ll.get(i), r, s);
    if (s.over != null) { Graphics2D q = (Graphics2D) g.create(); s.over.accept(q); q.dispose(); }
    for (int i = 0; i < s.labels.size(); i++) label(g, shown.get(i), at.get(i), s);
    for (Ribbon rb : s.ribbons) ribbon(g, lay, rb, r);
    if (s.frame != null) { g.setColor(TAN_EDGE); g.setStroke(new BasicStroke((float) (r * 0.03))); g.draw(s.frame); }
  }

  // ---------------------------------------------------------------- pieces
  /** A font whose capitals are cap high. */
  public static Font serifCap(int style, double cap) {
    Font f = serif(style, 100);
    double h = new TextLayout("H", f, new java.awt.font.FontRenderContext(null, true, true)).getBounds().getHeight();
    return serif(style, 100 * cap / h);
  }
  /** Where a unit's sticker, code and round counter go: {sticker, code (null: none), counter (null: none)}. */
  static Rectangle2D[] unitLayout(Graphics2D g, Layout lay, Unit u, double r) {
    double side = lay.sticker * r, x = u.at.getX(), y = u.at.getY() + (u.codeAbove ? 1 : -1) * lay.stickerDrop * r;
    double w = side, h = side;
    // GMT's sheets print every sticker the same height, so artillery (28 x 22 mm on the block) is wider than infantry,
    // not shorter (Mark, 11 Nov 2026: "why are artillery blocks disproportionately small?"; measured on the B001 book map)
    if (u.art != null) { double a = u.art.getWidth() / (double) u.art.getHeight(); w = side * a; }
    Rectangle2D box = new Rectangle2D.Double(x - w / 2, y - h / 2, w, h);
    Rectangle2D badge = null;
    if (u.badge != null) {
      double d = BADGE * r, bx = x + (u.badgeLeft ? -1 : 1) * BADGE_DX * r, by = y + (u.codeAbove ? 1 : -1) * BADGE_DY * r;
      badge = new Rectangle2D.Double(bx - d / 2, by - d / 2, d, d);
    }
    if (u.code == null || u.code.isEmpty()) return new Rectangle2D[] { box, null, badge };
    g.setFont(serifCap(Font.PLAIN, lay.codeCap * r));
    double cap = lay.codeCap * r, cw = advance(g, u.code, r * 0.012), cy = u.at.getY() + (u.codeAbove ? -1 : 1) * lay.codeRise * r;
    return new Rectangle2D[] { box, new Rectangle2D.Double(u.at.getX() - cw / 2, cy - cap / 2, cw, cap), badge };
  }
  /** A unit's sticker with a fine dark edge, and its code in capitals over or under it. */
  static void unit(Graphics2D g, Layout lay, Unit u, Rectangle2D[] at, double r, Sheet s) {
    Rectangle2D box = at[0]; double w = box.getWidth(), h = box.getHeight();
    if (u.art != null) g.drawImage(u.art, (int) Math.round(box.getX()), (int) Math.round(box.getY()), (int) Math.round(w), (int) Math.round(h), null);
    else { g.setColor(new Color(0xE8E2D4)); g.fill(box); }
    if (u.dashed) {
      double o = r * 0.06; Rectangle2D d = new Rectangle2D.Double(box.getX() - o, box.getY() - o, w + 2 * o, h + 2 * o);
      g.setColor(PAPER); g.setStroke(new BasicStroke((float) (r * 0.05))); g.draw(d);
      g.setColor(INK); g.setStroke(new BasicStroke((float) (r * 0.022), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { (float) (r * 0.07), (float) (r * 0.05) }, 0)); g.draw(d);
    }
    g.setColor(INK); g.setStroke(new BasicStroke((float) (r * 0.022))); g.draw(box);
    if (at.length > 2 && at[2] != null) { Rectangle2D b = at[2]; g.drawImage(u.badge, (int) Math.round(b.getX()), (int) Math.round(b.getY()), (int) Math.round(b.getWidth()), (int) Math.round(b.getHeight()), null); }
    if (at[1] == null) return;
    g.setFont(serifCap(Font.PLAIN, lay.codeCap * r));
    // GMT prints the codes black and bare. Over a tile, a soft light halo (Mark, 11 Nov 2026: "hard to read the unit
    // codes - black on hill"), thin enough that the letters stay black, not white outlines (Mark, 18 Dec 2026); on the
    // white, none
    tileText(g, u.code, at[1].getCenterX(), at[1].getMaxY(), u.ink, r * 0.012, haloFor(s, at[1], r));
  }
  /** Where a Leader's star and name go: {star, name (null: none)}, as measured from the sheets; a name not clear there
   *  goes to the star's other side, then beside it. */
  static Rectangle2D[] leaderLayout(Graphics2D g, Layout lay, Leader l, double r, List<Rectangle2D> taken, Sheet s) { return leaderLayout(g, lay, l, r, taken, s, null); }
  /** hard: the units' type codes and the names already placed, which a name must never cover; only where the usual
   *  places would cover one is the name moved further (so a sheet changes only there). */
  static Rectangle2D[] leaderLayout(Graphics2D g, Layout lay, Leader l, double r, List<Rectangle2D> taken, Sheet s, List<Rectangle2D> hard) {
    double x = l.at.getX(), y = l.at.getY(), sr = lay.star * r;
    List<Point2D> stars = new ArrayList<>();
    if (l.withUnit) for (int side : new int[] { -1, 1 }) stars.add(new Point2D.Double(x + side * lay.starUnitDx * r, y + (l.top ? lay.starUnitDyTop : -lay.starUnitDyBottom) * r));
    else stars.add(new Point2D.Double(x, y + (l.top ? lay.starAloneDy : -lay.starAloneDy) * r));
    Point2D c0 = stars.get(0);
    Rectangle2D sb0 = new Rectangle2D.Double(c0.getX() - sr, c0.getY() - sr, 2 * sr, 2 * sr);
    if (taken == null) return new Rectangle2D[] { sb0, null };
    boolean named = l.name != null && !l.name.isEmpty();
    g.setFont(serifCap(Font.ITALIC, lay.nameCap * r));
    double cap = lay.nameCap * r, nw = named ? advance(g, l.name, 0) : 0;
    // with a unit: the name beyond the star, away from the code (under it at the top of the sheet); alone: towards his
    // baseline. Not clear there: the star's other side, then the star's other place.
    boolean down = l.withUnit == l.top;
    Rectangle2D firstChoice = null;
    for (Point2D c : stars) {
      double sx = c.getX(), sy = c.getY();
      Rectangle2D sb = new Rectangle2D.Double(sx - sr, sy - sr, 2 * sr, 2 * sr);
      Rectangle2D first = new Rectangle2D.Double(sx - nw / 2, sy + (down ? 1 : -1) * lay.nameDy * r - cap / 2, nw, cap);
      Rectangle2D other = new Rectangle2D.Double(sx - nw / 2, sy - (down ? 1 : -1) * lay.nameDy * r - cap / 2, nw, cap);
      Rectangle2D side = new Rectangle2D.Double(sx < x ? sx - sr - r * 0.06 - nw : sx + sr + r * 0.06, sy - cap / 2, nw, cap);
      if (firstChoice == null) firstChoice = first;
      if (!clear(sb, taken, l.at, sb0)) continue;
      if (!named) return new Rectangle2D[] { sb, null };
      for (Rectangle2D b : new Rectangle2D[] { first, other, side }) if (clear(b, taken, null, sb0) && !overWater(s, b) && stray(s, l, sb, b) == null) return new Rectangle2D[] { sb, b };
    }
    // nowhere clear and off the water: the first clear place, then the first
    for (Point2D c : stars) {
      double sx = c.getX(), sy = c.getY();
      Rectangle2D sb = new Rectangle2D.Double(sx - sr, sy - sr, 2 * sr, 2 * sr);
      if (!clear(sb, taken, l.at, sb0) || !named) continue;
      Rectangle2D first = new Rectangle2D.Double(sx - nw / 2, sy + (down ? 1 : -1) * lay.nameDy * r - cap / 2, nw, cap);
      Rectangle2D other = new Rectangle2D.Double(sx - nw / 2, sy - (down ? 1 : -1) * lay.nameDy * r - cap / 2, nw, cap);
      Rectangle2D side = new Rectangle2D.Double(sx < x ? sx - sr - r * 0.06 - nw : sx + sr + r * 0.06, sy - cap / 2, nw, cap);
      for (Rectangle2D b : new Rectangle2D[] { first, other, side }) if (clear(b, taken, null, sb0) && stray(s, l, sb, b) == null) return new Rectangle2D[] { sb, b };
    }
    Rectangle2D[] fallback = { sb0, named ? firstChoice : null };
    if (!named || hard == null || clear(fallback[1], hard, null, null) && stray(s, l, sb0, fallback[1]) == null) return fallback;
    // still nowhere clear (a crowded row: Samurai Battles MY03, a name over the code of the unit above): slid sideways
    // from the star, then the star's far side, then a little smaller, so a name never covers a code or another name;
    // always near its own star (Samurai Battles MY11: a name two hexes off read as another unit's)
    String[] two = twoLines(l.name);
    double w2 = two == null ? 0 : Math.max(advance(g, two[0], 0), advance(g, two[1], 0));
    for (boolean anyFree : new boolean[] { true, false }) {   // first clear of everything, then clear of codes and names
      for (double k : new double[] { 1, 0.8 })
        for (Point2D c : stars) {
          double sx = c.getX(), sy = c.getY(), ch = cap * k, w = nw * k;
          Rectangle2D sb = new Rectangle2D.Double(sx - sr, sy - sr, 2 * sr, 2 * sr);
          if (!clear(sb, taken, l.at, sb0) || !named) continue;
          for (Rectangle2D b : tries(lay, sx, sy, x, sr, r, w, ch, down, false))
            if ((anyFree ? clear(b, taken, null, sb0) : clear(b, hard, null, null)) && inFrame(s, b) && stray(s, l, sb, b) == null) return new Rectangle2D[] { sb, b };
        }
      // then over two lines beside the star, a little smaller if need be: a smaller name or two lines rather than a
      // distant one (Mark's coordinator, 30 Dec 2026)
      if (two != null)
        for (double k : new double[] { 1, 0.85, 0.7 })
          for (Point2D c : stars) {
            double sx = c.getX(), sy = c.getY();
            Rectangle2D sb = new Rectangle2D.Double(sx - sr, sy - sr, 2 * sr, 2 * sr);
            if (!clear(sb, taken, l.at, sb0)) continue;
            for (Rectangle2D b : twoLineTries(lay, sx, sy, x, sr, r, w2 * k, cap * k, down, two))
              if ((anyFree ? clear(b, taken, null, sb0) : clear(b, hard, null, null)) && inFrame(s, b) && stray(s, l, sb, b) == null) return new Rectangle2D[] { sb, b };
          }
    }
    // still nothing (Samurai Battles G04, G34, G38: two Leaders side by side, each star in the other's way): any star
    // place, smaller, a step further, on one line or two, clear of the codes and names and still near; else, near, the
    // place that covers least of them; else the place that covers least
    // a crowded row of Leaders with long names: then up to a hex off (never nearer another star or an enemy unit)
    Rectangle2D[] best = fallback, bestNear = null, wider = null; double bestOver = overlap(fallback[1], hard), bestNearOver = Double.MAX_VALUE;
    if (stray(s, l, sb0, fallback[1], 1) == null) { bestNear = fallback; bestNearOver = bestOver; }
    for (double k : new double[] { 1, 0.8, 0.7, 0.6 })
      for (Point2D c : stars) {
        double sx = c.getX(), sy = c.getY(), ch = cap * k, w = nw * k;
        Rectangle2D sb = new Rectangle2D.Double(sx - sr, sy - sr, 2 * sr, 2 * sr);
        List<Rectangle2D> all = tries(lay, sx, sy, x, sr, r, w, ch, down, true);
        if (two != null) all.addAll(twoLineTries(lay, sx, sy, x, sr, r, w2 * k, ch, down, two));
        for (Rectangle2D b : all) {
          if (!inFrame(s, b)) continue;
          double o = overlap(b, hard);
          if (o == 0 && stray(s, l, sb, b) == null) return new Rectangle2D[] { sb, b };
          boolean inHex = stray(s, l, sb, b, 1) == null;
          if (o == 0 && inHex && wider == null) wider = new Rectangle2D[] { sb, b };
          if (inHex && o < bestNearOver) { bestNearOver = o; bestNear = new Rectangle2D[] { sb, b }; }
          if (o < bestOver) { bestOver = o; best = new Rectangle2D[] { sb, b }; }
        }
      }
    return wider != null ? wider : bestNear != null ? bestNear : best;
  }
  static boolean inFrame(Sheet s, Rectangle2D b) { return s == null || s.frame == null || s.frame.contains(b); }
  /** A name over two lines: its place, and the words of each line. */
  static final class TwoLines extends Rectangle2D.Double {
    final String[] lines; final double cap;
    TwoLines(double x, double y, double w, double cap, String[] lines) { super(x, y, w, cap * (2 + LINE_GAP)); this.lines = lines; this.cap = cap; }
  }
  /** The room between a two-line name's lines, in capital heights. */
  static final double LINE_GAP = 0.45;
  /** A name split at the space nearest its middle (null: one word). */
  static String[] twoLines(String name) {
    if (name == null) return null;
    int best = -1;
    for (int i = name.indexOf(' '); i >= 0; i = name.indexOf(' ', i + 1)) if (best < 0 || Math.abs(i - name.length() / 2.0) < Math.abs(best - name.length() / 2.0)) best = i;
    return best < 0 ? null : new String[] { name.substring(0, best).trim(), name.substring(best + 1).trim() };
  }
  /** The places tried for a two-line name of width w: either side of the star, then under or over it. */
  static List<Rectangle2D> twoLineTries(Layout lay, double sx, double sy, double x, double sr, double r, double w, double ch, boolean down, String[] two) {
    List<Rectangle2D> tries = new ArrayList<>(); double h = ch * (2 + LINE_GAP);
    tries.add(new TwoLines(sx < x ? sx - sr - r * 0.06 - w : sx + sr + r * 0.06, sy - h / 2, w, ch, two));
    tries.add(new TwoLines(sx < x ? sx + sr + r * 0.06 : sx - sr - r * 0.06 - w, sy - h / 2, w, ch, two));
    for (int dir : new int[] { down ? 1 : -1, down ? -1 : 1 })
      for (double f : new double[] { 0, 0.5, -0.5 }) {
        double top = dir > 0 ? sy + lay.nameDy * r - ch / 2 : sy - lay.nameDy * r + ch / 2 - h;
        tries.add(new TwoLines(sx - w / 2 + f * w, top, w, ch, two));
      }
    return tries;
  }
  /** The places tried for a name of w x ch beside a star at sx, sy: above and below it, slid sideways by half and a
   *  whole name's width, then on either side; far adds rows a further step away. */
  static List<Rectangle2D> tries(Layout lay, double sx, double sy, double x, double sr, double r, double w, double ch, boolean down, boolean far) {
    List<Rectangle2D> tries = new ArrayList<>();
    for (double step : far ? new double[] { 1, 1.9 } : new double[] { 1 })
      for (int dir : new int[] { down ? 1 : -1, down ? -1 : 1 })
        for (double f : new double[] { 0, 0.5, -0.5, 1, -1 }) tries.add(new Rectangle2D.Double(sx - w / 2 + f * w, sy + dir * step * lay.nameDy * r - ch / 2, w, ch));
    tries.add(new Rectangle2D.Double(sx < x ? sx - sr - r * 0.06 - w : sx + sr + r * 0.06, sy - ch / 2, w, ch));
    tries.add(new Rectangle2D.Double(sx < x ? sx + sr + r * 0.06 : sx - sr - r * 0.06 - w, sy - ch / 2, w, ch));
    return tries;
  }
  /** Why a name at nb reads as not Leader i's (null: it reads as his): its nearest edge more than one hex from his star
   *  sb, or nearer another Leader's star or an enemy unit's middle than his star. */
  static String stray(Sheet s, Leader l, Rectangle2D sb, Rectangle2D nb) { return stray(s, l, sb, nb, NEAR); }
  /** As stray, with the name's nearest edge up to near hexes from the star. */
  static String stray(Sheet s, Leader l, Rectangle2D sb, Rectangle2D nb, double near) {
    if (sb == null || nb == null) return null;
    double r = s.r, own = gap(nb, sb.getCenterX(), sb.getCenterY());
    if (own > near * HEX * r) return String.format("%.2f hex from his star", own / (HEX * r));
    if (s == null || s.leaders == null) return null;
    for (int j = 0; j < s.leaders.size(); j++) { if (s.leaders.get(j) == l) continue; Point2D o = STARS.get(s.leaders.get(j)); if (o != null && gap(nb, o.getX(), o.getY()) < own) return "nearer " + s.leaders.get(j).name + "'s star"; }
    for (Unit u : s.units) { if (u.codeAbove == l.top || u.at.distance(l.at) < r * 0.5) continue; if (gap(nb, u.at.getX(), u.at.getY()) < own) return "nearer the enemy unit at " + Math.round(u.at.getX()) + "," + Math.round(u.at.getY()); }
    return null;
  }
  /** How far (x, y) is from the nearest point of b (0: inside it). */
  static double gap(Rectangle2D b, double x, double y) {
    return Math.hypot(Math.max(Math.max(b.getMinX() - x, x - b.getMaxX()), 0), Math.max(Math.max(b.getMinY() - y, y - b.getMaxY()), 0));
  }
  /** How far a name's nearest edge may be from its star, in hexes (Samurai Battles MY11: a name two hexes off read as
   *  another unit's). */
  static final double NEAR = 0.5;
  /** One hex: the distance between two hexes' centres, in hex radii. */
  static final double HEX = Math.sqrt(3);
  /** Each Leader's star centre as placed on the sheet being laid out (for stray). */
  static final java.util.Map<Leader, Point2D> STARS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
  /** How much of b the rectangles in hard cover (0: none). */
  static double overlap(Rectangle2D b, List<Rectangle2D> hard) {
    double o = 0;
    for (Rectangle2D h : hard) { Rectangle2D i = b.createIntersection(h); if (i.getWidth() > 0 && i.getHeight() > 0) o += i.getWidth() * i.getHeight(); }
    return o;
  }
  /** b meets nothing taken (but the Leader's own unit's sticker, under the hex centre own, and his own first star). */
  static boolean clear(Rectangle2D b, List<Rectangle2D> taken, Point2D own, Rectangle2D self) {
    for (Rectangle2D t : taken) {
      if (t == self || own != null && t.contains(own)) continue;
      if (t.intersects(b)) return false;
    }
    return true;
  }
  /** A Leader's star in his army's colour (the Austrians' and Portuguese white, outlined), his name in italic. */
  static void leader(Graphics2D g, Layout lay, Leader l, Rectangle2D[] at, double r, Sheet s) {
    Rectangle2D sb = at[0]; double sr = sb.getWidth() / 2;
    Shape st = star(sb.getCenterX(), sb.getCenterY(), sr);
    g.setColor(l.fill); g.fill(st);
    g.setColor(l.edge); g.setStroke(new BasicStroke((float) (r * (l.fill.equals(Color.WHITE) ? 0.035 : 0.02)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER)); g.draw(st);
    if (at[1] == null) return;
    if (at[1] instanceof TwoLines) {
      TwoLines t = (TwoLines) at[1]; g.setFont(serifCap(Font.ITALIC, t.cap));
      double halo = Math.max(r * 0.02, haloFor(s, at[1], r));
      tileText(g, t.lines[0], t.getCenterX(), t.getY() + t.cap, l.ink, 0, halo);
      tileText(g, t.lines[1], t.getCenterX(), t.getMaxY(), l.ink, 0, halo);
      return;
    }
    g.setFont(serifCap(Font.ITALIC, at[1].getHeight()));   // its place's height: the usual cap, or a little smaller where crowded
    tileText(g, l.name, at[1].getCenterX(), at[1].getMaxY(), l.ink, 0, Math.max(r * 0.02, haloFor(s, at[1], r)));
  }
  public static Shape star(double x, double y, double r) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < 10; i++) { double rr = i % 2 == 0 ? r : r * 0.4, an = Math.toRadians(-90 + 36 * i); double px = x + rr * Math.cos(an), py = y + rr * Math.sin(an); if (i == 0) p.moveTo(px, py); else p.lineTo(px, py); }
    p.closePath(); return p;
  }

  // ---------------------------------------------------------------- the sheet's furniture
  /** A section line: fine black dashes across the battlefield (the layout's pattern and ink); a Grand Battle
   *  sub-section line the same, in grey. */
  public static void sectionLine(Graphics2D g, Layout lay, double x, double y0, double y1, double r, boolean sub) {
    g.setColor(sub ? SUB_LINE : lay.sectionInk);
    float[] dash = new float[lay.sectionDash.length]; for (int i = 0; i < dash.length; i++) dash[i] = (float) (r * lay.sectionDash[i]);
    g.setStroke(new BasicStroke((float) (r * lay.sectionW * (sub ? 0.8 : 1)), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, dash, 0));
    g.draw(new Line2D.Double(x, y0, x, y1));
  }
  /** A section line across the sheet (PF02 London, played from left to right). */
  public static void sectionLineAcross(Graphics2D g, Layout lay, double y, double x0, double x1, double r) {
    g.setColor(lay.sectionInk);
    float[] dash = new float[lay.sectionDash.length]; for (int i = 0; i < dash.length; i++) dash[i] = (float) (r * lay.sectionDash[i]);
    g.setStroke(new BasicStroke((float) (r * lay.sectionW), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, dash, 0));
    g.draw(new Line2D.Double(x0, y, x1, y));
  }
  /** A side's ribbon: a rounded bar in its army's colour with a fine dark edge, the name in spaced serif capitals. */
  public static void ribbon(Graphics2D g, Layout lay, Ribbon rb, double r) {
    Rectangle2D b = ribbonBounds(g, lay, rb, r);
    RoundRectangle2D bar = new RoundRectangle2D.Double(b.getX(), b.getY(), b.getWidth(), b.getHeight(), b.getHeight(), b.getHeight());
    g.setColor(rb.fill); g.fill(bar);
    g.setColor(rb.edge); g.setStroke(new BasicStroke((float) (r * 0.03))); g.draw(bar);
    g.setFont(ribbonFont(lay, r));
    text(g, rb.text, rb.x, rb.y + lay.ribbonCap * r / 2, rb.ink, r * lay.ribbonSpacing, 0);
  }
  static Font ribbonFont(Layout lay, double r) { return serifCap(Font.PLAIN, lay.ribbonCap * r); }
  /** The ribbon's bar: wide enough for the name, at least about two and a half hexes. */
  static Rectangle2D ribbonBounds(Graphics2D g, Layout lay, Ribbon rb, double r) {
    g.setFont(ribbonFont(lay, r));
    double w = Math.max(r * lay.ribbonW, advance(g, rb.text, r * lay.ribbonSpacing) + r * 1.4), h = r * lay.ribbonH;
    return new Rectangle2D.Double(rb.x - w / 2, rb.y - h / 2, w, h);
  }
  /** The first of a name's places that is clear of what is taken and inside the frame (else its first place). */
  static Point2D place(Graphics2D g, Label l, List<Rectangle2D> taken, Rectangle2D frame, Sheet s) {
    List<Point2D> all = new ArrayList<>(); all.add(new Point2D.Double(l.x, l.y)); all.addAll(l.spots);
    // clear of the pieces and names, and where its own ink shows (a stream's light name wholly on its water), first
    for (int pass = 0; pass < 2; pass++)
      for (Point2D p : all) {
        Rectangle2D b = labelBounds(g, l, p);
        if (frame != null && !frame.contains(b)) continue;
        boolean clear = true; for (Rectangle2D t : taken) if (t.intersects(b)) { clear = false; break; }
        if (clear && (pass == 1 || readsInOwnInk(g, l, p, s))) return p;
      }
    // none clear: the one that covers least of the pieces and names (a turned name: its own place)
    if (l.angle != 0) return all.get(0);
    Point2D best = all.get(0); double least = Double.MAX_VALUE;
    for (Point2D p : all) {
      Rectangle2D b = labelBounds(g, l, p); if (frame != null && !frame.contains(b)) continue;
      double a = 0; for (Rectangle2D t : taken) { Rectangle2D i = t.createIntersection(b); if (i.getWidth() > 0 && i.getHeight() > 0) a += i.getWidth() * i.getHeight(); }
      if (a < least) { least = a; best = p; }
    }
    return best;
  }
  /** A place name by the white under it: each place (with its words there), clear of the pieces and names and inside the
   *  frame, costs its order (the nearer first) plus the green or water under the letters; the cheapest wins. Plain
   *  black letters on the white need nothing; where some green is under them it is lightened behind the letters. */
  static Object[] placeWhite(Graphics2D g, Label l, List<Rectangle2D> taken, Rectangle2D frame, Sheet s) {
    List<Point2D> all = new ArrayList<>(); all.add(new Point2D.Double(l.x, l.y)); all.addAll(l.spots);
    Point2D best = null; Label bestL = l; double least = Double.MAX_VALUE;
    for (int i = 0; i < all.size(); i++) {
      String t = i == 0 ? null : l.spotText.size() >= i ? l.spotText.get(i - 1) : null;
      Label v = t == null ? l : l.as(t); Point2D p = all.get(i);
      Rectangle2D b = labelBounds(g, v, p);
      if (frame != null && !frame.contains(b)) continue;
      boolean clear = true; for (Rectangle2D x : taken) if (x.intersects(b)) { clear = false; break; }
      if (!clear) continue;
      double[] mm = shadeRange(g, v, p, s);
      double r = s.r;   // the hex radius
      double near = l.home == null ? i * 0.08 : p.distance(l.home) / r * 0.7;
      double wide = l.across ? 0 : Math.max(0, b.getWidth() - 1.6 * r) / r * 0.8;   // GMT keeps a name within about a hex, over two lines
      double cost = near + wide + (1 - whiteShare(g, v, p, s)) * 2.2 + (mm[0] < 0.42 ? 6 : 0) + (frameShare(v, p, s, g) > 0 ? 4 : 0);
      if (cost < least) { least = cost; best = p; bestL = v; }
    }
    if (best == null) return new Object[] { place(g, l, taken, frame, s), l };
    return new Object[] { best, bestL };
  }
  /** Whether any of a name's letters would sit off the hexes, on the frame (the shade there reads 0.7 exactly). */
  static double frameShare(Label l, Point2D p, Sheet s, Graphics2D g) {
    if (s == null || s.hexes == null) return 0;
    g.setFont(serifCap(l.italic ? Font.ITALIC : Font.PLAIN, l.size));
    String[] lines = l.text.split("\n"); double w = 0; for (String t : lines) w = Math.max(w, advance(g, t, l.spacing));
    double h = l.size * (1 + 1.75 * (lines.length - 1)), r = s.r; int off = 0;
    for (double fx : new double[] { 0, 0.5, 1 }) for (double fy : new double[] { 0, 1 }) {
      Point2D q = new Point2D.Double(p.getX() - w / 2 + w * fx, p.getY() - h / 2 + h * fy); boolean in = false;
      for (Point2D c : s.hexes) if (Math.abs(c.getX() - q.getX()) < r && Math.abs(c.getY() - q.getY()) < r && hex(c, r).contains(q)) { in = true; break; }
      if (!in) off++;
    }
    return off;
  }
  /** A water's name set to fit on its water: its own places, with closer letters, then smaller (to 70%), first where it is
   *  clear of the pieces and names, then anywhere on the water; null when no setting fits on the water. */
  static Object[] fitOnWater(Graphics2D g, Label l, List<Rectangle2D> taken, Sheet s) {
    List<Point2D> all = new ArrayList<>(); all.add(new Point2D.Double(l.x, l.y)); all.addAll(l.spots);
    for (int pass = 0; pass < 2; pass++)
      for (double k : new double[] { 1, 0.9, 0.8, 0.7 })
        for (double sp : new double[] { l.spacing, l.spacing / 2, 0 }) {
          Label v = new Label(l.text, l.x, l.y, l.angle, l.size * k, sp, l.ink, l.italic, l.halo);
          for (Point2D p : all) {
            if (!readsInOwnInk(g, v, p, s)) continue;
            if (pass == 0) { Rectangle2D b = labelBounds(g, v, p); boolean clear = true; for (Rectangle2D t : taken) if (t.intersects(b)) { clear = false; break; } if (!clear) continue; }
            return new Object[] { p, v };
          }
        }
    return null;
  }
  /** A water's name at p is clear of the pieces and names, and wholly on its water. */
  static boolean onOwnWater(Graphics2D g, Label l, Point2D p, List<Rectangle2D> taken, Sheet s) {
    Rectangle2D b = labelBounds(g, l, p);
    for (Rectangle2D t : taken) if (t.intersects(b)) return false;
    return readsInOwnInk(g, l, p, s);
  }
  /** How much of a name's box lies on the white (the paper): 0 to 1. */
  static double whiteShare(Graphics2D g, Label l, Point2D p, Sheet s) {
    if (s == null || s.shade == null) return 1;
    g.setFont(serifCap(l.italic ? Font.ITALIC : Font.PLAIN, l.size));
    String[] lines = l.text.split("\n"); double w = 0; for (String t : lines) w = Math.max(w, advance(g, t, l.spacing));
    double h = l.size * (1 + 1.75 * (lines.length - 1)); int n = 0, white = 0;
    for (int i = 0; i <= 10; i++) for (int j = 0; j <= 4; j++) {
      double x = p.getX() - w / 2 + w * i / 10, y = p.getY() - h / 2 + h * j / 4; n++;
      if (s.shade.applyAsDouble(new Point2D.Double(x, y)) > 0.93) white++;
    }
    return white / (double) n;
  }
  /** A name's box centred on p (a turned name: the box round it turned). */
  static Rectangle2D labelBounds(Graphics2D g, Label l, Point2D p) {
    g.setFont(serifCap(l.italic ? Font.ITALIC : Font.PLAIN, l.size));
    String[] lines = l.text.split("\n");
    double w = 0; for (String t : lines) w = Math.max(w, advance(g, t, l.spacing));
    double h = l.size * (1.3 + 1.75 * (lines.length - 1)) + l.size * 0.3;
    Rectangle2D b = new Rectangle2D.Double(-w / 2 - l.size * 0.3, -h / 2 - l.size * 0.1, w + l.size * 0.6, h + l.size * 0.2);   // with its halo
    if (l.angle == 0) return new Rectangle2D.Double(p.getX() + b.getX(), p.getY() + b.getY(), b.getWidth(), b.getHeight());
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(p.getX(), p.getY()); t.rotate(l.angle);
    return t.createTransformedShape(b).getBounds2D();
  }
  /** A place name: centred on p, turned by its angle, its letters spread for a feature's name; over two lines at a break. */
  public static void label(Graphics2D g, Label l, Point2D p) { label(g, l, p, null); }
  /** As above, in an ink that shows on what is under it: a light name (a stream's) is set in the dark ink, with a light
   *  halo, where any of it leaves the water; a dark name gets the light halo over a darker tile. */
  public static void label(Graphics2D g, Label l, Point2D p, Sheet s) {
    Color ink = l.ink; boolean halo = l.halo;
    if (s != null && s.shade != null) {
      double[] mm = shadeRange(g, l, p, s);
      if (light(ink) && mm[1] > 0.6) { ink = INK; halo = true; }    // part of it on the white or a pale tile
      else if (!light(ink) && mm[0] < 0.55) halo = true;            // a dark name over a dark tile or the water
    }
    if (ink != l.ink || halo != l.halo) l = new Label(l.text, l.x, l.y, l.angle, l.size, l.spacing, ink, l.italic, halo);
    Graphics2D q = (Graphics2D) g.create();
    q.setFont(serifCap(l.italic ? Font.ITALIC : Font.PLAIN, l.size));
    q.translate(p.getX(), p.getY()); q.rotate(l.angle);
    String[] lines = l.text.split("\n"); double lead = l.size * 1.75, y0 = l.size / 2 - (lines.length - 1) * lead / 2;
    // dark letters over a tile: the ground lightened behind them, as GMT prints them (Mark, 18 Dec 2026), not an outline
    boolean glow = l.halo && !light(l.ink) && s != null && s.shade != null && shadeRange(g, l, p, s)[0] <= 0.93;
    for (int i = 0; i < lines.length; i++)
      if (glow) tileText(q, lines[i], 0, y0 + i * lead, l.ink, l.spacing, l.size * 0.12);
      else text(q, lines[i], 0, y0 + i * lead, l.ink, l.spacing, l.halo ? l.size * 0.22 : 0);
    q.dispose();
  }
  /** Field works on the hexside facing direction d (0 = E, counter-clockwise): a bank with its ditch's teeth outward. */
  public static void fieldWorks(Graphics2D g, Point2D p, int d, double r) {
    double a1 = Math.toRadians(-60 * d - 30), a2 = Math.toRadians(-60 * d + 30), rr = r * 0.86;
    double x1 = p.getX() + rr * Math.cos(a1), y1 = p.getY() + rr * Math.sin(a1), x2 = p.getX() + rr * Math.cos(a2), y2 = p.getY() + rr * Math.sin(a2);
    g.setColor(new Color(0x7A5A36)); g.setStroke(new BasicStroke((float) (r * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x1, y1, x2, y2));
    double nx = Math.cos(Math.toRadians(-60 * d)), ny = Math.sin(Math.toRadians(-60 * d)), len = r * 0.1;
    g.setStroke(new BasicStroke((float) (r * 0.028), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    for (int i = 1; i <= 5; i++) { double t = i / 6.0, sx = x1 + (x2 - x1) * t, sy = y1 + (y2 - y1) * t; g.draw(new Line2D.Double(sx, sy, sx + nx * len, sy + ny * len)); }
  }
  // ---------------------------------------------------------------- reading what is under a name
  static boolean light(Color c) { return (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue()) / 255 > 0.6; }
  /** The darkest and lightest of the battlefield under a box (a grid of points over it), or {1, 1} without a shade. */
  static double[] shadeRange(Sheet s, Rectangle2D b, double angle, Point2D about) {
    if (s == null || s.shade == null) return new double[] { 1, 1 };
    double lo = 1, hi = 0;
    for (int i = 0; i <= 8; i++) for (int j = 0; j <= 2; j++) {
      double x = b.getX() + b.getWidth() * (0.04 + 0.92 * i / 8), y = b.getY() + b.getHeight() * (0.2 + 0.3 * j);
      if (angle != 0) { double dx = x - about.getX(), dy = y - about.getY(), c = Math.cos(angle), sn = Math.sin(angle); x = about.getX() + dx * c - dy * sn; y = about.getY() + dx * sn + dy * c; }
      double v = s.shade.applyAsDouble(new Point2D.Double(x, y)); lo = Math.min(lo, v); hi = Math.max(hi, v);
    }
    return new double[] { lo, hi };
  }
  /** Under a place name at p (its unturned box, turned with it). */
  static double[] shadeRange(Graphics2D g, Label l, Point2D p, Sheet s) {
    g.setFont(serifCap(l.italic ? Font.ITALIC : Font.PLAIN, l.size));
    String[] lines = l.text.split("\n"); double w = 0; for (String t : lines) w = Math.max(w, advance(g, t, l.spacing));
    double h = l.size * (1 + 1.75 * (lines.length - 1));
    return shadeRange(s, new Rectangle2D.Double(p.getX() - w / 2, p.getY() - h / 2, w, h), l.angle, p);
  }
  /** A name at p shows in its own ink: a light name wholly over the dark (the water), a dark one anywhere. */
  static boolean readsInOwnInk(Graphics2D g, Label l, Point2D p, Sheet s) {
    if (!light(l.ink) || s == null || s.shade == null) return true;
    return shadeRange(g, l, p, s)[1] <= 0.6;
  }
  /** A box over the water (a dark stretch under any of it): no place for a Leader's name. */
  static boolean overWater(Sheet s, Rectangle2D b) { return shadeRange(s, b, 0, null)[0] < 0.42; }
  /** The light halo a dark code or name needs under its box: none on the white, a thin soft one over a tile. */
  static double haloFor(Sheet s, Rectangle2D b, double r) {
    if (s == null || s.shade == null) return r * 0.02;
    return shadeRange(s, b, 0, null)[0] > 0.93 ? 0 : r * 0.03;
  }

  /** A hex no piece may enter: grey diagonal hatching inside it. */
  public static void closed(Graphics2D g, Point2D p, double r) {
    Shape clip = g.getClip(); Path2D hx = hex(p, r);
    g.clip(hx);
    g.setColor(new Color(110, 110, 110, 170)); g.setStroke(new BasicStroke((float) (r * 0.02)));
    for (double d = -2 * r; d < 2 * r; d += r * 0.16) g.draw(new Line2D.Double(p.getX() + d - r, p.getY() + r, p.getX() + d + r, p.getY() - r));
    g.setClip(clip);
  }

  // ---------------------------------------------------------------- geometry and text
  public static Path2D hex(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) { double an = Math.toRadians(60 * i - 30); double x = p.getX() + rr * Math.cos(an), y = p.getY() + rr * Math.sin(an); if (i == 0) path.moveTo(x, y); else path.lineTo(x, y); }
    path.closePath(); return path;
  }
  public static Font serif(int style, double size) { return new Font(Font.SERIF, style, 1).deriveFont((float) size); }
  static double capHeight(Graphics2D g, Font f) { return new TextLayout("H", f, g.getFontRenderContext()).getBounds().getHeight(); }
  /** The width of a line of text with extra room between its letters. */
  static double advance(Graphics2D g, String t, double spacing) {
    return g.getFont().getStringBounds(t, g.getFontRenderContext()).getWidth() + spacing * Math.max(0, t.length() - 1);
  }
  /** A line of text centred on x on the baseline y, its letters spaced out; a soft white halo behind it when halo &gt; 0. */
  static void text(Graphics2D g, String t, double x, double baseline, Color ink, double spacing, double halo) {
    double w = advance(g, t, spacing), x0 = x - w / 2;
    Path2D out = new Path2D.Double();
    double cx = x0;
    if (spacing == 0) out.append(g.getFont().createGlyphVector(g.getFontRenderContext(), t).getOutline((float) x0, (float) baseline), false);
    else for (int i = 0; i < t.length(); ) {
      int cp = t.codePointAt(i), n = Character.charCount(cp); String ch = t.substring(i, i + n);
      Shape sh = g.getFont().createGlyphVector(g.getFontRenderContext(), ch).getOutline((float) cx, (float) baseline);
      out.append(sh, false);
      cx += g.getFont().getStringBounds(ch, g.getFontRenderContext()).getWidth() + spacing;
      i += n;
    }
    if (halo > 0) { g.setColor(new Color(255, 255, 255, 235)); g.setStroke(new BasicStroke((float) (2 * halo), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(out); }
    g.setColor(ink); g.fill(out);
  }
  /** A code or name over a tile: a soft light halo (part see-through, so it reads as the tile lightened, not as white
   *  letters) and the letters a touch heavier, so they stay black at the sheet's small sizes (Mark, 18 Dec 2026). */
  static void tileText(Graphics2D g, String t, double x, double baseline, Color ink, double spacing, double halo) {
    if (halo <= 0) { text(g, t, x, baseline, ink, spacing, 0); return; }
    Graphics2D q = (Graphics2D) g.create();
    double w = advance(q, t, spacing), cx = x - w / 2;
    Path2D out = new Path2D.Double();
    for (int i = 0; i < t.length(); ) {
      int cp = t.codePointAt(i), n = Character.charCount(cp); String ch = t.substring(i, i + n);
      out.append(q.getFont().createGlyphVector(q.getFontRenderContext(), ch).getOutline((float) cx, (float) baseline), false);
      cx += q.getFont().getStringBounds(ch, q.getFontRenderContext()).getWidth() + spacing; i += n;
    }
    // GMT lightens the ground behind the lettering, a soft glow that fades out, rather than outlining it (Mark, 18 Dec
    // 2026): layers of wide, faint round strokes, lightest close to the letters
    q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    float fs = q.getFont().getSize2D();
    for (float k : new float[] { 0.95f, 0.72f, 0.5f, 0.3f }) {
      q.setColor(new Color(255, 255, 240, 42)); q.setStroke(new BasicStroke(Math.max((float) (2 * halo), fs * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); q.draw(out);
    }
    q.setColor(ink); q.fill(out); q.setStroke(new BasicStroke((float) (halo * 0.45), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); q.draw(out);
    q.dispose();
  }
}
