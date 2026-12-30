// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.tournament;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Proof that a tournament player is who they say they are (Mark, 29 Dec 2026: "propose a cc .net validation ...
 * asking them to update it with a code"; "A with C"). No game rules and no Vassal here (built in
 * Medieval first, in core from 30 Dec 2026).
 * <ul>
 * <li>{@link #codeOf}: the player's code for one tournament ("UE-7KQ2MD"), made from a secret of their Discord
 * sign-in, so it is the same on every computer and nobody else can make it.</li>
 * <li>{@link #postedBy}: whether a forum page (Kunena, as on commandsandcolors.net) holds a post BY the named user
 * that contains the code. The code alone is not enough: anyone could copy it into a post of their own, so the post's
 * author must be the claimed name. A post starts at its number anchor ({@code href="#1316"}); its author is the first
 * profile link after it ({@code /forum/user/667-gonzo.html}), which the forum writes in the post's header, before the
 * message, so a link the writer puts in the message can't stand in for it.</li>
 * <li>{@link #registrations}: the names registered for a tournament on Discord (Berthier's public list), with each
 * one's code and whether a Tournament Director has confirmed it.</li>
 * </ul>
 */
public final class SignupProof {
  private SignupProof() {}
  /** The prefix of every code, so players and directors can tell it from other words in a post. */
  public static final String PREFIX = "UE-";
  /** Crockford's Base32: no I, L, O or U, so a code read aloud or copied by hand can't be mistaken. */
  static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
  /** The purpose the secret is made for, with the tournament's id after it. Never change it: codes would change. */
  public static final String PURPOSE = "cctourn1:";

  /** "UE-" and six characters (30 bits) of the secret. */
  public static String codeOf(byte[] secret) {
    if (secret == null || secret.length < 4) return null;
    long v = ((secret[0] & 0xffL) << 24) | ((secret[1] & 0xffL) << 16) | ((secret[2] & 0xffL) << 8) | (secret[3] & 0xffL);
    v >>>= 2;
    char[] c = new char[6];
    for (int i = 5; i >= 0; i--) { c[i] = ALPHABET.charAt((int) (v & 31)); v >>>= 5; }
    return PREFIX + new String(c);
  }

  /** A name as forums and Berthier compare it: NFKC, lower case, letters and digits only ("Mark-McG" and the link's "mark-mcg" match). */
  public static String key(String name) {
    if (name == null) return "";
    StringBuilder b = new StringBuilder();
    String n = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    n.codePoints().filter(Character::isLetterOrDigit).forEach(b::appendCodePoint);
    return b.toString();
  }

  static final Pattern ANCHOR = Pattern.compile("href\\s*=\\s*\"[^\"]*#(\\d+)\"", Pattern.CASE_INSENSITIVE);
  static final Pattern PROFILE = Pattern.compile("href\\s*=\\s*\"[^\"]*/forum/user/\\d+-([^\"/?#]+?)\\.html\"", Pattern.CASE_INSENSITIVE);

  /** Whether the page has a post by {@code name} whose text holds {@code code} (case and spacing aside). */
  public static boolean postedBy(String html, String name, String code) {
    if (key(name).isEmpty()) return false;
    for (String a : authorsWithCode(html, code)) if (key(a).equals(key(name))) return true;
    return false;
  }

  /**
   * The authors of the page's posts whose text holds {@code code}, in page order, each once: how a player's
   * commandsandcolors.net name is found again on another computer (their code is the same everywhere, and only a
   * post they wrote can hold it as theirs). The name is the author link's words, else its address's name part.
   */
  public static List<String> authorsWithCode(String html, String code) {
    List<String> out = new ArrayList<>();
    if (html == null || code == null) return out;
    String want = code.toUpperCase(Locale.ROOT).replace(PREFIX, "");
    if (want.length() < 6) return out;
    Pattern codeRx = Pattern.compile("(?<![0-9A-Z])(?:UE\\s*-?\\s*)?" + Pattern.quote(want) + "(?![0-9A-Z])");
    // the posts: from each new post number to the next
    List<Integer> starts = new ArrayList<>();
    Matcher a = ANCHOR.matcher(html);
    String last = null;
    while (a.find()) { if (!a.group(1).equals(last)) starts.add(a.start()); last = a.group(1); }
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < starts.size(); i++) {
      int from = starts.get(i), to = i + 1 < starts.size() ? starts.get(i + 1) : html.length();
      String post = html.substring(from, to);
      Matcher p = PROFILE.matcher(post);
      if (!p.find()) continue;
      String text = post.substring(p.end()).replaceAll("(?s)<blockquote.*?</blockquote>", " ").replaceAll("<[^>]*>", " ").toUpperCase(Locale.ROOT);
      if (!codeRx.matcher(text).find()) continue;
      String slug = p.group(1), name = slug;
      Matcher w = LINK_WORDS.matcher(post.substring(p.end()));
      if (w.lookingAt()) { String t = w.group(1).replace("&amp;", "&").trim(); if (!t.isEmpty() && key(t).equals(key(slug))) name = t; }
      if (seen.add(key(name))) out.add(name);
    }
    return out;
  }
  /** The words of the author link, right after its address. */
  static final Pattern LINK_WORDS = Pattern.compile("[^>]*>\\s*([^<]{1,60})</a>", Pattern.CASE_INSENSITIVE);

  /** The thread's other pages that the page links to (Kunena's "?start=" and "/page-N" links), at most {@code max}. */
  public static List<String> otherPages(String html, String threadUrl, int max) {
    List<String> r = new ArrayList<>();
    if (html == null || threadUrl == null) return r;
    String base = threadUrl.replaceAll("[?#].*$", "");
    String path = base.replaceAll("^https?://[^/]+", "");
    String stem = path.endsWith(".html") ? path.substring(0, path.length() - 5) : path;
    Matcher m = Pattern.compile("href\\s*=\\s*\"([^\"#]*)\"").matcher(html);
    while (m.find() && r.size() < max) {
      String h = m.group(1).replace("&amp;", "&");
      String hp = h.replaceAll("^https?://[^/]+", "");
      boolean page = hp.startsWith(path + "?") && hp.matches(".*[?&](limit)?start=\\d+.*") || hp.matches(Pattern.quote(stem) + "/page-\\d+(\\.html)?");
      if (!page) continue;
      String abs = h.startsWith("http") ? h : base.replaceAll("^(https?://[^/]+).*$", "$1") + hp;
      if (!r.contains(abs) && !abs.equals(base)) r.add(abs);
    }
    return r;
  }

  /** A name registered for a tournament on Discord. */
  public static final class Registration {
    public final String name, code; public final boolean confirmed;
    Registration(String name, String code, boolean confirmed) { this.name = name; this.code = code; this.confirmed = confirmed; }
  }
  static final Pattern OBJ = Pattern.compile("\\{[^{}\\[\\]]*\\}");
  /** Reads Berthier's list: {"tournament":ID,"players":[{"name","code","confirmed"}]}; empty if it can't. */
  public static List<Registration> registrations(String json) {
    List<Registration> r = new ArrayList<>();
    if (json == null) return r;
    int at = json.indexOf("\"players\"");
    if (at < 0) return r;
    Matcher m = OBJ.matcher(json.substring(at));
    while (m.find()) {
      String o = m.group();
      String n = field(o, "name"), c = field(o, "code");
      if (n == null || c == null) continue;
      r.add(new Registration(n, c.toUpperCase(Locale.ROOT), o.matches("(?s).*\"confirmed\"\\s*:\\s*true.*")));
    }
    return r;
  }
  static String field(String o, String k) {
    Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(o);
    if (!m.find()) return null;
    String v = m.group(1);
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < v.length(); i++) {
      char ch = v.charAt(i);
      if (ch != '\\' || i + 1 >= v.length()) { b.append(ch); continue; }
      char e = v.charAt(++i);
      if (e == 'u' && i + 4 < v.length()) { b.append((char) Integer.parseInt(v.substring(i + 1, i + 5), 16)); i += 4; }
      else b.append(e == 'n' ? '\n' : e == 't' ? '\t' : e);
    }
    return b.toString();
  }
  /** The registration holding this code, or null. */
  public static Registration byCode(List<Registration> l, String code) {
    if (l == null || code == null) return null;
    for (Registration x : l) if (x.code.equalsIgnoreCase(code)) return x;
    return null;
  }
  /** The line a player posts on the tournament's Discord to register a name. */
  public static String registerLine(String tournament, String name, String code) {
    return "register " + tournament + " " + name.trim().replaceAll("\\s+", " ") + " " + code;
  }
  static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }
}
