// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccue.ui.BattlefieldWindow;
import ccue.ui.ScreenLayouts;
import java.util.prefs.Preferences;
import VASSAL.build.GameModule;

/**
 * Neptune's layouts for each set of screens (core ScreenLayouts, standard "A layout for each set of screens", as CCN, CCA and CCM):
 * the chat's place and sizes, the main window and the battlefield's own window are kept on this computer for each
 * arrangement of screens, and put back when that arrangement is seen again.
 */
final class ScreenLayoutsNep {
  private ScreenLayoutsNep() {}
  static volatile boolean started;

  static void install(GameModule gm) {
    ScreenLayouts.add(ScreenLayouts.chat());
    ScreenLayouts.Part main = ScreenLayouts.window("main", gm::getPlayerWindow);
    ScreenLayouts.add(ScreenLayouts.part("main", main::get, v -> { if (started) main.set(v); }));   // not before the module has shown it
    ScreenLayouts.add(ScreenLayouts.part("battlefield", () -> node(BattlefieldWindow.prefsNode), v -> { if (v != null && !v.isEmpty()) putNode(BattlefieldWindow.prefsNode, v); }));
    // once the main window is up and Vassal has put it where it was: put back this set of screens' layout, then watch
    javax.swing.Timer t = new javax.swing.Timer(1500, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;
      t.stop();
      ScreenLayouts.start("ccnepue");
      PreGameBar.apply();   // the kept chat place may have just opened the chat: none on the Start Screen
      started = true;
      CCNepUEModule m = CCNepUEModule.getInstance();
      if (m != null && m.shownCard != null) m.fitWindow(m.shownCard);   // the launch size: the page shown, within the screen
    });
    t.start();
  }

  /** A java.util.prefs node's values as one line ("k=v" joined by tabs), and back. */
  static String node(String path) {
    try {
      Preferences p = Preferences.userRoot().node(path);
      StringBuilder b = new StringBuilder();
      String[] keys = p.keys(); java.util.Arrays.sort(keys);
      for (String k : keys) { if (b.length() > 0) b.append('\t'); b.append(k).append('=').append(p.get(k, "")); }
      return b.toString();
    } catch (Exception e) { return null; }
  }
  static void putNode(String path, String v) {
    Preferences p = Preferences.userRoot().node(path);
    for (String kv : v.split("\t")) { int i = kv.indexOf('='); if (i > 0) p.put(kv.substring(0, i), kv.substring(i + 1)); }
  }
}
