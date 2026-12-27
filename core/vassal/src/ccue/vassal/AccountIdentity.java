package ccue.vassal;

import ccue.engine.Fair;
import ccue.table.Identity;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The player's identity in UE games (Mark, 8 Dec 2026, thread "Use Discord sign-in as player identity"; docs/rooms.md,
 * "One identity per player"). Two identities live side by side:
 * <ul>
 *   <li>the <b>computer's own</b> ({@link Identity#PREF}), made once on this computer: games seated with it before (or
 *       without Discord) keep using it;</li>
 *   <li>the <b>account identity</b>, made from the seed the player's Discord account holds on the service
 *       ({@link Identity#fromSeed}): the same on every computer signed in as that player.</li>
 * </ul>
 * Signed in with Discord, new seats (turn-based rooms, real-time tables) are taken with the account identity, and the
 * player's name is their account name. Vassal's own name and password (Preferences › Personal) are never read for this
 * and never changed: they stay the player's own, for v4 games, the emulated v4 player and older UE games. Signing out
 * (Unlink) stops new seats using the account; seats already taken with it stay usable here (the seed is kept).
 *
 * <p>Network calls ({@link #refresh}) run off the event thread. Never VASSAL's getUserId() (the password).
 */
public final class AccountIdentity {
  /** Hidden preference: "1\t&lt;seed hex&gt;\t&lt;on|off&gt;\t&lt;account name&gt;". */
  public static final String PREF = "ccue.table.account";
  /** Purpose of the secret behind the real-time roster id ({@link #rosterId}). */
  static final String ROSTER_PURPOSE = "ccroster1";
  /** Roster ids made from an account identity start with this; a Vassal password never should. */
  public static final String ROSTER_PREFIX = "ue1:";

  private final Function<String, String> get; private final BiConsumer<String, String> put;
  private volatile Identity local, account; private volatile boolean on; private volatile String name;
  /** Told (on any thread) when the account identity is first adopted on this computer, or signed in or out. */
  public final List<Runnable> onChange = new CopyOnWriteArrayList<>();

  public AccountIdentity(Function<String, String> get, BiConsumer<String, String> put) {
    this.get = get; this.put = put;
    String s = get.apply(PREF);
    if (s != null) {
      String[] p = s.split("\t", -1);
      if (p.length >= 3 && "1".equals(p[0]) && p[1].matches("[0-9a-f]{64}")) {
        try { account = Identity.fromSeed(unhex(p[1])); seedHex = p[1]; on = "on".equals(p[2]); name = p.length > 3 && !p[3].isEmpty() ? p[3] : null; }
        catch (RuntimeException e) { account = null; }
      }
    }
  }

  /** The module's one instance, on VASSAL's preferences (hidden options: no tab, no editor). */
  private static volatile AccountIdentity instance;
  public static AccountIdentity get() {
    AccountIdentity a = instance;
    if (a != null) return a;
    synchronized (AccountIdentity.class) {
      if (instance == null) {
        VASSAL.preferences.Prefs prefs = VASSAL.build.GameModule.getGameModule().getPrefs();
        for (String k : new String[] { Identity.PREF, PREF })
          if (prefs.getOption(k) == null) prefs.addOption(null, new VASSAL.configure.StringConfigurer(k, null, ""));
        instance = new AccountIdentity(k -> { Object v = prefs.getValue(k); return v == null || v.toString().isEmpty() ? null : v.toString(); },
          (k, v) -> { prefs.setValue(k, v); try { prefs.save(); } catch (Exception e) { /* written again on exit */ } });
      }
      return instance;
    }
  }

  /** This computer's own identity (made the first time). */
  public Identity local() {
    Identity l = local;
    if (l == null) local = l = Identity.load(get, put);
    return l;
  }
  /** The account identity, or null when this computer has never been signed in with Discord. */
  public Identity account() { return account; }
  /** Signed in with Discord now (the account identity takes new seats). */
  public boolean signedIn() { return on && account != null; }
  /** The identity new seats are taken with: the account's when signed in, else this computer's own. */
  public Identity current() { return signedIn() ? account : local(); }
  /** The account's player name (its Discord name, or the one the player chose), or null when not signed in. */
  public String name() { return signedIn() ? name : null; }

  /** The secret the service knows an identity by (RoomLink.Notes; never the Vassal password). */
  public static String serviceSecret(Identity id) { return RoomLink.Notes.secret(id.secret(RoomLink.Notes.PURPOSE)); }

  /**
   * The id a real-time table's roster holds for this player's seats when signed in (VASSAL's PlayerRoster playerId),
   * the same on every computer: {@value #ROSTER_PREFIX} + 32 hex digits of a secret of the account identity. Saved
   * games carry it, like any roster id, but it is not a password and gives nothing outside UE games. Null without one.
   */
  public String rosterId() { Identity a = account; return a == null ? null : rosterIdOf(a); }
  static String rosterIdOf(Identity a) { return ROSTER_PREFIX + Fair.hex(a.secret(ROSTER_PURPOSE)).substring(0, 32); }

  /**
   * Asks the service whether this computer is signed in with Discord, and the first time it is, takes the account
   * identity: fetches the seed, makes the identity, and links it to the same account. Off the event thread. Returns
   * true when anything changed (then {@link #onChange} has been told).
   */
  public boolean refresh(String serviceUrl) throws Exception {
    boolean wasOn = signedIn(); String wasName = name; Identity wasAccount = account;
    if (account != null) {
      RoomLink.Notes n = RoomLink.Notes.me(serviceUrl, serviceSecret(account));
      if (n.linked) { store(seedHex, account, true, n.name != null ? n.name : n.discordName); return changed(wasOn, wasName, wasAccount); }
    }
    String ls = serviceSecret(local());
    RoomLink.Notes n = RoomLink.Notes.me(serviceUrl, ls);
    if (!n.linked) { if (account != null) store(seedHex, account, false, name); return changed(wasOn, wasName, wasAccount); }
    byte[] seed = RoomLink.Players.identitySeed(serviceUrl, ls);
    Identity a = Identity.fromSeed(seed);
    RoomLink.Players.adopt(serviceUrl, ls, serviceSecret(a));
    store(Fair.hex(seed), a, true, n.name != null ? n.name : n.discordName);
    return changed(wasOn, wasName, wasAccount);
  }
  private boolean changed(boolean wasOn, String wasName, Identity wasAccount) {
    boolean c = wasOn != signedIn() || wasAccount != account || (wasName == null ? name != null : !wasName.equals(name));
    if (c) for (Runnable r : onChange) try { r.run(); } catch (RuntimeException e) { /* a listener's problem */ }
    return c;
  }
  /** Signed out here (Unlink): new seats go back to this computer's own identity; the seed stays for seats taken with it. */
  public void signedOut() {
    if (account == null) return;
    boolean was = signedIn(); store(seedHex, account, false, name);
    if (was) for (Runnable r : onChange) try { r.run(); } catch (RuntimeException e) { /* a listener's problem */ }
  }

  private volatile String seedHex;
  private void store(String seedHex, Identity a, boolean on, String name) {
    this.seedHex = seedHex; account = a; this.on = on; this.name = name;
    put.accept(PREF, "1\t" + seedHex + "\t" + (on ? "on" : "off") + "\t" + (name == null ? "" : name.replace('\t', ' ').replace('\n', ' ')));
  }
  /** Takes the account identity from a seed (tests, and a harness that stands in for the service). */
  public Identity adoptSeed(byte[] seed, boolean on, String name) {
    Identity a = Identity.fromSeed(seed); store(Fair.hex(seed), a, on, name); return a;
  }

  static byte[] unhex(String h) { byte[] b = new byte[h.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); return b; }
}
