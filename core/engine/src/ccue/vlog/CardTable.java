package ccue.vlog;

import java.text.Normalizer;
import java.util.*;

/**
 * A legacy module's card table, kept in step with a UE game's cards. The game's deck is initialised from its storage
 * deck into the draw deck card by card (what a module's "choose a deck" panel does); then after each UE action, sync
 * moves cards so that each seat's hand, the played spots and the discard pile hold what the UE game holds: cards that
 * left a hand go to that seat's played spot, cards reaching the discard pile come from the played spots first, extra
 * discard cards are reshuffled into the draw deck, and cards that came into a hand are drawn from the draw deck.
 * Which cards: the UE game's; which copy of a card: any. Card names match ignoring case, accents and punctuation.
 *
 * Places are keys: STORE, DRAW, DISC, HAND:&lt;seat&gt;, PLAY:&lt;seat&gt;; each has a map and a position.
 */
public final class CardTable {
  public static final class Card { public final LegacyPiece piece; String at; Card(LegacyPiece p) { piece = p; } }
  public static final class Place { final String map; final int x, y; public Place(String map, int x, int y) { this.map = map; this.x = x; this.y = y; } }

  final Map<String, List<Card>> stacks = new LinkedHashMap<>();
  final Map<String, Place> places = new HashMap<>();
  public final List<String> missing = new ArrayList<>();
  public int moves;

  /** cards: the storage deck's cards, bottom first; seats: e.g. TOP, BOTTOM. */
  public CardTable(List<LegacyPiece> cards, Place store, Place draw, Place discard, Map<String, Place> hands, Map<String, Place> played) {
    place("STORE", store); place("DRAW", draw); place("DISC", discard);
    for (Map.Entry<String, Place> e : hands.entrySet()) place("HAND:" + e.getKey(), e.getValue());
    for (Map.Entry<String, Place> e : played.entrySet()) place("PLAY:" + e.getKey(), e.getValue());
    for (LegacyPiece p : cards) { Card c = new Card(p); c.at = "STORE"; stacks.get("STORE").add(c); }
  }
  private void place(String key, Place p) { places.put(key, p); stacks.put(key, new ArrayList<>()); }

  public int count(String key) { List<Card> l = stacks.get(key); return l == null ? 0 : l.size(); }

  void move(LogBuilder log, Card c, String to) {
    List<Card> from = stacks.get(c.at), dest = stacks.get(to); Place p = places.get(to);
    int i = from.indexOf(c); String oldUnder = i > 0 ? from.get(i - 1).piece.id : null; from.remove(i);
    String under = dest.isEmpty() ? null : dest.get(dest.size() - 1).piece.id;
    log.move(c.piece, p.map, p.x, p.y, under, oldUnder);
    dest.add(c); c.at = to; moves++;
  }

  /**
   * A set-up with the deck already in the draw deck (some legacy set-ups come with it preset, their storage decks
   * empty): these cards start in the draw deck, with no moves logged. Use it instead of initialise.
   */
  public void preset(List<LegacyPiece> drawDeck) { for (LegacyPiece p : drawDeck) { Card c = new Card(p); c.at = "DRAW"; stacks.get("DRAW").add(c); } }

  /** The panel's initialisation: every card from storage into the draw deck. */
  public void initialise(LogBuilder log) { List<Card> s = stacks.get("STORE"); while (!s.isEmpty()) move(log, s.get(s.size() - 1), "DRAW"); }

  public static String norm(String s) { return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }
  static Map<String, Integer> tally(Collection<String> names) { Map<String, Integer> m = new HashMap<>(); for (String n : names) m.merge(norm(n), 1, Integer::sum); return m; }
  Map<String, Integer> tallyAt(String key) { Map<String, Integer> m = new HashMap<>(); for (Card c : stacks.get(key)) m.merge(norm(c.piece.name), 1, Integer::sum); return m; }
  Card take(String name, String... from) {
    for (String k : from) { List<Card> l = stacks.get(k); if (l == null) continue; for (int i = l.size() - 1; i >= 0; i--) if (norm(l.get(i).piece.name).equals(name)) return l.get(i); }
    return null;
  }

  /**
   * Bring the table into line: hands (seat → card names) and the discard pile (card names) as the UE game has them.
   * Returns the cards discarded from a played spot (seat, card name), for the module's "discards" report.
   */
  public List<String[]> sync(LogBuilder log, Map<String, ? extends Collection<String>> hands, Collection<String> discard) {
    List<String[]> discarded = new ArrayList<>();
    List<String> plays = new ArrayList<>(); for (String s : hands.keySet()) plays.add("PLAY:" + s);
    // 1. cards that left a hand: to that seat's played spot
    for (Map.Entry<String, ? extends Collection<String>> h : hands.entrySet()) {
      Map<String, Integer> want = tally(h.getValue()), have = tallyAt("HAND:" + h.getKey());
      for (Map.Entry<String, Integer> e : have.entrySet())
        for (int n = e.getValue() - want.getOrDefault(e.getKey(), 0); n > 0; n--) move(log, take(e.getKey(), "HAND:" + h.getKey()), "PLAY:" + h.getKey());
    }
    // 2. the discard pile: cards added (from the played spots first), then any reshuffled into the draw deck
    Map<String, Integer> want = tally(discard), have = tallyAt("DISC");
    List<String> from = new ArrayList<>(plays); from.add("DRAW"); for (String s : hands.keySet()) from.add("HAND:" + s);
    for (Map.Entry<String, Integer> e : want.entrySet())
      for (int n = e.getValue() - have.getOrDefault(e.getKey(), 0); n > 0; n--) {
        Card c = take(e.getKey(), from.toArray(new String[0]));
        if (c == null) { missing.add(e.getKey()); continue; }
        if (c.at.startsWith("PLAY:")) discarded.add(new String[] { c.at.substring(5), c.piece.name });
        move(log, c, "DISC");
      }
    have = tallyAt("DISC");
    for (Map.Entry<String, Integer> e : have.entrySet())
      for (int n = e.getValue() - want.getOrDefault(e.getKey(), 0); n > 0; n--) move(log, take(e.getKey(), "DISC"), "DRAW");
    // 3. cards that came into a hand: from the draw deck (or back from a played spot)
    for (Map.Entry<String, ? extends Collection<String>> h : hands.entrySet()) {
      Map<String, Integer> w = tally(h.getValue()), hv = tallyAt("HAND:" + h.getKey());
      List<String> src = new ArrayList<>(); src.add("DRAW"); src.add("PLAY:" + h.getKey()); src.addAll(plays); src.add("DISC");
      for (Map.Entry<String, Integer> e : w.entrySet())
        for (int n = e.getValue() - hv.getOrDefault(e.getKey(), 0); n > 0; n--) {
          Card c = take(e.getKey(), src.toArray(new String[0]));
          if (c == null) { missing.add(e.getKey()); continue; }
          move(log, c, "HAND:" + h.getKey());
        }
    }
    return discarded;
  }
}
