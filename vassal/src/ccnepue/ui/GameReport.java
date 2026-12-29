// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.film.Story;
import ccue.results.GameLog;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * A game's report (Mark, 24 Nov 2026: "the Report is on by default and set Overview by default with options for Extended,
 * Full and option to tick Video in (default no) with default to match report but option to switch between the options").
 * Run in a JVM of its own, as GameFilm is, from the module's Report button or File menu:
 * <ul>
 *   <li>Overview: the tournament short form ("a game report (two for a match) each with the C&amp;C standard heading, short
 *       report, end state picture and a vlog attached file"); with the return game, both games and the match total.</li>
 *   <li>Extended: the story told at its key moments, each with a still taken during the game at that moment, placed in the
 *       text where it happens ("still during the game, interleaved with text").</li>
 *   <li>Full: the whole game turn by turn, with a still for every attack that scored.</li>
 *   <li>Video (ticked): GameFilm at the level chosen for it (Overview: the banners and the finish; Extended: Highlights;
 *       Full: every action).</li>
 * </ul>
 * Everything goes into one folder of its own for the report set: Report.html, Report.txt, Report.mp4 (listed as Web page, Text, Video), the pictures
 * and the logs (Mark, 25 Nov 2026: "Report (html) Report (txt) Report (mp4) no need for zip but a folder per report set").
 *   java -Dccnepue.vmod=<vmod> -Dreport=overview|extended|full -Dvideo=none|overview|extended|full [-Dvlog=<log>]
 *        [-Dreturn=<log>] [-Dplayers=TOP=..|BOTTOM=..] ccnepue.ui.GameReport <game file> <report folder>
 * Prints PROGRESS d n, then FOLDER, REPORT, PAGE, ZIP (and VIDEO) lines, or ERROR.
 * Possibly core (cc-ue-core docs/seeding.md): the levels, the folder and the page know no CCA rules; the story,
 * the stills and the film are the game's.
 */
public final class GameReport {
  /** The report set's files, by what they are (Mark, 25 Nov 2026). */
  static final String HTML = "Report.html", TXT = "Report.txt", VIDEO = "Report";   // Report.mp4 (Mark, 25 Nov 2026: the types
  // in brackets are for the report's summary only, never in the file names)
  public static void main(String[] a) {
    StoryReader.plain = true;   // a report for players: no lessons or tips
    if (System.getProperty("played") == null && a.length > 0) { long t = GameFilm.playedAt(new java.io.File(a[0])); if (t > 0) System.setProperty("played", Long.toString(t)); }   // when it was played, for the title card
    try { run(a); }
    catch (Throwable t) {
      Throwable c = t; while ((c instanceof java.lang.reflect.InvocationTargetException || c.getClass() == RuntimeException.class) && c.getCause() != null) c = c.getCause();
      System.out.println("ERROR " + c); t.printStackTrace(System.out); System.exit(1);
    }
  }

  /** One game of the report: its scenario, its steps as played, its log file and who played it. */
  static final class One {
    Scenario sc; List<String> hist; File log, file; Game end; StoryReader story; Map<ccue.engine.Side, String> who;
  }
  static One load(File f, File log, String players) throws IOException {
    GameLog gl = GameFilm.read(f.toPath());
    if (gl == null) throw new IOException("no CCA UE game in " + f);
    String text = Scenarios.text(gl.scenarioRef);
    if (text == null) throw new IOException("unknown scenario " + gl.scenarioRef);
    One o = new One(); o.file = f;
    o.hist = GameFilm.asPlayed(gl.history, Scenario.parse(text), null); o.sc = Scenario.parse(text); o.log = log;
    o.end = new Game(o.sc, new Random(0)); for (String h : o.hist) o.end.applyRecorded(Action.decode(h));
    String was = System.getProperty("players");
    if (players == null) System.clearProperty("players"); else System.setProperty("players", players);
    o.who = GameFilm.players(o.end);
    if (was == null) System.clearProperty("players"); else System.setProperty("players", was);
    o.story = new StoryReader(o.sc, o.hist);
    return o;
  }

  static void run(String[] a) throws Exception {
    Sounds.muted = true;
    if (System.getProperty("ccnepue.vmod") != null) GameFilm.useModule(new File(System.getProperty("ccnepue.vmod")));
    else Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    String level = System.getProperty("report", "overview"), video = System.getProperty("video", "none");
    File gameFile = new File(a[0]), dir = new File(a[1]); dir.mkdirs();
    File log1 = System.getProperty("vlog") != null ? new File(System.getProperty("vlog")) : gameFile;
    List<One> games = new ArrayList<>();
    games.add(load(gameFile, log1, System.getProperty("players")));
    File retFile = System.getProperty("return") != null ? new File(System.getProperty("return")) : null, retLog = retFile;
    if (retFile != null) games.add(load(retFile, retLog, null));   // the return game
    One g1 = games.get(0);

    // the short form: heading, short report and end picture for each game, the match total, the logs
    StringBuilder txt = new StringBuilder(), page = new StringBuilder();
    page.append("<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>")
        .append(esc(title(g1))).append("</title><style>").append(CSS).append("</style></head><body><main>");
    for (int i = 0; i < games.size(); i++) {
      One o = games.get(i);
      String rep = report(o);
      if (i > 0) { txt.append("\n\n"); page.append("<hr>"); }
      txt.append(rep);
      String pic = games.size() > 1 ? "end-" + (i + 1) + ".jpg" : "end.jpg";
      GameFilm.endPicture(o.sc, o.hist, new File(dir, pic));
      page.append(reportHtml(rep, pic));
      copyLog(o.log, dir);
    }
    if (games.size() > 1) { String m = matchLine(games); if (m != null) { txt.append("\n").append(m).append('\n'); page.append("<p class='match'>").append(esc(m)).append("</p>"); } }
    StringBuilder logs = new StringBuilder(); for (One o : games) logs.append(logs.length() == 0 ? "" : ", ").append(o.log.getName());

    // the story, with the stills taken during the game
    if (!"overview".equals(level)) {
      Set<Integer> want = "full".equals(level) ? scoring(g1.story.story) : moments(g1.story.story, 12);
      List<Object[]> stills = stills(g1, want, dir);
      page.append("<h2>").append(esc(I18n.t("ui.report.story"))).append("</h2>");
      if ("full".equals(level)) fullStory(g1, stills, page); else extendedStory(g1, stills, page);
      page.append("<h2>").append(esc(I18n.t("ui.film.figures"))).append("</h2><ul class='figures'>");
      for (String h : GameFilm.figures(g1.end)) page.append("<li>").append(esc(h)).append("</li>");
      page.append("</ul>");
    }
    page.append("<p class='logs'>").append(esc(I18n.t("ui.report.logs", logs.toString()))).append("</p>");
    page.append("<p class='credit'>").append(esc(I18n.t("ui.film.softwareUe"))).append("</p></main></body></html>");
    File t = new File(dir, TXT), h = new File(dir, HTML);
    // the video first, at its own level: it writes a text report of its own beside it (Report.txt), which this one replaces
    String vid = null;
    if (!"none".equals(video)) vid = games.size() > 1 ? matchFilm(gameFile, retFile, dir, games, video) : film(gameFile, dir, g1, video, VIDEO, null);
    Files.write(t.toPath(), txt.toString().getBytes(StandardCharsets.UTF_8));
    Files.write(h.toPath(), page.toString().getBytes(StandardCharsets.UTF_8));

    System.out.println("FOLDER " + dir.getAbsolutePath());
    System.out.println("REPORT " + t.getAbsolutePath());
    System.out.println("PAGE " + h.getAbsolutePath());
    if (vid != null) System.out.println("VIDEO " + vid);
    System.exit(0);
  }

  /** A line of the commentary as a paragraph: a log slip in red (Mark, 29 Nov 2026, core). */
  static String para(String l) { return (l.startsWith(GameFilm.SLIP) ? "<p class='slip'>" : "<p>") + esc(GameFilm.unmarked(l)) + "</p>"; }
  static String title(One o) { return o.sc.name.isEmpty() ? o.sc.code : o.sc.name + (o.sc.date.isEmpty() ? "" : " (" + o.sc.date + ")"); }
  static String report(One o) {
    return o.story.report(o.sc.name.isEmpty() ? o.sc.code : o.sc.name, o.sc.date, o.who.get(ccue.engine.Side.TOP), o.who.get(ccue.engine.Side.BOTTOM));
  }
  /** The C&C.net short form as a page: the heading, the players' lines, the paragraphs, the end picture. */
  static String reportHtml(String rep, String pic) {
    String[] blocks = rep.trim().split("\n\n");
    StringBuilder b = new StringBuilder();
    b.append("<h1>").append(esc(blocks[0].trim())).append("</h1>");
    if (blocks.length > 1) { b.append("<p class='players'>"); for (String l : blocks[1].split("\n")) b.append(esc(l)).append("<br>"); b.append("</p>"); }
    for (int i = 2; i < blocks.length; i++) b.append("<p>").append(esc(blocks[i].trim())).append("</p>");
    b.append("<figure><img src='").append(pic).append("' alt=''><figcaption>").append(esc(I18n.t("ui.report.endPicture"))).append("</figcaption></figure>");
    return b.toString();
  }
  /** Both games of a match: each player's banners added up, when both games name both players. */
  static String matchLine(List<One> games) {
    Map<String, Integer> tot = new LinkedHashMap<>();
    for (One o : games) for (ccue.engine.Side s : ccue.engine.Side.values()) {
      String n = o.who.get(s); if (n == null || n.isEmpty()) return null;
      tot.merge(n, o.end.banners(s), Integer::sum);
    }
    if (tot.size() != 2) return null;
    List<Map.Entry<String, Integer>> l = new ArrayList<>(tot.entrySet()); l.sort((x, y) -> y.getValue() - x.getValue());
    return I18n.t("ui.report.match", l.get(0).getKey(), l.get(0).getValue(), l.get(1).getKey(), l.get(1).getValue());
  }
  static void copyLog(File log, File dir) throws IOException {
    if (log == null || !log.isFile() || !log.getName().matches("(?i).*\\.(vlog|vsav)$")) return;
    Files.copy(log.toPath(), new File(dir, log.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
  }

  // ---------------------------------------------------------------- the stills

  /** Extended: the game's best moments (as the highlights film weighs them), at most {@code n}. */
  static Set<Integer> moments(Story st, int n) {
    Map<Integer, Integer> w = new TreeMap<>();
    for (Story.Event e : st.events) { int k = st.weight(e.step); if (k > 0) w.put(e.step, k); }
    List<Integer> l = new ArrayList<>(w.keySet()); l.sort((x, y) -> w.get(y) - w.get(x) != 0 ? w.get(y) - w.get(x) : x - y);
    return new TreeSet<>(l.subList(0, Math.min(n, l.size())));
  }
  /** Full: every attack that scored. */
  static Set<Integer> scoring(Story st) {
    Set<Integer> out = new TreeSet<>();
    for (Story.Event e : st.events) if (e.kind == Story.Kind.HITS && e.n > 0) out.add(e.step);
    return out;
  }
  /** The stills: the battlefield just after each moment, as the game drew it ({step, file, commentary lines, turn}). */
  static List<Object[]> stills(One o, Set<Integer> want, File dir) throws Exception {
    List<Object[]> out = new ArrayList<>();
    Map<Integer, Integer> turnAt = new TreeMap<>();
    for (Story.Event e : o.story.story.events) if (e.kind == Story.Kind.TURN) turnAt.put(e.step, e.turn);
    // the film's own frames, as CCA UE's reports; the battlefield picture where no film can be made (no ffmpeg)
    Map<Integer, String> shot = new HashMap<>(GameFilm.filmStills(o.file, o.hist, o.sc, want, new File(dir, "stills")));
    for (int k : want) {
      String name = String.format(Locale.ROOT, "step-%04d.jpg", k);
      if (!shot.containsKey(k)) GameFilm.still(o.sc, o.hist, k + 1, new File(new File(dir, "stills"), name));
      int turn = 0; for (Map.Entry<Integer, Integer> e : turnAt.entrySet()) if (e.getKey() <= k) turn = e.getValue();
      List<String> lines = o.story.lines.getOrDefault(k, Collections.emptyList());
      out.add(new Object[] { k, name, lines, turn });
    }
    out.sort(Comparator.comparingInt(x -> (Integer) x[0]));
    return out;
  }
  /** Extended: for each moment, how the battle came to it, then its commentary and its still. */
  static void extendedStory(One o, List<Object[]> stills, StringBuilder page) {
    int prev = -1; Object lastTurn = null;
    Map<String, Integer> score = new HashMap<>();
    String top = StoryReader.sideName(o.end, ccue.engine.Side.TOP), bottom = StoryReader.sideName(o.end, ccue.engine.Side.BOTTOM);
    for (Object[] s : stills) {
      int k = (Integer) s[0];
      // the banners won between two moments, in a line of their own (none: nothing is said)
      int won = 0;
      for (Story.Event e : o.story.story.events)
        if (e.kind == Story.Kind.BANNER && e.step > prev && e.step < k) { won++; score.put(e.side, e.n); }
      if (won > 0 && prev >= 0) page.append("<p class='bridge'>").append(esc(I18n.t("ui.report.between", won,
          top + " " + score.getOrDefault("TOP", 0) + ", " + bottom + " " + score.getOrDefault("BOTTOM", 0)))).append("</p>");
      for (Story.Event e : o.story.story.events) if (e.kind == Story.Kind.BANNER && e.step >= k && e.step <= k + 1) score.put(e.side, e.n);
      if (!s[3].equals(lastTurn)) page.append("<h3>").append(esc(I18n.cap(I18n.t("ui.report.turn", s[3] instanceof Integer ? o.story.turn((Integer) s[3]) : s[3])))).append("</h3>");
      lastTurn = s[3];
      @SuppressWarnings("unchecked") List<String> lines = (List<String>) s[2];
      for (String l : lines) page.append(para(l));
      page.append("<figure><img src='stills/").append(s[1]).append("' alt=''></figure>");
      prev = k + 1;
    }
  }
  /** Full: every turn's commentary in order, each scoring attack's still where it happens. */
  static void fullStory(One o, List<Object[]> stills, StringBuilder page) {
    Map<Integer, String> pic = new HashMap<>(); for (Object[] s : stills) pic.put((Integer) s[0], (String) s[1]);
    Map<Integer, Integer> turnAt = new HashMap<>();
    for (Story.Event e : o.story.story.events) if (e.kind == Story.Kind.TURN) turnAt.put(e.step, e.turn);
    for (int k = 0; k < o.hist.size(); k++) {
      Integer t = turnAt.get(k); if (t != null) page.append("<h3>").append(esc(I18n.cap(I18n.t("ui.report.turn", o.story.turn(t))))).append("</h3>");
      List<String> l = o.story.lines.get(k);
      if (l != null) for (String x : l) page.append(para(x));
      String p = pic.get(k); if (p != null) page.append("<figure><img src='stills/").append(p).append("' alt=''></figure>");
    }
  }

  // ---------------------------------------------------------------- the video

  /** GameFilm in a JVM of its own at the video's level, into the report's folder; its progress passed on. */
  /** A match's film, one film of both games (core film standard "A match is one film"; Mark, 4 Dec 2026: "MAKE IT one
   *  video though! not two spliced together - so heading Game 1 / Game 2 / end credits just once - at the end! battle
   *  summaries for each but then finally a match summary"): the first game filmed with the titles, its "Game 1" heading,
   *  its battle and summary (-Dmatch=1); the return game with its "Game 2" heading, its battle and summary, the match
   *  summary and the credits (-Dmatch=2, the first game's result in -Dmatch.first); joined into the one Report.mp4. */
  static String matchFilm(File game1, File game2, File dir, List<One> games, String level) throws Exception {
    Map<String, String> first = new HashMap<>(), second = new HashMap<>();
    first.put("match", "1"); second.put("match", "2");
    One o1 = games.get(0); StringBuilder r1 = new StringBuilder();
    for (ccue.engine.Side s : new ccue.engine.Side[] { ccue.engine.Side.TOP, ccue.engine.Side.BOTTOM })
      r1.append(r1.length() == 0 ? "" : "\t").append(I18n.side(o1.end, s)).append('\t').append(o1.who.getOrDefault(s, I18n.side(o1.end, s)).replace('\t', ' ')).append('\t').append(o1.end.banners(s));
    second.put("match.first", r1.toString());
    second.put("players", null);   // the players named for the first game are not the return game's
    long t = GameFilm.playedAt(games.get(1).log); if (t <= 0) t = GameFilm.playedAt(game2);
    second.put("played", t > 0 ? Long.toString(t) : null);
    String a = film(game1, dir, games.get(0), level, VIDEO + "-game1", first);
    String b = film(game2, dir, games.get(1), level, VIDEO + "-game2", second);
    if (a == null || b == null) return a != null ? a : b;
    File out = new File(dir, VIDEO + ".mp4"), list = new File(dir, "match-films.txt");
    Files.write(list.toPath(), ("file '" + new File(a).getAbsolutePath().replace("'", "'\\''") + "'\nfile '" + new File(b).getAbsolutePath().replace("'", "'\\''") + "'\n").getBytes(StandardCharsets.UTF_8));
    Process p = new ProcessBuilder(GameFilm.ffmpegPath(), "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", list.getPath(), "-map", "0", "-c", "copy", "-movflags", "+faststart", out.getPath())
        .redirectErrorStream(true).start();
    String err = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    int code = p.waitFor();
    list.delete();
    if (code != 0 || !out.isFile()) { System.out.println("NOTE video: the two games could not be joined (" + err + "); they are in " + new File(a).getName() + " and " + new File(b).getName()); return a; }
    for (String f : new String[] { a, b }) { new File(f).delete(); new File(f.replaceAll("\\.mp4$", ".txt")).delete(); }
    return out.getAbsolutePath();
  }
  /** One game's film, into {@code name}.mp4 in {@code dir}; {@code over}: properties of this run's own (null: not passed). */
  static String film(File gameFile, File dir, One o, String level, String name, Map<String, String> over) throws Exception {
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(), "-Xmx2500m", "-Djava.awt.headless=true"));
    for (String k : new String[] { "ccnepue.vmod", "ccnepue.art", "ccnepue.ffmpeg", "played", "players", "music", "endsound", "tour", "closeup", "film.debug", "match", "match.first" }) {
      String v = over != null && over.containsKey(k) ? over.get(k) : System.getProperty(k);
      if (v != null) cmd.add("-D" + k + "=" + v);
    }
    if ("overview".equals(level)) {   // the opening, the banners won and the finish; only long quiet stretches left out (Mark, 25 Nov 2026)
      List<int[]> segs = o.story.story.filmStretches(3, 1, 12, false);
      cmd.add("-Dsegments=" + GameFilm.spec(segs)); cmd.add("-Dmode=full");
    } else if ("extended".equals(level)) cmd.add("-Dsegments=" + GameFilm.spec(o.story.story.highlights(12, 2, 2)));
    cmd.add("-Dlevel=" + level);   // the battlefield tour: short for an Overview
    cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path"), "ccnepue.ui.GameFilm", gameFile.getPath(), new File(dir, name).getPath()));
    Process p = new ProcessBuilder(GameFilm.niced(cmd)).redirectErrorStream(true).start();
    String video = null;
    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
      String l;
      while ((l = r.readLine()) != null) {
        if (l.startsWith("PROGRESS ") || l.startsWith("TURN ") || l.startsWith("STAGE ")) System.out.println("V" + l);   // the film's steps, turns and stages (core FilmProgress reads them)
        else if (l.startsWith("SEGUE-CHECK") || l.startsWith("SEGUE-TO-CARD") || l.startsWith("GAP ")) System.out.println(l);
        else if (l.startsWith("VIDEO ")) video = l.substring(6).replaceAll(" \\d+ s$", "");
        else if (l.startsWith("ERROR ")) System.out.println("NOTE video: " + l.substring(6));
      }
    }
    p.waitFor();
    return video;
  }

  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;"); }
  static final String CSS = "body{margin:0;background:#f4efe3;color:#2a2418;font:17px/1.55 Georgia,'Times New Roman',serif}"
      + "main{max-width:980px;margin:0 auto;padding:28px 18px 60px}h1{font-size:30px;margin:0 0 10px}h2{margin:38px 0 12px;font-size:23px;border-bottom:1px solid #c9bc9c}"
      + "h3{margin:26px 0 6px;font-size:18px;color:#6b5a33}.players{font-weight:bold}.bridge{font-style:italic;color:#5a5040}.slip{color:#c0141a;font-weight:bold}"
      + "figure{margin:14px 0 22px}img{width:100%;height:auto;border:1px solid #b9aa86;border-radius:4px}figcaption{font-size:14px;color:#6b5a33}"
      + ".match{font-weight:bold;font-size:19px}.figures{padding-left:20px}.logs,.credit{font-size:14px;color:#6b5a33}hr{border:0;border-top:2px solid #c9bc9c;margin:36px 0}";
}
