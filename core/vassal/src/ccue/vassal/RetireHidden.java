// SPDX-License-Identifier: LGPL-2.1-only
package ccue.vassal;

import VASSAL.build.GameModule;
import javax.swing.*;

/** Vassal's Retire button kept hidden (core v0.225.0, every game). Call {@link #keep()} once the module's toolbar is built
 *  and again when a game starts; the button is hidden again whenever Vassal shows or enables it. Through
 *  {@link VassalHooks#retireButton} only. */
public final class RetireHidden {
  private RetireHidden() {}
  /**
   * Vassal's Retire button stays hidden in every game (CCN UE, Mark 3 Nov 2026: its dialog could leave the window locked;
   * the module's own Change side… does the same job, solo, hot-seat and online). Vassal shows it again when a game
   * starts, so it is hidden whenever it is shown.
   */
  public static void keep() {
    try {
      GameModule gm = GameModule.getGameModule();
      for (VASSAL.build.module.PlayerRoster r : gm.getComponentsOf(VASSAL.build.module.PlayerRoster.class)) {
        AbstractButton b = VassalHooks.retireButton(r); if (b == null) continue;
        if (b.getClientProperty("ccue.retireHidden") == null) {
          b.putClientProperty("ccue.retireHidden", Boolean.TRUE);
          b.addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentShown(java.awt.event.ComponentEvent e) { SwingUtilities.invokeLater(() -> hide(b, gm)); } });
          b.addPropertyChangeListener("enabled", e -> SwingUtilities.invokeLater(() -> hide(b, gm)));
        }
        hide(b, gm);
      }
    } catch (RuntimeException e) { /* as Vassal shows it */ }
  }
  private static void hide(AbstractButton b, GameModule gm) {
    if (b.isVisible()) { b.setVisible(false); if (gm.getToolBar() != null) { gm.getToolBar().revalidate(); gm.getToolBar().repaint(); } }
  }

  /** Whether every Retire button is hidden now (tests, the walk). */
  public static boolean hidden() {
    try {
      for (VASSAL.build.module.PlayerRoster r : GameModule.getGameModule().getComponentsOf(VASSAL.build.module.PlayerRoster.class)) {
        AbstractButton b = VassalHooks.retireButton(r); if (b != null && b.isVisible()) return false;
      }
    } catch (RuntimeException e) { }
    return true;
  }
}
