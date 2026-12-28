package ccue.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * Fair dice and draws between two clients (Mark, 3 Nov 2026: stage 2 of the secure dice plan).
 *
 * Each player's client makes a secret chain s, h(s), h(h(s)) ... and publishes its end (the commitment) at the start of
 * a session. For an action that rolls or draws, the acting client sends the action, fixed in full, with a fresh random
 * value of its own; the other client answers with the next unused link of its chain (going back down the chain, so each
 * link hashes to the one before it, and the first to the commitment). The seed is hash(value, link, action): the
 * responder could not choose its link (committed in advance), the requester could not foresee it, and the action was
 * fixed before anyone knew the result. Every client checks the link against the commitment and recomputes the seed.
 */
public final class Fair {
  private Fair() {}
  /** Links per chain: enough for any session (a link is used for each action that rolls or draws). */
  public static final int CHAIN = 20000;

  public static byte[] sha(byte[] b) {
    try { return MessageDigest.getInstance("SHA-256").digest(b); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
  private static final char[] HEX = "0123456789abcdef".toCharArray();
  public static String hex(byte[] b) { char[] c = new char[b.length * 2]; for (int i = 0; i < b.length; i++) { c[2 * i] = HEX[(b[i] >> 4) & 15]; c[2 * i + 1] = HEX[b[i] & 15]; } return new String(c); }
  static byte[] unhex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
  static String h(String hex) { return hex(sha(unhex(hex))); }

  /** A new chain secret (hex). */
  public static String secret() { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); return hex(b); }
  /** A fresh random value for a request (hex). */
  public static String nonce() { return secret(); }
  /** Link k of the chain (k = 0: the commitment; link k hashes to link k-1). */
  public static String link(String secret, int k) {
    if (k < 0 || k > CHAIN) throw new IllegalArgumentException("chain exhausted");
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] x = unhex(secret); for (int i = 0; i < CHAIN - k; i++) x = md.digest(x); return hex(x);
    } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
  /** The seed of an action made from the requester's value and the responder's link. */
  public static String seed(String value, String link, String core) {
    return hex(sha((value + ":" + link + ":" + core).getBytes(StandardCharsets.UTF_8)));
  }
  // ---------------------------------------------------------------- the UE dice service (email and offline play)

  /** Signed message format of the commandsandcolors dice service: "ccdice1|<module>|<gameId>|<n>|<actionHash>|<seed>". */
  public static final String SERVICE_VERSION = "ccdice1";
  /** This module's label on the service ("CCNue", "CCAue", ...). Set once by the module at start-up; the service refuses labels not in its MODULES list. */
  public static String SERVICE_MODULE = "unset";
  /** The live service's public key (raw Ed25519, base64), from its handover (3 Nov 2026). */
  public static final String LIVE_KEY = "NoqoCJ6XguiZ/hQO1+SorgFJCoXHAH+rtwPMqTXtOv8=";
  /** Public keys of the dice service (raw Ed25519, hex). The live key is built in; -Dccue.diceKey adds a test key (hex or base64). */
  public static final java.util.List<String> SERVICE_KEYS = new java.util.ArrayList<>();
  static {
    SERVICE_KEYS.add(keyHex(LIVE_KEY));
    String k = System.getProperty("ccue.diceKey"); if (k != null && !k.isEmpty()) SERVICE_KEYS.add(keyHex(k.trim()));
  }
  /** Add a test key of the service (hex or base64), e.g. from the module's own -D<module>.diceKey setting. */
  public static void addKey(String k) { if (k != null && !k.trim().isEmpty() && !SERVICE_KEYS.contains(keyHex(k.trim()))) SERVICE_KEYS.add(keyHex(k.trim())); }
  static String keyHex(String k) { return k.matches("[0-9a-fA-F]{64}") ? k.toLowerCase() : hex(java.util.Base64.getDecoder().decode(k)); }
  /** The message the service signs for action n of a game. */
  public static String serviceMessage(String gid, int n, String hash, String seed) { return SERVICE_VERSION + "|" + SERVICE_MODULE + "|" + gid + "|" + n + "|" + hash.toLowerCase() + "|" + seed; }
  public static boolean serviceAvailable() { return !SERVICE_KEYS.isEmpty(); }
  /** SHA-256 of an action's core (what a service seed is bound to). */
  public static String actionHash(String core) { return hex(sha(core.getBytes(StandardCharsets.UTF_8))); }
  /** Whether the service signed this message with one of its keys. */
  public static boolean serviceSigned(String message, String sig) {
    if (sig == null) return false;
    String what = sig + "|" + message;
    if (CHECKED.contains(what)) return true;
    if (!checkSigned(message, sig)) return false;
    if (CHECKED.size() >= 20000) CHECKED.clear();
    CHECKED.add(what); return true;
  }
  /** Signatures that have checked out, with their messages: a game is replayed often (Back, a refused action, a worker's
   *  copy), and checking every roll and deal again was most of a replay's time. Only what checked out is kept. */
  private static final java.util.Set<String> CHECKED = java.util.concurrent.ConcurrentHashMap.newKeySet();
  private static boolean checkSigned(String message, String sig) {
    for (String k : SERVICE_KEYS) {
      try {
        java.security.PublicKey pk = java.security.KeyFactory.getInstance("Ed25519").generatePublic(new java.security.spec.X509EncodedKeySpec(unhex("302a300506032b6570032100" + k)));
        java.security.Signature s = java.security.Signature.getInstance("Ed25519");
        s.initVerify(pk); s.update(message.getBytes(StandardCharsets.UTF_8));
        if (s.verify(java.util.Base64.getDecoder().decode(sig))) return true;
      } catch (Exception | LinkageError e) { /* next key */ }
    }
    return false;
  }

  /** How many hashes take the link back to head (1 or more), or -1 if it is not a later link of that chain. */
  public static int stepsTo(String link, String head, int max) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] x = unhex(link), want = unhex(head);
      for (int i = 1; i <= max; i++) { x = md.digest(x); if (java.util.Arrays.equals(x, want)) return i; }
      return -1;
    } catch (NoSuchAlgorithmException | RuntimeException e) { return -1; }
  }
}
