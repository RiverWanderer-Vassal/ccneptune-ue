package ccue.vassal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client of the report relay on the fairplay service (cc-ue-core docs/reporting.md, "Without a GitHub account"; the
 * service's src/reports.js): the module sends a report and its files, and the service opens the issue in vassal-module-issues
 * with a token kept as a Worker secret. The module carries no secret.
 *
 * <pre>
 *   POST /reports                 { module, kind, title, fields, files: [{name}] }  -> { reportId, uploadToken, uploads }
 *   PUT  /reports/:id/files/:name the file (x-upload-token)
 *   POST /reports/:id/submit      (x-upload-token)                                  -> { issue, url }
 * </pre>
 * A test report of a game already reported answers at once with that issue ({@code duplicate: true}).
 *
 * In core (next release after v0.8.1) (from CCN UE 0.1.153): no game types; the game supplies its relay module id (fairplay-service
 * MODULES), the fields and the files. The relay's address: {@link DiceService#HOME}, or {@code -Dccue.reportRelay=…}.
 * Network work: call it off the event thread.
 */
public final class ReportRelay {
  private ReportRelay() {}

  /** The relay's address: the fairplay service, or {@code -Dccue.reportRelay=…} (tests: a local {@code wrangler dev}). */
  public static String base() {
    String b = System.getProperty("ccue.reportRelay");
    return b != null && !b.trim().isEmpty() ? b.trim().replaceAll("/+$", "") : DiceService.HOME;
  }

  /** The issue opened (or found, for a duplicate). */
  public static final class Result {
    public final int issue; public final String url; public final boolean duplicate;
    Result(int issue, String url, boolean duplicate) { this.issue = issue; this.url = url; this.duplicate = duplicate; }
  }
  /** The relay refused the report or couldn't be reached: its status (0 when unreachable) and message. */
  public static final class Failed extends IOException {
    public final int status;
    Failed(int status, String message) { super(message); this.status = status; }
  }

  /** A file to attach: its name (.zip, .png, .jpg or .txt) and bytes. */
  public static final class Attachment {
    public final String name; public final byte[] bytes;
    public Attachment(String name, byte[] bytes) { this.name = name; this.bytes = bytes; }
  }

  /** Sends a report: creates it, uploads each file, submits it. Blocks; throws {@link Failed}. */
  public static Result send(String module, String kind, String title, Map<String, String> fields, List<Attachment> files) throws Failed {
    return send(module, kind, title, fields, null, files);
  }

  /**
   * As {@link #send(String, String, String, Map, List)}, with the reporter's contact email (null or blank: none). The relay
   * keeps it privately with the report and never puts it in the issue (docs/reporting.md, docs/privacy.md).
   */
  public static Result send(String module, String kind, String title, Map<String, String> fields, String email, List<Attachment> files) throws Failed {
    String base = base();
    StringBuilder js = new StringBuilder("{\"module\":").append(q(module)).append(",\"kind\":").append(q(kind)).append(",\"title\":").append(q(title)).append(",\"fields\":{");
    boolean first = true;
    for (Map.Entry<String, String> e : fields.entrySet()) {
      if (e.getValue() == null || e.getValue().isEmpty()) continue;
      if (!first) js.append(','); first = false;
      js.append(q(e.getKey())).append(':').append(q(e.getValue()));
    }
    js.append('}');
    if (email != null && !email.trim().isEmpty()) js.append(",\"email\":").append(q(email.trim()));
    js.append(",\"files\":[");
    for (int i = 0; i < files.size(); i++) js.append(i == 0 ? "" : ",").append("{\"name\":").append(q(files.get(i).name)).append('}');
    js.append("]}");
    String created = call("POST", base + "/reports", js.toString().getBytes(StandardCharsets.UTF_8), "application/json", null);
    if (bool(created, "duplicate")) return new Result(num(created, "issue"), str(created, "url"), true);
    String id = str(created, "reportId"), token = str(created, "uploadToken");
    if (id == null || token == null) throw new Failed(0, "unexpected answer: " + created);
    List<String> urls = new ArrayList<>();
    Matcher m = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]*)\"").matcher(created);
    while (m.find()) urls.add(unq(m.group(1)));
    for (int i = 0; i < files.size(); i++) {
      String u = i < urls.size() ? urls.get(i) : base + "/reports/" + id + "/files/" + enc(files.get(i).name);
      call("PUT", u, files.get(i).bytes, "application/octet-stream", token);
    }
    String done = call("POST", base + "/reports/" + id + "/submit", "{}".getBytes(StandardCharsets.UTF_8), "application/json", token);
    return new Result(num(done, "issue"), str(done, "url"), false);
  }

  /**
   * Has a test report of this game gone already, from any player's computer (fairplay-service
   * {@code GET /reports/test-games/:module/:key}; Mark, 6 Dec 2026: "once one player per game reports, stop prompting")?
   * The issue's number (0 while the first copy is still opening it), or -1 when not. Throws {@link Failed} when the relay
   * can't say (unreachable, or a relay from before the check: 404); the caller then offers the report as before.
   */
  public static int reported(String module, String key) throws Failed {
    HttpURLConnection c = null;
    try {
      c = (HttpURLConnection) new URL(base() + "/reports/test-games/" + enc(module) + "/" + enc(key)).openConnection();
      c.setConnectTimeout(3000); c.setReadTimeout(3000);
      c.setRequestProperty("user-agent", "cc-ue report relay client");
      int st = c.getResponseCode();
      String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) throw new Failed(st, "HTTP " + st);
      return bool(reply, "reported") ? num(reply, "issue") : -1;
    } catch (Failed f) { throw f; }
    catch (IOException | RuntimeException e) { throw new Failed(0, e.getClass().getSimpleName()); }
    finally { if (c != null) c.disconnect(); }
  }

  static String call(String method, String url, byte[] body, String type, String token) throws Failed {
    HttpURLConnection c = null;
    try {
      c = (HttpURLConnection) new URL(url).openConnection();
      c.setRequestMethod(method);
      c.setConnectTimeout(10000); c.setReadTimeout(60000);
      c.setRequestProperty("content-type", type);
      c.setRequestProperty("user-agent", "cc-ue report relay client");
      if (token != null) c.setRequestProperty("x-upload-token", token);
      c.setDoOutput(true);
      c.setFixedLengthStreamingMode(body.length);
      try (OutputStream o = c.getOutputStream()) { o.write(body); }
      int st = c.getResponseCode();
      String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { String err = str(reply, "error"); throw new Failed(st, err != null ? err : "HTTP " + st); }
      return reply;
    } catch (Failed f) { throw f; }
    catch (IOException | RuntimeException e) { throw new Failed(0, e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage())); }
    finally { if (c != null) c.disconnect(); }
  }
  static String read(InputStream in) throws IOException {
    if (in == null) return "";
    try (InputStream i = in) { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n; while ((n = i.read(buf)) > 0) b.write(buf, 0, n); return b.toString("UTF-8"); }
  }

  // ---- a little JSON: the service's answers are flat
  static String str(String json, String key) {
    Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json == null ? "" : json);
    return m.find() ? unq(m.group(1)) : null;
  }
  static int num(String json, String key) {
    Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json == null ? "" : json);
    return m.find() ? Integer.parseInt(m.group(1)) : 0;
  }
  static boolean bool(String json, String key) { return json != null && Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*true").matcher(json).find(); }
  static String unq(String s) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (ch != '\\' || i + 1 >= s.length()) { b.append(ch); continue; }
      char n = s.charAt(++i);
      switch (n) {
        case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
        case 'u': if (i + 4 < s.length()) { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; } break;
        default: b.append(n);
      }
    }
    return b.toString();
  }
  /** A JSON string. */
  public static String q(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      switch (ch) {
        case '"': b.append("\\\""); break; case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break; case '\r': b.append("\\r"); break; case '\t': b.append("\\t"); break;
        default: if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch)); else b.append(ch);
      }
    }
    return b.append('"').toString();
  }
  static String enc(String s) { return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

  /** Ordered fields, for callers. */
  public static Map<String, String> fields() { return new LinkedHashMap<>(); }
}
