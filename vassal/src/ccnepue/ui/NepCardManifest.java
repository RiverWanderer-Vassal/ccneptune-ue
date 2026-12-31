// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;

import ccnepue.engine.*;
import ccue.engine.Side;
import ccue.ui.CardManifest;
import java.awt.Component;
import java.util.*;

/**
 * Neptune's card manifest (core CardManifest, v0.209.0; Mark, 31 Dec 2026: a twisty list, deck › card › each copy's place
 * in colour). Only what this player may see is reported (core standard "Known and unknown cards"): their own hand (both
 * hands only when both are played here), the card in play, the discards, Swell and Squall set aside face up. Core works
 * out Hidden (the draw deck, the other hand) itself.
 */
public final class NepCardManifest implements CardManifest.Host {
  final Controller c;
  NepCardManifest(Controller c) { this.c = c; }

  public static void toggle(Component near, Controller c) { CardManifest.toggle(near, I18n.t("ui.manifest.title"), new NepCardManifest(c), "ccnepue/manifest"); }

  @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }

  @Override public List<CardManifest.Deck> decks() {
    Game g = c.game(); if (g == null) return Collections.emptyList();
    boolean epicDeck = g.scenario.cols >= 20;   // as Game: the Epic battlefield plays with the Epic deck
    List<Side> mine = new ArrayList<>(); for (Side s : Side.values()) if (c.canAct(s) && c.canSeeHand(s)) mine.add(s);
    List<Card> inPlay = new ArrayList<>();
    if (g.epic != null) inPlay.addAll(g.epic.playedCards); else if (g.played() != null) inPlay.add(g.played());
    List<CardManifest.Row> rows = new ArrayList<>();
    for (Card k : Card.values()) {
      int total = epicDeck ? k.epicCount : k.count;
      if (total <= 0 || k.isHidden()) continue;
      List<CardManifest.Place> ps = new ArrayList<>(); int held = 0;
      for (Side s : mine) {
        int n = Collections.frequency(g.hand(s), k); held += n;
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
