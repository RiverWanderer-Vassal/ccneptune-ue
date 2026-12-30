// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

/**
 * Where a game's tournament schedules come from: the approved schedules repository (organisers submit a schedule as
 * a pull request; it is checked and approved there, Mark 14 Dec 2026), fetched at most once a day into a cache, with
 * the schedules the module was built with as the fallback. The module never loads a schedule from anywhere else.
 * Call {@link #refresh} off the event thread.
 */
public final class Feed {
  /** The approved schedules: &lt;game&gt;/index.json lists the files beside it. */
  public static final String BASE = "https://raw.githubusercontent.com/RiverWanderer-Vassal/ue-tournaments/main/";
  static final long DAY = 24L * 3600 * 1000;

  private final String game; private final Path cache; private final Function<String, String> bundled; private final String[] bundledNames;
  private final String base;
  /** Fetches a URL's text, or null; replaced by tests. */
  Function<String, String> http = Feed::get;

  /**
   * @param game the game's id (CCN, CCA, CCM, CCSB)
   * @param cache a folder of the module's own for the fetched files (made when needed)
   * @param bundledNames the schedule files the module carries, read through {@code bundled} (name to text, or null)
   */
  public Feed(String game, Path cache, String[] bundledNames, Function<String, String> bundled) { this(game, cache, bundledNames, bundled, BASE); }
  /** True once a module has made a Feed: it fetches the schedules once a day, so its privacy notice says so
   *  (core v0.168.0, {@code ccue.ui.PrivacyNotice}, key {@code ui.privacy.sum.tourn}). */
  public static volatile boolean inUse;
  Feed(String game, Path cache, String[] bundledNames, Function<String, String> bundled, String base) {
    inUse = true;
    this.game = game; this.cache = cache; this.bundledNames = bundledNames == null ? new String[0] : bundledNames; this.bundled = bundled; this.base = base;
  }

  /** Fetches the schedules again if the last fetch was more than a day ago (or force). True if anything changed. */
  public synchronized boolean refresh(boolean force) {
    try {
      Path stamp = cache.resolve("fetched");
      if (!force && Files.exists(stamp) && System.currentTimeMillis() - Files.getLastModifiedTime(stamp).toMillis() < DAY) return false;
      String index = http.apply(base + game + "/index.json");
      if (index == null) return false;
      Object o = JsonIn.parse(index);
      List<Object> files = o instanceof Map ? Schedule.list(Schedule.obj(o).get("files")) : Schedule.list(o);
      Files.createDirectories(cache);
      boolean changed = false; Set<String> keep = new HashSet<>();
      for (Object f : files) {
        String name = Schedule.str(f);
        if (name == null || !name.matches("[A-Za-z0-9._-]+\\.tournament\\.json")) continue;
        String text = http.apply(base + game + "/" + name);
        if (text == null) { keep.add(name); continue; }
        try { Schedule.parse(text); } catch (RuntimeException e) { continue; }   // never keep a file that does not read
        keep.add(name);
        Path p = cache.resolve(name);
        if (!Files.exists(p) || !new String(Files.readAllBytes(p), StandardCharsets.UTF_8).equals(text)) { Files.write(p, text.getBytes(StandardCharsets.UTF_8)); changed = true; }
      }
      try (DirectoryStream<Path> d = Files.newDirectoryStream(cache, "*.tournament.json")) {
        for (Path p : d) if (!keep.contains(p.getFileName().toString())) { Files.delete(p); changed = true; }   // withdrawn
      }
      Files.write(stamp, new byte[0]);
      return changed;
    } catch (IOException | RuntimeException e) { return false; }
  }

  /**
   * The schedules for this game that it can use (no problems for {@code rules}), fetched ones before the module's
   * own of the same id, each id once, in the order of their first round's due date.
   */
  public synchronized List<Schedule> schedules(TournamentRules rules) {
    Map<String, Schedule> byId = new LinkedHashMap<>();
    if (cache != null && Files.isDirectory(cache)) {
      try (DirectoryStream<Path> d = Files.newDirectoryStream(cache, "*.tournament.json")) {
        List<Path> ps = new ArrayList<>(); for (Path p : d) ps.add(p); Collections.sort(ps);
        for (Path p : ps) add(byId, new String(Files.readAllBytes(p), StandardCharsets.UTF_8), rules);
      } catch (IOException ignored) { }
    }
    for (String n : bundledNames) add(byId, bundled.apply(n), rules);
    return new ArrayList<>(byId.values());
  }
  private static void add(Map<String, Schedule> byId, String text, TournamentRules rules) {
    if (text == null) return;
    try {
      Schedule s = Schedule.parse(text);
      if (byId.containsKey(s.id) || !s.problems(rules).isEmpty()) return;
      byId.put(s.id, s);
    } catch (RuntimeException ignored) { }
  }

  static String get(String url) {
    try {
      HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
      c.setConnectTimeout(8000); c.setReadTimeout(15000); c.setRequestProperty("User-Agent", "cc-ue-module");
      if (c.getResponseCode() != 200) return null;
      try (InputStream in = c.getInputStream()) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    } catch (IOException | RuntimeException e) { return null; }
  }
}
