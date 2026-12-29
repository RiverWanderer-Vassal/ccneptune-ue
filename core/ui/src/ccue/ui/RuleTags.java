package ccue.ui;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.swing.JEditorPane;
import javax.swing.event.HyperlinkEvent;

/**
 * commandsandcolors.net's special-rule tags on a scenario ("Temporary VB (Turn Start)", "Exit VB", "Reinforcements"
 * ...), shown at the end of the special rule each one covers, or in the lead-in ("Special rules") when it covers the
 * battle as a whole or no one rule (core standard "Battle Notes: rule tags and FAQ"; CCN UE, Mark, 10 Nov 2026, Q27:
 * "better at the end of the specific rule it covers (or in the lead in)? mouse display the full rule?" and "be
 * consistent and do it for all"; for every module from the 29 Dec 2026 review). Hovering a tag shows the rule it names;
 * a tag that names only this battle's own rule shows that rule in full. The game supplies its own tag kinds after
 * {@link #COMMON} (CCN: Mother Russia, Iron Will, Guerrilla ...), the English special rules and its words.
 */
public final class RuleTags {
  private RuleTags() {}

  /** A tag kind: its name on commandsandcolors.net (a pattern over the tag), the rules it covers (a pattern over the
   *  English rule, or null: the lead-in) and the key of its hover text (null: the covered rule itself). */
  public static final class Kind {
    public final Pattern tag, rule; public final String key;
    public Kind(String tag, String rule, String key) { this.tag = Pattern.compile("(?i)" + tag); this.rule = rule == null ? null : Pattern.compile("(?i)" + rule); this.key = key; }
  }
  /** The kinds every C&C game shares (place them where the game's list wants them; order matters: the first match wins). */
  public static final Kind EXIT = new Kind("exit vb", ".*\\b(exits?|exited|exiting|escape|escapes|off the battlefield)\\b.*", "ui.ruleTag.exit"),
    SUDDEN_DEATH = new Kind("sudden death", ".*\\b(sudden death|wins? immediately|immediate victory|automatic victory)\\b.*", "ui.ruleTag.suddenDeath"),
    REINFORCEMENTS = new Kind("reinforcements?", ".*\\breinforcements?\\b.*", "ui.ruleTag.reinforcements"),
    RANDOM_START = new Kind("random start player", ".*\\b(moves? first|first player|first turn|starts? first)\\b.*", "ui.ruleTag.randomStart"),
    LOST_CARDS = new Kind("lost command cards", ".*\\b(hand size|cards? lost|lost command cards?|loses? a command card)\\b.*", "ui.ruleTag.lostCards"),
    EPIC = new Kind("epic", null, "ui.ruleTag.epic"),
    DESIGNER = new Kind("designer:.*", null, "ui.ruleTag.designer"),
    UNITS = new Kind("(\\w+) units", null, "ui.ruleTag.minor");
  public static final List<Kind> COMMON = Collections.unmodifiableList(Arrays.asList(EXIT, SUDDEN_DEATH, REINFORCEMENTS, RANDOM_START, LOST_CARDS, EPIC, DESIGNER, UNITS));
  static final String BANNER = ".*\\b(victory banners?|banners?|victory points?|vb|vp)\\b.*";

  /** The tags of a commandsandcolors.net catalogue field ("Special Rule: A; Special Rule: B"), without the prefix. */
  public static List<String> tags(String field) {
    List<String> out = new ArrayList<>(); if (field == null) return out;
    for (String tg : field.split(";")) { String x = tg.trim().replaceFirst("(?i)^Special Rules?:\\s*", "").trim(); if (!x.isEmpty() && !x.equalsIgnoreCase("none") && !out.contains(x)) out.add(x); }
    return out;
  }
  public static Kind kind(List<Kind> kinds, String tag) { for (Kind k : kinds) if (k.tag.matcher(tag).matches()) return k; return null; }

  /** A Victory Banner tag's attributes: [temporary, permanent, majority, group], or null for any other tag. */
  public static boolean[] vb(String tag) {
    String t = tag.toLowerCase(Locale.ROOT);
    if (!t.matches(".*\\bvb\\b.*") || t.startsWith("exit")) return null;
    return new boolean[] { t.contains("temporary"), t.contains("permanent"), t.contains("majority"), t.contains("group") };
  }
  public static boolean turnStart(String tag) { return tag.toLowerCase(Locale.ROOT).contains("turn start"); }

  /** Where each tag goes: index 0 the lead-in, index i (1-based) the end of special rule i. */
  public static List<List<String>> place(List<String> tags, List<String> englishRules, List<Kind> kinds) {
    int n = englishRules.size();
    List<List<String>> at = new ArrayList<>(); for (int i = 0; i <= n; i++) at.add(new ArrayList<>());
    for (String tag : tags) {
      List<Integer> rules = covers(englishRules, tag, kinds);
      if (rules.isEmpty()) at.get(0).add(tag); else for (int i : rules) at.get(i).add(tag);
    }
    return at;
  }

  /** The special rules (1-based) a tag covers; empty when it covers none (the lead-in). */
  public static List<Integer> covers(List<String> englishRules, String tag, List<Kind> kinds) {
    List<String> en = new ArrayList<>(); for (String r : englishRules) en.add(r.toLowerCase(Locale.ROOT).replace('\u2019', '\''));
    List<Integer> out = new ArrayList<>();
    boolean[] v = vb(tag);
    if (v != null) {   // a Victory Banner objective of a kind: strictly (temporary/permanent, majority, group), then less so
      for (int pass = 0; pass < 3 && out.isEmpty(); pass++)
        for (int i = 0; i < en.size(); i++) {
          String r = en.get(i);
          if (!r.matches(BANNER) || r.matches(".*\\b(exits?|exited|sudden death|scout|time pressure)\\b.*")) continue;
          boolean temp = r.contains("temporary"), perm = r.contains("permanent"), maj = r.contains("majority"), grp = r.matches(".*\\b(group|form|together)\\b.*");
          if (pass < 2 ? (v[0] && !temp || v[1] && !perm || !v[0] && !v[1] && (temp || perm))   // its own word
                       : (v[0] && perm && !temp || v[1] && temp && !perm || !r.matches(".*\\b(objectives?|occup\\w*|holds?|held)\\b.*"))) continue;   // an objective not said to be the other kind
          if (pass == 0 && (v[2] != maj || (!v[2] && v[3] != grp))) continue;
          out.add(i + 1);
        }
      return out;
    }
    Kind k = kind(kinds, tag);
    Pattern p = k != null ? k.rule : null;
    if (k != null && p == null && tag.matches("(?i)\\w+ units")) {   // Bavarian units: the rule naming the Bavarians
      String w = tag.replaceFirst("(?i)\\s+units$", "").toLowerCase(Locale.ROOT);
      p = Pattern.compile(".*\\b" + Pattern.quote(w.length() > 5 ? w.substring(0, w.length() - 2) : w) + ".*");
    }
    if (p == null) return out;
    for (int i = 0; i < en.size(); i++) if (p.matcher(en.get(i)).matches()) out.add(i + 1);
    return out;
  }

  /** The hover text's key for a tag (Victory Banner kinds: ui.ruleTag.vbMajority, vbGroup, vbPerm(Ts), vbTemp(Ts)), or
   *  null: the covered rule itself. */
  public static String tipKey(List<Kind> kinds, String tag) {
    boolean[] v = vb(tag);
    if (v != null) return v[2] ? "ui.ruleTag.vbMajority" : v[3] ? "ui.ruleTag.vbGroup" : v[1] ? (turnStart(tag) ? "ui.ruleTag.vbPermTs" : "ui.ruleTag.vbPerm") : turnStart(tag) ? "ui.ruleTag.vbTempTs" : "ui.ruleTag.vbTemp";
    Kind k = kind(kinds, tag); return k == null ? null : k.key;
  }
  /** The key of a tag's translated name ({@code ui.ruleTag.name.<slug>}); designer tags use ui.ruleTag.name.designer. */
  public static String nameKey(String tag) {
    return "ui.ruleTag.name." + tag.toLowerCase(Locale.ROOT).replace("'", "").replace("\u2019", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
  }

  /** A tag as shown: a small label at the end of its rule (or in the lead-in), a link only for the hover; never split
   *  over two lines. shownHtml is the tag's name, escaped. */
  public static String html(String tag, String shownHtml, int rule) {
    return " <a href='tag:" + rule + ":" + tag.replace("'", "&#39;") + "'><span style='white-space:nowrap'><font size=-1 color='#5a4a2a'>[" + shownHtml.replace(" ", "&nbsp;") + "]</font></span></a>";
  }

  /** Hovering a tag in the pane shows hover(tag, rule) (already wrapped); its link opens nothing. */
  public static void hover(JEditorPane ep, BiFunction<String, Integer, String> hover) {
    ep.addHyperlinkListener(e -> {
      String d = e.getDescription(); if (d == null || !d.startsWith("tag:")) return;
      if (e.getEventType() == HyperlinkEvent.EventType.ENTERED) {
        String[] p = d.split(":", 3); int rule = 0; try { rule = Integer.parseInt(p[1]); } catch (RuntimeException ignored) { }
        String t = hover.apply(p.length > 2 ? p[2] : "", rule); if (t != null) ep.setToolTipText(t);
      } else if (e.getEventType() == HyperlinkEvent.EventType.EXITED) ep.setToolTipText(null);
    });
  }

  /**
   * The Battle Notes' FAQ block (core standard; CCN UE): after the special rules, a heading and one item for each of
   * the scenario's FAQ entries, each with its author and date in italics. faqs: {author, date} per entry; text(i) the
   * entry's words (1-based, escaped); by(author, date) the "author, date" words (escaped). Empty without entries.
   */
  public static String faqHtml(String headingHtml, List<String[]> faqs, Function<Integer, String> text, BiFunction<String, String, String> by) {
    if (faqs == null || faqs.isEmpty()) return "";
    StringBuilder sb = new StringBuilder("<h3>").append(headingHtml).append("</h3><ul>");
    for (int i = 1; i <= faqs.size(); i++) {
      String[] f = faqs.get(i - 1);
      sb.append("<li>").append(text.apply(i));
      if (!f[0].isEmpty()) sb.append(" <i>(").append(by.apply(f[0], f[1])).append(")</i>");
      sb.append("</li>");
    }
    return sb.append("</ul>").toString();
  }
}
