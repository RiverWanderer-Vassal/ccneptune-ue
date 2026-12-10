package ccue.seat;

import ccue.ai.Bot;
import ccue.ai.Coaching;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Something that can play a side's seat by itself: a computer player (cc-ue-core docs/seeding.md, "Computer seat";
 * first built as CCN's {@code ccnue.seat.SeatPlayer}, issue #270). A module knows computer players only through this
 * interface and {@link SeatPlayers}; the players come from a VASSAL extension or, in a full build, are built in.
 *
 * <p>{@code G} is the game's own Game type and {@code A} its Action. Nothing here is any game's rules.
 */
public interface SeatPlayer<G, A> {
  /** A stable id, e.g. "ccnepue-bots"; recorded in the game's start option with {@link #version()}. Letters, digits, '-' and '.'. */
  String id();
  /** This player's own version. */
  String version();
  /** The {@link SeatPlayers#API} it was built for (a compile-time constant in the extension, so it is the one it saw). */
  int api();
  /** The module version it was built for (named in the refusal when {@link #api()} does not match). */
  String builtFor();
  /** Its levels, in the order offered, e.g. STANDARD, STRONGER. Upper-case letters, digits and '_'. */
  List<String> levels();
  /** A level's name in the UI language, e.g. "Computer (Standard)". */
  String label(String level);
  /** A player for one side at this level (it may keep state between choices). */
  Seat<G, A> seat(String level);

  /** One side's computer player. */
  interface Seat<G, A> {
    /** The Random for the next choice, made from the game record so far, so the record replays the choice exactly. */
    default Random random(List<String> history) { return Coaching.botRandom(gameKey(history), history.size()); }
    /** Its choice for the decision of {@code copy}, a private replay of the game (never the live one). */
    A choose(G copy, Random rnd);
    /** Why it made its last choice (English), or "" for a random fallback. */
    String reason();

    /** A core {@link Bot} as a seat. */
    static <G, A> Seat<G, A> of(Bot<G, A> bot) {
      return new Seat<G, A>() {
        public A choose(G copy, Random rnd) { return bot.choose(copy, rnd); }
        public String reason() { return bot.reason(); }
      };
    }
  }

  /** Anything fixed for a game, taken from its record: its first action (the start, with its seed). */
  static String gameKey(List<String> history) { return history == null || history.isEmpty() ? "" : history.get(0); }

  /**
   * A player made of the game's bots: one {@link Bot} maker per level (in order), each level's label from
   * {@code label}. Built for this core's {@link SeatPlayers#API}.
   */
  static <G, A> SeatPlayer<G, A> of(String id, String version, String builtFor, LinkedHashMap<String, Supplier<Bot<G, A>>> bots, Function<String, String> label) {
    final List<String> levels = Collections.unmodifiableList(new ArrayList<>(bots.keySet()));
    return new SeatPlayer<G, A>() {
      public String id() { return id; }
      public String version() { return version; }
      public int api() { return SeatPlayers.API; }
      public String builtFor() { return builtFor; }
      public List<String> levels() { return levels; }
      public String label(String level) { return label.apply(level); }
      public Seat<G, A> seat(String level) {
        Supplier<Bot<G, A>> b = bots.get(level);
        if (b == null) throw new IllegalArgumentException("no level " + level + " in " + id);
        return Seat.of(b.get());
      }
    };
  }
}
