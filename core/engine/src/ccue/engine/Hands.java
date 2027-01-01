package ccue.engine;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.spec.NamedParameterSpec;
import java.security.spec.XECPrivateKeySpec;
import java.security.spec.XECPublicKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Hidden hands (docs/fair-play.md, "Hidden hands"; design "Secure hidden hands for the UE modules", agreed by Mark on
 * 22 Nov 2026). The fair play service is the dealer: it keeps the deck, picks each card and sends it locked to the one
 * seat that owns it, with a salted fingerprint that every computer records. Playing a card reveals it (card and salt),
 * and every computer checks it against the fingerprint, so nobody can play a card they were not dealt.
 *
 * <p>This class is the module's side of format "cchand1", pure and network-free: seat keys, unlocking, fingerprints and
 * the checks of the service's signatures. {@code ccue.vassal.HandService} talks to the service. The engine of each game
 * holds an unknown card as a {@link Slot} and never needs the card itself until it is played.
 *
 * <p>A seat's key is derived per game from the player's root secret ({@link #seatKey}), which comes from the table
 * identity (ccue.table.Identity), never from VASSAL's getUserId() (the password, written into every save). The key moves
 * to another computer with the identity's export.
 */
public final class Hands {
  private Hands() {}
  public static final String VERSION = "cchand1";

  /** A card in a hand as every computer records it: its number in the game, its fingerprint, and its locked copy
   *  (null when the service dealt it before the seat was claimed: fetched later with the seat's cards). */
  public static final class Slot {
    public final int k; public final String fp, locked;
    public Slot(int k, String fp, String locked) { this.k = k; this.fp = fp; this.locked = locked; }
    public Slot withLocked(String l) { return new Slot(k, fp, l); }
    @Override public String toString() { return k + ":" + fp; }
  }
  /** A card as its owner (or, once played, everyone) knows it. */
  public static final class Card {
    public final int k; public final String card, salt;
    public Card(int k, String card, String salt) { this.k = k; this.card = card; this.salt = salt; }
  }

  /** A seat's key in one game: the X25519 scalar (never leaves this computer), its public key and the seat's token. */
  public static final class SeatKey {
    final byte[] scalar; public final String pub, token, tokenHash;
    SeatKey(byte[] scalar, String pub, String token) { this.scalar = scalar; this.pub = pub; this.token = token; this.tokenHash = Fair.hex(Fair.sha(token.getBytes(StandardCharsets.UTF_8))); }
  }

  /** The seat's key for a game, from the player's root secret (16 bytes or more; the identity gives 32). The same root always gives the same key. */
  public static SeatKey seatKey(byte[] root, String module, String gameId) {
    if (root == null || root.length < 16) throw new IllegalArgumentException("root secret too short");
    byte[] scalar = hkdf(root, new byte[0], utf8(VERSION + "-seat|" + module + "|" + gameId), 32);
    String token = Fair.hex(hkdf(root, new byte[0], utf8(VERSION + "-token|" + module + "|" + gameId), 32));
    return new SeatKey(scalar, Base64.getEncoder().encodeToString(x25519(scalar, BASE)), token);
  }

  /** The lock context of card k for a seat: "<module>|<gameId>|<k>|<seat>". */
  public static String context(String module, String gameId, int k, String seat) { return module + "|" + gameId + "|" + k + "|" + seat; }
  /** The fingerprint of a card: SHA-256 hex of "cchand1|<context>|<card>|<salt>". */
  public static String fingerprint(String context, String card, String salt) { return Fair.hex(Fair.sha(utf8(VERSION + "|" + context + "|" + card + "|" + salt))); }
  /** Whether a revealed card is the one dealt in that slot. */
  public static boolean matches(Slot slot, String context, Card c) { return slot != null && c != null && slot.k == c.k && slot.fp.equals(fingerprint(context, c.card, c.salt)); }

  /** Opens a locked card with the seat's key, or throws if the key, the context or the copy is wrong. The fingerprint is checked too. */
  public static Card unlock(SeatKey key, Slot slot, String context) throws java.security.GeneralSecurityException {
    if (slot.locked == null) throw new java.security.GeneralSecurityException("card " + slot.k + " has not been sent to this seat yet");
    byte[] all = Base64.getDecoder().decode(slot.locked);
    if (all.length < 44 + 16) throw new java.security.GeneralSecurityException("locked card too short");
    byte[] eph = Arrays.copyOfRange(all, 0, 32), iv = Arrays.copyOfRange(all, 32, 44), ct = Arrays.copyOfRange(all, 44, all.length);
    byte[] seatPub = Base64.getDecoder().decode(key.pub), salt = new byte[64];
    System.arraycopy(eph, 0, salt, 0, 32); System.arraycopy(seatPub, 0, salt, 32, 32);
    byte[] aes = hkdf(x25519(key.scalar, eph), salt, utf8(VERSION + "|" + context), 32);
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aes, "AES"), new GCMParameterSpec(128, iv));
    c.updateAAD(utf8(context));
    String pt = new String(c.doFinal(ct), StandardCharsets.UTF_8);
    int bar = pt.indexOf('|');
    if (bar < 1) throw new java.security.GeneralSecurityException("locked card unreadable");
    Card card = new Card(slot.k, pt.substring(0, bar), pt.substring(bar + 1));
    if (!matches(slot, context, card)) throw new java.security.GeneralSecurityException("card " + slot.k + " does not match its fingerprint");
    return card;
  }

  // ---------------------------------------------------------------- the service's signatures (its existing Ed25519 key)

  /** The message the service signs for deal d: "cchand1|<module>|<gameId>|<d>|<actionHash>|<seat>|<k>:<fp>,...". */
  public static String dealMessage(String module, String gameId, int d, String actionHash, String seat, List<Slot> slots) {
    StringBuilder b = new StringBuilder(VERSION).append('|').append(module).append('|').append(gameId).append('|').append(d).append('|').append(actionHash.toLowerCase()).append('|').append(seat).append('|');
    for (int i = 0; i < slots.size(); i++) { if (i > 0) b.append(','); b.append(slots.get(i)); }
    return b.toString();
  }
  /** The message the service signs for a seat's claim (or new key): "cchand1c|<module>|<gameId>|<seat>|<pub>". */
  public static String claimMessage(String module, String gameId, String seat, String pub) { return VERSION + "c|" + module + "|" + gameId + "|" + seat + "|" + pub; }
  /** Whether the service dealt these slots to this seat for this action (every computer checks, replays included). */
  public static boolean dealSigned(String module, String gameId, int d, String actionHash, String seat, List<Slot> slots, String sig) {
    return Fair.serviceSigned(dealMessage(module, gameId, d, actionHash, seat, slots), sig);
  }
  public static boolean claimSigned(String module, String gameId, String seat, String pub, String sig) {
    return Fair.serviceSigned(claimMessage(module, gameId, seat, pub), sig);
  }

  // ---------------------------------------------------------------- card rules fixed at registration (service 0.6.73)

  /** A scenario's card rules, fixed when the game is registered and never named again (docs/fair-play.md rule 13; core v0.222.0): cards a
   *  seat starts with face up, cards out of the deck, and cards a seat may not hold in its opening hand. fp is
   *  {@link #sha256} of the scenario's card-rule text, which both players have: each computer works the lists out again
   *  from its own scenario and refuses the game when they differ. Lists of {seat, card} pairs keep their order. */
  public static final class Rules {
    public final String fp; public final List<String[]> faceUp, notOpening; public final List<String> out;
    /** Rule steps (service 0.6.74): cards a seat takes face up when its rule says (a choice, {@link #choiceMessage}), and how
     *  many later new hands leave out the seat's notOpening cards (0-4, {@link #FRESH}). Empty and 0 in older games. */
    public final List<String[]> choice; public final int newHands;
    public Rules(String fp, List<String[]> faceUp, List<String> out, List<String[]> notOpening) { this(fp, faceUp, out, notOpening, Collections.<String[]>emptyList(), 0); }
    public Rules(String fp, List<String[]> faceUp, List<String> out, List<String[]> notOpening, List<String[]> choice, int newHands) {
      this.fp = fp; this.faceUp = new ArrayList<>(faceUp); this.out = new ArrayList<>(out); this.notOpening = new ArrayList<>(notOpening);
      this.choice = new ArrayList<>(choice); this.newHands = newHands;
    }
    public boolean isEmpty() { return faceUp.isEmpty() && out.isEmpty() && notOpening.isEmpty() && choice.isEmpty() && newHands == 0; }
    /** The same rules (fingerprint and every list, in order). */
    public boolean same(Rules o) { return o != null && fp.equals(o.fp) && pairs(faceUp).equals(pairs(o.faceUp)) && out.equals(o.out) && pairs(notOpening).equals(pairs(o.notOpening)) && pairs(choice).equals(pairs(o.choice)) && newHands == o.newHands; }
    private static List<String> pairs(List<String[]> l) { List<String> r = new ArrayList<>(); for (String[] p : l) r.add(p[0] + ":" + p[1]); return r; }
  }
  /** A card dealt face up by the rules: card k (deal 0) to a seat. */
  public static final class FaceUp {
    public final int k; public final String seat, card, salt, fp;
    public FaceUp(int k, String seat, String card, String salt, String fp) { this.k = k; this.seat = seat; this.card = card; this.salt = salt; this.fp = fp; }
    public Card card() { return new Card(k, card, salt); }
  }
  /** The message the service signs for a game's card rules:
   *  "cchandr|module|gameId|fp|k:seat:card:salt:fp,...|out,...|seat:card,...". */
  public static String rulesMessage(String module, String gameId, Rules r, List<FaceUp> up) {
    StringBuilder b = new StringBuilder("cchandr|").append(module).append('|').append(gameId).append('|').append(r.fp).append('|');
    for (int i = 0; i < up.size(); i++) { FaceUp c = up.get(i); if (i > 0) b.append(','); b.append(c.k).append(':').append(c.seat).append(':').append(c.card).append(':').append(c.salt).append(':').append(c.fp); }
    b.append('|').append(String.join(",", r.out)).append('|');
    for (int i = 0; i < r.notOpening.size(); i++) { if (i > 0) b.append(','); b.append(r.notOpening.get(i)[0]).append(':').append(r.notOpening.get(i)[1]); }
    if (!r.choice.isEmpty() || r.newHands > 0) {   // rule steps (service 0.6.74): "|choice:seat:card,...|newHands:n", only when there are any
      b.append("|choice:");
      for (int i = 0; i < r.choice.size(); i++) { if (i > 0) b.append(','); b.append(r.choice.get(i)[0]).append(':').append(r.choice.get(i)[1]); }
      b.append("|newHands:").append(r.newHands);
    }
    return b.toString();
  }
  /** Whether the service dealt exactly these rules' face-up cards, numbered 1, 2 ... in order, each matching its
   *  fingerprint for its seat, and signed the rules with them. Every computer checks, replays included. */
  public static boolean rulesSigned(String module, String gameId, Rules r, List<FaceUp> up, String sig) {
    if (r == null || up == null || sig == null || up.size() != r.faceUp.size()) return false;
    for (int i = 0; i < up.size(); i++) {
      FaceUp c = up.get(i);
      if (c.k != i + 1 || !c.seat.equals(r.faceUp.get(i)[0]) || !c.card.equals(r.faceUp.get(i)[1])) return false;
      if (!c.fp.equals(fingerprint(context(module, gameId, c.k, c.seat), c.card, c.salt))) return false;
    }
    return Fair.serviceSigned(rulesMessage(module, gameId, r, up), sig);
  }

  // ---------------------------------------------------------------- deals with proof of who asks and where in the game (service 0.6.65)

  /** The version tag of a deal signed with its place in the game. */
  public static final String VERSION2 = "cchand2";
  /** The place of the opening deals: nothing has been played yet. */
  public static final String OPENING = "0".repeat(64);
  /**
   * The place in the game after one more action: the sum (mod 2^256) of the hashes of the actions so far, as 64 hex digits.
   * A sum, so two computers that apply two players' simultaneous actions in a different order still agree. action: the
   * action's core text and its seed (not what the service did for hidden hands, nor settings and notes, which players may
   * record at any moment).
   */
  public static String nextPlace(String place, String action) {
    BigInteger n = new BigInteger(place, 16).add(new BigInteger(1, Fair.sha(utf8("cchand-place|" + action)))).mod(BigInteger.ONE.shiftLeft(256));
    String h = n.toString(16); return "0".repeat(64 - h.length()) + h;
  }
  /** Numbers as the service signs them, in order and with runs joined: "1-3,5"; none: "". */
  public static String numberText(java.util.Collection<Integer> numbers) {
    StringBuilder b = new StringBuilder(); Integer from = null, to = null;
    for (int n : new java.util.TreeSet<>(numbers)) {
      if (from != null && n == to + 1) { to = n; continue; }
      if (from != null) run(b, from, to);
      from = to = n;
    }
    if (from != null) run(b, from, to);
    return b.toString();
  }
  private static void run(StringBuilder b, int from, int to) { if (b.length() > 0) b.append(','); b.append(from); if (to > from) b.append('-').append(to); }
  /** The message the service signs for a deal with proof: its number, its place in the game, the action, the cards, and
   *  the deals used and cards given back before it (as {@link #numberText}), which are the deck it was dealt from. */
  public static String dealMessage(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back) {
    StringBuilder b = new StringBuilder(VERSION2).append('|').append(module).append('|').append(gameId).append('|').append(d).append('|').append(place).append('|').append(actionHash.toLowerCase()).append('|').append(seat).append('|');
    for (int i = 0; i < slots.size(); i++) { if (i > 0) b.append(','); b.append(slots.get(i)); }
    return b.append('|').append(used).append('|').append(back).toString();
  }
  /** Whether the service made this deal at this place in the game, from this deck (every computer checks it against its own game). */
  public static boolean dealSigned(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back, String sig) {
    return Fair.serviceSigned(dealMessage(module, gameId, d, place, actionHash, seat, slots, used, back), sig);
  }
  /** The version tag of a deal tied to the dice as well (service 0.6.72; Mark, 31 Dec 2026). */
  public static final String VERSION3 = "cchand3";
  /** The same for a game that ties every card to the dice: rolls is the number of the last service roll the game had used
   *  before this action (0: none), which the card depends on, so a card asked for before a turn's dice is not the card the
   *  game draws. A negative rolls: a game that does not (one begun before), the message above. */
  public static String dealMessage(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back, int rolls) {
    String m = dealMessage(module, gameId, d, place, actionHash, seat, slots, used, back);
    return rolls < 0 ? m : VERSION3 + m.substring(VERSION2.length()) + "|" + rolls;
  }
  public static boolean dealSigned(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back, int rolls, String sig) {
    return Fair.serviceSigned(dealMessage(module, gameId, d, place, actionHash, seat, slots, used, back, rolls), sig);
  }
  /** Rule steps (service 0.6.74): the ending a deal's message carries for its kind. A later new hand that leaves out the
   *  seat's notOpening cards ends "|fresh"; the card a rule names, taken face up at the rule's moment, "|choice:i" (i: its
   *  place in the rules' choice list). An ordinary deal has none. */
  public static final String FRESH = "|fresh";
  public static String choiceEnding(int i) { return "|choice:" + i; }
  /** The message of a deal of that kind (ending: "", {@link #FRESH} or {@link #choiceEnding}). */
  public static String dealMessage(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back, int rolls, String ending) {
    return dealMessage(module, gameId, d, place, actionHash, seat, slots, used, back, rolls) + (ending == null ? "" : ending);
  }
  /** Whether the service made this deal, of that kind. A deal signed as a new hand or a choice never checks out as an
   *  ordinary one, nor the other way round. */
  public static boolean dealSigned(String module, String gameId, int d, String place, String actionHash, String seat, List<Slot> slots, String used, String back, int rolls, String ending, String sig) {
    if (ending != null && !ending.isEmpty() && !ending.equals(FRESH) && !ending.matches("\\|choice:\\d{1,3}")) return false;
    return Fair.serviceSigned(dealMessage(module, gameId, d, place, actionHash, seat, slots, used, back, rolls, ending), sig);
  }
  /** The message the service signs when a seat's held card k goes back into the deck unseen (a rule that returns a card
   *  at random, service 0.6.74 /putback): "cchand1b|module|gameId|actionHash|seat|k". */
  public static String putBackMessage(String module, String gameId, String actionHash, String seat, int k) {
    return VERSION + "b|" + module + "|" + gameId + "|" + actionHash.toLowerCase() + "|" + seat + "|" + k;
  }
  public static boolean putBackSigned(String module, String gameId, String actionHash, String seat, int k, String sig) {
    return Fair.serviceSigned(putBackMessage(module, gameId, actionHash, seat, k), sig);
  }
  /** The message the service signs when card k is handed from one seat to another: "cchand1p|module|gameId|actionHash|from|to|k:fp", fp the card's fingerprint for its new seat. */
  public static String passMessage(String module, String gameId, String actionHash, String from, String to, int k, String fp) {
    return VERSION + "p|" + module + "|" + gameId + "|" + actionHash.toLowerCase() + "|" + from + "|" + to + "|" + k + ":" + fp;
  }

  // ---------------------------------------------------------------- the wire text of slots in an action

  /** Slots as action text: "k:fp:locked;k:fp:locked" (locked "-" when not yet sent). No card, no salt, no seed. */
  public static String wire(List<Slot> slots) {
    StringBuilder b = new StringBuilder();
    for (Slot s : slots) { if (b.length() > 0) b.append(';'); b.append(s.k).append(':').append(s.fp).append(':').append(s.locked == null ? "-" : s.locked); }
    return b.toString();
  }
  public static List<Slot> unwire(String text) {
    List<Slot> out = new ArrayList<>();
    if (text == null || text.isEmpty()) return out;
    for (String p : text.split(";")) {
      String[] f = p.split(":", 3);
      if (f.length != 3 || !f[1].matches("[0-9a-f]{64}")) throw new IllegalArgumentException("bad slot: " + p);
      out.add(new Slot(Integer.parseInt(f[0]), f[1], "-".equals(f[2]) ? null : f[2]));
    }
    return out;
  }
  /** A revealed card as action text: "k:card:salt". */
  public static String wire(Card c) { return c.k + ":" + c.card + ":" + c.salt; }
  public static Card unwireCard(String text) {
    String[] f = text.split(":", 3);
    if (f.length != 3) throw new IllegalArgumentException("bad card: " + text);
    return new Card(Integer.parseInt(f[0]), f[1], f[2]);
  }

  // ---------------------------------------------------------------- crypto

  private static final byte[] BASE = new byte[32];
  static { BASE[0] = 9; }
  private static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }

  static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int n) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(salt.length == 0 ? new byte[32] : salt, "HmacSHA256"));
      byte[] prk = mac.doFinal(ikm), out = new byte[n], t = new byte[0];
      mac.init(new SecretKeySpec(prk, "HmacSHA256"));
      for (int i = 1, pos = 0; pos < n; i++) {
        mac.update(t); mac.update(info); mac.update((byte) i); t = mac.doFinal();
        int c = Math.min(t.length, n - pos); System.arraycopy(t, 0, out, pos, c); pos += c;
      }
      return out;
    } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** X25519(scalar, point), both raw little-endian 32 bytes. */
  static byte[] x25519(byte[] scalar, byte[] point) {
    try {
      KeyFactory f = KeyFactory.getInstance("XDH");
      KeyAgreement ka = KeyAgreement.getInstance("XDH");
      ka.init(f.generatePrivate(new XECPrivateKeySpec(NamedParameterSpec.X25519, scalar)));
      byte[] be = new byte[33];
      for (int i = 0; i < 32; i++) be[32 - i] = point[i];
      be[1] &= 0x7f;   // RFC 7748: the top bit of u is ignored
      ka.doPhase(f.generatePublic(new XECPublicKeySpec(NamedParameterSpec.X25519, new BigInteger(be))), true);
      return ka.generateSecret();
    } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** Hex SHA-256, for tests and callers that check a token against its hash. */
  public static String sha256(String s) {
    try { return Fair.hex(MessageDigest.getInstance("SHA-256").digest(utf8(s))); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}
