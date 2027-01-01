// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

import java.awt.*;
import java.util.*;
import javax.swing.*;

/**
 * The commands panel's "Turn rules off…" button (from CCN UE, Mark 17 Nov 2026; core v0.225.0). One button with three
 * states: rules on, it asks to turn them off ("Turn rules off…"; online the other player is asked first); while asked, it
 * names who ("Waiting for Anne…") and a click takes the request back; rules off, "Turn rules on…", its text pulsing slowly
 * between red and the usual colour (one fade every 1.6 s, well under three flashes a second). The mode itself is shown on
 * the battlefield ({@link RulesOff}). The label shrinks to 9 pt, then wraps (never cut). The game supplies the state and
 * the actions; the rules-off corrections themselves stay the game's.
 */
public final class RulesOffButton {
  public enum State { ON, ASKED, OFF }
  public interface Host {
    String t(String key, Object... args);
    State state();
    /** Whether this player may use it now (a game begun, a side of theirs, not over). */
    boolean usable();
    /** The player asked, while waiting. */
    String other();
    /** Ask to turn the rules off (State.ON), take the request back (ASKED), or turn them on (OFF). */
    void press(State from);
  }
  public static final long PULSE_MS = 1600;
  public static final Color RED = new Color(0xc0, 0x1e, 0x16);

  public final ReadableButton button = new ReadableButton();
  final Host h;
  boolean pulse;
  final javax.swing.Timer timer;

  public RulesOffButton(Host h) {
    this.h = h;
    button.setMargin(new Insets(2, 3, 2, 3)); button.setFocusable(false);
    timer = new javax.swing.Timer(50, e -> tick(System.currentTimeMillis()));
    button.addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { refresh(); } });
    button.addActionListener(e -> { h.press(h.state()); refresh(); });
    refresh();
  }

  /** The label for a state (no fitting). */
  public static String label(Host h, State s) {
    return s == State.OFF ? h.t("ui.rulesOff.on") : s == State.ASKED ? h.t("ui.rulesOff.waiting", h.other()) : h.t("ui.rulesOff.off");
  }
  public static String tipKey(State s) { return s == State.OFF ? "ui.rulesOff.onTip" : s == State.ASKED ? "ui.rulesOff.waitingTip" : "ui.rulesOff.offTip"; }
  /** The pulse's share of red at a time: 0..1, a cosine fade over {@link #PULSE_MS}. */
  public static double pulseAt(long ms) { return 0.5 - 0.5 * Math.cos(2 * Math.PI * (ms % PULSE_MS) / (double) PULSE_MS); }

  void tick(long now) {
    if (!pulse) { timer.stop(); return; }
    double k = pulseAt(now);
    Color base = UIManager.getColor("Button.foreground"); if (base == null) base = Color.BLACK;
    button.setForeground(new Color((int) (base.getRed() + (RED.getRed() - base.getRed()) * k), (int) (base.getGreen() + (RED.getGreen() - base.getGreen()) * k), (int) (base.getBlue() + (RED.getBlue() - base.getBlue()) * k)));
  }
  public boolean pulsing() { return pulse; }

  /** Call whenever the game's state may have changed. */
  public void refresh() {
    State s = h.state(); boolean usable = h.usable();
    button.setText(label(h, s));
    button.setToolTipText(Tip.wrap(h.t(tipKey(s))));
    button.setEnabled(usable);
    pulse = s == State.OFF && usable;
    if (pulse && !timer.isRunning()) timer.start();
    if (!pulse) { timer.stop(); button.setForeground(UIManager.getColor("Button.foreground")); }
    Font base = UIManager.getFont("Button.font"); if (base == null) base = button.getFont();
    Font f = base.deriveFont(s == State.ASKED ? Font.ITALIC : s == State.OFF ? Font.BOLD : Font.PLAIN);
    Insets bi = button.getInsets(); int room = button.getWidth() - bi.left - bi.right - 8;
    if (room > 20) while (f.getSize2D() > 9f && button.getFontMetrics(f).stringWidth(button.getText()) > room) f = f.deriveFont(f.getSize2D() - 0.5f);
    button.setFont(f);
    if (room > 20 && button.getFontMetrics(f).stringWidth(button.getText()) > room) {
      StringBuilder b = new StringBuilder("<html><center>");
      for (String l : TextFit.lines(button.getFontMetrics(f), button.getText(), room)) b.append(b.length() > 14 ? "<br>" : "").append(l.replace("&", "&amp;").replace("<", "&lt;"));
      button.setText(b.append("</center></html>").toString());
      button.revalidate();
    }
  }

  /** The words in English; games copy them into every language. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("ui.rulesOff.off", "Turn rules off…");
    m.put("ui.rulesOff.offTip", "Turn the rules off to correct the battlefield by hand (Manual): the other player is asked first.");
    m.put("ui.rulesOff.waiting", "Waiting for {0}…");
    m.put("ui.rulesOff.waitingTip", "The other player has been asked to turn the rules off. Click to take the request back.");
    m.put("ui.rulesOff.on", "Turn rules on…");
    m.put("ui.rulesOff.onTip", "The rules are off. Press to turn them back on: the battlefield is checked, then one OK, and play goes on as it stands.");
    EN = Collections.unmodifiableMap(m);
  }
}
