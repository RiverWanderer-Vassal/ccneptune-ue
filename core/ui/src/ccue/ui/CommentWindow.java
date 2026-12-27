package ccue.ui;

import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.function.BiConsumer;
import javax.swing.*;

/**
 * The comment window (docs/reporting.md, "Test reports and comments"; from CCN UE, Mark 15 Nov 2026: "make it easy to
 * provide an in game comment against any action that's just occurred"): F8, the comment button on the battlefield, or
 * More… › Comment on the last action. It names the last action, asks what the comment is about and what to say; Ctrl/Cmd+
 * Enter sends. The game posts the line ({@code ccue.vassal.ActionComments.line}) to VASSAL's chat as the player's own.
 *
 * Strings: {@code ui.comment.title, .noAction, .after, .about, .note, .send, .cancel, .kind.<kind>} for each kind.
 */
public final class CommentWindow {
  private CommentWindow() {}

  /**
   * Shows the window (modal; event thread) and, on Send, gives the kind and the text (one line) to {@code send}.
   * @param shownAction the last action in the player's language, or null before the first
   * @param index       the chat's index of the position (e.g. t3.2.57), or null
   * @param kinds       the kinds in the order shown; the last is the default
   */
  public static void show(Window owner, Strings s, String[] kinds, String shownAction, String index, BiConsumer<String, String> send) {
    JPanel p = new JPanel(new BorderLayout(6, 6));
    String head = shownAction == null ? s.t("ui.comment.noAction") : s.t("ui.comment.after", shownAction) + (index == null ? "" : "  [" + index + "]");
    p.add(new JLabel("<html><div style='width:360px'>" + esc(head) + "</div></html>"), BorderLayout.NORTH);
    JComboBox<String> kind = new JComboBox<>();
    for (String k : kinds) kind.addItem(s.t("ui.comment.kind." + k));
    kind.setSelectedIndex(kinds.length - 1);
    JPanel kp = new JPanel(new BorderLayout(6, 0)); kp.add(new JLabel(s.t("ui.comment.about")), BorderLayout.WEST); kp.add(kind, BorderLayout.CENTER);
    JTextArea text = new JTextArea(4, 36); text.setLineWrap(true); text.setWrapStyleWord(true);
    JPanel mid = new JPanel(new BorderLayout(0, 6)); mid.add(kp, BorderLayout.NORTH); mid.add(new JScrollPane(text), BorderLayout.CENTER);
    p.add(mid, BorderLayout.CENTER);
    p.add(new JLabel("<html><div style='width:360px;color:#666'>" + esc(s.t("ui.comment.note")) + "</div></html>"), BorderLayout.SOUTH);
    String sendLabel = s.t("ui.comment.send");
    JOptionPane op = new JOptionPane(p, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION, null, new Object[] { sendLabel, s.t("ui.comment.cancel") }, null);
    JDialog d = op.createDialog(owner, s.t("ui.comment.title"));
    d.setModal(true);
    KeyStroke ks = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
    text.getInputMap().put(ks, "ccueSend");
    text.getActionMap().put("ccueSend", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { op.setValue(sendLabel); } });
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowOpened(java.awt.event.WindowEvent e) { text.requestFocusInWindow(); } });
    d.setVisible(true);
    Object v = op.getValue();
    d.dispose();
    if (!sendLabel.equals(v)) return;
    String said = text.getText().trim().replaceAll("\\s*\\n\\s*", " / ");
    if (said.isEmpty()) return;
    send.accept(kinds[Math.max(0, kind.getSelectedIndex())], said);
  }
  static String esc(String x) { return x.replace("&", "&amp;").replace("<", "&lt;"); }
}
