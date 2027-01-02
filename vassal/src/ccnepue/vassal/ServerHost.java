// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.Action;
import ccnepue.engine.Decision;
import ccnepue.engine.Game;
import ccnepue.engine.Scenario;
import ccnepue.ui.I18n;
import ccue.engine.Side;
import ccue.vassal.RoomLink;
import ccue.vassal.ServerPlay;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Neptune's side of turn-based games on the server (core {@link ServerPlay}, v0.240.0, with ServerNames, RoomText and
 * RoomFlag; shared services, step 2): its words, the game open now and its window. Everything a player sees is as
 * before: core's class is the copy this module had (ported from Napoleonics via Ancients), with these parts asked for.
 * As Ancients' ServerHost. Rooms name a scenario by its code and battle; this module's texts and loads go by the code
 * alone ({@link #code}).
 */
final class ServerHost implements ServerPlay.Host {
  final CCNepUEModule m;
  ServerHost(CCNepUEModule m) { this.m = m; }

  /** The scenario's code from a room's label (the code, then the battle's name for the game lists). */
  static String code(String label) { return label == null ? null : label.trim().split("\\s+", 2)[0]; }

  @Override public String prefix() { return "ccnepue"; }
  @Override public ccue.ui.Strings words() { return I18n::t; }
  @Override public Component holder() { return m.holder; }
  @Override public String version() { return CCNepUEModule.VERSION; }
  @Override public String moduleName() { return CCNepUEModule.MODULE_NAME; }
  @Override public String localName() { return CCNepUEModule.localName(); }
  @Override public boolean gameOpen() { return m.game != null; }
  @Override public List<String> history() { return m.game.encodedHistory(); }
  @Override public int historySize() { return m.game.historySize(); }
  @Override public boolean lastStepRevealed() { return m.game.lastStepRevealed(); }
  @Override public RoomLink.Awaiting awaiting(String mover) { return awaiting(m.game, mover); }
  /** Whose decision comes next in g: the seat, the kind and the turn; null when the game is over. */
  static RoomLink.Awaiting awaiting(Game g, String mover) {
    if (g.winner() != null) return null;
    Decision d = g.decision();
    if (d == null || d.side == null) return new RoomLink.Awaiting(mover, "continue", String.valueOf(g.turn()));
    return new RoomLink.Awaiting(d.side.name(), d.kind.name().toLowerCase(), String.valueOf(g.turn()));
  }
  @Override public ServerPlay.Step replayed(String text, List<String> actions, String mover) {
    Game at = Game.replay(Scenario.parse(text), actions);
    return new ServerPlay.Step(at.lastStepRevealed(), awaiting(at, mover));
  }
  @Override public String firstSeat(String text) {
    Decision d0 = Game.replay(Scenario.parse(text), java.util.Collections.emptyList()).decision();
    return d0 == null || d0.side == null ? null : d0.side.name();
  }
  /** A hidden-hands game's cards once it is over: each computer records them itself (the room is closed by then). */
  @Override public boolean keptHere(String action) { return action.startsWith("NOTE|" + ccnepue.engine.HiddenHands.PUBLISH + "|"); }
  @Override public String actionKind(String action) { return Action.decode(action).type.name(); }
  @Override public String[] firstRefused(String text, List<String> actions) {
    Game g;
    try { g = new Game(Scenario.parse(text)); } catch (RuntimeException e) { return null; }
    for (int i = 0; i < actions.size(); i++) {
      Action x;
      try { x = Action.decode(actions.get(i)); } catch (RuntimeException e) { return null; }   // a newer module's move: not flagged
      try { g.applyRecorded(x); } catch (RuntimeException e) { return new String[] { String.valueOf(i), I18n.err(g, e) }; }
    }
    return null;
  }
  @Override public boolean busy() { return m.panel != null && m.panel.board().busy() || ccnepue.ui.Sounds.pending(); }
  @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
  @Override public String mySeat() { Side s = m.mySide(); return s == null ? null : s.name(); }
  /** Never with Varrobot (a "here" game). */
  @Override public boolean botGame() { return m.computerGame(); }
  /** No seat, or a bot game: a saved game by email, as before. */
  @Override public void noRoom() { m.saveForEmail(); }
  @Override public void notOpened(Exception e) { m.saveForEmail(); ccue.vassal.FairPlaySignIn.refused(e, m.holder, I18n::t, null); }
  @Override public String serviceLabel() { return m.serviceLabel(); }
  @Override public String diceGame() { return m.game.diceGame(); }
  /** The seats and the armies as the scenario names them. */
  @Override public Map<String, String> seatArmies() {
    Map<String, String> seats = new LinkedHashMap<>();
    for (Side s : Side.values()) seats.put(s.name(), m.game.scenario.sideName.get(s));
    return seats;
  }
  @Override public String rosterName(String seat) { return CCNepUEModule.rosterName(Side.valueOf(seat)); }
  @Override public String scenarioName() { return m.scenarioName; }
  @Override public String scenarioText(String scenario) { return m.scenarioText(scenario); }
  @Override public void carry(String scenario, String text) { m.carried.put(code(scenario), text); }
  @Override public String receive(String sd, String action) { m.receive(new CCNepUEModule.ActionCmd(sd, action)); return m.refusedWhy; }
  @Override public void flash(String text) { m.panelFlash(text); }
  /** No seat question: the seat is the room's. */
  @Override public String load(String scenario, List<String> actions, boolean keepCarried) {
    m.serverOpening = true;
    try { m.loadState(code(scenario), actions); } finally { m.serverOpening = false; }
    return m.rebuildWhy;
  }
  @Override public void claimSide(String seat) { m.claimSide(CCNepUEModule.toChoice(CCNepUEModule.rosterName(Side.valueOf(seat))), false); }
  @Override public String emailTitle() { return I18n.t("ui.browser.where.EMAIL"); }
}
