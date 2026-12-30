package app.centreline;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides whether the camera is looking at a tennis court, from behind the baseline. Plain Java, nothing leaves the phone.
 * It looks for the net and court lines: at least two long level white lines, between two sidelines that lean towards each other,
 * with a plain court surface in between.
 */
final class Court {
  static final int W = 320, H = 180;
  private static final int GRID_W = 32, GRID_H = 18;

  /* ---------- one picture ---------- */

  private static final class Level { float y, slope; int from, to; float at(float x) { return y + slope * (x - W / 2f); } }

  private static final class Side { float x, lean; int top, bottom; float at(float y) { return x + lean * (y - H / 2f); } }

  /** grey is W by H brightness values, row by row. */
  static boolean sees(int[] grey) {
    int light = 0;
    for (int v : grey) light += v;
    light /= grey.length;
    if (light < 12) return false; // too dark to tell
    int step = Math.max(6, light / 14), rough = Math.max(9, light / 9);
    boolean[] flat = new boolean[W * H], steep = new boolean[W * H];
    for (int y = 6; y < H - 6; y++) for (int x = 7; x < W - 7; x++) {
      int i = y * W + x, v = grey[i];
      flat[i] = v - Math.max(grey[i - 5 * W], grey[i + 5 * W]) > step;
      steep[i] = v - Math.max(grey[i - 6], grey[i + 6]) > step;
    }
    List<Level> levels = levels(flat);
    if (levels.size() < 2) return false;
    List<Side> left = sides(steep, -1), right = sides(steep, 1);
    List<Side> all = new ArrayList<>(left);
    all.addAll(right);
    for (Side a : left) for (Side b : right) if (court(grey, steep, levels, a, b, rough) && !tiles(all, levels, a, b)) return true;
    return false;
  }

  private static List<Level> levels(boolean[] on) {
    List<Level> all = new ArrayList<>();
    for (int y0 = 8; y0 < H - 8; y0++) {
      Level best = null;
      for (int s = -12; s <= 12; s++) {
        float slope = s / 80f;
        int from = -1, last = -99, hits = 0, bf = 0, bt = 0;
        for (int x = 7; x < W - 7; x++) {
          int y = Math.round(y0 + slope * (x - W / 2f));
          if (y < 7 || y >= H - 7) continue;
          int i = y * W + x;
          if (!on[i] && !on[i - W] && !on[i + W]) continue;
          if (x - last > 12) { from = x; hits = 0; }
          last = x;
          hits++;
          if (hits > (x - from + 1) * 0.72f && x - from > bt - bf) { bf = from; bt = x; }
        }
        if (bt - bf >= W * 0.24f && (best == null || bt - bf > best.to - best.from)) { best = new Level(); best.y = y0; best.slope = slope; best.from = bf; best.to = bt; }
      }
      if (best == null) continue;
      float mid = best.at((best.from + best.to) / 2f);
      boolean near = false;
      for (int k = 0; k < all.size(); k++) {
        Level l = all.get(k);
        if (Math.abs(l.at((best.from + best.to) / 2f) - mid) > 7) continue;
        near = true;
        if (best.to - best.from > l.to - l.from) all.set(k, best);
        break;
      }
      if (!near) all.add(best);
    }
    return all;
  }

  private static List<Side> sides(boolean[] on, int way) {
    List<Side> all = new ArrayList<>();
    for (int k = 2; k <= 40; k++) {
      float lean = way * k / 10f;
      for (int x0 = -220; x0 < W + 220; x0 += 2) {
        int from = -1, last = -99, hits = 0, bf = 0, bt = 0;
        for (int y = 7; y < H - 7; y++) {
          int x = Math.round(x0 + lean * (y - H / 2f));
          if (x < 8 || x >= W - 8) continue;
          int i = y * W + x;
          if (!on[i] && !on[i - 1] && !on[i + 1]) continue;
          if (y - last > 5) { from = y; hits = 0; }
          last = y;
          hits++;
          if (hits > (y - from + 1) * 0.72f && y - from > bt - bf) { bf = from; bt = y; }
        }
        // long enough along the line itself, however flat it lies
        if ((bt - bf) * Math.sqrt(1 + lean * lean) < H * 0.24f || bt - bf < H * 0.1f) continue;
        Side s = new Side();
        s.x = x0; s.lean = lean; s.top = bf; s.bottom = bt;
        float mid = (bf + bt) / 2f;
        boolean near = false;
        for (int q = 0; q < all.size(); q++) {
          Side o = all.get(q);
          if (Math.abs(o.at(mid) - s.at(mid)) > 9 || Math.abs(o.lean - lean) > 0.5f) continue;
          near = true;
          if (bt - bf > o.bottom - o.top) all.set(q, s);
          break;
        }
        if (!near) all.add(s);
      }
    }
    all.sort((p, q) -> (q.bottom - q.top) - (p.bottom - p.top));
    return all.size() > 24 ? new ArrayList<>(all.subList(0, 24)) : all;
  }

  private static boolean court(int[] grey, boolean[] steep, List<Level> levels, Side a, Side b, int step) {
    float spread = b.lean - a.lean;
    if (spread < 0.7f) return false;
    float meetY = H / 2f - (b.x - a.x) / spread, meetX = a.at(meetY); // where the sidelines meet, far away
    if (meetY > Math.min(a.top, b.top) + 2 || meetX < W * 0.08f || meetX > W * 0.92f || meetY < -H * 0.8f) return false;
    List<Float> across = new ArrayList<>();
    for (Level l : levels) {
      float y = l.at(meetX);
      if (y < meetY + 5) continue;
      float x1 = Math.max(4, a.at(y)), x2 = Math.min(W - 4, b.at(y));
      if (x2 - x1 < W * 0.12f) continue;
      float shared = Math.min(l.to, x2) - Math.max(l.from, x1);
      if (shared < (x2 - x1) * 0.6f) continue;
      across.add(y);
    }
    if (across.size() < 2 || across.size() > 6) return false; // more than a court has: tiles or a fence
    float top = H, bottom = 0;
    for (float y : across) { top = Math.min(top, y); bottom = Math.max(bottom, y); }
    if (bottom - top < H * 0.07f || top > H * 0.8f) return false;
    // each sideline has to run through the part between the lines
    for (Side s : new Side[]{a, b}) if (Math.min(s.bottom, bottom + 4) - Math.max(s.top, top - 4) < Math.min(bottom - top, H * 0.2f) * 0.45f) return false;
    // tiles have many lines running away from the camera, a court has at most the sidelines and the centre line
    int rows = 0, crowded = 0;
    for (int y = Math.max(8, (int) top + 4); y < Math.min(H - 8, bottom - 3); y += 3) {
      int lines = 0, last = -9;
      for (int x = Math.max(8, (int) a.at(y) - 3); x < Math.min(W - 8, b.at(y) + 3); x++) if (steep[y * W + x]) { if (x - last > 3) lines++; last = x; }
      rows++;
      if (lines > 7) crowded++;
    }
    if (rows == 0 || crowded > rows * 0.5f) return false;
    return plain(grey, a, b, top, bottom, step);
  }

  /** Floor tiles have far more lines running to the same distant point, and more across, than one or two courts. */
  private static boolean tiles(List<Side> all, List<Level> levels, Side a, Side b) {
    float meetY = H / 2f - (b.x - a.x) / (b.lean - a.lean), meetX = a.at(meetY);
    int away = 0, across = 0;
    for (Side s : all) if (Math.abs(s.at(meetY) - meetX) < 10 + 2 * Math.abs(s.lean)) away++;
    for (Level l : levels) if (l.at(meetX) > meetY + 5) across++;
    return away > 10 || away > 7 && across > 3 || across > 7;
  }

  /** A court is mostly one smooth colour between its lines. Rooms, fabric and crowds are not. */
  private static boolean plain(int[] grey, Side a, Side b, float top, float bottom, int step) {
    int n = 0, busy = 0;
    long sum = 0, square = 0;
    for (int y = Math.max(3, (int) top + 3); y < Math.min(H - 3, bottom - 2); y++)
      for (int x = Math.max(3, (int) a.at(y) + 5); x < Math.min(W - 3, b.at(y) - 5); x += 2) {
        int i = y * W + x, v = grey[i];
        n++;
        sum += v;
        square += (long) v * v;
        if (Math.abs(grey[i - 2] - grey[i + 2]) + Math.abs(grey[i - 2 * W] - grey[i + 2 * W]) > step) busy++;
      }
    if (n < 60) return false;
    double mean = (double) sum / n, spread = Math.sqrt(Math.max(0, (double) square / n - mean * mean));
    return busy < n * 0.6 && spread < Math.max(16, mean * 0.42) && (double) busy / n + spread / mean < 0.75;
  }

  /* ---------- over time ---------- */

  private int run, away, back;
  private float[] seen;
  private boolean open;

  /** Call about once a second. True while it is safe to show the picture. */
  synchronized boolean look(int[] grey) {
    boolean now = sees(grey);
    float[] small = small(grey);
    float same = seen == null ? 0 : alike(small, seen);
    run = now ? Math.min(6, run + 2) : Math.max(0, run - 1);
    back = same > 0.88f ? back + 1 : 0;
    if (now && (open || run >= 5)) {
      open = true;
      away = 0;
      seen = small;
    } else if (open) {
      // Players, shadows and dusk can hide the lines. The picture only closes when the camera itself has moved or is blocked.
      if (same > 0.7f) { away = 0; for (int i = 0; i < small.length; i++) seen[i] += (small[i] - seen[i]) * 0.05f; }
      else if ((away += same < 0.4f ? 2 : 1) >= 4) { open = false; run = 0; }
    } else if (back >= 3) { open = true; away = 0; } // somebody stood in front of the camera and left again
    return open;
  }

  static float[] small(int[] grey) {
    float[] s = new float[GRID_W * GRID_H];
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) s[y * GRID_H / H * GRID_W + x * GRID_W / W] += grey[y * W + x] / 100f;
    return s;
  }

  /** 1 for the same view, near 0 for a different one. Overall brightness makes no difference. */
  static float alike(float[] a, float[] b) {
    double ma = 0, mb = 0, ab = 0, aa = 0, bb = 0;
    for (int i = 0; i < a.length; i++) { ma += a[i]; mb += b[i]; }
    ma /= a.length;
    mb /= b.length;
    for (int i = 0; i < a.length; i++) { double p = a[i] - ma, q = b[i] - mb; ab += p * q; aa += p * p; bb += q * q; }
    return aa < 1 || bb < 1 ? 0 : (float) (ab / Math.sqrt(aa * bb));
  }
}
