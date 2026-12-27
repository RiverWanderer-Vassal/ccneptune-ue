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
  private final CCNepUEModule m;
  HiddenPlay(CCNepUEModule m) { this.m = m; }

  /** The game, seat and key this computer holds now. */
  private String gid; private Side side; private volatile Hands.SeatKey key;
  /** This player's cards opened so far (and every card once published): k to {card, salt}. Memory only. */
  private final Map<Integer, String[]> open = new ConcurrentHashMap<>();
  private volatile boolean published, claiming, fetching, finishing;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;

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
  static final boolean SERVICE_SHOWS_WEATHER = !"false".equals(System.getProperty("ccnepue.hiddenHands"));   // the service deals them face up from 0.6.63 (fairplay-service PR 100)
  /** The start option a player ticks off for a casual game (Mark, 22 Nov 2026: on by default with the service's dice). */
  static final String NO_OPTION = "NO_HIDDEN_HANDS";

  /** Registers a new game for hidden hands (blocks: call off the event thread): its deck and the two seats. */
  static void register(String gid, Scenario sc, Set<String> options) throws Exception {
    List<HandService.Seat> seats = new ArrayList<>();
    for (Side s : Side.values()) seats.add(new HandService.Seat(Game.hiddenSeat(s), s.name(), false));
    HandService.register(gid, HiddenHands.deckOf(sc, options), seats);
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  void attach(Game g, Side me) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame();
    if (!id.equals(gid) || me != side) { gid = id; side = me; key = null; open.clear(); published = false; claimRefused = null; }
    g.hiddenView(this::opener, me, published);
    if (me != null && key == null && !claiming) claim(g.hiddenModule(), id, me);
    if (!published && g.phase() == Game.Phase.OVER && !finishing) finish(id, me);
  }
  /** This computer's card k, opened with the seat's key (or published), or null. */
  String[] opener(int k) {
    String[] o = open.get(k);
    if (o != null) return o;
    Game g = m.game; Hands.SeatKey sk = key;
    if (g == null || sk == null || !g.hiddenHands() || g.hiddenOwner(k) != side) return null;
    Hands.Slot s = g.hiddenSlot(k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(); return null; }   // dealt before this seat was claimed: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), gid, k, Game.hiddenSeat(side)));
      o = new String[] { c.card, c.salt }; open.put(k, o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCNepUE: hidden hands: card " + k + " does not open: " + e.getMessage()); return null; }
  }

  private Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  private void claim(String module, String game, Side me) {
    claiming = true;
    new Thread(() -> {
      String refused = null; Hands.SeatKey got = null; List<Hands.Slot> held = Collections.emptyList();
      AccountIdentity ai = AccountIdentity.get();
      List<Identity> ids = new ArrayList<>(); ids.add(ai.current()); if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
      for (Identity id : ids) {   // the identity the seat was claimed with (signing in mid-game changes the current one)
        Hands.SeatKey sk = keyOf(id, module, game);
        try {
          HandService.Claim c = HandService.claim(game, Game.hiddenSeat(me), sk);
          if (!Hands.claimSigned(module, game, c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
          got = sk; held = c.held; refused = null; break;
        } catch (ccue.vassal.DiceService.Refused e) { refused = e.status == 409 ? "taken" : e.getMessage(); }
        catch (Exception e) { refused = null; LOG.info("CCNepUE: hidden hands: claim not made now (" + e + ")"); break; }
      }
      final Hands.SeatKey k = got; final List<Hands.Slot> h = held; final String why = refused;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!game.equals(gid) || me != side) return;
        if (k == null) { if (why != null) { claimRefused = why; m.panelFlash(ccnepue.ui.I18n.t("ui.hidden.claimRefused")); } return; }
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
  /** The game is over: this seat votes to publish every card; once both have, every card is shown here too. */
  private void finish(String game, Side me) {
    finishing = true; final Hands.SeatKey sk = key;
    new Thread(() -> {
      List<Hands.Card> all = null;
      try {
        if (me != null && sk != null) HandService.finish(game, Game.hiddenSeat(me), sk);
        all = HandService.published(game);
      } catch (Exception e) { LOG.info("CCNepUE: hidden hands: not published yet (" + e + ")"); }
      final List<Hands.Card> got = all;
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (got == null || got.isEmpty() || !game.equals(gid)) return;
        Map<Integer, String[]> pubd = new TreeMap<>();
        for (Hands.Card c : got) { open.put(c.k, new String[] { c.card, c.salt }); pubd.put(c.k, new String[] { c.card, c.salt }); }
        published = true; if (m.game != null) m.game.hiddenView(this::opener, side, true);
        // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films and
        // reports of the finished game then show them without asking the service (as CCN UE)
        Game g = m.game;
        if (g != null && g.hiddenHands() && !g.hiddenPublished()) {
          Side by = me != null ? me : Side.values()[0];
          try { m.actLocal(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, by.name(), HiddenHands.publishText(pubd))); }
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
  private void refresh() { if (m.panel != null) m.panel.refresh(); }

  // ---------------------------------------------------------------- an action that needs the service

  /** True when this computer's own action needs the service: it is asked in the background, the action is completed,
   *  and then retried. fail gets anything the service refused. */
  boolean resolve(Game g, String game, Action a, HiddenHands.Need n, Runnable retry, Consumer<Exception> fail) {
    if (n instanceof HiddenHands.NeedReveal && HiddenHands.revealOwn(g, a, (HiddenHands.NeedReveal) n)) { SwingUtilities.invokeLater(retry); return true; }
    if (game == null) { fail.accept(new IllegalStateException("no game id")); return false; }
    if (!game.equals(gid)) { gid = game; side = m.mySide(); }
    final int next = g.hiddenLastDeal() + 1; final String hash = Fair.actionHash(a.core());
    m.serviceBusy = true; m.panelFlash(ccnepue.ui.I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n;
          HandService.Deal d = HandService.deal(game, Math.max(next, lastDeal + 1), hash, Game.hiddenSeat(nd.side), nd.count);
          lastDeal = Math.max(lastDeal, d.d);
          a.withDeal(HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          for (String r : faceUp(game, d)) a.withReveal(r);   // Swell and Squall: dealt face up (NEP.Q18)
          if (nd.side == side && key != null) openHeld(d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            if (nr.owners.get(i) == side && opener(k) != null) continue;   // (own: added below)
            Hands.Card c = HandService.reveal(game, k, hash, nr.reason);
            a.withReveal(HiddenHands.revealText(c.k, c.card, c.salt));
          }
          HiddenHands.revealOwn(g, a, nr);
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(game, hash, back);
          a.withBack(ks.toString());
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.serviceBusy = false;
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
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private volatile int lastDeal;
}
