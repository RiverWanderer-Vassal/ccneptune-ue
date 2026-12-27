package ccue.vassal;

import java.io.File;
import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/**
 * Hang watch (Mark, 13 Nov 2026: "the module locked up on trying to exit (twice) and had to be force-quit both times").
 * The macOS hang report showed the Swing event thread parked for 25 minutes, but not where in Java. A daemon thread
 * now checks that the event thread answers. If it does not answer for STALL_MS, every thread's Java stack, with its
 * locks, is written once to "hang yymmdd-hhmmss.txt" in the logs folder, so the next hang says where it is stuck.
 * Nothing is shown to the player, and nothing in the game, its save or its log changes.
 * From CCN UE 0.1.141 (cc-ue-core v0.8.0); the module names itself through {@link #start(String, Supplier)}. Its first
 * report found CCN's exit hang (an archive stream left open): see docs/standards.md, "Every stream read from the module
 * file is closed".
 */
public final class HangWatch {
  private HangWatch() {}
  public static final long PING_MS = 2000, STALL_MS = 12000;
  private static volatile long answered = System.currentTimeMillis();
  private static volatile boolean started;
  private static volatile String who = "UE module";

  /**
   * Starts the watch once. {@code module} names the module and its version in the report (e.g. "CCN UE 0.1.143"); the
   * folder to write in (the module's logs folder) is asked for when a stall is seen.
   */
  public static synchronized void start(String module, Supplier<File> folder) {
    if (started) return;
    if (module != null) who = module;
    started = true;
    Thread t = new Thread(() -> {
      boolean written = false;   // one report for each stall
      long loop = System.currentTimeMillis();
      while (true) {
        try { Thread.sleep(PING_MS); } catch (InterruptedException e) { return; }
        long now = System.currentTimeMillis();
        if (now - loop > PING_MS * 3) answered = now;   // the computer slept (or this thread was held up): not a stall
        loop = now;
        SwingUtilities.invokeLater(() -> answered = System.currentTimeMillis());
        long late = System.currentTimeMillis() - answered;
        if (late < STALL_MS) { written = false; continue; }
        if (written) continue;
        written = true;
        try { write(folder.get(), late); } catch (Throwable ignored) { }
      }
    }, "ue-hang-watch");
    t.setDaemon(true);
    t.start();
  }

  /** Writes one report now (also usable on demand, e.g. from a debug menu). */
  public static void write(File dir, long late) throws Exception {
    if (dir == null) return;
    dir.mkdirs();
    StringBuilder sb = new StringBuilder();
    sb.append(who).append(" hang report ").append(LocalDateTime.now().withNano(0))
      .append(", Java ").append(System.getProperty("java.version")).append(", ").append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.version"))
      .append("\nThe event thread has not answered for ").append(late / 1000).append(" s.\n\n");
    try { threads(sb); }
    catch (Throwable noManagement) {   // a Java runtime without java.management: the stacks without their locks
      for (java.util.Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
        sb.append('"').append(e.getKey().getName()).append("\" ").append(e.getKey().getState()).append('\n');
        for (StackTraceElement el : e.getValue()) sb.append("\tat ").append(el).append('\n');
        sb.append('\n');
      }
    }
    String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd-HHmmss"));
    Files.write(new File(dir, "hang " + stamp + ".txt").toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
  }
  static void threads(StringBuilder sb) {
    for (ThreadInfo ti : ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)) {
      sb.append('"').append(ti.getThreadName()).append("\" ").append(ti.getThreadState());
      if (ti.getLockName() != null) sb.append(" on ").append(ti.getLockName());
      if (ti.getLockOwnerName() != null) sb.append(" owned by \"").append(ti.getLockOwnerName()).append('"');
      sb.append('\n');
      StackTraceElement[] st = ti.getStackTrace();
      MonitorInfo[] mons = ti.getLockedMonitors();
      for (int i = 0; i < st.length; i++) {
        sb.append("\tat ").append(st[i]).append('\n');
        for (MonitorInfo m : mons) if (m.getLockedStackDepth() == i) sb.append("\t- locked ").append(m).append('\n');
      }
      for (LockInfo l : ti.getLockedSynchronizers()) sb.append("\t- holds ").append(l).append('\n');
      sb.append('\n');
    }
  }
}
