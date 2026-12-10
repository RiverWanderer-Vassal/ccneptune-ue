package ccue.seat;

import ccue.engine.Msg;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The registry of players that can take a seat by themselves (cc-ue-core docs/seeding.md, "Computer seat"; from CCN's
 * {@code ccnue.seat.SeatPlayers}, issue #270). It starts empty: a public module carries no computer player, and
 * everything about playing against the computer (the chooser's Opponent, its preferences, its game options) shows only
 * when this is non-empty. A computer-player extension registers here from its VASSAL component; the host's
 * {@link #gate} (VASSAL: the extension's signature check) decides first whether it may.
 *
 * <p>One module runs in one VASSAL, so the registry is static. Its players are raw-typed here; each game casts to its
 * own {@code SeatPlayer<Game, Action>} ({@link #find}).
 */
public final class SeatPlayers {
  private SeatPlayers() { }
  /** The seam's version. Raise it whenever {@link SeatPlayer} or this class changes in a way an extension built for
   *  the old one would not survive; an extension built for another version is refused, with a message. */
  public static final int API = 1;
  /** Decides whether a player may register: null to accept it, else why not (a UI text key and its arguments). The
   *  host sets it (VASSAL: the extension's signature check); none set (tests, built-in players) accepts. */
  public static volatile Function<SeatPlayer<?, ?>, Msg> gate;
  /** Told of each refusal (the host shows it). */
  public static volatile Consumer<Msg> onRefused;
  /** A game option the registered players bring with them (shown with the game's own options). */
  public static final class Option {
    public final String key; public final Supplier<String> label; public final BooleanSupplier on; public final Consumer<Boolean> set;
    public Option(String key, Supplier<String> label, BooleanSupplier on, Consumer<Boolean> set) { this.key = key; this.label = label; this.on = on; this.set = set; }
  }
  private static final List<SeatPlayer<?, ?>> PLAYERS = new CopyOnWriteArrayList<>();
  private static final List<Option> OPTIONS = new CopyOnWriteArrayList<>();
  private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
  /** The pause after each of a computer seat's steps (ms), from the player's pace preference ({@link #PACE_MS}). */
  public static volatile int paceMs = 1200;
  /** The pace preference's values: Slow, Normal, Fast (as CCN UE's). */
  public static final int[] PACE_MS = { 2500, 1200, 400 };
  /** Whether to say in the chat why a computer seat made each choice, from the player's own preference. */
  public static volatile BooleanSupplier sayWhy = () -> false;

  /**
   * Register a player. {@code onAccept} runs only when it is accepted (its strings, preferences and options are added
   * there, so a refused extension adds nothing). Returns null when accepted (or already there), else the refusal,
   * which {@link #onRefused} is also told.
   */
  public static synchronized Msg register(SeatPlayer<?, ?> p, Runnable onAccept) {
    if (p == null) return null;
    Msg no;
    if (p.api() != API) no = new Msg("ui.seat.refused.api", p.id(), p.builtFor(), p.api(), API);
    else {
      Function<SeatPlayer<?, ?>, Msg> g = gate;
      try { no = g == null ? null : g.apply(p); } catch (RuntimeException e) { no = new Msg("ui.seat.refused.check", p.id(), String.valueOf(e)); }
    }
    if (no != null) { Consumer<Msg> r = onRefused; if (r != null) r.accept(no); return no; }
    for (SeatPlayer<?, ?> q : PLAYERS) if (q.id().equals(p.id())) return null;   // built in and installed as well: the first stays
    if (onAccept != null) onAccept.run();
    PLAYERS.add(p);
    for (Runnable l : LISTENERS) l.run();
    return null;
  }
  /** Any computer player here. */
  public static boolean available() { return !PLAYERS.isEmpty(); }
  public static List<SeatPlayer<?, ?>> players() { return Collections.unmodifiableList(PLAYERS); }
  /** The player offering this level, cast to the game's types, or null. */
  @SuppressWarnings("unchecked")
  public static <G, A> SeatPlayer<G, A> find(String level) { for (SeatPlayer<?, ?> p : PLAYERS) if (p.levels().contains(level)) return (SeatPlayer<G, A>) p; return null; }
  /** Every level offered, in order. */
  public static List<String> levels() { List<String> l = new ArrayList<>(); for (SeatPlayer<?, ?> p : PLAYERS) for (String x : p.levels()) if (!l.contains(x)) l.add(x); return l; }
  public static void addOption(Option o) { OPTIONS.add(o); }
  public static List<Option> options() { return Collections.unmodifiableList(OPTIONS); }
  /** Run when a player is registered (the UI shows its controls). */
  public static void addListener(Runnable r) { LISTENERS.add(r); }
  /** Tests only: empty the registry. */
  public static synchronized void clearForTests() { PLAYERS.clear(); OPTIONS.clear(); LISTENERS.clear(); gate = null; onRefused = null; paceMs = 1200; sayWhy = () -> false; }

  // ---------------------------------------------------------------- the game's start option

  /**
   * The start option of a game against the computer: {@code AI:<side>:<level>:<module version>:<id>@<version>} (CCN
   * UE's format). It travels in the game's START action, so every client and every replay knows which side the
   * computer plays, at which level, and which player took the seat.
   */
  public static String option(String side, String level, String moduleVersion, SeatPlayer<?, ?> p) {
    return "AI:" + side + ":" + level + ":" + moduleVersion + ":" + (p == null ? "" : p.id() + "@" + p.version());
  }
  /** A game's computer seat, read from its options; null when there is none. */
  public static Choice choice(Collection<String> options) {
    if (options == null) return null;
    for (String o : options) if (o.startsWith("AI:")) {
      String[] f = o.split(":", -1);
      if (f.length < 3 || f[1].isEmpty()) continue;
      String who = f.length > 4 ? f[4] : "";
      int at = who.indexOf('@');
      return new Choice(f[1], f[2], f.length > 3 ? f[3] : "", at < 0 ? who : who.substring(0, at), at < 0 ? "" : who.substring(at + 1));
    }
    return null;
  }
  /** A game's computer seat: the side it plays, its level, the module version it started under, the player's id and version. */
  public static final class Choice {
    public final String side, level, moduleVersion, playerId, playerVersion;
    Choice(String side, String level, String moduleVersion, String playerId, String playerVersion) {
      this.side = side; this.level = level; this.moduleVersion = moduleVersion; this.playerId = playerId; this.playerVersion = playerVersion;
    }
    /** The registered player for this game's seat: its own id first, else whoever offers the level; null when none is here. */
    public <G, A> SeatPlayer<G, A> player() {
      for (SeatPlayer<?, ?> p : PLAYERS) if (p.id().equals(playerId) && p.levels().contains(level)) { @SuppressWarnings("unchecked") SeatPlayer<G, A> q = (SeatPlayer<G, A>) p; return q; }
      return find(level);
    }
  }
}
