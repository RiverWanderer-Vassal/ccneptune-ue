package ccnepue.vassal;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.RootPaneContainer;
import javax.swing.filechooser.FileNameExtensionFilter;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameState;
import VASSAL.build.module.metadata.SaveMetaData;
import VASSAL.tools.BrowserSupport;
import VASSAL.tools.io.ZipWriter;

/**
 * Help › Report an issue (GitHub)…, and the Report button of the error dialog: one flow for every UE module.
 *
 * The player picks a problem or a rules question/request and the files to send. The reporter then:
 * <ul>
 *   <li>puts the files in a new folder (Reports/&lt;date time&gt; beside the game logs): the game log and a saved game
 *       of the game as it is now, zipped (GitHub does not accept .vlog or .vsav), a screenshot of the module window
 *       and any images the player adds, as they are (GitHub shows images in the issue);</li>
 *   <li>opens that folder, and the module's form on the shared tracker with every field it can fill already filled
 *       in, including the list of files to drag into the form's Files box.</li>
 * </ul>
 * Nothing is uploaded or sent by the module itself.
 *
 * Module-neutral: everything about the module comes from {@link Host}, and every word the player sees from the
 * module's i18n file (keys {@code ui.report.*}). Shared UE file (cc-ue-core checklist, vassal).
 */
final class IssueReporter {
  /** The shared public tracker for all UE modules. */
  static final String REPO = "https://github.com/RiverWanderer-Vassal/cc-ue-issues";
  static final String REQUEST_FORM = "request.yml";
  /** GitHub limits: 25 MB for other files, 10 MB for images. */
  static final long MAX_FILE = 25L << 20, MAX_IMAGE = 10L << 20;
  static final int TRACE_CHARS = 3000;

  /** What the reporter needs from the module. */
  interface Host {
    /** Short name used in titles, e.g. "CCNep UE". */
    String shortName();
    /** Full name, as in the request form's module list, e.g. "Commands & Colors: Ancients UE". */
    String fullName();
    String version();
    /** The module's bug form on the tracker, e.g. "ccnep-ue.yml". */
    String form();
    /** Module, VASSAL, Java and computer details. */
    String environment();
    /** Scenario name and code, or a note that no game is open. */
    String scenario();
    /** Action count, what was happening and the log's path. */
    String gameState(String context);
    /** This game's automatic log, saved up to the last action, or null. */
    File gameLog();
    /** Where report folders go (e.g. Documents/C&C Ultimate Edition for Vassal/Neptune/Reports). */
    File reportsFolder();
    boolean gameOpen();
    String text(String key, Object... args);
    Window window();
    /** Debug details (cc-ue-core reporting.md): module and computer, scenario and options, turn, side and phase, the
     *  decision in hand, the last log lines and every encoded action, so the game replays exactly; null if no game. */
    default String debug() { return null; }
  }
  /** The longest form address that still carries the debug details in its debug box (otherwise they are pasted). */
  static final int DEBUG_URL_MAX = 5000;

  /** Open the report dialog: thrown is null from the Help menu, the error from the error dialog. */
  static void open(Host host, Throwable thrown, String context) {
    Window owner = host.window();
    BufferedImage shot = capture(owner);   // before the dialog covers anything
    JDialog d = new JDialog(owner, host.text("ui.report.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

    JRadioButton problem = new JRadioButton(host.text("ui.report.kindProblem"), true);
    JRadioButton request = new JRadioButton(host.text("ui.report.kindRequest"));
    ButtonGroup kind = new ButtonGroup(); kind.add(problem); kind.add(request);
    if (thrown != null) request.setEnabled(false);
    p.add(left(problem)); p.add(left(request));
    p.add(Box.createVerticalStrut(8));
    p.add(left(new JLabel("<html><div style='width:430px'>" + host.text("ui.report.intro") + "</div></html>")));
    p.add(Box.createVerticalStrut(8));

    File log = host.gameLog();
    JCheckBox cLog = new JCheckBox(log == null ? host.text("ui.report.noLog") : host.text("ui.report.log", log.getName()), log != null);
    cLog.setEnabled(log != null);
    JCheckBox cSave = new JCheckBox(host.gameOpen() ? host.text("ui.report.save") : host.text("ui.report.noGame"), host.gameOpen());
    cSave.setEnabled(host.gameOpen());
    JCheckBox cShot = new JCheckBox(host.text("ui.report.screenshot"), shot != null);
    cShot.setEnabled(shot != null);
    p.add(left(cLog)); p.add(left(cSave)); p.add(left(cShot));

    DefaultListModel<File> extra = new DefaultListModel<>();
    JList<File> extraList = new JList<>(extra);
    extraList.setVisibleRowCount(3);
    JScrollPane extraPane = new JScrollPane(extraList);
    extraPane.setPreferredSize(new Dimension(440, 60));
    JButton add = new ccue.ui.ReadableButton(host.text("ui.report.addFiles"));
    JButton remove = new ccue.ui.ReadableButton(host.text("ui.report.removeFile"));
    add.addActionListener(e -> {
      JFileChooser fc = new JFileChooser(log != null ? log.getParentFile() : null);
      fc.setMultiSelectionEnabled(true);
      fc.addChoosableFileFilter(new FileNameExtensionFilter(host.text("ui.report.fileTypes"), "vlog", "vsav", "png", "jpg", "jpeg", "gif", "txt", "log"));
      if (fc.showOpenDialog(d) == JFileChooser.APPROVE_OPTION) for (File f : fc.getSelectedFiles()) if (!extra.contains(f)) extra.addElement(f);
    });
    remove.addActionListener(e -> { for (File f : extraList.getSelectedValuesList()) extra.removeElement(f); });
    p.add(Box.createVerticalStrut(6));
    p.add(left(new JLabel(host.text("ui.report.otherFiles"))));
    JPanel ex = new JPanel(new BorderLayout(6, 0)); ex.setAlignmentX(Component.LEFT_ALIGNMENT);
    ex.add(extraPane, BorderLayout.CENTER);
    JPanel exb = new JPanel(); exb.setLayout(new BoxLayout(exb, BoxLayout.Y_AXIS)); exb.add(add); exb.add(remove);
    ex.add(exb, BorderLayout.EAST);
    p.add(ex);

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton go = new ccue.ui.ReadableButton(host.text("ui.report.go"));
    JButton copy = new ccue.ui.ReadableButton(host.text("ui.report.copy"));
    JButton cancel = new ccue.ui.ReadableButton(host.text("ui.report.cancel"));
    buttons.add(copy); buttons.add(cancel); buttons.add(go);
    copy.addActionListener(e -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
      new java.awt.datatransfer.StringSelection(details(host, thrown, context)), null));
    cancel.addActionListener(e -> d.dispose());
    go.addActionListener(e -> {
      List<File> more = new ArrayList<>(); for (int i = 0; i < extra.size(); i++) more.add(extra.get(i));
      d.dispose();
      prepare(host, request.isSelected(), thrown, context, cLog.isSelected() ? log : null, cSave.isSelected(), cShot.isSelected() ? shot : null, more);
    });
    d.getRootPane().setDefaultButton(go);
    d.getContentPane().add(p, BorderLayout.CENTER);
    d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.pack();
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  private static Component left(javax.swing.JComponent c) { c.setAlignmentX(Component.LEFT_ALIGNMENT); return c; }

  /** Build the folder, open it, open the form. */
  static void prepare(Host host, boolean isRequest, Throwable thrown, String context, File log, boolean save, BufferedImage shot, List<File> more) {
    List<String> notes = new ArrayList<>();
    File dir = null;
    List<String> attach = new ArrayList<>();
    try {
      boolean any = log != null || save || shot != null || !more.isEmpty();
      if (any) {
        dir = new File(host.reportsFolder(), new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date()));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(dir.getPath());
        List<File> zipped = new ArrayList<>();
        File tmpSave = null;
        if (log != null && log.isFile()) zipped.add(log);
        if (save) { tmpSave = new File(dir, "Saved game.vsav"); writeSave(tmpSave); zipped.add(tmpSave); }
        for (File f : more) { if (isImage(f)) { File c = copy(f, dir); attach.add(c.getName()); if (c.length() > MAX_IMAGE) notes.add(host.text("ui.report.tooBig", c.getName(), "10")); } else zipped.add(f); }
        if (shot != null) { File s = unique(new File(dir, "Screenshot.png")); ImageIO.write(shot, "png", s); attach.add(0, s.getName()); }
        if (!zipped.isEmpty()) {
          File z = new File(dir, host.shortName().replace(' ', '-') + " game files.zip");
          zip(zipped, z);
          attach.add(0, z.getName());
          if (z.length() > MAX_FILE) notes.add(host.text("ui.report.tooBig", z.getName(), "25"));
          if (tmpSave != null) tmpSave.delete();   // it is in the zip
        }
        try { if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir); } catch (Exception | LinkageError ignored) { }
      }
    } catch (Exception | LinkageError e) {
      notes.add(host.text("ui.report.prepareFailed", String.valueOf(e.getMessage())));
    }
    String files = dir == null ? host.text("ui.report.noFiles")
      : host.text("ui.report.filesReady", dir.getAbsolutePath(), String.join(", ", attach));
    if (!notes.isEmpty()) files += "\n" + String.join("\n", notes);
    String debug = isRequest ? null : host.debug();
    if (debug != null) java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debug), null);
    String url = isRequest ? requestUrl(host, files) : problemUrl(host, thrown, context, files);
    BrowserSupport.openURL(url);
    GameModule gm = GameModule.getGameModule();
    if (gm != null) gm.warn(dir == null ? host.text("ui.report.openedNoFiles") : host.text("ui.report.opened", dir.getAbsolutePath()));
    if (!notes.isEmpty()) JOptionPane.showMessageDialog(host.window(), String.join("\n", notes), host.text("ui.report.title"), JOptionPane.WARNING_MESSAGE);
  }

  /** The module's bug form, every field the module knows filled in (field ids as in the tracker's forms). */
  static String problemUrl(Host host, Throwable thrown, String context, String files) {
    String title = "[" + host.shortName() + " " + host.version() + "] " + (thrown == null ? "" : thrown.getClass().getSimpleName());
    String url = REPO + "/issues/new?template=" + enc(host.form())
      + "&title=" + enc(title)
      + "&environment=" + enc(host.environment())
      + "&scenario=" + enc(host.scenario())
      + "&game-state=" + enc(host.gameState(context))
      + "&files=" + enc(files)
      + (thrown == null ? "" : "&error=" + enc(trace(thrown, TRACE_CHARS)));
    String debug = host.debug();   // in the form's debug box when the address allows, otherwise pasted from the clipboard
    if (debug == null) return url;
    String withDebug = url + "&debug=" + enc(debug);
    return withDebug.length() <= DEBUG_URL_MAX ? withDebug : url + "&debug=" + enc(host.text("ui.bug.debugOnClipboard"));
  }

  /** The rules question / request form with the module chosen. */
  static String requestUrl(Host host, String files) {
    return REPO + "/issues/new?template=" + enc(REQUEST_FORM)
      + "&title=" + enc("[" + host.shortName() + " " + host.version() + "] ")
      + "&module=" + enc(host.fullName())
      + "&environment=" + enc(host.environment() + "\n\nScenario: " + host.scenario() + "\n" + host.gameState(null))
      + "&files=" + enc(files);
  }

  static String details(Host host, Throwable thrown, String context) {
    return "[" + host.shortName() + " " + host.version() + "]\n" + host.environment() + "\n\nScenario: " + host.scenario()
      + "\n" + host.gameState(context) + (thrown == null ? "" : "\n\n" + trace(thrown, Integer.MAX_VALUE))
      + (host.debug() == null ? "" : "\n\n" + host.debug());
  }

  /** The module window as the player sees it (painted, so no screen-recording permission is needed). */
  static BufferedImage capture(Window w) {
    try {
      if (!(w instanceof RootPaneContainer) || w.getWidth() <= 0 || w.getHeight() <= 0) return null;
      javax.swing.JRootPane rp = ((RootPaneContainer) w).getRootPane();
      BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics();
      rp.paint(g);
      g.dispose();
      return im;
    } catch (RuntimeException | LinkageError e) { return null; }
  }

  /**
   * A saved game of the game as it is now, written as VASSAL's Save Game writes it, without changing the game's own
   * save file or VASSAL's "saved" state (GameState.saveGame(File) would mark the game as saved to this copy).
   */
  static void writeSave(File f) throws Exception {
    GameState gs = GameModule.getGameModule().getGameState();
    String s = ccue.vassal.VassalHooks.saveString(gs);   // core's one door to Vassal's internals (v0.91.0)
    if (s == null) throw new IllegalStateException("saveString");
    Object prompt = GameModule.getGameModule().getPrefs().getValue(SaveMetaData.PROMPT_LOG_COMMENT);
    SaveMetaData meta;
    try { GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, Boolean.FALSE); meta = new SaveMetaData(); }
    finally { if (prompt != null) GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, prompt); }
    ZipWriter zw = new ZipWriter(f);
    try {
      try (OutputStream out = GameState.compressSavedGame(new BufferedOutputStream(zw.write(GameState.SAVEFILE_ZIP_ENTRY)))) {
        out.write(s.getBytes(StandardCharsets.UTF_8));
      }
      meta.save(zw);
    } finally { zw.close(); }
  }

  static void zip(List<File> files, File z) throws IOException {
    try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(z.toPath()))) {
      List<String> names = new ArrayList<>();
      for (File f : files) {
        String n = f.getName(); int k = 2;
        while (names.contains(n)) n = f.getName().replaceFirst("(\\.[^.]*)?$", " (" + (k++) + ")$1");
        names.add(n);
        out.putNextEntry(new ZipEntry(n));
        Files.copy(f.toPath(), out);
        out.closeEntry();
      }
    }
  }

  static boolean isImage(File f) { return f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|gif)$"); }
  static File copy(File f, File dir) throws IOException { File t = unique(new File(dir, f.getName())); Files.copy(f.toPath(), t.toPath(), StandardCopyOption.COPY_ATTRIBUTES); return t; }
  static File unique(File f) {
    if (!f.exists()) return f;
    String n = f.getName(), base = n.replaceFirst("\\.[^.]*$", ""), ext = n.substring(base.length());
    for (int k = 2; ; k++) { File t = new File(f.getParentFile(), base + " (" + k + ")" + ext); if (!t.exists()) return t; }
  }

  static String trace(Throwable thrown, int max) {
    StringWriter w = new StringWriter();
    thrown.printStackTrace(new PrintWriter(w));
    String s = w.toString();
    return s.length() <= max ? s : s.substring(0, max) + "\n…";
  }

  static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

  private IssueReporter() { }
}
