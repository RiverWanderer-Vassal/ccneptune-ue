package ccue.vlog;

import java.util.*;

/**
 * The log entries of a legacy-module log, in VASSAL's own command formats: chat (CHAT), moves (M), piece changes (D),
 * added and removed pieces (+, -). Pieces are LegacyPieces whose state it keeps current, so each change carries the
 * right old state.
 */
public final class LogBuilder {
  /** The entries made, unless they go to a sink (then empty). */
  public final List<String> commands = new ArrayList<>();
  public int chats, moves, changes, adds, removes;
  private long nextId;
  private final java.util.function.Consumer<String> sink;

  /** firstId: ids for added pieces (pick a range the set-up does not use, e.g. from the game's start time). */
  public LogBuilder(long firstId) { this(firstId, null); }
  /** Entries go to sink as they are made (e.g. a SavedGame.LogWriter), not kept. */
  public LogBuilder(long firstId, java.util.function.Consumer<String> sink) { nextId = firstId; this.sink = sink; }
  public int size() { return chats + moves + changes + adds + removes; }
  private void emit(String c) { if (sink != null) sink.accept(c); else commands.add(c); }

  /** A chat line in the module's HTML (VASSAL shows "* …" lines as reports). */
  public void chatHtml(String html) { emit("CHAT" + html); chats++; }
  /** A plain-text report line. */
  public void chat(String text) { chatHtml("* " + esc(text)); }

  /** Move a piece (within or between maps); under: the piece it lands on in a stack or deck (null for none). */
  public void move(LegacyPiece p, String map, int x, int y, String under, String oldUnder) {
    emit("M/" + Seq.join('/', p.id, map, String.valueOf(x), String.valueOf(y), under == null ? "null" : under, p.map, String.valueOf(p.x), String.valueOf(p.y), oldUnder == null ? "null" : oldUnder, ""));
    p.state = Traits.at(p.type, p.state, map, x, y); p.map = map; p.x = x; p.y = y; moves++;
  }
  public void move(LegacyPiece p, String map, int x, int y) { move(p, map, x, y, null, null); }

  /** Change a piece's state (no entry when it is unchanged). */
  public void change(LegacyPiece p, String newState) {
    if (newState == null || newState.equals(p.state)) return;
    emit("D/" + Seq.join('/', p.id, newState, p.state)); p.state = newState; changes++;
  }

  /** Add a piece (a palette piece's type and state, placed on map at x, y); returns its id. */
  public String add(String type, String state, String map, int x, int y) {
    String id = String.valueOf(nextId++);
    emit("+/" + Seq.join('/', id, type, Traits.at(type, state, map, x, y))); adds++;
    return id;
  }
  public void remove(String id) { emit("-/" + id); removes++; }

  public static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
