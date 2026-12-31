package ccue.ui;

import ccue.lesson.Lesson;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * The Tutorial's list of lessons (Help › Tutorial, the Start Screen's Learn): a heading for each course in the game's
 * order, the lessons numbered within it and ticked once done; the first not done is chosen. From CCN, CCA and CCSB's
 * own copies (Mark, 31 Dec 2026: "generic stuff should be core"). Lesson order follows the rule book's logical flow
 * (Mark, 19 Dec 2026), the "Using the module" course first.
 */
public final class LessonList {
  private LessonList() { }

  /**
   * @param courses     each course's id and its heading's string key, in the order shown; lessons of a course not
   *                    named follow at the end under their course id
   * @param open        opens a lesson in its window, telling the callback its id once it counts as done
   * @param startAmong  null; or lessons to start at once, the first not done (Start here)
   * @param feedback    the module's Feedback… button for the list, or null
   * @param oneKey      the one-window key of the list ("ccsb.lessons"); a lesson's is lessonKey
   */
  public static void show(Window owner, Strings t, List<Lesson> lessons, List<String[]> courses, Set<String> done, Consumer<String> markDone,
                          BiConsumer<Lesson, Consumer<String>> open, List<String> startAmong, Supplier<JButton> feedback, String oneKey, String lessonKey) {
    if (startAmong == null && OneWindow.front(oneKey)) return;
    Window was = OneWindow.get(oneKey); if (was != null) was.dispose();
    JDialog d = new JDialog(owner, t.t("ui.lessons.title"), Dialog.ModalityType.MODELESS);
    DefaultListModel<Object> m = new DefaultListModel<>();
    Set<String> heads = new HashSet<>(), named = new HashSet<>();
    for (String[] c : courses) {
      named.add(c[0]);
      boolean any = false; for (Lesson l : lessons) if (l.course.equals(c[0])) any = true;
      if (!any) continue;
      String h = t.t(c[1]); m.addElement(h); heads.add(h);
      for (Lesson l : lessons) if (l.course.equals(c[0])) m.addElement(l);
    }
    String other = null;
    for (Lesson l : lessons) if (!named.contains(l.course)) { if (!l.course.equals(other)) { other = l.course; m.addElement(other); heads.add(other); } m.addElement(l); }
    JList<Object> list = new JList<>(m);
    list.setCellRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> li, Object v, int i, boolean sel, boolean f) {
        if (v instanceof Lesson) {
          Lesson l = (Lesson) v; int k = 0; for (int j = 0; j <= i; j++) k = li.getModel().getElementAt(j) instanceof Lesson ? k + 1 : 0;
          JLabel c = (JLabel) super.getListCellRendererComponent(li, (done.contains(l.id) ? "\u2713  " : "     ") + k + ".  " + l.title, i, sel, f);
          c.setBorder(new EmptyBorder(4, 18, 4, 8)); return c;
        }
        JLabel c = (JLabel) super.getListCellRendererComponent(li, v, i, false, false);
        c.setFont(c.getFont().deriveFont(Font.BOLD)); c.setForeground(new Color(0x2b2418));
        c.setBorder(new EmptyBorder(8, 6, 2, 6)); return c;
      }
    });
    list.setSelectionModel(new DefaultListSelectionModel() {
      @Override public void setSelectionInterval(int a, int b) { if (m.getElementAt(b) instanceof Lesson) super.setSelectionInterval(a, b); }
    });
    for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && !done.contains(((Lesson) m.get(i)).id)) { list.setSelectedIndex(i); break; }
    if (list.getSelectedIndex() < 0) for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson) { list.setSelectedIndex(i); break; }
    JButton start = new ReadableButton(t.t("ui.lessons.start")), close = new ReadableButton(t.t("ui.lessons.close"));
    Runnable go = () -> {
      Object v = list.getSelectedValue(); if (!(v instanceof Lesson)) return;
      if (OneWindow.front(lessonKey)) return;   // one lesson at a time: the open one comes to the front
      open.accept((Lesson) v, id -> {
        done.add(id); if (markDone != null) markDone.accept(id);
        int at = -1; for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && ((Lesson) m.get(i)).id.equals(id)) at = i;
        for (int i = at + 1; at >= 0 && i < m.size(); i++) if (m.get(i) instanceof Lesson) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); break; }
        list.repaint(); if (d.isDisplayable()) { d.toFront(); start.requestFocusInWindow(); }
      });
    };
    start.addActionListener(e -> go.run()); close.addActionListener(e -> d.dispose());
    if (startAmong != null) {
      String want = null; for (String id : startAmong) if (!done.contains(id)) { want = id; break; }
      if (want == null && !startAmong.isEmpty()) want = startAmong.get(0);
      for (int i = 0; want != null && i < m.size(); i++) if (m.get(i) instanceof Lesson && ((Lesson) m.get(i)).id.equals(want)) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); break; }
      SwingUtilities.invokeLater(go);
    }
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton fb = feedback == null ? null : feedback.get(); if (fb != null) { LessonCoach.feedbackKey(fb); bs.add(fb); }
    bs.add(start); bs.add(close);
    JPanel p = new JPanel(new BorderLayout(0, 8)); p.setBorder(new EmptyBorder(10, 10, 10, 10));
    JLabel intro = new JLabel("<html><body style='width:350px'>" + t.t("ui.lessons.intro") + "</body></html>");
    p.add(intro, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER); p.add(bs, BorderLayout.SOUTH);
    d.setContentPane(p); d.setSize(520, 640); d.setLocationRelativeTo(owner); OneWindow.track(oneKey, d); d.setVisible(true);
    SwingUtilities.invokeLater(start::requestFocusInWindow);
  }
}
