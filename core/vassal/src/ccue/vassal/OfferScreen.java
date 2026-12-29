package ccue.vassal;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Offer screen (core standard "Offer and Join"; CCN UE, Mark, 28 Dec 2026: "Build Offer and Join … for v4
 * generally"; "how to deselect offering?"): the battle on the board goes up on every ticked channel that can play it;
 * the first opponent to arrive takes it and the others are withdrawn. Each channel has a tick box, remembered between
 * sessions by the host; unticking one withdraws just that channel, Withdraw offer withdraws them all. Words from the
 * game: {@code ui.offer.title}, {@code .intro} ({0} the battle), {@code .withdraw}, {@code .opening}, {@code .open} ({0}
 * the invitation), {@code .withdrawn}, {@code .failed} ({0} why), {@code .taken}, {@code .takenBy} ({0} who),
 * {@code .takenNote} ({0} the channel), {@code .close}, {@code .nothing}, {@code .waiting}.
 */
public class OfferScreen<S> {
  /** What the game supplies. */
  public interface Host<S> {
    String t(String key, Object... args);
    /** The battle's name, for the intro. */
    String name(S sc);
    /** The channels the player has unticked, by id. */
    Set<String> off();
    void setOff(Set<String> off);
  }

  public final S sc; public final int side;
  public final Host<S> host;
  public final JDialog win;
  public final JLabel status = new JLabel(" ");
  public final Map<OfferChannel<S>, JCheckBox> ticks = new LinkedHashMap<>();
  public final Map<OfferChannel<S>, JLabel> states = new LinkedHashMap<>();
  public final Set<OfferChannel<S>> live = new HashSet<>();
  public OfferChannel<S> taken;
  public final JButton withdraw;

  public OfferScreen(Component owner, S sc, int side, List<? extends OfferChannel<S>> channels, Host<S> host) {
    this.sc = sc; this.side = side; this.host = host;
    withdraw = new ccue.ui.ReadableButton(host.t("ui.offer.withdraw"));
    Window w = owner instanceof Window ? (Window) owner : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
    win = new JDialog(w, host.t("ui.offer.title"), Dialog.ModalityType.MODELESS);
    JPanel c = new JPanel(new BorderLayout(0, 10)); c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    c.add(new JLabel("<html><body style='width:420px'>" + host.t("ui.offer.intro", host.name(sc)) + "</body></html>"), BorderLayout.NORTH);
    JPanel rows = new JPanel(new GridBagLayout());
    GridBagConstraints g = new GridBagConstraints(); g.insets = new Insets(3, 2, 3, 8); g.anchor = GridBagConstraints.WEST;
    Set<String> off = host.off(); int y = 0;
    for (OfferChannel<S> ch : channels) {
      if (!ch.canPlay(sc, side)) continue;
      JCheckBox t = new JCheckBox(ch.name(), !off.contains(ch.id())); t.setOpaque(false);
      JLabel st = new JLabel(" ");
      t.addActionListener(e -> {
        Set<String> o = new HashSet<>(host.off()); if (t.isSelected()) o.remove(ch.id()); else o.add(ch.id()); host.setOff(o);
        if (taken != null) return;
        if (t.isSelected()) put(ch); else pull(ch);
      });
      ticks.put(ch, t); states.put(ch, st);
      g.gridy = y++; g.gridx = 0; rows.add(t, g); g.gridx = 1; g.weightx = 1; rows.add(st, g); g.weightx = 0;
    }
    c.add(rows, BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(0, 6));
    south.add(status, BorderLayout.NORTH);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); b.add(withdraw); south.add(b, BorderLayout.SOUTH);
    c.add(south, BorderLayout.SOUTH);
    withdraw.addActionListener(e -> withdrawAll());
    win.setContentPane(c); win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { if (taken == null) withdrawAll(); else win.dispose(); } });
    win.pack(); win.setLocationRelativeTo(w);
  }

  /** Shows the screen and puts the offer up on every ticked channel; false (nothing shown) when no channel can play. */
  public boolean start() {
    if (ticks.isEmpty()) return false;
    win.setVisible(true);
    for (Map.Entry<OfferChannel<S>, JCheckBox> e : ticks.entrySet()) if (e.getValue().isSelected()) put(e.getKey());
    sum();
    return true;
  }

  public void put(OfferChannel<S> ch) {
    if (live.contains(ch)) return;
    live.add(ch); states.get(ch).setText(host.t("ui.offer.opening"));
    ch.offer(sc, side, new OfferChannel.Listener() {
      @Override public void opened(OfferChannel.Invitation inv) { later(() -> { if (live.contains(ch)) states.get(ch).setText(host.t("ui.offer.open", inv.text)); }); }
      @Override public void seated(String who) { later(() -> arrived(ch, who)); }
      @Override public void begun() { later(() -> { if (ch == taken) win.dispose(); }); }
      @Override public void failed(String why) { later(() -> { live.remove(ch); if (ch == taken) { taken = null; status.setText(why == null ? " " : why); }
        states.get(ch).setText(why == null ? host.t("ui.offer.withdrawn") : host.t("ui.offer.failed", why)); sum(); }); }
    });
    sum();
  }
  public void pull(OfferChannel<S> ch) {
    if (!live.remove(ch)) return;
    ch.withdraw(); states.get(ch).setText(host.t("ui.offer.withdrawn")); sum();
  }
  /** The first opponent to arrive takes the battle: every other channel is withdrawn. */
  public void arrived(OfferChannel<S> ch, String who) {
    if (taken != null || !live.contains(ch)) return;
    taken = ch;
    for (OfferChannel<S> o : new ArrayList<>(live)) if (o != ch && live.remove(o)) { o.lost(); states.get(o).setText(host.t("ui.offer.withdrawn")); }
    ch.chosen();
    for (JCheckBox t : ticks.values()) t.setEnabled(false);
    states.get(ch).setText(who == null || who.isEmpty() ? host.t("ui.offer.taken") : host.t("ui.offer.takenBy", who));
    status.setText(host.t("ui.offer.takenNote", ch.name()));
    withdraw.setText(host.t("ui.offer.close"));
  }
  public void withdrawAll() {
    if (taken != null) { win.dispose(); return; }
    for (OfferChannel<S> o : new ArrayList<>(live)) pull(o);
    win.dispose();
  }
  void sum() { if (taken == null) status.setText(live.isEmpty() ? host.t("ui.offer.nothing") : host.t("ui.offer.waiting")); }
  static void later(Runnable r) { SwingUtilities.invokeLater(r); }
}
