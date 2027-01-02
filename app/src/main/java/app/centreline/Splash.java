package app.centreline;

import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.os.SystemClock;

/** The mark where a ball lands, as if painted on the court: it pops up, rings run out from it and it fades. Green is in, red is out. */
final class Splash extends Layer {
  static final float LASTS = 1100;
  private volatile long since = -10000;
  private volatile float[] place = {0, 0, 1, 1};
  private volatile boolean in = true;
  private final int[] now = new int[1];
  private int program, uPlace, uAge, uColor;

  Splash() {
    super(R.raw.splash);
    setImage(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888));
    setScale(100f, 100f);
    setPosition(0f, 0f);
  }

  /** The middle and the half width and height on a picture of 1280 by 720. */
  void land(float x, float y, float wide, float tall, boolean in) {
    place = new float[]{x, y, wide, tall};
    this.in = in;
    since = SystemClock.elapsedRealtime();
  }

  void clear() { since = -10000; }

  @Override public void drawFilter() {
    super.drawFilter();
    GLES20.glGetIntegerv(GLES20.GL_CURRENT_PROGRAM, now, 0);
    if (now[0] != program) {
      program = now[0];
      uPlace = GLES20.glGetUniformLocation(program, "uPlace");
      uAge = GLES20.glGetUniformLocation(program, "uAge");
      uColor = GLES20.glGetUniformLocation(program, "uColor");
    }
    float[] p = place;
    GLES20.glUniform4f(uPlace, p[0], p[1], p[2], p[3]);
    GLES20.glUniform1f(uAge, (SystemClock.elapsedRealtime() - since) / LASTS);
    if (in) GLES20.glUniform3f(uColor, .22f, 1f, .08f); else GLES20.glUniform3f(uColor, 1f, .13f, .16f);
  }
}
