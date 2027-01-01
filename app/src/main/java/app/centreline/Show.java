package app.centreline;

import android.opengl.GLES20;
import android.os.SystemClock;

/**
 * The match stats on the picture. They open and close softly, two lights drift over them in opposite directions,
 * and the sign in the corner turns over now and then. All of it is worked out as each frame is drawn, so nothing is painted again.
 */
final class Show extends Layer {
  private static final float OPEN = 500, CLOSE = 1000, FIRST = 4000, TURN = 600, READ = 3000, AGAIN = 8000;
  private volatile boolean on, lit = true;
  private volatile long since = -10000;
  private volatile float from;
  private volatile float[] shape = {0, 1280, 0, 0, 0, 0};
  private final int[] now = new int[1];
  private int program, uLit, uLights, uEdge, uFaces, uFlip;

  Show() { super(R.raw.show); setAlpha(0f); setScale(100f, 100f); setPosition(0f, 0f); }

  /** left and right edge of the stats, then the top and bottom of the photos beside them. */
  void shape(float[] s) { shape = s; }

  void on(boolean yes) {
    if (yes == on) return;
    from = level();
    since = SystemClock.elapsedRealtime();
    on = yes;
  }

  void lights(boolean yes) { lit = yes; }

  private float level() {
    float gone = SystemClock.elapsedRealtime() - since, v = on ? from + gone / OPEN : from - gone / CLOSE;
    return Math.max(0, Math.min(1, v));
  }

  static float smooth(float v) { return v * v * (3 - 2 * v); }

  /** Back and forth between two edges, a little softer where it turns. */
  static float drift(double t, double period, double phase, double lo, double hi) {
    double u = Math.abs(((t / period + phase) % 1) * 2 - 1);
    return (float) (lo + (hi - lo) * (.5 - .5 * Math.sin(Math.PI * (.5 - u) * .92) / Math.sin(Math.PI * .46)));
  }

  /** How far the sign has turned, in degrees: 0 is the name, 180 is the message. */
  static float turned(float ms) {
    float t = ms % AGAIN;
    if (t < FIRST) return 0;
    if (t < FIRST + TURN) return 180 * smooth((t - FIRST) / TURN);
    if (t < FIRST + TURN + READ) return 180;
    return 180 + 180 * smooth(Math.min(1, (t - FIRST - TURN - READ) / (AGAIN - FIRST - TURN - READ)));
  }

  private long began;

  @Override public void drawFilter() {
    float level = level();
    setAlpha(smooth(level));
    super.drawFilter();
    GLES20.glGetIntegerv(GLES20.GL_CURRENT_PROGRAM, now, 0);
    if (now[0] != program) {
      program = now[0];
      uLit = GLES20.glGetUniformLocation(program, "uLit");
      uLights = GLES20.glGetUniformLocation(program, "uLights");
      uEdge = GLES20.glGetUniformLocation(program, "uEdge");
      uFaces = GLES20.glGetUniformLocation(program, "uFaces");
      uFlip = GLES20.glGetUniformLocation(program, "uFlip");
    }
    if (level <= 0) began = SystemClock.elapsedRealtime();
    float ms = SystemClock.elapsedRealtime() - began;
    double t = ms / 1000.0;
    float[] s = shape;
    boolean photos = s[3] > s[2];
    double left = photos ? 110 : s[0] + 90, right = photos ? 1170 : s[1] - 90;
    GLES20.glUniform1f(uLit, lit ? 1 : 0);
    GLES20.glUniform4f(uLights, drift(t, 8.8, .5, left, right), drift(t, 6.3, .2, 105, 455), drift(t, 8.8, 0, left, right), drift(t, 6.3, .7, 105, 455));
    GLES20.glUniform2f(uEdge, s[0], s[1]);
    GLES20.glUniform4f(uFaces, s[2], s[3], s[4], s[5]);
    double a = Math.toRadians(turned(ms));
    float open = (float) Math.cos(a), tilt = (float) Math.sin(a);
    GLES20.glUniform3f(uFlip, Math.abs(open), open >= 0 ? tilt : -tilt, open >= 0 ? 0 : 1);
  }
}
