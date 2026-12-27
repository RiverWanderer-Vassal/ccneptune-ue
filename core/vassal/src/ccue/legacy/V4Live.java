package ccue.legacy;

import java.beans.PropertyChangeListener;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.chat.ChatServerConnection;
import VASSAL.command.Command;

/**
 * The live half of the UE to v4 bridge (phase 2): in the hidden v4 player sitting in a v4 room, every command the room
 * forwards (the v4 player's drags, cards, counters, dice) is kept in v4's own log, beside the hidden player's own
 * commands, so the log written at any moment is an ordinary v4 log of the game so far. The game's turn reader (CCN: V4Replay)
 * reads that log at each checkpoint, exactly as it reads a finished log: one reader for logs and live play.
 */
public final class V4Live {
  final GameModule gm; final Path out; final BasicLogger lg;
  public int incoming;
  final PropertyChangeListener listen = e -> { if (e.getNewValue() instanceof String) heard((String) e.getNewValue()); };

  public V4Live(GameModule gm, Path out) { this.gm = gm; this.out = out; this.lg = gm.getBasicLogger(); }

  String opening;
  /** the log's steps as text: Vassal's logger takes apart the commands it writes, so each write decodes fresh copies */
  public final java.util.List<String> kept = new java.util.ArrayList<>();
  /** Logging begins at the position as it stands (the game the room sent on joining). */
  public void begin() throws Exception {
    onEdt(() -> { opening = gm.encode(gm.getGameState().getRestoreCommand()); return null; });
    if (gm.getServer() != null) gm.getServer().addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, listen);
  }
  /** The hidden player's own command (a restore, a chat line): kept in the log too. */
  public void own(Command c) { if (c != null && !c.isNull()) { final String t = gm.encode(c); Runnable r = () -> kept.add(t); if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r); } }

  boolean on = true;
  /** Stops keeping what the room forwards (Vassal's server connection has no way to drop a listener). */
  public void end() { on = false; }

  /** A command the room forwarded (already carried out on this board by Vassal): kept in the log, in its order. */
  void heard(String msg) {
    if (!on) return;
    Command c = unlog(gm.decode(msg));
    if (c == null || c.isNull()) return;
    final String t = gm.encode(c);
    Runnable r = () -> { kept.add(t); incoming++; };
    if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r);
  }
  /** As heard from the room, for tests: carried out on this board, then kept. */
  public void hear(String msg) throws Exception {
    onEdt(() -> { Command c = unlog(gm.decode(msg)); if (c != null && !c.isNull()) { String t = gm.encode(c); c.execute(); kept.add(t); incoming++; } return null; });
  }

  /** A command as the log keeps it: a log step forwarded whole (a "LOG" wrapper, which Vassal's logger cannot wrap
   *  again, at any depth) is kept as the steps inside it, in their order, as Vassal would have logged them. */
  public static Command unlog(Command c) {
    if (c == null) return null;
    Command[] subs = c.getSubCommands();
    Command base;
    if (c instanceof BasicLogger.LogCommand) base = new VASSAL.command.NullCommand().append(unlog(((BasicLogger.LogCommand) c).getLoggedCommand()));
    else { c.stripSubCommands(); base = c; }
    for (Command x : subs) base.append(unlog(x));
    return base;
  }

  /** The game so far as a v4 log, written to the output file (for the turn reader). Written as Vassal's logger writes a
   *  log (the opening, then each step as a log step), but without its write: that tells Vassal's Module Manager about
   *  the file by starting a whole new Java process every time (Mark's ShinyMac, 8 Dec 2026: one per move). */
  @SuppressWarnings("unchecked")
  public Path snapshot() throws Exception {
    final String text = (String) onEdt(() -> {
      Command log = gm.decode(opening);   // a fresh copy each time: steps are appended onto it
      java.util.List<Command> in = (java.util.List<Command>) get(lg, "logInput");
      javax.swing.Action step = (javax.swing.Action) get(lg, "stepAction");
      for (String t : kept) log.append(new BasicLogger.LogCommand(gm.decode(t), in, step));
      return gm.encode(log);
    });
    java.io.File tmp = new java.io.File(out.toFile().getParentFile(), "." + out.getFileName() + ".saving");
    try (VASSAL.tools.io.ZipWriter zw = new VASSAL.tools.io.ZipWriter(tmp)) {
      try (java.io.OutputStream o = VASSAL.build.module.GameState.compressSavedGame(new java.io.BufferedOutputStream(zw.write(VASSAL.build.module.GameState.SAVEFILE_ZIP_ENTRY)))) {
        o.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
      metaData().save(zw);
    }
    try { java.nio.file.Files.move(tmp.toPath(), out, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
    catch (java.io.IOException | UnsupportedOperationException e) { java.nio.file.Files.move(tmp.toPath(), out, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
    return out;
  }

  /** The log's metadata without Vassal's "Enter File Comments" box (asked when the module's option is on; a hidden
   *  player has nobody to answer it, and the box held the room log a turn behind). The option is put back at once. */
  static VASSAL.build.module.metadata.SaveMetaData metaData() throws Exception {
    return (VASSAL.build.module.metadata.SaveMetaData) onEdt(() -> {
      VASSAL.preferences.Prefs prefs = VASSAL.build.GameModule.getGameModule().getPrefs();
      Object was = prefs.getValue("promptLogComment");
      if (Boolean.TRUE.equals(was)) prefs.getOption("promptLogComment").setValue(Boolean.FALSE);
      try { return new VASSAL.build.module.metadata.SaveMetaData(); }
      finally { if (Boolean.TRUE.equals(was)) prefs.getOption("promptLogComment").setValue(was); }
    });
  }

  static Object get(Object o, String f) throws Exception { java.lang.reflect.Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); }
  static void set(Object o, String f, Object v) throws Exception { java.lang.reflect.Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.set(o, v); }
  static void setInt(Object o, String f, int v) throws Exception { java.lang.reflect.Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.setInt(o, v); }
  public interface Job { Object run() throws Exception; }
  public static Object onEdt(Job j) throws Exception {
    if (SwingUtilities.isEventDispatchThread()) return j.run();
    final Object[] res = { null }; final Throwable[] err = { null }; final CountDownLatch done = new CountDownLatch(1);
    SwingUtilities.invokeLater(() -> { try { res[0] = j.run(); } catch (Throwable t) { err[0] = t; } finally { done.countDown(); } });
    if (!done.await(120, TimeUnit.SECONDS)) throw new java.io.IOException("Vassal did not answer in 2 minutes");
    if (err[0] instanceof Exception) throw (Exception) err[0];
    if (err[0] != null) throw new RuntimeException(err[0]);
    return res[0];
  }
}
