package ccue.legacy;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import VASSAL.tools.SequenceEncoder;

/**
 * Any VASSAL module's saved game or log read without its module (CCN 5.2 converter, Mark 23 Nov 2026: "convert a saved
 * game from 4.2.11 or 5.1.0beta17"). The file's own commands are read as text: every piece with its traits' types and
 * states, where it lies (map, x, y; a stack's or a deck's place wins over the piece's own, which VASSAL leaves stale),
 * the decks and the module's global properties. A log's steps can be played on one at a time, so a position part way
 * through a game can be read as well as its end. Nothing here knows the game: each game reads the pieces as its own (CCN: CcnLegacy).
 * (Possibly core: a "legacy state" reader for every UE game's older modules; cc-ue-core docs/seeding.md.)
 */
public final class VassalSave {
  public String moduleName = "", moduleVersion = "", vassalVersion = "";
  public boolean log;
  public final Map<String, String> globals = new LinkedHashMap<>();
  public final Map<String, Piece> pieces = new LinkedHashMap<>();
  public final Map<String, Deck> decks = new LinkedHashMap<>();
  /** The log's steps not yet played (each a command as the log holds it). */
  private final List<String> steps = new ArrayList<>();
  private int played;
  /** Stack and deck places read before the pieces they hold (a save lists its stacks first). */
  private final Map<String, String[]> heldAt = new HashMap<>();

  /** A piece: its type and state as the module wrote them, and where it lies. */
  public static final class Piece {
    public final String id; public String type, state, map = "", deck; public int x, y;
    private List<String> types, states; private Map<String, String> props;
    Piece(String id, String type, String state) { this.id = id; this.type = type; setState(state); }
    void setState(String s) {
      state = s; states = null; props = null;
      List<String> st = chain(s); String[] b = st.get(st.size() - 1).split(";", -1);
      if (b.length >= 3) { map = b[0]; try { x = Integer.parseInt(b[1]); y = Integer.parseInt(b[2]); } catch (NumberFormatException e) { } }
    }
    List<String> types() { if (types == null) types = chain(type); return types; }
    List<String> states() { if (states == null) states = chain(state); return states; }
    /** The BasicPiece's name (VASSAL's BasicName). */
    public String basicName() {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(types().get(types().size() - 1), ';');
      d.nextToken(""); d.nextToken(""); d.nextToken(""); d.nextToken(""); return d.nextToken("");
    }
    /**
     * The piece's properties as its traits hold them: Markers (key:value), Dynamic Properties, a Text Label's text
     * (LBL), each Layer's level by its name list ("L[names]"), and the BasicPiece's own properties.
     */
    public Map<String, String> props() {
      if (props != null) return props;
      props = new LinkedHashMap<>();
      List<String> ty = types(), st = states();
      for (int i = 0; i < ty.size() - 1; i++) {
        String t = ty.get(i), s = i < st.size() ? st.get(i) : "";
        if (t.startsWith("mark;")) {
          SequenceEncoder.Decoder k = new SequenceEncoder.Decoder(t.substring(5), ','), v = new SequenceEncoder.Decoder(s, ',');
          while (k.hasMoreTokens()) props.putIfAbsent(k.nextToken(), v.nextToken(""));
        } else if (t.startsWith("PROP;")) {
          SequenceEncoder.Decoder k = new SequenceEncoder.Decoder(t, ';'); k.nextToken(); props.putIfAbsent(k.nextToken(""), s);
        } else if (t.startsWith("label;")) {
          props.putIfAbsent("LBL", s);
        } else if (t.startsWith("emb2;")) {
          SequenceEncoder.Decoder k = new SequenceEncoder.Decoder(t, ';'); String names = null;
          while (k.hasMoreTokens()) { String f = k.nextToken(""); if (f.contains(",") && names == null && f.contains("(")) names = f; }
          String lv = s.split(";", 2)[0];
          if (names != null) props.putIfAbsent("L[" + names + "]", lv);
        }
      }
      String[] b = st.get(st.size() - 1).split(";", -1);   // map;x;y;gpid;n;k;v... (VASSAL 3.6+)
      if (b.length > 5) try { int n = Integer.parseInt(b[4]); for (int i = 0; i < n && 6 + 2 * i < b.length; i++) props.putIfAbsent(b[5 + 2 * i], b[6 + 2 * i]); } catch (NumberFormatException e) { }
      return props;
    }
    public String prop(String k) { String v = props().get(k); return v == null ? "" : v; }
    /** A Layer's current level name, found by a word in its names (e.g. "Strength="): null without one. */
    public String layer(String word) {
      for (Map.Entry<String, String> e : props().entrySet()) {
        if (!e.getKey().startsWith("L[") || !e.getKey().contains(word)) continue;
        String[] names = e.getKey().substring(2, e.getKey().length() - 1).split(",");
        try { int lv = Integer.parseInt(e.getValue().trim()); return lv >= 1 && lv <= names.length ? names[lv - 1] : null; } catch (NumberFormatException x) { return null; }
      }
      return null;
    }
    @Override public String toString() { return basicName() + " @" + map + " " + x + "," + y; }
  }

  /** A deck: its name, place and cards. */
  public static final class Deck {
    public final String id, name; public String map = ""; public int x, y; public final List<String> cards = new ArrayList<>();
    Deck(String id, String name) { this.id = id; this.name = name; }
  }

  public static VassalSave read(File f) throws IOException {
    try (ZipFile z = new ZipFile(f)) {
      VassalSave v = new VassalSave();
      ZipEntry md = z.getEntry("moduledata");
      if (md != null) {
        String x = new String(readAll(z.getInputStream(md)), StandardCharsets.UTF_8);
        v.moduleName = xml(x, "name"); v.moduleVersion = xml(x, "version"); v.vassalVersion = xml(x, "VassalVersion");
      }
      ZipEntry sg = z.getEntry("savedGame");
      if (sg == null) throw new IOException("not a Vassal saved game or log");
      byte[] b = readAll(z.getInputStream(sg));
      if (b.length > 6 && (b[0] & 0xff) == 0xfd && b[1] == '7' && b[2] == 'z' && b[3] == 'X' && b[4] == 'Z')   // Vassal 3.7+ writes it xz-compressed
        b = readAll(new org.tukaani.xz.XZInputStream(new java.io.ByteArrayInputStream(b)));
      v.load(deobfuscate(b));
      return v;
    }
  }
  static byte[] readAll(InputStream in) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
    while ((n = in.read(b)) > 0) o.write(b, 0, n);
    in.close(); return o.toByteArray();
  }
  static String xml(String x, String tag) {
    Matcher m = Pattern.compile("<" + tag + ">([^<]*)</" + tag + ">").matcher(x);
    return m.find() ? m.group(1).replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").trim() : "";
  }
  /** VASSAL's obfuscated save ("!VCSK", a key byte, then each byte xor the key, in hex). */
  static String deobfuscate(byte[] b) {
    String s = new String(b, StandardCharsets.UTF_8);
    if (!s.startsWith("!VCSK")) return s;
    int k = Integer.parseInt(s.substring(5, 7), 16); byte[] o = new byte[(s.length() - 7) / 2];
    for (int i = 0; i < o.length; i++) o[i] = (byte) (Integer.parseInt(s.substring(7 + 2 * i, 9 + 2 * i), 16) ^ k);
    return new String(o, StandardCharsets.UTF_8);
  }
  static List<String> chain(String s) {
    List<String> l = new ArrayList<>();
    while (true) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s, '\t'); l.add(d.nextToken(""));
      if (!d.hasMoreTokens()) break;
      s = d.nextToken("");
    }
    return l;
  }

  private void load(String text) {
    List<String> top = new ArrayList<>(); split(text, top);
    boolean inSave = true;
    for (String c : top) {
      if (c.startsWith("LOG\t")) { log = true; steps.add(c.substring(4)); continue; }
      apply(c, inSave);
    }
    settle();
  }
  /** A command into its single commands (VASSAL nests them, each level escaped). */
  static void split(String s, List<String> out) {
    if (s.indexOf('\u001b') >= 0) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s, '\u001b');
      while (d.hasMoreTokens()) { String t = d.nextToken(""); if (t.startsWith("LOG\t") || t.indexOf('\u001b') < 0) out.add(t); else split(t, out); }
    } else out.add(s);
  }
  /** Stack and deck places over the pieces' own (a save lists its stacks before their pieces). */
  private void settle() {
    for (Map.Entry<String, String[]> e : heldAt.entrySet()) {
      Piece p = pieces.get(e.getKey()); if (p == null) continue;
      String[] at = e.getValue(); p.map = at[0]; p.x = Integer.parseInt(at[1]); p.y = Integer.parseInt(at[2]); p.deck = at.length > 3 ? at[3] : null;
    }
  }
  private void place(String id, String map, int x, int y, String deck) {
    heldAt.put(id, deck == null ? new String[] { map, "" + x, "" + y } : new String[] { map, "" + x, "" + y, deck });
    Piece p = pieces.get(id); if (p != null) { p.map = map; p.x = x; p.y = y; p.deck = deck; }
  }

  /** The log's steps (0 for a saved game). */
  public int stepCount() { return steps.size(); }
  /** Step i's command as Vassal encoded it (the text a game server forwards to the other players). */
  public String stepText(int i) { return steps.get(i); }
  public int played() { return played; }
  /** Plays the log on to step n (counted from the start; never back). */
  public void playTo(int n) {
    while (played < Math.min(n, steps.size())) {
      List<String> cs = new ArrayList<>(); split(steps.get(played++), cs);
      for (String c : cs) apply(c, false);
    }
  }
  public void playToEnd() { playTo(steps.size()); }
  /** The chat lines of step i (from 0), as the log holds them (without the leading "CHAT"). */
  public List<String> chats(int i) {
    List<String> out = new ArrayList<>(); if (i < 0 || i >= steps.size()) return out;
    List<String> cs = new ArrayList<>(); split(steps.get(i), cs);
    for (String c : cs) chatsOf(c, out);
    return out;
  }
  private static void chatsOf(String c, List<String> out) {
    if (c.startsWith("LOG\t")) { List<String> cs = new ArrayList<>(); split(c.substring(4), cs); for (String x : cs) chatsOf(x, out); return; }
    if (c.startsWith("CHAT")) out.add(c.substring(4));
  }

  private void apply(String c, boolean inSave) {
    if (c.startsWith("LOG\t")) { List<String> cs = new ArrayList<>(); split(c.substring(4), cs); for (String x : cs) apply(x, inSave); return; }
    if (c.startsWith("+/")) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(c, '/'); d.nextToken();
      String id = d.nextToken(""), type = d.nextToken(""), state = d.nextToken("");
      if (type.startsWith("stack")) { stack(state); return; }
      if (type.startsWith("deck;")) {
        SequenceEncoder.Decoder t = new SequenceEncoder.Decoder(type, ';'); String nm = ""; for (int k = 0; k < 14; k++) nm = t.nextToken("");
        Deck k = new Deck(id, nm); decks.put(id, k); deckState(k, state); return;
      }
      Piece p = new Piece(id, type, state); pieces.put(id, p);
      String[] at = heldAt.get(id);
      if (at != null) { p.map = at[0]; p.x = Integer.parseInt(at[1]); p.y = Integer.parseInt(at[2]); p.deck = at.length > 3 ? at[3] : null; }
    } else if (c.startsWith("D/")) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(c, '/'); d.nextToken();
      String id = d.nextToken(""), state = d.nextToken("");
      Deck k = decks.get(id); if (k != null) { deckState(k, state); return; }
      Piece p = pieces.get(id);
      if (p != null) { String m = p.map, dk = p.deck; int x = p.x, y = p.y; p.setState(state); p.map = m; p.x = x; p.y = y; p.deck = dk; }   // moves come in M commands
    } else if (c.startsWith("M/")) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(c, '/'); d.nextToken();
      String id = d.nextToken(""), map = d.nextToken(""); int x = num(d.nextToken("0")), y = num(d.nextToken("0"));
      Piece p = pieces.get(id); if (p == null) return;
      Deck at = null; for (Deck k : decks.values()) if (k.map.equals(map) && k.x == x && k.y == y) at = k;
      for (Deck k : decks.values()) k.cards.remove(id);
      if (at != null) at.cards.add(id);
      p.map = map; p.x = x; p.y = y; p.deck = at == null ? null : at.name;
    } else if (c.startsWith("-/")) {
      String id = c.substring(2).split("/", 2)[0]; pieces.remove(id); for (Deck k : decks.values()) k.cards.remove(id);
    } else if (c.startsWith("GlobalProperty\t")) {
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(c, '\t'); d.nextToken(); String rest = d.nextToken("");
      SequenceEncoder.Decoder r = new SequenceEncoder.Decoder(rest, ';'); r.nextToken(""); String k = r.nextToken(""), v = r.nextToken(""), where = r.nextToken("");
      if ("Module".equals(where) && !d.hasMoreTokens()) globals.put(k, v);
    } else if (c.startsWith("MutableProperty\t")) {
      String[] f = c.split("\t", -1);
      if (f.length >= 5 && "Module".equals(f[4])) globals.put(f[1], f[3]);
    }
  }
  static int num(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; } }
  /** A stack: map;x;y;id;id...;@@n */
  private void stack(String state) {
    String[] f = state.split(";", -1); if (f.length < 3) return;
    for (int i = 3; i < f.length; i++) if (!f[i].isEmpty() && !f[i].startsWith("@@")) place(f[i], f[0], num(f[1]), num(f[2]), null);
  }
  /** A deck: map;x;y;faceDown;id,id,... */
  private void deckState(Deck k, String state) {
    SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(state, ';');
    k.map = d.nextToken(""); k.x = num(d.nextToken("0")); k.y = num(d.nextToken("0")); d.nextToken("");
    String ids = d.nextToken("");
    k.cards.clear();
    for (String id : ids.split(",")) if (!id.trim().isEmpty()) { k.cards.add(id.trim()); place(id.trim(), k.map, k.x, k.y, k.name); }
  }
  public List<Piece> on(String map) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces.values()) if (map.equals(p.map)) l.add(p); return Collections.unmodifiableList(l); }
}
