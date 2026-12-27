package ccue.vassal;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Locked content for a staged alpha (Mark, 19 Dec 2026, thread "Build the encrypted CCN alpha": "Only the limited
 * scenarios are there and they are encrypted", "secured by cloudflare as far as possible"). A module's content files
 * (scenarios, their notes) travel in the .vmod encrypted, a key per wave; the Fair Play service gives a wave's key only
 * to a player it has been released to, checked by their Discord sign-in (everyone signed in, a group joined with an
 * invite code, or one Discord account). Keys never travel in the module.
 *
 * <p>File format ({@code <name>.enc} beside where {@code <name>} would be): {@value #MAGIC} {@code \n} wave {@code \n},
 * then a 12-byte nonce and AES-256-GCM of the file (its tag last), the file's name as associated data so one file can't
 * be passed off as another.
 *
 * <p>Keys are kept in a hidden preference ({@value #PREF}), so play works offline once a wave is open; each successful
 * answer from the service replaces them (a wave taken back is gone at the next online start). How far this secures:
 * without the key a file is only bytes; a player who has a key can still pass on what it opens, and someone who takes
 * the module apart and captures a key can decrypt that wave. Never the Vassal password.
 *
 * <p>Service: {@code POST /alpha/keys {secret, module}} and {@code POST /alpha/join {secret, module, code}} ->
 * {@code {keys: {wave: hex}, name}}; 401 not signed in, 403 banned or not released to this player, 404 wrong code.
 */
public final class AlphaContent {
  public static final String MAGIC = "CCUEA1";
  public static final String PREF = "ccue.alpha.keys";
  private static final int NONCE = 12, TAG_BITS = 128;

  private final Function<String, String> get; private final BiConsumer<String, String> put;
  private final Map<String, byte[]> keys = new LinkedHashMap<>();
  /** Told (on any thread) when the keys held change. */
  public final List<Runnable> onChange = new CopyOnWriteArrayList<>();

  public AlphaContent(Function<String, String> get, BiConsumer<String, String> put) {
    this.get = get; this.put = put;
    String s = get.apply(PREF);
    if (s != null) for (String p : s.split(";")) {
      int i = p.indexOf('='); if (i <= 0) continue;
      try { byte[] k = unhex(p.substring(i + 1)); if (k.length == 32) keys.put(p.substring(0, i), k); } catch (RuntimeException ignored) { }
    }
  }

  private static volatile AlphaContent instance;
  /** The module's one instance, on Vassal's preferences (a hidden option: no tab, no editor). */
  public static AlphaContent get() {
    AlphaContent a = instance;
    if (a != null) return a;
    synchronized (AlphaContent.class) {
      if (instance == null) {
        VASSAL.preferences.Prefs prefs = VASSAL.build.GameModule.getGameModule().getPrefs();
        if (prefs.getOption(PREF) == null) prefs.addOption(null, new VASSAL.configure.StringConfigurer(PREF, null, ""));
        instance = new AlphaContent(k -> { Object v = prefs.getValue(k); return v == null || v.toString().isEmpty() ? null : v.toString(); },
          (k, v) -> { prefs.setValue(k, v); try { prefs.save(); } catch (Exception e) { /* written again on exit */ } });
      }
      return instance;
    }
  }

  /** The key for a wave, or null. */
  public synchronized byte[] key(String wave) { byte[] k = keys.get(wave); return k == null ? null : k.clone(); }
  /** The waves this computer can open. */
  public synchronized List<String> waves() { return new ArrayList<>(keys.keySet()); }
  /** Replaces the keys held with these (wave -> 64 hex digits); true when anything changed. */
  public boolean replace(Map<String, String> fresh) {
    boolean changed;
    synchronized (this) {
      Map<String, byte[]> n = new LinkedHashMap<>();
      for (Map.Entry<String, String> e : fresh.entrySet()) {
        if (!e.getKey().matches("[A-Za-z0-9_-]{1,32}")) continue;
        try { byte[] k = unhex(e.getValue()); if (k.length == 32) n.put(e.getKey(), k); } catch (RuntimeException ignored) { }
      }
      changed = !same(n, keys);
      keys.clear(); keys.putAll(n);
      StringBuilder b = new StringBuilder();
      for (Map.Entry<String, byte[]> e : keys.entrySet()) b.append(b.length() == 0 ? "" : ";").append(e.getKey()).append('=').append(hex(e.getValue()));
      put.accept(PREF, b.toString());
    }
    if (changed) for (Runnable r : onChange) try { r.run(); } catch (RuntimeException e) { /* a listener's problem */ }
    return changed;
  }
  private static boolean same(Map<String, byte[]> a, Map<String, byte[]> b) {
    if (!a.keySet().equals(b.keySet())) return false;
    for (String k : a.keySet()) if (!java.util.Arrays.equals(a.get(k), b.get(k))) return false;
    return true;
  }

  // ---- files ----

  /** Encrypts a file for a wave. name: the file's path in the module (bound to the result). */
  public static byte[] encrypt(byte[] key, String wave, String name, byte[] plain) {
    try {
      byte[] nonce = new byte[NONCE]; new SecureRandom().nextBytes(nonce);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
      c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
      byte[] ct = c.doFinal(plain);
      byte[] head = (MAGIC + "\n" + wave + "\n").getBytes(StandardCharsets.US_ASCII);
      byte[] out = new byte[head.length + NONCE + ct.length];
      System.arraycopy(head, 0, out, 0, head.length); System.arraycopy(nonce, 0, out, head.length, NONCE);
      System.arraycopy(ct, 0, out, head.length + NONCE, ct.length);
      return out;
    } catch (Exception e) { throw new IllegalStateException("encrypt " + name, e); }
  }
  /** The wave an encrypted file belongs to, or null when it is not one. */
  public static String wave(byte[] data) {
    int a = MAGIC.length();
    if (data.length < a + 2 || !new String(data, 0, a, StandardCharsets.US_ASCII).equals(MAGIC) || data[a] != '\n') return null;
    for (int i = a + 1; i < Math.min(data.length, a + 40); i++) if (data[i] == '\n') return new String(data, a + 1, i - a - 1, StandardCharsets.US_ASCII);
    return null;
  }
  /** The file, or null when this computer has no key for its wave (or it was altered). */
  public static byte[] decrypt(String name, byte[] data, Function<String, byte[]> keyOf) {
    String w = wave(data);
    if (w == null) return null;
    byte[] key = keyOf.apply(w);
    if (key == null) return null;
    int at = MAGIC.length() + 1 + w.length() + 1;
    if (data.length < at + NONCE + TAG_BITS / 8) return null;
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, data, at, NONCE));
      c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
      return c.doFinal(data, at + NONCE, data.length - at - NONCE);
    } catch (Exception e) { return null; }
  }

  /**
   * A content loader that also opens locked files: the base loader's file when it has one, else {@code <name>.enc}
   * opened with this computer's keys (null when it has none for that wave).
   */
  public Function<String, InputStream> wrap(Function<String, InputStream> base) {
    return name -> {
      InputStream in = base.apply(name);
      if (in != null) return in;
      InputStream enc = base.apply(name + ".enc");
      if (enc == null) return null;
      try (InputStream e = enc) {
        byte[] p = decrypt(name, e.readAllBytes(), this::key);
        return p == null ? null : new ByteArrayInputStream(p);
      } catch (Exception x) { return null; }
    };
  }

  // ---- the service ----

  /** The service's answer: the keys this player may hold (wave -> hex) and their account name. */
  public static final class Answer {
    public final Map<String, String> keys; public final String name;
    Answer(Map<String, String> keys, String name) { this.keys = Collections.unmodifiableMap(keys); this.name = name; }
  }
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  /** The keys released to this player (secret: {@link AccountIdentity#serviceSecret} of the identity in use). */
  public static Answer fetch(String serviceUrl, String module, String secret) throws Exception {
    return call(serviceUrl, "/alpha/keys", "{\"module\":" + q(module) + ",\"secret\":" + q(secret) + "}");
  }
  /** Joins a group by its invite code, then the keys as {@link #fetch}. */
  public static Answer join(String serviceUrl, String module, String secret, String code) throws Exception {
    return call(serviceUrl, "/alpha/join", "{\"module\":" + q(module) + ",\"secret\":" + q(secret) + ",\"code\":" + q(code.trim()) + "}");
  }
  /** Fetches and keeps the keys; offline or refused, the keys held stay (a 403 "not released" clears them). */
  public Answer refresh(String serviceUrl, String module, String secret) throws Exception {
    try { Answer a = fetch(serviceUrl, module, secret); replace(a.keys); return a; }
    catch (DiceService.Refused r) { if (r.status == 403 && !r.banned()) replace(Collections.emptyMap()); throw r; }
  }

  private static Answer call(String serviceUrl, String path, String body) throws Exception {
    HttpResponse<String> res = HTTP.send(HttpRequest.newBuilder(URI.create(serviceUrl.replaceAll("/+$", "") + path))
        .timeout(Duration.ofSeconds(10)).header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    String b = res.body() == null ? "" : res.body();
    if (res.statusCode() != 200) throw new DiceService.Refused(res.statusCode(), str(b, "error", "HTTP " + res.statusCode()));
    Map<String, String> keys = new LinkedHashMap<>();
    Matcher o = Pattern.compile("\"keys\"\\s*:\\s*\\{([^}]*)\\}").matcher(b);
    if (o.find()) { Matcher m = Pattern.compile("\"([A-Za-z0-9_-]{1,32})\"\\s*:\\s*\"([0-9a-f]{64})\"").matcher(o.group(1)); while (m.find()) keys.put(m.group(1), m.group(2)); }
    return new Answer(keys, str(b, "name", null));
  }
  private static String str(String json, String field, String dflt) {
    Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
    return m.find() ? m.group(1).replace("\\\"", "\"").replace("\\\\", "\\") : dflt;
  }
  private static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

  static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
  static byte[] unhex(String h) {
    if (h == null || h.length() % 2 != 0) throw new IllegalArgumentException("hex");
    byte[] b = new byte[h.length() / 2];
    for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16);
    return b;
  }

  /**
   * Packaging: {@code keygen} prints a new wave key (64 hex digits); {@code encrypt <key hex> <wave> <name in module>
   * <in> <out>} writes the locked file.
   */
  public static void main(String[] a) throws Exception {
    if (a.length == 1 && a[0].equals("keygen")) { byte[] k = new byte[32]; new SecureRandom().nextBytes(k); System.out.println(hex(k)); return; }
    if (a.length == 6 && a[0].equals("encrypt")) {
      Files.write(Paths.get(a[5]), encrypt(unhex(a[1]), a[2], a[3], Files.readAllBytes(Paths.get(a[4])))); return;
    }
    System.err.println("usage: AlphaContent keygen | encrypt <key hex> <wave> <name in module> <in> <out>"); System.exit(2);
  }
}
