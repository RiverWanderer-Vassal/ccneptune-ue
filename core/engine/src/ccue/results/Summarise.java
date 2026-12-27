package ccue.results;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * Offline summariser: turns .vlog/.vsav files into results summaries (JSON) and one CSV row per game.
 * Usage (with the game's engine and hooks on the classpath):
 *   java ccue.results.Summarise <hooks class> <file or folder>... [--out <folder>] [--csv <file>]
 * e.g. java -cp core:ccnue ccue.results.Summarise ccnue.results.CcnResults "Documents/C&C Ultimate Edition for Vassal/Napoleonics" --csv games.csv
 * A "Game NNN.times" file beside a log is used for its times. Games that fail to replay are listed, not fatal.
 */
public final class Summarise {
  private Summarise() {}

  public static final String[] CSV = { "file", "id", "module", "scenario_code", "scenario_name", "outcome", "winner", "reason",
    "banners_top", "banners_bottom", "target", "side_turns", "blocks_top_start", "blocks_top_end", "blocks_bottom_start",
    "blocks_bottom_end", "start", "played_s", "dice_top", "hits_top", "expected_top", "luck_top", "dice_bottom",
    "hits_bottom", "expected_bottom", "luck_bottom", "undos" };

  @SuppressWarnings("unchecked")
  public static void main(String[] args) throws Exception {
    if (args.length < 2) { System.err.println("usage: Summarise <hooks class> <file or folder>... [--out <folder>] [--csv <file>]"); System.exit(2); }
    ResultsHooks<Object> hooks = (ResultsHooks<Object>) Class.forName(args[0]).getDeclaredConstructor().newInstance();
    Path out = null, csv = null; List<Path> inputs = new ArrayList<>();
    for (int i = 1; i < args.length; i++) {
      if (args[i].equals("--out")) out = Paths.get(args[++i]);
      else if (args[i].equals("--csv")) csv = Paths.get(args[++i]);
      else inputs.add(Paths.get(args[i]));
    }
    List<Path> files = new ArrayList<>();
    for (Path p : inputs) {
      if (Files.isDirectory(p)) try (Stream<Path> s = Files.walk(p)) { s.filter(f -> f.toString().matches("(?i).*\\.(vlog|vsav|game)$")).sorted().forEach(files::add); }
      else files.add(p);
    }
    if (out != null) Files.createDirectories(out);
    StringBuilder rows = new StringBuilder(String.join(",", CSV)).append('\n');
    int ok = 0, skipped = 0, failed = 0;
    for (Path f : files) {
      try {
        GameLog log = GameLog.read(f, hooks.stateTag(), hooks.actionTag());
        if (log == null || log.history.isEmpty()) { skipped++; continue; }
        Path tf = f.resolveSibling(f.getFileName().toString().replaceFirst("(?i)\\.(vlog|vsav|game)$", "") + ".times");
        Timeline tl = Files.exists(tf) ? Timeline.parse(new String(Files.readAllBytes(tf), StandardCharsets.UTF_8)) : null;
        String id = log.hashId(hooks.module());
        Map<String, Object> s = Summariser.summarise(hooks, log.scenarioRef, log.history, tl, id, Map.of());
        if (out != null) Files.write(out.resolve(id + ".json"), Json.write(s).getBytes(StandardCharsets.UTF_8));
        rows.append(row(f, s, log.undos)).append('\n');
        ok++;
      } catch (Exception | Error e) {
        failed++;
        System.err.println("FAILED " + f + ": " + e);
      }
    }
    if (csv != null) Files.write(csv, rows.toString().getBytes(StandardCharsets.UTF_8));
    else System.out.print(rows);
    System.err.printf("%d games summarised, %d files without a %s game, %d failed%n", ok, skipped, hooks.module(), failed);
    if (failed > 0) System.exit(1);
  }

  @SuppressWarnings("unchecked")
  public static String row(Path f, Map<String, Object> s, int undos) {
    Map<String, Object> g = (Map<String, Object>) s.get("game"), sc = (Map<String, Object>) g.get("scenario");
    Map<String, Object> r = (Map<String, Object>) s.get("result"), b = (Map<String, Object>) r.get("banners");
    Map<String, Object> t = (Map<String, Object>) s.get("time"), fo = (Map<String, Object>) s.get("forces"), d = (Map<String, Object>) s.get("dice");
    List<String> sides = new ArrayList<>(b.keySet());
    String s0 = sides.get(0), s1 = sides.size() > 1 ? sides.get(1) : s0;
    List<Object> v = new ArrayList<>(Arrays.asList(f.getFileName(), g.get("id"), g.get("module"), sc.get("code"), sc.get("name"),
      r.get("outcome"), r.get("winner"), r.get("reason"), b.get(s0), b.get(s1), r.get("target"), r.get("sideTurns"),
      get(fo, s0, "start", "blocks"), get(fo, s0, "end", "blocks"), get(fo, s1, "start", "blocks"), get(fo, s1, "end", "blocks"),
      t.get("start"), t.get("playedS"),
      get(d, s0, "dice"), get(d, s0, "hits"), get(d, s0, "expectedHits"), get(d, s0, "luck"),
      get(d, s1, "dice"), get(d, s1, "hits"), get(d, s1, "expectedHits"), get(d, s1, "luck"), undos));
    return v.stream().map(Summarise::cell).collect(Collectors.joining(","));
  }

  @SuppressWarnings("unchecked")
  static Object get(Map<String, Object> m, String... path) {
    Object o = m;
    for (String k : path) { if (!(o instanceof Map)) return null; o = ((Map<String, Object>) o).get(k); }
    return o;
  }

  static String cell(Object o) {
    if (o == null) return "";
    String s = String.valueOf(o);
    return s.matches(".*[,\"\\n].*") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
  }
}
