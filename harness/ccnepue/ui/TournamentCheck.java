// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.tournament.Schedule;
import java.util.*;
import javax.swing.*;
import javax.swing.tree.*;

/**
 * Tournaments in Neptune (core ccue.tournament, v0.162.0-v0.164.0; adapted from Medieval's TournamentCheck): with no
 * schedule naming Neptune the browser shows no trace of tournaments; with one (a test schedule on N01/N02/N05), Group by
 * offers "🏆 Tournament", a round locks the player's side and what the schedule presets, Start carries the tournament
 * option, and a tournament game gets its log name and forum post and replays. Needs a display (xvfb-run).
 * java -cp "build/mod:build/harness:$V/*" ccnepue.ui.TournamentCheck
 */
public final class TournamentCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static byte[] sha(String t) { try { return java.security.MessageDigest.getInstance("SHA-256").digest(t.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception e) { throw new RuntimeException(e); } }

  static final String NT = "{\"format\":\"ccue-tournament/1\",\"game\":\"NEP\",\"id\":\"NT01\",\"name\":\"Test Regatta\",\"organiser\":\"Test\",\"host\":{\"idKind\":\"discord\"},"
    + "\"minVersion\":\"0.0.1\",\"standard\":{\"options\":[],\"secureDice\":true},"
    + "\"structure\":[{\"stage\":\"groups\",\"match\":\"single\",\"scoring\":\"banners\",\"ties\":[\"blocksLost\"],\"advance\":2}],"
    + "\"players\":[{\"name\":\"Ann\",\"discord\":\"Ann\",\"group\":\"Red\"},{\"name\":\"Bob\",\"discord\":\"Bob\",\"group\":\"White\"}],"
    + "\"rounds\":[{\"round\":\"R1\",\"scenario\":\"N01\",\"heat\":1,\"groupSides\":{\"Red\":\"TOP\",\"White\":\"BOTTOM\"},\"due\":\"2027-01-31\"},"
    + "{\"round\":\"R2\",\"scenario\":\"N02\",\"heat\":2,\"groupSides\":{\"White\":\"TOP\",\"Red\":\"BOTTOM\"}}],"
    + "\"results\":[],\"reporting\":{\"mode\":\"forum\",\"film\":false}}";

  static DefaultMutableTreeNode round(ScenarioBrowser b, String id) {
    TreeModel m = b.tree.getModel(); Object root = m.getRoot();
    for (int t = 0; t < m.getChildCount(root); t++) { Object tn = m.getChild(root, t);
      for (int i = 0; i < m.getChildCount(tn); i++) { DefaultMutableTreeNode n = (DefaultMutableTreeNode) m.getChild(tn, i);
        if (n.getUserObject() instanceof ScenarioBrowser.Item && ((ScenarioBrowser.Item) n.getUserObject()).r != null && ((ScenarioBrowser.Item) n.getUserObject()).r.id.equals(id)) return n; } }
    return null;
  }

  public static void main(String[] a) throws Exception {
    java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("tourn");
    Tournaments.P.fetch = u -> null;   // no network: nothing fetched
    Tournaments.init("0.0.63", tmp);
    Tournaments.P.today = () -> "2026-12-30";
    check("no schedule names Neptune", Tournaments.schedules().isEmpty());
    String[][] g0 = new String[1][];
    SwingUtilities.invokeAndWait(() -> { ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), ScenarioBrowser.SOLO, Collections.emptySet(), "0.0.63", (c, s) -> { });
      g0[0] = new String[b.groupBy.getItemCount()]; for (int i = 0; i < g0[0].length; i++) g0[0][i] = b.groupBy.getItemAt(i); });
    check("no tournaments: Group by has no Tournament choice", g0[0].length == 3 && !String.join("|", g0[0]).contains(ccue.ui.TournamentBar.CUP));

    Tournaments.P.feed = new ccue.tournament.Feed("NEP", null, new String[] { "NT01.tournament.json" }, n -> n.equals("NT01.tournament.json") ? NT : null);
    Schedule nt = Tournaments.byId("NT01");
    check("test schedule read, no problems", nt != null && nt.problems(Tournaments.RULES).isEmpty());
    String[][] acct = { new String[] { "ue1:ann", "Ann" } };
    Tournaments.P.account = () -> acct[0];
    Tournaments.P.secret = pu -> sha(acct[0][0] + "/" + pu);
    Tournaments.P.registry = null;
    Tournaments.P.setCcnetName("Ann");
    System.out.println("who " + Tournaments.P.who(nt) + " me " + Tournaments.P.me(nt) + " slots " + nt.slots(nt.round("R1"), "Ann").size());
    boolean[] ok = new boolean[5]; String[] opts = new String[1];
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), ScenarioBrowser.SOLO, Collections.emptySet(), "0.0.63", (c, s) -> { });
      JFrame f = new JFrame(); f.add(b); f.setSize(1440, 875); f.setVisible(true);
      String last = b.groupBy.getItemAt(b.groupBy.getItemCount() - 1);
      ok[0] = b.groupBy.getItemCount() == 4 && last.startsWith(ccue.ui.TournamentBar.CUP);
      b.groupBy.setSelectedIndex(ScenarioBrowser.BY_TOURNAMENT);
      DefaultMutableTreeNode r1 = round(b, "R1");
      ok[1] = r1 != null && round(b, "R2") != null && b.tree.getModel().getChildCount(b.tree.getModel().getRoot()) == 1;
      if (r1 != null) b.tree.setSelectionPath(new TreePath(r1.getPath()));
      ok[2] = b.sideButtons.get(ScenarioBrowser.TOP).isSelected() && !b.sideButtons.get(ScenarioBrowser.BOTTOM).isEnabled() && !b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled()
        && b.secureDice.isSelected() && !b.secureDice.isEnabled() && b.touchMove.isEnabled() && b.tournBar.isVisible();
      opts[0] = String.join(",", b.chosenOptions());
      b.groupBy.setSelectedIndex(0);
      TreeModel m = b.tree.getModel(); DefaultMutableTreeNode grp = (DefaultMutableTreeNode) m.getChild(m.getRoot(), 0);
      b.tree.setSelectionPath(new TreePath(((DefaultMutableTreeNode) grp.getFirstLeaf()).getPath()));
      ok[3] = b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled() && b.sideButtons.get(ScenarioBrowser.BOTTOM).isEnabled() && !b.chosenOptions().toString().contains("TOURNAMENT");
      ok[4] = !b.toString().isEmpty();
      f.dispose();
    });
    check("with a schedule: Group by ends with the cup choice", ok[0]);
    check("🏆 Tournament: the tournament a heading, its two rounds under it", ok[1]);
    check("round 1: side locked to the player's (TOP), Solo off, dice preset and locked, touch move left free", ok[2]);
    check("another scenario frees the sides and drops the tournament option", ok[3]);
    check("Start carries the tournament option and the dice", opts[0].contains("TOURNAMENT:NT01:R1:") && opts[0].contains(":TOP") && opts[0].contains("SECURE_DICE"));

    Set<String> o = new TreeSet<>(Arrays.asList(opts[0].split(","))); o.remove("SECURE_DICE");
    Scenario sc = Scenario.parse(Scenarios.text("N01"));
    Random rnd = new Random(8); Game g = new Game(sc, rnd); RandomPlayer pl = new RandomPlayer(rnd);
    g.start(o);
    int steps = 0;
    while (g.phase() != Game.Phase.OVER && steps < 40000) { try { g.apply(pl.choose(g)); } catch (IllegalArgumentException e) { } steps++; }
    check("game finished", g.phase() == Game.Phase.OVER);
    String ln = Tournaments.logName(g);
    System.out.println("log name: " + ln);
    check("log name", ln != null && ln.startsWith("NT01-R1-") && ln.contains("Ann") && ln.contains("Bob"));
    String post = Tournaments.forumPost(g);
    System.out.println(post);
    check("forum post names both players with sides and banners", post != null && post.contains("Ann (" + Tournaments.RULES.sideName("N01", "TOP") + "): " + g.banners(Side.TOP))
        && post.contains("Bob (" + Tournaments.RULES.sideName("N01", "BOTTOM") + "): " + g.banners(Side.BOTTOM)));
    Game rep = Game.replay(sc, g.encodedHistory());
    check("replays with the tournament option", rep.log().equals(g.log()) && Tournaments.logName(rep) != null);
    System.out.println(fails == 0 ? "TOURNAMENTS ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
