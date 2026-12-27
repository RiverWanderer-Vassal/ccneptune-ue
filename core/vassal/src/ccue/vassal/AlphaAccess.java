package ccue.vassal;

import ccue.ui.ReadableButton;
import ccue.ui.Strings;
import java.awt.Component;
import java.awt.Image;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * The alpha's access window and start-up check ({@link AlphaContent}; Mark, 19 Dec 2026): Tools › Alpha access…, and
 * the same window by itself at start when this computer holds no key yet. It says what this player can open, offers
 * Sign in with Discord ({@link FairPlaySignIn#window}) and an invite code box (a group's code from the maintainer),
 * and Refresh. Network calls run off the event thread. Words: the module's where it has them, else {@link #EN}.
 */
public final class AlphaAccess {
  private AlphaAccess() {}
  static final Logger LOG = Logger.getLogger(AlphaAccess.class.getName());

  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.alpha.menu", "Alpha access…" },
      { "ui.alpha.menuTip", "The alpha's scenarios open for testers signed in with Discord: see what you can play, sign in, or enter an invite code." },
      { "ui.alpha.title", "Alpha access" },
      { "ui.alpha.intro", "<html><body style='width:440px'>This is an alpha test build. Its scenarios are locked, and open for testers they have been released to. Sign in with Discord, and enter an invite code if you were given one.</body></html>" },
      { "ui.alpha.checking", "Initialising…" },
      { "ui.alpha.open", "Open for you: {0} of the alpha''s waves ({1}). Signed in as {2}." },
      { "ui.alpha.openOffline", "Open on this computer: {0} wave(s) ({1}). The server could not be asked ({2})." },
      { "ui.alpha.none", "Nothing is open on this computer yet." },
      { "ui.alpha.signIn", "Sign in with Discord to open the alpha's scenarios." },
      { "ui.alpha.notReleased", "Signed in, but the alpha has not been released to this Discord account yet. Enter an invite code if you have one." },
      { "ui.alpha.banned", "This Discord account is banned from the Vassal Integration Services server, so the alpha can't open." },
      { "ui.alpha.badCode", "That invite code isn't known." },
      { "ui.alpha.failed", "The server could not be asked ({0})." },
      { "ui.alpha.code", "Invite code:" },
      { "ui.alpha.join", "Join" },
      { "ui.alpha.signInButton", "Sign in with Discord…" },
      { "ui.alpha.refresh", "Refresh" },
      { "ui.alpha.restart", "New scenarios are open: they show in the scenario browser the next time you open it." },
      { "ui.alpha.daysTitle", "The 12 days of Christmas" },
      { "ui.alpha.day0", "Christmas Eve ({0}): the tutorial" },
      { "ui.alpha.dayN", "Day {0} ({1}): {2} scenario(s)" },
      { "ui.alpha.stateDone", "done" },
      { "ui.alpha.stateLessons", "open: {0} of {1} lessons done (Help › Tutorial, \"Using the module\")" },
      { "ui.alpha.stateGames", "open: finish {0} game(s) to open the next day ({1} so far)" },
      { "ui.alpha.stateDate", "opens {0}" },
      { "ui.alpha.stateAfter", "opens when the day before is done" },
      { "ui.alpha.daysSignedIn", "Signed in as {0}." },
      { "ui.alpha.daysOffline", "The server could not be asked ({0}): this is the calendar as last heard." },
      { "ui.alpha.introDays", "<html><body style='width:440px'>This is an open alpha test build. Sign in with Discord to take part: its scenarios open day by day for every tester signed in.</body></html>" },
      { "ui.alpha.haveCode", "Have a code?" },
      { "ui.alpha.haveCodeTip", "Developer access" },
      { "ui.alpha.daysRule", "A game counts once it is played to the end: then it counts for both players, against a friend or the computer." },
      { "ui.alpha.d.tagline", "Christmas Eve to Twelfth Night: a new day of battles every day" },
      { "ui.alpha.d.close", "Close" },
      { "ui.alpha.d.offline", "Offline: this is the calendar as last seen. It updates when the server can be reached." },
      { "ui.alpha.d.offlineNone", "The server can't be reached just now. Check your internet connection, then press Refresh." },
      { "ui.alpha.d.signInFirst", "Sign in with Discord to take part." },
      { "ui.alpha.d.notSignedIn", "Not signed in." },
      { "ui.alpha.d.notYet", "The alpha has not opened for this Discord account yet." },
      { "ui.alpha.d.headSignIn", "Sign in with Discord to join the 12 days: your account keeps your progress on any computer, and each day opens once you have finished the one before." },
      { "ui.alpha.d.headCourse", "Your first step: the \"Using the module\" course. {0} of {1} lessons done; finish them all to open Day 1." },
      { "ui.alpha.d.startCourse", "Start the course" },
      { "ui.alpha.d.headGames", "Finish a game of Day {0} to open Day {2}: {1} to go." },
      { "ui.alpha.d.play", "Play {0}" },
      { "ui.alpha.d.playTip", "Open {0} in the scenario browser" },
      { "ui.alpha.d.headWait", "All done for now. {0} opens {1} ({2})." },
      { "ui.alpha.d.headWaitDone", "All done for now. {0} opens when the day before is done." },
      { "ui.alpha.d.headAllDone", "All twelve days done. Thank you for testing!" },
      { "ui.alpha.d.eve", "Christmas Eve" },
      { "ui.alpha.d.day", "Day {0}" },
      { "ui.alpha.d.dayDate", "Day {0} · {1}" },
      { "ui.alpha.d.stateDone", "Done" },
      { "ui.alpha.d.stateLessons", "Open: {0} of {1} lessons done" },
      { "ui.alpha.d.stateGames", "Open: finish {0} more game to open the next day" },
      { "ui.alpha.d.stateOpens", "Opens {0}" },
      { "ui.alpha.d.stateAfter", "Opens when the day before is done" },
      { "ui.alpha.d.course", "The \"Using the module\" course ({0} lessons)" },
      { "ui.alpha.d.join", "Join a game" },
      { "ui.alpha.d.lessons", "Lessons:" },
      { "ui.alpha.d.soon", "any moment now" },
      { "ui.alpha.d.inDays", "in {0} d {1} h" },
      { "ui.alpha.d.inHours", "in {0} h {1} min" },
      { "ui.alpha.d.inMinutes", "in {0} min" },
      // a code entered, and who is signed in (Marc, tester, 22 Dec 2026: no sign the code worked; v0.112.0)
      { "ui.alpha.d.codeOk", "✓ Code accepted." },
      { "ui.alpha.d.codeOkEarly", "✓ Code accepted. Until {0} you can play {1} early, each day once the day before is done. Those days say \"early\" below." },
      { "ui.alpha.d.codeOkSame", "✓ Code accepted. Your days are shown below." },
      { "ui.alpha.d.stateEarlyOpen", "Open early for you. {0}" },
      { "ui.alpha.d.stateEarly", "Opens early for you once the day before is done (until {0})" },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }
  /** Help › Privacy's section for the 12 days alpha (Mark, 20 Dec 2026: "somewhere, I assume we mention privacy and
   *  discord needs?"); added while a days alpha runs ({@link AlphaDays}). */
  static final String PRIVACY_HEAD = "The 12 days alpha";
  static final String PRIVACY = "To take part in the alpha you sign in with Discord, so that your progress follows you from computer to computer and each day's battles open once you have finished the step before. Our server keeps your Discord account number and name with the lessons you finished and the alpha games you played (which battle, and who won), and the GMT boxes you say you own. It is used only to open your days and to see how the test is going, never shared, and deleted, with your account, after a year in which you have not used it.";
  /** The developer's file (Mark, 20 Dec 2026: "a hidden file that a developer establishes in the module's parent
   *  folder, and is not part of the distributed build"): with {@code ccue-developer.txt} beside the .vmod, a days alpha
   *  offers Have a code? (signed in). It only shows the button: the service still checks every code. */
  public static final String DEVELOPER_FILE = "ccue-developer.txt";   // a plain file (Mark: it need not be hidden; v0.106.4)
  public static boolean developer() {
    try {
      java.nio.file.Path m = java.nio.file.Paths.get(VASSAL.build.GameModule.getGameModule().getDataArchive().getName()).toAbsolutePath().getParent();
      return m != null && (java.nio.file.Files.exists(m.resolve(DEVELOPER_FILE)) || java.nio.file.Files.exists(m.resolve(".ccue-developer")));
    } catch (Throwable e) { return Boolean.getBoolean("ccue.developer"); }
  }
  public static String t(Strings strings, String key, Object... args) {
    String v = null;
    try { if (strings != null) v = strings.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key) && !v.startsWith("!") && !v.startsWith("??")) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : java.text.MessageFormat.format(en, args);
  }

  /** The 12 days of Christmas, when the module runs that alpha (set by the module before the first call), else null. */
  public static volatile AlphaDays days;

  /** What the game gives the days window: its title and picture, battle names, and the two actions it offers. */
  public interface DaysHost {
    /** The window's title, such as "12 Days of C&C Napoleonics on Vassal" (null: ui.alpha.daysTitle). */
    String title();
    /** A picture for the banner (the game's box cover), or null. */
    Image banner();
    /** The game's own banner for the top of the window (replacing the drawn one), or null. */
    default javax.swing.JComponent bannerPanel() { return null; }
    /** A battle's name from its code, or null. */
    String scenarioName(String code);
    /** Opens the first step's course (its first lesson not yet done). */
    void openCourse();
    /** Opens the scenario browser on this battle. */
    void play(String code);
    /** Joins another player's game (the game's own Join), or null for no Join button (v0.111.0). */
    default Runnable join() { return null; }
    /** The Join button's words in the game's language, or null for ui.alpha.d.join. */
    default String joinLabel() { return null; }
    /** The lessons a day brings besides its battles, in order: { id, title, "done" or "" } each, or null (v0.112.0; Mark,
     *  22 Dec 2026: "I do not see lessons available in the 12 days panel beyond christmas eve"). day: 1 for the first day. */
    default java.util.List<String[]> dayLessons(int day) { return null; }
    /** Whether this player may open a lesson of a day not open yet (a tester with a code), so its link works. */
    default boolean lessonsAhead() { return false; }
    /** Opens one lesson. */
    default void openLesson(String id) { }
    /** The heading over a day's lessons in the game's language, or null for ui.alpha.d.lessons. */
    default String lessonsHeading() { return null; }
  }
  /** The game's side of the days window (set with {@link #days}), or null. */
  public static volatile DaysHost daysHost;

  static String secret() { return AccountIdentity.serviceSecret(AccountIdentity.get().current()); }

  /**
   * At start (off the event thread): refreshes the keys; when this computer then holds none, opens the window once on
   * the event thread. changed: run on the event thread when the keys held changed (to refresh a browser).
   */
  public static void checkAtStart(String module, Component near, Strings s, Runnable changed) {
    // the days alpha: its window first, at every start (Mark, 20 Dec 2026: "where is the 12 Days of Christmas screen
    // though?!? the is what should open proceedings"); the window itself asks the server and downloads the files
    if (days != null) { SwingUtilities.invokeLater(() -> window(module, near, s, changed)); return; }
    new Thread(() -> {
      AlphaContent ac = AlphaContent.get();
      try { AccountIdentity.get().refresh(DiceService.url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
      boolean ch = false;
      java.util.List<String> before = ac.waves();
      AlphaDays d = days;
      try { if (d != null) d.sync(DiceService.url, secret()); else ac.refresh(DiceService.url, module, secret()); } catch (Throwable e) { LOG.log(Level.FINE, "alpha keys at start", e); }
      ch = !before.equals(ac.waves()) || d != null && d.downloaded() > 0;   // new keys, or a battle's files came
      // the waves alpha opens its window while nothing is open
      final boolean any = d == null && !ac.waves().isEmpty(), c = ch;
      SwingUtilities.invokeLater(() -> {
        if (c && changed != null) changed.run();
        if (!any) window(module, near, s, changed);
      });
    }, "ccue-alpha-start").start();
  }

  /** Closes the days alpha's window if it shows; a game calls it as a battle comes on screen (core v0.114.1). */
  public static void closeDays() { AlphaDaysWindow.closeOpen(); }

  /** Tools › Alpha access…: the days alpha's window does not hold the module up (v0.114.1); the older waves window is modal. */
  public static void window(String module, Component near, Strings s, Runnable changed) {
    if (days != null) { new AlphaDaysWindow(module, near, s, days, daysHost, changed).show(); return; }
    final String url = DiceService.url;
    final AlphaContent ac = AlphaContent.get();
    JPanel p = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(4, 4, 4, 4); c.fill = GridBagConstraints.HORIZONTAL;
    JLabel status = new JLabel(t(s, "ui.alpha.checking"));
    JTextField code = new JTextField(16);
    ReadableButton join = new ReadableButton(t(s, "ui.alpha.join")), sign = new ReadableButton(t(s, "ui.alpha.signInButton")), refresh = new ReadableButton(t(s, "ui.alpha.refresh"));
    JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); row1.add(sign); row1.add(refresh);
    JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); row2.add(new JLabel(t(s, "ui.alpha.code"))); row2.add(code); row2.add(join);
    // The days alpha is open to everyone signed in (Mark, 20 Dec 2026: "Why still the code???"): the invite code box
    // waits behind "Have a code?" (for a maintainer's dry run or an invited group).
    if (days != null) row2.setVisible(false);
    if (days != null && developer()) {
      ReadableButton have = new ReadableButton(t(s, "ui.alpha.haveCode")); have.setToolTipText(t(s, "ui.alpha.haveCodeTip"));
      row1.add(have); row2.setVisible(false);
      have.addActionListener(e -> { row2.setVisible(true); have.setVisible(false); java.awt.Window w = SwingUtilities.getWindowAncestor(p); if (w != null) w.pack(); code.requestFocusInWindow(); });
    }
    p.add(new JLabel(t(s, days != null ? "ui.alpha.introDays" : "ui.alpha.intro")), c); c.gridy++; p.add(status, c); c.gridy++; p.add(row1, c); c.gridy++; p.add(row2, c);
    final java.util.List<String> before = ac.waves();
    java.util.function.Consumer<java.util.concurrent.Callable<AlphaContent.Answer>> ask = call -> new Thread(() -> {
      String text;
      try {
        try { AccountIdentity.get().refresh(url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
        AlphaContent.Answer a = call.call();
        java.util.List<String> w = ac.waves();
        AlphaDays d = days;
        text = d != null && d.last() != null ? calendar(s, d.last(), t(s, "ui.alpha.daysSignedIn", d.last().name == null ? "?" : d.last().name))
            : w.isEmpty() ? t(s, "ui.alpha.none") : t(s, "ui.alpha.open", w.size(), String.join(", ", w), a.name == null ? "?" : a.name);
      } catch (DiceService.Refused r) {
        text = r.status == 401 ? t(s, "ui.alpha.signIn") : r.banned() ? t(s, "ui.alpha.banned") : r.status == 403 ? t(s, "ui.alpha.notReleased")
            : r.status == 404 ? t(s, "ui.alpha.badCode") : t(s, "ui.alpha.failed", r.getMessage());
      } catch (Exception e) {
        java.util.List<String> w = ac.waves();
        AlphaDays d = days;
        if (d != null && d.last() != null) text = calendar(s, d.last(), t(s, "ui.alpha.daysOffline", String.valueOf(e.getMessage())));
        else text = w.isEmpty() ? t(s, "ui.alpha.failed", String.valueOf(e.getMessage())) : t(s, "ui.alpha.openOffline", w.size(), String.join(", ", w), String.valueOf(e.getMessage()));
      }
      final String fin = text.startsWith("<html>") ? text : "<html><body style='width:440px'>" + esc(text) + "</body></html>";
      SwingUtilities.invokeLater(() -> status.setText(fin));
    }, "ccue-alpha").start();
    Runnable load = () -> ask.accept(() -> { AlphaDays d = days; if (d == null) return ac.refresh(url, module, secret());
      AlphaDays.Status st = d.sync(url, secret()); return new AlphaContent.Answer(st.keys, st.name); });
    refresh.addActionListener(e -> { status.setText(t(s, "ui.alpha.checking")); load.run(); });
    join.addActionListener(e -> {
      String v = code.getText();
      if (v == null || v.trim().isEmpty()) return;
      status.setText(t(s, "ui.alpha.checking"));
      ask.accept(() -> { AlphaContent.Answer a = AlphaContent.join(url, module, secret(), v); ac.replace(a.keys);
        AlphaDays d = days; if (d != null) { AlphaDays.Status st = d.sync(url, secret()); return new AlphaContent.Answer(st.keys, st.name); } return a; });
    });
    sign.addActionListener(e -> FairPlaySignIn.window(p, s, load));
    load.run();
    JOptionPane.showMessageDialog(near, p, days != null ? t(s, "ui.alpha.daysTitle") : t(s, "ui.alpha.title"), JOptionPane.PLAIN_MESSAGE);
    if (!before.equals(ac.waves()) && changed != null) changed.run();
  }
  /** The calendar as an HTML list: each day, its date and where this player stands. */
  static String calendar(Strings s, AlphaDays.Status st, String head) {
    StringBuilder b = new StringBuilder("<html><body style='width:480px'>").append(esc(head)).append("<br>").append(esc(t(s, "ui.alpha.daysRule"))).append("<table cellpadding='2'>");
    for (int i = 0; i < st.steps.size(); i++) {
      AlphaDays.Step x = st.steps.get(i);
      String name = i == 0 ? t(s, "ui.alpha.day0", x.opens) : t(s, "ui.alpha.dayN", i, x.opens, x.scenarios.size());
      String state = x.done ? t(s, "ui.alpha.stateDone") : x.open ? ("lessons".equals(x.kind) ? t(s, "ui.alpha.stateLessons", x.have, x.need) : t(s, "ui.alpha.stateGames", x.need, x.have))
          : i > st.today ? t(s, "ui.alpha.stateDate", x.opens) : t(s, "ui.alpha.stateAfter");
      String colour = x.done ? "#2e6b2e" : x.open ? "#1f4f8f" : "#777777";
      b.append("<tr><td>").append(x.done ? "✓" : x.open ? "▶" : "·").append("</td><td><b>").append(esc(name)).append("</b></td><td style='color:")
       .append(colour).append("'>").append(esc(state)).append("</td></tr>");
    }
    return b.append("</table></body></html>").toString();
  }
  private static String esc(String x) { return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
