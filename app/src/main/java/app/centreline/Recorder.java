package app.centreline;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Base64;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.BiConsumer;

/** Records one short call for the umpire's voice while a button is held. said gets "on", "done" with the sound, "short" or "fail". */
final class Recorder {
  private final Context context;
  private final Handler ui;
  private final BiConsumer<String, String> said;
  private final File file;
  private MediaRecorder rec;
  private long since;

  Recorder(Context c, Handler ui, BiConsumer<String, String> said) { context = c; this.ui = ui; this.said = said; file = new File(c.getCacheDir(), "call.m4a"); }

  @SuppressWarnings("deprecation") void start() {
    drop();
    MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(context) : new MediaRecorder();
    rec = r;
    try {
      r.setAudioSource(MediaRecorder.AudioSource.MIC);
      r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
      r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
      r.setAudioChannels(1);
      r.setAudioSamplingRate(44100);
      r.setAudioEncodingBitRate(64000);
      r.setMaxDuration(6000);
      r.setOnInfoListener((m, what, extra) -> { if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED && rec == m) end(); });
      r.setOutputFile(file.getPath());
      r.prepare();
      r.start();
      since = SystemClock.elapsedRealtime();
      said.accept("on", "");
    } catch (IOException | RuntimeException e) { drop(); said.accept("fail", ""); }
  }

  /** People let go a little before they finish, so the last moment is kept. */
  void stop() { MediaRecorder r = rec; if (r != null) ui.postDelayed(() -> { if (rec == r) end(); }, 200); }

  private void end() {
    MediaRecorder r = rec;
    rec = null;
    if (r == null) return;
    boolean ok = SystemClock.elapsedRealtime() - since > 500;
    try { r.stop(); } catch (RuntimeException e) { ok = false; } // nothing was recorded yet
    r.release();
    if (!ok) { file.delete(); said.accept("short", ""); return; }
    try { said.accept("done", "data:audio/mp4;base64," + Base64.encodeToString(Files.readAllBytes(file.toPath()), Base64.NO_WRAP)); }
    catch (IOException e) { said.accept("fail", ""); }
    file.delete();
  }

  void drop() {
    MediaRecorder r = rec;
    rec = null;
    if (r == null) return;
    try { r.stop(); } catch (RuntimeException e) { /* it had not started */ }
    r.release();
    file.delete();
  }
}
