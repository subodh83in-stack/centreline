package app.centreline;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaDataSource;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Plays the umpire's calls the way music is played, out of this phone or a speaker of the scorer's choice. */
final class Speaker {
  static final String AUTO = "Automatic", HERE = "This phone";
  private final AudioManager audio;
  private final Handler ui;
  private final Consumer<String> done;
  private final BiConsumer<List<Object>, String> changed;
  private MediaPlayer player;
  private String id = "", chosen;

  /** done gets the id of a call that has ended. changed gets the places sound can come from, and the one in use. */
  Speaker(Context c, Handler ui, String chosen, Consumer<String> done, BiConsumer<List<Object>, String> changed) {
    audio = c.getSystemService(AudioManager.class);
    this.ui = ui;
    this.chosen = chosen;
    this.done = done;
    this.changed = changed;
    audio.registerAudioDeviceCallback(plugs, ui); // tells the devices there are at once
  }

  private final AudioDeviceCallback plugs = new AudioDeviceCallback() {
    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { tell(); }
    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { tell(); }
  };

  private static boolean wireless(int t) { return t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || Build.VERSION.SDK_INT >= 31 && (t == AudioDeviceInfo.TYPE_BLE_SPEAKER || t == AudioDeviceInfo.TYPE_BLE_HEADSET); }

  private static boolean wired(int t) {
    return t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_LINE_ANALOG || t == AudioDeviceInfo.TYPE_USB_DEVICE || t == AudioDeviceInfo.TYPE_USB_HEADSET;
  }

  /** Music on a Bluetooth speaker needs the same radio as the link between the phones. */
  static boolean wireless(Context c) {
    for (AudioDeviceInfo d : c.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (wireless(d.getType())) return true;
    return false;
  }

  private Map<String, AudioDeviceInfo> all() {
    Map<String, AudioDeviceInfo> l = new LinkedHashMap<>();
    AudioDeviceInfo own = null;
    for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
      int t = d.getType();
      CharSequence n = d.getProductName();
      if (t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) own = d;
      else if (wireless(t)) l.putIfAbsent(n == null || n.length() == 0 ? "Bluetooth speaker" : n.toString(), d);
      else if (wired(t)) l.putIfAbsent("Plugged-in speaker", d);
    }
    if (!l.isEmpty() && own != null) l.put(HERE, own);
    return l;
  }

  void tell() {
    Map<String, AudioDeviceInfo> l = all();
    List<Object> names = new ArrayList<>();
    names.add(AUTO);
    if (Build.VERSION.SDK_INT >= 28) names.addAll(l.keySet()); // older phones always choose by themselves
    changed.accept(names, names.contains(chosen) ? chosen : AUTO);
  }

  void choose(String name) { chosen = name; }

  /** The chosen place, or null when the phone decides, also while the chosen speaker is away. */
  AudioDeviceInfo to() { return Build.VERSION.SDK_INT >= 28 ? all().get(chosen) : null; }

  void play(String id, byte[] sound) {
    play(id, p -> p.setDataSource(new MediaDataSource() {
      @Override public int readAt(long at, byte[] b, int off, int n) {
        if (at >= sound.length) return -1;
        int k = (int) Math.min(n, sound.length - at);
        System.arraycopy(sound, (int) at, b, off, k);
        return k;
      }
      @Override public long getSize() { return sound.length; }
      @Override public void close() { }
    }));
  }

  void play(String id, java.io.File f) { play(id, p -> p.setDataSource(f.getPath())); }

  private interface Source { void give(MediaPlayer p) throws IOException; }

  private void play(String name, Source s) {
    hush();
    MediaPlayer p = new MediaPlayer();
    player = p;
    id = name;
    try {
      p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
      s.give(p);
      AudioDeviceInfo d = to();
      if (d != null && Build.VERSION.SDK_INT >= 28) p.setPreferredDevice(d);
      p.setOnCompletionListener(q -> { if (player == q) hush(); });
      p.setOnErrorListener((q, a, b) -> { if (player == q) hush(); return true; });
      p.setOnPreparedListener(q -> { if (player == q) q.start(); });
      p.prepareAsync();
    } catch (IOException | RuntimeException e) { hush(); }
  }

  void hush() {
    MediaPlayer p = player;
    player = null;
    if (p == null) return;
    String was = id;
    id = "";
    p.release();
    done.accept(was);
  }

  void close() { audio.unregisterAudioDeviceCallback(plugs); MediaPlayer p = player; player = null; if (p != null) p.release(); }
}
