package ccue.engine;

import java.nio.charset.StandardCharsets;

/**
 * The random numbers of one action, drawn from its seed (docs/fair-play.md): SHA-256 of "seed#counter" in counter mode,
 * 4 bytes at a time, without bias (rejection sampling). Every UE engine draws its dice and cards this way, so a seed
 * gives the same numbers in every client, every replay and every game: never change it.
 */
public final class Draws {
  private final String seed;
  private int counter, pos; private byte[] block;
  public Draws(String seed) { this.seed = seed; }
  /** The next random number in 0..n-1. */
  public int next(int n) {
    if (n <= 0) throw new IllegalArgumentException("n must be positive");
    long limit = (0x100000000L / n) * n;
    while (true) {
      if (block == null || pos >= 32) { block = Fair.sha((seed + "#" + counter++).getBytes(StandardCharsets.UTF_8)); pos = 0; }
      long x = ((block[pos] & 0xffL) << 24) | ((block[pos + 1] & 0xffL) << 16) | ((block[pos + 2] & 0xffL) << 8) | (block[pos + 3] & 0xffL);
      pos += 4;
      if (x < limit) return (int) (x % n);
    }
  }
}
