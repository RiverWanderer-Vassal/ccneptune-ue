package ccue.vassal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Watches the fair play service's record of a hidden-hands game for this player (docs/fair-play.md rule 13). The service
 * does not know the rules, so a player of the game can ask it to reveal another's card; the record then names them. This
 * finds what the game does not explain: this player's card revealed at another seat's asking though the game never showed
 * it, or this player's seat held by another key. Pure: the game fetches {@link HandService#record} off the event thread
 * and shows what comes back.
 *
 * <p>An action in progress asks the service first and reaches the other computers after, so a reveal is reported only
 * when the game has gone on by another action since it was first seen here and still does not show the card.
 */
public final class HandWatch {
  public enum Kind { /** Card k of this player's was revealed to seat by, and no action shows it. */ REVEALED, /** Another key holds seat. */ SEAT_TAKEN }
  public static final class Finding { public final Kind kind; public final String seat, by; public final int k;
    Finding(Kind kind, String seat, String by, int k) { this.kind = kind; this.seat = seat; this.by = by; this.k = k; }
    @Override public String toString() { return kind + " " + seat + " " + by + " " + k; } }

  private static final Pattern EVENT = Pattern.compile("\\{\"kind\":\"revealed\",\"seat\":\"([^\"]*)\",\"detail\":\"(?:[^\"\\\\]|\\\\.)*\",\"asker\":\"([^\"]*)\",\"k\":(\\d+)");
  private static final Pattern CLAIM = Pattern.compile("\\{\"seat\":\"([^\"]*)\",\"pub\":\"([^\"]*)\"");
  private final Map<Integer, Integer> firstSeen = new HashMap<>();
  private final Set<String> told = new HashSet<>();

  /** Whether the deck registered with the service is the one this battle should have, copy for copy (Mark, 31 Dec 2026):
   *  deck is what this computer works out from the scenario and the start options. True too for a record that does not
   *  list its deck (a service before 0.6.71). */
  public static boolean deckMatches(String record, java.util.Collection<String> deck) {
    Matcher m = DECK.matcher(record);
    if (!m.find()) return true;
    List<String> theirs = new ArrayList<>(), ours = new ArrayList<>(deck);
    Matcher c = Pattern.compile("\"([^\"]*)\"").matcher(m.group(1)); while (c.find()) theirs.add(c.group(1));
    java.util.Collections.sort(theirs); java.util.Collections.sort(ours);
    return theirs.equals(ours);
  }
  private static final Pattern DECK = Pattern.compile("\"deck\":\\[([^\\]]*)\\]");

  /** What is new and unexplained. record: the service's (JSON); mine: this computer's seats, each with its public key;
   *  shown: whether the game shows card k; actions: how many actions the game has. Each finding is given once. */
  public synchronized List<Finding> check(String record, Map<String, String> mine, IntPredicate shown, int actions) {
    List<Finding> out = new ArrayList<>();
    Matcher m = EVENT.matcher(record);
    while (m.find()) {
      String seat = m.group(1), by = m.group(2); int k = Integer.parseInt(m.group(3));
      if (!mine.containsKey(seat) || mine.containsKey(by) || shown.test(k)) continue;
      int at = firstSeen.computeIfAbsent(k, x -> actions);
      if (actions > at && told.add("R" + k)) out.add(new Finding(Kind.REVEALED, seat, by, k));
    }
    int c = record.indexOf("\"claims\":["), e = c < 0 ? -1 : record.indexOf(']', c);
    if (e > 0) {
      m = CLAIM.matcher(record.substring(c, e));
      while (m.find()) if (mine.containsKey(m.group(1)) && !mine.get(m.group(1)).equals(m.group(2)) && told.add("S" + m.group(1) + m.group(2))) out.add(new Finding(Kind.SEAT_TAKEN, m.group(1), "", 0));
    }
    return out;
  }
}
