// SPDX-License-Identifier: LGPL-2.1-only
package ccue.vassal;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Help › Ask AI (Mark, 18 Dec 2026: "a front end to the NotebookLM that I've created for the game rules. Also,
 * separately, for the module itself"; context-sensitive, variants included): opens the AI notebook (Google's NotebookLM,
 * now Gemini Notebook) for the game being played, and for using the module, in the browser. Google gives no way for a
 * program to put questions to a notebook, so the module cannot hold the chat itself; instead it copies a line saying
 * what is being played (game, format, scenario, turn, phase) to the clipboard, for the player to paste ahead of the
 * question.
 * <p>
 * The links come from one online file, so a notebook can be added for a variant or replaced without a new module:
 * {@link #linksUrl}, the public issues repository's {@code ai/notebooks.json}:
 * <pre>{ "ccn": { "rules": "https://notebook.google.com/notebook/…", "rules.epic": "…", "rules.gb": "…", "module": "…" } }</pre>
 * Keys: {@code module}, {@code rules}, and {@code rules.<format>} for a format or variant (the game's own key, such as
 * {@code epic4}, {@code gb-mcg4} or {@code solo-cdg}; the nearest key given is used: {@code rules.epic4}, then
 * {@code rules.epic}, then {@code rules}). The last good copy is kept in the preferences, and the module's own links
 * are used until the file has been read once. Nothing slow runs on the event thread.
 */
public final class AiNotebooks {
  /** Where the modules read the notebook links. */
  public static String linksUrl = "https://raw.githubusercontent.com/RiverWanderer-Vassal/vassal-module-issues/main/ai/notebooks.json";
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
  private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userNodeForPackage(AiNotebooks.class);

  final String game;
  final Map<String, String> builtIn;
  volatile Map<String, String> online;

  /** @param game the module's id in notebooks.json ("ccn", "cca", …); @param builtIn the links the module ships with. */
  public AiNotebooks(String game, Map<String, String> builtIn) {
    this.game = game; this.builtIn = new LinkedHashMap<>(builtIn);
    String kept = PREFS.get("links." + game, null);
    if (kept != null) online = parse(kept, game);
  }

  /** Reads the online file once, off the event thread; quietly keeps what it had when offline. */
  public AiNotebooks refresh() {
    Thread th = new Thread(() -> {
      try {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(linksUrl)).timeout(Duration.ofSeconds(10)).header("Cache-Control", "no-cache").GET().build();
        HttpResponse<String> r = HTTP.send(rq, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) return;
        Map<String, String> m = parse(r.body(), game);
        if (m.isEmpty()) return;
        online = m; PREFS.put("links." + game, r.body().length() < 8000 ? r.body() : "");
      } catch (Exception e) { /* offline: the kept or built-in links serve */ }
    }, "ai-notebooks");
    th.setDaemon(true); th.start();
    return this;
  }

  /** The keys tried for a format, nearest first: rules.gb-mcg4, rules.gb-mcg, rules.gb, rules. */
  static List<String> chain(String kind, String format) {
    LinkedHashSet<String> r = new LinkedHashSet<>();
    if (format != null && !format.isEmpty()) {
      String noDigits = format.replaceAll("\\d", "");
      for (String f : new String[] { format, noDigits, format.split("-")[0], noDigits.split("-")[0] })
        if (!f.isEmpty()) r.add(kind + "." + f);
    }
    r.add(kind);
    return new ArrayList<>(r);
  }

  /** The link for a kind ("rules" or "module") and format, or null when there is none. */
  public String url(String kind, String format) {
    Map<String, String> o = online;
    for (String k : chain(kind, format)) {
      for (String u : new String[] { o != null ? o.get(k) : null, builtIn.get(k) })
        if (u != null && u.startsWith("https://")) return u;   // only web pages: nothing else is opened
    }
    return null;
  }

  /** Copies the context (when there is one) and opens the notebook; false when there is no notebook for it. */
  public boolean open(String kind, String format, String context) {
    String u = url(kind, format); if (u == null) return false;
    if (context != null && !context.isEmpty())
      try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(context), null); } catch (Exception e) { /* headless or busy */ }
    VASSAL.tools.BrowserSupport.openURL(u);
    return true;
  }

  /**
   * Help's Ask AI submenu: "Ask about the rules" and "Ask about using this module".
   * @param t the game's words: {@code askNb.menu}, {@code askNb.rules}, {@code askNb.module}, {@code askNb.tip}
   * @param format the current game's format key, or null (no game, or a standard game)
   * @param context the line to copy, or null (no game open)
   */
  public VASSAL.tools.menu.MenuProxy menu(Function<String, String> t, Supplier<String> format, Supplier<String> context) {
    VASSAL.tools.menu.MenuProxy m = new VASSAL.tools.menu.MenuProxy(t.apply("askNb.menu"));
    for (String kind : new String[] { "rules", "module" }) {
      javax.swing.AbstractAction a = new javax.swing.AbstractAction(t.apply("askNb." + kind)) {
        @Override public void actionPerformed(java.awt.event.ActionEvent e) {
          if (!open(kind, format.get(), context.get()))
            javax.swing.JOptionPane.showMessageDialog(null, t.apply("askNb.none"), t.apply("askNb.menu"), javax.swing.JOptionPane.INFORMATION_MESSAGE);
        }
      };
      a.putValue(javax.swing.Action.SHORT_DESCRIPTION, t.apply("askNb.tip"));
      m.add(new VASSAL.tools.menu.MenuItemProxy(a));
    }
    return m;
  }

  private static final Pattern PAIR = Pattern.compile("\"([^\"\\\\]+)\"\\s*:\\s*\"([^\"\\\\]*)\"");

  /** One game's links out of notebooks.json's text (a flat object of strings under the game's id). */
  static Map<String, String> parse(String json, String game) {
    Map<String, String> r = new LinkedHashMap<>();
    if (json == null) return r;
    Matcher g = Pattern.compile("\"" + Pattern.quote(game) + "\"\\s*:\\s*\\{([^{}]*)\\}").matcher(json);
    if (!g.find()) return r;
    Matcher p = PAIR.matcher(g.group(1));
    while (p.find()) r.put(p.group(1), p.group(2));
    return r;
  }
}
