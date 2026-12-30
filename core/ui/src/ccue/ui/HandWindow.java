package ccue.ui;

import java.awt.Color;
import java.text.MessageFormat;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.border.Border;

/**
 * The hand in a window of its own (Mark, 30 Dec 2026, from Ancients' hand window: "army hand could be the window title
 * rather than a side bar", then "on hands, a border inside the window to show the main side colour ?" and, on the
 * mock-up, "French hand (not French: cards). ok."). The window's title names whose hand it is ("French hand"), a band
 * of that army's colour runs inside the window's edge, and no name or count panel sits beside the cards: the side bar
 * already shows the count, and the cards get the room. When one player holds both hands, the title and band change
 * together as the hand shown switches: call {@link #show} on every repaint of the hand.
 */
public final class HandWindow {
  private HandWindow() { }

  /** The band's width inside the window's edge, in pixels. */
  public static final int BAND = 4;

  /** English for core's key. */
  public static final String KEY = "ui.hand.title", EN = "{0} hand";

  /** The title: "<army> hand", in the game's words (its {@code ui.hand.title}, "{0} hand") or English. */
  public static String title(Strings game, String army) {
    String v = null;
    if (game != null) try { v = game.t(KEY, army); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(KEY)) return v;
    return MessageFormat.format(EN, army);
  }

  /** The band of the army's colour inside the edge, as a border for the window's content pane. */
  public static Border band(Color army) { return BorderFactory.createMatteBorder(BAND, BAND, BAND, BAND, army); }

  /** Sets the window's title and band for the hand shown now; changes nothing when both are as they were. */
  public static void show(JDialog win, JComponent content, Strings game, String army, Color colour) {
    if (win == null) return;
    String t = title(game, army);
    if (!t.equals(win.getTitle())) win.setTitle(t);
    if (content != null && !(colour.equals(content.getClientProperty(PROP)))) {
      content.setBorder(band(colour)); content.putClientProperty(PROP, colour); content.revalidate(); content.repaint();
    }
  }
  private static final String PROP = "ccue.handWindow.colour";
}
