// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.ui.CardManifest;
import java.awt.Component;
import java.awt.Window;
import java.util.*;

/**
 * Neptune's card manifest (core CardManifest, v0.209.0; Mark, 31 Dec 2026: a twisty list, deck › card › each copy's place
 * in colour). Only what this player may see is reported (core standard "Known and unknown cards"; Mark, 31 Dec 2026:
 * "it is absolutely essential that manifest feature does not reveal any information to a player or observer that is not
 * known to them"): the hand cards the screen shows face up, by the screen's own rule ({@link GamePanel#faceUp}: in solo
 * the side not deciding keeps its hand face down, pass and play shows only the side whose player pressed), the card in
 * play, the discards, Swell and Squall set aside face up. Core works out Hidden (the draw deck, every card face down).
 * Tested by harness/ccnepue/ui/ManifestPrivacyCheck on core {@link ccue.ui.ManifestPrivacy} for every viewer (standard
 * manifest.private).
 */
public final class NepCardManifest implements CardManifest.Host {
  final Controller c;
  /** Whether the screen shows this card of this side's hand face up (GamePanel.faceUp): the manifest lists no other. */
  final java.util.function.BiPredicate<Side, Card> faceUp;
  /** Who is looking (core Host.viewer, v0.214.0): seat, observer, pass-and-play side, whose hands show face up. */
  final java.util.function.Supplier<String> viewer;
  NepCardManifest(Controller c, java.util.function.BiPredicate<Side, Card> faceUp) { this(c, faceUp, () -> ""); }
  NepCardManifest(Controller c, java.util.function.BiPredicate<Side, Card> faceUp, java.util.function.Supplier<String> viewer) { this.c = c; this.faceUp = faceUp; this.viewer = viewer; }

  /** One window for the More… item and the button on the card table (one prefs node; core OwnWindow minimises it like the chat). */
  public static final String PREFS = "ccnepue/manifest";
  public static Window toggle(Component near, Controller c, java.util.function.BiPredicate<Side, Card> faceUp, java.util.function.Supplier<String> viewer) { return CardManifest.toggle(near, I18n.t("ui.manifest.title"), new NepCardManifest(c, faceUp, viewer), PREFS); }

  @Override public String viewer() { try { return String.valueOf(viewer.get()); } catch (RuntimeException e) { return ""; } }

  @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }

  @Override public List<CardManifest.Deck> decks() {
    Game g = c.game(); if (g == null) return Collections.emptyList();
    boolean epicDeck = g.scenario.cols >= 20;   // as Game: the Epic battlefield plays with the Epic deck
    Map<Side, List<Card>> up = new EnumMap<>(Side.class);   // each side's cards shown face up here
    for (Side s : Side.values()) { List<Card> l = new ArrayList<>(); for (Card k : g.hand(s)) if (!k.isHidden() && faceUp.test(s, k)) l.add(k); if (!l.isEmpty()) up.put(s, l); }
    List<Side> mine = new ArrayList<>(up.keySet());
    List<Card> inPlay = new ArrayList<>();
    if (g.epic != null) inPlay.addAll(g.epic.playedCards); else if (g.played() != null) inPlay.add(g.played());
    List<CardManifest.Row> rows = new ArrayList<>();
    for (Card k : Card.values()) {
      int total = epicDeck ? k.epicCount : k.count;
      if (total <= 0 || k.isHidden()) continue;
      List<CardManifest.Place> ps = new ArrayList<>(); int held = 0;
      for (Side s : mine) {
        int n = Collections.frequency(up.get(s), k); held += n;
        if (n > 0) ps.add(new CardManifest.Place(CardManifest.Role.IN_HAND, mine.size() > 1 ? I18n.t("ui.manifest.IN_HAND") + " (" + I18n.side(g, s) + ")" : null, n));
      }
      int w = Collections.frequency(g.weather, k), d = Collections.frequency(g.discardPile(), k);
      int p = Math.min(Collections.frequency(inPlay, k), Math.max(0, total - held - w - d));   // at the turn's end the card played is already among the discards
      if (p > 0) ps.add(new CardManifest.Place(CardManifest.Role.IN_PLAY, null, p));
      if (w > 0) ps.add(new CardManifest.Place(CardManifest.Role.SET_ASIDE, null, w));
      if (d > 0) ps.add(new CardManifest.Place(CardManifest.Role.DISCARDED, null, d));
      rows.add(new CardManifest.Row(I18n.card(k), total, ps));
    }
    return Collections.singletonList(new CardManifest.Deck(I18n.t("ui.manifest.deck"), rows));
  }
}
