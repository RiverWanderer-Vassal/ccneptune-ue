// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.tournament;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

/**
 * The tournaments a module knows and this player's place in each (docs/tournaments.md, "Players"; from Medieval's
 * pilot, 29-30 Dec 2026). The approved schedules come from the {@link Feed}, fetched at most once a day, else those the
 * module was built with. The player is known by their Discord sign-in; a commandsandcolors.net name is kept with it
 * (Mark, 29 Dec 2026: "associate it to their discord id") and proven by their code in a sign-up post by that name, or
 * by a Tournament Director's confirmation on Discord ({@link SignupProof}). No Vassal and no game rules here: the
 * game supplies its {@link TournamentRules} and fills the hooks below at start.
 */
public final class Players {
  public final String game;
  public final TournamentRules rules;
  /** The game's files for the schedules it was built with (path relative to its scenarios), or null. */
  final Function<String, String> bundled;
  final String index;
  public volatile Feed feed;
  Path dir;

  /**
   * @param game the game's code in schedules ("CCM")
   * @param rules the game's side of the seam
   * @param index the bundled index file's name ("tournaments.txt"), read with {@code bundled}; its lines name the
   *   bundled {@code *.tournament.json} files
   * @param bundled reads a bundled file by name, or returns null
   */
  public Players(String game, TournamentRules rules, String index, Function<String, String> bundled) {
    this.game = game; this.rules = rules; this.index = index; this.bundled = bundled;
  }

  /** Called once at start with a folder of the module's own (the fetched schedules, and the names kept per sign-in). */
  public synchronized void init(Path folder) {
    dir = folder;
    String idx = bundled == null || index == null ? null : bundled.apply(index);
    List<String> names = new ArrayList<>();
    if (idx != null) for (String l : idx.split("\n")) if (l.trim().endsWith(".tournament.json")) names.add(l.trim());
    feed = new Feed(game, folder == null ? null : folder.resolve("fetched"), names.toArray(new String[0]), bundled);
  }
  /** Fetches the approved schedules if a day has passed (call off the event thread). */
  public void refresh() { Feed f = feed; if (f != null) f.refresh(false); }
  public synchronized List<Schedule> schedules() { if (feed == null) init(dir); return feed.schedules(rules); }
  public Schedule byId(String id) { for (Schedule s : schedules()) if (s.id.equals(id)) return s; return null; }

  // ---------------------------------------------------------------- hooks the module fills at start (tests replace them)

  /** This player's ids: {account key, Discord name}, both null when not signed in with Discord (core AccountIdentity). */
  public Supplier<String[]> account = () -> new String[2];
  /** Opens the module's Sign in with Discord window; runs the Runnable once signed in. */
  public Consumer<Runnable> signIn = r -> { };
  /** Opens a web page in the player's browser. */
  public Consumer<String> browse = u -> { try { java.awt.Desktop.getDesktop().browse(new java.net.URI(u)); } catch (Exception e) { } };
  /** Today's date (ISO), for sign-ups. */
  public Supplier<String> today = () -> java.time.LocalDate.now().toString();
  /** A secret of the player's Discord sign-in for a purpose (core Identity.secret), or null when not signed in. */
  public Function<String, byte[]> secret = p -> null;
  /** Reads a web page as text, or null if it can't. */
  public Function<String, String> fetch = this::get;
  /** Berthier's public list of the names registered for a tournament on Discord (the tournament's id follows). */
  public String registry = "https://discord-relay.commandsandcolors.workers.dev/tournaments/";
  /** The User-Agent of the module's page reads. */
  public String userAgent = "CCUltimateEdition";

  /**
   * Where this player stands in a tournament: not signed in; no commandsandcolors.net name yet; not in the players;
   * in the players but their sign-up post isn't shown to be theirs yet (C&amp;C.net tournaments); signed up, waiting
   * for the organiser to publish the players; not registered yet (tournaments run on Discord); playing.
   */
  public enum Who { SIGN_IN, NEED_CCNET, NOT_LISTED, NEED_PROOF, PENDING, REGISTER, PLAYER }
  public Who who(Schedule s) {
    String[] a = account.get();
    if (a == null || a[0] == null) return Who.SIGN_IN;
    if (Schedule.CCNET.equals(s.idKind)) {
      if (ccnetName() == null) return Who.NEED_CCNET;
      // the sign-up post holds their code: signed up. Until the organiser publishes the players (the schedule lists
      // them, and is no placeholder), pending (Mark 29 Dec 2026: "should say pending"; the forum is the sign-up list)
      if (proven(s)) return s.placeholder || s.playerById(ccnetName()) == null ? Who.PENDING : Who.PLAYER;
      return s.playerById(ccnetName()) == null ? Who.NOT_LISTED : Who.NEED_PROOF;
    }
    if (me(s) != null) return Who.PLAYER;
    if (s.placeholder && (registration(s) != null || s.playerById(a[1]) != null)) return Who.PENDING;
    return registration(s) == null && registry != null ? Who.REGISTER : Who.NOT_LISTED;
  }
  /** The tournaments worth a line of their own wherever the list is shown: the player is in it, or may sign up. */
  public boolean mine(Schedule s) {
    Who w = who(s);
    return w == Who.PLAYER || w == Who.PENDING || w == Who.NEED_PROOF || signupOpen(s);
  }
  /** The player's own id for this tournament: their commandsandcolors.net name, or the name they registered (else their Discord name); null if none. */
  public String myId(Schedule s) {
    String[] a = account.get();
    if (a == null || a[0] == null) return null;
    if (Schedule.CCNET.equals(s.idKind)) return ccnetName();
    SignupProof.Registration r = registration(s);
    return r != null ? r.name : a[1];
  }
  /**
   * The listed player this person is, or null: no one else's games are offered. On commandsandcolors.net only once
   * their sign-up post is shown to be theirs. On Discord: the player the schedule lists by their Discord name, or the
   * name they registered with their code (playable before a director confirms it: {@link #unconfirmed}). Never in a
   * placeholder schedule: its pairings are nobody's real games.
   */
  public String me(Schedule s) {
    String[] a = account.get();
    if (a == null || a[0] == null || s.placeholder) return null;
    if (Schedule.CCNET.equals(s.idKind)) { Schedule.Player p = s.playerById(ccnetName()); return p != null && proven(s) ? p.name : null; }
    Schedule.Player p = s.playerById(a[1]);
    if (p != null) return p.name;
    SignupProof.Registration r = registration(s);
    if (r != null) for (Schedule.Player x : s.players) if (SignupProof.key(x.name).equals(SignupProof.key(r.name))) return x.name;
    return null;
  }
  /** Playing under a name registered on Discord that no Tournament Director has confirmed yet. */
  public boolean unconfirmed(Schedule s) {
    if (Schedule.CCNET.equals(s.idKind)) return false;
    String[] a = account.get();
    if (a == null || a[0] == null || s.playerById(a[1]) != null) return false;
    SignupProof.Registration r = registration(s);
    return r != null && !r.confirmed;
  }
  /** This player's code for the tournament ("UE-7KQ2MD"): the same on every computer they sign in on; null when not signed in. */
  public String code(Schedule s) { byte[] k = secret.apply(SignupProof.PURPOSE + s.id); return k == null ? null : SignupProof.codeOf(k); }
  /** The name registered on Discord with this player's code, or null (none, or the list hasn't been read). */
  public SignupProof.Registration registration(Schedule s) {
    String c = code(s);
    return c == null ? null : SignupProof.byCode(regs.get(s.id), c);
  }
  /** The commandsandcolors.net name is shown to be this player's: their code in a post by it, or a director's confirmation. */
  public boolean proven(Schedule s) {
    String n = ccnetName(), c = code(s); String[] a = account.get();
    if (n == null || c == null) return false;
    if ((SignupProof.key(n) + "|" + c).equals(props().getProperty("proof." + a[0] + "." + s.id))) return true;
    SignupProof.Registration r = registration(s);
    return r != null && r.confirmed && SignupProof.key(r.name).equals(SignupProof.key(n));
  }
  public final Map<String, List<SignupProof.Registration>> regs = new java.util.concurrent.ConcurrentHashMap<>();
  final Set<String> checked = java.util.concurrent.ConcurrentHashMap.newKeySet();
  /** Looked already for this sign-in since the module started (looked at by itself when the tournament is opened, after
   *  a sign-in and after a name is entered; never on a timer). */
  public boolean checked(Schedule s) { String[] a = account.get(); return a != null && a[0] != null && checked.contains(a[0] + "|" + s.id); }
  /** The names whose posts hold this player's code, when more than one does (the player picks theirs); else empty. */
  public final Map<String, List<String>> candidates = new java.util.concurrent.ConcurrentHashMap<>();
  /** Whether {@link #check} has something to look for now: the Discord list, or the forum for this player's post. */
  public boolean worthChecking(Schedule s) {
    if (code(s) == null) return false;
    if (registry != null) return true;
    return Schedule.CCNET.equals(s.idKind) && s.links.get("forum") != null && !proven(s);
  }
  /**
   * Looks again, off the event thread: the names registered on Discord, and for a commandsandcolors.net tournament
   * the forum thread for a post by the player's name holding their code (remembered once found).
   */
  public void check(Schedule s) {
    String code = code(s); String[] a = account.get();
    if (code == null || a == null || a[0] == null) return;
    checked.add(a[0] + "|" + s.id);
    if (registry != null) { String j = fetch.apply(registry + s.id); if (j != null) regs.put(s.id, SignupProof.registrations(j)); }
    String name = ccnetName(), url = s.links.get("forum");
    if (!Schedule.CCNET.equals(s.idKind) || url == null || proven(s)) return;
    // every post holding the player's code, on every page: their name is the author's (so on another computer, with
    // no name entered yet, it is found again: the code is the same everywhere; Mark, 30 Dec 2026)
    String html = fetch.apply(url);
    List<String> authors = new ArrayList<>(SignupProof.authorsWithCode(html, code));
    for (String u : SignupProof.otherPages(html, url, 20)) for (String x : SignupProof.authorsWithCode(fetch.apply(u), code)) {
      boolean have = false; for (String y : authors) have |= SignupProof.key(y).equals(SignupProof.key(x));
      if (!have) authors.add(x);
    }
    candidates.remove(s.id);
    if (name == null) {
      if (authors.size() == 1) { name = authors.get(0); setCcnetName(name); checked.add(a[0] + "|" + s.id); }
      else { if (authors.size() > 1) candidates.put(s.id, authors); return; }   // more than one: the player says which is theirs
    }
    for (String x : authors) if (SignupProof.key(x).equals(SignupProof.key(name))) {
      Properties p = props(); p.setProperty("proof." + a[0] + "." + s.id, SignupProof.key(name) + "|" + code); save(p);
      return;
    }
  }
  String get(String url) {
    try {
      java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
      c.setConnectTimeout(8000); c.setReadTimeout(12000); c.setRequestProperty("User-Agent", userAgent);
      if (c.getResponseCode() != 200) return null;
      try (java.io.InputStream in = c.getInputStream()) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
        while ((n = in.read(b)) > 0 && o.size() < 4_000_000) o.write(b, 0, n);
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
      }
    } catch (Exception e) { return null; }
  }
  /** The commandsandcolors.net name entered with the current Discord sign-in, or null. */
  public String ccnetName() {
    String[] a = account.get(); if (a == null || a[0] == null) return null;
    String n = props().getProperty("ccnet." + a[0]);
    return n == null || n.trim().isEmpty() ? null : n.trim();
  }
  public void setCcnetName(String name) {
    String[] a = account.get(); if (a == null || a[0] == null) return;
    Properties p = props(); p.setProperty("ccnet." + a[0], name == null ? "" : name.trim()); save(p);
    checked.removeIf(k -> k.startsWith(a[0] + "|"));   // a new name: look again by itself
  }
  public boolean signupOpen(Schedule s) { return s.signupOpen(today.get()); }
  Properties props() {
    Properties p = new Properties();
    if (dir != null) try { p.load(new java.io.StringReader(new String(Files.readAllBytes(dir.resolve("players.properties")), StandardCharsets.UTF_8))); } catch (java.io.IOException ignored) { }
    return p;
  }
  void save(Properties p) {
    if (dir == null) return;
    try { Files.createDirectories(dir); java.io.StringWriter w = new java.io.StringWriter(); p.store(w, "commandsandcolors.net names by Discord sign-in"); Files.write(dir.resolve("players.properties"), w.toString().getBytes(StandardCharsets.UTF_8)); } catch (java.io.IOException ignored) { }
  }
}
