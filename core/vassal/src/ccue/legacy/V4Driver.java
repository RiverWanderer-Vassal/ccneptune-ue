package ccue.legacy;

import java.awt.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.counters.*;

/**
 * The game-neutral half of a hidden legacy player: a Vassal Player of its own, driven from code through the legacy
 * module's own controls (buttons, piece menus, drags), so that Vassal itself writes a genuine legacy log and a room sees
 * a genuine legacy player. It holds what any legacy module needs:
 * <ul>
 * <li>starting Vassal hidden ({@link #startVassal}, {@link #hush}, {@link #mute}): no window, no sound, no focus;</li>
 * <li>Vassal's random numbers steered ({@link SteerRandom}): dice faces queued before a roll, and card draws planned so a
 *     shuffle deals the cards wanted ({@link #steerDraw}, {@link #steerStream}, {@link #checkSteered});</li>
 * <li>the dialog pump ({@link #startDialogPump}): the side wizard (seat, password, name), Vassal's questions and the
 *     module's alerts answered, with {@link #answer} for the game's own questions;</li>
 * <li>helpers for pieces, maps, decks, piece menus, drags, toolbar buttons and the chat.</li>
 * </ul>
 * The game's driver (CCN: V4Play and EpicPlay; CCA: its v4.3 driver) extends it with the game: its scenario set-up,
 * sides and seats, and how each UE action is done with the module's controls.
 *
 * <p>From CCN UE's V4Play (0.1.296 onward), moved to core 21 Dec 2026 for CCA's v4.3 bridge (Mark, 21 Dec 2026: "push v4
 * connector to core now, at least the common parts"). CCN keeps its own copy until it builds against a core release with
 * this class.
 */
public abstract class V4Driver {
  /** The legacy module's file. */
  protected final Path v4mod;
  /** Where the driver reports (the parent process reads it). */
  protected final PrintStream say;
  public final List<String> problems = new ArrayList<>(), steps = new ArrayList<>();
  /** The step being driven (a game's action index), or -1 before play begins: problems name it. */
  public int step = -1;
  /** The deck a plain {@link #steerDraw(List)} draws from (the module's Command deck). */
  protected String cmdDeck = "Draw Deck";

  protected V4Driver(Path v4mod, PrintStream say) { this.v4mod = v4mod; this.say = say; }

  /** The name this hidden player goes by in Vassal (its Personal name; typed into Vassal's first-run name box). */
  protected abstract String playerName();

  public void problem(String s) { String m = (step >= 0 ? "step " + step + ": " : "") + s; problems.add(m); say.println("PROBLEM " + m); }
  public void note(String s) { steps.add(s); say.println(s); }


  protected GameModule gm;
  /** Vassal's random numbers, steered: dice faces queued before a roll, and card draws planned when the draw begins (from
   *  the deck as it then is: v4 may first gather or reshuffle cards). */
  protected final class SteerRandom extends Random {
    public final Deque<Integer> queue = new ArrayDeque<>();
    public final Deque<Object[]> draws = new ArrayDeque<>();   // {deck name, wanted card names}
    public final Map<Deck, Object[]> side = new LinkedHashMap<>(); final Map<Deck, Integer> sideSize = new HashMap<>();
    public int calls, free, planSize = -1;
    @SuppressWarnings("unchecked")
    /** Draw streams: a deck's next cards in the order a button deals them, whatever shuffles come between (deck name to
     *  {wanted card names, the deck's size when the stream began}). */
    public final Map<String, Object[]> streams = new LinkedHashMap<>();
    /** A one-off choice by the module's own Random(n) (Epic v4's random card for a square): the number for this bound, or -1. */
    public volatile java.util.function.IntUnaryOperator pick;
    @Override public int nextInt(int bound) {
      calls++;
      if (queue.isEmpty()) for (Map.Entry<String, Object[]> e : streams.entrySet()) {
        Deck de = deck(e.getKey()); if (de == null || de.getPieceCount() != bound) continue;
        List<String> w = (List<String>) e.getValue()[0]; int drawn = (Integer) e.getValue()[1] - bound;
        if (drawn < 0) { drawn = streamDrawn(de, w); e.getValue()[1] = bound + drawn; }   // the deck grew: a reshuffle
        if (drawn >= w.size()) continue;
        plan(de, w.subList(drawn, w.size()));
        if (DEBUG) say.println("  . streamed " + e.getKey() + " " + w.subList(drawn, w.size()) + " at " + bound);
        break;
      }
      if (queue.isEmpty()) for (Iterator<Map.Entry<Deck, Object[]>> it = side.entrySet().iterator(); it.hasNext(); ) {
        Map.Entry<Deck, Object[]> e = it.next(); Deck de = e.getKey();
        if (de.getPieceCount() < sideSize.get(de)) { it.remove(); sideSize.remove(de); continue; }   // drawn
      }
      if (queue.isEmpty() && !draws.isEmpty()) {
        // every Global Key Command aimed at a deck that always shuffles shuffles it, whether it then draws or not: the
        // wanted card is put on top at each shuffle, and counted as drawn once the deck has lost cards since
        Object[] d = draws.peek(); Deck deck = deck((String) d[0]);
        if (deck == null || deck.getPieceCount() != bound) {
          // a button that draws from two decks shuffles the other one between its draws from the first (v4's Scout and
          // its turn-end draws: Command cards and a Tactician card): that deck's draw is planned on the side
          for (Object[] e : draws) {
            Deck de = deck((String) e[0]);
            if (de != null && de != deck && de.getPieceCount() == bound) { draws.remove(e); side.put(de, e); sideSize.put(de, bound); break; }
          }
        }
        if (deck != null && deck.getPieceCount() == bound) {
          if (planSize >= 0 && bound < planSize) { draws.poll(); planSize = -1; d = draws.peek(); deck = d == null ? null : deck((String) d[0]); }
          if (deck != null && deck.getPieceCount() == bound) { plan(deck, (List<String>) d[1]); planSize = bound; if (DEBUG) say.println("  . planned " + d[0] + " " + d[1] + " at " + bound); }
        }
      }
      if (queue.isEmpty()) for (Map.Entry<Deck, Object[]> e : side.entrySet()) if (e.getKey().getPieceCount() == bound) { plan(e.getKey(), (List<String>) e.getValue()[1]); break; }
      if (queue.isEmpty() && pick != null) { int r = pick.applyAsInt(bound); if (r >= 0) { pick = null; return r; } }
      Integer q = queue.poll();
      if (q == null) { free++; if (DEBUG && !draws.isEmpty()) say.println("  . free nextInt(" + bound + ") head " + draws.peek()[0] + " planSize " + planSize + " draws " + draws.size()); return super.nextInt(bound); }
      if (q < 0 || q >= bound) throw new IllegalStateException("steered " + q + " out of " + bound);
      return q;
    }
  }
  protected final SteerRandom rng = new SteerRandom();

  protected void startVassal() throws Exception {
    // this Player's own settings (its Vassal home is a temporary folder): no welcome wizard, no log prompts
    File prefs = prefsDir(); prefs.mkdirs();
    java.util.Properties gp = new java.util.Properties();
    gp.setProperty("welcomeWizard", "false"); gp.setProperty("RealName", playerName()); gp.setProperty("SecretName", secret);
    gp.setProperty("Locale", "en"); gp.setProperty("badDataAuditTrails", "false");
    try (OutputStream o = new FileOutputStream(new File(prefs, "V_Global"))) { gp.store(o, null); }
    if (HIDDEN) {
      Toolkit.getDefaultToolkit().addAWTEventListener(e -> {   // every window made invisible as it is built, before it can show
        if (e.getID() == java.awt.event.ContainerEvent.COMPONENT_ADDED && e.getSource() instanceof Window && ((java.awt.event.ContainerEvent) e).getChild() instanceof JRootPane) hush((Window) e.getSource());
        if (e.getID() == java.awt.event.WindowEvent.WINDOW_OPENED && e.getSource() instanceof Window) hush((Window) e.getSource());   // any other window, at once
      }, AWTEvent.CONTAINER_EVENT_MASK | AWTEvent.WINDOW_EVENT_MASK);
      java.security.CodeSource cs = VASSAL.tools.AudioSystemClip.class.getProtectionDomain().getCodeSource();
      boolean silent = cs != null && !String.valueOf(cs.getLocation()).contains("Vengine");
      System.out.println("silent sound classes: " + (silent ? "yes" : "NO (" + (cs == null ? "?" : cs.getLocation()) + ")"));
    }
    Thread t = new Thread(() -> {
      try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", v4mod.toString() }); } catch (Throwable e) { e.printStackTrace(System.out); }
    }, "v4-player");
    t.setDaemon(true); t.start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getGameState() == null); i++) Thread.sleep(200);
    gm = GameModule.getGameModule();
    if (gm == null) throw new IOException("Vassal did not open " + v4mod);
    startDialogPump();
    if (HIDDEN) mute();
    waitQuiet(3000);
    Field f = GameModule.class.getDeclaredField("RNG"); f.setAccessible(true); f.set(gm, rng);
    note("Vassal " + VASSAL.Info.getVersion() + " opened " + gm.getGameName() + " " + gm.getGameVersion());
  }

  /**
   * A window of this hidden Vassal, as it is built and before it is first shown (Mark, 2 Dec 2026: "the solution has to
   * be non-intrusive!"): no title bar (so macOS lets it sit off the screen), fully transparent, never focused, a utility
   * window (no taskbar button on Windows), and kept far off the screen. It still counts as shown, so v4's dialogs are
   * answered as before. With apple.awt.UIElement (set by V4Launch) there is no Dock icon or menu bar either.
   */
  protected static final Set<Window> HUSHED = Collections.newSetFromMap(new WeakHashMap<>());
  protected static void hush(Window w) {
    if (!HUSHED.add(w)) return;
    if (w.isDisplayable()) {   // already built: as much as can still be done
      w.setFocusableWindowState(false); w.setLocation(-30000, -30000);
      try { w.setOpacity(0f); } catch (Exception | Error e) { }
      return;
    }
    try { if (w instanceof Frame) ((Frame) w).setUndecorated(true); else if (w instanceof Dialog) ((Dialog) w).setUndecorated(true); } catch (Exception e) { }
    try { w.setType(Window.Type.UTILITY); } catch (Exception e) { }
    w.setAutoRequestFocus(false); w.setFocusableWindowState(false);
    try { w.setOpacity(0f); } catch (Exception | Error e) { }   // where the system can (not under every X server)
    w.setLocation(-30000, -30000);
    w.addComponentListener(new java.awt.event.ComponentAdapter() {
      @Override public void componentMoved(java.awt.event.ComponentEvent e) { if (w.getX() > -20000) w.setLocation(-30000, -30000); }
      @Override public void componentShown(java.awt.event.ComponentEvent e) { if (w.getX() > -20000) w.setLocation(-30000, -30000); }
    });
  }
  /**
   * No sounds from the hidden Vassal (Mark heard the first try): its "mute all sounds" setting, set again whenever Vassal
   * might have read it back from its preferences, and every sound clip of the module replaced by a silent one, so a
   * sound that is played without asking that setting is silent too.
   */
  protected static void mute() {
    try {
      Object go = VASSAL.build.module.GlobalOptions.getInstance();
      if (go != null) for (Method m : go.getClass().getMethods()) if (m.getName().equals("setSoundGlobalMute") && m.getParameterCount() == 1) m.invoke(go, Boolean.TRUE);
    } catch (Exception e) { }
    try {
      GameModule g = GameModule.getGameModule(); if (g == null || g.getDataArchive() == null) return;
      Object da = g.getDataArchive();
      for (Class<?> c = da.getClass(); c != null; c = c.getSuperclass()) {
        Field f; try { f = c.getDeclaredField("soundCache"); } catch (NoSuchFieldException e) { continue; }
        f.setAccessible(true);
        if (!(f.get(da) instanceof SilentClips)) { f.set(da, new SilentClips()); System.out.println("sounds muted: every clip silent"); }
        break;
      }
    } catch (Throwable e) { System.out.println("sound clips not replaced: " + e); }
  }
  /** Vassal's sound cache, answering every name with a clip that plays nothing. */
  protected static final class SilentClips extends HashMap<String, VASSAL.tools.AudioClip> {
    static final VASSAL.tools.AudioClip SILENT = (VASSAL.tools.AudioClip) java.lang.reflect.Proxy.newProxyInstance(VASSAL.tools.AudioClip.class.getClassLoader(),
      new Class<?>[] { VASSAL.tools.AudioClip.class }, (proxy, m, args) -> m.getReturnType() == boolean.class ? false : null);
    @Override public VASSAL.tools.AudioClip get(Object k) { return SILENT; }
  }

  /** Where Vassal keeps its settings under this process's home (as VASSAL.Info works it out once Vassal has started). */
  protected static File prefsDir() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), home = System.getProperty("user.home");
    if (os.contains("mac")) return new File(home, "Library/Application Support/VASSAL/prefs");
    if (os.contains("win")) { String ad = System.getenv("APPDATA"); return new File(ad != null ? ad : home, "VASSAL/prefs"); }
    return new File(home, ".VASSAL/prefs");
  }

  /** Steers v4's next draw from the Command deck to deal these cards, in this order. */
  protected void steerDraw(List<String> wanted) { steerDraw(cmdDeck, wanted); }
  protected void steerDraw(String deck, List<String> wanted) { rng.draws.add(new Object[] { deck, new ArrayList<>(wanted) }); }
  /** Steers every draw from this deck until these cards are dealt, in this order (a button that deals several hands
   *  and shuffles between them). */
  protected void steerStream(String deck, List<String> wanted) {
    Deck d = deck(deck);
    if (d == null) { problem("v4 has no deck " + deck); return; }
    rng.streams.put(deck, new Object[] { new ArrayList<>(wanted), d.getPieceCount() });
  }
  /** How many of a stream's cards are dealt: the first k whose rest the deck still holds (a reshuffle, as Epic v4's
   *  Élan, brings the discards back into the deck between the draws, so the deck's size says nothing). */
  protected int streamDrawn(Deck d, List<String> w) {
    List<String> in = new ArrayList<>(); for (int i = 0; i < d.getPieceCount(); i++) in.add(matchName(name(d.getPieceAt(i))));
    for (int k = 0; k <= w.size(); k++) {
      List<String> left = new ArrayList<>(in); boolean all = true;
      for (String x : w.subList(k, w.size())) if (!left.remove(matchName(x))) { all = false; break; }
      if (all) return k;
    }
    return w.size();
  }
  /** The streams not dealt in full, reported and dropped. */
  protected void checkStreams(String what) {
    for (Map.Entry<String, Object[]> e : rng.streams.entrySet()) {
      Deck d = deck(e.getKey()); List<String> w = (List<String>) e.getValue()[0];
      int drawn = d == null ? 0 : (Integer) e.getValue()[1] - d.getPieceCount(), want = w.size();
      if (d != null && drawn < 0) drawn = streamDrawn(d, w);
      if (drawn != want) problem(what + ": v4 dealt " + drawn + " of the " + want + " cards the UE game drew from its " + e.getKey() + " (" + w + ")");
    }
    rng.streams.clear();
  }
  /** The random numbers that make a draw from this deck deal these cards: the draw shuffles the deck (Collections.shuffle:
   *  nextInt(n) .. nextInt(2), each swapping position i-1 with the number drawn) and takes the top ones. */
  protected void plan(Deck d, List<String> wanted) {
    List<GamePiece> list = new ArrayList<>(); for (int i = 0; i < d.getPieceCount(); i++) list.add(d.getPieceAt(i));
    List<GamePiece> want = new ArrayList<>();
    for (String w : wanted) {
      GamePiece hit = null; for (GamePiece p : list) if (!want.contains(p) && matchName(name(p)).equals(matchName(w))) { hit = p; break; }
      if (hit == null) { problem("v4's " + d.getDeckName() + " has no " + w + " to draw (" + list.size() + " cards in it)"); return; }
      want.add(hit);
    }
    int n = list.size(), k = want.size();
    for (int i = n; i > 1; i--) {
      int pos = i - 1, r;
      if (pos < k) r = list.indexOf(want.get(pos));
      else { r = pos; if (want.contains(list.get(pos))) for (int j = 0; j < i; j++) if (!want.contains(list.get(j))) { r = j; break; } }
      rng.queue.add(r);
      Collections.swap(list, pos, r);
    }
  }
  protected static Deck deck(String name) {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : m.getPieces()) if (p instanceof Deck && name.equals(((Deck) p).getDeckName())) return (Deck) p;
    return null;
  }
  protected void checkSteered(String what) {
    if (rng.planSize >= 0 && !rng.draws.isEmpty()) { Deck d = deck((String) rng.draws.peek()[0]); if (d != null && d.getPieceCount() < rng.planSize) rng.draws.poll(); }
    rng.planSize = -1;
    for (Iterator<Map.Entry<Deck, Object[]>> it = rng.side.entrySet().iterator(); it.hasNext(); ) { Deck de = it.next().getKey(); if (de.getPieceCount() < rng.sideSize.get(de)) { it.remove(); rng.sideSize.remove(de); } }
    if (!rng.side.isEmpty()) { problem(what + ": v4 did not draw from " + rng.side.size() + " deck(s) as expected"); rng.side.clear(); rng.sideSize.clear(); }
    if (!rng.queue.isEmpty() || !rng.draws.isEmpty()) { problem(what + ": v4 did not draw or roll as expected (" + rng.queue.size() + " numbers and " + rng.draws.size() + " draws unused)"); rng.queue.clear(); rng.draws.clear(); }
  }

  /** A card or piece name as matched against the names wanted (accents, case, bracketed parts and anything but letters
   *  dropped); a game whose module spells its cards otherwise widens it (CCN: "Probe Left" and "Probe Left Flank"). */
  protected String matchName(String n) { return java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("\\(.*?\\)", "").replaceAll("[^a-z]", ""); }
  protected static String name(GamePiece p) { String n = NAME_AS.get(p.getId()); return n != null ? n : String.valueOf(Decorator.getInnermost(p).getName()); }
  /** Pieces that answer to another name than their own (CCN: a Leader of Honor put in at the set-up answers to the generic leader's name it replaced). */
  protected static final Map<String, String> NAME_AS = new ConcurrentHashMap<>();
  protected static VASSAL.build.module.Map map(String n) { for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) if (m.getMapName().equals(n)) return m; return null; }
  protected static List<GamePiece> pieces(VASSAL.build.module.Map m) {
    List<GamePiece> l = new ArrayList<>();
    if (m == null) return l;
    for (GamePiece p : m.getAllPieces()) {
      if (p instanceof VASSAL.counters.Stack) { VASSAL.counters.Stack s = (VASSAL.counters.Stack) p; for (int i = 0; i < s.getPieceCount(); i++) l.add(s.getPieceAt(i)); }
      else l.add(p);
    }
    return l;
  }
  protected GamePiece byId(String id) { return gm.getGameState().getPieceForId(id); }
  protected static KeyCommand[] keys(GamePiece p) {
    try { Method m = Decorator.class.getDeclaredMethod("getKeyCommands"); m.setAccessible(true); return p instanceof Decorator ? (KeyCommand[]) m.invoke(p) : new KeyCommand[0]; }
    catch (Exception e) { return new KeyCommand[0]; }
  }
  protected static KeyCommand keyNamed(GamePiece p, String n) { if (p == null) return null; for (KeyCommand k : keys(p)) if (n.equals(k.getName())) return k; return null; }

  /** A piece's menu command, as a player choosing it from the piece's menu. */
  protected void key(GamePiece p, String n) throws Exception {
    KeyCommand k = keyNamed(p, n);
    if (k == null) {
      StringBuilder pr = new StringBuilder();
      for (String q : new String[] { "FromSide", "DeckName", "Obscured", "ObscuredToOthers", "noPlay", "handSide", "playerSide", "CurrentMap", "CurrentZone" })
        pr.append(q).append('=').append(onEdt(() -> p.getProperty(q))).append(' ');
      VASSAL.counters.Obscurable ob = (VASSAL.counters.Obscurable) Decorator.getDecorator(p, VASSAL.counters.Obscurable.class);
      if (ob != null) { java.lang.reflect.Field f = VASSAL.counters.Obscurable.class.getDeclaredField("obscuredBy"); f.setAccessible(true); pr.append("obscuredBy=").append(f.get(ob)).append(' '); }
      pr.append("mySide=").append(VASSAL.build.module.PlayerRoster.getMySide()).append(' ');
      problem(name(p) + " has no \"" + n + "\" (" + describeKeys(p) + pr.toString().trim() + ")");
      return;
    }
    onEdt(() -> { Command c = p.keyEvent(k.getKeyStroke()); send(c); return null; });
  }
  protected void move(List<GamePiece> ps, VASSAL.build.module.Map to, Point at) throws Exception {
    onEdt(() -> {
      DragBuffer.getBuffer().clear();
      for (GamePiece p : ps) DragBuffer.getBuffer().add(p);
      Command c = to.getPieceMover().movePieces(to, at);
      DragBuffer.getBuffer().clear();
      send(c);
      return null;
    });
  }
  protected void send(Command c) { if (c != null && !c.isNull()) gm.sendAndLog(c); }
  /** A button in a map window's toolbar (shown or hidden, as v4's hand windows keep their End Turn buttons). */
  protected void press(VASSAL.build.module.Map m, String text) throws Exception {
    AbstractButton b = find(m.getToolBar(), text, false);
    if (b == null) for (Window w : Window.getWindows()) if (b == null) b = find(w, text, false);
    if (b == null) { problem("no button \"" + text + "\" in " + m.getMapName()); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  /** A button anywhere (a toolbar menu's item too), by the start of its text without its markup. */
  protected void pressText(String text) throws Exception {
    AbstractButton b = null;
    for (Window w : Window.getWindows()) if (b == null) b = findText(w, text);
    if (b == null) { problem("no button \"" + text + "\""); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  protected static AbstractButton findText(Container c, String text) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && !(x instanceof JMenuItem)) { String t = ((AbstractButton) x).getText(); if (t != null && t.replaceAll("<[^>]*>", "").replace("&nbsp", " ").trim().startsWith(text)) return (AbstractButton) x; }
      if (x instanceof Container) { AbstractButton b = findText((Container) x, text); if (b != null) return b; }
    }
    return null;
  }

  /** A button in a map window's toolbar, by the start of its tooltip. */
  protected void pressTip(VASSAL.build.module.Map m, String tip) throws Exception {
    AbstractButton b = findTip(m.getToolBar(), tip);
    if (b == null) for (Window w : Window.getWindows()) if (b == null) b = findTip(w, tip);
    if (b == null) { problem("no button \"" + tip + "...\" in " + m.getMapName()); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  protected static AbstractButton findTip(Container c, String tip) {
    if (c == null) return null;
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) { String t = ((AbstractButton) x).getToolTipText(); if (t != null && t.replaceAll("<[^>]*>", "").trim().startsWith(tip)) return (AbstractButton) x; }
      if (x instanceof Container) { AbstractButton b = findTip((Container) x, tip); if (b != null) return b; }
    }
    return null;
  }

  // ---------- what v4 said (with -Dv4play.debug=true) ----------
  protected static final boolean DEBUG = Boolean.getBoolean("v4play.debug"), HIDDEN = Boolean.getBoolean("v4play.hidden");
  protected void debug(String s) { if (DEBUG) say.println("  . " + s); }
  protected int chatSeen;
  protected static String tree(Component c) {
    StringBuilder b = new StringBuilder(c.getClass().getSimpleName());
    if (c instanceof Container && ((Container) c).getComponentCount() > 0) {
      b.append('(');
      for (Component x : ((Container) c).getComponents()) b.append(tree(x)).append(' ');
      b.append(')');
    }
    return b.toString();
  }
  protected void chatDebug() throws Exception {
    if (!DEBUG) return;
    String t = (String) onEdt(() -> { javax.swing.text.JTextComponent c = chatPane(); return c == null ? "" : c.getText(); });
    String[] ls = t.replaceAll("(?s)<head>.*?</head>", "").replaceAll("<[^>]*>", "").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">").split("\n");
    List<String> lines = new ArrayList<>(); for (String l : ls) if (!l.trim().isEmpty()) lines.add(l.trim());
    for (int i = Math.min(chatSeen, lines.size()); i < lines.size(); i++) say.println("  > " + lines.get(i));
    chatSeen = lines.size();
  }
  protected static javax.swing.text.JTextComponent chatPane() { for (Window w : Window.getWindows()) if (w instanceof JFrame) { javax.swing.text.JTextComponent t = pane(w); if (t != null) return t; } return null; }
  protected static javax.swing.text.JTextComponent pane(Container c) { for (Component x : c.getComponents()) { if (x instanceof JEditorPane) return (javax.swing.text.JTextComponent) x; if (x instanceof Container) { javax.swing.text.JTextComponent t = pane((Container) x); if (t != null) return t; } } return null; }
  protected static String describe(List<GamePiece> ps) { StringBuilder sb = new StringBuilder(); for (GamePiece p : ps) sb.append(name(p)).append('@').append(p.getPosition().x).append(',').append(p.getPosition().y).append(' '); return sb.toString(); }
  protected static String describeKeys(GamePiece p) { StringBuilder sb = new StringBuilder(); for (KeyCommand k : keys(p)) if (k.getName() != null && !k.getName().isEmpty()) sb.append(k.getName()).append("; "); return sb.toString(); }

  /** A button of the main toolbar, by its text or tooltip. */
  protected void pressTool(String text) throws Exception {
    AbstractButton b = null;
    for (Window w : Window.getWindows()) if (b == null && w.isShowing()) b = find(w, text, true);
    if (b == null) { problem("no toolbar button \"" + text + "\""); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  protected static AbstractButton find(Container c, String text, boolean tooltip) {
    if (c == null) return null;
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) {
        AbstractButton b = (AbstractButton) x; String t = b.getText(), tip = b.getToolTipText();
        if (text.equals(t) || tooltip && tip != null && (tip.replaceAll("<[^>]*>", "").replace("&nbsp", " ").trim().startsWith(text) || tip.contains(">" + text + " ") || tip.contains(">" + text + "&"))) return b;
      }
      if (x instanceof Container) { AbstractButton b = find((Container) x, text, tooltip); if (b != null) return b; }
    }
    return null;
  }

  protected static Object get(Object o, String f) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); }
  protected static void set(Object o, String f, Object v) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.set(o, v); }
  protected static void setInt(Object o, String f, int v) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.setInt(o, v); }

  public interface EdtJob { Object run() throws Exception; }
  /** Runs on Swing's thread and waits; a dialog that comes up meanwhile is answered by the dialog pump. */
  public Object onEdt(EdtJob j) throws Exception {
    final Object[] res = { null }; final Throwable[] err = { null }; final CountDownLatch done = new CountDownLatch(1);
    SwingUtilities.invokeLater(() -> { try { res[0] = j.run(); } catch (Throwable t) { err[0] = t; } finally { done.countDown(); } });
    if (!done.await(120, TimeUnit.SECONDS)) throw new IOException("Vassal did not answer in 2 minutes");
    if (err[0] instanceof Exception) throw (Exception) err[0];
    if (err[0] != null) throw new RuntimeException(err[0]);
    return res[0];
  }
  public void waitQuiet(long ms) throws Exception { Thread.sleep(ms); onEdt(() -> null); }

  // ---------- dialogs: the side wizard, Vassal's questions, v4's alerts ----------
  /** the hidden player's own Vassal password: set in its preferences and typed into any password box v4 shows (a room's side wizard asks for one) */
  protected String secret = "ue-v4-" + Long.toHexString(System.nanoTime());
  /** the seat a room's player takes when its own side is already taken (a room's hidden player watches as an observer) */
  protected volatile String wizardFallback;
  protected volatile String wizardSide; protected volatile boolean wizardDone, wizardPressed; protected long wizardSeen;
  protected void startDialogPump() {
    Thread t = new Thread(() -> {
      Set<Window> seen = Collections.newSetFromMap(new WeakHashMap<>());
      Map<Window, Long> emptySince = new WeakHashMap<>();
      while (true) {
        try {
          Thread.sleep(150);
          if (HIDDEN) mute();
          for (Window w : Window.getWindows()) {
            if (!w.isShowing()) continue;
            if (w instanceof FileDialog) { SwingUtilities.invokeLater(w::dispose); problem("Vassal asked for a file"); continue; }
            if (!(w instanceof Dialog) || !((Dialog) w).isModal() || !(w instanceof RootPaneContainer)) continue;
            Container c = ((RootPaneContainer) w).getContentPane();
            if (c.getComponentCount() == 0) {   // a dialog still being built (Epic v4's prompts show empty for a moment)
              Long since = emptySince.putIfAbsent(w, System.currentTimeMillis());
              if (since == null || System.currentTimeMillis() - since < 5000) continue;
            }
            StringBuilder text = new StringBuilder(); collect(c, text);
            String tx = text.toString().replaceAll("\\s+", " ").trim();
            if (fillPasswords(c, secret) | fillName(c, playerName())) continue;
            if (answer((Dialog) w, c, tx)) continue;   // the dialog's OK or Finish comes alive on the next look
            JComboBox<?> side = wizardSide == null ? null : combo(c, wizardSide);
            if (side == null && wizardSide != null && wizardFallback != null && (side = combo(c, wizardFallback)) != null) { say.println("dialog: " + wizardSide + " is taken, joining as " + wizardFallback); wizardSide = wizardFallback; }
            AbstractButton b;
            if (side != null && (b = find(c, "Finish", false)) != null) {
              if (wizardDone || wizardPressed) continue;
              if (wizardSeen == 0) wizardSeen = System.currentTimeMillis();
              if (System.currentTimeMillis() - wizardSeen < 5000) continue;   // the set-up finishes loading behind the wizard first
              wizardPressed = true;
              final AbstractButton bb = b; final JComboBox<?> cb = side;
              SwingUtilities.invokeLater(() -> { for (int i = 0; i < cb.getItemCount(); i++) if (wizardSide.equals(String.valueOf(cb.getItemAt(i)))) cb.setSelectedIndex(i); bb.doClick(0); wizardDone = true; });
              say.println("dialog: took the seat " + wizardSide);
            } else if (tx.contains("Logfile") && (b = find(c, "No", false)) != null) { final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0)); }
            else if ("Welcome".equals(((Dialog) w).getTitle()) && (b = find(c, "Cancel", false)) != null) { final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0)); }
            else if ((b = find(c, "OK", false)) != null || (b = find(c, "Ok", false)) != null || (b = find(c, "Close", false)) != null) {
              final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0));
              if (tx.contains("Unable to Read File") && tx.contains(".wav")) { if (!seen.contains(w)) { seen.add(w); debug("v4 is missing a sound: " + tx); } continue; }   // v4.2.11's own missing Shuffle.wav
              if (!seen.contains(w)) { seen.add(w); if (step > 0) problem("v4 said: " + ((Dialog) w).getTitle() + " " + tx); else say.println("dialog: " + ((Dialog) w).getTitle() + " " + tx); }
            } else if (!seen.contains(w)) { seen.add(w); problem("a dialog the driver cannot answer: " + ((Dialog) w).getTitle() + " " + tx + combos(c) + buttons(c) + (DEBUG ? " [" + w.getClass().getName() + " " + tree(c) + "]" : "")); }
          }
        } catch (Throwable e) { /* keep pumping */ }
      }
    }, "v4-dialogs");
    t.setDaemon(true); t.start();
  }
  /** A module's own question, answered as the UE game played it (EpicPlay); true when answered. */
  protected boolean answer(Dialog w, Container c, String text) { return false; }
  protected static String buttons(Container c) {
    StringBuilder b = new StringBuilder();
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) b.append(" [button: ").append(((AbstractButton) x).getText()).append(']');
      else if (x instanceof JList) { JList<?> l = (JList<?>) x; b.append(" [list:"); for (int i = 0; i < l.getModel().getSize(); i++) b.append(' ').append(l.getModel().getElementAt(i)); b.append(']'); }
      else if (x instanceof Container) b.append(buttons((Container) x));
    }
    return b.toString();
  }
  protected static String combos(Container c) {
    StringBuilder b = new StringBuilder();
    for (Component x : c.getComponents()) {
      if (x instanceof JComboBox) { JComboBox<?> k = (JComboBox<?>) x; b.append(" [choices:"); for (int i = 0; i < k.getItemCount(); i++) b.append(' ').append(k.getItemAt(i)); b.append(']'); }
      else if (x instanceof Container) b.append(combos((Container) x));
    }
    return b.toString();
  }
  /** Vassal's first-run "Set your username and password" box leaves the name empty (it then plays as "newbie"): the
   *  hidden player's own name is typed in, in a box that asks for a password only. */
  protected static boolean fillName(Container c, String name) {
    if (name == null || name.isEmpty() || !hasPassword(c)) return false;
    JTextField f = emptyName(c);
    if (f == null) return false;
    SwingUtilities.invokeLater(() -> f.setText(name));
    return true;
  }
  protected static boolean hasPassword(Container c) {
    for (Component x : c.getComponents()) { if (x instanceof JPasswordField) return true; if (x instanceof Container && hasPassword((Container) x)) return true; }
    return false;
  }
  protected static JTextField emptyName(Container c) {
    for (Component x : c.getComponents()) {
      if (x instanceof JTextField && !(x instanceof JPasswordField) && x.isShowing() && ((JTextField) x).isEditable() && ((JTextField) x).getText().trim().isEmpty()) return (JTextField) x;
      if (x instanceof Container) { JTextField f = emptyName((Container) x); if (f != null) return f; }
    }
    return null;
  }
  protected static boolean fillPasswords(Container c, String pw) {
    boolean any = false;
    for (Component x : c.getComponents()) {
      if (x instanceof JPasswordField) { JPasswordField f = (JPasswordField) x; if (f.isShowing() && f.isEditable() && f.getPassword().length == 0) { any = true; SwingUtilities.invokeLater(() -> f.setText(pw)); } }
      else if (x instanceof Container) any |= fillPasswords((Container) x, pw);
    }
    return any;
  }
  protected static void collect(Container c, StringBuilder sb) {
    for (Component x : c.getComponents()) {
      if (x instanceof JLabel) sb.append(((JLabel) x).getText()).append(' ');
      if (x instanceof javax.swing.text.JTextComponent && !(x instanceof JPasswordField)) sb.append(((javax.swing.text.JTextComponent) x).getText()).append(' ');   // never a password
      if (x instanceof JOptionPane) { Object m = ((JOptionPane) x).getMessage(); if (m instanceof String) sb.append(m).append(' '); }
      if (x instanceof Container) collect((Container) x, sb);
    }
  }
  protected static JComboBox<?> combo(Container c, String item) {
    for (Component x : c.getComponents()) {
      if (x instanceof JComboBox) { JComboBox<?> b = (JComboBox<?>) x; for (int i = 0; i < b.getItemCount(); i++) if (item.equals(String.valueOf(b.getItemAt(i)))) return b; }
      if (x instanceof Container) { JComboBox<?> b = combo((Container) x, item); if (b != null) return b; }
    }
    return null;
  }
}
