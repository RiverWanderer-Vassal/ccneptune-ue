package ccue.ui;

import ccue.setup.Profile;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.*;

/**
 * The Guest welcome (Mark, 3 Dec 2026: "let's have an intro to the module for the guest users. fire it every time with
 * an option to skip and simple choices as to how they want to see their game (two or three buttons at the most). the
 * privacy / data collection notice should be brief, to the point and calm"; then: "the intro should identify the key
 * parts of the interface - buttons on screen etc. Not a game playing tutorial but a 'Get you up and running' tour of the
 * main features that players need to use and know about; assume transferring from Vassal v4/5").
 *
 * <p>Shown by every Guest Module each time it opens, before the Start Screen (standards, "The Guest welcome"). Four
 * short pages, with Skip on every one:
 * <ol>
 *   <li><b>Welcome</b>: what the Guest is (it joins games; a full-module player sets them up), the one big change from
 *       the v4 and v5 modules (the module plays by the rules: click, it does the rest), and a calm two-line note on the
 *       data the module sends, with the full Privacy notice a click away.</li>
 *   <li><b>How would you like to see your game?</b> Two or three big picture buttons (the game's own unit art in each
 *       look: Blocks, Figures, Labels). One click chooses it and goes on.</li>
 *   <li><b>The game window</b>: a drawing of the window with numbered parts; pointing at a part's line lights it.</li>
 *   <li><b>Good to know</b>: the few keys and menus a Vassal player needs to know are different or new.</li>
 * </ol>
 * The game supplies its pictures, looks, window parts and tips ({@link Spec}); words come from the game's strings,
 * else the English here ({@link #EN}).
 */
public final class GuestIntro {
  private GuestIntro() {}

  // ------------------------------------------------------------------ what the game supplies

  /** One way of drawing the units: the look, its picture (the game's own art), and a few words. */
  public static final class Look {
    public final Profile.Units units; public final String name, line; public final Image picture;
    public Look(Profile.Units units, String name, String line, Image picture) { this.units = units; this.name = name; this.line = line; this.picture = picture; }
  }

  /** What a part of the window looks like in the drawing. */
  public enum Kind { HAND, BARS, PROMPT, BATTLEFIELD, MAP_BUTTONS, IN_PLAY, LOG, BUTTONS }

  /** A numbered part of the game window: where it is (fractions of the window), its name and what it is for. */
  public static final class Part {
    public final Kind kind; public final double x, y, w, h; public final String title, text;
    public Part(Kind kind, double x, double y, double w, double h, String title, String text) { this.kind = kind; this.x = x; this.y = y; this.w = w; this.h = h; this.title = title; this.text = text; }
  }

  /** A tip on the last page: a key or menu in a small box, and a sentence. */
  public static final class Tip {
    public final String key, text;
    public Tip(String key, String text) { this.key = key; this.text = text; }
  }

  /** Everything the welcome shows. */
  public static final class Spec {
    /** The game's name ("Commands & Colors: Napoleonics") and the version. */
    public String game = "", version = "";
    /** The module's picture (the About picture), or null. */
    public Image picture;
    /** The looks offered (two or three), in order. */
    public final List<Look> looks = new ArrayList<>();
    /** The look in use now (marked on its button). */
    public Profile.Units current = Profile.Units.BLOCKS;
    /** Called on the event thread with the look chosen (set the game's preference only; quick). */
    public Consumer<Profile.Units> choose = u -> { };
    /** The window's parts, numbered in order; {@link #standardWindow} gives the UE layout. */
    public final List<Part> parts = new ArrayList<>();
    /** The last page's tips; {@link #standardTips} gives the usual ones. */
    public final List<Tip> tips = new ArrayList<>();
    /** The two sides' colours in the drawing (the bars and the blocks). */
    public Color sideA = new Color(0x2f4f8f), sideB = new Color(0xa3261c);
    /** The battlefield's colour in the drawing. */
    public Color ground = new Color(0xd9c98f);
    /** The game's words (key, args) or null for English; and its plain lookup for the Privacy notice. */
    public BiFunction<String, Object[], String> words;
    public Function<String, String> privacy;
    /** Shown once the welcome closes, however it closes (the Start Screen). */
    public Runnable after = () -> { };

    /** The game's words for key, else the English. */
    public String t(String key, Object... args) { return GuestIntro.t(words, key, args); }
    /** Adds the look with its usual name and line (intro.look.blocks / figures / labels), if there is a picture. */
    public Spec look(Profile.Units u, Image picture) {
      if (picture == null) return this;
      String k = u == Profile.Units.BLOCKS ? "blocks" : u == Profile.Units.FIGURES ? "figures" : "labels";
      looks.add(new Look(u, t("intro.look." + k), t("intro.look." + k + "Line"), picture));
      return this;
    }
  }

  /**
   * The UE game window as CCN, CCA and CCSB lay it out (1440 x 875 benchmark): the hand down the left, the two sides'
   * bars across the top, the prompt line under them, the battlefield with its map buttons, and on the right the cards
   * in play, the Battle log and the buttons. {@code buttons} names the game's own buttons under the log
   * ("Undo, Redo, Display…, More…").
   */
  public static List<Part> standardWindow(Spec s, String buttons) {
    List<Part> p = new ArrayList<>();
    p.add(new Part(Kind.BARS, 0.065, 0.0, 0.77, 0.057, s.t("intro.part.bars"), s.t("intro.part.barsText")));
    p.add(new Part(Kind.PROMPT, 0.065, 0.057, 0.77, 0.05, s.t("intro.part.prompt"), s.t("intro.part.promptText")));
    p.add(new Part(Kind.HAND, 0.0, 0.42, 0.06, 0.58, s.t("intro.part.hand"), s.t("intro.part.handText")));
    p.add(new Part(Kind.BATTLEFIELD, 0.065, 0.107, 0.77, 0.893, s.t("intro.part.battlefield"), s.t("intro.part.battlefieldText")));
    p.add(new Part(Kind.MAP_BUTTONS, 0.795, 0.12, 0.03, 0.22, s.t("intro.part.mapButtons"), s.t("intro.part.mapButtonsText")));
    p.add(new Part(Kind.IN_PLAY, 0.842, 0.0, 0.158, 0.235, s.t("intro.part.inPlay"), s.t("intro.part.inPlayText")));
    p.add(new Part(Kind.LOG, 0.842, 0.24, 0.158, 0.68, s.t("intro.part.log"), s.t("intro.part.logText")));
    p.add(new Part(Kind.BUTTONS, 0.842, 0.925, 0.158, 0.075, s.t("intro.part.buttons"), s.t("intro.part.buttonsText", buttons)));
    return p;
  }

  /** The usual tips: joining, Undo, comments (F8), the rule books, and reporting a problem. */
  public static List<Tip> standardTips(Spec s, boolean comments) {
    List<Tip> t = new ArrayList<>();
    t.add(new Tip(s.t("intro.tip.joinKey"), s.t("intro.tip.join")));
    t.add(new Tip(s.t("intro.tip.undoKey"), s.t("intro.tip.undo")));
    t.add(new Tip(s.t("intro.tip.hoverKey"), s.t("intro.tip.hover")));
    if (comments) t.add(new Tip(s.t("intro.tip.commentKey"), s.t("intro.tip.comment")));
    t.add(new Tip(s.t("intro.tip.rulesKey"), s.t("intro.tip.rules")));
    t.add(new Tip(s.t("intro.tip.reportKey"), s.t("intro.tip.report")));
    return t;
  }

  // ------------------------------------------------------------------ the words (English)

  /** The English words; a game copies them into its translations, and {@link #t} falls back to these. */
  public static final Map<String, String> EN;
  static {
    String[][] w = {
      { "intro.window", "Welcome" }, { "intro.menu", "Welcome to the Guest edition…" },
      { "intro.skip", "Skip" }, { "intro.skipTip", "Close the welcome and go to the Start Screen. It shows again next time you open the module." },
      { "intro.back", "Back" }, { "intro.next", "Next" }, { "intro.done", "Let's go" },
      { "intro.step", "{0} of {1}" },

      { "intro.welcome.title", "Welcome to the Guest edition" },
      { "intro.welcome.sub", "{0} · Ultimate Edition for Vassal · v{1}" },
      { "intro.welcome.what", "The Guest edition is for joining games. A player with the full module sets up the battle; you join it on the Vassal server with <b>Join a game</b>, or open the game file they send you. The battlefield, the rules and the screens are the same as theirs." },
      { "intro.welcome.v45head", "Coming from the v4 or v5 module?" },
      { "intro.welcome.v45", "This module knows the rules. Click a unit, then where it goes or what it attacks: the module moves it, rolls the dice, takes off the losses, makes the retreats and keeps the score. There are no counters to drag into place and no dice to roll by hand, and it will not let a rule be broken by mistake." },
      { "intro.welcome.tour", "The next pages take a minute: how you'd like to see the battlefield, the parts of the game window, and a few things to know." },
      { "intro.data.head", "Your data" },
      { "intro.data.text", "Like most online games, the module sends a little standard information: the dice of games played with online dice (kept without your name), a check for a newer version, and, when you choose to send one as a game closes or after a crash, a test report with its log and the players' comments (the game files kept private). Anything you choose to send with a problem report goes too. It is used only to improve the module and so that your feedback reaches us, and it is never sold." },

      { "intro.look.title", "How would you like to see your game?" },
      { "intro.look.sub", "Pick one to carry on. {0} changes it at any time in a game." },
      { "intro.look.now", "In use now" }, { "intro.look.where", "Display…" },
      { "intro.look.blocks", "Blocks" }, { "intro.look.blocksLine", "Wooden blocks with stickers, as on the table" },
      { "intro.look.figures", "Figures" }, { "intro.look.figuresLine", "Painted figures standing on the battlefield" },
      { "intro.look.labels", "Labels" }, { "intro.look.labelsLine", "Flat counters, like the classic v4 module" },

      { "intro.window.title", "The game window" },
      { "intro.window.sub", "Point at a line to see where that part is." },
      { "intro.part.bars", "The two sides" },
      { "intro.part.barsText", "Who is playing which side, whose turn it is, and each side's Victory Banners." },
      { "intro.part.prompt", "What to do next" },
      { "intro.part.promptText", "This line always says what the game is waiting for, and holds the buttons for it: green goes on, blue adds something, hollow declines." },
      { "intro.part.hand", "Your hand" },
      { "intro.part.handText", "Your Command cards. Click one to play it; it rises, and the line above the battlefield guides you on. Only you see your hand." },
      { "intro.part.battlefield", "The battlefield" },
      { "intro.part.battlefieldText", "Click a unit, then the hex to move to or the enemy to attack. Hover over anything for its card. Drag to move the view." },
      { "intro.part.mapButtons", "Map buttons" },
      { "intro.part.mapButtonsText", "Zoom in and out, the whole battlefield, the battlefield in a window of its own, and the line of sight tool (the eye)." },
      { "intro.part.inPlay", "In play and the deck" },
      { "intro.part.inPlayText", "The card being played, the cards left in the deck and the discards." },
      { "intro.part.log", "Battle log" },
      { "intro.part.logText", "Everything that happens, in words, with the dice. The scenario's special rules are at the top." },
      { "intro.part.buttons", "Buttons" },
      { "intro.part.buttonsText", "{0}." },

      { "intro.tips.title", "Good to know" },
      { "intro.tips.sub", "The few things a Vassal player will find different or new." },
      { "intro.tip.joinKey", "Join a game" },
      { "intro.tip.join", "On the Start Screen: it lists the games open on the server. Pick one and take the free side. The chat works as in any Vassal module." },
      { "intro.tip.undoKey", "Ctrl+Z  ·  Cmd+Z" },
      { "intro.tip.undo", "Back (the curved arrow) takes back your last action; Reset beside it starts the phase again. Neither goes past dice rolled, a card drawn or the other side's answer." },
      { "intro.tip.hoverKey", "Hover" },
      { "intro.tip.hover", "Rest the pointer on a unit, a Leader, a hex or a card to see its rules: how it moves and battles, and what the terrain does." },
      { "intro.tip.commentKey", "F8" },
      { "intro.tip.comment", "Comment on the last move: a bug, a rule, an idea. It goes into the game's log, so it reaches us with the game." },
      { "intro.tip.rulesKey", "Help › Rules" },
      { "intro.tip.rules", "The rule books and player aids, in the module." },
      { "intro.tip.reportKey", "Help › Report an issue" },
      { "intro.tip.report", "Something wrong? Send it from here with the game attached. No account needed." },
    };
    Map<String, String> m = new LinkedHashMap<>();
    for (String[] e : w) m.put(e[0], e[1]);
    EN = Collections.unmodifiableMap(m);
  }

  /** The game's words for key, else the English, formatted with args. */
  public static String t(BiFunction<String, Object[], String> game, String key, Object... args) {
    String g = null; try { g = game == null ? null : game.apply(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key); if (en == null) return key;
    return args == null || args.length == 0 ? en : new MessageFormat(en.replace("'", "''"), Locale.ENGLISH).format(args);
  }

  // ------------------------------------------------------------------ the window

  static final Color NAVY = FrontDoor.NAVY, CREAM = FrontDoor.CREAM, GOLD = FrontDoor.GOLD;
  static final Color INK = new Color(0x2b2418), SOFT = new Color(0x5a4f3c), PAPER = new Color(0xfbf6e9), RULE = new Color(0xd8ccae);
  /** The window's size: well inside the 13" laptop benchmark (1440 x 875). */
  static final int W = 940, H = 640;

  /** Opens the welcome (modal) over owner; {@link Spec#after} runs once it closes. Returns the dialog (for checks). */
  public static JDialog show(Window owner, Spec s) {
    JDialog d = build(owner, s);
    d.setVisible(true);
    return d;
  }

  /** The dialog, not yet shown (tests and screenshots). */
  public static JDialog build(Window owner, Spec s) {
    JDialog d = new JDialog(owner, s.t("intro.window"), Dialog.ModalityType.APPLICATION_MODAL);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    Pages p = new Pages(d, s);
    d.setContentPane(p);
    d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    d.addWindowListener(new WindowAdapter() {
      boolean done;
      @Override public void windowClosed(WindowEvent e) { if (!done) { done = true; if (s.after != null) s.after.run(); } }
    });
    d.pack();
    d.setSize(W, H);
    d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(p.next);
    return d;
  }

  /** The pages, the dots and the buttons. */
  static final class Pages extends JPanel {
    final JDialog d; final Spec s;
    final CardLayout cards = new CardLayout(); final JPanel deck = new JPanel(cards);
    final List<String> names = new ArrayList<>();
    final JButton skip, back, next; final JLabel step = new JLabel();
    int at;

    Pages(JDialog d, Spec s) {
      super(new BorderLayout());
      this.d = d; this.s = s;
      setBackground(PAPER);
      page("welcome", welcome());
      if (s.looks.size() >= 2) page("look", looks());
      if (!s.parts.isEmpty()) page("window", window());
      if (!s.tips.isEmpty()) page("tips", tips());
      deck.setOpaque(false);
      add(deck, BorderLayout.CENTER);
      skip = PromptKit.button(s.t("intro.skip"), PromptKit.Role.DECLINE, null, d::dispose);
      skip.setToolTipText(s.t("intro.skipTip"));
      back = PromptKit.button(s.t("intro.back"), PromptKit.Role.DECLINE, null, () -> go(at - 1));
      next = PromptKit.button(s.t("intro.next"), PromptKit.Role.GO, null, () -> { if (at + 1 >= names.size()) d.dispose(); else go(at + 1); });
      step.setForeground(SOFT); step.setFont(step.getFont().deriveFont(13f));
      JPanel foot = new JPanel(new BorderLayout());
      foot.setBackground(CREAM);
      foot.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, RULE), BorderFactory.createEmptyBorder(10, 18, 10, 18)));
      JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); left.setOpaque(false); left.add(skip);
      JPanel mid = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8)); mid.setOpaque(false); mid.add(step);
      JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, PromptKit.GAP, 0)); right.setOpaque(false); right.add(back); right.add(next);
      foot.add(left, BorderLayout.WEST); foot.add(mid, BorderLayout.CENTER); foot.add(right, BorderLayout.EAST);
      add(foot, BorderLayout.SOUTH);
      go(0);
    }

    void page(String name, JComponent c) { names.add(name); deck.add(c, name); }

    void go(int i) {
      at = Math.max(0, Math.min(names.size() - 1, i));
      cards.show(deck, names.get(at));
      back.setVisible(at > 0);
      PromptKit.setText(next, s.t(at == names.size() - 1 ? "intro.done" : "intro.next"));
      step.setText(s.t("intro.step", at + 1, names.size()));
      revalidate(); repaint();
    }
    String page() { return names.get(at); }

    // ---------------------------------------------------------------- pages

    JComponent welcome() {
      JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false);
      // a navy band with the picture and the title
      JPanel band = new JPanel(new BorderLayout(18, 0)) {
        @Override protected void paintComponent(Graphics g) { g.setColor(NAVY); g.fillRect(0, 0, getWidth(), getHeight()); }
      };
      band.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
      if (s.picture != null) band.add(new JLabel(new ImageIcon(scaled(s.picture, 260, 170))), BorderLayout.WEST);
      JPanel titles = new JPanel(); titles.setOpaque(false); titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
      JLabel t = new JLabel(s.t("intro.welcome.title")); t.setForeground(GOLD); t.setFont(t.getFont().deriveFont(Font.BOLD, 26f));
      JLabel sub = para(esc(s.t("intro.welcome.sub", s.game, s.version)), 14f, CREAM, s.picture != null ? W - 360 : W - 80); sub.setFont(sub.getFont().deriveFont(Font.BOLD));
      JLabel tour = para(esc(s.t("intro.welcome.tour")), 13f, CREAM, s.picture != null ? W - 360 : W - 80); tour.setForeground(new Color(0xc9c2ad)); tour.setFont(tour.getFont().deriveFont(Font.ITALIC));
      titles.add(Box.createVerticalGlue()); titles.add(t); titles.add(Box.createVerticalStrut(6)); titles.add(sub); titles.add(Box.createVerticalStrut(12)); titles.add(tour); titles.add(Box.createVerticalGlue());
      band.add(titles, BorderLayout.CENTER);
      p.add(band, BorderLayout.NORTH);

      JPanel body = new JPanel(); body.setOpaque(false); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
      body.setBorder(BorderFactory.createEmptyBorder(16, 24, 8, 24));
      body.add(para(s.t("intro.welcome.what"), 15f, INK, W - 60));
      body.add(Box.createVerticalStrut(12));
      JPanel v45 = new JPanel(new BorderLayout()); v45.setBackground(CREAM); v45.setAlignmentX(0f);
      v45.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 4, 0, 0, GOLD.darker()), BorderFactory.createEmptyBorder(10, 14, 10, 14)));
      v45.add(para("<b>" + esc(s.t("intro.welcome.v45head")) + "</b><br>" + s.t("intro.welcome.v45"), 14f, INK, W - 96), BorderLayout.CENTER);
      v45.setMaximumSize(new Dimension(W, v45.getPreferredSize().height));
      body.add(v45);
      body.add(Box.createVerticalGlue());
      p.add(body, BorderLayout.CENTER);

      // the data note: small and quiet, with the full notice one click away
      JPanel data = new JPanel(new BorderLayout(10, 0)); data.setOpaque(false);
      data.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 24, 10, 24),
        BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, RULE), BorderFactory.createEmptyBorder(8, 0, 0, 0))));
      data.add(para("<b>" + esc(s.t("intro.data.head")) + ".</b> " + esc(s.t("intro.data.text")), 12f, SOFT, W - 170), BorderLayout.CENTER);
      if (s.privacy != null) {
        JButton more = PrivacyNotice.link(s.privacy, new Color(0x2f5d8a));
        more.addActionListener(e -> PrivacyNotice.show(d, s.privacy));
        JPanel w = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); w.setOpaque(false); w.add(more);
        data.add(w, BorderLayout.EAST);
      }
      p.add(data, BorderLayout.SOUTH);
      return p;
    }

    JComponent looks() {
      JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false);
      p.setBorder(BorderFactory.createEmptyBorder(22, 28, 16, 28));
      p.add(heading(s.t("intro.look.title"), s.t("intro.look.sub", s.t("intro.look.where"))), BorderLayout.NORTH);
      JPanel row = new JPanel(new GridLayout(1, s.looks.size(), 18, 0)); row.setOpaque(false);
      row.setBorder(BorderFactory.createEmptyBorder(24, 0, 10, 0));
      for (Look l : s.looks) row.add(new LookButton(l, l.units == s.current, s.t("intro.look.now"), () -> { s.current = l.units; s.choose.accept(l.units); go(at + 1); }));
      JPanel wrap = new JPanel(new BorderLayout()); wrap.setOpaque(false); wrap.add(row, BorderLayout.NORTH);
      p.add(wrap, BorderLayout.CENTER);
      return p;
    }

    JComponent window() {
      JPanel p = new JPanel(new BorderLayout(18, 0)); p.setOpaque(false);
      p.setBorder(BorderFactory.createEmptyBorder(22, 28, 12, 28));
      p.add(heading(s.t("intro.window.title"), s.t("intro.window.sub")), BorderLayout.NORTH);
      Sketch sk = new Sketch(s);
      JPanel list = new JPanel(); list.setOpaque(false); list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
      for (int i = 0; i < s.parts.size(); i++) {
        Part pt = s.parts.get(i); int n = i;
        JPanel line = new JPanel(new BorderLayout(8, 0)) {
          @Override protected void paintComponent(Graphics g) { if (sk.lit == n) { g.setColor(new Color(0xe3ecfa)); g.fillRect(0, 0, getWidth(), getHeight()); } }
        };
        line.setOpaque(false); line.setAlignmentX(0f);
        line.setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
        line.add(new Badge(n + 1, 20), BorderLayout.WEST);
        line.add(para("<b>" + esc(pt.title) + ".</b> " + esc(pt.text), 12.5f, INK, 318), BorderLayout.CENTER);
        MouseAdapter hover = new MouseAdapter() {
          @Override public void mouseEntered(MouseEvent e) { sk.lit = n; sk.repaint(); list.repaint(); }
          @Override public void mouseExited(MouseEvent e) { if (!line.contains(SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), line))) { sk.lit = -1; sk.repaint(); list.repaint(); } }
        };
        line.addMouseListener(hover);
        for (Component c : line.getComponents()) c.addMouseListener(hover);
        list.add(line); list.add(Box.createVerticalStrut(2));
      }
      sk.onLight = () -> list.repaint();
      JPanel left = new JPanel(new GridBagLayout()); left.setOpaque(false); left.add(sk);
      p.add(left, BorderLayout.CENTER);
      JScrollPane sp = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
      sp.setBorder(BorderFactory.createEmptyBorder()); sp.setOpaque(false); sp.getViewport().setOpaque(false);
      sp.setPreferredSize(new Dimension(370, 400));
      sp.getVerticalScrollBar().setUnitIncrement(16);
      p.add(sp, BorderLayout.EAST);
      return p;
    }

    JComponent tips() {
      JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false);
      p.setBorder(BorderFactory.createEmptyBorder(22, 28, 12, 28));
      p.add(heading(s.t("intro.tips.title"), s.t("intro.tips.sub")), BorderLayout.NORTH);
      JPanel grid = new JPanel(new GridBagLayout()); grid.setOpaque(false);
      grid.setBorder(BorderFactory.createEmptyBorder(18, 0, 0, 0));
      GridBagConstraints c = new GridBagConstraints(); c.gridy = 0; c.insets = new Insets(0, 0, 14, 16); c.anchor = GridBagConstraints.NORTHWEST;
      for (Tip t : s.tips) {
        c.gridx = 0; c.weightx = 0; c.fill = GridBagConstraints.HORIZONTAL; grid.add(new KeyCap(t.key), c);
        c.gridx = 1; c.weightx = 1; grid.add(para(esc(t.text), 14f, INK, W - 56 - 196 - 20), c);
        c.gridy++;
      }
      JPanel wrap = new JPanel(new BorderLayout()); wrap.setOpaque(false); wrap.add(grid, BorderLayout.NORTH);
      p.add(wrap, BorderLayout.CENTER);
      return p;
    }

    JComponent heading(String title, String sub) {
      JPanel h = new JPanel(); h.setOpaque(false); h.setLayout(new BoxLayout(h, BoxLayout.Y_AXIS));
      JLabel t = new JLabel(title); t.setForeground(NAVY); t.setFont(t.getFont().deriveFont(Font.BOLD, 24f)); t.setAlignmentX(0f);
      h.add(t); h.add(Box.createVerticalStrut(4));
      JLabel l = para(esc(sub), 14f, SOFT, W - 60); l.setAlignmentX(0f); h.add(l);
      return h;
    }
  }

  // ------------------------------------------------------------------ parts

  /** A look's big button: the picture on a parchment hex, the name, a line, and "In use now" on the current one. */
  static final class LookButton extends JComponent {
    final Look look; final boolean now; final Runnable pick; final String nowWord; boolean over, down;
    LookButton(Look look, boolean now, String nowWord, Runnable pick) {
      this.look = look; this.now = now; this.pick = pick; this.nowWord = nowWord;
      setPreferredSize(new Dimension(250, 330)); setFocusable(true);
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      setToolTipText(look.line);
      addMouseListener(new MouseAdapter() {
        @Override public void mouseEntered(MouseEvent e) { over = true; repaint(); }
        @Override public void mouseExited(MouseEvent e) { over = false; down = false; repaint(); }
        @Override public void mousePressed(MouseEvent e) { down = true; repaint(); }
        @Override public void mouseReleased(MouseEvent e) { boolean was = down; down = false; repaint(); if (was && contains(e.getPoint())) pick.run(); }
      });
      addKeyListener(new KeyAdapter() { @Override public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_SPACE || e.getKeyCode() == KeyEvent.VK_ENTER) pick.run(); } });
      addFocusListener(new FocusAdapter() { @Override public void focusGained(FocusEvent e) { repaint(); } @Override public void focusLost(FocusEvent e) { repaint(); } });
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getWidth(), h = getHeight();
      RoundRectangle2D box = new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 18, 18);
      g.setColor(down ? new Color(0xefe5cc) : over ? Color.WHITE : new Color(0xfffcf4)); g.fill(box);
      boolean ring = now || over || isFocusOwner();
      g.setColor(ring ? PromptKit.GO : RULE); g.setStroke(new BasicStroke(ring ? 3f : 1.5f)); g.draw(box);
      // the hex, and the picture on it
      double cx = w / 2.0, cy = 118, r = 92;
      Path2D hex = new Path2D.Double();
      for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i + 30); double x = cx + r * Math.cos(a), y = cy + r * Math.sin(a); if (i == 0) hex.moveTo(x, y); else hex.lineTo(x, y); }
      hex.closePath();
      g.setColor(new Color(0xe6d7a8)); g.fill(hex); g.setColor(new Color(0xb9a46c)); g.setStroke(new BasicStroke(2f)); g.draw(hex);
      if (look.picture != null) {
        int pw = look.picture.getWidth(null), ph = look.picture.getHeight(null);
        double k = Math.min(140.0 / pw, 130.0 / ph);
        int dw = (int) Math.round(pw * k), dh = (int) Math.round(ph * k);
        g.drawImage(look.picture, (int) (cx - dw / 2.0), (int) (cy - dh / 2.0), dw, dh, null);
      }
      // the name and line
      g.setColor(INK); g.setFont(getFont().deriveFont(Font.BOLD, 22f));
      FontMetrics fm = g.getFontMetrics();
      g.drawString(look.name, (int) (cx - fm.stringWidth(look.name) / 2.0), 248);
      g.setFont(getFont().deriveFont(13.5f)); g.setColor(SOFT);
      int y = 272;
      for (String line : wrap(look.line, g.getFontMetrics(), w - 36)) { fm = g.getFontMetrics(); g.drawString(line, (int) (cx - fm.stringWidth(line) / 2.0), y); y += fm.getHeight(); }
      if (now) {
        String tag = nowWord;
        g.setFont(getFont().deriveFont(Font.BOLD, 11.5f)); fm = g.getFontMetrics();
        int tw = fm.stringWidth(tag) + 16, th = 20;
        g.setColor(PromptKit.GO); g.fill(new RoundRectangle2D.Double(w - tw - 12, 12, tw, th, 10, 10));
        g.setColor(Color.WHITE); g.drawString(tag, w - tw - 4, 12 + 14);
      }
      g.dispose();
    }
  }

  /** The drawing of the game window, numbered; a lit part is outlined in the tour blue. */
  static final class Sketch extends JComponent {
    final Spec s; int lit = -1; Runnable onLight;
    static final int SW = 470, SH = 286;   // 1440 x 875 scaled
    Sketch(Spec s) {
      this.s = s; setPreferredSize(new Dimension(SW + 8, SH + 8));
      addMouseMotionListener(new MouseMotionAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          int n = -1;
          for (int i = s.parts.size() - 1; i >= 0; i--) if (rect(s.parts.get(i)).contains(e.getPoint())) { n = i; break; }
          if (n != lit) { lit = n; repaint(); if (onLight != null) onLight.run(); }
          Part p = n < 0 ? null : s.parts.get(n); setToolTipText(p == null ? null : p.title);
        }
      });
      addMouseListener(new MouseAdapter() { @Override public void mouseExited(MouseEvent e) { if (lit >= 0) { lit = -1; repaint(); if (onLight != null) onLight.run(); } } });
    }
    Rectangle2D rect(Part p) { return new Rectangle2D.Double(4 + p.x * SW, 4 + p.y * SH, p.w * SW, p.h * SH); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(new Color(0x1d2433)); g.fill(new RoundRectangle2D.Double(0, 0, SW + 8, SH + 8, 10, 10));
      g.setColor(new Color(0x2a2f3a)); g.fillRect(4, 4, SW, SH);
      for (Part p : s.parts) draw(g, p, rect(p));
      for (int i = 0; i < s.parts.size(); i++) {
        Rectangle2D r = rect(s.parts.get(i));
        if (i == lit) { TourHighlight.outline(g, new RoundRectangle2D.Double(r.getX() + 1, r.getY() + 1, r.getWidth() - 2, r.getHeight() - 2, 6, 6), 1f); }
      }
      for (int i = 0; i < s.parts.size(); i++) {
        Rectangle2D r = rect(s.parts.get(i)); Point2D at = badgeAt(s.parts.get(i), r);
        Badge.paint(g, i + 1, at.getX(), at.getY(), 18, i == lit);
      }
      g.dispose();
    }
    static Point2D badgeAt(Part p, Rectangle2D r) {
      switch (p.kind) {
        case HAND: return new Point2D.Double(r.getCenterX(), r.getY() + 14);
        case MAP_BUTTONS: return new Point2D.Double(r.getX() - 12, r.getY() + 12);
        case BATTLEFIELD: return new Point2D.Double(r.getX() + r.getWidth() * 0.42, r.getCenterY());
        case BARS: return new Point2D.Double(r.getX() + r.getWidth() * 0.5, r.getCenterY());
        case PROMPT: return new Point2D.Double(r.getX() + r.getWidth() * 0.62, r.getCenterY());
        default: return new Point2D.Double(r.getCenterX(), r.getCenterY());
      }
    }
    void draw(Graphics2D g, Part p, Rectangle2D r) {
      double x = r.getX(), y = r.getY(), w = r.getWidth(), h = r.getHeight();
      switch (p.kind) {
        case BARS: {
          g.setColor(s.sideA); g.fill(new Rectangle2D.Double(x, y, w * 0.52, h));
          g.setColor(s.sideB); g.fill(new Rectangle2D.Double(x + w * 0.52, y, w * 0.48, h));
          g.setColor(new Color(255, 255, 255, 70));
          for (int i = 0; i < 6; i++) { g.fill(new Rectangle2D.Double(x + w * 0.22 + i * 9, y + h * 0.35, 6, h * 0.45)); g.fill(new Rectangle2D.Double(x + w * 0.62 + i * 9, y + h * 0.35, 6, h * 0.45)); }
          g.setColor(GOLD); g.setStroke(new BasicStroke(1.5f)); g.draw(new Rectangle2D.Double(x + 1, y + 1, w * 0.52 - 2, h - 2));
          break;
        }
        case PROMPT: {
          g.setColor(new Color(0xf2ead8)); g.fill(r);
          g.setColor(new Color(0x9a8a6a)); g.fill(new Rectangle2D.Double(x + 8, y + h * 0.4, w * 0.36, 3));
          g.setColor(PromptKit.GO); g.fill(new RoundRectangle2D.Double(x + w * 0.74, y + 2.5, w * 0.1, h - 5, 5, 5));
          g.setColor(PromptKit.DECLINE_FACE); g.fill(new RoundRectangle2D.Double(x + w * 0.86, y + 2.5, w * 0.1, h - 5, 5, 5));
          g.setColor(PromptKit.DECLINE_EDGE); g.draw(new RoundRectangle2D.Double(x + w * 0.86, y + 2.5, w * 0.1, h - 5, 5, 5));
          break;
        }
        case HAND: {
          g.setColor(new Color(0x262a33)); g.fill(r);
          int n = 4; double cw = w - 6, chh = (h - 22) / n - 4;
          for (int i = 0; i < n; i++) {
            double cy = y + 4 + i * (chh + 4);
            g.setColor(new Color(0xefe3bc)); g.fill(new RoundRectangle2D.Double(x + 3, cy, cw, chh, 4, 4));
            g.setColor(new Color(0xb48a3c)); g.draw(new RoundRectangle2D.Double(x + 3, cy, cw, chh, 4, 4));
          }
          g.setColor(s.sideA); g.fill(new Rectangle2D.Double(x + 2, y + h - 16, w - 4, 14));
          break;
        }
        case BATTLEFIELD: {
          g.setColor(new Color(0x2a2f3a)); g.fill(r);
          double bx = x + 6, by = y + 8, bw = w - 12, bh = h - 16;
          g.setColor(s.ground); g.fill(new Rectangle2D.Double(bx, by, bw, bh));
          // a hex grid
          double hr = 11, hw = Math.sqrt(3) * hr;
          g.setColor(new Color(0, 0, 0, 40)); g.setStroke(new BasicStroke(0.8f));
          Shape was = g.getClip(); g.clip(new Rectangle2D.Double(bx, by, bw, bh));
          for (int row = 0; by + row * hr * 1.5 < by + bh + hr; row++)
            for (int col = -1; bx + col * hw < bx + bw + hw; col++) {
              double cx = bx + col * hw + (row % 2 == 1 ? hw / 2 : 0), cy = by + row * hr * 1.5;
              Path2D hx = new Path2D.Double();
              for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i + 30); double px = cx + hr * Math.cos(a), py = cy + hr * Math.sin(a); if (i == 0) hx.moveTo(px, py); else hx.lineTo(px, py); }
              hx.closePath(); g.draw(hx);
            }
          // a few units of each side
          int[][] a = { { 3, 9 }, { 6, 9 }, { 9, 9 }, { 12, 10 }, { 15, 9 }, { 18, 10 } }, b = { { 4, 2 }, { 8, 3 }, { 11, 2 }, { 14, 3 }, { 17, 2 } };
          for (int[] u : a) unit(g, bx + u[0] * hw * 0.55, by + u[1] * hr * 1.5 * 0.95, s.sideA);
          for (int[] u : b) unit(g, bx + u[0] * hw * 0.55, by + u[1] * hr * 1.5 * 0.95, s.sideB);
          g.setClip(was);
          break;
        }
        case MAP_BUTTONS: {
          int n = 5; double bh = (h - (n - 1) * 3) / n;
          for (int i = 0; i < n; i++) {
            RoundRectangle2D b = new RoundRectangle2D.Double(x, y + i * (bh + 3), w, bh, 4, 4);
            g.setColor(new Color(0xf7f7f2)); g.fill(b); g.setColor(new Color(0x8a8a80)); g.draw(b);
          }
          break;
        }
        case IN_PLAY: {
          g.setColor(new Color(0x23402c)); g.fill(r);
          g.setColor(new Color(0x5d7a62)); g.draw(new RoundRectangle2D.Double(x + 4, y + 10, w * 0.5, h - 16, 5, 5));
          g.setColor(new Color(0x8a2a22)); g.fill(new RoundRectangle2D.Double(x + w * 0.62, y + 12, w * 0.15, h * 0.4, 3, 3));
          g.setColor(new Color(0xefe3bc)); g.fill(new RoundRectangle2D.Double(x + w * 0.8, y + 12, w * 0.15, h * 0.4, 3, 3));
          break;
        }
        case LOG: {
          g.setColor(new Color(0xf2ead8)); g.fill(r);
          g.setColor(new Color(0x9a8a6a));
          for (double ly = y + 10; ly < y + h - 6; ly += 9) g.fill(new Rectangle2D.Double(x + 5, ly, (w - 10) * (0.55 + 0.4 * Math.abs(Math.sin(ly))), 2.2));
          break;
        }
        case BUTTONS: {
          g.setColor(new Color(0x2e3a2c)); g.fill(r);
          double bw = (w - 9) / 2, bh = (h - 9) / 2;
          for (int i = 0; i < 4; i++) {
            RoundRectangle2D b = new RoundRectangle2D.Double(x + 3 + (i % 2) * (bw + 3), y + 3 + (i / 2) * (bh + 3), bw, bh, 4, 4);
            g.setColor(Color.WHITE); g.fill(b);
          }
          break;
        }
        default:
      }
    }
    static void unit(Graphics2D g, double x, double y, Color c) {
      for (int i = 0; i < 3; i++) {
        double ux = x + (i % 2) * 6 - 3, uy = y + (i / 2) * 6 - 3;
        g.setColor(c); g.fill(new Rectangle2D.Double(ux, uy, 5.5, 5.5));
      }
    }
  }

  /** A numbered gold disc. */
  static final class Badge extends JComponent {
    final int n, size;
    Badge(int n, int size) { this.n = n; this.size = size; setPreferredSize(new Dimension(size + 2, size + 2)); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      paint(g, n, size / 2.0 + 1, size / 2.0 + 1, size, false);
      g.dispose();
    }
    static void paint(Graphics2D g, int n, double cx, double cy, double size, boolean lit) {
      Ellipse2D e = new Ellipse2D.Double(cx - size / 2, cy - size / 2, size, size);
      g.setColor(lit ? TourHighlight.BLUE : NAVY); g.fill(e);
      g.setColor(GOLD); g.setStroke(new BasicStroke(1.6f)); g.draw(e);
      g.setColor(Color.WHITE); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(size * 0.6)));
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      String s = Integer.toString(n); FontMetrics fm = g.getFontMetrics();
      g.drawString(s, (float) (cx - fm.stringWidth(s) / 2.0), (float) (cy + fm.getAscent() / 2.0 - 1.5));
    }
  }

  /** A key or menu name in a small box, as a key cap. */
  static final class KeyCap extends JLabel {
    KeyCap(String text) {
      super(text);
      setFont(getFont().deriveFont(Font.BOLD, 13f)); setForeground(NAVY);
      setOpaque(true); setBackground(CREAM); setHorizontalAlignment(CENTER);
      setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 1, 3, 1, new Color(0xb9a97f)), BorderFactory.createEmptyBorder(5, 10, 4, 10)));
    }
    @Override public Dimension getPreferredSize() { Dimension d = super.getPreferredSize(); return new Dimension(Math.max(d.width, 180), d.height); }
  }

  // ------------------------------------------------------------------ helpers

  static JLabel para(String html, float size, Color colour) { return para(html, size, colour, 0); }
  /**
   * A paragraph that wraps, never cut (standards "Wrap, never truncate"). With a width, it is laid out at exactly that
   * width (Swing's HTML View, not CSS, whose px do not match the screen's); with 0 it takes its container's width.
   */
  static JLabel para(String html, float size, Color colour, int width) {
    JLabel l = new JLabel("<html>" + html + "</html>") {
      @Override public Dimension getPreferredSize() {
        int w = width;
        if (w <= 0 && getParent() != null) { Insets in = getParent().getInsets(); w = getParent().getWidth() - in.left - in.right; }
        javax.swing.text.View v = (javax.swing.text.View) getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
        if (v == null || w <= 0) return super.getPreferredSize();
        v.setSize(w, 0);
        return new Dimension(w, (int) Math.ceil(v.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + 2);
      }
      @Override public Dimension getMinimumSize() { return width > 0 ? getPreferredSize() : super.getMinimumSize(); }
      @Override public Dimension getMaximumSize() { return new Dimension(width > 0 ? width : Integer.MAX_VALUE, getPreferredSize().height); }
    };
    l.setFont(l.getFont().deriveFont(size)); l.setForeground(colour); l.setAlignmentX(0f);
    l.setVerticalAlignment(SwingConstants.TOP);
    return l;
  }

  static String wrapHtml(String html, int width) { return "<html><body style='width:" + width + "px'>" + html + "</body></html>"; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  static List<String> wrap(String text, FontMetrics fm, int width) {
    List<String> out = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String w : text.split(" ")) {
      String tryLine = line.length() == 0 ? w : line + " " + w;
      if (fm.stringWidth(tryLine) > width && line.length() > 0) { out.add(line.toString()); line = new StringBuilder(w); }
      else line = new StringBuilder(tryLine);
    }
    if (line.length() > 0) out.add(line.toString());
    return out;
  }

  static Image scaled(Image im, int maxW, int maxH) {
    int w = im.getWidth(null), h = im.getHeight(null);
    double k = Math.min((double) maxW / w, (double) maxH / h);
    int dw = (int) Math.round(w * k), dh = (int) Math.round(h * k);
    java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(dw, dh, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(im, 0, 0, dw, dh, null); g.dispose();
    return out;
  }
}
