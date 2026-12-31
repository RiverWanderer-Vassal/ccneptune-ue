// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccnepue.engine.Board.Hex;
import ccnepue.engine.Board.Terrain;

/**
 * Terrain named as a scenario's special rule names it (core standard "Terrain a special rule changes is described by that
 * rule", v0.210.1; Mark, 31 Dec 2026), through core {@link ccue.ui.TerrainByRule}. No Neptune scenario's rule renames or
 * changes a tile (project files terrain-names/summary.md: Arginusae's islands are already "Island"), so every hex gives
 * its tile's own name; a battle whose rule does so adds its hexes in {@link #rule}.
 */
public final class TerrainNames {
  private TerrainNames() { }

  /** What a special rule makes of a hex: its own name (an i18n key, or null) and whether it plays differently. */
  static final class Rule { final String nameKey; final boolean changed; Rule(String n, boolean c) { nameKey = n; changed = c; } }
  static final Rule NONE = new Rule(null, false);
  /** No Neptune scenario has one yet. */
  static Rule rule(Game g, Hex h) { return NONE; }

  /** The words for one hex. */
  public static ccue.ui.TerrainByRule.Shown of(Game g, Hex h) { return of(g, h, g.board.terrain(h)); }
  static ccue.ui.TerrainByRule.Shown of(Game g, Hex h, Terrain t) {
    Rule r = h == null ? NONE : rule(g, h);
    return ccue.ui.TerrainByRule.of(I18n.t("terrain." + t.name()), r.nameKey == null ? null : I18n.t(r.nameKey), r.changed, (k, a) -> I18n.has(k) ? I18n.t(k, a) : null);
  }
  /** The title alone (a tour's heading). */
  public static String title(Game g, Hex h, Terrain t) { return of(g, h, t).title; }
}
