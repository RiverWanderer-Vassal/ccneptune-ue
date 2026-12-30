package ccue.ui;

import java.text.MessageFormat;
import java.util.*;
import java.util.function.BiFunction;

/**
 * The words of the Start Screen, the About page, Report a game and Update this module (docs/standards.md, "The Start
 * Screen and About", "Report a game", "Update this module"; Mark, 26 Nov 2026), in English. A game copies them into
 * its own translations; {@link #t} falls back to these when the game has no text for a key yet (as SetupStrings).
 */
public final class StartStrings {
  private StartStrings() {}
  public static final Map<String, String> EN;
  static {
    String[][] s = {
      { "start.title", "Start Screen" },
      { "start.back", "‹ Start Screen" },
      { "start.backTip", "Back to the Start Screen: browse, join or open a game, report a game, learn" },
      { "start.toolbar", "Start Screen" },
      { "start.toolbarTip", "The Start Screen: browse scenarios, join or open a game, report a game, learn, About" },
      { "start.backToGame", "Back to the game" },
      { "start.backToGameTip", "Close the Start Screen and carry on with the game" },
      { "start.browse", "Browse scenarios" },   // the Start Screen's first verb (Mark, 30 Dec 2026: "Browse Scenarios", not "New game")
      { "start.browseTip", "Read about the battles, and start one: choose your side and where to play (here, real-time or turn-based)" },
      { "start.report", "Report a game" },
      { "tools.gameReport", "Make a Game Report…" },   // the Tools item (Mark, 30 Dec 2026: "\"Make a Game Report...\"")
      { "tools.gameReportTip", "A report of the open game, one file, several logs of one game joined in play order, or a match" },
      { "start.reportTip", "A report of a finished game, from the open game, one file, several logs of one game joined in play order, or a match" },
      { "start.about", "About…" },
      { "start.aboutTip", "Credits, Find a copy, Licence and Privacy" },
      { "start.startAtBrowser", "Start at the scenario browser next time" },
      { "start.updateLine", "v{0} is available." },
      { "start.updateLink", "Update this module…" },

      { "about.close", "Close" },
      { "about.privacy", "Privacy" },

      { "report.title", "Report a game" },
      { "report.which", "Which game" },
      { "report.open", "The game that is open ({0})" },
      { "picker.wrongType", "Please choose a file ending in {0}." }, { "report.openNone", "The game that is open" },   // greyed out, no explanation (Mark, 30 Nov 2026)
      { "report.one", "One file… (a save or a log)" },
      { "report.chain", "Several logs of one game, in play order" },
      { "report.match", "A match: a game and its return game" },
      { "report.add", "Add logs…" }, { "report.remove", "Remove" }, { "report.up", "↑" }, { "report.down", "↓" },
      { "report.orderNote", "Put in order by the numbers in their names, else by when each was saved. Use the arrows to change it." },
      { "report.choose", "Choose…" },
      { "report.matchFirst", "First game" }, { "report.matchReturn", "Return game" },
      { "report.joined", "These {0} logs join into one game of {1} moves." },
      { "report.repeated", "{0}: {1} repeated moves kept once" },
      { "report.level", "Report" },
      { "report.overview", "Overview" }, { "report.extended", "Extended" }, { "report.full", "Full" },
      { "report.video", "Video" },
      { "report.saveJoined", "Also save the joined log, to replay the whole game in one file" },
      { "report.where", "Saved to {0}" },
      { "report.make", "Make the report" }, { "report.makeVideo", "Make the report and video" }, { "report.cancel", "Cancel" },
      { "report.needTwo", "Add at least two logs to join." },
      { "report.needFile", "Choose a file first." },
      { "report.files", "Vassal saves and logs" },

      { "update.menu", "Update this module…" },
      { "update.title", "Update this module" },
      { "update.have", "You have v{0}. v{1} came out on {2}." },
      { "update.current", "You have v{0}, the newest version." },
      { "update.offline", "The newest version could not be checked just now. Check your connection and try again." },
      { "update.news", "What''s new in v{0}" },
      { "update.how", "The new module replaces this one where Vassal keeps it. This version is kept in a folder called Previous beside it, so you can go back. Games in progress open in the new version." },
      { "update.install", "Download and install ({0})" },
      { "update.later", "Later" }, { "update.close", "Close" },
      { "update.downloading", "Downloading v{0}…" },
      { "update.damaged", "The download was not complete. Nothing was changed. Try again later." },
      { "update.done", "v{0} is installed. Close this module and open it again from Vassal''s library to use it." },
      { "update.beside", "v{0} is saved as {1}. Close this module, then in Vassal''s library choose File › Add Module… and pick that file." },
      { "update.failed", "The update could not be installed: {0}. Nothing was changed." },
      { "update.checkPref", "Check for a new version at start-up" },
    };
    Map<String, String> m = new LinkedHashMap<>();
    for (String[] e : s) m.put(e[0], e[1]);
    EN = Collections.unmodifiableMap(m);
  }

  /** The game's text for key, else the English one, formatted with args. */
  public static String t(BiFunction<String, Object[], String> game, String key, Object... args) {
    String g = null; try { g = game == null ? null : game.apply(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key); if (en == null) return key;
    return new MessageFormat(en, Locale.ENGLISH).format(args);
  }
}
