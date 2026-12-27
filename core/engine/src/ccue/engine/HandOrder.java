package ccue.engine;

import java.util.*;
import java.util.function.Function;

/**
 * The order of the cards in a player's hand, the same in every UE game (Mark, 22 Nov 2026: "Command card hands sort by
 * section and number of orders. Multi section next in alpa order. Then tactic cards in alpha order"): first the cards
 * for one section, left, then centre, then right, each by the number of orders it gives (fewest first) and then by
 * name; then the cards for more than one section, by name; then the tactic cards, by name. The game says what each card
 * is ({@link Card}); no game's cards are known here.
 */
public final class HandOrder {
  private HandOrder() { }

  /** What a card is, for sorting. */
  public enum Kind { SECTION, MULTI, TACTIC }
  /** The board's sections, left to right as the player sees them. */
  public enum Section { LEFT, CENTER, RIGHT }

  /** A card as the order needs it: its kind, its section (for a section card), the orders it gives, and its name in
   *  the player's language (the alphabetical order follows what the player reads). */
  public static final class Card {
    public final Kind kind; public final Section section; public final int orders; public final String name;
    public Card(Kind kind, Section section, int orders, String name) {
      this.kind = kind; this.section = section; this.orders = orders; this.name = name == null ? "" : name;
    }
    public static Card section(Section s, int orders, String name) { return new Card(Kind.SECTION, s, orders, name); }
    public static Card multi(String name) { return new Card(Kind.MULTI, null, 0, name); }
    public static Card tactic(String name) { return new Card(Kind.TACTIC, null, 0, name); }
  }

  private static final java.text.Collator COLLATOR = java.text.Collator.getInstance();
  static { COLLATOR.setStrength(java.text.Collator.SECONDARY); }

  /** The order of two cards. */
  public static final Comparator<Card> ORDER = (a, b) -> {
    int k = Integer.compare(a.kind.ordinal(), b.kind.ordinal());
    if (k != 0) return k;
    if (a.kind == Kind.SECTION) {
      int s = Integer.compare(a.section == null ? 9 : a.section.ordinal(), b.section == null ? 9 : b.section.ordinal());
      if (s != 0) return s;
      int o = Integer.compare(a.orders, b.orders);
      if (o != 0) return o;
    }
    synchronized (COLLATOR) { return COLLATOR.compare(a.name, b.name); }
  };

  /** The game's cards in hand order, by what {@code describe} says each is (a stable sort: equal cards keep their order). */
  public static <T> List<T> sort(Collection<T> hand, Function<? super T, Card> describe) {
    List<T> l = new ArrayList<>(hand);
    Map<T, Card> seen = new IdentityHashMap<>();
    l.sort((x, y) -> ORDER.compare(seen.computeIfAbsent(x, describe::apply), seen.computeIfAbsent(y, describe::apply)));
    return l;
  }
}
