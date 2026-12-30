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
 * <p><b>Runs of questions</b> (v0.174.0, Neptune 0.0.68: a flag count going from 2 to 1 changed the labels, the game
 * started a new dialogue and the buttons moved): name the dialogue by the kind of question, never by its labels, and
 * let {@link #answers} key the places. A place keeps its width for the whole run (it never shrinks); a place first met
 * part way through joins at the far side from the strip's end, so none of the others moves. Name every label a place
 * can take when the run begins ({@link #place} or {@link #reserve}, e.g. "Ignore 1 flag" .. "Ignore 4 flags"), so no
 * place ever has to grow: a place that grows moves its far neighbours, and {@link #drift} reports it.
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
    JButton now, last; int width; boolean grow;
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

  /** A place in this dialogue, with every label it can take. When the dialogue begins, the places are laid out in the
   *  order named: right-handed, the first is the furthest from the strip's end, so name the way on last. A place named
   *  later in the dialogue joins at the far side (so no other moves); naming a known place again adds its labels
   *  ({@link #reserve}). */
  public FixedButtons place(String id, String... labels) {
    Place p = places.get(id);
    if (p != null) return reserve(id, labels);
    p = new Place(id);
    for (String l : labels) p.labels.add(l);
    if (open || places.isEmpty()) places.put(id, p);
    else {   // joins at the far side from the strip's end: first in the map
      Map<String, Place> was = new LinkedHashMap<>(places); places.clear(); places.put(id, p); places.putAll(was);
    }
    return this;
  }

  /** More labels place {@code id} can take (its width covers them from the next {@link #done}); best named when the run
   *  begins, since a place that grows later moves its far neighbours. */
  public FixedButtons reserve(String id, String... labels) {
    Place p = places.get(id);
    if (p == null) return place(id, labels);
    for (String l : labels) if (!p.labels.contains(l)) { p.labels.add(l); p.grow = true; }
    return this;
  }

  /**
   * One step of a run of questions of one kind: {@code run} names the kind (never its labels), {@code rightHanded} the
   * answers in right-handed order (the way on last). Each answer's place is named by {@code ids}; null means
   * {@link #countless} (Ancients 0.1.359, 9,000 questions with no button moving: the label without its counts or
   * bracketed note, or the id the game set with {@link #ID}). {@link #byRole} keys by role instead, for labels whose
   * words change with the count ("1 flag", "2 flags"). An answer no longer offered stays greyed. Labels named with
   * {@link #reserve} before this call (after {@link #begin}) widen their places from the first step; every place also
   * has room for a two-figure count.
   */
  public FixedButtons answers(String run, boolean answersLeft, List<JButton> rightHanded, java.util.function.Function<JButton, String> ids) {
    if (!run.equals(dialogue) || answersLeft != left) begin(run, answersLeft);
    else for (Place p : places.values()) p.now = null;
    List<String> idList = new ArrayList<>(); Map<String, Integer> seen = new java.util.HashMap<>();
    for (int i = rightHanded.size() - 1; i >= 0; i--) {   // counted from the strip's end
      JButton b = rightHanded.get(i);
      String id = ids == BY_ROLE ? null : (ids == null ? countless(b) : ids.apply(b));
      if (id == null) {
        PromptKit.Role r = PromptKit.role(b);
        String k = r == null ? "ANSWER" : r.name();
        id = k + " " + seen.merge(k, 1, Integer::sum);
      } else { String k = id; for (int n = 2; idList.contains(k); n++) k = id + "~" + n; id = k; }
      idList.add(0, id);
    }
    Map<String, Place> had = new LinkedHashMap<>(places);
    boolean fresh = open;
    List<String> newOnes = new ArrayList<>();
    for (int i = 0; i < rightHanded.size(); i++) { String id = idList.get(i); if (!had.containsKey(id)) newOnes.add(id); }
    if (fresh) {   // the answers' order, after any place only reserved
      for (int i = 0; i < rightHanded.size(); i++) place(idList.get(i), PromptKit.text(rightHanded.get(i)));
      Map<String, Place> was = new LinkedHashMap<>(places); places.clear();
      for (Map.Entry<String, Place> e : was.entrySet()) if (!idList.contains(e.getKey())) places.put(e.getKey(), e.getValue());
      for (String id : idList) places.put(id, was.get(id));
    }
    else for (int i = newOnes.size() - 1; i >= 0; i--) place(newOnes.get(i), labelOf(idList, rightHanded, newOnes.get(i)));
    for (int i = 0; i < rightHanded.size(); i++) { reserve(idList.get(i), PromptKit.text(rightHanded.get(i))); put(idList.get(i), rightHanded.get(i)); }
    return this;
  }
  /** The client property a game sets on an answer button to name its place outright. */
  public static final String ID = "ccue.fixedId";
  /** An answer's place by its label without counts (digits become #) or a bracketed note, or the id set with {@link #ID}
   *  (Ancients' placeId, 0.1.359). */
  public static String countless(JButton b) {
    Object id = b.getClientProperty(ID);
    return id != null ? id.toString() : PromptKit.text(b).replaceAll("\\s*[(\uff08].*[)\uff09]", "").replaceAll("\\d+", "#").trim();
  }
  /** Pass as {@code ids} to key each answer by its role and its place among that role's answers from the strip's end
   *  ("GO 1", "OPTIONAL 2"), for labels whose words change with a count. */
  public static final java.util.function.Function<JButton, String> BY_ROLE = b -> null;
  public static java.util.function.Function<JButton, String> byRole() { return BY_ROLE; }
  /** {@link #answers(String, boolean, List, java.util.function.Function)} with places keyed by {@link #countless}. */
  public FixedButtons answers(String run, boolean answersLeft, List<JButton> rightHanded) { return answers(run, answersLeft, rightHanded, null); }
  private static String labelOf(List<String> ids, List<JButton> bs, String id) { return PromptKit.text(bs.get(ids.indexOf(id))); }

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
      if (open || p.width == 0 || p.grow) p.width = Math.max(p.width, widest(p, b));   // never narrower while the run lasts
      p.grow = false;
      b.putClientProperty(PLACE, p.id);
      add(b);
    }
    watch(open);
    open = false;
    revalidate(); repaint();
  }

  // ---------------------------------------------------------------- the watch: a place that moved during a run
  private Map<String, int[]> lastSpan; private String lastRun; private boolean lastLeft;
  private static final List<String> DRIFT = java.util.Collections.synchronizedList(new ArrayList<>());
  /** Each place's span from the strip's end (near edge, far edge), as the layout puts it at any width. */
  Map<String, int[]> spans() {
    Map<String, int[]> out = new LinkedHashMap<>();
    List<Place> order = new ArrayList<>(places.values());
    int d = 0;
    for (int i = order.size() - 1; i >= 0; i--) { Place p = order.get(i); out.put(p.id, new int[] { d, d + p.width }); d += p.width + GAP; }
    return out;
  }
  private void watch(boolean began) {
    Map<String, int[]> now = spans();
    if (!began && lastSpan != null && dialogue.equals(lastRun) && left == lastLeft)
      for (Map.Entry<String, int[]> e : now.entrySet()) {
        int[] was = lastSpan.get(e.getKey());
        if (was != null && (was[0] != e.getValue()[0] || was[1] != e.getValue()[1])) {
          String m = dialogue.replace('\u0001', '|') + ": " + e.getKey() + " moved (" + was[0] + "-" + was[1] + " -> " + e.getValue()[0] + "-" + e.getValue()[1] + " px from the end)";
          if (DRIFT.size() < 500) DRIFT.add(m);
          if (Boolean.getBoolean("ccue.fixedDebug")) System.err.println("FIXED MOVED " + m);
        }
      }
    lastSpan = now; lastRun = dialogue; lastLeft = left;
  }
  /** Every place that moved while its dialogue lasted, since the module started (for harnesses and soaks: expect none);
   *  {@code -Dccue.fixedDebug=true} also prints each as it happens. */
  public static List<String> drift() { synchronized (DRIFT) { return new ArrayList<>(DRIFT); } }
  /** Clears {@link #drift}. */
  public static void clearDrift() { DRIFT.clear(); }

  private static final String PLACE = "ccue.fixedPlace";

  /** The widest of the place's labels, set in this button's style, and the button's own width. */
  static int widest(Place p, JButton b) {
    int w = b.getPreferredSize().width;
    // a label may come in any role's type and with any role's mark (Go is bold and larger; Costly has its "!", a Go that
    // ends a step its tick: Neptune 0.0.68's Finish movement turns from one to the other), and with the place's own picture
    javax.swing.Icon own = b.getIcon() != null && b.getIcon().getClass().getEnclosingClass() != EndTurnCue.class ? b.getIcon() : null;
    for (String l0 : p.labels) for (String l : new String[] { l0, l0.matches(".*\\d.*") ? l0.replaceAll("\\d+", "88") : l0 })
      for (PromptKit.Role r : PromptKit.Role.values()) for (boolean tick : new boolean[] { false, true }) {
        JButton t = PromptKit.button(l, r, own, () -> { });
        if (tick) PromptKit.setRole(t, r, true);
        w = Math.max(w, t.getPreferredSize().width);
      }
    String keep = b.getText();
    for (String l : p.labels) {
      b.setText(l); w = Math.max(w, b.getPreferredSize().width);
      if (l.matches(".*\\d.*")) { b.setText(l.replaceAll("\\d+", "88")); w = Math.max(w, b.getPreferredSize().width); }   // room for two figures
    }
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
