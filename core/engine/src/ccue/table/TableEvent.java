package ccue.table;

import java.util.*;

/**
 * Something that changed at the table, for the game's log and the game's .seats file (spec "Log": every seat change,
 * host change, CiC handover and VarRobot change). {@link #key()} is the UI text key "table.event.<kind>"; its
 * arguments are names, not tags. {@link #line()} is the English line for the .seats file.
 */
public final class TableEvent {
  public enum Kind {
    JOINED,       // name
    BACK,         // name, seats: back on the same seats without asking
    SEATED,       // name, seats ("" for an observer)
    TOOK,         // name, seats
    GAVE_UP,      // name, seats
    READY,        // name, "1" or "0"
    HOST,         // name: the host role
    STARTED,      //
    CIC_ASKED,    // army name, name: asks to take the command cards
    CIC_DECLINED, // army name, name
    CIC_HANDOVER, // army name, from name, to name: a distinct event (the secure-hands client attaches here)
    CIC_RETURN,   // army name, name, seats: the old CiC back, on the new CiC's former sections
    ROBOT,        // army name, "1" or "0"
    REFUSED       // name, reason key
  }
  public final Kind kind; public final List<String> args; public final int version;
  public TableEvent(Kind kind, int version, String... args) { this.kind = kind; this.version = version; this.args = Collections.unmodifiableList(Arrays.asList(args)); }
  public String key() {
    String k = "table.event." + kind.name().toLowerCase(Locale.ROOT);
    if ((kind == Kind.READY || kind == Kind.ROBOT) && args.size() > 1 && args.get(1).equals("0")) return k + ".off";
    if (kind == Kind.SEATED && args.size() > 1 && args.get(1).isEmpty()) return "table.event.watching";
    return k;
  }
  /** Whether it goes to the game's log and .seats file (seats, host, CiC, VarRobot; not Ready ticks or refusals). */
  public boolean logged() { return kind != Kind.READY && kind != Kind.REFUSED; }
  public String line() { return "v" + version + " " + kind + (args.isEmpty() ? "" : " " + String.join(" | ", args)); }
  @Override public String toString() { return line(); }
}
