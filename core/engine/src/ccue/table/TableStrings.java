package ccue.table;

import java.text.MessageFormat;
import java.util.*;
import java.util.function.BiFunction;

/**
 * The Table's words in English: every key the Table window, its refusals and its log lines use. A game copies them
 * into its own translations (tools/i18n), and {@link #t} falls back to these when the game has no text for a key yet.
 */
public final class TableStrings {
  private TableStrings() {}
  public static final Map<String, String> EN;
  static {
    String[][] s = {
      { "table.title", "Table" },
      { "table.players", "At the table" },
      { "table.ready", "Ready" },
      { "table.host", "host" },
      { "table.away", "away" },
      { "table.watching", "watching" },
      { "table.nobody", "nobody (the CiC)" },
      { "table.nobodyCic", "nobody" },
      { "table.layout", "{0} a side" },
      { "table.mode.sole", "one player" },
      { "table.mode.free", "free-form" },
      { "table.mode.sections", "by section" },
      { "table.youAndMe", "You and me" },
      { "table.hostPlays", "I play too" },
      { "table.robotFor", "VarRobot plays {0}" },
      { "table.start", "Start" },
      { "table.startTip", "Starts when every army has a CiC, everyone seated is Ready and everyone runs the same version." },
      { "table.handHost", "Hand over host…" },
      { "table.handHostTo", "Hand the host role to:" },
      { "table.handCards", "Hand over the command cards…" },
      { "table.handCardsTo", "Hand the {0} command cards to:" },
      { "table.takeCic", "Take the CiC seat ({0})" },
      { "table.approveCic", "{0} asks to take the {1} command cards." },
      { "table.approve", "Approve" },
      { "table.decline", "Decline" },
      { "table.waiting", "Waiting for {0}" },
      { "table.cicPending", "Waiting for the opposing CiC to approve {0}" },
      { "table.seatOn", "Who holds {0}?" },
      { "table.askTip", "Click to ask the host for this command" },
      { "table.asked", "asked for {0}" },
      { "table.mineTip", "Yours: click to give it up (at the end of the turn)" },
      { "table.freeTip", "Free: click to take it (at the end of the turn)" },
      { "table.dragTip", "Drag a player here, or click to choose" },
      { "table.close", "Close" },
      { "table.queued", "{0} change(s) at the end of the turn" },
      { "table.block.cic", "{0} has no CiC" },
      { "table.block.ready", "{0} is not Ready" },
      { "table.block.version", "{0} runs version {1}, the host {2}" },
      { "table.refused.unknown", "The host does not know you yet: wait a moment and try again." },
      { "table.refused.started", "The game has started." },
      { "table.refused.bad", "That can't be done." },
      { "table.refused.notFree", "{0} is not free." },
      { "table.refused.notYours", "{0} is not yours." },
      { "table.refused.cicKeeps", "The CiC keeps the command cards during play." },
      { "table.refused.cicHere", "The CiC is here, or has been away less than 3 minutes." },
      { "table.refused.cicAsked", "Someone has already asked for the command cards." },
      { "table.refused.notApprover", "Only the opposing CiC or the host can answer." },
      { "table.refused.hostOnly", "Only the host can do that." },
      { "table.refused.oneArmy", "A player plays one army." },
      { "table.refused.notReady", "Not everyone is ready." },
      { "table.refused.proof", "Your player identity could not be checked." },
      { "table.refused.twice", "You are already at this table from another window." },
      { "table.event.joined", "{0} joined the table" },
      { "table.event.back", "{0} is back ({1})" },
      { "table.event.seated", "{0} holds {1}" },
      { "table.event.watching", "{0} now watches" },
      { "table.event.took", "{0} took {1}" },
      { "table.event.gave_up", "{0} gave up {1}" },
      { "table.event.ready", "{0} is Ready" },
      { "table.event.ready.off", "{0} is not Ready" },
      { "table.event.host", "{0} is the host" },
      { "table.event.started", "The game started" },
      { "table.event.cic_asked", "{1} asks to take the {0} command cards" },
      { "table.event.cic_declined", "{1} may not take the {0} command cards" },
      { "table.event.cic_handover", "The {0} command cards pass from {1} to {2}" },
      { "table.event.cic_return", "{1} is back, on {2} ({0})" },
      { "table.event.robot", "VarRobot plays {0}" },
      { "table.event.robot.off", "VarRobot no longer plays {0}" },
      { "table.event.refused", "{0} was refused: {1}" },
    };
    Map<String, String> m = new LinkedHashMap<>(); for (String[] x : s) m.put(x[0], x[1]);
    EN = Collections.unmodifiableMap(m);
  }
  /** The game's text for a key, else the English here (a lookup that answers the key itself counts as none). */
  public static String t(BiFunction<String, Object[], String> game, String key, Object... args) {
    String g = null; try { g = game == null ? null : game.apply(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key); if (en == null) return key;
    return new MessageFormat(en.replace("'", "''"), Locale.ENGLISH).format(args);
  }
  /** An event's log line in the game's words. */
  public static String line(BiFunction<String, Object[], String> game, TableEvent e) { return t(game, e.key(), e.args.toArray()); }
}
