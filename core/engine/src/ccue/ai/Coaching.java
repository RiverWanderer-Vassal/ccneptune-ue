package ccue.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * Players coaching the computer opponent (docs/training-mode.md): the comment carried in the game record, and the
 * bot's reproducible randomness.
 *
 * <p>A comment is a table note the game records like any other action that changes no state. Its arguments, after the
 * game's own prefix (CCN: {@code SETTING|<side>}), are {@code AI_NOTE|<index>|<verdict>|<suggestion>|<text>}: the
 * history index of the computer's action, the verdict, the encoded action the player would have made (or empty) and
 * the text in Base64 (URL-safe, no padding, so the wire separators are safe), capped at 2,000 characters.
 */
public final class Coaching {
  private Coaching() {}
  public static final String KIND = "AI_NOTE";
  public static final int MAX_TEXT = 2000;
  public enum Verdict { MISTAKE, DOUBT, GOOD, RULES }

  public static final class Note {
    public final int index; public final Verdict verdict; public final String suggestion, text;
    public Note(int index, Verdict verdict, String suggestion, String text) {
      this.index = index; this.verdict = verdict; this.suggestion = suggestion == null ? "" : suggestion;
      String t = text == null ? "" : text; this.text = t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
    }
    @Override public String toString() { return "#" + index + " " + verdict + (suggestion.isEmpty() ? "" : " (would: " + suggestion + ")") + (text.isEmpty() ? "" : ": " + text); }
  }

  /** The note's arguments, starting with {@link #KIND}; the game puts its own prefix in front. */
  public static List<String> args(Note n) {
    return Arrays.asList(KIND, String.valueOf(n.index), n.verdict.name(), b64(n.suggestion), b64(n.text));
  }
  /** The note in these arguments (starting at {@link #KIND}), or null when they are not one. */
  public static Note parse(List<String> a) {
    if (a == null || a.size() < 5 || !KIND.equals(a.get(0))) return null;
    try {
      int i = Integer.parseInt(a.get(1)); if (i < 0) return null;
      return new Note(i, Verdict.valueOf(a.get(2)), unb64(a.get(3)), unb64(a.get(4)));
    } catch (RuntimeException e) { return null; }
  }
  static String b64(String s) { return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }
  static String unb64(String s) { return s == null || s.isEmpty() ? "" : new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8); }

  /**
   * The bot's Random for one decision: the same game and history size give the same stream, so a game record replays
   * the computer's choice (and its reason) exactly. {@code gameKey} is anything fixed for the game, e.g. the seed of
   * its first action or its dice-service game id.
   */
  public static Random botRandom(String gameKey, int historySize) {
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest((gameKey + ":" + historySize).getBytes(StandardCharsets.UTF_8));
      long seed = 0; for (int i = 0; i < 8; i++) seed = (seed << 8) | (h[i] & 0xff);
      return new Random(seed);
    } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}
