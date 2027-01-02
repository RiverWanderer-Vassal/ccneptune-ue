// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BiPredicate;
import ccnepue.engine.*;
import ccnepue.engine.Decision.Kind;
import ccue.engine.Side;
import ccue.ui.CardManifest;
import ccue.ui.ManifestPrivacy;
/**
 * Core's card manifest privacy test (core v0.212.1; Mark, 31 Dec 2026: "it is absolutely essential that manifest feature
 * does not reveal any information to a player or observer that is not known to them") on Neptune's manifest, after
 * Napoleonics' harness. At many points of many random games, for each player of a two-player game (by email is the same
 * seat between moves), an observer, one person playing both sides with hands hidden, and the same with "show both hands":
 * (1) no card is shown in more places than the viewer knows of, worked out here from the game and the rule, not by the
 * manifest's code (the hand cards that viewer's screen shows face up, the card in play, Swell and Squall set aside, the
 * discards), and (2) dealing the cards the viewer can't know differently (the deck, every card face down) changes not one
 * character of the list. Pass and play is not run: it needs the window on screen; it shows a subset of solo's faces.
 * Run under xvfb with -cp "build/mod:<out>:$V/*"; prints ALL OK.
 */
public final class ManifestPrivacyCheck {
  static Field F_DECK, F_HANDS;
  @SuppressWarnings("unchecked") static List<Card> deck(Game g) throws Exception { return (List<Card>) F_DECK.get(g); }
  @SuppressWarnings("unchecked") static List<Card> hand(Game g, Side s) throws Exception { return ((EnumMap<Side, List<Card>>) F_HANDS.get(g)).get(s); }

  static Controller seat(Game[] g, Side me, boolean both, boolean none) {
    return new Controller() {
      public Game game() { return g[0]; }
      public boolean canAct(Side x) { return !none && (both || x == me); }
      public Side viewSide() { return me == null ? Side.BOTTOM : me; }
      public void act(Action x) { }
      public void requestUndo() { }
      public void requestOverride(Action x) { }
      public boolean isObserver() { return none; }
    };
  }
  /** The rule on which hand cards a viewer sees, stated here apart from GamePanel: a player sees their own hand; an
   *  observer none; one person with both sides sees both with "show both hands", else only the side deciding (not when it
   *  only answers), the side on turn when nobody else decides, and an Archers or Reinforced Rams it could play now. */
  static BiPredicate<Side, Card> rule(Game g, String viewer, boolean showBoth) {
    switch (viewer) {
      case "TOP": return (s, c) -> s == Side.TOP;
      case "BOTTOM": return (s, c) -> s == Side.BOTTOM;
      case "observer": return (s, c) -> false;
      default: {
        if (showBoth) return (s, c) -> true;
        Decision d = g.decision();
        return (s, c) -> (d != null && d.side == s && d.kind != Kind.RESPOND)
            || (g.active() == s && (d == null || d.side == null || d.side == s))
            || (d != null && d.side == s && ((c == Card.ARCHERS && d.options.contains("ARCHERS")) || (c == Card.REINFORCED_RAMS && d.options.contains("RRAMS"))));
      }
    }
  }
  static Map<String, Integer> known(Game g, BiPredicate<Side, Card> sees) throws Exception {
    Map<String, Integer> k = new HashMap<>();
    for (Side s : Side.values()) for (Card c : hand(g, s)) if (sees.test(s, c)) k.merge(I18n.card(c), 1, Integer::sum);
    if (g.played() != null) k.merge(I18n.card(g.played()), 1, Integer::sum);
    for (Card c : g.weather) k.merge(I18n.card(c), 1, Integer::sum);
    for (Card c : g.discardPile()) k.merge(I18n.card(c), 1, Integer::sum);
    return k;
  }
  /** Deal again the deck and every hand card the viewer doesn't see; undo puts them back. */
  static Runnable[] redeal(Game g, BiPredicate<Side, Card> sees, long seed) throws Exception {
    List<Card> d = deck(g); List<Card> dOld = new ArrayList<>(d);
    Map<Side, List<Card>> hOld = new EnumMap<>(Side.class); for (Side s : Side.values()) hOld.put(s, new ArrayList<>(hand(g, s)));
    Runnable deal = () -> { try {
      List<Card> pool = new ArrayList<>(d); Map<Side, List<Integer>> free = new EnumMap<>(Side.class);
      for (Side s : Side.values()) { List<Integer> f = new ArrayList<>(); List<Card> h = hand(g, s);
        for (int j = 0; j < h.size(); j++) if (!sees.test(s, h.get(j))) { f.add(j); pool.add(h.get(j)); } free.put(s, f); }
      Collections.shuffle(pool, new Random(seed));
      // a face-down slot takes only a card whose face would stay down there (an Archers the screen would show is known
      // not to be among them: the screen shows every Archers of that hand)
      for (Side s : Side.values()) { List<Card> h = hand(g, s);
        for (int j : free.get(s)) { int at = 0; while (at < pool.size() - 1 && sees.test(s, pool.get(at))) at++; h.set(j, pool.remove(at)); } }
      for (int j = 0; j < d.size(); j++) d.set(j, pool.get(j));
    } catch (Exception e) { throw new RuntimeException(e); } };
    Runnable undo = () -> { try {
      d.clear(); d.addAll(dOld); for (Side s : Side.values()) { List<Card> h = hand(g, s); h.clear(); h.addAll(hOld.get(s)); }
    } catch (Exception e) { throw new RuntimeException(e); } };
    return new Runnable[] { deal, undo };
  }

  public static void main(String[] a) throws Exception {
    F_DECK = Game.class.getDeclaredField("deck"); F_HANDS = Game.class.getDeclaredField("hands");
    F_DECK.setAccessible(true); F_HANDS.setAccessible(true);
    int views = 0, reshuffles = 0, weatherSeen = 0, partial = 0; List<String> problems = new ArrayList<>();
    int runs = Integer.getInteger("runs", 3);
    for (String f : a) { Scenario sc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), "UTF-8"));
      for (int run = 0; run < runs; run++) {
        Random r = new Random(run * 31L + 5); Game[] gg = { new Game(sc, r) }; Game g = gg[0]; g.start(Collections.emptySet());
        RandomPlayer pl = new RandomPlayer(r);
        Map<String, GamePanel> panels = new LinkedHashMap<>();
        panels.put("TOP", new GamePanel(seat(gg, Side.TOP, false, false)));
        panels.put("BOTTOM", new GamePanel(seat(gg, Side.BOTTOM, false, false)));
        panels.put("observer", new GamePanel(seat(gg, null, false, true)));
        panels.put("solo", new GamePanel(seat(gg, null, true, false)));
        int lastDiscard = 0, rejects = 0;
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
          try { g.apply(pl.choose(g)); rejects = 0; } catch (ccue.engine.GameError e) { if (++rejects > 200) break; i--; continue; }
          if (g.discardPile().size() < lastDiscard) reshuffles++;
          lastDiscard = g.discardPile().size();
          if (i % 5 != 0) continue;
          if (!g.weather.isEmpty()) weatherSeen++;
          for (boolean showBoth : new boolean[] { false, true }) {
            ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, showBoth);
            for (Map.Entry<String, GamePanel> v : panels.entrySet()) {
              if (showBoth && !v.getKey().equals("solo")) continue;
              GamePanel gp = v.getValue(); Controller c = gp.c;
              BiPredicate<Side, Card> sees = rule(g, v.getKey(), showBoth);
              if (v.getKey().equals("solo") && !showBoth) for (Side s : Side.values()) for (Card k : hand(g, s)) if (!sees.test(s, k)) { partial++; break; }
              Runnable[] rd = redeal(g, sees, i * 101L + run);
              problems.addAll(ManifestPrivacy.check(sc.code + " run " + run + " step " + i + " " + v.getKey() + (showBoth ? " (both hands shown)" : ""),
                  () -> new NepCardManifest(c, gp::faceUp).decks(), known(g, sees), rd[0], rd[1]));
              views++;
            }
          }
        }
      }
    }
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    for (String p : problems.subList(0, Math.min(20, problems.size()))) System.out.println("BAD " + p);
    System.out.println("views " + views + ", reshuffles " + reshuffles + ", views with Swell/Squall set aside " + weatherSeen + ", solo views with a hand face down " + partial);
    System.out.println(problems.isEmpty() && views > 0 && reshuffles > 0 && partial > 0 ? "ALL OK (" + views + " views)" : "FAILED " + problems.size());
    System.exit(problems.isEmpty() ? 0 : 1);
  }
}
