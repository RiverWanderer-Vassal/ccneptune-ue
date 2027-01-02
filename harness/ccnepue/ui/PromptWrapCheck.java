// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The prompt's question never lies under its answers (core PromptWrap, v0.259.0): the real prompt strip of a battle in a
 * window at each of core's check sizes (1440 x 875, 1280 x 700), in German and French (the longest of Neptune's languages),
 * the longest questions the strip asks, with none, one, the four widest and seven answers. After the strip's own wrapping
 * (GamePanel.wrapPrompt) core's PromptWrap.overlaps must find nothing: the question not under any button, not cut.
 * With the argument "mac" it runs with fonts as the Mac draws them (BrowserFrame.macFonts; run it as its own process).
 *   xvfb-run -a java -Dccnepue.art=art -cp "build/mod:$V/*" ccnepue.ui.PromptWrapCheck [mac]
 */
public final class PromptWrapCheck {
  static int bad, ok, stackedN;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnepue.art", "art"));
    if (Scenarios.all().isEmpty()) Scenarios.setLoader(n -> { try { return new java.io.FileInputStream("engine/src/" + n); } catch (java.io.IOException e) { return null; } });   // run from the repository, as test-all does
    boolean mac = a.length > 0 && a[0].equals("mac");
    if (mac) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
    Scenario sc = Scenario.parse(Scenarios.all().get("N01"));
    Game g = new Game(sc, new Random(1)); g.start(Collections.emptySet());
    Standalone s = new Standalone(g); JFrame[] fr = new JFrame[1]; GamePanel[] gp = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { gp[0] = new GamePanel(s); s.panel = gp[0]; gp[0].tourStep = -1; gp[0].tourShown = true;
      fr[0] = new JFrame("prompt"); fr[0].setContentPane(gp[0]); fr[0].setBounds(0, 0, 1440, 875); fr[0].setVisible(true); gp[0].refresh(); });
    GamePanel p = gp[0];
    String ship = null; for (Piece q : g.pieces()) if (!q.isLeader()) { ship = I18n.piece(g, q); break; }
    final String sh = ship, side = I18n.side(g, ccue.engine.Side.BOTTOM);
    for (String lang : new String[] { "de", "fr" }) {
      I18n.setLanguage(lang);
      // the strip's longest questions: the move and battle hints with a ship named, Start game's line, and the longest
      // plain question texts
      List<String> qs = new ArrayList<>();
      qs.add(I18n.t("ui.panel.moveHint", side, sh)); qs.add(I18n.t("ui.panel.combatHint", side, sh));
      qs.add(I18n.t("ui.panel.ready", I18n.text().scenarioPart(sc, "name"), I18n.t("ui.panel.readyRules", 3)));
      qs.add(I18n.t("ui.panel.clickCard", side));
      // the widest answers: the responses' words, longest first
      List<String> words = new ArrayList<>();
      for (String k : new String[] { "RRAMS", "ARCHERS", "READY", "NO_BACK", "BACK", "STAY", "OK" }) if (I18n.has("ui.panel.respond." + k)) words.add(I18n.t("ui.panel.respond." + k));
      words.add(I18n.t("ui.chooser.cancel"));
      words.sort((x, y) -> y.length() - x.length());
      for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES)
        for (String q : qs)
          for (int n : new int[] { 0, 1, 4, 7 }) {
            String at = lang + " " + size[0] + "x" + size[1] + (mac ? " Mac fonts" : "") + ", " + n + " answers, \"" + q.substring(0, Math.min(30, q.length())) + "…\"";
            SwingUtilities.invokeAndWait(() -> {
              fr[0].setSize(size[0], size[1]); fr[0].validate();
              p.promptButtons.removeAll(); p.fixed.removeAll();   // only this case's answers
              for (int i = 0; i < n; i++) p.promptButtons.add(ccue.ui.PromptKit.button(words.get(i % words.size()), i == 0 ? ccue.ui.PromptKit.Role.GO : ccue.ui.PromptKit.Role.OPTIONAL, null, () -> { }));
              p.promptText.setText("<html>" + q + "</html>");
              p.answers.invalidate(); fr[0].validate();
              p.wrapPrompt(); p.prompt.revalidate(); fr[0].validate();
              List<String> f = ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText);
              for (String x : f) { System.out.println("FAULT " + at + ": " + x); bad++; }
              if (f.isEmpty()) ok++;
              if (p.stacked) stackedN++;
              if (System.getProperty("debug") != null) System.out.println(at + " strip=" + p.prompt.getWidth() + " answers=" + p.answers.getPreferredSize().width + " tag=" + p.promptTag.isVisible() + "/" + p.promptTag.getPreferredSize().width + " stacked=" + p.stacked);
            });
          }
    }
    System.out.println("RESULT prompt wrap: " + ok + " OK (" + stackedN + " with the answers below), " + bad + " faults" + (bad == 0 ? ": ALL OK" : ""));
    System.exit(bad == 0 ? 0 : 1);
  }
}
