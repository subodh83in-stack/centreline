package app.centreline;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Sends a match that the scorer chose to share to the online database, so others can follow the score.
 * The newest score is sent as soon as there is internet; older ones in between are skipped. Plain Java.
 */
final class Live {
  /** These two only say which project to use. What anyone may read or write is decided by database.rules.json. */
  static String KEY = "AIzaSyC-Njo_cSxnIRpWcNbFwFw2V7JjPklPhTY", DATA = "https://centreline-dd280-default-rtdb.asia-southeast1.firebasedatabase.app";
  static String SIGN = "https://identitytoolkit.googleapis.com/v1/accounts:signUp", RENEW = "https://securetoken.googleapis.com/v1/token";
  private static final long AGAIN = 240000, RETRY = 8000, GAP = 700;

  private final Runnable changed;
  private final Map<String, Map<String, Object>> todo = new LinkedHashMap<>();
  private final Map<String, Set<Object>> indexed = new LinkedHashMap<>();
  private Map<String, Object> current;
  private String state = "off", token = "", id = "", user = "";
  private long until, sent;
  private boolean running = true;
  private Thread thread;

  Live(Runnable changed) { this.changed = changed; }

  /** off, wait (no internet yet), on, or closed (the database refused, its rules are missing). */
  synchronized String state() { return state; }

  /** Kept by the scoring phone, so the same phone may change its matches later. */
  synchronized String token() { return token; }

  synchronized void set(Map<String, Object> share) {
    String key = Json.str(share.get("id"));
    if (!key.matches("[a-z0-9]{12}")) { current = null; state = "off"; return; }
    String t = Json.str(share.get("tok"));
    if (!t.isEmpty() && !t.equals(token)) { token = t; id = ""; until = 0; }
    boolean on = Boolean.TRUE.equals(share.get("on"));
    if (!on && !todo.containsKey(key) && !indexed.containsKey(key) && !Boolean.TRUE.equals(share.get("was"))) { current = null; state = "off"; return; }
    Map<String, Object> old = current;
    if (old != null && old.get("id").equals(key) && Json.write(old).equals(Json.write(share)) && !todo.containsKey(key) && "on".equals(state)) return;
    current = share;
    todo.put(key, share);
    if (!on) state = "off"; else if (state.equals("off")) state = "wait";
    if (thread == null) { thread = new Thread(this::run, "live"); thread.setDaemon(true); thread.start(); }
    notifyAll();
  }

  synchronized void stop() { running = false; notifyAll(); }

  private void run() {
    while (true) {
      Map<String, Object> next;
      synchronized (this) {
        while (running && todo.isEmpty()) {
          boolean live = current != null && Boolean.TRUE.equals(current.get("on")) && !Boolean.TRUE.equals(current.get("end"));
          long left = live ? sent + AGAIN - System.currentTimeMillis() : 0;
          if (live && left <= 0) { todo.put(Json.str(current.get("id")), current); break; }
          try { wait(live ? left : 0); } catch (InterruptedException e) { return; }
        }
        if (!running) return;
        next = todo.values().iterator().next();
      }
      String now;
      try { now = push(next) ? "on" : "closed"; } catch (IOException | RuntimeException e) { now = "wait"; }
      synchronized (this) {
        String key = Json.str(next.get("id"));
        if (now.equals("on")) { sent = System.currentTimeMillis(); if (todo.get(key) == next) todo.remove(key); }
        String say = current == null || !Boolean.TRUE.equals(current.get("on")) ? "off" : now;
        boolean news = !say.equals(state);
        state = say;
        if (news) changed.run();
        try { wait(now.equals("on") ? GAP : RETRY); } catch (InterruptedException e) { return; }
      }
    }
  }

  /** false when the database says no. */
  private boolean push(Map<String, Object> m) throws IOException {
    if (!enter()) return false;
    String key = Json.str(m.get("id"));
    boolean on = Boolean.TRUE.equals(m.get("on")), end = Boolean.TRUE.equals(m.get("end"));
    Map<String, Object> out = new LinkedHashMap<>(), clock = Json.of(".sv", "timestamp");
    Set<Object> words = new HashSet<>(Json.list(m.get("w"))), had;
    synchronized (this) { had = indexed.get(key); }
    out.put("m/" + key, on ? Json.of("by", user, "at", clock, "d", Json.str(m.get("d"))) : null);
    for (Object w : words) if (!on) out.put("s/" + w + "/" + key, null); else if (had == null || !had.contains(w)) out.put("s/" + w + "/" + key, clock);
    for (Object w : Json.list(m.get("x"))) if (!words.contains(w)) out.put("s/" + w + "/" + key, null);
    out.put("c/" + user, on && !end ? clock : null);
    Object[] a = send(out);
    if ((int) a[0] == 401 || (int) a[0] == 403) { id = ""; until = 0; if (!enter()) return false; a = send(out); }
    if ((int) a[0] == 401 || (int) a[0] == 403) return false;
    if ((int) a[0] >= 300) throw new IOException("database " + a[0]);
    synchronized (this) { if (on) indexed.put(key, words); else indexed.remove(key); }
    for (Object o : Json.list(m.get("old"))) { // matches from more than a day ago are taken away for good
      Map<String, Object> p = Json.map(o), gone = new LinkedHashMap<>();
      gone.put("m/" + Json.str(p.get("id")), null);
      for (Object w : Json.list(p.get("w"))) gone.put("s/" + w + "/" + Json.str(p.get("id")), null);
      try { send(gone); } catch (IOException e) { /* they can't be read any more anyway */ }
    }
    return true;
  }

  private Object[] send(Map<String, Object> out) throws IOException { return ask(DATA + "/.json?print=silent&auth=" + id, "application/json", Json.write(out), true); }

  /** Gets this phone's hidden identity, or renews it. */
  private boolean enter() throws IOException {
    if (!id.isEmpty() && System.currentTimeMillis() < until) return true;
    String had = token();
    if (!had.isEmpty()) {
      Object[] a = ask(RENEW + "?key=" + KEY, "application/x-www-form-urlencoded", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(had, "UTF-8"), false);
      if ((int) a[0] == 200) { Map<String, Object> m = Json.map(Json.parse((String) a[1])); keep(Json.str(m.get("id_token")), Json.str(m.get("refresh_token")), Json.str(m.get("user_id"))); return true; }
      if ((int) a[0] >= 500) throw new IOException("sign-in " + a[0]);
    }
    Object[] a = ask(SIGN + "?key=" + KEY, "application/json", "{\"returnSecureToken\":true}", false);
    if ((int) a[0] >= 500) throw new IOException("sign-in " + a[0]);
    if ((int) a[0] != 200) return false;
    Map<String, Object> m = Json.map(Json.parse((String) a[1]));
    keep(Json.str(m.get("idToken")), Json.str(m.get("refreshToken")), Json.str(m.get("localId")));
    changed.run();
    return true;
  }

  private synchronized void keep(String a, String b, String c) { id = a; token = b; user = c; until = System.currentTimeMillis() + 50 * 60000; }

  private static Object[] ask(String url, String type, String body, boolean change) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setConnectTimeout(8000);
      c.setReadTimeout(10000);
      c.setRequestMethod("POST");
      if (change) c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
      c.setRequestProperty("Content-Type", type);
      c.setDoOutput(true);
      byte[] b = body.getBytes(StandardCharsets.UTF_8);
      c.setFixedLengthStreamingMode(b.length);
      c.getOutputStream().write(b);
      int code = c.getResponseCode();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream()) {
        byte[] d = new byte[4096];
        if (in != null) for (int n; (n = in.read(d)) > 0; ) out.write(d, 0, n);
      }
      return new Object[]{code, new String(out.toByteArray(), StandardCharsets.UTF_8)};
    } finally { c.disconnect(); }
  }
}
