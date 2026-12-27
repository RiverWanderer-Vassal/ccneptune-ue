package ccue.vassal;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A comment on the action just made (docs/reporting.md, "Test reports and comments"; Mark, 15 Nov 2026: "make it easy to
 * provide an in game comment against any action that's just occurred, to be dumped in the vassal chat log"). The game's
 * window (F8, a button on the battlefield, More…) asks what it is about and what to say; it goes into VASSAL's chat for
 * everyone as one line, so it is in the VASSAL log, the saved chat and the test report:
 * <pre>&lt;Mark&gt; - #comment rules on "French Line Infantry at E5 retreats 1 hex": should it retreat 2?  [t3.2.57]</pre>
 * The action is named in English (the log's language); the index is the chat's own. This class has the line's format and
 * reads it back; the window, its words and the last action are the game's.
 * In core (next release after v0.8.1) (from CCN UE 0.1.153). No game types.
 */
public final class ActionComments {
  private ActionComments() {}

  public static final String TAG = "#comment";
  /** What a comment is about, in the line (the window shows each in the player's language). */
  public static final String[] KINDS = { "bug", "rules", "display", "idea", "bot", "note" };   // "bot": the computer opponent's play (CCN, Mark 16 Nov 2026); "note" last, the default
  /** A comment line in the chat: name, kind, action (may be absent), text, index. */
  public static final Pattern LINE = Pattern.compile("^<([^>]*)> - " + TAG + " (\\w+)(?: on \"(.*?)\")?: (.*?)(?:\\s*\\[(t\\d+\\.\\d+\\.(?:\\d+|-))\\])?\\s*$", Pattern.DOTALL);
  public static final int ACTION_CHARS = 90;

  /** The line for a comment, without the player's name (VASSAL's chat puts "&lt;name&gt; - " in front). Line breaks in the
   *  text become " / "; the index (e.g. t3.2.57) goes at the end as "  [t3.2.57]". */
  public static String line(String kind, String action, String text, String index) {
    String a = action == null ? "" : " on \"" + shorten(action.replace('"', '\''), ACTION_CHARS) + "\"";
    return TAG + " " + kind + a + ": " + text.trim().replaceAll("\\s*\\n\\s*", " / ") + (index == null ? "" : "  [" + index + "]");
  }

  /** The comments among chat lines, for a report: "- `[t3.2.57]` **Mark** (rules) on "…": text". */
  public static List<String> fromChat(List<String> lines) {
    List<String> out = new ArrayList<>();
    for (String s : lines) {
      Matcher x = LINE.matcher(s);
      if (!x.matches()) continue;
      out.add("- `[" + (x.group(5) == null ? "-" : x.group(5)) + "]` **" + x.group(1) + "** (" + x.group(2) + ")"
          + (x.group(3) == null ? "" : " on \"" + x.group(3) + "\"") + ": " + x.group(4));
    }
    return out;
  }

  static String shorten(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "…"; }
}
