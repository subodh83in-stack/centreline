package app.centreline;

/** Small least-squares fits, for the camera's position and for ball flights. Plain Java. */
final class Lsq {
  interface Errors { double[] of(double[] p); }

  private Lsq() { }

  /** Levenberg-Marquardt with numeric slopes. Errors beyond soft count less. step is the size of a small change per number. */
  static double[] fit(Errors e, double[] start, double[] step, double soft, int rounds) {
    int n = start.length;
    double[] p = start.clone(), r = e.of(p);
    double cost = cost(r, soft), damp = 1e-3;
    for (int round = 0; round < rounds; round++) {
      int m = r.length;
      double[][] j = new double[n][];
      for (int k = 0; k < n; k++) {
        double[] q = p.clone();
        q[k] += step[k];
        double[] s = e.of(q);
        for (int i = 0; i < m; i++) s[i] = (s[i] - r[i]) / step[k];
        j[k] = s;
      }
      double[][] a = new double[n][n];
      double[] b = new double[n];
      for (int i = 0; i < m; i++) {
        double w = Math.abs(r[i]) <= soft ? 1 : soft / Math.abs(r[i]);
        for (int k = 0; k < n; k++) { b[k] -= w * j[k][i] * r[i]; for (int l = 0; l <= k; l++) a[k][l] += w * j[k][i] * j[l][i]; }
      }
      for (int k = 0; k < n; k++) for (int l = 0; l < k; l++) a[l][k] = a[k][l];
      boolean better = false;
      double drop = 0;
      for (int tries = 0; tries < 6 && !better; tries++) {
        double[][] c = new double[n][];
        for (int k = 0; k < n; k++) { c[k] = a[k].clone(); c[k][k] += damp * a[k][k] + 1e-12; }
        double[] d = solve(c, b.clone());
        if (d == null) { damp *= 10; continue; }
        double[] q = p.clone();
        for (int k = 0; k < n; k++) q[k] += d[k];
        double[] s = e.of(q);
        double now = cost(s, soft);
        if (now < cost) { better = true; drop = cost - now; p = q; r = s; cost = now; damp = Math.max(1e-7, damp / 5); } else damp *= 6;
      }
      if (!better || drop < 1e-5 * (cost + 1e-9)) break;
    }
    return p;
  }

  private static double cost(double[] r, double soft) {
    double c = 0;
    for (double v : r) { double a = Math.abs(v); c += Double.isNaN(v) ? 1e12 : a <= soft ? a * a / 2 : soft * (a - soft / 2); }
    return c;
  }

  private static double[] solve(double[][] a, double[] b) {
    int n = b.length;
    for (int i = 0; i < n; i++) {
      int best = i;
      for (int k = i + 1; k < n; k++) if (Math.abs(a[k][i]) > Math.abs(a[best][i])) best = k;
      if (Math.abs(a[best][i]) < 1e-14) return null;
      double[] t = a[i]; a[i] = a[best]; a[best] = t;
      double u = b[i]; b[i] = b[best]; b[best] = u;
      for (int k = i + 1; k < n; k++) {
        double f = a[k][i] / a[i][i];
        for (int l = i; l < n; l++) a[k][l] -= f * a[i][l];
        b[k] -= f * b[i];
      }
    }
    for (int i = n - 1; i >= 0; i--) { for (int l = i + 1; l < n; l++) b[i] -= a[i][l] * b[l]; b[i] /= a[i][i]; }
    return b;
  }
}
