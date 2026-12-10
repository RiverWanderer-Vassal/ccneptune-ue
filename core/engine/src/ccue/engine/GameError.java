package ccue.engine;

/** A rejected input: carries a {@link Msg} so each client can show it in its own language; getMessage() is English. */
public final class GameError extends IllegalArgumentException {
  public final Msg msg;
  public GameError(Msg msg, String english) { super(english); this.msg = msg; }
}
