package ccue.film;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** A film's end (core "The film ends with its summary, then rolling credits"): the result's headings held, the battle in
 *  figures rising up under them (Mark, 2 Dec 2026: "Scroll - the end game results after the headings (battle in figures
 *  onwards)"), held to be read; then the credits rolling up the strip below the battlefield. */
public final class Ending {
  private Ending() { }
  /** The figures ({@code rolled}, drawn on a clear picture) rising from {@code winBot} until all of them show in
   *  [{@code winTop}, {@code winBot}) (centred if they fit, else their last line at the foot), over {@code still}, at
   *  {@code pxPerS}; returns the last picture. */
  public static BufferedImage scrollFigures(Frames out, BufferedImage still, BufferedImage rolled, int bodyH, int winTop, int winBot, double pxPerS) throws IOException {
    int winH = winBot - winTop, endY = bodyH <= winH ? winTop + (winH - bodyH) / 2 : winBot - bodyH;
    double dist = winBot - endY; int upF = Math.max(1, (int) Math.ceil(dist / pxPerS * out.fps));
    BufferedImage res = FilmText.copy(still);
    for (int i = 1; i <= upF; i++) {
      res = FilmText.copy(still); Graphics2D g = res.createGraphics(); g.setClip(0, winTop, still.getWidth(), winH);
      g.drawImage(rolled, 0, (int) Math.round(winBot - dist * i / (double) upF), null); g.dispose(); out.put(res, 1);
    }
    return res;
  }
  /** The credits ({@code roll}, drawn on a clear picture) rolling up through the strip from {@code stripY} to the foot,
   *  over {@code res}, at {@code pxPerS}, until they have left it, and a second more. */
  public static void rollCredits(Frames out, BufferedImage res, BufferedImage roll, int stripY, double pxPerS) throws IOException {
    int w = res.getWidth(), h = res.getHeight(), strip = h - stripY;
    int frames = (int) Math.ceil((strip + roll.getHeight()) / pxPerS * out.fps) + out.fps;
    BufferedImage mix = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    for (int i = 0; i < frames; i++) {
      Graphics2D g = mix.createGraphics(); g.drawImage(res, 0, 0, null);
      g.setClip(0, stripY, w, strip); g.drawImage(roll, 0, (int) Math.round(h - i / (double) out.fps * pxPerS), null); g.dispose();
      out.put(mix, 1);
    }
  }
}
