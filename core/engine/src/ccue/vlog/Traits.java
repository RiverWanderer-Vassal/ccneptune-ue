package ccue.vlog;

import java.util.*;
import java.util.function.BiFunction;

/**
 * A VASSAL piece's traits: its type and state are each a tab-delimited pair (outermost trait, the rest), nested down to
 * the Basic Piece ("piece;…" type, "map;x;y;…" state). These read and change one trait's state without touching the
 * others, so a log can carry a ChangePiece that VASSAL applies as if the module had made it.
 */
public final class Traits {
  private Traits() {}

  /**
   * A piece's type or state as its list of trait entries, outermost first (the Basic Piece's last), in one pass.
   * Each level of nesting adds one backslash before every tab inside it, so the separator after entry k is a tab
   * preceded by exactly k backslashes. A tab inside entry k has k + 1 more than its own (the entry was escaped as a
   * value at its level too), except in the last entry, which has k more. Reading level by level instead costs the
   * whole string at each of a piece's (often 200+) levels, every time. A remainder VASSAL quoted is read the slow way.
   * Checked against level-by-level reading on every piece of CCN v5's 194 set-ups (141,068 strings, 0 differences).
   */
  public static List<String> chain(String s) {
    List<String> out = new ArrayList<>(); int pos = 0, k = 0, n = s.length();
    while (true) {
      if (k > 0 && pos < n && s.charAt(pos) == '\'' && s.endsWith("'")) { slowChain(unescape(s.substring(pos), k), out); return out; }   // a quoted remainder
      int t = pos, sep = -1;
      while ((t = s.indexOf('\t', t)) >= 0) {
        int r = 0; while (t - 1 - r >= pos && s.charAt(t - 1 - r) == '\\') r++;
        if (r == k) { sep = t; break; }
        t++;
      }
      if (sep < 0) { out.add(unescape(s.substring(pos), k)); return out; }   // the last entry: escaped by the k levels around it
      String e = unescape(s.substring(pos, sep - k), k + 1);                 // the others also as a value at their own level
      if (e.length() >= 2 && e.startsWith("'") && e.endsWith("'")) e = e.substring(1, e.length() - 1);   // VASSAL quoted it
      out.add(e);
      pos = sep + 1; k++;
    }
  }
  private static void slowChain(String s, List<String> out) {
    while (true) { List<String> l = Seq.split(s, '\t'); out.add(Seq.at(l, 0, "")); if (l.size() < 2) return; s = l.get(1); }
  }
  /** One backslash fewer, k times, before each tab (what k levels of decoding do to an entry). */
  private static String unescape(String s, int k) {
    if (k == 0 || s.indexOf('\t') < 0) return s;
    StringBuilder b = new StringBuilder(s.length()); int i = 0;
    while (i < s.length()) {
      char c = s.charAt(i);
      if (c == '\\') { int j = i; while (j < s.length() && s.charAt(j) == '\\') j++; int r = j - i;
        if (j < s.length() && s.charAt(j) == '\t') r = Math.max(0, r - k);
        for (int q = 0; q < r; q++) b.append('\\'); i = j; continue; }
      b.append(c); i++;
    }
    return b.toString();
  }
  /** The inverse of chain: entries back into one nested string, as VASSAL writes them. */
  public static String unchain(List<String> entries) {
    for (String e : entries) if (e.startsWith("'") || e.startsWith("\\")) return slowUnchain(entries);   // VASSAL would quote: rare
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < entries.size(); i++) {
      String e = entries.get(i);
      if (i > 0) { for (int q = 0; q < i - 1; q++) b.append('\\'); b.append('\t'); }
      int esc = i == entries.size() - 1 ? i : i + 1;
      if (esc == 0 || e.indexOf('\t') < 0) { b.append(e); continue; }
      for (int x = 0; x < e.length(); x++) { char c = e.charAt(x); if (c == '\t') for (int q = 0; q < esc; q++) b.append('\\'); b.append(c); }
    }
    return b.toString();
  }
  private static String slowUnchain(List<String> entries) {
    String s = entries.get(entries.size() - 1);
    for (int i = entries.size() - 2; i >= 0; i--) s = Seq.join('\t', entries.get(i), s);
    return s;
  }

  private static final Map<String, List<String>> TYPES = Collections.synchronizedMap(new WeakHashMap<>());
  /** A type's entries (types never change, so they are read once). */
  static List<String> types(String type) { List<String> l = TYPES.get(type); if (l == null) { l = Collections.unmodifiableList(chain(type)); TYPES.put(type, l); } return l; }

  /** The Basic Piece trait's type and state. */
  public static String[] base(String type, String state) {
    List<String> t = types(type), s = chain(state);
    int i = 0; while (i < t.size() - 1 && !t.get(i).startsWith("piece;")) i++;
    return new String[] { t.get(i), i < s.size() ? s.get(i) : "" };
  }

  /** The piece's name (the Basic Piece's). */
  public static String name(String type, String state) { return Seq.at(Arrays.asList(base(type, state)[0].split(";", -1)), 4, ""); }

  /** The state of the first trait whose type starts with prefix, or null. */
  public static String get(String type, String state, String prefix) {
    List<String> t = types(type), s = chain(state);
    for (int i = 0; i < t.size(); i++) if (t.get(i).startsWith(prefix)) return i < s.size() ? s.get(i) : "";
    return null;
  }

  /** The piece's state with each trait's state replaced by fn(traitType, traitState) where that is not null. */
  public static String edit(String type, String state, BiFunction<String, String, String> fn) {
    List<String> t = types(type), s = new ArrayList<>(chain(state)); boolean changed = false;
    while (s.size() < t.size()) s.add("");
    for (int i = 0; i < t.size(); i++) { String ns = fn.apply(t.get(i), s.get(i)); if (ns != null && !ns.equals(s.get(i))) { s.set(i, ns); changed = true; } }
    return changed ? unchain(s.subList(0, Math.max(t.size(), 1))) : state;
  }

  /** Set the first trait (type starting with prefix) to value. */
  public static String set(String type, String state, String prefix, String value) {
    boolean[] done = { false };
    return edit(type, state, (t, s) -> { if (!done[0] && t.startsWith(prefix)) { done[0] = true; return value; } return null; });
  }

  /** The Basic Piece placed on map at (x, y). */
  public static String at(String type, String state, String map, int x, int y) {
    return edit(type, state, (t, s) -> {
      if (!t.startsWith("piece;")) return null;
      String[] f = s.split(";", -1); if (f.length < 3) return map + ";" + x + ";" + y;
      f[0] = map; f[1] = String.valueOf(x); f[2] = String.valueOf(y); return String.join(";", f);
    });
  }

  /** Movement trail (Footprint): the trail with the move from (fx, fy) to (tx, ty) added. mapId: the map's id (e.g. Map0). */
  public static String trailAdd(String type, String state, String mapId, int fx, int fy, int tx, int ty) {
    return edit(type, state, (t, s) -> {
      if (!t.startsWith("footprint;")) return null;
      List<String> f = new ArrayList<>(Arrays.asList(s.split(";", -1))); if (f.size() < 3) return null;
      int n = Integer.parseInt(f.get(2)); List<String> pts = new ArrayList<>(f.subList(3, Math.min(f.size(), 3 + n)));
      String rest = 3 + n < f.size() ? String.join(";", f.subList(3 + n, f.size())) : "";
      if (pts.isEmpty() || !pts.get(pts.size() - 1).equals(fx + "," + fy)) pts.add(fx + "," + fy);
      pts.add(tx + "," + ty);
      return f.get(0) + ";" + mapId + ";" + pts.size() + ";" + String.join(";", pts) + (rest.isEmpty() ? "" : ";" + rest);
    });
  }

  /** Movement trail reset to the one point (x, y), as at the end of a turn; unchanged when already so and !always. */
  public static String trailReset(String type, String state, String mapId, int x, int y, boolean always) {
    return edit(type, state, (t, s) -> {
      if (!t.startsWith("footprint;")) return null;
      List<String> f = new ArrayList<>(Arrays.asList(s.split(";", -1))); if (f.size() < 3) return null;
      int n = Integer.parseInt(f.get(2)); if (n <= 1 && !always) return null;
      String rest = 3 + n < f.size() ? String.join(";", f.subList(3 + n, f.size())) : "";
      return f.get(0) + ";" + mapId + ";1;" + x + "," + y + (rest.isEmpty() ? "" : ";" + rest);
    });
  }
}
