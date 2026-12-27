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
 * always complete, even if VASSAL is closed without ending the log. On by default (Preferences › CCA Ultimate Edition).
 *
 * VASSAL's logger has no API to start a log on a given file without a file chooser, so this sets the logger's own
 * fields as its "Begin logfile" does (VASSAL 3.8 BasicLogger.beginOutput), with the file chosen here.
 */
final class AutoLog {
  private AutoLog() {}
  static File current;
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
  /** The next free "Game NNN.vlog" in the folder. */
  static File nextFile(File dir) {
    int n = 1;
    String[] names = dir.list();
    if (names != null) for (String s : names) if (s.matches("Game \\d+\\.vlog")) n = Math.max(n, Integer.parseInt(s.replaceAll("\\D", "")) + 1);
    return new File(dir, String.format("Game %03d.vlog", n));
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
      recorder = new ccnepue.results.TimelineRecorder(f.toPath());
      if (onBegin != null) try { onBegin.run(); } catch (RuntimeException ignored) { }
      tellMoved(gm);
      gm.warn(I18n.t("ui.module.autoLog", "Documents/" + ccue.vassal.LogFolders.PARENT + "/" + GAME + "/" + dir.getName() + "/" + f.getName()));
      bl.write();
    } catch (Exception | LinkageError e) {
      current = null;
      if (Boolean.getBoolean("ccnepue.debugLog")) e.printStackTrace();
      gm.warn(I18n.t("ui.module.autoLogFailed", String.valueOf(e.getMessage())));
    }
  }

  /** Save the log after an action, at once, so it is complete whenever the game is closed. */
  static void flushSoon() { flush(); }
  static void flush() {
    GameModule gm = GameModule.getGameModule(); if (gm == null || current == null) return;
    BasicLogger bl = gm.getBasicLogger();
    try {
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; return; }   // the game was closed or another log begun
      if (startState != null) set(bl, "beginningState", gm.decode(startState));
      bl.write();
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
}
