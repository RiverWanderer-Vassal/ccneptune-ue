// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.io.File;
import javax.imageio.ImageIO;

/** Opening positions as pictures (terrain, river, coast, wall and rampart tiles):  Previews <out dir> <code>… */
public final class Previews {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    new File(a[0]).mkdirs();
    for (int i = 1; i < a.length; i++) ImageIO.write(BoardCanvas.preview(new Game(Scenario.parse(Scenarios.text(a[i]))), 1400), "png", new File(a[0], "preview_" + a[i] + ".png"));
    System.exit(0);
  }
}
