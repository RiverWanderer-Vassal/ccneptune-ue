// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.results.MatchScore;
import ccue.results.MatchScore.Tie;
import ccue.ui.EndDialog;
import ccue.ui.GameOver;
import ccnepue.engine.Game;
import ccnepue.engine.HiddenHands;
import ccnepue.engine.Piece;
import ccnepue.ui.I18n;
import ccnepue.ui.ViewOptions;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * What happens when a game ends (core v0.121.0 {@code ccue.ui.GameOver}; core standards "Game over and what next", as
 * CCA and CCN UE): once the board has shown the deciding step, the score and how it was won, then Play again, Swap
 * sides (the return game of a Match) or Save and exit (the save, a picture of the battlefield with the score, the
 * battle log). A Match is two games of one scenario with the sides changed for the second, won on banners over both,
 * then by core's tie-breaks (luck, objective banners, Leaders lost, blocks lost), each of which can be switched off.
 * With another player at the table, a restart is asked of them first, and each computer changes its own seat. The
 * window is a screen matter only: no rule reads the Match option.
 */
final class GameFlow implements GameOver.Host {
  final CCNepUEModule m;
  final GameOver over;
  GameFlow(CCNepUEModule m) { this.m = m; this.over = new GameOver(this); }

  // ---------------------------------------------------------------- when the game ends

  /** After each refresh: the game has just ended here (not while a log is stepped through): the window, once. */
  void afterAction() {
    Game g = m.game;
    if (g != null && g.phase() != Game.Phase.OVER && g.historySize() > 0 && !m.replayingLog()) over.matchBegins();
    if (g == null || g.phase() != Game.Phase.OVER || m.replayingLog() || g.historySize() == 0) return;
    if (over.gameEnded(g.encodedHistory().get(0) + "#" + g.historySize())) battleLog();
  }
  /** The battle log beside the game's log (core GameFiles): at the game's end and when it is closed. */
  void battleLog() {
    Game g = m.game; if (g == null || AutoLog.current == null || g.historySize() == 0) return;
    ccue.vassal.GameFiles.battleLog(AutoLog.current, battleText(g));
  }
  /** The battle log in English, each line with the index of the step that wrote it (t3.57), as CCN UE's battle.txt. */
  static String battleText(Game g) {
    StringBuilder sb = new StringBuilder(); List<String> l = g.log(); String idx = "";
    for (int i = 0; i < l.size(); i++) {
      String x = g.stepIndex(g.logStep(i)); if (x != null) idx = x;
      sb.append(l.get(i)).append("  [").append(idx.isEmpty() ? "t0.-" : idx).append("]").append(System.lineSeparator());
    }
    return sb.toString();
  }

  // ---------------------------------------------------------------- GameOver.Host
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };
  @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  @Override public Component owner() { return m.holder; }
  @Override public String sideName(int side) { return m.game == null ? "" : I18n.side(m.game, SIDES[side]); }
  @Override public String player(int side) { return m.playerName(SIDES[side]); }
  @Override public String winsLine(int side) { return I18n.t("ui.flow.over.wins", sideName(side)); }
  /** The words that end a game, in the log. */
  static final Set<String> END = new HashSet<>(Arrays.asList("log.wins", "log.concedes", "log.namedLeadersLost", "log.leaderLostBattle",
      "log.sunsetDraw", "log.drawMargin", "log.drawNoExit", "log.draw"));
  @Override public String endLine() {
    Game g = m.game; if (g == null) return null;
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (END.contains(l.get(i).key)) return "log.wins".equals(l.get(i).key) ? null : I18n.r(g, l.get(i));   // a win on banners: the heading says it all
    return null;
  }
  // the lead-in and the luck row (core v0.177.0); Neptune has no commandsandcolors.net pages, so sitePages() stays false
  @Override public String botName() { return m.game != null && ccue.seat.SeatPlayers.choice(m.game.options()) != null ? CCNepUEModule.BOT_NAME : null; }
  @Override public String armyName(int side) { return m.game == null ? "" : I18n.text().armies(m.game, SIDES[side]); }
  @Override public java.time.LocalDate endDate() { return ccue.results.GameEnd.live(0L).date(); }
  @Override public String gameKey() { String f = m.game == null ? null : m.game.firstAction(); return f == null ? "" : f; }
  /** Each die thrown for hits, as its chance: the faces that would have hit, over six (Leader checks and other rolls not
   *  made for hits carry no hit faces and are left out, as in the figures' luck). */
  @Override public double[] dieChances(int side) {
    Game g = m.game; if (g == null) return null;
    List<Double> l = new ArrayList<>();
    for (Game.Roll r : g.rolls) {
      if (r.hits < 0 || r.hitFaces == null || r.hitFaces.isEmpty() || r.faces.isEmpty() || (r.side == Side.TOP ? 0 : 1) != side) continue;
      for (int i = 0; i < r.faces.size(); i++) l.add(r.hitFaces.size() / 6.0);
    }
    double[] out = new double[l.size()]; for (int i = 0; i < out.length; i++) out[i] = l.get(i);
    return out;
  }
  @Override public GameOver.Finish finish() { return m.game == null ? null : finish(m.game); }
  /** Losses that came from a retreat the ship could not make. */
  static final Set<String> NO_RETREAT = new HashSet<>(Arrays.asList("log.retreatBlocked"));
  /**
   * How the winning banner came, read from the winner's last turn in the log (core v0.199.8, Napoleonics' GameFlow.finish
   * as the model): three or more banners in that turn, an enemy admiral lost, a ship that could not retreat, a ship worn
   * down to its last block and then sunk; and the deciding attack with its chance of scoring the hits it needed. Null: not
   * a banner win, or nothing known.
   */
  static GameOver.Finish finish(Game g) {
    Side w = g.winner(); if (w == null) return null;
    List<Msg> l = g.logMsgs();
    int end = -1;
    for (int i = l.size() - 1; i >= 0; i--) if (END.contains(l.get(i).key)) { end = i; break; }
    if (end < 0 || !"log.wins".equals(l.get(end).key)) return null;
    int turnAt = 0;
    for (int i = end; i >= 0; i--) if ("log.turn".equals(l.get(i).key)) { turnAt = i; break; }
    int inTurn = 0;
    for (int i = turnAt; i <= end; i++) { Msg x = l.get(i); if ("log.banner".equals(x.key) && x.args.length > 0 && x.args[0] == w) inTurn++; }
    List<Msg> bl = g.bannerLog(w);
    Msg why = bl.isEmpty() ? null : bl.get(bl.size() - 1);
    Piece lost = null;
    if (why != null && "banner.piece".equals(why.key) && why.args.length > 0 && refId(why.args[0]) >= 0)
      try { lost = g.piece(refId(why.args[0])); } catch (IllegalArgumentException e) { lost = null; }
    if (lost == null && inTurn < 3) return null;
    boolean noRetreat = false; int before = lost == null ? 0 : lost.startBlocks;   // blocks the ship had before the last hit
    if (lost != null) for (int i = 0; i <= end; i++) {
      Msg x = l.get(i);
      if (x.args.length == 0 || refId(x.args[0]) != lost.id) continue;
      if ("log.loses".equals(x.key) && x.args.length > 2 && x.args[2] instanceof Integer) before = (Integer) x.args[2];
      if (i >= turnAt && NO_RETREAT.contains(x.key)) noRetreat = true;
    }
    GameOver.Finish.Kind k = inTurn >= 3 ? GameOver.Finish.Kind.STORM
        : lost.isLeader() ? GameOver.Finish.Kind.LEADER
        : noRetreat ? GameOver.Finish.Kind.NO_RETREAT
        : before == 1 && lost.startBlocks > 1 ? GameOver.Finish.Kind.PICKED_OFF : GameOver.Finish.Kind.OTHER;
    GameOver.Finish f = new GameOver.Finish(k);
    f.banners = inTurn;
    if (lost == null) return f;
    f.unit = unitPhrase(g, lost);
    for (int i = g.rolls.size() - 1; i >= 0; i--) {   // the deciding attack: the winner's last roll at that ship
      Game.Roll r = g.rolls.get(i);
      if (r.side != w || r.targetId != lost.id || r.title == null || r.title.args.length == 0 || refId(r.title.args[0]) < 0) continue;
      Piece a; try { a = g.piece(refId(r.title.args[0])); } catch (IllegalArgumentException e) { break; }
      if (a.isLeader()) break;
      String how = "roll.ranged".equals(r.title.key) || "roll.firstStrike".equals(r.title.key) ? "ui.flow.lead.byFire"
          : r.title.key.startsWith("roll.ram") ? "ui.flow.lead.byRam" : "ui.flow.lead.byClose";
      f.attackers = I18n.t(how, unitPhrase(g, a));
      if (!noRetreat && !lost.isLeader() && r.hitFaces != null && !r.hitFaces.isEmpty() && !r.faces.isEmpty()) {
        double[] d = new double[r.faces.size()]; Arrays.fill(d, r.hitFaces.size() / 6.0);
        f.chance = ccue.results.LuckShare.atLeast(d, Math.max(1, before));
      }
      break;
    }
    return f;
  }
  /** A piece named in a message (Msg.P, or a logged Ref), or -1. */
  static int refId(Object o) { return o instanceof Msg.P ? ((Msg.P) o).id : o instanceof Msg.Ref ? ((Msg.Ref) o).id() : -1; }
  /** "an Athenian Heavy Ship unit", or an admiral by name: the game's formal unit name (Mark, 30 Dec 2026). */
  static String unitPhrase(Game g, Piece p) {
    String n = I18n.piece(g, p);
    if (p.isLeader()) return n;
    boolean vowel = !n.isEmpty() && "AEIOUaeiou".indexOf(n.charAt(0)) >= 0;
    return I18n.t(vowel ? "ui.flow.lead.unitAn" : "ui.flow.lead.unit", n);
  }
  @Override public int turns() { return m.game == null ? 0 : (m.game.turn() + 1) / 2; }
  @Override public int actions() { return m.game == null ? 0 : m.game.historySize(); }
  @Override public MatchScore.Figures figures() { return figures(m.game); }
  @Override public int bannersNeeded() { return m.game == null ? 0 : m.game.bannersNeeded(); }
  @Override public Collection<String> options() { return m.game == null ? Collections.emptySet() : m.game.options(); }
  @Override public boolean busy() { return m.stepsWaiting() || m.panel != null && m.panel.board().busy(); }
  @Override public boolean tie(Tie t) { return ViewOptions.on(opt(t)); }
  @Override public void setTie(Tie t, boolean on) { ViewOptions.set(opt(t), on); }
  static ViewOptions.Opt opt(Tie t) {
    switch (t) {
      case LUCK: return ViewOptions.Opt.MATCH_BY_LUCK;
      case OBJECTIVES: return ViewOptions.Opt.MATCH_BY_OBJECTIVES;
      case LEADERS: return ViewOptions.Opt.MATCH_BY_LEADERS;
      default: return ViewOptions.Opt.MATCH_BY_BLOCKS;
    }
  }

  /**
   * A Neptune game's figures (side 0 TOP, side 1 BOTTOM): banners; objective banners (every banner not won for a ship
   * or a Leader: objectives, exits, captures, held hexes); Leaders lost; blocks lost (a ship's strength at the start
   * less its strength now, none once sunk); and the dice's luck as Player aids › Statistics counts it (hits rolled
   * against hits expected, each die hitting on the faces that would have scored).
   */
  static MatchScore.Figures figures(Game g) {
    MatchScore.Figures f = new MatchScore.Figures();
    if (g == null) return f;
    for (int i = 0; i < 2; i++) {
      Side s = SIDES[i];
      f.banners[i] = g.banners(s);
      int forPieces = 0;
      for (Msg b : g.bannerLog(s)) if (b != null && ("banner.piece".equals(b.key) || "banner.transport".equals(b.key))) forPieces++;
      f.objective[i] = Math.max(0, f.banners[i] - forPieces);
    }
    for (Piece p : g.pieces()) {
      int s = p.side == Side.TOP ? 0 : 1;
      if (p.isLeader()) { if (p.gone) f.leaders[s]++; continue; }
      f.blocksLost[s] += Math.max(0, p.startBlocks - (p.gone ? 0 : p.blocks));
    }
    for (Game.Roll r : g.rolls) {
      if (r.hits < 0 || r.hitFaces == null || r.hitFaces.isEmpty() || r.faces.isEmpty()) continue;
      int s = r.side == Side.TOP ? 0 : 1;
      f.hits[s] += r.hits; f.expected[s] += r.faces.size() * r.hitFaces.size() / 6.0;
    }
    boolean done = g.phase() == Game.Phase.OVER;
    f.winner = done && g.winner() != null && !g.isDraw() ? (g.winner() == Side.TOP ? 0 : 1) : -1;
    f.reason = done ? (g.endReason() != null ? g.endReason() : "banners") : null;
    return f;
  }

  // ---------------------------------------------------------------- restart, play again, Match

  /** Start this scenario again with the same options: the same sides, or the sides changed. asMatch: the new game is
   *  the return game of a Match (game 1 just ended), or game 1 of a new Match. With another player at the table, they
   *  are asked first. */
  @Override public void restart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    String tag = asMatch ? over.matchTag() : "";   // the starter's tie-breaks, for both players (Mark, 30 Dec 2026)
    if (!Lobby.others().isEmpty() && m.mySide() != null) {
      String id = CCNepUEModule.REQ + "-x" + (++m.requestSeq) + tag;
      String kind = asMatch ? "MATCH" : swap ? "SWAP" : "SAME";
      pending.put(id, new Object[] { swap, asMatch });
      GameModule.getGameModule().getServer().sendToOthers(new CCNepUEModule.RequestCmd(id, "RESTART", m.mySide().name(), kind));
      m.panelFlash(I18n.t("ui.flow.restartProposed"));
      return;
    }
    doRestart(swap, asMatch, true);
  }
  final Map<String, Object[]> pending = new HashMap<>();

  /** The other player asks to restart: agree (and change seats here when the sides change) or refuse. */
  void answerRestart(CCNepUEModule.RequestCmd r) {
    Game g = m.game; if (g == null) return;
    String kind = r.payload;
    String who = I18n.side(g, Side.valueOf(r.from));
    String q = I18n.t("MATCH".equals(kind) ? "ui.flow.askMatch" : "SWAP".equals(kind) ? "ui.flow.askSwap" : "ui.flow.askRestart", who);
    if ("MATCH".equals(kind)) q = over.askMatch(q, r.id);   // tie-breaks that differ from the standard, told before the start (Mark, 30 Dec 2026)
    int ok = JOptionPane.showConfirmDialog(m.holder, q, I18n.t("ui.flow.restartTitle"), JOptionPane.YES_NO_OPTION);
    boolean yes = ok == JOptionPane.YES_OPTION;
    if (yes && !"SAME".equals(kind)) swapMySeat();
    if (yes) over.close();
    GameModule.getGameModule().getServer().sendToOthers(new CCNepUEModule.ReplyCmd(r.id, yes));
  }
  /** A reply to our restart request; true when it was one. */
  boolean onReply(CCNepUEModule.ReplyCmd r) {
    Object[] run = pending.remove(r.id); if (run == null) return false;
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { m.panelFlash(I18n.t("ui.module.declined")); return; }
      doRestart((Boolean) run[0], (Boolean) run[1], true);
    });
    return true;
  }

  /** This computer's player takes the other side (a side held here; solo and hot-seat play both and keep them). */
  void swapMySeat() {
    Side mine = m.mySide(); if (mine == null || m.game == null) return;
    m.claimSide(CCNepUEModule.toChoice(CCNepUEModule.rosterName(mine.other())));
  }

  /** mySwap: this computer changes its own seat (the asker; the answerer changed theirs before replying). */
  void doRestart(boolean swap, boolean asMatch, boolean mySwap) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    String scen = m.scenarioName;
    Set<String> o = new TreeSet<>();
    for (String x : g.options()) {
      if (x.startsWith("DICE:")) { o.add("SECURE_DICE"); continue; }   // the online dice again, for a new game
      if (x.startsWith("BY:") || x.startsWith(MatchScore.OPTION)) continue;
      if (x.equals(HiddenHands.OPTION) || x.equals(HiddenHands.PROOF) || x.equals(HiddenHands.ROLLS)) continue;   // hidden hands: the new game asks again
      if (x.startsWith("AI:") && swap) {   // the computer takes the side the player leaves
        String[] f = x.split(":", 3);
        if (f.length >= 2) { o.add("AI:" + (f[1].equals("TOP") ? "BOTTOM" : "TOP") + (f.length > 2 ? ":" + f[2] : "")); continue; }
      }
      o.add(x);
    }
    if (asMatch) o.add(over.nextMatchOption(Integer.toHexString(g.encodedHistory().get(0).hashCode() & 0x7fffffff), figures(g)));
    if (swap && mySwap && m.mySide() != null) swapMySeat();
    over.close();
    battleLog();
    AutoLog.end();   // this game's log is finished; the new game is logged on its own
    m.startNew(scen, o);
    m.startGame();
  }

  // ---------------------------------------------------------------- save and exit

  /** The folder and base name for the game's exports: beside its log, or a new game folder in the scenario's logs. */
  File[] exportBase() {
    File log = AutoLog.current;
    if (log != null) return new File[] { log.getParentFile(), new File(log.getParentFile(), log.getName().replaceFirst("\\.vlog$", "")) };
    File dir = AutoLog.folder(m.logName()); dir.mkdirs();
    File f = AutoLog.nextFile(dir);
    return new File[] { f.getParentFile(), new File(f.getParentFile(), f.getName().replaceFirst("\\.vlog$", "")) };
  }

  /** The map's photo button (core BoardButtons' camera; from Ancients, Mark 21 Nov 2026): the picture's file, in the
   *  game's folder, named by the game and the action it shows ("… action 123.jpg"), or "… end.jpg" once it is over. */
  File photoFile() {
    Game g = m.game; if (g == null || g.historySize() == 0) return null;
    return new File(exportBase()[1].getPath() + (g.phase() == Game.Phase.OVER ? " end" : " action " + g.historySize()) + ".jpg");
  }
  /** Takes the photo (the battlefield as it stands, with a band naming the battle and the score); its name on the prompt. */
  void takePhoto() {
    Game g = m.game; File f = photoFile(); if (g == null || f == null || f.exists() || m.panel == null) return;
    AutoLog.flush();
    try { javax.imageio.ImageIO.write(picture(g), "jpg", f); m.panel.note(I18n.t("ui.photo.saved", f.getName())); }
    catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    m.panel.board().repaint();
  }
  @Override public void saveAndExit() {
    Game g = m.game; if (g == null) return;
    JCheckBox vsav = new JCheckBox(I18n.t("ui.flow.exit.vsav"), true), jpg = new JCheckBox(I18n.t("ui.flow.exit.jpg"), true), blog = new JCheckBox(I18n.t("ui.flow.exit.battleLog"), true);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    for (JComponent c : new JComponent[] { vsav, jpg, blog }) p.add(c);
    p.add(Box.createVerticalStrut(6));
    p.add(new JLabel(I18n.t("ui.flow.exit.where", exportBase()[0].getPath())));
    Object[] opts = { I18n.t("ui.flow.exit.saveExit"), I18n.t("ui.flow.exit.saveOnly"), I18n.t("ui.flow.exit.cancel") };
    int ch = JOptionPane.showOptionDialog(m.holder, p, I18n.t("ui.flow.exit.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (ch != 0 && ch != 1) return;
    List<String> done = save(vsav.isSelected(), jpg.isSelected(), blog.isSelected());
    if (!done.isEmpty()) GameModule.getGameModule().warn(I18n.t("ui.flow.saved", String.join(", ", done)));
    if (ch == 0) SwingUtilities.invokeLater(() -> GameModule.getGameModule().getGameState().closeGame());
  }

  /** Save the chosen exports beside the game's log; the files written. */
  List<String> save(boolean vsav, boolean jpg, boolean blog) {
    List<String> out = new ArrayList<>();
    Game g = m.game; if (g == null) return out;
    AutoLog.flush();
    File base = exportBase()[1];
    if (jpg && m.panel != null) {
      File f = new File(base.getPath() + ".jpg");
      try { javax.imageio.ImageIO.write(picture(g), "jpg", f); out.add(f.getName()); } catch (Exception e) { failed(f, e); }
    }
    if (blog) {
      File f = new File(base.getPath() + " battle.txt");
      try { java.nio.file.Files.write(f.toPath(), battleText(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.add(f.getName()); } catch (Exception e) { failed(f, e); }
    }
    if (vsav) {
      File f = new File(base.getPath() + ".vsav");
      try { GameModule.getGameModule().getGameState().saveGame(f); out.add(f.getName()); } catch (Exception e) { failed(f, e); }
    }
    return out;
  }
  static void failed(File f, Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }

  /** The battlefield as it stands, with a band above it naming the battle and the score. */
  BufferedImage picture(Game g) {
    JComponent board = m.panel.board();
    int w = Math.max(400, board.getWidth()), h = Math.max(300, board.getHeight()), band = 44;
    BufferedImage im = new BufferedImage(w, h + band, BufferedImage.TYPE_INT_RGB);
    Graphics2D g2 = im.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setColor(new Color(0x2b2a33)); g2.fillRect(0, 0, w, band);
    MatchScore.Figures f = figures(g);
    String title = I18n.text().scenarioPart(g.scenario, "name") + "  —  " + (f.winner < 0 ? I18n.t("ui.flow.over.draw") : winsLine(f.winner))
        + "  " + sideName(0) + " " + f.banners[0] + " – " + f.banners[1] + " " + sideName(1);
    g2.setColor(new Color(0xf3ecd6));
    g2.setFont(ccue.ui.TextFit.shrink(g2, new Font("SansSerif", Font.BOLD, 18), title, w - 28, 10));
    g2.drawString(title, 14, 29);
    g2.translate(0, band);
    if (board.getWidth() > 0 && board.getHeight() > 0) board.printAll(g2);
    g2.dispose();
    return im;
  }
}
