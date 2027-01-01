package ccue.vassal;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every place a UE module reaches past Vassal's public API, in one class (docs/vassal-compat.md; Mark, 8 Dec 2026:
 * "how likely is it that all our CCUE custom code will need re-fixing across future vassal 3.x developments?").
 *
 * <p><b>Rules.</b> A module never calls {@code getDeclaredField}/{@code setAccessible} on a Vassal class itself: it asks
 * here. Nothing here throws: a member Vassal renamed or removed gives null or false, is written once to Vassal's
 * errorLog as {@code UE hook failed: <hook> (...)}, and the module carries on without that nicety. Classes are named as
 * strings, so a class Vassal moves cannot stop the module's own classes from linking. {@link #KNOWN} lists every member
 * so {@code tools/vassal-compat} can check a new Vassal before players get it ({@link #missing}).</p>
 */
public final class VassalHooks {
  private VassalHooks() { }

  private static final Logger LOG = LoggerFactory.getLogger(VassalHooks.class);

  /**
   * Every non-public Vassal member the UE modules use: class, "field" or "method", name, who uses it and what is lost
   * if it goes. Add a row before using a new one. Checked on each Vassal by {@link #missing} (tools/vassal-compat).
   */
  public static final String[][] KNOWN = {
    { "VASSAL.build.module.BasicLogger", "field", "outputFile", "LogSaver, games' AutoLog: log autosave and naming" },
    { "VASSAL.build.module.BasicLogger", "field", "logOutput", "LogSaver, AutoLog: log autosave" },
    { "VASSAL.build.module.BasicLogger", "field", "beginningState", "LogSaver, AutoLog, CCN replay: log autosave" },
    { "VASSAL.build.module.BasicLogger", "field", "metadata", "LogSaver, AutoLog: log comments" },
    { "VASSAL.build.module.BasicLogger", "field", "nextUndo", "AutoLog, CCN: Back and Reset" },
    { "VASSAL.build.module.BasicLogger", "field", "dontUndoPast", "AutoLog, CCN: Back and Reset" },
    { "VASSAL.build.module.BasicLogger", "field", "logInput", "CCN: replay step" },
    { "VASSAL.build.module.BasicLogger", "field", "nextInput", "CCN: replay step" },
    { "VASSAL.build.module.BasicLogger", "field", "undoAction", "CCN: undo button state" },
    { "VASSAL.build.module.BasicLogger", "field", "stepAction", "AutoLog: replay step button" },
    { "VASSAL.build.module.Chatter", "field", "conversationPane", "games' TestReports: chat text in a report" },
    { "VASSAL.chat.ServerAddressBook", "method", "getCurrentServerProperties", "CCA, CCSB Lobby: which server" },
    { "VASSAL.chat.ui.ChatServerControls", "field", "splitPane", "all games: chat placement" },
    { "VASSAL.chat.ui.ChatServerControls", "field", "launch", "CCA, CCN: Server button" },
    { "VASSAL.chat.peer2peer.P2PClient", "field", "ppm", "CCA, CCSB Lobby, CCN OnlineTable: direct games" },
    { "VASSAL.build.module.PlayerRoster", "field", "retireButton", "core TableLink, all games: hide Retire" },
    { "VASSAL.build.module.PlayerRoster", "method", "fireSideChange", "CCN V4Play: v4 seat names" },
    { "VASSAL.build.module.GameState", "method", "saveString", "IssueReporter: save attached to a report" },
    { "VASSAL.build.GameModule", "field", "logger", "CCA OwnLogger: the module's own logger in Vassal's place" },
    { "VASSAL.counters.Obscurable", "field", "obscuredBy", "CCN: hidden pieces' owner" },
    { "VASSAL.build.GameModule", "field", "wizardSupport", "all games: Vassal's first-run wizard skipped" },
    { "VASSAL.build.GameModule", "field", "RNG", "CCN V4Play: v4 dice (a final field: see docs/vassal-compat.md)" },
    { "VASSAL.preferences.Prefs", "field", "storedValues", "CCA, CCN, CCSB: preference clean-up" },
    { "VASSAL.counters.Decorator", "method", "getKeyCommands", "CCN V4Play: v4 piece menus" },
    { "VASSAL.tools.DataArchive", "field", "soundCache", "CCN V4Play: v4 sounds" },
  };

  private static final Map<String, String> FAILED = Collections.synchronizedMap(new LinkedHashMap<>());

  /** The class Vassal calls {@code name}, or null (reported once). */
  public static Class<?> type(String name) {
    try { return Class.forName(name, false, VassalHooks.class.getClassLoader()); }
    catch (ClassNotFoundException | LinkageError | RuntimeException e) { report(name, e); return null; }
  }

  /** {@code cls}'s field {@code name}, made accessible, or null (reported once). Looks in its superclasses too. */
  public static Field field(String cls, String name) {
    Class<?> c = type(cls);
    for (Class<?> k = c; k != null; k = k.getSuperclass()) {
      try { Field f = k.getDeclaredField(name); f.setAccessible(true); return f; }
      catch (NoSuchFieldException e) { /* superclass */ }
      catch (RuntimeException | LinkageError e) { report(cls + "." + name, e); return null; }
    }
    if (c != null) report(cls + "." + name, new NoSuchFieldException(name));
    return null;
  }

  /** The value of {@code target}'s Vassal field {@code cls.name} (static when {@code target} is null), or null. */
  public static Object get(Object target, String cls, String name) {
    Field f = field(cls, name);
    if (f == null) return null;
    try { return f.get(target); }
    catch (IllegalAccessException | RuntimeException | LinkageError e) { report(cls + "." + name, e); return null; }
  }

  /** Sets {@code target}'s Vassal field {@code cls.name}; false when it could not (reported once). Never use it on a
   *  final field: Java 26 warns and a later Java refuses (JEP 500). */
  public static boolean set(Object target, String cls, String name, Object value) {
    Field f = field(cls, name);
    if (f == null) return false;
    if (java.lang.reflect.Modifier.isFinal(f.getModifiers())) report(cls + "." + name, new IllegalAccessException("final field"));
    try {
      if (f.getType() == int.class && value instanceof Integer) f.setInt(target, (Integer) value); else f.set(target, value);
      return true;
    } catch (IllegalAccessException | RuntimeException | LinkageError e) { report(cls + "." + name, e); return false; }
  }

  /** {@code cls}'s method {@code name(types)}, made accessible, or null (reported once). Looks in superclasses too. */
  public static Method method(String cls, String name, Class<?>... types) {
    Class<?> c = type(cls);
    for (Class<?> k = c; k != null; k = k.getSuperclass()) {
      try { Method m = k.getDeclaredMethod(name, types); m.setAccessible(true); return m; }
      catch (NoSuchMethodException e) { /* superclass */ }
      catch (RuntimeException | LinkageError e) { report(cls + "." + name, e); return null; }
    }
    if (c != null) report(cls + "." + name, new NoSuchMethodException(name));
    return null;
  }

  /** Calls {@code target}'s Vassal method {@code cls.name(types)} with {@code args}; null when it could not (or the
   *  method returned null). An exception the method itself throws is reported and gives null too. */
  public static Object call(Object target, String cls, String name, Class<?>[] types, Object... args) {
    Method m = method(cls, name, types);
    if (m == null) return null;
    try { return m.invoke(target, args); }
    catch (java.lang.reflect.InvocationTargetException e) { report(cls + "." + name, e.getCause() != null ? e.getCause() : e); return null; }
    catch (IllegalAccessException | RuntimeException | LinkageError e) { report(cls + "." + name, e); return null; }
  }

  // ---- the hooks more than one module uses, named for what they give ----

  /** Vassal's chat text pane ({@code Chatter.conversationPane}), or null. */
  public static javax.swing.JTextPane chatPane(Object chatter) {
    Object o = get(chatter, "VASSAL.build.module.Chatter", "conversationPane");
    return o instanceof javax.swing.JTextPane ? (javax.swing.JTextPane) o : null;
  }
  /** The server controls' split pane ({@code ChatServerControls.splitPane}, a {@code javax.swing.JSplitPane}), or null. */
  public static javax.swing.JSplitPane chatSplit(Object controls) {
    Object o = get(controls, "VASSAL.chat.ui.ChatServerControls", "splitPane");
    return o instanceof javax.swing.JSplitPane ? (javax.swing.JSplitPane) o : null;
  }
  /** The server controls' Server button ({@code ChatServerControls.launch}), or null. */
  public static javax.swing.JButton chatLaunch(Object controls) {
    Object o = get(controls, "VASSAL.chat.ui.ChatServerControls", "launch");
    return o instanceof javax.swing.JButton ? (javax.swing.JButton) o : null;
  }
  /** The roster's Retire button ({@code PlayerRoster.retireButton}), or null. */
  public static javax.swing.AbstractButton retireButton(Object roster) {
    Object o = get(roster, "VASSAL.build.module.PlayerRoster", "retireButton");
    return o instanceof javax.swing.AbstractButton ? (javax.swing.AbstractButton) o : null;
  }
  /** The module's first-run wizard ({@code GameModule.wizardSupport}), or null. */
  public static Object wizardSupport(Object module) { return get(module, "VASSAL.build.GameModule", "wizardSupport"); }
  /** The preferences as stored on disk ({@code Prefs.storedValues}), or null. */
  public static java.util.Properties storedPrefs(Object prefs) {
    Object o = get(prefs, "VASSAL.preferences.Prefs", "storedValues");
    return o instanceof java.util.Properties ? (java.util.Properties) o : null;
  }
  /** The chosen server's properties ({@code ServerAddressBook.getCurrentServerProperties()}), or null. */
  public static java.util.Properties serverProperties(Object book) {
    Object o = call(book, "VASSAL.chat.ServerAddressBook", "getCurrentServerProperties", new Class<?>[0]);
    return o instanceof java.util.Properties ? (java.util.Properties) o : null;
  }
  /** A direct (peer-to-peer) client's pending peer manager ({@code P2PClient.ppm}), or null. */
  public static Object pendingPeers(Object client) { return get(client, "VASSAL.chat.peer2peer.P2PClient", "ppm"); }
  /** The game as Save Game writes it ({@code GameState.saveString()}), without marking it saved; null when it could not. */
  public static String saveString(Object gameState) {
    Object o = call(gameState, "VASSAL.build.module.GameState", "saveString", new Class<?>[0]);
    return o instanceof String ? (String) o : null;
  }

  // ---- safety net and checks ----

  /** Runs {@code step} of the module's start-up; anything it throws is reported once as {@code what} and loading goes
   *  on. Errors the JVM cannot recover from (out of memory) still propagate. */
  public static void guard(String what, Runnable step) {
    try { step.run(); }
    catch (VirtualMachineError e) { throw e; }
    catch (Throwable e) { report(what, e); }
  }

  /** Writes {@code hook}'s first failure to Vassal's errorLog (WARN, never a bug dialog) and remembers it. */
  public static void report(String hook, Throwable e) {
    if (FAILED.putIfAbsent(hook, String.valueOf(e)) != null) return;
    try { LOG.warn("UE hook failed: {} ({})", hook, e.toString()); } catch (RuntimeException | LinkageError ignored) { }
  }

  /** The hooks that have failed in this run, with why. */
  public static Map<String, String> failures() { synchronized (FAILED) { return new LinkedHashMap<>(FAILED); } }

  /** Each {@link #KNOWN} member this Vassal does not have, as "Class.member (users)"; empty when all are there. Does not
   *  record failures. */
  public static List<String> missing() {
    List<String> out = new ArrayList<>();
    for (String[] k : KNOWN) {
      boolean found = false;
      try {
        Class<?> c = Class.forName(k[0], false, VassalHooks.class.getClassLoader());
        for (Class<?> x = c; x != null && !found; x = x.getSuperclass()) {
          if ("field".equals(k[1])) { for (Field f : x.getDeclaredFields()) if (f.getName().equals(k[2])) found = true; }
          else { for (Method m : x.getDeclaredMethods()) if (m.getName().equals(k[2])) found = true; }
        }
      } catch (ClassNotFoundException | LinkageError | RuntimeException e) { found = false; }
      if (!found) out.add(k[0] + "." + k[2] + " (" + k[3] + ")");
    }
    return out;
  }

  /** Each {@link #KNOWN} field that is final in this Vassal and that a module writes (only GameModule.RNG today). */
  public static List<String> finalWrites() {
    List<String> out = new ArrayList<>();
    for (String[] k : KNOWN) {
      if (!"field".equals(k[1]) || !k[3].contains("final field")) continue;
      try {
        Field f = Class.forName(k[0], false, VassalHooks.class.getClassLoader()).getDeclaredField(k[2]);
        if (java.lang.reflect.Modifier.isFinal(f.getModifiers())) out.add(k[0] + "." + k[2]);
      } catch (ReflectiveOperationException | LinkageError | RuntimeException e) { /* missing() says so */ }
    }
    return out;
  }
}
