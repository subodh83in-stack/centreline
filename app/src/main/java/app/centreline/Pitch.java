package app.centreline;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the camera is, worked out from the court's white lines in one picture. Turns places on the court into places in the picture and back.
 * Metres from the middle of the net: x to the right, y away from the camera, z up. Plain Java.
 */
final class Pitch {
  static final int W = 1280, H = 720;
  static final double BASE = 11.885, SERVICE = 6.4, SINGLES = 4.115, DOUBLES = 5.485;
  /** x and y of both ends of every line. The first five are the ones a camera behind the baseline sees best. */
  private static final double[][] LINES = {{-SINGLES, -BASE, SINGLES, -BASE}, {-SINGLES, -SERVICE, SINGLES, -SERVICE}, {-SINGLES, -BASE, -SINGLES, 0}, {SINGLES, -BASE, SINGLES, 0}, {0, -SERVICE, 0, 0},
      {-DOUBLES, -BASE, -DOUBLES, 0}, {DOUBLES, -BASE, DOUBLES, 0}, {-DOUBLES, BASE, DOUBLES, BASE}, {-SINGLES, 0, -SINGLES, BASE}, {SINGLES, 0, SINGLES, BASE}, {-DOUBLES, 0, -DOUBLES, BASE}, {DOUBLES, 0, DOUBLES, BASE}, {-SINGLES, SERVICE, SINGLES, SERVICE}, {0, 0, 0, SERVICE}};
  private static final double[] STEP = {1, 1e-4, 1e-4, 1e-4, 1e-3, 1e-3, 1e-3, 1e-3, .5};

  /** focal length, pan, tilt, roll, camera x, y, z, lens bend, picture centre */
  final double[] p;
  /** share of the lines found, and how far off they are in pixels */
  double share, off;
  private final double r0, r1, r2, r3, r4, r5, r6, r7, r8;

  Pitch(double[] p) {
    this.p = p;
    double a = Math.cos(p[1]), b = Math.sin(p[1]), c = Math.cos(p[2]), d = Math.sin(p[2]), e = Math.cos(p[3]), f = Math.sin(p[3]);
    // forward, right and down for a camera turned by pan (to the right) and tilt (down), then rolled
    double fx = b * c, fy = a * c, fz = -d, rx = a, ry = -b, dx = -b * d, dy = -a * d, dz = -c;
    r0 = e * rx + f * dx; r1 = e * ry + f * dy; r2 = f * dz;
    r3 = -f * rx + e * dx; r4 = -f * ry + e * dy; r5 = e * dz;
    r6 = fx; r7 = fy; r8 = fz;
  }

  double cameraY() { return p[5]; }

  /** Writes the picture position to out. False when the place is behind the camera. */
  boolean project(double x, double y, double z, double[] out) {
    double a = x - p[4], b = y - p[5], c = z - p[6], depth = r6 * a + r7 * b + r8 * c;
    if (depth < 0.2) return false;
    double u = (r0 * a + r1 * b + r2 * c) / depth, v = (r3 * a + r4 * b + r5 * c) / depth, d = 1 + p[7] * (u * u + v * v);
    out[0] = W / 2.0 + p[0] * u * d;
    out[1] = p[8] + p[0] * v * d;
    return true;
  }

  /** The way a place in the picture looks out from the camera. */
  double[] ray(double px, double py) {
    double u = (px - W / 2.0) / p[0], v = (py - p[8]) / p[0], a = u, b = v;
    for (int i = 0; i < 6; i++) { double d = 1 + p[7] * (a * a + b * b); a = u / d; b = v / d; }
    return new double[]{r0 * a + r3 * b + r6, r1 * a + r4 * b + r7, r2 * a + r5 * b + r8};
  }

  /** The place at height z that shows at this spot, or null above the horizon. */
  double[] ground(double px, double py, double z) {
    double[] d = ray(px, py);
    if (d[2] > -1e-3) return null;
    double s = (z - p[6]) / d[2];
    return new double[]{p[4] + d[0] * s, p[5] + d[1] * s, z};
  }

  /** How much of the near half is still where it was, 0 to 1. Low when the camera has been moved. */
  double still(byte[] grey) {
    double[] a = new double[2], b = new double[2];
    int near = 0, seen = 0;
    for (int l = 0; l < 7; l++) for (int k = 0; k < 40; k++) {
      double[] m = LINES[l];
      double t = (k + .5) / 40, x = m[0] + (m[2] - m[0]) * t, y = m[1] + (m[3] - m[1]) * t;
      if (!project(x, y, 0, a) || !project(x + (m[2] - m[0]) * .002, y + (m[3] - m[1]) * .002, 0, b) || a[0] < 25 || a[0] > W - 25 || a[1] < 25 || a[1] > H - 25) continue;
      double nx = -(b[1] - a[1]), ny = b[0] - a[0], len = Math.hypot(nx, ny);
      if (len < 1e-6) continue;
      seen++;
      double at = peak(grey, a[0], a[1], nx / len, ny / len, 8);
      if (!Double.isNaN(at) && Math.abs(at) < 2.5) near++;
    }
    return seen < 60 ? 0 : near / (double) seen;
  }

  /** Is this the same view of the court, near enough? */
  boolean like(Pitch o) { return Math.abs(p[4] - o.p[4]) < .5 && Math.abs(p[5] - o.p[5]) < .6 && Math.abs(p[6] - o.p[6]) < .2 && Math.abs(p[1] - o.p[1]) < .012 && Math.abs(p[2] - o.p[2]) < .012; }

  /* ---------- finding the court ---------- */

  /** The court in a brightness picture of W by H, or null. Takes a second or two. */
  static Pitch find(byte[] grey) {
    boolean[] flat = new boolean[W * H], steep = new boolean[W * H];
    marks(grey, flat, steep);
    int[] df = far(flat), ds = far(steep);
    List<double[]> best = search(df, ds);
    Pitch top = null;
    for (double[] g : best) {
      Pitch q = tighten(grey, g);
      if (q != null && (top == null || q.share - q.off * 0.05 > top.share - top.off * 0.05)) top = q;
    }
    return top;
  }

  /** Thin bright marks: flat ones are brighter than above and below, steep ones brighter than left and right. */
  private static void marks(byte[] g, boolean[] flat, boolean[] steep) {
    for (int y = 9; y < H - 9; y++) for (int x = 9; x < W - 9; x++) {
      int i = y * W + x, v = g[i] & 255;
      int d = y > H * 5 / 8 ? 8 : 4, a = g[i - d * W] & 255, b = g[i + d * W] & 255, l = g[i - d] & 255, r = g[i + d] & 255;
      flat[i] = v - Math.max(a, b) > 9 && Math.abs(a - b) < 26;
      steep[i] = v - Math.max(l, r) > 9 && Math.abs(l - r) < 26;
    }
    calm(g, flat, steep);
  }

  /** Forgets marks in busy places, such as trees, fences and people. A court is smooth on both sides of its lines. */
  private static void calm(byte[] g, boolean[] flat, boolean[] steep) {
    int c = 16, w = W / c, h = H / c;
    int[] busy = new int[w * h];
    for (int y = 2; y < h * c - 2; y += 2) for (int x = 2; x < w * c - 2; x += 2) {
      int i = y * W + x, v = g[i] & 255;
      if (Math.abs(v - (g[i + 2] & 255)) + Math.abs(v - (g[i + 2 * W] & 255)) > 16) busy[y / c * w + x / c]++;
    }
    boolean[] bad = new boolean[w * h];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int sum = 0, n = 0;
      for (int b = Math.max(0, y - 1); b <= Math.min(h - 1, y + 1); b++) for (int a = Math.max(0, x - 1); a <= Math.min(w - 1, x + 1); a++) { sum += busy[b * w + a]; n += 64; }
      bad[y * w + x] = sum > n * .30;
    }
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if (bad[Math.min(h - 1, y / c) * w + x / c]) flat[y * W + x] = steep[y * W + x] = false;
  }

  private static final int CAP = 14;

  /** How far each spot is from the nearest mark, at half size, up to CAP. */
  private static int[] far(boolean[] m) {
    int w = W / 2, h = H / 2;
    int[] d = new int[w * h];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int i = 2 * y * W + 2 * x; d[y * w + x] = m[i] || m[i + 1] || m[i + W] || m[i + W + 1] ? 0 : CAP * 3; }
    for (int y = 1; y < h; y++) for (int x = 1; x < w - 1; x++) { int i = y * w + x; d[i] = Math.min(d[i], Math.min(Math.min(d[i - 1], d[i - w]) + 3, Math.min(d[i - w - 1], d[i - w + 1]) + 4)); }
    for (int y = h - 2; y >= 0; y--) for (int x = w - 2; x > 0; x--) { int i = y * w + x; d[i] = Math.min(d[i], Math.min(Math.min(d[i + 1], d[i + w]) + 3, Math.min(d[i + w + 1], d[i + w - 1]) + 4)); }
    return d;
  }

  private static List<double[]> search(int[] df, int[] ds) {
    // points on the near half, with which kind of mark they should be
    int per = 9, n = 7 * per;
    double[] px = new double[n], py = new double[n];
    for (int l = 0; l < 7; l++) for (int k = 0; k < per; k++) { double t = (k + .5) / per; px[l * per + k] = LINES[l][0] + (LINES[l][2] - LINES[l][0]) * t; py[l * per + k] = LINES[l][1] + (LINES[l][3] - LINES[l][1]) * t; }
    List<double[]> top = new ArrayList<>();
    double[] focal = {670, 770, 890, 1030, 1180}, high = {1.4, 1.8, 2.3, 2.9, 3.7, 4.7, 6}, back = {2.5, 4, 5.5, 7.2, 9.2, 12}, side = {-2.4, -1.2, 0, 1.2, 2.4};
    double[] out = new double[2];
    for (double f : focal) for (double h : high) for (double b : back) for (double x : side) {
      double cy = -BASE - b, down = Math.atan2(h, -SERVICE - cy), right = Math.atan2(-x, -SERVICE - cy);
      double bestHere = 1e9;
      double[] keep = null;
      for (int v = 180; v < 640; v += 14) {
        double tilt = down - Math.atan((v - H / 2.0) / f);
        if (tilt < -0.35 || tilt > 0.9) continue;
        for (int u = 300; u <= 980; u += 20) {
          double pan = right - Math.atan((u - W / 2.0) / f);
          Pitch q = new Pitch(new double[]{f, pan, tilt, 0, x, cy, h, 0, H / 2.0});
          int sum = 0, seen = 0;
          for (int i = 0; i < n; i++) {
            if (!q.project(px[i], py[i], 0, out) || out[0] < 6 || out[0] >= W - 6 || out[1] < 6 || out[1] >= H - 6) continue;
            seen++;
            int at = ((int) out[1] >> 1) * (W / 2) + ((int) out[0] >> 1);
            sum += Math.min(CAP * 3, (i / per < 2 ? df : ds)[at]);
            if (seen == 24 && sum > 24 * CAP * 2.4) break;
          }
          if (seen < 34) continue;
          double s = sum / (double) seen;
          if (s < bestHere) { bestHere = s; keep = new double[]{f, pan, tilt, 0, x, cy, h, 0, H / 2.0, s}; }
        }
      }
      if (keep != null) top.add(keep);
    }
    top.sort((a, b) -> Double.compare(a[9], b[9]));
    List<double[]> few = new ArrayList<>();
    for (double[] t : top) { few.add(java.util.Arrays.copyOf(t, 9)); if (few.size() == 36) break; }
    return few;
  }

  /** Moves the guess until its lines lie on the white lines. Null when too few of them fit. */
  private static Pitch tighten(byte[] g, double[] start) {
    double[] p = start;
    int per = 40;
    double[] a = new double[2], b = new double[2];
    Pitch q = null;
    for (int window : new int[]{22, 14, 9, 8, 8}) {
      q = new Pitch(p);
      List<double[]> hits = new ArrayList<>();
      int seen = 0;
      for (int l = 0; l < LINES.length; l++) for (int k = 0; k < per; k++) {
        double[] m = LINES[l];
        double t = (k + .5) / per, x = m[0] + (m[2] - m[0]) * t, y = m[1] + (m[3] - m[1]) * t;
        if (!q.project(x, y, 0, a) || !q.project(x + (m[2] - m[0]) * .002, y + (m[3] - m[1]) * .002, 0, b)) continue;
        double nx = -(b[1] - a[1]), ny = b[0] - a[0], len = Math.hypot(nx, ny);
        if (len < 1e-6 || a[0] < 25 || a[0] > W - 25 || a[1] < 25 || a[1] > H - 25) continue;
        nx /= len; ny /= len;
        if (l < 7) seen++;
        double at = peak(g, a[0], a[1], nx, ny, window);
        if (!Double.isNaN(at)) hits.add(new double[]{x, y, a[0] + nx * at, a[1] + ny * at, nx, ny, l < 7 ? 1 : 0, at});
      }
      if (hits.size() < 50) return null;
      int near = 0;
      double[] offs = new double[hits.size()];
      for (int i = 0; i < offs.length; i++) { offs[i] = Math.abs(hits.get(i)[7]); if (hits.get(i)[6] > 0 && offs[i] < 2) near++; }
      java.util.Arrays.sort(offs);
      q.share = near / (double) Math.max(1, seen);
      q.off = offs[offs.length / 2];
      if (window == 8 && q.off < 0.6 && q.share > .8) return good(q) ? q : null;
      double[] from = p;
      p = Lsq.fit(z -> {
        Pitch w = new Pitch(z);
        double[] r = new double[hits.size() + 5], o = new double[2];
        for (int i = 0; i < hits.size(); i++) { double[] h = hits.get(i); r[i] = w.project(h[0], h[1], 0, o) ? (o[0] - h[2]) * h[4] + (o[1] - h[3]) * h[5] : 50; }
        int n = hits.size(); // gentle pulls: a level phone, a straight lens, a centred picture
        r[n] = z[3] * 40; r[n + 1] = z[7] * 60; r[n + 2] = (z[8] - H / 2.0) * .08; r[n + 3] = Math.max(0, 1 - z[6]) * 50; r[n + 4] = (z[0] - from[0]) * .01;
        return r;
      }, p, STEP, 1.5, 12);
    }
    q = new Pitch(p);
    int near = 0, seen = 0, all = 0;
    double sum = 0;
    for (int l = 0; l < 7; l++) for (int k = 0; k < per; k++) {
      double[] m = LINES[l];
      double t = (k + .5) / per, x = m[0] + (m[2] - m[0]) * t, y = m[1] + (m[3] - m[1]) * t;
      if (!q.project(x, y, 0, a) || !q.project(x + (m[2] - m[0]) * .002, y + (m[3] - m[1]) * .002, 0, b) || a[0] < 25 || a[0] > W - 25 || a[1] < 25 || a[1] > H - 25) continue;
      double nx = -(b[1] - a[1]), ny = b[0] - a[0], len = Math.hypot(nx, ny);
      seen++;
      double at = peak(g, a[0], a[1], nx / len, ny / len, 8);
      if (Double.isNaN(at)) continue;
      all++;
      if (Math.abs(at) < 2) { near++; sum += Math.abs(at); }
    }
    q.share = near / (double) Math.max(1, seen);
    q.off = near == 0 ? 9 : sum / near;
    return good(q) && seen > 120 ? q : null;
  }

  private static boolean good(Pitch q) {
    double[] p = q.p;
    return q.share > .84 && q.off < 1 && p[6] > 1 && p[6] < 9 && p[5] < -BASE - 1 && p[5] > -BASE - 18 && Math.abs(p[4]) < 5 && p[0] > 520 && p[0] < 1700 && Math.abs(p[3]) < .14;
  }

  /** The middle of the bright line across this spot, in pixels along the way (nx, ny), or NaN. */
  private static double peak(byte[] g, double x, double y, double nx, double ny, int window) {
    int n = window * 2 + 1;
    double[] v = new double[n], s = new double[n];
    int best = 0;
    for (int i = 0; i < n; i++) { v[i] = s[i] = at(g, x + nx * (i - window), y + ny * (i - window)); if (v[i] > v[best]) best = i; }
    java.util.Arrays.sort(s);
    double base = s[n / 3], high = v[best] - base;
    if (high < 9 || best < 2 || best > n - 3) return Double.NaN;
    double sum = 0, w = 0;
    for (int i = best; i >= 0 && v[i] - base > high / 2; i--) { double k = v[i] - base - high / 2; sum += k * i; w += k; }
    for (int i = best + 1; i < n && v[i] - base > high / 2; i++) { double k = v[i] - base - high / 2; sum += k * i; w += k; }
    return sum / w - window;
  }

  private static double at(byte[] g, double x, double y) {
    int i = (int) x, j = (int) y;
    if (i < 0 || j < 0 || i >= W - 1 || j >= H - 1) return 0;
    double a = x - i, b = y - j;
    int k = j * W + i;
    return ((g[k] & 255) * (1 - a) + (g[k + 1] & 255) * a) * (1 - b) + ((g[k + W] & 255) * (1 - a) + (g[k + W + 1] & 255) * a) * b;
  }
}
