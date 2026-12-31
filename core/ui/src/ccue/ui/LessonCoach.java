package ccue.ui;

import ccue.lesson.Lesson;
import ccue.lesson.LessonRun;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.*;

/**
 * A lesson in its own window: the game's battlefield (if the lesson has one) with the coach beside it, or the coach alone
 * beside the module's own windows (the "Using the module" course). From CCN UE's {@code LessonWindow}, the furthest along
 * (Mark, 31 Dec 2026: "apply what we've learnt from implementing lessons so far for CCN. generic stuff should be core").
 * What it carries from CCN's testers:
 * <ul>
 * <li>A battlefield lesson is a window of its own with Maximise on every system; the module course's coach is a narrow
 *     column at the screen's right edge, always in front (Marc, issue 165; Mark, 23 Dec 2026).</li>
 * <li>It opens at a size that fits, never bigger than the screen, the coach tall enough for the lesson's longest step,
 *     and remembers the size and place the player left each kind of window at; on a big window the coach's column, type
 *     and buttons grow with it, up to 2.2 times (Mark: "As long as the window estate is utilised").</li>
 * <li>The title bar's close ends the lesson as Close does; the lesson counts as done the moment its try succeeds, Finish
 *     pressed or not (Mark, 20 Dec 2026).</li>
 * <li>Back on every step after the first and in the try; Next again goes forward (#192); Undo takes back one action.</li>
 * <li>Once a step's Next is offered it stays offered, unless the player's change stops the next part going on; a step
 *     pointing at something that cannot be found on the screen for 3 seconds offers Next (issue #136).</li>
 * <li>A refused action is answered a moment later, and not at all if another action comes meanwhile (the first click
 *     of a double-click).</li>
 * <li>Feedback… in the coach, also on Ctrl/Cmd+J; Right/Page Down is Next, Left/Page Up is Back.</li>
 * <li>Hints, one at a time, and an exercise's stars (a star less for each further try or hint).</li>
 * <li>A step's "keep:" display option as a tick box: shown at once and kept as the player's own setting.</li>
 * </ul>
 * The game makes its battlefield with its own controller, which passes the player's actions to {@link #act} and Undo
 * to {@link #requestUndo}; the {@link Host} supplies words, the card faces and the module's windows. No game types here.
 */
public final class LessonCoach<G, A> {
  /** What the game supplies. */
  public interface Host {
    /** The game's strings: ui.lessons.* and ui.coach.* (core's words for them are in docs/CHANGES.md, v0.211.0). */
    Strings strings();
    /** The lesson's battlefield (null: a lesson in the module's own windows). */
    JComponent board();
    /** Show the battlefield as it now is, lighting the step's "light:" spec (null: nothing lit). */
    void boardChanged(String light);
    /** A short notice over the battlefield. */
    void flash(String text);
    /** A step's "card:" face, or null. */
    default Icon card(String card) { return null; }
    /** A step's text with the game's placeholders filled in ("{unit x,y}"...). */
    default String expand(String html) { return html; }
    /** A string key's words for the coach's anchors ("key:ui.x"): its text, "{0}" and after as '*'. */
    String anchorWords(String key);
    /** The module shows this window ("start", "browser"...) as a step asks ("open:"). */
    default void open(String what) { }
    /** A step's "keep:" option: its words for the tick box (null: not one this game keeps), whether it is on, and
     *  keeping it (shown at once and kept as the player's own setting for every game). */
    default String keepLabel(String option) { return null; }
    default boolean keepOn(String option) { return false; }
    default void keep(String option, boolean on) { }
    /** The module's Feedback… button for the tutorial, telling where the player is. */
    default JButton feedback(Supplier<String> where) { return null; }
    /** The double-click time: a refusal waits this long plus a little before it is said. */
    default int doubleClickMs() { return 300; }
  }

  public final LessonRun<G, A> run;
  final Host host; final Strings t; final Consumer<String> onFinished;
  final String prefsNode, oneKey;
  public final Window win;
  final JComponent board;
  final JLabel head = new JLabel(), stepNo = new JLabel(), cardFace = new JLabel();
  final JEditorPane text = new JEditorPane("text/html", "");
  final JButton next, back, restartStep, restartLesson, tryAgain, finish, close, hintBtn, feedback;
  final JCheckBox keepBox = new JCheckBox();
  String keepOpt;
  final List<String> hintsShown = new ArrayList<>();
  /** The try's outcome on show: 0 under way, 1 the goal met, 2 the turn over without it. */
  int outcome;
  Runnable unlisten;
  final JPanel coach;
  final List<JComponent> coachButtons = new ArrayList<>();
  float zoom = 1f;

  static JButton button(String t) { JButton b = new ReadableButton(t); b.setFocusable(true); return b; }

  /**
   * @param prefsNode where the windows' places are kept ("ccsbue/lessonWindows")
   * @param oneKey    the one-window key of a lesson ("ccsb.lesson")
   * @param onFinished told once, with the lesson's id, when it counts as done
   */
  public LessonCoach(Window owner, LessonRun<G, A> run, Host host, String prefsNode, String oneKey, Consumer<String> onFinished) {
    this.run = run; this.host = host; this.t = host.strings(); this.onFinished = onFinished; this.prefsNode = prefsNode; this.oneKey = oneKey;
    Lesson l = run.lesson;
    run.resolveWait = this::waitWords;
    next = button(t.t("ui.lessons.next")); back = button(t.t("ui.lessons.back"));
    restartStep = button(t.t("ui.lessons.restartStep")); restartLesson = button(t.t("ui.lessons.restartLesson"));
    tryAgain = button(t.t("ui.lessons.tryAgain")); finish = button(t.t("ui.lessons.finish")); close = button(t.t("ui.lessons.close"));
    hintBtn = button(t.t("ui.coach.hint"));
    String title = t.t("ui.lessons.title") + " — " + l.title;
    if (l.inModule()) win = new JDialog(owner, title, Dialog.ModalityType.MODELESS);
    else {
      JFrame f = new JFrame(title, owner != null ? owner.getGraphicsConfiguration() : null);
      if (owner != null && !owner.getIconImages().isEmpty()) f.setIconImages(owner.getIconImages());
      if (owner != null) {   // it closes with the module's window, as a dialog would
        java.awt.event.WindowAdapter ownerGone = new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { f.dispose(); } };
        owner.addWindowListener(ownerGone);
        f.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { owner.removeWindowListener(ownerGone); } });
      }
      win = f;
    }
    if (win instanceof JDialog) ((JDialog) win).setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); else ((JFrame) win).setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    board = l.inModule() ? null : host.board();
    coach = new JPanel(new BorderLayout(0, 8));
    coach.setBackground(new Color(0xfbf6e8)); coach.setBorder(new CompoundBorder(new MatteBorder(0, board != null ? 2 : 0, 0, 0, new Color(0xc9a640)), new EmptyBorder(12, 14, 12, 14)));
    coach.setPreferredSize(new Dimension(340, 600));
    setHead();
    JPanel top = new JPanel(new BorderLayout(0, 6)); top.setOpaque(false); top.add(head, BorderLayout.NORTH); top.add(stepNo, BorderLayout.CENTER);
    cardFace.setHorizontalAlignment(SwingConstants.CENTER); cardFace.setVisible(false); top.add(cardFace, BorderLayout.SOUTH);
    stepNo.setForeground(new Color(0x6b5a37));
    text.setEditable(false); text.setOpaque(false); text.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
    JScrollPane sp = new JScrollPane(text); sp.setBorder(null); sp.setOpaque(false); sp.getViewport().setOpaque(false);
    JPanel buttons = new JPanel(); buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS)); buttons.setOpaque(false);   // hidden buttons take no room
    feedback = host.feedback(this::where);
    if (feedback != null) feedbackKey(feedback);
    keepBox.setOpaque(false); keepBox.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); keepBox.setVisible(false);
    keepBox.setAlignmentX(Component.LEFT_ALIGNMENT); buttons.add(keepBox); buttons.add(Box.createVerticalStrut(6));
    keepBox.addActionListener(e -> {
      if (keepOpt == null) return;
      boolean v = keepBox.isSelected(); host.keep(keepOpt, v);
      host.boardChanged(lightNow());
      Coach.signal("option:" + keepOpt + (v ? ":on" : ":off"));
    });
    for (JButton b : new JButton[] { next, hintBtn, tryAgain, finish, back, restartStep, restartLesson, close, feedback }) {
      if (b == null) continue;
      b.setAlignmentX(Component.LEFT_ALIGNMENT); b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30)); buttons.add(b); buttons.add(Box.createVerticalStrut(6)); coachButtons.add(b);
    }
    coach.add(top, BorderLayout.NORTH); coach.add(sp, BorderLayout.CENTER); coach.add(buttons, BorderLayout.SOUTH);
    next.addActionListener(e -> { run.next(); outcome = 0; refresh(); });
    back.addActionListener(e -> { nextFor = -1; run.back(); outcome = 0; hintsShown.clear(); refresh(); });
    restartStep.addActionListener(e -> { nextFor = -1; run.restartStep(); outcome = 0; refresh(); });
    restartLesson.addActionListener(e -> { nextFor = -1; run.restartLesson(); outcome = 0; hintsShown.clear(); refresh(); });
    tryAgain.addActionListener(e -> { run.startTry(); outcome = 0; refresh(); });
    finish.addActionListener(e -> { reportDone(); win.dispose(); });
    close.addActionListener(e -> win.dispose());
    hintBtn.addActionListener(e -> { String h = run.nextHint(); if (h != null) hintsShown.add(h); refresh(); });
    unlisten = Coach.listen(s -> SwingUtilities.invokeLater(() -> {
      if (!win.isDisplayable()) return;
      LessonRun.Result r = run.signal(s);
      if (r == LessonRun.Result.TRY_SUCCESS) { outcome = 1; reportDone(); }
      if (r != LessonRun.Result.REFUSED) refresh();
    }));
    win.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) {
        if (nextWatch != null) nextWatch.stop(); if (reach != null) reach.stop();
        if (unlisten != null) unlisten.run(); unlisten = null; Coach.clear();
        if (Coach.coachWindow == win) Coach.coachWindow = null;
      }
    });
    JPanel root = new JPanel(new BorderLayout()); if (board != null) { root.add(board, BorderLayout.CENTER); root.add(coach, BorderLayout.EAST); } else root.add(coach, BorderLayout.CENTER);
    ((RootPaneContainer) win).setContentPane(root);
    if (board == null) { coach.setPreferredSize(new Dimension(330, 560)); win.setAlwaysOnTop(true); win.setFocusableWindowState(true); Coach.coachWindow = win; }
    JRootPane rp = ((RootPaneContainer) win).getRootPane();
    InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
    im.put(KeyStroke.getKeyStroke("RIGHT"), "lessonNext"); im.put(KeyStroke.getKeyStroke("PAGE_DOWN"), "lessonNext");
    im.put(KeyStroke.getKeyStroke("LEFT"), "lessonBack"); im.put(KeyStroke.getKeyStroke("PAGE_UP"), "lessonBack");
    rp.getActionMap().put("lessonNext", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (next.isVisible() && usable(next)) next.doClick(); else if (finish.isVisible() && usable(finish)) finish.doClick(); } });
    rp.getActionMap().put("lessonBack", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (back.isVisible() && usable(back)) back.doClick(); } });
    refresh();
    place(owner);
  }
  static boolean usable(JButton b) { return b.isEnabled() && !FrontDoor.suppressed(b); }
  public void show() { OneWindow.track(oneKey, win); win.setVisible(true); }

  /** A wait pattern's words: "click:key:ui.x" -> "click:" + the words of ui.x; "key:F5" (a key) is left as it is. */
  String waitWords(String p) {
    int k = -1; for (String pre : new String[] { "key:ui.", "key:start.", "key:setup.", "key:intro." }) { k = p.indexOf(pre); if (k >= 0) break; }
    return k < 0 ? p : p.substring(0, k) + host.anchorWords(p.substring(k + 4));
  }
  /** Where the player is, for feedback: "L2 Infantry: step 4 of 9", or "…: try it yourself". */
  public String where() {
    String at = run.inTry() ? "try it yourself" : "step " + (run.step + 1) + " of " + run.lesson.steps.size();
    return run.lesson.id + " " + run.lesson.title + ": " + at;
  }
  /** Ctrl/Cmd+J presses a Feedback… button in its window, as it comments on the last action in a game (Mark, 22 Dec 2026). */
  public static void feedbackKey(AbstractButton b) {
    KeyStroke k = KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_J, GraphicsEnvironment.isHeadless() ? java.awt.event.InputEvent.CTRL_DOWN_MASK : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
    b.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(k, "ccue.feedback");
    b.getActionMap().put("ccue.feedback", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (b.isShowing() && b.isEnabled()) b.doClick(); } });
  }
  /** The lesson's Feedback… button (the battlefield's speech-bubble button may press it too), or null. */
  public JButton feedbackButton() { return feedback; }
  /** The coach's Next button (tests, and the game's own keys). */
  public JButton nextButton() { return next; }

  private boolean reported;
  void reportDone() { if (reported || onFinished == null) return; reported = true; onFinished.accept(run.lesson.id); }

  // ---------------------------------------------------------------- the player's actions, from the game's controller

  javax.swing.Timer refusedLater;
  /** The player's action on the battlefield. */
  public void act(A a) {
    LessonRun.Result r = run.act(a);   // the engine's refusal of an illegal action goes to the game's controller
    switch (r) {
      case REFUSED: {
        String say = "next".equals(run.hint) ? t.t("ui.lessons.pressNext") : t.t("ui.lessons.notNow", plain(run.hint));
        int at = run.applied.size();
        if (refusedLater != null) refusedLater.stop();
        boolean blank = !"next".equals(run.hint) && plain(run.hint).isEmpty();
        refusedLater = new javax.swing.Timer(host.doubleClickMs() + 150, e -> { if (run.applied.size() == at && !blank) host.flash(say); });
        refusedLater.setRepeats(false); refusedLater.start();
        break;
      }
      case TRY_SUCCESS: outcome = 1; reportDone(); break;
      case TRY_OVER: outcome = 2; break;
      default:
    }
    refresh();
  }
  /** Undo (Back, the left arrow, Ctrl/Cmd+Z): the player's last action in this step or try is taken back. */
  public void requestUndo() {
    if (!run.undo()) { host.flash(t.t("ui.lessons.nothingBack")); return; }
    outcome = 0; refresh(); Coach.signal("undo");
  }
  static String plain(String html) { return html == null ? "" : html.replaceAll("\\{[a-z]+ [0-9,]+\\}", "").replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim(); }
  /** An exercise's result: three stars at the first try with no hints; a star less for each further try or hint. */
  String score() {
    int stars = Math.max(1, 3 - Math.max(0, run.tries - 1) - run.hintsShown);
    String s = "\u2605\u2605\u2605".substring(0, stars) + "\u2606\u2606\u2606".substring(stars);
    return t.t("ui.coach.score", s, run.tries, run.hintsShown);
  }
  /** (tests) Next, as the button would, when it is offered. */
  public void nextForTest() { if (run.canNext()) { run.next(); outcome = 0; refresh(); } }

  // ---------------------------------------------------------------- what the coach shows

  String lightNow() { Lesson.Step st = run.current(); return st == null ? null : st.light; }
  int openedFor = -1;
  public void refresh() {
    Lesson.Step st = run.current();
    boolean tryShown = run.inTry(), opening = false;
    if (st != null && openedFor != run.step) { openedFor = run.step; if (!st.open.isEmpty()) { opening = true; String o = st.open; SwingUtilities.invokeLater(() -> host.open(o)); } }
    if (tryShown && openedFor != -2) {
      openedFor = -2; hintsShown.clear();
      Lesson.Try t0 = run.lesson.tryIt;
      if (t0 != null && !t0.open.isEmpty()) { opening = true; String o = t0.open; SwingUtilities.invokeLater(() -> host.open(o)); }
    }
    String point = tryShown ? (run.lesson.tryIt == null || outcome == 1 ? "" : run.lesson.tryIt.point) : (run.stepDone && !st.waits.isEmpty() ? "" : st.point);
    // lit a moment later, once a window the step opens is on the screen
    javax.swing.Timer lt = new javax.swing.Timer(opening ? 600 : 50, e -> { if (win.isDisplayable()) Coach.light(point.isEmpty() ? null : point, host::anchorWords); });
    lt.setRepeats(false); lt.start();
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:" + Math.round(13 * zoom) + "px'>");
    String card = "";
    if (!tryShown) {
      stepNo.setText(t.t("ui.lessons.step", run.step + 1, run.lesson.steps.size()));
      b.append(host.expand(st.say));
      if (run.stepDone && !st.done.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(host.expand(st.done)).append("</b></p>");
      if (!run.stepDone && !st.todo.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(st.todo).append("</b></p>");
      else if (!run.stepDone && !st.waits.isEmpty()) b.append("<p style='color:#6b5a37'><i>").append(t.t("ui.coach.waiting")).append("</i></p>");
      card = st.card;
      keepOpt = st.keep.isEmpty() ? null : st.keep.trim();
      String kl = keepOpt == null ? null : host.keepLabel(keepOpt);
      if (kl == null) keepOpt = null;
      else { keepBox.setText("<html><body style='width:215px'>" + kl + "</body></html>"); keepBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, keepBox.getPreferredSize().height)); keepBox.setSelected(host.keepOn(keepOpt)); }
      keepBox.setVisible(keepOpt != null);
    } else {
      Lesson.Try tr = run.lesson.tryIt;
      stepNo.setText(t.t("ui.lessons.try"));
      if (tr != null) b.append(host.expand(tr.say));
      for (String h : hintsShown) b.append("<p style='color:#1f4e8c'>").append(t.t("ui.coach.hintText", h)).append("</p>");
      if (outcome == 1 && tr != null && !tr.success.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(tr.success).append("</b></p>");
      if (outcome == 1 && tr != null && !tr.hints.isEmpty()) b.append("<p style='color:#2e6b2e'>").append(score()).append("</p>");
      if (outcome == 2) b.append("<p style='color:#9a3412'><b>").append(t.t("ui.lessons.notThisTime")).append("</b></p>");
      keepOpt = null; keepBox.setVisible(false);
    }
    showCard(card);
    text.setText(b.append("</body></html>").toString()); text.setCaretPosition(0);
    boolean noGoal = tryShown && (run.lesson.tryIt == null || "none".equals(run.lesson.tryIt.goal));
    if (!tryShown && (run.canNext() || unreachable) && nextFor != run.step) { nextFor = run.step; nextSeen = nextUsable(); }
    next.setVisible(!tryShown); updateNext(tryShown);
    watchReach(st, tryShown);
    restartStep.setVisible(!tryShown && run.game != null);
    restartLesson.setVisible(run.game != null);
    back.setVisible(run.canBack());
    tryAgain.setVisible(tryShown && !noGoal && run.game != null); FrontDoor.available(tryAgain, outcome != 0 || run.trying, null);
    finish.setVisible(tryShown); FrontDoor.available(finish, noGoal || outcome != 0, null);
    if (run.game == null) FrontDoor.available(finish, noGoal || outcome == 1, null);
    hintBtn.setVisible(tryShown && outcome != 1 && run.lesson.tryIt != null && run.hintsShown < run.lesson.tryIt.hints.size());
    host.boardChanged(tryShown ? null : st.light);
    SwingUtilities.invokeLater(() -> { if (next.isVisible() && usable(next)) next.requestFocusInWindow(); else if (finish.isVisible() && usable(finish)) finish.requestFocusInWindow(); });
  }
  void showCard(String card) {
    Icon ic = card == null || card.isEmpty() ? null : host.card(card);
    cardFace.setIcon(ic); cardFace.setVisible(ic != null);
  }

  // ---------------------------------------------------------------- Next held while the next part cannot go on

  int nextFor = -1; Boolean nextSeen; javax.swing.Timer nextWatch;
  void updateNext(boolean tryShown) {
    boolean blocked = !tryShown && nextFor == run.step && nextBlocked();
    FrontDoor.available(next, !tryShown && nextFor == run.step && !blocked, null);
    next.setToolTipText(blocked ? t.t("ui.coach.nextBlocked") : unreachable ? t.t("ui.coach.unreachable") : null);
    if (nextWatch == null) nextWatch = new javax.swing.Timer(500, e -> { if (win.isShowing() && !run.inTry() && nextFor == run.step) updateNext(false); });
    if (!tryShown && nextFor == run.step) nextWatch.start(); else nextWatch.stop();
  }
  boolean nextBlocked() { return Boolean.TRUE.equals(nextSeen) && !nextUsable(); }
  boolean nextUsable() {
    String point;
    if (run.step + 1 < run.lesson.steps.size()) { Lesson.Step n = run.lesson.steps.get(run.step + 1); if (!n.open.isEmpty() || n.isRead()) return true; point = n.point; }
    else point = run.lesson.tryIt == null ? "" : run.lesson.tryIt.point;
    if (point == null || point.trim().isEmpty()) return true;
    for (String sp : point.trim().split("\\s+")) if (Coach.usable(sp, host::anchorWords)) return true;
    return false;
  }
  boolean unreachable; int reachFor = -1; long unseenSince; javax.swing.Timer reach;
  void watchReach(Lesson.Step st, boolean tryShown) {
    boolean watch = !tryShown && st != null && !st.waits.isEmpty() && !run.stepDone && !st.point.isEmpty();
    if (reachFor != run.step || !watch) { reachFor = run.step; unreachable = false; unseenSince = 0; }
    if (!watch) { if (reach != null) reach.stop(); return; }
    if (reach == null) reach = new javax.swing.Timer(500, e -> {
      Lesson.Step s = run.current();
      if (s == null || run.inTry() || run.stepDone || unreachable || !win.isShowing()) return;
      if (Coach.litNow().length > 0) { unseenSince = 0; return; }
      long now = System.currentTimeMillis();
      if (unseenSince == 0) { unseenSince = now; return; }
      if (now - unseenSince >= 3000) { unreachable = true; if (nextFor != run.step) { nextFor = run.step; nextSeen = nextUsable(); } updateNext(false); }
    });
    reach.start();
  }

  // ---------------------------------------------------------------- where the window opens, and what it keeps

  Rectangle opened, normal;
  void place(Window owner) {
    GraphicsConfiguration gc = owner != null ? owner.getGraphicsConfiguration() : GraphicsEnvironment.isHeadless() ? null : GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
    Rectangle scr = gc != null ? gc.getBounds() : new Rectangle(0, 0, 1440, 875);
    if (gc != null) { Insets i = Toolkit.getDefaultToolkit().getScreenInsets(gc); scr = new Rectangle(scr.x + i.left, scr.y + i.top, scr.width - i.left - i.right, scr.height - i.top - i.bottom); }
    boolean isBoard = board != null; String kind = isBoard ? "board" : "coach";
    Rectangle kept = kept(kind), r;
    if (isBoard) {
      r = kept != null ? kept : new Rectangle(scr.x, scr.y, scr.width, scr.height);
      if (keptMax(kind)) SwingUtilities.invokeLater(() -> ((Frame) win).setExtendedState(Frame.MAXIMIZED_BOTH));
    } else {
      int cw = kept != null ? kept.width : 340, ch = 620;
      win.setSize(cw, ch); win.addNotify(); win.validate();
      Container vp = text.getParent();
      int tw = vp != null && vp.getWidth() > 0 ? vp.getWidth() : 300, now = vp != null && vp.getHeight() > 0 ? vp.getHeight() : 300;
      int need = ch - now + tallestText(tw) + 72;   // 72: the buttons a try adds
      int h = Math.max(kept != null ? kept.height : 0, Math.max(420, need));
      r = kept != null ? new Rectangle(kept.x, kept.y, kept.width, h) : new Rectangle(scr.x + scr.width - 340 - 12, scr.y + 60, 340, h);
    }
    r = within(r, scr);
    win.setBounds(r); opened = new Rectangle(r); normal = new Rectangle(r);
    if (isBoard) {
      rezoom();
      win.addComponentListener(new java.awt.event.ComponentAdapter() {
        @Override public void componentResized(java.awt.event.ComponentEvent e) { if (!maximised()) normal = win.getBounds(); rezoom(); }
        @Override public void componentMoved(java.awt.event.ComponentEvent e) { if (!maximised()) normal = win.getBounds(); }
      });
    }
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { keep(kind); } });
  }
  /** {@code r} moved and shrunk to lie within {@code scr}. */
  public static Rectangle within(Rectangle r, Rectangle scr) {
    int w = Math.min(r.width, scr.width), h = Math.min(r.height, scr.height);
    int x = Math.max(scr.x, Math.min(r.x, scr.x + scr.width - w)), y = Math.max(scr.y, Math.min(r.y, scr.y + scr.height - h));
    return new Rectangle(x, y, w, h);
  }
  int tallestText(int w) {
    JEditorPane p = new JEditorPane("text/html", ""); p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); p.setFont(text.getFont());
    int max = 0; String open = "<html><body style='font-family:sans-serif;font-size:13px'>", end = "</body></html>";
    List<String> bodies = new ArrayList<>();
    for (Lesson.Step st : run.lesson.steps) { bodies.add(st.say + "<p><b>" + st.todo + "</b></p>"); bodies.add(st.say + "<p><b>" + st.done + "</b></p>"); }
    if (run.lesson.tryIt != null) bodies.add(run.lesson.tryIt.say + "<p><b>" + run.lesson.tryIt.success + "</b></p><p>" + t.t("ui.lessons.notThisTime") + "</p>");
    for (String b : bodies) { p.setText(open + b + end); p.setSize(w, Short.MAX_VALUE); max = Math.max(max, p.getPreferredSize().height); }
    return max;
  }
  Rectangle kept(String kind) {
    try {
      String v = java.util.prefs.Preferences.userRoot().node(prefsNode).get(kind, null); if (v == null) return null;
      if (v.startsWith("max,")) v = v.substring(4);
      String[] q = v.split(","); Rectangle r = new Rectangle(Integer.parseInt(q[0]), Integer.parseInt(q[1]), Integer.parseInt(q[2]), Integer.parseInt(q[3]));
      if (GraphicsEnvironment.isHeadless() || r.width < 200 || r.height < 200) return null;
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle i = d.getDefaultConfiguration().getBounds().intersection(r);
        if (!i.isEmpty() && i.width >= 120 && i.height >= 80) return r;
      }
    } catch (RuntimeException ignored) { }
    return null;
  }
  boolean keptMax(String kind) { String v = java.util.prefs.Preferences.userRoot().node(prefsNode).get(kind, null); return v != null && v.startsWith("max,") && kept(kind) != null; }
  void keep(String kind) {
    boolean max = maximised();
    Rectangle r = max && normal != null ? normal : win.getBounds();
    if (opened == null || (r.equals(opened) && !max) || r.width < 200 || r.height < 200) return;
    java.util.prefs.Preferences.userRoot().node(prefsNode).put(kind, (max ? "max," : "") + r.x + "," + r.y + "," + r.width + "," + r.height);
  }
  boolean maximised() { return win instanceof Frame && (((Frame) win).getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH; }

  /** 1 at the 13" benchmark (1440 × 875) and below, more as a battlefield lesson's window grows, up to 2.2. */
  public static float zoomFor(int w, int h) { return Math.max(1f, Math.min(2.2f, Math.min(w / 1440f, h / 875f))); }
  void setHead() {
    head.setText("<html><b style='font-size:" + Math.round(15 * zoom) + "px'>" + run.lesson.title + "</b><br><span style='color:#6b5a37;font-size:" + Math.round(11 * zoom) + "px'>" + run.lesson.rules + "</span></html>");
  }
  Font baseStep; final Map<JComponent, Font> baseFonts = new HashMap<>();
  void rezoom() {
    if (board == null) return;
    float z = zoomFor(win.getWidth(), win.getHeight());
    if (Math.abs(z - zoom) < 0.02f) return;
    zoom = z;
    coach.setPreferredSize(new Dimension(Math.round(340 * z), 600));
    setHead();
    if (baseStep == null) baseStep = stepNo.getFont(); stepNo.setFont(baseStep.deriveFont(baseStep.getSize2D() * z));
    text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(14 * z)));
    for (JComponent b : coachButtons) {
      Font f = baseFonts.computeIfAbsent(b, k -> k.getFont());
      b.setFont(f.deriveFont(f.getSize2D() * z)); b.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.round(30 * z)));
    }
    refresh();
    coach.revalidate(); coach.repaint();
  }
}
