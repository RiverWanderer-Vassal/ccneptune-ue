package ccue.table;

import java.util.*;

/**
 * What a game tells the Table about itself (spec "Multiplayer table setup for the UE modules", Mark, 22 Nov 2026): its
 * armies and each army's commands. Core holds no game rules: the commands, their names and the VASSAL side a set of
 * commands rides on all come from here. For Epic CCA: CARDS (the CiC's command cards), L, C, R; a standard game is one
 * command per army.
 */
public interface TableGame {
  /** The armies at the table, in the order the Table window shows them. */
  List<Army> armies();

  /**
   * The VASSAL side (PlayerRoster side, e.g. "Top Left", "French") that a player holding these commands of this army
   * rides on. VASSAL sides are plumbing: the player never sees or picks one. Today's side names keep old saves loading.
   */
  String vassalSide(String army, Set<String> commands);

  /** One army: an id (a stable word, e.g. "TOP", "FRENCH"), its name ("Macedonian") and its commands, the CiC's first. */
  final class Army {
    public final String id, name; public final List<Command> commands;
    public Army(String id, String name, List<Command> commands) {
      this.id = id; this.name = name; this.commands = Collections.unmodifiableList(new ArrayList<>(commands));
      int cic = 0; for (Command c : commands) if (c.cic) cic++;
      if (cic != 1) throw new IllegalArgumentException("army " + id + " needs exactly one CiC command, has " + cic);
    }
    public Command cic() { for (Command c : commands) if (c.cic) return c; return null; }
    public Command command(String id) { for (Command c : commands) if (c.id.equals(id)) return c; return null; }
    /** The commands that are sections (everything but the CiC's). */
    public List<Command> sections() { List<Command> l = new ArrayList<>(); for (Command c : commands) if (!c.cic) l.add(c); return l; }
  }

  /** One command of an army: an id ("CARDS", "L"), the seat name shown ("Macedonian Left"), and whether it is the CiC's. */
  final class Command {
    public final String id, name; public final boolean cic;
    public Command(String id, String name, boolean cic) { this.id = id; this.name = name; this.cic = cic; }
  }

  /** The key of a command in a seat record: "army:command". */
  static String key(String army, String command) { return army + ":" + command; }
  static String armyOf(String key) { int i = key.indexOf(':'); return i < 0 ? key : key.substring(0, i); }
  static String commandOf(String key) { int i = key.indexOf(':'); return i < 0 ? "" : key.substring(i + 1); }
}
