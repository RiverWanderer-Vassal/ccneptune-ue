package ccue.ui;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Hover text for a painted component (a side bar, a card row): while painting, each region that should explain itself
 * is added with its text; {@code getToolTipText(MouseEvent)} then asks for the text under the pointer. From CCN UE's side
 * bars (cc-ue-core docs/seeding.md, audit of 16 Nov 2026; standards: "Hover text"). The game supplies the text.
 *
 * <pre>
 *   final HoverRegions tips = new HoverRegions();
 *   protected void paintComponent(Graphics g) { tips.clear(); ... tips.add(r, I18n.t("ui.bar.hand", n)); }
 *   public String getToolTipText(MouseEvent e) { return tips.at(e.getPoint()); }
 * </pre>
 */
public final class HoverRegions {
  private final List<Rectangle> at = new ArrayList<>();
  private final List<String> text = new ArrayList<>();
  /** Forget the regions (at the start of each paint). */
  public void clear() { at.clear(); text.clear(); }
  /** A region and its text (null or empty text adds nothing). */
  public void add(Rectangle r, String t) { if (r != null && t != null && !t.isEmpty()) { at.add(new Rectangle(r)); text.add(t); } }
  /** The text of the last-added region under p (the one painted on top), or null. */
  public String at(Point p) { for (int i = at.size() - 1; i >= 0; i--) if (at.get(i).contains(p)) return text.get(i); return null; }
  public int size() { return at.size(); }
}
