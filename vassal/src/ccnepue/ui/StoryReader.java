// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.film.Story;
import ccue.film.Story.Event;
import ccue.film.Story.Kind;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * Reads a CCA game's record into its {@link Story} and writes the film's commentary from it (Mark, 23 Nov 2026: "script it
 * as a commentary on how the game was played - interleaving tutorial for how to play the game with strategy and tactics
 * and their consequences", made inside the module from the record alone). Two passes over the history: the first
 * gathers the events, so the second can foreshadow (the turning point, the hero) as a commentator who has seen the game.
 * The words are the ui.story.* keys; a line with variants (key.1, key.2 ...) is picked by the game's seed.
 */
public final class StoryReader {
  public final Story story;
  /** The commentary, by history step. */
  public final Map<Integer, List<String>> lines = new HashMap<>();
  /** The steps a film calls out beforehand in a "Pow!" box: a group of Rampages only (Mark, 1 Dec 2026: "call out the
   *  rampage beforehand - in a Pow! type box"; 2 Dec 2026: Rampages only, once before each group): {heading, the line
   *  under it, "B" (before the step)}, by step. */
  public final Map<Integer, String[]> pow = new HashMap<>();
  /** A short roll counts as a rules note only for a roll the players make: a Rampage or a blocked retreat's trampling is
   *  the game's, and a log that left one unrolled is no player's slip (Mark, 1 Dec 2026: "this is not an attack, it is a
   *  rampage ... a spurious rules note"). */
  static boolean shortCounts(Game g, int r0) {
    for (int r = r0; r < g.rolls.size(); r++) {
      Game.Roll rr = g.rolls.get(r);
      if (true) continue;   // Neptune imports no classic logs: no short rolls
      String k = rr.title == null ? "" : rr.title.key;
      if (!k.equals("roll.rampage") && !k.equals("roll.trampled")) return true;
    }
    return false;
  }
  /** The action's headlines, by history step (at most two, the main one first): shown over the battlefield in a film,
   *  fading as the action completes (Mark, 24 Nov 2026: "Main headlines of the action should appear over the board"). */
  public final Map<Integer, List<String>> headlines = new HashMap<>();
  final Scenario sc; final List<String> hist;
  /** The hits each step's dice scored (the rolls' own count). */
  final Map<Integer, Integer> hitsAt = new HashMap<>();
  private final Story.Words words = (k, a) -> I18n.has(k) ? I18n.t(k, a) : null;

  public StoryReader(Scenario sc, List<String> hist) {
    this.sc = sc; this.hist = hist;
    Game g0 = new Game(sc, new Random(0));
    long seed = 0; for (String h : hist) seed = seed * 131 + h.hashCode();
    story = new Story(Side.TOP.name(), Side.BOTTOM.name(), Math.max(g0.bannersNeeded(Side.TOP), g0.bannersNeeded(Side.BOTTOM)), hist.size(), seed);
    read(); narrate();
  }

  // ---------------------------------------------------------------- pass 1: the events

  private void read() {
    Game g = new Game(sc, new Random(0)); int turn = 0; Side turnSide = null;
    for (int i = 0; i < hist.size(); i++) {
      int m0 = g.logMsgs().size(), r0 = g.rolls.size();
      Action a0 = Action.decode(hist.get(i));
      Board.Hex[] slip = GameFilm.slipPlace(g, a0);   // a unit put where an imported log has it: filmed where it happens
      if (slip != null) story.add(new Event(i, turn, g.piece(a0.intArg(1)).side.name(), Kind.SLIP, name(g, g.piece(a0.intArg(1))), null, 0));
      try { g.applyRecorded(a0); } catch (RuntimeException e) { break; }
      for (int k = m0; k < g.logMsgs().size(); k++) {
        Msg m = g.logMsgs().get(k);
        switch (m.key) {
          case "log.turn": turn++; turnSide = (Side) m.args[0]; story.add(new Event(i, turn, turnSide.name(), Kind.TURN, null, null, turn)); break;
          case "log.plays": case "log.epicField": case "log.epicInspired": case "log.epicArmy": story.add(new Event(i, turn, side(m.args[0]), Kind.CARD, m.args[1] instanceof Card ? I18n.card((Card) m.args[1]) : String.valueOf(m.args[1]), null, 0)); break;
          case "log.evades": fightAt.computeIfAbsent(i, z -> new int[3])[2]++; break;
          case "log.closeCombat": case "log.fires": case "log.bonusCombat": case "log.battleBack": case "log.rams": {   // Neptune: a ram is an attack too
            fightAt.computeIfAbsent(i, z -> new int[3])[m.key.equals("log.fires") ? 1 : 0]++;
            Piece a = piece(g, m.args[0]), b = piece(g, m.args[1]);
            if (a != null && b != null) {
              Event e = new Event(i, turn, a.side.name(), Kind.ATTACK, name(g, a), name(g, b), 0);
              if (a.hex != null) { EnumSet<Board.Flank> f = g.board.flanks(a.hex, a.side); e.where = (f.size() == 1 ? f.iterator().next() : Board.Flank.CENTER).name(); }
              story.add(e);
            }
            break;
          }
          case "log.roll": case "log.ramRoll": if (m.args.length > 2 && m.args[2] instanceof Integer) { Piece a = piece(g, m.args[0]); story.add(new Event(i, turn, a == null ? "" : a.side.name(), Kind.HITS, a == null ? null : name(g, a), null, (Integer) m.args[2])); } break;
          case "log.mustRetreat": { Piece p = piece(g, m.args[0]); if (p != null) story.add(new Event(i, turn, p.side.name(), Kind.RETREAT, name(g, p), null, 0)); break; }
          case "log.eliminated": { Piece p = piece(g, m.args[0]); if (p != null) story.add(new Event(i, turn, p.side.name(), p.isLeader() ? Kind.LEADER_LOST : Kind.UNIT_LOST, name(g, p), null, 0)); break; }
          case "log.leaderEliminated": { Piece p = piece(g, m.args[0]); if (p != null) story.add(new Event(i, turn, p.side.name(), Kind.LEADER_LOST, name(g, p), null, 0)); break; }
          case "log.firstStrike": story.add(new Event(i, turn, side(m.args[0]), Kind.FIRST_STRIKE, null, null, 0)); break;
          case "log.banner": story.add(new Event(i, turn, side(m.args[0]), Kind.BANNER, null, null, (Integer) m.args[1])); break;
          case "log.overrideBanners": story.add(new Event(i, turn, side(m.args[0]), Kind.BANNER, null, null, (Integer) m.args[1])); break;   // banners set by a correction (Manual, an imported v4.3 log)
          case "log.wins": story.add(new Event(i, turn, side(m.args[0]), Kind.WIN, null, null, 0)); break;
          default: break;
        }
      }
      // banners held for an objective (Ilerda's hillock) count without a "banner" message: the score is the game's own
      // (Ilerda 09-2026: the report read 6-6, the film's end figures 7-6)
      for (Side s : Side.values()) { int b = g.banners(s); if (story.score(s.name(), i) != b) story.add(new Event(i, turn, s.name(), Kind.BANNER, null, null, b)); }
      for (int r = r0; r < g.rolls.size(); r++) if (g.rolls.get(r).hits > 0) hitsAt.merge(i, g.rolls.get(r).hits, Integer::sum);
      for (int r = r0; r < g.rolls.size(); r++) {
        String l = GameFilm.luck(g, g.rolls.get(r));
        if (l != null) story.add(new Event(i, turn, g.rolls.get(r).side.name(), l.startsWith(GameFilm.LUCKY) ? Kind.LUCKY : Kind.UNLUCKY, null, null, 0));
      }
    }
  }
  /** A correction an imported log made (OVERRIDE ...|v4): flagged in the scrolling report where it happens (Mark, 29 Nov
   *  2026: "Flag up the error I guess in the scrolling log"), with what the rules gave and what the players' log has. */
  static String logSlip(Game g, Action a) { String s = logSlip0(g, a); return s == null ? null : GameFilm.SLIP + s; }
  static String logSlip0(Game g, Action a) {
    if (a.type != Action.Type.OVERRIDE || a.args.isEmpty() || !"v4".equals(a.args.get(a.args.size() - 1))) return null;
    if (false) return null;   // the opening position as the log has it (a log begun later in the battle): no slip (Mark, 3 Dec 2026)
    try {
      switch (a.arg(0)) {
        case "SWAPC": return null;   // a card the engine dealt differently (the deck is hidden; a log begun later has no deal): never a player's slip
        case "BLOCKS": { Piece p = g.piece(a.intArg(1)); return I18n.t("ui.story.slip.blocks", name(g, p), a.intArg(2), p.gone ? 0 : p.blocks); }
        case "PLACE": {
          Piece p = g.piece(a.intArg(1)); String rule = a.args.size() > 4 ? rule(a.arg(3)) : null;
          if (p.gone || p.hex == null) return I18n.t("ui.story.slip.back", name(g, p));
          if (false && rule != null && a.arg(3).startsWith("why.wall"))   // the rule alone (Mark, 30 Nov 2026: "Game Error: <rule>" is enough)   // why a strip of rampart limits the move: the scenario's own words (Fable, 30 Nov 2026)
            for (int i = 0; i < g.scenario.specialRules.size(); i++) if (g.scenario.specialRules.get(i).toLowerCase(Locale.ROOT).contains("scalable")) { String sr = I18n.text().scenarioPart(g.scenario, "rule." + (i + 1)).replaceAll("[.\\s]+$", ""); rule = I18n.t("ui.story.slip.scenarioRule", rule, sr.isEmpty() ? sr : Character.toLowerCase(sr.charAt(0)) + sr.substring(1)); break; }
          if (a.args.size() > 4 && a.arg(3).startsWith("why.leaderAlone:")) return I18n.t("ui.story.slip.placeLeader", name(g, p), a.arg(2), p.hex.toString(), name(g, g.piece(Integer.parseInt(a.arg(3).substring(a.arg(3).indexOf(':') + 1)))));
          if (rule != null && cause(a.arg(3))) return I18n.t("ui.story.slip.placeCause", name(g, p), a.arg(2), p.hex.toString(), rule);   // where a combat left it: retreat, advance
          return rule == null ? I18n.t("ui.story.slip.placeAt", name(g, p), a.arg(2), p.hex.toString()) : I18n.t("ui.story.slip.placeWhy", name(g, p), p.hex.toString(), a.arg(2), rule);
        }
        case "REMOVE": { Piece p = g.piece(a.intArg(1)); return I18n.t("ui.story.slip.remove", name(g, p)); }
        case "UNUSED": { int id = a.args.size() > 4 ? a.intArg(3) : 0;
          if (followsMove(a)) return I18n.t("ui.story.slip.unusedMoved", name(g, g.piece(a.intArg(4))), a.intArg(2), id > 0 ? name(g, g.piece(id)) : ""); return id > 0 ? I18n.t("ui.story.slip.unusedAt", a.intArg(2), name(g, g.piece(id))) : I18n.t("ui.story.slip.unused", a.intArg(2)); }
        case "BACK": { Piece p = g.piece(a.intArg(1)); String rule = a.args.size() > 4 ? rule(a.arg(3)) : null;
          return rule == null ? I18n.t("ui.story.slip.back", name(g, p)) : I18n.t("ui.story.slip.backWhy", name(g, p), rule); }
        case "BANNERS": if (follows(a)) return I18n.t("ui.story.slip.bannersFollow", sideName(g, Side.valueOf(a.arg(1))), a.intArg(2), g.banners(Side.valueOf(a.arg(1)))); return I18n.t("ui.story.slip.banners", sideName(g, Side.valueOf(a.arg(1))), a.intArg(2), g.banners(Side.valueOf(a.arg(1))));
        default: return I18n.t("ui.story.slip.other");
      }
    } catch (RuntimeException e) { return I18n.t("ui.story.slip.other"); }
  }
  /** The rule an illegal logged move broke, in words ("why.far:2": the allowance after the colon), or null. */
  static String rule(String why) {
    if (why == null || !why.startsWith("why.")) return null;
    if (why.indexOf('@') > 0) why = why.substring(0, why.indexOf('@'));   // the hex the move began on (for the film)
    String[] f = why.split(":"); Object[] n = new Object[f.length - 1];
    for (int i = 1; i < f.length; i++) n[i - 1] = Integer.parseInt(f[i]);
    String t = I18n.t(f[0], n);
    return t == null || t.equals(why) || t.startsWith("why.") ? null : t;
  }
  /** A roll left out because its unit fired from a hex its refused move reached (the same slip as the move). */
  /** A reason from what a combat did (a retreat, an advance), not from a move the log made. */
  static boolean cause(String why) { return why != null && (why.startsWith("why.retreat") || why.startsWith("why.leaderAlone")); }
  /** The score a slip above changed (BANNERS|...|follows|v4): said as part of that slip and not counted again. */
  static boolean follows(Action a) { return a.type == Action.Type.OVERRIDE && a.args.size() > 4 && "BANNERS".equals(a.arg(0)) && "follows".equals(a.arg(3)); }
  static boolean followsMove(Action a) { return a.args.size() > 6 && "UNUSED".equals(a.arg(0)) && "move".equals(a.arg(5)); }
  static String side(Object o) { return o instanceof Side ? ((Side) o).name() : String.valueOf(o); }
  static Piece piece(Game g, Object o) { return o instanceof Msg.P ? g.piece(((Msg.P) o).id) : null; }
  /** A unit's name for the commentary: its own name if it has one ("Companions"), else its army and kind without "unit"
   *  ("Persian Medium Cavalry"); a leader by name. */
  static String name(Game g, Piece p) {
    String n = I18n.piece(g, p).replaceAll("\\s+", " ").trim();
    int br = n.indexOf(" ("); if (br > 0) n = n.substring(0, br);
    return n.replaceAll("\\s+unit$", "");
  }

  // ---------------------------------------------------------------- pass 2: the commentary

  private void narrate() {
    Game g = new Game(sc, new Random(0));
    Set<String> taught = new HashSet<>(); int turn = 0; Side turnSide = null;
    int tp = story.turningPoint(); String ahead = story.ahead();
    String heroW = ahead == null ? null : story.hero(ahead);
    boolean heroNamed = false; Map<String, Integer> killsSoFar = new HashMap<>();
    List<String> cards = new ArrayList<>();
    int sa = 0, sb = 0; int lastLead = 0;
    String att = null, tgt = null, verb = null; Side attSide = null;
    // the pieces in the fight, and whether its retreat (or the flags held) has been told, for the steps after the dice
    // (Fable's review, 29 Nov 2026: W7-W9)
    Piece attP = null, tgtP = null; boolean told = false; int rolledFlags = 0;
    for (int i = 0; i < hist.size(); i++) {
      Action act = Action.decode(hist.get(i));
      int m0 = g.logMsgs().size(), r0 = g.rolls.size();
      String slip = logSlip(g, act);   // read before the correction is applied: what the rules gave
      int short0 = 0;
      try { g.applyRecorded(act); } catch (RuntimeException e) { break; }
      List<String> out = new ArrayList<>(); TreeMap<Integer, String> head = new TreeMap<>(Comparator.reverseOrder());
      if (slip != null) out.add(slip);
      int hits = -1, flags = 0, resPos = -1; boolean retreat = false, lost = false, evaded = false; boolean fsHead = false;
      int ignored = 0, blockedN = -1; boolean moved = false; List<Piece> others = new ArrayList<>();
      for (int k = m0; k < g.logMsgs().size(); k++) {
        Msg m = g.logMsgs().get(k);
        switch (m.key) {
          case "log.turn": {
            turn++; turnSide = (Side) m.args[0]; cards.clear();
            if (turn == 1) out.add(say("ui.story.first", i, sideName(g, turnSide)));
            break;
          }
          case "log.plays": case "log.epicField": case "log.epicInspired": case "log.epicArmy": {
            String c = I18n.card((Card) m.args[1]);
            String where = m.args.length > 2 && m.args[2] instanceof Msg.K ? ((Msg.K) m.args[2]).key.replace("epic.secs.", "") : null;
            cards.add(m.key.equals("log.epicArmy") ? I18n.t("ui.story.cardArmy", c) : where == null ? c : I18n.t("ui.story.cardTo", c, I18n.t("ui.story.secs." + where)));
            if (where != null && taught.add("epic")) out.add(say("ui.story.teach.epic", i));
            break;
          }
          case "log.closeCombat": case "log.fires": case "log.bonusCombat": case "log.battleBack": case "log.rams": {
            Piece a = piece(g, m.args[0]), b = piece(g, m.args[1]); if (a == null || b == null) break;
            att = name(g, a); tgt = name(g, b); attSide = a.side; attP = a; tgtP = b; told = false;
            verb = m.key.equals("log.rams") ? "ram" : m.key.equals("log.fires") ? "fire" : m.key.equals("log.bonusCombat") ? "bonus" : m.key.equals("log.battleBack") ? "back" : a.kind != null && !a.kind.foot ? "charge" : "close";
            String tk = m.key.equals("log.fires") ? "ranged" : m.key.equals("log.bonusCombat") ? "bonus" : m.key.equals("log.battleBack") ? "battleBack" : "close";
            if (taught.add(tk)) out.add(say("ui.story.teach." + tk, i));
            hits = -1; resPos = -1; retreat = false; lost = false; evaded = false;
            break;
          }
          case "log.roll": case "log.ramRoll": if (m.args.length > 2 && m.args[2] instanceof Integer && att != null) {
            Piece rp = piece(g, m.args[0]);
            if ("first".equals(verb) && hits >= 0 && rp != null && rp.side != attSide) {
              // the First Strike is over and the attacker, still standing, now attacks the striker in the same step (Mark,
              // 28 Nov 2026, Raphia: the film said the elephant's First Strike destroyed the Auxilia, which survived with 1
              // block and destroyed the elephant): the strike's own outcome first, then the attack's
              String res = lost ? "lost" : hits > 0 && retreat ? "hitBack" : hits > 0 ? "hits" : retreat ? "back" : "none";
              out.add(Math.max(0, Math.min(resPos, out.size())), say("ui.story.att.first." + res, i, att, tgt, hits, flags));
              String striker = att; att = tgt; tgt = striker; attSide = rp.side; Piece sp = attP; attP = tgtP; tgtP = sp; told = false;
              verb = rp.kind != null && !rp.kind.foot ? "charge" : "close"; retreat = false; lost = false; evaded = false;
            }
            hits = (Integer) m.args[2]; flags = m.args.length > 3 && m.args[3] instanceof Integer ? (Integer) m.args[3] : 0; resPos = out.size(); rolledFlags = flags;
          } break;
          case "log.evades": evaded = true; if (taught.add("evade")) out.add(say("ui.story.teach.evade", i)); break;
          case "log.rampage": retreat = true; break;   // an elephant goes on a Rampage only as it retreats: its flags were taken, it did not hold firm (Raphia, Mike v Tony, turn 9)
          case "log.mustRetreat": retreat = true; if (taught.add("retreat")) out.add(say("ui.story.teach.retreat", i)); break;
          // only the target's own loss is the attack's: another unit destroyed in the step (a Rampage, a trampling) is told by
          // name (W9)
          case "log.eliminated": { Piece p = piece(g, m.args[0]); if (p != null && !p.isLeader()) { if (tgtP == null || p == tgtP) lost = true; else others.add(p); } break; }
          case "log.ignoresFlags": if (piece(g, m.args[0]) == tgtP && m.args[1] instanceof Integer) ignored += (Integer) m.args[1]; break;
          case "log.retreats": if (piece(g, m.args[0]) == tgtP) moved = true; break;
          case "log.retreatBlocked": if (piece(g, m.args[0]) == tgtP && m.args[1] instanceof Integer) blockedN = Math.max(0, blockedN) + (Integer) m.args[1]; break;
          case "log.momentum": if (taught.add("momentum")) out.add(say("ui.story.teach.momentum", i)); else out.add(say("ui.story.momentum", i, name(g, piece(g, m.args[0])))); break;
          case "log.leaderCheck": if (taught.add("leaderCheck")) out.add(say("ui.story.teach.leaderCheck", i)); break;
          case "log.leaderEliminated": { Piece p = piece(g, m.args[0]); out.add(say("ui.story.leaderLost", i, p == null ? "" : name(g, p), p == null ? "" : sideName(g, p.side))); if (p != null) head.put(4, I18n.t("ui.story.head.leaderLost", name(g, p))); tip(out, taught, "leader", i); break; }
          case "log.firstStrike": {
            // the defender strikes first: until the attacker's own attack (a new log.closeCombat), the striker is the one rolling
            Piece d = m.args.length > 1 ? piece(g, m.args[1]) : null;
            if (d != null && att != null) { tgt = att; att = name(g, d); attSide = d.side; tgtP = attP; attP = d; verb = "first"; hits = -1; resPos = -1; retreat = false; lost = false; evaded = false; }
          }
          fsHead = true; head.putIfAbsent(1, I18n.t("ui.story.head.firstStrike", sideName(g, (Side) m.args[0]))); out.add(say(taught.add("firstStrike") ? "ui.story.teach.firstStrike" : "ui.story.firstStrike", i, sideName(g, (Side) m.args[0]))); break;
          case "log.banner": {
            Side s = (Side) m.args[0]; int n = (Integer) m.args[1];
            if (s == Side.TOP) sa = n; else sb = n;
            // each army's own target (W10: some scenarios give the armies different ones), as the title card says it
            int need = g.bannersNeeded(s) > 0 ? g.bannersNeeded(s) : Integer.MAX_VALUE;
            if (taught.add("banner")) { String v = GameFilm.victoryLine(g, Side.TOP, Side.BOTTOM); out.add(v == null ? say("ui.story.teach.bannerOnly", i) : say("ui.story.teach.banner", i, v)); }
            int lead = Integer.signum(sa - sb);
            String a = sideName(g, Side.TOP), b = sideName(g, Side.BOTTOM);
            String leader = lead > 0 ? a : b, trail = lead > 0 ? b : a; int hi = Math.max(sa, sb), lo = Math.min(sa, sb);
            if (n < need) head.put(2, lead == 0 ? I18n.t("ui.story.head.level", hi) : I18n.t("ui.story.head.score", leader, hi, lo));
            if (i == tp && ahead != null && story.winner != null && n < need) out.add(say("ui.story.turning", i, sideName(g, Side.valueOf(ahead)), hi, lo));
            else if (n >= need) { }
            else if (lead == 0) { out.add(say("ui.story.level", i, hi)); tip(out, taught, "level", i); }
            else if (lastLead != 0 && lead != lastLead) out.add(say("ui.story.newLead", i, leader, hi, lo));
            else if (n == need - 1 && s == (lead > 0 ? Side.TOP : Side.BOTTOM)) { out.add(say("ui.story.oneMore", i, leader, hi, lo)); tip(out, taught, "lastBanner", i); }
            else out.add(say("ui.story.score", i, leader, hi, lo, trail));
            if (lead != 0) lastLead = lead;
            break;
          }
          case "log.wins": out.add(ending(g, i)); if (story.winner != null) head.put(5, I18n.t("ui.story.head.win", sideName(g, Side.valueOf(story.winner)), story.finalScore(story.winner), story.finalScore(story.other(story.winner)))); break;
          default: break;
        }
      }
      // the combat's outcome, once its dice are in
      // an elephant whose retreat is blocked by units tramples them and stays where it is (RB p.15)
      boolean trampler = false;
      for (int r = r0; r < g.rolls.size(); r++) { Game.Roll rr = g.rolls.get(r); if ("roll.trampled".equals(rr.title == null ? null : rr.title.key) && rr.title.args.length > 1 && tgtP != null && piece(g, rr.title.args[1]) == tgtP) trampler = true; }
      // W8: a target with no path stays in its hex and loses blocks; it did not retreat
      // a retreat the log's players did not make, put back by the next step's rules note: not told as a retreat (Mark,
      // 1 Dec 2026: "that the unit did not retreat in the logged game? Then don't show the unit having retreated")
      if (tgtP != null && i + 1 < hist.size()) {
        Action nx = null; try { nx = Action.decode(hist.get(i + 1)); } catch (RuntimeException e) { }
        if (GameFilm.placesBack(nx) && nx.intArg(1) == tgtP.id) { retreat = false; moved = false; }
      }
      boolean stood = !lost && !moved && (blockedN >= 0 || trampler);
      if (stood) retreat = false;
      if (att != null && hits >= 0) {
        // W7: the flags are held only once the defender has ignored them all (it may still choose to retreat, in the next step)
        boolean held = flags > 0 && ignored >= flags && !retreat;
        // the rules' own terms: an evade is an Evade, not a retreat (Mark, 23 Nov 2026)
        String res = lost ? "lost" : evaded ? "evaded" : hits > 0 && retreat ? "hitBack" : hits > 0 ? "hits" : retreat ? "back" : "none";
        String key = res.equals("none") && flags > 0 ? "ui.story.att.flags" : res.equals("evaded") && hits > 0 ? "ui.story.att.evadedHit" : "ui.story.att." + verb + "." + res;
        // hits and flags: the flags are said too, so a retreat or a hold in the next step has its cause (Mark, 1 Dec 2026,
        // Ilerda: the Auxilia's battle back "1 hit", then Caesar's Heavy Infantry retreated with no flag said)
        if (res.equals("hits") && flags > 0 && !stood) key = "ui.story.att." + verb + ".hitsFlags";
        out.add(Math.max(0, Math.min(resPos, out.size())), say(key, i, att, tgt, hits, flags));
        // no effect: "miss" only for a ranged attack; in melee the attack, or the charge, is ineffective (Mark, 29 Nov 2026)
        String noneKey = verb.equals("fire") ? "ui.story.head.none" : verb.equals("charge") ? "ui.story.head.noneCharge" : "ui.story.head.noneMelee";
        String flagHead = held ? "ui.story.head.flags" : stood ? "ui.story.head.blocked" : "ui.story.head.flagsAgainst";
        if (!(res.equals("none") && flags == 0 && !verb.equals("fire")))   // a melee that did nothing has no headline (Mark, 1 Dec 2026: "don't bother saying an attack is ineffective")
        head.put(3, I18n.t(res.equals("none") && flags > 0 ? flagHead : stood && res.equals("hits") ? "ui.story.head.blocked" : res.equals("evaded") && hits > 0 ? "ui.story.head.evadedHit" : res.equals("none") ? noneKey : "ui.story.head." + res, att, tgt, hits, flags));
        int at = Math.max(0, Math.min(resPos, out.size() - 1)) + 1;
        if (held) out.add(Math.min(at, out.size()), say("ui.story.holdFirm", i, att, tgt, hits, flags));
        if (stood && blockedN > 0) out.add(Math.min(at, out.size()), say("ui.story.blocked", i, att, tgt, blockedN));
        if (retreat || held || stood || lost || evaded) told = true;
        if (verb.equals("back") && lost) tip(out, taught, "backfire", i);
        if (evaded && !taught.add("evade2")) tip(out, taught, "evade", i);
        if (lost && attSide != null) {
          int k = killsSoFar.merge(attSide.name() + "|" + att, 1, Integer::sum);
          // name the star once they have made their second kill, if they go on to be the winner's best unit
          if (!heroNamed && k == 2 && att.equals(heroW) && attSide.name().equals(ahead) && story.kills(ahead, att) >= 3) { heroNamed = true; out.add(say("ui.story.hero", i, att)); }
        }
      }
      // a retreat decided in a later step (flags ignored or not): the target had nowhere to go
      else if (att != null && hits < 0 && lost && retreat) { out.add(0, say("ui.story.trapped", i, tgt)); if (taught.add("tip.retreatPath")) out.add(1, say("ui.story.tip.retreatPath", i)); told = true; }
      // the defender's choice, made after the dice (W7): it ignores the flags and holds firm, or retreats, or has nowhere to go
      // (every flag ignored is not logged: the choice itself, with no retreat, says so)
      else if (att != null && hits < 0 && !told && !lost && !retreat && (ignored > 0 || act.type == Action.Type.IGNORE_FLAGS && rolledFlags > 0)) { out.add(0, say("ui.story.holdFirm", i, att, tgt, 0, ignored > 0 ? ignored : rolledFlags)); head.put(3, I18n.t("ui.story.head.flags", att, tgt)); told = true; }
      else if (att != null && hits < 0 && !lost && stood && blockedN > 0) { out.add(0, say("ui.story.blocked", i, att, tgt, blockedN)); head.put(3, I18n.t("ui.story.head.blocked", att, tgt)); told = true; }
      else if (att != null && hits < 0 && !told && !lost && moved) { out.add(0, say("ui.story.retreatLater", i, att, tgt)); head.put(3, I18n.t("ui.story.head.back", att, tgt)); told = true; }
      // the turn's cards, once they are all down: what they say about the plan (from how the turn went)
      if (!cards.isEmpty() && act.type == Action.Type.PLAY_CARD && (i + 1 >= hist.size() || !hist.get(i + 1).startsWith("PLAY_CARD"))) {
        int attacks = 0, gained = 0; for (Event e : story.events) if (e.turn == turn && turnSide != null && e.side.equals(turnSide.name())) { if (e.kind == Kind.ATTACK) attacks++; if (e.kind == Kind.BANNER) gained++; }
        String plan = attacks == 0 ? "move" : attacks <= 3 ? "probe" : "attack";
        out.add(0, say("ui.story.turn." + plan, i, turn, sideName(g, turnSide), join(cards)));
        if (attacks == 0 && turn > 1) tip(out, taught, "noAttack", i);
        cards.clear();
      }
      // an elephant's Rampage and its blocked retreat: what each cost, in the order rolled (Mark, 29 Nov 2026: Raphia, Tony
      // v Mike, the blocked retreat's losses were not in the summary)
      { List<String> trampled = new ArrayList<>(); Piece tramp = null; int each = 0;
        for (int r = r0; r < g.rolls.size(); r++) {
          Game.Roll rr = g.rolls.get(r); if (rr.title == null || rr.title.args.length < 2 || !(rr.title.args[1] instanceof Msg.P)) continue;
          Piece v = piece(g, rr.title.args[0]), el = piece(g, rr.title.args[1]); if (v == null || el == null) continue;
          if ("roll.trampled".equals(rr.title.key) && !v.isLeader()) {
            tramp = el; trampled.add(name(g, v));
            if (rr.result != null && rr.result.args.length > 0 && rr.result.args[0] instanceof Integer) each = Math.max(each, (Integer) rr.result.args[0]);
          }
        }
        if (tramp != null) { out.add(say("ui.story.elBlocked", i, name(g, tramp), join(trampled), Math.max(1, each))); if (tramp == tgtP) head.put(3, I18n.t("ui.story.head.elBlocked", name(g, tramp))); else head.putIfAbsent(3, I18n.t("ui.story.head.elBlocked", name(g, tramp))); }
        // W9: the units the elephant destroyed, by name (the elephant itself is still standing)
        for (Piece p : others) {
          Piece by = null; String how = "ui.story.otherLost";
          for (int r = r0; r < g.rolls.size(); r++) {
            Game.Roll rr = g.rolls.get(r); if (rr.title == null || rr.title.args.length < 2 || piece(g, rr.title.args[0]) != p) continue;
            if ("roll.rampage".equals(rr.title.key)) { how = "ui.story.rampageLost"; by = piece(g, rr.title.args[1]); }
            else if ("roll.trampled".equals(rr.title.key)) { how = "ui.story.trampledLost"; by = piece(g, rr.title.args[1]); }
          }
          out.add(say(how, i, name(g, p), by == null ? "" : name(g, by)));
        }
      }
      for (int r = r0; r < g.rolls.size(); r++) { String l = GameFilm.luck(g, g.rolls.get(r)); if (l != null) out.add(l); }
      out.removeIf(String::isEmpty);
      // the Pow! box: once, as a group of Rampages begins (Mark, 2 Dec 2026: "don't use "pow" for anything other than
      // elephant rampage. Only display it once before any group of rampage rolls"); the trampling of a blocked retreat
      // between two Rampages does not break the group
      { int back = r0 - 1; while (back >= 0 && g.rolls.get(back).title != null && "roll.trampled".equals(g.rolls.get(back).title.key)) back--;
        boolean ramp = false, rampBefore = back >= 0 && g.rolls.get(back).title != null && "roll.rampage".equals(g.rolls.get(back).title.key); Piece el = null;
        for (int r = r0; r < g.rolls.size(); r++) { Game.Roll rr = g.rolls.get(r); if (rr.title != null && "roll.rampage".equals(rr.title.key)) { if (!ramp && rr.title.args.length > 1) el = piece(g, rr.title.args[1]); ramp = true; } }
        // "B": called out before the step, when the Rampage is all the step rolls; "R": the step's attack rolls first, so the
        // call waits for the Rampage itself, its attack's dice settled and read a second first (Mark, 3 Dec 2026: "rampage
        // popup should only be made immediately before the retreat happens and neither should happen until the dice roll
        // has been displayed and settled on the screen for 1 second at least")
        boolean first = false; for (int r = r0; r < g.rolls.size(); r++) { Game.Roll rr = g.rolls.get(r); if (rr.title != null && ("roll.rampage".equals(rr.title.key) || "roll.trampled".equals(rr.title.key))) break; first = true; }
        if (ramp && !rampBefore) pow.put(i, new String[] { I18n.t("ui.film.pow.rampage"), el == null ? "" : I18n.t("ui.film.pow.rampageBy", name(g, el)), first ? "R" : "B" });
        // and an elephant's retreat blocked by units, which it tramples: a special effect too, the blocking units hurt rather
        // than the elephant (Mark, 2 Dec 2026: "if there's a blocked retreat - do a Pow for that too because it is a special
        // effect - damaging the blocking unit rather than the retreating one"). An elephant stopped by its baseline or by
        // impassable ground loses blocks as any unit does, and is told like one (below), without a Pow.
        else for (int k = m0; k < g.logMsgs().size(); k++) { Msg m = g.logMsgs().get(k);
          if (!m.key.equals("log.elephantBlocked")) continue;
          String who; try { Piece bp = piece(g, m.args[0]); who = bp == null ? "" : name(g, bp); } catch (RuntimeException e) { who = ""; }
          int nb = m.args.length > 1 && m.args[1] instanceof Integer ? (Integer) m.args[1] : 1;
          boolean dice = false; for (int r = r0; r < g.rolls.size(); r++) { Game.Roll rr = g.rolls.get(r); if (rr.title == null || !"roll.trampled".equals(rr.title.key)) dice = true; }
          pow.put(i, new String[] { I18n.t("ui.film.pow.blocked", who), I18n.t("ui.film.pow.elephantLoss", nb), dice ? "D" : "B" }); break; } }   // after the dice when the step rolls them: never ahead of its roll
      if (0 > short0 && shortCounts(g, r0)) {   // a short roll (an imported log): who rolled at whom (Mark, 30 Nov 2026: always the reason)
        Piece shA = null, shD = null;
        for (int r = g.rolls.size() - 1; r >= r0; r--) { Game.Roll rr = g.rolls.get(r); if (rr.title != null && rr.title.args.length >= 2 && piece(g, rr.title.args[0]) != null && piece(g, rr.title.args[1]) != null) { shA = piece(g, rr.title.args[0]); shD = piece(g, rr.title.args[1]); break; } }
        int had = 0 - (0 - short0);
        out.add(GameFilm.SLIP + (shA != null ? I18n.t("ui.story.slip.diceAt", had, 0, name(g, shA), name(g, shD)) : I18n.t("ui.story.slip.dice", had, 0)));
      }
      if (!out.isEmpty()) lines.put(i, out);
      String why = blockedWhy(g, m0, tgtP);
      if (!head.isEmpty() || why != null) {   // a First Strike keeps its own headline, first, over the strike's result and the score (Mark, 28 Nov 2026: "did you
        // decide to omit a first strike report?")
        List<String> hl = new ArrayList<>(head.values());
        if (fsHead) { String fs = head.get(1); hl.remove(fs); hl.add(0, fs); }
        int room = fsHead ? 3 : 2;
        // an ordinary blocked retreat is explained in the popup, under the unit's name (Mark, 2 Dec 2026: "ordinary blocked
        // retreats probably should be a popup explanation rather than "Pow""): why it lost the blocks
        if (why != null) {   // the unit's "cannot retreat" headline (or one made for it), the reason under it; then the rest
          String own = I18n.t("ui.story.head.noRetreat", name(g, tgtP));
          final String tn = name(g, tgtP);
          hl.removeIf(x -> x.contains(tn) && (x.toLowerCase(Locale.ROOT).contains("retreat") || x.toLowerCase(Locale.ROOT).contains("hold")));   // "retreat" or "hold firm": the reason says it better
          int at = fsHead && !hl.isEmpty() ? 1 : 0; hl.add(at, own); hl.add(at + 1, why); room = at + 2;
        }
        headlines.put(i, hl.subList(0, Math.min(room, hl.size())));
      }
    }
  }
  /** Why the target's retreat was blocked and what it cost (null: no ordinary blocked retreat this step; an elephant that
   *  tramples the units in its way has its Pow! instead). */
  private String blockedWhy(Game g, int m0, Piece tgt) {
    if (tgt == null) return null;
    for (int k = m0; k < g.logMsgs().size(); k++) { Msg m = g.logMsgs().get(k);
      if (!m.key.equals("log.retreatBlocked") || piece(g, m.args[0]) != tgt || !(m.args[1] instanceof Integer)) continue;
      int n = (Integer) m.args[1]; if (n <= 0) return null;
      return tgt.gone ? I18n.t("ui.story.head.blockedGone", n) : I18n.t("ui.story.head.blockedWhy", n);
    }
    return null;
  }
  private String ending(Game g, int i) {
    String w = story.winner == null ? "" : sideName(g, Side.valueOf(story.winner)), l = story.winner == null ? "" : sideName(g, Side.valueOf(story.winner).other());
    int a = story.winner == null ? 0 : story.finalScore(story.winner), b = story.winner == null ? 0 : story.finalScore(story.other(story.winner));
    return say("ui.story.end." + story.shape().name().toLowerCase(Locale.ROOT), i, w, l, a, b, story.turns());
  }
  /** The line that opens a highlight after a gap: how the battle stood when we left it and stands now. */
  public String bridge(int from, int to) {
    Game g = new Game(sc, new Random(0));
    int turn = 0, fell = 0;
    for (Event e : story.events) { if (e.step < to) turn = Math.max(turn, e.turn); if (e.kind == Kind.BANNER && e.step >= from && e.step < to) fell++; }
    String a = Side.TOP.name(), b = Side.BOTTOM.name(); int sa = story.score(a, to - 1), sb = story.score(b, to - 1);
    if (fell == 0) return say("ui.story.bridge.quiet", to, turn, fighting(from, to));
    if (sa == sb) return say("ui.story.bridge.level", to, turn, fell, sa);
    String lead = sa > sb ? a : b;
    return say("ui.story.bridge.lead", to, turn, fell, sideName(g, Side.valueOf(lead)), Math.max(sa, sb), Math.min(sa, sb));
  }
  /**
   * The story of a stretch a film leaves out (Mark, 25 Nov 2026: "skip long periods of minimal action but summarise what
   * has been skipped and give the viewer a chance to read it. Make the story more interesting not just 'skipped 2 turns,
   * now turn 6'"): how long it lasted and where the film picks up, the cards each army played, where each army moved
   * (advanced, fell back or shifted, by section), the skirmishing and what it cost, and the banners. Written from the game
   * alone, no AI. {@code g} is the game at {@code to}; {@code was} where each piece stood at {@code from}.
   */
  public List<String> interlude(int from, int to, Game g, Map<Integer, Board.Hex> was, int turn0) {
    // the overview only: where each army advanced, held or fell back, and what was lost; the heading over the battlefield
    // has the turns, the fighting and the banners (Mark, 29 Nov 2026: "The intermissions - no need to going into detail
    // on cards player, how many units moved an average movement etc. just give the overview - advance, hold, fall back
    // and where. The text should be quicker than having the sequence on film")
    List<String> out = new ArrayList<>();
    Side[] both = { Side.TOP, Side.BOTTOM };
    Board.Flank[] order = { Board.Flank.LEFT, Board.Flank.CENTER, Board.Flank.RIGHT };
    double[] dir = towards(g, was);
    for (Side sd : both) {
      Map<Board.Flank, double[]> by = new EnumMap<>(Board.Flank.class);   // {units there, advanced, fell back}
      for (Map.Entry<Integer, Board.Hex> x : was.entrySet()) {
        Piece p = g.piece(x.getKey()); if (p.side != sd || p.isLeader()) continue;
        double adv = 0;
        if (!p.gone && p.hex != null && !p.hex.equals(x.getValue())) {
          double[] a = Board.centre(x.getValue()), b = Board.centre(p.hex);
          adv = ((b[0] - a[0]) * dir[0] + (b[1] - a[1]) * dir[1]) / 1.5 * (sd == Side.TOP ? 1 : -1);
        }
        EnumSet<Board.Flank> f = g.board.flanks(x.getValue(), sd); Board.Flank fl = f.size() == 1 ? f.iterator().next() : Board.Flank.CENTER;
        double[] v = by.computeIfAbsent(fl, k -> new double[3]); v[0]++; if (adv >= 0.6) v[1]++; else if (adv <= -0.6) v[2]++;
      }
      Map<String, List<String>> verbs = new LinkedHashMap<>();
      for (Board.Flank fl : order) {
        double[] v = by.get(fl); if (v == null) continue;
        // a section advanced (or fell back) when a third of its units or more did, more of them than went the other way
        double need = Math.max(1, v[0] / 3.0); String how = v[1] >= need && v[1] > v[2] ? "advance" : v[2] >= need && v[2] > v[1] ? "back" : "hold";
        verbs.computeIfAbsent(how, k -> new ArrayList<>()).add(I18n.t("ui.story.gap.flank." + fl.name()));
      }
      if (verbs.isEmpty()) continue;
      if (verbs.size() == 1) { out.add(I18n.cap(I18n.t("ui.story.gap2.all." + verbs.keySet().iterator().next(), sideName(g, sd)))); continue; }
      StringBuilder line = new StringBuilder();
      for (Map.Entry<String, List<String>> x : verbs.entrySet())
        line.append(line.length() == 0 ? I18n.t("ui.story.gap2.first", sideName(g, sd), join(x.getValue()), I18n.t("ui.story.gap2.verb." + x.getKey()))
            : I18n.t("ui.story.gap2.then", join(x.getValue()), I18n.t("ui.story.gap2.verb." + x.getKey())));
      out.add(I18n.cap(line.toString()) + ".");
    }
    String held0 = I18n.cap(I18n.t("ui.story.gap2.all.hold", sideName(g, Side.TOP))), held1 = I18n.cap(I18n.t("ui.story.gap2.all.hold", sideName(g, Side.BOTTOM)));
    if (out.size() == 2 && out.get(0).equals(held0) && out.get(1).equals(held1)) { out.clear(); out.add(I18n.t("ui.story.gap2.bothHold")); }
    String moves = out.isEmpty() ? say("ui.story.gap.still", to) : String.join(" ", out);
    out.clear(); out.add(moves); brief = moves;
    // what was lost, in a line
    Map<Side, List<String>> lost = new EnumMap<>(Side.class); List<String> leaders = new ArrayList<>();
    for (Event e : story.events) {
      if (e.step < from || e.step >= to) continue;
      if (e.kind == Kind.UNIT_LOST && e.a != null) lost.computeIfAbsent(Side.valueOf(e.side), k -> new ArrayList<>()).add(e.a.replaceFirst("^" + java.util.regex.Pattern.quote(sideName(g, Side.valueOf(e.side))) + "\\s+", ""));
      else if (e.kind == Kind.LEADER_LOST && e.a != null) leaders.add(e.a);
    }
    List<String> ll = new ArrayList<>();
    for (Side sd : both) { List<String> l = lost.get(sd); if (l != null) ll.add(I18n.cap(I18n.t("ui.story.gap2.lost", sideName(g, sd), join(l)))); }
    if (!leaders.isEmpty()) ll.add(say("ui.story.gap.leaders", to, join(leaders)));
    if (!ll.isEmpty()) { out.add(String.join(" ", ll)); brief = moves + " " + String.join(" ", ll); }
    return out;
  }
  /** The most telling line of the last interlude: the fighting and the fallen, else the banners won, else the moves. A
   *  film's scroll opens a one-turn gap with it under the headline (Mark, 26 Nov 2026: "include the headline and summary
   *  in opening part of the scroll (max two lines)"). */
  public String brief;
  /** Melee, ranged combats and evasions, by history step: {melee, ranged, evasions}. */
  private final Map<Integer, int[]> fightAt = new HashMap<>();
  /**
   * What a stretch left out was, in a word or two (Mark, 25 Nov 2026: "your turns 'in manoeuvre' if they include any
   * battling then you should be more descriptive in the headline - inconclusive melee or skirmishing (for ranged combat
   * and evasions) where no units lost"): manoeuvre when nobody fought; skirmishing for ranged combat and evasions;
   * melee (much melee from four) when there was melee, never "inconclusive" (Mark, 1 Dec 2026); fighting when a unit or leader was lost.
   */
  public String fighting(int from, int to) {
    int melee = 0, ranged = 0, lost = 0;
    for (Map.Entry<Integer, int[]> x : fightAt.entrySet()) if (x.getKey() >= from && x.getKey() < to) { melee += x.getValue()[0]; ranged += x.getValue()[1] + x.getValue()[2]; }
    for (Event e : story.events) if (e.step >= from && e.step < to && (e.kind == Kind.UNIT_LOST || e.kind == Kind.LEADER_LOST)) lost++;
    String k = lost > 0 ? "fighting" : melee > 0 && ranged > 0 ? "meleeSkirmish" : melee >= 4 ? "muchMelee" : melee > 0 ? "melee"   /* never "inconclusive" (Mark, 1 Dec 2026): say what happened */ : ranged > 0 ? "skirmish" : "manoeuvre";
    return I18n.t("ui.story.what." + k);
  }
  /** The unit vector from the TOP army towards the BOTTOM army (their units' centres), in board coordinates. */
  static double[] towards(Game g, Map<Integer, Board.Hex> was) {
    double[] t = new double[3], b = new double[3];
    for (Map.Entry<Integer, Board.Hex> x : was.entrySet()) { Piece p = g.piece(x.getKey()); double[] c = Board.centre(x.getValue()); double[] s = p.side == Side.TOP ? t : b; s[0] += c[0]; s[1] += c[1]; s[2]++; }
    if (t[2] == 0 || b[2] == 0) return new double[] { 0, 1 };
    double dx = b[0] / b[2] - t[0] / t[2], dy = b[1] / b[2] - t[1] / t[2], l = Math.hypot(dx, dy);
    return l < 1e-6 ? new double[] { 0, 1 } : new double[] { dx / l, dy / l };
  }
  /** A tactical point, once a game, where the story shows it. */
  private void tip(List<String> out, Set<String> taught, String k, int salt) { if (taught.add("tip." + k)) out.add(say("ui.story.tip." + k, salt)); }
  /** A report for players (GameReport) leaves out the lessons and tips a film teaches by (Mark, 24 Nov 2026: a tournament report). */
  public static boolean plain = Boolean.getBoolean("story.plain");
  String say(String key, int salt, Object... args) {
    if (plain && key.startsWith("ui.story.tip.")) return "";
    if (plain && key.startsWith("ui.story.teach.")) { if (!key.equals("ui.story.teach.firstStrike")) return ""; key = "ui.story.firstStrike"; }
    int[] ta = null; for (Map.Entry<String, int[]> x : TURN_ARGS.entrySet()) if (key.equals(x.getKey()) || key.startsWith(x.getKey() + ".")) ta = x.getValue();
    if (ta != null) { args = args.clone(); for (int i : ta) if (i < args.length && args[i] instanceof Integer) args[i] = turn((Integer) args[i]); }
    String s = story.say(words, key, salt, args); return s == null ? key : I18n.cap(s); }
  /** The arguments of each line that are turns, named as players name them (TurnRef). */
  static final Map<String, int[]> TURN_ARGS = new HashMap<>();
  static {
    for (String k : new String[] { "ui.story.bridge", "ui.story.gap.same", "ui.story.turn" }) TURN_ARGS.put(k, new int[] { 0 });
    TURN_ARGS.put("ui.story.gap.one", new int[] { 0, 1 }); TURN_ARGS.put("ui.story.gap.turns", new int[] { 0, 1, 2 });
    for (String k : new String[] { "ui.story.rep.bigTurn", "ui.story.rep.bigTurnSame", "ui.story.rep.first", "ui.story.rep.firstNoCard", "ui.story.rep.turning" }) TURN_ARGS.put(k, new int[] { 1 });
    TURN_ARGS.put("ui.story.rep.end", new int[] { 4, 8 }); TURN_ARGS.put("ui.story.rep.leader", new int[] { 2 });
    for (String k : new String[] { "ui.story.rep.nearAhead", "ui.story.rep.nearBehind", "ui.story.rep.nearLevel" }) TURN_ARGS.put(k, new int[] { 3 });
    TURN_ARGS.put("ui.story.rep.push", new int[] { 2, 3 });
    for (String k : new String[] { "ui.story.rep.pushNearAhead", "ui.story.rep.pushNearBehind", "ui.story.rep.pushNearLevel" }) TURN_ARGS.put(k, new int[] { 2, 3, 7 });
  }
  /** Turn {@code t} of the game (its running count) as players name it: the side's own count, from the log. */
  public TurnRef turn(int t) {
    if (turnSides == null) {
      turnSides = new HashMap<>(); turnNos = new HashMap<>(); Map<String, Integer> per = new HashMap<>();
      for (Event e : story.events) if (e.kind == Kind.TURN) { turnSides.put(e.turn, e.side); turnNos.put(e.turn, per.merge(e.side, 1, Integer::sum)); }
    }
    String sd = turnSides.get(t); if (sd == null) return TurnRef.of("", t);
    if (namesGame == null) namesGame = new Game(sc, new Random(0));
    return new TurnRef(sideName(namesGame, Side.valueOf(sd)), turnNos.get(t));
  }
  private Map<Integer, String> turnSides; private Map<Integer, Integer> turnNos; private Game namesGame;
  public static String sideName(Game g, Side s) { return s == null ? "" : I18n.side(g, s); }
  static String join(List<String> l) {
    if (l.size() <= 1) return l.isEmpty() ? "" : l.get(0);
    return String.join(", ", l.subList(0, l.size() - 1)) + " " + I18n.t("ui.story.and") + " " + l.get(l.size() - 1);
  }

  // ---------------------------------------------------------------- the report

  /**
   * A game report as players post them on commandsandcolors.net (Mark's own, OT2026 round 4): the battle, each player
   * with their army and banners (the loser first), then two short paragraphs naming the turns and cards that decided it.
   */
  public String report(String scenarioName, String date, String topPlayer, String bottomPlayer) {
    Game g = new Game(sc, new Random(0));
    Side wS = story.winner == null ? null : Side.valueOf(story.winner);
    StringBuilder b = new StringBuilder();
    b.append(date == null || date.isEmpty() ? scenarioName : I18n.t("ui.story.rep.title", scenarioName, date)).append("\n\n");
    Side first = wS == null ? Side.TOP : wS.other();
    for (Side s : new Side[] { first, first.other() }) {
      String who = s == Side.TOP ? topPlayer : bottomPlayer;
      b.append(I18n.t(who == null || who.isEmpty() ? "ui.story.rep.lineNoName" : "ui.story.rep.line", who, sideName(g, s), story.finalScore(s.name()))).append('\n');
    }
    b.append('\n');
    // how it went: first blood, the swings, the turning point and the card that made it
    List<String> p1 = new ArrayList<>();
    Event firstBanner = null; for (Event e : story.events) if (e.kind == Kind.BANNER) { firstBanner = e; break; }
    int firstAt = -1;
    if (firstBanner != null) { String fc = cards(firstBanner.turn, firstBanner.side); firstAt = p1.size();
      p1.add(say(fc.isEmpty() ? "ui.story.rep.firstNoCard" : "ui.story.rep.first", 1, sideName(g, Side.valueOf(firstBanner.side)), firstBanner.turn, fc)); }
    int lc = story.leadChanges(); if (lc > 0) p1.add(say("ui.story.rep.swings", 2, lc));
    for (Event e : story.of(Kind.LEADER_LOST)) p1.add(say("ui.story.rep.leader", e.step, e.a, sideName(g, Side.valueOf(e.side).other()), e.turn));
    int lastT = story.turns(), tp = story.turningPoint(), tpTurn = -1;
    if (lastT > 1 && cards(lastT).isEmpty()) lastT--;   // won by a correction after the turn (an imported v4.3 log): the turn that was played
    // the loser's push, and how near it came (Mark, 24 Nov 2026: "the Persian centre attack sustained through much of
    // the mid-late game and nearly won!!"): told even though it lost
    if (wS != null) {
      String l = story.other(story.winner); Object[] push = story.push(l); int[] near = story.closest(l);
      boolean close = near[0] >= story.target - 1 && near[0] > 0;
      String nearKey = near[0] > near[1] ? "Ahead" : near[0] == near[1] ? "Level" : "Behind";
      if (push != null) p1.add(say(close ? "ui.story.rep.pushNear" + nearKey : "ui.story.rep.push", 8, sideName(g, wS.other()), I18n.t("ui.story.rep.where." + push[0]), push[2], push[3], push[1], near[0], near[1], near[2]));
      else if (close) p1.add(say("ui.story.rep.near" + nearKey, 8, sideName(g, wS.other()), near[0], near[1], near[2]));
    }
    if (tp >= 0 && wS != null) {
      int t = 0, sw = 0, sl = 0;
      for (Event e : story.events) { if (e.step <= tp && e.kind == Kind.BANNER) { if (e.side.equals(story.winner)) sw = e.n; else sl = e.n; } if (e.step == tp) t = e.turn; }
      // a lead taken with the last banner is no turning point: the ending says it (Mark: "this is meaningless, 13 banners
      // WAS the end")
      if (t < lastT && sw < story.finalScore(story.winner)) { tpTurn = t; p1.add(say("ui.story.rep.turning", 3, sideName(g, wS), t, sw, sl, cardsOr(t, wS.name())));
        // the first blood on the turn that turned the battle, by the same side: said once (Mark, 30 Nov 2026: no repeats)
        if (firstAt >= 0 && firstBanner.turn == t && firstBanner.side.equals(wS.name())) p1.remove(firstAt); }
    }
    b.append(String.join(" ", p1)).append("\n\n");
    // how it was won: the biggest turn, the unit of the day, the last banner, the dice
    List<String> p2 = new ArrayList<>();
    if (wS != null) {
      Map<Integer, Integer> gained = new TreeMap<>();
      for (Event e : story.events) if (e.kind == Kind.BANNER && e.side.equals(story.winner)) gained.merge(e.turn, 1, Integer::sum);
      int bestT = -1, best = 0; for (Map.Entry<Integer, Integer> e : gained.entrySet()) if (e.getValue() > best) { best = e.getValue(); bestT = e.getKey(); }
      // each turn's cards are named once in the report
      if (best >= 3 && bestT != lastT) p2.add(say(bestT == tpTurn ? "ui.story.rep.bigTurnSame" : "ui.story.rep.bigTurn", 7, sideName(g, wS), bestT, best, cardsOr(bestT, wS.name())));
      String hero = story.hero(story.winner); if (hero != null && story.kills(story.winner, hero) >= 2) p2.add(say("ui.story.rep.hero", 5, hero, story.kills(story.winner, hero)));
      Story.Shape shape = story.shape();
      int[] down = deepest(story.winner);
      p2.add(say("ui.story.rep.end." + shape.name().toLowerCase(Locale.ROOT), 4, sideName(g, wS), sideName(g, wS.other()), story.finalScore(story.winner), story.finalScore(story.other(story.winner)), lastT, cardsOr(lastT, wS.name()), down[0], down[1], down[2], best >= 3 && bestT == lastT ? best : 0));
    } else p2.add(I18n.t("ui.story.rep.end.unfinished"));
    // the dice: who they helped (Mark: "who benefitted most from luck?")
    String sa = wS == null ? story.sides[0] : story.winner, sb = story.other(sa);
    int[] la = story.luck(sa), lb = story.luck(sb);
    if (la[0] + la[1] + lb[0] + lb[1] > 0) {
      int na = la[0] - la[1], nb = lb[0] - lb[1];
      if (na == nb) p2.add(say("ui.story.rep.luckEven", 6, sideName(g, Side.valueOf(sa)), la[0], la[1], sideName(g, Side.valueOf(sb)), lb[0], lb[1]));
      else {
        boolean aWon = na > nb; int[] lw = aWon ? la : lb, ll = aWon ? lb : la; String fw = aWon ? sa : sb;
        p2.add(say("ui.story.rep.luckFor", 6, sideName(g, Side.valueOf(fw)), lw[0], lw[1], sideName(g, Side.valueOf(story.other(fw))), ll[0], ll[1]));
      }
    }
    b.append(String.join(" ", p2)).append('\n');
    String slips = slipSummary();
    if (slips != null) b.append('\n').append(slips).append('\n');
    return b.toString();
  }
  /** An imported log's slips, counted at the end of the report with the turns they came in (Mark, 29 Nov 2026: yes to
   *  "Import corrections: N (turns ...)"): "Log slips: 3 (Ptolemaic turn 5: 1, Seleucid turn 9: 2)". Null with none. */
  String slipSummary() {
    Game g = new Game(sc, new Random(0)); String turn = null, before = null; boolean fresh = false; int n = 0;
    Map<String, Integer> per = new LinkedHashMap<>();
    for (String h : hist) {
      Action act = Action.decode(h);
      boolean slip = logSlip0(g, act) != null && !(act.type == Action.Type.OVERRIDE && (followsMove(act) || follows(act)));   // the move's slip, counted once
      int m0 = g.logMsgs().size(), short0 = 0, r0 = g.rolls.size();
      try { g.applyRecorded(act); } catch (RuntimeException e) { break; }
      boolean turned = false;
      for (int k = m0; k < g.logMsgs().size(); k++) { Msg m = g.logMsgs().get(k); if (m.key.equals("log.turn")) { before = turn; turn = I18n.t("ui.turn.side", sideName(g, (Side) m.args[0]), m.args[1]); turned = true; } }
      if (0 > short0 && shortCounts(g, r0)) slip = true;   // a short roll (not a Rampage's)
      // a correction made as a turn begins puts right the board the turn before left (the import compares at turn ends)
      String at = slip && fresh && act.type == Action.Type.OVERRIDE && before != null ? before : turn;
      if (slip) { n++; per.merge(at == null ? I18n.t("ui.story.slips.setup") : at, 1, Integer::sum); }
      if (turned) fresh = true; else if (act.type != Action.Type.OVERRIDE) fresh = false;
    }
    if (n == 0) return null;
    List<String> parts = new ArrayList<>(); for (Map.Entry<String, Integer> e : per.entrySet()) parts.add(I18n.t("ui.story.slips.turn", e.getKey(), e.getValue()));
    return I18n.t("ui.story.slips", n, String.join(", ", parts));
  }
  /** The side's worst moment: {its score, the other's, the turn} when it was furthest behind (the first time). */
  int[] deepest(String side) {
    int sa = 0, so = 0, worst = 0; int[] at = { 0, 0, 0 };
    for (Event e : story.events) {
      if (e.kind != Kind.BANNER) continue;
      if (e.side.equals(side)) sa = e.n; else so = e.n;
      if (so - sa > worst) { worst = so - sa; at = new int[] { sa, so, e.turn }; }
    }
    return at;
  }
  /** The cards played in a turn, by name ("Mounted Charge and Line Command"). */
  String cards(int turn) { return cards(turn, null); }
  /** The cards a side played in a turn (a banner won in the other side's turn: its First Strike, if it played one). */
  String cards(int turn, String side) {
    List<String> l = new ArrayList<>();
    for (Event e : story.events) if (e.kind == Kind.CARD && e.turn == turn && e.a != null && (side == null || side.equals(e.side)) && !l.contains(e.a)) l.add(e.a);
    if (l.isEmpty() && side != null) for (Event e : story.events) if (e.kind == Kind.FIRST_STRIKE && e.turn == turn && side.equals(e.side)) { l.add(I18n.card(Card.ARCHERS)); break; }
    return join(l);
  }
  /** The side's own cards that turn, or every card of it if the side played none. */
  String cardsOr(int turn, String side) { String c = cards(turn, side); return c.isEmpty() ? cards(turn) : c; }
}
