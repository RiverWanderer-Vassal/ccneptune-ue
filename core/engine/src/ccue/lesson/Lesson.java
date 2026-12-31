package ccue.lesson;

import java.util.*;

/**
 * A lesson of a game's interactive tutorial, read from its own file (from CCN UE's {@code ccnue.lessons.Lesson}, the
 * furthest along, with CCA's and CCSB's additions; Mark, 31 Dec 2026: "generic stuff should be core"). No rules types
 * here: the game supplies the battlefield, the actions and the goals through {@link LessonRun}. The format:
 * <pre>
 * lesson: L03                      the id (the file's name)
 * course: rules                    the course it belongs to
 * title: Ranged combat
 * rules: Rule book, pages 7–8      the rule book's pages, never naming a printing
 * seed: 7                          the dice of the steps: the same every time
 * player: BOTTOM                   the side the player commands
 * options: OPT1 OPT2               the game's options for the lesson's battle
 * hand: BOTTOM PROBE_CENTER ...    the cards a side holds at the start (the game reads the key, "BOTTOM:L" in a
 *                                  Grand Battle; see {@link #sideLists})
 * pre: ACTION                      the other side's set-up, played before step 1 (Restart keeps it)
 * where: battlefield | module      module: no battlefield of its own; the coach stands beside the module's own windows
 * seat: CIC                        (team play) the seat the player holds; also in a step or the try
 * KEY: ...                         any other lesson-wide line is the game's own ("dragons:", "honor:", "rack:",
 *                                  "tactician:"...): kept in {@link #extra}, by key, in order
 * scenario:                        the battle, in the game's scenario format, up to a line "end"
 * step:
 *   say: text                      what the coach says (several lines join up)
 *   light: spec                    what to light on the battlefield (the game's tour specs)
 *   card: CARD                     a card face shown above the text
 *   do: PATTERN [or PATTERN] [xN|x+]   an action the player must make, as "TYPE|arg|..." with '*' for any field, "@x,y"
 *                                  for the unit that starts on that hex, "@Lx,y" for the Leader there; xN: N times; x+: as
 *                                  long as the game asks for it, none if it does not
 *   auto: ACTION [xN]              an action the lesson makes itself (the other side's attack, say)
 *   free: KIND [or KIND] [when CONDITION]   a practice step: any action of these kinds, as often as the player likes,
 *                                  each taken back with Back (Mark, 19 Dec 2026); a kind is an action type or a pattern
 *   until: CONDITION               the practice step is done while this holds (Next offered; the player may go on)
 *   solve: ACTION                  (tests only) a way through a practice step
 *   check: CONDITION               (tests only) holds once the step's actions are made
 *   point: ANCHOR [ANCHOR...]      what to light in the module's own windows (core Coach anchors)
 *   wait: SIGNAL [or SIGNAL]       something the player must do in the module, given as a Coach signal; several lines:
 *                                  each must happen, in any order
 *   open: WHAT                     the module shows WHAT as the step begins ("start", "browser"...)
 *   keep: OPTION                   a display option offered as a tick box, kept as the player's own setting
 *   done: text                     said once the step's actions are made
 *   todo: text                     what to do, in green while the step waits
 * try:
 *   from: here | start | pre       where Try it yourself starts: as the steps left it, the lesson's start, after pre:
 *   say: text
 *   goal: CONDITION                the game decides (none: just look around); core holds "none", "seen SIGNAL", "did
 *                                  PATTERN", "not C"; "and" joins, "or" offers alternatives within each part
 *   success: text
 *   hint: text                     (exercises) a hint, shown one at a time when asked for
 *   turns: N                       the try lasts N of the player's turns (default 1)
 *   solve: ACTION                  (tests only) a way to meet the goal
 * </pre>
 */
public final class Lesson {
  public String id = "", course = "", title = "", rules = "", player = "BOTTOM", scenario = "", where = "battlefield", seat = "CIC";
  public long seed = 1;
  public final List<String> options = new ArrayList<>(), pre = new ArrayList<>();
  /** The cards each side holds at the start, by the key written ("BOTTOM", "BOTTOM:L"...). */
  public final Map<String, List<String>> hands = new LinkedHashMap<>();
  /** The game's own lesson-wide lines, by key, each value as written, in order. */
  public final Map<String, List<String>> extra = new LinkedHashMap<>();
  public final List<Step> steps = new ArrayList<>();
  public Try tryIt;

  /** A lesson with no battlefield of its own: its coach stands beside the module's own windows. */
  public boolean inModule() { return "module".equals(where) || scenario.trim().isEmpty(); }
  /** The values of a game line written once ("rack: A B C"), split on spaces; null if the lesson has none. */
  public List<String> list(String key) {
    List<String> v = extra.get(key); if (v == null || v.isEmpty()) return null;
    return new ArrayList<>(Arrays.asList(v.get(v.size() - 1).trim().split("\\s+")));
  }
  /** A game line written once per side ("dragons: BOTTOM AMBUSH BRAVERY"), by its first word. */
  public Map<String, List<String>> sideLists(String key) {
    Map<String, List<String>> m = new LinkedHashMap<>();
    for (String v : extra.getOrDefault(key, Collections.emptyList())) {
      String[] w = v.trim().split("\\s+"); if (w.length == 0 || w[0].isEmpty()) continue;
      m.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length)));
    }
    return m;
  }

  /** One line of a step: an action to make ("do", with its alternatives and count; -1 "x+": while the game asks for
   *  it) or to apply ("auto"). */
  public static final class Line {
    public final boolean auto; public final List<String> alternatives; public final int count;
    Line(boolean auto, List<String> alternatives, int count) { this.auto = auto; this.alternatives = alternatives; this.count = count; }
  }
  /** A kind of action a practice step takes: its patterns, and the condition under which it is taken (empty: always). */
  public static final class Free {
    public final List<String> alternatives; public final String when;
    Free(List<String> alternatives, String when) { this.alternatives = alternatives; this.when = when; }
  }
  public static final class Step {
    public String say = "", light = "", done = "", card = "", point = "", open = "", todo = "", keep = "";
    /** Team play: the seat the player holds in this step (null: the lesson's). */
    public String seat;
    public final List<Line> lines = new ArrayList<>();
    public final List<String> checks = new ArrayList<>();
    /** Signals the step waits for, each a list of alternatives (all lines must be seen, in any order). */
    public final List<List<String>> waits = new ArrayList<>();
    /** A practice step: the kinds of action it takes, and the condition that ends it. */
    public final List<Free> free = new ArrayList<>();
    public String until = "none";
    public final List<String> solve = new ArrayList<>();
    /** The game's own step lines, by key (the last written). */
    public final Map<String, String> extra = new LinkedHashMap<>();
    public boolean isFree() { return !free.isEmpty(); }
    public boolean isRead() { return lines.isEmpty() && waits.isEmpty() && free.isEmpty(); }
  }
  public static final class Try {
    public String from = "here", say = "", goal = "none", success = "", point = "", open = "";
    public String seat;
    public int turns = 1;
    public final List<String> solve = new ArrayList<>(), hints = new ArrayList<>();
  }

  /** Where the module's own settings are, for "{settings}" in a lesson's text (core Settings: by system). */
  public static volatile java.util.function.Supplier<String> settingsWhere = ccue.setup.Settings::where;

  public static Lesson parse(String text) {
    Lesson l = new Lesson(); Step st = null; Try tr = null; StringBuilder scen = null;
    for (String raw : text.split("\\r?\\n")) {
      if (scen != null) {
        if (raw.trim().equals("end")) { l.scenario = scen.toString(); scen = null; } else scen.append(raw.trim()).append('\n');
        continue;
      }
      String s = raw.trim();
      if (s.isEmpty() || s.startsWith("#")) continue;
      if (s.equals("scenario:")) { scen = new StringBuilder(); continue; }
      if (s.equals("step:")) { st = new Step(); l.steps.add(st); tr = null; continue; }
      if (s.equals("try:")) { tr = new Try(); l.tryIt = tr; st = null; continue; }
      int k = s.indexOf(':'); if (k < 0) continue;
      String key = s.substring(0, k).trim(), v = settings(s.substring(k + 1).trim());
      if (tr != null) {
        switch (key) {
          case "from": tr.from = v; break;
          case "say": tr.say = join(tr.say, v); break;
          case "goal": tr.goal = v; break;
          case "solve": tr.solve.add(v); break;
          case "hint": tr.hints.add(v); break;
          case "turns": tr.turns = Math.max(1, Integer.parseInt(v)); break;
          case "point": tr.point = v; break;
          case "open": tr.open = v; break;
          case "seat": tr.seat = v; break;
          case "success": tr.success = join(tr.success, v); break;
          default:
        }
        continue;
      }
      if (st != null) {
        switch (key) {
          case "say": st.say = join(st.say, v); break;
          case "light": st.light = v; break;
          case "card": st.card = v; break;
          case "done": st.done = join(st.done, v); break;
          case "todo": st.todo = join(st.todo, v); break;
          case "check": st.checks.add(v); break;
          case "point": st.point = v; break;
          case "open": st.open = v; break;
          case "keep": st.keep = v; break;
          case "seat": st.seat = v; break;
          case "free": { int w = v.indexOf(" when "); st.free.add(new Free(Arrays.asList((w < 0 ? v : v.substring(0, w)).trim().split("\\s+or\\s+")), w < 0 ? "" : v.substring(w + 6).trim())); break; }
          case "until": st.until = v; break;
          case "solve": st.solve.add(v); break;
          case "wait": st.waits.add(Arrays.asList(v.split("\\s+or\\s+"))); break;
          case "do": case "auto": {
            int n = 1; String p = v;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\s+x(\\d+|\\+)$").matcher(p);
            if (m.find()) { n = m.group(1).equals("+") ? -1 : Integer.parseInt(m.group(1)); p = p.substring(0, m.start()); }
            st.lines.add(new Line(key.equals("auto"), Arrays.asList(p.trim().split("\\s+or\\s+")), n));
            break;
          }
          default: st.extra.put(key, v);
        }
        continue;
      }
      switch (key) {
        case "lesson": l.id = v; break;
        case "course": l.course = v; break;
        case "title": l.title = v; break;
        case "rules": l.rules = v; break;
        case "seed": l.seed = Long.parseLong(v); break;
        case "player": l.player = v; break;
        case "options": l.options.addAll(Arrays.asList(v.split("\\s+"))); break;
        case "hand": { String[] w = v.split("\\s+"); l.hands.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break; }
        case "pre": l.pre.add(v); break;
        case "where": l.where = v; break;
        case "seat": l.seat = v; break;
        default: l.extra.computeIfAbsent(key, x -> new ArrayList<>()).add(v);
      }
    }
    return l;
  }
  static String settings(String v) {
    if (!v.contains("{settings}")) return v;
    java.util.function.Supplier<String> w = settingsWhere;
    return v.replace("{settings}", w == null ? "Settings" : w.get());
  }
  static String join(String a, String b) { return a.isEmpty() ? b : a + (cjk(a.charAt(a.length() - 1)) || cjk(b.isEmpty() ? ' ' : b.charAt(0)) ? "" : " ") + b; }
  /** Chinese and Japanese text has no spaces between sentences (the lessons' translations, Mark, 22 Dec 2026). */
  static boolean cjk(char c) { return (c >= '\u3000' && c <= '\u30ff') || (c >= '\u4e00' && c <= '\u9fff') || (c >= '\uff00' && c <= '\uffef'); }

  /** The action types whose patterns may carry more fields than written (extra pieces joining an attack: CCN's Combined
   *  Arms artillery, Mark, 13 Nov 2026). The game sets it. */
  public static volatile Set<String> extraFieldTypes = new HashSet<>(Arrays.asList("ATTACK", "BONUS_ATTACK"));
  /** Does an action's text (fields joined by '|') match a pattern? '*' matches any one field, a field ending ":*" any
   *  field it begins ("RESPOND|TAC:SUPERB_INFANTRY_TRAINING:*"); a trailing "|**" any rest; a bare type any action of it. */
  public static boolean matches(String action, String pattern) {
    if (pattern.indexOf('|') < 0 && !pattern.equals("*")) return action.equals(pattern) || action.startsWith(pattern + "|");
    String[] a = action.split("\\|", -1), p = pattern.split("\\|", -1);
    boolean rest = p.length > 0 && p[p.length - 1].equals("**");
    boolean arms = !rest && a.length > p.length && p.length >= 2 && extraFieldTypes.contains(a[0]) && a[0].equals(p[0]);
    int n = rest ? p.length - 1 : p.length;
    if (rest || arms ? a.length < n : a.length != n) return false;
    for (int i = 0; i < n; i++) if (!p[i].equals("*") && !p[i].equals(a[i]) && !(p[i].endsWith(":*") && a[i].startsWith(p[i].substring(0, p[i].length() - 1)))) return false;
    return true;
  }
  /** Does a signal from the module fit a wait pattern (both already resolved to words)? Case, HTML, a trailing "…" or
   *  "..." and spacing are ignored; a pattern ending in '*' matches the start of the signal. */
  public static boolean signalMatches(String signal, String pattern) {
    String s = norm(signal), p = norm(pattern);
    if (p.endsWith("*")) return s.startsWith(p.substring(0, p.length() - 1).trim());
    return s.equals(p);
  }
  static String norm(String t) {
    if (t == null) return "";
    String x = t.replaceAll("<[^>]+>", "").replace('\u00a0', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    while (x.endsWith("\u2026") || x.endsWith("...")) x = x.substring(0, x.length() - (x.endsWith("...") ? 3 : 1)).trim();
    return x;
  }
}
