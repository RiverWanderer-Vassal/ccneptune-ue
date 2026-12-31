// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.ui.BannerTrack;
import ccue.ui.BannerTrack.Slot;
import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A side's Victory Banner track (core v0.124.0, "The Victory Banner track"), opened by clicking the banner count on its
 * bar: each enemy ship sunk or captured (its block, army colour behind it, its strength), each lost admiral, and any other
 * banner (a transport, enemy camps, a ship off the far edge) as the side's banner, the turn under each; then the banners
 * held now for objectives (hourglass); then the empty slots still to win.
 */
final class NepBannerTrack implements BannerTrack.Host {
  final GamePanel panel; final Side s;
  NepBannerTrack(GamePanel panel, Side s) { this.panel = panel; this.s = s; }
  /** Strengths as the board shows them: Medieval's numeral in Labels and One block (core v0.197.1). */
  @Override public boolean numeral() { return BoardCanvas.numeralView(); }

  static void toggle(Component near, GamePanel panel, Side s) {
    if (panel.c.game() == null) return;
    BannerTrack.toggle(near, panel, s, new NepBannerTrack(panel, s));
  }

  Game g() { return panel.c.game(); }
  @Override public String title() { Game g = g(); return I18n.t("ui.track.title", g == null ? "" : I18n.side(g, s)); }
  @Override public Color sideColor() { return panel.board.sideColor(s); }
  @Override public int needed() { Game g = g(); return g == null ? 0 : g.bannersNeeded(s); }
  @Override public BufferedImage banner() { Game g = g(); return g == null ? null : BoardCanvas.bannerImage(g, s); }
  @Override public int count() { Game g = g(); return g == null ? 0 : g.banners(s); }

  @Override public List<Slot> won() {
    Game g = g(); List<Slot> out = new ArrayList<>(); if (g == null) return out;
    List<Integer> turns = turns(g);
    List<Msg> why = g.bannerLog(s);
    for (int i = 0; i < why.size(); i++) {
      Msg m = why.get(i);
      int t = i < turns.size() ? turns.get(i) : 0;
      String under = t > 0 ? I18n.t("ui.track.turn", (t + 1) / 2) : null;
      String tip = m == null ? I18n.t("ui.track.banner") : I18n.r(g, m);
      Piece p = m != null && "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P ? piece(g, ((Msg.P) m.args[0]).id) : null;
      BufferedImage art = p == null ? null : BoardCanvas.art(p);
      if (art != null) out.add(Slot.unit(art, panel.board.sideColor(p.side), p.isLeader() || p.startBlocks <= 1 ? null : String.valueOf(g.bannerStrength(p)), under, tip));
      else out.add(Slot.banner(under, tip));
    }
    return out;
  }

  /** Objective banners held now (they count while held). */
  @Override public List<Slot> held() {
    Game g = g(); List<Slot> out = new ArrayList<>(); if (g == null) return out;
    int n = Math.max(0, g.banners(s) - g.bannerLog(s).size());
    for (int i = 0; i < n; i++) { Slot h = Slot.banner(null, I18n.t("ui.track.heldNow")); h.hourglass = true; out.add(h); }
    return out;
  }

  /** The turn each of side s's banners was won, in order, from the log's "gains a Victory Banner" lines. */
  List<Integer> turns(Game g) {
    List<Integer> out = new ArrayList<>(); List<Msg> l = g.logMsgs();
    for (int i = 0; i < l.size(); i++) {
      Msg m = l.get(i);
      if (m == null || !"log.banner".equals(m.key) || m.args.length == 0 || m.args[0] != s) continue;
      String idx = g.stepIndex(g.logStep(i));
      int t = 0; if (idx != null) try { t = Integer.parseInt(idx.substring(1, idx.indexOf('.'))); } catch (RuntimeException e) { t = 0; }
      out.add(t);
    }
    return out;
  }
  static Piece piece(Game g, int id) { try { return g.piece(id); } catch (RuntimeException e) { return null; } }
}
