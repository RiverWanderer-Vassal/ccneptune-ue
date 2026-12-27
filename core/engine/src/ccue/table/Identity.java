package ccue.table;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.Base64;
import java.util.function.BiConsumer;
import java.util.function.Function;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * A player's identity at the table (spec "Underneath: Identity"). Each module makes a key pair once, from fresh random
 * key material and nothing VASSAL saves, and keeps it in the player's own preferences. Only the public half is ever
 * sent; its fingerprint is the public {@link #tag()} that the seat record keys on. A player proves a tag by signing the
 * host's one-time challenge ({@link #sign}), so a tag copied from the room cannot be used by anyone else, and a second
 * live copy of a tag is refused. Never VASSAL's getUserId(), which is the player's password.
 *
 * <p>{@link #export} and {@link #importFrom} move the identity to another computer under a passphrase (PBKDF2 and
 * AES-GCM), for the secure-hands work ("Move my player identity"), so nothing has to change in the record when it comes.
 */
public final class Identity {
  /** The preference that holds the key pair (PKCS#8 private and X.509 public, Base64, joined by '.'). */
  public static final String PREF = "ccue.table.identity";
  private static final String TAG_DOMAIN = "ccue-table-tag:";
  private final PrivateKey priv; private final PublicKey pub; private final String tag, pubText;
  /** For an account identity ({@link #fromSeed}): the root its {@link #secret}s come from, so they never depend on how a
   *  Java version encodes the key. Null for a computer's own identity (its secrets come from the key's encoding). */
  private final byte[] root;

  private Identity(KeyPair kp) { this(kp, null); }
  private Identity(KeyPair kp, byte[] root) {
    priv = kp.getPrivate(); pub = kp.getPublic(); this.root = root;
    pubText = Base64.getEncoder().encodeToString(pub.getEncoded());
    tag = tagOf(pubText);
  }

  /**
   * The player's account identity, made from the seed their Discord account holds on the service (service 0.6.7,
   * {@code /players/identity}; Mark, 8 Dec 2026): the same key pair, tag and secrets on every computer the player signs
   * in on, so seats, Discord notes and hidden hands follow the player. The seed never leaves the computer except from
   * the service over HTTPS; nothing here comes from VASSAL's password or the Discord password.
   */
  public static Identity fromSeed(byte[] seed) {
    if (seed == null || seed.length < 16) throw new IllegalArgumentException("seed too short");
    try {
      byte[] rootKey = hmac(seed, "ccue-account-root-1");
      java.security.AlgorithmParameters ap = java.security.AlgorithmParameters.getInstance("EC");
      ap.init(new ECGenParameterSpec("secp256r1"));
      ECParameterSpec spec = ap.getParameterSpec(ECParameterSpec.class);
      java.math.BigInteger n = spec.getOrder();
      // the private scalar: 1 .. n-1, from 64 bytes of HMAC output (bias below 2^-256)
      byte[] wide = new byte[64];
      System.arraycopy(hmac(seed, "ccue-account-key-1a"), 0, wide, 0, 32);
      System.arraycopy(hmac(seed, "ccue-account-key-1b"), 0, wide, 32, 32);
      java.math.BigInteger d = new java.math.BigInteger(1, wide).mod(n.subtract(java.math.BigInteger.ONE)).add(java.math.BigInteger.ONE);
      ECPoint q = P256.mul(d, spec);
      KeyFactory f = KeyFactory.getInstance("EC");
      PrivateKey k = f.generatePrivate(new ECPrivateKeySpec(d, spec));
      PublicKey p = f.generatePublic(new ECPublicKeySpec(q, spec));
      return new Identity(new KeyPair(p, k), rootKey);
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** Whether this is an account identity (made from a seed) rather than this computer's own. */
  public boolean isAccount() { return root != null; }

  private static byte[] hmac(byte[] key, String text) throws GeneralSecurityException {
    javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
    m.init(new SecretKeySpec(key, "HmacSHA256"));
    return m.doFinal(text.getBytes(StandardCharsets.UTF_8));
  }

  /** Scalar multiplication on a short Weierstrass curve over a prime field (affine; used once per seed). */
  static final class P256 {
    private P256() { }
    static ECPoint mul(java.math.BigInteger k, ECParameterSpec spec) {
      java.math.BigInteger p = ((ECFieldFp) spec.getCurve().getField()).getP(), a = spec.getCurve().getA();
      ECPoint r = ECPoint.POINT_INFINITY, x = spec.getGenerator();
      for (int i = k.bitLength() - 1; i >= 0; i--) {
        r = add(r, r, p, a);
        if (k.testBit(i)) r = add(r, x, p, a);
      }
      return r;
    }
    static ECPoint add(ECPoint u, ECPoint v, java.math.BigInteger p, java.math.BigInteger a) {
      if (u.equals(ECPoint.POINT_INFINITY)) return v;
      if (v.equals(ECPoint.POINT_INFINITY)) return u;
      java.math.BigInteger x1 = u.getAffineX(), y1 = u.getAffineY(), x2 = v.getAffineX(), y2 = v.getAffineY(), l;
      if (x1.equals(x2)) {
        if (!y1.equals(y2) || y1.signum() == 0) return ECPoint.POINT_INFINITY;
        l = x1.pow(2).multiply(java.math.BigInteger.valueOf(3)).add(a).multiply(y1.shiftLeft(1).modInverse(p)).mod(p);
      } else l = y2.subtract(y1).multiply(x2.subtract(x1).modInverse(p)).mod(p);
      java.math.BigInteger x3 = l.pow(2).subtract(x1).subtract(x2).mod(p);
      return new ECPoint(x3, l.multiply(x1.subtract(x3)).subtract(y1).mod(p));
    }
  }

  /** The player's identity from his preferences, made (and stored) the first time. */
  public static Identity load(Function<String, String> get, BiConsumer<String, String> put) {
    String s = get.apply(PREF);
    if (s != null && !s.isEmpty()) try { return new Identity(parse(s)); } catch (GeneralSecurityException | RuntimeException e) { /* unreadable: a new one */ }
    Identity id = fresh();
    put.accept(PREF, id.stored());
    return id;
  }
  /** A new identity from fresh random key material (tests, and the first run). */
  public static Identity fresh() {
    try {
      KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
      g.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
      return new Identity(g.generateKeyPair());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  String stored() { Base64.Encoder b = Base64.getEncoder(); return b.encodeToString(priv.getEncoded()) + "." + b.encodeToString(pub.getEncoded()); }
  static KeyPair parse(String s) throws GeneralSecurityException {
    String[] p = s.split("\\.");
    KeyFactory f = KeyFactory.getInstance("EC");
    PrivateKey k = f.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(p[0])));
    PublicKey q = f.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(p[1])));
    return new KeyPair(q, k);
  }

  /** The public tag: 24 hex digits of the public key's SHA-256 fingerprint. */
  public String tag() { return tag; }
  /** The public key as sent with a hello (Base64). */
  public String publicKey() { return pubText; }

  public static String tagOf(String publicKey) {
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest((TAG_DOMAIN + publicKey).getBytes(StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 12; i++) b.append(String.format("%02x", h[i] & 0xff));
      return b.toString();
    } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }

  /** A secret for one purpose, derived from the private key (HMAC-SHA256 over its encoding, keyed by the purpose), so it
   *  moves with {@link #export} and never leaves this computer. Hidden hands use {@code secret("cchand1")} as the root of
   *  the seat keys (ccue.engine.Hands.seatKey; docs/fair-play.md rule 13). */
  public byte[] secret(String purpose) {
    try {
      if (root != null) return hmac(root, "ccue-identity-secret:" + purpose);
      javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
      m.init(new SecretKeySpec(("ccue-identity-secret:" + purpose).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return m.doFinal(priv.getEncoded());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** The answer to a host's challenge: a signature over "ccue-table-proof:" + challenge + ":" + tag. */
  public String sign(String challenge) {
    try {
      Signature s = Signature.getInstance("SHA256withECDSA"); s.initSign(priv);
      s.update(proofText(challenge, tag)); return Base64.getEncoder().encodeToString(s.sign());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** Whether {@code signature} proves {@code tag} for this challenge: the key's fingerprint is the tag and it signed. */
  public static boolean verify(String tag, String publicKey, String challenge, String signature) {
    if (tag == null || publicKey == null || signature == null || !tag.equals(tagOf(publicKey))) return false;
    try {
      PublicKey q = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
      Signature s = Signature.getInstance("SHA256withECDSA"); s.initVerify(q);
      s.update(proofText(challenge, tag)); return s.verify(Base64.getDecoder().decode(signature));
    } catch (GeneralSecurityException | IllegalArgumentException e) { return false; }
  }
  static byte[] proofText(String challenge, String tag) { return ("ccue-table-proof:" + challenge + ":" + tag).getBytes(StandardCharsets.UTF_8); }

  // ---------------------------------------------------------------- moving it to another computer

  private static final int ITER = 210_000;
  /** The identity as text to carry to another computer, readable only with the passphrase. Not for an account
   *  identity (it comes from the service on every computer signed in as the player). */
  public String export(char[] passphrase) {
    if (root != null) throw new IllegalStateException("an account identity is not exported");
    try {
      SecureRandom r = new SecureRandom(); byte[] salt = new byte[16], iv = new byte[12]; r.nextBytes(salt); r.nextBytes(iv);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), new GCMParameterSpec(128, iv));
      byte[] ct = c.doFinal(stored().getBytes(StandardCharsets.UTF_8));
      return "UEID1:" + Base64.getEncoder().encodeToString(ByteBuffer.allocate(28 + ct.length).put(salt).put(iv).put(ct).array());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** An exported identity, or null if the passphrase is wrong or the text is not one. Store it with {@link #save}. */
  public static Identity importFrom(String text, char[] passphrase) {
    try {
      if (text == null || !text.startsWith("UEID1:")) return null;
      byte[] all = Base64.getDecoder().decode(text.substring(6).trim());
      byte[] salt = java.util.Arrays.copyOfRange(all, 0, 16), iv = java.util.Arrays.copyOfRange(all, 16, 28), ct = java.util.Arrays.copyOfRange(all, 28, all.length);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(passphrase, salt), new GCMParameterSpec(128, iv));
      return new Identity(parse(new String(c.doFinal(ct), StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException | RuntimeException e) { return null; }
  }
  public void save(BiConsumer<String, String> put) {
    if (root != null) throw new IllegalStateException("an account identity is kept as its seed, never as a key");
    put.accept(PREF, stored());
  }
  private static SecretKeySpec key(char[] pass, byte[] salt) throws GeneralSecurityException {
    byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pass, salt, ITER, 256)).getEncoded();
    return new SecretKeySpec(k, "AES");
  }
}
