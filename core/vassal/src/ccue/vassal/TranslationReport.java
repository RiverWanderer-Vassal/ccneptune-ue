package ccue.vassal;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * A wrong translation, reported from Feedback… or Report an issue… (Mark, 20 Dec 2026: "the feedback and bug report
 * categories should probably have a section for translation - to show the defective sentence or phrase and it's
 * suggested replacement - automation should verify the proposed translation in these cases").
 *
 * The player gives the words as the module shows them and the words they suggest; the module adds the language. The
 * issue's body carries them in a fixed layout ({@link #block}) that the tracker's check reads (vassal-module-issues
 * {@code .github/workflows/translation-check.yml}): it finds the module text the words come from, and checks that the
 * suggestion keeps its placeholders ({0}), markup and line breaks. Nothing new is needed on the relay: the block is the
 * feedback's or request's text.
 */
public final class TranslationReport {
  private TranslationReport() { }

  /** The marker the tracker's check looks for (an HTML comment: not shown on the issue). */
  public static final String MARK = "<!-- ccue-translation v1 -->";

  /** The language the module is showing (Vassal's language setting), e.g. "de". */
  public static String language() {
    try { Locale l = VASSAL.i18n.Resources.getLocale(); if (l != null && !l.getLanguage().isEmpty()) return l.getLanguage(); }
    catch (RuntimeException | LinkageError ignored) { }
    return Locale.getDefault().getLanguage();
  }

  /** The issue text: the language, the words shown, the words suggested and any note, in the layout the check reads. */
  public static String block(String lang, String shown, String suggested, String note) {
    StringBuilder b = new StringBuilder(MARK).append('\n');
    b.append("**Language:** ").append(lang).append(" (").append(new Locale(lang).getDisplayLanguage(Locale.ENGLISH)).append(")\n\n");
    b.append("**Shown now:**\n").append(fence(shown)).append('\n');
    b.append("**Suggested:**\n").append(fence(suggested)).append('\n');
    if (note != null && !note.trim().isEmpty()) b.append("**Note:**\n\n").append(note.trim()).append('\n');
    return b.toString();
  }
  /** A text block that the words cannot close (a longer fence than any run of backticks in them). */
  static String fence(String s) {
    String t = s == null ? "" : s.trim().replace("\r\n", "\n");
    int run = 0, max = 0; for (char ch : t.toCharArray()) { run = ch == '`' ? run + 1 : 0; max = Math.max(max, run); }
    String f = "```" + "`".repeat(Math.max(0, max - 2));
    return f + "text\n" + t + "\n" + f + "\n";
  }
  /** "de: first words of the shown text" for the issue's title. */
  public static String titlePart(String lang, String shown) {
    String s = shown == null ? "" : shown.trim().replaceAll("\\s+", " ");
    return lang + ": \u201c" + (s.length() > 60 ? s.substring(0, 59) + "\u2026" : s) + "\u201d";
  }

  /** The two boxes (shown now, suggested) with their labels, for a dialog; words through the game's strings. */
  public static final class Boxes {
    public final JPanel panel = new JPanel(new GridBagLayout());
    public final JTextArea shown = area(), suggested = area();
    public Boxes(Function<String, String> t, String lang) {
      panel.setOpaque(false);
      GridBagConstraints c = new GridBagConstraints();
      c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1; c.insets = new Insets(0, 0, 4, 0);
      panel.add(new JLabel("<html><div style='width:400px'>" + t.apply("ui.translate.intro") + " <b>" + new Locale(lang).getDisplayLanguage(new Locale(lang)) + "</b></div></html>"), c);
      c.gridy++; panel.add(new JLabel(t.apply("ui.translate.shown")), c);
      c.gridy++; panel.add(new JScrollPane(shown), c);
      c.gridy++; c.insets = new Insets(6, 0, 4, 0); panel.add(new JLabel(t.apply("ui.translate.suggested")), c);
      c.gridy++; c.insets = new Insets(0, 0, 4, 0); panel.add(new JScrollPane(suggested), c);
    }
    static JTextArea area() { JTextArea a = new JTextArea(3, 40); a.setLineWrap(true); a.setWrapStyleWord(true); return a; }
    public boolean filled() { return !shown.getText().trim().isEmpty() && !suggested.getText().trim().isEmpty(); }
  }

  /** English for the keys (each game translates them in its strings). */
  public static final String[][] EN = {
    { "ui.translate.intro", "Copy the words exactly as the module shows them, then write how they should read. Language:" },
    { "ui.translate.shown", "The words shown now:" },
    { "ui.translate.suggested", "How they should read:" },
    { "ui.translate.needBoth", "Please fill in both: the words shown now, and how they should read." },
    { "ui.translate.note", "Anything else (optional):" },
  };
}
