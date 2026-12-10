package ccue.engine;

import java.util.Arrays;
import java.util.List;

/**
 * "Finished" and hot-seat reports as plain logged actions (standard S10). A table note is not a game step: the rules
 * engine logs it and replays it, but it changes nothing on the board. The arguments match CCA UE's existing NOTE
 * actions, so saves and logs made before the split still load:
 * <ul>
 *   <li>{@code NOTE|READY|side|seat}: the holder of a seat has finished his part of the current step;</li>
 *   <li>{@code NOTE|SEAT|side|player|own|taken}: hot seat, a player takes another seat at his army's table
 *       ({@code own == taken}: back in his own seat).</li>
 * </ul>
 * Who may send a note, and what a READY means for the step, are the game's rules, not core's.
 */
public final class TableNotes {
  private TableNotes() {}

  public static final String READY = "READY", SEAT = "SEAT";

  /** Arguments of a NOTE action reporting that a seat has finished. */
  public static List<String> ready(String side, char seat) { return Arrays.asList(READY, side, String.valueOf(seat)); }

  /** Arguments of a NOTE action for a hot-seat change. */
  public static List<String> seat(String side, String player, char own, char taken) {
    return Arrays.asList(SEAT, side, player, String.valueOf(own), String.valueOf(taken));
  }

  /** A parsed note; {@code null} fields are those the kind does not use. */
  public static final class Note {
    public final String kind, side, player; public final char own, seat;
    Note(String kind, String side, String player, char own, char seat) { this.kind = kind; this.side = side; this.player = player; this.own = own; this.seat = seat; }
    public boolean isReady() { return READY.equals(kind); }
    public boolean isSeat() { return SEAT.equals(kind); }
    /** A hot-seat note that returns the player to his own seat. */
    public boolean isReturn() { return isSeat() && own == seat; }
  }

  /** Parse a NOTE action's arguments. Returns null for a game's own note kinds (e.g. CCA's Epic VISIT), which stay
   *  game-side; throws IllegalArgumentException if a READY or SEAT note is malformed. */
  public static Note parse(List<String> a) {
    if (a.isEmpty() || !(READY.equals(a.get(0)) || SEAT.equals(a.get(0)))) return null;
    if (a.size() == 3 && READY.equals(a.get(0)) && one(a.get(2))) return new Note(READY, a.get(1), null, (char) 0, a.get(2).charAt(0));
    if (a.size() == 5 && SEAT.equals(a.get(0)) && one(a.get(3)) && one(a.get(4))) return new Note(SEAT, a.get(1), a.get(2), a.get(3).charAt(0), a.get(4).charAt(0));
    throw new IllegalArgumentException("bad table note: " + a);
  }
  private static boolean one(String s) { return s != null && s.length() == 1; }
}
