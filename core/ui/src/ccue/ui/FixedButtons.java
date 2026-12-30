package ccue.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JPanel;

/**
 * The prompt strip's answers in fixed places (docs/standards.md, "Fixed buttons"; Mark, 30 Dec 2026: "in dialogues within
 * the strip, a button does not alter it's position between presses ... it is essential to prevent errors in button
 * presses. An example is the objectives tour").
 *
 * <p>A dialogue (a tour, a run of questions of one kind) names its places once, each with every label it can take; each
 * place is as wide as its widest label, and the places sit at the strip's right end (or the left end, for left-handed
 * players) in that order, so none moves while the dialogue lasts. At each step the game puts a button in the places that
 * apply; a place left empty shows its button greyed (Back on a tour's first page, Next on its last), never a gap and never
 * a neighbour sliding into it. A new dialogue lays the places out afresh.
 *
 * <pre>
 *   FixedButtons fb = new FixedButtons();
 *   fb.begin("tour", answersLeft)
 *     .place("back", "‹ Back").place("next", "Next ›").place("end", "Start game", "End tour");
 *   if (step &gt; 0) fb.put("back", backButton);
 *   if (step &lt; n - 1) fb.put("next", nextButton);
 *   fb.put("end", endButton);
 *   fb.done();
 * </pre>
 */
public final class FixedButtons extends JPanel {
  /** One place: its labels (for its width) and the button it shows now. */
  static final class Place {
    final String id; final List<String> labels = new ArrayList<>();
    JButton now, last; int width;
    Place(String id) { this.id = id; }
  }

  private final Map<String, Place> places = new LinkedHashMap<>();
  private String dialogue; private boolean left; private boolean open;
  /** The room between two places. */
  public static final int GAP = PromptKit.GAP;

  public FixedButtons() {
    setOpaque(false);
    setLayout(new Row());
  }

  /** Starts a step of {@code name}. The same name as the step before keeps every place where it was; another name (or
   *  the other hand) lays them out afresh, from the places named after this call. */
  public FixedButtons begin(String name, boolean answersLeft) {
    boolean same = name.equals(dialogue) && answersLeft == left;
    dialogue = name; left = answersLeft; open = !same;
    if (!same) places.clear();
    for (Place p : places.values()) p.now = null;
    return this;
  }

  /** A place in this dialogue, with every label it can take (only when the dialogue begins; later calls are ignored).
   *  Right-handed, the first place named is the furthest from the strip's end, so name the way on last. */
  public FixedButtons place(String id, String... labels) {
    if (!open || places.containsKey(id)) return this;
    Place p = new Place(id);
    for (String l : labels) p.labels.add(l);
    places.put(id, p);
    return this;
  }

  /** The button for place {@code id} at this step. */
  public FixedButtons put(String id, JButton b) {
    Place p = places.get(id);
    if (p == null) throw new IllegalArgumentException("no place " + id + " in " + dialogue);
    p.now = b; p.last = b;
    return this;
  }

  /** Ends the step: every place shows its button, or its last one (else its first label) greyed. */
  public void done() {
    removeAll();
    List<Place> order = new ArrayList<>(places.values());
    if (left) java.util.Collections.reverse(order);
    for (Place p : order) {
      JButton b = p.now;
      if (b == null) {
        PromptKit.Role r = p.last == null ? PromptKit.Role.DECLINE : PromptKit.role(p.last);
        String text = p.last != null ? PromptKit.text(p.last) : p.labels.isEmpty() ? " " : p.labels.get(0);
        b = PromptKit.button(text, r == null ? PromptKit.Role.DECLINE : r, null, () -> { });
        b.setEnabled(false); b.setName("fixed:" + p.id);
      }
      if (open || p.width == 0) p.width = widest(p, b);
      b.putClientProperty(PLACE, p.id);
      add(b);
    }
    open = false;
    revalidate(); repaint();
  }

  private static final String PLACE = "ccue.fixedPlace";

  /** The widest of the place's labels, set in this button's style, and the button's own width. */
  static int widest(Place p, JButton b) {
    int w = b.getPreferredSize().width;
    String keep = b.getText();
    for (String l : p.labels) { b.setText(l); w = Math.max(w, b.getPreferredSize().width); }
    b.setText(keep);
    return w;
  }

  /** Each place's bounds in this panel now (the check: none may move while a dialogue lasts). */
  public Map<String, Rectangle> places() {
    Map<String, Rectangle> out = new LinkedHashMap<>();
    for (Component c : getComponents()) if (c instanceof JButton) out.put((String) ((JButton) c).getClientProperty(PLACE), c.getBounds());
    return out;
  }

  /** The dialogue's name now. */
  public String dialogue() { return dialogue; }

  /** Lays the places out from the strip's end, each at its place's width, buttons at their own height, centred. */
  private final class Row implements LayoutManager {
    public void addLayoutComponent(String n, Component c) { }
    public void removeLayoutComponent(Component c) { }
    int width(Component c) { Object id = ((JButton) c).getClientProperty(PLACE); Place p = places.get(id); return p == null ? c.getPreferredSize().width : p.width; }
    public Dimension preferredLayoutSize(Container parent) {
      Insets in = parent.getInsets(); int w = 0, h = 0;
      for (Component c : parent.getComponents()) { w += width(c) + (w > 0 ? GAP : 0); h = Math.max(h, c.getPreferredSize().height); }
      return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
    }
    public Dimension minimumLayoutSize(Container parent) { return preferredLayoutSize(parent); }
    public void layoutContainer(Container parent) {
      Insets in = parent.getInsets();
      Component[] cs = parent.getComponents();
      int h = parent.getHeight() - in.top - in.bottom;
      if (left) {
        int x = in.left;
        for (Component c : cs) { int w = width(c), ch = Math.min(h, c.getPreferredSize().height); c.setBounds(x, in.top + (h - ch) / 2, w, ch); x += w + GAP; }
      } else {
        int x = parent.getWidth() - in.right;
        for (int i = cs.length - 1; i >= 0; i--) { Component c = cs[i]; int w = width(c), ch = Math.min(h, c.getPreferredSize().height); x -= w; c.setBounds(x, in.top + (h - ch) / 2, w, ch); x -= GAP; }
      }
    }
  }

  /** Steps through a dialogue and lists every place that moved (empty: none did). {@code steps} each fill the panel
   *  for one step (begin, put, done); the panel is laid out at {@code width} after each. */
  public static List<String> moved(FixedButtons fb, int width, List<Runnable> steps) {
    List<String> out = new ArrayList<>();
    Map<String, Rectangle> first = null;
    for (int i = 0; i < steps.size(); i++) {
      steps.get(i).run();
      fb.setSize(width, Math.max(PromptKit.HEIGHT + 4, fb.getPreferredSize().height)); fb.doLayout();
      Map<String, Rectangle> now = fb.places();
      if (first == null) { first = now; continue; }
      for (Map.Entry<String, Rectangle> e : now.entrySet()) {
        Rectangle was = first.get(e.getKey());
        if (was == null) out.add("step " + (i + 1) + ": " + e.getKey() + " appeared");
        else if (was.x != e.getValue().x || was.width != e.getValue().width) out.add("step " + (i + 1) + ": " + e.getKey() + " moved " + was.x + " -> " + e.getValue().x);
      }
      for (String k : first.keySet()) if (!now.containsKey(k)) out.add("step " + (i + 1) + ": " + k + " vanished");
    }
    return out;
  }
}
