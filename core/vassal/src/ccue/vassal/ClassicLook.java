// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.vassal;

import VASSAL.build.GameModule;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.configure.Configurer;
import VASSAL.configure.StringConfigurer;
import VASSAL.configure.StringEnumConfigurer;

import java.util.*;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/**
 * The Classic Vassal look (Mark, 28 Nov 2026, of Napoleonics' v4 players: they "must be presented with this toolbar, with
 * the same underlying features. access to new features will be via a master option"; 31 Dec 2026: "work out a core
 * approach, based on how CCNue handles this requirement"). Core keeps what every game shares; each game keeps its classic
 * module's own buttons, their order, icons and actions.
 *
 * <ul>
 * <li><b>The look setting:</b> Look (Ultimate Edition, or Classic Vassal as the game's classic module), kept as a code
 * {@code V4} / {@code NEW} under {@code <prefix>STYLE} so it holds whatever the language, shown as {@code <prefix>LOOK_SHOWN};
 * under it the master option {@code <prefix>UE_FEATURES} "Ultimate Edition features", which brings the module's own
 * toolbar and settings back. A change says the settings list follows at the next opening.</li>
 * <li><b>The settings filter:</b> in the classic look only the settings the game names ({@link Host#classicKeys}) are
 * shown; every other setting is still made, keeps its value and works as before, unseen ({@link #add}). Decided once,
 * when the settings are made.</li>
 * <li><b>The Quick setup bridge:</b> the answer "Like &lt;the classic module&gt;" ({@code Profile.Look.V4}) starts the look
 * ({@link #cameFromClassic}); a later change of that answer moves it ({@link #fromQuickSetup}).</li>
 * <li><b>The toolbar:</b> {@link #on()} says whether the classic buttons show now; the game lays them out once and shows
 * them on the battlefield only (its PreGameBar), with its own Ultimate Edition buttons hidden while they show.</li>
 * </ul>
 * The classic module is looked for on the computer by {@link EarlierModules}. Game-neutral.
 */
public final class ClassicLook {
  /** What the game supplies. */
  public interface Host {
    /** The game's preference prefix, e.g. "ccsbue.". */
    String prefix();
    /** A word in the player's language, or null for core's English ({@link #EN}). */
    default String text(String key, Object... args) { return null; }
    /** The game's name for its classic module, as it reads after "as" ("the classic Samurai Battles module"). */
    String classicModule();
    /** The settings (full keys) still shown in the classic look, besides the look's own two. */
    Set<String> classicKeys();
    /** The Guest build: no classic look. */
    default boolean guest() { return false; }
    /** The look changed (the game lays its toolbar out again). */
    void applied(boolean classic);
    /** Marks a setting as a branch of another, greyed while the parent is off (the game's sub-option rule). */
    default void subOf(Configurer child, BooleanSupplier parentOn, Configurer parent) { }
    /** The setting goes on the game's list of settings it can put back (What I've changed). */
    default void restorable(Configurer c, Object def, String name) { }
    /** A short note to the player (the settings list follows at the next opening). */
    default void note(String text) { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(text); }
  }

  /** A setting's branch mark in Preferences (core standard of 14 Dec 2026). */
  public static final String SUB_MARK = "    \u2514 ";

  final Host host; final GameModule gm;
  Boolean classicSettings;
  StringEnumConfigurer look; BooleanConfigurer ueFeatures; StringConfigurer code;
  boolean on, noted;

  public ClassicLook(GameModule gm, Host host) { this.gm = gm; this.host = host; }

  /** Whether this opening shows only the classic settings (stored look Classic, without Ultimate Edition features). */
  public boolean classicSettings() {
    if (classicSettings == null) {
      boolean v = false;
      try { v = !host.guest() && "V4".equals(gm.getPrefs().getStoredValue(host.prefix() + "STYLE")) && !"true".equalsIgnoreCase(String.valueOf(gm.getPrefs().getStoredValue(host.prefix() + "UE_FEATURES"))); }
      catch (RuntimeException e) { v = false; }
      classicSettings = v;
    }
    return classicSettings;
  }
  /** Whether a setting is shown in its tab this opening. A setting without a key (a row of buttons) always is. */
  public boolean shown(Configurer c) {
    if (!classicSettings() || c.getKey() == null) return true;
    String k = c.getKey();
    return k.equals(host.prefix() + "LOOK_SHOWN") || k.equals(host.prefix() + "UE_FEATURES") || host.classicKeys().contains(k);
  }
  /** Adds a setting to its tab, or unseen in the classic look when it is not one of the classic few. */
  public void add(String tab, Configurer c) { gm.getPrefs().addOption(tab != null && shown(c) ? tab : null, c); }

  /** Makes the look's settings in {@code tab}; {@code cameFromClassic} is the start for a player who never set it. */
  public void settings(String tab, boolean cameFromClassic) {
    if (host.guest()) return;
    String[] looks = { t("ui.classicLook.ue"), t("ui.classicLook.classic", host.classicModule()) };
    code = new StringConfigurer(host.prefix() + "STYLE", "", cameFromClassic ? "V4" : "NEW");
    gm.getPrefs().addOption(null, code);
    look = new StringEnumConfigurer(host.prefix() + "LOOK_SHOWN", t("ui.classicLook.label"), looks);
    add(tab, look);
    look.setValue(looks["V4".equals(code.getValueString()) ? 1 : 0]);
    look.addPropertyChangeListener(e -> code.setValue(looks[1].equals(look.getValueString()) ? "V4" : "NEW"));
    ueFeatures = new BooleanConfigurer(host.prefix() + "UE_FEATURES", SUB_MARK + t("ui.classicLook.ueFeatures"), Boolean.FALSE);
    add(tab, ueFeatures);
    host.restorable(ueFeatures, Boolean.FALSE, t("ui.classicLook.ueFeatures"));
    host.subOf(ueFeatures, () -> looks[1].equals(look.getValueString()), look);
    look.addPropertyChangeListener(e -> SwingUtilities.invokeLater(this::apply));
    ueFeatures.addPropertyChangeListener(e -> SwingUtilities.invokeLater(this::apply));
    apply();
  }
  /** Whether the classic buttons show now. */
  public boolean on() { return on; }
  void apply() {
    boolean want = look != null && "V4".equals(code.getValueString()) && !Boolean.TRUE.equals(ueFeatures.getValue());
    if (on != want && classicSettings != null && classicSettings != want && !noted) { noted = true; host.note(t("ui.classicLook.next")); }
    on = want;
    host.applied(want);
  }
  /** The Quick setup's look changed: the look follows ({@code true}: like the classic module). */
  public void fromQuickSetup(boolean classic) {
    if (look == null) return;
    String[] vals = { t("ui.classicLook.ue"), t("ui.classicLook.classic", host.classicModule()) };
    String want = vals[classic ? 1 : 0];
    if (!want.equals(look.getValueString())) look.setValue(want);
  }
  /** Whether the Quick setup's stored answers are the classic look. */
  public static boolean cameFromClassic(ccue.setup.Profile stored) { return stored != null && stored.look == ccue.setup.Profile.Look.V4; }

  String t(String key, Object... args) {
    String s = host.text(key, args);
    if (s != null && !s.equals(key)) return s;
    String en = EN.getOrDefault(key, key);
    return args.length == 0 ? en : java.text.MessageFormat.format(en.replace("'", "''"), args);
  }
  /** The look's words in English (keys {@code ui.classicLook.*}); games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.classicLook.label", "Look");
    m.put("ui.classicLook.ue", "Ultimate Edition");
    m.put("ui.classicLook.classic", "Classic Vassal (as {0})");
    m.put("ui.classicLook.ueFeatures", "Ultimate Edition features (this module's own toolbar and settings)");
    m.put("ui.classicLook.next", "The settings list follows the new look when the module next opens.");
    EN = Collections.unmodifiableMap(m);
  }
}
