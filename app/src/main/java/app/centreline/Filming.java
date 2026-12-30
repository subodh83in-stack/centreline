package app.centreline;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Tells Android that this phone is filming, so the camera, sound and stream carry on if the screen goes off or another app opens. */
public class Filming extends Service {
  private static final String CHANNEL = "filming";
  private PowerManager.WakeLock awake;

  /** Android only allows this while the camera screen is showing. Filming still works without it, as long as the screen stays on. */
  static void start(Context c) {
    try { c.startForegroundService(new Intent(c, Filming.class)); } catch (RuntimeException e) { /* not allowed at this moment, asked again when the screen shows next */ }
  }

  static void stop(Context c) { c.stopService(new Intent(c, Filming.class)); }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    NotificationChannel ch = new NotificationChannel(CHANNEL, "Filming", NotificationManager.IMPORTANCE_LOW);
    getSystemService(NotificationManager.class).createNotificationChannel(ch);
    Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.presence_video_online).setContentTitle("Centreline is filming")
        .setContentText("Tap to open the camera phone screen.").setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, CameraActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
    try {
      if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      else startForeground(1, n);
    } catch (RuntimeException e) { stopSelf(); return START_NOT_STICKY; }
    if (awake == null) {
      awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "centreline:filming");
      awake.acquire();
    }
    return START_NOT_STICKY;
  }

  @Override public void onTaskRemoved(Intent i) { stopSelf(); }

  @Override public void onDestroy() {
    if (awake != null && awake.isHeld()) awake.release();
    awake = null;
    super.onDestroy();
  }

  @Override public IBinder onBind(Intent i) { return null; }
}
