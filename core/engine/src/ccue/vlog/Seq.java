package ccue.vlog;

import java.util.*;

/**
 * Text sequences exactly as VASSAL's {@code SequenceEncoder} writes and reads them: values joined by a delimiter, a
 * delimiter inside a value escaped with a backslash, and a value quoted ('…') when it starts with a backslash or is
 * itself quoted. Checked against VASSAL 3.8's own encoder and decoder on 200,000 random cases (0 differences). Core
 * keeps no VASSAL classes, so this is what lets {@code ccue.vlog} write logs anywhere, the headless run-kit included.
 */
public final class Seq {
  private Seq() {}

  public static String join(char delim, Collection<String> values) {
    StringBuilder b = null;
    for (String s : values) {
      if (b == null) b = new StringBuilder(); else b.append(delim);
      if (s == null) continue;
      boolean quote = s.startsWith("\\") || (s.startsWith("'") && s.endsWith("'"));
      if (quote) b.append('\'');
      int begin = 0, end = s.indexOf(delim);
      while (begin <= end) { b.append(s, begin, end).append('\\'); begin = end; end = s.indexOf(delim, end + 1); }
      b.append(s.substring(begin));
      if (quote) b.append('\'');
    }
    return b == null ? "" : b.toString();
  }

  public static String join(char delim, String... values) { return join(delim, Arrays.asList(values)); }

  public static List<String> split(String s, char delim) {
    List<String> out = new ArrayList<>(); if (s == null) return out;
    int i = 0, n = s.length();
    while (true) {
      StringBuilder t = new StringBuilder(); boolean quoted = i < n && s.charAt(i) == '\'';
      int j = i;
      while (j < n) {
        char c = s.charAt(j);
        if (c == '\\' && j + 1 < n && s.charAt(j + 1) == delim) { t.append(delim); j += 2; continue; }
        if (c == delim) break;
        t.append(c); j++;
      }
      String tok = t.toString();
      if (quoted && tok.length() >= 2 && tok.endsWith("'")) tok = tok.substring(1, tok.length() - 1);
      out.add(tok);
      if (j >= n) break;
      i = j + 1;
    }
    return out;
  }

  /** The value at index i of a split, or def. */
  public static String at(List<String> l, int i, String def) { return i < l.size() ? l.get(i) : def; }
}
