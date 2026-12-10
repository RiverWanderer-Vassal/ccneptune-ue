package ccue.ai;

import java.util.*;

/**
 * Position tests made from players' comments (docs/training-mode.md): the game replayed to the commented move, the bot
 * asked again, and its choice checked against the rule the comment set. A change to the bot must keep every case it
 * passed, as well as beat the yardstick.
 *
 * <p>Case file (in the game repo, {@code engine/test/<pkg>/ai-cases/<issue>-<n>.txt}): lines {@code key: value} for
 * {@code case}, {@code rule} (avoid, prefer or keep), {@code action} (the encoded action the rule names) and optionally
 * {@code issue} and {@code note}; then a line {@code history:} and the game's encoded actions up to the decision, one
 * per line. The game reads the history into a {@link Record}.
 */
public final class Cases {
  private Cases() {}
  public enum Rule { AVOID, PREFER, KEEP }

  public static final class Case {
    public String id = "", issue = "", note = "", action = ""; public Rule rule = Rule.KEEP; public final List<String> history = new ArrayList<>();
  }
  public static Case parse(String text) {
    Case c = new Case(); boolean hist = false;
    for (String raw : text.split("\\r?\\n")) {
      String l = raw.trim(); if (l.isEmpty() || l.startsWith("#")) continue;
      if (hist) { c.history.add(l); continue; }
      if (l.equals("history:")) { hist = true; continue; }
      int k = l.indexOf(':'); if (k < 0) continue;
      String key = l.substring(0, k).trim(), v = l.substring(k + 1).trim();
      switch (key) {
        case "case": c.id = v; break; case "issue": c.issue = v; break; case "note": c.note = v; break; case "action": c.action = v; break;
        case "rule": c.rule = Rule.valueOf(v.toUpperCase(Locale.ROOT)); break;
        default:
      }
    }
    return c;
  }
  public static String write(Case c) {
    StringBuilder b = new StringBuilder();
    b.append("case: ").append(c.id).append('\n');
    if (!c.issue.isEmpty()) b.append("issue: ").append(c.issue).append('\n');
    b.append("rule: ").append(c.rule.name().toLowerCase(Locale.ROOT)).append('\n').append("action: ").append(c.action).append('\n');
    if (!c.note.isEmpty()) b.append("note: ").append(c.note.replace('\n', ' ')).append('\n');
    b.append("history:\n"); for (String h : c.history) b.append(h).append('\n');
    return b.toString();
  }

  /** A case's result: passed, the share of samples in which the bot made the named choice, its first choice and reason. */
  public static final class Result {
    public final boolean passed; public final double share; public final String choice, reason;
    Result(boolean passed, double share, String choice, String reason) { this.passed = passed; this.share = share; this.choice = choice; this.reason = reason; }
    @Override public String toString() { return (passed ? "pass" : "FAIL") + String.format(Locale.ROOT, " (named choice in %.0f%% of samples): ", 100 * share) + choice + (reason.isEmpty() ? "" : " (" + reason + ")"); }
  }

  /** One sample: the Random a live game would have given the bot here. Kept for single-sample callers. */
  public static <G, A> Result check(Record<G, A> rec, Bot<G, A> bot, Case c) { return check(rec, () -> bot, c, 1); }

  /**
   * Replays the record (its actions are the case's history) and asks a fresh bot {@code samples} times: first with the
   * Random a live game would have given it here, then with other seeds. A sampled search can change its mind between
   * close candidates, so one exact answer is not a fair test. Prefer and keep pass when the named action is chosen in at
   * least half the samples; avoid passes when it is chosen in fewer than half. Five samples is the default for a
   * look-ahead bot; a deterministic bot needs one.
   */
  public static <G, A> Result check(Record<G, A> rec, java.util.function.Supplier<Bot<G, A>> bots, Case c, int samples) {
    int same = 0; String first = "", why = "";
    for (int k = 0; k < Math.max(1, samples); k++) {
      G g = rec.fresh();
      for (A a : rec.actions()) rec.apply(g, a);
      Bot<G, A> bot = bots.get();
      A x = bot.choose(g, Coaching.botRandom(k == 0 ? rec.gameKey() : rec.gameKey() + "#" + k, rec.historySize(g)));
      String got = x == null ? "" : rec.encode(x);
      if (k == 0) { first = got; why = bot.reason() == null ? "" : bot.reason(); }
      if (got.equals(c.action)) same++;
    }
    double share = (double) same / Math.max(1, samples);
    boolean passed = c.rule == Rule.AVOID ? share < 0.5 : share >= 0.5;
    return new Result(passed, share, first, why);
  }
}
