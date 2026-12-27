package ccue.engine;

import java.util.Objects;

/**
 * Rules notes: why the rules refuse a step, said as "Rules note: <the rule>" (Mark, 30 Nov 2026: "will the module be able
 * to provide such a detailed rules commentary as a general service?" - "please"). One wording for live play and for the
 * films made from classic logs (standards, "Classic-log films judge the end result; rules notes name the rule").
 *
 * Core holds only the hook, the wording and a small cache; the reasons are the game's own rules. A game implements
 * {@link Source} over its own game, piece and hex types and asks it when a player's click or drag is refused, or while a
 * picked piece is held over a hex it cannot use (the hover). The answer is the rule alone, in the game's language,
 * without the prefix: "A leader alone in a hex must evade when attacked, and the attacker may not Momentum Advance onto
 * the hex he leaves". Null when the step is allowed, or when the game has no reason to give (then the game keeps its own
 * plain refusal, e.g. "drop it on a lit hex").
 *
 * Asking must be quick (it runs on the event thread for a hover): a game answers from its own move and target searches,
 * never by replaying the game. {@link Hover} remembers the last answer so a mouse held still asks once.
 */
public final class RulesNote {
  private RulesNote() {}

  /** What the player tried. */
  public enum Kind { MOVE, ATTACK, RETREAT, ADVANCE, ORDER, OTHER }

  /** A game's reasons. */
  public interface Source<G, P, H> {
    /** Why the rules refuse this piece doing this at that hex now, as the rule alone (no prefix); null if they allow it
     *  or the game has no reason to give. */
    String why(G game, P piece, Kind kind, H at);
  }

  /** The prefix, in the game's language: a game sets it from its own strings once (its English is the default). */
  public static volatile String prefix = "Rules note: ";

  /** "Rules note: <Rule>." from the rule alone: capitalised, ending with a full stop; null for none. */
  public static String text(String rule) {
    if (rule == null) return null;
    String r = rule.trim();
    if (r.isEmpty()) return null;
    if (r.startsWith(prefix.trim())) return r;   // said once
    r = Character.toUpperCase(r.charAt(0)) + r.substring(1);
    char last = r.charAt(r.length() - 1);
    if (last != '.' && last != '!' && last != '?' && last != ')') r += ".";
    return prefix + r;
  }

  /** The note for a refused step, or null: asks the source, never throws (a reason is a help, not a rule). */
  public static <G, P, H> String note(Source<G, P, H> src, G game, P piece, Kind kind, H at) {
    if (src == null || game == null || piece == null || at == null) return null;
    try { return text(src.why(game, piece, kind, at)); } catch (RuntimeException e) { return null; }
  }

  /** The hover's note, asked again only when the piece, the kind, the hex or the game's step count changes. */
  public static final class Hover<G, P, H> {
    private final Source<G, P, H> src;
    private Object kPiece, kAt; private Kind kKind; private long kStep = Long.MIN_VALUE; private String last;
    public Hover(Source<G, P, H> src) { this.src = Objects.requireNonNull(src); }
    /** step: anything that changes when the game moves on (its history size). */
    public String at(G game, P piece, Kind kind, H at, long step) {
      if (Objects.equals(piece, kPiece) && kind == kKind && Objects.equals(at, kAt) && step == kStep) return last;
      kPiece = piece; kKind = kind; kAt = at; kStep = step;
      return last = note(src, game, piece, kind, at);
    }
    public void clear() { kPiece = null; kAt = null; kKind = null; kStep = Long.MIN_VALUE; last = null; }
  }
}
