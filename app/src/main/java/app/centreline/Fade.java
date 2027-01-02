package app.centreline;

import android.os.SystemClock;

/** A layer over the whole picture that comes on and goes away softly. */
class Fade extends Layer {
  private static final float OPEN = 500, CLOSE = 1000;
  private volatile boolean on;
  private volatile long since = -10000;
  private volatile float from;
  protected float level;

  Fade(int shader) { super(shader); setAlpha(0f); setScale(100f, 100f); setPosition(0f, 0f); }

  void on(boolean yes) {
    if (yes == on) return;
    from = level();
    since = SystemClock.elapsedRealtime();
    on = yes;
  }

  private float level() {
    float gone = SystemClock.elapsedRealtime() - since, v = on ? from + gone / OPEN : from - gone / CLOSE;
    return Math.max(0, Math.min(1, v));
  }

  static float smooth(float v) { return v * v * (3 - 2 * v); }

  @Override public void drawFilter() {
    level = level();
    setAlpha(smooth(level));
    super.drawFilter();
  }
}
