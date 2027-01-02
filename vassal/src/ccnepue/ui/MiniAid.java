// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccnepue.engine.Board.*;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * The compact unit and terrain aid shown on hover and on a unit's pinned aid: in the spirit of the CCA reference
 * sheet — a name band in the unit's weight colour (green light, blue medium, red heavy) with its blocks, then one row
 * with its movement, Close Combat and Battle Back dice, ranged weapons and retreat per flag, followed by its special
 * features. Terrain gets a matching short summary.
 */
public final class MiniAid {
  private MiniAid() {}

  static String weightColour(Weight w) { return w == Weight.LIGHT ? "#4f9a3a" : w == Weight.MEDIUM ? "#3a64b8" : "#c0302a"; }
  static String th(String s) { return "<td bgcolor='#d9d9d9' align=center><font size=2><i>" + s + "</i></font></td>"; }
  static String td(String s) { return "<td align=center><b>" + s + "</b></td>"; }

  /** Name band, blocks, and the unit's values (before terrain, cards and leaders). */
  public static String unit(Game gm, Piece u) {
    Kind k = u.kind;
    StringBuilder sb = new StringBuilder();
    sb.append("<table cellspacing=0 cellpadding=2 border=0><tr><td bgcolor='").append(weightColour(k.weight)).append("' nowrap><b><font color='white'>")
      .append(I18n.piece(gm, u)).append("</font></b></td><td nowrap>&nbsp;<font size=4>");
    int full = Math.max(u.startBlocks, u.blocks);
    for (int i = 0; i < full; i++) sb.append(i < u.blocks ? "&#x25A0;" : "<font color='#aaaaaa'>&#x25A1;</font>");
    sb.append("</font></td></tr></table>");
    String move = k.moveBattle < k.move ? I18n.t("ui.aid.moveBattle", k.move, k.moveBattle) : k.moveBattle == 0 ? I18n.t("ui.aid.moveNoBattle", k.move) : String.valueOf(k.move);
    if (k.warMachine()) move = I18n.t("ui.aid.moveNoBattle", k.move);
    String cc = k.elephant() ? I18n.t("ui.aid.asTarget") : String.valueOf(k.cc);
    String ranged = u.missile() ? I18n.t("ui.aid.ranged", u.range()) : "–";
    sb.append("<table cellspacing=1 cellpadding=2 border=0><tr>").append(th(I18n.t("ui.aid.colMove"))).append(th(I18n.t("ui.aid.colClose")))
      .append(th(I18n.t("ui.aid.colBack"))).append(th(I18n.t("ui.aid.colRanged"))).append(th(I18n.t("ui.aid.colRetreat")))
      .append("</tr><tr>").append(td(move)).append(td(cc)).append(td(k.elephant() ? I18n.t("ui.aid.asTarget") : String.valueOf(k.battleBack)))
      .append(td(ranged)).append(td(String.valueOf(k.retreat))).append("</tr></table>");
    List<String> notes = new ArrayList<>();
    if (k.fullStrengthBonus()) notes.add(I18n.t("ui.aid.fullStrength"));
    if (!k.swordHits()) notes.add(I18n.t("ui.aid.noSwords"));
    if (k.ignoresSwords() == 1) notes.add(I18n.t("ui.aid.ignoreSword"));
    if (k.elephant()) notes.add(I18n.t("ui.aid.elephant"));
    if (k.camel()) notes.add(I18n.t("ui.aid.camel"));
    if (k.warMachine()) notes.add(I18n.t("ui.aid.warMachine"));
    if (k == Kind.LS) notes.add(I18n.t("ui.aid.evade"));
    else if (k == Kind.MS) notes.add(I18n.t("ui.aid.evadeHeavy"));
    if (k.bonusWithoutLeader()) notes.add(I18n.t("ui.aid.bonus"));
    if (k.forestFighter()) notes.add(I18n.t("ui.aid.forest"));
    if (u.noRanged) notes.add(I18n.t("ui.aid.noRanged"));
    if (u.bow) notes.add(I18n.t("ui.aid.bow"));
    if (u.special != null) notes.add(I18n.t("ui.aid.special", u.special));
    Piece l = gm.attachedLeader(u);
    if (l != null) notes.add(I18n.t("ui.aid.leader", I18n.piece(gm, l)));
    if (!notes.isEmpty()) sb.append("<font size=2>• ").append(String.join("<br>• ", notes)).append("</font>");
    return sb.toString();
  }

  /** Terrain: its name and how it affects movement and battle. */
  public static String terrain(Game gm, Hex h) {
    Terrain t = gm.board.terrain(h);
    ccue.ui.TerrainByRule.Shown sh = TerrainNames.of(gm, h);   // as a special rule names it (core TerrainByRule)
    StringBuilder sb = new StringBuilder("<b>").append(sh.title).append("</b>");
    if (sh.note != null) sb.append(" <font size=2><i>").append(sh.note).append("</i></font>");
    if (I18n.has("ui.aid.terrain." + t.name())) sb.append("<br><font size=2>").append(I18n.t("ui.aid.terrain." + t.name())).append("</font>");
    if (gm.board.hasRamparts(h)) sb.append("<br><font size=2>").append(I18n.t("ui.aid.ramparts")).append("</font>");
    return sb.toString();
  }
}
