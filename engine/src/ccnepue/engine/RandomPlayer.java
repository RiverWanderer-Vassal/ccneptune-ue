// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import ccnepue.engine.Board.Hex;
import java.util.*;

/** Plays random legal actions (soak tests; a stand-in opponent until the AI exists). */
public final class RandomPlayer {
  private final Random r;
  public RandomPlayer(Random r) { this.r = r; }

  public Action choose(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case EPIC_ALLOT: {
        int[] n = new int[3]; for (int i = 0; i < d.max; i++) if (r.nextInt(6) > 0) n[r.nextInt(3)]++;
        return new Action(Action.Type.ALLOT, String.valueOf(n[0]), String.valueOf(n[1]), String.valueOf(n[2]));
      }
      case ORDER:
        if (d.pieces.isEmpty() || r.nextInt(6) == 0) return new Action(Action.Type.ORDERS_DONE);
        return new Action(Action.Type.ORDER, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case MOVE: {
        if (r.nextInt(12) == 0) for (Piece q : g.pieces()) if (g.canUnorder(q)) return new Action(Action.Type.UNORDER, String.valueOf(q.id));   // take an order back now and then
        boolean retire = g.epic != null && !g.epic.retireDone(g);
        if (!retire && (d.pieces.isEmpty() || r.nextInt(5) == 0)) return new Action(Action.Type.MOVES_DONE);
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        if (retire) for (int id : d.pieces) { Piece q = g.piece(id); if (q.orderCard == Card.RETIRE_REFORM && !q.moveDone && !g.destinations(q).isEmpty()) p = q; }
        if (d.canDecline && r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);   // after a Diekplus: stop
        if (g.canExit(p) && r.nextInt(2) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF");
        Map<Hex, List<Hex>> ram = g.ramOptions(p), diek = g.diekOptions(p);
        for (int k = 0; k < 2; k++) {   // a ram or a Diekplus now and then
          Map<Hex, List<Hex>> o = k == 0 ? ram : diek;
          if (o.isEmpty() || r.nextInt(3) != 0) continue;
          List<Hex> ts = new ArrayList<>(o.keySet()); Hex t = ts.get(r.nextInt(ts.size()));
          List<Hex> fs = o.get(t); Hex f = fs.get(r.nextInt(fs.size()));
          return new Action(k == 0 ? Action.Type.RAM : Action.Type.DIEKPLUS, String.valueOf(p.id), f.toString(), t.toString());
        }
        List<Hex> hs = new ArrayList<>(g.destinations(p).keySet());
        if (hs.isEmpty() && d.canDecline) return new Action(Action.Type.DECLINE);
        if (hs.isEmpty()) for (int k = 0; k < 2; k++) {   // only a strike left
          Map<Hex, List<Hex>> o = k == 0 ? ram : diek;
          if (o.isEmpty()) continue;
          Hex t = o.keySet().iterator().next();
          return new Action(k == 0 ? Action.Type.RAM : Action.Type.DIEKPLUS, String.valueOf(p.id), o.get(t).get(0).toString(), t.toString());
        }
        if (hs.isEmpty()) return new Action(Action.Type.MOVES_DONE);
        return new Action(Action.Type.MOVE, String.valueOf(p.id), hs.get(r.nextInt(hs.size())).toString());
      }
      case COMBAT: {
        List<Piece> must = new ArrayList<>();
        for (int id : d.pieces) { Piece p = g.piece(id); if (p.mustBattle && !p.battled) must.add(p); }
        if (must.isEmpty() && (d.pieces.isEmpty() || r.nextInt(8) == 0)) return new Action(Action.Type.COMBAT_DONE);
        Piece p = must.isEmpty() ? g.piece(d.pieces.get(r.nextInt(d.pieces.size()))) : must.get(0);
        List<Hex> ts = g.targets(p);
        return new Action(Action.Type.ATTACK, String.valueOf(p.id), ts.get(r.nextInt(ts.size())).toString());
      }
      case EPIC_PLAY: {
        if (!d.options.isEmpty() && (d.cards.isEmpty() || r.nextInt(3) == 0)) return new Action(Action.Type.DECLINE);
        Card c = d.cards.get(r.nextInt(d.cards.size()));
        List<String> ps = g.epic.plays(g, c);
        return new Action(Action.Type.PLAY_CARD, c.name(), ps.get(r.nextInt(ps.size())));
      }
      case EPIC_INITIATIVE: {
        if (!d.options.isEmpty()) return r.nextInt(5) == 0 ? new Action(Action.Type.DECLINE) : new Action(Action.Type.ROLL);
        if (d.canDecline && r.nextInt(6) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      }
      case EPIC_KEEP: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case SOLO_FLIP: return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size())));
      case SOLO_KEEP: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case SOLO_FIRST_STRIKE: {
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        List<Board.Hex> t = new ArrayList<>();
        for (Board.Hex n : g.board.neighbours(p.hex)) { Piece e = g.unitAt(n); if (e != null && e.side != p.side) t.add(n); }
        return new Action(Action.Type.ATTACK, String.valueOf(p.id), t.get(r.nextInt(t.size())).toString());
      }
      case RESPOND: return new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size())));
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.least + r.nextInt(d.max - d.least + 1)));
      case RETREAT: case EVADE: return new Action(Action.Type.RETREAT, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case CHAMPION_BLOCK: return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case PLACE_LEADER: return new Action(Action.Type.SELECT_HEX, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_RETREAT: {
        int n = d.hexes.size() + d.options.size(); int i = r.nextInt(n);
        return new Action(Action.Type.LEADER_RETREAT, i < d.hexes.size() ? d.hexes.get(i).toString() : d.options.get(i - d.hexes.size()));
      }
      case ADVANCE:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.ADVANCE, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case BONUS_ATTACK:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.BONUS_ATTACK, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      case END_TURN: return new Action(Action.Type.DECLINE);
      case SELECT_PIECE:
        if (d.pieces.isEmpty() || r.nextInt(5) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      default: return null;
    }
  }
}
