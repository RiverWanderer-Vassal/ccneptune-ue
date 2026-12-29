// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

import java.util.*;

/** Just enough JSON to read a schedule file: objects, arrays, strings, numbers, true, false, null. */
final class JsonIn {
  private final String t; private int i;
  private JsonIn(String t) { this.t = t; }
  static Object parse(String t) {
    if (t == null) throw new IllegalArgumentException("json: empty");
    if (t.startsWith("\uFEFF")) t = t.substring(1);
    JsonIn j = new JsonIn(t); Object v = j.value(); j.ws();
    if (j.i != t.length()) throw new IllegalArgumentException("json: trailing text at " + j.i);
    return v;
  }
  private void ws() { while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++; }
  private char at() { if (i >= t.length()) throw new IllegalArgumentException("json: unexpected end"); return t.charAt(i); }
  private Object value() {
    ws(); char c = at();
    if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (at() == '}') { i++; return m; }
      while (true) { ws(); String k = string(); ws(); expect(':'); m.put(k, value()); ws(); if (at() == ',') { i++; continue; } expect('}'); return m; } }
    if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (at() == ']') { i++; return l; }
      while (true) { l.add(value()); ws(); if (at() == ',') { i++; continue; } expect(']'); return l; } }
    if (c == '"') return string();
    if (t.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
    if (t.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
    if (t.startsWith("null", i)) { i += 4; return null; }
    int s = i; while (i < t.length() && "+-0123456789.eE".indexOf(t.charAt(i)) >= 0) i++;
    if (s == i) throw new IllegalArgumentException("json: unexpected '" + c + "' at " + i);
    return Double.parseDouble(t.substring(s, i));
  }
  private void expect(char c) { if (at() != c) throw new IllegalArgumentException("json: expected '" + c + "' at " + i); i++; }
  private String string() {
    expect('"'); StringBuilder b = new StringBuilder();
    while (true) {
      char c = at(); i++;
      if (c == '"') return b.toString();
      if (c != '\\') { b.append(c); continue; }
      char e = at(); i++;
      switch (e) {
        case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
        case 'b': b.append('\b'); break; case 'f': b.append('\f'); break;
        case 'u': b.append((char) Integer.parseInt(t.substring(i, i + 4), 16)); i += 4; break;
        default: b.append(e);
      }
    }
  }
}
