// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.*;
import ccnepue.engine.Types.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * Renders {@link Msg}s in one language. Bundles are UTF-8 .properties files at /ccnepue/i18n/ccnepue_xx.properties;
 * a missing key falls back to English, then to the key itself. Reviewers' corrections can be layered on top
 * ({@link #setOverrides}) without rebuilding the module.
 *
 * <p>Template syntax: {@code {0}} inserts argument 0; {@code {0:place}} a hex as its place only (no sections);
 * {@code {1|one:# hit|other:# hits}} picks a plural form for numeric argument 1 (# = the number). Categories:
 * zero, one, two, few, many, other (CLDR names; each language uses the ones it needs).
 */
public final class Text {
  public static final List<String> LANGUAGES = Arrays.asList("en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh");
  /** Where the built-in bundles come from: the class path by default; VASSAL passes its module archive. */
  private static Function<String, InputStream> resourceLoader = name -> Text.class.getResourceAsStream("/" + name);
  public static final Text EN = new Text("en");   // after resourceLoader: static fields initialise in order
  private static final Map<String, Text> CACHE = new HashMap<>();
  private static Function<String, InputStream> overrideLoader;

  public final String lang;
  private final Properties props = new Properties(), base;

  private Text(String lang) {
    this.lang = lang;
    load(props, "ccnepue/i18n/ccnepue_" + lang + ".properties");
    if (!lang.equals("en")) load(props, "ccnepue/i18n/ccnepue_scen_" + lang + ".properties");   // scenario text (git-ignored, from art-gmt: tools/i18n/scen.py)
    if (overrideLoader != null) { try (InputStream in = overrideLoader.apply(lang)) { if (in != null) props.load(new InputStreamReader(in, StandardCharsets.UTF_8)); } catch (IOException ignored) { } }
    base = lang.equals("en") ? null : EN.props;
  }
  private static void load(Properties p, String res) {
    try (InputStream in = resourceLoader.apply(res)) { if (in != null) p.load(new InputStreamReader(in, StandardCharsets.UTF_8)); }
    catch (Exception ignored) { }
  }
  /** Use another source for the built-in bundles (e.g. the VASSAL module archive) and reload them. */
  public static synchronized void setResourceLoader(Function<String, InputStream> loader) {
    Function<String, InputStream> old = resourceLoader;
    resourceLoader = name -> { InputStream in = null; try { in = loader.apply(name); } catch (Exception ignored) { } return in != null ? in : old.apply(name); };
    EN.props.clear(); load(EN.props, "ccnepue/i18n/ccnepue_en.properties");
    CACHE.clear();
  }

  /** The bundle for a language code ("fr", "de", "zh"…); unknown languages get English. */
  public static synchronized Text of(String lang) {
    String l = lang == null ? "en" : lang.toLowerCase(Locale.ROOT);
    if (l.contains("_")) l = l.substring(0, l.indexOf('_'));
    if (l.contains("-")) l = l.substring(0, l.indexOf('-'));
    if (!LANGUAGES.contains(l)) l = "en";
    if (l.equals("en") && overrideLoader == null) return EN;
    return CACHE.computeIfAbsent(l, Text::new);
  }
  /** Reviewer files (e.g. ccnepue_fr.properties in the user's folder) layered over the built-in text. */
  public static synchronized void setOverrides(Function<String, InputStream> loader) { overrideLoader = loader; CACHE.clear(); }

  public boolean has(String key) { return props.containsKey(key) || (base != null && base.containsKey(key)); }
  /** Raw template for a key (English fallback, then the key itself). */
  public String raw(String key) {
    String v = props.getProperty(key);
    if (v == null && base != null) v = base.getProperty(key);
    return v != null ? v : key;
  }
  public String rawOr(String key, String fallback) { String v = props.getProperty(key); if (v == null && base != null) v = base.getProperty(key); return v != null ? v : fallback; }
  /** Translate a key with arguments (no game context). */
  public String t(String key, Object... args) { return render(null, new Msg(key, args)); }

  // ------------------------------------------------------------------ rendering

  public String render(Game g, Msg m) {
    if (m == null) return "";
    return format(g, raw(m.key), m.args);
  }

  String format(Game g, String tpl, Object[] args) {
    StringBuilder out = new StringBuilder();
    int i = 0;
    while (i < tpl.length()) {
      char ch = tpl.charAt(i);
      if (ch != '{') { out.append(ch); i++; continue; }
      int end = matching(tpl, i);
      if (end < 0) { out.append(tpl.substring(i)); break; }
      String spec = tpl.substring(i + 1, end);
      out.append(field(g, spec, args));
      i = end + 1;
    }
    return out.toString();
  }
  private static int matching(String s, int open) {
    int depth = 0;
    for (int i = open; i < s.length(); i++) { if (s.charAt(i) == '{') depth++; else if (s.charAt(i) == '}' && --depth == 0) return i; }
    return -1;
  }
  private String field(Game g, String spec, Object[] args) {
    int bar = spec.indexOf('|'), colon = spec.indexOf(':');
    String idx = bar >= 0 ? spec.substring(0, bar) : colon >= 0 ? spec.substring(0, colon) : spec;
    int n;
    try { n = Integer.parseInt(idx.trim()); } catch (NumberFormatException e) { return "{" + spec + "}"; }
    Object a = n < args.length ? args[n] : null;
    if (bar >= 0) {   // plural choice
      long v = a instanceof Number ? ((Number) a).longValue() : 0;
      String cat = plural(v);
      String chosen = null, other = null;
      for (String opt : splitTop(spec.substring(bar + 1))) {
        int c = opt.indexOf(':'); if (c < 0) continue;
        String k = opt.substring(0, c).trim(), val = opt.substring(c + 1);
        if (k.equals(cat)) chosen = val;
        if (k.equals("other")) other = val;
      }
      String s = chosen != null ? chosen : other != null ? other : "";
      return format(g, s.replace("#", String.valueOf(v)), args);
    }
    String mod = colon >= 0 ? spec.substring(colon + 1).trim() : "";
    return arg(g, a, mod);
  }
  private static List<String> splitTop(String s) {
    List<String> l = new ArrayList<>(); int depth = 0, start = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '{') depth++; else if (c == '}') depth--;
      else if (c == '|' && depth == 0) { l.add(s.substring(start, i)); start = i + 1; }
    }
    l.add(s.substring(start)); return l;
  }

  /** CLDR plural category for an integer in this language. */
  public String plural(long n) {
    switch (lang) {
      case "ja": case "ko": case "zh": return "other";
      case "fr": return n == 0 || n == 1 ? "one" : "other";
      case "pl": {
        if (n == 1) return "one";
        long m10 = n % 10, m100 = n % 100;
        if (m10 >= 2 && m10 <= 4 && !(m100 >= 12 && m100 <= 14)) return "few";
        return "many";
      }
      default: return n == 1 ? "one" : "other";
    }
  }

  // ------------------------------------------------------------------ argument rendering

  String arg(Game g, Object a, String mod) {
    if (a == null) return "";
    if (a instanceof Msg) return render(g, (Msg) a);
    if (a instanceof Msg.K) {
      String k = ((Msg.K) a).key;
      if (k.startsWith("@scen.")) return scenarioPart(g == null ? null : g.scenario, k.substring(6));
      return raw(k);
    }
    if (a instanceof Msg.P) return g == null ? "#" + ((Msg.P) a).id : piece(g, g.piece(((Msg.P) a).id));
    if (a instanceof Piece) return g == null ? a.toString() : piece(g, (Piece) a);
    if (a instanceof Hex) return g == null ? a.toString() : "place".equals(mod) ? place(g, (Hex) a) : describe(g, (Hex) a);
    if (a instanceof Card) return card((Card) a);
    if (a instanceof Side) return g == null ? a.toString() : side(g, (Side) a);
    if (a instanceof Flank) return raw("flank." + ((Flank) a).name());
    if (a instanceof Terrain) return raw("terrain." + ((Terrain) a).name());
    if (a instanceof Face) return raw("face." + ((Face) a).name());
    if (a instanceof Msg.Dice) { List<Object> l = new ArrayList<>(((Msg.Dice) a).faces); return list(g, l); }
    if (a instanceof Msg.Join) return list(g, ((Msg.Join) a).parts);
    return String.valueOf(a);
  }
  String list(Game g, List<?> parts) {
    String sep = raw("list.sep"); if (sep.equals("list.sep")) sep = ", ";
    StringBuilder sb = new StringBuilder();
    for (Object o : parts) { if (sb.length() > 0) sb.append(sep); sb.append(arg(g, o, "")); }
    return sb.toString();
  }

  /** "Carthaginian Heavy Infantry unit", or a leader's name ("Roman Leader" for an unnamed one). */
  public String piece(Game g, Piece p) {
    String army = g == null ? "" : side(g, p.side);
    if (p.isLeader()) return p.name == null || p.name.isEmpty() ? format(g, raw("leader.generic"), new Object[] { army }) : p.name;
    String n = format(g, raw("unit.named"), new Object[] { army, raw("kind." + p.kind.name()) });
    return p.special != null ? format(g, raw("unit.special"), new Object[] { p.special, n }) : n;
  }
  public String kind(Kind k) { return raw("kind." + k.name()); }
  public String card(Card c) { return raw(c.isHidden() ? "card.hidden" : "card." + c.name()); }
  public String cardText(Card c) { return rawOr("cardtext." + c.name(), ""); }
  public String side(Game g, Side s) {
    String raw = g.scenario.sideName.get(s);
    return raw == null ? "" : rawOr("army." + raw, raw);
  }

  /** A side as a sentence names it after "the" (plural: "the Athenians"); the side's name where none is given. */
  public String armies(Game g, Side s) {
    String raw = g.scenario.sideName.get(s);
    return raw == null ? "" : rawOr("armies." + raw, side(g, s));
  }

  /** The place only: a terrain phrase ("a hill", "open ground") or a named place. */
  public String place(Game g, Hex h) {
    String lbl = g.board.label(h);
    if (lbl != null && !lbl.isEmpty()) return scenarioText(g, "label." + h, lbl);
    return raw("place." + g.board.terrain(h).name());
  }
  /** Place plus sections, from the bottom player's view; boundary hexes name both sections. */
  public String describe(Game g, Hex h) {
    StringBuilder s = new StringBuilder();
    for (Flank f : g.board.flanks(h, Side.BOTTOM)) { if (s.length() > 0) s.append("/"); s.append(arg(g, f, "")); }
    return format(g, raw("where.sections"), new Object[] { place(g, h), side(g, Side.BOTTOM), s.toString() });
  }

  /** name, rule.N, tour.N (1-based) from the scenario, translated when the bundle has scen.<code>.<part>. */
  public String scenarioPart(Scenario sc, String part) {
    if (sc == null) return "";
    String fb = "";
    if (part.equals("name")) fb = sc.name;
    else if (part.startsWith("rule.")) { int n = Integer.parseInt(part.substring(5)); fb = n <= sc.specialRules.size() ? sc.specialRules.get(n - 1) : ""; }
    else if (part.equals("date")) fb = sc.date;
    return scenarioText(sc, part, fb);
  }

  /** Scenario text (name, rules, tour, labels) in this language: scen.<code>.<part>, else the scenario's own English. */
  public String scenarioText(Game g, String part, String fallback) { return scenarioText(g == null ? null : g.scenario, part, fallback); }
  public String scenarioText(Scenario sc, String part, String fallback) {
    if (sc == null || sc.code.isEmpty()) return fallback;
    return rawOr("scen." + sc.code + "." + part, fallback);
  }
}
