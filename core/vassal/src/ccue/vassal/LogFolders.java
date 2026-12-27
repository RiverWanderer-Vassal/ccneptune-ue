package ccue.vassal;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the UE modules keep their games (Mark, 24 Nov 2026): one parent folder in the player's Documents,
 * "C&amp;C Ultimate Edition for Vassal", with a folder per game inside it ("Ancients", "Napoleonics", "Medieval",
 * "Samurai Battles"…). Before then each module had its own folder in Documents ("CCAUE Logs", "CCNUE Logs"…).
 *
 * <p>The first time a module asks for its folder in a session, whatever is still in its old folder is moved into the new
 * one: the whole folder is renamed when the new one does not exist yet, else it is merged item by item. Nothing is ever
 * copied over or deleted: an item whose name is already taken in the new folder stays where it is, and the old folder
 * is removed only once it is empty. Only the default folders move: a folder the player chose in Preferences is the
 * game's own business and is left alone.
 */
public final class LogFolders {
  private LogFolders() {}

  /** The parent folder's name, in Documents. */
  public static final String PARENT = "C&C Ultimate Edition for Vassal";

  /**
   * The player's own Documents folder, as each system has it (from CCN UE, Mark 5 Nov 2026), not always home/Documents:
   * on Windows the folder Explorer calls Documents (inside OneDrive when its backup is on); on Linux the XDG user folder
   * (its name may be translated, e.g. ~/Dokumente); on a Mac ~/Documents. home/Documents when the system does not say.
   */
  public static File documents() {
    File home = new File(System.getProperty("user.home")), plain = new File(home, "Documents");
    String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
    try {
      if (os.startsWith("windows")) {
        File d = javax.swing.filechooser.FileSystemView.getFileSystemView().getDefaultDirectory();
        if (d != null && d.isDirectory()) return d;
      } else if (!os.contains("mac")) {
        String cfg = System.getenv("XDG_CONFIG_HOME");
        File dirs = new File(cfg != null && !cfg.isEmpty() ? new File(cfg) : new File(home, ".config"), "user-dirs.dirs");
        if (dirs.isFile()) for (String l : Files.readAllLines(dirs.toPath())) {
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*XDG_DOCUMENTS_DIR\\s*=\\s*\"(.*)\"\\s*$").matcher(l);
          if (m.matches()) {
            File d = new File(m.group(1).replace("$HOME", home.getPath()));
            if (d.isDirectory() && !d.equals(home)) return d;   // XDG gives the home folder itself when Documents is turned off
          }
        }
      }
    } catch (Exception | Error ignored) { }
    return plain;
  }

  /** Documents/C&amp;C Ultimate Edition for Vassal. */
  public static File parent() { return new File(documents(), PARENT); }

  /** The game's default folder, Documents/C&amp;C Ultimate Edition for Vassal/&lt;game&gt;, without moving anything. */
  public static File of(String game) { return new File(parent(), game); }

  /** What one move did. */
  public static final class Moved {
    public final File from, to;
    /** Items moved (the whole folder counts as one when it was renamed). */
    public int moved;
    /** Items left in the old folder because their names were taken in the new one (relative paths). */
    public final List<String> left = new ArrayList<>();
    /** The first error, or null. */
    public String error;
    Moved(File from, File to) { this.from = from; this.to = to; }
    public boolean any() { return moved > 0; }
    @Override public String toString() { return "moved " + moved + " from " + from + " to " + to + (left.isEmpty() ? "" : ", left " + left) + (error == null ? "" : ", error " + error); }
  }

  private static final java.util.Map<String, File> done = new java.util.concurrent.ConcurrentHashMap<>();
  private static final java.util.Map<String, Moved> moves = new java.util.concurrent.ConcurrentHashMap<>();

  /**
   * The game's default folder (as {@link #of}), with its old folders moved in the first time it is asked for in this
   * session. oldNames are the module's earlier folder names in Documents (e.g. "CCAUE Logs"); each is looked for both
   * in {@link #documents()} and in home/Documents (the modules that used home/Documents before). Never throws.
   */
  public static File forGame(String game, String... oldNames) {
    return done.computeIfAbsent(game, g -> {
      File to = of(g);
      for (File from : olds(oldNames)) {
        try {
          Moved m = migrate(from, to);
          if (m.any() || m.error != null || !m.left.isEmpty()) moves.merge(g, m, (a, b) -> { a.moved += b.moved; a.left.addAll(b.left); if (a.error == null) a.error = b.error; return a; });
        } catch (RuntimeException | Error e) { /* a move that failed leaves the old folder as it was */ }
      }
      return to;
    });
  }

  /** What {@link #forGame} moved for the game in this session (null: nothing), for the module to tell the player once. */
  public static Moved moved(String game) { return moves.get(game); }

  /** The old folders to look in, each once. */
  static List<File> olds(String... oldNames) {
    List<File> out = new ArrayList<>();
    File docs = documents(), plain = new File(new File(System.getProperty("user.home")), "Documents");
    for (String n : oldNames) {
      if (n == null || n.trim().isEmpty()) continue;
      for (File d : new File[] { docs, plain }) {
        File f = new File(d, n).getAbsoluteFile();
        if (!out.contains(f)) out.add(f);
      }
    }
    return out;
  }

  /**
   * Move what is in from into to. When to does not exist yet, from is renamed to it (one step); else each item of from
   * is moved into to, folders merged, and an item whose name is taken stays in from. from is removed only when it ends
   * up empty. Nothing is copied over or deleted. A missing from does nothing.
   */
  public static Moved migrate(File from, File to) {
    Moved m = new Moved(from, to);
    if (from == null || to == null || !from.isDirectory()) return m;
    if (from.getAbsoluteFile().equals(to.getAbsoluteFile())) return m;
    try {
      File up = to.getAbsoluteFile().getParentFile();
      if (up != null && !up.isDirectory()) Files.createDirectories(up.toPath());
      if (!to.exists()) {
        try { Files.move(from.toPath(), to.toPath()); m.moved = 1; return m; }
        catch (IOException e) { Files.createDirectories(to.toPath()); }   // e.g. another volume: item by item below
      }
      if (!to.isDirectory()) { m.error = to + " is not a folder"; return m; }
      merge(from.toPath(), to.toPath(), "", m);
      String[] rest = from.list();
      if (rest != null && rest.length == 0) Files.deleteIfExists(from.toPath());
    } catch (IOException | RuntimeException e) {
      if (m.error == null) m.error = String.valueOf(e.getMessage());
    }
    return m;
  }

  private static void merge(Path from, Path to, String rel, Moved m) throws IOException {
    File[] items = from.toFile().listFiles();
    if (items == null) return;
    for (File item : items) {
      Path t = to.resolve(item.getName());
      String r = rel.isEmpty() ? item.getName() : rel + "/" + item.getName();
      if (!Files.exists(t, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
        try { Files.move(item.toPath(), t); m.moved++; continue; }
        catch (IOException e) {
          if (!item.isDirectory()) { m.left.add(r); if (m.error == null) m.error = String.valueOf(e.getMessage()); continue; }
          Files.createDirectories(t);   // a folder that cannot be renamed across: made, then filled item by item
        }
      }
      if (item.isDirectory() && Files.isDirectory(t, java.nio.file.LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(item.toPath())) {
        merge(item.toPath(), t, r, m);
        String[] rest = item.list();
        if (rest != null && rest.length == 0) Files.deleteIfExists(item.toPath());   // a folder we emptied; one with leftovers stays
      } else m.left.add(r);
    }
  }

  /** Forget this session's moves (tests). */
  static void reset() { done.clear(); moves.clear(); }
}
