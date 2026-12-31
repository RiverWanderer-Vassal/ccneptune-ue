package ccue.lesson;

import java.util.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Where a game's lessons come from, and in which language (from CCN UE's {@code LessonGame.library/localized/lineKey}):
 * {@code <base>index.txt} lists the lesson ids in order, {@code <base><id>.txt} is each lesson, and
 * {@code <base><id>_<lang>.txt} its translation (Mark, 22 Dec 2026: "given that we are headlining multi-language support,
 * lessons in the selected language are pretty important"). A translation holds lines {@code <key>: <text>}, the key
 * being {@link #lineKey} of the English text it translates (core's {@code tools/i18n/lessons.py} makes the same), and
 * replaces only the lines the player reads (title, rules, say, done, todo, hint, success): steps, actions, what a step
 * lights or waits for always stay the English file's, so a translation can never change what a step asks for. An
 * English line with no key stays English; a lesson with no translation is the English one.
 * <p>
 * Texts may also come from elsewhere first ({@link #override}: CCN's 12 Days lessons from the server, Mark, 21 Dec 2026:
 * "put wording and step fixes on the server"); a text that does not read as the lesson it should be falls back to the
 * module's own.
 */
public final class LessonText {
  /** The resource folder, with its trailing '/' ("ccsbue/lessons/"). */
  public final String base;
  /** The module's own resources by name (null when missing). */
  final Function<String, String> resource;
  /** Texts that replace the module's (null: the module's): set by the game, e.g. from a server. */
  public volatile Function<String, String> override;
  /** The language the lessons are shown in ("de", "ja"…; "en" or empty: English): set with the UI's. */
  public volatile String language = "en";
  /** Applied to each lesson's text before it is read (CCN: "Preferences" becomes the system's word for settings). */
  public volatile UnaryOperator<String> words = UnaryOperator.identity();

  public LessonText(String base, Function<String, String> resource) {
    this.base = base.endsWith("/") ? base : base + "/"; this.resource = resource;
  }

  String text(String name) {
    Function<String, String> o = override;
    String t = null; try { t = o == null ? null : o.apply(name); } catch (RuntimeException e) { t = null; }
    return t != null ? t : resource.apply(name);
  }
  /** The lesson ids in order (index.txt; '#' lines and blanks skipped). */
  public List<String> ids() {
    List<String> l = new ArrayList<>(); String idx = text(base + "index.txt");
    for (String id : idx == null ? new String[0] : idx.split("\\s+")) if (!id.isEmpty() && !id.startsWith("#")) l.add(id);
    return l;
  }
  /** Every lesson, in order, in the language set; none if the files are missing. */
  public List<Lesson> library() {
    List<Lesson> l = new ArrayList<>();
    for (String id : ids()) { Lesson x = lesson(id); if (x != null) l.add(x); }
    return l;
  }
  /** One lesson in the language set, or null. */
  public Lesson lesson(String id) {
    Lesson x = read(id, text(base + id + ".txt"));
    if (x == null || !id.equals(x.id)) x = read(id, resource.apply(base + id + ".txt"));   // an override that is not this lesson: the module's own
    return x;
  }
  Lesson read(String id, String english) {
    if (english == null) return null;
    try { return Lesson.parse(words.apply(localized(id, english))); } catch (RuntimeException e) { return null; }
  }

  /** The lines a translation replaces. */
  static final java.util.regex.Pattern READ = java.util.regex.Pattern.compile("^(\\s*(?:title|rules|say|done|todo|hint|success):\\s*)(.*?)\\s*$");
  /** A lesson's English text in the language set: each line the player reads that its translation has a key for. */
  public String localized(String id, String english) {
    String lang = language;
    if (english == null || lang == null || lang.isEmpty() || lang.startsWith("en")) return english;
    String tr = text(base + id + "_" + lang.toLowerCase(Locale.ROOT) + ".txt");
    return tr == null ? english : overlay(english, tr);
  }
  /** The English text with a translation's lines laid over it. */
  public static String overlay(String english, String translation) {
    Map<String, String> by = new HashMap<>();
    for (String raw : translation.split("\\r?\\n")) {
      String s = raw.trim(); if (s.isEmpty() || s.startsWith("#")) continue;
      int k = s.indexOf(':'); if (k != 8) continue;
      String v = s.substring(k + 1).trim(); if (!v.isEmpty()) by.put(s.substring(0, k).toLowerCase(Locale.ROOT), v);
    }
    if (by.isEmpty()) return english;
    StringBuilder out = new StringBuilder(); boolean scen = false;
    for (String raw : english.split("\\r?\\n", -1)) {
      String s = raw.trim();
      if (scen) { if (s.equals("end")) scen = false; out.append(raw).append('\n'); continue; }
      if (s.equals("scenario:")) { scen = true; out.append(raw).append('\n'); continue; }
      java.util.regex.Matcher m = READ.matcher(raw);
      String t = m.matches() ? by.get(lineKey(m.group(2))) : null;
      out.append(t == null ? raw : m.group(1) + t).append('\n');
    }
    return out.toString();
  }
  /** The key of an English line's text: the first 8 hex digits of its SHA-1. */
  public static String lineKey(String english) {
    try {
      byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(english.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 4; i++) b.append(String.format("%02x", h[i] & 0xff));
      return b.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
}
