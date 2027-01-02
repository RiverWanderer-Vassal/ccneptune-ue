// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * The battlefield tour at the start of a film (CCA's FilmTour; Mark, 27 Nov 2026: "key features mentioned in the battle
 * notes should be highlighted just before the game starts - whilst the intro music still plays. In overview mode, the
 * tour should be succinct ... including this intro can be an option"). After the title card: one stop for each step of
 * the scenario's objectives tour ({@link Tour#OBJECTIVES}: the objectives, then each special rule, lit on the battlefield
 * in the tour's blue as at the table; ported from CCN UE's FilmTour), a box with its name and the rule beside what is lit, and the strip
 * below listing every stop with the one shown in gold and what it takes to win. An Overview shows at most five stops,
 * those that light something, three seconds each at least; the longer films every stop, four seconds at least, longer
 * for a long rule. Off with -Dtour=0 (Make video's "Battlefield tour").
 */
final class FilmTour {
  private FilmTour() {}

  /** One stop: the tour step it shows, its name and its rule. */
  static final class Stop {
    final int step; final String spec, name, rule; final boolean objectives;
    Stop(int step, String spec, String name, String rule, boolean objectives) { this.step = step; this.spec = spec; this.name = name; this.rule = rule; this.objectives = objectives; }
    /** Made by {@link #prepare}: the board with the stop lit. */
    BufferedImage shot; Area lit;
  }
  /** A long rule scrolls up in its box (Mark, 2 Dec 2026: "place the special rules boxes as now, with headings. scroll
   *  up the remaining contents"): read where it starts, then moved up at an even pace, its end held to be read. */
  static final double SCROLL_HOLD = 0.22, SCROLL_END = 0.18;
  static final int RULE_LINES = 5;
  static final int MAX_OVERVIEW = 5;
  static final double STOP_S = 4, STOP_S_OVERVIEW = 3, OBJ_CUT = 0.8, OUT_S = 1.0, CROSS_S = 0.4, WORDS_S = 3.5;

  static boolean wanted() { return !"0".equals(System.getProperty("tour")); }
  static boolean overview() { return "overview".equals(System.getProperty("level")); }

  /** The tour's stops for this film's battle (the overview step is the title card's, so it is left out). */
  static List<Stop> stops(GameFilm f) {
    Game g = f.g; List<Stop> out = new ArrayList<>();
    List<String[]> steps = Tour.steps(g, Tour.OBJECTIVES);
    for (int i = 1; i < steps.size(); i++) {
      String spec = steps.get(i)[0], text = plain(steps.get(i)[1]);
      if (text.isEmpty() || text.equals(plain(I18n.t("ui.tour.noRules")))) continue;
      boolean objectives = steps.get(i).length > 4 && "O".equals(steps.get(i)[4]);
      boolean lit = spec != null && !spec.trim().isEmpty() && !Tour.hexes(g, spec).isEmpty();
      if (overview() && !lit) continue;
      String rule = text;
      for (int k = 0; k < 2; k++) rule = rule.replaceFirst("^[^:：\\d]{0,24}\\d+[^:：\\d]{0,8}\\d*[:：]\\s*", "");
      String name = objectives ? I18n.t("ui.film.tour.objectives") : firstWords(rule);
      if (rule.startsWith(name) && rule.substring(name.length()).matches("(?s)^\\s*[:：].*")) rule = rule.substring(name.length()).replaceFirst("^\\s*[:：]\\s*", "");
      out.add(new Stop(i, spec == null ? "" : spec, name, rule.trim(), objectives));
    }
    if (overview() && out.size() > MAX_OVERVIEW) out = new ArrayList<>(out.subList(0, MAX_OVERVIEW));
    return out;
  }
  /** A tour step's text as the film writes it: no tags, no colour-key legend (the board's colours say it: Mark, P406 Halle,
   *  5 Dec 2026, "the river include a html character code": "&#9632; fordable river or stream"), entities written out. */
  static String plain(String html) {
    if (html == null) return "";
    String s = html.replaceAll("(?i)<br\\s*/?>", " ")
        .replaceAll("<span style='color:#[0-9a-fA-F]{6}'>&#9632;</span>(&nbsp;|\\s)*[^<&]*(&nbsp;|\\s)*", " ")   // a legend's coloured key and its label
        .replaceAll("<[^>]+>", "").replaceAll("&nbsp;", " ");
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("&#(\\d+);").matcher(s); StringBuffer b = new StringBuffer();
    while (m.find()) m.appendReplacement(b, java.util.regex.Matcher.quoteReplacement(new String(Character.toChars(Integer.parseInt(m.group(1))))));
    m.appendTail(b);
    return b.toString().replaceAll("&lt;", "<").replaceAll("&gt;", ">").replaceAll("&quot;", "\"").replaceAll("&amp;", "&").replaceAll("\\s+", " ").trim();
  }
  /** A stop's short name: the rule's words before its first colon, bracket or stop when short, else its first words
   *  without the small words a phrase cannot end on (never cut with "…": core "wrap, never truncate"). */
  static String firstWords(String r) {
    String s = r.trim(); int d = -1;
    for (char c : new char[] { ':', '(', '.', ';', ',' }) { int i = s.indexOf(c); if (i > 0 && (d < 0 || i < d)) d = i; }
    if (d > 0 && d < 48) return s.substring(0, d).trim();
    List<String> w = new ArrayList<>(Arrays.asList(s.split("\\s+"))); while (w.size() > 5) w.remove(w.size() - 1);
    while (w.size() > 1 && SMALL.contains(w.get(w.size() - 1).toLowerCase(Locale.ROOT))) w.remove(w.size() - 1);
    return String.join(" ", w).replaceAll("[,;:]+$", "");
  }
  static final Set<String> SMALL = new HashSet<>(Arrays.asList("a", "an", "the", "of", "on", "in", "at", "to", "by", "for", "from",
      "with", "and", "or", "may", "must", "can", "is", "are", "its", "their", "his", "only", "once", "whose", "that", "which", "who", "when", "if"));

  /** How long a stop stays up: in proportion to its rule's length (CCA, Mark 27 Nov 2026), never under the least. */
  static double stopSeconds(Stop s) {
    int words = s.rule.isEmpty() ? 0 : s.rule.split("\\s+").length;
    double t = Math.max(overview() ? STOP_S_OVERVIEW : STOP_S, 0.5 + words / WORDS_S);
    return s.objectives ? Math.max(overview() ? STOP_S_OVERVIEW : STOP_S, t * OBJ_CUT) : t;   // Mark, 2 Dec 2026: "Banner locations rule needs to be shorter (20% cut)"
  }
  static double seconds(List<Stop> stops) {
    if (stops.isEmpty()) return 0;
    double t = OUT_S; for (Stop s : stops) t += Math.round(stopSeconds(s) * ccue.film.FilmRun.FPS) / (double) ccue.film.FilmRun.FPS;
    return t;
  }

  /** The tour's pictures: {{the opening position}, each stop's card}, made before the titles so the title can go
   *  straight into the first stop (Mark, 2 Dec 2026: "less gap between main intro and special rules"). */
  static BufferedImage[][] prepare(GameFilm f, List<Stop> stops) throws Exception {
    final BufferedImage[] back = new BufferedImage[1], cards = new BufferedImage[stops.size()];
    SwingUtilities.invokeAndWait(() -> {
      f.noColumn = true;
      back[0] = f.frame(Collections.emptyList(), false, true);
      for (int k = 0; k < stops.size(); k++) {
        Stop s = stops.get(k);
        f.p.board.filmLit = Tour.hexes(f.g, s.spec);
        s.shot = f.frame(Collections.emptyList(), false, true); s.lit = new Area();
        cards[k] = card(f, s.shot, stops, k, s.lit, 0);   // the panel still empty
      }
      f.p.board.filmLit = null;
    });
    return new BufferedImage[][] { back, cards };
  }
  /** The tour's frames after the titles (which end on its first stop): each stop, and back to the opening position.
   *  Each stop's rule rises from the foot of the bottom panel until it is all shown (a long one carried on up at reading
   *  pace), is held to be read, then cleared before the next (Mark, 2 Dec 2026: "do it in a bottom panel like the
   *  interlude texts - scrolling each one up fully from the bottom, pause and then clear for the next"). */
  static void play(GameFilm f, List<Stop> stops, BufferedImage[][] pics, ccue.film.Frames out) throws Exception {
    BufferedImage[] back = pics[0], cards = pics[1];
    int outF = (int) Math.round(OUT_S * ccue.film.FilmRun.FPS), cross = (int) Math.round(CROSS_S * ccue.film.FilmRun.FPS), n = 0;
    int clear = (int) Math.round(CLEAR_S * ccue.film.FilmRun.FPS);
    BufferedImage last = cards[0];
    for (int k = 0; k < cards.length; k++) {
      Stop s = stops.get(k); int[] d = rise(f, s);
      int up = Math.max(1, (int) Math.round(RISE_S * ccue.film.FilmRun.FPS)), read = (int) Math.round(stopSeconds(s) * ccue.film.FilmRun.FPS);
      int on = d[1] > 0 ? (int) Math.round(read * 0.65) : 0, hold = Math.max((int) Math.round(1.2 * ccue.film.FilmRun.FPS), read - on);
      final int kk = k; final BufferedImage[] one = new BufferedImage[1];
      BufferedImage start = cards[k];   // the panel empty, the heading on the battlefield
      for (int i = 0; i < cross && k > 0; i++, n++) out.put(ccue.film.FilmText.blend(last, start, (i + 1) / (double) cross), 1);
      for (int i = 1; i <= up + on; i++, n++) {
        double px = i <= up ? d[0] * ease(i / (double) up) : d[0] + d[1] * ((i - up) / (double) on);
        final int r = (int) Math.round(px);
        SwingUtilities.invokeAndWait(() -> one[0] = card(f, s.shot, stops, kk, s.lit, r)); out.put(one[0], 1);
      }
      BufferedImage full = one[0]; out.put(full, hold); n += hold;
      if (k < cards.length - 1) { for (int i = 0; i < clear; i++, n++) out.put(ccue.film.FilmText.blend(full, start, (i + 1) / (double) clear), 1); last = start; }
      else last = full;
    }
    for (int i = 0; i < outF; i++, n++) out.put(ccue.film.FilmText.blend(last, back[0], (i + 1) / (double) outF), 1);
    final int frames = n;
    SwingUtilities.invokeAndWait(() -> ccue.show.Clock.advance((long) frames * ccue.film.FilmRun.STEP_MS));
  }
  static double ease(double t) { return 1 - Math.pow(1 - t, 3); }
  static final double RISE_S = 1.0, CLEAR_S = 0.5;

  static Font headFont(double u) { return new Font(Font.SERIF, Font.BOLD, (int) (38 * u)); }
  static Font panelFont(double u) { return new Font(Font.SERIF, Font.PLAIN, (int) (30 * u)); }
  static Font panelHead(double u) { return new Font(Font.SERIF, Font.BOLD, (int) (32 * u)); }
  /** The bottom panel (core ccue.film.RisingPanel), as the interludes': the stop's heading and rule rising from its foot. */
  static ccue.film.RisingPanel panel(GameFilm f) {
    return new ccue.film.RisingPanel(panelHead(f.u), panelFont(f.u), new Color(0x8a6410), new Color(0x2b2418), GamePanel.PARCH, (int) (60 * f.u), (int) (16 * f.u));
  }
  /** The panel's text: its heading line, then the rule's lines. */
  static List<String[]> panelLines(GameFilm f, Stop s, Graphics2D g) { return panel(f).lines(g, s.name, s.rule, f.w); }
  /** How far a stop's text rises: {to its whole showing (or the panel full), then on up to its end}. */
  static int[] rise(GameFilm f, Stop s) {
    BufferedImage b = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB); Graphics2D g = b.createGraphics();
    int[] r = panel(f).rise(g, panelLines(f, s, g), f.h - f.stripPx()); g.dispose(); return r;
  }

  /** One stop's picture: the board with its step lit, and its heading and text in the
   *  bottom panel risen {@code rise} pixels from the panel's foot. */
  static BufferedImage card(GameFilm f, BufferedImage shot, List<Stop> stops, int k, Area lit, int rise) {
    int w = f.w, h = f.h; double u = f.u; Stop s = stops.get(k);
    BufferedImage im = ccue.film.FilmText.copy(shot);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    // the heading is the panel's alone: no box on the battlefield (Mark, 2 Dec 2026: "this and the other objective
    // heading are redundant"); the battlefield shows only what the rule lights
    panel(f).paint(g, panelLines(f, s, g), 0, f.stripPx(), w, h - f.stripPx(), rise);
    g.dispose();
    return im;
  }
}
