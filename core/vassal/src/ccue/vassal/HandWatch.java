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
 * it, or this player's seat held by another key. Pure: the game asks off the event thread and shows what comes back.
 *
 * <p>What it needs is little: {@link HandService#news} when the game comes up (with the deck, {@link #deckMatches}), then
 * what each deal's reply brings ({@link HandService.Deal#news}), at no cost of its own, and a question again only when the
 * game has gone on for {@link #QUIET_MS} without one ({@link #due}). Until service 0.6.72 the whole record was read every
 * minute.
 *
 * <p>An action in progress asks the service first and reaches the other computers after, so a reveal is reported only
 * when the game has gone on by another action since it was first seen here and still does not show the card.
 */
public final class HandWatch {
  public enum Kind { /** Card k of this player's was revealed to seat by, and no action shows it. */ REVEALED, /** Another key holds seat. */ SEAT_TAKEN,
    /** The player of seat by held this player's seat before leaving it, so has seen its cards (service 0.6.72). */ SEEN }
  public static final class Finding { public final Kind kind; public final String seat, by; public final int k;
    Finding(Kind kind, String seat, String by, int k) { this.kind = kind; this.seat = seat; this.by = by; this.k = k; }
    @Override public String toString() { return kind + " " + seat + " " + by + " " + k; } }

  private static final Pattern EVENT = Pattern.compile("\\{\"kind\":\"revealed\",\"seat\":\"([^\"]*)\",\"detail\":\"(?:[^\"\\\\]|\\\\.)*\",\"asker\":\"([^\"]*)\",\"k\":(\\d+)");
  private static final Pattern CLAIM = Pattern.compile("\\{\"seat\":\"([^\"]*)\",\"pub\":\"([^\"]*)\"(?:,\"was\":\"([^\"]*)\")?");
  /** How long a game goes on without news before it is asked for. */
  public static long QUIET_MS = 10 * 60_000L;
  private static final Pattern UPTO = Pattern.compile("\"upto\":(\\d+)");
  /** Reveals not explained yet: card to {seat, asker}. */
  private final Map<Integer, String[]> open = new java.util.TreeMap<>();
  private int upto; private long heardAt; private int heardActions = -1; private boolean heard, light = true;
  /** The last event heard of, for the next deal or question; negative until the first answer. */
  public synchronized int since() { return heard ? upto : -1; }
  /** Whether to ask now ({@link HandService#news}): nothing heard yet, or the game went on and was quiet too long. */
  public synchronized boolean due(long now, int actions) { return !heard || actions != heardActions && now - heardAt >= (light ? QUIET_MS : Math.min(QUIET_MS, 60_000L)); }
  /** News (or a whole record) has come: what is new and unexplained, as {@link #check}. */
  public synchronized List<Finding> hear(String news, Map<String, String> mine, IntPredicate shown, int actions, long now) {
    Matcher m = UPTO.matcher(news); light = m.find();   // (a service before 0.6.72 sends the whole record, and nothing with a deal: asked every minute, as before)
    if (light) upto = Math.max(upto, Integer.parseInt(m.group(1)));
    heard = true; heardAt = now; heardActions = actions;
    return check(news, mine, shown, actions);
  }
  /** Looks again at what was heard, now the game has gone on: nothing is asked. */
  public synchronized List<Finding> look(Map<String, String> mine, IntPredicate shown, int actions) { return open.isEmpty() ? new ArrayList<>() : check("", mine, shown, actions); }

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
      if (mine.containsKey(seat) && !mine.containsKey(by)) open.put(k, new String[] { seat, by });
    }
    for (java.util.Iterator<Map.Entry<Integer, String[]>> i = open.entrySet().iterator(); i.hasNext(); ) {
      Map.Entry<Integer, String[]> e = i.next(); int k = e.getKey();
      if (shown.test(k) || told.contains("R" + k)) { i.remove(); continue; }
      if (actions > firstSeen.computeIfAbsent(k, x -> actions)) { told.add("R" + k); out.add(new Finding(Kind.REVEALED, e.getValue()[0], e.getValue()[1], k)); i.remove(); }
    }
    int c = record.indexOf("\"claims\":["), e = c < 0 ? -1 : record.indexOf(']', c);
    if (e > 0) {
      m = CLAIM.matcher(record.substring(c, e));
      while (m.find()) {
        if (mine.containsKey(m.group(1))) { if (!mine.get(m.group(1)).equals(m.group(2)) && told.add("S" + m.group(1) + m.group(2))) out.add(new Finding(Kind.SEAT_TAKEN, m.group(1), "", 0)); }
        else if (m.group(3) != null) for (String s : m.group(3).split(",")) if (mine.containsKey(s) && told.add("W" + s + m.group(1))) out.add(new Finding(Kind.SEEN, s, m.group(1), 0));
      }
    }
    return out;
  }
}
