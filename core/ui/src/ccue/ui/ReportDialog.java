package ccue.ui;

import ccue.vlog.LogChain;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.TitledBorder;

/**
 * Report a game (docs/standards.md, "Report a game"; Mark, 26 Nov 2026: "a report a game link - and that report thing
 * needs to be able to chain multiple game logs together or print one individual file"). One dialog, opened from the
 * Start Screen and from Tools › Make a Game Report…, for four sources:
 * <ul>
 *   <li>the game that is open;</li>
 *   <li>one file (a save or a log);</li>
 *   <li>several logs of one game, joined in play order ({@link LogChain}: listed in order by the numbers in their names,
 *       else by when each was saved; arrows change it; what joining found is shown under the list);</li>
 *   <li>a match: a game and its return game.</li>
 * </ul>
 * then the level (Overview, Extended, Full), Video, and for joined logs "Also save the joined log". The game makes the
 * report: it gets a {@link Request} with the file to report (for joined logs, the joined log, written to a temporary
 * file) and does what its Report button did.
 */
public final class ReportDialog {
  private ReportDialog() {}

  public enum Source { OPEN, ONE, CHAIN, MATCH }
  public enum Level { OVERVIEW, EXTENDED, FULL }

  /** What the player asked for. */
  public static final class Request {
    public Source source; public Level level = Level.OVERVIEW; public boolean video, saveJoined = true;
    /** The game to report (the open game's file when {@link Source#OPEN} and the game has one; else null for OPEN). */
    public Path game;
    /** The return game of a match. */
    public Path returnGame;
    /** For joined logs: the logs in play order, and what joining found. */
    public List<Path> logs = new ArrayList<>(); public LogChain.Result joined;
  }

  /** What the game tells the dialog. */
  public static final class Spec {
    public BiFunction<String, Object[], String> t;
    /** The open game's name ("Vimeiro"), or null when no game is open. */
    public String openGame;
    /** The folder the report set goes to, shown under the choices. */
    public String where;
    /** Where Choose… and Add logs… start (the game's log folder). */
    public File folder;
    /** Whether the game makes a video with its report (false: the Video tick box is not shown). */
    public boolean videoOffered = true;
    /** Pre-picked source (Tools › Make a Game Report… picks OPEN). */
    public Source source = Source.OPEN;
    /** Makes the report. */
    public Consumer<Request> make;
  }

  public static JDialog show(Window owner, Spec s) {
    BiFunction<String, Object[], String> t = s.t;
    JDialog d = new JDialog(owner, StartStrings.t(t, "report.title"), Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setBorder(BorderFactory.createEmptyBorder(12, 14, 10, 14));

    // which game
    JPanel which = box(StartStrings.t(t, "report.which"));
    ButtonGroup g = new ButtonGroup();
    JRadioButton open = radio(g, s.openGame == null ? StartStrings.t(t, "report.openNone") : StartStrings.t(t, "report.open", s.openGame));
    open.setEnabled(s.openGame != null);
    JRadioButton one = radio(g, StartStrings.t(t, "report.one")), chain = radio(g, StartStrings.t(t, "report.chain")), match = radio(g, StartStrings.t(t, "report.match"));
    Path[] single = new Path[1], first = new Path[1], ret = new Path[1];
    JLabel oneName = new JLabel(" "); JButton oneChoose = new ReadableButton(StartStrings.t(t, "report.choose"));
    oneChoose.addActionListener(e -> { Path f = choose(d, s, false).stream().findFirst().orElse(null); if (f != null) { single[0] = f; oneName.setText(f.getFileName().toString()); one.setSelected(true); } });

    DefaultListModel<Path> model = new DefaultListModel<>();
    JList<Path> list = new JList<>(model); list.setVisibleRowCount(5);
    list.setCellRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean f) {
        return super.getListCellRendererComponent(l, (i + 1) + "   " + ((Path) v).getFileName(), i, sel, f);
      }
    });
    JLabel found = new JLabel(" "); found.setFont(found.getFont().deriveFont(12f));
    LogChain.Result[] joined = new LogChain.Result[1];
    Runnable rejoin = () -> {
      joined[0] = null;
      List<Path> ps = Collections.list(model.elements());
      if (ps.size() < 2) { found.setText(html(ps.isEmpty() ? " " : StartStrings.t(t, "report.needTwo"))); d.pack(); return; }
      found.setText("…");
      new SwingWorker<LogChain.Result, Void>() {
        @Override protected LogChain.Result doInBackground() throws Exception {
          List<LogChain.Log> logs = new ArrayList<>(); for (Path x : ps) logs.add(LogChain.read(x));
          return LogChain.join(logs);
        }
        @Override protected void done() {
          if (!ps.equals(Collections.list(model.elements()))) return;   // the list changed meanwhile
          try {
            LogChain.Result r = get(); joined[0] = r;
            StringBuilder b = new StringBuilder(esc(StartStrings.t(t, "report.joined", ps.size(), r.moves)));
            for (int i = 0; i < r.perLog.size(); i++) if (r.perLog.get(i)[1] > 0) b.append("<br>").append(esc(StartStrings.t(t, "report.repeated", ps.get(i).getFileName(), r.perLog.get(i)[1])));
            for (String w : r.warnings) b.append("<br><font color='#8a5a00'>").append(esc(w)).append("</font>");
            found.setText("<html><body style='width:440px'>" + b + "</body></html>");
          } catch (Exception x) {
            Throwable c = x.getCause() != null ? x.getCause() : x;
            found.setText(html("<font color='#a02020'>" + esc(String.valueOf(c.getMessage())) + "</font>"));
          }
          d.pack();
        }
      }.execute();
    };
    JButton add = new ReadableButton(StartStrings.t(t, "report.add")), rm = new ReadableButton(StartStrings.t(t, "report.remove")),
        up = new ReadableButton(StartStrings.t(t, "report.up")), down = new ReadableButton(StartStrings.t(t, "report.down"));
    add.addActionListener(e -> {
      List<Path> got = choose(d, s, true); if (got.isEmpty()) return;
      List<Path> all = Collections.list(model.elements()); for (Path x : got) if (!all.contains(x)) all.add(x);
      List<LogChain.Log> read = new ArrayList<>(); Map<LogChain.Log, Path> back = new HashMap<>();
      for (Path x : all) try { LogChain.Log l = LogChain.read(x); read.add(l); back.put(l, x); } catch (IOException ex) { /* shown on joining */ }
      model.clear(); for (LogChain.Log l : LogChain.order(read)) model.addElement(back.get(l));
      for (Path x : all) if (!back.containsValue(x)) model.addElement(x);
      chain.setSelected(true); rejoin.run();
    });
    rm.addActionListener(e -> { int i = list.getSelectedIndex(); if (i >= 0) { model.remove(i); rejoin.run(); } });
    up.addActionListener(e -> { int i = list.getSelectedIndex(); if (i > 0) { Path x = model.remove(i); model.add(i - 1, x); list.setSelectedIndex(i - 1); rejoin.run(); } });
    down.addActionListener(e -> { int i = list.getSelectedIndex(); if (i >= 0 && i < model.size() - 1) { Path x = model.remove(i); model.add(i + 1, x); list.setSelectedIndex(i + 1); rejoin.run(); } });

    JLabel mFirst = new JLabel(StartStrings.t(t, "report.matchFirst") + ": –"), mRet = new JLabel(StartStrings.t(t, "report.matchReturn") + ": –");
    JButton mFirstB = new ReadableButton(StartStrings.t(t, "report.choose")), mRetB = new ReadableButton(StartStrings.t(t, "report.choose"));
    mFirstB.addActionListener(e -> { Path f = choose(d, s, false).stream().findFirst().orElse(null); if (f != null) { first[0] = f; mFirst.setText(StartStrings.t(t, "report.matchFirst") + ": " + f.getFileName()); match.setSelected(true); } });
    mRetB.addActionListener(e -> { Path f = choose(d, s, false).stream().findFirst().orElse(null); if (f != null) { ret[0] = f; mRet.setText(StartStrings.t(t, "report.matchReturn") + ": " + f.getFileName()); match.setSelected(true); } });

    which.add(open);
    which.add(one); which.add(indent(flow(oneChoose, oneName)));
    which.add(chain);
    JScrollPane sp = new JScrollPane(list); sp.setPreferredSize(new Dimension(440, 100));
    which.add(indent(sp));
    which.add(indent(flow(add, rm, up, down)));
    JLabel note = new JLabel(html(esc(StartStrings.t(t, "report.orderNote")))); note.setFont(note.getFont().deriveFont(12f));
    which.add(indent(note)); which.add(indent(found));
    which.add(match); which.add(indent(flow(mFirstB, mFirst))); which.add(indent(flow(mRetB, mRet)));
    p.add(which);

    // the report
    JPanel lv = box(StartStrings.t(t, "report.level"));
    ButtonGroup lg = new ButtonGroup();
    JRadioButton ov = radio(lg, StartStrings.t(t, "report.overview")), ex = radio(lg, StartStrings.t(t, "report.extended")), fu = radio(lg, StartStrings.t(t, "report.full"));
    ov.setSelected(true);
    lv.add(flow(ov, ex, fu));
    JCheckBox video = new JCheckBox(StartStrings.t(t, "report.video")), save = new JCheckBox(StartStrings.t(t, "report.saveJoined"), true);
    if (s.videoOffered) lv.add(video);
    lv.add(save);
    p.add(lv);
    if (s.where != null) { JLabel w = new JLabel(html(esc(StartStrings.t(t, "report.where", s.where)))); w.setFont(w.getFont().deriveFont(12f)); w.setAlignmentX(0); p.add(Box.createVerticalStrut(6)); p.add(w); }

    JLabel err = new JLabel(" "); err.setForeground(new Color(0xa02020)); err.setAlignmentX(0); p.add(err);
    JButton cancel = new ReadableButton(StartStrings.t(t, "report.cancel")), make = new ReadableButton(StartStrings.t(t, "report.make"));
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT)); bs.add(cancel); bs.add(make); bs.setAlignmentX(0); p.add(bs);
    // the button says what it makes: the video too when Video is ticked (Mark, 30 Nov 2026: "making a video : button just Report...")
    Runnable makeText = () -> make.setText(StartStrings.t(t, s.videoOffered && video.isSelected() ? "report.makeVideo" : "report.make"));
    video.addActionListener(e -> makeText.run()); makeText.run();
    cancel.addActionListener(e -> d.dispose());
    Runnable saveShown = () -> { save.setVisible(chain.isSelected()); d.pack(); };
    for (JRadioButton r : new JRadioButton[] { open, one, chain, match }) r.addActionListener(e -> saveShown.run());
    make.addActionListener(e -> {
      Request r = new Request();
      r.level = ex.isSelected() ? Level.EXTENDED : fu.isSelected() ? Level.FULL : Level.OVERVIEW;
      r.video = video.isSelected(); r.saveJoined = save.isSelected();
      if (open.isSelected()) r.source = Source.OPEN;
      else if (one.isSelected()) { if (single[0] == null) { err.setText(StartStrings.t(t, "report.needFile")); return; } r.source = Source.ONE; r.game = single[0]; }
      else if (match.isSelected()) { if (first[0] == null || ret[0] == null) { err.setText(StartStrings.t(t, "report.needFile")); return; } r.source = Source.MATCH; r.game = first[0]; r.returnGame = ret[0]; }
      else {
        if (joined[0] == null) { err.setText(StartStrings.t(t, "report.needTwo")); return; }
        r.source = Source.CHAIN; r.logs = Collections.list(model.elements()); r.joined = joined[0];
        try { Path tmp = Files.createTempFile("joined-", ".vlog"); Files.write(tmp, joined[0].file); tmp.toFile().deleteOnExit(); r.game = tmp; }
        catch (IOException x) { err.setText(String.valueOf(x.getMessage())); return; }
      }
      d.dispose(); s.make.accept(r);
    });

    (s.source == Source.ONE ? one : s.source == Source.CHAIN ? chain : s.source == Source.MATCH ? match : (s.openGame != null ? open : chain)).setSelected(true);
    d.setContentPane(p); saveShown.run(); d.pack(); d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(make);
    d.setVisible(true);
    return d;
  }

  static List<Path> choose(Component parent, Spec s, boolean many) {
    return FilePicker.open(parent, StartStrings.t(s.t, "report.choose"), s.folder, many, StartStrings.t(s.t, "report.files"), "vlog", "vsav");
  }
  static JPanel box(String title) {
    JPanel b = new JPanel(); b.setLayout(new BoxLayout(b, BoxLayout.Y_AXIS));
    b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), title, TitledBorder.LEFT, TitledBorder.TOP), BorderFactory.createEmptyBorder(2, 6, 6, 6)));
    b.setAlignmentX(0); return b;
  }
  static JRadioButton radio(ButtonGroup g, String label) { JRadioButton r = new JRadioButton(label); r.setAlignmentX(0); g.add(r); return r; }
  static JPanel flow(JComponent... cs) { JPanel f = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2)); for (JComponent c : cs) f.add(c); f.setAlignmentX(0); return f; }
  static JComponent indent(JComponent c) { JPanel w = new JPanel(new BorderLayout()); w.setBorder(BorderFactory.createEmptyBorder(0, 24, 2, 0)); w.add(c); w.setAlignmentX(0); return w; }
  static String html(String s) { return "<html><body style='width:440px'>" + s + "</body></html>"; }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
}
