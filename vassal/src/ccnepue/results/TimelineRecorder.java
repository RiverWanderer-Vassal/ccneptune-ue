// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.results;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * Copied from cc-ue-core ccue.results.TimelineRecorder (shared file; replace with the core class when this game builds against core).
 * Writes a game's timeline and seats beside its auto-log (docs/results-format.md): "Game NNN.times" and
 * "Game NNN.seats" next to "Game NNN.vlog". The module calls it from its VASSAL layer; the engine is never touched,
 * so the history still replays identically. Failures to write are ignored: timing is a convenience, never a reason
 * to stop a game.
 */
public final class TimelineRecorder {
  private final Path times, seats;
  private int lastIndex = -1;

  /** @param vlog the auto-log file this game is written to (e.g. Documents/CCNUE Logs/Rolica/Game 003.vlog) */
  public TimelineRecorder(Path vlog) {
    String base = vlog.getFileName().toString().replaceFirst("\\.vlog$", "");
    this.times = vlog.resolveSibling(base + ".times");
    this.seats = vlog.resolveSibling(base + ".seats");
  }

  /** Action number index (0 = START) was applied here now; local = made on this computer (else received). */
  public void action(int index, boolean local) {
    if (index <= lastIndex) return;   // undo/redo or a repeat: keep the first time seen
    lastIndex = index;
    append(times, index + "\t" + System.currentTimeMillis() + "\t" + (local ? "L" : "R"));
  }

  /** A save or log was loaded and play continues from here (a new session). */
  public void resume(int historySize) {
    lastIndex = historySize - 1;
    append(times, "RESUME");
  }

  /** From action number fromIndex on, this computer's player holds these seats on this side ("*" = the whole side). */
  public void seats(int fromIndex, String side, String seatLetters) {
    append(seats, fromIndex + "\t" + side + "\t" + seatLetters);
  }

  private static void append(Path f, String line) {
    try {
      Files.write(f, (line + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (IOException ignored) { }
  }
}
