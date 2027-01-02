// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;

/** Image cache. The loader maps a file name (e.g. "car_inf_hv.png") to a stream: VASSAL's archive, or a folder. */
public final class Art {
  private static Function<String, InputStream> loader = n -> Art.class.getResourceAsStream("/images/" + n);
  private static final Map<String, BufferedImage> cache = new HashMap<>();
  private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

  private Art() {}
  public static void setLoader(Function<String, InputStream> l) { loader = l; cache.clear(); }

  /** A raw resource stream (caller closes), or null. */
  public static InputStream stream(String name) { try { return loader.apply(name); } catch (Exception e) { return null; } }

  /** A text resource (e.g. card_layout.json), or null. */
  public static String text(String name) {
    try (InputStream in = loader.apply(name)) {
      return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) { return null; }
  }

  public static BufferedImage get(String name) {
    BufferedImage b = cache.get(name);
    if (b != null) return b == MISSING ? null : b;
    try (InputStream in = loader.apply(name)) {
      b = in == null ? null : ImageIO.read(in);
    } catch (Exception e) { b = null; }
    cache.put(name, b == null ? MISSING : b);
    return b;
  }
}
