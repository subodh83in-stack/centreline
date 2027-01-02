package app.centreline;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import com.herohan.uvcapp.CameraException;
import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.pedro.encoder.input.sources.OrientationConfig;
import com.pedro.encoder.input.sources.OrientationForced;
import com.pedro.encoder.input.sources.video.VideoSource;
import com.serenegiant.usb.Size;
import com.serenegiant.usb.UVCCamera;
import java.util.List;

/** A camera plugged into this phone's USB socket. lost is called on the main thread when it can't be used or is unplugged. */
final class Usb extends VideoSource {
  private final Context context;
  private final Runnable changed;
  private final java.util.function.Consumer<String> lost;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private ICameraHelper helper;
  private Surface surface;
  private boolean running, live, asked;

  Usb(Context c, Runnable changed, java.util.function.Consumer<String> lost) { context = c; this.changed = changed; this.lost = lost; }

  /** The first thing on the USB socket that films, or null. */
  static UsbDevice find(Context c) {
    UsbManager m = c.getSystemService(UsbManager.class);
    if (m == null) return null;
    for (UsbDevice d : m.getDeviceList().values()) if (films(d)) return d;
    return null;
  }

  private static boolean films(UsbDevice d) {
    if (d.getDeviceClass() == UsbConstants.USB_CLASS_VIDEO) return true;
    for (int i = 0; i < d.getInterfaceCount(); i++) if (d.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_VIDEO) return true;
    return false;
  }

  /** True once pictures can arrive. */
  boolean live() { return live; }

  @Override protected boolean create(int width, int height, int fps, int rotation) { return true; }

  @Override public void start(SurfaceTexture to) {
    setSurfaceTexture(to);
    if (running) return;
    running = true;
    live = asked = false;
    to.setDefaultBufferSize(getWidth(), getHeight());
    surface = new Surface(to);
    helper = new CameraHelper();
    helper.setStateCallback(new Watcher(helper));
    ui.postDelayed(late, 30000);
  }

  /** The question "Allow Centreline to use this camera?" may take a while to answer, but not for ever. */
  private final Runnable late = () -> gone("The USB camera doesn’t answer. Unplug it and plug it in again.");

  private void gone(String why) { if (running) { Log.w("Centreline", why); lost.accept(why); } }

  @Override public void stop() {
    running = live = false;
    ui.removeCallbacks(late);
    ICameraHelper h = helper;
    Surface s = surface;
    helper = null;
    surface = null;
    if (h != null) {
      try { if (s != null) h.removeSurface(s); h.release(); } catch (RuntimeException e) { Log.w("Centreline", "USB camera", e); }
    }
    if (s != null) ui.postDelayed(s::release, 1500); // the library still lets go of it on a thread of its own
  }

  @Override public void release() { }

  @Override public boolean isRunning() { return running; }

  @Override public OrientationConfig getOrientationConfig() { return new OrientationConfig(null, null, OrientationForced.LANDSCAPE); }

  /** The size the camera can send that is nearest to 1280 by 720, as JPEGs, because plain pictures are too much for the cable. */
  private Size best(List<Size> all) {
    Size best = null;
    long low = Long.MAX_VALUE;
    if (all != null) for (Size s : all) {
      long off = Math.abs(s.width * 9L - s.height * 16L) * 4 + Math.abs(s.width - getWidth()) + (s.type == UVCCamera.UVC_VS_FRAME_MJPEG ? 0 : 900) + (s.fps < 24 ? 2000 : Math.abs(s.fps - 30) * 4);
      if (off < low) { low = off; best = s; }
    }
    return best;
  }

  private final class Watcher implements ICameraHelper.StateCallback {
    private final ICameraHelper mine;
    Watcher(ICameraHelper h) { mine = h; }

    private void on(Runnable r) { ui.post(() -> { if (helper == mine && running) r.run(); }); }

    @Override public void onAttach(UsbDevice d) { on(() -> { if (!asked && films(d)) { asked = true; mine.selectDevice(d); } }); }

    @Override public void onDeviceOpen(UsbDevice d, boolean first) { on(() -> { Size s = best(mine.getSupportedSizeList()); if (s == null) mine.openCamera(); else mine.openCamera(s); }); }

    @Override public void onCameraOpen(UsbDevice d) {
      on(() -> {
        mine.startPreview();
        mine.addSurface(surface, false);
        live = true;
        ui.removeCallbacks(late);
        changed.run();
      });
    }

    @Override public void onCameraClose(UsbDevice d) { }

    @Override public void onDeviceClose(UsbDevice d) { }

    @Override public void onDetach(UsbDevice d) { if (films(d)) on(() -> gone("The USB camera was unplugged, so the phone’s own camera is filming.")); }

    @Override public void onCancel(UsbDevice d) { if (films(d)) on(() -> gone("The USB camera wasn’t allowed, so the phone’s own camera is filming.")); }

    @Override public void onError(UsbDevice d, CameraException e) { on(() -> gone("The USB camera can’t start, so the phone’s own camera is filming. Unplug it and plug it in again.")); }
  }
}
