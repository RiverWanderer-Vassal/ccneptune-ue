package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.results.GameLog;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * A finished game as a film (Mark, 11 Nov 2026: "output the game as a video"), made by the core film maker
 * ({@link ccue.film.FilmRun}, the same running order as every UE module's films): the title card, the battle step by
 * step on the film clock (moves hex by hex, volleys, dice and lost blocks play out at their true speed, then the step is
 * held to be read), the stretches left out told as interludes, then the result, the battle in figures and the credits,
 * with the game's own sounds and the battle log as subtitles. 2560 x 1440 (core "Films at 1440p").
 *   java -Djava.awt.headless=true -Dccnepue.vmod=<module> -cp build/mod:<VASSAL lib>/* ccnepue.ui.GameFilm <log.vlog|.vsav> <video, no extension>
 *   (-Dsegments=a-b,c-d; -Dw=2560 -Dh=1440; -Dfast=1 halves the holds; -Dkeep=1 keeps the working files)
 * Music: CCA UE's pieces (film_intro_*.mp3, film_end.mp3 in the art). Close-ups: BoardCanvas's battle close-up.
 */
public final class GameFilm implements ccue.film.FilmRun.Host {
  final int w, h; final double speed, u;
  final Standalone s; final GamePanel p;
  final Game g; final GameLog log; final List<int[]> segs; final long t0 = 1_000_000L;
  /** The frame is drawn at 1080 lines and scaled up: the logical width and height. */
  final int lw, lh;

  GameFilm(Game g, GameLog log, List<int[]> segs, int w, int h, double speed) {
    this.g = g; this.log = log; this.segs = segs;
    this.w = w; this.h = h; this.speed = speed; u = h / 1080.0; lw = (int) Math.round(w / u); lh = 1080;
    ccue.show.Clock.startFilm(t0); ccue.ui.CloseUpCamera.clock = ccue.show.Clock::now;
    Sounds.film = heard;
    s = new Standalone(g); p = s.panel = new GamePanel(new Watcher(g)); p.board.film = !SCREEN;
    p.setSize(lw, lh); Standalone.layout(p);
  }

  /** The film's host: it only watches. It never acts (a real player's screen may start a game or move on by itself),
   *  holds no seat, and keeps the battlefield the right way up (the bottom side at the bottom). */
  static final class Watcher implements Controller {
    final Game g; Watcher(Game g) { this.g = g; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(ccue.engine.Side s) { return false; }
    @Override public ccue.engine.Side viewSide() { return ccue.engine.Side.BOTTOM; }
    @Override public void act(Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean tourWanted() { return false; }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean isObserver() { return true; }
    @Override public String seats(ccue.engine.Side s) { return ""; }
  }

  /** -Dscreen=1: the whole game screen as a player sees it, instead of the film layout. */
  static final boolean SCREEN = "1".equals(System.getProperty("screen"));
  static final int BAR = 56, CAPTION = 250, CARDS = 300;
  static final Color STRIP = new Color(0x1d1c22);

  /** The frame: the two sides' bars along the top, the battlefield across the full width, and below it this step's
   *  lines of the battle log with the cards in play beside them (no buttons, hands or prompts: a film, not a screen). */
  BufferedImage frame(List<String> caption) { return frame(caption, true, false); }
  /** {@code refresh}: the panel reads the game afresh (only once a step has been applied: a refresh starts its
   *  animations); {@code dark}: the strip left empty (under a card). */
  BufferedImage frame(List<String> caption, boolean refresh, boolean dark) {
    int w = lw, h = lh;
    if (refresh) p.refresh();
    p.setSize(w, h); Standalone.layout(p); p.doLayout(); p.validate();
    BufferedImage im = new BufferedImage(this.w, this.h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    gr.scale(u, u);
    if (SCREEN) { p.printAll(gr); gr.dispose(); return im; }
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, w, h);
    layout();
    int cy = stripY, logW = w - (side ? 0 : CARDS);
    if (side) {   // core "Battle film side panels": the armies and the battle down the left, the card in play on the right
      paint(gr, p.board, bx, by, bw, bh);
      double t = noColumn ? 0 : columnFrom < 0 ? 1 : Math.min(1, (ccue.show.Clock.now() - columnFrom) / 1000.0);
      paintBattleColumn(gr, t);
      if (t > 0 && !dark) paintCardInPlay(gr, t);
    } else {
      paint(gr, p.leftBar, 0, 0, w / 2, BAR);
      paint(gr, p.rightBar, w / 2, 0, w - w / 2, BAR);
      paint(gr, p.board, 0, BAR, w, h - BAR - CAPTION);
    }
    gr.setColor(STRIP); gr.fillRect(0, cy, w, h - cy);   // the strip dark, its lines light (the credits roll up it)
    if (dark) { gr.dispose(); return im; }
    if (!side) paint(gr, p.table, w - CARDS, cy, CARDS, CAPTION);
    paintLog(gr, caption, cy, logW, h - cy);
    paintCallout(gr);
    gr.dispose();
    return im;
  }
  /** The step's lines in the strip, wrapped, in the largest type that fits; the latest when a step says a lot. */
  void paintLog(Graphics2D gr, List<String> caption, int cy, int logW, int capH) {
    gr.setColor(new Color(0xece4cc)); int size = 34;
    List<String> lines = new ArrayList<>();
    while (true) {
      Font font = new Font(Font.SERIF, Font.PLAIN, size); FontMetrics fm = gr.getFontMetrics(font);
      lines.clear();
      for (String c : caption) lines.addAll(wrap(c, fm, logW - 60));
      if (lines.size() * fm.getHeight() <= capH - 30 || size <= 18) { gr.setFont(font); break; }
      size -= 2;
    }
    FontMetrics fm = gr.getFontMetrics(); int max = Math.max(1, (capH - 30) / fm.getHeight());
    if (lines.size() > max) lines = lines.subList(lines.size() - max, lines.size());
    int y = cy + 15 + fm.getAscent();
    for (String l : lines) { gr.drawString(l, 30, y); y += fm.getHeight(); }
  }

  // ---------------------------------------------------------------- the side layout (core "Battle film side panels")

  /** The side layout: the battlefield's height the frame's, with room beside it for the left column (a standard board). */
  boolean side;
  /** The battlefield's place and the strip's top, in the frame's 1080-line units. */
  int bx, by, bw, bh, stripY;
  /** The armies' panels: hidden under the titles, fading in from this film time (ms) as the battle begins. */
  boolean noColumn = true; long columnFrom = -1;
  /** The battle's panel in the frame's pixels (the titles leave it as it is: core "the game and scenario details at once"). */
  Rectangle battleRect;
  static final int STRIP_H = 190, MARGIN = 6;
  void layout() {
    double bW = p.board.boardW(), bH = p.board.boardH();
    side = false;
    if (bW > 0 && bH > 0) { double hb = lh - STRIP_H - 2 * MARGIN, wb = hb * bW / bH; side = (lw - wb) / 2 >= 300; }
    if (side) { by = MARGIN; stripY = lh - STRIP_H; bh = stripY - MARGIN - by; bw = (int) Math.round(bh * bW / bH); bx = (lw - bw) / 2; }
    else { by = BAR; bx = 0; bw = lw; stripY = lh - CAPTION; bh = stripY - by; }
  }
  boolean columnFading() { return side && columnFrom >= 0 && ccue.show.Clock.now() - columnFrom < 1000; }
  /** The left column: the top army's panel, the battle's, the bottom army's (mirrored, growing from the foot). The
   *  battle's from the first frame; the armies' faded in by {@code t}. */
  void paintBattleColumn(Graphics2D gr, double t) {
    int pad = 14, colW = bx - 2 * pad;
    int topH = armyPanel(gr, Side.TOP, pad, pad, colW, true, false), botH = armyPanel(gr, Side.BOTTOM, pad, 0, colW, true, true);
    int y0 = pad + topH + pad, room = stripY - pad - botH - pad - y0;
    battleRect = new Rectangle((int) Math.round(0), (int) Math.round(y0 * u), (int) Math.round(bx * u), (int) Math.round(Math.max(0, room) * u));
    battlePanel(gr, pad, y0, colW, room);
    if (t <= 0) return;
    Graphics2D ag = (Graphics2D) gr.create();
    ag.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, t)));
    armyPanel(ag, Side.TOP, pad, pad, colW, false, false);
    armyPanel(ag, Side.BOTTOM, pad, stripY - pad - botH, colW, false, true);
    ag.dispose();
  }
  /** Who played each fleet, read once (players(g)). */
  Map<Side, String> filmPlayers;
  /** An army's panel: its emblem, its name, its commander, then its Victory Banners (the count and the slots); gold
   *  edged while it is on turn. {@code bottom}: mirrored (slots first, the name at the foot). Returns its height. */
  int armyPanel(Graphics2D gr, Side s, int x, int y, int cw, boolean measure, boolean bottom) {
    int pad = 14, emb = 64, icon = 44, gapI = 8;
    Font nameF = new Font(Font.SERIF, Font.BOLD, 40), cmdF = new Font(Font.SERIF, Font.ITALIC, 26), countF = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    String name = I18n.side(g, s), cmd = g.scenario.commander.get(s);
    if (cmd == null || cmd.trim().isEmpty() || cmd.equalsIgnoreCase("unknown")) cmd = "";
    int tw = cw - 2 * pad - emb - 12;
    Font nf = ccue.film.FilmText.fitFont(gr, nameF, name, tw, 26), cf = ccue.film.FilmText.fitFont(gr, cmdF, cmd, tw, 20);
    FontMetrics nm = gr.getFontMetrics(nf), cm = gr.getFontMetrics(cf), km = gr.getFontMetrics(countF);
    int need = g.bannersNeeded(s), have = g.banners(s), perRow = Math.max(1, (cw - 2 * pad + gapI) / (icon + gapI)), rows = (Math.max(need, have) + perRow - 1) / perRow;
    // who played the fleet, across the panel under its name (as CCA UE's films: "Played by <name>"); only a name the game
    // or the module gave (-Dplayers, the by-email names), never a guess
    if (filmPlayers == null) filmPlayers = players(g);
    String pl = filmPlayers.get(s);
    Font pf = new Font(Font.SANS_SERIF, Font.PLAIN, 22);
    String plLine = pl == null || pl.trim().isEmpty() ? null : I18n.t("ui.film.playedBy", pl.trim());
    if (plLine != null) pf = ccue.film.FilmText.fitFont(gr, pf, plLine, cw - 2 * pad, 16);
    FontMetrics pm = gr.getFontMetrics(pf); int plH = plLine == null ? 0 : pm.getHeight() + 4;
    int headH = Math.max(emb, nm.getHeight() + (cmd.isEmpty() ? 0 : cm.getHeight())) + plH, countH = km.getHeight(), slotsH = rows * (icon + gapI);
    int hgt = pad + headH + 10 + countH + 6 + slotsH + pad - gapI;
    if (measure) return hgt;
    Color sc = p.board.sideColor(s);
    gr.setPaint(new GradientPaint(x, y, sc.darker(), x, y + hgt, sc.darker().darker()));
    gr.fillRoundRect(x, y, cw, hgt, 18, 18);
    boolean active = g.active() == s && g.phase() != Game.Phase.OVER && g.historySize() > 0;
    gr.setStroke(new BasicStroke(active ? 4f : 1.5f)); gr.setColor(active ? ccue.film.FilmCards.GOLD : new Color(255, 255, 255, 70)); gr.drawRoundRect(x, y, cw, hgt, 18, 18);
    BufferedImage em = BoardCanvas.sideEmblem(g, s);
    int hy = bottom ? y + hgt - pad - headH : y + pad, sy = bottom ? y + pad : hy + headH + 10 + countH + 6, ky = bottom ? sy + slotsH - gapI + 6 : hy + headH + 10;
    int topH = headH - plH;
    if (plLine != null) { gr.setFont(pf); gr.setColor(new Color(0xf0ebdc)); gr.drawString(ccue.film.FilmText.ellipsize(plLine, pm, cw - 2 * pad), x + pad, hy + topH + 4 + pm.getAscent()); }
    if (em != null) gr.drawImage(em, x + pad, hy + (topH - emb) / 2, emb, emb, null);
    int tx = x + pad + emb + 12, ty = hy + (topH - nm.getHeight() - (cmd.isEmpty() ? 0 : cm.getHeight())) / 2;
    gr.setFont(nf); gr.setColor(Color.WHITE); gr.drawString(ccue.film.FilmText.ellipsize(name, nm, tw), tx, ty + nm.getAscent()); ty += nm.getHeight();
    if (!cmd.isEmpty()) { gr.setFont(cf); gr.setColor(ccue.film.FilmCards.GOLD); gr.drawString(ccue.film.FilmText.ellipsize(cmd, cm, tw), tx, ty + cm.getAscent()); }
    gr.setFont(countF); gr.setColor(new Color(0xf0ebdc));
    gr.drawString(ccue.film.FilmText.ellipsize(I18n.t("ui.panel.victoryBanners", have, need), km, cw - 2 * pad), x + pad, ky + km.getAscent());
    for (int i = 0; i < Math.max(need, have); i++) {
      int r = i / perRow, c = i % perRow; if (bottom) r = rows - 1 - r;
      int px = x + pad + c * (icon + gapI), py = sy + r * (icon + gapI);
      if (i < have && em != null) gr.drawImage(em, px, py, icon, icon, null);
      else { gr.setColor(new Color(255, 255, 255, 90)); gr.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] { 4, 4 }, 0)); gr.drawRect(px, py, icon - 1, icon - 1); }
    }
    return hgt;
  }
  /** The battle's panel: its name in gold (never wrapped, no smaller than its date), its date, and the module's picture. */
  void battlePanel(Graphics2D gr, int x, int y, int cw, int room) {
    if (room <= 40) return;
    String name = g.scenario.name.isEmpty() ? log.scenarioRef : g.scenario.name.replaceFirst("^(?i)(the )?battle of ", "");
    Font dateF = new Font(Font.SERIF, Font.PLAIN, 30), nameF = ccue.film.FilmText.fitFont(gr, new Font(Font.SERIF, Font.BOLD, 50), name, cw, 30);
    FontMetrics nm = gr.getFontMetrics(nameF), dm = gr.getFontMetrics(dateF);
    int cy = y + 10;
    String shown = ccue.film.FilmText.ellipsize(name, nm, cw);
    gr.setFont(nameF); gr.setColor(ccue.film.FilmCards.GOLD); gr.drawString(shown, x + (cw - nm.stringWidth(shown)) / 2, cy + nm.getAscent()); cy += nm.getHeight();
    if (!g.scenario.date.isEmpty()) { gr.setFont(dateF); gr.setColor(new Color(0xe8e0c8)); String d = g.scenario.date; gr.drawString(d, x + (cw - dm.stringWidth(d)) / 2, cy + dm.getAscent()); cy += dm.getHeight(); }
    BufferedImage pic = Art.get("titlescreen.gif");
    int left = y + room - cy - 16;
    if (pic != null && left > 60) {
      double k = Math.min((cw - 20) / (double) pic.getWidth(), left / (double) pic.getHeight());
      int pw = (int) (pic.getWidth() * k), ph = (int) (pic.getHeight() * k);
      gr.drawImage(pic, x + (cw - pw) / 2, cy + 12 + (left - ph) / 2, pw, ph, null);
    }
  }
  /** The card in play, right of the battlefield: at the top or the foot by the army on turn. */
  void paintCardInPlay(Graphics2D gr, double t) {
    Card cd = g.played(); if (cd == null) return;
    BufferedImage im = CardFaces.image(cd); if (im == null) return;
    int pad = 18, rx = bx + bw + pad, rw = lw - rx - pad;
    int cw = Math.min(rw, 300), ch = (int) Math.round(cw * im.getHeight() / (double) im.getWidth());
    int maxH = (stripY - 3 * pad) / 2; if (ch > maxH) { ch = maxH; cw = (int) Math.round(ch * im.getWidth() / (double) im.getHeight()); }
    int cx = rx + (rw - cw) / 2, cy = g.active() == Side.TOP ? pad : stripY - pad - ch;
    Graphics2D cg = (Graphics2D) gr.create(); cg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, t)));
    cg.setColor(new Color(0, 0, 0, 120)); cg.fillRoundRect(cx - 6 + 4, cy - 6 + 4, cw + 12, ch + 12, 14, 14);
    cg.drawImage(im, cx, cy, cw, ch, null); cg.dispose();
  }

  // ---------------------------------------------------------------- the core film maker's host (ccue.film.FilmRun)

  /** Every sound heard, on the film clock (Sounds adds to it while filming). */
  final List<Object[]> heard = Collections.synchronizedList(new ArrayList<>());
  int applied;
  /** The lines a step added to the battle log, as the players read them. */
  List<String> linesFrom(int from) {
    List<String> out = new ArrayList<>();
    for (int k = from; k < g.logMsgs().size(); k++) { String line = Text.EN.render(g, g.logMsgs().get(k)).replaceAll("\\s+", " ").trim(); if (!line.isEmpty()) out.add(line); }
    return out;
  }
  static final class NepStep extends ccue.film.FilmRun.Step {
    final Action a; final int rolls, lines; final List<ccue.film.Callout> before = new ArrayList<>(), after = new ArrayList<>();
    NepStep(int next, List<String> c, Action a, int rolls, int lines) { super(next, c); this.a = a; this.rolls = rolls; this.lines = lines; }
  }

  // ---------------------------------------------------------------- callouts (core Callout, as CCA / CCN films)

  /** The moments a film calls out over the battlefield, by the log line that tells of it: {title key, red|gold,
   *  before|after} (before: as the step begins, what is about to happen; after: once its dice and moves have played out). */
  static final Map<String, String[]> CALLOUTS = new HashMap<>();
  static {
    CALLOUTS.put("log.retreatBlocked", new String[] { "ui.film.call.noRetreat", "red", "after" });
    CALLOUTS.put("log.leaderEliminated", new String[] { "ui.film.call.leaderLost", "red", "after" });
    CALLOUTS.put("log.leaderLostBattle", new String[] { "ui.film.call.leaderLost", "red", "after" });
    CALLOUTS.put("log.firstStrike", new String[] { "ui.film.call.firstStrike", "gold", "before" });
    CALLOUTS.put("log.diekplus", new String[] { "ui.film.call.diekplus", "gold", "before" });
  }
  static final long CALL_MS = 4200, CALL_FADE_MS = 350, CALL_EXTRA_MS = 1000;
  ccue.film.Callout callout; long calloutFrom = -1;
  final Deque<ccue.film.Callout> callQueue = new ArrayDeque<>();
  void callouts(NepStep st, int lines0) {
    Set<String> seen = new HashSet<>();
    for (int k = lines0; k < g.logMsgs().size(); k++) {
      ccue.engine.Msg m = g.logMsgs().get(k); String[] c = CALLOUTS.get(m.key); if (c == null || !seen.add(c[0])) continue;
      boolean pre = "before".equals(c[2]);
      ccue.film.Callout co = new ccue.film.Callout(I18n.t(c[0]), Text.EN.render(g, m).replaceAll("\\s+", " ").trim(), "red".equals(c[1]) ? ccue.film.Callout.Tone.RED : ccue.film.Callout.Tone.GOLD, c[0], !pre, null, 0);
      (pre ? st.before : st.after).add(co);
    }
  }
  void showCallout(ccue.film.Callout c) { callout = c; calloutFrom = c == null ? -1 : ccue.show.Clock.now(); }
  boolean calloutShowing() { return callout != null && ccue.show.Clock.now() - calloutFrom < CALL_MS; }
  void nextCallout() { if (callout != null && !calloutShowing()) showCallout(callQueue.poll()); else if (callout == null && !callQueue.isEmpty()) showCallout(callQueue.poll()); }
  /** The callout over the battlefield's upper middle, popping up and fading. */
  void paintCallout(Graphics2D gr) {
    if (!calloutShowing()) return;
    long t = ccue.show.Clock.now() - calloutFrom;
    double a = Math.min(1, Math.min(t / (double) CALL_FADE_MS, (CALL_MS - t) / (double) CALL_FADE_MS)), sc = t < CALL_FADE_MS ? 0.92 + 0.08 * t / CALL_FADE_MS : 1;
    Font hf = new Font(Font.SERIF, Font.BOLD, 40), bf = new Font(Font.SERIF, Font.PLAIN, 28);
    int[] sz = callout.size(gr, hf, bf, 1, Math.min(760, bw - 40), ccue.film.Callout.Look.NOTICE);
    callout.paint(gr, hf, bf, 1, bx + (bw - sz[0]) / 2, by + (int) Math.round(bh * 0.30) - sz[1] / 2, sz[0], sz[1], ccue.film.Callout.Look.NOTICE, a, sc);
  }

  @Override public int width() { return w; }
  @Override public int height() { return h; }
  @Override public double u() { return u; }
  @Override public int boardTop() { layout(); return (int) Math.round(by * u); }
  @Override public int stripY() { layout(); return (int) Math.round(stripY * u); }
  @Override public Rectangle titleClear() { return side ? battleRect : null; }
  @Override public long t0() { return t0; }
  @Override public long now() { return ccue.show.Clock.now(); }
  @Override public void advance(long ms) { ccue.show.Clock.advance(ms); }
  @Override public boolean tick() { return p.board.filmTick(); }
  @Override public boolean pending() { return ccue.show.Clock.pending(); }
  @Override public boolean drawingOn() { return p.board.filmTick() || columnFading() || calloutShowing() || !callQueue.isEmpty(); }
  @Override public void held() { nextCallout(); }
  @Override public boolean reading() { return calloutShowing() || !callQueue.isEmpty(); }
  @Override public BufferedImage frame(List<String> caption, boolean first) { return lastFrame = frame(caption, false, false); }
  /** The last film frame drawn (a report's stills are taken from it). */
  BufferedImage lastFrame;
  @Override public BufferedImage openingFrame() { return frame(Collections.emptyList(), true, true); }
  @Override public BufferedImage endFrame() { return frame(Collections.emptyList(), false, true); }
  @Override public void battleBegins() { noColumn = false; columnFrom = ccue.show.Clock.now(); }
  @Override public ccue.film.FilmRun.Tour tour() throws Exception {
    List<FilmTour.Stop> stops = FilmTour.wanted() ? FilmTour.stops(this) : Collections.<FilmTour.Stop>emptyList();
    if (stops.isEmpty()) return null;
    BufferedImage[][] pics = FilmTour.prepare(this, stops);
    return new ccue.film.FilmRun.Tour() {
      @Override public double seconds() { return FilmTour.seconds(stops); }
      @Override public BufferedImage first() { return pics[1][0]; }
      @Override public void play(ccue.film.Frames out) throws Exception { FilmTour.play(GameFilm.this, stops, pics, out); }
    };
  }
  /** The strip's top in the frame's pixels. */
  int stripPx() { layout(); return (int) Math.round(stripY * u); }
  @Override public int size() { return log.history.size(); }
  /** The scenario set out: the steps before the first that plays a card, orders, moves or attacks, applied unseen (as
   *  CCN UE), and anything before the first stretch filmed. */
  @Override public int opening() {
    while (applied < size()) {
      Action.Type t = Action.decode(log.history.get(applied)).type;
      if (applied >= segs.get(0)[0] && (t == Action.Type.PLAY_CARD || t == Action.Type.ORDER || t == Action.Type.MOVE || t == Action.Type.ATTACK || t == Action.Type.RAM)) break;
      applied(applied);
    }
    return applied;
  }
  void applied(int i) { g.applyRecorded(Action.decode(log.history.get(i))); applied = i + 1; }
  @Override public List<int[]> stretches() { return segs; }
  @Override public ccue.film.FilmRun.Interlude skip(int at, int to) {
    int turn0 = g.turn(), b0 = g.banners(Side.TOP), b1 = g.banners(Side.BOTTOM);
    while (applied < to) applied(applied);
    List<String> tale = new ArrayList<>();
    tale.add(I18n.side(g, Side.TOP) + " " + g.banners(Side.TOP) + " (" + signed(g.banners(Side.TOP) - b0) + "), " + I18n.side(g, Side.BOTTOM) + " " + g.banners(Side.BOTTOM) + " (" + signed(g.banners(Side.BOTTOM) - b1) + ")");
    return new ccue.film.FilmRun.Interlude(Collections.singletonList(I18n.t("ui.film.later", turn0, g.turn())), tale);
  }
  static String signed(int n) { return (n >= 0 ? "+" : "") + n; }
  @Override public void beginInterlude(ccue.film.FilmRun.Interlude i, long ms) { p.board.forgetShown(); p.refresh(); }
  @Override public void endInterlude() { }
  @Override public ccue.film.FilmRun.Step play(int at) {
    if (at < applied) return null;
    int rolls0 = g.rolls.size(), lines0 = g.logMsgs().size();
    Action a = Action.decode(log.history.get(at)); g.applyRecorded(a); applied = at + 1;
    p.refresh();   // the step's moves, volleys, dice and losses start on the film clock
    NepStep st = new NepStep(applied, linesFrom(lines0), a, g.rolls.size() - rolls0, g.logMsgs().size() - lines0);
    callouts(st, lines0);
    return st;
  }
  @Override public void begin(ccue.film.FilmRun.Step s) { NepStep n = (NepStep) s; callQueue.clear(); if (!n.before.isEmpty()) showCallout(n.before.get(0)); }
  @Override public void settle(ccue.film.FilmRun.Step s) { NepStep n = (NepStep) s; callQueue.addAll(n.after); nextCallout(); }
  @Override public double hold(ccue.film.FilmRun.Step s, double played) {
    NepStep n = (NepStep) s;
    if (stillSteps != null) keepStill(s.next);
    double t = hold(n.a, n.rolls, n.lines);
    t = Math.max(0.4 * speed, t - Math.min(played, t * 0.5));   // the animation already gave some of the time to read
    if (!n.after.isEmpty()) t = Math.max(t, (CALL_MS + CALL_EXTRA_MS) / 1000.0);
    return t;
  }
  /** "Commands & Colors Neptune" in a sentence (core "The game's name in a sentence"). */
  static final String GAME_PROSE = "Commands & Colors Neptune";
  @Override public List<String[]> openingLines() {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", sc.name.isEmpty() ? log.scenarioRef : sc.name });
    if (!sc.date.isEmpty()) l.add(new String[] { "D", sc.date });
    l.add(new String[] { "B", I18n.side(g, Side.TOP) + " v " + I18n.side(g, Side.BOTTOM) });
    int nt = g.bannersNeeded(Side.TOP), nb = g.bannersNeeded(Side.BOTTOM);
    l.add(new String[] { "V", nt == nb ? I18n.t("ui.film.target", nt) : I18n.t("ui.film.targets", I18n.side(g, Side.TOP), nt, I18n.side(g, Side.BOTTOM), nb) });
    l.add(new String[] { "B", sc.designer.isEmpty() ? I18n.t("ui.film.scenario", GAME_PROSE) : I18n.t("ui.film.scenarioBy", GAME_PROSE, sc.designer) });
    if (matchNo() > 0) l.add(new String[] { "B", I18n.t("ui.film.matchLine") });   // a match: two games, the players changing sides
    String when = matchNo() > 0 ? null : playedOn();   // a match's dates go with each game's heading
    if (when != null) l.add(new String[] { "S", I18n.t("ui.film.playedOn", when), ccue.film.FilmCards.LATE });
    Map<Side, String> who = players(g);   // who played whom, after the date (core "Battle film title card")
    if (matchNo() == 0 && who.containsKey(Side.TOP) && who.containsKey(Side.BOTTOM))
      l.add(new String[] { "S", I18n.t("ui.film.whoPlayed", who.get(Side.TOP), who.get(Side.BOTTOM)), ccue.film.FilmCards.LATE });
    return l;
  }
  /** A match's game heading: "Game 1", who led which fleet, when it was played (core "A match is one film"). */
  @Override public List<String[]> headingLines() {
    int match = matchNo(); if (match <= 0) return null;
    List<String[]> l = new ArrayList<>(); Map<Side, String> who = players(g);
    l.add(new String[] { "T", I18n.t("ui.film.gameN", match) });
    if (who.containsKey(Side.TOP) && who.containsKey(Side.BOTTOM))
      l.add(new String[] { "B", I18n.t("ui.film.whoPlayed", I18n.t("ui.film.playerArmy", who.get(Side.TOP), I18n.side(g, Side.TOP)), I18n.t("ui.film.playerArmy", who.get(Side.BOTTOM), I18n.side(g, Side.BOTTOM))) });
    else l.add(new String[] { "B", I18n.t("ui.film.armies", I18n.side(g, Side.TOP), I18n.side(g, Side.BOTTOM)) });
    String when = playedOn();
    if (when != null) l.add(new String[] { "B", I18n.t("ui.film.playedOn", when) });
    return l;
  }
  /** Which game of a match this film is (-Dmatch, as core FilmRun reads it): 0 none, 1 the first, 2 the return game. */
  static int matchNo() { return Integer.getInteger("match", 0); }
  /** The first game of a match, from -Dmatch.first: TOP fleet, player, banners, BOTTOM fleet, player, banners. */
  static String[] firstGame() { String[] g1 = System.getProperty("match.first", "").split("\t", -1); return g1.length == 6 ? g1 : null; }
  /** The match summary after the return game's result: each game's result and the match's (core "A match is one film"). */
  @Override public List<String[]> matchLines() {
    if (matchNo() != 2) return null;
    List<String[]> l = new ArrayList<>(); Map<Side, String> who = players(g);
    l.add(new String[] { "T", I18n.t("ui.film.matchHead") });
    Map<String, Integer> total = new LinkedHashMap<>();
    String[] g1 = firstGame();
    if (g1 != null) {
      l.add(new String[] { "B", I18n.t("ui.film.matchGame", 1, I18n.t("ui.film.matchSide", g1[1], g1[0], g1[2]), I18n.t("ui.film.matchSide", g1[4], g1[3], g1[5])) });
      try { total.merge(g1[1], Integer.parseInt(g1[2]), Integer::sum); total.merge(g1[4], Integer.parseInt(g1[5]), Integer::sum); } catch (NumberFormatException e) { total.clear(); }
    }
    String p1 = who.getOrDefault(Side.TOP, I18n.side(g, Side.TOP)), p2 = who.getOrDefault(Side.BOTTOM, I18n.side(g, Side.BOTTOM));
    l.add(new String[] { "B", I18n.t("ui.film.matchGame", 2, I18n.t("ui.film.matchSide", p1, I18n.side(g, Side.TOP), g.banners(Side.TOP)), I18n.t("ui.film.matchSide", p2, I18n.side(g, Side.BOTTOM), g.banners(Side.BOTTOM))) });
    total.merge(p1, g.banners(Side.TOP), Integer::sum); total.merge(p2, g.banners(Side.BOTTOM), Integer::sum);
    List<Map.Entry<String, Integer>> t = new ArrayList<>(total.entrySet()); t.sort((x, y) -> y.getValue() - x.getValue());
    if (g1 != null && t.size() == 2) {
      l.add(new String[] { "G", "" });
      l.add(new String[] { "R", t.get(0).getValue().equals(t.get(1).getValue()) ? I18n.t("ui.film.matchLevel", t.get(0).getValue()) : I18n.t("ui.film.matchWon", t.get(0).getKey(), t.get(0).getValue(), t.get(1).getValue()) });
    }
    return l;
  }
  /** The day the game was played: the log or save's date (core "Battle film title card", line 5). */
  String playedOn() {
    if (fileDate == 0) return null;
    return new java.text.SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(new Date(fileDate));
  }
  long fileDate;
  @Override public List<String[]> resultLines() {
    List<String[]> l = new ArrayList<>();
    Side win = g.winner();
    l.add(new String[] { "R", win != null ? I18n.t("ui.film.wins", I18n.side(g, win)) : I18n.t("ui.film.unfinished") });
    l.add(new String[] { "B", I18n.side(g, Side.TOP) + " " + g.banners(Side.TOP) + "  \u2013  " + g.banners(Side.BOTTOM) + " " + I18n.side(g, Side.BOTTOM) });
    l.add(new String[] { "H", I18n.t("ui.film.figures") });
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      int lost = 0, sunk = 0;
      for (Piece pc : g.pieces()) if (pc.side == sd && !pc.isLeader()) { if (pc.gone) sunk++; }
      l.add(new String[] { "B", I18n.t("ui.film.sideFigures", I18n.side(g, sd), g.banners(sd), sunk) });
    }
    l.add(new String[] { "B", I18n.t("ui.film.turns", g.turn()) });
    return l;
  }
  @Override public List<String[]> creditLines() {
    List<String[]> l = new ArrayList<>();
    l.add(new String[] { "H", "Commands & Colors: Neptune" });
    l.add(new String[] { "B", I18n.t("ui.film.creditGame") });
    l.add(new String[] { "G", "" });
    Map<Side, String> who = players(g);
    if (!who.isEmpty()) {   // the players, and in a match the fleet each led in each game
      String[] g1 = matchNo() == 2 ? firstGame() : null;
      l.add(new String[] { "H", I18n.t("ui.film.players") });
      for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) if (who.containsKey(sd)) {
        String pl = who.get(sd), was = g1 == null ? null : pl.equals(g1[1]) ? g1[0] : pl.equals(g1[4]) ? g1[3] : null;
        l.add(new String[] { "B", was == null ? I18n.side(g, sd) + ": " + pl : I18n.t("ui.film.matchPlayer", pl, was, I18n.side(g, sd)) });
      }
      l.add(new String[] { "G", "" });
    }
    l.add(new String[] { "H", I18n.t("ui.film.creditModule") });
    l.add(new String[] { "B", "Commands & Colors: Neptune Ultimate Edition " + ccnepue.vassal.CCNepUEModule.VERSION });
    return l;
  }
  // ---------------------------------------------------------------- for Report a game (GameReport, StoryReader; as CCA UE's)
  /** Marks at the head of a commentary line: a roll far out of the ordinary, good or bad; a log's slip (none in Neptune,
   *  which imports no classic logs). */
  static final String LUCKY = "\u0001", UNLUCKY = "\u0002", SLIP = "\u0003";
  static String unmarked(String l) { return l.replace(LUCKY, "").replace(UNLUCKY, "").replace(SLIP, ""); }
  /** A ship put where an imported log has it: never (no classic log import in Neptune). */
  static Board.Hex[] slipPlace(Game g, Action a) { return null; }
  static boolean placesBack(Action a) { return false; }
  /** A battle roll far out of the ordinary (1 in 12 or rarer), as a commentary line marked LUCKY or UNLUCKY, or null. */
  static String luck(Game g, Game.Roll r) {
    if (r.hitFaces == null || r.hits < 0 || r.faces.isEmpty()) return null;
    int n = r.faces.size(), hits = r.hits; double p = r.hitFaces.size() / 6.0;
    if (p <= 0 || p >= 1) return null;
    double atLeast = 0, atMost = 0;
    for (int k = 0; k <= n; k++) { double pk = binom(n, k) * Math.pow(p, k) * Math.pow(1 - p, n - k); if (k >= hits) atLeast += pk; if (k <= hits) atMost += pk; }
    String who = I18n.side(g, r.side);
    if (hits >= 2 && atLeast <= 1 / 12.0) return LUCKY + (hits == n ? I18n.t(n == 2 ? "ui.film.luckyBoth" : "ui.film.luckyAll", who, hits, n, Math.round(1 / atLeast)) : I18n.t("ui.film.lucky", who, hits, n, Math.round(1 / atLeast)));
    if (n >= 3 && atMost <= 1 / 12.0) return UNLUCKY + I18n.t("ui.film.unlucky", who, hits, n, String.format(Locale.ROOT, "%.1f", n * p));
    return null;
  }
  static double binom(int n, int k) { double b = 1; for (int i = 1; i <= k; i++) b = b * (n - k + i) / i; return b; }
  /** The banners to win, said once ("First to 6 Victory Banners"), or per side when they differ. */
  static String victoryLine(Game g, Side a, Side b) {
    int na = g.bannersNeeded(a), nb = g.bannersNeeded(b);
    if (na <= 0 && nb <= 0) return null;
    return na == nb ? I18n.t("ui.film.target", na) : I18n.t("ui.film.targets", I18n.side(g, a), na, I18n.side(g, b), nb);
  }
  /** The battle in figures: each side's banners and ships sunk, and the turns. */
  static List<String> figures(Game g) {
    List<String> l = new ArrayList<>();
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      int sunk = 0; for (Piece pc : g.pieces()) if (pc.side == sd && !pc.isLeader() && pc.gone) sunk++;
      l.add(I18n.t("ui.film.sideFigures", I18n.side(g, sd), g.banners(sd), sunk));
    }
    l.add(I18n.t("ui.film.turns", g.turn()));
    return l;
  }
  public static ccue.results.GameLog read(Path f) throws IOException { return GameLog.read(f, "CCNEPUES", "CCNEPUEA"); }
  /** The steps as played (CCA's drops a classic import's repeats; Neptune's logs are all its own). */
  public static List<String> asPlayed(List<String> history, Scenario sc, int[] dropped) { return new ArrayList<>(history); }
  /** Who played each side: -Dplayers=TOP=..|BOTTOM=.., else the names the game recorded (by email). */
  public static Map<Side, String> players(Game g) {
    Map<Side, String> out = new EnumMap<>(Side.class);
    String given = System.getProperty("players");
    if (given != null) for (String kv : given.split("\\|")) {
      int eq = kv.indexOf('='); if (eq <= 0) continue;
      try { String v = kv.substring(eq + 1).trim(); if (!v.isEmpty() && !v.equals("Open")) out.put(Side.valueOf(kv.substring(0, eq).trim()), v); } catch (IllegalArgumentException e) { }
    }
    for (Side s : Side.values()) if (!out.containsKey(s))
      for (String o : g.options()) if (o.startsWith("BY:" + s.name() + ":")) { String[] f = o.split(":", 4); if (f.length == 4 && !f[3].trim().isEmpty()) out.put(s, f[3].trim()); }
    return out;
  }
  /** When the game was played: -Dplayed (ms), else the file's date. */
  public static long playedAt(File game) {
    try { String p = System.getProperty("played"); if (p != null) return Long.parseLong(p.trim()); } catch (NumberFormatException e) { }
    return game != null && game.isFile() ? game.lastModified() : 0;
  }
  /** The battlefield as the game ended, as a JPEG {@code width} wide. */
  /** A report's stills (as CCA UE's, core "Report a game"): the history steps wanted, where they go, and those taken
   *  ({step, file name}). Each is the film's own frame once the step has played out (its dice settled), the battle log
   *  strip left off: the report gives the commentary itself. */
  static Set<Integer> stillSteps; static File stillDir; static final Map<Integer, String> stills = new TreeMap<>();
  int stillFrom;
  void keepStill(int next) {
    try {
      for (int k = stillFrom; k < next; k++) if (stillSteps.contains(k) && !stills.containsKey(k) && lastFrame != null) {
        String name = String.format(Locale.ROOT, "step-%04d.jpg", k);
        int hh = Math.min(lastFrame.getHeight(), stripY());
        BufferedImage crop = lastFrame.getSubimage(0, 0, lastFrame.getWidth(), Math.max(1, hh));
        int w1 = Math.min(1280, crop.getWidth()), h1 = (int) Math.round(crop.getHeight() * (w1 / (double) crop.getWidth()));
        BufferedImage sm = new BufferedImage(w1, h1, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = sm.createGraphics();
        gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        gr.drawImage(crop, 0, 0, w1, h1, null); gr.dispose();
        stillDir.mkdirs(); javax.imageio.ImageIO.write(sm, "jpg", new File(stillDir, name));
        stills.put(k, name);
      }
    } catch (IOException e) { System.out.println("NOTE still: " + e); }
    stillFrom = next;
  }
  /** Films the wanted moments (each step and the one before it played out, no titles kept) to take their stills;
   *  the film itself is thrown away. Returns step -> file name in {@code dir}. */
  static Map<Integer, String> filmStills(File game, List<String> hist, Scenario sc, Set<Integer> want, File dir) throws Exception {
    stills.clear(); if (want.isEmpty()) return stills;
    List<int[]> segs = new ArrayList<>();
    for (int k : new TreeSet<>(want)) {
      int from = k, to = Math.min(hist.size(), k + 1);
      if (!segs.isEmpty() && from <= segs.get(segs.size() - 1)[1]) segs.get(segs.size() - 1)[1] = Math.max(segs.get(segs.size() - 1)[1], to);
      else segs.add(new int[] { from, to });
    }
    String ff = ffmpeg(); if (ff == null) return stills;
    GameLog log = read(game.toPath()); if (log == null) return stills;
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, false);
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);   // the whole battlefield, not a close-up
    String tour = System.getProperty("tour"), music = System.getProperty("music");
    System.setProperty("tour", "0"); System.setProperty("music", "none");
    stillSteps = want; stillDir = dir;
    Path work = Files.createTempDirectory(dir.getAbsoluteFile().getParentFile().toPath(), ".stills");
    try {
      Game g = new Game(sc, new Random(0));
      final GameFilm[] f = new GameFilm[1];
      SwingUtilities.invokeAndWait(() -> f[0] = new GameFilm(g, log, segs, 2560, 1440, 1.0));
      f[0].stillFrom = segs.get(0)[0];
      new ccue.film.FilmRun(f[0], ccue.film.FilmStyle.ccn().withProperties(), ff).run(work.resolve("stills").toFile());
    } finally {
      stillSteps = null; deleteTree(work);
      if (tour == null) System.clearProperty("tour"); else System.setProperty("tour", tour);
      if (music == null) System.clearProperty("music"); else System.setProperty("music", music);
    }
    return stills;
  }
  static void endPicture(Scenario sc, List<String> hist, File to) throws Exception { still(sc, hist, hist.size(), to); }
  /** The battlefield after the first {@code steps} steps, as a JPEG. */
  static void still(Scenario sc, List<String> hist, int steps, File to) throws Exception {
    Game g = new Game(sc, new Random(0)); int r0 = 0;
    for (int i = 0; i < steps && i < hist.size(); i++) { if (i == steps - 1) r0 = g.rolls.size(); g.applyRecorded(Action.decode(hist.get(i))); }
    // the moment's fight outlined: the ships that rolled at each other in its last step (still afloat)
    List<Board.Hex> lit = new ArrayList<>();
    if (steps < hist.size()) for (int r = r0; r < g.rolls.size(); r++) {
      Game.Roll rr = g.rolls.get(r);
      if (rr.title == null || rr.title.args.length < 1 || !(rr.title.args[0] instanceof ccue.engine.Msg.P) || rr.targetId <= 0) continue;
      try {
        for (Piece pc : new Piece[] { g.piece(((ccue.engine.Msg.P) rr.title.args[0]).id), g.piece(rr.targetId) })
          if (pc != null && !pc.gone && pc.hex != null && !lit.contains(pc.hex)) lit.add(pc.hex);
      } catch (RuntimeException e) { }
    }
    final BufferedImage[] im = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> im[0] = lit.isEmpty() ? BoardCanvas.preview(g, 1600) : BoardCanvas.previewLit(g, 1600, false, lit, null, true, null));
    BufferedImage rgb = new BufferedImage(im[0].getWidth(), im[0].getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = rgb.createGraphics(); gr.setColor(new Color(0x1d1c22)); gr.fillRect(0, 0, rgb.getWidth(), rgb.getHeight()); gr.drawImage(im[0], 0, 0, null); gr.dispose();
    to.getAbsoluteFile().getParentFile().mkdirs();
    javax.imageio.ImageIO.write(rgb, "jpg", to);
  }
  public static String ffmpegPath() { return ffmpeg(); }
  public static List<String> niced(List<String> cmd) { return ccue.engine.Workers.niced(cmd); }
  static String spec(List<int[]> segs) { StringBuilder b = new StringBuilder(); for (int[] x : segs) b.append(b.length() == 0 ? "" : ",").append(x[0]).append('-').append(x[1]); return b.toString(); }
  static void deleteTree(Path p) throws IOException {
    if (!Files.exists(p)) return;
    try (java.util.stream.Stream<Path> w = Files.walk(p)) { for (Path x : (Iterable<Path>) w.sorted(Comparator.reverseOrder())::iterator) Files.deleteIfExists(x); }
  }

  // ---------------------------------------------------------------- music (as CCA's and CCN's films). The pieces are CCA UE's
  // own (tools/make_film_music.py and make_martial_music.py there: made from nothing, nobody's rights, so a film can go
  // on YouTube), as MP3s in the art: film_intro_<piece>.mp3 (18 s, the titles and their fade) and film_end.mp3.
  /** The pieces, by name: -Dmusic=<a piece> asks for one, none for none, else (auto) one at random that suits the fleets. */
  public static final String[] MUSIC = { "sparta", "rome", "carthage_pipes", "carthage_war", "successors", "persia_horns", "persia_reed", "hoplite", "legion" };
  /** Which pieces suit which fleets, by the words of the side's name (Antony's fleet sailed with Cleopatra's). */
  static final String[][] MUSIC_CULTURES = {
    { "sparta|hoplite", "greek|greeks|athenian|athenians|peloponnesian|peloponnesians|spartan|spartans|syracusan|syracusans|corinthian|corinthians|corcyrean|corcyreans|rhodian|rhodians|ionian|ionians|chian|samian" },
    { "rome|legion", "roman|romans|rome|octavian|octavians|antonian|antonians|pompeian|pompeians|caesarian|caesarians|republican|triumvirs|sextus" },
    { "successors", "antonian|antonians|ptolemaic|egyptian|egyptians|seleucid|seleucids|macedonian|macedonians|antigonid|antigonids|demetrius|cleopatra" },
    { "carthage_pipes|carthage_war", "carthaginian|carthaginians|carthage|punic|phoenician|phoenicians" },
    { "persia_horns|persia_reed", "persian|persians|median|medes|cypriot|cypriots|cilician|cilicians" },
  };
  static final Random MUSIC_DICE = new Random();
  static boolean noMusic() { String m = System.getProperty("music", "auto").trim().toLowerCase(Locale.ROOT); return m.equals("none") || m.equals("0") || m.equals("off"); }
  /** The pieces that suit the battle's fleets; Greek pieces when no name says. */
  static List<String> musicFor(Scenario sc) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    for (Side sd : Side.values()) {
      String name = sc.sideName.get(sd); if (name == null) continue;
      for (String word : name.toLowerCase(Locale.ROOT).split("[^a-z]+"))
        for (String[] c : MUSIC_CULTURES) if (word.matches(c[1])) out.addAll(Arrays.asList(c[0].split("\\|")));
    }
    if (out.isEmpty()) out.add("sparta");
    return new ArrayList<>(out);
  }
  /** The opening's piece, then another for the tour and interludes, the closing chord as the result comes up. */
  @Override public String music(String kind, String not) {
    if ("end".equals(kind)) return "0".equals(System.getProperty("endsound")) || noMusic() ? null : "film_end.mp3";
    if (noMusic()) return null;
    String m = System.getProperty("music", "auto").trim().toLowerCase(Locale.ROOT);
    List<String> c = new ArrayList<>();
    if ("intro".equals(kind) && Arrays.asList(MUSIC).contains(m)) c.add(m); else c.addAll(musicFor(g.scenario));
    List<String> files = new ArrayList<>(); for (String x : c) files.add("film_intro_" + x + ".mp3");
    if (files.size() > 1) files.remove(not);
    return files.get(MUSIC_DICE.nextInt(files.size()));
  }
  /** The music well under the game's own sounds (CCA's and CCN's level). */
  @Override public float musicDb() { return -14f; }
  @Override public List<Object[]> heard() { return heard; }
  /** A sound as mono samples: the module's MP3s through Vassal's own decoder (jlayer), WAVs through Java Sound. */
  @Override public float[] decode(String name, int rate) {
    byte[] b = Sounds.bytes(name); if (b == null) return null;
    try {
      if (name.endsWith(".mp3")) {
        javazoom.jl.decoder.Bitstream bs = new javazoom.jl.decoder.Bitstream(new ByteArrayInputStream(b));
        javazoom.jl.decoder.Decoder dec = new javazoom.jl.decoder.Decoder();
        List<Float> out = new ArrayList<>(); int srcRate = rate;
        for (javazoom.jl.decoder.Header hd; (hd = bs.readFrame()) != null; bs.closeFrame()) {
          javazoom.jl.decoder.SampleBuffer sb = (javazoom.jl.decoder.SampleBuffer) dec.decodeFrame(hd, bs);
          int ch = sb.getChannelCount(); srcRate = sb.getSampleFrequency(); short[] buf = sb.getBuffer();
          for (int i = 0; i + ch - 1 < sb.getBufferLength(); i += ch) { float v = 0; for (int c = 0; c < ch; c++) v += buf[i + c]; out.add(v / ch / 32768f); }
        }
        float[] mono = new float[out.size()]; for (int i = 0; i < mono.length; i++) mono[i] = out.get(i);
        return resample(mono, srcRate, rate);
      }
      try (javax.sound.sampled.AudioInputStream in0 = javax.sound.sampled.AudioSystem.getAudioInputStream(new ByteArrayInputStream(b))) {
        javax.sound.sampled.AudioFormat f = new javax.sound.sampled.AudioFormat(in0.getFormat().getSampleRate(), 16, 1, true, false);
        try (javax.sound.sampled.AudioInputStream in = javax.sound.sampled.AudioSystem.getAudioInputStream(f, in0)) {
          byte[] all = in.readAllBytes(); float[] mono = new float[all.length / 2];
          for (int i = 0; i < mono.length; i++) mono[i] = (short) ((all[2 * i] & 0xff) | (all[2 * i + 1] << 8)) / 32768f;
          return resample(mono, (int) f.getSampleRate(), rate);
        }
      }
    } catch (Exception | LinkageError e) { return null; }
  }
  static float[] resample(float[] in, int from, int to) {
    if (from == to || from <= 0) return in;
    int n = (int) ((long) in.length * to / from); float[] out = new float[n];
    for (int i = 0; i < n; i++) { double x = i * (double) from / to; int a = (int) x; double f = x - a; float va = in[Math.min(a, in.length - 1)], vb = in[Math.min(a + 1, in.length - 1)]; out[i] = (float) (va + (vb - va) * f); }
    return out;
  }
  /** The module's mark, bottom right (core "A film carries its module and version"). */
  @Override public void mark(BufferedImage im, double alpha, double scale) {
    if (alpha <= 0) return;
    Graphics2D gr = im.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
    String t = "Commands & Colors: Neptune Ultimate Edition " + ccnepue.vassal.CCNepUEModule.VERSION;
    gr.setFont(new Font(Font.SERIF, Font.ITALIC, (int) Math.round(20 * u * scale))); FontMetrics fm = gr.getFontMetrics();
    gr.setColor(new Color(0, 0, 0, 150)); gr.drawString(t, w - fm.stringWidth(t) - (int) (22 * u) + 2, h - (int) (18 * u) + 2);
    gr.setColor(new Color(0xe8e0c8)); gr.drawString(t, w - fm.stringWidth(t) - (int) (22 * u), h - (int) (18 * u));
    gr.dispose();
  }
  @Override public String title() { Scenario sc = g.scenario; return sc.name.isEmpty() ? log.scenarioRef : sc.name + (sc.date.isEmpty() ? "" : " - " + sc.date); }
  @Override public int turn(int at) { return g.turn(); }
  /** The turns the battle runs to (the film's progress window says "Turn 12 of 14"): the game replayed once, unseen. */
  @Override public int turns() {
    if (turnsCount < 0) {
      turnsCount = 0;
      try { Game r = new Game(g.scenario, new Random(0)); for (String x : log.history) { try { r.applyRecorded(Action.decode(x)); } catch (RuntimeException e) { } turnsCount = Math.max(turnsCount, r.turn()); } }
      catch (RuntimeException e) { turnsCount = 0; }
    }
    return turnsCount;
  }
  private int turnsCount = -1;

  static void paint(Graphics2D g, JComponent c, int x, int y, int cw, int ch) {
    c.setSize(cw, ch); c.doLayout(); Standalone.layout(c);
    Graphics2D sub = (Graphics2D) g.create(x, y, cw, ch); c.printAll(sub); sub.dispose();
  }
  static List<String> wrap(String text, FontMetrics fm, int width) {
    List<String> out = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String word : text.split(" ")) {
      if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) { out.add(line.toString()); line.setLength(0); }
      if (line.length() > 0) line.append(' ');
      line.append(word);
    }
    if (line.length() > 0) out.add(line.toString());
    return out;
  }

  /** Seconds a step stays on screen: long enough to read its dice, short for a plain move. */
  double hold(Action a, int newRolls, int newLines) {
    double t;
    if (newRolls > 0) t = 2.2 + 0.9 * (newRolls - 1);
    else if (a.type == Action.Type.MOVE || a.type == Action.Type.ORDER) t = 0.7;
    else t = 1.1;
    return Math.max(t, Math.min(4.0, 0.6 * newLines)) * speed;
  }


  private static Boolean have;
  /** ffmpeg is installed (checked once per session). */
  public static synchronized boolean available() { if (have == null) have = ffmpeg() != null; return have; }
  /** ffmpeg on this computer, or null: the PATH, then the usual install places (Homebrew, /usr/local, Windows). */
  static String ffmpeg() {
    String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "ffmpeg.exe" : "ffmpeg";
    List<String> dirs = new ArrayList<>(Arrays.asList(System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)));
    dirs.addAll(Arrays.asList("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "C:\\ffmpeg\\bin", "C:\\Program Files\\ffmpeg\\bin"));
    String own = System.getProperty("ccnepue.ffmpeg"); if (own != null && new File(own).canExecute()) return own;
    for (String d : dirs) { File f = new File(d, exe); if (!d.isEmpty() && f.canExecute()) return f.getPath(); }
    return null;
  }

  /** Art and scenarios read from the module file (when filming for a module's own Record video). */
  static void useModule(File vmod) throws IOException {
    java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod);
    Art.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry("images/" + n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
    Scenarios.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry(n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
  }

  /** "a-b,c-d": the recorded stretches of the game, by action number (from inclusive, to exclusive); none: all of it. */
  static List<int[]> segments(String spec, int size) {
    List<int[]> l = new ArrayList<>();
    if (spec == null || spec.trim().isEmpty()) { l.add(new int[] { 0, size }); return l; }
    for (String part : spec.split(",")) {
      String[] ab = part.trim().split("-");
      int from = Math.max(0, Math.min(size, Integer.parseInt(ab[0]))), to = ab.length > 1 && !ab[1].isEmpty() ? Math.min(size, Integer.parseInt(ab[1])) : size;
      if (to > from) l.add(new int[] { from, to });
    }
    return l;
  }

  /**
   * java ... ccnepue.ui.GameFilm <log or save> <video file, without extension>
   *   -Dccnepue.vmod=<module> (art and scenarios from it) or -Dccnepue.art=<folder>; -Dsegments=a-b,c-d; -Dw -Dh; -Dfast=1;
   *   -Dscreen=1; -Dkeep=1 keeps the working files. Prints "PROGRESS done total" as it goes and "VIDEO <file> <n> s" at the end.
   * An .mp4 (H.264, made by ffmpeg) with sound and the battle log as a subtitle track that is off until turned on. Needs
   * ffmpeg (the module greys out its video items without it, and says how to get it).
   */
  public static void main(String[] a) {
    try { run(a); }
    catch (ccue.film.FilmRun.Failed f) { System.out.println("ERROR " + f.getMessage()); System.exit(1); }
    catch (Throwable t) { System.out.println("ERROR " + t); t.printStackTrace(System.out); System.exit(1); }   // never left hanging (Swing threads)
  }
  static void run(String[] a) throws Exception {
    if (System.getProperty("ccnepue.vmod") != null) useModule(new File(System.getProperty("ccnepue.vmod")));
    else Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, false);   // films are flat
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, !"0".equals(System.getProperty("closeup")));   // each attack zoomed in on (-Dcloseup=0: none)
    GameLog log = GameLog.read(Paths.get(a[0]), "CCNEPUES", "CCNEPUEA");
    if (log == null) { System.out.println("ERROR no CCNep UE game in " + a[0]); System.exit(2); }
    String text = Scenarios.text(log.scenarioRef);
    if (text == null) { System.out.println("ERROR unknown scenario " + log.scenarioRef); System.exit(2); }
    String ff = ffmpeg();
    if (ff == null) { System.out.println("ERROR ffmpeg is not installed"); System.exit(1); }
    int w = Integer.getInteger("w", 2560), h = Integer.getInteger("h", 1440);
    double speed = "1".equals(System.getProperty("fast")) ? 0.5 : 1.0;
    List<int[]> segs = segments(System.getProperty("segments"), log.history.size());
    if (segs.isEmpty()) segs.add(new int[] { 0, log.history.size() });
    Scenario sc = Scenario.parse(text);
    Game g = new Game(sc, new Random(0));
    final GameFilm[] f = new GameFilm[1]; final List<int[]> sg = segs;
    SwingUtilities.invokeAndWait(() -> f[0] = new GameFilm(g, log, sg, w, h, speed));
    f[0].fileDate = new File(a[0]).lastModified();
    ccue.film.FilmRun run = new ccue.film.FilmRun(f[0], ccue.film.FilmStyle.ccn().withProperties(), ff);
    File base = new File(a[1]);
    double len = run.run(base);
    ccue.show.Clock.stopFilm();
    System.out.println("VIDEO " + new File(base.getPath() + ".mp4").getAbsolutePath() + " " + Math.round(len) + " s");
    System.exit(0);
  }
}
