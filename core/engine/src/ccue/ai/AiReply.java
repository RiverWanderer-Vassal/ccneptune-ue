package ccue.ai;

import java.util.*;
import java.util.regex.*;

/**
 * An outside AI's reply in paste mode (cc-ue-core docs/ai-seat.md, section 4b): {@code CHOICE <n>} for the decision in
 * hand, or {@code PLAN} followed by one step per line, and an optional {@code REASON} line. Game-neutral (no CCN types):
 * in core from v0.10.0 (from CCN UE #391; docs/ai-seat.md).
 *
 * <p>Chat AIs wrap their answers in prose and Markdown, so the reader is forgiving: it looks for the key words anywhere,
 * ignores code fences, bullets and bold marks, and takes the first CHOICE or the first PLAN block it finds.
 */
public final class AiReply {
  /** The number chosen (1-based), or 0 when the reply is a plan or unreadable. */
  public final int choice;
  /** The plan's steps, in order (empty for a CHOICE). */
  public final List<String> plan;
  /** The AI's one-line reason, or "". */
  public final String reason;
  /** Why the reply could not be read, or null when it was. */
  public final String problem;

  private AiReply(int choice, List<String> plan, String reason, String problem) {
    this.choice = choice; this.plan = Collections.unmodifiableList(plan); this.reason = reason; this.problem = problem;
  }
  public boolean ok() { return problem == null; }
  public boolean isPlan() { return !plan.isEmpty(); }

  private static final Pattern CHOICE = Pattern.compile("(?i)\\bCHOICE\\s*[:#]?\\s*(\\d+)");
  private static final Pattern REASON = Pattern.compile("(?i)^\\s*REASON\\s*[:\\-]?\\s*(.*)$");
  private static final Pattern PLAN = Pattern.compile("(?i)^\\s*PLAN\\s*:?\\s*$");
  private static final Pattern STEP = Pattern.compile("(?i)^(CARD|ORDER|MOVE|ATTACK|DONE|SECTION)\\b.*");

  /** Reads a pasted reply. */
  public static AiReply parse(String text) {
    if (text == null || text.trim().isEmpty()) return new AiReply(0, new ArrayList<>(), "", "empty");
    List<String> lines = new ArrayList<>();
    for (String l : text.replace("\r", "").split("\n")) lines.add(clean(l));
    String reason = "";
    for (String l : lines) { Matcher m = REASON.matcher(l); if (m.matches()) { reason = m.group(1).trim(); break; } }
    // a plan: the lines after "PLAN" that are steps, until a line that is neither a step nor blank
    for (int i = 0; i < lines.size(); i++) {
      if (!PLAN.matcher(lines.get(i)).matches()) continue;
      List<String> steps = new ArrayList<>();
      for (int j = i + 1; j < lines.size(); j++) {
        String s = lines.get(j);
        if (s.isEmpty()) { if (steps.isEmpty()) continue; else break; }
        if (STEP.matcher(s).matches()) steps.add(s.replaceAll("\\s+", " ").trim());
        else if (REASON.matcher(s).matches()) break;
        else if (!steps.isEmpty()) break;
      }
      if (!steps.isEmpty()) return new AiReply(0, steps, reason, null);
      return new AiReply(0, new ArrayList<>(), reason, "plan without steps");
    }
    for (String l : lines) {
      Matcher m = CHOICE.matcher(l);
      if (m.find()) return new AiReply(Integer.parseInt(m.group(1)), new ArrayList<>(), reason, null);
    }
    return new AiReply(0, new ArrayList<>(), reason, "no CHOICE or PLAN");
  }

  /** A line without Markdown decoration: code fences, bullets, numbering, bold and italic marks, backticks. */
  static String clean(String l) {
    String s = l.trim();
    if (s.startsWith("```")) return "";
    s = s.replaceAll("^([-*+•]|\\d+[.)])\\s+", "");
    s = s.replace("**", "").replace("__", "").replace("`", "");
    return s.trim();
  }
}
