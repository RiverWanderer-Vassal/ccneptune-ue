package ccue.results;

import java.util.*;

/**
 * A Match: two games of one scenario, the players changing sides for the second (Mark, 11 Nov 2026). The winner is the
 * player with more Victory Banners in all over both games; when those are level, the tie-breaks used decide, in this order
 * (Mark, 30 Dec 2026: "there are standard "accepted" tie break options - total banners in a paired game and block counts,
 * these should be the default"):
 * <ol>
 * <li>{@link Tie#BLOCKS} fewer blocks lost: the standard one, the only one on unless the player chooses
 *     ({@link #STANDARD});</li>
 * <li>{@link Tie#LUCK} the overall luck ratio (hits rolled / hits expected over both games): only when the two ratios
 *     differ by more than 10% (e.g. 92% against 105%) does it decide, and then the worse luck takes the tie;</li>
 * <li>{@link Tie#OBJECTIVES} more objective banners (Time Pressure banners do not count);</li>
 * <li>{@link Tie#LEADERS} fewer Leaders lost; with the Guard counted (a choice of its own, Mark 19 Dec 2026: "Using
 *     guard as well as leaders should be a distinct option"), Guard infantry or cavalry units lost too (the Old Guard
 *     counts twice).</li>
 * </ol>
 * The last three are offered, off by default, and under review. Each can be switched on or off; with all of them used or
 * off and still level, the Match is drawn. A Match begun before core v0.189.0 keeps the order it began with
 * ({@link #BEFORE}, {@link #begunBefore}).
 *
 * Core (from CCN, 29 Dec 2026): no game types. A game supplies each game's {@link Figures}, side 0 and side 1 in its own
 * order; in the second game the players have changed sides, so player A is side 0 of game 1 and side 1 of game 2.
 */
public final class MatchScore {
  private MatchScore() {}

  /** The tie-breaks, in the order they are tried. */
  public enum Tie { BLOCKS, LUCK, OBJECTIVES, LEADERS;
    /** On unless the player chooses otherwise? The default of a game's setting. */
    public boolean standard() { return STANDARD.contains(this); }
  }
  /** The accepted tie-breaks, on by default (Mark, 30 Dec 2026): total banners first (always), then blocks lost. */
  public static final Set<Tie> STANDARD = Collections.unmodifiableSet(EnumSet.of(Tie.BLOCKS));
  /** The order of a Match begun before core v0.189.0, when all four were on by default. */
  public static final List<Tie> BEFORE = Collections.unmodifiableList(Arrays.asList(Tie.LUCK, Tie.OBJECTIVES, Tie.LEADERS, Tie.BLOCKS));
  /** The order the tie-breaks are tried in. */
  public static List<Tie> order(boolean before) { return before ? BEFORE : Arrays.asList(Tie.values()); }
  /** The luck ratio gap that breaks a tie: the tie-break applies only when the ratios differ by more than 10%. */
  public static final double LUCK_GAP = 0.10;

  /** One finished game's figures, for side 0 and side 1. */
  public static final class Figures {
    public final int[] banners = new int[2], objective = new int[2], leaders = new int[2], blocksLost = new int[2];
    /** The Guard part of {@link #leaders} (Guard infantry or cavalry lost, the Old Guard twice): leaders holds Leaders and
     *  Guard together, as it always has, so games recorded before 0.1.432 read the same (their guard is 0). */
    public final int[] guard = new int[2];
    public final double[] hits = new double[2], expected = new double[2];
    /** The winning side (0 or 1), or -1 (a draw, or not finished). */
    public int winner = -1;
    /** Why it ended: banners, sudden-death, concession, ... (the game's own word), or null. */
    public String reason;

    /** The figures as one START option field: numbers only, comma-separated (no '|', '~' or ':'). */
    public String encode() {
      StringBuilder b = new StringBuilder();
      for (int s = 0; s < 2; s++) b.append(banners[s]).append(',').append(objective[s]).append(',').append(leaders[s]).append(',').append(blocksLost[s]).append(',')
          .append(round(hits[s])).append(',').append(round(expected[s])).append(',');
      b.append(winner).append(',').append(reason == null ? "" : reason.replaceAll("[^A-Za-z-]", ""));
      return b.append(',').append(guard[0]).append(',').append(guard[1]).toString();   // after the old fields: older modules read the first 14 and skip these
    }
    public static Figures decode(String s) {
      String[] f = s.split(",", -1);
      if (f.length < 14) throw new IllegalArgumentException("match figures: " + s);
      Figures x = new Figures();
      for (int i = 0; i < 2; i++) {
        int o = i * 6;
        x.banners[i] = Integer.parseInt(f[o]); x.objective[i] = Integer.parseInt(f[o + 1]); x.leaders[i] = Integer.parseInt(f[o + 2]);
        x.blocksLost[i] = Integer.parseInt(f[o + 3]); x.hits[i] = Double.parseDouble(f[o + 4]); x.expected[i] = Double.parseDouble(f[o + 5]);
      }
      x.winner = Integer.parseInt(f[12]); x.reason = f[13].isEmpty() ? null : f[13];
      if (f.length >= 16) { x.guard[0] = Integer.parseInt(f[14]); x.guard[1] = Integer.parseInt(f[15]); }
      return x;
    }
    /** Luck ratio of a side in this game alone (hits / expected), or NaN with nothing expected. */
    public double luck(int side) { return expected[side] > 0 ? hits[side] / expected[side] : Double.NaN; }
  }
  /** A figure to two decimals, as the Match option and battle reports write it. */
  public static String round(double v) { return String.valueOf(Math.round(v * 100) / 100.0); }

  /** The result of a Match, for player A and player B (A held side 0 in game 1). */
  public static final class Result {
    public final int[] banners = new int[2], objective = new int[2], leaders = new int[2], blocksLost = new int[2];
    /** The Guard part of {@link #leaders}. */
    public final int[] guard = new int[2];
    /** Whether the Leaders tie-break counted the Guard. */
    public boolean withGuard = true;
    public final double[] hits = new double[2], expected = new double[2];
    /** 0: player A, 1: player B, -1: drawn. */
    public int winner = -1;
    /** null: decided on banners (or drawn); otherwise the tie-break that decided it. */
    public Tie decidedBy;
    /** The tie-breaks looked at, in order (a tie-break that left it level is listed too). */
    public final List<Tie> tried = new ArrayList<>();
    public double luck(int p) { return expected[p] > 0 ? hits[p] / expected[p] : Double.NaN; }
    /** What the Leaders tie-break compares for player p: Leaders lost, with the Guard lost too when counted. */
    public int lost(int p) { return withGuard ? leaders[p] : leaders[p] - guard[p]; }
  }

  /** The Match result over game 1 and game 2 with these tie-breaks (in {@link Tie}'s order), the Guard counted. */
  public static Result decide(Figures g1, Figures g2, Collection<Tie> use) { return decide(g1, g2, use, true); }
  /** As {@link #decide(Figures, Figures, Collection)}; withGuard: the Leaders tie-break counts Guard infantry or cavalry lost too. */
  public static Result decide(Figures g1, Figures g2, Collection<Tie> use, boolean withGuard) { return decide(g1, g2, use, withGuard, false); }
  /** before: a Match begun before core v0.189.0, its tie-breaks tried in the order of then ({@link #BEFORE}). */
  public static Result decide(Figures g1, Figures g2, Collection<Tie> use, boolean withGuard, boolean before) {
    Result r = new Result();
    r.withGuard = withGuard;
    for (int p = 0; p < 2; p++) {
      int s1 = p, s2 = 1 - p;   // player p's side in game 1 and in game 2
      r.banners[p] = g1.banners[s1] + g2.banners[s2];
      r.objective[p] = g1.objective[s1] + g2.objective[s2];
      r.leaders[p] = g1.leaders[s1] + g2.leaders[s2];
      r.guard[p] = g1.guard[s1] + g2.guard[s2];
      r.blocksLost[p] = g1.blocksLost[s1] + g2.blocksLost[s2];
      r.hits[p] = g1.hits[s1] + g2.hits[s2];
      r.expected[p] = g1.expected[s1] + g2.expected[s2];
    }
    if (r.banners[0] != r.banners[1]) { r.winner = r.banners[0] > r.banners[1] ? 0 : 1; return r; }
    for (Tie t : order(before)) {
      if (!use.contains(t)) continue;
      r.tried.add(t);
      int w = -1;
      switch (t) {
        case LUCK: {
          double a = r.luck(0), b = r.luck(1);
          if (!Double.isNaN(a) && !Double.isNaN(b) && Math.abs(a - b) > LUCK_GAP + 1e-9) w = a < b ? 0 : 1;   // the worse luck wins
          break;
        }
        case OBJECTIVES: if (r.objective[0] != r.objective[1]) w = r.objective[0] > r.objective[1] ? 0 : 1; break;
        case LEADERS: if (r.lost(0) != r.lost(1)) w = r.lost(0) < r.lost(1) ? 0 : 1; break;
        case BLOCKS: if (r.blocksLost[0] != r.blocksLost[1]) w = r.blocksLost[0] < r.blocksLost[1] ? 0 : 1; break;
        default:
      }
      if (w >= 0) { r.winner = w; r.decidedBy = t; return r; }
    }
    return r;
  }

  /**
   * The START option that makes a game the second of a Match: "MATCH:&lt;match id&gt;:2:&lt;game 1's figures&gt;". The
   * first game of a Match carries "MATCH:&lt;match id&gt;:1". Only the screen reads it; no rule does.
   */
  public static final String OPTION = "MATCH:";
  public static String option(String matchId, int gameNo, Figures first) {
    return OPTION + matchId.replaceAll("[^A-Za-z0-9]", "") + ":" + gameNo + (first == null ? "" : ":" + first.encode());
  }
  /** The end of the id of a Match begun with core v0.189.0 or later. Ids are the games' own hex numbers, so an older one
   *  never ends so; it is in both games' options, and older modules read it as part of the id. */
  static final String NEW = "z";
  /**
   * The tie-breaks of one Match, the same for both players: those of the player who started it, fixed when it started
   * (Mark, 30 Dec 2026: "tie break settings apply to both but any variations should be clear to players before the start").
   * They travel in the Match's id ("1a2btBLz": capital letters, which the games' hex ids never have), so both games of the
   * Match and both players' modules have them, and an older module reads them as part of the id.
   */
  public static final class Rule {
    public final Set<Tie> ties;
    /** Does the Leaders tie-break count the Guard too? */
    public final boolean guard;
    public Rule(Collection<Tie> ties, boolean guard) {
      EnumSet<Tie> e = EnumSet.noneOf(Tie.class); e.addAll(ties);
      this.ties = Collections.unmodifiableSet(e); this.guard = guard && e.contains(Tie.LEADERS);
    }
    /** The accepted tie-breaks and nothing else? Anything else is told to both players before the start. */
    public boolean standard() { return ties.equals(STANDARD); }
    /** As the id carries it: "tBL" (B blocks, L luck, O objectives, C Leaders, G the Guard with them). */
    public String code() {
      StringBuilder b = new StringBuilder("t");
      for (Tie t : ties) b.append(LETTERS.charAt(t.ordinal()));
      return b.append(guard ? "G" : "").toString();
    }
    /** The tie-breaks in a Match's id, or null: a Match begun before they were fixed (each player's own settings decide). */
    public static Rule of(String matchId) {
      java.util.regex.Matcher m = matchId == null ? null : RULE.matcher(matchId);
      if (m == null || !m.find()) return null;
      EnumSet<Tie> e = EnumSet.noneOf(Tie.class);
      for (Tie t : Tie.values()) if (m.group(1).indexOf(LETTERS.charAt(t.ordinal())) >= 0) e.add(t);
      return new Rule(e, m.group(1).indexOf('G') >= 0);
    }
    @Override public boolean equals(Object o) { return o instanceof Rule && ((Rule) o).code().equals(code()); }
    @Override public int hashCode() { return code().hashCode(); }
  }
  private static final String LETTERS = "BLOC";   // Tie's order
  private static final java.util.regex.Pattern RULE = java.util.regex.Pattern.compile("t([A-Z]*)" + NEW + "$");
  /** A new Match's id, carrying its tie-breaks. */
  public static String newId(String gameId, Rule rule) { return gameId.replaceAll("[^A-Za-z0-9]", "") + rule.code() + NEW; }
  /** Was this Match (its id) begun before core v0.189.0? It is decided as it would have been then. */
  public static boolean begunBefore(String matchId) { return matchId != null && !matchId.endsWith(NEW); }
  /** {match id, game number, game 1's figures or null} from a game's options, or null when it is not in a Match. */
  public static Object[] parse(Collection<String> options) {
    for (String o : options) if (o.startsWith(OPTION)) {
      String[] f = o.split(":", 4);
      if (f.length < 3) continue;
      try { return new Object[] { f[1], Integer.parseInt(f[2]), f.length > 3 ? Figures.decode(f[3]) : null }; } catch (RuntimeException e) { return null; }
    }
    return null;
  }
}
