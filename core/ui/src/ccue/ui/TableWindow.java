package ccue.ui;

import ccue.table.*;
import ccue.table.TableMsg.Kind;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;

/**
 * The Table window (spec "The Table window", Mark, 22 Nov 2026): who's here on the left with their Ready ticks, the
 * armies by command on the right, the host's quick layouts, VarRobot, Start and Hand over host below, and the CiC's
 * take-over and approval when a CiC drops out. Only the host seats people and starts; a player clicks a command to ask
 * for it before the start, and during play ticks his own army's empty seats or gives up his own (granted at the end of
 * the turn). Everything goes through {@link TableHost#request}, so the window never changes the record itself.
 *
 * <p>It is a plain non-modal window; the module opens it when a game is loaded and from its menu. It holds no game
 * rules: the armies, commands and seat names are the game's {@link TableGame}.
 */
public final class TableWindow extends JDialog {
  private final TableHost host; private final TableGame game; private final Strings strings;
  private final DefaultListModel<SeatRecord.Row> people = new DefaultListModel<>();
  private final JList<SeatRecord.Row> list = new JList<>(people);
  private final JPanel armies = new JPanel(), cic = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2)), layouts = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
  private final JLabel status = new JLabel(" ");
  private final JCheckBox ready, hostPlays;
  private final JButton start, handHost, close;
  private final javax.swing.Timer timer;
  private final java.util.function.Consumer<SeatRecord> onRecord;
  private final java.util.function.Consumer<List<String>> onRefused;

  public TableWindow(Window owner, TableHost host, TableGame game, Strings strings) {
    super(owner, ModalityType.MODELESS);
    this.host = host; this.game = game; this.strings = strings;
    setName("ccue.table.window");
    setTitle(t("table.title"));
    ready = new JCheckBox(t("table.ready")); ready.setName("table.ready");
    ready.addActionListener(e -> host.request(Kind.READY, ready.isSelected() ? "1" : "0"));
    hostPlays = new JCheckBox(t("table.hostPlays"), true); hostPlays.setName("table.hostPlays");
    start = new ReadableButton(t("table.start")); start.setName("table.start"); start.addActionListener(e -> host.request(Kind.START));
    handHost = new ReadableButton(t("table.handHost")); handHost.setName("table.handHost"); handHost.addActionListener(e -> handHost());
    close = new ReadableButton(t("table.close")); close.addActionListener(e -> setVisible(false));

    list.setCellRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean foc) {
        super.getListCellRendererComponent(l, v, i, sel, foc);
        SeatRecord.Row r = (SeatRecord.Row) v; SeatRecord rec = host.record();
        StringBuilder b = new StringBuilder(r.seated() && !rec.started ? (r.ready || r.robot ? "☑ " : "☐ ") : "");
        b.append(r.name);
        List<String> notes = new ArrayList<>();
        if (rec.isHost(r.tag)) notes.add(t("table.host"));
        if (!r.robot && !host.present(r.tag)) notes.add(t("table.away"));
        if (!r.seated()) notes.add(t("table.watching"));
        if (!r.asked.isEmpty() && !rec.started) notes.add(t("table.asked", host.label(r.asked)));
        if (!notes.isEmpty()) b.append("  (").append(String.join(", ", notes)).append(')');
        setText(b.toString());
        if (!r.robot && !host.present(r.tag)) setForeground(Color.GRAY);
        return this;
      }
    });
    list.setDragEnabled(true);
    list.setTransferHandler(new TransferHandler() {
      @Override public int getSourceActions(JComponent c) { return host.isHost() ? COPY : NONE; }
      @Override protected Transferable createTransferable(JComponent c) { SeatRecord.Row r = list.getSelectedValue(); return r == null ? null : new StringSelection(r.tag); }
    });

    JPanel left = new JPanel(new BorderLayout(4, 4));
    left.setBorder(new TitledBorder(t("table.players")));
    left.add(new JScrollPane(list), BorderLayout.CENTER);
    left.add(ready, BorderLayout.SOUTH);
    left.setPreferredSize(new Dimension(260, 360));

    armies.setLayout(new GridLayout(1, 0, 8, 0));
    JPanel south = new JPanel(new BorderLayout());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
    buttons.add(handHost); buttons.add(start); buttons.add(close);
    south.add(layouts, BorderLayout.NORTH); south.add(cic, BorderLayout.CENTER); south.add(buttons, BorderLayout.SOUTH);

    JPanel content = new JPanel(new BorderLayout(8, 8));
    content.setBorder(new EmptyBorder(8, 8, 8, 8));
    content.add(status, BorderLayout.NORTH);
    content.add(left, BorderLayout.WEST);
    content.add(armies, BorderLayout.CENTER);
    content.add(south, BorderLayout.SOUTH);
    setContentPane(content);

    onRecord = r -> SwingUtilities.invokeLater(this::refresh);
    onRefused = why -> SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, t(why.get(0), why.subList(1, why.size()).toArray()), t("table.title"), JOptionPane.INFORMATION_MESSAGE));
    host.onRecord.add(onRecord); host.onRefused.add(onRefused);
    timer = new javax.swing.Timer(1000, e -> { if (isShowing()) refresh(); });
    timer.start();
    refresh();
    pack();
    setSize(Math.min(940, Math.max(getWidth(), 760)), Math.min(600, Math.max(getHeight(), 460)));   // inside the 1440x875 benchmark
    setLocationRelativeTo(owner);
  }

  /** Stop listening (the module drops the window when the game closes). */
  @Override public void dispose() { timer.stop(); host.onRecord.remove(onRecord); host.onRefused.remove(onRefused); super.dispose(); }

  private String t(String key, Object... a) { return TableStrings.t((k, x) -> strings.t(k, x), key, a); }

  /** Rebuild from the record (cheap: a few dozen components). */
  public void refresh() {
    SeatRecord rec = host.record(); boolean isHost = host.decider(); String me = host.myTag();
    SeatRecord.Row mine = rec.row(me);
    SeatRecord.Row sel = list.getSelectedValue();
    people.clear(); for (SeatRecord.Row r : rec.rows) people.addElement(r);
    if (sel != null) for (int i = 0; i < people.size(); i++) if (people.get(i).tag.equals(sel.tag)) list.setSelectedIndex(i);

    ready.setVisible(!rec.started && mine != null && mine.seated());
    ready.setSelected(mine != null && mine.ready);
    start.setVisible(isHost && !rec.started); FrontDoor.available(start, host.canStart(), null);
    List<String> why = new ArrayList<>(); for (List<String> b : host.startBlockers()) why.add(t(b.get(0), b.subList(1, b.size()).toArray()));
    start.setToolTipText(why.isEmpty() ? t("table.startTip") : String.join("; ", why));
    handHost.setVisible(isHost && !rec.offline);

    armies.removeAll();
    for (TableGame.Army a : game.armies()) armies.add(armyPanel(a, rec, isHost, mine));

    layouts.removeAll();
    if (isHost && !rec.started) {
      int humans = 0; for (SeatRecord.Row r : rec.rows) if (!r.robot) humans++;
      if (humans <= 2 && game.armies().size() == 2) layouts.add(button(t("table.youAndMe"), "table.youAndMe", e -> host.request(Kind.LAYOUT, "1", "1")));
      for (int n = 1; n <= 4; n++) { final int k = n; layouts.add(button(t("table.layout", n), "table.layout." + n, e -> host.request(Kind.LAYOUT, String.valueOf(k), hostPlays.isSelected() ? "1" : "0"))); }
      layouts.add(hostPlays);
      for (TableGame.Army a : game.armies()) {
        JToggleButton b = new ReadableButton.Toggle(t("table.robotFor", a.name), rec.row(SeatRecord.robotTag(a.id)) != null);
        b.setName("table.robot." + a.id); b.addActionListener(e -> host.request(Kind.ROBOT, a.id, b.isSelected() ? "1" : "0"));
        layouts.add(b);
      }
    }

    cic.removeAll();
    List<String> notes = new ArrayList<>();
    for (TableGame.Army a : game.armies()) {
      String w = host.waitingFor(a.id); if (w != null && rec.started) notes.add(t("table.waiting", w));
      String p = host.cicPending(a.id);
      if (p != null) {
        SeatRecord.Row pr = rec.row(p), old = host.cicRow(a.id);
        if (host.mayApproveCic(a.id)) {
          cic.add(new JLabel(t("table.approveCic", pr == null ? p : pr.name, a.name)));
          cic.add(button(t("table.approve"), "table.approve." + a.id, e -> host.request(Kind.APPROVE_CIC, a.id, "1")));
          cic.add(button(t("table.decline"), "table.decline." + a.id, e -> host.request(Kind.APPROVE_CIC, a.id, "0")));
        } else notes.add(t("table.cicPending", pr == null ? p : pr.name));
      }
      if (host.mayTakeCic(a.id)) cic.add(button(t("table.takeCic", a.name), "table.takeCic." + a.id, e -> host.request(Kind.TAKE_CIC, a.id)));
      SeatRecord.Row c = host.cicRow(a.id);
      if (rec.started && !rec.offline && c != null && c.tag.equals(me) && p == null) cic.add(button(t("table.handCards"), "table.handCards." + a.id, e -> handCards(a)));
    }
    if (isHost && host.queuedCount() > 0) notes.add(t("table.queued", host.queuedCount()));
    status.setText(notes.isEmpty() ? (rec.started || why.isEmpty() || !isHost ? " " : String.join("; ", why)) : String.join("; ", notes));

    armies.revalidate(); armies.repaint(); layouts.revalidate(); cic.revalidate(); list.repaint();
  }

  private JButton button(String text, String name, ActionListener l) { JButton b = new ReadableButton(text); b.setName(name); b.addActionListener(l); return b; }

  private JPanel armyPanel(TableGame.Army a, SeatRecord rec, boolean isHost, SeatRecord.Row mine) {
    JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(new TitledBorder(a.name + "  (" + t("table.mode." + host.mode(a.id).name().toLowerCase(Locale.ROOT)) + ")"));
    GridBagConstraints g = new GridBagConstraints(); g.gridy = 0; g.insets = new Insets(2, 4, 2, 4); g.anchor = GridBagConstraints.WEST;
    for (TableGame.Command c : a.commands) {
      String key = TableGame.key(a.id, c.id);
      SeatRecord.Row h = rec.holder(a.id, c.id);
      g.gridx = 0; g.weightx = 0; g.fill = GridBagConstraints.NONE;
      JLabel name = new JLabel(c.name); if (c.cic) name.setFont(name.getFont().deriveFont(Font.BOLD)); p.add(name, g);
      g.gridx = 1; g.weightx = 1; g.fill = GridBagConstraints.HORIZONTAL;
      JButton who = new ReadableButton(h == null ? t(c.cic ? "table.nobodyCic" : "table.nobody") : h.name);
      who.setName("table.cmd." + key);
      who.setHorizontalAlignment(SwingConstants.LEFT);
      if (h != null && h.tag.equals(host.myTag())) who.setFont(who.getFont().deriveFont(Font.BOLD));
      if (isHost) {
        who.setToolTipText(t("table.dragTip"));
        who.addActionListener(e -> choose(a, c, who));
        who.setTransferHandler(new TransferHandler() {
          @Override public boolean canImport(TransferSupport s) { return s.isDataFlavorSupported(DataFlavor.stringFlavor); }
          @Override public boolean importData(TransferSupport s) {
            try { seatOn((String) s.getTransferable().getTransferData(DataFlavor.stringFlavor), a, c); return true; } catch (Exception x) { return false; }
          }
        });
      } else if (!rec.started) {
        who.setToolTipText(t("table.askTip"));
        who.addActionListener(e -> host.request(Kind.ASK, mine != null && key.equals(mine.asked) ? "" : key));
      } else if (mine != null && a.id.equals(mine.army())) {
        if (h == mine && !c.cic) { who.setToolTipText(t("table.mineTip")); who.addActionListener(e -> host.request(Kind.GIVE_UP, key)); }
        else if (h == null) { who.setToolTipText(t("table.freeTip")); who.addActionListener(e -> host.request(Kind.TAKE, key)); }
        else FrontDoor.suppress(who, null);
      } else FrontDoor.suppress(who, null);
      p.add(who, g);
      g.gridy++;
    }
    g.gridx = 0; g.weighty = 1; p.add(Box.createGlue(), g);
    return p;
  }

  /** The host picks who holds a command (a player keeps his other commands of the same army). */
  private void choose(TableGame.Army a, TableGame.Command c, Component at) {
    JPopupMenu m = new JPopupMenu();
    m.setName("table.choose");
    SeatRecord rec = host.record();
    for (SeatRecord.Row r : rec.rows) if (!r.robot) { JMenuItem i = new JMenuItem(r.name); i.addActionListener(e -> seatOn(r.tag, a, c)); m.add(i); }
    SeatRecord.Row h = rec.holder(a.id, c.id);
    if (h != null) { m.addSeparator(); JMenuItem i = new JMenuItem(t(c.cic ? "table.nobodyCic" : "table.nobody")); i.addActionListener(e -> unseat(h, TableGame.key(a.id, c.id))); m.add(i); }
    m.show(at, 0, at.getHeight());
  }
  /** Seat a player on a command, adding it to what he holds in that army (another army's seats are dropped). */
  public void seatOn(String tag, TableGame.Army a, TableGame.Command c) {
    SeatRecord.Row r = host.record().row(tag); if (r == null || r.robot) return;
    List<String> keys = new ArrayList<>(); keys.add(tag);
    Set<String> h = new LinkedHashSet<>(); for (String k : r.holds) if (TableGame.armyOf(k).equals(a.id)) h.add(k);
    h.add(TableGame.key(a.id, c.id));
    for (TableGame.Command x : a.commands) { String k = TableGame.key(a.id, x.id); if (h.contains(k)) keys.add(k); }
    host.request(Kind.SEAT, keys.toArray(new String[0]));
  }
  private void unseat(SeatRecord.Row r, String key) {
    List<String> keys = new ArrayList<>(); keys.add(r.tag); for (String k : r.holds) if (!k.equals(key)) keys.add(k);
    host.request(Kind.SEAT, keys.toArray(new String[0]));
  }
  private void handHost() {
    List<SeatRecord.Row> to = new ArrayList<>(); for (SeatRecord.Row r : host.record().rows) if (!r.robot && !r.tag.equals(host.myTag()) && host.present(r.tag)) to.add(r);
    SeatRecord.Row r = pick(t("table.handHostTo"), to); if (r != null) host.request(Kind.HAND_HOST, r.tag);
  }
  private void handCards(TableGame.Army a) {
    List<SeatRecord.Row> to = new ArrayList<>();
    for (SeatRecord.Row r : host.record().rows) if (!r.robot && !r.tag.equals(host.myTag()) && host.present(r.tag) && (r.army() == null || r.army().equals(a.id))) to.add(r);
    SeatRecord.Row r = pick(t("table.handCardsTo", a.name), to); if (r != null) host.request(Kind.HAND_CIC, a.id, r.tag);
  }
  private SeatRecord.Row pick(String q, List<SeatRecord.Row> rows) {
    if (rows.isEmpty()) return null;
    String[] names = new String[rows.size()]; for (int i = 0; i < names.length; i++) names[i] = rows.get(i).name;
    Object c = JOptionPane.showInputDialog(this, q, t("table.title"), JOptionPane.QUESTION_MESSAGE, null, names, names[0]);
    for (int i = 0; i < names.length; i++) if (names[i].equals(c)) return rows.get(i);
    return null;
  }
}
