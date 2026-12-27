package ccue.vassal;

import ccue.ui.StartStrings;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Help › Update this module… and the start-up check (docs/standards.md, "Update this module"; Mark, 26 Nov 2026:
 * "Help can include an update this module link too - instead of going to the vassal page"; releases on GitHub "in sync
 * with the vassal catalogue", "public readable").
 * <p>Where releases live: the public repository RiverWanderer-Vassal/vassal-module-issues (Mark, 26 Nov 2026), one GitHub
 * release per module version (tag {@code <game>-v<version>}, the full and Guest .vmod as its files), and
 * {@code releases/versions.json} on its main branch, which says per game and build the newest version, its date, the
 * file's address, size and SHA-256, and its What's new. The release step (tools/publish-release.sh) writes the release,
 * the same file to Vassal's module library, and versions.json last, so a module is offered only what is already out.</p>
 * <pre>{ "ccn": { "full":  { "version": "0.1.258", "date": "2026-11-26", "url": "https://github.com/…/CCNapoleonicsUltimate.vmod",
 *                       "size": 39812345, "sha256": "…", "news": "…" },
 *            "guest": { … } }, "cca": { … } }</pre>
 * <p>Installing: the file is downloaded beside the module, checked against its size and SHA-256, the module in use is
 * moved into a {@code Previous} folder beside it (named with its version), and the new file takes its place and name,
 * so Vassal's library opens the new version next time. Where the system will not move a file in use (Windows), the new
 * file is left beside the old one with its version in the name, and the player is told how to add it. Nothing about
 * the player is sent: the check is one plain download of versions.json.</p>
 */
public final class ModuleUpdate {
  private ModuleUpdate() {}

  /** Where the modules read what is newest. */
  public static String versionsUrl = "https://raw.githubusercontent.com/RiverWanderer-Vassal/vassal-module-issues/main/releases/versions.json";
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

  /** One build's newest release. */
  public static final class Release {
    public String version, date, url, sha256, news; public long size;
    @Override public String toString() { return version + " " + url; }
  }

  /** The newest release of {@code game} ("ccn", "cca", …) and {@code build} ("full", "guest", "public", …), or null when
   *  versions.json has none. Network: call it off the Swing thread. */
  public static Release latest(String game, String build) throws IOException {
    HttpRequest rq = HttpRequest.newBuilder(URI.create(versionsUrl)).timeout(Duration.ofSeconds(10)).header("Cache-Control", "no-cache").GET().build();
    try {
      HttpResponse<String> r = HTTP.send(rq, HttpResponse.BodyHandlers.ofString());
      if (r.statusCode() != 200) throw new IOException("versions.json: HTTP " + r.statusCode());
      return parse(r.body(), game, build);
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
  }

  /** Reads one build's release out of versions.json's text. */
  @SuppressWarnings("unchecked")
  public static Release parse(String json, String game, String build) {
    Object all = new Json(json).value();
    if (!(all instanceof Map)) return null;
    Object g = ((Map<String, Object>) all).get(game); if (!(g instanceof Map)) return null;
    Object b = ((Map<String, Object>) g).get(build); if (!(b instanceof Map)) return null;
    Map<String, Object> m = (Map<String, Object>) b;
    Release r = new Release();
    r.version = str(m.get("version")); r.date = str(m.get("date")); r.url = str(m.get("url")); r.sha256 = str(m.get("sha256")); r.news = str(m.get("news"));
    r.size = m.get("size") instanceof Number ? ((Number) m.get("size")).longValue() : 0;
    return r.version == null || r.url == null ? null : r;
  }
  static String str(Object o) { return o == null ? null : o.toString(); }

  /** Whether r is newer than the version in use. */
  public static boolean newer(Release r, String current) { return r != null && ccue.ui.FrontDoor.compareVersions(r.version, current) > 0; }

  /** What installing did. */
  public enum Outcome { REPLACED, BESIDE }
  public static final class Installed { public Outcome outcome; public Path path; }

  /**
   * Downloads r and puts it in place of {@code current} (the module file in use), keeping the old one in Previous.
   * {@code progress} gets 0–100. Throws when the download is incomplete or does not match its SHA-256; nothing is changed
   * then.
   */
  public static Installed install(Release r, Path current, String currentVersion, Consumer<Integer> progress) throws IOException {
    Path dir = current.toAbsolutePath().getParent();
    String name = current.getFileName().toString(), base = name.replaceFirst("\\.vmod$", "");
    Path part = dir.resolve(base + " v" + r.version + ".vmod.part");
    download(r, part, progress);
    Installed done = new Installed();
    Path prevDir = dir.resolve("Previous"), prev = prevDir.resolve(base + " v" + currentVersion + ".vmod");
    try {
      Files.createDirectories(prevDir);
      Files.move(current, prev, StandardCopyOption.REPLACE_EXISTING);
      try { Files.move(part, current, StandardCopyOption.ATOMIC_MOVE); }
      catch (AtomicMoveNotSupportedException e) { Files.move(part, current); }
      done.outcome = Outcome.REPLACED; done.path = current;
    } catch (IOException e) {
      // a module file in use cannot be moved (Windows): put the old one back if it went, leave the new one beside it
      if (!Files.exists(current) && Files.exists(prev)) try { Files.move(prev, current); } catch (IOException ignored) { }
      Path beside = dir.resolve(base + " v" + r.version + ".vmod");
      Files.move(part, beside, StandardCopyOption.REPLACE_EXISTING);
      done.outcome = Outcome.BESIDE; done.path = beside;
    }
    return done;
  }

  static void download(Release r, Path to, Consumer<Integer> progress) throws IOException {
    HttpRequest rq = HttpRequest.newBuilder(URI.create(r.url)).timeout(Duration.ofMinutes(10)).GET().build();
    MessageDigest sha;
    try { sha = MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    long got = 0;
    try {
      HttpResponse<InputStream> resp = HTTP.send(rq, HttpResponse.BodyHandlers.ofInputStream());
      if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode());
      long size = r.size > 0 ? r.size : resp.headers().firstValueAsLong("Content-Length").orElse(-1);
      try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(to)) {
        byte[] buf = new byte[1 << 16]; int last = -1;
        for (int n; (n = in.read(buf)) > 0; ) {
          out.write(buf, 0, n); sha.update(buf, 0, n); got += n;
          if (progress != null && size > 0) { int pc = (int) Math.min(100, got * 100 / size); if (pc != last) { progress.accept(pc); last = pc; } }
        }
      }
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); Files.deleteIfExists(to); throw new IOException(e); }
    catch (IOException e) { Files.deleteIfExists(to); throw e; }
    String hex = hex(sha.digest());
    if ((r.size > 0 && got != r.size) || (r.sha256 != null && !r.sha256.isEmpty() && !hex.equalsIgnoreCase(r.sha256))) {
      Files.deleteIfExists(to); throw new Damaged();
    }
  }
  /** The download did not match its size or SHA-256. */
  public static final class Damaged extends IOException { Damaged() { super("incomplete download"); } }
  static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }

  /** The module file in use, from Vassal; null when it cannot be told. */
  public static Path currentModule() {
    try { return Paths.get(VASSAL.build.GameModule.getGameModule().getDataArchive().getName()); }
    catch (RuntimeException | LinkageError e) { return null; }
  }

  /** The size in words ("38 MB"). */
  public static String size(long b) { return b >= 1 << 20 ? Math.round(b / 1048576.0) + " MB" : Math.max(1, Math.round(b / 1024.0)) + " KB"; }

  /**
   * The start-up check, off the Swing thread: {@code found} gets the newer release on the Swing thread, if there is one.
   * Quiet when there is none or the check fails. The game skips it when the player has switched it off
   * ({@code update.checkPref}, on by default; Mark, 26 Nov 2026).
   */
  public static void checkAtStart(String game, String build, String current, Consumer<Release> found) {
    Thread t = new Thread(() -> {
      try { Release r = latest(game, build); if (newer(r, current)) SwingUtilities.invokeLater(() -> found.accept(r)); }
      catch (IOException | RuntimeException e) { /* quiet: offline, or nothing published yet */ }
    }, "ccue-update-check");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
  }

  /**
   * Help › Update this module…: checks (unless {@code known} is given), shows what's new and installs on the player's
   * word. {@code t} is the game's strings (StartStrings keys).
   */
  public static void showDialog(Window owner, String game, String build, String current, Release known, BiFunction<String, Object[], String> t) {
    JDialog d = new JDialog(owner, StartStrings.t(t, "update.title"), java.awt.Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(new BorderLayout(0, 10)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    JLabel head = new JLabel(); JTextArea news = new JTextArea(10, 52); news.setEditable(false); news.setLineWrap(true); news.setWrapStyleWord(true);
    JLabel how = new JLabel("<html><body style='width:380px'>" + StartStrings.t(t, "update.how") + "</body></html>");
    JProgressBar bar = new JProgressBar(0, 100); bar.setStringPainted(true); bar.setVisible(false);
    JButton later = new ccue.ui.ReadableButton(StartStrings.t(t, "update.later")), go = new ccue.ui.ReadableButton();
    JPanel mid = new JPanel(new BorderLayout(0, 8)); mid.add(new JScrollPane(news), BorderLayout.CENTER); mid.add(how, BorderLayout.SOUTH);
    JPanel south = new JPanel(new BorderLayout()); south.add(bar, BorderLayout.NORTH);
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT)); bs.add(later); bs.add(go); south.add(bs, BorderLayout.SOUTH);
    p.add(head, BorderLayout.NORTH); p.add(mid, BorderLayout.CENTER); p.add(south, BorderLayout.SOUTH);
    d.setContentPane(p);
    later.addActionListener(e -> d.dispose());
    Consumer<Release> fill = r -> {
      if (!newer(r, current)) {
        head.setText(html(StartStrings.t(t, "update.current", current)));
        mid.setVisible(false); go.setVisible(false); later.setText(StartStrings.t(t, "update.close")); d.pack(); return;
      }
      head.setText(html(StartStrings.t(t, "update.have", current, r.version, r.date == null ? "" : r.date)));
      news.setText(r.news == null ? "" : StartStrings.t(t, "update.news", r.version) + "\n\n" + r.news); news.setCaretPosition(0);
      go.setText(StartStrings.t(t, "update.install", r.size > 0 ? size(r.size) : "?")); go.setVisible(true);
      d.getRootPane().setDefaultButton(go);
      for (java.awt.event.ActionListener l : go.getActionListeners()) go.removeActionListener(l);
      go.addActionListener(e -> {
        Path cur = currentModule();
        if (cur == null) { head.setText(html(StartStrings.t(t, "update.failed", "the module file was not found"))); return; }
        ccue.ui.FrontDoor.available(go, false, null); ccue.ui.FrontDoor.available(later, false, null); bar.setVisible(true); bar.setString(StartStrings.t(t, "update.downloading", r.version)); d.pack();
        new SwingWorker<Installed, Integer>() {
          @Override protected Installed doInBackground() throws Exception { return install(r, cur, current, pc -> publish(pc)); }
          @Override protected void process(List<Integer> c) { bar.setValue(c.get(c.size() - 1)); }
          @Override protected void done() {
            bar.setVisible(false); ccue.ui.FrontDoor.available(later, true, null); later.setText(StartStrings.t(t, "update.close")); go.setVisible(false); mid.setVisible(false);
            try {
              Installed in = get();
              head.setText(html(in.outcome == Outcome.REPLACED ? StartStrings.t(t, "update.done", r.version) : StartStrings.t(t, "update.beside", r.version, in.path.toString())));
            } catch (Exception x) {
              Throwable c = x.getCause() != null ? x.getCause() : x;
              head.setText(html(c instanceof Damaged ? StartStrings.t(t, "update.damaged") : StartStrings.t(t, "update.failed", String.valueOf(c.getMessage()))));
              ccue.ui.FrontDoor.available(go, true, null); go.setVisible(true); mid.setVisible(true);
            }
            d.pack();
          }
        }.execute();
      });
      mid.setVisible(true); d.pack();
    };
    if (known != null) fill.accept(known);
    else {
      head.setText(html("…")); mid.setVisible(false); go.setVisible(false);
      new SwingWorker<Release, Void>() {
        @Override protected Release doInBackground() throws Exception { return latest(game, build); }
        @Override protected void done() {
          try { fill.accept(get()); }
          catch (Exception x) { head.setText(html(StartStrings.t(t, "update.offline"))); later.setText(StartStrings.t(t, "update.close")); d.pack(); }
        }
      }.execute();
    }
    d.pack(); d.setLocationRelativeTo(owner); d.setVisible(true);
  }
  static String html(String s) { return "<html><body style='width:380px'>" + s.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>"; }

  /** A small JSON reader: objects, arrays, strings, numbers, true, false, null. */
  static final class Json {
    final String s; int i;
    Json(String s) { this.s = s; }
    Object value() {
      ws(); char c = s.charAt(i);
      if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (s.charAt(i) == '}') { i++; return m; }
        while (true) { ws(); String k = string(); ws(); i++; m.put(k, value()); ws(); if (s.charAt(i++) == '}') return m; } }
      if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (s.charAt(i) == ']') { i++; return l; }
        while (true) { l.add(value()); ws(); if (s.charAt(i++) == ']') return l; } }
      if (c == '"') return string();
      if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
      if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
      if (s.startsWith("null", i)) { i += 4; return null; }
      int st = i; while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
      String n = s.substring(st, i);
      return n.matches("-?\\d+") ? (Object) Long.parseLong(n) : (Object) Double.parseDouble(n);
    }
    String string() {
      StringBuilder b = new StringBuilder(); i++;
      while (true) {
        char c = s.charAt(i++);
        if (c == '"') return b.toString();
        if (c != '\\') { b.append(c); continue; }
        char e = s.charAt(i++);
        switch (e) {
          case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
          case 'b': b.append('\b'); break; case 'f': b.append('\f'); break;
          case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
          default: b.append(e);
        }
      }
    }
    void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
  }
}
