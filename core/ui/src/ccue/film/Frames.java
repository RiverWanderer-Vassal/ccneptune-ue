package ccue.film;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;

/** A film's frames, written as raw 3-byte BGR pictures to ffmpeg's input, each put a number of times. A film carries its
 *  module and version (core standard): the game's {@link Marker} draws it, at {@link #markAlpha} (full over the opening,
 *  none during the battle) and {@link #markScale}. */
public final class Frames {
  /** Draws the module's mark onto a frame. */
  public interface Marker { void mark(BufferedImage im, double alpha, double scale); }
  public final int fps; private final OutputStream out; private final Marker marker; private int count;
  public double markAlpha, markScale = 1;
  public Frames(OutputStream out, int fps, Marker marker) { this.out = out; this.fps = fps; this.marker = marker; }
  /** The picture, {@code n} frames long. A picture put again is never marked twice: the mark goes on a copy. */
  public void put(BufferedImage im, int n) throws IOException {
    if (n <= 0) return;
    if (marker != null && markAlpha > 0) { BufferedImage c = FilmText.copy(im); marker.mark(c, markAlpha, markScale); im = c; }
    else if (im.getType() != BufferedImage.TYPE_3BYTE_BGR) im = FilmText.copy(im);
    byte[] px = ((java.awt.image.DataBufferByte) im.getRaster().getDataBuffer()).getData();
    for (int k = 0; k < n; k++) out.write(px);
    count += n;
  }
  public int count() { return count; }
  public double seconds() { return count / (double) fps; }
}
