package ccnepue.ui;

import ccnepue.engine.*;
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
 * A finished game as a film (Mark, 11 Nov 2026: "output the game as a video"). Reads a CCNep UE log or save, replays it
 * one action at a time through the engine, and draws the game screen after each one as a frame: what the players saw,
 * the battle dice included. Writes the frames, an ffmpeg concat list (each frame held for as long as its step needs:
 * a roll longer than a move) and the battle log as subtitles timed to the frames, then runs ffmpeg when it is there.
 *   java -Djava.awt.headless=true -Dccnepue.art=art -cp build/mod:<VASSAL lib>/* ccnepue.ui.GameFilm <log.vlog|.vsav> <out dir>
 *   (-Dw=1920 -Dh=1080; -Dfrom=<action> -Dto=<action> for part of a game; -Dfast=1 halves the holds)
 * Possibly core (cc-ue-core docs/seeding.md): the frame list, holds, subtitles and ffmpeg step know no CCA rules; only
 * {@link #frame} (the screen) and {@link #hold} (what a step is) are the game's.
 */
public final class GameFilm {
  final int w, h; final double speed;
  final Standalone s; final GamePanel p;

  GameFilm(Game g, int w, int h, double speed) {
    this.w = w; this.h = h; this.speed = speed;
    s = new Standalone(g); p = s.panel = new GamePanel(new Watcher(g)); p.board.film = !SCREEN;
    p.setSize(w, h); Standalone.layout(p);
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

  /** The frame: the two sides' bars along the top, the battlefield across the full width, and below it this step's
   *  lines of the battle log with the cards in play beside them (no buttons, hands or prompts: a film, not a screen). */
  BufferedImage frame(List<String> caption) {
    p.refresh(); p.setSize(w, h); Standalone.layout(p); p.doLayout(); p.validate();
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    if (SCREEN) { p.printAll(gr); gr.dispose(); return im; }
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, w, h);
    paint(gr, p.leftBar, 0, 0, w / 2, BAR);
    paint(gr, p.rightBar, w / 2, 0, w - w / 2, BAR);
    paint(gr, p.board, 0, BAR, w, h - BAR - CAPTION);
    int cy = h - CAPTION;
    gr.setColor(GamePanel.PARCH); gr.fillRect(0, cy, w - CARDS, CAPTION);
    paint(gr, p.table, w - CARDS, cy, CARDS, CAPTION);
    gr.setColor(new Color(0x2b2a33)); int size = 30;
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

  static String srtTime(double t) {
    long ms = Math.round(t * 1000);
    return String.format("%02d:%02d:%02d,%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000);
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
   *   -Dscreen=1; -Dkeep=1 keeps the frames. Prints "PROGRESS done total" as it goes and "VIDEO <file>" at the end.
   * An .mp4 (H.264, made by ffmpeg) with the battle log as a subtitle track that is off until turned on. Needs ffmpeg
   * (the module greys out its video items without it, and says how to get it).
   */
  public static void main(String[] a) {
    try { run(a); }
    catch (Throwable t) { System.out.println("ERROR " + t); t.printStackTrace(System.out); System.exit(1); }   // never left hanging (Swing threads)
  }
  static void run(String[] a) throws Exception {
    if (System.getProperty("ccnepue.vmod") != null) useModule(new File(System.getProperty("ccnepue.vmod")));
    else Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    GameLog log = GameLog.read(Paths.get(a[0]), "CCNEPUES", "CCNEPUEA");
    if (log == null) { System.out.println("ERROR no CCNep UE game in " + a[0]); System.exit(2); }
    String text = Scenarios.text(log.scenarioRef);
    if (text == null) { System.out.println("ERROR unknown scenario " + log.scenarioRef); System.exit(2); }
    File base = new File(a[1]); File parent = base.getAbsoluteFile().getParentFile(); parent.mkdirs();
    Path frames = Files.createTempDirectory(parent.toPath(), "." + base.getName() + "-frames");
    int w = Integer.getInteger("w", 1920), h = Integer.getInteger("h", 1080);
    double speed = "1".equals(System.getProperty("fast")) ? 0.5 : 1.0;
    List<int[]> segs = segments(System.getProperty("segments"), log.history.size());
    int total = 0; for (int[] sg : segs) total += sg[1] - sg[0];
    Scenario sc = Scenario.parse(text);
    Game g = new Game(sc, new Random(0));
    StringBuilder concat = new StringBuilder("ffconcat version 1.0\n"), srt = new StringBuilder();
    List<String> names = new ArrayList<>(); List<Integer> holds = new ArrayList<>();
    final GameFilm[] f = new GameFilm[1];
    SwingUtilities.invokeAndWait(() -> f[0] = new GameFilm(g, w, h, speed));
    double clock = 0; int done = 0, subs = 0, applied = 0;
    javax.imageio.ImageWriter jw = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
    javax.imageio.ImageWriteParam jp = jw.getDefaultWriteParam(); jp.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT); jp.setCompressionQuality(0.92f);
    for (int[] sg : segs) {
      while (applied < sg[0]) g.applyRecorded(Action.decode(log.history.get(applied++)));
      List<String> opening = new ArrayList<>(); opening.add(I18n.t("ui.film.resume", g.turn()));
      for (int i = sg[0]; i <= sg[1]; i++) {   // the first frame of a stretch is the position it starts from
        Action act = null; int rolls0 = g.rolls.size(), lines0 = g.logMsgs().size();
        if (i > sg[0]) { act = Action.decode(log.history.get(applied++)); g.applyRecorded(act); done++; }
        int newRolls = g.rolls.size() - rolls0, newLines = g.logMsgs().size() - lines0;
        List<String> caption = new ArrayList<>();
        if (act == null) caption.addAll(sg[0] == 0 ? Collections.singletonList(sc.name + (sc.date.isEmpty() ? "" : " (" + sc.date + ")")) : opening);
        for (int k = lines0; k < g.logMsgs().size(); k++) {
          String line = Text.EN.render(g, g.logMsgs().get(k)).replaceAll("\\s+", " ").trim();
          if (!line.isEmpty()) caption.add(line);
        }
        final BufferedImage[] im = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> im[0] = f[0].frame(caption));
        String name = String.format("f%05d.jpg", names.size());
        try (javax.imageio.stream.ImageOutputStream os = javax.imageio.ImageIO.createImageOutputStream(frames.resolve(name).toFile())) {
          jw.setOutput(os); jw.write(null, new javax.imageio.IIOImage(im[0], null, null), jp);
        }
        double t = act == null ? 2.5 * speed : f[0].hold(act, newRolls, newLines);
        names.add(name); holds.add((int) Math.round(t * 1000));
        concat.append("file ").append(name).append("\nduration ").append(String.format(Locale.ROOT, "%.3f", t)).append('\n');
        if (!caption.isEmpty()) srt.append(++subs).append('\n').append(srtTime(clock)).append(" --> ").append(srtTime(clock + t)).append('\n').append(String.join("\n", caption)).append("\n\n");
        clock += t;
        System.out.println("PROGRESS " + done + " " + total);
      }
    }
    if (!names.isEmpty()) concat.append("file ").append(names.get(names.size() - 1)).append('\n');   // ffmpeg needs the last frame again
    Files.write(frames.resolve("frames.ffconcat"), concat.toString().getBytes(StandardCharsets.UTF_8));
    Files.write(frames.resolve("game.srt"), srt.toString().getBytes(StandardCharsets.UTF_8));
    String title = sc.name.isEmpty() ? log.scenarioRef : sc.name + (sc.date.isEmpty() ? "" : " - " + sc.date);
    String ff = ffmpeg(); File video = null;
    if (ff == null) System.out.println("ERROR ffmpeg is not installed: the frames are in " + frames);
    else {
      File mp4 = new File(base.getPath() + ".mp4");
      Process pr = new ProcessBuilder(ff, "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", "frames.ffconcat",
          "-i", "game.srt", "-map", "0:v", "-map", "1:s", "-c:s", "mov_text", "-disposition:s:0", "0", "-metadata:s:s:0", "language=eng",
          "-metadata", "title=" + title, "-vf", "fps=25,format=yuv420p", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
          "-movflags", "+faststart", mp4.getAbsolutePath()).directory(frames.toFile()).redirectErrorStream(true).start();
      try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream()))) { String l; while ((l = r.readLine()) != null) System.out.println("ffmpeg: " + l); }
      if (pr.waitFor() == 0) video = mp4; else System.out.println("ERROR ffmpeg failed: the frames are in " + frames);
    }
    if (video == null) System.exit(1);
    if (!"1".equals(System.getProperty("keep"))) {   // the frames are ours: remove them
      try (DirectoryStream<Path> ds = Files.newDirectoryStream(frames)) { for (Path q : ds) Files.delete(q); }
      Files.delete(frames);
    }
    System.out.println("VIDEO " + video.getAbsolutePath() + " " + Math.round(clock) + " s");
    System.exit(0);
  }
}
