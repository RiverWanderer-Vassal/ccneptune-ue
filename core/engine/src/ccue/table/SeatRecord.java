package ccue.table;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Who sits where (spec "Underneath: the seat record"). One row per player at the table, in the order they joined: a
 * public tag ({@link Identity#tag()}, never VASSAL's getUserId(), which is the player's password), a display name, the
 * commands held ("army:command" keys), Ready, VarRobot, the module version the player runs and the command they asked
 * for. Plus the host's tag, whether the game has started, and a version number that every grant raises by one, so a
 * stale grant is ignored. The record is immutable: each change makes the next version. It lives in the save (the game's
 * restore command), so a reloaded game keeps its table.
 *
 * <p>{@link #encode()} is one line of text with no tabs, newlines or ESC, safe inside any VASSAL command.
 */
public final class SeatRecord {
  /** The tag of VarRobot's row for an army (one per army; it is seated like a player, by the host). */
  public static String robotTag(String army) { return "robot-" + army; }

  public static final class Row {
    public final String tag, name, module, asked;
    /** The army this player plays, kept when he gives up all his seats (he may take an empty one of it again). */
    public final String team;
    public final Set<String> holds;   // "army:command" keys, in the army's command order as given
    public final boolean ready, robot;
    public Row(String tag, String name, Collection<String> holds, boolean ready, boolean robot, String module, String asked) { this(tag, name, holds, ready, robot, module, asked, null); }
    public Row(String tag, String name, Collection<String> holds, boolean ready, boolean robot, String module, String asked, String team) {
      String t = team == null ? "" : team; for (String k : holds) { t = TableGame.armyOf(k); break; }
      this.team = t;
      this.tag = Objects.requireNonNull(tag); this.name = name == null ? "" : name;
      this.holds = Collections.unmodifiableSet(new LinkedHashSet<>(holds));
      this.ready = ready; this.robot = robot; this.module = module == null ? "" : module; this.asked = asked == null ? "" : asked;
    }
    public Row holds(Collection<String> h) { return new Row(tag, name, h, ready, robot, module, asked, team); }
    public Row ready(boolean r) { return new Row(tag, name, holds, r, robot, module, asked, team); }
    public Row asked(String a) { return new Row(tag, name, holds, ready, robot, module, a, team); }
    public Row named(String n, String m) { return new Row(tag, n, holds, ready, robot, m, asked, team); }
    /** Seated as an observer by the host: no army any more. */
    public Row observer() { return new Row(tag, name, Collections.emptyList(), ready, robot, module, "", ""); }
    /** The army this row plays (the one he last held a seat of), or null for an observer. */
    public String army() { return team.isEmpty() ? null : team; }
    public boolean seated() { return !holds.isEmpty(); }
    @Override public boolean equals(Object o) {
      if (!(o instanceof Row)) return false; Row r = (Row) o;
      return tag.equals(r.tag) && name.equals(r.name) && holds.equals(r.holds) && ready == r.ready && robot == r.robot && module.equals(r.module) && asked.equals(r.asked) && team.equals(r.team);
    }
    @Override public int hashCode() { return tag.hashCode(); }
    @Override public String toString() { return name + "<" + tag + ">" + holds + (ready ? " ready" : "") + (robot ? " robot" : ""); }
  }

  public final int version;
  /** The host's tag; "" in an offline game (email or solo), where nobody grants and nobody approves. */
  public final String host;
  public final boolean started, offline;
  public final List<Row> rows;

  public SeatRecord(int version, String host, boolean started, boolean offline, List<Row> rows) {
    this.version = version; this.host = host == null ? "" : host; this.started = started; this.offline = offline;
    this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
    Set<String> seen = new HashSet<>(), tags = new HashSet<>();
    for (Row r : this.rows) {
      if (!tags.add(r.tag)) throw new IllegalArgumentException("tag twice: " + r.tag);
      String army = null;
      for (String k : r.holds) {
        if (!seen.add(k)) throw new IllegalArgumentException("two holders of " + k);
        String a = TableGame.armyOf(k);
        if (army != null && !army.equals(a) && !offline) throw new IllegalArgumentException(r.name + " holds two armies");
        army = a;
      }
    }
  }
  public static SeatRecord empty(String host, boolean offline) { return new SeatRecord(0, host, false, offline, Collections.emptyList()); }

  public Row row(String tag) { for (Row r : rows) if (r.tag.equals(tag)) return r; return null; }
  /** Who holds a command, or null (an unheld section belongs to its army's CiC). */
  public Row holder(String army, String command) { String k = TableGame.key(army, command); for (Row r : rows) if (r.holds.contains(k)) return r; return null; }
  /** The rows playing an army (holding at least one of its commands). */
  public List<Row> playing(String army) {
    List<Row> l = new ArrayList<>(); for (Row r : rows) for (String k : r.holds) if (TableGame.armyOf(k).equals(army)) { l.add(r); break; }
    return l;
  }
  /** The commands of one army that a row holds ("L", "CARDS"), in the order held. */
  public Set<String> commandsOf(String tag, String army) {
    Set<String> s = new LinkedHashSet<>(); Row r = row(tag); if (r == null) return s;
    for (String k : r.holds) if (TableGame.armyOf(k).equals(army)) s.add(TableGame.commandOf(k));
    return s;
  }
  public boolean isHost(String tag) { return !host.isEmpty() && host.equals(tag); }

  // ---------------------------------------------------------------- the next version

  public SeatRecord with(List<Row> newRows) { return new SeatRecord(version + 1, host, started, offline, newRows); }
  public SeatRecord withRow(Row r) {
    List<Row> l = new ArrayList<>(rows); boolean done = false;
    for (int i = 0; i < l.size(); i++) if (l.get(i).tag.equals(r.tag)) { l.set(i, r); done = true; }
    if (!done) l.add(r);
    return with(l);
  }
  public SeatRecord without(String tag) { List<Row> l = new ArrayList<>(); for (Row r : rows) if (!r.tag.equals(tag)) l.add(r); return with(l); }
  public SeatRecord withHost(String tag) { return new SeatRecord(version + 1, tag, started, offline, rows); }
  public SeatRecord startedNow() { return new SeatRecord(version + 1, host, true, offline, rows); }
  /** The same table, as read from a save (its version kept, so live grants after it still count). */
  public SeatRecord asOffline(boolean off) { return new SeatRecord(version + 1, off ? "" : host, started, off, rows); }

  // ---------------------------------------------------------------- text

  static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }
  static String dec(String s) { return URLDecoder.decode(s, StandardCharsets.UTF_8); }

  /** "T1|version|host|flags|row;row..." where a row is tag,name,holds(+ joined),flags,module,asked, each field encoded. */
  public String encode() {
    StringBuilder b = new StringBuilder("T1|").append(version).append('|').append(enc(host)).append('|').append(started ? "s" : "").append(offline ? "o" : "").append('|');
    boolean first = true;
    for (Row r : rows) {
      if (!first) b.append(';'); first = false;
      b.append(enc(r.tag)).append(',').append(enc(r.name)).append(',').append(enc(String.join("+", r.holds))).append(',')
       .append(r.ready ? "r" : "").append(r.robot ? "b" : "").append(',').append(enc(r.module)).append(',').append(enc(r.asked)).append(',').append(enc(r.team));
    }
    return b.toString();
  }

  public static SeatRecord decode(String s) {
    String[] p = s.split("\\|", -1);
    if (p.length < 5 || !p[0].equals("T1")) throw new IllegalArgumentException("not a seat record: " + s);
    List<Row> rows = new ArrayList<>();
    if (!p[4].isEmpty()) for (String rs : p[4].split(";", -1)) {
      String[] f = rs.split(",", -1);
      if (f.length < 6) throw new IllegalArgumentException("bad row: " + rs);
      String h = dec(f[2]);
      rows.add(new Row(dec(f[0]), dec(f[1]), h.isEmpty() ? Collections.emptyList() : Arrays.asList(h.split("\\+")), f[3].contains("r"), f[3].contains("b"), dec(f[4]), dec(f[5]), f.length > 6 ? dec(f[6]) : null));
    }
    return new SeatRecord(Integer.parseInt(p[1]), dec(p[2]), p[3].contains("s"), p[3].contains("o"), rows);
  }

  @Override public boolean equals(Object o) {
    if (!(o instanceof SeatRecord)) return false; SeatRecord r = (SeatRecord) o;
    return version == r.version && host.equals(r.host) && started == r.started && offline == r.offline && rows.equals(r.rows);
  }
  @Override public int hashCode() { return version; }
  @Override public String toString() { return "v" + version + " host " + host + (started ? " started" : "") + (offline ? " offline" : "") + " " + rows; }
}
