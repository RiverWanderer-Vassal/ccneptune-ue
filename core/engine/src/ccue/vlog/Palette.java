package ccue.vlog;

import java.util.List;
import java.util.regex.*;

/** A module's palette pieces (PieceSlot entries of its buildFile.xml): type and state, e.g. a combat marker to add. */
public final class Palette {
  private Palette() {}
  public static String[] slot(String buildFile, String entryName) {
    Matcher m = Pattern.compile("<VASSAL\\.build\\.widget\\.PieceSlot entryName=\"" + Pattern.quote(entryName) + "\"[^>]*>([^<]*)</VASSAL\\.build\\.widget\\.PieceSlot>").matcher(buildFile);
    if (!m.find()) return null;
    String body = m.group(1).replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    List<String> f = Seq.split(body, '/');
    return f.size() < 4 ? null : new String[] { f.get(2), f.get(3) };
  }
}
