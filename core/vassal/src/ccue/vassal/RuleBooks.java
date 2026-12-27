package ccue.vassal;

import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.AbstractAction;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Help › Rules (standards, "Every module has its rule books" and "Rules in Help"; Mark, 22 Nov 2026: "All C&amp;C
 * modules should have rule books."): the game names its books, core finds them in the module and opens them in the
 * computer's own PDF viewer, so they can be searched, zoomed and printed. Lifted from CCA's {@code RuleBooks} (0.1.15x)
 * for CCM and CCSB (cc-ue-core v0.57.0).
 * <p>
 * A book is carried in the module's {@code art/} folder (standards, "Art outside images/"; an older module's
 * {@code images/} is read too). A book the module does not carry but GMT publishes can name its web pages instead
 * ({@link Book#urls}), which open in the browser (the Guest Module's way, Mark, 29 Nov 2026: "just provide links to the
 * GMT published rules then").
 * <pre>
 *  RuleBooks books = new RuleBooks("ccmue", t);
 *  books.add("ui.rules.base", "rules_base.pdf");
 *  VASSAL.tools.menu.MenuProxy m = books.menu("ui.rules.menu", window);   // null when the module has no book at all
 *  if (m != null) MenuManager.getInstance().addToSection("Documentation.Module", m);
 * </pre>
 * Copies are made once a session to the temporary folder, off the event thread (standards, "nothing slow on the event
 * thread"). Words: the game's {@code t} (key → text), falling back to core's English for {@code rules.failed}.
 */
public final class RuleBooks {
  /** One book: its menu label key, its file in art/, and GMT's published pages for a build without the file. */
  public static final class Book {
    public final String labelKey, file; public final String[] urls;
    Book(String labelKey, String file, String[] urls) { this.labelKey = labelKey; this.file = file; this.urls = urls == null ? new String[0] : urls; }
  }

  final String prefix;
  final Function<String, String> t;
  final List<Book> books = new ArrayList<>();

  /** @param prefix the module's short id, used to name the temporary copies ({@code ccmue}); @param t the game's words. */
  public RuleBooks(String prefix, Function<String, String> t) { this.prefix = prefix; this.t = t; }

  /** A book the module carries (shown only when it is in the module). */
  public RuleBooks add(String labelKey, String file) { books.add(new Book(labelKey, file, null)); return this; }
  /** A book the module may carry, else GMT's published pages are opened (always shown). */
  public RuleBooks add(String labelKey, String file, String... urls) { books.add(new Book(labelKey, file, urls)); return this; }

  public List<Book> books() { return books; }

  /** The books to offer: those in the module, and those with published pages. */
  public List<Book> offered() {
    List<Book> r = new ArrayList<>();
    for (Book b : books) if (has(b.file) || b.urls.length > 0) r.add(b);
    return r;
  }

  /** Help's Rules submenu, or null when there is nothing to offer. */
  public VASSAL.tools.menu.MenuProxy menu(String labelKey, Component near) {
    List<Book> o = offered(); if (o.isEmpty()) return null;
    VASSAL.tools.menu.MenuProxy m = new VASSAL.tools.menu.MenuProxy(word(labelKey, "Rules"));
    for (Book b : o) m.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(word(b.labelKey, b.file)) {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { open(near, b); }
    }));
    return m;
  }

  /** Opens a book: the module's copy, else its published pages. */
  public void open(Component near, Book b) {
    if (has(b.file)) show(near, b.file);
    else for (String u : b.urls) VASSAL.tools.BrowserSupport.openURL(u);
  }

  String word(String key, String dflt) {
    String s = key == null ? null : t.apply(key);
    return s == null || s.isEmpty() || s.equals(key) ? dflt : s;
  }

  /** Whether the module carries this file (art/, else images/). */
  public static boolean has(String file) {
    try (InputStream in = read(file)) { return in != null; } catch (Exception | LinkageError e) { return false; }
  }

  static InputStream read(String file) throws IOException {
    VASSAL.tools.DataArchive a = VASSAL.build.GameModule.getGameModule().getDataArchive();
    try { return a.getInputStream("art/" + file); } catch (IOException e) { return a.getInputStream("images/" + file); }
  }

  /** Copies the book to a temporary file (once a session) and opens it in the system's viewer. */
  public void show(Component near, String file) {
    Thread th = new Thread(() -> {
      try {
        File f = new File(System.getProperty("java.io.tmpdir"), prefix + "-" + file);
        if (!f.isFile() || f.length() == 0) {
          File tmp = new File(f.getPath() + ".part");
          try (InputStream in = read(file)) { Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING); }
          Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) java.awt.Desktop.getDesktop().open(f);
        else VASSAL.tools.BrowserSupport.openURL(f.toURI().toString());
      } catch (Exception e) {
        String msg = word("rules.failed", "The rule book could not be opened: {0}").replace("{0}", String.valueOf(e.getMessage()));
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(near, msg, word("rules.menu", "Rules"), JOptionPane.WARNING_MESSAGE));
      }
    }, prefix + "-rulebook");
    th.setDaemon(true); th.setPriority(Thread.MIN_PRIORITY);
    th.start();
  }
}
