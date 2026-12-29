package app.centreline;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small JSON reader and writer: maps, lists, strings, doubles, booleans and null. */
final class Json {
  private final String s;
  private int i;

  private Json(String s) { this.s = s; }

  static Object parse(String text) {
    Json j = new Json(text);
    Object v = j.value(0);
    j.space();
    if (j.i != j.s.length()) throw new IllegalArgumentException("Unexpected text after JSON");
    return v;
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> map(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>(); }

  @SuppressWarnings("unchecked")
  static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : new ArrayList<>(); }

  static String str(Object o) { return o instanceof String ? (String) o : o instanceof Double ? String.valueOf(((Double) o).intValue()) : ""; }

  static int num(Object o, int other) { return o instanceof Number ? ((Number) o).intValue() : other; }

  static Map<String, Object> of(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int k = 0; k < kv.length; k += 2) m.put((String) kv[k], kv[k + 1]);
    return m;
  }

  private void space() { while (i < s.length() && s.charAt(i) <= ' ') i++; }

  private char next() {
    if (i >= s.length()) throw new IllegalArgumentException("JSON ended early");
    return s.charAt(i++);
  }

  private void expect(String word) {
    if (!s.startsWith(word, i)) throw new IllegalArgumentException("Bad JSON at " + i);
    i += word.length();
  }

  private Object value(int depth) {
    if (depth > 40) throw new IllegalArgumentException("JSON is nested too deeply");
    space();
    if (i >= s.length()) throw new IllegalArgumentException("JSON ended early");
    char c = s.charAt(i);
    if (c == '{') {
      i++;
      Map<String, Object> m = new LinkedHashMap<>();
      space();
      if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
      while (true) {
        space();
        if (next() != '"') throw new IllegalArgumentException("Bad key at " + i);
        String k = string();
        space();
        if (next() != ':') throw new IllegalArgumentException("Missing colon at " + i);
        m.put(k, value(depth + 1));
        space();
        char e = next();
        if (e == '}') return m;
        if (e != ',') throw new IllegalArgumentException("Bad object at " + i);
      }
    }
    if (c == '[') {
      i++;
      List<Object> l = new ArrayList<>();
      space();
      if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
      while (true) {
        l.add(value(depth + 1));
        space();
        char e = next();
        if (e == ']') return l;
        if (e != ',') throw new IllegalArgumentException("Bad list at " + i);
      }
    }
    if (c == '"') { i++; return string(); }
    if (c == 't') { expect("true"); return true; }
    if (c == 'f') { expect("false"); return false; }
    if (c == 'n') { expect("null"); return null; }
    int from = i;
    while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
    return Double.valueOf(s.substring(from, i));
  }

  private String string() {
    StringBuilder b = new StringBuilder();
    while (true) {
      char c = next();
      if (c == '"') return b.toString();
      if (c != '\\') { b.append(c); continue; }
      c = next();
      switch (c) {
        case 'n': b.append('\n'); break;
        case 't': b.append('\t'); break;
        case 'r': b.append('\r'); break;
        case 'b': b.append('\b'); break;
        case 'f': b.append('\f'); break;
        case 'u':
          if (i + 4 > s.length()) throw new IllegalArgumentException("Bad escape");
          b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
          i += 4;
          break;
        default: b.append(c);
      }
    }
  }

  static String write(Object o) { StringBuilder b = new StringBuilder(); write(o, b); return b.toString(); }

  private static void write(Object o, StringBuilder b) {
    if (o == null || o instanceof Boolean) b.append(o);
    else if (o instanceof Number) {
      double d = ((Number) o).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d)) b.append("null");
      else if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d);
      else b.append(d);
    } else if (o instanceof Map) {
      b.append('{');
      boolean first = true;
      for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
        if (!first) b.append(',');
        first = false;
        write(String.valueOf(e.getKey()), b);
        b.append(':');
        write(e.getValue(), b);
      }
      b.append('}');
    } else if (o instanceof List) {
      b.append('[');
      boolean first = true;
      for (Object e : (List<?>) o) {
        if (!first) b.append(',');
        first = false;
        write(e, b);
      }
      b.append(']');
    } else {
      b.append('"');
      String s = o.toString();
      for (int k = 0; k < s.length(); k++) {
        char c = s.charAt(k);
        if (c == '"' || c == '\\') b.append('\\').append(c);
        else if (c < ' ' || c == '\u2028' || c == '\u2029') b.append(String.format("\\u%04x", (int) c));
        else b.append(c);
      }
      b.append('"');
    }
  }
}
