// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.engine;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.regex.Pattern;

/** Every translated text renders in its language: no exception, no placeholder left over, plurals pick the right form.
 *  Run with the i18n bundles on the class path (tools/dev_build.sh puts them in build/mod): java -cp build/mod ccnepue.engine.TextBundlesTest */
public final class TextBundlesTest {
  private static final Pattern LEFT = Pattern.compile("\\{\\d");
  private static int bad = 0;

  public static void main(String[] a) throws Exception {
    Object[] args = new Object[10];
    for (long n : new long[] { 0, 1, 2, 3, 5, 22 }) {
      for (int i = 0; i < args.length; i++) args[i] = n;
      for (String lang : Text.LANGUAGES) {
        if (lang.equals("en")) continue;
        Properties p = new Properties();
        try (InputStreamReader r = new InputStreamReader(TextBundlesTest.class.getResourceAsStream("/ccnepue/i18n/ccnepue_" + lang + ".properties"), StandardCharsets.UTF_8)) { p.load(r); }
        if (p.size() < 1000) fail(lang + ": only " + p.size() + " texts");
        Text t = Text.of(lang);
        if (!t.lang.equals(lang)) fail(lang + ": Text.of gave " + t.lang);
        for (String k : p.stringPropertyNames()) {
          try {
            String s = t.t(k, args);
            if (s.isEmpty() && !p.getProperty(k).isEmpty()) fail(lang + " " + k + ": empty");
            if (LEFT.matcher(s).find()) fail(lang + " " + k + " (n=" + n + "): placeholder left in \"" + s + "\"");
          } catch (RuntimeException e) { fail(lang + " " + k + ": " + e); }
        }
      }
    }
    check("de", 1, "1 Einheit"); check("de", 3, "3 Einheiten");
    check("pl", 1, "1 jednostka"); check("pl", 3, "3 jednostki"); check("pl", 5, "5 jednostek"); check("pl", 22, "22 jednostki");
    check("fr", 0, "0 unité"); check("ja", 3, "3ユニット");
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    if (bad > 0) System.exit(1);
  }
  /** ui.browser.cards: "{0|...Command card...}, {1|one:# unit|other:# units}" in each language. */
  private static void check(String lang, long n, String want) {
    String s = Text.of(lang).t("ui.browser.cards", 1L, n);
    if (!s.contains(want)) fail(lang + " plural for " + n + ": \"" + s + "\" lacks \"" + want + "\"");
  }
  private static void fail(String m) { bad++; if (bad <= 40) System.out.println("FAIL " + m); }
}
