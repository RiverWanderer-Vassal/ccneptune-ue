// SPDX-License-Identifier: LGPL-2.1-only
package ccnepue.ui;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Help › Find a copy: Neptune is an unofficial variant played with the components of Commands & Colors: Ancients, so the
 * window shows that base game (GMT page p-1250, BoardGameGeek 14105, as CCA UE's Boxes) in core's {@link ccue.ui.Boxes},
 * with a line saying Neptune's own cards are not sold. Only the link: nothing in the module asks whether the box is owned
 * (coordinator's choice, 29 Dec 2026, easy to change). Cover: art/box_base.jpg (art-gmt cc-ancients box cover).
 */
public final class GmtBoxes {
  private GmtBoxes() { }
  static BufferedImage cover() {
    try (java.io.InputStream in = Art.stream("box_base.jpg")) { return in == null ? null : javax.imageio.ImageIO.read(in); }
    catch (Exception e) { return null; }
  }
  public static List<ccue.ui.Boxes.Box> all() {
    return List.of(new ccue.ui.Boxes.Box("Commands & Colors: Ancients<br>(" + I18n.t("ui.box.base") + ")", cover(),
        "https://www.gmtgames.com/p-1250-commands-colors-ancients.aspx", "Commands & Colors Ancients", 14105));
  }
  /** The Find a copy window near {@code near}. */
  public static void show(Component near) {
    ccue.ui.Boxes.show(near, I18n.t("ui.find.title"), I18n.t("ui.find.head"), I18n.t("ui.boxes.close"),
        b -> I18n.t("ui.find.tip", b.title.replace("<br>", " ")), s -> I18n.t("ui.find.linkTip", s), all());
  }
}
