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
 * Not yet here (staged, as CCA / CCN films): the side column, the battlefield tour, callouts, close-ups, music.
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
    ccue.show.Clock.startFilm(t0);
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
    gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, w, h);
    paint(gr, p.leftBar, 0, 0, w / 2, BAR);
    paint(gr, p.rightBar, w / 2, 0, w - w / 2, BAR);
    paint(gr, p.board, 0, BAR, w, h - BAR - CAPTION);
    int cy = h - CAPTION;
    gr.setColor(STRIP); gr.fillRect(0, cy, w, CAPTION);   // the strip dark, its lines light (the credits roll up it)
    if (dark) { gr.dispose(); return im; }
    paint(gr, p.table, w - CARDS, cy, CARDS, CAPTION);
    gr.setColor(new Color(0xece4cc)); int size = 30;
    List<String> lines = new ArrayList<>();
    while (true) {   // the step's lines, wrapped, in the largest type that fits
      Font font = new Font(Font.SERIF, Font.PLAIN, size); FontMetrics fm = gr.getFontMetrics(font);
      lines.clear();
      for (String c : caption) lines.addAll(wrap(c, fm, w - CARDS - 60));
      if (lines.size() * fm.getHeight() <= CAPTION - 30 || size <= 16) { gr.setFont(font); break; }
      size -= 2;
    }
    FontMetrics fm = gr.getFontMetrics(); int max = (CAPTION - 30) / fm.getHeight();
    if (lines.size() > max) lines = lines.subList(lines.size() - max, lines.size());   // the latest lines when a step says a lot
    int y = cy + 15 + fm.getAscent();
    for (String l : lines) { gr.drawString(l, 30, y); y += fm.getHeight(); }
    gr.dispose();
    return im;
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
  static final class NepStep extends ccue.film.FilmRun.Step { final Action a; final int rolls, lines; NepStep(int next, List<String> c, Action a, int rolls, int lines) { super(next, c); this.a = a; this.rolls = rolls; this.lines = lines; } }

  @Override public int width() { return w; }
  @Override public int height() { return h; }
  @Override public double u() { return u; }
  @Override public int boardTop() { return (int) Math.round(BAR * u); }
  @Override public int stripY() { return (int) Math.round((lh - CAPTION) * u); }
  @Override public long t0() { return t0; }
  @Override public long now() { return ccue.show.Clock.now(); }
  @Override public void advance(long ms) { ccue.show.Clock.advance(ms); }
  @Override public boolean tick() { return p.board.filmTick(); }
  @Override public boolean pending() { return ccue.show.Clock.pending(); }
  @Override public boolean drawingOn() { return p.board.filmTick(); }
  @Override public void held() { }
  @Override public boolean reading() { return false; }
  @Override public BufferedImage frame(List<String> caption, boolean first) { return frame(caption, false, false); }
  @Override public BufferedImage openingFrame() { return frame(Collections.emptyList(), true, true); }
  @Override public BufferedImage endFrame() { return frame(Collections.emptyList(), false, true); }
  @Override public void battleBegins() { }
  @Override public ccue.film.FilmRun.Tour tour() { return null; }
  @Override public int size() { return log.history.size(); }
  @Override public int opening() {   // the set-up steps before the first card (the scenario's own placing) are applied unseen
    while (applied < size() && segs.get(0)[0] > applied) applied(applied);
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
    return new NepStep(applied, linesFrom(lines0), a, g.rolls.size() - rolls0, g.logMsgs().size() - lines0);
  }
  @Override public void begin(ccue.film.FilmRun.Step s) { }
  @Override public void settle(ccue.film.FilmRun.Step s) { }
  @Override public double hold(ccue.film.FilmRun.Step s, double played) {
    NepStep n = (NepStep) s;
    double t = hold(n.a, n.rolls, n.lines);
    return Math.max(0.4 * speed, t - Math.min(played, t * 0.5));   // the animation already gave some of the time to read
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
    String when = playedOn();
    if (when != null) l.add(new String[] { "S", I18n.t("ui.film.playedOn", when), ccue.film.FilmCards.LATE });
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
    l.add(new String[] { "H", I18n.t("ui.film.creditModule") });
    l.add(new String[] { "B", "Commands & Colors: Neptune Ultimate Edition " + ccnepue.vassal.CCNepUEModule.VERSION });
    return l;
  }
  @Override public String music(String kind, String not) { return null; }
  @Override public float musicDb() { return -8f; }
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
