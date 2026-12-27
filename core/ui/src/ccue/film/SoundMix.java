package ccue.film;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A film's sound track: every sound heard, at its time, mixed into one mono WAV (16 bit) that ffmpeg puts under the
 *  pictures. Mixed a second at a time, so a long film never holds its whole track in memory. */
public final class SoundMix {
  public final int rate; private final float master;
  private final List<Object[]> at = new ArrayList<>();   // {start sample (Long), samples (float[]), gain (Float)}
  /** @param rate samples a second; @param master the film's level overall (CCA, CCN: 0.5). */
  public SoundMix(int rate, float master) { this.rate = rate; this.master = master; }
  /** A sound starting {@code seconds} into the film at {@code gainDb}. */
  public void add(double seconds, float[] samples, float gainDb) {
    if (samples == null || samples.length == 0) return;
    at.add(new Object[] { Math.max(0L, Math.round(seconds * rate)), samples, (float) Math.pow(10, gainDb / 20.0) });
  }
  public boolean isEmpty() { return at.isEmpty(); }
  /** Writes the track, {@code seconds} long. */
  public void write(double seconds, File wav) throws IOException {
    at.sort(Comparator.comparingLong(x -> (Long) x[0]));
    long n = (long) Math.ceil(seconds * rate);
    try (OutputStream o = new BufferedOutputStream(new FileOutputStream(wav), 1 << 20)) {
      long bytes = n * 2;
      o.write("RIFF".getBytes(StandardCharsets.US_ASCII)); le(o, 36 + bytes, 4); o.write("WAVEfmt ".getBytes(StandardCharsets.US_ASCII));
      le(o, 16, 4); le(o, 1, 2); le(o, 1, 2); le(o, rate, 4); le(o, rate * 2L, 4); le(o, 2, 2); le(o, 16, 2);
      o.write("data".getBytes(StandardCharsets.US_ASCII)); le(o, bytes, 4);
      int block = rate; float[] mix = new float[block]; byte[] b = new byte[block * 2];
      List<Object[]> live = new ArrayList<>(); int next = 0;
      for (long b0 = 0; b0 < n; b0 += block) {
        int len = (int) Math.min(block, n - b0); Arrays.fill(mix, 0, len, 0f);
        while (next < at.size() && (Long) at.get(next)[0] < b0 + len) live.add(at.get(next++));
        for (Iterator<Object[]> it = live.iterator(); it.hasNext(); ) {
          Object[] e = it.next(); long s = (Long) e[0]; float[] c = (float[]) e[1]; float k = (Float) e[2] * master;
          int s0 = (int) Math.max(0, s - b0), from = (int) (b0 + s0 - s);
          for (int i = s0, j = from; i < len && j < c.length; i++, j++) mix[i] += c[j] * k;
          if (s + c.length <= b0 + len) it.remove();
        }
        for (int i = 0; i < len; i++) { int v = Math.round(Math.max(-1f, Math.min(1f, mix[i])) * 32767); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        o.write(b, 0, len * 2);
      }
    }
  }
  /** A sound cut to {@code ms}, faded in over 0.4 s and out over its last 1.5 s (whole if it is shorter: its own end). */
  public static float[] cut(float[] c, long ms, int rate) {
    int n = (int) Math.min(c.length, ms * rate / 1000), in = rate * 2 / 5, outN = Math.min(n / 2, rate * 3 / 2);
    float[] o = Arrays.copyOf(c, n);
    for (int i = 0; i < Math.min(in, n); i++) o[i] *= i / (float) in;
    if (n < c.length) for (int i = 0; i < outN; i++) o[n - 1 - i] *= i / (float) outN;
    return o;
  }
  /** A recording (WAV, or anything Java Sound reads) as mono samples at {@code rate}; null if unreadable. */
  public static float[] decode(byte[] data, int rate) {
    if (data == null) return null;
    try (javax.sound.sampled.AudioInputStream in0 = javax.sound.sampled.AudioSystem.getAudioInputStream(new ByteArrayInputStream(data))) {
      javax.sound.sampled.AudioFormat f0 = in0.getFormat();
      javax.sound.sampled.AudioFormat f = new javax.sound.sampled.AudioFormat(javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED, f0.getSampleRate(), 16, f0.getChannels(), 2 * f0.getChannels(), f0.getSampleRate(), false);
      byte[] b; try (javax.sound.sampled.AudioInputStream in = javax.sound.sampled.AudioSystem.getAudioInputStream(f, in0)) { b = in.readAllBytes(); }
      int ch = f.getChannels(), frames = b.length / (2 * ch);
      float[] mono = new float[frames];
      for (int i = 0; i < frames; i++) { float s = 0; for (int c = 0; c < ch; c++) { int j = 2 * (i * ch + c); s += (short) ((b[j] & 0xff) | (b[j + 1] << 8)) / 32768f; } mono[i] = s / ch; }
      double r = f.getSampleRate() / rate; if (Math.abs(r - 1) < 1e-6) return mono;
      float[] o = new float[(int) (frames / r)];
      for (int i = 0; i < o.length; i++) { double x = i * r; int i0 = (int) x; double t = x - i0; float a = mono[Math.min(i0, frames - 1)], c2 = mono[Math.min(i0 + 1, frames - 1)]; o[i] = (float) (a + (c2 - a) * t); }
      return o;
    } catch (Exception e) { return null; }
  }
  static void le(OutputStream o, long v, int n) throws IOException { for (int k = 0; k < n; k++) o.write((int) (v >> (8 * k)) & 0xff); }
}
