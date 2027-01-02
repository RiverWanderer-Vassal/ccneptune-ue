// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.util.*;

/**
 * Every option a new game can start with has an entry in Versions (core RuleVersions, v0.249.0): the start made as the
 * module makes it (every option of the scenario browser on, the module's own additions: the dice site's game, hidden
 * hands with proof and rolls, the Discord sign-in, a tournament and a computer seat, and each default Game.startAction
 * adds), and fails on any option with no entry. Also: a plain new game needs 0.0.102, a build never asks for more than
 * itself, and the old list's entries are all kept.
 *   java -cp out ccnepue.engine.VersionsTest
 */
public final class VersionsTest {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }
  public static void main(String[] a) {
    Set<String> browser = new TreeSet<>(Arrays.asList("DICE:0123abcd", HiddenHands.OPTION, HiddenHands.PROOF, HiddenHands.ROLLS, "SIGNIN",
        "SOLO:CDG", "FS_FOG", "PLAYERS:4", "HISTORICAL_COMMAND", Game.OPTIONAL_RULES, Game.TOUCH_MOVE, Game.CONFIRM_ROLLS,
        "TOURNAMENT:cup:r1:G1:P0:TOP", "AI:TOP:STANDARD:0.0.103:varrobot@1"));
    Action start = Game.startAction(browser);
    List<String> opts = new ArrayList<>(start.args); opts.remove("START");
    List<String> un = Versions.RULES.unlisted(opts);
    check(un.isEmpty(), "every start option is listed (unlisted: " + un + ")");
    List<String> plain = Collections.singletonList(Game.startAction(Collections.emptySet()).encode());
    check("0.0.102".equals(Versions.needs(plain, "0.0.103")), "a plain new game needs 0.0.102 (got " + Versions.needs(plain, "0.0.103") + ")");
    check("0.0.99".equals(Versions.needs(plain, "0.0.99")), "a build never asks for more than itself");
    check("0.0.96".equals(Versions.RULES.option(Combat.BB_ASK)) && "0.0.96".equals(Versions.RULES.option(Combat.ENDS_ITSELF)), "COMBAT_ENDS and BB_ASK need 0.0.96");
    String[][] kept = { { HiddenHands.OPTION, "0.0.13" }, { HiddenHands.ROLLS, "0.0.99" }, { Combat.AUTO_IGNORE, "0.0.43" }, { Game.END_DRAW, "0.0.49" }, { Game.TOUCH_MOVE, "0.0.49" },
        { Game.CONFIRM_ROLLS, "0.0.66" }, { Combat.FEWEST_IGNORE, "0.0.54" }, { Orders.NONE_ON_BOARD, "0.0.82" }, { Combat.KNOWN_CARDS, "0.0.90" }, { CatchUp.OPTION, "0.0.102" } };
    for (String[] k : kept) check(k[1].equals(Versions.RULES.option(k[0])), k[0] + " kept at " + k[1]);
    List<String> withOverride = new ArrayList<>(Collections.singletonList(Game.startAction(Collections.singleton(Game.TOUCH_MOVE)).encode().replace("|" + CatchUp.OPTION, "").replace("|" + Combat.BB_ASK, "").replace("|" + Combat.ENDS_ITSELF, "").replace("|" + Combat.KNOWN_CARDS, "").replace("|" + Orders.NONE_ON_BOARD, "")));
    check("0.0.54".equals(Versions.needs(withOverride, "0.0.103")), "an older start's options give its own version (got " + Versions.needs(withOverride, "0.0.103") + ")");
    withOverride.add("OVERRIDE|MANUAL|x"); withOverride.set(0, withOverride.get(0).replace("|" + Combat.FEWEST_IGNORE, ""));
    check("0.0.50".equals(Versions.needs(withOverride, "0.0.103")), "a Manual override needs 0.0.50 (got " + Versions.needs(withOverride, "0.0.103") + ")");
    System.out.println(fails == 0 ? "VersionsTest ALL OK (" + oks + ")" : "VersionsTest FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
}
