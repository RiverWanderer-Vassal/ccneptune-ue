package ccue.ai;

import ccue.engine.Side;
import java.util.*;
import java.util.function.Function;

/**
 * Training data from a UE game record (docs/training-mode.md): one row per decision, giving the position (its history
 * index and the decision with its options), the choice, who chose it, the computer's reason, and the player's comment.
 * The computer's choices are asked again from its bot with {@link Coaching#botRandom}, so its reasons come back exactly
 * when the game was played that way; for the player's choices the bot can be asked too ("what would the computer have
 * done"), which measures how often it picks what a player picked.
 */
public final class TrainingData {
  private TrainingData() {}

  public static final class Row {
    public int index; public String side = "", kind = "", decision = "", choice = "", by = "", reason = "", botChoice = "";
    public Boolean agrees; public Coaching.Note note;
    /** One JSON object (a line of a .jsonl file). */
    public String toJson() {
      StringBuilder b = new StringBuilder("{");
      b.append("\"index\":").append(index); f(b, "side", side); f(b, "kind", kind); f(b, "decision", decision); f(b, "choice", choice); f(b, "by", by);
      if (!reason.isEmpty()) f(b, "reason", reason);
      if (!botChoice.isEmpty()) f(b, "botChoice", botChoice);
      if (agrees != null) b.append(",\"agrees\":").append(agrees);
      if (note != null) { f(b, "verdict", note.verdict.name()); if (!note.suggestion.isEmpty()) f(b, "suggestion", note.suggestion); if (!note.text.isEmpty()) f(b, "comment", note.text); }
      return b.append('}').toString();
    }
    static void f(StringBuilder b, String k, String v) { b.append(",\"").append(k).append("\":\"").append(esc(v)).append('"'); }
  }
  static String esc(String s) {
    StringBuilder b = new StringBuilder();
    for (char c : s.toCharArray()) {
      if (c == '"' || c == '\\') b.append('\\').append(c);
      else if (c < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
      else b.append(c);
    }
    return b.toString();
  }

  /**
   * The rows of one game. {@code bots} makes the bot for a side (called once per side, the first time it is needed);
   * the computer's side is always asked, the player's side only with {@code askForPlayer}. A comment attaches to the
   * row of the action it names (a later comment on the same action replaces an earlier one).
   */
  public static <G, A> List<Row> rows(Record<G, A> rec, Function<Side, Bot<G, A>> bots, boolean askForPlayer) {
    G g = rec.fresh(); List<Row> out = new ArrayList<>(); Map<Integer, Row> byIndex = new HashMap<>();
    Map<Side, Bot<G, A>> made = new EnumMap<>(Side.class); Side cpu = rec.computerSide();
    List<A> acts = rec.actions();
    for (int i = 0; i < acts.size(); i++) {
      A a = acts.get(i);
      Coaching.Note n = rec.note(a);
      if (n != null) { Row r = byIndex.get(n.index); if (r != null) r.note = n; rec.apply(g, a); continue; }
      Side s = rec.over(g) ? null : rec.toAct(g);
      if (s != null) {
        Row r = new Row(); r.index = i; r.side = s.name(); r.kind = rec.decisionKind(g); r.decision = rec.decisionKey(g); r.choice = rec.encode(a);
        boolean computer = s == cpu; r.by = computer ? "computer" : "player";
        if ((computer || askForPlayer) && bots != null) {
          Bot<G, A> b = made.computeIfAbsent(s, bots);
          try {
            A x = b.choose(g, Coaching.botRandom(rec.gameKey(), rec.historySize(g)));
            r.botChoice = x == null ? "" : rec.encode(x); r.reason = b.reason() == null ? "" : b.reason();
            r.agrees = r.botChoice.equals(r.choice);
          } catch (RuntimeException e) { r.reason = "error: " + e; }
        }
        out.add(r); byIndex.put(i, r);
      }
      rec.apply(g, a);
    }
    return out;
  }

  /** Counts for a report: decisions by who chose, how often the computer was asked again and agreed, comments by verdict. */
  public static String summary(List<Row> rows) {
    int player = 0, cpu = 0, cpuSame = 0, asked = 0, same = 0; Map<String, Integer> verdicts = new TreeMap<>();
    for (Row r : rows) {
      if (r.by.equals("computer")) { cpu++; if (Boolean.TRUE.equals(r.agrees)) cpuSame++; } else player++;
      if (r.by.equals("player") && r.agrees != null) { asked++; if (r.agrees) same++; }
      if (r.note != null) verdicts.merge(r.note.verdict.name(), 1, Integer::sum);
    }
    return String.format(Locale.ROOT, "decisions %d (player %d, computer %d); computer's choices reproduced %d of %d; player's choices the computer would also make %d of %d; comments %s",
        rows.size(), player, cpu, cpuSame, cpu, same, asked, verdicts);
  }
}
