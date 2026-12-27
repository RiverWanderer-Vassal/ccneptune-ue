package ccue.vlog;

import java.security.SecureRandom;
import java.util.*;
import java.util.regex.*;

/**
 * The seats of an exported game: the rule for every file a module writes for another module (a legacy module's log
 * made from a UE game, and any exporter after it). Mark, 2 Dec 2026: "create the files locked with random passwords
 * for all roles, except observer. and remove all userids for observer" (fair-play.md rule 11 holds: no player's
 * password ever leaves in a file).
 * <ul>
 * <li>every side of the target module's roster is taken by a lock: a strong random id that no player has (128 bits
 *     from {@link SecureRandom}), so nobody can claim it and, in a module with private hands, see that side's cards;</li>
 * <li>a side a player took keeps that player's name (never their id), so the file still shows who played it; any other
 *     side is named {@link #LOCKED};</li>
 * <li>observers are not seated: no id or name of theirs stays in the file.</li>
 * </ul>
 * Whatever roster the file held before (a set-up save keeps whoever opened it while it was made; a log has its own
 * PLAYER and PYREMOVE steps) is taken out everywhere, log steps included, and the new seats go into the starting state,
 * before end_save.
 * <p>
 * Pure text (VASSAL's sequence format through {@link Seq}): the headless run-kit uses it as well as the modules.
 * Files: {@code ccue.vassal.RosterScrub.reseat}. Rule: docs/fair-play.md rule 11, "Exported files".
 */
public final class Seats {
  private Seats() {}
  static final char ESC = SavedGame.ESC;
  static final String ADD = "PLAYER\t", REMOVE = "PYREMOVE\t", LOG = "LOG\t";
  /** VASSAL's observer side (PlayerRoster.OBSERVER). */
  public static final String OBSERVER = "<observer>";
  /** The name a locked side is taken under. */
  public static final String LOCKED = "Locked";

  /** A seat: a VASSAL roster entry. */
  public static final class Seat {
    public final String id, name, side;
    public Seat(String id, String name, String side) { this.id = id == null ? "" : id; this.name = name == null ? "" : name; this.side = side == null ? "" : side; }
    public boolean observer() { return side.isEmpty() || side.equals(OBSERVER); }
    /** A lock: no player's seat. */
    public boolean locked() { return id.startsWith(LOCK_PREFIX); }
    @Override public String toString() { return name + " (" + side + ")"; }
  }

  static final String LOCK_PREFIX = "locked-";
  private static final SecureRandom RANDOM = new SecureRandom();
  /** A new lock id: "locked-" and 128 random bits in hex (32 digits). */
  public static String lockId() {
    byte[] b = new byte[16]; RANDOM.nextBytes(b);
    StringBuilder s = new StringBuilder(LOCK_PREFIX);
    for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
    return s.toString();
  }

  /** Is this id one RosterScrub put in place of a password (the side, lower case, no spaces, maybe a number)? */
  public static boolean scrubbed(Seat s) {
    String base = s.side.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    if (base.isEmpty() || base.equals(OBSERVER)) base = "observer";
    return s.id.matches(Pattern.quote(base) + "\\d*");
  }

  /** The sides of a module's player roster, from its buildFile (&lt;entry&gt; elements, or VASSAL 3.8's sides="…"). */
  public static List<String> sides(String buildFile) {
    List<String> out = new ArrayList<>();
    Matcher m = Pattern.compile("(?s)<VASSAL\\.build\\.module\\.PlayerRoster\\b([^>]*?)(/>|>(.*?)</VASSAL\\.build\\.module\\.PlayerRoster>)").matcher(buildFile);
    if (!m.find()) return out;
    Matcher attr = Pattern.compile("\\bsides=\"([^\"]*)\"").matcher(m.group(1));
    if (attr.find()) for (String s : Seq.split(unxml(attr.group(1)), ',')) { if (!s.trim().isEmpty()) out.add(s.trim()); }
    if (m.group(3) != null) { Matcher e = Pattern.compile("<entry>([^<]*)</entry>").matcher(m.group(3)); while (e.find()) out.add(unxml(e.group(1)).trim()); }
    return out;
  }
  static String unxml(String s) { return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&"); }

  /** The seats a game text ends with: its PLAYER steps less its PYREMOVE steps, in order (observers included). */
  public static List<Seat> roster(String gameText) {
    Map<String, Seat> m = new LinkedHashMap<>();
    walk(gameText, (id, seat) -> { if (seat == null) m.remove(id); else { m.remove(id); m.put(id, seat); } return true; });
    return new ArrayList<>(m.values());
  }

  /**
   * The seats the rule gives: each of the module's sides once, in the roster's order, every one locked with its own
   * random id, under the name of the player who took it (the first named for it) or {@link #LOCKED}. Observers, and
   * sides the module does not have, are left out. No taken id is ever kept.
   */
  public static List<Seat> seats(List<Seat> taken, List<String> sides) {
    List<Seat> out = new ArrayList<>();
    for (String side : sides) {
      String name = LOCKED;
      for (Seat s : taken) if (!s.observer() && s.side.equalsIgnoreCase(side) && !s.name.isEmpty() && !s.name.equals(LOCKED)) { name = s.name; break; }
      out.add(new Seat(lockId(), name, side));
    }
    return out;
  }

  /** A game text with its roster replaced by {@link #seats(List, List)}. */
  public static String apply(String gameText, List<Seat> taken, List<String> sides) { return reseat(gameText, seats(taken, sides)); }

  /** A game text with every PLAYER and PYREMOVE step taken out and these seats put in its starting state, before end_save. */
  public static String reseat(String gameText, List<Seat> seats) {
    String t = gameText.endsWith("\n") ? gameText.substring(0, gameText.length() - 1) : gameText;
    String stripped = walk(t, (id, seat) -> false);
    List<String> top = SavedGame.entries(stripped == null ? "" : stripped);
    int end = top.indexOf("end_save");
    if (end < 0) throw new IllegalArgumentException("the game has no end_save");
    List<String> out = new ArrayList<>(top.subList(0, end));
    for (Seat s : seats) out.add(ADD + Seq.join('\t', s.id, s.name, s.side));
    out.addAll(top.subList(end, top.size()));
    return Seq.join(ESC, out);
  }

  /** Called for each roster step: seat null for a PYREMOVE. Returns whether the step stays. */
  interface Visit { boolean step(String id, Seat seat); }

  /** Walks a command's text as VASSAL nests it (RosterScrub.walk); returns it without the steps refused, null if it is all gone. */
  static String walk(String s, Visit v) {
    if (s == null || s.isEmpty()) return s;
    if (s.indexOf(ESC) < 0) return leaf(s, v);
    List<String> parts = Seq.split(s, ESC), out = new ArrayList<>();
    boolean changed = false;
    for (int i = 0; i < parts.size(); i++) {
      String p = parts.get(i), q = walk(p, v);
      if (q == null) { changed = true; if (i == 0) out.add(""); continue; }   // the command itself becomes empty; a sub-command goes
      out.add(q); changed |= !q.equals(p);
    }
    return changed ? Seq.join(ESC, out) : s;
  }
  static String leaf(String s, Visit v) {
    if (s.startsWith(LOG)) { String in = s.substring(LOG.length()), r = walk(in, v); return r == null ? null : r.equals(in) ? s : LOG + r; }
    if (s.startsWith(ADD)) {
      List<String> f = Seq.split(s.substring(ADD.length()), '\t');
      Seat seat = new Seat(Seq.at(f, 0, ""), Seq.at(f, 1, ""), Seq.at(f, 2, ""));
      return v.step(seat.id, seat) ? s : null;
    }
    if (s.startsWith(REMOVE)) return v.step(s.substring(REMOVE.length()), null) ? s : null;
    return s;
  }
}
