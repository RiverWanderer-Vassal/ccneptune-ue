package ccue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * The Dice record (docs/standards.md, "Dice record"; from CCN UE 0.1.199, Mark, 20 Nov 2026: "players will need an actual
 * reference to what the roll was for. an action number... ok but how does that map (easily and visibly) to the game /
 * battle log?"). One row for every action that rolled dice or drew cards: the Fair Play roll's number (as the battle log
 * shows it after the padlock, and the service's own page lists it), the action's index (as the battle log shows it), the
 * side, what it was for (its battle log lines) and how it was secured. Numbers used by actions later undone show as a row
 * of their own ({@link #withGaps}), so a gap on the service's page is explained. Clicking a row shows its line in the
 * battle log; the service's page is one button away.
 * <p>The game supplies the rows (from its history and log) and the two callbacks; the words are the game's, under the
 * keys {@code ui.dice.title, colRoll, colAction, colSide, colWhat, colStatus, stService, stServiceAgain, stBoth, stLocal,
 * stUndone, undone, undoneMany, help, service, serviceTip, close}. No game types.
 */
public final class DiceRecord {
  private DiceRecord() { }

  /** How a row's roll was secured. */
  public enum Status { SERVICE, SERVICE_AGAIN, BOTH, LOCAL, UNDONE }

  /** One row: an action that rolled or drew (line: its first battle log line, or -1), or a run of numbers n..n2 used by
   *  undone actions ({@link Status#UNDONE}). */
  public static final class Row {
    public final int n, n2, line; public final Status status; public final String side, index, what;
    public Row(int n, int n2, int line, Status status, String side, String index, String what) {
      this.n = n; this.n2 = n2; this.line = line; this.status = status; this.side = side == null ? "" : side; this.index = index == null ? "" : index; this.what = what == null ? "" : what;
    }
    boolean same(Row o) { return o != null && n == o.n && n2 == o.n2 && status == o.status && index.equals(o.index) && line == o.line; }
  }

  /**
   * The actions' rows (in play order, service-secured ones with their number, others 0) with a row put in for each run of
   * service numbers skipped (used by actions later undone), and the first action after such a run marked
   * {@link Status#SERVICE_AGAIN}.
   */
  public static List<Row> withGaps(List<Row> actions, Strings t) {
    List<Row> out = new ArrayList<>();
    int last = 0;
    for (Row r : actions) {
      int n = r.status == Status.SERVICE || r.status == Status.SERVICE_AGAIN ? r.n : 0;
      boolean again = n > last + 1 && last > 0;
      if (again) out.add(new Row(last + 1, n - 1, -1, Status.UNDONE, "", "", t.t(n - 1 > last + 1 ? "ui.dice.undoneMany" : "ui.dice.undone")));
      if (n > 0) last = n;
      out.add(again ? new Row(r.n, r.n2, r.line, Status.SERVICE_AGAIN, r.side, r.index, r.what) : r);
    }
    return out;
  }

  /** The row's "Secured" text. */
  public static String status(Row r, Strings t) {
    switch (r.status) {
      case UNDONE: return t.t("ui.dice.stUndone");
      case SERVICE: return t.t("ui.dice.stService");
      case SERVICE_AGAIN: return t.t("ui.dice.stServiceAgain");
      case BOTH: return t.t("ui.dice.stBoth");
      default: return t.t("ui.dice.stLocal");
    }
  }

  static final class Model extends AbstractTableModel {
    List<Row> rows = new ArrayList<>();
    final Strings t; final String[] cols;
    Model(Strings t) { this.t = t; cols = new String[] { t.t("ui.dice.colRoll"), t.t("ui.dice.colAction"), t.t("ui.dice.colSide"), t.t("ui.dice.colWhat"), t.t("ui.dice.colStatus") }; }
    @Override public int getRowCount() { return rows.size(); }
    @Override public int getColumnCount() { return cols.length; }
    @Override public String getColumnName(int c) { return cols[c]; }
    @Override public Object getValueAt(int r, int c) {
      Row x = rows.get(r);
      switch (c) {
        case 0: return x.n <= 0 ? "" : x.n2 > x.n ? x.n + "–" + x.n2 : String.valueOf(x.n);
        case 1: return x.index.isEmpty() ? "" : "[" + x.index + "]";
        case 2: return x.side;
        case 3: return x.what;
        default: return status(x, t);
      }
    }
  }

  /** The text colours: undone rows faded, unsecured rows amber, the rest black. */
  static final Color FADED = new Color(0x9a8f7a), AMBER = new Color(0x9a4a00);

  /**
   * Opens the record (or brings the open one to the front, brought up to date), one window under {@code key}
   * ({@link OneWindow}). {@code showLine} shows a battle log line (a row's {@code line}); {@code servicePage}, when not
   * null, is the "Service's page…" button.
   */
  public static void open(Window owner, String key, Strings t, Supplier<List<Row>> rows, IntConsumer showLine, Runnable servicePage) {
    if (OneWindow.front(key)) { refresh(key, rows); return; }
    JDialog d = new JDialog(owner, t.t("ui.dice.title"), Dialog.ModalityType.MODELESS);
    Model m = new Model(t); m.rows = rows.get();
    JTable tb = new JTable(m);
    tb.setFillsViewportHeight(true); tb.setRowHeight(22); tb.setAutoCreateRowSorter(false);
    tb.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    int[] w = { 60, 90, 90, 600, 260 };
    for (int i = 0; i < w.length; i++) tb.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
    tb.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
      @Override public Component getTableCellRendererComponent(JTable t0, Object v, boolean sel, boolean foc, int row, int col) {
        Component c = super.getTableCellRendererComponent(t0, v, sel, false, row, col);
        Row x = m.rows.get(row);
        if (!sel) c.setForeground(x.status == Status.UNDONE ? FADED : x.status == Status.LOCAL ? AMBER : Color.BLACK);
        setFont(getFont().deriveFont(col == 0 ? Font.BOLD : x.status == Status.UNDONE ? Font.ITALIC : Font.PLAIN));
        setToolTipText(col == 3 && v != null && !v.toString().isEmpty() ? "<html><body style='width:420px'>" + esc(v.toString()) + "</body></html>" : null);
        return c;
      }
    });
    Clicks.on(tb, e -> {
      int row = tb.rowAtPoint(e.getPoint());
      if (row >= 0 && row < m.rows.size() && m.rows.get(row).line >= 0 && showLine != null) showLine.accept(m.rows.get(row).line);
    });
    JPanel south = new JPanel(new BorderLayout(8, 0));
    south.setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
    south.add(new JLabel("<html>" + t.t("ui.dice.help") + "</html>"), BorderLayout.CENTER);
    JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    if (servicePage != null) {
      JButton svc = new ReadableButton(t.t("ui.dice.service")); svc.setToolTipText(FrontDoor.wrap(t.t("ui.dice.serviceTip")));
      svc.addActionListener(e -> servicePage.run()); btns.add(svc);
    }
    JButton close = new ReadableButton(t.t("ui.dice.close")); close.addActionListener(e -> d.dispose()); btns.add(close);
    south.add(btns, BorderLayout.EAST);
    JPanel root = new JPanel(new BorderLayout());
    root.add(new JScrollPane(tb), BorderLayout.CENTER); root.add(south, BorderLayout.SOUTH);
    d.setContentPane(root);
    d.getRootPane().putClientProperty(key, m);
    d.setSize(1120, 520); d.setLocationRelativeTo(owner);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    OneWindow.track(key, d);
    d.setVisible(true);
    SwingUtilities.invokeLater(() -> tb.scrollRectToVisible(tb.getCellRect(m.rows.size() - 1, 0, true)));
  }

  /** The open record follows the game: new rolls added, undone ones gone (call it whenever the log changes). */
  public static void refresh(String key, Supplier<List<Row>> rows) {
    Window w = OneWindow.get(key);
    if (!(w instanceof JDialog)) return;
    Object o = ((JDialog) w).getRootPane().getClientProperty(key);
    if (!(o instanceof Model)) return;
    Model m = (Model) o;
    List<Row> nr = rows.get();
    if (nr.size() == m.rows.size()) { boolean same = true; for (int i = 0; i < nr.size() && same; i++) same = nr.get(i).same(m.rows.get(i)); if (same) return; }
    m.rows = nr; m.fireTableDataChanged();
  }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
