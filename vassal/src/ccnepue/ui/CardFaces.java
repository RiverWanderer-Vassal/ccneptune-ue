// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.Card;
import java.awt.image.BufferedImage;

/** Command card faces: the GMT card scans of the v4 module (400 × 585), by file name. */
public final class CardFaces {
  private CardFaces() {}

  /** The scan's file name for a card. */
  public static String file(Card c) {
    switch (c) {
      case PROBE_LEFT: return "CC_Probe_Left.gif"; case PROBE_CENTER: return "CC_Probe_Center.gif"; case PROBE_RIGHT: return "CC_Probe_Right.gif";
      case ADVANCE_LEFT: return "CC_Advance_Left.gif"; case ADVANCE_CENTER: return "CC_Advance_Center.gif"; case ADVANCE_RIGHT: return "CC_Advance_Right.gif";
      case ASSAULT_LEFT: return "CC_Assault_left.gif"; case ASSAULT_CENTER: return "CC_Assault_center.gif"; case ASSAULT_RIGHT: return "CC_Assault_right.gif";
      case TRIDENT: return "CC_Trident.gif"; case FORWARD: return "CC_Forward.gif"; case PERIPLOUS: return "CC_Periplous.gif";
      case ORDER_LIGHT: return "CC_Light_Ships.gif"; case ORDER_MEDIUM: return "CC_Medium_Ship.gif"; case ORDER_HEAVY: return "CC_Heavy_Ships.gif";
      case LEADERSHIP_ANY: return "CC_Leadership_Any_Section.gif";
      case INSPIRED_LEFT: return "CC_Inspired_Left_Navarch.gif"; case INSPIRED_CENTER: return "CC_Inspired_Center_Navarch.gif"; case INSPIRED_RIGHT: return "CC_Inspired_Right_Navarch.gif";
      case BOARDING: return "CC_Boarding.png"; case RAMMING_SPEED: return "CC_Ramming_speed.gif"; case ARCHERS: return "CC_Archers.gif";
      case COUNTER_ATTACK: return "CC_Counterattack.gif"; case FIRE_ATTACK: return "CC_Fire_Attack.gif"; case NEPTUNES_WRATH: return "CC_Neptunes_Wrath2.gif";
      case METOPON: return "CC_Metopon.gif"; case RALLY: return "CC_Rally2.gif"; case SCOUT: return "CC_Scout.gif"; case SHEARING: return "CC_Shearing.gif";
      case REINFORCED_RAMS: return "CC_Reinforced_Rams2.gif"; case SWELL: return "CC_Swell.gif"; case SQUALL: return "CC_Squall.gif";
      default: return c.title + ".gif";   // "Coordinated Attack.gif", "Order Light Troops.gif", "I Am Spartacus.gif" …
    }
  }
  /** Epic Ancients II battles show the Epic deck's own cards (epic_card_*.gif). */
  public static boolean epic;
  public static String epicFile(Card c) {
    String n = c.name();
    if (n.matches("ORDER_[1-4]_(LEFT|CENTER|RIGHT)")) return "epic_card_" + n.toLowerCase(java.util.Locale.ROOT) + ".gif";
    if (c == Card.ORDER_MOUNTED) return "epic_card_order_mounted.gif";
    return "epic_card_" + c.title.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_") + ".gif";
  }
  public static BufferedImage image(Card c) {
    if (c.isHidden()) return back();   // hidden hands: a card this computer may not see
    if (c == null) return null;
    if (epic) { BufferedImage e = Art.get(epicFile(c)); if (e != null) return e; }
    return Art.get(file(c));
  }
  public static BufferedImage back() { if (epic) { BufferedImage e = Art.get("epic_card_epic_backside.gif"); if (e != null) return e; } return Art.get("Command_card_back.png"); }
}
