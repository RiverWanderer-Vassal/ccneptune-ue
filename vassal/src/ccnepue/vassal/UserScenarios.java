// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The player's own scenarios (core standards, "Save scenario and New scenario"; as CCA UE and CCN UE): plain scenario
 * text files in Documents/CCNepUE Scenarios, listed in the scenario browser under "My scenarios". A game started from
 * one carries its text in the game, so the other players need not have the file. Core candidate (cc-ue-core
 * docs/seeding.md, with CCN's): no game types here; the game supplies the folder's name and the scenario text.
 */
final class UserScenarios {
  private UserScenarios() { }
  /** The folder (made when first saved to). The harness may point it elsewhere (ccnepue.userScenarios). */
  static File folder() {
    String o = System.getProperty("ccnepue.userScenarios");
    return o != null ? new File(o) : new File(ccue.vassal.LogFolders.documents(), "CCNepUE Scenarios");
  }
  /** The texts of the scenario files in the folder, oldest first; none if the folder is missing. */
  static List<String> texts() {
    List<String> l = new ArrayList<>();
    File[] fs = folder().listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".txt") && !n.toLowerCase(java.util.Locale.ROOT).endsWith(".notes.txt"));
    if (fs == null) return l;
    Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
    for (File f : fs) try { l.add(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (Exception e) { }
    return l;
  }
  /** Writes a scenario as &lt;code&gt;.txt; returns the file. */
  static File save(String code, String text) throws java.io.IOException {
    File d = folder();
    if (!d.isDirectory() && !d.mkdirs()) throw new java.io.IOException("Cannot make " + d);
    File f = new File(d, code.replaceAll("[^A-Za-z0-9_-]", "_") + ".txt");
    Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    return f;
  }
}
