package ccue.vlog;

import java.util.*;

/** A piece of a legacy module's save ("+/id/type/state"), with its current state as the log changes it. */
public final class LegacyPiece {
  public final String id, type, name;
  public String state, map;
  public int x, y;

  LegacyPiece(String id, String type, String state) {
    this.id = id; this.type = type; this.state = state; this.name = Traits.name(type, state);
    String[] b = Traits.base(type, state); String[] f = b[1].split(";", -1);
    map = f.length > 0 ? f[0] : ""; x = f.length > 1 ? parse(f[1]) : 0; y = f.length > 2 ? parse(f[2]) : 0;
  }
  static int parse(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return Integer.MIN_VALUE; } }

  /** A trait's state (first trait whose type starts with prefix), or null. */
  public String trait(String prefix) { return Traits.get(type, state, prefix); }

  /** The pieces added by a save's entries (decks and stacks left out). */
  public static List<LegacyPiece> all(List<String> entries) {
    List<LegacyPiece> l = new ArrayList<>();
    for (String e : entries) {
      if (!e.startsWith("+/")) continue;
      List<String> f = Seq.split(e, '/'); if (f.size() < 4) continue;
      String type = f.get(2); if (type.startsWith("deck;") || type.startsWith("stack")) continue;
      l.add(new LegacyPiece(f.get(1), type, f.get(3)));
    }
    return l;
  }

  /** A deck's contents (piece ids, bottom first) by the deck's name, from a save's entries; null if there is no such deck. */
  public static List<String> deck(List<String> entries, String deckName) {
    for (String e : entries) {
      if (!e.startsWith("+/")) continue;
      List<String> f = Seq.split(e, '/'); if (f.size() < 4 || !f.get(2).startsWith("deck;")) continue;
      String[] t = f.get(2).split(";", -1); if (t.length <= 13 || !t[13].equals(deckName)) continue;
      String[] s = f.get(3).replace("\\", "").split(";", -1);
      return s.length > 4 && !s[4].isEmpty() ? new ArrayList<>(Arrays.asList(s[4].split(","))) : new ArrayList<>();
    }
    return null;
  }
}
