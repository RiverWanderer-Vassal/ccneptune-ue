// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.*;
import ccnepue.engine.Action;
import ccnepue.engine.Decision.Kind;
import ccnepue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;
import ccue.ui.Magnifier;

/**
 * Whole-screen layout (the CCN UE layout; a 13-inch laptop at 1440 × 810 is the benchmark): one strip for both sides
 * (army, commander, Victory Banners; the side deciding gets the larger part), a prompt bar with the current choice and
 * its buttons, the battlefield at a fixed position, the hand down the left, and a right column with the card table
 * (card in play, deck, discards, the I Am Spartacus / Rally dice), the battle log and the Undo / Player Aids /
 * Battle notes / More… buttons.
 */
public final class GamePanel extends JPanel {
  final Controller c;
  final BoardCanvas board;
  final StatusBar leftBar = new StatusBar(), rightBar = new StatusBar();
  { rightBar.mirror = true; }   // the right-hand bar mirrors the left: emblem at the outer edge
  final JPanel prompt = new JPanel(new BorderLayout(8, 0)) {
    // the gold edge while the game waits for this screen's answer (core v0.112.0 PromptAttention; Mark, 22 Dec 2026)
    @Override public void paint(Graphics g) { super.paint(g); if (attention != null) attention.paint(g); }
  };
  /** The prompt strip's gold edge while the game waits for this screen's answer (core standard "The game's question is hard
   *  to miss"). Painted only: the strip never changes size. */
  final ccue.ui.PromptAttention attention = new ccue.ui.PromptAttention(prompt, "CCNep");
  /** The questions the gold edge is for: the game stops for an answer the player was not already on with. */
  static final java.util.EnumSet<Kind> ASK_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.IGNORE_FLAGS, Kind.RETREAT,
      Kind.EVADE, Kind.LEADER_RETREAT, Kind.LEADER_CHECK, Kind.ADVANCE, Kind.BONUS_ATTACK);
  /** Ctrl/Cmd+J (a comment on the last action), set by the module. */
  public static Runnable comment;
  java.awt.KeyEventDispatcher undoKeys;
  /** More… › Display options: a sub-option under its parent with the └ mark, greyed while the parent is off (core
   *  standard of 14 Dec 2026), and the heavy options greyed with the reason while light graphics is on (core v0.97.0). */
  JMenu displayMenu() {
    JMenu opts = new JMenu(I18n.t("ui.panel.displayOptions"));
    if (ccue.ui.GraphicsPower.light()) { JMenuItem li = new JMenuItem(I18n.t("ui.light.menu")); li.setEnabled(false); li.setToolTipText(tipHtml(ViewOptions.lightTip())); opts.add(li); opts.addSeparator(); }
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
      if (ViewOptions.PARENT.containsKey(o) || ViewOptions.setupOnly(o) || ViewOptions.asChoice(o)) continue;
      opts.add(optionItem(o, false));
      for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) if (e.getValue() == o) opts.add(optionItem(e.getKey(), true));
    }
    {   // Pieces and Hover over pieces (core PieceLook): one choice each
      opts.addSeparator();
      JMenu pm = new JMenu(I18n.t("ui.pieces")); ButtonGroup pg = new ButtonGroup();
      for (int i = 0; i < ViewOptions.PIECE_CHOICES.length; i++) {   // core v0.210.0 "Pieces choices": One block twice (number, icons)
        final ccue.ui.PieceLook.Style st = ViewOptions.PIECE_CHOICES[i]; final boolean icons = "COUNTERS_ICONS".equals(ViewOptions.PIECE_KEYS[i]);
        boolean on = ViewOptions.pieces() == st && (st != ccue.ui.PieceLook.Style.COUNTERS || ViewOptions.raw(ViewOptions.Opt.STRENGTH_ICONS) == icons);
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.pieces." + ViewOptions.PIECE_KEYS[i]), on);
        it.addActionListener(ev -> { if (st == ccue.ui.PieceLook.Style.COUNTERS) ViewOptions.set(ViewOptions.Opt.STRENGTH_ICONS, icons); ViewOptions.setPieces(st, true); board.repaint(); }); pg.add(it); pm.add(it);
      }
      opts.add(pm);
      JCheckBoxMenuItem hm = new JCheckBoxMenuItem(I18n.t("ui.unitDetails.summary"), ViewOptions.hover() != ccue.ui.PieceLook.Hover.NONE);   // core v0.224.0
      hm.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.unitDetails.summaryTip")));
      hm.addActionListener(ev -> ViewOptions.setSummary(hm.isSelected())); opts.add(hm);
    }
    if (changedSettings != null) {   // every setting away from its default, with Reset (core ChangedSettings, v0.128.0)
      opts.addSeparator();
      JMenuItem ch = new JMenuItem(I18n.t("ui.changed.menu")); ch.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.changed.menuTip")));
      ch.addActionListener(ev -> changedSettings.accept(this)); opts.add(ch);
    }
    return opts;
  }
  public static final String SUB_MARK = "\u2514 ";
  /** Opens What I've changed (set by the module). */
  public static java.util.function.Consumer<Component> changedSettings;
  static String tipHtml(String t) { return "<html><body style='width:340px'>" + t + "</body></html>"; }
  JMenuItem optionItem(ViewOptions.Opt o, boolean sub) {
    boolean heavyOff = ViewOptions.heavyOff(o);
    JCheckBoxMenuItem it = new JCheckBoxMenuItem((sub ? SUB_MARK : "") + o.text(), ViewOptions.on(o));
    it.addActionListener(ev -> ViewOptions.set(o, it.isSelected()));
    it.setEnabled(!heavyOff && (!sub || ViewOptions.parentOn(o)));
    if (heavyOff) it.setToolTipText(tipHtml(ViewOptions.lightTip()));
    return it;
  }
  /** Stepping through the computer's turn (core BotStepBar), or null. */
  ccue.ui.BotStepBar botBar;
  ccue.ui.KeyRouter fnKeys;
  /** The game's own windows: the main one and any window it owns that is not a modal dialog (the hand's, the log's). */
  static boolean gameWindow(Window active, Window main) { return ccue.ui.BattlefieldWindow.isActive() || ccue.ui.KeyRouter.ownedBy(active, main); }
  /** F12: the phase's finish button, as if clicked (the prompt's Go button when it is the only one). */
  void finishKey() {
    JButton only = null; int n = 0;
    java.util.List<Component> all = new ArrayList<>(java.util.Arrays.asList(promptButtons.getComponents())); all.addAll(java.util.Arrays.asList(fixed.getComponents()));
    for (Component x : all) if (x instanceof JButton && x.isVisible() && x.isEnabled() && ccue.ui.PromptKit.role((JButton) x) == ccue.ui.PromptKit.Role.GO) { only = (JButton) x; n++; }
    if (n == 1) only.doClick();
  }
  /** The clocks tick each second (online games only; core PlayerClocks). */
  final javax.swing.Timer clockTimer = new javax.swing.Timer(1000, e -> clockTick());
  void clockTick() { if (c.game() != null && c.clockText(Side.TOP) != null) { c.afterClockTick(); leftBar.repaint(); rightBar.repaint(); } }
  @Override public void addNotify() { super.addNotify(); clockTimer.start(); if (fnKeys != null) fnKeys.start(); if (undoKeys != null) KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(undoKeys); }
  @Override public void removeNotify() { clockTimer.stop(); if (ccue.ui.BattlefieldWindow.holds(centre)) ccue.ui.BattlefieldWindow.close(false); if (fnKeys != null) fnKeys.stop(); if (undoKeys != null) KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(undoKeys); if (handOver != null) handOver.dispose(); super.removeNotify(); }
  final JLabel promptText = new JLabel();
  final JPanel promptButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  /** YOUR MOVE / YOUR CHOICE / WAITING, or the side's name when one screen holds both sides (core standard "The step tag"). */
  final ccue.ui.PromptKit.Tag promptTag = new ccue.ui.PromptKit.Tag();
  public final HandBar hand = new HandBar();
  /** A side whose hand was asked for by clicking its army in the strip (until the turn changes), or null. */
  Side pinnedHand; int pinnedTurn;
  final CardTable table = new CardTable();
  /** The battle log always wraps to the column's width (a wide turn bar must not push out a sideways scroll bar). */
  final JTextPane log = new JTextPane() { @Override public boolean getScrollableTracksViewportWidth() { return true; } };
  int logShown = 0;
  int turnSeen = -1;
  Card selectedCard;
  /** Which copy in the hand is lifted (a hand may hold two of the same card). */
  int selectedAt = -1;
  int tourStep = -1; boolean tourShown, wasSetOut;
  /** The question strip: tag, sentence and answers on one line (answers last, or first when left-handed). */
  final JPanel promptRow = new JPanel(new BorderLayout(ccue.ui.PromptKit.GAP, 0));
  /** The tag and the sentence; the answers sit at the strip's end in fixed places (core FixedButtons, standard "Fixed
   *  buttons"; Mark, 30 Dec 2026: "a button does not alter it's position between presses"). */
  final JPanel promptWords = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  final ccue.ui.FixedButtons fixed = new ccue.ui.FixedButtons();
  final JPanel answers = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 0));
  /** A dialogue's own places for this step (the tour), else null: the answers' places come from the step's buttons. */
  String fixedName; String[][] fixedPlaces;
  /** Answer buttons on the left (core standard "Answer buttons on the left or right", v0.140.0, as CCN UE): a module
   *  setting; right by default. Left-handed: the answers first, the way on first among them, then the tag and question. */
  static volatile boolean answersLeft;
  static final java.util.Set<GamePanel> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  public static void setAnswersLeft(boolean left) {
    if (answersLeft == left) return;
    answersLeft = left;
    SwingUtilities.invokeLater(() -> { for (GamePanel p : new ArrayList<>(LIVE)) { p.placeAnswers(); if (p.c.game() != null) p.refresh(); } });
  }
  void placeAnswers() {
    promptRow.removeAll(); promptWords.removeAll(); answers.removeAll();
    promptWords.setOpaque(false); answers.setOpaque(false);
    promptWords.add(promptTag); promptWords.add(promptText);
    if (answersLeft) { answers.add(fixed); answers.add(promptButtons); promptRow.add(answers, stacked ? BorderLayout.SOUTH : BorderLayout.WEST); }
    else { answers.add(promptButtons); answers.add(fixed); promptRow.add(answers, stacked ? BorderLayout.SOUTH : BorderLayout.EAST); }
    promptRow.add(promptWords, BorderLayout.CENTER);
    promptRow.revalidate(); promptRow.repaint();
  }
  final JButton sideButton = new ccue.ui.ReadableButton(I18n.t("ui.panel.changeSide"));
  /** Back and Redo (core UndoRedo) and Reset (core standard "Back and Reset"; PhaseReset). */
  ccue.ui.UndoRedo undoRedo; JButton undo, redo;
  final JButton reset = new ccue.ui.ReadableButton(I18n.t("ui.reset.name"));
  /** Turn the battlefield by hand: observers only; players always see their own side at the bottom (solo: the side to play). */
  final JButton flip = new ccue.ui.ReadableButton(I18n.t("ui.panel.flip"));
  String flashText; long flashUntil;
  int fsRolledAt = -1; boolean fsPlay;

  static final Color PARCH = new Color(0xf3ecd6), DARK = new Color(0x2b2a33), GOLD = new Color(0xd9a520);
  /** Width of the card table and log column. */
  static final int EAST_W = 232;

  public GamePanel(Controller c) {
    super(new BorderLayout());
    this.c = c;
    board = new BoardCanvas(this, c);
    // the pointer (core Pointer, as CCA UE): Alt / Option + click; it goes by the battlefield
    ccue.ui.Pointer.board = new ccue.ui.Pointer.Board() {
      public JComponent component() { return board; }
      public double[] toFraction(Point p) { return board.toBoardFraction(p); }
      public Point fromFraction(double fx, double fy) { return board.fromBoardFraction(fx, fy); }
    };
    ccue.ui.Pointer.mainPanel = GamePanel.class; ccue.ui.Pointer.ownPackages = new String[] { "ccnepue.ui.", "ccue.ui." };
    ccue.ui.Pointer.onToggle = on -> note(I18n.t(on ? "ui.pointer.on" : "ui.pointer.off"));
    ccue.ui.Pointer.colourOf = who -> { Side s = c.sideOfPlayer(who); return s == null ? null : board.sideColor(s); };   // in the player's side's colour
    ccue.ui.Pointer.fromTop = who -> { Side s = c.sideOfPlayer(who); return s != null && (s == Side.TOP) != board.flipped; };   // reaching in from the player's own edge
    ccue.ui.Pointer.onPointing = (who, kind) -> SwingUtilities.invokeLater(() -> { if (c.game() != null) refreshPrompt(); });
    setBackground(DARK);

    promptText.setFont(new Font("SansSerif", Font.BOLD, 15)); promptText.setForeground(new Color(0x2a1d0a));
    prompt.setBackground(PARCH); promptButtons.setOpaque(false);
    prompt.setBorder(new CompoundBorder(new MatteBorder(0, 0, 2, 0, new Color(0x8c7a52)), new EmptyBorder(5, 12, 5, 8)));
    // the buttons follow the sentence (core standard "Prompt buttons"): tag, sentence, then the buttons on the same line
    promptRow.setOpaque(false); LIVE.add(this);
    placeAnswers();
    prompt.add(promptRow, BorderLayout.CENTER);
    if (c.botSteps() != null) { botBar = new ccue.ui.BotStepBar(ccue.seat.BotSteps.SHARED, c.botSteps()); prompt.add(botBar, BorderLayout.SOUTH); }   // Pause, Next move, Auto (core v0.82.0)
    prompt.addComponentListener(new ComponentAdapter() {   // re-wrap when the window width changes
      int w = -1;
      @Override public void componentResized(ComponentEvent e) { if (prompt.getWidth() != w) { w = prompt.getWidth(); if (c.game() != null) SwingUtilities.invokeLater(() -> refreshPrompt()); } }
    });

    // both sides share one strip above the battlefield: the side deciding gets most of it, in full; the other is compact.
    // The strip's height never changes, so the battlefield does not move or rescale between turns.
    JPanel sides = new JPanel(null) {
      @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        double share = leftBar.compact == rightBar.compact ? 0.5 : leftBar.compact ? 0.38 : 0.62;
        int a = (int) Math.round(w * share);
        leftBar.setBounds(0, 0, a, h); rightBar.setBounds(a, 0, w - a, h);
      }
      @Override public Dimension getPreferredSize() { return new Dimension(800, StatusBar.H); }
    };
    sides.add(leftBar); sides.add(rightBar);
    sidesPanel = sides;
    JPanel north = new JPanel(new BorderLayout()); north.add(sides, BorderLayout.CENTER);
    add(prompt, BorderLayout.NORTH);   // the prompt strip above the side bars, across the window (core standard; Mark, 30 Dec 2026: "above for sure")
    JPanel centre = new JPanel(new BorderLayout()); centre.add(north, BorderLayout.NORTH); centre.add(board, BorderLayout.CENTER);

    log.setEditable(false); log.setBackground(PARCH); log.setFont(new Font("Serif", Font.PLAIN, 13));
    JScrollPane ls = new JScrollPane(log); ls.setName("ccnep.battleLog"); ls.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); ls.setBorder(new LineBorder(new Color(0x8c7a52)));
    logBox.add(logHeader(), BorderLayout.NORTH); logBox.add(ls, BorderLayout.CENTER); logBox.setBackground(PARCH);
    logBox.setPreferredSize(new Dimension(EAST_W - 10, 160));
    eastTop.setBackground(DARK);
    east.setBackground(DARK);
    logDock.setBackground(DARK); logDock.add(logBox, BorderLayout.CENTER);
    tools = toolStrip();
    east.setPreferredSize(new Dimension(EAST_W, 600));
    band.setBackground(DARK); band.setPreferredSize(new Dimension(800, BAND_H));
    bandRight.setBackground(DARK);
    this.north = north; this.centre = centre;
    centreSlot.setBackground(DARK); centreSlot.add(centre, BorderLayout.CENTER);

    // the hand column and the card table / log are on draggable dividers with collapse arrows
    hand.setMinimumSize(new Dimension(0, 0)); east.setMinimumSize(new Dimension(0, 0)); centre.setMinimumSize(new Dimension(200, 200)); centreSlot.setMinimumSize(new Dimension(200, 200));
    right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    right.setResizeWeight(1.0); right.setOneTouchExpandable(true); right.setContinuousLayout(true); right.setBorder(null); right.setDividerSize(9);
    left = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    left.setResizeWeight(0.0); left.setOneTouchExpandable(true); left.setContinuousLayout(true); left.setBorder(null); left.setDividerSize(9);
    right.addComponentListener(new ComponentAdapter() {   // the side panel at its natural width when it (re)appears
      @Override public void componentResized(ComponentEvent e) { if (!eastPlaced && right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); } }
    });
    placeHands();
    ViewOptions.addListener(() -> SwingUtilities.invokeLater(this::refresh));
    new javax.swing.Timer(400, e -> {
      if (flashText != null && System.currentTimeMillis() > flashUntil) { flashText = null; if (c.game() != null) refreshPrompt(); }
      if (askLater && !board.busy() && c.game() != null) stepTag();
    }).start();
  }

  JPanel toolStrip() {
    JPanel p = new JPanel(new GridLayout(3, 1, 4, 4)); p.setBackground(DARK); p.setBorder(new EmptyBorder(6, 6, 6, 6));
    JButton tour = new ccue.ui.ReadableButton(I18n.t("ui.panel.tour")); tour.addActionListener(e -> startTour());
    JButton notes = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleNotes")); notes.addActionListener(e -> BattleNotes.show(this, c.game()));
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids")); aids.addActionListener(e -> PlayerAids.show(this));
    sideButton.addActionListener(e -> { c.changeSide(); refresh(); });
    undoRedo = new ccue.ui.UndoRedo(new ccue.ui.UndoRedo.Host() {
      public boolean canUndo() { return c.canUndo(); }
      public String undoWhyNot() { return c.undoWhyNot(); }
      public void requestUndo() { c.requestUndo(); }
      public boolean canRedo() { return c.canRedo(); }
      public int redoSteps() { return c.redoSteps(); }
      public void requestRedo() { c.requestRedo(); }
    }, I18n::t);
    undo = undoRedo.undo; redo = undoRedo.redo;
    // Undo, Redo, F8 (hold the clocks) and Ctrl/Cmd+J (a comment) from any of the module's windows (core UndoRedo.keys,
    // v0.206.0 standard "F8 holds the clocks; Ctrl/Cmd+J comments")
    ccue.engine.RulesNote.prefix = I18n.t("ui.rulesNote.prefix");   // core rules notes in the game's words
    undoKeys = undoRedo.keys(this, () -> c.game() == null || c.game().historySize() == 0 || tourStep >= 0 || (handOver != null && handOver.covered()), w -> ccue.ui.BattlefieldWindow.isActive() || w instanceof JDialog && ((JDialog) w).getOwner() == SwingUtilities.getWindowAncestor(this) && !((JDialog) w).isModal(), () -> { if (comment != null) comment.run(); }, this::holdClocks);
    // Function keys wherever the focus is (core KeyRouter, standards "Function keys work wherever the focus is"): F1 the
    // player aids, F4 the chat's typing line, F12 the phase's finish button; Esc the player aids (a picked card first)
    fnKeys = new ccue.ui.KeyRouter(this, () -> c.game() != null, GamePanel::gameWindow)
        .bind(KeyEvent.VK_F1, ccue.ui.KeyRouter.Scope.MODULE, () -> PlayerAids.toggle(this))
        .bind(KeyEvent.VK_F12, ccue.ui.KeyRouter.Scope.MODULE, this::finishKey)
        .bind(KeyEvent.VK_F4, ccue.ui.KeyRouter.Scope.MODULE, ccue.ui.ChatPlace::focus)
        .bind(KeyEvent.VK_F6, ccue.ui.KeyRouter.Scope.MODULE, () -> { Window w = SwingUtilities.getWindowAncestor(this); if (ccue.ui.BattlefieldWindow.isOpen()) ccue.ui.BattlefieldWindow.swap(w); else toggleBattleWindow(); })
        .bind(KeyEvent.VK_ESCAPE, ccue.ui.KeyRouter.Scope.GAME, () -> { if (board.losMode) { board.setLosMode(false); return; } if (selectedCard != null) { selectedCard = null; refresh(); return; } escapeHand(); });   // lowest priority: the hand's window (core HandWin.escape, v0.230.0; was the Player Aids)
    reset.setMargin(new Insets(2, 4, 2, 4)); reset.setFocusable(false); reset.addActionListener(e -> resetPhase());
    flip.addActionListener(e -> { if (c.isObserver()) { board.flipped = !board.flipped; refresh(); } });
    JButton banner = new ccue.ui.ReadableButton(I18n.t("ui.panel.overrideBanners")); banner.addActionListener(e -> bannerOverride());
    JButton concede = new ccue.ui.ReadableButton(I18n.t("ui.panel.concede")); concede.addActionListener(e -> concede());
    for (JButton b : new JButton[] { reset, flip, banner, tour, sideButton, notes, aids, concede }) {   // long translations: smaller type, full text on hover
      b.setMargin(new Insets(2, 3, 2, 3));
      if (b.getFontMetrics(b.getFont()).stringWidth(b.getText()) > 100) b.setFont(b.getFont().deriveFont(10.5f));
      if (b.getToolTipText() == null) b.setToolTipText(b.getText());
    }
    // the four used most stay as buttons; the rest are under "More…"
    JButton more = new ccue.ui.ReadableButton(I18n.t("ui.panel.more"));
    more.setMargin(new Insets(2, 3, 2, 3));
    more.addActionListener(e -> {
      JPopupMenu m = new JPopupMenu();
      { JMenuItem pa = new JMenuItem(I18n.t("ui.panel.playerAids")); pa.addActionListener(ev -> PlayerAids.show(this)); m.add(pa); }   // also a button (as the other games)
      if (c.game() != null) {   // the battlefield in its own window (F6), as a menu item too
        JCheckBoxMenuItem bw = new JCheckBoxMenuItem(I18n.t("ui.battleWin.menu"), ccue.ui.BattlefieldWindow.isOpen());
        bw.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0)); bw.addActionListener(ev -> toggleBattleWindow()); m.add(bw);
      }
      if (comment != null && c.game() != null) { JMenuItem ci = new JMenuItem(I18n.t("ui.comment.menu")); ci.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.comment.menuTip"))); ci.addActionListener(ev -> comment.run()); m.add(ci); }
      if (ccue.ui.ChatPlace.installed()) m.add(ccue.ui.ChatPlace.submenu());   // where the chat sits (core ChatPlace)
      if (c.game() != null && c.game().historySize() > 0 && c.game().phase() != Game.Phase.OVER && !c.isObserver() && !c.game().hiddenHands() && c.game().solo == null && c.game().epic == null) { JMenuItem hc = new JMenuItem(I18n.t("ui.correct.menu")); hc.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.correct.tip"))); hc.addActionListener(ev -> handCorrection()); m.add(hc); }   // core standard "Hand corrections"
      // Optional rules (none change during a Neptune game) and Catch-up: the side whose turn has just ended completes it,
      // until the other side plays its Command card (core InGameRules, v0.225.0; Neptune's picks in engine CatchUp)
      if (c.game() != null && !c.isObserver() && c.game().catchUpCandidate() != null) {
        Game cg = c.game();
        ccue.ui.InGameRules.addTo(m, new ccue.ui.InGameRules.Host() {
          public String t(String key, Object... args) { return I18n.t(key, args); }
          public List<String> changeable() { return new ArrayList<>(ccnepue.engine.CatchUp.CHANGEABLE); }
          public String label(String o) { return o; }
          public boolean on(String o) { return cg.option(o); }
          public void change(String o, boolean to) { }
          public String catchUpSide() { return I18n.side(cg, cg.catchUpCandidate()); }
          public boolean catchUpPossible() {   // greyed when there is nothing left to complete, or this player doesn't play that side
            Side cu = cg.catchUpSide(); if (cu == null || !c.canAct(cu)) return false;
            return cg.catchUpUseful();
          }
          public void catchUp() { overrideWithReason("CATCHUP"); }
        });
      }
      if (c.game() != null) { JMenuItem cm = new JMenuItem(I18n.t("ui.manifest.title")); cm.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.manifest.menuTip"))); cm.addActionListener(ev -> openManifest()); m.add(cm); }   // core CardManifest (v0.209.0); the same window as the card table's button
      if (c.game() != null && c.game().historySize() > 0) { JMenuItem di = new JMenuItem(I18n.t("ui.dice.menu")); di.addActionListener(ev -> diceRecord()); m.add(di); }   // core standards "Dice record"
      if (c.onlineTable()) { JMenuItem ti = new JMenuItem(I18n.t("ui.more.table")); ti.addActionListener(ev -> c.seats()); m.add(ti); }   // the Table window (core table, as CCA)
      else if (CommandersGuide.applies(c.game())) { JMenuItem si = new JMenuItem(I18n.t("ui.module.seats")); si.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.module.seatsTip"))); si.addActionListener(ev -> c.seats()); m.add(si); }
      if (CommandersGuide.applies(c.game())) { JMenuItem gi = new JMenuItem(I18n.t("ui.panel.commandersGuide")); gi.addActionListener(ev -> CommandersGuide.show(this, c)); m.add(gi); }
      for (JButton b : new JButton[] { flip, tour, sideButton, banner, concede }) { JMenuItem it = new JMenuItem(b.getText()); it.setEnabled(b.isEnabled()); it.setToolTipText(b.getToolTipText()); it.addActionListener(ev -> b.doClick()); m.add(it); }
      if (c.game() != null && c.game().phase() == Game.Phase.OVER) { JMenuItem sc = new JMenuItem(I18n.t("ui.flow.over.title") + "…"); sc.addActionListener(ev -> c.showGameOver()); m.add(sc); }   // core GameOver: the window again
      if (c.game() != null && c.game().anyManual() && c.game().phase() != Game.Phase.OVER && !c.isObserver()) m.add(manualMenu(c.game()));   // the Manual tools (turning the rules off and on: the Turn rules off… button)
      if (c.game() != null && c.canSaveScenario()) {   // Save scenario (core standards): before the first Command card
        JMenuItem ss = new JMenuItem(I18n.t("ui.scenario.save")); boolean early = c.game().beforeFirstCard();
        ss.setEnabled(early); ss.setToolTipText(ccue.ui.Tip.wrap(I18n.t(early ? "ui.scenario.saveTip" : "ui.scenario.saveLate"))); ss.addActionListener(ev -> c.saveScenario()); m.add(ss);
      }
      m.add(displayMenu());
      JMenu dbl = new JMenu(I18n.t("ui.dblclick")); dbl.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.dblclickTip")));
      ButtonGroup dg = new ButtonGroup();
      for (String mode : ViewOptions.DOUBLE_CLICK_MODES) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.dblclick." + mode), mode.equals(ViewOptions.doubleClick()));
        it.addActionListener(ev -> ViewOptions.setDoubleClick(mode, true)); dg.add(it); dbl.add(it);
      }
      m.add(dbl);
      JMenu hm = new JMenu(I18n.t("ui.hand.layout")); ButtonGroup hg = new ButtonGroup();
      // In its own window first, ticked while the hand is out (core HandWin.choices, v0.261.2; Mark, 2 Jan 2027: "can't find
      // hand window as a card option"), then the docked layouts
      for (String mode : ccue.ui.HandWin.choices(ViewOptions.HAND_LAYOUTS)) {
        boolean win = ccue.ui.HandWin.WINDOW.equals(mode);
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t(win ? "ui.handLayout.WINDOW" : "ui.hand.layout." + mode), handCore().ticked(mode, ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT));
        it.addActionListener(ev -> {
          if (!win) ViewOptions.setHandLayout(mode);
          handCore().choose(mode, c.game() != null && hand.handSide() != null);
          placed = null; placeHands();
        });
        hg.add(it); hm.add(it);
      }
      m.add(hm);
      Game gm = c.game();
      FilmRecorder fr = c.recorder();
      if (gm != null && fr != null) {   // Record video: on and off as the game goes; the film follows the game's steps
        int n = gm.historySize(); boolean can = c.canMakeVideo();
        JCheckBoxMenuItem rec = new JCheckBoxMenuItem(I18n.t("ui.film.record"), fr.recording());
        rec.setEnabled(can || fr.recording()); rec.setToolTipText(ccue.ui.Tip.wrap(I18n.t(can ? "ui.film.recordTip" : "ui.film.noFfmpeg")));
        rec.addActionListener(ev -> {
          if (rec.isSelected()) { fr.start(gm.historySize()); flash(I18n.t("ui.film.started")); }
          else { fr.stop(gm.historySize()); flash(I18n.t("ui.film.stopped", fr.steps(gm.historySize()))); }
          board.repaint();
        });
        m.add(rec);
        JMenuItem mk = new JMenuItem(I18n.t("ui.film.make", fr.steps(n))); mk.setToolTipText(ccue.ui.Tip.wrap(I18n.t(can ? "ui.film.makeTip" : "ui.film.noFfmpeg")));
        mk.setEnabled(can && fr.hasFilm(n)); mk.addActionListener(ev -> c.makeVideo()); m.add(mk);
        JMenuItem fl = new JMenuItem(I18n.t("ui.film.fromLog")); fl.setToolTipText(ccue.ui.Tip.wrap(I18n.t(can ? "ui.film.fromLogTip" : "ui.film.noFfmpeg")));
        fl.setEnabled(can); fl.addActionListener(ev -> c.videoFromLog()); m.add(fl);
      }
      if (gm != null && gm.diceGame() != null) { JMenuItem au = new JMenuItem(I18n.t("ui.panel.diceAudit")); au.addActionListener(ev -> c.openDiceAudit(gm.diceGame())); m.add(au); }
      {   // online: join an open game; take another player's copy of this one when yours no longer matches (as the other games)
        JMenuItem jg = new JMenuItem(I18n.t("ui.browser.joinGame")); jg.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.front.joinTip"))); jg.addActionListener(ev -> c.joinGame()); m.add(jg);
        JMenuItem gg = new JMenuItem(I18n.t("ui.module.getGame")); gg.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.module.getGameTip"))); gg.setEnabled(c.game() != null && c.online()); gg.addActionListener(ev -> c.getGame()); m.add(gg);
      }
      if (gm != null) {   // for bug reports (as CCN UE 0.1.69): the decision in hand, the last log lines and the whole record
        JMenuItem dbg = new JMenuItem(I18n.t("ui.panel.copyDebug")); dbg.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.copyDebugTip")));
        dbg.addActionListener(ev -> { copyDebug(gm); flash(I18n.t("ui.panel.copiedDebug")); });
        m.add(dbg);
      }
      { JMenuItem ri = new JMenuItem(I18n.t("ui.module.menuReportIssue")); ri.addActionListener(ev -> c.reportIssue()); m.add(ri); }   // as Help's
      m.show(more, 0, -m.getPreferredSize().height);
    });
    JPanel ur = new JPanel(new GridLayout(1, 4, 4, 0)); ur.setOpaque(false);   // Back, Redo, Reset and More share a full row, so every word fits
    for (JButton b : new JButton[] { undo, redo, reset, more }) { b.setMargin(new Insets(2, 2, 2, 2)); ur.add(b); }
    JPanel rest = new JPanel(new GridLayout(1, 2, 4, 0)); rest.setOpaque(false);
    rest.add(aids); rest.add(notes);
    // Display…: its own button beside Turn rules off… (as Napoleonics and Samurai Battles); the same choices as More… › Display
    JButton display = new ccue.ui.ReadableButton(I18n.t("ui.panel.display")); display.setMargin(new Insets(2, 3, 2, 3));
    display.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.displayOptions")));
    display.addActionListener(e -> { JPopupMenu dm = new JPopupMenu(); for (Component x : displayMenu().getMenuComponents()) dm.add(x); dm.show(display, 0, -dm.getPreferredSize().height); });
    JPanel third = new JPanel(new GridLayout(1, 2, 4, 0)); third.setOpaque(false); third.add(rulesOff.button); third.add(display);
    p.add(ur); p.add(rest); p.add(third);
    return p;
  }

  // ---------------------------------------------------------------- where the hand goes (as CCN UE: Auto, Band, Column, a window)
  static final int BAND_H = 132;
  final JPanel eastTop = new JPanel(new BorderLayout()), east = new JPanel(new BorderLayout());
  final JPanel band = new JPanel(new BorderLayout()), bandRight = new JPanel(new BorderLayout());
  /** Where the battlefield part (side bars, prompt, battlefield) sits in this window; it holds a note instead while the
   *  battlefield is in its own window (core BattlefieldWindow, as CCA and CCN UE). */
  final JPanel centreSlot = new JPanel(new BorderLayout());
  static { ccue.ui.BattlefieldWindow.prefsNode = "ccnepue/battleWindow"; }
  /** The board's window button: the battlefield into a window of its own (filling the screen it was last on), or back. */
  /** The dice tray in a window of its own (core DiceTrayWindow, v0.125.0, from CCN): the last roll, or each roll of the
   *  battle on show, drawn as the battlefield's combat window draws them; opened and shut by the dice button. */
  final ccue.ui.DiceTrayWindow<Game.Roll> diceTray = new ccue.ui.DiceTrayWindow<>(new ccue.ui.DiceTrayWindow.Host<Game.Roll>() {
    @Override public Component owner() { return c.game() == null ? null : GamePanel.this; }
    @Override public Component board() { return board; }
    @Override public List<Game.Roll> rolls() { Game g = c.game(); return g == null ? null : g.rolls; }
    @Override public int chainFrom() {   // the rolls of the battle on show (as the combat window), at most the last four
      Game g = c.game(); if (g == null) return -1;
      int n = g.rolls.size(), from = Math.max(g.battleRollStart, g.turnRollStart);
      return from < n ? Math.max(from, n - 4) : -1;
    }
    @Override public int slots(Game.Roll r) { return Math.max(1, r.faces.size()); }
    @Override public double boxH(Game.Roll r, double w, int dw) { return 124; }
    @Override public void paintRoll(Graphics2D g, Game.Roll r, double x, double y, double w, double h, int dw) { board.paintRollBox(g, r, x, y, w, h, dw); }
    @Override public String title() { return I18n.t("ui.diceTray.title"); }
    @Override public String none() { return I18n.t("ui.diceTray.none"); }
    @Override public java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnepue/diceTrayWindow"); }
  });
  public void toggleDiceTray() { diceTray.toggle(); board.repaint(); }
  public void toggleBattleWindow() {
    if (ccue.ui.BattlefieldWindow.isOpen()) { ccue.ui.BattlefieldWindow.close(true); return; }
    ccue.ui.BattlefieldWindow.setWanted(true);
    Window main = SwingUtilities.getWindowAncestor(this);
    centreSlot.removeAll();
    JPanel note = new JPanel(new GridBagLayout()); note.setBackground(DARK);
    JButton back = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleWindowBack")); back.addActionListener(e -> ccue.ui.BattlefieldWindow.close(true));
    note.add(back); centreSlot.add(note, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint();
    Game g = c.game();
    ccue.ui.BattlefieldWindow.show(main, centre, g == null ? "Neptune" : g.scenario.name, this::battlefieldHome);
    if (getRootPane() != null) ccue.ui.BattlefieldWindow.swapKey(getRootPane(), main);
    board.repaint();
  }
  /** The battlefield back in this window (its own window closed). */
  void battlefieldHome() {
    centreSlot.removeAll(); centreSlot.add(centre, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint(); board.repaint();
  }
  JPanel tools, north, centre, sidesPanel; JSplitPane left, right; boolean eastPlaced; String placed;
  /** The hand column's width: as dragged last on this computer, else core CardSizes.startHandWidth for the window. */
  int handColumnW() {
    int saved = java.util.prefs.Preferences.userRoot().node("ccnepue/handColumn").getInt("w", -1);
    Window w = SwingUtilities.getWindowAncestor(this);
    return saved > 0 ? saved : ccue.ui.CardSizes.startHandWidth(w != null && w.getHeight() > 0 ? w.getHeight() : java.awt.Toolkit.getDefaultToolkit().getScreenSize().height);
  }
  boolean handColumnWatched;
  void watchHandColumn() {
    if (handColumnWatched) return; handColumnWatched = true;
    left.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> {
      if (left.getLeftComponent() == hand && left.getWidth() > 0 && hand.getWidth() > 0 && !placingHands) java.util.prefs.Preferences.userRoot().node("ccnepue/handColumn").putInt("w", left.getDividerLocation());
    });
  }
  boolean placingHands;
  /** The hand's own window while it is open (core HandWin), else null. */
  public Window handWin;
  ccue.ui.HandWin handCore;
  boolean handOut() { return handCore != null && handCore.away(); }   // out, or closed by the player: never docked again by closing it (core HandWin.away, v0.230.0; standard hand.closeOnly)
  /** The hand belongs in its own window (open, closed by the player, or by default before the deal): the battlefield is
   *  laid out by this, so it takes the strip's room from the start (core HandWin.out, DEFAULT_OUT, v0.248.0; Mark, 2 Jan
   *  2027: a separate hand window is the default). */
  /** The Command hand the hand shown is entitled to now (Game.entitledHand), 0 with no game. */
  int entitledHand() { Game g = c.game(); Side s = hand.handSide(); return g == null || s == null ? 0 : Math.max(1, g.entitledHand(s)); }
  boolean handBelongsOut() { return handCore().out(ccue.ui.HandWin.DEFAULT_OUT); }
  /**
   * The hand's own window is core's (ccue.ui.HandWin, v0.220.0; Mark, 1 Jan 2027: "do make the hand window / panel
   * handling absolutely core for CCUE"): place and size kept on this computer, fitted to the cards as it opens, docked
   * again by dragging it with Shift held to the top (the band) or the left (the column), minimisable, brought back by the
   * button on the hand's strip. Closing it puts the hand back where the layout has it.
   */
  ccue.ui.HandWin handCore() {
    if (handCore != null) return handCore;
    migrateHandPrefs();
    handCore = new ccue.ui.HandWin(handPrefs(), "hand", new ccue.ui.HandWin.Host() {
      @Override public Window owner() { return SwingUtilities.getWindowAncestor(GamePanel.this); }
      @Override public JComponent game() { return GamePanel.this; }
      @Override public JComponent content() {
        if (hand.getParent() != null) { Container was = hand.getParent(); was.remove(hand); was.revalidate(); was.repaint(); }
        JPanel p = new JPanel(new BorderLayout()); p.add(hand, BorderLayout.CENTER); return p;
      }
      @Override public ccue.ui.Strings words() { return I18n::t; }
      @Override public String army() { Game g = c.game(); return g == null ? null : I18n.side(g, hand.handSide()); }
      @Override public Color colour() { return c.game() == null ? null : board.sideColor(hand.handSide()); }
      @Override public String layoutName(String layout) { return I18n.t("ui.hand.layout." + layout); }
      @Override public java.util.Set<String> layouts() { return new java.util.HashSet<>(java.util.Arrays.asList("BAND", "COLUMN")); }
      @Override public void docked(String layout) { ViewOptions.setHandLayout(layout); }
      @Override public void placed() {
        handWin = handCore == null ? null : handCore.window();
        if (handWin == null) Magnifier.hide();
        placed = null; placeHands(); hand.repaint();
      }
      @Override public Object[] need() {
        hand.paintImmediately(0, 0, hand.getWidth(), hand.getHeight());
        return hand.winNeed == null ? null : new Object[] { hand, hand.winNeed };
      }
      @Override public Dimension firstSize() { return new Dimension(620, 190); }
      @Override public int handSize() { return entitledHand(); }
      @Override public int otherRows() { return 0; }   // Command cards only (one group)
      @Override public Dimension cardShape() { return new Dimension(HandBar.CW, HandBar.CH); }
      @Override public java.util.List<Rectangle> ownPieces() { Side hs = hand.handSide(); return board.ownPieces(hs, c.isHotSeat() && hs != null ? hs == Side.TOP : board.flipped); }   // hot seat: as the battlefield will be turned for the side to play (scheduleFlip)
      @Override public JComponent board() { return board; }   // a window never placed opens over the battlefield only: the prompt, side bars and log stay clear
      @Override public void made(Window w) { if (w instanceof RootPaneContainer) ((RootPaneContainer) w).getRootPane().putClientProperty("ccnepue.keep", true); }
    });
    return handCore;
  }
  /** The lit zone where the hand's window would dock while it is dragged with Shift held (core HandWin). */
  @Override protected void paintChildren(Graphics g) { super.paintChildren(g); if (handCore != null) handCore.paintHint(g); }
  /** Players' window places from before core's HandWin (keys x, y, w, h, detached) carried over once. */
  static void migrateHandPrefs() {
    java.util.prefs.Preferences p = handPrefs();
    if (p.get("hand.x", null) != null || p.get("x", null) == null) return;
    for (String k : new String[] { "x", "y", "w", "h" }) p.putInt("hand." + k, p.getInt(k, 0));
    p.putBoolean("hand.sized", true); p.putBoolean("hand.detached", p.getBoolean("detached", false));
  }
  /** The layout in use: the player's choice (More… › Hand), Auto choosing the band across the top for Epic battles
   *  (Mark, 12 Nov 2026) and the column down the left otherwise; the CDG Solo display always in the column; a hand
   *  window of its own when the player has taken it out. */
  String handMode() {
    Game g = c.game();
    if (handBelongsOut()) return "WINDOW";
    if (g != null && g.solo != null && g.solo.mode == Solo.Mode.CDG) return "COLUMN";
    String m = ViewOptions.handLayout();
    if (m.equals("AUTO")) return g != null && g.epic != null ? "BAND" : "COLUMN";
    return m;
  }
  /** Lays the screen out for the hand's place. BAND: the hand across the top under the side bars, with the card table
   *  at its right end; the battle log on the right with the commands panel at its foot, and when the log is in its own
   *  window the panel alone at the foot of that column. COLUMN: the hand down the left (as before). WINDOW: no hand on the screen. */
  void placeHands() {
    String mode = handMode() + (logWin != null ? "+L" : "");
    if (mode.equals(placed)) return;
    placed = mode;
    Game gm = c.game();
    // the band also holds the card table and buttons when the hand is in its window in an Epic battle, so the battlefield
    // keeps the whole width (the Epic board is limited by its width, not its height)
    boolean handOut = mode.startsWith("WINDOW"), bandMode = mode.startsWith("BAND") || (handOut && gm != null && gm.epic != null), logOut = logWin != null;
    if (!handOut) hand.horizontal = bandMode;
    table.k = bandMode ? (BAND_H - 8) / (double) CardTable.H : 1;
    table.setPreferredSize(new Dimension((int) Math.round(EAST_W * table.k), (int) Math.round(CardTable.H * table.k)));
    // the parts out of wherever they were
    for (JComponent k : new JComponent[] { table, tools, logDock, band }) if (k.getParent() != null) k.getParent().remove(k);
    if (!handOut && hand.getParent() != null) hand.getParent().remove(hand);
    north.remove(band); eastTop.removeAll(); east.removeAll(); bandRight.removeAll();
    remove(left); remove(right); remove(centreSlot);
    band.setPreferredSize(new Dimension(800, BAND_H));
    if (bandMode) {
      if (!handOut) band.add(hand, BorderLayout.CENTER);
      bandRight.add(table, BorderLayout.WEST);
      // the commands panel at the foot of the side column, under the battle log (core standard tools.underLog, v0.199.6;
      // Mark 30 Dec 2026: "It was great in the bottom right corner below the combat log"), also when the log is in a window
      // of its own: the column then holds the panel alone (the standard: "the panel stays at the foot of the side column")
      east.add(tools, BorderLayout.SOUTH);
      band.add(bandRight, BorderLayout.EAST);
      north.remove(sidesPanel); north.add(sidesPanel, BorderLayout.NORTH); north.add(band, BorderLayout.CENTER);
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false; add(right, BorderLayout.CENTER);
    } else {
      north.remove(sidesPanel); north.add(sidesPanel, BorderLayout.CENTER);
      eastTop.add(table, BorderLayout.NORTH); east.add(eastTop, BorderLayout.NORTH);
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      east.add(tools, BorderLayout.SOUTH);
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false;
      if (mode.startsWith("COLUMN")) { left.setLeftComponent(hand); left.setRightComponent(right); watchHandColumn(); placingHands = true; left.setDividerLocation(handColumnW()); add(left, BorderLayout.CENTER);
        // once laid out, the column at its width again: a split pane laid out while the hand was away (the band, the
        // window) can leave its divider at 0, hiding the hand (found by harness HandStripCheck after a window resize)
        SwingUtilities.invokeLater(() -> { validate(); if (left.getLeftComponent() == hand && left.getDividerLocation() < 20) { left.setDividerLocation(handColumnW()); validate(); } SwingUtilities.invokeLater(() -> placingHands = false); }); }
      else add(right, BorderLayout.CENTER);
    }
    revalidate(); repaint();
    if (right.getParent() != null) SwingUtilities.invokeLater(() -> {   // the side column back at its natural width
      if (right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); }
    });
  }
  /** The hand in a window of its own (the strip's button, or More…): core HandWin opens it, or brings it back. */
  void detachHand() { handCore().open(); }
  /** Escape: the hand's window opened or closed, never docked, never the Player Aids (core HandWin.escape, v0.230.0; Mark,
   *  1 Jan 2027, 11:17). One window holds whichever hand this screen shows (solo: the side to play's), so there is no
   *  other hand's window to close. */
  void escapeHand() { Game g = c.game(); ccue.ui.HandWin.escape(g == null || hand.handSide() == null ? null : handCore()); }
  static java.util.prefs.Preferences handPrefs() { return java.util.prefs.Preferences.userRoot().node("ccnepue/handWindow"); }

  // ---------------------------------------------------------------- the battle log: docked at the right, or a window of its own
  final JPanel logBox = new JPanel(new BorderLayout()), logDock = new JPanel(new BorderLayout());
  /** The battle log's own window while it is out (core LogWindow), else null. */
  public JDialog logWin;
  /** The battle log in a window of its own, or docked at the right (core LogWindow, v0.225.0; the ⧉ button on its
   *  heading): placed and sized as last time, kept on this computer (same place as before: ccnepue/logWindow). */
  ccue.ui.LogWindow logW;
  ccue.ui.LogWindow logW() {
    if (logW == null) logW = new ccue.ui.LogWindow(new ccue.ui.LogWindow.Host() {
      @Override public String t(String key, Object... args) { return I18n.t(key, args); }
      @Override public Component owner() { return GamePanel.this; }
      @Override public void moved() {
        logWin = logW.window();
        if (logWin != null) logWin.getRootPane().putClientProperty("ccnepue.keep", true);
        placeHands();
      }
    }, logBox, logDock, BorderLayout.CENTER, "ccnepue/logWindow");
    return logW;
  }
  JComponent logHeader() { return logW().header(PARCH, new Color(0x5a4a2a)); }
  void detachLog() { logW().detach(); }
  /** Back to the right of the screen (closing the window does the same). */
  void dockLog() { logW().dock(); }
  /** The game closed: close its windows without changing where the player keeps them. */
  public void closeWindows() {
    if (logW != null && logW.out()) logW.window().dispose();   // closed, still out for the next game
    if (handCore != null && handCore.isOpen()) { handCore.close(); handWin = null; placed = null; placeHands(); }
  }
  /** On showing a game: the log as the player left it (docked, or in its window). Closing the game closes the window. */
  void syncLogWindow() {
    if (!isShowing()) return;
    if (!logW().out() && logW().wasOut()) SwingUtilities.invokeLater(() -> { if (!logW().out() && isShowing()) detachLog(); });
  }

  public BoardCanvas board() { return board; }

  /** Solo and hot-seat: the battlefield turns for the side to play once every animation has finished, after a short pause. */
  static final int FLIP_PAUSE_MS = 900;
  private javax.swing.Timer flipTimer; private long idleSince;
  private void scheduleFlip() {
    if (flipTimer != null && flipTimer.isRunning()) return;
    idleSince = 0;
    flipTimer = new javax.swing.Timer(100, e -> {
      Game g = c.game();
      if (g == null || !c.isHotSeat()) { flipTimer.stop(); return; }
      if (board.busy()) { idleSince = 0; return; }
      long now = System.currentTimeMillis();
      if (idleSince == 0) { idleSince = now; return; }
      if (now - idleSince < FLIP_PAUSE_MS) return;
      flipTimer.stop();
      boolean want = g.active() == Side.TOP;
      if (board.flipped != want) { board.setFlipped(want); refresh(); }
    });
    flipTimer.start();
  }
  /** A turn of the battlefield is waiting for the animations to finish (the harness waits for it). */
  public boolean flipPending() { return flipTimer != null && flipTimer.isRunning(); }

  /** Rebuild everything from the engine state. */
  /**
   * Before the start, the same battle with its opening deal made on a copy, so the side bars show each side's Command
   * cards as the battle will begin (core OpeningCounts, v0.254.0; Mark, 2 Jan 2027: "same principle of using the
   * card/tokens icons to show starting counts ... apply to all C&C Modules"). Only the numbers are read from the copy,
   * never its cards. A game under way: itself. Neptune's side bars have no counters, only the hand.
   */
  Game opening(Game g) {
    return openingCounts.of(g, g.historySize() > 0, g.scenario, () -> { Game t = new Game(g.scenario, new Random()); t.start(); return t; });
  }
  private final ccue.ui.OpeningCounts<Game> openingCounts = new ccue.ui.OpeningCounts<>();
  public void refresh() {
    c.beforeRefresh();
    Game g = c.game();
    if (g == null) return;
    Sounds.update(g); board.animateNewRolls(); board.animateMoves();
    board.plays.update(g, c.replayingLog());   // the cards played land on the battlefield (core CardLanding)
    if (!tourShown && g.historySize() == 0 && c.tourWanted()) { tourShown = true; tourStep = 0; }   // set out for its tour, not yet started
    if (g.historySize() > 0 && wasSetOut) tourStep = -1;   // started (from the tour or not): the tour has done its job
    wasSetOut = g.historySize() == 0;
    syncLogWindow(); OffBoardWindow.refresh(this);
    placeHands();
    { Side hs = hand.handSide();   // the hand's window once the cards are dealt, by default (core HandWin.DEFAULT_OUT, v0.248.0); none while set out
      handCore().sync(g.historySize() > 0 && hs != null && !g.hand(hs).isEmpty(), ccue.ui.HandWin.DEFAULT_OUT); }
    { Decision nd = g.decision();   // a prompt that needs a card from this hand: a window the player closed opens again once (core v0.230.0, HandWin.cardNeeded)
      handCore().cardNeeded(nd != null && (nd.kind == Kind.PLAY_CARD || nd.kind == Kind.EPIC_PLAY) && nd.side == hand.handSide() && c.canActOn(nd) && !c.replayingLog()); }
    FilmRecorder fr = c.recorder();
    if (fr != null && fr.recording() && g.phase() == Game.Phase.OVER) { fr.stop(g.historySize()); flash(I18n.t("ui.film.over")); }   // the film ends with the game
    if (g.turn() != turnSeen) { turnSeen = g.turn(); board.trackTurn(); selectedCard = null; }
    // solo and hot-seat: the side to play always has its baseline at the bottom
    if (c.isHotSeat() && g.historySize() > 0 && board.flipped != (g.active() == Side.TOP)) scheduleFlip();
    if (g.historySize() < passPlaySeen) handOver().reset();   // pass and play: a new or loaded game is covered for the side to decide
    passPlaySeen = g.historySize();
    handOver().refresh();
    ccue.ui.CardManifest.refreshAll();   // a change of viewer (hand-over, side, seat) rebuilds the manifest at once (core v0.214.0)
    flip.setEnabled(c.isObserver());
    flip.setToolTipText(ccue.ui.Tip.wrap(I18n.t(c.isObserver() ? "ui.panel.flipTip" : "ui.panel.flipPlayers")));
    // the left-hand bar is the side whose baseline is at the bottom of the screen
    Side near = board.flipped ? Side.TOP : Side.BOTTOM;
    leftBar.set(g, near); rightBar.set(g, near.other());
    Decision dd = g.decision();
    Side deciding = g.phase() == Game.Phase.OVER || g.historySize() == 0 ? null : dd != null && dd.side != null ? dd.side : g.active();
    boolean lc = deciding != null && deciding != near, rc = deciding != null && deciding == near;
    if (lc != leftBar.compact || rc != rightBar.compact) { leftBar.compact = lc; rightBar.compact = rc; leftBar.getParent().revalidate(); leftBar.getParent().doLayout(); }
    sideButton.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.youArePlaying", c.sideLabel())));
    boolean revealed = g.lastStepRevealed();
    undoRedo.refresh(g.historySize(), lastStepText(g)); refreshReset(g); rulesOff.refresh();
    refreshPrompt();
    hand.repaint(); table.repaint(); board.repaint(); leftBar.repaint(); rightBar.repaint();
    appendLog(g);
    ccue.ui.BannerTrack.refreshAll();   // open banner tracks follow the game
    diceTray.update();
    c.afterRefresh();
  }

  /** A message in the prompt bar for a few seconds, without the error beep. */
  public void note(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 5000; if (c.game() != null) refreshPrompt(); }
  /** The host's header for the debug details (VASSAL: module, VASSAL, Java and OS versions). */
  public static java.util.function.Supplier<String> debugHeader = () -> "CCNep UE (stand-alone)";
  static final int DEBUG_LINES = 25;
  /** Debug details: what the module and the game are, the decision in hand, the last log lines and every action. */
  public static String debugText(Game g) {
    Decision d = g.decision();
    String dec = d == null ? null : d.kind + " for " + d.side + (d.msg != null ? " (" + d.msg.key + ")" : "") + "\n  options: " + d.options;
    List<Msg> lm = g.logMsgs(); List<String> last = new ArrayList<>();
    for (Msg x : lm.subList(Math.max(0, lm.size() - DEBUG_LINES), lm.size())) {
      String t; try { t = I18n.r(g, x); } catch (RuntimeException e) { t = x.key; }
      last.add(t.replaceAll("<[^>]+>", ""));
    }
    StringBuilder sb = new StringBuilder(debugHeader.get()).append("\n\n");
    sb.append("Scenario: ").append(g.scenario.code).append(" ").append(g.scenario.name).append("\n");
    sb.append("Options: ").append(new TreeSet<>(g.options())).append("\n");
    sb.append("Turn ").append(g.turn()).append(", ").append(g.active()).append(", phase ").append(g.phase()).append("\n");
    if (dec != null) sb.append("Decision: ").append(dec).append("\n");
    sb.append("\nLast ").append(last.size()).append(" log lines:\n");
    for (String l : last) sb.append("  ").append(l).append("\n");
    List<String> h = g.encodedHistory();
    sb.append("\nActions (").append(h.size()).append(", for replay):\n");
    for (String e : h) sb.append(e).append("\n");
    return sb.toString();
  }
  public static void copyDebug(Game g) { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debugText(g)), null); }
  void flash(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 4000; if (c.game() != null) refreshPrompt(); Toolkit.getDefaultToolkit().beep(); }

  /** The log shows which rolls and draws were secured once the game has any (online play, the dice service). */
  boolean logSecure;
  /** The last action's entries are highlighted; the tag of that highlight. */
  Object lastHighlight; int lastHistory = -1;
  static final javax.swing.text.Highlighter.HighlightPainter LAST = new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xffe9a8));
  /** Each log line's place in the pane: {offset, message index}. */
  final List<int[]> logSpans = new ArrayList<>();
  /** Shows battle log line i (the Dice record's rows): scrolled to and highlighted for a moment. */
  public void showLogLine(int i) {
    for (int k = 0; k < logSpans.size(); k++) {
      if (logSpans.get(k)[1] != i) continue;
      int from = logSpans.get(k)[0], to = k + 1 < logSpans.size() ? logSpans.get(k + 1)[0] : log.getDocument().getLength();
      if (logWin != null && !logWin.isVisible()) logWin.setVisible(true);
      try {
        java.awt.geom.Rectangle2D r = log.modelToView2D(from);
        if (r != null) log.scrollRectToVisible(r.getBounds());
        Object h = log.getHighlighter().addHighlight(from, Math.max(from, to - 1), new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xbfe0ff)));
        javax.swing.Timer t = new javax.swing.Timer(2500, e -> log.getHighlighter().removeHighlight(h)); t.setRepeats(false); t.start();
      } catch (BadLocationException ignored) { }
      return;
    }
  }
  /** The Dice record (core DiceRecord; standards "Dice record"): one row for every action that rolled or drew. */
  public void diceRecord() {
    Game g = c.game(); if (g == null) return;
    ccue.ui.DiceRecord.open(SwingUtilities.getWindowAncestor(this), DICE_KEY, I18n::t, () -> diceRows(c.game()), this::showLogLine, null);
  }
  static final String DICE_KEY = "ccnep.diceRecord";
  /** The Dice record's rows, from the history and the log, numbers used by undone actions as rows of their own. */
  static List<ccue.ui.DiceRecord.Row> diceRows(Game g) {
    List<ccue.ui.DiceRecord.Row> out = new ArrayList<>(); if (g == null) return out;
    List<Msg> lm = g.logMsgs();
    Map<Integer, List<Integer>> lines = new HashMap<>();
    for (int i = 0; i < lm.size(); i++) if (!lm.get(i).key.equals("log.turn")) lines.computeIfAbsent(g.logStep(i), k -> new ArrayList<>()).add(i);
    for (int step = 0; step < g.historySize(); step++) {
      char how = g.randomAt(step); if (how == ' ') continue;
      List<Integer> ls = lines.getOrDefault(step, Collections.emptyList());
      int line = ls.isEmpty() ? -1 : ls.get(0);
      StringBuilder what = new StringBuilder();
      for (int j : ls) if (g.logMark(j) != ' ' || hasDice(lm.get(j))) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0 && step == 0) what.append(I18n.t("ui.dice.deal"));
      if (what.length() == 0) for (int j : ls) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0) { what.append(I18n.t("ui.dice.hiddenDraw")); for (int i = 0; i < lm.size() && g.logStep(i) <= step; i++) if (g.logStep(i) >= 0) line = i; }
      int n = g.serviceNAt(step);
      ccue.ui.DiceRecord.Status st = how == 'L' ? ccue.ui.DiceRecord.Status.LOCAL : n > 0 ? ccue.ui.DiceRecord.Status.SERVICE : ccue.ui.DiceRecord.Status.BOTH;
      Side s = g.stepActor(step);
      out.add(new ccue.ui.DiceRecord.Row(n, n, line, st, s == null ? "" : I18n.side(g, s), g.stepIndex(step), what.toString()));
    }
    return ccue.ui.DiceRecord.withGaps(out, I18n::t);
  }
  static String plainLine(Game g, Msg m) { return I18n.r(g, m).replaceAll("[\u0001-\u0004]", ""); }
  void appendLog(Game g) {
    List<Msg> l = g.logMsgs();
    boolean sec = g.secureGame();
    if (l.size() < logShown || sec != logSecure) { log.setText(""); logShown = 0; logSecure = sec; lastHighlight = null; logSpans.clear(); }
    StyledDocument doc = log.getStyledDocument();
    int start = doc.getLength();
    for (int i = logShown; i < l.size(); i++) {
      Msg m = l.get(i);
      String k = m.key;
      logSpans.add(new int[] { doc.getLength(), i });
      try {
        if (k.equals("log.turn")) {   // the turn divider: a bar in the side's colour
          Side sd = LogIcons.arg(m, Side.class);
          SimpleAttributeSet bar = new SimpleAttributeSet();
          StyleConstants.setIcon(bar, new LogIcons.TurnBar(log, sd == null ? new Color(0x5a3e10) : board.sideColor(sd), I18n.r(g, m)));
          if (doc.getLength() > 0) doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          doc.insertString(doc.getLength(), " ", bar);
          doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          continue;
        }
        char mark = sec ? g.logMark(i) : ' ';
        if (mark != ' ') icon(doc, mark == 'S' ? SecureIcon.LOCK : SecureIcon.WARN);   // secured roll or draw (padlock) or not
        Icon act = LogIcons.action(g, m), unit = LogIcons.piece(g, m);
        if (act != null) icon(doc, act);
        if (unit != null && !k.equals("log.plays")) icon(doc, unit);
        SimpleAttributeSet a = new SimpleAttributeSet();
        if (k.startsWith("log.override")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0xb01010)); }
        else if (k.equals("log.banner") || k.equals("log.wins") || k.equals("log.draw")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x1a5a1a)); }
        else if (k.equals("log.eliminated") || k.equals("log.leaderEliminated")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x8a1a1a)); }
        else if (k.equals("log.plays") || k.equals("log.epicField") || k.equals("log.epicInspired") || k.equals("log.epicArmy")) StyleConstants.setBold(a, true);
        if (LogBands.significant(k)) StyleConstants.setBold(a, true);   // cards played, banners, losses: bold for good (CCN UE #183)
        if (hasDice(m)) {   // dice as die faces; the text between them as it is
          String[] parts = I18n.r(g, withDiceMarks(m)).split("\u0001", -1);
          for (int j2 = 0; j2 < parts.length; j2++) {
            if (j2 % 2 == 0) { doc.insertString(doc.getLength(), parts[j2], a); continue; }
            for (String f : parts[j2].split(",")) if (!f.isEmpty()) icon(doc, LogIcons.die(Face.valueOf(f)));
          }
          doc.insertString(doc.getLength(), "\n", a);
        } else doc.insertString(doc.getLength(), I18n.r(g, m) + "\n", a);
      } catch (BadLocationException ignored) { }
    }
    boolean added = l.size() > logShown;
    logShown = l.size();
    // the last action's entries stand out (a new action moves the highlight)
    if (added && g.historySize() != lastHistory) {
      if (lastHighlight != null) log.getHighlighter().removeHighlight(lastHighlight);
      try { lastHighlight = log.getHighlighter().addHighlight(start, doc.getLength(), LAST); } catch (BadLocationException e) { lastHighlight = null; }
      lastHistory = g.historySize();
    }
    log.setCaretPosition(doc.getLength());
    // what happened since your last action sits on a band that fades over your next action or two (CCN UE #183, as CCA
    // and CCM); until you have acted, and for observers, the last action stays highlighted as before
    Side viewer = LogBands.viewer(c, g);
    if (LogBands.hasActed(g, viewer)) { if (lastHighlight != null) { log.getHighlighter().removeHighlight(lastHighlight); lastHighlight = null; } logBands.apply(g, viewer, logSpans); }
    else logBands.apply(g, null, logSpans);
  }
  final LogBands logBands = new LogBands(log);
  static void icon(StyledDocument doc, Icon ic) throws BadLocationException {
    SimpleAttributeSet a = new SimpleAttributeSet(); StyleConstants.setIcon(a, ic);
    doc.insertString(doc.getLength(), " ", a);
  }
  static boolean hasDice(Object o) {
    if (o instanceof Msg.Dice) return !((Msg.Dice) o).faces.isEmpty();
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) if (hasDice(x)) return true; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) if (hasDice(x)) return true; }
    return false;
  }
  /** The message with each set of dice as \u0001FACE,FACE\u0001 (rendered as icons). */
  static Object withDiceMarks(Object o) {
    if (o instanceof Msg.Dice) { StringBuilder b = new StringBuilder("\u0001"); for (Face f : ((Msg.Dice) o).as(Face.class)) b.append(f.name()).append(','); return b.append('\u0001').toString(); }
    if (o instanceof Msg) { Msg m = (Msg) o; Object[] a = new Object[m.args.length]; for (int i = 0; i < a.length; i++) a[i] = withDiceMarks(m.args[i]); return new Msg(m.key, a); }
    if (o instanceof Msg.Join) { List<Object> l = new ArrayList<>(); for (Object x : ((Msg.Join) o).parts) l.add(withDiceMarks(x)); return Msg.join(l); }
    return o;
  }
  static Msg withDiceMarks(Msg m) { return (Msg) withDiceMarks((Object) m); }

  // ------------------------------------------------------------------ the scenario tour

  /** A new scenario set out: its tour may be shown again. */
  public void resetTour() { tourShown = false; tourStep = -1; }
  void startTour() { if (c.game() != null) { tourStep = 0; refresh(); } }

  /** The tour, made from the scenario itself: the battle and who moves first, each side's forces and hand, then each
   *  special rule. Each step: {hexes to highlight, text}. */
  List<String[]> tourSteps(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    String date = I18n.text().scenarioPart(sc, "date");
    String name = I18n.text().scenarioPart(sc, "name") + (date == null || date.isEmpty() ? "" : " — " + date);
    l.add(new String[] { "", I18n.t("ui.tour.overview", name, I18n.side(g, sc.first), sc.banners) });
    for (Side s : new Side[] { sc.first, sc.first.other() }) {
      int units = 0, leaders = 0; for (Piece p : g.pieces()) if (p.side == s && !p.gone) { if (p.isLeader()) leaders++; else units++; }
      String t = I18n.t("ui.tour.side", I18n.side(g, s), units, leaders, sc.cards.getOrDefault(s, 0));
      if (sc.commander.containsKey(s) && !sc.commander.get(s).isEmpty()) t += " " + I18n.t("ui.tour.commander", sc.commander.get(s));
      l.add(new String[] { "UNITS:" + s.name(), t });
    }
    if (sc.specialRules.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    for (int i = 0; i < sc.specialRules.size(); i++) {
      String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
      String spec = ruleTerrain(en);
      l.add(new String[] { spec, I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1))) });
    }
    return l;
  }

  /** The terrain a special rule speaks of, as tour tokens (as CCN UE 0.1.60: the rule's step lights that terrain). */
  static String ruleTerrain(String en) {
    StringBuilder b = new StringBuilder();
    String[][] words = { { "RIVER", "rivers?|streams?|fords?" }, { "T:HILL", "hills?|ridges?|heights?|islands?" }, { "T:SHOAL", "shoals?" }, { "T:FOREST", "forests?|woods?" },
        { "T:MARSH", "marsh(es)?|swamps?" }, { "T:CAMP", "camps?" }, { "T:CITY", "city|cities|towns?|walls?|gates?" },
        { "RAMPART", "ramparts?|fortified|fortifications?|ditch(es)?" }, { "T:SEA", "sea|coast|beach(es)?|lakes?|ocean" }, { "T:BRIDGE", "bridges?" } };
    for (String[] w : words) if (en.matches(".*\\b(" + w[1] + ")\\b.*")) b.append(w[0]).append(' ');
    return b.toString().trim();
  }
  static boolean terrainToken(String tok, Board.Terrain t) {
    switch (tok) {
      case "T:HILL": return t == Board.Terrain.HILL;
      case "T:SHOAL": return t == Board.Terrain.BROKEN;   // Neptune: an island is a hill hex, a shoal broken ground (terrain.HILL, terrain.BROKEN)
      case "T:FOREST": return t == Board.Terrain.FOREST;
      case "T:MARSH": return t == Board.Terrain.MARSH;
      case "T:CAMP": return t == Board.Terrain.CAMP;
      case "T:CITY": return t == Board.Terrain.CITY_WALL || t == Board.Terrain.CITY_GATE || t == Board.Terrain.BUILDINGS;
      case "T:SEA": return t == Board.Terrain.SEACOAST || t == Board.Terrain.WATER;
      case "T:BRIDGE": return t == Board.Terrain.BRIDGE;
      default: return false;
    }
  }
  /** Hexes highlighted by the current tour step. */
  public List<Board.Hex> tourHexes() {
    List<Board.Hex> l = new ArrayList<>();
    Game g = c.game(); if (g == null || tourStep < 0) return l;
    List<String[]> steps = tourSteps(g); if (tourStep >= steps.size()) return l;
    for (String tok : steps.get(tourStep)[0].split("\\s+")) {
      if (tok.equals("RIVER")) { for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if (t == Board.Terrain.RIVER || t == Board.Terrain.FORDABLE_RIVER || t == Board.Terrain.BRIDGE) l.add(h); } }
      else if (tok.startsWith("T:")) { for (Board.Hex h : g.board.allHexes()) if (terrainToken(tok, g.board.terrain(h)) && !l.contains(h)) l.add(h); }
      else if (tok.equals("RAMPART")) { for (Board.Hex h : g.board.allHexes()) if (g.board.hasRamparts(h) && !l.contains(h)) l.add(h); }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
    }
    return l;
  }

  // ------------------------------------------------------------------ prompt bar

  /** The answers on a row of their own under the question (core PromptWrap.fit said so). */
  boolean stacked;
  /** Wrap the prompt text to the room beside the answers, never under them (core PromptWrap, v0.259.0; Mark, 2 Jan 2027):
   *  beside them in two lines at most, else the answers go on a row of their own and the question takes the whole width. */
  void wrapPrompt() {
    String t = promptText.getText(); if (t == null) return;
    String inner = t.startsWith("<html>") ? t.replaceFirst("^<html>(<div[^>]*>)?", "").replaceFirst("(</div>)?</html>$", "") : t;
    int strip = prompt.getWidth() > 0 ? prompt.getWidth() - prompt.getInsets().left - prompt.getInsets().right : Math.max(600, getWidth() - 360);
    int full = strip - (promptTag.isVisible() ? promptTag.getPreferredSize().width : 0) - 3 * ccue.ui.PromptKit.GAP - 16;
    int aw = answers.getPreferredSize().width;
    boolean any = false; for (Component x : promptButtons.getComponents()) any |= x.isVisible(); for (Component x : fixed.getComponents()) any |= x.isVisible();
    ccue.ui.PromptWrap.Fit f = ccue.ui.PromptWrap.fit(promptText, inner, full - aw - ccue.ui.PromptKit.GAP, full, any, 2);
    if (f.stack != stacked) { stacked = f.stack; placeAnswers(); }
  }
  void donePrompt() { stepTag(); manualBadge(); bubbleUpdate(); fixButtons(); wrapPrompt(); prompt.revalidate(); prompt.repaint(); }
  /** The step's answers into their fixed places at the strip's end (core FixedButtons): a tour names its places
   *  (Back, Next, Start game / End tour); a question's places are its answers, kept while the same answers are asked
   *  again. A place with no button this step shows it greyed, so nothing slides. Buttons the bubble took stay there. */
  /** Every answer button in the strip now: the fixed places' and the rest (for F12, the harness and click tests). */
  public java.util.List<JButton> stripButtons() {
    java.util.List<JButton> l = new ArrayList<>();
    for (Component x : fixed.getComponents()) if (x instanceof JButton) l.add((JButton) x);
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton) l.add((JButton) x);
    return l;
  }
  /** Core's step-through check over the game's tour: every page in turn, then back to where it was; the places that moved
   *  (empty: none). */
  public java.util.List<String> tourMoved() {
    Game g = c.game(); if (g == null) return java.util.Collections.singletonList("no game");
    int n = tourSteps(g).size(), was = tourStep;
    java.util.List<Runnable> steps = new ArrayList<>();
    for (int i = 0; i < n; i++) { final int k = i; steps.add(() -> { tourStep = k; refreshPrompt(); }); }
    for (int i = n - 2; i >= 0; i--) { final int k = i; steps.add(() -> { tourStep = k; refreshPrompt(); }); }   // and back again
    java.util.List<String> out = ccue.ui.FixedButtons.moved(fixed, Math.max(fixed.getPreferredSize().width, fixed.getWidth()), steps);
    tourStep = was; refresh();
    return out;
  }
  /** Shows page {@code i} of the game's tour (-1 ends it); for the harness. */
  public void showTourStep(int i) { tourStep = i; refresh(); }
  /** The run of questions this step belongs to: named by its kind, never by its labels (core FixedButtons.answers). */
  String runName() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (g == null) return "none";
    if (g.historySize() == 0) return "ready";
    if (flashText != null) return "flash";
    return d == null ? "none" : "q:" + d.kind + ":" + d.side;
  }
  void fixButtons() {
    java.util.List<JButton> bs = new ArrayList<>();
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && ccue.ui.PromptKit.role((JButton) x) != null) bs.add((JButton) x);
    String[][] spec = fixedPlaces; String name = fixedName; fixedPlaces = null; fixedName = null;
    if (bs.isEmpty() && spec == null) { fixed.begin("none", answersLeft).done(); return; }
    for (JButton b : bs) promptButtons.remove(b);
    java.util.List<JButton> order = ccue.ui.ChoiceBubble.answerOrder(bs, answersLeft);   // back to the right-handed order (the way on last)
    if (spec != null) {
      fixed.begin(name, answersLeft);
      for (String[] pl : spec) fixed.place(pl[0], java.util.Arrays.copyOfRange(pl, 1, pl.length));
      for (JButton b : order) for (String[] pl : spec) if (java.util.Arrays.asList(pl).subList(1, pl.length).contains(ccue.ui.PromptKit.text(b))) fixed.put(pl[0], b);
    } else {
      String run = runName();
      // the Finish buttons keep one plain label (counts on the hover); core measures every role's look (v0.178.1)
      fixed.answers(run, answersLeft, order);   // places last for the whole run of this kind of question (core v0.174.0/v0.176.0)
    }
    fixed.done();
  }
  // ------------------------------------------------------------------ choices beside the unit (core ChoiceBubble, v0.140.0, as CCN UE #130)
  /** Decisions about one ship whose buttons go beside it on the battlefield (an option, Display, off by default); the
   *  strip keeps the sentence. */
  static final java.util.EnumSet<Kind> BUBBLE_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.IGNORE_FLAGS, Kind.BONUS_ATTACK, Kind.ADVANCE, Kind.LEADER_CHECK);
  final JPanel bubble = ccue.ui.ChoiceBubble.panel();
  Board.Hex bubbleHex;
  final ccue.ui.ChoiceBubble.Held held = new ccue.ui.ChoiceBubble.Held();
  void bubbleUpdate() {
    ccue.ui.ChoiceBubble.hide(bubble); bubbleHex = null;
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (!ViewOptions.on(ViewOptions.Opt.CHOICE_BUBBLE) || d == null || d.side == null || !c.canActOn(d) || !BUBBLE_KINDS.contains(d.kind) || tourStep >= 0 || flashText != null) { held.end(); return; }
    Board.Hex h = null;
    if (d.subject > 0) try { Piece p = g.piece(d.subject); if (p != null && !p.gone && p.hex != null) h = p.hex; } catch (RuntimeException e) { }
    if (h == null) for (Integer id : d.pieces) { try { Piece p = g.piece(id); if (p != null && !p.gone && p.hex != null) { h = p.hex; break; } } catch (RuntimeException e) { } }
    java.util.List<JButton> bs = new ArrayList<>();
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && ccue.ui.PromptKit.role((JButton) x) != null) bs.add((JButton) x);
    // the bubble's answers in fixed places for the run about this ship (core ChoiceBubble.Held, v0.174.0)
    if (h == null || !held.show(d.kind.name(), h, answersLeft, ccue.ui.ChoiceBubble.answerOrder(bs, answersLeft), bubble, board)) { held.end(); return; }
    bubbleHex = h;
    positionBubble();
  }
  /** Beside the ship, clear of it, inside the battlefield's window; after each paint, so it follows a zoom or a pan. */
  void positionBubble() {
    if (bubbleHex == null || bubble.getParent() != board) return;
    Dimension ps = bubble.getPreferredSize();
    java.awt.geom.Point2D cc = board.centre(bubbleHex);
    java.awt.geom.Point2D sc0 = board.toScreen(cc.getX(), cc.getY());
    double rr = BoardCanvas.R * board.scaleAt(cc);
    List<java.awt.geom.Point2D> keep = new ArrayList<>(); keep.add(sc0);
    Rectangle r = held.place(ps, sc0.getX(), sc0.getY(), rr, keep, board.getWidth(), board.getHeight());
    if (!r.equals(bubble.getBounds())) { bubble.setBounds(r); bubble.validate(); }
    if (board.getComponentZOrder(bubble) != 0) board.setComponentZOrder(bubble, 0);   // above a Command card landing on the battlefield
  }

  void refreshPrompt() {
    if (botBar != null) botBar.refresh();
    if (ccue.ui.RollPreview.up() && c.game().historySize() != board.previewAt) ccue.ui.RollPreview.close();   // the game moved on: the preview goes
    Game g = c.game(); Decision d = g.decision();
    promptButtons.removeAll();
    List<String[]> steps = tourSteps(g);
    if (tourStep >= 0 && tourStep < steps.size()) {
      int n = steps.size();
      fixedName = "tour"; fixedPlaces = new String[][] { { "back", I18n.t("ui.panel.tourBack") }, { "next", I18n.t("ui.panel.tourNext") }, { "end", I18n.t("ui.panel.startGame"), I18n.t("ui.panel.tourEnd") } };
      promptText.setText(I18n.t("ui.panel.tourStep", tourStep + 1, n, steps.get(tourStep)[1]));
      if (tourStep > 0) button(I18n.t("ui.panel.tourBack"), () -> { tourStep--; refresh(); }, false);
      if (tourStep < n - 1) button(I18n.t("ui.panel.tourNext"), () -> { tourStep++; refresh(); }, true);
      boolean notStarted = g.historySize() == 0;   // before the game: "Start game" on every page; during a game: back to it
      button(I18n.t(notStarted ? "ui.panel.startGame" : "ui.panel.tourEnd"), () -> { tourStep = -1; if (notStarted) c.startGame(); refresh(); }, tourStep == n - 1);
      promptButtons.add(toursOffTick(c::toursOff, c::setToursOff));
      donePrompt(); return;
    }
    if (g.historySize() == 0) {   // set out, not started: every scenario waits for "Start game"
      int nr = g.scenario.specialRules.size();
      promptText.setText(I18n.t("ui.panel.ready", I18n.text().scenarioPart(g.scenario, "name"), nr > 0 ? I18n.t("ui.panel.readyRules", nr) : I18n.t("ui.panel.readyNoRules")));
      if (nr > 0) button(I18n.t("ui.panel.battleNotes"), () -> BattleNotes.show(this, g), false);
      button(I18n.t("ui.panel.showTour"), () -> { tourStep = 0; refresh(); }, false);
      button(I18n.t("ui.panel.startGame"), () -> { c.startGame(); refresh(); }, true);
      donePrompt(); return;
    }
    if (d == null) { promptText.setText(" "); donePrompt(); return; }
    guideOnce(g);
    boolean mine = c.canActOn(d);
    String dp = d.msg != null ? I18n.r(g, d.msg) : d.prompt;
    String text = dp;
    if (flashText != null) text = "⚠ " + flashText;
    else if (!mine && d.kind != Kind.GAME_OVER) {
      text = "<html>" + I18n.t("ui.panel.waitingFor", I18n.side(g, d.side), dp.replaceFirst("^[^:：]*[:：]\\s*", ""));
      if (d.side != g.active()) text += "<br>" + I18n.t("ui.panel.theirChoice");
      text += "</html>";
    }
    promptText.setText(text);
    visitButton(g, d);
    // another player pointing: a note on the prompt bar whose click brings that window forward (core Pointer)
    for (java.util.Map.Entry<String, String> pe : ccue.ui.Pointer.pointing().entrySet()) {
      String k = pe.getValue(), where = I18n.has("ui.pointer.at." + k) ? I18n.t("ui.pointer.at." + k) : I18n.t("ui.pointer.at.other");
      String who = pe.getKey();
      button("\u261B " + I18n.t("ui.pointer.pointing", who, where), () -> ccue.ui.Pointer.bringForward(who), false);
    }
    if (mine) switch (d.kind) {
      case PLAY_CARD:
        if (flashText == null) promptText.setText(I18n.t("ui.panel.clickCard", dp));
        if (selectedCard == null) backAndReset();
        break;
      case EPIC_PLAY: {   // the sections are chosen on the card itself (HandBar.playButtons)
        if (flashText == null) promptText.setText(I18n.t(selectedCard != null ? "ui.panel.epicPickSection" : d.options.isEmpty() ? "ui.panel.clickCard" : "ui.panel.epicClickMore", dp));
        if (d.options.contains("DONE")) button(I18n.t("ui.panel.epicDone"), () -> { selectedCard = null; act(new Action(Action.Type.DECLINE)); }, selectedCard == null);
        if (d.options.contains("PASS")) button(I18n.t("ui.panel.epicPass"), () -> act(new Action(Action.Type.DECLINE)), true);
        break;
      }
      case EPIC_INITIATIVE:
        if (d.options.contains("ROLL")) { button(I18n.t("ui.panel.epicRoll"), () -> act(new Action(Action.Type.ROLL)), true); button(I18n.t("ui.panel.epicSkip"), () -> act(new Action(Action.Type.DECLINE)), false); }
        else if (d.canDecline) button(I18n.t("ui.panel.epicNoOrder"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case EPIC_ALLOT:
        button(I18n.t("ui.panel.epicAllot"), () -> allotDialog(g, d), true);
        break;
      case EPIC_KEEP:
        for (Card cd : new LinkedHashSet<>(d.cards)) button(I18n.t("ui.panel.po3Keep", I18n.card(cd)), () -> act(new Action(Action.Type.CHOOSE_CARD, cd.name())), false);
        break;
      case ORDER: {
        if (c.canFinish(d)) button(I18n.t("ui.panel.doneOrdering"), () -> act(new Action(Action.Type.ORDERS_DONE)), true);   // its colour and hover: donePrompt
        else readyButton(g, d);
        Set<String> called = new HashSet<>();
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null && r.reserve != null && called.add(r.reserve)) button(I18n.t("ui.panel.callReserve", r.reserve), () -> act(new Action(Action.Type.ORDER, String.valueOf(id))), false); }
        backAndReset();
        break;
      }
      case MOVE:
        if (board.selected != null && flashText == null) promptText.setText(I18n.t("ui.panel.moveHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) button(I18n.t("ui.panel.finishMovement"), () -> { board.selected = null; act(new Action(Action.Type.MOVES_DONE)); }, true).setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.finishMovementTip")));
        else readyButton(g, d);
        if (d.canDecline) button(I18n.t("ui.panel.halt"), () -> { board.selected = null; act(new Action(Action.Type.DECLINE)); }, false);   // after a Diekplus
        if (board.selected != null && g.canExit(g.piece(board.selected))) { int id = board.selected; ccue.ui.UnitMenu.forUnit(button(I18n.t("ui.panel.exit"), () -> { board.selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), "OFF")); }, false)); }
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null) button(I18n.t("ui.panel.enter", I18n.piece(g, r)), () -> { board.selected = id; board.repaint(); refresh(); }, false); }
        backAndReset();
        break;
      case COMBAT:
        if (board.selected != null && flashText == null) promptText.setText(I18n.t("ui.panel.combatHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) button(I18n.t(g.combatOverDraws() ? "ui.panel.endTurnDraw" : "ui.panel.finishCombat"), () -> { board.selected = null; act(new Action(Action.Type.COMBAT_DONE)); }, true);   // no ship can battle and the press draws: named for that
        else readyButton(g, d);
        backAndReset();
        break;
      case RESPOND: {
        if (d.options.size() == 1 && (d.options.contains("READY") || d.options.contains("SEEN"))) {   // Confirmed rolls: Ready / Seen, always asked (hot seat too)
          String o = d.options.get(0); button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), true);
          break;
        }
        if (d.options.contains("BACK")) {   // Battle Back or Decline (core v0.209.3; Mark: "an important tactical decision"), at every play level
          button(respondLabel("BACK"), () -> act(new Action(Action.Type.RESPOND, "BACK")), ccue.ui.PromptKit.Role.GO, null);
          button(respondLabel("NO_BACK"), () -> act(new Action(Action.Type.RESPOND, "NO_BACK")), ccue.ui.PromptKit.Role.COSTLY, null).setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.respond.NO_BACKTip")));
          break;
        }
        // solo: the side not on turn plays a First Strike it holds by chance (one roll per decision), if chosen
        boolean solo = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
        boolean hideFs = false;
        if (solo && g.solo == null && d.options.contains("ARCHERS") && ViewOptions.on(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE)) {
          int key = g.historySize();
          if (fsRolledAt != key) { fsRolledAt = key; fsPlay = new java.util.Random().nextInt(2) == 0; }
          if (fsPlay) { flash(I18n.t("ui.panel.soloFirstStrike")); SwingUtilities.invokeLater(() -> act(new Action(Action.Type.RESPOND, "ARCHERS"))); return; }
          hideFs = true; fsHiddenAt = g.historySize();
        }
        // nothing to decide but what is hidden (core v0.202.2, "Reactions: asked only when there is a real choice"; Mark, 31 Dec
        // 2026: "just follow the memoir 44 pattern"): the engine only pauses while a copy of Archers or Reinforced Rams could
        // still be in this hand; with "Only ask when I hold a reaction card" on, a player who holds none stands at once, no delay,
        // and a player who holds one is always asked. Solo answers at once.
        boolean onlyHidden = true; for (String o : d.options) if (!o.equals("STAND") && !o.equals("ARCHERS") && !o.equals("RRAMS")) onlyHidden = false;
        boolean holds = d.options.contains("ARCHERS") || d.options.contains("RRAMS");
        // against the computer or in solo, a hand with no card that can answer is never asked, whatever the setting: the
        // setting and its tick are for human opponents only (core standards row "Reactions: asked only when there is a real
        // choice", point 4)
        boolean noHuman = solo || c.botSteps() != null;
        boolean skip = onlyHidden && !holds && (noHuman || onlyAskHolding);
        if ((solo && d.options.size() == 1) || skip) {
          int key = g.historySize();
          if (autoStandAt != key) { autoStandAt = key; SwingUtilities.invokeLater(() -> { if (c.game().historySize() == key) act(new Action(Action.Type.RESPOND, "STAND")); }); }
          break;
        }
        for (String o : d.options) if (!(hideFs && o.equals("ARCHERS"))) button(respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o)), o.equals("STAND"));
        if (!noHuman && (onlyHidden || holds)) {   // the setting, as a tick on the reaction prompt too (human opponents only)
          JCheckBox t = new JCheckBox(I18n.t("ui.reactions.onlyAsk"), onlyAskHolding);
          t.setOpaque(false); t.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.reactions.onlyAskTip")));
          t.addActionListener(ev -> setOnlyAskHolding(t.isSelected(), true));
          promptButtons.add(t);
        }
        break;
      }
      case SOLO_FLIP:
        for (String o : d.options) button(I18n.t("ui.panel.soloFlip", o), () -> act(new Action(Action.Type.CHOOSE_CARD, o)), false);
        break;
      case SOLO_KEEP:
        for (Card cd : d.cards) button(I18n.t("ui.panel.po3Keep", I18n.card(cd)), () -> act(new Action(Action.Type.CHOOSE_CARD, cd.name())), false);
        break;
      case IGNORE_FLAGS:
        for (int i = d.least; i <= d.max; i++) { final int n = i; button(i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))), i == d.max).putClientProperty(ccue.ui.FixedButtons.ID, "ignore " + n); }   // one place per count: "1 flag"/"2 flags" change words
        break;
      case LEADER_RETREAT:
        if (d.options.contains("OFF")) button(I18n.t("ui.panel.retreatOff"), () -> act(new Action(Action.Type.LEADER_RETREAT, "OFF")), false);
        break;
      case ADVANCE:
        if (d.hexes.size() == 1) button(I18n.t("ui.panel.advance"), () -> act(new Action(Action.Type.ADVANCE, d.hexes.get(0).toString())), true);
        button(I18n.t("ui.panel.stay"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case BONUS_ATTACK:
        button(I18n.t("ui.panel.noBonusAttack"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case SELECT_PIECE:
        if (d.canDecline) button(I18n.t("ui.panel.done"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case END_TURN:   // End turn before the draw (core PlayFlow.askEndTurn): Back can still take back the last step
        button(I18n.t("ui.panel.endTurnDraw"), () -> { board.selected = null; act(new Action(Action.Type.DECLINE)); }, true);
        break;
      case LEADER_CHECK:   // waits so both players see it; rolled by the other side (or the solo player), also by a click on the leader
        button(I18n.t("ui.panel.rollLeaderCheck"), () -> act(new Action(Action.Type.ROLL)), true);
        break;
      default:
    }
    if (d.kind == Kind.GAME_OVER && !c.isObserver()) {   // a tournament game: its result as the tournament's forum asks for it (as Medieval)
      String post = Tournaments.forumPost(g);
      if (post != null) {
        JButton[] cp = new JButton[1];
        cp[0] = button(I18n.t("ui.tourn.copyPost"), () -> {
          java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(post), null);
          ccue.ui.PromptKit.setText(cp[0], I18n.t("ui.tourn.copiedShort")); cp[0].setToolTipText(I18n.t("ui.tourn.copied"));
        }, false);
        cp[0].setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tourn.copyPostTip")));
      }
    }
    donePrompt();
  }
  /** Team play: the Overall Commander logs his one visit this turn (not under historical command). */
  void visitButton(Game g, Decision d) {
    if (!CommandersGuide.applies(g) || CommandersGuide.historical(g) || g.phase() == Game.Phase.OVER) return;
    Side s = g.active();
    if (!c.canSeeHand(s) || g.visitedThisTurn(s) || d == null || d.side != s) return;
    if (d.kind != Kind.EPIC_PLAY && d.kind != Kind.ORDER && d.kind != Kind.EPIC_ALLOT && d.kind != Kind.EPIC_INITIATIVE) return;
    JButton b = button(I18n.t("ui.panel.visit"), () -> {
      int n = Seats.players(g); java.util.List<String> labels = new ArrayList<>(); java.util.List<Character> pos = new ArrayList<>();
      for (char p : Seats.positions(n).toCharArray()) if (p != 'O') { pos.add(p); labels.add(I18n.t("ui.seat." + p)); }
      Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.panel.visitAsk"), I18n.t("ui.panel.visit"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
      if (pick == null) return;
      act(new Action(Action.Type.NOTE, "VISIT", s.name(), String.valueOf(pos.get(labels.indexOf(pick.toString())))));
    }, false);
    b.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.visitTip")));
  }
  int autoStandAt = -1;
  /** The step at which the solo choice left Archers' button out (a click on the card then plays nothing). */
  int fsHiddenAt = -1;
  /** F8: hold the clocks or start them again (told to the table); a game without clocks says so. */
  void holdClocks() {
    Game g = c.game(); if (g == null) return;
    if (c.clockText(g.active()) == null) { flash(I18n.t("ui.clock.none")); return; }
    c.toggleClocks(); leftBar.repaint(); rightBar.repaint();
  }
  /** "Only ask when I hold a reaction card" (Settings and the reaction prompt's tick; off by default, core v0.202.2). */
  static volatile boolean onlyAskHolding;
  /** Saves the setting (the module's Settings entry), set by the module. */
  public static java.util.function.Consumer<Boolean> onlyAskSave;
  public static void setOnlyAskHolding(boolean on, boolean save) { onlyAskHolding = on; if (save && onlyAskSave != null) onlyAskSave.accept(on); }
  /** Team play, once a game: the Commander's Guide opens by itself. */
  String guideShownFor;
  void guideOnce(Game g) {
    if (!CommandersGuide.applies(g) || g.historySize() == 0) return;
    String key = g.scenario.code + "|" + g.encodedHistory().get(0);
    if (key.equals(guideShownFor) || java.awt.GraphicsEnvironment.isHeadless()) return;
    guideShownFor = key;
    SwingUtilities.invokeLater(() -> CommandersGuide.show(this, c));
  }
  /** Team play: a Field General reports he has finished (logged for everyone; the Overall Commander ends the step). */
  void readyButton(Game g, Decision d) {
    char pos = c.position(d.side);
    if (pos == 0 || pos == 'O') return;
    button(I18n.t("ui.panel.seatReady"), () -> act(new Action(Action.Type.NOTE, "READY", d.side.name(), String.valueOf(pos))), true).setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.seatReadyTip")));
  }
  /** Team play: the Overall Commander shares an Army Command's orders among his Field Generals. */
  void allotDialog(Game g, Decision d) {
    JSpinner[] sp = new JSpinner[3]; int each = d.max / 3, extra = d.max % 3;
    JPanel p = new JPanel(new GridLayout(4, 2, 6, 4));
    p.add(new JLabel(I18n.t("ui.panel.epicAllotTotal", d.max))); p.add(new JLabel(""));
    String[] secs = { "L", "C", "R" };
    for (int i = 0; i < 3; i++) {
      sp[i] = new JSpinner(new SpinnerNumberModel(each + (i == 1 ? extra : 0), 0, d.max, 1));
      p.add(new JLabel(I18n.t("epic.short." + secs[i]))); p.add(sp[i]);
    }
    int ok = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.panel.epicAllot"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    act(new Action(Action.Type.ALLOT, String.valueOf(sp[0].getValue()), String.valueOf(sp[1].getValue()), String.valueOf(sp[2].getValue())));
  }
  /** Epic: a prompt button's text for one way of playing a card ("F:LC", "F:L:I", "F:R:C0", "A", "A:C0"). */
  static String epicPlayLabel(Game g, Card c, String play) {
    String[] f = play.split(":");
    if (f[0].equals("A")) {
      if (f.length > 1) return I18n.t("ui.panel.epicCounterArmy", I18n.card(g.epic.lastIssues.get(g.active().other()).get(Integer.parseInt(f[1].substring(1))).eff.mirrored()));
      return I18n.t("ui.panel.epicArmy", I18n.card(c), g.hand(g.active()).size());
    }
    String secs = I18n.t("epic.short." + f[1]);
    if (f.length > 2 && f[2].equals("I")) return I18n.t("ui.panel.epicInspired", secs);
    if (f.length > 2 && f[2].startsWith("C")) return I18n.t("ui.panel.epicCounter", I18n.card(g.epic.lastIssues.get(g.active().other()).get(Integer.parseInt(f[2].substring(1))).eff.mirrored()), secs);
    return I18n.t("ui.panel.epicIssue", secs);
  }
  static String respondLabel(String o) {
    return I18n.has("ui.panel.respond." + o) ? I18n.t("ui.panel.respond." + o) : o;
  }
  /** A prompt button (core v0.67.0 PromptKit): the step's main way on is Go; Cancel, Back, Stay, Skip and Pass are Decline;
   *  the rest are Optional. The row is laid out Go, Decline/Costly, Optional once the prompt is built ({@link #donePrompt}). */
  JButton button(String s, Runnable r, boolean primary) {
    return button(s, r, primary ? ccue.ui.PromptKit.Role.GO : declines().contains(s) ? ccue.ui.PromptKit.Role.DECLINE : ccue.ui.PromptKit.Role.OPTIONAL, null);
  }
  JButton button(String s, Runnable r, ccue.ui.PromptKit.Role role, Icon icon) {
    JButton b = ccue.ui.PromptKit.button(s, role, icon, r);
    promptButtons.add(b);
    return b;
  }
  static final String[] DECLINE_KEYS = { "ui.chooser.cancel", "ui.panel.tourBack", "ui.panel.epicClear", "ui.panel.epicPass", "ui.panel.epicSkip",
      "ui.panel.epicNoOrder", "ui.panel.dsCancel", "ui.panel.passTurn", "ui.panel.skipCard",
      "ui.panel.stay", "ui.panel.retreatStop", "ui.panel.noBonusAttack", "ui.panel.firstConcede", "ui.panel.retreatInFull",
      "ui.panel.halt" };
  private java.util.Set<String> declines;
  java.util.Set<String> declines() {
    if (declines == null) { declines = new java.util.HashSet<>(); for (String k : DECLINE_KEYS) if (I18n.has(k)) declines.add(I18n.t(k)); }
    return declines;
  }
  /** Go first, then Decline and Costly, Optional last; and the tag before the sentence (core standard "The step tag"). */
  /** A question waits for the board to finish showing what came before it (the gold edge then follows). */
  boolean askLater;
  void stepTag() {
    java.util.List<JButton> bs = new ArrayList<>(); java.util.List<Component> rest = new ArrayList<>();
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && ccue.ui.PromptKit.role((JButton) x) != null) bs.add((JButton) x); else rest.add(x);
    if (!bs.isEmpty()) { promptButtons.removeAll(); for (JButton b : ccue.ui.ChoiceBubble.answerOrder(ccue.ui.PromptKit.ordered(bs), answersLeft)) promptButtons.add(b); for (Component x : rest) promptButtons.add(x); }
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (g == null || d == null || g.historySize() == 0 || tourStep >= 0 || d.kind == Kind.GAME_OVER || flashText != null || c.isObserver()) { promptTag.set(null, null, null); attention.waiting(null); return; }
    ccue.ui.PromptAttention.gameStarted("CCNep", Integer.toHexString(String.valueOf(g.firstAction()).hashCode()));
    if (!c.canActOn(d)) { promptTag.set(ccue.ui.PromptKit.Step.WAITING, I18n.t("ui.tag.waiting"), null); attention.waiting(null); return; }
    boolean choice = d.side != g.active();
    for (JButton b : bs) choice |= ccue.ui.PromptKit.role(b) == ccue.ui.PromptKit.Role.DECLINE;
    ccue.ui.PromptKit.Step st = choice ? ccue.ui.PromptKit.Step.CHOICE : ccue.ui.PromptKit.Step.MOVE;
    boolean both = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
    if (both) promptTag.set(st, I18n.t(choice ? "ui.tag.sideChoice" : "ui.tag.sideMove", I18n.side(g, d.side)), board.sideColor(d.side));
    else promptTag.set(st, I18n.t(choice ? "ui.tag.yourChoice" : "ui.tag.yourMove"), null);
    // the gold edge: a question for this screen once the board has shown what came before it; a new turn passed over
    // from the other player counts too, but not one's own next step
    Object ask = null;
    boolean asks = ASK_KINDS.contains(d.kind) || (d.kind == Kind.PLAY_CARD && !both);
    askLater = asks && board.busy();   // shown once the board has caught up (the 400 ms timer)
    if (asks && !askLater) ask = g.historySize() + ":" + d.kind + ":" + d.side;
    attention.waiting(ask);
    // the finish button says what is given up while ships can still act (core "End turn says what is left", core EndTurnCue
    // through PromptKit's roles: red with "!" while ships can still act, how many on the hover; green with a tick when none can)
    if (d.kind == Kind.ORDER && c.canAct(d.side)) {   // the same for Done ordering (Mark, 30 Dec 2026: "same for ordering buttons")
      int ordered = 0; for (Piece p : g.pieces()) if ((p.ordered || p.detached) && p.side == d.side && !p.gone) ordered++;
      int more = d.max == 0 ? 0 : d.max < 0 ? d.pieces.size() : Math.min(d.max, d.pieces.size());
      String fin = I18n.t("ui.panel.doneOrdering");
      for (JButton b : bs) if (fin.equals(ccue.ui.PromptKit.text(b))) {
        ccue.ui.PromptKit.setRole(b, more > 0 ? ccue.ui.PromptKit.Role.COSTLY : ccue.ui.PromptKit.Role.GO, more == 0);
        String tip = I18n.t("ui.panel.orderedTip", ordered) + (more > 0 ? " " + I18n.t("ui.panel.stillOrderTip", more) : "") + " " + I18n.t("ui.panel.doneOrderingTip");
        b.setToolTipText(ccue.ui.Tip.wrap(tip));
      }
    }
    if ((d.kind == Kind.MOVE || d.kind == Kind.COMBAT) && c.canAct(d.side)) {
      int left = 0;
      for (Integer id : d.pieces) { Piece p = g.piece(id); if (p != null && !p.gone && !p.isLeader() && (d.kind == Kind.MOVE ? p.moved == 0 : !p.battled)) left++; }
      String fin = I18n.t(d.kind == Kind.MOVE ? "ui.panel.finishMovement" : "ui.panel.finishCombat");
      for (JButton b : bs) if (fin.equals(ccue.ui.PromptKit.text(b))) {
        // Mark, 30 Dec 2026 (all games): the label stays plain; "N can still move / battle" goes on the hover
        String tip = d.kind == Kind.MOVE ? I18n.t("ui.panel.finishMovementTip") : null;
        if (left > 0) {
          ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.COSTLY, false);
          String still = I18n.t(d.kind == Kind.MOVE ? "ui.panel.stillMoveTip" : "ui.panel.stillBattleTip", left);
          tip = tip == null ? still : still + " " + tip;
        } else ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.GO, true);
        b.setToolTipText(tip == null ? null : ccue.ui.Tip.wrap(tip));
      }
    }
    // the tag names the step's owner, so the sentence no longer starts with the side's name
    String t = promptText.getText(), side = I18n.side(g, d.side);
    if (t != null && t.startsWith(side + ": ")) promptText.setText(t.substring(side.length() + 2));
  }
  /** Every tour card's "Don't show these in future games" (core standards "Tours: Don't show these in future games", as
   *  CCA): ticked, tours are off from the next game; this one goes on as it is. */
  public static JCheckBox toursOffTick(java.util.function.BooleanSupplier off, java.util.function.Consumer<Boolean> set) {
    JCheckBox t = new JCheckBox(I18n.t("ui.tour.offTick"), off.getAsBoolean());
    t.setName("ui.tour.offTick"); t.setOpaque(false); t.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tour.offTickTip")));
    t.addActionListener(e -> set.accept(t.isSelected()));
    return t;
  }
  /** The last step's first log line in the player's language, for Back's hover. */
  static String lastStepText(Game g) {
    List<String> l = g.log();
    return l.isEmpty() ? "–" : l.get(l.size() - 1).replaceAll("<[^>]+>", "").trim();
  }
  /** Each step's phase key for Reset: its turn and the phase it was taken in. */
  static Object stepKey(Game g, int i) { return g.stepTurn(i) + ":" + g.stepPhase(i); }
  int resetTarget(Game g) {
    int n = g.historySize();
    return PhaseReset.target(n, i -> stepKey(g, i), g.turn() + ":" + g.phase(), PhaseReset.floor(n, g::stepRevealed, g::stepCorrection));
  }
  void refreshReset(Game g) {
    int n = g.historySize(), t = resetTarget(g);
    boolean on = t < n && c.canUndo() && tourStep < 0 && g.phase() != Game.Phase.OVER;
    String why = c.undoWhyNot();
    String tip = on ? I18n.t(PhaseReset.previous(n, i -> stepKey(g, i), g.turn() + ":" + g.phase()) ? "ui.reset.prevTip" : t > PhaseReset.phaseStart(n, i -> stepKey(g, i), g.turn() + ":" + g.phase()) ? "ui.reset.partTip" : "ui.reset.tip")
        : n <= 1 ? I18n.t("ui.reset.none") : why != null && !why.isEmpty() ? why : I18n.t("ui.reset.limit");
    reset.setEnabled(on);
    reset.setToolTipText(ccue.ui.UndoRedo.tip(I18n.t("ui.reset.name"), tip, I18n.t("ui.reset.rule")));
  }
  /** Reset then ◀ Back in the prompt strip while ordering, moving, battling or choosing a card (core BackReset, v0.180.0;
   *  Mark, 30 Dec 2026, "back-reset. approved."), in place of the "Un-order <ship>" buttons: a second click on a ship
   *  while ordering still takes its order back. Greyed, with the reason, after dice, a card draw or the other side's
   *  answer. */
  void backAndReset() {
    if (c.game() == null) return;
    ccue.ui.BackReset.add(backHost, (k, a) -> I18n.has(k) ? I18n.t(k, a) : null,
        (label, run) -> button(label, () -> { board.selected = null; run.run(); }, ccue.ui.PromptKit.Role.DECLINE, null), this::refresh);
  }
  final ccue.ui.BackReset.Host backHost = new ccue.ui.BackReset.Host() {
    Game g() { return c.game(); }
    public int size() { return g() == null ? 0 : g().historySize(); }
    public Object stepKey(int i) { return GamePanel.stepKey(g(), i); }
    public Object nowKey() { return g().turn() + ":" + g().phase(); }
    public boolean revealed(int i) { return g().stepRevealed(i); }
    public boolean fixed(int i) { return g().stepCorrection(i); }
    public boolean canUndo() { return c.canUndo() && tourStep < 0; }
    public void undo() { c.requestUndo(); }
    public String undoWhyNot() { return c.undoWhyNot(); }
  };
  /** Reset: Back, step by step, to where this phase (or the one just finished) began. */
  void resetPhase() {
    Game g = c.game(); if (g == null) return;
    PhaseReset.undoTo(resetTarget(g), () -> c.game() == null ? 0 : c.game().historySize(), c::canUndo, c::requestUndo);
    refresh();
  }
  void act(Action a) {
    try { c.act(a); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }

  // ------------------------------------------------------------------ overrides

  /** An umpire override with the player's reason (logged; a connected opponent is asked to agree). */
  void overrideWithReason(String op, String... args) {
    String reason = JOptionPane.showInputDialog(this, I18n.t("ui.panel.overrideReason"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
    if (reason == null || reason.trim().isEmpty()) return;
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add(reason.trim());
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, a.toArray(new String[0]))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  /**
   * More › Hand corrections (core PlayFlow.correction, v0.143.0; standard "Hand corrections", as CCN #167): a card drawn
   * into either hand, or one discarded from it at random, logged. In a competitive game (touch move) online against a
   * person, the opponent is asked first; solo, hot-seat and friendly games make it at once.
   */
  void handCorrection() {
    Game g = c.game(); if (g == null || g.historySize() == 0) return;
    Object[] opts = { I18n.t("ui.correct.draw", I18n.side(g, Side.TOP)), I18n.t("ui.correct.discard", I18n.side(g, Side.TOP)), I18n.t("ui.correct.draw", I18n.side(g, Side.BOTTOM)), I18n.t("ui.correct.discard", I18n.side(g, Side.BOTTOM)) };
    Object o = JOptionPane.showInputDialog(this, I18n.t("ui.correct.ask"), I18n.t("ui.correct.menu"), JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (o == null) return;
    int i = Arrays.asList(opts).indexOf(o);
    Side s = i < 2 ? Side.TOP : Side.BOTTOM;
    Action a = new Action(Action.Type.OVERRIDE, i % 2 == 0 ? "DRAW" : "DISCARD", s.name());
    try {
      if (ccue.engine.PlayFlow.correction(g.touchMove(), c.opponentPresent()) == ccue.engine.PlayFlow.Correction.OPPONENT_APPROVES) c.requestOverride(a);
      else act(a);
    } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); }
    refresh();
  }
  // ---------------------------------------------------------------- the Manual level (as CCA UE #32 / CCN UE #282)
  /** The prompt starts with "[Manual]" (or "[Side: Manual]") while a side plays in Manual. */
  void manualBadge() {
    Game g = c.game(); if (g == null || !g.anyManual() || flashText != null) return;
    StringBuilder b = new StringBuilder(); boolean sup = false;
    for (Side s : Side.values()) sup |= g.supervised(s);
    if (g.allManual()) b.append('[').append(I18n.t("ui.manual.badgeAll")).append(sup ? " · " + I18n.t("ui.manual.supervised") : "").append("] ");
    else for (Side s : Side.values()) if (g.manual(s)) b.append('[').append(I18n.t("ui.manual.badge", I18n.side(g, s))).append(g.supervised(s) ? " · " + I18n.t("ui.manual.supervised") : "").append("] ");
    String t = promptText.getText() == null ? "" : promptText.getText();
    promptText.setText(t.startsWith("<html>") ? "<html><b style='color:#c02a22'>" + BattleNotes.esc(b.toString()) + "</b>" + t.substring(6) : "<html><b style='color:#c02a22'>" + BattleNotes.esc(b.toString()) + "</b>" + BattleNotes.esc(t) + "</html>");
  }
  /** The sides this player holds. */
  List<Side> mySides() { List<Side> l = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && c.canSeeHand(sd)) l.add(sd); return l; }
  /**
   * More… › Manual: Play in Manual… (with the reason; online the other player agrees) puts the whole table in Manual, its
   * moves then made by hand, each logged as a correction; Back to the rules (the return check, then one OK); the tools:
   * Off the battlefield…, dice, cards and Victory Banners by hand. On the battlefield: drag a ship, right-click it for
   * hits, orders, Move to… and Attack…, or click it (order, then attack, then cancel).
   */
  JMenu manualMenu(Game g) {
    JMenu mm = new JMenu(I18n.t(g.anyManual() ? "ui.manual.tools" : "ui.manual.menu"));
    List<Side> mine = mySides();
    if (!g.anyManual()) {
      if (!mine.isEmpty()) { JMenuItem pi = item(I18n.t("ui.manual.playInAll"), this::playInManual); pi.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.manual.playInTip"))); mm.add(pi); }
      else { JMenuItem none = new JMenuItem(I18n.t("ui.manual.noSide")); none.setEnabled(false); mm.add(none); }
      return mm;
    }
    JMenuItem back = item(I18n.t("ui.manual.backPlain"), this::offerRulesBack); back.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.manual.backPlainTip"))); back.setEnabled(canTurnRulesOn(g)); mm.add(back);
    mm.addSeparator();
    JCheckBoxMenuItem ob = new JCheckBoxMenuItem(I18n.t("ui.rulesOff.offBoard"), OffBoardWindow.isOpen());
    ob.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.rulesOff.offBoardTip"))); ob.addActionListener(ev -> OffBoardWindow.toggle(this)); mm.add(ob);
    Side ms = null; for (Side s : Side.values()) if (c.canCorrect(s)) { ms = s; break; }
    final Side tool = ms;
    mm.addSeparator();
    JMenuItem roll = item(I18n.t("ui.manual.rollDice"), () -> { Integer n = askDice(null, null); if (n != null) act(manualAction("ROLL", String.valueOf(n))); });
    roll.setEnabled(tool != null); mm.add(roll);
    for (Side s : Side.values()) {   // a hand stays its own player's
      if (!c.canCorrect(s) || g.hiddenHands()) continue;
      String sn = I18n.side(g, s);
      mm.add(item(I18n.t("ui.manual.drawFor", sn), () -> act(manualAction("DRAWC", s.name()))));
      mm.add(item(I18n.t("ui.manual.takeDiscardFor", sn), () -> {
        List<Card> d = new ArrayList<>(new LinkedHashSet<>(g.discardPile())); if (d.isEmpty()) { flash(I18n.t("ui.manual.noDiscards")); return; }
        Object[] names = d.stream().map(I18n::card).toArray();
        Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.manual.takeDiscardFor", sn), I18n.t("ui.manual.menu"), JOptionPane.QUESTION_MESSAGE, null, names, names[0]);
        if (pick != null) act(manualAction("TAKEDISC", s.name(), d.get(Arrays.asList(names).indexOf(pick)).name()));
      }));
      JMenu dc = new JMenu(I18n.t("ui.manual.discardFor", sn));
      for (Card cd : new LinkedHashSet<>(g.hand(s))) dc.add(item(I18n.card(cd), () -> act(manualAction("DISCARDC", s.name(), cd.name()))));
      dc.setEnabled(dc.getItemCount() > 0); mm.add(dc);
    }
    mm.addSeparator();
    for (Side s : Side.values()) {
      JMenuItem plus = item(I18n.t("ui.manual.bannerPlus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(g.banners(s) + 1))));
      JMenuItem minus = item(I18n.t("ui.manual.bannerMinus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) - 1)))));
      plus.setEnabled(tool != null); minus.setEnabled(tool != null && g.banners(s) > 0); mm.add(plus); mm.add(minus);
    }
    return mm;
  }
  static Action manualAction(String op, String... args) { List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual"); return new Action(Action.Type.OVERRIDE, a.toArray(new String[0])); }
  static JMenuItem item(String t, Runnable r) { JMenuItem i = new JMenuItem(t); i.addActionListener(e -> r.run()); return i; }
  /** How many dice (1–16): the rules' count offered first when there is one. */
  Integer askDice(Integer byRules, String why) {
    SpinnerNumberModel sm = new SpinnerNumberModel(byRules == null || byRules < 1 ? 1 : Math.min(16, byRules), 1, 16, 1);
    JPanel p = new JPanel(new BorderLayout(6, 6));
    if (why != null) p.add(new JLabel("<html><body style='width:300px'>" + why + "</body></html>"), BorderLayout.NORTH);
    p.add(new JLabel(I18n.t("ui.manual.howMany")), BorderLayout.WEST); p.add(new JSpinner(sm), BorderLayout.CENTER);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.rollDice"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    return k == JOptionPane.OK_OPTION ? (Integer) sm.getValue() : null;
  }
  /** Combat by hand: the dice the rules give, Roll N dice (through the module's dice), then the hits and flags counted
   *  against the target, with Apply hits and the Leader check; Cancel rolls nothing. */
  void manualCombat(Piece a, Piece t) {
    Game g = c.game(); int n = g.diceByRules(a, t);
    String why = I18n.t("ui.manual.combatHead", BattleNotes.esc(I18n.piece(g, a)), BattleNotes.esc(I18n.piece(g, t)), n);
    Integer k = askDice(n, why);
    if (k == null) { note(I18n.t("ui.manual.noBattle")); return; }
    int before = g.rolls.size();
    act(manualAction("ROLL", String.valueOf(k), String.valueOf(a.id), String.valueOf(t.id)));
    SwingUtilities.invokeLater(() -> manualResult(a.id, t.id, before, 0));
  }
  void manualResult(int att, int tgt, int before, int tries) {
    Game g = c.game(); if (g == null) return;
    if (g.rolls.size() <= before) { if (tries < 60) { javax.swing.Timer w = new javax.swing.Timer(400, e -> manualResult(att, tgt, before, tries + 1)); w.setRepeats(false); w.start(); } return; }   // online: the dice come back shortly
    Game.Roll r = g.rolls.get(g.rolls.size() - 1); Piece t = g.piece(tgt);
    List<Object> opts = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();
    if (r.hits > 0 && !t.gone) { opts.add(I18n.t("ui.manual.applyHits", r.hits)); runs.add(() -> act(t.isLeader() || r.hits >= t.blocks ? manualAction("REMOVE", String.valueOf(t.id)) : manualAction("BLOCKS", String.valueOf(t.id), String.valueOf(t.blocks - r.hits)))); }
    opts.add(I18n.t("ui.module.close")); runs.add(() -> { });
    String msg = I18n.t("ui.manual.result", r.hits, r.flags) + (r.flags > 0 ? " " + I18n.t("ui.manual.flagsDrag") : "");
    int k = JOptionPane.showOptionDialog(this, msg, I18n.t("ui.manual.combat"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts.toArray(), opts.get(0));
    if (k >= 0) runs.get(k).run();
  }
  /**
   * The commands panel's Turn rules off… button (core RulesOffButton, v0.225.0): rules on, it asks to play in Manual (the
   * reason; online the other player agrees); while the other player is asked, "Waiting for …" and a click takes the
   * request back; in Manual, "Turn rules on…" pulses and offers the way back to the rules. Manual's tools stay in More….
   */
  final ccue.ui.RulesOffButton rulesOff = new ccue.ui.RulesOffButton(new ccue.ui.RulesOffButton.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public ccue.ui.RulesOffButton.State state() {
      Game g = c == null ? null : c.game();
      if (g != null && g.anyManual()) return ccue.ui.RulesOffButton.State.OFF;
      return c != null && c.overrideAsked("MANUAL") != null ? ccue.ui.RulesOffButton.State.ASKED : ccue.ui.RulesOffButton.State.ON;
    }
    @Override public boolean usable() { Game g = c == null ? null : c.game(); return g != null && g.historySize() > 0 && g.phase() != Game.Phase.OVER && !c.isObserver() && !mySides().isEmpty(); }
    @Override public String other() { String n = c == null ? null : c.overrideAsked("MANUAL"); return n == null ? "" : n; }
    @Override public void press(ccue.ui.RulesOffButton.State from) {
      switch (from) { case ON: playInManual(); break; case ASKED: c.withdrawOverride("MANUAL"); break; default: offerRulesBack(); }
      refresh();
    }
  });
  /** Play in Manual…: the reason (and Supervised); online the other player is asked to agree. */
  void playInManual() {
    JTextField why = new JTextField(30); JCheckBox sup = new JCheckBox(I18n.t("ui.manual.supervisedTick"));
    sup.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.manual.supervisedTip")));
    JPanel p = new JPanel(new BorderLayout(4, 6)); p.add(new JLabel("<html><body style='width:340px'>" + I18n.t("ui.manual.whyAll") + "</body></html>"), BorderLayout.NORTH); p.add(why, BorderLayout.CENTER); p.add(sup, BorderLayout.SOUTH);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.menu"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION || why.getText().trim().isEmpty()) return;
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", sup.isSelected() ? "2" : "1", why.getText().trim().replace('|', '/'))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  /** May this player turn the rules back on now? */
  boolean canTurnRulesOn(Game g) { return g != null && g.phase() != Game.Phase.OVER && g.anyManual() && !mySides().isEmpty(); }
  /** Back to the rules (also a click on the Rules OFF strip): what to put right first (Manual stays on), then one OK or
   *  Cancel, saying where play goes on: as it stands, or, with a battle left half-fought, from the start of the turn. */
  void offerRulesBack() {
    Game g = c.game(); if (!canTurnRulesOn(g)) return;
    List<Msg> bad = new ArrayList<>(); for (Side s : Side.values()) if (g.manual(s)) bad.addAll(g.returnCheck(s));
    if (!bad.isEmpty()) {
      StringBuilder b = new StringBuilder("<html><body style='width:380px'>" + I18n.t("ui.manual.putRight") + "<ul>");
      for (Msg m : bad) b.append("<li>").append(BattleNotes.esc(I18n.r(g, m))).append("</li>");
      JOptionPane.showMessageDialog(this, b.append("</ul></body></html>").toString(), I18n.t("ui.manual.backTitle"), JOptionPane.WARNING_MESSAGE); return;
    }
    boolean half = g.halfFought();
    String text = half ? I18n.t("ui.manual.rulesOnTurn", I18n.side(g, g.active())) : I18n.t("ui.manual.rulesOn");
    int k = JOptionPane.showConfirmDialog(this, "<html><body style='width:340px'>" + text + "</body></html>", I18n.t("ui.manual.backTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION) return;
    String at = half ? "TURN:" + g.active().name() : "STAND";
    if (g.allManual()) act(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "0", "-", at));
    else for (Side s : Side.values()) if (g.manual(s)) act(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-", at));   // one side alone in Manual
    refresh();
  }
  void bannerOverride() {
    Game g = c.game(); if (g == null || g.historySize() == 0) return;
    Object[] opts = { I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.BOTTOM)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.BOTTOM)) };
    Object o = JOptionPane.showInputDialog(this, I18n.t("ui.panel.adjustBanners"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (o == null) return;
    int i = Arrays.asList(opts).indexOf(o);
    Side s = i < 2 ? Side.TOP : Side.BOTTOM;
    overrideWithReason("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) + (i % 2 == 0 ? 1 : -1))));
  }
  void concede() {
    Game g = c.game(); if (g == null || g.historySize() == 0 || g.phase() == Game.Phase.OVER) return;
    Side s = c.viewSide();
    if (!c.canAct(s) || !c.canSeeHand(s)) return;   // team play: the Overall Commander concedes
    int ok = JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.concedeConfirm", I18n.side(g, s)), I18n.t("ui.panel.concede"), JOptionPane.YES_NO_OPTION);
    if (ok == JOptionPane.YES_OPTION) act(new Action(Action.Type.CONCEDE, s.name()));
  }

  // ------------------------------------------------------------------ status strip

  /** One side's part of the strip: its Victory Banner block, army and commander, player, phase and Victory Banners. */
  final class StatusBar extends JComponent {
    static final int H = 50;
    Game g; Side s; boolean compact;
    /** Laid out right to left (emblem at the right edge); the banners still fill left to right. */
    boolean mirror;
    /** Where the Victory Banners are drawn: a click there opens the banner track. */
    final Rectangle vbArea = new Rectangle();
    /** Where this bar's clock is drawn (a click pauses or resumes both clocks), or null. */
    Rectangle clockArea;
    /** Where the hand icon with its card count is drawn, or null. */
    Rectangle cardArea;
    /** The objectives' icons as painted, and their hovers. */
    final java.util.List<Rectangle> objRects = new ArrayList<>(); final java.util.List<String> objTips = new ArrayList<>();
    StatusBar() {
      setPreferredSize(new Dimension(400, H));
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {   // show (or stop showing) this side's hand
          if (g == null) return;
          if (clockArea != null && clockArea.contains(e.getPoint())) { c.toggleClocks(); leftBar.repaint(); rightBar.repaint(); return; }   // Pause / Resume
          if (vbArea.contains(e.getPoint())) { NepBannerTrack.toggle(StatusBar.this, GamePanel.this, s); return; }   // the banner track (core v0.124.0)
          // the hand icon with its card count: the hand's window again, if it is closed or minimised (core v0.230.0 HandWin.open;
          // Mark, 1 Jan 2027, 11:12), showing this side's hand
          if (cardArea != null && cardArea.contains(e.getPoint()) && handCore != null && handCore.away()) { pinnedHand = s; pinnedTurn = g.turn(); handCore.open(); hand.repaint(); return; }
          if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turn(); }
          hand.repaint();
        }
      });
    }
    void set(Game g, Side s) { this.g = g; this.s = s; repaint(); }
    @Override protected void paintComponent(Graphics g0) {
      if (g == null || c.game() == null) return;
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      Color sc = board.sideColor(s);
      boolean active = g.active() == s && g.phase() != Game.Phase.OVER && g.historySize() > 0;
      gr.setPaint(new GradientPaint(0, 0, compact ? sc.darker().darker() : sc.darker(), 0, getHeight(), compact ? sc.darker() : sc));
      gr.fillRect(0, 0, getWidth(), getHeight());
      if (!compact && active) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(3f)); gr.drawRect(1, 1, getWidth() - 3, getHeight() - 3); }
      gr.setColor(new Color(0, 0, 0, 90)); gr.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
      BufferedImage emb = BoardCanvas.sideEmblem(g, s);
      int pw = compact ? 30 : 38;
      int x = mirror ? getWidth() - 8 - pw : 8;
      if (emb != null) gr.drawImage(emb, x, (H - pw) / 2, pw, pw, null);
      int textEdge = mirror ? x - 9 : x + pw + 9;
      Font nameF = new Font("Serif", Font.BOLD, compact ? 14 : 18), subF = new Font("SansSerif", Font.PLAIN, compact ? 10 : 12);
      String cmd = g.scenario.commander.get(s);
      String name = I18n.side(g, s) + (cmd != null && !cmd.trim().isEmpty() && !cmd.equalsIgnoreCase("unknown") ? " — " + cmd : "");
      String pl = c.playerName(s);
      String clock = c.clockText(s);   // the side's thinking time (online games): after the player, before the state
      String clockShown = clock == null ? null : c.clocksPaused() ? I18n.t("ui.clock.paused", clock) : clock;
      String pre = (pl != null ? pl + " · " : "");
      String sub = pre + (clockShown != null ? clockShown + " · " : "") + (active ? I18n.t("ui.panel.toPlay", phaseText(g)) : g.historySize() == 0 ? (g.scenario.first == s ? I18n.t("ui.panel.movesFirst") : "") : I18n.t("ui.panel.waiting"));
      int need = g.bannersNeeded(s), have = g.banners(s);
      int iw = compact ? 18 : 24, ih = iw, step0 = iw + (compact ? 2 : 4);
      int markers = Math.min(need, 12) * step0 + 20;
      int nameMax = Math.max(60, (mirror ? textEdge : getWidth() - textEdge) - markers);
      final String fullName = name, fullSub = sub;
      // never cut off (core "Wrap, never truncate"; as CCA UE's side bars): the commander gives way first, then the
      // player's name (both stay in the hover)
      Font nf = fit(gr, nameF, name, nameMax, compact ? 11 : 13);
      if (gr.getFontMetrics(nf).stringWidth(name) > nameMax) { name = I18n.side(g, s); nf = fit(gr, nameF, name, nameMax, 9); }
      String shown = name;
      subF = fit(gr, subF, sub, nameMax, compact ? 9 : 10);
      if (gr.getFontMetrics(subF).stringWidth(sub) > nameMax && pl != null && sub.startsWith(pl + " · ")) { sub = sub.substring(pl.length() + 3); subF = fit(gr, subF, sub, nameMax, 8); }
      String subShown = sub;
      int nw = gr.getFontMetrics(nf).stringWidth(shown), sw = gr.getFontMetrics(subF).stringWidth(subShown), textW = Math.max(nw, sw);
      gr.setFont(nf); gr.setColor(Color.WHITE); gr.drawString(shown, mirror ? textEdge - nw : textEdge, compact ? 22 : 24);
      gr.setFont(subF); gr.setColor(new Color(255, 255, 255, 215)); gr.drawString(subShown, mirror ? textEdge - sw : textEdge, compact ? 38 : 42);
      clockArea = null;
      if (clockShown != null) {
        int ci = subShown.indexOf(clockShown);
        if (ci >= 0) {
          FontMetrics sfm = gr.getFontMetrics(subF);
          int cx = (mirror ? textEdge - sw : textEdge) + sfm.stringWidth(subShown.substring(0, ci)), cw = sfm.stringWidth(clockShown), base = compact ? 38 : 42;
          clockArea = new Rectangle(cx - 3, base - sfm.getAscent() - 2, cw + 6, sfm.getHeight() + 4);
          if (c.clocksPaused()) { gr.setColor(new Color(255, 255, 255, 120)); gr.drawRoundRect(clockArea.x, clockArea.y, clockArea.width, clockArea.height, 6, 6); }
        }
      }
      // Victory Banners: a slot for each banner needed, filled with the army's banner block as they are won
      int gap = compact ? 12 : 20;
      int avail = mirror ? textEdge - textW - gap - 8 : getWidth() - (textEdge + textW + gap) - 8;
      int slots = need, step = need == 0 ? step0 : Math.min(step0, avail / Math.max(1, need));
      if (step < iw / 2 + 2) { slots = have; step = have == 0 ? step0 : Math.min(step0, avail / Math.max(1, have)); }
      int bx = mirror ? 8 : textEdge + textW + gap;
      if (mirror) bx = Math.max(8, textEdge - textW - gap - Math.max(slots * step - (step - iw), 0));
      int by = compact ? 21 : 19;
      Font lab = new Font("SansSerif", Font.BOLD, compact ? 9 : 10);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      String bl = compact ? have + " / " + need : I18n.t("ui.panel.victoryBanners", have, need);
      if (gr.getFontMetrics().stringWidth(bl) > Math.max(40, avail)) { bl = have + " / " + need; }   // the short form, never cut
      gr.drawString(bl, bx, compact ? 15 : 13);
      // the side's objectives beside its banners (core ObjectiveIcons, standard "Objective icons on the side bars", as CCA
      // UE): a hex in the army's tint with the objective's terrain, the hourglass for a banner held only while the hexes
      // are, the count of hexes on its tag; grey while it scores nothing now; a hover for each
      objRects.clear(); objTips.clear();
      {
        java.util.List<Object[]> objs = objectives(g, s);   // {tile, temporary, tag, now, tip}
        int os = ih, oStep = os + 5, used = Math.max(gr.getFontMetrics().stringWidth(bl), slots * step), room = avail - used - 8;
        java.util.List<Object[]> fitted = ccue.ui.ObjectiveIcons.fit(objs, o -> oStep, o -> (Integer) o[3] > 0, Math.max(0, room));
        int ox0 = mirror ? bx - 8 - fitted.size() * oStep : bx + used + 8;
        for (int i = 0; i < fitted.size(); i++) {
          Object[] o = fitted.get(i); int ox = ox0 + i * oStep;
          Color oBack = (Integer) o[3] > 0 || !(Boolean) o[1] ? ccue.ui.ObjectiveIcons.tint(board.sideColor(s)) : new Color(150, 150, 150);
          ccue.ui.ObjectiveIcons.paint(gr, ox, by, os, (BufferedImage) o[0], oBack, (Boolean) o[1], (String) o[2], 1f);
          objRects.add(new Rectangle(ox, by, os, os)); objTips.add((String) o[4]);
        }
      }
      // the hand as a card back with its number (core CountIcons, standard "Side bar counts as icons", as CCN UE)
      int handN = opening(g).handShown(s);   // before the start: the opening deal (core OpeningCounts)
      java.util.List<ccue.ui.CountIcons.Count> counts = java.util.Collections.singletonList(new ccue.ui.CountIcons.Count("cmd", handN, I18n.t("ui.panel.cnt.cmd", handN), true, Art.get("Command_card_back.png"), null, null, null));
      int cx0 = bx + gr.getFontMetrics().stringWidth(bl) + (compact ? 8 : 12);
      cardArea = null;
      if (cx0 + ccue.ui.CountIcons.width(gr, counts, compact) < (mirror ? textEdge - textW - 4 : getWidth() - 6)) ccue.ui.CountIcons.paint(gr, counts, cx0, compact ? 15 : 13, compact, (r, k) -> cardArea = r);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      vbArea.setBounds(bx - 4, 0, Math.max(gr.getFontMetrics().stringWidth(bl), slots * step) + 8, getHeight());
      for (int i = 0; i < slots; i++) {
        int px = bx + i * step;
        if (i < have && emb != null) gr.drawImage(emb, px, by, iw, ih, null);
        else { gr.setColor(new Color(255, 255, 255, 80)); gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] { 3, 3 }, 0)); gr.drawRect(px, by, Math.min(iw - 1, step - 3), ih - 1); }
      }
      StringBuilder tip = new StringBuilder("<html><b>").append(BattleNotes.esc(fullName)).append("</b><br>").append(BattleNotes.esc(fullSub)).append("<br>").append(I18n.t("ui.panel.victoryBanners", have, need));
      tip.append("<br>").append(I18n.t("ui.panel.cnt.cmd", handN));
      if (clock != null) tip.append("<br>").append(BattleNotes.esc(c.clocksPaused() ? I18n.t("ui.clock.tipPaused", clock, c.clocksPausedBy() == null ? "" : c.clocksPausedBy()) : I18n.t("ui.clock.tip", clock)));
      for (Msg m : g.bannerLog(s)) tip.append("<br>• ").append(BattleNotes.esc(I18n.r(g, m)));
      setToolTipText(tip.append("<br><i>").append(I18n.t("ui.panel.clickArmy")).append("; ").append(I18n.t("ui.track.click")).append("</i></html>").toString());
      gr.dispose();
    }
    @Override public String getToolTipText(MouseEvent e) {
      for (int i = 0; i < objRects.size() && i < objTips.size(); i++) if (objRects.get(i).contains(e.getPoint())) return "<html>" + objTips.get(i) + "</html>";
      return super.getToolTipText(e);
    }
    Font fit(Graphics2D gr, Font f, String t, int w, float min) {
      while (gr.getFontMetrics(f).stringWidth(t) > w && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
      return f;
    }
  }
  /** A side's objectives for the bar: {tile, temporary, tag, now, hover} each, in the scenario's order (as CCA UE). Held
   *  hexes (hold:) give a banner only while held (temporary); camp raids and exits for good. An exit by a side's edge
   *  (Actium: ships carrying an admiral leaving by the enemy's edge) has no one hex: a plain hex in the army's tint. */
  static java.util.List<Object[]> objectives(Game g, Side s) {
    java.util.List<Object[]> out = new ArrayList<>(); Scenario sc = g.scenario;
    java.util.function.Function<String, String> t = I18n::t;
    for (Scenario.Hold h : sc.holds) {
      Set<ccnepue.engine.Board.Hex> hx = holdHexes(g, h);
      if (h.side != s || hx.isEmpty()) continue;
      int now = 0; for (ccnepue.engine.Board.Hex x : hx) { Piece u = g.unitAt(x); if (u != null && u.side == s) now++; }
      ccnepue.engine.Board.Hex first = hx.iterator().next();
      String tag = ccue.ui.ObjectiveIcons.tag(false, hx.size() > 1, false, hx.size());
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), true, tag, now, ccue.ui.ObjectiveIcons.tip(place, false, true, now, t, n -> I18n.t("ui.panel.objNow", n)) });
    }
    for (Scenario.CampRaid c : sc.campRaids) {
      if (c.side != s || c.hexes.isEmpty()) continue;
      int now = 0; for (ccnepue.engine.Board.Hex x : c.hexes) { Piece u = g.unitAt(x); if (u != null && u.side == s) now++; }
      ccnepue.engine.Board.Hex first = c.hexes.iterator().next();
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), false, ccue.ui.ObjectiveIcons.tag(false, c.hexes.size() > 1 && c.min <= 1, c.min > 1, c.hexes.size()), now, "<b>" + place + "</b>: " + I18n.t("ui.panel.objTipPerm") });
    }
    for (Scenario.Exit e : sc.exits) {
      if (e.side != s) continue;
      if (e.hexes.isEmpty()) { out.add(new Object[] { null, false, null, 1, I18n.t("ui.panel.objTipPerm") }); continue; }
      ccnepue.engine.Board.Hex first = e.hexes.iterator().next();
      String place = BattleNotes.esc(I18n.cap(I18n.describe(g, first)));
      out.add(new Object[] { objTile(g, first), false, null, 1, "<b>" + place + "</b>: " + I18n.t("ui.panel.objTipPerm") });
    }
    return out;
  }
  /** A hold's hexes: its own, or every hex of its terrain. */
  static Set<ccnepue.engine.Board.Hex> holdHexes(Game g, Scenario.Hold h) {
    if (!h.hexes.isEmpty() || h.terrain == null) return h.hexes;
    Set<ccnepue.engine.Board.Hex> out = new LinkedHashSet<>(); for (ccnepue.engine.Board.Hex x : g.board.allHexes()) if (g.board.terrain(x) == h.terrain) out.add(x); return out;
  }
  static BufferedImage objTile(Game g, ccnepue.engine.Board.Hex h) { String f = BoardCanvas.tileFor(g.board.terrain(h)); return f == null ? null : Art.get(f); }
  /** A card as core HandOrder sees it: a Section card for one section (with its orders), one for several, or a Tactic card. */
  static ccue.engine.HandOrder.Card handCard(Card c) {
    String name = I18n.card(c);
    if (c.group != Card.Group.SECTION) return ccue.engine.HandOrder.Card.tactic(name);
    Board.Flank f = c.namedFlank();
    if (f == null) return ccue.engine.HandOrder.Card.multi(name);
    ccue.engine.HandOrder.Section sec = f == Board.Flank.LEFT ? ccue.engine.HandOrder.Section.LEFT : f == Board.Flank.CENTER ? ccue.engine.HandOrder.Section.CENTER : ccue.engine.HandOrder.Section.RIGHT;
    return ccue.engine.HandOrder.Card.section(sec, c.orders(f), name);
  }
  public static String phaseText(Game g) {
    switch (g.phase()) { case CARD: case ORDER: case MOVE: case COMBAT: case MOVE2: case END: return I18n.t("ui.panel.phase." + g.phase().name()); default: return ""; }
  }

  // ------------------------------------------------------------------ hand

  public final class HandBar extends JComponent {
    final List<Rectangle> rects = new ArrayList<>(); final List<Card> cards = new ArrayList<>();
    /** Each drawn card's place in the hand (the column draws from the bottom up). */
    final List<Integer> handIdx = new ArrayList<>();
    /** CDG display: the slot (0-4) and face of each drawn card; Power of Three: face only. */
    final List<Integer> slotOf = new ArrayList<>(); final List<Boolean> upOf = new ArrayList<>();
    static final int CW = 62, CH = 91, W = 84, ZOOM_W = 280, GAP = 4;
    /** Card size (as CCN UE and CCSB UE, Mark 4 Nov 2026): the cards grow as the column is widened by its divider, up to
     *  the zoomed size (then hovering no longer zooms them), or until the whole hand would no longer fit with a small gap
     *  between cards; never smaller than the standard size (a long hand then overlaps as before). Set at each paint. */
    int cw = CW, ch = CH;
    /** Lying across (the band at the top, or a wide hand window) instead of down a column. */
    boolean horizontal;
    int w() { return Math.max(W, getWidth()); }
    void size(int H, int n) {
      if (!horizontal) {   // down a column: Napoleonics' card size (core CardSizes, v0.179.0): seven cards overlapped to their titles fit
        cw = ccue.ui.CardSizes.columnCardW(w(), H, CW, CH, 2.3, 6 + 42 + 6); ch = cw * CH / CW;
        return;
      }
      int byWidth = Math.min(ZOOM_W, w() - 22);
      int avail = H - 6 - 42 - 6 - Math.max(0, n - 1) * GAP;
      int byHeight = (int) (avail / (double) Math.max(1, n) * CW / CH);
      cw = Math.max(CW, Math.min(byWidth, byHeight)); ch = cw * CH / CW;
    }
    boolean zoomed() { return cw >= ZOOM_W; }
    HandBar() {
      setPreferredSize(new Dimension(W, 600));
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          if (!ccue.ui.CardZoom.enlarge(cw)) { Magnifier.hide(); return; }   // Enlarge cards on hover: Automatic / Always / Never (core v0.205.0)
          int i = hit(e.getPoint());
          if (i < 0) { Magnifier.hide(); return; }
          Card cd = cards.get(i);
          if (i < upOf.size() ? !upOf.get(i) : !faceUp(handSide(), cd)) { Magnifier.hide(); return; }
          BufferedImage im = CardFaces.image(cd); if (im == null) return;
          Rectangle r = rects.get(i); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
          Magnifier.show(HandBar.this, "hand" + i + cd, Magnifier.card(im, ZOOM_W), horizontal ? new Point(p.x, p.y + r.height + 8) : new Point(p.x + w(), Math.max(0, p.y - 120)));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) { press(e.getPoint(), e.getClickCount()); }
      });
      setToolTipText("");   // the play buttons' hover text
    }
    /**
     * A click in the hand (core standard "Playing a card from the hand", Mark, 12 Nov 2026): a card that can be played only
     * one way is played at once; one with a choice shows small buttons along its bottom edge, one for each way (the
     * section or sections, Army, Inspired, Counter-Attack's copy), clear of the card's text. A button plays the card
     * that way; a click anywhere else, on the card or off it, puts the card back.
     */
    void press(Point pt, int clickCount) {
      Magnifier.hide();
      Game g = c.game(); if (g == null) return; Decision d = g.decision();
      if (strip != null && handCore().click(pt, strip.button)) return;   // the detach button (core HandWin: opens the window or brings it back)
      for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(pt) && selectedCard != null) {
        Card cd = selectedCard; selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name(), (String) b[1])); return;
      }
      int i = hit(pt);
      if (i < 0) { if (selectedCard != null) { selectedCard = null; refresh(); } return; }
      if (d == null || !c.canActOn(d)) return;
      Card cd = cards.get(i);
      int at = i < handIdx.size() ? handIdx.get(i) : i;
      if (cd == selectedCard && at == selectedAt) { selectedCard = null; refresh(); return; }   // the card again (not a button): back in the hand
      if (d.kind == Kind.SOLO_FLIP && d.side == handSide() && i < slotOf.size() && slotOf.get(i) >= 0) {
        String sl = String.valueOf(Solo.SLOTS.charAt(slotOf.get(i)));
        if (d.options.contains(sl) && !upOf.get(i)) act(new Action(Action.Type.CHOOSE_CARD, sl));
        return;
      }
      if (d.kind == Kind.SOLO_KEEP && d.side == handSide()) { if (d.cards.contains(cd)) act(new Action(Action.Type.CHOOSE_CARD, cd.name())); return; }
      if (g.solo != null && g.solo.mode == Solo.Mode.CDG && i < upOf.size() && !upOf.get(i)) return;   // a face-down card
      if (d.kind == Kind.EPIC_PLAY && d.side == handSide()) {
        if (!d.cards.contains(cd)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
        List<String> ps = g.epic.plays(g, cd);
        if (ps.size() == 1) { selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name(), ps.get(0))); }
        else { selectedCard = cd; selectedAt = at; refresh(); }
        return;
      }
      if (d.kind == Kind.EPIC_KEEP && d.side == handSide()) return;
      if (d.kind == Kind.RESPOND && d.side == handSide()) {   // a reaction card plays with one click while its button shows (core v0.206.0)
        String o = cd == Card.ARCHERS ? "ARCHERS" : cd == Card.REINFORCED_RAMS ? "RRAMS" : null;
        if (o != null && d.options.contains(o) && !(o.equals("ARCHERS") && fsHiddenAt == g.historySize())) act(new Action(Action.Type.RESPOND, o));
        return;
      }
      if (d.kind == Kind.PLAY_CARD && d.side == handSide()) {
        if (!d.cards.contains(cd)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
        selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name()));
      } else if (d.kind == Kind.RESPOND && cd == Card.ARCHERS && d.options.contains("ARCHERS") && d.side == handSide()) act(new Action(Action.Type.RESPOND, "ARCHERS"));
      else if (d.kind == Kind.RESPOND && cd == Card.REINFORCED_RAMS && d.options.contains("RRAMS") && d.side == handSide()) act(new Action(Action.Type.RESPOND, "RRAMS"));
    }
    /** The lifted card: the copy clicked (by its place in the hand), or the first copy when the place is not known. */
    /** Where each card shown sits in the hand itself (the hand is shown in core HandOrder's order). */
    int[] orig = new int[0];
    /** The hand as shown (core HandOrder, Mark 22 Nov 2026, as CCA): section cards left, centre, right, each by orders then
     *  name; then cards for more than one section by name; then tactic cards by name. The solo modes whose cards lie in
     *  dealt places keep the hand's own order. {@link #orig} says where each sits in the hand. */
    List<Card> shown(Game g, List<Card> h) {
      orig = new int[h.size()];
      if (g.solo != null && (g.solo.mode == Solo.Mode.PO3 || g.solo.mode == Solo.Mode.CDG)) { for (int i = 0; i < orig.length; i++) orig[i] = i; return h; }
      List<Integer> idx = new ArrayList<>(); for (int i = 0; i < h.size(); i++) idx.add(i);
      List<Integer> sorted = ccue.engine.HandOrder.sort(idx, i -> handCard(h.get(i)));
      List<Card> l = new ArrayList<>();
      for (int k = 0; k < sorted.size(); k++) { orig[k] = sorted.get(k); l.add(h.get(sorted.get(k))); }
      return l;
    }
    boolean lifted(Card cd, int k) {
      if (cd != selectedCard || selectedCard == null) return false;
      if (selectedAt >= 0 && selectedAt < c.game().hand(handSide()).size() && c.game().hand(handSide()).get(selectedAt) == selectedCard) return k == selectedAt;
      return k == c.game().hand(handSide()).indexOf(selectedCard);
    }
    /** The play buttons on the selected card: {Rectangle, play}. */
    final List<Object[]> playButtons = new ArrayList<>();
    /** Small buttons straddling the bottom edge of the selected card, half on the card and half below it (Mark, 12 Nov
     *  2026), one for each way it can be played: the same edge on every card, so no rule text is covered. */
    void paintPlayButtons(Graphics2D gr, Game g, Rectangle r) {
      playButtons.clear();
      Decision d = g.decision();
      if (selectedCard == null || d == null || d.kind != Kind.EPIC_PLAY || g.epic == null) return;
      List<String> ps = g.epic.plays(g, selectedCard); if (ps.size() < 2) return;
      int n = ps.size(), bh = BTN_H, gap = 3, bw = 40;
      int total = n * bw + gap * (n - 1);
      int x = r.x + (r.width - total) / 2, y = r.y + r.height - bh / 2;
      x = Math.max(horizontal ? 80 : 2, Math.min(x, getWidth() - total - 2));   // kept within the hand, clear of the side's box
      for (int k = 0; k < n; k++) {
        Rectangle b = new Rectangle(x, y, bw, bh); x += bw + gap;
        gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(b.x + 1, b.y + 2, b.width, b.height, 8, 8);
        gr.setColor(new Color(0xf3ecd6)); gr.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8);
        gr.setColor(GOLD); gr.setStroke(new BasicStroke(1.6f)); gr.drawRoundRect(b.x, b.y, b.width, b.height, 8, 8); gr.setStroke(new BasicStroke(1f));
        String idle = idleSections(g, selectedCard, ps.get(k));
        paintPlayIcon(gr, b, ps.get(k));
        if (idle != null) { gr.setColor(new Color(110, 110, 110, 150)); gr.fillRoundRect(b.x, b.y, b.width, b.height, 8, 8); }   // greyed: would order nothing somewhere
        playButtons.add(new Object[] { b, ps.get(k), epicPlayLabel(g, selectedCard, ps.get(k)) + (idle == null ? "" : " \u2014 " + I18n.t("ui.hand.idle", idle)) });
      }
    }
    /**
     * A way to play shown as a picture, no words to translate (Mark, 12 Nov 2026): the Epic cards' own section icon, three
     * arrows standing on blocks for Left, Center and Right as the player sees them, the sections ordered dark and the
     * others pale. Army: all three under a bar; Inspired: a small 2; Counter-Attack's copy: a small turning arrow.
     */
    void paintPlayIcon(Graphics2D gr, Rectangle b, String play) {
      String[] f = play.split(":");
      boolean army = f[0].equals("A"), inspired = f.length > 2 && f[2].equals("I"), copy = (army && f.length > 1) || (f.length > 2 && f[2].startsWith("C"));
      String secs = army ? "LCR" : f[1];
      Color on = new Color(0x2a1d0a), pale = new Color(0xb9ad8f);
      int cw = 8, gap = 3, iconW = 3 * cw + 2 * gap, x0 = b.x + (b.width - iconW) / 2, base = b.y + b.height - 4;
      Object aa = gr.getRenderingHint(RenderingHints.KEY_ANTIALIASING); gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      for (int i = 0; i < 3; i++) {
        boolean lit = secs.indexOf("LCR".charAt(i)) >= 0;
        int cx = x0 + i * (cw + gap) + cw / 2;
        gr.setColor(lit ? on : pale);
        gr.fillRect(cx - cw / 2, base - 3, cw, 3);                                   // the block
        Polygon arrow = new Polygon(new int[] { cx - 4, cx, cx + 4, cx + 1, cx + 1, cx - 1, cx - 1 }, new int[] { base - 8, base - 12, base - 8, base - 8, base - 4, base - 4, base - 8 }, 7);
        gr.fillPolygon(arrow);                                                         // the arrow on it
      }
      if (army) { gr.setColor(on); gr.fillRect(x0 - 1, b.y + 2, iconW + 2, 2); }
      if (inspired) {
        gr.setColor(new Color(0x8a2b0e)); gr.fillOval(b.x + b.width - 11, b.y + 1, 10, 10);
        gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 9)); gr.drawString("2", b.x + b.width - 9, b.y + 9);
      }
      if (copy) {
        gr.setColor(new Color(0x1f4e8c)); gr.setStroke(new BasicStroke(1.4f));
        gr.drawArc(b.x + 2, b.y + 2, 8, 8, 30, 270); gr.fillPolygon(new int[] { b.x + 9, b.x + 12, b.x + 8 }, new int[] { b.y + 2, b.y + 5, b.y + 6 }, 3);
        gr.setStroke(new BasicStroke(1f));
      }
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
    }
    /**
     * Greyed play buttons (Mark, 12 Nov 2026: "grey out for now"): a way to play that would order nothing in one of its
     * sections, judged from the board as it stands: no unit of the side there of the kind the card orders (Line Command
     * foot, Mounted Charge mounted, troop cards their weight), and for Leadership no leader in the sections. Still
     * playable (a card may be played to order nothing); the hover says which sections are idle. Null: all useful.
     */
    String idleSections(Game g, Card c, String play) {
      String[] f = play.split(":");
      if (f[0].equals("A")) return null;
      Side side = g.active();
      Card eff = c;
      if (f.length > 2 && f[2].startsWith("C")) { try { eff = g.epic.lastIssues.get(side.other()).get(Integer.parseInt(f[2].substring(1))).eff.mirrored(); } catch (RuntimeException e) { return null; } }
      final Card ec = eff;
      java.util.function.Predicate<Piece> kind = u -> {
        if (ec == Card.METOPON || ec == Card.BOARDING) return u.kind != null && u.kind.foot;
        if (ec == Card.MOUNTED_CHARGE) return u.kind != null && !u.kind.foot;
        if (ec == Card.ORDER_LIGHT) return u.kind != null && u.kind.weight == Weight.LIGHT;
        if (ec == Card.ORDER_MEDIUM) return u.kind != null && u.kind.weight == Weight.MEDIUM;
        if (ec == Card.ORDER_HEAVY) return u.kind != null && u.kind.weight == Weight.HEAVY;
        if (ec == Card.ORDER_MOUNTED) return u.kind != null && !u.kind.foot;
        return true;
      };
      boolean leadership = ec.group == Card.Group.LEADERSHIP;
      StringBuilder idle = new StringBuilder(); boolean anyLeader = false;
      for (char sc : f[1].toCharArray()) {
        ccnepue.engine.Board.Flank fl = sc == 'L' ? ccnepue.engine.Board.Flank.LEFT : sc == 'C' ? ccnepue.engine.Board.Flank.CENTER : ccnepue.engine.Board.Flank.RIGHT;
        boolean unit = false;
        for (Piece p : g.pieces()) {
          if (p.gone || p.hex == null || p.side != side || !g.board.flanks(p.hex, side).contains(fl)) continue;
          if (p.isLeader()) anyLeader = true; else if (kind.test(p)) unit = true;
        }
        if (!unit) idle.append(idle.length() > 0 ? ", " : "").append(I18n.t("epic.short." + sc));
      }
      if (leadership && !anyLeader) return I18n.t("ui.hand.noLeader");
      return idle.length() == 0 ? null : idle.toString();
    }
    /** The play buttons' height; the hand keeps half of it free under the cards so they show in full. */
    static final int BTN_H = 20;
    @Override public String getToolTipText(MouseEvent e) {
      for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(e.getPoint())) return (String) b[2];
      String t = strip == null ? null : handCore().tip(e.getPoint(), strip.button);
      return t != null ? ccue.ui.Tip.wrap(t) : inWindow() ? ccue.ui.Tip.wrap(ccue.ui.HandDock.windowTip(I18n::t)) : null;
    }
    /** The card under a point, as drawn (a lifted card at its lifted place; the card drawn last wins). */
    int hit(Point pt) { return ccue.ui.HandStrip.Layout.cardAt(pt, rects); }
    /** The strip's places as last painted (core HandStrip), or null (the CDG Solo display). */
    ccue.ui.HandStrip.Layout strip;
    /** The window's size that would just hold the cards, for fitting it as it opens (core HandWin). */
    Dimension winNeed;
    /** The hand shown: an army clicked this turn, else the side deciding now (if it plays here), else the player's own side, else the side to play. */
    Side handSide() {
      Game g = c.game(); if (g == null) return Side.BOTTOM;
      if (pinnedHand != null && pinnedTurn == g.turn()) return pinnedHand;
      pinnedHand = null;
      Decision d = g.decision();
      if (d != null && d.side != null && c.canActOn(d) && c.canSeeHand(d.side)) return d.side;
      if (c.canAct(Side.TOP) != c.canAct(Side.BOTTOM)) return c.canAct(Side.TOP) ? Side.TOP : Side.BOTTOM;
      return g.active();
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x23222a)); gr.fillRect(0, 0, getWidth(), getHeight());
      rects.clear(); cards.clear(); slotOf.clear(); upOf.clear(); handIdx.clear(); strip = null;
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      Side s = handSide();
      if (g.solo != null && g.solo.mode == Solo.Mode.CDG && g.solo.display.get(s) != null) { paintDisplay(gr, g, s); gr.dispose(); return; }
      List<Card> h = shown(g, g.hand(s));
      Decision d = g.decision();
      boolean playable = d != null && (d.kind == Kind.PLAY_CARD || d.kind == Kind.EPIC_PLAY) && d.side == s && c.canActOn(d);
      // in a window of its own the window names whose hand it is, with a band in the army's colour (core HandWin; Mark,
      // 30 Dec 2026, "French hand (not French: cards). ok."): no name panel beside the cards
      if (inWindow()) { handCore.refresh(); paintWindow(gr, g, s, h, d, playable); gr.dispose(); return; }   // the cards fitted to the window both ways
      if (horizontal) { paintRow(gr, g, s, h, d, playable); gr.dispose(); return; }
      // the column: the hand sits at that side's edge of the battlefield, the side at the top from the top down, the side
      // at the bottom from the bottom up, nearest card first; places from core HandStrip (COLUMN), the detach button in
      // the corner of the army's box
      boolean fromBottom = s == (board.flipped ? Side.TOP : Side.BOTTOM);
      int H = getHeight(), W = w(), n = h.size();
      size(H, n);
      boolean anyUp = false; for (Card cd : h) if (faceUp(s, cd)) anyUp = true;
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.COLUMN, W, H).groups(n);
      sp.cw0 = CW; sp.ch0 = CH; sp.colCW = cw; sp.reserved = 42; sp.fromBottom = fromBottom; sp.faceUp = anyUp; sp.colStep = 30;
      ccue.ui.HandStrip.Layout L = ccue.ui.HandStrip.layout(sp); strip = L;
      Rectangle hd = L.heading;
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(hd.x, hd.y, hd.width, hd.height, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      drawFitIn(gr, I18n.side(g, s), hd.x + 2, hd.width - 20, hd.y + 15);   // clear of the button in the box's corner
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
      drawFitIn(gr, I18n.t("ui.panel.handCount", g.handShown(s)), hd.x + 2, hd.width - 20, hd.y + 29);
      for (int j = 0; j < n; j++) {
        int k = fromBottom ? n - 1 - j : j;
        Card cd = h.get(k); Rectangle r0 = L.cards.get(j);
        Rectangle r = new Rectangle(r0.x + (lifted(cd, orig[k]) ? 6 : 0), r0.y, r0.width, r0.height);
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUp(s, cd);
        if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))   // Power of Three: unseen cards stay down
          up = Boolean.TRUE.equals(g.solo.seen.get(s)) || (orig[k] == 0 && g.solo.kept.get(s) == cd) || ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot, lifted(cd, orig[k]));
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(orig[k]);
      }
      if (L.button != null) ccue.ui.HandDock.paintButton(gr, L.button);
      playButtons.clear();
      for (int j = 0; j < cards.size(); j++) if (lifted(cards.get(j), handIdx.get(j))) paintPlayButtons(gr, g, rects.get(j));
      gr.dispose();
    }
    /** The hand lying across: the side's name and card count at the left, the cards left to right at the height the band
     *  or window allows, spread out while they fit and overlapping when they don't. */
    boolean inWindow() { Window w = handCore == null ? null : handCore.window(); return w != null && SwingUtilities.getWindowAncestor(this) == w; }
    /** The band: places from core HandStrip (ROW): the army's box at the left with the detach button in its corner, the
     *  cards after it, side by side while they fit and overlapping when they don't, every card on the strip. */
    void paintRow(Graphics2D gr, Game g, Side s, List<Card> h, Decision d, boolean playable) {
      int H = getHeight(), Wd = getWidth(), n = h.size();
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.ROW, Wd, H).groups(n);
      sp.cw0 = HandBar.CW; sp.ch0 = HandBar.CH;
      ccue.ui.HandStrip.Layout L = ccue.ui.HandStrip.layout(sp); strip = L;
      cw = L.cw; ch = L.ch;
      Rectangle hd = L.heading;
      if (hd != null) {
        gr.setColor(board.sideColor(s)); gr.fillRoundRect(hd.x, hd.y, hd.width, hd.height, 8, 8);
        gr.setColor(Color.WHITE);
        gr.setFont(new Font("SansSerif", Font.BOLD, 11)); drawFitIn(gr, I18n.side(g, s), hd.x, hd.width, hd.y + hd.height / 2 + 4);
        gr.setFont(new Font("SansSerif", Font.PLAIN, 10)); drawFitIn(gr, I18n.t("ui.panel.handCount", g.handShown(s)), hd.x, hd.width, hd.y + hd.height / 2 + 18);
      }
      paintCards(gr, g, s, h, d, playable, L);
    }
    /** The hand's cards at the strip's places: a lifted card rises by the strip's lift; its play buttons straddle its foot. */
    void paintCards(Graphics2D gr, Game g, Side s, List<Card> h, Decision d, boolean playable, ccue.ui.HandStrip.Layout L) {
      for (int k = 0; k < h.size(); k++) {
        Card cd = h.get(k); Rectangle r0 = L.cards.get(k);
        Rectangle r = new Rectangle(r0.x, r0.y - (lifted(cd, orig[k]) ? L.lift : 0), r0.width, r0.height);
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUp(s, cd);
        if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))
          up = Boolean.TRUE.equals(g.solo.seen.get(s)) || (orig[k] == 0 && g.solo.kept.get(s) == cd) || ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot, lifted(cd, orig[k]));
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(orig[k]);
      }
      if (L.button != null) ccue.ui.HandDock.paintButton(gr, L.button);
      playButtons.clear();
      for (int j = 0; j < cards.size(); j++) if (lifted(cards.get(j), handIdx.get(j))) paintPlayButtons(gr, g, rects.get(j));
    }
    /** The hand in its own window (core HandStrip WINDOW, CardSizes.winFit; Mark, 31 Dec 2026: the window scales its cards
     *  as it is resized): the cards in as many rows as make them largest, as a block centred in the window. No button:
     *  the window is out (close it, or drag it with Shift held to an edge, to put the hand back). */
    void paintWindow(Graphics2D gr, Game g, Side s, List<Card> h, Decision d, boolean playable) {
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.WINDOW, getWidth(), getHeight()).groups(h.size());
      sp.cw0 = HandBar.CW; sp.ch0 = HandBar.CH; sp.button = false;
      sp.handSize = entitledHand();   // the Command cards across the full width, that many side by side (core v0.248.0)
      ccue.ui.HandStrip.Layout L = ccue.ui.HandStrip.layout(sp); strip = L; winNeed = L.need;
      cw = L.cw; ch = L.ch;
      paintCards(gr, g, s, h, d, playable, L);
    }
    void drawFitIn(Graphics2D gr, String t, int x, int w, int y) {
      gr.setFont(ccue.ui.TextFit.shrink(gr, gr.getFont(), t, w - 6, 7));   // smaller type, never cut (core TextFit)
      FontMetrics fm = gr.getFontMetrics();
      gr.drawString(t, x + (w - fm.stringWidth(t)) / 2, y);
    }
    /** CDG Solo System: the side's Card Display, slots A-E top to bottom (a second card offset), the slots the Fate Die
     *  allows marked in gold. */
    void paintDisplay(Graphics2D gr, Game g, Side s) {
      Solo so = g.solo; Decision d = g.decision();
      boolean playable = d != null && d.kind == Kind.PLAY_CARD && d.side == s && c.canAct(s);
      int H = getHeight();
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(4, 6, W - 8, 34, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11)); drawFit(gr, I18n.side(g, s), 21);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10)); drawFit(gr, I18n.t("ui.panel.cdgCommand", so.level.get(s)), 35);
      int top = 46, rowH = Math.max(40, Math.min(CH + 22, (H - top - 6) / 5));
      double sc = Math.min(1.0, (rowH - 16) / (double) CH);
      int cw = (int) (CW * sc), ch = (int) (CH * sc);
      for (int i = 0; i < 5; i++) {
        int y = top + i * rowH;
        boolean allowed = s == g.active() && so.allowed.contains(i) && d != null && d.kind == Kind.PLAY_CARD;
        gr.setFont(new Font("SansSerif", Font.BOLD, 11));
        gr.setColor(allowed ? GOLD : new Color(0xb8b2a0)); gr.drawString(String.valueOf(Solo.SLOTS.charAt(i)), 4, y + 13);
        List<Solo.Slotted> sl = so.display.get(s).get(i);
        for (int j = 0; j < sl.size(); j++) {
          Solo.Slotted sc0 = sl.get(j);
          Rectangle r = new Rectangle(14 + j * 8, y + 2 + j * 10, cw, ch);
          boolean hot = playable && sc0.up && d.cards.contains(sc0.card) && (allowed || g.solo.forced != null || so.fate == 2 || so.fate == 5);
          gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, cw, ch, 7, 7);
          BufferedImage im = sc0.up ? CardFaces.image(sc0.card) : CardFaces.back();
          if (im != null) gr.drawImage(im, r.x, r.y, cw, ch, null);
          if (hot) { gr.setColor(sc0.card == selectedCard ? GOLD : new Color(255, 255, 255, 150)); gr.setStroke(new BasicStroke(sc0.card == selectedCard ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, cw, ch, 7, 7); }
          if (d != null && d.kind == Kind.SOLO_FLIP && d.side == s && !sc0.up) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 5, 4 }, 0)); gr.drawRoundRect(r.x, r.y, cw, ch, 7, 7); }
          rects.add(r); cards.add(sc0.card); slotOf.add(i); upOf.add(sc0.up);
        }
      }
    }
    void drawCard(Graphics2D gr, Rectangle r, BufferedImage im, boolean hot, boolean sel) {
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 7, 7);
      if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      if (hot) { gr.setColor(sel ? GOLD : new Color(255, 255, 255, 140)); gr.setStroke(new BasicStroke(sel ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
    }
    void drawFit(Graphics2D gr, String t, int y) {
      Font f = gr.getFont();
      while (gr.getFontMetrics().stringWidth(t) > w() - 12 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      gr.drawString(t, (w() - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
  }

  /**
   * Whether a card in a side's hand is shown face up here. A player sees only his own cards. In solo (both sides
   * played here) the side not deciding keeps its hand face down, except a First Strike it could play right now, unless
   * the "show both hands" option is on.
   */
  /** The card manifest window (core CardManifest v0.214.0): the More… item and the card table's button open the same one. */
  void openManifest() { NepCardManifest.toggle(this, c, this::faceUp, this::viewerKey); }
  /** Who is looking, in words that change when the viewer does (core CardManifest.Host.viewer): the seat or observer,
   *  the pass-and-play side at the screen, and whose hands this screen shows face up; a change rebuilds the list at once. */
  String viewerKey() {
    Game g = c.game(); if (g == null) return "";
    StringBuilder b = new StringBuilder(c.isObserver() ? "observer" : "seat");
    for (Side s : Side.values()) b.append(' ').append(s.name()).append(c.canAct(s) ? "+" : "-").append(faceUp(s, null) ? "up" : "down");
    if (passPlay()) b.append(" screen=").append(handOver().covered() ? "covered" : String.valueOf(handOver().shown()));
    return b.toString();
  }

  boolean faceUp(Side s, Card cd) {
    Game g = c.game(); if (g == null || !c.canAct(s) || !c.canSeeHand(s)) return false;   // team play: the Overall Commander's hand is his alone
    if (passPlay()) return handOver().mayShow(s.name());   // pass and play: the side whose player pressed sees its whole hand, nobody else any
    if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) return true;   // not solo: your own hand
    if (ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS)) return true;
    Decision d = g.decision();
    if (d != null && d.side == s && d.kind != Kind.RESPOND) return true;
    if (g.active() == s && (d == null || d.side == null || d.side == s)) return true;
    return d != null && d.side == s && ((cd == Card.ARCHERS && d.options.contains("ARCHERS")) || (cd == Card.REINFORCED_RAMS && d.options.contains("RRAMS")));
  }

  // ------------------------------------------------------------------ pass and play (core HandOver, as CCA UE)

  /** Pass and play (as CCA UE; Mark 6 Dec 2026): two people, both sides, this one screen. When the decision passes to the
   *  other side every window is covered until that side's player presses, and only that side's hand is shown face up.
   *  Off by default: solo sees no change. */
  ccue.ui.HandOver handOver;
  private int passPlaySeen = Integer.MAX_VALUE;
  ccue.ui.HandOver handOver() {
    if (handOver == null) {
      handOver = new ccue.ui.HandOver(new ccue.ui.HandOver.Host() {
        public boolean on() {
          Game g = c.game();
          return g != null && ViewOptions.on(ViewOptions.Opt.PASS_AND_PLAY) && c.isHotSeat() && !c.isObserver()
              && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && g.solo == null && g.phase() != Game.Phase.OVER && isShowing();   // never the card-driven solo system
        }
        public String deciding() {
          Game g = c.game(); if (g == null) return null;
          Decision d = g.decision();
          if (d != null && d.side != null) return d.side.name();
          return d == null && g.active() != null && g.historySize() == 0 ? g.active().name() : null;
        }
        public String sideName(String side) { Game g = c.game(); return g == null ? side : I18n.side(g, Side.valueOf(side)); }
        public Color sideColour(String side) { return board.sideColor(Side.valueOf(side)); }
        public boolean busy() { return board.busy(); }
        public void revealed(String side) { GamePanel.this.refresh(); repaintAll(); ccue.ui.CardManifest.refreshAll(); }
        public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
      });
      ViewOptions.addListener(() -> SwingUtilities.invokeLater(() -> { if (handOver != null) { handOver.refresh(); repaintAll(); } }));   // ticked or unticked mid-game
    }
    return handOver;
  }
  /** Is pass and play on now? */
  boolean passPlay() { return handOver().active(); }
  private void repaintAll() { repaint(); for (Window w : Window.getWindows()) if (w.isShowing()) w.repaint(); }

  // ------------------------------------------------------------------ card table

  /** The card table: the card in play, large, with the I Am Spartacus / Rally dice; the deck and the discards with counts. */
  final class CardTable extends JComponent {
    static final int H = 212;
    /** Drawn smaller in the hand band (its layout is in these units; the mouse is scaled back). */
    double k = 1;
    int lw() { return (int) Math.round(getWidth() / k); }
    int lh() { return (int) Math.round(getHeight() / k); }
    Point at(MouseEvent e) { return new Point((int) (e.getX() / k), (int) (e.getY() / k)); }
    final Rectangle play = new Rectangle(12, 24, ccue.ui.CardSizes.IN_PLAY_W, ccue.ui.CardSizes.inPlayH(HandBar.CW, HandBar.CH));   // Napoleonics' In Play card (core CardSizes)
    final int px = 140, mw = 36, mh = 53;
    Rectangle deckR() { return new Rectangle(px, 26, mw, mh); }
    Rectangle discR() { return new Rectangle(px + mw + 8, 26, mw, mh); }
    /** The card manifest button (core CardManifest.button, standard manifest.button; Mark, 31 Dec 2026: "a small button
     *  within the played cards/decks area"): laid over the table's bottom right corner, so nothing moves or resizes. */
    final ccue.ui.ReadableButton manifestBtn;
    static final int BTN = 24, BTN_PAD = 8;
    CardTable() {
      setPreferredSize(new Dimension(EAST_W, H));
      setLayout(null);
      manifestBtn = ccue.ui.CardManifest.button(new NepCardManifest(c, GamePanel.this::faceUp, GamePanel.this::viewerKey), BTN, GamePanel.this::openManifest);
      add(manifestBtn);
      setToolTipText("");
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          Game g = c.game(); if (g == null) return;
          Card cd = null; int shownW = 0;
          if (play.contains(at(e))) { cd = g.played(); shownW = play.width; }
          else if (discR().contains(at(e)) && !g.discardPile().isEmpty()) { cd = g.discardPile().get(g.discardPile().size() - 1); shownW = discR().width; }
          if (cd != null && !ccue.ui.CardZoom.enlarge(shownW)) cd = null;   // Enlarge cards on hover (core v0.205.0)
          if (cd == null) { Magnifier.hide(); return; }
          BufferedImage im = CardFaces.image(cd); if (im == null) return;
          Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, CardTable.this);
          Magnifier.show(CardTable.this, "table" + cd, Magnifier.card(im, 280), new Point(p.x - 310, p.y));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
    }
    @Override public String getToolTipText(MouseEvent e) {
      Game g = c.game(); if (g == null) return null;
      if (deckR().contains(at(e))) return I18n.t("ui.panel.deck", g.deckSize());
      if (discR().contains(at(e))) return I18n.t("ui.panel.discards", g.discardSize());
      if (diceArea().contains(at(e)) && !g.cardDice().isEmpty()) return I18n.t("ui.panel.cardDiceTip");
      return null;
    }
    Rectangle diceArea() { return new Rectangle(px - 2, 92, lw() - px - 6, H - 100); }
    @Override public void doLayout() {
      int sz = Math.max(22, Math.min(28, (int) Math.round(BTN * k)));
      manifestBtn.setBounds(getWidth() - sz - (int) Math.round(BTN_PAD * k), getHeight() - sz - (int) Math.round(BTN_PAD * k), sz, sz);
    }
    /** The button's place in the table's own units (the dice keep clear of it). */
    Rectangle btnArea() { Rectangle r = manifestBtn.getBounds(); return new Rectangle((int) (r.x / k) - 2, (int) (r.y / k) - 2, (int) Math.ceil(r.width / k) + 4, (int) Math.ceil(r.height / k) + 4); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      if (k != 1) { gr.setColor(DARK); gr.fillRect(0, 0, getWidth(), getHeight()); gr.scale(k, k); }
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x5a2a22)); gr.fillRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      gr.setColor(new Color(0x8c7a52)); gr.setStroke(new BasicStroke(2f)); gr.drawRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.inPlay"), play.x, 18, play.width);
      Card p = g.played();
      if (g.epic != null && !g.epic.issues.isEmpty()) {   // Epic: every card issued this turn, with its sections
        List<ccnepue.engine.Epic.Issue> is = g.epic.issues; int n = Math.min(is.size(), 3);
        int w = n == 1 ? play.width : 80, h = w * play.height / play.width;
        for (int i = 0; i < n; i++) {
          int x = play.x + i * 16, y = play.y + i * 20;
          BufferedImage im = CardFaces.image(is.get(i).card);
          if (im != null) gr.drawImage(im, x, y, w, h, null);
          String tag = is.get(i).army ? I18n.t("epic.short.A") : I18n.t("epic.short." + ccnepue.engine.Epic.SECS_CODE(is.get(i).secs)) + (is.get(i).inspired ? " ×2" : "");
          gr.setFont(new Font("SansSerif", Font.BOLD, 10)); FontMetrics fm = gr.getFontMetrics();
          gr.setColor(new Color(0, 0, 0, 170)); gr.fillRoundRect(x + 2, y + h - 16, fm.stringWidth(tag) + 8, 14, 6, 6);
          gr.setColor(GOLD); gr.drawString(tag, x + 6, y + h - 5);
        }
      } else if (p != null) {
        BufferedImage im = CardFaces.image(p);
        if (board.plays.onBoard(p)) { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }   // still on the battlefield: its place waits (shown once, core CardLanding)
        else if (im != null) gr.drawImage(im, play.x, play.y, play.width, play.height, null);
        gr.setColor(board.sideColor(g.active())); gr.fillRect(play.x + play.width + 2, play.y, 5, play.height);
        Card eff = g.effectiveCard();
        if (eff != null && eff != p) { gr.setColor(GOLD); label(gr, "= " + I18n.card(eff), play.x, play.y + play.height + 14, play.width + 8); }
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }
      if (board.plays.overTable) board.plays.paintDropHint(gr, this, play);   // a landed card dragged here: dropped, it goes to In Play
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.commandCards"), px, 18, lw() - px - 8);
      List<Card> disc = g.discardPile();
      pile(gr, deckR(), CardFaces.back(), g.deckSize(), true);
      pile(gr, discR(), disc.isEmpty() ? null : CardFaces.image(disc.get(disc.size() - 1)), g.discardSize(), false);
      // I Am Spartacus and Rally: the dice rolled, those used dimmed
      List<Face> cd = g.cardDice();
      if (!cd.isEmpty()) {
        Rectangle a = diceArea();
        gr.setColor(Color.WHITE); label(gr, I18n.t("ui.panel.cardDice"), a.x, a.y + 10, a.width);
        int[] left = g.symbolsLeft(); int[] seen = new int[4];
        int dz = Math.min(26, (a.width - 4) / 3), col = 0, row = 0;
        Rectangle btn = btnArea();
        for (Face f : cd) {
          int x = a.x + col * (dz + 3), y = a.y + 16 + row * (dz + 3);
          for (int guard = 0; guard < 6 && btn.intersects(new Rectangle(x, y, dz, dz)); guard++) {   // a die never sits under the manifest button
            if (++col == 3) { col = 0; row++; } x = a.x + col * (dz + 3); y = a.y + 16 + row * (dz + 3); }
          BufferedImage im = BoardCanvas.face(f);
          if (im != null) gr.drawImage(im, x, y, dz, dz, null);
          int k = f.weight() != null ? f.weight().ordinal() : f == Face.RAM ? 3 : -1;
          boolean used = k < 0 || left == null || seen[k] >= left[k];
          if (k >= 0) seen[k]++;
          if (used) { gr.setColor(new Color(0, 0, 0, 140)); gr.fillRoundRect(x, y, dz, dz, 5, 5); }
          if (++col == 3) { col = 0; row++; }
        }
      }
      gr.dispose();
    }
    /** A small card (or an empty outline) with its count in a badge. */
    void pile(Graphics2D gr, Rectangle r, BufferedImage im, int n, boolean stack) {
      if (im != null) {
        if (stack) for (int i = Math.min(3, n / 15); i > 0; i--) gr.drawImage(im, r.x + i * 2, r.y - i * 2, r.width, r.height, null);
        gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); }
      String t = String.valueOf(n);
      gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      int tw = gr.getFontMetrics().stringWidth(t) + 8;
      int bx = r.x + (r.width - tw) / 2, by = r.y + r.height - 6;
      gr.setColor(new Color(0, 0, 0, 200)); gr.fillRoundRect(bx, by, tw, 16, 8, 8);
      gr.setColor(Color.WHITE); gr.drawString(t, bx + 4, by + 12);
    }
    /** Text that fits its width: smaller type, then onto more lines, never cut (core TextFit, "Wrap, never truncate"). */
    void label(Graphics2D gr, String t, int x, int y, int w) {
      gr.setFont(ccue.ui.TextFit.shrink(gr, new Font("SansSerif", Font.BOLD, 10), t, w, 8));
      ccue.ui.TextFit.draw(gr, t, x, y, w, -1);
    }
  }
}
