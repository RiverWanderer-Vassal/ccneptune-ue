package ccue.table;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;

/**
 * The game's .seats file beside its save (spec "Log"): one line per table event, with the time (UTC), appended. It
 * holds names and seat names only: never a tag's secret, never a VASSAL password.
 */
public final class SeatsFile {
  private SeatsFile() {}
  /** The .seats file for a save or log: "Game.vsav" gives "Game.seats". */
  public static Path beside(Path save) {
    String n = save.getFileName().toString(); int dot = n.lastIndexOf('.');
    return save.resolveSibling((dot > 0 ? n.substring(0, dot) : n) + ".seats");
  }
  public static void append(Path file, TableEvent e) throws IOException {
    String line = Instant.now().toString() + " " + e.line() + System.lineSeparator();
    Files.write(file, line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
  }
}
