package ccue.ui;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * The battlefield's own buttons, top right (from CCN UE; docs/standards.md, "The battlefield in a window of its own" and
 * "Test reports and comments"): zoom in, zoom out, the whole battlefield, the battlefield in its own window (or back),
 * and, once there is an action, a comment on it. Painted on the board (not Swing buttons), so a game draws them in its
 * own paint and tests clicks with {@link #at}. Game-neutral: the game says what each does.
 */
public final class BoardButtons {
  private BoardButtons() {}
  public static final int ZOOM_IN = 0, ZOOM_OUT = 1, FIT = 2, WINDOW = 3, COMMENT = 4;
  static final Color FACE = new Color(255, 250, 235, 215), EDGE = new Color(0x8c7a52), INK = new Color(0x2a1d0a);

  /** Button i's place on a board w pixels wide. */
  public static Rectangle at(int w, int i) { return new Rectangle(w - 40, 10 + i * 36, 30, 30); }

  /** Paints buttons 0..3 and, if comment, the fifth. windowOpen: the battlefield is in its own window (the icon says back). */
  public static void paint(Graphics2D g, int w, boolean windowOpen, boolean comment) {
    String[] t = { "+", "−", "⤢" };
    for (int i = 0; i < 4; i++) {
      Rectangle r = at(w, i); face(g, r);
      if (i == WINDOW) { windowIcon(g, r, windowOpen); continue; }
      g.setColor(INK); g.setFont(new Font("SansSerif", Font.BOLD, i >= 2 ? 16 : 20));
      FontMetrics fm = g.getFontMetrics(); g.drawString(t[i], r.x + (r.width - fm.stringWidth(t[i])) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
    if (comment) { Rectangle r = at(w, COMMENT); face(g, r); commentIcon(g, r); }
  }
  /** Which button a point is on (-1 for none); COMMENT only when shown. */
  public static int hit(int w, Point p, boolean comment) {
    for (int i = 0; i < (comment ? 5 : 4); i++) if (at(w, i).contains(p)) return i;
    return -1;
  }
  static void face(Graphics2D g, Rectangle r) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(FACE); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
    g.setColor(EDGE); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
  }
  /** A speech bubble with lines of writing. */
  public static void commentIcon(Graphics2D g, Rectangle r) {
    g.setStroke(new BasicStroke(1.6f)); g.setColor(INK);
    int x = r.x + 6, y = r.y + 7, w = 18, h = 12;
    g.drawRoundRect(x, y, w, h, 5, 5);
    g.drawLine(x + 4, y + h, x + 3, y + h + 5); g.drawLine(x + 3, y + h + 5, x + 9, y + h);
    g.setStroke(new BasicStroke(1.2f));
    g.drawLine(x + 4, y + 4, x + w - 4, y + 4); g.drawLine(x + 4, y + 8, x + w - 7, y + 8);
  }
  /** A window coming out of another, or (back) an arrow going into it. */
  public static void windowIcon(Graphics2D g, Rectangle r, boolean back) {
    g.setStroke(new BasicStroke(1.6f)); g.setColor(INK);
    int x = r.x + 7, y = r.y + 8, w = 12, h = 10;
    g.drawRect(x, y + 4, w, h);
    if (back) { g.drawLine(x + w + 3, y, x + 6, y + 8); g.drawLine(x + 6, y + 8, x + 6, y + 4); g.drawLine(x + 6, y + 8, x + 10, y + 8); }
    else { g.setColor(new Color(255, 250, 235)); g.fillRect(x + 5, y, w, h); g.setColor(INK); g.drawRect(x + 5, y, w, h); g.drawLine(x + 5, y + 3, x + 5 + w, y + 3); }
  }

  // ---------------------------------------------------------------- the full set (core v0.59.0)
  /**
   * The full set of map buttons that CCN UE and CCA UE show down the battlefield's right edge (Mark, 30 Nov 2026: "CCSB -
   * and I guess CCM - do not have the full set of map buttons yet. these should be core already ... Error reporting and
   * chat logging is key to module development"). In this order, one slot each, 36 px apart:
   * zoom in, zoom out, the whole battlefield, the battlefield's own window (or back), the line of sight thread's eye (lit
   * while it is on), a comment on the last action for the test report (once there is an action), a photo of the
   * battlefield now (once the game has begun; faded once this moment's photo is taken; "END" on the last one), and the
   * game's report and video (once the game is over). A slot not shown leaves its place empty, so the others never move.
   * The words are the game's: {@link #tipKey} names the standard keys {@code ui.mapTip.*}.
   */
  public static final int SLOT_LOS = 4, SLOT_COMMENT = 5, SLOT_PHOTO = 6, SLOT_VIDEO = 7, SLOT_DICE = 8, SLOTS = 9;
  /** What the full set shows now. */
  public static final class State {
    /** The battlefield is in its own window (the window button says back). */
    public boolean windowOpen;
    /** The line of sight button is offered (a game in play), and the thread is on. */
    public boolean los, losOn;
    /** The comment button: there is an action to comment on. */
    public boolean comment;
    /** The photo button: {@link #PHOTO_NONE}, {@link #PHOTO_READY}, {@link #PHOTO_TAKEN}. */
    public int photo;
    /** The photo would be the game's last ("END" on the camera). */
    public boolean photoEnd;
    /** The report and video button: the game is over. */
    public boolean video;
    /** The dice tray button: a game on the board (not a film or a lesson), and the tray window is open (lit). From CCN
     *  (Mark, Rolica [t12.4.207]); Samurai Battles proposed it for core (29 Dec 2026). */
    public boolean dice, diceOn;
  }
  public static final int PHOTO_NONE = 0, PHOTO_READY = 1, PHOTO_TAKEN = 2;

  /** Is slot i shown in this state. */
  public static boolean shown(int i, State s) {
    switch (i) {
      case ZOOM_IN: case ZOOM_OUT: case FIT: case WINDOW: return true;
      case SLOT_LOS: return s.los;
      case SLOT_COMMENT: return s.comment;
      case SLOT_PHOTO: return s.photo != PHOTO_NONE;
      case SLOT_VIDEO: return s.video;
      case SLOT_DICE: return s.dice;
      default: return false;
    }
  }
  /** Paints every button the state shows. */
  public static void paintAll(Graphics2D g, int w, State s) {
    paint(g, w, s.windowOpen, false);
    if (s.los) { Rectangle r = at(w, SLOT_LOS); lit(g, r, s.losOn); losIcon(g, r, s.losOn); }
    if (s.comment) { Rectangle r = at(w, SLOT_COMMENT); face(g, r); commentIcon(g, r); }
    if (s.photo != PHOTO_NONE) { Rectangle r = at(w, SLOT_PHOTO); boolean taken = s.photo == PHOTO_TAKEN; faded(g, r, taken); cameraIcon(g, r, taken, s.photoEnd); }
    if (s.video) { Rectangle r = at(w, SLOT_VIDEO); face(g, r); filmIcon(g, r); }
    if (s.dice) { Rectangle r = at(w, SLOT_DICE); lit(g, r, s.diceOn); diceIcon(g, r); }
  }
  /** Which shown button a point is on (-1 for none). */
  public static int hitAll(int w, Point p, State s) {
    for (int i = 0; i < SLOTS; i++) if (shown(i, s) && at(w, i).contains(p)) return i;
    return -1;
  }
  /** The hover text's key for slot i ({@code ui.mapTip.zoomIn}, {@code .zoomOut}, {@code .fit}, {@code .window} or
   *  {@code .windowBack}, {@code .los} or {@code .losOff}, {@code .comment}, {@code .photo} or {@code .photoTaken},
   *  {@code .video}; the dice tray's {@code ui.diceTray.title}); null for none. */
  public static String tipKey(int i, State s) {
    switch (i) {
      case ZOOM_IN: return "ui.mapTip.zoomIn";
      case ZOOM_OUT: return "ui.mapTip.zoomOut";
      case FIT: return "ui.mapTip.fit";
      case WINDOW: return s.windowOpen ? "ui.mapTip.windowBack" : "ui.mapTip.window";
      case SLOT_LOS: return s.losOn ? "ui.mapTip.losOff" : "ui.mapTip.los";
      case SLOT_COMMENT: return "ui.mapTip.comment";
      case SLOT_PHOTO: return s.photo == PHOTO_TAKEN ? "ui.mapTip.photoTaken" : "ui.mapTip.photo";
      case SLOT_VIDEO: return "ui.mapTip.video";
      case SLOT_DICE: return "ui.diceTray.title";
      default: return null;
    }
  }
  /** The face of a button that can be lit (the line of sight eye while the thread is on). */
  public static void lit(Graphics2D g, Rectangle r, boolean on) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(on ? new Color(255, 214, 120, 235) : FACE); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
    g.setColor(on ? new Color(0xb0402a) : EDGE); g.setStroke(new BasicStroke(on ? 2.2f : 1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
  }
  /** Two dice, drawn: the dice tray window's button (CCN's, as Samurai Battles and Ancients copied it). */
  public static void diceIcon(Graphics2D g, Rectangle r) {
    g.setStroke(new BasicStroke(1.4f));
    int[][] d = { { r.x + 5, r.y + 11, 12 }, { r.x + 14, r.y + 6, 11 } };
    for (int[] q : d) {
      g.setColor(new Color(255, 250, 235)); g.fillRoundRect(q[0], q[1], q[2], q[2], 4, 4);
      g.setColor(INK); g.drawRoundRect(q[0], q[1], q[2], q[2], 4, 4);
    }
    g.fillOval(r.x + 7, r.y + 13, 3, 3); g.fillOval(r.x + 12, r.y + 18, 3, 3);   // the front die's two
    g.fillOval(r.x + 18, r.y + 10, 3, 3);   // the back die's one
  }
  static void faded(Graphics2D g, Rectangle r, boolean faded) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new Color(255, 250, 235, faded ? 120 : 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
    g.setColor(faded ? new Color(190, 180, 160) : EDGE); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
  }
  /** An eye with a dashed thread from it (red while the thread is on); CCA's LosThread.icon. */
  public static void losIcon(Graphics2D g, Rectangle r, boolean on) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    int cx = r.x + 9, cy = r.y + r.height / 2;
    g.setStroke(new BasicStroke(1.6f)); g.setColor(INK);
    Path2D eye = new Path2D.Double(); eye.moveTo(cx - 6, cy); eye.quadTo(cx, cy - 7, cx + 6, cy); eye.quadTo(cx, cy + 7, cx - 6, cy); g.draw(eye);
    g.fill(new Ellipse2D.Double(cx - 2, cy - 2, 4, 4));
    g.setColor(on ? new Color(0xd02020) : new Color(30, 120, 200)); g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 3f, 3f }, 0f));
    g.drawLine(cx + 7, cy, r.x + r.width - 5, cy);
    g.fill(new Ellipse2D.Double(r.x + r.width - 8, cy - 2.5, 5, 5));
  }
  /** A camera (greyed once taken); "END" under it for the game's last photo. */
  public static void cameraIcon(Graphics2D g, Rectangle r, boolean taken, boolean end) {
    Color ink = taken ? new Color(170, 160, 140) : new Color(0x4a3a1a);
    g.setColor(ink);
    g.fillRoundRect(r.x + 5, r.y + 10, 20, 13, 4, 4); g.fillRect(r.x + 11, r.y + 7, 8, 4);
    g.setColor(taken ? new Color(235, 230, 220) : new Color(255, 250, 235)); g.fillOval(r.x + 10, r.y + 12, 10, 10);
    g.setColor(ink); g.fillOval(r.x + 12, r.y + 14, 6, 6);
    if (end) { g.setFont(new Font("SansSerif", Font.BOLD, 8)); g.setColor(new Color(0xb0402a)); g.drawString("END", r.x + 8, r.y + 30); }
  }
  /** A film camera. */
  public static void filmIcon(Graphics2D g, Rectangle r) {
    g.setColor(new Color(0x4a3a1a)); g.fillRoundRect(r.x + 4, r.y + 9, 15, 12, 3, 3);
    g.fillPolygon(new int[] { r.x + 19, r.x + 26, r.x + 26 }, new int[] { r.y + 15, r.y + 10, r.y + 20 }, 3);
  }
}
