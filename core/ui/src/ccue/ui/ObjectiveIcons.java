// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Objective icons on the side bars (core standard "Objective icons on the side bars", from CCN UE's ObjIcon; Mark,
 * 5 Nov 2026, from the replay videos' victory banner widgets; for every module from the 29 Dec 2026 review): beside a
 * side's banner count, one icon for each objective (or group scored as one) it can score: the objective hex's terrain on
 * a hex in the side's colour while it scores (grey when not), a dashed gold ring (3 dashes a side), an hourglass badge
 * for a temporary banner, and a tag with the hexes that can score ("ALL n" in gold when the whole group is one banner,
 * "WIN" for a sudden-death objective), then the banners it gives now in the army's light tint. Faded (45%) while it
 * cannot score yet. Hover: one short line, where it is and what it gives now ({@link #tip}). When they do not all fit,
 * the scoring ones are kept first, then the others while there is room, in scenario order ({@link #fit}).
 */
public final class ObjectiveIcons {
  private ObjectiveIcons() {}
  public static final Color RING = new Color(220, 185, 80);

  /** The counts' light army tint (the videos' design sheet: #FF9696 for a red army, #96BEFF for a blue one). */
  public static Color tint(Color c) {
    if (c.getRed() > c.getBlue() + 40) return new Color(0xff9696);
    if (c.getBlue() > c.getRed() + 40) return new Color(0x96beff);
    return new Color((c.getRed() + 2 * 255) / 3, (c.getGreen() + 2 * 220) / 3, (c.getBlue() + 2 * 255) / 3);
  }
  static final Color GREY_RING = new Color(170, 170, 170);

  public static Path2D hex(double cx, double cy, double r) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 90); double x = cx + r * Math.cos(a), y = cy + r * Math.sin(a); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
    p.closePath(); return p;
  }

  public static void paint(Graphics2D g0, int x, int y, int size, BufferedImage tile, Color back, boolean temporary, String tag, float alpha) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (alpha < 1f) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
    double cx = x + size / 2.0, cy = y + size / 2.0, r = size / 2.0;
    g.setColor(back); g.fill(hex(cx, cy, r));
    if (tile != null) {
      double ir = r * 0.64; Path2D in = hex(cx, cy, ir);
      Graphics2D t = (Graphics2D) g.create(); t.clip(in);
      int tw = (int) Math.round(Math.sqrt(3) * ir), th = (int) Math.round(2 * ir);
      t.drawImage(tile, (int) Math.round(cx - tw / 2.0), (int) Math.round(cy - th / 2.0), tw, th, null);
      t.dispose();
    }
    float side = (float) r, dash = side / 5f;   // 3 dashes a side
    g.setColor(back.getRed() == back.getGreen() && back.getGreen() == back.getBlue() ? GREY_RING : RING);   // not scoring: the ring greys with the hex
    g.setStroke(new BasicStroke(Math.max(1.5f, size * 0.06f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] { dash, dash }, dash / 2));
    g.draw(hex(cx, cy, r * 0.94));
    if (temporary) {   // the hourglass badge, bottom right
      int b = Math.max(9, size * 2 / 5); int bx = x + size - b + 2, by = y + size - b + 2;
      g.setColor(new Color(0x2a1d0a)); g.fillOval(bx, by, b, b);
      g.setColor(RING); g.setStroke(new BasicStroke(1f)); g.drawOval(bx, by, b, b);
      Path2D hg = new Path2D.Double(); double m = b * 0.28;
      hg.moveTo(bx + m, by + m); hg.lineTo(bx + b - m, by + m); hg.lineTo(bx + m, by + b - m); hg.lineTo(bx + b - m, by + b - m); hg.closePath();
      g.setColor(new Color(0xf3ecd6)); g.fill(hg);
    }
    if (tag != null) {   // the white tag, top right
      Font f = new Font("SansSerif", Font.BOLD, Math.max(8, size / 3));
      g.setFont(f); FontMetrics fm = g.getFontMetrics();
      int tw = fm.stringWidth(tag) + 5, th = fm.getAscent() + 1, tx = x + size - tw + 3, ty = y - 2;
      boolean gold = tag.startsWith("ALL") || tag.equals("WIN");
      g.setColor(gold ? new Color(0xf0c03a) : Color.WHITE); g.fillRoundRect(tx, ty, tw, th, 5, 5);
      g.setColor(new Color(0x101216)); g.drawString(tag, tx + 3, ty + fm.getAscent() - 1);
    }
    g.dispose();
  }

  /** The tag: "WIN" (only sudden-death objectives), the count of hexes for a per-hex objective, "ALL n" for a group
   *  that scores only as a whole, else none. */
  public static String tag(boolean onlyWin, boolean perHex, boolean wholeGroup, int hexes) {
    if (onlyWin) return "WIN";
    if (perHex) return String.valueOf(hexes);
    if (wholeGroup && hexes > 1) return "ALL " + hexes;
    return null;
  }
  /** The hover: "<b>place</b>: Objective: wins the game / temporary / permanent Victory Banner — n now". Keys
   *  {@code ui.panel.objTipWin}, {@code .objTipTemp}, {@code .objTipPerm}, {@code .objNow} ({0} now) from the game's
   *  strings; place may be null. */
  public static String tip(String placeHtml, boolean win, boolean temporary, int now, Function<String, String> t, Function<Integer, String> nowText) {
    return (placeHtml != null ? "<b>" + placeHtml + "</b>: " : "")
      + t.apply(win ? "ui.panel.objTipWin" : temporary ? "ui.panel.objTipTemp" : "ui.panel.objTipPerm") + (win ? "" : " \u2014 " + nowText.apply(now));
  }
  /** The items that fit in room: the scoring ones first, then the others while there is room, kept in their order. */
  public static <T> List<T> fit(List<T> items, ToIntFunction<T> width, java.util.function.Predicate<T> scoring, int room) {
    int total = 0; for (T it : items) total += width.applyAsInt(it);
    if (total <= room) return new ArrayList<>(items);
    List<T> keep = new ArrayList<>(); int used = 0;
    for (boolean pass : new boolean[] { true, false }) for (T it : items) if (scoring.test(it) == pass && !keep.contains(it) && used + width.applyAsInt(it) <= room) { keep.add(it); used += width.applyAsInt(it); }
    List<T> ordered = new ArrayList<>(); for (T it : items) if (keep.contains(it)) ordered.add(it);
    return ordered;
  }
}
