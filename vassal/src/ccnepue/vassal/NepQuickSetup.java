// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.ui.ViewOptions;
import ccnepue.ui.ViewOptions.Opt;
import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import java.util.function.Supplier;

/**
 * Neptune's answers to core's Quick setup (core docs/quick-setup.md; as CCA's CcaQuickSetup): each level turned into this
 * module's own settings, and its settings read back into levels. Module settings only, never Vassal's own. Neptune has
 * figures or blocks (no third look), no solo systems and no usual-opponent choice of its own yet, so those questions are
 * not asked.
 */
final class NepQuickSetup implements QuickSetupGame {
  final Supplier<Profile> stored;
  NepQuickSetup(Supplier<Profile> stored) { this.stored = stored; }
  /** Neptune has no lessons: Quick setup speaks of Start here instead (core v0.167.0). */
  @Override public boolean hasLessons() { return false; }

  static boolean on(Opt o) { return ViewOptions.on(o); }

  @Override public Profile current() {
    Profile p = stored.get().copy();
    String dc = ViewOptions.doubleClick();
    p.automation = "NONE".equals(dc) ? Profile.Automation.HANDS_ON : "ALWAYS".equals(dc) ? Profile.Automation.FULL : Profile.Automation.STANDARD;
    p.help = !on(Opt.ORDER_HINTS) && !on(Opt.TOOLTIPS) ? Profile.BoardHelp.CLEAN : !on(Opt.ARROWS) ? Profile.BoardHelp.LIGHT : Profile.BoardHelp.FULL;
    p.show = on(Opt.DICE_ON_BOARD) && on(Opt.MOVE_ANIM) ? (on(Opt.RING_DICE) ? Profile.Show.CINEMATIC : Profile.Show.STANDARD) : Profile.Show.BRISK;
    p.sound = on(Opt.SOUND) ? Profile.Sound.ON : Profile.Sound.OFF;
    p.units = on(Opt.FIGURES) ? Profile.Units.FIGURES : Profile.Units.BLOCKS;
    p.testReports = on(Opt.TEST_REPORTS);
    if (p.style == Profile.Style.TABLE && (p.automation != Profile.Automation.HANDS_ON || on(Opt.DICE_PREVIEW))) p.style = Profile.Style.ADMIN;
    return p;
  }

  @Override public void apply(Profile p) {
    boolean table = p.style == Profile.Style.TABLE;   // at the board game's pace: hands on, the player does the sums
    if (table) p.automation = Profile.Automation.HANDS_ON;
    boolean hands = p.automation == Profile.Automation.HANDS_ON, full = p.automation == Profile.Automation.FULL;
    ViewOptions.setDoubleClick(hands ? "NONE" : full ? "ALWAYS" : "UNDOABLE", true);
    ViewOptions.set(Opt.CLICK_TO_ROLL, hands && !table);   // Click to Roll at Hands on (core v0.82.0, as CCA)
    boolean fullHelp = p.help == Profile.BoardHelp.FULL, clean = p.help == Profile.BoardHelp.CLEAN;
    ViewOptions.set(Opt.ORDER_HINTS, !clean);
    ViewOptions.set(Opt.DICE_PREVIEW, !clean && !table);
    ViewOptions.set(Opt.ARROWS, fullHelp);
    ViewOptions.set(Opt.MOVE_SIGNS, fullHelp);
    ViewOptions.set(Opt.TOOLTIPS, !clean);
    ViewOptions.set(Opt.CARD_ZOOM, !clean);
    boolean shown = p.show == Profile.Show.CINEMATIC || p.show == Profile.Show.STANDARD;   // Brisk: dice in the tray, no animation
    ViewOptions.set(Opt.DICE_ON_BOARD, shown);
    ViewOptions.set(Opt.RING_DICE, p.show == Profile.Show.CINEMATIC);
    ViewOptions.set(Opt.ANIMATION, shown);
    ViewOptions.set(Opt.MOVE_ANIM, shown);
    ViewOptions.set(Opt.COMBAT_WINDOW, true);
    ViewOptions.set(Opt.SOUND, p.sound != Profile.Sound.OFF);
    ViewOptions.set(Opt.FIGURES, p.units == Profile.Units.FIGURES);
    ViewOptions.set(Opt.TEST_REPORTS, p.testReports);
  }

  @Override public boolean offers(Profile.Units u) { return u != Profile.Units.LABELS; }
  @Override public boolean offersOpponent() { return false; }
}
