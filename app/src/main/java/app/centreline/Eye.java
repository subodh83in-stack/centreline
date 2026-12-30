package app.centreline;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.Image;
import android.os.SystemClock;
import com.pedro.encoder.input.sources.video.Camera2Source;
import java.nio.ByteBuffer;

/** Looks at one camera picture a second and says whether the court is in view. The pictures never leave this phone. */
final class Eye {
  private static final int BLUR_W = 16, BLUR_H = 9;
  private static final long STALE = 5000;

  private final Runnable changed;
  private final Court court = new Court();
  private final int[] grey = new int[Court.W * Court.H];
  private boolean watching, gone;
  private int sensor = -1;
  private long since;
  private volatile boolean found, flip;
  private volatile long last;
  private volatile Bitmap blur;

  /** changed runs on the camera's own thread, about once a second. */
  Eye(Runnable changed) { this.changed = changed; }

  /** Call once the camera is running. The camera keeps sending pictures here when it restarts. */
  void watch(Camera2Source camera) {
    if (watching) return;
    watching = true;
    since = SystemClock.elapsedRealtime();
    try { camera.addImageListener(ImageFormat.YUV_420_888, 2, true, this::picture); }
    catch (RuntimeException e) { /* no pictures, so the court is never found and the scoring phone has to show the video */ }
  }

  /** Filming matters more than this check. If a phone can't do both, the check is dropped and the video stays blurred until the scoring phone shows it. */
  void check(Camera2Source camera) {
    if (!watching || gone || last != 0 || SystemClock.elapsedRealtime() - since < 15000) return;
    gone = true;
    try { camera.removeImageListener(); } catch (RuntimeException e) { /* nothing to drop */ }
  }

  /** The screen can be either way round, and the pictures come straight from the camera, so they may be upside down. */
  void turned(Context c, int screen) {
    if (sensor < 0) sensor = sensor(c);
    flip = (sensor - screen * 90 + 360) % 360 == 180;
  }

  private static int sensor(Context c) {
    try {
      CameraManager m = c.getSystemService(CameraManager.class);
      for (String id : m.getCameraIdList()) {
        CameraCharacteristics k = m.getCameraCharacteristics(id);
        Integer way = k.get(CameraCharacteristics.LENS_FACING), angle = k.get(CameraCharacteristics.SENSOR_ORIENTATION);
        if (way != null && angle != null && way == CameraCharacteristics.LENS_FACING_BACK) return angle;
      }
    } catch (Exception e) { /* nearly every phone has 90 */ }
    return 90;
  }

  boolean found() { return found && SystemClock.elapsedRealtime() - last < STALE; }

  /** The picture as a few big soft patches of colour, or null before the first one. */
  Bitmap blur() { return blur; }

  private void picture(Image image) {
    long now = SystemClock.elapsedRealtime();
    if (now - last < 950) return;
    try {
      int w = image.getWidth(), h = image.getHeight();
      Image.Plane[] p = image.getPlanes();
      boolean over = flip;
      shrink(p[0].getBuffer(), p[0].getRowStride(), p[0].getPixelStride(), w, h, over, grey, Court.W, Court.H);
      int n = BLUR_W * BLUR_H;
      int[] y = new int[n], u = new int[n], v = new int[n], rgb = new int[n];
      shrink(p[0].getBuffer(), p[0].getRowStride(), p[0].getPixelStride(), w, h, over, y, BLUR_W, BLUR_H);
      shrink(p[1].getBuffer(), p[1].getRowStride(), p[1].getPixelStride(), w / 2, h / 2, over, u, BLUR_W, BLUR_H);
      shrink(p[2].getBuffer(), p[2].getRowStride(), p[2].getPixelStride(), w / 2, h / 2, over, v, BLUR_W, BLUR_H);
      for (int i = 0; i < n; i++) rgb[i] = colour(y[i], u[i], v[i]);
      blur = Bitmap.createBitmap(rgb, BLUR_W, BLUR_H, Bitmap.Config.ARGB_8888);
      found = court.look(grey);
      last = now;
    } catch (RuntimeException e) { return; } // the camera closed in the middle of a picture
    changed.run();
  }

  /** Averages up to 6 by 6 points per patch, from the middle 16:9 part of the picture. */
  static void shrink(ByteBuffer b, int row, int pixel, int w, int h, boolean flip, int[] out, int ow, int oh) {
    int cw = Math.min(w, h * 16 / 9), ch = Math.min(h, w * 9 / 16), left = (w - cw) / 2, top = (h - ch) / 2;
    int nx = Math.max(1, Math.min(6, cw / ow)), ny = Math.max(1, Math.min(6, ch / oh));
    for (int y = 0; y < oh; y++) for (int x = 0; x < ow; x++) {
      int sum = 0;
      for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
        int px = left + (x * nx + i) * cw / (ow * nx), py = top + (y * ny + j) * ch / (oh * ny);
        sum += b.get(py * row + px * pixel) & 0xFF;
      }
      out[flip ? out.length - 1 - (y * ow + x) : y * ow + x] = sum / (nx * ny);
    }
  }

  static int colour(int y, int u, int v) {
    float d = u - 128, e = v - 128;
    return 0xFF000000 | clip(y + 1.402f * e) << 16 | clip(y - 0.344f * d - 0.714f * e) << 8 | clip(y + 1.772f * d);
  }

  private static int clip(float v) { return Math.max(0, Math.min(255, Math.round(v))); }
}
