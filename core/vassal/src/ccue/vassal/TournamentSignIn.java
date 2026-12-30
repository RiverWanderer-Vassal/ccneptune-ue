// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.vassal;

import ccue.tournament.Players;
import java.awt.Component;

/**
 * Connects a game's tournament players ({@link Players}) to the module's Discord sign-in: who the player is
 * ({@link AccountIdentity}), the secret their tournament codes come from, and the Sign in with Discord window.
 * Call once at start, after {@link Players#init}.
 */
public final class TournamentSignIn {
  private TournamentSignIn() {}
  public static void wire(Players p, Component near, ccue.ui.Strings words) {
    p.account = () -> {
      try { AccountIdentity ai = AccountIdentity.get(); return ai.signedIn() ? new String[] { ai.rosterId(), ai.name() } : new String[2]; }
      catch (RuntimeException e) { return new String[2]; }
    };
    p.secret = purpose -> {
      try { AccountIdentity ai = AccountIdentity.get(); return ai.signedIn() ? ai.account().secret(purpose) : null; }
      catch (RuntimeException e) { return null; }
    };
    p.signIn = done -> FairPlaySignIn.window(near, words, done);
  }
}
