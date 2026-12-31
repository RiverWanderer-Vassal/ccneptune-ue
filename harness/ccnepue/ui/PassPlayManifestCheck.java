package ccnepue.ui;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.ui.CardManifest;
import ccue.ui.ManifestPrivacy;
/**
 * The card manifest in pass and play, on screen (xvfb; Mark, 31 Dec 2026: the manifest must reveal nothing a player
 * doesn't know). One window holds the game with both sides here and pass and play on, the manifest window is open, and
 * random play runs. At each step: (1) the manifest lists only the hand of the side whose player last pressed, and none
 * while a hand-over is due (core ManifestPrivacy, with the unknown cards redealt); (2) whenever the screen is covered,
 * the manifest window is covered too; (3) the manifest window's own list, read after its refresh, has no more cards in
 * hand than that side holds; (4) the same with the game window minimised over a hand-over and brought back. The cover's
 * button is pressed like the next player. Prints ALL OK.
 */
public final class PassPlayManifestCheck {
  static JDialog manifest() throws Exception {
    java.lang.reflect.Field f = CardManifest.class.getDeclaredField("open"); f.setAccessible(true);
    @SuppressWarnings("unchecked") Map<String, JDialog> m = (Map<String, JDialog>) f.get(null);
    return m.get("ccnepue/manifest-test");
  }
  static boolean covered(Window w) {
    if (!(w instanceof RootPaneContainer) || !w.isShowing()) return true;   // not on screen: nothing to see
    for (Component c : ((RootPaneContainer) w).getRootPane().getLayeredPane().getComponentsInLayer(JLayeredPane.MODAL_LAYER))
      if (c.isVisible() && c.getClass().getName().endsWith("HandOver$Cover")) return true;
    return false;
  }
  static JButton coverButton(Window w) {
    for (Component c : ((RootPaneContainer) w).getRootPane().getLayeredPane().getComponentsInLayer(JLayeredPane.MODAL_LAYER))
      if (c.getClass().getName().endsWith("HandOver$Cover")) { Deque<Component> q = new ArrayDeque<>(Arrays.asList(((Container) c).getComponents()));
        while (!q.isEmpty()) { Component b = q.poll(); if (b instanceof JButton && b.isShowing()) return (JButton) b; if (b instanceof Container) q.addAll(Arrays.asList(((Container) b).getComponents())); } }
    return null;
  }
  static int inHand(JDialog d) {
    JTree t = null; Deque<Component> q = new ArrayDeque<>(Arrays.asList(d.getContentPane().getComponents()));
    while (!q.isEmpty()) { Component c = q.pop(); if (c instanceof JTree) { t = (JTree) c; break; } if (c instanceof Container) q.addAll(Arrays.asList(((Container) c).getComponents())); }
    if (t == null) return -1;
    for (int i = 0; i < t.getRowCount(); i++) t.expandRow(i);
    int n = 0; String word = I18n.t("ui.manifest.IN_HAND");
    for (int i = 0; i < t.getRowCount(); i++) { String s = String.valueOf(t.getPathForRow(i).getLastPathComponent()).replaceAll("<[^>]*>", "");
      if (s.contains(word)) { java.util.regex.Matcher mt = java.util.regex.Pattern.compile("(\\d+)\\s*$").matcher(s.trim()); if (mt.find()) n += Integer.parseInt(mt.group(1)); } }
    return n;
  }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { t.printStackTrace(); System.out.println("FAILED (crashed)"); System.exit(2); }
  }
  static void run(String[] a) throws Exception {
    ManifestPrivacyCheck.F_DECK = Game.class.getDeclaredField("deck"); ManifestPrivacyCheck.F_HANDS = Game.class.getDeclaredField("hands");
    ManifestPrivacyCheck.F_DECK.setAccessible(true); ManifestPrivacyCheck.F_HANDS.setAccessible(true);
    ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, true);
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    List<String> problems = new ArrayList<>(); int views = 0, handOvers = 0, coveredChecks = 0, treeChecks = 0, minimised = 0;
    for (String f : a) { Scenario sc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), "UTF-8"));
      Random r = new Random(sc.code.hashCode()); Game g0 = new Game(sc, r); g0.start(Collections.emptySet());
      Standalone s = new Standalone(g0); JFrame[] fr = new JFrame[1]; GamePanel[] gp = new GamePanel[1];
      edt(() -> { gp[0] = new GamePanel(s); s.panel = gp[0]; fr[0] = new JFrame("test"); fr[0].add(gp[0]); fr[0].setSize(1400, 900); fr[0].setVisible(true); gp[0].refresh();
        CardManifest.toggle(gp[0], "manifest", new NepCardManifest(s, gp[0]::faceUp), "ccnepue/manifest-test"); });
      Thread.sleep(500);
      RandomPlayer pl = new RandomPlayer(r); int rejects = 0;
      for (int i = 0; i < Integer.getInteger("steps", 400) && s.game.phase() != Game.Phase.OVER; i++) {
        Game g = s.game; boolean[] ok = { false };
        edt(() -> { try { g.apply(pl.choose(g)); ok[0] = true; } catch (ccue.engine.GameError e) { } gp[0].refresh(); gp[0].handOver().refresh(); });
        if (!ok[0]) { if (++rejects > 200) break; i--; continue; } rejects = 0;
        Thread.sleep(30);
        String tag = sc.code + " step " + i;
        final boolean mini = i % 23 == 11;
        if (mini) { edt(() -> fr[0].setExtendedState(Frame.ICONIFIED)); Thread.sleep(150); edt(() -> fr[0].setExtendedState(Frame.NORMAL)); Thread.sleep(300); edt(() -> gp[0].handOver().refresh()); minimised++; }
        // wait for the cover when a hand-over is due (the board finishes first)
        for (int w = 0; w < 40; w++) { boolean[] due = { false }; edt(() -> { ccue.ui.HandOver h = gp[0].handOver(); String d = deciding(g); due[0] = d != null && !d.equals(h.shown()) && !h.covered(); h.refresh(); }); if (!due[0]) break; Thread.sleep(100); }
        boolean[] cov = { false }; String[] shown = { null };
        edt(() -> { cov[0] = gp[0].handOver().covered(); shown[0] = gp[0].handOver().shown(); });
        // (1) what the manifest lists for the side at the screen
        Side at = cov[0] || shown[0] == null ? null : Side.valueOf(shown[0]);
        java.util.function.BiPredicate<Side, Card> sees = (sd, c) -> at != null && sd == at && !cov[0];
        Runnable[] rd = ManifestPrivacyCheck.redeal(g, (sd, c) -> sd == at, i * 7L);
        List<String> pr = new ArrayList<>();
        edt(() -> { try { pr.addAll(ManifestPrivacy.check(tag + (cov[0] ? " (covered)" : " (" + at + " at the screen)"), () -> new NepCardManifest(s, gp[0]::faceUp).decks(), ManifestPrivacyCheck.known(g, sees), rd[0], rd[1])); } catch (Exception e) { throw new RuntimeException(e); } });
        problems.addAll(pr); views++;
        // (2) covered screen: the manifest window covered too
        if (cov[0]) { JDialog d = manifest(); boolean[] c2 = { true }; edt(() -> c2[0] = covered(d)); coveredChecks++; if (!c2[0]) problems.add(tag + ": screen covered but the manifest window is not"); 
          // the next player presses
          handOvers++; edt(() -> { JButton b = coverButton(fr[0]); if (b != null) b.doClick(); else problems.add(tag + ": no button on the cover"); });
          Thread.sleep(1300);   // the manifest refreshes once a second
          boolean[] c3 = { false }; String[] sh = { null }; int[] n = { -1 };
          edt(() -> { c3[0] = gp[0].handOver().covered(); sh[0] = gp[0].handOver().shown(); n[0] = inHand(d); });
          if (!c3[0] && sh[0] != null) { treeChecks++; int holds = 0; for (Card k : s.game.hand(Side.valueOf(sh[0]))) if (!k.isHidden()) holds++;
            if (n[0] > holds) problems.add(tag + ": manifest window shows " + n[0] + " in hand, " + sh[0] + " holds " + holds); }
        }
      }
      edt(() -> { try { JDialog d = manifest(); if (d != null) d.dispose(); } catch (Exception e) { } fr[0].dispose(); gp[0].handOver().dispose(); });
    }
    for (String p : problems.subList(0, Math.min(20, problems.size()))) System.out.println("BAD " + p);
    System.out.println("views " + views + ", hand-overs pressed " + handOvers + ", covered checks " + coveredChecks + ", window list checks " + treeChecks + ", minimised " + minimised);
    System.out.println(problems.isEmpty() && handOvers > 0 && treeChecks > 0 ? "ALL OK" : "FAILED " + problems.size());
    System.exit(problems.isEmpty() && handOvers > 0 && treeChecks > 0 ? 0 : 1);
  }
  static String deciding(Game g) { Decision d = g.decision(); if (d != null && d.side != null) return d.side.name(); return d == null && g.active() != null && g.historySize() == 0 ? g.active().name() : null; }
}
