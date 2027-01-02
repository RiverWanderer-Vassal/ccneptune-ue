// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The battle log's iconography (Mark, 4 Nov 2026): each entry opens with an icon for its kind of action (a card played,
 * a move, a close combat, ranged fire, a retreat, a loss, a banner…) and the unit's own block, dice show as die
 * faces, and each turn opens with a bar in the side's colour, so the log can be scanned at a glance.
 */
final class LogIcons {
  private LogIcons() {}
  static final int S = 16;

  /** An image scaled into a small square (or card-shaped) icon. */
  static final class Img implements Icon {
    final BufferedImage im; final int w, h;
    Img(BufferedImage im, int w, int h) { this.im = im; this.w = w; this.h = h; }
    @Override public int getIconWidth() { return w + 3; }
    @Override public int getIconHeight() { return h; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      if (im == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      double sc = Math.min((double) w / im.getWidth(), (double) h / im.getHeight());
      int dw = (int) Math.round(im.getWidth() * sc), dh = (int) Math.round(im.getHeight() * sc);
      g.drawImage(im, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, null);
      g.dispose();
    }
  }
  /** Drawn glyphs for actions with no art of their own. */
  static final class Glyph implements Icon {
    final String kind; final Color col;
    Glyph(String kind, Color col) { this.kind = kind; this.col = col; }
    @Override public int getIconWidth() { return S + 3; }
    @Override public int getIconHeight() { return S; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.translate(x, y); g.setColor(col);
      switch (kind) {
        case "move": {   // a solid arrow
          g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.draw(new Line2D.Double(2, 8, 11, 8));
          Path2D p = new Path2D.Double(); p.moveTo(9, 3.5); p.lineTo(15, 8); p.lineTo(9, 12.5); p.closePath(); g.fill(p);
          break;
        }
        case "fire": {   // a dashed arrow: ranged combat
          g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 2.5f, 2.5f }, 0));
          g.draw(new Line2D.Double(1, 13, 11, 4));
          g.setStroke(new BasicStroke(2f));
          Path2D p = new Path2D.Double(); p.moveTo(9, 1.5); p.lineTo(15, 1.5); p.lineTo(13, 7.5); p.closePath(); g.fill(p);
          break;
        }
        case "lost": {   // a block with a minus: blocks lost
          g.fillRoundRect(2, 3, 12, 11, 3, 3);
          g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2f)); g.draw(new Line2D.Double(5, 8.5, 11, 8.5));
          break;
        }
        case "gone": {   // a cross: eliminated
          g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.draw(new Line2D.Double(3, 3, 13, 13)); g.draw(new Line2D.Double(13, 3, 3, 13));
          break;
        }
        case "order": {   // a tick: ordered
          g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.draw(new Line2D.Double(3, 9, 7, 13)); g.draw(new Line2D.Double(7, 13, 14, 3));
          break;
        }
        case "rule": {   // a scroll mark: scenario and special rules
          g.fillRoundRect(3, 2, 10, 12, 3, 3); g.setColor(Color.WHITE);
          for (int i = 0; i < 3; i++) g.fillRect(5, 5 + i * 3, 6, 1);
          break;
        }
        default: g.fillOval(5, 5, 6, 6);
      }
      g.dispose();
    }
  }
  /** A die face, from the module's dice art. */
  static Icon die(Face f) { return new Img(BoardCanvas.face(f), 14, 14); }

  static final Color MOVE = new Color(0x2f6f9f), LOSS = new Color(0xb02020), GREEN = new Color(0x2a7a2a), GREY = new Color(0x6a6050);

  /** The icon for a log entry's kind of action, or null. */
  static Icon action(Game g, Msg m) {
    String k = m.key;
    switch (k) {
      case "log.plays": case "log.counterBecomes": case "log.epicField": case "log.epicInspired": case "log.epicArmy": case "log.po3Kept": case "log.epicKept":
        { Card c = arg(m, Card.class); return c != null ? new Img(CardFaces.image(c), 11, 15) : new Img(CardFaces.back(), 11, 15); }
      case "log.draws": case "log.firstStrikeDraw": case "log.handGrows": case "log.epicDraws": case "log.epicDrawThree": case "log.po3Deal": case "log.cdgDeal": case "log.bannerCards":
        return new Img(CardFaces.back(), 11, 15);
      case "log.ordered": case "log.autoOrdered": case "log.preOrdered": case "log.groupOrdered": case "log.rallied": case "log.reserveCalled": case "log.epicInitOrdered": case "log.epicAllot":
        return new Glyph("order", GREEN);
      case "log.moves": case "log.leaderAttaches": case "log.leaderAttachesStop": case "log.enters": case "log.momentum": case "log.cavExtra": case "log.exits": case "log.evades": case "log.evadeStep": case "log.leaderEvades": case "log.reformed":
        return new Glyph("move", MOVE);
      case "log.closeCombat": case "log.bonusCombat": case "log.battleBack": case "log.firstStrike": case "log.po3Strikes": case "log.rampage":
        return die(Face.SWORD);
      case "log.fires": return new Glyph("fire", MOVE);
      case "log.retreats": case "log.mustRetreat": case "log.ignoresFlags": case "log.retreatBlocked": case "log.epicInitRetreatUnit":
        return die(Face.FLAG);
      case "log.loses": case "log.epicInitLossUnit": return new Glyph("lost", LOSS);
      case "log.eliminated": case "log.leaderEliminated": case "log.leaderOff": return new Glyph("gone", LOSS);
      case "log.banner": case "log.captures": case "log.wins": case "log.draw": case "log.concedes": case "log.campRemoved": {
        Side s = arg(m, Side.class);
        return new Img(BoardCanvas.bannerImage(g, s == null ? Side.TOP : s), 14, 14);
      }
      case "log.scenario": case "log.scenarioName": case "log.specialRule": case "log.teamGuide": case "log.teamHistorical": return new Glyph("rule", GREY);
      default: return null;
    }
  }
  /** The block of the first piece the entry names (units and leaders), or null. */
  static Icon piece(Game g, Msg m) {
    for (Object o : m.args) if (o instanceof Msg.P) {
      Piece p = g.piece(((Msg.P) o).id);
      if (p == null) return null;
      BufferedImage im = BoardCanvas.art(p);
      return im == null ? null : new Img(im, 15, 15);
    }
    return null;
  }
  @SuppressWarnings("unchecked")
  static <T> T arg(Msg m, Class<T> c) { for (Object o : m.args) if (c.isInstance(o)) return (T) o; return null; }

  /** The turn divider: a full-width bar in the side's colour with the turn's title. */
  static final class TurnBar implements Icon {
    static final Font FONT = new Font("Serif", Font.BOLD, 13);
    final JComponent host; final Color col; final String text;
    TurnBar(JComponent host, Color col, String text) { this.host = host; this.col = col; this.text = text; }
    @Override public int getIconWidth() {   // the log's visible width (its viewport), so no sideways scrolling
      Component v = host.getParent();
      int w = v instanceof JViewport ? v.getWidth() : host.getWidth();
      int tw = host.getFontMetrics(FONT).stringWidth(text) + 18;
      return Math.max(120, w - 30);
    }
    @Override public int getIconHeight() { return 22; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getIconWidth();
      g.setColor(col); g.fillRoundRect(x, y + 2, w, 18, 8, 8);
      g.setColor(Color.WHITE); g.setFont(FONT);
      g.drawString(text, x + 8, y + 15);
      g.dispose();
    }
  }
}
