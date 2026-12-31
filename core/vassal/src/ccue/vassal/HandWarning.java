package ccue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import java.awt.Component;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JDialog;
import javax.swing.JOptionPane;

/**
 * A warning about a hidden hand that a player must not miss (docs/fair-play.md rule 13; Mark, 31 Dec 2026: "the warning
 * needs to be a popup as well as to the log"): a window of its own that does not stop the game, and a line in the game's
 * log. It says what happened and accuses nobody. On the event thread.
 */
public final class HandWarning {
  private HandWarning() {}
  private static final Logger LOG = Logger.getLogger(HandWarning.class.getName());

  /** The window alone (when the game's own battle log already has the line). */
  public static JDialog window(Component near, String title, String text) {
    JOptionPane p = new JOptionPane("<html><body style='width:320px'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>", JOptionPane.WARNING_MESSAGE);
    JDialog d = p.createDialog(near, title); d.setModal(false); d.setVisible(true);
    return d;
  }

  /** A line for both players: shown in the chat here and at the other computer, and kept in the Vassal log. */
  public static void line(String text) {
    try {
      GameModule gm = GameModule.getGameModule(); Chatter c = gm == null ? null : gm.getChatter(); if (c == null) return;
      Chatter.DisplayText say = new Chatter.DisplayText(c, "⚠ " + text); say.execute(); gm.sendAndLog(say);
    } catch (RuntimeException e) { LOG.log(Level.INFO, "hand warning not logged", e); }
  }
}
