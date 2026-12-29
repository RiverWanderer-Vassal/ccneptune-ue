package ccue.vassal;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The 12 days of Christmas alpha (Mark, 19 Dec 2026: "start with module and module/testing intro/tutorial only (say xmas
 * eve) then 1,2,3 etc games per day for the 12 days. For those who complete the previous step"). The module holds no
 * scenarios: each step's files live encrypted on the Fair Play service (Cloudflare R2), and the service opens a step on
 * its date for a player who completed the step before. This keeps the player's calendar, downloads the steps' files
 * into a cache beside Vassal's preferences (still encrypted: {@link AlphaContent} opens them with the step's key), and
 * reports progress: a tutorial lesson done, or a finished game played with Fair Play dice (the service checks it against
 * its own record of that game).
 *
 * <p>Service: {@code POST /alpha/status {secret, module}} -> {@code {name, today, steps: [{id, opens, open, done, kind,
 * lessons, scenarios, played, need, have}], keys}}; {@code POST /alpha/progress} (lesson or game) answers the same;
 * {@code POST /alpha/file {secret, module, name}} -> the file's encrypted bytes.
 */
public final class AlphaDays {
  /** One step of the calendar, as the service last told this player. */
  public static final class Step {
    public final String id, opens, at, kind; public final boolean open, done; public final int need, have;
    public final List<String> lessons, scenarios, played;
    Step(Map<String, Object> m) {
      id = s(m.get("id")); opens = s(m.get("opens")); at = m.get("at") == null ? null : s(m.get("at")); kind = s(m.get("kind"));
      open = Boolean.TRUE.equals(m.get("open")); done = Boolean.TRUE.equals(m.get("done"));
      need = n(m.get("need")); have = n(m.get("have"));
      lessons = l(m.get("lessons")); scenarios = l(m.get("scenarios")); played = l(m.get("played"));
    }
    /** The step's day: 0 for the first (Christmas Eve), then 1, 2 ... */
    public int day(List<Step> all) { return all.indexOf(this); }
  }
  /** The service's answer. */
  public static final class Status {
    public final String name; public final int today; public final List<Step> steps; public final Map<String, String> keys;
    public final String json;
    /** Early access by a code (fairplay-service 0.6.37, {@code early: {upTo, until}}): the days up to earlyUpTo open ahead of
     *  their date, each once the day before is done, until earlyUntil (an ISO moment); 0 and null without it. */
    public final int earlyUpTo; public final String earlyUntil;
    Status(String json) {
      this.json = json;
      Map<String, Object> m = obj(Json.parse(json));
      name = m.get("name") == null ? null : s(m.get("name")); today = n(m.get("today"));
      List<Step> st = new ArrayList<>(); for (Object o : list(m.get("steps"))) st.add(new Step(obj(o)));
      steps = Collections.unmodifiableList(st);
      Map<String, String> k = new LinkedHashMap<>();
      for (Map.Entry<String, Object> e : obj(m.get("keys")).entrySet()) if (String.valueOf(e.getValue()).matches("[0-9a-f]{64}")) k.put(e.getKey(), s(e.getValue()));
      keys = Collections.unmodifiableMap(k);
      Map<String, Object> e = obj(m.get("early"));
      earlyUpTo = n(e.get("upTo")); earlyUntil = e.get("until") == null ? null : s(e.get("until"));
    }
    /** Whether that day (1 for the first battle day) opens early for this player by a code. */
    public boolean early(int day) { return day >= 1 && day <= earlyUpTo; }
    /** Whether the step of that day (0 for the first) is open to this player: its battles may start. */
    public boolean open(int day) { return day >= 0 && day < steps.size() && steps.get(day).open; }
    /** The first step that is not open yet and not done, or null: a day already done (a code opened it early) is never
     *  the one to wait for (v0.112.0; Mark, 22 Dec 2026: "Testers progress stays too"). */
    public Step next() { for (Step s : steps) if (!s.open && !s.done) return s; return null; }
    /** The last open step not done yet (the one to finish to move on), or null. */
    public Step current() { Step c = null; for (Step s : steps) if (s.open && !s.done) c = s; return c; }
  }

  private final String module; private final File dir; private final AlphaContent content;
  private volatile Status last;

  /** For a module ({@code Fair.SERVICE_MODULE}), its files cached in {@code dir}, opened by {@code content}'s keys. */
  public AlphaDays(String module, File dir, AlphaContent content) {
    this.module = module; this.dir = dir; this.content = content;
    ccue.ui.PrivacyNotice.addSection("ui.privacy.alphaHead", "ui.privacy.alpha", AlphaAccess.PRIVACY_HEAD, AlphaAccess.PRIVACY);
    try { File f = new File(dir, "status.json"); if (f.isFile()) last = new Status(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
    catch (Exception ignored) { }
  }
  /** The module's cache: {@code <Vassal conf dir>/ccue-alpha/<module>}. */
  public static File cacheDir(String module) { return new File(VASSAL.Info.getConfDir(), "ccue-alpha/" + module); }

  /** The calendar as last heard (kept on disk, so it shows offline), or null before the first answer. */
  public Status last() { return last; }

  /**
   * A loader over {@code base} that also opens the cached files: {@code name} from the module, else its {@code .enc}
   * from the module, else its {@code .enc} from the cache. Use in place of {@link AlphaContent#wrap}.
   */
  public Function<String, InputStream> wrap(Function<String, InputStream> base) {
    return content.wrap(n -> {
      InputStream in = base.apply(n);
      if (in != null || !n.endsWith(".enc")) return in;
      File f = new File(dir, new File(n).getName());
      try { return f.isFile() ? new ByteArrayInputStream(Files.readAllBytes(f.toPath())) : null; } catch (Exception e) { return null; }
    });
  }

  /** Asks the service for the calendar, keeps its keys, downloads the steps' files not held yet and, once a run, replaces held ones the service has changed. */
  public Status sync(String url, String secret) throws Exception { return take(url, secret, post(url, "/alpha/status", body(secret, null))); }
  /** A tutorial lesson done (its id), then as {@link #sync}. */
  public Status lessonDone(String url, String secret, String lesson) throws Exception {
    return take(url, secret, post(url, "/alpha/progress", body(secret, "\"kind\":\"lesson\",\"id\":" + q(lesson))));
  }
  /** A game finished (scenario code, the Fair Play game id, a short result), then as {@link #sync}. */
  public Status gameDone(String url, String secret, String scenario, String gameId, String result) throws Exception {
    return take(url, secret, post(url, "/alpha/progress", body(secret, "\"kind\":\"game\",\"id\":" + q(scenario) + ",\"game\":" + q(gameId)
      + (result == null ? "" : ",\"result\":" + q(result.length() > 80 ? result.substring(0, 80) : result)))));
  }

  private Status take(String url, String secret, String json) throws Exception {
    Status st = new Status(json);
    content.replace(st.keys);
    dir.mkdirs();
    File tmp = new File(dir, "status.json.tmp"); Files.write(tmp.toPath(), json.getBytes(StandardCharsets.UTF_8));
    Files.move(tmp.toPath(), new File(dir, "status.json").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    last = st;
    // every step whose key came (from service 0.6.28 all of them: the battles show in full before their day; the module
    // starts only an open step's battles, see Status.open)
    // one file that fails is tried again next time; the others still come (Mark, 20 Dec 2026: "some scenarios are in
    // the catalogue others still get the green screen treatment")
    int got = 0; Exception first = null;
    for (Step s : st.steps) if (s.open || st.keys.containsKey(s.id)) for (String code : s.scenarios) for (String n : new String[] { code + ".txt", code + ".notes.txt" }) {
      File f = new File(dir, n + ".enc");
      boolean held = f.isFile() && f.length() > 0;
      if (held && checked.contains(n)) continue;
      byte[] b;
      try { b = file(url, secret, n); }
      catch (DiceService.Refused r) { if (r.status == 404) continue; if (r.status == 401 || r.status == 403) throw r; if (!held && first == null) first = r; continue; }
      catch (Exception e) { if (!held && first == null) first = e; continue; }
      checked.add(n);
      if (held && Arrays.equals(b, Files.readAllBytes(f.toPath()))) continue;
      File t = new File(dir, n + ".enc.tmp"); Files.write(t.toPath(), b);
      Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      got++;
    }
    downloaded = got; failed = first;
    return st;
  }

  /** The files fetched again this run. A file already held is fetched once a run and replaced when the service's copy
   *  differs, so a corrected battle reaches players who downloaded it before (Mark, 28 Dec 2026: BH04 Lützen's Iron
   *  Will and melee rule; before this a held file was never fetched again). A game already begun keeps the battle text
   *  it started with (it carries it); a held file that cannot be fetched stays as it is, and is not reported as failed. */
  private final Set<String> checked = new HashSet<>();
  /** Files the last sync downloaded or replaced (the game refreshes its list when any came), and the first that failed, or null. */
  private volatile int downloaded; private volatile Exception failed;
  public int downloaded() { return downloaded; }
  public Exception failed() { return failed; }
  private byte[] file(String url, String secret, String name) throws Exception {
    HttpResponse<byte[]> res = HTTP.send(req(url, "/alpha/file", body(secret, "\"name\":" + q(name))), HttpResponse.BodyHandlers.ofByteArray());
    if (res.statusCode() != 200) throw new DiceService.Refused(res.statusCode(), error(new String(res.body(), StandardCharsets.UTF_8), res.statusCode()));
    return res.body();
  }
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private String post(String url, String path, String body) throws Exception {
    HttpResponse<String> res = HTTP.send(req(url, path, body), HttpResponse.BodyHandlers.ofString());
    String b = res.body() == null ? "" : res.body();
    if (res.statusCode() != 200) throw new DiceService.Refused(res.statusCode(), error(b, res.statusCode()));
    return b;
  }
  private static HttpRequest req(String url, String path, String body) {
    return HttpRequest.newBuilder(URI.create(url.replaceAll("/+$", "") + path)).timeout(Duration.ofSeconds(20))
      .header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
  }
  private String body(String secret, String more) { return "{\"module\":" + q(module) + ",\"secret\":" + q(secret) + (more == null ? "" : "," + more) + "}"; }
  private static String error(String b, int status) {
    try { Object e = obj(Json.parse(b)).get("error"); if (e != null) return s(e); } catch (RuntimeException ignored) { }
    return "HTTP " + status;
  }
  private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

  static String s(Object o) { return o == null ? "" : String.valueOf(o); }
  static int n(Object o) { return o instanceof Number ? ((Number) o).intValue() : 0; }
  @SuppressWarnings("unchecked") static Map<String, Object> obj(Object o) { return o instanceof Map ? (Map<String, Object>) o : Collections.emptyMap(); }
  @SuppressWarnings("unchecked") static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : Collections.emptyList(); }
  static List<String> l(Object o) { List<String> r = new ArrayList<>(); for (Object x : list(o)) r.add(s(x)); return Collections.unmodifiableList(r); }

  /** Just enough JSON for the service's answers: objects, arrays, strings, numbers, true, false, null. */
  static final class Json {
    private final String t; private int i;
    private Json(String t) { this.t = t; }
    static Object parse(String t) { Json j = new Json(t); Object v = j.value(); j.ws(); if (j.i != t.length()) throw new IllegalArgumentException("json: trailing text"); return v; }
    private void ws() { while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++; }
    private Object value() {
      ws(); if (i >= t.length()) throw new IllegalArgumentException("json: end");
      char c = t.charAt(i);
      if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (t.charAt(i) == '}') { i++; return m; }
        while (true) { ws(); String k = string(); ws(); expect(':'); m.put(k, value()); ws(); if (t.charAt(i) == ',') { i++; continue; } expect('}'); return m; } }
      if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (t.charAt(i) == ']') { i++; return l; }
        while (true) { l.add(value()); ws(); if (t.charAt(i) == ',') { i++; continue; } expect(']'); return l; } }
      if (c == '"') return string();
      if (t.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
      if (t.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
      if (t.startsWith("null", i)) { i += 4; return null; }
      int s = i; while (i < t.length() && "+-0123456789.eE".indexOf(t.charAt(i)) >= 0) i++;
      if (s == i) throw new IllegalArgumentException("json: unexpected " + c);
      return Double.parseDouble(t.substring(s, i));
    }
    private void expect(char c) { if (i >= t.length() || t.charAt(i) != c) throw new IllegalArgumentException("json: expected " + c); i++; }
    private String string() {
      expect('"'); StringBuilder b = new StringBuilder();
      while (true) {
        char c = t.charAt(i++);
        if (c == '"') return b.toString();
        if (c != '\\') { b.append(c); continue; }
        char e = t.charAt(i++);
        switch (e) {
          case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
          case 'b': b.append('\b'); break; case 'f': b.append('\f'); break;
          case 'u': b.append((char) Integer.parseInt(t.substring(i, i + 4), 16)); i += 4; break;
          default: b.append(e);
        }
      }
    }
  }
}
