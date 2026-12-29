package ccue.vassal;

import ccue.ui.FrontDoor;
import ccue.ui.ReadableButton;
import ccue.ui.Tip;
import java.awt.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.configure.Configurer;

/**
 * What I've changed (core standard; Mark, 26 Nov 2026, CCN: "there are an awful lot of display options. I need some way
 * to wrangle them"): every saved setting of the module that is not at its default, with where it is, what it is now,
 * what the default is, a Reset for each and Reset all. Opened from the Display menu and from the top of the module's
 * display settings ({@link Row}). The defaults are the game's own (its "Restore default settings" list); Vassal's own
 * settings are never touched. From CCN UE ({@code ccnue.vassal.ChangedSettings}) in core v0.128.0.
 *
 * A setting is a (Configurer, default value) pair; {@code apply} are the game's runnables that put the saved settings
 * into effect after a reset.
 */
public final class ChangedSettings {
  private ChangedSettings() {}

  /** What the game supplies: its words and where each setting is. */
  public interface Host {
    /** The text for key in the player's language, or null for core's English ({@link #EN}). */
    String text(String key, Object... args);
    /** The group a setting is listed under ("Look", "Combat"), by its preference key. */
    String where(String key);
    /** A setting's name as the player sees it (null: Vassal's name for it). */
    default String name(Configurer c) { return null; }
    /** The preference key of the Row and of the headings (the game's prefix, "ccnue."). */
    default String prefix() { return "ccue."; }
  }

  /** The English words (the game's `ui.changed.*` keys; copy them into every language). */
  public static final Map<String, String> EN = new LinkedHashMap<>();
  static {
    String[][] w = {
      { "ui.changed.menu", "What I've changed…" },
      { "ui.changed.menuTip", "The settings you have changed from the module's defaults, each with a Reset" },
      { "ui.changed.title", "What I've changed" },
      { "ui.changed.intro", "Your saved settings that are not at the module's defaults. Reset puts one back, Reset all puts them all back. Ticks changed from the Display menu during a game last for that game only and are not listed here." },
      { "ui.changed.none", "Every setting is at its default." },
      { "ui.changed.where", "Where" }, { "ui.changed.setting", "Setting" }, { "ui.changed.now", "Now" }, { "ui.changed.default", "Default" },
      { "ui.changed.reset", "Reset" }, { "ui.changed.resetAll", "Reset all" }, { "ui.changed.close", "Close" },
      { "ui.changed.on", "On" }, { "ui.changed.off", "Off" },
      { "ui.changed.count", "{0,choice,0#0 settings changed|1#1 setting changed|1<{0} settings changed}" },
    };
    for (String[] p : w) EN.put(p[0], p[1]);
  }
  static String t(Host h, String key, Object... args) {
    String s = h == null ? null : h.text(key, args);
    if (s != null && !s.equals(key)) return s;
    String p = EN.get(key);
    return p == null ? key : MessageFormat.format(p, args);
  }

  /** A setting's name as the player sees it. */
  public static String name(Host h, Configurer c) {
    String n = h == null ? null : h.name(c);
    if (n != null) return n;
    n = c.getName();
    return n == null || n.trim().isEmpty() ? c.getKey() : n.trim().replaceAll(":$", "");
  }
  static String shown(Host h, Object v) {
    if (v == null) return "";
    String s = String.valueOf(v);
    if ("true".equalsIgnoreCase(s)) return t(h, "ui.changed.on");
    if ("false".equalsIgnoreCase(s)) return t(h, "ui.changed.off");
    return s;
  }
  static boolean differs(Configurer c, Object def) {
    String now = c.getValueString();
    return now != null && def != null && !now.equals(String.valueOf(def));
  }
  /** The settings away from their default, as (configurer, default) pairs. */
  public static List<Object[]> changed(List<Object[]> restorable) {
    List<Object[]> l = new ArrayList<>();
    for (Object[] d : restorable) if (d[0] instanceof Configurer && differs((Configurer) d[0], d[1])) l.add(d);
    return l;
  }
  /** Puts these settings back to their defaults, applies them and saves the preferences. */
  public static void reset(GameModule gm, List<Object[]> which, List<Runnable> apply) {
    for (Object[] d : which) ((Configurer) d[0]).setValue(d[1]);
    for (Runnable r : apply) try { r.run(); } catch (RuntimeException e) { }
    try { if (gm != null) gm.getPrefs().save(); } catch (Exception e) { }
  }

  static JDialog open;
  /**
   * Opens the window, over {@code from}'s window when that is a dialog (the Settings window): Vassal's Settings window
   * is modal, so a window owned by the player window opened behind it and took no clicks (Mark, 22 Dec 2026). A child
   * of the Settings window is not blocked by it.
   */
  public static void show(GameModule gm, Host h, List<Object[]> restorable, List<Runnable> apply, Component from) {
    if (GraphicsEnvironment.isHeadless()) return;
    Window over = from == null ? null : SwingUtilities.getWindowAncestor(from);
    Window owner = over instanceof Dialog ? over : gm == null ? null : gm.getPlayerWindow();
    if (open != null) {
      if (open.getOwner() == owner) { open.toFront(); return; }
      open.dispose(); open = null;   // open over another window, which the Settings window now blocks: open it afresh here
    }
    JDialog d = new JDialog(owner, t(h, "ui.changed.title"), Dialog.ModalityType.MODELESS);
    JPanel list = new JPanel(new GridBagLayout());
    JLabel intro = new JLabel("<html><div style='width:560px'>" + t(h, "ui.changed.intro") + "</div></html>");
    intro.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
    JButton all = new ReadableButton(t(h, "ui.changed.resetAll")), close = new ReadableButton(t(h, "ui.changed.close"));
    Runnable[] fill = new Runnable[1];
    fill[0] = () -> {
      list.removeAll();
      List<Object[]> ch = changed(restorable);
      GridBagConstraints g = new GridBagConstraints(); g.gridy = 0; g.insets = new Insets(3, 6, 3, 6); g.anchor = GridBagConstraints.WEST;
      if (ch.isEmpty()) { g.gridx = 0; list.add(new JLabel(t(h, "ui.changed.none")), g); }
      else {
        String[] head = { t(h, "ui.changed.where"), t(h, "ui.changed.setting"), t(h, "ui.changed.now"), t(h, "ui.changed.default"), "" };
        for (int i = 0; i < head.length; i++) { JLabel hd = new JLabel(head[i]); hd.setFont(hd.getFont().deriveFont(Font.BOLD)); g.gridx = i; list.add(hd, g); }
        for (Object[] row : ch) {
          Configurer c = (Configurer) row[0]; g.gridy++;
          g.gridx = 0; list.add(new JLabel(h == null ? "" : h.where(c.getKey())), g);
          g.gridx = 1; g.weightx = 1; list.add(new JLabel("<html><div style='width:300px'>" + name(h, c) + "</div></html>"), g); g.weightx = 0;
          g.gridx = 2; list.add(new JLabel(shown(h, c.getValueString())), g);
          g.gridx = 3; list.add(new JLabel(shown(h, row[1])), g);
          JButton r = new ReadableButton(t(h, "ui.changed.reset"));
          r.addActionListener(e -> { List<Object[]> one = new ArrayList<>(); one.add(row); reset(gm, one, apply); fill[0].run(); });
          g.gridx = 4; list.add(r, g);
        }
      }
      g.gridy++; g.gridx = 0; g.weighty = 1; list.add(Box.createVerticalGlue(), g);
      FrontDoor.available(all, !ch.isEmpty(), null);
      list.revalidate(); list.repaint();
    };
    fill[0].run();
    all.addActionListener(e -> { reset(gm, changed(restorable), apply); fill[0].run(); });
    close.addActionListener(e -> d.dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(all); buttons.add(close);
    JScrollPane sp = new JScrollPane(list); sp.setBorder(BorderFactory.createEmptyBorder()); sp.getVerticalScrollBar().setUnitIncrement(16);
    d.getContentPane().add(intro, BorderLayout.NORTH); d.getContentPane().add(sp, BorderLayout.CENTER); d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.setSize(820, 520); d.setLocationRelativeTo(owner);
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { open = null; } });
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    open = d; d.setVisible(true); d.toFront();
  }

  /** A group's heading on the module's display settings tab. */
  public static class Heading extends Configurer {
    final JLabel l;
    public Heading(String prefix, String text) {
      super(prefix + "heading." + text, "");
      l = new JLabel(text); l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() + 1f));
      l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0), BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(150, 150, 150))));
    }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return l; }
  }

  /** What I've changed, at the top of the display settings: the button and how many settings are away from their default. */
  public static class Row extends Configurer {
    final JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    final JLabel count = new JLabel();
    final List<Object[]> restorable; final Host h;
    public Row(GameModule gm, Host h, List<Object[]> restorable, List<Runnable> apply) {
      super(h.prefix() + "CHANGED_SETTINGS", "");
      this.restorable = restorable; this.h = h;
      JButton b = new ReadableButton(t(h, "ui.changed.menu")); b.setToolTipText(Tip.wrap(t(h, "ui.changed.menuTip")));
      b.addActionListener(e -> show(gm, h, restorable, apply, b));
      p.setOpaque(false); p.add(b); p.add(count);
      p.addHierarchyListener(e -> { if (p.isShowing()) recount(); });
    }
    public void recount() { count.setText(t(h, "ui.changed.count", changed(restorable).size())); }
    public String countText() { recount(); return count.getText(); }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return p; }
  }
}
