package ccue.legacy;

import java.util.ArrayList;
import java.util.List;

import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.ServerStatus;

/**
 * A legacy module's open rooms on the Vassal server, for Join's Legacy tab (Mark, 8 Dec 2026: "a tab per room set"): the
 * server files rooms under each module's name, and its public status lists every module's rooms read-only
 * (CgiServerStatus), so UE can show a legacy module's rooms without connecting as that module. Call it off the event
 * thread (a web request). The tab itself (its words, the side chooser, Watch, Play in this room) is the game's.
 *
 * <p>From CCN UE's LegacyRooms (0.1.363, 9 Dec 2026), moved to core 21 Dec 2026 for CCA's v4.3 bridge.
 */
public final class V4RoomList {
  private V4RoomList() { }

  /** A room as the server lists it: its name and who is in it. */
  public static final class Row {
    public final String name; public final List<String> players;
    Row(String name, List<String> players) { this.name = name; this.players = players; }
  }

  /** The module's rooms (the Main Room left out), fullest first; null when the server could not be reached. */
  public static List<Row> rooms(String moduleName) {
    ServerStatus st = new VASSAL.chat.CgiServerStatus();
    ServerStatus.ModuleSummary[] all = st.getStatus();
    if (all == null) return null;
    List<Row> out = new ArrayList<>();
    for (ServerStatus.ModuleSummary m : all) {
      if (m == null || !moduleName.equals(m.getModuleName())) continue;
      for (Room r : m.getRooms()) {
        if (r == null || r.getName() == null || "Main Room".equals(r.getName())) continue;
        List<String> who = new ArrayList<>();
        for (Player pl : r.getPlayerList()) if (pl != null && pl.getName() != null) who.add(pl.getName());
        out.add(new Row(r.getName(), who));
      }
    }
    out.sort((a, b) -> b.players.size() - a.players.size());
    return out;
  }
}
