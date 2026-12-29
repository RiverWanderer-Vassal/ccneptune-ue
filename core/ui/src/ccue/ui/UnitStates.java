package ccue.ui;

import java.awt.*;

/**
 * Unit states as outlines (core standard "Unit states as outlines"; Mark, 11 Nov 2026, after Memoir '44 on Board Game
 * Arena): each unit's state is an outline on its hex in the state's colour, fading a short way into the hex; the units
 * themselves are never tinted. Ordered mid-blue (dashed on a march), moved light blue, attacking yellow, a partner dashed
 * yellow, the target dotted red, and <b>done: grey</b>, an ordered unit with no legal action left this turn, lit again as
 * soon as the board gives it one (Mark, 29 Dec 2026, Medieval: "once out of combat, ring should go grey, right?").
 * After the movement phase a unit that may still battle keeps its blue; it turns yellow only while attacking.
 *
 * From CCN UE ({@code BoardCanvas.UnitState}, {@code paintState}, {@code doneShown}) in core v0.129.0. The game decides
 * each unit's state from its own rules ({@link #done} takes the game's "no legal action left" answer).
 */
public final class UnitStates {
  private UnitStates() {}

  /** One state per hex: the first that applies, in this order. */
  public enum State {
    /** Attacking now (the battle being fought, or selected to attack): solid yellow. */
    ATTACKING,
    /** The target of the attack being set up or fought: dotted red. */
    TARGET,
    /** A partner in the attack (CCN Combined Arms): dashed yellow. */
    PARTNER,
    /** Combat phase: ordered, has not moved, may still battle: mid-blue, as ORDERED. */
    CAN_BATTLE,
    /** Combat phase: ordered, has moved, may still battle: light blue, as MOVED. */
    CAN_BATTLE_MOVED,
    /** Ordered and moved, with something left to do: light blue. */
    MOVED,
    /** Ordered, not yet moved: mid-blue (dashed on a march). */
    ORDERED,
    /** Finished for the turn: grey. */
    DONE
  }

  /** The states' colours, each defined once: apart for colour-blind players (the blues against the yellow, lightness as well as hue). */
  public static final Color ATTACK_YELLOW = new Color(255, 221, 0);   // #FFDD00 attacking; partners
  public static final Color TARGET_RED = new Color(226, 30, 30);      // #E21E1E the target, dotted
  public static final Color MOVED_BLUE = new Color(128, 204, 255);    // #80CCFF ordered and moved
  public static final Color ORDER_BLUE = new Color(28, 108, 220);     // #1C6CDC ordered, not yet moved
  public static final Color DONE_GREY = new Color(134, 136, 142);     // #86888E finished for the turn

  public static Color colour(State s) {
    switch (s) {
      case ATTACKING: case PARTNER: return ATTACK_YELLOW;
      case TARGET: return TARGET_RED;
      case CAN_BATTLE: case ORDERED: return ORDER_BLUE;
      case CAN_BATTLE_MOVED: case MOVED: return MOVED_BLUE;
      default: return DONE_GREY;
    }
  }
  /** How far the colour fades into the hex (a fraction of the hex radius), and its opacity at the edge. */
  public static final double GLOW_DEPTH = 0.18, GLOW_ALPHA = 0.34, GLOW_ALPHA_DONE = 0.22;
  /** The outline's width (board units, inside the hex); selected: a little heavier. */
  public static float width(State s, boolean sel) {
    float w = s == State.DONE ? 3f : s == State.ATTACKING || s == State.TARGET ? 5f : 4.5f;
    return sel ? w + 1.5f : w;
  }
  /** The outline's dashes: dotted for a target, dashed for a partner or a march, solid otherwise (null). */
  public static float[] dash(State s, boolean march) {
    if (s == State.TARGET) return new float[] { 0.1f, 11f };
    if (s == State.PARTNER) return new float[] { 12f, 8f };
    if (march && (s == State.ORDERED || s == State.MOVED)) return new float[] { 14f, 8f };
    return null;
  }
  /** Dots: the pattern spaced so the gaps stay open at the outline's width. */
  static float[] dash(float[] d, float w) { return d[0] < 1 ? new float[] { d[0], d[1] + w * 2 } : d; }

  /** One state's outline and inner glow on a shape (a hex, or a group of hexes), for a hex of radius r. */
  public static void paint(Graphics2D g0, Shape area, State s, boolean sel, boolean march, double r) {
    Color k = colour(s);
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.clip(area);
    // the glow: the colour fading inward from the edge, laid down in thin bands so it builds to its opacity at the edge
    double depth = r * GLOW_DEPTH * (sel ? 1.25 : 1.0), edge = s == State.DONE ? GLOW_ALPHA_DONE : sel ? GLOW_ALPHA + 0.08 : GLOW_ALPHA;
    int n = 8; int a = (int) Math.round(255 * (1 - Math.pow(1 - edge, 1.0 / n)));
    g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), Math.max(1, a)));
    for (int i = n; i >= 1; i--) { g.setStroke(new BasicStroke((float) (2 * depth * i / n))); g.draw(area); }
    // the outline: the stroke is centred on the edge and clipped to the inside, so it is drawn twice as wide
    float w = width(s, sel); float[] d = dash(s, march);
    int cap = d != null && d[0] < 1 ? BasicStroke.CAP_ROUND : BasicStroke.CAP_BUTT;
    g.setColor(new Color(20, 20, 16, s == State.DONE ? 80 : 120));   // a thin dark keyline inside it: readable on snow and sand
    g.setStroke(d == null ? new BasicStroke(2 * (w + 1.6f)) : new BasicStroke(2 * (w + 1.6f), cap, BasicStroke.JOIN_ROUND, 1, dash(d, w + 1.6f), 0));
    g.draw(area);
    g.setColor(k);
    g.setStroke(d == null ? new BasicStroke(2 * w) : new BasicStroke(2 * w, cap, BasicStroke.JOIN_ROUND, 1, dash(d, w), 0));
    g.draw(area);
    g.dispose();
  }

  /**
   * Shown done: an ordered piece with no legal action left this turn, given the board as it is now (the game's own
   * answer, from the board, the cards played and the units' state, never a hand, so the grey tells neither player
   * anything they could not see). A Leader with an ordered unit of his side in his hex that can still act is not shown
   * done (he goes with the unit). Units not ordered this turn are never shown done.
   * @param ordered the piece was ordered this turn
   * @param spent the game finds no legal action left for it
   * @param leaderWithActiveUnit it is a Leader whose hex holds an ordered unit of his side that is not spent
   */
  public static boolean done(boolean ordered, boolean spent, boolean leaderWithActiveUnit) {
    return ordered && spent && !leaderWithActiveUnit;
  }
}
