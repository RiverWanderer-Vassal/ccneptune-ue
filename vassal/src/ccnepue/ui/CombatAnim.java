// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Msg;

import ccnepue.engine.*;
import ccnepue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.*;
import java.util.*;

/**
 * Combat animation: a volley of arrows, sling stones or javelins for Ranged Combat, a thrown stone on a high arc for war
 * machines, a lunge and clash for Close Combat, and a red pulse on the target for each hit. Started for each new dice
 * roll (never when a game is loaded or rebuilt).
 */
final class CombatAnim {
  enum Kind { VOLLEY, STONE, MELEE }
  final Kind kind; final int shooterId; final Point2D from, to; final long start; final int hits, shots; final long seed;
  static final int DUR = 1500;

  CombatAnim(Kind k, int shooterId, Point2D from, Point2D to, int hits, int shots, long seed) {
    kind = k; this.shooterId = shooterId; this.from = from; this.to = to; this.hits = hits; this.shots = shots; this.seed = seed;
    start = ccue.show.Clock.now();
  }
  CombatAnim again() { return new CombatAnim(kind, shooterId, from, to, hits, shots, seed); }
  double t() { return Math.min(1, (ccue.show.Clock.now() - start) / (double) DUR); }
  boolean done() { return t() >= 1; }

  /** The animation for a roll (or null for rolls that are not an attack: leader checks, card dice…). */
  /** The rolls that are an attack on a ship, for the battle close-up: fire, close combat, battle back, First Strike, rams. */
  static final java.util.Set<String> ATTACKS = new java.util.HashSet<>(java.util.Arrays.asList(
      "roll.ranged", "roll.close", "roll.bonus", "roll.battleBack", "roll.firstStrike", "roll.ram", "roll.ramReroll", "roll.diekplus"));
  /** The attacker's and the target's hex centres of an attack roll (the battle close-up's two ends), or null. */
  static Point2D[] ends(Game g, Game.Roll r, java.util.function.Function<Hex, Point2D> centre) {
    if (r.title == null || r.title.args.length < 1 || !(r.title.args[0] instanceof Msg.P) || r.targetId <= 0 || !ATTACKS.contains(r.title.key)) return null;
    try {
      Piece a = g.piece(((Msg.P) r.title.args[0]).id), t = g.piece(r.targetId);
      return a.hex == null || t.hex == null ? null : new Point2D[] { centre.apply(a.hex), centre.apply(t.hex) };
    } catch (RuntimeException e) { return null; }
  }
  static CombatAnim of(Game g, Game.Roll r, java.util.function.Function<Hex, Point2D> centre) {
    if (r.title == null || r.title.args.length < 2 || !(r.title.args[0] instanceof Msg.P) || r.targetId <= 0) return null;
    String k = r.title.key;
    boolean ranged = k.equals("roll.ranged");
    boolean melee = k.equals("roll.close") || k.equals("roll.bonus") || k.equals("roll.battleBack") || k.equals("roll.firstStrike") || k.equals("roll.evade");
    if (!ranged && !melee) return null;
    Piece a, t;
    try { a = g.piece(((Msg.P) r.title.args[0]).id); t = g.piece(r.targetId); } catch (RuntimeException e) { return null; }
    if (a.hex == null || t.hex == null) return null;
    int hits = r.result != null && r.result.args.length > 0 && r.result.args[0] instanceof Integer ? (Integer) r.result.args[0] : 0;
    Kind kind = melee ? Kind.MELEE : a.kind != null && a.kind.warMachine() ? Kind.STONE : Kind.VOLLEY;
    return new CombatAnim(kind, a.id, centre.apply(a.hex), centre.apply(t.hex), hits, Math.max(1, r.faces.size()), r.faces.hashCode());
  }

  /** Offset for the attacking unit's blocks (Close Combat lunge), in board units. */
  Point2D lunge() {
    if (kind != Kind.MELEE) return new Point2D.Double();
    double t = t(), amt = t < 0.35 ? t / 0.35 : t < 0.6 ? 1 : Math.max(0, 1 - (t - 0.6) / 0.4);
    double s = 0.30 * amt;
    return new Point2D.Double((to.getX() - from.getX()) * s, (to.getY() - from.getY()) * s);
  }

  void paint(Graphics2D g, double R) {
    double t = t();
    Random rnd = new Random(seed);
    Stroke old = g.getStroke();
    double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), len = Math.max(1, Math.hypot(dx, dy));
    if (kind == Kind.VOLLEY) {
      int n = Math.min(10, 3 + shots * 2);
      for (int i = 0; i < n; i++) {
        double t0 = rnd.nextDouble() * 0.3, ft = (t - t0) / 0.4;
        double ox = (rnd.nextDouble() - 0.5) * R * 0.7, oy = (rnd.nextDouble() - 0.5) * R * 0.5;
        double tx = (rnd.nextDouble() - 0.5) * R * 0.7, ty = (rnd.nextDouble() - 0.5) * R * 0.5;
        if (ft > 0 && ft < 1) {
          double arc = Math.sin(Math.PI * ft) * Math.min(R, len * 0.25);
          double x = from.getX() + ox + (dx + tx - ox) * ft, y = from.getY() + oy + (dy + ty - oy) * ft - arc;
          double slope = Math.cos(Math.PI * ft) * Math.PI * Math.min(R, len * 0.25) / len;   // the arrow points along its arc
          double ux = dx / len, uy = dy / len - slope, ul = Math.hypot(ux, uy); ux /= ul; uy /= ul;
          double bx = x - ux * R * 0.32, by = y - uy * R * 0.32;
          g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.setColor(new Color(60, 40, 20, 230)); g.draw(new Line2D.Double(bx, by, x, y));
          Path2D head = new Path2D.Double(); head.moveTo(x + ux * 6, y + uy * 6); head.lineTo(x - uy * 4, y + ux * 4); head.lineTo(x + uy * 4, y - ux * 4); head.closePath();
          g.setColor(new Color(40, 40, 40)); g.fill(head);
          g.setColor(new Color(240, 240, 230, 220)); g.setStroke(new BasicStroke(1.5f)); g.draw(new Line2D.Double(bx, by, bx - uy * 3 + ux * 4, by + ux * 3 + uy * 4));   // fletching
        }
        if (ft >= 1 && ft < 1.8) puff(g, to.getX() + tx, to.getY() + ty + R * 0.15, R * 0.12 * ft, (int) (150 * (1.8 - ft) / 0.8));
      }
    } else if (kind == Kind.STONE) {
      double ft = (t - 0.05) / 0.55;
      if (ft > 0 && ft < 1) {
        double x = from.getX() + dx * ft, y = from.getY() + dy * ft - Math.sin(Math.PI * ft) * R * 1.2;
        g.setColor(new Color(0, 0, 0, 60)); g.fill(new Ellipse2D.Double(from.getX() + dx * ft - 8, from.getY() + dy * ft - 3, 16, 6));
        g.setColor(new Color(95, 85, 70)); g.fill(new Ellipse2D.Double(x - 9, y - 9, 18, 18));
        g.setColor(new Color(150, 140, 120)); g.fill(new Ellipse2D.Double(x - 5, y - 6, 7, 6));
      }
      if (ft >= 1 && ft < 1.8) puff(g, to.getX(), to.getY(), R * (0.2 + 0.5 * (ft - 1)), (int) (200 * (1.8 - ft) / 0.8));
    } else {   // Close Combat: clash between the lines while the attacker lunges in
      if (t > 0.3 && t < 0.7) {
        double mx = from.getX() + dx * 0.62, my = from.getY() + dy * 0.62;
        g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 14; i++) {
          double a = rnd.nextDouble() * Math.PI * 2, l = R * (0.18 + rnd.nextDouble() * 0.35) * (t - 0.3) / 0.4;
          double sx = mx + (rnd.nextDouble() - 0.5) * R * 0.5, sy = my + (rnd.nextDouble() - 0.5) * R * 0.4;
          g.setColor(new Color(255, 240, 170, (int) (230 * (1 - Math.abs(t - 0.5) / 0.2 * 0.6))));
          g.draw(new Line2D.Double(sx, sy, sx + Math.cos(a) * l, sy + Math.sin(a) * l));
        }
        puff(g, mx, my + R * 0.1, R * 0.55 * (t - 0.3) / 0.4 + R * 0.15, 120);   // dust
      }
    }
    double hitT = kind == Kind.MELEE ? 0.5 : 0.55;
    for (int i = 0; i < hits; i++) {
      double e = (t - hitT - i * 0.12) / 0.3;
      if (e > 0 && e < 1) {
        g.setColor(new Color(220, 30, 20, (int) (200 * (1 - e))));
        g.setStroke(new BasicStroke(8f));
        double r = R * (0.45 + 0.4 * e);
        g.draw(new Ellipse2D.Double(to.getX() - r, to.getY() - r * 0.8, 2 * r, 1.6 * r));
      }
    }
    g.setStroke(old);
  }

  static void puff(Graphics2D g, double x, double y, double r, int alpha) {
    if (alpha <= 0 || r <= 0) return;
    g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[] { 0f, 1f },
        new Color[] { new Color(222, 205, 160, Math.min(255, alpha)), new Color(222, 205, 160, 0) }));
    g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
  }
}
