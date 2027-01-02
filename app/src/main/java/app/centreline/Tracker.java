package app.centreline;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.Image;
import android.os.SystemClock;
import android.util.Log;
import com.pedro.encoder.input.sources.video.Camera2Source;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Hands the camera's pictures to the ball tracker, one at a time, and stops when the phone is too hot or too slow for it. */
final class Tracker {
  private static final long NO_PICTURES = 15000, LOOK_AGAIN = 2500, STILL_THERE = 8000;

  private final BiConsumer<Ball.Landing, Pitch> landed;
  private final Ball ball = new Ball();
  private final byte[] still = new byte[Pitch.W * Pitch.H], line = new byte[Pitch.W * 2];
  private final List<Pitch> guesses = new ArrayList<>();
  private volatile boolean on, watching, gone, hot, slow, flip, finding;
  private volatile Pitch pitch, fresh;
  private volatile long last, looked;
  private volatile int moved;
  private volatile String wait = "";
  private volatile boolean usb;
  private long since;
  private int sensor = -1, count;
  private double cost;

  /** landed runs on the camera's thread. */
  Tracker(BiConsumer<Ball.Landing, Pitch> landed) { this.landed = landed; }

  /** off, looking (for the court), on, hot, slow, none (this phone can't do it), front, zoom or usb (the lines can't be measured). */
  String state() { return !on ? "off" : gone ? "none" : usb ? "usb" : !wait.isEmpty() ? wait : hot ? "hot" : slow ? "slow" : pitch == null ? "looking" : "on"; }

  void want(boolean yes) {
    if (yes == on) return;
    on = yes;
    slow = false;
    cost = 0;
    count = 0;
    forget();
  }

  /** The picture changed: another lens or another zoom. */
  void lens(boolean front, float zoom) {
    String w = front ? "front" : zoom > 1.35f || zoom < .75f ? "zoom" : "";
    wait = w;
    forget();
  }

  /** A USB camera films, and its pictures don't come this way. */
  void usb(boolean yes) { usb = yes; forget(); }

  private void forget() { pitch = null; synchronized (guesses) { guesses.clear(); } moved = 0; }

  /** Call every few seconds from the screen. Pictures are only asked for once the scorer wants this, because that restarts the camera for a moment. */
  void check(Camera2Source camera, Context c, int screen, boolean hot) {
    this.hot = hot;
    if (!on || gone) return;
    if (sensor < 0) sensor = sensor(c);
    boolean turned = (sensor - screen * 90 + 360) % 360 == 180;
    if (turned != flip) { flip = turned; forget(); }
    if (!watching) {
      if (!camera.isRunning()) return;
      watching = true;
      since = SystemClock.elapsedRealtime();
      try { camera.addImageListener(ImageFormat.YUV_420_888, 3, true, this::picture); }
      catch (RuntimeException e) { gone = true; }
    } else if (last == 0 && SystemClock.elapsedRealtime() - since > NO_PICTURES) { // filming matters more
      gone = true;
      try { camera.removeImageListener(); } catch (RuntimeException e) { /* nothing to drop */ }
    }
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

  private void picture(Image image) {
    long now = SystemClock.elapsedRealtime();
    last = now;
    if (!on || hot || slow || gone || !wait.isEmpty()) return;
    if (image.getWidth() != Pitch.W || image.getHeight() != Pitch.H) { gone = true; return; }
    try {
      byte[] to = ball.next();
      copy(image.getPlanes()[0], to);
      Pitch f = fresh;
      if (f != null) { fresh = null; ball.pitch(f); to = ball.next(); copy(image.getPlanes()[0], to); pitch = f; }
      if (now - looked > (pitch == null ? LOOK_AGAIN : STILL_THERE) && !finding) { looked = now; System.arraycopy(to, 0, still, 0, to.length); court(); }
      if (pitch == null) return;
      long start = System.nanoTime();
      Ball.Landing l = ball.look(image.getTimestamp() / 1e9);
      double ms = (System.nanoTime() - start) / 1e6;
      cost += (ms - cost) * .01;
      if (++count > 400 && cost > 30) { slow = true; return; } // the camera would skip pictures, and the numbers would be wrong
      if (l != null) landed.accept(l, pitch);
    } catch (RuntimeException e) { Log.w("Centreline", "Ball tracking skipped a picture", e); }
  }

  private void copy(Image.Plane p, byte[] to) {
    ByteBuffer b = p.getBuffer();
    int row = p.getRowStride(), step = p.getPixelStride(), w = Pitch.W, h = Pitch.H;
    for (int y = 0; y < h; y++) {
      int at = (flip ? h - 1 - y : y) * w;
      b.position(y * row);
      if (step == 1 && !flip) { b.get(to, at, w); continue; }
      int n = Math.min(line.length, (w - 1) * step + 1);
      b.get(line, 0, n);
      for (int x = 0; x < w; x++) to[at + (flip ? w - 1 - x : x)] = line[x * step];
    }
  }

  /** Finds the court, or checks that it is still where it was. On a thread of its own, because it can take seconds. */
  private void court() {
    finding = true;
    Thread t = new Thread(() -> {
      try {
        Pitch now = pitch;
        if (now != null) {
          if (now.still(still) > .5) moved = 0; else if (++moved >= 3) forget();
          return;
        }
        Pitch p = Pitch.find(still);
        if (p == null || !on) return;
        synchronized (guesses) {
          for (Pitch o : guesses) if (o.like(p)) { fresh = p.share > o.share ? p : o; guesses.clear(); return; }
          guesses.add(p);
          if (guesses.size() > 12) guesses.remove(0);
        }
      } catch (RuntimeException e) { Log.w("Centreline", "Court check failed", e); }
      finally { finding = false; }
    }, "court");
    t.setPriority(Thread.MIN_PRIORITY);
    t.setDaemon(true);
    t.start();
  }
}
