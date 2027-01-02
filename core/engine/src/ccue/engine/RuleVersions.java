// SPDX-License-Identifier: LGPL-2.1-only
package ccue.engine;

import java.util.*;

/**
 * Which module a game needs (core standard "Module versions: joining and opening"; core v0.249.0, one part for every game
 * in place of five copies). A game fixes its rules at the start: every rule change is a new option, and a newer module
 * plays an older game exactly as it was. So an older module can play a newer game only if it knows every option the game
 * was started with: this list gives each option the first release that knew it, and a game records the highest of them
 * as the oldest module that can play it; an older module refuses it in plain words instead of playing a rule the old way
 * (two computers would part).
 * <ul>
 * <li>{@link #option} each option with the release that brought it; {@link #old} the options from before the game kept
 * this list (any module with the list plays them); {@link #other} anything else a game's record may need (action kinds,
 * overrides: the game's own kinds).</li>
 * <li>{@link #unlisted}: the options a new game switches on that have neither. A game's test fails on any, so a new option
 * can't be added without its entry (the gaps found on 2 Jan 2027: Napoleonics 13, Medieval 5, Neptune 2, Ancients 2).</li>
 * <li>{@link #needs} is never newer than the module itself ({@link #capped}): a build numbered below an entry (a listed
 * version not released under that number) still plays the games it makes.</li>
 * </ul>
 * An option with a value ("DICE:abc") is listed by its name before the colon.
 */
public final class RuleVersions {
  /** What a game that uses nothing listed needs. */
  public final String baseline;
  private final Map<String, String> options = new HashMap<>(), other = new HashMap<>();
  private final Set<String> old = new HashSet<>();

  public RuleVersions(String baseline) { this.baseline = baseline; }

  /** An option and the first release that knew it. */
  public RuleVersions option(String name, String version) { options.put(key(name), version); return this; }
  /** Options from before this list was kept: they need nothing beyond the baseline. */
  public RuleVersions old(String... names) { for (String n : names) old.add(key(n)); return this; }
  /** Anything else the game's record may need: kind (e.g. "ACTION", "OVERRIDE") and name, with its release. */
  public RuleVersions other(String kind, String name, String version) { other.put(kind + ":" + name, version); return this; }

  /** The release an option needs, or null (unlisted or old). */
  public String option(String name) { return options.get(key(name)); }
  /** The release another thing needs, or null. */
  public String other(String kind, String name) { return other.get(kind + ":" + name); }
  /** Whether the option is known to this list (listed or old). */
  public boolean knows(String name) { String k = key(name); return options.containsKey(k) || old.contains(k); }

  /** The options among these with no entry: a new game's options must give none (the game's test). */
  public List<String> unlisted(Collection<String> names) {
    List<String> out = new ArrayList<>();
    for (String n : names) if (n != null && !n.isEmpty() && !knows(n) && !out.contains(key(n))) out.add(key(n));
    Collections.sort(out);
    return out;
  }
  /** The oldest module that can play a game started with these options, with the other things its record uses
   *  ({kind, name} pairs; may be null), never newer than {@code own} (the module asking; null: no cap). */
  public String needs(Collection<String> names, Collection<String[]> others, String own) {
    String v = baseline;
    if (names != null) for (String n : names) v = max(v, option(n));
    if (others != null) for (String[] o : others) if (o != null && o.length >= 2) v = max(v, other(o[0], o[1]));
    return capped(v, own);
  }
  /** Versions in the list newer than {@code own}: such a build would refuse its own games without the cap (a warning for
   *  the release check; the cap keeps it safe). */
  public List<String> newerThan(String own) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, String> e : options.entrySet()) if (compare(e.getValue(), own) > 0) out.add(e.getKey() + " " + e.getValue());
    for (Map.Entry<String, String> e : other.entrySet()) if (compare(e.getValue(), own) > 0) out.add(e.getKey() + " " + e.getValue());
    Collections.sort(out);
    return out;
  }

  /** A game's needs never above the module that records them. */
  public static String capped(String needs, String own) { return own == null || needs == null || compare(needs, own) <= 0 ? needs : own; }
  /** The later of two versions (null counts as none). */
  public static String max(String a, String b) { return b == null ? a : a == null ? b : compare(a, b) >= 0 ? a : b; }
  /** Numeric, part by part: 0.1.146 after 0.1.99; 0.1.523.4 after 0.1.523. */
  public static int compare(String a, String b) {
    String[] x = a.trim().split("\\."), y = b.trim().split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  static int num(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }
  static String key(String name) { int c = name.indexOf(':'); return c < 0 ? name : name.substring(0, c); }
}
