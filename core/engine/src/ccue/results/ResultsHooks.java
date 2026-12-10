package ccue.results;

import java.util.List;
import java.util.Map;

/**
 * What a game supplies so core can summarise its games (docs/results-hooks.md). Core never holds game rules: every
 * rules question (which faces hit, why the game ended, which seat is which) is answered here, in the game's own code.
 *
 * <p>G is the game's own Game class. The summariser replays a game one action at a time and asks these questions
 * between actions, so rolls and log messages are tied to the action, side and turn that produced them.
 */
public interface ResultsHooks<G> {

  /** The module label, e.g. "CCNue", "CCAue". */
  String module();

  /** The module version the hooks were built with. */
  String version();

  /** The module's wire tags in saves and logs: the state line ("CCN6S", "CCAUES" …) and an action line ("CCN6A", "CCAUEA" …). */
  String stateTag();
  String actionTag();

  /** A new game for this scenario, before any action. scenarioRef is field 1 of the state line, as the module writes it. */
  G newGame(String scenarioRef);

  /** Apply one recorded action (as encoded in the save) exactly as replay does. */
  void apply(G game, String encodedAction);

  /** The game's dice faces in die order, e.g. CCN {INFANTRY, INFANTRY, CAVALRY, ARTILLERY, FLAG, SABRE}. */
  List<String> die();

  /** Scenario identity: code, name, date, collection, official (any of them may be null). */
  Map<String, Object> scenario(G game);

  /** standard / epic / grand, and the player count. */
  Map<String, Object> format(G game);

  /** START options, deck, opponent kinds per side ("human", "ai", "solo"). */
  Map<String, Object> options(G game);

  /** Side keys in a fixed order, e.g. ["TOP", "BOTTOM"], and each side's display name. */
  List<String> sides();
  String sideName(G game, String side);

  /** Units, blocks and leaders on the board (not eliminated) for a side now. */
  Forces forces(G game, String side);

  /** Number of rolls made so far (the size of the game's roll list). */
  int rollCount(G game);

  /** Roll number i (0-based, in order), translated into neutral terms. */
  RollInfo roll(G game, int i);

  /** The game's side-turn number now (1-based). */
  int sideTurn(G game);

  /** The side whose turn it is now (before the next action is applied). */
  String sideOnTurn(G game);

  /** Card played by this action, or null (e.g. "ATTACK_CENTER"); it is credited to the side that was on turn. */
  String cardPlayed(G game, String encodedAction);

  /** The result now: null while the game goes on. */
  Outcome outcome(G game);

  /** Banners per side now. */
  int banners(G game, String side);

  /** Banners needed to win. */
  int target(G game);

  /** Why each banner was gained, by reason word ("unit", "leader", "objective", ...), per side. */
  Map<String, Integer> bannerReasons(G game, String side);

  /** The game's own extra figures (Tactician cards, Honor & Fortune, Epic seats ...); may be empty. */
  Map<String, Object> extra(G game);

  /** Units, blocks and leaders for one side. */
  final class Forces {
    public final int units, blocks, leaders;
    public Forces(int units, int blocks, int leaders) { this.units = units; this.blocks = blocks; this.leaders = leaders; }
  }

  /** How the game ended. reason: banners | objective | sudden-death | surrender | concession | draw. */
  final class Outcome {
    public final String winner, reason, reasonKey; public final boolean draw;
    public Outcome(String winner, boolean draw, String reason, String reasonKey) {
      this.winner = winner; this.draw = draw; this.reason = reason; this.reasonKey = reasonKey;
    }
  }
}
