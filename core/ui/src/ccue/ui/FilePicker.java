package ccue.ui;

import java.awt.Component;
import java.awt.Dialog;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.Window;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Every file and folder chooser in a UE module (core standard "File choosers", Mark, 30 Nov 2026, issue #83).
 * On a Mac it is the Mac's own (Cocoa) open and save panel, through AWT's {@link FileDialog}: the player sees the
 * sidebar, every folder and every file (files of other types greyed out, not hidden), as in any other Mac program.
 * Elsewhere it is Swing's {@link JFileChooser}, with the module's file types as the first filter and "All files"
 * kept as the second. Callers never build a JFileChooser themselves.
 */
public final class FilePicker {
  private FilePicker() {}

  /** True on macOS. {@code -Dccue.swingChooser=true} forces the Swing chooser everywhere (tests, or a Mac whose native panel misbehaves). */
  public static boolean nativeMac() {
    return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac") && !Boolean.getBoolean("ccue.swingChooser");
  }

  /**
   * Open one file ({@code many} false) or several. {@code folder} is where it starts (null: the system's choice).
   * {@code typesName} and {@code exts} (without dots, any case) describe the files the caller wants; no {@code exts}
   * means any file. Returns the chosen files, empty if the player cancelled.
   */
  public static List<Path> open(Component parent, String title, File folder, boolean many, String typesName, String... exts) {
    if (nativeMac()) {
      // no filter on the Mac's panel: the Mac greyed out files the filter accepted (Mark, 30 Nov 2026: "eligble vlogs are
      // actually greyed out in the file choose I have to force it by doing a fake rename"), so every file can be chosen
      // and the ones of the wrong type are refused after, with the panel opened again
      while (true) {
        FileDialog fd = dialog(parent, title, FileDialog.LOAD);
        if (folder != null) fd.setDirectory(folder.getAbsolutePath());
        fd.setMultipleMode(many);
        filesMode(fd);
        List<Path> out = new ArrayList<>(); int wrong = 0; File at = null;
        for (File f : fd.getFiles()) { at = f.getParentFile(); if (exts.length == 0 || matches(f.getName(), exts)) out.add(f.toPath()); else wrong++; }
        fd.dispose();
        if (wrong == 0 || !out.isEmpty()) return out;
        JOptionPane.showMessageDialog(parent, StartStrings.t(null, "picker.wrongType", "." + String.join(", .", exts)), title == null ? "" : title, JOptionPane.INFORMATION_MESSAGE);
        if (at != null) folder = at;
      }
    }
    JFileChooser fc = new JFileChooser(folder);
    if (title != null) fc.setDialogTitle(title);
    fc.setMultiSelectionEnabled(many);
    if (exts.length > 0) fc.setFileFilter(new FileNameExtensionFilter(typesName == null ? String.join(", ", exts) : typesName, exts));
    if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return Collections.emptyList();
    List<Path> out = new ArrayList<>();
    if (many) for (File f : fc.getSelectedFiles()) out.add(f.toPath());
    else if (fc.getSelectedFile() != null) out.add(fc.getSelectedFile().toPath());
    return out;
  }

  /** Open one file; null if cancelled. */
  public static File openOne(Component parent, String title, File folder, String typesName, String... exts) {
    List<Path> got = open(parent, title, folder, false, typesName, exts);
    return got.isEmpty() ? null : got.get(0).toFile();
  }

  /**
   * Choose where to save. {@code suggested} is the file name offered (may be null); {@code folder} where the panel
   * opens (null: the suggested file's folder, else the system's choice). Returns the file, or null if cancelled.
   * The caller asks before overwriting where that matters (the Mac panel asks by itself).
   */
  public static File save(Component parent, String title, File folder, String suggested) {
    if (nativeMac()) {
      FileDialog fd = dialog(parent, title, FileDialog.SAVE);
      if (folder != null) fd.setDirectory(folder.getAbsolutePath());
      if (suggested != null) fd.setFile(suggested);
      filesMode(fd);
      String dir = fd.getDirectory(), name = fd.getFile();
      fd.dispose();
      return name == null ? null : new File(dir, name);
    }
    JFileChooser fc = new JFileChooser(folder);
    if (title != null) fc.setDialogTitle(title);
    if (suggested != null) fc.setSelectedFile(folder == null ? new File(suggested) : new File(folder, suggested));
    return fc.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION ? fc.getSelectedFile() : null;
  }

  /** Choose a folder; null if cancelled. {@code approve} is the Swing chooser's button text (null: its default). */
  public static File folder(Component parent, String title, File start, String approve) {
    if (nativeMac()) {
      String key = "apple.awt.fileDialogForDirectories", was = System.getProperty(key);
      System.setProperty(key, "true");
      try {
        FileDialog fd = dialog(parent, title, FileDialog.LOAD);
        if (start != null) fd.setDirectory(start.getAbsolutePath());
        fd.setVisible(true);
        String dir = fd.getDirectory(), name = fd.getFile();
        fd.dispose();
        return name == null ? null : new File(dir, name);
      } finally {
        if (was == null) System.clearProperty(key); else System.setProperty(key, was);
      }
    }
    JFileChooser fc = new JFileChooser(start);
    if (title != null) fc.setDialogTitle(title);
    fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
    int r = approve == null ? fc.showOpenDialog(parent) : fc.showDialog(parent, approve);
    return r == JFileChooser.APPROVE_OPTION ? fc.getSelectedFile() : null;
  }

  /**
   * Shows a Mac panel for files, never in folders-only mode. Vassal's own chooser sets
   * {@code apple.awt.fileDialogForDirectories} each time it builds one and never clears it. After a Vassal folder chooser
   * the property is left "true", so the next panel opened folders only and showed every file greyed out (Mark, 30 Nov
   * 2026: "the files in the file selector are still greyed out"; core v0.55.0 had only removed the filter).
   */
  static void filesMode(FileDialog fd) {
    String key = "apple.awt.fileDialogForDirectories", was = System.getProperty(key);
    System.setProperty(key, "false");
    try { fd.setVisible(true); }
    finally { if (was == null) System.clearProperty(key); else System.setProperty(key, was); }
  }

  /** True if {@code name} ends in one of {@code exts} (no dots, any case). */
  static boolean matches(String name, String... exts) {
    String n = name.toLowerCase(Locale.ROOT);
    for (String e : exts) if (n.endsWith("." + e.toLowerCase(Locale.ROOT))) return true;
    return false;
  }

  private static FileDialog dialog(Component parent, String title, int mode) {
    Window w = parent == null ? null : parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
    String t = title == null ? "" : title;
    if (w instanceof Dialog) return new FileDialog((Dialog) w, t, mode);
    return new FileDialog(w instanceof Frame ? (Frame) w : (Frame) null, t, mode);
  }
}
