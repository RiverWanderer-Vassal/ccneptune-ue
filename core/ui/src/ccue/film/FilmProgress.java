package ccue.film;

import java.awt.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.function.BiFunction;
import javax.swing.*;

/**
 * The window shown while a film is made (core film standard "The film's progress window"; Mark, 18 Dec 2026, of CCN's
 * "Video" window with "Making the video: step 874 of 880" written across its bar: "video making caption should be above
 * the bar !! what might be a better name and more useful caption ?"). Titled "Making Video for Vassal: &lt;battle&gt;" (Mark, 18 Dec 2026); above the
 * bar, in words a player follows, where the film is: the opening titles and tour, "Turn 12 of 14", the result and
 * credits, then "Adding the music and sound…", with "about 2 minutes left" once the pace is known and "Game 1 of 2"
 * first in a match; never a count of steps. A Stop button beside the bar.
 *
 * <p>It reads the film maker's own lines ({@link FilmRun} prints them): {@code PROGRESS done total}, {@code TURN t n}
 * (the turn being filmed, from {@link FilmRun.Host#turn}) and {@code STAGE titles|battle|ending|sound}. A game whose film
 * maker prints only PROGRESS gets the same window, the battle shown as "Filming the battle".
 *
 * <p>{@link State} is the caption and the bar without a window (FilmProgressTest).
 */
public final class FilmProgress {
  /** The words, in English; a game translates them with its own keys of the same names (as StartStrings). */
  public static final Map<String, String> EN;
  static {
    String[][] s = {
      { "film.progress.title", "Making Video for Vassal: {0}" },
      { "film.progress.titleNone", "Making Video for Vassal" },
      { "film.progress.starting", "Setting up the battlefield…" },
      { "film.progress.titles", "The opening titles and the battlefield tour" },
      { "film.progress.battle", "Filming the battle" },
      { "film.progress.turn", "Turn {0} of {1}" },
      { "film.progress.ending", "The result and the credits" },
      { "film.progress.sound", "Adding the music and sound…" },
      { "film.progress.joining", "Joining the two games into one film…" },
      { "film.progress.game", "Game {0} of {1}" },
      { "film.progress.leftMin", "about {0} minutes left" },
      { "film.progress.leftOne", "about a minute left" },
      { "film.progress.leftLess", "less than a minute left" },
      { "film.progress.stop", "Stop" },
    };
    Map<String, String> m = new LinkedHashMap<>(); for (String[] r : s) m.put(r[0], r[1]); EN = Collections.unmodifiableMap(m);
  }
  /** The game's text for a key, else the English. */
  public static String t(BiFunction<String, Object[], String> game, String key, Object... args) {
    String g = null; try { g = game == null ? null : game.apply(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key); if (en == null) return key;
    return new MessageFormat(en, Locale.ENGLISH).format(args);
  }
  static final String SEP = "  ·  ";

  /** Where the film is, from the film maker's lines: the caption above the bar and the bar's value. */
  public static final class State {
    final BiFunction<String, Object[], String> tr;
    String stage = "starting"; boolean staged; int done, total, turn, turns, game = 1, games = 1;
    /** When the battle's first step was reported, and how far it was then (the pace is measured from there). */
    long t0 = -1; int d0;
    long nowMs;
    public State(BiFunction<String, Object[], String> tr) { this.tr = tr; }
    /** A match: this film is game {@code i} of {@code n}. */
    public void game(int i, int n) { game = i; games = Math.max(1, n); stage = "starting"; staged = false; done = total = turn = turns = 0; t0 = -1; }
    /** The two games' films being joined into one. */
    public void joining() { stage = "joining"; }
    /** One line from the film maker; true when it changed the window. */
    public boolean feed(String line, long nowMs) {
      this.nowMs = nowMs;
      String[] q = line.trim().split("\\s+");
      try {
        if (q[0].equals("PROGRESS") && q.length >= 3) {
          done = Integer.parseInt(q[1]); total = Integer.parseInt(q[2]);
          if (!staged) stage = "battle";   // a film maker that names no stages: its steps are the battle
          if (stage.equals("battle") && t0 < 0) { t0 = nowMs; d0 = done; }
          return true;
        }
        if (q[0].equals("TURN") && q.length >= 3) { turn = Integer.parseInt(q[1]); turns = Integer.parseInt(q[2]); return true; }
        if (q[0].equals("STAGE") && q.length >= 2) {
          stage = q[1]; staged = true;
          if (stage.equals("battle") && t0 < 0) { t0 = nowMs; d0 = done; }
          return true;
        }
      } catch (NumberFormatException e) { /* not ours */ }
      return false;
    }
    /** The bar runs only while the battle is filmed; otherwise it shows that work goes on. */
    public boolean indeterminate() { return !stage.equals("battle") || total <= 0; }
    public int value() { return done; }
    public int max() { return Math.max(1, total); }
    /** The words above the bar. */
    public String caption() {
      StringBuilder b = new StringBuilder();
      if (games > 1 && !stage.equals("joining")) b.append(t(tr, "film.progress.game", game, games)).append(SEP);
      switch (stage) {
        case "titles": b.append(t(tr, "film.progress.titles")); break;
        case "battle": b.append(turns > 0 && turn > 0 ? t(tr, "film.progress.turn", Math.min(turn, turns), turns) : t(tr, "film.progress.battle")); break;
        case "ending": b.append(t(tr, "film.progress.ending")); break;
        case "sound": b.append(t(tr, "film.progress.sound")); break;
        case "joining": b.append(t(tr, "film.progress.joining")); break;
        default: b.append(t(tr, "film.progress.starting"));
      }
      String left = left();
      if (left != null) b.append(SEP).append(left);
      return b.toString();
    }
    /** "about 2 minutes left", from the pace of the battle so far (the ending and the sound counted as a tenth more,
     *  and a match's later game as long as this one), once 5% of the battle and 15 s have passed; null until then. */
    String left() {
      if (!stage.equals("battle") || t0 < 0 || total <= 0) return null;
      long el = nowMs - t0; int did = done - d0;
      if (el < 15000 || did <= 0 || done < total * 0.05) return null;
      double perStep = (double) el / did, thisGame = perStep * (total - done) + perStep * total * 0.1;
      double ms = thisGame + (games - game) * perStep * total * 1.1;
      if (ms < 60000) return t(tr, "film.progress.leftLess");
      long min = Math.round(ms / 60000.0);
      return min <= 1 ? t(tr, "film.progress.leftOne") : t(tr, "film.progress.leftMin", min);
    }
  }

  final State state; final JDialog dlg; final JLabel caption = new JLabel(" "); final JProgressBar bar = new JProgressBar(0, 1);
  /** The window over {@code owner}, titled by the battle (null or empty: "Making the film"); Stop calls {@code stop}. */
  public FilmProgress(Window owner, String battle, BiFunction<String, Object[], String> tr, Runnable stop) {
    state = new State(tr);
    String title = battle == null || battle.trim().isEmpty() ? t(tr, "film.progress.titleNone") : t(tr, "film.progress.title", battle.trim());
    dlg = new JDialog(owner, title, Dialog.ModalityType.MODELESS);
    dlg.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);   // closing the window is Stop
    JButton st = new ccue.ui.ReadableButton(t(tr, "film.progress.stop"));
    st.addActionListener(e -> stop.run());
    dlg.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { stop.run(); } });
    bar.setIndeterminate(true); bar.setStringPainted(false); bar.setPreferredSize(new Dimension(420, 18));
    caption.setText(state.caption()); caption.setFont(caption.getFont().deriveFont(caption.getFont().getSize2D() + 1f));
    JPanel col = new JPanel(new BorderLayout(0, 8)); col.setOpaque(false);
    col.add(caption, BorderLayout.NORTH); col.add(bar, BorderLayout.CENTER);
    JPanel p = new JPanel(new BorderLayout(14, 0)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
    p.add(col, BorderLayout.CENTER);
    JPanel bp = new JPanel(new GridBagLayout()); bp.setOpaque(false); bp.add(st); p.add(bp, BorderLayout.EAST);
    // the caption's widest likely text fits without the window growing as it changes
    caption.setPreferredSize(new Dimension(Math.max(420, caption.getFontMetrics(caption.getFont()).stringWidth(
        t(tr, "film.progress.game", 2, 2) + SEP + t(tr, "film.progress.titles") + SEP + t(tr, "film.progress.leftMin", 88)) + 8), caption.getPreferredSize().height));
    dlg.setContentPane(p); dlg.pack(); dlg.setResizable(false); dlg.setLocationRelativeTo(owner);
  }
  public JDialog window() { return dlg; }
  public void show() { dlg.setVisible(true); }
  public void close() { SwingUtilities.invokeLater(dlg::dispose); }
  /** A match: game {@code i} of {@code n} begins. Any thread. */
  public void game(int i, int n) { SwingUtilities.invokeLater(() -> { state.game(i, n); refresh(); }); }
  /** The games' films being joined. Any thread. */
  public void joining() { SwingUtilities.invokeLater(() -> { state.joining(); refresh(); }); }
  /** A line the film maker printed; true when it was one of the progress lines. Any thread. */
  public boolean feed(String line) {
    long now = System.currentTimeMillis();
    String[] q = line.trim().split("\\s+", 2);
    if (!(q[0].equals("PROGRESS") || q[0].equals("TURN") || q[0].equals("STAGE"))) return false;
    SwingUtilities.invokeLater(() -> { if (state.feed(line, now)) refresh(); });
    return true;
  }
  void refresh() {
    caption.setText(state.caption());
    boolean ind = state.indeterminate();
    if (!ind) { bar.setMaximum(state.max()); bar.setValue(state.value()); }
    if (bar.isIndeterminate() != ind) bar.setIndeterminate(ind);
  }
}
