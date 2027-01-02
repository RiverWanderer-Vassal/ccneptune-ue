// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnepue.engine.Board.*;
import ccnepue.engine.Game.Phase;
import ccnepue.engine.Types.*;
import java.util.*;

/**
 * Commands &amp; Colors: Epic Ancients II (Expansion 5, second edition rules; commandsandcolors.net/ancients pages
 * "Epic Ancients 2" and "Epic Ancients II: Command Cards"), for one Overall Commander a side.
 *
 * <p>A turn: the Overall Commander plays either up to three Field Command cards, each issued to the Field General of a
 * section (or two adjacent sections, or all three, for cards that span them), or one Army Command card. A section may
 * receive only one card a turn, except Inspired Field General play (two identical section cards to one section, costing
 * two). A card costs one Field Command per section it orders in: Out Flanked 2, Coordinated Attack / Advance 3, a
 * Leadership, Double Time or Line Command card 1-3 by the sections it spans. Each card's units are ordered in turn; then
 * each Field General that had no unit ordered by a Field Command card may try Field General's Initiative (one die),
 * unless Coordinated Attack, Coordinated Advance or a three-section Line Command was played. Then all ordered units
 * move, then battle. At the end of the turn the Overall Commander draws two cards, never above the army's original
 * Command; if an Order One Unit card was played he draws three and keeps two (one if two would exceed it).
 *
 * <p>Army Command equals the cards in hand, including the card played. Field troop cards order 3 or fewer of the type
 * in one section; Mounted Charge and Move-Fire-Move 4 or fewer in one section; Clash of Shields and Darken the Sky the
 * units of one section. Counter Attack repeats one of the cards the opponent issued last turn, mirrored (or counters
 * his Army card). First Strike is a reaction card with one extra die. Rally rallies anywhere (no leader needed).
 */
public final class Epic {
  /** One card played this turn (an "issue"). */
  public static final class Issue {
    public Card card, eff; public boolean army, inspired; public EnumSet<Flank> secs = EnumSet.noneOf(Flank.class);
    public int cost, ordered; public int index;
    /** Team play: an Army Command's orders as the Overall Commander shares them out (Left, Center, Right), or null. */
    public int[] allot;
    Issue copy() { Issue i = new Issue(); i.card = card; i.eff = eff; i.army = army; i.inspired = inspired; i.secs = EnumSet.copyOf(secs); i.cost = cost; i.ordered = ordered; i.index = index; i.allot = allot == null ? null : allot.clone(); return i; }
  }
  public final List<Issue> issues = new ArrayList<>();
  public final EnumMap<Side, List<Issue>> lastIssues = new EnumMap<>(Side.class);
  /** Field General's Initiative: sections still to be asked, and the die rolled for the current one. */
  public final List<Flank> initiative = new ArrayList<>();
  public Face initFace; public Flank initSection;
  /** Order One Unit draw: the three cards drawn, how many may be kept, and how many have been kept. */
  public final List<Card> drawn = new ArrayList<>(); public int keep;
  /** Cards played this turn (both of an Inspired Field General pair). */
  public final List<Card> playedCards = new ArrayList<>();
  int nextIssue = 1;

  public static final String[] SECS = { "L", "C", "R" };
  public static String SECS_CODE(EnumSet<Flank> s) { return code(s); }
  static String code(EnumSet<Flank> s) { StringBuilder b = new StringBuilder(); for (Flank f : s) b.append(SECS[f.ordinal()]); return b.toString(); }
  static EnumSet<Flank> secs(String code) { EnumSet<Flank> s = EnumSet.noneOf(Flank.class); for (char ch : code.toCharArray()) s.add(Flank.values()["LCR".indexOf(ch)]); return s; }
  static EnumSet<Flank> mirror(EnumSet<Flank> s) { EnumSet<Flank> m = EnumSet.noneOf(Flank.class); for (Flank f : s) m.add(f == Flank.LEFT ? Flank.RIGHT : f == Flank.RIGHT ? Flank.LEFT : Flank.CENTER); return m; }

  // ================================================================== the card phase

  void start(Game g) {
    issues.clear(); initiative.clear(); initFace = null; initSection = null; drawn.clear(); keep = 0; playedCards.clear(); nextIssue = 1;
    g.curIssue = 0;
    playDecision(g);
  }
  public int costUsed() { int n = 0; for (Issue i : issues) n += i.cost; return n; }
  public boolean armyPlayed() { for (Issue i : issues) if (i.army) return true; return false; }
  EnumSet<Flank> usedSections() { EnumSet<Flank> s = EnumSet.noneOf(Flank.class); for (Issue i : issues) s.addAll(i.secs); return s; }

  /** The ways a card in hand may be played now: "F:<sections>" (Field), "F:<sections>:I" (Inspired Field General),
   *  "F:<sections>:C<n>" (Counter Attack of the opponent's n-th card last turn), "A" (Army), "A:C<n>". */
  public List<String> plays(Game g, Card c) {
    List<String> out = new ArrayList<>();
    if (armyPlayed()) return out;
    int left = 3 - costUsed();
    EnumSet<Flank> used = usedSections();
    List<Card> hand = g.hands.get(g.active);
    boolean first = issues.isEmpty();
    if (c == Card.ARCHERS) return out;
    if (c == Card.COUNTER_ATTACK) {
      List<Issue> opp = lastIssues.getOrDefault(g.active.other(), Collections.emptyList());
      for (int i = 0; i < opp.size(); i++) {
        Issue o = opp.get(i);
        if (o.army) { if (first) out.add("A:C" + i); continue; }
        EnumSet<Flank> m = mirror(o.secs);
        if (m.size() <= left && Collections.disjoint(m, used) && Orders.namedIn(g, o.eff.mirrored(), m)) out.add("F:" + code(m) + ":C" + i);
      }
      return out;
    }
    if (first && c.epicArmy() && c != Card.COUNTER_ATTACK) out.add("A");
    if (!c.epicField()) return out;
    for (EnumSet<Flank> s : fieldSpans(c)) {
      if (s.size() > left || !Collections.disjoint(s, used) || !Orders.namedIn(g, c, s)) continue;   // none of its units there (Mark, 30 Dec 2026)
      out.add("F:" + code(s));
    }
    Flank nf = c.namedFlank();
    if (nf != null && left >= 2 && !used.contains(nf) && Collections.frequency(hand, c) >= 2) out.add("F:" + SECS[nf.ordinal()] + ":I");
    return out;
  }
  /** The section sets a Field card may be issued to. */
  static List<EnumSet<Flank>> fieldSpans(Card c) {
    List<EnumSet<Flank>> l = new ArrayList<>();
    EnumSet<Flank> L = EnumSet.of(Flank.LEFT), C = EnumSet.of(Flank.CENTER), R = EnumSet.of(Flank.RIGHT);
    EnumSet<Flank> LC = EnumSet.of(Flank.LEFT, Flank.CENTER), CR = EnumSet.of(Flank.CENTER, Flank.RIGHT), ALL = EnumSet.allOf(Flank.class);
    if (c == Card.TRIDENT || c == Card.FORWARD) { l.add(ALL); return l; }
    if (c == Card.PERIPLOUS) { l.add(EnumSet.of(Flank.LEFT, Flank.RIGHT)); return l; }
    Flank nf = c.namedFlank();
    if (nf != null) { l.add(EnumSet.of(nf)); return l; }
    Flank insp = c.inspiredFlank();
    if (insp != null) {   // Inspired Leadership: its own section, or with the adjacent one
      l.add(EnumSet.of(insp));
      if (insp == Flank.CENTER) { l.add(LC); l.add(CR); } else l.add(LC.contains(insp) ? LC : CR);
      return l;
    }
    l.add(L); l.add(C); l.add(R);
    if (c == Card.LEADERSHIP_ANY || c == Card.RAMMING_SPEED || c == Card.METOPON) { l.add(LC); l.add(CR); }
    if (c == Card.METOPON) l.add(ALL);
    return l;
  }

  void playDecision(Game g) {
    g.phase = Phase.CARD;
    Decision d = g.dec(Decision.Kind.EPIC_PLAY, g.active, issues.isEmpty() ? "prompt.epicPlay" : "prompt.epicPlayMore", g.active, 3 - costUsed());
    List<Card> hand = g.hands.get(g.active);
    for (Card c : hand) if (!d.cards.contains(c) && !plays(g, c).isEmpty()) d.cards.add(c);
    if (!issues.isEmpty()) d.options.add("DONE");
    else if (d.cards.isEmpty()) d.options.add("PASS");   // nothing playable (only First Strikes): the turn passes to the draw
    d.canDecline = !d.options.isEmpty();
    g.decision = d;
  }

  /** EPIC_PLAY: PLAY_CARD|card|play, or DECLINE (done issuing / pass). */
  void accept(Game g, Action a) {
    Decision.Kind k = g.decision.kind;
    if (k == Decision.Kind.EPIC_PLAY) { acceptPlay(g, a); return; }
    if (k == Decision.Kind.EPIC_INITIATIVE) { acceptInitiative(g, a); return; }
    if (k == Decision.Kind.EPIC_KEEP) { acceptKeep(g, a); return; }
    if (k == Decision.Kind.EPIC_ALLOT) { acceptAllot(g, a); return; }
    throw g.err("err.notLegalNow");
  }

  private void acceptPlay(Game g, Action a) {
    if (a.type == Action.Type.DECLINE) {
      g.need(!g.decision.options.isEmpty(), "err.epicMustPlay");
      if (issues.isEmpty()) { g.log("log.epicPass", g.active); g.endTurn(); return; }
      toInitiative(g); return;
    }
    g.need(a.type == Action.Type.PLAY_CARD, "err.playCard");
    Card c = Card.valueOf(a.arg(0));
    List<Card> hand = g.hands.get(g.active);
    g.need(hand.contains(c), "err.cardNotInHand");
    String play = a.args.size() > 1 ? a.arg(1) : null;
    List<String> ps = plays(g, c);
    if (play == null && ps.size() == 1) play = ps.get(0);
    g.need(play != null && ps.contains(play), "err.epicBadPlay", c);
    Issue is = new Issue(); is.card = c; is.eff = c; is.index = nextIssue++;
    String[] f = play.split(":");
    is.army = f[0].equals("A");
    if (!is.army) is.secs = secs(f[1]);
    for (int i = 2; i < f.length; i++) {
      if (f[i].equals("I")) is.inspired = true;
      if (f[i].startsWith("C")) {
        Issue o = lastIssues.get(g.active.other()).get(Integer.parseInt(f[i].substring(1)));
        is.eff = o.eff.mirrored(); is.inspired = o.inspired;
      }
    }
    if (f[0].equals("A") && f.length > 1 && f[1].startsWith("C")) { Issue o = lastIssues.get(g.active.other()).get(Integer.parseInt(f[1].substring(1))); is.eff = o.eff.mirrored(); }
    is.cost = is.army ? 3 : is.inspired ? 2 : is.secs.size();
    // Army Command = cards in hand including the card played
    g.command = is.army ? hand.size() : fieldLimit(is.eff);
    hand.remove(c); playedCards.add(c);
    if (is.inspired && c != Card.COUNTER_ATTACK) { hand.remove(c); playedCards.add(c); }
    issues.add(is);
    g.played = c; g.effective = is.eff; g.curIssue = is.index; g.leadershipLeader = 0; g.symbolsLeft = null; g.oneUnitChoice = false;
    g.cardDice.clear();
    if (is.army) g.log("log.epicArmy", g.active, c, g.command);
    else g.log(is.inspired ? "log.epicInspired" : "log.epicField", g.active, c, Msg.k("epic.secs." + code(is.secs)));
    if (is.eff != c) g.log("log.counterBecomes", is.eff);
    g.phase = Phase.ORDER;
    if (is.army && is.eff.group == Card.Group.TROOP && Seats.players(g) >= 4) {   // he allocates the orders to his Field Generals
      g.phase = Phase.CARD;
      Decision d = g.dec(Decision.Kind.EPIC_ALLOT, g.active, "prompt.epicAllot", g.active, g.command);
      d.max = g.command;
      g.decision = d;
      return;
    }
    Orders.begin(g);
  }
  /** EPIC_ALLOT: ALLOT|left|center|right, together no more than the Army Command. */
  private void acceptAllot(Game g, Action a) {
    g.need(a.type == Action.Type.ALLOT && a.args.size() == 3, "err.notLegalNow");
    int[] n = new int[3]; int sum = 0;
    for (int i = 0; i < 3; i++) { n[i] = a.intArg(i); g.need(n[i] >= 0, "err.epicAllot", g.command); sum += n[i]; }
    g.need(sum <= g.command, "err.epicAllot", g.command);
    current(g).allot = n;
    g.log("log.epicAllot", g.active, n[0], n[1], n[2]);
    g.phase = Phase.ORDER;
    Orders.begin(g);
  }
  /** Field use: troop cards 3 or fewer, Mounted Charge / Move-Fire-Move / Double Time 4 or fewer (Spartacus, Rally:
   *  Army only). */
  static int fieldLimit(Card c) {
    if (c.group == Card.Group.TROOP) return 3;
    if (c == Card.MOUNTED_CHARGE || c == Card.MOVE_FIRE_MOVE || c == Card.RAMMING_SPEED) return 4;
    if (c == Card.PART_RANKS || c == Card.RETIRE_REFORM) return 3;
    return 99;
  }
  public Issue current(Game g) { for (Issue i : issues) if (i.index == g.curIssue) return i; return null; }

  /** May this piece be ordered by the card being issued (its sections)? */
  boolean allows(Game g, Piece p) {
    Issue is = current(g);
    if (is == null) return false;
    if (p.isLeader() && p.hex == null) return false;
    if (is.army || p.hex == null) return true;
    EnumSet<Flank> f = g.board.flanks(p.hex, g.active);
    for (Flank x : f) if (is.secs.contains(x)) return true;
    return false;
  }
  /** Inspired Field General play doubles a section card's orders. */
  int multiplier(Game g) { Issue is = current(g); return is != null && is.inspired ? 2 : 1; }
  /** Retire and Reform units must make their retreat move before the movement phase ends. */
  boolean retireDone(Game g) {
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && p.ordered && p.orderCard == Card.RETIRE_REFORM && !p.oneUnit && !p.moveDone && !Moves.destinations(g, p).isEmpty()) return false;
    return true;
  }

  /** The card's orders are done (Orders.done): stamp the pieces, then the next card, Initiative or movement. */
  void issueDone(Game g) {
    Issue is = current(g);
    int n = 0;
    for (Piece p : g.pieces) {
      if (p.gone || p.side != g.active || !(p.ordered || p.detached) || (p.issue != 0 && p.issue != g.curIssue)) continue;
      if (p.issue == 0 || p.orderCard == null) { p.issue = g.curIssue; p.orderCard = is == null ? Card.ORDER_1_CENTER : is.eff; p.oneUnit = g.oneUnitChoice; p.seat = seatFor(g, p, is); }
      n++;
    }
    if (is != null) is.ordered = n;
    if (is != null && is.army) { toInitiative(g); return; }
    if (costUsed() >= 3) { toInitiative(g); return; }
    boolean any = false; for (Card c : g.hands.get(g.active)) if (!plays(g, c).isEmpty()) any = true;
    if (!any) { toInitiative(g); return; }
    playDecision(g);
  }

  /** The Field General(s) who move and battle a piece this card ordered: its section(s) within the card's. */
  static String seatFor(Game g, Piece p, Issue is) {
    if (p.hex == null) return "";
    EnumSet<Flank> f = g.board.flanks(p.hex, p.side);
    if (is != null && !is.army) { EnumSet<Flank> x = EnumSet.copyOf(f); x.retainAll(is.secs); if (!x.isEmpty()) f = x; }
    return code(f);
  }

  // ================================================================== Field General's Initiative

  void toInitiative(Game g) {
    initiative.clear();
    boolean field = false, blocked = false;
    for (Issue i : issues) {
      if (i.army) continue;
      field = true;
      if (i.eff == Card.TRIDENT || i.eff == Card.FORWARD || (i.eff == Card.METOPON && i.secs.size() == 3)) blocked = true;
    }
    if (field && !blocked) {
      for (Flank f : Flank.values()) {
        boolean ordered = false;
        for (Issue i : issues) if (!i.army && i.secs.contains(f) && i.ordered > 0) ordered = true;
        if (!ordered && !candidates(g, f, null).isEmpty()) initiative.add(f);
      }
    }
    nextInitiative(g);
  }
  void nextInitiative(Game g) {
    initFace = null;
    if (initiative.isEmpty()) { g.curIssue = 0; g.effective = null; Moves.begin(g); return; }
    initSection = initiative.get(0);
    g.phase = Phase.CARD;
    Decision d = g.dec(Decision.Kind.EPIC_INITIATIVE, g.active, "prompt.epicInitiative", g.active, Msg.k("epic.secs." + SECS[initSection.ordinal()]));
    d.options.add("ROLL"); d.canDecline = true; d.subject = initSection.ordinal();
    g.decision = d;
  }
  /** Pieces of the section a die result lets the Field General pick (null face: any unit or leader). */
  List<Piece> candidates(Game g, Flank f, Face face) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(g.active)) {
      if (p.hex == null || p.gone || p.ordered || p.detached) continue;
      if (!g.board.flanks(p.hex, g.active).contains(f)) continue;
      if (p.isLeader()) { if (face == null || face == Face.RAM) l.add(p); continue; }
      if (face == null || face == Face.RAM || face == Face.FLAG || face == Face.SWORD) { l.add(p); continue; }
      if (initWeight(p.kind) == face.weight()) l.add(p);
    }
    return l;
  }
  /** Initiative die weights (the rules list camels with the light units). */
  static Weight initWeight(Kind k) { return k.camel() ? Weight.LIGHT : k.weight; }

  private void acceptInitiative(Game g, Action a) {
    Flank f = initSection;
    if (initFace == null) {
      if (a.type == Action.Type.DECLINE) { g.log("log.epicInitSkip", g.active, Msg.k("epic.secs." + SECS[f.ordinal()])); initiative.remove(0); nextInitiative(g); return; }
      g.need(a.type == Action.Type.ROLL, "err.notLegalNow");
      Face face = g.rollDie();
      Game.Roll r = g.showRoll(g.active, Msg.of("roll.epicInitiative"), Collections.singletonList(face), -1);
      g.log("log.epicInitRoll", g.active, Msg.k("epic.secs." + SECS[f.ordinal()]), Msg.dice(Collections.singletonList(face)));
      initFace = face;
      List<Piece> c = candidates(g, f, face);
      if (face != Face.RAM) c.removeIf(Piece::isLeader);
      if (c.isEmpty()) { r.result = Msg.of("result.epicNoEffect"); g.log("log.epicInitNone"); initiative.remove(0); nextInitiative(g); return; }
      String key = face == Face.FLAG ? "prompt.epicInitRetreat" : face == Face.SWORD ? "prompt.epicInitLoss" : "prompt.epicInitOrder";
      Decision d = g.dec(Decision.Kind.EPIC_INITIATIVE, g.active, key, g.active);
      for (Piece p : c) d.pieces.add(p.id);
      d.canDecline = face != Face.FLAG && face != Face.SWORD;   // an order need not be taken; a retreat or loss must
      d.subject = f.ordinal();
      g.decision = d;
      return;
    }
    if (a.type == Action.Type.DECLINE) {
      g.need(initFace != Face.FLAG && initFace != Face.SWORD, "err.notLegalNow");
      initiative.remove(0); nextInitiative(g); return;
    }
    g.need(a.type == Action.Type.SELECT_PIECE, "err.notLegalNow");
    Piece p = g.piece(a.intArg(0));
    g.need(g.decision.pieces.contains(p.id), "err.notLegalNow");
    initiative.remove(0);
    Face face = initFace;
    if (face == Face.FLAG) {
      g.log("log.epicInitRetreatUnit", Msg.p(p));
      Combat.Seq seq = new Combat.Seq();
      final int hexes = p.kind.retreat;
      g.push(new Game.Proc() {
        boolean pushed;
        @Override public Decision run(Game gg) {
          if (!pushed) { pushed = true; gg.push(new Combat.Retreat(seq, p.id, hexes)); return null; }
          gg.procs.pop(); gg.epic.nextInitiative(gg); return gg.decision;
        }
        @Override public boolean accept(Game gg, Action aa) { return false; }
      });
      return;
    }
    if (face == Face.SWORD) {
      g.log("log.epicInitLossUnit", Msg.p(p));
      g.removeBlocks(p, 1, Msg.of("banner.epicInitiative"));
      if (g.phase != Phase.OVER) nextInitiative(g);
      return;
    }
    // an order: a unit (or with a helmet, a leader: a lone leader, or an attached leader detached)
    if (p.isLeader() && !g.isLoneLeader(p)) p.detached = true; else p.ordered = true;
    p.issue = nextIssue++; p.orderCard = Card.values()[Card.ORDER_1_LEFT.ordinal() + f.ordinal()]; p.oneUnit = false; p.seat = SECS[f.ordinal()];
    g.log("log.epicInitOrdered", Msg.p(p));
    nextInitiative(g);
  }

  /** Movement-phase helper: an Epic turn moves Move-Fire-Move units a second time after battle. */
  boolean anyMoveFireMove(Game g) {
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && p.ordered && p.orderCard == Card.MOVE_FIRE_MOVE && !p.oneUnit) return true;
    return false;
  }

  // ================================================================== end of turn: draws

  /** End of turn: discard the cards played; First Strike replacements first; then two cards (never above the army's
   *  Command), or Order One Unit: draw three and keep two (one if two would exceed it). Returns true when a keep
   *  decision is pending. */
  boolean endTurnDraw(Game g) {
    Side s = g.active;
    g.discard.addAll(playedCards);
    boolean spartacus = playedCards.contains(Card.NEPTUNES_WRATH);
    List<Issue> mine = new ArrayList<>(); for (Issue i : issues) mine.add(i.copy());
    lastIssues.put(s, mine);
    if (spartacus) { g.deck.addAll(g.discard); g.discard.clear(); g.log("log.spartacusReshuffle"); }
    for (Side o : new ArrayList<>(g.firstStrikeDraws)) { g.hands.get(o).add(g.drawCard()); g.log("log.firstStrikeDraw", o); }
    g.firstStrikeDraws.clear();
    int cap = g.commandCards(s), hand = g.hands.get(s).size();
    int lostDraws = g.drawsLost.getOrDefault(s, 0); g.drawsLost.remove(s);   // MF20: a named leader lost this turn
    boolean one = false; for (Issue i : issues) if (i.card.orderOne() || i.eff.orderOne()) one = true;
    if (one) {
      drawn.clear(); for (int i = 0; i < 3; i++) drawn.add(g.drawCard());
      keep = Math.max(0, Math.min(2, cap - hand) - lostDraws);
      g.log("log.epicDrawThree", s, keep);
      if (keep == 0) { discardDrawn(g); return false; }
      g.phase = Phase.END;
      Decision d = g.dec(Decision.Kind.EPIC_KEEP, s, "prompt.epicKeep", s, keep);
      d.cards.addAll(drawn); d.max = keep;
      g.decision = d;
      return true;
    }
    int n = Math.max(0, Math.min(2, cap - hand) - lostDraws);
    for (int i = 0; i < n; i++) g.hands.get(s).add(g.drawCard());
    g.log("log.epicDraws", s, n);
    return false;
  }
  private void acceptKeep(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
    Card c = Card.valueOf(a.arg(0));
    g.need(drawn.contains(c) && keep > 0, "err.notLegalNow");
    drawn.remove(c); g.hands.get(g.active).add(c); keep--;
    g.log("log.epicKept", g.active, c);
    if (keep > 0 && !drawn.isEmpty()) {
      Decision d = g.dec(Decision.Kind.EPIC_KEEP, g.active, "prompt.epicKeep", g.active, keep);
      d.cards.addAll(drawn); d.max = keep; g.decision = d; return;
    }
    discardDrawn(g);
    g.finishEndTurn();
  }
  private void discardDrawn(Game g) {
    boolean sp = drawn.contains(Card.NEPTUNES_WRATH);
    g.discard.addAll(drawn); drawn.clear(); keep = 0;
    if (sp) { g.deck.addAll(g.discard); g.discard.clear(); g.log("log.spartacusReshuffle"); }   // still reshuffles (Epic II rules)
  }

  Epic copy() {
    Epic e = new Epic();
    for (Issue i : issues) e.issues.add(i.copy());
    for (Map.Entry<Side, List<Issue>> en : lastIssues.entrySet()) { List<Issue> l = new ArrayList<>(); for (Issue i : en.getValue()) l.add(i.copy()); e.lastIssues.put(en.getKey(), l); }
    e.initiative.addAll(initiative); e.initFace = initFace; e.initSection = initSection;
    e.drawn.addAll(drawn); e.keep = keep; e.playedCards.addAll(playedCards); e.nextIssue = nextIssue;
    return e;
  }
}
