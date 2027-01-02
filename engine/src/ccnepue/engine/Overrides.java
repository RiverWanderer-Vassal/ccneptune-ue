// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.Hex;

/**
 * Umpire overrides: anything the rules engine would not allow, logged as an override (with a connected opponent's
 * agreement, handled by the client). OVERRIDE|BLOCKS|id|n, OVERRIDE|PLACE|id|c,r, OVERRIDE|REMOVE|id, OVERRIDE|BANNERS|SIDE|n, OVERRIDE|DRAW|SIDE, OVERRIDE|DISCARD|SIDE.
 * The Manual level (as CCA UE #32, CCN UE #282): OVERRIDE|MANUAL|SIDE or ALL|1 (on), 2 (on, Supervised) or 0 (back to the
 * rules)|reason|STAND or TURN:<side>; in Manual a side's changes are made at once as overrides, without the opponent's
 * agreement: OVERRIDE|ORDER|id|1/0, BACK|id|hex, ROLL|n|attacker|target, DRAWC|SIDE, TAKEDISC|SIDE|card, DISCARDC|SIDE|card.
 */
final class Overrides {
  private Overrides() {}
  static final java.util.Set<String> AT = java.util.Set.of("STAND", "TURN:TOP", "TURN:BOTTOM");
  /** The whole table in Manual: OVERRIDE|MANUAL|ALL|1 or 2|reason puts every side in Manual at once (2: Supervised, the
   *  rules monitor says what the rules would have allowed); OVERRIDE|MANUAL|ALL|0|-|STAND or TURN:<side> brings them all
   *  back to the rules, after the return check of each. */
  static void manualAll(Game g, Action a) {
    String mode = a.arg(2); boolean on = !"0".equals(mode);
    g.need(mode != null && (mode.equals("0") || mode.equals("1") || mode.equals("2")), "err.override");
    String why = a.args.size() > 3 ? a.arg(3) : "";
    if (on) {
      g.need(!g.allManual(), "err.notLegalNow");
      for (Side s : Side.values()) {
        if (g.manual.contains(s)) continue;
        g.manual.add(s); g.manualFrom.put(s, g.historySize() + 1); g.manualHand.put(s, g.hands.get(s).size());
      }
      if ("2".equals(mode)) for (Side s : Side.values()) g.supervised.add(s);
    } else {
      g.need(g.anyManual(), "err.notLegalNow");
      for (Side s : Side.values()) if (g.manual.contains(s)) g.need(g.returnCheck(s).isEmpty(), "err.returnCheck");
      String at = a.args.size() > 4 ? a.arg(4) : null;
      g.need(at != null && AT.contains(at), "err.override");
      if (at.equals("STAND")) g.need(g.procs.isEmpty(), "err.halfBattle");   // as it stands: not with a battle half-fought
      for (Side s : Side.values()) {
        if (!g.manual.contains(s)) continue;
        Integer from = g.manualFrom.remove(s); g.manualHand.remove(s); g.manual.remove(s); g.supervised.remove(s);
        if (from != null) { g.manualSpans.add(new int[] { from, g.historySize() + 1 }); g.log("log.manualSpan", s, from, g.historySize() + 1); }
      }
      if (at.startsWith("TURN:")) g.resumeTurn(Side.valueOf(at.substring(5)));
      else g.rulesGoOn();
    }
    g.overrides--;   // switching is not itself a change to the game
    g.log(on ? ("2".equals(mode) ? "log.manualAllOnSupervised" : "log.manualAllOn") : "log.manualAllOff", why);
  }
  static void apply(Game g, Action a) {
    String k = a.arg(0);
    g.overrides++;
    switch (k) {
      case "BLOCKS": { Piece p = g.piece(Integer.parseInt(a.arg(1))); int n = Integer.parseInt(a.arg(2)); g.need(!p.isLeader() && n >= 1 && n <= Math.max(p.kind.blocks, p.startBlocks), "err.override"); p.blocks = n; g.log("log.overrideBlocks", Msg.p(p), n); break; }
      case "PLACE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); Hex h = Board.parse(a.arg(2)); g.need(g.board.onBoard(h), "err.override"); Hex from = p.hex; p.hex = h; p.gone = false; g.log("log.overridePlace", Msg.p(p), h);
        if (g.supervised(p.side)) {   // the rules monitor (Supervised Manual): within the ship's (or Leader's) move?
          int reach = p.isLeader() ? 3 : p.kind.move;
          g.log(from != null && Board.distance(from, h) <= reach ? "log.monitorMoveOk" : "log.monitorMoveNo", Msg.p(p), h);
        }
        break; }
      case "CATCHUP": {   // the side whose turn has just ended completes what its last card still allowed (CatchUp): OVERRIDE|CATCHUP|reason
        g.need(CatchUp.available(g), "err.notLegalNow");
        CatchUp.start(g, a.args.size() > 1 ? a.arg(a.args.size() - 1) : "");
        break;
      }
      case "REMOVE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); g.removeNoBanner(p, "log.overrideRemove"); break; }
      // hand corrections (core PlayFlow.correction, v0.143.0; standard "Hand corrections", as CCN #167): a card drawn into a
      // hand, or one discarded from it at random, logged (never with hidden hands: the service holds the deck)
      case "DRAW": { Side s = Side.valueOf(a.arg(1)); g.need(!g.hiddenHands() && g.solo == null && g.epic == null, "err.override"); g.hands.get(s).add(g.drawCard(s)); g.log("log.correctDraw", s); break; }
      case "DISCARD": { Side s = Side.valueOf(a.arg(1)); g.need(!g.hiddenHands() && g.solo == null && g.epic == null && !g.hands.get(s).isEmpty(), "err.override"); Card c = g.hands.get(s).remove(g.rand(g.hands.get(s).size())); g.discard.add(c); g.log("log.correctDiscard", s); break; }
      case "BANNERS": { Side s = Side.valueOf(a.arg(1)); int n = Integer.parseInt(a.arg(2)); g.need(n >= 0, "err.override");
        // the banner track too: a banner added by hand takes a slot of its own, one taken away leaves the track
        int had = g.banners.get(s); java.util.List<Msg> bl = g.bannerLog.get(s);
        for (int j = had; j < n; j++) bl.add(Msg.of("banner.manual"));
        for (int j = n; j < had && !bl.isEmpty(); j++) bl.remove(bl.size() - 1);
        g.banners.put(s, n); g.log("log.overrideBanners", s, n); g.checkVictory(); break; }
      case "MANUAL": {   // a side plays in Manual: its moves are its own, each a logged override
        if ("ALL".equals(a.arg(1))) { manualAll(g, a); break; }
        Side s = Side.valueOf(a.arg(1)); String mode = a.arg(2); boolean on = !"0".equals(mode);
        g.need(mode != null && (mode.equals("0") || mode.equals("1") || mode.equals("2")), "err.override");
        g.need(on != g.manual.contains(s), "err.notLegalNow");
        if (on) { g.manual.add(s); if ("2".equals(mode)) g.supervised.add(s); g.manualFrom.put(s, g.historySize() + 1); g.manualHand.put(s, g.hands.get(s).size()); }
        else {
          g.need(g.returnCheck(s).isEmpty(), "err.returnCheck");   // put right first
          String at = a.args.size() > 4 ? a.arg(4) : null;   // where play goes on: TURN:<side> or STAND (as it stands)
          g.need(at != null && AT.contains(at), "err.override");
          if (at.startsWith("TURN:")) g.need(g.manual.size() == 1, "err.notLegalNow");
          else g.need(g.procs.isEmpty() || g.manual.size() > 1, "err.halfBattle");
          Integer from = g.manualFrom.remove(s); g.manualHand.remove(s); g.manual.remove(s); g.supervised.remove(s);
          if (from != null) { g.manualSpans.add(new int[] { from, g.historySize() + 1 }); g.log("log.manualSpan", s, from, g.historySize() + 1); }
          if (at.startsWith("TURN:")) g.resumeTurn(Side.valueOf(at.substring(5)));
          else if (g.manual.isEmpty()) g.rulesGoOn();
        }
        g.overrides--;   // switching is not itself a change to the game
        String why = a.args.size() > 3 ? a.arg(3) : "";
        g.log(on ? ("2".equals(mode) ? "log.manualOnSupervised" : "log.manualOn") : "log.manualOff", s, why);
        break;
      }
      case "ORDER": { Piece p = g.piece(Integer.parseInt(a.arg(1))); g.need(g.manual(p.side), "err.notLegalNow"); boolean on = "1".equals(a.arg(2)); p.ordered = on; g.log(on ? "log.manualOrder" : "log.manualUnorder", Msg.p(p)); break; }
      case "BACK": { g.need(g.anyManual(), "err.notLegalNow");   // a lost piece brought back to a hex, a ship at full strength
        Piece p = g.piece(Integer.parseInt(a.arg(1))); Hex h = Board.parse(a.arg(2));
        g.need(p.gone && g.board.onBoard(h) && (p.isLeader() ? g.leaderAt(h) == null : !g.occupied(h)), "err.override");
        p.gone = false; p.hex = h; if (!p.isLeader()) p.blocks = Math.max(p.kind.blocks, p.startBlocks); g.log("log.manualBack", Msg.p(p), h); break;
      }
      case "ROLL": { g.need(g.anyManual(), "err.notLegalNow");   // n dice by hand, through the module's dice (secured as any roll); at a target: its hits and flags counted
        int n = Integer.parseInt(a.arg(1)); g.need(n >= 1 && n <= 16, "err.override");
        Piece at = a.args.size() > 3 && !a.arg(2).equals("-") ? g.piece(Integer.parseInt(a.arg(2))) : null, d = at != null ? g.piece(Integer.parseInt(a.arg(3))) : null;
        java.util.List<Types.Face> faces = g.rollDice(n);
        Game.Roll r = g.showRoll(at != null ? at.side : g.active(), Msg.of("ov.manualRoll"), faces, d == null ? -1 : d.id);
        if (d != null) {
          java.util.List<Types.Face> hit = Combat.hitFaces(g, at, d);   // the faces the rules count as hits on this target
          int hits = 0, flags = 0;
          for (Types.Face f : faces) { if (f == Types.Face.FLAG) flags++; else if (hit.contains(f)) hits++; }
          r.hits = hits; r.flags = flags; r.hitFaces = java.util.EnumSet.noneOf(Types.Face.class); r.hitFaces.addAll(hit);
          if (g.supervised(at.side)) { int rules = Combat.diceByRules(g, at, d); g.log(rules == n ? "log.monitorDiceOk" : "log.monitorDiceNo", n, rules); }
          g.log("log.manualRollAt", Msg.p(at), Msg.dice(faces), Msg.p(d), hits, flags);
        } else g.log("log.manualRoll", n, Msg.dice(faces));
        break;
      }
      case "DRAWC": { g.need(g.anyManual(), "err.notLegalNow"); Side s = Side.valueOf(a.arg(1)); g.need(!g.hiddenHands(), "err.override"); g.hands.get(s).add(g.drawCard(s)); g.log("log.manualDraw", s); break; }
      case "TAKEDISC": { g.need(g.anyManual(), "err.notLegalNow"); Side s = Side.valueOf(a.arg(1)); Card c = Card.valueOf(a.arg(2)); g.need(!g.hiddenHands() && g.discard.remove(c), "err.override"); g.hands.get(s).add(c); g.log("log.manualTake", s, c); break; }
      case "DISCARDC": { g.need(g.anyManual(), "err.notLegalNow"); Side s = Side.valueOf(a.arg(1)); Card c = Card.valueOf(a.arg(2)); g.need(!g.hiddenHands() && g.hands.get(s).remove(c), "err.override"); g.discard.add(c); g.log("log.manualDiscard", s, c); break; }
      default: throw g.err("err.override");
    }
  }
}
