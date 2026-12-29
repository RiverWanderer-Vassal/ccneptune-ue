package ccue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.GameState;
import VASSAL.build.module.metadata.SaveMetaData;
import VASSAL.command.Command;
import VASSAL.tools.io.ZipWriter;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javax.swing.Action;
import javax.swing.SwingUtilities;

/**
 * VASSAL's log, written as {@code BasicLogger.write()} writes it, but with the slow part (compressing the whole log and
 * writing the file) on a background thread (docs/standards.md, "Use every core; nothing slow on the event thread";
 * Mark, 24 Nov 2026). The responsiveness benchmark found that write at about a sixth of the event thread's time late in
 * an 8-player game, since VASSAL rewrites and compresses the whole log after every step.
 *
 * <p>On the event thread, {@link #write} does what VASSAL does in memory (the log commands appended to the beginning
 * state, encoded to text); a single writer thread compresses that text into a file beside the log and the event thread
 * then puts it in place with a rename, so the log on disk is always whole. When several writes are asked for while one
 * is running, only the newest is written. A write that would land after a newer one (ours, or VASSAL's own) is dropped.
 * {@link #writeNow} writes at once, on the calling thread, for the moments that must be on disk straight away (the game
 * over, a save, the game closing). On the JVM's exit, a write under way is given a few seconds to finish.
 *
 * <p>A background write does not tell VASSAL's Module Manager about the file (v0.73.1; Mark's iMac, 2-3 Dec 2026):
 * VASSAL's {@code ModuleManagerUpdateHelper.sendGameUpdate} starts a whole new Java process
 * ({@code ModuleManager --update-game <log>}) each time, so one per action meant a new JVM every 1 to 3 seconds all
 * game (484 in one MD15 game), which slowed the game and took memory on an older Mac. The Module Manager only lists
 * the file, so it is told when the log is written at once: {@link #writeNow} goes through VASSAL's own write, which
 * tells it, at the game's end, a save, a report and the game closing. The log itself is still written after every
 * action, as before.
 *
 * <p>Games: call {@code LogSaver.write(bl, after, failed)} where they called {@code bl.write()} after each step, and
 * {@code LogSaver.writeNow(bl)} where the file must be complete before going on.
 */
public final class LogSaver {
  private LogSaver() { }

  private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "ue-log-writer");
    t.setDaemon(true);
    t.setPriority(Thread.NORM_PRIORITY - 1);
    return t;
  });
  static {
    try {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        WRITER.shutdown();
        try { WRITER.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
      }, "ue-log-writer exit"));
    } catch (IllegalStateException alreadyExiting) { /* nothing to wait for */ }
  }
  /** The number of writes asked for; the newest wins. */
  private static final AtomicLong asked = new AtomicLong();
  /** The newest write put in place (event thread). */
  private static long placed;
  /** The file as our last write left it: anything else there now was written by someone else (event thread). */
  private static Stamp ours;
  /** Off with -Dccue.logInBackground=false: every write is made at once, as VASSAL does. */
  static boolean background = !"false".equals(System.getProperty("ccue.logInBackground"));

  /**
   * Writes the log in the background. Call on the event thread. {@code after} runs on the event thread once the file is
   * in place (not if a newer write took its place); {@code failed} gets the error if the file could not be written
   * (printed when null). A log with nothing in it yet is not written, as in VASSAL.
   */
  @SuppressWarnings("unchecked")
  public static void write(BasicLogger bl, Runnable after, Consumer<Exception> failed) throws Exception {
    if (!background) { writeNow(bl); if (after != null) after.run(); return; }   // as before
    List<Command> out = (List<Command>) get(bl, "logOutput");
    if (out.isEmpty()) { enable(bl, "endLogAction", false); return; }
    File file = (File) get(bl, "outputFile");
    if (file == null) return;
    // the same steps as BasicLogger.write(), in memory, here
    Command log = (Command) get(bl, "beginningState");
    List<Command> in = (List<Command>) get(bl, "logInput");
    Action step = (Action) get(bl, "stepAction");
    keepWhole(out);
    try { for (Command c : out) log.append(new BasicLogger.LogCommand(c, in, step)); }
    finally { keepWhole(out); }
    String text = GameModule.getGameModule().encode(log);
    SaveMetaData meta = (SaveMetaData) get(bl, "metadata");
    long n = asked.incrementAndGet();
    Stamp before = Stamp.of(file);
    WRITER.execute(() -> {
      if (asked.get() != n) return;   // a newer write is waiting: it will be written instead
      // a file of its own for each write: two writes never share one (CCN MD15, Mark, 1 Dec 2026 [t1.2.5]: two quick
      // undos; the first write's stale check deleted the shared file while the second was still writing it)
      File tmp = tmpFor(file, n);
      try {
        compress(tmp, text, meta);
        SwingUtilities.invokeLater(() -> place(bl, file, tmp, n, before, after, failed));
      } catch (Exception e) {
        tmp.delete();
        SwingUtilities.invokeLater(() -> fail(failed, e));
      }
    });
  }

  /** Writes the log now, on the calling thread (the event thread), as {@code BasicLogger.write()}; any background write
   *  still on its way is dropped. */
  public static void writeNow(BasicLogger bl) throws Exception { writeNow(bl, bl::write); }
  /** {@link #writeNow(BasicLogger)} with the game's own way of writing (CCN: a copy when the file is held open). */
  @SuppressWarnings("unchecked")
  public static void writeNow(BasicLogger bl, Write how) throws Exception {
    placed = asked.incrementAndGet();
    List<Command> out;
    try { out = (List<Command>) get(bl, "logOutput"); } catch (Exception e) { out = null; }
    if (out != null) keepWhole(out);
    try { how.run(); } finally { if (out != null) keepWhole(out); }
    try { ours = Stamp.of((File) get(bl, "outputFile")); } catch (Exception ignored) { ours = null; }
  }
  /** A way of writing the log now. */
  public interface Write { void run() throws Exception; }

  /**
   * Each logged command's parts, as first seen (event thread). VASSAL's {@code BasicLogger.LogCommand} takes a logged
   * command's subcommands into log steps of their own and then strips them from the original ({@code
   * stripSubCommands}). VASSAL writes a log once, at its end, so that never mattered there; the UE modules write it after
   * every step, so from the second write on a logged compound reached the file as its first command alone (CCSB, 29 Dec
   * 2026: a Back, its version, text and state in one command, was saved as the version line alone, and the log kept the
   * step taken back; seat changes lost their roster Add and seat record). Every write now puts each command's parts
   * back before it is wrapped, and again after, so the commands in the log stay whole in memory too.
   */
  private static Map<Command, Command[]> parts = new IdentityHashMap<>();
  /** Notes the parts of any command not seen before, and puts back the parts of every command in {@code out}, at every
   *  depth. Commands no longer in the log are forgotten. */
  static void keepWhole(List<Command> out) {
    Map<Command, Command[]> next = new IdentityHashMap<>();
    for (Command c : out) keep(c, next);
    parts = next;
    for (Command c : out) restore(c, next);
  }
  private static void keep(Command c, Map<Command, Command[]> next) {
    if (c == null || next.containsKey(c)) return;
    Command[] s = parts.get(c);
    if (s == null) s = c.getSubCommands();
    next.put(c, s);
    for (Command x : s) keep(x, next);
  }
  private static void restore(Command c, Map<Command, Command[]> kept) {
    Command[] s = kept.get(c);
    if (s == null) return;
    Command[] now = c.getSubCommands();
    if (!java.util.Arrays.equals(now, s)) { c.stripSubCommands(); for (Command x : s) c.append(x); }
    for (Command x : s) restore(x, kept);
  }

  /** Waits (up to {@code ms}) until no background write is under way; for tests and the benchmark. */
  public static boolean idle(long ms) {
    try { return WRITER.submit(() -> { }).get(ms, TimeUnit.MILLISECONDS) == null; } catch (Exception e) { return false; }
  }

  private static void compress(File tmp, String text, SaveMetaData meta) throws IOException {
    try (ZipWriter zw = new ZipWriter(tmp)) {
      try (OutputStream out = GameState.compressSavedGame(new BufferedOutputStream(zw.write(GameState.SAVEFILE_ZIP_ENTRY)))) {
        out.write(text.getBytes(StandardCharsets.UTF_8));
      }
      if (meta != null) meta.save(zw);
    }
  }

  private static void place(BasicLogger bl, File file, File tmp, long n, Stamp before, Runnable after, Consumer<Exception> failed) {
    try {
      Stamp now = Stamp.of(file);
      // a newer write was put in place first, or someone else (VASSAL itself, writeNow) wrote the file since we read it
      boolean stale = n <= placed || !(now.equals(before) || now.equals(ours));
      Object current = get(bl, "outputFile");
      if (stale || !file.equals(current)) { tmp.delete(); return; }
      move(tmp, file);
      placed = n; ours = Stamp.of(file);
      sweep(file, n);
      GameModule gm = GameModule.getGameModule();
      if (gm != null) gm.getGameState().setModified(false);
      enable(bl, "undoAction", false);
      // no ModuleManagerUpdateHelper.sendGameUpdate(file) here: a new Java process each time (see the class note)
      enable(bl, "endLogAction", false);
      if (after != null) after.run();
    } catch (Exception e) {
      tmp.delete();
      fail(failed, e);
    }
  }

  /** The hidden file write {@code n} is compressed into, beside the log. */
  static File tmpFor(File file, long n) { return new File(file.getParentFile(), "." + file.getName() + "." + n + ".saving"); }
  /** Removes older writes' hidden files left beside the log (a write dropped as stale, or a crash), and the shared name
   *  earlier builds used; never a newer write's, which may still be under way. */
  static void sweep(File file, long n) {
    File dir = file.getParentFile(); String pre = "." + file.getName() + ".";
    File[] fs = dir == null ? null : dir.listFiles((d, name) -> name.startsWith(pre) && name.endsWith(".saving"));
    if (fs == null) return;
    for (File f : fs) {
      String name = f.getName(); int end = name.length() - ".saving".length();
      long k;
      if (name.equals("." + file.getName() + ".saving")) k = -1;   // the shared name of earlier builds
      else if (end <= pre.length()) continue;
      else try { k = Long.parseLong(name.substring(pre.length(), end)); } catch (NumberFormatException e) { continue; }
      if (k < n) f.delete();
    }
  }
  /** The new file in place of the old: a rename where the system allows, else a copy (a file held open on Windows). */
  static void move(File tmp, File file) throws IOException {
    try { Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); return; }
    catch (IOException | UnsupportedOperationException atomicRefused) { /* try a plain move */ }
    try { Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING); return; }
    catch (IOException locked) { /* try a copy */ }
    try { Files.copy(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING); } finally { tmp.delete(); }
  }

  private static void fail(Consumer<Exception> failed, Exception e) { if (failed != null) failed.accept(e); else e.printStackTrace(); }

  /** A file's size and time, to tell whether someone else wrote it. */
  static final class Stamp {
    final long time, length;
    Stamp(long time, long length) { this.time = time; this.length = length; }
    static Stamp of(File f) { return f == null || !f.exists() ? new Stamp(0, -1) : new Stamp(f.lastModified(), f.length()); }
    @Override public boolean equals(Object o) { return o instanceof Stamp && ((Stamp) o).time == time && ((Stamp) o).length == length; }
    @Override public int hashCode() { return Long.hashCode(time) * 31 + Long.hashCode(length); }
  }

  private static Object get(BasicLogger bl, String name) throws Exception { return field(name).get(bl); }
  /** BasicLogger's {@code name} through core's one door to Vassal's internals (VassalHooks, docs/vassal-compat.md). */
  private static Field field(String name) throws NoSuchFieldException {
    Field f = VassalHooks.field("VASSAL.build.module.BasicLogger", name);
    if (f == null) throw new NoSuchFieldException(name);
    return f;
  }
  private static void enable(BasicLogger bl, String name, boolean on) {
    try { Object a = get(bl, name); if (a instanceof Action) ((Action) a).setEnabled(on); } catch (Exception ignored) { }
  }
}
