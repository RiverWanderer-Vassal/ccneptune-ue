package ccue.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.*;

/**
 * A filter chosen from a long, grouped list (the scenario browser's special rule types; Mark, 23 Nov 2026: "might be a
 * long list, so nested menu may be needed"): a button naming the filter in force, opening a menu of "Any", then one
 * submenu per group, each starting with "Any rule of the group (n)" and then its entries with their counts, alphabetical;
 * a group with more than {@link #MAX} entries is split again into alphabetical runs ("A – F") so no menu outgrows the
 * screen. The value chosen is "" (any), "cat:GROUP" (any of a group) or an entry's key.
 *
 * Lifted from CCA UE 0.1.154 in core v0.58.0; filled by {@link RuleIndex}.
 */
public final class NestedFilterMenu {
  private NestedFilterMenu() { }
  public static final int MAX = 22;

  /**
   * @param groups   group key to (entry key to count), in display order
   * @param group    a group's name
   * @param entry    an entry's name
   * @param any      the "Any" item's text
   * @param anyOf    "Any rule of the group" text for a group's name
   * @param onPick   receives "", "cat:GROUP" or an entry key
   */
  public static JPopupMenu build(Map<String, ? extends Map<String, Integer>> groups, Function<String, String> group, Function<String, String> entry,
      String any, Function<String, String> anyOf, String current, Consumer<String> onPick) {
    JPopupMenu m = new JPopupMenu();
    JMenuItem a = item(any, current == null || current.isEmpty()); a.addActionListener(e -> onPick.accept("")); m.add(a);
    m.addSeparator();
    for (Map.Entry<String, ? extends Map<String, Integer>> g : groups.entrySet()) {
      String gk = g.getKey(); int total = 0; for (int n : g.getValue().values()) total += n;
      boolean inGroup = current != null && (current.equals("cat:" + gk) || g.getValue().containsKey(current));
      JMenu sub = new JMenu(group.apply(gk) + "  (" + g.getValue().size() + ")");
      if (inGroup) sub.setFont(sub.getFont().deriveFont(Font.BOLD));
      JMenuItem all = item(anyOf.apply(group.apply(gk)), ("cat:" + gk).equals(current)); all.addActionListener(e -> onPick.accept("cat:" + gk));
      sub.add(all); sub.addSeparator();
      List<String> keys = new ArrayList<>(g.getValue().keySet());
      java.text.Collator col = java.text.Collator.getInstance();
      keys.sort((x, y) -> col.compare(entry.apply(x), entry.apply(y)));
      if (keys.size() <= MAX) for (String k : keys) sub.add(entryItem(k, g.getValue().get(k), entry, current, onPick));
      else {   // alphabetical runs of at most MAX, named by their first and last letters
        for (int i = 0; i < keys.size(); i += MAX) {
          List<String> run = keys.subList(i, Math.min(keys.size(), i + MAX));
          String from = first(entry.apply(run.get(0))), to = first(entry.apply(run.get(run.size() - 1)));
          JMenu r = new JMenu(from.equals(to) ? from : from + " – " + to);
          if (run.contains(current)) r.setFont(r.getFont().deriveFont(Font.BOLD));
          for (String k : run) r.add(entryItem(k, g.getValue().get(k), entry, current, onPick));
          sub.add(r);
        }
      }
      m.add(sub);
    }
    return m;
  }
  static String first(String s) { return s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase(Locale.ROOT); }
  static JMenuItem entryItem(String k, int n, Function<String, String> entry, String current, Consumer<String> onPick) {
    JMenuItem it = item(entry.apply(k) + "  (" + n + ")", k.equals(current)); it.addActionListener(e -> onPick.accept(k)); return it;
  }
  static JMenuItem item(String t, boolean on) {
    JMenuItem it = new JCheckBoxMenuItem(t, on); return it;
  }
}
