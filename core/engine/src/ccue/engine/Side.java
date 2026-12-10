package ccue.engine;

/** The two sides of every C&C battlefield: TOP is the side whose baseline is row 1, BOTTOM the other. */
public enum Side {
  TOP, BOTTOM;
  public Side other() { return this == TOP ? BOTTOM : TOP; }
  /** Row step toward this side's own baseline. */
  public int homeStep() { return this == TOP ? -1 : +1; }
}
