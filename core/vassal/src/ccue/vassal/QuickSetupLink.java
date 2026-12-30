package ccue.vassal;

import VASSAL.build.GameModule;
import VASSAL.configure.StringConfigurer;
import VASSAL.preferences.Prefs;
import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import ccue.setup.SetupStrings;
import ccue.ui.QuickSetup;
import ccue.ui.Strings;
import java.awt.Window;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.JDialog;

/**
 * The Quick setup in VASSAL (docs/quick-setup.md). Module preferences only; VASSAL's own settings (its Name, mute and
 * hover delay) are never changed.
 * <ul>
 *   <li>{@code <prefix>.QUICK_SETUP}: the last answers (hidden). Empty until the setup has been answered or skipped once.</li>
 *   <li>The names, also on the game's System tab (Mark, 22 Nov 2026: "they will need to be in Vassal prefs"):
 *       {@code <prefix>.NAME_IN_GAMES}, {@code .ID_CCNNET}, {@code .ID_BGG} and {@code .ID_VASSAL_FORUM}.
 *       Public user names, kept on this computer. Never VASSAL's getUserId(), which is the player's password.
 *       Signed in with Discord, the name to show in games is the account's Discord name: the field shows it greyed and the
 *       player's own name waits underneath for when they sign out; the Discord name field went in v0.90.0 (sign-in knows
 *       it; Mark, 8 Dec 2026). {@code .ID_DISCORD} is no longer registered, and an old value is left alone.</li>
 * </ul>
 * The preferences file is written on a background thread (nothing slow on the event thread).
 */
public final class QuickSetupLink {
  public static final String[][] NAME_PREFS = {
    { "displayName", "NAME_IN_GAMES", "setup.me.name" }, { "ccnNet", "ID_CCNNET", "setup.me.ccnNet" }, { "bgg", "ID_BGG", "setup.me.bgg" },
    { "vassalForum", "ID_VASSAL_FORUM", "setup.me.vassalForum" } };
  static final ExecutorService SAVER = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "ccue-quicksetup-save"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });

  final String prefix; final Strings strings; final Prefs prefs;

  private QuickSetupLink(String prefix, Strings strings, Prefs prefs) { this.prefix = prefix; this.strings = strings; this.prefs = prefs; }

  /** Registers the preferences: the hidden answers, and the names on {@code systemTab} (the game's "Game System" tab). */
  public static QuickSetupLink install(String prefix, String systemTab, Strings strings) {
    Prefs prefs = GameModule.getGameModule().getPrefs();
    QuickSetupLink l = new QuickSetupLink(prefix, strings, prefs);
    if (prefs.getOption(l.key("QUICK_SETUP")) == null) prefs.addOption(null, new StringConfigurer(l.key("QUICK_SETUP"), null, ""));
    for (String[] n : NAME_PREFS)
      if (prefs.getOption(l.key(n[1])) == null)
        prefs.addOption(systemTab, "displayName".equals(n[0]) ? new NameConfigurer(l.key(n[1]), l.t(n[2]), l.t("setup.me.nameFromDiscord")) : new StringConfigurer(l.key(n[1]), l.t(n[2]), ""));
    SharedSetup.start(prefix);   // another UE module's answers, read in the background (Mark, 29 Dec 2026)
    return l;
  }

  /** The account's name when signed in with Discord, else null. */
  static String accountName() {
    try { String n = AccountIdentity.get().name(); return n == null || n.isEmpty() ? null : n; } catch (RuntimeException e) { return null; }
  }

  /** "Name to show in games" on the System tab: the player's own name, or, signed in with Discord, the account's name
   *  greyed (the stored value is never touched, so it is back when they sign out). Follows sign-in and sign-out live. */
  static final class NameConfigurer extends StringConfigurer {
    final String lockedTip; javax.swing.JPanel wrap; java.awt.Component own; javax.swing.JTextField locked;
    NameConfigurer(String key, String name, String lockedTip) { super(key, name, ""); this.lockedTip = lockedTip; }
    @Override public java.awt.Component getControls() {
      if (wrap == null) {
        own = super.getControls();
        locked = new javax.swing.JTextField(12); locked.setName("setup.field.displayName.locked"); locked.setEditable(false); locked.setFocusable(false); locked.setToolTipText(lockedTip);
        wrap = new javax.swing.JPanel(new java.awt.BorderLayout()); wrap.setOpaque(false);
        try { AccountIdentity.get().onChange.add(() -> javax.swing.SwingUtilities.invokeLater(this::follow)); } catch (RuntimeException e) { /* no account store */ }
        follow();
      }
      return wrap;
    }
    void follow() {
      String a = accountName(); java.awt.Component want = a == null ? own : locked;
      if (a != null) locked.setText(a);
      if (wrap.getComponentCount() == 0 || wrap.getComponent(0) != want) { wrap.removeAll(); wrap.add(want, java.awt.BorderLayout.CENTER); wrap.revalidate(); wrap.repaint(); }
    }
  }

  String key(String k) { return prefix + "." + k; }
  String t(String k, Object... a) { return SetupStrings.t((x, y) -> strings == null ? null : strings.t(x, y), k, a); }
  String value(String k) { Object v = prefs.getValue(key(k)); return v == null ? "" : v.toString(); }

  /** Another UE module's answers on this computer (Mark, 29 Dec 2026: "use another ccue module's entries as a default,
   *  where equivalent"), or null. {@link Profile#startFrom}: this module has no answers of its own (never answered, or
   *  skipped), so its setup starts from them; otherwise the Welcome page only offers them. */
  public Profile suggested() {
    Profile s = SharedSetup.found(prefix, 400);
    if (s != null) { String v = value("QUICK_SETUP"); s.startFrom = v.isEmpty() || "skipped".equals(v); }
    return s;
  }

  /** Whether the setup has been answered or skipped on this computer. */
  public boolean answered() { return !value("QUICK_SETUP").isEmpty(); }
  /** Show it at start-up: on a new install only (Mark, 22 Nov 2026), and only until answered or skipped. The game says
   *  what a new install is (no earlier preferences of its own, e.g. its start-up page never shown). */
  public boolean showAtStart(boolean newInstall) { return newInstall && !answered(); }

  /** The last answers, with the names as they stand in Preferences now (the player may have changed them there). A game
   *  that never ran the setup gets {@link Profile#DEFAULTS}: its {@link QuickSetupGame#current} may read its own
   *  preferences back into the levels instead. */
  public Profile stored() {
    Profile p = Profile.decode(value("QUICK_SETUP"));
    for (String[] n : NAME_PREFS) p.set(n[0], value(n[1]));
    return p;
  }

  /** Stores the answers and the names (values set here, on the event thread; the file written in the background). */
  public void store(Profile p) {
    prefs.setValue(key("QUICK_SETUP"), p == null ? "skipped" : p.encode());
    if (p != null) for (String[] n : NAME_PREFS) prefs.setValue(key(n[1]), p.get(n[0]));
    SAVER.execute(() -> { try { prefs.save(); } catch (Exception e) { /* written again when VASSAL closes */ } });
  }

  /** The boxes the player owns (Profile.owned), or null when the boxes question has not been answered on this computer. */
  public java.util.SortedSet<Integer> owned() { Profile p = stored(); return p.ownedAsked ? p.owned : null; }
  /** Whether to ask the boxes question on its own at start-up: the game asks it, and the Quick setup was answered (or
   *  skipped) before, without it. */
  public boolean askBoxesAtStart(QuickSetupGame game) { return answered() && !game.boxes().isEmpty() && !stored().ownedAsked; }
  /** The boxes question on its own over {@code owner}; on Save only the boxes are stored, and {@code then} gets the
   *  boxes (null when closed). */
  public JDialog askBoxes(Window owner, QuickSetupGame game, Consumer<java.util.SortedSet<Integer>> then) {
    QuickSetupGame withNames = new WithNames(game, this::stored);
    return QuickSetup.boxesDialog(owner, withNames, strings, p -> {
      if (p != null) { Profile s = stored(); s.owned = new java.util.TreeSet<>(p.owned); s.ownedAsked = true; storeAnswers(s); }
      if (then != null) then.accept(p == null ? null : p.owned);
    });
  }
  /** Stores the answers as they are (no names), the file written in the background. */
  void storeAnswers(Profile p) {
    prefs.setValue(key("QUICK_SETUP"), p.encode());
    SAVER.execute(() -> { try { prefs.save(); } catch (Exception e) { /* written again when VASSAL closes */ } });
  }

  /** The name to show in games: the Discord account's name when signed in, else the module's own setting, else
   *  VASSAL's name (read only). */
  public String displayName() {
    String a = accountName(); if (a != null) return a;
    String n = value("NAME_IN_GAMES");
    if (!n.isEmpty()) return n;
    Object v = prefs.getValue(GameModule.REAL_NAME);
    return v == null ? "" : v.toString();
  }

  /** Opens the setup over {@code owner}. On Apply the game's hook sets its preferences, the answers are stored and
   *  {@code then} gets them; on Skip or close nothing changes, the setup counts as answered and {@code then} gets null.
   *  Either way the game shows its About page next. */
  public JDialog open(Window owner, QuickSetupGame game, Function<String, String> privacyT, java.awt.image.BufferedImage picture, Consumer<Profile> then) {
    QuickSetupGame withNames = new WithNames(game, this::stored, this::suggested);
    return QuickSetup.dialog(owner, null, withNames, strings, privacyT, picture, p -> {
      if (p != null || !answered()) store(p);
      if (then != null) then.accept(p);
    });
  }
  /** The game's hook with the names as they stand in Preferences. Every {@code offers…} question is passed on to the
   *  game (QuickSetupLinkTest checks that none is left on the interface's default, as Solo play was in v0.42.0). */
  static final class WithNames implements QuickSetupGame {
    final QuickSetupGame game; final java.util.function.Supplier<Profile> stored, suggested;
    WithNames(QuickSetupGame game, java.util.function.Supplier<Profile> stored) { this(game, stored, () -> null); }
    WithNames(QuickSetupGame game, java.util.function.Supplier<Profile> stored, java.util.function.Supplier<Profile> suggested) { this.game = game; this.stored = stored; this.suggested = suggested; }
    public Profile current() { Profile p = game.current().copy(); Profile s = stored.get(); for (String[] n : NAME_PREFS) p.set(n[0], s.get(n[0])); return p; }
    public void apply(Profile p) { game.apply(p); }
    public boolean offers(Profile.Units u) { return game.offers(u); }
    public boolean offers(Profile.SoloMode m) { return game.offers(m); }
    public boolean offersKeyMoments() { return game.offersKeyMoments(); }
    public boolean offersScreen() { return game.offersScreen(); }
    public String earlierModule(Profile.Earlier e) { return game.earlierModule(e); }
    public boolean prefersV4Look() { return game.prefersV4Look(); }
    public boolean offersOpponent() { return game.offersOpponent(); }
    public boolean offersComputer() { return game.offersComputer(); }
    public boolean offersResults() { return game.offersResults(); }
    public String accountName() { return QuickSetupLink.accountName(); }
    public java.util.List<String> boxes() { return game.boxes(); }
    public boolean hasLessons() { return game.hasLessons(); }
    public Profile suggested() { Profile s = suggested.get(); return s != null ? s : game.suggested(); }
  }
}
