package ccue.legacy;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The hidden legacy player's own Java process: run with the same Java and Vassal as this one, the UE module's classes and
 * a temporary Vassal home (so the player's own Vassal settings and module library are never touched). It is fully
 * non-intrusive (Mark, 2 Dec 2026: "the solution has to be non-intrusive!"): no window ({@link V4Driver#hush}), no sound
 * (Vassal's two sound classes replaced on its class path by silent ones, shipped in the module as .bin entries so the
 * player's own Vassal never loads them; sources in core's vassal/hush), no Dock icon (apple.awt.UIElement), javaw on
 * Windows.
 *
 * <p>From CCN UE's V4Launch.child (0.1.296-0.1.298, 2 Dec 2026), moved to core 21 Dec 2026 for CCA's v4.3 bridge.
 */
public final class V4Child {
  private V4Child() { }

  /** The memory the child's Java is given: 2 GB where the computer has 8 GB or more, else a quarter of it, never under
   *  1 GB (1 GB ran out on a 2016 MacBook with a Retina screen, where Vassal's images take four times the room). */
  public static String heap() {
    long mb = 8192;
    try { mb = ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalPhysicalMemorySize() >> 20; }
    catch (Throwable ignored) { }
    return "-Xmx" + Math.max(1024, Math.min(2048, mb / 4)) + "m";
  }

  /**
   * The command line of a hidden child: home its temporary Vassal home, ue the UE module's file (its classes), hushEntries
   * the module's folder holding AudioSystemClip.bin and Mp3AudioClip.bin (CCN: "ccnue/vassal/hush/"), main the class to
   * run, props extra -D settings, args its arguments. The child sees -Dv4play.hidden=true.
   */
  public static List<String> command(Path home, String ue, String hushEntries, String main, List<String> props, String... args) throws Exception {
    File vengine = new File(VASSAL.build.GameModule.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path bin = Paths.get(System.getProperty("java.home"), "bin");
    String java = (File.separatorChar == '\\' ? (Files.isRegularFile(bin.resolve("javaw.exe")) ? bin.resolve("javaw.exe") : bin.resolve("java.exe")) : bin.resolve("java")).toString();
    Path hush = home.resolve("hush"), tools = hush.resolve("VASSAL").resolve("tools"); Files.createDirectories(tools);
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(ue)) {
      for (String c : new String[] { "AudioSystemClip", "Mp3AudioClip" }) {
        java.util.zip.ZipEntry e = z.getEntry(hushEntries + c + ".bin");
        if (e == null) throw new IOException("this module has no silent " + c);
        try (InputStream in = z.getInputStream(e)) { Files.copy(in, tools.resolve(c + ".class"), StandardCopyOption.REPLACE_EXISTING); }
      }
    }
    String cp = hush + File.pathSeparator + vengine.getParent() + File.separator + "*" + File.pathSeparator + ue;
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-Xss64m", heap(), "-Duser.home=" + home, "-Dapple.awt.UIElement=true",
      "-Dv4play.hidden=true", "-Djava.io.tmpdir=" + home));
    cmd.addAll(props);
    cmd.addAll(Arrays.asList("-cp", cp, main)); cmd.addAll(Arrays.asList(args));
    return cmd;
  }

  /** A child's temporary home, removed with everything in it. */
  public static void deleteTree(File f) {
    File[] in = f.listFiles(); if (in != null) for (File x : in) deleteTree(x);
    f.delete();
  }
}
