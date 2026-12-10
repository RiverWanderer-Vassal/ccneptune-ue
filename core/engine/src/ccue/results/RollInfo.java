package ccue.results;

import java.util.List;
import java.util.Set;

/**
 * One roll in neutral terms (docs/results-hooks.md). The game fills it in from its own roll record.
 * hitFaces is the set of faces that would have scored a hit for this roll, as the game's rules decided at the time;
 * with the die's face list that gives the expected hits exactly, without any rules in core.
 */
public final class RollInfo {
  /** "TOP" / "BOTTOM" (the game's side keys). */
  public final String side;
  /**
   * Shared purpose word: ranged, melee, battle-back, first-strike, bonus, evade, leader-check, rally, initiative, card,
   * special; or "unmapped" for a title the game's hooks don't know (counted as special and listed in the summary).
   */
  public final String purpose;
  /** The game's own title key, e.g. "roll.firesAt". */
  public final String titleKey;
  /** The faces thrown, in the game's face names (re-rolled dice included as thrown). */
  public final List<String> faces;
  /** Faces that would hit for this roll; empty when the roll isn't for hits (initiative, rally ...); null if unknown. */
  public final Set<String> hitFaces;
  /** Hits the game counted (may differ from faces in hitFaces when rules cap or cancel hits); -1 if not a hit roll. */
  public final int hits;
  /** Flags the game counted; -1 if flags don't apply. */
  public final int flags;

  public RollInfo(String side, String purpose, String titleKey, List<String> faces, Set<String> hitFaces, int hits, int flags) {
    this.side = side; this.purpose = purpose; this.titleKey = titleKey; this.faces = faces;
    this.hitFaces = hitFaces; this.hits = hits; this.flags = flags;
  }

  /** Chance one die shows a face in the set, for a die listed face by face (a face may appear more than once). */
  public static double chance(List<String> die, Set<String> faces) {
    if (faces == null || die.isEmpty()) return 0;
    int n = 0;
    for (String f : die) if (faces.contains(f)) n++;
    return (double) n / die.size();
  }

  /** Expected hits for this roll on the given die; NaN when the game didn't say which faces hit. */
  public double expectedHits(List<String> die) {
    if (hitFaces == null) return Double.NaN;
    return faces.size() * chance(die, hitFaces);
  }
}
