// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's frame (core BrowserFrame, v0.256.0 and v0.258.0): the real browser in a window at each of core's
 * check sizes (1440 x 875, 1280 x 700), with every way in shown (Join a game…, Open a file…, New scenario…). Core's
 * BrowserFrame.walkModes presses each play mode and must find nothing wrong: left column, middle, set-up column on the
 * right, Start at its foot, nothing cut off. With the argument "mac" it runs with fonts as the Mac draws them
 * (BrowserFrame.macFonts; run it as its own process). With -Dpics=dir it also saves dir/browser_N01_WxH.png.
 *   xvfb-run -a java -Dccnepue.art=art -cp "build/mod:$V/*" ccnepue.ui.BrowserFrameCheck [mac]
 */
public final class BrowserFrameCheck {
  static int bad, ok;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    if (Scenarios.all().isEmpty()) Scenarios.setLoader(n -> { try { return new java.io.FileInputStream("engine/src/" + n); } catch (java.io.IOException e) { return null; } });   // run from the repository, as test-all does
    boolean mac = a.length > 0 && a[0].equals("mac");
    if (mac) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
    ScenarioBrowser.onJoin = () -> { }; ScenarioBrowser.onOpen = () -> { }; ScenarioBrowser.onNewScenario = c -> { };
    String pics = System.getProperty("pics");
    final ScenarioBrowser[] hold = new ScenarioBrowser[1]; final JFrame[] frame = new JFrame[1];
    for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES) {
      String at = size[0] + "x" + size[1] + (mac ? ", Mac fonts" : "");
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(b); f.setSize(size[0], size[1]); f.setVisible(true);
        boolean found = false; for (Scenario s : b.all) if (s.code.equals("N01")) { b.select(s); found = true; }
        if (!found) { System.out.println("FAULT no battle N01 in the browser"); bad++; }
        f.validate();
        hold[0] = b; frame[0] = f;
      });
      Thread.sleep(500);   // the set-up column lays itself out again at its width (BrowserFrame.Column)
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = hold[0];
        frame[0].validate();
        if (pics != null) try {
          new File(pics).mkdirs();
          BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
          Graphics2D g = im.createGraphics(); b.printAll(g); g.dispose();
          javax.imageio.ImageIO.write(im, "png", new File(pics, "browser_N01_" + size[0] + "x" + size[1] + (mac ? "_mac" : "") + ".png"));
        } catch (Exception e) { throw new RuntimeException(e); }
        List<String> f = ccue.ui.BrowserFrame.walkModes(b, b.start);
        // the battle's details wrap to the middle column (no sideways scrolling)
        if (b.detailsPane != null && b.details.getPreferredSize().width > b.detailsPane.getViewport().getWidth() + 1) { f = new ArrayList<>(f); f.add("the battle's details are wider than their column (" + b.details.getPreferredSize().width + " of " + b.detailsPane.getViewport().getWidth() + " px)"); }
        for (String x : f) { System.out.println("FAULT " + at + ": " + x); bad++; }
        if (f.isEmpty()) { ok++; System.out.println("ok " + at + ": every play mode"); }
        frame[0].dispose();
      });
    }
    // Recently played (core RecentlyPlayed, v0.262.0): with each length filter set too, the list shows exactly what core says
    if (!mac) {
      java.io.File store = java.io.File.createTempFile("nep-recent", ".txt"); store.delete(); store.deleteOnExit();
      ccue.ui.RecentlyPlayed r = new ccue.ui.RecentlyPlayed(store);
      long t0 = System.currentTimeMillis();
      r.played("N02", t0 - 9 * 86400000L); r.played("X99", t0 - 5 * 86400000L); r.played("N05", t0 - 86400000L); r.played("N01", t0);
      ScenarioBrowser.recent = r;
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        b.groupBy.setSelectedItem(I18n.t("ui.recent.group"));
        if (b.by() != ccue.ui.ScenarioGroups.BY_RECENT) { System.out.println("FAULT Recently played could not be chosen"); bad++; }
        for (int len = 0; len < b.lengthFilter.getItemCount(); len++) {
          b.lengthFilter.setSelectedIndex(len);
          List<String> shown = b.shownCodes();
          List<String> f = ccue.ui.RecentlyPlayed.check(shown, r, c -> { Scenario x = b.scenario(c); return x != null && b.passes(x, ""); });
          for (String x : f) { System.out.println("FAULT Recently played, length " + len + ": " + x); bad++; }
          if (f.isEmpty()) { ok++; System.out.println("ok Recently played, length " + len + ": " + shown); }
        }
        { b.lengthFilter.setSelectedIndex(0); if (!b.shownCodes().equals(Arrays.asList("N01", "N05", "N02"))) { System.out.println("FAULT Recently played lists " + b.shownCodes() + ", not N01, N05, N02"); bad++; } }
      });
      ScenarioBrowser.recent = new ccue.ui.RecentlyPlayed(java.io.File.createTempFile("nep-none", ".txt"));
      SwingUtilities.invokeAndWait(() -> {   // nothing played: the choice stays greyed and cannot be chosen
        ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), null, Collections.emptySet(), "check", (x, y) -> { });
        b.groupBy.setSelectedItem(I18n.t("ui.recent.group"));
        if (b.by() == ccue.ui.ScenarioGroups.BY_RECENT) { System.out.println("FAULT Recently played chosen with nothing played"); bad++; } else ok++;
      });
    }
    System.out.println("RESULT browser frame: " + ok + " checks OK, " + bad + " faults" + (bad == 0 ? ": ALL OK" : ""));
    System.exit(bad == 0 ? 0 : 1);
  }
}
