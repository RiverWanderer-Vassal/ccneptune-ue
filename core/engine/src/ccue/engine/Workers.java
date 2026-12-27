package ccue.engine;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The one shared pool of workers every UE module uses (docs/standards.md, "Use every core; nothing slow on the event
 * thread"; Mark, 22 Nov 2026: "are you making good use of multi-threading for the module and the video maker - this is
 * core standard stuff"). Daemon threads named {@code ue-worker-N}, one per core, so a module never holds VASSAL open and
 * a thread dump says whose work it is. Nothing here touches Swing: a result comes back through the {@link Executor} the
 * caller names (the UI passes {@code SwingUtilities::invokeLater}).
 */
public final class Workers {
  private Workers() { }

  /** The number of workers: every core but at least two. */
  public static final int SIZE = Math.max(2, Runtime.getRuntime().availableProcessors());
  private static final AtomicInteger NAMES = new AtomicInteger();
  private static final ThreadLocal<Boolean> IN_POOL = ThreadLocal.withInitial(() -> false);
  private static final ExecutorService POOL = Executors.newFixedThreadPool(SIZE, r -> {
    Thread t = new Thread(() -> { IN_POOL.set(true); r.run(); }, "ue-worker-" + NAMES.incrementAndGet());
    t.setDaemon(true);
    t.setPriority(Thread.NORM_PRIORITY - 1);   // the event thread wins a tie
    return t;
  });

  /** The batch workers: every core, at the lowest priority, so the player's own work always comes first (docs/standards.md,
   *  "Use every core": Mark, 22 Nov 2026, "if the workers are running at lower priority - it CAN go across all cores,
   *  right?"). Batch processes of their own are capped by memory as well: {@link #processes}. */
  public static final int BATCH = Math.max(1, Runtime.getRuntime().availableProcessors());
  private static final AtomicInteger BATCH_NAMES = new AtomicInteger();
  private static final ExecutorService BATCH_POOL = Executors.newFixedThreadPool(BATCH, r -> {
    Thread t = new Thread(() -> { IN_POOL.set(true); r.run(); }, "ue-batch-" + BATCH_NAMES.incrementAndGet());
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);   // the player's own machine first
    return t;
  });

  /** The batch pool ({@link #BATCH} workers at the lowest priority), for batch work that manages its own futures. */
  public static ExecutorService batch() { return BATCH_POOL; }

  /**
   * The command for a batch process of its own (a JVM per stretch of film, an encoder) at low priority: {@code nice -n
   * 10} in front on macOS and Linux, unchanged on Windows (where the caller lowers the process's priority class if it
   * can). Give x264 and the like {@code -threads 1} per part when several parts run side by side ({@link #processes}).
   */
  public static List<String> niced(List<String> command) {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (os.startsWith("windows") || !new java.io.File("/usr/bin/nice").canExecute() && !new java.io.File("/bin/nice").canExecute()) return new ArrayList<>(command);
    List<String> l = new ArrayList<>(Arrays.asList("nice", "-n", "10")); l.addAll(command); return l;
  }

  /**
   * How many batch processes of their own (a JVM per stretch of film) to run side by side: one per core, but never so
   * many that, at {@code eachBytes} apiece, less than {@code keepFreeBytes} of the machine's memory stays free for
   * VASSAL and the player (CCA 0.1.128: about 1.4 GB each, 3 GB kept free). At least one.
   */
  public static int processes(long eachBytes, long keepFreeBytes) {
    long free = freeMemory();
    int byMemory = free <= 0 || eachBytes <= 0 ? BATCH : (int) Math.max(1, (free - keepFreeBytes) / eachBytes);
    return Math.max(1, Math.min(BATCH, byMemory));
  }
  /** The machine's free memory in bytes, or -1 where the JVM cannot say. */
  public static long freeMemory() {
    try {
      java.lang.management.OperatingSystemMXBean os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
      if (os instanceof com.sun.management.OperatingSystemMXBean) {
        @SuppressWarnings("deprecation") long f = ((com.sun.management.OperatingSystemMXBean) os).getFreePhysicalMemorySize();
        return f;
      }
    } catch (Throwable t) { /* no management bean: unknown */ }
    return -1;
  }

  /** The pool itself, for work that manages its own futures. */
  public static ExecutorService pool() { return POOL; }
  /** Is the calling thread one of the workers? */
  public static boolean inPool() { return IN_POOL.get(); }

  /**
   * Runs {@code job} on a worker and hands its result to {@code done} (or the failure to {@code failed}) through
   * {@code deliver}. A failure with no {@code failed} is printed, never swallowed.
   */
  public static <T> Future<?> run(Callable<T> job, Executor deliver, Consumer<T> done, Consumer<Throwable> failed) {
    return POOL.submit(() -> {
      T v; try { v = job.call(); }
      catch (Throwable t) { deliver.execute(() -> fail(failed, t)); return; }
      deliver.execute(() -> { if (done != null) done.accept(v); });
    });
  }
  private static void fail(Consumer<Throwable> failed, Throwable t) {
    if (failed != null) failed.accept(t); else t.printStackTrace();
  }

  /**
   * Batch work across every core (videos, replays, soaks, rules matrices, exports), on the batch pool at the lowest
   * priority: {@code f} of each input, the results in the inputs' order. From inside a worker (of either pool)
   * it runs one after another, so a pool never waits on itself.
   * The first failure is thrown once all have stopped.
   */
  public static <A, B> List<B> parallel(List<A> in, Function<? super A, ? extends B> f) {
    List<B> out = new ArrayList<>(Collections.nCopies(in.size(), null));
    if (in.size() <= 1 || inPool()) {
      for (int i = 0; i < in.size(); i++) out.set(i, f.apply(in.get(i)));
      return out;
    }
    List<Future<B>> fs = new ArrayList<>();
    for (A a : in) fs.add(BATCH_POOL.submit(() -> f.apply(a)));
    RuntimeException first = null;
    for (int i = 0; i < fs.size(); i++) {
      try { out.set(i, fs.get(i).get()); }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new CancellationException("interrupted"); }
      catch (ExecutionException e) {
        if (first == null) first = e.getCause() instanceof RuntimeException ? (RuntimeException) e.getCause() : new RuntimeException(e.getCause());
      }
    }
    if (first != null) throw first;
    return out;
  }

  /**
   * Work whose newest answer is the only one that matters (what is legal now, which hexes are lit, the statistics for
   * this turn): each {@link #run} supersedes the ones before it, and a result that comes back after a newer request is
   * dropped, so the screen never shows the answer to a question the game has moved past.
   */
  public static final class Latest {
    private final Executor deliver;
    private final AtomicLong asked = new AtomicLong();
    private volatile Future<?> running;
    public Latest(Executor deliver) { this.deliver = deliver; }
    /** Asks again; earlier answers still on their way are dropped (and their job interrupted). */
    public <T> void run(Callable<T> job, Consumer<T> done) { run(job, done, null); }
    public <T> void run(Callable<T> job, Consumer<T> done, Consumer<Throwable> failed) {
      long n = asked.incrementAndGet();
      Future<?> was = running; if (was != null) was.cancel(true);
      running = Workers.run(job, r -> deliver.execute(() -> { if (asked.get() == n) r.run(); }), done, failed);
    }
    /** The game moved on (new game, load, undo): whatever is on its way is dropped. */
    public void forget() { asked.incrementAndGet(); Future<?> was = running; if (was != null) was.cancel(true); }
    /** The number of requests so far (for tests). */
    public long asked() { return asked.get(); }
  }
}
