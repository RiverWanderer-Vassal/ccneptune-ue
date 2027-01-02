// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Scenario;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * The built-in scenarios: ccnepue/scenarios/catalogue.tsv lists them; each has &lt;code&gt;.txt (the set-up) and
 * &lt;code&gt;.notes.txt (the historical background from the scenario page on commandsandcolors.net; tools/scen/ccanet_history.py). Read from the class path, or from the module archive (VASSAL).
 */
public final class Scenarios {
  private Scenarios() {}
  private static Function<String, InputStream> loader = n -> Scenarios.class.getResourceAsStream("/" + n);
  private static Map<String, String> texts;
  private static final Map<String, String> notes = new HashMap<>();

  public static synchronized void setLoader(Function<String, InputStream> l) { loader = l; texts = null; notes.clear(); }

  static String read(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }

  /** code -> scenario text, in catalogue order. */
  public static synchronized Map<String, String> all() {
    if (texts != null) return texts;
    texts = new LinkedHashMap<>();
    String cat = read("ccnepue/scenarios/catalogue.tsv");
    if (cat == null) return texts;
    for (String line : cat.split("\n")) {
      String[] f = line.split("\t", -1);
      if (f.length < 2 || f[0].equals("code") || (f.length > 10 && !f[10].isEmpty())) continue;   // header, skipped set-ups
      String t = read("ccnepue/scenarios/" + f[0] + ".txt");
      if (t != null) texts.put(f[0], t);
    }
    for (String t : userTexts.get()) {   // the player's own (Save scenario, New scenario), after the module's
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^\\s*code:\\s*(\\S+)").matcher(t);
      if (m.find() && !texts.containsKey(m.group(1))) texts.put(m.group(1), t);
    }
    return texts;
  }
  /** The player's own scenario texts (the module sets it). */
  private static java.util.function.Supplier<List<String>> userTexts = Collections::emptyList;
  public static synchronized void setUserTexts(java.util.function.Supplier<List<String>> s) { userTexts = s; texts = null; }
  /** Read the scenarios again (after Save scenario or the editor's Save). */
  public static synchronized void reload() { texts = null; }
  /** The scenario's text by its code, or null. */
  public static String text(String code) {
    if (code == null) return null;
    int k = code.indexOf('\u0002');   // a saved game's state carrying one of the player's own scenarios (code, \u0002, Base64 text)
    if (k >= 0) { try { return new String(java.util.Base64.getDecoder().decode(code.substring(k + 1)), StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { code = code.substring(0, k); } }
    return all().get(code);
  }
  private static Map<String, String> pages;
  /** The scenario's page on commandsandcolors.net when its short address (maps/<code>.html) does not reach it: the
   *  numbered base game and expansion scenarios (ccnepue/scenarios/pages.tsv, from the site's official scenario lists). */
  public static synchronized String page(String code) {
    if (pages == null) {
      pages = new HashMap<>();
      String t = read("ccnepue/scenarios/pages.tsv");
      if (t != null) for (String line : t.split("\n")) { String[] f = line.trim().split("\t"); if (f.length == 2 && !f[0].equals("code")) pages.put(f[0], f[1]); }
    }
    return pages.get(code);
  }
  /** The published battle notes of a scenario ("" if none). */
  public static synchronized String notes(String code) {
    if (code == null || code.isEmpty()) return "";
    return notes.computeIfAbsent(code, c -> { String n = read("ccnepue/scenarios/" + c + ".notes.txt"); return n == null ? "" : n.trim(); });
  }
  /** The year of a date such as "406 BC" or "AD 9" (BC years negative), or 0. */
  public static int year(Scenario s) { return year(s.date); }
  /** The year of a date, never its day of the month ("3 September 1650", "406 BC", "AD 9", "Summer, 31 BC"): the number
   *  next to BC or AD, else the longest number (the last of equals). BC years negative; 0 if none. */
  public static int year(String date) {
    if (date == null) return 0;
    String d = date.toUpperCase(Locale.ROOT);
    boolean bc = d.matches(".*\\bB\\.?\\s?C\\.?(\\b|E\\b).*");
    java.util.regex.Matcher era = java.util.regex.Pattern.compile("(\\d{1,4})\\s*(B\\.?\\s?C|A\\.?\\s?D|CE\\b)|\\b(A\\.?\\s?D)\\.?\\s*(\\d{1,4})").matcher(d);
    String pick = null;
    if (era.find()) pick = era.group(1) != null ? era.group(1) : era.group(4);
    else {
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{1,4}").matcher(d);
      while (m.find()) if (pick == null || m.group().length() >= pick.length()) pick = m.group();
    }
    if (pick == null) return 0;
    int y = Integer.parseInt(pick);
    return bc ? -y : y;
  }
  /** "406 BC" / "AD 9" for a year. */
  public static String yearText(int y) { return y < 0 ? (-y) + " BC" : "AD " + y; }
}
