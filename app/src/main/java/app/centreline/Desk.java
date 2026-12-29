package app.centreline;

import java.util.Map;
import java.util.function.Consumer;

/** The scoring phone's side: sends the score and the YouTube switch, and repeats them until the camera phone has them. Plain Java. */
final class Desk {
  private final Consumer<Map<String, Object>> page;
  private final Consumer<String> remember;
  private final String session = Booth.secret();
  private String token, pin;
  private Consumer<String> line;
  private Map<String, Object> view, live;
  private long version, acked;
  private boolean trusted;

  /** page shows things to the scorer. remember stores the pass given by the camera phone. */
  Desk(String token, Consumer<Map<String, Object>> page, Consumer<String> remember) { this.token = token; this.page = page; this.remember = remember; }

  synchronized boolean ready() { return !token.isEmpty() || pin != null; }

  synchronized void pin(String p) { pin = p; token = ""; }

  synchronized void open(Consumer<String> line) {
    this.line = line;
    trusted = false;
    line.accept(Json.write(token.isEmpty() ? Json.of("pin", pin) : Json.of("token", token)));
  }

  synchronized void closed() {
    line = null;
    trusted = false;
    page.accept(Json.of("t", "link", "on", false));
  }

  synchronized void view(Map<String, Object> v) { view = v; version++; push(); }

  synchronized void live(boolean on) { live = Json.of("id", Booth.secret(), "on", on); push(); }

  /** Also called every few seconds, so nothing is lost when the phones drift out of range. */
  synchronized void push() {
    if (line == null || !trusted) return;
    Map<String, Object> m = Json.of("s", session);
    if (view != null && acked < version) { m.put("v", version); m.put("view", view); }
    if (live != null) m.put("live", live);
    line.accept(Json.write(m));
  }

  /** Returns false when the camera phone refused this phone. */
  synchronized boolean hear(String text) {
    Map<String, Object> m;
    try { m = Json.map(Json.parse(text)); } catch (RuntimeException e) { return true; }
    if (Boolean.TRUE.equals(m.get("refused"))) {
      page.accept(Json.of("t", "refused", "typed", token.isEmpty())); // it may be the camera phone on the next court, so keep looking
      return false;
    }
    if (m.get("token") instanceof String) {
      token = Json.str(m.get("token"));
      pin = null;
      trusted = true;
      acked = 0;
      remember.accept(token);
      page.accept(Json.of("t", "link", "on", true));
      push();
      return true;
    }
    if (!trusted) return true;
    if (session.equals(m.get("s")) && m.get("ack") instanceof Number) acked = Math.max(acked, ((Number) m.get("ack")).longValue());
    if (live != null && live.get("id").equals(m.get("live"))) live = null;
    m.put("t", "camera");
    m.put("sent", acked >= version);
    page.accept(m);
    return true;
  }
}
