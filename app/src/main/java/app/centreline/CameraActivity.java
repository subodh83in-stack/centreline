package app.centreline;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.pedro.common.ConnectChecker;
import com.pedro.encoder.input.gl.render.filters.object.ImageFilterRender;
import com.pedro.encoder.input.sources.audio.MicrophoneSource;
import com.pedro.encoder.input.sources.video.Camera2Source;
import com.pedro.library.generic.GenericStream;
import com.pedro.library.util.BitrateAdapter;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

/** The camera phone. It films, draws the score at the bottom left and streams to YouTube. Once hung up, nobody needs to touch it. */
public class CameraActivity extends Activity implements ConnectChecker, Radio.Ear, Booth.Host {
  private static final String YOUTUBE = "rtmps://a.rtmps.youtube.com:443/live2/";
  private static final int WIDTH = 1280, HEIGHT = 720, VIDEO = 4000000, SOUND = 128000;
  private static final long RECENT = 30 * 60 * 1000L;

  private final Handler ui = new Handler(Looper.getMainLooper());
  private SharedPreferences prefs;
  private GenericStream stream;
  private Camera2Source camera;
  private ImageFilterRender overlay;
  private BitrateAdapter bitrate;
  private Booth booth;
  private Radio radio;
  private SurfaceView preview;
  private LinearLayout card, keyCard;
  private EditText key;
  private TextView code, line, dim, off;
  private boolean running, paired, unlocked, picture;
  private String radioTrouble = "";
  private Map<String, Object> view = Json.of();
  private static final int STATS = 7000;
  private Jingle jingle = new Jingle(new byte[0]);
  private boolean stats;
  private String shown = "";
  private ImageView court;
  private final Eye eye = new Eye(() -> ui.post(this::guard));
  private boolean covered, seen;
  private boolean wanted, accepted;
  private volatile boolean sending;
  private int fails;
  private String error = "";

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    prefs = getSharedPreferences("centreline", MODE_PRIVATE);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true); // after a press of the power button, this screen comes back without unlocking the phone
    if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    build();
    String[] need = Radio.missing(this, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO);
    if (need.length == 0) begin(); else requestPermissions(need, 1);
  }

  @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
    if (names.length == 0) return;
    if (Radio.missing(this, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).length == 0) begin();
    else line.setText("Allow everything Centreline asks for in this phone’s settings, then open it again.");
  }

  /* ---------- screen ---------- */

  private void build() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.BLACK);
    preview = new SurfaceView(this);
    root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
    int m = Ui.dp(this, 16);

    court = new ImageView(this);
    court.setImageResource(R.drawable.court);
    court.setScaleType(ImageView.ScaleType.CENTER_CROP);
    court.setVisibility(View.GONE);
    root.addView(court, new FrameLayout.LayoutParams(-1, -1));

    line = Ui.text(this, "Starting the camera", 16, Color.WHITE, true);
    line.setBackground(Ui.box(this, Ui.NAVY));
    line.setPadding(m, m / 2, m, m / 2);
    root.addView(line, place(-2, Gravity.TOP | Gravity.START, m));

    off = Ui.button(this, "Turn off camera", Color.WHITE, Ui.INK, v -> { live(false); finish(); });
    root.addView(off, place(-2, Gravity.TOP | Gravity.END, m));

    card = Ui.column(this, 16);
    card.setBackground(Ui.box(this, Ui.NAVY));
    card.addView(Ui.text(this, "Code for the scoring phone", 18, Color.WHITE, true));
    code = Ui.text(this, "", 50, Ui.INK, true); // a white score cell, like the points on the scoreboard
    code.setBackground(Ui.box(this, Color.WHITE));
    code.setGravity(Gravity.CENTER);
    card.addView(code, Ui.wide(this, 8));
    TextView how = Ui.text(this, "On the other phone, choose Scoring phone and enter this code. You only do this once.", 15, Color.WHITE, false);
    how.setGravity(Gravity.CENTER);
    card.addView(how, Ui.wide(this, 8));
    card.addView(Ui.button(this, "Change YouTube key", 0x2EFFFFFF, Color.WHITE, v -> { keyCard.setVisibility(View.VISIBLE); refresh(); }), Ui.wide(this, 10));
    root.addView(card, place(Ui.dp(this, 290), Gravity.BOTTOM | Gravity.END, m));

    keyCard = Ui.column(this, 18);
    keyCard.setBackground(Ui.box(this, Ui.NAVY));
    keyCard.addView(Ui.text(this, "Paste your YouTube stream key", 22, Color.WHITE, true));
    keyCard.addView(Ui.text(this, "In YouTube Studio: Create, Go live, Stream. It stays on this phone, so you only do this once.", 15, Color.WHITE, false), Ui.wide(this, 4));
    key = new EditText(this);
    key.setSingleLine();
    key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    key.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
    key.setTextColor(Ui.INK);
    key.setHintTextColor(Ui.RED);
    key.setBackground(Ui.box(this, Color.WHITE));
    key.setPadding(m, m * 3 / 4, m, m * 3 / 4);
    keyCard.addView(key, Ui.wide(this, 10));
    keyCard.addView(Ui.button(this, "Save key", Ui.BALL, Ui.INK, v -> saveKey()), Ui.wide(this, 10));
    root.addView(keyCard, place(Ui.dp(this, 360), Gravity.CENTER, m));

    dim = Ui.text(this, "Filming. The screen is dark to save battery, but the phone is awake.\nHold for 2 seconds to unlock.", 16, 0x99FFFFFF, false);
    dim.setGravity(Gravity.CENTER);
    dim.setBackgroundColor(0xF2000000);
    dim.setVisibility(View.GONE);
    root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
    card.setVisibility(View.GONE);
    keyCard.setVisibility(View.GONE);
  }

  private static FrameLayout.LayoutParams place(int width, int gravity, int margin) {
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(width, -2, gravity);
    p.setMargins(margin, margin, margin, margin);
    return p;
  }

  private void saveKey() {
    String k = key.getText().toString().trim();
    key.setText("");
    if (!k.matches("[A-Za-z0-9-]{10,64}")) { key.setHint("That isn’t a stream key. Copy it again."); return; }
    prefs.edit().putString("yt", k).apply();
    error = "";
    keyCard.setVisibility(View.GONE);
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(key.getWindowToken(), 0);
    full();
    refresh();
  }

  @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) full(); }

  private void full() {
    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  }

  private boolean asking() { return keyCard.getVisibility() == View.VISIBLE; }

  private boolean locked() { return (paired || wanted) && !unlocked && !asking(); }

  /** Once a scoring phone is connected, or a match is live, touches do nothing except a 2-second hold. */
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    if (!locked()) return super.dispatchTouchEvent(e);
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) { bright(); ui.postDelayed(unlock, 2000); }
    else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) ui.removeCallbacks(unlock);
    return true;
  }

  private final Runnable relock = () -> { unlocked = false; bright(); refresh(); };
  private final Runnable unlock = () -> { unlocked = true; refresh(); ui.removeCallbacks(relock); ui.postDelayed(relock, 20000); };
  private final Runnable darken = () -> { if (locked()) { dim.setVisibility(View.VISIBLE); brightness(0.01f); } };

  private void bright() {
    dim.setVisibility(View.GONE);
    brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
    ui.removeCallbacks(darken);
    ui.postDelayed(darken, 60000);
  }

  private void brightness(float v) {
    WindowManager.LayoutParams p = getWindow().getAttributes();
    p.screenBrightness = v;
    getWindow().setAttributes(p);
  }

  @Override public void onBackPressed() { if (!locked()) { live(false); super.onBackPressed(); } }

  private void refresh() {
    if (!running) return;
    boolean lock = locked();
    card.setVisibility(lock || asking() ? View.GONE : View.VISIBLE);
    off.setVisibility(lock ? View.GONE : View.VISIBLE);
    court.setVisibility(asking() ? View.VISIBLE : View.GONE);
    line.setBackground(Ui.box(this, sending ? 0xE6C4171C : Ui.NAVY)); // red while live, like the Live tag
    code.setText(booth.pin());
    String now = !picture ? "Starting the camera" : sending ? "Live on YouTube" : wanted ? "Connecting to YouTube" : "Camera phone";
    if (picture) now += covered ? "\nVideo blurred until the court is in view" : seen ? "\nCourt found" : "\nCan’t see the net and court lines yet";
    if (paired) now += "\nScoring phone connected";
    else if (!radioTrouble.isEmpty()) now += "\n" + radioTrouble;
    else if (lock) now += "\nLooking for the scoring phone";
    if (lock) now += "\nLocked. Hold for 2 seconds to unlock";
    if (!error.isEmpty()) now += "\n" + error;
    line.setText(now);
  }

  /* ---------- start and stop ---------- */

  private void begin() {
    camera = new Camera2Source(this);
    stream = new GenericStream(this, this, camera, sound());
    stream.getGlInterface().setAutoHandleOrientation(true);
    if (!prepare()) { line.setText("This phone’s camera can’t film in 720p, so it can’t be the camera phone."); return; }
    bitrate = new BitrateAdapter(b -> stream.setVideoBitrateOnFly(Math.max(600000, b)));
    bitrate.setMaxBitrate(VIDEO + SOUND);

    String pass = prefs.getString("cameraPass", "");
    if (pass.isEmpty()) { pass = Booth.secret(); prefs.edit().putString("cameraPass", pass).apply(); }
    booth = new Booth(this, pass, prefs.getString("lastLive", ""));
    boolean recent = System.currentTimeMillis() - prefs.getLong("savedAt", 0) < RECENT;
    if (recent) try { view = Json.map(Json.parse(prefs.getString("view", "{}"))); } catch (RuntimeException e) { view = Json.of(); }
    shown = Json.str(Json.map(view.get("brk")).get("id")); // an old break is not shown again after a restart

    running = true;
    preview.getHolder().addCallback(new SurfaceHolder.Callback() {
      @Override public void surfaceCreated(SurfaceHolder h) { film(); }
      @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { stream.getGlInterface().setPreviewResolution(w, hh); }
      @Override public void surfaceDestroyed(SurfaceHolder h) { if (stream.isOnPreview()) stream.stopPreview(); }
    });
    if (preview.getHolder().getSurface().isValid()) film();
    if (youtubeKey().isEmpty()) keyCard.setVisibility(View.VISIBLE);
    radio = new Radio(this, true, this);
    radio.start();
    bright();
    ui.postDelayed(watch, 1500);
    if (recent && prefs.getBoolean("wanted", false)) live(true); // the app was closed by accident during a match
    refresh();
  }

  private MicrophoneSource sound() {
    MicrophoneSource mic = new MicrophoneSource();
    try (DataInputStream in = new DataInputStream(getAssets().open("break.pcm"))) {
      byte[] all = new byte[in.available()];
      in.readFully(all);
      jingle = new Jingle(all);
    } catch (IOException e) { jingle = new Jingle(new byte[0]); } // the stats still show, without music
    mic.setAudioEffect(jingle);
    return mic;
  }

  private String youtubeKey() { return prefs.getString("yt", ""); }

  private boolean prepare() {
    try { return stream.prepareVideo(WIDTH, HEIGHT, VIDEO, 30, 2) && stream.prepareAudio(44100, true, SOUND); }
    catch (RuntimeException e) { return false; }
  }

  /** After a stop, the encoders can refuse to get ready again. Then everything is set up from the start. */
  private void again(boolean ready) {
    if (ready || stream.isStreaming()) return;
    if (stream.isOnPreview()) stream.stopPreview();
    prepare();
    if (preview.getHolder().getSurface().isValid()) film();
  }

  private void film() {
    if (stream.isOnPreview()) return;
    boolean on = stream.isStreaming(); // then the score and the blur are already on the picture and must stay on it
    eye.turned(this, turn());
    stream.startPreview(preview);
    if (!on) mount();
  }

  @SuppressWarnings("deprecation") private int turn() { return getWindowManager().getDefaultDisplay().getRotation(); }

  /** Puts the score and the blur on the picture. It is painted first, so no frame goes out without it. */
  private void mount() {
    overlay = new ImageFilterRender();
    paint();
    overlay.setScale(100f, 100f);
    overlay.setPosition(0f, 0f);
    stream.getGlInterface().clearFilters();
    stream.getGlInterface().addFilter(overlay);
  }

  private void paint() { if (overlay != null) overlay.setImage(ScoreBoard.draw(view, WIDTH, HEIGHT, stats, covered, eye.blur())); }

  /** YouTube gets a blurred, silent picture until the net and court lines are in view, or the scoring phone says to show it anyway. */
  private void guard() {
    if (!running) return;
    boolean cover = wanted && !eye.found() && !Boolean.TRUE.equals(view.get("open")), found = eye.found(), news = cover != covered || found != seen;
    covered = cover;
    seen = found;
    jingle.hush(cover);
    if (cover || news) paint();
    if (news) { booth.report(); refresh(); }
  }

  @Override protected void onResume() { super.onResume(); if (running) Filming.start(this); if (running && stream.isOnPreview() && !camera.isRunning()) camera.restart(); }

  @Override protected void onDestroy() {
    super.onDestroy();
    running = false;
    wanted = false;
    Filming.stop(this);
    if (radio != null) radio.stop();
    ui.removeCallbacksAndMessages(null);
    if (stream != null) { if (stream.isStreaming()) stream.stopStream(); stream.release(); }
  }

  private final Runnable watch = new Runnable() {
    @Override public void run() {
      picture = camera.isRunning();
      if (picture) eye.watch(camera);
      eye.check(camera);
      eye.turned(CameraActivity.this, turn());
      guard(); // also blurs when the camera stops sending pictures
      if (!picture && (stream.isOnPreview() || stream.isStreaming())) try { camera.restart(); } catch (RuntimeException e) { /* another app has the camera, try again soon */ }
      if (wanted) prefs.edit().putLong("savedAt", System.currentTimeMillis()).apply();
      booth.report();
      refresh();
      ui.postDelayed(this, 4000);
    }
  };

  /* ---------- the scoring phone ---------- */

  @Override public void open(Consumer<String> say) { radioTrouble = ""; booth.open(say); }

  @Override public void hear(String text) { booth.hear(text); refresh(); }

  @Override public void closed() { booth.closed(); }

  @Override public void trouble(String why) { radioTrouble = why; refresh(); }

  @Override public void paired(boolean on) { paired = on; radioTrouble = ""; unlocked = false; if (running) { bright(); refresh(); } }

  @Override public void view(Map<String, Object> v) {
    view = v;
    guard();
    prefs.edit().putString("view", Json.write(v)).putLong("savedAt", System.currentTimeMillis()).apply();
    String id = Json.str(Json.map(v.get("brk")).get("id"));
    boolean fresh = !id.isEmpty() && !id.equals(shown);
    shown = id;
    if (fresh) {
      stats = true;
      jingle.play();
      ui.removeCallbacks(clear);
      ui.postDelayed(clear, STATS);
    } else if (id.isEmpty() && stats) { clear.run(); return; }
    paint();
  }

  /** Takes the stats away after 7 seconds, or as soon as the next point is scored. */
  private final Runnable clear = new Runnable() {
    @Override public void run() {
      ui.removeCallbacks(this);
      stats = false;
      jingle.stop();
      paint();
    }
  };

  @Override public Map<String, Object> report() {
    BatteryManager b = getSystemService(BatteryManager.class);
    boolean hot = Build.VERSION.SDK_INT >= 29 && getSystemService(PowerManager.class).getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE;
    return Json.of("picture", picture, "batt", b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), "chg", b.isCharging(), "hot", hot, "cover", covered,
        "yt", !wanted ? "off" : sending ? "live" : accepted ? "retry" : "starting", "error", error);
  }

  /* ---------- YouTube ---------- */

  @Override public void live(boolean ask) {
    boolean on = ask && !youtubeKey().isEmpty();
    error = ask && !on ? "The camera phone has no YouTube key yet." : "";
    if (booth != null) prefs.edit().putBoolean("wanted", on).putString("lastLive", booth.lastLive()).putLong("savedAt", System.currentTimeMillis()).apply();
    if (on != wanted) {
      wanted = on;
      guard(); // before the first frame goes out
      sending = accepted = false;
      fails = 0;
      if (on) go(); else if (stream.isStreaming()) again(stream.stopStream());
    }
    refresh();
  }

  private void go() {
    if (!wanted || stream.isStreaming()) return;
    boolean bare = !stream.isOnPreview();
    stream.getStreamClient().setReTries(1000000);
    try { stream.startStream(YOUTUBE + youtubeKey()); if (bare) mount(); }
    catch (RuntimeException e) { fail("The camera phone couldn’t start its video encoder. Close other apps and try again."); }
  }

  private void fail(String why) { live(false); error = why; booth.report(); refresh(); }

  @Override public void onConnectionStarted(String url) { }

  @Override public void onConnectionSuccess() { ui.post(() -> { if (!wanted) return; sending = accepted = true; fails = 0; booth.report(); refresh(); }); }

  @Override public void onConnectionFailed(String reason) {
    ui.post(() -> {
      if (!wanted) return;
      sending = false;
      fails++;
      if (!accepted && fails > 4) { fail("YouTube didn’t accept the stream. Check the stream key, the mobile data, and that live streaming is turned on for the channel."); return; }
      if (!stream.getStreamClient().reTry(Math.min(fails, 5) * 3000L, reason, null)) { again(stream.stopStream()); ui.postDelayed(this::go, 5000); }
      booth.report();
      refresh();
    });
  }

  @Override public void onDisconnect() { }

  @Override public void onAuthError() { ui.post(() -> { if (wanted) fail("YouTube didn’t accept the stream key."); }); }

  @Override public void onAuthSuccess() { }

  @Override public void onNewBitrate(long b) { if (sending) bitrate.adaptBitrate(b, stream.getStreamClient().hasCongestion()); }
}
