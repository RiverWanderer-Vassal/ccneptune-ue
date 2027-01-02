// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccue.ui.BattlefieldWindow;
import ccue.engine.Side;
import ccue.engine.Fair;

import ccnepue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import ccue.tournament.Schedule;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.tree.*;

/**
 * Scenario browser: the scenarios as a tree grouped by collection, armies or year, a search box, and a preview with the
 * opening position, the armies, cards, banners and special rules. Scenarios whose special rules are not all enforced
 * yet are listed (on request) and marked, and cannot be started. Bottom row: which side to play, options, and Start.
 */
public final class ScenarioBrowser extends JPanel {
  /** Side choices. The values are protocol strings (compared and saved by the host): display them with {@link #sideText}. */
  public static final String TOP = "Top", BOTTOM = "Bottom", SOLO = "Solo", OBSERVER = "Observer";
  /** Random side (core PlayFlow.randomSide, standard "Random side", v0.143.0): drawn when the game starts, from the sides still free. */
  public static final String RANDOM = "Random side";
  /** A side choice in the UI language, with the army of the scenario if one is given. */
  public static String sideText(String sd, Scenario s) {
    if (sd != null && (sd.startsWith(TOP + " ") || sd.startsWith(BOTTOM + " "))) {   // a Field General's seat (Epic team play)
      String base = sd.substring(0, sd.indexOf(' '));
      return sideText(base, s) + " — " + I18n.t("ui.seat." + seatOf(sd));
    }
    if (TOP.equals(sd)) return s == null ? I18n.t("ui.browser.side.top") : I18n.t("ui.browser.side.topArmy", army(s, Side.TOP));
    if (BOTTOM.equals(sd)) return s == null ? I18n.t("ui.browser.side.bottom") : I18n.t("ui.browser.side.bottomArmy", army(s, Side.BOTTOM));
    if (SOLO.equals(sd)) return I18n.t("ui.browser.side.solo");
    if (OBSERVER.equals(sd)) return I18n.t("ui.browser.side.observer");
    if (RANDOM.equals(sd)) return I18n.t("ui.browser.side.random");
    return sd;
  }
  /** Team play: the seat suffixes of the roster sides ("Top Left"...) and the position letters (Seats). */
  public static final String[] SEAT_SUFFIX = { "", " Left", " Center", " Right", " Left+Right" };
  public static final String SEAT_POS = "OLCRF";
  /** The position letter of a side choice ("Top" -> O, "Top Left" -> L, "Bottom Left+Right" -> F). */
  public static char seatOf(String choice) {
    if (choice == null) return 'O';
    for (int i = SEAT_SUFFIX.length - 1; i > 0; i--) if (choice.endsWith(SEAT_SUFFIX[i])) return SEAT_POS.charAt(i);
    return 'O';
  }
  /** The side choice for a side and a position. */
  public static String seatChoice(String base, char pos) { int i = SEAT_POS.indexOf(pos); return base + SEAT_SUFFIX[Math.max(0, i)]; }
  /** The base side of a choice ("Top Left" -> "Top"). */
  public static String baseOf(String choice) { return choice == null ? null : choice.startsWith(TOP) ? TOP : choice.startsWith(BOTTOM) ? BOTTOM : choice; }
  static String army(Scenario s, Side sd) { String raw = s.sideName.get(sd); return raw == null ? "" : I18n.text().rawOr("army." + raw, raw); }
  static String name(Scenario s) { return I18n.text().scenarioPart(s, "name"); }
  static String date(Scenario s) { return I18n.text().scenarioPart(s, "date"); }
  final List<Scenario> all = new ArrayList<>();
  final JTree tree = new JTree();
  final JTextField search = new JTextField();
  final JComboBox<String> groupBy = new JComboBox<>(groupChoices());
  /** Group by: box, armies, year, and "🏆 Tournament" only while a schedule names Neptune (core v0.161.0/v0.164.0: a game
   *  with no schedules shows no trace of tournaments). */
  static String[] groupChoices() {
    List<String> l = new ArrayList<>(Arrays.asList(I18n.t("ui.browser.by.collection"), I18n.t("ui.browser.by.army"), I18n.t("ui.browser.by.year")));
    if (!Tournaments.schedules().isEmpty()) l.add(ccue.ui.TournamentBar.groupChoice(I18n.t("ui.browser.by.tournament")));
    l.add(I18n.t("ui.recent.group"));   // Recently played, always the last choice (core RecentlyPlayed, v0.262.0)
    return l.toArray(new String[0]);
  }
  /** The scenarios last started on this computer (core RecentlyPlayed; set by the module), or null. */
  public static ccue.ui.RecentlyPlayed recent;
  /** The grouping chosen, as core ScenarioGroups numbers it (Recently played is BY_RECENT wherever it stands in the list). */
  int by() { return I18n.t("ui.recent.group").equals(groupBy.getSelectedItem()) ? BY_RECENT : groupBy.getSelectedIndex(); }
  static final int BY_RECENT = ccue.ui.ScenarioGroups.BY_RECENT;
  static boolean anyRecent() { return recent != null && recent.any(); }
  /** Filters (as CCN UE 0.1.58): battlefield format and game length by the banners needed to win. */
  final JComboBox<String> formatFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.fmt.all"), I18n.t("ui.browser.fmt.standard"), I18n.t("ui.browser.fmt.epic") });
  final JComboBox<String> lengthFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.len.all"), I18n.t("ui.browser.len.45"), I18n.t("ui.browser.len.90"), I18n.t("ui.browser.len.120"), I18n.t("ui.browser.len.180") });
  static int format(Scenario s) { return s.cols >= 20 ? 2 : 1; }
  /** Length band: 1 under 6 banners (about 45 min), 2 six to eight (90), 3 nine to twelve (2 hours), 4 thirteen or more (3 hours). */
  static int length(Scenario s) { return s.banners < 6 ? 1 : s.banners <= 8 ? 2 : s.banners <= 12 ? 3 : 4; }
  final JCheckBox notReadyToo = new JCheckBox(I18n.t("ui.browser.notReadyToo"), false);
  final JButton online = new ccue.ui.BrowserLook.Flat(I18n.t("ui.notes.online"));
  final FitImage preview = new FitImage();
  final JLabel details = new JLabel();
  JScrollPane detailsPane;
  /** The details' wrapping width: the column's, less room for the scroll bar (430 before the column is laid out). */
  int detailsWidth() { int w = detailsPane == null ? 0 : detailsPane.getViewport().getWidth(); return w <= 0 ? 430 : Math.max(200, w - 24); }
  /** Wraps the details to {@link #detailsWidth}: CSS pixels and font metrics differ between platforms, so measure and
   *  narrow until they fit (as the prompt's question). */
  void fitDetails() {
    String t = details.getText(); if (t == null || !t.startsWith("<html><div style='width:")) return;
    int room = detailsWidth(), w = room;
    for (int i = 0; i < 6; i++) {
      details.setText(t.replaceFirst("^<html><div style='width:\\d+px'>", "<html><div style='width:" + w + "px'>"));
      int over = details.getPreferredSize().width - room;
      if (over <= 0 || w <= 120) break;
      w = Math.max(120, w - over - 4);
    }
  }
  final JLabel count = new JLabel();

  /** The battlefield preview: the whole map fitted to the pane; the mouse wheel zooms, dragging pans, ⤢ fits it again. */
  static final class FitImage extends JComponent {
    BufferedImage im; double zoom = 1, cx = 0.5, cy = 0.5;
    Point drag;
    FitImage() {
      setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.previewTip")));
      addMouseWheelListener(e -> {
        if (im == null) return;
        double[] m = toMap(e.getX(), e.getY());
        double nz = Math.max(1, Math.min(6, zoom * Math.pow(1.15, -e.getPreciseWheelRotation())));
        double s1 = scale() * nz / zoom;
        cx = m[0] - (e.getX() - getWidth() / 2.0) / (s1 * im.getWidth());
        cy = m[1] - (e.getY() - getHeight() / 2.0) / (s1 * im.getHeight());
        zoom = nz; clamp(); repaint();
      });
      java.awt.event.MouseAdapter ma = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { drag = onButtons(e.getPoint()) ? null : e.getPoint(); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (im == null || drag == null) return;
          double s = scale();
          cx -= (e.getX() - drag.x) / (s * im.getWidth()); cy -= (e.getY() - drag.y) / (s * im.getHeight());
          drag = e.getPoint(); clamp(); repaint();
        }
        @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2 && !onButtons(e.getPoint())) fit(); }
      };
      addMouseListener(ma); addMouseMotionListener(ma);
      // the preview's buttons act on press and release, even if the pointer moved a little (core Clicks, as CCA UE)
      ccue.ui.Clicks.on(this, (java.awt.event.MouseEvent e) -> {
        if (fitButton().contains(e.getPoint())) fit();
        else if (zoomButton(true).contains(e.getPoint())) step(1.4);
        else if (zoomButton(false).contains(e.getPoint())) step(1 / 1.4);
      });
    }
    void setImage(BufferedImage i) { im = i; fit(); }
    void fit() { zoom = 1; cx = 0.5; cy = 0.5; repaint(); }
    void step(double f) { zoom = Math.max(1, Math.min(6, zoom * f)); clamp(); repaint(); }
    double scale() { return Math.min((getWidth() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight()) * zoom; }
    double[] toMap(int x, int y) { double s = scale(); return new double[] { cx + (x - getWidth() / 2.0) / (s * im.getWidth()), cy + (y - getHeight() / 2.0) / (s * im.getHeight()) }; }
    void clamp() {
      if (im == null) return;
      double s = scale(), hw = getWidth() / 2.0 / (s * im.getWidth()), hh = getHeight() / 2.0 / (s * im.getHeight());
      cx = hw >= 0.5 ? 0.5 : Math.max(hw, Math.min(1 - hw, cx));
      cy = hh >= 0.5 ? 0.5 : Math.max(hh, Math.min(1 - hh, cy));
    }
    boolean onButtons(Point p) { return zoomButton(true).contains(p) || zoomButton(false).contains(p) || fitButton().contains(p); }
    Rectangle zoomButton(boolean in) { return new Rectangle(getWidth() - 34, in ? 6 : 36, 28, 26); }
    Rectangle fitButton() { return new Rectangle(getWidth() - 34, 66, 28, 26); }
    /** A new picture of the same battlefield (a switch on the map buttons): the zoom and position kept. */
    void replaceImage(BufferedImage i) { boolean same = im != null && i != null && im.getWidth() == i.getWidth() && im.getHeight() == i.getHeight(); im = i; if (same) repaint(); else fit(); }
    @Override public Dimension getMinimumSize() { return new Dimension(200, 120); }
    @Override public Dimension getPreferredSize() { return new Dimension(640, 440); }
    @Override protected void paintComponent(Graphics g0) {
      if (im == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      clamp();
      double s = scale();
      int w = (int) (im.getWidth() * s), h = (int) (im.getHeight() * s);
      int x = (int) Math.round(getWidth() / 2.0 - cx * w), y = (int) Math.round(getHeight() / 2.0 - cy * h);
      g.setClip(0, 0, getWidth(), getHeight());
      g.drawImage(im, x, y, w, h, null);
      g.setColor(new Color(0x8c7a52)); g.drawRect(x, y, w - 1, h - 1);
      String[] t = { "+", "−", "⤢" }; Rectangle[] r = { zoomButton(true), zoomButton(false), fitButton() };
      g.setFont(new Font("SansSerif", Font.BOLD, 15));
      for (int k = 0; k < 3; k++) {
        g.setColor(new Color(255, 255, 255, 215)); g.fillRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x2b2b2b)); FontMetrics fm = g.getFontMetrics();
        g.drawString(t[k], r[k].x + (r[k].width - fm.stringWidth(t[k])) / 2, r[k].y + 19);
      }
      g.dispose();
    }
  }

  final ButtonGroup sideGroup = new ButtonGroup();
  final Map<String, JRadioButton> sideButtons = new LinkedHashMap<>();
  final JButton start = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.start"), ccue.ui.BrowserLook.INK, ccue.ui.BrowserLook.CREAM);   // as Ancients
  /** Secure dice from the UE dice service (email and offline play; needs internet). */
  final JCheckBox secureDice = new JCheckBox(I18n.t("ui.browser.secureDice"), false);
  /** Offered since core v0.2.0: the module uses core's Fair Play client (ccue.vassal.DiceService), which matches the
   *  live service (hidden from 0.1.4 until then; Mark, 4 and 6 Nov 2026). */
  static final boolean SERVICE_DICE_OFFERED = true;
  /** Hidden hands (Mark, 22 Nov 2026; cc-ue-core docs/fair-play.md rule 13): with the service's dice, the service deals the
   *  Command cards, so neither computer holds the other's hand. On by default; untick for a casual game. Offered once the
   *  module can use it (the host sets this). */
  public static boolean hiddenHandsOffered;
  final JCheckBox hiddenHands = new JCheckBox(I18n.t("ui.browser.hiddenHands"), true);
  /** Solo card system: open hands (hot-seat), the CDG Solo System, or Power of Three; with First Strike? fog of war. */
  final JComboBox<String> soloSystem = new JComboBox<>(new String[] { I18n.t("ui.browser.solo.open"), I18n.t("ui.browser.solo.cdg"), I18n.t("ui.browser.solo.po3") });
  final JCheckBox fsFog = new JCheckBox(I18n.t("ui.browser.solo.fog"), false);
  /** Epic team play: players (2, 4, 6, 8) and the seat taken at the chosen army's table. */
  final JComboBox<String> players = new JComboBox<>(new String[] { "2", "4", "6", "8" });
  final JComboBox<String> seat = new JComboBox<>();
  final JCheckBox historical = new JCheckBox(I18n.t("ui.browser.historical"), false);
  /** The scenario's optional rules (its "optional:" keys), offered when it has any. */
  final JCheckBox optionalRules = new JCheckBox(I18n.t("ui.browser.optionalRules"), false);
  /** Touch move (core standard "Touch move", PlayFlow; as CCN): nothing can be taken back in this game. */
  final JCheckBox touchMove = new JCheckBox(I18n.t("ui.browser.touchMove"), false);
  /** Confirmed rolls (Game.CONFIRM_ROLLS; core docs/confirmed-rolls.md): for a game between people; on by default for a
   *  new real-time game online (until the player sets it). */
  final JCheckBox confirmRolls = new JCheckBox(I18n.t("ui.browser.confirmRolls"), false);
  boolean confirmRollsSet;
  /** Play in Manual (as CCA UE #32): not with online dice, a game where the rules must hold. */
  final JCheckBox playManual = new JCheckBox(I18n.t("ui.browser.playManual"), false);
  public static final String PLAY_MANUAL = "PLAY_MANUAL";
  /** Opponent: a person, or a computer player at one of its levels (shown only when a computer player is here: core
   *  v0.7.0 computer seat). For a two-player game in which you play one side. */
  final JComboBox<String> opponent = new JComboBox<>();
  final List<String> opponentLevels = new ArrayList<>();
  String moduleVersion = "";
  private void opponentEnable() {
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    JRadioButton rnd = sideButtons.get(RANDOM);
    boolean side = (top != null && top.isSelected()) || (bottom != null && bottom.isSelected()) || (rnd != null && rnd.isSelected());
    opponent.setEnabled(!opponentLevels.isEmpty() && side && playerCount() == 2 && HERE.equals(where()));
    whereEnable();
  }
  // ---- Where: here, or by email, which is a turn-based game kept online (as CCA 0.1.318; ServerPlay from CCN UE)
  public static final String HERE = "HERE", ONLINE = "ONLINE", EMAIL = "EMAIL";
  final ButtonGroup whereGroup = new ButtonGroup();
  final Map<String, JRadioButton> whereButtons = new LinkedHashMap<>();
  /** Here (this computer), or EMAIL (a turn-based game kept online for both players). */
  public String where() { for (Map.Entry<String, JRadioButton> e : whereButtons.entrySet()) if (e.getValue().isSelected() && e.getValue().isEnabled()) return e.getKey(); return HERE; }
  /** By email only with a side chosen against a person (games against the computer are "here" games). */
  private void whereEnable() {
    JRadioButton e = whereButtons.get(EMAIL), o = whereButtons.get(ONLINE), h = whereButtons.get(HERE); if (e == null || o == null || h == null) return;
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    JRadioButton rnd = sideButtons.get(RANDOM);
    boolean side = (top != null && top.isSelected()) || (bottom != null && bottom.isSelected()) || (rnd != null && rnd.isSelected());
    boolean person = side && playerCount() == 2 && opponent.getSelectedIndex() <= 0;
    e.setEnabled(person); o.setEnabled(person);
    if (!whereButtons.get(where()).isSelected()) h.setSelected(true);
    confirmRolls.setEnabled(playerCount() == 2 && !(opponent.isEnabled() && opponent.getSelectedIndex() > 0));   // Confirmed rolls: between people only
    if (!confirmRollsSet) confirmRolls.setSelected(ONLINE.equals(where()));   // on by default for a new real-time game online
    start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where()));
    modeSync();
  }
  private void optionalEnable() {
    boolean any = selected != null && !selected.optionals.isEmpty();
    optionalRules.setEnabled(any);
    StringBuilder t = new StringBuilder();
    if (any) for (String r : selected.specialRules) if (r.toLowerCase(java.util.Locale.ROOT).startsWith("optional")) t.append("<li>").append(BattleNotes.esc(r)).append("</li>");
    optionalRules.setToolTipText("<html><body style='width:380px'>" + I18n.t(any ? "ui.browser.optionalRulesTip" : "ui.browser.optionalRulesNone") + (t.length() > 0 ? "<ul>" + t + "</ul>" : "") + "</body></html>");
  }
  int playerCount() { return players.isEnabled() ? Integer.parseInt((String) players.getSelectedItem()) : 2; }
  private void seatsEnable() {
    boolean epic = selected != null && selected.cols >= 20;
    players.setEnabled(epic);
    String keep = seat.getSelectedItem() == null ? null : seat.getSelectedItem().toString();
    seat.removeAllItems();
    int n = playerCount();
    for (char p : Seats.positions(n).toCharArray()) seat.addItem(I18n.t("ui.seat." + p));
    if (keep != null) seat.setSelectedItem(keep);
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    historical.setEnabled(epic && n > 2);
    seat.setEnabled(epic && n > 2 && ((top != null && top.isSelected()) || (bottom != null && bottom.isSelected())));
    opponentEnable();
  }
  /** Options ticked when Start was pressed. */
  public Set<String> chosenOptions() {
    Set<String> o = new TreeSet<>();
    if (SERVICE_DICE_OFFERED && secureDice.isSelected() && secureDice.isEnabled()) o.add("SECURE_DICE");
    if (hiddenHandsOffered && !hiddenHands.isSelected()) o.add("NO_HIDDEN_HANDS");
    if (soloSystem.isEnabled()) {
      int i = soloSystem.getSelectedIndex();
      if (i == 1) o.add("SOLO:CDG"); else if (i == 2) o.add("SOLO:PO3");
      if (i > 0 && fsFog.isSelected()) o.add("FS_FOG");
    }
    if (playerCount() > 2) o.add("PLAYERS:" + playerCount());
    if (playerCount() > 2 && historical.isSelected()) o.add("HISTORICAL_COMMAND");
    if (optionalRules.isEnabled() && optionalRules.isSelected()) o.add(Game.OPTIONAL_RULES);
    if (touchMove.isSelected()) o.add(Game.TOUCH_MOVE);
    if (confirmRolls.isSelected() && (confirmRolls.isEnabled() || tourLocked.contains(confirmRolls))) o.add(Game.CONFIRM_ROLLS);
    if (playManual.isSelected() && (playManual.isEnabled() || tourLocked.contains(playManual))) o.add(PLAY_MANUAL);
    Schedule.Slot sl = slot();
    if (sl != null) {   // a tournament game: which tournament, round, game and players (core ccue.tournament)
      if (tourLocked.contains(secureDice) && secureDice.isSelected()) o.add("SECURE_DICE");
      JRadioButton top = sideButtons.get(TOP);
      o.add(tourItem.t.gameOption(sl, top != null && top.isSelected() ? Schedule.TOP : Schedule.BOTTOM));
      return o;
    }
    int oi = opponent.getSelectedIndex();
    if (opponent.isEnabled() && oi > 0 && oi <= opponentLevels.size()) {
      JRadioButton top = sideButtons.get(TOP);
      Side mine = drawnSide != null ? (TOP.equals(drawnSide) ? Side.TOP : Side.BOTTOM) : top != null && top.isSelected() ? Side.TOP : Side.BOTTOM;   // Random side: the side drawn
      String level = opponentLevels.get(oi - 1);
      o.add(ccue.seat.SeatPlayers.option(mine.other().name(), level, moduleVersion, ccue.seat.SeatPlayers.find(level)));
    }
    return o;
  }
  private void soloEnable() {
    JRadioButton solo = sideButtons.get(SOLO);
    boolean on = solo != null && solo.isSelected() && (selected == null || selected.cols < 20);   // not for Epic battles
    soloSystem.setEnabled(on); fsFog.setEnabled(on && soloSystem.getSelectedIndex() > 0);
  }
  Scenario selected;
  /** The side Random side drew as the battle started (the computer takes the other). */
  String drawnSide;
  final Map<String, BufferedImage> previews = new LinkedHashMap<String, BufferedImage>(8, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 6; }
  };

  /** onStart receives the chosen scenario's code and the side choice. */
  public ScenarioBrowser(Collection<String> scenarioTexts, String currentSide, Set<String> takenSides, String version, BiConsumer<String, String> onStart) {
    super(new BorderLayout(10, 10));
    for (String t : scenarioTexts) { try { all.add(Scenario.parse(t)); } catch (RuntimeException e) { System.err.println("CCNep UE: bad scenario: " + e); } }
    setBackground(new Color(0xf3ecd6));
    setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(12, 14, 12, 14)));

    JLabel title = new JLabel("<html><span style='font-size:18pt'><b>Commands &amp; Colors: Neptune</b></span> &nbsp; " + I18n.t("ui.browser.version", version) + "</html>");
    // the header in a dark bar, as Ancients' (core BrowserLook.Rounded)
    JPanel header = new ccue.ui.BrowserLook.Rounded(new BorderLayout(10, 0), ccue.ui.BrowserLook.INK, null, 10); header.setBorder(new EmptyBorder(8, 14, 8, 10));
    title.setForeground(ccue.ui.BrowserLook.CREAM); header.add(title, BorderLayout.CENTER);

    JPanel left = new JPanel(new BorderLayout(4, 4)); left.setOpaque(false);
    search.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.searchTip")));
    search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
    });
    JPanel sp = new JPanel(new BorderLayout(4, 0)); sp.setOpaque(false); sp.add(new JLabel(I18n.t("ui.browser.search")), BorderLayout.WEST); sp.add(search);
    JPanel gp = new JPanel(new BorderLayout(4, 0)); gp.setOpaque(false); gp.add(new JLabel(I18n.t("ui.browser.groupBy")), BorderLayout.WEST); gp.add(groupBy);
    notReadyToo.setOpaque(false); notReadyToo.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.notReadyTip")));
    groupBy.addActionListener(e -> {
      if (by() == BY_RECENT && !anyRecent()) { groupBy.setSelectedIndex(0); return; }   // greyed: nothing played yet
      rebuild();
    });
    notReadyToo.addActionListener(e -> rebuild());
    groupBy.setRenderer(new DefaultListCellRenderer() {   // Recently played greyed, with the reason, while nothing has been played
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean foc) {
        Component c = super.getListCellRendererComponent(l, v, i, sel, foc);
        if (I18n.t("ui.recent.group").equals(v) && !anyRecent()) { c.setForeground(new Color(0x9a9080)); if (c instanceof JComponent) ((JComponent) c).setToolTipText(I18n.t("ui.recent.none")); }
        return c;
      }
    });
    JPanel fp = new JPanel(new BorderLayout(4, 0)); fp.setOpaque(false); fp.add(new JLabel(I18n.t("ui.browser.fmt")), BorderLayout.WEST); fp.add(formatFilter);
    JPanel lp = new JPanel(new BorderLayout(4, 0)); lp.setOpaque(false); lp.add(new JLabel(I18n.t("ui.browser.len")), BorderLayout.WEST); lp.add(lengthFilter);
    formatFilter.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.fmtTip"))); lengthFilter.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.lenTip")));
    formatFilter.addActionListener(e -> rebuild()); lengthFilter.addActionListener(e -> rebuild());
    JPanel rp = new JPanel(new BorderLayout(4, 0)); rp.setOpaque(false); rp.add(new JLabel(I18n.t("ui.browser.rules")), BorderLayout.WEST); rp.add(ruleButton);
    ruleButton.setHorizontalAlignment(SwingConstants.LEFT); ruleButton.setFocusable(false);
    ruleButton.addActionListener(e -> {
      JPopupMenu m = ccue.ui.NestedFilterMenu.build(RuleTypes.index(all), RuleTypes::categoryLabel, RuleTypes::label, I18n.t("ui.browser.rules.any"), c -> I18n.t("ui.browser.rules.anyOf", c), ruleFilter, this::setRuleFilter);
      m.show(ruleButton, 0, ruleButton.getHeight());
    });
    setRuleFilterText();
    JPanel tops = new JPanel(new GridLayout(6, 1, 0, 3)); tops.setOpaque(false); tops.add(sp); tops.add(gp); tops.add(fp); tops.add(lp); tops.add(rp); tops.add(notReadyToo);
    left.add(tops, BorderLayout.NORTH);
    tree.setRootVisible(false); tree.setShowsRootHandles(true);
    tree.addTreeSelectionListener(e -> {
      Object o = e.getPath().getLastPathComponent();
      Object u = o instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) o).getUserObject() : null;
      if (u instanceof Item) select((Item) u);
    });
    tree.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2 && selected != null && start.isEnabled()) start.doClick(); }
    });
    // the list's rows as every UE module shows them (core BrowserLook.RowRenderer): code, name, year; not yet
    // rules-complete: grey, marked
    tree.setBackground(ccue.ui.BrowserLook.PAPER);
    tree.setCellRenderer(new ccue.ui.BrowserLook.RowRenderer(u -> u instanceof Item ? ((Item) u).row() : null));
    JScrollPane ts = new JScrollPane(tree); ts.setPreferredSize(new Dimension(345, 420));
    left.add(ts);
    count.setFont(count.getFont().deriveFont(11f));
    JPanel lb = new JPanel(new BorderLayout(4, 2)); lb.setOpaque(false); lb.add(count, BorderLayout.CENTER);
    left.add(lb, BorderLayout.SOUTH);

    // the middle column laid out by core (BrowserColumn, v0.186.0; Mark, 30 Dec 2026, "I mean CCN does this, can't you make
    // that core and use the same ?"): heading, the map and details' split, the tour's card, the tour buttons with the page
    // buttons at their right end
    JPanel right = new JPanel(new ccue.ui.BrowserColumn()); right.setOpaque(false);
    details.setVerticalAlignment(SwingConstants.TOP);
    JScrollPane ds = new JScrollPane(details, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); ds.setBorder(null); ds.getViewport().setOpaque(false); ds.setOpaque(false);
    detailsPane = ds;
    // the details wrap to the column's width, never a sideways scroll bar (a 1280 x 700 window: core BrowserFrame.CHECK_SIZES)
    ds.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
      int w = -1;
      @Override public void componentResized(java.awt.event.ComponentEvent e) { int nw = ds.getViewport().getWidth(); if (nw != w) { w = nw; fitDetails(); } }
    });
    // the map as large as the column allows (core BrowserMapFit, v0.178.0, Napoleonics' layout): the map above the split,
    // the battle's details below it
    JComponent pv = previewPane(); tourBar();
    JPanel lower = new JPanel(new BorderLayout(0, 4)); lower.setOpaque(false); lower.add(ds, BorderLayout.CENTER);
    split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, pv, lower);
    ccue.ui.BrowserMapFit.install(split, pv, () -> preview.im, () -> 0, () -> details.getFontMetrics(details.getFont()).getHeight(), () -> 3);
    right.add(split, ccue.ui.BrowserColumn.SPLIT);
    right.add(tournBar, ccue.ui.BrowserColumn.HEAD);   // the tournament bar above the preview (core TournamentBar), only on a round
    right.add(tourSteps, ccue.ui.BrowserColumn.BAR);
    right.add(tourButtons, ccue.ui.BrowserColumn.TOURS);
    online.addActionListener(e -> { String u = pageUrl(); if (u != null) try { Desktop.getDesktop().browse(new java.net.URI(u)); } catch (Exception ex) { } });
    JButton notes = new ccue.ui.BrowserLook.Flat(I18n.t("ui.panel.battleNotes"));
    notes.addActionListener(e -> { if (selected == null) return; JEditorPane ep = BattleNotes.pane(selected, null); JScrollPane s = new JScrollPane(ep); s.setPreferredSize(new Dimension(620, 640)); JOptionPane.showMessageDialog(this, s, I18n.t("ui.panel.battleNotes"), JOptionPane.PLAIN_MESSAGE); });
    // Feedback… on the scenario, its map or the browser (core Feedback, as the other games' browsers)
    JButton feedback = ccue.vassal.Feedback.button(ccue.vassal.Feedback.CATALOGUE, () -> selected == null ? null : selected.name + " (" + selected.code + ")");
    ccue.ui.LessonCoach.feedbackKey(feedback);   // Ctrl/Cmd+J (core v0.206.0)
    JPanel ob = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); ob.setOpaque(false); ob.add(notes); ob.add(online); ob.add(feedback);
    right.add(ob, ccue.ui.BrowserColumn.ENDS);

    // the set-up column on the right (core BrowserFrame, v0.256.0; Mark, 2 Jan 2027): the groups top to bottom, rows
    // wrapping to the column's width, Start at its foot
    JPanel sides = new JPanel(new ccue.ui.BrowserLook.WrapLayout(FlowLayout.LEFT, 8, 2)); sides.setOpaque(false);
    sides.add(new JLabel(I18n.t("ui.browser.playAs")));
    taken = takenSides;
    for (String sd : new String[] { TOP, BOTTOM, RANDOM, SOLO, OBSERVER }) {   // pills as Ancients' (core BrowserLook.Segment)
      JRadioButton rb = new ccue.ui.BrowserLook.Segment(sideText(sd, null), true, true, ccue.ui.BrowserLook.INK);
      sideGroup.add(rb); sideButtons.put(sd, rb); if (!SOLO.equals(sd) && !OBSERVER.equals(sd)) sides.add(rb);   // Solo and Watch are tiles (core PlayModes)
    }
    freeSides();
    JRadioButton cur = sideButtons.get(currentSide == null ? SOLO : currentSide);
    (cur != null && cur.isEnabled() ? cur : sideButtons.get(SOLO)).setSelected(true);
    JPanel opts = new JPanel(new ccue.ui.BrowserLook.WrapLayout(FlowLayout.LEFT, 8, 2)); opts.setOpaque(false);
    secureDice.setOpaque(false); secureDice.setEnabled(Fair.serviceAvailable());
    secureDice.setToolTipText("<html><body style='width:340px'>" + I18n.t(Fair.serviceAvailable() ? "ui.fairplay.onlineTip" : "ui.browser.secureDiceOff") + "</body></html>");
    if (SERVICE_DICE_OFFERED) opts.add(secureDice);
    if (SERVICE_DICE_OFFERED && hiddenHandsOffered) {
      hiddenHands.setOpaque(false); hiddenHands.setToolTipText("<html><body style='width:340px'>" + I18n.t("ui.browser.hiddenHandsTip") + "</body></html>");
      hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled());
      secureDice.addActionListener(e -> hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled()));
      opts.add(hiddenHands);
    }
    // (no solo card systems in Neptune: the Ancients ones are inherited and dormant, so not offered)
    soloSystem.setSelectedIndex(0);
    optionalRules.setOpaque(false); opts.add(optionalRules);
    touchMove.setOpaque(false); touchMove.setToolTipText("<html><body style='width:340px'>" + I18n.t("ui.browser.touchMoveTip") + "</body></html>");
    opts.add(touchMove);
    confirmRolls.setOpaque(false); confirmRolls.setToolTipText("<html><body style='width:340px'>" + I18n.t("ui.browser.confirmRollsTip") + "</body></html>");
    confirmRolls.addActionListener(e -> confirmRollsSet = true);
    opts.add(confirmRolls);
    playManual.setOpaque(false); playManual.setToolTipText("<html><body style='width:340px'>" + I18n.t("ui.browser.playManualTip") + "</body></html>");
    secureDice.addActionListener(e -> { playManual.setEnabled(!secureDice.isSelected()); if (secureDice.isSelected()) playManual.setSelected(false); });
    opts.add(playManual);
    JPanel teamRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); teamRow.setOpaque(false);
    teamRow.add(new JLabel(I18n.t("ui.browser.players")));
    players.setToolTipText("<html><body style='width:380px'>" + I18n.t("ui.browser.playersTip") + "</body></html>");
    teamRow.add(players); teamRow.add(new JLabel("   " + I18n.t("ui.browser.seat"))); teamRow.add(seat);
    historical.setOpaque(false); historical.setToolTipText("<html><body style='width:380px'>" + I18n.t("ui.browser.historicalTip") + "</body></html>");
    teamRow.add(historical);
    teamRow.add(new JLabel("<html><i>" + I18n.t("ui.browser.teamNote") + "</i></html>"));
    moduleVersion = version;
    if (ccue.seat.SeatPlayers.available()) {   // Opponent: a person, or the computer
      opponent.addItem(I18n.t("ui.browser.opponent.person"));
      for (String l : ccue.seat.SeatPlayers.levels()) { opponentLevels.add(l); opponent.addItem(I18n.t("ui.ai.level." + l)); }
      opponent.setToolTipText("<html><body style='width:380px'>" + I18n.t("ui.browser.opponentTip") + "</body></html>");
      // (no Opponent box on screen: the Against the computer and Two players tiles set it, core PlayModes)
    }
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> { soloEnable(); seatsEnable(); opponentEnable(); refreshPreview(); });
    seat.addActionListener(e -> refreshPreview());
    soloSystem.addActionListener(e -> soloEnable());
    players.addActionListener(e -> { seatsEnable(); opponentEnable(); refreshPreview(); });
    JPanel whereRow = new JPanel(new ccue.ui.BrowserLook.WrapLayout(FlowLayout.LEFT, 8, 2)); whereRow.setOpaque(false);
    whereRow.add(new JLabel(I18n.t("ui.browser.where")));
    for (String w : new String[] { HERE, ONLINE, EMAIL }) {
      JRadioButton rb = new ccue.ui.BrowserLook.Segment(I18n.t("ui.browser.where." + w), HERE.equals(w), EMAIL.equals(w), ccue.ui.BrowserLook.INK);
      rb.setToolTipText("<html><body style='width:380px'>" + I18n.t("ui.browser.where." + w + ".tip") + "</body></html>");
      whereGroup.add(rb); whereButtons.put(w, rb); whereRow.add(rb);
      rb.addActionListener(e -> opponentEnable());
    }
    whereButtons.get(HERE).setSelected(true);
    opponent.addActionListener(e -> whereEnable());
    soloEnable(); seatsEnable(); opponentEnable();
    // (no Epic battles in Neptune: no players count, seats or Historical command row)
    // one question first (core PlayModes, standards row "Scenario browser: one question first"): the four tiles, then only
    // the rows the answer needs
    java.util.Set<ccue.ui.PlayModes.Mode> shown = EnumSet.allOf(ccue.ui.PlayModes.Mode.class);
    if (opponentLevels.isEmpty()) shown.remove(ccue.ui.PlayModes.Mode.COMPUTER);   // no computer player here
    modes = new ccue.ui.PlayModes(k -> I18n.t("ui." + k), shown, this::setMode);
    // titled groups, as Ancients' (core BrowserLook.group): How do you want to play?, Players, Options
    JPanel playGroup = ccue.ui.BrowserLook.group(I18n.t("ui.browser.mode"), modes);
    playersGroup = ccue.ui.BrowserLook.group(I18n.t("ui.browser.grp.players"), sides, whereRow);
    JPanel optsGroup = ccue.ui.BrowserLook.group(I18n.t("ui.browser.grp.options"), opts);
    sidesRow = sides; this.whereRow = whereRow; optsRow = optsGroup;
    start.addActionListener(e -> {
      if (selected == null || !selected.ready()) return;
      String side = SOLO;
      for (Map.Entry<String, JRadioButton> en : sideButtons.entrySet()) if (en.getValue().isSelected()) side = en.getKey();
      if (RANDOM.equals(side)) {   // drawn now, from the sides still free
        List<String> free = new ArrayList<>(); for (String sd : new String[] { TOP, BOTTOM }) if (!takenSides.contains(sd)) free.add(sd);
        side = ccue.engine.PlayFlow.randomSide(free, OBSERVER, new java.security.SecureRandom());
        drawnSide = side;
      } else drawnSide = null;
      if (seat.isEnabled() && seat.getSelectedIndex() >= 0) side = seatChoice(side, Seats.positions(playerCount()).charAt(seat.getSelectedIndex()));
      onStart.accept(selected.code, side);
    });
    // beside Start, stacked: Join an open game…, Open a file…, New scenario… (core BrowserFrame.setUpColumn's order)
    List<JButton> alts = new ArrayList<>();
    if (onJoin != null) { JButton jg = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.joinGame")); jg.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.front.joinTip"))); jg.addActionListener(e -> onJoin.run()); alts.add(jg); }
    if (onOpen != null) { JButton of = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.openFile")); of.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.front.openTip"))); of.addActionListener(e -> onOpen.run()); alts.add(of); }
    if (onNewScenario != null) {   // New scenario… (core standards, as CCA and CCN UE): an empty battlefield or a copy of the one chosen
      JButton ns = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.newScenario")); ns.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.newScenarioTip")));
      ns.addActionListener(e -> newScenario()); alts.add(ns);
    }
    JPanel setUp = ccue.ui.BrowserFrame.setUpColumn(ccue.ui.BrowserFrame.groups(Arrays.asList(playGroup, playersGroup, optsGroup)), start, alts, null, null);
    ccue.ui.BrowserFrame.lay(this, header, left, right, setUp);
    rebuild();
    applyFirstBattle();
    modeSync();
  }
  // ---------------------------------------------------------------- How do you want to play? (core PlayModes)
  /** The set-up asks one question first and shows only what its answer needs (core v0.188.0, from Ancients; Napoleonics'
   *  way: the controls under it are the ones Neptune always had, a tile sets them, and the tile shown is always read back
   *  from them, so Start here, a tournament's side or a seat taken at the table show as the right tile). */
  ccue.ui.PlayModes modes;
  JPanel sidesRow, whereRow, optsRow, playersGroup;
  boolean modeBusy;
  /** The mode the controls say: Observer = Watch, both sides = Solo, a side against Varrobot = Against the computer. */
  ccue.ui.PlayModes.Mode readMode() {
    JRadioButton so = sideButtons.get(SOLO), ob = sideButtons.get(OBSERVER);
    if (ob != null && ob.isSelected()) return ccue.ui.PlayModes.Mode.WATCH;
    if (so != null && so.isSelected()) return ccue.ui.PlayModes.Mode.SOLO;
    if (opponent.isEnabled() && opponent.getSelectedIndex() > 0) return ccue.ui.PlayModes.Mode.COMPUTER;
    return ccue.ui.PlayModes.Mode.TWO;
  }
  boolean sideChosen() {
    for (String sd : new String[] { TOP, BOTTOM, RANDOM }) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isSelected()) return true; }
    return false;
  }
  /** A tile pressed: set the controls it stands for, then show its rows. */
  void setMode(ccue.ui.PlayModes.Mode m) {
    modeBusy = true;
    try {
      switch (m) {
        case COMPUTER: case TWO: {
          if (!sideChosen()) for (String sd : new String[] { RANDOM, TOP, BOTTOM }) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isEnabled()) { b.doClick(); break; } }
          if (m == ccue.ui.PlayModes.Mode.COMPUTER) { whereButtons.get(HERE).setSelected(true); opponentEnable(); }
          int want = m == ccue.ui.PlayModes.Mode.COMPUTER ? 1 : 0;
          if (opponent.getItemCount() > want && opponent.getSelectedIndex() != want) opponent.setSelectedIndex(want);
          break;
        }
        case SOLO: { JRadioButton b = sideButtons.get(SOLO); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); break; }
        case WATCH: { JRadioButton b = sideButtons.get(OBSERVER); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); break; }
      }
    } finally { modeBusy = false; }
    opponentEnable(); modeSync();
  }
  /** The tile read back from the controls, each offered or greyed with its reason, and only that tile's rows shown. */
  void modeSync() {
    if (modes == null || modeBusy) return;
    ccue.ui.PlayModes.Mode m = readMode();
    modes.select(m);
    JRadioButton top = sideButtons.get(TOP), bot = sideButtons.get(BOTTOM), rnd = sideButtons.get(RANDOM), so = sideButtons.get(SOLO), ob = sideButtons.get(OBSERVER);
    boolean anySide = top != null && top.isEnabled() || bot != null && bot.isEnabled() || rnd != null && rnd.isEnabled();
    String taken = I18n.t("ui.browser.taken");
    modes.offer(ccue.ui.PlayModes.Mode.COMPUTER, anySide, taken);
    modes.offer(ccue.ui.PlayModes.Mode.TWO, anySide, taken);
    modes.offer(ccue.ui.PlayModes.Mode.SOLO, so != null && so.isEnabled(), taken);
    modes.offer(ccue.ui.PlayModes.Mode.WATCH, ob != null && ob.isEnabled(), taken);
    boolean side = m == ccue.ui.PlayModes.Mode.COMPUTER || m == ccue.ui.PlayModes.Mode.TWO;
    if (sidesRow != null) sidesRow.setVisible(side);
    if (whereRow != null) whereRow.setVisible(m == ccue.ui.PlayModes.Mode.TWO);
    if (optsRow != null) optsRow.setVisible(m != ccue.ui.PlayModes.Mode.WATCH);   // an observer sets nothing here
    if (playersGroup != null) playersGroup.setVisible((sidesRow != null && sidesRow.isVisible()) || (whereRow != null && whereRow.isVisible()));
    revalidate(); repaint();
  }
  /** Start here's battle (FirstBattle): the next browser opens on this scenario, Random side, against the computer
   *  (its first level), here. */
  static String firstBattle;
  public static void presetFirstBattle(String code) { presetFirstBattle(code, false); }
  /** The first battle chosen in Start here; {@code startNow}: started at once, as set (Start here ends in the battle). */
  public static void presetFirstBattle(String code, boolean startNow) { firstBattle = code; firstBattleStart = startNow; }
  static boolean firstBattleStart;
  void applyFirstBattle() {
    String code = firstBattle; firstBattle = null;
    if (code == null) return;
    Scenario pick = null; for (Scenario sc : all) if (code.equals(sc.code)) pick = sc;
    if (pick == null) return;
    search.setText(""); selected = pick; rebuild();
    JRadioButton r = sideButtons.get(RANDOM); if (r != null && r.isEnabled()) r.setSelected(true);
    whereButtons.get(HERE).setSelected(true);
    soloEnable(); opponentEnable();
    if (opponent.isEnabled() && opponent.getItemCount() > 1) opponent.setSelectedIndex(1);
    refreshPreview();
    if (firstBattleStart) { firstBattleStart = false; int[] tries = { 0 };   // once the chooser is on screen: Start (side at random, against the computer)
      javax.swing.Timer t = new javax.swing.Timer(100, null);
      t.addActionListener(e -> { if (isShowing()) { t.stop(); if (start.isEnabled()) start.doClick(); } else if (++tries[0] > 50) t.stop(); });
      t.start(); }
  }

  BufferedImage previewImage(Scenario s) {
    // turned so the army being chosen is at the bottom; team play: the chosen seat's sections lit
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    Side side = top != null && top.isSelected() ? Side.TOP : bottom != null && bottom.isSelected() ? Side.BOTTOM : null;
    String secs = null;
    if (side != null && s.cols >= 20 && playerCount() > 2 && seat.getSelectedIndex() >= 0) {
      int n = playerCount(); char pos = Seats.positions(n).charAt(Math.min(seat.getSelectedIndex(), Seats.positions(n).length() - 1));
      secs = Seats.held(n, pos).replace("O", "");
    }
    final Side fs = side; final String fsecs = secs;
    final boolean sheet = sheetView, tilt = previewTilt && !sheet, flip = (fs == Side.TOP) ^ swapView, bare = terrainOnly;
    return previews.computeIfAbsent(s.code + "|" + s.name + "|" + side + "|" + secs + "|" + tilt + "|" + flip + "|" + bare + "|" + sheet,
        k -> sheet ? SetupSheet.render(new Game(Scenario.parse(bare ? terrainOnlySource(s.source) : s.source)), 1600, flip)
                   : BoardCanvas.preview(new Game(Scenario.parse(bare ? terrainOnlySource(s.source) : s.source)), 1600, flip, fs, fsecs, tilt));
  }
  /** The scenario with its ships and Leaders taken off (the map buttons' Terrain only). */
  static String terrainOnlySource(String src) {
    StringBuilder b = new StringBuilder();
    for (String l : src.split("\n", -1)) { String t = l.trim(); if (t.startsWith("unit:") || t.startsWith("leader:")) continue; b.append(l).append('\n'); }
    return b.toString();
  }
  void refreshPreview() { buttonsRepaint(); if (selected != null) { if (tourStep >= 0) tour(tourStep); else showImage(previewImage(selected), false); } }
  /** The preview tilted, as from the player's chair with the ships standing up (as CCA UE's browser): the battlefield's
   *  own setting to begin with; the preview's 3D button switches it. The tours stay flat. */
  boolean previewTilt = ViewOptions.on(ViewOptions.Opt.TILT);
  void toggleTilt() { if (tourStep >= 0) return; previewTilt = !previewTilt; refreshPreview(); }

  // ---------------------------------------------------------------- the special-rules filter and New scenario
  /** The special-rules filter: "" any, "cat:CATEGORY" any rule of a category, else a rule type ({@link RuleTypes}). */
  String ruleFilter = "";
  final JButton ruleButton = new ccue.ui.BrowserLook.Flat("");
  void setRuleFilter(String f) { ruleFilter = f == null ? "" : f; setRuleFilterText(); rebuild(); }
  void setRuleFilterText() {
    String t = RuleTypes.filterText(ruleFilter);
    ruleButton.setText((t.length() > 34 ? t.substring(0, 33) + "\u2026" : t) + "  \u25be");
    ruleButton.setToolTipText(ccue.ui.Tip.wrap(t + " \u2014 " + I18n.t("ui.browser.rulesTip")));
    ruleButton.setFont(ruleButton.getFont().deriveFont(ruleFilter.isEmpty() ? Font.PLAIN : Font.BOLD));
  }
  /** New scenario (the module sets it; null: no button): opens the editor on a scenario's text (null: blank). */
  public static java.util.function.Consumer<String> onNewScenario;
  /** The browser's foot beside Start: Join an open game… and Open a file… (set by the module; null in tests). */
  public static Runnable onJoin, onOpen;
  void newScenario() {
    if (onNewScenario == null) return;
    if (selected == null) { onNewScenario.accept(null); return; }
    Object[] opts = { I18n.t("ui.browser.newBlank"), I18n.t("ui.browser.newCopy", name(selected)) };
    int k = JOptionPane.showOptionDialog(this, I18n.t("ui.browser.newFrom"), I18n.t("ui.browser.newScenario"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[1]);
    if (k < 0) return;
    onNewScenario.accept(k == 0 ? null : selected.source);
  }

  // ---------------------------------------------------------------- the map buttons (core MapButtons, v0.157.0, as CCN UE)
  /** The other side's fleet at the bottom (for this session's browser only). */
  static boolean swapView;
  /** The map without its ships and Leaders. */
  static boolean terrainOnly;
  /** The map drawn as a printed set-up sheet (core SheetMap, v0.160.0) in place of the Vassal battlefield. */
  static boolean sheetView;
  void setSheetView(boolean v) { sheetView = v; refreshPreview(); }
  /** The Game pieces list shown in place of the map. */
  static boolean listOn;
  final ScenarioPieces pieces = new ScenarioPieces();
  final JPanel previewCards = new JPanel(new CardLayout());
  final ccue.ui.MapButtons mapButtons = mapButtons(false);
  /** The list's own zoom buttons (+, −, fit), where the map's are when the list shows. */
  final JComponent listZoom = new JComponent() {
    { setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mousePressed(java.awt.event.MouseEvent e) {
        if (!SwingUtilities.isLeftMouseButton(e)) return;
        int i = e.getY() / 30; if (i == 0 && pieces.canZoomIn()) pieces.zoomBy(1.2); else if (i == 1 && pieces.canZoomOut()) pieces.zoomBy(1 / 1.2); else if (i == 2 && pieces.canFit()) pieces.fitZoom(); } }); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      String[] t = { "+", "\u2212", "\u2922" }; g.setFont(new Font("SansSerif", Font.BOLD, 15));
      boolean[] on = { pieces.canZoomIn(), pieces.canZoomOut(), pieces.canFit() };   // a button that would do nothing is greyed
      for (int k = 0; k < 3; k++) {
        int y = k * 30; g.setColor(new Color(0xfbf8f0)); g.fillRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(on[k] ? new Color(0x2b2b2b) : new Color(0xbdb39c)); FontMetrics fm = g.getFontMetrics(); g.drawString(t[k], (28 - fm.stringWidth(t[k])) / 2, y + 19);
      }
      g.dispose();
    }
  };
  /** The preview pane: the map or the Game pieces list, with the map buttons at the right under the zoom buttons. */
  JSplitPane split;
  JComponent previewPane() {
    JScrollPane ps = new JScrollPane(pieces);
    ps.setBorder(new javax.swing.border.CompoundBorder(new javax.swing.border.EmptyBorder(0, 0, 0, ccue.ui.MapButtons.W + 10), new javax.swing.border.LineBorder(new Color(0x8c7a52), 1)));
    ps.getVerticalScrollBar().setUnitIncrement(20); ps.setOpaque(false); ps.getViewport().setOpaque(true); ps.getViewport().setBackground(ccue.ui.PiecesList.PAPER);
    pieces.onChange = listZoom::repaint; ps.getViewport().addChangeListener(ev -> listZoom.repaint());
    previewCards.setOpaque(false); previewCards.add(preview, "map"); previewCards.add(ps, "pieces");
    JPanel pane = new JPanel(null) {
      @Override public void doLayout() {
        previewCards.setBounds(0, 0, getWidth(), getHeight());
        mapButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W + 1, mapButtons.height());
        listZoom.setBounds(getWidth() - 34, 6, 29, 87);
      }
      @Override public boolean isOptimizedDrawingEnabled() { return false; }
      @Override public Dimension getPreferredSize() { return preview.getPreferredSize(); }
      @Override public Dimension getMinimumSize() { return preview.getMinimumSize(); }
    };
    pane.setOpaque(false); pane.add(mapButtons); pane.add(listZoom); pane.add(previewCards);
    listZoom.setVisible(listOn);
    ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map");
    return pane;
  }
  /** A new picture for the map (and its copy in the battlefield's own window); fit: a new battle, else zoom kept. */
  void showImage(BufferedImage im, boolean fit) {
    if (fit) preview.setImage(im); else preview.replaceImage(im);
    if (bigPreview != null) { if (fit) bigPreview.setImage(im); else bigPreview.replaceImage(im); }
  }
  void setList(boolean on) {
    listOn = on;
    ((CardLayout) previewCards.getLayout()).show(previewCards, on ? "pieces" : "map");
    listZoom.setVisible(on);
    if (on && selected != null) pieces.show(new Game(Scenario.parse(selected.source)));
    buttonsRepaint();
  }
  void swap() { swapView = !swapView; refreshPreview(); }
  void setTerrainOnly(boolean t) { terrainOnly = t; refreshPreview(); }
  /** The battle being chosen in the battlefield's own window (as CCN UE): shown there while the chooser stays here. */
  FitImage bigPreview;
  ccue.ui.MapButtons winButtons;
  JPanel bigPane;
  void toggleBattlefield() {
    if (BattlefieldWindow.isOpen()) { BattlefieldWindow.close(true); buttonsRepaint(); return; }
    BattlefieldWindow.setWanted(true);
    if (bigPreview == null) {
      bigPreview = new FitImage(); winButtons = mapButtons(true);
      bigPane = new JPanel(null) {
        @Override public void doLayout() { bigPreview.setBounds(0, 0, getWidth(), getHeight()); winButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W + 1, winButtons.height()); }
        @Override public boolean isOptimizedDrawingEnabled() { return false; }
      };
      bigPane.add(winButtons); bigPane.add(bigPreview);
    }
    bigPreview.setImage(preview.im);
    BattlefieldWindow.show(SwingUtilities.getWindowAncestor(this), bigPane, selected == null ? "" : I18n.t("ui.battleWin.title", name(selected)), this::buttonsRepaint);
    buttonsRepaint();
  }
  @Override public void removeNotify() { if (bigPane != null && BattlefieldWindow.holds(bigPane)) BattlefieldWindow.close(false); super.removeNotify(); }
  void buttonsRepaint() { mapButtons.repaint(); if (winButtons != null) winButtons.repaint(); }
  /**
   * The map's switches (as CCN UE, core MapButtons): the side swap under the zoom buttons, tilted or flat, Terrain only,
   * the Game pieces list and saving it, and the battlefield in its own window. The detached window's set has no list
   * and no saving. Neptune has no printed set-up sheet, so no view button. The tours keep the map flat and whole.
   */
  ccue.ui.MapButtons mapButtons(boolean detached) {
    ccue.ui.MapButtons.Kind[] shown = detached
        ? new ccue.ui.MapButtons.Kind[] { MB.SWAP, MB.VIEW, MB.TILT, MB.TERRAIN_ONLY, MB.WINDOW }
        : new ccue.ui.MapButtons.Kind[] { MB.SWAP, MB.VIEW, MB.TILT, MB.TERRAIN_ONLY, MB.LIST, MB.SAVE_LIST, MB.WINDOW };
    return new ccue.ui.MapButtons(new ccue.ui.MapButtons.Host() {
      boolean listShown() { return listOn && !detached; }
      boolean touring() { return tourStep >= 0; }
      @Override public void press(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case SWAP: if (!listShown()) swap(); break;
          case VIEW: if (!listShown() && !touring()) setSheetView(!sheetView); break;
          case TILT: if (!listShown() && !touring() && !sheetView && !(ViewOptions.heavyOff(ViewOptions.Opt.TILT) || BoardCanvas.gmtSizes())) toggleTilt(); break;
          case TERRAIN_ONLY: if (!listShown() && !touring()) setTerrainOnly(!terrainOnly); break;
          case LIST: if (!touring()) setList(!listOn); break;
          case SAVE_LIST: if (listOn && selected != null) ScenarioPieces.save(ScenarioBrowser.this, pieces); break;
          case WINDOW: toggleBattlefield(); break;
          default:
        }
      }
      @Override public boolean enabled(ccue.ui.MapButtons.Kind k) {   // greyed where a press would do nothing
        boolean l = listShown();
        switch (k) {
          case SWAP: return !l;
          case VIEW: return !l && !touring();
          case TILT: return !l && !touring() && !sheetView && !(ViewOptions.heavyOff(ViewOptions.Opt.TILT) || BoardCanvas.gmtSizes());
          case TERRAIN_ONLY: return !l && !touring();
          case LIST: return !touring();
          case SAVE_LIST: return listOn && selected != null;
          default: return true;
        }
      }
      @Override public boolean on(ccue.ui.MapButtons.Kind k) {
        return k == MB.LIST && listShown() || k == MB.TILT && previewTilt && !sheetView && !touring() && !listShown() && !(ViewOptions.heavyOff(ViewOptions.Opt.TILT) || BoardCanvas.gmtSizes());
      }
      @Override public String tip(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case SWAP: return I18n.t("ui.browser.btn.swap");
          case VIEW: return I18n.t(sheetView ? "ui.browser.btn.toVassal" : "ui.browser.btn.toGmt");
          case TERRAIN_ONLY: return I18n.t(terrainOnly ? "ui.browser.btn.showPieces" : "ui.browser.btn.terrainOnly");
          case LIST: return I18n.t(listOn ? "ui.browser.btn.listOff" : "ui.browser.btn.listOn");
          case SAVE_LIST: return I18n.t(listOn ? "ui.browser.btn.savePieces" : "ui.browser.btn.savePiecesOff");
          case WINDOW: return I18n.t(BattlefieldWindow.isOpen() ? "ui.battleWin.backTip" : "ui.battleWin.openTip");
          case TILT: return I18n.t(touring() || listShown() || sheetView || (ViewOptions.heavyOff(ViewOptions.Opt.TILT) || BoardCanvas.gmtSizes()) ? "ui.browser.btn.tiltOff" : previewTilt ? "ui.browser.btn.flat" : "ui.browser.btn.tilt");
          default: return null;
        }
      }
      @Override public boolean terrainOnly() { return terrainOnly; }
      @Override public boolean sheetShown() { return sheetView; }
      @Override public boolean tilted() { return previewTilt; }
      @Override public boolean windowOpen() { return BattlefieldWindow.isOpen(); }
    }, shown);
  }
  /** (short for the map buttons' kinds) */
  interface MB { ccue.ui.MapButtons.Kind VIEW = ccue.ui.MapButtons.Kind.VIEW, SWAP = ccue.ui.MapButtons.Kind.SWAP, TILT = ccue.ui.MapButtons.Kind.TILT, TERRAIN_ONLY = ccue.ui.MapButtons.Kind.TERRAIN_ONLY,
    LIST = ccue.ui.MapButtons.Kind.LIST, SAVE_LIST = ccue.ui.MapButtons.Kind.SAVE_LIST, WINDOW = ccue.ui.MapButtons.Kind.WINDOW; }

  // ---------------------------------------------------------------- the tours (as CCA UE: Tutorial, Objectives, Ships, Leaders, Terrain)
  final JButton tutorialTour = new ccue.ui.BrowserLook.Flat(I18n.t("ui.tour.modeTutorial")), objectivesTour = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.tours.objectives")),
      unitsTour = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.tours.units")), leadersTour = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.tours.leaders")),
      terrainTour = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.tours.terrain")),
      tourBack = new ccue.ui.BrowserLook.Flat("\u2190"), tourNext = new ccue.ui.BrowserLook.Flat("\u2192"), tourEnd = new ccue.ui.BrowserLook.Flat(I18n.t("ui.browser.tours.end"));
  final JLabel tourText = new JLabel();
  final JPanel tourButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)), tourSteps = new JPanel(new BorderLayout(8, 0));
  int tourMode = Tour.OBJECTIVES, tourStep = -1; Game tourGame;
  /** Back, Next and End tour in fixed places (core FixedButtons, standard "Fixed buttons"): Back greyed on the first page,
   *  nothing moves between presses. */
  final ccue.ui.FixedButtons tourNav = new ccue.ui.FixedButtons();
  void tourNavStep() {
    tourNav.begin("browserTour", false).place("back", "\u2190").place("next", "\u2192").place("end", I18n.t("ui.browser.tours.end"));
    tourNav.put("back", tourBack).put("next", tourNext).put("end", tourEnd).done();
  }
  /** Core's step-through check over every browser tour of the selected scenario: each page forward and back again; the
   *  places that moved (empty: none). */
  public List<String> tourMoved() {
    List<String> out = new ArrayList<>();
    if (selected == null) { out.add("no scenario"); return out; }
    for (int mode : new int[] { Tour.TUTORIAL, Tour.OBJECTIVES, Tour.UNITS, Tour.LEADERS, Tour.TERRAIN }) {
      startTour(mode);
      int n = tourGame == null ? 0 : Tour.steps(tourGame, mode).size();
      List<Runnable> steps = new ArrayList<>();
      for (int i = 0; i < n; i++) { final int k = i; steps.add(() -> tour(k)); }
      for (int i = n - 2; i >= 0; i--) { final int k = i; steps.add(() -> tour(k)); }
      for (String m : ccue.ui.FixedButtons.moved(tourNav, Math.max(tourNav.getPreferredSize().width, tourNav.getWidth()), steps)) out.add(tourName() + ": " + m);
      tour(-1);
    }
    return out;
  }
  JComponent tourBar() {
    JPanel bar = new JPanel(new BorderLayout()); bar.setOpaque(false);
    tourButtons.setOpaque(false); tourSteps.setOpaque(false);
    JLabel lead = new JLabel(I18n.t("ui.browser.tours")); tourButtons.add(lead);
    for (JButton b : new JButton[] { tutorialTour, objectivesTour, unitsTour, leadersTour, terrainTour }) tourButtons.add(b);
    tutorialTour.addActionListener(e -> startTour(Tour.TUTORIAL)); objectivesTour.addActionListener(e -> startTour(Tour.OBJECTIVES));
    unitsTour.addActionListener(e -> startTour(Tour.UNITS)); leadersTour.addActionListener(e -> startTour(Tour.LEADERS)); terrainTour.addActionListener(e -> startTour(Tour.TERRAIN));
    tutorialTour.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tour.modeTutorialTip"))); objectivesTour.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.tours.objectivesTip")));
    unitsTour.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.tours.unitsTip"))); leadersTour.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.tours.leadersTip"))); terrainTour.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.browser.tours.terrainTip")));
    tourBack.addActionListener(e -> tour(tourStep - 1)); tourNext.addActionListener(e -> tour(tourStep + 1)); tourEnd.addActionListener(e -> tour(-1));
    tourText.setVerticalAlignment(SwingConstants.TOP); tourText.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tour.keysTip")));
    tourSteps.add(tourText, BorderLayout.CENTER); tourSteps.add(tourNav, BorderLayout.EAST); tourSteps.setVisible(false);
    // tourButtons and tourSteps go straight into the middle column (core BrowserColumn TOURS and BAR)
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::tourKey);
    return bar;
  }
  String tourName() {
    switch (tourMode) {
      case Tour.TUTORIAL: return I18n.t("ui.tour.modeTutorial");
      case Tour.UNITS: return I18n.t("ui.browser.tours.units");
      case Tour.LEADERS: return I18n.t("ui.browser.tours.leaders");
      case Tour.TERRAIN: return I18n.t("ui.browser.tours.terrain");
      default: return I18n.t("ui.browser.tours.objectives");
    }
  }
  void startTour(int mode) {
    if (selected == null) return;
    tourMode = mode; tourGame = new Game(Scenario.parse(selected.source)); tour(0);
  }
  /** Shows step i of the tour (lit hexes and the step's card on the preview), or ends it (i out of range). */
  void tour(int i) {
    List<String[]> steps = tourGame == null ? Collections.<String[]>emptyList() : Tour.steps(tourGame, tourMode);
    tourStep = selected == null || i < 0 || i >= steps.size() ? -1 : i;
    boolean on = tourStep >= 0;
    tourButtons.setVisible(!on); tourSteps.setVisible(on);
    if (!on) { tourGame = null; if (selected != null) showImage(previewImage(selected), true); buttonsRepaint(); revalidate(); repaint(); return; }
    String[] st = steps.get(tourStep);
    if (listOn) setList(false);
    JRadioButton top = sideButtons.get(TOP); boolean flip = (top != null && top.isSelected()) ^ swapView;
    buttonsRepaint();
    showImage(BoardCanvas.previewLit(tourGame, 1600, flip, Tour.hexes(tourGame, st[0]), st[0], !Tour.litStep(st), Tour.card(tourGame, st)), true);
    int w = Math.max(300, preview.getWidth() - 200);
    tourText.setText("<html><div style='width:" + w + "px'>" + I18n.t("ui.browser.tours.step", tourName(), tourStep + 1, steps.size(), st[1]) + "</div></html>");
    tourBack.setEnabled(tourStep > 0);
    tourNavStep();
    revalidate(); repaint();
  }
  /** → or Page Down next, ← or Page Up back, Esc ends the tour (while it runs and the browser shows). */
  boolean tourKey(java.awt.event.KeyEvent e) {
    if (tourStep < 0 || e.getID() != java.awt.event.KeyEvent.KEY_PRESSED || !isShowing()) return false;
    switch (e.getKeyCode()) {
      case java.awt.event.KeyEvent.VK_RIGHT: case java.awt.event.KeyEvent.VK_PAGE_DOWN: tour(tourStep + 1); return true;
      case java.awt.event.KeyEvent.VK_LEFT: case java.awt.event.KeyEvent.VK_PAGE_UP: if (tourStep > 0) tour(tourStep - 1); return true;
      case java.awt.event.KeyEvent.VK_ESCAPE: tour(-1); return true;
      default: return false;
    }
  }

  static final class Item {
    final Scenario s; final String round; final Schedule t; final Schedule.Round r;
    /** Under Recently played: when it was last started ("today"…), shown at the row's end in place of the year. */
    String when;
    Item(Scenario s) { this(s, null, null, null); }
    /** A scenario listed under a tournament, with its round ("Round 1", "Final"…). */
    Item(Scenario s, String round, Schedule t, Schedule.Round r) { this.s = s; this.round = round; this.t = t; this.r = r; }
    String shown() { return round == null ? name(s) : round + " · " + name(s); }
    @Override public String toString() { return (s.code.isEmpty() ? "" : s.code + " – ") + shown() + (s.date.isEmpty() ? "" : " (" + date(s) + ")") + (s.ready() ? "" : "  ⚠"); }
    /** The list's row (core BrowserLook.RowRenderer, as every UE module): code, name, year. */
    ccue.ui.BrowserLook.Row row() {
      return new ccue.ui.BrowserLook.Row() {
        public String code() { return s.code.length() > 6 ? "" : s.code; }
        public String name() { return shown(); }
        public String year() { if (when != null) return when; int y = Scenarios.year(s); return y == 0 ? "" : y < 0 ? Scenarios.yearText(y) : String.valueOf(y); }
        public boolean community() { return false; }   // Neptune has no community battles
        public boolean ready() { return s.ready(); }
      };
    }
  }
  // ---------------------------------------------------------------- tournaments (core ccue.tournament, TournamentBar; as Medieval)
  /** Who this player is in the selected tournament, the step they need, and which of a match's games. */
  final ccue.ui.TournamentBar tournBar = new ccue.ui.TournamentBar(Tournaments.P, new ccue.ui.TournamentBar.Host() {
    public void changed() { if (tourItem != null) select(tourItem); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  });
  /** Group by's tournament choice (the 4th, present only while there are schedules). */
  static final int BY_TOURNAMENT = ccue.ui.ScenarioGroups.BY_TOURNAMENT;
  /** The tournament round selected in the list, or null. */
  Item tourItem;
  /** Schedule key for hidden hands (the game option is NO_HIDDEN_HANDS when they are off). */
  public static final String HIDDEN_HANDS = "HIDDEN_HANDS";
  final Set<JCheckBox> tourLocked = new HashSet<>();
  boolean tourShownLast;
  /** The sides already taken in this game (greyed). */
  Set<String> taken = Collections.emptySet();
  /** Each side free unless taken (and Random while one of the two is free); a tournament round narrows this (applyLock). */
  void freeSides() {
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) {
      String sd = e.getKey(); JRadioButton rb = e.getValue();
      rb.setEnabled(!taken.contains(sd)); rb.setToolTipText(taken.contains(sd) ? ccue.ui.Tip.wrap(I18n.t("ui.browser.taken")) : null);
      if (RANDOM.equals(sd)) { boolean free = !taken.contains(TOP) || !taken.contains(BOTTOM); rb.setEnabled(free); rb.setToolTipText(ccue.ui.Tip.wrap(I18n.t(free ? "ui.browser.side.randomTip" : "ui.browser.taken"))); }
    }
  }
  /** A row of the list: a scenario, or a tournament round with its This round panel and the tournament's settings. */
  void select(Item it) { tourItem = it.t == null ? null : it; select(it.s); }
  /** The scenario page button's address: a tournament round's own page, else the battle's page (core Round.page). */
  String pageUrl() {
    if (tourItem != null && tourItem.r.page != null) return tourItem.r.page;
    return selected == null ? null : BattleNotes.scenarioUrl(selected);
  }
  /** The game this player plays in the selected tournament round, or null. */
  Schedule.Slot slot() { return tourItem == null ? null : tournBar.slot(); }
  /** What the selected round presets for this player's game (core Schedule.locks), or null outside a tournament game. */
  Schedule.Locks locks() { return tourItem == null ? null : tournBar.locks(); }
  Boolean preset(String key) { Schedule.Locks l = locks(); return l == null ? null : l.value(key); }
  /** The settings a schedule may preset, as this browser's tick boxes. */
  Map<String, JCheckBox> presettable() {
    Map<String, JCheckBox> m = new LinkedHashMap<>();
    m.put(Schedule.SECURE_DICE, secureDice); m.put(Game.TOUCH_MOVE, touchMove); m.put(Game.CONFIRM_ROLLS, confirmRolls); m.put(PLAY_MANUAL, playManual); m.put(Game.OPTIONAL_RULES, optionalRules);
    if (hiddenHandsOffered) m.put(HIDDEN_HANDS, hiddenHands);
    return m;
  }
  /** The tournament's settings: exactly what the round presets is locked (padlock hover), the rest stays the player's;
   *  the side is the one the player's game gives them. */
  void applyLock() {
    Schedule.Slot sl = slot();
    for (JCheckBox b : tourLocked) { b.setEnabled(true); b.setToolTipText(null); }
    tourLocked.clear();
    if (sl == null) return;
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) {
      String k = e.getKey(); JRadioButton rb = e.getValue();
      boolean ok = sl.side == null ? TOP.equals(k) || BOTTOM.equals(k) : k.equals(Schedule.TOP.equals(sl.side) ? TOP : BOTTOM);
      rb.setEnabled(ok);
      rb.setToolTipText(ok ? null : I18n.t("ui.tourn.lockedSide"));
    }
    String want = sl.side == null ? null : Schedule.TOP.equals(sl.side) ? TOP : BOTTOM;
    JRadioButton w = want == null ? null : sideButtons.get(want);
    if (w != null) w.setSelected(true);
    else if (!sideButtons.get(TOP).isSelected() && !sideButtons.get(BOTTOM).isSelected()) sideButtons.get(TOP).setSelected(true);
    if (opponent.getItemCount() > 0) { opponent.setSelectedIndex(0); opponent.setEnabled(false); }
    for (Map.Entry<String, JCheckBox> e : presettable().entrySet()) {
      Boolean v = preset(e.getKey());
      if (v == null) continue;
      JCheckBox b = e.getValue();
      b.setSelected(v); b.setEnabled(false); b.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tourn.lockedSetting"))); tourLocked.add(b);
    }
    if (Boolean.TRUE.equals(preset(Schedule.SECURE_DICE)) && !Fair.serviceAvailable()) { start.setEnabled(false); start.setToolTipText(I18n.t("ui.tourn.needsDice")); }
    start.setToolTipText(ccue.ui.Tip.wrap((start.getToolTipText() == null ? "" : start.getToolTipText() + " ") + "\uD83D\uDD12 " + I18n.t(locks().all() ? "ui.tourn.lockedAll" : "ui.tourn.locked", tourItem.t.id, tourItem.round)));
  }

  void rebuild() {
    String q = search.getText().trim().toLowerCase(Locale.ROOT);
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios"));
    Map<String, DefaultMutableTreeNode> groups = new LinkedHashMap<>();
    DefaultMutableTreeNode first = null, keep = null;
    List<Scenario> sorted = new ArrayList<>(all);
    int by = by();
    sorted.sort(Comparator.comparing((Scenario s) -> groupKey(s, by)).thenComparing(s -> by == 2 ? String.format("%06d", Scenarios.year(s) + 10000) : s.code));
    int shown = 0, ready = 0;
    for (Scenario s : all) if (s.ready()) ready++;
    // 🏆 Tournament (core v0.161.0/v0.164.0): each tournament a heading with its twisty, its rounds' battles in round
    // order; a battle may come up in several tournaments and rounds. Nothing chosen yet: open at the player's round.
    DefaultMutableTreeNode opening = null;
    if (by == BY_TOURNAMENT) for (Schedule t : Tournaments.schedules()) {
      DefaultMutableTreeNode tn = null;
      Schedule.Round cr = tournBar.currentRound(t); String cur = cr == null ? null : cr.id;
      for (Schedule.Round r : t.rounds) {
        Scenario s = null; for (Scenario x : all) if (x.code.equals(r.scenario)) s = x;
        if (s == null || (!s.ready() && !notReadyToo.isSelected())) continue;
        String round = Tournaments.roundLabel(r.id);
        String hay = (round + " " + s.code + " " + s.name + " " + name(s) + " " + t.name + " " + t.id).toLowerCase(Locale.ROOT);
        if (!q.isEmpty() && !hay.contains(q)) continue;
        if (tn == null) { tn = new DefaultMutableTreeNode(tournBar.heading(t)); root.add(tn); }
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s, round, t, r));
        tn.add(leaf); shown++;
        if (first == null) first = leaf;
        if (tourItem != null && keep == null && tourItem.t.id.equals(t.id) && tourItem.r.id.equals(r.id)) keep = leaf;
        if (tourItem == null && opening == null && r.id.equals(cur)) opening = leaf;
      }
    }
    // Recently played (core RecentlyPlayed, v0.262.0): the last scenarios started, newest first, under one heading, the
    // other filters narrowing them; each row says when
    if (by == BY_RECENT && recent != null) {
      DefaultMutableTreeNode rn = null; long now = System.currentTimeMillis();
      for (String code : recent.shown(c -> { Scenario x = scenario(c); return x != null && passes(x, q); })) {
        Scenario x = scenario(code);
        if (rn == null) { rn = new DefaultMutableTreeNode(I18n.t("ui.recent.group")); root.add(rn); }
        Item it = new Item(x); it.when = ccue.ui.RecentlyPlayed.when(recent.lastPlayed(code), now, new Locale(I18n.language()), java.time.ZoneId.systemDefault(), I18n::t);
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(it);
        rn.add(leaf); shown++;
        if (first == null) first = leaf;
        if (selected != null && tourItem == null && x.source.equals(selected.source)) keep = leaf;
      }
    }
    for (Scenario s : sorted) {
      if (by == BY_TOURNAMENT || by == BY_RECENT) break;
      if (!passes(s, q)) continue;
      DefaultMutableTreeNode g = groups.computeIfAbsent(groupKey(s, by), k -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(groupLabel(k, by)); root.add(n); return n; });
      DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s));
      g.add(leaf); shown++;
      if (first == null) first = leaf;
      if (selected != null && tourItem == null && s.source.equals(selected.source)) keep = leaf;
    }
    count.setText(I18n.t("ui.browser.count", shown, ready, all.size()));
    tree.setModel(new DefaultTreeModel(root));
    for (int i = 0; i < tree.getRowCount(); i++) if (by == 0 || i < 400) tree.expandRow(i);
    if (by == BY_TOURNAMENT && keep == null && opening != null)   // the player's round: its tournament open, the others closed
      for (int i = tree.getRowCount() - 1; i >= 0; i--) { TreePath tp = tree.getPathForRow(i); if (tp.getPathCount() == 2 && !tp.isDescendant(new TreePath(opening.getPath()).getParentPath())) tree.collapseRow(i); }
    DefaultMutableTreeNode pick = keep != null ? keep : opening != null ? opening : first;
    if (pick != null) { tree.setSelectionPath(new TreePath(pick.getPath())); if (pick == first) tree.scrollRowToVisible(0); else tree.scrollPathToVisible(new TreePath(pick.getPath())); }
    else { selected = null; showImage(null, true); details.setText("<html>" + I18n.t("ui.browser.noMatch") + "</html>"); start.setEnabled(false); }
  }

  /** Whether a scenario passes the browser's filters other than the grouping (search, rules-complete, format, length,
   *  special rules). */
  boolean passes(Scenario s, String q) {
    if (!s.ready() && !notReadyToo.isSelected()) return false;
    if (formatFilter.getSelectedIndex() > 0 && format(s) != formatFilter.getSelectedIndex()) return false;
    if (lengthFilter.getSelectedIndex() > 0 && length(s) != lengthFilter.getSelectedIndex()) return false;
    if (!RuleTypes.matches(s, ruleFilter)) return false;
    String hay = (s.code + " " + s.name + " " + name(s) + " " + s.date + " " + s.commander.values() + " " + s.collection + " " + s.sideName.values() + " " + String.join(" ", s.specialRules)).toLowerCase(Locale.ROOT);
    return q.isEmpty() || hay.contains(q);
  }
  /** The scenario with this code, or null. */
  Scenario scenario(String code) { for (Scenario x : all) if (x.code.equals(code)) return x; return null; }
  /** The codes the list shows, top to bottom (for checks). */
  List<String> shownCodes() {
    List<String> out = new ArrayList<>();
    javax.swing.tree.TreeModel m = tree.getModel(); Object r = m.getRoot();
    for (int i = 0; i < m.getChildCount(r); i++) { Object g = m.getChild(r, i); for (int j = 0; j < m.getChildCount(g); j++) { Object u = ((DefaultMutableTreeNode) m.getChild(g, j)).getUserObject(); if (u instanceof Item) out.add(((Item) u).s.code); } }
    return out;
  }
  /** Sort/group key for a scenario under the chosen grouping. */
  static String groupKey(Scenario s, int by) {
    switch (by) {
      case 1: { List<String> a = new ArrayList<>(); for (Side sd : Side.values()) a.add(army(s, sd)); Collections.sort(a); return String.join(I18n.t("ui.browser.versus"), a); }
      case 2: { int y = Scenarios.year(s); return y == 0 ? "~" : String.format("%06d", (y + 10000) / 100 * 100) ; }
      default: return collectionOrder(s.collection) + s.collection;
    }
  }
  /** GMT boxes first (base game, expansions in order, magazines), then the community collections by designer. */
  static String collectionOrder(String c) {
    if (c.startsWith("Base")) return "0";
    if (c.startsWith("Expansion")) return "1";
    if (c.startsWith("Community")) return "3";
    if (ccnepue.engine.ScenarioWriter.COLLECTION.equals(c)) return "4";   // the player's own (Save scenario, New scenario), last
    return "2";
  }
  static String groupLabel(String k, int by) {
    if (by == 0) return k.startsWith("4") ? I18n.t("ui.browser.myScenarios") : k.substring(1);
    if (by == 2) { if (k.equals("~")) return I18n.t("ui.browser.other"); int c0 = Integer.parseInt(k) - 10000; return I18n.t("ui.browser.century", c0 < 0 ? Scenarios.yearText(c0) + " – " + Scenarios.yearText(c0 + 99) : Scenarios.yearText(Math.max(1, c0)) + " – " + Scenarios.yearText(c0 + 99)); }
    return k;
  }

  void select(Scenario s) {
    if (tourStep >= 0 && s != selected) { tourStep = -1; tourGame = null; tourButtons.setVisible(true); tourSteps.setVisible(false); }
    selected = s; start.setEnabled(s.ready()); soloEnable(); seatsEnable(); optionalEnable();
    start.setToolTipText(s.ready() ? null : I18n.t("ui.browser.notReadyStart"));
    online.setVisible(pageUrl() != null);   // only a real page (none for Neptune yet; a tournament round may have one)
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) e.getValue().setText(sideText(e.getKey(), s));
    if (tourShownLast || tourItem != null) freeSides();   // a round's narrowed sides are given back when another row is chosen
    tourShownLast = tourItem != null;
    tournBar.show(tourItem == null ? null : tourItem.t, tourItem == null ? null : tourItem.r, s.code, tourItem == null ? null : tourItem.round);
    applyLock();
    showImage(previewImage(s), true);
    if (listOn) pieces.show(new Game(Scenario.parse(s.source)));
    if (BattlefieldWindow.isOpen() && bigPane != null && BattlefieldWindow.holds(bigPane)) BattlefieldWindow.frame().setTitle(I18n.t("ui.battleWin.title", name(s)));
    StringBuilder sb = new StringBuilder("<html><div style='width:" + detailsWidth() + "px'>");
    if (tourItem != null && tourItem.s == s) sb.append(tournBar.panelHtml());   // This round (core TournamentBar)
    sb.append("<span style='font-size:14pt'><b>").append(BattleNotes.esc(name(s))).append("</b></span>");
    if (!s.date.isEmpty()) sb.append(" — ").append(BattleNotes.esc(date(s)));
    sb.append("<br><i>").append(BattleNotes.esc(s.collection)).append(" · ").append(BattleNotes.esc(s.code)).append("</i><br>");
    if (!s.ready()) {
      sb.append("<font color='#a01010'><b>").append(I18n.t("ui.notes.notReady")).append("</b></font><ul style='margin-left:14px'>");
      for (String p : s.problems) sb.append("<li><font size=2>").append(BattleNotes.esc(p)).append("</font></li>");
      sb.append("</ul>");
    }
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      sb.append("<b>").append(BattleNotes.esc(army(s, sd))).append("</b>");
      String cmd = s.commander.get(sd);
      if (cmd != null && !cmd.isEmpty() && !cmd.equalsIgnoreCase("unknown")) sb.append(" — ").append(BattleNotes.esc(cmd));
      int units = 0; for (Scenario.UnitDef u : s.units) if (u.side == sd) units++;
      sb.append(": ").append(I18n.t(s.first == sd ? "ui.browser.cardsFirst" : "ui.browser.cards", s.cards.getOrDefault(sd, 0), units)).append("<br>");
    }
    sb.append(I18n.t("ui.browser.victory", s.banners)).append("<br>");
    Set<String> types = RuleTypes.of(s);   // the scenario's special rule types, as in the filter
    if (!types.isEmpty()) { List<String> names = new ArrayList<>(); for (String k : types) names.add(BattleNotes.esc(RuleTypes.label(k))); sb.append("<font color='#5a4a2a'>").append(I18n.t("ui.browser.rules.types", String.join(", ", names))).append("</font><br>"); }
    if (!s.specialRules.isEmpty()) {
      sb.append(I18n.t("ui.browser.specialRules")).append("<ul style='margin-left:14px'>");
      for (int i = 0; i < s.specialRules.size(); i++) sb.append("<li>").append(BattleNotes.esc(I18n.text().scenarioPart(s, "rule." + (i + 1)))).append("</li>");
      sb.append("</ul>");
    }
    sb.append("</div></html>");
    details.setText(sb.toString()); fitDetails();
    if (split != null) SwingUtilities.invokeLater(() -> ccue.ui.BrowserMapFit.fit(split));
  }
}
