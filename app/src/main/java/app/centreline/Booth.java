package app.centreline;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** The camera phone's side of the conversation: checks who is asking, keeps the newest score, reports back. Plain Java. */
final class Booth {
  interface Host {
    void view(Map<String, Object> view);
    void live(boolean on);
    /** A player's photo for the stats, as base64. */
    void photo(String key, String data);
    void paired(boolean on);
    /** What the scoring phone should know: picture, battery, heat and YouTube. */
    Map<String, Object> report();
  }

  private static final SecureRandom RND = new SecureRandom();
  private final Host host;
  private final String token;
  private Consumer<String> line;
  private boolean trusted;
  private String pin = newPin(), session = "", lastLive;
  private long version;
  private int wrong;
  private String part = "";
  private String[] parts = {};

  /** token is what an already paired scoring phone shows. lastLive is the last start or stop that was carried out. */
  Booth(Host host, String token, String lastLive) { this.host = host; this.token = token; this.lastLive = lastLive; }

  private static String newPin() { return String.format(Locale.ROOT, "%04d", RND.nextInt(10000)); }

  static String secret() { return String.format("%016x%016x", RND.nextLong(), RND.nextLong()); }

  synchronized String pin() { return pin; }

  /** For a scoring phone in a browser, which types the code on a page of its own. */
  synchronized boolean code(String typed) {
    boolean ok = pin.equals(typed);
    if (ok || ++wrong >= 5) { pin = newPin(); wrong = 0; }
    return ok;
  }

  synchronized String lastLive() { return lastLive; }

  synchronized void open(Consumer<String> line) { this.line = line; trusted = false; part = ""; }

  synchronized void closed() {
    line = null;
    if (trusted) { trusted = false; host.paired(false); }
  }

  synchronized void report() { if (trusted) send(host.report()); }

  private void say(Map<String, Object> m) { if (line != null) line.accept(Json.write(m)); }

  private void send(Map<String, Object> m) {
    m.put("ack", version);
    m.put("s", session);
    m.put("live", lastLive);
    say(m);
  }

  synchronized void hear(String text) {
    Map<String, Object> m;
    try { m = Json.map(Json.parse(text)); } catch (RuntimeException e) { return; }
    if (!trusted) {
      boolean known = token.equals(m.get("token")), typed = pin.equals(m.get("pin"));
      if (!known && !typed) {
        if (m.containsKey("pin") && ++wrong >= 5) { pin = newPin(); wrong = 0; } // stops anyone guessing
        say(Json.of("refused", true));
        return;
      }
      if (typed) pin = newPin();
      wrong = 0;
      trusted = true;
      say(Json.of("token", token));
      host.paired(true);
      send(host.report());
      return;
    }
    if (m.get("view") instanceof Map) {
      String s = Json.str(m.get("s"));
      long v = m.get("v") instanceof Number ? ((Number) m.get("v")).longValue() : 0;
      if (!s.equals(session) || v > version) { session = s; version = v; host.view(Json.map(m.get("view"))); }
    }
    if (m.get("live") instanceof Map) {
      Map<String, Object> l = Json.map(m.get("live"));
      String id = Json.str(l.get("id"));
      if (!id.isEmpty() && !id.equals(lastLive)) { lastLive = id; host.live(Boolean.TRUE.equals(l.get("on"))); }
    }
    if (m.get("pic") instanceof Map) piece(Json.map(m.get("pic")));
    send(host.report());
  }

  /** Photos come in pieces, because one message between the phones can't be longer than 32 kB. */
  private void piece(Map<String, Object> p) {
    String k = Json.str(p.get("k")), d = Json.str(p.get("d"));
    int i = Json.num(p.get("i"), -1), n = Json.num(p.get("n"), 0);
    if (k.isEmpty() || n < 1 || n > 20 || i < 0 || i >= n || d.length() > 400000) return;
    if (!k.equals(part) || parts.length != n) { part = k; parts = new String[n]; }
    parts[i] = d;
    for (String s : parts) if (s == null) return;
    String all = String.join("", parts);
    part = "";
    parts = new String[0];
    host.photo(k, all);
  }
}
