package app.centreline;

import java.util.ArrayList;
import java.util.List;

/**
 * Follows the ball from picture to picture and works out where it lands and how fast a serve was. Needs a camera that doesn't move.
 * It stays silent unless a whole flight fits gravity and air drag, because no number is better than a wrong one. Plain Java.
 */
final class Ball {
  /** One landing. speed is in km/h for a serve, else 0. */
  static final class Landing {
    final double x, y, time, speed; final boolean serve;
    double hitTime, hitX, hitY, hitZ, off, seen, after, doubt; int points;
    /** Hit from above the head at the baseline: a serve, even when its speed isn't sure enough to show. */
    boolean overhead;
    Landing(double x, double y, double time, double speed, boolean serve) { this.x = x; this.y = y; this.time = time; this.speed = speed; this.serve = serve; }

    /** In or out. A ball that touches a line is in. A serve has to land in the box across from the server, other balls anywhere on that side. */
    boolean in(boolean doubles) {
      double wide = Math.abs(x) - LINE, deep = Math.abs(y) - LINE;
      if (!serve && !overhead) return wide <= (doubles ? Pitch.DOUBLES : Pitch.SINGLES) && deep <= Pitch.BASE;
      return wide <= Pitch.SINGLES && deep <= Pitch.SERVICE && (Math.abs(hitX) < .35 || x * Math.signum(hitX) <= LINE);
    }
  }

  private static final int W = Pitch.W, H = Pitch.H, KEEP = 64, MOST = 1000;
  /** Half a ball's mark on the ground, and a little doubt in the player's favour. */
  private static final double LINE = .06;
  private static final double DRAG = .0199, G = 9.81, RADIUS = .033;

  private static final class Track {
    final double[] t = new double[90], x = new double[90], y = new double[90];
    int n, miss; boolean dead, used; int turned = -99;
    void add(double a, double b, double c) {
      if (n == t.length) { System.arraycopy(t, 30, t, 0, 60); System.arraycopy(x, 30, x, 0, 60); System.arraycopy(y, 30, y, 0, 60); n = 60; turned -= 30; }
      t[n] = a; x[n] = b; y[n++] = c;
    }
  }

  private static final class Spots { double time; int n, sure; final float[] x = new float[MOST], y = new float[MOST]; final boolean[] taken = new boolean[MOST]; }

  private final byte[][] pic = new byte[5][];
  private final double[] when = new double[5];
  private int count;
  private final Spots[] past = new Spots[KEEP];
  private int spots;
  private final List<Track> tracks = new ArrayList<>();
  private final List<Track> ended = new ArrayList<>();
  private Pitch pitch;
  private double lastLanding = -9;
  /** The last flight checked was so far off that nearby moments aren't worth trying. */
  private boolean hopeless;
  private double frame = 1 / 30.0;

  void pitch(Pitch p) { pitch = p; count = 0; spots = 0; tracks.clear(); ended.clear(); }

  /** A buffer to fill with the next picture's brightness, W by H. */
  byte[] next() { int i = count % 5; if (pic[i] == null) pic[i] = new byte[W * H]; return pic[i]; }

  /** Call after filling next(). time is in seconds. Returns a landing that has just become certain, or null. */
  Landing look(double time) {
    when[count % 5] = time;
    count++;
    if (count < 5 || pitch == null) return null;
    double gap = (time - when[(count) % 5]) / 4;
    if (gap > .005 && gap < .2) frame = gap;
    if (gap > .055) return null; // too few pictures a second, as in the dark
    Spots s = past[spots % KEEP];
    if (s == null) s = past[spots % KEEP] = new Spots();
    spots++;
    int mid = (count + 2) % 5;
    s.time = when[mid];
    find(pic[count % 5], pic[mid], pic[(count + 4) % 5], s);
    follow(s);
    return land(s.time);
  }

  /* ---------- spots that move ---------- */

  private final int[] stack = new int[2200], hot = new int[60000];
  private final byte[] diff = new byte[W * H];
  /** Clear spots start a track. Faint ones can only carry one on. Raised by itself when the picture is noisy. */
  private int faint = 6;

  /** Small things that are in this picture but in neither of the ones two before and two after it. */
  private void find(byte[] a, byte[] b, byte[] c, Spots s) {
    int n = 0;
    s.n = 0;
    java.util.Arrays.fill(s.taken, false);
    final int need = faint;
    for (int y = 2; y < H - 2; y++) for (int i = y * W + 2, end = i + W - 4; i < end; i++) {
      int v = b[i] & 255, p = v - (a[i] & 255), q = v - (c[i] & 255);
      if (p > need && q > need || p < -need && q < -need) { if (n < hot.length) { diff[i] = (byte) Math.min(127, Math.min(Math.abs(p), Math.abs(q))); hot[n++] = i; } }
    }
    for (int pass = 0; pass < 2; pass++) {
    int limit = pass == 0 ? faint + 3 : 0;
    if (pass == 1) s.sure = s.n;
    for (int k = 0; k < n; k++) {
      int i = hot[k];
      if (diff[i] <= limit) continue;
      int top = 0, size = 0, peak = 0, x0 = W, x1 = 0, y0 = H, y1 = 0;
      double sum = 0, sx = 0, sy = 0;
      stack[top++] = i;
      int d = diff[i];
      diff[i] = 0;
      sum += d; sx += d * (double) (i % W); sy += d * (double) (i / W); peak = d;
      while (top > 0) {
        int j = stack[--top], x = j % W, y = j / W;
        size++;
        if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
          int m = j + dy * W + dx, e = diff[m];
          if (e <= limit || top >= stack.length) continue;
          diff[m] = 0;
          stack[top++] = m;
          sum += e; sx += e * (double) (m % W); sy += e * (double) (m / W);
          if (e > peak) peak = e;
        }
      }
      if (size > 420 || x1 - x0 > 46 || y1 - y0 > 46 || size < 2 && peak < 16 || pass == 1 && size < 3 || s.n >= MOST) continue;
      s.x[s.n] = (float) (sx / sum);
      s.y[s.n++] = (float) (sy / sum);
    }
    }
    for (int k = 0; k < n; k++) diff[hot[k]] = 0;
    if (n > 14000 && faint < 14) faint++; else if (n < 5000 && faint > 6) faint--;
  }

  /* ---------- spots that move like a ball ---------- */

  private static double curve(double[] t, double[] v, int from, int to, double at, boolean bend) {
    int n = to - from;
    double a = 0, b = 0, c = 0, d = 0, e = n, f = 0, g = 0, h = 0;
    for (int i = from; i < to; i++) { double s = t[i] - at, q = s * s; a += q * q; b += q * s; c += q; d += s; f += q * v[i]; g += s * v[i]; h += v[i]; }
    if (!bend || n < 4) { double k = e * c - d * d; return Math.abs(k) < 1e-15 ? v[to - 1] : (h * c - d * g) / k; }
    double k = a * (c * e - d * d) - b * (b * e - d * c) + c * (b * d - c * c);
    if (Math.abs(k) < 1e-22) return v[to - 1];
    return (a * (c * h - g * d) - b * (b * h - g * c) + f * (b * d - c * c)) / k;
  }

  private void follow(Spots s) {
    for (Track k : tracks) {
      int from = Math.max(0, k.n - 5);
      boolean bend = k.n >= 5;
      double px = curve(k.t, k.x, from, k.n, s.time, bend), py = curve(k.t, k.y, from, k.n, s.time, bend);
      double step = Math.hypot(k.x[k.n - 1] - k.x[k.n - 2], k.y[k.n - 1] - k.y[k.n - 2]) * frame / Math.max(.004, k.t[k.n - 1] - k.t[k.n - 2]);
      double best = Math.min(22, 2 + .16 * step) * (1 + .4 * k.miss);
      int hit = -1;
      for (int i = 0, end = k.n > 3 ? s.n : s.sure; i < end; i++) { if (s.taken[i]) continue; double d = Math.hypot(s.x[i] - px, s.y[i] - py); if (i == s.sure) { if (hit >= 0) break; best = Math.min(best, 4); } if (d < best) { best = d; hit = i; } }
      if (hit < 0) { if (++k.miss > 3) k.dead = true; }
      else { k.miss = 0; s.taken[hit] = true; k.add(s.time, s.x[hit], s.y[hit]); }
    }
    for (int i = tracks.size() - 1; i >= 0; i--) if (tracks.get(i).dead) { Track k = tracks.remove(i); if (k.n >= 5 && Math.hypot(k.x[k.n - 1] - k.x[0], k.y[k.n - 1] - k.y[0]) > 14) ended.add(k); }
    for (int i = ended.size() - 1; i >= 0; i--) if (s.time - ended.get(i).t[ended.get(i).n - 1] > .8) ended.remove(i);
    if (spots < 3 || tracks.size() > 160) return;
    Spots a = past[(spots - 3) % KEEP], b = past[(spots - 2) % KEEP];
    if (s.time - a.time > frame * 3.5) return;
    double u = (s.time - b.time) / Math.max(1e-4, b.time - a.time);
    for (int j = 0; j < b.sure; j++) {
      if (b.taken[j]) continue;
      int bi = -1, bk = -1;
      double low = 1e9;
      for (int i = 0; i < a.sure; i++) {
        if (a.taken[i]) continue;
        double dx = b.x[j] - a.x[i], dy = b.y[j] - a.y[i], d = Math.abs(dx) + Math.abs(dy);
        if (d < 2.2 || d > 120) continue;
        double px = b.x[j] + dx * u, py = b.y[j] + dy * u, gate = 1.3 + .1 * Math.hypot(dx, dy);
        for (int k = 0; k < s.sure; k++) {
          if (s.taken[k]) continue;
          double ex = s.x[k] - px, ey = s.y[k] - py;
          if (Math.abs(ex) > gate || Math.abs(ey) > gate) continue;
          double e = Math.hypot(ex, ey) / gate;
          if (e < 1 && e < low) { low = e; bi = i; bk = k; }
        }
      }
      if (bi < 0) continue;
      Track t = new Track();
      t.add(a.time, a.x[bi], a.y[bi]);
      t.add(b.time, b.x[j], b.y[j]);
      t.add(s.time, s.x[bk], s.y[bk]);
      a.taken[bi] = b.taken[j] = s.taken[bk] = true;
      tracks.add(t);
      if (tracks.size() > 160) break;
    }
  }

  /* ---------- landings ---------- */

  /** Two pieces that meet near the ground: where, when, and how likely it looks before the slow check. */
  private static final class Meeting { Track a, b; int a0, a1, b0, bt, af; double t, u, v, rank; }

  private final List<Meeting> meetings = new ArrayList<>();
  private static final int CHECKS = 9;

  private Landing land(double now) {
    if (now - lastLanding < .2) return null;
    meetings.clear();
    for (int i = 0; i < tracks.size(); i++) {
      Track k = tracks.get(i);
      if (k.miss > 0) continue;
      if (k.n >= 9 && k.turned < k.n - 4) for (int cut = k.n - 5; cut >= k.n - 6 && cut > 4; cut--) { // a turn inside one track
        if (slope(k, cut - 3, cut + 1) - slope(k, cut, cut + 4) < 24) continue;
        for (int c = 0; c < 2; c++) meet(k, 0, cut + 1 - c, k, cut + c, k.n);
      }
      if (k.n >= 4 && k.n <= 6 && !k.used) for (int e = 0; e < ended.size() + tracks.size(); e++) { // one track ends where this one starts
        Track o = e < ended.size() ? ended.get(e) : tracks.get(e - ended.size());
        if (o == k || o.n < 5) continue;
        double gap = k.t[0] - o.t[o.n - 1];
        if (gap > -frame * 2.5 && gap < frame * 6) meet(o, Math.max(0, o.n - 40), o.n, k, 0, k.n);
      }
    }
    meetings.sort((x, y) -> Double.compare(x.rank, y.rank));
    Landing best = null;
    for (int i = 0; i < Math.min(CHECKS, meetings.size()); i++) {
      Meeting m = meetings.get(i);
      for (int k = -1; k <= 1; k++) {
        double time = m.t + k * frame * .3;
        double u = m.u + curve(m.a.t, m.a.x, m.af, m.a1, time, true) - curve(m.a.t, m.a.x, m.af, m.a1, m.t, true), v = m.v + curve(m.a.t, m.a.y, m.af, m.a1, time, true) - curve(m.a.t, m.a.y, m.af, m.a1, m.t, true);
        double[] g = pitch.ground(u, v, RADIUS);
        if (g == null) continue;
        Landing l = flight(m.a, m.a0, m.a1, m.b, m.b0, m.bt, g, time);
        if (l == null) { if (hopeless) break; continue; }
        l.doubt = l.off + l.after * .5;
        if (best == null || l.doubt < best.doubt) { best = l; m.b.used = true; m.b.turned = m.b.n; }
      }
    }
    if (best != null) lastLanding = now;
    return best;
  }

  private static double slope(Track k, int from, int to) { return (k.y[to - 1] - k.y[from]) / Math.max(1e-3, k.t[to - 1] - k.t[from]); }

  private void meet(Track a, int a0, int a1, Track b, int b0, int b1) {
    if (a1 - a0 < 5 || b1 - b0 < 4) return;
    int af = Math.max(a0, a1 - 5), bt = Math.min(b1, b0 + 5);
    double ta = a.t[a1 - 1], tb = b.t[b0], near = 1e9, t = 0, u = 0, v = 0;
    for (double s = Math.min(ta, tb) - frame; s <= Math.max(ta, tb) + frame; s += frame / 12) {
      double ax = curve(a.t, a.x, af, a1, s, true), ay = curve(a.t, a.y, af, a1, s, true), bx = curve(b.t, b.x, b0, bt, s, false), by = curve(b.t, b.y, b0, bt, s, false), d = Math.hypot(ax - bx, ay - by);
      if (d < near) { near = d; t = s; u = (ax + bx) / 2; v = (ay + by) / 2; }
    }
    if (near > 9) return;
    double[] at = pitch.ground(u, v, RADIUS);
    if (at == null || Math.abs(at[0]) > 7.5 || Math.abs(at[1]) > 16.5) return;
    Meeting m = new Meeting();
    m.a = a; m.a0 = a0; m.a1 = a1; m.b = b; m.b0 = b0; m.bt = bt; m.af = af; m.t = t; m.u = u; m.v = v;
    m.rank = near - .5 * Math.min(16, a1 - a0) - (Math.abs(at[0]) < 5 && Math.abs(at[1]) < 13 ? 2 : 0);
    meetings.add(m);
  }

  /** Where a ball is after (or before, with way -1) each step of 1/120 s. */
  private static double[][] fly(double[] from, double vx, double vy, double vz, double lift, double way, int steps) {
    double[][] p = new double[steps + 1][];
    double x = from[0], y = from[1], z = from[2], dt = way / 120;
    p[0] = new double[]{x, y, z, vx, vy, vz};
    for (int i = 1; i <= steps; i++) {
      double s = Math.sqrt(vx * vx + vy * vy + vz * vz), flat = Math.sqrt(vx * vx + vy * vy);
      double ax = -DRAG * s * vx, ay = -DRAG * s * vy, az = -DRAG * s * vz - G + lift * DRAG * s * flat;
      double mx = vx + ax * dt / 2, my = vy + ay * dt / 2, mz = vz + az * dt / 2;
      x += mx * dt; y += my * dt; z += mz * dt;
      vx += ax * dt; vy += ay * dt; vz += az * dt;
      if (Math.abs(vx) + Math.abs(vy) + Math.abs(vz) > 400) { vx *= .5; vy *= .5; vz *= .5; }
      p[i] = new double[]{x, y, z, vx, vy, vz};
    }
    return p;
  }

  private static void at(double[][] p, double t, double[] out) {
    double s = Math.min(p.length - 1.001, Math.max(0, t * 120));
    int i = (int) s;
    double f = s - i;
    for (int k = 0; k < 6; k++) out[k] = p[i][k] * (1 - f) + p[i + 1][k] * f;
  }

  private double[] fit(double[] g, double time, double[] ts, double[] xs, double[] ys, int n, int way, double[] start) {
    double longest = 0;
    for (int i = 0; i < n; i++) longest = Math.max(longest, Math.abs(ts[i] - time));
    int steps = (int) (longest * 120) + 3;
    return Lsq.fit(q -> {
      double[][] p = fly(g, q[0], q[1], q[2], q[3], way, steps);
      double[] r = new double[2 * n + 1], o = new double[6], w = new double[2];
      for (int i = 0; i < n; i++) {
        at(p, Math.abs(ts[i] - time), o);
        if (pitch.project(o[0], o[1], o[2], w)) { r[2 * i] = w[0] - xs[i]; r[2 * i + 1] = w[1] - ys[i]; } else r[2 * i] = r[2 * i + 1] = 60;
      }
      r[2 * n] = q[3] * 1.6;
      return r;
    }, start, new double[]{.01, .02, .01, .01}, .8, 14);
  }

  private double miss(double[][] p, double time, double t, double x, double y) {
    double[] o = new double[6], w = new double[2];
    at(p, Math.abs(t - time), o);
    return pitch.project(o[0], o[1], o[2], w) ? Math.hypot(w[0] - x, w[1] - y) : 99;
  }

  private Landing flight(Track a, int a0, int a1, Track b, int b0, int b1, double[] g, double time) {
    int n = Math.min(11, a1 - a0);
    double[] ts = new double[KEEP + 4], xs = new double[KEEP + 4], ys = new double[KEEP + 4];
    for (int i = 0; i < n; i++) { ts[i] = a.t[a1 - n + i]; xs[i] = a.x[a1 - n + i]; ys[i] = a.y[a1 - n + i]; }
    double[] q = null;
    double low = 1e9;
    for (double vy : new double[]{-30, -15, 15, 30}) {
      double[] c = fit(g, time, ts, xs, ys, n, -1, new double[]{0, vy, -6, 0});
      double[][] p = fly(g, c[0], c[1], c[2], c[3], -1, 80);
      double sum = 0;
      for (int i = 0; i < n; i++) sum += Math.min(9, miss(p, time, ts[i], xs[i], ys[i]));
      if (sum < low) { low = sum; q = c; }
    }
    hopeless = q == null || low / n > 4.5;
    if (hopeless || low / n > 2.6 || q[2] > -.8) return null;
    // follow the flight back towards the racket, picking up spots on its way
    int all = 0;
    double[][] p = null;
    double first = time;
    for (int round = 0; round < 3; round++) {
      p = fly(g, q[0], q[1], q[2], q[3], -1, 200);
      n = 0;
      all = 0;
      int gap = 0;
      double[] o = new double[6], w = new double[2];
      for (int k = spots - 1; k >= Math.max(0, spots - KEEP + 1); k--) {
        Spots s = past[k % KEEP];
        double back = time - s.time;
        if (back < -frame * .2) continue;
        if (back > 1.55) break;
        at(p, Math.max(0, back), o);
        if (o[2] < -.2 || Math.abs(o[1]) > 17 || !pitch.project(o[0], o[1], o[2], w)) break;
        double near = round == 0 ? 3.2 + .15 * Math.min(20, back / frame) : 2.4;
        int hit = -1;
        for (int i = 0; i < s.n; i++) { double d = Math.hypot(s.x[i] - w[0], s.y[i] - w[1]) + (i < s.sure ? 0 : .7); if (d < near) { near = d; hit = i; } }
        all++;
        if (hit < 0) { if (++gap > 4) { all -= gap; break; } continue; }
        gap = 0;
        ts[n] = s.time; xs[n] = s.x[hit]; ys[n++] = s.y[hit];
        first = s.time;
      }
      if (n < 7) return null;
      q = fit(g, time, ts, xs, ys, n, -1, q);
    }
    p = fly(g, q[0], q[1], q[2], q[3], -1, 220);
    double[] m = new double[n];
    for (int i = 0; i < n; i++) m[i] = miss(p, time, ts[i], xs[i], ys[i]);
    double[] sorted = m.clone();
    java.util.Arrays.sort(sorted);
    double off = sorted[n / 2], seen = n / (double) Math.max(n, all);
    if (off > .9 || sorted[n * 9 / 10] > 2.3 || seen < .6 || q[2] > -1 || Math.abs(q[3]) > .75) return null;
    double[] h = new double[6];
    at(p, time - first, h);
    double speed = Math.sqrt(h[3] * h[3] + h[4] * h[4] + h[5] * h[5]);
    if (speed < 8 || speed > 68 || h[2] < 0 || h[2] > 4.6 || h[1] * g[1] > 0) return null; // it has to come from the other side
    double net = -1;
    for (double[] c : p) if (c[1] * g[1] <= 0) { net = c[2]; break; }
    if (net < .85 || net > 7) return null;
    // after the ground it goes on the same way, upwards and slower
    double[] bt = new double[8], bx = new double[8], by = new double[8];
    int bn = Math.min(6, b1 - b0);
    for (int i = 0; i < bn; i++) { bt[i] = b.t[b0 + i]; bx[i] = b.x[b0 + i]; by[i] = b.y[b0 + i]; }
    double[] r = fit(g, time, bt, bx, by, bn, 1, new double[]{q[0] * .65, q[1] * .65, -q[2] * .7, 0});
    double[][] up = fly(g, r[0], r[1], r[2], r[3], 1, 60);
    double worst = 0;
    for (int i = 0; i < bn; i++) worst += miss(up, time, bt[i], bx[i], by[i]) / bn;
    if (worst > 1.6 || r[2] < .5 || r[1] * q[1] <= 0 || Math.abs(r[1]) > Math.abs(q[1]) * 1.25 + 2) return null;

    double serve = serve(g, time, first, ts, xs, ys, n, q);
    Landing l = new Landing(g[0], g[1], time, serve, serve > 0);
    l.after = worst; l.hitTime = first; l.hitX = h[0]; l.hitY = h[1]; l.hitZ = h[2]; l.overhead = Math.abs(h[1]) > 9.5 && Math.abs(g[1]) < 10.5 && h[2] > 2 && h[5] < .5 && speed > 21; l.off = off; l.seen = seen; l.points = n;
    return l;
  }

  /**
   * The speed off the racket in km/h if this was a serve, else 0. A serve is hit about 2.6 m up, by a player on the baseline.
   * That place is much surer than the depth the picture gives, so the flight is fitted again with it.
   */
  private double serve(double[] g, double time, double first, double[] ts, double[] xs, double[] ys, int n, double[] q) {
    double side = g[1] > 0 ? -1 : 1, base = side * 11.6;
    if (Math.abs(g[1]) > 7.4 || Math.abs(g[0]) > 5 || q[4 - 3] * side > 0) return 0;
    double[] h = new double[6];
    at(fly(g, q[0], q[1], q[2], q[3], -1, 220), time - first, h);
    if (Math.abs(h[1]) < 6.5 || h[2] < 1.7) return 0;
    double guess = time - first;
    double[] c = Lsq.fit(z -> {
      double[][] p = fly(new double[]{g[0], g[1] + z[5], g[2]}, z[0], z[1], z[2], z[3], -1, 220);
      double[] r = new double[2 * n + 5], o = new double[6], w = new double[2];
      for (int i = 0; i < n; i++) {
        at(p, Math.max(0, time - ts[i]), o);
        if (pitch.project(o[0], o[1], o[2], w)) { r[2 * i] = (w[0] - xs[i]) * .5; r[2 * i + 1] = (w[1] - ys[i]) * .5; } else r[2 * i] = r[2 * i + 1] = 30;
      }
      at(p, Math.max(.05, Math.min(1.6, z[4])), o);
      r[2 * n] = z[3] * 1.6;
      r[2 * n + 1] = (o[1] - base) / .15;
      r[2 * n + 2] = (o[2] - 2.6) / .1;
      r[2 * n + 3] = (z[4] - guess - .07) / .03;
      r[2 * n + 4] = z[5] / .25;
      return r;
    }, new double[]{q[0], q[1], q[2], q[3], guess + .03, 0}, new double[]{.01, .02, .01, .01, .002, .01}, 2, 25);
    double[][] p = fly(new double[]{g[0], g[1] + c[5], g[2]}, c[0], c[1], c[2], c[3], -1, 220);
    at(p, Math.max(.05, Math.min(1.6, c[4])), h);
    if (Math.abs(h[1] - base) > .8 || Math.abs(h[2] - 2.6) > .55 || Math.abs(c[4] - guess) > .16) return 0;
    double far = Math.sqrt(Math.pow(h[0] - g[0], 2) + Math.pow(h[1] - g[1], 2) + Math.pow(h[2] - g[2], 2));
    double speed = (Math.exp(DRAG * far) - 1) / (DRAG * c[4]) * 3.6;
    return n >= 12 && c[4] > .4 && h[5] < .2 && speed > 65 && speed < 235 ? speed : 0;
  }
}
