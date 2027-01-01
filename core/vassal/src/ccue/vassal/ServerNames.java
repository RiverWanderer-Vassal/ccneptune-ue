package ccue.vassal;

import ccue.ui.Strings;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * Player names for Turn-based games (Fair Play service 0.6.0, core RoomLink.Players; Mark, 7 Dec 2026: "discord
 * mandatory", "go with your recommendations"). A player signed in with Discord sees their games from the server on any
 * computer, invites an opponent by name and gets invitations; one who is not signed in plays with the bare game code,
 * as before. Network calls run off the event thread; dialogs on it. From the games' identical copies (core v0.236.0,
 * docs/plans/shared-services-move.md step 1); the words keep their keys ({@code ui.names.*}).
 */
public final class ServerNames {
  /** What is the game's: its words, its Turn-based games' room (ServerPlay, still the game's), the names it gives. */
  public interface Host {
    /** The package-style prefix of the game ("ccnue"): the tests' {@code <prefix>.inviteTo} property, thread names. */
    String prefix();
    Strings words();
    /** The service's army names are upper case ("FRENCH"): shown as "French". False: as the scenario names them. */
    default boolean capNames() { return true; }
    /** This computer's player secret (signed in with Discord), or null. */
    String playerSecret();
    /** A failure put in the player's words. */
    String reason(Exception e);
    /** Tell the player something failed (off the event thread too). */
    void fail(Component near, String why);
    /** A service time ("2027-01-01T10:00:00Z") as the player reads it. */
    String when(String iso);
    /** The game code to give anyone (not signed in, or "Anyone"). */
    void showCode(String id);
    /** The Turn-based games kept on this computer (not signed in). */
    void chooseLocal(Component near);
    /** Open a Turn-based game: its code, the seat, whether it was last played on another computer. */
    void open(String game, Component near, String seat, boolean elsewhere);
    /** Ask for a game code. */
    void enterCode(Component near);
    /** A short note in the module's chat. */
    default void warn(String text) { VASSAL.build.GameModule.getGameModule().warn(text); }
    default Logger log() { return Logger.getLogger(ServerNames.class.getName()); }
  }

  final Host host;
  final Strings w;
  public ServerNames(Host host) { this.host = host; this.w = host.words(); }

  /** The account's list from the last check; null when this computer is not signed in (or the service was not reached). */
  public volatile RoomLink.Players.Games last;

  /** Off the event thread: the account's list, or null when not signed in or unreachable. */
  public RoomLink.Players.Games fetch() {
    try { RoomLink.Players.Games g = RoomLink.Players.games(DiceService.url, host.playerSecret()); last = g; return g; }
    catch (DiceService.Refused r) { if (r.status == 401) last = null; host.log().log(Level.FINE, "games", r); return null; }
    catch (Exception e) { host.log().log(Level.FINE, "games", e); return null; }
  }

  String cap(String s) { return s == null || s.isEmpty() ? "" : !host.capNames() ? s : s.charAt(0) + s.substring(1).toLowerCase(); }

  // ------------------------------------------------------------ Who are you playing?

  /**
   * After a new Turn-based game's room opens: invite the opponent by name (the seat is kept for them and they get a
   * Discord note), or give the code to anyone. Not signed in: the code, as before. On the event thread.
   */
  public void whoAreYouPlaying(String id, String theirSeat, Component near) {
    new Thread(() -> {
      RoomLink.Players.Games g = fetch();
      String fixed = System.getProperty(host.prefix() + ".inviteTo");   // tests (harness/ServerPbemHarness): no question
      if (g != null && fixed != null) {
        try { String to = RoomLink.Players.invite(DiceService.url, host.playerSecret(), id, theirSeat, fixed);
          SwingUtilities.invokeLater(() -> host.warn(w.t("ui.names.invited", to))); }
        catch (Exception e) { host.log().log(Level.WARNING, "invite", e); }
        return;
      }
      SwingUtilities.invokeLater(() -> { if (g == null) host.showCode(id); else askWho(id, theirSeat, near, g.opponents, ""); });
    }, host.prefix() + "-who").start();
  }

  private void askWho(String id, String theirSeat, Component near, List<String> known, String typed) {
    JComboBox<String> who = new JComboBox<>(known.toArray(new String[0]));
    who.setEditable(true); who.setSelectedItem(typed); who.setPreferredSize(new Dimension(320, who.getPreferredSize().height));
    Object[] body = { "<html><body style='width:380px'>" + w.t("ui.names.whoAsk") + "</body></html>", who };
    String[] opts = { w.t("ui.names.invite"), w.t("ui.names.anyone") };
    int a = JOptionPane.showOptionDialog(near, body, w.t("ui.names.whoTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    Object v = who.getEditor().getItem();
    String name = v == null ? "" : v.toString().trim();
    if (a != 0 || name.isEmpty()) { host.showCode(id); return; }
    new Thread(() -> {
      try {
        String to = RoomLink.Players.invite(DiceService.url, host.playerSecret(), id, theirSeat, name);
        SwingUtilities.invokeLater(() -> host.warn(w.t("ui.names.invited", to)));
      } catch (Exception e) {
        String why = e instanceof DiceService.Refused && ((DiceService.Refused) e).status == 404 ? w.t("ui.names.notFound", name) : host.reason(e);
        SwingUtilities.invokeLater(() -> {
          JOptionPane.showMessageDialog(near, why, w.t("ui.names.whoTitle"), JOptionPane.WARNING_MESSAGE);
          askWho(id, theirSeat, near, known, name);
        });
      }
    }, host.prefix() + "-invite").start();
  }

  // ------------------------------------------------------------ the game list

  /** Turn-based games…: the account's games and invitations from the server, or (not signed in) the list on this computer. */
  public void list(Component near) {
    new Thread(() -> {
      RoomLink.Players.Games g = fetch();
      SwingUtilities.invokeLater(() -> { if (g == null) host.chooseLocal(near); else show(g, near); });
    }, host.prefix() + "-games").start();
  }

  private void show(RoomLink.Players.Games g, Component near) {
    JDialog d = new JDialog(SwingUtilities.getWindowAncestor(near), w.t("ui.names.listTitle"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel root = new JPanel(new BorderLayout(8, 8)); root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    root.add(new JLabel(w.t("ui.names.signedInAs", g.name)), BorderLayout.NORTH);
    JPanel middle = new JPanel(); middle.setLayout(new BoxLayout(middle, BoxLayout.Y_AXIS));
    // invitations received, then sent
    if (!g.invites.isEmpty()) {
      middle.add(left(new JLabel("<html><b>" + w.t("ui.names.invitesHead") + "</b></html>")));
      for (RoomLink.Players.Invite i : g.invites) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row.add(new JLabel(w.t("ui.names.inviteLine", i.who, i.scenario == null ? "?" : i.scenario, cap(i.army))));
        ccue.ui.ReadableButton yes = new ccue.ui.ReadableButton(w.t("ui.names.accept")), no = new ccue.ui.ReadableButton(w.t("ui.names.decline"));
        yes.addActionListener(e -> { d.dispose(); answer(i, true, near); });
        no.addActionListener(e -> { d.dispose(); answer(i, false, near); });
        row.add(yes); row.add(no); middle.add(left(row));
      }
    }
    for (RoomLink.Players.Invite i : g.sent) {
      JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
      row.add(new JLabel(w.t("ui.names.sentLine", i.who, i.scenario == null ? "?" : i.scenario)));
      ccue.ui.ReadableButton back = new ccue.ui.ReadableButton(w.t("ui.names.cancel"));
      back.addActionListener(e -> { d.dispose(); new Thread(() -> {
        try { RoomLink.Players.cancel(DiceService.url, host.playerSecret(), i.id); } catch (Exception ex) { host.fail(near, host.reason(ex)); }
        list(near);
      }, host.prefix() + "-invite").start(); });
      row.add(back); middle.add(left(row));
    }
    // the games
    String[] cols = { w.t("ui.names.colScenario"), w.t("ui.names.colOpponent"), w.t("ui.names.colSide"), w.t("ui.names.colWhose"), w.t("ui.names.colDue"), w.t("ui.names.colLast") };
    DefaultTableModel model = new DefaultTableModel(cols, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
    List<RoomLink.Players.Game> rows = new ArrayList<>();
    // your move first, least time left first (Mark, 8 Dec 2026); then the opponents' moves; finished games last
    List<RoomLink.Players.Game> order = new ArrayList<>(g.games);
    order.sort(java.util.Comparator.comparingInt(ServerNames::rank).thenComparing(x -> x.moveDue == null ? "~" : x.moveDue));
    for (RoomLink.Players.Game x : order) {
      if (!ccue.engine.Fair.SERVICE_MODULE.equals(x.module)) continue;
      String opp = x.opponent();
      String whose = x.ended != null ? w.t("ui.names.over") : x.awaiting == null ? w.t("ui.names.over") : x.myMove ? w.t("ui.names.yours") : w.t("ui.names.theirs");
      model.addRow(new Object[] { x.scenario, opp != null ? opp : w.t("ui.names.openSeat"), cap(x.army), whose,
          x.moveDue == null || x.ended != null ? "" : host.when(x.moveDue), x.lastAt == null ? "" : host.when(x.lastAt) });
      rows.add(x);
    }
    JTable table = new JTable(model); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); table.setFillsViewportHeight(true);
    table.setRowHeight(Math.max(table.getRowHeight(), 22));
    if (!rows.isEmpty()) table.setRowSelectionInterval(0, 0);
    JScrollPane sc = new JScrollPane(table); sc.setPreferredSize(new Dimension(760, 260));
    middle.add(sc);
    root.add(middle, BorderLayout.CENTER);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    ccue.ui.ReadableButton open = new ccue.ui.ReadableButton(w.t("ui.names.open")), code = new ccue.ui.ReadableButton(w.t("ui.names.code")),
        close = new ccue.ui.ReadableButton(w.t("ui.names.close"));
    open.setEnabled(!rows.isEmpty());
    Runnable go = () -> { int r = table.getSelectedRow(); if (r < 0) return; RoomLink.Players.Game x = rows.get(table.convertRowIndexToModel(r)); d.dispose(); host.open(x.game, near, x.seat, !x.here); };
    open.addActionListener(e -> go.run());
    table.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });
    code.addActionListener(e -> { d.dispose(); host.enterCode(near); });
    close.addActionListener(e -> d.dispose());
    buttons.add(code); buttons.add(close); buttons.add(open);
    root.add(buttons, BorderLayout.SOUTH);
    d.setContentPane(root); d.getRootPane().setDefaultButton(open); d.pack(); d.setLocationRelativeTo(near); d.setVisible(true);
  }

  private static JPanel left(java.awt.Component c) { JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); p.add(c); p.setAlignmentX(0); return p; }

  private void answer(RoomLink.Players.Invite i, boolean accept, Component near) {
    new Thread(() -> {
      try {
        RoomLink.Players.Answer a = RoomLink.Players.answer(DiceService.url, host.playerSecret(), i.id, accept);
        if (accept) SwingUtilities.invokeLater(() -> host.open(a.game, near, a.seat, false));
        else list(near);
      } catch (Exception e) { host.fail(near, host.reason(e)); }
    }, host.prefix() + "-invite").start();
  }

  // ------------------------------------------------------------ the name

  /** Change name… (in Discord notes…): the account's name, unique among players. On the event thread; done gets the new name. */
  public void rename(Component near, String current, java.util.function.Consumer<String> done) {
    Object v = JOptionPane.showInputDialog(near, w.t("ui.names.renamePrompt"), w.t("ui.names.rename"), JOptionPane.PLAIN_MESSAGE, null, null, current);
    if (v == null || v.toString().trim().isEmpty() || v.toString().trim().equals(current)) return;
    String want = v.toString().trim();
    new Thread(() -> {
      try { String n = RoomLink.Players.rename(DiceService.url, host.playerSecret(), want); SwingUtilities.invokeLater(() -> done.accept(n)); }
      catch (DiceService.Refused r) { host.fail(near, r.status == 409 ? w.t("ui.names.nameTaken", want) : r.status == 400 ? w.t("ui.names.nameBad") : r.getMessage()); }
      catch (Exception e) { host.fail(near, host.reason(e)); }
    }, host.prefix() + "-name").start();
  }
  /** 0: this player's move; 1: the opponent's; 2: over. */
  public static int rank(RoomLink.Players.Game x) { return x.ended != null || x.awaiting == null ? 2 : x.myMove ? 0 : 1; }

}
