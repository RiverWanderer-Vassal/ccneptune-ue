package ccue.ai;

import java.util.Random;

/**
 * Keeps a bot from stalling a game: when the same question comes back with nothing applied (the engine refused the
 * bot's answer), the next answer is the game's random one. Decisions are rebuilt on every call, so the question is
 * compared by its text and the history size, never by identity (CCN's first stall, B007, came from that).
 */
public final class Guard<G, A> implements Bot<G, A> {
  private final Rules<G, A> rules; private final Bot<G, A> bot;
  private String last, reason = ""; private int lastHist = -1;
  /** Refused answers replaced by a random one (for the harness's report). */
  public long refused;

  public Guard(Rules<G, A> rules, Bot<G, A> bot) { this.rules = rules; this.bot = bot; }

  public A choose(G g, Random r) {
    String key = rules.decisionKey(g); int h = rules.historySize(g);
    boolean again = key.equals(last) && h == lastHist; last = key; lastHist = h;
    if (again) { refused++; reason = ""; return rules.random(g, r); }
    A a = bot.choose(g, r); reason = bot.reason(); return a;
  }
  public String reason() { return reason; }
}
