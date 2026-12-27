package ccue.film;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * A battle film's running order, the same for every module (Mark, 2 Dec 2026: one film maker for every module, "options
 * can cover any significant variations in style"). It covers ffmpeg, the opening titles (and an optional battlefield
 * tour), and the battle step by step. Each step's animation is played out, then held to be read. The stretches a
 * highlights film leaves out become interludes. Then come the result, the figures and the credits, the subtitles, the
 * sound track and the mux.
 *
 * The game supplies a {@link Host}: its board picture, its film clock, what a step is and its lines. From CCN UE 0.1.298's
 * GameFilm, which this replaces step for step.
 *
 * <p>Threads: {@link #run} is called off the Swing thread. Every Host method that draws or moves the clock is called on
 * the Swing thread ({@link Host} says which).
 */
public final class FilmRun {
  public static final int FPS = 25, STEP_MS = 1000 / FPS, RATE = 44100;
  /** The longest a step's animation is filmed for (a guard). */
  public static final int MAX_ANIM_MS = 30_000;

  /** One step of the battle as filmed: the step at {@code next} comes after it; the strip's lines; anything of the game's. */
  public static class Step {
    public final int next; public final List<String> caption;
    public Step(int next, List<String> caption) { this.next = next; this.caption = caption; }
  }
  /** A stretch left out: the headline over the battlefield and the story told in the strip. */
  public static final class Interlude {
    public final List<String> head, tale;
    public Interlude(List<String> head, List<String> tale) { this.head = head; this.tale = tale; }
  }
  /** The battlefield tour after the titles: its length, its first picture (the titles fade into it) and its frames. */
  public interface Tour {
    double seconds();
    BufferedImage first();
    void play(Frames out) throws Exception;
  }

  /** What the game gives its film. [ui]: called on the Swing thread. */
  public interface Host {
    int width(); int height();
    /** The film's scale (1 at 1080 lines). */
    double u();
    /** Where the battlefield begins, and where the strip below it begins. */
    int boardTop(); int stripY();
    /** The film clock's start (the times of {@link #heard()} are on it), now, and moving it on [ui]. */
    long t0(); long now(); void advance(long ms);
    /** The animations moved on to now [ui]: true while anything still moves. */
    boolean tick();
    /** The film clock has something still to happen (a sound or move timed ahead) [ui]. */
    boolean pending();
    /** While a step is held [ui]: anything that still changes from frame to frame (dice fading, the strip scrolling, a
     *  callout or headline showing). */
    boolean drawingOn();
    /** While a step is held [ui]: called each frame drawn (the next callout waiting comes up). */
    void held();
    /** Whether the step must be held on past its time to be read (the strip still scrolling, callouts to come). */
    boolean reading();
    /** The board as filmed now [ui]; {@code first}: the step's first picture (the strip's new lines start). */
    BufferedImage frame(List<String> caption, boolean first);
    /** The opening position with the strip dark and the side column hidden, under the titles [ui]. */
    BufferedImage openingFrame();
    /** The last position with the strip dark, under the result [ui]. */
    BufferedImage endFrame();
    /** The battle begins (the side column comes up) [ui]. */
    void battleBegins();
    /** The tour, or null. Called after {@link #openingFrame}. */
    Tour tour() throws Exception;

    /** The steps: how many, the steps applied unseen before the battle (returns where the battle starts), and the
     *  stretches to film, each {from, to}. */
    int size(); int opening(); List<int[]> stretches();
    /** Applies the steps from {@code at}, unseen, up to {@code to}; returns what is told of them. */
    Interlude skip(int at, int to);
    /** The interlude begins [ui]: the board jumps ahead and draws what moved; it shows for {@code ms}. */
    void beginInterlude(Interlude i, long ms);
    /** The interlude is over [ui]. */
    void endInterlude();
    /** Applies one film step from {@code at} (one or more of the game's steps); null: nothing to show (a repeat). */
    Step play(int at);
    /** The step's first picture is about to be drawn [ui] (its callout as it begins). */
    void begin(Step s);
    /** The step's dice and moves have played out [ui] (its headline, the callouts that tell what the dice did). */
    void settle(Step s);
    /** How long the step is held to be read, in seconds, its animation having played for {@code played}. */
    double hold(Step s, double played);

    /** The cards' lines (FilmCards styles). */
    List<String[]> openingLines(); List<String[]> resultLines(); List<String[]> creditLines();
    /** A match's game heading ("Game 1", who led which army, when it was played), shown as the game begins; null: none
     *  (core film standard "A match is one film"). */
    default List<String[]> headingLines() { return null; }
    /** The match summary after the return game's result (each game's result and the match's), under which the credits
     *  roll; null: none. */
    default List<String[]> matchLines() { return null; }
    /** A piece of music for the opening ("intro"), the tour or an interlude ("interlude", another than {@code not}), or
     *  the end ("end"); null for none. Its name as {@link #heard()} has it. */
    String music(String kind, String not);
    /** The music's level (dB). */
    float musicDb();
    /** Every sound heard: {time on the film clock (Long), name, gain dB (Float)[, length ms (Long)]}; kept by the game
     *  as its sounds play. */
    List<Object[]> heard();
    /** A sound as mono samples at {@code rate}, or null. */
    float[] decode(String name, int rate);
    /** The module's mark (core "A film carries its module and version"). */
    void mark(BufferedImage im, double alpha, double scale);
    /** The video's title (its metadata). */
    String title();
    /** The part of the frame the title card leaves as it is, or null: the game and scenario details (the battle's name,
     *  its date, its box), in the frame from the opening's first moment and never shaded or written over by the titles,
     *  whose lines are centred clear of it (core "Battle film opening: the game and scenario details at once"; Mark, 6 Dec
     *  2026: "in videos, the game and scenario details ... should fade in immediately"). */
    default Rectangle titleClear() { return null; }
    /** The game's turn at step {@code at} (1 up), and how many turns the game had, for the progress window's "Turn 12
     *  of 14" ({@link FilmProgress}); 0: not known (the window says "Filming the battle"). */
    default int turn(int at) { return 0; }
    default int turns() { return 0; }
  }

  /** The style's timings: the title's length, its fade, when the late lines come in, where its text sits, and how long
   *  the result is held. CCN's by default. */
  public double titleS = 9, titleFadeS = 1.8, titleLateS = 4, titleTextAt = 0.38, resultS = 5, endHoldS = 2;
  /**
   * A match is one film (core film standard; Mark, 4 Dec 2026: "MAKE IT one video though! not two spliced together - so
   * heading Game 1 / Game 2 / end credits just once - at the end! battle summaries for each but then finally a match
   * summary"). 0: a game of its own. 1: the match's first game: the titles (and tour), its "Game 1" heading, its battle
   * and its result, no credits. 2: the return game: its "Game 2" heading (no titles or tour), its battle, its result,
   * the match summary, then the credits. The game joins the two films into one (ffmpeg concat, no re-encoding).
   * -Dmatch=1|2 sets it.
   */
  public int match = Integer.getInteger("match", 0);
  /** How long a match's game heading is held, after its fade in. */
  public double headingS = 4.5;
  /** Words read a second in an interlude's story; its shortest and longest time on screen. */
  public double taleWordsS = 3.2; public long segueMinMs = 5000, segueMaxMs = 11000;
  /** The film's level overall. */
  public float master = 0.5f;
  public final FilmStyle style;
  final Host host; final String ffmpeg;
  /** Times of the subtitles: {from s, to s, text}. */
  final List<Object[]> subs = new ArrayList<>();
  public FilmRun(Host host, FilmStyle style, String ffmpeg) { this.host = host; this.style = style; this.ffmpeg = ffmpeg; }

  /** A failure the player is told of; {@link #work} holds the film's parts when kept. */
  public static final class Failed extends Exception { public final Path work; Failed(String m, Path work) { super(m); this.work = work; } }

  static void onUi(Runnable r) throws Exception { if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeAndWait(r); }

  /** Makes the film {@code base}.mp4; returns its length in seconds. -Dkeep=1 keeps the working files. */
  public double run(File base) throws Exception {
    File parent = base.getAbsoluteFile().getParentFile(); parent.mkdirs();
    Path work = Files.createTempDirectory(parent.toPath(), "." + base.getName() + "-film");
    boolean[] keepWork = new boolean[1];
    Thread hook = new Thread(() -> { if (!keepWork[0] && !"1".equals(System.getProperty("keep"))) try { deleteTree(work); } catch (IOException e) { } });
    Runtime.getRuntime().addShutdownHook(hook);
    int w = host.width(), h = host.height();
    File vlog = work.resolve("ffmpeg-video.log").toFile();
    Process enc = new ProcessBuilder(ffmpeg, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", w + "x" + h, "-r", "" + FPS,
        "-i", "-", "-vf", "format=yuv420p", "-c:v", "libx264", "-preset", "fast", "-crf", "21", "-threads", "0", "video.mp4")
        .directory(work.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(vlog).start();
    OutputStream frameOut = new BufferedOutputStream(enc.getOutputStream(), 1 << 22);
    Frames out = new Frames(frameOut, FPS, host::mark);
    try {
      film(out);
      System.out.println("STAGE sound");   // the last frames encoded, the sound track mixed and the film put together
      frameOut.close();
    } catch (IOException e) {
      keepWork[0] = true; throw new Failed("the video could not be written: " + e + " " + tail(vlog), work);
    }
    if (enc.waitFor() != 0) { keepWork[0] = true; throw new Failed("ffmpeg failed: " + tail(vlog), work); }
    double length = out.seconds();
    StringBuilder srt = new StringBuilder(); int k = 0;
    for (Object[] sb : subs) srt.append(++k).append('\n').append(FilmText.srtTime((Double) sb[0])).append(" --> ").append(FilmText.srtTime((Double) sb[1])).append('\n').append(sb[2]).append("\n\n");
    Files.write(work.resolve("game.srt"), srt.toString().getBytes(StandardCharsets.UTF_8));
    boolean sound = soundTrack(length, work.resolve("sound.wav").toFile());
    File mp4 = new File(base.getPath() + ".mp4");
    List<String> mux = new ArrayList<>(Arrays.asList(ffmpeg, "-y", "-loglevel", "error", "-i", "video.mp4"));
    if (sound) mux.addAll(Arrays.asList("-i", "sound.wav"));
    if (k > 0) mux.addAll(Arrays.asList("-i", "game.srt"));
    mux.addAll(Arrays.asList("-map", "0:v"));
    if (sound) mux.addAll(Arrays.asList("-map", "1:a", "-c:a", "aac", "-b:a", "160k"));
    if (k > 0) mux.addAll(Arrays.asList("-map", (sound ? 2 : 1) + ":s", "-c:s", "mov_text", "-disposition:s:0", "0", "-metadata:s:s:0", "language=eng"));
    mux.addAll(Arrays.asList("-c:v", "copy", "-metadata", "title=" + host.title(), "-movflags", "+faststart", mp4.getAbsolutePath()));
    File mlog = work.resolve("ffmpeg-mux.log").toFile();
    Process pr = new ProcessBuilder(mux).directory(work.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(mlog).start();
    if (pr.waitFor() != 0) { keepWork[0] = true; throw new Failed("ffmpeg failed: " + tail(mlog) + " (the film's parts are in " + work + ")", work); }
    if (!"1".equals(System.getProperty("keep"))) deleteTree(work);
    return length;
  }

  /** The pictures: titles, tour, the battle, the end. */
  void film(Frames out) throws Exception {
    List<Object[]> heard = host.heard();
    int applied = host.opening();
    final int[] applied0 = { applied };   // the step reached, for the turn line
    final BufferedImage[] im = new BufferedImage[1];
    System.out.println("STAGE titles");
    onUi(() -> im[0] = host.openingFrame());
    String intro = host.music("intro", null);
    if (match != 2) {   // the return game of a match has no titles of its own: the film's titles came before its first game
      Tour tour = host.tour();
      if (intro != null) synchronized (heard) { heard.add(tour == null ? new Object[] { host.t0(), intro, host.musicDb() } : new Object[] { host.t0(), intro, host.musicDb(), Math.round((titleS + titleFadeS) * 1000) + 800 }); }
      titles(im[0], out, tour == null ? null : tour.first());
      if (tour != null) {
        long len = Math.round(tour.seconds() * 1000);
        String tm = host.music("interlude", intro);
        if (tm != null) synchronized (heard) { heard.add(new Object[] { host.t0() + Math.round(out.seconds() * 1000), tm, host.musicDb(), len + 800 }); }
        tour.play(out);
      }
    }
    if (match > 0) {   // the game's heading: "Game 1" after the titles, "Game 2" up from black after the first game's end
      List<String[]> head = host.headingLines();
      if (head != null) { onUi(() -> im[0] = host.openingFrame()); heading(im[0], head, out, match == 2); }
    }
    onUi(host::battleBegins);
    int total = host.size(), turns = host.turns();
    int[] turnShown = { -1 };
    Runnable turnLine = () -> { if (turns <= 0) return; int tn = host.turn(Math.min(applied0[0], Math.max(0, total - 1))); if (tn > 0 && tn != turnShown[0]) { turnShown[0] = tn; System.out.println("TURN " + tn + " " + turns); } };
    System.out.println("STAGE battle");
    applied0[0] = applied; turnLine.run();
    System.out.println("PROGRESS " + applied + " " + total);
    List<int[]> segs = host.stretches();
    if (Boolean.getBoolean("film.debug")) { StringBuilder sb = new StringBuilder("STRETCHES"); for (int[] s2 : segs) sb.append(" ").append(s2[0]).append("-").append(s2[1]); System.out.println(sb); }
    for (int[] sg : segs) {
      if (sg[0] > applied) {
        int quietFrom; synchronized (heard) { quietFrom = heard.size(); }
        Interlude told = host.skip(applied, sg[0]); applied = sg[0];
        applied0[0] = applied; turnLine.run();
        System.out.println("PROGRESS " + applied + " " + total);
        String im2 = intro == null ? null : host.music("interlude", intro);
        double sf = out.seconds();
        segue(told, out, im2);
        quiet(quietFrom);
        List<String> st = new ArrayList<>(told.head); st.addAll(told.tale); subs.add(new Object[] { sf, out.seconds(), String.join("\n", st) });
      }
      while (applied < sg[1]) {
        Step s = host.play(applied);
        if (s == null) { applied++; continue; }
        applied = s.next;
        List<String> caption = s.caption;
        double from = out.seconds();
        catchUp(out);
        final boolean[] busy = new boolean[1];
        onUi(() -> { host.begin(s); im[0] = host.frame(caption, true); busy[0] = host.tick(); });
        out.put(im[0], 1);
        for (int ms = 0; busy[0] && ms < MAX_ANIM_MS; ms += STEP_MS) {
          onUi(() -> { host.advance(STEP_MS); busy[0] = host.tick() || host.pending(); im[0] = host.frame(caption, false); });
          out.put(im[0], 1);
        }
        double played = out.seconds() - from;
        onUi(() -> { host.settle(s); im[0] = host.frame(caption, false); });
        int n = Math.max(1, (int) Math.round(host.hold(s, played) * FPS));
        int left = n, extra = 0;
        while (left > 0 || host.reading() && extra < 30 * FPS) {   // held: drawn on while anything changes, else the picture repeated
          if (host.drawingOn()) {
            onUi(() -> { host.advance(STEP_MS); host.tick(); host.held(); im[0] = host.frame(caption, false); });
            out.put(im[0], 1);
          } else { final int k = left; onUi(() -> host.advance((long) k * STEP_MS)); out.put(im[0], k); left = 0; continue; }
          if (left > 0) left--; else extra++;
        }
        if (!caption.isEmpty()) subs.add(new Object[] { from, out.seconds(), String.join("\n", caption) });
        applied0[0] = applied; turnLine.run();
        System.out.println("PROGRESS " + applied + " " + total);
      }
    }
    // the last position held, then the result and the battle in figures, then the credits up the strip
    System.out.println("STAGE ending");
    onUi(() -> { host.advance(STEP_MS); host.tick(); im[0] = host.frame(Collections.emptyList(), false); });
    out.put(im[0], (int) Math.round(endHoldS * FPS));
    String end = host.music("end", null);
    if (end != null) synchronized (heard) { heard.add(new Object[] { host.t0() + Math.round(out.seconds() * 1000) + 250, end, host.musicDb() }); }   // as the result comes up
    ending(out);
  }
  /** The music under the interlude now showing (the one sound it keeps). */
  Object[] segueMusic;
  /**
   * A stretch left out is heard as its music only (core film standard "A film is heard as it is seen"; Mark, 5 Dec 2026,
   * of the Halle film: "are you not cutting out sound when you summarise a sequence? It just seems more noisy than the
   * visual sequence justifies"). The game's sounds for the steps applied unseen, and any its board made as it jumped
   * to where they led, are taken off the track: everything heard since {@code from} but the interlude's music.
   */
  void quiet(int from) {
    List<Object[]> heard = host.heard();
    synchronized (heard) {
      for (int i = heard.size() - 1; i >= from; i--) if (heard.get(i) != segueMusic) heard.remove(i);
    }
    segueMusic = null;
  }
  /** The film clock brought up to the frames written. */
  void catchUp(Frames out) throws Exception {
    long want = host.t0() + Math.round(out.seconds() * 1000);
    onUi(() -> { long now = host.now(); if (want > now) host.advance(want - now); });
  }

  /** A stretch left out, told while the board shows where it led, for as long as its story takes to read. */
  void segue(Interlude told, Frames out, String music) throws Exception {
    int words = 0; for (String l : told.tale) words += l.trim().isEmpty() ? 0 : l.trim().split("\\s+").length;
    long ms = Math.max(segueMinMs, Math.min(segueMaxMs, Math.round((words / taleWordsS + 1.8) * 1000)));
    catchUp(out);
    List<Object[]> heard = host.heard();
    final BufferedImage[] im = new BufferedImage[1];
    onUi(() -> {
      if (music != null) synchronized (heard) { segueMusic = new Object[] { host.now(), music, host.musicDb(), ms + 600 }; heard.add(segueMusic); }
      host.beginInterlude(told, ms); im[0] = host.frame(told.tale, false);
    });
    out.put(im[0], 1);
    for (long t = STEP_MS; t < ms; t += STEP_MS) {
      onUi(() -> { host.advance(STEP_MS); host.tick(); im[0] = host.frame(told.tale, false); });
      out.put(im[0], 1);
    }
    onUi(host::endInterlude);
  }

  /** A match's game heading over the game's opening position: in (from black for the return game), held, then off
   *  the battlefield. */
  void heading(BufferedImage back, List<String[]> lines, Frames out, boolean fromBlack) throws Exception {
    int w = host.width(), h = host.height();
    BufferedImage card = titleCard(back, lines, false), black = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    int fadeIn = FPS * 7 / 10, n = (int) Math.round(headingS * FPS), fadeOut = FPS;
    for (int i = 0; i < fadeIn + n + fadeOut; i++) {
      BufferedImage fr = i < fadeIn ? FilmText.blend(fromBlack ? black : back, card, (i + 1) / (double) fadeIn)
          : i < fadeIn + n ? card : FilmText.blend(back, card, (fadeIn + n + fadeOut - i - 1) / (double) fadeOut);
      out.put(fr, 1);
    }
    final long adv = (long) (fadeIn + n + fadeOut) * STEP_MS;
    onUi(() -> host.advance(adv));
  }

  /** The opening: up from black over the darkened opening position (the game and scenario details, {@link
   *  Host#titleClear}, up with it and left undarkened), its lines in the upper part of the frame, when and
   *  who played fading in over its last {@link #titleLateS} seconds; then off the battlefield, or straight into the
   *  tour's first stop ({@code next}), with the module's mark (core "Battle film title card", "opening: timing"). */
  void titles(BufferedImage back, Frames out, BufferedImage next) throws Exception {
    int w = host.width(), h = host.height();
    List<String[]> lines = host.openingLines();
    BufferedImage early = titleCard(back, lines, true), full = titleCard(back, lines, false);
    BufferedImage black = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR), after = next != null ? next : back;
    int n = (int) Math.round(titleS * FPS), fadeIn = FPS, fadeOut = (int) Math.round(titleFadeS * FPS);
    int lateAt = Math.max(fadeIn, n + fadeOut - (int) Math.round(titleLateS * FPS)), lateIn = FPS * 4 / 5;
    for (int i = 0; i < n + fadeOut; i++) {
      BufferedImage card = i < lateAt ? early : i < lateAt + lateIn ? FilmText.blend(early, full, (i - lateAt + 1) / (double) lateIn) : full;
      BufferedImage fr = i < fadeIn ? FilmText.blend(black, card, (i + 1) / (double) fadeIn) : i < n ? card : FilmText.blend(after, card, (n + fadeOut - i - 1) / (double) fadeOut);
      out.markAlpha = i < n ? 1 : (n + fadeOut - i - 1) / (double) fadeOut;
      out.put(fr, 1);
    }
    out.markAlpha = 0;
    final long adv = (long) (n + fadeOut) * STEP_MS;
    onUi(() -> host.advance(adv));
  }
  BufferedImage titleCard(BufferedImage back, List<String[]> lines, boolean hideLate) {
    BufferedImage c = FilmText.copy(back); Graphics2D gr = c.createGraphics();
    Rectangle keep = host.titleClear(); int w = c.getWidth();
    java.awt.geom.Area shade = new java.awt.geom.Area(new Rectangle(0, 0, w, host.height()));
    if (keep != null) shade.subtract(new java.awt.geom.Area(keep));
    gr.setColor(new Color(16, 18, 14, 185)); gr.fill(shade);
    int[] band = textBand(w, keep);
    FilmCards.drawLines(gr, lines, host.u(), band[0], 0, (int) Math.round(host.height() * titleTextAt * 2), band[1], hideLate); gr.dispose(); return c;
  }
  /** Where a card's lines go across a frame {@code w} wide: {x, width}, centred on the frame and clear of {@code keep}
   *  (the whole width when there is nothing to keep clear of). */
  public static int[] textBand(int w, Rectangle keep) {
    if (keep == null || keep.isEmpty()) return new int[] { 0, w };
    int half = w / 2;
    if (keep.x + keep.width <= half) half = w / 2 - (keep.x + keep.width);
    else if (keep.x >= w / 2) half = keep.x - w / 2;
    else return new int[] { 0, w };   // across the middle: nowhere symmetrical is clear of it
    return new int[] { w / 2 - half, 2 * half };
  }

  /** The end: the result and its headings over the last position, the figures under them (risen, or at once), then the
   *  credits rolling up the strip. */
  void ending(Frames out) throws Exception {
    final BufferedImage[] back = new BufferedImage[1];
    onUi(() -> back[0] = host.endFrame());
    double u = host.u(); int w = host.width(), stripY = host.stripY();
    List<String[]> all = host.resultLines(), head = new ArrayList<>(), body = new ArrayList<>();
    { int at = -1; for (int i = 0; i < all.size(); i++) if ("H".equals(all.get(i)[0])) { at = i; break; }
      for (int i = 0; i < all.size(); i++) (at >= 0 && i > at ? body : head).add(all.get(i)); }
    BufferedImage dark = FilmCards.card(back[0], Collections.emptyList(), stripY, u, 200);
    Graphics2D hg0 = dark.createGraphics(); int headH = FilmCards.linesHeight(hg0, head, u, w), bodyH = FilmCards.linesHeight(hg0, body, u, w); hg0.dispose();
    int top = host.boardTop() + (int) (24 * u), winTop = top + headH + (int) (6 * u), winBot = stripY - (int) (16 * u);
    BufferedImage still = FilmText.copy(dark);
    { Graphics2D hg = still.createGraphics(); FilmCards.drawLines(hg, head, u, top, -1, w, false); hg.dispose(); }
    BufferedImage rolled = new BufferedImage(w, Math.max(1, bodyH + (int) (10 * u)), BufferedImage.TYPE_INT_ARGB);
    { Graphics2D rg = rolled.createGraphics(); FilmCards.drawLines(rg, body, u, 0, -1, w, false); rg.dispose(); }
    int fade = FPS * 3 / 2;
    for (int i = 0; i < fade; i++) out.put(FilmText.blend(back[0], still, (i + 1) / (double) fade), 1);
    BufferedImage res;
    if (style.scrollFigures) res = Ending.scrollFigures(out, still, rolled, bodyH, winTop, winBot, style.figuresPx * u);
    else {
      int winH = winBot - winTop, endY = bodyH <= winH ? winTop + (winH - bodyH) / 2 : winBot - bodyH;
      res = FilmText.copy(still); Graphics2D gr = res.createGraphics(); gr.setClip(0, winTop, w, winH); gr.drawImage(rolled, 0, endY, null); gr.dispose();
    }
    out.put(res, (int) Math.round(resultS * FPS));
    if (match == 1) return;   // the match's first game: on to the return game, the credits once at the film's end
    List<String[]> ml = match == 2 ? host.matchLines() : null;
    if (ml != null) {   // the match summary over the return game's last position, the credits rolling under it
      BufferedImage card = FilmText.copy(dark); Graphics2D mg0 = card.createGraphics(); FilmCards.drawLines(mg0, ml, u, top, -1, w, false); mg0.dispose();
      for (int i = 0; i < fade; i++) out.put(FilmText.blend(res, card, (i + 1) / (double) fade), 1);
      out.put(card, (int) Math.round(resultS * FPS));
      res = card;
    }
    List<String[]> credits = host.creditLines();
    Graphics2D mg = res.createGraphics(); int tall = FilmCards.linesHeight(mg, credits, u, w); mg.dispose();
    BufferedImage roll = new BufferedImage(w, Math.max(1, tall + (int) (20 * u)), BufferedImage.TYPE_INT_ARGB);
    { Graphics2D rg = roll.createGraphics(); FilmCards.drawLines(rg, credits, u, (int) (10 * u), -1, w, false); rg.dispose(); }
    Ending.rollCredits(out, res, roll, stripY, style.creditsPx * u);
  }

  /** The sound track: each sound heard at its time on the film clock; a sound with a length cut to it. */
  boolean soundTrack(double seconds, File wav) throws IOException {
    List<Object[]> heard = host.heard(); List<Object[]> all; synchronized (heard) { all = new ArrayList<>(heard); }
    Map<String, float[]> pcm = new HashMap<>(); SoundMix mix = new SoundMix(RATE, master);
    for (Object[] e : all) {
      String name = (String) e[1]; float[] c = pcm.computeIfAbsent(name, nm -> host.decode(nm, RATE)); if (c == null || c.length == 0) continue;
      if (e.length > 3 && e[3] instanceof Long) c = SoundMix.cut(c, (Long) e[3], RATE);
      mix.add(((Long) e[0] - host.t0()) / 1000.0, c, (Float) e[2]);
    }
    if (mix.isEmpty()) return false;
    mix.write(seconds, wav);
    return true;
  }

  static String tail(File f) {
    try { String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(); return s.length() > 400 ? s.substring(s.length() - 400) : s; }
    catch (IOException e) { return ""; }
  }
  static void deleteTree(Path p) throws IOException {
    if (!Files.exists(p)) return;
    try (java.util.stream.Stream<Path> s = Files.walk(p)) { for (Path x : (Iterable<Path>) s.sorted(Comparator.reverseOrder())::iterator) Files.deleteIfExists(x); }
  }
}
