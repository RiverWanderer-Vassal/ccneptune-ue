package ccue.engine;

import java.util.*;
import java.util.function.Function;

/**
 * A language-independent message: a key into the game's text bundles plus arguments. Engines record these for the
 * log, prompts, dice titles and errors; each client renders them in its own language (the game's {@code Text}).
 * <p>Arguments are kept as references so they render in the reader's language: {@link P} (a piece, by id), {@link Dice}
 * (the game's die faces), {@link K} (a bare key), {@link Join}, nested {@link Msg}s, the game's own enums (Side, cards,
 * hexes...), numbers, and plain strings (proper names only).
 */
public final class Msg {
  public final String key; public final Object[] args;
  public Msg(String key, Object... args) { this.key = key; this.args = args == null ? new Object[0] : args; }
  public static Msg of(String key, Object... args) { return new Msg(key, args); }

  /** Anything a message can name by id (the game's Piece implements it). */
  public interface Ref { int id(); }
  /** A piece reference (rendered as its label at display time). */
  public static final class P { public final int id; public P(int id) { this.id = id; } }
  public static P p(Ref x) { return new P(x.id()); }
  /** Dice faces (the game's own die-face enum). */
  public static final class Dice {
    public final List<Enum<?>> faces;
    public Dice(List<? extends Enum<?>> f) { faces = new ArrayList<>(f); }
    /** The faces as the game's enum. */
    @SuppressWarnings("unchecked") public <F extends Enum<F>> List<F> as(Class<F> type) { return (List<F>) (List<?>) faces; }
  }
  public static Dice dice(List<? extends Enum<?>> f) { return new Dice(f); }
  /** A bare key, rendered from the bundle (terrain, section, troop arm, card title...). */
  public static final class K { public final String key; public K(String k) { key = k; } }
  public static K k(String key) { return new K(key); }
  /** A list of message parts joined with the language's list separator. */
  public static final class Join { public final List<Object> parts; public Join(List<Object> p) { parts = p; } }
  public static Join join(List<?> parts) { return new Join(new ArrayList<>(parts)); }

  /** The English renderer for toString (logs, tests, exceptions): the game sets it once (its Text.EN). */
  public static volatile Function<Msg, String> english = m -> m.key + (m.args.length == 0 ? "" : Arrays.toString(m.args));
  @Override public String toString() { return english.apply(this); }
}
