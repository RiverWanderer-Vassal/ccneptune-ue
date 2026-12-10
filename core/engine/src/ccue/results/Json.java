package ccue.results;

import java.util.*;

/** Minimal JSON writer for the results summary (maps, lists, strings, numbers, booleans, null); no dependencies. */
public final class Json {
  private Json() {}

  public static String write(Object v) { StringBuilder sb = new StringBuilder(); write(sb, v, 0); return sb.toString(); }

  private static void write(StringBuilder sb, Object v, int ind) {
    if (v == null) { sb.append("null"); return; }
    if (v instanceof String) { str(sb, (String) v); return; }
    if (v instanceof Double || v instanceof Float) {
      double d = ((Number) v).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d)) sb.append("null");
      else if (d == Math.rint(d) && Math.abs(d) < 1e15) sb.append((long) d).append(".0");
      else sb.append(d);
      return;
    }
    if (v instanceof Number || v instanceof Boolean) { sb.append(v); return; }
    if (v instanceof Map) {
      Map<?, ?> m = (Map<?, ?>) v;
      if (m.isEmpty()) { sb.append("{}"); return; }
      sb.append("{");
      boolean first = true;
      for (Map.Entry<?, ?> e : m.entrySet()) {
        if (!first) sb.append(",");
        first = false;
        nl(sb, ind + 1); str(sb, String.valueOf(e.getKey())); sb.append(": "); write(sb, e.getValue(), ind + 1);
      }
      nl(sb, ind); sb.append("}");
      return;
    }
    if (v instanceof Collection) {
      Collection<?> c = (Collection<?>) v;
      if (c.isEmpty()) { sb.append("[]"); return; }
      sb.append("[");
      boolean first = true;
      for (Object o : c) { if (!first) sb.append(","); first = false; nl(sb, ind + 1); write(sb, o, ind + 1); }
      nl(sb, ind); sb.append("]");
      return;
    }
    str(sb, String.valueOf(v));
  }

  private static void nl(StringBuilder sb, int ind) { sb.append('\n'); for (int i = 0; i < ind; i++) sb.append("  "); }

  private static void str(StringBuilder sb, String s) {
    sb.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"': sb.append("\\\""); break;
        case '\\': sb.append("\\\\"); break;
        case '\n': sb.append("\\n"); break;
        case '\r': sb.append("\\r"); break;
        case '\t': sb.append("\\t"); break;
        default: if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c);
      }
    }
    sb.append('"');
  }
}
