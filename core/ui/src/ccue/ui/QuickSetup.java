package ccue.ui;

import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import ccue.setup.SetupStrings;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * The Quick setup (docs/quick-setup.md; standards, "Quick setup"; Mark, 22 Nov 2026): on a new install it comes before
 * the About page, in the About page's colours, and walks through a few questions: who the player is, how much the
 * module does for him, how much help and show he wants, how the units are drawn, whom he usually plays and what he
 * agrees to share. It ends on the About page, whose Quick setup… button ({@link #aboutButton}) runs it again.
 *
 * Pages are cheap Swing components built on the event thread; nothing here reads or writes files. Apply hands the
 * profile to the game's hook ({@link QuickSetupGame#apply}) and to {@code done}; storing it (off the event thread) is
 * ccue.vassal.QuickSetupLink's.
 */
public final class QuickSetup extends JPanel {
  /** The pages' text width: the window stays well under the popup standard (half of a 1440-wide screen). */
  static final int TEXT_W = 520;
  static final Color PANEL = new Color(23, 36, 77), PANEL_EDGE = new Color(58, 71, 112), CHOSEN = new Color(28, 63, 134),
      MUTED = new Color(0xb9b3a4), FOOT = new Color(12, 22, 52);

  final QuickSetupGame game; final Strings strings; final Function<String, String> privacyT;
  final Profile before, p;
  final List<String> pages = new ArrayList<>();
  int page;
  final JPanel body = new JPanel(new BorderLayout());
  final JButton back, skip, next;
  Consumer<Profile> done;
  boolean moreNames;

  public QuickSetup(QuickSetupGame game, Strings strings, Function<String, String> privacyT) { this(game, strings, privacyT, null); }
  /** {@code picture}: the About page's picture (images/about.png), shown as a band across the top so the setup reads as
   *  the About page's first part; null for none. */
  public QuickSetup(QuickSetupGame game, Strings strings, Function<String, String> privacyT, java.awt.image.BufferedImage picture) { this(game, strings, privacyT, picture, false); }
  /** {@code onlyBoxes}: the boxes question alone (a player who answered the Quick setup before it was asked). */
  QuickSetup(QuickSetupGame game, Strings strings, Function<String, String> privacyT, java.awt.image.BufferedImage picture, boolean onlyBoxes) {
    super(new BorderLayout());
    this.onlyBoxes = onlyBoxes;
    this.game = game; this.strings = strings; this.privacyT = privacyT;
    Profile now = game.current(); lookSet = now.lookStored;
    before = now.copy(); p = before.copy();
    moreNames = !p.ccnNet.isEmpty() || !p.bgg.isEmpty() || !p.vassalForum.isEmpty();
    // How would you like to play? (Mark, 19 Dec 2026): one page for the look; its five pages only under Customise
    slow = GraphicsPower.light();
    p.look = before.look = before.lookOf(slow, game::offers);
    if (p.look == Profile.Look.V4 && !offersV4()) p.look = before.look = Profile.Look.CUSTOM;
    if (!lookSet && offersV4() && game.prefersV4Look() && p.look == Profile.Look.UE) p.lookPreset(Profile.Look.V4, slow, game::offers);
    // Another UE module's answers (Mark, 29 Dec 2026: "use another ccue module's entries as a default, where equivalent"):
    // a module with no answers of its own starts from them; otherwise the Welcome page offers them
    shared = onlyBoxes ? null : game.suggested();
    if (shared != null && shared.startFrom) fillFrom(shared);
    if (onlyBoxes) pages.add("boxes");
    else {
      pages.add("welcome"); pages.add("me"); pages.add("experience");
      if (!game.boxes().isEmpty()) pages.add("boxes");   // after Experience (Mark, 24 Dec 2026)
      pages.add("look");
      if (p.look == Profile.Look.CUSTOM) customPages(true);
      if (game.offersScreen()) pages.add("screen");
      if (game.offersOpponent()) pages.add("opponent");
      pages.add("share"); pages.add("summary");
    }
    setBackground(FrontDoor.NAVY);
    body.setOpaque(false); body.setBorder(BorderFactory.createEmptyBorder(18, 36, 14, 36));
    add(body, BorderLayout.CENTER);
    if (picture != null) add(band(picture), BorderLayout.NORTH);
    JPanel foot = new JPanel(new BorderLayout()); foot.setBackground(FOOT); foot.setBorder(BorderFactory.createEmptyBorder(8, 30, 8, 30));
    back = new ReadableButton(t("setup.back")); back.setName("setup.back"); back.addActionListener(e -> go(page - 1));
    skip = new ReadableButton(t("setup.skip")); skip.setName("setup.skip"); skip.addActionListener(e -> finish(null));
    next = new ReadableButton(t("setup.next")); next.setName("setup.next"); next.setFont(next.getFont().deriveFont(Font.BOLD));
    next.addActionListener(e -> { if (page == pages.size() - 1) finish(p); else go(page + 1); });
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); left.setOpaque(false); left.add(back);
    if (privacyT != null) left.add(PrivacyNotice.link(privacyT, FrontDoor.GOLD));
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); right.setOpaque(false); right.add(skip); right.add(next);
    foot.add(left, BorderLayout.WEST); foot.add(right, BorderLayout.EAST);
    add(foot, BorderLayout.SOUTH);
    go(0);
  }

  /** The picture scaled to the window's width, at most {@link #BAND_H} high (its middle kept), fading into the navy below. */
  static final int BAND_H = 150;
  static JComponent band(java.awt.image.BufferedImage im) {
    int w = TEXT_W + 72; double f = (double) w / im.getWidth(); int h = (int) Math.round(im.getHeight() * f), bh = Math.min(h, BAND_H);
    java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, bh, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D g = out.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(im, 0, -(h - bh) / 2, w, h, null);
    g.setPaint(new java.awt.GradientPaint(0, bh * 0.55f, new Color(16, 28, 64, 0), 0, bh, FrontDoor.NAVY)); g.fillRect(0, 0, w, bh);
    g.dispose();
    JLabel l = new JLabel(new javax.swing.ImageIcon(out)); l.setName("setup.picture"); return l;
  }

  String t(String key, Object... a) {
    if (game != null && !game.hasLessons() && NO_LESSONS.contains(key)) key = key + "NoLessons";   // no promise of lessons a module does not have
    return SetupStrings.t((k, x) -> strings == null ? null : strings.t(k, x), key, a);
  }
  /** The texts that speak of lessons, with a "NoLessons" twin for a module without them (QuickSetupGame.hasLessons). */
  static final java.util.Set<String> NO_LESSONS = new java.util.HashSet<>(java.util.Arrays.asList("setup.experience.NEW.text", "setup.boxes.note"));
  /** The boxes question alone. */
  final boolean onlyBoxes;
  /** The number of question pages (not the welcome or the summary). */
  int questions() { return onlyBoxes ? 1 : pages.size() - 2; }
  public String pageName() { return pages.get(page); }
  public Profile answers() { return p; }

  void go(int i) {
    page = Math.max(0, Math.min(pages.size() - 1, i));
    body.removeAll();
    body.add(build(pages.get(page)), BorderLayout.NORTH);
    FrontDoor.available(back, page > 0, null);   // readable when greyed ("Unavailable buttons readable")
    skip.setVisible(page < pages.size() - 1);
    back.setVisible(!onlyBoxes);
    next.setText(t(onlyBoxes ? "setup.boxes.save" : page == 0 ? "setup.start" : page == pages.size() - 1 ? "setup.apply" : "setup.next"));
    body.revalidate(); body.repaint();
    Window w = SwingUtilities.getWindowAncestor(this);
    javax.swing.JRootPane rp = SwingUtilities.getRootPane(this);
    if (rp != null) { rp.setDefaultButton(next); next.requestFocusInWindow(); }
  }

  void finish(Profile chosen) {
    if (chosen != null && !onlyBoxes) game.apply(chosen);   // the boxes alone change no setting of the game
    Window w = SwingUtilities.getWindowAncestor(this);
    Consumer<Profile> d = done; done = null;   // once only (a window close after Apply does not report a skip)
    if (w != null) w.dispose();
    if (d != null) d.accept(chosen);
  }

  JComponent build(String name) {
    JPanel c = column();
    switch (name) {
      case "welcome":
        c.add(step(t("setup.welcome.step"))); c.add(head(t("setup.welcome.head")));
        c.add(text(t("setup.welcome.text", questions()), FrontDoor.CREAM)); c.add(text(t("setup.welcome.skipNote"), MUTED));
        if (shared != null) sharedRow(c);
        break;
      case "me": me(c); break;
      case "experience": experience(c); break;
      case "boxes": boxes(c); break;
      case "look": look(c); break;
      case "style": style(c); break;
      case "automation": choices(c, "automation", Profile.Automation.values(), p.automation, Profile.DEFAULTS.automation, v -> { p.automation = v; touched.add("automation"); }); break;
      case "help": choices(c, "help", Profile.BoardHelp.values(), p.help, Profile.DEFAULTS.help, v -> p.help = v); break;
      case "show": if (heavy(p.show)) p.show = Profile.Show.BRISK; choices(c, "show", Profile.Show.values(), p.show, slow ? Profile.Show.BRISK : Profile.DEFAULTS.show, v -> p.show = v); sound(c); break;
      case "units": {
        List<Profile.Units> us = new ArrayList<>(); for (Profile.Units u : Profile.Units.values()) if (game.offers(u)) us.add(u);
        if (!us.contains(p.units) || heavy(p.units)) p.units = Profile.Units.BLOCKS;
        choices(c, "units", us.toArray(new Profile.Units[0]), p.units, Profile.DEFAULTS.units, v -> { p.units = v; touched.add("units"); }); break;
      }
      case "screen":
        choices(c, "screen", Profile.Screen.values(), p.screen, Profile.DEFAULTS.screen, v -> p.screen = v);
        c.add(text(t("setup.screen.note"), MUTED)); break;
      case "opponent": {
        List<Profile.Opponent> os = new ArrayList<>(); for (Profile.Opponent o : Profile.Opponent.values()) if (o != Profile.Opponent.COMPUTER || game.offersComputer()) os.add(o);
        if (!os.contains(p.opponent)) p.opponent = Profile.Opponent.ONLINE;
        choices(c, "opponent", os.toArray(new Profile.Opponent[0]), p.opponent, Profile.DEFAULTS.opponent, v -> { p.opponent = v; soloRow(); });
        solo(c); break;
      }
      case "share": share(c); break;
      default: summary(c); break;
    }
    return c;
  }

  /** Another UE module's answers on this computer, or null; {@link #filled} once they are in the answers. */
  final Profile shared;
  boolean filled;
  /** Takes the other module's answers that mean the same here, then reads the look back from them. */
  void fillFrom(Profile s) {
    p.takeShared(s, game);
    if (heavy(p.show)) p.show = Profile.Show.BRISK;
    if (heavy(p.units) || !game.offers(p.units)) p.units = Profile.Units.BLOCKS;
    Profile.Look l = p.lookOf(slow, game::offers);
    p.look = l == Profile.Look.V4 && !offersV4() ? Profile.Look.CUSTOM : l;
    moreNames = moreNames || !p.ccnNet.isEmpty() || !p.bgg.isEmpty() || !p.vassalForum.isEmpty();
    lookSet = true; filled = true;
  }
  /** The Welcome page's line about the other module: its answers are filled in, or a button fills them in. */
  void sharedRow(JPanel c) {
    c.add(Box.createVerticalStrut(10));
    if (filled) { JComponent l = text(t("setup.welcome.shared", shared.sharedFrom), FrontDoor.GOLD); l.setName("setup.welcome.shared"); c.add(l); return; }
    JButton b = answer(t("setup.welcome.useShared", shared.sharedFrom), t("setup.welcome.useShared.text"), false);
    b.setName("setup.welcome.useShared");
    b.addActionListener(e -> { fillFrom(shared); customPages(p.look == Profile.Look.CUSTOM); go(page); });   // rebuilt: the question count may change
    c.add(b);
  }

  /** A slow computer (GraphicsPower): the heavy answers greyed, Brisk the starred show. */
  final boolean slow;
  /** Whether the look has been set before (a stored answer): only then is the v4 preselection skipped. */
  boolean lookSet;
  boolean offersV4() { return game.earlierModule(Profile.Earlier.RULES_FREE) != null; }
  static final List<String> CUSTOM_PAGES = Arrays.asList("style", "automation", "help", "show", "units");
  /** Customise shows the five pages after the look page (the board game's pace skips Automation); another look hides them. */
  void customPages(boolean on) {
    pages.removeAll(CUSTOM_PAGES);
    if (!on) return;
    int at = pages.indexOf("look") + 1;
    for (String x : CUSTOM_PAGES) if (!x.equals("automation") || p.style != Profile.Style.TABLE) pages.add(at++, x);
  }
  /** How would you like to play? Like the v4 module (where the game has one), Ultimate Edition ★, Customise… (one order:
   *  closest to the board game first). */
  void look(JPanel c) {
    c.add(questionStep()); c.add(head(t("setup.look.head")));
    for (Profile.Look v : Profile.Look.values()) {
      if (v == Profile.Look.V4 && !offersV4()) continue;
      String label = v == Profile.Look.V4 ? t("setup.look.V4", game.earlierModule(Profile.Earlier.RULES_FREE)) : t("setup.look." + v.name());
      if (v == Profile.DEFAULTS.look) label = t("setup.default", label);
      String what = t("setup.look." + v.name() + (v == Profile.Look.UE && slow ? ".slow" : ".text"));
      JButton b = answer(label, what, p.look == v);
      b.setName("setup.look." + v.name());
      b.addActionListener(e -> { if (v == Profile.Look.CUSTOM) p.look = v; else p.lookPreset(v, slow, game::offers); customPages(v == Profile.Look.CUSTOM); go(page); });   // rebuilt: the question count changes
      c.add(b); c.add(Box.createVerticalStrut(6));
    }
  }
  /** On a slow computer: an answer that light graphics turns off, greyed, its tooltip saying why and how to switch it
   *  back on (Mark, 19 Dec 2026: "complete no-nos for a low end machine should be greyed out - tooltip can explain why"). */
  boolean heavy(Enum<?> v) { return slow && (v == Profile.Show.STANDARD || v == Profile.Show.CINEMATIC || v == Profile.Units.FIGURES); }

  /** The pages the player has answered by hand: an Experience answer no longer presets them. */
  final Set<String> touched = new HashSet<>();
  /** Experience: New, Board game ★, on VASSAL (the v4/v5 split of v0.44 is now the play style page). */
  void experience(JPanel c) {
    choices(c, "experience", Profile.Experience.values(), p.experience, Profile.DEFAULTS.experience, v -> { p.experience = v; p.earlier = Profile.Earlier.ANY; });
  }
  /** Which of the game's GMT boxes the player owns (Mark, 24 Dec 2026: "How about a setup question in which expansions
   *  they own?"): a tick for each, the base game first; none ticked until the player ticks them. Seeing the page counts
   *  as the answer (ownedAsked). */
  void boxes(JPanel c) {
    p.ownedAsked = true;
    c.add(questionStep()); c.add(head(t("setup.boxes.head")));
    c.add(text(t("setup.boxes.text"), FrontDoor.CREAM));
    java.util.List<String> names = game.boxes();
    for (int i = 0; i < names.size(); i++) {
      final int box = i;
      JCheckBox b = new JCheckBox(names.get(i), p.owned.contains(box)); b.setName("setup.boxes." + i);
      b.setOpaque(false); b.setForeground(FrontDoor.CREAM); b.setAlignmentX(LEFT_ALIGNMENT); b.setBorder(BorderFactory.createEmptyBorder(1, 0, 1, 0));
      b.addActionListener(e -> { if (b.isSelected()) p.owned.add(box); else p.owned.remove(box); });
      c.add(b);
    }
    c.add(Box.createVerticalStrut(6)); c.add(text(t("setup.boxes.note"), MUTED));
  }
  /** How do you like to play? (Mark, 24 Nov 2026): the module does the admin ★, or the board game's pace (you drag the
   *  pieces and give each command; the rules are still checked). Each says which earlier module it is closest to, where
   *  the game names them. */
  void style(JPanel c) {
    c.add(questionStep()); c.add(head(t("setup.style.head")));
    List<JButton> all = new ArrayList<>();
    for (Profile.Style v : Profile.Style.values()) {
      String label = t("setup.style." + v.name()); if (v == Profile.DEFAULTS.style) label = t("setup.default", label);
      String what = t("setup.style." + v.name() + ".text");
      String closest = game.earlierModule(v == Profile.Style.TABLE ? Profile.Earlier.RULES_FREE : Profile.Earlier.ASSISTED);
      if (closest != null) what = what + " " + t("setup.style.closest", closest);
      JButton b = answer(label, what, p.style == v);
      b.setName("setup.style." + v.name());
      b.addActionListener(e -> { p.style = v; preset(); go(page); });   // rebuilt: the question count changes
      all.add(b); c.add(b); c.add(Box.createVerticalStrut(6));
    }
  }
  /** The board game's pace starts at the most hands-on level and needs no levels page; the admin answer puts the level
   *  back and shows the page. A level chosen by hand is kept. */
  void preset() {
    boolean table = p.style == Profile.Style.TABLE;
    if (!touched.contains("automation")) p.automation = table ? Profile.Automation.HANDS_ON : before.automation;
    int i = pages.indexOf("automation");
    if (table && i >= 0) pages.remove(i);
    else if (!table && i < 0 && pages.contains("style")) pages.add(pages.indexOf("style") + 1, "automation");
  }

  // ---- pieces of a page
  static JPanel column() { JPanel c = new JPanel(); c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS)); c.setOpaque(false); return c; }
  JComponent progress() {
    int n = questions(), done = Math.min(page, n);
    JComponent bar = new JComponent() {
      @Override protected void paintComponent(java.awt.Graphics g) {
        int w = getWidth(), gap = 4, seg = (w - gap * (n - 1)) / Math.max(1, n);
        for (int i = 0; i < n; i++) { g.setColor(i < done ? TourHighlight.BLUE : PANEL_EDGE); g.fillRoundRect(i * (seg + gap), 0, seg, 4, 3, 3); }
      }
    };
    bar.setPreferredSize(new Dimension(TEXT_W, 4)); bar.setMaximumSize(new Dimension(TEXT_W, 4)); bar.setAlignmentX(LEFT_ALIGNMENT);
    return bar;
  }
  JComponent step(String s) {
    JLabel l = new JLabel(s.toUpperCase()); l.setForeground(FrontDoor.GOLD); l.setFont(l.getFont().deriveFont(Font.PLAIN, 11.5f));
    l.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0)); l.setAlignmentX(LEFT_ALIGNMENT); return l;
  }
  JComponent questionStep() {
    JPanel c = column(); c.setAlignmentX(LEFT_ALIGNMENT);
    if (onlyBoxes) { c.add(step(t("setup.boxes.step"))); return c; }
    c.add(progress()); c.add(step(t("setup.step", page, questions()))); return c;
  }
  static JComponent head(String s) {
    JLabel l = new JLabel("<html><body style='width:" + css(TEXT_W) + "px'>" + esc(s) + "</body></html>"); l.setForeground(FrontDoor.CREAM);
    l.setFont(l.getFont().deriveFont(Font.BOLD, 19f)); l.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0)); l.setAlignmentX(LEFT_ALIGNMENT); return l;
  }
  static JComponent text(String s, Color colour) {
    // a line break in the text starts a new line (a game's list of points; v0.115.0)
    JLabel l = new JLabel("<html><body style='width:" + css(TEXT_W) + "px'>" + esc(s).replace("\n", "<br>") + "</body></html>"); l.setForeground(colour);
    l.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0)); l.setAlignmentX(LEFT_ALIGNMENT); return l;
  }
  /** Swing's HTML reads a CSS width in points (4/3 of a pixel): the width to write for {@code px} screen pixels. */
  static int css(int px) { return px * 3 / 4; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** A page of answers, one chosen: each a wide button with its name and what it does, the chosen one in tour blue. */
  <E extends Enum<E>> void choices(JPanel c, String key, E[] values, E chosen, E def, Consumer<E> set) {
    c.add(questionStep()); c.add(head(t("setup." + key + ".head")));
    List<JButton> all = new ArrayList<>();
    for (E v : values) {
      String label = t("setup." + key + "." + v.name()); if (v == def) label = t("setup.default", label);
      JButton b = answer(label, t("setup." + key + "." + v.name() + ".text"), v == chosen);
      b.setName("setup." + key + "." + v.name());
      if (heavy(v)) { FrontDoor.available(b, false, GraphicsPower.reason()); all.add(b); c.add(b); c.add(Box.createVerticalStrut(6)); continue; }
      b.addActionListener(e -> { set.accept(v); for (JButton o : all) mark(o, o == b); });
      all.add(b); c.add(b); c.add(Box.createVerticalStrut(6));
    }
  }
  static JButton answer(String label, String what, boolean chosen) {
    JButton b = new ReadableButton("<html><body style='width:" + css(TEXT_W - 40) + "px'><b>" + esc(label) + "</b><br><span style='color:#b9b3a4'>" + esc(what) + "</span></body></html>");
    b.setHorizontalAlignment(SwingConstants.LEFT); b.setFocusPainted(true); b.setContentAreaFilled(false); b.setOpaque(true);
    b.setForeground(FrontDoor.CREAM); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setAlignmentX(LEFT_ALIGNMENT);
    b.setMaximumSize(new Dimension(TEXT_W + 30, Integer.MAX_VALUE));
    mark(b, chosen); return b;
  }
  static void mark(JButton b, boolean chosen) {
    b.setBackground(chosen ? CHOSEN : PANEL);
    b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(chosen ? TourHighlight.BLUE : PANEL_EDGE, chosen ? 2 : 1),
        BorderFactory.createEmptyBorder(chosen ? 7 : 8, chosen ? 11 : 12, chosen ? 7 : 8, chosen ? 11 : 12)));
    b.putClientProperty("setup.chosen", chosen);
  }
  public static boolean chosen(JButton b) { return Boolean.TRUE.equals(b.getClientProperty("setup.chosen")); }

  void sound(JPanel c) {
    JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); r.setOpaque(false); r.setAlignmentX(LEFT_ALIGNMENT);
    JLabel l = new JLabel(t("setup.sound")); l.setForeground(FrontDoor.CREAM); l.setFont(l.getFont().deriveFont(Font.BOLD)); r.add(l);
    ButtonGroup g = new ButtonGroup();
    if (p.sound == Profile.Sound.KEY_MOMENTS && !game.offersKeyMoments()) p.sound = Profile.Sound.ON;
    for (Profile.Sound s : Profile.Sound.values()) {
      if (s == Profile.Sound.KEY_MOMENTS && !game.offersKeyMoments()) continue;
      JRadioButton b = new JRadioButton(t("setup.sound." + s.name()), p.sound == s); b.setName("setup.sound." + s.name());
      b.setOpaque(false); b.setForeground(FrontDoor.CREAM);
      if (s == Profile.Sound.KEY_MOMENTS) b.setToolTipText(t("setup.sound.KEY_MOMENTS.tip"));
      b.addActionListener(e -> p.sound = s); g.add(b); r.add(b);
    }
    c.add(Box.createVerticalStrut(4)); c.add(r);
  }

  /** Under "Myself, both sides": the solo system, Normal chosen by default (Mark, 24 Nov 2026); only the game's systems,
   *  and only while Solo is the answer. */
  JPanel soloPanel;
  void solo(JPanel c) {
    List<Profile.SoloMode> ms = new ArrayList<>(); for (Profile.SoloMode m : Profile.SoloMode.values()) if (m == Profile.SoloMode.NORMAL || game.offers(m)) ms.add(m);
    if (!ms.contains(p.soloMode)) p.soloMode = Profile.SoloMode.NORMAL;
    soloPanel = null;
    if (ms.size() < 2) return;
    JPanel r = column(); r.setAlignmentX(LEFT_ALIGNMENT); r.setName("setup.solo");   // one system a line: the names are long
    r.setBorder(BorderFactory.createEmptyBorder(0, 24, 0, 0));
    JLabel l = new JLabel(t("setup.solo")); l.setForeground(FrontDoor.CREAM); l.setFont(l.getFont().deriveFont(Font.BOLD)); l.setToolTipText(t("setup.solo.tip")); r.add(l);
    ButtonGroup g = new ButtonGroup();
    for (Profile.SoloMode m : ms) {
      String label = t("setup.solo." + m.name()); if (m == Profile.DEFAULTS.soloMode) label = t("setup.default", label);
      JRadioButton b = new JRadioButton(label, p.soloMode == m); b.setName("setup.solo." + m.name());
      b.setOpaque(false); b.setForeground(FrontDoor.CREAM); b.setAlignmentX(LEFT_ALIGNMENT); b.addActionListener(e -> p.soloMode = m); g.add(b); r.add(b);
    }
    soloPanel = r; c.add(r); soloRow();
  }
  void soloRow() { if (soloPanel != null) { soloPanel.setVisible(p.opponent == Profile.Opponent.SOLO); soloPanel.revalidate(); } }

  void me(JPanel c) {
    c.add(questionStep()); c.add(head(t("setup.me.head")));
    String account = game.accountName();
    JPanel f = form(); row(f, "setup.me.name", "displayName", account != null ? account : p.displayName); c.add(f);
    if (account != null) {   // signed in with Discord: that name is shown in games; the player's own stays stored for later
      for (Component x : f.getComponents()) if (x instanceof JTextField) { ((JTextField) x).setEditable(false); x.setFocusable(false); x.setBackground(new Color(0xd9d5cc)); }   // readable, never setEnabled(false)
      c.add(text(t("setup.me.nameFromDiscord"), MUTED));
    } else c.add(text(t("setup.me.nameNote"), MUTED));
    JButton more = new ReadableButton(t(moreNames ? "setup.me.less" : "setup.me.more")); more.setName("setup.me.more"); more.setAlignmentX(LEFT_ALIGNMENT);
    more.addActionListener(e -> { moreNames = !moreNames; go(page); });
    c.add(more); c.add(Box.createVerticalStrut(8));
    if (moreNames) {
      JPanel g = form();
      row(g, "setup.me.ccnNet", "ccnNet", p.ccnNet); row(g, "setup.me.bgg", "bgg", p.bgg);
      row(g, "setup.me.vassalForum", "vassalForum", p.vassalForum);
      c.add(g); c.add(text(t("setup.me.idsNote"), MUTED));
    }
  }
  static JPanel form() { JPanel f = new JPanel(new GridBagLayout()); f.setOpaque(false); f.setAlignmentX(LEFT_ALIGNMENT); return f; }
  void row(JPanel f, String labelKey, String field, String value) {
    GridBagConstraints a = new GridBagConstraints(); a.gridx = 0; a.anchor = GridBagConstraints.WEST; a.insets = new Insets(3, 0, 3, 12);
    JLabel l = new JLabel(t(labelKey)); l.setForeground(FrontDoor.CREAM); f.add(l, a);
    GridBagConstraints b = new GridBagConstraints(); b.gridx = 1; b.weightx = 1; b.fill = GridBagConstraints.HORIZONTAL; b.insets = new Insets(3, 0, 3, 0);
    JTextField tf = new JTextField(value, 16); tf.setName("setup.field." + field);
    tf.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      void up() { p.set(field, tf.getText()); }
      public void insertUpdate(javax.swing.event.DocumentEvent e) { up(); } public void removeUpdate(javax.swing.event.DocumentEvent e) { up(); } public void changedUpdate(javax.swing.event.DocumentEvent e) { up(); }
    });
    f.add(tf, b);
  }

  void share(JPanel c) {
    c.add(questionStep()); c.add(head(t("setup.share.head")));
    c.add(tick("setup.share.test", p.testReports, v -> p.testReports = v, true));
    if (game.offersResults()) {
      c.add(tick("setup.share.results", p.results, v -> p.results = v, true));
      JCheckBox n = new JCheckBox(t("setup.share.resultsName"), p.resultsName); n.setName("setup.share.resultsName");
      n.setOpaque(false); n.setForeground(FrontDoor.CREAM); n.setBorder(BorderFactory.createEmptyBorder(0, 28, 6, 0)); n.setAlignmentX(LEFT_ALIGNMENT);
      n.addActionListener(e -> p.resultsName = n.isSelected()); c.add(n);
    }
  }
  JComponent tick(String key, boolean on, Consumer<Boolean> set, boolean withText) {
    JCheckBox b = new JCheckBox("<html><body style='width:" + css(TEXT_W - 40) + "px'><b>" + esc(t(key)) + "</b>" + (withText ? "<br><span style='color:#b9b3a4'>" + esc(t(key + ".text")) + "</span>" : "") + "</body></html>", on);
    b.setName(key); b.setOpaque(false); b.setForeground(FrontDoor.CREAM); b.setAlignmentX(LEFT_ALIGNMENT); b.setVerticalTextPosition(SwingConstants.TOP);
    b.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
    b.addActionListener(e -> set.accept(b.isSelected()));
    return b;
  }

  void summary(JPanel c) {
    c.add(progress()); c.add(step(t("setup.summary.step"))); c.add(head(t("setup.summary.head")));
    List<String> changed = p.changedFrom(before);
    changed.remove("ownedAsked");   // seeing the page is no change to show
    if (changed.remove("earlier") && !changed.contains("experience")) changed.add(0, "experience");   // one row: "I've played the v5 module"
    if (changed.isEmpty()) c.add(text(t("setup.summary.none"), FrontDoor.CREAM));
    else {
      c.add(text(t("setup.summary.changes"), MUTED));
      JPanel g = form(); int r = 0;
      for (String f : changed) {
        GridBagConstraints a = new GridBagConstraints(); a.gridx = 0; a.gridy = r; a.anchor = GridBagConstraints.NORTHWEST; a.insets = new Insets(3, 0, 3, 16);
        JLabel k = new JLabel(t("setup.field." + f)); k.setForeground(MUTED); g.add(k, a);
        GridBagConstraints b = new GridBagConstraints(); b.gridx = 1; b.gridy = r++; b.weightx = 1; b.anchor = GridBagConstraints.NORTHWEST; b.insets = new Insets(3, 0, 3, 0);
        JLabel v = new JLabel(shown(f)); v.setName("setup.summary." + f); v.setForeground(FrontDoor.CREAM); g.add(v, b);
      }
      c.add(g);
    }
    c.add(Box.createVerticalStrut(8)); c.add(text(t("setup.summary.foot"), MUTED));
  }
  /** A field's answer in words. */
  String shown(String f) {
    String v = p.get(f);
    switch (f) {
      case "experience": if (p.experience == Profile.Experience.VASSAL && p.earlier != Profile.Earlier.ANY && game.earlierModule(p.earlier) != null) return t("setup.experience." + p.earlier, game.earlierModule(p.earlier));
      case "look": if (p.look == Profile.Look.V4) return t("setup.look.V4", game.earlierModule(Profile.Earlier.RULES_FREE));
      case "style": case "automation": case "help": case "show": case "sound": case "units": case "screen": case "opponent": return t("setup." + f + "." + v);
      case "soloMode": return t("setup.solo." + v);
      case "owned": {
        if (p.owned.isEmpty()) return t("setup.blank");
        StringBuilder b = new StringBuilder("<html>"); java.util.List<String> names = game.boxes();
        for (Integer i : p.owned) { if (b.length() > 6) b.append("<br>"); b.append(esc(i < names.size() ? names.get(i) : String.valueOf(i))); }
        return b.append("</html>").toString();
      }
      case "testReports": case "results": case "resultsName": return t(Boolean.parseBoolean(v) ? "setup.yes" : "setup.no");
      case "displayName": return v.isEmpty() ? t("setup.vassalName") : v;
      default: return v.isEmpty() ? t("setup.blank") : v;
    }
  }

  // ---- windows

  /**
   * The Quick setup in a dialog of its own over {@code owner}, modeless and shown before it returns. {@code done} gets
   * the applied profile, or null when the player skips or closes it; either way the game then shows the About page.
   */
  public static JDialog dialog(Window owner, String title, QuickSetupGame game, Strings strings, Function<String, String> privacyT, Consumer<Profile> done) {
    return dialog(owner, title, game, strings, privacyT, null, done);
  }
  public static JDialog dialog(Window owner, String title, QuickSetupGame game, Strings strings, Function<String, String> privacyT, java.awt.image.BufferedImage picture, Consumer<Profile> done) {
    QuickSetup q = new QuickSetup(game, strings, privacyT, picture); q.done = done;
    JDialog d = new JDialog(owner, title != null ? title : q.t("setup.title"), java.awt.Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { Consumer<Profile> x = q.done; q.done = null; if (x != null) x.accept(null); } });
    d.setContentPane(q); d.setResizable(false);
    d.pack(); fitScreen(d); d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(q.next);
    d.setVisible(true);
    SwingUtilities.invokeLater(q.next::requestFocusInWindow);
    return d;
  }
  /** The boxes question alone, in a dialog of its own over {@code owner} (a player who answered the Quick setup before
   *  v0.114.0 asked it). {@code done} gets the answers (only {@link Profile#owned} and ownedAsked are new), or null when
   *  the player closes it. Nothing is applied to the game. */
  public static JDialog boxesDialog(Window owner, QuickSetupGame game, Strings strings, Consumer<Profile> done) {
    QuickSetup q = new QuickSetup(game, strings, null, null, true);
    q.done = done;
    JDialog d = new JDialog(owner, q.t("setup.boxes.title"), java.awt.Dialog.ModalityType.MODELESS);
    d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { Consumer<Profile> x = q.done; q.done = null; if (x != null) x.accept(null); } });
    d.setContentPane(q); d.setResizable(false); d.pack(); d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(q.next); d.setVisible(true);
    return d;
  }
  /** The tallest page sets the window's height, so it never jumps between pages; kept inside the screen. */
  static void fitScreen(JDialog d) {
    QuickSetup q = (QuickSetup) d.getContentPane(); int keep = q.page, h = 0, w = 0;
    for (int i = 0; i < q.pages.size(); i++) { q.go(i); d.pack(); h = Math.max(h, d.getHeight()); w = Math.max(w, d.getWidth()); }
    boolean more = q.moreNames; q.moreNames = true; q.go(q.pages.indexOf("me")); d.pack(); h = Math.max(h, d.getHeight()); q.moreNames = more;
    if (q.pages.contains("opponent")) { Profile.Opponent o = q.p.opponent; q.p.opponent = Profile.Opponent.SOLO; q.go(q.pages.indexOf("opponent")); d.pack(); h = Math.max(h, d.getHeight()); w = Math.max(w, d.getWidth()); q.p.opponent = o; }
    q.go(keep);
    Rectangle s = GraphicsEnvironment.isHeadless() ? new Rectangle(0, 0, 1440, 875) : GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    d.setSize(Math.min(w, s.width), Math.min(h, s.height));
  }

  /** The About page's button that runs the Quick setup again (Mark, 22 Nov 2026): add it to {@code FrontDoor.Spec.buttons}. */
  public static FrontDoor.Action aboutButton(Strings strings, Runnable open) {
    return FrontDoor.Action.closing(SetupStrings.t((k, x) -> strings == null ? null : strings.t(k, x), "setup.aboutButton"),
        SetupStrings.t((k, x) -> strings == null ? null : strings.t(k, x), "setup.aboutTip"), open).always();
  }

  /** Every named component under {@code c} (tests). */
  public static Component named(java.awt.Container c, String name) {
    for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; if (k instanceof java.awt.Container) { Component f = named((java.awt.Container) k, name); if (f != null) return f; } }
    return null;
  }
}
