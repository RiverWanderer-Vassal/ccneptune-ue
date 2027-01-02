package ccue.ui;

import java.awt.Component;
import java.awt.Dialog;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * The game's own keys wherever the focus is (docs/standards.md, "Keyboard"; from CCN UE's function keys, Mark, 16 and
 * 20 Nov 2026: "F12 ... still not working"): a game registers each key once, and it works from the main window, the
 * battlefield's own window, the hand's, and while the chat line or another text field has the focus (a function key types
 * nothing there). Never over a modal dialog, and never with Ctrl, Cmd, Alt or Shift held.
 * <ul>
 * <li>{@link Scope#MODULE}: from any of the module's windows that is not a modal dialog (the player aids, a rule book:
 * F1 there closes the aids again).</li>
 * <li>{@link Scope#GAME}: from the game's own windows only ({@code own}: the main window, the battlefield's, the windows
 * it owns), and in a text field only while it is empty (Escape: elsewhere it is that window's own close key).</li>
 * </ul>
 * <pre>  KeyRouter keys = new KeyRouter(panel, () -&gt; game() != null, MyPanel::gameWindow);
 *  keys.bind(KeyEvent.VK_F1, KeyRouter.Scope.MODULE, () -&gt; PlayerAids.toggle(panel));
 *  // addNotify: keys.start();  removeNotify: keys.stop();</pre>
 * No game types. A key the game wants to pass on for now (CCN: Escape while a tour shows) is refused by its {@code when}.
 */
public final class KeyRouter implements KeyEventDispatcher {
  /** Where a key works from. */
  public enum Scope { MODULE, GAME }
  static final class Binding { final Scope scope; final BooleanSupplier when; final Runnable run; Binding(Scope s, BooleanSupplier w, Runnable r) { scope = s; when = w; run = r; } }

  private final Component anchor;
  private final BooleanSupplier live;
  private final BiPredicate<Window, Window> own;
  private final Map<Integer, Binding> keys = new LinkedHashMap<>();
  private boolean started;

  /**
   * @param anchor the game's panel: its window is the main one; nothing works while it is not showing
   * @param live   whether the keys work now (a game is open)
   * @param own    (active window, main window): whether the active window is one of the game's own (for {@link Scope#GAME});
   *               null: the main window and the windows it owns that are not modal dialogs
   */
  public KeyRouter(Component anchor, BooleanSupplier live, BiPredicate<Window, Window> own) {
    this.anchor = anchor; this.live = live == null ? () -> true : live; this.own = own == null ? KeyRouter::ownedBy : own;
  }

  /** The key (no modifiers) runs {@code run} from {@code scope}. A second bind of the same key replaces the first. */
  public KeyRouter bind(int keyCode, Scope scope, Runnable run) { return bind(keyCode, scope, null, run); }
  /** As {@link #bind(int, Scope, Runnable)}, only while {@code when} says so (otherwise the key goes on as usual). */
  public KeyRouter bind(int keyCode, Scope scope, BooleanSupplier when, Runnable run) { keys.put(keyCode, new Binding(scope, when, run)); return this; }
  /** Whether a key is bound. */
  public boolean bound(int keyCode) { return keys.containsKey(keyCode); }

  /** Listens from now on (the panel's addNotify). */
  public void start() { if (!started) { KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this); started = true; } }
  /** Stops listening (the panel's removeNotify). */
  public void stop() { if (started) { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this); started = false; } }

  @Override public boolean dispatchKeyEvent(KeyEvent e) {
    if (e.getID() != KeyEvent.KEY_PRESSED) return false;
    Binding b = keys.get(e.getKeyCode());
    if (b == null) return false;
    if (CardPick.isOpen()) return false;   // an open card list or menu has the keys first (Escape closes it, before anything of the game's)
    if ((e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK)) != 0) return false;
    if (anchor == null || !anchor.isShowing() || !live.getAsBoolean()) return false;
    if (b.when != null && !b.when.getAsBoolean()) return false;
    Window main = SwingUtilities.getWindowAncestor(anchor);
    KeyboardFocusManager kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager();
    Window active = kfm.getActiveWindow();
    if (!allowed(b.scope, active, main, kfm.getFocusOwner())) return false;
    b.run.run();
    return true;
  }

  /** Whether a key of {@code scope} works with {@code active} the active window and {@code focus} the focus owner. */
  boolean allowed(Scope scope, Window active, Window main, Component focus) {
    if (main == null || active == null) return false;
    if (scope == Scope.MODULE) return !(active instanceof Dialog && ((Dialog) active).isModal());
    if (!own.test(active, main)) return false;
    return !(focus instanceof JTextComponent && ((JTextComponent) focus).isEditable() && !((JTextComponent) focus).getText().isEmpty());
  }

  /** The main window and the windows it owns that are not modal dialogs. */
  public static boolean ownedBy(Window active, Window main) {
    if (active == main) return true;
    if (active instanceof Dialog && ((Dialog) active).isModal()) return false;
    for (Window o = OwnWindow.ownerOf(active); o != null; o = OwnWindow.ownerOf(o)) if (o == main) return true;   // a frame of its own counts (OwnWindow)
    return false;
  }
}
