package ccue.vassal;

import ccue.ui.ReadableButton;
import ccue.ui.Strings;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import javax.swing.SwingUtilities;

/**
 * Discord sign-in for Fair Play, and the refusals that need it (Mark, 13 Dec 2026: "add discord sign in to all";
 * fairplay-service 0.6.15+, docs/fair-play.md rule 14). For a game with no Discord window of its own (CCA, CCM, CCSB;
 * CCN has its fuller Sign in with Discord… window for turn-based games and keeps it):
 * <ul>
 *   <li>{@link #window}: Tools › Sign in with Discord…: who this computer is signed in as, Sign in with Discord (the
 *       browser opens Discord's own approval page), Unlink and Refresh. Closing it checks the sign-in
 *       ({@link AccountIdentity#refresh}), so the next new game sends the player's secret.</li>
 *   <li>{@link #refused}: a refused new game or roll. Sign-in needed (401): offered at that point, once a session.
 *       Banned (403): said plainly in the chat, once a session. Either way the caller goes on without the service
 *       (rolls made here, marked not secured), as when it is down: never a dead end.</li>
 *   <li>{@link #checkAtStart}: the sign-in checked once as the module opens (off the event thread).</li>
 * </ul>
 * Words: the module's (its I18n through {@link Strings}) where it has them, else {@link #EN}. Network calls run off
 * the event thread. Never the Vassal password.
 */
public final class FairPlaySignIn {
  private FairPlaySignIn() {}
  /** The start option of a game between two players begun with sign-in required (both players see it in the START): a
   *  module lets no player who isn't signed in act in it. Games begun before don't have it and go on as they were. */
  public static final String OPTION = "SIGNIN";
  static final Logger LOG = Logger.getLogger(FairPlaySignIn.class.getName());

  /** English for every word used here; a module's own key of the same name wins. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.signin.menu", "Sign in with Discord…" },
      { "ui.signin.menuTip", "Sign in with Discord: online dice know who started a game, as the Vassal Integration Services rules need." },
      { "ui.signin.title", "Sign in with Discord" },
      { "ui.signin.checking", "Asking the server…" },
      { "ui.signin.signedInAs", "Signed in with Discord as {0}." },
      { "ui.signin.notSignedIn", "Not signed in with Discord." },
      { "ui.signin.notSetUp", "Discord sign-in is not switched on on the server yet." },
      { "ui.signin.link", "Sign in with Discord" },
      { "ui.signin.unlink", "Unlink" },
      { "ui.signin.refresh", "Refresh" },
      { "ui.signin.opened", "Approve in your browser. This window sees it by itself and closes." },
      { "ui.signin.browser", "<html><body style='width:420px'>Discord's own sign-in page opens in your <b>web browser</b>, not in the Discord app. If it asks for your Discord password and you don't have it to hand, choose <b>Log in with QR Code</b> there and scan the code with the Discord app on your phone.</body></html>" },
      { "ui.signin.close", "Close" },
      { "ui.signin.failed", "The server could not be asked ({0})." },
      { "ui.signin.why", "<html><body style='width:420px;color:#555'>Online dice use your Discord account to know who started a game. Only your Discord name and id are kept, never your Vassal name or password. Unlink signs this account out on every computer.</body></html>" },
      { "ui.fairplay.secureTitle", "Online dice" },
      { "ui.fairplay.onlineTip", "Each roll is made online, so neither player can change it." },
      { "ui.fairplay.signInAsk", "Online dice in this module need you to sign in with Discord (Tools › Sign in with Discord…). For now this game's rolls are made on this computer and marked ⚠ in the log. Sign in now, and your next games use online dice again." },
      { "ui.fairplay.signInYes", "Sign in with Discord…" },
      { "ui.fairplay.signInNo", "Not now (roll on this computer, marked ⚠)" },
      { "ui.fairplay.signInWhy", "sign in with Discord to use online dice" },
      { "ui.fairplay.signedIn", "Signed in with Discord: your next games use online dice again." },
      { "ui.fairplay.banned", "Online dice: your Discord account is banned from the Vassal Integration Services Discord, so it can't use online dice. Your rolls are made on this computer and marked ⚠ in the log. Ask the module's maintainer if you think this is a mistake." },
      { "ui.fairplay.bannedWhy", "this Discord account is banned from online dice" },
      { "ui.signin.twoPlayers", "To play other people, sign in with Discord first. Solo games and games against the computer don't need it." },
      { "ui.signin.notNow", "Not now" },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }
  /** The module's word for key, else English. */
  public static String t(Strings strings, String key, Object... args) {
    String v = null;
    try { if (strings != null) v = strings.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key) && !v.startsWith("!") && !v.startsWith("??")) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : java.text.MessageFormat.format(en.replace("'", "''"), args);
  }

  public static boolean signIn(Throwable e) { return e instanceof DiceService.Refused && ((DiceService.Refused) e).signIn(); }
  public static boolean banned(Throwable e) { return e instanceof DiceService.Refused && ((DiceService.Refused) e).banned(); }
  /** The words for a refusal in a "not used ({0})" line: ours for sign-in and bans, else the service's or the network's. */
  public static String why(Strings s, Throwable e) {
    if (signIn(e)) return t(s, "ui.fairplay.signInWhy");
    if (banned(e)) return t(s, "ui.fairplay.bannedWhy");
    return e == null ? "" : String.valueOf(e.getMessage());
  }

  private static boolean offered, toldBanned;

  /**
   * A refused new game or roll, on the event thread: handles sign-in (offered once a session) and bans (a chat line
   * once a session) and returns true; anything else is left to the caller (false). signedIn: run on the event thread
   * once the player has signed in from the offer (for example, to let the game register with the service again).
   */
  public static boolean refused(Throwable e, Component near, Strings s, Runnable signedIn) {
    if (banned(e)) {
      if (!toldBanned) { toldBanned = true; warn(t(s, "ui.fairplay.banned")); }
      return true;
    }
    if (!signIn(e)) return false;
    if (offered) return true;
    offered = true;
    Object[] options = { t(s, "ui.fairplay.signInYes"), t(s, "ui.fairplay.signInNo") };
    int a = JOptionPane.showOptionDialog(near, t(s, "ui.fairplay.signInAsk"), t(s, "ui.fairplay.secureTitle"),
        JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
    if (a == 0) window(near, s, () -> { warn(t(s, "ui.fairplay.signedIn")); if (signedIn != null) signedIn.run(); });
    return true;
  }

  /**
   * A game with another player needs both signed in (Mark, 31 Dec 2026: "make it mandatory"; docs/fair-play.md rule 14):
   * go runs on the event thread at once when this computer is signed in, else after the player has signed in from the
   * offer made here. Not now: go never runs, and notNow (may be null) does. On the event thread; never for a solo game or
   * one against the computer, nor to open a game begun before.
   */
  public static void gate(Component near, Strings s, Runnable go, Runnable notNow) {
    if (AccountIdentity.get().signedIn()) { go.run(); return; }
    offer(near, s, go, notNow);
  }
  /** The offer alone: for a seat the service refused (401), whatever this computer thinks of its sign-in. */
  public static void offer(Component near, Strings s, Runnable signedIn, Runnable notNow) {
    Object[] options = { t(s, "ui.fairplay.signInYes"), t(s, "ui.signin.notNow") };
    int a = JOptionPane.showOptionDialog(near, "<html><body style='width:340px'>" + t(s, "ui.signin.twoPlayers") + "</body></html>", t(s, "ui.signin.title"),
        JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
    if (a != 0) { if (notNow != null) notNow.run(); return; }
    show(near, s, () -> { if (AccountIdentity.get().signedIn()) signedIn.run(); else if (notNow != null) notNow.run(); });
  }

  /**
   * Tools › Sign in with Discord…: the sign-in window. Modal; on closing, the sign-in is checked off the event thread and
   * signedIn runs on the event thread if this computer is now signed in.
   */
  public static void window(Component near, Strings s, Runnable signedIn) {
    final boolean was = AccountIdentity.get().signedIn();
    show(near, s, () -> { if (AccountIdentity.get().signedIn() && !was && signedIn != null) signedIn.run(); });
  }
  /** The window; closed runs on the event thread once the sign-in has been checked after it closes (or could not be). */
  private static void show(Component near, Strings s, Runnable closed) {
    final String url = DiceService.url;
    final AccountIdentity ai = AccountIdentity.get();
    JPanel p = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(4, 4, 4, 4); c.fill = GridBagConstraints.HORIZONTAL;
    JLabel status = new JLabel(t(s, "ui.signin.checking"));
    ReadableButton link = new ReadableButton(t(s, "ui.signin.link")), unlink = new ReadableButton(t(s, "ui.signin.unlink")), refresh = new ReadableButton(t(s, "ui.signin.refresh"));
    link.setEnabled(false); unlink.setEnabled(false);
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); row.add(link); row.add(unlink); row.add(refresh);
    // said before the button is pressed (Marc, tester, 22 Dec 2026: the browser asked for a password he had forgotten, as
    // he always uses the Discord app)
    p.add(status, c); c.gridy++; p.add(new JLabel(t(s, "ui.signin.browser")), c); c.gridy++; p.add(row, c); c.gridy++; p.add(new JLabel(t(s, "ui.signin.why")), c);
    // the secret of the identity new seats are taken with: the account's when signed in, else this computer's own
    final java.util.function.Supplier<String> secret = () -> AccountIdentity.serviceSecret(ai.current());
    Runnable load = () -> new Thread(() -> {
      try {
        ai.refresh(url);
        RoomLink.Notes n = RoomLink.Notes.me(url, secret.get());
        SwingUtilities.invokeLater(() -> {
          String who = n.name != null ? n.name : n.discordName;
          status.setText(!n.enabled ? t(s, "ui.signin.notSetUp") : n.linked ? t(s, "ui.signin.signedInAs", who == null ? "?" : who) : t(s, "ui.signin.notSignedIn"));
          link.setEnabled(n.enabled && !n.linked); unlink.setEnabled(n.linked);
        });
      } catch (Exception e) { SwingUtilities.invokeLater(() -> { status.setText(t(s, "ui.signin.failed", reason(e))); link.setEnabled(false); unlink.setEnabled(false); }); }
    }, "ccue-signin").start();
    Window owner = near == null ? null : near instanceof Window ? (Window) near : SwingUtilities.getWindowAncestor(near);
    final JDialog dialog = new JDialog(owner, t(s, "ui.signin.title"), Dialog.ModalityType.APPLICATION_MODAL);
    // once the browser is open, the sign-in is looked for every few seconds, and the window closes by itself when it comes
    // (Marc, tester, 22 Dec 2026: it looked as if it had not connected until he pressed the button; Mark: carry on by itself)
    final java.util.concurrent.atomic.AtomicBoolean asking = new java.util.concurrent.atomic.AtomicBoolean(), seen = new java.util.concurrent.atomic.AtomicBoolean();
    final int[] ticks = { 0 };
    final javax.swing.Timer watch = new javax.swing.Timer(3000, null);
    watch.addActionListener(ev -> {
      if (!dialog.isDisplayable() || ++ticks[0] > 200) { watch.stop(); return; }   // ten minutes at most
      if (!asking.compareAndSet(false, true)) return;
      new Thread(() -> {
        try {
          ai.refresh(url);
          RoomLink.Notes n = RoomLink.Notes.me(url, secret.get());
          if (n.linked && seen.compareAndSet(false, true)) SwingUtilities.invokeLater(() -> {
            watch.stop();
            String who = n.name != null ? n.name : n.discordName;
            status.setText(t(s, "ui.signin.signedInAs", who == null ? "?" : who)); link.setEnabled(false); unlink.setEnabled(true);
            javax.swing.Timer shut = new javax.swing.Timer(1800, x -> dialog.dispose()); shut.setRepeats(false); shut.start();
          });
        } catch (Exception e) { LOG.log(Level.FINE, "sign-in watch", e); }
        finally { asking.set(false); }
      }, "ccue-signin-watch").start();
    });
    link.addActionListener(e -> new Thread(() -> {
      try { String u = RoomLink.Notes.linkUrl(url, AccountIdentity.serviceSecret(ai.local()), ccue.engine.Fair.SERVICE_MODULE); SwingUtilities.invokeLater(() -> { VASSAL.tools.BrowserSupport.openURL(u); status.setText(t(s, "ui.signin.opened")); ticks[0] = 0; watch.start(); }); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> status.setText(t(s, "ui.signin.failed", reason(ex)))); }
    }, "ccue-signin").start());
    unlink.addActionListener(e -> new Thread(() -> {
      try { RoomLink.Notes.unlink(url, secret.get()); ai.signedOut(); } catch (Exception ex) { LOG.log(Level.INFO, "unlink", ex); }
      load.run();
    }, "ccue-signin").start());
    refresh.addActionListener(e -> load.run());
    load.run();
    ReadableButton close = new ReadableButton(t(s, "ui.signin.close")); close.addActionListener(e -> dialog.dispose());
    JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6)); foot.add(close);
    JPanel root = new JPanel(new BorderLayout()); root.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
    root.add(p, BorderLayout.CENTER); root.add(foot, BorderLayout.SOUTH);
    dialog.setContentPane(root); dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.getRootPane().setDefaultButton(close);
    dialog.pack(); dialog.setLocationRelativeTo(near);
    dialog.setVisible(true);
    watch.stop();
    new Thread(() -> {
      try { ai.refresh(url); } catch (Exception e) { LOG.log(Level.FINE, "sign-in check", e); }
      SwingUtilities.invokeLater(closed);
    }, "ccue-signin").start();
  }

  /** The sign-in checked once as the module opens, so a game started at once sends the right secret. Off the event thread. */
  public static void checkAtStart() {
    new Thread(() -> { try { AccountIdentity.get().refresh(DiceService.url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check at start", e); } }, "ccue-signin-start").start();
  }

  static String reason(Exception e) {
    if (e instanceof DiceService.Refused) return e.getMessage();
    return e instanceof java.net.ConnectException || e instanceof java.net.http.HttpTimeoutException ? "no connection" : String.valueOf(e.getMessage());
  }
  private static void warn(String s) { try { VASSAL.build.GameModule.getGameModule().warn(s); } catch (RuntimeException e) { LOG.info(s); } }
}
