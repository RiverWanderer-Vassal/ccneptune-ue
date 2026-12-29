package ccue.ui;

import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * The computer's graphics card(s) and driver, and how the screen is drawn, for the computer details of a report (Mark,
 * 25 Dec 2026: "Can we also report the type of graphics card"; blank white hover boxes on Windows with Vassal 3.8.4's
 * Java 27, vassal-module-issues #179, #193). Read once, on a background thread when the module starts, by the system's
 * own tool (Windows: PowerShell's Win32_VideoController, started without a window; Mac: system_profiler; Linux: lspci),
 * given 10 seconds at most; a report never waits for it and says "not read" when it could not be read.
 * Core since v0.141.0 (from CCN UE; standard "Graphics card details in reports").
 */
public final class GraphicsCards {
  private GraphicsCards() {}
  private static volatile String cards;   // null: not read yet
  private static Thread reader;

  /** Starts reading the cards (once). */
  public static synchronized void start() {
    if (reader != null) return;
    reader = new Thread(() -> { String r; try { r = read(); } catch (Throwable t) { r = null; } cards = r == null || r.isEmpty() ? "not read" : r; }, "graphics-cards");
    reader.setDaemon(true); reader.setPriority(Thread.MIN_PRIORITY); reader.start();
  }

  /** One line for a report: "Graphics: <card> (driver <version>); drawn by Direct3D". */
  public static String line() {
    start();
    String c = cards;
    return "Graphics: " + (c == null ? "not read yet" : c) + "; drawn by " + pipeline();
  }

  /** How the screen is drawn: Direct3D (Vassal's default on Windows), GDI (Direct3D off), OpenGL, Metal, XRender or X11. */
  public static String pipeline() {
    try {
      if (GraphicsEnvironment.isHeadless()) return "nothing (headless)";
      String n = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getClass().getSimpleName();
      switch (n) {
        case "D3DGraphicsConfig": return "Direct3D";
        case "Win32GraphicsConfig": return "GDI (no Direct3D)";
        case "WGLGraphicsConfig": case "CGLGraphicsConfig": case "GLXGraphicsConfig": return "OpenGL";
        case "MTLGraphicsConfig": return "Metal";
        case "XRGraphicsConfig": return "XRender";
        case "X11GraphicsConfig": return "X11";
        default: return n;
      }
    } catch (RuntimeException | Error e) { return "unknown"; }
  }

  static String read() throws Exception {
    String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
    List<String> out;
    if (os.startsWith("windows")) {
      out = run(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command",
          "Get-CimInstance Win32_VideoController | ForEach-Object { $_.Name + ' (driver ' + $_.DriverVersion + ')' }"));
    } else if (os.contains("mac")) {
      List<String> all = run(List.of("/usr/sbin/system_profiler", "SPDisplaysDataType")); out = new ArrayList<>();
      for (String l : all) { String t = l.trim(); if (t.startsWith("Chipset Model:")) out.add(t.substring(14).trim()); }
    } else {
      List<String> all = run(List.of("lspci")); out = new ArrayList<>();
      for (String l : all) if (l.contains("VGA compatible controller") || l.contains("3D controller") || l.contains("Display controller")) out.add(l.substring(l.indexOf(": ") + 2).trim());
    }
    out.removeIf(String::isEmpty);
    if (out.isEmpty()) return null;
    return String.join(" + ", out) + (out.size() > 1 ? " (which one draws the module is not known)" : "");
  }

  /** The command's output lines, or none if it fails or takes more than 10 seconds. */
  static List<String> run(List<String> cmd) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(false).redirectError(ProcessBuilder.Redirect.DISCARD).redirectInput(ProcessBuilder.Redirect.PIPE);
    Process p = pb.start();
    p.getOutputStream().close();
    List<String> lines = new ArrayList<>();
    Thread t = new Thread(() -> {
      try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.defaultCharset()))) {
        for (String l; (l = r.readLine()) != null && lines.size() < 20; ) synchronized (lines) { lines.add(l.trim()); }
      } catch (Exception ignored) { }
    }, "graphics-cards-out");
    t.setDaemon(true); t.start();
    if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroyForcibly(); return new ArrayList<>(); }
    t.join(2000);
    synchronized (lines) { return new ArrayList<>(lines); }
  }
}
