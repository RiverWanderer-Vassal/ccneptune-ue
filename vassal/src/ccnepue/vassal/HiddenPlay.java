// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import ccnepue.engine.Action;
import ccnepue.engine.Game;
import ccnepue.engine.HiddenHands;
import ccnepue.engine.Scenario;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.AccountIdentity;
import ccue.vassal.HandService;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * This computer's part in hidden hands (engine: ccnepue.engine.HiddenHands; cc-ue-core docs/fair-play.md rule 13; ported
 * Core standard hands.allCards (v0.216.2, "Hidden hands protect every card"): Neptune's only deck is the Command cards,
 * all dealt locked; harness/ccnepue/engine/HiddenCardsCheck finds no unseen card in the save, log, commands or screen.
 * from CCN UE's HiddenPlay, ccnapoleonics-ue PR 262). The
 * fair play service deals each Command card locked to its seat; this class holds the seat's key, opens this player's
 * own cards (kept in memory only, never in a save or log), asks the service for what an action needs (a deal, a card a
 * rule shows, cards back for a reshuffle), and at the end of the game asks for every card to be published so replays,
 * films and reports show them.
 *
 * <p>The seat's key comes from the player's table identity ({@link AccountIdentity}: the account's when signed in with
 * Discord, so the same on every computer; else this computer's own), never from Vassal's password. Every network call is
 * made off the event thread.
 */
final class HiddenPlay {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HiddenPlay.class);
  /** What this class needs of the module (a harness plays two of these against the real service: HiddenServiceCheck). */
  interface Host {
    Game game();
    /** The identities this player may hold a seat with, the current one first. */
    List<Identity> identities();
    void busy(boolean on);
    /** The note shown meanwhile to a click refused while busy (an i18n key). */
    void waitsFor(String key);
    void flash(String s);
    /** Something the player must see (a window of its own). */
    void warn(String s);
    /** The same, with a line for both players in the chat and the log. */
    default void warn(String s, String line) { warn(s); }
    /** This player's name, for such a line. */
    default String me() { return ""; }
    /** The service gives this seat only to a signed-in player: offers to sign in, then runs once this player has. */
    default void signIn(Runnable then) { }
    void refresh();
    /** This computer's side now (the roster), or null. */
    default Side mySide() { return null; }
    /** Applies an action here and sends it to everyone. */
    void act(Action a);
  }
  private final Host m;
  HiddenPlay(Host m) { this.m = m; }
  /** The module as the host. */
  static Host of(CCNepUEModule m) {
    return new Host() {
      @Override public Game game() { return m.game; }
      @Override public List<Identity> identities() {
        AccountIdentity ai = AccountIdentity.get(); List<Identity> ids = new ArrayList<>(); ids.add(ai.current());
        if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
        return ids;
      }
      @Override public void busy(boolean on) { m.serviceBusy = on; }
      @Override public void waitsFor(String key) { m.waitKey = key; }
      @Override public void flash(String s) { m.panelFlash(s); }
      @Override public void warn(String s) {
        m.panelFlash(s);
        ccue.vassal.HandWarning.window(m.holder, ccnepue.ui.I18n.t("ui.browser.hiddenHands"), s);
      }
      @Override public void warn(String s, String line) { ccue.vassal.HandWarning.line(line); warn(s); }
      @Override public String me() { return CCNepUEModule.localName(); }
      @Override public void signIn(Runnable then) { ccue.vassal.FairPlaySignIn.offer(m.holder, ccnepue.ui.I18n::t, then, null); }
      @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
      @Override public Side mySide() { return m.mySide(); }
      @Override public void act(Action a) { m.actLocal(a); }
    };
  }

  /** The game, seat and key this computer holds now. */
  private String gid; private Side side; private volatile Hands.SeatKey key;
  /** This player's cards opened so far (and every card once published): k to {card, salt}. Memory only. */
  private final Map<Integer, String[]> open = new ConcurrentHashMap<>();
  private volatile boolean published, claiming, leaving, fetching, finishing, reseating;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;
  /** When to ask for the seat's hand again after the dice site was busy or gave no answer (core ClaimRetry, v0.247.0):
   *  a busy site is never taken as a refusal. A new one for each game opened. */
  volatile ccue.vassal.ClaimRetry retry = new ccue.vassal.ClaimRetry();
  /** The seat is refused until this player signs in with Discord (docs/fair-play.md rule 14). */
  private static final String SIGN_IN = "sign in";
  /** Whether this computer was signed in when the seat was refused: a sign-in since then claims it again. */
  private volatile boolean refusedSignedIn;
  /** Refused for want of a sign-in: offered (once), and the seat claimed again when it is done. */
  private void signInFirst(String game) {
    m.flash(ccnepue.ui.I18n.t("ui.hidden.signIn"));
    m.signIn(() -> { if (game.equals(gid)) { claimRefused = null; refresh(); } });
  }
  /** The deals this game never used, as last seen (-1: the game has just come up), and whether the deck was found wrong. */
  private int unusedSeen = -1; private boolean deckTold;
  /** A card was asked for and never dealt since this was last looked at: both players see it (Mark, 31 Dec 2026; the
   *  battle log has the line). */
  private void unusedLook(Game g) {
    int n = g.hiddenUnused(); boolean more = unusedSeen >= 0 && n > unusedSeen; unusedSeen = n;
    if (more && !seatless()) SwingUtilities.invokeLater(() -> m.warn(ccnepue.ui.I18n.t("ui.hidden.early")));
  }

  // ---------------------------------------------------------------- start

  /** Whether a new game with these options would use hidden hands: two sides, the service, not against the computer,
   *  not switched off for a casual game, and a format the engine supports. */
  static boolean wanted(Scenario sc, Set<String> options, boolean sides) {
    if (!SERVICE_SHOWS_WEATHER) return false;
    if (!sides || options.contains(NO_OPTION)) return false;
    for (String o : options) if (o.startsWith("AI:") || o.equals("SOLO")) return false;
    try {
      Set<String> o = new TreeSet<>(options); o.removeIf(x -> x.startsWith("DICE:") || x.equals(HiddenHands.OPTION));
      Game probe = new Game(sc); probe.start(o);
      return HiddenHands.supported(probe);
    } catch (RuntimeException e) { return false; }
  }
  /** Neptune's Swell and Squall take effect the moment they are drawn (NEP.Q18), so the service must deal them face up
   *  (shown on its public record as they are dealt). Hidden hands are offered only once the service does. */
  static final boolean SERVICE_SHOWS_WEATHER = !"false".equals(System.getProperty("ccnepue.hiddenHands"));   // the service deals them face up from 0.6.63; on again from 0.0.96 once the two-copy test passed (live, by email, a 0.0.95 game carried over)
  // (fairplay-service PR 100); switched off for new games (coordinator, 31 Dec 2026) until the bot test of Napoleonics'
  // faults has passed on the module and Mark has seen it: -Dccnepue.hiddenHands=true offers them again
  /** The start option a player ticks off for a casual game (Mark, 22 Nov 2026: on by default with the service's dice). */
  static final String NO_OPTION = "NO_HIDDEN_HANDS";

  /** Registers a new game for hidden hands (blocks: call off the event thread): its deck and the two seats. */
  static void register(String gid, Scenario sc, Set<String> options) throws Exception {
    String starter = HandService.newStarter();
    List<HandService.Seat> seats = new ArrayList<>();
    for (Side s : Side.values()) seats.add(new HandService.Seat(Game.hiddenSeat(s), s.name(), false));
    if (HandService.registerByRoll(gid, HiddenHands.deckOf(sc, options), seats, starter, null)) TIED.add(gid);
    STARTERS.put(gid, starter);
  }
  private static final Set<String> TIED = ConcurrentHashMap.newKeySet();
  /** Whether the service ties the cards of a game just registered here to the dice: the start option to add then. */
  static boolean tied(String gid) { return TIED.contains(gid); }
  /** The token of the computer that starts a game, until it is dealt (memory only). */
  private static final Map<String, String> STARTERS = new ConcurrentHashMap<>();
  /** This player's seat of a game just registered, claimed before it is dealt (blocks: off the event thread), so nobody
   *  gets to their hand first. Throws when the service refuses. */
  Hands.SeatKey claimNew(String gid, Side me) throws Exception {
    Hands.SeatKey sk = keyOf(m.identities().get(0), Fair.SERVICE_MODULE, gid); HandService.Claim c = HandService.claim(gid, Game.hiddenSeat(me), sk);
    if (!Hands.claimSigned(Fair.SERVICE_MODULE, gid, c.seat, c.pub, c.sig)) throw new IllegalStateException("the service's answer does not check out");
    return sk;
  }
  /** The new game's key taken over before its opening is dealt (event thread). */
  void starting(String game, Side me, Hands.SeatKey got) { switchTo(game, me); key = got; }
  /** Another game on this computer: nothing of the last one is kept. */
  private void switchTo(String game, Side me) {
    gid = game; side = me; key = null; open.clear(); unusedSeen = -1; deckTold = false; published = false; claimRefused = null; retry = new ccue.vassal.ClaimRetry(); lastDeal = 0; watcher = new ccue.vassal.HandWatch(); lastWatch = 0; watchedAt = -1;
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  private boolean seatless() { return side == null; }
  void attach(Game g, Side me) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame();
    if (!id.equals(gid) || me != side) switchTo(id, me);
    g.hiddenView(this::opener, me, published);
    if (SIGN_IN.equals(claimRefused) && !refusedSignedIn && ccue.vassal.AccountIdentity.get().signedIn()) claimRefused = null;
    claimIfDue(g.hiddenModule(), id, me);
    unusedLook(g); watch(g);
    if (!published && g.hiddenPublished()) {   // the other computer recorded every card: they are in the game itself
      for (Map.Entry<Integer, String[]> e : g.hiddenShown().entrySet()) open.put(e.getKey(), e.getValue());
      published = true; g.hiddenView(this::opener, me, true);
    }
    if (!published && g.phase() == Game.Phase.OVER && !finishing && System.currentTimeMillis() - finishTried >= FINISH_MS) finish(id, me);
  }
  /** Before this player changes seat by their own choice (another side, or to watch): run what it returns afterwards, and
   *  the seat they left is given up, for the next signed-in player who takes it (Mark, 31 Dec 2026: "that's ok"). */
  Runnable leaving() {
    final String game = gid; final Side was = side; final Hands.SeatKey sk = key;
    if (game == null || was == null || sk == null || published) return () -> { };
    return () -> {
      Game g = m.game();
      if (m.mySide() == was || g == null || !g.hiddenHands() || !game.equals(g.hiddenGame()) || g.phase() == Game.Phase.OVER) return;
      leaving = true;
      new Thread(() -> {
        try { HandService.release(game, Game.hiddenSeat(was), sk); } catch (Exception e) { LOG.info("CCNepUE: hidden hands: seat not given up (" + e + ")"); }
        SwingUtilities.invokeLater(() -> { leaving = false; refresh(); });
      }, "ccnepue-hands-leave").start();
    };
  }
  /** This computer's card k, opened with the seat's key (or published), or null. */
  String[] opener(int k) {
    String[] o = open.get(k);
    if (o != null) return o;
    Game g = m.game(); Hands.SeatKey sk = key;
    Side now = m.mySide();
    if (now != null && now != side && g != null && !reseating) {   // the seat was taken since the last refresh (Vassal's own Choose side when joining a room, or a seat changed): take it up, claim and refresh (Medieval's two-copy test, 31 Dec 2026)
      reseating = true; SwingUtilities.invokeLater(() -> { reseating = false; Game gg = m.game(); if (gg != null) { attach(gg, m.mySide()); m.refresh(); } });
      return null;
    }
    if (g == null || sk == null || !g.hiddenHands() || g.hiddenOwner(k) != side) return null;
    Hands.Slot s = g.hiddenSlot(k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(); return null; }   // dealt before this seat was claimed: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), gid, k, Game.hiddenSeat(side)));
      o = new String[] { c.card, c.salt }; open.put(k, o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCNepUE: hidden hands: card " + k + " does not open: " + e.getMessage()); return null; }
  }

  private static Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  /** Claims the seat's hand unless it is held, being claimed, refused, or the site asked for a wait (ClaimRetry). */
  void claimIfDue(String module, String game, Side me) {
    if (me != null && key == null && !claiming && !leaving && claimRefused == null && retry.due()) claim(module, game, me);
  }
  private void claim(String module, String game, Side me) {
    claiming = true;
    new Thread(() -> {
      String refused = null; Hands.SeatKey got = null; List<Hands.Slot> held = Collections.emptyList(); long wait = 0;
      final ccue.vassal.ClaimRetry rt = retry;
      List<Identity> ids = m.identities();
      outer:
      for (Identity id : ids) {   // the identity the seat was claimed with (signing in mid-game changes the current one)
        Hands.SeatKey sk = keyOf(id, module, game);
        try {
          HandService.Claim c = HandService.claim(game, Game.hiddenSeat(me), sk);
          if (!Hands.claimSigned(module, game, c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
          got = sk; held = c.held; refused = null; break;
        } catch (Exception e) {
          ccue.vassal.ClaimRetry.Kind kind = ccue.vassal.ClaimRetry.of(e);
          if (kind == ccue.vassal.ClaimRetry.Kind.TRY_AGAIN) {   // busy site or no answer: stop, ask again later, no other identity, no refusal
            refused = null; wait = rt.tryAgainLater(); LOG.info("CCNepUE: hidden hands: claim not made now (" + e + "), again in " + wait + " ms"); break outer;
          }
          refused = kind == ccue.vassal.ClaimRetry.Kind.SIGN_IN ? SIGN_IN : kind == ccue.vassal.ClaimRetry.Kind.TAKEN ? "taken" : e.getMessage();
        }
      }
      if (got != null || refused != null) rt.answered();
      final Hands.SeatKey k = got; final List<Hands.Slot> h = held; final String why = refused; final long again = wait;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!game.equals(gid) || me != side) return;
        if (k == null && why == null && again > 0) {   // show the hand by itself once the wait ends
          javax.swing.Timer t = new javax.swing.Timer((int) again + 50, ev -> { if (game.equals(gid) && me == side) refresh(); }); t.setRepeats(false); t.start(); return;
        }
        if (k == null) { if (why != null) { claimRefused = why; if (SIGN_IN.equals(why)) { refusedSignedIn = ccue.vassal.AccountIdentity.get().signedIn(); signInFirst(game); } else m.flash(ccnepue.ui.I18n.t("ui.hidden.claimRefused")); } return; }
        key = k; openHeld(h); refresh();
      });
    }, "ccnepue-hands-claim").start();
  }
  private void openHeld(List<Hands.Slot> held) {
    Hands.SeatKey sk = key; if (sk == null) return;
    for (Hands.Slot s : held) if (s.locked != null && !open.containsKey(s.k)) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, gid, s.k, Game.hiddenSeat(side))); open.put(s.k, new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCNepUE: hidden hands: held card " + s.k + " does not open"); }
    }
  }
  private void fetchHeld() {
    if (fetching || key == null) return;
    fetching = true; final String game = gid; final Side me = side;
    new Thread(() -> {
      List<Hands.Slot> h = null; try { h = HandService.held(game, Game.hiddenSeat(me)); } catch (Exception e) { LOG.info("CCNepUE: hidden hands: cards not fetched (" + e + ")"); }
      final List<Hands.Slot> got = h;
      SwingUtilities.invokeLater(() -> { fetching = false; if (got != null && game.equals(gid) && me == side) { openHeld(got); refresh(); } });
    }, "ccnepue-hands-held").start();
  }
  /** The last time this computer asked for the game's cards to be published, and how often it asks again until they are
   *  (the other computer may not have ended the game yet, or both votes came at once and the service kept one). */
  private volatile long finishTried; static long FINISH_MS = 15_000;
  /** The game is over: this seat votes to publish every card; once both have, every card is shown here too. */
  private void finish(String game, Side me) {
    finishing = true; finishTried = System.currentTimeMillis(); final Hands.SeatKey sk = key;
    new Thread(() -> {
      List<Hands.Card> all = null;
      try {
        // every card only once the service says the game is over: its record shows the cards already shown during the game
        // too, so a list fetched before then is not the whole game (fix from CCA UE 0.1.321; core HandService.published says otherwise)
        boolean done = me != null && sk != null ? HandService.finish(game, Game.hiddenSeat(me), sk) : HandService.record(game).matches("(?s).*\"finished\":\"[^\"]+\".*");
        if (done) all = HandService.published(game);
      } catch (Exception e) { LOG.info("CCNepUE: hidden hands: not published yet (" + e + ")"); }
      final List<Hands.Card> got = all;
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (got == null || got.isEmpty() || !game.equals(gid)) return;
        Map<Integer, String[]> pubd = new TreeMap<>();
        for (Hands.Card c : got) { open.put(c.k, new String[] { c.card, c.salt }); pubd.put(c.k, new String[] { c.card, c.salt }); }
        published = true; if (m.game() != null) m.game().hiddenView(this::opener, side, true);
        // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films and
        // reports of the finished game then show them without asking the service (as CCN UE)
        Game g = m.game();
        if (g != null && g.hiddenHands() && !g.hiddenPublished()) {
          Side by = me != null ? me : Side.values()[0];
          try { m.act(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, by.name(), HiddenHands.publishText(pubd))); }
          catch (RuntimeException ex) { LOG.info("CCNepUE: hidden hands: published cards not recorded (" + ex + ")"); }
        }
        refresh();
      });
    }, "ccnepue-hands-finish").start();
  }
  /** Every card of a game, once published (blocks: off the event thread): for replays, films and reports of other games. */
  static Map<Integer, String[]> publishedCards(String game) {
    Map<Integer, String[]> out = new HashMap<>();
    try { for (Hands.Card c : HandService.published(game)) out.put(c.k, new String[] { c.card, c.salt }); } catch (Exception e) { }
    return out;
  }
  private void refresh() { m.refresh(); }

  // ---------------------------------------------------------------- an action that needs the service

  /** True when this computer's own action needs the service: it is asked in the background, the action is completed,
   *  and then retried. fail gets anything the service refused. */
  boolean resolve(Game g, String game, Action a, HiddenHands.Need n, Runnable retry, Consumer<Exception> fail) {
    if (n instanceof HiddenHands.NeedReveal && HiddenHands.revealOwn(g, a, (HiddenHands.NeedReveal) n)) { SwingUtilities.invokeLater(retry); return true; }
    if (game == null) { fail.accept(new IllegalStateException("no game id")); return false; }
    if (!game.equals(gid)) { fail.accept(new IllegalStateException("another game is on this computer")); return false; }   // (a new game's was taken over before its start: starting)
    final boolean proof = g.hiddenHands() ? g.hiddenProof() : a.args.contains(HiddenHands.PROOF);
    final int next = g.hiddenLastDeal() + 1; final String hash = Fair.actionHash(a.core());
    String wait = n instanceof HiddenHands.NeedDeal ? "ui.module.waitCards" : "ui.module.waitMoment";   // a deal, or a card shown or given back
    m.busy(true); m.waitsFor(wait); m.flash(ccnepue.ui.I18n.t(wait));
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n; final ccue.vassal.HandWatch w = watcher;
          String st = nd.place.equals(Hands.OPENING) ? STARTERS.get(game) : null;
          HandService.Deal d = proof ? HandService.deal(game, nd.place, hash, Game.hiddenSeat(nd.side), nd.count, nd.used, nd.back, nd.rolls, w.since(), st != null ? HandService.Caller.starter(st) : me(true))
              : HandService.deal(game, Math.max(next, lastDeal + 1), hash, Game.hiddenSeat(nd.side), nd.count);   // (a game started before 0.0.14)
          lastDeal = Math.max(lastDeal, d.d);
          if (d.news != null) SwingUtilities.invokeLater(() -> heard(w, d.news));
          a.withDeal(HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          for (String r : faceUp(game, d)) a.withReveal(r);   // Swell and Squall: dealt face up (NEP.Q18)
          if (nd.side == side && key != null) openHeld(d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            String[] own = nr.owners.get(i) == side ? opener(k) : null;
            if (own != null) { a.withReveal(HiddenHands.revealText(k, own[0], own[1])); continue; }   // (also one this very action deals)
            Hands.Card c = HandService.reveal(game, k, hash, nr.reason, me(proof));
            a.withReveal(HiddenHands.revealText(c.k, c.card, c.salt));
          }
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(game, hash, back, me(proof));
          a.withBack(ks.toString());
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.busy(false);
        if (fault != null) { LOG.warn("CCNepUE: hidden hands: " + n.getMessage() + " not done (" + fault + ")"); fail.accept(fault); return; }
        retry.run();
      });
    }, "ccnepue-hands").start();
    return true;
  }
  /** The cards of a deal the service showed as it dealt them (Neptune's weather cards), from its public record: their
   *  reveals ("k!card!salt"). Each is checked against its fingerprint when the action is applied. */
  static List<String> faceUp(String game, HandService.Deal d) throws Exception {
    List<String> out = new ArrayList<>(); Set<Integer> ks = new HashSet<>(); for (Hands.Slot x : d.cards) ks.add(x.k);
    java.util.regex.Matcher mt = java.util.regex.Pattern.compile("\\{\"k\":(\\d+),[^{}]*?\"card\":\"([^\"]*)\",\"salt\":\"([^\"]*)\"[^{}]*\\}").matcher(HandService.record(game));
    while (mt.find()) {
      int k = Integer.parseInt(mt.group(1));
      if (ks.contains(k)) try { if (ccnepue.engine.Card.valueOf(mt.group(2)).group == ccnepue.engine.Card.Group.WEATHER) out.add(HiddenHands.revealText(k, mt.group(2), mt.group(3))); } catch (IllegalArgumentException e) { }
    }
    return out;
  }
  /** Who this computer is to the service: its seat with its token (null in a game started before 0.0.14, which asks none). */
  private HandService.Caller me(boolean proof) {
    if (!proof) return null; Hands.SeatKey sk = key;
    if (sk == null || side == null) throw new IllegalStateException(claimRefused != null ? "this computer holds no hand in this game" : "this computer's hand is not claimed yet");
    return HandService.Caller.seat(Game.hiddenSeat(side), sk);
  }

  // ---------------------------------------------------------------- the service's record, watched for this player (as CCN UE)

  private ccue.vassal.HandWatch watcher = new ccue.vassal.HandWatch(); private long lastWatch; private int watchedAt = -1; private volatile boolean watching;
  /** Asked again no sooner than this (after a failure; HandWatch.due says when it is needed at all). */
  static long WATCH_MS = 60_000;
  /** The deck the service deals from against the one this battle should have, worked out here from the scenario and the
   *  start options (Mark, 31 Dec 2026): a computer that starts a game with another deck is found out by the other one. */
  private void deckLook(String record) {
    if (deckTold) return;
    Game g = m.game(); Set<String> o = new TreeSet<>(startOptions(g));
    if (ccue.vassal.HandWatch.deckMatches(record, HiddenHands.deckOf(g.scenario, o))) return;
    deckTold = true; LOG.warn("hidden hands: the registered deck is not this battle's");
    m.warn(ccnepue.ui.I18n.t("ui.hidden.deck"), ccnepue.ui.I18n.t("ui.hidden.deckLine"));
  }
  /** The options the game was started with, as recorded. */
  private static List<String> startOptions(Game g) {
    for (String h : g.encodedHistory()) { Action a = Action.decode(h); if (a.args.contains("START")) { List<String> l = new ArrayList<>(a.args); l.remove("START"); return l; } }
    return new ArrayList<>(g.options());
  }
  /** Follows the service's record for this player and warns of a card of theirs shown at the other computer's asking that
   *  the game does not show, of their hand held by another computer, and of an opponent who held this seat before. What is
   *  new comes with each deal's reply; it is asked for only when the game comes up, or has gone on long without a deal
   *  (Mark, 31 Dec 2026: "I do want it"; before, the whole record was read every minute). */
  private void watch(Game g) {
    Hands.SeatKey sk = key;
    if (published || sk == null || side == null || !g.hiddenProof()) return;
    final int at = g.historySize(); final ccue.vassal.HandWatch w = watcher;
    if (at != watchedAt) {
      watchedAt = at; List<ccue.vassal.HandWatch.Finding> f = w.look(mine(sk), k -> g.hiddenWasShown(k), at);
      if (!f.isEmpty()) SwingUtilities.invokeLater(() -> tell(f));
    }
    long now = System.currentTimeMillis();
    if (watching || now - lastWatch < WATCH_MS && lastWatch > 0 || !w.due(now, at)) return;
    watching = true; lastWatch = now; final String game = gid;
    new Thread(() -> {
      String got = null; try { got = HandService.news(game, w.since()); } catch (Exception e) { LOG.info("CCNepUE: hidden hands: record not read (" + e + ")"); }
      final String r = got;
      SwingUtilities.invokeLater(() -> { watching = false; heard(w, r); });
    }, "ccnepue-hands-watch").start();
  }
  private Map<String, String> mine(Hands.SeatKey sk) { return Collections.singletonMap(Game.hiddenSeat(side), sk.pub); }
  /** News of the record, asked for or with a deal's reply (event thread; w: the watcher it was asked for). */
  private void heard(ccue.vassal.HandWatch w, String news) {
    Game g = m.game(); Hands.SeatKey sk = key;
    if (news == null || w != watcher || g == null || !g.hiddenHands() || sk == null || side == null) return;
    deckLook(news); tell(w.hear(news, mine(sk), k -> g.hiddenWasShown(k), g.historySize(), System.currentTimeMillis()));
  }
  private void tell(List<ccue.vassal.HandWatch.Finding> found) {
    for (ccue.vassal.HandWatch.Finding f : found) {
      LOG.warn("CCNepUE: hidden hands: " + f + " in game " + gid);
      if (f.kind == ccue.vassal.HandWatch.Kind.SEAT_TAKEN) m.warn(ccnepue.ui.I18n.t("ui.hidden.seatTaken"), ccnepue.ui.I18n.t("ui.hidden.seatLine", m.me()));
      else if (f.kind == ccue.vassal.HandWatch.Kind.SEEN) m.warn(ccnepue.ui.I18n.t("ui.hidden.seen"), ccnepue.ui.I18n.t("ui.hidden.seenLine", m.me()));
      else { String[] c = open.get(f.k); String card = c == null ? "?" : ccnepue.ui.I18n.card(ccnepue.engine.Card.valueOf(c[0])); m.warn(ccnepue.ui.I18n.t("ui.hidden.shownEarly", card), ccnepue.ui.I18n.t("ui.hidden.shownLine", m.me(), card)); }
    }
  }
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private volatile int lastDeal;
}
