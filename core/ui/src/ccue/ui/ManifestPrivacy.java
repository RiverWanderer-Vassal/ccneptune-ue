// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import java.util.*;
import java.util.function.Supplier;

/**
 * The card manifest's privacy test (Mark, 31 Dec 2026: "it is absolutely essential that manifest feature does not reveal
 * any information to a player or observer that is not known to them"). Every game's manifest must pass it, for every
 * viewer, before it ships: core standard row "Card manifest", register {@code manifest.private}.
 *
 * <p>Two checks, both on exactly what the window would show ({@link CardManifest#build}: every line's words, count and
 * colour, deck and card totals included), so nothing can be read from a count, a grey line or a total either:
 * <ol>
 * <li><b>Never more than known</b> ({@link #overKnown}): for each card, the copies the list puts anywhere but Hidden are
 *     no more than the viewer knows of, by the game's own rule on known cards ("Known and unknown cards"), worked out by
 *     the test from the game's state and not by the manifest's code.
 * <li><b>The unknown can't be told apart</b> ({@link #differs}): deal the cards this viewer can't know differently (shuffle
 *     the draw deck together with every hand and set-aside place the viewer can't see, keeping each one's size) and the
 *     list must not change by a single character. This catches what the first check can't name in advance: an order, a
 *     place's words, a total that moves. One new deal can happen to match the old one where it matters, so a game's test
 *     runs it at many points of many games.
 * </ol>
 *
 * <p>Viewers a game's test covers, each where the game has it: each player; an observer (no hand at all); a partner in a
 * team game (sees only what the game shows of the partner's hand); pass and play (only the side whose player pressed);
 * by email (the side whose turn it is not, between moves); hidden hands on and off, solo included; after a reshuffle (the
 * old discards read Hidden again); with set-aside cards (own seen, others' Hidden); and a solo system's face-down cards.
 */
public final class ManifestPrivacy {
  private ManifestPrivacy() {}

  /** The list exactly as the window shows it: one line each, level, colour role and words. */
  public static List<String> shown(CardManifest.Host h) {
    List<String> out = new ArrayList<>();
    for (CardManifest.Line l : CardManifest.build(h)) out.add(l.level + "|" + (l.role == null ? "" : l.role.name()) + "|" + l.text);
    return out;
  }

  /** For each card name (all decks together), the copies the list places anywhere but Hidden. */
  public static Map<String, Integer> seen(List<CardManifest.Deck> decks) {
    Map<String, Integer> out = new TreeMap<>();
    for (CardManifest.Deck d : decks) for (CardManifest.Row r : d.rows) {
      int n = CardManifest.seen(r);
      if (n > 0) out.merge(r.name, n, Integer::sum);
    }
    return out;
  }

  /**
   * Check 1: the cards the list shows to this viewer beyond what {@code known} (card name to copies the viewer knows of,
   * from the game's own rule) allows, one line each ("Order Two Units Center: shows 2, knows 1"); empty when none.
   * Lines a game marks HIDDEN never count; Hidden itself is the total less what is seen, so it can't tell more.
   */
  public static List<String> overKnown(List<CardManifest.Deck> decks, Map<String, Integer> known) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, Integer> e : seen(decks).entrySet()) {
      int k = known.getOrDefault(e.getKey(), 0);
      if (e.getValue() > k) out.add(e.getKey() + ": shows " + e.getValue() + ", knows " + k);
    }
    return out;
  }

  /**
   * Check 2: null when the two lists are the same to the character, else the first difference. {@code a} and {@code b}
   * are the same game for the same viewer, with the cards that viewer can't know dealt differently.
   */
  public static String differs(CardManifest.Host a, CardManifest.Host b) {
    List<String> x = shown(a), y = shown(b);
    for (int i = 0; i < Math.max(x.size(), y.size()); i++) {
      String p = i < x.size() ? x.get(i) : "(none)", q = i < y.size() ? y.get(i) : "(none)";
      if (!p.equals(q)) return "line " + (i + 1) + ": \"" + p + "\" against \"" + q + "\"";
    }
    return null;
  }

  /** Both checks for one viewer: {@code view} gives the manifest now, {@code redeal} deals the unknown cards afresh (and
   *  {@code undo} puts them back). Problems as lines; empty when it passes. */
  public static List<String> check(String viewer, Supplier<List<CardManifest.Deck>> view, Map<String, Integer> known, Runnable redeal, Runnable undo) {
    List<String> out = new ArrayList<>();
    List<CardManifest.Deck> before = view.get();
    for (String s : overKnown(before, known)) out.add(viewer + ": " + s);
    if (redeal != null) {
      CardManifest.Host h0 = host(before);
      redeal.run();
      try {
        String d = differs(h0, host(view.get()));
        if (d != null) out.add(viewer + ": changes when the unknown cards are dealt differently, " + d);
      } finally { if (undo != null) undo.run(); }
    }
    return out;
  }

  /** A host over fixed decks (core's English words), for comparing two lists. */
  public static CardManifest.Host host(List<CardManifest.Deck> decks) { return () -> decks; }
}
