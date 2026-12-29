package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.Hex;

/**
 * Umpire overrides: anything the rules engine would not allow, logged as an override (with a connected opponent's
 * agreement, handled by the client). OVERRIDE|BLOCKS|id|n, OVERRIDE|PLACE|id|c,r, OVERRIDE|REMOVE|id, OVERRIDE|BANNERS|SIDE|n, OVERRIDE|DRAW|SIDE, OVERRIDE|DISCARD|SIDE.
 */
final class Overrides {
  private Overrides() {}
  static void apply(Game g, Action a) {
    String k = a.arg(0);
    g.overrides++;
    switch (k) {
      case "BLOCKS": { Piece p = g.piece(Integer.parseInt(a.arg(1))); int n = Integer.parseInt(a.arg(2)); g.need(!p.isLeader() && n >= 1 && n <= Math.max(p.kind.blocks, p.startBlocks), "err.override"); p.blocks = n; g.log("log.overrideBlocks", Msg.p(p), n); break; }
      case "PLACE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); Hex h = Board.parse(a.arg(2)); g.need(g.board.onBoard(h), "err.override"); p.hex = h; p.gone = false; g.log("log.overridePlace", Msg.p(p), h); break; }
      case "REMOVE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); g.removeNoBanner(p, "log.overrideRemove"); break; }
      // hand corrections (core PlayFlow.correction, v0.143.0; standard "Hand corrections", as CCN #167): a card drawn into a
      // hand, or one discarded from it at random, logged (never with hidden hands: the service holds the deck)
      case "DRAW": { Side s = Side.valueOf(a.arg(1)); g.need(!g.hiddenHands() && g.solo == null && g.epic == null, "err.override"); g.hands.get(s).add(g.drawCard(s)); g.log("log.correctDraw", s); break; }
      case "DISCARD": { Side s = Side.valueOf(a.arg(1)); g.need(!g.hiddenHands() && g.solo == null && g.epic == null && !g.hands.get(s).isEmpty(), "err.override"); Card c = g.hands.get(s).remove(g.rand(g.hands.get(s).size())); g.discard.add(c); g.log("log.correctDiscard", s); break; }
      case "BANNERS": { Side s = Side.valueOf(a.arg(1)); int n = Integer.parseInt(a.arg(2)); g.banners.put(s, n); g.log("log.overrideBanners", s, n); g.checkVictory(); break; }
      default: throw g.err("err.override");
    }
  }
}
