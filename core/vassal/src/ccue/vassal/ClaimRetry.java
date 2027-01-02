// SPDX-License-Identifier: LGPL-2.1-only
package ccue.vassal;

/**
 * How a hidden-hands game reads the dice site's answer when it claims a seat's hand, and when it asks again (core
 * v0.247.0). Found in the online rehearsal of 1 Jan 2027: a busy site's "too many requests" (429) was taken as a lasting
 * refusal, so the player's own hand stayed face down with "Another computer already holds your side's cards" until the
 * game was opened again; a 500 or 503 did the same. Only a real refusal (403, 409) refuses; a busy or failing site, or a
 * lost connection, is asked again after a few seconds, the gaps growing, and never with the player's other identity (a
 * claim made with the wrong one would tie the seat to it). One per game opened.
 */
public final class ClaimRetry {
  /** What to do with one answer. */
  public enum Kind {
    /** The seat's hand is this computer's. */
    OK,
    /** Sign in first (401). */
    SIGN_IN,
    /** The seat is held with another key (403, 409): try the player's other identity; if none holds it, refuse. */
    TAKEN,
    /** The site is busy or failing, or the connection was lost (429, 5xx, 408, no answer): stop, ask again later with
     *  the same identities, say nothing of a refusal. */
    TRY_AGAIN,
    /** Any other answer: treated as TAKEN (another identity may fit), as before. */
    OTHER
  }

  /** The first gap before asking again, the longest gap (ms). */
  public static final long FIRST_GAP_MS = 3_000, MAX_GAP_MS = 30_000;

  /** The kind of a site's answer (status 0: no answer at all, the connection failed). */
  public static Kind of(int status) {
    if (status >= 200 && status < 300) return Kind.OK;
    if (status == 0 || status == 408 || status == 429 || status >= 500) return Kind.TRY_AGAIN;
    if (status == 401) return Kind.SIGN_IN;
    if (status == 403 || status == 409) return Kind.TAKEN;
    return Kind.OTHER;
  }
  /** The kind of a refusal the site sent ({@link DiceService.Refused}); a capacity 409 ("limit") is busy, not taken. */
  public static Kind of(DiceService.Refused r) {
    if (r == null) return Kind.TRY_AGAIN;
    if (r.status == 409 && r.capacity()) return Kind.TRY_AGAIN;
    if (r.banned()) return Kind.TAKEN;
    return of(r.status);
  }
  /** The kind of any failure while claiming: a refusal by its status, anything else (no answer) TRY_AGAIN. */
  public static Kind of(Throwable e) { return e instanceof DiceService.Refused ? of((DiceService.Refused) e) : Kind.TRY_AGAIN; }

  /** The clock (ms); tests replace it. */
  java.util.function.LongSupplier clock = System::currentTimeMillis;
  private int fails;
  private long nextAt;

  /** May the claim be asked now? (False while waiting after a busy answer.) */
  public synchronized boolean due() { return clock.getAsLong() >= nextAt; }
  /** The site was busy or the connection failed: wait {@link #FIRST_GAP_MS}, doubling each time, up to {@link #MAX_GAP_MS}. Returns the wait (ms). */
  public synchronized long tryAgainLater() {
    long gap = Math.min(MAX_GAP_MS, FIRST_GAP_MS << Math.min(fails, 10));
    fails++; nextAt = clock.getAsLong() + gap;
    return gap;
  }
  /** The claim was answered (yes or a real refusal): the next trouble starts from the first gap again. */
  public synchronized void answered() { fails = 0; nextAt = 0; }
  /** How many busy answers in a row. */
  public synchronized int fails() { return fails; }
}
