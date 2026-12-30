package app.centreline;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Lets an iPhone, or any phone with a browser, be the scoring phone. A very small web server on the camera phone, for phones on its own Wi-Fi only.
 * Everything sits behind a long secret address, which the QR code carries. Plain Java.
 */
final class Door {
  /** Called on the server's own threads. */
  interface Host {
    /** The scoring page, with the saved players and matches in it. */
    String page();
    boolean keep(String key, String value);
    /** Is this the 4-digit code on the camera phone's screen? */
    boolean code(String typed);
    void open(Consumer<String> line);
    void hear(String text);
    void closed();
  }

  private static final int PORT = 8765, MOST = 24, LONGEST = 3_000_000;
  private static final String TAKEN = "{\"taken\":true}";
  private final String secret;
  private final Host host;
  private final Predicate<InetAddress> near;
  private final AtomicInteger busy = new AtomicInteger();
  private volatile ServerSocket server;
  private Line now;

  /** near says whether an address of this phone belongs to a nearby network, and not to the mobile network. */
  Door(String secret, Host host, Predicate<InetAddress> near) { this.secret = secret; this.host = host; this.near = near; }

  /** The number in the address, or 0 when it couldn't start. */
  synchronized int start() {
    if (server != null) return server.getLocalPort();
    for (int p = PORT; p < PORT + 5; p++) try {
      ServerSocket s = new ServerSocket();
      s.setReuseAddress(true);
      s.bind(new InetSocketAddress(p));
      server = s;
      Thread t = new Thread(() -> wait(s), "door");
      t.setDaemon(true);
      t.start();
      return p;
    } catch (IOException e) { /* taken by another app, so try the next one */ }
    return 0;
  }

  void stop() {
    ServerSocket s;
    synchronized (this) { s = server; server = null; }
    if (s != null) try { s.close(); } catch (IOException e) { /* closed anyway */ }
    Line l;
    synchronized (this) { l = now; now = null; }
    if (l != null) { l.over = true; l.words.offer(""); host.closed(); }
  }

  private void wait(ServerSocket s) {
    while (server == s) {
      Socket c;
      try { c = s.accept(); } catch (IOException e) { if (s.isClosed()) return; continue; }
      if (busy.incrementAndGet() > MOST || !near.test(c.getLocalAddress())) { busy.decrementAndGet(); shut(c); continue; }
      Thread t = new Thread(() -> { try { serve(c); } catch (IOException | RuntimeException e) { /* that phone went away */ } finally { shut(c); busy.decrementAndGet(); } }, "door guest");
      t.setDaemon(true);
      t.start();
    }
  }

  private static void shut(Socket c) { try { c.close(); } catch (IOException e) { /* closed anyway */ } }

  private static String line(InputStream in) throws IOException {
    StringBuilder b = new StringBuilder();
    for (int c; (c = in.read()) != '\n'; ) {
      if (c < 0 || b.length() > 8000) throw new IOException("Bad request");
      if (c != '\r') b.append((char) c);
    }
    return b.toString();
  }

  private void serve(Socket c) throws IOException {
    c.setSoTimeout(10000);
    c.setTcpNoDelay(true);
    InputStream in = new BufferedInputStream(c.getInputStream());
    String[] ask = line(in).split(" ");
    if (ask.length < 2) return;
    int size = 0;
    for (int i = 0; ; i++) {
      String h = line(in);
      if (h.isEmpty()) break;
      if (i > 60) return;
      if (h.regionMatches(true, 0, "content-length:", 0, 15)) try { size = Integer.parseInt(h.substring(15).trim()); } catch (NumberFormatException e) { return; }
    }
    if (size < 0 || size > LONGEST) { answer(c, "413 Too Large", "text/plain", "", ""); return; }
    byte[] body = new byte[size];
    for (int at = 0, r; at < size; at += r) if ((r = in.read(body, at, size - at)) < 0) return;
    String text = new String(body, StandardCharsets.UTF_8), path = ask[1], query = "";
    int q = path.indexOf('?');
    if (q >= 0) { query = path.substring(q + 1); path = path.substring(0, q); }
    boolean post = ask[0].equals("POST");
    if (path.equals("/")) {
      boolean typed = post && text.startsWith("code=");
      if (typed && host.code(text.substring(5).trim())) answer(c, "303 See Other", "text/plain", "Location: /" + secret + "\r\n", "");
      else answer(c, "200 OK", "text/html", "", typed ? ASK.replace("<!--no-->", "<p role=alert>That code doesn’t match. Check the camera phone’s screen.</p>") : ASK);
    } else if (!path.startsWith("/" + secret)) answer(c, "404 Not Found", "text/plain", "", "Scan the QR code on the camera phone again.");
    else switch (path.substring(secret.length() + 1)) {
      case "": answer(c, "200 OK", "text/html", "", host.page()); break;
      case "/hear": talk(c, query); break;
      case "/say":
        Line l;
        synchronized (this) { l = now; }
        boolean mine = post && l != null && l.id.equals(query);
        if (mine) { l.heard = System.nanoTime(); host.hear(text); }
        answer(c, mine ? "204 No Content" : "409 Conflict", "text/plain", "", "");
        break;
      case "/keep":
        Map<String, Object> m = Json.map(post ? Json.parse(text) : null);
        Object v = m.get("v");
        boolean ok = m.get("k") instanceof String && (v == null || v instanceof String) && host.keep((String) m.get("k"), (String) v);
        answer(c, ok ? "204 No Content" : "507 Full", "text/plain", "", "");
        break;
      default: answer(c, "404 Not Found", "text/plain", "", "");
    }
  }

  private static void answer(Socket c, String status, String type, String more, String text) throws IOException {
    byte[] b = text.getBytes(StandardCharsets.UTF_8);
    OutputStream out = c.getOutputStream();
    String size = status.startsWith("204") ? "" : "Content-Length: " + b.length + "\r\n";
    out.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "; charset=utf-8\r\n" + size + "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\n" + more + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
    out.write(b);
    out.flush();
  }

  /** What this phone has to say to the scoring page, held open for the whole match. */
  private static final class Line {
    final String id;
    final LinkedBlockingQueue<String> words = new LinkedBlockingQueue<>(200);
    volatile boolean over;
    volatile long heard = System.nanoTime();
    Line(String id) { this.id = id; }
  }

  private void talk(Socket c, String id) throws IOException {
    OutputStream out = c.getOutputStream();
    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n: hello\n\n".getBytes(StandardCharsets.UTF_8));
    out.flush();
    Line l = new Line(id);
    synchronized (this) {
      if (server == null) return;
      if (now != null) { now.words.offer(TAKEN); now.over = true; host.closed(); } // the newest page is the scoring phone
      now = l;
      host.open(l.words::offer);
    }
    try {
      while (true) {
        String w = l.words.poll(4, TimeUnit.SECONDS);
        if (w == null ? l.over : w.isEmpty()) return;
        if (!l.over && System.nanoTime() - l.heard > 16_000_000_000L) return; // locked, asleep or out of range
        out.write((w == null ? ":\n\n" : "data: " + w + "\n\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        if (l.over && l.words.isEmpty()) return;
      }
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    finally {
      boolean last;
      synchronized (this) { last = now == l; if (last) { now = null; host.closed(); } }
    }
  }

  private static final String ASK = "<!DOCTYPE html><html lang=en><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Centreline</title><style>body{margin:0;padding:24px;background:#04161a;color:#fff;font:18px/1.45 system-ui,sans-serif}h1{font-size:28px;line-height:1.15}input,button{display:block;width:100%;box-sizing:border-box;min-height:56px;margin-top:14px;border:0;border-radius:8px;font:700 22px system-ui;text-align:center}button{background:#e6f04a;color:#17230a}p[role]{color:#ffb39c;font-weight:600}</style><h1>Enter the 4-digit code from the camera phone</h1><!--no--><form method=post><input name=code inputmode=numeric maxlength=4 autocomplete=off aria-label='4-digit code' autofocus><button>Start scoring</button></form></html>";
}
