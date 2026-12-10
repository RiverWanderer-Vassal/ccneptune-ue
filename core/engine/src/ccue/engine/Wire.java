package ccue.engine;

import java.util.*;

/**
 * The wire form of one player action, shared by every UE engine: {@code TYPE|arg|arg...}, then optionally
 * {@code |~r1,r2,...} (random numbers recorded by the client that made them) and {@code |~S<prov>:<seed>[:<proof>]}
 * (the action's seed; provenance L = this client alone, P = both clients together, S = the dice service). Saves, logs
 * and online play carry exactly this text, so it never changes. The game's Action keeps its own type enum and uses
 * these helpers to encode and decode.
 */
public final class Wire {
  private Wire() {}

  /** A decoded action: its type name, arguments, recorded numbers and seed (null when none). */
  public static final class Parts {
    public final String type; public final List<String> args; public final List<Integer> rolls;
    public final String seed, proof; public final char prov;
    Parts(String type, List<String> args, List<Integer> rolls, String seed, char prov, String proof) {
      this.type = type; this.args = args; this.rolls = rolls; this.seed = seed; this.prov = prov; this.proof = proof;
    }
  }

  /** The action itself, without its randomness (what a secure seed is bound to); '|' and '~' in arguments are replaced. */
  public static String core(String type, List<String> args) {
    StringBuilder sb = new StringBuilder(type);
    for (String s : args) sb.append('|').append(s.replace("|", "/").replace("~", "-"));
    return sb.toString();
  }
  /** The full wire text. */
  public static String encode(String type, List<String> args, List<Integer> rolls, String seed, char prov, String proof) {
    StringBuilder sb = new StringBuilder(core(type, args));
    if (!rolls.isEmpty()) {
      sb.append("|~");
      for (int i = 0; i < rolls.size(); i++) { if (i > 0) sb.append(','); sb.append(rolls.get(i)); }
    }
    if (seed != null) { sb.append("|~S").append(prov).append(':').append(seed); if (proof != null) sb.append(':').append(proof); }
    return sb.toString();
  }
  public static Parts decode(String s) {
    String[] p = s.split("\\|", -1);
    List<String> a = new ArrayList<>(); List<Integer> r = new ArrayList<>();
    String seed = null, proof = null; char prov = 0;
    for (int i = 1; i < p.length; i++) {
      if (p[i].startsWith("~S")) {
        String q = p[i].substring(2); prov = q.charAt(0); String[] f = q.substring(2).split(":", 2);
        seed = f[0]; proof = f.length > 1 ? f[1] : null;
      }
      else if (p[i].startsWith("~")) { String rs = p[i].substring(1); if (!rs.isEmpty()) for (String x : rs.split(",")) r.add(Integer.parseInt(x)); }
      else a.add(p[i]);
    }
    return new Parts(p[0], a, r, seed, prov, proof);
  }
  /** The dice service's number for an action with this provenance and proof ("n:signature"), or 0. */
  public static int serviceN(char prov, String proof) {
    if (prov != 'S' || proof == null) return 0;
    try { return Integer.parseInt(proof.substring(0, proof.indexOf(':'))); } catch (RuntimeException e) { return 0; }
  }
}
