package ccue.legacy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.swing.SwingUtilities;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.chat.ChatServerConnection;
import VASSAL.command.Command;

/**
 * "Restore" for a live UE to legacy-module bridge (Mark, 7 Dec 2026: undo past the card draw is v4's biggest flaw;
 * restoring an undone draw is the top priority). Vassal's Undo takes back the undoer's own last command, whatever it
 * revealed. In a room, UE's hidden legacy player hears every command the legacy player sends. When an Undo takes back a
 * command that revealed something (a card drawn from a deck, a deck shuffled, dice rolled), the hidden player plays that
 * same command again to the room at once, with a line in the chat: the draw or the roll stands, as it would at a table.
 * An Undo of anything else (a move, a counter, a card played) is left alone: correcting a slip within a phase is ordinary
 * play.
 *
 * <p>What counts as a reveal is the game's: its legacy module's deck names and chat lines ({@link Reveals}). Only the
 * legacy player's commands are heard here (the room forwards them); the hidden player's own never reach the stack, which
 * matches the undoer's own Undo stack. Every restore is kept in the room's log ({@link V4Live}) so the reader sees it.
 *
 * <p>From CCN UE's V4Restore (0.1.358, 9 Dec 2026), moved to core 21 Dec 2026 for CCA's v4.3 bridge.
 */
public final class V4Restore {
  /** The game's legacy module: what a command it sends revealed. */
  public interface Reveals {
    /** "draw", "dice" (or another word the chat line knows), or null when the command revealed nothing. */
    String reveals(String cmd);
  }

  /** A reveal test from patterns: dice; a card leaving a draw deck or a deck shuffled (draw), unless the command's chat
   *  says the card was played from a hand and no draw (legacy cards keep their last deck's name). */
  public static Reveals patterns(Pattern dice, Pattern draw, Pattern drawn, Pattern played) {
    return cmd -> {
      if (dice != null && dice.matcher(cmd).find()) return "dice";
      if (draw == null || !draw.matcher(cmd).find()) return null;
      if (drawn != null && drawn.matcher(cmd).find()) return "draw";
      return played != null && played.matcher(cmd).find() ? null : "draw";
    };
  }

  final GameModule gm; final V4Live live; final Reveals reveals; final Consumer<String> say;
  final Deque<String> heard = new ArrayDeque<>();
  public int restored;

  /** say: the hidden player's report line ("restored draw 1"), to its parent; may be null. */
  public V4Restore(GameModule gm, V4Live live, Reveals reveals, Consumer<String> say) { this.gm = gm; this.live = live; this.reveals = reveals; this.say = say; }

  public void begin() {
    // registered after Vassal's own decoder and after V4Live: the Undo has been carried out and kept before a restore
    gm.getServer().addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, e -> {
      if (e.getNewValue() instanceof String) { String m = (String) e.getNewValue(); SwingUtilities.invokeLater(() -> hear(m)); }
    });
  }

  /** On the EDT, in the order the room sent them. */
  public void hear(String msg) {
    if (msg.startsWith("UNDO\t") || msg.startsWith("UNDO\u001b")) {
      String undone = heard.isEmpty() ? null : heard.pop();
      String what = undone == null ? null : reveals.reveals(undone);
      if (what != null) restore(undone, what);
      return;
    }
    if (msg.startsWith("SYNC") || msg.startsWith("begin_save")) return;   // a room's own business, never undone by a player
    heard.push(msg);
    while (heard.size() > 500) heard.removeLast();
  }

  void restore(String text, String what) {
    Command c = V4Live.unlog(gm.decode(text));
    if (c == null || c.isNull()) return;
    c.execute();
    gm.getServer().sendToOthers(c);
    live.own(c);
    // the room's chat is the legacy module's, in English like the module itself
    String line = "* UE: " + ("draw".equals(what) ? "an Undo never takes back a card draw: the cards drawn are put back as they were."
                                                  : "an Undo never takes back a dice roll: the roll stands.");
    Command chat = new Chatter.DisplayText(gm.getChatter(), line);
    chat.execute();
    gm.getServer().sendToOthers(chat);
    live.own(chat);
    restored++;
    if (say != null) say.accept("restored " + what + " " + restored);
  }
}
