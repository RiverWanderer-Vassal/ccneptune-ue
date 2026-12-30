// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** A unit's actions in its right-click menu (Mark, 30 Dec 2026, on Samurai Battles' "Play Spirit of Haya-Ji on the selected
 *  unit": "we do have unit commands in ccn. also, ergonomically - play selects unit - then plays, so a right click menu would
 *  provide a quick way to do the action in minimum clicks (right-click, choose option, release)").
 *  <p>The prompt strip stays the one place a game builds its answers: a button that acts on the selected unit is marked
 *  with {@link #forUnit}. On a right-click on one of its own units the game selects that unit, rebuilds the strip as it
 *  would for a left-click, and calls {@link #mirror}, which puts each marked button into the menu under the hex's title,
 *  with the same words, picture, hover and availability (a greyed one stays greyed with its reason). Choosing an item
 *  presses the button, so the strip's rules apply unchanged. The menu opens on the press, so press, drag to the item and
 *  release chooses it (Swing's popup does this), as does a click on the item. */
public final class UnitMenu {
  private UnitMenu() {}
  static final String KEY = "ccue.unitMenu";

  /** Marks a strip button as acting on the selected unit; returns it. */
  public static <B extends AbstractButton> B forUnit(B b) { b.putClientProperty(KEY, Boolean.TRUE); return b; }
  public static boolean isForUnit(AbstractButton b) { return Boolean.TRUE.equals(b.getClientProperty(KEY)); }

  /** The marked buttons in {@code strip} (searched through its children), in their order there. */
  public static List<AbstractButton> marked(Container strip) {
    List<AbstractButton> out = new ArrayList<>(); collect(strip, out); return out;
  }
  private static void collect(Container c, List<AbstractButton> out) {
    for (Component k : c.getComponents()) {
      if (k instanceof AbstractButton && isForUnit((AbstractButton) k) && k.isVisible()) out.add((AbstractButton) k);
      if (k instanceof Container) collect((Container) k, out);
    }
  }

  /** Adds the strip's unit actions to {@code menu} (a separator first when it already has items); returns how many. */
  public static int mirror(JPopupMenu menu, Container strip) {
    List<AbstractButton> bs = marked(strip);
    if (bs.isEmpty()) return 0;
    if (menu.getComponentCount() > 0) menu.addSeparator();
    for (AbstractButton b : bs) menu.add(item(b));
    return bs.size();
  }

  /** One menu item standing for {@code b}. */
  public static JMenuItem item(AbstractButton b) {
    String text = b instanceof JButton ? PromptKit.text((JButton) b) : b.getText();
    JMenuItem it = new JMenuItem(plain(text), b.getIcon());
    boolean on = b.isEnabled() && !(b instanceof JButton && FrontDoor.suppressed((JButton) b));
    it.setEnabled(on);
    it.setToolTipText(b.getToolTipText());
    it.addActionListener(e -> b.doClick(0));
    return it;
  }

  /** A label's text with any HTML tags dropped and its line breaks as spaces (a two-line button reads as one line). */
  static String plain(String s) {
    if (s == null) return "";
    return s.replaceAll("(?i)<br\\s*/?>", " ").replaceAll("<[^>]*>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replaceAll("\\s+", " ").trim();
  }
}
