// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import ccnepue.ui.I18n;
import ccnepue.ui.ViewOptions;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Every game is logged without asking: Documents/C&amp;C Ultimate Edition for Vassal/Neptune/&lt;scenario&gt;/Game NNN.vlog, a standard VASSAL log file
 * (open it with File › Load Saved Game to step through it). The file is rewritten after each action, so it is
 * always complete, even if VASSAL is closed without ending the log. On by default (the module's Settings).
 *
 * VASSAL's logger has no API to start a log on a given file without a file chooser, so this sets the logger's own
 * fields as its "Begin logfile" does (VASSAL 3.8 BasicLogger.beginOutput), with the file chosen here.
 */
final class AutoLog {
  private AutoLog() {}
  static File current;
  static { ccue.vassal.GameFiles.log = () -> current; }   // core GameFiles writes .why and .undo beside this log
  /** The game as the log began, encoded: VASSAL's write() appends the moves to its starting state each time it runs, so
   *  a fresh copy is put back before every save (otherwise the moves would be written again and again). */
  private static String startState;
  private static int retries;

  static boolean on() { return ViewOptions.on(ViewOptions.Opt.AUTO_LOG); }

  /** No "Start new logfile?" question at the start of a session while automatic logging is on. */
  static void quietPrompts() {
    try {
      if (on()) { GameModule.getGameModule().getPrefs().setValue("PromptNewLogAtStart", Boolean.FALSE); GameModule.getGameModule().getPrefs().setValue("PromptNewLogEnd", Boolean.FALSE); }
    } catch (RuntimeException ignored) { }
  }

  /** The game's folder name inside Documents/C&amp;C Ultimate Edition for Vassal (core LogFolders), and the folder it had before. */
  static final String GAME = "Neptune", OLD = "CCNepUE Logs";
  /**
   * The logs folder (core standard, Mark 24 Nov 2026): Documents/C&amp;C Ultimate Edition for Vassal/Neptune. The first call
   * in a session moves the old Documents/CCNepUE Logs in (core LogFolders: never overwrites, never deletes).
   */
  static File base() { return ccue.vassal.LogFolders.forGame(GAME, OLD); }
  /** The logs folder for a scenario: &lt;logs folder&gt;/&lt;scenario name&gt;. */
  static File folder(String scenario) {
    String safe = scenario == null ? "Unknown" : scenario.replace("\u2014", "-").replace("\u2013", "-").replaceAll("[\\\\/:*?\"<>|]", "-").trim();
    if (safe.length() > 80) safe = safe.substring(0, 80).trim();
    return new File(base(), safe);
  }
  private static boolean movedTold;
  /** Once a session, after the old folder was moved: say where the games went (and what stayed behind). */
  static void tellMoved(GameModule gm) {
    if (movedTold) return; movedTold = true;
    ccue.vassal.LogFolders.Moved m = ccue.vassal.LogFolders.moved(GAME);
    if (m == null || gm == null) return;
    if (m.any()) gm.warn(I18n.t("ui.log.moved", m.from.getPath(), m.to.getPath()));
    if (!m.left.isEmpty()) gm.warn(I18n.t("ui.log.movedLeft", m.left.size(), m.from.getPath()));
  }
  /** The game's {scenario code, player 1 (TOP), player 2 (BOTTOM), game key} for its log name (set by the module), or null. */
  static java.util.function.Supplier<String[]> names = () -> null;
  /**
   * The game's log (CCN's standard, Mark 16 Nov 2026; core LogNames): "CCNep&lt;code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;key&gt;/" with the
   * log and its companions inside, the key being the same on every player's computer; a later session of the same game
   * goes in the same folder as &lt;name&gt;-2.vlog and so on. Without a key yet: the old "Game NNN/Game NNN.vlog". Earlier logs
   * keep their names and are read as before.
   */
  static File nextFile(File dir) {
    String[] nm = null; try { nm = names.get(); } catch (RuntimeException ignored) { }
    if (nm != null && nm.length > 3 && nm[3] != null && !nm[3].isEmpty()) {
      // a tournament game: the tournament's own name for it, as its forum asks ("NT01-R1-G1-Anna-v-Bob"), with the key
      String name = nm.length > 4 && nm[4] != null ? nm[4] + "-" + nm[3] : ccue.vassal.LogNames.name("CCNep", nm[0], nm[1], nm[2], nm[3]);
      File game = new File(dir, name);
      if (!game.isDirectory() && !game.mkdirs()) return ccue.vassal.LogNames.session(dir, name);
      return ccue.vassal.LogNames.session(game, name);
    }
    int n = 1;
    String[] in = dir.list();
    if (in != null) for (String s : in) if (s.matches("Game \\d+(\\..*)?")) n = Math.max(n, Integer.parseInt(s.replaceAll("\\D", "")) + 1);
    String name = String.format("Game %03d", n);
    File game = new File(dir, name);
    if (!game.isDirectory() && !game.mkdirs()) return new File(dir, name + ".vlog");   // cannot make the folder: beside the others
    return new File(game, name + ".vlog");
  }

  /**
   * A seat that was open when the log was named has been taken (as CCN's): the game's folder and files take the player's
   * name. Only "Open" is replaced; a name already given is never changed.
   */
  static void fillOpen() {
    File cur = current; if (cur == null) return;
    String[] nm; try { nm = names.get(); } catch (RuntimeException e) { return; }
    if (nm == null || nm.length < 4 || nm[3] == null || nm[3].isEmpty()) return;
    File dir = cur.getParentFile(); if (dir == null) return;
    String have = dir.getName(), p1 = nm[1], p2 = nm[2];
    if (have.equals(ccue.vassal.LogNames.name("CCNep", nm[0], p1, p2, nm[3])) || !have.contains("Open")) return;
    String to = null;
    for (String[] c : new String[][] { { "Open", p2 }, { p1, "Open" }, { "Open", "Open" } })
      if (have.equals(ccue.vassal.LogNames.name("CCNep", nm[0], c[0], c[1], nm[3])))
        to = ccue.vassal.LogNames.name("CCNep", nm[0], "Open".equals(c[0]) ? p1 : c[0], "Open".equals(c[1]) ? p2 : c[1], nm[3]);
    if (to == null || to.equals(have)) return;
    File newDir = new File(dir.getParentFile(), to);
    if (newDir.exists()) return;
    GameModule gm = GameModule.getGameModule(); BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      java.nio.file.Files.move(dir.toPath(), newDir.toPath());
      File[] fs = newDir.listFiles();
      if (fs != null) for (File f : fs) if (f.getName().startsWith(have)) f.renameTo(new File(newDir, to + f.getName().substring(have.length())));
      String cn = cur.getName();
      File moved = new File(newDir, cn.startsWith(have) ? to + cn.substring(have.length()) : cn);
      current = moved;
      if (bl != null) set(bl, "outputFile", moved);
      if (gm != null) gm.setGameFile(moved.getName(), GameModule.GameFileMode.LOGGING_GAME);
      if (recorder != null) recorder = new ccnepue.results.TimelineRecorder(moved.toPath());
      ccue.vassal.ChatLog.moveTo(ccue.vassal.LogNames.beside(moved, " chat.txt").toPath());   // the chat file was renamed with the folder
    } catch (Exception ignored) { /* stays under its first name */ }
  }

  /** Start logging this game (a new game, or a saved game opened to continue it). Not while a log is being replayed. */
  /** The game's timeline and seats beside the log (results recording, cc-ue-core docs/results.md), or null. */
  static ccnepue.results.TimelineRecorder recorder;
  /** Called when a log file begins (results recording). */
  static Runnable onBegin;
  static void begin(String scenario) {
    if (Boolean.getBoolean("ccnepue.debugLog")) System.err.println("AUTOLOG begin on=" + on() + " scen=" + scenario);
    if (!on()) return;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    BasicLogger bl = gm.getBasicLogger();
    if (Boolean.getBoolean("ccnepue.debugLog")) System.err.println("AUTOLOG logger=" + bl + " logging=" + (bl != null && bl.isLogging()) + " replaying=" + (bl != null && bl.isReplaying()));
    if (bl == null || bl.isLogging() || bl.isReplaying()) return;
    try {
      File dir = folder(scenario);
      if (!dir.isDirectory() && !dir.mkdirs()) return;
      File f = nextFile(dir);
      VASSAL.command.Command start = gm.getGameState().isGameStarted() ? gm.getGameState().getRestoreCommand() : null;
      if (start == null) {   // a saved game still loading: try again when it has finished
        if (retries++ < 20) { javax.swing.Timer t = new javax.swing.Timer(500, e -> begin(scenario)); t.setRepeats(false); t.start(); }
        return;
      }
      retries = 0;
      set(bl, "outputFile", f);
      ((List<?>) get(bl, "logOutput")).clear();
      set(bl, "nextUndo", -1);
      startState = gm.encode(start);
      set(bl, "beginningState", start);
      set(bl, "dontUndoPast", 0);
      action(bl, "undoAction", false);
      action(bl, "endLogAction", false);   // the log ends and is saved by itself; no "save the log?" question on closing
      action(bl, "newLogAction", false);
      gm.setGameFile(f.getName(), GameModule.GameFileMode.LOGGING_GAME);
      Object prompt = gm.getPrefs().getValue("promptLogComment");
      try { gm.getPrefs().setValue("promptLogComment", Boolean.FALSE); } catch (RuntimeException ignored) { }
      set(bl, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      try { if (prompt != null) gm.getPrefs().setValue("promptLogComment", prompt); } catch (RuntimeException ignored) { }
      current = f;
      ccue.vassal.GameFiles.newGame();
      ccue.vassal.ChatLog.saveTo(ccue.vassal.LogNames.beside(f, " chat.txt").toPath());   // the chat, indexed, saved beside the log as it goes (core ChatLog)
      recorder = new ccnepue.results.TimelineRecorder(f.toPath());
      if (onBegin != null) try { onBegin.run(); } catch (RuntimeException ignored) { }
      tellMoved(gm);
      gm.warn(I18n.t("ui.module.autoLog", "Documents/" + ccue.vassal.LogFolders.PARENT + "/" + GAME + "/" + dir.getName() + "/" + (f.getParentFile().equals(dir) ? "" : f.getParentFile().getName() + "/") + f.getName()));
      bl.write();
    } catch (Exception | LinkageError e) {
      current = null;
      if (Boolean.getBoolean("ccnepue.debugLog")) e.printStackTrace();
      gm.warn(I18n.t("ui.module.autoLogFailed", String.valueOf(e.getMessage())));
    }
  }

  /** This game's log is finished (a restart): the next game is logged in a file of its own. */
  static void end() {
    File f = current;
    if (f == null) return;
    flush();
    GameModule gm = GameModule.getGameModule();
    BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      if (bl != null && f.equals(get(bl, "outputFile"))) {
        ((List<?>) get(bl, "logOutput")).clear();
        set(bl, "outputFile", null); set(bl, "beginningState", null); set(bl, "nextUndo", -1);
        action(bl, "newLogAction", true);
      }
    } catch (Exception ignored) { }
    current = null; startState = null; recorder = null;
  }

  /**
   * Save the log after an action: once the actions pause (1.5 s), not after every one, since VASSAL rewrites and
   * compresses the whole log each time (the responsiveness benchmark, 22 Nov 2026: about a sixth of the screen's
   * thread late in an 8-player game). That write is now made in the background (core LogSaver, v0.45.1). The game's
   * end, a save, a photo, a report and the game closing write at once.
   */
  static void flushSoon() {
    CCNepUEModule m = CCNepUEModule.getInstance();
    if (FLUSH_PAUSE_MS <= 0 || m != null && m.game != null && m.game.phase() == ccnepue.engine.Game.Phase.OVER) { flush(); return; }
    if (!javax.swing.SwingUtilities.isEventDispatchThread()) { javax.swing.SwingUtilities.invokeLater(AutoLog::flushSoon); return; }
    if (pending == null) { pending = new javax.swing.Timer(FLUSH_PAUSE_MS, e -> flush(true)); pending.setRepeats(false); }
    pending.restart();
  }
  static final int FLUSH_PAUSE_MS = Integer.getInteger("ccnepue.logPauseMs", 1500);
  private static javax.swing.Timer pending;
  /** Write the log now: the game's end, a save, a photo, a report, the game closing. */
  static void flush() { flush(false); }
  /**
   * Write the log; in the background after a pause in play (core LogSaver, v0.45.1: VASSAL compresses the whole log
   * each time, and that now happens off the screen's thread), at once otherwise.
   */
  static void flush(boolean background) {
    if (pending != null) pending.stop();
    GameModule gm = GameModule.getGameModule(); if (gm == null || current == null) return;
    BasicLogger bl = gm.getBasicLogger();
    try {
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; ccue.vassal.ChatLog.saveTo(null); return; }   // the game was closed or another log begun
      fillOpen(); if (current == null) return;
      if (startState != null) { VASSAL.command.Command b = gm.decode(startState); b.append(CCNepUEModule.timesAll()); set(bl, "beginningState", b); }   // with the game's times as they are now (core GameTimes)
      // a finished game's files are the ones players share: VASSAL's roster lines carry each player's password, so
      // they are replaced with the side taken (core RosterScrub, v0.13.0). Never while the game is in progress.
      final File f = current;
      Runnable scrub = () -> {
        CCNepUEModule m = CCNepUEModule.getInstance();
        try { if (m != null && m.game != null && m.game.phase() == ccnepue.engine.Game.Phase.OVER) ccue.vassal.RosterScrub.scrubFile(f); } catch (java.io.IOException ignored) { }
      };
      if (background) ccue.vassal.LogSaver.write(bl, scrub, e -> { if (Boolean.getBoolean("ccnepue.debugLog")) e.printStackTrace(); });
      else { ccue.vassal.LogSaver.writeNow(bl); scrub.run(); }
    } catch (Exception e) { /* try again after the next action */ }
  }

  private static Field field(String n) throws NoSuchFieldException {   // through core's one door to Vassal's internals (v0.91.0)
    Field f = ccue.vassal.VassalHooks.field("VASSAL.build.module.BasicLogger", n);
    if (f == null) throw new NoSuchFieldException(n);
    return f;
  }
  private static void set(BasicLogger bl, String n, Object v) throws Exception { field(n).set(bl, v); }
  private static Object get(BasicLogger bl, String n) throws Exception { return field(n).get(bl); }
  private static void action(BasicLogger bl, String n, boolean on) throws Exception { Object a = get(bl, n); if (a instanceof javax.swing.Action) ((javax.swing.Action) a).setEnabled(on); }

  /** An undo: the steps it takes back are written beside the log ("Game NNN.undo", for debugging) and taken out of the
   *  VASSAL log, so stepping through the log shows the game as finally played (as CCA and CCN UE). */
  static void undone(int at, List<String> actions) {
    if (actions.isEmpty()) return;
    ccue.vassal.GameFiles.undone(at, actions, null);   // core GameFiles: the .undo file, and the computer's reasons for those steps marked undone
    dropFromLog(actions.size());
  }
  /** Take the last n game steps out of the VASSAL log being written (other entries, e.g. chat, stay). */
  @SuppressWarnings("unchecked")
  static void dropFromLog(int n) {
    GameModule gm = GameModule.getGameModule(); if (gm == null || n <= 0) return;
    BasicLogger bl = gm.getBasicLogger(); if (bl == null) return;
    try {
      List<VASSAL.command.Command> out = (List<VASSAL.command.Command>) get(bl, "logOutput");
      for (int i = out.size() - 1; i >= 0 && n > 0; i--) if (out.get(i) instanceof CCNepUEModule.ActionCmd) { out.remove(i); n--; }
      set(bl, "nextUndo", -1);
    } catch (Exception ignored) { }
  }
}
