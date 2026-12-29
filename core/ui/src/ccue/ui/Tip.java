package ccue.ui;

import java.util.*;

/**
 * Tooltips wrapped into balanced lines (Mark, 4 Nov 2026: two lines rather than one long one). Short tips stay as
 * they are; longer ones are split at spaces into lines of about equal length, two for most tips, more only for long
 * ones. Tips that are already HTML with their own layout are left alone.
 */
public final class Tip {
  private Tip() {}
  static final int ONE_LINE = 60, MAX_LINE = 75;
  public static String wrap(String s) {
    if (s == null || s.isEmpty()) return s;
    String body = s;
    if (body.regionMatches(true, 0, "<html>", 0, 6)) {
      body = body.substring(6).replaceAll("(?i)</html>\\s*$", "");
      if (body.matches("(?is).*<(br|p|table|div|ul|hr)\\b.*")) return s;   // its own layout
    } else body = body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    String plain = body.replaceAll("<[^>]*>", "");
    if (plain.length() <= ONE_LINE) return s;
    int lines = Math.max(2, (plain.length() + MAX_LINE - 1) / MAX_LINE);
    // balanced: break at the space nearest each 1/n of the visible text (tags are kept, never split)
    List<String> words = new ArrayList<>(Arrays.asList(body.trim().split("\\s+")));
    int total = plain.length(), done = 0, line = 1;
    StringBuilder out = new StringBuilder("<html>"), cur = new StringBuilder();
    for (String w : words) {
      int wl = w.replaceAll("<[^>]*>", "").length();
      int target = total * line / lines;
      if (cur.length() > 0 && line < lines && done + wl / 2.0 > target) { out.append(cur).append("<br>"); cur.setLength(0); line++; }
      if (cur.length() > 0) { cur.append(' '); done++; }
      cur.append(w); done += wl;
    }
    return out.append(cur).append("</html>").toString();
  }

  /** A tip as plain text: no HTML tags, entities read back ("&amp;" is "&"); lines joined with spaces. */
  public static String plain(String s) {
    if (s == null || !s.regionMatches(true, 0, "<html>", 0, 6)) return s;
    String t = s.replaceAll("(?i)<br\\s*/?>|</p>|</li>", " ").replaceAll("<[^>]*>", "")
      .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace("&#160;", " ").replace("&amp;", "&");
    return t.replaceAll("\\s+", " ").trim();
  }
  /** On a Mac, Vassal's menus sit in the Mac's own menu bar, whose tooltips are drawn by macOS and show HTML as text
   *  (Mark, 2 Dec 2026: "bad text formatting (html)"); macOS wraps them itself. */
  public static boolean nativeMenuBar() {
    return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac") && !"false".equals(System.getProperty("apple.laf.useScreenMenuBar"));
  }
  /** Every tooltip in a menu bar as plain text when the Mac's menu bar shows it (menus and their submenus, as they are now). */
  public static void plainMenuTips(javax.swing.JMenuBar mb) {
    if (mb == null || !nativeMenuBar()) return;
    for (int i = 0; i < mb.getMenuCount(); i++) plainTips(mb.getMenu(i));
  }
  static void plainTips(javax.swing.JMenuItem m) {
    if (m == null) return;
    String t = m.getToolTipText(); if (t != null && t.regionMatches(true, 0, "<html>", 0, 6)) m.setToolTipText(plain(t));
    if (m instanceof javax.swing.JMenu) { javax.swing.JMenu j = (javax.swing.JMenu) m; for (int i = 0; i < j.getItemCount(); i++) plainTips(j.getItem(i)); }
  }
}
