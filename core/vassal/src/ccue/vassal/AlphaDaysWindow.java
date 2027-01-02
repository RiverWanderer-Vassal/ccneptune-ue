package ccue.vassal;

import ccue.ui.ReadableButton;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/**
 * The window of a days alpha (the 12 days of Christmas; Mark, 20 Dec 2026, of the first one: "this window is broken and
 * fairly confusing and misleading as it stands. Nice idea but it needs to look better at actually do useful work! May be
 * jazz it up with a Christmas themed C&C Nap look too"). A festive banner (the game's title and picture), one card that
 * says what to do next with the button that does it, and a tile for each day: its battles by name, what opens it and
 * when, in this computer's own time. The buttons stay in view whatever the window's height (the list scrolls).
 *
 * <p>The game supplies its title, picture, battle names and the two actions through {@link AlphaAccess.DaysHost}.
 */
final class AlphaDaysWindow {
  private static final Logger LOG = Logger.getLogger(AlphaDaysWindow.class.getName());
  static final Color GREEN = new Color(0x163d2a), GREEN_2 = new Color(0x245c3e), RED = new Color(0x8e1b1b), GOLD = new Color(0xd9b45a),
      CREAM = new Color(0xf6efdc), INK = new Color(0x2b2418), GREY = new Color(0x5f5a50), DONE = new Color(0xb8902e), OPEN = new Color(0x2f7a4a);

  private final String module; private final Component near; private final ccue.ui.Strings s; private final AlphaDays days;
  private final AlphaAccess.DaysHost host; private final Runnable changed;
  private JDialog dialog; private JPanel body; private JLabel footer; private JScrollPane sp; private JPanel buttons, who;
  /** What render drew last, drawn again when the window's width changes (every text wraps to the width it has). */
  private AlphaDays.Status shown; private String shownNote; private int shownW = -1; private javax.swing.Timer reflow;
  private ReadableButton sign, codeLink; private JPanel codeRow; private JTextField codeField;
  private volatile boolean signedOut;
  /** The confirmation of a code just accepted, shown at the top until the window closes (null: none). */
  private String codeOk;
  /** The window open now (one at a time): it no longer holds the module up, so the menu opens it again while it shows. */
  private static AlphaDaysWindow open;

  /** Closes the window if it is open: a game shown on the battlefield (started, opened or joined from a menu) is not
   *  left under it (Mark, 24 Dec 2026). */
  static void closeOpen() {
    AlphaDaysWindow w = open;
    if (w != null && w.dialog != null && w.dialog.isDisplayable()) w.dialog.dispose();
    open = null;
  }

  AlphaDaysWindow(String module, Component near, ccue.ui.Strings s, AlphaDays days, AlphaAccess.DaysHost host, Runnable changed) {
    this.module = module; this.near = near; this.s = s; this.days = days; this.host = host; this.changed = changed;
  }

  private String t(String key, Object... a) { return AlphaAccess.t(s, key, a); }

  void show() {
    Window owner = near == null ? null : (near instanceof Window ? (Window) near : SwingUtilities.getWindowAncestor(near));
    AlphaDaysWindow was = open;
    if (was != null && was.dialog != null && was.dialog.isDisplayable()) { was.dialog.toFront(); was.load(null); return; }
    // not modal (Mark, 24 Dec 2026, 0.1.511: "disables all the menus until 12 days is closed, but allows \"About\" but
    // that popup appears below 12days and the About window buttons not useable"): the menus stay usable while it shows,
    // and what they open (About, Settings, Help, a report) comes up in front of it
    dialog = new JDialog(owner, title(), Dialog.ModalityType.MODELESS);
    ccue.ui.WindowNames.leaveAlone(dialog);   // 12 Days keeps its own name (Mark, 2 Jan 2027)
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    open = this;
    dialog.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) { if (open == AlphaDaysWindow.this) open = null; }
    });
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(GREEN);
    JComponent own = null;
    try { own = host == null ? null : host.bannerPanel(); } catch (RuntimeException e) { LOG.log(Level.FINE, "game banner", e); }
    root.add(own != null ? own : new Banner(title(), t("ui.alpha.d.tagline"), host == null ? null : host.banner()), BorderLayout.NORTH);

    body = new Track(); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS)); body.setBackground(GREEN);
    body.setBorder(new EmptyBorder(10, 14, 10, 14));
    sp = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setBorder(null); sp.getViewport().setBackground(GREEN); sp.getVerticalScrollBar().setUnitIncrement(18);
    root.add(sp, BorderLayout.CENTER);

    // the foot: who is signed in, and the buttons, always in view
    JPanel foot = new JPanel(new BorderLayout(8, 4)); foot.setBackground(GREEN_2); foot.setBorder(new EmptyBorder(8, 14, 8, 14));
    footer = new JLabel(" "); footer.setForeground(CREAM);
    buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); buttons.setOpaque(false);
    sign = new ReadableButton(t("ui.alpha.signInButton"));
    ReadableButton refresh = new ReadableButton(t("ui.alpha.refresh")), close = new ReadableButton(t("ui.alpha.d.close"));
    codeLink = new ReadableButton(t("ui.alpha.haveCode")); codeLink.setToolTipText(t("ui.alpha.haveCodeTip"));
    buttons.add(codeLink); buttons.add(sign);
    // Join a game (Mark, 21 Dec 2026: "I think we'll need a join button here"): the game's own Join, from the calendar
    Runnable joinGame = null; try { joinGame = host == null ? null : host.join(); } catch (RuntimeException e) { LOG.log(Level.FINE, "game join", e); }
    if (joinGame != null) {
      String jl = null; try { jl = host.joinLabel(); } catch (RuntimeException e) { jl = null; }
      ReadableButton jb = new ReadableButton(jl == null || jl.isEmpty() ? t("ui.alpha.d.join") : jl);
      final Runnable go = joinGame; jb.addActionListener(e -> { dialog.dispose(); go.run(); });
      buttons.add(jb);
    }
    buttons.add(refresh); buttons.add(close);
    codeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); codeRow.setOpaque(false); codeRow.setVisible(false);
    JLabel cl = new JLabel(t("ui.alpha.code")); cl.setForeground(CREAM);
    JTextField code = new JTextField(18); codeField = code; ReadableButton join = new ReadableButton(t("ui.alpha.join"));
    codeRow.add(cl); codeRow.add(code); codeRow.add(join);
    who = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); who.setOpaque(false);
    who.add(footer); who.add(Box.createHorizontalStrut(10)); who.add(ccue.ui.PrivacyNotice.link(k -> s == null ? k : s.t(k), CREAM));
    foot.add(who, BorderLayout.CENTER); foot.add(buttons, BorderLayout.EAST); foot.add(codeRow, BorderLayout.SOUTH);
    root.add(foot, BorderLayout.SOUTH);

    codeLink.addActionListener(e -> { codeRow.setVisible(true); codeLink.setVisible(false); dialog.validate(); code.requestFocusInWindow(); });
    refresh.addActionListener(e -> load(null));
    close.addActionListener(e -> dialog.dispose());
    sign.addActionListener(e -> FairPlaySignIn.window(dialog, s, () -> load(null)));
    join.addActionListener(e -> { String v = code.getText(); if (v != null && !v.trim().isEmpty()) load(v.trim()); });
    code.addActionListener(e -> join.doClick());

    dialog.setContentPane(root);
    Rectangle scr = owner != null && owner.getGraphicsConfiguration() != null ? owner.getGraphicsConfiguration().getBounds()
        : GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    dialog.setSize(Math.min(980, scr.width - 40), Math.min(820, scr.height - 60));
    dialog.setMinimumSize(new Dimension(Math.max(640, buttons.getPreferredSize().width + 260), 480));
    // text wraps to the width the window has, never under a button or cut off (Mark, 20 Dec 2026: "always wrap text or
    // extend the window. never obscure text with a button or vice-versa"): drawn again when the width changes
    reflow = new javax.swing.Timer(120, e -> { if (dialog.isDisplayable() && viewW() != shownW) render(shown, shownNote); });
    reflow.setRepeats(false);
    sp.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
      @Override public void componentResized(java.awt.event.ComponentEvent e) { reflow.restart(); }
    });
    dialog.setLocationRelativeTo(owner);
    AlphaDays.Status st = days.last();
    render(st, st == null ? t("ui.alpha.checking") : null);
    load(null);
    dialog.setVisible(true);
  }

  /** The list follows the window's width (it scrolls only up and down). */
  static final class Track extends JPanel implements Scrollable {
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
    public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 40; }
    public boolean getScrollableTracksViewportWidth() { return true; }
    public boolean getScrollableTracksViewportHeight() { return false; }
  }
  /** The width a tile's text wraps at, from the window's width. */
  /** The list's width: the scroll pane's view once laid out, else the window's less its scroll bar. */
  private int viewW() {
    int v = sp == null ? 0 : sp.getViewport().getWidth();
    if (v > 0) return v;
    int w = dialog == null || dialog.getWidth() <= 0 ? 940 : dialog.getWidth();
    return w - 16 - 20;
  }
  /** Inside the list's margins. */
  private int bodyW() { return Math.max(200, viewW() - 28 - 4); }
  /** Inside a day tile (three to a row, 10 apart; border and padding 13 a side). */
  private int textW() { return Math.max(100, (bodyW() - 20) / 3 - 26 - 6); }
  /** Swing lays an HTML body of CSS width w out about 4/3 w screen pixels wide (CSS pixels taken as points): w for a room of px. */
  private static int css(int px) { return Math.max(60, px * 3 / 4 - 2); }
  private String wrap(String x, int w) { return "<html><body style='width:" + css(w) + "px'>" + esc(x) + "</body></html>"; }

  private static List<String> waves() { try { return AlphaContent.get().waves(); } catch (RuntimeException e) { return new ArrayList<>(); } }

  private String title() { String x = host == null ? null : host.title(); return x != null && !x.isEmpty() ? x : t("ui.alpha.daysTitle"); }

  /** Asks the server (joining with {@code code} first when given) off the event thread, then draws what it says. */
  private void load(String code) {
    footer.setText(t("ui.alpha.checking"));
    if (shown == null && !signedOut && dialog != null && dialog.isDisplayable()) render(null, t("ui.alpha.checking"));   // Refresh after a failure: says it is asking again
    final List<String> before = waves();
    new Thread(() -> {
      AlphaDays.Status st = null; String note = null; boolean out = false, joined = false;
      try {
        try { AccountIdentity.get().refresh(DiceService.url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
        if (code != null) { AlphaContent.Answer a = AlphaContent.join(DiceService.url, module, AlphaAccess.secret(), code); AlphaContent.get().replace(a.keys); joined = true; }
        st = days.sync(DiceService.url, AlphaAccess.secret());
      } catch (DiceService.Refused r) {
        out = r.status == 401;
        note = out ? t("ui.alpha.d.signInFirst") : r.banned() ? t("ui.alpha.banned") : r.status == 403 ? t("ui.alpha.d.notYet")
            : r.status == 404 && code != null ? t("ui.alpha.badCode") : t("ui.alpha.d.offlineNone");
        st = out ? null : days.last();
      } catch (Exception e) {
        LOG.log(Level.INFO, "alpha days: server not reached", e);
        st = days.last(); note = st != null ? t("ui.alpha.d.offline") : t("ui.alpha.d.offlineNone");
      }
      final AlphaDays.Status fs = st; final String fn = note; final boolean fo = out, fj = joined;
      final boolean ch = !before.equals(waves()) || days.downloaded() > 0;
      SwingUtilities.invokeLater(() -> {
        signedOut = fo;
        // a code accepted: said plainly at the top, with what it opens and until when (Marc, tester, 22 Dec 2026: "no
        // obvious sign that it worked"); the code box closes
        if (fj) { codeOk = codeOk(fs); codeField.setText(""); codeRow.setVisible(false); }
        if (ch && changed != null) changed.run();
        render(fs, fn);
      });
    }, "ccue-alpha-days").start();
  }

  /** Draws the next-step card and the day tiles from {@code st} (null: not signed in or nothing heard yet). */
  private void render(AlphaDays.Status st, String note) {
    shown = st; shownNote = note; shownW = viewW();
    body.removeAll();
    if (codeOk != null) { body.add(okCard(codeOk)); body.add(Box.createVerticalStrut(10)); }
    body.add(nextCard(st, note));
    body.add(Box.createVerticalStrut(12));
    if (st != null) {
      JPanel row = null; int n = 0;
      for (int i = 0; i < st.steps.size(); i++) {
        if (n % 3 == 0) { row = new JPanel(new GridLayout(1, 3, 10, 0)); row.setOpaque(false); row.setAlignmentX(0f); body.add(row); body.add(Box.createVerticalStrut(10)); }
        row.add(tile(st, i)); n++;
      }
      while (row != null && n % 3 != 0) { JPanel f = new JPanel(); f.setOpaque(false); row.add(f); n++; }
      JLabel rule = new JLabel(wrap(t("ui.alpha.daysRule"), bodyW()));
      rule.setForeground(CREAM); rule.setAlignmentX(0f); body.add(rule);
    }
    String who = st != null && st.name != null ? t("ui.alpha.daysSignedIn", st.name) : signedOut ? t("ui.alpha.d.notSignedIn") : " ";
    int room = Math.max(120, viewW() + 16 - 28 - buttons.getPreferredSize().width - 8 - (this.who.getComponentCount() > 2 ? this.who.getComponent(2).getPreferredSize().width + 10 : 0) - 10);
    footer.setText(wrap(who, room));
    sign.setVisible(st == null || st.name == null);
    // Have a code? only once signed in (Mark, 20 Dec 2026: "it should not even appear until the account is logged in")
    // and for everyone signed in, not only a developer (Mark, 22 Dec 2026: "I thought we reverted to enter a code for everyone, at
    // least for this test exercise"); the service checks each code
    boolean in = st != null && st.name != null && !signedOut;
    if (!in) codeRow.setVisible(false);
    codeLink.setVisible(in && !codeRow.isVisible());
    body.revalidate(); body.repaint();
  }

  /** What to do next, and the button that does it. */
  private JComponent nextCard(AlphaDays.Status st, String note) {
    JPanel c = new JPanel(new BorderLayout(12, 6)); c.setBackground(CREAM); c.setAlignmentX(0f);
    c.setBorder(new CompoundBorder(new LineBorder(RED, 3, true), new EmptyBorder(12, 14, 12, 14)));
    String head, text = note; JButton act = null;
    int inner = bodyW() - 6 - 28, goMax = Math.max(160, inner * 2 / 5);   // the card's border and padding; a button at most two fifths
    AlphaDays.Step cur = st == null ? null : st.current();
    if (st == null) {
      // not signed out and nothing heard: the note is the heading ("Initialising…" while asking, then why it failed, such as
      // no internet), never "Initialising…" above the failure (Mark, 22 Dec 2026: "An error will be ok if no internet access, right?")
      if (signedOut) head = t("ui.alpha.d.headSignIn");
      else { head = note != null ? note : t("ui.alpha.checking"); text = null; }
      if (signedOut) { act = go(goMax, t("ui.alpha.signInButton")); act.addActionListener(e -> FairPlaySignIn.window(dialog, s, () -> load(null))); }
    } else if (cur != null && "lessons".equals(cur.kind)) {
      head = t("ui.alpha.d.headCourse", cur.have, cur.need);
      if (host != null) { act = go(goMax, t("ui.alpha.d.startCourse")); act.addActionListener(e -> { dialog.dispose(); host.openCourse(); }); }
    } else if (cur != null) {
      int d = st.steps.indexOf(cur);
      head = t("ui.alpha.d.headGames", d, cur.need - cur.have, d + 1 < st.steps.size() ? d + 1 : d);
      String pick = null; for (String x : cur.scenarios) if (!cur.played.contains(x)) { pick = x; break; }
      if (pick == null && !cur.scenarios.isEmpty()) pick = cur.scenarios.get(0);
      if (host != null && pick != null) { final String p = pick; act = go(goMax, t("ui.alpha.d.play", name(p))); act.addActionListener(e -> { dialog.dispose(); host.play(p); }); }
    } else {
      AlphaDays.Step nx = st.next();
      if (nx == null) head = t("ui.alpha.d.headAllDone");
      else {
        int d = st.steps.indexOf(nx); String when = when(nx);
        head = when == null ? t("ui.alpha.d.headWaitDone", dayName(st, d)) : t("ui.alpha.d.headWait", dayName(st, d), when, countdown(nx));
      }
    }
    int textRoom = inner - (act == null ? 0 : act.getPreferredSize().width + 12);
    JLabel h = new JLabel("<html><body style='width:" + css(textRoom) + "px'><b>" + esc(head) + "</b>" + (text == null ? "" : "<br><span style='color:#6a6152'>" + esc(text) + "</span>") + "</body></html>");
    h.setForeground(INK); h.setFont(h.getFont().deriveFont(15f));
    c.add(h, BorderLayout.CENTER);
    if (act != null) { JPanel w = new JPanel(new GridBagLayout()); w.setOpaque(false); w.add(act); c.add(w, BorderLayout.EAST); }
    c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 40));
    return c;
  }

  /** One day: its name and date, its state, and its battles (open: a button each). */
  private JComponent tile(AlphaDays.Status st, int i) {
    AlphaDays.Step x = st.steps.get(i);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    Color edge = x.done ? DONE : x.open ? OPEN : GREY;
    p.setBackground(x.open || x.done ? CREAM : new Color(0xd9d3c3));
    p.setBorder(new CompoundBorder(new LineBorder(edge, x.done || x.open ? 3 : 1, true), new EmptyBorder(8, 10, 8, 10)));
    JLabel title = new JLabel(wrap((x.done ? "★ " : "") + dayName(st, i), textW())); title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
    title.setForeground(x.done ? DONE.darker() : x.open ? GREEN : INK);
    p.add(title);
    boolean early = st.early(i) && !opened(x) && !x.done;   // open ahead of its date by a code (v0.112.0)
    String state = x.done ? t("ui.alpha.d.stateDone")
        : x.open ? ("lessons".equals(x.kind) ? t("ui.alpha.d.stateLessons", x.have, x.need) : t("ui.alpha.d.stateGames", Math.max(0, x.need - x.have)))
        : early ? t("ui.alpha.d.stateEarly", untilText(st))
        : when(x) != null && !opened(x) ? t("ui.alpha.d.stateOpens", when(x)) : t("ui.alpha.d.stateAfter");
    if (early && x.open) state = t("ui.alpha.d.stateEarlyOpen", state);
    JLabel sl = new JLabel(wrap(state, textW())); sl.setForeground(x.done ? DONE.darker() : x.open || early ? OPEN : GREY); sl.setFont(sl.getFont().deriveFont(12f));
    p.add(sl); p.add(Box.createVerticalStrut(6));
    if ("lessons".equals(x.kind)) {
      JLabel l = new JLabel(wrap(t("ui.alpha.d.course", x.lessons.size()), textW())); l.setForeground(INK); p.add(l);
      if (x.open && !x.done && host != null) { JButton b = link(t("ui.alpha.d.startCourse"), textW()); b.addActionListener(e -> { dialog.dispose(); host.openCourse(); }); p.add(b); }
    } else for (String code : x.scenarios) {
      String label = (x.played.contains(code) ? "✓ " : "") + name(code);
      if (x.open && host != null) { JButton b = link(label, textW()); b.setToolTipText(t("ui.alpha.d.playTip", name(code))); b.addActionListener(e -> { dialog.dispose(); host.play(code); }); p.add(b); }
      else { JLabel l = new JLabel(wrap(label, textW())); l.setForeground(x.open ? INK : GREY); l.setFont(l.getFont().deriveFont(12f)); p.add(l); }
    }
    // the day's own lessons (v0.112.0): a link each while the day is open (or ahead, for a tester with a code)
    java.util.List<String[]> ls = host == null || i == 0 ? null : host.dayLessons(i);
    if (ls != null && !ls.isEmpty()) {
      p.add(Box.createVerticalStrut(4));
      String h = host.lessonsHeading();
      JLabel lh = new JLabel(wrap(h == null ? t("ui.alpha.d.lessons") : h, textW())); lh.setForeground(x.open ? INK : GREY); lh.setFont(lh.getFont().deriveFont(Font.BOLD, 12f)); p.add(lh);
      boolean can = x.open || host.lessonsAhead();
      for (String[] l : ls) {
        if (l == null || l.length < 2) continue;
        String label = (l.length > 2 && "done".equals(l[2]) ? "✓ " : "") + l[1];
        if (can) { JButton b = link(label, textW()); b.addActionListener(e -> { dialog.dispose(); host.openLesson(l[0]); }); p.add(b); }
        else { JLabel ll = new JLabel(wrap(label, textW())); ll.setForeground(GREY); ll.setFont(ll.getFont().deriveFont(12f)); p.add(ll); }
      }
    }
    p.add(Box.createVerticalGlue());
    return p;
  }

  /** The words for a code just accepted: what opens early and until when, as the server says (v0.112.0). */
  String codeOk(AlphaDays.Status st) {
    if (st == null) return t("ui.alpha.d.codeOk");
    if (st.earlyUpTo > 0) {
      List<String> ds = new ArrayList<>();
      for (int i = 1; i <= st.earlyUpTo && i < st.steps.size(); i++) ds.add(dayName(st, i));
      if (!ds.isEmpty()) return t("ui.alpha.d.codeOkEarly", untilText(st), String.join(", ", ds));
    }
    return t("ui.alpha.d.codeOkSame");
  }
  /** When early access ends, in this computer's time, or "" when the server gave no moment. */
  private static String untilText(AlphaDays.Status st) {
    try { return st.earlyUntil == null || st.earlyUntil.isEmpty() ? "" : ZonedDateTime.ofInstant(Instant.parse(st.earlyUntil), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())); }
    catch (RuntimeException e) { return ""; }
  }
  /** A green card at the top: a code accepted. */
  private JComponent okCard(String text) {
    JPanel c = new JPanel(new BorderLayout()); c.setBackground(new Color(0xe3f1e6)); c.setAlignmentX(0f);
    c.setBorder(new CompoundBorder(new LineBorder(OPEN, 3, true), new EmptyBorder(10, 14, 10, 14)));
    JLabel l = new JLabel("<html><body style='width:" + css(bodyW() - 6 - 28) + "px'><b>" + esc(text) + "</b></body></html>");
    l.setForeground(GREEN); l.setFont(l.getFont().deriveFont(14f)); c.add(l, BorderLayout.CENTER);
    c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 20));
    return c;
  }

  private String name(String code) { String n = host == null ? null : host.scenarioName(code); return n == null || n.isEmpty() ? code : n; }

  /** "Christmas Eve", "Day 3 · 27 Dec" (the day's own date, when the server gives one). */
  private String dayName(AlphaDays.Status st, int i) {
    if (i == 0) return t("ui.alpha.d.eve");
    String date = null; String o = st.steps.get(i).opens;
    if (o != null && o.matches("\\d{4}-\\d{2}-\\d{2}")) try { date = LocalDate.parse(o).format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())); } catch (RuntimeException e) { }
    return date == null ? t("ui.alpha.d.day", i) : t("ui.alpha.d.dayDate", i, date);
  }

  /** When the step opens, in this computer's time ("Wed 23 Dec, 22:00"), or null when the server gave no moment. */
  private static String when(AlphaDays.Step x) {
    Instant at = at(x); if (at == null) return null;
    return ZonedDateTime.ofInstant(at, ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault()));
  }
  private static boolean opened(AlphaDays.Step x) { Instant at = at(x); return at != null && !at.isAfter(Instant.now()); }
  private static Instant at(AlphaDays.Step x) { try { return x.at == null || x.at.isEmpty() ? null : Instant.parse(x.at); } catch (RuntimeException e) { return null; } }

  /** "in 2 days 4 h", "in 3 h 12 min", "in 12 min". */
  private String countdown(AlphaDays.Step x) {
    Instant at = at(x); if (at == null) return "";
    Duration d = Duration.between(Instant.now(), at); if (d.isNegative()) return t("ui.alpha.d.soon");
    long m = d.toMinutes(), days = m / 1440, h = (m % 1440) / 60, mi = m % 60;
    return days > 0 ? t("ui.alpha.d.inDays", days, h) : h > 0 ? t("ui.alpha.d.inHours", h, mi) : t("ui.alpha.d.inMinutes", Math.max(1, mi));
  }

  /** The card's button: a green "Go" face with a gold edge (greyed, it reads as every ReadableButton). */
  private static JButton go(int maxW, String text) {
    java.util.List<String> lines = new ArrayList<>();
    ReadableButton b = new ReadableButton(text) {
      @Override protected void paintComponent(Graphics g) {
        if (!isEnabled()) { super.paintComponent(g); return; }
        Graphics2D g2 = (Graphics2D) g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(getModel().isPressed() ? OPEN.darker() : getModel().isRollover() ? OPEN.brighter() : OPEN);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
        g2.setColor(GOLD); g2.setStroke(new BasicStroke(2f)); g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
        g2.setFont(getFont()); FontMetrics fm = g2.getFontMetrics(); g2.setColor(Color.WHITE);
        int y = (getHeight() - fm.getHeight() * lines.size()) / 2 + fm.getAscent();
        for (String ln : lines) { g2.drawString(ln, (getWidth() - fm.stringWidth(ln)) / 2, y); y += fm.getHeight(); }
        g2.dispose();
      }
    };
    b.setFont(b.getFont().deriveFont(Font.BOLD, 14f)); b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
    b.setRolloverEnabled(true); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    // the label in lines that fit maxW (Mark, 20 Dec 2026: "always wrap text or extend the window")
    FontMetrics fm = b.getFontMetrics(b.getFont()); int room = maxW - 28, widest = 0;
    StringBuilder ln = new StringBuilder();
    for (String w : text.split(" ")) {
      String tryLn = ln.length() == 0 ? w : ln + " " + w;
      if (ln.length() > 0 && fm.stringWidth(tryLn) > room) { lines.add(ln.toString()); ln = new StringBuilder(w); } else ln = new StringBuilder(tryLn);
    }
    if (ln.length() > 0) lines.add(ln.toString());
    for (String l : lines) widest = Math.max(widest, fm.stringWidth(l));
    b.setPreferredSize(new Dimension(widest + 28 + 16, Math.max(36, fm.getHeight() * lines.size() + 16)));
    if (lines.size() > 1) b.setToolTipText(text);
    return b;
  }
  /** A battle in an open day: a link-like button ("▶ Bussaco"). */
  private static JButton link(String text, int w) {
    ReadableButton b = new ReadableButton("<html><body style='width:" + css(w - 4) + "px'>▶ " + esc(text) + "</body></html>");
    b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false); b.setOpaque(false);
    b.setForeground(GREEN_2); b.setHorizontalAlignment(SwingConstants.LEFT); b.setMargin(new Insets(1, 0, 1, 0));
    b.setFont(b.getFont().deriveFont(12f)); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setAlignmentX(0f);
    return b;
  }
  private static String esc(String x) { return x == null ? "" : x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** The festive banner: deep green, falling snow, holly, the game's picture at the right and its title in gold. */
  static final class Banner extends JComponent {
    private final String title, tag; private final Image pic;
    Banner(String title, String tag, Image pic) { this.title = title; this.tag = tag; this.pic = pic; setPreferredSize(new Dimension(900, 132)); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); int w = getWidth(), h = getHeight();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setPaint(new GradientPaint(0, 0, new Color(0x0e2a1c), 0, h, GREEN_2)); g.fillRect(0, 0, w, h);
      if (pic != null) {   // the box cover, tilted a little, fading into the green
        int ph = h + 30, pw = pic.getWidth(null) * ph / Math.max(1, pic.getHeight(null));
        Graphics2D gp = (Graphics2D) g.create(); gp.rotate(Math.toRadians(-6), w - pw / 2.0 - 10, h / 2.0);
        gp.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
        gp.drawImage(pic, w - pw - 10, -14, pw, ph, null); gp.dispose();
        g.setPaint(new GradientPaint(w - pw - 80, 0, new Color(0x163d2a), w - pw + 60, 0, new Color(0x163d2a, true))); g.fillRect(w - pw - 80, 0, 140, h);
      }
      Random r = new Random(1224);   // the same snow every time
      for (int i = 0; i < 90; i++) {
        float x = r.nextFloat() * w, y = r.nextFloat() * h, d = 1.5f + r.nextFloat() * 3f;
        g.setColor(new Color(255, 255, 255, 90 + r.nextInt(120))); g.fill(new Ellipse2D.Float(x, y, d, d));
      }
      holly(g, 34, 40);
      g.setColor(RED); g.fillRect(0, h - 5, w, 5); g.setColor(GOLD); g.fillRect(0, h - 7, w, 2);
      Font f = new Font(Font.SERIF, Font.BOLD | Font.ITALIC, 30); g.setFont(f);
      FontMetrics fm = g.getFontMetrics(); int tx = 84, ty = 54;
      int maxW = w - tx - (pic != null ? 230 : 30);
      while (fm.stringWidth(title) > maxW && f.getSize() > 18) { f = f.deriveFont(f.getSize2D() - 1f); g.setFont(f); fm = g.getFontMetrics(); }
      g.setColor(new Color(0, 0, 0, 120)); g.drawString(title, tx + 2, ty + 2);
      g.setColor(GOLD); g.drawString(title, tx, ty);
      g.setFont(new Font(Font.SERIF, Font.PLAIN, 16)); g.setColor(new Color(0xf3e6c4)); g.drawString(tag, tx + 2, ty + 30);
      g.dispose();
    }
    /** Two holly leaves and three berries. */
    private static void holly(Graphics2D g, int cx, int cy) {
      for (int k = -1; k <= 1; k += 2) {
        Path2D leaf = new Path2D.Double(); leaf.moveTo(0, 0);
        leaf.curveTo(8, -10, 18, -4, 26, -12); leaf.curveTo(24, -2, 30, 4, 34, 2); leaf.curveTo(22, 8, 14, 6, 0, 0);
        Graphics2D gl = (Graphics2D) g.create(); gl.translate(cx, cy); gl.scale(k, 1); gl.rotate(Math.toRadians(20));
        gl.setColor(new Color(0x2e7d3a)); gl.fill(leaf); gl.setColor(new Color(0x14451f)); gl.setStroke(new BasicStroke(1.2f)); gl.draw(leaf); gl.dispose();
      }
      g.setColor(new Color(0xc81e1e));
      g.fill(new Ellipse2D.Double(cx - 7, cy - 6, 9, 9)); g.fill(new Ellipse2D.Double(cx - 1, cy - 9, 9, 9)); g.fill(new Ellipse2D.Double(cx - 3, cy - 1, 9, 9));
      g.setColor(new Color(255, 255, 255, 140)); g.fill(new Ellipse2D.Double(cx - 4, cy - 4, 2.5, 2.5));
    }
  }
}
