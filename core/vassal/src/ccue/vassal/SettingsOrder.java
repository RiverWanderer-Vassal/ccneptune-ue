// SPDX-License-Identifier: LGPL-2.1-only
package ccue.vassal;

import ccue.ui.SettingsTabs;
import java.awt.Component;
import java.awt.Dimension;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;
import javax.swing.JPanel;

/**
 * The module's Settings tabs in the standard order in every game (core v0.226.0; overnight review, 1 Jan 2027: Ancients'
 * tabs came Display, Setup, System, Manual and Medieval's Setup first). Vassal orders its tabs by the first setting added
 * to each, so {@link #open} adds an empty, invisible row to each of the game's tabs, in {@link SettingsTabs#ORDER},
 * before the game adds any of its own. Call it first, before any {@code addOption} with a Settings tab.
 */
public final class SettingsOrder {
  private SettingsOrder() {}

  /** An invisible row: it only makes its tab. Nothing is saved (no key reaches the file: the value is always empty). */
  static final class Marker extends VASSAL.configure.Configurer {
    final JPanel p = new JPanel();
    Marker(String key) { super(key, ""); p.setOpaque(false); p.setPreferredSize(new Dimension(0, 0)); p.setMaximumSize(new Dimension(0, 0)); }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return p; }
  }

  /** Opens the game's tabs in the standard order; {@code t} is the game's strings (core words where it lacks a key).
   *  Pass the tabs the game has, or none for all four. Returns the tab names, in order. */
  public static String[] open(VASSAL.preferences.Prefs prefs, Function<String, String> t, SettingsTabs.Tab... has) {
    Set<SettingsTabs.Tab> want = has == null || has.length == 0 ? EnumSet.allOf(SettingsTabs.Tab.class) : EnumSet.copyOf(Arrays.asList(has));
    java.util.List<String> names = new java.util.ArrayList<>();
    for (SettingsTabs.Tab tab : SettingsTabs.ORDER) {
      if (!want.contains(tab)) continue;
      String name = SettingsTabs.name(tab, t); names.add(name);
      String key = "ccue.tabOrder." + tab.name();
      if (prefs != null && prefs.getOption(key) == null) prefs.addOption(name, new Marker(key));
    }
    return names.toArray(new String[0]);
  }
}
