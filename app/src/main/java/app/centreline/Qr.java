package app.centreline;

import java.nio.charset.StandardCharsets;

/** Makes the QR codes an iPhone's camera reads. Medium error correction, up to 180 bytes. Plain Java. */
final class Qr {
  /** Per version: check bytes per block, blocks, data bytes per block, longer blocks (one data byte more). */
  private static final int[][] SIZE = {null, {10, 1, 16, 0}, {16, 1, 28, 0}, {26, 1, 44, 0}, {18, 2, 32, 0}, {24, 2, 43, 0}, {16, 4, 27, 0}, {18, 4, 31, 0}, {22, 2, 38, 2}, {22, 3, 36, 2}};
  private static final int[][] MARKS = {null, {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}, {6, 22, 38}, {6, 24, 42}, {6, 26, 46}};

  private final int n;
  private final boolean[][] dark, fixed;

  private Qr(int n) { this.n = n; dark = new boolean[n][n]; fixed = new boolean[n][n]; }

  /** Rows of squares, true for dark, without the white edge a reader needs around it. */
  static boolean[][] of(String text) {
    byte[] b = text.getBytes(StandardCharsets.UTF_8);
    for (int v = 1; v < SIZE.length; v++) {
      int[] s = SIZE[v];
      int room = s[1] * s[2] + s[3] * (s[2] + 1);
      if (b.length + 2 > room) continue;
      byte[] all = weave(fill(b, room), s);
      Qr best = null;
      int least = Integer.MAX_VALUE;
      for (int mask = 0; mask < 8; mask++) {
        Qr q = new Qr(17 + 4 * v);
        q.frame(v, mask);
        q.pour(all, mask);
        int p = q.penalty();
        if (p < least) { least = p; best = q; }
      }
      return best.dark;
    }
    throw new IllegalArgumentException("Too long for a QR code");
  }

  private static byte[] fill(byte[] b, int room) {
    byte[] d = new byte[room];
    d[0] = (byte) (0x40 | b.length >> 4);
    d[1] = (byte) (b.length << 4);
    for (int i = 0; i < b.length; i++) { d[i + 1] |= (byte) ((b[i] & 255) >> 4); d[i + 2] = (byte) (b[i] << 4); }
    for (int i = b.length + 2, k = 0; i < room; i++, k++) d[i] = (byte) (k % 2 == 0 ? 0xEC : 0x11);
    return d;
  }

  private static int times(int a, int b) {
    int r = 0;
    for (int i = 7; i >= 0; i--) { r = r << 1 ^ (r >> 7) * 0x11D; if ((b >> i & 1) != 0) r ^= a; }
    return r;
  }

  private static byte[] check(byte[] data, int count) {
    int[] g = new int[count];
    g[count - 1] = 1;
    int root = 1;
    for (int i = 0; i < count; i++) {
      for (int j = 0; j < count; j++) { g[j] = times(g[j], root); if (j + 1 < count) g[j] ^= g[j + 1]; }
      root = times(root, 2);
    }
    byte[] r = new byte[count];
    for (byte b : data) {
      int f = (b ^ r[0]) & 255;
      System.arraycopy(r, 1, r, 0, count - 1);
      r[count - 1] = 0;
      for (int i = 0; i < count; i++) r[i] ^= (byte) times(g[i], f);
    }
    return r;
  }

  private static byte[] weave(byte[] data, int[] s) {
    int blocks = s[1] + s[3], at = 0, out = 0;
    byte[][] d = new byte[blocks][], c = new byte[blocks][];
    for (int i = 0; i < blocks; i++) {
      d[i] = java.util.Arrays.copyOfRange(data, at, at += s[2] + (i >= s[1] ? 1 : 0));
      c[i] = check(d[i], s[0]);
    }
    byte[] all = new byte[data.length + blocks * s[0]];
    for (int k = 0; k <= s[2]; k++) for (byte[] x : d) if (k < x.length) all[out++] = x[k];
    for (int k = 0; k < s[0]; k++) for (byte[] x : c) all[out++] = x[k];
    return all;
  }

  private void set(int x, int y, boolean on) { if (x >= 0 && y >= 0 && x < n && y < n) { dark[y][x] = on; fixed[y][x] = true; } }

  private void frame(int v, int mask) {
    for (int i = 0; i < n; i++) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0); }
    int[] m = MARKS[v];
    for (int a = 0; a < m.length; a++) for (int b = 0; b < m.length; b++) {
      if (a == 0 && b == 0 || a == 0 && b == m.length - 1 || a == m.length - 1 && b == 0) continue;
      for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) set(m[a] + x, m[b] + y, Math.max(Math.abs(x), Math.abs(y)) != 1);
    }
    for (int[] c : new int[][]{{3, 3}, {n - 4, 3}, {3, n - 4}}) for (int y = -4; y <= 4; y++) for (int x = -4; x <= 4; x++) { int r = Math.max(Math.abs(x), Math.abs(y)); set(c[0] + x, c[1] + y, r != 2 && r != 4); }
    int rest = mask; // medium correction is 00, so only the mask is written
    for (int i = 0; i < 10; i++) rest = rest << 1 ^ (rest >> 9) * 0x537;
    int f = (mask << 10 | rest) ^ 0x5412;
    for (int i = 0; i < 15; i++) {
      boolean on = (f >> i & 1) != 0;
      if (i < 6) set(8, i, on); else if (i < 8) set(8, i + 1, on); else if (i == 8) set(7, 8, on); else set(14 - i, 8, on);
      if (i < 8) set(n - 1 - i, 8, on); else set(8, n - 15 + i, on);
    }
    set(8, n - 8, true);
    if (v < 7) return;
    int r = v;
    for (int i = 0; i < 12; i++) r = r << 1 ^ (r >> 11) * 0x1F25;
    int bits = v << 12 | r;
    for (int i = 0; i < 18; i++) { boolean on = (bits >> i & 1) != 0; int a = n - 11 + i % 3, b = i / 3; set(a, b, on); set(b, a, on); }
  }

  private static boolean flips(int mask, int x, int y) {
    switch (mask) {
      case 0: return (x + y) % 2 == 0;
      case 1: return y % 2 == 0;
      case 2: return x % 3 == 0;
      case 3: return (x + y) % 3 == 0;
      case 4: return (x / 3 + y / 2) % 2 == 0;
      case 5: return x * y % 2 + x * y % 3 == 0;
      case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
      default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
    }
  }

  private void pour(byte[] all, int mask) {
    int i = 0;
    for (int right = n - 1; right >= 1; right -= 2) {
      if (right == 6) right = 5;
      for (int k = 0; k < n; k++) for (int j = 0; j < 2; j++) {
        int x = right - j, y = (right + 1 & 2) == 0 ? n - 1 - k : k;
        if (fixed[y][x]) continue;
        boolean on = i < all.length * 8 && (all[i >> 3] >> 7 - (i & 7) & 1) != 0;
        i++;
        dark[y][x] = on ^ flips(mask, x, y);
      }
    }
  }

  private int penalty() {
    int p = 0, total = 0;
    for (int a = 0; a < n; a++) for (int way = 0; way < 2; way++) {
      int run = 0, bits = 0;
      boolean was = false;
      for (int b = 0; b < n; b++) {
        boolean on = way == 0 ? dark[a][b] : dark[b][a];
        if (way == 0 && on) total++;
        run = b > 0 && on == was ? run + 1 : 1;
        if (run == 5) p += 3; else if (run > 5) p++;
        was = on;
        bits = (bits << 1 | (on ? 1 : 0)) & 0x7FF;
        if (b >= 10 && (bits == 0x5D0 || bits == 0x05D)) p += 40;
      }
    }
    for (int y = 1; y < n; y++) for (int x = 1; x < n; x++) if (dark[y][x] == dark[y - 1][x] && dark[y][x] == dark[y][x - 1] && dark[y][x] == dark[y - 1][x - 1]) p += 3;
    return p + Math.abs(total * 20 - n * n * 10) / (n * n) * 10;
  }
}
